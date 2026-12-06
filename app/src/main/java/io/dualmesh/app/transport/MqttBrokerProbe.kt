package io.dualmesh.app.transport

import io.dualmesh.app.protocol.MeshtasticMqttSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.eclipse.paho.client.mqttv3.MqttAsyncClient
import org.eclipse.paho.client.mqttv3.MqttConnectOptions
import org.eclipse.paho.client.mqttv3.MqttException
import org.eclipse.paho.client.mqttv3.persist.MemoryPersistence
import java.net.ConnectException
import java.net.NoRouteToHostException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.UUID
import javax.net.ssl.SSLException

sealed interface MqttProbeResult {
    val message: String
    data class Reachable(override val message: String) : MqttProbeResult
    data class Failed(override val message: String) : MqttProbeResult
}

/**
 * The Meshtastic app's MQTT "Test connection": the phone itself sends CONNECT to the broker with the
 * settings being edited, waits for CONNACK, then disconnects. Nothing is subscribed or published and the
 * radio is not involved, so it checks address, TLS and credentials without touching the mesh.
 */
object MqttBrokerProbe {
    const val TIMEOUT_MS = 5_000L

    suspend fun probe(address: String, tls: Boolean, username: String, password: String, timeoutMs: Long = TIMEOUT_MS): MqttProbeResult =
        withContext(Dispatchers.IO) {
            val uri = runCatching { MeshtasticMqttSettings.brokerUri(address, tls) }
                .getOrElse { return@withContext MqttProbeResult.Failed(it.message ?: "Invalid broker address") }
            val client = runCatching { MqttAsyncClient(uri, "DualMesh-test-${UUID.randomUUID()}", MemoryPersistence()) }
                .getOrElse { return@withContext MqttProbeResult.Failed(it.message ?: "Invalid broker address") }
            try {
                val options = MqttConnectOptions().apply {
                    mqttVersion = MqttConnectOptions.MQTT_VERSION_3_1_1
                    isCleanSession = true
                    isAutomaticReconnect = false
                    connectionTimeout = ((timeoutMs + 999) / 1000).toInt()
                    isHttpsHostnameVerificationEnabled = true
                    if (username.isNotEmpty()) userName = username
                    if (password.isNotEmpty()) this.password = password.toCharArray()
                }
                client.connect(options).waitForCompletion(timeoutMs)
                MqttProbeResult.Reachable("Reachable. Broker accepted the connection${if (username.isNotEmpty()) " and credentials" else ""}.")
            } catch (error: Exception) {
                MqttProbeResult.Failed(describe(error, timeoutMs))
            } finally {
                runCatching { client.disconnectForcibly(0, 0, false) }
                runCatching { client.close(true) }
            }
        }

    /** Turns Paho's exception (and its cause chain) into the short reasons the Meshtastic app shows. */
    fun describe(error: Throwable, timeoutMs: Long = TIMEOUT_MS): String {
        val causes = generateSequence(error) { it.cause.takeIf { cause -> cause !== it } }.take(8).toList()
        causes.firstOrNull { it is UnknownHostException }?.let { return "Host not found" }
        causes.firstOrNull { it is SSLException }?.let { return "TLS handshake failed: ${it.message ?: it.javaClass.simpleName}" }
        if (causes.any { it is SocketTimeoutException }) return "Timed out after $timeoutMs ms"
        if (causes.any { it is ConnectException || it is NoRouteToHostException }) return "Cannot reach broker (TCP)"
        val code = (error as? MqttException)?.reasonCode
        return when (code) {
            MqttException.REASON_CODE_FAILED_AUTHENTICATION.toInt() -> "Broker rejected: bad username or password"
            MqttException.REASON_CODE_NOT_AUTHORIZED.toInt() -> "Broker rejected: not authorized"
            MqttException.REASON_CODE_INVALID_CLIENT_ID.toInt() -> "Broker rejected: client ID refused"
            MqttException.REASON_CODE_BROKER_UNAVAILABLE.toInt() -> "Broker rejected: server unavailable"
            MqttException.REASON_CODE_INVALID_PROTOCOL_VERSION.toInt() -> "Broker rejected: MQTT 3.1.1 not supported"
            MqttException.REASON_CODE_CLIENT_TIMEOUT.toInt() -> "Timed out after $timeoutMs ms"
            MqttException.REASON_CODE_CONNECTION_LOST.toInt() -> "Broker closed the connection (often wrong credentials or TLS setting)"
            MqttException.REASON_CODE_SERVER_CONNECT_ERROR.toInt() -> "Cannot reach broker (TCP)"
            else -> "Connection failed"
        }
    }
}

package io.dualmesh.app.transport

import io.dualmesh.app.ui.MqttProbeInputs
import io.dualmesh.app.ui.mqttProbeInputs
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.ServerSocket
import java.net.UnknownHostException
import javax.net.ssl.SSLHandshakeException
import kotlin.concurrent.thread

/** Runs the real Paho client against a one-shot broker on localhost that answers CONNECT with a chosen CONNACK. */
class MqttBrokerProbeTest {
    private class FakeBroker(private val connackCode: Int?, private val silent: Boolean = false) : AutoCloseable {
        val server = ServerSocket(0)
        @Volatile var sawUsername: String? = null
        init {
            thread(isDaemon = true) {
                runCatching {
                    server.accept().use { socket ->
                        val input = socket.getInputStream()
                        val header = input.read()
                        check(header shr 4 == 1) { "expected CONNECT" }
                        var length = 0; var shift = 0
                        do { val b = input.read(); length += (b and 127) shl shift; shift += 7 } while (b and 128 != 0)
                        val body = ByteArray(length).also { var read = 0; while (read < length) read += input.read(it, read, length - read) }
                        sawUsername = usernameFrom(body)
                        if (silent) { Thread.sleep(8_000); return@use }
                        socket.getOutputStream().apply { write(byteArrayOf(0x20, 0x02, 0x00, connackCode!!.toByte())); flush() }
                        Thread.sleep(300)
                    }
                }
            }
        }
        val address get() = "127.0.0.1:${server.localPort}"
        override fun close() = server.close()

        /** CONNECT variable header is 10 bytes for MQTT 3.1.1; then client ID, then username if flagged. */
        private fun usernameFrom(body: ByteArray): String? {
            val flags = body[7].toInt() and 255
            if (flags and 0x80 == 0) return null
            var i = 10
            fun string(): String { val len = ((body[i].toInt() and 255) shl 8) or (body[i + 1].toInt() and 255); val s = String(body, i + 2, len); i += 2 + len; return s }
            string() // client ID
            return string()
        }
    }

    @Test
    fun acceptedConnackIsReachableAndCredentialsAreSent() = FakeBroker(0).use { broker ->
        val result = runBlocking { MqttBrokerProbe.probe(broker.address, tls = false, username = "alice", password = "pw") }
        assertTrue(result.toString(), result is MqttProbeResult.Reachable)
        assertEquals("Reachable. Broker accepted the connection and credentials.", result.message)
        assertEquals("alice", broker.sawUsername)
    }

    @Test
    fun badCredentialsConnackIsReportedAsRejected() = FakeBroker(4).use { broker ->
        val result = runBlocking { MqttBrokerProbe.probe(broker.address, false, "alice", "wrong") }
        assertEquals(MqttProbeResult.Failed("Broker rejected: bad username or password"), result)
    }

    @Test
    fun notAuthorisedConnack() = FakeBroker(5).use { broker ->
        assertEquals("Broker rejected: not authorized", runBlocking { MqttBrokerProbe.probe(broker.address, false, "", "") }.message)
    }

    @Test
    fun closedPortCannotBeReached() {
        val port = ServerSocket(0).use { it.localPort }
        val result = runBlocking { MqttBrokerProbe.probe("127.0.0.1:$port", false, "", "") }
        assertEquals(MqttProbeResult.Failed("Cannot reach broker (TCP)"), result)
    }

    @Test
    fun brokerThatNeverAnswersTimesOut() = FakeBroker(null, silent = true).use { broker ->
        val started = System.currentTimeMillis()
        val result = runBlocking { MqttBrokerProbe.probe(broker.address, false, "", "", timeoutMs = 1_500) }
        assertEquals(MqttProbeResult.Failed("Timed out after 1500 ms"), result)
        assertTrue("probe must respect its timeout", System.currentTimeMillis() - started < 6_000)
    }

    @Test
    fun invalidAddressFailsBeforeConnecting() {
        val result = runBlocking { MqttBrokerProbe.probe("user:pw@broker.example", false, "", "") }
        assertEquals(MqttProbeResult.Failed("Enter MQTT credentials separately from the broker address"), result)
    }

    @Test
    fun causeChainClassification() {
        val wrapped = { cause: Throwable -> org.eclipse.paho.client.mqttv3.MqttException(32103, cause) }
        assertEquals("Host not found", MqttBrokerProbe.describe(wrapped(UnknownHostException("nope"))))
        assertEquals("TLS handshake failed: bad cert", MqttBrokerProbe.describe(wrapped(SSLHandshakeException("bad cert"))))
        assertEquals("Connection failed", MqttBrokerProbe.describe(IllegalStateException("x")))
    }

    @Test
    fun blankAddressTestsTheDefaultBrokerWithFirmwareLogin() {
        val inputs = mqttProbeInputs(mapOf("address" to " ", "username" to "ignored", "tls_enabled" to "false"))
        assertTrue(inputs.defaultBroker)
        assertEquals("meshdev", inputs.username)
        assertEquals("large4cats", inputs.password)
        val custom = mqttProbeInputs(mapOf("address" to "broker.lan", "username" to "bob", "password" to "s3cret", "tls_enabled" to "true"))
        assertEquals(MqttProbeInputs("broker.lan", true, "bob", "s3cret", false), custom)
        assertTrue("credentials must not leak into logs", "s3cret" !in custom.toString())
    }
}

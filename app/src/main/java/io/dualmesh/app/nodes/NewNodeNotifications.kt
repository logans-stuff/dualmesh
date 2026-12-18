package io.dualmesh.app.nodes

import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import io.dualmesh.app.DualMeshManager
import io.dualmesh.app.MainActivity
import io.dualmesh.app.R
import io.dualmesh.app.model.MeshNode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach

/** Text of a "New node seen" alert, kept apart from Android so it can be tested. */
data class NewNodeAlert(val title: String, val text: String, val details: String)

/**
 * Builds the alert the way Meshtastic words it: the short name in the title, the long
 * name as the text, and the mesh, receiving radio, hardware and hops underneath.
 */
fun newNodeAlert(node: MeshNode): NewNodeAlert {
    val shortName = node.shortName?.takeIf(String::isNotBlank) ?: node.name
    val details = listOfNotNull(
        node.network.label,
        node.deviceName.takeIf(String::isNotBlank)?.let { "via $it" },
        node.hardware?.takeUnless { it.isBlank() || it == "UNSET" },
        node.hopsAway?.let { hops ->
            when (hops) {
                0 -> "direct"
                1 -> "1 hop"
                else -> "$hops hops"
            }
        },
        if (node.viaMqtt == true) "MQTT" else null,
    ).joinToString(" · ")
    return NewNodeAlert(
        title = "New node seen: $shortName",
        text = node.name,
        details = details,
    )
}

class NewNodeNotifications(
    private val context: Context,
    private val manager: DualMeshManager,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val notificationManager = NotificationManagerCompat.from(context)

    fun start() {
        createNotificationChannel()
        manager.newNodeEvents
            .onEach(::notify)
            .launchIn(scope)
    }

    fun close() {
        scope.cancel()
    }

    @SuppressLint("MissingPermission")
    private fun notify(node: MeshNode) {
        if (!canPostNotifications()) return
        val alert = newNodeAlert(node)
        val openIntent = PendingIntent.getActivity(
            context,
            NOTIFICATION_ID,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_dualmesh_notification)
            .setContentTitle(alert.title)
            .setContentText(alert.text)
            .setStyle(
                NotificationCompat.BigTextStyle()
                    .bigText(listOf(alert.text, alert.details).filter(String::isNotBlank).joinToString("\n")),
            )
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setWhen(System.currentTimeMillis())
            .setShowWhen(true)
            .setContentIntent(openIntent)
            .setAutoCancel(true)
            .setGroup(GROUP_KEY)
            .build()
        // One fixed ID with a per-node tag: alerts never replace each other or a message.
        notificationManager.notify(notificationTag(node), NOTIFICATION_ID, notification)
    }

    private fun canPostNotifications(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(
                context,
                android.Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED

    private fun createNotificationChannel() {
        val channel = NotificationChannel(
            CHANNEL_ID,
            "New nodes",
            NotificationManager.IMPORTANCE_DEFAULT,
        ).apply {
            description = "A node is heard on the mesh for the first time"
        }
        context.getSystemService(NotificationManager::class.java)
            .createNotificationChannel(channel)
    }

    companion object {
        const val CHANNEL_ID = "new_nodes"

        const val GROUP_KEY = "io.dualmesh.app.NEW_NODES"
        // Message notifications use 20_000 plus a positive 30-bit hash, so a negative ID is free.
        const val NOTIFICATION_ID = -40_000

        fun notificationTag(node: MeshNode): String = "new_node:${node.network.name}:${node.id}"
    }
}

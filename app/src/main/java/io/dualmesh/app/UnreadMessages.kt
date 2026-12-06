package io.dualmesh.app

import android.content.Context
import androidx.core.content.edit
import io.dualmesh.app.model.MeshNetwork
import io.dualmesh.app.model.UnifiedMessage

/** One chat: a channel or contact on a specific radio. */
data class ConversationKey(val network: MeshNetwork, val deviceId: String, val conversationId: String) {
    fun encode(): String = listOf(network.name, deviceId, conversationId).joinToString(SEPARATOR)

    companion object {
        private const val SEPARATOR = "\u001f"
        fun decode(value: String): ConversationKey? = value.split(SEPARATOR).takeIf { it.size == 3 }?.let { (network, device, conversation) ->
            MeshNetwork.entries.firstOrNull { it.name == network }?.let { ConversationKey(it, device, conversation) }
        }
    }
}

/** Unread message ids per conversation, capped so a busy channel cannot grow without bound. */
private const val MAX_UNREAD_PER_CONVERSATION = 999

internal fun addUnread(unread: Map<ConversationKey, Set<String>>, message: UnifiedMessage): Map<ConversationKey, Set<String>> {
    if (message.outgoing || message.isReaction) return unread
    val key = ConversationKey(message.network, message.deviceId, message.conversationId)
    val ids = (unread[key].orEmpty() + message.id).toList().takeLast(MAX_UNREAD_PER_CONVERSATION).toSet()
    return unread + (key to ids)
}

internal fun markConversationRead(
    unread: Map<ConversationKey, Set<String>>,
    network: MeshNetwork,
    deviceId: String,
    conversationId: String,
): Map<ConversationKey, Set<String>> = unread.filterKeys {
    !(it.network == network && it.conversationId == conversationId && (it.deviceId == deviceId || it.deviceId.isBlank()))
}

/** Persists unread ids so the Channels badge survives restarts. */
internal class UnreadStore(context: Context) {
    private val preferences = context.getSharedPreferences("unread_messages", Context.MODE_PRIVATE)

    fun load(): Map<ConversationKey, Set<String>> = preferences.all.mapNotNull { (key, value) ->
        val conversation = ConversationKey.decode(key) ?: return@mapNotNull null
        @Suppress("UNCHECKED_CAST")
        val ids = (value as? Set<String>)?.toSet()?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
        conversation to ids
    }.toMap()

    fun save(unread: Map<ConversationKey, Set<String>>) = preferences.edit {
        clear()
        unread.forEach { (key, ids) -> if (ids.isNotEmpty()) putStringSet(key.encode(), ids) }
    }
}

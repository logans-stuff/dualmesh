package io.dualmesh.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.dualmesh.app.R
import io.dualmesh.app.model.MeshNode
import io.dualmesh.app.model.UnifiedMessage
import java.text.DateFormat
import java.util.Date

private val BubbleRadius = 18.dp
private val GroupedRadius = 4.dp

/**
 * One chat message: an optional sender header (chip, name, time) at the start of a group, then a
 * bubble tinted in the sender's identity colour. Corners facing the rest of the group are tightened.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun MeshMessageItem(
    message: UnifiedMessage,
    reactions: List<UnifiedMessage>,
    sender: MeshNode,
    startsGroup: Boolean,
    endsGroup: Boolean,
    canReact: Boolean,
    onReact: (String) -> Result<Unit>,
) {
    var showReactions by rememberSaveable(message.id) { mutableStateOf(false) }
    var reactionError by rememberSaveable(message.id) { mutableStateOf<String?>(null) }
    fun react(emoji: String): Boolean {
        val result = onReact(emoji)
        reactionError = result.exceptionOrNull()?.message
        if (result.isSuccess) showReactions = false
        return result.isSuccess
    }
    LaunchedEffect(canReact) { if (!canReact) showReactions = false }
    if (showReactions && canReact) ReactionPicker(message, reactions, onDismiss = { showReactions = false }, onReact = ::react, error = reactionError)

    val outgoing = message.outgoing
    val identity = nodeColor(sender)
    Column(
        Modifier.fillMaxWidth().padding(
            start = if (outgoing) 36.dp else 8.dp,
            end = if (outgoing) 8.dp else 36.dp,
            top = if (startsGroup) 10.dp else 2.dp,
        ),
        horizontalAlignment = if (outgoing) Alignment.End else Alignment.Start,
    ) {
        if (startsGroup) MessageGroupHeader(message, sender)
        val far = BubbleRadius
        val near = { isEdge: Boolean -> if (isEdge) BubbleRadius else GroupedRadius }
        val shape = if (outgoing) {
            RoundedCornerShape(topStart = far, topEnd = near(startsGroup), bottomEnd = near(endsGroup), bottomStart = far)
        } else {
            RoundedCornerShape(topStart = near(startsGroup), topEnd = far, bottomEnd = far, bottomStart = near(endsGroup))
        }
        Surface(
            modifier = Modifier.widthIn(max = 480.dp)
                .combinedClickable(enabled = canReact, onClick = {}, onLongClickLabel = "Add reaction", onLongClick = { reactionError = null; showReactions = true }),
            shape = shape,
            color = lerp(ModalSurface, identity, 0.14f),
            border = BorderStroke(1.5.dp, identity.copy(alpha = 0.6f)),
        ) {
            Column(Modifier.padding(start = 14.dp, end = 10.dp, top = 9.dp, bottom = 2.dp)) {
                Text(message.text, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    MessageMetadata(message)
                    if (canReact) Text(
                        "React", Modifier.clickable { reactionError = null; showReactions = true }.padding(vertical = 6.dp, horizontal = 4.dp),
                        style = MaterialTheme.typography.labelSmall, color = NeonBlue,
                    )
                }
            }
        }
        MessageReactionStrip(reactions, canReact, onReact = { react(it) }, onAdd = { reactionError = null; showReactions = true })
        if (reactionError != null && !showReactions) Text(reactionError!!, style = MaterialTheme.typography.labelSmall, color = SignalRed)
    }
}

@Composable
private fun MessageGroupHeader(message: UnifiedMessage, sender: MeshNode) {
    val time = DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(message.timestampMillis))
    Row(Modifier.padding(bottom = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (!message.outgoing) {
            NodeChip(sender)
            Text(
                sender.name, Modifier.weight(1f, fill = false), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
        Text(time, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** Pill-shaped message field with the send action inside it. */
@Composable
internal fun PillMessageComposer(
    enabled: Boolean,
    maxBytes: Int,
    conversationLabel: String,
    onSend: (String) -> Result<Unit>,
) {
    var text by rememberSaveable(conversationLabel) { mutableStateOf("") }
    var sendError by remember(conversationLabel) { mutableStateOf<String?>(null) }
    val byteCount = text.encodeToByteArray().size
    val withinLimit = byteCount <= maxBytes
    val canSend = enabled && text.isNotBlank() && withinLimit
    fun send() {
        val result = onSend(text)
        if (result.isSuccess) {
            text = ""
            sendError = null
        } else {
            sendError = result.exceptionOrNull()?.message ?: "Message could not be sent"
        }
    }
    OutlinedTextField(
        value = text,
        onValueChange = { text = it; sendError = null },
        modifier = Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 2.dp),
        enabled = enabled,
        shape = RoundedCornerShape(28.dp),
        placeholder = { Text(if (enabled) "Message $conversationLabel" else "Connect to send") },
        maxLines = 4,
        isError = !withinLimit || sendError != null,
        supportingText = when {
            sendError != null -> { { Text(sendError.orEmpty()) } }
            text.isNotEmpty() -> { { Text("$byteCount / $maxBytes bytes") } }
            else -> null
        },
        trailingIcon = {
            IconButton(onClick = ::send, enabled = canSend) {
                Icon(
                    painterResource(R.drawable.ic_send), contentDescription = "Send",
                    tint = if (canSend) SignalGreen else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                )
            }
        },
        colors = OutlinedTextFieldDefaults.colors(unfocusedContainerColor = Color.Transparent),
    )
}

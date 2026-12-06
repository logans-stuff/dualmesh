package io.dualmesh.app.ui

import androidx.annotation.DrawableRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.dualmesh.app.R

@DrawableRes
internal fun SettingsIcon.drawable(): Int = when (this) {
    SettingsIcon.PERSON -> R.drawable.ic_set_person
    SettingsIcon.CHANNELS -> R.drawable.ic_set_list
    SettingsIcon.DEVICE -> R.drawable.ic_set_router
    SettingsIcon.POSITION -> R.drawable.ic_set_location
    SettingsIcon.POWER -> R.drawable.ic_set_power
    SettingsIcon.NETWORK -> R.drawable.ic_set_wifi
    SettingsIcon.DISPLAY -> R.drawable.ic_set_display
    SettingsIcon.LORA -> R.drawable.ic_set_antenna
    SettingsIcon.BLUETOOTH -> R.drawable.ic_set_bluetooth
    SettingsIcon.SECURITY -> R.drawable.ic_set_lock
    SettingsIcon.MQTT -> R.drawable.ic_set_cloud
    SettingsIcon.SERIAL -> R.drawable.ic_set_usb
    SettingsIcon.NOTIFICATION -> R.drawable.ic_set_bell
    SettingsIcon.STORE_FORWARD -> R.drawable.ic_set_forward
    SettingsIcon.RANGE_TEST -> R.drawable.ic_set_speed
    SettingsIcon.TELEMETRY -> R.drawable.ic_set_chart
    SettingsIcon.CANNED_MESSAGE -> R.drawable.ic_set_message
    SettingsIcon.AUDIO -> R.drawable.ic_set_volume
    SettingsIcon.REMOTE_HARDWARE -> R.drawable.ic_set_chip
    SettingsIcon.NEIGHBORS -> R.drawable.ic_set_people
    SettingsIcon.LIGHTING -> R.drawable.ic_set_bulb
    SettingsIcon.DETECTION -> R.drawable.ic_set_eye
    SettingsIcon.PATHS -> R.drawable.ic_set_split
    SettingsIcon.PRIVACY -> R.drawable.ic_set_shield
    SettingsIcon.SENSORS -> R.drawable.ic_set_gps
    SettingsIcon.TUNING -> R.drawable.ic_map_tune
}

/** Titled, rounded card holding a run of settings rows, as in Meshtastic's configuration lists. */
@Composable
internal fun SettingsGroupCard(title: String?, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp)) {
        if (title != null) Text(
            title, Modifier.padding(start = 8.dp, bottom = 6.dp),
            style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary,
        )
        Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh) {
            Column(Modifier.padding(vertical = 4.dp), content = content)
        }
    }
}

/** Icon, title, optional summary, then a chevron (navigation) or a custom trailing control. */
@Composable
internal fun SettingsRow(
    title: String,
    @DrawableRes icon: Int?,
    summary: String? = null,
    enabled: Boolean = true,
    onClick: (() -> Unit)? = null,
    checked: Boolean? = null,
    onToggle: ((Boolean) -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    val interaction = when {
        checked != null && onToggle != null -> Modifier.toggleable(checked, enabled = enabled, role = Role.Switch, onValueChange = onToggle)
        onClick != null -> Modifier.clickable(enabled = enabled, onClick = onClick)
        else -> Modifier
    }
    val alpha = if (enabled) 1f else 0.45f
    Row(
        Modifier.fillMaxWidth().then(interaction).heightIn(min = 56.dp).padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(painterResource(icon), contentDescription = null, Modifier.size(24.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = alpha))
            Spacer(Modifier.width(16.dp))
        }
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface.copy(alpha = alpha),
                maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (!summary.isNullOrBlank()) Text(summary, style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = alpha), maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        when {
            trailing != null -> trailing()
            onClick != null -> Icon(painterResource(R.drawable.ic_set_chevron), contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = alpha))
        }
    }
}

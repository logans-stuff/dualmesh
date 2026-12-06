package io.dualmesh.app.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import io.dualmesh.app.R
import io.dualmesh.app.model.MeshNode

/** One-shot zoom command for the map; [id] changes on every tap so equal deltas still fire. */
internal data class ZoomRequest(val id: Int, val delta: Double)

internal data class MapControlActions(
    val onFilters: () -> Unit,
    val onToggleLabels: () -> Unit,
    val onToggleDark: () -> Unit,
    val onRadioActions: () -> Unit,
    val onFit: () -> Unit,
    val onMyRadio: (() -> Unit)?,
)

@Composable
private fun MapRoundButton(@DrawableRes icon: Int, description: String, onClick: () -> Unit, enabled: Boolean = true, active: Boolean = false) {
    FilledIconButton(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier.size(48.dp),
        shape = CircleShape,
        colors = IconButtonDefaults.filledIconButtonColors(
            containerColor = if (active) SignalGreen else MaterialTheme.colorScheme.primaryContainer,
            contentColor = if (active) Color.Black else MaterialTheme.colorScheme.onPrimaryContainer,
        ),
    ) {
        Icon(painterResource(icon), contentDescription = description, modifier = Modifier.size(22.dp))
    }
}

/** Floating pill of round map controls shown along the top of the map. */
@Composable
internal fun MapControlCluster(actions: MapControlActions, labels: Boolean, darkTiles: Boolean, hasNodes: Boolean, modifier: Modifier = Modifier) {
    Surface(modifier, shape = RoundedCornerShape(36.dp), color = ModalSurface.copy(alpha = 0.88f), tonalElevation = 3.dp, shadowElevation = 2.dp) {
        Row(Modifier.padding(8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            MapRoundButton(R.drawable.ic_map_tune, "Filters", actions.onFilters)
            MapRoundButton(R.drawable.ic_map_label, if (labels) "Hide labels" else "Show labels", actions.onToggleLabels, active = labels)
            MapRoundButton(R.drawable.ic_map_dark, if (darkTiles) "Light map" else "Dark map", actions.onToggleDark, active = darkTiles)
            MapRoundButton(R.drawable.ic_map_radio, "Radio actions", actions.onRadioActions)
            MapRoundButton(R.drawable.ic_map_fit, "Fit all nodes", actions.onFit, enabled = hasNodes)
            MapRoundButton(R.drawable.ic_map_myradio, "Centre on my radio", actions.onMyRadio ?: {}, enabled = actions.onMyRadio != null)
        }
    }
}

/** Vertical +/- zoom stack for the bottom-right corner of the map. */
@Composable
internal fun MapZoomControls(onZoom: (Double) -> Unit, modifier: Modifier = Modifier) {
    Surface(modifier, shape = RoundedCornerShape(32.dp), color = ModalSurface.copy(alpha = 0.88f), tonalElevation = 3.dp, shadowElevation = 2.dp) {
        Column(Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            MapRoundButton(R.drawable.ic_map_add, "Zoom in", { onZoom(1.0) })
            MapRoundButton(R.drawable.ic_map_remove, "Zoom out", { onZoom(-1.0) })
        }
    }
}

/**
 * Map marker drawn as the node's short-name chip in its identity colour, matching the node list.
 * Without labels the chip shrinks to a coloured dot. The local radio gets a white outline.
 */
internal fun nodeMarkerBitmap(context: Context, node: MeshNode, labels: Boolean): Bitmap {
    val density = context.resources.displayMetrics.density
    val rgb = nodeColorRgb(node)
    val fill = android.graphics.Color.rgb((rgb shr 16) and 0xFF, (rgb shr 8) and 0xFF, rgb and 0xFF)
    val text = if (chipTextIsDark(rgb)) android.graphics.Color.BLACK else android.graphics.Color.WHITE
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 13 * density; typeface = Typeface.DEFAULT_BOLD }
    val label = if (labels) nodeChipLabel(node) else ""
    val outline = if (node.localRadio) 3 * density else 1 * density
    val height = (if (labels) 26 else 16) * density
    val width = if (labels) maxOf(paint.measureText(label) + 16 * density, 44 * density) else height
    val bitmap = Bitmap.createBitmap((width + 2 * outline).toInt(), (height + 2 * outline).toInt(), Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val radius = if (labels) 7 * density else height / 2
    paint.color = if (node.localRadio) android.graphics.Color.WHITE else android.graphics.Color.argb(140, 0, 0, 0)
    canvas.drawRoundRect(0f, 0f, width + 2 * outline, height + 2 * outline, radius + outline, radius + outline, paint)
    paint.color = fill
    canvas.drawRoundRect(outline, outline, width + outline, height + outline, radius, radius, paint)
    if (label.isNotEmpty()) {
        paint.color = text
        val textWidth = paint.measureText(label)
        val baseline = outline + height / 2 - (paint.descent() + paint.ascent()) / 2
        canvas.drawText(label, outline + (width - textWidth) / 2, baseline, paint)
    }
    return bitmap
}

/** Round cluster bubble with the node count, sized up for bigger clusters. */
internal fun clusterBitmap(context: Context, count: Int): Bitmap {
    val density = context.resources.displayMetrics.density
    val diameter = when {
        count < 10 -> 34
        count < 100 -> 42
        else -> 50
    } * density
    val ring = 3 * density
    val bitmap = Bitmap.createBitmap(diameter.toInt(), diameter.toInt(), Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    val centre = diameter / 2
    paint.color = android.graphics.Color.WHITE
    canvas.drawCircle(centre, centre, centre, paint)
    paint.color = android.graphics.Color.rgb(0x2D, 0x8F, 0x52)
    canvas.drawCircle(centre, centre, centre - ring, paint)
    paint.color = android.graphics.Color.WHITE
    paint.typeface = Typeface.DEFAULT_BOLD
    paint.textSize = (if (count < 100) 14 else 12) * density
    val label = clusterLabel(count)
    canvas.drawText(label, centre - paint.measureText(label) / 2, centre - (paint.descent() + paint.ascent()) / 2, paint)
    return bitmap
}

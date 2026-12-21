package dev.redfox.thunder.ui.kit

import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.redfox.bedrock.components.BrCard
import androidx.compose.material3.Icon
import dev.redfox.bedrock.motion.RollingNumber
import dev.redfox.bedrock.theme.BedrockTheme
import dev.redfox.bedrock.theme.BrSpacing

/** One fact in a [TileGrid]. */
data class Tile(
    val label: String,
    val value: String,
    val unit: String? = null,
    val caption: String? = null,
    @param:DrawableRes val icon: Int? = null,
    val onClick: (() -> Unit)? = null,
)

/**
 * Bedrock's StatTile, with two changes for long readings: the unit never wraps, and a value that
 * wouldn't fit beside it steps down from figureLarge to a smaller tabular size.
 */
@Composable
private fun InfoTile(t: Tile, modifier: Modifier) {
    val colors = BedrockTheme.colors
    val type = BedrockTheme.typography
    BrCard(modifier, onClick = t.onClick) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(BrSpacing.S)) {
            // Neutral, so the cell stays the only red on screen.
            t.icon?.let { Icon(painterResource(it), contentDescription = null, tint = colors.textTertiary, modifier = Modifier.size(18.dp)) }
            Text(t.label, style = type.labelSmall, color = colors.textSecondary, maxLines = 1)
        }
        Spacer(Modifier.size(BrSpacing.L))
        val missing = t.value == "–"
        val numeric = !missing && t.value.any(Char::isDigit)
        val long = t.value.length + (t.unit?.length ?: 0) > 7
        when {
            // Nothing to show: say why in the value's place instead of a lone dash.
            missing -> Text(t.caption ?: "Not reported", style = type.label, color = colors.textSecondary)
            numeric -> Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                // Smaller than the readouts beside the cell, so the tiles read as detail under the hero.
                val style = if (long) type.figureLarge.copy(fontSize = 22.sp, lineHeight = 26.sp)
                else type.figureLarge.copy(fontSize = 26.sp, lineHeight = 30.sp)
                RollingNumber(t.value, style, colors.textPrimary)
                if (t.unit != null) {
                    Text(t.unit, style = type.caption, color = colors.textSecondary, maxLines = 1, softWrap = false,
                        modifier = Modifier.padding(bottom = if (long) 2.dp else 4.dp))
                }
            }
            // Words ("Good", "Li-ion") sit smaller than numbers so they don't outshout them.
            else -> Text(t.value, style = type.label, color = colors.textPrimary, maxLines = 2)
        }
        if (t.caption != null && !missing) {
            Spacer(Modifier.size(2.dp))
            Text(t.caption, style = type.caption, color = colors.textSecondary)
        }
    }
}

/** Facts as tiles, two to a row; tiles in a row share a height so the grid stays even. */
@Composable
fun TileGrid(tiles: List<Tile>, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(BrSpacing.S)) {
        tiles.chunked(2).forEach { row ->
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(BrSpacing.S)) {
                row.forEach { t ->
                    InfoTile(t, Modifier.weight(1f).fillMaxHeight())
                }
                if (row.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

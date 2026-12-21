package dev.redfox.thunder.ui.kit

import android.provider.Settings
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.redfox.bedrock.effects.rim
import dev.redfox.bedrock.motion.BrDurations
import dev.redfox.bedrock.motion.BrMotion
import dev.redfox.bedrock.theme.BedrockTheme
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sin

/** What the cell is showing. */
enum class CellMode {
    /** Liquid in the accent's light tones, surface moving, bubbles rising at a speed set by the current. */
    Charging,
    /** Deeper liquid with a slow, gentle surface. */
    Draining,
    /** The capacity lost since new is a hatched band above the liquid. */
    Health,
    /** Today's use stacked in layers, one per app, still. */
    Usage,
}

/** One layer of the usage cell, from the bottom up. */
data class Band(val fraction: Float, val color: Color)

private val CellRadius = 18.dp

/**
 * Thunder's one object: a tall glass battery cell whose liquid sits at the real level.
 *
 * The surface is two waves drifting against each other. While charging it swells and hurries and bubbles rise at a
 * speed set by [currentMa], so a fast charger visibly boils; while draining it rolls slowly. The frame clock runs
 * only while the cell is on screen, never for the usage layers or an empty cell, and not at all when the system's
 * animations are off.
 *
 * [label] sits just above the liquid's surface and rides with it as the level glides.
 */
@Composable
fun BatteryCell(
    fill: Float,
    mode: CellMode,
    currentMa: () -> Int,
    modifier: Modifier = Modifier,
    lost: Float = 0f,
    bands: List<Band> = emptyList(),
    /** Nothing to show yet: a flat surfaceHigh fill with a dashed waterline, so the cell still stands. */
    ghost: Boolean = false,
    description: String,
    label: @Composable () -> Unit,
) {
    val colors = BedrockTheme.colors
    val accent = colors.accent
    val reduced = rememberReducedMotion()
    val level = animateFloatAsState(fill.coerceIn(0f, 1f), BrMotion.glide(), label = "cellLevel")
    val surface by animateColorAsState(
        when (mode) {
            CellMode.Charging -> accent.soft
            CellMode.Draining -> lerp(accent.main, accent.soft, 0.35f)
            CellMode.Health -> accent.main
            CellMode.Usage -> accent.main
        },
        tween(BrDurations.Linger, easing = BrMotion.Calm), label = "cellTop",
    )
    val middle by animateColorAsState(
        accent.main,
        tween(BrDurations.Linger, easing = BrMotion.Calm), label = "cellMid",
    )
    // The floor stays green: a third of the way to the deep tone, not all the way to near-black.
    val floor = lerp(accent.main, accent.deep, 0.45f)
    val partner = accent.partner
    val liquidMode = mode == CellMode.Charging || mode == CellMode.Draining
    // Full: the liquid rises to the brim, the surface goes flat, and a band of light climbs through it instead.
    val full = liquidMode && fill >= 0.995f
    val sheenOn = animateFloatAsState(if (full && !reduced) 1f else 0f, tween(BrDurations.Linger), label = "sheenOn")
    val bubbles = animateFloatAsState(if (mode == CellMode.Charging && !reduced) 1f else 0f, tween(BrDurations.Linger), label = "bubbles")
    // Charging swells and hurries the surface; draining keeps it gentle. Both ease, never jump.
    val swell = animateFloatAsState(
        when { full -> 0f; mode == CellMode.Charging -> 1f; else -> 0.7f },
        tween(BrDurations.Linger), label = "swell",
    )
    val pace = animateFloatAsState(if (mode == CellMode.Charging) 0.42f else 0.22f, tween(BrDurations.Linger), label = "pace")

    // Wave phase (in cycles) and bubble flow, read only in draw, so a frame never recomposes anything.
    val wave = remember { mutableFloatStateOf(0f) }
    val sheen = remember { mutableFloatStateOf(0f) }
    val flow = remember { mutableFloatStateOf(0f) }
    val ma by rememberUpdatedState(currentMa)
    val moving = !reduced && !ghost && mode != CellMode.Usage
    LaunchedEffect(moving) {
        if (!moving) return@LaunchedEffect
        var last = withFrameNanos { it }
        while (true) {
            withFrameNanos { now ->
                val dt = ((now - last) / 1e9f).coerceAtMost(0.1f)
                last = now
                wave.floatValue += dt * pace.value
                if (sheenOn.value > 0f) sheen.floatValue += dt
                flow.floatValue += dt * if (bubbles.value > 0f) (0.12f + abs(ma()) / 3500f).coerceAtMost(1.1f) else 0.05f
            }
        }
    }

    // Charging and draining keep 7% headroom so even a full battery shows its moving surface. Health stays exact,
    // because there the gap at the top means lost capacity.
    val headroom by animateFloatAsState(if (liquidMode && !full) 0.93f else 1f, BrMotion.glide(), label = "headroom")

    val shape = RoundedCornerShape(CellRadius)
    val hatch = colors.textPrimary.copy(alpha = 0.07f)
    val hatchEdge = colors.textPrimary.copy(alpha = 0.28f)
    val ghostFill = colors.surfaceHigh
    val ghostEdge = colors.textPrimary.copy(alpha = 0.32f)
    val bubble = colors.textPrimary
    val shine = accent.soft

    Box(modifier.semantics { contentDescription = description }) {
        Box(
            Modifier
                .fillMaxSize()
                .clip(shape)
                .background(colors.surface)
                .rim(shape),
        ) {
            Canvas(Modifier.fillMaxSize()) {
                val h = size.height
                val topY = h * (1f - level.value * headroom)
                if (mode == CellMode.Health && lost > 0f) drawLost(lost, hatch, hatchEdge)
                if (ghost) {
                    drawGhost(topY, ghostFill, ghostEdge)
                } else if (level.value < 0.005f) {
                    // Empty: draw nothing, or the wave's swing would leave a sliver under the floor.
                } else if (mode == CellMode.Usage && bands.isNotEmpty()) {
                    drawBands(bands, level.value, surface)
                } else {
                    val amp = 4.5.dp.toPx() * swell.value
                    val t = wave.floatValue
                    // Back wave: lighter, a little higher, longer, drifting the other way.
                    drawPath(wavePath(topY - amp * 0.6f, amp * 0.85f, 0.85f, -t * 0.8f + 0.35f), surface.copy(alpha = 0.38f))
                    // Front wave: the liquid itself.
                    val front = wavePath(topY, amp, 1.15f, t)
                    drawPath(front, Brush.verticalGradient(listOf(surface, middle, floor), startY = topY - amp, endY = h))
                    clipPath(front) {
                        // Light inside the liquid, like Bedrock's aura: the partner hue from the top corner and a
                        // lift of the main hue low on the other side. Colour inside the surface, never around it.
                        drawRect(Brush.radialGradient(listOf(partner.copy(alpha = 0.42f), Color.Transparent),
                            center = Offset(size.width * 0.95f, topY + size.width * 0.15f), radius = size.width * 1.1f))
                        drawRect(Brush.radialGradient(listOf(surface.copy(alpha = 0.30f), Color.Transparent),
                            center = Offset(size.width * 0.1f, h * 0.92f), radius = size.width * 0.9f))
                        drawParticles(topY, flow.floatValue, bubble, if (bubbles.value > 0f) 1f - bubbles.value else 1f)
                    }
                    if (bubbles.value > 0f) drawBubbles(topY, flow.floatValue, bubbles.value, bubble)
                    if (sheenOn.value > 0f) drawSheen(sheen.floatValue, sheenOn.value, shine)
                }
                if (!ghost) drawGlass(bubble)
            }
            Box(
                Modifier
                    .fillMaxWidth()
                    .layout { m, c ->
                        val p = m.measure(c.copy(minHeight = 0))
                        layout(c.maxWidth, c.maxHeight) {
                            val surfaceY = c.maxHeight * (1f - level.value * headroom)
                            val gap = 10.dp.roundToPx()
                            // Above the surface when there's room, otherwise just inside it.
                            val y = (surfaceY - p.height - gap).roundToInt()
                                .let { if (it < gap) (surfaceY + gap).roundToInt() else it }
                                .coerceIn(gap, c.maxHeight - p.height - gap)
                            p.place(0, y)
                        }
                    },
                contentAlignment = Alignment.Center,
            ) { label() }
        }
    }
}

/** A filled sine surface: [cycles] crests across the cell, shifted by [phase] (in cycles). */
private fun DrawScope.wavePath(topY: Float, amp: Float, cycles: Float, phase: Float): Path {
    val w = size.width
    val path = Path()
    path.moveTo(0f, size.height)
    val steps = 40
    for (i in 0..steps) {
        val x = w * i / steps
        val y = topY + amp * sin((x / w * cycles + phase) * 2f * PI.toFloat())
        path.lineTo(x, y)
    }
    path.lineTo(w, size.height)
    path.close()
    return path
}

/** Fourteen bubbles with fixed lanes and sizes; only their height changes, with [flow]. */
private fun DrawScope.drawBubbles(topY: Float, flow: Float, alpha: Float, tint: Color) {
    val h = size.height
    val span = (h - topY - 12.dp.toPx()).coerceAtLeast(0f)
    if (span <= 0f) return
    for (i in 0 until 14) {
        val seed = i * 0.6180339f
        val lane = (seed % 1f)
        val x = 14.dp.toPx() + lane * (size.width - 28.dp.toPx())
        val r = (1.6f + (i * 37 % 7) / 2.4f).dp.toPx()
        val speed = 0.7f + (i * 53 % 10) / 16f
        val p = ((flow * speed + seed * 1.7f) % 1f)
        val y = h - 6.dp.toPx() - p * span
        // Fade in near the floor and out just under the surface.
        val a = alpha * 0.55f * (p / 0.15f).coerceAtMost(1f) * ((1f - p) / 0.2f).coerceAtMost(1f)
        drawCircle(tint.copy(alpha = a), r, Offset(x + sin((flow * 3 + i) * 1.3f) * 2.dp.toPx(), y))
    }
}

/**
 * The full-battery moment: a soft band of light rises from the floor to the brim over 2.6 s on the house curve, then
 * rests 1.4 s before the next. Two fainter vertical streaks ride up with it, so it reads as rising, not just fading.
 */
private fun DrawScope.drawSheen(t: Float, strength: Float, tint: Color) {
    val cycle = 4f
    val p = (t % cycle) / 2.6f
    if (p >= 1f) return
    val eased = 1f - (1f - p) * (1f - p) * (1f - p)
    val h = size.height
    val band = h * 0.42f
    val center = h + band / 2 - eased * (h + band)
    // Fade in from the floor and out at the brim.
    val a = strength * (p / 0.15f).coerceAtMost(1f) * ((1f - p) / 0.25f).coerceAtMost(1f)
    drawRect(
        Brush.verticalGradient(
            listOf(Color.Transparent, tint.copy(alpha = 0.30f * a), Color.Transparent),
            startY = center - band / 2, endY = center + band / 2,
        ),
    )
    val streak = Brush.verticalGradient(
        listOf(Color.Transparent, tint.copy(alpha = 0.22f * a), Color.Transparent),
        startY = center - band * 0.8f, endY = center + band * 0.3f,
    )
    listOf(0.3f, 0.68f).forEach { x ->
        drawLine(streak, Offset(size.width * x, center - band * 0.8f), Offset(size.width * x, center + band * 0.3f), 2.dp.toPx(),
            cap = androidx.compose.ui.graphics.StrokeCap.Round)
    }
}

/** Glass: a soft vertical reflection near the left edge, and level marks every 10% on the right. */
private fun DrawScope.drawGlass(ink: Color) {
    val x = size.width * 0.16f
    val w = size.width * 0.09f
    drawRect(
        Brush.horizontalGradient(listOf(Color.Transparent, ink.copy(alpha = 0.10f), Color.Transparent), startX = x, endX = x + w),
        topLeft = Offset(x, size.height * 0.04f), size = Size(w, size.height * 0.92f),
    )
    for (i in 1..9) {
        val y = size.height * (1f - i / 10f)
        val len = (if (i == 5) 12 else 6).dp.toPx()
        drawLine(ink.copy(alpha = if (i == 5) 0.30f else 0.18f), Offset(size.width - 8.dp.toPx() - len, y), Offset(size.width - 8.dp.toPx(), y),
            1.dp.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round)
    }
}

/** Fine specks drifting up through still liquid, so it reads as liquid even when nothing's charging. */
private fun DrawScope.drawParticles(topY: Float, flow: Float, ink: Color, strength: Float) {
    if (strength <= 0f) return
    val span = (size.height - topY).coerceAtLeast(0f)
    for (i in 0 until 10) {
        val seed = (i * 0.7548777f) % 1f
        val x = size.width * (0.12f + seed * 0.76f)
        val p = ((flow * (0.6f + (i % 4) * 0.15f) + seed * 2.3f) % 1f)
        val y = size.height - p * span
        val a = strength * 0.22f * (p / 0.2f).coerceAtMost(1f) * ((1f - p) / 0.2f).coerceAtMost(1f)
        drawCircle(ink.copy(alpha = a), (1f + (i % 3) * 0.5f).dp.toPx(), Offset(x + sin(flow * 4 + i) * 3.dp.toPx(), y))
    }
}

/** A placeholder liquid: flat, with a dashed surface line. */
private fun DrawScope.drawGhost(topY: Float, fill: Color, edge: Color) {
    drawRect(fill, Offset(0f, topY), Size(size.width, size.height - topY))
    drawLine(edge, Offset(0f, topY), Offset(size.width, topY), 1.dp.toPx(),
        pathEffect = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 5.dp.toPx())))
}

/** The capacity lost since new: diagonal hatching from the top down, ending in a dashed line. */
private fun DrawScope.drawLost(lost: Float, hatch: Color, edge: Color) {
    val bandH = size.height * lost.coerceIn(0f, 1f)
    clipRect(bottom = bandH) {
        val step = 9.dp.toPx()
        var x = -size.height
        while (x < size.width) {
            drawLine(hatch, Offset(x, bandH + 4f), Offset(x + bandH + 8f, -4f), strokeWidth = 3.dp.toPx())
            x += step
        }
    }
    drawLine(edge, Offset(0f, bandH), Offset(size.width, bandH), 1.dp.toPx(),
        pathEffect = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 5.dp.toPx())))
}

/** Today's use as layers, bottom up, each a thin step lighter than the one below. */
private fun DrawScope.drawBands(bands: List<Band>, total: Float, top: Color) {
    val h = size.height
    val sum = bands.sumOf { it.fraction.toDouble() }.toFloat().takeIf { it > 0f } ?: return
    var y = h
    val gap = 2.dp.toPx()
    bands.forEach { b ->
        val bh = h * total * (b.fraction / sum)
        drawRect(b.color, Offset(0f, y - bh), Size(size.width, (bh - gap).coerceAtLeast(0f)))
        y -= bh
    }
    drawLine(top, Offset(0f, y), Offset(size.width, y), 2.dp.toPx())
}

/** True when the system's animations are off; the cell then holds still. */
@Composable
fun rememberReducedMotion(): Boolean {
    val context = LocalContext.current
    return remember {
        Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
    }
}


package dev.redfox.thunder.ui.kit

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import dev.redfox.bedrock.components.BrIconButton
import dev.redfox.bedrock.components.IconButtonVariant
import dev.redfox.bedrock.components.BrLargeTitle
import dev.redfox.bedrock.components.BrTopBar
import dev.redfox.bedrock.components.rememberTopBarCollapse
import dev.redfox.bedrock.components.topBarClearance
import dev.redfox.bedrock.effects.glassSource
import dev.redfox.bedrock.effects.pressable
import dev.redfox.bedrock.motion.revealOnEnter
import dev.redfox.bedrock.navigation.brNavClearance
import dev.redfox.bedrock.theme.BedrockTheme
import dev.redfox.bedrock.theme.BrSpacing
import dev.redfox.thunder.R
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * The frame every cell tab shares: Bedrock's large title at the top of the scrolling page, and a frosted top bar
 * (with settings at the end) that takes over the title once it scrolls away, so nothing runs under the clock.
 */
@Composable
fun TabPage(
    title: String,
    onSettings: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val scroll = rememberScrollState()
    val collapse = rememberTopBarCollapse(scroll)
    Box(modifier.fillMaxSize()) {
        Column(
            Modifier
                .fillMaxSize()
                .glassSource()
                .verticalScroll(scroll)
                .padding(top = topBarClearance(), bottom = brNavClearance()),
        ) {
            BrLargeTitle(title, collapse)
            Column(Modifier.padding(horizontal = BrSpacing.Gutter), content = content)
        }
        BrTopBar(
            title = title,
            collapse = collapse,
            actions = {
                BrIconButton(
                    icon = painterResource(R.drawable.ic_settings),
                    contentDescription = "Settings",
                    onClick = onSettings,
                    variant = IconButtonVariant.Plain,
                )
            },
        )
    }
}

/** The cell on the left, four readouts stacked beside it. */
@Composable
fun CellRow(
    cell: @Composable (Modifier) -> Unit,
    readouts: @Composable ColumnScope.() -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().height(300.dp).revealOnEnter(1),
        horizontalArrangement = Arrangement.spacedBy(BrSpacing.XL),
    ) {
        cell(Modifier.width(112.dp).fillMaxHeight())
        Column(
            Modifier.weight(1f).fillMaxHeight(),
            verticalArrangement = Arrangement.SpaceBetween,
            content = readouts,
        )
    }
}

/** A label over a large tabular number and its unit. Tappable when it leads to a graph. */
@Composable
fun Readout(
    label: String,
    value: String,
    unit: String = "",
    accentLabel: Boolean = false,
    onClick: (() -> Unit)? = null,
) {
    val colors = BedrockTheme.colors
    val type = BedrockTheme.typography
    Column(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 44.dp)
            .then(if (onClick != null) Modifier.pressable(pressedScale = 0.97f, onClick = onClick) else Modifier)
            .semantics(mergeDescendants = true) {},
    ) {
        Text(label, style = type.labelSmall, color = if (accentLabel) colors.accentSoft else colors.textSecondary)
        Row(verticalAlignment = Alignment.Bottom) {
            Text(value, style = type.figureLarge, color = colors.textPrimary)
            if (unit.isNotEmpty()) {
                Text(
                    " $unit", style = type.body, color = colors.textSecondary,
                    modifier = Modifier.padding(bottom = 3.dp),
                )
            }
        }
    }
}

/** The big percentage inside the cell. */
@Composable
fun CellLabel(value: String, unit: String = "%") {
    val colors = BedrockTheme.colors
    val type = BedrockTheme.typography
    // The numeral for the level; long values (a mAh total) drop to figureLarge so they fit the cell.
    val long = value.length + unit.length > 4
    val style = if (long) type.headline else type.figureLarge
    Row(verticalAlignment = Alignment.Bottom) {
        Text(value, style = style, color = colors.textPrimary, maxLines = 1, softWrap = false)
        // The unit never outgrows its number: small beside a long value, headline beside the big level.
        Text(
            unit, style = if (long) type.caption else type.headline, color = colors.textSecondary, maxLines = 1, softWrap = false,
            modifier = Modifier.padding(bottom = if (long) 2.dp else 4.dp, start = if (long) 3.dp else 1.dp),
        )
    }
}

/** A short note inside an empty cell, in place of a number. */
@Composable
fun CellNote(text: String) {
    Text(
        text, style = BedrockTheme.typography.labelSmall, color = BedrockTheme.colors.textSecondary,
        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        modifier = Modifier.padding(horizontal = BrSpacing.M),
    )
}

/** The sentence under the cell. Write it with [emph] around the numbers that matter. */
@Composable
fun Sentence(text: AnnotatedString, modifier: Modifier = Modifier) {
    val colors = BedrockTheme.colors
    Text(
        text,
        style = BedrockTheme.typography.body,
        color = colors.textSecondary,
        modifier = modifier.fillMaxWidth().padding(top = BrSpacing.XL, end = BrSpacing.L).revealOnEnter(2),
    )
}

/** Builds a sentence where `*starred*` parts are set in the primary text colour. */
@Composable
fun sentence(raw: String): AnnotatedString {
    val strong = BedrockTheme.colors.textPrimary
    return buildAnnotatedString {
        // A number keeps its unit on the same line ("412 mAh", "7.5 W").
        NumberUnit.replace(raw, "$1\u00A0").split("*").forEachIndexed { i, part ->
            if (i % 2 == 1) withStyle(SpanStyle(color = strong, fontWeight = FontWeight.Medium)) { append(part) } else append(part)
        }
    }
}

private val NumberUnit = Regex("""(\d\*?) (?=\*?[a-zA-Z%°])""")

/** A quiet section title between groups. */
@Composable
fun Section(title: String) {
    Text(
        title,
        style = BedrockTheme.typography.label,
        color = BedrockTheme.colors.textPrimary,
        modifier = Modifier.padding(start = BrSpacing.XS, top = BrSpacing.Section, bottom = BrSpacing.M),
    )
}

/**
 * A line over time, drawn edge to edge. A dashed line marks [zero] when it's in range. Drag (or press) along it to
 * read any moment; [describe] turns an index into the text shown while scrubbing.
 */
@Composable
fun LiveGraph(
    values: List<Float>,
    color: Color,
    modifier: Modifier = Modifier,
    zero: Float? = null,
    describe: (Int) -> String,
) {
    val colors = BedrockTheme.colors
    val type = BedrockTheme.typography
    var scrub by remember { mutableStateOf<Float?>(null) }
    val faint = colors.textPrimary.copy(alpha = 0.14f)
    val line = colors.textSecondary
    Column(modifier) {
        Box(Modifier.fillMaxWidth().height(22.dp)) {
            val i = scrub?.let { x -> if (values.size < 2) null else (x * (values.size - 1)).roundToInt().coerceIn(0, values.size - 1) }
            if (i != null) Text(describe(i), style = type.caption, color = colors.textPrimary)
            else if (values.isNotEmpty()) Text(describe(values.size - 1), style = type.caption, color = colors.textSecondary)
        }
        Canvas(
            Modifier
                .fillMaxWidth()
                .height(160.dp)
                .semantics { contentDescription = if (values.isEmpty()) "No readings yet" else describe(values.size - 1) }
                .pointerInput(values.size) {
                    detectTapGestures(onPress = {
                        scrub = (it.x / size.width).coerceIn(0f, 1f)
                        tryAwaitRelease()
                        scrub = null
                    })
                }
                .pointerInput(values.size) {
                    // Sideways only, so a vertical swipe that starts on the graph still scrolls the page.
                    detectHorizontalDragGestures(
                        onDragStart = { scrub = (it.x / size.width).coerceIn(0f, 1f) },
                        onDragEnd = { scrub = null },
                        onDragCancel = { scrub = null },
                    ) { change, _ -> scrub = (change.position.x / size.width).coerceIn(0f, 1f) }
                },
        ) {
            if (values.size < 2) return@Canvas
            var lo = values.min()
            var hi = values.max()
            if (zero != null) { lo = min(lo, zero); hi = max(hi, zero) }
            if (hi - lo < 1e-3f) { hi += 1f; lo -= 1f }
            val pad = (hi - lo) * 0.12f
            lo -= pad; hi += pad
            fun y(v: Float) = size.height * (1f - (v - lo) / (hi - lo))
            val step = size.width / (values.size - 1)
            val path = Path()
            values.forEachIndexed { i, v -> if (i == 0) path.moveTo(0f, y(v)) else path.lineTo(i * step, y(v)) }
            val base = zero?.let { y(it) } ?: size.height
            val area = Path().apply { addPath(path); lineTo(size.width, base); lineTo(0f, base); close() }
            drawPath(area, Brush.verticalGradient(listOf(color.copy(alpha = 0.26f), color.copy(alpha = 0f))))
            if (zero != null) {
                drawLine(faint, Offset(0f, y(zero)), Offset(size.width, y(zero)), 1.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 5.dp.toPx())))
            }
            drawPath(path, color, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
            drawCircle(color, 3.5.dp.toPx(), Offset(size.width, y(values.last())))
            scrub?.let { s ->
                val x = s * size.width
                drawLine(line, Offset(x, 0f), Offset(x, size.height), 1.dp.toPx())
                val i = (s * (values.size - 1)).roundToInt().coerceIn(0, values.size - 1)
                drawCircle(colors.ink, 4.dp.toPx(), Offset(i * step, y(values[i])))
            }
        }
    }
}


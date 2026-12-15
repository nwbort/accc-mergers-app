package fyi.mergers.app.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.foundation.background
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import fyi.mergers.app.data.DecisionTimes
import fyi.mergers.app.ui.theme.chartColors
import fyi.mergers.app.ui.theme.outcomeSliceColor
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle as DateTextStyle
import java.util.Locale
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.roundToInt

/*
 * The decision-times screen's charts, drawn on a Compose Canvas rather than
 * through a chart library: three small shapes (a stepped curve, a two-axis
 * line chart, a ring) the theme's colours and motion can reach directly.
 * Each says in words what it shows: a curve or trend carries a summary for a
 * screen reader, and the reading above it (which a tap or a drag along the
 * chart moves) is ordinary text; a ring's legend lists every count.
 */

// Three-letter months ("Sep", not en-AU's "Sept"), so the axis stays even.
private val MONTHS = Locale.UK

/** "Nov 2026" for "2026-11". */
internal fun monthName(label: String, withYear: Boolean = true): String =
    runCatching {
        val ym = YearMonth.parse(label)
        if (withYear) ym.format(DateTimeFormatter.ofPattern("MMM yyyy", MONTHS)).replace("Sept", "Sep")
        else ym.month.getDisplayName(DateTextStyle.SHORT, MONTHS).take(3)
    }.getOrDefault(label)

/** A tidy axis top at or above [v] that splits into four whole quarters: 4, 8, 12, 20, 40, 60 … */
private fun niceCeil(v: Double): Double {
    if (v <= 0) return 4.0
    val steps = listOf(4.0, 8.0, 12.0, 16.0, 20.0, 40.0, 60.0, 80.0, 100.0, 120.0, 160.0, 200.0)
    return steps.firstOrNull { it >= v } ?: (ceil(v / 200) * 200)
}

/** The reveal a chart plays the first time it shows [key]: the theme's slow effects spec. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun rememberReveal(key: Any?): Float {
    val progress = remember(key) { Animatable(0f) }
    val spec = MaterialTheme.motionScheme.slowEffectsSpec<Float>()
    LaunchedEffect(key) { progress.animateTo(1f, spec) }
    return progress.value
}

private fun DrawScope.label(
    measurer: TextMeasurer,
    text: String,
    style: TextStyle,
    at: Offset,
    alignX: Float = 0f,
    alignY: Float = 0f,
) {
    val layout = measurer.measure(text, style)
    val x = (at.x - layout.size.width * alignX).coerceIn(0f, max(0f, size.width - layout.size.width))
    drawText(layout, topLeft = Offset(x, at.y - layout.size.height * alignY))
}

private val dashed = PathEffect.dashPathEffect(floatArrayOf(10f, 8f))

/**
 * "Share of matters concluded by day N": the window's curve, stepped (it
 * jumps at each duration and holds flat until the next), against the
 * statutory [deadline] and the window's [median]. The reading above it
 * starts at the deadline; a tap or a drag along the chart reads the curve
 * there instead, with a tick each time it crosses a step.
 */
@Composable
fun StepCurveChart(
    curve: List<DecisionTimes.Step>,
    median: Double?,
    deadline: Int,
    color: Color,
    noun: String,
    modifier: Modifier = Modifier,
) {
    val colors = chartColors()
    val ink = MaterialTheme.colorScheme.onSurfaceVariant
    val measurer = rememberTextMeasurer()
    val axisStyle = MaterialTheme.typography.labelSmall.copy(color = ink)
    val haptics = LocalHapticFeedback.current
    val reveal = rememberReveal(curve)
    var picked by remember(curve) { mutableStateOf<Int?>(null) }
    val day = picked ?: deadline
    val step = DecisionTimes.at(curve, day)
    val last = curve.lastOrNull()?.day ?: 0
    val maxX = max(last, deadline) + 2
    val by = DecisionTimes.at(curve, deadline)
    val half = curve.firstOrNull { it.share >= 50 }
    val ninety = curve.firstOrNull { it.share >= 90 }
    val summary = buildString {
        append("Share of ${by?.total ?: 0} $noun concluded by business day. ")
        half?.let { append("Half by day ${it.day}. ") }
        ninety?.let { append("90% by day ${it.day}. ") }
        by?.let { append("${pct(it.share)} by the day $deadline deadline. ") }
        append("All by day $last.")
    }

    Column(modifier) {
        Text(
            buildString {
                append("By business day $day: ")
                append(step?.let { "${pct(it.share)} (${it.count} of ${it.total})" } ?: "none")
                if (picked == null) append(" · the deadline")
            },
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium,
        )
        Spacer(Modifier.height(8.dp))
        Canvas(
            Modifier
                .fillMaxWidth()
                .height(200.dp)
                .semantics { contentDescription = summary }
                .pointerInput(curve) {
                    val left = 40.dp.toPx()
                    val right = size.width - 8.dp.toPx()
                    fun pick(x: Float) {
                        val d = ((x - left) / (right - left) * maxX).roundToInt().coerceIn(0, maxX)
                        val before = picked?.let { DecisionTimes.at(curve, it) }
                        picked = d
                        if (before != null && before != DecisionTimes.at(curve, d)) {
                            haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                        }
                    }
                    detectTapGestures { pick(it.x) }
                }
                .pointerInput(curve) {
                    val left = 40.dp.toPx()
                    val right = size.width - 8.dp.toPx()
                    detectHorizontalDragGestures { change, _ ->
                        change.consume()
                        val d = ((change.position.x - left) / (right - left) * maxX).roundToInt().coerceIn(0, maxX)
                        val before = picked?.let { DecisionTimes.at(curve, it) }
                        picked = d
                        if (before != DecisionTimes.at(curve, d)) haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                    }
                },
        ) {
            val plot = Rect(40.dp.toPx(), 6.dp.toPx(), size.width - 8.dp.toPx(), size.height - 20.dp.toPx())
            fun x(d: Number) = plot.left + d.toFloat() / maxX * plot.width
            fun y(share: Double) = plot.bottom - (share / 100.0).toFloat() * plot.height

            // Grid and the share axis.
            listOf(0.0, 25.0, 50.0, 75.0, 100.0).forEach { s ->
                drawLine(colors.grid, Offset(plot.left, y(s)), Offset(plot.right, y(s)), 1.dp.toPx())
                label(measurer, "${s.toInt()}%", axisStyle, Offset(0f, y(s)), alignY = 0.5f)
            }
            // The day axis.
            val tick = when {
                maxX <= 40 -> 5
                maxX <= 80 -> 10
                else -> 20
            }
            (0..maxX step tick).forEach { d ->
                label(measurer, "$d", axisStyle, Offset(x(d), plot.bottom + 4.dp.toPx()), alignX = 0.5f)
            }

            // The deadline and the median, dashed.
            drawLine(colors.deadline, Offset(x(deadline), plot.top), Offset(x(deadline), plot.bottom), 1.5.dp.toPx(), pathEffect = dashed)
            label(
                measurer, "BD $deadline", axisStyle.copy(color = colors.deadline, fontWeight = FontWeight.Medium),
                // Left of the line: the deadline sits near the right edge.
                Offset(x(deadline) - 4.dp.toPx(), plot.bottom - 4.dp.toPx()), alignX = 1f, alignY = 1f,
            )
            median?.let { m ->
                drawLine(colors.median, Offset(x(m), plot.top), Offset(x(m), plot.bottom), 1.5.dp.toPx(), pathEffect = dashed)
            }

            // The curve itself, revealed from the left.
            val path = Path().apply {
                moveTo(x(0), y(0.0))
                curve.zipWithNext().forEach { (a, b) ->
                    lineTo(x(b.day), y(a.share))
                    lineTo(x(b.day), y(b.share))
                }
                lineTo(x(maxX), y(curve.lastOrNull()?.share ?: 0.0))
            }
            val fill = Path().apply {
                addPath(path)
                lineTo(x(maxX), plot.bottom)
                lineTo(x(0), plot.bottom)
                close()
            }
            clipRect(right = plot.left + plot.width * reveal) {
                drawPath(fill, color.copy(alpha = 0.12f))
                drawPath(path, color, style = Stroke(2.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
            }

            // Where the reading is.
            step?.let { s ->
                drawLine(ink.copy(alpha = 0.5f), Offset(x(day), plot.top), Offset(x(day), plot.bottom), 1.dp.toPx())
                drawCircle(color, 5.dp.toPx(), Offset(x(day), y(s.share)))
                drawCircle(Color.White, 2.dp.toPx(), Offset(x(day), y(s.share)))
            }
        }
        Spacer(Modifier.height(8.dp))
        Legend(
            buildList {
                add(LegendItem("Share concluded", color, line = true))
                median?.let { add(LegendItem("Median, ${median(it)} BD", colors.median, line = true, dashed = true)) }
                add(LegendItem("Deadline, BD $deadline", colors.deadline, line = true, dashed = true))
            },
        )
    }
}

private fun pct(v: Double): String = if (v % 1.0 == 0.0) "${v.toInt()}%" else "%.1f%%".format(v)

/** One key under a chart: a dot, or a line (dashed if [dashed]), and its words. */
data class LegendItem(val label: String, val color: Color, val line: Boolean = false, val dashed: Boolean = false)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun Legend(items: List<LegendItem>, modifier: Modifier = Modifier) {
    FlowRow(
        modifier,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        items.forEach { item ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (item.line) {
                    Canvas(Modifier.size(width = 18.dp, height = 10.dp)) {
                        drawLine(
                            item.color, Offset(0f, size.height / 2), Offset(size.width, size.height / 2), 2.5.dp.toPx(),
                            cap = StrokeCap.Round,
                            pathEffect = if (item.dashed) PathEffect.dashPathEffect(floatArrayOf(6f, 6f)) else null,
                        )
                    }
                } else {
                    Box(Modifier.size(10.dp).background(item.color, CircleShape))
                }
                Spacer(Modifier.width(6.dp))
                Text(item.label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

/**
 * Median business days to decide by decision month, phase 1 and waivers,
 * over the notifications still open at each month's end (shaded, on its own
 * axis at the right). The reading above starts at the latest month; a tap or
 * a drag moves it.
 */
@Composable
fun TrendChart(months: List<DecisionTimes.Month>, modifier: Modifier = Modifier) {
    if (months.isEmpty()) return
    val colors = chartColors()
    val ink = MaterialTheme.colorScheme.onSurfaceVariant
    val measurer = rememberTextMeasurer()
    val axisStyle = MaterialTheme.typography.labelSmall.copy(color = ink)
    val haptics = LocalHapticFeedback.current
    val reveal = rememberReveal(months)
    var picked by remember(months) { mutableStateOf<Int?>(null) }
    val at = (picked ?: months.lastIndex).coerceIn(0, months.lastIndex)
    val m = months[at]

    val daysTop = niceCeil(months.maxOf { max(it.notifications.median ?: 0.0, it.waivers.median ?: 0.0) })
    val caseTop = niceCeil(months.maxOf { it.caseload ?: 0 }.toDouble())
    val summary = buildString {
        append("Median business days to decide, ${monthName(months.first().label)} to ${monthName(months.last().label)}. ")
        months.forEach { mo ->
            append("${monthName(mo.label)}: phase 1 ${mo.notifications.median?.let { median(it) } ?: "not reported"}, ")
            append("waivers ${mo.waivers.median?.let { median(it) } ?: "not reported"}")
            mo.caseload?.let { append(", $it open") }
            append(". ")
        }
    }

    Column(modifier) {
        Text(monthName(m.label), style = MaterialTheme.typography.titleSmall)
        Text(
            buildString {
                append("Phase 1 ${m.notifications.median?.let { "${median(it)} BD" } ?: "—"} (${m.notifications.count} decided)")
                append(" · Waivers ${m.waivers.median?.let { "${median(it)} BD" } ?: "—"} (${m.waivers.count})")
                m.caseload?.let { append(" · $it open") }
            },
            style = MaterialTheme.typography.bodySmall,
            color = ink,
        )
        Spacer(Modifier.height(8.dp))
        Canvas(
            Modifier
                .fillMaxWidth()
                .height(220.dp)
                .clipToBounds()
                .semantics { contentDescription = summary }
                .pointerInput(months) {
                    val left = 28.dp.toPx()
                    val right = size.width - 32.dp.toPx()
                    val slot = (right - left) / months.size
                    detectTapGestures { picked = ((it.x - left) / slot).toInt().coerceIn(0, months.lastIndex) }
                }
                .pointerInput(months) {
                    val left = 28.dp.toPx()
                    val right = size.width - 32.dp.toPx()
                    val slot = (right - left) / months.size
                    detectHorizontalDragGestures { change, _ ->
                        change.consume()
                        val i = ((change.position.x - left) / slot).toInt().coerceIn(0, months.lastIndex)
                        if (i != picked) haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                        picked = i
                    }
                },
        ) {
            val plot = Rect(28.dp.toPx(), 6.dp.toPx(), size.width - 32.dp.toPx(), size.height - 20.dp.toPx())
            val slot = plot.width / months.size
            fun x(i: Int) = plot.left + slot * (i + 0.5f)
            fun yDays(v: Double) = plot.bottom - (v / daysTop).toFloat() * plot.height
            fun yCase(v: Int) = plot.bottom - (v / caseTop).toFloat() * plot.height

            // Grid, with the days at the left and the caseload at the right.
            (0..4).forEach { k ->
                val f = k / 4.0
                val y = plot.bottom - f.toFloat() * plot.height
                drawLine(colors.grid, Offset(plot.left, y), Offset(plot.right, y), 1.dp.toPx())
                label(measurer, (daysTop * f).roundToInt().toString(), axisStyle, Offset(0f, y), alignY = 0.5f)
                label(
                    measurer, (caseTop * f).roundToInt().toString(), axisStyle.copy(color = colors.caseload),
                    Offset(size.width, y), alignX = 1f, alignY = 0.5f,
                )
            }
            // Month names, thinned out when they'd crowd.
            val widest = measurer.measure("May", axisStyle).size.width
            val every = max(1, ceil(widest * 1.6 / slot).toInt())
            months.forEachIndexed { i, mo ->
                if ((months.lastIndex - i) % every == 0) {
                    label(measurer, monthName(mo.label, withYear = false), axisStyle, Offset(x(i), plot.bottom + 4.dp.toPx()), alignX = 0.5f)
                }
            }

            clipRect(right = plot.left + plot.width * reveal) {
                // The open caseload, shaded.
                val case = months.mapIndexedNotNull { i, mo -> mo.caseload?.let { Offset(x(i), yCase(it)) } }
                if (case.size > 1) {
                    val line = Path().apply { case.forEachIndexed { i, p -> if (i == 0) moveTo(p.x, p.y) else lineTo(p.x, p.y) } }
                    val area = Path().apply {
                        addPath(line)
                        lineTo(case.last().x, plot.bottom)
                        lineTo(case.first().x, plot.bottom)
                        close()
                    }
                    drawPath(area, colors.caseload.copy(alpha = 0.16f))
                    drawPath(line, colors.caseload, style = Stroke(1.5.dp.toPx(), pathEffect = dashed))
                }
                // The two medians, bridging a month held back for a thin sample.
                series(months.map { it.waivers.median }, colors.waivers, ::x, ::yDays)
                series(months.map { it.notifications.median }, colors.phase1, ::x, ::yDays)
            }
            // The month being read.
            drawLine(ink.copy(alpha = 0.5f), Offset(x(at), plot.top), Offset(x(at), plot.bottom), 1.dp.toPx())
        }
        Spacer(Modifier.height(8.dp))
        Legend(
            listOf(
                LegendItem("Phase 1", colors.phase1, line = true),
                LegendItem("Waivers", colors.waivers, line = true),
                LegendItem("Open notifications (right)", colors.caseload, line = true, dashed = true),
            ),
        )
    }
}

private fun DrawScope.series(values: List<Double?>, color: Color, x: (Int) -> Float, y: (Double) -> Float) {
    val points = values.mapIndexedNotNull { i, v -> v?.let { Offset(x(i), y(it)) } }
    if (points.isEmpty()) return
    val path = Path().apply { points.forEachIndexed { i, p -> if (i == 0) moveTo(p.x, p.y) else lineTo(p.x, p.y) } }
    drawPath(path, color, style = Stroke(2.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
    points.forEach { drawCircle(color, 3.5.dp.toPx(), it) }
}

/**
 * A determinations ring: each outcome's slice in its status colour, the
 * total in the middle, and a legend that says every count in words.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun OutcomeRing(slices: List<Pair<String, Int>>, noun: Pair<String, String>, modifier: Modifier = Modifier, size: Dp = 112.dp) {
    val total = slices.sumOf { it.second }
    val reveal = rememberReveal(slices)
    val colors = slices.map { outcomeSliceColor(it.first) }
    val track = MaterialTheme.colorScheme.surfaceContainerHigh
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(size), contentAlignment = Alignment.Center) {
            Canvas(Modifier.size(size)) {
                val stroke = 16.dp.toPx()
                val box = Size(this.size.width - stroke, this.size.height - stroke)
                val topLeft = Offset(stroke / 2, stroke / 2)
                drawArc(track, 0f, 360f, false, topLeft, box, style = Stroke(stroke))
                // A small gap between slices, none for a ring of one.
                val gap = if (slices.size > 1) 3f else 0f
                var start = -90f
                slices.forEachIndexed { i, (_, n) ->
                    val sweep = 360f * n / total
                    val drawn = (sweep - gap).coerceAtLeast(0.8f) * reveal
                    drawArc(colors[i], start + gap / 2, drawn, false, topLeft, box, style = Stroke(stroke, cap = StrokeCap.Butt))
                    start += sweep
                }
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("$total", style = MaterialTheme.typography.titleLargeEmphasized)
                Text(if (total == 1) noun.first else noun.second, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Spacer(Modifier.width(16.dp))
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            slices.forEachIndexed { i, (label, n) ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(10.dp).background(colors[i], CircleShape))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        "$label · $n (${(n * 100.0 / total).roundToInt()}%)",
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        }
    }
}

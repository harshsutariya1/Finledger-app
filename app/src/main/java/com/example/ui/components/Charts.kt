package com.example.ui.components

import android.graphics.Paint
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import com.example.ui.theme.FinAmber
import com.example.ui.theme.FinBorder
import com.example.ui.theme.FinOnWhite
import com.example.ui.theme.FinSurface
import com.example.ui.theme.FinTextTertiary
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

data class DonutSlice(
    val label: String,
    val value: Double,
    val color: Color
)

@Composable
fun CategoryDonutChart(
    slices: List<DonutSlice>,
    modifier: Modifier = Modifier
) {
    val total = slices.sumOf { it.value }.coerceAtLeast(0.0001)
    val labelPaint = remember {
        Paint().apply {
            isAntiAlias = true
            textAlign = Paint.Align.CENTER
            textSize = 34f
            isFakeBoldText = true
            color = FinOnWhite.toArgb()
        }
    }

    val sweepProgress = remember { Animatable(0f) }
    val chartKey = remember(slices) { slices.map { "${it.label}:${it.value}" } }
    LaunchedEffect(chartKey) {
        sweepProgress.snapTo(0f)
        sweepProgress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = FinMotion.CHART_MS, easing = FastOutSlowInEasing)
        )
    }

    Box(
        modifier = modifier.size(220.dp),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val strokeWidth = 42.dp.toPx()
            val diameter = minOf(size.width, size.height) - strokeWidth
            val topLeft = Offset((size.width - diameter) / 2f, (size.height - diameter) / 2f)
            val arcSize = Size(diameter, diameter)

            if (slices.isEmpty() || slices.sumOf { it.value } <= 0.0) {
                drawArc(
                    color = FinBorder,
                    startAngle = 0f,
                    sweepAngle = 360f,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokeWidth)
                )
                return@Canvas
            }

            val progress = sweepProgress.value
            val maxAngle = 360f * progress
            var accumulated = 0f
            var startAngle = -90f
            val gapDegrees = if (slices.size > 1) 2.5f else 0f
            slices.forEach { slice ->
                val rawSweep = (slice.value / total * 360.0).toFloat()
                val visibleRaw = (maxAngle - accumulated).coerceIn(0f, rawSweep)
                if (visibleRaw > 0.5f) {
                    val sweep = (visibleRaw - gapDegrees).coerceAtLeast(1f)
                    drawArc(
                        color = slice.color,
                        startAngle = startAngle,
                        sweepAngle = sweep,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = strokeWidth, cap = StrokeCap.Butt)
                    )
                }

                val pct = (slice.value / total * 100.0)
                if (pct >= 12.0 && progress > 0.65f) {
                    val labelAlpha = ((progress - 0.65f) / 0.35f).coerceIn(0f, 1f)
                    labelPaint.alpha = (labelAlpha * 255).toInt()
                    val fullSweep = (rawSweep - gapDegrees).coerceAtLeast(1f)
                    val midAngleDeg = if (slices.size == 1) 90f else startAngle + fullSweep / 2f
                    val midRad = midAngleDeg * PI / 180.0
                    val r = diameter / 2f
                    val cx = size.width / 2f + (r * cos(midRad)).toFloat()
                    val cy = size.height / 2f + (r * sin(midRad)).toFloat() + (labelPaint.textSize * 0.35f)
                    drawContext.canvas.nativeCanvas.drawText(
                        String.format("%.1f%%", pct),
                        cx,
                        cy,
                        labelPaint
                    )
                }
                startAngle += rawSweep
                accumulated += rawSweep
            }
        }
    }
}

data class TrendPoint(
    val xLabel: String,
    val value: Double
)

@Composable
fun TrendsLineChart(
    points: List<TrendPoint>,
    lineColor: Color,
    projectionPoint: TrendPoint? = null,
    modifier: Modifier = Modifier
) {
    val axisPaint = remember {
        Paint().apply {
            isAntiAlias = true
            textSize = 28f
            color = FinTextTertiary.toArgb()
        }
    }

    val drawProgress = remember { Animatable(0f) }
    val seriesKey = remember(points, lineColor, projectionPoint) {
        Pair(lineColor, points.map { "${it.xLabel}:${it.value}" } + (projectionPoint?.value?.toString().orEmpty()))
    }
    LaunchedEffect(seriesKey) {
        drawProgress.snapTo(0f)
        drawProgress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = FinMotion.CHART_MS, easing = FastOutSlowInEasing)
        )
    }

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(220.dp)
    ) {
        val leftPad = 56.dp.toPx()
        val rightPad = 14.dp.toPx()
        val topPad = 16.dp.toPx()
        val bottomPad = 30.dp.toPx()

        val chartW = (size.width - leftPad - rightPad).coerceAtLeast(10f)
        val chartH = (size.height - topPad - bottomPad).coerceAtLeast(10f)

        val maxRaw = max(
            points.maxOfOrNull { it.value } ?: 0.0,
            projectionPoint?.value ?: 0.0
        )
        val yMax = if (maxRaw <= 0.0) 100.0 else maxRaw * 1.25

        // Horizontal dashed gridlines & Y-axis labels (5 steps)
        val steps = 5
        val dashEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 10f), 0f)
        for (i in 0..steps) {
            val fraction = i.toFloat() / steps
            val y = topPad + chartH * (1f - fraction)
            val labelVal = yMax * fraction
            if (i > 0) {
                drawLine(
                    color = FinBorder,
                    start = Offset(leftPad, y),
                    end = Offset(size.width - rightPad, y),
                    strokeWidth = 1.dp.toPx(),
                    pathEffect = dashEffect
                )
                axisPaint.textAlign = Paint.Align.RIGHT
                val txt = if (labelVal >= 1000) String.format("%.1fk", labelVal / 1000.0)
                else if (labelVal % 1.0 == 0.0) labelVal.toInt().toString()
                else String.format("%.1f", labelVal)
                drawContext.canvas.nativeCanvas.drawText(
                    txt,
                    leftPad - 8.dp.toPx(),
                    y + 9f,
                    axisPaint
                )
            }
        }

        // L-shaped axes
        drawLine(
            color = FinBorder,
            start = Offset(leftPad, topPad),
            end = Offset(leftPad, topPad + chartH),
            strokeWidth = 1.dp.toPx()
        )
        drawLine(
            color = FinBorder,
            start = Offset(leftPad, topPad + chartH),
            end = Offset(size.width - rightPad, topPad + chartH),
            strokeWidth = 1.dp.toPx()
        )

        if (points.isEmpty()) return@Canvas

        val totalSlots = if (projectionPoint != null) points.size else (points.size - 1).coerceAtLeast(1)
        fun xFor(index: Int): Float = leftPad + (index.toFloat() / totalSlots.toFloat()) * chartW
        fun yFor(value: Double): Float = topPad + chartH * (1f - (value / yMax).toFloat().coerceIn(0f, 1f))

        // Reveal line path & dots smoothly from left to right
        val revealRight = leftPad + (chartW + 8.dp.toPx()) * drawProgress.value
        clipRect(
            left = leftPad - 6.dp.toPx(),
            top = topPad - 8.dp.toPx(),
            right = revealRight,
            bottom = topPad + chartH + 8.dp.toPx()
        ) {
            // Line path
            val path = Path()
            points.forEachIndexed { idx, pt ->
                val x = xFor(idx)
                val y = yFor(pt.value)
                if (idx == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            drawPath(
                path = path,
                color = lineColor,
                style = Stroke(width = 2.2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
            )

            // Optional dotted amber projection segment
            if (projectionPoint != null && points.isNotEmpty()) {
                val last = points.last()
                val p1 = Offset(xFor(points.lastIndex), yFor(last.value))
                val p2 = Offset(xFor(points.size), yFor(projectionPoint.value))
                drawLine(
                    color = FinAmber,
                    start = p1,
                    end = p2,
                    strokeWidth = 2.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f), 0f)
                )
                drawCircle(color = FinSurface, radius = 4.dp.toPx(), center = p2)
                drawCircle(
                    color = FinAmber,
                    radius = 4.dp.toPx(),
                    center = p2,
                    style = Stroke(width = 2.dp.toPx())
                )
            }

            // Hollow data points (only draw every point when count <= 31)
            val dotRadius = if (points.size > 20) 3.dp.toPx() else 4.dp.toPx()
            points.forEachIndexed { idx, pt ->
                val center = Offset(xFor(idx), yFor(pt.value))
                val dotColor = if (projectionPoint != null && idx == points.lastIndex) FinAmber else lineColor
                drawCircle(color = FinSurface, radius = dotRadius, center = center)
                drawCircle(
                    color = dotColor,
                    radius = dotRadius,
                    center = center,
                    style = Stroke(width = 1.8.dp.toPx())
                )
            }
        }

        // Sparse X-axis labels
        axisPaint.textAlign = Paint.Align.CENTER
        val allLabels = if (projectionPoint != null) points + projectionPoint else points
        val labelStep = max(1, allLabels.size / 5)
        allLabels.forEachIndexed { idx, pt ->
            if (idx > 0 && (idx % labelStep == 0 || idx == allLabels.lastIndex)) {
                val x = xFor(idx)
                drawContext.canvas.nativeCanvas.drawText(
                    pt.xLabel,
                    x,
                    topPad + chartH + 22.dp.toPx(),
                    axisPaint
                )
            }
        }
    }
}

@Composable
fun DayWiseBarChart(
    points: List<TrendPoint>,
    barColor: Color,
    modifier: Modifier = Modifier
) {
    val axisPaint = remember {
        Paint().apply {
            isAntiAlias = true
            textSize = 26f
            color = FinTextTertiary.toArgb()
        }
    }

    val barProgress = remember { Animatable(0f) }
    val barsKey = remember(points, barColor) { Pair(barColor, points.map { "${it.xLabel}:${it.value}" }) }
    LaunchedEffect(barsKey) {
        barProgress.snapTo(0f)
        barProgress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = FinMotion.CHART_MS, easing = FastOutSlowInEasing)
        )
    }

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(170.dp)
    ) {
        val leftPad = 48.dp.toPx()
        val rightPad = 12.dp.toPx()
        val topPad = 14.dp.toPx()
        val bottomPad = 26.dp.toPx()

        val chartW = (size.width - leftPad - rightPad).coerceAtLeast(10f)
        val chartH = (size.height - topPad - bottomPad).coerceAtLeast(10f)
        val maxVal = (points.maxOfOrNull { it.value } ?: 0.0).let { if (it <= 0.0) 100.0 else it * 1.2 }

        // Y-axis top label & baseline
        axisPaint.textAlign = Paint.Align.RIGHT
        val topTxt = if (maxVal >= 1000) String.format("%.1fk", maxVal / 1000.0) else maxVal.toInt().toString()
        drawContext.canvas.nativeCanvas.drawText(topTxt, leftPad - 8.dp.toPx(), topPad + 10f, axisPaint)
        drawLine(
            color = FinBorder,
            start = Offset(leftPad, topPad + chartH),
            end = Offset(size.width - rightPad, topPad + chartH),
            strokeWidth = 1.dp.toPx()
        )
        drawLine(
            color = FinBorder,
            start = Offset(leftPad, topPad),
            end = Offset(size.width - rightPad, topPad),
            strokeWidth = 0.8.dp.toPx(),
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f), 0f)
        )

        if (points.isEmpty()) return@Canvas

        val slotW = chartW / points.size
        val barW = (slotW * 0.56f).coerceIn(4.dp.toPx(), 24.dp.toPx())
        val labelStep = max(1, points.size / 5)

        val count = points.size.coerceAtLeast(1)
        axisPaint.textAlign = Paint.Align.CENTER
        points.forEachIndexed { idx, pt ->
            val cx = leftPad + slotW * idx + slotW / 2f
            val staggerStart = (idx.toFloat() / count) * 0.35f
            val localProgress = ((barProgress.value - staggerStart) / (1f - staggerStart)).coerceIn(0f, 1f)
            val h = (pt.value / maxVal).toFloat().coerceIn(0f, 1f) * chartH * localProgress
            if (h > 1f) {
                drawRoundRect(
                    color = barColor,
                    topLeft = Offset(cx - barW / 2f, topPad + chartH - h),
                    size = Size(barW, h),
                    cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                )
            }
            if (idx % labelStep == 0 || idx == points.lastIndex) {
                drawContext.canvas.nativeCanvas.drawText(
                    pt.xLabel,
                    cx,
                    topPad + chartH + 20.dp.toPx(),
                    axisPaint
                )
            }
        }
    }
}

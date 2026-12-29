package com.mealzy.app.ui.chart

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.util.AttributeSet
import android.util.TypedValue
import android.view.MotionEvent
import android.view.View
import androidx.annotation.ColorRes
import androidx.core.content.ContextCompat
import androidx.core.graphics.withSave
import com.mealzy.app.R
import com.mealzy.app.domain.formatNumber
import com.mealzy.app.ui.common.Motion
import com.mealzy.app.ui.common.formatInt
import kotlin.math.abs
import kotlin.math.roundToInt

/** What a [ChartView] draws. A point without a value leaves a gap: it means "no data", not zero. */
data class ChartData(
    val style: Style,
    val points: List<Point>,
    @ColorRes val color: Int,
    /** Dashed line across the whole chart, explained under it. */
    val reference: Reference? = null
) {
    enum class Style { BARS, LINE }

    data class Point(
        /** Where the point is between the left (0) and right (1) edge. */
        val position: Float,
        val value: Double?,
        /** Shown when the point is chosen, e.g. "Mon, Dec 21 · 1,650 kcal". */
        val label: String,
        val axisLabel: String? = null
    )

    data class Reference(val value: Double, val label: String)
}

/** A small bar or line chart. Touching it shows the value of the nearest point. */
class ChartView @JvmOverloads constructor(
    context: Context, attrs: AttributeSet? = null
) : View(context, attrs) {

    private var data: ChartData? = null
    private var ticks = listOf(0.0, 1.0)
    private var tickLabels = ticks.map(::tickLabel)
    private var selected = -1

    private val plot = RectF()
    private val shape = RectF()
    private val path = Path()

    private fun color(id: Int) = ContextCompat.getColor(context, id)
    private fun dp(value: Float) = value * resources.displayMetrics.density
    private fun sp(value: Float) =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, value, resources.displayMetrics)

    private val axisText = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = color(R.color.mealzy_muted)
        textSize = sp(11f)
    }
    private val bubbleText = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = color(R.color.white)
        textSize = sp(12f)
        isFakeBoldText = true
        textAlign = Paint.Align.CENTER
    }
    private val bubble = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = color(R.color.mealzy_inverse) }
    private val grid = Paint().apply {
        color = color(R.color.mealzy_stroke)
        strokeWidth = dp(1f)
    }
    private val dashed = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = color(R.color.mealzy_muted)
        strokeWidth = dp(1.5f)
        style = Paint.Style.STROKE
        pathEffect = DashPathEffect(floatArrayOf(dp(6f), dp(4f)), 0f)
    }
    private val pointer = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = color(R.color.mealzy_muted)
        strokeWidth = dp(1f)
    }
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = dp(2f)
        strokeJoin = Paint.Join.ROUND
        strokeCap = Paint.Cap.ROUND
    }
    private val surface = color(R.color.mealzy_surface)

    private val axisLine get() = axisText.fontSpacing
    private val bubbleHeight get() = bubbleText.fontSpacing + dp(8f)

    /** Set to false to draw the next data at once, e.g. after a rotation. */
    var animateNext = true
    private var grown = 1f // from 0 (only the axes) to 1
    private val growth = Motion.growth {
        grown = it
        invalidate()
    }

    override fun onDetachedFromWindow() {
        growth.end()
        super.onDetachedFromWindow()
    }

    fun show(newData: ChartData) {
        if (newData == data) return
        if (animateNext) growth.start()
        animateNext = true
        data = newData
        val values = newData.points.mapNotNull { it.value }
        val all = values + listOfNotNull(newData.reference?.value)
        val low = if (newData.style == ChartData.Style.BARS) 0.0 else all.minOrNull() ?: 0.0
        ticks = chartTicks(low, all.maxOrNull() ?: 1.0)
        tickLabels = ticks.map(::tickLabel)
        // The newest value is the one people look for first.
        selected = newData.points.indexOfLast { it.value != null }
        contentDescription = listOfNotNull(newData.reference?.label)
            .plus(newData.points.filter { it.value != null }.map { it.label })
            .joinToString(". ")
            .ifEmpty { context.getString(R.string.chart_empty) }
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        val data = data ?: return
        placePlot(data)
        drawGrid(canvas, data)
        fill.color = color(data.color)
        if (data.style == ChartData.Style.BARS) drawBars(canvas, data) else drawGrowingLine(canvas, data)
        drawReference(canvas, data)
        if (grown == 1f) drawSelection(canvas, data)
    }

    private fun placePlot(data: ChartData) {
        val gutter = tickLabels.maxOf(axisText::measureText) + dp(8f)
        val legend = if (data.reference == null) 0f else axisLine + dp(6f)
        plot.set(
            paddingLeft + gutter,
            paddingTop + bubbleHeight + dp(8f),
            width - paddingRight - dp(6f),
            height - paddingBottom - axisLine - dp(6f) - legend
        )
    }

    private fun x(point: ChartData.Point) = plot.left + point.position * plot.width()

    private fun y(value: Double): Float {
        val share = (value - ticks.first()) / (ticks.last() - ticks.first())
        return plot.bottom - share.toFloat() * plot.height()
    }

    private fun tickLabel(value: Double) =
        if (abs(value) >= 1000) formatInt(value.roundToInt())
        else formatNumber(value)

    private fun drawGrid(canvas: Canvas, data: ChartData) {
        axisText.textAlign = Paint.Align.RIGHT
        ticks.forEachIndexed { i, tick ->
            val y = y(tick)
            canvas.drawLine(plot.left, y, plot.right, y, grid)
            canvas.drawText(tickLabels[i], plot.left - dp(8f), y + axisText.textSize * 0.35f, axisText)
        }
        for (point in data.points) {
            val label = point.axisLabel ?: continue
            val half = axisText.measureText(label) / 2
            axisText.textAlign = Paint.Align.CENTER
            val x = x(point).coerceIn(plot.left + half, maxOf(plot.left + half, plot.right - half))
            canvas.drawText(label, x, plot.bottom + axisLine, axisText)
        }
    }

    private fun drawBars(canvas: Canvas, data: ChartData) {
        val slot = plot.width() / data.points.size.coerceAtLeast(1)
        val half = minOf(dp(24f), slot - dp(2f)) / 2
        val radius = dp(4f)
        for (point in data.points) {
            val value = point.value ?: continue
            val top = plot.bottom - (plot.bottom - y(value)) * grown
            shape.set(x(point) - half, top, x(point) + half, plot.bottom)
            val r = minOf(radius, shape.height())
            path.rewind()
            // Round at the value, square at the baseline.
            path.addRoundRect(shape, floatArrayOf(r, r, r, r, 0f, 0f, 0f, 0f), Path.Direction.CW)
            canvas.drawPath(path, fill)
        }
    }

    /** The line appears from left to right. */
    private fun drawGrowingLine(canvas: Canvas, data: ChartData) = canvas.withSave {
        if (grown < 1f) clipRect(0f, 0f, plot.left + plot.width() * grown, height.toFloat())
        drawLine(this, data)
    }

    private fun drawLine(canvas: Canvas, data: ChartData) {
        val points = data.points.filter { it.value != null }
        if (points.size > 1) {
            path.rewind()
            points.forEachIndexed { i, point ->
                if (i == 0) path.moveTo(x(point), y(point.value!!)) else path.lineTo(x(point), y(point.value!!))
            }
            line.color = fill.color
            canvas.drawPath(path, line)
            path.lineTo(x(points.last()), plot.bottom)
            path.lineTo(x(points.first()), plot.bottom)
            path.close()
            fill.alpha = 26
            canvas.drawPath(path, fill)
            fill.alpha = 255
        }
        if (points.size <= MAX_DOTS) points.forEach { drawDot(canvas, it) }
    }

    private fun drawDot(canvas: Canvas, point: ChartData.Point) {
        val series = fill.color
        fill.color = surface
        canvas.drawCircle(x(point), y(point.value!!), dp(6f), fill)
        fill.color = series
        canvas.drawCircle(x(point), y(point.value), dp(4f), fill)
    }

    private fun drawReference(canvas: Canvas, data: ChartData) {
        val reference = data.reference ?: return
        fun dash(from: Float, to: Float, y: Float) {
            path.rewind()
            path.moveTo(from, y)
            path.lineTo(to, y)
            canvas.drawPath(path, dashed)
        }
        dash(plot.left, plot.right, y(reference.value))

        val text = height - paddingBottom - axisText.descent()
        dash(plot.left, plot.left + dp(26f), text - axisText.textSize * 0.35f)
        axisText.textAlign = Paint.Align.LEFT
        canvas.drawText(reference.label, plot.left + dp(34f), text, axisText)
    }

    private fun drawSelection(canvas: Canvas, data: ChartData) {
        val point = data.points.getOrNull(selected) ?: return
        val x = x(point)
        val top = paddingTop.toFloat()
        val end = point.value?.let(::y) ?: plot.bottom
        canvas.drawLine(x, top + bubbleHeight, x, end, pointer)
        if (data.style == ChartData.Style.LINE && point.value != null) drawDot(canvas, point)

        val half = bubbleText.measureText(point.label) / 2 + dp(10f)
        val center = x.coerceIn(minOf(half, width / 2f), maxOf(width - half, width / 2f))
        shape.set(center - half, top, center + half, top + bubbleHeight)
        canvas.drawRoundRect(shape, dp(10f), dp(10f), bubble)
        canvas.drawText(
            point.label, center, shape.centerY() - (bubbleText.ascent() + bubbleText.descent()) / 2, bubbleText
        )
    }

    // Scrolling still works: the parent takes over as soon as the finger moves up or down.
    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        val points = data?.points
        if (points.isNullOrEmpty()) return super.onTouchEvent(event)
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE -> {
                val nearest = points.indices.minBy { abs(x(points[it]) - event.x) }
                if (nearest != selected) {
                    selected = nearest
                    invalidate()
                }
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    private companion object {
        const val MAX_DOTS = 14
    }
}

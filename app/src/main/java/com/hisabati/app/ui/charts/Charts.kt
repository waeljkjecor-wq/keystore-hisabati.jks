package com.hisabati.app.ui.charts

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.util.AttributeSet
import android.view.View
import androidx.core.graphics.ColorUtils
import com.google.android.material.color.MaterialColors
import kotlin.math.min

/** رسم دائري مجوّف لتوزيع الصرف */
class DonutChartView @JvmOverloads constructor(
    context: Context, attrs: AttributeSet? = null
) : View(context, attrs) {

    private val arcPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.DEFAULT_BOLD
    }
    private val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }
    private val rect = RectF()
    private var slices: List<Pair<Float, Int>> = emptyList()
    private var center = ""
    private var sub = ""

    fun setData(data: List<Pair<Float, Int>>, centerText: String, subText: String) {
        slices = data
        center = centerText
        sub = subText
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val size = min(width, height).toFloat()
        if (size <= 0f) return
        val stroke = size * 0.13f
        arcPaint.strokeWidth = stroke
        val cx = width / 2f
        val cy = height / 2f
        val r = size / 2f - stroke / 2f
        rect.set(cx - r, cy - r, cx + r, cy + r)

        val onSurface = MaterialColors.getColor(this, com.google.android.material.R.attr.colorOnSurface)
        val total = slices.sumOf { it.first.toDouble() }.toFloat()
        if (total <= 0f) {
            arcPaint.color = ColorUtils.setAlphaComponent(onSurface, 30)
            canvas.drawArc(rect, 0f, 360f, false, arcPaint)
        } else {
            var start = -90f
            slices.forEach { (v, c) ->
                val sweep = v / total * 360f
                arcPaint.color = c
                val gap = if (slices.size > 1 && sweep > 4f) 1.5f else 0f
                canvas.drawArc(rect, start + gap / 2, sweep - gap, false, arcPaint)
                start += sweep
            }
        }
        textPaint.color = onSurface
        textPaint.textSize = size * 0.12f
        subPaint.color = ColorUtils.setAlphaComponent(onSurface, 160)
        subPaint.textSize = size * 0.075f
        canvas.drawText(center, cx, cy + textPaint.textSize * 0.25f, textPaint)
        canvas.drawText(sub, cx, cy + textPaint.textSize * 0.25f + subPaint.textSize * 1.5f, subPaint)
    }
}

/** أعمدة مقارنة الفترات: الأقدم يمين والأحدث يسار (اتجاه القراءة العربي) */
class BarChartView @JvmOverloads constructor(
    context: Context, attrs: AttributeSet? = null
) : View(context, attrs) {

    private val barPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }
    private val valuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.DEFAULT_BOLD
    }
    private val rect = RectF()
    private var values: List<Long> = emptyList()
    private var labels: List<String> = emptyList()
    private var valueLabels: List<String> = emptyList()

    fun setData(v: List<Long>, l: List<String>, vl: List<String>) {
        values = v
        labels = l
        valueLabels = vl
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (values.isEmpty() || width == 0) return
        val d = resources.displayMetrics.density
        val onSurface = MaterialColors.getColor(this, com.google.android.material.R.attr.colorOnSurface)
        val primary = MaterialColors.getColor(this, androidx.appcompat.R.attr.colorPrimary)
        labelPaint.textSize = 11 * d
        labelPaint.color = ColorUtils.setAlphaComponent(onSurface, 170)
        valuePaint.textSize = 10 * d
        valuePaint.color = onSurface

        val bottomPad = 22 * d
        val topPad = 18 * d
        val chartH = height - bottomPad - topPad
        val n = values.size
        val slot = width / n.toFloat()
        val barW = slot * 0.5f
        val max = (values.maxOrNull() ?: 0L).coerceAtLeast(1L).toFloat()
        val rtl = layoutDirection == LAYOUT_DIRECTION_RTL

        for (i in 0 until n) {
            val cx = if (rtl) width - (i + 0.5f) * slot else (i + 0.5f) * slot
            val h = (values[i] / max) * chartH
            val top = topPad + chartH - h
            val last = i == n - 1
            barPaint.color = if (last) primary else ColorUtils.setAlphaComponent(onSurface, 45)
            rect.set(cx - barW / 2, top, cx + barW / 2, topPad + chartH)
            canvas.drawRoundRect(rect, 6 * d, 6 * d, barPaint)
            if (values[i] > 0 && i < valueLabels.size) {
                canvas.drawText(valueLabels[i], cx, top - 4 * d, valuePaint)
            }
            if (i < labels.size) {
                labelPaint.typeface = if (last) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
                canvas.drawText(labels[i], cx, height - 6 * d, labelPaint)
            }
        }
    }
}

package com.nexboard.ime.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.util.AttributeSet
import android.view.View

class WaveformView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    private val barCount = 24
    private val amplitudes = FloatArray(barCount) { 0.12f }
    private val barPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF8AB4F8.toInt()
        style = Paint.Style.FILL
    }
    private val rect = RectF()

    fun setBarColor(color: Int) {
        barPaint.color = color
        invalidate()
    }

    fun pushAmplitude(amp: Float) {
        for (i in 0 until barCount - 1) {
            amplitudes[i] = amplitudes[i + 1]
        }
        amplitudes[barCount - 1] = amp.coerceIn(0.08f, 1.0f)
        postInvalidate()
    }

    fun reset() {
        for (i in 0 until barCount) amplitudes[i] = 0.12f
        postInvalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        val slotW = w / barCount
        val barW = slotW * 0.52f
        val centerY = h / 2f

        for (i in 0 until barCount) {
            val barH = (amplitudes[i] * h * 0.85f).coerceAtLeast(8f)
            val left = i * slotW + (slotW - barW) / 2f
            rect.set(left, centerY - barH / 2f, left + barW, centerY + barH / 2f)
            canvas.drawRoundRect(rect, barW / 2f, barW / 2f, barPaint)
        }
    }
}

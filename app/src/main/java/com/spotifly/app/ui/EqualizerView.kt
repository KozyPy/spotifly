package com.spotifly.app.ui

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.util.AttributeSet
import android.view.View
import android.view.animation.LinearInterpolator
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

/**
 * Lightweight animated equalizer bars used in the splash screen, song rows and mini player.
 */
class EqualizerView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#1DB954")
    }
    private val rect = RectF()
    private var barCount = 5
    private var phase = 0f
    private var animator: ValueAnimator? = null

    var playing: Boolean = true
        set(value) {
            if (field == value) return
            field = value
            if (value) startAnimationInternal() else stopAnimationInternal()
        }

    fun configure(bars: Int, color: Int) {
        barCount = bars.coerceIn(1, 12)
        paint.color = color
        invalidate()
    }

    private fun startAnimationInternal() {
        if (animator?.isRunning == true) return
        animator = ValueAnimator.ofFloat(0f, (2.0 * PI).toFloat()).apply {
            duration = 1350L
            repeatCount = ValueAnimator.INFINITE
            interpolator = LinearInterpolator()
            addUpdateListener { animation ->
                phase = animation.animatedValue as Float
                invalidate()
            }
            start()
        }
    }

    private fun stopAnimationInternal() {
        animator?.cancel()
        animator = null
        phase = 0f
        invalidate()
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        if (playing) startAnimationInternal()
    }

    override fun onDetachedFromWindow() {
        stopAnimationInternal()
        super.onDetachedFromWindow()
    }

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return
        val gap = w * 0.10f / barCount
        val barWidth = (w - gap * (barCount - 1)) / barCount
        if (barWidth <= 0f) return
        val radius = barWidth / 2f
        for (i in 0 until barCount) {
            val amplitude = if (playing) {
                0.30f + 0.70f * abs(sin(phase + i * 1.05f))
            } else {
                0.45f
            }
            val barHeight = (h * amplitude).coerceAtLeast(barWidth)
            val left = i * (barWidth + gap)
            val top = h - barHeight
            rect.set(left, top, left + barWidth, h)
            canvas.drawRoundRect(rect, radius, radius, paint)
        }
    }
}

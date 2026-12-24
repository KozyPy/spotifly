package com.spotifly.app.ui

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import android.util.AttributeSet
import android.view.View
import android.view.animation.LinearInterpolator
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Slowly drifting aurora/glow background. Adds a soft animated depth to splash and player screens.
 */
class AuroraView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private var progress = 0f
    private var animator: ValueAnimator? = null

    init {
        setLayerType(LAYER_TYPE_HARDWARE, null)
    }

    private fun start() {
        if (animator?.isRunning == true) return
        animator = ValueAnimator.ofFloat(0f, (2.0 * PI).toFloat()).apply {
            duration = 18000L
            repeatCount = ValueAnimator.INFINITE
            interpolator = LinearInterpolator()
            addUpdateListener { a ->
                progress = a.animatedValue as Float
                invalidate()
            }
            start()
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        start()
    }

    override fun onDetachedFromWindow() {
        animator?.cancel()
        animator = null
        super.onDetachedFromWindow()
    }

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        paint.shader = LinearGradient(
            0f, 0f, 0f, h,
            Color.parseColor("#0B1410"),
            Color.parseColor("#101211"),
            Shader.TileMode.CLAMP
        )
        canvas.drawRect(0f, 0f, w, h, paint)

        drawGlow(
            canvas,
            w * (0.22f + 0.10f * sin(progress)),
            h * (0.26f + 0.06f * cos(progress * 0.8f)),
            w * 0.72f,
            Color.argb(95, 29, 185, 84)
        )
        drawGlow(
            canvas,
            w * (0.82f + 0.08f * cos(progress * 1.1f)),
            h * (0.62f + 0.07f * sin(progress * 0.7f)),
            w * 0.78f,
            Color.argb(70, 22, 120, 200)
        )
        drawGlow(
            canvas,
            w * (0.45f + 0.12f * cos(progress * 0.9f)),
            h * (0.90f + 0.05f * sin(progress * 1.2f)),
            w * 0.85f,
            Color.argb(55, 29, 185, 84)
        )
        paint.shader = null
    }

    private fun drawGlow(canvas: Canvas, cx: Float, cy: Float, radius: Float, color: Int) {
        if (radius <= 0f) return
        val shader = RadialGradient(
            cx, cy, radius,
            intArrayOf(color, Color.TRANSPARENT),
            floatArrayOf(0f, 1f),
            Shader.TileMode.CLAMP
        )
        paint.shader = shader
        canvas.drawCircle(cx, cy, radius, paint)
    }
}

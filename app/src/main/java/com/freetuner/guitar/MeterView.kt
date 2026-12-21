package com.freetuner.guitar

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.util.AttributeSet
import android.view.View
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/** A needle dial like a clip-on tuner: left of the middle means too low, right means too high. */
class MeterView(context: Context, attrs: AttributeSet?) : View(context, attrs) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val zone = RectF()
    private var value: Double? = null // the reading
    private var needle = 0f // where the needle is drawn while it moves to the reading
    private var motion: ValueAnimator? = null

    /** [cents] off the target, or null to hide the needle. */
    fun show(cents: Double?) {
        motion?.cancel()
        val target = cents?.toFloat()?.coerceIn(-RANGE, RANGE)
        if (target != null && value != null) {
            motion = ValueAnimator.ofFloat(needle, target).apply {
                duration = 100
                addUpdateListener {
                    needle = it.animatedValue as Float
                    invalidate()
                }
                start()
            }
        } else if (target != null) {
            needle = target
        }
        value = cents
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        val dp = resources.displayMetrics.density
        val x0 = width / 2f
        val y0 = height - 14 * dp // the needle turns around this point
        val radius = min(y0 - 14 * dp, (width / 2f - 14 * dp) / sin(Math.toRadians(SWEEP.toDouble())).toFloat())
        fun x(cents: Float, r: Float) = x0 + r * sin(Math.toRadians((cents / RANGE * SWEEP).toDouble())).toFloat()
        fun y(cents: Float, r: Float) = y0 - r * cos(Math.toRadians((cents / RANGE * SWEEP).toDouble())).toFloat()

        // a thin track, the green "in tune" part, and a mark at the middle
        paint.style = Paint.Style.STROKE
        paint.strokeCap = Paint.Cap.ROUND
        zone.set(x0 - radius, y0 - radius, x0 + radius, y0 + radius)
        paint.strokeWidth = 3 * dp
        paint.color = context.getColor(R.color.button)
        canvas.drawArc(zone, -90 - SWEEP, 2 * SWEEP, false, paint)
        val half = IN_TUNE / RANGE * SWEEP
        paint.strokeWidth = 10 * dp
        paint.color = context.getColor(R.color.in_tune_zone)
        canvas.drawArc(zone, -90 - half, 2 * half, false, paint)
        paint.strokeWidth = 2 * dp
        paint.color = context.getColor(R.color.quiet)
        canvas.drawLine(x0, y0 - radius - 10 * dp, x0, y0 - radius + 10 * dp, paint)

        val off = value
        val color = context.getColor(
            when {
                off == null -> R.color.button
                abs(off) <= IN_TUNE -> R.color.good
                else -> R.color.off
            },
        )

        // the needle, resting grey in the middle when nothing is heard
        val at = if (off == null) 0f else needle
        paint.color = color
        paint.strokeWidth = 4 * dp
        canvas.drawLine(x0, y0, x(at, radius - 16 * dp), y(at, radius - 16 * dp), paint)
        paint.style = Paint.Style.FILL
        canvas.drawCircle(x0, y0, 8 * dp, paint)
    }

    companion object {
        const val RANGE = 50f
        const val IN_TUNE = 5f
        private const val SWEEP = 60f // degrees from straight up to each end
    }
}

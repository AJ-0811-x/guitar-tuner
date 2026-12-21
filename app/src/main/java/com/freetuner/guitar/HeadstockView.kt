package com.freetuner.guitar

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.util.AttributeSet
import android.view.View

/** The top of an acoustic guitar, seen from the front, between its six peg buttons. */
class HeadstockView(context: Context, attrs: AttributeSet?) : View(context, attrs) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val wood = Path()

    /** The string to light up: 0 = thickest (string 6), -1 = none. */
    var active = -1
        set(value) {
            field = value
            invalidate()
        }

    override fun onDraw(canvas: Canvas) {
        val dp = resources.displayMetrics.density
        val w = width.toFloat()
        val h = height.toFloat()
        val nut = h - 14 * dp

        paint.style = Paint.Style.FILL
        paint.color = context.getColor(R.color.wood)
        wood.reset()
        wood.moveTo(w * 0.10f, 0f)
        wood.quadTo(w * 0.50f, 10 * dp, w * 0.90f, 0f)
        wood.lineTo(w * 0.72f, nut)
        wood.lineTo(w * 0.72f, h)
        wood.lineTo(w * 0.28f, h)
        wood.lineTo(w * 0.28f, nut)
        wood.close()
        canvas.drawPath(wood, paint)

        paint.color = context.getColor(R.color.quiet)
        canvas.drawRect(w * 0.28f, nut, w * 0.72f, nut + 3 * dp, paint)

        // Three pegs a side, level with the buttons beside them: 4 5 6 on the left, 3 2 1 on the right.
        paint.strokeCap = Paint.Cap.ROUND
        for (string in 0..5) {
            val left = string < 3
            val row = if (left) 2 - string else string - 3
            val x = w * if (left) 0.22f else 0.78f
            val y = h * (row + 0.5f) / 3
            val nutX = w * (0.34f + 0.064f * string)
            val lit = string == active

            paint.color = context.getColor(if (lit) R.color.good else R.color.quiet)
            paint.strokeWidth = (if (lit) 4f else 2.4f - 0.28f * string) * dp
            canvas.drawLine(if (left) 0f else w, y, x, y, paint) // from the button to its peg
            canvas.drawLine(x, y, nutX, nut, paint)
            canvas.drawLine(nutX, nut, nutX, h, paint)
            canvas.drawCircle(x, y, 4 * dp, paint)
        }
    }
}

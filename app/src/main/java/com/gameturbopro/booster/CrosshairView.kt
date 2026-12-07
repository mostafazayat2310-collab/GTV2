package com.gameturbopro.booster

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.view.View

class CrosshairView(context: Context) : View(context) {

    var styleIndex = 0
    var colorIndex = 0

    private val colors = intArrayOf(
        Color.parseColor("#00E676"), // Neon Green
        Color.parseColor("#FF2A5F"), // Sniper Red
        Color.parseColor("#00F0FF"), // Cyber Cyan
        Color.parseColor("#FFEA00")  // Tactical Yellow
    )

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        strokeWidth = 4f
        style = Paint.Style.STROKE
    }

    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }

    fun cycleStyleAndColor(): String {
        colorIndex = (colorIndex + 1) % colors.size
        if (colorIndex == 0) {
            styleIndex = (styleIndex + 1) % 3
        }
        invalidate()
        val styleNames = arrayOf("نقطة دقيقة", "زائد قناص", "دائرة تكتيكية")
        return styleNames[styleIndex]
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val cx = width / 2f
        val cy = height / 2f
        val activeColor = colors[colorIndex]
        paint.color = activeColor
        fillPaint.color = activeColor

        when (styleIndex) {
            0 -> {
                // Precision Dot
                canvas.drawCircle(cx, cy, 6f, fillPaint)
            }
            1 -> {
                // Tactical Cross + Center Gap
                canvas.drawCircle(cx, cy, 3.5f, fillPaint)
                canvas.drawLine(cx - 22f, cy, cx - 8f, cy, paint)
                canvas.drawLine(cx + 8f, cy, cx + 22f, cy, paint)
                canvas.drawLine(cx, cy - 22f, cx, cy - 8f, paint)
                canvas.drawLine(cx, cy + 8f, cx, cy + 22f, paint)
            }
            2 -> {
                // Circle + Center Dot
                canvas.drawCircle(cx, cy, 4.5f, fillPaint)
                canvas.drawCircle(cx, cy, 18f, paint)
            }
        }
    }
}

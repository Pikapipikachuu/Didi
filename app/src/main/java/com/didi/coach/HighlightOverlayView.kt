package com.didi.coach

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.view.View

class HighlightOverlayView(context: Context) : View(context) {
    private var targetX: Float? = null
    private var targetY: Float? = null
    private var caption: String = ""
    private var isMistake: Boolean = false
    private var pulseRadius = 40f
    private var alphaVal = 0

    private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 9f
    }
    private val boxPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#E61E1924")
        style = Paint.Style.FILL
    }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textSize = 38f
    }

    fun flash(normX: Float?, normY: Float?, text: String, mistake: Boolean) {
        caption = text
        isMistake = mistake
        targetX = normX?.let { it * width }
        targetY = normY?.let { it * height }

        ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 1100L
            repeatCount = 1
            addUpdateListener { anim ->
                val p = anim.animatedValue as Float
                pulseRadius = 36f + p * 75f
                alphaVal = ((1f - p) * 255f).toInt()
                invalidate()
            }
            start()
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)

        targetX?.let { tx ->
            targetY?.let { ty ->
                ringPaint.color = if (isMistake) Color.RED else Color.parseColor("#FF4D94")
                ringPaint.alpha = alphaVal.coerceIn(70, 255)
                canvas.drawCircle(tx, ty, pulseRadius, ringPaint)

                val arrow = Path().apply {
                    moveTo(tx, ty - pulseRadius - 48f)
                    lineTo(tx - 18f, ty - pulseRadius - 72f)
                    moveTo(tx, ty - pulseRadius - 48f)
                    lineTo(tx + 18f, ty - pulseRadius - 72f)
                }
                canvas.drawPath(arrow, ringPaint)
            }
        }

        if (caption.isNotBlank()) {
            val rect = RectF(32f, height - 240f, width - 32f, height - 90f)
            canvas.drawRoundRect(rect, 28f, 28f, boxPaint)
            canvas.drawText(caption.take(78), 58f, height - 150f, textPaint)
        }
    }
}

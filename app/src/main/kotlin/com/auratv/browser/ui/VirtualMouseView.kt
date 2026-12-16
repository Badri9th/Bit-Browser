package com.auratv.browser.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.os.SystemClock
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import android.webkit.WebView

class VirtualMouseView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    var mouseEnabled: Boolean = true
        set(value) {
            field = value
            visibility = if (value) VISIBLE else GONE
            invalidate()
        }

    var cursorX: Float = 640f
        private set
    var cursorY: Float = 360f
        private set

    private var rippleRadius = 0f
    private var rippleAlpha = 0

    private val outlinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#0F172A")
        style = Paint.Style.STROKE
        strokeWidth = 5f
        strokeJoin = Paint.Join.ROUND
        strokeCap = Paint.Cap.ROUND
    }

    private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#38BDF8")
        style = Paint.Style.STROKE
        strokeWidth = 2.5f
        strokeJoin = Paint.Join.ROUND
        strokeCap = Paint.Cap.ROUND
    }

    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        style = Paint.Style.FILL
    }

    private val ripplePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#38BDF8")
        style = Paint.Style.STROKE
        strokeWidth = 3f
    }

    private val pointerPath = Path()

    fun centerCursor() {
        if (width > 0 && height > 0) {
            cursorX = width / 2f
            cursorY = height / 2f
            invalidate()
        }
    }

    fun moveBy(dx: Float, dy: Float, webView: WebView?) {
        val maxW = (width - 8f).coerceAtLeast(100f)
        val maxH = (height - 8f).coerceAtLeast(100f)
        cursorX = (cursorX + dx).coerceIn(4f, maxW)
        cursorY = (cursorY + dy).coerceIn(4f, maxH)

        if (webView != null) {
            if (cursorY >= maxH - 32f && dy > 0f) {
                webView.scrollBy(0, 56)
            } else if (cursorY <= 32f && dy < 0f) {
                webView.scrollBy(0, -56)
            }
        }
        invalidate()
    }

    fun clickAtCursor(webView: WebView) {
        val downTime = SystemClock.uptimeMillis()
        val down = MotionEvent.obtain(downTime, downTime, MotionEvent.ACTION_DOWN, cursorX, cursorY, 0)
        val up = MotionEvent.obtain(downTime, downTime + 45L, MotionEvent.ACTION_UP, cursorX, cursorY, 0)
        webView.dispatchTouchEvent(down)
        webView.dispatchTouchEvent(up)
        down.recycle()
        up.recycle()

        rippleRadius = 6f
        rippleAlpha = 220
        post(rippleRunnable)
    }

    private val rippleRunnable = object : Runnable {
        override fun run() {
            if (rippleAlpha > 15) {
                rippleRadius += 4.5f
                rippleAlpha = (rippleAlpha - 28).coerceAtLeast(0)
                invalidate()
                postDelayed(this, 16L)
            } else {
                rippleAlpha = 0
                invalidate()
            }
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (!mouseEnabled) return

        val x = cursorX
        val y = cursorY

        if (rippleAlpha > 0) {
            ripplePaint.alpha = rippleAlpha
            canvas.drawCircle(x, y, rippleRadius, ripplePaint)
        }

        pointerPath.reset()
        pointerPath.moveTo(x, y)
        pointerPath.lineTo(x, y + 28f)
        pointerPath.lineTo(x + 7f, y + 21f)
        pointerPath.lineTo(x + 14f, y + 33f)
        pointerPath.lineTo(x + 18f, y + 31f)
        pointerPath.lineTo(x + 11f, y + 19f)
        pointerPath.lineTo(x + 21f, y + 19f)
        pointerPath.close()

        canvas.drawPath(pointerPath, outlinePaint)
        canvas.drawPath(pointerPath, glowPaint)
        canvas.drawPath(pointerPath, fillPaint)
    }
}

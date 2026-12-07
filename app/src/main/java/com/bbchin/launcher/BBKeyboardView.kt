package com.bbchin.launcher

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View

class BBKeyboardView(context: Context) : View(context) {

    interface Listener {
        fun onText(s: String)
        fun onBackspace()
        fun onEnter()
        /** Return true if the long-press was consumed (speed key launched). */
        fun onLongLetter(c: Char): Boolean
    }

    var listener: Listener? = null

    var bottomInset: Int = 0
        set(v) {
            field = v
            layoutKeys()
            invalidate()
        }

    private class Key(val label: String, val kind: Int, val w: Float = 1f) {
        val rect = RectF()
    }

    private companion object {
        const val CHAR = 0
        const val SHIFT = 1
        const val BACK = 2
        const val SYM = 3
        const val SPACE = 4
        const val ENTER = 5
        const val LONG_MS = 450L
    }

    private fun chars(s: String) = s.map { Key(it.toString(), CHAR) }

    private val letterRows: List<List<Key>> = listOf(
        chars("QWERTYUIOP"),
        chars("ASDFGHJKL"),
        listOf(Key("⇧", SHIFT, 1.5f)) + chars("ZXCVBNM") + listOf(Key("⌫", BACK, 1.5f)),
        listOf(Key("?123", SYM, 1.5f), Key(",", CHAR), Key("", SPACE, 5f), Key(".", CHAR), Key("⏎", ENTER, 1.5f))
    )

    private val symRows: List<List<Key>> = listOf(
        chars("1234567890"),
        chars("@#\$%&-+()/"),
        chars("!\"':;?*_=") + listOf(Key("⌫", BACK, 1.5f)),
        listOf(Key("ABC", SYM, 1.5f), Key(",", CHAR), Key("", SPACE, 5f), Key(".", CHAR), Key("⏎", ENTER, 1.5f))
    )

    private var sym = false
    private var shift = false
    private var pressed: Key? = null
    private var longFired = false

    private val keyPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val edgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.5f
        color = Color.parseColor("#2E2E33")
    }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
    }

    private val longRunnable = Runnable {
        val k = pressed ?: return@Runnable
        if (k.kind == CHAR && listener?.onLongLetter(k.label[0]) == true) {
            longFired = true
            performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
            pressed = null
            invalidate()
        }
    }

    private val repeatRunnable = object : Runnable {
        override fun run() {
            if (pressed?.kind == BACK) {
                listener?.onBackspace()
                postDelayed(this, 55)
            }
        }
    }

    private fun dp(v: Float) = v * resources.displayMetrics.density

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        layoutKeys()
    }

    private fun rows() = if (sym) symRows else letterRows

    private fun layoutKeys() {
        if (width == 0 || height == 0) return
        val rows = rows()
        val padX = dp(4f)
        val gap = dp(5f)
        val top = dp(6f)
        val usable = height - bottomInset - top - dp(4f)
        val rowH = usable / rows.size
        rows.forEachIndexed { r, row ->
            val total = row.sumOf { it.w.toDouble() }.toFloat()
            val avail = width - 2 * padX - gap * (row.size - 1)
            var x = padX
            for (k in row) {
                val kw = avail * k.w / total
                k.rect.set(x, top + r * rowH + gap / 2, x + kw, top + (r + 1) * rowH - gap / 2)
                x += kw + gap
            }
        }
    }

    override fun onDraw(canvas: Canvas) {
        canvas.drawColor(Color.BLACK)
        val radius = dp(8f)
        for (row in rows()) {
            for (k in row) {
                val isPressed = k === pressed
                keyPaint.color = when {
                    isPressed -> Color.parseColor("#00D8FF")
                    k.kind == ENTER -> Color.parseColor("#E51937")
                    k.kind == SHIFT && shift -> Color.parseColor("#006E80")
                    k.kind == CHAR || k.kind == SPACE -> Color.parseColor("#161618")
                    else -> Color.parseColor("#232327")
                }
                canvas.drawRoundRect(k.rect, radius, radius, keyPaint)
                canvas.drawRoundRect(k.rect, radius, radius, edgePaint)
                if (k.label.isNotEmpty()) {
                    textPaint.color = if (isPressed) Color.BLACK else Color.WHITE
                    textPaint.textSize = k.rect.height() * if (k.label.length > 1) 0.28f else 0.42f
                    val y = k.rect.centerY() - (textPaint.descent() + textPaint.ascent()) / 2
                    canvas.drawText(k.label, k.rect.centerX(), y, textPaint)
                }
            }
        }
    }

    private fun keyAt(x: Float, y: Float): Key? {
        for (row in rows()) for (k in row) if (k.rect.contains(x, y)) return k
        return null
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                pressed = keyAt(e.x, e.y)
                longFired = false
                val k = pressed
                if (k != null) {
                    performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                    if (k.kind == CHAR && k.label[0].isLetter()) postDelayed(longRunnable, LONG_MS)
                    if (k.kind == BACK) {
                        listener?.onBackspace()
                        postDelayed(repeatRunnable, 400)
                    }
                }
                invalidate()
            }
            MotionEvent.ACTION_MOVE -> {
                val k = pressed
                if (k != null && !k.rect.contains(e.x, e.y)) {
                    cancelPress()
                }
            }
            MotionEvent.ACTION_UP -> {
                removeCallbacks(longRunnable)
                removeCallbacks(repeatRunnable)
                val k = pressed
                if (k != null && !longFired && k.kind != BACK) tap(k)
                pressed = null
                invalidate()
            }
            MotionEvent.ACTION_CANCEL -> cancelPress()
        }
        return true
    }

    private fun cancelPress() {
        removeCallbacks(longRunnable)
        removeCallbacks(repeatRunnable)
        pressed = null
        invalidate()
    }

    private fun tap(k: Key) {
        when (k.kind) {
            CHAR -> {
                val c = k.label[0]
                if (c.isLetter()) {
                    listener?.onText(if (shift) k.label else k.label.lowercase())
                    if (shift) {
                        shift = false
                    }
                } else {
                    listener?.onText(k.label)
                }
            }
            SHIFT -> shift = !shift
            SYM -> {
                sym = !sym
                layoutKeys()
            }
            SPACE -> listener?.onText(" ")
            ENTER -> listener?.onEnter()
        }
    }
}

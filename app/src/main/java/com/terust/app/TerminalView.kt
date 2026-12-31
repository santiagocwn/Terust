package com.terust.app

import android.app.AlertDialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.text.InputType
import android.view.GestureDetector
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.View
import android.view.inputmethod.BaseInputConnection
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import android.view.inputmethod.InputMethodManager

class TerminalView(
    context: Context,
    private val home: String,
    private val onExit: () -> Unit,
) : View(context) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.MONOSPACE
        textSize = 14f * resources.displayMetrics.scaledDensity
    }
    private var cellWidth = paint.measureText("M")
    private var cellHeight = paint.fontSpacing
    var alt = false
        set(value) {
            field = value
            onAltChange(value)
        }
    var onAltChange: (Boolean) -> Unit = {}
    private var handle = 0L
    private var frame: IntArray? = null
    private var offset = 0
    private var redraw = false
    private var ctrlHeld = false
    var ctrl = false
        set(value) {
            field = value
            onCtrlChange(value)
        }
    var onCtrlChange: (Boolean) -> Unit = {}
    private var scrolled = 0f

    private val gestures = GestureDetector(context, object : GestureDetector.SimpleOnGestureListener() {
        override fun onDown(e: MotionEvent) = true

        override fun onSingleTapUp(e: MotionEvent): Boolean {
            requestFocus()
            context.getSystemService(InputMethodManager::class.java).showSoftInput(this@TerminalView, 0)
            return true
        }

        override fun onLongPress(e: MotionEvent) {
            if (!zoom.isInProgress) showMenu()
        }

        override fun onScroll(e1: MotionEvent?, e2: MotionEvent, dx: Float, dy: Float): Boolean {
            scrolled -= dy
            val lines = (scrolled / cellHeight).toInt()
            if (lines != 0) {
                scrolled -= lines * cellHeight
                offset = (offset + lines).coerceIn(0, frame?.get(4) ?: 0)
                redraw = true
            }
            return true
        }
    })

    private val zoom = ScaleGestureDetector(context, object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
        override fun onScale(detector: ScaleGestureDetector): Boolean {
            val density = resources.displayMetrics.scaledDensity
            paint.textSize = (paint.textSize * detector.scaleFactor).coerceIn(8f * density, 32f * density)
            cellWidth = paint.measureText("M")
            cellHeight = paint.fontSpacing
            onSizeChanged(width, height, width, height)
            return true
        }
    })

    private fun showMenu() {
        val clipboard = context.getSystemService(ClipboardManager::class.java)
        AlertDialog.Builder(context)
            .setItems(arrayOf("Copiar pantalla", "Pegar")) { _, which ->
                if (which == 0) {
                    clipboard.setPrimaryClip(ClipData.newPlainText("Terust", screenText()))
                } else {
                    clipboard.primaryClip?.getItemAt(0)?.coerceToText(context)?.let { send(it.toString()) }
                }
            }
            .show()
    }

    private fun screenText(): String {
        val data = frame ?: return ""
        val cols = data[0]
        return (0 until data[1]).joinToString("\n") { row ->
            buildString {
                for (col in 0 until cols) appendCodePoint(data[5 + (row * cols + col) * 3])
            }.trimEnd()
        }.trimEnd()
    }

    private val poll = object : Runnable {
        override fun run() {
            if (handle == 0L) return
            Native.snapshot(handle, offset, redraw)?.let {
                frame = it
                invalidate()
            }
            redraw = false
            if (Native.isClosed(handle)) onExit() else postDelayed(this, 16)
        }
    }

    init {
        isFocusable = true
        isFocusableInTouchMode = true
        setBackgroundColor(Color.BLACK)
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        val cols = (w / cellWidth).toInt().coerceAtLeast(2)
        val rows = (h / cellHeight).toInt().coerceAtLeast(2)
        if (handle != 0L) {
            Native.resize(handle, cols, rows)
            return
        }
        handle = Native.start("/system/bin/sh", home, cols, rows)
        if (handle == 0L) onExit() else post(poll)
    }

    override fun onDraw(canvas: Canvas) {
        val data = frame ?: return
        val cols = data[0]
        val chars = CharArray(2)
        var i = 5
        for (row in 0 until data[1]) {
            val top = row * cellHeight
            for (col in 0 until cols) {
                val code = data[i]
                if (data[i + 2] != 0) {
                    paint.color = data[i + 2]
                    canvas.drawRect(col * cellWidth, top, (col + 1) * cellWidth, top + cellHeight, paint)
                }
                if (code != 32) {
                    paint.color = data[i + 1]
                    val length = Character.toChars(code, chars, 0)
                    canvas.drawText(chars, 0, length, col * cellWidth, top - paint.ascent(), paint)
                }
                i += 3
            }
        }
        if (data[3] < data[1]) {
            paint.color = 0x88FFFFFF.toInt()
            val x = data[2] * cellWidth
            val y = data[3] * cellHeight
            canvas.drawRect(x, y, x + cellWidth, y + cellHeight, paint)
        }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        zoom.onTouchEvent(event)
        return zoom.isInProgress || gestures.onTouchEvent(event)
    }

    fun send(text: String) {
        if (handle == 0L || text.isEmpty()) return
        var out = text.replace('\n', '\r')
        if (ctrl || ctrlHeld) {
            val first = out[0].uppercaseChar()
            if (first in '@'..'_') out = (first.code and 31).toChar() + out.substring(1)
        }
        if (alt) out = "\u001b$out"
        Native.write(handle, out.toByteArray())
        if (alt) alt = false
        if (ctrl) ctrl = false
        offset = 0
        redraw = true
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        if (keyCode == KeyEvent.KEYCODE_VOLUME_DOWN) {
            ctrlHeld = true
            return true
        }
        val sequence = when (keyCode) {
            KeyEvent.KEYCODE_ENTER -> "\r"
            KeyEvent.KEYCODE_DEL -> "\u007f"
            KeyEvent.KEYCODE_TAB -> "\t"
            KeyEvent.KEYCODE_ESCAPE -> "\u001b"
            KeyEvent.KEYCODE_DPAD_UP -> "\u001b[A"
            KeyEvent.KEYCODE_DPAD_DOWN -> "\u001b[B"
            KeyEvent.KEYCODE_DPAD_RIGHT -> "\u001b[C"
            KeyEvent.KEYCODE_DPAD_LEFT -> "\u001b[D"
            else -> event.unicodeChar.takeIf { it != 0 }?.let { String(Character.toChars(it)) }
        } ?: return super.onKeyDown(keyCode, event)
        send(sequence)
        return true
    }

    override fun onKeyUp(keyCode: Int, event: KeyEvent): Boolean {
        if (keyCode != KeyEvent.KEYCODE_VOLUME_DOWN) return super.onKeyUp(keyCode, event)
        ctrlHeld = false
        return true
    }

    override fun onCheckIsTextEditor() = true

    override fun onCreateInputConnection(info: EditorInfo): InputConnection {
        info.inputType = InputType.TYPE_CLASS_TEXT or
            InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD or
            InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
        info.imeOptions = EditorInfo.IME_FLAG_NO_FULLSCREEN
        return object : BaseInputConnection(this, false) {
            override fun commitText(text: CharSequence, newCursorPosition: Int): Boolean {
                send(text.toString())
                return true
            }

            override fun deleteSurroundingText(before: Int, after: Int): Boolean {
                repeat(before) { send("\u007f") }
                return true
            }
        }
    }

    fun close() {
        removeCallbacks(poll)
        if (handle != 0L) Native.stop(handle)
        handle = 0L
    }
}

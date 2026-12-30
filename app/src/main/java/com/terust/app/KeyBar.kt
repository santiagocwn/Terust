package com.terust.app

import android.content.Context
import android.graphics.Color
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.TextView

class KeyBar(context: Context, terminal: TerminalView) : LinearLayout(context) {
    private val keys = listOf(
        "ESC" to "\u001b", "TAB" to "\t", "CTRL" to null,
        "←" to "\u001b[D", "↑" to "\u001b[A", "↓" to "\u001b[B", "→" to "\u001b[C",
        "-" to "-", "/" to "/",
    )

    init {
        setBackgroundColor(Color.BLACK)
        val height = (44 * resources.displayMetrics.density).toInt()
        for ((label, sequence) in keys) {
            val key = TextView(context).apply {
                text = label
                textSize = 13f
                gravity = Gravity.CENTER
                setTextColor(Color.WHITE)
                setOnClickListener {
                    if (sequence == null) terminal.ctrl = !terminal.ctrl else terminal.send(sequence)
                }
            }
            if (sequence == null) {
                terminal.onCtrlChange = { key.setTextColor(if (it) 0xFFFF6A00.toInt() else Color.WHITE) }
            }
            addView(key, LayoutParams(0, height, 1f))
        }
    }
}

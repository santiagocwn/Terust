package com.terust.app

import android.content.Context
import android.graphics.Color
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.TextView

class KeyBar(context: Context, terminal: TerminalView) : LinearLayout(context) {
    private val rows = listOf(
        listOf("ESC" to "\u001b", "/" to "/", "-" to "-", "HOME" to "\u001b[H", "↑" to "\u001b[A", "END" to "\u001b[F", "PGUP" to "\u001b[5~"),
        listOf("TAB" to "\t", "CTRL" to null, "ALT" to null, "←" to "\u001b[D", "↓" to "\u001b[B", "→" to "\u001b[C", "PGDN" to "\u001b[6~"),
    )

    init {
        orientation = VERTICAL
        setBackgroundColor(Color.BLACK)
        val height = (40 * resources.displayMetrics.density).toInt()
        for (row in rows) {
            val line = LinearLayout(context)
            for ((label, sequence) in row) {
                val key = TextView(context).apply {
                    text = label
                    textSize = 13f
                    gravity = Gravity.CENTER
                    setTextColor(Color.WHITE)
                    setOnClickListener {
                        when {
                            sequence != null -> terminal.send(sequence)
                            label == "CTRL" -> terminal.ctrl = !terminal.ctrl
                            else -> terminal.alt = !terminal.alt
                        }
                    }
                }
                val highlight = { on: Boolean -> key.setTextColor(if (on) 0xFFFF6A00.toInt() else Color.WHITE) }
                if (label == "CTRL") terminal.onCtrlChange = highlight
                if (label == "ALT") terminal.onAltChange = highlight
                line.addView(key, LayoutParams(0, height, 1f))
            }
            addView(line, LayoutParams(LayoutParams.MATCH_PARENT, height))
        }
    }
}

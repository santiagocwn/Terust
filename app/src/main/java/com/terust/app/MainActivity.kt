package com.terust.app

import android.app.Activity
import android.os.Bundle

class MainActivity : Activity() {
    private lateinit var terminal: TerminalView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        terminal = TerminalView(this, filesDir.absolutePath) { finish() }
        setContentView(terminal)
        terminal.requestFocus()
    }

    override fun onDestroy() {
        terminal.close()
        super.onDestroy()
    }
}

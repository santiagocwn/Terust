package com.terust.app

import android.app.Activity
import android.os.Bundle
import android.widget.LinearLayout
import java.io.File
import java.io.IOException

class MainActivity : Activity() {
    private lateinit var terminal: TerminalView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        writeShellConfig()
        terminal = TerminalView(this, filesDir.absolutePath) { finish() }
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(terminal, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
            addView(KeyBar(context, terminal))
        }
        setContentView(root)
        terminal.requestFocus()
    }

    private fun writeShellConfig() {
        val config = File(filesDir, ".mkshrc")
        if (config.exists()) return
        try {
            config.writeText("PS1='\${PWD##*/} \$ '\n")
        } catch (e: IOException) {
            config.delete()
        }
    }

    override fun onDestroy() {
        terminal.close()
        super.onDestroy()
    }
}

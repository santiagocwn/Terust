package com.terust.app

import android.app.AlertDialog
import android.content.ClipboardManager
import android.content.Intent
import android.widget.ScrollView
import android.widget.TextView

fun TerminalView.showMenu() {
    val items = arrayOf(
        "Copiar texto", "Pegar", "Nueva sesión", "Cambiar sesión", "Cerrar sesión", "Mantener activo", "Salir", "Sesión Termux",
    )
    AlertDialog.Builder(context).setItems(items) { _, which ->
        when (which) {
            0 -> showText()
            1 -> context.getSystemService(ClipboardManager::class.java)
                .primaryClip?.getItemAt(0)?.coerceToText(context)?.let { send(it.toString()) }
            2 -> newSession()
            3 -> chooseSession()
            4 -> {
                Sessions.closeCurrent()
                refresh()
            }
            5 -> service(KeepAliveService.WAKE)
            6 -> service(KeepAliveService.EXIT)
            7 -> {
                java.io.File(context.filesDir, ".next_termux").createNewFile()
                newSession()
            }
        }
    }.show()
}

private fun TerminalView.service(action: String?) {
    context.startService(Intent(context, KeepAliveService::class.java).setAction(action))
}

private fun TerminalView.showText() {
    val view = TextView(context).apply {
        text = Native.text(Sessions.current).orEmpty()
        typeface = android.graphics.Typeface.MONOSPACE
        setTextIsSelectable(true)
        setPadding(32, 32, 32, 32)
    }
    AlertDialog.Builder(context).setView(ScrollView(context).apply { addView(view) }).show()
}

private fun TerminalView.chooseSession() {
    val names = Array(Sessions.count) { "Sesión ${it + 1}" }
    AlertDialog.Builder(context)
        .setSingleChoiceItems(names, Sessions.index) { dialog, which ->
            Sessions.select(which)
            refresh()
            dialog.dismiss()
        }
        .show()
}

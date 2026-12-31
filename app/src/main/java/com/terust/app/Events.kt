package com.terust.app

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.ClipData
import android.content.ClipboardManager
import android.os.VibrationEffect
import android.os.Vibrator
import android.widget.Toast

fun TerminalView.handleEvent(event: String) {
    val (kind, value) = event.split('\t', limit = 2).takeIf { it.size == 2 } ?: return
    when (kind) {
        "toast" -> Toast.makeText(context, value, Toast.LENGTH_SHORT).show()
        "clip" -> {
            context.getSystemService(ClipboardManager::class.java)
                .setPrimaryClip(ClipData.newPlainText("Terust", value))
            Toast.makeText(context, "Copiado", Toast.LENGTH_SHORT).show()
        }
        "vibrate" -> context.getSystemService(Vibrator::class.java).vibrate(
            VibrationEffect.createOneShot(
                value.toLongOrNull()?.coerceIn(1L, 2000L) ?: 200L,
                VibrationEffect.DEFAULT_AMPLITUDE,
            ),
        )
        "notify" -> {
            val manager = context.getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(
                NotificationChannel("events", "Avisos", NotificationManager.IMPORTANCE_DEFAULT),
            )
            val notification = Notification.Builder(context, "events")
                .setSmallIcon(android.R.drawable.stat_notify_chat)
                .setContentTitle("Terust")
                .setContentText(value)
                .build()
            manager.notify(2, notification)
        }
    }
}

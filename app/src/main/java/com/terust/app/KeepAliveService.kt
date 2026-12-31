package com.terust.app

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.os.IBinder
import android.os.PowerManager

class KeepAliveService : Service() {
    private var wakeLock: PowerManager.WakeLock? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            EXIT -> {
                Sessions.closeAll()
                stopSelf()
                return START_NOT_STICKY
            }
            WAKE -> toggleWakeLock()
        }
        startForeground(1, notification())
        return START_NOT_STICKY
    }

    private fun toggleWakeLock() {
        wakeLock = if (wakeLock == null) {
            getSystemService(PowerManager::class.java)
                .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "terust:wake")
                .apply { acquire() }
        } else {
            wakeLock?.release()
            null
        }
    }

    private fun notification(): Notification {
        val channel = NotificationChannel("terust", "Terust", NotificationManager.IMPORTANCE_LOW)
        getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE,
        )
        val exit = PendingIntent.getService(
            this, 1, Intent(this, KeepAliveService::class.java).setAction(EXIT), PendingIntent.FLAG_IMMUTABLE,
        )
        return Notification.Builder(this, "terust")
            .setSmallIcon(android.R.drawable.stat_notify_sync_noanim)
            .setContentTitle("Terust")
            .setContentText(if (wakeLock != null) "Activo" else "En ejecución")
            .setContentIntent(open)
            .addAction(Notification.Action.Builder(null, "Salir", exit).build())
            .build()
    }

    override fun onDestroy() {
        wakeLock?.release()
        wakeLock = null
        super.onDestroy()
    }

    companion object {
        const val EXIT = "com.terust.app.EXIT"
        const val WAKE = "com.terust.app.WAKE"
    }
}

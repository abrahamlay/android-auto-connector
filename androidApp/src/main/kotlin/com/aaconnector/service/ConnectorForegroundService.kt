package com.aaconnector.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat

/**
 * Foreground service keeping the connection alive when app is backgrounded.
 * Same pattern as AA-Bridge's UsbLinkForegroundService.
 */
class ConnectorForegroundService : Service() {

    companion object {
        const val CHANNEL_ID = "connector_service_channel"
        const val NOTIFICATION_ID = 1001
    }

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val notification = buildNotification("Android Auto Connector is running")
        startForeground(NOTIFICATION_ID, notification)
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Connector Service",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Keeps head unit connection alive"
            }
            val nm = getSystemService(NotificationManager::class.java)
            nm.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(text: String): Notification {
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("Android Auto Connector")
            .setContentText(text)
            .setSmallIcon(android.R.drawable.ic_dialog_info) // Replace with proper icon
            .setOngoing(true)
            .build()
    }
}

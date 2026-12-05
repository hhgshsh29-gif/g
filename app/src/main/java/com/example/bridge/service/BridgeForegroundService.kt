package com.example.bridge.service

import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import com.example.BridgeApp

class BridgeForegroundService : Service() {

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val runtime = (applicationContext as? BridgeApp)?.runtime
        if (runtime == null || !runtime.state.value.isRunning) {
            stopSelf()
            return START_NOT_STICKY
        }

        val notification = BridgeNotifications.buildForegroundNotification(
            context = this,
            actionCount = runtime.state.value.sessionActionCount
        )

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                BridgeNotifications.NOTIFICATION_ID_BRIDGE,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            )
        } else {
            startForeground(BridgeNotifications.NOTIFICATION_ID_BRIDGE, notification)
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        val runtime = (applicationContext as? BridgeApp)?.runtime
        if (runtime != null && runtime.state.value.isRunning) {
            runtime.stopAll("Serviço em primeiro plano encerrado")
        }
        super.onDestroy()
    }

    companion object {
        const val ACTION_START = "com.example.bridge.START_FOREGROUND"

        fun refreshNotification(context: Context, actionCount: Int) {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                ?: return
            val notification = BridgeNotifications.buildForegroundNotification(context, actionCount)
            manager.notify(BridgeNotifications.NOTIFICATION_ID_BRIDGE, notification)
        }
    }
}

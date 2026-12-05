package com.example.bridge.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.example.R
import java.util.concurrent.atomic.AtomicInteger

object BridgeNotifications {
    const val CHANNEL_BRIDGE = "ponte_local_service"
    const val CHANNEL_ALERTS = "ponte_local_alerts"

    const val NOTIFICATION_ID_BRIDGE = 3090
    const val NOTIFICATION_ID_PROMPT = 3091

    private val alertIdCounter = AtomicInteger(4000)

    fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return

        val bridgeChannel = NotificationChannel(
            CHANNEL_BRIDGE,
            context.getString(R.string.notification_channel_bridge_name),
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = context.getString(R.string.notification_channel_bridge_desc)
            setShowBadge(false)
        }

        val alertsChannel = NotificationChannel(
            CHANNEL_ALERTS,
            context.getString(R.string.notification_channel_alerts_name),
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = context.getString(R.string.notification_channel_alerts_desc)
        }

        manager.createNotificationChannel(bridgeChannel)
        manager.createNotificationChannel(alertsChannel)
    }

    fun buildForegroundNotification(context: Context, actionCount: Int): Notification {
        ensureChannels(context)
        val openAppIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentPending = PendingIntent.getActivity(
            context,
            100,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopIntent = Intent(context, BridgeActionReceiver::class.java).apply {
            action = BridgeActionReceiver.ACTION_STOP_ALL
        }
        val stopPending = PendingIntent.getBroadcast(
            context,
            101,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val subtitle = if (actionCount > 0) {
            "Ações registradas: $actionCount • Toque em Parar tudo para encerrar."
        } else {
            context.getString(R.string.notification_bridge_text)
        }

        return NotificationCompat.Builder(context, CHANNEL_BRIDGE)
            .setSmallIcon(android.R.drawable.stat_sys_data_bluetooth)
            .setContentTitle(context.getString(R.string.notification_bridge_title))
            .setContentText(subtitle)
            .setStyle(NotificationCompat.BigTextStyle().bigText(subtitle))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(contentPending)
            .addAction(
                android.R.drawable.ic_menu_close_clear_cancel,
                context.getString(R.string.bridge_stop_all),
                stopPending
            )
            .build()
    }

    fun showBridgeAlertNotification(context: Context, title: String, message: String): Int {
        ensureChannels(context)
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            ?: return -1
        val id = alertIdCounter.incrementAndGet()
        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val pending = PendingIntent.getActivity(
            context,
            id,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_ALERTS)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(title.take(100))
            .setContentText(message.take(240))
            .setStyle(NotificationCompat.BigTextStyle().bigText(message.take(600)))
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(pending)
            .build()
        manager.notify(id, notification)
        return id
    }

    fun showFileConfirmationNotification(context: Context, prompt: PendingPrompt.FileConfirmation) {
        ensureChannels(context)
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return

        val openApp = PendingIntent.getActivity(
            context,
            200,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_NEW_TASK
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val approveIntent = PendingIntent.getBroadcast(
            context,
            201,
            Intent(context, BridgeActionReceiver::class.java).apply {
                action = BridgeActionReceiver.ACTION_PROMPT_APPROVE
                putExtra(BridgeActionReceiver.EXTRA_PROMPT_ID, prompt.id)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val denyIntent = PendingIntent.getBroadcast(
            context,
            202,
            Intent(context, BridgeActionReceiver::class.java).apply {
                action = BridgeActionReceiver.ACTION_PROMPT_DENY
                putExtra(BridgeActionReceiver.EXTRA_PROMPT_ID, prompt.id)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val verb = if (prompt.actionType == "DELETE") "Apagar arquivo" else "Escrever arquivo"
        val body = "${prompt.folderAlias}/${prompt.path}" +
            if (prompt.preview.isNotBlank()) "\n${prompt.preview}" else ""

        val notification = NotificationCompat.Builder(context, CHANNEL_ALERTS)
            .setSmallIcon(android.R.drawable.ic_dialog_alert)
            .setContentTitle("Confirmação: $verb")
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(openApp)
            .addAction(android.R.drawable.ic_menu_save, "Confirmar", approveIntent)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Recusar", denyIntent)
            .build()

        manager.notify(NOTIFICATION_ID_PROMPT, notification)
    }

    fun showThreeOptionNotification(context: Context, prompt: PendingPrompt.ThreeOptionDialog) {
        ensureChannels(context)
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return

        val openApp = PendingIntent.getActivity(
            context,
            300,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_NEW_TASK
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val builder = NotificationCompat.Builder(context, CHANNEL_ALERTS)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(prompt.title.take(100))
            .setContentText(prompt.message.take(240))
            .setStyle(NotificationCompat.BigTextStyle().bigText(prompt.message.take(500)))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(openApp)

        prompt.options.take(3).forEachIndexed { idx, label ->
            val optionPending = PendingIntent.getBroadcast(
                context,
                310 + idx,
                Intent(context, BridgeActionReceiver::class.java).apply {
                    action = BridgeActionReceiver.ACTION_DIALOG_OPTION
                    putExtra(BridgeActionReceiver.EXTRA_PROMPT_ID, prompt.id)
                    putExtra(BridgeActionReceiver.EXTRA_OPTION_INDEX, idx)
                },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            builder.addAction(0, label.take(24), optionPending)
        }

        manager.notify(NOTIFICATION_ID_PROMPT, builder.build())
    }

    fun clearPromptNotification(context: Context) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        manager.cancel(NOTIFICATION_ID_PROMPT)
    }
}

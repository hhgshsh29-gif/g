package com.example.bridge.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.BridgeApp

class BridgeActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val runtime = (context.applicationContext as? BridgeApp)?.runtime ?: return
        when (intent.action) {
            ACTION_STOP_ALL -> {
                runtime.stopAll(reason = "Botão Parar tudo acionado na notificação")
            }
            ACTION_PROMPT_APPROVE -> {
                val id = intent.getStringExtra(EXTRA_PROMPT_ID)
                runtime.promptManager.resolveFileConfirmation(id, approved = true)
            }
            ACTION_PROMPT_DENY -> {
                val id = intent.getStringExtra(EXTRA_PROMPT_ID)
                runtime.promptManager.resolveFileConfirmation(id, approved = false)
            }
            ACTION_DIALOG_OPTION -> {
                val id = intent.getStringExtra(EXTRA_PROMPT_ID)
                val idx = intent.getIntExtra(EXTRA_OPTION_INDEX, -1)
                runtime.promptManager.resolveThreeOptionDialog(
                    promptId = id,
                    selectedIndex = if (idx >= 0) idx else null
                )
            }
        }
    }

    companion object {
        const val ACTION_STOP_ALL = "com.example.bridge.ACTION_STOP_ALL"
        const val ACTION_PROMPT_APPROVE = "com.example.bridge.ACTION_PROMPT_APPROVE"
        const val ACTION_PROMPT_DENY = "com.example.bridge.ACTION_PROMPT_DENY"
        const val ACTION_DIALOG_OPTION = "com.example.bridge.ACTION_DIALOG_OPTION"
        const val EXTRA_PROMPT_ID = "prompt_id"
        const val EXTRA_OPTION_INDEX = "option_index"
    }
}

package com.example

import android.app.Application
import com.example.bridge.service.BridgeNotifications
import com.example.bridge.service.BridgeRuntime

class BridgeApp : Application() {
    lateinit var runtime: BridgeRuntime
        private set

    override fun onCreate() {
        super.onCreate()
        BridgeNotifications.ensureChannels(this)
        runtime = BridgeRuntime(this)
    }
}

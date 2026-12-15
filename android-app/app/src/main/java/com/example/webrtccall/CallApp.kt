package com.example.webrtccall

import android.app.Application
import com.example.webrtccall.service.CallNotificationManager

class CallApp : Application() {
    override fun onCreate() {
        super.onCreate()
        CallNotificationManager.createChannels(this)
    }
}

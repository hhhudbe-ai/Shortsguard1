package com.shortsguard.app.notify

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.shortsguard.app.service.ShortsGuardService

class ActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            ACTION_STOP -> {
                // "I'm done": leave the short-video app right away.
                ShortsGuardService.instance?.leaveToHome()
                Notifier.cancelWarning(context)
            }
            ACTION_CONTINUE -> Notifier.cancelWarning(context)
        }
    }

    companion object {
        const val ACTION_STOP = "com.shortsguard.app.ACTION_STOP"
        const val ACTION_CONTINUE = "com.shortsguard.app.ACTION_CONTINUE"
    }
}

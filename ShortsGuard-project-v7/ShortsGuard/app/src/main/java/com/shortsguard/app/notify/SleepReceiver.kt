package com.shortsguard.app.notify

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.shortsguard.app.service.SleepMode

/** Woken silently at each sleep-time step. */
class SleepReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        SleepMode.sync(context)
    }
}

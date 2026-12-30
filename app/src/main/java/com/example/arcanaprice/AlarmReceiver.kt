package com.example.arcanaprice

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        Schedule.enqueueImmediate(context)
        Schedule.alarm(context)
    }
}

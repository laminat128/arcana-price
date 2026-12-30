package com.example.arcanaprice

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import java.util.concurrent.TimeUnit

internal object Schedule {
    fun ensure(context: Context) {
        val minutes = PriceStore.intervalMinutes(context)
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()
        val periodic = PeriodicWorkRequestBuilder<PriceWorker>(minutes, TimeUnit.MINUTES)
            .setConstraints(constraints)
            .setInitialDelay(2, TimeUnit.MINUTES)
            .build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            Config.WORK_PERIODIC,
            ExistingPeriodicWorkPolicy.UPDATE,
            periodic,
        )
        alarm(context, minutes)
    }

    fun enqueueImmediate(context: Context) {
        val request = OneTimeWorkRequestBuilder<PriceWorker>()
            .setConstraints(
                Constraints.Builder()
                    .setRequiredNetworkType(NetworkType.CONNECTED)
                    .build(),
            )
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(
            Config.WORK_ONESHOT,
            ExistingWorkPolicy.KEEP,
            request,
        )
    }

    fun alarm(context: Context, minutes: Long = PriceStore.intervalMinutes(context)) {
        val manager = context.getSystemService(AlarmManager::class.java) ?: return
        val intent = Intent(context, AlarmReceiver::class.java)
        val pending = PendingIntent.getBroadcast(
            context,
            Config.ALARM_REQUEST_CODE,
            intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        manager.setAndAllowWhileIdle(
            AlarmManager.ELAPSED_REALTIME_WAKEUP,
            SystemClock.elapsedRealtime() + minutes * 60_000L,
            pending,
        )
    }
}

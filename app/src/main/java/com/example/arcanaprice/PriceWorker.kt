package com.example.arcanaprice

import android.content.Context
import androidx.work.Worker
import androidx.work.WorkerParameters

class PriceWorker(context: Context, params: WorkerParameters) : Worker(context, params) {
    override fun doWork(): Result = try {
        PriceChecker.check(applicationContext)
        Result.success()
    } catch (_: Exception) {
        Result.retry()
    }
}

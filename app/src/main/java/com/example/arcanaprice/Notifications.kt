package com.example.arcanaprice

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build

internal object Notifications {
    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        if (manager.getNotificationChannel(Config.CHANNEL_ID) != null) return
        val channel = NotificationChannel(
            Config.CHANNEL_ID,
            L10n.t(context, "Цены на аркану", "Arcana prices"),
            NotificationManager.IMPORTANCE_DEFAULT,
        ).apply {
            description = L10n.t(context, "Уведомления о снижении цены", "Price drop alerts")
        }
        manager.createNotificationChannel(channel)
    }

    fun priceAlert(context: Context, offer: Offer, delta: Double, recordLow: Boolean) {
        ensureChannel(context)
        val price = L10n.money(offer.rubPrice, "₽")
        val drop = L10n.money(delta, "₽")
        val title = L10n.t(context, "Аркана подешевела!", "Arcana price dropped!")
        val body = if (PriceStore.language(context) == "ru") {
            "$price · ${offer.sourceName} (${offer.region}) −$drop" +
                if (recordLow) " · новый минимум" else ""
        } else {
            "$price · ${offer.sourceName} (${offer.region}) −$drop" +
                if (recordLow) " · new record low" else ""
        }
        show(context, title, body)
    }

    fun changeAlert(context: Context, offer: Offer, delta: Double) {
        ensureChannel(context)
        val title = L10n.t(context, "Цена арканы изменилась", "Arcana price changed")
        val sign = if (delta > 0) "+" else "−"
        val body = L10n.money(offer.rubPrice, "₽") + " · " + offer.sourceName +
            " ($sign${L10n.money(kotlin.math.abs(delta), "₽")})"
        show(context, title, body)
    }

    fun test(context: Context) {
        ensureChannel(context)
        show(
            context,
            L10n.t(context, "Проверка уведомлений", "Notification test"),
            L10n.t(
                context,
                "Уведомления о снижении цены включены.",
                "Price drop notifications are enabled.",
            ),
        )
    }

    private fun show(context: Context, title: String, body: String) {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or
                Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val pending = PendingIntent.getActivity(
            context,
            1,
            intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Notification.Builder(context, Config.CHANNEL_ID)
        } else {
            @Suppress("DEPRECATION")
            Notification.Builder(context)
        }
        val notification = builder
            .setSmallIcon(R.drawable.ic_stat_price)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(Notification.BigTextStyle().bigText(body))
            .setContentIntent(pending)
            .setAutoCancel(true)
            .setPriority(Notification.PRIORITY_DEFAULT)
            .build()
        context.getSystemService(NotificationManager::class.java)?.notify(
            Config.NOTIFICATION_ID,
            notification,
        )
    }
}

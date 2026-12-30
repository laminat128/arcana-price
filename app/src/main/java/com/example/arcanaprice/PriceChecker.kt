package com.example.arcanaprice

import android.content.Context

internal object PriceChecker {
    @Synchronized
    fun check(context: Context): Snapshot {
        val previous = PriceStore.loadSnapshot(context)
        val prevBest = PriceStore.lastBest(context)
        val (offers, rates, errors) = PriceSources.fetchAll(
            enabled = PriceStore.enabledSources(context),
            previousRates = PriceStore.loadRates(context),
        )
        val now = System.currentTimeMillis()
        if (rates != null) PriceStore.saveRates(context, rates)
        PriceStore.setLastCheckMs(context, now)

        if (offers.isEmpty()) {
            val kept = previous.copy(errors = errors, atMillis = previous.atMillis)
            PriceStore.saveSnapshot(context, kept)
            return kept
        }

        val snapshot = Snapshot(offers, errors, rates ?: previous.rates, now)
        val best = snapshot.cheapest ?: return previous
        PriceStore.saveSnapshot(context, snapshot)
        PriceStore.appendHistory(context, HistoryPoint(now, best.rubPrice, best.sourceId))

        val record = PriceStore.lowestEver(context)
        val isRecord = record <= 0 || best.rubPrice < record - 0.5
        if (isRecord) PriceStore.setLowestEver(context, best.rubPrice)

        if (prevBest > 0) {
            val diff = best.rubPrice - prevBest
            if (diff < -0.5 && PriceStore.notifyDrop(context)) {
                Notifications.priceAlert(context, best, -diff, isRecord)
            } else if (diff > 0.5 && PriceStore.notifyAny(context)) {
                Notifications.changeAlert(context, best, diff)
            }
        }
        PriceStore.setLastBest(context, best.rubPrice)
        return snapshot
    }
}

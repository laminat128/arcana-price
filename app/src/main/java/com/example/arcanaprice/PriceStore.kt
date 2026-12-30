package com.example.arcanaprice

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

internal object PriceStore {
    private fun prefs(context: Context) =
        context.getSharedPreferences(Config.PREFS, Context.MODE_PRIVATE)

    fun loadSnapshot(context: Context): Snapshot {
        val raw = prefs(context).getString(Config.KEY_SNAPSHOT, null) ?: return Snapshot.EMPTY
        return runCatching { Snapshot.fromJson(JSONObject(raw)) }.getOrDefault(Snapshot.EMPTY)
    }

    fun saveSnapshot(context: Context, snapshot: Snapshot) {
        prefs(context).edit().putString(Config.KEY_SNAPSHOT, snapshot.toJson().toString()).apply()
    }

    fun loadRates(context: Context): Rates? {
        val raw = prefs(context).getString(Config.KEY_RATES, null) ?: return null
        return runCatching { Rates.fromJson(JSONObject(raw)) }.getOrNull()
    }

    fun saveRates(context: Context, rates: Rates) {
        prefs(context).edit().putString(Config.KEY_RATES, rates.toJson().toString()).apply()
    }

    fun loadHistory(context: Context): List<HistoryPoint> {
        val raw = prefs(context).getString(Config.KEY_HISTORY, null) ?: return emptyList()
        val arr = runCatching { JSONArray(raw) }.getOrNull() ?: return emptyList()
        return (0 until arr.length()).mapNotNull { i ->
            arr.optJSONObject(i)?.let(HistoryPoint::fromJson)
        }.filter { it.rubPrice > 0 }
    }

    fun appendHistory(context: Context, point: HistoryPoint) {
        val list = loadHistory(context).toMutableList()
        val last = list.lastOrNull()
        if (last != null && last.atMillis > point.atMillis - 60_000 && last.rubPrice == point.rubPrice) {
            list[list.lastIndex] = point
        } else {
            list.add(point)
        }
        while (list.size > 120) list.removeAt(0)
        val arr = JSONArray()
        list.forEach { arr.put(it.toJson()) }
        prefs(context).edit().putString(Config.KEY_HISTORY, arr.toString()).apply()
    }

    fun lastBest(context: Context): Double =
        prefs(context).getFloat(Config.KEY_LAST_BEST, 0f).toDouble()

    fun setLastBest(context: Context, value: Double) {
        prefs(context).edit().putFloat(Config.KEY_LAST_BEST, value.toFloat()).apply()
    }

    fun lowestEver(context: Context): Double =
        prefs(context).getFloat(Config.KEY_LOWEST_EVER, 0f).toDouble()

    fun setLowestEver(context: Context, value: Double) {
        prefs(context).edit().putFloat(Config.KEY_LOWEST_EVER, value.toFloat()).apply()
    }

    fun lastCheckMs(context: Context): Long =
        prefs(context).getLong(Config.KEY_LAST_CHECK_MS, 0L)

    fun setLastCheckMs(context: Context, value: Long) {
        prefs(context).edit().putLong(Config.KEY_LAST_CHECK_MS, value).apply()
    }

    fun intervalMinutes(context: Context): Long =
        prefs(context).getLong(Config.KEY_INTERVAL_MIN, Config.DEFAULT_INTERVAL_MIN).coerceIn(15, 180)

    fun setIntervalMinutes(context: Context, minutes: Long) {
        prefs(context).edit().putLong(Config.KEY_INTERVAL_MIN, minutes.coerceIn(15, 180)).apply()
    }

    fun notifyDrop(context: Context): Boolean =
        prefs(context).getBoolean(Config.KEY_NOTIFY_DROP, true)

    fun setNotifyDrop(context: Context, value: Boolean) {
        prefs(context).edit().putBoolean(Config.KEY_NOTIFY_DROP, value).apply()
    }

    fun notifyAny(context: Context): Boolean =
        prefs(context).getBoolean(Config.KEY_NOTIFY_ANY, false)

    fun setNotifyAny(context: Context, value: Boolean) {
        prefs(context).edit().putBoolean(Config.KEY_NOTIFY_ANY, value).apply()
    }

    fun enabledSources(context: Context): Set<String> {
        val raw = prefs(context).getStringSet(Config.KEY_SOURCES, null)
        return if (raw.isNullOrEmpty()) Config.ALL_SOURCES.toSet()
        else raw.filter { it in Config.ALL_SOURCES }.toSet().ifEmpty { setOf(Config.SRC_STEAM_RUB) }
    }

    fun setEnabledSources(context: Context, sources: Set<String>) {
        prefs(context).edit().putStringSet(Config.KEY_SOURCES, sources).apply()
    }

    fun language(context: Context): String {
        val saved = prefs(context).getString(Config.KEY_LANGUAGE, "")
        if (!saved.isNullOrBlank()) return saved
        return if (context.resources.configuration.locale.language.startsWith("ru")) "ru" else "en"
    }

    fun setLanguage(context: Context, lang: String) {
        prefs(context).edit().putString(Config.KEY_LANGUAGE, lang).apply()
    }

    fun lightTheme(context: Context): Boolean =
        prefs(context).getBoolean(Config.KEY_LIGHT, false)

    fun setLightTheme(context: Context, value: Boolean) {
        prefs(context).edit().putBoolean(Config.KEY_LIGHT, value).apply()
    }

    fun notificationAsked(context: Context): Boolean =
        prefs(context).getBoolean(Config.KEY_NOTIFICATION_ASKED, false)

    fun setNotificationAsked(context: Context, value: Boolean) {
        prefs(context).edit().putBoolean(Config.KEY_NOTIFICATION_ASKED, value).apply()
    }
}

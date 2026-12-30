package com.example.arcanaprice

import org.json.JSONArray
import org.json.JSONObject

data class Rates(
    val usdRub: Double,
    val eurRub: Double,
    val atMillis: Long,
    val source: String,
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("usdRub", usdRub)
        put("eurRub", eurRub)
        put("atMillis", atMillis)
        put("source", source)
    }

    companion object {
        fun fromJson(o: JSONObject): Rates = Rates(
            usdRub = o.optDouble("usdRub", 0.0),
            eurRub = o.optDouble("eurRub", 0.0),
            atMillis = o.optLong("atMillis", 0L),
            source = o.optString("source", ""),
        )
    }
}

data class Offer(
    val sourceId: String,
    val sourceName: String,
    val region: String,
    val originalPrice: Double,
    val currency: String,
    val rubPrice: Double,
    val quantity: Int,
    val medianRub: Double,
    val url: String,
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("sourceId", sourceId)
        put("sourceName", sourceName)
        put("region", region)
        put("originalPrice", originalPrice)
        put("currency", currency)
        put("rubPrice", rubPrice)
        put("quantity", quantity)
        put("medianRub", medianRub)
        put("url", url)
    }

    companion object {
        fun fromJson(o: JSONObject): Offer = Offer(
            sourceId = o.optString("sourceId"),
            sourceName = o.optString("sourceName"),
            region = o.optString("region"),
            originalPrice = o.optDouble("originalPrice", 0.0),
            currency = o.optString("currency", "RUB"),
            rubPrice = o.optDouble("rubPrice", 0.0),
            quantity = o.optInt("quantity", 0),
            medianRub = o.optDouble("medianRub", 0.0),
            url = o.optString("url"),
        )
    }
}

data class Snapshot(
    val offers: List<Offer>,
    val errors: List<String>,
    val rates: Rates?,
    val atMillis: Long,
) {
    val cheapest: Offer? get() = offers.minByOrNull { it.rubPrice }

    fun toJson(): JSONObject = JSONObject().apply {
        put("atMillis", atMillis)
        put("rates", rates?.toJson())
        put("offers", JSONArray().also { arr -> offers.forEach { arr.put(it.toJson()) } })
        put("errors", JSONArray().also { arr -> errors.forEach { arr.put(it) } })
    }

    companion object {
        fun fromJson(o: JSONObject): Snapshot {
            val offersJson = o.optJSONArray("offers") ?: JSONArray()
            val errorsJson = o.optJSONArray("errors") ?: JSONArray()
            return Snapshot(
                offers = (0 until offersJson.length()).mapNotNull {
                    offersJson.optJSONObject(it)?.let(Offer::fromJson)
                }.filter { it.rubPrice > 0 }.sortedBy { it.rubPrice },
                errors = (0 until errorsJson.length()).mapNotNull { errorsJson.optString(it) },
                rates = o.optJSONObject("rates")?.let(Rates::fromJson),
                atMillis = o.optLong("atMillis", 0L),
            )
        }

        val EMPTY = Snapshot(emptyList(), emptyList(), null, 0L)
    }
}

data class HistoryPoint(val atMillis: Long, val rubPrice: Double, val sourceId: String) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("t", atMillis)
        put("p", rubPrice)
        put("s", sourceId)
    }

    companion object {
        fun fromJson(o: JSONObject): HistoryPoint = HistoryPoint(
            atMillis = o.optLong("t"),
            rubPrice = o.optDouble("p", 0.0),
            sourceId = o.optString("s"),
        )
    }
}

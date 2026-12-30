package com.example.arcanaprice

import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.Callable
import java.util.concurrent.Executors
import java.util.concurrent.Future
import java.util.concurrent.TimeUnit

internal object PriceSources {
    data class SourceResult(val offer: Offer?, val error: String?)

    fun fetchRates(): Rates {
        val cbrError = runCatching {
            val data = JSONObject(Net.text(Config.CBR_RATES, maxBytes = 400_000))
            val valute = data.getJSONObject("Valute")
            val usd = valute.getJSONObject("USD").optDouble("Value", 0.0)
            val eur = valute.getJSONObject("EUR").optDouble("Value", 0.0)
            if (usd > 10 && eur > 10) {
                return Rates(usd, eur, System.currentTimeMillis(), "ЦБ РФ")
            }
            throw IOException("Invalid CBR rates")
        }.exceptionOrNull()
        val data = JSONObject(Net.text(Config.ER_RATES, maxBytes = 400_000))
        val r = data.getJSONObject("rates")
        val rub = r.optDouble("RUB", 0.0)
        val usdRate = r.optDouble("USD", 0.0)
        val eurRate = r.optDouble("EUR", 0.0)
        if (rub <= 0 || usdRate <= 0 || eurRate <= 0) {
            throw IOException("Invalid exchange rates (${cbrError?.message ?: "no details"})")
        }
        return Rates(rub, rub / eurRate, System.currentTimeMillis(), "exchangerate-api")
    }

    fun steamRub(): SourceResult = steam(
        currencyCode = 5,
        currency = "RUB",
        sourceId = Config.SRC_STEAM_RUB,
        region = "РФ",
        rubPerUnit = 1.0,
    )

    fun steamUsd(rates: Rates): SourceResult = steam(
        currencyCode = 1,
        currency = "USD",
        sourceId = Config.SRC_STEAM_USD,
        region = "США",
        rubPerUnit = rates.usdRub,
    )

    fun steamEur(rates: Rates): SourceResult = steam(
        currencyCode = 3,
        currency = "EUR",
        sourceId = Config.SRC_STEAM_EUR,
        region = "Европа",
        rubPerUnit = rates.eurRub,
    )

    private fun steam(
        currencyCode: Int,
        currency: String,
        sourceId: String,
        region: String,
        rubPerUnit: Double,
    ): SourceResult = try {
        val url = Config.STEAM_OVERVIEW.replace("{CURRENCY}", currencyCode.toString())
        val data = JSONObject(Net.text(url, maxBytes = 100_000))
        if (!data.optBoolean("success")) throw IOException("Steam Market недоступен")
        val lowest = parseMoney(data.optString("lowest_price"))
        if (lowest <= 0) {
            SourceResult(null, "Steam ($currency): нет предложений")
        } else {
            val median = parseMoney(data.optString("median_price"))
            val volume = data.optString("volume").filter { it.isDigit() }.toIntOrNull() ?: 0
            SourceResult(
                Offer(
                    sourceId = sourceId,
                    sourceName = "Steam Market",
                    region = region,
                    originalPrice = lowest,
                    currency = currency,
                    rubPrice = lowest * rubPerUnit,
                    quantity = volume,
                    medianRub = median * rubPerUnit,
                    url = Config.STEAM_LISTING,
                ),
                null,
            )
        }
    } catch (e: Exception) {
        SourceResult(null, "Steam ($currency): ${e.message ?: "ошибка сети"}")
    }

    fun skinport(rates: Rates): SourceResult {
        return try {
            val json = Net.text(Config.SKINPORT_ITEMS, br = true, maxBytes = 3L * 1024 * 1024, timeoutMs = 20_000)
            val obj = extractExactObject(json, Config.ITEM_NAME)
                ?: return SourceResult(null, "Skinport: аркана не найдена")
            val minPrice = obj.optDouble("min_price", 0.0)
            if (minPrice <= 0) return SourceResult(null, "Skinport: нет в наличии")
            val suggested = obj.optDouble("suggested_price", 0.0)
            val quantity = obj.optInt("quantity", 0)
            val page = obj.optString("item_page").ifBlank { Config.SKINPORT_ITEM_PAGE }
            SourceResult(
                Offer(
                    sourceId = Config.SRC_SKINPORT,
                    sourceName = "Skinport",
                    region = "Европа",
                    originalPrice = minPrice,
                    currency = "EUR",
                    rubPrice = minPrice * rates.eurRub,
                    quantity = quantity,
                    medianRub = suggested * rates.eurRub,
                    url = page,
                ),
                null,
            )
        } catch (e: Exception) {
            SourceResult(null, "Skinport: ${e.message ?: "ошибка сети"}")
        }
    }

    fun lisSkins(rates: Rates): SourceResult {
        return try {
        val json = Net.text(Config.LIS_SKINS_EXPORT, maxBytes = 4L * 1024 * 1024, timeoutMs = 20_000)
        val array = JSONArray(json)
        var found: JSONObject? = null
        for (i in 0 until array.length()) {
            val item = array.optJSONObject(i) ?: continue
            if (item.optString("name") == Config.ITEM_NAME) {
                found = item
                break
            }
        }
        if (found == null) return SourceResult(null, "LIS-SKINS: аркана не найдена")
        val price = found.optDouble("price", 0.0)
        if (price <= 0) return SourceResult(null, "LIS-SKINS: нет в наличии")
        SourceResult(
            Offer(
                sourceId = Config.SRC_LISSKINS,
                sourceName = "LIS-SKINS",
                region = "Международный",
                originalPrice = price,
                currency = "USD",
                rubPrice = price * rates.usdRub,
                quantity = found.optInt("count", 0),
                medianRub = 0.0,
                url = found.optString("url").ifBlank { Config.LIS_SKINS_ITEM_PAGE },
            ),
            null,
        )
        } catch (e: Exception) {
            SourceResult(null, "LIS-SKINS: ${e.message ?: "ошибка сети"}")
        }
    }

    fun dota2Net(): SourceResult {
        return try {
        val json = Net.text(Config.DOTA2NET_PRICES, maxBytes = 3L * 1024 * 1024, timeoutMs = 20_000)
        val items = JSONObject(json).optJSONArray("items")
            ?: return SourceResult(null, "Dota2.net: неверный ответ")
        var sellerPrice = 0.0
        var volume = 0
        for (i in 0 until items.length()) {
            val item = items.optJSONObject(i) ?: continue
            if (item.optString("market_hash_name") == Config.ITEM_NAME) {
                sellerPrice = item.optString("price").toDoubleOrNull() ?: 0.0
                volume = item.optInt("volume", 0)
                break
            }
        }
        if (sellerPrice <= 0) return SourceResult(null, "Dota2.net: нет в наличии")

        var buyerPrice = sellerPrice * 1.0078
        var link = Config.DOTA2NET_SEARCH
        try {
            for (page in 1..3) {
                val url = Config.DOTA2NET_AJAX.replace("{PAGE}", page.toString())
                val response = JSONArray(Net.text(url, maxBytes = 600_000, timeoutMs = 15_000))
                val listings = response.optJSONArray(0) ?: break
                var exact: JSONArray? = null
                for (i in 0 until listings.length()) {
                    val entry = listings.optJSONArray(i) ?: continue
                    if (entry.optString(2) == Config.ITEM_NAME) {
                        exact = entry
                        break
                    }
                }
                if (exact != null) {
                    val classId = exact.optLong(0)
                    val instanceId = exact.optLong(1)
                    val listedPrice = exact.optDouble(3, sellerPrice)
                    if (listedPrice > 0) buyerPrice = listedPrice * 1.0078
                    link = Config.DOTA2NET_ITEM
                        .replace("{CLASS}", classId.toString())
                        .replace("{INSTANCE}", instanceId.toString())
                    val pageHtml = Net.text(link, maxBytes = 400_000, timeoutMs = 12_000)
                    val title = Regex("""<title[^>]*>Купить\s+Fluttering Breeze\s+([\d\s\u00A0.,]+)\s*₽""")
                        .find(pageHtml)?.groupValues?.get(1)
                    val fromTitle = title?.let { parseMoney(it) } ?: 0.0
                    if (fromTitle > 0) buyerPrice = fromTitle
                    break
                }
                val totalPages = response.optInt(1, 1)
                if (page >= totalPages) break
            }
        } catch (_: Exception) {
            // Точная ссылка и цена покупателя опциональны — оставляем цену из прайс-листа
        }
        SourceResult(
            Offer(
                sourceId = Config.SRC_DOTA2NET,
                sourceName = "Dota2.net",
                region = "РФ",
                originalPrice = buyerPrice,
                currency = "RUB",
                rubPrice = buyerPrice,
                quantity = volume,
                medianRub = 0.0,
                url = link,
            ),
            null,
        )
        } catch (e: Exception) {
            SourceResult(null, "Dota2.net: ${e.message ?: "ошибка сети"}")
        }
    }

    private fun extractExactObject(json: String, name: String): JSONObject? {
        val needle = "\"market_hash_name\":\"$name\""
        val at = json.indexOf(needle)
        if (at < 0) return null
        val start = json.lastIndexOf('{', at)
        if (start < 0) return null
        var depth = 0
        var inString = false
        var escaped = false
        for (i in start until json.length) {
            val c = json[i]
            if (inString) {
                when {
                    escaped -> escaped = false
                    c == '\\' -> escaped = true
                    c == '"' -> inString = false
                }
            } else {
                when (c) {
                    '"' -> inString = true
                    '{' -> depth++
                    '}' -> {
                        depth--
                        if (depth == 0) return JSONObject(json.substring(start, i + 1))
                    }
                }
            }
        }
        return null
    }

    internal fun parseMoney(raw: String): Double {
        val cleaned = raw.replace('\u00A0', ' ').replace('\u202F', ' ').trim()
        val match = Regex("""\d[\d .,'’]*(?:[.,]\d{1,2})?""").find(cleaned) ?: return 0.0
        var text = match.value.replace(" ", "").replace("'", "").replace("’", "")
        val comma = text.lastIndexOf(',')
        val dot = text.lastIndexOf('.')
        text = when {
            comma >= 0 && dot >= 0 -> if (comma > dot) {
                text.replace(".", "").replace(',', '.')
            } else {
                text.replace(",", "")
            }
            comma >= 0 -> if (text.length - comma - 1 == 3) {
                text.replace(",", "")
            } else {
                text.replace(',', '.')
            }
            dot >= 0 && text.count { it == '.' } > 1 -> {
                val last = text.lastIndexOf('.')
                text.substring(0, last).replace(".", "") + text.substring(last)
            }
            else -> text
        }
        return text.toDoubleOrNull() ?: 0.0
    }

    fun fetchAll(
        enabled: Set<String>,
        previousRates: Rates?,
    ): Triple<List<Offer>, Rates?, List<String>> {
        val pool = Executors.newFixedThreadPool(6)
        val errors = mutableListOf<String>()
        val rates: Rates? = try {
            fetchRates()
        } catch (e: Exception) {
            previousRates?.let { cached ->
                errors.add("Курсы валют: использован сохранённый курс")
                cached
            } ?: run {
                errors.add("Курсы валют: ${e.message ?: "недоступны"}")
                null
            }
        }
        val tasks = mutableMapOf<String, Future<SourceResult>>()
        if (Config.SRC_STEAM_RUB in enabled) tasks[Config.SRC_STEAM_RUB] = pool.submit(
            Callable { steamRub() },
        )
        if (Config.SRC_LISSKINS in enabled) {
            tasks[Config.SRC_LISSKINS] = pool.submit(
                Callable {
                    if (rates == null) SourceResult(null, "LIS-SKINS: нет курса USD → ₽")
                    else lisSkins(rates)
                },
            )
        }
        if (Config.SRC_DOTA2NET in enabled) {
            tasks[Config.SRC_DOTA2NET] = pool.submit(Callable { dota2Net() })
        }
        if (Config.SRC_SKINPORT in enabled) {
            tasks[Config.SRC_SKINPORT] = pool.submit(
                Callable {
                    if (rates == null) SourceResult(null, "Skinport: нет курса EUR → ₽")
                    else skinport(rates)
                },
            )
        }
        if (Config.SRC_STEAM_USD in enabled) {
            tasks[Config.SRC_STEAM_USD] = pool.submit(
                Callable {
                    if (rates == null) SourceResult(null, "Steam ($): нет курса USD → ₽")
                    else steamUsd(rates)
                },
            )
        }
        if (Config.SRC_STEAM_EUR in enabled) {
            tasks[Config.SRC_STEAM_EUR] = pool.submit(
                Callable {
                    if (rates == null) SourceResult(null, "Steam (€): нет курса EUR → ₽")
                    else steamEur(rates)
                },
            )
        }
        val offers = mutableListOf<Offer>()
        for ((_, future) in tasks) {
            try {
                val result = future.get(25, TimeUnit.SECONDS)
                result.offer?.let { offers.add(it) }
                result.error?.let { errors.add(it) }
            } catch (e: Exception) {
                errors.add("Источник не ответил: ${e.message ?: "таймаут"}")
            }
        }
        pool.shutdownNow()
        return Triple(offers.sortedBy { it.rubPrice }, rates, errors)
    }
}

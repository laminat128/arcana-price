package com.example.arcanaprice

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
        val pool = Executors.newFixedThreadPool(4)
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

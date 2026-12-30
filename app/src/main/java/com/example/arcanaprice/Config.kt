package com.example.arcanaprice

object Config {
    const val PREFS = "arcana_price"
    const val ITEM_NAME = "Roost of the Winter Raven"
    const val ITEM_ENC = "Roost%20of%20the%20Winter%20Raven"
    const val HERO = "Windranger"
    const val ICON_URL =
        "https://community.steamstatic.com/economy/image/" +
            "i0CoZ81Ui0m-9KwlBY1L_18myuGuq1wfhWSaZgMttydbPaERSR0Wqmu7LAocGJazz1j_" +
            "VPnAwvWoIX6a2kV25oLx60zsfh78oYXl6WwO7Pb8bvVod6TAVjbDwrcg6LVoGSznzBlws" +
            "WWDw4qsIy2SalAkD8Z4W6dU5cRVQHnv/360fx360f"

    const val STEAM_OVERVIEW =
        "https://steamcommunity.com/market/priceoverview/?appid=570&currency={CURRENCY}&market_hash_name=$ITEM_ENC"
    const val STEAM_LISTING = "https://steamcommunity.com/market/listings/570/$ITEM_ENC"
    const val SKINPORT_ITEMS = "https://api.skinport.com/v1/items?app_id=570&currency=EUR"
    const val SKINPORT_ITEM_PAGE = "https://skinport.com/dota2/item/roost-of-the-winter-raven"
    const val CBR_RATES = "https://www.cbr-xml-daily.ru/daily_json.js"
    const val ER_RATES = "https://open.er-api.com/v6/latest/USD"

    const val SRC_STEAM_RUB = "steam_rub"
    const val SRC_STEAM_USD = "steam_usd"
    const val SRC_SKINPORT = "skinport"
    val ALL_SOURCES = listOf(SRC_STEAM_RUB, SRC_SKINPORT, SRC_STEAM_USD)

    const val KEY_SNAPSHOT = "snapshot"
    const val KEY_HISTORY = "history"
    const val KEY_LAST_BEST = "last_best_rub"
    const val KEY_LOWEST_EVER = "lowest_ever_rub"
    const val KEY_LAST_CHECK_MS = "last_check_ms"
    const val KEY_RATES = "rates"
    const val KEY_INTERVAL_MIN = "interval_min"
    const val KEY_NOTIFY_DROP = "notify_drop"
    const val KEY_NOTIFY_ANY = "notify_any"
    const val KEY_SOURCES = "sources"
    const val KEY_LANGUAGE = "language"
    const val KEY_LIGHT = "light_theme"
    const val KEY_NOTIFICATION_ASKED = "notification_asked"

    const val DEFAULT_INTERVAL_MIN = 15L
    const val CHANNEL_ID = "arcana_price"
    const val NOTIFICATION_ID = 4101
    const val WORK_PERIODIC = "arcana_price_periodic"
    const val WORK_ONESHOT = "arcana_price_immediate"
    const val ALARM_REQUEST_CODE = 4102
}

package com.example.arcanaprice

object Config {
    const val PREFS = "arcana_price"
    const val ITEM_NAME = "Fluttering Breeze"
    const val ITEM_ENC = "Fluttering%20Breeze"
    const val HERO = "Windranger"
    const val ICON_URL =
        "https://community.steamstatic.com/economy/image/" +
            "i0CoZ81Ui0m-9KwlBY1L_18myuGuq1wfhWSaZgMttydbPaERSR0Wqmu7LAocGJazz1j_" +
            "VPnAwvWoIX6a2lB54ZPg70vuTxrOnITl-DheofT7afJoeKPAWjfCxb8l5OVoFirnkEl2s" +
            "DyBm4mqcnuWa1IiX5ciF-IU8k7vg_OWswo/360fx360f"

    const val STEAM_OVERVIEW =
        "https://steamcommunity.com/market/priceoverview/?appid=570&currency={CURRENCY}&market_hash_name=$ITEM_ENC"
    const val STEAM_LISTING = "https://steamcommunity.com/market/listings/570/$ITEM_ENC"
    const val SKINPORT_ITEMS = "https://api.skinport.com/v1/items?app_id=570&currency=EUR"
    const val SKINPORT_ITEM_PAGE = "https://skinport.com/dota2/item/fluttering-breeze"
    const val CBR_RATES = "https://www.cbr-xml-daily.ru/daily_json.js"
    const val ER_RATES = "https://open.er-api.com/v6/latest/USD"

    const val SRC_STEAM_RUB = "steam_rub"
    const val SRC_STEAM_USD = "steam_usd"
    const val SRC_STEAM_EUR = "steam_eur"
    const val SRC_SKINPORT = "skinport"
    val ALL_SOURCES = listOf(SRC_STEAM_RUB, SRC_SKINPORT, SRC_STEAM_USD, SRC_STEAM_EUR)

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

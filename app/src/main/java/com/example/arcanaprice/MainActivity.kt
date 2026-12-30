package com.example.arcanaprice

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.widget.Button
import android.widget.CheckBox
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors

class MainActivity : Activity() {
    private val executor = Executors.newSingleThreadExecutor()
    private val ui = Handler(Looper.getMainLooper())
    private var refreshing = false
    private var snapshot: Snapshot = Snapshot.EMPTY
    private var lastKnownBest = 0.0
    private var settingsDialog: AlertDialog? = null

    private lateinit var root: LinearLayout
    private lateinit var content: LinearLayout
    private lateinit var statusText: TextView
    private lateinit var refreshButton: TextView
    private lateinit var iconView: View
    private lateinit var palette: Palette

    private data class Palette(
        val bg: Int,
        val card: Int,
        val cardAlt: Int,
        val text: Int,
        val muted: Int,
        val gold: Int,
        val goldBg: Int,
        val green: Int,
        val red: Int,
        val stroke: Int,
    )

    private val dark = Palette(
        bg = 0xFF0E1016.toInt(),
        card = 0xFF181C26.toInt(),
        cardAlt = 0xFF202634.toInt(),
        text = 0xFFF2EFE9.toInt(),
        muted = 0xFF9AA3B2.toInt(),
        gold = 0xFFD4AF37.toInt(),
        goldBg = 0xFF3A2F16.toInt(),
        green = 0xFF58C58E.toInt(),
        red = 0xFFE06A6A.toInt(),
        stroke = 0xFF2E3545.toInt(),
    )

    private val light = Palette(
        bg = 0xFFF4F1EA.toInt(),
        card = 0xFFFFFFFF.toInt(),
        cardAlt = 0xFFEAE5DA.toInt(),
        text = 0xFF1B1E26.toInt(),
        muted = 0xFF656D7A.toInt(),
        gold = 0xFF9A7416.toInt(),
        goldBg = 0xFFF3E6BF.toInt(),
        green = 0xFF238552.toInt(),
        red = 0xFFB52D2D.toInt(),
        stroke = 0xFFD6D0C2.toInt(),
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        palette = if (PriceStore.lightTheme(this)) light else dark
        window.decorView.setBackgroundColor(palette.bg)
        window.statusBarColor = palette.bg
        window.navigationBarColor = palette.bg
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            window.isNavigationBarContrastEnforced = false
        }

        Notifications.ensureChannel(this)
        Schedule.ensure(this)
        askNotificationsIfNeeded()

        root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(palette.bg)
            setOnApplyWindowInsetsListener { v, insets ->
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    val bars = insets.getInsets(
                        WindowInsets.Type.statusBars() or WindowInsets.Type.navigationBars(),
                    )
                    v.setPadding(0, bars.top, 0, bars.bottom)
                } else {
                    @Suppress("DEPRECATION")
                    v.setPadding(0, insets.systemWindowInsetTop, 0, insets.systemWindowInsetBottom)
                }
                insets
            }
        }
        setContentView(root)

        root.addView(buildHeader())
        statusText = TextView(this).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setTextColor(palette.muted)
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(16), dp(6), dp(16), dp(6))
        }
        root.addView(statusText, lp(width = -1, height = -2))

        val scroll = ScrollView(this).apply {
            isFillViewport = false
            overScrollMode = View.OVER_SCROLL_IF_CONTENT_SCROLLS
        }
        content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(4), dp(16), dp(32))
        }
        scroll.addView(content, ViewGroup.LayoutParams(-1, -2))
        root.addView(scroll, lp(width = -1, height = -1, weight = 1f))

        snapshot = PriceStore.loadSnapshot(this)
        lastKnownBest = PriceStore.lastBest(this)
        render()
        loadIcon()

        val intervalMs = PriceStore.intervalMinutes(this) * 60_000L
        val age = System.currentTimeMillis() - PriceStore.lastCheckMs(this)
        if (snapshot.cheapest == null || age > intervalMs) refresh()
    }

    override fun onResume() {
        super.onResume()
        if (snapshot.atMillis == 0L) {
            snapshot = PriceStore.loadSnapshot(this)
            render()
        }
        val age = System.currentTimeMillis() - PriceStore.lastCheckMs(this)
        if (age > PriceStore.intervalMinutes(this) * 60_000L && !refreshing) refresh()
    }

    override fun onDestroy() {
        super.onDestroy()
        settingsDialog?.dismiss()
        executor.shutdownNow()
    }

    private fun askNotificationsIfNeeded() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        if (PriceStore.notificationAsked(this)) return
        if (checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) ==
            android.content.pm.PackageManager.PERMISSION_GRANTED
        ) {
            PriceStore.setNotificationAsked(this, true)
            return
        }
        PriceStore.setNotificationAsked(this, true)
        requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 101)
    }

    private fun buildHeader(): View {
        val bar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(16), dp(18), dp(12), dp(10))
        }
        iconView = View(this).apply {
            background = shape(dp(14), palette.cardAlt, palette.stroke, 1)
        }
        bar.addView(iconView, lp(dp(58), dp(58)))

        val titles = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), 0, dp(8), 0)
        }
        titles.addView(
            TextView(this).apply {
                text = t("Аркана Виндрангера", "Windranger Arcana")
                setTextColor(palette.gold)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
                typeface = android.graphics.Typeface.DEFAULT_BOLD
                letterSpacing = 0.08f
            },
        )
        titles.addView(
            TextView(this).apply {
                text = Config.ITEM_NAME
                setTextColor(palette.text)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f)
                typeface = android.graphics.Typeface.DEFAULT_BOLD
                maxLines = 2
                ellipsize = TextUtils.TruncateAt.END
            },
        )
        bar.addView(titles, lp(width = -1, height = -2, weight = 1f))

        refreshButton = actionButton("↻", 44) { refresh() }
        bar.addView(refreshButton, lp(dp(44), dp(44)))
        bar.addView(actionButton("⚙", 44) { showSettings() }, lp(dp(44), dp(44)).apply {
            leftMargin = dp(6)
        })
        return bar
    }

    private fun actionButton(label: String, sizeDp: Int, click: (View) -> Unit): TextView =
        TextView(this).apply {
            text = label
            gravity = Gravity.CENTER
            setTextColor(palette.gold)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f)
            background = shape(dp(sizeDp / 2), palette.card, palette.stroke, 1)
            setOnClickListener(click)
        }

    private fun render() {
        content.removeAllViews()
        val best = snapshot.cheapest
        if (best == null) {
            content.addView(
                cardView(palette.card, palette.stroke).apply {
                    addView(
                        TextView(context).apply {
                            text = t(
                                "Ищем минимальную цену в интернете…\n" +
                                    "Источники: Steam, LIS-SKINS, Dota2.net, Skinport.",
                                "Searching the internet for the lowest price…\n" +
                                    "Sources: Steam, LIS-SKINS, Dota2.net, Skinport.",
                            )
                            setTextColor(palette.muted)
                            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
                            setPadding(dp(18), dp(18), dp(18), dp(18))
                        },
                    )
                },
                lp(-1, -2).apply { bottomMargin = dp(14) },
            )
        } else {
            content.addView(buildCheapestCard(best), lp(-1, -2).apply { bottomMargin = dp(18) })
            content.addView(sectionTitle(t("Предложения по цене", "Offers by price")), lp(-1, -2))
            snapshot.offers.forEachIndexed { index, offer ->
                content.addView(
                    buildOfferRow(offer, index + 1, best.sourceId == offer.sourceId),
                    lp(-1, -2).apply { bottomMargin = dp(8) },
                )
            }
            content.addView(
                TextView(this).apply {
                    text = t(
                        "Отсортировано по цене в рублях (курс ЦБ РФ). " +
                            "Нажмите на строку, чтобы открыть площадку.",
                        "Sorted by price in RUB (CBR rate). " +
                            "Tap a row to open the marketplace.",
                    )
                    setTextColor(palette.muted)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
                    setPadding(dp(2), dp(4), dp(2), dp(18))
                },
                lp(-1, -2),
            )
            content.addView(buildHistoryCard(), lp(-1, -2).apply { bottomMargin = dp(16) })
        }

        if (snapshot.errors.isNotEmpty()) {
            content.addView(sectionTitle(t("Состояние источников", "Source status")), lp(-1, -2))
            val errBox = cardView(palette.card, palette.stroke).apply {
                setPadding(dp(14), dp(12), dp(14), dp(12))
            }
            snapshot.errors.forEach { message ->
                errBox.addView(
                    TextView(this).apply {
                        text = "• $message"
                        setTextColor(palette.gold)
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                    },
                    lp(-1, -2).apply { bottomMargin = dp(4) },
                )
            }
            content.addView(errBox, lp(-1, -2).apply { bottomMargin = dp(16) })
        }

        content.addView(
            TextView(this).apply {
                text = t(
                    "Автообновление каждые ${PriceStore.intervalMinutes(this@MainActivity)} мин · " +
                        "уведомление при снижении цены. v1.2",
                    "Auto-refresh every ${PriceStore.intervalMinutes(this@MainActivity)} min · " +
                        "alert on price drop. v1.2",
                )
                setTextColor(palette.muted)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
                gravity = Gravity.CENTER
                setPadding(dp(8), dp(8), dp(8), dp(4))
            },
            lp(-1, -2),
        )
        updateStatus()
    }

    private fun buildCheapestCard(best: Offer): View {
        val card = cardView(palette.cardAlt, palette.gold, 2).apply {
            setPadding(dp(18), dp(16), dp(18), dp(16))
        }
        val badge = TextView(this).apply {
            text = t("◆ САМЫЙ ДЕШЁВЫЙ", "◆ LOWEST PRICE")
            setTextColor(palette.goldBg)
            setBackgroundColor(palette.gold)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
            typeface = android.graphics.Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setPadding(dp(10), dp(4), dp(10), dp(4))
        }
        card.addView(badge, lp(-2, -2).apply { bottomMargin = dp(10) })

        card.addView(
            TextView(this).apply {
                text = L10n.money(best.rubPrice, "₽")
                setTextColor(palette.text)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 34f)
                typeface = android.graphics.Typeface.DEFAULT_BOLD
            },
            lp(-1, -2),
        )
        val original = if (best.currency == "RUB") {
            t(" Steam Market · Россия · ${best.quantity} лот(а) в продаже", " Steam Market · Russia · ${best.quantity} listings")
        } else {
            " ${best.sourceName} · ${best.region} · ${L10n.money(best.originalPrice, best.currency)}"
        }
        card.addView(
            TextView(this).apply {
                text = original.trim()
                setTextColor(palette.muted)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            },
            lp(-1, -2).apply { topMargin = dp(4) },
        )

        val diff = if (lastKnownBest > 0) best.rubPrice - lastKnownBest else 0.0
        val diffText = when {
            diff < -0.5 -> "↓ ${t("подешевело на", "dropped by")} ${L10n.money(-diff, "₽")}"
            diff > 0.5 -> "↑ ${t("подорожало на", "rose by")} ${L10n.money(diff, "₽")}"
            else -> t("цена не изменилась с прошлой проверки", "unchanged since last check")
        }
        card.addView(
            TextView(this).apply {
                text = diffText
                setTextColor(if (diff < -0.5) palette.green else if (diff > 0.5) palette.red else palette.muted)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            },
            lp(-1, -2).apply { topMargin = dp(8) },
        )

        val open = TextView(this).apply {
            text = t("Открыть предложение  →", "Open offer  →")
            setTextColor(palette.bg)
            setBackgroundColor(palette.gold)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            typeface = android.graphics.Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setPadding(dp(14), dp(12), dp(14), dp(12))
            background = shape(dp(10), palette.gold, palette.gold, 0)
            setOnClickListener { openUrl(best.url) }
        }
        card.addView(open, lp(-1, -2).apply { topMargin = dp(14) })
        return card
    }

    private fun buildOfferRow(offer: Offer, rank: Int, isBest: Boolean): View {
        val row = cardView(if (isBest) palette.cardAlt else palette.card, if (isBest) palette.gold else palette.stroke)
            .apply {
                setPadding(dp(12), dp(12), dp(14), dp(12))
                setOnClickListener { openUrl(offer.url) }
            }
        val rankView = TextView(this).apply {
            text = rank.toString()
            gravity = Gravity.CENTER
            setTextColor(if (isBest) palette.bg else palette.muted)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            typeface = android.graphics.Typeface.DEFAULT_BOLD
            background = shape(dp(16), if (isBest) palette.gold else palette.cardAlt, palette.stroke, 1)
        }
        row.addView(rankView, lp(dp(32), dp(32)).apply { rightMargin = dp(12) })

        val info = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        info.addView(
            TextView(this).apply {
                text = "${offer.sourceName} · ${offer.region}"
                setTextColor(palette.text)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
                typeface = android.graphics.Typeface.DEFAULT_BOLD
            },
        )
        val detail = buildString {
            append(L10n.money(offer.originalPrice, offer.currency))
            if (offer.currency != "RUB") append(" ≈ ${L10n.money(offer.rubPrice, "₽")}")
            if (offer.quantity > 0) append(" · ${offer.quantity} шт.")
        }
        info.addView(
            TextView(this).apply {
                text = detail
                setTextColor(palette.muted)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            },
            lp(-1, -2).apply { topMargin = dp(2) },
        )
        row.addView(info, lp(width = -1, height = -2, weight = 1f))

        val price = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.END
        }
        price.addView(
            TextView(this).apply {
                text = L10n.money(offer.rubPrice, "₽")
                setTextColor(if (isBest) palette.gold else palette.text)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f)
                typeface = android.graphics.Typeface.DEFAULT_BOLD
            },
        )
        price.addView(
            TextView(this).apply {
                text = if (isBest) t("МИНИМУМ", "BEST") else "→"
                setTextColor(if (isBest) palette.gold else palette.muted)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
                typeface = android.graphics.Typeface.DEFAULT_BOLD
            },
            lp(-1, -2).apply { topMargin = dp(2) },
        )
        row.addView(price, lp(-2, -2).apply { leftMargin = dp(8) })
        return row
    }

    private fun buildHistoryCard(): View {
        val points = PriceStore.loadHistory(this)
        val record = PriceStore.lowestEver(this)
        val card = cardView(palette.card, palette.stroke).apply {
            setPadding(dp(16), dp(14), dp(16), dp(14))
        }
        card.addView(sectionTitle(t("История минимальной цены", "Lowest price history")))
        if (points.size >= 2) {
            card.addView(
                HistoryChart(this, points, palette, PriceStore.language(this) == "ru"),
                lp(-1, dp(130)).apply { topMargin = dp(6) },
            )
        } else {
            card.addView(
                TextView(this).apply {
                    text = t(
                        "График появится после нескольких проверок.",
                        "The chart appears after a few checks.",
                    )
                    setTextColor(palette.muted)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                },
                lp(-1, -2).apply { topMargin = dp(6) },
            )
        }
        val recordLine = if (record > 0) {
            t("Минимум за всё время: ", "Record low: ") + L10n.money(record, "₽")
        } else ""
        card.addView(
            TextView(this).apply {
                text = recordLine
                setTextColor(palette.gold)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            },
            lp(-1, -2).apply { topMargin = dp(8) },
        )
        return card
    }

    private fun sectionTitle(text: String): TextView = TextView(this).apply {
        this.text = text
        setTextColor(palette.gold)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
        typeface = android.graphics.Typeface.DEFAULT_BOLD
        setPadding(dp(2), dp(2), dp(2), dp(10))
    }

    private fun updateStatus() {
        val updatedAt = if (snapshot.atMillis > 0) snapshot.atMillis else PriceStore.lastCheckMs(this)
        val time = if (updatedAt > 0) {
            SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(updatedAt))
        } else "—"
        val interval = PriceStore.intervalMinutes(this)
        val prefix = if (refreshing) {
            t("Обновляем цены…", "Updating prices…")
        } else {
            "${t("Обновлено", "Updated")} $time · ${t("авто", "auto")} $interval ${t("мин", "min")}"
        }
        val suffix = if (snapshot.errors.isEmpty()) "" else " · ${snapshot.errors.size} ${t("ошибка", "error")}"
        statusText.text = prefix + suffix
        statusText.setTextColor(if (snapshot.errors.isEmpty()) palette.muted else palette.gold)
        refreshButton.alpha = if (refreshing) 0.4f else 1f
        refreshButton.isEnabled = !refreshing
    }

    private fun refresh() {
        if (refreshing) return
        refreshing = true
        updateStatus()
        executor.execute {
            val result = try {
                PriceChecker.check(this)
            } catch (e: Exception) {
                Snapshot.EMPTY.copy(errors = listOf(e.message ?: "Ошибка проверки"))
            }
            ui.post {
                refreshing = false
                if (result.cheapest != null) {
                    snapshot = result
                    lastKnownBest = PriceStore.lastBest(this)
                } else {
                    snapshot = PriceStore.loadSnapshot(this)
                    if (result.errors.isNotEmpty()) {
                        snapshot = snapshot.copy(errors = result.errors)
                    }
                    Toast.makeText(
                        this,
                        t("Не удалось обновить цены", "Could not refresh prices"),
                        Toast.LENGTH_SHORT,
                    ).show()
                }
                render()
            }
        }
    }

    private fun loadIcon() {
        executor.execute {
            val bitmap = try {
                val bytes = Net.bytes(Config.ICON_URL, maxBytes = 1L * 1024 * 1024)
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
            } catch (_: Exception) {
                null
            }
            ui.post {
                if (bitmap != null) {
                    val size = dp(58)
                    val scaled = Bitmap.createScaledBitmap(bitmap, size, size, true)
                    iconView.background = android.graphics.drawable.BitmapDrawable(resources, scaled)
                } else {
                    iconView.background = shape(dp(14), palette.goldBg, palette.gold, 1)
                }
            }
        }
    }

    private fun showSettings() {
        settingsDialog?.dismiss()
        val view = ScrollView(this).apply { setPadding(dp(20), dp(14), dp(20), dp(8)) }
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        view.addView(box)

        fun header(text: String) {
            box.addView(
                TextView(this).apply {
                    this.text = text
                    setTextColor(palette.gold)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                    typeface = android.graphics.Typeface.DEFAULT_BOLD
                },
                lp(-1, -2).apply { topMargin = dp(14); bottomMargin = dp(4) },
            )
        }

        header(t("Период обновления", "Refresh interval"))
        val intervalRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val currentInterval = PriceStore.intervalMinutes(this)
        listOf(15L, 30L, 60L).forEach { minutes ->
            val active = minutes == currentInterval
            val chip = TextView(this).apply {
                text = "$minutes ${t("мин", "min")}"
                setTextColor(if (active) palette.bg else palette.text)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                typeface = android.graphics.Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
                setPadding(dp(12), dp(10), dp(12), dp(10))
                background = shape(dp(8), if (active) palette.gold else palette.cardAlt, palette.stroke, 1)
                setOnClickListener {
                    PriceStore.setIntervalMinutes(this@MainActivity, minutes)
                    Schedule.ensure(this@MainActivity)
                    showSettings()
                }
            }
            intervalRow.addView(chip, lp(-1, -2, 1f).apply { rightMargin = dp(6) })
        }
        box.addView(intervalRow, lp(-1, -2))

        header(t("Уведомления", "Notifications"))
        box.addView(
            CheckBox(this).apply {
                text = t("При снижении самой низкой цены", "When the lowest price drops")
                isChecked = PriceStore.notifyDrop(this@MainActivity)
                setTextColor(palette.text)
                setOnCheckedChangeListener { _, v -> PriceStore.setNotifyDrop(this@MainActivity, v) }
            },
            lp(-1, -2),
        )
        box.addView(
            CheckBox(this).apply {
                text = t("При любом изменении цены", "On any price change")
                isChecked = PriceStore.notifyAny(this@MainActivity)
                setTextColor(palette.text)
                setOnCheckedChangeListener { _, v -> PriceStore.setNotifyAny(this@MainActivity, v) }
            },
            lp(-1, -2),
        )

        header(t("Источники цен", "Price sources"))
        val enabled = PriceStore.enabledSources(this)
        val sourceDefs = listOf(
            Config.SRC_STEAM_RUB to t("Steam Market (₽, Россия)", "Steam Market (RUB, Russia)"),
            Config.SRC_LISSKINS to t("LIS-SKINS ($, международный)", "LIS-SKINS (USD, global)"),
            Config.SRC_DOTA2NET to t("Dota2.net Market (₽)", "Dota2.net Market (RUB)"),
            Config.SRC_SKINPORT to t("Skinport (€, комплект)", "Skinport (EUR, bundle)"),
            Config.SRC_STEAM_USD to t("Steam Market ($, США)", "Steam Market (USD, US)"),
            Config.SRC_STEAM_EUR to t("Steam Market (€, Европа)", "Steam Market (EUR, Europe)"),
        )
        sourceDefs.forEach { (id, label) ->
            box.addView(
                CheckBox(this).apply {
                    text = label
                    isChecked = id in enabled
                    setTextColor(palette.text)
                    setOnCheckedChangeListener { _, checked ->
                        val current = PriceStore.enabledSources(this@MainActivity).toMutableSet()
                        if (checked) current.add(id) else current.remove(id)
                        if (current.isEmpty()) {
                            isChecked = true
                            return@setOnCheckedChangeListener
                        }
                        PriceStore.setEnabledSources(this@MainActivity, current)
                    }
                },
                lp(-1, -2),
            )
        }

        header(t("Оформление и язык", "Appearance & language"))
        val themeRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        listOf(
            false to t("Тёмная", "Dark"),
            true to t("Светлая", "Light"),
        ).forEach { (isLight, label) ->
            val active = isLight == PriceStore.lightTheme(this)
            themeRow.addView(
                TextView(this).apply {
                    text = label
                    gravity = Gravity.CENTER
                    setPadding(dp(12), dp(10), dp(12), dp(10))
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                    setTextColor(if (active) palette.bg else palette.text)
                    background = shape(dp(8), if (active) palette.gold else palette.cardAlt, palette.stroke, 1)
                    setOnClickListener {
                        PriceStore.setLightTheme(this@MainActivity, isLight)
                        recreate()
                    }
                },
                lp(-1, -2, 1f).apply { rightMargin = dp(6) },
            )
        }
        box.addView(themeRow, lp(-1, -2))

        val langRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(8), 0, dp(4))
        }
        listOf("ru" to "Русский", "en" to "English").forEach { (code, label) ->
            val active = code == PriceStore.language(this)
            langRow.addView(
                TextView(this).apply {
                    text = label
                    gravity = Gravity.CENTER
                    setPadding(dp(12), dp(10), dp(12), dp(10))
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                    setTextColor(if (active) palette.bg else palette.text)
                    background = shape(dp(8), if (active) palette.gold else palette.cardAlt, palette.stroke, 1)
                    setOnClickListener {
                        PriceStore.setLanguage(this@MainActivity, code)
                        recreate()
                    }
                },
                lp(-1, -2, 1f).apply { rightMargin = dp(6) },
            )
        }
        box.addView(langRow, lp(-1, -2))

        val actions = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(14), 0, dp(4))
        }
        actions.addView(
            Button(this).apply {
                text = t("Тест уведомления", "Test alert")
                setTextColor(palette.text)
                setBackgroundColor(palette.cardAlt)
                setOnClickListener { Notifications.test(this@MainActivity) }
            },
            lp(-1, -2, 1f).apply { rightMargin = dp(8) },
        )
        actions.addView(
            Button(this).apply {
                text = t("Обновить", "Refresh")
                setTextColor(palette.bg)
                setBackgroundColor(palette.gold)
                setOnClickListener {
                    settingsDialog?.dismiss()
                    refresh()
                }
            },
            lp(-1, -2, 1f),
        )
        box.addView(actions, lp(-1, -2))

        val dialog = AlertDialog.Builder(this)
            .setTitle(t("Настройки", "Settings"))
            .setView(view)
            .setPositiveButton(t("Готово", "Done"), null)
            .create()
        settingsDialog = dialog
        dialog.show()
        dialog.window?.setBackgroundDrawable(
            shape(dp(16), palette.card, palette.stroke, 1),
        )
    }

    private fun openUrl(url: String) {
        if (url.isBlank()) return
        try {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        } catch (_: Exception) {
            Toast.makeText(this, t("Нет браузера", "No browser found"), Toast.LENGTH_SHORT).show()
        }
    }

    private fun t(ru: String, en: String): String = L10n.t(this, ru, en)

    private fun dp(value: Int): Int =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value.toFloat(), resources.displayMetrics)
            .toInt()

    private fun lp(width: Int, height: Int, weight: Float = 0f): LinearLayout.LayoutParams =
        LinearLayout.LayoutParams(width, height, weight)

    private fun shape(radiusPx: Int, fill: Int, stroke: Int, strokePx: Int): GradientDrawable =
        GradientDrawable().apply {
            cornerRadius = radiusPx.toFloat()
            setColor(fill)
            if (strokePx > 0) setStroke(strokePx, stroke)
        }

    private fun cardView(fill: Int, stroke: Int, strokePx: Int = 1): LinearLayout =
        LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = shape(dp(12), fill, stroke, strokePx)
        }

    private class HistoryChart(
        context: Context,
        private val points: List<HistoryPoint>,
        private val palette: Palette,
        private val ru: Boolean,
    ) : View(context) {
        private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 3f
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        private val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
        }
        private val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = 22f
        }
        private val guidePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 1f
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            if (points.isEmpty()) return
            val padLeft = 12f
            val padRight = 12f
            val padTop = 28f
            val padBottom = 24f
            val w = width - padLeft - padRight
            val h = height - padTop - padBottom
            if (w <= 0 || h <= 0) return

            val values = points.map { it.rubPrice }
            val min = values.minOrNull() ?: return
            val max = values.maxOrNull() ?: return
            val span = (max - min).coerceAtLeast(1.0)
            val xAt: (Int) -> Float = { i ->
                padLeft + if (points.size == 1) w / 2f else w * i / (points.size - 1)
            }
            val yAt: (Double) -> Float = { v ->
                padTop + (h - h * ((v - min) / span)).toFloat()
            }

            guidePaint.color = palette.stroke
            for (frac in listOf(0f, 0.5f, 1f)) {
                val y = padTop + h * frac
                canvas.drawLine(padLeft, y, padLeft + w, y, guidePaint)
            }

            linePaint.color = palette.gold
            val path = android.graphics.Path()
            points.forEachIndexed { index, point ->
                val x = xAt(index)
                val y = yAt(point.rubPrice)
                if (index == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            canvas.drawPath(path, linePaint)

            dotPaint.color = palette.gold
            points.forEachIndexed { index, point ->
                canvas.drawCircle(xAt(index), yAt(point.rubPrice), 4f, dotPaint)
            }
            val last = points.last()
            dotPaint.color = palette.green
            canvas.drawCircle(xAt(points.lastIndex), yAt(last.rubPrice), 6f, dotPaint)

            labelPaint.color = palette.muted
            labelPaint.textAlign = Paint.Align.LEFT
            canvas.drawText("${L10n.money(max, "₽")} ↑", padLeft, 20f, labelPaint)
            labelPaint.textAlign = Paint.Align.RIGHT
            canvas.drawText("${L10n.money(min, "₽")} ↓", padLeft + w, 20f, labelPaint)
            labelPaint.textAlign = Paint.Align.LEFT
            canvas.drawText(if (ru) "проверок: ${points.size}" else "checks: ${points.size}", padLeft, height - 4f, labelPaint)
        }
    }
}

package de.gun642.pvdashboard.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Schrift für Texte, Werte und Beschriftungen. */
enum class AppFont(val label: String) { GROTESK("Space Grotesk"), CHAKRA("Chakra Petch") }

enum class ThemeMode(val label: String) {
    BLACK("Schwarz"),
    GRAPHITE("Graphit"),
    STEEL("Stahl"),
    PAPER("Papier"),
    WHITE("Weiß"),
    SYSTEM("System"),
    DYNAMIC("Material You"),
}

enum class Accent(val label: String, val argb: Long) {
    RED("Rot", 0xFFD71921),
    MONO("Mono", 0xFFFFFFFF),
    YELLOW("Gelb", 0xFFFFC400),
    ORANGE("Orange", 0xFFFF6A13),
    GREEN("Grün", 0xFF34C759),
    BLUE("Blau", 0xFF3D7BFF),
    PINK("Pink", 0xFFFF4F8B),
}

/** Woher die Live-Werte kommen. */
enum class DataSource(val label: String) {
    AUTO("Automatisch"),
    LOCAL("Nur Heimnetz"),
    CLOUD("Nur SENEC-Cloud"),
}

/** Ausrichtung der Module; Werte als Azimut wie bei Open-Meteo (0 = Süd, -90 = Ost, 90 = West). */
enum class Orientation(val label: String, val azimuth: Int) {
    EAST("Ost", -90),
    SOUTH_EAST("Südost", -45),
    SOUTH("Süd", 0),
    SOUTH_WEST("Südwest", 45),
    WEST("West", 90),
}

data class AppSettings(
    // Speicher im Heimnetz
    val host: String = "",
    val useHttps: Boolean = true,
    val intervalSeconds: Int = 5,
    val wallboxIndex: Int = 0,
    // SENEC-Konto
    val senecEmail: String = "",
    val senecPassword: String = "",
    val dataSource: DataSource = DataSource.AUTO,
    // Stromtarif
    val provider: String = "",
    val baseFeePerMonth: Double = 0.0,
    val pricePerKwhCent: Double = 0.0,
    val feedInCent: Double = 0.0,
    /** Monatlicher Abschlag in € (0 = aus dem Finanzposten „Strom“) */
    val powerAdvance: Double = 0.0,
    /** Monat (1–12), in dem der Abrechnungszeitraum beginnt */
    val billingStartMonth: Int = 1,
    // Standort & Anlage
    val locationName: String = "",
    val latitude: Double? = null,
    val longitude: Double? = null,
    val peakPowerKwp: Double = 0.0,
    val tiltDegrees: Int = 30,
    /** Ausrichtung als Kompasswinkel wie bei PVGIS: 90 = Ost, 180 = Süd, 270 = West. */
    val azimuthDegrees: Int = 180,
    /** Systemverluste in % (PVGIS-Standard 14 %). */
    val systemLossPercent: Double = 14.0,
    /** PVGIS-Referenz: mittlerer Ertrag je Monat (Jan–Dez) in kWh; leer = keine Referenz. */
    val pvgisMonthly: List<Double> = emptyList(),
    val pvgisInfo: String = "",
    // Design
    val theme: ThemeMode = ThemeMode.BLACK,
    val accent: Accent = Accent.RED,
    val font: AppFont = AppFont.GROTESK,
    val dotHeadings: Boolean = true,
    val dotGrid: Boolean = true,
    val autoUpdateCheck: Boolean = true,
    // Wassertarif
    val waterProvider: String = "",
    val waterPricePerM3: Double = 0.0,
    val wastewaterPerM3: Double = 0.0,
    val waterBaseFeePerMonth: Double = 0.0,
    // Benachrichtigungen
    /** Hinweis bei vollem Akku und Überschuss */
    val surplusNotify: Boolean = false,
    val surplusIntervalMinutes: Int = 60,
    val surplusSocPercent: Int = 95,
    val surplusExportW: Int = 1000,
    /** Wasser-Warnung ab so viel Prozent über dem Durchschnitt */
    val leakWarnPercent: Int = 50,
    val contractReminders: Boolean = true,
    /** Wöchentliche Erinnerung an die Zählerablesung */
    val meterReminder: Boolean = false,
    /** Wochentag der Erinnerung (1 = Montag … 7 = Sonntag) */
    val meterReminderDay: Int = 7,
    /** Wasser: monatlicher Abschlag in € (0 = aus dem Finanzposten „Wasser“) und Beginn der Abrechnung */
    val waterAdvance: Double = 0.0,
    val waterBillingStartMonth: Int = 1,
    val contractSort: de.gun642.pvdashboard.contracts.ContractSort = de.gun642.pvdashboard.contracts.ContractSort.DEADLINE,
    // Widget
    val widgetDark: Boolean = true,
    /** Deckkraft des Widget-Hintergrunds in % (0 = durchsichtig, 100 = deckend). */
    val widgetOpacity: Int = 85,
) {
    val hasLocal: Boolean get() = host.isNotBlank()
    val hasCloud: Boolean get() = senecEmail.isNotBlank() && senecPassword.isNotBlank()
    val hasLocation: Boolean get() = latitude != null && longitude != null
    val hasTariff: Boolean get() = pricePerKwhCent > 0
    val hasPvgis: Boolean get() = pvgisMonthly.size == 12

    /** Azimut im Format von Open-Meteo/PVGIS-API: 0 = Süd, -90 = Ost, 90 = West. */
    val azimuthFromSouth: Int get() = azimuthDegrees - 180

    /**
     * Anteil der Einstrahlung, der als Strom ankommt: Systemverluste plus ca. 8 % für
     * Temperatur, Einfallswinkel und schwaches Licht (entspricht grob der PVGIS-Gesamtverlustrechnung).
     */
    val performanceRatio: Double get() = (1 - systemLossPercent / 100).coerceIn(0.3, 1.0) * 0.92
}

class SettingsRepository(context: Context) {
    private val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    /** Eigene Datei für das Passwort – wird von Android-Backup und Sicherungsdatei ausgenommen. */
    private val secretPrefs = context.getSharedPreferences(SECRET_PREFS, Context.MODE_PRIVATE)
    private val secrets = SecretStore(context)

    init {
        // Ältere Versionen hatten das Passwort in den normalen Einstellungen: umziehen.
        prefs.getString("senec_password", null)?.let { encrypted ->
            secretPrefs.edit().putString("senec_password", encrypted).commit()
            prefs.edit().remove("senec_password").commit()
        }
    }

    private val _settings = MutableStateFlow(load())
    val settings: StateFlow<AppSettings> = _settings.asStateFlow()

    /** Nach dem Wiederherstellen einer Sicherung neu einlesen. */
    fun reload() {
        _settings.value = load()
    }

    fun update(transform: AppSettings.() -> AppSettings) {
        val next = _settings.value.transform()
        save(next)
        _settings.value = next
    }

    private inline fun <reified T : Enum<T>> enumOf(key: String, default: T): T =
        prefs.getString(key, null)?.let { v -> enumValues<T>().firstOrNull { it.name == v } } ?: default

    private fun double(key: String): Double? =
        if (prefs.contains(key)) java.lang.Double.longBitsToDouble(prefs.getLong(key, 0)) else null

    private fun load(): AppSettings {
        val d = AppSettings()
        return AppSettings(
            host = prefs.getString("host", d.host) ?: d.host,
            useHttps = prefs.getBoolean("use_https", d.useHttps),
            intervalSeconds = prefs.getInt("interval_seconds", d.intervalSeconds),
            wallboxIndex = prefs.getInt("wallbox_index", d.wallboxIndex),
            senecEmail = prefs.getString("senec_email", d.senecEmail) ?: d.senecEmail,
            senecPassword = secretPrefs.getString("senec_password", null)?.let { secrets.decrypt(it) } ?: d.senecPassword,
            dataSource = enumOf("data_source", d.dataSource),
            provider = prefs.getString("provider", d.provider) ?: d.provider,
            baseFeePerMonth = double("base_fee") ?: d.baseFeePerMonth,
            pricePerKwhCent = double("price_kwh") ?: d.pricePerKwhCent,
            feedInCent = double("feed_in") ?: d.feedInCent,
            powerAdvance = double("power_advance") ?: d.powerAdvance,
            billingStartMonth = prefs.getInt("billing_start_month", d.billingStartMonth),
            locationName = prefs.getString("location_name", d.locationName) ?: d.locationName,
            latitude = double("latitude"),
            longitude = double("longitude"),
            peakPowerKwp = double("kwp") ?: d.peakPowerKwp,
            tiltDegrees = prefs.getInt("tilt", d.tiltDegrees),
            azimuthDegrees = if (prefs.contains("azimuth")) prefs.getInt("azimuth", d.azimuthDegrees)
            else enumOf("orientation", Orientation.SOUTH).azimuth + 180,
            systemLossPercent = double("system_loss") ?: d.systemLossPercent,
            pvgisMonthly = prefs.getString("pvgis_monthly", "").orEmpty().split(';').mapNotNull { it.toDoubleOrNull() }
                .takeIf { it.size == 12 } ?: emptyList(),
            pvgisInfo = prefs.getString("pvgis_info", d.pvgisInfo) ?: d.pvgisInfo,
            theme = enumOf("theme", d.theme),
            accent = enumOf("accent", d.accent),
            font = enumOf("font", d.font),
            dotHeadings = prefs.getBoolean("dot_headings", d.dotHeadings),
            dotGrid = prefs.getBoolean("dot_grid", d.dotGrid),
            autoUpdateCheck = prefs.getBoolean("auto_update", d.autoUpdateCheck),
            waterProvider = prefs.getString("water_provider", d.waterProvider) ?: d.waterProvider,
            waterPricePerM3 = double("water_price") ?: d.waterPricePerM3,
            wastewaterPerM3 = double("wastewater_price") ?: d.wastewaterPerM3,
            waterBaseFeePerMonth = double("water_base_fee") ?: d.waterBaseFeePerMonth,
            surplusNotify = prefs.getBoolean("surplus_notify", d.surplusNotify),
            surplusIntervalMinutes = prefs.getInt("surplus_interval", d.surplusIntervalMinutes),
            surplusSocPercent = prefs.getInt("surplus_soc", d.surplusSocPercent),
            surplusExportW = prefs.getInt("surplus_export", d.surplusExportW),
            leakWarnPercent = prefs.getInt("leak_warn_percent", d.leakWarnPercent),
            contractReminders = prefs.getBoolean("contract_reminders", d.contractReminders),
            meterReminder = prefs.getBoolean("meter_reminder", d.meterReminder),
            meterReminderDay = prefs.getInt("meter_reminder_day", d.meterReminderDay),
            waterAdvance = double("water_advance") ?: d.waterAdvance,
            waterBillingStartMonth = prefs.getInt("water_billing_start_month", d.waterBillingStartMonth),
            contractSort = enumOf("contract_sort", d.contractSort),
            widgetDark = prefs.getBoolean("widget_dark", d.widgetDark),
            widgetOpacity = prefs.getInt("widget_opacity", d.widgetOpacity),
        )
    }

    private fun save(s: AppSettings) {
        val e = prefs.edit()
        fun putDouble(key: String, value: Double?) {
            if (value == null) e.remove(key) else e.putLong(key, java.lang.Double.doubleToRawLongBits(value))
        }
        e.putString("host", s.host.trim())
        e.putBoolean("use_https", s.useHttps)
        e.putInt("interval_seconds", s.intervalSeconds.coerceIn(2, 300))
        e.putInt("wallbox_index", s.wallboxIndex.coerceIn(0, 3))
        e.putString("senec_email", s.senecEmail.trim())
        secretPrefs.edit().apply {
            if (s.senecPassword.isEmpty()) remove("senec_password") else putString("senec_password", secrets.encrypt(s.senecPassword))
        }.apply()
        e.putString("data_source", s.dataSource.name)
        e.putString("provider", s.provider)
        putDouble("base_fee", s.baseFeePerMonth)
        putDouble("price_kwh", s.pricePerKwhCent)
        putDouble("feed_in", s.feedInCent)
        putDouble("power_advance", s.powerAdvance)
        e.putInt("billing_start_month", s.billingStartMonth.coerceIn(1, 12))
        e.putString("location_name", s.locationName)
        putDouble("latitude", s.latitude)
        putDouble("longitude", s.longitude)
        putDouble("kwp", s.peakPowerKwp)
        e.putInt("tilt", s.tiltDegrees.coerceIn(0, 90))
        e.putInt("azimuth", s.azimuthDegrees.coerceIn(0, 359))
        putDouble("system_loss", s.systemLossPercent)
        e.putString("pvgis_monthly", s.pvgisMonthly.joinToString(";"))
        e.putString("pvgis_info", s.pvgisInfo)
        e.putString("theme", s.theme.name)
        e.putString("accent", s.accent.name)
        e.putString("font", s.font.name)
        e.putBoolean("dot_headings", s.dotHeadings)
        e.putBoolean("dot_grid", s.dotGrid)
        e.putBoolean("auto_update", s.autoUpdateCheck)
        e.putString("water_provider", s.waterProvider)
        putDouble("water_price", s.waterPricePerM3)
        putDouble("wastewater_price", s.wastewaterPerM3)
        putDouble("water_base_fee", s.waterBaseFeePerMonth)
        e.putBoolean("surplus_notify", s.surplusNotify)
        e.putInt("surplus_interval", s.surplusIntervalMinutes.coerceIn(15, 720))
        e.putInt("surplus_soc", s.surplusSocPercent.coerceIn(10, 100))
        e.putInt("surplus_export", s.surplusExportW.coerceIn(0, 30_000))
        e.putInt("leak_warn_percent", s.leakWarnPercent.coerceIn(10, 500))
        e.putBoolean("contract_reminders", s.contractReminders)
        e.putBoolean("meter_reminder", s.meterReminder)
        e.putInt("meter_reminder_day", s.meterReminderDay.coerceIn(1, 7))
        putDouble("water_advance", s.waterAdvance)
        e.putInt("water_billing_start_month", s.waterBillingStartMonth.coerceIn(1, 12))
        e.putString("contract_sort", s.contractSort.name)
        e.putBoolean("widget_dark", s.widgetDark)
        e.putInt("widget_opacity", s.widgetOpacity.coerceIn(0, 100))
        e.apply()
    }

    companion object {
        const val PREFS = "settings"
        const val SECRET_PREFS = "secrets"
    }
}

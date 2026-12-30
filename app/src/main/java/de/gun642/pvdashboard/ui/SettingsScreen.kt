package de.gun642.pvdashboard.ui

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.key
import androidx.compose.ui.text.style.TextAlign
import de.gun642.pvdashboard.SettingsPage
import androidx.compose.material3.AlertDialog
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import de.gun642.pvdashboard.BuildConfig
import de.gun642.pvdashboard.MainViewModel
import de.gun642.pvdashboard.data.Accent
import de.gun642.pvdashboard.data.AppFont
import de.gun642.pvdashboard.data.AppSettings
import de.gun642.pvdashboard.data.DataSource
import de.gun642.pvdashboard.stats.PvgisReference
import de.gun642.pvdashboard.data.ThemeMode
import de.gun642.pvdashboard.data.Updater
import de.gun642.pvdashboard.ui.theme.VoidTheme
import de.gun642.pvdashboard.ui.theme.headingStyle

private val themeSwatches = mapOf(
    ThemeMode.BLACK to Color(0xFF000000),
    ThemeMode.GRAPHITE to Color(0xFF1C1C1E),
    ThemeMode.STEEL to Color(0xFF12161B),
    ThemeMode.PAPER to Color(0xFFEFEEEA),
    ThemeMode.WHITE to Color(0xFFFFFFFF),
)

@Composable
fun SettingsScreen(vm: MainViewModel, s: AppSettings, onBack: () -> Unit) {
    val c = VoidTheme.colors
    val page = vm.settingsPage
    Column(Modifier.fillMaxSize().background(c.background)) {
        ScreenHeader(page?.title ?: "Einstellungen", onBack)
        // Je Seite eigene Scrollposition
        key(page) {
            Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 40.dp)) {
                when (page) {
                    null -> Overview(vm, s)
                    SettingsPage.CONNECTION -> ConnectionPage(vm, s)
                    SettingsPage.PLANT -> PlantPage(vm, s)
                    SettingsPage.TARIFFS -> TariffPage(vm, s)
                    SettingsPage.DESIGN -> DesignPage(vm, s)
                    SettingsPage.WIDGETS -> WidgetPage(vm, s)
                    SettingsPage.NOTIFICATIONS -> NotificationPage(vm, s)
                    SettingsPage.BACKUP -> Section("Sicherungsdatei") { BackupSection(vm) }
                    SettingsPage.ABOUT -> AboutPage(vm, s)
                }
            }
        }
    }
}

/** Übersicht: gegliederte Liste der Unterseiten, jeweils mit aktuellem Stand. */
@Composable
private fun Overview(vm: MainViewModel, s: AppSettings) {
    val c = VoidTheme.colors
    SettingsPage.entries.groupBy { it.group }.forEach { (group, pages) ->
        Section(group) {
            pages.forEachIndexed { i, page ->
                if (i > 0) Box(Modifier.fillMaxWidth().height(1.dp).background(c.divider))
                val (status, attention) = pageStatus(vm, s, page)
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { vm.settingsPage = page }.padding(vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(page.title, color = c.text, style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(2.dp))
                        Text(status, color = if (attention) c.accent else c.textMuted, style = MaterialTheme.typography.bodyMedium)
                    }
                    Spacer(Modifier.width(12.dp))
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = c.textMuted)
                }
            }
        }
    }
}

/** Kurzer Stand je Unterseite; true = hier fehlt noch etwas bzw. es gibt etwas zu tun. */
private fun pageStatus(vm: MainViewModel, s: AppSettings, page: SettingsPage): Pair<String, Boolean> {
    fun on(vararg items: Pair<Boolean, String>) = items.filter { it.first }.joinToString(" · ") { it.second }
    return when (page) {
        SettingsPage.CONNECTION -> on(s.hasLocal to "Heimnetz", s.hasCloud to "SENEC-Konto").let { it.ifEmpty { "Noch nicht eingerichtet" } to it.isEmpty() }
        SettingsPage.PLANT ->
            if (!s.hasLocation) "Standort fehlt" to true
            else on(true to s.locationName.ifBlank { "Standort gewählt" }, (s.peakPowerKwp > 0) to "${formatPlain(s.peakPowerKwp)} kWp") to false
        SettingsPage.TARIFFS ->
            if (!s.hasTariff) "Strompreis fehlt" to true
            else on(true to "Strom ${formatPlain(s.pricePerKwhCent)} ct", (s.waterPricePerM3 > 0) to "Wasser ${formatPlain(s.waterPricePerM3)} €/m³") to false
        SettingsPage.DESIGN -> "${s.theme.label} · ${s.accent.label} · ${s.font.label}" to false
        SettingsPage.WIDGETS -> "${if (s.widgetDark) "Schwarz" else "Weiß"} · ${s.widgetOpacity} % Deckkraft" to false
        SettingsPage.NOTIFICATIONS ->
            on(s.surplusNotify to "Akku voll", s.contractReminders to "Kündigungsfristen", s.meterReminder to "Zählerstände").ifEmpty { "Alle aus" } to false
        SettingsPage.BACKUP -> (vm.lastBackup?.let { "Zuletzt $it" } ?: "Noch keine Sicherung erstellt") to (vm.lastBackup == null)
        SettingsPage.ABOUT -> vm.availableUpdate?.let { "Version ${it.version} verfügbar" to true } ?: ("Version ${BuildConfig.VERSION_NAME}" to false)
    }
}

/** Abschnitt: Überschrift und Inhalt in einer Kachel. */
@Composable
private fun Section(title: String, content: @Composable ColumnScope.() -> Unit) {
    Spacer(Modifier.height(16.dp))
    Label(title)
    Spacer(Modifier.height(8.dp))
    Tile(Modifier.fillMaxWidth(), content = content)
}

/** Monat mit ‹ › wählen (1–12). */
@Composable
private fun MonthPicker(label: String, month: Int, onChange: (Int) -> Unit) {
    val c = VoidTheme.colors
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = c.text, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        IconButton(onClick = { onChange((month + 10) % 12 + 1) }) {
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, "Monat zurück", tint = c.text)
        }
        Text(
            java.time.Month.of(month.coerceIn(1, 12)).getDisplayName(java.time.format.TextStyle.FULL_STANDALONE, java.util.Locale.GERMANY),
            color = c.text, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center, modifier = Modifier.width(84.dp),
        )
        IconButton(onClick = { onChange(month % 12 + 1) }) {
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, "Monat vor", tint = c.text)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ConnectionPage(vm: MainViewModel, s: AppSettings) {
    val c = VoidTheme.colors
    Section("Speicher im Heimnetz") {
        Hint("Live-Werte direkt vom SENEC.Home – schnell und ohne Cloud, aber nur im Heim-WLAN. Die IP-Adresse steht im Router (z. B. FRITZ!Box → Heimnetz).")
        Spacer(Modifier.height(10.dp))
        var host by rememberSaveable { mutableStateOf(s.host) }
        VoidTextField(host, { host = it; vm.updateSettings { copy(host = it.trim()) } }, "IP-Adresse des Speichers", placeholder = "192.168.178.50", keyboardType = KeyboardType.Uri)
        Toggle("HTTPS verwenden", "Neuere Firmware: an. Nur bei sehr alter Firmware aus.", s.useHttps) { v -> vm.updateSettings { copy(useHttps = v) } }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            NumberField(s.intervalSeconds.toDouble(), { v -> vm.updateSettings { copy(intervalSeconds = v.toInt().coerceIn(2, 300)) } }, "Aktualisierung", "s", Modifier.weight(1f))
            NumberField((s.wallboxIndex + 1).toDouble(), { v -> vm.updateSettings { copy(wallboxIndex = (v.toInt() - 1).coerceIn(0, 3)) } }, "Wallbox Nr.", "", Modifier.weight(1f))
        }
    }
    Section("SENEC-Konto") {
        Hint("Mit deinem mein-senec.de-Konto zeigt die App die Werte auch unterwegs und lädt alle Statistiken. Das Passwort wird verschlüsselt nur auf diesem Gerät gespeichert.")
        Spacer(Modifier.height(10.dp))
        var email by rememberSaveable { mutableStateOf(s.senecEmail) }
        var password by rememberSaveable { mutableStateOf(s.senecPassword) }
        VoidTextField(email, { email = it; vm.updateSettings { copy(senecEmail = it.trim()) } }, "E-Mail", keyboardType = KeyboardType.Email)
        Spacer(Modifier.height(8.dp))
        VoidTextField(
            password, { password = it; vm.updateSettings { copy(senecPassword = it) } }, "Passwort",
            keyboardType = KeyboardType.Password, visualTransformation = PasswordVisualTransformation(),
        )
        Spacer(Modifier.height(12.dp))
        FlowRow(verticalArrangement = Arrangement.spacedBy(8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Pill("Anmelden & testen", selected = true, onClick = { vm.testLogin() })
            if (s.hasCloud) Pill("Abmelden", selected = false, onClick = { password = ""; vm.logout() })
            if (s.hasCloud) Pill("Anlagen prüfen", selected = false, onClick = { vm.diagnoseCloud() })
            if (vm.loginRunning || vm.diagnosing) CircularProgressIndicator(Modifier.padding(8.dp).size(20.dp), color = c.accent, strokeWidth = 2.dp)
        }
        vm.loginStatus?.let {
            Spacer(Modifier.height(8.dp))
            Text(it, color = if (it.startsWith("Fehler")) c.accent else c.textMuted, style = MaterialTheme.typography.bodyMedium)
        }
    }
    Section("Live-Werte abrufen") {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            DataSource.entries.forEach { d -> Pill(d.label, s.dataSource == d, { vm.updateSettings { copy(dataSource = d) } }) }
        }
        Spacer(Modifier.height(6.dp))
        Hint("Automatisch: im Heimnetz direkt vom Speicher, unterwegs über die SENEC-Cloud.")
    }
}

@Composable
private fun TariffPage(vm: MainViewModel, s: AppSettings) {
    Section("Strom") {
        var provider by rememberSaveable { mutableStateOf(s.provider) }
        VoidTextField(provider, { provider = it; vm.updateSettings { copy(provider = it) } }, "Stromanbieter", placeholder = "z. B. Stadtwerke")
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            NumberField(s.pricePerKwhCent, { v -> vm.updateSettings { copy(pricePerKwhCent = v) } }, "Arbeitspreis", "ct/kWh", Modifier.weight(1f))
            NumberField(s.baseFeePerMonth, { v -> vm.updateSettings { copy(baseFeePerMonth = v) } }, "Grundgebühr", "€/Monat", Modifier.weight(1f))
        }
        Spacer(Modifier.height(8.dp))
        NumberField(s.feedInCent, { v -> vm.updateSettings { copy(feedInCent = v) } }, "Einspeisevergütung", "ct/kWh")
        Spacer(Modifier.height(8.dp))
        NumberField(s.powerAdvance, { v -> vm.updateSettings { copy(powerAdvance = v) } }, "Monatlicher Abschlag", "€/Monat")
        Spacer(Modifier.height(8.dp))
        MonthPicker("Abrechnung beginnt im", s.billingStartMonth) { m -> vm.updateSettings { copy(billingStartMonth = m) } }
        Spacer(Modifier.height(6.dp))
        Hint("Mit Abschlag und Abrechnungsbeginn prüft Haus → Finanzen, ob der Abschlag bis zur Jahresabrechnung reicht. Ohne Eintrag wird der Finanzposten der Kategorie „Strom“ verwendet.")
    }
    Section("Wasser") {
        var waterProvider by rememberSaveable { mutableStateOf(s.waterProvider) }
        VoidTextField(waterProvider, { waterProvider = it; vm.updateSettings { copy(waterProvider = it) } }, "Wasserversorger", placeholder = "z. B. Gemeindewerke")
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            NumberField(s.waterPricePerM3, { v -> vm.updateSettings { copy(waterPricePerM3 = v) } }, "Frischwasser", "€/m³", Modifier.weight(1f))
            NumberField(s.wastewaterPerM3, { v -> vm.updateSettings { copy(wastewaterPerM3 = v) } }, "Abwasser", "€/m³", Modifier.weight(1f))
        }
        Spacer(Modifier.height(8.dp))
        NumberField(s.waterBaseFeePerMonth, { v -> vm.updateSettings { copy(waterBaseFeePerMonth = v) } }, "Grundgebühr", "€/Monat")
        Spacer(Modifier.height(8.dp))
        NumberField(s.waterAdvance, { v -> vm.updateSettings { copy(waterAdvance = v) } }, "Monatlicher Abschlag", "€/Monat")
        Spacer(Modifier.height(8.dp))
        MonthPicker("Abrechnung beginnt im", s.waterBillingStartMonth) { m -> vm.updateSettings { copy(waterBillingStartMonth = m) } }
        Spacer(Modifier.height(6.dp))
        Hint("Abwasser wird meist nach der Frischwassermenge berechnet. Ohne getrennte Abwassergebühr einfach 0 eintragen.")
    }
}

@Composable
private fun PlantPage(vm: MainViewModel, s: AppSettings) {
    val c = VoidTheme.colors
    Section("Standort & Anlage") {
        if (s.locationName.isNotBlank()) {
            Text(s.locationName, color = c.text, style = MaterialTheme.typography.bodyLarge)
            Spacer(Modifier.height(8.dp))
        }
        var query by rememberSaveable { mutableStateOf("") }
        Row(verticalAlignment = Alignment.CenterVertically) {
            VoidTextField(query, { query = it }, "Ort oder PLZ suchen", Modifier.weight(1f))
            Spacer(Modifier.width(8.dp))
            if (vm.placeSearching) CircularProgressIndicator(Modifier.size(22.dp), color = c.accent, strokeWidth = 2.dp)
            else Pill("Suchen", selected = true, onClick = { vm.searchPlace(query) })
        }
        vm.placeResults.forEach { place ->
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable { vm.choosePlace(place); query = "" }.padding(vertical = 10.dp),
            ) {
                Column {
                    Text(place.name, color = c.text, style = MaterialTheme.typography.bodyLarge)
                    Label(place.detail)
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            NumberField(s.peakPowerKwp, { v -> vm.updateSettings { copy(peakPowerKwp = v) } }, "Anlagenleistung", "kWp", Modifier.weight(1f))
            NumberField(s.tiltDegrees.toDouble(), { v -> vm.updateSettings { copy(tiltDegrees = v.toInt().coerceIn(0, 90)) } }, "Dachneigung", "°", Modifier.weight(1f))
        }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            NumberField(s.azimuthDegrees.toDouble(), { v -> vm.updateSettings { copy(azimuthDegrees = v.toInt().coerceIn(0, 359)) } }, "Azimut", "°", Modifier.weight(1f))
            NumberField(s.systemLossPercent, { v -> vm.updateSettings { copy(systemLossPercent = v.coerceIn(0.0, 50.0)) } }, "Systemverluste", "%", Modifier.weight(1f))
        }
        Spacer(Modifier.height(6.dp))
        Hint("Azimut wie bei PVGIS: 90 = Ost, 180 = Süd, 270 = West. Systemverluste: PVGIS-Standard 14 %.")
    }
    Section("PVGIS-Referenz") {
        Hint("Langjähriger Mittelwert der EU (PVGIS) für deine Anlage. Die Statistik vergleicht damit Ist und Soll.")
        Spacer(Modifier.height(10.dp))
        if (s.hasPvgis) {
            Text(s.pvgisInfo.ifBlank { "Referenz hinterlegt" }, color = c.text, style = MaterialTheme.typography.bodyMedium)
            Spacer(Modifier.height(10.dp))
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Pill(if (s.hasPvgis) "Neu berechnen" else "Von PVGIS laden", selected = true, onClick = { vm.fetchPvgis() })
            if (s.hasPvgis) Pill("Entfernen", selected = false, onClick = { vm.clearPvgis() })
            if (vm.pvgisLoading) CircularProgressIndicator(Modifier.size(20.dp), color = c.accent, strokeWidth = 2.dp)
        }
        Spacer(Modifier.height(12.dp))
        // Monatswerte ansehen oder von Hand eintragen (z. B. aus dem PVGIS-PDF)
        var monthlyText by remember(s.pvgisMonthly) { mutableStateOf(if (s.hasPvgis) PvgisReference.formatMonthly(s.pvgisMonthly) else "") }
        VoidTextField(monthlyText, { monthlyText = it }, "Monatswerte Jan–Dez (kWh)", placeholder = "360,5 577,6 970,8 …")
        Spacer(Modifier.height(6.dp))
        Hint("12 Werte mit Leerzeichen getrennt, z. B. die Spalte E_m aus dem PVGIS-Bericht.")
        val parsed = PvgisReference.parseMonthly(monthlyText)
        if (parsed != null && parsed != s.pvgisMonthly) {
            Spacer(Modifier.height(8.dp))
            Pill("Werte übernehmen", selected = true, onClick = { vm.setPvgisManual(parsed) })
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DesignPage(vm: MainViewModel, s: AppSettings) {
    val c = VoidTheme.colors
    Section("Schriftart") {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            AppFont.entries.forEach { f -> Pill(f.label, s.font == f, { vm.updateSettings { copy(font = f) } }) }
        }
    }
    Section("Hintergrund") {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            ThemeMode.entries.forEach { t -> ThemeTile(t, t == s.theme) { vm.updateSettings { copy(theme = t) } } }
        }
    }
    Section("Akzentfarbe") {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Accent.entries.forEach { a ->
                val color = if (a == Accent.MONO) c.text else Color(a.argb)
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(
                        Modifier.size(44.dp).clip(CircleShape)
                            .border(2.dp, if (a == s.accent) c.text else Color.Transparent, CircleShape)
                            .padding(5.dp).clip(CircleShape).background(color)
                            .clickable { vm.updateSettings { copy(accent = a) } },
                    )
                    Spacer(Modifier.height(4.dp))
                    Label(a.label, color = if (a == s.accent) c.text else c.textMuted)
                }
            }
        }
    }
    Section("Details") {
        Toggle("Dot-Matrix-Überschriften", "Pixelschrift im Nothing-Stil", s.dotHeadings) { v -> vm.updateSettings { copy(dotHeadings = v) } }
        Toggle("Punkteraster", "Dezentes Punktmuster im Hintergrund", s.dotGrid) { v -> vm.updateSettings { copy(dotGrid = v) } }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun NotificationPage(vm: MainViewModel, s: AppSettings) {
    val c = VoidTheme.colors
    val requestNotifications = rememberNotificationPermissionRequest()
    Section("Akku voll") {
        Toggle(
            "Hinweis bei vollem Akku",
            "Benachrichtigung, wenn der Akku voll ist und Strom eingespeist wird – Zeit für Waschmaschine oder Wallbox",
            s.surplusNotify,
        ) { v ->
            vm.updateSettings { copy(surplusNotify = v) }
            if (v) requestNotifications()
        }
        if (s.surplusNotify) {
            Spacer(Modifier.height(6.dp))
            Label("Prüfen alle")
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(30 to "30 min", 60 to "1 h", 120 to "2 h", 240 to "4 h").forEach { (minutes, label) ->
                    Pill(label, s.surplusIntervalMinutes == minutes, { vm.updateSettings { copy(surplusIntervalMinutes = minutes) } })
                }
            }
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                NumberField(s.surplusSocPercent.toDouble(), { v -> vm.updateSettings { copy(surplusSocPercent = v.toInt().coerceIn(10, 100)) } }, "Akku ab", "%", Modifier.weight(1f))
                NumberField(s.surplusExportW.toDouble(), { v -> vm.updateSettings { copy(surplusExportW = v.toInt().coerceIn(0, 30_000)) } }, "Einspeisung ab", "W", Modifier.weight(1f))
            }
            Spacer(Modifier.height(6.dp))
            Hint("Einspeisung 0 W = nur der Akkustand zählt. Geprüft wird zwischen 9 und 18 Uhr, höchstens eine Nachricht pro Tag – eine kurze Abfrage pro Intervall, kaum Akkuverbrauch.")
            Spacer(Modifier.height(10.dp))
            LaunchedEffect(Unit) { vm.refreshSurplusStatus() }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Pill("Jetzt prüfen", selected = true, onClick = { requestNotifications(); vm.runSurplusCheckNow() })
                if (vm.surplusChecking) CircularProgressIndicator(Modifier.size(20.dp), color = c.accent, strokeWidth = 2.dp)
            }
            Spacer(Modifier.height(6.dp))
            Label(vm.lastSurplusCheck?.let { "Letzte Prüfung $it" } ?: "Noch keine Prüfung gelaufen")
            val context = androidx.compose.ui.platform.LocalContext.current
            if (!vm.ignoresBatteryOptimization()) {
                Spacer(Modifier.height(10.dp))
                Text(
                    "Android verschiebt Hintergrundprüfungen bei aktiver Akku-Optimierung oft um Stunden. Für zuverlässige Hinweise die App davon ausnehmen.",
                    color = c.accent, style = MaterialTheme.typography.bodyMedium,
                )
                Spacer(Modifier.height(6.dp))
                Pill("Akku-Optimierung ausschalten", selected = false, onClick = {
                    val direct = android.content.Intent(
                        android.provider.Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                        android.net.Uri.parse("package:${context.packageName}"),
                    )
                    try {
                        context.startActivity(direct)
                    } catch (e: Exception) {
                        context.startActivity(android.content.Intent(android.provider.Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
                    }
                })
            }
        }
    }
    Section("Erinnerungen") {
        Toggle(
            "Erinnerung an Kündigungsfristen",
            "Für Verträge unter Haus → Finanzen",
            s.contractReminders,
        ) { v ->
            vm.updateSettings { copy(contractReminders = v) }
            if (v) requestNotifications()
        }
        Toggle(
            "Wöchentlich an Zählerstände erinnern",
            "Strom und Wasser ablesen – macht Verbrauch und Abschlag-Check genauer",
            s.meterReminder,
        ) { v ->
            vm.updateSettings { copy(meterReminder = v) }
            if (v) requestNotifications()
        }
        if (s.meterReminder) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                java.time.DayOfWeek.entries.forEach { d ->
                    Pill(
                        d.getDisplayName(java.time.format.TextStyle.SHORT, java.util.Locale.GERMANY),
                        s.meterReminderDay == d.value,
                        { vm.updateSettings { copy(meterReminderDay = d.value) } },
                    )
                }
            }
            Spacer(Modifier.height(4.dp))
            Hint("Die Erinnerung kommt am gewählten Tag ab 9 Uhr – nicht, wenn in den letzten drei Tagen schon beide Zähler eingetragen wurden.")
        }
    }
    Section("Wasser-Leck") {
        NumberField(s.leakWarnPercent.toDouble(), { v -> vm.updateSettings { copy(leakWarnPercent = v.toInt().coerceIn(10, 500)) } }, "Wasser-Warnung ab Mehrverbrauch", "%")
        Spacer(Modifier.height(6.dp))
        Hint("Nach dem Eintragen eines Wasserzählerstands warnt die App, wenn der Verbrauch pro Tag seit der letzten Ablesung so viel über dem Durchschnitt liegt (mögliches Leck).")
    }
}

@Composable
private fun WidgetPage(vm: MainViewModel, s: AppSettings) {
    val c = VoidTheme.colors
    Section("Aussehen") {
        Hint("Widget auf dem Startbildschirm hinzufügen: lange auf eine freie Stelle tippen → Widgets → VOID Home Dashboard. Aktualisiert wird per Tipp auf ⟳ – kein Hintergrund-Timer, schont den Akku.")
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Pill("Schwarz", s.widgetDark, { vm.updateSettings { copy(widgetDark = true) } })
            Pill("Weiß", !s.widgetDark, { vm.updateSettings { copy(widgetDark = false) } })
        }
        Spacer(Modifier.height(12.dp))
        var opacity by remember(s.widgetOpacity) { mutableStateOf(s.widgetOpacity.toFloat()) }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Label("Deckkraft", Modifier.weight(1f))
            Label("${opacity.toInt()} %", color = c.text)
        }
        Slider(
            value = opacity,
            onValueChange = { opacity = it },
            onValueChangeFinished = { vm.updateSettings { copy(widgetOpacity = opacity.toInt()) } },
            valueRange = 0f..100f,
            steps = 19,
            colors = SliderDefaults.colors(
                thumbColor = c.accent,
                activeTrackColor = c.accent,
                inactiveTrackColor = c.surfaceHigh,
                activeTickColor = c.onAccent.copy(alpha = 0.4f),
                inactiveTickColor = c.textMuted.copy(alpha = 0.4f),
            ),
        )
    }
}

@Composable
private fun AboutPage(vm: MainViewModel, s: AppSettings) {
    val c = VoidTheme.colors
    Section("Updates") {
        UpdateSection(vm, s)
    }
    Section("Über") {
        Text("VOID Home Dashboard ${BuildConfig.VERSION_NAME}", color = c.text, style = MaterialTheme.typography.bodyLarge)
        Spacer(Modifier.height(4.dp))
        Text(
            "Design nach VOID Files. Schriften: Doto, Space Mono, Space Grotesk & Chakra Petch (SIL Open Font License). Wetter: Open-Meteo.com (CC BY 4.0). Referenzertrag: PVGIS © Europäische Union. " +
                "SENEC-Zugriff nach dem Vorbild der Home-Assistant-Integration von marq24.",
            color = c.textMuted, style = MaterialTheme.typography.bodyMedium,
        )
    }
    Section("Changelog") {
        Changelog(vm)
    }
}

@Composable
private fun Hint(text: String) {
    Text(text, color = VoidTheme.colors.textMuted, style = MaterialTheme.typography.bodyMedium)
}

@Composable
private fun UpdateSection(vm: MainViewModel, s: AppSettings) {
    val c = VoidTheme.colors
    LaunchedEffect(Unit) { if (vm.releases.isEmpty()) vm.checkForUpdates(manual = false) }
    val update = vm.availableUpdate
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text("Installiert: ${BuildConfig.VERSION_NAME}", color = c.text, style = MaterialTheme.typography.bodyLarge)
            vm.updateStatus?.let {
                Text(it, color = if (update != null) c.accent else c.textMuted, style = MaterialTheme.typography.bodyMedium)
            }
        }
        if (vm.checkingUpdate) CircularProgressIndicator(Modifier.size(22.dp), color = c.accent, strokeWidth = 2.dp)
    }
    Spacer(Modifier.height(12.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (update != null) Pill("Version ${update.version} herunterladen", selected = true, onClick = { vm.openUpdate(update) })
        Pill("Nach Updates suchen", selected = update == null, onClick = { vm.checkForUpdates(manual = true) })
    }
    if (update != null) {
        Spacer(Modifier.height(6.dp))
        Hint("Der Download startet im Browser. Danach die heruntergeladene Datei antippen und installieren – Einstellungen und Daten bleiben erhalten.")
    }
    Spacer(Modifier.height(8.dp))
    Toggle("Beim Start prüfen", "Beim Öffnen der App nach neuen Versionen suchen", s.autoUpdateCheck) { v ->
        vm.updateSettings { copy(autoUpdateCheck = v) }
    }
}

@Composable
private fun Changelog(vm: MainViewModel) {
    val c = VoidTheme.colors
    if (vm.releases.isEmpty()) {
        Text(
            if (vm.checkingUpdate) "Wird geladen …" else "Changelog nicht verfügbar – Internetverbindung prüfen.",
            color = c.textMuted, style = MaterialTheme.typography.bodyMedium,
        )
    }
    var expanded by remember { mutableStateOf(false) }
    val shown = if (expanded) vm.releases else vm.releases.take(5)
    shown.forEach { r ->
        val installed = r.version == BuildConfig.VERSION_NAME
        val newer = Updater.isNewer(r.version, BuildConfig.VERSION_NAME)
        Column(Modifier.fillMaxWidth().padding(vertical = 10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(r.version, style = headingStyle(22), color = c.text)
                Spacer(Modifier.width(10.dp))
                Label(r.publishedAt.take(10).split('-').reversed().joinToString("."), Modifier.weight(1f))
                when {
                    installed -> Label("Installiert", color = c.text)
                    newer -> Label("Neu", color = c.accent)
                }
            }
            if (r.notes.isNotBlank()) {
                Spacer(Modifier.height(4.dp))
                Text(r.notes, color = c.textMuted, style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
    if (vm.releases.size > 5) {
        TextButton(onClick = { expanded = !expanded }) {
            Text(if (expanded) "WENIGER" else "ALLE ${vm.releases.size} VERSIONEN", style = MaterialTheme.typography.labelLarge, color = c.accent)
        }
    }
}

@Composable
private fun ThemeTile(mode: ThemeMode, selected: Boolean, onClick: () -> Unit) {
    val c = VoidTheme.colors
    val swatch = themeSwatches[mode]
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(64.dp)) {
        Box(
            Modifier.size(56.dp).clip(RoundedCornerShape(18.dp))
                .border(if (selected) 2.dp else 1.dp, if (selected) c.accent else c.divider, RoundedCornerShape(18.dp))
                .clickable(onClick = onClick),
            contentAlignment = Alignment.Center,
        ) {
            if (swatch != null) {
                Box(Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(swatch).border(1.dp, c.divider, RoundedCornerShape(12.dp)))
            } else {
                Row(Modifier.size(40.dp).clip(RoundedCornerShape(12.dp))) {
                    Box(Modifier.weight(1f).height(40.dp).background(Color.Black))
                    Box(Modifier.weight(1f).height(40.dp).background(if (mode == ThemeMode.DYNAMIC) Color(0xFFB4C8FF) else Color(0xFFEFEEEA)))
                }
            }
            if (selected) Box(Modifier.size(8.dp).clip(CircleShape).background(c.accent))
        }
        Spacer(Modifier.height(4.dp))
        Label(mode.label, color = if (selected) c.text else c.textMuted)
    }
}

@Composable
private fun BackupSection(vm: MainViewModel) {
    val c = VoidTheme.colors
    var pendingRestore by remember { mutableStateOf<android.net.Uri?>(null) }
    val saver = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) vm.exportBackup(uri)
    }
    val opener = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) pendingRestore = uri
    }

    Hint(
        "Sichert Zählerstände, Verträge und alle Einstellungen in eine Datei – z. B. nach Google Drive, Nextcloud oder in den Download-Ordner. " +
            "Das SENEC-Passwort ist nicht enthalten. PV-Statistiken liegen ohnehin in der SENEC-Cloud."
    )
    Spacer(Modifier.height(12.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Pill("Sichern", selected = true, onClick = { saver.launch(vm.backupFileName()) })
        Pill("Wiederherstellen", selected = false, onClick = { opener.launch(arrayOf("application/json", "text/*", "*/*")) })
    }
    Spacer(Modifier.height(8.dp))
    Label(vm.lastBackup?.let { "Letzte Sicherung: $it" } ?: "Noch keine Sicherung erstellt", color = if (vm.lastBackup == null) c.accent else c.textMuted)
    Spacer(Modifier.height(10.dp))
    Hint(
        "Zusätzlich sichert Android die App-Daten automatisch in dein Google-Konto (wenn Google-Backup auf dem Handy aktiv ist) " +
            "und überträgt sie beim Handywechsel – ebenfalls ohne Passwort."
    )

    pendingRestore?.let { uri ->
        AlertDialog(
            onDismissRequest = { pendingRestore = null },
            containerColor = c.surface,
            title = { Text("Sicherung wiederherstellen", color = c.text) },
            text = {
                Text(
                    "Alle aktuellen Zählerstände, Verträge und Einstellungen werden durch die Sicherung ersetzt. Fortfahren?",
                    color = c.textMuted,
                )
            },
            confirmButton = {
                TextButton(onClick = { pendingRestore = null; vm.restoreBackup(uri) }) {
                    Text("WIEDERHERSTELLEN", style = MaterialTheme.typography.labelLarge, color = c.accent)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingRestore = null }) {
                    Text("ABBRECHEN", style = MaterialTheme.typography.labelLarge, color = c.textMuted)
                }
            },
        )
    }
}

package de.gun642.pvdashboard.ui

import android.app.Activity
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.gun642.pvdashboard.MainViewModel
import de.gun642.pvdashboard.Screen
import de.gun642.pvdashboard.SettingsPage
import de.gun642.pvdashboard.Tab
import de.gun642.pvdashboard.UiEvent
import de.gun642.pvdashboard.ui.theme.PvTheme
import de.gun642.pvdashboard.ui.theme.VoidTheme
import kotlinx.coroutines.launch

@Composable
fun App(vm: MainViewModel, onShare: (java.io.File, String) -> Unit) {
    val settings by vm.settings.collectAsStateWithLifecycle()
    PvTheme(settings.theme, settings.accent, settings.dotHeadings, settings.dotGrid, settings.font) {
        val c = VoidTheme.colors
        val context = LocalContext.current
        val snackbar = remember { SnackbarHostState() }

        LaunchedEffect(Unit) {
            vm.events.collect { e ->
                when (e) {
                    is UiEvent.Message -> {
                        snackbar.currentSnackbarData?.dismiss()
                        launch { snackbar.showSnackbar(e.text) }
                    }
                    is UiEvent.OpenUrl -> runCatching {
                        context.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(e.url)))
                    }.onFailure { snackbar.showSnackbar("Kein Browser gefunden") }
                    is UiEvent.Share -> onShare(e.file, e.mimeType)
                }
            }
        }

        BackHandler {
            if (!vm.back()) (context as? Activity)?.moveTaskToBack(true)
        }

        Box(Modifier.fillMaxSize().background(c.background)) {
            if (VoidTheme.dotGrid) DotGrid(Modifier.fillMaxSize())
            Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
                Box(Modifier.weight(1f)) {
                    when (vm.screen) {
                        Screen.SETTINGS -> SettingsScreen(vm, settings) { vm.back() }
                        Screen.RAW -> RawDataScreen(vm.rawTitle, vm.rawText) { vm.back() }
                        Screen.MAIN -> {
                            // Hinweise springen direkt auf die passende Unterseite der Einstellungen
                            val openConnection = { vm.openSettings(SettingsPage.CONNECTION) }
                            val openPlant = { vm.openSettings(SettingsPage.PLANT) }
                            val openTariffs = { vm.openSettings(SettingsPage.TARIFFS) }
                            // Wischen wechselt die Tabs; Tipp auf die Leiste springt direkt hin
                            val pager = rememberPagerState(initialPage = vm.tab.ordinal) { Tab.entries.size }
                            LaunchedEffect(vm.tab) {
                                val target = vm.tab.ordinal
                                if (pager.currentPage != target) {
                                    if (kotlin.math.abs(pager.currentPage - target) == 1) pager.animateScrollToPage(target)
                                    else pager.scrollToPage(target)
                                }
                            }
                            LaunchedEffect(pager.settledPage) {
                                val tab = Tab.entries[pager.settledPage]
                                if (vm.tab != tab) vm.tab = tab
                            }
                            HorizontalPager(pager, Modifier.fillMaxSize(), key = { Tab.entries[it].name }) { page ->
                                when (Tab.entries[page]) {
                                    Tab.LIVE -> LiveScreen(vm, { vm.openSettings() }) { vm.tab = Tab.WALLBOX }
                                    Tab.STATS -> StatsScreen(vm, settings, if (settings.hasCloud) openTariffs else openConnection)
                                    Tab.WALLBOX -> WallboxScreen(vm, settings, openConnection)
                                    Tab.WEATHER -> WeatherScreen(vm, settings, openPlant)
                                    Tab.HOME -> MetersScreen(vm, settings, openTariffs)
                                }
                            }
                        }
                    }
                }
                if (vm.screen == Screen.MAIN) TabBar(vm.tab) { vm.tab = it }
            }
            SnackbarHost(snackbar, Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(12.dp)) { data ->
                Snackbar(data, containerColor = c.surfaceHigh, contentColor = c.text, shape = RoundedCornerShape(16.dp))
            }
        }

        val update = vm.availableUpdate
        if (vm.showUpdateDialog && update != null) {
            AlertDialog(
                onDismissRequest = { vm.showUpdateDialog = false },
                containerColor = c.surface,
                title = { Text("Update ${update.version}", color = c.text) },
                text = { Text(update.notes.ifBlank { "Eine neue Version ist verfügbar." }, color = c.textMuted) },
                confirmButton = {
                    TextButton(onClick = { vm.openUpdate(update) }) {
                        Text("HERUNTERLADEN", style = MaterialTheme.typography.labelLarge, color = c.accent)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { vm.showUpdateDialog = false }) {
                        Text("SPÄTER", style = MaterialTheme.typography.labelLarge, color = c.textMuted)
                    }
                },
            )
        }
    }
}

/** Untere Navigation im Nothing-Stil: Mono-Beschriftung mit Punkt für den aktiven Tab. */
@Composable
private fun TabBar(current: Tab, onSelect: (Tab) -> Unit) {
    val c = VoidTheme.colors
    Column(Modifier.fillMaxWidth().background(c.background)) {
        Box(Modifier.fillMaxWidth().height(1.dp).background(c.divider))
        Row(Modifier.fillMaxWidth().padding(horizontal = 2.dp, vertical = 6.dp)) {
            Tab.entries.forEach { tab ->
                val selected = tab == current
                Column(
                    Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).clickable { onSelect(tab) }.padding(vertical = 10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(Modifier.size(6.dp).clip(CircleShape).background(if (selected) c.accent else Color.Transparent))
                    Spacer(Modifier.height(4.dp))
                    Text(
                        tab.label.uppercase(),
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                            // so groß, wie „STATISTIK“ bei fünf Tabs in die Breite passt
                            fontSize = 13.sp,
                            letterSpacing = 0.sp,
                        ),
                        color = if (selected) c.text else c.textMuted,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            }
        }
    }
}

package com.ihernux.a55opti.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.semantics.Role
import com.ihernux.a55opti.collector.AutoBlockerState
import com.ihernux.a55opti.engine.AppLanguageMode
import com.ihernux.a55opti.ui.components.OptiLanguagePill
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.ihernux.a55opti.data.UserSettings

@Composable
internal fun PolicyDialog(
    settings: UserSettings, tr: Boolean, language: AppLanguageMode, blocker: AutoBlockerState,
    openSecurity: () -> Unit, close: () -> Unit, saved: (AppLanguageMode) -> Unit
) {
    val policy = remember { settings.thresholds() }
    var days by remember { mutableIntStateOf(policy.minForegroundDays) }
    var minutes by remember { mutableIntStateOf((policy.minForegroundMs14d / 60000).toInt()) }
    var starts by remember { mutableIntStateOf(policy.minLaunches14d) }
    var charging by remember { mutableStateOf(settings.chargingOnly) }
    var redirect by remember { mutableStateOf(settings.returnToBlocker) }
    var chosen by remember { mutableStateOf(language) }
    AlertDialog(onDismissRequest = close,
        title = { Text(if (tr) "Ayarlar" else "Settings") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(if (tr) "Aday seçimi" else "Eligibility", style = MaterialTheme.typography.titleSmall)
                Text(if (tr) "Son 14 günde güncellemenin ertesi gününden itibaren toplam süre ve iki koşuldan biri aranır."
                    else "Within 14 days, starting the day after the update, meet the total time and either condition.",
                    style = MaterialTheme.typography.bodySmall)
                Counter(if (tr) "Toplam dakika" else "Total minutes", minutes, 1..120) { minutes = it }
                Counter(if (tr) "Aktif gün" else "Active days", days, 1..14) { days = it }
                Counter(if (tr) "Veya giriş" else "Or visits", starts, 1..30) { starts = it }
                val long = maxOf(minutes, 30)
                val play = maxOf(minutes, 60)
                Text(if (tr) "Alternatif olarak $long dk ve 2 giriş ya da oyunlarda $play dk yeterli. Kurulum profili varsa tüm süreler iki katına çıkar."
                    else "Alternatively, $long min with 2 visits or $play min of gameplay qualifies. Install profiles require twice the time.",
                    style = MaterialTheme.typography.bodySmall)
                HorizontalDivider()
                Option(if (tr) "Yalnızca şarjdayken derle" else "Compile only while charging", charging) { charging = it }
                Option(if (tr) "Derlemeden sonra Oto Engelleyici ekranını göster" else "Open Auto Blocker settings after compilation",
                    redirect) { redirect = it }
                val state = when (blocker) {
                    AutoBlockerState.ENABLED -> if (tr) "Açık" else "On"
                    AutoBlockerState.DISABLED -> if (tr) "Kapalı" else "Off"
                    AutoBlockerState.UNKNOWN -> if (tr) "Bilinmiyor" else "Unknown"
                }
                TextButton(onClick = openSecurity) {
                    Text((if (tr) "Oto Engelleyici" else "Auto Blocker") + " · " + state)
                }
                HorizontalDivider()
                Text(if (tr) "Dil" else "Language", style = MaterialTheme.typography.titleSmall)
                OptiLanguagePill(chosen, tr, { chosen = it })
            }
        },
        confirmButton = {
            TextButton(onClick = {
                settings.save(days, minutes, starts, charging, redirect)
                saved(chosen)
            }) { Text(if (tr) "Kaydet" else "Save") }
        },
        dismissButton = { TextButton(onClick = close) { Text(if (tr) "Vazgeç" else "Cancel") } }
    )
}

@Composable
private fun Option(title: String, checked: Boolean, change: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).toggleable(checked, role = Role.Switch, onValueChange = change),
        verticalAlignment = Alignment.CenterVertically) {
        Text(title, Modifier.weight(1f).padding(end = 8.dp))
        Switch(checked, null)
    }
}

@Composable
private fun Counter(title: String, value: Int, range: IntRange, set: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(title, Modifier.weight(1f))
        IconButton({ set(value - 1) }, enabled = value > range.first) { Text("−") }
        Text(value.toString())
        IconButton({ set(value + 1) }, enabled = value < range.last) { Text("+") }
    }
}

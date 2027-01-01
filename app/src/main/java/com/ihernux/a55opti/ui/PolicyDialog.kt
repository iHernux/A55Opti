package com.ihernux.a55opti.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.ihernux.a55opti.data.UserSettings

@Composable
internal fun PolicyDialog(settings: UserSettings, tr: Boolean, close: () -> Unit, saved: () -> Unit) {
    val policy = remember { settings.thresholds() }
    var days by remember { mutableIntStateOf(policy.minForegroundDays) }
    var minutes by remember { mutableIntStateOf((policy.minForegroundMs14d / 60000).toInt()) }
    var starts by remember { mutableIntStateOf(policy.minLaunches14d) }
    var charging by remember { mutableStateOf(settings.chargingOnly) }
    AlertDialog(onDismissRequest = close,
        title = { Text(if (tr) "Ayarlar" else "Settings") },
        text = {
            Column {
                Text(if (tr) "Son 14 gün · Güncellemeden sonraki tam günler" else "Last 14 days · Full days after update")
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(charging, { charging = it })
                    Text(if (tr) "Yalnızca şarjdayken derle" else "Compile only while charging")
                }
                Counter(if (tr) "Aktif gün" else "Active days", days, 1..14) { days = it }
                Counter(if (tr) "Dakika" else "Minutes", minutes, 0..120) { minutes = it }
                Counter(if (tr) "Açılış" else "Launches", starts, 0..30) { starts = it }
            }
        },
        confirmButton = {
            TextButton(onClick = { settings.save(days, minutes, starts, charging); saved() }) {
                Text(if (tr) "Kaydet ve tara" else "Save and scan")
            }
        },
        dismissButton = { TextButton(onClick = close) { Text(if (tr) "Vazgeç" else "Cancel") } }
    )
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

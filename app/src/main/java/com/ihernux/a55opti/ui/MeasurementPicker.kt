package com.ihernux.a55opti.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.ihernux.a55opti.engine.*

@Composable
internal fun MeasurementPicker(tr: Boolean, report: AnalysisReport?, busy: Boolean, start: (String) -> Unit) {
    val targets = remember(report) {
        report?.let { OptimizationEngine.selectTargets(it, OptimizationMode.SELECTIVE_FAST) }.orEmpty()
    }
    var expanded by remember(report) { mutableStateOf(false) }
    var selected by remember(report) { mutableStateOf<DecisionRecord?>(null) }
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            Text(if (tr) "A-B-A · Soğuk açılış" else "A-B-A · Cold launch")
            Text("verify → speed-profile → verify")
            Button(onClick = { expanded = true }, enabled = targets.isNotEmpty() && !busy) {
                Text(if (targets.isEmpty()) (if (tr) "Taramada uygun aday yok" else "No eligible targets")
                    else if (tr) "Uygulama seç" else "Choose app")
            }
            DropdownMenu(expanded, { expanded = false }) {
                targets.forEach { app ->
                    DropdownMenuItem(text = { Text(app.label + " · " + app.packageName) },
                        onClick = { expanded = false; selected = app })
                }
            }
        }
    }
    selected?.let { app ->
        AlertDialog(onDismissRequest = { selected = null }, title = { Text(app.label) },
            text = { Text(if (tr)
                "Uygulama 33 kez (gerekirse en fazla 39) zorla kapatılıp açılır. Kaydedilmemiş işler kaybolabilir. Ekran süresi geçici olarak uzatılır. Test verify ile biter. Kesilirse son derleme durumu kalabilir. Telefonu kullanma."
                else "33 forced stops (up to 39 with retries) and launches. Save your work. Screen timeout is temporarily extended. Ends in verify. Interruptions may leave the last filter in place. Leave the phone idle.") },
            confirmButton = { TextButton(onClick = { selected = null; start(app.packageName) }, enabled = !busy) {
                Text(if (tr) "Testi başlat" else "Start test")
            } },
            dismissButton = { TextButton({ selected = null }) { Text(if (tr) "Vazgeç" else "Cancel") } })
    }
}

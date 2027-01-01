package com.ihernux.a55opti.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.ihernux.a55opti.engine.*
import com.ihernux.a55opti.ui.components.OptiCard
import com.ihernux.a55opti.ui.components.OptiSecondaryButton
import com.ihernux.a55opti.ui.theme.LocalOptiPalette

@Composable
internal fun MeasurementPicker(tr: Boolean, report: AnalysisReport?, busy: Boolean, start: (String) -> Unit) {
    val targets = remember(report) {
        report?.let { OptimizationEngine.selectTargets(it) }.orEmpty()
    }
    var expanded by remember(report) { mutableStateOf(false) }
    var selected by remember(report) { mutableStateOf<DecisionRecord?>(null) }
    val palette = LocalOptiPalette.current
    OptiCard(tier1 = true) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(if (tr) "Soğuk açılış testi" else "Cold launch test",
                style = MaterialTheme.typography.titleMedium, color = palette.ink)
            Text(if (tr) "verify · 33 açılışla A-B-A\nKurulum profili · 22 açılışla önce / sonra" else "verify · 33 launches for A-B-A\nInstall profile · 22 launches for before / after",
                style = MaterialTheme.typography.bodySmall, color = palette.inkSecondary)
            if (targets.isEmpty()) {
                Text(if (tr) "Ölçüm için taramada uygun bir aday bulunmalı." else "Scan for eligible apps before testing.",
                    style = MaterialTheme.typography.bodySmall, color = palette.inkSecondary)
            } else {
                OptiSecondaryButton(if (tr) "Uygulama seç" else "Choose app", { expanded = true },
                    Modifier.fillMaxWidth(), enabled = !busy, leadingIcon = OptiIcons.Pulse)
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
        val observation = app.artStatus == com.ihernux.a55opti.engine.ArtFilter.SPEED_PROFILE
        AlertDialog(onDismissRequest = { selected = null }, title = { Text(app.label) },
            text = { Text(if (observation) {
                if (tr) "Uygulama 22 kez (en fazla 26) zorla kapatılıp açılır. İşini kaydet. Önce mevcut profil ölçülür. Ardından profil yeniden derlenir ve tekrar ölçülür. İlk profil geri yüklenemez. Sonuç yalnızca gözlemdir. Test boyunca telefonu kullanma."
                else "Save your work. 22 forced restarts (up to 26) measure the existing profile and a forced refresh. The original profile cannot be restored. This is observational. Leave the phone idle."
            } else if (tr)
                "Uygulama 33 kez (gerekirse en fazla 39) zorla kapatılıp açılır. Kaydedilmemiş işler kaybolabilir. Ekran süresi geçici olarak uzatılır. Test verify ile biter. İlk açılış grubu mevcut verify durumunu kullanır. Kesilirse son derleme durumu kalabilir. Telefonu kullanma."
                else "33 forced stops (up to 39 with retries) and launches. Save your work. Screen timeout is temporarily extended. Starts and ends in verify. Interruptions may leave the last filter in place. Leave the phone idle.") },
            confirmButton = { TextButton(onClick = { selected = null; start(app.packageName) }, enabled = !busy) {
                Text(if (observation) (if (tr) "Ölç ve yeniden derle" else "Measure and recompile")
                    else if (tr) "Testi başlat" else "Start test")
            } },
            dismissButton = { TextButton({ selected = null }) { Text(if (tr) "Vazgeç" else "Cancel") } })
    }
}

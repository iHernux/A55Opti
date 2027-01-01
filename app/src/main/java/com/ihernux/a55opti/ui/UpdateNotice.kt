package com.ihernux.a55opti.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.ihernux.a55opti.engine.AnalysisReport
import com.ihernux.a55opti.engine.OptimizationEngine
import com.ihernux.a55opti.engine.UpdateReview
import com.ihernux.a55opti.ui.components.OptiCard
import com.ihernux.a55opti.ui.theme.LocalOptiPalette

@Composable
internal fun UpdateNotice(review: UpdateReview, tr: Boolean, skip: () -> Unit) {
    val palette = LocalOptiPalette.current
    val days = review.kind.days
    val count = review.targets.size
    OptiCard {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(if (tr) review.kind.tr else review.kind.en, color = palette.ink, style = MaterialTheme.typography.titleMedium)
            Text(if (tr) "${review.affected} paket verify durumuna döndü. Son $days gün içinde kullanıma göre $count bakım adayı var."
                else "${review.affected} packages returned to verify. $count eligible for maintenance over the last $days days.",
                color = palette.inkMuted, style = MaterialTheme.typography.bodyMedium)
            if (count > 0) TextButton(onClick = skip) {
                Text(if (tr) "Bu güncellemeyi atla" else "Skip this update")
            }
        }
    }
}

@Composable
internal fun UpdateConfirmation(report: AnalysisReport, review: UpdateReview, tr: Boolean,
                                close: () -> Unit, approve: () -> Unit) {
    val targets = OptimizationEngine.selectTargets(report)
    AlertDialog(onDismissRequest = close,
        title = { Text(if (tr) "Güncelleme sonrası bakım" else "Post-update maintenance") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(if (tr) "Aşağıdaki uygulamalar speed-profile ile derlenecek. Android son profili kendisi seçer."
                    else "These apps will be submitted for speed-profile compilation. Android selects the final profile.")
                for ((updated, rows) in targets.groupBy { it.packageName in review.targets }) {
                    val label = if (updated) {
                        if (tr) "Güncelleme sonrası" else "After update"
                    } else if (tr) "Normal adaylar" else "Regular candidates"
                    Text("$label · ${rows.size}", style = MaterialTheme.typography.titleSmall)
                    for (row in rows) {
                        Text(row.label)
                        Text(row.packageName, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = approve) { Text(if (tr) "Optimize et" else "Optimize") } },
        dismissButton = { TextButton(onClick = close) { Text(if (tr) "Vazgeç" else "Cancel") } }
    )
}

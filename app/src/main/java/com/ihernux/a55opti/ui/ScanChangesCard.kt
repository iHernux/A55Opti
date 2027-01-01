package com.ihernux.a55opti.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.ihernux.a55opti.engine.*
import com.ihernux.a55opti.ui.components.OptiCard
import com.ihernux.a55opti.ui.theme.LocalOptiPalette

@Composable
internal fun ScanChangesCard(changes: List<ScanChange>, tr: Boolean) {
    val palette = LocalOptiPalette.current
    var expanded by remember(changes) { mutableStateOf(false) }
    OptiCard {
        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            TextButton(onClick = { expanded = !expanded }) {
                Text(if (tr) "Aday değişiklikleri · ${changes.size}" else "Candidate changes · ${changes.size}")
            }
            if (expanded) for (change in changes) {
                val before = change.before
                val after = change.after
                val absent = if (tr) "Listede yok" else "Absent"
                fun state(row: DecisionRecord?): String {
                    if (row == null) return absent
                    val reason = row.artReason.takeIf(String::isNotBlank)?.let { " / $it" }.orEmpty()
                    return "${row.outcome.label(tr)} · ${row.artStatus.raw}$reason"
                }
                HorizontalDivider()
                Text(change.label, style = MaterialTheme.typography.titleMedium, color = palette.ink)
                Text(state(before) + " → " + state(after), style = MaterialTheme.typography.bodySmall, color = palette.inkSecondary)
                if (after != null) Text(after.rationale, style = MaterialTheme.typography.bodySmall, color = palette.inkSecondary)
            }
        }
    }
}

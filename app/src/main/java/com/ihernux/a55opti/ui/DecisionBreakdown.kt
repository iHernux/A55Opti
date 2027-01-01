package com.ihernux.a55opti.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ihernux.a55opti.engine.*
import com.ihernux.a55opti.ui.components.OptiCard
import com.ihernux.a55opti.ui.theme.LocalOptiPalette

@Composable
internal fun DecisionBreakdown(report: AnalysisReport, tr: Boolean, open: (DecisionOutcome) -> Unit) {
    val palette = LocalOptiPalette.current
    val counts = remember(report) { report.decisions.groupingBy { it.outcome }.eachCount() }
    OptiCard {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
            Text(if (tr) "Tarama sonuçları" else "Scan results", color = palette.ink,
                style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(vertical = 8.dp))
            val rows = counts.entries.sortedWith(
                compareByDescending<Map.Entry<DecisionOutcome, Int>> { it.key == DecisionOutcome.CANDIDATE }
                    .thenByDescending { it.value }
            )
            Row(Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)),
                horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                for ((decision, count) in rows) {
                    Box(Modifier.weight(count.toFloat()).fillMaxHeight().background(decisionColor(decision)))
                }
            }
            for ((decision, count) in rows) {
                Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable { open(decision) },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Box(Modifier.size(9.dp).clip(RoundedCornerShape(3.dp)).background(decisionColor(decision)))
                    Text(decision.label(tr), Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium,
                        color = palette.ink)
                    Text(count.toString(), color = palette.ink, fontWeight = FontWeight.SemiBold)
                    Icon(OptiIcons.ChevronRight, null, Modifier.size(16.dp), tint = palette.inkMuted)
                }
            }
        }
    }
}

@Composable
private fun decisionColor(decision: DecisionOutcome) = with(LocalOptiPalette.current) {
    when (decision) {
        DecisionOutcome.CANDIDATE -> amber
        DecisionOutcome.DO_NOTHING_PROTECTED -> inkMuted
        DecisionOutcome.DO_NOTHING_ALREADY_OPTIMIZED -> green
        DecisionOutcome.DO_NOTHING_LOW_USAGE -> blue
        DecisionOutcome.DO_NOTHING_COOLDOWN -> inkSecondary
        DecisionOutcome.DO_NOTHING_RECENT_UPDATE -> blue
        DecisionOutcome.DO_NOTHING_UNCERTAIN -> red
    }
}

@Composable
internal fun PackageSelectors(rows: List<DecisionRecord>, query: PackageQuery, tr: Boolean,
                              artAvailable: Boolean, change: (PackageQuery) -> Unit) {
    val decisions = remember(rows, query.text, query.art) {
        rows.filter(query.copy(decision = null)::matches)
    }
    val filters = remember(rows, query.text, query.decision) {
        rows.filter(query.copy(art = ArtView.ALL)::matches)
    }
    Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        val any = if (tr) "Tümü" else "All"
        Selector(Modifier.weight(1f), if (tr) "Karar" else "Decision", query.decision?.label(tr) ?: any,
            listOf(null) + DecisionOutcome.entries.filter { choice ->
                choice == query.decision || rows.any { it.outcome == choice }
            }, { it?.label(tr) ?: any }, { d -> decisions.count { d == null || it.outcome == d } }
        ) { change(query.copy(decision = it)) }
        if (artAvailable) {
            Selector(Modifier.weight(1f), "ART", query.art.label(tr), ArtView.entries,
                { it.label(tr) }, { art -> filters.count(art::includes) }) { change(query.copy(art = it)) }
        }
    }
}

@Composable
private fun <T> Selector(modifier: Modifier, heading: String, selected: String, choices: List<T>,
                         label: (T) -> String, count: (T) -> Int, choose: (T) -> Unit) {
    val palette = LocalOptiPalette.current
    var expanded by remember { mutableStateOf(false) }
    Box(modifier) {
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(palette.surfaceTop)
            .clickable { expanded = true }.padding(horizontal = 13.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(heading, color = palette.inkSecondary, style = MaterialTheme.typography.labelSmall)
                Text(selected, color = palette.ink, style = MaterialTheme.typography.bodyMedium,
                    maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            Icon(OptiIcons.ChevronDown, null, Modifier.size(16.dp), tint = palette.inkSecondary)
        }
        DropdownMenu(expanded, { expanded = false }) {
            choices.forEach { option ->
                DropdownMenuItem(text = { Text(label(option)) },
                    trailingIcon = { Text(count(option).toString()) },
                    onClick = { expanded = false; choose(option) })
            }
        }
    }
}

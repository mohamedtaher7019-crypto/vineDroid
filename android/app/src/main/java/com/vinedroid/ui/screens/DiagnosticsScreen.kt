package com.vinedroid.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.vinedroid.domain.model.DiagnosticEntry
import com.vinedroid.domain.model.DiagnosticLevel
import com.vinedroid.ui.theme.VineError
import com.vinedroid.ui.theme.VineMuted
import com.vinedroid.ui.theme.VinePrimary
import com.vinedroid.ui.theme.VineSurface
import com.vinedroid.ui.theme.VineWarn
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun DiagnosticsScreen(
    logs: List<DiagnosticEntry>,
    onClear: () -> Unit,
    onExportText: () -> String
) {
    var filterLevel by remember { mutableStateOf<DiagnosticLevel?>(null) }
    val clipboard = LocalClipboardManager.current
    val formatter = remember { SimpleDateFormat("HH:mm:ss.SSS", Locale.US) }

    val filtered = remember(logs, filterLevel) {
        val base = if (filterLevel == null) logs else logs.filter { it.level == filterLevel }
        base.asReversed()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Diagnostics Log", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { clipboard.setText(AnnotatedString(onExportText())) }) {
                    Text("Copy")
                }
                OutlinedButton(onClick = onClear) {
                    Text("Clear")
                }
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = filterLevel == null, onClick = { filterLevel = null }, label = { Text("ALL") })
            DiagnosticLevel.entries.forEach { level ->
                FilterChip(
                    selected = filterLevel == level,
                    onClick = { filterLevel = level },
                    label = { Text(level.name) }
                )
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (filtered.isEmpty()) {
                item {
                    Text("No log entries recorded.", color = VineMuted, style = MaterialTheme.typography.bodySmall)
                }
            } else {
                items(filtered) { entry ->
                    val color = when (entry.level) {
                        DiagnosticLevel.INFO -> VinePrimary
                        DiagnosticLevel.WARN -> VineWarn
                        DiagnosticLevel.ERROR -> VineError
                    }
                    Card(colors = CardDefaults.cardColors(containerColor = VineSurface)) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = "${formatter.format(Date(entry.timestampEpochMs))} [${entry.level}] ${entry.tag}",
                                style = MaterialTheme.typography.labelSmall,
                                fontFamily = FontFamily.Monospace,
                                color = color
                            )
                            Text(
                                text = entry.message,
                                style = MaterialTheme.typography.bodySmall,
                                fontFamily = FontFamily.Monospace
                            )
                        }
                    }
                }
            }
        }
    }
}

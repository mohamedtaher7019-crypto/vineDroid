package com.vinedroid.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.vinedroid.domain.model.CheckSeverity
import com.vinedroid.domain.model.CompatibilityReport
import com.vinedroid.domain.model.CompatibilityStatus
import com.vinedroid.domain.model.EngineInfo
import com.vinedroid.ui.theme.VineError
import com.vinedroid.ui.theme.VineMuted
import com.vinedroid.ui.theme.VinePrimary
import com.vinedroid.ui.theme.VineSurface
import com.vinedroid.ui.theme.VineWarn

@Composable
fun CompatibilityScreen(
    report: CompatibilityReport?,
    engineInfo: EngineInfo?,
    onRefresh: () -> Unit
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Host Compatibility", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                    Text("Hardware, ABI, Userspace & Virtualization", style = MaterialTheme.typography.bodySmall, color = VineMuted)
                }
                OutlinedButton(onClick = onRefresh) {
                    Text("Re-check")
                }
            }
        }

        if (report == null) {
            item {
                Text("Collecting host device diagnostics...", color = VineMuted)
            }
            return@LazyColumn
        }

        val statusColor = when (report.overallStatus) {
            CompatibilityStatus.SUPPORTED -> VinePrimary
            CompatibilityStatus.DEGRADED_TCG_ONLY -> VineWarn
            CompatibilityStatus.UNSUPPORTED -> VineError
        }

        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = VineSurface),
                border = BorderStroke(1.dp, statusColor)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Verdict: ${report.overallStatus.name}",
                        color = statusColor,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace
                    )
                    Text(report.summaryMessage, style = MaterialTheme.typography.bodySmall)
                    Text(
                        "Device: ${report.snapshot.deviceModel} | ABIs: ${report.snapshot.supportedAbis.joinToString()}",
                        style = MaterialTheme.typography.labelSmall,
                        color = VineMuted
                    )
                    engineInfo?.let {
                        Text(
                            "Engine: ${it.name} (${it.license}) — ${it.accelerationMode}",
                            style = MaterialTheme.typography.labelSmall,
                            color = VineMuted
                        )
                    }
                }
            }
        }

        items(report.checks) { item ->
            val sevColor = when (item.severity) {
                CheckSeverity.PASS -> VinePrimary
                CheckSeverity.WARN -> VineWarn
                CheckSeverity.FAIL -> VineError
            }
            Card(colors = CardDefaults.cardColors(containerColor = VineSurface)) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(item.title, fontWeight = FontWeight.SemiBold)
                        Text(item.severity.name, color = sevColor, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
                    }
                    Text("Detected: ${item.actualValue}", style = MaterialTheme.typography.bodySmall)
                    Text("Required: ${item.requirement}", style = MaterialTheme.typography.labelSmall, color = VineMuted)
                    Text(item.detail, style = MaterialTheme.typography.bodySmall, color = VineMuted)
                }
            }
        }
    }
}

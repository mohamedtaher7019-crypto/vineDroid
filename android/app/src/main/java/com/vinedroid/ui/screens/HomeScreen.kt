package com.vinedroid.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.vinedroid.domain.model.EngineAvailability
import com.vinedroid.domain.model.VmPipelineStage
import com.vinedroid.domain.model.VmRuntimeState
import com.vinedroid.ui.VineDroidUiState
import com.vinedroid.ui.theme.VineError
import com.vinedroid.ui.theme.VineMuted
import com.vinedroid.ui.theme.VinePrimary
import com.vinedroid.ui.theme.VineSurface
import com.vinedroid.ui.theme.VineSurfaceVariant
import com.vinedroid.ui.theme.VineWarn

@Composable
fun HomeScreen(
    uiState: VineDroidUiState,
    onSelectVm: (String) -> Unit,
    onOpenCreateVm: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenImages: () -> Unit,
    onStartVm: () -> Unit,
    onStopVm: () -> Unit,
    onRebootVm: () -> Unit
) {
    val selectedVm = uiState.selectedVm
    val stateColor = when (uiState.vmState) {
        VmRuntimeState.RUNNING -> VinePrimary
        VmRuntimeState.BOOTING, VmRuntimeState.PREPARING, VmRuntimeState.STOPPING -> VineWarn
        VmRuntimeState.ERROR, VmRuntimeState.ENGINE_NOT_AVAILABLE -> VineError
        VmRuntimeState.STOPPED -> VineMuted
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "VineDroid",
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Android ARM64 Virtual Phone Host",
                        style = MaterialTheme.typography.bodySmall,
                        color = VineMuted
                    )
                }
                Button(onClick = onOpenCreateVm) {
                    Icon(Icons.Filled.Add, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Create Phone")
                }
            }
        }

        // Engine & Runtime Status Card
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = VineSurface),
                border = BorderStroke(1.dp, stateColor.copy(alpha = 0.5f))
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Engine & Runtime State", style = MaterialTheme.typography.titleMedium)
                        Surface(
                            color = stateColor.copy(alpha = 0.18f),
                            shape = MaterialTheme.shapes.small
                        ) {
                            Text(
                                text = uiState.vmState.name,
                                color = stateColor,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold,
                                style = MaterialTheme.typography.labelMedium,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }

                    val availability = uiState.engineInfo?.availability
                    when (availability) {
                        is EngineAvailability.Available -> {
                            Text(
                                text = "QEMU TCG Ready: ${availability.versionOutput}",
                                style = MaterialTheme.typography.bodySmall,
                                color = VinePrimary
                            )
                        }
                        is EngineAvailability.Unavailable -> {
                            Text(
                                text = "ENGINE_NOT_AVAILABLE (${availability.reason.name}): ${availability.detail}",
                                style = MaterialTheme.typography.bodySmall,
                                color = VineError
                            )
                        }
                        null -> {
                            Text("Probing virtualization engine...", style = MaterialTheme.typography.bodySmall, color = VineMuted)
                        }
                    }

                    uiState.activeStage?.let { stage ->
                        Text(
                            text = "Pipeline Stage: ${stage.label} (${VmPipelineStage.entries.indexOf(stage) + 1}/${VmPipelineStage.entries.size})",
                            style = MaterialTheme.typography.labelMedium,
                            color = VineWarn
                        )
                    }
                    uiState.statusBanner?.let { banner ->
                        Text(banner, style = MaterialTheme.typography.bodySmall, color = VinePrimary)
                    }
                    uiState.lastError?.let { err ->
                        Text(err, style = MaterialTheme.typography.bodySmall, color = VineError)
                    }
                }
            }
        }

        // Selected VM Controls
        item {
            Card(colors = CardDefaults.cardColors(containerColor = VineSurface)) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (selectedVm == null) {
                        Text("No Virtual Phone Configured", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "Create a virtual device profile, download or import a SHA-256 verified AOSP ARM64 image, and check host compatibility.",
                            style = MaterialTheme.typography.bodySmall,
                            color = VineMuted
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = onOpenCreateVm) { Text("Create Phone") }
                            OutlinedButton(onClick = onOpenImages) { Text("System Images") }
                        }
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(selectedVm.name, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                                Text(
                                    "${selectedVm.androidVersion.displayName} • ${selectedVm.architecture.abiName}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = VineMuted
                                )
                                Text(
                                    "RAM: ${selectedVm.ramMb} MB | CPU: ${selectedVm.cpuCores} cores | Disk: ${selectedVm.storageGb} GB",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = VineMuted
                                )
                            }
                            IconButton(onClick = onOpenSettings) {
                                Icon(Icons.Filled.Settings, contentDescription = "VM Settings")
                            }
                        }

                        val hasImage = selectedVm.imageId != null &&
                            uiState.installedImages.any { it.descriptor.id == selectedVm.imageId }
                        Text(
                            text = if (hasImage) "Verified Image: ${selectedVm.imageId}" else "System Image: Not assigned / not downloaded",
                            style = MaterialTheme.typography.bodySmall,
                            color = if (hasImage) VinePrimary else VineWarn
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = onStartVm,
                                enabled = uiState.vmState != VmRuntimeState.RUNNING && uiState.vmState != VmRuntimeState.BOOTING,
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Filled.PlayArrow, contentDescription = null)
                                Spacer(Modifier.width(4.dp))
                                Text("Start")
                            }
                            FilledTonalButton(
                                onClick = onStopVm,
                                enabled = uiState.vmState == VmRuntimeState.RUNNING || uiState.vmState == VmRuntimeState.BOOTING,
                                colors = ButtonDefaults.filledTonalButtonColors(containerColor = VineError.copy(alpha = 0.2f)),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Filled.Stop, contentDescription = null)
                                Spacer(Modifier.width(4.dp))
                                Text("Stop")
                            }
                            OutlinedButton(
                                onClick = onRebootVm,
                                enabled = uiState.vmState == VmRuntimeState.RUNNING
                            ) {
                                Icon(Icons.Filled.Refresh, contentDescription = "Reboot")
                            }
                        }

                        if (!hasImage) {
                            OutlinedButton(
                                onClick = onOpenImages,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Download / Import System Image")
                            }
                        }
                    }
                }
            }
        }

        // Saved VMs list
        if (uiState.vms.isNotEmpty()) {
            item {
                Spacer(Modifier.height(4.dp))
                Text("Virtual Devices (${uiState.vms.size})", style = MaterialTheme.typography.titleMedium)
            }
            items(uiState.vms, key = { it.id }) { vmProfile ->
                val isSelected = vmProfile.id == selectedVm?.id
                Card(
                    onClick = { onSelectVm(vmProfile.id) },
                    colors = CardDefaults.cardColors(
                        containerColor = if (isSelected) VineSurfaceVariant else VineSurface
                    ),
                    border = if (isSelected) BorderStroke(1.dp, VinePrimary) else null
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(vmProfile.name, fontWeight = FontWeight.Medium)
                            Text(
                                "${vmProfile.androidVersion.displayName} • ${vmProfile.ramMb}MB / ${vmProfile.storageGb}GB",
                                style = MaterialTheme.typography.bodySmall,
                                color = VineMuted
                            )
                        }
                        if (isSelected) {
                            Text("ACTIVE", color = VinePrimary, style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }
        }
    }
}

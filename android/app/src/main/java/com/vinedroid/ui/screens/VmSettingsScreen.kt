package com.vinedroid.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.vinedroid.domain.model.InstalledSystemImage
import com.vinedroid.domain.model.VirtualMachineProfile
import com.vinedroid.ui.theme.VineError

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun VmSettingsScreen(
    profile: VirtualMachineProfile,
    installedImages: List<InstalledSystemImage>,
    onBack: () -> Unit,
    onSave: (VirtualMachineProfile) -> Unit,
    onDelete: (String) -> Unit
) {
    var name by remember { mutableStateOf(profile.name) }
    var ramMb by remember { mutableIntStateOf(profile.ramMb) }
    var cpuCores by remember { mutableIntStateOf(profile.cpuCores) }
    var storageGb by remember { mutableIntStateOf(profile.storageGb) }
    var vncPortText by remember { mutableStateOf(profile.vncPort.toString()) }
    var adbPortText by remember { mutableStateOf(profile.adbPort.toString()) }
    var forwardAdb by remember { mutableStateOf(profile.forwardAdb) }
    var imageId by remember { mutableStateOf(profile.imageId) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Device Settings") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(16.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("Device Name") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Text("RAM Allocation: $ramMb MB", style = MaterialTheme.typography.titleSmall)
            Slider(
                value = ramMb.toFloat(),
                onValueChange = { ramMb = (it.toInt() / 256) * 256 },
                valueRange = 1024f..4096f,
                steps = 11
            )

            Text("vCPU Cores: $cpuCores", style = MaterialTheme.typography.titleSmall)
            Slider(
                value = cpuCores.toFloat(),
                onValueChange = { cpuCores = it.toInt().coerceIn(1, 8) },
                valueRange = 1f..8f,
                steps = 6
            )

            Text("Storage Size: $storageGb GB", style = MaterialTheme.typography.titleSmall)
            Slider(
                value = storageGb.toFloat(),
                onValueChange = { storageGb = it.toInt().coerceIn(4, 32) },
                valueRange = 4f..32f,
                steps = 27
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = vncPortText,
                    onValueChange = { vncPortText = it.filter(Char::isDigit) },
                    label = { Text("VNC Port") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = adbPortText,
                    onValueChange = { adbPortText = it.filter(Char::isDigit) },
                    label = { Text("ADB Port") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Forward Guest ADB (127.0.0.1 -> guest:5555)")
                Switch(checked = forwardAdb, onCheckedChange = { forwardAdb = it })
            }

            if (installedImages.isNotEmpty()) {
                Text("Assigned System Image", style = MaterialTheme.typography.titleSmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    installedImages.forEach { img ->
                        FilterChip(
                            selected = imageId == img.descriptor.id,
                            onClick = { imageId = img.descriptor.id },
                            label = { Text(img.descriptor.name) }
                        )
                    }
                }
            }

            Button(
                onClick = {
                    val vnc = vncPortText.toIntOrNull()?.coerceIn(5900, 6500) ?: profile.vncPort
                    val adb = adbPortText.toIntOrNull()?.coerceIn(5000, 65000) ?: profile.adbPort
                    onSave(
                        profile.copy(
                            name = name.trim().ifBlank { profile.name },
                            ramMb = ramMb,
                            cpuCores = cpuCores,
                            storageGb = storageGb,
                            vncPort = vnc,
                            adbPort = adb,
                            forwardAdb = forwardAdb,
                            imageId = imageId
                        )
                    )
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Save Settings")
            }

            OutlinedButton(
                onClick = { onDelete(profile.id) },
                colors = ButtonDefaults.outlinedButtonColors(contentColor = VineError),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Delete Virtual Phone & Disks")
            }
        }
    }
}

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
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.vinedroid.domain.model.GuestArchitecture
import com.vinedroid.domain.model.InstalledSystemImage
import com.vinedroid.domain.model.SupportedAndroidVersion
import com.vinedroid.ui.theme.VineMuted

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun CreateVmScreen(
    installedImages: List<InstalledSystemImage>,
    onCancel: () -> Unit,
    onCreate: (
        name: String,
        version: SupportedAndroidVersion,
        arch: GuestArchitecture,
        ramMb: Int,
        cpuCores: Int,
        storageGb: Int,
        imageId: String?
    ) -> Unit
) {
    var name by remember { mutableStateOf("Pixel-ARM64-VM") }
    var selectedVersion by remember { mutableStateOf(SupportedAndroidVersion.ANDROID_14) }
    var selectedArch by remember { mutableStateOf(GuestArchitecture.ARM64_V8A) }
    var ramMb by remember { mutableIntStateOf(2048) }
    var cpuCores by remember { mutableIntStateOf(4) }
    var storageGb by remember { mutableIntStateOf(8) }
    var selectedImageId by remember { mutableStateOf(installedImages.firstOrNull()?.descriptor?.id) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Create Virtual Phone") },
                navigationIcon = {
                    IconButton(onClick = onCancel) {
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
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("Device Name") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Text("Supported Android Guest Version", style = MaterialTheme.typography.titleSmall)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SupportedAndroidVersion.entries.forEach { version ->
                    FilterChip(
                        selected = selectedVersion == version,
                        onClick = {
                            selectedVersion = version
                            ramMb = version.recommendedRamMb
                            storageGb = version.minStorageGb
                        },
                        label = { Text(version.displayName) }
                    )
                }
            }

            Text("Guest Architecture", style = MaterialTheme.typography.titleSmall)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                GuestArchitecture.entries.forEach { arch ->
                    FilterChip(
                        selected = selectedArch == arch,
                        onClick = { selectedArch = arch },
                        label = { Text(arch.abiName) }
                    )
                }
            }

            Text("Memory (RAM): $ramMb MB", style = MaterialTheme.typography.titleSmall)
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

            Text("Virtual Storage (userdata): $storageGb GB", style = MaterialTheme.typography.titleSmall)
            Slider(
                value = storageGb.toFloat(),
                onValueChange = { storageGb = it.toInt().coerceIn(4, 32) },
                valueRange = 4f..32f,
                steps = 27
            )

            Text("Verified System Image", style = MaterialTheme.typography.titleSmall)
            if (installedImages.isEmpty()) {
                Text(
                    "No verified system image installed yet. You can create the profile now and download/import an image in the Images tab.",
                    style = MaterialTheme.typography.bodySmall,
                    color = VineMuted
                )
            } else {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    installedImages.forEach { img ->
                        FilterChip(
                            selected = selectedImageId == img.descriptor.id,
                            onClick = { selectedImageId = img.descriptor.id },
                            label = { Text(img.descriptor.name) }
                        )
                    }
                }
            }

            Button(
                onClick = {
                    onCreate(name, selectedVersion, selectedArch, ramMb, cpuCores, storageGb, selectedImageId)
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Create Virtual Device")
            }
        }
    }
}

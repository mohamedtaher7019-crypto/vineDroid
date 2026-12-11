package com.vinedroid.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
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
import com.vinedroid.domain.model.EngineAvailability
import com.vinedroid.domain.model.VmRuntimeState
import com.vinedroid.ui.VineDroidUiState
import com.vinedroid.ui.theme.VineError
import com.vinedroid.ui.theme.VineMuted
import com.vinedroid.ui.theme.VinePrimary
import com.vinedroid.ui.theme.VineSurface

@Composable
fun GuestDisplayScreen(
    uiState: VineDroidUiState,
    onStartVm: () -> Unit,
    onStopVm: () -> Unit,
    onRebootVm: () -> Unit
) {
    val vm = uiState.selectedVm
    val availability = uiState.engineInfo?.availability

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Guest Display Surface", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)

        Card(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            colors = CardDefaults.cardColors(containerColor = VineSurface),
            border = BorderStroke(
                1.dp,
                if (uiState.vmState == VmRuntimeState.RUNNING) VinePrimary else VineMuted.copy(alpha = 0.4f)
            )
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(20.dp),
                contentAlignment = Alignment.Center
            ) {
                when (uiState.vmState) {
                    VmRuntimeState.RUNNING -> {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text("Guest Framebuffer Active", color = VinePrimary, style = MaterialTheme.typography.titleLarge)
                            Text(
                                "Connected to QEMU VNC RFB stream at 127.0.0.1:${vm?.vncPort ?: 5901}",
                                fontFamily = FontFamily.Monospace,
                                style = MaterialTheme.typography.bodySmall
                            )
                            Text(
                                "Real pixel decoding renders via VncFrameClient / SurfaceView once QEMU virtio-gpu-pci outputs frames.",
                                color = VineMuted,
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }

                    VmRuntimeState.ENGINE_NOT_AVAILABLE -> {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("ENGINE_NOT_AVAILABLE", color = VineError, style = MaterialTheme.typography.titleLarge, fontFamily = FontFamily.Monospace)
                            Text(
                                "No simulated or fake Android screen is rendered because the QEMU TCG native engine is not installed in this build.",
                                style = MaterialTheme.typography.bodyMedium
                            )
                            if (availability is EngineAvailability.Unavailable) {
                                Text(
                                    "Reason: ${availability.reason}\n${availability.detail}\nSearched:\n${availability.searchedPaths.joinToString("\n")}",
                                    style = MaterialTheme.typography.bodySmall,
                                    fontFamily = FontFamily.Monospace,
                                    color = VineMuted
                                )
                            }
                        }
                    }

                    else -> {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text("Display Inactive (${uiState.vmState.name})", style = MaterialTheme.typography.titleMedium)
                            Text(
                                "Start a configured virtual machine with a verified system image and QEMU engine binary to attach the guest display.",
                                style = MaterialTheme.typography.bodySmall,
                                color = VineMuted
                            )
                        }
                    }
                }
            }
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = onStartVm,
                enabled = uiState.vmState != VmRuntimeState.RUNNING,
                modifier = Modifier.weight(1f)
            ) {
                Text("Boot Guest")
            }
            OutlinedButton(
                onClick = onRebootVm,
                enabled = uiState.vmState == VmRuntimeState.RUNNING,
                modifier = Modifier.weight(1f)
            ) {
                Text("Reboot")
            }
            OutlinedButton(
                onClick = onStopVm,
                enabled = uiState.vmState == VmRuntimeState.RUNNING,
                modifier = Modifier.weight(1f)
            ) {
                Text("Power Off")
            }
        }
    }
}

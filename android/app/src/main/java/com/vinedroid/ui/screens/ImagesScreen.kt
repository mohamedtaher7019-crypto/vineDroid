package com.vinedroid.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.vinedroid.domain.model.SystemImageDescriptor
import com.vinedroid.ui.VineDroidUiState
import com.vinedroid.ui.theme.VineError
import com.vinedroid.ui.theme.VineMuted
import com.vinedroid.ui.theme.VinePrimary
import com.vinedroid.ui.theme.VineSurface

@Composable
fun ImagesScreen(
    uiState: VineDroidUiState,
    onDownloadImage: (SystemImageDescriptor, String, String) -> Unit,
    onImportImage: (SystemImageDescriptor, Uri, String) -> Unit,
    onDeleteImage: (String) -> Unit
) {
    var selectedDescriptor by remember { mutableStateOf(uiState.catalogProfiles.first()) }
    var httpsUrl by remember { mutableStateOf("") }
    var expectedSha256 by remember { mutableStateOf("") }

    val filePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            onImportImage(selectedDescriptor, uri, expectedSha256)
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text("System Images & SHA-256 Verification", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Text(
                "Only verified HTTPS downloads or local AOSP images validated with SHA-256 are accepted.",
                style = MaterialTheme.typography.bodySmall,
                color = VineMuted
            )
        }

        uiState.transferProgress?.let { progress ->
            item {
                Card(colors = CardDefaults.cardColors(containerColor = VineSurface)) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("${progress.phase}: ${progress.imageId}", fontWeight = FontWeight.Medium)
                        if (progress.totalBytes > 0) {
                            val fraction = (progress.bytesProcessed.toFloat() / progress.totalBytes.toFloat()).coerceIn(0f, 1f)
                            LinearProgressIndicator(progress = { fraction }, modifier = Modifier.fillMaxWidth())
                            Text(
                                "${progress.bytesProcessed / (1024 * 1024)} MB / ${progress.totalBytes / (1024 * 1024)} MB",
                                style = MaterialTheme.typography.labelSmall,
                                color = VineMuted
                            )
                        } else {
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                            Text(
                                "${progress.bytesProcessed / (1024 * 1024)} MB processed",
                                style = MaterialTheme.typography.labelSmall,
                                color = VineMuted
                            )
                        }
                    }
                }
            }
        }

        item {
            Card(colors = CardDefaults.cardColors(containerColor = VineSurface)) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Acquire & Verify System Image", style = MaterialTheme.typography.titleMedium)

                    uiState.catalogProfiles.forEach { profile ->
                        OutlinedButton(
                            onClick = { selectedDescriptor = profile },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            val prefix = if (selectedDescriptor.id == profile.id) "● " else "○ "
                            Text("$prefix${profile.name} (${profile.licenseName})")
                        }
                    }

                    OutlinedTextField(
                        value = httpsUrl,
                        onValueChange = { httpsUrl = it },
                        label = { Text("Verified HTTPS Image URL (.img / .qcow2)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    OutlinedTextField(
                        value = expectedSha256,
                        onValueChange = { expectedSha256 = it },
                        label = { Text("Expected SHA-256 (64 hex chars, mandatory)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { onDownloadImage(selectedDescriptor, httpsUrl, expectedSha256) },
                            enabled = httpsUrl.isNotBlank() && expectedSha256.length >= 64,
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Download & Verify")
                        }
                        OutlinedButton(
                            onClick = { filePicker.launch(arrayOf("*/*")) },
                            enabled = expectedSha256.length >= 64,
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Import Local File")
                        }
                    }

                    uiState.lastError?.let { err ->
                        Text(err, style = MaterialTheme.typography.bodySmall, color = VineError)
                    }
                }
            }
        }

        item {
            Text("Verified Local Images (${uiState.installedImages.size})", style = MaterialTheme.typography.titleMedium)
        }

        if (uiState.installedImages.isEmpty()) {
            item {
                Text(
                    "No verified system images on device yet.",
                    style = MaterialTheme.typography.bodySmall,
                    color = VineMuted
                )
            }
        } else {
            items(uiState.installedImages, key = { it.descriptor.id }) { installed ->
                Card(colors = CardDefaults.cardColors(containerColor = VineSurface)) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(installed.descriptor.name, fontWeight = FontWeight.SemiBold, color = VinePrimary)
                        Text(
                            "Size: ${installed.fileSizeBytes / (1024 * 1024)} MB • ${installed.descriptor.architecture.abiName}",
                            style = MaterialTheme.typography.bodySmall
                        )
                        Text(
                            "SHA-256: ${installed.verifiedSha256}",
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = FontFamily.Monospace,
                            color = VineMuted
                        )
                        OutlinedButton(onClick = { onDeleteImage(installed.descriptor.id) }) {
                            Text("Delete Image")
                        }
                    }
                }
            }
        }
    }
}

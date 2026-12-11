package com.vinedroid

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Monitor
import androidx.compose.material.icons.filled.SdStorage
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.viewmodel.compose.viewModel
import com.vinedroid.ui.VineDroidViewModel
import com.vinedroid.ui.screens.CompatibilityScreen
import com.vinedroid.ui.screens.CreateVmScreen
import com.vinedroid.ui.screens.DiagnosticsScreen
import com.vinedroid.ui.screens.GuestDisplayScreen
import com.vinedroid.ui.screens.HomeScreen
import com.vinedroid.ui.screens.ImagesScreen
import com.vinedroid.ui.screens.VmSettingsScreen
import com.vinedroid.ui.theme.VineDroidTheme

enum class VineTab(val label: String) {
    HOME("Home"),
    DISPLAY("Display"),
    IMAGES("Images"),
    COMPAT("Compat"),
    LOGS("Logs")
}

private enum class ModalRoute {
    NONE,
    CREATE_VM,
    VM_SETTINGS
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            VineDroidTheme {
                VineDroidRoot()
            }
        }
    }
}

@Composable
fun VineDroidRoot(vm: VineDroidViewModel = viewModel()) {
    val uiState by vm.uiState.collectAsState()
    var activeTab by remember { mutableStateOf(VineTab.HOME) }
    var modalRoute by remember { mutableStateOf(ModalRoute.NONE) }

    if (modalRoute == ModalRoute.CREATE_VM) {
        CreateVmScreen(
            installedImages = uiState.installedImages,
            onCancel = { modalRoute = ModalRoute.NONE },
            onCreate = { name, version, arch, ram, cpu, disk, imageId ->
                vm.createVm(name, version, arch, ram, cpu, disk, imageId)
                modalRoute = ModalRoute.NONE
            }
        )
        return
    }

    if (modalRoute == ModalRoute.VM_SETTINGS && uiState.selectedVm != null) {
        VmSettingsScreen(
            profile = uiState.selectedVm!!,
            installedImages = uiState.installedImages,
            onBack = { modalRoute = ModalRoute.NONE },
            onSave = { updated ->
                vm.updateVmSettings(updated)
                modalRoute = ModalRoute.NONE
            },
            onDelete = { id ->
                vm.deleteVm(id)
                modalRoute = ModalRoute.NONE
            }
        )
        return
    }

    Scaffold(
        bottomBar = {
            NavigationBar {
                NavigationBarItem(
                    selected = activeTab == VineTab.HOME,
                    onClick = { activeTab = VineTab.HOME },
                    icon = { Icon(Icons.Filled.Home, contentDescription = "Home") },
                    label = { Text("Home") }
                )
                NavigationBarItem(
                    selected = activeTab == VineTab.DISPLAY,
                    onClick = { activeTab = VineTab.DISPLAY },
                    icon = { Icon(Icons.Filled.Monitor, contentDescription = "Display") },
                    label = { Text("Display") }
                )
                NavigationBarItem(
                    selected = activeTab == VineTab.IMAGES,
                    onClick = { activeTab = VineTab.IMAGES },
                    icon = { Icon(Icons.Filled.SdStorage, contentDescription = "Images") },
                    label = { Text("Images") }
                )
                NavigationBarItem(
                    selected = activeTab == VineTab.COMPAT,
                    onClick = { activeTab = VineTab.COMPAT },
                    icon = { Icon(Icons.Filled.Devices, contentDescription = "Compatibility") },
                    label = { Text("Compat") }
                )
                NavigationBarItem(
                    selected = activeTab == VineTab.LOGS,
                    onClick = { activeTab = VineTab.LOGS },
                    icon = { Icon(Icons.Filled.BugReport, contentDescription = "Diagnostics") },
                    label = { Text("Logs") }
                )
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            when (activeTab) {
                VineTab.HOME -> HomeScreen(
                    uiState = uiState,
                    onSelectVm = vm::selectVm,
                    onOpenCreateVm = { modalRoute = ModalRoute.CREATE_VM },
                    onOpenSettings = { modalRoute = ModalRoute.VM_SETTINGS },
                    onOpenImages = { activeTab = VineTab.IMAGES },
                    onStartVm = vm::startSelectedVm,
                    onStopVm = vm::stopSelectedVm,
                    onRebootVm = vm::rebootSelectedVm
                )

                VineTab.DISPLAY -> GuestDisplayScreen(
                    uiState = uiState,
                    onStartVm = vm::startSelectedVm,
                    onStopVm = vm::stopSelectedVm,
                    onRebootVm = vm::rebootSelectedVm
                )

                VineTab.IMAGES -> ImagesScreen(
                    uiState = uiState,
                    onDownloadImage = vm::downloadAndVerifyImage,
                    onImportImage = vm::importLocalImage,
                    onDeleteImage = vm::deleteImage
                )

                VineTab.COMPAT -> CompatibilityScreen(
                    report = uiState.compatibilityReport,
                    engineInfo = uiState.engineInfo,
                    onRefresh = vm::refreshEngineAndCompatibility
                )

                VineTab.LOGS -> DiagnosticsScreen(
                    logs = uiState.logs,
                    onClear = vm::clearLogs,
                    onExportText = vm::exportLogsText
                )
            }
        }
    }
}

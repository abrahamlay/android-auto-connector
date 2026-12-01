package com.aaconnector.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.aaconnector.settings.CarProfile
import com.aaconnector.settings.SettingsStore

/**
 * P0: Multi-car profile management + global settings.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    store: SettingsStore,
    onBack: () -> Unit
) {
    var profiles by remember { mutableStateOf(store.getProfiles()) }
    var autoStart by remember { mutableStateOf(store.isAutoStartAAServer()) }
    var autoBt by remember { mutableStateOf(store.isAutoConnectBluetooth()) }
    var verbose by remember { mutableStateOf(store.isVerboseLogging()) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Settings") },
                navigationIcon = {
                    TextButton(onClick = onBack) { Text("← Back") }
                }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Text("Car Profiles", style = MaterialTheme.typography.titleLarge)
                Text("Each car remembers its own resolution, bitrate, and audio settings.")
                Spacer(Modifier.height(8.dp))
            }

            items(profiles) { profile ->
                ProfileCard(profile, isActive = store.getActiveProfileId() == profile.id) {
                    store.setActiveProfileId(profile.id)
                }
            }

            item {
                OutlinedButton(onClick = { /* navigate to create profile */ }) {
                    Text("+ Add Car Profile")
                }
            }

            item { HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp)) }

            item {
                Text("Global Settings", style = MaterialTheme.typography.titleLarge)
            }

            item {
                SettingSwitch("Auto-start AA Server on boot", autoStart) {
                    autoStart = it; store.setAutoStartAAServer(it)
                }
            }

            item {
                SettingSwitch("Auto-connect Bluetooth", autoBt) {
                    autoBt = it; store.setAutoConnectBluetooth(it)
                }
            }

            item {
                SettingSwitch("Verbose logging (debug)", verbose) {
                    verbose = it; store.setVerboseLogging(it)
                }
            }
        }
    }
}

@Composable
private fun ProfileCard(profile: CarProfile, isActive: Boolean, onActivate: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = if (isActive) CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
                 else CardDefaults.cardColors()
    ) {
        Row(
            modifier = Modifier.padding(16.dp).fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Text(profile.name, style = MaterialTheme.typography.titleMedium)
                Text("${profile.resolutionWidth}x${profile.resolutionHeight} @ ${profile.frameRate}fps, ${profile.bitrateKbps}kbps",
                    style = MaterialTheme.typography.bodySmall)
            }
            if (!isActive) {
                TextButton(onClick = onActivate) { Text("Use") }
            } else {
                Text("Active", color = MaterialTheme.colorScheme.primary)
            }
        }
    }
}

@Composable
private fun SettingSwitch(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

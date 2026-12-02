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
    onBack: () -> Unit,
    onOpenBatterySettings: (() -> Unit)? = null,
) {
    var profiles by remember { mutableStateOf(store.getProfiles()) }
    var autoStart by remember { mutableStateOf(store.isAutoStartAAServer()) }
    var autoBt by remember { mutableStateOf(store.isAutoConnectBluetooth()) }
    var verbose by remember { mutableStateOf(store.isVerboseLogging()) }
    var autoReconnect by remember { mutableStateOf(store.isAutoReconnect()) }
    var showAddProfile by remember { mutableStateOf(false) }
    var profileName by remember { mutableStateOf("") }
    var editingProfile by remember { mutableStateOf<CarProfile?>(null) }
    var deletingProfile by remember { mutableStateOf<CarProfile?>(null) }

    editingProfile?.let { profile ->
        AlertDialog(
            onDismissRequest = { editingProfile = null },
            title = { Text("Edit car profile") },
            text = {
                OutlinedTextField(
                    value = profileName,
                    onValueChange = { profileName = it },
                    label = { Text("Car name") },
                    singleLine = true,
                )
            },
            confirmButton = {
                Button(onClick = {
                    val name = profileName.trim()
                    if (name.isNotEmpty()) {
                        store.saveProfile(profile.copy(name = name))
                        profiles = store.getProfiles()
                        editingProfile = null
                    }
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { editingProfile = null }) { Text("Cancel") } },
        )
    }

    deletingProfile?.let { profile ->
        AlertDialog(
            onDismissRequest = { deletingProfile = null },
            title = { Text("Delete ${profile.name}?") },
            text = { Text("This saved profile will be removed.") },
            confirmButton = {
                Button(onClick = {
                    store.deleteProfile(profile.id)
                    profiles = store.getProfiles()
                    deletingProfile = null
                }) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { deletingProfile = null }) { Text("Cancel") } },
        )
    }

    if (showAddProfile) {
        AlertDialog(
            onDismissRequest = { showAddProfile = false },
            title = { Text("Add car profile") },
            text = {
                OutlinedTextField(
                    value = profileName,
                    onValueChange = { profileName = it },
                    label = { Text("Car name") },
                    singleLine = true,
                )
            },
            confirmButton = {
                Button(onClick = {
                    val name = profileName.trim()
                    if (name.isNotEmpty()) {
                        val profile = CarProfile(id = name.lowercase().replace("[^a-z0-9]+".toRegex(), "-").trim('-') + "-" + kotlin.random.Random.nextInt(1000, 9999), name = name)
                        store.saveProfile(profile)
                        profiles = store.getProfiles()
                        store.setActiveProfileId(profile.id)
                        profileName = ""
                        showAddProfile = false
                    }
                }) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { showAddProfile = false }) { Text("Cancel") }
            },
        )
    }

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
                ProfileCard(
                    profile = profile,
                    isActive = store.getActiveProfileId() == profile.id,
                    onActivate = {
                        store.setActiveProfileId(profile.id)
                        profiles = store.getProfiles()
                    },
                    onEdit = {
                        profileName = profile.name
                        editingProfile = profile
                    },
                    onDelete = { deletingProfile = profile },
                )
            }

            item {
                OutlinedButton(onClick = { showAddProfile = true }) {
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

            item {
                SettingSwitch("Auto-reconnect", autoReconnect) {
                    autoReconnect = it; store.setAutoReconnect(it)
                }
            }

            item {
                OutlinedButton(onClick = { onOpenBatterySettings?.invoke() }) {
                    Text("Battery optimization settings")
                }
            }
        }
    }
}

@Composable
private fun ProfileCard(
    profile: CarProfile,
    isActive: Boolean,
    onActivate: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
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
            Column(horizontalAlignment = androidx.compose.ui.Alignment.End) {
                if (!isActive) {
                    TextButton(onClick = onActivate) { Text("Use") }
                } else {
                    Text("Active", color = MaterialTheme.colorScheme.primary)
                }
                Row {
                    TextButton(onClick = onEdit) { Text("Edit") }
                    TextButton(onClick = onDelete) { Text("Delete") }
                }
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

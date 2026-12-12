package com.aaconnector.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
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
    var activeId by remember { mutableStateOf(store.getActiveProfileId()) }
    var autoBt by remember { mutableStateOf(store.isAutoConnectBluetooth()) }
    var verbose by remember { mutableStateOf(store.isVerboseLogging()) }
    var autoReconnect by remember { mutableStateOf(store.isAutoReconnect()) }
    var editingProfile by remember { mutableStateOf<CarProfile?>(null) }
    var deletingProfile by remember { mutableStateOf<CarProfile?>(null) }

    editingProfile?.let { profile ->
        EditProfileDialog(profile, onDismiss = { editingProfile = null }) { updated ->
            store.saveProfile(updated)
            if (profile.name.isBlank()) {
                store.setActiveProfileId(updated.id)
                activeId = updated.id
            }
            profiles = store.getProfiles()
            editingProfile = null
        }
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
                    activeId = store.getActiveProfileId()
                    deletingProfile = null
                }) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { deletingProfile = null }) { Text("Cancel") } },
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
                Text("The selected profile applies on the next connection. HUD validation is Coming Soon.")
                Spacer(Modifier.height(8.dp))
            }

            items(profiles, key = { it.id }) { profile ->
                ProfileCard(
                    profile = profile,
                    isActive = activeId == profile.id,
                    onActivate = {
                        store.setActiveProfileId(profile.id)
                        activeId = profile.id
                    },
                    onEdit = { editingProfile = profile },
                    onDelete = { deletingProfile = profile },
                )
            }

            item {
                OutlinedButton(onClick = {
                    editingProfile = CarProfile(id = kotlin.random.Random.nextLong().toString(), name = "")
                }) {
                    Text("+ Add Car Profile")
                }
            }

            item { HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp)) }

            item {
                Text("Global Settings", style = MaterialTheme.typography.titleLarge)
            }

            item {
                SettingSwitch("Auto-connect car audio", autoBt) {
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
private fun EditProfileDialog(
    profile: CarProfile,
    onDismiss: () -> Unit,
    onSave: (CarProfile) -> Unit,
) {
    var name by remember(profile) { mutableStateOf(profile.name) }
    var width by remember(profile) { mutableStateOf(profile.resolutionWidth.toString()) }
    var height by remember(profile) { mutableStateOf(profile.resolutionHeight.toString()) }
    var fps by remember(profile) { mutableStateOf(profile.frameRate.toString()) }
    var bitrate by remember(profile) { mutableStateOf(profile.bitrateKbps.toString()) }
    var adaptive by remember(profile) { mutableStateOf(profile.adaptiveBitrate) }
    val w = width.toIntOrNull()?.takeIf { it in 640..3840 }
    val h = height.toIntOrNull()?.takeIf { it in 360..2160 }
    val rate = fps.toIntOrNull()?.takeIf { it in 24..60 }
    val kbps = bitrate.toIntOrNull()?.takeIf { it in 1000..10000 }
    val numericKeyboard = KeyboardOptions(keyboardType = KeyboardType.Number)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (profile.name.isBlank()) "Add car profile" else "Edit car profile") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(name, { name = it }, label = { Text("Car name") }, singleLine = true)
                OutlinedTextField(width, { width = it }, label = { Text("Width (640–3840)") }, singleLine = true,
                    keyboardOptions = numericKeyboard, isError = w == null)
                OutlinedTextField(height, { height = it }, label = { Text("Height (360–2160)") }, singleLine = true,
                    keyboardOptions = numericKeyboard, isError = h == null)
                OutlinedTextField(fps, { fps = it }, label = { Text("Frame rate (24–60)") }, singleLine = true,
                    keyboardOptions = numericKeyboard, isError = rate == null)
                OutlinedTextField(bitrate, { bitrate = it }, label = { Text("Bitrate (1000–10000 kbps)") }, singleLine = true,
                    keyboardOptions = numericKeyboard, isError = kbps == null)
                SettingSwitch("Adaptive bitrate", adaptive) { adaptive = it }
            }
        },
        confirmButton = {
            Button(
                enabled = name.isNotBlank() && w != null && h != null && rate != null && kbps != null,
                onClick = {
                    if (w != null && h != null && rate != null && kbps != null) {
                        onSave(profile.copy(name = name.trim(), resolutionWidth = w, resolutionHeight = h,
                            frameRate = rate, bitrateKbps = kbps, adaptiveBitrate = adaptive))
                    }
                },
            ) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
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

package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.data.cloud.CloudSyncStatus
import com.example.data.local.entity.AppSettingsEntity
import com.example.domain.CurrencyOption
import com.example.security.BiometricHelper
import com.example.ui.components.AppFooterBanner
import com.example.ui.theme.BorderSilver
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.StatusCritical
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun SettingsScreen(
    settings: AppSettingsEntity,
    currency: CurrencyOption,
    cloudStatus: CloudSyncStatus,
    cloudSyncBusy: Boolean,
    onCurrencyChange: (CurrencyOption) -> Unit,
    onUpdateSettings: ((AppSettingsEntity) -> AppSettingsEntity) -> Unit,
    onChangePin: (current: String, next: String, onDone: (Boolean, String) -> Unit) -> Unit,
    onLockApp: () -> Unit,
    onOpenBackupRestore: () -> Unit,
    onOpenAbout: () -> Unit,
    onTestCloud: () -> Unit,
    onSyncToCloud: () -> Unit,
    onRestoreFromCloud: () -> Unit,
    onSignOutGoogle: () -> Unit
) {
    val context = LocalContext.current
    val biometricSupported = remember(context) { BiometricHelper.isBiometricAvailable(context) }
    var showChangePinDialog by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Column {
                Text("Settings", style = MaterialTheme.typography.headlineMedium)
                Text(
                    text = "Currency, security, backup, and app preferences",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Currency
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, BorderSilver)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("Currency", style = MaterialTheme.typography.titleMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        CurrencyOption.entries.forEach { option ->
                            FilterChip(
                                selected = currency == option,
                                onClick = { onCurrencyChange(option) },
                                label = { Text("${option.code} (${option.symbol})") },
                                modifier = Modifier.testTag("currency_chip_${option.code}")
                            )
                        }
                    }
                }
            }
        }

        // Scanner Preferences
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, BorderSilver)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Barcode Scanner", style = MaterialTheme.typography.titleMedium)
                    SettingSwitchRow(
                        title = "Continuous Scanning",
                        subtitle = "Auto-lookup without resetting after each scan",
                        checked = settings.continuousScanEnabled,
                        onCheckedChange = { checked ->
                            onUpdateSettings { it.copy(continuousScanEnabled = checked) }
                        }
                    )
                    HorizontalDivider(color = BorderSilver)
                    SettingSwitchRow(
                        title = "Scan Sound Feedback",
                        subtitle = "Play beep tone when a barcode is recognized",
                        checked = settings.scannerBeepEnabled,
                        onCheckedChange = { checked ->
                            onUpdateSettings { it.copy(scannerBeepEnabled = checked) }
                        }
                    )
                    HorizontalDivider(color = BorderSilver)
                    SettingSwitchRow(
                        title = "Vibration Feedback",
                        subtitle = "Haptic pulse on barcode capture",
                        checked = settings.scannerVibrationEnabled,
                        onCheckedChange = { checked ->
                            onUpdateSettings { it.copy(scannerVibrationEnabled = checked) }
                        }
                    )
                }
            }
        }

        // Security & Local Login
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, BorderSilver)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Local Security", style = MaterialTheme.typography.titleMedium)
                    SettingSwitchRow(
                        title = "Require Login on Launch",
                        subtitle = "Prompt for local PIN/password when opening app",
                        checked = settings.requireAuthOnLaunch,
                        onCheckedChange = { checked ->
                            onUpdateSettings { it.copy(requireAuthOnLaunch = checked) }
                        }
                    )
                    if (biometricSupported) {
                        HorizontalDivider(color = BorderSilver)
                        SettingSwitchRow(
                            title = "Biometric Unlock",
                            subtitle = "Allow fingerprint or face unlock",
                            checked = settings.biometricEnabled,
                            onCheckedChange = { checked ->
                                onUpdateSettings { it.copy(biometricEnabled = checked) }
                            }
                        )
                    }
                    HorizontalDivider(color = BorderSilver)
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedButton(
                            onClick = { showChangePinDialog = true },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("settings_change_pin_button"),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Rounded.Key, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Change PIN")
                        }
                        Button(
                            onClick = onLockApp,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("settings_lock_app_button"),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Rounded.Lock, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Lock App")
                        }
                    }
                }
            }
        }

        // Data Backup & Restore
        item {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onOpenBackupRestore)
                    .testTag("settings_backup_restore_card"),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, BorderSilver)
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(Icons.Rounded.Backup, contentDescription = null)
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Backup & Restore", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "Export JSON, ZIP with images, AES-256 encrypted archives, or restore",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null)
                }
            }
        }

        // Firebase Cloud Firestore Sync
        item {
            val syncTimeFmt = remember { SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.US) }
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, BorderSilver)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = if (cloudStatus.isConfigured && cloudStatus.signedInAccount != null) {
                                Icons.Rounded.CloudDone
                            } else {
                                Icons.Rounded.CloudOff
                            },
                            contentDescription = null,
                            tint = if (cloudStatus.signedInAccount != null) EmeraldPrimary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text("Firebase Cloud Sync", style = MaterialTheme.typography.titleMedium)
                    }
                    if (!cloudStatus.signedInAccount.isNullOrBlank()) {
                        Text(
                            text = "Account: ${cloudStatus.signedInAccount}",
                            style = MaterialTheme.typography.labelMedium,
                            color = EmeraldPrimary
                        )
                    }
                    Text(
                        text = cloudStatus.statusMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (cloudStatus.lastSyncTimestamp != null) {
                        Text(
                            text = "Last synced: ${syncTimeFmt.format(Date(cloudStatus.lastSyncTimestamp))}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    SettingSwitchRow(
                        title = "Auto-Sync Inventory & Photos",
                        subtitle = "Push product, batch, and Firebase Storage photo changes while keeping offline BLOBs",
                        checked = settings.firebaseSyncEnabled,
                        onCheckedChange = { checked ->
                            onUpdateSettings { it.copy(firebaseSyncEnabled = checked) }
                        }
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = onSyncToCloud,
                            enabled = !cloudSyncBusy,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("settings_cloud_sync_button"),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            if (cloudSyncBusy) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.onPrimary
                                )
                            } else {
                                Icon(Icons.Rounded.CloudSync, contentDescription = null, modifier = Modifier.size(16.dp))
                            }
                            Spacer(Modifier.width(6.dp))
                            Text("Sync Now")
                        }
                        OutlinedButton(
                            onClick = onRestoreFromCloud,
                            enabled = !cloudSyncBusy,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("settings_cloud_restore_button"),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Rounded.CloudDownload, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Pull Cloud")
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedButton(
                            onClick = onTestCloud,
                            enabled = !cloudSyncBusy,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("settings_cloud_test_button"),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text("Check Cloud")
                        }
                        OutlinedButton(
                            onClick = onSignOutGoogle,
                            enabled = !cloudSyncBusy,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("settings_google_signout_button"),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.Logout, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Sign Out")
                        }
                    }
                }
            }
        }

        // About
        item {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onOpenAbout)
                    .testTag("settings_about_card"),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, BorderSilver)
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(Icons.Rounded.Info, contentDescription = null)
                    Column(modifier = Modifier.weight(1f)) {
                        Text("About EXPIRY TRACKER PRO", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "Version 1.0.0 • Owner: Julhas Miea",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null)
                }
            }
        }

        item {
            AppFooterBanner()
        }
    }

    if (showChangePinDialog) {
        ChangePinDialog(
            onDismiss = { showChangePinDialog = false },
            onSubmit = { current, next, setError ->
                onChangePin(current, next) { ok, msg ->
                    if (ok) showChangePinDialog = false else setError(msg)
                }
            }
        )
    }
}

@Composable
private fun SettingSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun ChangePinDialog(
    onDismiss: () -> Unit,
    onSubmit: (current: String, next: String, setError: (String) -> Unit) -> Unit
) {
    var currentPin by remember { mutableStateOf("") }
    var newPin by remember { mutableStateOf("") }
    var confirmPin by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Change PIN / Password") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = currentPin,
                    onValueChange = { currentPin = it; errorMsg = null },
                    label = { Text("Current PIN/Password") },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    singleLine = true
                )
                OutlinedTextField(
                    value = newPin,
                    onValueChange = { newPin = it; errorMsg = null },
                    label = { Text("New PIN/Password (min 4 chars)") },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    singleLine = true
                )
                OutlinedTextField(
                    value = confirmPin,
                    onValueChange = { confirmPin = it; errorMsg = null },
                    label = { Text("Confirm New PIN/Password") },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    singleLine = true
                )
                if (errorMsg != null) {
                    Text(errorMsg!!, color = StatusCritical, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                when {
                    newPin.length < 4 -> errorMsg = "New PIN must be at least 4 characters."
                    newPin != confirmPin -> errorMsg = "New PINs do not match."
                    else -> onSubmit(currentPin, newPin) { msg -> errorMsg = msg }
                }
            }) {
                Text("Update")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

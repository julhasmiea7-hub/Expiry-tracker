package com.example.ui.screens

import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.EnhancedEncryption
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.FolderZip
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.data.cloud.CloudSyncStatus
import com.example.data.export.RestoreMode
import com.example.data.local.entity.BackupRecordEntity
import com.example.domain.BackupImportPreview
import com.example.ui.theme.BorderSilver
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.InkBlack
import com.example.ui.theme.StatusCritical
import com.example.util.ImageUtils
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BackupRestoreScreen(
    backupRecords: List<BackupRecordEntity>,
    backupPreview: BackupImportPreview?,
    pendingEncryptedBytes: Pair<String, ByteArray>?,
    cloudStatus: CloudSyncStatus,
    cloudSyncBusy: Boolean,
    onBack: () -> Unit,
    onExportJson: ((File) -> Unit) -> Unit,
    onExportZip: (password: String?, (File) -> Unit) -> Unit,
    onInspectUri: (Uri, String) -> Unit,
    onDecryptPending: (String, ByteArray, String) -> Unit,
    onDismissDecrypt: () -> Unit,
    onDismissPreview: () -> Unit,
    onConfirmRestore: (RestoreMode) -> Unit,
    onSyncToCloud: () -> Unit,
    onRestoreFromCloud: () -> Unit
) {
    val context = LocalContext.current
    var showEncryptDialog by remember { mutableStateOf(false) }
    val dateFmt = remember { SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.US) }

    val openDocumentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            var name = "backup_file"
            context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0 && cursor.moveToFirst()) {
                    name = cursor.getString(idx) ?: name
                }
            }
            onInspectUri(uri, name)
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface),
                title = { Text("Backup & Restore") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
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
                        Text("Firebase Cloud Backup (Data & Photos)", style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = "${cloudStatus.statusMessage}\nProduct photography is synced to Firebase Storage and cached locally as offline BLOBs.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button(
                                onClick = onSyncToCloud,
                                enabled = !cloudSyncBusy,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("backup_cloud_push_button"),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                if (cloudSyncBusy) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(18.dp),
                                        strokeWidth = 2.dp,
                                        color = MaterialTheme.colorScheme.onPrimary
                                    )
                                } else {
                                    Icon(Icons.Rounded.CloudSync, contentDescription = null, modifier = Modifier.size(18.dp))
                                }
                                Spacer(Modifier.width(6.dp))
                                Text("Backup to Cloud")
                            }
                            OutlinedButton(
                                onClick = onRestoreFromCloud,
                                enabled = !cloudSyncBusy,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("backup_cloud_pull_button"),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Icon(Icons.Rounded.CloudDownload, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Restore Cloud")
                            }
                        }
                    }
                }
            }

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
                        Text("Offline Local Export", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "Create full backups anytime without internet access. ZIP backups store product images as binary files.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        Button(
                            onClick = {
                                onExportZip(null) { file ->
                                    ImageUtils.shareFile(context, file, "application/zip", "Save ZIP Backup")
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("backup_export_zip_button"),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = InkBlack)
                        ) {
                            Icon(Icons.Rounded.FolderZip, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Export Full ZIP (with Images)")
                        }

                        OutlinedButton(
                            onClick = { showEncryptDialog = true },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("backup_export_encrypted_button"),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Rounded.EnhancedEncryption, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Export Encrypted Backup (.etp)")
                        }

                        OutlinedButton(
                            onClick = {
                                onExportJson { file ->
                                    ImageUtils.shareFile(context, file, "application/json", "Save JSON Backup")
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("backup_export_json_button"),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Rounded.Code, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Export JSON Database")
                        }
                    }
                }
            }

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
                        Text("Import & Restore", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "Existing data is never deleted automatically. You will review backup contents and duplicate counts before confirming.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Button(
                            onClick = { openDocumentLauncher.launch(arrayOf("*/*")) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("backup_import_button"),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Rounded.FileUpload, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Select Backup File (.zip, .etp, .json)")
                        }
                    }
                }
            }

            item {
                Text("Backup History", style = MaterialTheme.typography.titleLarge)
            }

            if (backupRecords.isEmpty()) {
                item {
                    Text(
                        "No backups recorded yet.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                items(backupRecords, key = { it.id }) { rec ->
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, BorderSilver)
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(rec.fileName, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                                Text(
                                    rec.format,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = EmeraldPrimary,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Text(
                                text = "${rec.productCount} products • ${rec.batchCount} batches • ${rec.imageCount} images",
                                style = MaterialTheme.typography.bodySmall
                            )
                            Text(
                                text = "${dateFmt.format(Date(rec.createdAt))} • ${rec.notes}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }

    if (showEncryptDialog) {
        var password by remember { mutableStateOf("") }
        var confirm by remember { mutableStateOf("") }
        var err by remember { mutableStateOf<String?>(null) }

        AlertDialog(
            onDismissRequest = { showEncryptDialog = false },
            title = { Text("Encrypt Backup (AES-256)") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Set a password to protect this backup file.", style = MaterialTheme.typography.bodySmall)
                    OutlinedTextField(
                        value = password,
                        onValueChange = { password = it; err = null },
                        label = { Text("Backup Password (min 4 chars)") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = confirm,
                        onValueChange = { confirm = it; err = null },
                        label = { Text("Confirm Password") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true
                    )
                    if (err != null) Text(err!!, color = StatusCritical, style = MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton = {
                Button(onClick = {
                    when {
                        password.length < 4 -> err = "Password must be at least 4 characters."
                        password != confirm -> err = "Passwords do not match."
                        else -> {
                            showEncryptDialog = false
                            onExportZip(password) { file ->
                                ImageUtils.shareFile(context, file, "application/octet-stream", "Save Encrypted Backup")
                            }
                        }
                    }
                }) { Text("Create Encrypted Backup") }
            },
            dismissButton = {
                TextButton(onClick = { showEncryptDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (pendingEncryptedBytes != null) {
        var password by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = onDismissDecrypt,
            title = { Text("Decrypt Backup") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Enter the password for '${pendingEncryptedBytes.first}':")
                    OutlinedTextField(
                        value = password,
                        onValueChange = { password = it },
                        label = { Text("Backup Password") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onDecryptPending(pendingEncryptedBytes.first, pendingEncryptedBytes.second, password)
                    },
                    enabled = password.isNotEmpty()
                ) { Text("Unlock & Inspect") }
            },
            dismissButton = {
                TextButton(onClick = onDismissDecrypt) { Text("Cancel") }
            }
        )
    }

    if (backupPreview != null) {
        AlertDialog(
            onDismissRequest = onDismissPreview,
            title = { Text("Confirm Backup Restore") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("File: ${backupPreview.fileName}", style = MaterialTheme.typography.titleSmall)
                    Text("Backup Date: ${dateFmt.format(Date(backupPreview.exportedAt))}", style = MaterialTheme.typography.bodySmall)
                    Text("Products: ${backupPreview.productCount} (Duplicates detected: ${backupPreview.duplicateProductCount})", style = MaterialTheme.typography.bodySmall)
                    Text("Batches: ${backupPreview.batchCount} • Images: ${backupPreview.imageCount}", style = MaterialTheme.typography.bodySmall)
                    Text("Transactions: ${backupPreview.transactionCount} • Categories: ${backupPreview.categoryCount}", style = MaterialTheme.typography.bodySmall)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "Choose Merge to keep existing records and skip duplicates, or Replace All to overwrite local inventory.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                Button(onClick = { onConfirmRestore(RestoreMode.MERGE_SKIP_DUPLICATES) }) {
                    Text("Merge (Safe)")
                }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    TextButton(onClick = onDismissPreview) { Text("Cancel") }
                    TextButton(onClick = { onConfirmRestore(RestoreMode.REPLACE_ALL) }) {
                        Text("Replace All", color = StatusCritical)
                    }
                }
            }
        )
    }
}

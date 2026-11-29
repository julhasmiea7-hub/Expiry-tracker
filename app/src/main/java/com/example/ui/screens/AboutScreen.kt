package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.components.AppFooterBanner
import com.example.ui.theme.BorderSilver
import com.example.ui.theme.EmeraldPrimary

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AboutScreen(onBack: () -> Unit) {
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface),
                title = { Text("About") },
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
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.ic_expiry_tracker_fg_1795927793845),
                        contentDescription = "Expiry Tracker Pro Logo",
                        modifier = Modifier
                            .size(80.dp)
                            .clip(RoundedCornerShape(22.dp))
                    )
                    Text("EXPIRY TRACKER PRO", style = MaterialTheme.typography.headlineMedium)
                    Text(
                        "Version 1.0.0",
                        style = MaterialTheme.typography.labelLarge,
                        color = EmeraldPrimary,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            item {
                AboutSectionCard(
                    title = "Ownership & Credits",
                    lines = listOf(
                        "App Name: EXPIRY TRACKER PRO",
                        "Owner: Julhas Miea",
                        "Developer Credit: Developed by Julhas Miea",
                        "Copyright: © 2026 Julhas Miea. All Rights Reserved."
                    )
                )
            }

            item {
                AboutSectionCard(
                    title = "Technology Information",
                    lines = listOf(
                        "• Native Android (Kotlin, Jetpack Compose, Material 3)",
                        "• Offline-First Local Database: Room (SQLite) with 8 normalized tables & BLOB image storage",
                        "• Cloud Backend: Firebase Auth (Google Sign-In), Cloud Firestore sync & Firebase Storage for product photography",
                        "• Barcode Scanning: CameraX + Google ML Kit Barcode Scanning (EAN-13/8, UPC-A/E, Code 128/39, ITF)",
                        "• Product Lookup: Open Food Facts public API (online optional)",
                        "• Security: PBKDF2WithHmacSHA256 local login hashing, BiometricPrompt, and AES-256-GCM encrypted backups",
                        "• Exports: Offline PDF (PdfDocument), Excel (.xlsx), JSON, and ZIP archives"
                    )
                )
            }

            item {
                AboutSectionCard(
                    title = "Privacy & Data Protection",
                    lines = listOf(
                        "• All products, batches, stock ledgers, images, and settings stay stored locally on your device.",
                        "• Cloud Firestore sync is isolated per signed-in Google user ID via zero-trust security rules.",
                        "• Zero analytics trackers or third-party telemetry.",
                        "• Local PIN/password protects the offline vault interface alongside your Google cloud account."
                    )
                )
            }

            item {
                AppFooterBanner()
            }
        }
    }
}

@Composable
private fun AboutSectionCard(title: String, lines: List<String>) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, BorderSilver)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            lines.forEach { line ->
                Text(
                    text = line,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

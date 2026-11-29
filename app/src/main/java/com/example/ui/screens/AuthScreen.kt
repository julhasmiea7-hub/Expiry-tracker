package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import com.example.R
import com.example.security.BiometricHelper
import com.example.ui.AuthGateState
import com.example.ui.theme.BorderSilver
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldOnContainer
import com.example.ui.theme.StatusCritical

@Composable
fun AuthScreen(
    authState: AuthGateState,
    authError: String?,
    onSetup: (username: String, pin: String, biometric: Boolean) -> Unit,
    onLogin: (username: String, pin: String) -> Unit,
    onBiometricSuccess: (username: String) -> Unit,
    onClearError: () -> Unit
) {
    val context = LocalContext.current
    val biometricSupported = remember(context) { BiometricHelper.isBiometricAvailable(context) }

    val isSetup = authState is AuthGateState.NeedsSetup
    val lockedUsername = (authState as? AuthGateState.Locked)?.username.orEmpty()
    val lockedBiometric = (authState as? AuthGateState.Locked)?.biometricEnabled ?: false

    var username by remember(lockedUsername) { mutableStateOf(lockedUsername) }
    var secret by remember { mutableStateOf("") }
    var confirmSecret by remember { mutableStateOf("") }
    var enableBiometric by remember { mutableStateOf(biometricSupported) }
    var showSecret by remember { mutableStateOf(false) }
    var localValidationError by remember { mutableStateOf<String?>(null) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .safeDrawingPadding()
            .padding(20.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 460.dp)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Image(
                painter = painterResource(id = R.drawable.ic_expiry_tracker_fg_1795927793845),
                contentDescription = "Expiry Tracker Pro Emblem",
                modifier = Modifier
                    .size(74.dp)
                    .clip(RoundedCornerShape(20.dp))
            )

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = "EXPIRY TRACKER PRO",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = if (isSetup) "First-Time Local Vault Setup" else "Unlock Local Inventory",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, BorderSilver)
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = EmeraldContainer.copy(alpha = 0.55f)
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Shield,
                                contentDescription = null,
                                tint = EmeraldOnContainer,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = "Local login secures this app interface offline using PBKDF2 hashing. It is stored on this device and is not a cloud account.",
                                style = MaterialTheme.typography.bodySmall,
                                color = EmeraldOnContainer
                            )
                        }
                    }

                    OutlinedTextField(
                        value = username,
                        onValueChange = {
                            username = it
                            localValidationError = null
                            onClearError()
                        },
                        label = { Text("Username") },
                        leadingIcon = { Icon(Icons.Rounded.Person, contentDescription = null) },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("auth_username_input")
                    )

                    OutlinedTextField(
                        value = secret,
                        onValueChange = {
                            secret = it
                            localValidationError = null
                            onClearError()
                        },
                        label = { Text("PIN or Password (min 4 chars)") },
                        leadingIcon = { Icon(Icons.Rounded.Lock, contentDescription = null) },
                        trailingIcon = {
                            IconButton(onClick = { showSecret = !showSecret }) {
                                Icon(
                                    imageVector = if (showSecret) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                    contentDescription = if (showSecret) "Hide PIN" else "Show PIN"
                                )
                            }
                        },
                        visualTransformation = if (showSecret) VisualTransformation.None else PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("auth_secret_input")
                    )

                    if (isSetup) {
                        OutlinedTextField(
                            value = confirmSecret,
                            onValueChange = {
                                confirmSecret = it
                                localValidationError = null
                            },
                            label = { Text("Confirm PIN or Password") },
                            leadingIcon = { Icon(Icons.Rounded.Lock, contentDescription = null) },
                            visualTransformation = if (showSecret) VisualTransformation.None else PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("auth_confirm_input")
                        )

                        if (biometricSupported) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Enable Biometric Unlock",
                                        style = MaterialTheme.typography.titleSmall
                                    )
                                    Text(
                                        text = "Use fingerprint or face unlock on this device",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Switch(
                                    checked = enableBiometric,
                                    onCheckedChange = { enableBiometric = it }
                                )
                            }
                        }
                    }

                    val displayedError = localValidationError ?: authError
                    if (!displayedError.isNullOrBlank()) {
                        Text(
                            text = displayedError,
                            style = MaterialTheme.typography.bodySmall,
                            color = StatusCritical
                        )
                    }

                    Button(
                        onClick = {
                            if (isSetup) {
                                when {
                                    username.trim().length < 2 ->
                                        localValidationError = "Enter a username (at least 2 characters)."
                                    secret.length < 4 ->
                                        localValidationError = "PIN or password must be at least 4 characters."
                                    secret != confirmSecret ->
                                        localValidationError = "PINs/passwords do not match."
                                    else -> onSetup(username, secret, enableBiometric)
                                }
                            } else {
                                if (username.isBlank() || secret.isBlank()) {
                                    localValidationError = "Enter your username and PIN/password."
                                } else {
                                    onLogin(username, secret)
                                }
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("auth_submit_button"),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Text(if (isSetup) "Create Local Vault & Start" else "Unlock Inventory")
                    }

                    if (!isSetup && lockedBiometric && biometricSupported) {
                        OutlinedButton(
                            onClick = {
                                val activity = context as? FragmentActivity
                                if (activity != null) {
                                    BiometricHelper.authenticate(
                                        activity = activity,
                                        onSuccess = { onBiometricSuccess(lockedUsername) },
                                        onError = { msg -> localValidationError = msg }
                                    )
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("auth_biometric_button"),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Icon(Icons.Rounded.Fingerprint, contentDescription = null)
                            Spacer(Modifier.size(8.dp))
                            Text("Unlock with Biometrics")
                        }
                    }
                }
            }

            Text(
                text = "Developed & Owned by Julhas Miea\n© 2026 Julhas Miea. All Rights Reserved.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }
    }
}

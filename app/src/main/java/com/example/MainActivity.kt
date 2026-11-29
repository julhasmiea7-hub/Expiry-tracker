package com.example

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Assessment
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.QrCodeScanner
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.Assessment
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.example.data.cloud.CloudSyncResult
import com.example.data.cloud.GoogleSignInGateScreen
import com.example.data.cloud.SyncDirection
import com.example.data.cloud.attemptAutoSignIn
import com.example.data.cloud.authStateFlow
import com.example.data.cloud.onGoogleSignInClicked
import com.example.data.cloud.signOutGoogle
import com.example.domain.StockMovementType
import com.example.ui.AuthGateState
import com.example.ui.MainViewModel
import com.example.ui.navigation.AppRoute
import com.example.ui.screens.AboutScreen
import com.example.ui.screens.AlertsScreen
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.BackupRestoreScreen
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.ProductDetailScreen
import com.example.ui.screens.ProductFormScreen
import com.example.ui.screens.ProductsScreen
import com.example.ui.screens.ReportsScreen
import com.example.ui.screens.ScannerScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.ExpiryTrackerTheme
import com.google.firebase.Firebase
import com.google.firebase.auth.auth

class MainActivity : FragmentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            ExpiryTrackerTheme {
                ExpiryTrackerRoot()
            }
        }
    }
}

private data class TopNavItem(
    val label: String,
    val route: AppRoute,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

@Composable
fun ExpiryTrackerRoot() {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val firebaseUser by remember {
        Firebase.auth.authStateFlow()
    }.collectAsStateWithLifecycle(initialValue = Firebase.auth.currentUser)

    var isSigningIn by remember { mutableStateOf(false) }
    var signInError by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        if (Firebase.auth.currentUser == null) {
            attemptAutoSignIn(context, credentialManager)
        }
    }

    val currentUser = firebaseUser
    if (currentUser == null) {
        GoogleSignInGateScreen(
            isSigningIn = isSigningIn,
            errorMessage = signInError,
            onSignInClick = {
                onGoogleSignInClicked(
                    context = context,
                    credentialManager = credentialManager,
                    coroutineScope = coroutineScope,
                    onLoadingChanged = { isSigningIn = it },
                    onError = { signInError = it }
                )
            }
        )
        return
    }

    key(currentUser.uid) {
        val viewModel: MainViewModel = viewModel(key = currentUser.uid)
        val authState by viewModel.authGateState.collectAsStateWithLifecycle()
        val authError by viewModel.authError.collectAsStateWithLifecycle()
        val snackbarMessage by viewModel.snackbarMessage.collectAsStateWithLifecycle()
        val snackbarHostState = remember { SnackbarHostState() }

        LaunchedEffect(snackbarMessage) {
            snackbarMessage?.let { msg ->
                snackbarHostState.showSnackbar(msg)
                viewModel.clearSnackbar()
            }
        }

        when (val gate = authState) {
            AuthGateState.Loading -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            }

            AuthGateState.NeedsSetup, is AuthGateState.Locked -> {
                AuthScreen(
                    authState = gate,
                    authError = authError,
                    onSetup = viewModel::setupFirstUser,
                    onLogin = viewModel::login,
                    onBiometricSuccess = viewModel::unlockWithBiometric,
                    onClearError = viewModel::clearAuthError
                )
            }

            is AuthGateState.Unlocked -> {
                MainAppShell(
                    viewModel = viewModel,
                    username = gate.username,
                    snackbarHostState = snackbarHostState,
                    onSignOutGoogle = {
                        signOutGoogle(credentialManager, coroutineScope)
                    }
                )
            }
        }
    }
}

@Composable
private fun MainAppShell(
    viewModel: MainViewModel,
    username: String,
    snackbarHostState: SnackbarHostState,
    onSignOutGoogle: () -> Unit
) {
    val navController = rememberNavController()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = navBackStackEntry?.destination

    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val currency by viewModel.currency.collectAsStateWithLifecycle()
    val categories by viewModel.categories.collectAsStateWithLifecycle()
    val products by viewModel.products.collectAsStateWithLifecycle()
    val dashboardMetrics by viewModel.dashboardMetrics.collectAsStateWithLifecycle()
    val backupRecords by viewModel.backupRecords.collectAsStateWithLifecycle()
    val cloudStatus by viewModel.cloudStatus.collectAsStateWithLifecycle()
    val cloudSyncBusy by viewModel.cloudSyncBusy.collectAsStateWithLifecycle()
    val cloudConflictPrompt by viewModel.cloudConflictPrompt.collectAsStateWithLifecycle()
    val lookupState by viewModel.lookupState.collectAsStateWithLifecycle()
    val pendingOnlineMatch by viewModel.pendingOnlineMatch.collectAsStateWithLifecycle()
    val backupPreview by viewModel.backupPreview.collectAsStateWithLifecycle()
    val pendingEncryptedBackupBytes by viewModel.pendingEncryptedBackupBytes.collectAsStateWithLifecycle()

    var pendingProductSearchQuery by remember { mutableStateOf("") }

    val topLevelItems = remember {
        listOf(
            TopNavItem("Dashboard", AppRoute.Dashboard, Icons.Rounded.Dashboard, Icons.Outlined.Dashboard, "nav_dashboard"),
            TopNavItem("Products", AppRoute.Products, Icons.Rounded.Inventory2, Icons.Outlined.Inventory2, "nav_products"),
            TopNavItem("Scan", AppRoute.Scanner, Icons.Rounded.QrCodeScanner, Icons.Outlined.QrCodeScanner, "nav_scanner"),
            TopNavItem("Alerts", AppRoute.Alerts, Icons.Rounded.NotificationsActive, Icons.Outlined.NotificationsActive, "nav_alerts"),
            TopNavItem("Reports", AppRoute.Reports, Icons.Rounded.Assessment, Icons.Outlined.Assessment, "nav_reports"),
            TopNavItem("Settings", AppRoute.Settings, Icons.Rounded.Settings, Icons.Outlined.Settings, "nav_settings")
        )
    }

    val isTopLevel = topLevelItems.any { item ->
        currentDestination?.hasRoute(item.route::class) == true
    }

    fun navigateTopLevel(route: AppRoute) {
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 700.dp

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            bottomBar = {
                if (isTopLevel && !useRail) {
                    NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                        topLevelItems.forEach { item ->
                            val selected = currentDestination?.hasRoute(item.route::class) == true
                            NavigationBarItem(
                                selected = selected,
                                onClick = { navigateTopLevel(item.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                        contentDescription = item.label
                                    )
                                },
                                label = {
                                    Text(
                                        text = item.label,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                modifier = Modifier.testTag(item.testTag)
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (isTopLevel && useRail) {
                    NavigationRail(containerColor = MaterialTheme.colorScheme.surface) {
                        topLevelItems.forEach { item ->
                            val selected = currentDestination?.hasRoute(item.route::class) == true
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateTopLevel(item.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                        contentDescription = item.label
                                    )
                                },
                                label = { Text(item.label) },
                                modifier = Modifier.testTag(item.testTag)
                            )
                        }
                    }
                }

                NavHost(
                    navController = navController,
                    startDestination = AppRoute.Dashboard,
                    modifier = Modifier.weight(1f)
                ) {
                    composable<AppRoute.Dashboard> {
                        DashboardScreen(
                            username = username,
                            metrics = dashboardMetrics,
                            currency = currency,
                            onQuickScan = { navigateTopLevel(AppRoute.Scanner) },
                            onAddProduct = {
                                viewModel.setPendingOnlineMatch(null)
                                navController.navigate(AppRoute.ProductForm())
                            },
                            onSearchProducts = { query ->
                                pendingProductSearchQuery = query
                                navigateTopLevel(AppRoute.Products)
                            },
                            onOpenProduct = { id ->
                                navController.navigate(AppRoute.ProductDetail(id))
                            },
                            onOpenAlerts = { navigateTopLevel(AppRoute.Alerts) },
                            onLockApp = viewModel::lockApp
                        )
                    }

                    composable<AppRoute.Products> {
                        ProductsScreen(
                            products = products,
                            categories = categories,
                            currency = currency,
                            initialQuery = pendingProductSearchQuery,
                            onOpenProduct = { id ->
                                navController.navigate(AppRoute.ProductDetail(id))
                            },
                            onAddProduct = {
                                viewModel.setPendingOnlineMatch(null)
                                navController.navigate(AppRoute.ProductForm())
                            }
                        )
                    }

                    composable<AppRoute.Scanner> {
                        ScannerScreen(
                            settings = settings,
                            lookupState = lookupState,
                            onLookupBarcode = viewModel::lookupBarcode,
                            onResetLookup = viewModel::resetLookup,
                            onToggleContinuousScan = { enabled ->
                                viewModel.updateSettings { it.copy(continuousScanEnabled = enabled) }
                            },
                            onOpenLocalProduct = { productId ->
                                viewModel.resetLookup()
                                navController.navigate(AppRoute.ProductDetail(productId))
                            },
                            onConfirmOnlineMatch = { match ->
                                viewModel.setPendingOnlineMatch(match)
                                viewModel.resetLookup()
                                navController.navigate(
                                    AppRoute.ProductForm(
                                        prefillBarcode = match.barcode,
                                        usePendingOnlineMatch = true
                                    )
                                )
                            },
                            onAddManualProduct = { barcode ->
                                viewModel.setPendingOnlineMatch(null)
                                viewModel.resetLookup()
                                navController.navigate(AppRoute.ProductForm(prefillBarcode = barcode))
                            }
                        )
                    }

                    composable<AppRoute.Alerts> {
                        AlertsScreen(
                            products = products,
                            onOpenProduct = { id ->
                                navController.navigate(AppRoute.ProductDetail(id))
                            },
                            onMarkExpired = { item ->
                                viewModel.adjustBatchStock(
                                    batchId = item.batch.id,
                                    movementType = StockMovementType.EXPIRED,
                                    amount = item.batch.quantity,
                                    reason = "Expired batch write-off"
                                )
                            }
                        )
                    }

                    composable<AppRoute.Reports> {
                        ReportsScreen(
                            buildReport = viewModel::buildReport,
                            onExportPdf = viewModel::exportReportPdf,
                            onExportExcel = viewModel::exportReportExcel
                        )
                    }

                    composable<AppRoute.Settings> {
                        SettingsScreen(
                            settings = settings,
                            currency = currency,
                            cloudStatus = cloudStatus,
                            cloudSyncBusy = cloudSyncBusy,
                            onCurrencyChange = viewModel::setCurrency,
                            onUpdateSettings = viewModel::updateSettings,
                            onChangePin = viewModel::changePin,
                            onLockApp = viewModel::lockApp,
                            onOpenBackupRestore = { navController.navigate(AppRoute.BackupRestore) },
                            onOpenAbout = { navController.navigate(AppRoute.About) },
                            onTestCloud = viewModel::testCloudConnection,
                            onSyncToCloud = { viewModel.syncToCloud(false) },
                            onRestoreFromCloud = { viewModel.restoreFromCloud(false) },
                            onSignOutGoogle = onSignOutGoogle
                        )
                    }

                    composable<AppRoute.ProductDetail> { entry ->
                        val route = entry.toRoute<AppRoute.ProductDetail>()
                        val detail by remember(route.productId) {
                            viewModel.observeProductDetail(route.productId)
                        }.collectAsStateWithLifecycle(initialValue = null)
                        val txs by remember(route.productId) {
                            viewModel.observeProductTransactions(route.productId)
                        }.collectAsStateWithLifecycle(initialValue = emptyList())

                        ProductDetailScreen(
                            detail = detail,
                            transactions = txs,
                            currency = currency,
                            onBack = { navController.popBackStack() },
                            onEditProduct = { productId ->
                                navController.navigate(AppRoute.ProductForm(productId = productId))
                            },
                            onDeleteProduct = { productId ->
                                viewModel.deleteProduct(productId) {
                                    navController.popBackStack()
                                }
                            },
                            onAddBatch = { pId, batchNo, qty, buy, sell, expDay, sup, loc, notes ->
                                viewModel.addBatch(pId, batchNo, qty, buy, sell, expDay, sup, loc, notes) {}
                            },
                            onAdjustStock = { batchId, type, amount, newLoc, reason ->
                                viewModel.adjustBatchStock(batchId, type, amount, newLoc, reason)
                            },
                            onDeleteBatch = viewModel::deleteBatch
                        )
                    }

                    composable<AppRoute.ProductForm> { entry ->
                        val route = entry.toRoute<AppRoute.ProductForm>()
                        val existing = remember(route.productId, products) {
                            route.productId?.let { id -> products.firstOrNull { it.product.id == id } }
                        }
                        val onlineMatch = if (route.usePendingOnlineMatch) pendingOnlineMatch else null

                        ProductFormScreen(
                            existingProduct = existing,
                            prefillBarcode = route.prefillBarcode,
                            onlineMatch = onlineMatch,
                            categories = categories,
                            currency = currency,
                            onBack = { navController.popBackStack() },
                            onSave = { id, name, barcode, brand, cat, unit, img, low, sup, loc, notes, bNo, bQty, buy, sell, expDay ->
                                viewModel.saveProduct(
                                    existingProductId = id,
                                    name = name,
                                    barcode = barcode,
                                    brand = brand,
                                    categoryName = cat,
                                    unit = unit,
                                    imageData = img,
                                    lowStockThreshold = low,
                                    supplier = sup,
                                    location = loc,
                                    notes = notes,
                                    batchNumber = bNo,
                                    batchQuantity = bQty,
                                    purchasePrice = buy,
                                    sellingPrice = sell,
                                    expiryDateEpochDay = expDay,
                                    onSaved = { navController.popBackStack() }
                                )
                            }
                        )
                    }

                    composable<AppRoute.BackupRestore> {
                        BackupRestoreScreen(
                            backupRecords = backupRecords,
                            backupPreview = backupPreview,
                            pendingEncryptedBytes = pendingEncryptedBackupBytes,
                            cloudStatus = cloudStatus,
                            cloudSyncBusy = cloudSyncBusy,
                            onBack = { navController.popBackStack() },
                            onExportJson = viewModel::exportJsonBackup,
                            onExportZip = viewModel::exportZipBackup,
                            onInspectUri = viewModel::inspectBackupUri,
                            onDecryptPending = viewModel::inspectBackupBytes,
                            onDismissDecrypt = viewModel::dismissEncryptedPrompt,
                            onDismissPreview = viewModel::dismissBackupPreview,
                            onConfirmRestore = viewModel::confirmRestore,
                            onSyncToCloud = { viewModel.syncToCloud(false) },
                            onRestoreFromCloud = { viewModel.restoreFromCloud(false) }
                        )
                    }

                    composable<AppRoute.About> {
                        AboutScreen(onBack = { navController.popBackStack() })
                    }
                }
            }
        }

        val conflict = cloudConflictPrompt
        if (conflict != null) {
            androidx.compose.material3.AlertDialog(
                onDismissRequest = viewModel::dismissCloudConflict,
                title = { Text("Cloud Sync Conflict Detected") },
                text = {
                    val previewList = conflict.conflictingItems.take(5).joinToString("\n• ", prefix = "• ")
                    val more = if (conflict.conflictingItems.size > 5) {
                        "\n…and ${conflict.conflictingItems.size - 5} more item(s)."
                    } else ""
                    val explanation = when (conflict.direction) {
                        SyncDirection.PUSH_TO_CLOUD ->
                            "Newer edits exist in Cloud Firestore for:\n$previewList$more\n\nChoose whether to pull Cloud updates first or overwrite Cloud with this device's data."
                        SyncDirection.PULL_FROM_CLOUD ->
                            "Newer local edits exist on this device for:\n$previewList$more\n\nChoose whether to keep your newer local items or overwrite them with Cloud data."
                    }
                    Text(explanation, style = MaterialTheme.typography.bodySmall)
                },
                confirmButton = {
                    androidx.compose.material3.Button(
                        onClick = {
                            when (conflict.direction) {
                                SyncDirection.PUSH_TO_CLOUD -> viewModel.syncToCloud(forceOverwriteConflicts = true)
                                SyncDirection.PULL_FROM_CLOUD -> viewModel.restoreFromCloud(overwriteNewerLocal = true)
                            }
                        }
                    ) {
                        Text(
                            if (conflict.direction == SyncDirection.PUSH_TO_CLOUD) "Overwrite Cloud"
                            else "Overwrite Local"
                        )
                    }
                },
                dismissButton = {
                    androidx.compose.material3.TextButton(onClick = viewModel::dismissCloudConflict) {
                        Text("Cancel")
                    }
                }
            )
        }
    }
}

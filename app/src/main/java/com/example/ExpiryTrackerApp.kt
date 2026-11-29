package com.example

import android.app.Application
import com.example.data.cloud.CloudSyncService
import com.example.data.cloud.FirebaseCloudSyncService
import com.example.data.export.BackupManager
import com.example.data.export.ReportExporter
import com.example.data.local.AppDatabase
import com.example.data.remote.ProductLookupRepository
import com.example.data.repository.InventoryRepository
import com.google.firebase.Firebase
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.storage.FirebaseStorage
import com.google.firebase.storage.storage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class ExpiryTrackerApp : Application() {
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val database: AppDatabase by lazy { AppDatabase.getInstance(this) }
    val repository: InventoryRepository by lazy { InventoryRepository(database) }
    val lookupRepository: ProductLookupRepository by lazy {
        ProductLookupRepository(this, database.productDao())
    }
    val backupManager: BackupManager by lazy { BackupManager(this, database) }
    val reportExporter: ReportExporter by lazy { ReportExporter(this) }
    val firestore: FirebaseFirestore by lazy {
        FirebaseFirestore.getInstance(getString(R.string.firestore_database_id))
    }
    val firebaseStorage: FirebaseStorage by lazy { Firebase.storage }
    val cloudSyncService: CloudSyncService by lazy {
        FirebaseCloudSyncService(firestore, firebaseStorage, database)
    }

    override fun onCreate() {
        super.onCreate()
        appScope.launch {
            AppDatabase.seedInitialData(database)
        }
    }
}

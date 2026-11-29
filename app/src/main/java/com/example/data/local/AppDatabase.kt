package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.example.data.local.dao.ActivityLogDao
import com.example.data.local.dao.AppSettingsDao
import com.example.data.local.dao.BackupRecordDao
import com.example.data.local.dao.BatchDao
import com.example.data.local.dao.CategoryDao
import com.example.data.local.dao.ProductDao
import com.example.data.local.dao.StockTransactionDao
import com.example.data.local.dao.UserDao
import com.example.data.local.entity.ActivityLogEntity
import com.example.data.local.entity.AppSettingsEntity
import com.example.data.local.entity.BackupRecordEntity
import com.example.data.local.entity.BatchEntity
import com.example.data.local.entity.CategoryEntity
import com.example.data.local.entity.ProductEntity
import com.example.data.local.entity.StockTransactionEntity
import com.example.data.local.entity.UserEntity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

@Database(
    entities = [
        UserEntity::class,
        CategoryEntity::class,
        ProductEntity::class,
        BatchEntity::class,
        StockTransactionEntity::class,
        ActivityLogEntity::class,
        AppSettingsEntity::class,
        BackupRecordEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun userDao(): UserDao
    abstract fun categoryDao(): CategoryDao
    abstract fun productDao(): ProductDao
    abstract fun batchDao(): BatchDao
    abstract fun stockTransactionDao(): StockTransactionDao
    abstract fun activityLogDao(): ActivityLogDao
    abstract fun appSettingsDao(): AppSettingsDao
    abstract fun backupRecordDao(): BackupRecordDao

    companion object {
        private const val DB_NAME = "expiry_tracker_pro.db"

        @Volatile
        private var INSTANCE: AppDatabase? = null

        // Safe migration registry for future schema upgrades
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // Reserved for future non-destructive schema upgrades
            }
        }

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: buildDatabase(context.applicationContext).also { INSTANCE = it }
            }
        }

        fun createInMemoryForTest(context: Context): AppDatabase {
            return Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
                .allowMainThreadQueries()
                .build()
        }

        private fun buildDatabase(appContext: Context): AppDatabase {
            return Room.databaseBuilder(appContext, AppDatabase::class.java, DB_NAME)
                .addCallback(object : Callback() {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        super.onCreate(db)
                        CoroutineScope(Dispatchers.IO).launch {
                            seedInitialData(getInstance(appContext))
                        }
                    }
                })
                .build()
        }

        suspend fun seedInitialData(database: AppDatabase) {
            val existingSettings = database.appSettingsDao().getSettings()
            if (existingSettings == null) {
                database.appSettingsDao().upsert(AppSettingsEntity())
            }
            if (database.categoryDao().getAll().isEmpty()) {
                val now = System.currentTimeMillis()
                val defaults = listOf(
                    CategoryEntity(id = "cat_dairy", name = "Dairy & Eggs", colorHex = "#0EA5E9", iconName = "egg", createdAt = now, updatedAt = now),
                    CategoryEntity(id = "cat_beverages", name = "Beverages", colorHex = "#3B82F6", iconName = "local_drink", createdAt = now, updatedAt = now),
                    CategoryEntity(id = "cat_bakery", name = "Bakery", colorHex = "#F59E0B", iconName = "bakery_dining", createdAt = now, updatedAt = now),
                    CategoryEntity(id = "cat_produce", name = "Fresh Produce", colorHex = "#10B981", iconName = "eco", createdAt = now, updatedAt = now),
                    CategoryEntity(id = "cat_snacks", name = "Snacks & Confectionery", colorHex = "#EC4899", iconName = "cookie", createdAt = now, updatedAt = now),
                    CategoryEntity(id = "cat_pantry", name = "Pantry & Staples", colorHex = "#8B5CF6", iconName = "inventory_2", createdAt = now, updatedAt = now),
                    CategoryEntity(id = "cat_frozen", name = "Frozen Foods", colorHex = "#06B6D4", iconName = "ac_unit", createdAt = now, updatedAt = now),
                    CategoryEntity(id = "cat_personal", name = "Personal Care", colorHex = "#14B8A6", iconName = "spa", createdAt = now, updatedAt = now),
                    CategoryEntity(id = "cat_household", name = "Household", colorHex = "#64748B", iconName = "cleaning_services", createdAt = now, updatedAt = now),
                    CategoryEntity(id = "cat_medicine", name = "Medicine & Health", colorHex = "#EF4444", iconName = "medication", createdAt = now, updatedAt = now)
                )
                database.categoryDao().insertAll(defaults)
            }
        }
    }
}

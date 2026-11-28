package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

@Database(
    entities = [
        StoreSettingsEntity::class,
        StoreMemberEntity::class,
        CategoryEntity::class,
        ProductEntity::class,
        StockMovementEntity::class,
        ExchangeRateEntity::class,
        CustomerEntity::class,
        SupplierEntity::class,
        InvoiceEntity::class,
        InvoiceItemEntity::class,
        PaymentEntity::class,
        DebtEntity::class,
        ExpenseEntity::class,
        DailySummaryEntity::class,
        MonthlySummaryEntity::class,
        AuditLogEntity::class,
        SyncQueueEntity::class,
        BackupOperationLogEntity::class
    ],
    version = 2,
    exportSchema = false
)
abstract class AlMamoDatabase : RoomDatabase() {
    abstract fun dao(): AlMamoDao

    companion object {
        @Volatile
        private var INSTANCE: AlMamoDatabase? = null

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE expenses ADD COLUMN entryType TEXT NOT NULL DEFAULT 'EXPENSE'")
                db.execSQL("ALTER TABLE daily_summary ADD COLUMN withdrawalsUsd REAL NOT NULL DEFAULT 0.0")
                db.execSQL("ALTER TABLE monthly_summary ADD COLUMN withdrawalsUsd REAL NOT NULL DEFAULT 0.0")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `backup_logs` (
                        `id` TEXT NOT NULL,
                        `operationType` TEXT NOT NULL,
                        `triggerSource` TEXT NOT NULL,
                        `status` TEXT NOT NULL,
                        `fileName` TEXT NOT NULL,
                        `driveFileId` TEXT NOT NULL,
                        `sizeBytes` INTEGER NOT NULL,
                        `checksumSha256` TEXT NOT NULL,
                        `backupAccountEmail` TEXT NOT NULL,
                        `formatVersion` INTEGER NOT NULL,
                        `summary` TEXT NOT NULL,
                        `errorMessage` TEXT NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_backup_logs_createdAt` ON `backup_logs` (`createdAt`)")
            }
        }

        fun getInstance(context: Context): AlMamoDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: buildDatabase(context.applicationContext).also { INSTANCE = it }
            }
        }

        private fun buildDatabase(appContext: Context): AlMamoDatabase {
            return Room.databaseBuilder(
                appContext,
                AlMamoDatabase::class.java,
                "almamo_hardware.db"
            )
                .addMigrations(MIGRATION_1_2)
                .addCallback(object : Callback() {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        super.onCreate(db)
                        CoroutineScope(Dispatchers.IO).launch {
                            seedInitialStructure(getInstance(appContext).dao())
                        }
                    }
                })
                .build()
        }

        suspend fun seedInitialStructure(dao: AlMamoDao) {
            val now = System.currentTimeMillis()
            if (dao.getSettings() == null) {
                dao.upsertSettings(
                    StoreSettingsEntity(
                        id = "almamo_main",
                        storeName = "متجر خردوات المامو",
                        ownerName = "أحمد نوار المامو",
                        receiptFooter = "أهلاً وسهلاً بكم في متجر خردوات المامو",
                        createdAt = now,
                        updatedAt = now,
                        syncStatus = "SYNCED"
                    )
                )
            }
            if (dao.getAllCategoriesList().isEmpty()) {
                val defaultCategories = listOf(
                    CategoryEntity("cat_plumbing", "أدوات صحية", "plumbing", 1, now, now, syncStatus = "SYNCED"),
                    CategoryEntity("cat_building", "مواد بناء", "construction", 2, now, now, syncStatus = "SYNCED"),
                    CategoryEntity("cat_electrical", "أدوات كهربائية", "electrical", 3, now, now, syncStatus = "SYNCED"),
                    CategoryEntity("cat_small_hardware", "خردوات صغيرة", "hardware", 4, now, now, syncStatus = "SYNCED")
                )
                dao.upsertCategories(defaultCategories)
            }
        }
    }
}

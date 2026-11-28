package com.example.utils

import android.content.Context
import android.net.Uri
import androidx.room.withTransaction
import com.example.data.local.*
import com.example.data.preferences.AppPreferences
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import java.util.zip.GZIPOutputStream

@Serializable
data class FullBackupPayload(
    val version: Int = 1,
    val exportedAt: Long = System.currentTimeMillis(),
    val settings: StoreSettingsEntity? = null,
    val categories: List<CategoryEntity> = emptyList(),
    val products: List<ProductEntity> = emptyList(),
    val customers: List<CustomerEntity> = emptyList(),
    val suppliers: List<SupplierEntity> = emptyList(),
    val invoices: List<InvoiceEntity> = emptyList(),
    val invoiceItems: List<InvoiceItemEntity> = emptyList(),
    val expenses: List<ExpenseEntity> = emptyList()
)

@Serializable
data class ArchivedInvoicesBundle(
    val archivedAt: Long,
    val invoiceCount: Int,
    val invoices: List<InvoiceEntity>,
    val items: List<InvoiceItemEntity>
)

data class StorageStats(
    val localDbBytes: Long,
    val invoicesPdfBytes: Long,
    val archivesBytes: Long,
    val backupsBytes: Long,
    val invoiceCount: Int,
    val productCount: Int
)

class BackupAndArchiveManager(
    private val context: Context,
    private val database: AlMamoDatabase,
    private val preferences: AppPreferences
) {
    private val dao = database.dao()
    private val json = Json { ignoreUnknownKeys = true; prettyPrint = false }

    suspend fun createLocalBackupFile(): File = withContext(Dispatchers.IO) {
        val dir = context.getExternalFilesDir("backups")?.apply { mkdirs() }
            ?: File(context.filesDir, "backups").apply { mkdirs() }
        val file = File(dir, "almamo_backup_${System.currentTimeMillis()}.json")
        val payload = buildBackupPayload()
        file.writeText(json.encodeToString(payload))
        preferences.recordBackupTime()
        file
    }

    suspend fun exportBackupToUri(uri: Uri): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val payload = buildBackupPayload()
            context.contentResolver.openOutputStream(uri)?.use { out ->
                out.write(json.encodeToString(payload).toByteArray(Charsets.UTF_8))
            } ?: return@withContext Result.failure(IllegalStateException("تعذّر فتح مسار الحفظ"))
            preferences.recordBackupTime()
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun restoreBackupFromUri(uri: Uri): Result<Int> = withContext(Dispatchers.IO) {
        try {
            val text = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                ?: return@withContext Result.failure(IllegalStateException("تعذّر قراءة ملف النسخة الاحتياطية"))
            val payload = json.decodeFromString<FullBackupPayload>(text)
            var restoredCount = 0
            database.withTransaction {
                payload.settings?.let { dao.upsertSettings(it) }
                if (payload.categories.isNotEmpty()) {
                    dao.upsertCategories(payload.categories)
                    restoredCount += payload.categories.size
                }
                if (payload.products.isNotEmpty()) {
                    dao.upsertProducts(payload.products)
                    restoredCount += payload.products.size
                }
                payload.customers.forEach { dao.upsertCustomer(it); restoredCount++ }
                payload.suppliers.forEach { dao.upsertSupplier(it); restoredCount++ }
                payload.invoices.forEach { dao.upsertInvoice(it); restoredCount++ }
                if (payload.invoiceItems.isNotEmpty()) {
                    dao.insertInvoiceItems(payload.invoiceItems)
                }
                payload.expenses.forEach { dao.upsertExpense(it); restoredCount++ }
            }
            Result.success(restoredCount)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun compressAndArchiveOldInvoices(olderThanDays: Int): Pair<Long, Long> = withContext(Dispatchers.IO) {
        val beforeSize = computeStorageStats().localDbBytes
        val cutoff = System.currentTimeMillis() - olderThanDays.toLong() * 24L * 3600L * 1000L
        val oldInvoices = dao.getInvoicesOlderThan(cutoff)
        if (oldInvoices.isNotEmpty()) {
            val ids = oldInvoices.map { it.id }
            val oldItems = ids.flatMap { dao.getInvoiceItemsByInvoiceId(it) }
            val archiveDir = File(context.filesDir, "archives").apply { mkdirs() }
            val archiveFile = File(archiveDir, "archive_${System.currentTimeMillis()}.json.gz")
            val bundle = ArchivedInvoicesBundle(
                archivedAt = System.currentTimeMillis(),
                invoiceCount = oldInvoices.size,
                invoices = oldInvoices,
                items = oldItems
            )
            GZIPOutputStream(FileOutputStream(archiveFile)).use { gzip ->
                gzip.write(json.encodeToString(bundle).toByteArray(Charsets.UTF_8))
            }
            database.withTransaction {
                dao.deleteInvoiceItemsByInvoiceIds(ids)
                dao.deleteInvoicesByIds(ids)
            }
        }
        dao.pruneSyncedQueue(System.currentTimeMillis() - 7L * 24L * 3600L * 1000L)
        val afterSize = computeStorageStats().localDbBytes
        beforeSize to afterSize
    }

    suspend fun importProductsFromCsvUri(uri: Uri, actorUid: String): Result<Int> = withContext(Dispatchers.IO) {
        try {
            val lines = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readLines() }
                ?: return@withContext Result.failure(IllegalStateException("تعذّر قراءة ملف CSV"))
            val categories = dao.getAllCategoriesList()
            val defaultCategoryId = categories.firstOrNull()?.id ?: "cat_small_hardware"
            var imported = 0
            val now = System.currentTimeMillis()
            val toInsert = mutableListOf<ProductEntity>()
            for ((index, rawLine) in lines.withIndex()) {
                val line = rawLine.trim()
                if (line.isEmpty() || (index == 0 && (line.contains("name", true) || line.contains("الاسم")))) continue
                val cols = line.split(",", ";")
                if (cols.isEmpty()) continue
                val name = cols.getOrNull(0)?.trim().orEmpty()
                if (name.isBlank()) continue
                val catName = cols.getOrNull(1)?.trim().orEmpty()
                val categoryId = categories.firstOrNull { it.name == catName }?.id ?: defaultCategoryId
                val unit = cols.getOrNull(2)?.trim()?.ifBlank { "قطعة" } ?: "قطعة"
                val purchasePrice = cols.getOrNull(3)?.trim()?.toDoubleOrNull() ?: 0.0
                val retailPrice = cols.getOrNull(4)?.trim()?.toDoubleOrNull() ?: purchasePrice
                val quantity = cols.getOrNull(5)?.trim()?.toDoubleOrNull() ?: 0.0
                val barcode = cols.getOrNull(6)?.trim().orEmpty()
                toInsert += ProductEntity(
                    id = UUID.randomUUID().toString(),
                    name = name,
                    categoryId = categoryId,
                    unit = unit,
                    purchasePrice = purchasePrice,
                    purchaseCurrency = "USD",
                    weightedAvgCostUsd = purchasePrice,
                    retailPrice = retailPrice,
                    wholesalePrice = retailPrice,
                    saleCurrency = "USD",
                    quantity = quantity,
                    barcode = barcode,
                    createdAt = now,
                    updatedAt = now,
                    createdBy = actorUid,
                    syncStatus = "PENDING"
                )
                imported++
            }
            if (toInsert.isNotEmpty()) {
                database.withTransaction {
                    dao.upsertProducts(toInsert)
                    for (p in toInsert) {
                        dao.enqueueSync(
                            SyncQueueEntity(
                                id = "products_${p.id}",
                                entityType = "products",
                                entityId = p.id,
                                action = "UPSERT",
                                operationId = UUID.randomUUID().toString(),
                                createdAt = now,
                                updatedAt = now,
                                createdBy = actorUid
                            )
                        )
                    }
                }
            }
            Result.success(imported)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun exportReportCsv(fileName: String, header: String, rows: List<String>): File = withContext(Dispatchers.IO) {
        val dir = File(context.filesDir, "exports").apply { mkdirs() }
        val file = File(dir, fileName)
        val content = buildString {
            append("\uFEFF") // UTF-8 BOM for Excel Arabic support
            appendLine(header)
            rows.forEach { appendLine(it) }
        }
        file.writeText(content, Charsets.UTF_8)
        file
    }

    suspend fun computeStorageStats(): StorageStats = withContext(Dispatchers.IO) {
        val dbFile = context.getDatabasePath("almamo_hardware.db")
        val dbBytes = if (dbFile.exists()) dbFile.length() else 0L
        val pdfBytes = folderSize(File(context.filesDir, "invoices"))
        val archiveBytes = folderSize(File(context.filesDir, "archives"))
        val backupDir = context.getExternalFilesDir("backups") ?: File(context.filesDir, "backups")
        val backupBytes = folderSize(backupDir)
        StorageStats(
            localDbBytes = dbBytes,
            invoicesPdfBytes = pdfBytes,
            archivesBytes = archiveBytes,
            backupsBytes = backupBytes,
            invoiceCount = dao.getAllInvoicesList().size,
            productCount = dao.getAllProductsList().size
        )
    }

    private fun folderSize(dir: File): Long {
        if (!dir.exists()) return 0L
        return dir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
    }

    private suspend fun buildBackupPayload(): FullBackupPayload {
        return FullBackupPayload(
            settings = dao.getSettings(),
            categories = dao.getAllCategoriesList(),
            products = dao.getAllProductsList(),
            customers = dao.getAllCustomersList(),
            suppliers = dao.getAllSuppliersList(),
            invoices = dao.getAllInvoicesList(),
            invoiceItems = dao.getAllInvoiceItemsList(),
            expenses = dao.getAllExpensesList()
        )
    }
}

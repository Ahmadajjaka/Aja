package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface AlMamoDao {

    // Settings
    @Query("SELECT * FROM settings WHERE id = 'almamo_main' LIMIT 1")
    fun observeSettings(): Flow<StoreSettingsEntity?>

    @Query("SELECT * FROM settings WHERE id = 'almamo_main' LIMIT 1")
    suspend fun getSettings(): StoreSettingsEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSettings(settings: StoreSettingsEntity)

    // Members
    @Query("SELECT * FROM users WHERE deleted = 0 ORDER BY role ASC, displayName ASC")
    fun observeMembers(): Flow<List<StoreMemberEntity>>

    @Query("SELECT * FROM users WHERE id = :uid LIMIT 1")
    fun observeMember(uid: String): Flow<StoreMemberEntity?>

    @Query("SELECT * FROM users WHERE id = :uid LIMIT 1")
    suspend fun getMember(uid: String): StoreMemberEntity?

    @Query("SELECT * FROM users WHERE deleted = 0")
    suspend fun getAllMembersList(): List<StoreMemberEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMember(member: StoreMemberEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMembers(members: List<StoreMemberEntity>)

    // Categories
    @Query("SELECT * FROM categories WHERE deleted = 0 ORDER BY sortOrder ASC, name ASC")
    fun observeCategories(): Flow<List<CategoryEntity>>

    @Query("SELECT * FROM categories WHERE deleted = 0 ORDER BY sortOrder ASC, name ASC")
    suspend fun getAllCategoriesList(): List<CategoryEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCategory(category: CategoryEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCategories(categories: List<CategoryEntity>)

    // Products
    @Query("SELECT * FROM products WHERE deleted = 0 ORDER BY name ASC")
    fun observeProducts(): Flow<List<ProductEntity>>

    @Query("SELECT * FROM products WHERE deleted = 0")
    suspend fun getAllProductsList(): List<ProductEntity>

    @Query("SELECT * FROM products WHERE id = :id LIMIT 1")
    suspend fun getProductById(id: String): ProductEntity?

    @Query("SELECT * FROM products WHERE (barcode = :code OR sku = :code) AND deleted = 0 LIMIT 1")
    suspend fun getProductByBarcodeOrSku(code: String): ProductEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertProduct(product: ProductEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertProducts(products: List<ProductEntity>)

    // Stock Movements
    @Query("SELECT * FROM stock_movements WHERE productId = :productId AND deleted = 0 ORDER BY createdAt DESC LIMIT 100")
    fun observeMovementsForProduct(productId: String): Flow<List<StockMovementEntity>>

    @Query("SELECT * FROM stock_movements WHERE deleted = 0 ORDER BY createdAt DESC LIMIT 200")
    fun observeAllMovements(): Flow<List<StockMovementEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertStockMovement(movement: StockMovementEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertStockMovements(movements: List<StockMovementEntity>)

    // Exchange Rates
    @Query("SELECT * FROM exchange_rates WHERE deleted = 0 ORDER BY rateDate DESC, createdAt DESC")
    fun observeExchangeRates(): Flow<List<ExchangeRateEntity>>

    @Query("SELECT * FROM exchange_rates WHERE deleted = 0 ORDER BY rateDate DESC, createdAt DESC LIMIT 1")
    fun observeLatestExchangeRate(): Flow<ExchangeRateEntity?>

    @Query("SELECT * FROM exchange_rates WHERE deleted = 0 ORDER BY rateDate DESC, createdAt DESC LIMIT 1")
    suspend fun getLatestExchangeRate(): ExchangeRateEntity?

    @Query("SELECT * FROM exchange_rates WHERE rateDate = :dateKey AND deleted = 0 LIMIT 1")
    suspend fun getExchangeRateForDate(dateKey: String): ExchangeRateEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertExchangeRate(rate: ExchangeRateEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertExchangeRates(rates: List<ExchangeRateEntity>)

    // Customers
    @Query("SELECT * FROM customers WHERE deleted = 0 ORDER BY name ASC")
    fun observeCustomers(): Flow<List<CustomerEntity>>

    @Query("SELECT * FROM customers WHERE id = :id LIMIT 1")
    suspend fun getCustomerById(id: String): CustomerEntity?

    @Query("SELECT * FROM customers WHERE deleted = 0")
    suspend fun getAllCustomersList(): List<CustomerEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCustomer(customer: CustomerEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCustomers(customers: List<CustomerEntity>)

    // Suppliers
    @Query("SELECT * FROM suppliers WHERE deleted = 0 ORDER BY name ASC")
    fun observeSuppliers(): Flow<List<SupplierEntity>>

    @Query("SELECT * FROM suppliers WHERE id = :id LIMIT 1")
    suspend fun getSupplierById(id: String): SupplierEntity?

    @Query("SELECT * FROM suppliers WHERE deleted = 0")
    suspend fun getAllSuppliersList(): List<SupplierEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSupplier(supplier: SupplierEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSuppliers(suppliers: List<SupplierEntity>)

    // Invoices & Items
    @Query("SELECT * FROM invoices WHERE deleted = 0 ORDER BY createdAt DESC")
    fun observeInvoices(): Flow<List<InvoiceEntity>>

    @Query("SELECT * FROM invoices WHERE id = :id LIMIT 1")
    suspend fun getInvoiceById(id: String): InvoiceEntity?

    @Query("SELECT * FROM invoices WHERE createdAt < :olderThanMillis AND deleted = 0")
    suspend fun getInvoicesOlderThan(olderThanMillis: Long): List<InvoiceEntity>

    @Query("SELECT * FROM invoices WHERE deleted = 0")
    suspend fun getAllInvoicesList(): List<InvoiceEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertInvoice(invoice: InvoiceEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertInvoices(invoices: List<InvoiceEntity>)

    @Query("SELECT * FROM invoice_items WHERE invoiceId = :invoiceId AND deleted = 0")
    fun observeInvoiceItems(invoiceId: String): Flow<List<InvoiceItemEntity>>

    @Query("SELECT * FROM invoice_items WHERE invoiceId = :invoiceId AND deleted = 0")
    suspend fun getInvoiceItemsByInvoiceId(invoiceId: String): List<InvoiceItemEntity>

    @Query("SELECT * FROM invoice_items WHERE deleted = 0")
    fun observeAllInvoiceItems(): Flow<List<InvoiceItemEntity>>

    @Query("SELECT * FROM invoice_items WHERE deleted = 0")
    suspend fun getAllInvoiceItemsList(): List<InvoiceItemEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertInvoiceItems(items: List<InvoiceItemEntity>)

    @Query("DELETE FROM invoice_items WHERE invoiceId IN (:invoiceIds)")
    suspend fun deleteInvoiceItemsByInvoiceIds(invoiceIds: List<String>)

    @Query("DELETE FROM invoices WHERE id IN (:invoiceIds)")
    suspend fun deleteInvoicesByIds(invoiceIds: List<String>)

    // Payments & Debts
    @Query("SELECT * FROM payments WHERE deleted = 0 ORDER BY createdAt DESC")
    fun observePayments(): Flow<List<PaymentEntity>>

    @Query("SELECT * FROM payments WHERE partyId = :partyId AND deleted = 0 ORDER BY createdAt DESC")
    fun observePaymentsForParty(partyId: String): Flow<List<PaymentEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPayment(payment: PaymentEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPayments(payments: List<PaymentEntity>)

    @Query("SELECT * FROM debts WHERE deleted = 0 ORDER BY settled ASC, dueDate ASC, createdAt DESC")
    fun observeDebts(): Flow<List<DebtEntity>>

    @Query("SELECT * FROM debts WHERE invoiceId = :invoiceId AND deleted = 0 LIMIT 1")
    suspend fun getDebtByInvoiceId(invoiceId: String): DebtEntity?

    @Query("SELECT * FROM debts WHERE partyId = :partyId AND settled = 0 AND deleted = 0 ORDER BY createdAt ASC")
    suspend fun getOpenDebtsForParty(partyId: String): List<DebtEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertDebt(debt: DebtEntity)

    // Expenses
    @Query("SELECT * FROM expenses WHERE deleted = 0 ORDER BY expenseDate DESC, createdAt DESC")
    fun observeExpenses(): Flow<List<ExpenseEntity>>

    @Query("SELECT * FROM expenses WHERE id = :id LIMIT 1")
    suspend fun getExpenseById(id: String): ExpenseEntity?

    @Query("SELECT * FROM expenses WHERE deleted = 0")
    suspend fun getAllExpensesList(): List<ExpenseEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertExpense(expense: ExpenseEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertExpenses(expenses: List<ExpenseEntity>)

    // Daily & Monthly Summaries
    @Query("SELECT * FROM daily_summary ORDER BY dateKey DESC LIMIT 90")
    fun observeDailySummaries(): Flow<List<DailySummaryEntity>>

    @Query("SELECT * FROM daily_summary WHERE dateKey = :dateKey LIMIT 1")
    suspend fun getDailySummary(dateKey: String): DailySummaryEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertDailySummary(summary: DailySummaryEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertDailySummaries(summaries: List<DailySummaryEntity>)

    @Query("SELECT * FROM monthly_summary ORDER BY monthKey DESC LIMIT 24")
    fun observeMonthlySummaries(): Flow<List<MonthlySummaryEntity>>

    @Query("SELECT * FROM monthly_summary WHERE monthKey = :monthKey LIMIT 1")
    suspend fun getMonthlySummary(monthKey: String): MonthlySummaryEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMonthlySummary(summary: MonthlySummaryEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMonthlySummaries(summaries: List<MonthlySummaryEntity>)

    @Query("SELECT * FROM invoice_items WHERE id = :id LIMIT 1")
    suspend fun getInvoiceItemById(id: String): InvoiceItemEntity?

    @Query("SELECT * FROM stock_movements WHERE id = :id LIMIT 1")
    suspend fun getStockMovementById(id: String): StockMovementEntity?

    @Query("SELECT * FROM payments WHERE id = :id LIMIT 1")
    suspend fun getPaymentById(id: String): PaymentEntity?

    @Query("SELECT * FROM audit_log WHERE id = :id LIMIT 1")
    suspend fun getAuditLogById(id: String): AuditLogEntity?

    // Audit Log
    @Query("SELECT * FROM audit_log ORDER BY createdAt DESC LIMIT 250")
    fun observeAuditLogs(): Flow<List<AuditLogEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAuditLog(log: AuditLogEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAuditLogs(logs: List<AuditLogEntity>)

    // Sync Queue
    @Query("SELECT * FROM sync_queue WHERE syncStatus != 'SYNCED' ORDER BY createdAt ASC LIMIT 100")
    suspend fun getPendingSyncQueue(): List<SyncQueueEntity>

    @Query("SELECT entityId FROM sync_queue WHERE entityType = :entityType AND syncStatus != 'SYNCED'")
    suspend fun getPendingEntityIds(entityType: String): List<String>

    @Query("SELECT COUNT(*) FROM sync_queue WHERE syncStatus != 'SYNCED'")
    fun observePendingSyncCount(): Flow<Int>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun enqueueSync(item: SyncQueueEntity)

    @Update
    suspend fun updateSyncItem(item: SyncQueueEntity)

    @Query("DELETE FROM sync_queue WHERE syncStatus = 'SYNCED' AND updatedAt < :olderThanMillis")
    suspend fun pruneSyncedQueue(olderThanMillis: Long)

    // Complete Snapshot Exports for Encrypted Google Drive Backup
    @Query("SELECT * FROM stock_movements WHERE deleted = 0")
    suspend fun getAllStockMovementsList(): List<StockMovementEntity>

    @Query("SELECT * FROM exchange_rates WHERE deleted = 0")
    suspend fun getAllExchangeRatesList(): List<ExchangeRateEntity>

    @Query("SELECT * FROM payments WHERE deleted = 0")
    suspend fun getAllPaymentsList(): List<PaymentEntity>

    @Query("SELECT * FROM debts WHERE deleted = 0")
    suspend fun getAllDebtsList(): List<DebtEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertDebts(debts: List<DebtEntity>)

    @Query("SELECT * FROM daily_summary WHERE deleted = 0")
    suspend fun getAllDailySummariesList(): List<DailySummaryEntity>

    @Query("SELECT * FROM monthly_summary WHERE deleted = 0")
    suspend fun getAllMonthlySummariesList(): List<MonthlySummaryEntity>

    @Query("SELECT * FROM audit_log WHERE deleted = 0 ORDER BY createdAt DESC LIMIT 500")
    suspend fun getAllAuditLogsList(): List<AuditLogEntity>

    // Backup Operation Logs
    @Query("SELECT * FROM backup_logs ORDER BY createdAt DESC LIMIT 100")
    fun observeBackupLogs(): Flow<List<BackupOperationLogEntity>>

    @Query("SELECT * FROM backup_logs ORDER BY createdAt DESC LIMIT 100")
    suspend fun getAllBackupLogsList(): List<BackupOperationLogEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertBackupLog(log: BackupOperationLogEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertBackupLogs(logs: List<BackupOperationLogEntity>)

    // Atomic Restore Cleanup (only invoked inside Room withTransaction)
    @Query("DELETE FROM categories")
    suspend fun clearCategories()

    @Query("DELETE FROM products")
    suspend fun clearProducts()

    @Query("DELETE FROM stock_movements")
    suspend fun clearStockMovements()

    @Query("DELETE FROM exchange_rates")
    suspend fun clearExchangeRates()

    @Query("DELETE FROM customers")
    suspend fun clearCustomers()

    @Query("DELETE FROM suppliers")
    suspend fun clearSuppliers()

    @Query("DELETE FROM invoices")
    suspend fun clearInvoices()

    @Query("DELETE FROM invoice_items")
    suspend fun clearInvoiceItems()

    @Query("DELETE FROM payments")
    suspend fun clearPayments()

    @Query("DELETE FROM debts")
    suspend fun clearDebts()

    @Query("DELETE FROM expenses")
    suspend fun clearExpenses()

    @Query("DELETE FROM daily_summary")
    suspend fun clearDailySummaries()

    @Query("DELETE FROM monthly_summary")
    suspend fun clearMonthlySummaries()

    @Query("DELETE FROM audit_log")
    suspend fun clearAuditLogs()

    @Query("DELETE FROM sync_queue")
    suspend fun clearSyncQueue()
}

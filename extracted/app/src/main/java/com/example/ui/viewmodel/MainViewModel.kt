package com.example.ui.viewmodel

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.backup.BackupScheduler
import com.example.backup.BackupStage
import com.example.backup.BackupVaultConfig
import com.example.backup.DriveAuthOutcome
import com.example.backup.DriveBackupFile
import com.example.backup.DriveConsentRequiredException
import com.example.backup.GoogleDriveBackupRepository
import com.example.backup.RestorePreview
import com.example.data.local.*
import com.example.data.preferences.AppPreferences
import com.example.data.preferences.PrinterConfig
import com.example.data.remote.FirestoreSyncRepository
import com.example.data.remote.MembershipResolution
import com.example.data.repository.AuthRepository
import com.example.data.repository.CartLineDraft
import com.example.data.repository.StoreRepository
import com.example.domain.model.*
import com.example.utils.BackupAndArchiveManager
import com.example.utils.EscPosPrinterManager
import com.example.utils.PdfInvoiceGenerator
import com.example.utils.StorageStats
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.io.File

private data class PrefsTail(
    val biometricEnabled: Boolean,
    val lastBackupAt: Long,
    val lastSyncAt: Long,
    val themePalette: AppThemePalette
)

data class StoreDataState(
    val settings: StoreSettingsEntity = StoreSettingsEntity(),
    val categories: List<CategoryEntity> = emptyList(),
    val products: List<ProductEntity> = emptyList(),
    val exchangeRates: List<ExchangeRateEntity> = emptyList(),
    val customers: List<CustomerEntity> = emptyList(),
    val suppliers: List<SupplierEntity> = emptyList(),
    val invoices: List<InvoiceEntity> = emptyList(),
    val allInvoiceItems: List<InvoiceItemEntity> = emptyList(),
    val movements: List<StockMovementEntity> = emptyList(),
    val payments: List<PaymentEntity> = emptyList(),
    val debts: List<DebtEntity> = emptyList(),
    val expenses: List<ExpenseEntity> = emptyList(),
    val dailySummaries: List<DailySummaryEntity> = emptyList(),
    val monthlySummaries: List<MonthlySummaryEntity> = emptyList(),
    val auditLogs: List<AuditLogEntity> = emptyList(),
    val members: List<StoreMemberEntity> = emptyList(),
    val pendingSyncCount: Int = 0,
    val themeMode: ThemeMode = ThemeMode.LIGHT,
    val themePalette: AppThemePalette = AppThemePalette.DAYLIGHT_SLATE,
    val printerConfig: PrinterConfig = PrinterConfig(),
    val hasPinLock: Boolean = false,
    val biometricEnabled: Boolean = false,
    val lastBackupAt: Long = 0L,
    val lastSyncAt: Long = 0L
)

class MainViewModel(
    private val appContext: Context,
    private val currentUserId: String,
    private val storeRepository: StoreRepository,
    private val syncRepository: FirestoreSyncRepository,
    private val authRepository: AuthRepository,
    private val preferences: AppPreferences,
    val pdfGenerator: PdfInvoiceGenerator,
    val escPosPrinter: EscPosPrinterManager,
    val backupManager: BackupAndArchiveManager,
    private val driveBackupRepository: GoogleDriveBackupRepository
) : ViewModel() {

    private val _membership = MutableStateFlow<MembershipResolution>(MembershipResolution.Loading)
    val membership: StateFlow<MembershipResolution> = _membership.asStateFlow()

    private val _isLocked = MutableStateFlow(false)
    val isLocked: StateFlow<Boolean> = _isLocked.asStateFlow()

    private val _snackbarMessage = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val snackbarMessage: SharedFlow<String> = _snackbarMessage.asSharedFlow()

    private val _storageStats = MutableStateFlow<StorageStats?>(null)
    val storageStats: StateFlow<StorageStats?> = _storageStats.asStateFlow()

    private val _isSyncing = MutableStateFlow(false)
    val isSyncing: StateFlow<Boolean> = _isSyncing.asStateFlow()

    private val _isJoiningInvite = MutableStateFlow(false)
    val isJoiningInvite: StateFlow<Boolean> = _isJoiningInvite.asStateFlow()

    private val _inviteJoinError = MutableStateFlow<String?>(null)
    val inviteJoinError: StateFlow<String?> = _inviteJoinError.asStateFlow()

    // Google Drive Encrypted Cloud Backup states (Admin-only)
    val backupVaultConfig: StateFlow<BackupVaultConfig> = driveBackupRepository.vaultConfig
    val backupStage: StateFlow<BackupStage> = driveBackupRepository.stage
    val backupLogs: StateFlow<List<BackupOperationLogEntity>> = driveBackupRepository.observeBackupLogs()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    private val _remoteDriveBackups = MutableStateFlow<List<DriveBackupFile>>(emptyList())
    val remoteDriveBackups: StateFlow<List<DriveBackupFile>> = _remoteDriveBackups.asStateFlow()

    private val _isLoadingRemoteBackups = MutableStateFlow(false)
    val isLoadingRemoteBackups: StateFlow<Boolean> = _isLoadingRemoteBackups.asStateFlow()

    private val _restorePreview = MutableStateFlow<RestorePreview?>(null)
    val restorePreview: StateFlow<RestorePreview?> = _restorePreview.asStateFlow()

    private val _pendingDriveConsent = MutableStateFlow<Pair<String, PendingIntent>?>(null)
    val pendingDriveConsent: StateFlow<Pair<String, PendingIntent>?> = _pendingDriveConsent.asStateFlow()

    private var realtimeSyncJob: Job? = null
    private var activeRealtimeUid: String? = null
    private var activeRealtimeRole: String? = null
    private var activeRealtimeReports: Boolean = false

    // Quick POS Cart state
    private val _cartLines = MutableStateFlow<List<CartLineDraft>>(emptyList())
    val cartLines: StateFlow<List<CartLineDraft>> = _cartLines.asStateFlow()

    // Core store streams combined into StoreDataState
    private val corePart1 = combine(
        storeRepository.observeSettings().map { it ?: StoreSettingsEntity() },
        storeRepository.observeCategories(),
        storeRepository.observeProducts(),
        storeRepository.observeExchangeRates(),
        storeRepository.observeCustomers()
    ) { settings, cats, prods, rates, custs ->
        arrayOf(settings, cats, prods, rates, custs)
    }

    private val corePart2 = combine(
        storeRepository.observeSuppliers(),
        storeRepository.observeInvoices(),
        storeRepository.observeAllInvoiceItems(),
        storeRepository.observeAllMovements(),
        storeRepository.observePayments()
    ) { sups, invs, items, movs, pays ->
        arrayOf(sups, invs, items, movs, pays)
    }

    private val corePart3 = combine(
        storeRepository.observeDebts(),
        storeRepository.observeExpenses(),
        storeRepository.observeDailySummaries(),
        storeRepository.observeMonthlySummaries(),
        storeRepository.observeAuditLogs()
    ) { debts, exps, daily, monthly, logs ->
        arrayOf(debts, exps, daily, monthly, logs)
    }

    private val corePart4 = combine(
        storeRepository.observeMembers(),
        storeRepository.observePendingSyncCount(),
        preferences.themeMode,
        preferences.printerConfig,
        preferences.hasPinLock
    ) { members, syncCount, theme, printer, hasPin ->
        arrayOf(members, syncCount, theme, printer, hasPin)
    }

    private val corePart5 = combine(
        preferences.biometricEnabled,
        preferences.lastBackupAt,
        preferences.lastSyncAt,
        preferences.themePalette
    ) { bio, backupAt, syncAt, palette ->
        PrefsTail(bio, backupAt, syncAt, palette)
    }

    @Suppress("UNCHECKED_CAST")
    val storeState: StateFlow<StoreDataState> = combine(
        corePart1, corePart2, corePart3, corePart4, corePart5
    ) { p1, p2, p3, p4, p5 ->
        StoreDataState(
            settings = p1[0] as StoreSettingsEntity,
            categories = p1[1] as List<CategoryEntity>,
            products = p1[2] as List<ProductEntity>,
            exchangeRates = p1[3] as List<ExchangeRateEntity>,
            customers = p1[4] as List<CustomerEntity>,
            suppliers = p2[0] as List<SupplierEntity>,
            invoices = p2[1] as List<InvoiceEntity>,
            allInvoiceItems = p2[2] as List<InvoiceItemEntity>,
            movements = p2[3] as List<StockMovementEntity>,
            payments = p2[4] as List<PaymentEntity>,
            debts = p3[0] as List<DebtEntity>,
            expenses = p3[1] as List<ExpenseEntity>,
            dailySummaries = p3[2] as List<DailySummaryEntity>,
            monthlySummaries = p3[3] as List<MonthlySummaryEntity>,
            auditLogs = p3[4] as List<AuditLogEntity>,
            members = p4[0] as List<StoreMemberEntity>,
            pendingSyncCount = p4[1] as Int,
            themeMode = p4[2] as ThemeMode,
            themePalette = p5.themePalette,
            printerConfig = p4[3] as PrinterConfig,
            hasPinLock = p4[4] as Boolean,
            biometricEnabled = p5.biometricEnabled,
            lastBackupAt = p5.lastBackupAt,
            lastSyncAt = p5.lastSyncAt
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = StoreDataState()
    )

    val dashboardMetrics: StateFlow<DashboardMetrics> = storeState
        .map { state ->
            AnalyticsCalculator.computeDashboardMetrics(
                dailySummaries = state.dailySummaries,
                monthlySummaries = state.monthlySummaries,
                customers = state.customers,
                suppliers = state.suppliers,
                exchangeRates = state.exchangeRates,
                invoices = state.invoices,
                invoiceItems = state.allInvoiceItems,
                expenses = state.expenses
            )
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), DashboardMetrics())

    init {
        resolveSession()
        viewModelScope.launch {
            if (preferences.hasPinLock.first()) {
                _isLocked.value = true
            }
        }
        refreshStorageStats()
    }

    private fun stopRealtimeSync() {
        realtimeSyncJob?.cancel()
        realtimeSyncJob = null
        activeRealtimeUid = null
        activeRealtimeRole = null
        activeRealtimeReports = false
    }

    private fun startOrRestartRealtimeSync(member: StoreMemberEntity) {
        val isAdmin = member.role == "admin"
        val canViewReports = isAdmin || member.canViewReports
        if (realtimeSyncJob?.isActive == true &&
            activeRealtimeUid == member.id &&
            activeRealtimeRole == member.role &&
            activeRealtimeReports == canViewReports
        ) {
            return
        }
        realtimeSyncJob?.cancel()
        activeRealtimeUid = member.id
        activeRealtimeRole = member.role
        activeRealtimeReports = canViewReports

        realtimeSyncJob = syncRepository.startRealtimeSync(
            scope = viewModelScope,
            uid = member.id,
            isAdmin = isAdmin,
            canViewReports = canViewReports
        ) { updatedRes ->
            _membership.value = updatedRes
            when (updatedRes) {
                is MembershipResolution.Active -> startOrRestartRealtimeSync(updatedRes.member)
                is MembershipResolution.Suspended -> stopRealtimeSync()
                else -> Unit
            }
        }
    }

    fun clearInviteJoinError() {
        _inviteJoinError.value = null
    }

    fun resolveSession() {
        val user = authRepository.currentUser ?: return
        viewModelScope.launch(Dispatchers.IO) {
            _membership.value = MembershipResolution.Loading
            val res = authRepository.resolveMembership(user)
            _membership.value = res
            if (res is MembershipResolution.Active) {
                startOrRestartRealtimeSync(res.member)
                syncNow(silent = true)
            } else {
                stopRealtimeSync()
            }
        }
    }

    fun joinWithInviteCode(code: String) {
        viewModelScope.launch {
            _isJoiningInvite.value = true
            _inviteJoinError.value = null
            val result = authRepository.joinWithInviteCode(code)
            _isJoiningInvite.value = false
            result.onSuccess { member ->
                _membership.value = MembershipResolution.Active(member)
                _snackbarMessage.tryEmit("تم الانضمام للمتجر بنجاح كـ عامل مبيعات")
                startOrRestartRealtimeSync(member)
                syncNow(silent = true)
            }.onFailure { err ->
                val msg = err.localizedMessage ?: "تعذّر الانضمام بالكود"
                _inviteJoinError.value = msg
                _snackbarMessage.tryEmit(msg)
            }
        }
    }

    fun unlockWithPin(pin: String, onResult: (Boolean) -> Unit) {
        viewModelScope.launch {
            val ok = preferences.verifyPin(pin)
            if (ok) _isLocked.value = false
            onResult(ok)
        }
    }

    fun unlockViaBiometric() {
        _isLocked.value = false
    }

    fun setPinLock(pin: String?) {
        viewModelScope.launch {
            preferences.setPin(pin)
            _snackbarMessage.tryEmit(if (pin.isNullOrBlank()) "تم إلغاء قفل الرمز" else "تم تفعيل قفل التطبيق")
        }
    }

    fun setBiometricEnabled(enabled: Boolean) {
        viewModelScope.launch { preferences.setBiometricEnabled(enabled) }
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { preferences.setThemeMode(mode) }
    }

    fun setThemePalette(palette: AppThemePalette) {
        viewModelScope.launch { preferences.setThemePalette(palette) }
    }

    private fun currentMemberOrFallback(): StoreMemberEntity? {
        return (membership.value as? MembershipResolution.Active)?.member
    }

    private fun actorName(): String =
        currentMemberOrFallback()?.displayName
            ?: authRepository.currentUser?.displayName
            ?: "المستخدم"

    fun syncNow(silent: Boolean = false) {
        viewModelScope.launch(Dispatchers.IO) {
            _isSyncing.value = true
            val res = syncRepository.syncPendingQueueAndPull()
            _isSyncing.value = false
            if (!silent) {
                res.onSuccess { count ->
                    _snackbarMessage.tryEmit("تمت المزامنة السحابية ($count عملية)")
                }.onFailure {
                    _snackbarMessage.tryEmit("تعذّرت المزامنة حالياً، سيتم الحفظ محلياً")
                }
            }
        }
    }

    fun saveExchangeRate(rate: Double, note: String = "") {
        viewModelScope.launch {
            runCatching {
                storeRepository.saveExchangeRate(rate, note, currentUserId, actorName())
            }.onSuccess {
                _snackbarMessage.tryEmit("تم تحديث سعر الصرف اليومي")
                syncNow(silent = true)
            }.onFailure {
                _snackbarMessage.tryEmit(it.localizedMessage ?: "خطأ في حفظ سعر الصرف")
            }
        }
    }

    fun saveCategory(name: String, iconKey: String = "hardware") {
        viewModelScope.launch {
            runCatching {
                storeRepository.saveCategory(name, iconKey, currentUserId, actorName())
            }.onSuccess {
                _snackbarMessage.tryEmit("تمت إضافة الفئة")
                syncNow(silent = true)
            }.onFailure {
                _snackbarMessage.tryEmit(it.localizedMessage ?: "تعذّرت إضافة الفئة")
            }
        }
    }

    fun saveProduct(product: ProductEntity, isNew: Boolean) {
        viewModelScope.launch {
            runCatching {
                storeRepository.saveProduct(product, currentUserId, actorName(), isNew)
            }.onSuccess {
                _snackbarMessage.tryEmit(if (isNew) "تمت إضافة الصنف" else "تم تحديث الصنف")
                syncNow(silent = true)
            }.onFailure {
                _snackbarMessage.tryEmit(it.localizedMessage ?: "تعذّر حفظ الصنف")
            }
        }
    }

    fun bulkReprice(categoryId: String?, percentDelta: Double) {
        viewModelScope.launch {
            val count = storeRepository.bulkRepriceProducts(categoryId, percentDelta, currentUserId, actorName())
            _snackbarMessage.tryEmit("تم إعادة تسعير $count صنف")
            syncNow(silent = true)
        }
    }

    fun recordStocktake(productId: String, actualQty: Double, note: String) {
        viewModelScope.launch {
            storeRepository.recordStocktake(productId, actualQty, note, currentUserId, actorName())
            _snackbarMessage.tryEmit("تم تسجيل نتيجة الجرد")
            syncNow(silent = true)
        }
    }

    // Cart Management
    fun addToCart(product: ProductEntity, useWholesale: Boolean = false) {
        val current = _cartLines.value.toMutableList()
        val idx = current.indexOfFirst { it.product.id == product.id && it.useWholesaleUnit == useWholesale }
        if (idx >= 0) {
            current[idx] = current[idx].copy(quantity = current[idx].quantity + 1.0)
        } else {
            current.add(CartLineDraft(product = product, quantity = 1.0, useWholesaleUnit = useWholesale))
        }
        _cartLines.value = current
    }

    fun addProductByBarcode(barcode: String): Boolean {
        val clean = barcode.trim()
        val prod = storeState.value.products.firstOrNull {
            it.barcode.equals(clean, ignoreCase = true) || it.sku.equals(clean, ignoreCase = true)
        }
        return if (prod != null) {
            addToCart(prod)
            true
        } else {
            _snackbarMessage.tryEmit("لم يتم العثور على صنف بالباركود: $clean")
            false
        }
    }

    fun updateCartLine(
        productId: String,
        useWholesale: Boolean,
        quantity: Double,
        customUnitPriceUsd: Double? = null,
        discountUsd: Double = 0.0
    ) {
        val current = _cartLines.value.toMutableList()
        val idx = current.indexOfFirst { it.product.id == productId && it.useWholesaleUnit == useWholesale }
        if (idx >= 0) {
            if (quantity <= 0.0) {
                current.removeAt(idx)
            } else {
                current[idx] = current[idx].copy(
                    quantity = quantity,
                    customUnitPriceUsd = customUnitPriceUsd,
                    discountUsd = discountUsd
                )
            }
            _cartLines.value = current
        }
    }

    fun clearCart() {
        _cartLines.value = emptyList()
    }

    fun checkoutInvoice(
        invoiceType: InvoiceType,
        lines: List<CartLineDraft>,
        partyId: String?,
        partyName: String,
        paymentMethod: PaymentMethod,
        invoiceCurrency: CurrencyCode,
        discountInCurrency: Double,
        paidInCurrency: Double,
        dueDate: String,
        notes: String,
        shouldPrintAfter: Boolean = false,
        onInvoiceCreated: (InvoiceEntity) -> Unit = {}
    ) {
        viewModelScope.launch {
            val member = currentMemberOrFallback()
            val rate = dashboardMetrics.value.latestRateSypPerUsd
            runCatching {
                storeRepository.createInvoice(
                    invoiceType = invoiceType,
                    lines = lines,
                    partyId = partyId,
                    partyName = partyName,
                    paymentMethod = paymentMethod,
                    invoiceCurrency = invoiceCurrency,
                    exchangeRateSnapshot = rate,
                    invoiceDiscountInCurrency = discountInCurrency,
                    paidAmountInCurrency = paidInCurrency,
                    dueDate = dueDate,
                    notes = notes,
                    devicePrefix = member?.devicePrefix ?: "A",
                    actorUid = currentUserId,
                    actorName = actorName()
                )
            }.onSuccess { invoice ->
                if (invoiceType == InvoiceType.SALE) clearCart()
                _snackbarMessage.tryEmit("تم حفظ الفاتورة #${invoice.invoiceNumber}")
                onInvoiceCreated(invoice)
                if (shouldPrintAfter) {
                    printInvoiceAuto(invoice)
                }
                scheduleDebouncedDriveBackupIfAdmin()
                syncNow(silent = true)
            }.onFailure { err ->
                _snackbarMessage.tryEmit(err.localizedMessage ?: "تعذّر حفظ الفاتورة")
            }
        }
    }

    fun cancelInvoice(invoiceId: String) {
        viewModelScope.launch {
            storeRepository.cancelInvoice(invoiceId, currentUserId, actorName())
            _snackbarMessage.tryEmit("تم إلغاء الفاتورة وإرجاع المخزون")
            syncNow(silent = true)
        }
    }

    fun printInvoiceAuto(invoice: InvoiceEntity) {
        viewModelScope.launch {
            val state = storeState.value
            val items = state.allInvoiceItems.filter { it.invoiceId == invoice.id }
            val numeralStyle = NumeralStyle.fromString(state.settings.numeralStyle)
            if (state.printerConfig.mode == "A4_PDF") {
                val pdfFile = pdfGenerator.generateInvoicePdf(invoice, items, state.settings, numeralStyle)
                pdfGenerator.printPdfViaAndroidPrintManager(pdfFile, "فاتورة_${invoice.invoiceNumber}")
            } else {
                val res = escPosPrinter.printEscPos(
                    config = state.printerConfig,
                    invoice = invoice,
                    items = items,
                    settings = state.settings,
                    numeralStyle = numeralStyle
                )
                res.onSuccess { msg -> _snackbarMessage.tryEmit(msg) }
                    .onFailure { err -> _snackbarMessage.tryEmit(err.localizedMessage ?: "تعذّرت الطباعة الحرارية") }
            }
        }
    }

    fun shareInvoicePdf(invoice: InvoiceEntity) {
        viewModelScope.launch {
            val state = storeState.value
            val items = state.allInvoiceItems.filter { it.invoiceId == invoice.id }
            val numeralStyle = NumeralStyle.fromString(state.settings.numeralStyle)
            val file = pdfGenerator.generateInvoicePdf(invoice, items, state.settings, numeralStyle)
            pdfGenerator.shareFile(file)
        }
    }

    fun testThermalPrint() {
        viewModelScope.launch {
            val state = storeState.value
            val numeralStyle = NumeralStyle.fromString(state.settings.numeralStyle)
            val res = escPosPrinter.printEscPos(
                config = state.printerConfig,
                invoice = null,
                items = emptyList(),
                settings = state.settings,
                numeralStyle = numeralStyle
            )
            res.onSuccess { _snackbarMessage.tryEmit(it) }
                .onFailure { _snackbarMessage.tryEmit(it.localizedMessage ?: "فشل اختبار الطابعة") }
        }
    }

    fun saveCustomer(customer: CustomerEntity, isNew: Boolean) {
        viewModelScope.launch {
            storeRepository.saveCustomer(customer, currentUserId, actorName(), isNew)
            _snackbarMessage.tryEmit("تم حفظ بيانات الزبون")
            syncNow(silent = true)
        }
    }

    fun saveSupplier(supplier: SupplierEntity, isNew: Boolean) {
        viewModelScope.launch {
            storeRepository.saveSupplier(supplier, currentUserId, actorName(), isNew)
            _snackbarMessage.tryEmit("تم حفظ بيانات المورّد")
            syncNow(silent = true)
        }
    }

    fun recordDebtPayment(
        partyType: PartyType,
        partyId: String,
        partyName: String,
        amount: Double,
        currency: CurrencyCode,
        note: String
    ) {
        viewModelScope.launch {
            val rate = dashboardMetrics.value.latestRateSypPerUsd
            runCatching {
                storeRepository.recordDebtPayment(
                    partyType, partyId, partyName, amount, currency, rate, note, currentUserId, actorName()
                )
            }.onSuccess {
                _snackbarMessage.tryEmit("تم تسجيل الدفعة وتحديث الرصيد")
                scheduleDebouncedDriveBackupIfAdmin()
                syncNow(silent = true)
            }.onFailure {
                _snackbarMessage.tryEmit(it.localizedMessage ?: "تعذّر تسجيل الدفعة")
            }
        }
    }

    fun addExpense(
        category: String,
        title: String,
        amount: Double,
        currency: CurrencyCode,
        receiptUri: String,
        note: String,
        entryType: ExpenseEntryType = ExpenseEntryType.EXPENSE
    ) {
        viewModelScope.launch {
            val rate = dashboardMetrics.value.latestRateSypPerUsd
            runCatching {
                storeRepository.addExpense(
                    category = category,
                    title = title,
                    amount = amount,
                    currency = currency,
                    exchangeRate = rate,
                    receiptUri = receiptUri,
                    note = note,
                    actorUid = currentUserId,
                    actorName = actorName(),
                    entryType = entryType
                )
            }.onSuccess {
                val msg = if (entryType == ExpenseEntryType.OWNER_WITHDRAWAL) {
                    "تم تسجيل السحب الشخصي للمالك"
                } else {
                    "تم تسجيل المصروف"
                }
                _snackbarMessage.tryEmit(msg)
                scheduleDebouncedDriveBackupIfAdmin()
                syncNow(silent = true)
            }.onFailure {
                _snackbarMessage.tryEmit(it.localizedMessage ?: "تعذّر حفظ العملية")
            }
        }
    }

    fun closeDailyCash(openingUsd: Double, countedUsd: Double) {
        viewModelScope.launch {
            val todayKey = CurrencyUtils.todayDateKey()
            storeRepository.closeDailyCashDrawer(todayKey, openingUsd, countedUsd, currentUserId, actorName())
            _snackbarMessage.tryEmit("تم الإقفال اليومي ومطابقة الصندوق")
            syncNow(silent = true)
        }
    }

    fun saveSettings(settings: StoreSettingsEntity) {
        viewModelScope.launch {
            storeRepository.saveSettings(settings, currentUserId, actorName())
            _snackbarMessage.tryEmit("تم حفظ الإعدادات")
            syncNow(silent = true)
        }
    }

    fun updatePrinterConfig(config: PrinterConfig) {
        viewModelScope.launch {
            preferences.updatePrinterConfig(config)
            _snackbarMessage.tryEmit("تم حفظ إعدادات الطابعة")
        }
    }

    fun createWorkerInvite(devicePrefix: String, onCodeReady: (String) -> Unit) {
        viewModelScope.launch {
            syncRepository.createWorkerInvite(devicePrefix)
                .onSuccess { code ->
                    _snackbarMessage.tryEmit("تم إنشاء كود الدعوة: $code")
                    onCodeReady(code)
                }
                .onFailure { err ->
                    _snackbarMessage.tryEmit(err.localizedMessage ?: "تعذّر إنشاء الدعوة")
                }
        }
    }

    fun refreshRemoteMembers() {
        syncNow(silent = true)
    }

    fun updateWorkerMember(member: StoreMemberEntity) {
        viewModelScope.launch {
            syncRepository.updateMemberPermissions(member)
                .onSuccess { _snackbarMessage.tryEmit("تم تحديث صلاحيات ${member.displayName}") }
                .onFailure { _snackbarMessage.tryEmit(it.localizedMessage ?: "تعذّر تحديث الصلاحيات") }
        }
    }

    fun revokeWorker(memberUid: String) {
        viewModelScope.launch {
            syncRepository.revokeAndDeleteWorker(memberUid)
                .onSuccess { _snackbarMessage.tryEmit("تم إيقاف وحذف العامل فوراً") }
                .onFailure { _snackbarMessage.tryEmit(it.localizedMessage ?: "تعذّر حذف العامل") }
        }
    }

    fun createAndShareBackup() {
        viewModelScope.launch {
            runCatching { backupManager.createLocalBackupFile() }
                .onSuccess { file ->
                    refreshStorageStats()
                    pdfGenerator.shareFile(file, "application/json", "مشاركة أو رفع النسخة الاحتياطية")
                }
                .onFailure { _snackbarMessage.tryEmit("فشل إنشاء النسخة الاحتياطية") }
        }
    }

    fun exportBackupToUri(uri: Uri) {
        viewModelScope.launch {
            backupManager.exportBackupToUri(uri)
                .onSuccess { _snackbarMessage.tryEmit("تم تصدير النسخة الاحتياطية بنجاح") }
                .onFailure { _snackbarMessage.tryEmit("فشل تصدير النسخة الاحتياطية") }
        }
    }

    fun restoreBackupFromUri(uri: Uri) {
        viewModelScope.launch {
            backupManager.restoreBackupFromUri(uri)
                .onSuccess { count ->
                    refreshStorageStats()
                    _snackbarMessage.tryEmit("تمت استعادة $count سجل بنجاح")
                }
                .onFailure { _snackbarMessage.tryEmit("فشل استعادة النسخة الاحتياطية") }
        }
    }

    fun importCsvProducts(uri: Uri) {
        viewModelScope.launch {
            backupManager.importProductsFromCsvUri(uri, currentUserId)
                .onSuccess { count ->
                    _snackbarMessage.tryEmit("تم استيراد $count صنف من ملف CSV")
                    syncNow(silent = true)
                }
                .onFailure { _snackbarMessage.tryEmit("تعذّر قراءة ملف CSV") }
        }
    }

    fun compressAndCleanData() {
        viewModelScope.launch {
            val days = storeState.value.settings.archiveAfterDays
            val (before, after) = backupManager.compressAndArchiveOldInvoices(days)
            refreshStorageStats()
            val savedKb = ((before - after).coerceAtLeast(0L)) / 1024L
            _snackbarMessage.tryEmit("تم ضغط وأرشفة الفواتير القديمة (تم توفير $savedKb KB)")
        }
    }

    fun refreshStorageStats() {
        viewModelScope.launch(Dispatchers.IO) {
            _storageStats.value = backupManager.computeStorageStats()
        }
    }

    fun signOut() {
        stopRealtimeSync()
        viewModelScope.launch {
            authRepository.signOut(viewModelScope)
        }
    }

    override fun onCleared() {
        stopRealtimeSync()
        super.onCleared()
    }

    fun exportReportPdfAndShare(title: String, lines: List<String>) {
        viewModelScope.launch {
            val file: File = pdfGenerator.generateTextReportPdf(
                fileName = "report_${System.currentTimeMillis()}.pdf",
                title = title,
                lines = lines,
                settings = storeState.value.settings
            )
            pdfGenerator.shareFile(file, "application/pdf", "مشاركة التقرير")
        }
    }

    fun exportReportCsvAndShare(fileName: String, header: String, rows: List<String>) {
        viewModelScope.launch {
            val file = backupManager.exportReportCsv(fileName, header, rows)
            pdfGenerator.shareFile(file, "text/csv", "تصدير ملف Excel / CSV")
        }
    }

    // --- Admin Google Drive Encrypted Backup Actions ---

    private fun scheduleDebouncedDriveBackupIfAdmin() {
        val isAdmin = currentMemberOrFallback()?.role == "admin"
        if (isAdmin) {
            BackupScheduler.scheduleDebouncedChangeBackup(appContext, driveBackupRepository.vaultConfig.value)
        }
    }

    fun clearPendingDriveConsent() {
        _pendingDriveConsent.value = null
    }

    fun buildChooseBackupAccountIntent(): Intent? {
        if (currentMemberOrFallback()?.role != "admin") {
            _snackbarMessage.tryEmit("هذه الميزة مخصصة لمدير المتجر فقط")
            return null
        }
        return driveBackupRepository.driveAuth.buildChooseBackupAccountIntent(
            driveBackupRepository.vaultConfig.value.backupAccountEmail
        )
    }

    fun connectOrAuthorizeBackupAccount(email: String) {
        viewModelScope.launch(Dispatchers.IO) {
            val authCheck = driveBackupRepository.assertAdminAuthorized()
            if (authCheck.isFailure) {
                _snackbarMessage.tryEmit(authCheck.exceptionOrNull()?.localizedMessage ?: "غير مصرح")
                return@launch
            }
            val clean = email.trim()
            if (clean.isBlank()) {
                _snackbarMessage.tryEmit("يرجى اختيار حساب Google صالح")
                return@launch
            }
            when (val outcome = driveBackupRepository.driveAuth.authorizeBackupAccount(clean)) {
                is DriveAuthOutcome.Authorized -> completeDriveAccountConnection(outcome.email, outcome.accessToken)
                is DriveAuthOutcome.NeedsConsent -> _pendingDriveConsent.value = outcome.email to outcome.pendingIntent
                is DriveAuthOutcome.Failed -> _snackbarMessage.tryEmit(outcome.message)
            }
        }
    }

    fun handleDriveConsentResult(email: String, data: Intent?) {
        viewModelScope.launch(Dispatchers.IO) {
            if (driveBackupRepository.assertAdminAuthorized().isFailure) return@launch
            when (val outcome = driveBackupRepository.driveAuth.handleConsentResultIntent(email, data)) {
                is DriveAuthOutcome.Authorized -> completeDriveAccountConnection(outcome.email, outcome.accessToken)
                is DriveAuthOutcome.Failed -> _snackbarMessage.tryEmit(outcome.message)
                is DriveAuthOutcome.NeedsConsent -> _pendingDriveConsent.value = outcome.email to outcome.pendingIntent
            }
        }
    }

    private suspend fun completeDriveAccountConnection(email: String, accessToken: String) {
        val folderRes = driveBackupRepository.driveApi.ensureBackupFolder(accessToken)
        folderRes.onSuccess { folderId ->
            driveBackupRepository.vault.setBackupFolderId(folderId)
            val cfg = driveBackupRepository.vaultConfig.value
            runCatching {
                syncRepository.saveAdminBackupConfigMetadata(
                    backupAccountEmail = email,
                    backupFolderId = folderId,
                    autoBackupEnabled = cfg.autoBackupEnabled,
                    scheduleHour = cfg.scheduleHour,
                    wifiOnly = cfg.wifiOnly,
                    retentionCount = cfg.retentionCount,
                    lastBackupAt = cfg.lastBackupAt,
                    lastBackupSizeBytes = cfg.lastBackupSizeBytes
                )
            }
            BackupScheduler.scheduleDailyDriveBackup(appContext, driveBackupRepository.vaultConfig.value, replaceExisting = true)
            _snackbarMessage.tryEmit("تم ربط حساب النسخ الاحتياطي وتجهيز مجلد MAMO_BACKUPS بنجاح")
            loadRemoteDriveBackups()
        }.onFailure { err ->
            _snackbarMessage.tryEmit(err.localizedMessage ?: "تم تفويض الحساب لكن تعذّر إنشاء مجلد MAMO_BACKUPS")
        }
    }

    fun disconnectBackupAccount() {
        viewModelScope.launch(Dispatchers.IO) {
            if (driveBackupRepository.assertAdminAuthorized().isFailure) return@launch
            driveBackupRepository.vault.clearBackupAccount()
            BackupScheduler.scheduleDailyDriveBackup(appContext, driveBackupRepository.vaultConfig.value, replaceExisting = true)
            _remoteDriveBackups.value = emptyList()
            val cfg = driveBackupRepository.vaultConfig.value
            runCatching {
                syncRepository.saveAdminBackupConfigMetadata(
                    backupAccountEmail = "",
                    backupFolderId = "",
                    autoBackupEnabled = cfg.autoBackupEnabled,
                    scheduleHour = cfg.scheduleHour,
                    wifiOnly = cfg.wifiOnly,
                    retentionCount = cfg.retentionCount,
                    lastBackupAt = cfg.lastBackupAt,
                    lastBackupSizeBytes = cfg.lastBackupSizeBytes
                )
            }
            _snackbarMessage.tryEmit("تم فصل حساب النسخ الاحتياطي السحابي")
        }
    }

    fun saveRecoveryPassphrase(passphrase: String) {
        viewModelScope.launch(Dispatchers.IO) {
            if (driveBackupRepository.assertAdminAuthorized().isFailure) return@launch
            runCatching {
                driveBackupRepository.vault.saveRecoveryPassphrase(passphrase)
            }.onSuccess {
                BackupScheduler.scheduleDailyDriveBackup(appContext, driveBackupRepository.vaultConfig.value, replaceExisting = true)
                _snackbarMessage.tryEmit("تم حفظ عبارة التشفير والاسترداد داخل Android Keystore")
            }.onFailure {
                _snackbarMessage.tryEmit(it.localizedMessage ?: "عبارة الاسترداد غير صالحة")
            }
        }
    }

    fun updateBackupSchedule(
        enabled: Boolean,
        hour: Int,
        wifiOnly: Boolean,
        retentionCount: Int
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            if (driveBackupRepository.assertAdminAuthorized().isFailure) return@launch
            driveBackupRepository.vault.updateScheduleSettings(
                autoBackupEnabled = enabled,
                scheduleHour = hour,
                wifiOnly = wifiOnly,
                retentionCount = retentionCount
            )
            val cfg = driveBackupRepository.vaultConfig.value
            BackupScheduler.scheduleDailyDriveBackup(appContext, cfg, replaceExisting = true)
            runCatching {
                syncRepository.saveAdminBackupConfigMetadata(
                    backupAccountEmail = cfg.backupAccountEmail,
                    backupFolderId = cfg.backupFolderId,
                    autoBackupEnabled = cfg.autoBackupEnabled,
                    scheduleHour = cfg.scheduleHour,
                    wifiOnly = cfg.wifiOnly,
                    retentionCount = cfg.retentionCount,
                    lastBackupAt = cfg.lastBackupAt,
                    lastBackupSizeBytes = cfg.lastBackupSizeBytes
                )
            }
            _snackbarMessage.tryEmit(if (enabled) "تم تحديث جدولة النسخ الاحتياطي التلقائي" else "تم إيقاف النسخ التلقائي مؤقتاً")
        }
    }

    fun triggerManualDriveBackup() {
        viewModelScope.launch(Dispatchers.IO) {
            driveBackupRepository.performEncryptedCloudBackup(triggerSource = "MANUAL")
                .onSuccess { log ->
                    refreshStorageStats()
                    _snackbarMessage.tryEmit("تم رفع النسخة المشفرة: ${log.fileName}")
                    loadRemoteDriveBackups()
                }
                .onFailure { err ->
                    if (err is DriveConsentRequiredException) {
                        _pendingDriveConsent.value = err.email to err.pendingIntent
                    } else {
                        _snackbarMessage.tryEmit(err.localizedMessage ?: "فشل النسخ الاحتياطي السحابي")
                    }
                }
        }
    }

    fun loadRemoteDriveBackups() {
        viewModelScope.launch(Dispatchers.IO) {
            if (driveBackupRepository.vaultConfig.value.backupAccountEmail.isBlank()) return@launch
            _isLoadingRemoteBackups.value = true
            val res = driveBackupRepository.fetchRemoteBackups()
            _isLoadingRemoteBackups.value = false
            res.onSuccess { list ->
                _remoteDriveBackups.value = list
            }.onFailure { err ->
                if (err is DriveConsentRequiredException) {
                    _pendingDriveConsent.value = err.email to err.pendingIntent
                } else {
                    _snackbarMessage.tryEmit(err.localizedMessage ?: "تعذّر جلب قائمة النسخ من Google Drive")
                }
            }
        }
    }

    fun inspectRemoteBackupForRestore(driveFile: DriveBackupFile, passphrase: String) {
        viewModelScope.launch(Dispatchers.IO) {
            driveBackupRepository.downloadAndVerifyForRestore(driveFile, passphrase)
                .onSuccess { preview ->
                    _restorePreview.value = preview
                }
                .onFailure { err ->
                    if (err is DriveConsentRequiredException) {
                        _pendingDriveConsent.value = err.email to err.pendingIntent
                    } else {
                        _snackbarMessage.tryEmit(err.localizedMessage ?: "فشل التحقق من النسخة أو عبارة التشفير غير صحيحة")
                    }
                }
        }
    }

    fun confirmAtomicRestore() {
        val preview = _restorePreview.value ?: return
        viewModelScope.launch(Dispatchers.IO) {
            driveBackupRepository.executeAtomicRestore(preview)
                .onSuccess { count ->
                    _restorePreview.value = null
                    refreshStorageStats()
                    _snackbarMessage.tryEmit("تمت الاستعادة الذرية بنجاح ($count سجل)")
                    syncNow(silent = true)
                }
                .onFailure { err ->
                    _snackbarMessage.tryEmit(err.localizedMessage ?: "فشلت الاستعادة الذرية")
                }
        }
    }

    fun clearRestorePreview() {
        _restorePreview.value?.stagedEncryptedFile?.delete()
        _restorePreview.value = null
    }

    companion object {
        fun factory(
            currentUserId: String,
            container: com.example.di.AppContainer
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return MainViewModel(
                    appContext = container.appContext,
                    currentUserId = currentUserId,
                    storeRepository = container.storeRepository,
                    syncRepository = container.syncRepository,
                    authRepository = container.authRepository,
                    preferences = container.preferences,
                    pdfGenerator = container.pdfGenerator,
                    escPosPrinter = container.escPosPrinter,
                    backupManager = container.backupManager,
                    driveBackupRepository = container.driveBackupRepository
                ) as T
            }
        }
    }
}

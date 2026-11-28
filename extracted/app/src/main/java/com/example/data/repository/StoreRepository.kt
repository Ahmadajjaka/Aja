package com.example.data.repository

import android.os.Build
import androidx.room.withTransaction
import com.example.data.local.*
import com.example.data.preferences.AppPreferences
import com.example.domain.model.*
import kotlinx.coroutines.flow.Flow
import java.util.UUID

data class CartLineDraft(
    val product: ProductEntity,
    val quantity: Double,
    val useWholesaleUnit: Boolean = false,
    val customUnitPriceUsd: Double? = null,
    val discountUsd: Double = 0.0
)

class StoreRepository(
    private val database: AlMamoDatabase,
    private val preferences: AppPreferences
) {
    private val dao = database.dao()

    fun observeSettings(): Flow<StoreSettingsEntity?> = dao.observeSettings()
    fun observeMembers(): Flow<List<StoreMemberEntity>> = dao.observeMembers()
    fun observeMember(uid: String): Flow<StoreMemberEntity?> = dao.observeMember(uid)
    fun observeCategories(): Flow<List<CategoryEntity>> = dao.observeCategories()
    fun observeProducts(): Flow<List<ProductEntity>> = dao.observeProducts()
    fun observeMovementsForProduct(productId: String): Flow<List<StockMovementEntity>> =
        dao.observeMovementsForProduct(productId)
    fun observeAllMovements(): Flow<List<StockMovementEntity>> = dao.observeAllMovements()
    fun observeExchangeRates(): Flow<List<ExchangeRateEntity>> = dao.observeExchangeRates()
    fun observeLatestExchangeRate(): Flow<ExchangeRateEntity?> = dao.observeLatestExchangeRate()
    fun observeCustomers(): Flow<List<CustomerEntity>> = dao.observeCustomers()
    fun observeSuppliers(): Flow<List<SupplierEntity>> = dao.observeSuppliers()
    fun observeInvoices(): Flow<List<InvoiceEntity>> = dao.observeInvoices()
    fun observeInvoiceItems(invoiceId: String): Flow<List<InvoiceItemEntity>> =
        dao.observeInvoiceItems(invoiceId)
    fun observeAllInvoiceItems(): Flow<List<InvoiceItemEntity>> = dao.observeAllInvoiceItems()
    fun observePayments(): Flow<List<PaymentEntity>> = dao.observePayments()
    fun observePaymentsForParty(partyId: String): Flow<List<PaymentEntity>> =
        dao.observePaymentsForParty(partyId)
    fun observeDebts(): Flow<List<DebtEntity>> = dao.observeDebts()
    fun observeExpenses(): Flow<List<ExpenseEntity>> = dao.observeExpenses()
    fun observeDailySummaries(): Flow<List<DailySummaryEntity>> = dao.observeDailySummaries()
    fun observeMonthlySummaries(): Flow<List<MonthlySummaryEntity>> = dao.observeMonthlySummaries()
    fun observeAuditLogs(): Flow<List<AuditLogEntity>> = dao.observeAuditLogs()
    fun observePendingSyncCount(): Flow<Int> = dao.observePendingSyncCount()

    private fun deviceLabel(): String = "${Build.MANUFACTURER} ${Build.MODEL}".trim()

    private suspend fun enqueue(entityType: String, entityId: String, action: String = "UPSERT", uid: String) {
        val now = System.currentTimeMillis()
        dao.enqueueSync(
            SyncQueueEntity(
                id = "${entityType}_$entityId",
                entityType = entityType,
                entityId = entityId,
                action = action,
                operationId = UUID.randomUUID().toString(),
                createdAt = now,
                updatedAt = now,
                createdBy = uid,
                syncStatus = "PENDING"
            )
        )
    }

    private suspend fun logAudit(
        uid: String,
        actorName: String,
        actionType: String,
        entityType: String,
        entityId: String,
        summary: String
    ) {
        val now = System.currentTimeMillis()
        val logId = UUID.randomUUID().toString()
        dao.insertAuditLog(
            AuditLogEntity(
                id = logId,
                actorUid = uid,
                actorName = actorName,
                deviceModel = deviceLabel(),
                actionType = actionType,
                entityType = entityType,
                entityId = entityId,
                summary = summary,
                createdAt = now,
                updatedAt = now,
                createdBy = uid,
                syncStatus = "PENDING"
            )
        )
        enqueue("audit_logs", logId, "UPSERT", uid)
    }

    suspend fun saveSettings(settings: StoreSettingsEntity, actorUid: String, actorName: String) {
        database.withTransaction {
            val now = System.currentTimeMillis()
            val updated = settings.copy(updatedAt = now, syncStatus = "PENDING")
            dao.upsertSettings(updated)
            enqueue("stores", updated.id, "UPSERT", actorUid)
            logAudit(actorUid, actorName, "UPDATE_SETTINGS", "settings", updated.id, "تحديث إعدادات المتجر")
        }
    }

    suspend fun saveExchangeRate(
        rateSypPerUsd: Double,
        note: String,
        actorUid: String,
        actorName: String
    ) {
        require(rateSypPerUsd > 0.0) { "سعر الصرف يجب أن يكون أكبر من صفر" }
        database.withTransaction {
            val now = System.currentTimeMillis()
            val today = CurrencyUtils.todayDateKey(now)
            val id = "rate_$today"
            val entity = ExchangeRateEntity(
                id = id,
                rateSypPerUsd = rateSypPerUsd,
                rateDate = today,
                note = note,
                createdAt = now,
                updatedAt = now,
                createdBy = actorUid,
                syncStatus = "PENDING"
            )
            dao.insertExchangeRate(entity)
            enqueue("exchange_rates", id, "UPSERT", actorUid)
            logAudit(
                actorUid,
                actorName,
                "SET_EXCHANGE_RATE",
                "exchange_rates",
                id,
                "تحديد سعر الصرف اليومي: 1 USD = ${rateSypPerUsd.toLong()} SYP"
            )
        }
    }

    suspend fun saveCategory(name: String, iconKey: String, actorUid: String, actorName: String) {
        val cleanName = name.trim()
        require(cleanName.isNotEmpty()) { "اسم الفئة مطلوب" }
        database.withTransaction {
            val now = System.currentTimeMillis()
            val id = "cat_${UUID.randomUUID().toString().take(8)}"
            val existingCount = dao.getAllCategoriesList().size
            dao.upsertCategory(
                CategoryEntity(
                    id = id,
                    name = cleanName,
                    iconKey = iconKey,
                    sortOrder = existingCount + 1,
                    createdAt = now,
                    updatedAt = now,
                    createdBy = actorUid,
                    syncStatus = "PENDING"
                )
            )
            enqueue("categories", id, "UPSERT", actorUid)
            logAudit(actorUid, actorName, "CREATE_CATEGORY", "categories", id, "إضافة فئة: $cleanName")
        }
    }

    suspend fun saveProduct(product: ProductEntity, actorUid: String, actorName: String, isNew: Boolean) {
        database.withTransaction {
            val now = System.currentTimeMillis()
            val toSave = product.copy(
                createdAt = if (isNew) now else product.createdAt,
                updatedAt = now,
                createdBy = if (isNew) actorUid else product.createdBy.ifBlank { actorUid },
                syncStatus = "PENDING"
            )
            dao.upsertProduct(toSave)
            enqueue("products", toSave.id, "UPSERT", actorUid)
            if (isNew && toSave.quantity > 0.0) {
                val movId = UUID.randomUUID().toString()
                dao.insertStockMovement(
                    StockMovementEntity(
                        id = movId,
                        productId = toSave.id,
                        productName = toSave.name,
                        movementType = MovementType.ADJUSTMENT.name,
                        quantityDelta = toSave.quantity,
                        unitCostUsd = toSave.weightedAvgCostUsd,
                        referenceId = toSave.id,
                        note = "رصيد افتتاحي عند إضافة الصنف",
                        createdByName = actorName,
                        createdAt = now,
                        updatedAt = now,
                        createdBy = actorUid,
                        syncStatus = "PENDING"
                    )
                )
                enqueue("stock_movements", movId, "UPSERT", actorUid)
            }
            logAudit(
                actorUid,
                actorName,
                if (isNew) "CREATE_PRODUCT" else "UPDATE_PRODUCT",
                "products",
                toSave.id,
                "${if (isNew) "إضافة" else "تعديل"} صنف: ${toSave.name}"
            )
        }
    }

    suspend fun bulkRepriceProducts(
        categoryId: String?,
        percentageDelta: Double,
        actorUid: String,
        actorName: String
    ): Int {
        var count = 0
        database.withTransaction {
            val now = System.currentTimeMillis()
            val factor = 1.0 + (percentageDelta / 100.0)
            val targets = dao.getAllProductsList().filter {
                categoryId == null || it.categoryId == categoryId
            }
            for (p in targets) {
                val updated = p.copy(
                    retailPrice = (p.retailPrice * factor).coerceAtLeast(0.0),
                    wholesalePrice = (p.wholesalePrice * factor).coerceAtLeast(0.0),
                    updatedAt = now,
                    syncStatus = "PENDING"
                )
                dao.upsertProduct(updated)
                enqueue("products", updated.id, "UPSERT", actorUid)
                count++
            }
            if (count > 0) {
                logAudit(
                    actorUid,
                    actorName,
                    "BULK_REPRICE",
                    "products",
                    categoryId ?: "ALL",
                    "إعادة تسعير جماعية ($count صنف) بنسبة $percentageDelta%"
                )
            }
        }
        return count
    }

    suspend fun recordStocktake(
        productId: String,
        actualQuantity: Double,
        note: String,
        actorUid: String,
        actorName: String
    ) {
        database.withTransaction {
            val product = dao.getProductById(productId) ?: return@withTransaction
            val now = System.currentTimeMillis()
            val delta = actualQuantity - product.quantity
            if (kotlin.math.abs(delta) < 0.0001) return@withTransaction

            val updatedProduct = product.copy(
                quantity = actualQuantity,
                updatedAt = now,
                syncStatus = "PENDING"
            )
            dao.upsertProduct(updatedProduct)
            enqueue("products", updatedProduct.id, "UPSERT", actorUid)

            val movId = UUID.randomUUID().toString()
            dao.insertStockMovement(
                StockMovementEntity(
                    id = movId,
                    productId = product.id,
                    productName = product.name,
                    movementType = MovementType.STOCKTAKE.name,
                    quantityDelta = delta,
                    unitCostUsd = product.weightedAvgCostUsd,
                    referenceId = movId,
                    note = note.ifBlank { "جرد مخزون فعلي" },
                    createdByName = actorName,
                    createdAt = now,
                    updatedAt = now,
                    createdBy = actorUid,
                    syncStatus = "PENDING"
                )
            )
            enqueue("stock_movements", movId, "UPSERT", actorUid)

            // If stock variance is negative, record inventory loss in daily/monthly summary
            if (delta < 0.0) {
                val lossUsd = kotlin.math.abs(delta) * product.weightedAvgCostUsd
                adjustSummariesForDelta(
                    dateKey = CurrencyUtils.todayDateKey(now),
                    monthKey = CurrencyUtils.monthKey(now),
                    lossesDeltaUsd = lossUsd,
                    actorUid = actorUid
                )
            }

            logAudit(
                actorUid,
                actorName,
                "STOCKTAKE",
                "products",
                product.id,
                "جرد ${product.name}: الفرق $delta"
            )
        }
    }

    suspend fun saveCustomer(customer: CustomerEntity, actorUid: String, actorName: String, isNew: Boolean) {
        database.withTransaction {
            val now = System.currentTimeMillis()
            val entity = customer.copy(
                createdAt = if (isNew) now else customer.createdAt,
                updatedAt = now,
                createdBy = if (isNew) actorUid else customer.createdBy.ifBlank { actorUid },
                syncStatus = "PENDING"
            )
            dao.upsertCustomer(entity)
            enqueue("customers", entity.id, "UPSERT", actorUid)
            logAudit(
                actorUid,
                actorName,
                if (isNew) "CREATE_CUSTOMER" else "UPDATE_CUSTOMER",
                "customers",
                entity.id,
                "${if (isNew) "إضافة" else "تعديل"} زبون: ${entity.name}"
            )
        }
    }

    suspend fun saveSupplier(supplier: SupplierEntity, actorUid: String, actorName: String, isNew: Boolean) {
        database.withTransaction {
            val now = System.currentTimeMillis()
            val entity = supplier.copy(
                createdAt = if (isNew) now else supplier.createdAt,
                updatedAt = now,
                createdBy = if (isNew) actorUid else supplier.createdBy.ifBlank { actorUid },
                syncStatus = "PENDING"
            )
            dao.upsertSupplier(entity)
            enqueue("suppliers", entity.id, "UPSERT", actorUid)
            logAudit(
                actorUid,
                actorName,
                if (isNew) "CREATE_SUPPLIER" else "UPDATE_SUPPLIER",
                "suppliers",
                entity.id,
                "${if (isNew) "إضافة" else "تعديل"} مورّد: ${entity.name}"
            )
        }
    }

    suspend fun createInvoice(
        invoiceType: InvoiceType,
        lines: List<CartLineDraft>,
        partyId: String?,
        partyName: String,
        paymentMethod: PaymentMethod,
        invoiceCurrency: CurrencyCode,
        exchangeRateSnapshot: Double,
        invoiceDiscountInCurrency: Double,
        paidAmountInCurrency: Double,
        dueDate: String,
        notes: String,
        devicePrefix: String,
        actorUid: String,
        actorName: String
    ): InvoiceEntity {
        require(lines.isNotEmpty()) { "السلة فارغة" }
        val invoiceNumber = preferences.nextInvoiceNumber(devicePrefix)

        return database.withTransaction {
            val now = System.currentTimeMillis()
            val dateKey = CurrencyUtils.todayDateKey(now)
            val monthKey = CurrencyUtils.monthKey(now)
            val invoiceId = UUID.randomUUID().toString()
            val operationId = UUID.randomUUID().toString()

            var subtotalUsd = 0.0
            var totalItemProfitUsd = 0.0
            val itemEntities = mutableListOf<InvoiceItemEntity>()

            for (line in lines) {
                val product = dao.getProductById(line.product.id) ?: line.product
                val saleCurrency = CurrencyCode.fromString(product.saleCurrency)
                val defaultUnitPrice = if (line.useWholesaleUnit && product.wholesalePrice > 0) {
                    product.wholesalePrice
                } else {
                    product.retailPrice
                }
                val unitPriceUsd = line.customUnitPriceUsd
                    ?: CurrencyUtils.toUsd(defaultUnitPrice, saleCurrency, exchangeRateSnapshot)

                val unitMultiplier = if (line.useWholesaleUnit && product.unitsPerWholesale > 0) {
                    product.unitsPerWholesale
                } else {
                    1.0
                }
                val baseQty = line.quantity * unitMultiplier
                val unitCostUsd = if (invoiceType == InvoiceType.PURCHASE || invoiceType == InvoiceType.PURCHASE_RETURN) {
                    unitPriceUsd
                } else {
                    product.weightedAvgCostUsd
                }

                val lineGrossUsd = unitPriceUsd * line.quantity
                val lineNetTotalUsd = (lineGrossUsd - line.discountUsd).coerceAtLeast(0.0)
                val lineCostTotalUsd = unitCostUsd * baseQty

                val lineProfitUsd = when (invoiceType) {
                    InvoiceType.SALE -> lineNetTotalUsd - lineCostTotalUsd
                    InvoiceType.SALE_RETURN -> -(lineNetTotalUsd - lineCostTotalUsd)
                    else -> 0.0
                }

                subtotalUsd += lineNetTotalUsd
                totalItemProfitUsd += lineProfitUsd

                // Stock and weighted average cost updates
                val updatedProduct = when (invoiceType) {
                    InvoiceType.SALE -> product.copy(
                        quantity = product.quantity - baseQty,
                        lastSoldAt = now,
                        updatedAt = now,
                        syncStatus = "PENDING"
                    )
                    InvoiceType.SALE_RETURN -> product.copy(
                        quantity = product.quantity + baseQty,
                        updatedAt = now,
                        syncStatus = "PENDING"
                    )
                    InvoiceType.PURCHASE -> {
                        val unitCostPerBase = if (unitMultiplier > 0) unitPriceUsd / unitMultiplier else unitPriceUsd
                        val newAvgCost = CurrencyUtils.calculateWeightedAverageCostUsd(
                            currentQty = product.quantity,
                            currentAvgCostUsd = product.weightedAvgCostUsd,
                            purchasedQty = baseQty,
                            newUnitCostUsd = unitCostPerBase
                        )
                        val purchaseInProductCurr = CurrencyUtils.fromUsd(
                            unitCostPerBase,
                            CurrencyCode.fromString(product.purchaseCurrency),
                            exchangeRateSnapshot
                        )
                        product.copy(
                            quantity = product.quantity + baseQty,
                            purchasePrice = purchaseInProductCurr,
                            weightedAvgCostUsd = newAvgCost,
                            updatedAt = now,
                            syncStatus = "PENDING"
                        )
                    }
                    InvoiceType.PURCHASE_RETURN -> product.copy(
                        quantity = product.quantity - baseQty,
                        updatedAt = now,
                        syncStatus = "PENDING"
                    )
                }
                dao.upsertProduct(updatedProduct)
                enqueue("products", updatedProduct.id, "UPSERT", actorUid)

                val movementType = when (invoiceType) {
                    InvoiceType.SALE -> MovementType.SALE
                    InvoiceType.PURCHASE -> MovementType.PURCHASE
                    InvoiceType.SALE_RETURN, InvoiceType.PURCHASE_RETURN -> MovementType.RETURN
                }
                val qtyDelta = when (invoiceType) {
                    InvoiceType.SALE, InvoiceType.PURCHASE_RETURN -> -baseQty
                    InvoiceType.PURCHASE, InvoiceType.SALE_RETURN -> baseQty
                }
                val movId = UUID.randomUUID().toString()
                dao.insertStockMovement(
                    StockMovementEntity(
                        id = movId,
                        productId = product.id,
                        productName = product.name,
                        movementType = movementType.name,
                        quantityDelta = qtyDelta,
                        unitCostUsd = unitCostUsd,
                        referenceId = invoiceId,
                        note = "${invoiceType.labelAr} #$invoiceNumber",
                        createdByName = actorName,
                        createdAt = now,
                        updatedAt = now,
                        createdBy = actorUid,
                        syncStatus = "PENDING"
                    )
                )
                enqueue("stock_movements", movId, "UPSERT", actorUid)

                val itemId = UUID.randomUUID().toString()
                itemEntities += InvoiceItemEntity(
                    id = itemId,
                    invoiceId = invoiceId,
                    productId = product.id,
                    productName = product.name,
                    unit = if (line.useWholesaleUnit && product.wholesaleUnit.isNotBlank()) product.wholesaleUnit else product.unit,
                    quantity = line.quantity,
                    unitCostUsdSnapshot = unitCostUsd,
                    unitPriceUsdSnapshot = unitPriceUsd,
                    discountUsd = line.discountUsd,
                    lineTotalUsd = lineNetTotalUsd,
                    lineProfitUsd = lineProfitUsd,
                    createdAt = now,
                    updatedAt = now,
                    createdBy = actorUid,
                    syncStatus = "PENDING"
                )
                enqueue("invoice_items", itemId, "UPSERT", actorUid)
            }

            val invoiceDiscountUsd = CurrencyUtils.toUsd(
                invoiceDiscountInCurrency,
                invoiceCurrency,
                exchangeRateSnapshot
            ).coerceAtLeast(0.0)
            val totalUsd = (subtotalUsd - invoiceDiscountUsd).coerceAtLeast(0.0)
            val paidUsd = when (paymentMethod) {
                PaymentMethod.CASH -> totalUsd
                PaymentMethod.DEBT -> 0.0
                PaymentMethod.PARTIAL -> CurrencyUtils.toUsd(
                    paidAmountInCurrency,
                    invoiceCurrency,
                    exchangeRateSnapshot
                ).coerceIn(0.0, totalUsd)
            }
            val remainingUsd = (totalUsd - paidUsd).coerceAtLeast(0.0)
            val finalProfitUsd = when (invoiceType) {
                InvoiceType.SALE -> totalItemProfitUsd - invoiceDiscountUsd
                InvoiceType.SALE_RETURN -> totalItemProfitUsd + invoiceDiscountUsd
                else -> 0.0
            }

            val invoice = InvoiceEntity(
                id = invoiceId,
                invoiceNumber = invoiceNumber,
                invoiceType = invoiceType.name,
                partyId = partyId.orEmpty(),
                partyName = partyName.ifBlank { if (invoiceType == InvoiceType.PURCHASE) "مورّد نقدي" else "زبون نقدي" },
                paymentMethod = paymentMethod.name,
                currency = invoiceCurrency.code,
                exchangeRateSnapshot = exchangeRateSnapshot,
                subtotalUsd = subtotalUsd,
                discountUsd = invoiceDiscountUsd,
                totalUsd = totalUsd,
                paidUsd = paidUsd,
                remainingUsd = remainingUsd,
                totalProfitUsd = finalProfitUsd,
                status = InvoiceStatus.ACTIVE.name,
                notes = notes,
                deviceName = deviceLabel(),
                dateKey = dateKey,
                monthKey = monthKey,
                operationId = operationId,
                createdByName = actorName,
                createdAt = now,
                updatedAt = now,
                createdBy = actorUid,
                syncStatus = "PENDING"
            )
            dao.upsertInvoice(invoice)
            dao.insertInvoiceItems(itemEntities)
            enqueue("invoices", invoice.id, "UPSERT", actorUid)

            // Update party debt balance if remainingUsd > 0
            if (remainingUsd > 0.0001 && !partyId.isNullOrBlank()) {
                when (invoiceType) {
                    InvoiceType.SALE -> {
                        dao.getCustomerById(partyId)?.let { c ->
                            dao.upsertCustomer(c.copy(balanceUsd = c.balanceUsd + remainingUsd, updatedAt = now, syncStatus = "PENDING"))
                            enqueue("customers", c.id, "UPSERT", actorUid)
                        }
                        val debtId = UUID.randomUUID().toString()
                        dao.upsertDebt(
                            DebtEntity(
                                id = debtId,
                                partyType = PartyType.CUSTOMER.name,
                                partyId = partyId,
                                partyName = invoice.partyName,
                                invoiceId = invoice.id,
                                originalAmountUsd = remainingUsd,
                                remainingAmountUsd = remainingUsd,
                                dueDate = dueDate,
                                note = "فاتورة بيع #$invoiceNumber",
                                createdAt = now,
                                updatedAt = now,
                                createdBy = actorUid,
                                syncStatus = "PENDING"
                            )
                        )
                    }
                    InvoiceType.PURCHASE -> {
                        dao.getSupplierById(partyId)?.let { s ->
                            dao.upsertSupplier(s.copy(balanceUsd = s.balanceUsd + remainingUsd, updatedAt = now, syncStatus = "PENDING"))
                            enqueue("suppliers", s.id, "UPSERT", actorUid)
                        }
                        val debtId = UUID.randomUUID().toString()
                        dao.upsertDebt(
                            DebtEntity(
                                id = debtId,
                                partyType = PartyType.SUPPLIER.name,
                                partyId = partyId,
                                partyName = invoice.partyName,
                                invoiceId = invoice.id,
                                originalAmountUsd = remainingUsd,
                                remainingAmountUsd = remainingUsd,
                                dueDate = dueDate,
                                note = "فاتورة شراء #$invoiceNumber",
                                createdAt = now,
                                updatedAt = now,
                                createdBy = actorUid,
                                syncStatus = "PENDING"
                            )
                        )
                    }
                    else -> {}
                }
            }

            // Update Daily & Monthly Aggregate Summaries
            val salesDelta = when (invoiceType) {
                InvoiceType.SALE -> totalUsd
                InvoiceType.SALE_RETURN -> -totalUsd
                else -> 0.0
            }
            val purchasesDelta = when (invoiceType) {
                InvoiceType.PURCHASE -> totalUsd
                InvoiceType.PURCHASE_RETURN -> -totalUsd
                else -> 0.0
            }
            val cashInDelta = when (invoiceType) {
                InvoiceType.SALE -> paidUsd
                InvoiceType.PURCHASE_RETURN -> paidUsd
                else -> 0.0
            }
            val cashOutDelta = when (invoiceType) {
                InvoiceType.PURCHASE -> paidUsd
                InvoiceType.SALE_RETURN -> paidUsd
                else -> 0.0
            }
            adjustSummariesForDelta(
                dateKey = dateKey,
                monthKey = monthKey,
                salesDeltaUsd = salesDelta,
                purchasesDeltaUsd = purchasesDelta,
                grossProfitDeltaUsd = finalProfitUsd,
                cashReceivedDeltaUsd = cashInDelta,
                cashPaidOutDeltaUsd = cashOutDelta,
                invoiceCountDelta = 1,
                actorUid = actorUid
            )

            logAudit(
                actorUid,
                actorName,
                "CREATE_INVOICE",
                "invoices",
                invoice.id,
                "${invoiceType.labelAr} #$invoiceNumber بقيمة ${CurrencyUtils.formatAmount(totalUsd, CurrencyCode.USD)}"
            )
            invoice
        }
    }

    suspend fun cancelInvoice(invoiceId: String, actorUid: String, actorName: String) {
        database.withTransaction {
            val invoice = dao.getInvoiceById(invoiceId) ?: return@withTransaction
            if (invoice.status == InvoiceStatus.CANCELLED.name) return@withTransaction
            val now = System.currentTimeMillis()
            val items = dao.getInvoiceItemsByInvoiceId(invoiceId)
            val type = InvoiceType.fromString(invoice.invoiceType)

            // Reverse stock changes
            for (item in items) {
                val product = dao.getProductById(item.productId) ?: continue
                val reverseDelta = when (type) {
                    InvoiceType.SALE, InvoiceType.PURCHASE_RETURN -> item.quantity
                    InvoiceType.PURCHASE, InvoiceType.SALE_RETURN -> -item.quantity
                }
                dao.upsertProduct(
                    product.copy(
                        quantity = product.quantity + reverseDelta,
                        updatedAt = now,
                        syncStatus = "PENDING"
                    )
                )
                enqueue("products", product.id, "UPSERT", actorUid)
                val movId = UUID.randomUUID().toString()
                dao.insertStockMovement(
                    StockMovementEntity(
                        id = movId,
                        productId = product.id,
                        productName = product.name,
                        movementType = MovementType.ADJUSTMENT.name,
                        quantityDelta = reverseDelta,
                        unitCostUsd = item.unitCostUsdSnapshot,
                        referenceId = invoice.id,
                        note = "إلغاء فاتورة #${invoice.invoiceNumber}",
                        createdByName = actorName,
                        createdAt = now,
                        updatedAt = now,
                        createdBy = actorUid,
                        syncStatus = "PENDING"
                    )
                )
                enqueue("stock_movements", movId, "UPSERT", actorUid)
            }

            // Reverse remaining debt
            if (invoice.remainingUsd > 0.0001 && invoice.partyId.isNotBlank()) {
                when (type) {
                    InvoiceType.SALE -> {
                        dao.getCustomerById(invoice.partyId)?.let { c ->
                            dao.upsertCustomer(c.copy(balanceUsd = (c.balanceUsd - invoice.remainingUsd).coerceAtLeast(0.0), updatedAt = now, syncStatus = "PENDING"))
                            enqueue("customers", c.id, "UPSERT", actorUid)
                        }
                    }
                    InvoiceType.PURCHASE -> {
                        dao.getSupplierById(invoice.partyId)?.let { s ->
                            dao.upsertSupplier(s.copy(balanceUsd = (s.balanceUsd - invoice.remainingUsd).coerceAtLeast(0.0), updatedAt = now, syncStatus = "PENDING"))
                            enqueue("suppliers", s.id, "UPSERT", actorUid)
                        }
                    }
                    else -> {}
                }
                dao.getDebtByInvoiceId(invoice.id)?.let { d ->
                    dao.upsertDebt(d.copy(remainingAmountUsd = 0.0, settled = true, deleted = true, updatedAt = now))
                }
            }

            dao.upsertInvoice(
                invoice.copy(
                    status = InvoiceStatus.CANCELLED.name,
                    deleted = true,
                    updatedAt = now,
                    syncStatus = "PENDING"
                )
            )
            enqueue("invoices", invoice.id, "UPSERT", actorUid)

            adjustSummariesForDelta(
                dateKey = invoice.dateKey.ifBlank { CurrencyUtils.todayDateKey(invoice.createdAt) },
                monthKey = invoice.monthKey.ifBlank { CurrencyUtils.monthKey(invoice.createdAt) },
                salesDeltaUsd = if (type == InvoiceType.SALE) -invoice.totalUsd else 0.0,
                purchasesDeltaUsd = if (type == InvoiceType.PURCHASE) -invoice.totalUsd else 0.0,
                grossProfitDeltaUsd = -invoice.totalProfitUsd,
                cashReceivedDeltaUsd = if (type == InvoiceType.SALE) -invoice.paidUsd else 0.0,
                cashPaidOutDeltaUsd = if (type == InvoiceType.PURCHASE) -invoice.paidUsd else 0.0,
                invoiceCountDelta = -1,
                actorUid = actorUid
            )

            logAudit(
                actorUid,
                actorName,
                "CANCEL_INVOICE",
                "invoices",
                invoice.id,
                "إلغاء فاتورة #${invoice.invoiceNumber} مع عكس أثر المخزون والحساب"
            )
        }
    }

    suspend fun recordDebtPayment(
        partyType: PartyType,
        partyId: String,
        partyName: String,
        amountInCurrency: Double,
        currency: CurrencyCode,
        exchangeRate: Double,
        note: String,
        actorUid: String,
        actorName: String
    ) {
        val amountUsd = CurrencyUtils.toUsd(amountInCurrency, currency, exchangeRate)
        require(amountUsd > 0.0) { "المبلغ يجب أن يكون أكبر من صفر" }
        database.withTransaction {
            val now = System.currentTimeMillis()
            val payId = UUID.randomUUID().toString()
            dao.insertPayment(
                PaymentEntity(
                    id = payId,
                    partyType = partyType.name,
                    partyId = partyId,
                    partyName = partyName,
                    amountUsd = amountUsd,
                    currency = currency.code,
                    exchangeRateSnapshot = exchangeRate,
                    note = note,
                    createdAt = now,
                    updatedAt = now,
                    createdBy = actorUid,
                    syncStatus = "PENDING"
                )
            )
            enqueue("payments", payId, "UPSERT", actorUid)

            if (partyType == PartyType.CUSTOMER) {
                dao.getCustomerById(partyId)?.let { c ->
                    dao.upsertCustomer(c.copy(balanceUsd = (c.balanceUsd - amountUsd).coerceAtLeast(0.0), updatedAt = now, syncStatus = "PENDING"))
                    enqueue("customers", c.id, "UPSERT", actorUid)
                }
                adjustSummariesForDelta(
                    dateKey = CurrencyUtils.todayDateKey(now),
                    monthKey = CurrencyUtils.monthKey(now),
                    cashReceivedDeltaUsd = amountUsd,
                    actorUid = actorUid
                )
            } else {
                dao.getSupplierById(partyId)?.let { s ->
                    dao.upsertSupplier(s.copy(balanceUsd = (s.balanceUsd - amountUsd).coerceAtLeast(0.0), updatedAt = now, syncStatus = "PENDING"))
                    enqueue("suppliers", s.id, "UPSERT", actorUid)
                }
                adjustSummariesForDelta(
                    dateKey = CurrencyUtils.todayDateKey(now),
                    monthKey = CurrencyUtils.monthKey(now),
                    cashPaidOutDeltaUsd = amountUsd,
                    actorUid = actorUid
                )
            }

            var remainingToApply = amountUsd
            for (debt in dao.getOpenDebtsForParty(partyId)) {
                if (remainingToApply <= 0.0001) break
                val deduction = minOf(debt.remainingAmountUsd, remainingToApply)
                val newRem = (debt.remainingAmountUsd - deduction).coerceAtLeast(0.0)
                dao.upsertDebt(
                    debt.copy(
                        remainingAmountUsd = newRem,
                        settled = newRem <= 0.0001,
                        updatedAt = now
                    )
                )
                remainingToApply -= deduction
            }

            logAudit(
                actorUid,
                actorName,
                "RECORD_PAYMENT",
                "payments",
                payId,
                "تسجيل دفعة (${partyType.labelAr}) $partyName بقيمة ${CurrencyUtils.formatAmount(amountUsd, CurrencyCode.USD)}"
            )
        }
    }

    suspend fun addExpense(
        category: String,
        title: String,
        amount: Double,
        currency: CurrencyCode,
        exchangeRate: Double,
        receiptUri: String,
        note: String,
        actorUid: String,
        actorName: String,
        entryType: ExpenseEntryType = ExpenseEntryType.EXPENSE
    ) {
        val amountUsd = CurrencyUtils.toUsd(amount, currency, exchangeRate)
        require(amountUsd > 0.0) { "القيمة يجب أن تكون أكبر من صفر" }
        database.withTransaction {
            val now = System.currentTimeMillis()
            val dateKey = CurrencyUtils.todayDateKey(now)
            val monthKey = CurrencyUtils.monthKey(now)
            val id = UUID.randomUUID().toString()
            val isWithdrawal = entryType == ExpenseEntryType.OWNER_WITHDRAWAL
            dao.upsertExpense(
                ExpenseEntity(
                    id = id,
                    category = category,
                    title = title,
                    amount = amount,
                    currency = currency.code,
                    exchangeRateSnapshot = exchangeRate,
                    amountUsd = amountUsd,
                    expenseDate = dateKey,
                    receiptUri = receiptUri,
                    note = note,
                    entryType = entryType.name,
                    createdAt = now,
                    updatedAt = now,
                    createdBy = actorUid,
                    syncStatus = "PENDING"
                )
            )
            enqueue("expenses", id, "UPSERT", actorUid)
            adjustSummariesForDelta(
                dateKey = dateKey,
                monthKey = monthKey,
                expensesDeltaUsd = if (isWithdrawal) 0.0 else amountUsd,
                withdrawalsDeltaUsd = if (isWithdrawal) amountUsd else 0.0,
                cashPaidOutDeltaUsd = amountUsd,
                actorUid = actorUid
            )
            logAudit(
                actorUid,
                actorName,
                if (isWithdrawal) "ADD_OWNER_WITHDRAWAL" else "ADD_EXPENSE",
                "expenses",
                id,
                "${if (isWithdrawal) "سحب شخصي" else "مصروف"} ($category): $title - ${CurrencyUtils.formatAmount(amountUsd, CurrencyCode.USD)}"
            )
        }
    }

    suspend fun closeDailyCashDrawer(
        dateKey: String,
        openingCashUsd: Double,
        actualCashCountedUsd: Double,
        actorUid: String,
        actorName: String
    ) {
        database.withTransaction {
            val now = System.currentTimeMillis()
            val existing = dao.getDailySummary(dateKey) ?: DailySummaryEntity(
                id = dateKey,
                dateKey = dateKey,
                createdAt = now,
                updatedAt = now,
                createdBy = actorUid
            )
            val updated = existing.copy(
                openingCashUsd = openingCashUsd,
                actualCashCountedUsd = actualCashCountedUsd,
                isClosed = true,
                updatedAt = now,
                syncStatus = "PENDING"
            )
            dao.upsertDailySummary(updated)
            enqueue("daily_summaries", dateKey, "UPSERT", actorUid)
            logAudit(
                actorUid,
                actorName,
                "DAILY_CLOSE",
                "daily_summary",
                dateKey,
                "إقفال الصندوق اليومي لتاريخ $dateKey (النقد الفعلي: ${CurrencyUtils.formatAmount(actualCashCountedUsd, CurrencyCode.USD)})"
            )
        }
    }

    private suspend fun adjustSummariesForDelta(
        dateKey: String,
        monthKey: String,
        salesDeltaUsd: Double = 0.0,
        purchasesDeltaUsd: Double = 0.0,
        grossProfitDeltaUsd: Double = 0.0,
        expensesDeltaUsd: Double = 0.0,
        withdrawalsDeltaUsd: Double = 0.0,
        lossesDeltaUsd: Double = 0.0,
        cashReceivedDeltaUsd: Double = 0.0,
        cashPaidOutDeltaUsd: Double = 0.0,
        invoiceCountDelta: Int = 0,
        actorUid: String
    ) {
        val now = System.currentTimeMillis()
        val daily = dao.getDailySummary(dateKey) ?: DailySummaryEntity(
            id = dateKey,
            dateKey = dateKey,
            createdAt = now,
            updatedAt = now,
            createdBy = actorUid
        )
        val newDailyGross = daily.grossProfitUsd + grossProfitDeltaUsd
        val newDailyExp = daily.expensesUsd + expensesDeltaUsd
        val newDailyWithdrawals = daily.withdrawalsUsd + withdrawalsDeltaUsd
        val newDailyLoss = daily.lossesUsd + lossesDeltaUsd
        val updatedDaily = daily.copy(
            salesUsd = (daily.salesUsd + salesDeltaUsd).coerceAtLeast(0.0),
            purchasesUsd = (daily.purchasesUsd + purchasesDeltaUsd).coerceAtLeast(0.0),
            grossProfitUsd = newDailyGross,
            expensesUsd = newDailyExp,
            withdrawalsUsd = newDailyWithdrawals,
            lossesUsd = newDailyLoss,
            netProfitUsd = newDailyGross - newDailyExp - newDailyLoss,
            cashReceivedUsd = (daily.cashReceivedUsd + cashReceivedDeltaUsd).coerceAtLeast(0.0),
            cashPaidOutUsd = (daily.cashPaidOutUsd + cashPaidOutDeltaUsd).coerceAtLeast(0.0),
            invoiceCount = (daily.invoiceCount + invoiceCountDelta).coerceAtLeast(0),
            updatedAt = now,
            syncStatus = "PENDING"
        )
        dao.upsertDailySummary(updatedDaily)
        enqueue("daily_summaries", dateKey, "UPSERT", actorUid)

        val monthly = dao.getMonthlySummary(monthKey) ?: MonthlySummaryEntity(
            id = monthKey,
            monthKey = monthKey,
            createdAt = now,
            updatedAt = now,
            createdBy = actorUid
        )
        val newMonthlyGross = monthly.grossProfitUsd + grossProfitDeltaUsd
        val newMonthlyExp = monthly.expensesUsd + expensesDeltaUsd
        val newMonthlyWithdrawals = monthly.withdrawalsUsd + withdrawalsDeltaUsd
        val newMonthlyLoss = monthly.lossesUsd + lossesDeltaUsd
        val updatedMonthly = monthly.copy(
            salesUsd = (monthly.salesUsd + salesDeltaUsd).coerceAtLeast(0.0),
            purchasesUsd = (monthly.purchasesUsd + purchasesDeltaUsd).coerceAtLeast(0.0),
            grossProfitUsd = newMonthlyGross,
            expensesUsd = newMonthlyExp,
            withdrawalsUsd = newMonthlyWithdrawals,
            lossesUsd = newMonthlyLoss,
            netProfitUsd = newMonthlyGross - newMonthlyExp - newMonthlyLoss,
            invoiceCount = (monthly.invoiceCount + invoiceCountDelta).coerceAtLeast(0),
            updatedAt = now,
            syncStatus = "PENDING"
        )
        dao.upsertMonthlySummary(updatedMonthly)
        enqueue("monthly_summaries", monthKey, "UPSERT", actorUid)
    }
}

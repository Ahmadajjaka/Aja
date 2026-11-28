package com.example.ui.screens.invoices

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.local.*
import com.example.data.repository.CartLineDraft
import com.example.domain.model.*
import com.example.ui.components.EmptyStateCard
import com.example.ui.theme.*
import com.example.ui.viewmodel.StoreDataState

@Composable
fun InvoicesScreen(
    state: StoreDataState,
    member: StoreMemberEntity,
    latestRate: Double,
    onCreatePurchaseOrReturn: (
        type: InvoiceType,
        lines: List<CartLineDraft>,
        partyId: String?,
        partyName: String,
        paymentMethod: PaymentMethod,
        currency: CurrencyCode,
        paidInCurrency: Double,
        notes: String
    ) -> Unit,
    onPrintInvoice: (InvoiceEntity) -> Unit,
    onShareInvoicePdf: (InvoiceEntity) -> Unit,
    onCancelInvoice: (String) -> Unit,
    initialCreateType: InvoiceType? = null,
    onConsumeQuickTrigger: () -> Unit = {}
) {
    val isAdmin = member.role == "admin"
    val canDelete = isAdmin || member.canDeleteInvoice
    val canViewProfit = isAdmin || member.canViewProfit
    val numeralStyle = NumeralStyle.fromString(state.settings.numeralStyle)
    val primaryCurrency = CurrencyCode.fromString(state.settings.primaryCurrency)

    var searchQuery by remember { mutableStateOf("") }
    var filterType by remember { mutableStateOf<InvoiceType?>(null) }
    var selectedInvoice by remember { mutableStateOf<InvoiceEntity?>(null) }
    var createInvoiceType by remember { mutableStateOf<InvoiceType?>(null) }

    LaunchedEffect(initialCreateType) {
        if (initialCreateType != null && isAdmin) {
            createInvoiceType = initialCreateType
            onConsumeQuickTrigger()
        }
    }

    val filteredInvoices = remember(state.invoices, searchQuery, filterType) {
        val q = searchQuery.trim().lowercase()
        state.invoices.filter { inv ->
            val matchType = filterType == null || inv.invoiceType == filterType!!.name
            val matchQ = q.isEmpty() ||
                inv.invoiceNumber.lowercase().contains(q) ||
                inv.partyName.lowercase().contains(q) ||
                inv.createdByName.lowercase().contains(q)
            matchType && matchQ
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("بحث برقم الفاتورة أو الزبون/المورد أو البائع...") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            )

            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    FilterChip(selected = filterType == null, onClick = { filterType = null }, label = { Text("الكل") })
                }
                InvoiceType.entries.forEach { t ->
                    item {
                        FilterChip(
                            selected = filterType == t,
                            onClick = { filterType = if (filterType == t) null else t },
                            label = { Text(t.labelAr) }
                        )
                    }
                }
            }

            if (isAdmin) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilledTonalButton(
                        onClick = { createInvoiceType = InvoiceType.PURCHASE },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.AddBusiness, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("فاتورة شراء")
                    }
                    OutlinedButton(
                        onClick = { createInvoiceType = InvoiceType.SALE_RETURN },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.AssignmentReturn, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("مرتجع")
                    }
                }
            }
        }

        if (filteredInvoices.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(16.dp), contentAlignment = Alignment.Center) {
                EmptyStateCard(
                    icon = Icons.Default.ReceiptLong,
                    title = "لا توجد فواتير مطابقة",
                    subtitle = "ستظهر هنا فواتير البيع والشراء والمرتجعات مع تفاصيل سعر الصرف لحظة الإنشاء."
                )
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(filteredInvoices, key = { it.id }) { inv ->
                    val type = InvoiceType.fromString(inv.invoiceType)
                    val payMethod = PaymentMethod.fromString(inv.paymentMethod)
                    ElevatedCard(
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth().clickable { selectedInvoice = inv }
                    ) {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    "#${inv.invoiceNumber} • ${type.labelAr}",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                Surface(
                                    color = if (inv.remainingUsd > 0.01) WarningAmberContainer else ProfitEmeraldContainer,
                                    shape = RoundedCornerShape(8.dp)
                                ) {
                                    Text(
                                        text = if (inv.remainingUsd > 0.01) "متبقي دين" else payMethod.labelAr,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (inv.remainingUsd > 0.01) OnWarningAmberContainer else OnProfitEmeraldContainer,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    inv.partyName,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.weight(1f)
                                )
                                Surface(
                                    color = MaterialTheme.colorScheme.secondaryContainer,
                                    shape = RoundedCornerShape(8.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Person,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                            modifier = Modifier.size(12.dp)
                                        )
                                        Text(
                                            text = if (inv.deviceName.isNotBlank()) "${inv.createdByName} • ${inv.deviceName}" else inv.createdByName,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSecondaryContainer
                                        )
                                    }
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    CurrencyUtils.formatDualFromUsd(inv.totalUsd, primaryCurrency, inv.exchangeRateSnapshot, numeralStyle),
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    CurrencyUtils.formatDateTime(inv.createdAt, numeralStyle),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (canViewProfit && type == InvoiceType.SALE) {
                                Text(
                                    "صافي ربح الفاتورة: ${CurrencyUtils.formatAmount(inv.totalProfitUsd, CurrencyCode.USD, numeralStyle)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (inv.totalProfitUsd >= 0) ProfitEmerald else LossCrimson
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    selectedInvoice?.let { inv ->
        val items = remember(state.allInvoiceItems, inv.id) {
            state.allInvoiceItems.filter { it.invoiceId == inv.id }
        }
        AlertDialog(
            onDismissRequest = { selectedInvoice = null },
            title = { Text("تفاصيل الفاتورة #${inv.invoiceNumber}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("الطرف: ${inv.partyName}")
                    Text(
                        text = if (inv.deviceName.isNotBlank()) {
                            "سُجّلت بواسطة: ${inv.createdByName} (${inv.deviceName})"
                        } else {
                            "سُجّلت بواسطة: ${inv.createdByName}"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text("سعر الصرف المثبت: 1$ = ${CurrencyUtils.formatAmount(inv.exchangeRateSnapshot, CurrencyCode.SYP, numeralStyle)}")
                    HorizontalDivider()
                    items.forEach { item ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("${item.productName} (${CurrencyUtils.formatQuantity(item.quantity, numeralStyle)} ${item.unit})", modifier = Modifier.weight(1f))
                            Text(CurrencyUtils.formatAmount(item.lineTotalUsd, CurrencyCode.USD, numeralStyle), fontWeight = FontWeight.Bold)
                        }
                    }
                    HorizontalDivider()
                    Text(
                        "الإجمالي: ${CurrencyUtils.formatDualFromUsd(inv.totalUsd, primaryCurrency, inv.exchangeRateSnapshot, numeralStyle)}",
                        fontWeight = FontWeight.Bold
                    )
                    if (inv.remainingUsd > 0.01) {
                        Text(
                            "المتبقي (دين): ${CurrencyUtils.formatAmount(inv.remainingUsd, CurrencyCode.USD, numeralStyle)}",
                            color = LossCrimson,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { onPrintInvoice(inv) }, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Default.Print, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("إعادة طباعة")
                        }
                        Button(onClick = { onShareInvoicePdf(inv) }, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Default.PictureAsPdf, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("PDF / مشاركة")
                        }
                    }
                    if (canDelete) {
                        TextButton(
                            onClick = {
                                onCancelInvoice(inv.id)
                                selectedInvoice = null
                            },
                            modifier = Modifier.align(Alignment.End)
                        ) {
                            Text("إلغاء الفاتورة وعكس المخزون", color = LossCrimson)
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { selectedInvoice = null }) { Text("إغلاق") } }
        )
    }

    createInvoiceType?.let { type ->
        PurchaseOrReturnDialog(
            type = type,
            state = state,
            latestRate = latestRate,
            onDismiss = { createInvoiceType = null },
            onSave = { lines, partyId, partyName, payMethod, curr, paid, notes ->
                onCreatePurchaseOrReturn(type, lines, partyId, partyName, payMethod, curr, paid, notes)
                createInvoiceType = null
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PurchaseOrReturnDialog(
    type: InvoiceType,
    state: StoreDataState,
    latestRate: Double,
    onDismiss: () -> Unit,
    onSave: (
        lines: List<CartLineDraft>,
        partyId: String?,
        partyName: String,
        paymentMethod: PaymentMethod,
        currency: CurrencyCode,
        paidInCurrency: Double,
        notes: String
    ) -> Unit
) {
    var selectedProduct by remember { mutableStateOf(state.products.firstOrNull()) }
    var qtyText by remember { mutableStateOf("1") }
    var unitPriceUsdText by remember {
        mutableStateOf(
            if (type == InvoiceType.PURCHASE) selectedProduct?.weightedAvgCostUsd?.toString() ?: "0"
            else selectedProduct?.retailPrice?.toString() ?: "0"
        )
    }
    var selectedPartyId by remember { mutableStateOf<String?>(null) }
    var paymentMethod by remember { mutableStateOf(PaymentMethod.CASH) }
    var paidText by remember { mutableStateOf("0") }
    var notes by remember { mutableStateOf("") }

    var prodExpanded by remember { mutableStateOf(false) }
    var partyExpanded by remember { mutableStateOf(false) }

    val isSupplierParty = type == InvoiceType.PURCHASE || type == InvoiceType.PURCHASE_RETURN

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("إنشاء ${type.labelAr}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                ExposedDropdownMenuBox(expanded = prodExpanded, onExpandedChange = { prodExpanded = !prodExpanded }) {
                    OutlinedTextField(
                        value = selectedProduct?.name ?: "اختر الصنف",
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("الصنف") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = prodExpanded) },
                        modifier = Modifier.menuAnchor().fillMaxWidth()
                    )
                    ExposedDropdownMenu(expanded = prodExpanded, onDismissRequest = { prodExpanded = false }) {
                        state.products.forEach { p ->
                            DropdownMenuItem(
                                text = { Text(p.name) },
                                onClick = {
                                    selectedProduct = p
                                    unitPriceUsdText = (if (type == InvoiceType.PURCHASE) p.weightedAvgCostUsd else p.retailPrice).toString()
                                    prodExpanded = false
                                }
                            )
                        }
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = qtyText,
                        onValueChange = { qtyText = it },
                        label = { Text("الكمية") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = unitPriceUsdText,
                        onValueChange = { unitPriceUsdText = it },
                        label = { Text("سعر الوحدة ($)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }

                ExposedDropdownMenuBox(expanded = partyExpanded, onExpandedChange = { partyExpanded = !partyExpanded }) {
                    val partyLabel = if (isSupplierParty) {
                        state.suppliers.firstOrNull { it.id == selectedPartyId }?.name ?: "مورد نقدي"
                    } else {
                        state.customers.firstOrNull { it.id == selectedPartyId }?.name ?: "زبون نقدي"
                    }
                    OutlinedTextField(
                        value = partyLabel,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text(if (isSupplierParty) "المورد" else "الزبون") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = partyExpanded) },
                        modifier = Modifier.menuAnchor().fillMaxWidth()
                    )
                    ExposedDropdownMenu(expanded = partyExpanded, onDismissRequest = { partyExpanded = false }) {
                        if (isSupplierParty) {
                            state.suppliers.forEach { s ->
                                DropdownMenuItem(text = { Text(s.name) }, onClick = { selectedPartyId = s.id; partyExpanded = false })
                            }
                        } else {
                            state.customers.forEach { c ->
                                DropdownMenuItem(text = { Text(c.name) }, onClick = { selectedPartyId = c.id; partyExpanded = false })
                            }
                        }
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    PaymentMethod.entries.forEach { pm ->
                        FilterChip(selected = paymentMethod == pm, onClick = { paymentMethod = pm }, label = { Text(pm.labelAr) })
                    }
                }

                if (paymentMethod == PaymentMethod.PARTIAL) {
                    OutlinedTextField(
                        value = paidText,
                        onValueChange = { paidText = it },
                        label = { Text("المدفوع ($)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("ملاحظات") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val p = selectedProduct ?: return@Button
                    val qty = qtyText.toDoubleOrNull() ?: 1.0
                    val unitUsd = unitPriceUsdText.toDoubleOrNull() ?: 0.0
                    val partyName = if (isSupplierParty) {
                        state.suppliers.firstOrNull { it.id == selectedPartyId }?.name ?: "مورد نقدي"
                    } else {
                        state.customers.firstOrNull { it.id == selectedPartyId }?.name ?: "زبون نقدي"
                    }
                    onSave(
                        listOf(CartLineDraft(product = p, quantity = qty, customUnitPriceUsd = unitUsd)),
                        selectedPartyId,
                        partyName,
                        paymentMethod,
                        CurrencyCode.USD,
                        paidText.toDoubleOrNull() ?: 0.0,
                        notes
                    )
                },
                enabled = selectedProduct != null && (qtyText.toDoubleOrNull() ?: 0.0) > 0.0
            ) {
                Text("حفظ الفاتورة")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("إلغاء") } }
    )
}

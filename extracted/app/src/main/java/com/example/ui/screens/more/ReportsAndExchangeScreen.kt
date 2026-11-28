package com.example.ui.screens.more

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.local.StoreMemberEntity
import com.example.domain.model.*
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.ExchangeRateEditDialog
import com.example.ui.theme.*
import com.example.ui.viewmodel.StoreDataState

@Composable
fun ReportsAndExchangeScreen(
    initialTab: Int = 0, // 0=ProfitReport, 1=ExchangeRates
    state: StoreDataState,
    member: StoreMemberEntity,
    latestRate: Double,
    onSaveExchangeRate: (Double, String) -> Unit,
    onExportPdf: (String, List<String>) -> Unit,
    onExportCsv: (String, String, List<String>) -> Unit
) {
    val isAdmin = member.role == "admin"
    val canViewReports = isAdmin || member.canViewReports
    val canViewCost = isAdmin || member.canViewCostPrice
    val canViewProfit = isAdmin || member.canViewProfit
    val primaryCurrency = CurrencyCode.fromString(state.settings.primaryCurrency)
    val numeralStyle = NumeralStyle.fromString(state.settings.numeralStyle)
    val profitMode = ProfitPercentMode.fromString(state.settings.profitPercentMode)

    var subTab by remember(initialTab) { mutableIntStateOf(if (canViewReports) initialTab else 1) }
    var periodDays by remember { mutableIntStateOf(30) } // 1=Today, 7, 30, 0=All
    var selectedCategoryId by remember { mutableStateOf<String?>(null) }
    var selectedWorkerUid by remember { mutableStateOf<String?>(null) }
    var showAddRateDialog by remember { mutableStateOf(false) }

    val fromMillis = remember(periodDays) {
        if (periodDays <= 0) null
        else if (periodDays == 1) {
            val cal = java.util.Calendar.getInstance().apply {
                set(java.util.Calendar.HOUR_OF_DAY, 0)
                set(java.util.Calendar.MINUTE, 0)
                set(java.util.Calendar.SECOND, 0)
                set(java.util.Calendar.MILLISECOND, 0)
            }
            cal.timeInMillis
        } else {
            System.currentTimeMillis() - periodDays.toLong() * 24L * 3600L * 1000L
        }
    }

    val rows = remember(state.products, state.categories, state.invoices, state.allInvoiceItems, fromMillis, selectedCategoryId, selectedWorkerUid) {
        AnalyticsCalculator.computeProductPerformance(
            products = state.products,
            categories = state.categories,
            invoices = state.invoices,
            invoiceItems = state.allInvoiceItems,
            fromMillis = fromMillis,
            workerUid = selectedWorkerUid,
            categoryId = selectedCategoryId
        )
    }

    val totalRevenueUsd = rows.sumOf { it.revenueUsd }
    val totalCostUsd = rows.sumOf { it.costUsd }
    val totalProfitUsd = rows.sumOf { it.profitUsd }
    val overallPct = CurrencyUtils.calculateProfitPercent(totalProfitUsd, totalCostUsd, totalRevenueUsd, profitMode)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        if (canViewReports) {
            TabRow(selectedTabIndex = subTab) {
                Tab(selected = subTab == 0, onClick = { subTab = 0 }, text = { Text("تقرير المبيعات والأرباح") })
                Tab(selected = subTab == 1, onClick = { subTab = 1 }, text = { Text("سجل أسعار الصرف") })
            }
        }

        if (subTab == 0 && canViewReports) {
            LazyColumn(
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    Text("ماذا أبيع وماذا أربح وماذا أخسر", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                }

                item {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(1 to "يومي", 7 to "أسبوعي (7 أيام)", 30 to "شهري (30 يوم)", 0 to "الكل").forEach { (days, label) ->
                            item {
                                FilterChip(
                                    selected = periodDays == days,
                                    onClick = { periodDays = days },
                                    label = { Text(label) }
                                )
                            }
                        }
                    }
                }

                item {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        item {
                            FilterChip(selected = selectedCategoryId == null, onClick = { selectedCategoryId = null }, label = { Text("كل الفئات") })
                        }
                        items(state.categories, key = { it.id }) { cat ->
                            FilterChip(
                                selected = selectedCategoryId == cat.id,
                                onClick = { selectedCategoryId = if (selectedCategoryId == cat.id) null else cat.id },
                                label = { Text(cat.name) }
                            )
                        }
                    }
                }

                if (isAdmin && state.members.isNotEmpty()) {
                    item {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            item {
                                FilterChip(selected = selectedWorkerUid == null, onClick = { selectedWorkerUid = null }, label = { Text("كل البائعين") })
                            }
                            items(state.members, key = { it.id }) { m ->
                                FilterChip(
                                    selected = selectedWorkerUid == m.id,
                                    onClick = { selectedWorkerUid = if (selectedWorkerUid == m.id) null else m.id },
                                    label = { Text(m.displayName) }
                                )
                            }
                        }
                    }
                }

                item {
                    ElevatedCard(shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            ReportTotalRow("إجمالي المبيعات", CurrencyUtils.formatDualFromUsd(totalRevenueUsd, primaryCurrency, latestRate, numeralStyle), MaterialTheme.colorScheme.primary)
                            if (canViewCost) {
                                ReportTotalRow("تكلفة البضاعة المباعة", CurrencyUtils.formatDualFromUsd(totalCostUsd, primaryCurrency, latestRate, numeralStyle), MaterialTheme.colorScheme.onSurface)
                            }
                            if (canViewProfit) {
                                ReportTotalRow(
                                    "صافي ربح/خسارة المبيعات (${CurrencyUtils.formatPercent(overallPct, numeralStyle)})",
                                    CurrencyUtils.formatDualFromUsd(totalProfitUsd, primaryCurrency, latestRate, numeralStyle),
                                    if (totalProfitUsd >= 0) ProfitEmerald else LossCrimson
                                )
                            }
                            Spacer(Modifier.height(4.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                OutlinedButton(
                                    onClick = {
                                        val lines = rows.map { r ->
                                            val profText = if (canViewProfit) " | ربح: ${CurrencyUtils.formatAmount(r.profitUsd, CurrencyCode.USD, numeralStyle)}" else ""
                                            "${r.productName} (${r.categoryName}) | كمية: ${CurrencyUtils.formatQuantity(r.quantitySold, numeralStyle)} | مبيع: ${CurrencyUtils.formatAmount(r.revenueUsd, CurrencyCode.USD, numeralStyle)}$profText"
                                        }
                                        onExportPdf("تقرير ماذا أبيع وماذا أربح وماذا أخسر", lines.ifEmpty { listOf("لا توجد بيانات") })
                                    },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Default.PictureAsPdf, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("تصدير PDF")
                                }
                                Button(
                                    onClick = {
                                        val csvRows = rows.map { r ->
                                            "${r.productName},${r.categoryName},${r.quantitySold},${r.revenueUsd},${if (canViewCost) r.costUsd else 0.0},${if (canViewProfit) r.profitUsd else 0.0}"
                                        }
                                        onExportCsv(
                                            "almamo_profit_report_${System.currentTimeMillis()}.csv",
                                            "الصنف,الفئة,الكمية المباعة,المبيعات USD,التكلفة USD,الربح USD",
                                            csvRows
                                        )
                                    },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Default.TableChart, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("تصدير Excel")
                                }
                            }
                        }
                    }
                }

                if (rows.isEmpty()) {
                    item {
                        EmptyStateCard(
                            icon = Icons.Default.Analytics,
                            title = "لا توجد مبيعات في هذه الفترة",
                            subtitle = "غيّر الفلتر الزمني أو سجّل فواتير بيع لتظهر هنا."
                        )
                    }
                } else {
                    items(rows, key = { it.productId }) { r ->
                        val rowPct = CurrencyUtils.calculateProfitPercent(r.profitUsd, r.costUsd, r.revenueUsd, profitMode)
                        ElevatedCard(shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text(r.productName, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                                    Text(
                                        "الكمية: ${CurrencyUtils.formatQuantity(r.quantitySold, numeralStyle)}",
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                }
                                Text(r.categoryName, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text(
                                        "المبيع: ${CurrencyUtils.formatDualFromUsd(r.revenueUsd, primaryCurrency, latestRate, numeralStyle)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    if (canViewProfit) {
                                        val unitProfit = if (r.quantitySold > 0) r.profitUsd / r.quantitySold else 0.0
                                        Column(horizontalAlignment = Alignment.End) {
                                            Text(
                                                "الربح: ${CurrencyUtils.formatAmount(r.profitUsd, CurrencyCode.USD, numeralStyle)} (${CurrencyUtils.formatPercent(rowPct, numeralStyle)})",
                                                style = MaterialTheme.typography.bodySmall,
                                                fontWeight = FontWeight.Bold,
                                                color = if (r.profitUsd >= 0) ProfitEmerald else LossCrimson
                                            )
                                            Text(
                                                "الربح/وحدة: ${CurrencyUtils.formatAmount(unitProfit, CurrencyCode.USD, numeralStyle)}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        } else {
            // Exchange rate history
            Column(
                modifier = Modifier.fillMaxSize().padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (isAdmin) {
                    Button(
                        onClick = { showAddRateDialog = true },
                        modifier = Modifier.fillMaxWidth().height(48.dp)
                    ) {
                        Icon(Icons.Default.CurrencyExchange, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("تحديد / تحديث سعر الصرف اليومي")
                    }
                }

                if (state.exchangeRates.isEmpty()) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        EmptyStateCard(
                            icon = Icons.Default.CurrencyExchange,
                            title = "سجل أسعار الصرف فارغ",
                            subtitle = "كل سعر صرف يومي يُحفظ هنا مع تاريخه، وتحتفظ كل فاتورة بسعرها المثبت."
                        )
                    }
                } else {
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(state.exchangeRates, key = { it.id }) { rate ->
                            ElevatedCard(shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth()) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(14.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column {
                                        Text("التاريخ: ${rate.rateDate}", fontWeight = FontWeight.Bold)
                                        if (rate.note.isNotBlank()) {
                                            Text(rate.note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                    }
                                    Text(
                                        "1$ = ${CurrencyUtils.formatAmount(rate.rateSypPerUsd, CurrencyCode.SYP, numeralStyle)}",
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddRateDialog) {
        ExchangeRateEditDialog(
            currentRate = latestRate,
            onDismiss = { showAddRateDialog = false },
            onSave = { newRate, note ->
                onSaveExchangeRate(newRate, note)
                showAddRateDialog = false
            }
        )
    }
}

@Composable
private fun ReportTotalRow(label: String, value: String, color: androidx.compose.ui.graphics.Color) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold, color = color)
    }
}

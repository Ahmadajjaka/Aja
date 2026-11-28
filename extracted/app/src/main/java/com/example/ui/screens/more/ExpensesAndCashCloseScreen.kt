package com.example.ui.screens.more

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.data.local.DailySummaryEntity
import com.example.data.local.StoreMemberEntity
import com.example.domain.model.*
import com.example.ui.components.EmptyStateCard
import com.example.ui.theme.*
import com.example.ui.viewmodel.StoreDataState

@Composable
fun ExpensesAndCashCloseScreen(
    state: StoreDataState,
    member: StoreMemberEntity,
    metrics: DashboardMetrics,
    latestRate: Double,
    onAddExpense: (category: String, title: String, amount: Double, currency: CurrencyCode, receiptUri: String, note: String, entryType: ExpenseEntryType) -> Unit,
    onCloseDailyCash: (openingUsd: Double, countedUsd: Double) -> Unit
) {
    val isAdmin = member.role == "admin"
    val primaryCurrency = CurrencyCode.fromString(state.settings.primaryCurrency)
    val numeralStyle = NumeralStyle.fromString(state.settings.numeralStyle)

    var subTab by remember { mutableIntStateOf(0) } // 0=Expenses & Withdrawals, 1=CashClose & Monthly Balance
    var filterType by remember { mutableStateOf<ExpenseEntryType?>(null) }
    var showAddExpenseDialog by remember { mutableStateOf(false) }

    val filteredExpenses = remember(state.expenses, filterType) {
        if (filterType == null) state.expenses
        else state.expenses.filter { ExpenseEntryType.fromString(it.entryType) == filterType }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        TabRow(selectedTabIndex = subTab) {
            Tab(selected = subTab == 0, onClick = { subTab = 0 }, text = { Text("المصاريف والمسحوبات") })
            Tab(selected = subTab == 1, onClick = { subTab = 1 }, text = { Text("الصندوق والميزانية") })
        }

        if (subTab == 0) {
            Column(
                modifier = Modifier.fillMaxSize().padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (isAdmin) {
                    Button(
                        onClick = { showAddExpenseDialog = true },
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("add_expense_button")
                    ) {
                        Icon(Icons.Default.AddCard, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("تسجيل مصروف أو سحب شخصي")
                    }
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    ElevatedCard(shape = RoundedCornerShape(16.dp), modifier = Modifier.weight(1f)) {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("مصاريف المتجر (الشهر)", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(
                                CurrencyUtils.formatDualFromUsd(metrics.monthExpensesUsd, primaryCurrency, latestRate, numeralStyle),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = SafetyOrange
                            )
                        }
                    }
                    ElevatedCard(shape = RoundedCornerShape(16.dp), modifier = Modifier.weight(1f)) {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("سحوبات المالك (الشهر)", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(
                                CurrencyUtils.formatDualFromUsd(metrics.monthWithdrawalsUsd, primaryCurrency, latestRate, numeralStyle),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.secondary
                            )
                        }
                    }
                }

                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    item {
                        FilterChip(selected = filterType == null, onClick = { filterType = null }, label = { Text("الكل") })
                    }
                    item {
                        FilterChip(selected = filterType == ExpenseEntryType.EXPENSE, onClick = { filterType = ExpenseEntryType.EXPENSE }, label = { Text("مصاريف المتجر") })
                    }
                    item {
                        FilterChip(selected = filterType == ExpenseEntryType.OWNER_WITHDRAWAL, onClick = { filterType = ExpenseEntryType.OWNER_WITHDRAWAL }, label = { Text("سحب شخصي للمالك") })
                    }
                }

                if (filteredExpenses.isEmpty()) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        EmptyStateCard(
                            icon = Icons.Default.MoneyOff,
                            title = "لا توجد قيود مسجلة",
                            subtitle = "سجّل مصاريف المتجر (تُخصم من صافي الربح) أو المسحوبات الشخصية للمالك (تُخصم من الصندوق دون إفساد ربح البضاعة)."
                        )
                    }
                } else {
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(filteredExpenses, key = { it.id }) { exp ->
                            val isWithdrawal = ExpenseEntryType.fromString(exp.entryType) == ExpenseEntryType.OWNER_WITHDRAWAL
                            ElevatedCard(shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth()) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    if (exp.receiptUri.isNotBlank()) {
                                        AsyncImage(
                                            model = exp.receiptUri,
                                            contentDescription = "إيصال ${exp.title}",
                                            modifier = Modifier.size(52.dp).clip(RoundedCornerShape(10.dp)),
                                            contentScale = ContentScale.Crop
                                        )
                                    } else {
                                        Box(
                                            modifier = Modifier
                                                .size(46.dp)
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(if (isWithdrawal) WarningAmberContainer else OrangeContainer),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = if (isWithdrawal) Icons.Default.AccountBalanceWallet else Icons.Default.Receipt,
                                                contentDescription = null,
                                                tint = if (isWithdrawal) OnWarningAmberContainer else OnOrangeContainer
                                            )
                                        }
                                    }
                                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                            Text(exp.title, fontWeight = FontWeight.Bold)
                                            Surface(
                                                shape = RoundedCornerShape(6.dp),
                                                color = if (isWithdrawal) WarningAmberContainer else OrangeContainer
                                            ) {
                                                Text(
                                                    if (isWithdrawal) "سحب شخصي" else "مصروف",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = if (isWithdrawal) OnWarningAmberContainer else OnOrangeContainer,
                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                                                )
                                            }
                                        }
                                        Text(
                                            "${exp.category} • ${exp.expenseDate}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        if (exp.note.isNotBlank()) {
                                            Text(exp.note, style = MaterialTheme.typography.labelSmall)
                                        }
                                    }
                                    Text(
                                        CurrencyUtils.formatDualFromUsd(exp.amountUsd, primaryCurrency, exp.exchangeRateSnapshot, numeralStyle),
                                        fontWeight = FontWeight.Bold,
                                        color = LossCrimson,
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                }
                            }
                        }
                    }
                }
            }
        } else {
            val todayKey = CurrencyUtils.todayDateKey()
            val todaySum = state.dailySummaries.firstOrNull { it.dateKey == todayKey } ?: DailySummaryEntity(id = todayKey, dateKey = todayKey)
            val currentMonthKey = CurrencyUtils.monthKey()
            val monthSum = state.monthlySummaries.firstOrNull { it.monthKey == currentMonthKey }

            var openingText by remember(todaySum.openingCashUsd) {
                mutableStateOf(if (todaySum.openingCashUsd > 0) todaySum.openingCashUsd.toString() else "0")
            }
            var countedText by remember(todaySum.actualCashCountedUsd) {
                mutableStateOf(if (todaySum.actualCashCountedUsd > 0) todaySum.actualCashCountedUsd.toString() else "")
            }

            val openingVal = openingText.toDoubleOrNull() ?: 0.0
            val expectedDrawerUsd = openingVal + todaySum.cashReceivedUsd - todaySum.cashPaidOutUsd
            val countedVal = countedText.toDoubleOrNull()
            val drawerVariance = if (countedVal != null) countedVal - expectedDrawerUsd else 0.0

            val stockValueAtCostUsd = remember(state.products) {
                state.products.sumOf { it.quantity.coerceAtLeast(0.0) * it.weightedAvgCostUsd }
            }
            val netWorthUsd = expectedDrawerUsd.coerceAtLeast(0.0) + stockValueAtCostUsd + metrics.receivablesTotalUsd - metrics.payablesTotalUsd

            LazyColumn(
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                item {
                    ElevatedCard(shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Text("الإقفال اليومي ومطابقة الصندوق", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                Surface(
                                    color = if (todaySum.isClosed) ProfitEmeraldContainer else WarningAmberContainer,
                                    shape = RoundedCornerShape(8.dp)
                                ) {
                                    Text(
                                        if (todaySum.isClosed) "مقفل" else "مفتوح",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (todaySum.isClosed) OnProfitEmeraldContainer else OnWarningAmberContainer,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                }
                            }
                            SummaryLine("مبيعات اليوم", CurrencyUtils.formatDualFromUsd(todaySum.salesUsd, primaryCurrency, latestRate, numeralStyle))
                            SummaryLine("النقد المستلم اليوم", CurrencyUtils.formatDualFromUsd(todaySum.cashReceivedUsd, primaryCurrency, latestRate, numeralStyle))
                            SummaryLine("النقد المدفوع اليوم (مشتريات/مصاريف/سحب)", CurrencyUtils.formatDualFromUsd(todaySum.cashPaidOutUsd, primaryCurrency, latestRate, numeralStyle))
                            SummaryLine("سحوبات المالك اليوم", CurrencyUtils.formatDualFromUsd(metrics.todayWithdrawalsUsd, primaryCurrency, latestRate, numeralStyle), SafetyOrange)
                            HorizontalDivider()
                            SummaryLine(
                                "النقد المتوقع في الصندوق",
                                CurrencyUtils.formatDualFromUsd(expectedDrawerUsd, primaryCurrency, latestRate, numeralStyle),
                                highlight = MaterialTheme.colorScheme.primary
                            )

                            if (isAdmin) {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedTextField(
                                        value = openingText,
                                        onValueChange = { openingText = it },
                                        label = { Text("رصيد الافتتاح ($)") },
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                        singleLine = true,
                                        modifier = Modifier.weight(1f)
                                    )
                                    OutlinedTextField(
                                        value = countedText,
                                        onValueChange = { countedText = it },
                                        label = { Text("النقد المعدود فعلياً ($)") },
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                        singleLine = true,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                if (countedVal != null) {
                                    val varLabel = when {
                                        kotlin.math.abs(drawerVariance) < 0.01 -> "مطابق تماماً"
                                        drawerVariance > 0 -> "فائض (+${CurrencyUtils.formatAmount(drawerVariance, CurrencyCode.USD, numeralStyle)})"
                                        else -> "عجز (${CurrencyUtils.formatAmount(drawerVariance, CurrencyCode.USD, numeralStyle)})"
                                    }
                                    Text(
                                        "نتيجة المطابقة: $varLabel",
                                        fontWeight = FontWeight.Bold,
                                        color = if (drawerVariance < -0.01) LossCrimson else ProfitEmerald
                                    )
                                }
                                Button(
                                    onClick = { onCloseDailyCash(openingVal, countedVal ?: expectedDrawerUsd) },
                                    modifier = Modifier.fillMaxWidth().testTag("close_daily_cash_button")
                                ) {
                                    Icon(Icons.Default.LockClock, contentDescription = null)
                                    Spacer(Modifier.width(8.dp))
                                    Text("اعتماد الإقفال اليومي")
                                }
                            }
                        }
                    }
                }

                item {
                    ElevatedCard(shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("الملخص الشهري ($currentMonthKey)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            SummaryLine("مبيعات الشهر", CurrencyUtils.formatDualFromUsd(monthSum?.salesUsd ?: 0.0, primaryCurrency, latestRate, numeralStyle))
                            SummaryLine("مشتريات الشهر", CurrencyUtils.formatDualFromUsd(monthSum?.purchasesUsd ?: 0.0, primaryCurrency, latestRate, numeralStyle))
                            SummaryLine("إجمالي الربح", CurrencyUtils.formatDualFromUsd(monthSum?.grossProfitUsd ?: 0.0, primaryCurrency, latestRate, numeralStyle))
                            SummaryLine("مصاريف الشهر", CurrencyUtils.formatDualFromUsd(monthSum?.expensesUsd ?: 0.0, primaryCurrency, latestRate, numeralStyle))
                            SummaryLine("سحوبات المالك الشخصية", CurrencyUtils.formatDualFromUsd(metrics.monthWithdrawalsUsd, primaryCurrency, latestRate, numeralStyle), SafetyOrange)
                            SummaryLine("خسائر الجرد والتلف", CurrencyUtils.formatDualFromUsd(monthSum?.lossesUsd ?: 0.0, primaryCurrency, latestRate, numeralStyle))
                            HorizontalDivider()
                            val netMonth = monthSum?.netProfitUsd ?: 0.0
                            SummaryLine(
                                "صافي ربح الشهر",
                                CurrencyUtils.formatDualFromUsd(netMonth, primaryCurrency, latestRate, numeralStyle),
                                highlight = if (netMonth >= 0) ProfitEmerald else LossCrimson
                            )
                        }
                    }
                }

                item {
                    ElevatedCard(shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("الميزانية المبسطة للمتجر", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            SummaryLine("قيمة المخزون بسعر التكلفة", CurrencyUtils.formatDualFromUsd(stockValueAtCostUsd, primaryCurrency, latestRate, numeralStyle))
                            SummaryLine("ديون الزبائن (لك)", CurrencyUtils.formatDualFromUsd(metrics.receivablesTotalUsd, primaryCurrency, latestRate, numeralStyle), ProfitEmerald)
                            SummaryLine("النقد في الصندوق", CurrencyUtils.formatDualFromUsd(expectedDrawerUsd.coerceAtLeast(0.0), primaryCurrency, latestRate, numeralStyle))
                            SummaryLine("ديون الموردين (عليك)", CurrencyUtils.formatDualFromUsd(metrics.payablesTotalUsd, primaryCurrency, latestRate, numeralStyle), LossCrimson)
                            HorizontalDivider()
                            SummaryLine(
                                "صافي المركز المالي التقديري",
                                CurrencyUtils.formatDualFromUsd(netWorthUsd, primaryCurrency, latestRate, numeralStyle),
                                highlight = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }
        }
    }

    if (showAddExpenseDialog) {
        AddExpenseDialog(
            onDismiss = { showAddExpenseDialog = false },
            onSave = { cat, title, amount, curr, uri, note, entryType ->
                onAddExpense(cat, title, amount, curr, uri, note, entryType)
                showAddExpenseDialog = false
            }
        )
    }
}

@Composable
private fun SummaryLine(label: String, value: String, highlight: androidx.compose.ui.graphics.Color? = null) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(
            value,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.Bold,
            color = highlight ?: MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
private fun AddExpenseDialog(
    onDismiss: () -> Unit,
    onSave: (String, String, Double, CurrencyCode, String, String, ExpenseEntryType) -> Unit
) {
    var entryType by remember { mutableStateOf(ExpenseEntryType.EXPENSE) }
    val expenseCategories = listOf("إيجار", "كهرباء", "رواتب", "نقل", "صيانة", "أخرى")
    val withdrawalCategories = listOf("سحب شخصي يومي", "عائلة / شخصي", "سلفة مالك", "أخرى")
    val categories = if (entryType == ExpenseEntryType.OWNER_WITHDRAWAL) withdrawalCategories else expenseCategories

    var category by remember(entryType) { mutableStateOf(categories.first()) }
    var title by remember { mutableStateOf("") }
    var amountText by remember { mutableStateOf("") }
    var currency by remember { mutableStateOf(CurrencyCode.SYP) }
    var note by remember { mutableStateOf("") }
    var receiptUri by remember { mutableStateOf("") }

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) receiptUri = uri.toString()
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (entryType == ExpenseEntryType.OWNER_WITHDRAWAL) "تسجيل سحب شخصي" else "تسجيل مصروف متجر") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ExpenseEntryType.entries.forEach { type ->
                        FilterChip(
                            selected = entryType == type,
                            onClick = { entryType = type },
                            label = { Text(type.labelAr) }
                        )
                    }
                }
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(categories) { cat ->
                        FilterChip(selected = category == cat, onClick = { category = cat }, label = { Text(cat) })
                    }
                }
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text(if (entryType == ExpenseEntryType.OWNER_WITHDRAWAL) "بيان السحب *" else "بيان المصروف *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("expense_title_input")
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = amountText,
                        onValueChange = { amountText = it },
                        label = { Text("المبلغ *") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f).testTag("expense_amount_input")
                    )
                    CurrencyCode.entries.forEach { c ->
                        FilterChip(selected = currency == c, onClick = { currency = c }, label = { Text(c.code) })
                    }
                }
                OutlinedTextField(value = note, onValueChange = { note = it }, label = { Text("ملاحظة") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedButton(
                    onClick = {
                        photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.AddAPhoto, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(if (receiptUri.isBlank()) "إرفاق صورة الإيصال (اختياري)" else "تم إرفاق صورة الإيصال ✓")
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(category, title.trim(), amountText.toDoubleOrNull() ?: 0.0, currency, receiptUri, note.trim(), entryType)
                },
                enabled = title.isNotBlank() && (amountText.toDoubleOrNull() ?: 0.0) > 0.0,
                modifier = Modifier.testTag("save_expense_confirm_button")
            ) { Text("حفظ") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("إلغاء") } }
    )
}

package com.example.ui.screens.more

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForwardIos
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.local.StoreMemberEntity
import com.example.domain.model.DashboardMetrics
import com.example.ui.theme.*
import com.example.ui.viewmodel.MainViewModel
import com.example.ui.viewmodel.StoreDataState

enum class MoreDestination(val titleAr: String) {
    HUB("المزيد والإدارة"),
    CUSTOMERS_DEBTS("الزبائن والموردون والديون"),
    EXPENSES_CASH("المصاريف والإقفال اليومي"),
    REPORTS("ماذا أبيع وماذا أربح وماذا أخسر"),
    EXCHANGE_RATES("سجل أسعار الصرف"),
    WORKERS_AUDIT("العمال وسجل المراقبة"),
    GOOGLE_DRIVE_BACKUP("النسخ الاحتياطي السحابي (Google Drive)"),
    SETTINGS("الإعدادات والطباعة والنسخ الاحتياطي")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MoreHubScreen(
    currentDest: MoreDestination,
    onNavigate: (MoreDestination) -> Unit,
    state: StoreDataState,
    metrics: DashboardMetrics,
    member: StoreMemberEntity,
    viewModel: MainViewModel
) {
    val isAdmin = member.role == "admin"
    val canViewReports = isAdmin || member.canViewReports
    val storageStats by viewModel.storageStats.collectAsState()

    if (currentDest != MoreDestination.HUB) {
        BackHandler { onNavigate(MoreDestination.HUB) }
    }

    Scaffold(
        topBar = {
            if (currentDest != MoreDestination.HUB) {
                TopAppBar(
                    title = { Text(currentDest.titleAr, fontWeight = FontWeight.Bold) },
                    navigationIcon = {
                        IconButton(onClick = { onNavigate(MoreDestination.HUB) }) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "رجوع")
                        }
                    }
                )
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .background(MaterialTheme.colorScheme.background)
        ) {
            when (currentDest) {
                MoreDestination.HUB -> {
                    LazyColumn(
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        item {
                            Text(
                                "إدارة المتجر والحسابات",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        item {
                            MoreMenuCard(
                                icon = Icons.Default.People,
                                title = "الزبائن والموردون والديون (لي وعليّ)",
                                subtitle = "كشوف الحسابات، حدود الائتمان، تسديد الدفعات الجزئية، ومشاركة PDF",
                                accent = MaterialTheme.colorScheme.primary,
                                onClick = { onNavigate(MoreDestination.CUSTOMERS_DEBTS) }
                            )
                        }
                        if (isAdmin || canViewReports) {
                            item {
                                MoreMenuCard(
                                    icon = Icons.Default.PointOfSale,
                                    title = "المصاريف والإقفال اليومي والميزانية",
                                    subtitle = "مصروفات المتجر، مطابقة الصندوق اليومي، والملخص الشهري",
                                    accent = SafetyOrange,
                                    onClick = { onNavigate(MoreDestination.EXPENSES_CASH) }
                                )
                            }
                            item {
                                MoreMenuCard(
                                    icon = Icons.Default.Analytics,
                                    title = "تقرير: ماذا أبيع وماذا أربح وماذا أخسر",
                                    subtitle = "الأرباح التفصيلية لكل صنف وعامل وتصدير PDF / Excel",
                                    accent = ProfitEmerald,
                                    onClick = { onNavigate(MoreDestination.REPORTS) }
                                )
                            }
                        }
                        item {
                            MoreMenuCard(
                                icon = Icons.Default.CurrencyExchange,
                                title = "سجل أسعار الصرف (USD / SYP)",
                                subtitle = "متابعة تغيّر سعر الصرف اليومي وتاريخ الفواتير",
                                accent = IndigoPrimary,
                                onClick = { onNavigate(MoreDestination.EXCHANGE_RATES) }
                            )
                        }
                        if (isAdmin) {
                            item {
                                MoreMenuCard(
                                    icon = Icons.Default.AdminPanelSettings,
                                    title = "إدارة العمال والدعوات وسجل النشاط",
                                    subtitle = "إصدار أكواد الدعوة، التحكم بصلاحيات العمال، ومراقبة كل حركة",
                                    accent = LossCrimson,
                                    onClick = { onNavigate(MoreDestination.WORKERS_AUDIT) }
                                )
                            }
                            item {
                                MoreMenuCard(
                                    icon = Icons.Default.CloudUpload,
                                    title = "النسخ الاحتياطي السحابي المشفّر (Google Drive)",
                                    subtitle = "حساب Drive ثانٍ مستقل، تشفير AES-256-GCM، جدولة يومية، واستعادة ذرية",
                                    accent = ProfitEmerald,
                                    onClick = { onNavigate(MoreDestination.GOOGLE_DRIVE_BACKUP) }
                                )
                            }
                        }
                        item {
                            MoreMenuCard(
                                icon = Icons.Default.Settings,
                                title = "الإعدادات، الطابعة الحرارية، والنسخ الاحتياطي",
                                subtitle = "ESC/POS 58/80mm، قفل PIN والبصمة، المزامنة، وضغط البيانات",
                                accent = MaterialTheme.colorScheme.onSurfaceVariant,
                                onClick = { onNavigate(MoreDestination.SETTINGS) }
                            )
                        }
                    }
                }
                MoreDestination.CUSTOMERS_DEBTS -> {
                    CustomersSuppliersDebtsScreen(
                        state = state,
                        member = member,
                        latestRate = metrics.latestRateSypPerUsd,
                        onSaveCustomer = viewModel::saveCustomer,
                        onSaveSupplier = viewModel::saveSupplier,
                        onRecordDebtPayment = viewModel::recordDebtPayment,
                        onExportPdf = viewModel::exportReportPdfAndShare
                    )
                }
                MoreDestination.EXPENSES_CASH -> {
                    ExpensesAndCashCloseScreen(
                        state = state,
                        member = member,
                        metrics = metrics,
                        latestRate = metrics.latestRateSypPerUsd,
                        onAddExpense = viewModel::addExpense,
                        onCloseDailyCash = viewModel::closeDailyCash
                    )
                }
                MoreDestination.REPORTS -> {
                    ReportsAndExchangeScreen(
                        initialTab = 0,
                        state = state,
                        member = member,
                        latestRate = metrics.latestRateSypPerUsd,
                        onSaveExchangeRate = viewModel::saveExchangeRate,
                        onExportPdf = viewModel::exportReportPdfAndShare,
                        onExportCsv = viewModel::exportReportCsvAndShare
                    )
                }
                MoreDestination.EXCHANGE_RATES -> {
                    ReportsAndExchangeScreen(
                        initialTab = 1,
                        state = state,
                        member = member,
                        latestRate = metrics.latestRateSypPerUsd,
                        onSaveExchangeRate = viewModel::saveExchangeRate,
                        onExportPdf = viewModel::exportReportPdfAndShare,
                        onExportCsv = viewModel::exportReportCsvAndShare
                    )
                }
                MoreDestination.WORKERS_AUDIT -> {
                    WorkersAndAuditScreen(
                        state = state,
                        member = member,
                        onCreateInvite = viewModel::createWorkerInvite,
                        onRefreshMembers = viewModel::refreshRemoteMembers,
                        onUpdateWorker = viewModel::updateWorkerMember,
                        onRevokeWorker = viewModel::revokeWorker
                    )
                }
                MoreDestination.GOOGLE_DRIVE_BACKUP -> {
                    GoogleDriveBackupScreen(
                        state = state,
                        member = member,
                        viewModel = viewModel
                    )
                }
                MoreDestination.SETTINGS -> {
                    SettingsAndStorageScreen(
                        state = state,
                        member = member,
                        storageStats = storageStats,
                        pairedBluetoothPrintersProvider = viewModel.escPosPrinter::listPairedBluetoothPrinters,
                        onSaveSettings = viewModel::saveSettings,
                        onUpdatePrinterConfig = viewModel::updatePrinterConfig,
                        onTestThermalPrint = viewModel::testThermalPrint,
                        onSetThemePalette = viewModel::setThemePalette,
                        onSetPinLock = viewModel::setPinLock,
                        onSetBiometric = viewModel::setBiometricEnabled,
                        onSyncNow = { viewModel.syncNow(silent = false) },
                        onOpenCloudBackup = { onNavigate(MoreDestination.GOOGLE_DRIVE_BACKUP) },
                        onShareBackup = viewModel::createAndShareBackup,
                        onExportBackupUri = viewModel::exportBackupToUri,
                        onRestoreBackupUri = viewModel::restoreBackupFromUri,
                        onCompressAndClean = viewModel::compressAndCleanData,
                        onRefreshStorageStats = viewModel::refreshStorageStats,
                        onSignOut = viewModel::signOut
                    )
                }
            }
        }
    }
}

@Composable
private fun MoreMenuCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    accent: Color,
    onClick: () -> Unit
) {
    ElevatedCard(
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth().clickable { onClick() }
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(accent.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = title, tint = accent)
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Icon(Icons.AutoMirrored.Filled.ArrowForwardIos, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

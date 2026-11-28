package com.example

import android.os.Bundle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.local.InvoiceEntity
import com.example.data.remote.MembershipResolution
import com.example.domain.model.AppThemePalette
import com.example.domain.model.CurrencyCode
import com.example.domain.model.CurrencyUtils
import com.example.domain.model.InvoiceType
import com.example.domain.model.NumeralStyle
import com.example.ui.components.QuickSaleDialog
import com.example.ui.screens.auth.*
import com.example.ui.screens.home.DashboardScreen
import com.example.ui.screens.inventory.InventoryScreen
import com.example.ui.screens.invoices.InvoicesScreen
import com.example.ui.screens.more.MoreDestination
import com.example.ui.screens.more.MoreHubScreen
import com.example.ui.screens.pos.PosScreen
import com.example.ui.theme.AlMamoColors
import com.example.ui.theme.AlMamoTheme
import com.example.ui.viewmodel.LoginViewModel
import com.example.ui.viewmodel.MainViewModel

enum class MainTab(
    val labelAr: String,
    val icon: ImageVector,
    val tag: String
) {
    HOME("الرئيسية", Icons.Default.Dashboard, "nav_home"),
    POS("البيع", Icons.Default.PointOfSale, "nav_pos"),
    INVENTORY("المخزون", Icons.Default.Inventory2, "nav_inventory"),
    INVOICES("الفواتير", Icons.Default.ReceiptLong, "nav_invoices"),
    MORE("المزيد", Icons.Default.Menu, "nav_more")
}

class MainActivity : FragmentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        val splashScreen = installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val app = application as AlMamoApp
        val container = app.container
        splashScreen.setKeepOnScreenCondition { !app.isWarmupComplete.value }

        setContent {
            val themePalette by container.preferences.themePalette.collectAsStateWithLifecycle(
                initialValue = AppThemePalette.DAYLIGHT_SLATE
            )
            val loginViewModel: LoginViewModel = viewModel(
                factory = LoginViewModel.factory(container.authRepository)
            )
            val loginState by loginViewModel.uiState.collectAsStateWithLifecycle()
            var splashFinished by remember { mutableStateOf(false) }

            AlMamoTheme(palette = themePalette) {
                if (!splashFinished) {
                    BrandedSplashOverlay(onFinished = { splashFinished = true })
                } else {
                    val user = loginState.currentUser
                    if (user == null) {
                        AuthScreen(loginViewModel = loginViewModel)
                    } else {
                        key(user.uid) {
                            val mainViewModel: MainViewModel = viewModel(
                                key = user.uid,
                                factory = MainViewModel.factory(user.uid, container)
                            )
                            AuthenticatedRoot(
                                userEmail = user.email.orEmpty(),
                                viewModel = mainViewModel
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AuthenticatedRoot(
    userEmail: String,
    viewModel: MainViewModel
) {
    val membership by viewModel.membership.collectAsStateWithLifecycle()
    val isLocked by viewModel.isLocked.collectAsStateWithLifecycle()
    val storeState by viewModel.storeState.collectAsStateWithLifecycle()
    val metrics by viewModel.dashboardMetrics.collectAsStateWithLifecycle()
    val cartLines by viewModel.cartLines.collectAsStateWithLifecycle()
    val isSyncing by viewModel.isSyncing.collectAsStateWithLifecycle()
    val isJoiningInvite by viewModel.isJoiningInvite.collectAsStateWithLifecycle()
    val inviteJoinError by viewModel.inviteJoinError.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(Unit) {
        viewModel.snackbarMessage.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    when (val res = membership) {
        is MembershipResolution.Loading -> {
            Scaffold(snackbarHost = { SnackbarHost(snackbarHostState) }) { innerPadding ->
                Box(
                    modifier = Modifier.fillMaxSize().padding(innerPadding),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        CircularProgressIndicator()
                        Text("جاري التحقق من عضوية المتجر...")
                    }
                }
            }
        }
        is MembershipResolution.NeedsInviteCode -> {
            WorkerInviteJoinScreen(
                userEmail = userEmail,
                isLoading = isJoiningInvite,
                errorMessage = inviteJoinError,
                onClearError = viewModel::clearInviteJoinError,
                onSubmitInviteCode = viewModel::joinWithInviteCode,
                onSignOut = viewModel::signOut
            )
        }
        is MembershipResolution.Suspended -> {
            SuspendedAccountScreen(
                reason = res.reason,
                onRetry = viewModel::resolveSession,
                onSignOut = viewModel::signOut
            )
        }
        is MembershipResolution.Error -> {
            SuspendedAccountScreen(
                reason = res.message,
                onRetry = viewModel::resolveSession,
                onSignOut = viewModel::signOut
            )
        }
        is MembershipResolution.Active -> {
            if (isLocked && storeState.hasPinLock) {
                PinLockScreen(
                    biometricEnabled = storeState.biometricEnabled,
                    onVerifyPin = viewModel::unlockWithPin,
                    onBiometricUnlocked = viewModel::unlockViaBiometric
                )
            } else {
                val member = res.member
                val isAdmin = member.role == "admin"
                val canViewReports = isAdmin || member.canViewReports

                var selectedTab by remember { mutableStateOf(MainTab.HOME) }
                var moreDestination by remember { mutableStateOf(MoreDestination.HUB) }
                var triggerAddProduct by remember { mutableStateOf(false) }
                var triggerInvoiceType by remember { mutableStateOf<InvoiceType?>(null) }
                var showQuickSaleDialog by remember { mutableStateOf(false) }
                var completedQuickSaleInvoice by remember { mutableStateOf<InvoiceEntity?>(null) }

                if (selectedTab != MainTab.HOME && (selectedTab != MainTab.MORE || moreDestination == MoreDestination.HUB)) {
                    BackHandler { selectedTab = MainTab.HOME }
                }

                val ext = AlMamoColors.current

                BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                    val useRail = maxWidth >= 600.dp

                    Scaffold(
                        snackbarHost = { SnackbarHost(snackbarHostState) },
                        bottomBar = {
                            if (!useRail) {
                                NavigationBar(
                                    containerColor = ext.navBarContainer,
                                    tonalElevation = 4.dp
                                ) {
                                    MainTab.entries.forEach { tab ->
                                        NavigationBarItem(
                                            selected = selectedTab == tab,
                                            onClick = {
                                                if (tab == MainTab.MORE && selectedTab == MainTab.MORE) {
                                                    moreDestination = MoreDestination.HUB
                                                } else {
                                                    selectedTab = tab
                                                }
                                            },
                                            colors = NavigationBarItemDefaults.colors(
                                                selectedIconColor = ext.navBarActive,
                                                selectedTextColor = ext.navBarActive,
                                                indicatorColor = ext.navBarActive.copy(alpha = 0.16f),
                                                unselectedIconColor = ext.navBarInactive,
                                                unselectedTextColor = ext.navBarInactive
                                            ),
                                            icon = { Icon(tab.icon, contentDescription = tab.labelAr) },
                                            label = { Text(tab.labelAr) },
                                            modifier = Modifier.testTag(tab.tag)
                                        )
                                    }
                                }
                            }
                        }
                    ) { innerPadding ->
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(innerPadding)
                        ) {
                            if (useRail) {
                                NavigationRail(containerColor = ext.navBarContainer) {
                                    Spacer(Modifier.height(12.dp))
                                    MainTab.entries.forEach { tab ->
                                        NavigationRailItem(
                                            selected = selectedTab == tab,
                                            onClick = {
                                                if (tab == MainTab.MORE && selectedTab == MainTab.MORE) {
                                                    moreDestination = MoreDestination.HUB
                                                } else {
                                                    selectedTab = tab
                                                }
                                            },
                                            colors = NavigationRailItemDefaults.colors(
                                                selectedIconColor = ext.navBarActive,
                                                selectedTextColor = ext.navBarActive,
                                                indicatorColor = ext.navBarActive.copy(alpha = 0.16f),
                                                unselectedIconColor = ext.navBarInactive,
                                                unselectedTextColor = ext.navBarInactive
                                            ),
                                            icon = { Icon(tab.icon, contentDescription = tab.labelAr) },
                                            label = { Text(tab.labelAr) },
                                            modifier = Modifier.testTag(tab.tag)
                                        )
                                    }
                                }
                            }

                            Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                                when (selectedTab) {
                                    MainTab.HOME -> {
                                        DashboardScreen(
                                            state = storeState,
                                            metrics = metrics,
                                            member = member,
                                            isSyncing = isSyncing,
                                            onSyncNow = { viewModel.syncNow(silent = false) },
                                            onSaveExchangeRate = viewModel::saveExchangeRate,
                                            onSetThemePalette = viewModel::setThemePalette,
                                            onOpenQuickPos = { showQuickSaleDialog = true },
                                            onOpenPurchases = {
                                                triggerInvoiceType = if (isAdmin) InvoiceType.PURCHASE else null
                                                selectedTab = MainTab.INVOICES
                                            },
                                            onOpenAddProduct = {
                                                triggerAddProduct = true
                                                selectedTab = MainTab.INVENTORY
                                            },
                                            onOpenReports = {
                                                if (canViewReports) {
                                                    selectedTab = MainTab.MORE
                                                    moreDestination = MoreDestination.REPORTS
                                                }
                                            },
                                            onOpenInventory = { selectedTab = MainTab.INVENTORY },
                                            onOpenSettings = {
                                                selectedTab = MainTab.MORE
                                                moreDestination = MoreDestination.SETTINGS
                                            }
                                        )
                                    }
                                    MainTab.POS -> {
                                        PosScreen(
                                            state = storeState,
                                            member = member,
                                            cartLines = cartLines,
                                            latestRate = metrics.latestRateSypPerUsd,
                                            onAddToCart = viewModel::addToCart,
                                            onBarcodeScanned = viewModel::addProductByBarcode,
                                            onUpdateCartLine = viewModel::updateCartLine,
                                            onClearCart = viewModel::clearCart,
                                            onCheckout = viewModel::checkoutInvoice,
                                            onSharePdf = viewModel::shareInvoicePdf
                                        )
                                    }
                                    MainTab.INVENTORY -> {
                                        InventoryScreen(
                                            state = storeState,
                                            member = member,
                                            latestRate = metrics.latestRateSypPerUsd,
                                            onSaveProduct = viewModel::saveProduct,
                                            onSaveCategory = viewModel::saveCategory,
                                            onBulkReprice = viewModel::bulkReprice,
                                            onStocktake = viewModel::recordStocktake,
                                            onImportCsv = viewModel::importCsvProducts,
                                            initialOpenAddProduct = triggerAddProduct,
                                            onConsumeQuickTrigger = { triggerAddProduct = false }
                                        )
                                    }
                                    MainTab.INVOICES -> {
                                        InvoicesScreen(
                                            state = storeState,
                                            member = member,
                                            latestRate = metrics.latestRateSypPerUsd,
                                            onCreatePurchaseOrReturn = { type, lines, partyId, partyName, payMethod, curr, paid, notes ->
                                                viewModel.checkoutInvoice(
                                                    invoiceType = type,
                                                    lines = lines,
                                                    partyId = partyId,
                                                    partyName = partyName,
                                                    paymentMethod = payMethod,
                                                    invoiceCurrency = curr,
                                                    discountInCurrency = 0.0,
                                                    paidInCurrency = paid,
                                                    dueDate = "",
                                                    notes = notes,
                                                    shouldPrintAfter = false
                                                )
                                            },
                                            onPrintInvoice = viewModel::printInvoiceAuto,
                                            onShareInvoicePdf = viewModel::shareInvoicePdf,
                                            onCancelInvoice = viewModel::cancelInvoice,
                                            initialCreateType = triggerInvoiceType,
                                            onConsumeQuickTrigger = { triggerInvoiceType = null }
                                        )
                                    }
                                    MainTab.MORE -> {
                                        MoreHubScreen(
                                            currentDest = moreDestination,
                                            onNavigate = { moreDestination = it },
                                            state = storeState,
                                            metrics = metrics,
                                            member = member,
                                            viewModel = viewModel
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (showQuickSaleDialog) {
                        QuickSaleDialog(
                            state = storeState,
                            cartLines = cartLines,
                            latestRate = metrics.latestRateSypPerUsd,
                            onAddToCart = viewModel::addToCart,
                            onBarcodeScanned = viewModel::addProductByBarcode,
                            onUpdateCartLine = viewModel::updateCartLine,
                            onClearCart = viewModel::clearCart,
                            onDismiss = { showQuickSaleDialog = false },
                            onCheckout = viewModel::checkoutInvoice,
                            onSharePdf = viewModel::shareInvoicePdf,
                            onCompletedShowInvoice = { inv -> completedQuickSaleInvoice = inv }
                        )
                    }

                    completedQuickSaleInvoice?.let { inv ->
                        val defaultCurr = CurrencyCode.fromString(storeState.settings.primaryCurrency)
                        val numeralStyle = NumeralStyle.fromString(storeState.settings.numeralStyle)
                        AlertDialog(
                            onDismissRequest = { completedQuickSaleInvoice = null },
                            title = { Text("تم إدراج الفاتورة #${inv.invoiceNumber}") },
                            text = {
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text("الزبون: ${inv.partyName}")
                                    Text(
                                        "الإجمالي: ${CurrencyUtils.formatDualFromUsd(inv.totalUsd, defaultCurr, inv.exchangeRateSnapshot, numeralStyle)}",
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            },
                            confirmButton = {
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    FilledTonalButton(onClick = {
                                        viewModel.shareInvoicePdf(inv)
                                        completedQuickSaleInvoice = null
                                    }) { Text("PDF") }
                                    Button(onClick = {
                                        viewModel.printInvoiceAuto(inv)
                                        completedQuickSaleInvoice = null
                                    }) { Text("طباعة") }
                                }
                            },
                            dismissButton = {
                                TextButton(onClick = { completedQuickSaleInvoice = null }) { Text("إغلاق") }
                            }
                        )
                    }
                }
            }
        }
    }
}

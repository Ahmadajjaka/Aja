package com.example.ui.screens.more

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.data.local.StoreMemberEntity
import com.example.data.local.StoreSettingsEntity
import com.example.data.preferences.PrinterConfig
import com.example.domain.model.*
import com.example.ui.components.paletteSwatchColors
import com.example.ui.theme.*
import com.example.ui.viewmodel.StoreDataState
import com.example.utils.StorageStats

@Composable
fun SettingsAndStorageScreen(
    state: StoreDataState,
    member: StoreMemberEntity,
    storageStats: StorageStats?,
    pairedBluetoothPrintersProvider: () -> List<Pair<String, String>>,
    onSaveSettings: (StoreSettingsEntity) -> Unit,
    onUpdatePrinterConfig: (PrinterConfig) -> Unit,
    onTestThermalPrint: () -> Unit,
    onSetThemePalette: (AppThemePalette) -> Unit,
    onSetPinLock: (String?) -> Unit,
    onSetBiometric: (Boolean) -> Unit,
    onSyncNow: () -> Unit,
    onOpenCloudBackup: () -> Unit = {},
    onShareBackup: () -> Unit,
    onExportBackupUri: (Uri) -> Unit,
    onRestoreBackupUri: (Uri) -> Unit,
    onCompressAndClean: () -> Unit,
    onRefreshStorageStats: () -> Unit,
    onSignOut: () -> Unit
) {
    val context = LocalContext.current
    val isAdmin = member.role == "admin"
    val numeralStyle = NumeralStyle.fromString(state.settings.numeralStyle)

    var storeName by remember(state.settings.storeName) { mutableStateOf(state.settings.storeName) }
    var ownerName by remember(state.settings.ownerName) { mutableStateOf(state.settings.ownerName) }
    var phone by remember(state.settings.phone) { mutableStateOf(state.settings.phone) }
    var address by remember(state.settings.address) { mutableStateOf(state.settings.address) }
    var footer by remember(state.settings.receiptFooter) { mutableStateOf(state.settings.receiptFooter) }
    var primaryCurrency by remember(state.settings.primaryCurrency) { mutableStateOf(CurrencyCode.fromString(state.settings.primaryCurrency)) }
    var chosenNumeralStyle by remember(state.settings.numeralStyle) { mutableStateOf(NumeralStyle.fromString(state.settings.numeralStyle)) }
    var profitMode by remember(state.settings.profitPercentMode) { mutableStateOf(ProfitPercentMode.fromString(state.settings.profitPercentMode)) }
    var archiveDaysText by remember(state.settings.archiveAfterDays) { mutableStateOf(state.settings.archiveAfterDays.toString()) }

    var printerMode by remember(state.printerConfig.mode) { mutableStateOf(state.printerConfig.mode) }
    var paperWidth by remember(state.printerConfig.paperWidthMm) { mutableIntStateOf(state.printerConfig.paperWidthMm) }
    var wifiIp by remember(state.printerConfig.wifiIp) { mutableStateOf(state.printerConfig.wifiIp) }
    var wifiPortText by remember(state.printerConfig.wifiPort) { mutableStateOf(state.printerConfig.wifiPort.toString()) }
    var btAddress by remember(state.printerConfig.bluetoothAddress) { mutableStateOf(state.printerConfig.bluetoothAddress) }
    var btName by remember(state.printerConfig.bluetoothName) { mutableStateOf(state.printerConfig.bluetoothName) }
    var btDevices by remember { mutableStateOf<List<Pair<String, String>>>(emptyList()) }

    var showPinDialog by remember { mutableStateOf(false) }

    val btPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            btDevices = pairedBluetoothPrintersProvider()
        }
    }

    val exportBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) onExportBackupUri(uri)
    }

    val restoreBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) onRestoreBackupUri(uri)
    }

    LaunchedEffect(Unit) {
        onRefreshStorageStats()
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        if (isAdmin) {
            item {
                ElevatedCard(shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("إعدادات المتجر والعملة", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        OutlinedTextField(value = storeName, onValueChange = { storeName = it }, label = { Text("اسم المتجر") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(value = ownerName, onValueChange = { ownerName = it }, label = { Text("اسم المدير") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(value = phone, onValueChange = { phone = it }, label = { Text("هاتف المتجر") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(value = address, onValueChange = { address = it }, label = { Text("العنوان") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(value = footer, onValueChange = { footer = it }, label = { Text("تذييل الفاتورة") }, singleLine = true, modifier = Modifier.fillMaxWidth())

                        Text("العملة الرئيسية للعرض", style = MaterialTheme.typography.labelMedium)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            CurrencyCode.entries.forEach { c ->
                                FilterChip(selected = primaryCurrency == c, onClick = { primaryCurrency = c }, label = { Text("${c.code} (${c.symbolAr})") })
                            }
                        }

                        Text("نمط الأرقام", style = MaterialTheme.typography.labelMedium)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(selected = chosenNumeralStyle == NumeralStyle.LATIN, onClick = { chosenNumeralStyle = NumeralStyle.LATIN }, label = { Text("إنكليزية (1,250)") })
                            FilterChip(selected = chosenNumeralStyle == NumeralStyle.ARABIC, onClick = { chosenNumeralStyle = NumeralStyle.ARABIC }, label = { Text("عربية (١٬٢٥٠)") })
                        }

                        Text("طريقة حساب نسبة الربح", style = MaterialTheme.typography.labelMedium)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(selected = profitMode == ProfitPercentMode.MARKUP_ON_COST, onClick = { profitMode = ProfitPercentMode.MARKUP_ON_COST }, label = { Text("على التكلفة") })
                            FilterChip(selected = profitMode == ProfitPercentMode.MARGIN_ON_SALE, onClick = { profitMode = ProfitPercentMode.MARGIN_ON_SALE }, label = { Text("من سعر البيع") })
                        }

                        OutlinedTextField(
                            value = archiveDaysText,
                            onValueChange = { archiveDaysText = it },
                            label = { Text("أرشفة الفواتير الأقدم من (يوم)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )

                        Button(
                            onClick = {
                                onSaveSettings(
                                    state.settings.copy(
                                        storeName = storeName.trim().ifBlank { "متجر خردوات المامو" },
                                        ownerName = ownerName.trim().ifBlank { "أحمد نوار المامو" },
                                        phone = phone.trim(),
                                        address = address.trim(),
                                        receiptFooter = footer.trim(),
                                        primaryCurrency = primaryCurrency.name,
                                        numeralStyle = chosenNumeralStyle.name,
                                        profitPercentMode = profitMode.name,
                                        archiveAfterDays = (archiveDaysText.toIntOrNull() ?: 180).coerceIn(30, 3650)
                                    )
                                )
                            },
                            modifier = Modifier.fillMaxWidth().testTag("save_settings_button")
                        ) {
                            Text("حفظ إعدادات المتجر")
                        }
                    }
                }
            }
        }

        // Printer Settings
        item {
            ElevatedCard(shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("إعدادات الطباعة (حراري ESC/POS و A4)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(
                            "A4_PDF" to "A4 عادية / PDF",
                            "THERMAL_WIFI" to "حرارية WiFi",
                            "THERMAL_BT" to "حرارية بلوتوث",
                            "THERMAL_USB" to "حرارية USB"
                        ).forEach { (modeKey, label) ->
                            item {
                                FilterChip(selected = printerMode == modeKey, onClick = { printerMode = modeKey }, label = { Text(label) })
                            }
                        }
                    }

                    if (printerMode != "A4_PDF") {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(selected = paperWidth == 58, onClick = { paperWidth = 58 }, label = { Text("ورق 58mm") })
                            FilterChip(selected = paperWidth == 80, onClick = { paperWidth = 80 }, label = { Text("ورق 80mm") })
                        }
                    }

                    if (printerMode == "THERMAL_WIFI") {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(value = wifiIp, onValueChange = { wifiIp = it }, label = { Text("عنوان IP") }, singleLine = true, modifier = Modifier.weight(2f))
                            OutlinedTextField(value = wifiPortText, onValueChange = { wifiPortText = it }, label = { Text("المنفذ") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true, modifier = Modifier.weight(1f))
                        }
                    }

                    if (printerMode == "THERMAL_BT") {
                        Text(
                            if (btName.isNotBlank()) "الطابعة المختارة: $btName ($btAddress)" else "لم يتم اختيار طابعة بلوتوث بعد",
                            style = MaterialTheme.typography.bodySmall
                        )
                        OutlinedButton(
                            onClick = {
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                                    ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED
                                ) {
                                    btPermissionLauncher.launch(Manifest.permission.BLUETOOTH_CONNECT)
                                } else {
                                    btDevices = pairedBluetoothPrintersProvider()
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Default.BluetoothSearching, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text("جلب طابعات البلوتوث المقترنة")
                        }
                        if (btDevices.isNotEmpty()) {
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(btDevices) { (name, addr) ->
                                    FilterChip(
                                        selected = btAddress == addr,
                                        onClick = { btName = name; btAddress = addr },
                                        label = { Text(name) }
                                    )
                                }
                            }
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        Button(
                            onClick = {
                                onUpdatePrinterConfig(
                                    PrinterConfig(
                                        mode = printerMode,
                                        paperWidthMm = paperWidth,
                                        wifiIp = wifiIp.trim(),
                                        wifiPort = wifiPortText.toIntOrNull() ?: 9100,
                                        bluetoothAddress = btAddress,
                                        bluetoothName = btName
                                    )
                                )
                            },
                            modifier = Modifier.weight(1f)
                        ) { Text("حفظ الطابعة") }

                        if (printerMode != "A4_PDF") {
                            OutlinedButton(onClick = onTestThermalPrint, modifier = Modifier.weight(1f)) {
                                Text("اختبار طباعة")
                            }
                        }
                    }
                }
            }
        }

        // Theme & Security
        item {
            ElevatedCard(shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("نظام السمات والألوان والأمان", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(
                        "اختر السمة المناسبة للعمل النهاري أو الليلي مع تباين ألوان متناسق:",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(AppThemePalette.entries) { palette ->
                            val selected = state.themePalette == palette
                            val (headerColor, bgColor, accentColor) = paletteSwatchColors(palette)
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = if (selected) MaterialTheme.colorScheme.primaryContainer
                                else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                                border = BorderStroke(
                                    width = if (selected) 2.dp else 1.dp,
                                    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
                                ),
                                modifier = Modifier
                                    .width(156.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable { onSetThemePalette(palette) }
                            ) {
                                Column(
                                    modifier = Modifier.padding(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(30.dp)
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(bgColor)
                                                .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(8.dp))
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .height(11.dp)
                                                    .background(headerColor)
                                            )
                                            Box(
                                                modifier = Modifier
                                                    .size(10.dp)
                                                    .clip(CircleShape)
                                                    .background(accentColor)
                                                    .align(Alignment.BottomEnd)
                                            )
                                        }
                                        if (selected) {
                                            Icon(
                                                imageVector = Icons.Default.CheckCircle,
                                                contentDescription = "مختارة",
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                    Text(
                                        text = palette.labelAr,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column {
                            Text("قفل التطبيق برمز PIN", fontWeight = FontWeight.SemiBold)
                            Text(if (state.hasPinLock) "مفعّل" else "غير مفعّل", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            if (state.hasPinLock) {
                                TextButton(onClick = { onSetPinLock(null) }) { Text("إلغاء", color = LossCrimson) }
                            }
                            FilledTonalButton(onClick = { showPinDialog = true }) {
                                Text(if (state.hasPinLock) "تغيير الرمز" else "تعيين PIN")
                            }
                        }
                    }
                    if (state.hasPinLock) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text("فتح القفل بالبصمة")
                            Switch(checked = state.biometricEnabled, onCheckedChange = onSetBiometric)
                        }
                    }
                }
            }
        }

        // Backup & Sync (Cloud sync available to all, Backup management strictly Admin-only)
        item {
            ElevatedCard(shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        if (isAdmin) "النسخ الاحتياطي والمزامنة السحابية" else "المزامنة السحابية",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        "آخر مزامنة: ${if (state.lastSyncAt > 0) CurrencyUtils.formatDateTime(state.lastSyncAt, numeralStyle) else "لم تتم بعد"}" +
                            if (isAdmin) "\nآخر نسخة احتياطية: ${if (state.lastBackupAt > 0) CurrencyUtils.formatDateTime(state.lastBackupAt, numeralStyle) else "لم تتم بعد"}" else "",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Button(onClick = onSyncNow, modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.Default.CloudSync, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("مزامنة فورية (${state.pendingSyncCount} معلّقة)")
                    }
                    if (isAdmin) {
                        Button(
                            onClick = onOpenCloudBackup,
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary),
                            modifier = Modifier.fillMaxWidth().testTag("open_google_drive_backup_button")
                        ) {
                            Icon(Icons.Default.CloudUpload, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text("إدارة Google Drive Backup المشفّر")
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            OutlinedButton(onClick = { exportBackupLauncher.launch("almamo_backup_${CurrencyUtils.todayDateKey()}.json") }, modifier = Modifier.weight(1f)) {
                                Text("تصدير JSON للجهاز")
                            }
                            OutlinedButton(onClick = { restoreBackupLauncher.launch(arrayOf("application/json", "*/*")) }, modifier = Modifier.weight(1f)) {
                                Text("استعادة JSON")
                            }
                        }
                        FilledTonalButton(onClick = onShareBackup, modifier = Modifier.fillMaxWidth()) {
                            Icon(Icons.Default.Share, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text("مشاركة نسخة محلية سريعة")
                        }
                    }
                }
            }
        }

        // Data Compression & Storage Stats
        item {
            ElevatedCard(shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("ضغط وتنظيف البيانات واستهلاك المساحة", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    storageStats?.let { st ->
                        StorageRow("قاعدة البيانات المحلية", formatKbMb(st.localDbBytes))
                        StorageRow("ملفات فواتير PDF", formatKbMb(st.invoicesPdfBytes))
                        StorageRow("الأرشيف المضغوط (GZIP)", formatKbMb(st.archivesBytes))
                        StorageRow("النسخ الاحتياطية", formatKbMb(st.backupsBytes))
                        StorageRow("عدد الفواتير / الأصناف", "${st.invoiceCount} فاتورة • ${st.productCount} صنف")
                    }
                    if (isAdmin) {
                        Button(
                            onClick = onCompressAndClean,
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary),
                            modifier = Modifier.fillMaxWidth().testTag("compress_data_button")
                        ) {
                            Icon(Icons.Default.Compress, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text("ضغط وأرشفة البيانات القديمة الآن")
                        }
                    }
                }
            }
        }

        item {
            ElevatedCard(shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("الحساب المسجّل", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text("${member.displayName} (${member.email})", style = MaterialTheme.typography.bodySmall)
                    OutlinedButton(
                        onClick = onSignOut,
                        modifier = Modifier.fillMaxWidth().testTag("sign_out_button")
                    ) {
                        Icon(Icons.Default.Logout, contentDescription = null, tint = LossCrimson)
                        Spacer(Modifier.width(8.dp))
                        Text("تسجيل الخروج", color = LossCrimson)
                    }
                }
            }
        }
    }

    if (showPinDialog) {
        var newPin by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showPinDialog = false },
            title = { Text("تعيين رمز قفل (PIN)") },
            text = {
                OutlinedTextField(
                    value = newPin,
                    onValueChange = { if (it.length <= 6) newPin = it },
                    label = { Text("أدخل 4 إلى 6 أرقام") },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onSetPinLock(newPin)
                        showPinDialog = false
                    },
                    enabled = newPin.length >= 4
                ) { Text("حفظ الرمز") }
            },
            dismissButton = { TextButton(onClick = { showPinDialog = false }) { Text("إلغاء") } }
        )
    }
}

@Composable
private fun StorageRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold)
    }
}

private fun formatKbMb(bytes: Long): String {
    return if (bytes >= 1024L * 1024L) {
        String.format(java.util.Locale.US, "%.2f MB", bytes / (1024.0 * 1024.0))
    } else {
        "${(bytes / 1024L).coerceAtLeast(1L)} KB"
    }
}

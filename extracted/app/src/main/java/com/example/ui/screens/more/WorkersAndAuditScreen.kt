package com.example.ui.screens.more

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.local.StoreMemberEntity
import com.example.domain.model.CurrencyUtils
import com.example.domain.model.NumeralStyle
import com.example.ui.components.EmptyStateCard
import com.example.ui.theme.*
import com.example.ui.viewmodel.StoreDataState

@Composable
fun WorkersAndAuditScreen(
    state: StoreDataState,
    member: StoreMemberEntity,
    onCreateInvite: (String, (String) -> Unit) -> Unit,
    onRefreshMembers: () -> Unit,
    onUpdateWorker: (StoreMemberEntity) -> Unit,
    onRevokeWorker: (String) -> Unit
) {
    val context = LocalContext.current
    val isAdmin = member.role == "admin"
    val numeralStyle = NumeralStyle.fromString(state.settings.numeralStyle)

    var subTab by remember { mutableIntStateOf(0) } // 0=Workers, 1=AuditLog
    var devicePrefix by remember { mutableStateOf("W1") }
    var generatedCode by remember { mutableStateOf<String?>(null) }
    var confirmRevokeWorker by remember { mutableStateOf<StoreMemberEntity?>(null) }
    var auditSearch by remember { mutableStateOf("") }

    LaunchedEffect(Unit) {
        if (isAdmin) onRefreshMembers()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        TabRow(selectedTabIndex = subTab) {
            Tab(selected = subTab == 0, onClick = { subTab = 0 }, text = { Text("العمال والدعوات") })
            Tab(selected = subTab == 1, onClick = { subTab = 1 }, text = { Text("سجل النشاط") })
        }

        if (subTab == 0) {
            LazyColumn(
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    ElevatedCard(shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("دعوة عامل جديد وربط هاتفه", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Text(
                                "1. العامل يسجّل الدخول بحساب Google على هاتفه\n" +
                                    "2. أنشئ كود دعوة وأرسله له ليُفعّل حسابه كعامل\n" +
                                    "3. فواتيره ومبيعاته تظهر فوراً على هاتفك وتتحكم بصلاحياته لحظياً",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                OutlinedTextField(
                                    value = devicePrefix,
                                    onValueChange = { if (it.length <= 6) devicePrefix = it.uppercase() },
                                    label = { Text("بادئة فواتير الجهاز") },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                                Button(
                                    onClick = {
                                        onCreateInvite(devicePrefix.ifBlank { "W1" }) { code ->
                                            generatedCode = code
                                        }
                                    },
                                    modifier = Modifier.height(52.dp).testTag("create_invite_button")
                                ) {
                                    Icon(Icons.Default.Key, contentDescription = null)
                                    Spacer(Modifier.width(6.dp))
                                    Text("إنشاء كود")
                                }
                            }
                            generatedCode?.let { code ->
                                Surface(color = IndigoContainer, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column {
                                            Text("كود الدعوة الجاهز (استخدام واحد):", style = MaterialTheme.typography.labelSmall, color = OnIndigoContainer)
                                            Text(code, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = OnIndigoContainer)
                                        }
                                        FilledTonalButton(onClick = {
                                            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                                type = "text/plain"
                                                putExtra(
                                                    Intent.EXTRA_TEXT,
                                                    "دعوة للانضمام إلى متجر خردوات المامو كـ عامل مبيعات.\nكود الدعوة: $code"
                                                )
                                            }
                                            context.startActivity(Intent.createChooser(shareIntent, "مشاركة كود الدعوة"))
                                        }) {
                                            Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(6.dp))
                                            Text("مشاركة")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                item {
                    Surface(
                        color = ProfitEmeraldContainer,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(Icons.Default.AdminPanelSettings, contentDescription = null, tint = OnProfitEmeraldContainer)
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    "${member.displayName} (المدير العام)",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = OnProfitEmeraldContainer
                                )
                                Text(
                                    "${member.email} • المتحكم الوحيد بقاعدة البيانات والصلاحيات",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = OnProfitEmeraldContainer
                                )
                            }
                        }
                    }
                }

                item {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("العمال المشاركون (${state.members.count { it.role != "admin" }})", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        TextButton(onClick = onRefreshMembers) {
                            Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("تحديث")
                        }
                    }
                }

                val workers = state.members.filter { it.role != "admin" }
                if (workers.isEmpty()) {
                    item {
                        EmptyStateCard(
                            icon = Icons.Default.Group,
                            title = "لا يوجد عمال مسجلون بعد",
                            subtitle = "أنشئ كود دعوة وأرسله للعامل لينضم بحسابه من تطبيقه."
                        )
                    }
                } else {
                    items(workers, key = { it.id }) { worker ->
                        ElevatedCard(shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(worker.displayName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                        Text("${worker.email} • بادئة ${worker.devicePrefix}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    Switch(
                                        checked = worker.active,
                                        onCheckedChange = { checked -> onUpdateWorker(worker.copy(active = checked)) }
                                    )
                                }
                                HorizontalDivider()
                                PermissionToggle("إنشاء فواتير البيع", worker.canCreateSale) {
                                    onUpdateWorker(worker.copy(canCreateSale = it))
                                }
                                PermissionToggle("رؤية سعر الشراء والتكلفة", worker.canViewCostPrice) {
                                    onUpdateWorker(worker.copy(canViewCostPrice = it))
                                }
                                PermissionToggle("رؤية الأرباح", worker.canViewProfit) {
                                    onUpdateWorker(worker.copy(canViewProfit = it))
                                }
                                PermissionToggle("تعديل الأسعار", worker.canEditPrices) {
                                    onUpdateWorker(worker.copy(canEditPrices = it))
                                }
                                PermissionToggle("حذف/إلغاء فاتورة", worker.canDeleteInvoice) {
                                    onUpdateWorker(worker.copy(canDeleteInvoice = it))
                                }
                                PermissionToggle("رؤية التقارير", worker.canViewReports) {
                                    onUpdateWorker(worker.copy(canViewReports = it))
                                }
                                TextButton(
                                    onClick = { confirmRevokeWorker = worker },
                                    modifier = Modifier.align(Alignment.End)
                                ) {
                                    Icon(Icons.Default.DeleteForever, contentDescription = null, tint = LossCrimson, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("إيقاف وحذف العامل نهائياً", color = LossCrimson)
                                }
                            }
                        }
                    }
                }
            }
        } else {
            val q = auditSearch.trim().lowercase()
            val logs = state.auditLogs.filter {
                q.isEmpty() || it.actorName.lowercase().contains(q) || it.summary.lowercase().contains(q) || it.actionType.lowercase().contains(q)
            }
            Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = auditSearch,
                    onValueChange = { auditSearch = it },
                    placeholder = { Text("بحث في سجل المراقبة (اسم العامل أو العملية)...") },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                if (logs.isEmpty()) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        EmptyStateCard(Icons.Default.History, "سجل النشاط فارغ", "كل الفواتير والتعديلات تُسجَّل هنا بالوقت واسم الجهاز.")
                    }
                } else {
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(logs, key = { it.id }) { log ->
                            ElevatedCard(shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth()) {
                                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text(log.actorName, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyMedium)
                                        Text(
                                            CurrencyUtils.formatDateTime(log.createdAt, numeralStyle),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Text(log.summary, style = MaterialTheme.typography.bodySmall)
                                    Text(
                                        "${log.actionType} • الجهاز: ${log.deviceModel}",
                                        style = MaterialTheme.typography.labelSmall,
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

    confirmRevokeWorker?.let { w ->
        AlertDialog(
            onDismissRequest = { confirmRevokeWorker = null },
            title = { Text("تأكيد حذف العامل") },
            text = { Text("هل تريد إيقاف وحذف العامل (${w.displayName})؟ سيفقد صلاحية الوصول السحابي فوراً.") },
            confirmButton = {
                Button(
                    onClick = {
                        onRevokeWorker(w.id)
                        confirmRevokeWorker = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = LossCrimson)
                ) { Text("حذف وإيقاف") }
            },
            dismissButton = { TextButton(onClick = { confirmRevokeWorker = null }) { Text("إلغاء") } }
        )
    }
}

@Composable
private fun PermissionToggle(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodySmall)
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.CheckCircleOutline
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Devices
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Lan
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.model.ConnectedDevice
import com.example.domain.model.ConnectionInterface
import com.example.domain.model.RouterDashboardData
import com.example.ui.components.DemoModeBanner
import com.example.ui.components.LtrMonoText
import com.example.ui.theme.CyanSecondaryDark
import com.example.ui.theme.HealthCritical
import com.example.ui.theme.HealthExcellent
import com.example.ui.theme.MonoMetricStyle
import com.example.ui.theme.VioletPrimaryDark

private enum class DeviceFilter(val label: String) {
    ALL("الكل"),
    WIFI_24("2.4 GHz"),
    WIFI_5("5 GHz"),
    LAN("كابل LAN"),
    BLOCKED("المحظورة")
}

@Composable
fun DevicesScreen(
    data: RouterDashboardData?,
    onSaveAlias: (mac: String, newName: String, isBlocked: Boolean) -> Unit,
    onToggleBlock: (mac: String, currentName: String, currentlyBlocked: Boolean) -> Unit,
    onGoToConnect: () -> Unit,
    onOpenWebPortal: () -> Unit,
    onNotify: (String) -> Unit
) {
    val context = LocalContext.current

    if (data == null) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Icon(Icons.Outlined.Devices, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(56.dp))
                Text("اتصل بالراوتر لعرض الأجهزة", style = MaterialTheme.typography.titleLarge)
                Button(onClick = onGoToConnect) { Text("الذهاب للاتصال") }
            }
        }
        return
    }

    var searchQuery by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf(DeviceFilter.ALL) }
    var renamingDevice by remember { mutableStateOf<ConnectedDevice?>(null) }
    var renameText by remember { mutableStateOf("") }

    if (renamingDevice != null) {
        val target = renamingDevice!!
        AlertDialog(
            onDismissRequest = { renamingDevice = null },
            title = { Text("تسمية الجهاز") },
            text = {
                OutlinedTextField(
                    value = renameText,
                    onValueChange = { renameText = it },
                    label = { Text("الاسم المميز (مثلاً: موبايل أحمد)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(onClick = {
                    onSaveAlias(target.macAddress, renameText, target.isBlocked)
                    renamingDevice = null
                }) { Text("حفظ") }
            },
            dismissButton = {
                TextButton(onClick = { renamingDevice = null }) { Text("إلغاء") }
            }
        )
    }

    val filtered = remember(data.devices, searchQuery, filter) {
        data.devices.filter { dev ->
            val matchesFilter = when (filter) {
                DeviceFilter.ALL -> true
                DeviceFilter.WIFI_24 -> dev.connectionInterface == ConnectionInterface.WIFI_24
                DeviceFilter.WIFI_5 -> dev.connectionInterface == ConnectionInterface.WIFI_5
                DeviceFilter.LAN -> dev.connectionInterface == ConnectionInterface.LAN
                DeviceFilter.BLOCKED -> dev.isBlocked
            }
            val q = searchQuery.trim().lowercase()
            val matchesQuery = q.isEmpty() ||
                dev.displayName.lowercase().contains(q) ||
                dev.ipAddress.lowercase().contains(q) ||
                dev.macAddress.lowercase().contains(q)
            matchesFilter && matchesQuery
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (data.isDemoMode) {
            item { DemoModeBanner() }
        }

        item {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("ابحث بالاسم أو IP أو MAC...") },
                leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("device_search_input")
            )
        }

        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                DeviceFilter.entries.forEach { f ->
                    FilterChip(
                        selected = filter == f,
                        onClick = { filter = f },
                        label = { Text(f.label) }
                    )
                }
            }
        }

        if (filtered.isEmpty()) {
            item {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text("لا توجد أجهزة مطابقة حالياً", style = MaterialTheme.typography.titleSmall)
                        Text(
                            "بعض الإصدارات القديمة تخفي جدول الأجهزة خلف صفحة DHCP — يمكنك فتحها عبر البوابة الذكية.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        TextButton(onClick = onOpenWebPortal) {
                            Text("فتح بوابة الراوتر الذكية")
                        }
                    }
                }
            }
        } else {
            items(filtered, key = { it.id }) { dev ->
                val accent = when {
                    dev.isBlocked -> HealthCritical
                    dev.connectionInterface == ConnectionInterface.WIFI_5 -> CyanSecondaryDark
                    dev.connectionInterface == ConnectionInterface.LAN -> VioletPrimaryDark
                    else -> HealthExcellent
                }
                val ifaceLabel = when (dev.connectionInterface) {
                    ConnectionInterface.WIFI_5 -> "Wi-Fi 5G"
                    ConnectionInterface.WIFI_24 -> "Wi-Fi 2.4G"
                    ConnectionInterface.LAN -> "LAN"
                    ConnectionInterface.UNKNOWN -> "Network"
                }

                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(
                        1.dp,
                        if (dev.isBlocked) HealthCritical.copy(alpha = 0.5f)
                        else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(accent.copy(alpha = 0.14f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = when (dev.connectionInterface) {
                                        ConnectionInterface.LAN -> Icons.Outlined.Lan
                                        else -> Icons.Outlined.Wifi
                                    },
                                    contentDescription = ifaceLabel,
                                    tint = accent,
                                    modifier = Modifier.size(20.dp)
                                )
                            }

                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = dev.displayName,
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = accent.copy(alpha = 0.16f)
                                    ) {
                                        LtrMonoText(
                                            text = if (dev.isBlocked) "BLOCKED" else ifaceLabel,
                                            style = MonoMetricStyle.copy(fontSize = 9.5.sp),
                                            color = accent,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                                LtrMonoText(
                                    text = "${dev.ipAddress}  •  ${dev.macAddress}",
                                    style = MonoMetricStyle.copy(fontSize = 11.5.sp),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(6.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End
                        ) {
                            IconButton(onClick = {
                                val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                cb?.setPrimaryClip(ClipData.newPlainText("MAC", dev.macAddress))
                                onNotify("تم نسخ MAC: ${dev.macAddress}")
                            }) {
                                Icon(Icons.Outlined.ContentCopy, contentDescription = "نسخ MAC", modifier = Modifier.size(18.dp))
                            }
                            IconButton(onClick = {
                                renameText = dev.customAlias ?: dev.hostName
                                renamingDevice = dev
                            }) {
                                Icon(Icons.Outlined.Edit, contentDescription = "تسمية الجهاز", modifier = Modifier.size(18.dp))
                            }
                            IconButton(onClick = {
                                onToggleBlock(dev.macAddress, dev.displayName, dev.isBlocked)
                            }) {
                                Icon(
                                    imageVector = if (dev.isBlocked) Icons.Outlined.CheckCircleOutline else Icons.Outlined.Block,
                                    contentDescription = if (dev.isBlocked) "إلغاء حظر الجهاز" else "حظر الجهاز",
                                    tint = if (dev.isBlocked) HealthExcellent else HealthCritical,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(16.dp)) }
    }
}

package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.Dns
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.outlined.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.model.EgyptianRouterCatalog
import com.example.domain.model.RouterDashboardData
import com.example.domain.model.WifiBandConfig
import com.example.ui.components.DemoModeBanner
import com.example.ui.components.LtrMonoText
import com.example.ui.components.SectionHeader
import com.example.ui.theme.MonoMetricStyle

@Composable
fun SettingsWifiScreen(
    data: RouterDashboardData?,
    darkTheme: Boolean,
    onToggleDarkTheme: () -> Unit,
    onUpdateWifi: (WifiBandConfig) -> Unit,
    onApplyDnsPreset: (primary: String, secondary: String, name: String) -> Unit,
    onOpenWebPortal: () -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        if (data?.isDemoMode == true) {
            item { DemoModeBanner() }
        }

        // Wi-Fi Band Editors
        if (data != null) {
            data.wifiBands.forEach { band ->
                item(key = "wifi_${band.is5Ghz}") {
                    WifiBandEditorCard(
                        band = band,
                        onSave = onUpdateWifi,
                        onOpenWebPortal = onOpenWebPortal
                    )
                }
            }
        } else {
            item {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("إعدادات الواي فاي", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "اتصل بالراوتر أو شغّل معاينة H188A لتعديل الشبكات وإخفاء SSID وتغيير القنوات.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        // DNS Presets
        item {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Outlined.Dns, contentDescription = null, tint = MaterialTheme.colorScheme.secondary)
                        Text("إعدادات DNS السريعة والآمنة", style = MaterialTheme.typography.titleSmall)
                    }
                    EgyptianRouterCatalog.dnsPresets.forEach { preset ->
                        Surface(
                            onClick = { onApplyDnsPreset(preset.primary, preset.secondary, preset.name) },
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(preset.name, style = MaterialTheme.typography.labelLarge)
                                    Text(
                                        preset.description,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                LtrMonoText(
                                    text = "${preset.primary}\n${preset.secondary}",
                                    style = MonoMetricStyle.copy(fontSize = 11.sp),
                                    color = MaterialTheme.colorScheme.secondary,
                                    maxLines = 2
                                )
                            }
                        }
                    }
                }
            }
        }

        // Theme Toggle & Open Portal
        item {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    SectionHeader(title = "مظهر التطبيق والوصول المباشر")
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(
                                imageVector = if (darkTheme) Icons.Outlined.DarkMode else Icons.Outlined.LightMode,
                                contentDescription = null
                            )
                            Text(if (darkTheme) "الوضع الليلي" else "الوضع الفاتح", style = MaterialTheme.typography.bodyLarge)
                        }
                        Switch(checked = darkTheme, onCheckedChange = { onToggleDarkTheme() })
                    }
                    OutlinedButton(
                        onClick = onOpenWebPortal,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Outlined.Language, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("فتح صفحة الراوتر الرسمية داخل التطبيق")
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(16.dp)) }
    }
}

@Composable
private fun WifiBandEditorCard(
    band: WifiBandConfig,
    onSave: (WifiBandConfig) -> Unit,
    onOpenWebPortal: () -> Unit
) {
    var enabled by remember(band) { mutableStateOf(band.enabled) }
    var ssid by remember(band) { mutableStateOf(band.ssid) }
    var password by remember(band) { mutableStateOf(band.password) }
    var hidden by remember(band) { mutableStateOf(band.hidden) }
    var channel by remember(band) { mutableStateOf(band.channel) }
    var showPass by remember { mutableStateOf(false) }

    val channelOptions = if (band.is5Ghz) listOf("Auto", "36", "40", "44", "48", "149")
    else listOf("Auto", "1", "6", "11")

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Outlined.Wifi, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Column {
                        LtrMonoText(band.bandLabel, style = MonoMetricStyle)
                        Text(
                            "${band.connectedCount} أجهزة • ${band.securityMode}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Switch(checked = enabled, onCheckedChange = { enabled = it })
            }

            OutlinedTextField(
                value = ssid,
                onValueChange = { ssid = it },
                label = { Text("اسم الشبكة (SSID)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = password,
                onValueChange = { password = it },
                label = { Text("كلمة مرور الواي فاي") },
                leadingIcon = { Icon(Icons.Outlined.Lock, contentDescription = null) },
                trailingIcon = {
                    IconButton(onClick = { showPass = !showPass }) {
                        Icon(
                            if (showPass) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                            contentDescription = "إظهار/إخفاء كلمة المرور"
                        )
                    }
                },
                visualTransformation = if (showPass) VisualTransformation.None else PasswordVisualTransformation(),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("إخفاء الشبكة (Hide SSID)", style = MaterialTheme.typography.bodyMedium)
                Switch(checked = hidden, onCheckedChange = { hidden = it })
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                channelOptions.forEach { ch ->
                    FilterChip(
                        selected = channel == ch,
                        onClick = { channel = ch },
                        label = { LtrMonoText("CH $ch", style = MonoMetricStyle.copy(fontSize = 11.sp)) }
                    )
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                Button(
                    onClick = {
                        onSave(
                            band.copy(
                                enabled = enabled,
                                ssid = ssid.trim(),
                                password = password,
                                hidden = hidden,
                                channel = channel
                            )
                        )
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Outlined.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("حفظ")
                }
                OutlinedButton(onClick = onOpenWebPortal) {
                    Text("صفحة الراوتر")
                }
            }
        }
    }
}

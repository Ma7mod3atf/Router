package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ArrowDownward
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material.icons.outlined.CellTower
import androidx.compose.material.icons.outlined.Devices
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.PowerSettingsNew
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material.icons.outlined.Router
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.outlined.TrendingDown
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.model.LineHealthAnalysis
import com.example.domain.model.RouterDashboardData
import com.example.ui.components.DemoModeBanner
import com.example.ui.components.KeyValueRow
import com.example.ui.components.LtrMonoText
import com.example.ui.components.MetricCard
import com.example.ui.components.SectionHeader
import com.example.ui.components.SpeedComparisonBar
import com.example.ui.components.StabilityScoreRing
import com.example.ui.components.healthColor
import com.example.ui.theme.CyanSecondaryDark
import com.example.ui.theme.HealthCritical
import com.example.ui.theme.HealthExcellent
import com.example.ui.theme.HeroDeepEnd
import com.example.ui.theme.HeroDeepMid
import com.example.ui.theme.HeroDeepStart
import com.example.ui.theme.MonoMetricStyle
import com.example.ui.theme.VioletPrimaryDark

@Composable
fun DashboardScreen(
    data: RouterDashboardData?,
    analysis: LineHealthAnalysis?,
    onGoToConnect: () -> Unit,
    onRefresh: () -> Unit,
    onReboot: () -> Unit,
    onOpenWebPortal: () -> Unit,
    onDisconnect: () -> Unit,
    onGoToDsl: () -> Unit
) {
    if (data == null || analysis == null) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.Router,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(60.dp)
                )
                Text("لم يتم الاتصال بالراوتر بعد", style = MaterialTheme.typography.titleLarge)
                Text(
                    "اتصل براوترك الفعلي أو شغّل معاينة H188A لعرض كل قراءات الخط والأجهزة.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Button(onClick = onGoToConnect, modifier = Modifier.testTag("go_connect_empty_btn")) {
                    Text("الذهاب إلى شاشة الاتصال")
                }
            }
        }
        return
    }

    var confirmReboot by remember { mutableStateOf(false) }

    if (confirmReboot) {
        AlertDialog(
            onDismissRequest = { confirmReboot = false },
            title = { Text("تأكيد إعادة تشغيل الراوتر") },
            text = { Text("سينقطع الإنترنت مؤقتاً لمدة دقيقة تقريباً حتى يعيد الراوتر تشغيله. هل تريد المتابعة؟") },
            confirmButton = {
                Button(
                    onClick = {
                        confirmReboot = false
                        onReboot()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = HealthCritical)
                ) { Text("إعادة التشغيل") }
            },
            dismissButton = {
                TextButton(onClick = { confirmReboot = false }) { Text("إلغاء") }
            }
        )
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        if (data.isDemoMode) {
            item { DemoModeBanner() }
        }

        // Glowing Router Status Hero Card with Stability Ring
        item {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = HeroDeepStart,
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.linearGradient(listOf(HeroDeepStart, HeroDeepMid, HeroDeepEnd))
                        )
                        .padding(18.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = HealthExcellent.copy(alpha = 0.22f)
                                ) {
                                    Text(
                                        text = data.dslStats.status,
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                        color = HealthExcellent,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                }
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = Color.White.copy(alpha = 0.14f)
                                ) {
                                    LtrMonoText(
                                        text = data.deviceInfo.activeProtocol.shortLabel,
                                        style = MonoMetricStyle.copy(fontSize = 10.sp),
                                        color = CyanSecondaryDark,
                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                                    )
                                }
                            }
                            Text(
                                text = "${data.deviceInfo.manufacturer} ${data.deviceInfo.deviceType}",
                                style = MaterialTheme.typography.headlineMedium,
                                color = Color.White
                            )
                            LtrMonoText(
                                text = data.deviceInfo.softwareVersion,
                                style = MonoMetricStyle.copy(fontSize = 12.sp),
                                color = Color(0xFFD5C9F4)
                            )
                            Text(
                                text = analysis.summaryArabic,
                                style = MaterialTheme.typography.bodySmall,
                                color = Color(0xFFE7E2F7)
                            )
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        StabilityScoreRing(
                            score = analysis.stabilityScore,
                            health = analysis.overallHealth,
                            size = 104.dp
                        )
                    }
                }
            }
        }

        // Quick Actions Row
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                QuickActionTile(
                    icon = Icons.Outlined.Refresh,
                    label = "تحديث",
                    accent = CyanSecondaryDark,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("dashboard_refresh_btn"),
                    onClick = onRefresh
                )
                QuickActionTile(
                    icon = Icons.Outlined.Language,
                    label = "البوابة",
                    accent = VioletPrimaryDark,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("dashboard_portal_btn"),
                    onClick = onOpenWebPortal
                )
                QuickActionTile(
                    icon = Icons.Outlined.RestartAlt,
                    label = "ريستارت",
                    accent = Color(0xFFFFB84D),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("dashboard_reboot_btn"),
                    onClick = { confirmReboot = true }
                )
                QuickActionTile(
                    icon = Icons.Outlined.PowerSettingsNew,
                    label = "خروج",
                    accent = HealthCritical,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("dashboard_disconnect_btn"),
                    onClick = onDisconnect
                )
            }
        }

        // Line Sync Speed vs Max Rate Card
        item {
            Surface(
                onClick = onGoToDsl,
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    SectionHeader(
                        title = "سرعة التزامن والقدرة القصوى للخط",
                        badge = data.dslStats.technology.label
                    )
                    SpeedComparisonBar(
                        label = "سرعة التحميل (Downstream)",
                        currentMbps = data.dslStats.downstreamMbps,
                        maxMbps = data.dslStats.downstreamMaxMbps,
                        barColor = CyanSecondaryDark
                    )
                    SpeedComparisonBar(
                        label = "سرعة الرفع (Upstream)",
                        currentMbps = data.dslStats.upstreamMbps,
                        maxMbps = data.dslStats.upstreamMaxMbps,
                        barColor = VioletPrimaryDark
                    )
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                Icons.Outlined.Speed,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "الباقة المناسبة لخطك: ${analysis.recommendedPackage}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                        }
                    }
                }
            }
        }

        // 2x2 Key Telemetry Cards
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                MetricCard(
                    title = "هامش التشويش SNR",
                    value = String.format("%.1f", data.dslStats.downstreamSnrDb),
                    unit = "dB",
                    subtitle = "التقييم: ${analysis.snrHealth.arabicLabel}",
                    icon = Icons.Outlined.GraphicEq,
                    accent = healthColor(analysis.snrHealth),
                    modifier = Modifier.weight(1f)
                )
                MetricCard(
                    title = "فقدان الإشارة Atten",
                    value = String.format("%.1f", data.dslStats.downstreamAttenuationDb),
                    unit = "dB",
                    subtitle = "التقييم: ${analysis.attenuationHealth.arabicLabel}",
                    icon = Icons.Outlined.TrendingDown,
                    accent = healthColor(analysis.attenuationHealth),
                    modifier = Modifier.weight(1f)
                )
            }
        }
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                MetricCard(
                    title = "المسافة التقريبية",
                    value = if (analysis.estimatedDistanceMeters > 0) "${analysis.estimatedDistanceMeters}" else "—",
                    unit = if (analysis.estimatedDistanceMeters > 0) "m" else "",
                    subtitle = "عن الكابينة / البوكس",
                    icon = Icons.Outlined.CellTower,
                    accent = VioletPrimaryDark,
                    modifier = Modifier.weight(1f)
                )
                MetricCard(
                    title = "الأجهزة المتصلة",
                    value = "${data.devices.count { it.isActive && !it.isBlocked }}",
                    unit = "device",
                    subtitle = "إجمالي مسجل: ${data.devices.size}",
                    icon = Icons.Outlined.Devices,
                    accent = CyanSecondaryDark,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // Device Information Card matching the exact attached screenshot (H188A V2.0.1EG1T14_TE)
        item {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    SectionHeader(title = "معلومات الجهاز (Device Information)", badge = data.deviceInfo.gatewayIp)
                    Spacer(modifier = Modifier.height(8.dp))
                    KeyValueRow("Device Type (الطراز)", data.deviceInfo.deviceType, accentColor = MaterialTheme.colorScheme.primary)
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                    KeyValueRow("Device Serial No.", data.deviceInfo.serialNumber)
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                    KeyValueRow("Hardware Version", data.deviceInfo.hardwareVersion)
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                    KeyValueRow("Software Version", data.deviceInfo.softwareVersion, accentColor = MaterialTheme.colorScheme.secondary)
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                    KeyValueRow("Boot Version", data.deviceInfo.bootVersion)
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                    KeyValueRow("WAN IP", data.deviceInfo.wanIp)
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                    KeyValueRow("DNS", "${data.deviceInfo.dnsPrimary} / ${data.deviceInfo.dnsSecondary}")
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                    KeyValueRow("مدة التشغيل (Uptime)", data.deviceInfo.uptimeText, isMono = false)
                }
            }
        }

        // Actionable Recommendations
        item {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "نصائح فنية لتحسين الخط",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    analysis.tips.forEach { tip ->
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Text("•", color = MaterialTheme.colorScheme.secondary, style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = tip,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(2.dp))
                    OutlinedButton(
                        onClick = onGoToDsl,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Outlined.ArrowDownward, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Icon(Icons.Outlined.ArrowUpward, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("عرض تفاصيل الخط الكاملة والمنحنى الزمني")
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(16.dp)) }
    }
}

@Composable
private fun QuickActionTile(
    icon: ImageVector,
    label: String,
    accent: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, accent.copy(alpha = 0.35f)),
        modifier = modifier.height(72.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = accent,
                modifier = Modifier.size(22.dp)
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Router
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.data.local.DslSnapshotEntity
import com.example.domain.model.LineHealthAnalysis
import com.example.domain.model.RouterDashboardData
import com.example.ui.components.DemoModeBanner
import com.example.ui.components.DslTrendChartCard
import com.example.ui.components.KeyValueRow
import com.example.ui.components.SectionHeader
import com.example.ui.components.SpeedComparisonBar
import com.example.ui.components.healthColor
import com.example.ui.theme.CyanSecondaryDark
import com.example.ui.theme.HealthCritical
import com.example.ui.theme.HealthExcellent
import com.example.ui.theme.VioletPrimaryDark

@Composable
fun DslDetailsScreen(
    data: RouterDashboardData?,
    analysis: LineHealthAnalysis?,
    snapshots: List<DslSnapshotEntity>,
    onGoToConnect: () -> Unit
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
                Icon(Icons.Outlined.Router, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(56.dp))
                Text("لا توجد بيانات خط حالياً", style = MaterialTheme.typography.titleLarge)
                Text(
                    "اتصل بالراوتر أو شغّل معاينة H188A لعرض تفاصيل VDSL/ADSL الكاملة.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Button(onClick = onGoToConnect) { Text("الذهاب للاتصال") }
            }
        }
        return
    }

    val dsl = data.dslStats
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        if (data.isDemoMode) {
            item { DemoModeBanner() }
        }

        // Trend chart from Room snapshots
        item { DslTrendChartCard(snapshots = snapshots) }

        // Complete DSL Telemetry Table
        item {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    SectionHeader(title = "قراءات الخط الكاملة (DSL Line)", badge = dsl.technology.label)
                    Spacer(modifier = Modifier.height(10.dp))

                    SpeedComparisonBar("التحميل (Downstream)", dsl.downstreamMbps, dsl.downstreamMaxMbps, CyanSecondaryDark)
                    Spacer(modifier = Modifier.height(10.dp))
                    SpeedComparisonBar("الرفع (Upstream)", dsl.upstreamMbps, dsl.upstreamMaxMbps, VioletPrimaryDark)
                    Spacer(modifier = Modifier.height(12.dp))

                    KeyValueRow("حالة الخط (Status)", dsl.status, accentColor = HealthExcellent)
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                    KeyValueRow("نوع التعديل (Annex)", dsl.annexType)
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                    KeyValueRow("سرعة التحميل الفعلية", "${dsl.downstreamRateKbps} kbps")
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                    KeyValueRow("أقصى سرعة تحميل متوقعة", "${dsl.downstreamMaxRateKbps} kbps")
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                    KeyValueRow("سرعة الرفع الفعلية", "${dsl.upstreamRateKbps} kbps")
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                    KeyValueRow("أقصى سرعة رفع متوقعة", "${dsl.upstreamMaxRateKbps} kbps")
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                    KeyValueRow("SNR تحميل (Noise Margin)", "${dsl.downstreamSnrDb} dB", accentColor = healthColor(analysis.snrHealth))
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                    KeyValueRow("SNR رفع (Noise Margin)", "${dsl.upstreamSnrDb} dB")
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                    KeyValueRow("Attenuation تحميل", "${dsl.downstreamAttenuationDb} dB", accentColor = healthColor(analysis.attenuationHealth))
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                    KeyValueRow("Attenuation رفع", "${dsl.upstreamAttenuationDb} dB")
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                    KeyValueRow("طاقة الإرسال (Down/Up)", "${dsl.downstreamPowerDbm} / ${dsl.upstreamPowerDbm} dBm")
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                    KeyValueRow("المسافة التقديرية للكابينة", "${analysis.estimatedDistanceMeters} متر", isMono = false)
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                    KeyValueRow("مدة ثبات الخط", dsl.lineUptime, isMono = false)
                }
            }
        }

        // Line Errors (CRC / FEC / HEC)
        item {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            Icons.Outlined.WarningAmber,
                            contentDescription = null,
                            tint = if (dsl.crcErrorsDown > 200) HealthCritical else HealthExcellent,
                            modifier = Modifier.size(20.dp)
                        )
                        Text("عدادات أخطاء الخط (Errors)", style = MaterialTheme.typography.titleSmall)
                    }
                    KeyValueRow(
                        "CRC Errors (تحميل)",
                        "${dsl.crcErrorsDown}",
                        accentColor = if (dsl.crcErrorsDown > 200) HealthCritical else HealthExcellent
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                    KeyValueRow("CRC Errors (رفع)", "${dsl.crcErrorsUp}")
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                    KeyValueRow("FEC Errors (تصحيح تلقائي)", "${dsl.fecErrorsDown}")
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                    KeyValueRow("HEC Errors (ترويسة)", "${dsl.hecErrorsDown}")
                }
            }
        }

        // Arabic Reference Guide for SNR & Attenuation
        item {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("دليل قراءة الأرقام بسرعة", style = MaterialTheme.typography.titleSmall)
                    Text("• SNR أعلى من 12 dB: خط مستقر وممتاز. أقل من 6 dB: عرضة للتقطيع.", style = MaterialTheme.typography.bodySmall)
                    Text("• Attenuation (الفقد): كلما كان أقل (أقرب للصفر) كان اتصالك أقرب للكابينة.", style = MaterialTheme.typography.bodySmall)
                    Text("• CRC: أخطاء الحزم التالفة؛ ارتفاعها المتواصل يشير لسلك نحاسي قديم أو لحام رديء.", style = MaterialTheme.typography.bodySmall)
                }
            }
        }

        item { Spacer(modifier = Modifier.height(16.dp)) }
    }
}

package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoFixHigh
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.HealthAndSafety
import androidx.compose.material.icons.outlined.Radar
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material.icons.outlined.WifiFind
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.model.DiagnosedIssue
import com.example.domain.model.DiagnosticTestStep
import com.example.domain.model.DoctorReport
import com.example.domain.model.FixActionType
import com.example.domain.model.IssueSeverity
import com.example.domain.model.ProbeStepStatus
import com.example.ui.components.ChannelSpectrumChartCard
import com.example.ui.components.DemoModeBanner
import com.example.ui.components.LtrMonoText
import com.example.ui.components.SectionHeader
import com.example.ui.components.StabilityScoreRing
import com.example.ui.theme.CyanSecondaryDark
import com.example.ui.theme.HealthCritical
import com.example.ui.theme.HealthExcellent
import com.example.ui.theme.HealthFair
import com.example.ui.theme.HealthPoor
import com.example.ui.theme.HeroDeepEnd
import com.example.ui.theme.HeroDeepMid
import com.example.ui.theme.HeroDeepStart
import com.example.ui.theme.MonoMetricStyle
import com.example.ui.theme.VioletPrimaryDark

@Composable
fun DoctorScreen(
    isScanning: Boolean,
    liveSteps: List<DiagnosticTestStep>,
    report: DoctorReport?,
    hasWifiPermission: Boolean,
    isDemoMode: Boolean,
    onRunFullDiagnosis: (includeWifiScan: Boolean) -> Unit,
    onRequestWifiScanPermission: () -> Unit,
    onExecuteFix: (DiagnosedIssue) -> Unit,
    onCopyComplaint: (String) -> Unit
) {
    val context = LocalContext.current

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        if (isDemoMode || report?.isDemoScan == true) {
            item { DemoModeBanner() }
        }

        // Radar Scanner Hero Card
        item {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = HeroDeepStart,
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Brush.linearGradient(listOf(HeroDeepStart, HeroDeepMid, HeroDeepEnd)))
                        .padding(18.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = CyanSecondaryDark.copy(alpha = 0.2f)
                                ) {
                                    Text(
                                        text = "طبيب الراوتر • فاحص البطء الشامل",
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                        color = CyanSecondaryDark,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                }
                                Text(
                                    text = if (isScanning) "جاري تشخيص أسباب البطء..." else (report?.primaryBottleneckTitle ?: "اكتشف أين المشكلة وحلها بضغطة واحدة"),
                                    style = MaterialTheme.typography.titleLarge,
                                    color = Color.White
                                )
                                Text(
                                    text = report?.summaryArabic ?: "يفحص الراوتر الداخلي، قنوات الواي فاي 2.4/5 GHz، سرعة DNS، البنق وفقدان الحزم، سرعة التحميل الفعلية، وتشويش خط ADSL/VDSL.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color(0xFFDED6F3)
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            if (report != null && !isScanning) {
                                StabilityScoreRing(
                                    score = report.overallScore,
                                    health = report.healthLevel,
                                    size = 98.dp
                                )
                            } else {
                                RadarPulseIndicator(isScanning = isScanning)
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = { onRunFullDiagnosis(hasWifiPermission) },
                                enabled = !isScanning,
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = CyanSecondaryDark,
                                    contentColor = Color(0xFF002A25)
                                ),
                                modifier = Modifier
                                    .weight(1.3f)
                                    .height(48.dp)
                                    .testTag("doctor_run_scan_btn")
                            ) {
                                if (isScanning) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(18.dp),
                                        strokeWidth = 2.dp,
                                        color = Color(0xFF002A25)
                                    )
                                } else {
                                    Icon(Icons.Outlined.Radar, contentDescription = null, modifier = Modifier.size(19.dp))
                                }
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = if (isScanning) "جاري الفحص..." else "ابدأ الفحص الشامل",
                                    style = MaterialTheme.typography.labelLarge
                                )
                            }

                            OutlinedButton(
                                onClick = {
                                    if (hasWifiPermission) onRunFullDiagnosis(true)
                                    else onRequestWifiScanPermission()
                                },
                                enabled = !isScanning,
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.45f)),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                                modifier = Modifier
                                    .weight(0.9f)
                                    .height(48.dp)
                                    .testTag("doctor_scan_wifi_btn")
                            ) {
                                Icon(Icons.Outlined.WifiFind, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("مسح القنوات", style = MaterialTheme.typography.labelMedium, maxLines = 1)
                            }
                        }
                    }
                }
            }
        }

        // Live 6-Stage Diagnostic Stepper
        val stepsToShow = if (isScanning || report == null) liveSteps else report.steps
        if (stepsToShow.isNotEmpty()) {
            item {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        SectionHeader(title = "مراحل الفحص والتشخيص", badge = "6 TESTS")
                        stepsToShow.forEach { step ->
                            StepRow(step)
                        }
                    }
                }
            }
        }

        // Diagnosed Root Causes + 1-Tap Fixes
        if (report != null) {
            item {
                SectionHeader(
                    title = "المشاكل المكتشفة والحلول الفورية",
                    badge = "${report.issues.size}"
                )
            }

            if (report.issues.isEmpty()) {
                item {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = HealthExcellent.copy(alpha = 0.12f),
                        border = BorderStroke(1.dp, HealthExcellent.copy(alpha = 0.4f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(Icons.Outlined.HealthAndSafety, contentDescription = null, tint = HealthExcellent, modifier = Modifier.size(28.dp))
                            Column {
                                Text("شبكتك في حالة ممتازة!", style = MaterialTheme.typography.titleSmall, color = HealthExcellent)
                                Text(
                                    "لا توجد اختناقات في الواي فاي أو DNS أو خط الإنترنت حالياً.",
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                        }
                    }
                }
            } else {
                items(report.issues, key = { it.id }) { issue ->
                    IssueCard(
                        issue = issue,
                        onFixClick = {
                            if (issue.fixActionType == FixActionType.COPY_ISP_COMPLAINT) {
                                val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                cb?.setPrimaryClip(ClipData.newPlainText("ISP Complaint", report.ispComplaintText))
                            }
                            onExecuteFix(issue)
                        }
                    )
                }
            }

            // Channel Congestion Spectrum Chart
            item {
                ChannelSpectrumChartCard(
                    scores24 = report.channelScores24,
                    scores5 = report.channelScores5,
                    bestChannel24 = report.bestChannel24,
                    currentChannel24 = report.currentChannel24,
                    nearbyCount = report.nearbyNetworkCount,
                    wifiScanPerformed = report.wifiScanPerformed,
                    onRequestScan = {
                        if (hasWifiPermission) onRunFullDiagnosis(true)
                        else onRequestWifiScanPermission()
                    }
                )
            }

            // Latency / Jitter / Packet Loss Matrix
            if (report.latencyResults.isNotEmpty()) {
                item {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            SectionHeader(
                                title = "اختبار البنق وفقدان الحزم (RTT)",
                                badge = report.downloadThroughputMbps?.let { "${it} Mbps" }
                            )
                            report.latencyResults.forEachIndexed { idx, res ->
                                val statusColor = when {
                                    !res.reachable || res.packetLossPercent >= 25 -> HealthCritical
                                    res.avgMs >= 100.0 || res.packetLossPercent > 0 -> HealthFair
                                    else -> HealthExcellent
                                }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(res.label, style = MaterialTheme.typography.labelLarge)
                                        LtrMonoText(
                                            text = "${res.host}:${res.port}",
                                            style = MonoMetricStyle.copy(fontSize = 11.sp),
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Column(horizontalAlignment = Alignment.End) {
                                        LtrMonoText(
                                            text = if (res.reachable) "${res.avgMs} ms" else "Unreachable",
                                            style = MonoMetricStyle.copy(fontSize = 13.5.sp),
                                            color = statusColor
                                        )
                                        LtrMonoText(
                                            text = "Jit ${res.jitterMs} • Loss ${res.packetLossPercent}%",
                                            style = MonoMetricStyle.copy(fontSize = 10.sp),
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                if (idx < report.latencyResults.lastIndex) {
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                                }
                            }
                        }
                    }
                }
            }

            // DNS Speed Race Results
            if (report.dnsResults.isNotEmpty()) {
                item {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            SectionHeader(
                                title = "سباق سرعة خوادم DNS",
                                badge = report.dnsWinner?.primaryIp
                            )
                            report.dnsResults.forEachIndexed { idx, dns ->
                                val isWinner = idx == 0 && dns.reachable
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = if (isWinner) HealthExcellent.copy(alpha = 0.14f)
                                    else MaterialTheme.colorScheme.surfaceContainerHigh,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = if (isWinner) "★ ${dns.label} (الأسرع)" else dns.label,
                                                style = MaterialTheme.typography.labelLarge,
                                                color = if (isWinner) HealthExcellent else MaterialTheme.colorScheme.onSurface
                                            )
                                            LtrMonoText(
                                                text = "${dns.primaryIp} / ${dns.secondaryIp}",
                                                style = MonoMetricStyle.copy(fontSize = 11.sp),
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        LtrMonoText(
                                            text = if (dns.reachable) "${dns.resolveMs} ms" else "Timeout",
                                            style = MonoMetricStyle.copy(fontSize = 13.sp),
                                            color = if (isWinner) HealthExcellent else if (dns.reachable) MaterialTheme.colorScheme.onSurface else HealthCritical
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Ready-to-copy ISP Technical Complaint
            item {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, VioletPrimaryDark.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        SectionHeader(title = "رسالة شكوى تقنية جاهزة للشركة", badge = "111 / 888 / 110 / 333")
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = report.ispComplaintText,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                        Button(
                            onClick = {
                                val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                cb?.setPrimaryClip(ClipData.newPlainText("ISP Complaint", report.ispComplaintText))
                                onCopyComplaint(report.ispComplaintText)
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("copy_isp_complaint_btn")
                        ) {
                            Icon(Icons.Outlined.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("نسخ الشكوى بالأرقام الدقيقة لإرسالها للدعم")
                        }
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(16.dp)) }
    }
}

@Composable
private fun RadarPulseIndicator(isScanning: Boolean) {
    val transition = rememberInfiniteTransition(label = "radar")
    val pulse by transition.animateFloat(
        initialValue = 0.35f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(1100, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "pulse_radius"
    )
    Box(modifier = Modifier.size(86.dp), contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.size(86.dp)) {
            val r = size.minDimension / 2f
            drawCircle(
                color = CyanSecondaryDark.copy(alpha = 0.18f),
                radius = r * 0.92f,
                style = Stroke(width = 2.dp.toPx())
            )
            if (isScanning) {
                drawCircle(
                    color = CyanSecondaryDark.copy(alpha = (1f - pulse) * 0.7f),
                    radius = r * pulse,
                    style = Stroke(width = 3.dp.toPx())
                )
            }
            drawCircle(
                color = VioletPrimaryDark.copy(alpha = 0.25f),
                radius = r * 0.56f
            )
        }
        Icon(
            imageVector = Icons.Outlined.Speed,
            contentDescription = "فاحص السرعة",
            tint = CyanSecondaryDark,
            modifier = Modifier.size(30.dp)
        )
    }
}

@Composable
private fun StepRow(step: DiagnosticTestStep) {
    val tint = when (step.status) {
        ProbeStepStatus.PASSED -> HealthExcellent
        ProbeStepStatus.WARNING -> HealthFair
        ProbeStepStatus.FAILED -> HealthCritical
        ProbeStepStatus.RUNNING -> CyanSecondaryDark
        ProbeStepStatus.SKIPPED -> MaterialTheme.colorScheme.onSurfaceVariant
        ProbeStepStatus.PENDING -> MaterialTheme.colorScheme.outline
    }
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(modifier = Modifier.size(24.dp), contentAlignment = Alignment.Center) {
            when (step.status) {
                ProbeStepStatus.RUNNING -> CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    strokeWidth = 2.dp,
                    color = CyanSecondaryDark
                )
                ProbeStepStatus.PASSED -> Icon(Icons.Outlined.CheckCircle, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp))
                ProbeStepStatus.WARNING -> Icon(Icons.Outlined.WarningAmber, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp))
                ProbeStepStatus.FAILED -> Icon(Icons.Outlined.ErrorOutline, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp))
                else -> Box(
                    modifier = Modifier
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(tint.copy(alpha = 0.6f))
                )
            }
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(step.title, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold))
            Text(step.subtitle, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (!step.metricBadge.isNullOrBlank()) {
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = tint.copy(alpha = 0.16f)
            ) {
                LtrMonoText(
                    text = step.metricBadge,
                    style = MonoMetricStyle.copy(fontSize = 10.5.sp),
                    color = tint,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                )
            }
        }
    }
}

@Composable
private fun IssueCard(
    issue: DiagnosedIssue,
    onFixClick: () -> Unit
) {
    val accent = when (issue.severity) {
        IssueSeverity.CRITICAL -> HealthCritical
        IssueSeverity.HIGH -> HealthPoor
        IssueSeverity.MEDIUM -> HealthFair
        IssueSeverity.LOW -> CyanSecondaryDark
        IssueSeverity.INFO -> VioletPrimaryDark
    }
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, accent.copy(alpha = 0.45f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = accent.copy(alpha = 0.16f)
                ) {
                    Text(
                        text = "${issue.severity.arabicLabel} • ${issue.category.arabicLabel}",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = accent,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
                if (issue.isFixed) {
                    Text(
                        text = "✓ تم التطبيق",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = HealthExcellent
                    )
                }
            }
            Text(
                text = issue.title,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = issue.rootCauseArabic,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth()
            ) {
                LtrMonoText(
                    text = issue.evidenceArabic,
                    style = MonoMetricStyle.copy(fontSize = 11.sp),
                    color = accent,
                    maxLines = 2,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                )
            }
            Button(
                onClick = onFixClick,
                enabled = !issue.isFixed || issue.fixActionType == FixActionType.COPY_ISP_COMPLAINT,
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (issue.isFixed) HealthExcellent else accent,
                    contentColor = Color(0xFF0E0B1A)
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("fix_btn_${issue.id}")
            ) {
                Icon(Icons.Outlined.AutoFixHigh, contentDescription = null, modifier = Modifier.size(17.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = if (issue.isFixed && issue.fixActionType != FixActionType.COPY_ISP_COMPLAINT) "تم تنفيذ الإصلاح" else issue.fixButtonLabel,
                    style = MaterialTheme.typography.labelLarge
                )
            }
        }
    }
}

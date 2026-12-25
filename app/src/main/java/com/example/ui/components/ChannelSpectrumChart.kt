package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.model.ChannelCongestionScore
import com.example.ui.theme.CyanSecondaryDark
import com.example.ui.theme.HealthCritical
import com.example.ui.theme.HealthExcellent
import com.example.ui.theme.HealthFair
import com.example.ui.theme.MonoMetricStyle

@Composable
fun ChannelSpectrumChartCard(
    scores24: List<ChannelCongestionScore>,
    scores5: List<ChannelCongestionScore>,
    bestChannel24: Int,
    currentChannel24: Int?,
    nearbyCount: Int,
    wifiScanPerformed: Boolean,
    onRequestScan: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f))
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            SectionHeader(
                title = "تحليل زحام قنوات الواي فاي",
                badge = if (wifiScanPerformed) "$nearbyCount شبكة" else "غير مفحوص"
            )

            if (!wifiScanPerformed) {
                Text(
                    text = "اضغط «فحص زحام القنوات» لمسح شبكات الجيران الفعلية وتحديد أنظف قناة (1 أو 6 أو 11) لمنع التداخل والتقطيع.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Surface(
                    onClick = onRequestScan,
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Box(
                        modifier = Modifier.padding(vertical = 12.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "تشغيل مسح قنوات الواي فاي الآن",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    }
                }
            } else {
                // 2.4 GHz Congestion Bar Spectrum (LTR so CH 1 -> CH 13 read naturally)
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "2.4 GHz Interference (1–13) — Best: CH $bestChannel24",
                            style = MonoMetricStyle.copy(fontSize = 11.5.sp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        val gridColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                        Canvas(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(112.dp)
                        ) {
                            val count = scores24.size.coerceAtLeast(1)
                            val slotW = size.width / count
                            val barW = slotW * 0.62f
                            val maxH = size.height - 12.dp.toPx()

                            // Horizontal baseline & mid guide
                            drawLine(gridColor, Offset(0f, maxH), Offset(size.width, maxH), 1.dp.toPx())
                            drawLine(gridColor, Offset(0f, maxH / 2f), Offset(size.width, maxH / 2f), 1.dp.toPx())

                            scores24.forEachIndexed { idx, ch ->
                                val barRatio = (ch.overlapScore / 100.0).toFloat().coerceIn(0.08f, 1f)
                                val barH = maxH * barRatio
                                val x = idx * slotW + (slotW - barW) / 2f
                                val y = maxH - barH

                                val barColor = when {
                                    ch.isRecommended -> HealthExcellent
                                    ch.isCurrent -> CyanSecondaryDark
                                    ch.overlapScore >= 70.0 -> HealthCritical
                                    ch.overlapScore >= 42.0 -> HealthFair
                                    else -> Color(0xFF7B6BB0)
                                }

                                drawRoundRect(
                                    color = barColor,
                                    topLeft = Offset(x, y),
                                    size = Size(barW, barH),
                                    cornerRadius = CornerRadius(5.dp.toPx(), 5.dp.toPx())
                                )
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            scores24.forEach { ch ->
                                val txtColor = when {
                                    ch.isRecommended -> HealthExcellent
                                    ch.isCurrent -> CyanSecondaryDark
                                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                                }
                                Text(
                                    text = "${ch.channel}",
                                    style = MonoMetricStyle.copy(
                                        fontSize = 10.sp,
                                        fontWeight = if (ch.isRecommended || ch.isCurrent) FontWeight.Bold else FontWeight.Normal
                                    ),
                                    color = txtColor
                                )
                            }
                        }
                    }
                }

                // Legend
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    LegendDot(HealthExcellent, "الأنظف (CH $bestChannel24)")
                    if (currentChannel24 != null) {
                        LegendDot(CyanSecondaryDark, "الحالية (CH $currentChannel24)")
                    }
                    LegendDot(HealthCritical, "مزدحم جداً")
                }

                // 5 GHz compact chips
                if (scores5.isNotEmpty()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        LtrMonoText(
                            text = "5G:",
                            style = MonoMetricStyle.copy(fontSize = 11.sp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        scores5.forEach { ch ->
                            val chipColor = if (ch.isRecommended) HealthExcellent else MaterialTheme.colorScheme.surfaceContainerHigh
                            val textColor = if (ch.isRecommended) Color(0xFF002D1C) else MaterialTheme.colorScheme.onSurface
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = chipColor
                            ) {
                                LtrMonoText(
                                    text = "CH${ch.channel}",
                                    style = MonoMetricStyle.copy(fontSize = 10.5.sp),
                                    color = textColor,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LegendDot(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(color)
        )
        Spacer(modifier = Modifier.width(4.dp))
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

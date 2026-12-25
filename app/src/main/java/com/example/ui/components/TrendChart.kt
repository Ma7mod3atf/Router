package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.example.data.local.DslSnapshotEntity
import com.example.ui.theme.CyanSecondaryDark
import com.example.ui.theme.VioletPrimaryDark

@Composable
fun DslTrendChartCard(
    snapshots: List<DslSnapshotEntity>,
    modifier: Modifier = Modifier
) {
    val ordered = snapshots.reversed()
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "سجل استقرار الخط والسرعة",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "${ordered.size} قراءة محفوظة",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (ordered.size < 2) {
                Text(
                    text = "سيظهر الرسم البياني تلقائياً بعد تسجيل قراءتين أو أكثر لخط الإنترنت.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 20.dp)
                )
            } else {
                val speedColor = CyanSecondaryDark
                val snrColor = VioletPrimaryDark
                val gridColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)

                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(140.dp)
                ) {
                    val w = size.width
                    val h = size.height
                    val padY = 14.dp.toPx()
                    val usableH = (h - padY * 2).coerceAtLeast(1f)

                    // Grid lines
                    for (i in 0..3) {
                        val y = padY + (usableH * i / 3f)
                        drawLine(gridColor, Offset(0f, y), Offset(w, y), strokeWidth = 1.dp.toPx())
                    }

                    val maxDown = (ordered.maxOf { it.downstreamKbps }.coerceAtLeast(1000)).toFloat()
                    val maxSnr = (ordered.maxOf { it.snrDownDb }.coerceAtLeast(25.0)).toFloat()
                    val stepX = w / (ordered.size - 1).coerceAtLeast(1)

                    // Speed line + area fill
                    val speedPath = Path()
                    val areaPath = Path()
                    ordered.forEachIndexed { idx, s ->
                        val x = idx * stepX
                        val y = padY + usableH * (1f - (s.downstreamKbps / maxDown).coerceIn(0f, 1f))
                        if (idx == 0) {
                            speedPath.moveTo(x, y)
                            areaPath.moveTo(x, h)
                            areaPath.lineTo(x, y)
                        } else {
                            speedPath.lineTo(x, y)
                            areaPath.lineTo(x, y)
                        }
                    }
                    areaPath.lineTo(w, h)
                    areaPath.close()
                    drawPath(
                        path = areaPath,
                        brush = Brush.verticalGradient(
                            colors = listOf(speedColor.copy(alpha = 0.28f), Color.Transparent)
                        )
                    )
                    drawPath(
                        path = speedPath,
                        color = speedColor,
                        style = Stroke(width = 2.6.dp.toPx(), cap = StrokeCap.Round)
                    )

                    // SNR line
                    val snrPath = Path()
                    ordered.forEachIndexed { idx, s ->
                        val x = idx * stepX
                        val y = padY + usableH * (1f - (s.snrDownDb.toFloat() / maxSnr).coerceIn(0f, 1f))
                        if (idx == 0) snrPath.moveTo(x, y) else snrPath.lineTo(x, y)
                    }
                    drawPath(
                        path = snrPath,
                        color = snrColor,
                        style = Stroke(width = 2.2.dp.toPx(), cap = StrokeCap.Round)
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    Text("● سرعة التحميل (Mbps)", style = MaterialTheme.typography.labelSmall, color = speedColor)
                    Text("● هامش التشويش SNR (dB)", style = MaterialTheme.typography.labelSmall, color = snrColor)
                }
            }
        }
    }
}

package com.example.domain.analyzer

import com.example.domain.model.ChannelCongestionScore
import com.example.domain.model.DiagnosedIssue
import com.example.domain.model.DiagnosticCategory
import com.example.domain.model.DiagnosticTestStep
import com.example.domain.model.DnsTimingResult
import com.example.domain.model.DoctorReport
import com.example.domain.model.EgyptianIsp
import com.example.domain.model.FixActionType
import com.example.domain.model.HealthLevel
import com.example.domain.model.IssueSeverity
import com.example.domain.model.LatencyTargetResult
import com.example.domain.model.LineTechnology
import com.example.domain.model.NearbyWifiSummary
import com.example.domain.model.ProbeStepStatus
import com.example.domain.model.RouterDashboardData
import com.example.network.WifiChannelAnalyzer

/**
 * Comprehensive Root-Cause Slowness Diagnostic Engine ("طبيب الراوتر").
 * Evaluates 10 real-world failure modes across Egyptian ADSL/VDSL/Fiber setups:
 * 1. Local Wi-Fi / Gateway RTT & jitter bottleneck
 * 2. 2.4 GHz adjacent-channel congestion & overlap
 * 3. 5 GHz band underutilization or disabled
 * 4. Slow DNS resolution / suboptimal ISP DNS
 * 5. Low DSL SNR Margin (noise / splitter / copper wiring)
 * 6. High CRC / FEC line errors (packet retransmissions)
 * 7. Port cap / ISP speed gap (Max Attainable >> Current Sync)
 * 8. High Attenuation / cabinet distance bottleneck
 * 9. ISP routing loss / high external latency / peak-hour congestion
 * 10. Router overload / excessive active clients / outdated ADSL2+ mode
 */
object SlownessDoctorEngine {

    fun diagnose(
        dashboard: RouterDashboardData?,
        isp: EgyptianIsp,
        latencyResults: List<LatencyTargetResult>,
        dnsResults: List<DnsTimingResult>,
        systemDnsMs: Double,
        downloadMbps: Double?,
        nearbyNetworks: List<NearbyWifiSummary>,
        wifiScanPerformed: Boolean,
        steps: List<DiagnosticTestStep>,
        isDemoScan: Boolean = false
    ): DoctorReport {
        val issues = mutableListOf<DiagnosedIssue>()
        var score = 100

        val currentCh24 = dashboard?.wifiBands?.firstOrNull { !it.is5Ghz }?.channel?.toIntOrNull()
        val currentCh5 = dashboard?.wifiBands?.firstOrNull { it.is5Ghz }?.channel?.toIntOrNull()

        val (scores24, bestCh24) = WifiChannelAnalyzer.analyze24Ghz(nearbyNetworks, currentCh24)
        val (scores5, bestCh5) = WifiChannelAnalyzer.analyze5Ghz(nearbyNetworks, currentCh5)

        val gatewayProbe = latencyResults.firstOrNull { it.id == "gateway" }
        val extProbes = latencyResults.filter { it.id != "gateway" && it.reachable }
        val bestExt = extProbes.minByOrNull { it.avgMs }
        val worstLoss = latencyResults.filter { it.id != "gateway" }.maxOfOrNull { it.packetLossPercent } ?: 0
        val dnsWinner = dnsResults.firstOrNull { it.reachable }

        // 1) Local Wi-Fi / Gateway Bottleneck
        if (gatewayProbe != null && gatewayProbe.reachable) {
            if (gatewayProbe.avgMs >= 18.0 || gatewayProbe.jitterMs >= 12.0 || gatewayProbe.packetLossPercent > 0) {
                score -= if (gatewayProbe.packetLossPercent > 0 || gatewayProbe.avgMs >= 45.0) 22 else 14
                issues.add(
                    DiagnosedIssue(
                        id = "gateway_lag",
                        title = "اختناق بين هاتفك والراوتر (الواي فاي الداخلي)",
                        category = DiagnosticCategory.WIFI_LOCAL,
                        severity = if (gatewayProbe.packetLossPercent > 0 || gatewayProbe.avgMs >= 45.0) IssueSeverity.HIGH else IssueSeverity.MEDIUM,
                        rootCauseArabic = "زمن الوصول إلى الراوتر نفسه (${gatewayProbe.avgMs} ms) مرتفع أو غير مستقر؛ المشكلة غالباً من بُعدك عن الراوتر، أو الجدران، أو تداخل قنوات الواي فاي، أو إجهاد معالج الراوتر.",
                        evidenceArabic = "Gateway Avg: ${gatewayProbe.avgMs} ms • Jitter: ${gatewayProbe.jitterMs} ms • Loss: ${gatewayProbe.packetLossPercent}%",
                        fixButtonLabel = if (wifiScanPerformed) "التحويل لأفضل قناة (CH $bestCh24)" else "فحص زحام قنوات الواي فاي",
                        fixActionType = if (wifiScanPerformed) FixActionType.APPLY_WIFI_CHANNEL_24 else FixActionType.REQUEST_WIFI_SCAN,
                        targetChannel = bestCh24
                    )
                )
            }
        }

        // 2) 2.4 GHz Channel Congestion
        if (wifiScanPerformed && nearbyNetworks.isNotEmpty()) {
            val currentScore = scores24.firstOrNull { it.channel == currentCh24 }
                ?: scores24.maxByOrNull { if (it.directCount > 0) it.overlapScore else -1.0 }
            val bestScore = scores24.firstOrNull { it.channel == bestCh24 }
            val congestionGap = (currentScore?.overlapScore ?: 0.0) - (bestScore?.overlapScore ?: 0.0)

            if (currentCh24 != null && currentCh24 != bestCh24 && (currentScore?.overlapScore ?: 0.0) >= 42.0 && congestionGap >= 15.0) {
                score -= if ((currentScore?.overlapScore ?: 0.0) >= 70.0) 18 else 12
                issues.add(
                    DiagnosedIssue(
                        id = "wifi_ch24_congested",
                        title = "ازدحام وتداخل شديد على قناة الواي فاي 2.4 GHz (CH $currentCh24)",
                        category = DiagnosticCategory.WIFI_CHANNEL,
                        severity = if ((currentScore?.overlapScore ?: 0.0) >= 70.0) IssueSeverity.HIGH else IssueSeverity.MEDIUM,
                        rootCauseArabic = "يوجد ${currentScore?.directCount ?: 0} شبكات مجاورة تضغط على نفس قناتك وتُسبب إعادة إرسال للبيانات وتقطيعاً ملحوظاً، بينما القناة CH $bestCh24 أنظف بكثير.",
                        evidenceArabic = "تشويش CH $currentCh24: ${currentScore?.overlapScore?.toInt() ?: 0}%  مقابل  CH $bestCh24: ${bestScore?.overlapScore?.toInt() ?: 0}%",
                        fixButtonLabel = "حوّل للقناة الأنظف (CH $bestCh24)",
                        fixActionType = FixActionType.APPLY_WIFI_CHANNEL_24,
                        targetChannel = bestCh24
                    )
                )
            } else if (currentCh24 == null && (bestScore?.overlapScore ?: 0.0) < 40.0) {
                val maxCrowded = scores24.maxByOrNull { it.overlapScore }
                if ((maxCrowded?.overlapScore ?: 0.0) >= 60.0) {
                    issues.add(
                        DiagnosedIssue(
                            id = "wifi_ch24_auto_tip",
                            title = "ينصح بتثبيت قناة 2.4 GHz على CH $bestCh24",
                            category = DiagnosticCategory.WIFI_CHANNEL,
                            severity = IssueSeverity.LOW,
                            rootCauseArabic = "تم رصد ازدحام قوي حول القناة CH ${maxCrowded?.channel} (${maxCrowded?.overlapScore?.toInt()}%) بين الجيران؛ تثبيت الراوتر على CH $bestCh24 يمنع التداخل.",
                            evidenceArabic = "إجمالي شبكات حولك: ${nearbyNetworks.size} • أنظف قناة غير متداخلة: CH $bestCh24",
                            fixButtonLabel = "تثبيت القناة CH $bestCh24",
                            fixActionType = FixActionType.APPLY_WIFI_CHANNEL_24,
                            targetChannel = bestCh24
                        )
                    )
                }
            }
        } else if (!wifiScanPerformed && dashboard != null) {
            issues.add(
                DiagnosedIssue(
                    id = "wifi_scan_needed",
                    title = "لم يتم فحص زحام قنوات الجيران بعد",
                    category = DiagnosticCategory.WIFI_CHANNEL,
                    severity = IssueSeverity.INFO,
                    rootCauseArabic = "لتحديد ما إذا كان البطء بسبب تداخل قنوات الواي فاي مع شبكات الجيران، امنح إذن الموقع (مطلوب من أندرويد فقط لمسح الواي فاي) وابدأ المسح.",
                    evidenceArabic = "فحص الطيف 2.4 / 5 GHz غير مفعل في هذه الجلسة",
                    fixButtonLabel = "فحص زحام القنوات الآن",
                    fixActionType = FixActionType.REQUEST_WIFI_SCAN
                )
            )
        }

        // 3) 5 GHz Underutilization
        val band5 = dashboard?.wifiBands?.firstOrNull { it.is5Ghz }
        if (band5 != null && !band5.enabled) {
            score -= 6
            issues.add(
                DiagnosedIssue(
                    id = "wifi_5g_disabled",
                    title = "تردد 5 GHz السريع مغلق في راوترك",
                    category = DiagnosticCategory.WIFI_LOCAL,
                    severity = IssueSeverity.LOW,
                    rootCauseArabic = "راوترك يدعم شبكة 5 GHz الأسرع والأقل تشويشاً بكثير من 2.4 GHz، لكنها غير مفعلة حالياً.",
                    evidenceArabic = "Band 5 GHz: Disabled",
                    fixButtonLabel = "فتح إعدادات الواي فاي / البوابة",
                    fixActionType = FixActionType.OPEN_WEB_PORTAL
                )
            )
        }

        // 4) DNS Speed Bottleneck
        if (dnsWinner != null) {
            val currentDns = dashboard?.deviceInfo?.dnsPrimary ?: ""
            val isDefaultOrSlow = systemDnsMs >= 85.0 || (dnsWinner.resolveMs > 0.0 && currentDns != dnsWinner.primaryIp && systemDnsMs >= 50.0)
            if (isDefaultOrSlow || currentDns.startsWith("192.168.") || currentDns == "—") {
                if (systemDnsMs >= 95.0) score -= 10
                issues.add(
                    DiagnosedIssue(
                        id = "dns_slow",
                        title = "تأخير في استجابة DNS (بطء فتح المواقع والتطبيقات)",
                        category = DiagnosticCategory.DNS,
                        severity = if (systemDnsMs >= 120.0) IssueSeverity.HIGH else IssueSeverity.MEDIUM,
                        rootCauseArabic = "بطء DNS يجعل الصفحات تتأخر قبل أن تبدأ بالتحميل حتى لو كانت السرعة نفسها جيدة. الخادم الأسرع لك الآن هو ${dnsWinner.label}.",
                        evidenceArabic = "DNS الحالي: ${if (systemDnsMs > 0) "${systemDnsMs} ms" else "بطيء/غير محدد"} • الأسرع الآن: ${dnsWinner.primaryIp} (${dnsWinner.resolveMs} ms)",
                        fixButtonLabel = "تفعيل أسرع DNS (${dnsWinner.primaryIp})",
                        fixActionType = FixActionType.APPLY_DNS_PRESET,
                        targetDnsPrimary = dnsWinner.primaryIp,
                        targetDnsSecondary = dnsWinner.secondaryIp
                    )
                )
            }
        }

        // 5–8) Physical DSL Line Checks (from live router or H188A preview)
        val dsl = dashboard?.dslStats
        if (dsl != null && dsl.technology != LineTechnology.FIBER_GPON) {
            // 5) Low SNR Margin
            if (dsl.downstreamSnrDb in 0.1..7.9) {
                score -= if (dsl.downstreamSnrDb < 6.0) 28 else 18
                issues.add(
                    DiagnosedIssue(
                        id = "dsl_low_snr",
                        title = "هامش تشويش منخفض جداً (SNR ${dsl.downstreamSnrDb} dB)",
                        category = DiagnosticCategory.DSL_LINE,
                        severity = if (dsl.downstreamSnrDb < 6.0) IssueSeverity.CRITICAL else IssueSeverity.HIGH,
                        rootCauseArabic = "الخط النحاسي يعاني من تشويش كهربائي أو سلك متأكسد/إسبلتر تالف، مما يسبب بطئاً شديداً وانقطاعات متكررة.",
                        evidenceArabic = "Down SNR: ${dsl.downstreamSnrDb} dB (الآمن فوق 10–12 dB)",
                        fixButtonLabel = "نسخ رسالة شكوى للدعم الفني",
                        fixActionType = FixActionType.COPY_ISP_COMPLAINT
                    )
                )
            }

            // 6) High CRC Errors
            if (dsl.crcErrorsDown >= 150) {
                score -= if (dsl.crcErrorsDown >= 1000) 22 else 12
                issues.add(
                    DiagnosedIssue(
                        id = "dsl_crc_errors",
                        title = "أخطاء CRC مرتفعة على الخط (${dsl.crcErrorsDown} خطأ)",
                        category = DiagnosticCategory.DSL_LINE,
                        severity = if (dsl.crcErrorsDown >= 1000) IssueSeverity.CRITICAL else IssueSeverity.HIGH,
                        rootCauseArabic = "ارتفاع CRC يعني تلف حزم البيانات وإعادة إرسالها باستمرار، ما يظهر كتقطيع وتأخير (Lag) حتى مع سرعة تحميل عالية.",
                        evidenceArabic = "CRC Down: ${dsl.crcErrorsDown} • FEC: ${dsl.fecErrorsDown}",
                        fixButtonLabel = "عرض تفاصيل الخط / نسخ الشكوى",
                        fixActionType = FixActionType.OPEN_DSL_DETAILS
                    )
                )
            }

            // 7) Huge Gap between Max Attainable and Current Sync Rate (Port Cap / Throttling)
            if (dsl.downstreamMaxRateKbps > 0 && dsl.downstreamRateKbps > 0) {
                val ratio = dsl.downstreamRateKbps.toDouble() / dsl.downstreamMaxRateKbps
                val gapMbps = (dsl.downstreamMaxMbps - dsl.downstreamMbps)
                if (ratio < 0.55 && gapMbps >= 18.0) {
                    score -= 10
                    issues.add(
                        DiagnosedIssue(
                            id = "dsl_port_cap",
                            title = "خطك يتحمل سرعة أعلى بكثير من المفعلة حالياً",
                            category = DiagnosticCategory.ISP_ROUTING,
                            severity = IssueSeverity.MEDIUM,
                            rootCauseArabic = "الخط يتحمل حتى ${String.format("%.1f", dsl.downstreamMaxMbps)} Mbps لكن المزامنة الحالية ${String.format("%.1f", dsl.downstreamMbps)} Mbps فقط — قد يكون المنفذ مقفولاً على باقة أقل أو هناك تقييد سرعة (Throttling).",
                            evidenceArabic = "Sync: ${String.format("%.1f", dsl.downstreamMbps)} Mbps vs Max: ${String.format("%.1f", dsl.downstreamMaxMbps)} Mbps",
                            fixButtonLabel = "نسخ طلب رفع كفاءة/فحص المنفذ",
                            fixActionType = FixActionType.COPY_ISP_COMPLAINT
                        )
                    )
                }
            }

            // 8) Outdated ADSL2+ mode
            if (dsl.technology == LineTechnology.ADSL2_PLUS || dsl.technology == LineTechnology.ADSL_CLASSIC) {
                score -= 8
                issues.add(
                    DiagnosedIssue(
                        id = "dsl_adsl_legacy",
                        title = "الخط يعمل على تقنية ADSL القديمة وليست VDSL",
                        category = DiagnosticCategory.DSL_LINE,
                        severity = IssueSeverity.MEDIUM,
                        rootCauseArabic = "سرعة ADSL2+ محدودة نظرياً حول 16–24 Mbps؛ يمكنك ترقية المنفذ لـ VDSL في السنترال إذا كانت الكابينة تدعم ذلك.",
                        evidenceArabic = "Modulation: ${dsl.technology.label}",
                        fixButtonLabel = "عرض تفاصيل الخط الكاملة",
                        fixActionType = FixActionType.OPEN_DSL_DETAILS
                    )
                )
            }
        }

        // 9) External Routing / Peak-Hour Congestion / Packet Loss
        if (bestExt != null && gatewayProbe != null && gatewayProbe.avgMs < 15.0) {
            if (worstLoss >= 5 || bestExt.avgMs >= 100.0 || bestExt.jitterMs >= 25.0) {
                score -= if (worstLoss >= 15 || bestExt.avgMs >= 160.0) 24 else 14
                issues.add(
                    DiagnosedIssue(
                        id = "isp_routing_lag",
                        title = "بطء / فقدان حزم من جهة شركة الإنترنت (وليس الواي فاي)",
                        category = DiagnosticCategory.ISP_ROUTING,
                        severity = if (worstLoss >= 15 || bestExt.avgMs >= 160.0) IssueSeverity.CRITICAL else IssueSeverity.HIGH,
                        rootCauseArabic = "اتصالك بالراوتر الداخلي ممتاز (${gatewayProbe.avgMs} ms)، لكن الاتصال بالإنترنت الخارجي يعاني من تأخير أو فقدان حزم. الأسباب الشائعة: زحام وقت الذروة، انتهاء الباقة الأساسية، أو مشكلة توجيه لدى الشركة.",
                        evidenceArabic = "Gateway: ${gatewayProbe.avgMs} ms • External: ${bestExt.avgMs} ms • Loss: $worstLoss%",
                        fixButtonLabel = "نسخ رسالة شكوى للشركة",
                        fixActionType = FixActionType.COPY_ISP_COMPLAINT
                    )
                )
            }
        } else if (latencyResults.isNotEmpty() && extProbes.isEmpty()) {
            score -= 35
            issues.add(
                DiagnosedIssue(
                    id = "no_internet_ext",
                    title = "لا يوجد اتصال بالإنترنت الخارجي حالياً",
                    category = DiagnosticCategory.ISP_ROUTING,
                    severity = IssueSeverity.CRITICAL,
                    rootCauseArabic = "الهاتف لم يتمكن من الوصول لخوادم الإنترنت (1.1.1.1 / 8.8.8.8). تأكد من لمبة Internet/DSL في الراوتر أو تجديد الباقة.",
                    evidenceArabic = "External Packet Loss: 100%",
                    fixButtonLabel = "إعادة تشغيل الراوتر",
                    fixActionType = FixActionType.REBOOT_ROUTER
                )
            )
        }

        // 10) Device Hog / Router Congestion
        val activeDevices = dashboard?.devices?.count { it.isActive && !it.isBlocked } ?: 0
        if (activeDevices >= 8) {
            score -= 8
            issues.add(
                DiagnosedIssue(
                    id = "too_many_devices",
                    title = "عدد كبير من الأجهزة يستهلك السرعة ($activeDevices جهاز)",
                    category = DiagnosticCategory.DEVICES,
                    severity = IssueSeverity.MEDIUM,
                    rootCauseArabic = "توزيع سرعة الخط على $activeDevices أجهزة نشطة (خصوصاً البث أو التحديثات التلقائية) يسبب بطئاً واضحاً وارتفاع البنق.",
                    evidenceArabic = "Active Devices: $activeDevices",
                    fixButtonLabel = "مراجعة وحظر الأجهزة غير المعروفة",
                    fixActionType = FixActionType.OPEN_DEVICES
                )
            )
        }

        // Download Throughput Check vs Sync Rate
        if (downloadMbps != null && dsl != null && dsl.downstreamMbps > 8.0) {
            if (downloadMbps < dsl.downstreamMbps * 0.42 && downloadMbps < 12.0) {
                score -= 10
                issues.add(
                    DiagnosedIssue(
                        id = "throughput_gap",
                        title = "السرعة الفعلية أقل كثيراً من سرعة خط الراوتر",
                        category = DiagnosticCategory.ISP_ROUTING,
                        severity = IssueSeverity.MEDIUM,
                        rootCauseArabic = "مزامنة الراوتر ${String.format("%.1f", dsl.downstreamMbps)} Mbps لكن السرعة الواصلة فعلياً للهاتف ${String.format("%.1f", downloadMbps)} Mbps فقط (بسبب تحميل آخر بالمنزل، تقييد باقة، أو ضعف تغطية الواي فاي).",
                        evidenceArabic = "Actual Burst: ${String.format("%.1f", downloadMbps)} Mbps vs Sync: ${String.format("%.1f", dsl.downstreamMbps)} Mbps",
                        fixButtonLabel = "إعادة تشغيل الراوتر وتنشيط الجلسة",
                        fixActionType = FixActionType.REBOOT_ROUTER
                    )
                )
            }
        }

        val sortedIssues = issues.sortedBy {
            when (it.severity) {
                IssueSeverity.CRITICAL -> 0
                IssueSeverity.HIGH -> 1
                IssueSeverity.MEDIUM -> 2
                IssueSeverity.LOW -> 3
                IssueSeverity.INFO -> 4
            }
        }

        val clampedScore = score.coerceIn(5, 100)
        val health = when {
            clampedScore >= 86 -> HealthLevel.EXCELLENT
            clampedScore >= 70 -> HealthLevel.GOOD
            clampedScore >= 52 -> HealthLevel.FAIR
            clampedScore >= 35 -> HealthLevel.POOR
            else -> HealthLevel.CRITICAL
        }

        val topIssue = sortedIssues.firstOrNull { it.severity != IssueSeverity.INFO }
        val primaryTitle = topIssue?.title ?: "لا توجد اختناقات مؤثرة — أداء الشبكة ممتاز!"
        val summary = when {
            topIssue == null -> "اجتازت قنوات الواي فاي وDNS وخط الإنترنت جميع اختبارات الأداء بنجاح."
            else -> "تم تحديد السبب الأهم للبطء: «${topIssue.title}». يمكنك تطبيق الحل السريع بالأسفل بضغطة واحدة."
        }

        val complaint = buildIspComplaint(isp, dashboard, bestExt, worstLoss, sortedIssues)

        return DoctorReport(
            overallScore = clampedScore,
            healthLevel = health,
            primaryBottleneckTitle = primaryTitle,
            summaryArabic = summary,
            steps = steps,
            latencyResults = latencyResults,
            dnsResults = dnsResults,
            downloadThroughputMbps = downloadMbps,
            channelScores24 = scores24,
            channelScores5 = scores5,
            bestChannel24 = bestCh24,
            bestChannel5 = bestCh5,
            currentChannel24 = currentCh24,
            currentChannel5 = currentCh5,
            nearbyNetworkCount = nearbyNetworks.size,
            wifiScanPerformed = wifiScanPerformed,
            dnsWinner = dnsWinner,
            issues = sortedIssues,
            ispComplaintText = complaint,
            isDemoScan = isDemoScan
        )
    }

    private fun buildIspComplaint(
        isp: EgyptianIsp,
        dashboard: RouterDashboardData?,
        bestExt: LatencyTargetResult?,
        worstLoss: Int,
        issues: List<DiagnosedIssue>
    ): String {
        val ispName = if (isp == EgyptianIsp.AUTO) "خدمة عملاء الإنترنت" else isp.arabicName
        val info = dashboard?.deviceInfo
        val dsl = dashboard?.dslStats
        val topProblem = issues.firstOrNull { it.severity != IssueSeverity.INFO }?.title ?: "بطء وتذبذب في الخدمة"

        return buildString {
            appendLine("تحية طيبة $ispName،")
            appendLine("أواجه مشكلة في خط الإنترنت الأرضي: $topProblem")
            if (info != null) {
                appendLine("بيانات الراوتر: ${info.manufacturer} ${info.deviceType} (FW: ${info.softwareVersion})")
            }
            if (dsl != null && dsl.downstreamRateKbps > 0) {
                appendLine("التقنية: ${dsl.technology.label}")
                appendLine("سرعة التزامن (Sync): Down ${String.format("%.1f", dsl.downstreamMbps)} Mbps / Up ${String.format("%.1f", dsl.upstreamMbps)} Mbps")
                appendLine("السرعة القصوى (Max): Down ${String.format("%.1f", dsl.downstreamMaxMbps)} Mbps / Up ${String.format("%.1f", dsl.upstreamMaxMbps)} Mbps")
                appendLine("هامش التشويش SNR: ${dsl.downstreamSnrDb} dB | الفقد Attenuation: ${dsl.downstreamAttenuationDb} dB")
                appendLine("أخطاء CRC: ${dsl.crcErrorsDown} (Down) / ${dsl.crcErrorsUp} (Up)")
            }
            if (bestExt != null) {
                appendLine("قياس البنق الخارجي (${bestExt.host}): ${bestExt.avgMs} ms | Jitter: ${bestExt.jitterMs} ms | Packet Loss: $worstLoss%")
            }
            append("برجاء فحص الخط والمنفذ (Reset Port) والتأكد من عدم وجود تشويش أو تقييد غير مبرر على السرعة.")
        }
    }

    fun demoSteps(): List<DiagnosticTestStep> = listOf(
        DiagnosticTestStep("gw", "فحص استجابة الراوتر الداخلي", "192.168.1.1 (TCP RTT)", ProbeStepStatus.PASSED, "3.4 ms"),
        DiagnosticTestStep("ext", "فحص البنق وفقدان الحزم الخارجي", "Cloudflare / Google / Quad9", ProbeStepStatus.WARNING, "78 ms"),
        DiagnosticTestStep("dns", "سباق سرعة خوادم DNS", "مقارنة 4 خوادم DNS عالمية", ProbeStepStatus.WARNING, "96 ms"),
        DiagnosticTestStep("bw", "اختبار سرعة التحميل الفعلي", "دفعة قياس آمنة (1.5 MB)", ProbeStepStatus.PASSED, "28.4 Mbps"),
        DiagnosticTestStep("wifi", "مسح زحام وتداخل قنوات الواي فاي", "8 شبكات مجاورة — CH 6 مزدحم", ProbeStepStatus.WARNING, "CH 11 أنظف"),
        DiagnosticTestStep("dsl", "تحليل خط ADSL/VDSL والتشويش", "SNR / Attenuation / CRC", ProbeStepStatus.PASSED, "SNR 16.4")
    )
}

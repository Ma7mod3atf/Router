package com.example.domain.model

enum class IssueSeverity(val arabicLabel: String) {
    CRITICAL("حرج جداً"),
    HIGH("مرتفع"),
    MEDIUM("متوسط"),
    LOW("بسيط"),
    INFO("معلومة")
}

enum class DiagnosticCategory(val arabicLabel: String) {
    WIFI_CHANNEL("قنوات الواي فاي"),
    WIFI_LOCAL("إشارة / اتصال داخلي"),
    DNS("سرعة DNS"),
    DSL_LINE("خط ADSL / VDSL"),
    ISP_ROUTING("مسار الشركة / الباقة"),
    DEVICES("الأجهزة المتصلة"),
    ROUTER_HEALTH("حالة الراوتر")
}

enum class ProbeStepStatus {
    PENDING,
    RUNNING,
    PASSED,
    WARNING,
    FAILED,
    SKIPPED
}

enum class FixActionType {
    APPLY_WIFI_CHANNEL_24,
    APPLY_WIFI_CHANNEL_5,
    APPLY_DNS_PRESET,
    REBOOT_ROUTER,
    OPEN_DEVICES,
    OPEN_DSL_DETAILS,
    OPEN_WEB_PORTAL,
    COPY_ISP_COMPLAINT,
    REQUEST_WIFI_SCAN
}

data class DiagnosticTestStep(
    val id: String,
    val title: String,
    val subtitle: String,
    val status: ProbeStepStatus = ProbeStepStatus.PENDING,
    val metricBadge: String? = null
)

data class LatencyTargetResult(
    val id: String,
    val label: String,
    val host: String,
    val port: Int,
    val avgMs: Double,
    val minMs: Double,
    val maxMs: Double,
    val jitterMs: Double,
    val packetLossPercent: Int,
    val reachable: Boolean
)

data class DnsTimingResult(
    val label: String,
    val primaryIp: String,
    val secondaryIp: String,
    val resolveMs: Double,
    val reachable: Boolean
)

data class NearbyWifiSummary(
    val ssid: String,
    val bssid: String,
    val frequencyMhz: Int,
    val channel: Int,
    val rssiDbm: Int,
    val is5Ghz: Boolean
)

data class ChannelCongestionScore(
    val channel: Int,
    val is5Ghz: Boolean,
    val directCount: Int,
    val overlapScore: Double, // 0 = completely clean, 100 = heavily congested
    val isCurrent: Boolean = false,
    val isRecommended: Boolean = false
)

data class DiagnosedIssue(
    val id: String,
    val title: String,
    val category: DiagnosticCategory,
    val severity: IssueSeverity,
    val rootCauseArabic: String,
    val evidenceArabic: String,
    val fixButtonLabel: String,
    val fixActionType: FixActionType,
    val targetChannel: Int? = null,
    val targetDnsPrimary: String? = null,
    val targetDnsSecondary: String? = null,
    val isFixed: Boolean = false
)

data class DoctorReport(
    val timestampMillis: Long = System.currentTimeMillis(),
    val overallScore: Int, // 0..100
    val healthLevel: HealthLevel,
    val primaryBottleneckTitle: String,
    val summaryArabic: String,
    val steps: List<DiagnosticTestStep>,
    val latencyResults: List<LatencyTargetResult>,
    val dnsResults: List<DnsTimingResult>,
    val downloadThroughputMbps: Double? = null,
    val channelScores24: List<ChannelCongestionScore>,
    val channelScores5: List<ChannelCongestionScore>,
    val bestChannel24: Int = 11,
    val bestChannel5: Int = 36,
    val currentChannel24: Int? = null,
    val currentChannel5: Int? = null,
    val nearbyNetworkCount: Int = 0,
    val wifiScanPerformed: Boolean = false,
    val dnsWinner: DnsTimingResult? = null,
    val issues: List<DiagnosedIssue>,
    val ispComplaintText: String,
    val isDemoScan: Boolean = false
)

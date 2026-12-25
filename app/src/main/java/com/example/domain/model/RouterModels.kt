package com.example.domain.model

enum class EgyptianIsp(val arabicName: String, val shortCode: String) {
    AUTO("اكتشاف تلقائي", "AUTO"),
    WE("WE / المصرية للاتصالات", "WE"),
    VODAFONE("فودافون مصر", "VF"),
    ORANGE("أورنج مصر", "OR"),
    ETISALAT("e& مصر (اتصالات)", "e&")
}

enum class RouterProtocol(val displayName: String, val shortLabel: String) {
    AUTO("اكتشاف وتجربة الكل تلقائياً", "AUTO"),
    ZTE_LUA_V2("ZTE Lua/XML (H188A / H168N V3.5 / H288A)", "ZTE-LUA"),
    ZTE_LEGACY_GCH("ZTE Legacy .gch (H108N / H168N V2-V3.1)", "ZTE-GCH"),
    HUAWEI_SCRAM("Huawei SCRAM (DG8045 / HG630 V2 / DN8245V)", "HW-SCRAM"),
    HUAWEI_LEGACY("Huawei Legacy (HG531 / HG532n / HG532e)", "HW-OLD"),
    TPLINK_DLINK("TP-Link / D-Link (VN020 / W9970 / DSL-2750U)", "TP/DL"),
    SMART_WEBVIEW("بوابة المتصفح الذكية (بديل مضمون 100%)", "WEBVIEW")
}

enum class LineTechnology(val label: String) {
    VDSL2_35B("VDSL2 Profile 35b"),
    VDSL2_17A("VDSL2 Profile 17a"),
    VDSL2_8B("VDSL2 Profile 8b"),
    ADSL2_PLUS("ADSL2+"),
    ADSL_CLASSIC("ADSL / G.DMT"),
    FIBER_GPON("Fiber GPON"),
    UNKNOWN("غير معروف")
}

enum class ConnectionInterface {
    WIFI_24,
    WIFI_5,
    LAN,
    UNKNOWN
}

enum class HealthLevel(val arabicLabel: String) {
    EXCELLENT("ممتاز"),
    GOOD("جيد جداً"),
    FAIR("مقبول"),
    POOR("ضعيف"),
    CRITICAL("حرج")
}

enum class LogSeverity {
    INFO,
    TRYING,
    SUCCESS,
    WARNING,
    ERROR
}

data class DiagnosticLogEntry(
    val timestamp: String,
    val step: String,
    val detail: String,
    val severity: LogSeverity = LogSeverity.INFO
)

data class KnownRouterModel(
    val id: String,
    val brand: String,
    val modelName: String,
    val firmwareHint: String,
    val protocol: RouterProtocol,
    val defaultIp: String = "192.168.1.1",
    val defaultUser: String = "admin",
    val passwordHint: String,
    val supportedIsps: List<EgyptianIsp>,
    val supports5Ghz: Boolean,
    val generationTag: String
)

data class DeviceInfo(
    val deviceType: String = "غير معروف",
    val manufacturer: String = "غير معروف",
    val serialNumber: String = "—",
    val hardwareVersion: String = "—",
    val softwareVersion: String = "—",
    val bootVersion: String = "—",
    val uptimeText: String = "—",
    val wanIp: String = "—",
    val macAddress: String = "—",
    val dnsPrimary: String = "—",
    val dnsSecondary: String = "—",
    val gatewayIp: String = "192.168.1.1",
    val activeProtocol: RouterProtocol = RouterProtocol.AUTO
)

data class DslStats(
    val status: String = "Showtime",
    val technology: LineTechnology = LineTechnology.UNKNOWN,
    val annexType: String = "Annex A/L/M",
    val downstreamRateKbps: Int = 0,
    val upstreamRateKbps: Int = 0,
    val downstreamMaxRateKbps: Int = 0,
    val upstreamMaxRateKbps: Int = 0,
    val downstreamSnrDb: Double = 0.0,
    val upstreamSnrDb: Double = 0.0,
    val downstreamAttenuationDb: Double = 0.0,
    val upstreamAttenuationDb: Double = 0.0,
    val downstreamPowerDbm: Double = 0.0,
    val upstreamPowerDbm: Double = 0.0,
    val crcErrorsDown: Int = 0,
    val crcErrorsUp: Int = 0,
    val fecErrorsDown: Int = 0,
    val hecErrorsDown: Int = 0,
    val lineUptime: String = "—"
) {
    val downstreamMbps: Double get() = downstreamRateKbps / 1000.0
    val upstreamMbps: Double get() = upstreamRateKbps / 1000.0
    val downstreamMaxMbps: Double get() = downstreamMaxRateKbps / 1000.0
    val upstreamMaxMbps: Double get() = upstreamMaxRateKbps / 1000.0
}

data class WifiBandConfig(
    val bandLabel: String, // "2.4 GHz" or "5 GHz"
    val is5Ghz: Boolean,
    val enabled: Boolean = true,
    val ssid: String = "",
    val password: String = "",
    val hidden: Boolean = false,
    val channel: String = "Auto",
    val securityMode: String = "WPA2-PSK",
    val txPowerPercent: Int = 100,
    val connectedCount: Int = 0
)

data class ConnectedDevice(
    val id: String,
    val hostName: String,
    val customAlias: String? = null,
    val ipAddress: String,
    val macAddress: String,
    val connectionInterface: ConnectionInterface = ConnectionInterface.WIFI_24,
    val isActive: Boolean = true,
    val isBlocked: Boolean = false,
    val leaseTimeRemaining: String = "—"
) {
    val displayName: String get() = customAlias?.takeIf { it.isNotBlank() } ?: hostName.ifBlank { "جهاز غير مسمى" }
}

data class LineHealthAnalysis(
    val stabilityScore: Int, // 0..100
    val overallHealth: HealthLevel,
    val snrHealth: HealthLevel,
    val attenuationHealth: HealthLevel,
    val estimatedDistanceMeters: Int,
    val recommendedPackage: String,
    val lineEfficiencyPercent: Int,
    val summaryArabic: String,
    val tips: List<String>
)

data class RouterCredentials(
    val host: String = "192.168.1.1",
    val username: String = "admin",
    val password: String = "",
    val preferHttps: Boolean = false,
    val customPort: Int? = null,
    val preferredProtocol: RouterProtocol = RouterProtocol.AUTO,
    val isp: EgyptianIsp = EgyptianIsp.AUTO,
    val modelHint: String = ""
)

data class RouterDashboardData(
    val deviceInfo: DeviceInfo,
    val dslStats: DslStats,
    val wifiBands: List<WifiBandConfig>,
    val devices: List<ConnectedDevice>,
    val isDemoMode: Boolean = false,
    val baseUrlUsed: String = "http://192.168.1.1",
    val lastSyncedMillis: Long = System.currentTimeMillis()
)

data class DnsPreset(
    val name: String,
    val description: String,
    val primary: String,
    val secondary: String
)

sealed interface ConnectionUiState {
    data object Idle : ConnectionUiState
    data class Connecting(
        val progressMessage: String,
        val currentStrategyIndex: Int,
        val totalStrategies: Int,
        val currentProtocolName: String
    ) : ConnectionUiState
    data class Connected(val data: RouterDashboardData) : ConnectionUiState
    data class Failed(
        val title: String,
        val reason: String,
        val suggestWebFallback: Boolean = true
    ) : ConnectionUiState
}

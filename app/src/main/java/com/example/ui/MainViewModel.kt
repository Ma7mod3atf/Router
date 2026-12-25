package com.example.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.AppDatabase
import com.example.data.local.DeviceAliasEntity
import com.example.data.local.DslSnapshotEntity
import com.example.data.local.RouterProfileEntity
import com.example.data.local.RouterRepository
import com.example.domain.analyzer.DslAnalyzer
import com.example.domain.analyzer.SlownessDoctorEngine
import com.example.domain.model.ConnectionUiState
import com.example.domain.model.DeviceInfo
import com.example.domain.model.DiagnosedIssue
import com.example.domain.model.DiagnosticLogEntry
import com.example.domain.model.DiagnosticTestStep
import com.example.domain.model.DnsTimingResult
import com.example.domain.model.DoctorReport
import com.example.domain.model.DslStats
import com.example.domain.model.EgyptianIsp
import com.example.domain.model.FixActionType
import com.example.domain.model.LatencyTargetResult
import com.example.domain.model.LineHealthAnalysis
import com.example.domain.model.LogSeverity
import com.example.domain.model.ProbeStepStatus
import com.example.domain.model.RouterCredentials
import com.example.domain.model.RouterDashboardData
import com.example.domain.model.RouterProtocol
import com.example.domain.model.WifiBandConfig
import com.example.network.DemoRouterData
import com.example.network.NetworkProbeRunner
import com.example.network.RouterConnectionEngine
import com.example.network.RouterHtmlParsers
import com.example.network.RouterHttpClientFactory
import com.example.network.RouterOpResult
import com.example.network.SilentHeadlessRouterBridge
import com.example.network.WifiChannelAnalyzer
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class AppTab(val label: String) {
    CONNECT("الاتصال"),
    DASHBOARD("الرئيسية"),
    DOCTOR("الفحص"),
    DEVICES("الأجهزة"),
    WIFI("الواي فاي")
}

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val database = AppDatabase.getInstance(application)
    private val repository = RouterRepository(database.routerDao())
    private val clientFactory = RouterHttpClientFactory(application)
    private val engine = RouterConnectionEngine(clientFactory)
    private val headlessBridge = SilentHeadlessRouterBridge(application)
    private val timeFormat = SimpleDateFormat("HH:mm:ss", Locale.US)

    private val _selectedTab = MutableStateFlow(AppTab.CONNECT)
    val selectedTab: StateFlow<AppTab> = _selectedTab.asStateFlow()

    private val _showWebFallback = MutableStateFlow(false)
    val showWebFallback: StateFlow<Boolean> = _showWebFallback.asStateFlow()

    private val _showDslDetails = MutableStateFlow(false)
    val showDslDetails: StateFlow<Boolean> = _showDslDetails.asStateFlow()

    private val _darkTheme = MutableStateFlow(true)
    val darkTheme: StateFlow<Boolean> = _darkTheme.asStateFlow()

    private val _doctorScanning = MutableStateFlow(false)
    val doctorScanning: StateFlow<Boolean> = _doctorScanning.asStateFlow()

    private val _doctorSteps = MutableStateFlow<List<DiagnosticTestStep>>(initialDoctorSteps())
    val doctorSteps: StateFlow<List<DiagnosticTestStep>> = _doctorSteps.asStateFlow()

    private val _doctorReport = MutableStateFlow<DoctorReport?>(null)
    val doctorReport: StateFlow<DoctorReport?> = _doctorReport.asStateFlow()

    private val _hasWifiScanPermission = MutableStateFlow(WifiChannelAnalyzer.hasLocationPermission(application))
    val hasWifiScanPermission: StateFlow<Boolean> = _hasWifiScanPermission.asStateFlow()

    private val _credentials = MutableStateFlow(
        RouterCredentials(
            host = engine.detectGatewayIp() ?: "192.168.1.1",
            username = "admin",
            password = "",
            isp = EgyptianIsp.WE,
            preferredProtocol = RouterProtocol.AUTO,
            modelHint = "H188A"
        )
    )
    val credentials: StateFlow<RouterCredentials> = _credentials.asStateFlow()

    private val _isOnWifi = MutableStateFlow(engine.isOnWifi())
    val isOnWifi: StateFlow<Boolean> = _isOnWifi.asStateFlow()

    private val _currentSsid = MutableStateFlow(engine.getWifiSsid())
    val currentSsid: StateFlow<String?> = _currentSsid.asStateFlow()

    private val _connectionState = MutableStateFlow<ConnectionUiState>(ConnectionUiState.Idle)
    val connectionState: StateFlow<ConnectionUiState> = _connectionState.asStateFlow()

    private val _diagnosticLogs = MutableStateFlow<List<DiagnosticLogEntry>>(
        listOf(
            DiagnosticLogEntry(
                timestamp = timeFormat.format(Date()),
                step = "READY",
                detail = "المحرك متعدد البروتوكولات جاهز: ZTE Lua (H188A/H168N) • ZTE .gch • Huawei SCRAM (DG8045/HG630) • Huawei Legacy • TP-Link/D-Link • Smart WebView",
                severity = LogSeverity.INFO
            )
        )
    )
    val diagnosticLogs: StateFlow<List<DiagnosticLogEntry>> = _diagnosticLogs.asStateFlow()

    private val _snackbarMessage = MutableStateFlow<String?>(null)
    val snackbarMessage: StateFlow<String?> = _snackbarMessage.asStateFlow()

    val savedProfiles: StateFlow<List<RouterProfileEntity>> = repository.profiles
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val recentSnapshots: StateFlow<List<DslSnapshotEntity>> = repository.recentSnapshots
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val aliasesFlow: StateFlow<List<DeviceAliasEntity>> = repository.deviceAliases
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val activeDashboard: StateFlow<RouterDashboardData?> =
        combine(_connectionState, aliasesFlow) { conn, aliases ->
            val data = (conn as? ConnectionUiState.Connected)?.data ?: return@combine null
            val aliasMap = aliases.associateBy { it.macAddress.uppercase() }
            val enrichedDevices = data.devices.map { dev ->
                val alias = aliasMap[dev.macAddress.uppercase()]
                if (alias != null) {
                    dev.copy(
                        customAlias = alias.customName.ifBlank { dev.customAlias },
                        isBlocked = alias.isBlocked
                    )
                } else dev
            }
            data.copy(devices = enrichedDevices)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val lineAnalysis: StateFlow<LineHealthAnalysis?> =
        combine(activeDashboard) { arr ->
            arr.firstOrNull()?.dslStats?.let { DslAnalyzer.analyze(it) }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    fun selectTab(tab: AppTab) {
        _selectedTab.value = tab
    }

    fun toggleDarkTheme() {
        _darkTheme.value = !_darkTheme.value
    }

    fun openWebFallback() {
        _showWebFallback.value = true
    }

    fun closeWebFallback() {
        _showWebFallback.value = false
    }

    fun clearSnackbar() {
        _snackbarMessage.value = null
    }

    fun showMessage(message: String) {
        _snackbarMessage.value = message
    }

    fun refreshNetworkEnvironment() {
        _isOnWifi.value = engine.isOnWifi()
        _currentSsid.value = engine.getWifiSsid()
        engine.detectGatewayIp()?.let { detectedIp ->
            _credentials.update { it.copy(host = detectedIp) }
            appendLog("GATEWAY", "تم اكتشاف بوابة الراوتر تلقائياً: $detectedIp", LogSeverity.SUCCESS)
        } ?: appendLog("GATEWAY", "لم يُكتشف Wi-Fi نشط؛ تم إبقاء العنوان ${_credentials.value.host}", LogSeverity.WARNING)
    }

    fun updateCredentials(transform: (RouterCredentials) -> RouterCredentials) {
        _credentials.update(transform)
    }

    fun applySavedProfile(profile: RouterProfileEntity) {
        val isp = EgyptianIsp.entries.firstOrNull { it.shortCode == profile.ispCode } ?: EgyptianIsp.AUTO
        val proto = RouterProtocol.entries.firstOrNull { it.name == profile.protocolName } ?: RouterProtocol.AUTO
        _credentials.update {
            it.copy(
                host = profile.host,
                username = profile.username,
                isp = isp,
                preferredProtocol = proto,
                preferHttps = profile.preferHttps,
                modelHint = profile.modelName
            )
        }
        showMessage("تم تحميل بيانات ${profile.label} — أدخل كلمة المرور واضغط اتصال.")
    }

    fun deleteSavedProfile(id: Int) {
        viewModelScope.launch {
            repository.deleteProfile(id)
            showMessage("تم حذف الراوتر المحفوظ.")
        }
    }

    fun clearLogs() {
        _diagnosticLogs.value = listOf(
            DiagnosticLogEntry(timeFormat.format(Date()), "RESET", "تم مسح سجل التشخيص.", LogSeverity.INFO)
        )
    }

    fun connectAuto() {
        val creds = _credentials.value
        if (creds.host.isBlank()) {
            showMessage("من فضلك أدخل عنوان الراوتر (مثل 192.168.1.1).")
            return
        }
        _connectionState.value = ConnectionUiState.Connecting(
            progressMessage = "بدء الفحص التلقائي الذكي...",
            currentStrategyIndex = 0,
            totalStrategies = 6,
            currentProtocolName = "AUTO"
        )
        viewModelScope.launch {
            val result = engine.connectWithFallback(
                credentials = creds,
                onLog = { entry -> appendLog(entry) },
                onProgress = { msg, cur, total, label ->
                    _connectionState.value = ConnectionUiState.Connecting(msg, cur, total + 1, label)
                }
            )
            when (result) {
                is RouterOpResult.Success -> {
                    val data = result.value
                    _connectionState.value = ConnectionUiState.Connected(data)
                    _selectedTab.value = AppTab.DASHBOARD
                    saveConnectedProfileAndSnapshot(creds, data)
                    showMessage("تم الاتصال بنجاح براوتر ${data.deviceInfo.deviceType}!")
                }
                is RouterOpResult.Failure -> {
                    val reachable = engine.lastReachableUrl
                    if (!result.authRejected && reachable != null) {
                        _connectionState.value = ConnectionUiState.Connecting(
                            progressMessage = "محاولة 6/6: الدخول الصامت عبر محرك الجافاسكربت...",
                            currentStrategyIndex = 6,
                            totalStrategies = 6,
                            currentProtocolName = "AUTO-JS"
                        )
                        val bridgeRes = headlessBridge.connectSilently(
                            baseUrl = reachable,
                            credentials = creds,
                            cookieJar = engine.getCookieJar(),
                            onLog = { entry -> appendLog(entry) }
                        )
                        when (bridgeRes) {
                            is RouterOpResult.Success -> {
                                val data = bridgeRes.value
                                engine.onHeadlessSessionEstablished(reachable, data.deviceInfo.activeProtocol)
                                _connectionState.value = ConnectionUiState.Connected(data)
                                _selectedTab.value = AppTab.DASHBOARD
                                saveConnectedProfileAndSnapshot(creds, data)
                                showMessage("تم الاتصال وسحب بيانات ${data.deviceInfo.deviceType} تلقائياً!")
                            }
                            is RouterOpResult.Failure -> {
                                _connectionState.value = ConnectionUiState.Failed(
                                    title = if (bridgeRes.authRejected) "رفض الراوتر بيانات الدخول" else "تعذر إتمام الدخول التلقائي",
                                    reason = if (bridgeRes.authRejected) bridgeRes.reason else "${bridgeRes.reason}\nيمكنك نسخ سجل التشخيص بالأسفل لمراجعة رد الراوتر الدقيق.",
                                    suggestWebFallback = !bridgeRes.authRejected
                                )
                            }
                        }
                    } else {
                        _connectionState.value = ConnectionUiState.Failed(
                            title = if (result.authRejected) "رفض الراوتر بيانات الدخول" else "لم يكتمل الاتصال التلقائي",
                            reason = result.reason,
                            suggestWebFallback = !result.authRejected
                        )
                    }
                }
            }
        }
    }

    /**
     * Loads a clearly-badged preview profile replicating the user's exact attached screenshot:
     * ZTE ZXHN H188A / ZTEERUYM8P11391 / HW V2.0.2 / SW V2.0.1EG1T14_TE / Boot V1.0.2
     */
    fun launchDemoPreview() {
        val preview = DemoRouterData.createH188aPreview()
        _connectionState.value = ConnectionUiState.Connected(preview)
        _selectedTab.value = AppTab.DASHBOARD
        appendLog(
            "PREVIEW",
            "تم تشغيل وضع المعاينة التجريبية بطراز H188A (V2.0.1EG1T14_TE) مطابق للمرفق.",
            LogSeverity.INFO
        )
        viewModelScope.launch {
            val analysis = DslAnalyzer.analyze(preview.dslStats)
            repository.recordSnapshot(
                DslSnapshotEntity(
                    routerHost = preview.deviceInfo.gatewayIp,
                    routerModel = preview.deviceInfo.deviceType,
                    downstreamKbps = preview.dslStats.downstreamRateKbps,
                    upstreamKbps = preview.dslStats.upstreamRateKbps,
                    maxDownKbps = preview.dslStats.downstreamMaxRateKbps,
                    snrDownDb = preview.dslStats.downstreamSnrDb,
                    attenuationDownDb = preview.dslStats.downstreamAttenuationDb,
                    crcErrorsDown = preview.dslStats.crcErrorsDown,
                    stabilityScore = analysis.stabilityScore,
                    isDemo = true
                )
            )
        }
        showMessage("وضع المعاينة التجريبية نشط (بيانات تجريبية مطابقة لـ H188A).")
    }

    /**
     * Imports live Device Info & DSL stats extracted directly from the Smart WebView Fallback portal!
     */
    fun ingestFromWebPortal(rawTablePairsJson: Map<String, String>, pageUrl: String) {
        val host = _credentials.value.host.ifBlank { "192.168.1.1" }
        val existing = (connectionState.value as? ConnectionUiState.Connected)?.data
        val devInfo = if (rawTablePairsJson.isNotEmpty()) {
            RouterHtmlParsers.parseDeviceInfoFromMap(
                rawTablePairsJson,
                gatewayIp = host,
                protocol = RouterProtocol.SMART_WEBVIEW,
                manufacturerHint = existing?.deviceInfo?.manufacturer ?: "Router"
            )
        } else {
            existing?.deviceInfo ?: DeviceInfo(gatewayIp = host, activeProtocol = RouterProtocol.SMART_WEBVIEW)
        }

        val parsedDsl = if (rawTablePairsJson.isNotEmpty()) {
            RouterHtmlParsers.parseDslStatsFromMap(rawTablePairsJson)
        } else {
            existing?.dslStats ?: DslStats()
        }

        val mergedDsl = if (parsedDsl.downstreamRateKbps == 0 && existing != null) {
            existing.dslStats
        } else {
            parsedDsl
        }

        val updated = RouterDashboardData(
            deviceInfo = devInfo,
            dslStats = mergedDsl,
            wifiBands = existing?.wifiBands ?: RouterHtmlParsers.defaultWifiPlaceholder(),
            devices = existing?.devices ?: emptyList(),
            isDemoMode = false,
            baseUrlUsed = pageUrl
        )
        _connectionState.value = ConnectionUiState.Connected(updated)
        _showWebFallback.value = false
        _selectedTab.value = AppTab.DASHBOARD
        appendLog(
            "WEBVIEW",
            "تم استخراج ${rawTablePairsJson.size} حقل فعلي من بوابة المتصفح الذكية ($pageUrl).",
            LogSeverity.SUCCESS
        )
        showMessage("تم استيراد بيانات الراوتر الفعلية من الصفحة بنجاح (${rawTablePairsJson.size} حقل)!")
    }

    fun refreshDashboard() {
        val current = activeDashboard.value ?: return
        if (current.isDemoMode) {
            showMessage("أنت في وضع المعاينة التجريبية — اتصل براوترك الفعلي لقراءة حية.")
            return
        }
        connectAuto()
    }

    fun disconnect() {
        _connectionState.value = ConnectionUiState.Idle
        _selectedTab.value = AppTab.CONNECT
        appendLog("SESSION", "تم قطع الجلسة الحالية.", LogSeverity.INFO)
    }

    fun rebootRouter() {
        val current = activeDashboard.value ?: return
        if (current.isDemoMode) {
            showMessage("محاكاة: إعادة التشغيل غير متاحة في وضع المعاينة التجريبية.")
            return
        }
        viewModelScope.launch {
            when (val res = engine.rebootActiveRouter { appendLog(it) }) {
                is RouterOpResult.Success -> showMessage(res.value)
                is RouterOpResult.Failure -> showMessage(res.reason)
            }
        }
    }

    fun saveDeviceAlias(mac: String, newName: String, isBlocked: Boolean) {
        viewModelScope.launch {
            repository.saveAlias(mac, newName, isBlocked)
            showMessage(if (isBlocked) "تم تعليم الجهاز كمحظور محلياً." else "تم حفظ اسم الجهاز.")
        }
    }

    fun toggleDeviceBlock(mac: String, currentName: String, currentlyBlocked: Boolean) {
        viewModelScope.launch {
            repository.saveAlias(mac, currentName, !currentlyBlocked)
            showMessage(
                if (!currentlyBlocked)
                    "تم إضافة الجهاز لقائمة الحظر. لتطبيق الحظر على الراوتر مباشرة افتح البوابة الذكية."
                else
                    "تم إزالة الحظر عن الجهاز."
            )
        }
    }

    fun updateWifiConfig(updatedBand: WifiBandConfig) {
        val current = (connectionState.value as? ConnectionUiState.Connected)?.data ?: return
        val newList = current.wifiBands.map { if (it.is5Ghz == updatedBand.is5Ghz) updatedBand else it }
        _connectionState.value = ConnectionUiState.Connected(current.copy(wifiBands = newList))

        if (current.isDemoMode) {
            showMessage("تم تحديث إعدادات ${updatedBand.bandLabel} داخل وضع المعاينة التجريبية.")
            return
        }

        viewModelScope.launch {
            when (val res = engine.updateWifiOnActiveRouter(updatedBand) { appendLog(it) }) {
                is RouterOpResult.Success -> showMessage(res.value)
                is RouterOpResult.Failure -> showMessage(res.reason)
            }
        }
    }

    fun applyDnsPreset(primary: String, secondary: String, name: String) {
        val current = (connectionState.value as? ConnectionUiState.Connected)?.data ?: return
        val updatedInfo = current.deviceInfo.copy(dnsPrimary = primary, dnsSecondary = secondary)
        _connectionState.value = ConnectionUiState.Connected(current.copy(deviceInfo = updatedInfo))
        showMessage(
            if (current.isDemoMode) "تم تطبيق $name ($primary / $secondary) في وضع المعاينة."
            else "تم حفظ DNS المفضل ($primary / $secondary) — افتح البوابة الذكية لاعتماده على WAN."
        )
    }

    private fun saveConnectedProfileAndSnapshot(creds: RouterCredentials, data: RouterDashboardData) {
        viewModelScope.launch {
            val analysis = DslAnalyzer.analyze(data.dslStats)
            repository.saveProfile(
                RouterProfileEntity(
                    label = "${data.deviceInfo.manufacturer} ${data.deviceInfo.deviceType}",
                    host = creds.host,
                    username = creds.username,
                    ispCode = creds.isp.shortCode,
                    protocolName = data.deviceInfo.activeProtocol.name,
                    preferHttps = data.baseUrlUsed.startsWith("https"),
                    modelName = data.deviceInfo.deviceType,
                    lastSoftwareVersion = data.deviceInfo.softwareVersion
                )
            )
            if (data.dslStats.downstreamRateKbps > 0 || data.dslStats.downstreamSnrDb > 0.0) {
                repository.recordSnapshot(
                    DslSnapshotEntity(
                        routerHost = data.deviceInfo.gatewayIp,
                        routerModel = data.deviceInfo.deviceType,
                        downstreamKbps = data.dslStats.downstreamRateKbps,
                        upstreamKbps = data.dslStats.upstreamRateKbps,
                        maxDownKbps = data.dslStats.downstreamMaxRateKbps,
                        snrDownDb = data.dslStats.downstreamSnrDb,
                        attenuationDownDb = data.dslStats.downstreamAttenuationDb,
                        crcErrorsDown = data.dslStats.crcErrorsDown,
                        stabilityScore = analysis.stabilityScore,
                        isDemo = false
                    )
                )
            }
        }
    }

    fun openDslDetails() {
        _showDslDetails.value = true
    }

    fun closeDslDetails() {
        _showDslDetails.value = false
    }

    fun refreshWifiPermissionState() {
        _hasWifiScanPermission.value = WifiChannelAnalyzer.hasLocationPermission(getApplication())
    }

    fun runSlownessDiagnosis(includeWifiScan: Boolean) {
        if (_doctorScanning.value) return
        val dashboard = activeDashboard.value
        val creds = _credentials.value
        val isDemo = dashboard?.isDemoMode == true

        _doctorScanning.value = true
        _selectedTab.value = AppTab.DOCTOR
        _doctorSteps.value = initialDoctorSteps()

        viewModelScope.launch {
            if (isDemo) {
                runDemoDiagnosisFlow(dashboard!!, creds.isp)
                return@launch
            }

            val host = creds.host.trim()
                .removePrefix("http://")
                .removePrefix("https://")
                .substringBefore("/")
                .substringBefore(":")
                .ifBlank { "192.168.1.1" }

            // 1) Gateway RTT
            updateStep("gw", ProbeStepStatus.RUNNING, "...")
            val gwPort = if (creds.preferHttps) 443 else 80
            val gwProbe = NetworkProbeRunner.probeTcpTarget("gateway", "الراوتر الداخلي (Gateway)", host, gwPort, samples = 4)
            updateStep(
                "gw",
                when {
                    !gwProbe.reachable -> ProbeStepStatus.WARNING
                    gwProbe.avgMs >= 18.0 || gwProbe.packetLossPercent > 0 -> ProbeStepStatus.WARNING
                    else -> ProbeStepStatus.PASSED
                },
                if (gwProbe.reachable) "${gwProbe.avgMs} ms" else "No reply"
            )

            // 2) External Internet Latency / Jitter / Loss
            updateStep("ext", ProbeStepStatus.RUNNING, "...")
            val cf = NetworkProbeRunner.probeTcpTarget("cf", "Cloudflare (عالمي)", "1.1.1.1", 443, samples = 4)
            val gg = NetworkProbeRunner.probeTcpTarget("gg", "Google (عالمي)", "8.8.8.8", 443, samples = 4)
            val q9 = NetworkProbeRunner.probeTcpTarget("q9", "Quad9 (عالمي)", "9.9.9.9", 443, samples = 4)
            val latencyList = listOf(gwProbe, cf, gg, q9)
            val extBest = listOf(cf, gg, q9).filter { it.reachable }.minByOrNull { it.avgMs }
            updateStep(
                "ext",
                when {
                    extBest == null -> ProbeStepStatus.FAILED
                    extBest.avgMs >= 100.0 || extBest.packetLossPercent > 0 -> ProbeStepStatus.WARNING
                    else -> ProbeStepStatus.PASSED
                },
                extBest?.let { "${it.avgMs} ms" } ?: "Offline"
            )

            // 3) DNS Speed Race + System DNS lookup
            updateStep("dns", ProbeStepStatus.RUNNING, "...")
            val sysDnsMs = NetworkProbeRunner.measureSystemDnsLookupMs()
            val dnsList = NetworkProbeRunner.probeDnsRace()
            val dnsWinner = dnsList.firstOrNull { it.reachable }
            updateStep(
                "dns",
                when {
                    dnsWinner == null -> ProbeStepStatus.FAILED
                    sysDnsMs >= 85.0 -> ProbeStepStatus.WARNING
                    else -> ProbeStepStatus.PASSED
                },
                dnsWinner?.let { "${it.resolveMs} ms" } ?: "Timeout"
            )

            // 4) Safe Lightweight Download Throughput Burst (1.5 MB cap)
            updateStep("bw", ProbeStepStatus.RUNNING, "...")
            val downMbps = NetworkProbeRunner.measureQuickDownloadMbps()
            updateStep(
                "bw",
                when {
                    downMbps == null -> ProbeStepStatus.SKIPPED
                    downMbps < 6.0 -> ProbeStepStatus.WARNING
                    else -> ProbeStepStatus.PASSED
                },
                downMbps?.let { "$it Mbps" } ?: "N/A"
            )

            // 5) Real Wi-Fi Nearby Channel Spectrum Scan
            updateStep("wifi", ProbeStepStatus.RUNNING, "...")
            val canScanWifi = includeWifiScan && WifiChannelAnalyzer.hasLocationPermission(getApplication())
            _hasWifiScanPermission.value = WifiChannelAnalyzer.hasLocationPermission(getApplication())
            val nearby = if (canScanWifi) {
                WifiChannelAnalyzer.scanNearbyNetworks(getApplication())
            } else emptyList()
            updateStep(
                "wifi",
                when {
                    !canScanWifi -> ProbeStepStatus.SKIPPED
                    nearby.isEmpty() -> ProbeStepStatus.WARNING
                    else -> ProbeStepStatus.PASSED
                },
                if (canScanWifi) "${nearby.size} شبكة" else "إذن مطلوب"
            )

            // 6) DSL Line Noise & Errors Check
            updateStep("dsl", ProbeStepStatus.RUNNING, "...")
            val dsl = dashboard?.dslStats
            updateStep(
                "dsl",
                when {
                    dsl == null -> ProbeStepStatus.SKIPPED
                    dsl.downstreamSnrDb in 0.1..7.9 || dsl.crcErrorsDown >= 500 -> ProbeStepStatus.WARNING
                    else -> ProbeStepStatus.PASSED
                },
                if (dsl != null && dsl.downstreamSnrDb > 0) "SNR ${dsl.downstreamSnrDb}" else "غير متصل"
            )

            val report = SlownessDoctorEngine.diagnose(
                dashboard = dashboard,
                isp = creds.isp,
                latencyResults = latencyList,
                dnsResults = dnsList,
                systemDnsMs = sysDnsMs,
                downloadMbps = downMbps,
                nearbyNetworks = nearby,
                wifiScanPerformed = canScanWifi,
                steps = _doctorSteps.value,
                isDemoScan = false
            )
            _doctorReport.value = report
            _doctorScanning.value = false
            appendLog("DOCTOR", "اكتمل فحص البطء الشامل — النتيجة: ${report.overallScore}/100 (${report.primaryBottleneckTitle})", LogSeverity.SUCCESS)
        }
    }

    private suspend fun runDemoDiagnosisFlow(dashboard: RouterDashboardData, isp: EgyptianIsp) {
        val demoStepSeq = SlownessDoctorEngine.demoSteps()
        for (s in demoStepSeq) {
            updateStep(s.id, ProbeStepStatus.RUNNING, "...")
            delay(280)
            updateStep(s.id, s.status, s.metricBadge)
        }
        val demoLatency = listOf(
            LatencyTargetResult("gateway", "الراوتر الداخلي (Gateway)", "192.168.1.1", 80, 3.4, 2.8, 4.9, 0.7, 0, true),
            LatencyTargetResult("cf", "Cloudflare (عالمي)", "1.1.1.1", 443, 62.5, 58.1, 71.0, 4.2, 0, true),
            LatencyTargetResult("gg", "Google (عالمي)", "8.8.8.8", 443, 78.2, 71.0, 89.5, 6.8, 0, true),
            LatencyTargetResult("q9", "Quad9 (عالمي)", "9.9.9.9", 443, 84.1, 79.0, 93.4, 5.1, 0, true)
        )
        val demoDns = listOf(
            DnsTimingResult("Cloudflare DNS", "1.1.1.1", "1.0.0.1", 21.4, true),
            DnsTimingResult("Google DNS", "8.8.8.8", "8.8.4.4", 34.8, true),
            DnsTimingResult("AdGuard DNS", "94.140.14.14", "94.140.15.15", 49.2, true),
            DnsTimingResult("Quad9 DNS", "9.9.9.9", "149.112.112.112", 61.5, true)
        )
        val demoNets = WifiChannelAnalyzer.demoNearbyNetworks()
        val report = SlownessDoctorEngine.diagnose(
            dashboard = dashboard,
            isp = isp,
            latencyResults = demoLatency,
            dnsResults = demoDns,
            systemDnsMs = 96.4,
            downloadMbps = 28.4,
            nearbyNetworks = demoNets,
            wifiScanPerformed = true,
            steps = _doctorSteps.value,
            isDemoScan = true
        )
        _doctorReport.value = report
        _doctorScanning.value = false
        appendLog("DOCTOR", "اكتملت المعاينة التجريبية لفاحص البطء — تم رصد ازدحام قناة 6 وتأخير DNS.", LogSeverity.INFO)
    }

    fun executeDoctorFix(issue: DiagnosedIssue, onRequestWifiPermission: () -> Unit) {
        when (issue.fixActionType) {
            FixActionType.APPLY_WIFI_CHANNEL_24, FixActionType.APPLY_WIFI_CHANNEL_5 -> {
                val targetCh = issue.targetChannel ?: return
                val is5 = issue.fixActionType == FixActionType.APPLY_WIFI_CHANNEL_5
                val band = activeDashboard.value?.wifiBands?.firstOrNull { it.is5Ghz == is5 }
                if (band != null) {
                    updateWifiConfig(band.copy(channel = targetCh.toString()))
                } else {
                    showMessage("افتح «البوابة الذكية» لتثبيت القناة CH $targetCh يدوياً على الراوتر.")
                    _showWebFallback.value = true
                }
                markIssueFixed(issue.id)
            }
            FixActionType.APPLY_DNS_PRESET -> {
                val p = issue.targetDnsPrimary ?: "1.1.1.1"
                val s = issue.targetDnsSecondary ?: "1.0.0.1"
                applyDnsPreset(p, s, "أسرع DNS ($p)")
                markIssueFixed(issue.id)
            }
            FixActionType.REBOOT_ROUTER -> rebootRouter()
            FixActionType.OPEN_DEVICES -> _selectedTab.value = AppTab.DEVICES
            FixActionType.OPEN_DSL_DETAILS -> _showDslDetails.value = true
            FixActionType.OPEN_WEB_PORTAL -> _showWebFallback.value = true
            FixActionType.COPY_ISP_COMPLAINT -> showMessage("تم نسخ رسالة الشكوى بالأرقام الدقيقة!")
            FixActionType.REQUEST_WIFI_SCAN -> {
                if (WifiChannelAnalyzer.hasLocationPermission(getApplication())) {
                    runSlownessDiagnosis(includeWifiScan = true)
                } else {
                    onRequestWifiPermission()
                }
            }
        }
    }

    private fun markIssueFixed(issueId: String) {
        _doctorReport.update { report ->
            report?.copy(
                issues = report.issues.map { if (it.id == issueId) it.copy(isFixed = true) else it }
            )
        }
    }

    private fun updateStep(stepId: String, status: ProbeStepStatus, badge: String?) {
        _doctorSteps.update { list ->
            list.map { if (it.id == stepId) it.copy(status = status, metricBadge = badge) else it }
        }
    }

    private fun initialDoctorSteps(): List<DiagnosticTestStep> = listOf(
        DiagnosticTestStep("gw", "فحص استجابة الراوتر الداخلي", "اختبار اختناق الواي فاي المحلي (TCP RTT)"),
        DiagnosticTestStep("ext", "فحص البنق وفقدان الحزم الخارجي", "Cloudflare 1.1.1.1 • Google 8.8.8.8 • Quad9"),
        DiagnosticTestStep("dns", "سباق سرعة خوادم DNS", "اكتشاف أسرع خادم DNS لخطك"),
        DiagnosticTestStep("bw", "اختبار سرعة التحميل الفعلي", "دفعة قياس آمنة بحد أقصى 1.5 MB"),
        DiagnosticTestStep("wifi", "مسح زحام وتداخل قنوات الواي فاي", "تحليل 2.4 GHz (1–13) و 5 GHz"),
        DiagnosticTestStep("dsl", "تحليل خط ADSL/VDSL والتشويش", "SNR Margin • Attenuation • CRC • Max Rate")
    )

    private fun appendLog(entry: DiagnosticLogEntry) {
        _diagnosticLogs.update { (it + entry).takeLast(120) }
    }

    private fun appendLog(step: String, detail: String, severity: LogSeverity) {
        appendLog(DiagnosticLogEntry(timeFormat.format(Date()), step, detail, severity))
    }
}

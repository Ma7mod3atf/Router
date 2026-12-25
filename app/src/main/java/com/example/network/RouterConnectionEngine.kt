package com.example.network

import com.example.domain.model.DiagnosticLogEntry
import com.example.domain.model.LogSeverity
import com.example.domain.model.RouterCredentials
import com.example.domain.model.RouterDashboardData
import com.example.domain.model.RouterProtocol
import com.example.domain.model.WifiBandConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Orchestrates auto-discovery, fingerprinting, and multi-strategy fallback across ALL supported
 * Egyptian ISP routers (WE, Vodafone, Orange, e&). If one protocol fails, automatically tries the next.
 */
class RouterConnectionEngine(
    private val clientFactory: RouterHttpClientFactory
) {
    private val cookieJar = RouterCookieJar()
    private val drivers: List<RouterDriver> = listOf(
        ZteLuaDriver(),
        ZteLegacyGchDriver(),
        HuaweiScramDriver(),
        HuaweiLegacyDriver(),
        TpLinkDLinkDriver()
    )

    private var activeDriver: RouterDriver? = null
    private var activeBaseUrl: String? = null
    private var activeHost: String = "192.168.1.1"
    var lastReachableUrl: String? = null
        private set

    fun getCookieJar(): RouterCookieJar = cookieJar

    fun onHeadlessSessionEstablished(baseUrl: String, protocol: RouterProtocol) {
        activeBaseUrl = baseUrl.trimEnd('/')
        activeHost = baseUrl.substringAfter("://").substringBefore("/").substringBefore(":").ifBlank { activeHost }
        activeDriver = drivers.firstOrNull { it.protocol == protocol } ?: drivers.firstOrNull { it.protocol == RouterProtocol.ZTE_LUA_V2 }
    }

    private val timeFormat = SimpleDateFormat("HH:mm:ss", Locale.US)

    private fun logEntry(step: String, detail: String, severity: LogSeverity): DiagnosticLogEntry =
        DiagnosticLogEntry(
            timestamp = timeFormat.format(Date()),
            step = step,
            detail = detail,
            severity = severity
        )

    fun detectGatewayIp(): String? = clientFactory.detectGatewayIp()

    fun isOnWifi(): Boolean = clientFactory.isOnWifi()

    fun getWifiSsid(): String? = clientFactory.getCurrentWifiSsid()

    suspend fun connectWithFallback(
        credentials: RouterCredentials,
        onLog: (DiagnosticLogEntry) -> Unit,
        onProgress: (message: String, current: Int, total: Int, protocolLabel: String) -> Unit
    ): RouterOpResult<RouterDashboardData> = withContext(Dispatchers.IO) {
        cookieJar.clear()
        lastReachableUrl = null
        val host = credentials.host.trim()
            .removePrefix("http://")
            .removePrefix("https://")
            .substringBefore("/")
            .substringBefore(":")
            .ifBlank { "192.168.1.1" }
        activeHost = host

        val wifiStatus = if (clientFactory.isOnWifi()) {
            "متصل بالواي فاي (${clientFactory.getCurrentWifiSsid() ?: "Wi-Fi"})"
        } else {
            "تحذير: لا يوجد اتصال واي فاي نشط — تأكد أنك متصل بالراوتر"
        }
        onLog(logEntry("NET", wifiStatus, if (clientFactory.isOnWifi()) LogSeverity.INFO else LogSeverity.WARNING))

        val client = clientFactory.createClient(cookieJar, host, timeoutSeconds = 7L)
        val candidates = clientFactory.buildCandidateBaseUrls(host, credentials.preferHttps, credentials.customPort)

        var reachableUrl: String? = null
        var fingerprintHtml = ""
        var headersSummary = ""

        for (url in candidates) {
            onProgress("جاري فحص $url ...", 1, drivers.size + 1, "PROBE")
            onLog(logEntry("PROBE", "محاولة الوصول إلى $url ...", LogSeverity.TRYING))
            try {
                val req = Request.Builder().url("$url/").get().build()
                client.newCall(req).execute().use { resp ->
                    val body = resp.body?.string().orEmpty()
                    reachableUrl = url
                    fingerprintHtml = body
                    headersSummary = resp.headers.toString()
                    onLog(
                        logEntry(
                            "PROBE",
                            "تم الوصول بنجاح إلى $url (HTTP ${resp.code}, ${body.length} بايت)",
                            LogSeverity.SUCCESS
                        )
                    )
                }
                if (reachableUrl != null) break
            } catch (e: Throwable) {
                onLog(
                    logEntry(
                        "PROBE",
                        "لم يستجب $url (${e.javaClass.simpleName}: ${e.message?.take(60) ?: "timeout"})",
                        LogSeverity.WARNING
                    )
                )
            }
        }

        val targetUrl = reachableUrl
        lastReachableUrl = targetUrl
        if (targetUrl == null) {
            val msg = "تعذر الوصول إلى عنوان الراوتر ($host). تأكد من الاتصال بالواي فاي وعدم تفعيل VPN أو أن العنوان صحيح (مثلاً 192.168.1.1 أو 192.168.0.1)."
            onLog(logEntry("ERROR", msg, LogSeverity.ERROR))
            return@withContext RouterOpResult.Failure(msg)
        }

        val detected = RouterHtmlParsers.fingerprintProtocol(fingerprintHtml, headersSummary)
        if (detected != null) {
            onLog(logEntry("DETECT", "تم التعرف المبدئي على نوع الراوتر: ${detected.displayName}", LogSeverity.INFO))
        } else {
            onLog(logEntry("DETECT", "لم يُعرف الطراز من الصفحة الأولى — سيتم تجربة جميع البروتوكولات بالتسلسل", LogSeverity.INFO))
        }

        // Order drivers: user choice first, then fingerprinted choice, then all remaining drivers
        val orderedDrivers = buildDriverOrder(credentials.preferredProtocol, detected)
        val failures = mutableListOf<String>()

        for ((index, driver) in orderedDrivers.withIndex()) {
            onProgress(
                "محاولة ${index + 1}/${orderedDrivers.size}: ${driver.protocol.shortLabel}",
                index + 1,
                orderedDrivers.size,
                driver.protocol.shortLabel
            )
            onLog(logEntry(driver.protocol.shortLabel, "بدء محاولة الاتصال باستخدام ${driver.protocol.displayName}", LogSeverity.TRYING))

            val result = driver.loginAndFetch(
                client = client,
                cookieJar = cookieJar,
                baseUrl = targetUrl,
                credentials = credentials.copy(host = host)
            ) { step, detail, isErr ->
                onLog(logEntry(step, detail, if (isErr) LogSeverity.ERROR else LogSeverity.INFO))
            }

            when (result) {
                is RouterOpResult.Success -> {
                    activeDriver = driver
                    activeBaseUrl = targetUrl
                    onLog(
                        logEntry(
                            "DONE",
                            "نجح الاتصال الكامل عبر ${driver.protocol.shortLabel} (${result.value.deviceInfo.deviceType})",
                            LogSeverity.SUCCESS
                        )
                    )
                    return@withContext result
                }
                is RouterOpResult.Failure -> {
                    failures.add("${driver.protocol.shortLabel}: ${result.reason}")
                    onLog(logEntry(driver.protocol.shortLabel, result.reason, LogSeverity.WARNING))
                    if (result.authRejected) {
                        // Stop hammering if router explicitly rejected password or locked account
                        onLog(logEntry("STOP", "تم إيقاف المحاولات لحماية الراوتر من القفل المؤقت.", LogSeverity.ERROR))
                        return@withContext result
                    }
                }
            }
        }

        val summary = failures.take(2).joinToString(" | ")
        val finalReason = "استجاب الراوتر على $targetUrl لكن لم تنجح البروتوكولات المباشرة ($summary)."
        onLog(logEntry("FALLBACK", "الانتقال التلقائي لمحرك الدخول الصامت بجافاسكربت الراوتر...", LogSeverity.TRYING))
        return@withContext RouterOpResult.Failure(finalReason, authRejected = false)
    }

    suspend fun rebootActiveRouter(
        onLog: (DiagnosticLogEntry) -> Unit
    ): RouterOpResult<String> = withContext(Dispatchers.IO) {
        val driver = activeDriver
        val url = activeBaseUrl
        if (driver == null || url == null) {
            return@withContext RouterOpResult.Failure("لا يوجد اتصال نشط بالراوتر.")
        }
        val client = clientFactory.createClient(cookieJar, activeHost, timeoutSeconds = 10L)
        driver.reboot(client, cookieJar, url) { step, detail, isErr ->
            onLog(logEntry(step, detail, if (isErr) LogSeverity.ERROR else LogSeverity.INFO))
        }
    }

    suspend fun updateWifiOnActiveRouter(
        band: WifiBandConfig,
        onLog: (DiagnosticLogEntry) -> Unit
    ): RouterOpResult<String> = withContext(Dispatchers.IO) {
        val driver = activeDriver
        val url = activeBaseUrl
        if (driver == null || url == null) {
            return@withContext RouterOpResult.Failure("لا يوجد اتصال نشط بالراوتر.")
        }
        val client = clientFactory.createClient(cookieJar, activeHost, timeoutSeconds = 10L)
        driver.updateWifiBand(client, cookieJar, url, band) { step, detail, isErr ->
            onLog(logEntry(step, detail, if (isErr) LogSeverity.ERROR else LogSeverity.INFO))
        }
    }

    private fun buildDriverOrder(preferred: RouterProtocol, detected: RouterProtocol?): List<RouterDriver> {
        val ordered = mutableListOf<RouterDriver>()
        fun addIfPresent(proto: RouterProtocol?) {
            if (proto == null || proto == RouterProtocol.AUTO || proto == RouterProtocol.SMART_WEBVIEW) return
            drivers.firstOrNull { it.protocol == proto }?.let {
                if (it !in ordered) ordered.add(it)
            }
        }
        addIfPresent(preferred)
        addIfPresent(detected)
        drivers.forEach { if (it !in ordered) ordered.add(it) }
        return ordered
    }
}

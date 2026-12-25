package com.example.network

import com.example.domain.model.RouterCredentials
import com.example.domain.model.RouterDashboardData
import com.example.domain.model.RouterProtocol
import okhttp3.FormBody
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import org.json.JSONObject

/**
 * Legacy Huawei ADSL2+ driver for HG531 V1, HG532n, HG532e, HG556a, and older TE Data/Vodafone/Orange boxes.
 */
class HuaweiLegacyDriver : RouterDriver {
    override val protocol: RouterProtocol = RouterProtocol.HUAWEI_LEGACY

    private val jsonMedia = "application/json; charset=UTF-8".toMediaType()

    override fun loginAndFetch(
        client: OkHttpClient,
        cookieJar: RouterCookieJar,
        baseUrl: String,
        credentials: RouterCredentials,
        onLog: (step: String, detail: String, isError: Boolean) -> Unit
    ): RouterOpResult<RouterDashboardData> {
        val host = baseUrl.toHttpUrlOrNull()?.host ?: credentials.host
        onLog("HW-OLD", "فحص واجهة Huawei ADSL الكلاسيكية على $baseUrl ...", false)

        val landing = safeGet(client, "$baseUrl/") ?: return RouterOpResult.Failure("تعذر الوصول لصفحة راوتر Huawei القديم")
        val csrf = RouterHtmlParsers.extractHuaweiCsrf(landing)
        var loggedIn = false

        // Method 1: HG531 V1 /api/system/user_login with Base64 / SHA256
        if (csrf != null) {
            onLog("HW-OLD", "محاولة دخول عبر /api/system/user_login (Base64 + SHA256)...", false)
            val pwdHash = RouterCrypto.sha256Hex(
                credentials.username +
                    RouterCrypto.base64Encode(RouterCrypto.sha256Hex(credentials.password)) +
                    csrf.first +
                    csrf.second
            )
            val payload = JSONObject().apply {
                put("csrf", JSONObject().apply {
                    put("csrf_param", csrf.first)
                    put("csrf_token", csrf.second)
                })
                put("data", JSONObject().apply {
                    put("UserName", credentials.username)
                    put("Password", pwdHash)
                })
            }
            val resp = safePostJson(client, "$baseUrl/api/system/user_login", payload.toString())
            if (resp != null && (resp.contains("\"errorCategory\":\"ok\"", true) || !resp.contains("errorCategory", true))) {
                loggedIn = true
            }
        }

        // Method 2: Classic HG532n / HG532e /index/login.cgi
        if (!loggedIn) {
            onLog("HW-OLD", "محاولة دخول عبر /index/login.cgi ...", false)
            val form = FormBody.Builder()
                .add("Username", credentials.username)
                .add("Password", RouterCrypto.base64Encode(credentials.password))
                .build()
            val resp = safePostForm(client, "$baseUrl/index/login.cgi", form)
            if (resp != null && !RouterHtmlParsers.isLoginFailureMessage(resp) && (resp.contains("main", true) || resp.contains("status", true) || resp.contains("frame", true))) {
                loggedIn = true
            }
        }

        if (!loggedIn) {
            return RouterOpResult.Failure("لم ينجح الدخول عبر بروتوكول Huawei القديم")
        }

        val devHtml = safeGet(client, "$baseUrl/html/status/deviceinfo.asp")
            ?: safeGet(client, "$baseUrl/api/system/deviceinfo") ?: ""
        val dslHtml = safeGet(client, "$baseUrl/html/status/dslinfo.asp")
            ?: safeGet(client, "$baseUrl/api/ntwk/dslinfo") ?: ""

        val devMap = RouterHtmlParsers.parseHtmlTableRows(devHtml) +
            (RouterHtmlParsers.parseHuaweiJsonObject(devHtml)?.let { jsonToMap(it) } ?: emptyMap())
        val dslMap = RouterHtmlParsers.parseHtmlTableRows(dslHtml) +
            (RouterHtmlParsers.parseHuaweiJsonObject(dslHtml)?.let { jsonToMap(it) } ?: emptyMap())

        val deviceInfo = RouterHtmlParsers.parseDeviceInfoFromMap(
            devMap,
            gatewayIp = host,
            protocol = RouterProtocol.HUAWEI_LEGACY,
            manufacturerHint = "Huawei"
        )
        val dslStats = RouterHtmlParsers.parseDslStatsFromMap(dslMap)

        onLog("HW-OLD", "تم الاتصال بنجاح براوتر ${deviceInfo.deviceType}", false)
        return RouterOpResult.Success(
            RouterDashboardData(
                deviceInfo = deviceInfo,
                dslStats = dslStats,
                wifiBands = RouterHtmlParsers.defaultWifiPlaceholder(),
                devices = emptyList(),
                isDemoMode = false,
                baseUrlUsed = baseUrl
            )
        )
    }

    private fun jsonToMap(obj: JSONObject): Map<String, String> {
        val m = linkedMapOf<String, String>()
        val keys = obj.keys()
        while (keys.hasNext()) {
            val k = keys.next()
            val v = obj.opt(k)
            if (v != null && v != JSONObject.NULL) m[k] = v.toString()
        }
        return m
    }

    private fun safeGet(client: OkHttpClient, url: String): String? = try {
        client.newCall(Request.Builder().url(url).get().build()).execute().use {
            if (it.isSuccessful) it.body?.string() else null
        }
    } catch (_: Throwable) { null }

    private fun safePostForm(client: OkHttpClient, url: String, form: FormBody): String? = try {
        client.newCall(Request.Builder().url(url).post(form).build()).execute().use { it.body?.string() }
    } catch (_: Throwable) { null }

    private fun safePostJson(client: OkHttpClient, url: String, json: String): String? = try {
        client.newCall(Request.Builder().url(url).post(json.toRequestBody(jsonMedia)).build()).execute().use { it.body?.string() }
    } catch (_: Throwable) { null }
}

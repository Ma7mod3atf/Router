package com.example.network

import com.example.domain.model.RouterCredentials
import com.example.domain.model.RouterDashboardData
import com.example.domain.model.RouterProtocol
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/**
 * Driver for TP-Link (VN020-F3, TD-W9970, TD-W8961N, Archer VR300) and
 * D-Link (DSL-2750U, DSL-124) routers sold across Egyptian ISPs.
 * Supports HTTP Basic Auth, Cookie/Base64 auth, and HTML status scraping.
 */
class TpLinkDLinkDriver : RouterDriver {
    override val protocol: RouterProtocol = RouterProtocol.TPLINK_DLINK

    override fun loginAndFetch(
        client: OkHttpClient,
        cookieJar: RouterCookieJar,
        baseUrl: String,
        credentials: RouterCredentials,
        onLog: (step: String, detail: String, isError: Boolean) -> Unit
    ): RouterOpResult<RouterDashboardData> {
        val host = baseUrl.toHttpUrlOrNull()?.host ?: credentials.host
        onLog("TP/DL", "فحص واجهة TP-Link / D-Link على $baseUrl ...", false)

        val basicHeader = "Basic " + RouterCrypto.base64Encode("${credentials.username}:${credentials.password}")
        val tpAuthCookie = "Basic " + RouterCrypto.base64Encode("${credentials.username}:${RouterCrypto.md5Hex(credentials.password)}")

        // 1) Try HTTP Basic Auth (TD-W8961N, D-Link DSL-2750U, older boxes)
        val basicResp = safeGet(client, "$baseUrl/status/status_deviceinfo.htm", basicHeader)
            ?: safeGet(client, "$baseUrl/cgi-bin/home_wizard.asp", basicHeader)
            ?: safeGet(client, "$baseUrl/", basicHeader)

        if (basicResp != null && (basicResp.contains("SNR", true) || basicResp.contains("Attenuation", true) ||
                basicResp.contains("Software Version", true) || basicResp.contains("Firmware Version", true))
        ) {
            onLog("TP/DL", "نجح الدخول عبر HTTP Basic Auth!", false)
            val dslResp = safeGet(client, "$baseUrl/status/st_dsl.htm", basicHeader) ?: basicResp
            val map = RouterHtmlParsers.parseHtmlTableRows(basicResp) + RouterHtmlParsers.parseHtmlTableRows(dslResp)
            return RouterOpResult.Success(
                RouterDashboardData(
                    deviceInfo = RouterHtmlParsers.parseDeviceInfoFromMap(map, host, protocol, "TP-Link / D-Link"),
                    dslStats = RouterHtmlParsers.parseDslStatsFromMap(map),
                    wifiBands = RouterHtmlParsers.defaultWifiPlaceholder(),
                    devices = emptyList(),
                    isDemoMode = false,
                    baseUrlUsed = baseUrl
                )
            )
        }

        // 2) Try TP-Link VN020-F3 / TD-W9970 cookie-based login
        cookieJar.setCookie(host, "Authorization", tpAuthCookie)
        val form = FormBody.Builder()
            .add("name", credentials.username)
            .add("pswd", credentials.password)
            .build()
        val formResp = safePost(client, "$baseUrl/cgi-bin/login.asp", form)
            ?: safePost(client, "$baseUrl/login.cgi", form)

        if (formResp != null && !RouterHtmlParsers.isLoginFailureMessage(formResp) && formResp.length > 200) {
            val statusPage = safeGet(client, "$baseUrl/status/status_deviceinfo.htm") ?: formResp
            val dslPage = safeGet(client, "$baseUrl/status/st_dsl.htm") ?: statusPage
            val map = RouterHtmlParsers.parseHtmlTableRows(statusPage) + RouterHtmlParsers.parseHtmlTableRows(dslPage)
            if (map.isNotEmpty()) {
                onLog("TP/DL", "نجح الدخول عبر نموذج CGI!", false)
                return RouterOpResult.Success(
                    RouterDashboardData(
                        deviceInfo = RouterHtmlParsers.parseDeviceInfoFromMap(map, host, protocol, "TP-Link / D-Link"),
                        dslStats = RouterHtmlParsers.parseDslStatsFromMap(map),
                        wifiBands = RouterHtmlParsers.defaultWifiPlaceholder(),
                        devices = emptyList(),
                        isDemoMode = false,
                        baseUrlUsed = baseUrl
                    )
                )
            }
        }

        return RouterOpResult.Failure("لم ينجح الاتصال عبر TP-Link / D-Link — يُنصح بفتح بوابة المتصفح الذكية.")
    }

    private fun safeGet(client: OkHttpClient, url: String, authHeader: String? = null): String? = try {
        val builder = Request.Builder().url(url).get()
        if (!authHeader.isNullOrBlank()) builder.header("Authorization", authHeader)
        client.newCall(builder.build()).execute().use {
            if (it.isSuccessful) it.body?.string() else null
        }
    } catch (_: Throwable) { null }

    private fun safePost(client: OkHttpClient, url: String, form: FormBody): String? = try {
        client.newCall(Request.Builder().url(url).post(form).build()).execute().use { it.body?.string() }
    } catch (_: Throwable) { null }
}

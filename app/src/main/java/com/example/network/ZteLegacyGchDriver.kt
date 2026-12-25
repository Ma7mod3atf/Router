package com.example.network

import com.example.domain.model.RouterCredentials
import com.example.domain.model.RouterDashboardData
import com.example.domain.model.RouterProtocol
import okhttp3.FormBody
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.regex.Pattern

/**
 * Hardened Legacy ZTE .gch driver for older Egyptian ADSL/VDSL routers:
 * ZTE ZXHN H108N V2.5, H168N V2 / V3.1, F660, TE Data / Orange / Etisalat classic units.
 * Supports BOTH Frm_Username/Frm_Password and Username/Password + Frm_Loginchecktoken + Origin/Referer.
 */
class ZteLegacyGchDriver : RouterDriver {
    override val protocol: RouterProtocol = RouterProtocol.ZTE_LEGACY_GCH

    override fun loginAndFetch(
        client: OkHttpClient,
        cookieJar: RouterCookieJar,
        baseUrl: String,
        credentials: RouterCredentials,
        onLog: (step: String, detail: String, isError: Boolean) -> Unit
    ): RouterOpResult<RouterDashboardData> {
        val host = baseUrl.toHttpUrlOrNull()?.host ?: credentials.host
        cookieJar.setCookie(host, "_TESTCOOKIESUPPORT", "1")

        onLog("ZTE-GCH", "فحص واجهة .gch الكلاسيكية على $baseUrl ...", false)
        val landing = safeGet(client, "$baseUrl/", baseUrl) ?: safeGet(client, "$baseUrl/login.gch", baseUrl)
            ?: return RouterOpResult.Failure("تعذر الوصول لواجهة ZTE القديمة")

        if (!landing.contains("gch", true) && !landing.contains("Frm_Logintoken", true) &&
            !landing.contains("Frm_Username", true) && !landing.contains("H108", true) && !landing.contains("H168", true)
        ) {
            return RouterOpResult.Failure("الراوتر لا يستخدم واجهة .gch القديمة")
        }

        val token = RouterHtmlParsers.extractZteLoginToken(landing).orEmpty()
        val checkToken = extractHidden(landing, "Frm_Loginchecktoken")
        val useFrm = landing.contains("Frm_Username", true) || landing.contains("Frm_Password", true)

        onLog("ZTE-GCH", "محاولة الدخول الكلاسيكي (Frm=$useFrm, token=${token.ifBlank { "none" }})...", false)

        val fieldCombos = if (useFrm) {
            listOf("Frm_Username" to "Frm_Password", "Username" to "Password")
        } else {
            listOf("Username" to "Password", "Frm_Username" to "Frm_Password")
        }

        var loginResp: String? = null
        for ((uKey, pKey) in fieldCombos) {
            val form = FormBody.Builder()
                .add("action", "login")
                .add(uKey, credentials.username)
                .add(pKey, credentials.password)
                .apply {
                    if (token.isNotBlank()) add("Frm_Logintoken", token)
                    if (checkToken.isNotBlank()) add("Frm_Loginchecktoken", checkToken)
                }
                .add("frashnum", "")
                .build()

            val resp = safePost(client, "$baseUrl/", baseUrl, form)
            if (resp != null && !RouterHtmlParsers.isLoginFailureMessage(resp)) {
                loginResp = resp
                if (resp.contains("top.gch", true) || resp.contains("template.gch", true) ||
                    resp.contains("status_dev_info", true) || resp.contains("Device Information", true)
                ) {
                    break
                }
            }
        }

        if (loginResp == null) {
            return RouterOpResult.Failure("لم يستجب الراوتر لطلب الدخول .gch")
        }

        val devPage = safeGet(client, "$baseUrl/getpage.gch?pid=1002&nextpage=status_dev_info_t.gch", baseUrl) ?: ""
        val dslPage = safeGet(client, "$baseUrl/getpage.gch?pid=1002&nextpage=status_dsl_t.gch", baseUrl)
            ?: safeGet(client, "$baseUrl/getpage.gch?pid=1002&nextpage=status_dsl_info_t.gch", baseUrl) ?: ""

        val devMap = RouterHtmlParsers.parseZteTransferMeaning(devPage) + RouterHtmlParsers.parseHtmlTableRows(devPage)
        val dslMap = RouterHtmlParsers.parseZteTransferMeaning(dslPage) + RouterHtmlParsers.parseHtmlTableRows(dslPage)

        if (devMap.isEmpty() && dslMap.isEmpty() && !loginResp.contains("top.gch", true) && !loginResp.contains("template.gch", true)) {
            return RouterOpResult.Failure("لم يتم تأكيد جلسة ZTE .gch — جاري تجربة بروتوكول آخر")
        }

        val deviceInfo = RouterHtmlParsers.parseDeviceInfoFromMap(
            devMap,
            gatewayIp = host,
            protocol = RouterProtocol.ZTE_LEGACY_GCH,
            manufacturerHint = "ZTE"
        )
        val dslStats = RouterHtmlParsers.parseDslStatsFromMap(dslMap)

        onLog("ZTE-GCH", "تم الاتصال بنجاح براوتر ${deviceInfo.deviceType}", false)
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

    private fun extractHidden(html: String, name: String): String {
        val m = Pattern.compile("""name=["']?${Pattern.quote(name)}["']?[^>]*value=["']([^"']*)["']""", Pattern.CASE_INSENSITIVE).matcher(html)
        return if (m.find()) m.group(1).orEmpty() else ""
    }

    private fun safeGet(client: OkHttpClient, url: String, baseUrl: String): String? = try {
        client.newCall(Request.Builder().url(url).get().header("Referer", "$baseUrl/").build()).execute().use {
            if (it.isSuccessful) it.body?.string() else null
        }
    } catch (_: Throwable) { null }

    private fun safePost(client: OkHttpClient, url: String, baseUrl: String, form: FormBody): String? = try {
        client.newCall(
            Request.Builder()
                .url(url)
                .post(form)
                .header("Origin", baseUrl)
                .header("Referer", "$baseUrl/")
                .build()
        ).execute().use { it.body?.string() }
    } catch (_: Throwable) { null }
}

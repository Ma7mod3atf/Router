package com.example.network

import com.example.domain.model.RouterCredentials
import com.example.domain.model.RouterDashboardData
import com.example.domain.model.RouterProtocol
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/**
 * Legacy ZTE .gch driver for older Egyptian ADSL/VDSL routers:
 * ZTE ZXHN H108N V2.5, H168N V2 / V3.1, F660, TE Data / Orange / Etisalat classic units.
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
        val landing = safeGet(client, "$baseUrl/") ?: safeGet(client, "$baseUrl/login.gch")
            ?: return RouterOpResult.Failure("تعذر الوصول لواجهة ZTE القديمة")

        if (!landing.contains("gch", true) && !landing.contains("Frm_Logintoken", true) && !landing.contains("H108", true)) {
            return RouterOpResult.Failure("الراوتر لا يستخدم واجهة .gch القديمة")
        }

        val token = RouterHtmlParsers.extractZteLoginToken(landing) ?: ""
        onLog("ZTE-GCH", "محاولة الدخول الكلاسيكي (Frm_Logintoken=${token.ifBlank { "none" }})...", false)

        val form = FormBody.Builder()
            .add("action", "login")
            .add("Username", credentials.username)
            .add("Password", credentials.password)
            .add("Frm_Logintoken", token)
            .add("frashnum", "")
            .build()

        val loginResp = safePost(client, "$baseUrl/", form)
            ?: return RouterOpResult.Failure("لم يستجب الراوتر لطلب الدخول .gch")

        if (RouterHtmlParsers.isLoginFailureMessage(loginResp)) {
            return RouterOpResult.Failure("كلمة المرور غير صحيحة أو الحساب مقفل في واجهة .gch", authRejected = true)
        }

        val devPage = safeGet(client, "$baseUrl/getpage.gch?pid=1002&nextpage=status_dev_info_t.gch") ?: ""
        val dslPage = safeGet(client, "$baseUrl/getpage.gch?pid=1002&nextpage=status_dsl_t.gch")
            ?: safeGet(client, "$baseUrl/getpage.gch?pid=1002&nextpage=status_dsl_info_t.gch") ?: ""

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

    private fun safeGet(client: OkHttpClient, url: String): String? = try {
        client.newCall(Request.Builder().url(url).get().build()).execute().use {
            if (it.isSuccessful) it.body?.string() else null
        }
    } catch (_: Throwable) { null }

    private fun safePost(client: OkHttpClient, url: String, form: FormBody): String? = try {
        client.newCall(Request.Builder().url(url).post(form).build()).execute().use { it.body?.string() }
    } catch (_: Throwable) { null }
}

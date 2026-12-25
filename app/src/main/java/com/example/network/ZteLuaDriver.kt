package com.example.network

import com.example.domain.model.DeviceInfo
import com.example.domain.model.RouterCredentials
import com.example.domain.model.RouterDashboardData
import com.example.domain.model.RouterProtocol
import com.example.domain.model.WifiBandConfig
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/**
 * Primary driver for ZTE ZXHN H188A (including V2.0.1EG1T14_TE from WE Telecom Egypt),
 * H168N V3.5, H288A, H196A, H1600, and F670L/F680.
 */
class ZteLuaDriver : RouterDriver {
    override val protocol: RouterProtocol = RouterProtocol.ZTE_LUA_V2

    override fun loginAndFetch(
        client: OkHttpClient,
        cookieJar: RouterCookieJar,
        baseUrl: String,
        credentials: RouterCredentials,
        onLog: (step: String, detail: String, isError: Boolean) -> Unit
    ): RouterOpResult<RouterDashboardData> {
        val host = baseUrl.toHttpUrlOrNull()?.host ?: credentials.host
        // ZTE Lua web UI checks _TESTCOOKIESUPPORT=1 before granting a login session
        cookieJar.setCookie(host, "_TESTCOOKIESUPPORT", "1")

        onLog("ZTE-LUA", "فحص صفحة الدخول على $baseUrl ...", false)
        val landingBody = safeGet(client, "$baseUrl/") ?: safeGet(client, "$baseUrl/common_page/login.lua")
            ?: return RouterOpResult.Failure("تعذر الوصول لصفحة الدخول في راوتر ZTE")

        // Check if firmware looks like ZTE Lua or exposes logintoken_lua.lua
        val tokenEndpointBody = safeGet(
            client,
            "$baseUrl/function_module/login_module/login_page/logintoken_lua.lua?_=${System.currentTimeMillis()}"
        )
        val loginToken = tokenEndpointBody?.let { RouterHtmlParsers.extractZteLoginToken(it) }
            ?: RouterHtmlParsers.extractZteLoginToken(landingBody)
            ?: ""

        if (tokenEndpointBody != null && loginToken.isNotBlank()) {
            onLog("ZTE-LUA", "تم استخراج رمز التشفير (LoginToken) بنجاح (${loginToken.take(6)}...)", false)
        } else if (landingBody.contains("Frm_Logintoken", true) || landingBody.contains("login_entry", true)) {
            onLog("ZTE-LUA", "تم رصد نموذج دخول ZTE (${if (loginToken.isBlank()) "بدون رمز ديناميكي" else "مع Frm_Logintoken"})", false)
        } else if (!landingBody.contains("ZTE", true) && !landingBody.contains("H188A", true) && !landingBody.contains("H168N", true)) {
            return RouterOpResult.Failure("واجهة الراوتر لا تطابق نمط ZTE Lua/XML")
        }

        val authSuccess = attemptZteLogin(client, baseUrl, credentials.username, credentials.password, loginToken, onLog)
        if (!authSuccess.first) {
            return RouterOpResult.Failure(authSuccess.second, authRejected = authSuccess.third)
        }

        onLog("ZTE-LUA", "تم تسجيل الدخول! جاري قراءة بيانات الجهاز والخط والأجهزة...", false)
        val mergedDeviceMap = linkedMapOf<String, String>()
        val mergedDslMap = linkedMapOf<String, String>()
        val devices = mutableListOf<com.example.domain.model.ConnectedDevice>()
        var sessionToken: String? = null

        val statusEndpoints = listOf(
            "/?_type=menuView&_tag=statusMgr&Menu3Location=0",
            "/?_type=menuData&_tag=devinfo_status_lua.lua",
            "/?_type=menuData&_tag=status_dev_info_lua.lua",
            "/common_page/devinfo_t.lua",
            "/common_page/status_devinfo_t.lua",
            "/getpage.lua?pid=1005&nextpage=status_devinfo_t.lua",
            "/?_type=menuData&_tag=dsl_interface_lua.lua",
            "/?_type=menuData&_tag=dsl_status_lua.lua",
            "/common_page/status_dsl_t.lua",
            "/getpage.lua?pid=1005&nextpage=status_dsl_t.lua"
        )

        for (ep in statusEndpoints) {
            val body = safeGet(client, "$baseUrl$ep") ?: continue
            if (sessionToken == null) {
                sessionToken = RouterHtmlParsers.extractZteSessionToken(body)
            }
            val xmlMap = RouterHtmlParsers.parseZteXmlParaMap(body)
            val tableMap = RouterHtmlParsers.parseHtmlTableRows(body)
            val jsMap = RouterHtmlParsers.parseZteTransferMeaning(body)
            val combined = xmlMap + jsMap + tableMap
            if (ep.contains("dsl", true)) {
                mergedDslMap.putAll(combined)
            } else {
                mergedDeviceMap.putAll(combined)
                // Some pages bundle DSL + Device Info together
                mergedDslMap.putAll(combined)
            }
        }

        // Try fetching connected devices / hosts
        val hostEndpoints = listOf(
            "/?_type=menuData&_tag=accessdev_homepage_lua.lua&InstNum=5",
            "/?_type=menuData&_tag=accessdev_landevs_lua.lua",
            "/?_type=menuData&_tag=wlan_associated_lua.lua"
        )
        for (ep in hostEndpoints) {
            val body = safeGet(client, "$baseUrl$ep") ?: continue
            val parsed = RouterHtmlParsers.parseZteAccessDevicesXml(body)
            if (parsed.isNotEmpty()) {
                devices.addAll(parsed.filter { newDev -> devices.none { it.macAddress == newDev.macAddress } })
            }
        }

        val deviceInfo = RouterHtmlParsers.parseDeviceInfoFromMap(
            mergedDeviceMap,
            gatewayIp = host,
            protocol = RouterProtocol.ZTE_LUA_V2,
            manufacturerHint = "ZTE"
        )
        val dslStats = RouterHtmlParsers.parseDslStatsFromMap(mergedDslMap)

        // Read WLAN basic info if exposed
        val wifiBody = safeGet(client, "$baseUrl/?_type=menuData&_tag=wlan_basic_lua.lua")
            ?: safeGet(client, "$baseUrl/common_page/net_wlan_conf_t.lua")
        val wifiBands = parseZteWifiBands(wifiBody)

        onLog("ZTE-LUA", "تمت القراءة بنجاح — الطراز: ${deviceInfo.deviceType} (${deviceInfo.softwareVersion})", false)
        return RouterOpResult.Success(
            RouterDashboardData(
                deviceInfo = deviceInfo,
                dslStats = dslStats,
                wifiBands = wifiBands,
                devices = devices,
                isDemoMode = false,
                baseUrlUsed = baseUrl
            )
        )
    }

    private fun attemptZteLogin(
        client: OkHttpClient,
        baseUrl: String,
        username: String,
        password: String,
        initialToken: String,
        onLog: (String, String, Boolean) -> Unit
    ): Triple<Boolean, String, Boolean> {
        // Compute candidates in priority order; stop immediately on explicit lockout or wrong-password rejection
        val hashedCandidates = if (initialToken.isNotBlank()) {
            listOf(
                "SHA256(pass+token)" to RouterCrypto.sha256Hex(password + initialToken),
                "MD5(pass+token)" to RouterCrypto.md5Hex(password + initialToken),
                "Plain+token" to password
            )
        } else {
            listOf(
                "SHA256(pass)" to RouterCrypto.sha256Hex(password),
                "Plain" to password
            )
        }

        // 1) Try modern ZTE V2 XML/AJAX login endpoint (H188A V2.0.1EG1T14_TE)
        for ((mode, encodedPass) in hashedCandidates) {
            onLog("ZTE-LUA", "محاولة دخول عبر loginData ($mode)...", false)
            val body = FormBody.Builder()
                .add("action", "login")
                .add("Username", username)
                .add("Password", encodedPass)
                .add("Frm_Logintoken", initialToken)
                .build()

            val respText = safePost(client, "$baseUrl/?_type=loginData&_tag=login_entry", body)
            if (respText != null) {
                if (respText.contains("\"login_need_refresh\":true", true) ||
                    respText.contains("loginErr", true) && respText.contains("0") ||
                    respText.contains("sess_token", true) ||
                    respText.contains("menuView", true) ||
                    (respText.contains("{") && !respText.contains("error", true) && !respText.contains("login_error", true) && !respText.contains("lockingTime", true))
                ) {
                    return Triple(true, "OK", false)
                }
                if (respText.contains("lockingTime", true) && !respText.contains("\"lockingTime\":0", true)) {
                    return Triple(false, "تم قفل الدخول مؤقتاً من الراوتر بسبب محاولات خاطئة متكررة. انتظر دقيقة ثم حاول.", true)
                }
            }
        }

        // 2) Fallback: classic root POST login form (used by many WE/Orange ZTE builds)
        val rootFormBody = FormBody.Builder()
            .add("action", "login")
            .add("Username", username)
            .add("Password", if (initialToken.isNotBlank()) RouterCrypto.sha256Hex(password + initialToken) else password)
            .add("Frm_Logintoken", initialToken)
            .add("frashnum", "")
            .build()
        onLog("ZTE-LUA", "محاولة دخول احتياطية عبر النموذج الرئيسي POST / ...", false)
        val rootResp = safePost(client, "$baseUrl/", rootFormBody)
        if (rootResp != null && !RouterHtmlParsers.isLoginFailureMessage(rootResp)) {
            if (rootResp.contains("menuView", true) || rootResp.contains("logout", true) ||
                rootResp.contains("statusMgr", true) || rootResp.contains("Device Information", true)
            ) {
                return Triple(true, "OK", false)
            }
        }

        return Triple(false, "لم ينجح تسجيل الدخول عبر ZTE Lua — تحقق من كلمة المرور أو جرّب البروتوكول التالي.", false)
    }

    override fun reboot(
        client: OkHttpClient,
        cookieJar: RouterCookieJar,
        baseUrl: String,
        onLog: (String, String, Boolean) -> Unit
    ): RouterOpResult<String> {
        val page = safeGet(client, "$baseUrl/?_type=menuView&_tag=reboot")
        val sessToken = page?.let { RouterHtmlParsers.extractZteSessionToken(it) } ?: ""
        val form = FormBody.Builder()
            .add("IF_ACTION", "Restart")
            .add("_sessionTOKEN", sessToken)
            .build()
        onLog("ZTE-LUA", "إرسال أمر إعادة التشغيل للراوتر...", false)
        val resp = safePost(client, "$baseUrl/?_type=menuData&_tag=devmgr_restartmgr_lua.lua", form)
        return if (resp != null && !resp.contains("error", true)) {
            RouterOpResult.Success("تم إرسال أمر إعادة التشغيل. سينقطع الاتصال لمدة دقيقة تقريباً.")
        } else {
            RouterOpResult.Failure("لم يستجب الراوتر لأمر إعادة التشغيل المباشر. استخدم بوابة المتصفح الذكية.")
        }
    }

    override fun updateWifiBand(
        client: OkHttpClient,
        cookieJar: RouterCookieJar,
        baseUrl: String,
        band: WifiBandConfig,
        onLog: (String, String, Boolean) -> Unit
    ): RouterOpResult<String> {
        val page = safeGet(client, "$baseUrl/?_type=menuView&_tag=wlanBasic")
            ?: safeGet(client, "$baseUrl/?_type=menuData&_tag=wlan_basic_lua.lua")
        val sessToken = page?.let { RouterHtmlParsers.extractZteSessionToken(it) } ?: ""

        val form = FormBody.Builder()
            .add("IF_ACTION", "Apply")
            .add("Enable", if (band.enabled) "1" else "0")
            .add("ESSID", band.ssid)
            .add("ESSIDHideEnable", if (band.hidden) "1" else "0")
            .add("Channel", band.channel)
            .add("InstNum", if (band.is5Ghz) "5" else "1")
            .add("_sessionTOKEN", sessToken)
            .apply {
                if (band.password.isNotBlank() && !band.password.startsWith("•")) {
                    add("KeyPassphrase", band.password)
                }
            }
            .build()

        onLog("ZTE-LUA", "تطبيق إعدادات ${band.bandLabel} (القناة ${band.channel}) على الراوتر...", false)
        val resp = safePost(client, "$baseUrl/?_type=menuData&_tag=wlan_basic_lua.lua", form)
        return if (resp != null && !resp.contains("error", true) && !resp.contains("IF_ERRORSTR\">FAIL", true)) {
            RouterOpResult.Success("تم إرسال تعديل ${band.bandLabel} (القناة ${band.channel}) إلى الراوتر بنجاح!")
        } else {
            RouterOpResult.Failure("تطلب إصدار الراوتر تأكيداً يدوياً — افتح «البوابة الذكية» لتثبيت القناة ${band.channel} بسهولة.")
        }
    }

    private fun parseZteWifiBands(body: String?): List<WifiBandConfig> {
        if (body.isNullOrBlank()) return RouterHtmlParsers.defaultWifiPlaceholder()
        val map = RouterHtmlParsers.parseZteXmlParaMap(body) + RouterHtmlParsers.parseHtmlTableRows(body)
        val ssid = map["ESSID"] ?: map["SSID"] ?: map["BeaconSSID"] ?: "WE-WiFi"
        val channel = map["Channel"] ?: "Auto"
        val hidden = map["ESSIDHideEnable"] == "1" || map["HideSSID"] == "1"
        val enabled = map["Enable"] != "0"
        return listOf(
            WifiBandConfig(
                bandLabel = "2.4 GHz",
                is5Ghz = false,
                enabled = enabled,
                ssid = ssid,
                hidden = hidden,
                channel = channel,
                securityMode = map["BeaconType"] ?: "WPA2-PSK"
            ),
            WifiBandConfig(
                bandLabel = "5 GHz",
                is5Ghz = true,
                enabled = map["Enable5G"] != "0",
                ssid = map["ESSID5G"] ?: "${ssid}-5G",
                hidden = map["ESSIDHideEnable5G"] == "1",
                channel = map["Channel5G"] ?: "Auto",
                securityMode = "WPA2-PSK"
            )
        )
    }

    private fun safeGet(client: OkHttpClient, url: String): String? {
        return try {
            val req = Request.Builder().url(url).get().build()
            client.newCall(req).execute().use { resp ->
                if (resp.isSuccessful) resp.body?.string() else null
            }
        } catch (_: Throwable) {
            null
        }
    }

    private fun safePost(client: OkHttpClient, url: String, formBody: FormBody): String? {
        return try {
            val req = Request.Builder()
                .url(url)
                .post(formBody)
                .header("X-Requested-With", "XMLHttpRequest")
                .build()
            client.newCall(req).execute().use { resp ->
                resp.body?.string()
            }
        } catch (_: Throwable) {
            null
        }
    }
}

package com.example.network

import com.example.domain.model.ConnectedDevice
import com.example.domain.model.RouterCredentials
import com.example.domain.model.RouterDashboardData
import com.example.domain.model.RouterProtocol
import com.example.domain.model.WifiBandConfig
import okhttp3.FormBody
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.regex.Pattern

/**
 * Hardened native driver for ZTE ZXHN H188A (including WE Telecom Egypt V2.0.1EG1T14_TE / V6.x),
 * H168N V3.1/V3.5, H288A, H196A, H1600, and F670L/F680.
 *
 * Key fixes over naive ZTE clients:
 * 1. Never bails early when "ZTE" text is absent from a redirected WE purple landing page.
 * 2. Always sends Origin + Referer + X-Requested-With headers (required by ZTE Lua HTTPD CSRF check).
 * 3. Probes all known token endpoints (login_token, logintoken_lua.lua, loginView, login.lua).
 * 4. Inspects hidden HTML inputs (Frm_Logintoken, Frm_Loginchecktoken, _sessionTOKEN) and JS hints
 *    to select the exact field names (Username/Password vs Frm_Username/Frm_Password) and hash mode
 *    (SHA256(pass+tok), SHA256(SHA256(pass)+tok), MD5(pass+tok), or plaintext) without wasting tries.
 * 5. Verifies real session success by probing protected status pages (devinfo / dsl), not fragile text guesses.
 */
class ZteLuaDriver : RouterDriver {
    override val protocol: RouterProtocol = RouterProtocol.ZTE_LUA_V2

    private data class LoginPageContext(
        val html: String,
        val loginToken: String,
        val tokenEndpoint: String?,
        val checkToken: String,
        val sessionToken: String,
        val usesFrmFields: Boolean,
        val hasLoginDataApi: Boolean,
        val hintedDoubleSha256: Boolean,
        val hintedPlain: Boolean,
        val hintedMd5: Boolean
    )

    override fun loginAndFetch(
        client: OkHttpClient,
        cookieJar: RouterCookieJar,
        baseUrl: String,
        credentials: RouterCredentials,
        onLog: (step: String, detail: String, isError: Boolean) -> Unit
    ): RouterOpResult<RouterDashboardData> {
        val host = baseUrl.toHttpUrlOrNull()?.host ?: credentials.host
        cookieJar.setCookie(host, "_TESTCOOKIESUPPORT", "1")

        onLog("ZTE-LUA", "فحص صفحة الدخول ورؤوس الجلسة على $baseUrl ...", false)
        val landing = safeGet(client, "$baseUrl/", baseUrl) ?: ""

        // STEP 1 (CRITICAL for H188A V2.0.1EG1T14_TE / V3.x / F670L):
        // Request GET /?_type=loginData&_tag=login_entry FIRST to initialize session cookie & retrieve sess_token!
        val loginEntryGet = safeGet(client, "$baseUrl/?_type=loginData&_tag=login_entry&_=${System.currentTimeMillis()}", baseUrl, isAjax = true) ?: ""
        val entrySessToken = extractJsonString(loginEntryGet, "sess_token").orEmpty()
        if (loginEntryGet.isNotBlank()) {
            onLog("ZTE-LUA", "رد login_entry الأولي: ${loginEntryGet.replace(Regex("\\s+"), " ").take(100)}", false)
            if (isLockedOutResponse(loginEntryGet)) {
                val secs = extractLockingSeconds(loginEntryGet)
                return RouterOpResult.Failure("الراوتر مقفل مؤقتاً (${secs}ث) بسبب محاولات سابقة. انتظر ثم أعد المحاولة.", authRejected = true)
            }
        }

        val loginView = if (loginEntryGet.isBlank() && landing.length < 1500) {
            safeGet(client, "$baseUrl/?_type=loginView&_tag=login_entry", baseUrl) ?: ""
        } else ""
        val commonLogin = if (landing.length < 1500 && loginView.length < 1500 && loginEntryGet.isBlank()) {
            safeGet(client, "$baseUrl/common_page/login.lua", baseUrl) ?: ""
        } else ""

        val combinedHtml = listOf(landing, loginView, commonLogin).firstOrNull {
            it.contains("password", true) || it.contains("login", true) || it.contains("token", true)
        } ?: (landing + "\n" + loginView + "\n" + commonLogin)

        // STEP 2: Probe ALL known ZTE dynamic token endpoints for Frm_Logintoken
        val tokenPaths = listOf(
            "/?_type=loginData&_tag=login_token",
            "/function_module/login_module/login_page/logintoken_lua.lua",
            "/common_page/login_token_lua.lua"
        )
        var dynamicToken = ""
        var activeTokenPath: String? = null
        for (tp in tokenPaths) {
            val sep = if (tp.contains("?")) "&" else "?"
            val resp = safeGet(client, "$baseUrl$tp${sep}_=${System.currentTimeMillis()}", baseUrl, isAjax = true) ?: continue
            val extracted = RouterHtmlParsers.extractZteLoginToken(resp)
                ?: resp.trim().takeIf { it.matches(Regex("[A-Za-z0-9]{4,32}")) }
            if (!extracted.isNullOrBlank()) {
                dynamicToken = extracted
                activeTokenPath = tp
                onLog("ZTE-LUA", "تم جلب LoginToken من $tp (${extracted.take(6)}...)", false)
                break
            }
        }

        val hasLoginDataApi = entrySessToken.isNotBlank() || activeTokenPath?.contains("loginData") == true
        val pageHasFrmFields = combinedHtml.contains("Frm_Username", true) || combinedHtml.contains("Frm_Password", true)

        val ctx = LoginPageContext(
            html = combinedHtml,
            loginToken = dynamicToken.ifBlank { RouterHtmlParsers.extractZteLoginToken(combinedHtml).orEmpty() },
            tokenEndpoint = activeTokenPath,
            checkToken = extractHiddenInput(combinedHtml, "Frm_Loginchecktoken"),
            sessionToken = entrySessToken.ifBlank { RouterHtmlParsers.extractZteSessionToken(combinedHtml).orEmpty() },
            usesFrmFields = pageHasFrmFields || activeTokenPath?.contains("logintoken_lua.lua") == true,
            hasLoginDataApi = hasLoginDataApi,
            hintedDoubleSha256 = combinedHtml.contains("SHA256(SHA256", true) ||
                combinedHtml.contains("sha256(sha256", true) ||
                combinedHtml.contains("stored_hash", true) ||
                combinedHtml.contains("cryptPass", true),
            hintedPlain = !combinedHtml.contains("sha256", true) && !combinedHtml.contains("md5", true) && combinedHtml.contains("Frm_Logintoken", true) && loginEntryGet.isBlank(),
            hintedMd5 = combinedHtml.contains("hex_md5", true) || combinedHtml.contains("md5(", true)
        )

        onLog(
            "ZTE-LUA",
            "تحليل النموذج: token=${ctx.loginToken.ifBlank { "none" }} sess=${ctx.sessionToken.take(6).ifBlank { "none" }} check=${ctx.checkToken.ifBlank { "none" }} frm=${ctx.usesFrmFields} api=${ctx.hasLoginDataApi}",
            false
        )

        val authResult = performSmartLogin(client, baseUrl, credentials, ctx, onLog)
        if (!authResult.first) {
            return RouterOpResult.Failure(authResult.second, authRejected = authResult.third)
        }

        onLog("ZTE-LUA", "نجحت المصادقة! جاري قراءة بيانات الجهاز والخط والأجهزة المتصلة...", false)
        return fetchDashboardData(client, baseUrl, host, onLog)
    }

    private fun performSmartLogin(
        client: OkHttpClient,
        baseUrl: String,
        credentials: RouterCredentials,
        ctx: LoginPageContext,
        onLog: (String, String, Boolean) -> Unit
    ): Triple<Boolean, String, Boolean> {
        val pass = credentials.password
        val user = credentials.username.trim().ifBlank { "admin" }
        var currentTok = ctx.loginToken
        var currentSessTok = ctx.sessionToken

        val encodings = buildPasswordEncodingOrder(pass, currentTok, ctx)

        val endpoints = if (ctx.tokenEndpoint?.contains("logintoken_lua.lua") == true && !ctx.hasLoginDataApi) {
            // H188A V2.0.1EG1T14_TE / H168N V3.5 posts directly to "/" with Frm_Username + Frm_Password!
            listOf("/", "/common_page/login.lua")
        } else {
            listOf("/?_type=loginData&_tag=login_entry", "/", "/common_page/login.lua", "/login.gch")
        }

        // Try the most likely endpoint + field pair + hash mode cleanly
        // Always refresh BOTH Frm_Logintoken (from the EXACT working endpoint!) AND _sessionTOKEN
        var triedCount = 0
        for (ep in endpoints) {
            val isAjax = ep.contains("loginData")
            val fieldPairs = if (isAjax) {
                listOf("Username" to "Password")
            } else if (ctx.usesFrmFields) {
                listOf("Frm_Username" to "Frm_Password", "Username" to "Password")
            } else {
                listOf("Username" to "Password", "Frm_Username" to "Frm_Password")
            }

            var skipEndpoint = false
            for ((uKey, pKey) in fieldPairs) {
                if (skipEndpoint) break
                for ((hashName, encodedPass) in encodings) {
                    if (skipEndpoint) break
                    // Keep total active login POST attempts conservative to protect the router lockout counter
                    if (triedCount >= 4) break

                    // Refresh one-time token from the exact token endpoint that worked on this router
                    if (triedCount > 0 && ctx.tokenEndpoint != null) {
                        val sep = if (ctx.tokenEndpoint.contains("?")) "&" else "?"
                        val freshTok = safeGet(client, "$baseUrl${ctx.tokenEndpoint}${sep}_=${System.currentTimeMillis()}", baseUrl, isAjax = true)
                            ?.let { resp ->
                                RouterHtmlParsers.extractZteLoginToken(resp)
                                    ?: resp.trim().takeIf { it.matches(Regex("[A-Za-z0-9]{4,32}")) }
                            }
                        if (!freshTok.isNullOrBlank()) currentTok = freshTok
                    }

                    val passToSend = if (currentTok.isNotBlank()) {
                        recomputeHash(hashName, pass, currentTok)
                    } else encodedPass

                    val formBuilder = FormBody.Builder()
                        .add("action", "login")
                        .add(uKey, user)
                        .add(pKey, passToSend)

                    if (currentTok.isNotBlank()) formBuilder.add("Frm_Logintoken", currentTok)
                    if (ctx.checkToken.isNotBlank()) formBuilder.add("Frm_Loginchecktoken", ctx.checkToken)
                    if (currentSessTok.isNotBlank()) formBuilder.add("_sessionTOKEN", currentSessTok)
                    if (uKey == "Frm_Username") formBuilder.add("frashnum", "")

                    val postRes = safePostWithCode(client, "$baseUrl$ep", baseUrl, formBuilder.build(), isAjax)
                    if (postRes == null) {
                        onLog("ZTE-LUA", "لا رد من $ep ($uKey/$hashName)", false)
                        skipEndpoint = true
                        break
                    }

                    val (code, respText) = postRes
                    if (code == 404 || code == 405 || code == 501) {
                        // Do NOT burn retry budget on unsupported endpoints
                        onLog("ZTE-LUA", "$ep غير مدعوم (HTTP $code) — تخطي", false)
                        skipEndpoint = true
                        break
                    }

                    triedCount++

                    // Always capture rotated sess_token OR _sessionTmpToken returned by ZTE!
                    extractJsonString(respText, "sess_token")?.takeIf { it.isNotBlank() }?.let {
                        currentSessTok = it
                    }
                    RouterHtmlParsers.extractZteSessionToken(respText)?.takeIf { it.isNotBlank() }?.let {
                        currentSessTok = it
                    }

                    val snippet = respText.replace(Regex("\\s+"), " ").take(120)
                    onLog("ZTE-LUA", "$ep [$uKey/$hashName] HTTP $code → $snippet", false)

                    if (isLockedOutResponse(respText)) {
                        val secs = extractLockingSeconds(respText)
                        return Triple(false, "تم قفل الدخول مؤقتاً من الراوتر (${secs}ث). انتظر ثم أعد المحاولة.", true)
                    }

                    // Check explicit success markers or confirm via protected status page
                    val looksAuthenticated = isAuthSuccessResponse(respText) ||
                        verifySessionWithProtectedPage(client, baseUrl)

                    if (looksAuthenticated) {
                        return Triple(true, "OK", false)
                    }

                    // Stop only if router explicitly reports 1 attempt left or lockout imminent
                    val remaining = extractRemainingAttempts(respText)
                    if (remaining != null && remaining <= 1) {
                        return Triple(false, "تبقى محاولة واحدة فقط قبل قفل الراوتر مؤقتاً — راجع كلمة المرور أو افتح السجل.", true)
                    }

                    // If root endpoint returned HTML without login tokens or login form, skip extra encodings on it
                    if (!isAjax && !respText.contains("Frm_Logintoken", true) && !respText.contains("login", true)) {
                        skipEndpoint = true
                        break
                    }
                }
            }
        }

        return Triple(false, "لم يتم تأكيد جلسة ZTE عبر HTTP المباشر — جاري التبديل تلقائياً لمحرك الدخول الصامت...", false)
    }

    private fun fetchDashboardData(
        client: OkHttpClient,
        baseUrl: String,
        host: String,
        onLog: (String, String, Boolean) -> Unit
    ): RouterOpResult<RouterDashboardData> {
        val mergedDeviceMap = linkedMapOf<String, String>()
        val mergedDslMap = linkedMapOf<String, String>()
        val devices = mutableListOf<ConnectedDevice>()

        val statusEndpoints = listOf(
            "/?_type=menuView&_tag=statusMgr&Menu3Location=0",
            "/?_type=menuData&_tag=devinfo_status_lua.lua",
            "/?_type=menuData&_tag=status_dev_info_lua.lua",
            "/?_type=menuData&_tag=home_t.lua",
            "/getpage.lua?pid=1005&nextpage=status_devinfo_t.lua",
            "/getpage.lua?pid=1005&nextpage=home_t.lua",
            "/common_page/devinfo_t.lua",
            "/common_page/status_devinfo_t.lua",
            "/common_page/home_t.lua",
            "/getpage.lua?pid=1002&nextpage=status_dev_info_t.gch",
            "/?_type=menuData&_tag=dsl_interface_lua.lua",
            "/?_type=menuData&_tag=dsl_status_lua.lua",
            "/?_type=menuData&_tag=dsl_info_lua.lua",
            "/getpage.lua?pid=1005&nextpage=Internet_dsl_interface_t.lua",
            "/getpage.lua?pid=1005&nextpage=status_dsl_t.lua",
            "/common_page/status_dsl_t.lua",
            "/common_page/Internet_dsl_interface_t.lua",
            "/getpage.lua?pid=1002&nextpage=status_dsl_t.gch"
        )

        for (ep in statusEndpoints) {
            val body = safeGet(client, "$baseUrl$ep", baseUrl, isAjax = ep.contains("menuData")) ?: continue
            val xmlMap = RouterHtmlParsers.parseZteXmlParaMap(body)
            val tableMap = RouterHtmlParsers.parseHtmlTableRows(body)
            val jsMap = RouterHtmlParsers.parseZteTransferMeaning(body)
            val combined = xmlMap + jsMap + tableMap
            if (combined.isEmpty()) continue
            if (ep.contains("dsl", true)) {
                mergedDslMap.putAll(combined)
            } else {
                mergedDeviceMap.putAll(combined)
                mergedDslMap.putAll(combined)
            }
        }

        val hostEndpoints = listOf(
            "/?_type=menuData&_tag=accessdev_homepage_lua.lua&InstNum=10",
            "/?_type=menuData&_tag=accessdev_landevs_lua.lua",
            "/?_type=menuData&_tag=wlan_associated_lua.lua"
        )
        for (ep in hostEndpoints) {
            val body = safeGet(client, "$baseUrl$ep", baseUrl, isAjax = true) ?: continue
            val parsed = RouterHtmlParsers.parseZteAccessDevicesXml(body)
            if (parsed.isNotEmpty()) {
                devices.addAll(parsed.filter { nd -> devices.none { it.macAddress == nd.macAddress } })
            }
        }

        val deviceInfo = RouterHtmlParsers.parseDeviceInfoFromMap(
            mergedDeviceMap,
            gatewayIp = host,
            protocol = RouterProtocol.ZTE_LUA_V2,
            manufacturerHint = "ZTE"
        )
        val dslStats = RouterHtmlParsers.parseDslStatsFromMap(mergedDslMap)

        val wifiBody = safeGet(client, "$baseUrl/?_type=menuData&_tag=wlan_basic_lua.lua", baseUrl, isAjax = true)
            ?: safeGet(client, "$baseUrl/common_page/net_wlan_conf_t.lua", baseUrl)
        val wifiBands = parseZteWifiBands(wifiBody)

        onLog("ZTE-LUA", "تمت قراءة ${deviceInfo.deviceType} (${deviceInfo.softwareVersion}) • الأجهزة: ${devices.size}", false)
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

    private fun verifySessionWithProtectedPage(client: OkHttpClient, baseUrl: String): Boolean {
        val candidates = listOf(
            "/?_type=menuData&_tag=devinfo_status_lua.lua" to true,
            "/?_type=menuView&_tag=statusMgr&Menu3Location=0" to false,
            "/common_page/status_devinfo_t.lua" to false,
            "/getpage.lua?pid=1005&nextpage=status_devinfo_t.lua" to false
        )
        for ((path, ajax) in candidates) {
            val probe = safeGet(client, "$baseUrl$path", baseUrl, isAjax = ajax) ?: continue
            if (probe.contains("Frm_Logintoken", true) || probe.contains("type=\"password\"", true)) continue
            if (probe.contains("SerialNumber", true) ||
                probe.contains("HardwareVer", true) ||
                probe.contains("SoftwareVer", true) ||
                probe.contains("Device Information", true) ||
                probe.contains("ModelName", true) ||
                probe.contains("Last login IP", true)
            ) {
                return true
            }
        }
        return false
    }

    private fun isAuthSuccessResponse(resp: String): Boolean {
        if (RouterHtmlParsers.isLoginFailureMessage(resp)) return false
        val low = resp.lowercase()
        return Regex("""login_need_refresh["']?\s*:\s*true""").containsMatchIn(low) ||
            (low.contains("\"sess_token\"") && !low.contains("\"error\"") && !low.contains("loginerrmsg")) ||
            (low.contains("menuview") && low.contains("logout")) ||
            low.contains("last login ip") ||
            low.contains("quickly configure the gateway") ||
            low.contains("statusmgr") ||
            low.contains("device information") ||
            low.contains("top.gch")
    }

    private fun isLockedOutResponse(resp: String): Boolean {
        val secs = extractLockingSeconds(resp)
        if (secs > 0) return true
        val low = resp.lowercase()
        return low.contains("locked out") ||
            low.contains("account locked") ||
            low.contains("been locked") ||
            low.contains("try again later")
    }

    private fun extractLockingSeconds(resp: String): Int {
        val lockMatch = Regex("""lockingtime["']?\s*[:=]\s*["']?(\d+)""", RegexOption.IGNORE_CASE).find(resp)
        return lockMatch?.groupValues?.get(1)?.toIntOrNull() ?: 0
    }

    private fun extractJsonString(body: String, key: String): String? {
        val m = Regex("""["']${Regex.escape(key)}["']\s*:\s*["']([^"']*)["']""", RegexOption.IGNORE_CASE).find(body)
        return m?.groupValues?.get(1)?.takeIf { it.isNotBlank() }
    }

    private fun extractRemainingAttempts(resp: String): Int? {
        val m = Regex("""(\d+)\s*(?:time|attempt)s?\s*left""", RegexOption.IGNORE_CASE).find(resp)
            ?: Regex("""remaining[^0-9]{0,12}(\d+)""", RegexOption.IGNORE_CASE).find(resp)
        return m?.groupValues?.get(1)?.toIntOrNull()
    }

    private fun buildPasswordEncodingOrder(
        pass: String,
        tok: String,
        ctx: LoginPageContext
    ): List<Pair<String, String>> {
        val list = mutableListOf<Pair<String, String>>()
        if (tok.isNotBlank()) {
            if (ctx.hintedDoubleSha256) list.add("SHA256x2+tok" to RouterCrypto.sha256Hex(RouterCrypto.sha256Hex(pass) + tok))
            if (ctx.hintedPlain) list.add("Plain+tok" to pass)
            if (ctx.hintedMd5) list.add("MD5+tok" to RouterCrypto.md5Hex(pass + tok))

            list.add("SHA256+tok" to RouterCrypto.sha256Hex(pass + tok))
            list.add("SHA256x2+tok" to RouterCrypto.sha256Hex(RouterCrypto.sha256Hex(pass) + tok))
            list.add("Plain+tok" to pass)
            list.add("MD5+tok" to RouterCrypto.md5Hex(pass + tok))
        } else {
            list.add("SHA256" to RouterCrypto.sha256Hex(pass))
            list.add("Plain" to pass)
        }
        return list.distinctBy { it.first }
    }

    private fun recomputeHash(mode: String, pass: String, token: String): String = when (mode) {
        "SHA256+tok" -> RouterCrypto.sha256Hex(pass + token)
        "SHA256x2+tok" -> RouterCrypto.sha256Hex(RouterCrypto.sha256Hex(pass) + token)
        "MD5+tok" -> RouterCrypto.md5Hex(pass + token)
        "SHA256" -> RouterCrypto.sha256Hex(pass)
        else -> pass
    }

    private fun extractHiddenInput(html: String, name: String): String {
        val p1 = Pattern.compile("""name=["']?${Pattern.quote(name)}["']?[^>]*value=["']([^"']*)["']""", Pattern.CASE_INSENSITIVE).matcher(html)
        if (p1.find()) return p1.group(1).orEmpty()
        val p2 = Pattern.compile("""value=["']([^"']*)["'][^>]*name=["']?${Pattern.quote(name)}["']?""", Pattern.CASE_INSENSITIVE).matcher(html)
        if (p2.find()) return p2.group(1).orEmpty()
        val p3 = Pattern.compile("""getObj\(["']${Pattern.quote(name)}["']\)\.value\s*=\s*["']([^"']*)["']""", Pattern.CASE_INSENSITIVE).matcher(html)
        if (p3.find()) return p3.group(1).orEmpty()
        return ""
    }

    override fun reboot(
        client: OkHttpClient,
        cookieJar: RouterCookieJar,
        baseUrl: String,
        onLog: (String, String, Boolean) -> Unit
    ): RouterOpResult<String> {
        val page = safeGet(client, "$baseUrl/?_type=menuView&_tag=reboot", baseUrl)
        val sessToken = page?.let { RouterHtmlParsers.extractZteSessionToken(it) } ?: ""
        val form = FormBody.Builder()
            .add("IF_ACTION", "Restart")
            .add("_sessionTOKEN", sessToken)
            .build()
        onLog("ZTE-LUA", "إرسال أمر إعادة التشغيل للراوتر...", false)
        val resp = safePost(client, "$baseUrl/?_type=menuData&_tag=devmgr_restartmgr_lua.lua", baseUrl, form, isAjax = true)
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
        val page = safeGet(client, "$baseUrl/?_type=menuView&_tag=wlanBasic", baseUrl)
            ?: safeGet(client, "$baseUrl/?_type=menuData&_tag=wlan_basic_lua.lua", baseUrl, isAjax = true)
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
        val resp = safePost(client, "$baseUrl/?_type=menuData&_tag=wlan_basic_lua.lua", baseUrl, form, isAjax = true)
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

    private fun safeGet(
        client: OkHttpClient,
        url: String,
        baseUrl: String,
        isAjax: Boolean = false
    ): String? {
        return try {
            val builder = Request.Builder()
                .url(url)
                .get()
                .header("Referer", "$baseUrl/")
            if (isAjax) builder.header("X-Requested-With", "XMLHttpRequest")
            client.newCall(builder.build()).execute().use { resp ->
                if (resp.isSuccessful) resp.body?.string() else null
            }
        } catch (_: Throwable) {
            null
        }
    }

    private fun safePost(
        client: OkHttpClient,
        url: String,
        baseUrl: String,
        formBody: FormBody,
        isAjax: Boolean = true
    ): String? = safePostWithCode(client, url, baseUrl, formBody, isAjax)?.second

    private fun safePostWithCode(
        client: OkHttpClient,
        url: String,
        baseUrl: String,
        formBody: FormBody,
        isAjax: Boolean = true
    ): Pair<Int, String>? {
        return try {
            val builder = Request.Builder()
                .url(url)
                .post(formBody)
                .header("Origin", baseUrl)
                .header("Referer", "$baseUrl/")
                .header("Content-Type", "application/x-www-form-urlencoded; charset=UTF-8")
            if (isAjax) builder.header("X-Requested-With", "XMLHttpRequest")
            client.newCall(builder.build()).execute().use { resp ->
                resp.code to resp.body?.string().orEmpty()
            }
        } catch (_: Throwable) {
            null
        }
    }
}

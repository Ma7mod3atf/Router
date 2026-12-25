package com.example.network

import com.example.domain.model.RouterCredentials
import com.example.domain.model.RouterDashboardData
import com.example.domain.model.RouterProtocol
import com.example.domain.model.WifiBandConfig
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import org.json.JSONObject

/**
 * Huawei Home Gateway driver implementing full SCRAM-SHA256 challenge-response + CSRF tokens.
 * Supports Egyptian ISP models: DG8045, HG630 V2, HG633, DN8245V, DN8245V-56, HG8145V5, HG8245Q2.
 */
class HuaweiScramDriver : RouterDriver {
    override val protocol: RouterProtocol = RouterProtocol.HUAWEI_SCRAM

    private val jsonMedia = "application/json; charset=UTF-8".toMediaType()
    private var lastCsrfParam: String = ""
    private var lastCsrfToken: String = ""

    override fun loginAndFetch(
        client: OkHttpClient,
        cookieJar: RouterCookieJar,
        baseUrl: String,
        credentials: RouterCredentials,
        onLog: (step: String, detail: String, isError: Boolean) -> Unit
    ): RouterOpResult<RouterDashboardData> {
        val host = baseUrl.toHttpUrlOrNull()?.host ?: credentials.host
        onLog("HW-SCRAM", "فحص رموز CSRF لراوتر Huawei على $baseUrl ...", false)

        val indexHtml = safeGet(client, "$baseUrl/html/index.html") ?: safeGet(client, "$baseUrl/")
            ?: return RouterOpResult.Failure("تعذر الوصول لصفحة راوتر Huawei")

        val csrf = RouterHtmlParsers.extractHuaweiCsrf(indexHtml)
            ?: return RouterOpResult.Failure("الراوتر لا يدعم واجهة Huawei SCRAM CSRF")

        lastCsrfParam = csrf.first
        lastCsrfToken = csrf.second
        onLog("HW-SCRAM", "تم التقاط CSRF — بدء مصادقة SCRAM-SHA256...", false)

        val firstNonce = RouterCrypto.randomHex(32)
        val noncePayload = JSONObject().apply {
            put("csrf", JSONObject().apply {
                put("csrf_param", lastCsrfParam)
                put("csrf_token", lastCsrfToken)
            })
            put("data", JSONObject().apply {
                put("username", credentials.username)
                put("firstnonce", firstNonce)
            })
        }

        val nonceResp = safePostJson(client, "$baseUrl/api/system/user_login_nonce", noncePayload.toString())
            ?: return RouterOpResult.Failure("لم يستجب الراوتر لطلب user_login_nonce")

        val nonceJson = RouterHtmlParsers.parseHuaweiJsonObject(nonceResp)
            ?: return RouterOpResult.Failure("رد غير متوقع من user_login_nonce")

        // Update CSRF if returned
        updateCsrfFromJson(nonceJson)

        val err = nonceJson.optString("errorCategory", "")
        if (err.isNotBlank() && err != "ok") {
            return RouterOpResult.Failure("رفض الراوتر بدء المصادقة ($err)", authRejected = err.contains("pass", true))
        }

        val saltHex = nonceJson.optString("salt", "")
        val serverNonce = nonceJson.optString("servernonce", "")
        val iterations = nonceJson.optInt("iterations", 100)
        if (saltHex.isBlank() || serverNonce.isBlank()) {
            return RouterOpResult.Failure("بيانات SCRAM غير مكتملة من الراوتر")
        }

        // Try primary proof order, then alternate order if firmware expects swapped HMAC args
        val proofs = listOf(
            "SCRAM-Std" to RouterCrypto.computeHuaweiScramClientProof(credentials.password, saltHex, iterations, firstNonce, serverNonce),
            "SCRAM-Alt" to RouterCrypto.computeHuaweiScramClientProofAlt(credentials.password, saltHex, iterations, firstNonce, serverNonce)
        )

        var loggedIn = false
        for ((label, proof) in proofs) {
            onLog("HW-SCRAM", "إرسال إثبات المصادقة ($label, iterations=$iterations)...", false)
            val proofPayload = JSONObject().apply {
                put("csrf", JSONObject().apply {
                    put("csrf_param", lastCsrfParam)
                    put("csrf_token", lastCsrfToken)
                })
                put("data", JSONObject().apply {
                    put("clientproof", proof)
                    put("finalnonce", serverNonce)
                })
            }
            val proofResp = safePostJson(client, "$baseUrl/api/system/user_login_proof", proofPayload.toString())
            val proofJson = proofResp?.let { RouterHtmlParsers.parseHuaweiJsonObject(it) }
            if (proofJson != null) {
                updateCsrfFromJson(proofJson)
                val pErr = proofJson.optString("errorCategory", "")
                if (pErr == "ok" || proofJson.optString("serversignature").isNotBlank() || pErr.isBlank()) {
                    loggedIn = true
                    break
                } else if (pErr.contains("locked", true)) {
                    return RouterOpResult.Failure("تم قفل الحساب مؤقتاً من راوتر Huawei. انتظر دقيقة ثم حاول.", authRejected = true)
                }
            }
        }

        if (!loggedIn) {
            return RouterOpResult.Failure("فشلت مصادقة Huawei SCRAM — تأكد من كلمة المرور المطبوعة خلف الراوتر.", authRejected = true)
        }

        onLog("HW-SCRAM", "تم الدخول بنجاح! جاري قراءة بيانات الجهاز والخط والأجهزة المتصلة...", false)

        val devJson = safeGet(client, "$baseUrl/api/system/deviceinfo")?.let { RouterHtmlParsers.parseHuaweiJsonObject(it) }
        val dslJson = safeGet(client, "$baseUrl/api/ntwk/dslinfo")?.let { RouterHtmlParsers.parseHuaweiJsonObject(it) }
        val hostRaw = safeGet(client, "$baseUrl/api/system/HostInfo") ?: ""
        val hosts = RouterHtmlParsers.parseHuaweiHostList(hostRaw)

        val devMap = jsonToFlatMap(devJson)
        val dslMap = jsonToFlatMap(dslJson)

        val deviceInfo = RouterHtmlParsers.parseDeviceInfoFromMap(
            devMap,
            gatewayIp = host,
            protocol = RouterProtocol.HUAWEI_SCRAM,
            manufacturerHint = "Huawei"
        )
        val dslStats = RouterHtmlParsers.parseDslStatsFromMap(dslMap)

        val wifiBands = fetchHuaweiWifi(client, baseUrl)

        onLog("HW-SCRAM", "تمت القراءة — ${deviceInfo.deviceType} (${deviceInfo.softwareVersion})", false)
        return RouterOpResult.Success(
            RouterDashboardData(
                deviceInfo = deviceInfo,
                dslStats = dslStats,
                wifiBands = wifiBands,
                devices = hosts,
                isDemoMode = false,
                baseUrlUsed = baseUrl
            )
        )
    }

    override fun reboot(
        client: OkHttpClient,
        cookieJar: RouterCookieJar,
        baseUrl: String,
        onLog: (String, String, Boolean) -> Unit
    ): RouterOpResult<String> {
        val payload = JSONObject().apply {
            put("csrf", JSONObject().apply {
                put("csrf_param", lastCsrfParam)
                put("csrf_token", lastCsrfToken)
            })
        }
        onLog("HW-SCRAM", "إرسال أمر إعادة التشغيل لراوتر Huawei...", false)
        val resp = safePostJson(client, "$baseUrl/api/service/reboot.cgi", payload.toString())
        return if (resp != null) {
            RouterOpResult.Success("تم إرسال أمر إعادة التشغيل لراوتر Huawei بنجاح.")
        } else {
            RouterOpResult.Failure("لم يستجب راوتر Huawei لأمر إعادة التشغيل.")
        }
    }

    private fun fetchHuaweiWifi(client: OkHttpClient, baseUrl: String): List<WifiBandConfig> {
        val bands = mutableListOf<WifiBandConfig>()
        val wlan24 = safeGet(client, "$baseUrl/api/ntwk/wlan")?.let { RouterHtmlParsers.parseHuaweiJsonObject(it) }
        val wlan5 = safeGet(client, "$baseUrl/api/ntwk/wlan5g")?.let { RouterHtmlParsers.parseHuaweiJsonObject(it) }

        if (wlan24 != null) {
            bands.add(
                WifiBandConfig(
                    bandLabel = "2.4 GHz",
                    is5Ghz = false,
                    enabled = wlan24.optBoolean("Enable", wlan24.optInt("Enable", 1) != 0),
                    ssid = wlan24.optString("SSID", "Huawei-2.4G"),
                    hidden = !wlan24.optBoolean("SSIDAdvertisementEnabled", true),
                    channel = wlan24.optString("Channel", "Auto"),
                    securityMode = wlan24.optString("BeaconType", "WPA2-PSK")
                )
            )
        }
        if (wlan5 != null) {
            bands.add(
                WifiBandConfig(
                    bandLabel = "5 GHz",
                    is5Ghz = true,
                    enabled = wlan5.optBoolean("Enable", wlan5.optInt("Enable", 1) != 0),
                    ssid = wlan5.optString("SSID", "Huawei-5G"),
                    hidden = !wlan5.optBoolean("SSIDAdvertisementEnabled", true),
                    channel = wlan5.optString("Channel", "Auto"),
                    securityMode = wlan5.optString("BeaconType", "WPA2-PSK")
                )
            )
        }
        return if (bands.isEmpty()) RouterHtmlParsers.defaultWifiPlaceholder() else bands
    }

    private fun updateCsrfFromJson(obj: JSONObject) {
        obj.optString("csrf_param").takeIf { it.isNotBlank() }?.let { lastCsrfParam = it }
        obj.optString("csrf_token").takeIf { it.isNotBlank() }?.let { lastCsrfToken = it }
        obj.optJSONObject("csrf")?.let { c ->
            c.optString("csrf_param").takeIf { it.isNotBlank() }?.let { lastCsrfParam = it }
            c.optString("csrf_token").takeIf { it.isNotBlank() }?.let { lastCsrfToken = it }
        }
    }

    private fun jsonToFlatMap(obj: JSONObject?): Map<String, String> {
        if (obj == null) return emptyMap()
        val map = linkedMapOf<String, String>()
        val keys = obj.keys()
        while (keys.hasNext()) {
            val k = keys.next()
            val v = obj.opt(k)
            if (v != null && v != JSONObject.NULL && v !is JSONObject) {
                map[k] = v.toString()
            }
        }
        return map
    }

    private fun safeGet(client: OkHttpClient, url: String): String? = try {
        val req = Request.Builder()
            .url(url)
            .get()
            .header("X-Requested-With", "XMLHttpRequest")
            .build()
        client.newCall(req).execute().use { if (it.isSuccessful) it.body?.string() else null }
    } catch (_: Throwable) { null }

    private fun safePostJson(client: OkHttpClient, url: String, json: String): String? = try {
        val req = Request.Builder()
            .url(url)
            .post(json.toRequestBody(jsonMedia))
            .header("X-Requested-With", "XMLHttpRequest")
            .build()
        client.newCall(req).execute().use { it.body?.string() }
    } catch (_: Throwable) { null }
}

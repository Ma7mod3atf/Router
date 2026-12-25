package com.example.network

import android.annotation.SuppressLint
import android.content.Context
import android.net.http.SslError
import android.os.Handler
import android.os.Looper
import android.webkit.CookieManager
import android.webkit.SslErrorHandler
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import com.example.domain.model.ConnectedDevice
import com.example.domain.model.DiagnosticLogEntry
import com.example.domain.model.LogSeverity
import com.example.domain.model.RouterCredentials
import com.example.domain.model.RouterDashboardData
import com.example.domain.model.RouterProtocol
import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import org.json.JSONObject
import org.json.JSONTokener
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.coroutines.resume

/**
 * Invisible offscreen WebView login & telemetry extractor.
 *
 * When a carrier-customized router firmware (such as WE ZTE H188A V2.0.1EG1T14_TE / V6.x,
 * H168N V3.5, Huawei DG8045, DN8245V, TP-Link VN020-F3) uses obfuscated client-side JavaScript
 * hashing or dynamic CSRF tokens that reject raw HTTP clients, this bridge silently runs the
 * router's OWN real login JS offscreen, captures the real session cookies + status XML/JSON/tables,
 * and returns native RouterDashboardData directly into the Dashboard — NEVER kicking the user to a browser!
 */
class SilentHeadlessRouterBridge(private val context: Context) {

    private val mainHandler = Handler(Looper.getMainLooper())
    private val timeFormat = SimpleDateFormat("HH:mm:ss", Locale.US)

    private fun log(onLog: (DiagnosticLogEntry) -> Unit, detail: String, severity: LogSeverity = LogSeverity.INFO) {
        onLog(DiagnosticLogEntry(timeFormat.format(Date()), "AUTO-JS", detail, severity))
    }

    @SuppressLint("SetJavaScriptEnabled")
    suspend fun connectSilently(
        baseUrl: String,
        credentials: RouterCredentials,
        cookieJar: RouterCookieJar,
        onLog: (DiagnosticLogEntry) -> Unit
    ): RouterOpResult<RouterDashboardData> = suspendCancellableCoroutine { cont ->
        val cleanBase = baseUrl.trimEnd('/')
        val host = cleanBase.toHttpUrlOrNull()?.host ?: credentials.host
        var finished = false
        var loginSubmitted = false
        var pollCount = 0
        var webView: WebView? = null
        var timeoutRunnable: Runnable? = null

        fun cleanupAndResume(result: RouterOpResult<RouterDashboardData>) {
            if (finished) return
            finished = true
            timeoutRunnable?.let { mainHandler.removeCallbacks(it) }
            mainHandler.post {
                try {
                    webView?.stopLoading()
                    webView?.destroy()
                } catch (_: Throwable) { }
                webView = null
            }
            if (cont.isActive) cont.resume(result)
        }

        fun syncCookiesToOkHttp() {
            try {
                val raw = CookieManager.getInstance().getCookie(cleanBase).orEmpty()
                raw.split(";").forEach { pair ->
                    val idx = pair.indexOf('=')
                    if (idx > 0) {
                        val k = pair.substring(0, idx).trim()
                        val v = pair.substring(idx + 1).trim()
                        if (k.isNotEmpty() && v.isNotEmpty()) {
                            cookieJar.setCookie(host, k, v)
                        }
                    }
                }
            } catch (_: Throwable) { }
        }

        fun extractDataInsideAuthenticatedSession(wv: WebView) {
            log(onLog, "تم تأكيد الدخول عبر محرك الجافاسكربت! جاري سحب بيانات الجهاز والخط والأجهزة...", LogSeverity.SUCCESS)
            syncCookiesToOkHttp()

            val fetchJs = """
                (async function() {
                  var out = { tables: {}, xmls: [], jsons: {}, hostsJson: "", hostXml: "", pageText: (document.body ? document.body.innerText : '').slice(0, 600) };
                  function scrapeDoc(doc) {
                    if (!doc) return;
                    doc.querySelectorAll('tr').forEach(function(r) {
                      var cells = r.querySelectorAll('th,td');
                      if (cells.length >= 2) {
                        var k = (cells[0].innerText || '').trim().replace(/:$/, '');
                        var v = (cells[1].innerText || '').trim();
                        if (k && v && k.length < 64 && v.length < 140) out.tables[k] = v;
                      }
                    });
                  }
                  scrapeDoc(document);
                  document.querySelectorAll('iframe,frame').forEach(function(f){
                    try { scrapeDoc(f.contentDocument || f.contentWindow.document); } catch(e){}
                  });

                  var urls = [
                    '/?_type=menuData&_tag=devinfo_status_lua.lua',
                    '/?_type=menuData&_tag=status_dev_info_lua.lua',
                    '/?_type=menuData&_tag=dsl_interface_lua.lua',
                    '/?_type=menuData&_tag=dsl_status_lua.lua',
                    '/?_type=menuData&_tag=dsl_info_lua.lua',
                    '/?_type=menuData&_tag=home_t.lua',
                    '/common_page/status_devinfo_t.lua',
                    '/common_page/status_dsl_t.lua',
                    '/getpage.gch?pid=1002&nextpage=status_dev_info_t.gch',
                    '/getpage.gch?pid=1002&nextpage=status_dsl_t.gch',
                    '/api/system/deviceinfo',
                    '/api/ntwk/dslinfo',
                    '/api/system/HostInfo',
                    '/?_type=menuData&_tag=accessdev_homepage_lua.lua&InstNum=10',
                    '/?_type=menuData&_tag=wlan_basic_lua.lua'
                  ];
                  for (var i = 0; i < urls.length; i++) {
                    try {
                      var u = urls[i];
                      var r = await fetch(u, { credentials: 'include', headers: {'X-Requested-With': 'XMLHttpRequest'} });
                      if (!r.ok) continue;
                      var txt = await r.text();
                      if (!txt || txt.length < 20) continue;
                      if (u.indexOf('HostInfo') >= 0) { out.hostsJson = txt; continue; }
                      if (u.indexOf('accessdev') >= 0) { out.hostXml = txt; continue; }
                      if (txt.indexOf('<ParaName>') >= 0) { out.xmls.push(txt); }
                      if (txt.trim().indexOf('{') === 0 || txt.indexOf('while(1)') === 0) { out.jsons[u] = txt; }
                      if (txt.indexOf('<tr') >= 0 || txt.indexOf('Transfer_meaning') >= 0) {
                        var tmp = document.createElement('div');
                        tmp.innerHTML = txt;
                        scrapeDoc(tmp);
                      }
                    } catch(e) {}
                  }
                  window.__RL_RESULT__ = JSON.stringify(out);
                  return 'DONE';
                })();
            """.trimIndent()

            wv.evaluateJavascript(fetchJs) {
                var checkAttempts = 0
                val checker = object : Runnable {
                    override fun run() {
                        if (finished) return
                        checkAttempts++
                        wv.evaluateJavascript("window.__RL_RESULT__ || ''") { raw ->
                            val decoded = unquoteJsString(raw)
                            if (decoded.startsWith("{")) {
                                val data = parseBridgePayload(decoded, host, cleanBase)
                                log(onLog, "اكتمل السحب بنجاح — الطراز: ${data.deviceInfo.deviceType} (${data.deviceInfo.softwareVersion})", LogSeverity.SUCCESS)
                                cleanupAndResume(RouterOpResult.Success(data))
                            } else if (checkAttempts < 12) {
                                mainHandler.postDelayed(this, 600)
                            } else {
                                cleanupAndResume(
                                    RouterOpResult.Failure("تم الدخول لكن لم تُستخرج جداول الحالة — يمكنك فتح «البوابة الذكية» يدوياً.")
                                )
                            }
                        }
                    }
                }
                mainHandler.postDelayed(checker, 700)
            }
        }

        fun checkAuthStateAndSubmit(wv: WebView) {
            if (finished) return
            pollCount++
            if (pollCount > 18) {
                cleanupAndResume(
                    RouterOpResult.Failure("انتهت مهلة التحقق الصامت من صفحة الراوتر — تأكد من كلمة المرور أو افتح البوابة الذكية.")
                )
                return
            }

            val escapedUser = JSONObject.quote(credentials.username.ifBlank { "admin" })
            val escapedPass = JSONObject.quote(credentials.password)
            val probeJs = """
                (function() {
                  var bodyTxt = (document.body ? document.body.innerText : '').toLowerCase();
                  var hasLogout = !!document.querySelector('a[id*="logout" i], input[id*="logout" i], button[id*="logout" i], #logout, #btnLogout, [onclick*="logout" i]');
                  var hasDevInfo = bodyTxt.indexOf('device information') >= 0 || bodyTxt.indexOf('software version') >= 0 || bodyTxt.indexOf('hardware version') >= 0 || bodyTxt.indexOf('dsl status') >= 0;
                  var pwdField = document.querySelector('input[type="password"], input[name*="password" i], input[id*="password" i], #Frm_Password');
                  var userField = document.querySelector('#Frm_Username, input[name*="username" i], input[id*="username" i], input[name*="user" i], input[type="text"]');
                  var errDetected = bodyTxt.indexOf('wrong password') >= 0 || bodyTxt.indexOf('incorrect') >= 0 || bodyTxt.indexOf('password is wrong') >= 0 || (bodyTxt.indexOf('error') >= 0 && bodyTxt.indexOf('login') >= 0) || bodyTxt.indexOf('three times') >= 0 || bodyTxt.indexOf('account locked') >= 0 || bodyTxt.indexOf('is locked') >= 0 || bodyTxt.indexOf('locked out') >= 0;

                  if (hasLogout || hasDevInfo || (!pwdField && bodyTxt.length > 120 && bodyTxt.indexOf('login') < 0)) {
                    return 'AUTHENTICATED';
                  }
                  if (${if (!loginSubmitted) "true" else "false"} && pwdField) {
                    if (userField) {
                      userField.value = $escapedUser;
                      userField.dispatchEvent(new Event('input', {bubbles:true}));
                      userField.dispatchEvent(new Event('change', {bubbles:true}));
                    }
                    pwdField.value = $escapedPass;
                    pwdField.dispatchEvent(new Event('input', {bubbles:true}));
                    pwdField.dispatchEvent(new Event('change', {bubbles:true}));
                    var btn = document.querySelector('#LoginId, #loginbutton, #btnLogin, input[name="Login"], button[type="submit"], input[type="submit"], button[id*="login" i], input[id*="login" i]');
                    if (btn) {
                      btn.click();
                    } else if (typeof window.dosubmit === 'function') {
                      window.dosubmit();
                    } else if (typeof window.Login === 'function') {
                      window.Login();
                    } else if (pwdField.form) {
                      pwdField.form.submit();
                    }
                    return 'SUBMITTED';
                  }
                  if (${if (loginSubmitted) "true" else "false"} && errDetected) {
                    return 'REJECTED:' + bodyTxt.slice(0, 140);
                  }
                  return 'WAITING';
                })();
            """.trimIndent()

            wv.evaluateJavascript(probeJs) { raw ->
                val state = unquoteJsString(raw)
                when {
                    state == "AUTHENTICATED" -> extractDataInsideAuthenticatedSession(wv)
                    state == "SUBMITTED" -> {
                        loginSubmitted = true
                        log(onLog, "تم ملء بيانات الدخول وتشغيل زر الدخول داخل صفحة الراوتر الحقيقية...", LogSeverity.TRYING)
                        mainHandler.postDelayed({ checkAuthStateAndSubmit(wv) }, 1200)
                    }
                    state.startsWith("REJECTED:") -> {
                        val reason = state.removePrefix("REJECTED:")
                        val locked = reason.contains("locked") || reason.contains("three")
                        cleanupAndResume(
                            RouterOpResult.Failure(
                                if (locked) "الراوتر مقفل مؤقتاً بسبب محاولات خاطئة متكررة — انتظر دقيقة وحاول مجدداً."
                                else "رفض الراوتر كلمة المرور — تأكد من مطابقة الأحرف الكبيرة/الصغيرة خلف الراوتر.",
                                authRejected = true
                            )
                        )
                    }
                    else -> mainHandler.postDelayed({ checkAuthStateAndSubmit(wv) }, 900)
                }
            }
        }

        timeoutRunnable = Runnable {
            cleanupAndResume(
                RouterOpResult.Failure("انتهت مهلة محرك الدخول الصامت. يمكنك التحقق من كلمة المرور أو فتح البوابة الذكية.")
            )
        }
        mainHandler.postDelayed(timeoutRunnable!!, 22_000L)

        mainHandler.post {
            try {
                log(onLog, "تشغيل محرك الدخول الصامت عبر جافاسكربت الراوتر ($cleanBase)...", LogSeverity.TRYING)
                val wv = WebView(context).apply {
                    CookieManager.getInstance().setAcceptCookie(true)
                    CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                    settings.apply {
                        javaScriptEnabled = true
                        domStorageEnabled = true
                        mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                        cacheMode = WebSettings.LOAD_NO_CACHE
                        userAgentString = "Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36 Chrome/120.0.0.0 Mobile Safari/537.36"
                    }
                    webViewClient = object : WebViewClient() {
                        override fun onPageFinished(view: WebView?, url: String?) {
                            if (view != null && !finished) {
                                mainHandler.postDelayed({ checkAuthStateAndSubmit(view) }, 650)
                            }
                        }

                        override fun onReceivedSslError(
                            view: WebView?,
                            handler: SslErrorHandler?,
                            error: SslError?
                        ) {
                            val h = try { android.net.Uri.parse(error?.url ?: "").host.orEmpty() } catch (_: Throwable) { "" }
                            val parts = h.split(".")
                            val a = parts.getOrNull(0)?.toIntOrNull()
                            val b = parts.getOrNull(1)?.toIntOrNull()
                            val isLan = h == "localhost" || h == "127.0.0.1" ||
                                (parts.size == 4 && ((a == 192 && b == 168) || a == 10 || (a == 172 && b != null && b in 16..31)))
                            if (isLan) handler?.proceed() else handler?.cancel()
                        }
                    }
                }
                webView = wv
                wv.loadUrl("$cleanBase/")
            } catch (e: Throwable) {
                cleanupAndResume(RouterOpResult.Failure("تعذر بدء محرك WebView الصامت: ${e.message}"))
            }
        }

        cont.invokeOnCancellation {
            timeoutRunnable?.let { mainHandler.removeCallbacks(it) }
            mainHandler.post {
                try {
                    webView?.stopLoading()
                    webView?.destroy()
                } catch (_: Throwable) { }
                webView = null
            }
        }
    }

    private fun parseBridgePayload(jsonText: String, host: String, baseUrl: String): RouterDashboardData {
        val mergedDev = linkedMapOf<String, String>()
        val mergedDsl = linkedMapOf<String, String>()
        val devices = mutableListOf<ConnectedDevice>()

        try {
            val root = JSONObject(jsonText)
            root.optJSONObject("tables")?.let { tbl ->
                val keys = tbl.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    val v = tbl.optString(k)
                    mergedDev[k] = v
                    mergedDsl[k] = v
                }
            }
            root.optJSONArray("xmls")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val xml = arr.optString(i)
                    val m = RouterHtmlParsers.parseZteXmlParaMap(xml)
                    mergedDev.putAll(m)
                    mergedDsl.putAll(m)
                }
            }
            root.optJSONObject("jsons")?.let { jsons ->
                val keys = jsons.keys()
                while (keys.hasNext()) {
                    val url = keys.next()
                    val obj = RouterHtmlParsers.parseHuaweiJsonObject(jsons.optString(url)) ?: continue
                    val jk = obj.keys()
                    while (jk.hasNext()) {
                        val k = jk.next()
                        val v = obj.opt(k)
                        if (v != null && v != JSONObject.NULL && v !is JSONObject) {
                            mergedDev[k] = v.toString()
                            mergedDsl[k] = v.toString()
                        }
                    }
                }
            }
            val hostsJson = root.optString("hostsJson")
            if (hostsJson.isNotBlank()) {
                devices.addAll(RouterHtmlParsers.parseHuaweiHostList(hostsJson))
            }
            val hostXml = root.optString("hostXml")
            if (hostXml.isNotBlank()) {
                devices.addAll(RouterHtmlParsers.parseZteAccessDevicesXml(hostXml))
            }
        } catch (_: Throwable) { }

        val deviceInfo = RouterHtmlParsers.parseDeviceInfoFromMap(
            mergedDev,
            gatewayIp = host,
            protocol = RouterProtocol.ZTE_LUA_V2,
            manufacturerHint = "ZTE / Router"
        )
        val dslStats = RouterHtmlParsers.parseDslStatsFromMap(mergedDsl)

        return RouterDashboardData(
            deviceInfo = deviceInfo,
            dslStats = dslStats,
            wifiBands = RouterHtmlParsers.defaultWifiPlaceholder(),
            devices = devices,
            isDemoMode = false,
            baseUrlUsed = baseUrl
        )
    }

    private fun unquoteJsString(raw: String?): String {
        if (raw == null || raw == "null") return ""
        return try {
            if (raw.startsWith("\"")) JSONTokener(raw).nextValue().toString() else raw
        } catch (_: Throwable) {
            raw.trim('"')
        }
    }
}

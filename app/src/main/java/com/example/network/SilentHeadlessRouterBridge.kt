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
            log(onLog, "تم تأكيد الدخول بنجاح داخل الراوتر! جاري سحب بيانات الجهاز والخط والأجهزة...", LogSeverity.SUCCESS)
            syncCookiesToOkHttp()

            val fetchJs = """
                (async function() {
                  var out = { tables: {}, xmls: [], htmls: [], jsons: {}, hostsJson: "", hostXml: "", pageText: (document.body ? document.body.innerText : '').slice(0, 600) };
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
                    '/getpage.lua?pid=1005&nextpage=status_devinfo_t.lua',
                    '/getpage.lua?pid=1005&nextpage=Internet_dsl_interface_t.lua',
                    '/getpage.lua?pid=1005&nextpage=status_dsl_t.lua',
                    '/common_page/status_devinfo_t.lua',
                    '/common_page/devinfo_t.lua',
                    '/common_page/status_dsl_t.lua',
                    '/common_page/Internet_dsl_interface_t.lua',
                    '/common_page/home_t.lua',
                    '/common_page/home_associate_device_lua.lua',
                    '/?_type=menuData&_tag=devinfo_status_lua.lua',
                    '/?_type=menuData&_tag=status_dev_info_lua.lua',
                    '/?_type=menuData&_tag=dsl_interface_lua.lua',
                    '/?_type=menuData&_tag=dsl_status_lua.lua',
                    '/?_type=menuData&_tag=dsl_info_lua.lua',
                    '/?_type=menuData&_tag=home_t.lua',
                    '/?_type=menuData&_tag=accessdev_homepage_lua.lua&InstNum=10',
                    '/?_type=menuData&_tag=wlan_basic_lua.lua',
                    '/function_module/status_module/devinfo_lua.lua',
                    '/getpage.gch?pid=1002&nextpage=status_dev_info_t.gch',
                    '/getpage.gch?pid=1002&nextpage=status_dsl_t.gch',
                    '/api/system/deviceinfo',
                    '/api/ntwk/dslinfo',
                    '/api/system/HostInfo'
                  ];
                  for (var i = 0; i < urls.length; i++) {
                    try {
                      var u = urls[i];
                      var r = await fetch(u, { credentials: 'include', headers: {'X-Requested-With': 'XMLHttpRequest'} });
                      if (!r.ok) continue;
                      var txt = await r.text();
                      if (!txt || txt.length < 20) continue;
                      if (u.indexOf('HostInfo') >= 0) { out.hostsJson = txt; continue; }
                      if (u.indexOf('accessdev') >= 0 || u.indexOf('associate_device') >= 0) { out.hostXml += '\n' + txt; }
                      if (txt.indexOf('<ParaName>') >= 0) { out.xmls.push(txt); }
                      if (txt.indexOf('Transfer_meaning') >= 0 || txt.indexOf('ModelName') >= 0 || txt.indexOf('SoftwareVer') >= 0 || txt.indexOf('SerialNumber') >= 0 || txt.indexOf('DownstreamCurrRate') >= 0) {
                        out.htmls.push(txt.slice(0, 60000));
                      }
                      if (txt.trim().indexOf('{') === 0 || txt.indexOf('while(1)') === 0) { out.jsons[u] = txt; }
                      if (txt.indexOf('<tr') >= 0) {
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
                            } else if (checkAttempts < 14) {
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
                    RouterOpResult.Failure("انتهت مهلة التحقق الصامت من صفحة الراوتر — انسخ سجل الفحص بالأسفل لمراجعة رد الراوتر.")
                )
                return
            }

            val escapedUser = JSONObject.quote(credentials.username.trim().ifBlank { "admin" })
            val escapedPass = JSONObject.quote(credentials.password)
            val probeJs = """
                (function() {
                  function isVisible(el) {
                    if (!el) return false;
                    if (el.type === 'hidden' || el.disabled) return false;
                    var st = window.getComputedStyle(el);
                    if (st.display === 'none' || st.visibility === 'hidden' || parseFloat(st.opacity || '1') === 0) return false;
                    var r = el.getBoundingClientRect();
                    return (r.width > 0 && r.height > 0) || el.offsetParent !== null;
                  }
                  function findVisible(doc, selectors) {
                    for (var i = 0; i < selectors.length; i++) {
                      var list = doc.querySelectorAll(selectors[i]);
                      for (var j = 0; j < list.length; j++) {
                        if (isVisible(list[j])) return list[j];
                      }
                    }
                    return null;
                  }
                  function setNativeValue(el, val) {
                    try {
                      el.focus();
                      var setter = Object.getOwnPropertyDescriptor(window.HTMLInputElement.prototype, 'value').set;
                      if (setter) setter.call(el, val); else el.value = val;
                    } catch(e) {
                      el.value = val;
                    }
                    ['input', 'keydown', 'keyup', 'change', 'blur'].forEach(function(evt) {
                      try { el.dispatchEvent(new Event(evt, {bubbles: true})); } catch(e) {}
                    });
                  }
                  function collectVisibleErrorText(doc) {
                    var errEls = doc.querySelectorAll('[id*="err" i], [class*="err" i], [id*="tip" i], [class*="alert" i], [id*="msg" i], .login_error, #login_error, #LoginId_err');
                    var msgs = [];
                    for (var i = 0; i < errEls.length; i++) {
                      var el = errEls[i];
                      if (!isVisible(el)) continue;
                      var t = (el.innerText || '').trim();
                      if (t.length >= 4 && t.length <= 160) msgs.push(t);
                    }
                    return msgs.join(' | ');
                  }

                  var docs = [document];
                  document.querySelectorAll('iframe,frame').forEach(function(f){
                    try {
                      var cd = f.contentDocument || f.contentWindow.document;
                      if (cd) docs.push(cd);
                    } catch(e) {}
                  });

                  var targetDoc = document;
                  var pwdField = null;
                  var userField = null;
                  for (var d = 0; d < docs.length; d++) {
                    var p = findVisible(docs[d], ['#Frm_Password', '#txt_Password', 'input[name="Password"]', 'input[name="Frm_Password"]', 'input[type="password"]']);
                    if (p) {
                      targetDoc = docs[d];
                      pwdField = p;
                      userField = findVisible(docs[d], ['#Frm_Username', '#txt_Username', 'input[name="Username"]', 'input[name="Frm_Username"]', 'input[name*="user" i]', 'input[type="text"]']);
                      break;
                    }
                  }

                  var bodyTxt = (targetDoc.body ? targetDoc.body.innerText : '').toLowerCase();
                  var hasLogout = !!targetDoc.querySelector('a[id*="logout" i], input[id*="logout" i], button[id*="logout" i], a[id*="logoff" i], input[id*="logoff" i], button[id*="logoff" i], span[id*="logout" i], span[id*="logoff" i], #logout, #btnLogout, #LogOff, [onclick*="logout" i], [onclick*="logoff" i]');
                  var hasAuthBanner = bodyTxt.indexOf('last login ip') >= 0 ||
                                      bodyTxt.indexOf('click this button to quickly configure') >= 0 ||
                                      bodyTxt.indexOf('management & diagnosis') >= 0 ||
                                      bodyTxt.indexOf('local network') >= 0 && bodyTxt.indexOf('internet') >= 0 ||
                                      bodyTxt.indexOf('device information') >= 0 ||
                                      bodyTxt.indexOf('software version') >= 0 ||
                                      bodyTxt.indexOf('hardware version') >= 0 ||
                                      bodyTxt.indexOf('dsl status') >= 0 ||
                                      bodyTxt.indexOf('log off') >= 0 ||
                                      bodyTxt.indexOf('logout') >= 0;

                  if (hasLogout || hasAuthBanner || (${if (loginSubmitted) "true" else "false"} && !pwdField && bodyTxt.length > 60)) {
                    return 'AUTHENTICATED';
                  }

                  if (${if (!loginSubmitted) "true" else "false"} && pwdField) {
                    window.__RL_ERR_BEFORE__ = collectVisibleErrorText(targetDoc);
                    if (userField) setNativeValue(userField, $escapedUser);
                    setNativeValue(pwdField, $escapedPass);

                    var btn = findVisible(targetDoc, ['#LoginId', '#loginbutton', '#btnLogin', 'input[name="Login"]', 'button[type="submit"]', 'input[type="submit"]', 'button[id*="login" i]', 'input[id*="login" i]', 'a[id*="login" i]']);
                    var info = 'u=' + (userField ? (userField.id || userField.name || 'text') : 'none') +
                               ',p=' + (pwdField.id || pwdField.name || 'pwd') +
                               ',b=' + (btn ? (btn.id || btn.tagName) : 'fn');
                    if (btn) {
                      btn.click();
                    } else if (targetDoc.defaultView && typeof targetDoc.defaultView.dosubmit === 'function') {
                      targetDoc.defaultView.dosubmit();
                    } else if (targetDoc.defaultView && typeof targetDoc.defaultView.Login === 'function') {
                      targetDoc.defaultView.Login();
                    } else if (pwdField.form) {
                      pwdField.form.submit();
                    } else {
                      return 'NO_BTN:' + info;
                    }
                    return 'SUBMITTED:' + info;
                  }

                  if (${if (loginSubmitted) "true" else "false"}) {
                    var errNow = collectVisibleErrorText(targetDoc);
                    var before = window.__RL_ERR_BEFORE__ || '';
                    if (errNow && errNow !== before) {
                      var low = errNow.toLowerCase();
                      var isRealAuthErr = low.indexOf('incorrect') >= 0 || low.indexOf('wrong password') >= 0 || low.indexOf('password is wrong') >= 0 || low.indexOf('invalid') >= 0 || low.indexOf('locked') >= 0 || low.indexOf('three times') >= 0 || low.indexOf('err_user') >= 0;
                      if (isRealAuthErr) {
                        return 'REJECTED:' + errNow.slice(0, 160);
                      }
                      return 'ERR_OTHER:' + errNow.slice(0, 160);
                    }
                  }
                  return 'WAITING';
                })();
            """.trimIndent()

            wv.evaluateJavascript(probeJs) { raw ->
                val state = unquoteJsString(raw)
                when {
                    state == "AUTHENTICATED" -> extractDataInsideAuthenticatedSession(wv)
                    state.startsWith("SUBMITTED:") -> {
                        loginSubmitted = true
                        val detail = state.removePrefix("SUBMITTED:")
                        log(onLog, "تم ملء الحقول المرئية وإرسال الدخول ($detail)...", LogSeverity.TRYING)
                        mainHandler.postDelayed({ checkAuthStateAndSubmit(wv) }, 1500)
                    }
                    state.startsWith("NO_BTN:") -> {
                        cleanupAndResume(
                            RouterOpResult.Failure("لم يُعثر على زر الدخول داخل صفحة الراوتر (${state.removePrefix("NO_BTN:")}).")
                        )
                    }
                    state.startsWith("REJECTED:") -> {
                        val routerMsg = state.removePrefix("REJECTED:")
                        val low = routerMsg.lowercase()
                        val locked = low.contains("locked") || low.contains("three times")
                        log(onLog, "رد خطأ ظاهر من الراوتر: $routerMsg", LogSeverity.ERROR)
                        cleanupAndResume(
                            RouterOpResult.Failure(
                                if (locked) "الراوتر مقفل مؤقتاً بسبب محاولات متكررة — انتظر دقيقة وحاول مجدداً.\nرد الراوتر: $routerMsg"
                                else "رد الراوتر برفض الدخول: \"$routerMsg\"\nتأكد من الحقول أو شارك سجل الفحص بالأسفل.",
                                authRejected = locked
                            )
                        )
                    }
                    state.startsWith("ERR_OTHER:") -> {
                        val msg = state.removePrefix("ERR_OTHER:")
                        val low = msg.lowercase()
                        if (low.contains("last login ip") || low.contains("quickly configure")) {
                            extractDataInsideAuthenticatedSession(wv)
                        } else {
                            if (pollCount <= 3 || pollCount % 4 == 0) {
                                log(onLog, "رسالة من صفحة الراوتر: $msg", LogSeverity.WARNING)
                            }
                            mainHandler.postDelayed({ checkAuthStateAndSubmit(wv) }, 1000)
                        }
                    }
                    else -> mainHandler.postDelayed({ checkAuthStateAndSubmit(wv) }, 900)
                }
            }
        }

        timeoutRunnable = Runnable {
            cleanupAndResume(
                RouterOpResult.Failure("انتهت مهلة محرك الدخول الصامت — انسخ سجل الفحص بالأسفل لمراجعة رد الراوتر الدقيق.")
            )
        }
        mainHandler.postDelayed(timeoutRunnable!!, 24_000L)

        mainHandler.post {
            try {
                log(onLog, "تشغيل محرك الدخول الصامت عبر جافاسكربت الراوتر ($cleanBase)...", LogSeverity.TRYING)
                val cm = CookieManager.getInstance()
                cm.setAcceptCookie(true)
                cm.setCookie(cleanBase, "_TESTCOOKIESUPPORT=1; Path=/")
                val wv = WebView(context).apply {
                    cm.setAcceptThirdPartyCookies(this, true)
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
                                mainHandler.postDelayed({ checkAuthStateAndSubmit(view) }, 750)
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
            root.optJSONArray("htmls")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val html = arr.optString(i)
                    val m1 = RouterHtmlParsers.parseZteTransferMeaning(html)
                    val m2 = RouterHtmlParsers.parseHtmlTableRows(html)
                    mergedDev.putAll(m1)
                    mergedDev.putAll(m2)
                    mergedDsl.putAll(m1)
                    mergedDsl.putAll(m2)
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

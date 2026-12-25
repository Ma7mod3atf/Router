package com.example.ui.screens

import android.annotation.SuppressLint
import android.net.http.SslError
import android.webkit.CookieManager
import android.webkit.SslErrorHandler
import android.webkit.WebChromeClient
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.domain.model.RouterCredentials
import com.example.ui.components.LtrMonoText
import com.example.ui.theme.MonoMetricStyle
import org.json.JSONObject

/**
 * Guaranteed 100% Fallback Smart WebView Portal.
 * Opens the router's native portal inside the app with:
 * - Private LAN self-signed SSL support
 * - One-tap Auto-Fill for username & password
 * - One-tap DOM Table Extractor that imports Device Info & DSL readings back into our Arabic Dashboard!
 */
@OptIn(ExperimentalMaterial3Api::class)
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun SmartWebFallbackScreen(
    credentials: RouterCredentials,
    onClose: () -> Unit,
    onIngestExtractedData: (Map<String, String>, String) -> Unit,
    onNotify: (String) -> Unit
) {
    val cleanHost = credentials.host.trim()
        .removePrefix("http://")
        .removePrefix("https://")
        .substringBefore("/")
        .ifBlank { "192.168.1.1" }
    val initialUrl = "${if (credentials.preferHttps) "https" else "http"}://$cleanHost"

    var currentUrl by remember { mutableStateOf(initialUrl) }
    var progress by remember { mutableIntStateOf(0) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }

    BackHandler {
        val wv = webViewRef
        if (wv != null && wv.canGoBack()) {
            wv.goBack()
        } else {
            onClose()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("بوابة الراوتر الذكية", style = MaterialTheme.typography.titleMedium)
                        LtrMonoText(
                            text = currentUrl,
                            style = MonoMetricStyle.copy(fontSize = MaterialTheme.typography.labelSmall.fontSize),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onClose, modifier = Modifier.testTag("web_portal_close_btn")) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "العودة")
                    }
                },
                actions = {
                    IconButton(onClick = { webViewRef?.reload() }) {
                        Icon(Icons.Outlined.Refresh, contentDescription = "إعادة تحميل")
                    }
                }
            )
        },
        bottomBar = {
            Surface(
                tonalElevation = 3.dp,
                shadowElevation = 6.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        onClick = {
                            val escapedUser = JSONObject.quote(credentials.username)
                            val escapedPass = JSONObject.quote(credentials.password)
                            val js = """
                                (function(){
                                  var u = document.querySelector('input[name*="user" i], input[id*="user" i], input[type="text"]');
                                  var p = document.querySelector('input[type="password"], input[name*="pass" i], input[id*="pass" i]');
                                  if(u){ u.value = $escapedUser; u.dispatchEvent(new Event('input', {bubbles:true})); }
                                  if(p){ p.value = $escapedPass; p.dispatchEvent(new Event('input', {bubbles:true})); }
                                  return (u?'U':'')+(p?'P':'');
                                })();
                            """.trimIndent()
                            webViewRef?.evaluateJavascript(js) { res ->
                                if (res?.contains("P") == true) onNotify("تم ملء بيانات الدخول تلقائياً — اضغط Login في الصفحة.")
                                else onNotify("لم يُعثر على حقول دخول في هذه الصفحة بعد.")
                            }
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("web_autofill_btn")
                    ) {
                        Icon(Icons.Outlined.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("ملء الدخول", maxLines = 1)
                    }

                    Button(
                        onClick = {
                            val extractJs = """
                                (function(){
                                  var map = {};
                                  var rows = document.querySelectorAll('tr');
                                  rows.forEach(function(r){
                                    var cells = r.querySelectorAll('th,td');
                                    if(cells.length >= 2){
                                      var k = (cells[0].innerText || '').trim().replace(/:$/, '');
                                      var v = (cells[1].innerText || '').trim();
                                      if(k && v && k.length < 60 && v.length < 120){ map[k] = v; }
                                    }
                                  });
                                  return JSON.stringify(map);
                                })();
                            """.trimIndent()
                            webViewRef?.evaluateJavascript(extractJs) { raw ->
                                try {
                                    val unquoted = if (raw != null && raw.startsWith("\"")) {
                                        org.json.JSONTokener(raw).nextValue().toString()
                                    } else raw ?: "{}"
                                    val obj = JSONObject(unquoted)
                                    val out = linkedMapOf<String, String>()
                                    val keys = obj.keys()
                                    while (keys.hasNext()) {
                                        val k = keys.next()
                                        out[k] = obj.optString(k)
                                    }
                                    if (out.isEmpty()) {
                                        onNotify("افتح صفحة Device Information أو DSL Status داخل الراوتر ثم اضغط استخراج.")
                                    } else {
                                        onIngestExtractedData(out, currentUrl)
                                    }
                                } catch (_: Throwable) {
                                    onNotify("تعذر قراءة الجدول — تأكد من فتح صفحة الحالة ثم أعد المحاولة.")
                                }
                            }
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1.25f)
                            .testTag("web_extract_btn")
                    ) {
                        Icon(Icons.Outlined.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("استخراج البيانات", maxLines = 1)
                    }
                }
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            if (progress in 1..99) {
                LinearProgressIndicator(
                    progress = { progress / 100f },
                    modifier = Modifier.fillMaxWidth()
                )
            }
            Box(modifier = Modifier.fillMaxSize()) {
                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { ctx ->
                        WebView(ctx).apply {
                            webViewRef = this
                            CookieManager.getInstance().setAcceptCookie(true)
                            CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                            settings.apply {
                                javaScriptEnabled = true
                                domStorageEnabled = true
                                mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                                useWideViewPort = true
                                loadWithOverviewMode = true
                                builtInZoomControls = true
                                displayZoomControls = false
                            }
                            webChromeClient = object : WebChromeClient() {
                                override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                    progress = newProgress
                                }
                            }
                            webViewClient = object : WebViewClient() {
                                override fun onPageFinished(view: WebView?, url: String?) {
                                    if (!url.isNullOrBlank()) currentUrl = url
                                }

                                override fun onReceivedSslError(
                                    view: WebView?,
                                    handler: SslErrorHandler?,
                                    error: SslError?
                                ) {
                                    val urlHost = try {
                                        android.net.Uri.parse(error?.url ?: "").host.orEmpty()
                                    } catch (_: Throwable) { "" }
                                    val isLan = urlHost.startsWith("192.168.") ||
                                        urlHost.startsWith("10.") ||
                                        urlHost.startsWith("172.") ||
                                        urlHost == "localhost" ||
                                        urlHost == "127.0.0.1"
                                    if (isLan) handler?.proceed() else handler?.cancel()
                                }
                            }
                            loadUrl(initialUrl)
                        }
                    }
                )
            }
        }
    }
}

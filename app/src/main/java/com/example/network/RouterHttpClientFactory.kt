package com.example.network

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.wifi.WifiManager
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.HttpUrl
import okhttp3.OkHttpClient
import okhttp3.TlsVersion
import okhttp3.ConnectionSpec
import java.net.Inet4Address
import java.security.SecureRandom
import java.security.cert.X509Certificate
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLContext
import javax.net.ssl.TrustManager
import javax.net.ssl.X509TrustManager

/**
 * CookieJar that preserves router session cookies (SID, SessionID_R3, JSESSIONID, _TESTCOOKIESUPPORT)
 * across paths and ports on the same router host.
 */
class RouterCookieJar : CookieJar {
    private val store = ConcurrentHashMap<String, MutableList<Cookie>>()

    override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
        if (cookies.isEmpty()) return
        val hostCookies = store.getOrPut(url.host) { mutableListOf() }
        synchronized(hostCookies) {
            for (cookie in cookies) {
                hostCookies.removeAll { it.name == cookie.name }
                if (cookie.value.isNotEmpty() && cookie.value != "deleted") {
                    hostCookies.add(cookie)
                }
            }
        }
    }

    override fun loadForRequest(url: HttpUrl): List<Cookie> {
        val hostCookies = store[url.host] ?: return emptyList()
        synchronized(hostCookies) {
            val now = System.currentTimeMillis()
            hostCookies.removeAll { it.expiresAt < now }
            return hostCookies.toList()
        }
    }

    fun getCookieValue(host: String, name: String): String? {
        return store[host]?.firstOrNull { it.name.equals(name, ignoreCase = true) }?.value
    }

    fun setCookie(host: String, name: String, value: String) {
        val hostCookies = store.getOrPut(host) { mutableListOf() }
        synchronized(hostCookies) {
            hostCookies.removeAll { it.name == name }
            hostCookies.add(
                Cookie.Builder()
                    .name(name)
                    .value(value)
                    .domain(host)
                    .path("/")
                    .build()
            )
        }
    }

    fun clear() {
        store.clear()
    }
}

class RouterHttpClientFactory(private val context: Context) {

    fun isPrivateLanHost(host: String): Boolean {
        val h = host.trim().lowercase()
        if (h == "localhost" || h == "127.0.0.1") return true
        val parts = h.split(".")
        if (parts.size != 4) return false
        val a = parts[0].toIntOrNull() ?: return false
        val b = parts[1].toIntOrNull() ?: return false
        return when {
            a == 192 && b == 168 -> true
            a == 10 -> true
            a == 172 && b in 16..31 -> true
            else -> false
        }
    }

    /**
     * Automatically discovers the current Wi-Fi router gateway IP (e.g., 192.168.1.1).
     */
    @Suppress("DEPRECATION")
    fun detectGatewayIp(): String? {
        return try {
            val cm = context.getSystemService(ConnectivityManager::class.java)
            val wifiNetwork = findWifiNetwork(cm)
            if (wifiNetwork != null) {
                val props = cm?.getLinkProperties(wifiNetwork)
                val gateway = props?.routes
                    ?.firstOrNull { it.isDefaultRoute && it.gateway is Inet4Address }
                    ?.gateway?.hostAddress
                if (!gateway.isNullOrBlank() && gateway != "0.0.0.0") {
                    return gateway
                }
            }

            // Fallback via WifiManager DHCP info
            val wifiManager = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
            val gwInt = wifiManager?.dhcpInfo?.gateway ?: 0
            if (gwInt != 0) {
                val ip = "${gwInt and 0xff}.${gwInt shr 8 and 0xff}.${gwInt shr 16 and 0xff}.${gwInt shr 24 and 0xff}"
                if (ip != "0.0.0.0") return ip
            }
            null
        } catch (_: Throwable) {
            null
        }
    }

    fun isOnWifi(): Boolean {
        return try {
            val cm = context.getSystemService(ConnectivityManager::class.java)
            findWifiNetwork(cm) != null
        } catch (_: Throwable) {
            false
        }
    }

    fun getCurrentWifiSsid(): String? {
        return try {
            val wifiManager = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
            val raw = wifiManager?.connectionInfo?.ssid?.trim('"')
            if (raw.isNullOrBlank() || raw == "<unknown ssid>") null else raw
        } catch (_: Throwable) {
            null
        }
    }

    private fun findWifiNetwork(cm: ConnectivityManager?): Network? {
        if (cm == null) return null
        val active = cm.activeNetwork
        if (active != null) {
            val caps = cm.getNetworkCapabilities(active)
            if (caps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true) {
                return active
            }
        }
        return cm.allNetworks.firstOrNull { net ->
            cm.getNetworkCapabilities(net)?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
        }
    }

    /**
     * Builds an OkHttpClient tuned specifically for local Egyptian ISP routers:
     * - Binds to the Wi-Fi interface when present so cellular data doesn't hijack 192.168.1.1
     * - Allows cleartext HTTP & legacy TLS 1.0/1.1/1.2 for older routers
     * - Accepts self-signed router certificates ONLY for RFC1918 private LAN hosts
     * - Preserves session cookies via RouterCookieJar
     */
    fun createClient(cookieJar: RouterCookieJar, targetHost: String, timeoutSeconds: Long = 8L): OkHttpClient {
        val builder = OkHttpClient.Builder()
            .cookieJar(cookieJar)
            .connectTimeout(timeoutSeconds, TimeUnit.SECONDS)
            .readTimeout(timeoutSeconds + 4, TimeUnit.SECONDS)
            .writeTimeout(timeoutSeconds, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .retryOnConnectionFailure(true)
            .addInterceptor { chain ->
                val req = chain.request().newBuilder()
                    .header("User-Agent", "Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36 Chrome/120.0.0.0 Mobile Safari/537.36")
                    .header("Accept", "text/html,application/xhtml+xml,application/xml,application/json;q=0.9,*/*;q=0.8")
                    .header("Accept-Language", "en-US,en;q=0.9,ar;q=0.8")
                    .build()
                chain.proceed(req)
            }

        // Bind to Wi-Fi network if connected so mobile data never blocks local LAN access
        try {
            val cm = context.getSystemService(ConnectivityManager::class.java)
            findWifiNetwork(cm)?.let { wifiNet ->
                builder.socketFactory(wifiNet.socketFactory)
            }
        } catch (_: Throwable) {
            // Fall back to default socket factory
        }

        // Support legacy TLS + self-signed certificates strictly for local private LAN router IPs
        if (isPrivateLanHost(targetHost)) {
            try {
                val lanTrustManager = object : X509TrustManager {
                    override fun checkClientTrusted(chain: Array<out X509Certificate>?, authType: String?) = Unit
                    override fun checkServerTrusted(chain: Array<out X509Certificate>?, authType: String?) = Unit
                    override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()
                }
                val sslContext = SSLContext.getInstance("TLS")
                sslContext.init(null, arrayOf<TrustManager>(lanTrustManager), SecureRandom())
                builder.sslSocketFactory(sslContext.socketFactory, lanTrustManager)
                builder.hostnameVerifier { hostname, _ -> isPrivateLanHost(hostname) }

                val legacySpec = ConnectionSpec.Builder(ConnectionSpec.COMPATIBLE_TLS)
                    .tlsVersions(TlsVersion.TLS_1_3, TlsVersion.TLS_1_2, TlsVersion.TLS_1_1, TlsVersion.TLS_1_0)
                    .build()
                builder.connectionSpecs(listOf(ConnectionSpec.CLEARTEXT, legacySpec, ConnectionSpec.MODERN_TLS))
            } catch (_: Throwable) {
                // Keep default TLS config if device rejects legacy protocols
            }
        }

        return builder.build()
    }

    fun buildCandidateBaseUrls(hostInput: String, preferHttps: Boolean, customPort: Int?): List<String> {
        val clean = hostInput.trim()
            .removePrefix("http://")
            .removePrefix("https://")
            .substringBefore("/")
            .substringBefore(":")
            .ifBlank { "192.168.1.1" }

        if (customPort != null && customPort in 1..65535) {
            val primaryScheme = if (preferHttps) "https" else "http"
            val altScheme = if (preferHttps) "http" else "https"
            return listOf("$primaryScheme://$clean:$customPort", "$altScheme://$clean:$customPort")
        }

        return if (preferHttps) {
            listOf("https://$clean", "http://$clean", "https://$clean:8443", "http://$clean:8080")
        } else {
            listOf("http://$clean", "https://$clean", "http://$clean:8080", "https://$clean:8443")
        }
    }
}

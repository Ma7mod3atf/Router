package com.example

import com.example.domain.model.LineTechnology
import com.example.domain.model.RouterCredentials
import com.example.domain.model.RouterProtocol
import com.example.network.HuaweiScramDriver
import com.example.network.RouterCookieJar
import com.example.network.RouterCrypto
import com.example.network.RouterOpResult
import com.example.network.ZteLegacyGchDriver
import com.example.network.ZteLuaDriver
import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.net.InetSocketAddress
import java.net.URLDecoder
import java.nio.charset.StandardCharsets
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

/**
 * Real localhost HTTP server integration tests exercising OkHttp + RouterCookieJar + drivers
 * over actual TCP loopback sockets against simulated Egyptian ISP router firmwares.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class LocalRouterIntegrationTest {

    private fun startServer(handler: (HttpExchange) -> Unit): HttpServer {
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/") { ex ->
            try {
                handler(ex)
            } catch (t: Throwable) {
                send(ex, 500, "text/plain", "ERR: ${t.message}")
            } finally {
                ex.close()
            }
        }
        server.start()
        return server
    }

    private fun send(
        ex: HttpExchange,
        status: Int,
        contentType: String,
        body: String,
        setCookie: String? = null
    ) {
        val bytes = body.toByteArray(StandardCharsets.UTF_8)
        ex.responseHeaders.add("Content-Type", "$contentType; charset=utf-8")
        if (setCookie != null) {
            ex.responseHeaders.add("Set-Cookie", setCookie)
        }
        ex.sendResponseHeaders(status, bytes.size.toLong())
        ex.responseBody.use { it.write(bytes) }
    }

    private fun parseForm(ex: HttpExchange): Map<String, String> {
        val raw = ex.requestBody.bufferedReader(StandardCharsets.UTF_8).readText()
        if (raw.isBlank()) return emptyMap()
        return raw.split("&").mapNotNull { pair ->
            val idx = pair.indexOf('=')
            if (idx <= 0) null
            else URLDecoder.decode(pair.substring(0, idx), "UTF-8") to
                URLDecoder.decode(pair.substring(idx + 1), "UTF-8")
        }.toMap()
    }

    private fun makeClient(jar: RouterCookieJar): OkHttpClient = OkHttpClient.Builder()
        .cookieJar(jar)
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(5, TimeUnit.SECONDS)
        .build()

    @Test
    fun zteH188a_sha256WithToken_originAndReferer_succeedsAndParsesExactFields() {
        val secretPass = "We@H188A_Pass!"
        val tokenSeq = AtomicInteger(1000)
        var currentToken = ""
        val authedSid = "SID_H188A_OK_99"
        val sawOrigin = AtomicBoolean(false)
        val sawReferer = AtomicBoolean(false)
        val sawCookieSupport = AtomicBoolean(false)

        val server = startServer { ex ->
            val uri = ex.requestURI.toString()
            val cookie = ex.requestHeaders.getFirst("Cookie").orEmpty()
            val isAuthed = cookie.contains("SID=$authedSid")

            when {
                uri.contains("_tag=login_token") -> {
                    currentToken = tokenSeq.incrementAndGet().toString()
                    send(ex, 200, "text/xml", "<ajax_response_xml_root>$currentToken</ajax_response_xml_root>")
                }
                ex.requestMethod == "POST" && uri.contains("_tag=login_entry") -> {
                    sawOrigin.set(!ex.requestHeaders.getFirst("Origin").isNullOrBlank())
                    sawReferer.set(!ex.requestHeaders.getFirst("Referer").isNullOrBlank())
                    sawCookieSupport.set(cookie.contains("_TESTCOOKIESUPPORT=1"))
                    val form = parseForm(ex)
                    val expected = RouterCrypto.sha256Hex(secretPass + currentToken)
                    if (sawOrigin.get() && sawReferer.get() && sawCookieSupport.get() &&
                        form["Username"] == "admin" && form["Password"] == expected
                    ) {
                        send(
                            ex,
                            200,
                            "application/json",
                            """{"login_need_refresh":true,"sess_token":"sess_h188a_1"}""",
                            setCookie = "SID=$authedSid; Path=/; HttpOnly"
                        )
                    } else {
                        send(ex, 200, "application/json", """{"lockingTime": 0, "loginErrMsg": "User name or password is incorrect"}""")
                    }
                }
                uri.contains("_tag=devinfo_status_lua.lua") -> {
                    if (!isAuthed) {
                        send(ex, 200, "text/html", """<input name="Frm_Logintoken" value="nope"><input type="password">""")
                    } else {
                        send(
                            ex,
                            200,
                            "text/xml",
                            """
                            <ajax_response_xml_root>
                              <ParaName>ModelName</ParaName><ParaValue>H188A</ParaValue>
                              <ParaName>SerialNumber</ParaName><ParaValue>ZTEERUYM8P11391</ParaValue>
                              <ParaName>HardwareVer</ParaName><ParaValue>V2.0.2</ParaValue>
                              <ParaName>SoftwareVer</ParaName><ParaValue>V2.0.1EG1T14_TE</ParaValue>
                              <ParaName>BootVer</ParaName><ParaValue>V1.0.2</ParaValue>
                            </ajax_response_xml_root>
                            """.trimIndent()
                        )
                    }
                }
                uri.contains("_tag=dsl_interface_lua.lua") && isAuthed -> {
                    send(
                        ex,
                        200,
                        "text/xml",
                        """
                        <ajax_response_xml_root>
                          <ParaName>ModulationType</ParaName><ParaValue>VDSL2 17a</ParaValue>
                          <ParaName>DownstreamCurrRate</ParaName><ParaValue>34820</ParaValue>
                          <ParaName>DownstreamMaxRate</ParaName><ParaValue>78450</ParaValue>
                          <ParaName>UpstreamCurrRate</ParaName><ParaValue>3980</ParaValue>
                          <ParaName>DownstreamNoiseMargin</ParaName><ParaValue>164</ParaValue>
                          <ParaName>DownstreamAttenuation</ParaName><ParaValue>98</ParaValue>
                          <ParaName>DownstreamCRC</ParaName><ParaValue>12</ParaValue>
                        </ajax_response_xml_root>
                        """.trimIndent()
                    )
                }
                uri.contains("_tag=accessdev_homepage_lua.lua") && isAuthed -> {
                    send(
                        ex,
                        200,
                        "text/xml",
                        """
                        <ajax_response_xml_root>
                          <Instance>
                            <ParaName>HostName</ParaName><ParaValue>Mahmoud-Phone</ParaValue>
                            <ParaName>IPAddress</ParaName><ParaValue>192.168.1.12</ParaValue>
                            <ParaName>MACAddress</ParaName><ParaValue>AA:BB:CC:DD:EE:11</ParaValue>
                            <ParaName>InterfaceType</ParaName><ParaValue>WLAN 5G</ParaValue>
                            <ParaName>Active</ParaName><ParaValue>1</ParaValue>
                          </Instance>
                        </ajax_response_xml_root>
                        """.trimIndent()
                    )
                }
                else -> send(ex, 200, "text/html", """<html><body>Purple WE Portal Login Page</body></html>""")
            }
        }

        try {
            val baseUrl = "http://127.0.0.1:${server.address.port}"
            val jar = RouterCookieJar()
            val result = ZteLuaDriver().loginAndFetch(
                client = makeClient(jar),
                cookieJar = jar,
                baseUrl = baseUrl,
                credentials = RouterCredentials(host = "127.0.0.1", username = "admin", password = secretPass),
                onLog = { _, _, _ -> }
            )

            assertTrue("Expected Success but got $result", result is RouterOpResult.Success)
            val data = (result as RouterOpResult.Success).value
            assertTrue(sawOrigin.get())
            assertTrue(sawReferer.get())
            assertTrue(sawCookieSupport.get())
            assertEquals("H188A", data.deviceInfo.deviceType)
            assertEquals("ZTEERUYM8P11391", data.deviceInfo.serialNumber)
            assertEquals("V2.0.2", data.deviceInfo.hardwareVersion)
            assertEquals("V2.0.1EG1T14_TE", data.deviceInfo.softwareVersion)
            assertEquals("V1.0.2", data.deviceInfo.bootVersion)
            assertEquals(LineTechnology.VDSL2_17A, data.dslStats.technology)
            assertEquals(34820, data.dslStats.downstreamRateKbps)
            assertEquals(16.4, data.dslStats.downstreamSnrDb, 0.01)
            assertEquals(1, data.devices.size)
            assertEquals("Mahmoud-Phone", data.devices.first().hostName)
        } finally {
            server.stop(0)
        }
    }

    @Test
    fun zteH188a_exactWeRealLogFlow_logintokenLuaAndPostRoot_succeeds() {
        val secretPass = "WeRealPass2026"
        val tokenSeq = AtomicInteger(86711537)
        var currentToken = ""
        val sessToken = "187354"
        val authedSid = "SID_REAL_H188A"
        val loginEntryGetCount = AtomicInteger(0)

        val server = startServer { ex ->
            val uri = ex.requestURI.toString()
            val cookie = ex.requestHeaders.getFirst("Cookie").orEmpty()
            val isAuthed = cookie.contains("SID=$authedSid")

            when {
                uri.contains("_type=loginData") -> {
                    loginEntryGetCount.incrementAndGet()
                    send(ex, 404, "text/plain", "Not Found")
                }
                uri.contains("/function_module/login_module/login_page/logintoken_lua.lua") -> {
                    currentToken = tokenSeq.incrementAndGet().toString()
                    send(ex, 200, "text/xml", "<ajax_response_xml_root>$currentToken</ajax_response_xml_root>")
                }
                ex.requestMethod == "POST" && uri == "/" -> {
                    val form = parseForm(ex)
                    val expected = RouterCrypto.sha256Hex(secretPass + currentToken)
                    if (form["Frm_Username"] == "admin" &&
                        form["Frm_Password"] == expected &&
                        form["Frm_Logintoken"] == currentToken &&
                        form["_sessionTOKEN"] == sessToken
                    ) {
                        send(
                            ex,
                            200,
                            "text/html",
                            """<html><body><div>Last login IP address: 192.168.1.12</div><div>Click this button to quickly configure the gateway.</div></body></html>""",
                            setCookie = "SID=$authedSid; Path=/; HttpOnly"
                        )
                    } else {
                        send(ex, 200, "text/html", "<html><body><input id='Frm_Username'><input id='Frm_Password'>login</body></html>")
                    }
                }
                uri.contains("status_devinfo_t.lua") && isAuthed -> {
                    send(
                        ex,
                        200,
                        "text/html",
                        """
                        <table>
                          <tr><td>Device Type</td><td>H188A</td></tr>
                          <tr><td>Device Serial No.</td><td>ZTEERUYM8P11391</td></tr>
                          <tr><td>Hardware Version</td><td>V2.0.2</td></tr>
                          <tr><td>Software Version</td><td>V2.0.1EG1T14_TE</td></tr>
                          <tr><td>Boot Version</td><td>V1.0.2</td></tr>
                        </table>
                        """.trimIndent()
                    )
                }
                else -> send(
                    ex,
                    200,
                    "text/html",
                    """
                    <!DOCTYPE HTML PUBLIC "-//W3C//DTD HTML 4.01 Transitional//EN">
                    <html><head><script>
                      var _sessionTmpToken = "\x31\x38\x37\x33\x35\x34";
                      PostData += "&_sessionTOKEN=" + _sessionTmpToken;}var procData = true;if (PostDataTmp.indexOf('x') >= 0) {}
                    </script></head><body>
                      <form><input id="Frm_Username" name="Frm_Username"><input id="Frm_Password" type="password" name="Frm_Password"></form>
                    </body></html>
                    """.trimIndent()
                )
            }
        }

        try {
            val baseUrl = "http://127.0.0.1:${server.address.port}"
            val jar = RouterCookieJar()
            val result = ZteLuaDriver().loginAndFetch(
                client = makeClient(jar),
                cookieJar = jar,
                baseUrl = baseUrl,
                credentials = RouterCredentials(host = "127.0.0.1", username = "admin", password = secretPass),
                onLog = { _, _, _ -> }
            )

            assertTrue("Expected native ZTE-LUA success on real H188A log flow, got $result", result is RouterOpResult.Success)
            val data = (result as RouterOpResult.Success).value
            assertEquals("H188A", data.deviceInfo.deviceType)
            assertEquals("V2.0.1EG1T14_TE", data.deviceInfo.softwareVersion)
            assertEquals("ZTEERUYM8P11391", data.deviceInfo.serialNumber)
        } finally {
            server.stop(0)
        }
    }

    @Test
    fun extractZteLoginToken_doesNotMatchJsSessionConcatenation() {
        val js = """PostData += "&_sessionTOKEN=" + _sessionTmpToken;}var procData = true;if (PostDataTmp.indexOf('foo') >= 0){}"""
        assertEquals(null, com.example.network.RouterHtmlParsers.extractZteLoginToken(js))
    }

    @Test
    fun zteH188a_requiresInitialAndRotatedSessToken_succeeds() {
        val secretPass = "ExactWePass!2026"
        val tokenSeq = AtomicInteger(9000)
        var currentLoginToken = ""
        var currentSessToken = "SESS_INIT_111"
        val sawInitialEntryGet = AtomicBoolean(false)
        val authedSid = "SID_SESS_OK_77"

        val server = startServer { ex ->
            val uri = ex.requestURI.toString()
            val cookie = ex.requestHeaders.getFirst("Cookie").orEmpty()
            val isAuthed = cookie.contains("SID=$authedSid")

            when {
                ex.requestMethod == "GET" && uri.contains("_tag=login_entry") -> {
                    sawInitialEntryGet.set(true)
                    send(ex, 200, "application/json", """{"sess_token":"$currentSessToken","lockingTime":0}""")
                }
                uri.contains("_tag=login_token") -> {
                    currentLoginToken = tokenSeq.incrementAndGet().toString()
                    send(ex, 200, "text/xml", "<ajax_response_xml_root>$currentLoginToken</ajax_response_xml_root>")
                }
                ex.requestMethod == "POST" && uri.contains("_tag=login_entry") -> {
                    val form = parseForm(ex)
                    val expectedPass = RouterCrypto.sha256Hex(secretPass + currentLoginToken)
                    if (sawInitialEntryGet.get() &&
                        form["_sessionTOKEN"] == currentSessToken &&
                        form["Username"] == "admin" &&
                        form["Password"] == expectedPass
                    ) {
                        send(
                            ex,
                            200,
                            "application/json",
                            """{"login_need_refresh":true,"sess_token":"SESS_AUTHED"}""",
                            setCookie = "SID=$authedSid; Path=/; HttpOnly"
                        )
                    } else {
                        currentSessToken = "SESS_ROTATED_${tokenSeq.incrementAndGet()}"
                        send(
                            ex,
                            200,
                            "application/json",
                            """{"lockingTime":0,"sess_token":"$currentSessToken","loginErrMsg":"User name or password is incorrect"}"""
                        )
                    }
                }
                uri.contains("devinfo_status_lua.lua") && isAuthed -> {
                    send(
                        ex,
                        200,
                        "text/xml",
                        """
                        <ajax_response_xml_root>
                          <ParaName>ModelName</ParaName><ParaValue>H188A</ParaValue>
                          <ParaName>SoftwareVer</ParaName><ParaValue>V2.0.1EG1T14_TE</ParaValue>
                        </ajax_response_xml_root>
                        """.trimIndent()
                    )
                }
                else -> send(
                    ex,
                    200,
                    "text/html",
                    "<html><body><!-- Frm_Username decoy in template -->Login</body></html>"
                )
            }
        }

        try {
            val baseUrl = "http://127.0.0.1:${server.address.port}"
            val jar = RouterCookieJar()
            val result = ZteLuaDriver().loginAndFetch(
                client = makeClient(jar),
                cookieJar = jar,
                baseUrl = baseUrl,
                credentials = RouterCredentials(host = "127.0.0.1", username = "admin", password = secretPass),
                onLog = { _, _, _ -> }
            )

            assertTrue("Expected initial GET login_entry to be called", sawInitialEntryGet.get())
            assertTrue("Expected Success with rotated sess_token, got $result", result is RouterOpResult.Success)
            val data = (result as RouterOpResult.Success).value
            assertEquals("H188A", data.deviceInfo.deviceType)
            assertEquals("V2.0.1EG1T14_TE", data.deviceInfo.softwareVersion)
        } finally {
            server.stop(0)
        }
    }

    @Test
    fun zteH188a_doubleSha256_withoutZteTextInLanding_succeeds() {
        val secretPass = "DoubleHashPass99"
        val tokenSeq = AtomicInteger(5000)
        var currentToken = ""
        val authedSid = "SID_DOUBLE_SHA_77"

        val server = startServer { ex ->
            val uri = ex.requestURI.toString()
            val cookie = ex.requestHeaders.getFirst("Cookie").orEmpty()
            val isAuthed = cookie.contains("SID=$authedSid")

            when {
                uri.contains("_tag=login_token") -> {
                    currentToken = tokenSeq.incrementAndGet().toString()
                    send(ex, 200, "text/xml", "<ajax_response_xml_root>$currentToken</ajax_response_xml_root>")
                }
                ex.requestMethod == "POST" && uri.contains("_tag=login_entry") -> {
                    val form = parseForm(ex)
                    val inner = RouterCrypto.sha256Hex(secretPass)
                    val expectedDouble = RouterCrypto.sha256Hex(inner + currentToken)
                    if (form["Password"] == expectedDouble) {
                        send(
                            ex,
                            200,
                            "application/json",
                            """{"login_need_refresh": true}""",
                            setCookie = "SID=$authedSid; Path=/"
                        )
                    } else {
                        send(ex, 200, "application/json", """{"lockingTime": 0, "loginErrMsg": "User name or password is incorrect"}""")
                    }
                }
                uri.contains("status_devinfo_t.lua") && isAuthed -> {
                    send(
                        ex,
                        200,
                        "text/html",
                        """
                        <table>
                          <tr><td>Device Type</td><td>H188A</td></tr>
                          <tr><td>Software Version</td><td>V2.0.1EG1T14_TE</td></tr>
                        </table>
                        """.trimIndent()
                    )
                }
                else -> send(ex, 200, "text/html", "<html><body>Welcome Portal</body></html>")
            }
        }

        try {
            val baseUrl = "http://127.0.0.1:${server.address.port}"
            val jar = RouterCookieJar()
            val result = ZteLuaDriver().loginAndFetch(
                client = makeClient(jar),
                cookieJar = jar,
                baseUrl = baseUrl,
                credentials = RouterCredentials(host = "127.0.0.1", username = "admin", password = secretPass),
                onLog = { _, _, _ -> }
            )

            assertTrue("Expected Success on double SHA256, got $result", result is RouterOpResult.Success)
            val data = (result as RouterOpResult.Success).value
            assertEquals("H188A", data.deviceInfo.deviceType)
            assertEquals("V2.0.1EG1T14_TE", data.deviceInfo.softwareVersion)
        } finally {
            server.stop(0)
        }
    }

    @Test
    fun zteLegacyGch_frmFieldsAndCheckToken_succeeds() {
        val authedCookie = "GCH_SESS=OK42"
        val server = startServer { ex ->
            val uri = ex.requestURI.toString()
            val cookie = ex.requestHeaders.getFirst("Cookie").orEmpty()
            val isAuthed = cookie.contains(authedCookie)

            when {
                ex.requestMethod == "POST" && uri == "/" -> {
                    val form = parseForm(ex)
                    if (form["Frm_Username"] == "admin" &&
                        form["Frm_Password"] == "tedata123" &&
                        form["Frm_Logintoken"] == "7" &&
                        form["Frm_Loginchecktoken"] == "CHK999" &&
                        !ex.requestHeaders.getFirst("Origin").isNullOrBlank() &&
                        !ex.requestHeaders.getFirst("Referer").isNullOrBlank()
                    ) {
                        send(ex, 200, "text/html", "<script>top.location='template.gch';</script>", setCookie = "$authedCookie; Path=/")
                    } else {
                        send(ex, 200, "text/html", "login_error: incorrect password")
                    }
                }
                uri.contains("status_dev_info_t.gch") && isAuthed -> {
                    send(
                        ex,
                        200,
                        "text/html",
                        """
                        <script>
                          Transfer_meaning('ModelName','H108N');
                          Transfer_meaning('SoftwareVer','V2.5.4_TE');
                          Transfer_meaning('SerialNumber','ZTEH108N0001');
                        </script>
                        """.trimIndent()
                    )
                }
                uri.contains("status_dsl_t.gch") && isAuthed -> {
                    send(
                        ex,
                        200,
                        "text/html",
                        """
                        <table>
                          <tr><td>Modulation</td><td>ADSL2+</td></tr>
                          <tr><td>Downstream Line Rate</td><td>12000 kbps</td></tr>
                          <tr><td>Downstream SNR Margin</td><td>14.2 dB</td></tr>
                        </table>
                        """.trimIndent()
                    )
                }
                else -> send(
                    ex,
                    200,
                    "text/html",
                    """
                    <form action="login.gch" method="post">
                      <input type="text" name="Frm_Username">
                      <input type="password" name="Frm_Password">
                      <input type="hidden" name="Frm_Logintoken" value="7">
                      <input type="hidden" name="Frm_Loginchecktoken" value="CHK999">
                    </form>
                    """.trimIndent()
                )
            }
        }

        try {
            val baseUrl = "http://127.0.0.1:${server.address.port}"
            val jar = RouterCookieJar()
            val result = ZteLegacyGchDriver().loginAndFetch(
                client = makeClient(jar),
                cookieJar = jar,
                baseUrl = baseUrl,
                credentials = RouterCredentials(host = "127.0.0.1", username = "admin", password = "tedata123"),
                onLog = { _, _, _ -> }
            )

            assertTrue("Expected Success on legacy GCH, got $result", result is RouterOpResult.Success)
            val data = (result as RouterOpResult.Success).value
            assertEquals("H108N", data.deviceInfo.deviceType)
            assertEquals("V2.5.4_TE", data.deviceInfo.softwareVersion)
            assertEquals(LineTechnology.ADSL2_PLUS, data.dslStats.technology)
            assertEquals(12000, data.dslStats.downstreamRateKbps)
            assertEquals(14.2, data.dslStats.downstreamSnrDb, 0.01)
        } finally {
            server.stop(0)
        }
    }

    @Test
    fun zteLua_lockoutResponse_stopsImmediatelyWithAuthRejected() {
        val postAttempts = AtomicInteger(0)
        val server = startServer { ex ->
            val uri = ex.requestURI.toString()
            when {
                uri.contains("_tag=login_token") ->
                    send(ex, 200, "text/xml", "<ajax_response_xml_root>1234</ajax_response_xml_root>")
                ex.requestMethod == "POST" && uri.contains("_tag=login_entry") -> {
                    postAttempts.incrementAndGet()
                    send(ex, 200, "application/json", """{"lockingTime": 60, "loginErrMsg": "You have input wrong password three times."}""")
                }
                else -> send(ex, 200, "text/html", """<html><body>Login</body></html>""")
            }
        }

        try {
            val baseUrl = "http://127.0.0.1:${server.address.port}"
            val jar = RouterCookieJar()
            val result = ZteLuaDriver().loginAndFetch(
                client = makeClient(jar),
                cookieJar = jar,
                baseUrl = baseUrl,
                credentials = RouterCredentials(host = "127.0.0.1", username = "admin", password = "wrong"),
                onLog = { _, _, _ -> }
            )

            assertTrue(result is RouterOpResult.Failure)
            assertTrue("Expected authRejected=true on lockout", (result as RouterOpResult.Failure).authRejected)
            assertEquals("Must stop immediately on lockout after 1 POST", 1, postAttempts.get())
        } finally {
            server.stop(0)
        }
    }

    @Test
    fun zteLua_notFoundEndpoints_fallsBackCleanlyWithoutAuthRejected() {
        val server = startServer { ex ->
            if (ex.requestMethod == "POST") {
                send(ex, 404, "text/plain", "Not Found")
            } else {
                send(ex, 200, "text/html", "<html><body>Custom Firmware Login</body></html>")
            }
        }

        try {
            val baseUrl = "http://127.0.0.1:${server.address.port}"
            val jar = RouterCookieJar()
            val result = ZteLuaDriver().loginAndFetch(
                client = makeClient(jar),
                cookieJar = jar,
                baseUrl = baseUrl,
                credentials = RouterCredentials(host = "127.0.0.1", username = "admin", password = "any"),
                onLog = { _, _, _ -> }
            )

            assertTrue(result is RouterOpResult.Failure)
            assertFalse(
                "404 on unknown firmware must NOT set authRejected so silent JS bridge runs",
                (result as RouterOpResult.Failure).authRejected
            )
        } finally {
            server.stop(0)
        }
    }

    @Test
    fun huaweiScram_fullNonceProofAndApiFetch_succeeds() {
        val secretPass = "Dg8045Pass!"
        val saltHex = "0123456789abcdef0123456789abcdef"
        val iterations = 100
        var savedFirstNonce = ""
        var savedServerNonce = ""
        val authedCookie = "SessionID_R3=HW_OK_88"

        val server = startServer { ex ->
            val uri = ex.requestURI.toString()
            val cookie = ex.requestHeaders.getFirst("Cookie").orEmpty()
            val isAuthed = cookie.contains(authedCookie)

            when {
                uri == "/html/index.html" -> {
                    send(
                        ex,
                        200,
                        "text/html",
                        """<meta name="csrf_param" content="p1"><meta name="csrf_token" content="t1">"""
                    )
                }
                uri == "/api/system/user_login_nonce" -> {
                    val body = ex.requestBody.bufferedReader(StandardCharsets.UTF_8).readText()
                    savedFirstNonce = Regex(""""firstnonce"\s*:\s*"([^"]+)"""").find(body)?.groupValues?.get(1).orEmpty()
                    savedServerNonce = "${savedFirstNonce}SERVER999"
                    send(
                        ex,
                        200,
                        "application/json",
                        """while(1); /*{"csrf_param":"p2","csrf_token":"t2","salt":"$saltHex","iterations":$iterations,"servernonce":"$savedServerNonce","errorCategory":"ok"}*/"""
                    )
                }
                uri == "/api/system/user_login_proof" -> {
                    val body = ex.requestBody.bufferedReader(StandardCharsets.UTF_8).readText()
                    val sentProof = Regex(""""clientproof"\s*:\s*"([^"]+)"""").find(body)?.groupValues?.get(1).orEmpty()
                    val expected = RouterCrypto.computeHuaweiScramClientProof(
                        secretPass, saltHex, iterations, savedFirstNonce, savedServerNonce
                    )
                    if (sentProof == expected) {
                        send(
                            ex,
                            200,
                            "application/json",
                            """while(1); /*{"csrf_param":"p3","csrf_token":"t3","serversignature":"sigok","errorCategory":"ok"}*/""",
                            setCookie = "$authedCookie; Path=/"
                        )
                    } else {
                        send(ex, 200, "application/json", """{"errorCategory":"user_pass_err"}""")
                    }
                }
                uri == "/api/system/deviceinfo" && isAuthed -> {
                    send(
                        ex,
                        200,
                        "application/json",
                        """while(1); /*{"DeviceName":"DG8045","SerialNumber":"HW8045XYZ","HardwareVersion":"VER.B","SoftwareVersion":"V100R019C00"}*/"""
                    )
                }
                uri == "/api/ntwk/dslinfo" && isAuthed -> {
                    send(
                        ex,
                        200,
                        "application/json",
                        """while(1); /*{"ModulationType":"VDSL2 17a","DownstreamCurrRate":30720,"DownstreamMaxRate":68000,"DownstreamNoiseMargin":152}*/"""
                    )
                }
                uri == "/api/system/HostInfo" && isAuthed -> {
                    send(
                        ex,
                        200,
                        "application/json",
                        """while(1); /*[{"HostName":"Ahmed-PC","IPAddress":"192.168.1.5","MACAddress":"11:22:33:44:55:66","Layer2Interface":"LAN1","Active":true}]*/"""
                    )
                }
                else -> send(ex, 404, "text/plain", "Not found")
            }
        }

        try {
            val baseUrl = "http://127.0.0.1:${server.address.port}"
            val jar = RouterCookieJar()
            val result = HuaweiScramDriver().loginAndFetch(
                client = makeClient(jar),
                cookieJar = jar,
                baseUrl = baseUrl,
                credentials = RouterCredentials(host = "127.0.0.1", username = "admin", password = secretPass),
                onLog = { _, _, _ -> }
            )

            assertTrue("Expected Success on Huawei SCRAM, got $result", result is RouterOpResult.Success)
            val data = (result as RouterOpResult.Success).value
            assertEquals("DG8045", data.deviceInfo.deviceType)
            assertEquals("HW8045XYZ", data.deviceInfo.serialNumber)
            assertEquals(RouterProtocol.HUAWEI_SCRAM, data.deviceInfo.activeProtocol)
            assertEquals(30720, data.dslStats.downstreamRateKbps)
            assertEquals(15.2, data.dslStats.downstreamSnrDb, 0.01)
            assertEquals(1, data.devices.size)
            assertEquals("Ahmed-PC", data.devices.first().hostName)
        } finally {
            server.stop(0)
        }
    }
}

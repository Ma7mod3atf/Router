package com.example.network

import com.example.domain.model.ConnectedDevice
import com.example.domain.model.ConnectionInterface
import com.example.domain.model.DeviceInfo
import com.example.domain.model.DslStats
import com.example.domain.model.LineTechnology
import com.example.domain.model.RouterProtocol
import com.example.domain.model.WifiBandConfig
import org.json.JSONArray
import org.json.JSONObject
import java.util.regex.Pattern

/**
 * Pure JVM multi-format parser supporting ZTE XML/Lua (.lua / getpage.lua), ZTE Legacy (.gch),
 * Huawei JSON/XML APIs, TP-Link/D-Link HTML tables, and generic router status pages.
 */
object RouterHtmlParsers {

    /**
     * Extracts ZTE login token from HTML, JS, or XML responses (H188A V2.0.1EG1T14_TE, H168N, H108N).
     */
    fun extractZteLoginToken(body: String): String? {
        val patterns = listOf(
            """<ajax_response_xml_root>\s*([^<\s]+)\s*</ajax_response_xml_root>""",
            """name=["']?Frm_Logintoken["']?[^>]*value=["']([^"']+)["']""",
            """value=["']([^"']+)["'][^>]*name=["']?Frm_Logintoken["']?""",
            """getObj\(["']Frm_Logintoken["']\)\.value\s*=\s*["']([^"']+)["']""",
            """_sessionTOKEN\s*[:=]\s*["']([^"']+)["']""",
            """var\s+_sessionTmpToken\s*=\s*["']([^"']+)["']""",
            """login_?token["']?\s*[:=]\s*["']?([A-Za-z0-9_=\-]+)["']?""",
            """id=["']Frm_Logintoken["'][^>]*value=["']([^"']+)["']""",
            """<ajax_response_xml_root[^>]*>\s*([^<\s]+)\s*</ajax_response_xml_root>"""
        )
        for (regex in patterns) {
            val match = Pattern.compile(regex, Pattern.CASE_INSENSITIVE).matcher(body)
            if (match.find()) {
                val value = match.group(1)?.trim()
                if (!value.isNullOrBlank()) return value
            }
        }
        return null
    }

    /**
     * Extracts ZTE CSRF session token (`_sessionTmpToken` / `_sessionTOKEN`) from authenticated HTML/JS pages.
     */
    fun extractZteSessionToken(body: String): String? {
        val patterns = listOf(
            """var\s+_sessionTmpToken\s*=\s*["']([^"']+)["']""",
            """_sessionTmpToken\s*=\s*["']([^"']+)["']""",
            """_sessionTOKEN["']?\s*[:=]\s*["']([^"']+)["']""",
            """name=["']_sessionTOKEN["'][^>]*value=["']([^"']+)["']"""
        )
        for (regex in patterns) {
            val match = Pattern.compile(regex, Pattern.CASE_INSENSITIVE).matcher(body)
            if (match.find()) {
                val raw = match.group(1)?.trim()
                if (!raw.isNullOrBlank()) {
                    // Decode JS hex escapes like \x31\x32 if present
                    return decodeJsHexEscapes(raw)
                }
            }
        }
        return null
    }

    fun decodeJsHexEscapes(input: String): String {
        val matcher = Pattern.compile("""\\x([0-9a-fA-F]{2})""").matcher(input)
        val sb = StringBuffer()
        while (matcher.find()) {
            val code = matcher.group(1)?.toInt(16) ?: continue
            matcher.appendReplacement(sb, java.util.regex.Matcher.quoteReplacement(code.toChar().toString()))
        }
        matcher.appendTail(sb)
        return sb.toString()
    }

    /**
     * Extracts Huawei CSRF meta tags (`csrf_param` and `csrf_token`).
     */
    fun extractHuaweiCsrf(html: String): Pair<String, String>? {
        val paramMatch = Pattern.compile(
            """<meta[^>]*name=["']csrf_param["'][^>]*content=["']([^"']+)["']""",
            Pattern.CASE_INSENSITIVE
        ).matcher(html)
        val tokenMatch = Pattern.compile(
            """<meta[^>]*name=["']csrf_token["'][^>]*content=["']([^"']+)["']""",
            Pattern.CASE_INSENSITIVE
        ).matcher(html)

        val param = if (paramMatch.find()) paramMatch.group(1) else null
        val token = if (tokenMatch.find()) tokenMatch.group(1) else null
        if (!param.isNullOrBlank() && !token.isNullOrBlank()) return param to token

        // Alternate attribute ordering
        val paramAlt = Pattern.compile(
            """content=["']([^"']+)["'][^>]*name=["']csrf_param["']""",
            Pattern.CASE_INSENSITIVE
        ).matcher(html)
        val tokenAlt = Pattern.compile(
            """content=["']([^"']+)["'][^>]*name=["']csrf_token["']""",
            Pattern.CASE_INSENSITIVE
        ).matcher(html)
        val p2 = if (paramAlt.find()) paramAlt.group(1) else null
        val t2 = if (tokenAlt.find()) tokenAlt.group(1) else null
        return if (!p2.isNullOrBlank() && !t2.isNullOrBlank()) p2 to t2 else null
    }

    /**
     * Extracts key/value pairs from ZTE XML `<ParaName>..</ParaName><ParaValue>..</ParaValue>` responses.
     */
    fun parseZteXmlParaMap(xml: String): Map<String, String> {
        val map = linkedMapOf<String, String>()
        val matcher = Pattern.compile(
            """<ParaName>\s*([^<]+?)\s*</ParaName>\s*<ParaValue>\s*([^<]*?)\s*</ParaValue>""",
            Pattern.CASE_INSENSITIVE or Pattern.DOTALL
        ).matcher(xml)
        while (matcher.find()) {
            val k = matcher.group(1)?.trim() ?: continue
            val v = matcher.group(2)?.trim() ?: ""
            if (k.isNotEmpty() && !map.containsKey(k)) {
                map[k] = v
            }
        }
        return map
    }

    /**
     * Extracts values from ZTE legacy `.gch` JS calls like `Transfer_meaning('ModelName','H108N');`.
     */
    fun parseZteTransferMeaning(html: String): Map<String, String> {
        val map = linkedMapOf<String, String>()
        val matcher = Pattern.compile(
            """Transfer_meaning\(\s*['"]([^'"]+)['"]\s*,\s*['"]([^'"]*)['"]\s*\)""",
            Pattern.CASE_INSENSITIVE
        ).matcher(html)
        while (matcher.find()) {
            val k = matcher.group(1)?.trim() ?: continue
            val v = matcher.group(2)?.trim() ?: ""
            map[k] = decodeJsHexEscapes(v)
        }
        return map
    }

    /**
     * Extracts key/value pairs from generic HTML `<tr><td>Label</td><td>Value</td></tr>` tables
     * (works across ZTE H188A Device Information, D-Link, TP-Link, and older routers).
     */
    fun parseHtmlTableRows(html: String): Map<String, String> {
        val map = linkedMapOf<String, String>()
        val matcher = Pattern.compile(
            """<t[hd][^>]*>(.*?)</t[hd]>\s*<td[^>]*>(.*?)</td>""",
            Pattern.CASE_INSENSITIVE or Pattern.DOTALL
        ).matcher(html)
        while (matcher.find()) {
            val k = stripHtmlTags(matcher.group(1) ?: "").trim().trimEnd(':')
            val v = stripHtmlTags(matcher.group(2) ?: "").trim()
            if (k.length in 2..64 && v.isNotEmpty() && !map.containsKey(k)) {
                map[k] = v
            }
        }
        return map
    }

    fun stripHtmlTags(raw: String): String {
        return raw
            .replace(Regex("""<script[\s\S]*?</script>""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""<style[\s\S]*?</style>""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""<[^>]+>"""), " ")
            .replace("&nbsp;", " ")
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace(Regex("""\s+"""), " ")
            .trim()
    }

    fun parseDeviceInfoFromMap(
        map: Map<String, String>,
        gatewayIp: String,
        protocol: RouterProtocol,
        manufacturerHint: String = "غير معروف"
    ): DeviceInfo {
        fun find(vararg keys: String): String? {
            for (k in keys) {
                map.entries.firstOrNull { it.key.equals(k, ignoreCase = true) }?.value
                    ?.takeIf { it.isNotBlank() && it != "null" }?.let { return it }
            }
            for (k in keys) {
                map.entries.firstOrNull { it.key.contains(k, ignoreCase = true) }?.value
                    ?.takeIf { it.isNotBlank() && it != "null" }?.let { return it }
            }
            return null
        }

        val model = find("ModelName", "Device Type", "DeviceName", "ProductName", "Model", "devtype") ?: "Router"
        val manufacturer = find("ManuFacturer", "Manufacturer", "Vendor", "OUI") ?: when {
            model.contains("H188", true) || model.contains("H168", true) || model.contains("H108", true) || model.contains("F6", true) -> "ZTE"
            model.contains("DG80", true) || model.contains("HG", true) || model.contains("DN82", true) -> "Huawei"
            model.contains("VN020", true) || model.contains("TD-", true) || model.contains("Archer", true) -> "TP-Link"
            model.contains("DSL-", true) -> "D-Link"
            else -> manufacturerHint
        }

        return DeviceInfo(
            deviceType = model,
            manufacturer = manufacturer,
            serialNumber = find("SerialNumber", "Device Serial No.", "SerialNo", "SN") ?: "—",
            hardwareVersion = find("HardwareVer", "Hardware Version", "HardwareVersion", "HWVer") ?: "—",
            softwareVersion = find("SoftwareVer", "Software Version", "SoftwareVersion", "FirmwareVersion", "SWVer") ?: "—",
            bootVersion = find("BootVer", "Boot Version", "BootVersion") ?: "—",
            uptimeText = find("UpTime", "Device UpTime", "Uptime") ?: "—",
            wanIp = find("ExternalIPAddress", "WANIP", "IPAddress", "WanIp") ?: "—",
            macAddress = find("MACAddress", "MacAddr", "BSSID", "DeviceMAC") ?: "—",
            dnsPrimary = find("DNSServers", "PrimaryDNS", "DNS1") ?: "—",
            dnsSecondary = find("SecondaryDNS", "DNS2") ?: "—",
            gatewayIp = gatewayIp,
            activeProtocol = protocol
        )
    }

    fun parseDslStatsFromMap(map: Map<String, String>): DslStats {
        fun find(vararg keys: String): String? {
            for (k in keys) {
                map.entries.firstOrNull { it.key.equals(k, ignoreCase = true) }?.value
                    ?.takeIf { it.isNotBlank() && it != "null" }?.let { return it }
            }
            for (k in keys) {
                map.entries.firstOrNull { it.key.contains(k, ignoreCase = true) }?.value
                    ?.takeIf { it.isNotBlank() && it != "null" }?.let { return it }
            }
            return null
        }

        fun parseKbps(raw: String?): Int {
            if (raw.isNullOrBlank()) return 0
            val num = Regex("""[\d.]+""").find(raw)?.value?.toDoubleOrNull() ?: return 0
            return when {
                raw.contains("mbps", ignoreCase = true) -> (num * 1000).toInt()
                raw.contains("bps", ignoreCase = true) && !raw.contains("kbps", true) && num > 100000 -> (num / 1000).toInt()
                else -> num.toInt()
            }
        }

        fun parseDb(raw: String?, divideByTenIfLarge: Boolean = false): Double {
            if (raw.isNullOrBlank()) return 0.0
            val num = Regex("""-?[\d.]+""").find(raw)?.value?.toDoubleOrNull() ?: return 0.0
            return if (divideByTenIfLarge && !raw.contains(".") && kotlin.math.abs(num) > 85.0) {
                num / 10.0
            } else {
                num
            }
        }

        fun parseInt(raw: String?): Int =
            raw?.let { Regex("""\d+""").find(it)?.value?.toIntOrNull() } ?: 0

        val modStr = find("ModulationType", "Modulation", "DSLMode", "StandardUsed", "LineType") ?: ""
        val tech = detectTechnology(modStr)

        return DslStats(
            status = find("Status", "LinkStatus", "LineStatus", "DslStatus") ?: "Showtime",
            technology = tech,
            annexType = find("AnnexType", "Annex", "AnnexMode") ?: "Annex A",
            downstreamRateKbps = parseKbps(find("DownstreamCurrRate", "DownstreamRate", "Downstream Line Rate", "DataPathDownstreamRate", "CurrDownRate")),
            upstreamRateKbps = parseKbps(find("UpstreamCurrRate", "UpstreamRate", "Upstream Line Rate", "DataPathUpstreamRate", "CurrUpRate")),
            downstreamMaxRateKbps = parseKbps(find("DownstreamMaxRate", "MaxDownstreamRate", "Downstream Max Rate", "AttainableDownRate")),
            upstreamMaxRateKbps = parseKbps(find("UpstreamMaxRate", "MaxUpstreamRate", "Upstream Max Rate", "AttainableUpRate")),
            downstreamSnrDb = parseDb(find("DownstreamNoiseMargin", "DownstreamSNR", "Downstream SNR Margin", "SNRDownstream", "DownSNR"), divideByTenIfLarge = true),
            upstreamSnrDb = parseDb(find("UpstreamNoiseMargin", "UpstreamSNR", "Upstream SNR Margin", "SNRUpstream", "UpSNR"), divideByTenIfLarge = true),
            downstreamAttenuationDb = parseDb(find("DownstreamAttenuation", "Downstream Attenuation", "AttenuationDownstream", "DownAtten"), divideByTenIfLarge = true),
            upstreamAttenuationDb = parseDb(find("UpstreamAttenuation", "Upstream Attenuation", "AttenuationUpstream", "UpAtten"), divideByTenIfLarge = true),
            downstreamPowerDbm = parseDb(find("DownstreamPower", "Downstream Output Power", "PowerDownstream", "DownPower"), divideByTenIfLarge = true),
            upstreamPowerDbm = parseDb(find("UpstreamPower", "Upstream Output Power", "PowerUpstream", "UpPower"), divideByTenIfLarge = true),
            crcErrorsDown = parseInt(find("DownstreamCRC", "CRCErrorsDown", "Downstream CRC", "ATUC_CRC", "DownCrc")),
            crcErrorsUp = parseInt(find("UpstreamCRC", "CRCErrorsUp", "Upstream CRC", "ATUR_CRC", "UpCrc")),
            fecErrorsDown = parseInt(find("DownstreamFEC", "FECErrorsDown", "Downstream FEC")),
            hecErrorsDown = parseInt(find("DownstreamHEC", "HECErrorsDown", "Downstream HEC")),
            lineUptime = find("ShowtimeStart", "LineUptime", "DSLUptime", "Showtime") ?: "—"
        )
    }

    fun detectTechnology(raw: String): LineTechnology {
        val s = raw.lowercase()
        return when {
            s.contains("35b") -> LineTechnology.VDSL2_35B
            s.contains("17a") -> LineTechnology.VDSL2_17A
            s.contains("8b") -> LineTechnology.VDSL2_8B
            s.contains("vdsl") -> LineTechnology.VDSL2_17A
            s.contains("adsl2+") || s.contains("adsl2plus") || s.contains("g.992.5") -> LineTechnology.ADSL2_PLUS
            s.contains("adsl") || s.contains("g.dmt") || s.contains("g.992") -> LineTechnology.ADSL_CLASSIC
            s.contains("gpon") || s.contains("fiber") || s.contains("pon") -> LineTechnology.FIBER_GPON
            else -> LineTechnology.UNKNOWN
        }
    }

    fun parseHuaweiJsonObject(jsonText: String): JSONObject? {
        val cleaned = jsonText
            .removePrefix("while(1); /*")
            .removeSuffix("*/")
            .trim()
        return try {
            JSONObject(cleaned)
        } catch (_: Throwable) {
            null
        }
    }

    fun parseHuaweiJsonArray(jsonText: String): JSONArray? {
        val cleaned = jsonText
            .removePrefix("while(1); /*")
            .removeSuffix("*/")
            .trim()
        return try {
            JSONArray(cleaned)
        } catch (_: Throwable) {
            null
        }
    }

    fun parseHuaweiHostList(jsonText: String): List<ConnectedDevice> {
        val arr = parseHuaweiJsonArray(jsonText) ?: return emptyList()
        val list = mutableListOf<ConnectedDevice>()
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val mac = obj.optString("MACAddress", obj.optString("mac", "")).uppercase()
            val ip = obj.optString("IPAddress", obj.optString("ip", ""))
            if (mac.isBlank() && ip.isBlank()) continue
            val layer = obj.optString("Layer2Interface", obj.optString("InterfaceType", "")).lowercase()
            val iface = when {
                layer.contains("5g") || layer.contains("wlan2") || layer.contains("ssid5") || layer.contains("11ac") -> ConnectionInterface.WIFI_5
                layer.contains("wlan") || layer.contains("ssid") || layer.contains("wifi") || layer.contains("2.4") -> ConnectionInterface.WIFI_24
                layer.contains("lan") || layer.contains("eth") -> ConnectionInterface.LAN
                else -> ConnectionInterface.UNKNOWN
            }
            val hostName = obj.optString("HostName", obj.optString("DeviceName", "")).ifBlank { "Device-$i" }
            val active = obj.optBoolean("Active", obj.optInt("Active", 1) != 0)
            list.add(
                ConnectedDevice(
                    id = mac.ifBlank { ip },
                    hostName = hostName,
                    ipAddress = ip.ifBlank { "—" },
                    macAddress = mac.ifBlank { "—" },
                    connectionInterface = iface,
                    isActive = active,
                    leaseTimeRemaining = obj.optString("LeaseTime", "—")
                )
            )
        }
        return list
    }

    fun parseZteAccessDevicesXml(xml: String): List<ConnectedDevice> {
        val list = mutableListOf<ConnectedDevice>()
        val instances = xml.split(Regex("""<Instance>""", RegexOption.IGNORE_CASE)).drop(1)
        for ((idx, inst) in instances.withIndex()) {
            val map = parseZteXmlParaMap(inst)
            val mac = map["MACAddress"] ?: map["MacAddr"] ?: ""
            val ip = map["IPAddress"] ?: map["IpAddr"] ?: ""
            if (mac.isBlank() && ip.isBlank()) continue
            val alias = map["HostName"] ?: map["AliasName"] ?: map["DeviceName"] ?: "Device-${idx + 1}"
            val port = (map["InterfaceType"] ?: map["Layer2Interface"] ?: map["SSID"] ?: "").lowercase()
            val iface = when {
                port.contains("5g") || port.contains("ssid5") || port.contains("wlan5") -> ConnectionInterface.WIFI_5
                port.contains("wifi") || port.contains("wlan") || port.contains("ssid") || port.contains("802.11") -> ConnectionInterface.WIFI_24
                port.contains("lan") || port.contains("eth") -> ConnectionInterface.LAN
                else -> ConnectionInterface.UNKNOWN
            }
            val activeStr = map["Active"] ?: "1"
            list.add(
                ConnectedDevice(
                    id = mac.uppercase().ifBlank { ip },
                    hostName = alias,
                    ipAddress = ip.ifBlank { "—" },
                    macAddress = mac.uppercase().ifBlank { "—" },
                    connectionInterface = iface,
                    isActive = activeStr != "0" && !activeStr.equals("false", true)
                )
            )
        }
        return list
    }

    /**
     * Checks if a router response looks like a failed login page / error code.
     */
    fun isLoginFailureMessage(body: String): Boolean {
        val low = body.lowercase()
        return low.contains("login_error") ||
            low.contains("password is wrong") ||
            low.contains("incorrect password") ||
            low.contains("wrong password") ||
            low.contains("user name or password is incorrect") ||
            low.contains("loginerr") ||
            low.contains("err_user_or_pwd") ||
            low.contains("account locked") ||
            low.contains("is locked") ||
            low.contains("locked out") ||
            low.contains("three times")
    }

    fun fingerprintProtocol(html: String, headersSummary: String = ""): RouterProtocol? {
        val s = (html + " " + headersSummary).lowercase()
        return when {
            s.contains("logintoken_lua") || s.contains("common_page/") || s.contains("_type=logindata") ||
                s.contains("h188a") || s.contains("h288a") || s.contains("h196a") || s.contains("h1600") ->
                RouterProtocol.ZTE_LUA_V2
            s.contains("transfer_meaning") || s.contains("getpage.gch") || s.contains("login.gch") ||
                s.contains("h108n") ->
                RouterProtocol.ZTE_LEGACY_GCH
            s.contains("csrf_param") && (s.contains("huawei") || s.contains("dg8045") || s.contains("hg630") || s.contains("dn8245")) ->
                RouterProtocol.HUAWEI_SCRAM
            s.contains("csrf_param") ->
                RouterProtocol.HUAWEI_SCRAM
            s.contains("hg531") || s.contains("hg532") || s.contains("index/login.cgi") ->
                RouterProtocol.HUAWEI_LEGACY
            s.contains("tp-link") || s.contains("tplink") || s.contains("d-link") || s.contains("dlink") ||
                s.contains("vn020") || s.contains("dsl-2750") ->
                RouterProtocol.TPLINK_DLINK
            s.contains("frm_logintoken") ->
                RouterProtocol.ZTE_LUA_V2
            else -> null
        }
    }

    fun defaultWifiPlaceholder(): List<WifiBandConfig> = listOf(
        WifiBandConfig(
            bandLabel = "2.4 GHz",
            is5Ghz = false,
            enabled = true,
            ssid = "Home-WiFi-2.4G",
            password = "",
            hidden = false,
            channel = "Auto",
            securityMode = "WPA2-PSK",
            txPowerPercent = 100
        )
    )
}

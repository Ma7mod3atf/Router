package com.example

import com.example.domain.analyzer.DslAnalyzer
import com.example.domain.model.DslStats
import com.example.domain.model.HealthLevel
import com.example.domain.model.LineTechnology
import com.example.domain.model.RouterProtocol
import com.example.network.RouterCrypto
import com.example.network.RouterHtmlParsers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RouterEngineUnitTest {

    @Test
    fun testZteSha256AndMd5() {
        // Known SHA-256 vector for "admin123456"
        val hash = RouterCrypto.sha256Hex("admin123456")
        assertEquals(64, hash.length)
        assertEquals("03ac674216f3e15c761ee1a5e255f067953623c8b388b4459e13f978d7c846f4", RouterCrypto.sha256Hex("1234"))
        assertEquals("81dc9bdb52d04dc20036dbd8313ed055", RouterCrypto.md5Hex("1234"))
    }

    @Test
    fun testHuaweiScramProofDeterministicHex() {
        val proof1 = RouterCrypto.computeHuaweiScramClientProof(
            password = "MySecretPassword",
            saltHex = "0123456789abcdef0123456789abcdef",
            iterations = 100,
            firstNonce = "aaaabbbbccccdddd",
            serverNonce = "aaaabbbbccccdddd1111222233334444"
        )
        val proof2 = RouterCrypto.computeHuaweiScramClientProof(
            password = "MySecretPassword",
            saltHex = "0123456789abcdef0123456789abcdef",
            iterations = 100,
            firstNonce = "aaaabbbbccccdddd",
            serverNonce = "aaaabbbbccccdddd1111222233334444"
        )
        assertEquals(64, proof1.length)
        assertEquals(proof1, proof2)
        assertTrue(proof1.matches(Regex("[0-9a-f]{64}")))
    }

    @Test
    fun testExtractZteLoginTokenVariants() {
        assertEquals("98765432", RouterHtmlParsers.extractZteLoginToken("<ajax_response_xml_root>98765432</ajax_response_xml_root>"))
        assertEquals("tok_abc12", RouterHtmlParsers.extractZteLoginToken("""<input type="hidden" name="Frm_Logintoken" value="tok_abc12">"""))
        assertEquals("sess_99", RouterHtmlParsers.extractZteSessionToken("""var _sessionTmpToken = "sess_99";"""))
    }

    @Test
    fun testExtractHuaweiCsrfBothOrders() {
        val html1 = """<meta name="csrf_param" content="p123"><meta name="csrf_token" content="t456">"""
        val res1 = RouterHtmlParsers.extractHuaweiCsrf(html1)
        assertEquals("p123" to "t456", res1)

        val html2 = """<meta content="p789" name="csrf_param"><meta content="t000" name="csrf_token">"""
        val res2 = RouterHtmlParsers.extractHuaweiCsrf(html2)
        assertEquals("p789" to "t000", res2)
    }

    @Test
    fun testParseExactH188aScreenshotTable() {
        val html = """
            <table>
              <tr><td>Device Type</td><td>H188A</td></tr>
              <tr><td>Device Serial No.</td><td>ZTEERUYM8P11391</td></tr>
              <tr><td>Hardware Version</td><td>V2.0.2</td></tr>
              <tr><td>Software Version</td><td>V2.0.1EG1T14_TE</td></tr>
              <tr><td>Boot Version</td><td>V1.0.2</td></tr>
            </table>
        """.trimIndent()
        val map = RouterHtmlParsers.parseHtmlTableRows(html)
        val info = RouterHtmlParsers.parseDeviceInfoFromMap(map, "192.168.1.1", RouterProtocol.ZTE_LUA_V2)

        assertEquals("H188A", info.deviceType)
        assertEquals("ZTE", info.manufacturer)
        assertEquals("ZTEERUYM8P11391", info.serialNumber)
        assertEquals("V2.0.2", info.hardwareVersion)
        assertEquals("V2.0.1EG1T14_TE", info.softwareVersion)
        assertEquals("V1.0.2", info.bootVersion)
    }

    @Test
    fun testParseZteXmlDslScalingAndTechnology() {
        val xml = """
            <ParaName>ModulationType</ParaName><ParaValue>VDSL2 17a</ParaValue>
            <ParaName>DownstreamCurrRate</ParaName><ParaValue>34820</ParaValue>
            <ParaName>DownstreamMaxRate</ParaName><ParaValue>78450</ParaValue>
            <ParaName>UpstreamCurrRate</ParaName><ParaValue>3980</ParaValue>
            <ParaName>DownstreamNoiseMargin</ParaName><ParaValue>164</ParaValue>
            <ParaName>DownstreamAttenuation</ParaName><ParaValue>98</ParaValue>
            <ParaName>DownstreamCRC</ParaName><ParaValue>18</ParaValue>
        """.trimIndent()
        val map = RouterHtmlParsers.parseZteXmlParaMap(xml)
        val stats = RouterHtmlParsers.parseDslStatsFromMap(map)

        assertEquals(LineTechnology.VDSL2_17A, stats.technology)
        assertEquals(34820, stats.downstreamRateKbps)
        assertEquals(78450, stats.downstreamMaxRateKbps)
        assertEquals(16.4, stats.downstreamSnrDb, 0.01)
        assertEquals(9.8, stats.downstreamAttenuationDb, 0.01)
        assertEquals(18, stats.crcErrorsDown)
    }

    @Test
    fun testProtocolFingerprinting() {
        assertEquals(RouterProtocol.ZTE_LUA_V2, RouterHtmlParsers.fingerprintProtocol("logintoken_lua.lua H188A"))
        assertEquals(RouterProtocol.ZTE_LEGACY_GCH, RouterHtmlParsers.fingerprintProtocol("getpage.gch Transfer_meaning H108N"))
        assertEquals(RouterProtocol.HUAWEI_SCRAM, RouterHtmlParsers.fingerprintProtocol("""<meta name="csrf_param" content="x"> DG8045"""))
        assertEquals(RouterProtocol.HUAWEI_LEGACY, RouterHtmlParsers.fingerprintProtocol("/index/login.cgi HG531"))
        assertEquals(RouterProtocol.TPLINK_DLINK, RouterHtmlParsers.fingerprintProtocol("TP-Link VN020-F3"))
    }

    @Test
    fun testDslAnalyzerScoringAndTips() {
        val healthy = DslStats(
            technology = LineTechnology.VDSL2_17A,
            downstreamRateKbps = 35000,
            downstreamMaxRateKbps = 92000,
            downstreamSnrDb = 19.2,
            downstreamAttenuationDb = 8.5,
            crcErrorsDown = 10
        )
        val healthyAnalysis = DslAnalyzer.analyze(healthy)
        assertEquals(HealthLevel.EXCELLENT, healthyAnalysis.snrHealth)
        assertTrue(healthyAnalysis.stabilityScore >= 80)
        assertTrue(healthyAnalysis.estimatedDistanceMeters in 200..600)
        assertNotNull(healthyAnalysis.recommendedPackage)

        val noisy = DslStats(
            technology = LineTechnology.ADSL2_PLUS,
            downstreamRateKbps = 6500,
            downstreamMaxRateKbps = 8200,
            downstreamSnrDb = 5.4,
            downstreamAttenuationDb = 49.0,
            crcErrorsDown = 2400
        )
        val noisyAnalysis = DslAnalyzer.analyze(noisy)
        assertEquals(HealthLevel.CRITICAL, noisyAnalysis.snrHealth)
        assertTrue(noisyAnalysis.stabilityScore < 45)
        assertTrue(noisyAnalysis.tips.size >= 2)
    }
}

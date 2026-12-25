package com.example

import com.example.domain.analyzer.SlownessDoctorEngine
import com.example.domain.model.DnsTimingResult
import com.example.domain.model.EgyptianIsp
import com.example.domain.model.FixActionType
import com.example.domain.model.LatencyTargetResult
import com.example.domain.model.LineTechnology
import com.example.domain.model.NearbyWifiSummary
import com.example.network.DemoRouterData
import com.example.network.WifiChannelAnalyzer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SlownessDoctorUnitTest {

    @Test
    fun testFrequencyToChannelMapping() {
        assertEquals(1, WifiChannelAnalyzer.frequencyToChannel(2412))
        assertEquals(6, WifiChannelAnalyzer.frequencyToChannel(2437))
        assertEquals(11, WifiChannelAnalyzer.frequencyToChannel(2462))
        assertEquals(14, WifiChannelAnalyzer.frequencyToChannel(2484))
        assertEquals(36, WifiChannelAnalyzer.frequencyToChannel(5180))
        assertEquals(149, WifiChannelAnalyzer.frequencyToChannel(5745))
    }

    @Test
    fun testChannelAnalyzerPicksCleanestNonOverlappingChannel() {
        val nets = listOf(
            NearbyWifiSummary("N1", "01", 2412, 1, -55, false),
            NearbyWifiSummary("N2", "02", 2437, 6, -48, false),
            NearbyWifiSummary("N3", "03", 2437, 6, -52, false),
            NearbyWifiSummary("N4", "04", 2432, 5, -57, false),
            NearbyWifiSummary("N5", "05", 2442, 7, -59, false)
        )
        val (scores, best) = WifiChannelAnalyzer.analyze24Ghz(nets, currentChannel = 6)
        assertEquals(11, best)
        val ch6 = scores.first { it.channel == 6 }
        val ch11 = scores.first { it.channel == 11 }
        assertTrue(ch6.overlapScore > ch11.overlapScore)
        assertTrue(ch11.isRecommended)
        assertTrue(ch6.isCurrent)
    }

    @Test
    fun testDoctorPinpointsCongestedChannelAndSlowDns() {
        val preview = DemoRouterData.createH188aPreview()
        val report = SlownessDoctorEngine.diagnose(
            dashboard = preview,
            isp = EgyptianIsp.WE,
            latencyResults = listOf(
                LatencyTargetResult("gateway", "GW", "192.168.1.1", 80, 3.0, 2.5, 4.0, 0.5, 0, true),
                LatencyTargetResult("cf", "CF", "1.1.1.1", 443, 55.0, 50.0, 62.0, 3.0, 0, true)
            ),
            dnsResults = listOf(
                DnsTimingResult("Cloudflare DNS", "1.1.1.1", "1.0.0.1", 18.0, true)
            ),
            systemDnsMs = 135.0,
            downloadMbps = 30.0,
            nearbyNetworks = WifiChannelAnalyzer.demoNearbyNetworks(),
            wifiScanPerformed = true,
            steps = emptyList(),
            isDemoScan = true
        )

        assertTrue(report.issues.any { it.fixActionType == FixActionType.APPLY_WIFI_CHANNEL_24 && it.targetChannel == 11 })
        assertTrue(report.issues.any { it.fixActionType == FixActionType.APPLY_DNS_PRESET && it.targetDnsPrimary == "1.1.1.1" })
        assertTrue(report.ispComplaintText.contains("H188A"))
        assertTrue(report.ispComplaintText.contains("V2.0.1EG1T14_TE"))
    }

    @Test
    fun testDoctorDistinguishesIspRoutingFromWifi() {
        val report = SlownessDoctorEngine.diagnose(
            dashboard = null,
            isp = EgyptianIsp.VODAFONE,
            latencyResults = listOf(
                LatencyTargetResult("gateway", "GW", "192.168.1.1", 80, 2.5, 2.0, 3.1, 0.3, 0, true),
                LatencyTargetResult("cf", "CF", "1.1.1.1", 443, 185.0, 150.0, 240.0, 32.0, 25, true)
            ),
            dnsResults = listOf(DnsTimingResult("Cloudflare DNS", "1.1.1.1", "1.0.0.1", 28.0, true)),
            systemDnsMs = 30.0,
            downloadMbps = null,
            nearbyNetworks = emptyList(),
            wifiScanPerformed = false,
            steps = emptyList()
        )

        assertTrue(report.issues.any { it.id == "isp_routing_lag" })
        assertTrue(report.ispComplaintText.contains("فودافون مصر"))
        assertTrue(report.ispComplaintText.contains("Packet Loss: 25%"))
    }

    @Test
    fun testDoctorFlagsLowSnrHighCrcAndPortCap() {
        val base = DemoRouterData.createH188aPreview()
        val degraded = base.copy(
            dslStats = base.dslStats.copy(
                technology = LineTechnology.VDSL2_17A,
                downstreamRateKbps = 15000,
                downstreamMaxRateKbps = 65000,
                downstreamSnrDb = 5.2,
                crcErrorsDown = 1450
            )
        )
        val report = SlownessDoctorEngine.diagnose(
            dashboard = degraded,
            isp = EgyptianIsp.WE,
            latencyResults = listOf(
                LatencyTargetResult("gateway", "GW", "192.168.1.1", 80, 3.2, 2.8, 4.0, 0.4, 0, true),
                LatencyTargetResult("cf", "CF", "1.1.1.1", 443, 60.0, 55.0, 66.0, 2.0, 0, true)
            ),
            dnsResults = listOf(DnsTimingResult("Cloudflare DNS", "1.1.1.1", "1.0.0.1", 20.0, true)),
            systemDnsMs = 25.0,
            downloadMbps = 14.0,
            nearbyNetworks = emptyList(),
            wifiScanPerformed = false,
            steps = emptyList()
        )

        assertTrue(report.issues.any { it.id == "dsl_low_snr" })
        assertTrue(report.issues.any { it.id == "dsl_crc_errors" })
        assertTrue(report.issues.any { it.id == "dsl_port_cap" })
        assertTrue(report.overallScore < 55)
    }
}

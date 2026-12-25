package com.example.network

import com.example.domain.model.ConnectedDevice
import com.example.domain.model.ConnectionInterface
import com.example.domain.model.DeviceInfo
import com.example.domain.model.DslStats
import com.example.domain.model.LineTechnology
import com.example.domain.model.RouterDashboardData
import com.example.domain.model.RouterProtocol
import com.example.domain.model.WifiBandConfig

/**
 * Clearly-labeled preview/sandbox profile mirroring the exact attached screenshot:
 * ZTE ZXHN H188A / ZTEERUYM8P11391 / HW V2.0.2 / SW V2.0.1EG1T14_TE / Boot V1.0.2
 * Used ONLY when the user explicitly enters Preview Mode (وضع المعاينة التجريبية).
 */
object DemoRouterData {

    fun createH188aPreview(): RouterDashboardData = RouterDashboardData(
        deviceInfo = DeviceInfo(
            deviceType = "H188A",
            manufacturer = "ZTE",
            serialNumber = "ZTEERUYM8P11391",
            hardwareVersion = "V2.0.2",
            softwareVersion = "V2.0.1EG1T14_TE",
            bootVersion = "V1.0.2",
            uptimeText = "4 أيام، 11 ساعة، 28 دقيقة",
            wanIp = "197.43.112.84",
            macAddress = "48:57:02:8F:1A:3C",
            dnsPrimary = "1.1.1.1",
            dnsSecondary = "1.0.0.1",
            gatewayIp = "192.168.1.1",
            activeProtocol = RouterProtocol.ZTE_LUA_V2
        ),
        dslStats = DslStats(
            status = "Showtime",
            technology = LineTechnology.VDSL2_17A,
            annexType = "Annex A/L/M",
            downstreamRateKbps = 34820,
            upstreamRateKbps = 3980,
            downstreamMaxRateKbps = 78450,
            upstreamMaxRateKbps = 19240,
            downstreamSnrDb = 16.4,
            upstreamSnrDb = 18.2,
            downstreamAttenuationDb = 9.8,
            upstreamAttenuationDb = 5.4,
            downstreamPowerDbm = 13.6,
            upstreamPowerDbm = 6.2,
            crcErrorsDown = 18,
            crcErrorsUp = 3,
            fecErrorsDown = 412,
            hecErrorsDown = 0,
            lineUptime = "4 أيام، 11 ساعة"
        ),
        wifiBands = listOf(
            WifiBandConfig(
                bandLabel = "2.4 GHz",
                is5Ghz = false,
                enabled = true,
                ssid = "WE_Home_2.4G",
                password = "••••••••",
                hidden = false,
                channel = "6",
                securityMode = "WPA2-PSK",
                txPowerPercent = 100,
                connectedCount = 3
            ),
            WifiBandConfig(
                bandLabel = "5 GHz",
                is5Ghz = true,
                enabled = true,
                ssid = "WE_Home_5G",
                password = "••••••••",
                hidden = false,
                channel = "36",
                securityMode = "WPA2-PSK",
                txPowerPercent = 100,
                connectedCount = 2
            )
        ),
        devices = listOf(
            ConnectedDevice(
                id = "AA:BB:CC:11:22:01",
                hostName = "Redmi-Note-13",
                customAlias = "موبايل محمود",
                ipAddress = "192.168.1.12",
                macAddress = "AA:BB:CC:11:22:01",
                connectionInterface = ConnectionInterface.WIFI_5,
                isActive = true,
                leaseTimeRemaining = "22h 15m"
            ),
            ConnectedDevice(
                id = "AA:BB:CC:11:22:02",
                hostName = "Samsung-SmartTV",
                customAlias = "شاشة الصالة",
                ipAddress = "192.168.1.18",
                macAddress = "AA:BB:CC:11:22:02",
                connectionInterface = ConnectionInterface.WIFI_5,
                isActive = true,
                leaseTimeRemaining = "19h 40m"
            ),
            ConnectedDevice(
                id = "AA:BB:CC:11:22:03",
                hostName = "DESKTOP-OFFICE",
                customAlias = "كمبيوتر المكتب",
                ipAddress = "192.168.1.25",
                macAddress = "AA:BB:CC:11:22:03",
                connectionInterface = ConnectionInterface.LAN,
                isActive = true,
                leaseTimeRemaining = "23h 50m"
            ),
            ConnectedDevice(
                id = "AA:BB:CC:11:22:04",
                hostName = "iPhone-14",
                ipAddress = "192.168.1.33",
                macAddress = "AA:BB:CC:11:22:04",
                connectionInterface = ConnectionInterface.WIFI_24,
                isActive = true,
                leaseTimeRemaining = "14h 08m"
            ),
            ConnectedDevice(
                id = "AA:BB:CC:11:22:05",
                hostName = "ESP32-Camera",
                customAlias = "كاميرا المدخل",
                ipAddress = "192.168.1.41",
                macAddress = "AA:BB:CC:11:22:05",
                connectionInterface = ConnectionInterface.WIFI_24,
                isActive = true,
                leaseTimeRemaining = "21h 10m"
            )
        ),
        isDemoMode = true,
        baseUrlUsed = "http://192.168.1.1"
    )
}

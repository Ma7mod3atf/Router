package com.example.network

import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.net.wifi.WifiManager
import androidx.core.content.ContextCompat
import com.example.domain.model.ChannelCongestionScore
import com.example.domain.model.NearbyWifiSummary
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.pow

/**
 * Pure JVM Wi-Fi channel interference calculator + Android WifiManager real spectrum scanner.
 * Models real 2.4 GHz adjacent-channel bell-curve overlap (channels 1..13) weighted by RSSI dBm,
 * and scores non-overlapping 5 GHz channels (36, 40, 44, 48, 149).
 */
object WifiChannelAnalyzer {

    val standard24Channels = (1..13).toList()
    val nonOverlapping24 = listOf(1, 6, 11)
    val standard5Channels = listOf(36, 40, 44, 48, 149)

    fun frequencyToChannel(freqMhz: Int): Int = when {
        freqMhz == 2484 -> 14
        freqMhz in 2412..2472 -> (freqMhz - 2407) / 5
        freqMhz in 5170..5825 -> (freqMhz - 5000) / 5
        else -> 0
    }

    fun hasLocationPermission(context: Context): Boolean {
        val fine = ContextCompat.checkSelfPermission(
            context,
            android.Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        val coarse = ContextCompat.checkSelfPermission(
            context,
            android.Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        return fine || coarse
    }

    /**
     * Reads real nearby Wi-Fi networks when location permission is granted.
     * Triggers a fresh scan request when possible and falls back to the latest system scan table.
     */
    @Suppress("DEPRECATION")
    @SuppressLint("MissingPermission")
    fun scanNearbyNetworks(context: Context): List<NearbyWifiSummary> {
        if (!hasLocationPermission(context)) return emptyList()
        return try {
            val wm = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
                ?: return emptyList()
            try {
                wm.startScan()
            } catch (_: Throwable) {
                // Throttled on Android 9+; still read cached system scan results safely
            }
            wm.scanResults.orEmpty().mapNotNull { sr ->
                val ch = frequencyToChannel(sr.frequency)
                if (ch <= 0) return@mapNotNull null
                NearbyWifiSummary(
                    ssid = sr.SSID.orEmpty().ifBlank { "شبكة مخفية" },
                    bssid = sr.BSSID.orEmpty(),
                    frequencyMhz = sr.frequency,
                    channel = ch,
                    rssiDbm = sr.level,
                    is5Ghz = sr.frequency >= 4900
                )
            }
        } catch (_: Throwable) {
            emptyList()
        }
    }

    /**
     * Computes interference congestion score (0..100) for every 2.4 GHz channel (1..13).
     * Lower score = cleaner channel. Accounts for adjacent channel bleed (up to ±4 channels).
     */
    fun analyze24Ghz(
        networks: List<NearbyWifiSummary>,
        currentChannel: Int?
    ): Pair<List<ChannelCongestionScore>, Int> {
        val nets24 = networks.filter { !it.is5Ghz && it.channel in 1..14 }
        val rawScores = standard24Channels.map { ch ->
            var interference = 0.0
            var direct = 0
            for (net in nets24) {
                val dist = abs(net.channel - ch)
                if (dist == 0) direct++
                if (dist <= 4) {
                    // Convert RSSI (-95 weak .. -30 strong) into linear weight (0.1 .. 1.0)
                    val rssiNorm = ((net.rssiDbm.coerceIn(-95, -30) + 95) / 65.0).pow(1.4)
                    val overlapWeight = when (dist) {
                        0 -> 1.0
                        1 -> 0.78
                        2 -> 0.52
                        3 -> 0.28
                        else -> 0.10
                    }
                    interference += rssiNorm * overlapWeight
                }
            }
            ch to (direct to interference)
        }

        val maxRaw = rawScores.maxOfOrNull { it.second.second }?.coerceAtLeast(1.0) ?: 1.0
        val normalized = rawScores.map { (ch, pair) ->
            val pct = ((pair.second / maxOf(maxRaw, 2.2)) * 100.0).coerceIn(0.0, 100.0)
            ChannelCongestionScore(
                channel = ch,
                is5Ghz = false,
                directCount = pair.first,
                overlapScore = pct,
                isCurrent = (currentChannel == ch)
            )
        }

        // Recommend the cleanest standard non-overlapping channel (1, 6, or 11)
        val best = normalized
            .filter { it.channel in nonOverlapping24 }
            .minByOrNull { it.overlapScore }?.channel ?: 11

        val finalList = normalized.map { it.copy(isRecommended = it.channel == best) }
        return finalList to best
    }

    /**
     * Computes interference congestion score (0..100) for common 5 GHz channels.
     */
    fun analyze5Ghz(
        networks: List<NearbyWifiSummary>,
        currentChannel: Int?
    ): Pair<List<ChannelCongestionScore>, Int> {
        val nets5 = networks.filter { it.is5Ghz }
        val scores = standard5Channels.map { ch ->
            var direct = 0
            var interference = 0.0
            for (net in nets5) {
                val dist = abs(net.channel - ch)
                if (dist == 0) direct++
                if (dist <= 4) {
                    val rssiNorm = ((net.rssiDbm.coerceIn(-95, -30) + 95) / 65.0)
                    interference += rssiNorm * exp(-(dist.toDouble() / 2.0))
                }
            }
            val pct = ((interference / 2.0) * 100.0).coerceIn(0.0, 100.0)
            ChannelCongestionScore(
                channel = ch,
                is5Ghz = true,
                directCount = direct,
                overlapScore = pct,
                isCurrent = (currentChannel == ch)
            )
        }
        val best = scores.minByOrNull { it.overlapScore }?.channel ?: 36
        return scores.map { it.copy(isRecommended = it.channel == best) } to best
    }

    fun demoNearbyNetworks(): List<NearbyWifiSummary> = listOf(
        NearbyWifiSummary("WE_Neighbor_A", "10:11:22:33:44:01", 2437, 6, -52, false),
        NearbyWifiSummary("Vodafone_Home", "10:11:22:33:44:02", 2437, 6, -58, false),
        NearbyWifiSummary("Orange_DSL", "10:11:22:33:44:03", 2432, 5, -63, false),
        NearbyWifiSummary("WE_Floor3", "10:11:22:33:44:04", 2442, 7, -60, false),
        NearbyWifiSummary("Etisalat_Net", "10:11:22:33:44:05", 2412, 1, -67, false),
        NearbyWifiSummary("TE_Data_Old", "10:11:22:33:44:06", 2412, 1, -74, false),
        NearbyWifiSummary("Home_Apt4", "10:11:22:33:44:07", 2437, 6, -65, false),
        NearbyWifiSummary("WE_5G_Apt2", "10:11:22:33:44:08", 5180, 36, -69, true)
    )
}

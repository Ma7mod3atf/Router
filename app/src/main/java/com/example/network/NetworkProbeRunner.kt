package com.example.network

import com.example.domain.model.DnsTimingResult
import com.example.domain.model.LatencyTargetResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.util.concurrent.TimeUnit
import kotlin.math.abs

/**
 * Performs real, non-root network diagnostic probes:
 * 1. TCP socket RTT / Jitter / Loss to the router gateway (local Wi-Fi bottleneck check)
 * 2. TCP socket RTT / Jitter / Loss to Cloudflare (1.1.1.1), Google (8.8.8.8), and Quad9 (9.9.9.9)
 * 3. DNS resolution speed race
 * 4. Safe capped HTTP download throughput burst (max 1.5 MB / 4s timeout)
 */
object NetworkProbeRunner {

    private val probeClient = OkHttpClient.Builder()
        .connectTimeout(4, TimeUnit.SECONDS)
        .readTimeout(4, TimeUnit.SECONDS)
        .callTimeout(5, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    suspend fun probeTcpTarget(
        id: String,
        label: String,
        host: String,
        port: Int,
        samples: Int = 4,
        timeoutMs: Int = 1800
    ): LatencyTargetResult = withContext(Dispatchers.IO) {
        val rtts = mutableListOf<Double>()
        repeat(samples) {
            val startNs = System.nanoTime()
            var ok = false
            try {
                Socket().use { socket ->
                    socket.connect(InetSocketAddress(host, port), timeoutMs)
                    ok = true
                }
            } catch (_: Throwable) {
                ok = false
            }
            if (ok) {
                val ms = (System.nanoTime() - startNs) / 1_000_000.0
                rtts.add(ms)
            }
        }

        if (rtts.isEmpty()) {
            return@withContext LatencyTargetResult(
                id = id,
                label = label,
                host = host,
                port = port,
                avgMs = 0.0,
                minMs = 0.0,
                maxMs = 0.0,
                jitterMs = 0.0,
                packetLossPercent = 100,
                reachable = false
            )
        }

        val avg = rtts.average()
        val jitter = if (rtts.size >= 2) {
            rtts.zipWithNext { a, b -> abs(b - a) }.average()
        } else 0.0
        val lossPct = (((samples - rtts.size).toDouble() / samples) * 100.0).toInt()

        LatencyTargetResult(
            id = id,
            label = label,
            host = host,
            port = port,
            avgMs = (avg * 10).toInt() / 10.0,
            minMs = (rtts.min() * 10).toInt() / 10.0,
            maxMs = (rtts.max() * 10).toInt() / 10.0,
            jitterMs = (jitter * 10).toInt() / 10.0,
            packetLossPercent = lossPct,
            reachable = true
        )
    }

    suspend fun probeDnsRace(): List<DnsTimingResult> = withContext(Dispatchers.IO) {
        val candidates = listOf(
            Triple("Cloudflare DNS", "1.1.1.1", "1.0.0.1"),
            Triple("Google DNS", "8.8.8.8", "8.8.4.4"),
            Triple("Quad9 DNS", "9.9.9.9", "149.112.112.112"),
            Triple("AdGuard DNS", "94.140.14.14", "94.140.15.15")
        )
        candidates.map { (name, primary, secondary) ->
            // Measure UDP/TCP DNS port 53 reachability + resolver RTT
            val tcp = probeTcpTarget(
                id = "dns_$primary",
                label = name,
                host = primary,
                port = 53,
                samples = 2,
                timeoutMs = 1500
            )
            val fallbackMs = if (!tcp.reachable) {
                // Fallback: measure HTTPS port 443 RTT for DNS-over-HTTPS capable servers
                val doh = probeTcpTarget("doh_$primary", name, primary, 443, samples = 2, timeoutMs = 1500)
                if (doh.reachable) doh.avgMs to true else 0.0 to false
            } else {
                tcp.avgMs to true
            }
            DnsTimingResult(
                label = name,
                primaryIp = primary,
                secondaryIp = secondary,
                resolveMs = fallbackMs.first,
                reachable = fallbackMs.second
            )
        }.sortedWith(compareByDescending<DnsTimingResult> { it.reachable }.thenBy { it.resolveMs })
    }

    suspend fun measureSystemDnsLookupMs(domain: String = "www.google.com"): Double = withContext(Dispatchers.IO) {
        return@withContext try {
            val start = System.nanoTime()
            InetAddress.getAllByName(domain)
            val ms = (System.nanoTime() - start) / 1_000_000.0
            (ms * 10).toInt() / 10.0
        } catch (_: Throwable) {
            -1.0
        }
    }

    /**
     * Measures lightweight real HTTP download burst throughput (capped safely at 1.5 MB).
     * Returns null when offline or unreachable so UI never displays fabricated numbers.
     */
    suspend fun measureQuickDownloadMbps(): Double? = withContext(Dispatchers.IO) {
        val url = "https://speed.cloudflare.com/__down?bytes=1500000"
        return@withContext try {
            val req = Request.Builder().url(url).get().build()
            val startNs = System.nanoTime()
            probeClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@withContext null
                val stream = resp.body?.byteStream() ?: return@withContext null
                val buffer = ByteArray(16 * 1024)
                var totalBytes = 0L
                while (true) {
                    val read = stream.read(buffer)
                    if (read == -1) break
                    totalBytes += read
                    val elapsedSec = (System.nanoTime() - startNs) / 1_000_000_000.0
                    if (elapsedSec > 4.0) break
                }
                val elapsedSec = ((System.nanoTime() - startNs) / 1_000_000_000.0).coerceAtLeast(0.05)
                if (totalBytes < 32_000L) return@withContext null
                val mbps = (totalBytes * 8.0) / (elapsedSec * 1_000_000.0)
                (mbps * 10).toInt() / 10.0
            }
        } catch (_: Throwable) {
            null
        }
    }
}

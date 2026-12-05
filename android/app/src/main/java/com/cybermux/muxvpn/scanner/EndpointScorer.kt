package com.cybermux.muxvpn.scanner

import kotlin.math.roundToInt

enum class EndpointStatus {
    VERIFIED_TUNNEL,
    REACHABLE_ONLY,
    DEGRADED,
    FAILED
}

data class EndpointMetrics(
    val latencyMs: Int,
    val jitterMs: Int,
    val packetLossPct: Double,
    val downloadMbps: Double,
    val uploadMbps: Double,
    val stabilityPct: Double,
    val tcpReachable: Boolean,
    val udpReachable: Boolean,
    val dnsOk: Boolean,
    val handshakeVerified: Boolean,
    val tunnelEstablished: Boolean
)

data class EndpointScoreResult(
    val score: Int,
    val status: EndpointStatus
)

/**
 * Explainable 0–100 Cloudflare Endpoint Scorer for Android.
 * Enforces the invariant that a successful ping/TCP probe alone NEVER grants
 * VERIFIED_TUNNEL status (capped at 59/100 max).
 */
object EndpointScorer {
    fun score(m: EndpointMetrics): EndpointScoreResult {
        if (!m.tcpReachable && !m.udpReachable && !m.handshakeVerified) {
            return EndpointScoreResult(0, EndpointStatus.FAILED)
        }

        val latencyPts = if (m.latencyMs <= 0) 0 else (((1.0 - (m.latencyMs - 35.0) / 305.0).coerceIn(0.0, 1.0)) * 30.0).roundToInt()
        val jitterPts = (((1.0 - (m.jitterMs - 4.0) / 60.0).coerceIn(0.0, 1.0)) * 15.0).roundToInt()
        val lossPts = (((1.0 - m.packetLossPct / 10.0).coerceIn(0.0, 1.0)) * 20.0).roundToInt()
        val verifyPts = when {
            m.handshakeVerified && m.tunnelEstablished -> 25
            m.handshakeVerified -> 14
            m.tcpReachable || m.udpReachable -> 3
            else -> 0
        }
        val throughputFactor = ((m.downloadMbps + m.uploadMbps * 1.5) / 140.0).coerceIn(0.0, 1.0)
        val stabilityFactor = (m.stabilityPct / 100.0).coerceIn(0.0, 1.0)
        val stabilityPts = ((throughputFactor * 0.5 + stabilityFactor * 0.5) * 10.0).roundToInt()

        val raw = (latencyPts + jitterPts + lossPts + verifyPts + stabilityPts).coerceIn(0, 100)
        val verified = m.handshakeVerified && m.tunnelEstablished && m.packetLossPct < 5.0 && m.dnsOk

        return when {
            verified -> EndpointScoreResult(raw, EndpointStatus.VERIFIED_TUNNEL)
            m.packetLossPct >= 5.0 || m.latencyMs > 280 -> EndpointScoreResult(raw.coerceAtMost(48), EndpointStatus.DEGRADED)
            else -> EndpointScoreResult(raw.coerceAtMost(59), EndpointStatus.REACHABLE_ONLY)
        }
    }
}

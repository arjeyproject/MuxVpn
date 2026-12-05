package com.cybermux.muxvpn.scanner

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class EndpointScorerTest {

    @Test
    fun pingOnlyNeverGrantsVerifiedTunnel() {
        val result = EndpointScorer.score(
            EndpointMetrics(
                latencyMs = 20,
                jitterMs = 2,
                packetLossPct = 0.0,
                downloadMbps = 0.0,
                uploadMbps = 0.0,
                stabilityPct = 95.0,
                tcpReachable = true,
                udpReachable = false,
                dnsOk = true,
                handshakeVerified = false,
                tunnelEstablished = false
            )
        )
        assertEquals(EndpointStatus.REACHABLE_ONLY, result.status)
        assertTrue(result.score <= 59)
    }

    @Test
    fun verifiedHandshakeAndTunnelScoresHigh() {
        val result = EndpointScorer.score(
            EndpointMetrics(
                latencyMs = 35,
                jitterMs = 4,
                packetLossPct = 0.0,
                downloadMbps = 170.0,
                uploadMbps = 60.0,
                stabilityPct = 99.0,
                tcpReachable = true,
                udpReachable = true,
                dnsOk = true,
                handshakeVerified = true,
                tunnelEstablished = true
            )
        )
        assertEquals(EndpointStatus.VERIFIED_TUNNEL, result.status)
        assertTrue(result.score >= 95)
    }
}

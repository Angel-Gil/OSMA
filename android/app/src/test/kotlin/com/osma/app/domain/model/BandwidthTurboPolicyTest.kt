package com.osma.app.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BandwidthTurboPolicyTest {

    @Test
    fun activatesTurboOnlyOnFastUnmeteredCoolWifi() {
        val snapshot = NetworkSpeedSnapshot(
            isOnline = true,
            isWifiOrEthernet = true,
            isUnmetered = true,
            downstreamKbps = 483_000,
            isPowerSaveMode = false,
            isThermallyThrottled = false
        )
        val profile = BandwidthTurboPolicy.evaluate(snapshot)
        assertTrue(profile.isHighBandwidthMode)
        assertEquals(3, profile.downloadTrackWorkers)
        assertEquals(6, profile.progressiveChunkConcurrency)
        assertEquals(8, profile.hlsSegmentConcurrency)
        assertEquals(8, profile.preloadLookaheadCount)
        assertEquals(2, profile.preloadTrackConcurrency)
        assertTrue(profile.enableStreamingReadAhead)
        assertEquals(2, profile.prewarmArtworkAndLyricsCount)
    }

    @Test
    fun fallsBackToNormalOnMeteredMobileSlowPowerSaveOrHotDevice() {
        val base = NetworkSpeedSnapshot(
            isOnline = true,
            isWifiOrEthernet = true,
            isUnmetered = true,
            downstreamKbps = 250_000,
            isPowerSaveMode = false,
            isThermallyThrottled = false
        )
        assertFalse(BandwidthTurboPolicy.evaluate(base.copy(isOnline = false)).isHighBandwidthMode)
        assertFalse(BandwidthTurboPolicy.evaluate(base.copy(isWifiOrEthernet = false)).isHighBandwidthMode)
        assertFalse(BandwidthTurboPolicy.evaluate(base.copy(isUnmetered = false)).isHighBandwidthMode)
        assertFalse(BandwidthTurboPolicy.evaluate(base.copy(downstreamKbps = 20_000)).isHighBandwidthMode)
        assertFalse(BandwidthTurboPolicy.evaluate(base.copy(isPowerSaveMode = true)).isHighBandwidthMode)
        assertFalse(BandwidthTurboPolicy.evaluate(base.copy(isThermallyThrottled = true)).isHighBandwidthMode)
        assertEquals(BandwidthTurboPolicy.NORMAL, BandwidthTurboPolicy.evaluate(base.copy(isThermallyThrottled = true)))
    }
}

package me.kavishdevar.librepods.services

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PendingClaimRuleTest {
    @Test
    fun onlyConnectingForMediaTakesTheAirPodsOver() {
        assertTrue(claimsAfterConnecting("media"))
        assertFalse(claimsAfterConnecting("phone"))
    }

    /** 2026-12-29: the other devices were listed 4.6 s after the connect started. */
    @Test
    fun claimsOnceTheOtherDevicesAreListed() {
        assertTrue(shouldSendPendingClaim(4_600, phonePlaying = true))
    }

    @Test
    fun staysAwayWhenThePhoneStoppedPlaying() {
        assertFalse(shouldSendPendingClaim(4_600, phonePlaying = false))
    }

    @Test
    fun dropsAClaimThatWaitedTooLong() {
        assertFalse(shouldSendPendingClaim(PENDING_CLAIM_MAX_AGE_MS, phonePlaying = true))
    }
}

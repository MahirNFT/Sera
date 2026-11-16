package et.sera.nativeapp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SeraUnlockPolicyTest {
    @Test fun unknownStoredMethodsFailClosedToAndroidDeviceCredential() {
        assertEquals(SeraUnlockPolicy.OFF, SeraUnlockPolicy.normalize(null))
        assertEquals(SeraUnlockPolicy.OFF, SeraUnlockPolicy.normalize("off"))
        assertEquals(SeraUnlockPolicy.DEVICE, SeraUnlockPolicy.normalize("pin"))
        assertEquals(SeraUnlockPolicy.DEVICE, SeraUnlockPolicy.normalize("unexpected"))
        assertTrue(SeraUnlockPolicy.needsLocalUnlock("unexpected", "member-a", "member-a"))
    }

    @Test fun onlySupportedSystemVerifiedMethodsRemainEnabled() {
        assertEquals(SeraUnlockPolicy.BIOMETRIC, SeraUnlockPolicy.normalize("biometric"))
        assertEquals(SeraUnlockPolicy.DEVICE, SeraUnlockPolicy.normalize("device"))
    }

    @Test fun localUnlockIsStrictlyBoundToTheAuthenticatedMember() {
        assertTrue(SeraUnlockPolicy.needsLocalUnlock("biometric", "member-a", "member-a"))
        assertTrue(SeraUnlockPolicy.needsLocalUnlock("device", "member-b", "member-b"))
        assertFalse(SeraUnlockPolicy.needsLocalUnlock("biometric", "member-a", "member-b"))
        assertFalse(SeraUnlockPolicy.needsLocalUnlock("device", "member-a", ""))
        assertFalse(SeraUnlockPolicy.needsLocalUnlock("device", null, "member-a"))
        assertFalse(SeraUnlockPolicy.needsLocalUnlock("off", "member-a", "member-a"))
    }
    @Test fun lockDelayPreferencesAreStrictlyAllowlisted() {
        for (value in listOf(0L, 30_000L, 60_000L, 300_000L)) {
            assertEquals(value, SeraUnlockPolicy.normalizeDelay(value))
        }
        for (invalid in listOf(-1L, 1L, 99_999L, Long.MAX_VALUE)) {
            assertEquals(0L, SeraUnlockPolicy.normalizeDelay(invalid))
        }
    }

    @Test fun backgroundLockHonorsElapsedTimeWithoutClockBypass() {
        assertFalse(SeraUnlockPolicy.shouldLockAfterBackground(0L, 5000L, 0L))
        assertTrue(SeraUnlockPolicy.shouldLockAfterBackground(1000L, 1000L, 0L))
        assertFalse(SeraUnlockPolicy.shouldLockAfterBackground(1000L, 30_999L, 30_000L))
        assertTrue(SeraUnlockPolicy.shouldLockAfterBackground(1000L, 31_000L, 30_000L))
        assertFalse(SeraUnlockPolicy.shouldLockAfterBackground(3000L, 33_000L, 60_000L))
        assertTrue(SeraUnlockPolicy.shouldLockAfterBackground(1000L, 100L, 300_000L))
        assertTrue(SeraUnlockPolicy.shouldLockAfterBackground(1000L, 4000L, -1L))
    }

}

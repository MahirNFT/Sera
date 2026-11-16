package et.sera.nativeapp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SeraUnlockPolicyTest {
    @Test fun unknownPreferencesFailClosedToOff() {
        assertEquals(SeraUnlockPolicy.OFF, SeraUnlockPolicy.normalize(null))
        assertEquals(SeraUnlockPolicy.OFF, SeraUnlockPolicy.normalize("pin"))
        assertEquals(SeraUnlockPolicy.OFF, SeraUnlockPolicy.normalize("unexpected"))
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
}

package et.sera.nativeapp

import android.content.Context
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * Real Android Keystore/EncryptedSharedPreferences instrumentation coverage.
 * No device biometric simulation is claimed by these preference tests.
 */
class SeraDeviceUnlockStoreTest {
    private val context: Context
        get() = InstrumentationRegistry.getInstrumentation().targetContext

    @Test fun encryptedPreferencesPersistAndClearAcrossStoreRecreation() {
        val store = SeraDeviceUnlockStore(context)
        val ownerId = "sera-auth-instrumentation-owner-2026"
        store.clear()
        try {
            assertEquals(SeraUnlockPolicy.OFF, store.mode())
            assertEquals(0L, store.lockDelayMs())

            store.enable(ownerId, SeraUnlockPolicy.DEVICE)
            store.setLockDelayMs(SeraUnlockPolicy.THIRTY_SECONDS)

            val restored = SeraDeviceUnlockStore(context)
            assertEquals(ownerId, restored.owner())
            assertEquals(SeraUnlockPolicy.DEVICE, restored.mode())
            assertEquals(SeraUnlockPolicy.THIRTY_SECONDS, restored.lockDelayMs())
            assertEquals(
                true,
                SeraUnlockPolicy.needsLocalUnlock(restored.mode(), restored.owner(), ownerId)
            )

            // Only encrypted preference values should be visible to Android's
            // raw SharedPreferences API. The OS credential is never stored.
            val raw = context.getSharedPreferences("sera_device_unlock_v1", Context.MODE_PRIVATE)
                .all.entries.joinToString { (key, value) -> "$key=$value" }
            assertFalse(raw.contains(ownerId))

            restored.clear()
            val cleared = SeraDeviceUnlockStore(context)
            assertNull(cleared.owner())
            assertEquals(SeraUnlockPolicy.OFF, cleared.mode())
            assertEquals(0L, cleared.lockDelayMs())
        } finally {
            store.clear()
        }
    }

    @Test fun unsupportedUnlockDelayIsRejectedWithoutPersisting() {
        val store = SeraDeviceUnlockStore(context)
        store.clear()
        try {
            store.enable("sera-auth-test-owner", SeraUnlockPolicy.DEVICE)
            var rejected = false
            try {
                store.setLockDelayMs(6_000L)
            } catch (_: IllegalArgumentException) {
                rejected = true
            }
            assertEquals(true, rejected)
            assertEquals(SeraUnlockPolicy.IMMEDIATE, store.lockDelayMs())
        } finally {
            store.clear()
        }
    }
}

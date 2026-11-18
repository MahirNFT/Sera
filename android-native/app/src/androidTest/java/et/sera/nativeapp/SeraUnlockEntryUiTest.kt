package et.sera.nativeapp

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.unit.dp
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** Verify that the lock gate has one prominent action, not three. */
class SeraUnlockEntryUiTest {
    @get:Rule val compose = createComposeRule()

    @Test fun signatureUnlockHasOnePrimaryControlAndDiscreetSignIn() {
        var helpOpened = false
        compose.setContent {
            MaterialTheme {
                SeraUnlockEntryLayout(onHelp = { helpOpened = true }) {
                    Button(onClick = {}, modifier = Modifier.fillMaxWidth()
                        .testTag("sera_unlock_primary")) { Text("Verify") }
                }
            }
        }
        compose.onNodeWithTag("sera_unlock_primary").assertExists()
        compose.onNodeWithTag("sera_unlock_help").assertExists()
        // The outer privacy Surface intentionally merges child semantics for
        // accessibility. Inspect the unmerged tree for decorative artwork.
        compose.onNodeWithTag("sera_unlock_backdrop", useUnmergedTree = true).assertExists()
        compose.onNodeWithTag("sera_unlock_heading", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("Your conversations. Your community.", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("Use your fingerprint or face to continue", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("Sign in instead", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("Use device PIN, pattern or password", useUnmergedTree = true).assertDoesNotExist()
        compose.onNodeWithTag("sera_unlock_help").performClick()
        compose.runOnIdle { assertTrue(helpOpened) }
    }

    @Test fun securityOrbCanRetryWithOneTap() {
        var clicked = false
        compose.setContent {
            MaterialTheme {
                SeraUnlockOrb(SeraUnlockPolicy.BIOMETRIC, onClick = { clicked = true })
            }
        }
        compose.onNodeWithTag("sera_unlock_primary").assertExists().performClick()
        compose.runOnIdle { assertTrue(clicked) }
    }

    @Test fun deviceCredentialModeDoesNotAdvertiseFingerprints() {
        compose.setContent {
            MaterialTheme {
                SeraUnlockEntryLayout(onHelp = {}, method = SeraUnlockPolicy.DEVICE) {
                    Box(Modifier.size(100.dp).testTag("sera_unlock_primary"))
                }
            }
        }
        compose.onNodeWithText("Verify with your device PIN, pattern or password", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("Use your fingerprint or face to continue", useUnmergedTree = true).assertDoesNotExist()
        compose.onNodeWithTag("sera_unlock_primary", useUnmergedTree = true).assertExists()
    }
}

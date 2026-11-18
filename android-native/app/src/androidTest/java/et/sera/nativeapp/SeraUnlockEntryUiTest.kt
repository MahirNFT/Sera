package et.sera.nativeapp

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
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

    @Test fun lockScreenHasOnePrimaryButtonAndContextualHelp() {
        var helpOpened = false
        compose.setContent {
            MaterialTheme {
                SeraUnlockEntryLayout(onHelp = { helpOpened = true }) {
                    Button(onClick = {}, modifier = Modifier.fillMaxWidth()
                        .testTag("sera_unlock_primary")) { Text("Unlock Sera") }
                }
            }
        }
        compose.onNodeWithTag("sera_unlock_primary").assertExists()
        compose.onNodeWithTag("sera_unlock_help").assertExists()
        compose.onNodeWithText("Sera is locked").assertExists()
        compose.onNodeWithText("Unlock Sera").assertExists()
        compose.onNodeWithText("Use device PIN, pattern or password").assertDoesNotExist()
        compose.onNodeWithText("Sign in to your account instead").assertDoesNotExist()
        compose.onNodeWithTag("sera_unlock_help").performClick()
        compose.runOnIdle { assertTrue(helpOpened) }
    }
}

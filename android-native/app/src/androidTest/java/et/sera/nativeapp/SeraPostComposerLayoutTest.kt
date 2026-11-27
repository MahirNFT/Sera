package et.sera.nativeapp

import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class SeraPostComposerLayoutTest {
    @get:Rule val compose = createComposeRule()

    @Test fun shortPostDoesNotStretchBeforeDraftToolbar() {
        compose.setContent {
            MaterialTheme {
                Column(Modifier.fillMaxWidth().height(440.dp)) {
                    Text("New post", Modifier.height(48.dp))
                    Column(seraPostComposerBodyModifier().testTag("writing")) {
                        Text("Short post", Modifier.height(96.dp))
                        Text("Photos and emoji", Modifier.height(48.dp))
                        Text("Advanced options", Modifier.height(48.dp))
                    }
                    Text("Save draft", Modifier.height(48.dp).testTag("draft"))
                }
            }
        }
        val body = compose.onNodeWithTag("writing").fetchSemanticsNode().boundsInRoot
        val footer = compose.onNodeWithTag("draft").fetchSemanticsNode().boundsInRoot
        val advanced = compose.onNodeWithText("Advanced options").fetchSemanticsNode().boundsInRoot
        assertTrue("Short content must not acquire a spacer", body.bottom - advanced.bottom < footer.height / 4)
        assertTrue("Draft toolbar must immediately follow body", kotlin.math.abs(footer.top - body.bottom) < 2f)
    }

    @Test fun longPostScrollsWithoutDisplacingDraftToolbar() {
        compose.setContent {
            MaterialTheme {
                Column(Modifier.fillMaxWidth().height(280.dp)) {
                    Text("New post", Modifier.height(48.dp))
                    Column(seraPostComposerBodyModifier().testTag("writing")) {
                        repeat(20) { Text("Post line ${it + 1}", Modifier.height(48.dp)) }
                        Text("Advanced options", Modifier.height(48.dp))
                    }
                    Text("Save draft", Modifier.height(48.dp).testTag("draft"))
                }
            }
        }
        compose.onNodeWithTag("draft").assertIsDisplayed()
        compose.onNodeWithText("Advanced options").performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("draft").assertIsDisplayed()
    }
}

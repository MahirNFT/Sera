package et.sera.nativeapp

import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.Rule
import org.junit.Assert.assertTrue
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule

class SeraMessagingWrapperTest {
    @get:Rule val compose = createComposeRule()

    @Test fun overlayStartsFullHeightAndKeepsSourcePageMounted(){
        compose.setContent {
            MaterialTheme {
                var open by remember{mutableStateOf(true)}
                Box(Modifier.fillMaxSize().testTag("source-page")){
                    Text("Existing feed post",Modifier.testTag("source-post"))
                    if(open)SeraMessagingWrapper(Modifier.fillMaxSize(),seraChatPalette(false),overlayOnPage=true,onDismiss={open=false}){Text("Inbox content")}
                }
            }
        }
        compose.onNodeWithTag("source-post").assertExists()
        val root=compose.onNodeWithTag("source-page").fetchSemanticsNode().boundsInRoot
        val sheet=compose.onNodeWithContentDescription("Messages sheet",useUnmergedTree=true).fetchSemanticsNode().boundsInRoot
        assertEquals("Sheet starts at the top of the usable viewport",root.top,sheet.top,2f)
        assertEquals(root.bottom,sheet.bottom,2f)
        assertEquals(root.width,sheet.width,2f)
        compose.onNodeWithText("Inbox content").assertExists()
        compose.onNodeWithContentDescription("Resize messages").performClick()
        compose.waitForIdle()
        val collapsed=compose.onNodeWithContentDescription("Messages sheet",useUnmergedTree=true).fetchSemanticsNode().boundsInRoot
        assertTrue("Manual collapse still works",collapsed.top>root.top)
        compose.onNodeWithContentDescription("Resize messages").performClick()
        compose.waitForIdle()
        assertEquals(root.top,compose.onNodeWithContentDescription("Messages sheet",useUnmergedTree=true).fetchSemanticsNode().boundsInRoot.top,2f)
    }

    @Test fun touchDragCollapsesAndTapRestoresFullHeight() {
        compose.setContent {
            MaterialTheme {
                Box(Modifier.fillMaxSize().testTag("motion-root")) {
                    SeraMessagingWrapper(
                        Modifier.fillMaxSize(), seraChatPalette(false),
                        overlayOnPage = true, onDismiss = {}
                    ) { Text("Motion test inbox") }
                }
            }
        }
        val root = compose.onNodeWithTag("motion-root").fetchSemanticsNode().boundsInRoot
        val handle = compose.onNodeWithContentDescription("Resize messages")
        handle.performTouchInput {
            swipe(center, center + Offset(0f, root.height * .28f), durationMillis = 400)
        }
        compose.waitForIdle()
        val sheet = compose.onNodeWithContentDescription("Messages sheet", useUnmergedTree = true)
        val collapsed = sheet.fetchSemanticsNode().boundsInRoot
        assertTrue("Touch drag must reduce sheet height", collapsed.top > root.top + 2f)
        assertTrue("Sheet must retain at least 60% of viewport", collapsed.height >= root.height * .60f - 2f)
        assertEquals(root.bottom, collapsed.bottom, 2f)
        handle.performClick()
        compose.waitForIdle()
        assertEquals(root.top, sheet.fetchSemanticsNode().boundsInRoot.top, 2f)
        compose.onNodeWithText("Motion test inbox").assertExists()
    }

    @Test fun messagingOccupiesFullHeightWithKeyboardClosed() {
        assertEquals(1f,seraMessagingHeightFraction(false),.001f)
    }
    @Test fun messagingUsesEntireUsableViewportWithKeyboardOpen() {
        assertEquals(1f,seraMessagingHeightFraction(true),.001f)
    }
    @Test fun dragMovesUpAndDownWithinBounds() {
        assertEquals(.8f,seraMessagingDragFraction(.9f,100f,1000f),.001f)
        assertEquals(1f,seraMessagingDragFraction(.9f,-500f,1000f),.001f)
        assertEquals(.6f,seraMessagingDragFraction(.9f,500f,1000f),.001f)
    }
    @Test fun releaseSnapsToNearestOrFlingDirection() {
        assertEquals(.6f,seraMessagingSnapFraction(.67f,0f,420f),.001f)
        assertEquals(.9f,seraMessagingSnapFraction(.83f,0f,420f),.001f)
        assertEquals(1f,seraMessagingSnapFraction(.92f,-600f,420f),.001f)
        assertEquals(.6f,seraMessagingSnapFraction(.83f,600f,420f),.001f)
    }
    @Test fun keyboardPreservesRestingPosition() {
        assertEquals(1f,seraMessagingHeightFraction(true,.6f),.001f)
        assertEquals(.6f,seraMessagingHeightFraction(false,.6f),.001f)
    }
}

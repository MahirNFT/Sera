package et.sera.nativeapp

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class SeraPremiumInputTest {
    @get:Rule val compose = createComposeRule()

    @Test fun postEditorFillsWidthAndKeepsMultilingualDraftWhenKeyboardChanges() {
        var editor by mutableStateOf(TextFieldValue(""))
        var keyboardOpen by mutableStateOf(false)
        compose.setContent {
            MaterialTheme {
                Box(Modifier.width(300.dp)){
                    SeraPostTextInput(editor,{editor=it},true,keyboardOpen,
                        Color.Black,Color.DarkGray,Color.White,Color.LightGray,Color(0xFF087E83))
                }
            }
        }
        val field=compose.onNodeWithTag("sera_post_text_input")
        field.assertWidthIsEqualTo(300.dp)
        val fullHeight=field.fetchSemanticsNode().boundsInRoot.height
        field.performTextInput("Hello ሰላም Akkam")
        field.performTextInput("\nNew paragraph")
        compose.runOnIdle { keyboardOpen=true }
        field.assertWidthIsEqualTo(300.dp)
        assertTrue(field.fetchSemanticsNode().boundsInRoot.height <= fullHeight)
        compose.runOnIdle { assertEquals("Hello ሰላም Akkam\nNew paragraph",editor.text) }
        field.performTextInput("!")
        compose.runOnIdle { assertEquals("Hello ሰላም Akkam\nNew paragraph!",editor.text) }
    }
}

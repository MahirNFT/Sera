package et.sera.nativeapp

import androidx.compose.material3.MaterialTheme
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.runtime.*
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.Modifier
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class SeraFluidMenuTest {
    @get:Rule val compose=createComposeRule()
    @Test fun workspaceUsesRealDestinations(){
        var destination=""
        compose.setContent{MaterialTheme(colorScheme=seraColorScheme(true)){SeraNativeWorkspace(Modifier){destination=it}}}
        compose.onNodeWithTag("sera_workspace_Jobs").performClick()
        compose.runOnIdle{assertEquals("Jobs",destination)}
        compose.onNodeWithTag("sera_workspace_Inbox").performClick()
        compose.runOnIdle{assertEquals("Inbox",destination)}
    }
    @Test fun settingsStorageIsNotVisibleOnNestedSecurityPage(){
        compose.setContent{MaterialTheme{SeraContentSettings("",storageContent={androidx.compose.material3.Text("storage sentinel")}){}}}
        compose.onNodeWithText("storage sentinel").assertExists()
        compose.onNodeWithTag("sera_settings_security").performClick()
        compose.onNodeWithText("App lock").assertExists()
        compose.onNodeWithText("storage sentinel").assertDoesNotExist()
        compose.onNodeWithContentDescription("Back").performClick()
        compose.onNodeWithText("storage sentinel").assertExists()
    }
}

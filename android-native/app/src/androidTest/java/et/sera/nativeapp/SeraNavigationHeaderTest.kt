package et.sera.nativeapp
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
class SeraNavigationHeaderTest{
 @get:Rule val compose=createComposeRule()
 @Test fun headerExposesThreeActionsAndHome(){
    var selected=""
    compose.setContent{MaterialTheme{
        SeraNativeHeader(section="Home",canCompose=true,onCompose={},showCreate=false,onMessaging={},onSearch={selected="search"},onNotifications={selected="notifications"},onMenu={selected="menu"},onHome={selected="home"})
    }}
    compose.onNodeWithTag("sera_signature_header").assertHeightIsEqualTo(56.dp)
    listOf("home","search","notifications","menu").forEach{action->
        compose.onNodeWithTag("sera_header_"+action).performClick()
        compose.runOnIdle{assertEquals(action,selected)}
    }
    compose.onNodeWithContentDescription("Profile menu").assertDoesNotExist()
 }
}

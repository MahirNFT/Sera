package et.sera.nativeapp
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
class SeraVideoReactionsTest{
 @get:Rule val compose=createComposeRule()
 @Test fun tapHeartAndHoldToChoose(){
   var result:String?=null
   compose.setContent{var chosen by remember{mutableStateOf<String?>(null)};MaterialTheme{SeraVideoReactionButton(chosen,if(chosen==null)0L else 1L,onReaction={chosen=it;result=it})}}
   compose.onNodeWithTag("sera_video_reaction_button").performClick()
   compose.runOnIdle{assertEquals("love",result)}
   compose.onNodeWithTag("sera_video_reaction_button").performTouchInput{longClick()}
   compose.onNodeWithTag("sera_video_reaction_clap").performClick()
   compose.runOnIdle{assertEquals("clap",result)}
   compose.onNodeWithTag("sera_video_reaction_button").performClick()
   compose.runOnIdle{assertEquals(null,result)}
 }
}

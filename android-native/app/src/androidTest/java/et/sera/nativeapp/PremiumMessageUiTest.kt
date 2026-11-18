package et.sera.nativeapp

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.test.*
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class PremiumMessageUiTest {
 @get:Rule val compose=createComposeRule()
 @Test fun inboxConversationDividerIsThinAndPresent(){
  compose.setContent{MaterialTheme{SeraInboxConversationDivider()}}
  compose.onNodeWithTag("sera_inbox_conversation_divider").assertExists().assertHeightIsEqualTo(1.dp)
 }
 @Test fun chatHeaderDividerIsThinAndPresent(){
  compose.setContent{MaterialTheme{SeraThreadHeaderDivider()}}
  compose.onNodeWithTag("sera_thread_header_divider").assertExists().assertHeightIsEqualTo(1.dp)
 }
 @Test fun readReceiptRemovesDeliveryTicks(){
  var delivered by mutableStateOf(false)
  var read by mutableStateOf(false)
  compose.setContent{MaterialTheme{Column{SeraCompactReceipt("21:30",true,delivered,read,Color.DarkGray)}}}
  compose.onNodeWithContentDescription("Sent").assertExists()
  compose.runOnIdle{delivered=true}
  compose.waitForIdle()
  compose.onNodeWithContentDescription("Delivered").assertExists()
  compose.runOnIdle{read=true}
  compose.waitForIdle()
  compose.onNodeWithContentDescription("Delivered").assertDoesNotExist()
  compose.onNodeWithContentDescription("Read").assertDoesNotExist()
  compose.onNodeWithText("21:30").assertExists()
 }
 @Test fun seenUsesLatestPublicOutgoingReadReceiptOnly(){
  val first=NativeMessage("first","me","First","2026-11-13T10:03:00Z","2026-11-13T10:00:00Z","",emptyList())
  val newest=first.copy(id="newest",createdAt="2026-11-13T10:01:00Z")
  val delivered=newest.copy(id="delivered",createdAt="2026-11-13T10:02:00Z",readAt="",deliveredAt="2026-11-13T10:03:00Z")
  val privateRead=delivered.copy(id="private",privateReadAt="2026-11-13T10:04:00Z")
  val incoming=newest.copy(id="incoming",senderId="peer",createdAt="2026-11-13T10:04:00Z")
  val unsent=newest.copy(id="unsent",unsent=true,createdAt="2026-11-13T10:05:00Z")
  assertEquals("newest",seraLatestSeenMessageId(listOf(incoming,first,delivered,newest,privateRead,unsent),"me"))
  assertEquals(null,seraLatestSeenMessageId(listOf(delivered,privateRead,incoming,unsent),"me"))
 }
 @Test fun quoteNavigationAndAccessibleQuickReaction(){
  var quote=""
  var reaction=""
  val original=NativeMessage("original","peer","Earlier project update","","2026-11-13T10:00:00Z","",emptyList())
  val message=NativeMessage("reply","peer","Thanks for the update","","2026-11-13T10:01:00Z","",emptyList(),replyId=original.id)
  compose.setContent{
   MaterialTheme{
    val context=LocalContext.current
    val playback=remember{SeraChatPlayback(context.applicationContext)}
    var menu by remember{mutableStateOf(false)}
    Column{
     SeraNativeMessageRow(message=message,originalMessage=original,userId="me",peerName="Contact",token="",playback=playback,maxBubbleWidth=300.dp,inboxInk=Color.Black,inboxSoft=Color.LightGray,chatSurface=Color.White,muted=Color.DarkGray,accent=Color(0xFF087E83),outgoing=Color(0xFF087478),incoming=Color(0xFFE7F0EF),menuOpen=menu,onMenu={menu=it},onReply={},onReact={},onForward={},onCopy={},onUnsend={},onReaction={reaction=it},onImage={},onError={},onQuote={quote=it},showPeerAvatar=true,reservePeerAvatar=true)
    }
   }
  }
  compose.onNodeWithTag("sera_message_avatar_reply",useUnmergedTree=true).assertExists()
  val bubble=compose.onNodeWithTag("sera_message_reply",useUnmergedTree=true).fetchSemanticsNode().boundsInRoot
  val time=compose.onNodeWithTag("sera_message_time_reply",useUnmergedTree=true).fetchSemanticsNode().boundsInRoot
  assertTrue("Incoming timestamp must sit outside the bubble on its right",time.left>=bubble.right)
  assertTrue("Timestamp must be vertically centered",kotlin.math.abs(time.center.y-bubble.center.y)<2f)
  compose.onNodeWithTag("sera_quote_reply",useUnmergedTree=true).performClick()
  compose.runOnIdle{assertEquals("original",quote)}
  compose.onNodeWithTag("sera_message_reply",useUnmergedTree=true).performSemanticsAction(SemanticsActions.OnLongClick)
  listOf("👍","❤️","😂","😮","😢","🔥").forEach{compose.onNodeWithContentDescription("React "+it).assertExists()}
  listOf("Select message","Reply","React","Forward","Copy text","Star message","Pin for everyone").forEach{compose.onNodeWithText(it).assertDoesNotExist()}
  compose.onNodeWithContentDescription("React ❤️").performClick()
  compose.runOnIdle{assertEquals("❤️",reaction)}
  compose.onNodeWithContentDescription("Message options",useUnmergedTree=true).performClick()
  compose.onNodeWithText("Copy text").assertExists()
  compose.onNodeWithContentDescription("React ❤️").assertDoesNotExist()
 }
 @Test fun outgoingTimestampIsOutsideAndCentered(){
  val message=NativeMessage("outgoing","me","Hello","","2026-11-13T10:01:00Z","",emptyList())
  compose.setContent{MaterialTheme{
   val context=LocalContext.current
   val playback=remember{SeraChatPlayback(context.applicationContext)}
   SeraNativeMessageRow(message=message,originalMessage=null,userId="me",peerName="Contact",token="",playback=playback,maxBubbleWidth=300.dp,inboxInk=Color.Black,inboxSoft=Color.LightGray,chatSurface=Color.White,muted=Color.DarkGray,accent=Color(0xFF087E83),outgoing=Color(0xFF087478),incoming=Color(0xFFE7F0EF),menuOpen=false,onMenu={},onReply={},onReact={},onForward={},onCopy={},onUnsend={},onReaction={},onImage={},onError={})
  }}
  val bubble=compose.onNodeWithTag("sera_message_outgoing",useUnmergedTree=true).fetchSemanticsNode().boundsInRoot
  val time=compose.onNodeWithTag("sera_message_time_outgoing",useUnmergedTree=true).fetchSemanticsNode().boundsInRoot
  assertTrue("Outgoing timestamp must sit outside the bubble on its left",time.right<=bubble.left)
  assertTrue("Timestamp must be vertically centered",kotlin.math.abs(time.center.y-bubble.center.y)<2f)
 }


 @Test fun incomingMessageMenuIsInlineAndBubbleCompact(){ assertInlineMessageMenu(false) }
 @Test fun outgoingMessageMenuIsInlineAndBubbleCompact(){ assertInlineMessageMenu(true) }

 private fun assertInlineMessageMenu(outgoing:Boolean){
   val id=if(outgoing)"my-short-message" else "peer-short-message"
   val msg=NativeMessage(id,if(outgoing)"me" else "peer","Awo","","","",emptyList())
   compose.setContent{MaterialTheme{
    val context=LocalContext.current
    val playback=remember{SeraChatPlayback(context.applicationContext)}
    SeraNativeMessageRow(message=msg,originalMessage=null,userId="me",peerName="Contact",
     token="",playback=playback,maxBubbleWidth=320.dp,inboxInk=Color.Black,
     inboxSoft=Color.LightGray,chatSurface=Color.White,muted=Color.DarkGray,
     accent=Color(0xFF087E83),outgoing=Color(0xFFCDEAE3),incoming=Color(0xFFEDF4F1),
     menuOpen=false,onMenu={},onReply={},onReact={},onForward={},onCopy={},
     onUnsend={},onReaction={},onImage={},onError={})
   }}
   val text=compose.onNodeWithText("Awo",useUnmergedTree=true).fetchSemanticsNode().boundsInRoot
   val menu=compose.onNodeWithTag("sera_message_menu_anchor_"+id,useUnmergedTree=true).fetchSemanticsNode().boundsInRoot
   val bubble=compose.onNodeWithTag("sera_message_"+id,useUnmergedTree=true).fetchSemanticsNode().boundsInRoot
   val limit=text.height * 0.90f
   assertTrue("Menu must lead the message text, not sit underneath",menu.right <= text.left + 3f)
   assertTrue("Menu and body must occupy the same vertical row",kotlin.math.abs(menu.center.y-text.center.y)<limit)
   assertTrue("A one-word message must use compact bubble height",bubble.height < menu.height + text.height * 2.6f)
  }
}

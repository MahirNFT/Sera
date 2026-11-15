package et.sera.nativeapp

import org.junit.Assert.*
import org.junit.Test

class SeraContinuityPolicyTest {
    @Test fun identicalCallAndMessageRoutesKeepTheConversation(){
        assertFalse(seraContinuityRouteChanges("chat-a","chat-a"))
        assertFalse(seraContinuityRouteChanges("chat-a",null))
        assertTrue(seraContinuityRouteChanges("chat-a","chat-b"))
        assertTrue(seraContinuityRouteChanges(null,"chat-a"))
    }
    @Test fun conversationStateRetainsIdentityAndEvictsOnSwitch(){
        data class State(var draft:String="",var scroll:Int=0)
        val slot=SeraContinuitySlot{State()}
        val original=slot.get("chat-a")
        original.draft="Keep my draft";original.scroll=17
        assertSame(original,slot.get("chat-a"))
        assertEquals("Keep my draft",slot.get("chat-a").draft)
        assertEquals(17,slot.get("chat-a").scroll)
        val other=slot.get("chat-b")
        assertNotSame(original,other)
        assertEquals("",other.draft)
        assertNotSame(original,slot.get("chat-a"))
        assertNotSame(other,slot.get(null))
    }
    @Test fun avatarReuseIsBoundedAndNeverUsesAnUnknownTimestamp(){
        assertFalse(seraContinuityAvatarFresh(1000L,0L))
        assertTrue(seraContinuityAvatarFresh(120000L,1000L))
        assertFalse(seraContinuityAvatarFresh(121000L,1000L))
        assertFalse(seraContinuityAvatarFresh(1000L,2000L))
    }
}

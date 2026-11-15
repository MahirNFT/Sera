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
    @Test fun pendingSendCannotEraseANewerDraft(){
        assertFalse(seraContinuityDiscardDuplicateDraft("new draft","old message"))
        assertFalse(seraContinuityDiscardDuplicateDraft("",""))
        assertTrue(seraContinuityDiscardDuplicateDraft("same text","same text"))
    }
    @Test fun avatarReuseIsBoundedAndNeverUsesAnUnknownTimestamp(){
        assertFalse(seraContinuityAvatarFresh(1000L,0L))
        assertTrue(seraContinuityAvatarFresh(120000L,1000L))
        assertFalse(seraContinuityAvatarFresh(121000L,1000L))
        assertFalse(seraContinuityAvatarFresh(1000L,2000L))
    }
}

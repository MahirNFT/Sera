package et.sera.nativeapp

import org.junit.Assert.*
import org.junit.Test
import androidx.test.platform.app.InstrumentationRegistry
import java.util.UUID

class OptimisticTextQueueTest {
    @Test fun retryPolicySeparatesTemporaryAndPermanentFailures(){
        listOf(0,408,429,500,502,503,504).forEach{assertTrue("status "+it,seraTextRetryable(it))}
        listOf(200,400,401,403,404,409,422).forEach{assertFalse("status "+it,seraTextRetryable(it))}
        assertEquals(1500L,seraTextRetryDelay(503,0))
        assertEquals(3000L,seraTextRetryDelay(503,1))
        assertEquals(8000L,seraTextRetryDelay(429,0))
        val p=NativeQueuedText("stable-id","hello",null,"2026-11-15T06:00:00Z",TextSendStage.Ready)
        assertEquals(p.id,p.copy(retryAttempt=2).id)
    }
    @Test fun serverEchoReplacesLocalAcknowledgement(){
        val p=NativeQueuedText("client","Hello",null,"2026-11-13T07:00:00Z",TextSendStage.Ready)
        val echo=p.acknowledged("server","user")
        assertEquals(listOf(echo),mergeAcknowledgedText(emptyList(),listOf(echo)))
        val confirmed=echo.copy(readAt="2026-11-13T07:01:00Z")
        assertEquals(listOf(confirmed),mergeAcknowledgedText(listOf(confirmed),listOf(echo)))
        assertEquals("client-user-client",messageTimelineKey(confirmed))
    }
    @Test fun encryptedTextQueueRetainsSeveralMessagesAndIndependentRetries(){
        val context=InstrumentationRegistry.getInstrumentation().targetContext
        val store=NativeChatOutbox(context)
        val user=UUID.randomUUID().toString()
        val thread=UUID.randomUUID().toString()
        val p=NativeQueuedText(UUID.randomUUID().toString(),"First",null,"2026-11-13T07:00:00Z",TextSendStage.Ready)
        val q=p.copy(id=UUID.randomUUID().toString(),body="Second")
        try{
            store.saveText(user,thread,p);store.saveText(user,thread,q);store.saveText(user,thread,p)
            assertEquals(listOf(p,q),store.loadTexts(user,thread))
            store.removeText(user,thread,p.id)
            assertEquals(listOf(q),store.loadTexts(user,thread))
        }finally{store.removeText(user,thread,p.id);store.removeText(user,thread,q.id)}
    }
}

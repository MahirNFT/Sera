package et.sera.nativeapp

import org.junit.Assert.*
import org.junit.Test
import kotlinx.coroutines.runBlocking
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

class SeraHyperSpeedTest {
    @Test fun repeatCacheReadsDoNotWriteWithinTouchWindow(){
        assertFalse(seraCacheTouchDue(100_000,100_000))
        assertFalse(seraCacheTouchDue(100_000,129_999))
        assertTrue(seraCacheTouchDue(100_000,130_000))
        assertTrue(seraCacheTouchDue(100_000,99_999))
        assertTrue(seraCacheTouchDue(0,1))
    }
    @Test fun indexedLookupPreservesFirstMatchForMultipleKeys(){
        val rows=listOf("first" to listOf("a","b"),"second" to listOf("b","c"))
        val index=seraFirstByKeys(rows){it.second}
        assertEquals("first",index["a"]?.first)
        assertEquals("first",index["b"]?.first)
        assertEquals("second",index["c"]?.first)
        assertNull(index["missing"])
    }
    @Test fun mediaRequestsUseSupportedSizesAndRespectLinkBudget(){
        assertEquals(480,seraPreviewWidth(200,200,false))
        assertEquals(800,seraPreviewWidth(640,800,false))
        assertEquals(1200,seraPreviewWidth(1080,720,false))
        assertEquals(480,seraPreviewWidth(1080,720,true))
    }
    @Test fun feedPrefetchIsReducedOnConstrainedLinksAndCalls(){
        assertEquals(3,seraFeedPrefetchDistance(false,false))
        assertEquals(1,seraFeedPrefetchDistance(true,false))
        assertEquals(1,seraFeedPrefetchDistance(false,true))
    }
    @Test fun optionalPollingBacksOffAndResetsAfterSuccess(){
        assertEquals(30_000L,seraOptionalPollDelay(30_000L,0))
        assertEquals(60_000L,seraOptionalPollDelay(30_000L,1))
        assertEquals(120_000L,seraOptionalPollDelay(30_000L,2))
        assertEquals(240_000L,seraOptionalPollDelay(30_000L,3))
        assertEquals(240_000L,seraOptionalPollDelay(30_000L,99))
        assertEquals(0,seraNextPollFailures(3,true))
        assertEquals(3,seraNextPollFailures(3,false))
        assertEquals(1,seraNextPollFailures(0,false))
    }
    @Test fun independentReadsOverlapAndKeepResultOrder()=runBlocking {
        val entered=CountDownLatch(3)
        fun read(value:Int):Int {
            entered.countDown()
            check(entered.await(5,TimeUnit.SECONDS)){"Independent reads did not overlap"}
            return value
        }
        assertEquals(Triple(1,2,3),seraParallelReads({read(1)},{read(2)},{read(3)}))
    }
}

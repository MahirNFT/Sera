package et.sera.nativeapp

import org.junit.Assert.*
import org.junit.Test

class SeraFeedReconnectPolicyTest{
 private val offline=SeraLinkState(available=false)
 private val online=SeraLinkState(available=true,networkId=1L)
 private val failed=SeraFeedState(refreshing=false,error="Connection failed")
 @Test fun retriesOnlyWhenAConnectionReturnsOrChanges(){
  assertTrue(seraRetryFeedOnReconnect(offline,online,failed))
  assertTrue(seraRetryFeedOnReconnect(online,online.copy(networkId=2),failed))
  assertFalse(seraRetryFeedOnReconnect(online,online,failed))
  assertFalse(seraRetryFeedOnReconnect(online,offline,failed))
 }
 @Test fun noRetryForHealthyBusyOrDeniedRequests(){
  assertFalse(seraRetryFeedOnReconnect(offline,online,failed.copy(error="")))
  assertFalse(seraRetryFeedOnReconnect(offline,online,failed.copy(refreshing=true)))
  assertFalse(seraRetryFeedOnReconnect(offline,online,failed.copy(appending=true)))
  for(status in listOf(401,403,404))assertFalse(seraRetryFeedOnReconnect(offline,online,failed.copy(error="HTTP $status")))
 }
}

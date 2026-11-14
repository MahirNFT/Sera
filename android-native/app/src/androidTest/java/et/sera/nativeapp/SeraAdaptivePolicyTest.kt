package et.sera.nativeapp
import org.junit.Assert.*
import org.junit.Test
class SeraAdaptivePolicyTest{
 @Test fun deviceTiersAndHeapBound(){
   val low=seraAdaptivePolicy(SeraDeviceSignals(lowRam=true,heapMb=64,totalRamMb=2048),SeraAdaptivePreferences())
   assertEquals(SeraDeviceTier.ESSENTIAL,low.tier);assertEquals(0,low.prefetchDistance);assertTrue(low.imageMemoryMb<=12)
   val high=seraAdaptivePolicy(SeraDeviceSignals(heapMb=512,totalRamMb=8192),SeraAdaptivePreferences())
   assertEquals(SeraDeviceTier.PERFORMANCE,high.tier);assertEquals(80,high.imageMemoryMb)
   assertEquals(3,high.prefetchDistance)
 }
 @Test fun pressureOverridesHighTier(){
   val s=SeraDeviceSignals(heapMb=512,totalRamMb=8192)
   for(signal in listOf(s.copy(thermal=3),s.copy(batterySaver=true),s.copy(memoryPressure=true),s.copy(lowStorage=true),s.copy(batteryLow=true))){
     val p=seraAdaptivePolicy(signal,SeraAdaptivePreferences())
     assertTrue(p.constrained);assertTrue(p.reduceMotion);assertEquals(0,p.prefetchDistance);assertEquals(2,p.secondaryMultiplier)
     assertEquals(15,p.textBudgetMb);assertEquals(800,p.decodeMaxPx)
   }
   assertFalse(seraAdaptivePolicy(s,SeraAdaptivePreferences()).constrained)
 }
 @Test fun preferencesAndDecodeAspectRatio(){
   val p=seraAdaptivePolicy(SeraDeviceSignals(),SeraAdaptivePreferences(dataSaver=true,reduceMotion=true))
   assertEquals(480,p.decodeMaxPx);assertTrue(p.reduceMotion)
   assertEquals(480 to 320,seraDecodeBounds(1200,800,480))
   assertEquals(96 to 96,seraDecodeBounds(96,96,480))
 }
 @Test fun fastMeteredLinkIsNotSlow(){
   val link=seraLinkState(true,true,true,10000,10000,5)
   assertTrue(link.available);assertTrue(link.metered);assertFalse(link.constrained)
   assertEquals(2000L,seraSecondarySyncDelay(link.copy(resourceConstrained=true),false,1000L))
   assertEquals(4000L,seraSecondarySyncDelay(link,true,1000L))
 }
}

package et.sera.nativeapp

import org.junit.Assert.*
import org.junit.Test
class SeraThumbnailPolicyTest {
 @Test fun decodedDimensionsRemainBounded(){
  assertTrue(seraThumbnailDimensionsValid(480,480))
  assertTrue(seraThumbnailDimensionsValid(1,480))
  for((w,h) in listOf(0 to 480,480 to -1,481 to 1,1 to 481,Int.MAX_VALUE to Int.MAX_VALUE))
   assertFalse(seraThumbnailDimensionsValid(w,h))
 }
}

package et.sera.nativeapp

import org.junit.Assert.*
import org.junit.Test

class SeraProfilePhotoPolicyTest{
 @Test fun capsNewAvatarWithoutUpscalingOrChangingCover(){
   assertEquals(512,seraProfilePhotoWidth(2400,false))
   assertEquals(128,seraProfilePhotoWidth(128,false))
   assertEquals(1200,seraProfilePhotoWidth(2400,true))
   assertEquals(400,seraProfilePhotoWidth(400,true))
 }
}

package et.sera.nativeapp
import org.junit.Assert.*
import org.junit.Test
class SeraVideoUploadStateTest{
 private val now=100000L
 private val owner="00000000-0000-0000-0000-000000000001"
 private val id="00000000-0000-0000-0000-000000000002"
 private val state=SeraVideoUploadState(owner,id,id+".mp4",10,now+10000,"test")
 @Test fun boundsAndExpiry(){
  assertTrue(state.valid(now))
  assertFalse(state.copy(expiresAt=now).valid(now))
  assertFalse(state.copy(mediaName="../other.mp4").valid(now))
  assertFalse(state.copy(confirmed=11).valid(now))
  assertFalse(state.copy(size=40_000_001).valid(now))
  assertFalse(state.copy(status="published").valid(now))
 }
 @Test fun gateIsClosed(){assertFalse(SERA_NATIVE_VIDEO_UPLOAD_READY)}
}

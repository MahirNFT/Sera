package et.sera.nativeapp
import org.junit.Assert.*
import org.junit.Test
class SeraNativeVideoTransferTest{
 @Test fun trustedCheckpoint(){
  val endpoint=seraNativeTusEndpoint("https://testproject.supabase.co")
  assertEquals("testproject.storage.supabase.co",endpoint.host)
  assertEquals("/storage/v1/upload/resumable/abc",seraNativeTusCheckpoint(endpoint,"/storage/v1/upload/resumable/abc").encodedPath)
  assertTrue(runCatching{seraNativeTusCheckpoint(endpoint,"https://other.example/storage/v1/upload/resumable/abc")}.isFailure)
  assertTrue(runCatching{seraNativeTusCheckpoint(endpoint,"/storage/v1/object/abc")}.isFailure)
 }
 @Test fun offsetBounds(){
  assertEquals(6L,seraNativeTusOffset("6",10))
  assertTrue(runCatching{seraNativeTusOffset("11",10)}.isFailure)
  assertTrue(runCatching{seraNativeTusOffset(null,10)}.isFailure)
  assertTrue(runCatching{seraNativeTusOffset("-1",10)}.isFailure)
 }
}

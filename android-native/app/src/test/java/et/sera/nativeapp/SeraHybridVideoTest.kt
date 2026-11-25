package et.sera.nativeapp
import org.junit.Assert.*
import org.junit.Test
class SeraHybridVideoTest{
 @Test fun publishedFeedNeverRequestsDrafts(){assertEquals("status=eq.published&order=published_at.desc,id.desc",seraHubVideoFilter(false,""))}
 @Test fun libraryBatchesValidateIdsAndPage(){
  val ids=(1..25).map{ "00000000-0000-0000-0000-"+it.toString().padStart(12,'0') }.toSet()+")&status=neq.published"
  assertEquals(20,seraVideoIdBatch(ids,0).size)
  assertEquals(5,seraVideoIdBatch(ids,1).size)
  assertTrue(seraVideoIdBatch(ids,2).isEmpty())
 }
 @Test fun reportedProgressMilestones(){assertEquals(0,reportedVideoMilestone(2,100));assertEquals(1,reportedVideoMilestone(3,100));assertEquals(2,reportedVideoMilestone(50,100));assertEquals(3,reportedVideoMilestone(90,100))}
 @Test fun uploadBoundaries(){assertTrue(seraCreatorVideoValid("video/mp4",40_000_000,120_000));assertFalse(seraCreatorVideoValid("video/mp4",40_000_001,120_000));assertFalse(seraCreatorVideoValid("video/mp4",100,120_001));assertFalse(seraCreatorVideoValid("video/webm",100,1000))}
}

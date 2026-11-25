package et.sera.nativeapp
import org.junit.Assert.*
import org.junit.Test
class SeraHybridVideoTest{
 @Test fun publishedFeedNeverRequestsDrafts(){assertEquals("status=eq.published&order=published_at.desc,id.desc",seraHubVideoFilter(false,""))}
 @Test fun uploadBoundaries(){assertTrue(seraCreatorVideoValid("video/mp4",40_000_000,120_000));assertFalse(seraCreatorVideoValid("video/mp4",40_000_001,120_000));assertFalse(seraCreatorVideoValid("video/mp4",100,120_001));assertFalse(seraCreatorVideoValid("video/webm",100,1000))}
}

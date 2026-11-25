package et.sera.nativeapp
import org.junit.Assert.*
import org.junit.Test
class SeraLearningTest{
 @Test fun chapterBounds(){
  assertTrue(validSeraChapters(listOf(SeraVideoChapter(0,"Intro"),SeraVideoChapter(30,"Main")),60))
  assertFalse(validSeraChapters(listOf(SeraVideoChapter(5,"Intro")),60))
  assertFalse(validSeraChapters(listOf(SeraVideoChapter(0,"Intro"),SeraVideoChapter(60,"End")),60))
  assertFalse(validSeraChapters(listOf(SeraVideoChapter(0,"Intro"),SeraVideoChapter(0,"Again")),60))
  assertEquals("1:05",formatSeraChapterTime(65))
 }
}

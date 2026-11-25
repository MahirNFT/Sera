package et.sera.nativeapp
import org.junit.Assert.*
import org.junit.Test
class SeraCommentMediaPolicyTest{
 @Test fun allowedTypes(){assertEquals(setOf("image/jpeg","image/png","image/webp"),commentMediaTypes("image").toSet());assertEquals(setOf("image/png","image/webp"),commentMediaTypes("sticker").toSet());assertEquals(setOf("image/gif"),commentMediaTypes("gif").toSet());assertTrue(commentMediaTypes("video").isEmpty());assertTrue(commentMediaTypes("audio").isEmpty());assertTrue(commentMediaTypes("document").isEmpty())}
}

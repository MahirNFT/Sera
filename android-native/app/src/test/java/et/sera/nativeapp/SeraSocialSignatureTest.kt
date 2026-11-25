package et.sera.nativeapp
import org.junit.Assert.assertEquals
import org.junit.Test
class SeraSocialSignatureTest {
    @Test fun textSizeBoundaries() {
        assertEquals(24,seraPublishedCopySize("a".repeat(60)))
        assertEquals(18,seraPublishedCopySize("a".repeat(61)))
        assertEquals(18,seraPublishedCopySize("a".repeat(140)))
        assertEquals(16,seraPublishedCopySize("a".repeat(141)))
        assertEquals(18,seraPublishedCopySize("a\nb\nc"))
        assertEquals(24,seraPublishedCopySize("😊".repeat(60)))
    }
}

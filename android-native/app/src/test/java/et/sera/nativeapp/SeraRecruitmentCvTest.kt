package et.sera.nativeapp
import org.junit.Assert.*
import org.junit.Test

class SeraRecruitmentCvTest{
    private val owner="12345678-1234-1234-1234-123456789abc"
    @Test fun onlyCandidatePdfPathIsAccepted(){
        assertTrue(validRecruitmentCvPath(owner,owner+"/cv/example.pdf"))
        assertFalse(validRecruitmentCvPath(owner,owner+"/avatar/example.pdf"))
        assertFalse(validRecruitmentCvPath(owner,owner+"/cv/../example.pdf"))
        assertFalse(validRecruitmentCvPath(owner,owner+"/cv/example.pdf?token=abc"))
        assertFalse(validRecruitmentCvPath(owner,"87654321-1234-1234-1234-123456789abc/cv/example.pdf"))
        assertFalse(validRecruitmentCvPath(owner,owner+"/cv/example.png"))
    }
    @Test fun pdfHeaderAndSizeAreRequired(){
        assertTrue(validRecruitmentCvBytes("%PDF-1.7".toByteArray()))
        assertFalse(validRecruitmentCvBytes("not a PDF".toByteArray()))
        assertFalse(validRecruitmentCvBytes(ByteArray(5*1024*1024+1)))
    }
}

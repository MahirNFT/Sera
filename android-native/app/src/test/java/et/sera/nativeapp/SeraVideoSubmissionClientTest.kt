package et.sera.nativeapp

import org.junit.Assert.*
import org.junit.Test

class SeraVideoSubmissionClientTest{
    @Test fun reservationMustMatchOwnerAndVideo(){
        val owner="aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa"
        val id="bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbbb"
        assertTrue(validVideoReservation(owner,id,"$owner/$id.mp4"))
        assertFalse(validVideoReservation(owner,id,"$id/$id.mp4"))
        assertFalse(validVideoReservation(owner,id,"$owner/$id.mp4/extra"))
        assertFalse(validVideoReservation(owner,"../other","$owner/../other.mp4"))
    }
}

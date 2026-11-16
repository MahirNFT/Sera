package et.sera.nativeapp

import org.junit.Assert.*
import org.junit.Test
import java.time.Instant

class SeraRecruitmentWorkspaceTest {
    @Test fun withdrawalOnlyAvailableForActiveStages() {
        listOf("applied","screened","interview","offer").forEach{assertTrue(recruitmentCanWithdraw(it))}
        listOf("rejected","withdrawn","unknown").forEach{assertFalse(recruitmentCanWithdraw(it))}
    }
    @Test fun interviewResponseRequiresFuturePendingInvitation() {
        val now=Instant.parse("2026-11-16T08:00:00Z")
        assertTrue(recruitmentCanRespond("interview","pending","2026-11-17T10:00:00+03:00",now))
        assertFalse(recruitmentCanRespond("withdrawn","pending","2026-11-17T10:00:00+03:00",now))
        assertFalse(recruitmentCanRespond("interview","accepted","2026-11-17T10:00:00+03:00",now))
        assertFalse(recruitmentCanRespond("interview","pending","2026-11-15T10:00:00+03:00",now))
        assertFalse(recruitmentCanRespond("interview","pending","invalid",now))
    }
}

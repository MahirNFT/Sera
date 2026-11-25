package et.sera.nativeapp

import android.content.Intent
import android.provider.CalendarContract
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Test

class SeraMeetingCalendarTest {
    @Test fun calendarIntentPreservesTitleAndMeetingTimes() {
        val at=Instant.parse("2027-01-01T09:00:00Z")
        val intent=seraMeetingCalendarIntent(SeraMeeting("Project review",at,45))
        assertEquals(Intent.ACTION_INSERT,intent.action)
        assertEquals(CalendarContract.Events.CONTENT_URI,intent.data)
        assertEquals("Project review",intent.getStringExtra(CalendarContract.Events.TITLE))
        assertEquals(at.toEpochMilli(),intent.getLongExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME,-1L))
        assertEquals(at.plusSeconds(2700).toEpochMilli(),intent.getLongExtra(CalendarContract.EXTRA_EVENT_END_TIME,-1L))
    }
}

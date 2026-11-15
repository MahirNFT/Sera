package et.sera.nativeapp

import org.junit.Assert.*
import org.junit.Test

class SeraAutomaticUpdateTest {
    @Test fun firstPartyUpdateStaysInsideSeraDistribution() {
        val universal = "https://sera.hisabtech.com/downloads/sera-android.apk?version=1.0.169"
        val arm64 = "$universal&abi=arm64-v8a"
        assertEquals(universal, seraUpdateDownloadUrl("1.0.169", universal, "arm64-v8a"))
        assertEquals(arm64, seraUpdateDownloadUrl("1.0.169", arm64, "arm64-v8a"))
        assertNull(seraUpdateDownloadUrl("1.0.169", arm64, "x86"))
        assertNull(seraUpdateDownloadUrl("1.0.169", "$arm64&redirect=evil", "arm64-v8a"))
        assertNull(seraUpdateDownloadUrl("1.0.169", universal.replace("https:", "http:"), "arm64-v8a"))
        assertNull(seraUpdateDownloadUrl("1.0.169", universal.replace("sera.hisabtech.com", "evil.com"), "arm64-v8a"))
        assertNull(seraUpdateDownloadUrl("1.0.169", universal.replace("1.0.169", "1.0.170"), "arm64-v8a"))
    }

    @Test fun opensOnlyForVerifiedForegroundUpdate() {
        assertTrue(shouldAutomaticallyOfferSeraInstall(true,false,true,false))
        assertFalse(shouldAutomaticallyOfferSeraInstall(false,false,true,false))
        assertFalse(shouldAutomaticallyOfferSeraInstall(true,true,true,false))
        assertFalse(shouldAutomaticallyOfferSeraInstall(true,false,false,false))
    }
    @Test fun cancelledOrAlreadyOfferedUpdateIsNotAutomaticallyPromptedAgain() {
        assertFalse(shouldAutomaticallyOfferSeraInstall(true,false,true,true))
        assertFalse(shouldAutomaticallyOfferSeraInstall(false,false,true,true))
    }
}

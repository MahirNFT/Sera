package et.sera.nativeapp

import android.content.res.Configuration
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import java.util.Locale

class SeraLanguageEngineTest {
    @Test fun resourcesResolveForAllThreeLocales() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        for ((code, expected) in listOf("en" to "Messages", "am" to "መልዕክቶች", "om" to "Ergaawwan")) {
            val config = Configuration(context.resources.configuration)
            config.setLocale(Locale.forLanguageTag(code))
            val localized = context.createConfigurationContext(config)
            assertEquals(expected, localized.getString(R.string.messages))
            assertEquals("Sera", localized.getString(R.string.app_name))
            val action = localized.getString(R.string.language_activity_like, "Example")
            assertFalse(action.contains("%1"))
            assertEquals(true, action.contains("Example"))
        }
    }
}

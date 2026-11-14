package et.sera.nativeapp

import android.content.res.Configuration
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import androidx.test.core.app.ActivityScenario
import org.junit.Assert.assertSame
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
    @Test fun localeSwitchKeepsMainActivityAlive() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val previous = AppCompatDelegate.getApplicationLocales()
        val scenario = ActivityScenario.launch(MainActivity::class.java)
        try {
            var original: MainActivity? = null
            scenario.onActivity { original = it }
            for ((code, expected) in listOf("am" to "መልዕክቶች", "om" to "Ergaawwan", "en" to "Messages")) {
                scenario.onActivity {
                    AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(code))
                }
                instrumentation.waitForIdleSync()
                // Configuration delivery may be asynchronous on Android 13+.
                val deadline = android.os.SystemClock.elapsedRealtime() + 5000
                var matched = false
                while (!matched && android.os.SystemClock.elapsedRealtime() < deadline) {
                    scenario.onActivity {
                        assertSame(original, it)
                        matched = it.getString(R.string.messages) == expected
                    }
                    if (!matched) Thread.sleep(100)
                }
                assertEquals(true, matched)
            }
        } finally {
            scenario.onActivity { AppCompatDelegate.setApplicationLocales(previous) }
            scenario.close()
        }
    }
}

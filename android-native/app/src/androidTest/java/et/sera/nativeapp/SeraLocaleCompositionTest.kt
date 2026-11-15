package et.sera.nativeapp

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test

/** Exercise the production locale scope and resource lookup in a live composition. */
class SeraLocaleCompositionTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private var previous: String? = null

    @Before fun saveLocale() {
        previous = SeraLocalePreferences.explicit(compose.activity)
        compose.runOnUiThread { SeraLocalePreferences.select(compose.activity, "en") }
    }

    @After fun restoreLocale() {
        compose.runOnUiThread {
            if (previous == null) SeraLocalePreferences.followDevice(compose.activity)
            else SeraLocalePreferences.select(compose.activity, previous!!)
        }
    }

    @Test fun languageUpdatesRenderedTextWithoutRecreatingCompositionOrContext() {
        val original = compose.activity
        compose.setContent {
            SeraLocaleScope {
                val context = LocalContext.current
                var draftCounter by remember { mutableIntStateOf(0) }
                Column {
                    Text(stringResource(R.string.messages))
                    Text("Draft: $draftCounter")
                    Text(if (context === original) "Same activity" else "Changed activity")
                    Button(onClick = { draftCounter++ }) { Text("Edit draft") }
                    for (code in listOf("am", "om", "en")) {
                        Button(onClick = { SeraLocalePreferences.select(context, code) }) { Text(code) }
                    }
                }
            }
        }
        compose.onNodeWithText("Messages").assertExists()
        compose.onNodeWithText("Edit draft").performClick()
        for ((code, text) in listOf("am" to "መልዕክቶች", "om" to "Ergaawwan", "en" to "Messages")) {
            compose.onNodeWithText(code).performClick()
            compose.onNodeWithText(text).assertExists()
            compose.onNodeWithText("Draft: 1").assertExists()
            compose.onNodeWithText("Same activity").assertExists()
        }
    }
}

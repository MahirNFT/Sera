package et.sera.nativeapp

import android.content.Context
import android.content.res.Configuration
import android.content.res.Resources
import android.os.LocaleList
import androidx.annotation.StringRes
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import java.util.Locale

/**
 * Application-owned language preference. Never changes the Android application
 * locale while an activity is running: that API can recreate the activity on
 * Android 13+, discarding the composition and interrupting calls or drafts.
 */
internal object SeraLocalePreferences {
    private const val FILE = "sera_language"
    private const val KEY = "explicit_language"
    private val supported = setOf("en", "am", "om")
    private val change = mutableIntStateOf(0)
    val revision: Int get() = change.intValue

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    fun explicit(context: Context): String? = prefs(context).getString(KEY, null)
        ?.takeIf { it in supported }

    fun resolve(explicit: String?, locales: LocaleList): String {
        if (explicit in supported) return explicit!!
        for (index in 0 until locales.size()) {
            val code = locales[index].language
            if (code in supported) return code
        }
        return "en"
    }

    fun current(context: Context): String =
        resolve(explicit(context), context.resources.configuration.locales)

    // Preserve an existing user's old Android per-app choice when upgrading.
    fun migrateLegacy(context: Context) {
        if (explicit(context) != null) return
        val legacy = AppCompatDelegate.getApplicationLocales().get(0)?.language
        if (legacy in supported) select(context, legacy!!)
    }

    fun select(context: Context, code: String) {
        require(code in supported)
        if (explicit(context) == code) return
        prefs(context).edit().putString(KEY, code).apply()
        change.intValue++
    }

    // Also used to restore a test's previous preference.
    fun followDevice(context: Context) {
        if (explicit(context) == null) return
        prefs(context).edit().remove(KEY).apply()
        change.intValue++
    }

    fun configuration(base: Configuration, code: String): Configuration =
        Configuration(base).apply { setLocales(LocaleList(Locale.forLanguageTag(code))) }

    fun localizedContext(context: Context): Context =
        context.createConfigurationContext(configuration(context.resources.configuration, current(context)))
}

private val LocalSeraResources = compositionLocalOf<Resources?> { null }

/**
 * Only presentation resources/configuration change. The real activity, LocalContext,
 * ViewModels, composition identity, effects and saveable state stay in place.
 */
@Composable
internal fun SeraLocaleScope(content: @Composable () -> Unit) {
    val context = LocalContext.current
    val systemConfig = LocalConfiguration.current
    val revision = SeraLocalePreferences.revision
    val code = remember(context, systemConfig, revision) {
        SeraLocalePreferences.resolve(SeraLocalePreferences.explicit(context), systemConfig.locales)
    }
    val config = remember(systemConfig, code) { SeraLocalePreferences.configuration(systemConfig, code) }
    val resources = remember(context, config) { context.createConfigurationContext(config).resources }
    CompositionLocalProvider(
        LocalConfiguration provides config,
        LocalSeraResources provides resources,
        content = content
    )
}

/** Central resource lookup for Compose 1.7, without overriding LocalContext. */
@Composable
internal fun stringResource(@StringRes id: Int): String =
    (LocalSeraResources.current ?: LocalContext.current.resources).getString(id)

@Composable
internal fun stringResource(@StringRes id: Int, vararg args: Any): String =
    (LocalSeraResources.current ?: LocalContext.current.resources).getString(id, *args)

internal fun Context.seraString(@StringRes id: Int): String =
    SeraLocalePreferences.localizedContext(this).getString(id)

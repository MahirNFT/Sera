package et.sera.nativeapp

import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily

/**
 * Private Benaiah evaluation only. The supplied TTF is intentionally not
 * distributed while its redistribution license is unknown. Debug builders
 * can put a lawfully obtained copy at src/debug/res/font/sera_benaiah.ttf.
 * Release builds retain the verified Sera typography until licensed.
 */
@Composable
internal fun seraLocaleTypography(base: Typography): Typography {
    val context = LocalContext.current
    val language = LocalConfiguration.current.locales[0].language
    if (!BuildConfig.DEBUG || language != "am") return base
    val fontId = remember(context) {
        context.resources.getIdentifier("sera_benaiah", "font", context.packageName)
    }
    if (fontId == 0) return base
    return remember(base, fontId) {
        val family = FontFamily(Font(fontId))
        base.copy(
            displayLarge = base.displayLarge.copy(fontFamily = family),
            displayMedium = base.displayMedium.copy(fontFamily = family),
            displaySmall = base.displaySmall.copy(fontFamily = family),
            headlineLarge = base.headlineLarge.copy(fontFamily = family),
            headlineMedium = base.headlineMedium.copy(fontFamily = family),
            headlineSmall = base.headlineSmall.copy(fontFamily = family),
            titleLarge = base.titleLarge.copy(fontFamily = family),
            titleMedium = base.titleMedium.copy(fontFamily = family),
            titleSmall = base.titleSmall.copy(fontFamily = family),
            bodyLarge = base.bodyLarge.copy(fontFamily = family),
            bodyMedium = base.bodyMedium.copy(fontFamily = family),
            bodySmall = base.bodySmall.copy(fontFamily = family),
            labelLarge = base.labelLarge.copy(fontFamily = family),
            labelMedium = base.labelMedium.copy(fontFamily = family),
            labelSmall = base.labelSmall.copy(fontFamily = family)
        )
    }
}

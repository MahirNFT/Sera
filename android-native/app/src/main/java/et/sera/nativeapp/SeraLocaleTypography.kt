package et.sera.nativeapp

import android.content.Context
import android.net.Uri
import android.graphics.Typeface
import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.security.MessageDigest

/**
 * Benaiah is imported only from a user-selected local file. No font is bundled,
 * uploaded, fetched over the network, or shared with another app.
 * Only the exact reviewed Benaiah TTF is accepted.
 */
internal object SeraBenaiahFont {
    private const val expectedSha = "a7118b786d4a59399cd06691c5e83694c856e59b63a83a988bf8f59f0daf0792"
    private const val expectedSize = 192880
    private val generation = mutableIntStateOf(0)
    val revision: Int get() = generation.intValue
    private fun file(context: Context) = File(context.filesDir, "sera-benaiah.ttf")
    fun installed(context: Context): Boolean = file(context).length() == expectedSize.toLong()
    internal fun matches(bytes: ByteArray): Boolean =
        bytes.size == expectedSize && MessageDigest.getInstance("SHA-256").digest(bytes)
            .joinToString("") { "%02x".format(it.toInt() and 0xff) } == expectedSha

    suspend fun install(context: Context, uri: Uri): Boolean {
        val ok = withContext(Dispatchers.IO) {
            runCatching {
                val bytes = context.contentResolver.openInputStream(uri)?.use { input ->
                    val out = java.io.ByteArrayOutputStream(expectedSize)
                    val buffer = ByteArray(8192)
                    var total = 0
                    while (true) {
                        val count = input.read(buffer)
                        if (count < 0) break
                        if (count == 0) continue
                        total += count
                        require(total <= expectedSize)
                        out.write(buffer, 0, count)
                    }
                    out.toByteArray()
                } ?: return@runCatching false
                if (!matches(bytes)) return@runCatching false
                val temp = File.createTempFile("sera-font-", ".tmp", context.filesDir)
                try {
                    temp.writeBytes(bytes)
                    Typeface.createFromFile(temp)
                    temp.renameTo(file(context))
                } finally { temp.delete() }
            }.getOrDefault(false)
        }
        if (ok) generation.intValue++
        return ok
    }

    suspend fun remove(context: Context) {
        withContext(Dispatchers.IO) { file(context).delete() }
        generation.intValue++
    }

    fun load(context: Context): Typeface? = runCatching {
        val font = file(context)
        if (font.length() != expectedSize.toLong() || !matches(font.readBytes())) null
        else Typeface.createFromFile(font)
    }.getOrNull()
}

@Composable
internal fun seraLocaleTypography(base: Typography): Typography {
    val context = LocalContext.current
    val language = LocalConfiguration.current.locales[0].language
    val revision = SeraBenaiahFont.revision
    val imported by produceState<Typeface?>(null, context, language, revision) {
        value = if (language == "am") withContext(Dispatchers.IO) {
            SeraBenaiahFont.load(context.applicationContext)
        } else null
    }
    if (language != "am") return base
    val debugFontId = remember(context) {
        if (BuildConfig.DEBUG) context.resources.getIdentifier("sera_benaiah", "font", context.packageName) else 0
    }
    val family = remember(imported, debugFontId) {
        imported?.let { FontFamily(it) } ?: if (debugFontId != 0) FontFamily(Font(debugFontId)) else null
    } ?: return base
    return remember(base, family) {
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

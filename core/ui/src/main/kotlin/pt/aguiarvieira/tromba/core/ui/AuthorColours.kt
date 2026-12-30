package pt.aguiarvieira.tromba.core.ui

import android.util.LruCache
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.compose.LocalPlatformContext
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.toBitmap
import com.materialkolor.hct.Hct
import com.materialkolor.quantize.QuantizerCelebi
import com.materialkolor.scheme.SchemeTonalSpot
import com.materialkolor.score.Score
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * A colour scheme made from the author's picture, the way Android makes one from the wallpaper. Null while it is being
 * made, and for pictures without a colour to speak of, such as grey ones.
 *
 * Everything slow happens once per picture and off the main thread: a small copy of the picture, its main colour, and
 * the scheme. Lists that scroll back to an author get the scheme at once.
 */
@Composable
internal fun rememberAuthorColours(avatarUrl: String?): ColorScheme? {
    val base = MaterialTheme.colorScheme
    val dark = base.surface.luminance() < HALF
    val context = LocalPlatformContext.current
    var scheme by remember(avatarUrl, dark) { mutableStateOf(avatarUrl?.let { schemes[key(it, dark)] }) }
    if (avatarUrl != null && scheme == null) {
        LaunchedEffect(avatarUrl, dark) { scheme = authorScheme(context, avatarUrl, dark, base) }
    }
    return scheme
}

private suspend fun authorScheme(
    context: PlatformContext,
    url: String,
    dark: Boolean,
    base: ColorScheme
): ColorScheme? = withContext(Dispatchers.Default) {
    val seed = seeds[url] ?: seedOf(context, url)?.also { seeds.put(url, it) } ?: return@withContext null
    if (seed == NO_COLOUR) return@withContext null
    base.from(SchemeTonalSpot(Hct.fromInt(seed), dark, 0.0)).also { schemes.put(key(url, dark), it) }
}

/** @return [NO_COLOUR] for a picture that has none worth using, null if it could not be loaded. */
private suspend fun seedOf(context: PlatformContext, url: String): Int? {
    val request = ImageRequest.Builder(context).data(url).size(SAMPLE_SIZE).allowHardware(false).build()
    val result = SingletonImageLoader.get(context).execute(request) as? SuccessResult ?: return null
    val bitmap = result.image.toBitmap()
    val pixels = IntArray(bitmap.width * bitmap.height)
    bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
    val colours = QuantizerCelebi.quantize(pixels, MAX_COLOURS)
    return Score.score(colours, desired = 1, fallbackColorArgb = null).firstOrNull() ?: NO_COLOUR
}

/** Posts sit on the scheme's surface, tinted towards its container colour so that the author's colour shows. */
private fun ColorScheme.from(scheme: SchemeTonalSpot): ColorScheme {
    fun c(argb: Int) = Color(argb)
    val tinted = lerp(c(scheme.surfaceContainerLow), c(scheme.primaryContainer), TINT)
    return copy(
        primary = c(scheme.primary),
        onPrimary = c(scheme.onPrimary),
        primaryContainer = c(scheme.primaryContainer),
        onPrimaryContainer = c(scheme.onPrimaryContainer),
        inversePrimary = c(scheme.inversePrimary),
        secondary = c(scheme.secondary),
        onSecondary = c(scheme.onSecondary),
        secondaryContainer = c(scheme.secondaryContainer),
        onSecondaryContainer = c(scheme.onSecondaryContainer),
        tertiary = c(scheme.tertiary),
        onTertiary = c(scheme.onTertiary),
        tertiaryContainer = c(scheme.tertiaryContainer),
        onTertiaryContainer = c(scheme.onTertiaryContainer),
        surface = tinted,
        onSurface = c(scheme.onSurface),
        surfaceVariant = c(scheme.surfaceVariant),
        onSurfaceVariant = c(scheme.onSurfaceVariant),
        surfaceTint = c(scheme.surfaceTint),
        outline = c(scheme.outline),
        outlineVariant = c(scheme.outlineVariant),
        surfaceBright = c(scheme.surfaceBright),
        surfaceContainerLowest = c(scheme.surfaceContainerLowest),
        surfaceContainerLow = c(scheme.surfaceContainerLow),
        surfaceContainer = c(scheme.surfaceContainer),
        surfaceContainerHigh = c(scheme.surfaceContainerHigh),
        surfaceContainerHighest = c(scheme.surfaceContainerHighest)
    )
}

private fun key(url: String, dark: Boolean) = if (dark) "dark:$url" else "light:$url"

/** The main colour of each picture, by address. */
private val seeds = LruCache<String, Int>(512)
private val schemes = LruCache<String, ColorScheme>(128)

/** Not a colour Score can return: those are opaque. */
private const val NO_COLOUR = 0
private const val SAMPLE_SIZE = 64
private const val MAX_COLOURS = 128
private const val TINT = 0.4f
private const val HALF = 0.5f

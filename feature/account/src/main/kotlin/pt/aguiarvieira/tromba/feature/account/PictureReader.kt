package pt.aguiarvieira.tromba.feature.account

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import java.io.File
import java.io.IOException
import kotlin.math.max
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import pt.aguiarvieira.tromba.backend.api.Upload
import pt.aguiarvieira.tromba.core.model.ProfilePicture

/** Turns what the photo picker returned into a picture that servers take for a profile. */
internal class PictureReader(private val context: Context) {
    /**
     * Scales it down to what servers keep anyway, which also makes it quick to send, and saves it as JPEG.
     *
     * @throws IOException when the file cannot be read or understood.
     */
    suspend fun read(uri: Uri, picture: ProfilePicture): Upload = withContext(Dispatchers.IO) {
        val longest = when (picture) {
            ProfilePicture.Avatar -> AVATAR_SIZE
            ProfilePicture.Header -> HEADER_SIZE
        }
        val bitmap = try {
            ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, uri)) { decoder, info, _ ->
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                val size = info.size
                val scale = longest.toFloat() / max(size.width, size.height)
                if (scale < 1) {
                    decoder.setTargetSize((size.width * scale).roundToInt(), (size.height * scale).roundToInt())
                }
            }
        } catch (e: SecurityException) {
            throw IOException(e)
        }
        val file = File.createTempFile("profile", ".jpg", context.cacheDir)
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, it) }
        bitmap.recycle()
        Upload("${picture.name.lowercase()}.jpg", "image/jpeg", file.length(), onDone = { file.delete() }) {
            file.inputStream()
        }
    }

    private companion object {
        const val AVATAR_SIZE = 800
        const val HEADER_SIZE = 1_500
        const val JPEG_QUALITY = 90
    }
}

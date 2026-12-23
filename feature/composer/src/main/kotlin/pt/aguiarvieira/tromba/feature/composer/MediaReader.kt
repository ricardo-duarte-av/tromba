package pt.aguiarvieira.tromba.feature.composer

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import android.provider.OpenableColumns
import java.io.File
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import pt.aguiarvieira.tromba.backend.api.Upload

/** Reads what the photo picker returned. */
internal class MediaReader(private val context: Context) {
    /** @throws IOException when the file cannot be read or understood. */
    suspend fun read(uri: Uri): Upload = withContext(Dispatchers.IO) {
        ifAllowed { open(uri) }
    }

    /** Access can be gone when the file comes from a draft. */
    private inline fun <T> ifAllowed(read: () -> T): T = try {
        read()
    } catch (e: SecurityException) {
        throw IOException(e)
    }

    private fun open(uri: Uri): Upload {
        val resolver = context.contentResolver
        val type = resolver.getType(uri) ?: "application/octet-stream"
        if (type.startsWith("image/") && type !in ACCEPTED_IMAGES) return convert(uri)
        val (name, size) = resolver.query(uri, null, null, null, null)?.use { row ->
            if (!row.moveToFirst()) return@use null
            val name = row.getColumnIndex(OpenableColumns.DISPLAY_NAME).takeIf { it >= 0 }?.let(row::getString)
            val size = row.getColumnIndex(OpenableColumns.SIZE).takeIf { it >= 0 && !row.isNull(it) }?.let(row::getLong)
            name to size
        } ?: (null to null)
        return Upload(name ?: "media", type, size?.takeIf { it > 0 }) {
            ifAllowed { resolver.openInputStream(uri) } ?: throw IOException("Cannot read $uri")
        }
    }

    /** Keeps a picked file readable after the app restarts, for drafts. */
    fun keepAccess(uri: Uri) = try {
        context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
    } catch (_: SecurityException) {
        // Not every picker allows it. The file can still be used until the app ends.
    }

    suspend fun releaseAllBut(uris: Set<String>) = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        resolver.persistedUriPermissions.map { it.uri }.filter { it.toString() !in uris }.forEach {
            resolver.releasePersistableUriPermission(it, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    /** Many cameras save HEIC or AVIF, which most servers refuse. */
    private fun convert(uri: Uri): Upload {
        val bitmap = ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, uri)) {
                decoder,
                _,
                _
            ->
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        }
        val file = File.createTempFile("upload", ".jpg", context.cacheDir)
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, it) }
        bitmap.recycle()
        return Upload("picture.jpg", "image/jpeg", file.length(), onDone = { file.delete() }) { file.inputStream() }
    }

    private companion object {
        val ACCEPTED_IMAGES = setOf("image/jpeg", "image/png", "image/gif", "image/webp")
        const val JPEG_QUALITY = 92
    }
}

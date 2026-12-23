package pt.aguiarvieira.tromba.core.ui

import android.graphics.Bitmap
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.withSign

private const val SIZE = 20
private const val DIGITS = "0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz#$%*+,-.:;=?@[]^_{|}~"

/** Decodes a [blurhash](https://blurha.sh) into a tiny bitmap meant to be scaled up. Null when it is malformed. */
internal fun decodeBlurhash(hash: String): ImageBitmap? {
    val values = IntArray(hash.length) { DIGITS.indexOf(hash[it]) }
    if (values.size < 6 || values.any { it < 0 }) return null
    fun decode(from: Int, to: Int) = (from until to).fold(0) { value, index -> value * 83 + values[index] }

    val columns = values[0] % 9 + 1
    val rows = values[0] / 9 + 1
    if (values.size != 4 + 2 * columns * rows) return null
    val maximum = (values[1] + 1) / 166f

    val colors = Array(columns * rows) { index ->
        if (index == 0) {
            val average = decode(2, 6)
            FloatArray(3) { channel -> toLinear(average shr (16 - 8 * channel) and 0xFF) }
        } else {
            val value = decode(4 + index * 2, 6 + index * 2)
            val quantised = intArrayOf(value / 361, value / 19 % 19, value % 19)
            FloatArray(3) { channel -> signedSquare((quantised[channel] - 9) / 9f) * maximum }
        }
    }

    val horizontal = Array(columns) { i -> FloatArray(SIZE) { cos(PI * it * i / SIZE).toFloat() } }
    val vertical = Array(rows) { j -> FloatArray(SIZE) { cos(PI * it * j / SIZE).toFloat() } }
    val pixels = IntArray(SIZE * SIZE) { pixel ->
        val x = pixel % SIZE
        val y = pixel / SIZE
        var argb = 0xFF
        for (channel in 0 until 3) {
            var sum = 0f
            for (j in 0 until rows) {
                for (i in 0 until columns) {
                    sum += colors[j * columns + i][channel] * horizontal[i][x] * vertical[j][y]
                }
            }
            argb = argb shl 8 or toSrgb(sum)
        }
        argb
    }
    return Bitmap.createBitmap(pixels, SIZE, SIZE, Bitmap.Config.ARGB_8888).asImageBitmap()
}

private fun signedSquare(value: Float) = (abs(value) * abs(value)).withSign(value)

private fun toLinear(value: Int): Float {
    val v = value / 255f
    return if (v <= 0.04045f) v / 12.92f else ((v + 0.055f) / 1.055f).pow(2.4f)
}

private fun toSrgb(value: Float): Int {
    val v = value.coerceIn(0f, 1f)
    val srgb = if (v <= 0.0031308f) v * 12.92f else 1.055f * v.pow(1 / 2.4f) - 0.055f
    return (srgb * 255 + 0.5f).toInt()
}

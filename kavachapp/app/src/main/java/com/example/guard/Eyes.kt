package com.example.guard

import android.graphics.Bitmap
import android.graphics.Rect
import androidx.core.graphics.scale
import com.google.android.gms.tasks.Task
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.devanagari.DevanagariTextRecognizerOptions
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

// Something that can be read in a picture, and where it is.
class Printed(val text: String, val at: Rect, val code: Boolean = false)

// Reads the printed words (English and Nepali) and QR codes in a picture, on the phone and
// without the internet.
fun interface Eyes {
    suspend fun read(picture: Bitmap): List<Printed>
    fun close() {}

    // Reads a copy that is at most 720 dots wide, which is much faster, and says where things
    // are in the original.
    suspend fun readSmall(picture: Bitmap): List<Printed> {
        val part = 720f / minOf(picture.width, picture.height)
        if (part >= 1) return read(picture)
        val small = picture.scale((picture.width * part).toInt(), (picture.height * part).toInt())
        try {
            return read(small).map { Printed(it.text, Rect((it.at.left / part).toInt(), (it.at.top / part).toInt(), (it.at.right / part).toInt(), (it.at.bottom / part).toInt()), it.code) }
        } finally {
            small.recycle()
        }
    }
}

class PhoneEyes : Eyes {
    private val words = lazy { TextRecognition.getClient(DevanagariTextRecognizerOptions.Builder().build()) }
    private val codes = lazy { BarcodeScanning.getClient() }

    private suspend fun <V> Task<V>.orNull(): V? = suspendCancellableCoroutine { next -> addOnCompleteListener { next.resume(if (it.isSuccessful) it.result else null) } }

    override suspend fun read(picture: Bitmap) = read(InputImage.fromBitmap(picture, 0))

    suspend fun read(image: InputImage): List<Printed> {
        val lines = words.value.process(image).orNull()?.textBlocks.orEmpty().flatMap { it.lines }.map { Printed(it.text, it.boundingBox ?: Rect()) }
        val found = codes.value.process(image).orNull().orEmpty().mapNotNull { code -> code.rawValue?.let { Printed(it, code.boundingBox ?: Rect(), code = true) } }
        return found + lines
    }

    // Tries again to find a QR code: the middle of the picture larger, then in hard black and
    // white, then turned light for dark.
    suspend fun hardCodes(context: android.content.Context, picture: android.net.Uri): List<Printed> {
        val whole = runCatching {
            val size = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(picture)?.use { android.graphics.BitmapFactory.decodeStream(it, null, size) }
            var step = 1
            while (maxOf(size.outWidth, size.outHeight) / step > 2600) step *= 2
            context.contentResolver.openInputStream(picture)?.use { android.graphics.BitmapFactory.decodeStream(it, null, android.graphics.BitmapFactory.Options().apply { inSampleSize = step }) }
        }.getOrNull() ?: return emptyList()
        for (view in hardViews(whole)) {
            val found = codes.value.process(InputImage.fromBitmap(view, 0)).orNull().orEmpty().mapNotNull { code -> code.rawValue?.let { Printed(it, Rect(), code = true) } }
            if (found.isNotEmpty()) return found
        }
        return emptyList()
    }

    override fun close() {
        if (words.isInitialized()) words.value.close()
        if (codes.isInitialized()) codes.value.close()
    }
}

// Other ways to look at a photo of a QR code. Made one after the other, so that an easy one
// costs little.
internal fun hardViews(whole: Bitmap): Sequence<Bitmap> = sequence {
    fun drawn(from: Rect, contrast: Float, turn: Boolean): Bitmap {
        val side = maxOf(from.width(), from.height())
        val scale = (1400f / side).coerceIn(.5f, 3f)
        val edge = 60
        val out = Bitmap.createBitmap((from.width() * scale).toInt() + 2 * edge, (from.height() * scale).toInt() + 2 * edge, Bitmap.Config.ARGB_8888)
        val canvas = android.graphics.Canvas(out)
        canvas.drawColor(android.graphics.Color.WHITE) // A code needs a quiet edge around it.
        val c = if (turn) -contrast else contrast
        val move = if (turn) 127.5f * (1 + contrast) else 127.5f * (1 - contrast)
        val r = .299f * c; val g = .587f * c; val b = .114f * c
        val paint = android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG).apply {
            colorFilter = android.graphics.ColorMatrixColorFilter(floatArrayOf(r, g, b, 0f, move, r, g, b, 0f, move, r, g, b, 0f, move, 0f, 0f, 0f, 1f, 0f))
        }
        canvas.drawBitmap(whole, from, Rect(edge, edge, out.width - edge, out.height - edge), paint)
        return out
    }
    val all = Rect(0, 0, whole.width, whole.height)
    val middle = Rect(whole.width / 6, whole.height / 6, whole.width * 5 / 6, whole.height * 5 / 6)
    yield(drawn(all, 1.8f, false))
    yield(drawn(middle, 1f, false))
    yield(drawn(middle, 2.6f, false))
    yield(drawn(all, 1.4f, true))
}

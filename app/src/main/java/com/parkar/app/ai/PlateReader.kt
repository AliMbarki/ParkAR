package com.parkar.app.ai

import android.graphics.Bitmap
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Licence-plate reading with ML Kit Text Recognition (Latin script, on-device model bundled in the app).
 * Moroccan plates have an Arabic letter in the middle that the Latin model can't read, which is why
 * [PlateMatcher] compares digits only.
 */
class PlateReader : AutoCloseable {

    private val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)

    /** Returns all text found in the bitmap (lines separated by '\n'). */
    suspend fun readText(bitmap: Bitmap): String = suspendCancellableCoroutine { cont ->
        recognizer.process(InputImage.fromBitmap(bitmap, 0))
            .addOnSuccessListener { text -> cont.resume(text.text) }
            .addOnFailureListener { e -> cont.resumeWithException(e) }
    }

    /**
     * Best plate candidate in a photo: the text line containing the most digits
     * (used by "Scan the plate" on the save screen). Null if no digits were read.
     */
    suspend fun readPlate(bitmap: Bitmap): String? =
        readText(bitmap).lines()
            .map { it.trim() }
            .filter { line -> line.count { it.isDigit() } >= 3 }
            .maxByOrNull { line -> line.count { it.isDigit() } }

    override fun close() = recognizer.close()
}

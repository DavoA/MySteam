package com.davoa.mysteam.ui.search

import android.graphics.Bitmap
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions

/** Reads the most prominent line of text in a photo — usually the game's title. */
object TitleScanner {
    fun read(bitmap: Bitmap, onResult: (String?) -> Unit) {
        val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        recognizer.process(InputImage.fromBitmap(bitmap, 0))
            .addOnSuccessListener { text ->
                val best = text.textBlocks
                    .flatMap { it.lines }
                    .filter { line -> line.text.count { it.isLetter() } >= 3 }
                    .maxByOrNull { (it.boundingBox?.height() ?: 0) * 10 + it.text.length }
                onResult(best?.text?.trim())
                recognizer.close()
            }
            .addOnFailureListener {
                onResult(null)
                recognizer.close()
            }
    }
}

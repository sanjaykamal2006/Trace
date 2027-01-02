package com.jason.trace.ocr

import android.content.Context
import android.net.Uri
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import com.jason.trace.core.ParsedReceiptOcr
import com.jason.trace.core.ReceiptOcrParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume

/**
 * 100% offline ML Kit Latin OCR runner for receipts & UPI payment screenshots.
 */
object ReceiptOcrHelper {

    suspend fun scanUri(context: Context, uri: Uri): ParsedReceiptOcr? =
        withContext(Dispatchers.IO) {
            val inputImage = runCatching { InputImage.fromFilePath(context, uri) }.getOrNull()
                ?: return@withContext null
            val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
            val recognizedText = suspendCancellableCoroutine<String?> { cont ->
                recognizer.process(inputImage)
                    .addOnSuccessListener { result ->
                        if (cont.isActive) cont.resume(result.text)
                    }
                    .addOnFailureListener {
                        if (cont.isActive) cont.resume(null)
                    }
            }
            runCatching { recognizer.close() }
            if (recognizedText.isNullOrBlank()) return@withContext null
            ReceiptOcrParser.parse(recognizedText)
        }
}

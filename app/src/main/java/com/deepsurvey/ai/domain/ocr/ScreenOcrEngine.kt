package com.deepsurvey.ai.domain.ocr

import android.graphics.Bitmap
import android.graphics.Rect
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.Text
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.tasks.await

data class OcrBlock(
    val text: String,
    val boundingBox: Rect?
)

data class ExtractedSurveyScreen(
    val rawText: String,
    val question: String,
    val options: List<String>,
    val blocks: List<OcrBlock>,
    val hasCaptchaOrAntiBot: Boolean
)

class ScreenOcrEngine {

    private val recognizer by lazy {
        TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    }

    suspend fun recognizeBitmap(bitmap: Bitmap): Result<ExtractedSurveyScreen> {
        return runCatching {
            val image = InputImage.fromBitmap(bitmap, 0)
            val result: Text = recognizer.process(image).await()
            parseRecognizedText(result)
        }
    }

    fun parseRecognizedText(result: Text): ExtractedSurveyScreen {
        val blocks = result.textBlocks.map { block ->
            OcrBlock(
                text = block.text.trim(),
                boundingBox = block.boundingBox
            )
        }.filter { it.text.isNotBlank() }

        val rawText = result.text.trim()
        val lower = rawText.lowercase()
        val hasCaptcha = CAPTCHA_KEYWORDS.any { lower.contains(it) }

        val questionBlock = blocks.firstOrNull { it.text.contains("?") }
            ?: blocks.firstOrNull()

        val question = questionBlock?.text.orEmpty()
        val options = blocks
            .filter { it != questionBlock }
            .map { it.text }
            .filter { text ->
                val l = text.lowercase()
                l !in NAVIGATION_LABELS && text.length in 1..120
            }

        return ExtractedSurveyScreen(
            rawText = rawText,
            question = question,
            options = options,
            blocks = blocks,
            hasCaptchaOrAntiBot = hasCaptcha
        )
    }

    fun close() {
        recognizer.close()
    }

    companion object {
        private val CAPTCHA_KEYWORDS = listOf(
            "verify you are human",
            "i am not a robot",
            "i'm not a robot",
            "recaptcha",
            "hcaptcha",
            "cloudflare",
            "complete the security check"
        )

        private val NAVIGATION_LABELS = setOf(
            "next", "continue", "submit", "back", "previous", "skip", "done"
        )
    }
}

package com.tongdian.bijia.ocr

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.Text
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.TextRecognizer
import com.google.mlkit.vision.text.chinese.ChineseTextRecognizerOptions
import com.tongdian.bijia.core.parse.RowGrouper
import com.tongdian.bijia.core.parse.TextLine
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

data class OcrResult(
    val lines: List<TextLine>,
    val rawText: String,
) {
    fun rows(): List<List<TextLine>> = RowGrouper.group(lines)
}

/**
 * 本地中文 OCR（ML Kit 自带中文模型，完全离线）。
 * 只负责把图片变成「带坐标的文本行」，怎么解读交给 core/parse。
 *
 * 两条输入通道：
 *  - 相册里的截图（Uri）
 *  - 无障碍服务实时截的屏（Bitmap）—— 淘宝闪购那种自绘容器读不到文字节点，只能走这条
 */
class OcrEngine(private val context: Context) {

    private var recognizer: TextRecognizer? = null

    private fun client(): TextRecognizer =
        recognizer ?: TextRecognition
            .getClient(ChineseTextRecognizerOptions.Builder().build())
            .also { recognizer = it }

    suspend fun recognize(uri: Uri): OcrResult {
        val image = InputImage.fromFilePath(context, uri)
        return buildResult(awaitText(image))
    }

    suspend fun recognizeBitmap(bitmap: Bitmap): OcrResult {
        val image = InputImage.fromBitmap(bitmap, 0)
        return buildResult(awaitText(image))
    }

    private suspend fun awaitText(image: InputImage): Text = suspendCancellableCoroutine { cont ->
        client().process(image)
            .addOnSuccessListener { result ->
                if (cont.isActive) cont.resume(result)
            }
            .addOnFailureListener { e ->
                if (cont.isActive) cont.resumeWithException(e)
            }
    }

    private fun buildResult(text: Text): OcrResult {
        val lines = ArrayList<TextLine>()
        for (block in text.textBlocks) {
            for (line in block.lines) {
                val box = line.boundingBox ?: continue
                lines.add(
                    TextLine(
                        text = line.text,
                        left = box.left.toFloat(),
                        top = box.top.toFloat(),
                        right = box.right.toFloat(),
                        bottom = box.bottom.toFloat(),
                    )
                )
            }
        }
        return OcrResult(lines, text.text)
    }

    fun close() {
        runCatching { recognizer?.close() }
        recognizer = null
    }
}

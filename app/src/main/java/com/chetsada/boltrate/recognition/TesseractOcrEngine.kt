package com.chetsada.boltrate.recognition

import android.content.Context
import android.graphics.Bitmap
import com.googlecode.tesseract.android.TessBaseAPI
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class TesseractOcrEngine(context: Context) : AutoCloseable {
    private val appContext = context.applicationContext
    private val lock = Any()
    private var api: TessBaseAPI? = null
    private var closed = false

    suspend fun prepare() = withContext(Dispatchers.Default) {
        synchronized(lock) { requireApi() }
    }

    suspend fun recognize(bitmap: Bitmap): List<OcrElement> = withContext(Dispatchers.Default) {
        synchronized(lock) {
            val tess = requireApi()
            val cropTop = (bitmap.height * CARD_CROP_TOP).toInt().coerceIn(0, bitmap.height - 1)
            val cropBottom = (bitmap.height * CARD_CROP_BOTTOM).toInt().coerceIn(cropTop + 1, bitmap.height)
            val crop = Bitmap.createBitmap(bitmap, 0, cropTop, bitmap.width, cropBottom - cropTop)
            try {
                tess.setPageSegMode(TessBaseAPI.PageSegMode.PSM_SPARSE_TEXT)
                tess.setImage(crop)
                if (tess.utF8Text.isNullOrBlank()) return@synchronized emptyList()

                val iterator = tess.resultIterator ?: return@synchronized emptyList()
                val level = TessBaseAPI.PageIteratorLevel.RIL_TEXTLINE
                val width = bitmap.width.toFloat().coerceAtLeast(1f)
                val height = bitmap.height.toFloat().coerceAtLeast(1f)
                buildList {
                    iterator.begin()
                    do {
                        val text = iterator.getUTF8Text(level)?.trim().orEmpty()
                        val box = iterator.getBoundingRect(level)
                        if (text.isNotEmpty() && box.width() > 0 && box.height() > 0) {
                            add(
                                OcrElement(
                                    text = text,
                                    bounds = NormalizedRect(
                                        left = (box.left / width).coerceIn(0f, 1f),
                                        top = ((box.top + cropTop) / height).coerceIn(0f, 1f),
                                        right = (box.right / width).coerceIn(0f, 1f),
                                        bottom = ((box.bottom + cropTop) / height).coerceIn(0f, 1f),
                                    ),
                                    confidence = (iterator.confidence(level) / 100f).coerceIn(0f, 1f),
                                ),
                            )
                        }
                    } while (iterator.next(level))
                }
            } finally {
                tess.clear()
                crop.recycle()
            }
        }
    }

    override fun close() {
        synchronized(lock) {
            closed = true
            api?.recycle()
            api = null
        }
    }

    private fun requireApi(): TessBaseAPI {
        check(!closed) { "Tesseract OCR engine is closed" }
        api?.let { return it }

        val dataRoot = File(appContext.filesDir, MODEL_DIRECTORY)
        val tessdata = File(dataRoot, "tessdata").apply { mkdirs() }
        MODEL_FILES.forEach { fileName ->
            val target = File(tessdata, fileName)
            if (!target.isFile || target.length() == 0L) {
                appContext.assets.open("tessdata/$fileName").use { input ->
                    target.outputStream().use(input::copyTo)
                }
            }
        }

        return TessBaseAPI().also { created ->
            check(created.init(dataRoot.absolutePath, LANGUAGES, TessBaseAPI.OEM_LSTM_ONLY)) {
                "Unable to initialize Thai OCR"
            }
            api = created
        }
    }

    private companion object {
        const val CARD_CROP_TOP = .48f
        const val CARD_CROP_BOTTOM = .96f
        const val MODEL_DIRECTORY = "tesseract-fast-v1"
        const val LANGUAGES = "eng"
        val MODEL_FILES = listOf("eng.traineddata")
    }
}

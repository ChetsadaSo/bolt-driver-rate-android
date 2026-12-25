package com.chetsada.boltrate.capture

import android.content.Context
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.graphics.Rect
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.Image
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.os.SystemClock
import android.view.WindowManager

class ProjectionFrameSource(
    context: Context,
    private val mediaProjection: MediaProjection,
) : AutoCloseable {
    private val appContext = context.applicationContext
    private val windowManager = appContext.getSystemService(WindowManager::class.java)
    private val imageThread = HandlerThread("driver-rate-capture").apply { start() }
    private val imageHandler = Handler(imageThread.looper)
    private val mainHandler = Handler(Looper.getMainLooper())
    private val pendingRequest = PendingFrameRequest<Bitmap>(FRAME_TIMEOUT_MILLIS)
    private val latestFrames = LatestFrameStore<Bitmap> { frame ->
        if (!frame.isRecycled) frame.recycle()
    }
    private val frameTimeout = Runnable {
        pendingRequest.expire(SystemClock.uptimeMillis())?.invoke(null)
    }
    private val cachedFrameFallback = Runnable {
        val cached = latestFrames.snapshot { frame ->
            frame.copy(frame.config ?: Bitmap.Config.ARGB_8888, false)
        } ?: return@Runnable
        if (pendingRequest.deliverIfUsable(cached) { true }) {
            imageHandler.removeCallbacks(frameTimeout)
        } else {
            cached.recycle()
        }
    }
    private var imageReader: ImageReader
    private val virtualDisplay: VirtualDisplay
    private val surfaceSize: CaptureSurfaceSize

    init {
        val bounds = displayBounds()
        surfaceSize = CaptureSurfaceSize(bounds.width(), bounds.height())
        imageReader = createReader(surfaceSize.width, surfaceSize.height)
        virtualDisplay = requireNotNull(
            mediaProjection.createVirtualDisplay(
                VIRTUAL_DISPLAY_NAME,
                surfaceSize.width,
                surfaceSize.height,
                appContext.resources.configuration.densityDpi,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
                imageReader.surface,
                null,
                imageHandler,
            ),
        ) { "Unable to create screen capture display" }
    }

    fun captureNextFrame(onArmed: () -> Unit, callback: (Bitmap?) -> Unit) {
        imageHandler.post {
            if (!pendingRequest.start(SystemClock.uptimeMillis(), callback)) {
                callback(null)
            } else {
                mainHandler.post(onArmed)
                imageHandler.postDelayed(cachedFrameFallback, CACHED_FRAME_DELAY_MILLIS)
                imageHandler.postDelayed(frameTimeout, FRAME_TIMEOUT_MILLIS)
            }
        }
    }

    fun resizeToCurrentDisplay() {
        val bounds = displayBounds()
        resize(bounds.width(), bounds.height())
    }

    fun resize(width: Int, height: Int) {
        imageHandler.post {
            if (!surfaceSize.update(width, height)) return@post
            latestFrames.clear()
            val oldReader = imageReader
            val newReader = createReader(surfaceSize.width, surfaceSize.height)
            virtualDisplay.resize(
                surfaceSize.width,
                surfaceSize.height,
                appContext.resources.configuration.densityDpi,
            )
            virtualDisplay.surface = newReader.surface
            imageReader = newReader
            oldReader.setOnImageAvailableListener(null, null)
            oldReader.close()
        }
    }

    override fun close() {
        imageHandler.removeCallbacks(frameTimeout)
        imageHandler.removeCallbacks(cachedFrameFallback)
        pendingRequest.cancel()
        latestFrames.clear()
        virtualDisplay.release()
        imageReader.setOnImageAvailableListener(null, null)
        imageReader.close()
        imageThread.quitSafely()
    }

    private fun createReader(width: Int, height: Int): ImageReader =
        ImageReader.newInstance(width, height, PixelFormat.RGBA_8888, MAX_IMAGES).also { reader ->
            reader.setOnImageAvailableListener({ source -> onImageAvailable(source) }, imageHandler)
        }

    private fun onImageAvailable(source: ImageReader) {
        val image = source.acquireLatestImage() ?: return
        val bitmap = runCatching { image.toBitmap() }.getOrNull()
        image.close()
        if (bitmap == null) return

        if (isProbablyBlank(bitmap)) {
            bitmap.recycle()
            return
        }

        if (!pendingRequest.isPending) {
            latestFrames.replace(bitmap)
            return
        }

        runCatching { bitmap.copy(bitmap.config ?: Bitmap.Config.ARGB_8888, false) }
            .getOrNull()
            ?.let(latestFrames::replace)
        if (pendingRequest.deliverIfUsable(bitmap) { true }) {
            imageHandler.removeCallbacks(frameTimeout)
            imageHandler.removeCallbacks(cachedFrameFallback)
        } else {
            bitmap.recycle()
        }
    }

    private fun Image.toBitmap(): Bitmap {
        val plane = planes.first()
        val pixelStride = plane.pixelStride
        val rowStride = plane.rowStride
        val rowPadding = rowStride - pixelStride * width
        val paddedWidth = width + rowPadding / pixelStride
        val padded = Bitmap.createBitmap(paddedWidth, height, Bitmap.Config.ARGB_8888)
        plane.buffer.rewind()
        padded.copyPixelsFromBuffer(plane.buffer)
        if (paddedWidth == width) return padded

        val cropped = Bitmap.createBitmap(padded, 0, 0, width, height)
        padded.recycle()
        return cropped
    }

    private fun isProbablyBlank(bitmap: Bitmap): Boolean {
        var minLuma = 255
        var maxLuma = 0
        var totalLuma = 0L
        var samples = 0
        val xStep = (bitmap.width / SAMPLE_GRID).coerceAtLeast(1)
        val yStep = (bitmap.height / SAMPLE_GRID).coerceAtLeast(1)
        var y = yStep / 2
        while (y < bitmap.height) {
            var x = xStep / 2
            while (x < bitmap.width) {
                val pixel = bitmap.getPixel(x, y)
                val luma = (
                    ((pixel shr 16) and 0xff) * 3 +
                        ((pixel shr 8) and 0xff) * 6 +
                        (pixel and 0xff)
                    ) / 10
                minLuma = minOf(minLuma, luma)
                maxLuma = maxOf(maxLuma, luma)
                totalLuma += luma
                samples += 1
                x += xStep
            }
            y += yStep
        }
        val average = if (samples == 0) 0 else (totalLuma / samples).toInt()
        return maxLuma - minLuma < BLANK_LUMA_RANGE && average < BLANK_AVERAGE_LUMA
    }

    private fun displayBounds(): Rect = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        windowManager.currentWindowMetrics.bounds
    } else {
        @Suppress("DEPRECATION")
        android.graphics.Point().also { windowManager.defaultDisplay.getRealSize(it) }
            .let { Rect(0, 0, it.x, it.y) }
    }

    private companion object {
        const val VIRTUAL_DISPLAY_NAME = "DriverRateCapture"
        const val MAX_IMAGES = 2
        const val SAMPLE_GRID = 12
        const val BLANK_LUMA_RANGE = 4
        const val BLANK_AVERAGE_LUMA = 8
        const val CACHED_FRAME_DELAY_MILLIS = 350L
        const val FRAME_TIMEOUT_MILLIS = 1_500L
    }
}

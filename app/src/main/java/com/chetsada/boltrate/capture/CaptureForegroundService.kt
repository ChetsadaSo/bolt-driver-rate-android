package com.chetsada.boltrate.capture

import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.content.res.Configuration
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.chetsada.boltrate.MainActivity
import com.chetsada.boltrate.R
import com.chetsada.boltrate.overlay.RateOverlayController
import com.chetsada.boltrate.recognition.AnalysisResult
import com.chetsada.boltrate.recognition.BoltOfferProfile
import com.chetsada.boltrate.recognition.DeliveryOfferProfile
import com.chetsada.boltrate.recognition.MlKitOcrEngine
import com.chetsada.boltrate.recognition.OcrConsensusResolver
import com.chetsada.boltrate.recognition.OfferRecognizer
import com.chetsada.boltrate.recognition.TesseractOcrEngine
import com.chetsada.boltrate.settings.AppSettings
import com.chetsada.boltrate.setup.CaptureSessionGateway
import com.chetsada.boltrate.setup.CaptureState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class CaptureForegroundService : Service() {
    private val coordinator = CaptureSessionCoordinator()
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val ocrEngine = MlKitOcrEngine()
    private val offerRecognizer = OfferRecognizer(listOf(BoltOfferProfile(), DeliveryOfferProfile()))
    private val consensusResolver = OcrConsensusResolver()
    private var secondaryOcrEngine: TesseractOcrEngine? = null
    private var mediaProjection: MediaProjection? = null
    private var projectionCallback: MediaProjection.Callback? = null
    private var frameSource: ProjectionFrameSource? = null
    private var pendingCapturedWidth: Int? = null
    private var pendingCapturedHeight: Int? = null
    private var overlay: RateOverlayController? = null
    private var shuttingDown = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> startCapture(intent)
            ACTION_STOP -> stopFromUser()
        }
        return START_NOT_STICKY
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        frameSource?.resizeToCurrentDisplay()
        overlay?.showIdle()
    }

    override fun onDestroy() {
        shuttingDown = true
        overlay?.remove()
        overlay = null
        frameSource?.close()
        frameSource = null
        pendingCapturedWidth = null
        pendingCapturedHeight = null
        projectionCallback?.let { callback -> mediaProjection?.unregisterCallback(callback) }
        projectionCallback = null
        mediaProjection?.stop()
        mediaProjection = null
        ocrEngine.close()
        secondaryOcrEngine?.close()
        secondaryOcrEngine = null
        serviceScope.cancel()
        if (CaptureServiceStatus.state != CaptureState.REVOKED) {
            CaptureServiceStatus.state = CaptureState.STOPPED
        }
        super.onDestroy()
    }

    private fun startCapture(intent: Intent) {
        createNotificationChannel()
        startProjectionForeground(createNotification())

        val resultCode = intent.getIntExtra(EXTRA_RESULT_CODE, Activity.RESULT_CANCELED)
        val resultData = intent.projectionData()
        if (resultCode != Activity.RESULT_OK || resultData == null) {
            coordinator.onConsentResult(false, null)
            CaptureServiceStatus.state = CaptureState.STOPPED
            stopSelf()
            return
        }

        val tokenId = System.identityHashCode(resultData).toString()
        coordinator.requestConsent()
        coordinator.onConsentResult(true, tokenId)
        if (!coordinator.beginProjection(tokenId)) {
            CaptureServiceStatus.state = CaptureState.REVOKED
            stopSelf()
            return
        }

        runCatching {
            val manager = getSystemService(MediaProjectionManager::class.java)
            val projection = requireNotNull(manager.getMediaProjection(resultCode, resultData)) {
                "Android did not create a screen capture session"
            }
            val callback = object : MediaProjection.Callback() {
                override fun onStop() {
                    if (!shuttingDown) handleProjectionRevoked()
                }

                override fun onCapturedContentResize(width: Int, height: Int) {
                    val source = frameSource
                    if (source != null) {
                        source.resize(width, height)
                    } else {
                        pendingCapturedWidth = width
                        pendingCapturedHeight = height
                    }
                }

            }
            projection.registerCallback(callback, Handler(Looper.getMainLooper()))
            mediaProjection = projection
            projectionCallback = callback
            frameSource = ProjectionFrameSource(this, projection)
            val pendingWidth = pendingCapturedWidth
            val pendingHeight = pendingCapturedHeight
            if (pendingWidth != null && pendingHeight != null) {
                frameSource?.resize(pendingWidth, pendingHeight)
                pendingCapturedWidth = null
                pendingCapturedHeight = null
            }
            overlay = RateOverlayController(
                context = this,
                settings = AppSettings(this),
                onAnalyzeRequested = ::analyzeCurrentScreen,
            ).also { it.showIdle() }
            secondaryOcrEngine = TesseractOcrEngine(this).also { engine ->
                serviceScope.launch {
                    try {
                        engine.prepare()
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (_: Exception) {
                        // The primary OCR remains available if the secondary engine cannot start.
                    }
                }
            }
            CaptureServiceStatus.state = CaptureState.RUNNING
        }.onFailure {
            CaptureServiceStatus.state = CaptureState.REVOKED
            stopSelf()
        }
    }

    private fun analyzeCurrentScreen() {
        val source = frameSource ?: return
        val controller = overlay ?: return
        if (!coordinator.onAnalyzeRequested()) return

        CaptureStartSequence.start(
            hideOverlay = controller::hideForCapture,
            requestFrame = { onArmed ->
                source.captureNextFrame(onArmed) { bitmap ->
                    serviceScope.launch {
                        if (bitmap == null) {
                            coordinator.onFrameResult(false)
                            controller.showError(getString(R.string.capture_blank_frame))
                            return@launch
                        }

                        coordinator.onFrameResult(true)
                        controller.showAnalysing()
                        try {
                            val primaryTask = async { ocrEngine.recognize(bitmap) }
                            val secondaryTask = async {
                                try {
                                    secondaryOcrEngine?.recognize(bitmap)
                                } catch (cancelled: CancellationException) {
                                    throw cancelled
                                } catch (_: Exception) {
                                    null
                                }
                            }
                            val primaryElements = primaryTask.await()
                            val primaryResult = offerRecognizer.analyze(primaryElements)
                            val secondaryElements = secondaryTask.await()
                            val secondaryResult = secondaryElements?.let(offerRecognizer::analyze)
                            val result = secondaryResult?.let {
                                consensusResolver.resolve(
                                    primaryResult,
                                    it,
                                    primaryElements,
                                    secondaryElements.orEmpty(),
                                )
                            } ?: primaryResult
                            when (result) {
                                is AnalysisResult.Success -> controller.showResult(result.rate, result.values)
                                is AnalysisResult.Review -> {
                                    val suggestion = result.suggestion
                                    if (suggestion != null) {
                                        controller.showReview(suggestion)
                                    } else {
                                        controller.showError(getString(R.string.capture_review_values))
                                    }
                                }
                                is AnalysisResult.Failure -> controller.showError(
                                    getString(R.string.capture_incomplete),
                                )
                            }
                        } catch (cancelled: CancellationException) {
                            throw cancelled
                        } catch (error: Exception) {
                            if (CaptureFailurePolicy.shouldRender(error, shuttingDown)) {
                                controller.showError(getString(R.string.capture_read_failed))
                            }
                        } finally {
                            bitmap.recycle()
                            if (!shuttingDown) coordinator.onAnalysisFinished()
                        }
                    }
                }
            },
        )
    }

    private fun handleProjectionRevoked() {
        coordinator.onProjectionRevoked()
        CaptureServiceStatus.state = CaptureState.REVOKED
        overlay?.showError(getString(R.string.capture_permission_expired))
        stopSelf()
    }

    private fun stopFromUser() {
        coordinator.onStopRequested()
        CaptureServiceStatus.state = CaptureState.STOPPED
        stopSelf()
    }

    private fun startProjectionForeground(notification: Notification) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION,
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun createNotification(): Notification {
        val openIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val stopIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, CaptureForegroundService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Builder(this, NOTIFICATION_CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_menu_view)
            .setContentTitle(getString(R.string.notification_title))
            .setContentText(getString(R.string.notification_body))
            .setContentIntent(openIntent)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .addAction(0, getString(R.string.notification_stop), stopIntent)
            .build()
    }

    private fun createNotificationChannel() {
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(
                NOTIFICATION_CHANNEL_ID,
                getString(R.string.notification_channel),
                NotificationManager.IMPORTANCE_LOW,
            ),
        )
    }

    @Suppress("DEPRECATION")
    private fun Intent.projectionData(): Intent? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        getParcelableExtra(EXTRA_RESULT_DATA, Intent::class.java)
    } else {
        getParcelableExtra(EXTRA_RESULT_DATA)
    }

    companion object {
        private const val ACTION_START = "com.chetsada.boltrate.action.START_CAPTURE"
        private const val ACTION_STOP = "com.chetsada.boltrate.action.STOP_CAPTURE"
        private const val EXTRA_RESULT_CODE = "result_code"
        private const val EXTRA_RESULT_DATA = "result_data"
        private const val NOTIFICATION_CHANNEL_ID = "driver_rate_capture"
        private const val NOTIFICATION_ID = 4102

        fun start(context: Context, resultCode: Int, resultData: Intent) {
            val intent = Intent(context, CaptureForegroundService::class.java)
                .setAction(ACTION_START)
                .putExtra(EXTRA_RESULT_CODE, resultCode)
                .putExtra(EXTRA_RESULT_DATA, resultData)
            ContextCompat.startForegroundService(context, intent)
        }

        fun stop(context: Context) {
            context.startService(
                Intent(context, CaptureForegroundService::class.java).setAction(ACTION_STOP),
            )
        }
    }
}

class CaptureStatusStore(initialState: CaptureState = CaptureState.STOPPED) {
    private val mutableStates = MutableStateFlow(initialState)
    val states: StateFlow<CaptureState> = mutableStates.asStateFlow()
    val state: CaptureState get() = mutableStates.value

    fun update(state: CaptureState) {
        mutableStates.value = state
    }
}

object CaptureServiceStatus {
    private val store = CaptureStatusStore()
    val states: StateFlow<CaptureState> get() = store.states
    var state: CaptureState
        get() = store.state
        set(value) = store.update(value)
}

class CaptureServiceGateway(context: Context) : CaptureSessionGateway {
    private val appContext = context.applicationContext

    override val state: CaptureState
        get() = CaptureServiceStatus.state

    override fun stop() {
        CaptureForegroundService.stop(appContext)
    }
}

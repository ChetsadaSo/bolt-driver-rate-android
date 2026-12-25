package com.chetsada.boltrate.overlay

import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Point
import android.graphics.Rect
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import android.widget.TextView
import com.chetsada.boltrate.R
import com.chetsada.boltrate.correction.CorrectionOverlayController
import com.chetsada.boltrate.domain.OfferValues
import com.chetsada.boltrate.domain.RateCalculator
import com.chetsada.boltrate.domain.RateResult
import com.chetsada.boltrate.settings.AppSettings
import com.chetsada.boltrate.settings.ButtonSize
import java.text.DecimalFormat
import kotlin.math.roundToInt

class RateOverlayController(
    context: Context,
    private val settings: AppSettings,
    private val onAnalyzeRequested: () -> Unit,
) {
    private val appContext = context.applicationContext
    private val windowManager = appContext.getSystemService(WindowManager::class.java)
    private val handler = Handler(Looper.getMainLooper())
    private val stateMachine = OverlayStateMachine()
    private val correctionOverlay = CorrectionOverlayController(appContext)
    private val density = appContext.resources.displayMetrics.density
    private val touchSlop = ViewConfiguration.get(appContext).scaledTouchSlop
    private val numberFormat = DecimalFormat("0.00")
    private val distanceFormat = DecimalFormat("0.##")
    private var attached = false
    private val interactionRouter = OverlayInteractionRouter(
        onAnalyze = onAnalyzeRequested,
        onEdit = ::showCorrection,
    )

    private val textView = TextView(appContext).apply {
        gravity = Gravity.CENTER
        setTextColor(Color.WHITE)
        textSize = 15f
        setBackgroundResource(R.drawable.overlay_button)
        elevation = 10f * density
        setOnClickListener { interactionRouter.onShortTap() }
        setOnTouchListener(DragTouchListener())
    }

    private val layoutParams = WindowManager.LayoutParams(
        idleSizePx(),
        idleSizePx(),
        WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
        PixelFormat.TRANSLUCENT,
    ).apply {
        gravity = Gravity.TOP or Gravity.START
    }

    fun showIdle() {
        ensureAttached()
        handler.removeCallbacksAndMessages(null)
        stateMachine.collapse()
        correctionOverlay.dismiss()
        textView.text = appContext.getString(R.string.overlay_idle)
        textView.textSize = 15f
        textView.visibility = View.VISIBLE
        layoutParams.width = idleSizePx()
        layoutParams.height = idleSizePx()
        moveToSafeRail(layoutParams.x, layoutParams.y)
    }

    fun hideForCapture() {
        ensureAttached()
        stateMachine.hideForCapture()
        textView.visibility = View.INVISIBLE
    }

    fun showAnalysing() {
        ensureAttached()
        stateMachine.showAnalysing()
        textView.visibility = View.VISIBLE
        textView.text = appContext.getString(R.string.overlay_analysing)
        textView.textSize = 14f
        layoutParams.width = dp(126)
        layoutParams.height = dp(54)
        moveToSafeRail(layoutParams.x, layoutParams.y)
    }

    fun showResult(result: RateResult, values: OfferValues) {
        ensureAttached()
        handler.removeCallbacksAndMessages(null)
        interactionRouter.remember(values)
        val durationMillis = settings.resultDurationSeconds * 1_000L
        stateMachine.showResult(result, values, SystemClock.uptimeMillis(), durationMillis)
        textView.visibility = View.VISIBLE
        textView.textSize = 15f
        textView.text = appContext.getString(
            R.string.overlay_result_format,
            numberFormat.format(result.bahtPerKm),
            numberFormat.format(values.fare),
            distanceFormat.format(result.totalKm),
        )
        layoutParams.width = dp(190)
        layoutParams.height = dp(76)
        moveToSafeRail(layoutParams.x, layoutParams.y)
        handler.postDelayed(::showIdle, durationMillis)
    }

    fun showError(message: String) {
        ensureAttached()
        handler.removeCallbacksAndMessages(null)
        stateMachine.showError(message)
        textView.visibility = View.VISIBLE
        textView.text = message
        textView.textSize = 14f
        layoutParams.width = dp(180)
        layoutParams.height = dp(58)
        moveToSafeRail(layoutParams.x, layoutParams.y)
        handler.postDelayed(::showIdle, ERROR_DURATION_MILLIS)
    }

    fun showReview(values: OfferValues) {
        ensureAttached()
        handler.removeCallbacksAndMessages(null)
        stateMachine.showReview(values)
        interactionRouter.remember(values)
        textView.visibility = View.VISIBLE
        textView.text = appContext.getString(R.string.overlay_review)
        textView.textSize = 14f
        layoutParams.width = dp(190)
        layoutParams.height = dp(68)
        moveToSafeRail(layoutParams.x, layoutParams.y)
        handler.postDelayed(::showIdle, REVIEW_DURATION_MILLIS)
    }

    fun remove() {
        handler.removeCallbacksAndMessages(null)
        correctionOverlay.dismiss()
        if (attached) {
            windowManager.removeView(textView)
            attached = false
        }
    }

    private fun ensureAttached() {
        if (attached) return
        val bounds = displayBounds()
        layoutParams.x = if (settings.overlayXFraction < .5f) {
            bounds.left
        } else {
            bounds.right - idleSizePx()
        }
        layoutParams.y = bounds.top + (bounds.height() * settings.overlayYFraction).roundToInt()
        val safe = SafeRail.clamp(
            IntPoint(layoutParams.x, layoutParams.y),
            bounds.toIntRect(),
            IntSize(layoutParams.width, layoutParams.height),
        )
        layoutParams.x = safe.x
        layoutParams.y = safe.y
        windowManager.addView(textView, layoutParams)
        attached = true
    }

    private fun moveToSafeRail(x: Int, y: Int) {
        if (!attached) return
        val bounds = displayBounds()
        val safe = SafeRail.clamp(
            IntPoint(x, y),
            bounds.toIntRect(),
            IntSize(layoutParams.width, layoutParams.height),
        )
        layoutParams.x = safe.x
        layoutParams.y = safe.y
        settings.overlayXFraction = if (safe.x < bounds.centerX()) 0f else 1f
        settings.overlayYFraction = ((safe.y - bounds.top).toFloat() / bounds.height())
            .coerceIn(0f, 1f)
        windowManager.updateViewLayout(textView, layoutParams)
    }

    private fun displayBounds(): Rect = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        windowManager.currentWindowMetrics.bounds
    } else {
        @Suppress("DEPRECATION")
        Point().also { windowManager.defaultDisplay.getRealSize(it) }
            .let { Rect(0, 0, it.x, it.y) }
    }

    private fun idleSizePx(): Int = dp(
        when (settings.buttonSize) {
            ButtonSize.SMALL -> 52
            ButtonSize.MEDIUM -> 62
            ButtonSize.LARGE -> 72
        },
    )

    private fun dp(value: Int): Int = (value * density).roundToInt()

    private fun Rect.toIntRect() = IntRect(left, top, right, bottom)

    private inner class DragTouchListener : View.OnTouchListener {
        private var downRawX = 0f
        private var downRawY = 0f
        private var startX = 0
        private var startY = 0
        private val gestureDetector = OverlayGestureDetector(touchSlop.toFloat())
        private val longPress = Runnable {
            if (gestureDetector.onLongPress() == OverlayGestureAction.LONG_PRESS) {
                textView.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                interactionRouter.onLongPress()
            }
        }

        override fun onTouch(view: View, event: MotionEvent): Boolean {
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downRawX = event.rawX
                    downRawY = event.rawY
                    startX = layoutParams.x
                    startY = layoutParams.y
                    gestureDetector.onDown(event.rawX, event.rawY)
                    handler.postDelayed(longPress, ViewConfiguration.getLongPressTimeout().toLong())
                    return true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = event.rawX - downRawX
                    val dy = event.rawY - downRawY
                    gestureDetector.onMove(event.rawX, event.rawY)
                    if (gestureDetector.isDragging) {
                        handler.removeCallbacks(longPress)
                        moveToSafeRail(startX + dx.roundToInt(), startY + dy.roundToInt())
                    }
                    return true
                }
                MotionEvent.ACTION_UP -> {
                    handler.removeCallbacks(longPress)
                    if (gestureDetector.onUp() == OverlayGestureAction.SHORT_TAP) view.performClick()
                    return true
                }
                MotionEvent.ACTION_CANCEL -> {
                    handler.removeCallbacks(longPress)
                    return true
                }
            }
            return false
        }
    }

    private fun showCorrection(values: OfferValues) {
        handler.removeCallbacksAndMessages(null)
        stateMachine.showCorrection(values)
        textView.visibility = View.INVISIBLE
        correctionOverlay.show(
            values = values,
            onConfirmed = { corrected ->
                RateCalculator.calculate(corrected)
                    .onSuccess { result -> showResult(result, corrected) }
                    .onFailure { showError(appContext.getString(R.string.capture_review_values)) }
            },
            onCancelled = {
                RateCalculator.calculate(values)
                    .onSuccess { result -> showResult(result, values) }
                    .onFailure { showIdle() }
            },
        )
    }

    private companion object {
        const val ERROR_DURATION_MILLIS = 4_000L
        const val REVIEW_DURATION_MILLIS = 6_000L
    }
}

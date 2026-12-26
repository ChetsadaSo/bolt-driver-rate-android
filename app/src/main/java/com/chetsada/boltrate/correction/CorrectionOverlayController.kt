package com.chetsada.boltrate.correction

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Point
import android.graphics.Rect
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.chetsada.boltrate.R
import com.chetsada.boltrate.domain.OfferValues
import kotlin.math.min
import kotlin.math.roundToInt

class CorrectionOverlayController(context: Context) {
    private val appContext = context.applicationContext
    private val windowManager = appContext.getSystemService(WindowManager::class.java)
    private val density = appContext.resources.displayMetrics.density
    private var rootView: View? = null
    private var rendering = false

    fun show(
        values: OfferValues,
        onConfirmed: (OfferValues) -> Unit,
        onCancelled: () -> Unit,
    ) {
        dismiss()
        val viewModel = CorrectionViewModel(values)
        val content = LinearLayout(appContext).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(20), dp(20), dp(16))
            background = roundedBackground(PANEL, 24, OUTLINE, 1)
        }

        val title = TextView(appContext).apply {
            text = appContext.getString(R.string.correction_title)
            textSize = 24f
            setTextColor(TEXT_PRIMARY)
            setTypeface(typeface, Typeface.BOLD)
        }
        content.addView(title, matchWidth(bottom = 2))
        val subtitle = TextView(appContext).apply {
            text = appContext.getString(R.string.correction_subtitle)
            textSize = 14f
            setTextColor(TEXT_SECONDARY)
        }
        content.addView(subtitle, matchWidth(bottom = 14))

        val rateCard = LinearLayout(appContext).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(12), dp(16), dp(12))
            background = roundedBackground(BLUE_SOFT, 16)
        }
        val rateLabel = TextView(appContext).apply {
            text = appContext.getString(R.string.correction_rate_label)
            textSize = 13f
            setTextColor(BLUE_LIGHT)
            setTypeface(typeface, Typeface.BOLD)
        }
        rateCard.addView(rateLabel)
        val rate = TextView(appContext).apply {
            textSize = 30f
            setTextColor(Color.WHITE)
            setTypeface(typeface, Typeface.BOLD)
        }
        rateCard.addView(rate)
        content.addView(rateCard, matchWidth(bottom = 14))

        val fare = addNumberField(
            content,
            appContext.getString(R.string.correction_fare),
            viewModel.state.fare,
        )
        val pickup = if (viewModel.state.totalEditable) null else addNumberField(
            content,
            appContext.getString(R.string.correction_pickup),
            viewModel.state.pickup,
        )
        val trip = if (viewModel.state.totalEditable) null else addNumberField(
            content,
            appContext.getString(R.string.correction_trip),
            viewModel.state.trip,
        )
        val total = if (viewModel.state.totalEditable) addNumberField(
            content,
            appContext.getString(R.string.correction_total),
            viewModel.state.total,
        ) else null

        val distanceSummary = TextView(appContext).apply {
            textSize = 14f
            setTextColor(TEXT_SECONDARY)
            setPadding(0, dp(2), 0, dp(8))
        }
        if (!viewModel.state.totalEditable) content.addView(distanceSummary, matchWidth())

        val error = TextView(appContext).apply {
            textSize = 14f
            setTextColor(ERROR)
        }
        content.addView(error, matchWidth(bottom = 8))

        val actions = LinearLayout(appContext).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.END
        }
        val cancel = actionButton(
            label = appContext.getString(R.string.correction_cancel),
            background = FIELD,
            foreground = TEXT_PRIMARY,
        ).apply {
            setOnClickListener {
                dismiss()
                onCancelled()
            }
        }
        val done = actionButton(
            label = appContext.getString(R.string.correction_done),
            background = BLUE,
            foreground = Color.WHITE,
        ).apply {
            setOnClickListener {
                viewModel.currentValues()?.let { corrected ->
                    dismiss()
                    onConfirmed(corrected)
                }
            }
        }
        actions.addView(cancel, weightedButton())
        actions.addView(done, weightedButton(start = 8, weight = 1.35f))
        content.addView(actions, matchWidth())

        fun render() {
            rendering = true
            val state = viewModel.state
            total?.syncText(state.total)
            rate.text = if (state.rate.isBlank()) "— ฿/km" else "${state.rate} ฿/km"
            distanceSummary.text = appContext.getString(
                R.string.correction_distance_summary,
                state.total.ifBlank { "—" },
            )
            error.text = state.error.orEmpty()
            error.visibility = if (state.error == null) View.GONE else View.VISIBLE
            done.isEnabled = state.error == null
            done.alpha = if (done.isEnabled) 1f else .45f
            rendering = false
        }

        fare.afterChanged { if (!rendering) { viewModel.updateFare(it); render() } }
        pickup?.afterChanged { if (!rendering) { viewModel.updatePickup(it); render() } }
        trip?.afterChanged { if (!rendering) { viewModel.updateTrip(it); render() } }
        total?.afterChanged { if (!rendering) { viewModel.updateTotal(it); render() } }
        render()

        val scroll = ScrollView(appContext).apply {
            isFillViewport = false
            addView(content)
            isFocusableInTouchMode = true
            setOnKeyListener { _, keyCode, event ->
                if (keyCode == KeyEvent.KEYCODE_BACK && event.action == KeyEvent.ACTION_UP) {
                    dismiss()
                    onCancelled()
                    true
                } else {
                    false
                }
            }
        }
        val bounds = displayBounds()
        val params = WindowManager.LayoutParams(
            min(dp(400), bounds.width() - dp(24)),
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_DIM_BEHIND or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.CENTER
            dimAmount = .56f
        }
        windowManager.addView(scroll, params)
        rootView = scroll
        scroll.requestFocus()

        fun showOverview() {
            title.visibility = View.VISIBLE
            subtitle.visibility = View.VISIBLE
            rateLabel.visibility = View.VISIBLE
            rate.textSize = 30f
            params.height = WindowManager.LayoutParams.WRAP_CONTENT
            params.gravity = Gravity.CENTER
            params.y = 0
            windowManager.updateViewLayout(scroll, params)
            scroll.post { scroll.smoothScrollTo(0, 0) }
        }

        fun enterKeyboardMode(field: EditText) {
            title.visibility = View.GONE
            subtitle.visibility = View.GONE
            rateLabel.visibility = View.GONE
            rate.textSize = 24f
            params.height = min(dp(320), bounds.height() - dp(32))
            params.gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            params.y = dp(12)
            windowManager.updateViewLayout(scroll, params)
            scroll.post {
                scroll.smoothScrollTo(0, (field.top - dp(12)).coerceAtLeast(0))
            }
            field.postDelayed({
                field.requestFocus()
                appContext.getSystemService(InputMethodManager::class.java)
                    .showSoftInput(field, InputMethodManager.SHOW_IMPLICIT)
            }, KEYBOARD_REOPEN_DELAY_MILLIS)
        }

        listOfNotNull(fare, pickup, trip, total).forEach { field ->
            field.imeOptions = EditorInfo.IME_ACTION_DONE
            field.setOnFocusChangeListener { _, hasFocus ->
                if (hasFocus) enterKeyboardMode(field)
            }
            field.setOnEditorActionListener { _, actionId, event ->
                val doneAction = actionId == EditorInfo.IME_ACTION_DONE ||
                    (event?.keyCode == KeyEvent.KEYCODE_ENTER && event.action == KeyEvent.ACTION_UP)
                if (doneAction) {
                    appContext.getSystemService(InputMethodManager::class.java)
                        .hideSoftInputFromWindow(field.windowToken, 0)
                    field.clearFocus()
                    scroll.requestFocus()
                    showOverview()
                }
                doneAction
            }
        }
    }

    fun dismiss() {
        val view = rootView ?: return
        appContext.getSystemService(InputMethodManager::class.java)
            .hideSoftInputFromWindow(view.windowToken, 0)
        windowManager.removeView(view)
        rootView = null
    }

    private fun addNumberField(parent: LinearLayout, label: String, value: String): EditText {
        parent.addView(TextView(appContext).apply {
            text = label
            textSize = 13f
            setTextColor(TEXT_SECONDARY)
            setTypeface(typeface, Typeface.BOLD)
        }, matchWidth(bottom = 5))
        return numberField(label, value).also { field ->
            parent.addView(field, matchWidth(bottom = 12))
        }
    }

    private fun numberField(label: String, value: String) = EditText(appContext).apply {
        hint = label
        setText(value)
        textSize = 20f
        setTextColor(TEXT_PRIMARY)
        setHintTextColor(TEXT_MUTED)
        inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL
        isSingleLine = true
        setSelectAllOnFocus(true)
        minHeight = dp(54)
        setPadding(dp(14), dp(7), dp(14), dp(7))
        background = roundedBackground(FIELD, 12, OUTLINE, 1)
    }

    private fun actionButton(label: String, background: Int, foreground: Int) = Button(appContext).apply {
        text = label
        textSize = 15f
        isAllCaps = false
        minHeight = dp(52)
        setTextColor(foreground)
        backgroundTintList = ColorStateList.valueOf(background)
        setTypeface(typeface, Typeface.BOLD)
    }

    private fun EditText.afterChanged(block: (String) -> Unit) {
        addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(text: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(text: CharSequence?, start: Int, before: Int, count: Int) = Unit
            override fun afterTextChanged(text: Editable?) = block(text?.toString().orEmpty())
        })
    }

    private fun EditText.syncText(value: String) {
        if (text.toString() == value) return
        setText(value)
        setSelection(text.length)
    }

    private fun roundedBackground(
        color: Int,
        radius: Int,
        strokeColor: Int? = null,
        strokeWidth: Int = 0,
    ) = GradientDrawable().apply {
        shape = GradientDrawable.RECTANGLE
        setColor(color)
        cornerRadius = dp(radius).toFloat()
        if (strokeColor != null && strokeWidth > 0) setStroke(dp(strokeWidth), strokeColor)
    }

    private fun matchWidth(top: Int = 0, bottom: Int = 0) = LinearLayout.LayoutParams(
        LinearLayout.LayoutParams.MATCH_PARENT,
        LinearLayout.LayoutParams.WRAP_CONTENT,
    ).apply {
        topMargin = dp(top)
        bottomMargin = dp(bottom)
    }

    private fun weightedButton(start: Int = 0, weight: Float = 1f) = LinearLayout.LayoutParams(
        0,
        LinearLayout.LayoutParams.WRAP_CONTENT,
        weight,
    ).apply { marginStart = dp(start) }

    private fun dp(value: Int): Int = (value * density).roundToInt()

    private fun displayBounds(): Rect = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        windowManager.currentWindowMetrics.bounds
    } else {
        @Suppress("DEPRECATION")
        Point().also { windowManager.defaultDisplay.getRealSize(it) }
            .let { Rect(0, 0, it.x, it.y) }
    }

    private companion object {
        val PANEL = Color.parseColor("#F8FAFC")
        val FIELD = Color.parseColor("#E9EEF5")
        val TEXT_PRIMARY = Color.parseColor("#0F172A")
        val TEXT_SECONDARY = Color.parseColor("#475569")
        val TEXT_MUTED = Color.parseColor("#64748B")
        val OUTLINE = Color.parseColor("#CBD5E1")
        val BLUE = Color.parseColor("#2563EB")
        val BLUE_SOFT = Color.parseColor("#173A68")
        val BLUE_LIGHT = Color.parseColor("#93C5FD")
        val ERROR = Color.parseColor("#B91C1C")
        const val KEYBOARD_REOPEN_DELAY_MILLIS = 120L
    }
}

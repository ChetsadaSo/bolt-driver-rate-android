package com.chetsada.boltrate.correction

import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Point
import android.graphics.Rect
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.os.Build
import android.view.Gravity
import android.view.View
import android.view.WindowManager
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
            setPadding(dp(18), dp(16), dp(18), dp(16))
            background = panelBackground()
        }
        val title = TextView(appContext).apply {
            text = appContext.getString(R.string.correction_title)
            textSize = 22f
            setTextColor(Color.rgb(32, 29, 32))
            setTypeface(typeface, Typeface.BOLD)
        }
        content.addView(title, matchWidth(top = 0, bottom = 10))

        val fare = numberField(appContext.getString(R.string.correction_fare), viewModel.state.fare)
        val pickup = numberField(appContext.getString(R.string.correction_pickup), viewModel.state.pickup)
        val trip = numberField(appContext.getString(R.string.correction_trip), viewModel.state.trip)
        val total = numberField(appContext.getString(R.string.correction_total), viewModel.state.total)
        pickup.isEnabled = !viewModel.state.totalEditable
        trip.isEnabled = !viewModel.state.totalEditable
        total.isEnabled = viewModel.state.totalEditable
        fun addField(label: String, field: EditText) {
            content.addView(
                TextView(appContext).apply {
                    text = label
                    textSize = 13f
                    setTextColor(Color.rgb(88, 80, 88))
                },
                matchWidth(top = 2),
            )
            content.addView(field, matchWidth(bottom = 6))
        }
        addField(appContext.getString(R.string.correction_fare), fare)
        addField(appContext.getString(R.string.correction_pickup), pickup)
        addField(appContext.getString(R.string.correction_trip), trip)
        addField(appContext.getString(R.string.correction_total), total)

        val rate = TextView(appContext).apply {
            textSize = 28f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(Color.rgb(106, 70, 176))
        }
        val error = TextView(appContext).apply {
            textSize = 14f
            setTextColor(Color.rgb(180, 35, 35))
        }
        content.addView(rate, matchWidth(top = 4, bottom = 2))
        content.addView(error, matchWidth(bottom = 8))

        val actions = LinearLayout(appContext).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.END
        }
        val cancel = Button(appContext).apply {
            text = appContext.getString(R.string.correction_cancel)
            setOnClickListener {
                dismiss()
                onCancelled()
            }
        }
        val done = Button(appContext).apply {
            text = appContext.getString(R.string.correction_done)
            setOnClickListener {
                viewModel.currentValues()?.let { corrected ->
                    dismiss()
                    onConfirmed(corrected)
                }
            }
        }
        actions.addView(cancel, weightedButton())
        actions.addView(done, weightedButton(start = 8))
        content.addView(actions, matchWidth())

        fun render() {
            rendering = true
            val state = viewModel.state
            if (total.text.toString() != state.total) {
                total.setText(state.total)
                total.setSelection(total.text.length)
            }
            rate.text = if (state.rate.isBlank()) "— ฿/km" else "${state.rate} ฿/km"
            error.text = state.error.orEmpty()
            done.isEnabled = state.error == null
            rendering = false
        }

        fare.afterChanged { if (!rendering) { viewModel.updateFare(it); render() } }
        pickup.afterChanged { if (!rendering) { viewModel.updatePickup(it); render() } }
        trip.afterChanged { if (!rendering) { viewModel.updateTrip(it); render() } }
        total.afterChanged { if (!rendering) { viewModel.updateTotal(it); render() } }
        render()

        val scroll = ScrollView(appContext).apply {
            isFillViewport = true
            addView(content)
        }
        val bounds = displayBounds()
        val params = WindowManager.LayoutParams(
            min(dp(360), bounds.width() - dp(24)),
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_DIM_BEHIND or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.CENTER
            dimAmount = .38f
        }
        windowManager.addView(scroll, params)
        rootView = scroll
    }

    fun dismiss() {
        val view = rootView ?: return
        appContext.getSystemService(InputMethodManager::class.java)
            .hideSoftInputFromWindow(view.windowToken, 0)
        windowManager.removeView(view)
        rootView = null
    }

    private fun numberField(label: String, value: String) = EditText(appContext).apply {
        hint = label
        setText(value)
        textSize = 18f
        setTextColor(Color.rgb(35, 32, 35))
        setHintTextColor(Color.rgb(105, 100, 105))
        inputType = InputType.TYPE_CLASS_NUMBER or
            InputType.TYPE_NUMBER_FLAG_DECIMAL or
            InputType.TYPE_NUMBER_FLAG_SIGNED
        isSingleLine = true
        setPadding(dp(12), dp(4), dp(12), dp(4))
    }

    private fun EditText.afterChanged(block: (String) -> Unit) {
        addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(text: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(text: CharSequence?, start: Int, before: Int, count: Int) = Unit
            override fun afterTextChanged(text: Editable?) = block(text?.toString().orEmpty())
        })
    }

    private fun panelBackground() = GradientDrawable().apply {
        shape = GradientDrawable.RECTANGLE
        setColor(Color.rgb(253, 247, 255))
        cornerRadius = dp(18).toFloat()
        setStroke(dp(1), Color.rgb(125, 92, 177))
    }

    private fun matchWidth(top: Int = 0, bottom: Int = 0) = LinearLayout.LayoutParams(
        LinearLayout.LayoutParams.MATCH_PARENT,
        LinearLayout.LayoutParams.WRAP_CONTENT,
    ).apply {
        topMargin = dp(top)
        bottomMargin = dp(bottom)
    }

    private fun weightedButton(start: Int = 0) = LinearLayout.LayoutParams(
        0,
        LinearLayout.LayoutParams.WRAP_CONTENT,
        1f,
    ).apply { marginStart = dp(start) }

    private fun dp(value: Int): Int = (value * density).roundToInt()

    private fun displayBounds(): Rect = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        windowManager.currentWindowMetrics.bounds
    } else {
        @Suppress("DEPRECATION")
        Point().also { windowManager.defaultDisplay.getRealSize(it) }
            .let { Rect(0, 0, it.x, it.y) }
    }
}

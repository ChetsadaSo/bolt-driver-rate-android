package com.chetsada.boltrate.correction

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.chetsada.boltrate.R
import com.chetsada.boltrate.domain.OfferValues
import java.math.BigDecimal

class CorrectionActivity : ComponentActivity() {
    private lateinit var viewModel: CorrectionViewModel
    private var screenState by mutableStateOf<CorrectionUiState?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val values = intent.offerValues() ?: run {
            finish()
            return
        }
        viewModel = CorrectionViewModel(values)
        refresh()

        setContent {
            MaterialTheme {
                screenState?.let { state ->
                    CorrectionSheet(
                        state = state,
                        onFare = { viewModel.updateFare(it); refresh() },
                        onPickup = { viewModel.updatePickup(it); refresh() },
                        onTrip = { viewModel.updateTrip(it); refresh() },
                        onTotal = { viewModel.updateTotal(it); refresh() },
                        onClose = ::finish,
                    )
                }
            }
        }
    }

    private fun refresh() {
        screenState = viewModel.state
    }

    private fun Intent.offerValues(): OfferValues? {
        val fare = getStringExtra(EXTRA_FARE)?.decimal() ?: return null
        val pickup = getStringExtra(EXTRA_PICKUP)?.decimal()
        val trip = getStringExtra(EXTRA_TRIP)?.decimal()
        val total = getStringExtra(EXTRA_TOTAL)?.decimal()
        return OfferValues(fare, pickup, trip, total)
    }

    private fun String.decimal(): BigDecimal? = runCatching { BigDecimal(this) }.getOrNull()

    companion object {
        private const val EXTRA_FARE = "fare"
        private const val EXTRA_PICKUP = "pickup"
        private const val EXTRA_TRIP = "trip"
        private const val EXTRA_TOTAL = "total"

        fun createIntent(context: Context, values: OfferValues): Intent =
            Intent(context, CorrectionActivity::class.java)
                .putExtra(EXTRA_FARE, values.fare.toPlainString())
                .putExtra(EXTRA_PICKUP, values.pickupKm?.toPlainString())
                .putExtra(EXTRA_TRIP, values.tripKm?.toPlainString())
                .putExtra(EXTRA_TOTAL, values.explicitTotalKm?.toPlainString())
    }
}

@Composable
private fun CorrectionSheet(
    state: CorrectionUiState,
    onFare: (String) -> Unit,
    onPickup: (String) -> Unit,
    onTrip: (String) -> Unit,
    onTotal: (String) -> Unit,
    onClose: () -> Unit,
) {
    Surface(color = MaterialTheme.colorScheme.scrim.copy(alpha = .42f)) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(20.dp),
            contentAlignment = Alignment.Center,
        ) {
            Card(modifier = Modifier.fillMaxWidth().widthIn(max = 420.dp)) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        stringResource(R.string.correction_title),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                    )
                    NumberField(state.fare, stringResource(R.string.correction_fare), true, onFare)
                    NumberField(state.pickup, stringResource(R.string.correction_pickup), !state.totalEditable, onPickup)
                    NumberField(state.trip, stringResource(R.string.correction_trip), !state.totalEditable, onTrip)
                    NumberField(state.total, stringResource(R.string.correction_total), state.totalEditable, onTotal)

                    Text(
                        text = if (state.rate.isBlank()) "— ฿/km" else "${state.rate} ฿/km",
                        style = MaterialTheme.typography.headlineMedium,
                        color = if (state.error == null) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.error
                        },
                        fontWeight = FontWeight.Bold,
                    )
                    state.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                    Button(onClick = onClose, modifier = Modifier.fillMaxWidth()) {
                        Text(stringResource(R.string.correction_done))
                    }
                }
            }
        }
    }
}

@Composable
private fun NumberField(
    value: String,
    label: String,
    enabled: Boolean,
    onValueChange: (String) -> Unit,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        enabled = enabled,
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        modifier = Modifier.fillMaxWidth(),
    )
}

package com.chetsada.boltrate

import android.app.Activity
import android.content.Intent
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.chetsada.boltrate.settings.AppSettings
import com.chetsada.boltrate.settings.ButtonSize
import com.chetsada.boltrate.setup.CaptureSessionGateway
import com.chetsada.boltrate.setup.CaptureState
import com.chetsada.boltrate.setup.OverlayPermissionGateway
import com.chetsada.boltrate.setup.SetupAction
import com.chetsada.boltrate.setup.SetupUiState
import com.chetsada.boltrate.setup.SetupViewModel

class MainActivity : ComponentActivity() {
    private val sessionGateway = ActivitySessionGateway()
    private lateinit var viewModel: SetupViewModel
    private var screenState by mutableStateOf<SetupUiState?>(null)

    private val overlayPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) {
        refreshState()
    }

    private val capturePermissionLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK && result.data != null) {
            onCapturePermissionGranted(result.resultCode, requireNotNull(result.data))
        }
        refreshState()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        viewModel = SetupViewModel(
            permissionGateway = object : OverlayPermissionGateway {
                override fun isOverlayGranted(): Boolean = Settings.canDrawOverlays(this@MainActivity)
            },
            sessionGateway = sessionGateway,
            settings = AppSettings(this),
        )
        refreshState()

        setContent {
            MaterialTheme {
                screenState?.let { state ->
                    SetupScreen(
                        state = state,
                        onPrimaryAction = ::handlePrimaryAction,
                        onButtonSize = {
                            viewModel.setButtonSize(it)
                            refreshState()
                        },
                        onDuration = {
                            viewModel.setResultDurationSeconds(it)
                            refreshState()
                        },
                        onResetPosition = viewModel::resetOverlayPosition,
                    )
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        if (::viewModel.isInitialized) refreshState()
    }

    private fun handlePrimaryAction() {
        when (viewModel.onPrimaryAction()) {
            SetupAction.RequestOverlayPermission -> overlayPermissionLauncher.launch(
                Intent(
                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:$packageName"),
                ),
            )
            SetupAction.RequestCapturePermission -> {
                val manager = getSystemService(MediaProjectionManager::class.java)
                capturePermissionLauncher.launch(manager.createScreenCaptureIntent())
            }
            SetupAction.None -> refreshState()
        }
    }

    private fun onCapturePermissionGranted(resultCode: Int, data: Intent) {
        // Task 5 consumes this one-time token immediately in the capture foreground service.
        sessionGateway.pendingPermission = ProjectionPermission(resultCode, data)
    }

    private fun refreshState() {
        viewModel.refresh()
        screenState = viewModel.uiState
    }

    private data class ProjectionPermission(val resultCode: Int, val data: Intent)

    private class ActivitySessionGateway : CaptureSessionGateway {
        override var state: CaptureState = CaptureState.STOPPED
        var pendingPermission: ProjectionPermission? = null

        override fun stop() {
            state = CaptureState.STOPPED
            pendingPermission = null
        }
    }
}

@Composable
private fun SetupScreen(
    state: SetupUiState,
    onPrimaryAction: () -> Unit,
    onButtonSize: (ButtonSize) -> Unit,
    onDuration: (Int) -> Unit,
    onResetPosition: () -> Unit,
) {
    Surface(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .verticalScroll(rememberScrollState())
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(
                text = stringResource(R.string.screen_title),
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = stringResource(R.string.screen_subtitle),
                style = MaterialTheme.typography.bodyLarge,
            )

            InfoCard(
                title = stringResource(R.string.permission_title),
                lines = listOf(
                    stringResource(R.string.overlay_permission_description),
                    stringResource(R.string.capture_permission_description),
                ),
            )

            Button(
                onClick = onPrimaryAction,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    when {
                        !state.overlayGranted -> stringResource(R.string.grant_overlay)
                        state.captureState == CaptureState.RUNNING -> stringResource(R.string.stop_button)
                        else -> stringResource(R.string.start_button)
                    },
                )
            }

            Text(stringResource(R.string.button_size), fontWeight = FontWeight.SemiBold)
            ChoiceRow(
                choices = listOf(
                    ButtonSize.SMALL to stringResource(R.string.small),
                    ButtonSize.MEDIUM to stringResource(R.string.medium),
                    ButtonSize.LARGE to stringResource(R.string.large),
                ),
                selected = state.buttonSize,
                onSelected = onButtonSize,
            )

            Text(stringResource(R.string.result_duration), fontWeight = FontWeight.SemiBold)
            ChoiceRow(
                choices = listOf(3, 4, 6).map { it to stringResource(R.string.seconds_format, it) },
                selected = state.resultDurationSeconds,
                onSelected = onDuration,
            )

            OutlinedButton(onClick = onResetPosition, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.reset_position))
            }

            Spacer(Modifier.height(4.dp))
            InfoCard(
                title = stringResource(R.string.privacy_notice),
                lines = listOf(stringResource(R.string.safety_notice)),
            )
        }
    }
}

@Composable
private fun InfoCard(title: String, lines: List<String>) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(title, fontWeight = FontWeight.SemiBold)
            lines.forEach { Text("• $it") }
        }
    }
}

@Composable
private fun <T> ChoiceRow(
    choices: List<Pair<T, String>>,
    selected: T,
    onSelected: (T) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        choices.forEach { (value, label) ->
            if (value == selected) {
                Button(onClick = { onSelected(value) }, modifier = Modifier.weight(1f)) {
                    Text(label)
                }
            } else {
                OutlinedButton(onClick = { onSelected(value) }, modifier = Modifier.weight(1f)) {
                    Text(label)
                }
            }
        }
    }
}

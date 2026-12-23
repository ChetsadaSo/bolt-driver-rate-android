package com.chetsada.boltrate

import android.app.Activity
import android.annotation.SuppressLint
import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.media.projection.MediaProjectionConfig
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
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
import com.chetsada.boltrate.capture.CaptureForegroundService
import com.chetsada.boltrate.capture.CaptureScope
import com.chetsada.boltrate.capture.CaptureServiceGateway
import com.chetsada.boltrate.capture.CaptureServiceStatus
import com.chetsada.boltrate.capture.ScreenCaptureRequestPolicy
import com.chetsada.boltrate.setup.CaptureState
import com.chetsada.boltrate.setup.OverlayPermissionGateway
import com.chetsada.boltrate.setup.SetupAction
import com.chetsada.boltrate.setup.SetupUiState
import com.chetsada.boltrate.setup.SetupViewModel
import com.chetsada.boltrate.update.UpdateClient
import com.chetsada.boltrate.update.UpdateInstaller
import com.chetsada.boltrate.update.UpdateStateMachine
import com.chetsada.boltrate.update.UpdateUiState
import java.io.File
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private lateinit var sessionGateway: CaptureServiceGateway
    private lateinit var viewModel: SetupViewModel
    private lateinit var updateStateMachine: UpdateStateMachine
    private val updateClient = UpdateClient()
    private val updateInstaller by lazy { UpdateInstaller(this) }
    private var screenState by mutableStateOf<SetupUiState?>(null)
    private var updateState by mutableStateOf<UpdateUiState>(UpdateUiState.Idle)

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

    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) {
        launchCapturePermission()
    }

    private val installPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) {
        installReadyUpdate()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        sessionGateway = CaptureServiceGateway(this)
        viewModel = SetupViewModel(
            permissionGateway = object : OverlayPermissionGateway {
                override fun isOverlayGranted(): Boolean = Settings.canDrawOverlays(this@MainActivity)
            },
            sessionGateway = sessionGateway,
            settings = AppSettings(this),
        )
        updateStateMachine = UpdateStateMachine(BuildConfig.VERSION_CODE)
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
                        updateState = updateState,
                        currentVersion = BuildConfig.VERSION_NAME,
                        onUpdateAction = ::handleUpdateAction,
                    )
                }
            }
        }

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                CaptureServiceStatus.states.collect { refreshState() }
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
                if (
                    Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                    ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) !=
                    PackageManager.PERMISSION_GRANTED
                ) {
                    notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                } else {
                    launchCapturePermission()
                }
            }
            SetupAction.None -> refreshState()
        }
    }

    private fun onCapturePermissionGranted(resultCode: Int, data: Intent) {
        CaptureForegroundService.start(this, resultCode, data)
    }

    @SuppressLint("NewApi")
    private fun launchCapturePermission() {
        val manager = getSystemService(MediaProjectionManager::class.java)
        val captureIntent = when (ScreenCaptureRequestPolicy.scopeForSdk(Build.VERSION.SDK_INT)) {
            CaptureScope.DEFAULT_DISPLAY -> manager.createScreenCaptureIntent(
                MediaProjectionConfig.createConfigForDefaultDisplay(),
            )
            CaptureScope.USER_CHOICE -> manager.createScreenCaptureIntent()
        }
        capturePermissionLauncher.launch(captureIntent)
    }

    private fun refreshState() {
        viewModel.refresh()
        screenState = viewModel.uiState
    }

    private fun handleUpdateAction() {
        when (val state = updateState) {
            UpdateUiState.Idle,
            UpdateUiState.Current,
            UpdateUiState.Error,
            -> checkForUpdate()
            is UpdateUiState.Available -> downloadUpdate(state.release)
            is UpdateUiState.ReadyToInstall -> requestInstall(state)
            UpdateUiState.Checking,
            is UpdateUiState.Downloading,
            -> Unit
        }
    }

    private fun checkForUpdate() {
        updateStateMachine.onCheckStarted()
        publishUpdateState()
        lifecycleScope.launch {
            updateClient.check()
                .onSuccess(updateStateMachine::onCheckSucceeded)
                .onFailure { updateStateMachine.onFailure() }
            publishUpdateState()
        }
    }

    private fun downloadUpdate(release: com.chetsada.boltrate.update.UpdateRelease) {
        updateStateMachine.onDownloadStarted(release)
        publishUpdateState()
        lifecycleScope.launch {
            val destination = File(cacheDir, "updates/bolt-rate-${release.versionCode}.apk")
            updateClient.download(release, destination)
                .onSuccess { updateStateMachine.onDownloadSucceeded(release, it) }
                .onFailure { updateStateMachine.onFailure() }
            publishUpdateState()
            installReadyUpdate()
        }
    }

    private fun requestInstall(state: UpdateUiState.ReadyToInstall) {
        if (updateInstaller.canRequestInstall()) {
            startActivity(updateInstaller.installIntent(state.apk))
        } else {
            installPermissionLauncher.launch(updateInstaller.permissionIntent())
        }
    }

    private fun installReadyUpdate() {
        val ready = updateState as? UpdateUiState.ReadyToInstall ?: return
        if (updateInstaller.canRequestInstall()) requestInstall(ready)
    }

    private fun publishUpdateState() {
        updateState = updateStateMachine.state
    }

}

@Composable
private fun SetupScreen(
    state: SetupUiState,
    onPrimaryAction: () -> Unit,
    onButtonSize: (ButtonSize) -> Unit,
    onDuration: (Int) -> Unit,
    onResetPosition: () -> Unit,
    updateState: UpdateUiState,
    currentVersion: String,
    onUpdateAction: () -> Unit,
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

            UpdateCard(
                state = updateState,
                currentVersion = currentVersion,
                onAction = onUpdateAction,
            )

            Spacer(Modifier.height(4.dp))
            InfoCard(
                title = stringResource(R.string.privacy_notice),
                lines = listOf(stringResource(R.string.safety_notice)),
            )
        }
    }
}

@Composable
private fun UpdateCard(
    state: UpdateUiState,
    currentVersion: String,
    onAction: () -> Unit,
) {
    val status = when (state) {
        UpdateUiState.Idle -> stringResource(R.string.update_status_idle, currentVersion)
        UpdateUiState.Checking -> stringResource(R.string.update_status_checking)
        UpdateUiState.Current -> stringResource(R.string.update_status_current, currentVersion)
        is UpdateUiState.Available -> stringResource(
            R.string.update_status_available,
            state.release.versionName,
        )
        is UpdateUiState.Downloading -> stringResource(R.string.update_status_downloading)
        is UpdateUiState.ReadyToInstall -> stringResource(
            R.string.update_status_ready,
            state.release.versionName,
        )
        UpdateUiState.Error -> stringResource(R.string.update_status_error)
    }
    val button = when (state) {
        is UpdateUiState.Available -> stringResource(R.string.update_download)
        is UpdateUiState.ReadyToInstall -> stringResource(R.string.update_install)
        UpdateUiState.Checking,
        is UpdateUiState.Downloading,
        -> stringResource(R.string.update_please_wait)
        else -> stringResource(R.string.update_check)
    }

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(stringResource(R.string.update_title), fontWeight = FontWeight.SemiBold)
            Text(status)
            Button(
                onClick = onAction,
                enabled = state != UpdateUiState.Checking && state !is UpdateUiState.Downloading,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(button)
            }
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

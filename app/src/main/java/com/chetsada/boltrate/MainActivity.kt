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
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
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
import com.chetsada.boltrate.ui.BoltRateColors
import com.chetsada.boltrate.ui.BoltRateTheme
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
            BoltRateTheme {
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
    Surface(
        color = MaterialTheme.colorScheme.background,
        modifier = Modifier.fillMaxSize(),
    ) {
        Box(modifier = Modifier.fillMaxSize().safeDrawingPadding()) {
            Column(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .widthIn(max = 640.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 24.dp),
                verticalArrangement = Arrangement.spacedBy(20.dp),
            ) {
                ScreenHeader()
                StatusCard(state = state, onPrimaryAction = onPrimaryAction)
                QuickGuide()
                SettingsCard(
                    state = state,
                    onButtonSize = onButtonSize,
                    onDuration = onDuration,
                    onResetPosition = onResetPosition,
                )
                UpdateCard(
                    state = updateState,
                    currentVersion = currentVersion,
                    onAction = onUpdateAction,
                )
                PrivacyNote()
                Spacer(Modifier.height(8.dp))
            }
        }
    }
}

@Composable
private fun ScreenHeader() {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = stringResource(R.string.app_name),
            style = MaterialTheme.typography.labelLarge,
            color = BoltRateColors.Success,
            fontWeight = FontWeight.Bold,
        )
        Text(
            text = stringResource(R.string.screen_title),
            style = MaterialTheme.typography.headlineLarge,
            fontWeight = FontWeight.Bold,
        )
        Text(
            text = stringResource(R.string.screen_subtitle),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun StatusCard(state: SetupUiState, onPrimaryAction: () -> Unit) {
    val running = state.captureState == CaptureState.RUNNING
    val revoked = state.captureState == CaptureState.REVOKED
    val statusColor = when {
        running -> BoltRateColors.Success
        revoked -> BoltRateColors.Warning
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    val title = when {
        !state.overlayGranted -> stringResource(R.string.status_permission_title)
        running -> stringResource(R.string.status_running_title)
        revoked -> stringResource(R.string.status_expired_title)
        else -> stringResource(R.string.status_stopped_title)
    }
    val description = when {
        !state.overlayGranted -> stringResource(R.string.status_permission_body)
        running -> stringResource(R.string.status_running_body)
        revoked -> stringResource(R.string.status_expired_body)
        else -> stringResource(R.string.status_stopped_body)
    }
    val action = when {
        !state.overlayGranted -> stringResource(R.string.grant_overlay)
        running -> stringResource(R.string.stop_button)
        else -> stringResource(R.string.start_button)
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(12.dp)
                        .clip(CircleShape)
                        .background(statusColor),
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = description,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            if (running) {
                OutlinedButton(
                    onClick = onPrimaryAction,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = BoltRateColors.Error),
                    border = BorderStroke(1.dp, BoltRateColors.Error.copy(alpha = .7f)),
                ) {
                    Text(action, fontWeight = FontWeight.SemiBold)
                }
            } else {
                Button(
                    onClick = onPrimaryAction,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
                    shape = RoundedCornerShape(14.dp),
                ) {
                    Text(action, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun QuickGuide() {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(
                stringResource(R.string.quick_guide_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )
            GuideStep(
                "1",
                stringResource(R.string.quick_guide_tap),
                stringResource(R.string.quick_guide_tap_body),
            )
            GuideStep(
                "2",
                stringResource(R.string.quick_guide_hold),
                stringResource(R.string.quick_guide_hold_body),
            )
        }
    }
}

@Composable
private fun GuideStep(number: String, title: String, body: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(CircleShape)
                .background(BoltRateColors.RouteBlueSoft),
            contentAlignment = Alignment.Center,
        ) {
            Text(number, color = BoltRateColors.RouteBlue, fontWeight = FontWeight.Bold)
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(title, fontWeight = FontWeight.SemiBold)
            Text(
                body,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun SettingsCard(
    state: SetupUiState,
    onButtonSize: (ButtonSize) -> Unit,
    onDuration: (Int) -> Unit,
    onResetPosition: () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                stringResource(R.string.settings_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )
            Text(
                stringResource(R.string.button_size),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            ChoiceRow(
                choices = listOf(
                    ButtonSize.SMALL to stringResource(R.string.small),
                    ButtonSize.MEDIUM to stringResource(R.string.medium),
                    ButtonSize.LARGE to stringResource(R.string.large),
                ),
                selected = state.buttonSize,
                onSelected = onButtonSize,
            )
            Text(
                stringResource(R.string.result_duration),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            ChoiceRow(
                choices = listOf(3, 4, 6).map { it to stringResource(R.string.seconds_format, it) },
                selected = state.resultDurationSeconds,
                onSelected = onDuration,
            )
            TextButton(
                onClick = onResetPosition,
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            ) {
                Text(stringResource(R.string.reset_position))
            }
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
        is UpdateUiState.Available -> stringResource(R.string.update_status_available, state.release.versionName)
        is UpdateUiState.Downloading -> stringResource(R.string.update_status_downloading)
        is UpdateUiState.ReadyToInstall -> stringResource(R.string.update_status_ready, state.release.versionName)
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
    val busy = state == UpdateUiState.Checking || state is UpdateUiState.Downloading

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(stringResource(R.string.update_title), fontWeight = FontWeight.Bold)
                    Text(
                        status,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (busy) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(22.dp),
                        strokeWidth = 2.dp,
                    )
                }
            }
            OutlinedButton(
                onClick = onAction,
                enabled = !busy,
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                shape = RoundedCornerShape(14.dp),
            ) {
                Text(button, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun PrivacyNote() {
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(
            text = stringResource(R.string.privacy_title),
            style = MaterialTheme.typography.labelLarge,
            color = BoltRateColors.Success,
            fontWeight = FontWeight.Bold,
        )
        Text(
            text = stringResource(R.string.privacy_notice),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = stringResource(R.string.safety_notice),
            style = MaterialTheme.typography.bodySmall,
            color = BoltRateColors.Warning,
        )
    }
}

@Composable
private fun <T> ChoiceRow(
    choices: List<Pair<T, String>>,
    selected: T,
    onSelected: (T) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        choices.forEach { (value, label) ->
            val isSelected = value == selected
            Surface(
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .selectable(
                        selected = isSelected,
                        onClick = { onSelected(value) },
                        role = Role.RadioButton,
                    ),
                shape = RoundedCornerShape(10.dp),
                color = if (isSelected) BoltRateColors.RouteBlue else Color.Transparent,
                contentColor = if (isSelected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
            ) {
                Box(
                    modifier = Modifier.fillMaxSize().padding(horizontal = 6.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = label,
                        textAlign = TextAlign.Center,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                    )
                }
            }
        }
    }
}

package com.chetsada.boltrate.update

import java.io.File

sealed interface UpdateUiState {
    data object Idle : UpdateUiState
    data object Checking : UpdateUiState
    data object Current : UpdateUiState
    data class Available(val release: UpdateRelease) : UpdateUiState
    data class Downloading(val release: UpdateRelease) : UpdateUiState
    data class ReadyToInstall(val release: UpdateRelease, val apk: File) : UpdateUiState
    data object Error : UpdateUiState
}

class UpdateStateMachine(private val currentVersionCode: Int) {
    var state: UpdateUiState = UpdateUiState.Idle
        private set

    fun onCheckStarted() {
        state = UpdateUiState.Checking
    }

    fun onCheckSucceeded(release: UpdateRelease) {
        state = if (UpdatePolicy.isNewer(currentVersionCode, release)) {
            UpdateUiState.Available(release)
        } else {
            UpdateUiState.Current
        }
    }

    fun onDownloadStarted(release: UpdateRelease) {
        state = UpdateUiState.Downloading(release)
    }

    fun onDownloadSucceeded(release: UpdateRelease, apk: File) {
        state = UpdateUiState.ReadyToInstall(release, apk)
    }

    fun onFailure() {
        state = UpdateUiState.Error
    }
}

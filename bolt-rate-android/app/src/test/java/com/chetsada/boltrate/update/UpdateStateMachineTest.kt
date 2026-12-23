package com.chetsada.boltrate.update

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Test

class UpdateStateMachineTest {
    private val release = UpdateRelease(2, "0.2.0", "https://example.com/app.apk", "a".repeat(64))

    @Test
    fun `shows a newer release and reports an equal release as current`() {
        val machine = UpdateStateMachine(currentVersionCode = 1)

        machine.onCheckStarted()
        assertEquals(UpdateUiState.Checking, machine.state)
        machine.onCheckSucceeded(release)
        assertEquals(UpdateUiState.Available(release), machine.state)

        val currentMachine = UpdateStateMachine(currentVersionCode = 2)
        currentMachine.onCheckSucceeded(release)
        assertEquals(UpdateUiState.Current, currentMachine.state)
    }

    @Test
    fun `keeps the verified APK ready for installation`() {
        val machine = UpdateStateMachine(currentVersionCode = 1)
        val apk = File("update.apk")

        machine.onDownloadStarted(release)
        assertEquals(UpdateUiState.Downloading(release), machine.state)
        machine.onDownloadSucceeded(release, apk)

        assertEquals(UpdateUiState.ReadyToInstall(release, apk), machine.state)
    }

    @Test
    fun `turns check and download failures into a retryable error`() {
        val machine = UpdateStateMachine(currentVersionCode = 1)

        machine.onFailure()

        assertEquals(UpdateUiState.Error, machine.state)
    }
}

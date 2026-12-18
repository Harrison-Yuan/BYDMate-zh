package com.dika.app.ui.tech

import android.util.Log
import androidx.lifecycle.ViewModel
import com.dika.app.data.dtc.EcuFirmwareRepository
import com.dika.app.data.dtc.FirmwareUiState
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import javax.inject.Inject

/** The firmware window's own state: open. */
data class FirmwareWindowState(
    val open: Boolean = false,
)

/**
 * The block firmware row and window of «Диагностика». The screen merges [firmware] into
 * TechPanelUiState, so the scan, the tyre jobs and the check see each other. Opening the screen
 * compares the head-unit build only; the blocks are read on «Проверить сейчас» alone.
 */
@HiltViewModel
class EcuFirmwareViewModel @Inject constructor(
    private val firmwareRepository: EcuFirmwareRepository,
) : ViewModel() {

    val firmware: StateFlow<FirmwareUiState> = firmwareRepository.state

    private val _window = MutableStateFlow(FirmwareWindowState())
    val window: StateFlow<FirmwareWindowState> = _window.asStateFlow()

    init {
        firmwareRepository.refreshHuState()
    }

    /** A tap on the row: the window with the last saved check; nothing is read. */
    fun openDialog() {
        val st = firmware.value
        Log.i(TAG, "ui row tap hu_changed=${st.huChanged} checks=${st.history.size} phase=${st.phase}")
        _window.update { it.copy(open = true) }
    }

    fun closeDialog() {
        Log.i(TAG, "ui window closed")
        _window.update { it.copy(open = false) }
    }

    /** «Проверить сейчас»; the repository checks P again and ignores a tap while a check runs. */
    fun check(gear: Int?, serviceRunning: Boolean) {
        Log.i(TAG, "ui check tap gear=$gear service=$serviceRunning")
        firmwareRepository.check()
    }

    private companion object {
        const val TAG = "EcuFw"
    }
}

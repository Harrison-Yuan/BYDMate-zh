package com.bydmate.app.ui.tech

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bydmate.app.R
import com.bydmate.app.ui.settings.SettingHint

/**
 * The three vehicle diagnostics no stock screen offers, hosted by Settings -> Status.
 *
 * The rest of the old «Техника» tab went with that tab: state of charge, pack and motor temperatures,
 * fuel and tyre pressures are what the head unit already displays, and the assistant answers them
 * spoken from `get_car_health`. These three are not on any stock screen and are not speakable — a
 * fault-code erase has to be confirmed block by block, and learning tyre sensor IDs means holding each
 * sensor against the car while watching which slot it lands in. So they keep a screen, just a small
 * one inside the settings the driver already opens to read the diagnostic dump.
 */
@Composable
internal fun VehicleDiagnosticsBlock(
    viewModel: TechPanelViewModel = hiltViewModel(),
    tyreViewModel: TyreIdsViewModel = hiltViewModel(),
    firmwareViewModel: EcuFirmwareViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val panel by viewModel.uiState.collectAsStateWithLifecycle()
    val tpms by tyreViewModel.tpms.collectAsStateWithLifecycle()
    val tyreDialogOpen by tyreViewModel.open.collectAsStateWithLifecycle()
    val firmware by firmwareViewModel.firmware.collectAsStateWithLifecycle()
    val firmwareWindow by firmwareViewModel.window.collectAsStateWithLifecycle()
    // One state for all three: the scan, the tyre read and the firmware check queue behind each other
    // on the daemon, so they share the busy and gear gates rather than each polling its own.
    val state = panel.copy(tpms = tpms, tyreDialogOpen = tyreDialogOpen, firmware = firmware)

    Column(modifier = Modifier.fillMaxWidth()) {
        SectionHeader(stringResource(R.string.tech_card_diagnostics))
        DiagnosticsCard(
            state = state,
            onHint = viewModel::toggleHint,
            onScan = viewModel::scanDtc,
            onOpenDtc = viewModel::openDtcDialog,
            onOpenFirmware = firmwareViewModel::openDialog,
            modifier = Modifier.padding(top = 6.dp),
        )
        TyreIdsEntryCard(
            open = tyreDialogOpen,
            onOpen = { tyreViewModel.openDialog(state.gear, state.serviceRunning, state.diagBusy) },
            onHint = viewModel::toggleHint,
        )
    }

    if (state.dtcDialogOpen) {
        DtcScanDialog(
            state = state,
            onScan = viewModel::scanDtc,
            onSend = { viewModel.sendDtc(dtcLabels(context)) },
            onErase = viewModel::eraseDtc,
            onDismiss = viewModel::closeDtcDialog,
        )
    }

    if (state.tyreDialogOpen) {
        TyreIdsDialog(
            state = state,
            actions = TyreIdsActions(
                onTake = tyreViewModel::takeFromCar,
                onSave = tyreViewModel::editSet,
                onWrite = tyreViewModel::write,
                onUndo = tyreViewModel::undo,
                onStep = tyreViewModel::logStep,
                onParkAgain = tyreViewModel::onParkAgain,
                onProbe = tyreViewModel::probe,
            ),
            onDismiss = tyreViewModel::closeDialog,
        )
    }

    if (firmwareWindow.open) {
        EcuFirmwareDialog(
            state = state,
            window = firmwareWindow,
            onCheck = { firmwareViewModel.check(state.gear, state.serviceRunning) },
            onSend = { firmwareViewModel.send(firmwareLabels(context)) },
            onDismiss = firmwareViewModel::closeDialog,
        )
    }
}

/**
 * The sensor-ID window's entrance. It used to be a tap on the live pressure diagram, which travelled
 * with the readings that no longer have a screen — so this is the plain row it reduces to.
 */
@Composable
private fun TyreIdsEntryCard(open: Boolean, onOpen: () -> Unit, onHint: (String) -> Unit) {
    if (open) return
    TechCard(
        stringResource(R.string.tyre_title),
        hintKey = "tyres",
        onHint = onHint,
        modifier = Modifier.padding(top = 8.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .clickable(onClick = onOpen)
                .padding(vertical = 6.dp),
        ) {
            TechRow(
                label = stringResource(R.string.tech_tyre_ids_entry),
                value = stringResource(R.string.settings_status_action_open),
            )
            SettingHint(stringResource(R.string.tech_tyre_ids_entry_hint))
        }
    }
}

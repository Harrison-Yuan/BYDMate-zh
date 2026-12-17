package com.bydmate.app.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bydmate.app.R
import com.bydmate.app.ui.theme.BydTheme

/**
 * Standalone tab wrapper around the voice assistant.
 *
 * It is the console of the product, not a settings page: the screen opens on whether the voice loop
 * works and what the last round did, and the configuration lives behind them.
 */
@Composable
fun AssistantTabScreen(
    viewModel: SettingsViewModel = hiltViewModel(),
    console: AssistantConsoleViewModel = hiltViewModel(),
    onNavigateToAgentChat: () -> Unit = {},
    onNavigateToVoiceJournal: () -> Unit = {},
    onOpenAssistantSetup: () -> Unit = {},
    onTeach: (String) -> Unit = {},
) {
    val colors = BydTheme.colors
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val scrollState = rememberScrollState()

    // The three framework queries (key binding, overlay grant, microphone permission) have no
    // observable to subscribe to, and two of them change by leaving this screen: granting the overlay
    // opens a system page, and the accessibility binding is what the firmware force-stops on Android
    // 10. Re-read them on every resume so returning from a grant always shows the new truth.
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) console.refresh()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(colors.navyDark, colors.navyDeep)))
            .verticalScroll(scrollState)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(11.dp),
    ) {
        Text(
            text = stringResource(R.string.settings_section_assistant_title),
            color = colors.textPrimary,
            fontSize = 22.sp,
            fontWeight = FontWeight.Bold,
        )
        VoiceSettingsContent(
            state = state,
            viewModel = viewModel,
            console = console,
            onNavigateToVoiceJournal = onNavigateToVoiceJournal,
            onNavigateToAgentChat = onNavigateToAgentChat,
            onOpenAssistantSetup = onOpenAssistantSetup,
            onTeach = onTeach,
            paneScrollState = scrollState,
        )
    }
}

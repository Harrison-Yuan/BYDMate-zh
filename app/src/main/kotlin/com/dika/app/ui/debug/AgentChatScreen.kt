package com.dika.app.ui.debug

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dika.app.R
import com.dika.app.ui.components.BydBackButton
import com.dika.app.ui.theme.BydTheme
import com.dika.app.ui.theme.bydScreenBackground

/** Debug-only text chat with the agent; all labels come from the string resources. */
@Composable
fun AgentChatScreen(
    onBack: () -> Unit,
    viewModel: AgentChatViewModel = hiltViewModel(),
) {
    val colors = BydTheme.colors
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var input by remember { mutableStateOf("") }
    val listState = rememberLazyListState()

    LaunchedEffect(state.lines.size) {
        if (state.lines.isNotEmpty()) listState.animateScrollToItem(state.lines.size - 1)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .bydScreenBackground()
            .imePadding()
            .padding(16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            BydBackButton(onClick = onBack)
            Spacer(Modifier.width(12.dp))
            Text(
                stringResource(R.string.agent_chat_open),
                color = colors.textPrimary,
                style = MaterialTheme.typography.headlineLarge,
            )
            if (state.busy) {
                Spacer(Modifier.width(12.dp))
                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = colors.brand)
            }
        }
        Spacer(Modifier.height(8.dp))
        LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f).fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            items(state.lines) { line ->
                Row(modifier = Modifier.fillMaxWidth()) {
                    if (line.fromUser) Spacer(Modifier.weight(1f))
                    Surface(
                        color = if (line.fromUser) colors.brand.copy(alpha = 0.15f) else colors.cardSurface,
                        shape = RoundedCornerShape(14.dp),
                    ) {
                        Text(
                            line.text,
                            color = colors.textPrimary,
                            fontSize = 13.sp,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                                .widthIn(max = 600.dp),
                        )
                    }
                    if (!line.fromUser) Spacer(Modifier.weight(1f))
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = input,
                onValueChange = { input = it },
                modifier = Modifier.weight(1f),
                placeholder = { Text(stringResource(R.string.agent_chat_input_hint), color = colors.textMuted) },
                singleLine = true,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = colors.textPrimary,
                    unfocusedTextColor = colors.textPrimary,
                    focusedBorderColor = colors.brand,
                    unfocusedBorderColor = colors.cardBorder,
                    cursorColor = colors.brand,
                ),
            )
            Spacer(Modifier.width(8.dp))
            Button(
                onClick = { viewModel.send(input); input = "" },
                enabled = !state.busy && input.isNotBlank(),
                colors = ButtonDefaults.buttonColors(
                    containerColor = colors.brandStrong,
                    contentColor = colors.onBrand,
                ),
                modifier = Modifier.heightIn(min = 48.dp),
            ) { Text(stringResource(R.string.agent_chat_send)) }
        }
    }
}

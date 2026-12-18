package com.dika.app.ui.automation

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.automirrored.outlined.Send
import com.dika.app.data.automation.ActionDispatcher
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Chat
import androidx.compose.material.icons.outlined.RecordVoiceOver
import androidx.compose.ui.platform.LocalContext
import com.dika.app.ui.components.AppAlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.res.stringResource
import com.dika.app.R
import com.dika.app.data.local.entity.ActionDef
import com.dika.app.ui.components.AppLaunchPickerDialog
import com.dika.app.ui.theme.BydTheme

// --- Speak Action Controls (v3.6) ---

@Composable
internal fun SpeakActionControls(
    action: ActionDef,
    onUpdate: (ActionDef) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = BydTheme.colors
    var editing by remember { mutableStateOf(false) }
    val text = action.speakText()
    val preview = if (text.isNotBlank()) text else stringResource(R.string.automation_speak_text_label)

    Row(
        modifier = modifier
            .background(colors.cardSurface, RoundedCornerShape(8.dp))
            .border(1.dp, colors.cardBorder, RoundedCornerShape(8.dp))
            .clickable { editing = true }
            .heightIn(min = FIELD_HEIGHT)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = Icons.Outlined.RecordVoiceOver,
            contentDescription = null,
            tint = colors.accentTeal,
            modifier = Modifier.size(20.dp)
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = preview,
            fontSize = 16.sp,
            color = if (text.isBlank()) colors.textSecondary else colors.textPrimary,
            maxLines = 1
        )
    }

    if (editing) {
        SpeakEditDialog(
            initialText = text,
            onDismiss = { editing = false },
            onSave = { newText ->
                onUpdate(action.withSpeakText(newText))
                editing = false
            }
        )
    }
}

@Composable
private fun SpeakEditDialog(
    initialText: String,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit
) {
    val colors = BydTheme.colors
    var textValue by rememberSaveable { mutableStateOf(initialText) }
    val canSave = textValue.trim().isNotBlank() && textValue.length <= 200

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedTextColor = colors.textPrimary,
        unfocusedTextColor = colors.textPrimary,
        focusedBorderColor = colors.brand,
        unfocusedBorderColor = colors.cardBorder,
        focusedLabelColor = colors.brand,
        unfocusedLabelColor = colors.textSecondary,
        cursorColor = colors.brand
    )

    AppAlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.cardSurface,
        title = {
            Text(
                text = stringResource(R.string.automation_action_speak),
                color = colors.textPrimary,
                fontSize = 16.sp
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = textValue,
                    onValueChange = { if (it.length <= 200) textValue = it },
                    label = { Text(stringResource(R.string.automation_speak_text_label)) },
                    maxLines = 4,
                    shape = RoundedCornerShape(12.dp),
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { if (canSave) onSave(textValue.trim()) },
                enabled = canSave,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text(stringResource(R.string.automation_save_button), color = if (canSave) colors.brand else colors.textMuted)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(stringResource(R.string.automation_cancel_button), color = colors.textSecondary)
            }
        }
    )
}

// --- Agent Query Action Controls (v3.6) ---

@Composable
internal fun AgentQueryActionControls(
    action: ActionDef,
    onUpdate: (ActionDef) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = BydTheme.colors
    var editing by remember { mutableStateOf(false) }
    val prompt = action.agentPrompt()
    val preview = if (prompt.isNotBlank()) prompt else stringResource(R.string.automation_agent_prompt_label)

    Row(
        modifier = modifier
            .background(colors.cardSurface, RoundedCornerShape(8.dp))
            .border(1.dp, colors.cardBorder, RoundedCornerShape(8.dp))
            .clickable { editing = true }
            .heightIn(min = FIELD_HEIGHT)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = Icons.Outlined.Chat,
            contentDescription = null,
            tint = colors.accentTeal,
            modifier = Modifier.size(20.dp)
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = preview,
            fontSize = 16.sp,
            color = if (prompt.isBlank()) colors.textSecondary else colors.textPrimary,
            maxLines = 1
        )
    }

    if (editing) {
        AgentQueryEditDialog(
            initialPrompt = prompt,
            onDismiss = { editing = false },
            onSave = { newPrompt ->
                onUpdate(action.withAgentPrompt(newPrompt))
                editing = false
            }
        )
    }
}

@Composable
private fun AgentQueryEditDialog(
    initialPrompt: String,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit
) {
    val colors = BydTheme.colors
    var promptValue by rememberSaveable { mutableStateOf(initialPrompt) }
    val canSave = promptValue.trim().isNotBlank() && promptValue.length <= 500

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedTextColor = colors.textPrimary,
        unfocusedTextColor = colors.textPrimary,
        focusedBorderColor = colors.brand,
        unfocusedBorderColor = colors.cardBorder,
        focusedLabelColor = colors.brand,
        unfocusedLabelColor = colors.textSecondary,
        cursorColor = colors.brand
    )

    AppAlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.cardSurface,
        title = {
            Text(
                text = stringResource(R.string.automation_action_agent_query),
                color = colors.textPrimary,
                fontSize = 16.sp
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = promptValue,
                    onValueChange = { if (it.length <= 500) promptValue = it },
                    label = { Text(stringResource(R.string.automation_agent_prompt_label)) },
                    maxLines = 6,
                    shape = RoundedCornerShape(12.dp),
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { if (canSave) onSave(promptValue.trim()) },
                enabled = canSave,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text(stringResource(R.string.automation_save_button), color = if (canSave) colors.brand else colors.textMuted)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(stringResource(R.string.automation_cancel_button), color = colors.textSecondary)
            }
        }
    )
}

// --- App Launch Action Controls ---

@Composable
internal fun AppLaunchActionControls(
    action: ActionDef,
    onUpdate: (ActionDef) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = BydTheme.colors
    var editing by remember { mutableStateOf(false) }
    var pendingMinimize by remember(action) { mutableStateOf(action.appLaunchMinimize()) }
    val pkg = action.appLaunchPackageName()
    val label = action.appLaunchLabel()
    val preview = when {
        label.isNotBlank() -> label
        pkg.isNotBlank() -> pkg
        else -> stringResource(R.string.automation_tap_to_pick_app)
    }

    Row(
        modifier = modifier
            .background(colors.cardSurface, RoundedCornerShape(8.dp))
            .border(1.dp, colors.cardBorder, RoundedCornerShape(8.dp))
            .clickable { editing = true }
            .heightIn(min = FIELD_HEIGHT)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = Icons.Outlined.Apps,
            contentDescription = null,
            tint = colors.accentTeal,
            modifier = Modifier.size(20.dp)
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = preview,
            fontSize = 16.sp,
            color = if (label.isBlank() && pkg.isBlank()) colors.textSecondary else colors.textPrimary,
            maxLines = 1
        )
    }

    if (editing) {
        AppLaunchPickerDialog(
            currentPackage = pkg,
            showMinimizeToggle = true,
            initialMinimize = pendingMinimize,
            onMinimizeChanged = { pendingMinimize = it },
            onDismiss = {
                pendingMinimize = action.appLaunchMinimize()
                editing = false
            },
            onSelect = { newPkg, newLabel ->
                onUpdate(action.withAppLaunch(newPkg, newLabel, pendingMinimize))
                editing = false
            },
        )
    }
}

// --- App Close Action Controls (#280) ---

@Composable
internal fun AppCloseActionControls(
    action: ActionDef,
    onUpdate: (ActionDef) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = BydTheme.colors
    var editing by remember { mutableStateOf(false) }
    val pkg = action.appLaunchPackageName()
    val label = action.appLaunchLabel()
    val selfPackage = LocalContext.current.packageName

    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(colors.cardSurface, RoundedCornerShape(8.dp))
                .border(1.dp, colors.cardBorder, RoundedCornerShape(8.dp))
                .clickable { editing = true }
                .heightIn(min = FIELD_HEIGHT)
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Outlined.Apps,
                contentDescription = null,
                tint = colors.accentTeal,
                modifier = Modifier.size(20.dp)
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = label.ifBlank { pkg.ifBlank { stringResource(R.string.automation_tap_to_pick_app) } },
                fontSize = 16.sp,
                color = if (label.isBlank() && pkg.isBlank()) colors.textSecondary else colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Text(
            text = stringResource(R.string.automation_action_app_close_hint),
            fontSize = 14.sp,
            color = colors.textSecondary
        )
    }

    if (editing) {
        AppLaunchPickerDialog(
            currentPackage = pkg,
            excludedPackages = setOf(selfPackage),
            onDismiss = { editing = false },
            onSelect = { newPkg, newLabel ->
                onUpdate(action.withAppClose(newPkg, newLabel))
                editing = false
            },
        )
    }
}

// --- Media Key Action Controls (#212, #275) ---

@Composable
internal fun MediaKeyActionControls(payload: String?, modifier: Modifier = Modifier) {
    val colors = BydTheme.colors
    val icon = if (payload == "pause") Icons.Outlined.Pause else Icons.Outlined.PlayArrow
    val labelRes = ActionDispatcher.mediaKeyNameRes(payload) ?: R.string.automation_action_media_pause
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(colors.cardSurface, RoundedCornerShape(8.dp))
                .border(1.dp, colors.cardBorder, RoundedCornerShape(8.dp))
                .heightIn(min = FIELD_HEIGHT)
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = colors.accentTeal,
                modifier = Modifier.size(20.dp),
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = stringResource(labelRes),
                fontSize = 16.sp,
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Text(
            text = stringResource(R.string.automation_action_media_key_hint),
            fontSize = 14.sp,
            color = colors.textSecondary
        )
    }
}

// --- URL Action Controls ---

@Composable
internal fun UrlActionControls(
    action: ActionDef,
    onUpdate: (ActionDef) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = BydTheme.colors
    var editing by remember { mutableStateOf(false) }
    val url = action.urlString()
    val preview = if (url.isNotBlank()) url else stringResource(R.string.automation_tap_to_set_url)

    Row(
        modifier = modifier
            .background(colors.cardSurface, RoundedCornerShape(8.dp))
            .border(1.dp, colors.cardBorder, RoundedCornerShape(8.dp))
            .clickable { editing = true }
            .heightIn(min = FIELD_HEIGHT)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = Icons.Outlined.Link,
            contentDescription = null,
            tint = colors.accentTeal,
            modifier = Modifier.size(20.dp)
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = preview,
            fontSize = 16.sp,
            color = if (url.isBlank()) colors.textSecondary else colors.textPrimary,
            maxLines = 1
        )
    }

    if (editing) {
        UrlEditDialog(
            initialUrl = url,
            initialMinimize = action.urlMinimize(),
            onDismiss = { editing = false },
            onSave = { newUrl, newMinimize ->
                onUpdate(action.withUrl(newUrl, newMinimize))
                editing = false
            }
        )
    }
}

@Composable
private fun UrlEditDialog(
    initialUrl: String,
    initialMinimize: Boolean,
    onDismiss: () -> Unit,
    onSave: (String, Boolean) -> Unit
) {
    val colors = BydTheme.colors
    var urlText by remember { mutableStateOf(initialUrl) }
    var minimize by remember { mutableStateOf(initialMinimize) }
    val trimmed = urlText.trim()
    val urlValid = trimmed.matches(Regex("^[a-zA-Z][a-zA-Z0-9+.\\-]*:.+"))
    val canSave = trimmed.isNotBlank() && urlValid

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedTextColor = colors.textPrimary,
        unfocusedTextColor = colors.textPrimary,
        focusedBorderColor = colors.brand,
        unfocusedBorderColor = colors.cardBorder,
        focusedLabelColor = colors.brand,
        unfocusedLabelColor = colors.textSecondary,
        cursorColor = colors.brand,
        errorBorderColor = colors.socRed,
        errorLabelColor = colors.socRed
    )

    AppAlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.cardSurface,
        title = { Text(stringResource(R.string.automation_url_dialog_title), color = colors.textPrimary, fontSize = 16.sp) },
        text = {
            Column {
                OutlinedTextField(
                    value = urlText,
                    onValueChange = { urlText = it },
                    label = { Text(stringResource(R.string.automation_url_field_label)) },
                    singleLine = true,
                    isError = urlText.isNotBlank() && !urlValid,
                    shape = RoundedCornerShape(12.dp),
                    colors = fieldColors,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clickable { minimize = !minimize }
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(
                        checked = minimize,
                        onCheckedChange = { minimize = it },
                        colors = CheckboxDefaults.colors(
                            checkedColor = colors.brandStrong,
                            uncheckedColor = colors.cardBorder,
                            checkmarkColor = colors.onBrand
                        )
                    )
                    Text(
                        stringResource(R.string.automation_url_minimize_label),
                        fontSize = 16.sp,
                        color = colors.textPrimary
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { if (canSave) onSave(trimmed, minimize) },
                enabled = canSave,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text(stringResource(R.string.automation_save_button), color = if (canSave) colors.brand else colors.textMuted)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(stringResource(R.string.automation_cancel_button), color = colors.textSecondary)
            }
        }
    )
}

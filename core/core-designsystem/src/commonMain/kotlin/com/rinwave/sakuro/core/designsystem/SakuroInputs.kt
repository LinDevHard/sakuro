package com.rinwave.sakuro.core.designsystem

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.Eye
import com.composables.icons.lucide.EyeOff
import com.composables.icons.lucide.Lucide
import com.rinwave.sakuro.core.designsystem.resources.Res
import com.rinwave.sakuro.core.designsystem.resources.designsystem_hide_password
import com.rinwave.sakuro.core.designsystem.resources.designsystem_show_password
import org.jetbrains.compose.resources.stringResource

/** A single-line field. [supporting] explains it; while [error] is set, it takes that place. */
@Suppress("DEPRECATION") // masking has no replacement for value-based text fields yet
@Composable
fun SakuroTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    placeholder: String? = null,
    supporting: String? = null,
    error: String? = null,
    enabled: Boolean = true,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    masked: Boolean = false,
    leading: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    val note = error ?: supporting
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { FieldLabel(label) },
        placeholder = { FieldPlaceholder(placeholder) },
        supportingText = note?.let { { Text(it) } },
        isError = error != null,
        enabled = enabled,
        singleLine = true,
        shape = MaterialTheme.shapes.medium,
        visualTransformation = if (masked) PasswordVisualTransformation() else VisualTransformation.None,
        keyboardOptions = keyboardOptions,
        keyboardActions = keyboardActions,
        leadingIcon = leading,
        trailingIcon = trailing,
        colors = fieldColors(),
        modifier = modifier.fillMaxWidth(),
    )
}

/** The same field for callers that also control the selection, such as a prefilled link. */
@Composable
fun SakuroTextField(
    value: TextFieldValue,
    onValueChange: (TextFieldValue) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    placeholder: String? = null,
    error: String? = null,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { FieldLabel(label) },
        placeholder = { FieldPlaceholder(placeholder) },
        supportingText = error?.let { { Text(it) } },
        isError = error != null,
        singleLine = true,
        shape = MaterialTheme.shapes.medium,
        keyboardOptions = keyboardOptions,
        keyboardActions = keyboardActions,
        colors = fieldColors(),
        modifier = modifier.fillMaxWidth(),
    )
}

@Composable
private fun FieldLabel(text: String) = Text(text, maxLines = 1, overflow = TextOverflow.Ellipsis)

@Composable
private fun FieldPlaceholder(text: String?) {
    if (text != null) Text(text, color = SakuroColors.TextMuted.copy(alpha = 0.75f), maxLines = 1)
}

@Composable
private fun fieldColors() = OutlinedTextFieldDefaults.colors(
    unfocusedContainerColor = SakuroColors.Background.copy(alpha = 0.45f),
    focusedContainerColor = SakuroColors.Background.copy(alpha = 0.7f),
    unfocusedBorderColor = SakuroColors.Outline,
    focusedBorderColor = SakuroColors.AccentSakura,
)

/** A password field with a toggle that reveals the text. */
@Composable
fun SakuroPasswordField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    placeholder: String? = null,
    enabled: Boolean = true,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
) {
    var visible by remember { mutableStateOf(false) }
    SakuroTextField(
        value = value,
        onValueChange = onValueChange,
        label = label,
        modifier = modifier,
        placeholder = placeholder,
        enabled = enabled,
        keyboardOptions = keyboardOptions.copy(keyboardType = KeyboardType.Password, autoCorrectEnabled = false),
        keyboardActions = keyboardActions,
        masked = !visible,
        trailing = {
            IconButton(onClick = { visible = !visible }) {
                Icon(
                    if (visible) Lucide.EyeOff else Lucide.Eye,
                    stringResource(
                        if (visible) Res.string.designsystem_hide_password else Res.string.designsystem_show_password,
                    ),
                    tint = SakuroColors.TextMuted,
                    modifier = Modifier.size(SakuroSize.icon),
                )
            }
        },
    )
}

/** One option of a [SakuroSegmented] control. */
data class SakuroSegment<T>(val value: T, val label: String, val icon: ImageVector? = null)

/** A choice between a few equal options that are all worth seeing at once. */
@Composable
fun <T> SakuroSegmented(
    segments: List<SakuroSegment<T>>,
    selected: T,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val haptics = LocalHapticFeedback.current
    Row(
        modifier.fillMaxWidth().selectableGroup()
            .background(SakuroColors.Background.copy(alpha = 0.6f), MaterialTheme.shapes.medium)
            .padding(SakuroSpacing.xxs),
        horizontalArrangement = Arrangement.spacedBy(SakuroSpacing.xxs),
    ) {
        segments.forEach { segment ->
            val active = segment.value == selected
            val background by animateColorAsState(
                if (active) SakuroColors.Twilight else Color.Transparent,
                tween(SakuroMotion.SelectionMillis),
            )
            val tint by animateColorAsState(
                if (active) SakuroColors.TextPrimary else SakuroColors.TextMuted,
                tween(SakuroMotion.SelectionMillis),
            )
            Row(
                Modifier.weight(1f).heightIn(min = SakuroSize.touchTarget)
                    .clip(MaterialTheme.shapes.small)
                    .background(background)
                    .selectable(active, enabled = enabled, role = Role.RadioButton) {
                        if (!active) haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                        onSelect(segment.value)
                    }
                    .padding(horizontal = SakuroSpacing.xs),
                horizontalArrangement = Arrangement.spacedBy(SakuroSpacing.xs, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                segment.icon?.let { Icon(it, null, tint = tint, modifier = Modifier.size(18.dp)) }
                Text(
                    segment.label,
                    color = tint,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

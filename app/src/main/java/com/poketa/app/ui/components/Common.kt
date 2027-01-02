package com.poketa.app.ui.components

import android.os.Build
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDefaults
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextFieldColors
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.poketa.app.R
import com.poketa.app.ui.sound.SoundPlayer
import com.poketa.app.ui.theme.LocalUiEffects
import com.poketa.app.ui.theme.PoketaMotion
import com.poketa.app.ui.theme.PoketaSpacing
import com.poketa.app.ui.theme.PoketaTheme
import com.poketa.app.ui.theme.UiEffects
import com.poketa.app.ui.theme.poketaPressScale
import com.poketa.app.ui.theme.rememberMotionEnabled
import com.poketa.app.ui.theme.tabular
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

class Feedback(
    private val view: View,
    private val effects: UiEffects,
    private val context: android.content.Context
) {
    fun tap() {
        vibrate(if (Build.VERSION.SDK_INT >= 30) HapticFeedbackConstants.CONTEXT_CLICK else HapticFeedbackConstants.KEYBOARD_TAP)
        play(R.raw.poketa_tap)
    }

    fun success() {
        vibrate(if (Build.VERSION.SDK_INT >= 30) HapticFeedbackConstants.CONFIRM else HapticFeedbackConstants.LONG_PRESS)
        play(R.raw.poketa_success)
    }

    fun error() {
        vibrate(if (Build.VERSION.SDK_INT >= 30) HapticFeedbackConstants.REJECT else HapticFeedbackConstants.LONG_PRESS)
        play(R.raw.poketa_error)
    }

    fun coin() {
        vibrate(if (Build.VERSION.SDK_INT >= 30) HapticFeedbackConstants.CONFIRM else HapticFeedbackConstants.KEYBOARD_TAP)
        play(R.raw.poketa_coin)
    }

    private fun play(resId: Int) {
        if (effects.soundEnabled && effects.soundVolume > 0f) {
            SoundPlayer.play(context, resId, effects.soundVolume)
        }
    }

    private fun vibrate(type: Int) {
        if (effects.hapticsEnabled) {
            view.performHapticFeedback(type)
        }
    }
}

@Composable
fun rememberFeedback(): Feedback {
    val view = LocalView.current
    val effects = LocalUiEffects.current
    val context = LocalContext.current
    return remember(view, effects, context) { Feedback(view, effects, context) }
}

@Composable
fun PoketaCard(
    modifier: Modifier = Modifier,
    containerColor: Color = PoketaTheme.colors.card,
    onClick: (() -> Unit)? = null,
    contentPadding: PaddingValues = PaddingValues(PoketaSpacing.lg),
    content: @Composable ColumnScope.() -> Unit
) {
    val colors = PoketaTheme.colors
    val shape = MaterialTheme.shapes.medium
    val borderColor = if (containerColor == colors.card) colors.cardBorder else Color.Transparent
    val base = modifier
        .fillMaxWidth()
        .clip(shape)
        .background(containerColor)
        .then(if (borderColor != Color.Transparent) Modifier.border(1.dp, borderColor, shape) else Modifier)
    if (onClick != null) {
        val interactionSource = remember { MutableInteractionSource() }
        Column(
            modifier = base
                .poketaPressScale(interactionSource)
                .clickable(interactionSource = interactionSource, indication = androidx.compose.material3.ripple(), onClick = onClick)
                .padding(contentPadding),
            content = content
        )
    } else {
        Column(modifier = base.padding(contentPadding), content = content)
    }
}

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier, trailing: (@Composable () -> Unit)? = null) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.titleMedium,
            color = PoketaTheme.colors.ink,
            modifier = Modifier.weight(1f, fill = false),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        trailing?.invoke()
    }
}

@Composable
fun Pill(
    text: String,
    container: Color,
    modifier: Modifier = Modifier,
    content: Color = PoketaTheme.colors.ink
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(container)
            .padding(horizontal = PoketaSpacing.md, vertical = PoketaSpacing.xs),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = content,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun PrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    icon: ImageVector? = null
) {
    val colors = PoketaTheme.colors
    val interactionSource = remember { MutableInteractionSource() }
    Button(
        onClick = onClick,
        enabled = enabled,
        interactionSource = interactionSource,
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .poketaPressScale(interactionSource, enabled),
        shape = MaterialTheme.shapes.large,
        colors = ButtonDefaults.buttonColors(
            containerColor = colors.lime,
            contentColor = colors.onLime,
            disabledContainerColor = colors.disabledContainer,
            disabledContentColor = colors.disabledContent
        ),
        contentPadding = PaddingValues(horizontal = PoketaSpacing.xl, vertical = PoketaSpacing.md)
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(PoketaSpacing.sm))
        }
        Text(text, style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center)
    }
}

@Composable
fun SecondaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    icon: ImageVector? = null,
    danger: Boolean = false
) {
    val colors = PoketaTheme.colors
    val interactionSource = remember { MutableInteractionSource() }
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        interactionSource = interactionSource,
        modifier = modifier
            .heightIn(min = PoketaSpacing.minTouchTarget)
            .poketaPressScale(interactionSource, enabled),
        shape = MaterialTheme.shapes.large,
        border = BorderStroke(
            1.dp,
            if (danger) colors.danger.copy(alpha = 0.55f) else colors.cardBorder
        ),
        colors = ButtonDefaults.outlinedButtonColors(
            contentColor = if (danger) colors.danger else colors.ink
        ),
        contentPadding = PaddingValues(horizontal = PoketaSpacing.lg, vertical = PoketaSpacing.sm)
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(PoketaSpacing.xs + 2.dp))
        }
        Text(text, style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center)
    }
}

@Composable
fun SmallAddButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    val colors = PoketaTheme.colors
    val interactionSource = remember { MutableInteractionSource() }
    Box(
        modifier = modifier
            .heightIn(min = PoketaSpacing.minTouchTarget)
            .poketaPressScale(interactionSource, enabled)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                enabled = enabled,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        Button(
            onClick = onClick,
            enabled = enabled,
            interactionSource = interactionSource,
            modifier = Modifier.heightIn(min = 36.dp),
            shape = RoundedCornerShape(50),
            colors = ButtonDefaults.buttonColors(
                containerColor = colors.ink,
                contentColor = if (colors.isDark) colors.onLime else colors.lime
            ),
            contentPadding = PaddingValues(horizontal = PoketaSpacing.md, vertical = 0.dp)
        ) {
            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(PoketaSpacing.xs))
            Text(text, style = MaterialTheme.typography.labelMedium)
        }
    }
}

@Composable
fun PoketaTopBar(
    title: String,
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
    useGlass: Boolean = false,
    applyStatusBarPadding: Boolean = false,
    actions: @Composable RowScope.() -> Unit = {}
) {
    val colors = PoketaTheme.colors
    val rowContent: @Composable () -> Unit = {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .then(if (applyStatusBarPadding) Modifier.statusBarsPadding() else Modifier)
                .padding(horizontal = PoketaSpacing.sm, vertical = PoketaSpacing.xs + 2.dp)
                .heightIn(min = PoketaSpacing.minTouchTarget),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (onBack != null) {
                IconButton(onClick = onBack, modifier = Modifier.size(PoketaSpacing.minTouchTarget)) {
                    Icon(
                        Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Kembali",
                        tint = colors.ink
                    )
                }
            } else {
                Spacer(Modifier.width(PoketaSpacing.md))
            }
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                color = colors.ink,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            actions()
        }
    }

    if (useGlass) {
        GlassSurface(
            modifier = modifier.fillMaxWidth(),
            shape = RoundedCornerShape(bottomStart = 20.dp, bottomEnd = 20.dp),
            shadowElevation = 4.dp
        ) {
            rowContent()
        }
    } else {
        Box(modifier = modifier.fillMaxWidth()) {
            rowContent()
        }
    }
}

@Composable
fun EmptyState(
    icon: ImageVector,
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null
) {
    val colors = PoketaTheme.colors
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = PoketaSpacing.xxl, vertical = PoketaSpacing.xxxl - 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .size(64.dp)
                .clip(CircleShape)
                .background(colors.limeSoft),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = colors.limeDeep, modifier = Modifier.size(30.dp))
        }
        Spacer(Modifier.height(PoketaSpacing.md))
        Text(title, style = MaterialTheme.typography.titleMedium, color = colors.ink, textAlign = TextAlign.Center)
        Spacer(Modifier.height(PoketaSpacing.xs))
        Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = colors.inkSoft, textAlign = TextAlign.Center)
        if (actionLabel != null && onAction != null) {
            Spacer(Modifier.height(PoketaSpacing.lg))
            SecondaryButton(text = actionLabel, onClick = onAction)
        }
    }
}

@Composable
fun ConfirmDialog(
    title: String,
    text: String,
    confirmText: String = "Ya, lanjutkan",
    dismissText: String = "Batal",
    danger: Boolean = false,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    val colors = PoketaTheme.colors
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.glassStrongFallback,
        shape = MaterialTheme.shapes.large,
        title = { Text(title, style = MaterialTheme.typography.titleLarge, color = colors.ink) },
        text = { Text(text, style = MaterialTheme.typography.bodyMedium, color = colors.inkSoft) },
        confirmButton = {
            TextButton(onClick = onConfirm, modifier = Modifier.heightIn(min = PoketaSpacing.minTouchTarget)) {
                Text(
                    confirmText,
                    color = if (danger) colors.danger else colors.limeDeep,
                    style = MaterialTheme.typography.labelLarge
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = PoketaSpacing.minTouchTarget)) {
                Text(dismissText, color = colors.inkSoft, style = MaterialTheme.typography.labelLarge)
            }
        }
    )
}

@Composable
fun PoketaProgressBar(
    fraction: Float,
    modifier: Modifier = Modifier,
    color: Color = PoketaTheme.colors.limeDeep,
    track: Color = PoketaTheme.colors.track,
    height: Dp = 10.dp
) {
    val clamped = fraction.coerceIn(0f, 1f)
    val motionEnabled = rememberMotionEnabled(pauseWhenAiBusy = true)
    val animatedFraction by animateFloatAsState(
        targetValue = clamped,
        animationSpec = PoketaMotion.enterTween(
            durationMs = if (motionEnabled) PoketaMotion.PROGRESS_DURATION_MS else 0
        ),
        label = "progress-fill"
    )
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .clip(RoundedCornerShape(50))
            .background(track)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight()
                .graphicsLayer {
                    scaleX = animatedFraction
                    transformOrigin = TransformOrigin(0f, 0.5f)
                }
                .clip(RoundedCornerShape(50))
                .background(color)
        )
    }
}

@Composable
fun SegmentedTabs(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = PoketaTheme.colors
    val motionEnabled = rememberMotionEnabled()
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(50))
            .background(colors.segmentedTrack)
            .border(1.dp, colors.cardBorder.copy(alpha = 0.6f), RoundedCornerShape(50))
            .padding(PoketaSpacing.xs),
        horizontalArrangement = Arrangement.spacedBy(PoketaSpacing.xs)
    ) {
        options.forEachIndexed { index, option ->
            val selected = index == selectedIndex
            val bgColor by animateColorAsState(
                targetValue = if (selected) colors.card else Color.Transparent,
                animationSpec = PoketaMotion.enterTween(if (motionEnabled) 220 else 0),
                label = "tab-bg"
            )
            val txtColor by animateColorAsState(
                targetValue = if (selected) colors.ink else colors.inkSoft,
                animationSpec = PoketaMotion.enterTween(if (motionEnabled) 220 else 0),
                label = "tab-text"
            )
            Box(
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 42.dp)
                    .clip(RoundedCornerShape(50))
                    .background(bgColor)
                    .clickable { onSelect(index) }
                    .padding(horizontal = PoketaSpacing.xs, vertical = PoketaSpacing.sm),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = option,
                    style = MaterialTheme.typography.labelMedium,
                    color = txtColor,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                    maxLines = 2,
                    textAlign = TextAlign.Center,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

val poketaFieldColors: TextFieldColors
    @Composable get() {
        val colors = PoketaTheme.colors
        return OutlinedTextFieldDefaults.colors(
            focusedBorderColor = colors.limeDeep,
            unfocusedBorderColor = colors.cardBorder,
            focusedLabelColor = colors.limeDeep,
            unfocusedLabelColor = colors.inkSoft,
            focusedContainerColor = colors.card,
            unfocusedContainerColor = colors.card,
            cursorColor = colors.limeDeep,
            focusedTextColor = colors.ink,
            unfocusedTextColor = colors.ink,
            focusedPlaceholderColor = colors.inkSoft.copy(alpha = 0.7f),
            unfocusedPlaceholderColor = colors.inkSoft.copy(alpha = 0.7f),
            focusedLeadingIconColor = colors.limeDeep,
            unfocusedLeadingIconColor = colors.inkSoft
        )
    }

@Composable
fun AmountField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    label: String = "Nominal",
    supportingText: String? = null
) {
    OutlinedTextField(
        value = value,
        onValueChange = { raw ->
            val digits = raw.filter { it.isDigit() }.take(12)
            onValueChange(digits)
        },
        label = { Text(label) },
        prefix = { Text("Rp ") },
        textStyle = MaterialTheme.typography.bodyLarge.tabular(),
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        shape = MaterialTheme.shapes.small,
        colors = poketaFieldColors,
        supportingText = supportingText?.let { { Text(it) } },
        modifier = modifier.fillMaxWidth()
    )
}

@Composable
fun PoketaTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    singleLine: Boolean = true,
    supportingText: String? = null,
    maxLength: Int = 200
) {
    OutlinedTextField(
        value = value,
        onValueChange = { onValueChange(it.take(maxLength)) },
        label = { Text(label) },
        singleLine = singleLine,
        shape = MaterialTheme.shapes.small,
        colors = poketaFieldColors,
        supportingText = supportingText?.let { { Text(it) } },
        modifier = modifier.fillMaxWidth()
    )
}

@Composable
fun <T> PoketaDropdown(
    label: String,
    options: List<T>,
    selected: T?,
    optionLabel: (T) -> String,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String = "Pilih"
) {
    val colors = PoketaTheme.colors
    var expanded by remember { mutableStateOf(false) }
    Column(modifier = modifier.fillMaxWidth()) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = colors.inkSoft)
        Spacer(Modifier.height(PoketaSpacing.xs))
        Box {
            OutlinedButton(
                onClick = { expanded = true },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp),
                shape = MaterialTheme.shapes.small,
                border = BorderStroke(1.dp, colors.cardBorder),
                colors = ButtonDefaults.outlinedButtonColors(
                    containerColor = colors.card,
                    contentColor = colors.ink
                ),
                contentPadding = PaddingValues(horizontal = PoketaSpacing.md + 2.dp)
            ) {
                Text(
                    text = selected?.let(optionLabel) ?: placeholder,
                    modifier = Modifier.weight(1f),
                    textAlign = TextAlign.Start,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.bodyMedium
                )
                Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = null, tint = colors.inkSoft)
            }
            DropdownMenu(
                expanded = expanded,
                onDismissRequest = { expanded = false },
                containerColor = colors.card
            ) {
                options.forEach { option ->
                    DropdownMenuItem(
                        text = {
                            Text(
                                optionLabel(option),
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.ink
                            )
                        },
                        trailingIcon = {
                            if (option == selected) {
                                Icon(
                                    Icons.Rounded.Check,
                                    contentDescription = null,
                                    tint = colors.limeDeep,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        },
                        onClick = {
                            expanded = false
                            onSelect(option)
                        }
                    )
                }
            }
        }
    }
}

@Composable
fun SwitchRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    enabled: Boolean = true
) {
    val colors = PoketaTheme.colors
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = PoketaSpacing.minTouchTarget)
            .padding(vertical = PoketaSpacing.xs + 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                title,
                style = MaterialTheme.typography.bodyLarge,
                color = if (enabled) colors.ink else colors.disabledContent
            )
            if (subtitle != null) {
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = colors.inkSoft)
            }
        }
        Spacer(Modifier.width(PoketaSpacing.md))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            enabled = enabled,
            colors = SwitchDefaults.colors(
                checkedThumbColor = colors.onLime,
                checkedTrackColor = colors.lime,
                uncheckedThumbColor = colors.switchUncheckedThumb,
                uncheckedTrackColor = colors.switchUncheckedTrack,
                uncheckedBorderColor = Color.Transparent
            )
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PoketaDatePickerDialog(
    initial: LocalDate,
    onPick: (LocalDate) -> Unit,
    onDismiss: () -> Unit,
    title: String = "Pilih tanggal"
) {
    val colors = PoketaTheme.colors
    val initialMillis = initial.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
    val state = rememberDatePickerState(initialSelectedDateMillis = initialMillis)
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                onClick = {
                    val millis = state.selectedDateMillis
                    if (millis != null) {
                        onPick(Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate())
                    } else {
                        onDismiss()
                    }
                },
                modifier = Modifier.heightIn(min = PoketaSpacing.minTouchTarget)
            ) {
                Text("Pilih", color = colors.limeDeep, style = MaterialTheme.typography.labelLarge)
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = PoketaSpacing.minTouchTarget)
            ) {
                Text("Batal", color = colors.inkSoft, style = MaterialTheme.typography.labelLarge)
            }
        },
        colors = DatePickerDefaults.colors(containerColor = colors.glassStrongFallback)
    ) {
        DatePicker(
            state = state,
            title = {
                Text(
                    title,
                    modifier = Modifier.padding(start = PoketaSpacing.xxl, top = PoketaSpacing.lg),
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.ink
                )
            },
            colors = DatePickerDefaults.colors(containerColor = colors.glassStrongFallback)
        )
    }
}

private val dateButtonFormatter: DateTimeFormatter =
    DateTimeFormatter.ofPattern("d MMM yyyy", Locale.forLanguageTag("id-ID"))

fun formatDateButton(date: LocalDate): String = date.format(dateButtonFormatter)

val LocalAppSnackbarHostState = staticCompositionLocalOf<SnackbarHostState?> { null }

@Composable
fun PoketaSnackbarHost(hostState: SnackbarHostState, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    SnackbarHost(hostState = hostState, modifier = modifier) { data ->
        Snackbar(
            snackbarData = data,
            shape = RoundedCornerShape(16.dp),
            containerColor = scheme.inverseSurface,
            contentColor = scheme.inverseOnSurface,
            actionColor = scheme.inversePrimary,
            dismissActionContentColor = scheme.inverseOnSurface.copy(alpha = 0.78f),
            modifier = Modifier.padding(horizontal = PoketaSpacing.md, vertical = PoketaSpacing.sm)
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PoketaSheet(
    onDismiss: () -> Unit,
    content: @Composable ColumnScope.() -> Unit
) {
    val colors = PoketaTheme.colors
    val sheetState = rememberBottomSheetState(
        initialValue = SheetValue.Hidden,
        enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded)
    )
    val appSnackbarHostState = LocalAppSnackbarHostState.current
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = colors.glassStrongFallback,
        scrimColor = Color.Black.copy(alpha = if (colors.isDark) 0.56f else 0.36f),
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        dragHandle = {
            BottomSheetDefaults.DragHandle(color = colors.cardBorder)
        }
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            // imePadding() placed BEFORE verticalScroll() so focused inputs stay above the keyboard.
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .imePadding()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = PoketaSpacing.xl)
                    .padding(bottom = PoketaSpacing.xxl)
            ) {
                content()
            }
            if (appSnackbarHostState != null) {
                PoketaSnackbarHost(
                    hostState = appSnackbarHostState,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .imePadding()
                )
            }
        }
    }
}

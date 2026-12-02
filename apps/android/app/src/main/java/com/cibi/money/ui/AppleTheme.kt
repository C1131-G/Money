@file:Suppress("ktlint:standard:function-naming")

package com.cibi.money.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** iOS-style semantic colors that Material's scheme has no slot for. */
@Immutable
data class AppleColors(
    val groupedBackground: Color,
    val cell: Color,
    val fill: Color,
    val separator: Color,
    val secondaryLabel: Color,
    val tertiaryLabel: Color,
    val green: Color,
    val red: Color,
    val orange: Color,
)

private val LightApple =
    AppleColors(
        groupedBackground = Color(0xFFF2F2F7),
        cell = Color.White,
        fill = Color(0xFFE9E9EE),
        separator = Color(0xFFC6C6C8),
        secondaryLabel = Color(0xFF6E6E73),
        tertiaryLabel = Color(0xFFAEAEB2),
        green = Color(0xFF248A3D),
        red = Color(0xFFD70015),
        orange = Color(0xFFC93400),
    )

private val DarkApple =
    AppleColors(
        groupedBackground = Color.Black,
        cell = Color(0xFF1C1C1E),
        fill = Color(0xFF2C2C2E),
        separator = Color(0xFF38383A),
        secondaryLabel = Color(0xFF98989F),
        tertiaryLabel = Color(0xFF636366),
        green = Color(0xFF30D158),
        red = Color(0xFFFF453A),
        orange = Color(0xFFFF9F0A),
    )

val LocalAppleColors = staticCompositionLocalOf { LightApple }

object Apple {
    val colors: AppleColors
        @Composable get() = LocalAppleColors.current

    /** Page gutter shared by every screen so content edges line up. */
    val gutter = 20.dp
    val cellShape = RoundedCornerShape(22.dp)
    val controlShape = RoundedCornerShape(14.dp)

    /** Critically damped: settles without overshoot, the iOS default for UI state. */
    fun <T> settle() = spring<T>(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow)
}

private val indigoLight = Color(0xFF5856D6)
private val indigoDark = Color(0xFF7D7AFF)

// iOS text styles, mapped onto Material slots. Large text gets negative tracking, small text positive.
private val appleTypography =
    Typography(
        displaySmall = TextStyle(fontSize = 34.sp, lineHeight = 41.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.sp),
        headlineLarge = TextStyle(fontSize = 34.sp, lineHeight = 41.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.6).sp),
        headlineMedium = TextStyle(fontSize = 28.sp, lineHeight = 34.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.4).sp),
        headlineSmall = TextStyle(fontSize = 22.sp, lineHeight = 28.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.3).sp),
        titleLarge = TextStyle(fontSize = 20.sp, lineHeight = 25.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.2).sp),
        titleMedium = TextStyle(fontSize = 17.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.2).sp),
        titleSmall = TextStyle(fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.1).sp),
        bodyLarge = TextStyle(fontSize = 17.sp, lineHeight = 22.sp, letterSpacing = (-0.2).sp),
        bodyMedium = TextStyle(fontSize = 15.sp, lineHeight = 20.sp, letterSpacing = (-0.1).sp),
        bodySmall = TextStyle(fontSize = 13.sp, lineHeight = 18.sp, letterSpacing = 0.sp),
        labelLarge = TextStyle(fontSize = 17.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.2).sp),
        labelMedium = TextStyle(fontSize = 13.sp, lineHeight = 18.sp, fontWeight = FontWeight.Medium, letterSpacing = 0.sp),
        labelSmall = TextStyle(fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.Medium, letterSpacing = 0.1.sp),
    )

private val appleShapes =
    Shapes(
        extraSmall = RoundedCornerShape(8.dp),
        small = RoundedCornerShape(10.dp),
        medium = RoundedCornerShape(12.dp),
        large = RoundedCornerShape(16.dp),
        extraLarge = RoundedCornerShape(22.dp),
    )

@Composable
fun AppleTheme(content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    val apple = if (dark) DarkApple else LightApple
    val scheme =
        if (dark) {
            darkColorScheme(
                primary = indigoDark,
                onPrimary = Color.White,
                primaryContainer = Color(0xFF26254F),
                onPrimaryContainer = Color(0xFFD9D8FF),
                background = apple.groupedBackground,
                onBackground = Color.White,
                surface = apple.groupedBackground,
                onSurface = Color.White,
                surfaceVariant = apple.fill,
                onSurfaceVariant = apple.secondaryLabel,
                surfaceContainerLowest = apple.cell,
                surfaceContainerLow = apple.cell,
                surfaceContainer = Color(0xF21C1C1E),
                // Dialogs sit on the cell color so filled fields (#2C2C2E) stay visible on them.
                surfaceContainerHigh = apple.cell,
                surfaceContainerHighest = Color(0xFF3A3A3C),
                outline = apple.separator,
                outlineVariant = apple.separator,
                error = apple.red,
                errorContainer = Color(0xFF3D1512),
                onErrorContainer = Color(0xFFFFB4AB),
            )
        } else {
            lightColorScheme(
                primary = indigoLight,
                onPrimary = Color.White,
                primaryContainer = Color(0xFFE6E6FA),
                onPrimaryContainer = Color(0xFF2E2C8F),
                background = apple.groupedBackground,
                onBackground = Color.Black,
                surface = apple.groupedBackground,
                onSurface = Color.Black,
                surfaceVariant = apple.fill,
                onSurfaceVariant = apple.secondaryLabel,
                surfaceContainerLowest = apple.cell,
                surfaceContainerLow = apple.cell,
                surfaceContainer = Color(0xF7F9F9F9),
                surfaceContainerHigh = Color.White,
                surfaceContainerHighest = apple.fill,
                outline = apple.separator,
                outlineVariant = apple.separator,
                error = apple.red,
                errorContainer = Color(0xFFFFE4E2),
                onErrorContainer = Color(0xFF8A0010),
            )
        }
    androidx.compose.runtime.CompositionLocalProvider(LocalAppleColors provides apple) {
        MaterialTheme(colorScheme = scheme, typography = appleTypography, shapes = appleShapes, content = content)
    }
}

/** Large title with an optional secondary line, as at the top of an iOS screen. */
@Composable
fun LargeTitle(
    title: String,
    subtitle: String? = null,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth().padding(top = 8.dp, bottom = 4.dp)) {
        Text(title, style = MaterialTheme.typography.headlineLarge)
        if (subtitle != null) {
            Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = Apple.colors.secondaryLabel)
        }
    }
}

/** Header above a grouped section: small, secondary, and inset to align with cell text. */
@Composable
fun SectionHeader(
    text: String,
    modifier: Modifier = Modifier,
    trailing: String? = null,
) {
    Row(
        modifier = modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 24.dp, bottom = 8.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        Text(text, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
        if (trailing != null) Text(trailing, style = MaterialTheme.typography.bodySmall, color = Apple.colors.secondaryLabel)
    }
}

/** Explanatory text under a grouped section. */
@Composable
fun SectionFooter(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = Apple.colors.secondaryLabel,
) {
    Text(
        text,
        style = MaterialTheme.typography.bodySmall,
        color = color,
        modifier = modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 8.dp),
    )
}

/** An inset grouped container. Children are rows; use [CellDivider] between them. */
@Composable
fun InsetGroup(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier = modifier.fillMaxWidth().clip(Apple.cellShape).background(Apple.colors.cell),
        content = content,
    )
}

/** Hairline separator inset from the leading edge, so it aligns with the row text. */
@Composable
fun CellDivider(start: androidx.compose.ui.unit.Dp = 16.dp) {
    HorizontalDivider(modifier = Modifier.padding(start = start), thickness = 0.5.dp, color = Apple.colors.separator)
}

/** A list row: at least 48 dp tall, 16 dp horizontal inset, optional tap action. */
@Composable
fun CellRow(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    enabled: Boolean = true,
    contentPadding: PaddingValues = PaddingValues(horizontal = 16.dp, vertical = 11.dp),
    content: @Composable RowScope.() -> Unit,
) {
    // iOS rows highlight gray the moment they are touched, instead of a ripple.
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val highlight by animateColorAsState(
        if (pressed && onClick != null && enabled) Apple.colors.fill else Color.Transparent,
        spring(stiffness = if (pressed) Spring.StiffnessHigh else Spring.StiffnessMediumLow),
        label = "rowHighlight",
    )
    val clickModifier =
        if (onClick != null) {
            Modifier.clickable(interactionSource = interaction, indication = null, enabled = enabled, role = Role.Button, onClick = onClick)
        } else {
            Modifier
        }
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .background(highlight)
                .then(clickModifier)
                .padding(contentPadding),
        verticalAlignment = Alignment.CenterVertically,
        content = content,
    )
}

/** A row that is itself an action: tinted (or destructive red) text, like iOS Settings. */
@Composable
fun ActionCell(
    text: String,
    onClick: () -> Unit,
    enabled: Boolean = true,
    destructive: Boolean = false,
) {
    val color =
        when {
            !enabled -> Apple.colors.tertiaryLabel
            destructive -> Apple.colors.red
            else -> MaterialTheme.colorScheme.primary
        }
    CellRow(onClick = onClick, enabled = enabled) {
        Text(text, style = MaterialTheme.typography.bodyLarge, color = color)
    }
}

/** Press feedback that starts on touch-down and springs back, never waiting for release. */
@Composable
private fun pressScale(interaction: MutableInteractionSource): Float {
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.97f else 1f, Apple.settle(), label = "press")
    return scale
}

/** Large filled button (iOS "borderedProminent", large control size). */
@Composable
fun PrimaryButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    color: Color = MaterialTheme.colorScheme.primary,
    content: @Composable RowScope.() -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.heightIn(min = 52.dp).scale(pressScale(interaction)),
        shape = CircleShape,
        interactionSource = interaction,
        colors =
            ButtonDefaults.buttonColors(
                containerColor = color,
                contentColor = Color.White,
                disabledContainerColor = Apple.colors.fill,
                disabledContentColor = Apple.colors.tertiaryLabel,
            ),
        content = content,
    )
}

/** Tinted button (iOS "bordered"): a soft fill of the accent with accent text. */
@Composable
fun TintedButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    tint: Color = MaterialTheme.colorScheme.primary,
    content: @Composable RowScope.() -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.heightIn(min = 44.dp).scale(pressScale(interaction)),
        shape = CircleShape,
        interactionSource = interaction,
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        colors =
            ButtonDefaults.buttonColors(
                containerColor = tint.copy(alpha = 0.14f),
                contentColor = tint,
                disabledContainerColor = Apple.colors.fill,
                disabledContentColor = Apple.colors.tertiaryLabel,
            ),
        content = content,
    )
}

/** Filled rounded text field with a floating label and no underline, like an iOS form field. */
@Composable
fun AppleTextField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    label: @Composable (() -> Unit)? = null,
    singleLine: Boolean = false,
    minLines: Int = 1,
    maxLines: Int = if (singleLine) 1 else Int.MAX_VALUE,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
) {
    val fill = Apple.colors.fill
    TextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier,
        label = label,
        singleLine = singleLine,
        minLines = minLines,
        maxLines = maxLines,
        visualTransformation = visualTransformation,
        keyboardOptions = keyboardOptions,
        keyboardActions = keyboardActions,
        shape = Apple.controlShape,
        colors =
            TextFieldDefaults.colors(
                focusedContainerColor = fill,
                unfocusedContainerColor = fill,
                disabledContainerColor = fill,
                focusedIndicatorColor = Color.Transparent,
                unfocusedIndicatorColor = Color.Transparent,
                disabledIndicatorColor = Color.Transparent,
                unfocusedLabelColor = Apple.colors.secondaryLabel,
            ),
    )
}

/** Round completion control, as in Reminders: an empty ring that fills with the accent. */
@Composable
fun CompletionCircle(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    tint: Color = MaterialTheme.colorScheme.primary,
    mark: ImageVector = Icons.Filled.Check,
) {
    val haptics = LocalHapticFeedback.current
    val pop = rememberPop(checked)
    val fill by animateColorAsState(if (checked) tint else Color.Transparent, Apple.settle(), label = "fill")
    val ring by animateColorAsState(if (checked) tint else Apple.colors.tertiaryLabel, Apple.settle(), label = "ring")
    val markScale by animateFloatAsState(
        if (checked) 1f else 0.4f,
        spring(dampingRatio = 0.7f, stiffness = Spring.StiffnessMedium),
        label = "mark",
    )
    Box(
        modifier =
            modifier
                .size(48.dp)
                .toggleable(value = checked, role = Role.Checkbox, onValueChange = {
                    haptics.performHapticFeedback(if (it) HapticFeedbackType.ToggleOn else HapticFeedbackType.ToggleOff)
                    onCheckedChange(it)
                }),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier =
                Modifier
                    .size(24.dp)
                    .scale(pop)
                    .clip(CircleShape)
                    .background(fill)
                    .border(1.5.dp, ring, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            if (checked) {
                Icon(
                    mark,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(16.dp).scale(markScale),
                )
            }
        }
    }
}

/**
 * iOS segmented control: a recessed track with a raised thumb that slides to the selection.
 * Each segment keeps a 48 dp tap height.
 */
@Composable
fun SegmentedControl(
    options: List<String>,
    selectedIndex: Int?,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptics = LocalHapticFeedback.current
    BoxWithConstraints(
        modifier =
            modifier
                .fillMaxWidth()
                .height(48.dp)
                .clip(CircleShape)
                .background(Apple.colors.fill)
                .padding(3.dp),
    ) {
        val segmentWidth = maxWidth / options.size
        if (selectedIndex != null) {
            val offset by animateDpAsState(segmentWidth * selectedIndex, Apple.settle(), label = "thumb")
            Box(
                modifier =
                    Modifier
                        .offset(x = offset)
                        .width(segmentWidth)
                        .fillMaxHeight()
                        .shadow(2.dp, CircleShape)
                        .clip(CircleShape)
                        .background(if (isSystemInDarkTheme()) Color(0xFF636366) else Color.White),
            )
        }
        Row(modifier = Modifier.fillMaxWidth()) {
            options.forEachIndexed { index, option ->
                val selected = index == selectedIndex
                Box(
                    modifier =
                        Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .selectable(selected = selected, role = Role.Tab, onClick = {
                                if (!selected) haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                                onSelect(index)
                            }),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        option,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

/** Capsule toggle for multi-choice sets that may wrap (weekdays, repeat rules, filters). */
@Composable
fun ChoicePill(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val primary = MaterialTheme.colorScheme.primary
    val background by animateColorAsState(if (selected) primary else Apple.colors.fill, Apple.settle(), label = "pill")
    val foreground by animateColorAsState(
        if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
        Apple.settle(),
        label = "pillText",
    )
    val interaction = remember { MutableInteractionSource() }
    val haptics = LocalHapticFeedback.current
    Surface(
        selected = selected,
        onClick = {
            haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
            onClick()
        },
        modifier = modifier.heightIn(min = 48.dp).scale(pressScale(interaction)),
        shape = CircleShape,
        color = background,
        contentColor = foreground,
        interactionSource = interaction,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 18.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            Text(text, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
        }
    }
}

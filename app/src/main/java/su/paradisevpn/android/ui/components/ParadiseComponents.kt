package su.paradisevpn.android.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.material3.ButtonColors
import androidx.compose.ui.graphics.Shape
import androidx.compose.foundation.Image
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import su.paradisevpn.android.ui.theme.ParadiseShape
import androidx.compose.material3.Button as MaterialButton
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedCard as Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import su.paradisevpn.android.R
import su.paradisevpn.android.ui.i18n.tr
import su.paradisevpn.android.ui.theme.ParadiseBrandSans
import su.paradisevpn.android.ui.theme.ParadiseMono
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.TextStyle

@Composable
fun ParadiseBrand(
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    markSize: Dp = 26.dp,
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        ParadiseLogoMark(
            modifier = Modifier.size(markSize),
            contentDescription = if (compact) "Paradise VPN" else null,
        )
        if (!compact) {
            Row(
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = "paradise",
                    style = TextStyle(
                        fontFamily = ParadiseBrandSans,
                        fontWeight = FontWeight.Bold,
                        fontSize = 24.sp,
                        letterSpacing = (-1.1).sp,
                    ),
                )
                Text(
                    text = "VPN",
                    modifier = Modifier.padding(top = 2.dp),
                    fontFamily = ParadiseMono,
                    fontSize = 9.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/**
 * Gives custom Paradise surfaces one stable accessibility node instead of a
 * clickable container plus separately focusable icon/text descendants.
 */
fun Modifier.paradiseAction(
    label: String,
    action: () -> Unit,
    enabled: Boolean = true,
    semanticRole: Role = Role.Button,
    isSelected: Boolean? = null,
    statusDescription: String? = null,
): Modifier = composed {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.98f else 1f,
        animationSpec = tween(if (isPressed) 90 else 180),
        label = "pressScale"
    )

    this.graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
        .clickable(
            interactionSource = interactionSource,
            indication = LocalIndication.current,
            enabled = enabled,
            onClickLabel = label,
            role = semanticRole,
            onClick = action,
        )
        .clearAndSetSemantics {
            contentDescription = label
            role = semanticRole
            isSelected?.let { selected = it }
            statusDescription?.let { stateDescription = it }
            if (!enabled) disabled()
            onClick(label = label) {
                if (enabled) {
                    action()
                    true
                } else {
                    false
                }
            }
        }
}

/**
 * Makes the full labelled row the toggle target while the visual Switch or
 * Checkbox remains a single, non-duplicated accessibility child.
 */
fun Modifier.paradiseToggle(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    enabled: Boolean = true,
    semanticRole: Role = Role.Switch,
): Modifier = composed {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.98f else 1f,
        animationSpec = spring(dampingRatio = 0.7f, stiffness = Spring.StiffnessMedium),
        label = "togglePressScale"
    )

    this.graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
        .toggleable(
            value = checked,
            enabled = enabled,
            role = semanticRole,
            onValueChange = onCheckedChange,
            interactionSource = interactionSource,
            indication = LocalIndication.current,
        )
        .clearAndSetSemantics {
            contentDescription = label
            role = semanticRole
            toggleableState = if (checked) ToggleableState.On else ToggleableState.Off
            if (!enabled) disabled()
            onClick(label = label) {
                if (enabled) {
                    onCheckedChange(!checked)
                    true
                } else {
                    false
                }
            }
        }
}

@Composable
fun IconTile(
    icon: ImageVector,
    modifier: Modifier = Modifier,
    tint: Color? = null,
    containerColor: Color? = null,
) {
    Surface(
        modifier = modifier,
        shape = ParadiseShape,
        color = containerColor ?: MaterialTheme.colorScheme.surfaceContainerHighest,
        contentColor = tint ?: MaterialTheme.colorScheme.primary,
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            modifier = Modifier.padding(10.dp).size(20.dp),
        )
    }
}

@Composable
fun MetricPill(
    icon: ImageVector,
    text: String,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.heightIn(min = 38.dp),
        shape = ParadiseShape,
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Box(
            modifier = Modifier.fillMaxHeight(),
            contentAlignment = Alignment.Center,
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                    tint = MaterialTheme.colorScheme.primary,
                )
                Spacer(Modifier.width(6.dp))
                Text(text, style = MaterialTheme.typography.labelMedium, maxLines = 1)
            }
        }
    }
}

@Composable
fun ExpressiveCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainer,
    content: @Composable () -> Unit,
) {
    val cardModifier = if (onClick != null) {
        modifier
            .fillMaxWidth()
            .clip(ParadiseShape)
            .clickable(onClick = onClick)
    } else {
        modifier.fillMaxWidth()
    }

    Card(
        modifier = cardModifier,
        shape = ParadiseShape,
        colors = CardDefaults.cardColors(containerColor = containerColor),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
    ) {
        content()
    }
}

@Composable
internal fun paradisePrimaryColors() = ButtonDefaults.buttonColors(
    containerColor = MaterialTheme.colorScheme.onSurface,
    contentColor = MaterialTheme.colorScheme.background,
)

@Composable
fun ParadiseButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    shape: Shape = ParadiseShape,
    colors: ButtonColors = paradisePrimaryColors(),
    contentPadding: PaddingValues = ButtonDefaults.ContentPadding,
    border: BorderStroke? = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
    content: @Composable RowScope.() -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.98f else 1f,
        animationSpec = tween(if (pressed) 90 else 180),
        label = "buttonPress",
    )
    MaterialButton(
        onClick = onClick,
        modifier = modifier.defaultMinSize(minWidth = 48.dp, minHeight = 48.dp).graphicsLayer {
            scaleX = scale
            scaleY = scale
        },
        enabled = enabled,
        shape = shape,
        colors = colors,
        elevation = null,
        border = border,
        contentPadding = contentPadding,
        interactionSource = interaction,
        content = content,
    )
}

@Composable
fun ParadiseTonalButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    shape: Shape = ParadiseShape,
    colors: ButtonColors = ButtonDefaults.filledTonalButtonColors(),
    contentPadding: PaddingValues = ButtonDefaults.ContentPadding,
    content: @Composable RowScope.() -> Unit,
) = ParadiseButton(onClick, modifier, enabled, shape, colors, contentPadding, content = content)

@Composable
fun ParadiseOutlinedButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    shape: Shape = ParadiseShape,
    colors: ButtonColors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.onSurface),
    contentPadding: PaddingValues = ButtonDefaults.ContentPadding,
    content: @Composable RowScope.() -> Unit,
) = ParadiseButton(onClick, modifier, enabled, shape, colors, contentPadding, content = content)

@Composable
fun ExpressiveButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable () -> Unit,
) {
    ParadiseButton(
        onClick = onClick,
        modifier = modifier
            .fillMaxWidth()
            .height(56.dp),
        enabled = enabled,
        shape = ParadiseShape,
        content = { content() }
    )
}

@Composable
fun paradiseBottomClearance(): Dp {
    val navigation = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    return navigation + 92.dp
}

@Composable
fun ParadiseBottomSpacer() {
    Spacer(Modifier.height(paradiseBottomClearance()))
}

/**
 * Site wordmark symbol rendered as a native vector and tinted with the theme ink.
 */
@Composable
fun ParadiseLogoMark(
    modifier: Modifier = Modifier,
    contentDescription: String? = null,
    tint: Color = MaterialTheme.colorScheme.onSurface,
) {
    Image(
        painter = painterResource(R.drawable.paradise_editorial_mark),
        contentDescription = contentDescription,
        modifier = modifier,
        contentScale = ContentScale.Fit,
        colorFilter = ColorFilter.tint(tint),
    )
}

@Composable
fun ParadiseDecisionDialog(
    onDismissRequest: () -> Unit,
    title: String,
    confirmLabel: String,
    onConfirm: () -> Unit,
    dismissLabel: String = tr("Отмена", "Cancel"),
    confirmEnabled: Boolean = true,
    destructive: Boolean = false,
    icon: ImageVector? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Dialog(onDismissRequest = onDismissRequest) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = ParadiseShape,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        ) {
            Column(Modifier.fillMaxWidth().padding(20.dp)) {
                if (icon != null) {
                    IconTile(
                        icon = icon,
                        tint = if (destructive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                        containerColor = if (destructive) {
                            MaterialTheme.colorScheme.errorContainer
                        } else {
                            MaterialTheme.colorScheme.primaryContainer
                        },
                    )
                    Spacer(Modifier.height(14.dp))
                }
                Text(title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(8.dp))
                content()
                Spacer(Modifier.height(20.dp))
                ParadiseButton(
                    onClick = onConfirm,
                    enabled = confirmEnabled,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
                    shape = ParadiseShape,
                    colors = if (destructive) {
                        ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.error,
                            contentColor = MaterialTheme.colorScheme.onError,
                        )
                    } else {
                        paradisePrimaryColors()
                    },
                ) {
                    Text(confirmLabel, fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.height(8.dp))
                ParadiseOutlinedButton(
                    onClick = onDismissRequest,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
                    shape = ParadiseShape,
                ) {
                    Text(dismissLabel, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

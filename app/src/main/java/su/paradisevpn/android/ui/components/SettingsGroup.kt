package su.paradisevpn.android.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.ZeroCornerSize
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import su.paradisevpn.android.ui.theme.ParadiseShape
import androidx.compose.material3.OutlinedCard as Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import su.paradisevpn.android.ui.i18n.tr

@Composable
fun SettingsGroup(
    title: String,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Text(
            text = title,
            modifier = Modifier.padding(start = 6.dp, bottom = 8.dp),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = ParadiseShape,
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
            border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            content = content
        )
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
fun SettingsRow(
    icon: ImageVector,
    title: String,
    subtitle: String? = null,
    onClick: (() -> Unit)? = null,
    trailingContent: (@Composable () -> Unit)? = null,
    checked: Boolean? = null,
    modifier: Modifier = Modifier,
) {
    val label = if (subtitle.isNullOrBlank()) title else "$title. $subtitle"
    val actionModifier = when {
        onClick == null -> Modifier
        checked != null -> Modifier.paradiseToggle(
            label = label,
            checked = checked,
            onCheckedChange = { onClick() },
            semanticRole = Role.Switch,
        )
        else -> Modifier.paradiseAction(label = label, action = onClick)
    }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .then(actionModifier)
            .padding(horizontal = 18.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconTile(icon)
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 14.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
            if (!subtitle.isNullOrBlank()) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
        if (trailingContent != null) {
            trailingContent()
        }
    }
}

@Composable
fun ParadiseSwitch(
    checked: Boolean,
    onCheckedChange: ((Boolean) -> Unit)?,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    label: String = "",
) {
    val colors = MaterialTheme.colorScheme
    val track by animateColorAsState(
        targetValue = if (checked) colors.inversePrimary else if (colors.background.luminance() > 0.5f) colors.onSurfaceVariant else colors.outline,
        label = "switchTrack",
    )
    val thumbOffset by animateDpAsState(
        targetValue = if (checked) 12.dp else (-12).dp,
        label = "switchThumb",
    )
    val thumb = if (checked && colors.inversePrimary.luminance() > 0.30f) {
        Color(0xFF16120F)
    } else {
        Color(0xFFFAF9F6)
    }
    val interaction = if (onCheckedChange != null) {
        Modifier.paradiseToggle(
            label = label,
            checked = checked,
            onCheckedChange = onCheckedChange,
            semanticRole = Role.Switch,
            enabled = enabled,
        )
    } else {
        Modifier
    }
    Box(
        modifier = modifier.defaultMinSize(minWidth = 56.dp, minHeight = 48.dp).then(interaction),
        contentAlignment = Alignment.Center,
    ) {
        val alpha = if (enabled) 1f else 0.45f
        Box(
            modifier = Modifier.size(width = 56.dp, height = 32.dp)
                .background(track.copy(alpha = alpha), ParadiseShape),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                Modifier.offset(x = thumbOffset).size(24.dp)
                    .background(thumb.copy(alpha = alpha), ParadiseShape),
            )
        }
    }
}

private val WhitelistSegmentShape = ParadiseShape.copy(
    topEnd = ZeroCornerSize,
    bottomEnd = ZeroCornerSize,
)
private val BlacklistSegmentShape = ParadiseShape.copy(
    topStart = ZeroCornerSize,
    bottomStart = ZeroCornerSize,
)

@Composable
fun RoutingListSelector(isWhitelist: Boolean, onWhitelistChange: (Boolean) -> Unit) {
    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
        SegmentedButton(
            selected = isWhitelist,
            onClick = { onWhitelistChange(true) },
            shape = WhitelistSegmentShape,
            icon = {},
        ) {
            Text(tr("Белый список", "Whitelist"), style = MaterialTheme.typography.labelLarge)
        }
        SegmentedButton(
            selected = !isWhitelist,
            onClick = { onWhitelistChange(false) },
            shape = BlacklistSegmentShape,
            icon = {},
        ) {
            Text(tr("Чёрный список", "Blacklist"), style = MaterialTheme.typography.labelLarge)
        }
    }
}

/**
 * Android 17 Expressive Tile Button with smooth squircle-to-circle morphing.
 */
@Composable
fun ExpressiveTileButton(
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    label: String? = null,
    enabled: Boolean = true,
) {
    val cornerRadius by animateDpAsState(
        targetValue = if (selected) 24.dp else 999.dp,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMediumLow),
        label = "tileCorner"
    )
    val containerColor by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHighest,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "tileBg"
    )
    val contentColor by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "tileFg"
    )

    Surface(
        modifier = modifier
            .size(56.dp)
            .clip(ParadiseShape)
            .clickable(enabled = enabled, onClick = onClick),
        shape = ParadiseShape,
        color = containerColor,
        contentColor = contentColor,
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                modifier = Modifier.size(24.dp),
            )
        }
    }
}

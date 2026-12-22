package com.opendoc.scanner.core.designsystem.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.opendoc.scanner.core.designsystem.icons.OpenDocIcons
import com.opendoc.scanner.core.designsystem.theme.OpenDocMonoDataStyle
import com.opendoc.scanner.core.designsystem.theme.OpenDocTheme

@Composable
fun OpenDocTopBar(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    navigationIcon: ImageVector? = null,
    navigationDescription: String? = null,
    onNavigationClick: (() -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {}
) {
    val colors = OpenDocTheme.colors
    val dimens = OpenDocTheme.dimens

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(colors.surfaceCanvas)
            .statusBarsPadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(60.dp)
                .padding(horizontal = dimens.spaceMd),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (navigationIcon != null && onNavigationClick != null) {
                OpenDocIconAction(
                    icon = navigationIcon,
                    contentDescription = navigationDescription ?: "Back",
                    onClick = onNavigationClick
                )
                Spacer(modifier = Modifier.width(dimens.spaceXs))
            } else {
                Spacer(modifier = Modifier.width(dimens.spaceXs))
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge,
                    color = colors.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(dimens.spaceXs),
                content = actions
            )
        }
        HorizontalDivider(thickness = dimens.hairlineBorder, color = colors.outlineSubtle)
    }
}

@Composable
fun OpenDocIconAction(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color = OpenDocTheme.colors.onSurface,
    enabled: Boolean = true
) {
    val dimens = OpenDocTheme.dimens
    Box(
        modifier = modifier
            .size(dimens.touchTargetMin)
            .clip(RoundedCornerShape(dimens.radiusControl))
            .clickable(
                enabled = enabled,
                role = Role.Button,
                onClick = onClick
            )
            .semantics { this.contentDescription = contentDescription },
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (enabled) tint else tint.copy(alpha = 0.38f),
            modifier = Modifier.size(22.dp)
        )
    }
}

@Composable
fun OpenDocPrimaryButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    loading: Boolean = false
) {
    val colors = OpenDocTheme.colors
    val dimens = OpenDocTheme.dimens

    Button(
        onClick = onClick,
        enabled = enabled && !loading,
        modifier = modifier.defaultMinSize(minHeight = dimens.touchTargetMin),
        shape = RoundedCornerShape(dimens.radiusControl),
        colors = ButtonDefaults.buttonColors(
            containerColor = colors.brandPrimary,
            contentColor = colors.onBrandPrimary,
            disabledContainerColor = colors.outlineSubtle,
            disabledContentColor = colors.onSurfaceMuted
        ),
        contentPadding = PaddingValues(horizontal = dimens.spaceLg, vertical = dimens.spaceMd)
    ) {
        if (loading) {
            CircularProgressIndicator(
                modifier = Modifier.size(18.dp),
                strokeWidth = 2.dp,
                color = colors.onBrandPrimary
            )
            Spacer(modifier = Modifier.width(dimens.spaceSm))
        } else if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(dimens.spaceSm))
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun OpenDocSecondaryButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    enabled: Boolean = true
) {
    val colors = OpenDocTheme.colors
    val dimens = OpenDocTheme.dimens

    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.defaultMinSize(minHeight = dimens.touchTargetMin),
        shape = RoundedCornerShape(dimens.radiusControl),
        border = BorderStroke(dimens.hairlineBorder, colors.outlineStrong),
        colors = ButtonDefaults.outlinedButtonColors(
            contentColor = colors.onSurface,
            disabledContentColor = colors.onSurfaceMuted
        ),
        contentPadding = PaddingValues(horizontal = dimens.spaceLg, vertical = dimens.spaceMd)
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(dimens.spaceSm))
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun OpenDocSearchField(
    query: String,
    onQueryChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    onSearchSubmit: () -> Unit = {}
) {
    val colors = OpenDocTheme.colors
    val dimens = OpenDocTheme.dimens

    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(dimens.touchTargetMin)
            .clip(RoundedCornerShape(dimens.radiusInput))
            .background(colors.surfaceElevated)
            .border(dimens.hairlineBorder, colors.outlineSubtle, RoundedCornerShape(dimens.radiusInput))
            .padding(horizontal = dimens.spaceMd),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = OpenDocIcons.Search,
            contentDescription = null,
            tint = colors.onSurfaceMuted,
            modifier = Modifier.size(20.dp)
        )
        Spacer(modifier = Modifier.width(dimens.spaceSm))
        Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
            if (query.isEmpty()) {
                Text(
                    text = placeholder,
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurfaceMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            BasicTextField(
                value = query,
                onValueChange = onQueryChange,
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyMedium.copy(color = colors.onSurface),
                cursorBrush = SolidColor(colors.brandPrimary),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { onSearchSubmit() }),
                modifier = Modifier.fillMaxWidth()
            )
        }
        if (query.isNotEmpty()) {
            OpenDocIconAction(
                icon = OpenDocIcons.Close,
                contentDescription = "Clear search",
                onClick = { onQueryChange("") },
                tint = colors.onSurfaceMuted,
                modifier = Modifier.size(36.dp)
            )
        }
    }
}

@Composable
fun OpenDocSectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    trailingActionLabel: String? = null,
    onTrailingAction: (() -> Unit)? = null
) {
    val colors = OpenDocTheme.colors
    val dimens = OpenDocTheme.dimens

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = dimens.spaceLg, bottom = dimens.spaceSm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = colors.onSurface
        )
        if (trailingActionLabel != null && onTrailingAction != null) {
            Box(
                modifier = Modifier
                    .defaultMinSize(minHeight = 36.dp)
                    .clip(RoundedCornerShape(dimens.radiusControl))
                    .clickable(role = Role.Button, onClick = onTrailingAction)
                    .padding(horizontal = dimens.spaceSm, vertical = dimens.spaceXs),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = trailingActionLabel,
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.brandPrimary
                )
            }
        }
    }
}

@Composable
fun OpenDocToolRow(
    icon: ImageVector,
    title: String,
    description: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    trailingMeta: String? = null
) {
    val colors = OpenDocTheme.colors
    val dimens = OpenDocTheme.dimens

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(dimens.radiusCard))
            .clickable(role = Role.Button, onClick = onClick),
        shape = RoundedCornerShape(dimens.radiusCard),
        color = colors.surfaceCard,
        border = BorderStroke(dimens.hairlineBorder, colors.outlineSubtle)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = 64.dp)
                .padding(horizontal = dimens.spaceMd, vertical = dimens.spaceMd),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(dimens.radiusControl))
                    .background(colors.brandContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = colors.onBrandContainer,
                    modifier = Modifier.size(20.dp)
                )
            }
            Spacer(modifier = Modifier.width(dimens.spaceMd))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceMuted,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (!trailingMeta.isNullOrBlank()) {
                Spacer(modifier = Modifier.width(dimens.spaceSm))
                Text(
                    text = trailingMeta,
                    style = OpenDocMonoDataStyle,
                    color = colors.onSurfaceMuted
                )
            }
        }
    }
}

@Composable
fun OpenDocEmptyState(
    icon: ImageVector,
    title: String,
    explanation: String,
    actionLabel: String,
    onAction: () -> Unit,
    modifier: Modifier = Modifier,
    secondaryActionLabel: String? = null,
    onSecondaryAction: (() -> Unit)? = null
) {
    val colors = OpenDocTheme.colors
    val dimens = OpenDocTheme.dimens

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(dimens.radiusCard),
        color = colors.surfaceCard,
        border = BorderStroke(dimens.hairlineBorder, colors.outlineSubtle)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(dimens.spaceXl),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .size(52.dp)
                    .clip(RoundedCornerShape(dimens.radiusCard))
                    .background(colors.surfaceElevated),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = colors.brandPrimary,
                    modifier = Modifier.size(26.dp)
                )
            }
            Spacer(modifier = Modifier.height(dimens.spaceLg))
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                color = colors.onSurface
            )
            Spacer(modifier = Modifier.height(dimens.spaceSm))
            Text(
                text = explanation,
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onSurfaceMuted
            )
            Spacer(modifier = Modifier.height(dimens.spaceLg))
            Row(
                horizontalArrangement = Arrangement.spacedBy(dimens.spaceSm),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OpenDocPrimaryButton(
                    label = actionLabel,
                    onClick = onAction
                )
                if (secondaryActionLabel != null && onSecondaryAction != null) {
                    OpenDocSecondaryButton(
                        label = secondaryActionLabel,
                        onClick = onSecondaryAction
                    )
                }
            }
        }
    }
}

@Composable
fun OpenDocErrorBanner(
    message: String,
    recoveryLabel: String,
    onRecover: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = OpenDocTheme.colors
    val dimens = OpenDocTheme.dimens

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(dimens.radiusCard),
        color = colors.statusDangerContainer,
        border = BorderStroke(dimens.hairlineBorder, colors.statusDanger.copy(alpha = 0.45f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(dimens.spaceMd),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = colors.statusDanger,
                modifier = Modifier.weight(1f)
            )
            Spacer(modifier = Modifier.width(dimens.spaceSm))
            Box(
                modifier = Modifier
                    .defaultMinSize(minHeight = dimens.touchTargetMin)
                    .clip(RoundedCornerShape(dimens.radiusControl))
                    .clickable(role = Role.Button, onClick = onRecover)
                    .padding(horizontal = dimens.spaceMd),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = recoveryLabel,
                    style = MaterialTheme.typography.labelLarge,
                    color = colors.statusDanger
                )
            }
        }
    }
}

@Composable
fun OpenDocLoadingRows(
    count: Int = 3,
    modifier: Modifier = Modifier
) {
    val colors = OpenDocTheme.colors
    val dimens = OpenDocTheme.dimens

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(dimens.spaceSm)
    ) {
        repeat(count) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(68.dp)
                    .clip(RoundedCornerShape(dimens.radiusCard))
                    .background(colors.surfaceCard)
                    .border(dimens.hairlineBorder, colors.outlineSubtle, RoundedCornerShape(dimens.radiusCard))
                    .padding(dimens.spaceMd),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(width = 36.dp, height = 46.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(colors.surfaceElevated)
                )
                Spacer(modifier = Modifier.width(dimens.spaceMd))
                Column(modifier = Modifier.weight(1f)) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.55f)
                            .height(14.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(colors.surfaceElevated)
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.32f)
                            .height(10.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(colors.surfaceElevated)
                    )
                }
            }
        }
    }
}

data class OpenDocNavDestination(
    val id: String,
    val label: String,
    val icon: ImageVector
)

@Composable
fun OpenDocBottomNavBar(
    destinations: List<OpenDocNavDestination>,
    selectedId: String,
    onSelect: (String) -> Unit,
    onScanClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = OpenDocTheme.colors
    val dimens = OpenDocTheme.dimens
    val leftItems = destinations.take(2)
    val rightItems = destinations.drop(2).take(2)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(colors.surfaceCard)
    ) {
        HorizontalDivider(thickness = dimens.hairlineBorder, color = colors.outlineSubtle)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .height(68.dp)
                .padding(horizontal = dimens.spaceSm),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            leftItems.forEach { item ->
                BottomNavItem(
                    item = item,
                    selected = item.id == selectedId,
                    onClick = { onSelect(item.id) },
                    modifier = Modifier.weight(1f)
                )
            }

            // Focal accent reserved for the primary optical scan trigger.
            Box(
                modifier = Modifier
                    .padding(horizontal = dimens.spaceSm)
                    .size(52.dp)
                    .clip(CircleShape)
                    .background(colors.accentFocal)
                    .clickable(role = Role.Button, onClick = onScanClick)
                    .semantics { contentDescription = "Scan document" },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = OpenDocIcons.Scan,
                    contentDescription = null,
                    tint = colors.onAccentFocal,
                    modifier = Modifier.size(24.dp)
                )
            }

            rightItems.forEach { item ->
                BottomNavItem(
                    item = item,
                    selected = item.id == selectedId,
                    onClick = { onSelect(item.id) },
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun BottomNavItem(
    item: OpenDocNavDestination,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = OpenDocTheme.colors
    val dimens = OpenDocTheme.dimens
    val tint = if (selected) colors.brandPrimary else colors.onSurfaceMuted

    Column(
        modifier = modifier
            .defaultMinSize(minHeight = dimens.touchTargetMin)
            .clip(RoundedCornerShape(dimens.radiusControl))
            .clickable(role = Role.Tab, onClick = onClick)
            .padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .background(if (selected) colors.brandContainer else Color.Transparent)
                .padding(horizontal = 12.dp, vertical = 4.dp),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = item.icon,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(20.dp)
            )
        }
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = item.label,
            style = MaterialTheme.typography.labelSmall,
            color = tint,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

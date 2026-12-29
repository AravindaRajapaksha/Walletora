package com.example.myapplication.walletora.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.myapplication.walletora.domain.model.ThemeMode
import com.example.myapplication.walletora.ui.WalletoraUiState
import com.example.myapplication.walletora.ui.WalletoraViewModel
import com.example.myapplication.walletora.ui.components.WalletoraCard
import com.example.myapplication.walletora.ui.components.WalletoraTopBar
import com.example.myapplication.walletora.ui.theme.*

/**
 * Dedicated Appearance settings screen (`More -> Settings -> Appearance`) offering
 * Light Mode, Dark Mode, and System Default (Match Device Theme) with Electric Indigo
 * mini-UI previews and immediate persistence through DataStore.
 */
@Composable
fun AppearanceScreen(
    state: WalletoraUiState,
    viewModel: WalletoraViewModel,
    onBack: () -> Unit,
) {
    AppearanceScreenContent(
        selectedTheme = state.prefs.themeMode,
        onSelectTheme = { mode -> viewModel.updateThemeMode(mode) },
        onBack = onBack,
    )
}

@Composable
fun AppearanceScreenContent(
    selectedTheme: ThemeMode,
    onSelectTheme: (ThemeMode) -> Unit,
    onBack: () -> Unit,
) {
    val systemDark = isSystemInDarkTheme()
    val effectiveDark = when (selectedTheme) {
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
        ThemeMode.SYSTEM -> systemDark
    }

    Scaffold(
        topBar = {
            WalletoraTopBar(
                title = "Appearance",
                subtitle = "Electric Indigo design system",
                onBack = onBack,
            )
        },
        containerColor = MaterialTheme.colorScheme.background,
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .consumeWindowInsets(innerPadding)
                .selectableGroup(),
            contentPadding = PaddingValues(
                start = WalletoraSpacing.md,
                end = WalletoraSpacing.md,
                top = innerPadding.calculateTopPadding() + WalletoraSpacing.xs,
                bottom = innerPadding.calculateBottomPadding() + 36.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(WalletoraSpacing.md),
        ) {
            item {
                Text(
                    text = "Choose how Walletora looks on your device.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            item {
                ThemeOptionCard(
                    mode = ThemeMode.LIGHT,
                    title = "Light Mode",
                    subtitle = "Always use Walletora's Electric Indigo light theme regardless of system settings.",
                    icon = Icons.Rounded.LightMode,
                    selected = selectedTheme == ThemeMode.LIGHT,
                    onClick = { onSelectTheme(ThemeMode.LIGHT) },
                    preview = { LightThemeMiniPreview() },
                )
            }

            item {
                ThemeOptionCard(
                    mode = ThemeMode.DARK,
                    title = "Dark Mode",
                    subtitle = "Always use Walletora's Electric Indigo dark theme regardless of system settings.",
                    icon = Icons.Rounded.DarkMode,
                    selected = selectedTheme == ThemeMode.DARK,
                    onClick = { onSelectTheme(ThemeMode.DARK) },
                    preview = { DarkThemeMiniPreview() },
                )
            }

            item {
                ThemeOptionCard(
                    mode = ThemeMode.SYSTEM,
                    title = "System Default",
                    badgeText = "Match Device Theme",
                    subtitle = "Automatically follows your Android phone's current light or dark theme without restarting.",
                    icon = Icons.Rounded.PhoneAndroid,
                    selected = selectedTheme == ThemeMode.SYSTEM,
                    onClick = { onSelectTheme(ThemeMode.SYSTEM) },
                    preview = { SystemSplitMiniPreview() },
                )
            }

            item {
                WalletoraCard(containerColor = MaterialTheme.colorScheme.surfaceVariant) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Palette,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp),
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = "Active appearance: ${if (effectiveDark) "Dark" else "Light"} (${selectedTheme.displayName})",
                                style = MaterialTheme.typography.titleSmall,
                            )
                            Text(
                                text = "Theme changes apply immediately across every screen, calendar picker, dialog, and lock screen while keeping your custom account and category colors intact.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ThemeOptionCard(
    mode: ThemeMode,
    title: String,
    subtitle: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    badgeText: String? = null,
    preview: @Composable () -> Unit,
) {
    val semantic = WalletoraThemeTokens.semantic
    val borderColor = if (selected) MaterialTheme.colorScheme.primary else semantic.cardBorder
    val borderWidth = if (selected) 2.dp else 1.dp
    val containerColor = if (selected) {
        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.28f)
    } else {
        MaterialTheme.colorScheme.surface
    }

    Surface(
        shape = RoundedCornerShape(WalletoraRadius.card),
        color = containerColor,
        border = BorderStroke(borderWidth, borderColor),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(WalletoraRadius.card))
            .selectable(
                selected = selected,
                role = Role.RadioButton,
                onClick = onClick,
            )
            .semantics {
                contentDescription = "$title${badgeText?.let { " ($it)" } ?: ""}, ${if (selected) "Selected" else "Not selected"}"
            },
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            preview()

            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
                if (!badgeText.isNullOrBlank()) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = badgeText,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            if (selected) {
                Icon(
                    imageVector = Icons.Rounded.CheckCircle,
                    contentDescription = "${mode.displayName} selected",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(24.dp),
                )
            } else {
                Box(
                    modifier = Modifier
                        .size(22.dp)
                        .border(1.8.dp, MaterialTheme.colorScheme.outline, CircleShape),
                )
            }
        }
    }
}

@Composable
private fun LightThemeMiniPreview() {
    Column(
        modifier = Modifier
            .size(width = 72.dp, height = 88.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(WalletoraBrandColors.LightBackground)
            .border(1.dp, WalletoraBrandColors.LightOutline, RoundedCornerShape(14.dp))
            .padding(6.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        // Electric Indigo Hero Card
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .height(28.dp)
                .clip(RoundedCornerShape(7.dp))
                .background(WalletoraBrandColors.ElectricIndigo)
                .padding(5.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Box(Modifier.width(24.dp).height(4.dp).clip(CircleShape).background(WalletoraBrandColors.IndigoAccent))
            Box(Modifier.width(38.dp).height(6.dp).clip(CircleShape).background(Color.White))
        }
        // Surface card + semantic income/expense bars
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .clip(RoundedCornerShape(7.dp))
                .background(WalletoraBrandColors.LightSurface)
                .border(0.5.dp, WalletoraBrandColors.LightOutline, RoundedCornerShape(7.dp))
                .padding(5.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Box(Modifier.fillMaxWidth(0.75f).height(5.dp).clip(CircleShape).background(WalletoraBrandColors.LightTextPrimary.copy(alpha = 0.75f)))
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Box(Modifier.weight(1f).height(8.dp).clip(RoundedCornerShape(3.dp)).background(Color(0xFF15803D)))
                Box(Modifier.weight(1f).height(8.dp).clip(RoundedCornerShape(3.dp)).background(Color(0xFFB91C1C)))
            }
            Box(Modifier.fillMaxWidth(0.55f).height(4.dp).clip(CircleShape).background(WalletoraBrandColors.LightTextSecondary.copy(alpha = 0.5f)))
        }
    }
}

@Composable
private fun DarkThemeMiniPreview() {
    Column(
        modifier = Modifier
            .size(width = 72.dp, height = 88.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(WalletoraBrandColors.DarkBackground)
            .border(1.dp, WalletoraBrandColors.DarkOutline, RoundedCornerShape(14.dp))
            .padding(6.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .height(28.dp)
                .clip(RoundedCornerShape(7.dp))
                .background(WalletoraBrandColors.ElectricIndigo)
                .padding(5.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Box(Modifier.width(24.dp).height(4.dp).clip(CircleShape).background(WalletoraBrandColors.IndigoAccent))
            Box(Modifier.width(38.dp).height(6.dp).clip(CircleShape).background(Color.White))
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .clip(RoundedCornerShape(7.dp))
                .background(WalletoraBrandColors.DarkSurface)
                .border(0.5.dp, WalletoraBrandColors.DarkOutline, RoundedCornerShape(7.dp))
                .padding(5.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Box(Modifier.fillMaxWidth(0.75f).height(5.dp).clip(CircleShape).background(WalletoraBrandColors.DarkTextPrimary.copy(alpha = 0.85f)))
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Box(Modifier.weight(1f).height(8.dp).clip(RoundedCornerShape(3.dp)).background(Color(0xFF86EFAC)))
                Box(Modifier.weight(1f).height(8.dp).clip(RoundedCornerShape(3.dp)).background(Color(0xFFFDA4AF)))
            }
            Box(Modifier.fillMaxWidth(0.55f).height(4.dp).clip(CircleShape).background(WalletoraBrandColors.DarkTextSecondary.copy(alpha = 0.55f)))
        }
    }
}

@Composable
private fun SystemSplitMiniPreview() {
    Row(
        modifier = Modifier
            .size(width = 72.dp, height = 88.dp)
            .clip(RoundedCornerShape(14.dp))
            .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(14.dp)),
    ) {
        // Left Light Half
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .background(WalletoraBrandColors.LightBackground)
                .padding(start = 5.dp, top = 6.dp, bottom = 6.dp, end = 2.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(26.dp)
                    .clip(RoundedCornerShape(topStart = 6.dp, bottomStart = 6.dp))
                    .background(WalletoraBrandColors.ElectricIndigo)
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .clip(RoundedCornerShape(topStart = 6.dp, bottomStart = 6.dp))
                    .background(WalletoraBrandColors.LightSurface)
                    .padding(4.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Box(Modifier.fillMaxWidth().height(5.dp).clip(CircleShape).background(WalletoraBrandColors.LightTextPrimary.copy(alpha = 0.7f)))
                Box(Modifier.fillMaxWidth().height(7.dp).clip(RoundedCornerShape(3.dp)).background(Color(0xFF15803D)))
            }
        }
        // Right Dark Half
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .background(WalletoraBrandColors.DarkBackground)
                .padding(start = 2.dp, top = 6.dp, bottom = 6.dp, end = 5.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(26.dp)
                    .clip(RoundedCornerShape(topEnd = 6.dp, bottomEnd = 6.dp))
                    .background(WalletoraBrandColors.IndigoAccent)
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .clip(RoundedCornerShape(topEnd = 6.dp, bottomEnd = 6.dp))
                    .background(WalletoraBrandColors.DarkSurface)
                    .padding(4.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Box(Modifier.fillMaxWidth().height(5.dp).clip(CircleShape).background(WalletoraBrandColors.DarkTextPrimary.copy(alpha = 0.85f)))
                Box(Modifier.fillMaxWidth().height(7.dp).clip(RoundedCornerShape(3.dp)).background(Color(0xFF86EFAC)))
            }
        }
    }
}

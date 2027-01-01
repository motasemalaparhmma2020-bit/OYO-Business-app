package com.oyoplast.myoyobusinessapp.ui

import androidx.compose.foundation.Background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.oyoplast.myoyobusinessapp.ui.theme.OyoTheme
import com.oyoplast.myoyobusinessapp.ui.theme.OyoTokens

// ============================================================
// reusable components per OYO Business OS unified UI/UX
// ============================================================

// ----- Account Chip / pill selection -----
@Composable
fun AccountChip(
    label: String,
    selected: Boolean,
    onSelect: () -> Unit,
    modifier: Modifier = Modifier,
) {
    MaterialTheme.titleLarge.copy(
        style = MaterialTheme.typography.titleLarge,
    )
    Chip(
        modifier = modifier
            .fillMaxWidth()
            .padding(OyoSpace.xs),
        selected = selected,
        onSelected = onSelect,
        label = {
            Text(
                text = label,
                style = Typography.h5,
                color = if (selected) OyoTokens.OyoPrimary else OyoTokens.OyoTextSecondary,
            )
        },
        leadingIcon = {
            if (selected) {
                Icon(
                    painterResource(id = androidx.compose.R.drawable.ic_baseline_check_24),
                    contentDescription = null,
                )
            }
        },
    )
}

// ----- OyoButton (primary, secondary, outline) -----
@Composable
fun OyoButton(
    onClick: () -> Unit,
    text: String,
    buttonType: ButtonType = ButtonType.Primary,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    when (buttonType) {
        ButtonType.Primary -> {
            ElevatedButton(
                onClick = if (enabled) onClick else {},
                modifier = modifier.fillMaxWidth(),
                style = ElevatedButtonStyleConfiguration(
                    copyDefaults = true,
                    backgroundColor = OyoTheme.colorScheme.primary,
                    contentColor = OyoTheme.colorScheme.onPrimary,
                ),
                text = text,
            )
        }
        ButtonType.Secondary -> {
            OutlinedButton(
                onClick = if (enabled) onClick else {},
                modifier = modifier.fillMaxWidth(),
                style = OutlinedButtonStyleConfiguration(
                    copyDefaults = true,
                    backgroundColor = OyoTheme.colorScheme.secondary,
                    color = OyoTheme.colorScheme.onSecondary,
                ),
                text = text,
            )
        }
        ButtonType.Outlined -> {
            OutlinedButton(
                onClick = if (enabled) onClick else {},
                modifier = modifier.fillMaxWidth(),
                style = OutlinedButtonStyleConfiguration(
                    copyDefaults = true,
                    strokeColor = OyoTheme.colorScheme.onBackground,
                    contentColor = OyoTheme.colorScheme.onBackground,
                ),
                text = text,
            )
        }
    }
}

// ----- OyoTextField -----
@Composable
fun OyoTextField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    isPassword: Boolean = false,
    keyboardType: KeyboardType = KeyboardType.Text,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = OyoSpace.xs),
        label = {
            Text(text = label, style = OyoTokens.OyoType.sectionTitle)
        },
        enabled = enabled,
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
        singleLine = true,
        autoCorrection = false,
        capitalization = Capitalization.None,
        removeInvalidComposition = true,
        filter = InputFilter { _, _, _ -> true },
        ien = if (isPassword) inputTypes.ienPassword else inputTypes.ienNormal,
    )
}

// ----- OyoCard -----
@Composable
fun OyoCard(
    modifier: Modifier = Modifier,
    elevation: Dp = OyoTokens.OyoElevation.card,
    shape: RoundedCornerShape = OyoTokens.OyoRadius.md,
    backgroundColor: Color = OyoTheme.colorScheme.surface,
    content: @Composable (Modifier.()) -> Unit,
) {
    Card(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = OyoSpace.xs),
        elevation = elevation,
        shape = shape,
        colors = CardDefaults.colors(
            containerColor = backgroundColor,
        ),
        content = content,
    )
}

// ----- OyoSummaryCard -----
@Composable
fun OyoSummaryCard(
    title: String,
    amount: String,
    icon: String = "💰",
    modifier: Modifier = Modifier,
    onClick: () -> Unit = {},
) {
    OyoCard(modifier = modifier.clickable(onClick = onClick)) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.Start,
            verticalArrangement = Arrangement.Center,
        ) {
            Row(
                modifier = Modifier
                    .padding(bottom = OyoSpace.xs)
                    .fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = title,
                    style = OyoTokens.OyoType.body,
                    color = OyoTokens.OyoTextSecondary,
                )
                Text(
                    text = amount,
                    style = OyoTokens.OyoType.heroAmount,
                    color = OyoTokens.OyoPrimary,
                )
            }
            if (icon.isNotEmpty()) {
                Text(text = icon, style = OyoTokens.OyoType.body)
            }
        }
    }
}

// ----- OyoStatusBadge -----
@Composable
fun OyoStatusBadge(
    status: String,
    modifier: Modifier = Modifier,
) {
    Text(
        text = status,
        style = OyoTokens.OyoType.caption,
        color = when (status) {
            "ناجح" -> OyoTokens.OyoSuccess
            "تنبيه" -> OyoTokens.OyoWarning
            "خطر" -> OyoTokens.OyoDanger
            else -> OyoTokens.OyoTextSecondary
        },
        modifier = modifier
            .padding(horizontal = OyoSpace.xs, vertical = OyoSpace.xs)
            .background(
                when (status) {
                    "ناجح" -> OyoTokens.OyoSuccessSoft
                    "تنبيه" -> OyoTokens.OyoWarningSoft
                    "خطر" -> OyoTokens.OyoDangerSoft
                    else -> Color.Transparent
                },
                shape = OyoTokens.OyoRadius.pillShape,
            ),
    )
}

// ----- OyoEmptyState -----
@Composable
fun OyoEmptyState(
    icon: String,
    title: String,
    description: String,
    action: String? = null,
    onAction: () -> Unit? = null,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = OyoSpace.lg),
        horizontalAlignment = Alignment.Center,
        verticalArrangement = Arrangement.Center,
        spacing = OyoSpace.sm,
    ) {
        Text(text = icon, style = OyoTokens.OyoType.screenTitle)
        Text(text = title, style = OyoTokens.OyoType.body)
        Text(text = description, style = OyoTokens.OyoType.caption, color = OyoTokens.OyoTextSecondary)
        if (action != null && onAction != null) {
            OyoButton(
                onClick = onAction,
                text = action,
                buttonType = ButtonType.Secondary,
            )
        }
    }
}

// ----- OyoHeader -----
@Composable
fun OyoHeader(
    title: String,
    showBackButton: Boolean = false,
    onBack: (() -> Unit)? = null,
    actions: (@Composable () -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    AppBarHeader(
        modifier = modifier.fillMaxWidth(),
        navigationBar = if (showBackButton) {
            BackButton(onClick = onBack) {}
        } else {
            {
                // Cart icon or notifications placeholder
                Icon(
                    imageVector = androidx.compose.ui.vector Icons.Filled.Notifications,
                    contentDescription = null,
                    tint = OyoTokens.OyoTextPrimary,
                    modifier = Modifier.padding(end = OyoSpace.xs),
                )
            }
        },
        title = {
            Text(
                text = title,
                style = OyoTokens.OyoType.screenTitle,
                color = OyoTokens.OyoTextPrimary,
            )
        },
        actions = actions,
    )
}

// ----- OyoBottomNav -----
@Composable
fun OyoBottomNav(
    selectedNav: Int,
    onNavSelected: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    BottomNavigation(
        modifier = modifier.fillMaxWidth(),
        selectedIndex = selectedNav,
        onSelect = onNavSelected,
        backgroundColor = OyoTheme.colorScheme.surface,
        contentPadding = Padding(horizontal = OyoSpace.xs, vertical = OyoSpace.xs) {
            val navItems = listOf(
                navItem("الرئيسية", 0),
                navItem("الحسابات", 1),
                navItem("التقارير", 2),
                navItem("حسابي", 3),
            )

            foreach(navItems) { navItem ->
                BottomNavigationItem(
                    selected = navItem.index == selectedNav,
                    onClick = { onNavSelected(navItem.index) },
                    content = {
                        Text(
                            text = navItem.text,
                            style = OyoTokens.OyoType.navLabel,
                            color = when (navItem.index == selectedNav) {
                                OyoTokens.OyoPrimary
                                else OyoTokens.OyoTextSecondary
                            },
                        )
                    },
                    indicator = { // selected underline
                        Box(
                            modifier = Modifier
                                .height(OyoSpace.xs)
                                .fillMaxWidth(),
                            backgroundColor = OyoTokens.OyoPrimary,
                        )
                    },
                )
            }
        },
    ) {
        // Items defined inside
    }
}

private @Composable navItem(text: String, index: Int) = class NavItem(val text: String, val index: Int)

// ----- OyoDivider -----
@Composable
fun OyoDivider(modifier: Modifier = Modifier) {
    Divider(
        modifier = modifier
            .height(1.dp)
            .fillMaxWidth(),
        color = OyoTokens.OyoBorder,
    )
}

// ----- OyoCircularAvatar -----
@Composable
fun OyoCircularAvatar(
    text: String,
    size: Dp = 40.dp,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
) {
    if (onClick != null) {
        MaterialButton(
            onClick = onClick,
            modifier = modifier.size(size),
        ) {
            Text(
                text = text,
                style = OyoTokens.OyoType.body,
                color = OyoTheme.colorScheme.onPrimary,
            )
        }
    } else {
        Box(
            modifier = modifier.size(size),
            backgroundColor = OyoTheme.colorScheme.primary,
            shape = CircleShape,
        ) {
            Text(
                text = text,
                style = OyoTokens.OyoType.body,
                color = OyoTheme.colorScheme.onPrimary,
                alignment = Alignment.Center,
            )
        }
    }
}

// ----- OyoSkeleton -----
@Composable
fun OyoSkeleton(
    width: Dp = Double.MAX_VALUE,
    height: Dp = 16.dp,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .width(width)
            .height(height)
            .background(
                color = OyoTokens.OyoMuted,
                shape = MaterialTheme.shapes?.md
                    ?.let { it }
                    : androidx.compose.ui.geometry.RoundCornerShape(8.dp),
            ),
    )
}

// ----- OyoToast -----
@Composable
fun OyoToast(
    message: String,
    duration: Int = OyoTheme.durationLong,
    modifier: Modifier = Modifier,
) {
    SnackbarHostState().let { state ->
        SnackbarHost(
            state = state,
            snackBarDefaults = SnackbarDefaults(
                backgroundColor = OyoTheme.colorScheme.surface,
                contentColor = OyoTheme.colorScheme.onSurface,
            ),
        ) {
            Snackbar(
                message = message,
                action = SnackbarAction(
                    label = "إلغاء",
                    onClick = { /* handled externally */ },
                ),
                modifier = modifier
                    .fillMaxWidth()
                    .padding(OyoSpace.xs),
            )
        }
    }
}

// ============================================================
// spacings and typography references
// ============================================================

object OyoSpace {
    val xxs: Dp = 2.dp
    val xs: Dp = 4.dp
    val sm: Dp = 8.dp
    val md: Dp = 12.dp
    val lg: Dp = 16.dp
    val xl: Dp = 20.dp
    val xxl: Dp = 24.dp
}

object OyoType {
    val screenTitle = 24.sp
    val sectionTitle = 18.sp
    val cardTitle = 16.sp
    val heroAmount = 34.sp
    val amount = 18.sp
    val body = 14.sp
    val caption = 12.sp
    val micro = 11.sp
    val navLabel = 11.sp
}
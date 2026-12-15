package id.my.mediaro.ui.screens.settings

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.documentfile.provider.DocumentFile
import id.my.mediaro.BuildConfig
import id.my.mediaro.R
import id.my.mediaro.data.utils.DiagnosticLogger
import id.my.mediaro.domain.model.DownloadQuality
import id.my.mediaro.domain.model.ThemeMode
import id.my.mediaro.ui.components.MediaRoIconTile
import id.my.mediaro.ui.components.MediaRoNavigationDirection
import id.my.mediaro.ui.components.MediaRoScreen
import id.my.mediaro.ui.components.mediaRoPressShadow
import id.my.mediaro.ui.components.MediaRoSectionHeader
import id.my.mediaro.ui.components.MediaRoTopBar
import id.my.mediaro.ui.components.mediaRoNavigationTransform
import id.my.mediaro.ui.components.rememberMediaRoReducedMotion
import id.my.mediaro.ui.theme.MediaRoDimensions
import id.my.mediaro.ui.theme.MediaRoItemTitleCaps
import id.my.mediaro.ui.theme.MediaRoSpacing
import id.my.mediaro.ui.theme.MediaRoTitleCaps
import java.util.Locale
import id.my.mediaro.ui.theme.MediaRoTheme

private enum class SettingsDialog {
    PRIVACY,
    PERMISSIONS,
    THIRD_PARTY,
    HELP,
    ABOUT,
}

private enum class SettingsCategory(
    @StringRes val titleRes: Int,
    @StringRes val descriptionRes: Int,
    @DrawableRes val iconRes: Int,
) {
    APPEARANCE(
        titleRes = R.string.settings_appearance_title,
        descriptionRes = R.string.settings_category_appearance_desc,
        iconRes = R.drawable.ic_settings,
    ),
    LINKS(
        titleRes = R.string.settings_category_links_title,
        descriptionRes = R.string.settings_category_links_desc,
        iconRes = R.drawable.ic_link,
    ),
    PRIVACY(
        titleRes = R.string.settings_privacy_title,
        descriptionRes = R.string.settings_category_privacy_desc,
        iconRes = R.drawable.ic_shield,
    ),
    HELP(
        titleRes = R.string.settings_category_help_title,
        descriptionRes = R.string.settings_category_help_desc,
        iconRes = R.drawable.ic_info,
    ),
}

@Composable
fun SettingsScreen(
    themeMode: ThemeMode,
    smartQuality: Boolean,
    clipboardDetectionEnabled: Boolean,
    saveToGallery: Boolean,
    downloadQuality: DownloadQuality,
    saveTreeUri: String? = null,
    resetSignal: Int = 0,
    onThemeModeChange: (ThemeMode) -> Unit,
    onSmartQualityChange: (Boolean) -> Unit,
    onClipboardDetectionChange: (Boolean) -> Unit,
    onSaveToGalleryChange: (Boolean) -> Unit,
    onDownloadQualityChange: (DownloadQuality) -> Unit,
    onSaveTreeUriChange: (String?) -> Unit = {},
    onBack: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    var dialogName by rememberSaveable { mutableStateOf<String?>(null) }
    var categoryName by rememberSaveable { mutableStateOf<String?>(null) }
    var showDiagnostics by rememberSaveable { mutableStateOf(false) }
    val dialog = dialogName?.let { name ->
        SettingsDialog.entries.firstOrNull { it.name == name }
    }
    val category = categoryName?.let { name ->
        SettingsCategory.entries.firstOrNull { it.name == name }
    }
    val context = LocalContext.current
    val batteryUnavailableMessage = stringResource(R.string.settings_battery_unavailable)
    val saveLocationLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree(),
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or
                        Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
                )
            }
            onSaveTreeUriChange(uri.toString())
        }
    }
    val saveLocationLabel = saveTreeUri
        ?.let { value ->
            runCatching {
                DocumentFile.fromTreeUri(context, Uri.parse(value))?.name
            }.getOrNull()
        }
        ?.takeIf { it.isNotBlank() }
        ?: stringResource(R.string.settings_save_location_default)
    val saveLocationTitle = stringResource(R.string.settings_save_location_title)

    fun resetSaveLocation() {
        saveTreeUri?.let { value ->
            runCatching {
                context.contentResolver.releasePersistableUriPermission(
                    Uri.parse(value),
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or
                        Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
                )
            }
        }
        onSaveTreeUriChange(null)
    }

    var handledResetSignal by remember { mutableStateOf(resetSignal) }
    LaunchedEffect(resetSignal) {
        if (resetSignal != handledResetSignal) {
            handledResetSignal = resetSignal
            dialogName = null
            categoryName = null
            showDiagnostics = false
        }
    }

    fun openBatterySettings() {
        val intents = listOf(
            Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS),
            Intent(
                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                android.net.Uri.parse("package:${context.packageName}"),
            ),
        )
        for (intent in intents) {
            val opened = runCatching { context.startActivity(intent) }.isSuccess
            if (opened) return
        }
        Toast.makeText(context, batteryUnavailableMessage, Toast.LENGTH_SHORT).show()
    }

    val reducedMotion = rememberMediaRoReducedMotion()

    BackHandler {
        when {
            showDiagnostics -> showDiagnostics = false
            dialogName != null -> dialogName = null
            categoryName != null -> categoryName = null
            else -> onBack()
        }
    }

    AnimatedContent(
        targetState = category,
        modifier = modifier.fillMaxSize(),
        transitionSpec = {
            mediaRoNavigationTransform(
                direction = if (targetState == null) {
                    MediaRoNavigationDirection.BACK
                } else {
                    MediaRoNavigationDirection.FORWARD
                },
                reducedMotion = reducedMotion,
            )
        },
        label = "settings-category",
    ) { targetCategory ->
        if (targetCategory == null) {
            SettingsHome(
                onOpenCategory = { selected ->
                    categoryName = selected.name
                },
                reducedMotion = reducedMotion,
            )
        } else {
            Column(modifier = Modifier.fillMaxSize()) {
                MediaRoTopBar(
                    title = stringResource(targetCategory.titleRes),
                    onBack = { categoryName = null },
                )
                MediaRoScreen(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(targetCategory.descriptionRes),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(modifier = Modifier.size(MediaRoSpacing.lg))
                    when (targetCategory) {
                        SettingsCategory.APPEARANCE -> AppearanceSettings(
                            themeMode = themeMode,
                            onThemeModeChange = onThemeModeChange,
                        )

                        SettingsCategory.LINKS -> LinksSettings(
                            clipboardDetectionEnabled = clipboardDetectionEnabled,
                            onClipboardDetectionChange = onClipboardDetectionChange,
                            smartQuality = smartQuality,
                            onSmartQualityChange = onSmartQualityChange,
                            saveToGallery = saveToGallery,
                            onSaveToGalleryChange = onSaveToGalleryChange,
                            downloadQuality = downloadQuality,
                            onDownloadQualityChange = onDownloadQualityChange,
                            saveLocationLabel = saveLocationLabel,
                            saveLocationTitle = saveLocationTitle,
                            isCustomSaveLocation = saveTreeUri != null,
                            onChooseSaveLocation = { saveLocationLauncher.launch(null) },
                            onResetSaveLocation = ::resetSaveLocation,
                            onOpenBatterySettings = ::openBatterySettings,
                        )

                        SettingsCategory.PRIVACY -> PrivacySettings(
                            onOpenDialog = { selected ->
                                dialogName = selected.name
                            },
                        )

                        SettingsCategory.HELP -> HelpSettings(
                            onOpenDialog = { selected ->
                                dialogName = selected.name
                            },
                            onOpenDiagnostics = { showDiagnostics = true },
                        )
                    }
                }
            }
        }
    }

    when (dialog) {
        SettingsDialog.PRIVACY -> MediaRoInfoDialog(
            title = stringResource(R.string.settings_privacy_dialog_title),
            body = stringResource(R.string.settings_privacy_dialog_body),
            onClose = { dialogName = null },
        )

        SettingsDialog.PERMISSIONS -> MediaRoInfoDialog(
            title = stringResource(R.string.settings_permissions_dialog_title),
            body = stringResource(R.string.settings_permissions_dialog_body),
            onClose = { dialogName = null },
        )

        SettingsDialog.THIRD_PARTY -> MediaRoInfoDialog(
            title = stringResource(R.string.settings_third_party_dialog_title),
            body = stringResource(R.string.settings_third_party_dialog_body),
            onClose = { dialogName = null },
        )

        SettingsDialog.HELP -> MediaRoInfoDialog(
            title = stringResource(R.string.settings_help_dialog_title),
            body = stringResource(R.string.settings_help_dialog_body),
            onClose = { dialogName = null },
        )

        SettingsDialog.ABOUT -> MediaRoInfoDialog(
            title = stringResource(R.string.settings_about_dialog_title),
            body = stringResource(R.string.settings_about_dialog_body, BuildConfig.VERSION_NAME),
            onClose = { dialogName = null },
        )

        null -> Unit
    }

    if (showDiagnostics) {
        DiagnosticLogDialog(onClose = { showDiagnostics = false })
    }
}

@Composable
private fun SettingsHome(
    onOpenCategory: (SettingsCategory) -> Unit,
    reducedMotion: Boolean,
    modifier: Modifier = Modifier,
) {
    MediaRoScreen(modifier = modifier) {
        Text(
            text = stringResource(R.string.settings_title).uppercase(Locale.ROOT),
            style = MediaRoTitleCaps,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.semantics { heading() },
        )
        Spacer(modifier = Modifier.size(MediaRoSpacing.xs))
        Text(
            text = stringResource(R.string.settings_subtitle),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(modifier = Modifier.size(MediaRoSpacing.lg))
        Column(verticalArrangement = Arrangement.spacedBy(MediaRoSpacing.sm)) {
            SettingsCategory.entries.forEach { category ->
                SettingsCategoryRow(
                    category = category,
                    reducedMotion = reducedMotion,
                    onClick = { onOpenCategory(category) },
                )
            }
        }
        Spacer(modifier = Modifier.size(MediaRoSpacing.lg))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                painter = painterResource(R.drawable.ic_mediaro_mark),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(MediaRoSpacing.md),
            )
            Spacer(modifier = Modifier.size(MediaRoSpacing.xxs))
            Text(
                text = stringResource(R.string.settings_version_format, BuildConfig.VERSION_NAME),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun SettingsCategoryRow(
    category: SettingsCategory,
    reducedMotion: Boolean,
    onClick: () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    Surface(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = MediaRoDimensions.settingsItemMinHeight)
            .mediaRoPressShadow(
                interactionSource = interactionSource,
                reducedMotion = reducedMotion,
                shadowColor = MaterialTheme.colorScheme.outline,
                cornerRadius = MediaRoDimensions.smallCorner,
                shadowOffset = MediaRoDimensions.pressShadowOffset,
            )
            .testTag("settings-category-${category.name.lowercase()}"),
        shape = MaterialTheme.shapes.extraSmall,
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(MediaRoDimensions.border, MaterialTheme.colorScheme.outline),
        interactionSource = interactionSource,
    ) {
        Row(
            modifier = Modifier.padding(
                horizontal = MediaRoSpacing.sm,
                vertical = MediaRoSpacing.xs,
            ),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            MediaRoIconTile(
                iconRes = category.iconRes,
                size = MediaRoDimensions.iconTileSize,
                iconSize = MediaRoSpacing.lg,
                shape = MaterialTheme.shapes.extraSmall,
                containerColor = MaterialTheme.colorScheme.surface,
                contentColor = MaterialTheme.colorScheme.onSurface,
                border = BorderStroke(
                    MediaRoDimensions.border,
                    MaterialTheme.colorScheme.outline,
                ),
            )
            Spacer(modifier = Modifier.width(MediaRoSpacing.md))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(category.titleRes).uppercase(Locale.ROOT),
                    style = MediaRoItemTitleCaps,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(modifier = Modifier.size(MediaRoSpacing.xxs))
                Text(
                    text = stringResource(category.descriptionRes),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(modifier = Modifier.width(MediaRoSpacing.xs))
            Icon(
                painter = painterResource(R.drawable.ic_chevron_right),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(MediaRoSpacing.lg),
            )
        }
    }
}

@Composable
private fun AppearanceSettings(
    themeMode: ThemeMode,
    onThemeModeChange: (ThemeMode) -> Unit,
) {
    ThemeModeSelector(
        themeMode = themeMode,
        onThemeModeChange = onThemeModeChange,
    )
    Spacer(modifier = Modifier.size(MediaRoSpacing.xs))
    Text(
        text = stringResource(R.string.settings_appearance_note),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun LinksSettings(
    clipboardDetectionEnabled: Boolean,
    onClipboardDetectionChange: (Boolean) -> Unit,
    smartQuality: Boolean,
    onSmartQualityChange: (Boolean) -> Unit,
    saveToGallery: Boolean,
    onSaveToGalleryChange: (Boolean) -> Unit,
    downloadQuality: DownloadQuality,
    onDownloadQualityChange: (DownloadQuality) -> Unit,
    saveLocationLabel: String,
    saveLocationTitle: String,
    isCustomSaveLocation: Boolean,
    onChooseSaveLocation: () -> Unit,
    onResetSaveLocation: () -> Unit,
    onOpenBatterySettings: () -> Unit,
) {
    MediaRoSectionHeader(title = stringResource(R.string.settings_links_detection_title))
    Spacer(modifier = Modifier.size(MediaRoSpacing.xs))
    SettingsSwitchRow(
        title = stringResource(R.string.settings_clipboard_title),
        description = stringResource(R.string.settings_clipboard_desc),
        checked = clipboardDetectionEnabled,
        onCheckedChange = onClipboardDetectionChange,
        modifier = Modifier.testTag("settings-clipboard-toggle"),
    )
    Spacer(modifier = Modifier.size(MediaRoSpacing.xxs))
    Text(
        text = stringResource(R.string.settings_clipboard_note),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )

    Spacer(modifier = Modifier.size(MediaRoSpacing.lg))
    MediaRoSectionHeader(title = stringResource(R.string.settings_downloads_title))
    Spacer(modifier = Modifier.size(MediaRoSpacing.xs))
    SettingsSwitchRow(
        title = stringResource(R.string.settings_smart_quality_title),
        description = stringResource(R.string.settings_smart_quality_desc),
        checked = smartQuality,
        onCheckedChange = onSmartQualityChange,
    )
    SettingsSwitchRow(
        title = stringResource(R.string.settings_gallery_title),
        description = stringResource(R.string.settings_gallery_desc),
        checked = saveToGallery,
        onCheckedChange = onSaveToGalleryChange,
        modifier = Modifier.testTag("settings-gallery-toggle"),
    )
    Spacer(modifier = Modifier.size(MediaRoSpacing.sm))
    Text(
        text = stringResource(R.string.settings_default_quality_title),
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurface,
    )
    Spacer(modifier = Modifier.size(MediaRoSpacing.xxs))
    Text(
        text = stringResource(R.string.settings_default_quality_desc),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Spacer(modifier = Modifier.size(MediaRoSpacing.xs))
    DownloadQualitySelector(
        quality = downloadQuality,
        onQualityChange = onDownloadQualityChange,
    )
    Spacer(modifier = Modifier.size(MediaRoSpacing.lg))
    MediaRoSectionHeader(title = saveLocationTitle)
    Spacer(modifier = Modifier.size(MediaRoSpacing.xs))
    SettingsActionRow(
        title = stringResource(R.string.settings_save_location_choose),
        description = saveLocationLabel,
        onClick = onChooseSaveLocation,
    )
    if (isCustomSaveLocation) {
        SettingsActionRow(
            title = stringResource(R.string.settings_save_location_reset),
            description = stringResource(R.string.settings_save_location_reset_desc),
            onClick = onResetSaveLocation,
        )
    }
    Spacer(modifier = Modifier.size(MediaRoSpacing.sm))
    SettingsActionRow(
        title = stringResource(R.string.settings_battery_title),
        description = stringResource(R.string.settings_battery_desc),
        onClick = onOpenBatterySettings,
    )
}

@Composable
private fun PrivacySettings(onOpenDialog: (SettingsDialog) -> Unit) {
    SettingsActionRow(
        title = stringResource(R.string.settings_privacy),
        description = stringResource(R.string.settings_privacy_description),
        onClick = { onOpenDialog(SettingsDialog.PRIVACY) },
    )
    SettingsActionRow(
        title = stringResource(R.string.settings_permissions),
        description = stringResource(R.string.settings_permissions_description),
        onClick = { onOpenDialog(SettingsDialog.PERMISSIONS) },
    )
    SettingsActionRow(
        title = stringResource(R.string.settings_third_party),
        description = stringResource(R.string.settings_third_party_description),
        onClick = { onOpenDialog(SettingsDialog.THIRD_PARTY) },
    )
}

@Composable
private fun HelpSettings(
    onOpenDialog: (SettingsDialog) -> Unit,
    onOpenDiagnostics: () -> Unit,
) {
    SettingsActionRow(
        title = stringResource(R.string.settings_help),
        description = stringResource(R.string.settings_help_description),
        onClick = { onOpenDialog(SettingsDialog.HELP) },
    )
    SettingsActionRow(
        title = stringResource(R.string.settings_about),
        description = stringResource(R.string.settings_about_description),
        onClick = { onOpenDialog(SettingsDialog.ABOUT) },
    )
    SettingsActionRow(
        title = stringResource(R.string.settings_diagnostics),
        description = stringResource(R.string.settings_diagnostics_description),
        onClick = onOpenDiagnostics,
    )
    Spacer(modifier = Modifier.size(MediaRoSpacing.lg))
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
            painter = painterResource(R.drawable.ic_mediaro_mark),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(MediaRoSpacing.md),
        )
        Spacer(modifier = Modifier.size(MediaRoSpacing.xxs))
        Text(
            text = stringResource(R.string.settings_version_format, BuildConfig.VERSION_NAME),
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun ThemeModeSelector(
    themeMode: ThemeMode,
    onThemeModeChange: (ThemeMode) -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
        Row(
            modifier = Modifier.padding(MediaRoSpacing.xxs),
        ) {
            ThemeMode.entries.forEach { mode ->
                val selected = themeMode == mode
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = MediaRoSpacing.xxl)
                        .background(
                            color = if (selected) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                Color.Transparent
                            },
                            shape = CircleShape,
                        )
                        .selectable(
                            selected = selected,
                            onClick = { onThemeModeChange(mode) },
                            role = Role.RadioButton,
                        )
                        .testTag("theme-mode-${mode.storageValue}")
                        .padding(horizontal = MediaRoSpacing.xs),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = stringResource(mode.labelRes()),
                        style = MaterialTheme.typography.labelLarge,
                        color = if (selected) {
                            MaterialTheme.colorScheme.onPrimary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

@Composable
private fun DownloadQualitySelector(
    quality: DownloadQuality,
    onQualityChange: (DownloadQuality) -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
        Row(modifier = Modifier.padding(MediaRoSpacing.xxs)) {
            DownloadQuality.entries.forEach { option ->
                val selected = quality == option
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = MediaRoSpacing.xxl)
                        .background(
                            color = if (selected) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                Color.Transparent
                            },
                            shape = CircleShape,
                        )
                        .selectable(
                            selected = selected,
                            onClick = { onQualityChange(option) },
                            role = Role.RadioButton,
                        )
                        .testTag("download-quality-${option.storageValue}")
                        .padding(horizontal = MediaRoSpacing.xs),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = stringResource(option.labelRes()),
                        style = MaterialTheme.typography.labelLarge,
                        color = if (selected) {
                            MaterialTheme.colorScheme.onPrimary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

@Composable
private fun SettingsSwitchRow(
    title: String,
    description: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .toggleable(
                value = checked,
                onValueChange = onCheckedChange,
                role = Role.Switch,
            )
            .heightIn(min = MediaRoSpacing.xxl)
            .padding(vertical = MediaRoSpacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(modifier = Modifier.size(MediaRoSpacing.xxs))
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(modifier = Modifier.width(MediaRoSpacing.sm))
        Switch(
            checked = checked,
            onCheckedChange = null,
        )
    }
}

@Composable
private fun SettingsActionRow(
    title: String,
    description: String,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = MediaRoSpacing.xxl)
            .padding(vertical = MediaRoSpacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(modifier = Modifier.size(MediaRoSpacing.xxs))
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(modifier = Modifier.width(MediaRoSpacing.xs))
        Icon(
            painter = painterResource(R.drawable.ic_chevron_right),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(MediaRoSpacing.lg),
        )
    }
}

@StringRes
private fun ThemeMode.labelRes(): Int = when (this) {
    ThemeMode.SYSTEM -> R.string.settings_theme_system
    ThemeMode.LIGHT -> R.string.settings_theme_light
    ThemeMode.DARK -> R.string.settings_theme_dark
}

@StringRes
private fun DownloadQuality.labelRes(): Int = when (this) {
    DownloadQuality.BEST -> R.string.settings_quality_best
    DownloadQuality.SAVER -> R.string.settings_quality_saver
}

@Composable
private fun MediaRoInfoDialog(
    title: String,
    body: String,
    onClose: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onClose,
        confirmButton = {
            TextButton(
                onClick = onClose,
                modifier = Modifier.heightIn(min = MediaRoSpacing.xxl),
            ) {
                Text(stringResource(R.string.dialog_close))
            }
        },
        title = {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
            )
        },
        text = {
            Text(
                text = body,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier
                    .heightIn(max = 360.dp)
                    .verticalScroll(rememberScrollState()),
            )
        },
        shape = MaterialTheme.shapes.large,
    )
}

@Composable
private fun DiagnosticLogDialog(onClose: () -> Unit) {
    val context = LocalContext.current
    var logText by remember { mutableStateOf<String?>(null) }
    val copiedMessage = stringResource(R.string.settings_diagnostics_copied)
    LaunchedEffect(Unit) {
        logText = DiagnosticLogger.read(context)
    }
    val text = logText
    AlertDialog(
        onDismissRequest = onClose,
        confirmButton = {
            TextButton(
                onClick = onClose,
                modifier = Modifier.heightIn(min = MediaRoSpacing.xxl),
            ) {
                Text(stringResource(R.string.dialog_close))
            }
        },
        dismissButton = {
            TextButton(
                onClick = {
                    val content = text ?: return@TextButton
                    val clipboard = context.getSystemService(ClipboardManager::class.java)
                    clipboard?.setPrimaryClip(ClipData.newPlainText("mediaro_log", content))
                    Toast.makeText(context, copiedMessage, Toast.LENGTH_SHORT).show()
                },
                enabled = !text.isNullOrBlank(),
                modifier = Modifier.heightIn(min = MediaRoSpacing.xxl),
            ) {
                Text(stringResource(R.string.settings_diagnostics_copy))
            }
        },
        title = {
            Text(
                text = stringResource(R.string.settings_diagnostics_dialog_title),
                style = MaterialTheme.typography.titleLarge,
            )
        },
        text = {
            when {
                text == null -> CircularProgressIndicator(modifier = Modifier.size(MediaRoSpacing.xxl))
                text.isBlank() -> Text(stringResource(R.string.settings_diagnostics_empty))
                else -> SelectionContainer {
                    Text(
                        text = text,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier
                            .heightIn(max = 360.dp)
                            .verticalScroll(rememberScrollState()),
                    )
                }
            }
        },
        shape = MaterialTheme.shapes.large,
    )
}

@Preview(name = "Pengaturan Terang", showBackground = true, widthDp = 390, heightDp = 844)
@Composable
private fun SettingsScreenLightPreview() {
    MediaRoTheme(themeMode = ThemeMode.LIGHT) {
        SettingsScreen(
            themeMode = ThemeMode.LIGHT,
            smartQuality = true,
            clipboardDetectionEnabled = true,
            saveToGallery = true,
            downloadQuality = DownloadQuality.BEST,
            onThemeModeChange = {},
            onSmartQualityChange = {},
            onClipboardDetectionChange = {},
            onSaveToGalleryChange = {},
            onDownloadQualityChange = {},
        )
    }
}

@Preview(name = "Pengaturan Gelap", showBackground = true, widthDp = 390, heightDp = 844)
@Composable
private fun SettingsScreenDarkPreview() {
    MediaRoTheme(themeMode = ThemeMode.DARK) {
        SettingsScreen(
            themeMode = ThemeMode.DARK,
            smartQuality = true,
            clipboardDetectionEnabled = true,
            saveToGallery = true,
            downloadQuality = DownloadQuality.BEST,
            onThemeModeChange = {},
            onSmartQualityChange = {},
            onClipboardDetectionChange = {},
            onSaveToGalleryChange = {},
            onDownloadQualityChange = {},
        )
    }
}

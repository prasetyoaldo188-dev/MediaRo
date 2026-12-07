package id.my.mediaro.ui.screens.settings

import android.content.Intent
import android.provider.Settings
import android.widget.Toast
import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import id.my.mediaro.BuildConfig
import id.my.mediaro.R
import id.my.mediaro.domain.model.ThemeMode
import id.my.mediaro.domain.model.ThemePalette
import id.my.mediaro.ui.components.MediaRoScreen
import id.my.mediaro.ui.components.MediaRoSectionHeader
import id.my.mediaro.ui.theme.MediaRoSpacing
import id.my.mediaro.ui.theme.MediaRoTheme

private enum class SettingsDialog {
    PRIVACY,
    PERMISSIONS,
    THIRD_PARTY,
    HELP,
    ABOUT,
}

@Composable
fun SettingsScreen(
    themeMode: ThemeMode,
    themePalette: ThemePalette,
    smartQuality: Boolean,
    onThemeModeChange: (ThemeMode) -> Unit,
    onThemePaletteChange: (ThemePalette) -> Unit,
    onSmartQualityChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    var dialogName by rememberSaveable { mutableStateOf<String?>(null) }
    val dialog = dialogName?.let(SettingsDialog::valueOf)
    val context = LocalContext.current
    val batteryUnavailableMessage = stringResource(R.string.settings_battery_unavailable)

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

    MediaRoScreen(modifier = modifier) {
        Text(
            text = stringResource(R.string.settings_title),
            style = MaterialTheme.typography.headlineLarge,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.semantics { heading() },
        )
        Spacer(modifier = Modifier.size(MediaRoSpacing.xxs))
        Text(
            text = stringResource(R.string.settings_subtitle),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        Spacer(modifier = Modifier.size(MediaRoSpacing.xl))
        MediaRoSectionHeader(
            title = stringResource(R.string.settings_appearance_title),
            description = stringResource(R.string.settings_appearance_desc),
        )
        Spacer(modifier = Modifier.size(MediaRoSpacing.xs))
        ThemeMode.entries.forEachIndexed { index, mode ->
            SettingsRadioRow(
                title = stringResource(mode.labelRes()),
                description = stringResource(mode.descriptionRes()),
                selected = themeMode == mode,
                onClick = { onThemeModeChange(mode) },
                modifier = Modifier.testTag("theme-mode-${mode.storageValue}"),
            )
            if (index != ThemeMode.entries.lastIndex) {
                SettingsDivider()
            }
        }

        Spacer(modifier = Modifier.size(MediaRoSpacing.xl))
        MediaRoSectionHeader(
            title = stringResource(R.string.settings_palette_title),
            description = stringResource(R.string.settings_palette_desc),
        )
        Spacer(modifier = Modifier.size(MediaRoSpacing.xs))
        ThemePalette.entries.forEachIndexed { index, palette ->
            SettingsRadioRow(
                title = stringResource(palette.labelRes()),
                selected = themePalette == palette,
                onClick = { onThemePaletteChange(palette) },
                modifier = Modifier.testTag("theme-palette-${palette.name.lowercase()}"),
            )
            if (index != ThemePalette.entries.lastIndex) {
                SettingsDivider()
            }
        }

        Spacer(modifier = Modifier.size(MediaRoSpacing.xl))
        MediaRoSectionHeader(title = stringResource(R.string.settings_downloads_title))
        Spacer(modifier = Modifier.size(MediaRoSpacing.xs))
        SettingsSwitchRow(
            title = stringResource(R.string.settings_smart_quality_title),
            description = stringResource(R.string.settings_smart_quality_desc),
            checked = smartQuality,
            onCheckedChange = onSmartQualityChange,
        )
        SettingsDivider()
        SettingsActionRow(
            title = stringResource(R.string.settings_battery_title),
            description = stringResource(R.string.settings_battery_desc),
            onClick = { openBatterySettings() },
        )

        Spacer(modifier = Modifier.size(MediaRoSpacing.xl))
        MediaRoSectionHeader(title = stringResource(R.string.settings_privacy_title))
        Spacer(modifier = Modifier.size(MediaRoSpacing.xs))
        SettingsActionRow(
            title = stringResource(R.string.settings_privacy),
            description = stringResource(R.string.settings_privacy_description),
            onClick = { dialogName = SettingsDialog.PRIVACY.name },
        )
        SettingsDivider()
        SettingsActionRow(
            title = stringResource(R.string.settings_permissions),
            description = stringResource(R.string.settings_permissions_description),
            onClick = { dialogName = SettingsDialog.PERMISSIONS.name },
        )
        SettingsDivider()
        SettingsActionRow(
            title = stringResource(R.string.settings_third_party),
            description = stringResource(R.string.settings_third_party_description),
            onClick = { dialogName = SettingsDialog.THIRD_PARTY.name },
        )
        SettingsDivider()
        SettingsActionRow(
            title = stringResource(R.string.settings_help),
            description = stringResource(R.string.settings_help_description),
            onClick = { dialogName = SettingsDialog.HELP.name },
        )
        SettingsDivider()
        SettingsActionRow(
            title = stringResource(R.string.settings_about),
            description = stringResource(R.string.settings_about_description),
            onClick = { dialogName = SettingsDialog.ABOUT.name },
        )

        Spacer(modifier = Modifier.size(MediaRoSpacing.xl))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                painter = painterResource(R.drawable.ic_mediaro_mark),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(16.dp),
            )
            Spacer(modifier = Modifier.size(MediaRoSpacing.xxs))
            Text(
                text = stringResource(R.string.settings_version_format, BuildConfig.VERSION_NAME),
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Start,
            )
        }
        Spacer(modifier = Modifier.size(MediaRoSpacing.xs))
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
}

@Composable
private fun SettingsRadioRow(
    title: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    description: String? = null,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .selectable(
                selected = selected,
                onClick = onClick,
                role = Role.RadioButton,
            )
            .padding(vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
            )
            if (description != null) {
                Spacer(modifier = Modifier.size(3.dp))
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Spacer(modifier = Modifier.size(MediaRoSpacing.sm))
        RadioButton(selected = selected, onClick = null)
    }
}

@Composable
private fun SettingsSwitchRow(
    title: String,
    description: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(modifier = Modifier.size(3.dp))
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(modifier = Modifier.size(MediaRoSpacing.sm))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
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
            .padding(vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(modifier = Modifier.size(3.dp))
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(modifier = Modifier.size(MediaRoSpacing.xs))
        Icon(
            painter = painterResource(R.drawable.ic_chevron_right),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp),
        )
    }
}

@Composable
private fun SettingsDivider() {
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
}

@StringRes
private fun ThemeMode.labelRes(): Int = when (this) {
    ThemeMode.SYSTEM -> R.string.settings_theme_system
    ThemeMode.LIGHT -> R.string.settings_theme_light
    ThemeMode.DARK -> R.string.settings_theme_dark
}

@StringRes
private fun ThemeMode.descriptionRes(): Int = when (this) {
    ThemeMode.SYSTEM -> R.string.settings_theme_system_desc
    ThemeMode.LIGHT -> R.string.settings_theme_light_desc
    ThemeMode.DARK -> R.string.settings_theme_dark_desc
}

@StringRes
private fun ThemePalette.labelRes(): Int = when (this) {
    ThemePalette.DYNAMIC -> R.string.settings_palette_dynamic
    ThemePalette.OCEAN -> R.string.settings_palette_ocean
    ThemePalette.MIDNIGHT -> R.string.settings_palette_midnight
    ThemePalette.SUNSET -> R.string.settings_palette_sunset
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
            TextButton(onClick = onClose) {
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
            )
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
            themePalette = ThemePalette.OCEAN,
            smartQuality = true,
            onThemeModeChange = {},
            onThemePaletteChange = {},
            onSmartQualityChange = {},
        )
    }
}

@Preview(name = "Pengaturan Gelap", showBackground = true, widthDp = 390, heightDp = 844)
@Composable
private fun SettingsScreenDarkPreview() {
    MediaRoTheme(themeMode = ThemeMode.DARK) {
        SettingsScreen(
            themeMode = ThemeMode.DARK,
            themePalette = ThemePalette.MIDNIGHT,
            smartQuality = true,
            onThemeModeChange = {},
            onThemePaletteChange = {},
            onSmartQualityChange = {},
        )
    }
}

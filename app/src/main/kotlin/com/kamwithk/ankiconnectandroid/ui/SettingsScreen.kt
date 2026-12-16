package com.kamwithk.ankiconnectandroid.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.PowerManager
import android.provider.Settings
import android.text.format.Formatter
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.preference.PreferenceManager
import com.kamwithk.ankiconnectandroid.LocalAudioImportService
import com.kamwithk.ankiconnectandroid.R
import com.kamwithk.ankiconnectandroid.routing.ApiKey
import com.kamwithk.ankiconnectandroid.routing.database.LocalAudioImporter

/** Snapshot of everything the settings screen renders. */
private data class SettingsValues(
    val apiKey: String,
    val requireApiKey: Boolean,
    val requireApiKeyFromLoopback: Boolean,
    val corsHost: String,
    val startOnBoot: Boolean,
    val allowLanAccess: Boolean,
    val pauseScreenOff: Boolean,
    val batteryOptimizationDisabled: Boolean,
    val forvoLanguage: String,
    val localAudioStatus: String,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val prefs = remember { PreferenceManager.getDefaultSharedPreferences(context) }

    // Re-read the snapshot whenever a preference changes (the import service writes results from
    // another thread) or the screen comes back to the foreground (battery/notification state).
    var refresh by remember { mutableIntStateOf(0) }
    DisposableEffect(prefs) {
        val listener = android.content.SharedPreferences.OnSharedPreferenceChangeListener { _, _ -> refresh++ }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        onDispose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { refresh++ }

    val values = remember(refresh) { readSettings(context) }
    val forvoEntries = stringArrayResource(R.array.forvo_language_entries)
    val forvoValues = stringArrayResource(R.array.forvo_language_values)
    val forvoLabel = forvoEntries.getOrElse(forvoValues.indexOf(values.forvoLanguage)) { values.forvoLanguage }

    var showCorsDialog by remember { mutableStateOf(false) }
    var showApiKeyDialog by remember { mutableStateOf(false) }
    var showLanguageDialog by remember { mutableStateOf(false) }
    var showDeleteDialog by remember { mutableStateOf(false) }

    val importLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) {
                startImport(context, uri)
            }
        }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.action_settings)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.action_back),
                        )
                    }
                },
            )
        },
    ) { innerPadding ->
        LazyColumn(
            modifier =
                Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Section(stringResource(R.string.settings_section_server)) {
                    SwitchRow(
                        title = stringResource(R.string.settings_start_on_boot_title),
                        summary = stringResource(R.string.settings_start_on_boot_summary),
                        checked = values.startOnBoot,
                        onCheckedChange = { prefs.edit().putBoolean("start_on_boot", it).apply() },
                        icon = Icons.Filled.Layers,
                    )
                    RowDivider()
                    SwitchRow(
                        title = stringResource(R.string.settings_pause_screen_off_title),
                        summary = stringResource(R.string.settings_pause_screen_off_summary),
                        checked = values.pauseScreenOff,
                        onCheckedChange = { prefs.edit().putBoolean("pause_server_when_screen_off", it).apply() },
                        icon = Icons.Filled.BatteryChargingFull,
                    )
                    RowDivider()
                    ActionRow(
                        title = stringResource(R.string.settings_battery_optimization_title),
                        summary =
                            stringResource(
                                if (values.batteryOptimizationDisabled) {
                                    R.string.settings_battery_optimization_summary_disabled
                                } else {
                                    R.string.settings_battery_optimization_summary_enabled
                                },
                            ),
                        icon = Icons.Filled.BatteryChargingFull,
                        onClick = { openBatteryOptimizationSettings(context) },
                    )
                }
            }

            item {
                Section(stringResource(R.string.settings_section_network)) {
                    SwitchRow(
                        title = stringResource(R.string.settings_allow_lan_access_title),
                        summary = stringResource(R.string.settings_allow_lan_access_summary),
                        checked = values.allowLanAccess,
                        onCheckedChange = { prefs.edit().putBoolean("allow_lan_access", it).apply() },
                        icon = Icons.Filled.Wifi,
                    )
                    RowDivider()
                    ActionRow(
                        title = stringResource(R.string.settings_cors_host_title),
                        summary =
                            values.corsHost.ifBlank {
                                stringResource(R.string.settings_cors_host_unset)
                            },
                        icon = Icons.Filled.Language,
                        onClick = { showCorsDialog = true },
                    )
                }
            }

            item {
                Section(stringResource(R.string.settings_section_security)) {
                    ActionRow(
                        title = stringResource(R.string.settings_api_key_title),
                        summary = maskKey(values.apiKey),
                        icon = Icons.Filled.Key,
                        onClick = { showApiKeyDialog = true },
                    )
                    RowDivider()
                    ActionRow(
                        title = stringResource(R.string.settings_regenerate_api_key_title),
                        summary = stringResource(R.string.settings_regenerate_api_key_summary),
                        icon = Icons.Filled.Key,
                        onClick = {
                            ApiKey.regenerateApiKey(context)
                            Toast
                                .makeText(context, R.string.settings_api_key_regenerated, Toast.LENGTH_SHORT)
                                .show()
                            refresh++
                        },
                    )
                    RowDivider()
                    SwitchRow(
                        title = stringResource(R.string.settings_require_api_key_title),
                        summary = stringResource(R.string.settings_require_api_key_summary),
                        checked = values.requireApiKey,
                        onCheckedChange = { prefs.edit().putBoolean(ApiKey.PREF_REQUIRE_API_KEY, it).apply() },
                        icon = null,
                    )
                    RowDivider()
                    SwitchRow(
                        title = stringResource(R.string.settings_require_api_key_loopback_title),
                        summary = stringResource(R.string.settings_require_api_key_loopback_summary),
                        checked = values.requireApiKeyFromLoopback,
                        onCheckedChange = {
                            prefs.edit().putBoolean(ApiKey.PREF_REQUIRE_API_KEY_FROM_LOOPBACK, it).apply()
                        },
                        icon = null,
                    )
                }
            }

            item {
                Section(stringResource(R.string.settings_section_local_audio)) {
                    ActionRow(
                        title = stringResource(R.string.settings_import_local_audio_title),
                        summary = stringResource(R.string.settings_import_local_audio_summary),
                        icon = Icons.Filled.Folder,
                        onClick = { importLauncher.launch(arrayOf("*/*")) },
                    )
                    RowDivider()
                    ActionRow(
                        title = stringResource(R.string.settings_local_audio_status_title),
                        summary = values.localAudioStatus,
                        icon = Icons.Filled.Folder,
                        onClick = {},
                        clickable = false,
                    )
                    RowDivider()
                    ActionRow(
                        title = stringResource(R.string.settings_delete_local_audio_title),
                        summary = stringResource(R.string.settings_delete_local_audio_summary),
                        icon = Icons.Filled.Delete,
                        onClick = { showDeleteDialog = true },
                    )
                }
            }

            item {
                Section(stringResource(R.string.settings_section_other)) {
                    ActionRow(
                        title = stringResource(R.string.settings_forvo_language_title),
                        summary = stringResource(R.string.settings_forvo_language_value, forvoLabel),
                        icon = Icons.Filled.Language,
                        onClick = { showLanguageDialog = true },
                    )
                    RowDivider()
                    ActionRow(
                        title = stringResource(R.string.settings_overlay_permissions_title),
                        summary = stringResource(R.string.settings_overlay_permissions_summary),
                        icon = Icons.Filled.Layers,
                        onClick = {
                            context.startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION))
                        },
                    )
                }
            }

            item {
                Text(
                    text = stringResource(R.string.settings_footer_version),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.outline,
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .padding(vertical = 16.dp),
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                )
            }
        }
    }

    if (showCorsDialog) {
        CorsHostDialog(
            initialValue = values.corsHost,
            onDismiss = { showCorsDialog = false },
            onConfirm = {
                prefs.edit().putString("cors_host", it.trim()).apply()
                showCorsDialog = false
            },
        )
    }

    if (showApiKeyDialog) {
        ApiKeyDialog(
            initialValue = values.apiKey,
            onDismiss = { showApiKeyDialog = false },
            onConfirm = {
                prefs.edit().putString(ApiKey.PREF_API_KEY, it.trim()).apply()
                showApiKeyDialog = false
            },
        )
    }

    if (showLanguageDialog) {
        LanguageDialog(
            entries = forvoEntries,
            values = forvoValues,
            selected = values.forvoLanguage,
            onDismiss = { showLanguageDialog = false },
            onConfirm = {
                prefs.edit().putString("forvo_language", it).apply()
                showLanguageDialog = false
            },
        )
    }

    if (showDeleteDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteDialog = false },
            title = { Text(stringResource(R.string.settings_delete_local_audio_confirm_title)) },
            text = { Text(stringResource(R.string.settings_delete_local_audio_confirm_message)) },
            confirmButton = {
                TextButton(onClick = {
                    LocalAudioImporter.deleteDatabase(context)
                    showDeleteDialog = false
                    refresh++
                }) {
                    Text(stringResource(R.string.action_ok))
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteDialog = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }
}

private fun readSettings(context: Context): SettingsValues {
    val prefs = PreferenceManager.getDefaultSharedPreferences(context)
    val powerManager = context.getSystemService(PowerManager::class.java)
    val batteryExempt = powerManager?.isIgnoringBatteryOptimizations(context.packageName) == true

    val databaseFile = LocalAudioImporter.getDatabaseFile(context)
    val lastResult = prefs.getString(LocalAudioImportService.PREF_LAST_RESULT, null)
    val localAudioStatus =
        buildString {
            if (databaseFile.isFile) {
                append(databaseFile.absolutePath)
                append('\n')
                append(Formatter.formatShortFileSize(context, databaseFile.length()))
            } else {
                append(context.getString(R.string.settings_local_audio_status_missing))
            }
            if (!lastResult.isNullOrBlank()) {
                append('\n')
                append(lastResult)
            }
        }

    return SettingsValues(
        apiKey = ApiKey.getOrCreateApiKey(context),
        requireApiKey = prefs.getBoolean(ApiKey.PREF_REQUIRE_API_KEY, true),
        requireApiKeyFromLoopback = prefs.getBoolean(ApiKey.PREF_REQUIRE_API_KEY_FROM_LOOPBACK, false),
        corsHost = prefs.getString("cors_host", "").orEmpty(),
        startOnBoot = prefs.getBoolean("start_on_boot", true),
        allowLanAccess = prefs.getBoolean("allow_lan_access", false),
        pauseScreenOff = prefs.getBoolean("pause_server_when_screen_off", false),
        batteryOptimizationDisabled = batteryExempt,
        forvoLanguage = prefs.getString("forvo_language", "ja") ?: "ja",
        localAudioStatus = localAudioStatus,
    )
}

private fun maskKey(key: String): String {
    if (key.length <= 6) {
        return key
    }
    return key.take(4) + "…" + key.takeLast(4)
}

private fun startImport(
    context: Context,
    uri: Uri,
) {
    try {
        context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
    } catch (_: SecurityException) {
        // Not all providers offer persistable permissions; the current read grant still applies.
    }
    if (!NotificationManagerCompat.from(context).areNotificationsEnabled()) {
        Toast.makeText(context, R.string.settings_import_notifications_disabled, Toast.LENGTH_LONG).show()
    }
    ContextCompat.startForegroundService(context, LocalAudioImportService.importIntent(context, uri))
    Toast.makeText(context, R.string.settings_import_local_audio_started, Toast.LENGTH_LONG).show()
}

private fun openBatteryOptimizationSettings(context: Context) {
    val powerManager = context.getSystemService(PowerManager::class.java)
    if (powerManager != null && powerManager.isIgnoringBatteryOptimizations(context.packageName)) {
        context.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
        return
    }
    val request =
        Intent(
            Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
            Uri.parse("package:${context.packageName}"),
        )
    try {
        context.startActivity(request)
    } catch (_: ActivityNotFoundException) {
        context.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
    }
}

@Composable
private fun Section(
    title: String,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(Modifier.fillMaxWidth()) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(start = 4.dp, top = 8.dp, bottom = 6.dp),
        )
        Card(
            shape = MaterialTheme.shapes.large,
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        ) {
            Column(Modifier.fillMaxWidth(), content = content)
        }
    }
}

@Composable
private fun RowDivider() {
    HorizontalDivider(
        modifier = Modifier.padding(start = 56.dp),
        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
    )
}

@Composable
private fun ActionRow(
    title: String,
    summary: String,
    icon: ImageVector?,
    onClick: () -> Unit,
    clickable: Boolean = true,
) {
    ListItem(
        headlineContent = { Text(title) },
        supportingContent = {
            val isStatus = title == stringResource(R.string.settings_local_audio_status_title)
            Text(
                text = summary,
                style =
                    MaterialTheme.typography.bodySmall.copy(
                        fontFamily = if (isStatus) FontFamily.Monospace else FontFamily.Default,
                    ),
            )
        },
        leadingContent =
            icon?.let {
                {
                    Icon(
                        imageVector = it,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(22.dp),
                    )
                }
            },
        modifier = if (clickable) Modifier.clickable(onClick = onClick) else Modifier,
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
    )
}

@Composable
private fun SwitchRow(
    title: String,
    summary: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    icon: ImageVector?,
) {
    ListItem(
        headlineContent = { Text(title) },
        supportingContent = {
            Text(
                text = summary,
                style = MaterialTheme.typography.bodySmall,
            )
        },
        leadingContent =
            icon?.let {
                {
                    Icon(
                        imageVector = it,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(22.dp),
                    )
                }
            },
        trailingContent = {
            Switch(checked = checked, onCheckedChange = onCheckedChange)
        },
        modifier = Modifier.clickable { onCheckedChange(!checked) },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
    )
}

@Composable
private fun CorsHostDialog(
    initialValue: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    var value by remember { mutableStateOf(initialValue) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.settings_cors_host_dialog_title)) },
        text = {
            Column {
                Text(stringResource(R.string.settings_cors_host_dialog_message))
                OutlinedTextField(
                    value = value,
                    onValueChange = { value = it },
                    singleLine = true,
                    placeholder = { Text(stringResource(R.string.cors_host_hint)) },
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .padding(top = 12.dp),
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(value) }) {
                Text(stringResource(R.string.action_ok))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        },
    )
}

@Composable
private fun ApiKeyDialog(
    initialValue: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    var value by remember { mutableStateOf(initialValue) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.settings_api_key_title)) },
        text = {
            OutlinedTextField(
                value = value,
                onValueChange = { value = it },
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(value) }) {
                Text(stringResource(R.string.action_ok))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        },
    )
}

@Composable
private fun LanguageDialog(
    entries: Array<String>,
    values: Array<String>,
    selected: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    var choice by remember { mutableStateOf(selected) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.settings_forvo_language_dialog_title)) },
        text = {
            LazyColumn(modifier = Modifier.heightIn(max = 420.dp)) {
                items(entries.indices.toList()) { index ->
                    Row(
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .clickable { choice = values[index] }
                                .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(
                            selected = choice == values[index],
                            onClick = { choice = values[index] },
                        )
                        Text(entries[index])
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(choice) }) {
                Text(stringResource(R.string.action_ok))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        },
    )
}

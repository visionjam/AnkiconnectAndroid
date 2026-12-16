package com.kamwithk.ankiconnectandroid.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.kamwithk.ankiconnectandroid.R
import com.kamwithk.ankiconnectandroid.Service
import com.kamwithk.ankiconnectandroid.ServiceState
import com.kamwithk.ankiconnectandroid.ui.theme.AnkiconnectTheme

/** One ready-to-copy Yomitan endpoint shown on the main screen. */
data class YomitanUrl(
    @StringRes val labelRes: Int,
    val url: String,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen(
    serviceState: ServiceState.State,
    urls: List<YomitanUrl>,
    onStart: () -> Unit,
    onStop: () -> Unit,
    onOpenSettings: () -> Unit,
    onCopy: (String) -> Unit,
    showNotificationDialog: Boolean,
    onNotificationDialogConfirm: () -> Unit,
    onNotificationDialogDismiss: () -> Unit,
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.app_name)) },
                actions = {
                    IconButton(onClick = onOpenSettings) {
                        Icon(
                            Icons.Filled.Settings,
                            contentDescription = stringResource(R.string.action_settings),
                        )
                    }
                },
            )
        },
    ) { innerPadding ->
        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            StatusCard(serviceState = serviceState, onStart = onStart, onStop = onStop)

            Spacer(Modifier.height(8.dp))
            Text(
                text = stringResource(R.string.main_urls_section),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary,
            )

            urls.forEach { url ->
                UrlCard(url = url, onCopy = onCopy)
            }

            Text(
                text = stringResource(R.string.main_urls_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 4.dp),
            )

            InfoCard()

            Text(
                text = stringResource(R.string.main_protocol_label),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.outline,
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp),
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            )
        }
    }

    if (showNotificationDialog) {
        AlertDialog(
            onDismissRequest = onNotificationDialogDismiss,
            title = { Text(stringResource(R.string.app_name)) },
            text = { Text(stringResource(R.string.dialog_notif_perm_info)) },
            confirmButton = {
                TextButton(onClick = onNotificationDialogConfirm) {
                    Text(stringResource(R.string.action_ok))
                }
            },
            dismissButton = {
                TextButton(onClick = onNotificationDialogDismiss) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }
}

@Composable
private fun StatusCard(
    serviceState: ServiceState.State,
    onStart: () -> Unit,
    onStop: () -> Unit,
) {
    val running = serviceState == ServiceState.State.RUNNING
    val busy = serviceState == ServiceState.State.STARTING || serviceState == ServiceState.State.STOPPING
    val statusRes =
        when (serviceState) {
            ServiceState.State.STARTING -> R.string.service_status_starting
            ServiceState.State.RUNNING -> R.string.service_status_running
            ServiceState.State.STOPPING -> R.string.service_status_stopping
            else -> R.string.service_status_stopped
        }
    val dotColor =
        when (serviceState) {
            ServiceState.State.RUNNING -> MaterialTheme.colorScheme.tertiary
            ServiceState.State.STARTING, ServiceState.State.STOPPING -> MaterialTheme.colorScheme.secondary
            else -> MaterialTheme.colorScheme.outline
        }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.extraLarge,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
    ) {
        Column(
            modifier = Modifier.padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier =
                        Modifier
                            .size(10.dp)
                            .clip(CircleShape)
                            .background(dotColor),
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    text = stringResource(statusRes),
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
            }

            Text(
                text = stringResource(R.string.main_endpoint_label),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.7f),
            )
            Text(
                text = "127.0.0.1:${Service.PORT}",
                style = MaterialTheme.typography.bodyLarge.copy(fontFamily = FontFamily.Monospace),
                color = MaterialTheme.colorScheme.onPrimaryContainer,
            )

            Spacer(Modifier.height(8.dp))
            when {
                busy -> {
                    Button(
                        onClick = {},
                        enabled = false,
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .height(52.dp),
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(stringResource(statusRes))
                    }
                }

                running -> {
                    FilledTonalButton(
                        onClick = onStop,
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .height(52.dp),
                        colors =
                            ButtonDefaults.filledTonalButtonColors(
                                containerColor = MaterialTheme.colorScheme.errorContainer,
                                contentColor = MaterialTheme.colorScheme.onErrorContainer,
                            ),
                    ) {
                        Icon(Icons.Filled.Stop, contentDescription = null, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.action_stop_service))
                    }
                }

                else -> {
                    Button(
                        onClick = onStart,
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .height(52.dp),
                    ) {
                        Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.action_start_service))
                    }
                }
            }
        }
    }
}

@Composable
private fun UrlCard(
    url: YomitanUrl,
    onCopy: (String) -> Unit,
) {
    Card(
        modifier =
            Modifier
                .fillMaxWidth()
                .clickable { onCopy(url.url) },
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = Icons.Filled.ContentCopy,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(22.dp),
            )
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = stringResource(url.labelRes),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = url.url,
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun InfoCard() {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.Top,
        ) {
            Icon(
                imageVector = Icons.Filled.Info,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp),
            )
            Spacer(Modifier.width(12.dp))
            Text(
                text = stringResource(R.string.main_info_loopback),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun MainScreenPreview() {
    AnkiconnectTheme(dynamicColor = false) {
        MainScreen(
            serviceState = ServiceState.State.RUNNING,
            urls =
                listOf(
                    YomitanUrl(R.string.url_label_ankiconnect, "http://127.0.0.1:8765"),
                    YomitanUrl(R.string.url_label_local_audio, "http://localhost:8765/localaudio/get/?term={term}&reading={reading}"),
                    YomitanUrl(R.string.url_label_forvo, "http://localhost:8765/?term={term}&reading={reading}"),
                ),
            onStart = {},
            onStop = {},
            onOpenSettings = {},
            onCopy = {},
            showNotificationDialog = false,
            onNotificationDialogConfirm = {},
            onNotificationDialogDismiss = {},
        )
    }
}

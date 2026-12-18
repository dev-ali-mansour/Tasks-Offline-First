package dev.alimansour.tasks.presentation.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.CloudDone
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.alimansour.tasks.R
import dev.alimansour.tasks.domain.model.SyncErrorMessage
import dev.alimansour.tasks.domain.sync.DemoServerMode
import dev.alimansour.tasks.ui.theme.ForestGreen
import dev.alimansour.tasks.ui.theme.ForestGreenContainer
import dev.alimansour.tasks.ui.theme.SoftErrorContainer
import dev.alimansour.tasks.ui.theme.SoftErrorRed
import dev.alimansour.tasks.ui.theme.WarmAmber
import dev.alimansour.tasks.ui.theme.WarmAmberContainer

@Composable
fun SyncStatusBanner(
    pendingCount: Int,
    isSyncing: Boolean,
    demoServerMode: DemoServerMode,
    onOpenDemoSheet: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val containerColor = when {
        demoServerMode == DemoServerMode.OFFLINE || demoServerMode == DemoServerMode.SERVER_503 -> WarmAmberContainer
        demoServerMode == DemoServerMode.CLIENT_422 -> SoftErrorContainer
        pendingCount > 0 -> WarmAmberContainer
        else -> ForestGreenContainer
    }
    val contentColor = when {
        demoServerMode == DemoServerMode.OFFLINE || demoServerMode == DemoServerMode.SERVER_503 -> WarmAmber
        demoServerMode == DemoServerMode.CLIENT_422 -> SoftErrorRed
        pendingCount > 0 -> WarmAmber
        else -> ForestGreen
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = containerColor,
        onClick = onOpenDemoSheet,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f),
            ) {
                if (isSyncing) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = contentColor,
                    )
                } else {
                    val icon = when {
                        demoServerMode == DemoServerMode.OFFLINE -> Icons.Outlined.CloudOff
                        demoServerMode == DemoServerMode.CLIENT_422 -> Icons.Outlined.ErrorOutline
                        pendingCount > 0 -> Icons.Outlined.Schedule
                        else -> Icons.Outlined.CloudDone
                    }
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = contentColor,
                        modifier = Modifier.size(18.dp),
                    )
                }
                Spacer(modifier = Modifier.width(10.dp))
                Column {
                    val headline = when {
                        isSyncing -> stringResource(R.string.status_syncing)
                        pendingCount > 0 -> "$pendingCount pending in Room"
                        else -> "All local changes synced"
                    }
                    Text(
                        text = headline,
                        style = MaterialTheme.typography.titleMedium,
                        color = contentColor,
                    )
                    Text(
                        text = "Server: ${demoServerMode.label}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = contentColor.copy(alpha = 0.85f),
                    )
                }
            }
            Text(
                text = "Configure",
                style = MaterialTheme.typography.labelMedium,
                color = contentColor,
            )
        }
    }
}

@Composable
fun SyncErrorBanner(
    error: SyncErrorMessage,
    onRetryTask: ((String) -> Unit)?,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = SoftErrorContainer,
        border = BorderStroke(1.dp, SoftErrorRed.copy(alpha = 0.3f)),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, top = 8.dp, bottom = 8.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = Icons.Outlined.ErrorOutline,
                contentDescription = null,
                tint = SoftErrorRed,
                modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = error.message,
                style = MaterialTheme.typography.bodyMedium,
                color = SoftErrorRed,
                modifier = Modifier.weight(1f),
            )
            if (error.taskId != null && onRetryTask != null) {
                TextButton(onClick = { onRetryTask(error.taskId) }) {
                    Text(text = "Retry", color = SoftErrorRed)
                }
            }
            IconButton(onClick = onDismiss) {
                Icon(
                    imageVector = Icons.Outlined.Close,
                    contentDescription = stringResource(R.string.cd_dismiss_error),
                    tint = SoftErrorRed,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

package dev.alimansour.tasks.presentation.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.alimansour.tasks.R
import dev.alimansour.tasks.domain.sync.DemoServerMode

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DemoServerSheet(
    currentMode: DemoServerMode,
    onSelectMode: (DemoServerMode) -> Unit,
    onSimulateConflict: (newerThanLocal: Boolean) -> Unit,
    onSeedRemoteTask: () -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = stringResource(R.string.demo_sheet_title),
                style = MaterialTheme.typography.headlineSmall,
            )
            Text(
                text = stringResource(R.string.demo_sheet_subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            DemoServerMode.entries.forEach { mode ->
                val selected = mode == currentMode
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onSelectMode(mode) },
                    shape = RoundedCornerShape(12.dp),
                    color = if (selected) {
                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                    } else {
                        MaterialTheme.colorScheme.surface
                    },
                    border = BorderStroke(
                        width = 1.dp,
                        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                    ),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(
                            selected = selected,
                            onClick = { onSelectMode(mode) },
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = mode.label,
                                style = MaterialTheme.typography.titleMedium,
                            )
                            Text(
                                text = mode.description,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }

            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))

            Text(
                text = "Remote Reconciliation Demos (Slide 18)",
                style = MaterialTheme.typography.titleMedium,
            )
            OutlinedButton(
                onClick = onSeedRemoteTask,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("Add task on remote server & pull")
            }
            OutlinedButton(
                onClick = { onSimulateConflict(true) },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("Simulate remote conflict (Remote newer wins)")
            }
            OutlinedButton(
                onClick = { onSimulateConflict(false) },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("Simulate remote conflict (Local newer wins)")
            }
        }
    }
}

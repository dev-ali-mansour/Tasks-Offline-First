package dev.alimansour.tasks.presentation.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import dev.alimansour.tasks.R
import dev.alimansour.tasks.presentation.EditorState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TaskEditorSheet(
    editorState: EditorState,
    onDraftTitleChanged: (String) -> Unit,
    onSubmit: () -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(
                text = if (editorState.isEditing) {
                    stringResource(R.string.editor_edit_task)
                } else {
                    stringResource(R.string.editor_new_task)
                },
                style = MaterialTheme.typography.headlineSmall,
            )

            OutlinedTextField(
                value = editorState.draftTitle,
                onValueChange = onDraftTitleChanged,
                label = { Text(stringResource(R.string.editor_title_label)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { if (editorState.canSubmit) onSubmit() }),
                modifier = Modifier.fillMaxWidth(),
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
            ) {
                TextButton(onClick = onDismiss) {
                    Text(stringResource(R.string.editor_cancel))
                }
                Button(
                    onClick = onSubmit,
                    enabled = editorState.canSubmit,
                ) {
                    Text(stringResource(R.string.editor_save))
                }
            }
        }
    }
}

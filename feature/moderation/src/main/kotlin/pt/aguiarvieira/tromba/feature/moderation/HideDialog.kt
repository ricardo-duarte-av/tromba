package pt.aguiarvieira.tromba.feature.moderation

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource

/** Explains what muting or blocking someone does, and asks whether to go ahead. */
@Composable
fun HideDialog(handle: String, block: Boolean, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(if (block) R.string.block_question else R.string.mute_question, handle)) },
        text = { Text(stringResource(if (block) R.string.block_explanation else R.string.mute_explanation)) },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(stringResource(if (block) R.string.block_confirm else R.string.mute_confirm))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } }
    )
}

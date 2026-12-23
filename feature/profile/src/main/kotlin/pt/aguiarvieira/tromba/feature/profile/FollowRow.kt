@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package pt.aguiarvieira.tromba.feature.profile

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import pt.aguiarvieira.tromba.core.model.Relationship
import pt.aguiarvieira.tromba.core.model.RelationshipChange

/** The follow button and what else there is between the reader and this person. */
@Composable
internal fun FollowRow(
    relationship: Relationship,
    changing: Boolean,
    profile: ProfileUi,
    onChange: (RelationshipChange, Boolean) -> Unit
) {
    var leaving by rememberSaveable { mutableStateOf(false) }
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        itemVerticalAlignment = Alignment.CenterVertically
    ) {
        val shapes = ButtonDefaults.shapes()
        when {
            relationship.blocking -> OutlinedButton(
                onClick = { onChange(RelationshipChange.Block, false) },
                shapes = shapes,
                enabled = !changing
            ) { Text(stringResource(R.string.profile_unblock)) }

            relationship.following || relationship.requested -> FilledTonalButton(
                onClick = { leaving = true },
                shapes = shapes,
                enabled = !changing
            ) {
                val label = if (relationship.following) R.string.profile_following else R.string.profile_requested
                Text(stringResource(label))
            }

            else -> Button(
                onClick = { onChange(RelationshipChange.Follow, true) },
                shapes = shapes,
                enabled = !changing
            ) { Text(stringResource(R.string.profile_follow)) }
        }
        listOfNotNull(
            R.string.profile_follows_you.takeIf { relationship.followedBy },
            R.string.profile_muted.takeIf { relationship.muting }
        ).forEach {
            Text(
                stringResource(it),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
    if (leaving) {
        val pending = relationship.requested
        AlertDialog(
            onDismissRequest = { leaving = false },
            title = {
                val question =
                    if (pending) R.string.profile_withdraw_question else R.string.profile_unfollow_question
                Text(stringResource(question, profile.author.handle))
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        leaving = false
                        onChange(RelationshipChange.Follow, false)
                    }
                ) { Text(stringResource(if (pending) R.string.profile_withdraw else R.string.profile_unfollow)) }
            },
            dismissButton = {
                TextButton(onClick = { leaving = false }) { Text(stringResource(R.string.accounts_cancel)) }
            }
        )
    }
}

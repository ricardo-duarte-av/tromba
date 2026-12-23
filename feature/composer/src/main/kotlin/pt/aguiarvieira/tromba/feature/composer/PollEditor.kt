package pt.aguiarvieira.tromba.feature.composer

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.maxLengthTrim
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.setValue
import androidx.compose.runtime.toMutableStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import kotlin.time.Duration
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import pt.aguiarvieira.tromba.core.designsystem.icon.TrombaIcons
import pt.aguiarvieira.tromba.core.model.NewPoll
import pt.aguiarvieira.tromba.core.model.PostingRules

internal enum class PollDuration(@param:StringRes val label: Int, val duration: Duration) {
    HalfHour(R.string.poll_30_minutes, 30.minutes),
    Hour(R.string.poll_1_hour, 1.hours),
    SixHours(R.string.poll_6_hours, 6.hours),
    Day(R.string.poll_1_day, 1.days),
    ThreeDays(R.string.poll_3_days, 3.days),
    Week(R.string.poll_7_days, 7.days)
}

/** A poll being written. */
@Stable
internal class PollDraft(options: List<String> = listOf("", "")) {
    val options = options.map { TextFieldState(it) }.toMutableStateList()
    var multiple by mutableStateOf(false)
    var duration by mutableStateOf(PollDuration.Day)

    /** @return null while it cannot be sent. */
    fun toPoll(): NewPoll? {
        val filled = options.map { it.text.toString().trim() }.filter { it.isNotEmpty() }
        return if (filled.size < 2 || filled.distinct().size != filled.size) {
            null
        } else {
            NewPoll(filled, multiple, duration.duration)
        }
    }

    companion object {
        /** Keeps the poll when the app is killed in the background. */
        val Saver = listSaver<PollDraft?, Any>(
            save = { poll ->
                if (poll == null) {
                    emptyList()
                } else {
                    listOf(poll.multiple, poll.duration.name) + poll.options.map { it.text.toString() }
                }
            },
            restore = { saved ->
                PollDraft(saved.drop(2).map { it as String }).apply {
                    multiple = saved[0] as Boolean
                    duration = PollDuration.valueOf(saved[1] as String)
                }
            }
        )
    }
}

@Composable
internal fun PollEditor(poll: PollDraft, rules: PostingRules) {
    OutlinedCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            poll.options.forEachIndexed { index, option ->
                key(option) {
                    val remove: () -> Unit = { poll.options.remove(option) }
                    OptionField(
                        option,
                        number = index + 1,
                        maxLength = rules.maxPollOptionLength,
                        onRemove = remove.takeIf { poll.options.size > 2 }
                    )
                }
            }
            if (poll.options.size < rules.maxPollOptions) {
                TextButton(onClick = { poll.options.add(TextFieldState()) }) {
                    Text(stringResource(R.string.poll_add_option))
                }
            }
            SwitchRow(stringResource(R.string.poll_multiple), poll.multiple) { poll.multiple = it }
            DurationPicker(poll.duration) { poll.duration = it }
        }
    }
}

@Composable
private fun OptionField(option: TextFieldState, number: Int, maxLength: Int, onRemove: (() -> Unit)?) {
    OutlinedTextField(
        state = option,
        modifier = Modifier.fillMaxWidth(),
        label = { Text(stringResource(R.string.poll_option, number)) },
        trailingIcon = onRemove?.let {
            {
                IconButton(onClick = it) {
                    Icon(painterResource(TrombaIcons.Close), stringResource(R.string.poll_remove_option, number))
                }
            }
        },
        inputTransformation = InputTransformation.maxLengthTrim(maxLength),
        lineLimits = TextFieldLineLimits.SingleLine
    )
}

@Composable
private fun DurationPicker(duration: PollDuration, onChange: (PollDuration) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        TextButton(onClick = { open = true }) {
            Text(stringResource(R.string.poll_duration, stringResource(duration.label)))
        }
        DropdownMenu(open, onDismissRequest = { open = false }) {
            PollDuration.entries.forEach {
                DropdownMenuItem(
                    text = { Text(stringResource(it.label)) },
                    onClick = {
                        open = false
                        onChange(it)
                    }
                )
            }
        }
    }
}

@Composable
internal fun SwitchRow(label: String, on: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .toggleable(on, role = Role.Switch, onValueChange = onChange)
            .heightIn(min = 48.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, Modifier.weight(1f))
        Switch(on, onCheckedChange = null)
    }
}

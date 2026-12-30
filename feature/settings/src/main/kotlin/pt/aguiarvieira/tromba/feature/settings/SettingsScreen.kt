@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package pt.aguiarvieira.tromba.feature.settings

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberSliderState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.util.Locale
import kotlin.math.roundToInt
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf
import pt.aguiarvieira.tromba.core.data.Session
import pt.aguiarvieira.tromba.core.designsystem.icon.TrombaIcons
import pt.aguiarvieira.tromba.core.model.AppColours
import pt.aguiarvieira.tromba.core.model.Autoplay
import pt.aguiarvieira.tromba.core.model.GestureAction
import pt.aguiarvieira.tromba.core.model.LinkTarget
import pt.aguiarvieira.tromba.core.model.SensitiveMedia
import pt.aguiarvieira.tromba.core.model.Settings
import pt.aguiarvieira.tromba.core.model.Spoilers
import pt.aguiarvieira.tromba.core.model.ThemeMode
import pt.aguiarvieira.tromba.core.model.Visibility

/**
 * The reader's choices: most for this device, and what new posts get for the account on screen, which its server keeps.
 *
 * @param onOpenNotifications opens Android's settings for the app's notifications.
 */
@Composable
fun SettingsScreen(session: Session, onOpenAbout: () -> Unit, onOpenNotifications: () -> Unit, onBack: () -> Unit) {
    val viewModel = koinViewModel<SettingsViewModel>(key = "${session.account.key}/settings") {
        parametersOf(session)
    }
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val posting by viewModel.posting.collectAsStateWithLifecycle()
    val container = MaterialTheme.colorScheme.surfaceContainer
    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()
    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        containerColor = container,
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.settings_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(painterResource(TrombaIcons.Back), stringResource(R.string.settings_back))
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = container,
                    scrolledContainerColor = container
                ),
                scrollBehavior = scrollBehavior
            )
        }
    ) { padding ->
        Box(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(Modifier.widthIn(max = 640.dp).fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
                Appearance(settings, viewModel::update)
                val server = session.account.capabilities.reading
                Reading(settings, ServerChoices(server.media, server.expandSpoilers), viewModel::update)
                Home(settings, viewModel::update)
                Gestures(settings, viewModel::update)
                Asking(settings, viewModel::update)
                Posting(session.account.handle, posting, viewModel::savePosting)
                Section(R.string.settings_section_app) {
                    Group(2) {
                        row { position ->
                            Item(
                                R.string.settings_notifications,
                                position,
                                onClick = onOpenNotifications,
                                detail = stringResource(R.string.settings_notifications_detail)
                            )
                        }
                        row { position -> Item(R.string.settings_about, position, onClick = onOpenAbout) }
                    }
                }
            }
        }
    }
}

/** What the account's server says, for the choices that can follow it. */
private data class ServerChoices(val media: SensitiveMedia, val spoilers: Boolean)

private typealias Change = ((Settings) -> Settings) -> Unit

@Composable
private fun Appearance(settings: Settings, update: Change) = Section(R.string.settings_section_appearance) {
    Group(5) {
        row { position ->
            ChoiceItem(
                R.string.settings_theme,
                position,
                ThemeMode.entries,
                settings.theme,
                labels = ThemeMode.entries.map { stringResource(it.label) },
                onChoose = { choice -> update { it.copy(theme = choice) } }
            )
        }
        row { position ->
            SwitchItem(
                R.string.settings_pure_black,
                position,
                settings.pureBlack,
                detail = R.string.settings_pure_black_detail,
                enabled = settings.theme != ThemeMode.Light
            ) { on -> update { it.copy(pureBlack = on) } }
        }
        row { position ->
            ChoiceItem(
                R.string.settings_colours,
                position,
                AppColours.entries,
                settings.colours,
                labels = AppColours.entries.map { stringResource(it.label) },
                onChoose = { choice -> update { it.copy(colours = choice) } }
            )
        }
        row { position ->
            SwitchItem(
                R.string.settings_author_colours,
                position,
                settings.authorColours,
                detail = R.string.settings_author_colours_detail
            ) { on -> update { it.copy(authorColours = on) } }
        }
        row { position ->
            TextSizeItem(settings.postTextScale, position) { scale -> update { it.copy(postTextScale = scale) } }
        }
    }
}

@Composable
private fun Reading(settings: Settings, server: ServerChoices, update: Change) = Section(
    R.string.settings_section_reading
) {
    Group(5) {
        row { position ->
            val serverLabel = stringResource(server.media.label)
            ChoiceItem(
                R.string.settings_media,
                position,
                SensitiveMedia.entries,
                settings.sensitiveMedia,
                labels = SensitiveMedia.entries.map {
                    if (it == SensitiveMedia.FromServer) {
                        stringResource(it.label, serverLabel)
                    } else {
                        stringResource(it.label)
                    }
                },
                onChoose = { choice -> update { it.copy(sensitiveMedia = choice) } }
            )
        }
        row { position ->
            val serverLabel = stringResource(if (server.spoilers) Spoilers.Show.label else Spoilers.Hide.label)
            ChoiceItem(
                R.string.settings_spoilers,
                position,
                Spoilers.entries,
                settings.spoilers,
                labels = Spoilers.entries.map {
                    if (it == Spoilers.FromServer) {
                        stringResource(it.label, serverLabel)
                    } else {
                        stringResource(it.label)
                    }
                },
                onChoose = { choice -> update { it.copy(spoilers = choice) } }
            )
        }
        row { position ->
            SwitchItem(
                R.string.settings_descriptions,
                position,
                settings.showDescriptions,
                detail = R.string.settings_descriptions_detail
            ) { on -> update { it.copy(showDescriptions = on) } }
        }
        row { position ->
            ChoiceItem(
                R.string.settings_autoplay,
                position,
                Autoplay.entries,
                settings.autoplay,
                labels = Autoplay.entries.map { stringResource(it.label) },
                onChoose = { choice -> update { it.copy(autoplay = choice) } }
            )
        }
        row { position ->
            ChoiceItem(
                R.string.settings_links,
                position,
                LinkTarget.entries,
                settings.links,
                labels = LinkTarget.entries.map { stringResource(it.label) },
                onChoose = { choice -> update { it.copy(links = choice) } },
                detail = R.string.settings_links_detail
            )
        }
    }
}

@Composable
private fun Home(settings: Settings, update: Change) = Section(R.string.settings_section_home) {
    Group(2) {
        row { position ->
            SwitchItem(R.string.settings_home_boosts, position, settings.homeBoosts) { on ->
                update { it.copy(homeBoosts = on) }
            }
        }
        row { position ->
            SwitchItem(
                R.string.settings_home_replies,
                position,
                settings.homeReplies,
                detail = R.string.settings_home_replies_detail
            ) { on -> update { it.copy(homeReplies = on) } }
        }
    }
}

@Composable
private fun Gestures(settings: Settings, update: Change) = Section(R.string.settings_section_gestures) {
    Group(3) {
        row { position ->
            ChoiceItem(
                R.string.settings_double_tap,
                position,
                GestureAction.entries,
                settings.doubleTap,
                labels = GestureAction.entries.map { stringResource(it.label) },
                onChoose = { choice -> update { it.copy(doubleTap = choice) } },
                detail = R.string.settings_double_tap_detail
            )
        }
        row { position ->
            ChoiceItem(
                R.string.settings_swipe_left,
                position,
                GestureAction.entries,
                settings.swipeLeft,
                labels = GestureAction.entries.map { stringResource(it.label) },
                onChoose = { choice -> update { it.copy(swipeLeft = choice) } }
            )
        }
        row { position ->
            ChoiceItem(
                R.string.settings_swipe_right,
                position,
                GestureAction.entries,
                settings.swipeRight,
                labels = GestureAction.entries.map { stringResource(it.label) },
                onChoose = { choice -> update { it.copy(swipeRight = choice) } }
            )
        }
    }
}

@Composable
private fun Asking(settings: Settings, update: Change) = Section(R.string.settings_section_asking) {
    Group(3) {
        row { position ->
            SwitchItem(R.string.settings_confirm_boosts, position, settings.confirmBoosts) { on ->
                update { it.copy(confirmBoosts = on) }
            }
        }
        row { position ->
            SwitchItem(R.string.settings_confirm_favourites, position, settings.confirmFavourites) { on ->
                update { it.copy(confirmFavourites = on) }
            }
        }
        row { position ->
            SwitchItem(R.string.settings_remind_descriptions, position, settings.remindDescriptions) { on ->
                update { it.copy(remindDescriptions = on) }
            }
        }
    }
}

@Composable
private fun Posting(handle: String, posting: PostingDefaults, save: (Visibility, String?) -> Unit) =
    Section(R.string.settings_section_posting, stringResource(R.string.settings_section_posting_detail, handle)) {
        Group(2) {
            row { position ->
                ChoiceItem(
                    R.string.settings_visibility,
                    position,
                    POSTING_VISIBILITIES,
                    posting.visibility.takeIf { it in POSTING_VISIBILITIES } ?: Visibility.Public,
                    labels = POSTING_VISIBILITIES.map { stringResource(it.label) },
                    onChoose = { choice -> save(choice, posting.language) },
                    enabled = !posting.saving
                )
            }
            row { position -> LanguageItem(posting, position) { save(posting.visibility, it) } }
        }
        if (posting.failed) {
            Text(
                stringResource(R.string.settings_posting_failed),
                Modifier.padding(top = 8.dp),
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodyMedium
            )
        }
    }

/** Direct messages need people to send them to, so no server takes them as the default. */
private val POSTING_VISIBILITIES = listOf(Visibility.Public, Visibility.Unlisted, Visibility.Followers)

@Composable
private fun Section(@StringRes title: Int, detail: String? = null, content: @Composable () -> Unit) {
    Column(Modifier.padding(top = 16.dp, bottom = 8.dp)) {
        Text(
            stringResource(title),
            Modifier.padding(start = 16.dp, bottom = 4.dp).semantics { heading() },
            style = MaterialTheme.typography.titleSmallEmphasized,
            color = MaterialTheme.colorScheme.primary
        )
        if (detail != null) {
            Text(
                detail,
                Modifier.padding(start = 16.dp, bottom = 8.dp),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        content()
    }
}

/** Where a row is in its group, which shapes its corners. */
private class Position(val index: Int, val count: Int)

private class GroupScope(private val count: Int) {
    val rows = mutableListOf<@Composable (Position) -> Unit>()

    fun row(content: @Composable (Position) -> Unit) {
        rows += content
    }

    @Composable
    fun Show() {
        check(rows.size == count) { "The group says it has $count rows, but has ${rows.size}" }
        rows.forEachIndexed { index, row -> row(Position(index, count)) }
    }
}

@Composable
private fun Group(count: Int, rows: GroupScope.() -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
        GroupScope(count).apply(rows).Show()
    }
}

@Composable
private fun Item(
    @StringRes title: Int,
    position: Position,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    detail: String? = null,
    enabled: Boolean = true,
    trailing: (@Composable () -> Unit)? = null
) = SegmentedListItem(
    onClick = onClick,
    modifier = modifier,
    enabled = enabled,
    shapes = ListItemDefaults.segmentedShapes(position.index, position.count),
    supportingContent = detail?.let { { Text(it) } },
    trailingContent = trailing
) {
    Text(stringResource(title))
}

@Composable
private fun SwitchItem(
    @StringRes title: Int,
    position: Position,
    on: Boolean,
    @StringRes detail: Int? = null,
    enabled: Boolean = true,
    onChange: (Boolean) -> Unit
) = SegmentedListItem(
    checked = on,
    onCheckedChange = onChange,
    shapes = ListItemDefaults.segmentedShapes(position.index, position.count),
    enabled = enabled,
    supportingContent = detail?.let { { Text(stringResource(it)) } },
    trailingContent = { Switch(on, onCheckedChange = null, enabled = enabled) }
) {
    Text(stringResource(title))
}

/**
 * A row that shows the current choice and offers the others in a dialog.
 *
 * @param labels what to call each of [choices], in the same order.
 * @param detail explains the row, below the current choice.
 */
@Composable
private fun <T> ChoiceItem(
    @StringRes title: Int,
    position: Position,
    choices: List<T>,
    current: T,
    labels: List<String>,
    onChoose: (T) -> Unit,
    @StringRes detail: Int? = null,
    enabled: Boolean = true
) {
    var open by rememberSaveable { mutableStateOf(false) }
    val currentText = labels[choices.indexOf(current)]
    val supporting = detail?.let { "$currentText\n${stringResource(it)}" } ?: currentText
    Item(
        title,
        position,
        onClick = { open = true },
        modifier = Modifier.semantics { stateDescription = currentText },
        detail = supporting,
        enabled = enabled
    )
    if (!open) return
    AlertDialog(
        onDismissRequest = { open = false },
        title = { Text(stringResource(title)) },
        text = {
            Column(Modifier.selectableGroup()) {
                choices.forEachIndexed { index, choice ->
                    RadioRow(labels[index], choice == current) {
                        open = false
                        if (choice != current) onChoose(choice)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { open = false }) { Text(stringResource(R.string.settings_cancel)) } }
    )
}

@Composable
private fun RadioRow(label: String, selected: Boolean, onSelect: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .selectable(selected, role = Role.RadioButton, onClick = onSelect)
            .heightIn(min = 48.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        RadioButton(selected, onClick = null)
        Text(label)
    }
}

/** A slider with a sample that shows the size as it changes. Saved when the reader lets go. */
@Composable
private fun TextSizeItem(scale: Float, position: Position, onChange: (Float) -> Unit) {
    val slider = rememberSliderState(
        scale,
        steps = TEXT_SIZE_STEPS,
        trackRange = Settings.MIN_TEXT_SCALE..Settings.MAX_TEXT_SCALE
    )
    val shown = slider.value
    val percent = stringResource(R.string.settings_text_size_value, (shown * PERCENT).roundToInt())
    SegmentedListItem(
        shapes = ListItemDefaults.segmentedShapes(position.index, position.count),
        supportingContent = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(percent)
                Slider(
                    state = slider,
                    onValueChange = { slider.value = it },
                    modifier = Modifier.semantics { stateDescription = percent },
                    onValueChangeFinished = { onChange(slider.value) }
                )
                val sample = MaterialTheme.typography.bodyLarge
                Text(
                    stringResource(R.string.settings_text_size_sample),
                    style = sample.copy(fontSize = sample.fontSize * shown, lineHeight = sample.lineHeight * shown),
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }
    ) {
        Text(stringResource(R.string.settings_text_size))
    }
}

private const val PERCENT = 100

/** Steps of 5 % between the smallest and the largest size. */
private val TEXT_SIZE_STEPS = ((Settings.MAX_TEXT_SCALE - Settings.MIN_TEXT_SCALE) * 20).roundToInt() - 1

/** Every language that servers know by its two letters, by its name in the reader's language. */
@Composable
private fun LanguageItem(posting: PostingDefaults, position: Position, onChoose: (String) -> Unit) {
    var open by rememberSaveable { mutableStateOf(false) }
    // Follows a change of the app's language while the screen is open.
    val locale = LocalConfiguration.current.locales[0]
    val languages = remember(locale) {
        Locale.getISOLanguages().map { it to Locale.forLanguageTag(it).getDisplayLanguage(locale) }
            .filter { (code, name) -> name.isNotBlank() && name != code }
            .sortedBy { it.second.lowercase(locale) }
    }
    val current = posting.language?.let { code -> Locale.forLanguageTag(code).getDisplayLanguage(locale) }
        ?: stringResource(R.string.settings_language_unset)
    Item(
        R.string.settings_language,
        position,
        onClick = { open = true },
        modifier = Modifier.semantics { stateDescription = current },
        detail = "$current\n${stringResource(R.string.settings_language_detail)}",
        enabled = !posting.saving
    )
    if (!open) return
    AlertDialog(
        onDismissRequest = { open = false },
        title = { Text(stringResource(R.string.settings_language)) },
        text = {
            LazyColumn(Modifier.selectableGroup()) {
                items(languages, key = { it.first }) { (code, name) ->
                    RadioRow(name, code == posting.language) {
                        open = false
                        if (code != posting.language) onChoose(code)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { open = false }) { Text(stringResource(R.string.settings_cancel)) } }
    )
}

@get:StringRes
private val ThemeMode.label
    get() = when (this) {
        ThemeMode.System -> R.string.settings_theme_system
        ThemeMode.Light -> R.string.settings_theme_light
        ThemeMode.Dark -> R.string.settings_theme_dark
    }

@get:StringRes
private val AppColours.label
    get() = when (this) {
        AppColours.Wallpaper -> R.string.settings_colours_wallpaper
        AppColours.Tromba -> R.string.settings_colours_tromba
    }

@get:StringRes
private val SensitiveMedia.label
    get() = when (this) {
        SensitiveMedia.FromServer -> R.string.settings_from_server
        SensitiveMedia.HideSensitive -> R.string.settings_media_sensitive
        SensitiveMedia.ShowAll -> R.string.settings_media_show_all
        SensitiveMedia.HideAll -> R.string.settings_media_hide_all
    }

@get:StringRes
private val Spoilers.label
    get() = when (this) {
        Spoilers.FromServer -> R.string.settings_from_server
        Spoilers.Hide -> R.string.settings_spoilers_hide
        Spoilers.Show -> R.string.settings_spoilers_show
    }

@get:StringRes
private val Autoplay.label
    get() = when (this) {
        Autoplay.Always -> R.string.settings_autoplay_always
        Autoplay.UnmeteredOnly -> R.string.settings_autoplay_wifi
        Autoplay.Never -> R.string.settings_autoplay_never
    }

@get:StringRes
private val LinkTarget.label
    get() = when (this) {
        LinkTarget.InApp -> R.string.settings_links_in_app
        LinkTarget.Browser -> R.string.settings_links_browser
    }

@get:StringRes
private val GestureAction.label
    get() = when (this) {
        GestureAction.None -> R.string.settings_gesture_none
        GestureAction.Reply -> R.string.settings_gesture_reply
        GestureAction.Quote -> R.string.settings_gesture_quote
        GestureAction.Boost -> R.string.settings_gesture_boost
        GestureAction.Favourite -> R.string.settings_gesture_favourite
        GestureAction.Bookmark -> R.string.settings_gesture_bookmark
    }

@get:StringRes
private val Visibility.label
    get() = when (this) {
        Visibility.Public -> R.string.settings_visibility_public
        Visibility.Unlisted -> R.string.settings_visibility_unlisted
        Visibility.Followers -> R.string.settings_visibility_followers
        Visibility.Direct -> R.string.settings_visibility_direct
    }

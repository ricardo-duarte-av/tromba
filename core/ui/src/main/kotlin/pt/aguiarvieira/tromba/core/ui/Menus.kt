@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package pt.aguiarvieira.tromba.core.ui

import androidx.annotation.DrawableRes
import androidx.compose.animation.SharedTransitionScope.ResizeMode.Companion.RemeasureToBounds
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.plus
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import pt.aguiarvieira.tromba.core.designsystem.icon.TrombaIcons

/**
 * A screen of menus, lists or a form, under a large top bar that shrinks as the content scrolls.
 *
 * @param onBack null where there is nowhere to go back to.
 */
@Composable
fun ManagementScaffold(
    title: String,
    onBack: (() -> Unit)?,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    actions: @Composable RowScope.() -> Unit = {},
    floatingActionButton: @Composable () -> Unit = {},
    snackbars: SnackbarHostState? = null,
    content: @Composable (PaddingValues) -> Unit
) {
    val container = MaterialTheme.colorScheme.surfaceContainer
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    Scaffold(
        modifier = modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        containerColor = container,
        topBar = {
            LargeFlexibleTopAppBar(
                title = { Text(title, maxLines = 2) },
                subtitle = subtitle?.let { { Text(it, maxLines = 1) } },
                navigationIcon = { if (onBack != null) BackButton(onBack) },
                actions = actions,
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = container,
                    scrolledContainerColor = container
                ),
                scrollBehavior = scrollBehavior
            )
        },
        floatingActionButton = floatingActionButton,
        snackbarHost = { if (snackbars != null) SnackbarHost(snackbars) }
    ) { padding -> content(padding) }
}

@Composable
fun BackButton(onBack: () -> Unit) {
    IconButton(onClick = onBack) {
        Icon(painterResource(TrombaIcons.Back), stringResource(R.string.navigate_back))
    }
}

/**
 * Rows in groups, centred and no wider than reads well.
 *
 * @param bottomSpace room for a floating button, so that it never covers the last row.
 */
@Composable
fun ManagementList(
    padding: PaddingValues,
    modifier: Modifier = Modifier,
    state: LazyListState = rememberLazyListState(),
    bottomSpace: Boolean = false,
    content: LazyListScope.() -> Unit
) {
    Box(modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            Modifier.widthIn(max = 640.dp).fillMaxSize(),
            state = state,
            contentPadding = padding +
                PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = if (bottomSpace) 96.dp else 24.dp),
            verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap),
            content = content
        )
    }
}

/** A title over a group of rows, and what it is about. */
fun LazyListScope.sectionHeader(key: String, title: String, detail: String? = null) {
    item(key = "header:$key", contentType = "header") {
        SectionHeader(title, Modifier.animateItem(), detail)
    }
}

@Composable
fun SectionHeader(title: String, modifier: Modifier = Modifier, detail: String? = null) {
    Column(modifier.padding(start = 16.dp, end = 16.dp, top = 20.dp, bottom = 6.dp)) {
        Text(
            title,
            Modifier.semantics { heading() },
            style = MaterialTheme.typography.titleSmallEmphasized,
            color = MaterialTheme.colorScheme.primary
        )
        if (detail != null) {
            Text(
                detail,
                Modifier.padding(top = 2.dp),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

/** Where a row is in its group, which shapes its corners. */
data class RowPosition(val index: Int, val count: Int)

/**
 * One choice in a menu.
 *
 * @param web whether it opens a page of the server's website, which the row then shows.
 * @param onClick null for a row that only shows something.
 */
@Composable
fun MenuRow(
    title: String,
    position: RowPosition,
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
    @DrawableRes icon: Int? = null,
    detail: String? = null,
    web: Boolean = false,
    enabled: Boolean = true,
    leading: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null
) {
    val shapes = ListItemDefaults.segmentedShapes(position.index, position.count)
    val leadingContent: (@Composable () -> Unit)? = leading ?: icon?.let { { MenuIcon(it) } }
    val supporting: (@Composable () -> Unit)? = detail?.let { { Text(it) } }
    val trailingContent: @Composable () -> Unit = trailing ?: {
        when {
            web -> Icon(painterResource(TrombaIcons.OpenInBrowser), stringResource(R.string.menu_on_website))
            onClick != null -> Icon(painterResource(TrombaIcons.Next), contentDescription = null)
        }
    }
    if (onClick == null) {
        SegmentedListItem(
            shapes = shapes,
            modifier = modifier,
            enabled = enabled,
            leadingContent = leadingContent,
            trailingContent = trailing,
            supportingContent = supporting
        ) { Text(title) }
    } else {
        SegmentedListItem(
            onClick = onClick,
            shapes = shapes,
            modifier = modifier,
            enabled = enabled,
            leadingContent = leadingContent,
            trailingContent = trailingContent,
            supportingContent = supporting
        ) { Text(title) }
    }
}

/** A choice that is on or off. */
@Composable
fun SwitchRow(
    title: String,
    position: RowPosition,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    detail: String? = null,
    enabled: Boolean = true,
    @DrawableRes icon: Int? = null
) = SegmentedListItem(
    checked = checked,
    onCheckedChange = onCheckedChange,
    shapes = ListItemDefaults.segmentedShapes(position.index, position.count),
    modifier = modifier,
    enabled = enabled,
    leadingContent = icon?.let { { MenuIcon(it) } },
    supportingContent = detail?.let { { Text(it) } },
    trailingContent = { Switch(checked, onCheckedChange = null, enabled = enabled) }
) {
    Text(title)
}

/** One of several choices, of which only one can be on. */
@Composable
fun ChoiceRow(
    title: String,
    position: RowPosition,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    detail: String? = null,
    enabled: Boolean = true,
    @DrawableRes icon: Int? = null
) = SegmentedListItem(
    selected = selected,
    onClick = onClick,
    shapes = ListItemDefaults.segmentedShapes(position.index, position.count),
    modifier = modifier,
    enabled = enabled,
    leadingContent = icon?.let { { MenuIcon(it) } },
    supportingContent = detail?.let { { Text(it) } },
    trailingContent = { RadioButton(selected, onClick = null, enabled = enabled) }
) {
    Text(title)
}

/** Shapes that set the icons of menus apart, so that each section has a look of its own. */
enum class MenuShape { Cookie, Clover, Sunny, Gem, Pill }

/** An icon in a tonal shape, at the start of a row. */
@Composable
fun MenuIcon(
    @DrawableRes icon: Int,
    modifier: Modifier = Modifier,
    shape: MenuShape = MenuShape.Cookie,
    container: Color = MaterialTheme.colorScheme.secondaryContainer,
    content: Color = MaterialTheme.colorScheme.onSecondaryContainer
) {
    Surface(modifier.size(40.dp), shape = menuShape(shape), color = container, contentColor = content) {
        Box(contentAlignment = Alignment.Center) {
            Icon(painterResource(icon), contentDescription = null, Modifier.size(22.dp))
        }
    }
}

@Composable
private fun menuShape(shape: MenuShape): Shape {
    val polygon = remember(shape) {
        when (shape) {
            MenuShape.Cookie -> MaterialShapes.Cookie9Sided
            MenuShape.Clover -> MaterialShapes.Clover4Leaf
            MenuShape.Sunny -> MaterialShapes.Sunny
            MenuShape.Gem -> MaterialShapes.Gem
            MenuShape.Pill -> MaterialShapes.Pill
        }
    }
    return polygon.toShape()
}

/**
 * Grows what was tapped into the screen it opens, and shrinks it back: Material's container transform. Give the row and
 * the screen the same [key]. Does nothing where nothing is animated.
 */
@Composable
fun Modifier.containerTransform(key: String, shape: Shape = MaterialTheme.shapes.large): Modifier {
    val scope = LocalSharedMediaScope.current ?: return this
    return with(scope.transition) {
        sharedBounds(
            rememberSharedContentState("container:$key"),
            scope.visibility,
            resizeMode = RemeasureToBounds,
            clipInOverlayDuringTransition = OverlayClip(shape)
        )
    }
}

/**
 * Someone in a list, with what can be done about them at the end.
 *
 * @param onClick null where tapping the person does nothing.
 */
@Composable
fun PersonItem(
    person: AuthorUi,
    position: RowPosition,
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
    detail: String? = null,
    trailing: (@Composable () -> Unit)? = null
) {
    val shapes = ListItemDefaults.segmentedShapes(position.index, position.count)
    val avatar: @Composable () -> Unit = { Avatar(person.shownAvatar(), 40.dp) }
    val supporting: @Composable () -> Unit = {
        Text(if (detail == null) "@${person.handle}" else "@${person.handle}\n$detail", maxLines = 3)
    }
    if (onClick == null) {
        SegmentedListItem(
            shapes = shapes,
            modifier = modifier,
            leadingContent = avatar,
            trailingContent = trailing,
            supportingContent = supporting
        ) { RichText(person.name, maxLines = 1) }
    } else {
        SegmentedListItem(
            onClick = onClick,
            shapes = shapes,
            modifier = modifier,
            leadingContent = avatar,
            trailingContent = trailing,
            supportingContent = supporting
        ) { RichText(person.name, maxLines = 1) }
    }
}

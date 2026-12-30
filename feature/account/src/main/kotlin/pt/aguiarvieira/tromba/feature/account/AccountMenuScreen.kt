@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package pt.aguiarvieira.tromba.feature.account

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import pt.aguiarvieira.tromba.backend.api.WebPage
import pt.aguiarvieira.tromba.core.data.Session
import pt.aguiarvieira.tromba.core.designsystem.icon.TrombaIcons
import pt.aguiarvieira.tromba.core.ui.Avatar
import pt.aguiarvieira.tromba.core.ui.ManagementList
import pt.aguiarvieira.tromba.core.ui.ManagementScaffold
import pt.aguiarvieira.tromba.core.ui.MenuRow
import pt.aguiarvieira.tromba.core.ui.RowPosition
import pt.aguiarvieira.tromba.core.ui.SectionHeader
import pt.aguiarvieira.tromba.core.ui.containerTransform

/** The screens of the reader's own account that the app has. */
enum class AccountScreen { Profile, Featured, Privacy, PostingDefaults, Relationships, Filters }

/**
 * Everything the server's settings pages offer for the reader's account, in the same groups. What apps cannot change
 * opens on the website.
 *
 * @param onOpenWeb opens a page of the server's website.
 */
@Composable
fun AccountMenuScreen(
    session: Session,
    onOpen: (AccountScreen) -> Unit,
    onOpenWeb: (String) -> Unit,
    onBack: () -> Unit
) {
    val account = session.account
    val backend = session.backend
    val managed = backend.accountManagement != null
    val app = { title: Int, icon: Int, screen: AccountScreen, detail: Int ->
        MenuEntry.App(title, icon, screen, detail).takeIf { managed }
    }
    val sections = listOf(
        MenuSection(
            R.string.account_section_profile,
            listOfNotNull(
                app(
                    R.string.account_profile,
                    TrombaIcons.Person,
                    AccountScreen.Profile,
                    R.string.account_profile_detail
                ),
                app(
                    R.string.account_featured,
                    TrombaIcons.Tag,
                    AccountScreen.Featured,
                    R.string.account_featured_detail
                ),
                web(R.string.account_verification, TrombaIcons.Verified, WebPage.Verification)
            )
        ),
        MenuSection(
            R.string.account_section_privacy,
            listOfNotNull(
                app(
                    R.string.account_privacy,
                    TrombaIcons.Public,
                    AccountScreen.Privacy,
                    R.string.account_privacy_detail
                )
            )
        ),
        MenuSection(
            R.string.account_section_preferences,
            listOfNotNull(
                app(
                    R.string.account_posting_defaults,
                    TrombaIcons.PostDefaults,
                    AccountScreen.PostingDefaults,
                    R.string.account_posting_defaults_detail
                ),
                web(R.string.account_appearance, TrombaIcons.Appearance, WebPage.Appearance),
                web(R.string.account_email_notifications, TrombaIcons.Direct, WebPage.EmailNotifications),
                web(R.string.account_other, TrombaIcons.Tune, WebPage.OtherPreferences)
            )
        ),
        MenuSection(
            R.string.account_section_relationships,
            listOfNotNull(
                app(
                    R.string.account_relationships,
                    TrombaIcons.Groups,
                    AccountScreen.Relationships,
                    R.string.account_relationships_detail
                ),
                web(R.string.account_severed, TrombaIcons.LinkOff, WebPage.SeveredRelationships)
            )
        ),
        MenuSection(
            R.string.account_section_posts,
            listOfNotNull(
                MenuEntry.App(
                    R.string.account_filters,
                    TrombaIcons.Filter,
                    AccountScreen.Filters,
                    R.string.account_filters_detail
                ).takeIf { account.capabilities.filters },
                web(
                    R.string.account_cleanup,
                    TrombaIcons.History,
                    WebPage.StatusesCleanup,
                    R.string.account_cleanup_detail
                )
            )
        ),
        MenuSection(
            R.string.account_section_account,
            listOf(
                web(
                    R.string.account_settings,
                    TrombaIcons.Lock,
                    WebPage.AccountSettings,
                    R.string.account_settings_detail
                ),
                web(R.string.account_two_factor, TrombaIcons.TwoFactor, WebPage.TwoFactor),
                web(R.string.account_apps, TrombaIcons.Apps, WebPage.AuthorizedApps)
            )
        ),
        MenuSection(
            R.string.account_section_data,
            listOf(
                web(R.string.account_import, TrombaIcons.Import, WebPage.Import),
                web(R.string.account_export, TrombaIcons.Export, WebPage.Export)
            )
        ),
        MenuSection(
            R.string.account_section_more,
            listOfNotNull(
                web(
                    R.string.account_invites,
                    TrombaIcons.PersonAdd,
                    WebPage.Invites
                ).takeIf { account.capabilities.invites },
                web(R.string.account_development, TrombaIcons.Code, WebPage.Development)
            )
        )
    ).mapNotNull { section ->
        val entries = section.entries.filter { it !is MenuEntry.Web || backend.webPage(it.page) != null }
        section.copy(entries = entries).takeIf { entries.isNotEmpty() }
    }
    ManagementScaffold(
        title = stringResource(R.string.account_title),
        subtitle = "@${account.handle}",
        onBack = onBack
    ) { padding ->
        ManagementList(padding) {
            item(key = "header", contentType = "header") {
                Header(
                    avatarUrl = account.avatarUrl,
                    name = account.displayName,
                    onEdit = { onOpen(AccountScreen.Profile) }.takeIf { managed }
                )
            }
            sections.forEach { section ->
                menu(section, onOpen = { entry ->
                    when (entry) {
                        is MenuEntry.App -> onOpen(entry.screen)
                        is MenuEntry.Web -> backend.webPage(entry.page)?.let(onOpenWeb)
                    }
                })
            }
        }
    }
}

private fun web(@StringRes title: Int, @DrawableRes icon: Int, page: WebPage, @StringRes detail: Int? = null) =
    MenuEntry.Web(title, icon, page, detail)

private sealed interface MenuEntry {
    val title: Int
    val icon: Int
    val detail: Int?

    data class App(
        @param:StringRes override val title: Int,
        @param:DrawableRes override val icon: Int,
        val screen: AccountScreen,
        @param:StringRes override val detail: Int? = null
    ) : MenuEntry

    data class Web(
        @param:StringRes override val title: Int,
        @param:DrawableRes override val icon: Int,
        val page: WebPage,
        @param:StringRes override val detail: Int? = null
    ) : MenuEntry
}

private data class MenuSection(@param:StringRes val title: Int, val entries: List<MenuEntry>)

private fun LazyListScope.menu(section: MenuSection, onOpen: (MenuEntry) -> Unit) {
    item(key = "title:${section.title}", contentType = "header") {
        SectionHeader(stringResource(section.title))
    }
    section.entries.forEachIndexed { index, entry ->
        item(key = "entry:${entry.title}", contentType = "entry") {
            val key = (entry as? MenuEntry.App)?.screen?.name
            MenuRow(
                title = stringResource(entry.title),
                position = RowPosition(index, section.entries.size),
                onClick = { onOpen(entry) },
                modifier = if (key != null) Modifier.containerTransform("account:$key") else Modifier,
                icon = entry.icon,
                detail = entry.detail?.let { stringResource(it) },
                web = entry is MenuEntry.Web
            )
        }
    }
}

/** Who the menu is for, with a way to change it. */
@Composable
private fun Header(avatarUrl: String?, name: String, onEdit: (() -> Unit)?) {
    Surface(
        Modifier.fillMaxWidth().padding(bottom = 8.dp),
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.primaryContainer,
        contentColor = MaterialTheme.colorScheme.onPrimaryContainer
    ) {
        Row(
            Modifier.padding(20.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Avatar(avatarUrl, 64.dp)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(name, style = MaterialTheme.typography.titleLargeEmphasized, maxLines = 2)
                if (onEdit != null) {
                    Button(onClick = onEdit, shapes = ButtonDefaults.shapes()) {
                        Icon(painterResource(TrombaIcons.Edit), contentDescription = null)
                        Text(stringResource(R.string.account_edit_profile), Modifier.padding(start = 8.dp))
                    }
                }
            }
        }
    }
}

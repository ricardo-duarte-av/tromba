@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package pt.aguiarvieira.tromba.feature.admin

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
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import pt.aguiarvieira.tromba.backend.api.WebPage
import pt.aguiarvieira.tromba.core.data.Session
import pt.aguiarvieira.tromba.core.designsystem.icon.TrombaIcons
import pt.aguiarvieira.tromba.core.model.StaffPermission
import pt.aguiarvieira.tromba.core.model.allows
import pt.aguiarvieira.tromba.core.ui.ManagementList
import pt.aguiarvieira.tromba.core.ui.ManagementScaffold
import pt.aguiarvieira.tromba.core.ui.MenuIcon
import pt.aguiarvieira.tromba.core.ui.MenuRow
import pt.aguiarvieira.tromba.core.ui.MenuShape
import pt.aguiarvieira.tromba.core.ui.RowPosition
import pt.aguiarvieira.tromba.core.ui.SectionHeader
import pt.aguiarvieira.tromba.core.ui.containerTransform

/** The screens of moderation and administration that the app has. */
enum class AdminScreen {
    Reports,
    Accounts,
    Hashtags,
    Federation,
    EmailDomains,
    IpRules,
    TrendingPosts,
    TrendingHashtags,
    TrendingLinks,
    Dashboard,
    Health
}

/**
 * How far signing in again for moderation has got.
 *
 * @property error what went wrong, ready to show.
 */
data class AllowState(val working: Boolean = false, val error: String? = null)

/**
 * Every page of the server's moderation and administration that the reader's role allows, in the same groups. What
 * apps cannot do opens on the website.
 *
 * @param onAllow signs in again with permission to moderate, which the app's first sign-in did not ask for.
 */
@Composable
fun AdminMenuScreen(
    session: Session,
    allow: AllowState,
    onAllow: () -> Unit,
    onOpen: (AdminScreen) -> Unit,
    onOpenWeb: (String) -> Unit,
    onBack: () -> Unit
) {
    val capabilities = session.account.capabilities
    val staff = capabilities.staff
    val native = session.backend.administration != null
    val sections = adminSections().mapNotNull { section ->
        val entries = section.entries.filter { entry ->
            staff.allows(entry.permission) &&
                when (entry) {
                    is AdminEntry.App -> native
                    is AdminEntry.Web -> session.backend.webPage(entry.page) != null
                }
        }
        section.copy(entries = entries).takeIf { entries.isNotEmpty() }
    }
    ManagementScaffold(
        title = stringResource(R.string.admin_title),
        subtitle = session.account.handle.substringAfter('@'),
        onBack = onBack
    ) { padding ->
        ManagementList(padding) {
            if (native && !capabilities.administration) {
                item(key = "allow", contentType = "allow") { AllowCard(allow, onAllow) }
            }
            sections.forEach { section ->
                menu(section, enabled = capabilities.administration) { entry ->
                    when (entry) {
                        is AdminEntry.App -> onOpen(entry.screen)
                        is AdminEntry.Web -> session.backend.webPage(entry.page)?.let(onOpenWeb)
                    }
                }
            }
        }
    }
}

/** Asks the reader to sign in again, because the first sign-in gave the app no say over the server. */
@Composable
private fun AllowCard(allow: AllowState, onAllow: () -> Unit) {
    Surface(
        Modifier.fillMaxWidth().padding(bottom = 8.dp),
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.tertiaryContainer,
        contentColor = MaterialTheme.colorScheme.onTertiaryContainer
    ) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
                MenuIcon(
                    TrombaIcons.Moderation,
                    shape = MenuShape.Cookie,
                    container = MaterialTheme.colorScheme.tertiary,
                    content = MaterialTheme.colorScheme.onTertiary
                )
                Text(stringResource(R.string.admin_allow_title), style = MaterialTheme.typography.titleMediumEmphasized)
            }
            Text(stringResource(R.string.admin_allow_text), style = MaterialTheme.typography.bodyMedium)
            allow.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Button(onClick = onAllow, enabled = !allow.working, shapes = ButtonDefaults.shapes()) {
                    Text(stringResource(R.string.admin_allow))
                }
                if (allow.working) LoadingIndicator()
            }
        }
    }
}

private sealed interface AdminEntry {
    val title: Int
    val icon: Int
    val permission: StaffPermission

    data class App(
        @param:StringRes override val title: Int,
        @param:DrawableRes override val icon: Int,
        override val permission: StaffPermission,
        val screen: AdminScreen
    ) : AdminEntry

    data class Web(
        @param:StringRes override val title: Int,
        @param:DrawableRes override val icon: Int,
        override val permission: StaffPermission,
        val page: WebPage
    ) : AdminEntry
}

private data class AdminSection(@param:StringRes val title: Int, val entries: List<AdminEntry>)

private fun adminSections(): List<AdminSection> {
    fun app(title: Int, icon: Int, permission: StaffPermission, screen: AdminScreen) =
        AdminEntry.App(title, icon, permission, screen)

    fun web(title: Int, icon: Int, permission: StaffPermission, page: WebPage) =
        AdminEntry.Web(title, icon, permission, page)

    val taxonomies = StaffPermission.ManageTaxonomies
    val blocks = StaffPermission.ManageBlocks
    return listOf(
        AdminSection(
            R.string.admin_section_trends,
            listOf(
                app(R.string.admin_trending_posts, TrombaIcons.Trending, taxonomies, AdminScreen.TrendingPosts),
                app(R.string.admin_trending_hashtags, TrombaIcons.Tag, taxonomies, AdminScreen.TrendingHashtags),
                app(R.string.admin_trending_links, TrombaIcons.News, taxonomies, AdminScreen.TrendingLinks),
                web(
                    R.string.admin_follow_recommendations,
                    TrombaIcons.PersonAdd,
                    taxonomies,
                    WebPage.FollowRecommendations
                )
            )
        ),
        AdminSection(
            R.string.admin_section_moderation,
            listOf(
                app(R.string.admin_reports, TrombaIcons.Report, StaffPermission.ManageReports, AdminScreen.Reports),
                web(R.string.admin_appeals, TrombaIcons.Appeal, StaffPermission.ManageAppeals, WebPage.Appeals),
                app(R.string.admin_accounts, TrombaIcons.Groups, StaffPermission.ManageUsers, AdminScreen.Accounts),
                app(R.string.admin_hashtags, TrombaIcons.Tag, taxonomies, AdminScreen.Hashtags),
                web(R.string.admin_invites, TrombaIcons.PersonAdd, StaffPermission.ManageInvites, WebPage.AdminInvites),
                app(
                    R.string.admin_federation,
                    TrombaIcons.Federation,
                    StaffPermission.ManageFederation,
                    AdminScreen.Federation
                ),
                app(R.string.admin_email_domains, TrombaIcons.EmailBlock, blocks, AdminScreen.EmailDomains),
                web(R.string.admin_username_rules, TrombaIcons.UsernameRules, blocks, WebPage.UsernameRules),
                app(R.string.admin_ip_rules, TrombaIcons.IpRules, blocks, AdminScreen.IpRules),
                web(
                    R.string.admin_warning_presets,
                    TrombaIcons.CannedResponses,
                    StaffPermission.ManageSettings,
                    WebPage.WarningPresets
                ),
                web(R.string.admin_audit_log, TrombaIcons.History, StaffPermission.ViewAuditLog, WebPage.AuditLog)
            )
        ),
        AdminSection(
            R.string.admin_section_administration,
            listOf(
                app(
                    R.string.admin_dashboard,
                    TrombaIcons.Dashboard,
                    StaffPermission.ViewDashboard,
                    AdminScreen.Dashboard
                ),
                app(R.string.admin_health, TrombaIcons.Health, StaffPermission.ViewDashboard, AdminScreen.Health),
                web(R.string.admin_settings, TrombaIcons.Tune, StaffPermission.ManageSettings, WebPage.ServerSettings),
                web(R.string.admin_terms, TrombaIcons.Document, StaffPermission.ManageSettings, WebPage.TermsOfService),
                web(R.string.admin_rules, TrombaIcons.Gavel, StaffPermission.ManageRules, WebPage.Rules),
                web(R.string.admin_roles, TrombaIcons.Roles, StaffPermission.ManageRoles, WebPage.Roles),
                web(
                    R.string.admin_announcements,
                    TrombaIcons.Announcement,
                    StaffPermission.ManageAnnouncements,
                    WebPage.Announcements
                ),
                web(
                    R.string.admin_email_subscriptions,
                    TrombaIcons.Direct,
                    StaffPermission.ManageEmailSubscriptions,
                    WebPage.EmailSubscriptions
                ),
                web(
                    R.string.admin_custom_emojis,
                    TrombaIcons.Emoji,
                    StaffPermission.ManageCustomEmojis,
                    WebPage.CustomEmojis
                ),
                web(R.string.admin_webhooks, TrombaIcons.Webhook, StaffPermission.ManageWebhooks, WebPage.Webhooks),
                web(R.string.admin_relays, TrombaIcons.Relay, StaffPermission.ManageFederation, WebPage.Relays)
            )
        ),
        AdminSection(
            R.string.admin_section_devops,
            listOf(
                web(R.string.admin_sidekiq, TrombaIcons.Sidekiq, StaffPermission.ViewDevops, WebPage.Sidekiq),
                web(R.string.admin_pghero, TrombaIcons.Database, StaffPermission.ViewDevops, WebPage.PgHero)
            )
        )
    )
}

/** @param enabled whether the app may do what the server allows, which web pages need not wait for. */
private fun LazyListScope.menu(section: AdminSection, enabled: Boolean, onOpen: (AdminEntry) -> Unit) {
    item(key = "title:${section.title}", contentType = "header") { SectionHeader(stringResource(section.title)) }
    section.entries.forEachIndexed { index, entry ->
        item(key = "entry:${entry.title}", contentType = "entry") {
            val screen = (entry as? AdminEntry.App)?.screen
            MenuRow(
                title = stringResource(entry.title),
                position = RowPosition(index, section.entries.size),
                onClick = { onOpen(entry) },
                modifier = if (screen != null) Modifier.containerTransform("admin:${screen.name}") else Modifier,
                icon = entry.icon,
                web = entry is AdminEntry.Web,
                enabled = enabled || entry is AdminEntry.Web
            )
        }
    }
}

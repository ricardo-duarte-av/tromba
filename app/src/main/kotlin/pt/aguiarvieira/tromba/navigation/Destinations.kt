package pt.aguiarvieira.tromba.navigation

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.Serializable
import pt.aguiarvieira.tromba.R
import pt.aguiarvieira.tromba.core.designsystem.icon.TrombaIcons
import pt.aguiarvieira.tromba.core.model.PostId
import pt.aguiarvieira.tromba.core.model.ProfileId
import pt.aguiarvieira.tromba.core.model.WritingTask
import pt.aguiarvieira.tromba.feature.account.AccountScreen
import pt.aguiarvieira.tromba.feature.admin.AdminScreen

/** Every screen the app can show. Sealed, so saving the back stack needs no reflection and survives R8. */
@Serializable
sealed interface Destination : NavKey {
    @Serializable
    data object Home : Destination

    @Serializable
    data object Explore : Destination

    @Serializable
    data object Notifications : Destination

    @Serializable
    data object Profile : Destination

    @Serializable
    data class Post(val id: PostId) : Destination

    /** Someone's profile. The reader's own is [Profile]. */
    @Serializable
    data class Person(val id: ProfileId) : Destination

    /** @property name without the `#`. */
    @Serializable
    data class Hashtag(val name: String) : Destination

    /** One of the reader's lists. */
    @Serializable
    data class PersonList(val id: String, val title: String) : Destination

    /** Covers the whole window. [sharedKey] belongs to the thumbnail that was tapped. */
    @Serializable
    data class Media(val post: PostId, val index: Int, val sharedKey: String) : Destination

    /** Like [Media], for a picture that belongs to no post, such as an avatar. */
    @Serializable
    data class Picture(val url: String, val description: String, val sharedKey: String) : Destination

    /**
     * @property draft a saved draft to go on with, whatever its task was.
     * @property author the key of the account that writes, or null for the active one.
     */
    @Serializable
    data class Compose(val task: WritingTask = WritingTask.New, val draft: String? = null, val author: String? = null) :
        Destination

    /** @property post null to report the person as a whole. */
    @Serializable
    data class Report(val person: ProfileId, val handle: String, val post: PostId?) : Destination

    @Serializable
    data object Filters : Destination

    /** @property id null to add one. */
    @Serializable
    data class Filter(val id: String?) : Destination

    @Serializable
    data object Settings : Destination

    /** The menu of the reader's account settings. */
    @Serializable
    data object Account : Destination

    /** One of the screens that [Account] leads to. */
    @Serializable
    data class AccountPage(val screen: AccountScreen) : Destination

    /** The menu of moderation and administration, for the server's staff. */
    @Serializable
    data object Admin : Destination

    /** One of the screens that [Admin] leads to. */
    @Serializable
    data class AdminPage(val screen: AdminScreen) : Destination

    @Serializable
    data class AdminReport(val id: String) : Destination

    /** An account as moderators see it. @property id the server's own ID for it. */
    @Serializable
    data class AdminAccount(val id: String) : Destination

    @Serializable
    data object About : Destination

    @Serializable
    data object Licences : Destination

    @Serializable
    data object AddAccount : Destination
}

/** Destinations in the navigation bar or rail, in display order. The first one is where the app starts. */
enum class TopLevelDestination(
    val root: Destination,
    @param:StringRes val label: Int,
    @param:DrawableRes val icon: Int,
    @param:DrawableRes val selectedIcon: Int
) {
    Home(Destination.Home, R.string.destination_home, TrombaIcons.Home, TrombaIcons.HomeFilled),
    Explore(Destination.Explore, R.string.destination_explore, TrombaIcons.Explore, TrombaIcons.ExploreFilled),
    Notifications(
        Destination.Notifications,
        R.string.destination_notifications,
        TrombaIcons.Notifications,
        TrombaIcons.NotificationsFilled
    ),
    Profile(Destination.Profile, R.string.destination_profile, TrombaIcons.Person, TrombaIcons.PersonFilled)
}

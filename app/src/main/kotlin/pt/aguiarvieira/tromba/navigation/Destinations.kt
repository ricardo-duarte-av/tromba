package pt.aguiarvieira.tromba.navigation

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.Serializable
import pt.aguiarvieira.tromba.R
import pt.aguiarvieira.tromba.core.designsystem.icon.TrombaIcons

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
    data class Post(val id: String) : Destination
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

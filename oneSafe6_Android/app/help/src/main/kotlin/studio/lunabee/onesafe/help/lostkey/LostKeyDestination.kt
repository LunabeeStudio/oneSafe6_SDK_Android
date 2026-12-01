package studio.lunabee.onesafe.help.lostkey

import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import studio.lunabee.compose.presenter.hilt.PresentScreen
import studio.lunabee.onesafe.commonui.OSDestination

object LostKeyDestination : OSDestination {
    override val route: String = "lost_key"
}

context(lostKeyNavigation: LostKeyNavigation)
fun NavGraphBuilder.lostKeyScreen() {
    composable(
        route = LostKeyDestination.route,
    ) {
        PresentScreen<LostKeyNavigation, LostKeyPresenter>(lostKeyNavigation)
    }
}

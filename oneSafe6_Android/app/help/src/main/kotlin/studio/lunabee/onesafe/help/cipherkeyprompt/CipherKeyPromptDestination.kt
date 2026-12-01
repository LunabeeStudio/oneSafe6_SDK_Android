package studio.lunabee.onesafe.help.cipherkeyprompt

import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import studio.lunabee.compose.presenter.hilt.PresentScreen
import studio.lunabee.onesafe.commonui.OSDestination

object CipherKeyPromptDestination : OSDestination {
    override val route: String = "cipher_key_prompt"
}

context(cipherKeyPromptNavigation: CipherKeyPromptNavigation)
fun NavGraphBuilder.cipherKeyPromptScreen() {
    composable(
        route = CipherKeyPromptDestination.route,
    ) {
        PresentScreen<CipherKeyPromptNavigation, CipherKeyPromptPresenter>(cipherKeyPromptNavigation)
    }
}

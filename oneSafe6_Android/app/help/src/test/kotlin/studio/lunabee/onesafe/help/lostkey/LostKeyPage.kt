package studio.lunabee.onesafe.help.lostkey

import androidx.compose.ui.test.ComposeUiTest
import studio.lunabee.onesafe.help.cipherkeyprompt.CipherKeyPromptPage
import studio.lunabee.onesafe.test.page.OSScreenPage
import studio.lunabee.onesafe.test.page.assertShown
import studio.lunabee.onesafe.ui.UiConstants

class LostKeyPage(ui: ComposeUiTest) : OSScreenPage(ui, UiConstants.TestTag.Screen.LostKeyScreen) {

    fun back(): CipherKeyPromptPage {
        pressBack()
        return CipherKeyPromptPage(ui).assertShown()
    }
}

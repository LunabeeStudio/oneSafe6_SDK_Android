package studio.lunabee.onesafe.help.lostkeyexplain

import androidx.compose.ui.test.ComposeUiTest
import studio.lunabee.onesafe.help.cipherkeyprompt.CipherKeyPromptPage
import studio.lunabee.onesafe.test.page.OSScreenPage
import studio.lunabee.onesafe.test.page.assertShown
import studio.lunabee.onesafe.ui.UiConstants

class LostKeyExplainPage(ui: ComposeUiTest) : OSScreenPage(ui, UiConstants.TestTag.Screen.LostKeyExplainScreen) {

    fun back(): CipherKeyPromptPage {
        pressBack()
        return CipherKeyPromptPage(ui).assertShown()
    }
}

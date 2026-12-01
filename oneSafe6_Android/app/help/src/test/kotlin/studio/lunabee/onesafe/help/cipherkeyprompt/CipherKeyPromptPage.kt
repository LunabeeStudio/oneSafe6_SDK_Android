package studio.lunabee.onesafe.help.cipherkeyprompt

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.isFocused
import studio.lunabee.onesafe.commonui.OSString
import studio.lunabee.onesafe.help.lostkey.LostKeyPage
import studio.lunabee.onesafe.help.lostkeyexplain.LostKeyExplainPage
import studio.lunabee.onesafe.test.page.OSScreenPage
import studio.lunabee.onesafe.test.page.assertShown
import studio.lunabee.onesafe.ui.UiConstants

class CipherKeyPromptPage(ui: ComposeUiTest) : OSScreenPage(ui, UiConstants.TestTag.Screen.CipherKeyPromptScreen) {

    fun openLostKeyExplainFromIconButton(): LostKeyExplainPage {
        clickContentDescription(OSString.cipherRecover_keyCard_whyButton)
        return LostKeyExplainPage(ui).assertShown()
    }

    fun openLostKeyExplainFromText(): LostKeyExplainPage {
        clickText(OSString.cipherRecover_keyCard_whyButton)
        return LostKeyExplainPage(ui).assertShown()
    }

    fun openLostKey(): LostKeyPage {
        clickText(OSString.cipherRecover_keyCard_lostKeyButton)
        return LostKeyPage(ui).assertShown()
    }

    // The key field takes the focus once laid out, which thickens its border and shifts the card: a touch before that can miss.
    fun awaitReady(): CipherKeyPromptPage {
        (hasTestTag(UiConstants.TestTag.Item.CipherKeyTextField) and isFocused()).awaitAtLeastOne()
        ui.waitForIdle()
        return this
    }
}

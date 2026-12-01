package studio.lunabee.onesafe.help

import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import org.junit.Rule
import studio.lunabee.onesafe.help.cipherkeyprompt.CipherKeyPromptPage
import studio.lunabee.onesafe.test.InitialTestState
import javax.inject.Inject
import kotlin.test.Test

@HiltAndroidTest
class CipherKeyPromptNavigationTest @Inject constructor() : OSHelpActivityTest() {

    @get:Rule override val hiltRule: HiltAndroidRule = HiltAndroidRule(this)
    override val initialTestState: InitialTestState = InitialTestState.Home()

    @Test
    fun navigate_to_lostKeyExplain_from_icon_button_test() {
        invoke {
            CipherKeyPromptPage(this).awaitReady().openLostKeyExplainFromIconButton().back()
        }
    }

    @Test
    fun navigate_out_and_back_twice_test() {
        invoke {
            CipherKeyPromptPage(this)
                .awaitReady()
                .openLostKeyExplainFromText()
                .back()
                .openLostKey()
                .back()
        }
    }
}

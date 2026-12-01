package studio.lunabee.onesafe.help

import androidx.compose.ui.test.AndroidComposeUiTest
import studio.lunabee.onesafe.help.main.HelpActivity
import studio.lunabee.onesafe.test.OSActivityUnitTest
import kotlin.coroutines.CoroutineContext
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

/**
 * Run test inside [HelpActivity] under Robolectric. Nothing is mocked but the database setup check of the cipher key prompt
 * (see HelpTestModule): the database is impacted here (this is like someone is using the app).
 */
abstract class OSHelpActivityTest : OSActivityUnitTest<HelpActivity>() {

    /**
     * Wrapper to run your test inside [HelpActivity]. No initial navigation is made.
     * Example:
     * ```
     * invoke {
     *     CipherKeyPromptPage(this).openLostKey()
     * }
     * ```
     */
    operator fun invoke(
        effectContext: CoroutineContext = EmptyCoroutineContext,
        testTimeout: Duration = 60.seconds,
        block: AndroidComposeUiTest<HelpActivity>.() -> Unit,
    ) {
        runActivityTest(HelpActivity::class.java, effectContext, testTimeout, block)
    }
}

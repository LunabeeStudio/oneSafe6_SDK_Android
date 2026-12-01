/*
 * Copyright (c) 2026-2026 Lunabee Studio
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *   http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 *
 * Created by Lunabee Studio / Date - 11/10/2026 - for the oneSafe6 SDK.
 * Last modified 11/10/26, 10:00 AM
 */

package studio.lunabee.onesafe.test

import android.app.Application
import android.content.Intent
import android.hardware.biometrics.BiometricManager
import androidx.compose.ui.test.AndroidComposeUiTest
import androidx.compose.ui.test.AndroidComposeUiTestEnvironment
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.runAndroidComposeUiTest
import androidx.emoji2.bundled.BundledEmojiCompatConfig
import androidx.emoji2.text.EmojiCompat
import androidx.fragment.app.FragmentActivity
import androidx.test.core.app.ActivityScenario
import androidx.core.content.FileProvider
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.After
import org.junit.Before
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadow.api.Shadow
import org.robolectric.shadows.ShadowBiometricManager
import studio.lunabee.onesafe.test.page.awaitUntil
import org.robolectric.annotation.Config
import kotlin.coroutines.CoroutineContext
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

/**
 * Base class to wrap a whole activity test under Robolectric. No device, no IME: see [OSActivityTest] for the instrumented twin.
 * On failure, the compose tree is printed to the test stdout (JUnit XML).
 */
@OptIn(ExperimentalTestApi::class)
@Config(qualifiers = OSTestQualifiers.Default)
abstract class OSActivityUnitTest<A : FragmentActivity> : OSHiltUnitTest() {

    /**
     * Activity to be used in the whole class. It will lead to crash if not initialized.
     */
    lateinit var activity: A

    @Before
    fun initPlatform() {
        // Direct executor: metadata is loaded before the first composition, without any wait.
        EmojiCompat.init(BundledEmojiCompatConfig(targetContext, Runnable::run))
        FakeAndroidKeyStoreProvider.install()
        // Like the CI emulator: no enrolled biometric
        Shadow.extract<ShadowBiometricManager>(targetContext.getSystemService(BiometricManager::class.java)).setCanAuthenticate(false)
    }

    @After
    fun releasePlatform() {
        FakeAndroidKeyStoreProvider.uninstall()
        clearFileProviderRoots()
    }

    /**
     * Launch [activityClass] and run [block] inside it. The compose tree is printed to stdout if [block] throws.
     */
    protected fun runActivityTest(
        activityClass: Class<A>,
        effectContext: CoroutineContext = EmptyCoroutineContext,
        testTimeout: Duration = 60.seconds,
        block: AndroidComposeUiTest<A>.() -> Unit,
    ) {
        runAndroidComposeUiTest(
            activityClass = activityClass,
            effectContext = effectContext,
            testTimeout = testTimeout,
        ) {
            this@OSActivityUnitTest.activity = checkNotNull(activity) { "No activity resumed once the test environment started" }
            runPrintingComposeTreeOnFailure(block)
        }
    }

    /**
     * Launch the activity targeted by [intent] and run [block] inside it.
     */
    protected fun runActivityTest(
        intent: Intent,
        effectContext: CoroutineContext = EmptyCoroutineContext,
        block: AndroidComposeUiTest<A>.() -> Unit,
    ) {
        AndroidComposeUiTestEnvironment(effectContext) { activity }.runTest {
            val scenario = ActivityScenario.launch<A>(intent)
            scenario.onActivity { this@OSActivityUnitTest.activity = it }
            try {
                runPrintingComposeTreeOnFailure(block)
            } finally {
                scenario.close()
            }
        }
    }

    /**
     * Pump the UI until [condition] holds. For state that no screen shows, so a page has nothing to observe.
     */
    protected fun ComposeUiTest.awaitCondition(description: String, condition: () -> Boolean) {
        awaitUntil(description, condition)
    }

    /**
     * A singleTask activity only gets an intent through onNewIntent: Robolectric does not route startActivity there, so the intent
     * started from [activity] is delivered by hand.
     */
    protected fun ComposeUiTest.deliverNextStartedIntent() {
        val startedIntent = checkNotNull(shadowOf(activity).nextStartedActivity)
        runOnUiThread { InstrumentationRegistry.getInstrumentation().callActivityOnNewIntent(activity, startedIntent) }
    }

    /**
     * FileProvider keeps the roots of its first use for the whole JVM, while each test has its own cache directory.
     */
    private fun clearFileProviderRoots() {
        val cache = FileProvider::class.java.getDeclaredField("sCache").apply { isAccessible = true }
        (cache.get(null) as MutableMap<*, *>).clear()
    }

    protected fun grantPermissions(vararg permissions: String) {
        shadowOf(targetContext.applicationContext as Application).grantPermissions(*permissions)
    }
}

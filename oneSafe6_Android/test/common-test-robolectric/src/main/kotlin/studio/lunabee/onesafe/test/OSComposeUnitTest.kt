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
 * Created by Lunabee Studio / Date - 11/11/2026 - for the oneSafe6 SDK.
 * Last modified 11/11/26, 10:00 AM
 */

package studio.lunabee.onesafe.test

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.AndroidComposeUiTest
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.runAndroidComposeUiTest
import org.junit.Rule
import org.junit.rules.TestWatcher
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.util.ReflectionHelpers

/**
 * Base class of compose component tests under Robolectric, for modules without Hilt. On failure, the compose tree is printed to the
 * test stdout (JUnit XML).
 */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = OSTestQualifiers.Default)
abstract class OSComposeUnitTest : OSTestResources {
    @get:Rule
    val addActivityToRobolectricRule: TestWatcher = InjectComponentActivityRule()

    /**
     * @see [DrainMainLooperRule]
     */
    @get:Rule
    val drainMainLooperRule: TestWatcher = DrainMainLooperRule()

    protected fun runComposeTest(block: ComposeUiTest.() -> Unit) {
        runActivityComposeTest(ComponentActivity::class.java, block)
    }

    /**
     * [runComposeTest] hosted by another activity than a [ComponentActivity], one the test needs to find from the composition.
     */
    protected fun <A : ComponentActivity> runActivityComposeTest(activityClass: Class<A>, block: AndroidComposeUiTest<A>.() -> Unit) {
        runAndroidComposeUiTest(activityClass) {
            enterTouchMode()
            runPrintingComposeTreeOnFailure(block)
        }
    }

    /**
     * The injected touches never go through the view root, which is what puts a window in touch mode on a device. Out of touch mode, the
     * window gives the focus back to its first focusable view whenever it is cleared, which a clear focus request must not do.
     */
    private fun AndroidComposeUiTest<*>.enterTouchMode() {
        runOnUiThread {
            val viewRoot: Any = checkNotNull(activity).window.decorView.parent
            ReflectionHelpers.callInstanceMethod<Any>(
                viewRoot,
                "ensureTouchMode",
                ReflectionHelpers.ClassParameter.from(Boolean::class.javaPrimitiveType, true),
            )
        }
    }
}

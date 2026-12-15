/*
 * Copyright (c) 2024-2024 Lunabee Studio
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
 * Created by Lunabee Studio / Date - 6/14/2024 - for the oneSafe6 SDK.
 * Last modified 5/30/24, 5:11 PM
 */

package studio.lunabee.onesafe.test

import dagger.hilt.android.testing.HiltTestApplication
import org.junit.Rule
import org.junit.rules.TestWatcher
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(
    application = HiltTestApplication::class,
)
abstract class OSHiltUnitTest : OSHiltTest(), OSTestResources {
    /**
     * @see [InjectComponentActivityRule]
     */
    @get:Rule(order = 1)
    val addActivityToRobolectricRule: TestWatcher = InjectComponentActivityRule()

    /**
     * @see [DrainMainLooperRule]
     */
    @get:Rule(order = 2)
    val drainMainLooperRule: TestWatcher = DrainMainLooperRule()

    /**
     * @see [FakeAndroidKeyStoreRule]
     */
    @get:Rule(order = 3)
    val fakeAndroidKeyStoreRule: TestWatcher = FakeAndroidKeyStoreRule()
}

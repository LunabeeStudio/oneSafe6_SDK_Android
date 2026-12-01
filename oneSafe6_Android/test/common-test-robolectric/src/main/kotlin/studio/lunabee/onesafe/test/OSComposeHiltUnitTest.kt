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

import dagger.hilt.android.testing.HiltTestApplication
import org.robolectric.annotation.Config

/**
 * [OSComposeUnitTest] for a screen that needs injected collaborators but no signed-in safe: the concrete test declares its own
 * `HiltAndroidRule` (order 0) and calls `inject()`.
 */
@Config(application = HiltTestApplication::class)
abstract class OSComposeHiltUnitTest : OSComposeUnitTest()

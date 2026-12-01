/*
 * Copyright (c) 2026 Lunabee Studio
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
 * Created by Lunabee Studio / Date - 9/1/2026 - for the oneSafe6 SDK.
 * Last modified 9/1/26, 9:00 AM
 */

package studio.lunabee.onesafe.test

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.isRoot
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeSource

/**
 * Block until at least one compose root is registered in the test registry.
 *
 * [ComposeUiTest.setContent] waits for the host activity to attach its compose root, but that wait is capped at 2s
 * (`ComposeRootRegistry.waitForComposeRoots`) and gives up silently. On a loaded CI agent the activity can take longer, and
 * the first matcher then runs against an empty registry: `fetchSemanticsNodes(atLeastOneRootRequired = true)` throws
 * `IllegalStateException: No compose hierarchies found in the app`, which `waitUntil` does not retry, so the test fails hard
 * instead of waiting.
 *
 * Probing with `atLeastOneRootRequired = false` returns an empty list instead of throwing, and each probe itself waits up to
 * 500ms for a root, so the loop polls without busy-spinning.
 *
 * Call it right after `setContent` and before the first matcher.
 */
@OptIn(ExperimentalTestApi::class)
fun ComposeUiTest.waitForComposeRoot(timeout: Duration = 30.seconds) {
    val startMark = TimeSource.Monotonic.markNow()
    while (onAllNodes(isRoot()).fetchSemanticsNodes(atLeastOneRootRequired = false).isEmpty()) {
        check(startMark.elapsedNow() < timeout) { "No compose hierarchy attached after $timeout" }
    }
}

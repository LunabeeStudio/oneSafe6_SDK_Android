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
 */

package studio.lunabee.onesafe.test

import org.junit.rules.TestWatcher
import org.junit.runner.Description
import org.robolectric.shadows.ShadowLooper

/**
 * Runs what is still queued on the main looper once the test is over, before Robolectric clears the queue for the next test.
 *
 * `AndroidUiDispatcher.Main` (paging-compose's `LazyPagingItems` dispatcher) is one instance per test JVM. It posts a single handler
 * message, then queues every later task behind it until that message runs. A test that ends right after such a post (a paged list
 * cancelled when its activity is destroyed) leaves the message to be dropped by Robolectric: the dispatcher then never runs again, and
 * every later paged list of that JVM stays on its loading placeholders.
 */
class DrainMainLooperRule : TestWatcher() {
    override fun finished(description: Description) {
        ShadowLooper.idleMainLooper()
    }
}

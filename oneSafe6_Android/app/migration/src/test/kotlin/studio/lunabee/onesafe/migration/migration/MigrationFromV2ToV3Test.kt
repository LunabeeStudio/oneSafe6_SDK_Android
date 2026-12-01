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

package studio.lunabee.onesafe.migration.migration

import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import dagger.hilt.android.testing.HiltAndroidTest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestResult
import kotlinx.coroutines.test.runTest
import studio.lunabee.onesafe.migration.harness.MigrationStepTest
import javax.inject.Inject
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

@HiltAndroidTest
class MigrationFromV2ToV3Test : MigrationStepTest() {
    @Inject lateinit var step: MigrationFromV2ToV3

    private val bubblesActivationKey = booleanPreferencesKey("ebb8bf03-8323-4190-8256-2023b11aab77")
    private val otherKey = booleanPreferencesKey("other-preference")

    @Test
    fun removes_bubbles_activation_preference_test(): TestResult = runTest {
        val data = seedSafe(version = step.startVersion)
        preferencesDataStore.edit {
            it[bubblesActivationKey] = false
            it[otherKey] = true
        }

        runStep(step, data)

        val preferences = preferencesDataStore.data.first()
        assertNull(preferences[bubblesActivationKey])
        assertEquals(true, preferences[otherKey])
    }
}

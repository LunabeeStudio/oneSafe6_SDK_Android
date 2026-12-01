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

import dagger.hilt.android.testing.HiltAndroidTest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestResult
import kotlinx.coroutines.test.runTest
import studio.lunabee.onesafe.domain.model.safeitem.ItemOrder
import studio.lunabee.onesafe.migration.harness.MigrationStepTest
import studio.lunabee.onesafe.test.firstSafeId
import javax.inject.Inject
import kotlin.test.Test
import kotlin.test.assertEquals

@HiltAndroidTest
class MigrationFromV7ToV8Test : MigrationStepTest() {
    @Inject lateinit var step: MigrationFromV7ToV8

    @Test
    fun sets_position_ordering_test(): TestResult = runTest {
        val data = seedSafe(version = step.startVersion)
        itemSettingsRepository.setItemOrdering(firstSafeId, ItemOrder.Alphabetic)

        runStep(step, data)

        assertEquals(ItemOrder.Position, itemSettingsRepository.itemOrdering(firstSafeId).first())
    }
}

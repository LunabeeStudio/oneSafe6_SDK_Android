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
import studio.lunabee.onesafe.domain.repository.SupportOSRepository
import studio.lunabee.onesafe.domain.usecase.support.ShouldAskForSupportUseCase
import studio.lunabee.onesafe.migration.harness.MigrationStepTest
import javax.inject.Inject
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

@HiltAndroidTest
class MigrationFromV8ToV9Test : MigrationStepTest() {
    @Inject lateinit var step: MigrationFromV8ToV9

    @Inject lateinit var supportOSRepository: SupportOSRepository

    @Test
    fun stores_visible_since_when_support_is_already_visible_test(): TestResult = runTest {
        val data = seedSafe(version = step.startVersion)
        supportOSRepository.setAppVisit(ShouldAskForSupportUseCase.CountToAskForSupport)
        assertNull(supportOSRepository.visibleSince.first())

        runStep(step, data)

        assertEquals(testKotlinClock.now(), supportOSRepository.visibleSince.first())
    }

    @Test
    fun keeps_visible_since_empty_when_support_is_not_visible_test(): TestResult = runTest {
        val data = seedSafe(version = step.startVersion)
        supportOSRepository.setAppVisit(ShouldAskForSupportUseCase.CountToAskForSupport - 1)

        runStep(step, data)

        assertNull(supportOSRepository.visibleSince.first())
    }
}

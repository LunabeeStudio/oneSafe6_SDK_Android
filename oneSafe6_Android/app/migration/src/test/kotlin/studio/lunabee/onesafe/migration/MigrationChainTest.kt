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

package studio.lunabee.onesafe.migration

import dagger.hilt.android.testing.HiltAndroidTest
import kotlinx.coroutines.test.TestResult
import kotlinx.coroutines.test.runTest
import studio.lunabee.onesafe.domain.usecase.item.CreateItemUseCase
import studio.lunabee.onesafe.migration.harness.LegacyV0Seeder
import studio.lunabee.onesafe.migration.harness.MigrationStepTest
import studio.lunabee.onesafe.test.test
import javax.inject.Inject
import kotlin.test.Test
import kotlin.test.assertNull

@HiltAndroidTest
class MigrationChainTest : MigrationStepTest() {
    @Inject lateinit var legacyV0Seeder: LegacyV0Seeder

    @Inject lateinit var createItemUseCase: CreateItemUseCase

    @Test
    fun login_from_v0_runs_every_migration_test(): TestResult = runTest {
        legacyV0Seeder.seed(seedSafe(version = 0) { listOf("first item", "second item").forEach { createItemUseCase.test(name = it) } })

        assertLoginMigratesToLastVersion()

        assertNull(legacyV0Seeder.storedUsername())
    }

    @Test
    fun login_from_every_version_test(): TestResult = runTest {
        (1 until MigrationConstant.LastVersion).forEach { version ->
            signOut()
            seedSafe(version = version) { createItemUseCase.test(name = "item") }

            assertLoginMigratesToLastVersion("From v$version:")
        }
    }
}

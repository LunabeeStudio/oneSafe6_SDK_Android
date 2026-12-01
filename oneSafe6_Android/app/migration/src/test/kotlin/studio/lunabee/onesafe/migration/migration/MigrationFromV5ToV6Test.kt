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
import dagger.hilt.android.testing.BindValue
import dagger.hilt.android.testing.HiltAndroidTest
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestResult
import kotlinx.coroutines.test.runTest
import studio.lunabee.onesafe.importexport.repository.AutoBackupSettingsRepository
import studio.lunabee.onesafe.importexport.worker.AutoBackupWorkersHelper
import studio.lunabee.onesafe.migration.harness.MigrationStepTest
import studio.lunabee.onesafe.test.firstSafeId
import javax.inject.Inject
import kotlin.test.Test
import kotlin.test.assertNull

@HiltAndroidTest
class MigrationFromV5ToV6Test : MigrationStepTest() {
    @Inject lateinit var step: MigrationFromV5ToV6

    @Inject lateinit var autoBackupSettingsRepository: AutoBackupSettingsRepository

    @BindValue
    val autoBackupWorkersHelper: AutoBackupWorkersHelper = mockk(relaxed = true)

    private val driveAuthorizedKey = booleanPreferencesKey("1d361eb7-a13f-49d1-9f9b-a37520c12361")

    @Test
    fun removes_drive_authorization_and_starts_worker_when_auto_backup_enabled_test(): TestResult = runTest {
        val data = seedSafe(version = step.startVersion)
        preferencesDataStore.edit { it[driveAuthorizedKey] = true }
        autoBackupSettingsRepository.toggleAutoBackupSettings(firstSafeId)

        runStep(step, data)

        assertNull(preferencesDataStore.data.first()[driveAuthorizedKey])
        coVerify(exactly = 1) { autoBackupWorkersHelper.start(false, firstSafeId) }
    }

    @Test
    fun removes_drive_authorization_without_worker_when_auto_backup_disabled_test(): TestResult = runTest {
        val data = seedSafe(version = step.startVersion)
        preferencesDataStore.edit { it[driveAuthorizedKey] = true }

        runStep(step, data)

        assertNull(preferencesDataStore.data.first()[driveAuthorizedKey])
        coVerify(exactly = 0) { autoBackupWorkersHelper.start(any(), any()) }
    }
}

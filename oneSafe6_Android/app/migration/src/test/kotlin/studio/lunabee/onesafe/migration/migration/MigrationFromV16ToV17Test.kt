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

import android.content.Context
import androidx.datastore.dataStoreFile
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.android.testing.HiltAndroidTest
import kotlinx.coroutines.test.TestResult
import kotlinx.coroutines.test.runTest
import studio.lunabee.onesafe.migration.harness.MigrationStepTest
import javax.inject.Inject
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@HiltAndroidTest
class MigrationFromV16ToV17Test : MigrationStepTest() {
    @Inject lateinit var step: MigrationFromV16ToV17

    @Inject @ApplicationContext lateinit var context: Context

    @Test
    fun deletes_legacy_recent_search_datastore_test(): TestResult = runTest {
        val data = seedSafe(version = step.startVersion)
        val legacyFile = context.dataStoreFile("201c4654-39bd-400e-a3ef-3408e0729273")
        val otherFile = context.dataStoreFile("other-datastore")
        listOf(legacyFile, otherFile).forEach {
            it.parentFile?.mkdirs()
            it.writeText("legacy")
        }

        runStep(step, data)

        assertFalse(legacyFile.exists())
        assertTrue(otherFile.exists())
    }
}

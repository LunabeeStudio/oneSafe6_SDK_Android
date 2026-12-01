/*
 * Copyright (c) 2023 Lunabee Studio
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
 * Created by Lunabee Studio / Date - 10/13/2023 - for the oneSafe6 SDK.
 * Last modified 10/13/23, 12:10 PM
 */

package studio.lunabee.onesafe.migration

import androidx.test.platform.app.InstrumentationRegistry
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import kotlinx.coroutines.flow.last
import kotlinx.coroutines.test.TestResult
import kotlinx.coroutines.test.runTest
import org.junit.Before
import org.junit.Rule
import studio.lunabee.onesafe.importexport.model.LocalBackup
import studio.lunabee.onesafe.importexport.usecase.GetAllLocalBackupsUseCase
import studio.lunabee.onesafe.importexport.usecase.LocalAutoBackupUseCase
import studio.lunabee.onesafe.migration.migration.MigrationFromV4ToV5
import studio.lunabee.onesafe.test.InitialTestState
import studio.lunabee.onesafe.test.OSHiltUnitTest
import studio.lunabee.onesafe.files.asPath
import studio.lunabee.onesafe.test.firstSafeId
import java.io.File
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant
import kotlin.time.toJavaInstant
import javax.inject.Inject
import kotlin.test.Test
import kotlin.test.assertContentEquals

@HiltAndroidTest
class MigrationFromV4ToV5Test : OSHiltUnitTest() {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val backupsDir: File
        get() = File(context.filesDir, "backups").also { it.mkdirs() }

    @get:Rule override val hiltRule: HiltAndroidRule = HiltAndroidRule(this)
    override val initialTestState: InitialTestState = InitialTestState.Home()

    @Inject lateinit var migrationFromV4ToV5: MigrationFromV4ToV5

    @Inject lateinit var getAllLocalBackupsUseCase: GetAllLocalBackupsUseCase

    @Inject lateinit var autoBackupUseCase: LocalAutoBackupUseCase

    @Before
    fun setUp() {
        backupsDir.listFiles()?.forEach { it.delete() }
    }

    private fun backupFile(name: String): File = File(backupsDir, name).also { it.createNewFile() }

    @Test
    fun migrate_backups_test(): TestResult = runTest {
        val expected = listOf(
            LocalBackup(Instant.fromEpochMilliseconds(0) + 2.seconds, backupFile("oneSafe-19700101-000002.os6lsb").asPath(), firstSafeId),
            LocalBackup(Instant.fromEpochMilliseconds(0) + 1.seconds, backupFile("oneSafe-19700101-000001.os6lsb").asPath(), firstSafeId),
            LocalBackup(Instant.fromEpochMilliseconds(0), backupFile("oneSafe-19700101-000000.os6lsb").asPath(), firstSafeId),
        )

        assertContentEquals(emptyList(), getAllLocalBackupsUseCase(firstSafeId))
        migrationFromV4ToV5.migrate(AppMigrationsTestUtils.safeData0(4))
        val actual = getAllLocalBackupsUseCase(firstSafeId)
        assertContentEquals(expected, actual)
    }

    @Test
    fun migrate_backups_above_limit_test(): TestResult = runTest {
        testClock.setInstant((Instant.fromEpochMilliseconds(0) + 3.seconds).toJavaInstant())
        autoBackupUseCase(firstSafeId).last()
        testClock.setInstant((Instant.fromEpochMilliseconds(0) + 6.seconds).toJavaInstant())
        autoBackupUseCase(firstSafeId).last()

        val oldBackups = listOf(
            LocalBackup(Instant.fromEpochMilliseconds(0) + 5.seconds, backupFile("oneSafe-19700101-000005.os6lsb").asPath(), firstSafeId),
            LocalBackup(Instant.fromEpochMilliseconds(0) + 4.seconds, backupFile("oneSafe-19700101-000004.os6lsb").asPath(), firstSafeId),
            LocalBackup(Instant.fromEpochMilliseconds(0) + 2.seconds, backupFile("oneSafe-19700101-000002.os6lsb").asPath(), firstSafeId),
            LocalBackup(Instant.fromEpochMilliseconds(0) + 1.seconds, backupFile("oneSafe-19700101-000001.os6lsb").asPath(), firstSafeId),
            LocalBackup(Instant.fromEpochMilliseconds(0), backupFile("oneSafe-19700101-000000.os6lsb").asPath(), firstSafeId),
        )

        val expected = (getAllLocalBackupsUseCase(firstSafeId) + oldBackups).sortedDescending().take(5)
        migrationFromV4ToV5.migrate(AppMigrationsTestUtils.safeData0(4))
        val actual = getAllLocalBackupsUseCase(firstSafeId)
        assertContentEquals(expected, actual)
    }
}

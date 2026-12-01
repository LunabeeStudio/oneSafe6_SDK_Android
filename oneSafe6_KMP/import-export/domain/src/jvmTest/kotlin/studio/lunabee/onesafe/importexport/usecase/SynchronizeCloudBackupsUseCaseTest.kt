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
 */

package studio.lunabee.onesafe.importexport.usecase

import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.confirmVerified
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.last
import kotlinx.coroutines.test.TestResult
import kotlinx.coroutines.test.runTest
import kotlinx.io.files.Path
import studio.lunabee.core.model.LBFlowResult
import studio.lunabee.onesafe.domain.model.safe.SafeId
import studio.lunabee.onesafe.importexport.model.CloudBackup
import studio.lunabee.onesafe.importexport.model.LocalBackup
import studio.lunabee.onesafe.importexport.repository.AutoBackupSettingsRepository
import studio.lunabee.onesafe.importexport.repository.CloudBackupRepository
import studio.lunabee.onesafe.test.firstSafeId
import studio.lunabee.onesafe.test.testUUIDs
import kotlin.test.Test
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Instant

class SynchronizeCloudBackupsUseCaseTest {
    private val keepBackupsNumber: Int = 5

    private val remoteMap = mutableMapOf<String, CloudBackup>()
    private val localMap = mutableMapOf<String, Pair<LocalBackup, Boolean>>() // boolean -> true if exist in remote
    private val nowInstant: Instant = Instant.fromEpochMilliseconds(0)

    private val cloudBackupRepository: CloudBackupRepository = mockk {
        coEvery { getBackups(firstSafeId) } answers { remoteMap.values.toList() }

        every { refreshBackupList(firstSafeId) } answers {
            flow {
                localMap += remoteMap.values.map {
                    it.id to (LocalBackup(it.date, Path(it.name), SafeId(testUUIDs[0])) to true)
                }
                emit(LBFlowResult.Success(remoteMap.values.toList()))
            }
        }

        every { uploadBackup(backups = any()) } answers {
            flow {
                val backups = firstArg<List<LocalBackup>>()
                val cloudBackups = backups.map { CloudBackup(it.id, it.file.name, it.date, SafeId(testUUIDs[0])) }
                remoteMap += cloudBackups.associateBy { it.remoteId }
                emit(LBFlowResult.Success(cloudBackups))
            }
        }

        every { deleteBackup(backups = any()) } answers {
            flow {
                firstArg<List<CloudBackup>>().forEach {
                    remoteMap.remove(it.remoteId)
                }
                emit(LBFlowResult.Success(Unit))
            }
        }
    }
    private val getAllLocalBackupsUseCase: GetAllLocalBackupsUseCase = mockk {
        coEvery { this@mockk.invoke(firstSafeId, excludeRemote = true) } answers {
            localMap.values
                .filter { !it.second }
                .map { it.first }
        }
        coEvery { this@mockk.invoke(firstSafeId, excludeRemote = false) } answers { localMap.values.toList().map { it.first } }
    }

    private val settings: AutoBackupSettingsRepository = mockk {
        coEvery { keepLocalBackupEnabled(firstSafeId) } returns flowOf(true)
        coEvery { autoBackupMaxNumber(firstSafeId) } returns keepBackupsNumber
    }

    private val deleteOldCloudBackupsUseCase = DeleteOldCloudBackupsUseCase(cloudBackupRepository, settings)

    private val useCase = SynchronizeCloudBackupsUseCase(
        cloudBackupRepository,
        getAllLocalBackupsUseCase,
        deleteOldCloudBackupsUseCase,
        settings,
    )

    @Test
    fun no_op_test(): TestResult = runTest {
        useCase.invoke(firstSafeId).last()

        coVerify(exactly = 1) { cloudBackupRepository.refreshBackupList(firstSafeId) }
        coVerify(exactly = 1) { cloudBackupRepository.getBackups(firstSafeId) }
        coVerify(exactly = 1) { cloudBackupRepository.uploadBackup(backups = emptyList()) }
        coVerify(exactly = 1) { cloudBackupRepository.deleteBackup(backups = emptyList()) }

        confirmVerified(cloudBackupRepository)
    }

    @Test
    fun backup_to_upload_test(): TestResult = runTest {
        localMap += "to_upload_1" to (LocalBackup(nowInstant, Path("to_upload_1"), SafeId(testUUIDs[0])) to false)
        localMap += "to_upload_2" to (LocalBackup(nowInstant + 1.milliseconds, Path("to_upload_2"), SafeId(testUUIDs[0])) to false)

        useCase.invoke(firstSafeId).last()

        coVerify(exactly = 1) { cloudBackupRepository.refreshBackupList(firstSafeId) }
        coVerify(exactly = 1) { cloudBackupRepository.getBackups(firstSafeId) }
        coVerify(exactly = 1) {
            cloudBackupRepository.uploadBackup(
                backups = localMap.values.map { it.first }.sortedDescending(),
            )
        }
        coVerify(exactly = 1) { cloudBackupRepository.deleteBackup(backups = emptyList()) }

        confirmVerified(cloudBackupRepository)
    }

    @Test
    fun backup_to_upload_over_limit_test(): TestResult = runTest {
        repeat(keepBackupsNumber + 3) {
            val id = "to_upload_$it"
            localMap += id to (LocalBackup(nowInstant, Path(id), SafeId(testUUIDs[0])) to false)
        }

        useCase.invoke(firstSafeId).last()

        coVerify(exactly = 1) { cloudBackupRepository.refreshBackupList(firstSafeId) }
        coVerify(exactly = 1) { cloudBackupRepository.getBackups(firstSafeId) }
        coVerify(exactly = 1) {
            cloudBackupRepository.uploadBackup(
                backups = localMap.values
                    .map { it.first }
                    .sortedDescending()
                    .take(keepBackupsNumber),
            )
        }
        coVerify(exactly = 1) { cloudBackupRepository.deleteBackup(backups = emptyList()) }

        confirmVerified(cloudBackupRepository)
    }

    @Test
    fun backup_to_delete_test(): TestResult = runTest {
        val cloudBackups = List(keepBackupsNumber + 3) {
            val id = "to_delete_$it"
            CloudBackup(
                remoteId = id,
                name = id,
                date = nowInstant + it.milliseconds,
                safeId = firstSafeId,
            )
        }

        remoteMap += cloudBackups.map { it.id to it }

        useCase.invoke(firstSafeId).last()

        coVerify(exactly = 1) { cloudBackupRepository.refreshBackupList(firstSafeId) }
        coVerify(exactly = 1) { cloudBackupRepository.uploadBackup(backups = emptyList()) }
        coVerify(exactly = 1) { cloudBackupRepository.getBackups(firstSafeId) }
        coVerify(exactly = 1) {
            cloudBackupRepository.deleteBackup(
                backups = cloudBackups.sortedDescending().drop(keepBackupsNumber),
            )
        }

        confirmVerified(cloudBackupRepository)
    }

    @Test
    fun backup_to_delete_after_upload_test(): TestResult = runTest {
        val now = nowInstant
        val expectDelete = CloudBackup("to_delete", "to_delete", now, SafeId(testUUIDs[0]))
        val expectUpload = buildList {
            this += LocalBackup(now + 11.milliseconds, Path("to_upload_0"), SafeId(testUUIDs[0]))
            this += LocalBackup(now + 8.milliseconds, Path("to_upload_1"), SafeId(testUUIDs[0]))
            this += LocalBackup(now + 7.milliseconds, Path("to_upload_2"), SafeId(testUUIDs[0]))
        }

        remoteMap += "keep_0" to CloudBackup("keep_0", "keep_0", now + 10.milliseconds, SafeId(testUUIDs[0]))
        remoteMap += "keep_1" to CloudBackup("keep_1", "keep_0", now + 9.milliseconds, SafeId(testUUIDs[0]))
        remoteMap += "to_delete" to expectDelete

        expectUpload.forEach { localBackup ->
            localMap += localBackup.file.name to (localBackup to false)
        }
        localMap += "not_to_upload" to (LocalBackup(now + 6.milliseconds, Path("not_to_upload"), SafeId(testUUIDs[0])) to false)

        useCase.invoke(firstSafeId).last()

        coVerify(exactly = 1) { cloudBackupRepository.refreshBackupList(firstSafeId) }
        coVerify(exactly = 1) { cloudBackupRepository.getBackups(firstSafeId) }
        coVerify(exactly = 1) { cloudBackupRepository.uploadBackup(backups = expectUpload) }
        coVerify(exactly = 1) { cloudBackupRepository.deleteBackup(backups = listOf(expectDelete)) }

        confirmVerified(cloudBackupRepository)
    }

    @Test
    fun delete_local_backup_on_success_test(): TestResult = runTest {
        coEvery { settings.keepLocalBackupEnabled(firstSafeId) } returns flowOf(false)

        useCase.invoke(firstSafeId).last()

        coVerify(exactly = 1) { cloudBackupRepository.refreshBackupList(firstSafeId) }
        coVerify(exactly = 1) { cloudBackupRepository.getBackups(firstSafeId) }
        coVerify(exactly = 1) { cloudBackupRepository.uploadBackup(backups = emptyList()) }
        coVerify(exactly = 1) { cloudBackupRepository.deleteBackup(backups = emptyList()) }

        confirmVerified(cloudBackupRepository)
    }

    @Test
    fun do_not_delete_local_backup_on_failure_test(): TestResult = runTest {
        coEvery { settings.keepLocalBackupEnabled(firstSafeId) } returns flowOf(false)
        every { cloudBackupRepository.uploadBackup(backups = any()) } returns flowOf(LBFlowResult.Failure())

        useCase.invoke(firstSafeId).last()

        coVerify(exactly = 1) { cloudBackupRepository.refreshBackupList(firstSafeId) }
        coVerify(exactly = 1) { cloudBackupRepository.uploadBackup(backups = emptyList()) }

        confirmVerified(cloudBackupRepository)
    }
}

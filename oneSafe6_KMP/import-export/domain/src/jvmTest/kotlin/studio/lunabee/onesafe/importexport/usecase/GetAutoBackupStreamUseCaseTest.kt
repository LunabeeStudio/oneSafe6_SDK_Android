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
import io.mockk.mockk
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.last
import kotlinx.coroutines.test.TestResult
import kotlinx.coroutines.test.runTest
import kotlinx.io.RawSource
import kotlinx.io.buffered
import kotlinx.io.files.Path
import kotlinx.io.files.SystemFileSystem
import kotlinx.io.readString
import kotlinx.io.writeString
import org.junit.AfterClass
import org.junit.BeforeClass
import studio.lunabee.core.model.LBFlowResult
import studio.lunabee.onesafe.importexport.repository.CloudBackupRepository
import studio.lunabee.onesafe.importexport.repository.LocalBackupRepository
import studio.lunabee.onesafe.test.DummySafeRepository
import studio.lunabee.onesafe.test.firstSafeId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull

class GetAutoBackupStreamUseCaseTest {

    private val localBackupRepository: LocalBackupRepository = mockk {
        coEvery { getFile("sync") } returns localSyncPath
        coEvery { getFile("local") } returns localPath
        coEvery { getFile("not_exist") } returns null
        coEvery { getFile("cloud") } returns null
    }
    private val cloudBackupRepository: CloudBackupRepository = mockk {
        coEvery { getInputStream("cloud", firstSafeId) } returns flowOf(LBFlowResult.Success(SystemFileSystem.source(cloudPath)))
        coEvery { getInputStream("not_exist", firstSafeId) } returns flowOf(LBFlowResult.Failure())
        coEvery { getInputStream("local", firstSafeId) } returns flowOf(LBFlowResult.Failure())
    }

    private val useCase = GetAutoBackupStreamUseCase(
        localBackupRepository,
        cloudBackupRepository,
        DummySafeRepository(),
    )

    companion object {
        val localPath: Path = Path("local")
        val localSyncPath: Path = Path("sync_local")
        val cloudPath: Path = Path("cloud")

        @JvmStatic
        @BeforeClass
        fun setUp() {
            SystemFileSystem.sink(localPath).buffered().use { it.writeString(localPath.name) }
            SystemFileSystem.sink(localSyncPath).buffered().use { it.writeString(localSyncPath.name) }
            SystemFileSystem.sink(cloudPath).buffered().use { it.writeString(cloudPath.name) }
        }

        @JvmStatic
        @AfterClass
        fun tearsDown() {
            SystemFileSystem.delete(localPath, mustExist = false)
            SystemFileSystem.delete(localSyncPath, mustExist = false)
            SystemFileSystem.delete(cloudPath, mustExist = false)
        }
    }

    private fun RawSource.readAllText(): String = buffered().use { it.readString() }

    @Test
    fun no_backup_found_test(): TestResult = runTest {
        val actual = useCase("not_exist").last()
        assertIs<LBFlowResult.Failure<RawSource>>(actual)
        assertNull(actual.data)
    }

    @Test
    fun local_only_backup_found_test(): TestResult = runTest {
        val actual = useCase("local").last()
        assertIs<LBFlowResult.Success<RawSource>>(actual)
        assertEquals(localPath.name, actual.successData.readAllText())
    }

    @Test
    fun cloud_only_backup_found_test(): TestResult = runTest {
        val actual = useCase("cloud").last()
        assertIs<LBFlowResult.Success<RawSource>>(actual)
        assertEquals(cloudPath.name, actual.successData.readAllText())
    }

    @Test
    fun synchronized_backup_found_test(): TestResult = runTest {
        val actual = useCase("sync").last()
        assertIs<LBFlowResult.Success<RawSource>>(actual)
        assertEquals(localSyncPath.name, actual.successData.readAllText())
    }
}

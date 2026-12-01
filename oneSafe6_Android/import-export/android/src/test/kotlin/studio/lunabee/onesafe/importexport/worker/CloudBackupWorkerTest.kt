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
 * Created by Lunabee Studio / Date - 11/20/2023 - for the oneSafe6 SDK.
 * Last modified 11/20/23, 9:25 AM
 */

package studio.lunabee.onesafe.importexport.worker

import android.Manifest
import android.app.Application
import android.content.Context
import androidx.test.platform.app.InstrumentationRegistry
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.testing.TestDriver
import androidx.work.testing.WorkManagerTestInitHelper
import studio.lunabee.core.model.LBFlowResult
import dagger.hilt.android.testing.BindValue
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import io.mockk.every
import io.mockk.mockk
import junit.framework.TestCase.assertNull
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.flow.transformWhile
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestResult
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.robolectric.Shadows.shadowOf
import studio.lunabee.onesafe.commonui.notification.OSNotificationManager
import studio.lunabee.onesafe.error.OSDriveError
import studio.lunabee.onesafe.importexport.ImportExportAndroidConstants
import studio.lunabee.onesafe.importexport.model.CloudBackup
import studio.lunabee.onesafe.importexport.repository.AutoBackupErrorRepository
import studio.lunabee.onesafe.importexport.usecase.CloudAutoBackupUseCase
import studio.lunabee.onesafe.importexport.usecase.DeleteOldCloudBackupsUseCase
import studio.lunabee.onesafe.test.InitialTestState
import studio.lunabee.onesafe.test.OSHiltUnitTest
import studio.lunabee.onesafe.test.firstSafeId
import kotlin.time.Instant
import java.util.UUID
import javax.inject.Inject
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertNotNull

@HiltAndroidTest
class CloudBackupWorkerTest : OSHiltUnitTest() {
    @get:Rule(order = 0)
    override val hiltRule: HiltAndroidRule = HiltAndroidRule(this)
    override val initialTestState: InitialTestState = InitialTestState.Home()

    private val context: Context = InstrumentationRegistry.getInstrumentation().targetContext

    /**
     * Holds the use case flow back until the test saw the worker RUNNING: a worker that finishes first leaves RUNNING out of the
     * observed states, as the work info flow is conflated.
     */
    private val workerMayFinish: CompletableDeferred<Unit> = CompletableDeferred()

    @Before
    fun grantNotificationPermission() {
        shadowOf(context as Application).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
    }

    private val successCloudBackup: CloudBackup = CloudBackup(
        remoteId = "remoteId",
        name = "name",
        date = Instant.fromEpochMilliseconds(0),
        safeId = firstSafeId,
    )

    @BindValue
    val cloudAutoBackupUseCase: CloudAutoBackupUseCase = mockk {
        every { this@mockk.invoke(firstSafeId) } returns afterRunningObserved(LBFlowResult.Success(successCloudBackup))
    }

    @BindValue
    val deleteOldCloudBackupsUseCase: DeleteOldCloudBackupsUseCase = mockk {
        every { this@mockk.invoke(firstSafeId) } returns flowOf(LBFlowResult.Success(Unit))
        every { this@mockk.invoke(any()) } returns flowOf(LBFlowResult.Success(Unit))
    }

    @Inject lateinit var autoBackupErrorRepository: AutoBackupErrorRepository

    @Inject lateinit var osNotificationManager: OSNotificationManager

    @Inject lateinit var autoBackupWorkersHelper: AutoBackupWorkersHelper

    @After
    fun tearsDown(): TestResult = runTest {
        osNotificationManager.manager.cancel(OSNotificationManager.AutoBackupErrorWorkerNotificationId)
        autoBackupWorkersHelper.cancel()
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun success_test(): TestResult = runTest {
        val workManager = WorkManager.getInstance(context)
        val testDriver = WorkManagerTestInitHelper.getTestDriver(context)!!
        CloudBackupWorker.start(workManager, false, firstSafeId)
        val workId = getWorkId(workManager)
        val actual = mutableListOf<WorkInfo.State>()
        val collectJob = launch(UnconfinedTestDispatcher(testScheduler)) {
            workManager.observeStatesUntilFinished(workId).toList(actual)
        }

        testDriver.setAllConstraintsMet(workId)

        collectJob.join()

        val expected = listOf(
            WorkInfo.State.ENQUEUED,
            WorkInfo.State.RUNNING,
            WorkInfo.State.SUCCEEDED,
        )
        assertContentEquals(expected, actual)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun retry_test(): TestResult = runTest {
        val workManager = WorkManager.getInstance(context)
        every { cloudAutoBackupUseCase.invoke(firstSafeId) } returns
            afterRunningObserved(LBFlowResult.Failure(OSDriveError(OSDriveError.Code.DRIVE_REQUEST_EXECUTION_FAILED)))

        val testDriver = WorkManagerTestInitHelper.getTestDriver(context)!!

        val expected = listOf(
            WorkInfo.State.ENQUEUED,
            WorkInfo.State.RUNNING,
            WorkInfo.State.ENQUEUED, // retry
        )

        CloudBackupWorker.start(workManager, false, firstSafeId)
        val workId = getWorkId(workManager)
        val collectJob = launch(UnconfinedTestDispatcher(testScheduler)) {
            val actual = workManager
                .observeStatesUntilFinished(workId)
                .take(3)
                .toList()
            assertContentEquals(expected, actual)
        }

        testDriver.setAllConstraintsMet(workId)

        collectJob.join()
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun unrecoverable_failure_test(): TestResult = runTest {
        val workManager = WorkManager.getInstance(context)
        every { cloudAutoBackupUseCase.invoke(firstSafeId) } returns
            afterRunningObserved(LBFlowResult.Failure(OSDriveError(OSDriveError.Code.DRIVE_AUTHENTICATION_REQUIRED)))

        val testDriver = WorkManagerTestInitHelper.getTestDriver(context)!!

        CloudBackupWorker.start(workManager, false, firstSafeId)
        val workId = getWorkId(workManager)
        val actual = mutableListOf<WorkInfo.State>()
        val collectJob = launch(UnconfinedTestDispatcher(testScheduler)) {
            workManager.observeStatesUntilFinished(workId).toList(actual)
        }

        testDriver.setAllConstraintsMet(workId)

        collectJob.join()

        val expected = listOf(
            WorkInfo.State.ENQUEUED,
            WorkInfo.State.RUNNING,
            WorkInfo.State.FAILED,
        )

        assertContentEquals(expected, actual)

        val actualError = autoBackupErrorRepository.getError(firstSafeId).first()
        assertNotNull(actualError)
        assertEquals(OSDriveError.Code.DRIVE_AUTHENTICATION_REQUIRED.name, actualError.code)
        assertEquals(testKotlinClock.now(), actualError.date)
    }

    @Test
    fun error_notification_test(): TestResult = runTest {
        val workManager = WorkManager.getInstance(context)
        every { cloudAutoBackupUseCase.invoke(firstSafeId) } returns
            flowOf(LBFlowResult.Failure(OSDriveError(OSDriveError.Code.DRIVE_AUTHENTICATION_REQUIRED)))

        val testDriver = WorkManagerTestInitHelper.getTestDriver(context)!!

        runWorker(workManager, testDriver)

        val notificationOnFailure = osNotificationManager.manager.activeNotifications.firstOrNull {
            it.id == OSNotificationManager.AutoBackupErrorWorkerNotificationId
        }
        assertNotNull(notificationOnFailure)

        every { cloudAutoBackupUseCase.invoke(firstSafeId) } returns flowOf(LBFlowResult.Success(successCloudBackup))
        runWorker(workManager, testDriver)

        val notificationAfterSuccess = osNotificationManager.manager.activeNotifications.firstOrNull {
            it.id == OSNotificationManager.AutoBackupErrorWorkerNotificationId
        }
        assertNull(notificationAfterSuccess)
    }

    private suspend fun CloudBackupWorkerTest.runWorker(
        workManager: WorkManager,
        testDriver: TestDriver,
    ) {
        CloudBackupWorker.start(workManager, false, firstSafeId)
        val workId = getWorkId(workManager)
        testDriver.setAllConstraintsMet(workId)
        workManager.getWorkInfoByIdFlow(workId).first { it!!.state.isFinished }
    }

    /**
     * The worker is held RUNNING until a collector has seen it, then released.
     */
    private fun WorkManager.observeStatesUntilFinished(workId: UUID): Flow<WorkInfo.State> = getWorkInfoByIdFlow(workId)
        .map { it!!.state }
        .onEach { state -> if (state == WorkInfo.State.RUNNING) workerMayFinish.complete(Unit) }
        .transformWhile { state ->
            emit(state)
            !state.isFinished
        }

    private fun afterRunningObserved(result: LBFlowResult<CloudBackup>): Flow<LBFlowResult<CloudBackup>> = flow {
        workerMayFinish.await()
        emit(result)
    }

    private suspend fun getWorkId(workManager: WorkManager): UUID {
        val workInfo: WorkInfo = workManager
            .getWorkInfosForUniqueWorkFlow(ImportExportAndroidConstants.autoBackupWorkerName(firstSafeId))
            .first()
            .first()
        return workInfo.id
    }
}

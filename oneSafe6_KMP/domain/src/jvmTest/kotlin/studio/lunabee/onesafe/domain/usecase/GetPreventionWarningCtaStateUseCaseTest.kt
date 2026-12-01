/*
 * Copyright (c) 2024 Lunabee Studio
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
 * Created by Lunabee Studio / Date - 4/2/2024 - for the oneSafe6 SDK.
 * Last modified 4/2/24, 11:50 AM
 */

package studio.lunabee.onesafe.domain.usecase

import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.Test
import studio.lunabee.onesafe.domain.Constant
import studio.lunabee.onesafe.domain.common.CtaState
import studio.lunabee.onesafe.domain.model.safe.SafeId
import studio.lunabee.onesafe.domain.model.verifypassword.VerifyPasswordInterval
import studio.lunabee.onesafe.domain.model.warning.PreventionSettingsWarning
import studio.lunabee.onesafe.domain.repository.SafeItemRepository
import studio.lunabee.onesafe.domain.repository.SafeRepository
import studio.lunabee.onesafe.domain.repository.SafeSettingsRepository
import studio.lunabee.onesafe.domain.repository.SecuritySettingsRepository
import studio.lunabee.onesafe.domain.usecase.settings.GetPreventionWarningCtaStateUseCase
import studio.lunabee.onesafe.domain.usecase.settings.PreventionWarningContentContributor
import studio.lunabee.onesafe.test.testUUIDs
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.time.Clock
import kotlin.time.Instant

class GetPreventionWarningCtaStateUseCaseTest {
    private val settingRepository: SafeSettingsRepository = mockk()
    private val safeRepository: SafeRepository = mockk {
        every { currentSafeIdFlow() } returns flowOf(SafeId(testUUIDs[0].toByteArray()))
    }
    private val securitySettingsRepository: SecuritySettingsRepository = mockk()
    private val bubblesContactContentContributor: PreventionWarningContentContributor = mockk()
    private val safeItemRepository: SafeItemRepository = mockk()

    private val lastDismissAt: Instant
        get() = Clock.System.now() - Constant.DelayBeforeShowingCtaState

    val useCase: GetPreventionWarningCtaStateUseCase = GetPreventionWarningCtaStateUseCase(
        settingRepository = settingRepository,
        safeRepository = safeRepository,
        securitySettingsRepository = securitySettingsRepository,
        safeItemRepository = safeItemRepository,
        contentContributors = setOf(bubblesContactContentContributor),
        clock = Clock.System,
    )

    @Test
    fun prevention_warning_delay_not_elapsed_test() {
        runTest {
            every { safeRepository.isBiometricEnabledForSafeFlow(any()) } returns flowOf(true)
            every { securitySettingsRepository.verifyPasswordIntervalFlow(any()) } returns flowOf(VerifyPasswordInterval.NEVER)
            every { bubblesContactContentContributor.hasContent(any()) } returns flowOf(true)
            every { safeItemRepository.getSafeItemsCountFlow(any()) } returns flowOf(10)
            every { settingRepository.hasBackupSince(any(), any()) } returns flowOf(true)
            every { settingRepository.preventionWarningCtaState(any()) } returns flowOf(
                CtaState
                    .DismissedAt(Clock.System.now()),
            )
            every { settingRepository.hasExportSince(any(), any()) } returns flowOf(true)
            assertEquals(null, useCase().first())
        }
    }

    @Test
    fun prevention_warning_biometric_test() {
        runTest {
            every { safeRepository.isBiometricEnabledForSafeFlow(any()) } returns flowOf(true)
            every { securitySettingsRepository.verifyPasswordIntervalFlow(any()) } returns flowOf(VerifyPasswordInterval.NEVER)
            every { bubblesContactContentContributor.hasContent(any()) } returns flowOf(true)
            every { safeItemRepository.getSafeItemsCountFlow(any()) } returns flowOf(10)
            every { settingRepository.hasBackupSince(any(), any()) } returns flowOf(true)
            every { settingRepository.preventionWarningCtaState(any()) } returns flowOf(
                CtaState
                    .DismissedAt(lastDismissAt),
            )
            every { settingRepository.hasExportSince(any(), any()) } returns flowOf(true)
            assertEquals(PreventionSettingsWarning.PasswordVerification, useCase().first())
        }
    }

    @Test
    fun prevention_warning_backup_and_biometry_test() {
        runTest {
            every { safeRepository.isBiometricEnabledForSafeFlow(any()) } returns flowOf(true)
            every { securitySettingsRepository.verifyPasswordIntervalFlow(any()) } returns flowOf(VerifyPasswordInterval.NEVER)
            every { bubblesContactContentContributor.hasContent(any()) } returns flowOf(true)
            every { safeItemRepository.getSafeItemsCountFlow(any()) } returns flowOf(10)
            every { settingRepository.hasBackupSince(any(), any()) } returns flowOf(false)
            every { settingRepository.preventionWarningCtaState(any()) } returns flowOf(
                CtaState
                    .DismissedAt(lastDismissAt),
            )
            every { settingRepository.hasExportSince(any(), any()) } returns flowOf(false)
            assertEquals(PreventionSettingsWarning.PasswordVerificationAndBackup, useCase().first())
        }
    }

    @Test
    fun prevention_warning_backup_test() {
        runTest {
            every { safeRepository.isBiometricEnabledForSafeFlow(any()) } returns flowOf(false)
            every { securitySettingsRepository.verifyPasswordIntervalFlow(any()) } returns flowOf(VerifyPasswordInterval.NEVER)
            every { bubblesContactContentContributor.hasContent(any()) } returns flowOf(true)
            every { safeItemRepository.getSafeItemsCountFlow(any()) } returns flowOf(10)
            every { settingRepository.hasBackupSince(any(), any()) } returns flowOf(false)
            every { settingRepository.preventionWarningCtaState(any()) } returns flowOf(
                CtaState
                    .DismissedAt(lastDismissAt),
            )
            every { settingRepository.hasExportSince(any(), any()) } returns flowOf(false)
            assertEquals(PreventionSettingsWarning.Backup, useCase().first())
        }
    }

    @Test
    fun prevention_no_warning_test() {
        runTest {
            every { safeRepository.isBiometricEnabledForSafeFlow(any()) } returns flowOf(true)
            every { securitySettingsRepository.verifyPasswordIntervalFlow(any()) } returns flowOf(VerifyPasswordInterval.EVERY_WEEK)
            every { bubblesContactContentContributor.hasContent(any()) } returns flowOf(true)
            every { safeItemRepository.getSafeItemsCountFlow(any()) } returns flowOf(10)
            every { settingRepository.hasBackupSince(any(), any()) } returns flowOf(true)
            every { settingRepository.preventionWarningCtaState(any()) } returns flowOf(
                CtaState
                    .DismissedAt(lastDismissAt),
            )
            every { settingRepository.hasExportSince(any(), any()) } returns flowOf(true)
            assertEquals(null, useCase().first())
        }
    }

    @Test
    fun prevention_no_warning_empty_safe_test() {
        runTest {
            every { safeRepository.isBiometricEnabledForSafeFlow(any()) } returns flowOf(true)
            every { securitySettingsRepository.verifyPasswordIntervalFlow(any()) } returns flowOf(VerifyPasswordInterval.NEVER)
            every { bubblesContactContentContributor.hasContent(any()) } returns flowOf(false)
            every { safeItemRepository.getSafeItemsCountFlow(any()) } returns flowOf(0)
            every { settingRepository.hasBackupSince(any(), any()) } returns flowOf(false)
            every { settingRepository.preventionWarningCtaState(any()) } returns flowOf(
                CtaState
                    .DismissedAt(lastDismissAt),
            )
            every { settingRepository.hasExportSince(any(), any()) } returns flowOf(true)
            assertEquals(null, useCase().first())
        }
    }

    @Test
    fun prevention_manual_export_test() {
        runTest {
            every { safeRepository.isBiometricEnabledForSafeFlow(any()) } returns flowOf(true)
            every { securitySettingsRepository.verifyPasswordIntervalFlow(any()) } returns flowOf(VerifyPasswordInterval.EVERY_WEEK)
            every { bubblesContactContentContributor.hasContent(any()) } returns flowOf(false)
            every { safeItemRepository.getSafeItemsCountFlow(any()) } returns flowOf(10)
            every { settingRepository.hasBackupSince(any(), any()) } returns flowOf(false)
            every { settingRepository.preventionWarningCtaState(any()) } returns flowOf(
                CtaState
                    .DismissedAt(lastDismissAt),
            )
            every { settingRepository.hasExportSince(any(), any()) } returns flowOf(true)
            assertNull(useCase().first())
        }
    }

    @Test
    fun prevention_no_export_test() {
        runTest {
            every { safeRepository.isBiometricEnabledForSafeFlow(any()) } returns flowOf(true)
            every { securitySettingsRepository.verifyPasswordIntervalFlow(any()) } returns flowOf(VerifyPasswordInterval.EVERY_WEEK)
            every { bubblesContactContentContributor.hasContent(any()) } returns flowOf(false)
            every { safeItemRepository.getSafeItemsCountFlow(any()) } returns flowOf(10)
            every { settingRepository.hasBackupSince(any(), any()) } returns flowOf(false)
            every { settingRepository.preventionWarningCtaState(any()) } returns flowOf(
                CtaState
                    .DismissedAt(lastDismissAt),
            )
            every { settingRepository.hasExportSince(any(), any()) } returns flowOf(false)
            assertEquals(PreventionSettingsWarning.Backup, useCase().first())
        }
    }
}

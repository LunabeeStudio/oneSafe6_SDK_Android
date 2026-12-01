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
 */

package studio.lunabee.onesafe.importexport.usecase

import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestResult
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import studio.lunabee.onesafe.domain.common.CtaState
import studio.lunabee.onesafe.domain.repository.SafeItemRepository
import studio.lunabee.onesafe.domain.repository.SafeRepository
import studio.lunabee.onesafe.importexport.repository.AutoBackupSettingsRepository
import studio.lunabee.onesafe.test.firstSafeId
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.time.Clock
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Instant

@OptIn(ExperimentalCoroutinesApi::class)
class GetEnableAutoBackupCtaStateUseCaseTest {
    private var nowInstant: Instant = Instant.fromEpochMilliseconds(0)
    private val clock: Clock = object : Clock {
        override fun now(): Instant = nowInstant
    }

    private val ctaStateFlow = MutableStateFlow<CtaState>(CtaState.Hidden)
    private val autoBackupEnabledFlow = MutableStateFlow(false)
    private val safeItemsCountFlow = MutableStateFlow(0)

    private val autoBackupSettingsRepository = mockk<AutoBackupSettingsRepository> {
        coEvery { enableAutoBackupCtaState(firstSafeId) } returns ctaStateFlow
        every { autoBackupEnabledFlow(firstSafeId) } returns autoBackupEnabledFlow
        coEvery { setEnableAutoBackupCtaState(firstSafeId, any()) } coAnswers { ctaStateFlow.value = secondArg() }
    }

    private val safeItemRepository = mockk<SafeItemRepository> {
        every { getSafeItemsCountFlow(firstSafeId) } returns safeItemsCountFlow
    }

    private val safeRepository = mockk<SafeRepository> {
        coEvery { currentSafeId() } returns firstSafeId
        every { currentSafeIdFlow() } returns flowOf(firstSafeId)
    }

    private val getEnableBackupCtaState: GetEnableAutoBackupCtaStateUseCase = GetEnableAutoBackupCtaStateUseCase(
        autoBackupSettingsRepository,
        safeItemRepository,
        clock,
        safeRepository,
    )

    @Test
    fun keep_dismissed_test(): TestResult = runTest {
        val dismissedAt = CtaState.DismissedAt(Instant.fromEpochMilliseconds(0) + 5.milliseconds)
        ctaStateFlow.value = dismissedAt

        val actual: MutableList<CtaState> = mutableListOf()
        val expected: MutableList<CtaState> = mutableListOf(dismissedAt)

        val job = launch(UnconfinedTestDispatcher(testScheduler)) {
            getEnableBackupCtaState().toList(actual)
        }

        safeItemsCountFlow.value = 1

        assertContentEquals(actual, expected)

        job.cancel()
    }

    @Test
    fun hidden_to_visibleSince_to_hidden_test(): TestResult = runTest {
        val dismissedAt = CtaState.DismissedAt(Instant.fromEpochMilliseconds(0) + 5.milliseconds)
        val actual: MutableList<CtaState> = mutableListOf()
        val expected: MutableList<CtaState> = mutableListOf(
            CtaState.Hidden,
            CtaState.VisibleSince(Instant.fromEpochMilliseconds(0) + 1.days),
            CtaState.Hidden,
            CtaState.VisibleSince(Instant.fromEpochMilliseconds(0) + 3.days),
            dismissedAt,
        )

        val job = launch(UnconfinedTestDispatcher(testScheduler)) {
            getEnableBackupCtaState().toList(actual)
        }

        safeItemsCountFlow.value = 1
        autoBackupEnabledFlow.value = true
        nowInstant += 2.days
        autoBackupEnabledFlow.value = false
        ctaStateFlow.value = dismissedAt

        assertContentEquals(actual, expected, actual.joinToString { it.toString() })

        job.cancel()
    }
}

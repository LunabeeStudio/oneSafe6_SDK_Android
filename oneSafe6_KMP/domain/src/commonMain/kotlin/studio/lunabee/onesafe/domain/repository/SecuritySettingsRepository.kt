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
 * Created by Lunabee Studio / Date - 4/7/2023 - for the oneSafe6 SDK.
 * Last modified 4/7/23, 12:24 AM
 */

package studio.lunabee.onesafe.domain.repository

import kotlinx.coroutines.flow.Flow
import studio.lunabee.onesafe.domain.model.safe.SafeId
import studio.lunabee.onesafe.domain.model.verifypassword.VerifyPasswordInterval
import kotlin.time.Duration
import kotlin.time.Instant

interface SecuritySettingsRepository {
    suspend fun autoLockInactivityDelay(safeId: SafeId): Duration

    suspend fun autoLockAppChangeDelay(safeId: SafeId): Duration

    suspend fun clipboardClearDelay(safeId: SafeId): Duration

    suspend fun verifyPasswordInterval(safeId: SafeId): VerifyPasswordInterval

    suspend fun lastPasswordVerificationInstant(safeId: SafeId): Instant

    suspend fun autoLockOSKInactivityDelay(safeId: SafeId): Duration

    suspend fun autoLockOSKHiddenDelay(safeId: SafeId): Duration

    fun autoLockInactivityDelayFlow(safeId: SafeId): Flow<Duration>

    fun autoLockAppChangeDelayFlow(safeId: SafeId): Flow<Duration>

    fun clipboardDelayFlow(safeId: SafeId): Flow<Duration>

    fun verifyPasswordIntervalFlow(safeId: SafeId): Flow<VerifyPasswordInterval>

    fun bubblesResendMessageDelayFlow(safeId: SafeId): Flow<Duration>

    fun autoLockOSKInactivityDelayFlow(safeId: SafeId): Flow<Duration>

    fun autoLockOSKHiddenDelayFlow(safeId: SafeId): Flow<Duration>

    fun shakeToLockFlow(safeId: SafeId): Flow<Boolean>

    suspend fun shakeToLock(safeId: SafeId): Boolean

    suspend fun setAutoLockInactivityDelay(safeId: SafeId, delay: Duration)

    suspend fun setAutoLockAppChangeDelay(safeId: SafeId, delay: Duration)

    suspend fun setClipboardClearDelay(safeId: SafeId, delay: Duration)

    suspend fun setVerifyPasswordInterval(safeId: SafeId, passwordInterval: VerifyPasswordInterval)

    suspend fun setLastPasswordVerification(safeId: SafeId, instant: Instant)

    suspend fun setBubblesResendMessageDelay(safeId: SafeId, delay: Duration)

    suspend fun setAutoLockOSKInactivityDelay(safeId: SafeId, delay: Duration)

    suspend fun setAutoLockOSKHiddenDelay(safeId: SafeId, delay: Duration)

    suspend fun toggleShakeToLock(safeId: SafeId)
}

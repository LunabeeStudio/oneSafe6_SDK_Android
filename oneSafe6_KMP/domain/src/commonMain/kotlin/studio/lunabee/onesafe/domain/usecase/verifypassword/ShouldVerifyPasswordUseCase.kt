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
 * Created by Lunabee Studio / Date - 4/21/2023 - for the oneSafe6 SDK.
 * Last modified 4/21/23, 5:15 PM
 */

package studio.lunabee.onesafe.domain.usecase.verifypassword

import kotlinx.datetime.DateTimePeriod
import kotlinx.datetime.TimeZone
import kotlinx.datetime.plus
import studio.lunabee.core.model.LBResult
import studio.lunabee.logger.LBLogger
import studio.lunabee.onesafe.di.Inject
import studio.lunabee.onesafe.domain.model.verifypassword.VerifyPasswordInterval
import studio.lunabee.onesafe.domain.repository.SafeRepository
import studio.lunabee.onesafe.domain.repository.SecuritySettingsRepository
import studio.lunabee.onesafe.domain.usecase.authentication.IsCurrentSafeBiometricEnabledUseCase
import studio.lunabee.onesafe.error.OSError
import kotlin.time.Clock

private val logger = LBLogger.get<ShouldVerifyPasswordUseCase>()

class ShouldVerifyPasswordUseCase @Inject constructor(
    private val securitySettingsRepository: SecuritySettingsRepository,
    private val isCurrentSafeBiometricEnabledUseCase: IsCurrentSafeBiometricEnabledUseCase,
    private val clock: Clock,
    private val safeRepository: SafeRepository,
) {
    suspend operator fun invoke(): LBResult<Boolean> = OSError.runCatching(logger) {
        val safeId = safeRepository.currentSafeId()
        val isCurrentSafeBiometricEnabled = isCurrentSafeBiometricEnabledUseCase()
        val lastPasswordVerification = securitySettingsRepository.lastPasswordVerificationInstant(safeId)
        val verificationInterval = securitySettingsRepository.verifyPasswordInterval(safeId)
        val timeZone = TimeZone.currentSystemDefault()
        val shouldVerifyAt = when (verificationInterval) {
            VerifyPasswordInterval.EVERY_WEEK -> lastPasswordVerification.plus(DateTimePeriod(days = 7), timeZone)
            VerifyPasswordInterval.EVERY_TWO_WEEKS -> lastPasswordVerification.plus(DateTimePeriod(days = 14), timeZone)
            VerifyPasswordInterval.EVERY_MONTH -> lastPasswordVerification.plus(DateTimePeriod(months = 1), timeZone)
            VerifyPasswordInterval.EVERY_TWO_MONTHS -> lastPasswordVerification.plus(DateTimePeriod(months = 2), timeZone)
            VerifyPasswordInterval.EVERY_SIX_MONTHS -> lastPasswordVerification.plus(DateTimePeriod(months = 6), timeZone)
            VerifyPasswordInterval.NEVER -> null
        }
        isCurrentSafeBiometricEnabled && shouldVerifyAt?.let { it < clock.now() } ?: false
    }
}

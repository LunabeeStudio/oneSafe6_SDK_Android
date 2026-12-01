/*
 * Copyright (c) 2023-2024 Lunabee Studio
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
 * Created by Lunabee Studio / Date - 7/9/2024 - for the oneSafe6 SDK.
 * Last modified 7/9/24, 9:41 AM
 */

package studio.lunabee.onesafe.migration.migration

import studio.lunabee.migration.LBMigration
import studio.lunabee.onesafe.domain.repository.SupportOSRepository
import studio.lunabee.onesafe.domain.usecase.support.ShouldAskForSupportUseCase
import studio.lunabee.onesafe.migration.MigrationSafeData0
import javax.inject.Inject
import kotlin.time.Clock

/**
 * Store support oS visibleSince date to now if already visible
 */
class MigrationFromV8ToV9 @Inject constructor(
    private val shouldAskForSupportUseCase: ShouldAskForSupportUseCase,
    private val supportOSRepository: SupportOSRepository,
    private val clock: Clock,
) : LBMigration<MigrationSafeData0> {
    override val startVersion: Int = 8
    override val endVersion: Int = 9

    override suspend fun migrate(input: MigrationSafeData0) {
        if (shouldAskForSupportUseCase()) {
            supportOSRepository.setVisibleSince(clock.now())
        }
    }
}

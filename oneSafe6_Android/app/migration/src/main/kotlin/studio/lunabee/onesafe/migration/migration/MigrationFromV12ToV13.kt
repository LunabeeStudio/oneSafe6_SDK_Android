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
 * Created by Lunabee Studio / Date - 10/3/2024 - for the oneSafe6 SDK.
 * Last modified 10/3/24, 12:12 PM
 */

package studio.lunabee.onesafe.migration.migration

import studio.lunabee.migration.LBMigration
import studio.lunabee.onesafe.migration.MigrationSafeData0
import javax.inject.Inject

class MigrationFromV12ToV13 @Inject constructor() : LBMigration<MigrationSafeData0> {
    override val startVersion: Int = 12
    override val endVersion: Int = 13

    override suspend fun migrate(input: MigrationSafeData0) {
        // Deprecated migration due to datastore to room migration (see MigrationToMultiSafeHelper::legacyMigrationFromV12ToV13)
    }
}

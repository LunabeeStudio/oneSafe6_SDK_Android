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

package studio.lunabee.onesafe.domain.repository

import kotlinx.coroutines.flow.Flow
import studio.lunabee.core.model.LBFlowResult
import studio.lunabee.onesafe.domain.model.crypto.DatabaseKey
import studio.lunabee.onesafe.error.OSStorageError

interface DatabaseEncryptionManager {
    suspend fun migrateToEncrypted(key: DatabaseKey)

    suspend fun migrateToPlain(key: DatabaseKey)

    suspend fun finishMigrationIfNeeded(key: DatabaseKey?, oldKey: DatabaseKey?): Flow<LBFlowResult<MigrationState>>

    /**
     * Throws OSStorageError with code [OSStorageError.Code.DATABASE_WRONG_KEY] if the provided [key] does not open the database.
     * Throws OSStorageError with code [OSStorageError.Code.DATABASE_NOT_FOUND] if the database does not exist.
     */
    fun checkDatabaseAccess(key: DatabaseKey?)

    enum class MigrationState {
        Noop,
        Done,
        Canceled,
    }

    fun isMissingDatabaseKeyError(error: Throwable): Boolean
}

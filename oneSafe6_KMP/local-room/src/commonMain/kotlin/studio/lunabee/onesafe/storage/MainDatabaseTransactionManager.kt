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

package studio.lunabee.onesafe.storage

import androidx.room.immediateTransaction
import androidx.room.useWriterConnection
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import kotlinx.io.files.Path
import kotlinx.io.files.SystemFileSystem
import studio.lunabee.onesafe.di.Inject
import studio.lunabee.onesafe.domain.qualifier.FileDispatcher
import studio.lunabee.onesafe.domain.repository.StorageManager

/**
 * Cross-platform [StorageManager] backed by the KMP Room [MainDatabase].
 *
 * `withTransaction` is implemented on top of the KMP `useWriterConnection` + `immediateTransaction`
 * primitives (the same ones the Android `room-ktx` `withTransaction` extension delegates to), so
 * Android behaviour is preserved without needing the Android-only `room-ktx` artifact.
 *
 * `deleteStorage` closes the database and removes the SQLite file together with its `-wal`, `-shm`
 * and `-journal` siblings via `kotlinx.io.SystemFileSystem`, matching `Context.deleteDatabase`
 * on Android.
 */
class MainDatabaseTransactionManager @Inject constructor(
    private val mainDatabase: MainDatabase,
    private val mainDatabasePath: MainDatabasePath,
    @param:FileDispatcher private val dispatcher: CoroutineDispatcher,
) : StorageManager {

    override suspend fun withTransaction(block: suspend () -> Unit) {
        mainDatabase.useWriterConnection { transactor ->
            transactor.immediateTransaction {
                block()
            }
        }
    }

    override suspend fun deleteStorage() {
        withContext(dispatcher) {
            mainDatabase.close()
            val fs = SystemFileSystem
            val base = mainDatabasePath.value.toString()
            listOf(base, "$base-wal", "$base-shm", "$base-journal")
                .map { Path(it) }
                .forEach { sibling ->
                    if (fs.exists(sibling)) {
                        fs.delete(sibling)
                    }
                }
        }
    }
}

/**
 * Wrapper around the on-disk path of the main database file. Used as the constructor parameter of
 * [MainDatabaseTransactionManager] so the Hilt module on Android and the Koin module on Apple
 * each resolve it from their respective filesystem APIs.
 */
class MainDatabasePath(val value: Path)

/*
 * Copyright (c) 2026 Lunabee Studio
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

package studio.lunabee.onesafe.storage.datasource

import androidx.room.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import kotlinx.coroutines.test.TestResult
import kotlinx.coroutines.test.runTest
import kotlinx.io.files.Path
import kotlinx.io.files.SystemFileSystem
import kotlinx.io.files.SystemTemporaryDirectory
import studio.lunabee.messaging.domain.model.EncDoubleRatchetKey
import studio.lunabee.onesafe.storage.MainDatabase
import studio.lunabee.onesafe.storage.MainDatabaseCallback
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.uuid.Uuid

class DoubleRatchetKeyLocalDatasourceImplTest {

    private lateinit var dbPath: Path
    private lateinit var db: MainDatabase
    private lateinit var datasource: DoubleRatchetKeyLocalDatasourceImpl

    @BeforeTest
    fun setUp() {
        dbPath = Path(SystemTemporaryDirectory, "onesafe-dr-key-${Uuid.random()}.db")
        db = Room
            .databaseBuilder<MainDatabase>(name = dbPath.toString())
            .setDriver(BundledSQLiteDriver())
            .addCallback(MainDatabaseCallback())
            .build()
        datasource = DoubleRatchetKeyLocalDatasourceImpl(db.doubleRatchetKeyDao())
    }

    @AfterTest
    fun tearDown() {
        db.close()
        SystemFileSystem.delete(dbPath, mustExist = false)
        SystemFileSystem.delete(Path("$dbPath-shm"), mustExist = false)
        SystemFileSystem.delete(Path("$dbPath-wal"), mustExist = false)
    }

    @Test
    fun insert_replaces_key_left_by_reset_conversation_test(): TestResult = runTest {
        val keyId = "${Uuid.random().toHexDashString()} - 0"
        val staleKeyData = byteArrayOf(1, 1, 1)
        val newKeyData = byteArrayOf(2, 2, 2)
        datasource.insert(EncDoubleRatchetKey(id = keyId, data = staleKeyData))

        datasource.insert(EncDoubleRatchetKey(id = keyId, data = newKeyData))

        assertContentEquals(newKeyData, datasource.getById(keyId))
    }
}

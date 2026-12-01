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

package studio.lunabee.onesafe.storage

import android.content.Context
import androidx.sqlite.SQLiteDriver
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.driver.SupportSQLiteDriver
import kotlinx.io.files.Path
import net.zetetic.database.sqlcipher.SupportOpenHelperFactory

actual class SqlCipherDriverFactory {

    init {
        System.loadLibrary(SqlCipherLibrary)
    }

    actual fun create(databasePath: Path, passphrase: ByteArray): SQLiteDriver {
        val databaseFileName = databasePath.toString()
        require(databaseFileName.startsWith("/")) {
            "SqlCipherDriverFactory requires an absolute database path on Android; got: $databaseFileName"
        }
        val factory = SupportOpenHelperFactory(passphrase)
        val configuration = SupportSQLiteOpenHelper.Configuration
            .builder(NoContext)
            .name(databaseFileName)
            .callback(NoOpCallback)
            .build()
        val openHelper = factory.create(configuration)
        return SupportSQLiteDriver(openHelper)
    }

    private companion object {
        private const val SqlCipherLibrary: String = "sqlcipher"

        // Zetetic's SupportOpenHelperFactory only dereferences Context when the database name is
        // relative (to call Context.getDatabasePath(name)). We always pass an absolute path (see
        // the require() above), so Context is never used at runtime — the null cast is safe but
        // unavoidable because SupportSQLiteOpenHelper.Configuration.builder requires a non-null
        // Context at compile time.
        @Suppress("UNCHECKED_CAST")
        private val NoContext: Context = null as Context

        private val NoOpCallback = object : SupportSQLiteOpenHelper.Callback(1) {
            override fun onCreate(db: SupportSQLiteDatabase) = Unit
            override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
        }
    }
}

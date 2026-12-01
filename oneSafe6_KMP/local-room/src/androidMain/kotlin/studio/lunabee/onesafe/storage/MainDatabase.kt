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

import android.content.Context
import androidx.room.Room
import androidx.room.migration.Migration
import net.zetetic.database.sqlcipher.SupportOpenHelperFactory
import studio.lunabee.onesafe.domain.model.crypto.DatabaseKey

/**
 * Android entry point for building the [MainDatabase] with a SQLCipher-encrypted store. Kept here
 * (rather than as a companion in commonMain) so the Hilt module can keep the established Zetetic
 * `SupportOpenHelperFactory` + `Context.getDatabasePath` path that issue 02's
 * `SqlCipherDriverFactory` Android actual already preserves byte-for-byte.
 *
 * The cross-platform builder used by Apple targets lives in `appleMain/MainDatabaseBuilder.kt`.
 */
fun buildMainDatabase(
    appContext: Context,
    dbKey: DatabaseKey?,
    mainDatabaseName: String,
    vararg migrations: Migration,
): MainDatabase = Room
    .databaseBuilder(
        appContext,
        MainDatabase::class.java,
        mainDatabaseName,
    ).addCallback(MainDatabaseCallback())
    .addMigrations(*migrations)
    .openHelperFactory(SupportOpenHelperFactory(dbKey?.raw))
    .build()

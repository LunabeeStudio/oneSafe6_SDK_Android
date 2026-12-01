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

package studio.lunabee.onesafe.storage.android

import android.content.Context
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.runBlocking
import kotlinx.io.files.Path
import studio.lunabee.onesafe.domain.qualifier.DatabaseName
import studio.lunabee.onesafe.domain.qualifier.FileDispatcher
import studio.lunabee.onesafe.domain.repository.DatabaseEncryptionManager
import studio.lunabee.onesafe.domain.repository.DatabaseKeyRepository
import studio.lunabee.onesafe.storage.MainDatabase
import studio.lunabee.onesafe.storage.MainDatabasePath
import studio.lunabee.onesafe.storage.SqlCipherDBManager
import studio.lunabee.onesafe.storage.buildMainDatabase
import studio.lunabee.onesafe.storage.android.migration.RoomMigration12to13
import studio.lunabee.onesafe.storage.android.migration.RoomMigration19to20
import studio.lunabee.onesafe.storage.android.migration.RoomMigration25to26
import studio.lunabee.onesafe.storage.android.migration.RoomMigration3to4
import studio.lunabee.onesafe.storage.migration.RoomMigration13to14
import studio.lunabee.onesafe.storage.migration.RoomMigration15to16
import studio.lunabee.onesafe.storage.migration.RoomMigration16to17
import studio.lunabee.onesafe.storage.migration.RoomMigration22to23
import studio.lunabee.onesafe.storage.migration.RoomMigration24to25
import studio.lunabee.onesafe.storage.migration.RoomMigration8to9
import studio.lunabee.onesafe.storage.migration.RoomMigration9to10
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object LocalRoomAndroidDatabaseModule {
    @Provides
    @Singleton
    @Suppress("LongParameterList")
    fun provideMainDatabase(
        @ApplicationContext appContext: Context,
        migration3to4: RoomMigration3to4,
        migration8to9: RoomMigration8to9,
        migration9to10: RoomMigration9to10,
        migration12to13: RoomMigration12to13,
        migration13to14: RoomMigration13to14,
        migration15to16: RoomMigration15to16,
        migration16to17: RoomMigration16to17,
        migration19to20: RoomMigration19to20,
        migration22to23: RoomMigration22to23,
        migration24to25: RoomMigration24to25,
        migration25to26: RoomMigration25to26,
        databaseKeyRepository: DatabaseKeyRepository,
        @DatabaseName(DatabaseName.Type.Main) dbName: String,
    ): MainDatabase = runBlocking {
        val dbKey = kotlin.runCatching { databaseKeyRepository.getKeyFlow().firstOrNull() }.getOrNull()
        buildMainDatabase(
            appContext = appContext,
            dbKey = dbKey,
            mainDatabaseName = dbName,
            migration3to4,
            migration8to9,
            migration9to10,
            migration12to13,
            migration13to14,
            migration15to16,
            migration16to17,
            migration19to20,
            migration22to23,
            migration24to25,
            migration25to26,
        )
    }

    @Provides
    fun provideSqlCipherManager(
        @FileDispatcher dispatcher: CoroutineDispatcher,
        @ApplicationContext context: Context,
        @DatabaseName(DatabaseName.Type.Main) dbName: String,
        @DatabaseName(DatabaseName.Type.CipherTemp) tempDbName: String,
    ): DatabaseEncryptionManager = SqlCipherDBManager(dispatcher, context, dbName, tempDbName)

    @Provides
    fun provideMainDatabasePath(
        @ApplicationContext context: Context,
        @DatabaseName(DatabaseName.Type.Main) dbName: String,
    ): MainDatabasePath = MainDatabasePath(Path(context.getDatabasePath(dbName).absolutePath))
}

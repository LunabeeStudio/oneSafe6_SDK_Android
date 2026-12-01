/*
 * Copyright (c) 2023-2023 Lunabee Studio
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
 * Last modified 4/7/23, 12:30 AM
 */

package studio.lunabee.di

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.core.DataStoreFactory
import androidx.datastore.core.okio.OkioStorage
import androidx.room.Room
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import dagger.hilt.testing.TestInstallIn
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.io.files.Path
import okio.FileSystem
import okio.Path.Companion.toOkioPath
import studio.lunabee.onesafe.domain.qualifier.DatabaseName
import studio.lunabee.onesafe.domain.qualifier.FileDispatcher
import studio.lunabee.onesafe.domain.repository.DatabaseEncryptionManager
import studio.lunabee.onesafe.storage.MainDatabase
import studio.lunabee.onesafe.storage.MainDatabaseCallback
import studio.lunabee.onesafe.storage.MainDatabasePath
import studio.lunabee.onesafe.storage.android.LocalRoomAndroidAppMaintenanceDatastoreModule
import studio.lunabee.onesafe.storage.android.LocalRoomAndroidDatabaseModule
import studio.lunabee.onesafe.storage.android.LocalRoomAndroidPasswordGeneratorConfigDatastoreModule
import studio.lunabee.onesafe.storage.proto.ForceUpgradeProtoData
import studio.lunabee.onesafe.storage.proto.PasswordGeneratorConfigProto
import studio.lunabee.onesafe.storage.SqlCipherDBManager
import studio.lunabee.onesafe.storage.datastore.ForceUpgradeDataSerializer
import studio.lunabee.onesafe.storage.datastore.PasswordGeneratorConfigSerializer
import java.io.File
import javax.inject.Singleton
import kotlin.uuid.Uuid

// Use empty TestInstallIn + InstallIn to allow local override of the module (in SearchItemUseCaseTest for example)
// See the note in @UninstallModules section of https://dagger.dev/hilt/testing.html

@Module
@TestInstallIn(
    components = [SingletonComponent::class],
    replaces = [LocalRoomAndroidDatabaseModule::class, DatabaseNameModule::class],
)
object EmptyMainDatabaseModule

@Module
@InstallIn(SingletonComponent::class)
object InMemoryMainDatabaseNamesModule {
    @Provides
    @DatabaseName(DatabaseName.Type.Main)
    fun provideMainDatabaseName(): String = ""

    @Provides
    @DatabaseName(DatabaseName.Type.CipherTemp)
    fun provideCipherTempDatabaseName(): String = "test_temp_cipher_db"
}

@Module
@InstallIn(SingletonComponent::class)
object InMemoryMainDatabaseModule {
    @Provides
    @Singleton
    internal fun provideMainDatabase(@ApplicationContext appContext: Context): MainDatabase = Room
        .inMemoryDatabaseBuilder(appContext, MainDatabase::class.java)
        .addCallback(MainDatabaseCallback())
        .build()

    @Provides
    @Singleton
    fun provideSqlCipherManager(
        @FileDispatcher dispatcher: CoroutineDispatcher,
        @ApplicationContext context: Context,
        @DatabaseName(DatabaseName.Type.Main) dbName: String,
        @DatabaseName(DatabaseName.Type.CipherTemp) tempDbName: String,
    ): DatabaseEncryptionManager = InMemoryDatabaseEncryptionManager(
        sqlCipherDBManagerProvider = { SqlCipherDBManager(dispatcher, context, dbName, tempDbName) },
        dbName = dbName,
    )

    @Provides
    fun provideMainDatabasePath(@ApplicationContext context: Context): MainDatabasePath =
        MainDatabasePath(Path(context.cacheDir.absolutePath, "test_main_database"))
}

@Module
@TestInstallIn(
    components = [SingletonComponent::class],
    replaces = [LocalRoomAndroidAppMaintenanceDatastoreModule::class],
)
object AppMaintenanceDatastoreTestModule {

    @Provides
    @Singleton
    fun provideDatastore(@ApplicationContext context: Context): DataStore<ForceUpgradeProtoData> {
        // Unique per provider invocation to avoid OkioStorage ActiveFilesTracker collisions
        // across instrumented tests in the same process: each @HiltAndroidTest rebuilds the
        // SingletonComponent and requests a fresh DataStore, but OkioStorage rejects a second
        // active DataStore on the same file path, so randomize the path per instance.
        val datastoreFile = "force_upgrade_datastore_${Uuid.random()}"
        return DataStoreFactory.create(
            storage = OkioStorage(
                fileSystem = FileSystem.SYSTEM,
                serializer = ForceUpgradeDataSerializer,
                producePath = { File(context.filesDir, "datastore/$datastoreFile").toOkioPath() },
            ),
        )
    }
}

@Module
@TestInstallIn(
    components = [SingletonComponent::class],
    replaces = [LocalRoomAndroidPasswordGeneratorConfigDatastoreModule::class],
)
object PasswordGeneratorConfigDatastoreTestModule {

    @Provides
    @Singleton
    fun provideDatastore(@ApplicationContext context: Context): DataStore<PasswordGeneratorConfigProto> {
        // Same OkioStorage ActiveFilesTracker collision rationale as
        // [AppMaintenanceDatastoreTestModule.provideDatastore] — randomize the path per
        // instance so consecutive @HiltAndroidTest test methods don't fight over the same file.
        val datastoreFile = "password_generator_config_${Uuid.random()}"
        return DataStoreFactory.create(
            storage = OkioStorage(
                fileSystem = FileSystem.SYSTEM,
                serializer = PasswordGeneratorConfigSerializer,
                producePath = { File(context.filesDir, "datastore/$datastoreFile").toOkioPath() },
            ),
        )
    }
}

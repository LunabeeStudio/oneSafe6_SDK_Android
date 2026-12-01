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

package studio.lunabee.onesafe.di

import androidx.datastore.core.DataStore
import androidx.datastore.core.DataStoreFactory
import androidx.datastore.core.okio.OkioStorage
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.runBlocking
import kotlinx.io.files.Path
import kotlinx.io.files.SystemFileSystem
import okio.FileSystem
import okio.Path.Companion.toPath
import org.koin.core.module.dsl.singleOf
import org.koin.core.qualifier.named
import org.koin.dsl.bind
import org.koin.dsl.binds
import org.koin.dsl.module
import platform.Foundation.NSCachesDirectory
import platform.Foundation.NSDocumentDirectory
import platform.Foundation.NSFileManager
import platform.Foundation.NSURL
import platform.Foundation.NSUserDomainMask
import studio.lunabee.importexport.datasource.AutoBackupErrorLocalDataSource
import studio.lunabee.importexport.datasource.CloudBackupLocalDataSource
import studio.lunabee.importexport.datasource.ImportExportBubblesLocalDatasource
import studio.lunabee.importexport.datasource.ImportExportSafeItemLocalDataSource
import studio.lunabee.importexport.datasource.LocalBackupCacheDataSource
import studio.lunabee.importexport.datasource.LocalBackupLocalDataSource
import studio.lunabee.onesafe.domain.qualifier.BuildNumber
import studio.lunabee.onesafe.domain.qualifier.FileDispatcher
import studio.lunabee.onesafe.domain.repository.DatabaseKeyRepository
import studio.lunabee.onesafe.domain.repository.StorageManager
import studio.lunabee.onesafe.repository.datasource.FileLocalDatasource
import studio.lunabee.onesafe.repository.datasource.ForceUpgradeLocalDatasource
import studio.lunabee.onesafe.repository.datasource.IconLocalDataSource
import studio.lunabee.onesafe.repository.datasource.IndexWordEntryLocalDataSource
import studio.lunabee.onesafe.repository.datasource.PasswordGeneratorConfigLocalDataSource
import studio.lunabee.onesafe.repository.datasource.RecentSearchLocalDatasource
import studio.lunabee.onesafe.repository.datasource.SafeIdCacheDataSource
import studio.lunabee.onesafe.repository.datasource.SafeItemFieldLocalDataSource
import studio.lunabee.onesafe.repository.datasource.SafeItemKeyLocalDataSource
import studio.lunabee.onesafe.repository.datasource.SafeItemLocalDataSource
import studio.lunabee.onesafe.repository.datasource.SafeLocalDataSource
import studio.lunabee.onesafe.storage.EncFilesDir
import studio.lunabee.onesafe.storage.EncThumbnailsCacheDir
import studio.lunabee.onesafe.storage.IconDir
import studio.lunabee.onesafe.storage.LocalBackupCacheDir
import studio.lunabee.onesafe.storage.LocalBackupsDir
import studio.lunabee.onesafe.storage.MainDatabase
import studio.lunabee.onesafe.storage.MainDatabasePath
import studio.lunabee.onesafe.storage.MainDatabaseTransactionManager
import studio.lunabee.onesafe.storage.PlainFilesCacheDir
import studio.lunabee.onesafe.storage.buildMainDatabase
import studio.lunabee.onesafe.storage.datasource.AutoBackupErrorLocalDataSourceImpl
import studio.lunabee.onesafe.storage.datasource.CloudBackupLocalDataSourceImpl
import studio.lunabee.onesafe.storage.datasource.FileLocalDatasourceImpl
import studio.lunabee.onesafe.storage.datasource.ForceUpgradeLocalDatasourceImpl
import studio.lunabee.onesafe.storage.datasource.IconLocalDataSourceImpl
import studio.lunabee.onesafe.storage.datasource.ImportExportBubblesLocalDatasourceImpl
import studio.lunabee.onesafe.storage.datasource.IndexWordEntryLocalDataSourceImpl
import studio.lunabee.onesafe.storage.datasource.LocalBackupFileCacheDataSource
import studio.lunabee.onesafe.storage.datasource.LocalBackupLocalDataSourceImpl
import studio.lunabee.onesafe.storage.datasource.PasswordGeneratorConfigLocalDataSourceImpl
import studio.lunabee.onesafe.storage.datasource.RecentSearchLocalDataSourceImpl
import studio.lunabee.onesafe.storage.datasource.SafeIdMemoryDataSource
import studio.lunabee.onesafe.storage.datasource.SafeItemFieldLocalDataSourceImpl
import studio.lunabee.onesafe.storage.datasource.SafeItemKeyLocalDataSourceImpl
import studio.lunabee.onesafe.storage.datasource.SafeItemLocalDataSourceImpl
import studio.lunabee.onesafe.storage.datasource.SafeLocalDataSourceImpl
import studio.lunabee.onesafe.storage.datastore.ForceUpgradeDataSerializer
import studio.lunabee.onesafe.storage.datastore.PasswordGeneratorConfigSerializer
import studio.lunabee.onesafe.storage.proto.ForceUpgradeProtoData
import studio.lunabee.onesafe.storage.proto.PasswordGeneratorConfigProto
import studio.lunabee.onesafe.storage.utils.TransactionProvider

/**
 * Filename of the on-disk SQLCipher database. Matches the Android Hilt module's `provideMainDatabaseName`
 * so backups/exports created on one platform are recognised on the other.
 */
private const val MainDatabaseFile: String = "bc9fe798-a4f0-402e-9f5b-80339d87a041"

private const val ForceUpgradeDataStoreFile: String = "e6c59819-f0ea-4e32-bb0f-442e546bf9bd"
private const val PasswordGeneratorConfigDataStoreFile: String = "5a483983-a9c3-4385-8747-7baff8d6b29b"

private const val IconsSubDir: String = "icons"
private const val FilesSubDir: String = "files"
private const val BackupsSubDir: String = "backups"
private const val ThumbnailSubDir: String = "thumbnail"
private const val PlainFilesSubDir: String = "files"
private const val DataStoreSubDir: String = "datastore"

private fun appleDocumentsDir(): String =
    @Suppress("CAST_NEVER_SUCCEEDS")
    (NSFileManager.defaultManager.URLsForDirectory(NSDocumentDirectory, NSUserDomainMask).first() as NSURL).path!!

private fun appleCachesDir(): String =
    @Suppress("CAST_NEVER_SUCCEEDS")
    (NSFileManager.defaultManager.URLsForDirectory(NSCachesDirectory, NSUserDomainMask).first() as NSURL).path!!

private fun joinPath(base: String, vararg segments: String): String =
    segments.fold(base) { acc, seg -> if (acc.endsWith('/')) "$acc$seg" else "$acc/$seg" }

/**
 * Koin module that registers every `:local-room` (commonMain) datasource + the [MainDatabase] singleton
 * for Apple targets. Mirrors the Hilt `LocalRoomAndroidMainDatabaseModule` / `LocalRoomAndroidDatastoreModule`
 * setup on Android.
 *
 * Runtime note: the [studio.lunabee.onesafe.storage.SqlCipherDriverFactory] Apple actual is a stub that
 * throws `NotImplementedError` until the cinterop wiring lands (see
 * `.docs/room-kmp/issues/02b-apple-sqlcipher-cinterop.md`). The DI graph compiles and links, but the
 * first call to `MainDatabase.useWriterConnection { ... }` will throw at runtime.
 */
fun roomLocalDataSourceModule(
    buildNumber: Int,
) = module {
    single<CoroutineDispatcher>(named<FileDispatcher>()) { Dispatchers.Default }

    single<MainDatabasePath> {
        MainDatabasePath(Path(joinPath(appleDocumentsDir(), MainDatabaseFile)))
    }
    single<IconDir> {
        IconDir(Path(joinPath(appleDocumentsDir(), IconsSubDir)))
    }
    single<EncFilesDir> {
        EncFilesDir(Path(joinPath(appleDocumentsDir(), FilesSubDir)))
    }
    single<EncThumbnailsCacheDir> {
        EncThumbnailsCacheDir(Path(joinPath(appleCachesDir(), ThumbnailSubDir)))
    }
    single<PlainFilesCacheDir> {
        PlainFilesCacheDir(Path(joinPath(appleCachesDir(), PlainFilesSubDir)))
    }
    single<LocalBackupsDir> {
        LocalBackupsDir(Path(joinPath(appleDocumentsDir(), BackupsSubDir)))
    }
    single<LocalBackupCacheDir> {
        LocalBackupCacheDir(Path(appleCachesDir()))
    }

    single<MainDatabase> {
        val mainDatabasePath: MainDatabasePath = get()
        val databaseKeyRepository: DatabaseKeyRepository = get()
        val key: ByteArray = runBlocking { databaseKeyRepository.getKeyFlow().firstOrNull() }
            ?.raw
            ?: error(
                "DatabaseKeyRepository.getKeyFlow() returned null. The Apple Koin module currently " +
                    "expects the iOS app to set a database key before resolving MainDatabase; the wiring " +
                    "is lazy so this only fails on first access.",
            )

        SystemFileSystem.createDirectories(Path(appleDocumentsDir()))
        buildMainDatabase(
            databasePath = mainDatabasePath.value,
            passphrase = key,
        )
    }

    single<StorageManager> {
        MainDatabaseTransactionManager(
            mainDatabase = get(),
            mainDatabasePath = get(),
            dispatcher = get(named<FileDispatcher>()),
        )
    }

    factory { get<MainDatabase>().safeItemDao() }
    factory { get<MainDatabase>().safeItemRawDao() }
    factory { get<MainDatabase>().safeItemFieldDao() }
    factory { get<MainDatabase>().searchIndexDao() }
    factory { get<MainDatabase>().safeItemKeyDao() }
    factory { get<MainDatabase>().backupDao() }
    factory { get<MainDatabase>().safeDao() }
    factory { get<MainDatabase>().settingsDao() }
    factory { get<MainDatabase>().autoBackupErrorDao() }
    factory { get<MainDatabase>().safeFileDao() }
    factory { get<MainDatabase>().recentSearchDao() }

    single { TransactionProvider<MainDatabase>(get()) }

    // Bubbles + Messaging datasources are intentionally NOT bound from Kotlin on iOS.
    // The iOS app keeps its Realm-backed Swift impls (ContactRepositoryImpl,
    // SafeMessageRepositoryImpl, etc.) for existing-user data continuity + encryption-at-rest.
    // The Swift impls are passed into Koin via `bubblesDatasourceModule(...)` /
    // `messagingDatasourceModule(...)` parameters. Switching to the Kotlin Room impls would
    // require a Realm -> Room data migration + a real SQLCipher driver (issue 02b) before any
    // production Apple release.

    // Safe + safe-item datasources
    single { SafeLocalDataSourceImpl(get()) } bind SafeLocalDataSource::class
    single { SafeItemKeyLocalDataSourceImpl(get()) } bind SafeItemKeyLocalDataSource::class
    single { SafeItemFieldLocalDataSourceImpl(get(), get(), get()) } bind SafeItemFieldLocalDataSource::class
    single {
        SafeItemLocalDataSourceImpl(get(), get(), get(), get(), get(), get())
    } binds arrayOf(
        SafeItemLocalDataSource::class,
        ImportExportSafeItemLocalDataSource::class,
    )
    single { IndexWordEntryLocalDataSourceImpl(get()) } bind IndexWordEntryLocalDataSource::class
    single { RecentSearchLocalDataSourceImpl(get()) } bind RecentSearchLocalDatasource::class
    singleOf(::SafeIdMemoryDataSource) bind SafeIdCacheDataSource::class

    // File-system / backup datasources
    single {
        FileLocalDatasourceImpl(
            encFilesDir = get(),
            encThumbnailsCacheDir = get(),
            plainFilesCacheDir = get(),
            fileDispatcher = get(named<FileDispatcher>()),
            dao = get(),
            transactionProvider = get(),
        )
    } bind FileLocalDatasource::class
    single { IconLocalDataSourceImpl(get(), get(), get()) } bind IconLocalDataSource::class
    single { LocalBackupLocalDataSourceImpl(get(), get(), get()) } bind LocalBackupLocalDataSource::class
    single {
        LocalBackupFileCacheDataSource(get(), get(named<FileDispatcher>()))
    } bind LocalBackupCacheDataSource::class
    single { AutoBackupErrorLocalDataSourceImpl(get()) } bind AutoBackupErrorLocalDataSource::class
    single { CloudBackupLocalDataSourceImpl(get()) } bind CloudBackupLocalDataSource::class
    single {
        ImportExportBubblesLocalDatasourceImpl(get(), get(), get(), get(), get())
    } bind ImportExportBubblesLocalDatasource::class

    // DataStores
    single<DataStore<ForceUpgradeProtoData>> {
        DataStoreFactory.create(
            storage = OkioStorage(
                fileSystem = FileSystem.SYSTEM,
                serializer = ForceUpgradeDataSerializer,
                producePath = {
                    val dirPath = joinPath(appleDocumentsDir(), DataStoreSubDir)
                    SystemFileSystem.createDirectories(Path(dirPath))
                    joinPath(dirPath, ForceUpgradeDataStoreFile).toPath()
                },
            ),
        )
    }
    single<DataStore<PasswordGeneratorConfigProto>> {
        DataStoreFactory.create(
            storage = OkioStorage(
                fileSystem = FileSystem.SYSTEM,
                serializer = PasswordGeneratorConfigSerializer,
                producePath = {
                    val dirPath = joinPath(appleDocumentsDir(), DataStoreSubDir)
                    SystemFileSystem.createDirectories(Path(dirPath))
                    joinPath(dirPath, PasswordGeneratorConfigDataStoreFile).toPath()
                },
            ),
        )
    }

    single<Int>(named<BuildNumber>()) { buildNumber }
    single {
        ForceUpgradeLocalDatasourceImpl(
            buildNumber = get(named<BuildNumber>()),
            dataStore = get(),
            fileDispatcher = get(named<FileDispatcher>()),
        )
    } bind ForceUpgradeLocalDatasource::class
    single {
        PasswordGeneratorConfigLocalDataSourceImpl(
            dataStore = get(),
            fileDispatcher = get(named<FileDispatcher>()),
        )
    } bind PasswordGeneratorConfigLocalDataSource::class
}

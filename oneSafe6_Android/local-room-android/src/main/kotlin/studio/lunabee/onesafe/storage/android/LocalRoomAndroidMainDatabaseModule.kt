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
import kotlinx.io.files.Path
import studio.lunabee.onesafe.domain.qualifier.FileDispatcher
import studio.lunabee.onesafe.domain.qualifier.InternalDir
import studio.lunabee.onesafe.domain.repository.StorageManager
import studio.lunabee.onesafe.storage.EncFilesDir
import studio.lunabee.onesafe.storage.EncThumbnailsCacheDir
import studio.lunabee.onesafe.storage.IconDir
import studio.lunabee.onesafe.storage.LocalBackupCacheDir
import studio.lunabee.onesafe.storage.LocalBackupsDir
import studio.lunabee.onesafe.storage.MainDatabase
import studio.lunabee.onesafe.storage.MainDatabasePath
import studio.lunabee.onesafe.storage.MainDatabaseTransactionManager
import studio.lunabee.onesafe.storage.PlainFilesCacheDir
import java.io.File
import studio.lunabee.onesafe.storage.dao.AutoBackupErrorDao
import studio.lunabee.onesafe.storage.dao.BackupDao
import studio.lunabee.onesafe.storage.dao.ContactDao
import studio.lunabee.onesafe.storage.dao.ContactKeyDao
import studio.lunabee.onesafe.storage.dao.DoubleRatchetConversationDao
import studio.lunabee.onesafe.storage.dao.DoubleRatchetKeyDao
import studio.lunabee.onesafe.storage.dao.EnqueuedMessageDao
import studio.lunabee.onesafe.storage.dao.HandShakeDataDao
import studio.lunabee.onesafe.storage.dao.IndexWordEntryDao
import studio.lunabee.onesafe.storage.dao.MessageDao
import studio.lunabee.onesafe.storage.dao.RecentSearchDao
import studio.lunabee.onesafe.storage.dao.SafeDao
import studio.lunabee.onesafe.storage.dao.SafeFileDao
import studio.lunabee.onesafe.storage.dao.SafeItemDao
import studio.lunabee.onesafe.storage.dao.SafeItemFieldDao
import studio.lunabee.onesafe.storage.dao.SafeItemKeyDao
import studio.lunabee.onesafe.storage.dao.SafeItemRawDao
import studio.lunabee.onesafe.storage.dao.SentMessageDao
import studio.lunabee.onesafe.storage.dao.SettingsDao

@Module
@InstallIn(SingletonComponent::class)
object LocalRoomAndroidMainDatabaseModule {
    @Provides
    fun provideIconDir(@ApplicationContext context: Context): IconDir =
        IconDir(Path(context.filesDir.absolutePath, "icons"))

    @Provides
    fun provideEncFilesDir(@ApplicationContext context: Context): EncFilesDir =
        EncFilesDir(Path(context.filesDir.absolutePath, "files"))

    @Provides
    fun provideEncThumbnailsCacheDir(@ApplicationContext context: Context): EncThumbnailsCacheDir =
        EncThumbnailsCacheDir(Path(context.cacheDir.absolutePath, "thumbnail"))

    @Provides
    fun providePlainFilesCacheDir(@ApplicationContext context: Context): PlainFilesCacheDir =
        PlainFilesCacheDir(Path(context.cacheDir.absolutePath, "files"))

    @Provides
    fun provideLocalBackupsDir(
        @InternalDir(InternalDir.Type.Backups) backupDir: File,
    ): LocalBackupsDir = LocalBackupsDir(Path(backupDir.absolutePath))

    @Provides
    fun provideLocalBackupCacheDir(@ApplicationContext context: Context): LocalBackupCacheDir =
        LocalBackupCacheDir(Path(context.cacheDir.absolutePath))

    @Provides
    fun provideTransactionManager(
        mainDatabase: MainDatabase,
        mainDatabasePath: MainDatabasePath,
        @FileDispatcher dispatcher: CoroutineDispatcher,
    ): StorageManager = MainDatabaseTransactionManager(
        mainDatabase = mainDatabase,
        mainDatabasePath = mainDatabasePath,
        dispatcher = dispatcher,
    )

    @Provides
    fun provideSafeItemDao(mainDatabase: MainDatabase): SafeItemDao = mainDatabase.safeItemDao()

    @Provides
    fun provideSafeItemRawDao(mainDatabase: MainDatabase): SafeItemRawDao = mainDatabase.safeItemRawDao()

    @Provides
    fun provideSafeItemFieldDao(mainDatabase: MainDatabase): SafeItemFieldDao = mainDatabase.safeItemFieldDao()

    @Provides
    fun provideSearchIndexDao(mainDatabase: MainDatabase): IndexWordEntryDao = mainDatabase.searchIndexDao()

    @Provides
    fun provideSafeItemKeyDao(mainDatabase: MainDatabase): SafeItemKeyDao = mainDatabase.safeItemKeyDao()

    @Provides
    fun provideContactDao(mainDatabase: MainDatabase): ContactDao = mainDatabase.contactDao()

    @Provides
    fun provideContactKeyDao(mainDatabase: MainDatabase): ContactKeyDao = mainDatabase.contactKeyDao()

    @Provides
    fun provideMessageDao(mainDatabase: MainDatabase): MessageDao = mainDatabase.messageDao()

    @Provides
    fun provideEnqueuedMessageDao(mainDatabase: MainDatabase): EnqueuedMessageDao = mainDatabase.enqueuedMessageDao()

    @Provides
    fun provideMessageKeyDao(mainDatabase: MainDatabase): DoubleRatchetKeyDao = mainDatabase.doubleRatchetKeyDao()

    @Provides
    fun provideConversationDao(mainDatabase: MainDatabase): DoubleRatchetConversationDao = mainDatabase
        .doubleRatchetConversationDao()

    @Provides
    fun provideHandShakeDataDao(mainDatabase: MainDatabase): HandShakeDataDao = mainDatabase.handShakeDataDao()

    @Provides
    fun provideSentMessageDao(mainDatabase: MainDatabase): SentMessageDao = mainDatabase.sentMessageDao()

    @Provides
    fun provideBackupDao(mainDatabase: MainDatabase): BackupDao = mainDatabase.backupDao()

    @Provides
    fun provideSafeDao(mainDatabase: MainDatabase): SafeDao = mainDatabase.safeDao()

    @Provides
    fun provideSettingsDao(mainDatabase: MainDatabase): SettingsDao = mainDatabase.settingsDao()

    @Provides
    fun provideAutoBackupErrorDao(mainDatabase: MainDatabase): AutoBackupErrorDao = mainDatabase.autoBackupErrorDao()

    @Provides
    fun provideSafeFileDao(mainDatabase: MainDatabase): SafeFileDao = mainDatabase.safeFileDao()

    @Provides
    fun provideRecentSearchDao(mainDatabase: MainDatabase): RecentSearchDao = mainDatabase.recentSearchDao()
}

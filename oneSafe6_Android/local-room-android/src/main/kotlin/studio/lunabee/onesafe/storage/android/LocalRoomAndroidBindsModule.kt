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

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import studio.lunabee.bubbles.repository.datasource.ContactKeyLocalDataSource
import studio.lunabee.bubbles.repository.datasource.ContactLocalDataSource
import studio.lunabee.importexport.datasource.AutoBackupErrorLocalDataSource
import studio.lunabee.importexport.datasource.AutoBackupSettingsDataSource
import studio.lunabee.importexport.datasource.CloudBackupLocalDataSource
import studio.lunabee.importexport.datasource.ImportExportBubblesLocalDatasource
import studio.lunabee.importexport.datasource.ImportExportSafeItemLocalDataSource
import studio.lunabee.importexport.datasource.LocalBackupCacheDataSource
import studio.lunabee.importexport.datasource.LocalBackupLocalDataSource
import studio.lunabee.messaging.repository.datasource.ConversationLocalDatasource
import studio.lunabee.messaging.repository.datasource.DoubleRatchetKeyLocalDatasource
import studio.lunabee.messaging.repository.datasource.EnqueuedMessageLocalDataSource
import studio.lunabee.messaging.repository.datasource.HandShakeDataLocalDatasource
import studio.lunabee.messaging.repository.datasource.MessageLocalDataSource
import studio.lunabee.messaging.repository.datasource.MessagePagingLocalDataSource
import studio.lunabee.messaging.repository.datasource.SentMessageLocalDatasource
import studio.lunabee.onesafe.importexport.data.GoogleDriveEnginePreferencesDatasource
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
import studio.lunabee.onesafe.storage.datasource.AutoBackupErrorLocalDataSourceImpl
import studio.lunabee.onesafe.storage.datasource.CloudBackupLocalDataSourceImpl
import studio.lunabee.onesafe.storage.datasource.ContactKeyLocalDataSourceImpl
import studio.lunabee.onesafe.storage.datasource.ContactLocalDataSourceImpl
import studio.lunabee.onesafe.storage.datasource.ConversationLocalDatasourceImpl
import studio.lunabee.onesafe.storage.datasource.DoubleRatchetKeyLocalDatasourceImpl
import studio.lunabee.onesafe.storage.datasource.EnqueuedMessageLocalDataSourceImpl
import studio.lunabee.onesafe.storage.datasource.FileLocalDatasourceImpl
import studio.lunabee.onesafe.storage.datasource.ForceUpgradeLocalDatasourceImpl
import studio.lunabee.onesafe.storage.datasource.HandShakeDataLocalDatasourceImpl
import studio.lunabee.onesafe.storage.datasource.IconLocalDataSourceImpl
import studio.lunabee.onesafe.storage.datasource.ImportExportBubblesLocalDatasourceImpl
import studio.lunabee.onesafe.storage.datasource.IndexWordEntryLocalDataSourceImpl
import studio.lunabee.onesafe.storage.datasource.LocalBackupFileCacheDataSource
import studio.lunabee.onesafe.storage.datasource.LocalBackupLocalDataSourceImpl
import studio.lunabee.onesafe.storage.datasource.MessageLocalDataSourceImpl
import studio.lunabee.onesafe.storage.datasource.PasswordGeneratorConfigLocalDataSourceImpl
import studio.lunabee.onesafe.storage.datasource.RecentSearchLocalDataSourceImpl
import studio.lunabee.onesafe.storage.datasource.SafeIdMemoryDataSource
import studio.lunabee.onesafe.storage.datasource.SafeItemFieldLocalDataSourceImpl
import studio.lunabee.onesafe.storage.datasource.SafeItemKeyLocalDataSourceImpl
import studio.lunabee.onesafe.storage.datasource.SafeItemLocalDataSourceImpl
import studio.lunabee.onesafe.storage.datasource.SafeLocalDataSourceImpl
import studio.lunabee.onesafe.storage.datasource.SentMessageLocalDatasourceImpl
import studio.lunabee.onesafe.storage.datasource.SettingsLocalDataSource

@Module
@InstallIn(SingletonComponent::class)
interface LocalRoomAndroidBindsModule {
    @Binds
    fun bindSafeItemLocalDataSource(safeItemLocalDataSourceImpl: SafeItemLocalDataSourceImpl): SafeItemLocalDataSource

    @Binds
    fun bindSafeItemKeyLocalDataSource(safeItemKeyLocalDataSourceImpl: SafeItemKeyLocalDataSourceImpl): SafeItemKeyLocalDataSource

    @Binds
    fun bindSafeItemFieldLocalDataSource(
        safeItemFieldLocalDataSourceImpl: SafeItemFieldLocalDataSourceImpl,
    ): SafeItemFieldLocalDataSource

    @Binds
    fun bindIconLocalDataSource(iconLocalDataSourceImpl: IconLocalDataSourceImpl): IconLocalDataSource

    @Binds
    fun bindFileLocalDataSource(fileLocalDatasource: FileLocalDatasourceImpl): FileLocalDatasource

    @Binds
    fun bindIndexWordEntryLocalDataSource(
        indexWordEntryLocalDataSourceImpl: IndexWordEntryLocalDataSourceImpl,
    ): IndexWordEntryLocalDataSource

    @Binds
    fun bindImportExportBubblesLocalDataSource(
        importExportBubblesLocalDatasourceImpl: ImportExportBubblesLocalDatasourceImpl,
    ): ImportExportBubblesLocalDatasource

    @Binds
    fun bindForceUpgradeLocalDatasource(
        forceUpgradeLocalDatasourceImpl: ForceUpgradeLocalDatasourceImpl,
    ): ForceUpgradeLocalDatasource

    @Binds
    fun bindRecentSearchLocalDatasource(
        recentSearchLocalDataSourceImpl: RecentSearchLocalDataSourceImpl,
    ): RecentSearchLocalDatasource

    @Binds
    fun bindPasswordGeneratorConfigLocalDatasource(
        passwordGeneratorConfigLocalDataSourceImpl: PasswordGeneratorConfigLocalDataSourceImpl,
    ): PasswordGeneratorConfigLocalDataSource

    @Binds
    fun bindContactLocalDataSource(
        bindContactLocalDataSourceImpl: ContactLocalDataSourceImpl,
    ): ContactLocalDataSource

    @Binds
    fun bindContactKeyLocalDataSource(
        bindContactKeyLocalDataSourceImpl: ContactKeyLocalDataSourceImpl,
    ): ContactKeyLocalDataSource

    @Binds
    fun bindMessageLocalDataSource(
        bindBubblesMessageLocalDataSourceImpl: MessageLocalDataSourceImpl,
    ): MessageLocalDataSource

    @Binds
    fun bindMessagePagingLocalDataSource(
        bindBubblesMessagePagingLocalDataSourceImpl: MessageLocalDataSourceImpl,
    ): MessagePagingLocalDataSource

    @Binds
    fun bindSentMessageLocalDataSource(
        bindSentBubblesMessageLocalDataSourceImpl: SentMessageLocalDatasourceImpl,
    ): SentMessageLocalDatasource

    @Binds
    fun bindEnqueuedMessageLocalDataSource(
        enqueuedMessageLocalDataSourceImpl: EnqueuedMessageLocalDataSourceImpl,
    ): EnqueuedMessageLocalDataSource

    @Binds
    fun bindBackupLocalDataSource(
        backupMessageLocalDataSourceImpl: LocalBackupLocalDataSourceImpl,
    ): LocalBackupLocalDataSource

    @Binds
    fun bindLocalBackupCacheDataSource(
        backupMessageLocalDataSourceImpl: LocalBackupFileCacheDataSource,
    ): LocalBackupCacheDataSource

    @Binds
    fun bindCloudBackupLocalDataSource(
        cloudBackupLocalDataSourceImpl: CloudBackupLocalDataSourceImpl,
    ): CloudBackupLocalDataSource

    @Binds
    fun bindsHandShakeDataLocalDatasource(handShakeDataLocalDatasourceImpl: HandShakeDataLocalDatasourceImpl): HandShakeDataLocalDatasource

    @Binds
    fun bindsConversationLocalDatasource(conversationLocalDatasourceImpl: ConversationLocalDatasourceImpl): ConversationLocalDatasource

    @Binds
    fun bindsDoubleRatchetKeyLocalDatasource(
        doubleRatchetKeyLocalDatasourceImpl: DoubleRatchetKeyLocalDatasourceImpl,
    ): DoubleRatchetKeyLocalDatasource

    @Binds
    fun bindAutoBackupErrorDataSource(
        autoBackupErrorDataSource: AutoBackupErrorLocalDataSourceImpl,
    ): AutoBackupErrorLocalDataSource

    @Binds
    fun bindImportExportSafeItemLocalDataSource(
        importExportSafeItemLocalDataSource: SafeItemLocalDataSourceImpl,
    ): ImportExportSafeItemLocalDataSource

    @Binds
    fun bindSafeLocalDataSource(
        safeDatabaseDataSource: SafeLocalDataSourceImpl,
    ): SafeLocalDataSource

    @Binds
    fun bindSafeCacheDataSource(
        safeMemoryDataSource: SafeIdMemoryDataSource,
    ): SafeIdCacheDataSource

    @Binds
    fun bindAutoBackupSettingsDataSource(
        settingsLocalDataSource: SettingsLocalDataSource,
    ): AutoBackupSettingsDataSource

    @Binds
    fun bindGoogleDriveEnginePreferencesDatasource(
        settingsLocalDataSource: SettingsLocalDataSource,
    ): GoogleDriveEnginePreferencesDatasource
}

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

import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import studio.lunabee.messaging.repository.datasource.MessageQueueLocalDatasource
import studio.lunabee.onesafe.domain.qualifier.DatabaseName
import studio.lunabee.onesafe.storage.datasource.MessageQueueLocalDatasourceImpl

@Module
@InstallIn(SingletonComponent::class)
interface StorageModule {
    @Binds
    fun bindsMessageQueueLocalDatasource(
        messageQueueLocalDatasourceImpl: MessageQueueLocalDatasourceImpl,
    ): MessageQueueLocalDatasource
}

@Module
@InstallIn(SingletonComponent::class)
object DatabaseNameModule {
    @Provides
    @DatabaseName(DatabaseName.Type.Main)
    fun provideMainDatabaseName(): String = "bc9fe798-a4f0-402e-9f5b-80339d87a041"

    @Provides
    @DatabaseName(DatabaseName.Type.CipherTemp)
    fun provideCipherTempDatabaseName(): String = "c0308558-69cc-49ee-a096-fbbf0da408c1"
}

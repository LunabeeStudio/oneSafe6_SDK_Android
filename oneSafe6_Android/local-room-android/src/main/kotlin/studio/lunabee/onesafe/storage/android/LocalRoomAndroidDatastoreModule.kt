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
import androidx.datastore.core.DataStore
import androidx.datastore.core.DataStoreFactory
import androidx.datastore.core.okio.OkioStorage
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import okio.FileSystem
import okio.Path.Companion.toOkioPath
import studio.lunabee.onesafe.storage.datastore.ForceUpgradeDataSerializer
import studio.lunabee.onesafe.storage.datastore.PasswordGeneratorConfigSerializer
import studio.lunabee.onesafe.storage.proto.ForceUpgradeProtoData
import studio.lunabee.onesafe.storage.proto.PasswordGeneratorConfigProto
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object LocalRoomAndroidAppMaintenanceDatastoreModule {

    private const val DatastoreFile: String = "e6c59819-f0ea-4e32-bb0f-442e546bf9bd"

    @Provides
    @Singleton
    fun provideDatastore(@ApplicationContext context: Context): DataStore<ForceUpgradeProtoData> =
        DataStoreFactory.create(
            storage = OkioStorage(
                fileSystem = FileSystem.SYSTEM,
                serializer = ForceUpgradeDataSerializer,
                producePath = { java.io.File(context.filesDir, "datastore/$DatastoreFile").toOkioPath() },
            ),
        )
}

@Module
@InstallIn(SingletonComponent::class)
object LocalRoomAndroidPasswordGeneratorConfigDatastoreModule {

    private const val DatastoreFile: String = "5a483983-a9c3-4385-8747-7baff8d6b29b"

    @Provides
    @Singleton
    fun provideDatastore(@ApplicationContext context: Context): DataStore<PasswordGeneratorConfigProto> =
        DataStoreFactory.create(
            storage = OkioStorage(
                fileSystem = FileSystem.SYSTEM,
                serializer = PasswordGeneratorConfigSerializer,
                producePath = { java.io.File(context.filesDir, "datastore/$DatastoreFile").toOkioPath() },
            ),
        )
}

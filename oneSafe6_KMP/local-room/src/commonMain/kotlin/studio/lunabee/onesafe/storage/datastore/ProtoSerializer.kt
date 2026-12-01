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
 *
 * Created by Lunabee Studio / Date - 11/22/2023 - for the oneSafe6 SDK.
 * Last modified 11/22/23, 3:22 PM
 */

package studio.lunabee.onesafe.storage.datastore

import androidx.datastore.core.okio.OkioSerializer
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.protobuf.ProtoBuf
import kotlinx.serialization.serializer
import okio.BufferedSink
import okio.BufferedSource
import kotlin.reflect.KType
import kotlin.reflect.typeOf

/**
 * Generic [OkioSerializer] for protobuf serialization via kotlinx-serialization.
 */
@OptIn(ExperimentalSerializationApi::class)
class ProtoSerializer<T : Any> @PublishedApi internal constructor(
    override val defaultValue: T,
    private val type: KType,
) : OkioSerializer<T> {

    override suspend fun readFrom(source: BufferedSource): T {
        @Suppress("UNCHECKED_CAST")
        return ProtoBuf.decodeFromByteArray(
            ProtoBuf.serializersModule.serializer(type),
            source.readByteArray(),
        ) as T
    }

    override suspend fun writeTo(t: T, sink: BufferedSink) {
        sink.write(
            ProtoBuf.encodeToByteArray(
                serializer = ProtoBuf.serializersModule.serializer(type),
                value = t,
            ),
        )
    }

    companion object {
        inline fun <reified T : Any> create(default: T): ProtoSerializer<T> =
            ProtoSerializer(default, typeOf<T>())
    }
}

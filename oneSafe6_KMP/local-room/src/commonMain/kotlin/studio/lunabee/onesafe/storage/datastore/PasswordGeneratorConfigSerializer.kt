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

package studio.lunabee.onesafe.storage.datastore

import androidx.datastore.core.okio.OkioSerializer
import okio.BufferedSink
import okio.BufferedSource
import okio.IOException
import studio.lunabee.onesafe.error.OSStorageError
import studio.lunabee.onesafe.storage.proto.PasswordGeneratorConfigProto

object PasswordGeneratorConfigSerializer : OkioSerializer<PasswordGeneratorConfigProto> {
    override val defaultValue: PasswordGeneratorConfigProto = PasswordGeneratorConfigProto()

    override suspend fun readFrom(source: BufferedSource): PasswordGeneratorConfigProto {
        try {
            return PasswordGeneratorConfigProto.ADAPTER.decode(source)
        } catch (exception: IOException) {
            throw OSStorageError(OSStorageError.Code.PROTO_DATASTORE_READ_ERROR, cause = exception)
        }
    }

    override suspend fun writeTo(t: PasswordGeneratorConfigProto, sink: BufferedSink) {
        PasswordGeneratorConfigProto.ADAPTER.encode(sink, t)
    }
}

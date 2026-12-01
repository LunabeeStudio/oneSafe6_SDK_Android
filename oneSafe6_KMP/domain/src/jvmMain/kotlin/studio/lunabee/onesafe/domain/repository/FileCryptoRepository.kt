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

package studio.lunabee.onesafe.domain.repository

import studio.lunabee.onesafe.domain.model.safeitem.SafeItemKey
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import kotlin.reflect.KClass

/**
 * File / stream-bound crypto operations. Split out of [MainCryptoRepository] so the latter
 * stays free of `java.io.File` / `InputStream` / `OutputStream` and can live in `commonMain`.
 */
interface FileCryptoRepository {
    suspend fun <Data : Any> decrypt(file: File, key: SafeItemKey, clazz: KClass<Data>, mapper: (ByteArray.() -> Data)? = null): Data

    suspend fun getDecryptStream(cipherFile: File, key: SafeItemKey): InputStream

    suspend fun getEncryptStream(cipherFile: File, key: SafeItemKey): OutputStream

    suspend fun getFileEditionEncryptStream(plainFile: File): OutputStream

    suspend fun getFileEditionDecryptStream(encFile: File): InputStream

    suspend fun encrypt(outputStream: OutputStream, key: ByteArray): OutputStream
}

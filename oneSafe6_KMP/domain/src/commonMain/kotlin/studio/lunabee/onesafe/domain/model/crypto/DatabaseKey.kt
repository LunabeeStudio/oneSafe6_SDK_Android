/*
 * Copyright (c) 2024 Lunabee Studio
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

package studio.lunabee.onesafe.domain.model.crypto

import studio.lunabee.onesafe.randomize
import studio.lunabee.onesafe.error.OSDomainError
import kotlin.jvm.JvmInline

@JvmInline
value class DatabaseKey(val raw: ByteArray) : AutoCloseable {

    constructor(key: String) : this(fromString(key))

    init {
        check(raw.size == DatabaseKeyByteSize)
    }

    fun asCharArray(): CharArray {
        val hexChars = CharArray(raw.size * 2)
        raw.indices.forEach { idx ->
            val value = raw[idx].toInt() and 0xFF
            hexChars[idx * 2] = HexChars[value ushr 4]
            hexChars[idx * 2 + 1] = HexChars[value and 0x0F]
        }
        return hexChars
    }

    override fun close() {
        raw.randomize()
    }

    companion object {
        private val HexChars = "0123456789ABCDEF".toCharArray()

        const val DatabaseKeyByteSize: Int = 32
        const val HexPrefix: String = "0x"

        private fun fromString(key: String): ByteArray {
            val rawString = key
                .removePrefix(HexPrefix)
                .replace(" ", "")
            return try {
                rawString
                    .chunked(2)
                    .map { it.toInt(16).toByte() }
                    .toByteArray()
                    .also {
                        if (it.size != DatabaseKeyByteSize) {
                            throw OSDomainError(code = OSDomainError.Code.DATABASE_KEY_BAD_FORMAT)
                        }
                    }
            } catch (e: NumberFormatException) {
                throw OSDomainError(code = OSDomainError.Code.DATABASE_KEY_BAD_FORMAT, cause = e)
            }
        }
    }
}

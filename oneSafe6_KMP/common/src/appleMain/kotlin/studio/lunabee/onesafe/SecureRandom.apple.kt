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

package studio.lunabee.onesafe

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.convert
import kotlinx.cinterop.usePinned
import platform.Security.SecRandomCopyBytes
import platform.Security.errSecSuccess
import platform.Security.kSecRandomDefault

/**
 * Apple [SecureRandom] backed by `SecRandomCopyBytes(kSecRandomDefault, …)`.
 *
 * @param fillRandom fills the array with random bytes and returns the `OSStatus` of the call. Only overridden by tests.
 */
actual class SecureRandom internal constructor(
    private val fillRandom: (ByteArray) -> Int,
) {
    actual constructor() : this(::secRandomCopyBytes)

    actual fun nextBytes(data: ByteArray) {
        val status = fillRandom(data)
        check(status == errSecSuccess) { "SecRandomCopyBytes failed with OSStatus $status" }
    }

    actual fun nextInt(min: Int, max: Int): Int {
        require(max > min) { "max ($max) must be greater than min ($min)" }
        // Wrapping subtraction gives the exact range size, even above Int.MAX_VALUE.
        val bound = (max - min).toUInt()
        // Reject the lowest 2^32 % bound draws so the accepted span is a multiple of bound (no modulo bias).
        val threshold = (0u - bound) % bound
        var draw: UInt
        do {
            draw = nextUInt()
        } while (draw < threshold)
        return min + (draw % bound).toInt()
    }

    private fun nextUInt(): UInt {
        val bytes = ByteArray(UInt.SIZE_BYTES)
        nextBytes(bytes)
        return bytes.fold(0u) { acc, byte -> (acc shl Byte.SIZE_BITS) or byte.toUByte().toUInt() }
    }
}

@OptIn(ExperimentalForeignApi::class)
private fun secRandomCopyBytes(data: ByteArray): Int {
    if (data.isEmpty()) return errSecSuccess
    return data.usePinned { pinned ->
        SecRandomCopyBytes(kSecRandomDefault, data.size.convert(), pinned.addressOf(0))
    }
}

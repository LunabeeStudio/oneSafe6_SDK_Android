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

import platform.Security.errSecParam
import platform.Security.errSecSuccess
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

/**
 * Drives the Apple [SecureRandom] with a scripted OS source to pin the fail-closed and no-modulo-bias guarantees.
 */
class SecureRandomAppleTest {

    @Test
    fun nextBytes_os_failure_throws_test() {
        val secureRandom = SecureRandom { errSecParam }

        assertFailsWith<IllegalStateException> { secureRandom.nextBytes(ByteArray(16)) }
    }

    @Test
    fun nextInt_os_failure_throws_test() {
        val secureRandom = SecureRandom { errSecParam }

        assertFailsWith<IllegalStateException> { secureRandom.nextInt(0, 10) }
    }

    @Test
    fun nextInt_rejects_biased_draws_test() {
        // Range size 2^31 + 1, so 2^32 % size = 2^31 - 1: draws below 0x7FFF_FFFF fall in the biased zone.
        val osRandom = ScriptedOsRandom(listOf(0u, 0x7FFF_FFFEu, 0x7FFF_FFFFu))

        val value = SecureRandom(osRandom::fill).nextInt(Int.MIN_VALUE, 1)

        assertEquals(Int.MIN_VALUE + 0x7FFF_FFFF, value)
        assertTrue(osRandom.isExhausted)
    }

    @Test
    fun nextInt_full_int_range_test() {
        // Range size 2^32 - 1, so only the draw 0 is rejected.
        val osRandom = ScriptedOsRandom(listOf(0u, UInt.MAX_VALUE - 1u))

        val value = SecureRandom(osRandom::fill).nextInt(Int.MIN_VALUE, Int.MAX_VALUE)

        assertEquals(Int.MAX_VALUE - 1, value)
        assertTrue(osRandom.isExhausted)
    }

    /**
     * Writes each scripted [UInt] big-endian into the 4-byte buffer requested by [SecureRandom.nextInt].
     */
    private class ScriptedOsRandom(draws: List<UInt>) {
        private val remaining = ArrayDeque(draws)
        val isExhausted: Boolean get() = remaining.isEmpty()

        fun fill(data: ByteArray): Int {
            val draw = remaining.removeFirst()
            data.indices.forEach { index ->
                data[index] = (draw shr (Byte.SIZE_BITS * (data.lastIndex - index))).toByte()
            }
            return errSecSuccess
        }
    }
}

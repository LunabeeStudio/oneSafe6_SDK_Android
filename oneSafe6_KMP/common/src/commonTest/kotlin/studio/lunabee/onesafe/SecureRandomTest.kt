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

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SecureRandomTest {

    private val secureRandom = SecureRandom()

    @Test
    fun nextBytes_fills_array_test() {
        val first = ByteArray(32)
        val second = ByteArray(32)

        secureRandom.nextBytes(first)
        secureRandom.nextBytes(second)

        assertFalse(first.all { it == 0.toByte() })
        assertFalse(first.contentEquals(second))
    }

    @Test
    fun nextBytes_empty_array_test() {
        val data = ByteArray(0)

        secureRandom.nextBytes(data)

        assertTrue(data.isEmpty())
    }

    @Test
    fun nextInt_stays_in_range_test() {
        val values = List(10_000) { secureRandom.nextInt(-3, 4) }

        assertTrue(values.all { it in -3..3 }, "Out of range: ${values.filterNot { it in -3..3 }}")
        assertEquals((-3..3).toSet(), values.toSet())
    }

    @Test
    fun nextInt_single_value_range_test() {
        val value = secureRandom.nextInt(42, 43)

        assertEquals(42, value)
    }

    @Test
    fun nextInt_empty_range_throws_test() {
        assertFailsWith<IllegalArgumentException> { secureRandom.nextInt(5, 5) }
        assertFailsWith<IllegalArgumentException> { secureRandom.nextInt(6, 5) }
    }

    @Test
    fun nextInt_is_uniform_test() {
        val buckets = IntArray(10)

        repeat(100_000) { buckets[secureRandom.nextInt(0, 10)]++ }

        // 10_000 expected per bucket with σ ≈ 95: a ±1_000 tolerance (> 10σ) never trips on a uniform generator.
        assertTrue(buckets.all { it in 9_000..11_000 }, "Non-uniform buckets: ${buckets.toList()}")
    }
}

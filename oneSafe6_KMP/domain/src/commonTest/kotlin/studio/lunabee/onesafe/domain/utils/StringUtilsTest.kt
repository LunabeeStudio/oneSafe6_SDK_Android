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

package studio.lunabee.onesafe.domain.utils

import studio.lunabee.onesafe.domain.usecase.search.SearchStringUtils
import kotlin.test.Test
import kotlin.test.assertContentEquals

class StringUtilsTest {
    @Test
    fun getListStringSearch_test() {
        val tests = listOf(
            "aaa bbb" to listOf("aaa", "bbb"),
            "aaa b" to listOf("aaa"),
            "   äÔñQ ,,  " to listOf("aonq"),
            "aaa,bbb" to listOf("aaa", "bbb"),
        )
        tests.forEach { (source, expected) ->
            val actual = SearchStringUtils.getListStringSearch(source)
            assertContentEquals(expected = expected, actual = actual, source)
        }
    }
}

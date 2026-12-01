/*
 * Copyright (c) 2026-2026 Lunabee Studio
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
 * Created by Lunabee Studio / Date - 11/11/2026 - for the oneSafe6 SDK.
 * Last modified 11/11/26, 10:00 AM
 */

package studio.lunabee.onesafe.test

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.printToString

/**
 * Run [block], and print the compose tree to the test stdout (JUnit XML) if it throws.
 */
@OptIn(ExperimentalTestApi::class)
internal fun <T : ComposeUiTest> T.runPrintingComposeTreeOnFailure(block: T.() -> Unit) {
    try {
        block()
    } catch (e: Throwable) {
        runCatching { printComposeTree(e) }
        throw e
    }
}

@OptIn(ExperimentalTestApi::class)
private fun ComposeUiTest.printComposeTree(failure: Throwable) {
    val roots = onAllNodes(isRoot())
    val tree = roots.fetchSemanticsNodes().indices.joinToString(separator = "\n") { index ->
        "Root #$index\n${roots[index].printToString()}"
    }
    println("ON_FAILURE ${failure.javaClass.simpleName}: compose tree\n$tree")
}

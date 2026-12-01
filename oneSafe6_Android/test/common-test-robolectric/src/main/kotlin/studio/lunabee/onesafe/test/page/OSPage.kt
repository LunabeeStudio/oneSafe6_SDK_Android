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
 * Created by Lunabee Studio / Date - 11/10/2026 - for the oneSafe6 SDK.
 * Last modified 11/10/26, 10:00 AM
 */

package studio.lunabee.onesafe.test.page

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import androidx.activity.ComponentActivity
import androidx.annotation.PluralsRes
import androidx.annotation.StringRes
import androidx.compose.ui.test.AndroidComposeUiTest
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.TouchInjectionScope
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.test.core.app.ApplicationProvider
import androidx.test.espresso.Espresso
import org.robolectric.shadows.ShadowLooper

/**
 * Longest a test waits for the UI to reach an observed state.
 */
const val WaitTimeoutMillis: Long = 10_000L

/**
 * [ComposeUiTest.waitUntil] does not run what other threads posted to the main looper (a coroutine resuming on Main after a
 * background hop), so the looper is drained before each check.
 */
@OptIn(ExperimentalTestApi::class)
fun ComposeUiTest.awaitUntil(description: String, condition: () -> Boolean) {
    waitUntil(conditionDescription = description, timeoutMillis = WaitTimeoutMillis) {
        ShadowLooper.idleMainLooper()
        condition()
    }
}

/**
 * Base of every page object: one page drives one screen through [ui]. Finders and waits live here and in the pages,
 * never in the test bodies. Waits observe the UI (a node shown or gone) and give up after [WaitTimeoutMillis].
 */
@OptIn(ExperimentalTestApi::class)
abstract class OSPage(protected val ui: ComposeUiTest) {

    protected val targetContext: Context
        get() = ApplicationProvider.getApplicationContext()

    protected fun string(@StringRes id: Int, vararg args: Any): String = targetContext.getString(id, *args)

    protected fun quantityString(@PluralsRes id: Int, quantity: Int, vararg args: Any): String = targetContext.resources
        .getQuantityString(id, quantity, *args)

    protected fun SemanticsMatcher.await(useUnmergedTree: Boolean = false): SemanticsNodeInteraction {
        awaitCount(this, useUnmergedTree) { it == 1 }
        return ui.onNode(this, useUnmergedTree)
    }

    protected fun SemanticsMatcher.awaitAtLeastOne(useUnmergedTree: Boolean = false) {
        awaitCount(this, useUnmergedTree) { it >= 1 }
    }

    protected fun SemanticsMatcher.awaitGone(useUnmergedTree: Boolean = false) {
        awaitCount(this, useUnmergedTree) { it == 0 }
    }

    protected fun SemanticsMatcher.awaitCount(expected: Int, useUnmergedTree: Boolean = false) {
        awaitCount(this, useUnmergedTree) { it == expected }
    }

    private fun awaitCount(matcher: SemanticsMatcher, useUnmergedTree: Boolean, isExpected: (Int) -> Boolean) {
        ui.awaitUntil("nodes matching ${matcher.description}") {
            isExpected(ui.onAllNodes(matcher, useUnmergedTree).fetchSemanticsNodes().size)
        }
    }

    protected fun awaitTag(tag: String): SemanticsNodeInteraction = hasTestTag(tag).await()

    protected fun awaitTagGone(tag: String) {
        hasTestTag(tag).awaitGone()
    }

    protected fun clickTag(tag: String) {
        awaitTag(tag).performClick()
    }

    protected fun scrollAndClickTag(tag: String) {
        awaitTag(tag).performScrollTo().performClick()
    }

    protected fun typeInTag(tag: String, text: String) {
        awaitTag(tag).performTextInput(text)
    }

    protected fun textMatcher(@StringRes id: Int, vararg args: Any, substring: Boolean = false): SemanticsMatcher =
        plainTextMatcher(string(id, *args), substring)

    /**
     * Emoji glyphs do not reach the semantics text under Robolectric: a text holding some is matched on its longest part
     * between emojis.
     */
    protected fun plainTextMatcher(text: String, substring: Boolean = false): SemanticsMatcher {
        val parts = text.split(EmojiRegex)
        return if (parts.size == 1) {
            hasText(text, substring = substring)
        } else {
            hasText(parts.maxBy { it.length }.trim(), substring = true)
        }
    }

    protected fun awaitText(@StringRes id: Int, vararg args: Any, substring: Boolean = false): SemanticsNodeInteraction =
        textMatcher(id, *args, substring = substring).await()

    protected fun awaitTextGone(@StringRes id: Int, vararg args: Any, substring: Boolean = false) {
        textMatcher(id, *args, substring = substring).awaitGone()
    }

    protected fun clickText(@StringRes id: Int, vararg args: Any, scroll: Boolean = false) {
        val node = awaitText(id, *args)
        (if (scroll) node.performScrollTo() else node).performClick()
    }

    protected fun awaitContentDescription(@StringRes id: Int): SemanticsNodeInteraction = hasContentDescription(string(id)).await()

    protected fun clickContentDescription(@StringRes id: Int) {
        awaitContentDescription(id).performClick()
    }

    /**
     * Lazy content below the viewport only exists once its data is loaded: scroll again until the text is reached.
     */
    protected fun scrollTagToText(tag: String, @StringRes id: Int) {
        val target = textMatcher(id)
        ui.awaitUntil("${target.description} reachable by scrolling $tag") {
            try {
                ui.onNode(hasTestTag(tag)).performScrollToNode(target)
                true
            } catch (_: AssertionError) {
                false
            }
        }
    }

    protected fun touchTag(tag: String, block: TouchInjectionScope.() -> Unit) {
        awaitTag(tag).performTouchInput(block)
    }

    /**
     * Same effect as the system back gesture: the key event goes to the focused window, a dialog or a sheet included.
     */
    protected fun pressBack() {
        Espresso.pressBack()
        ui.waitForIdle()
    }

    /**
     * Back from the root destination: the activity finishes.
     */
    protected fun pressBackAndAssertExit() {
        val activity: ComponentActivity = checkNotNull((ui as AndroidComposeUiTest<*>).activity)
        ui.runOnUiThread { activity.onBackPressedDispatcher.onBackPressed() }
        ui.awaitUntil("activity finishing") { activity.isFinishing }
    }

    /**
     * Robolectric never draws a window by itself, and a node that reacts to its first draw (an async image asks its size there)
     * stays idle until one is forced.
     */
    protected fun drawWindow() {
        val activity: ComponentActivity = checkNotNull((ui as AndroidComposeUiTest<*>).activity)
        ui.waitForIdle()
        ui.runOnUiThread {
            val view: View = activity.window.decorView
            view.draw(Canvas(Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)))
        }
    }

    protected companion object {
        private val EmojiRegex: Regex = Regex("[\\x{1F000}-\\x{1FFFF}\\u2190-\\u2BFF\\uFE0F\\u200D]+")
    }
}

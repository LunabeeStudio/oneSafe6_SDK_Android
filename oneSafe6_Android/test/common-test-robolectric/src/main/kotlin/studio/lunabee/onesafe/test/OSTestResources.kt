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

import android.content.Context
import androidx.annotation.PluralsRes
import androidx.annotation.StringRes
import androidx.test.core.app.ApplicationProvider

/**
 * Resources shared by every Robolectric base class.
 */
interface OSTestResources {
    val targetContext: Context
        get() = ApplicationProvider.getApplicationContext()

    fun getString(@StringRes id: Int, vararg args: Any): String = targetContext.getString(id, *args)

    fun getQuantityString(@PluralsRes id: Int, quantity: Int, vararg args: Any): String = targetContext.resources
        .getQuantityString(id, quantity, *args)
}

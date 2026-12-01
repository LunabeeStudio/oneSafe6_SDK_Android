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

import com.android.build.api.dsl.TestOptions

object ManagedDevices {
    const val Pixel6Api36: String = "pixel6Api36"
}

/**
 * Declares the Gradle Managed Device used by `allManagedDeviceTests`, and disables animations for every instrumented
 * test run of the module (managed or connected device).
 */
fun TestOptions.setupManagedDevices() {
    animationsDisabled = true
    managedDevices.localDevices.maybeCreate(ManagedDevices.Pixel6Api36).apply {
        device = "Pixel 6"
        apiLevel = 36
        // ATD image: headless, boots faster. Switch to "aosp" by hand if no ATD image exists for the host ABI.
        systemImageSource = "aosp-atd"
    }
}

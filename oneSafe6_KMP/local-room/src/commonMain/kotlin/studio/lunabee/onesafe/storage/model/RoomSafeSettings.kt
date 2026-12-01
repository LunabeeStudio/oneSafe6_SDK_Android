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
 *
 * Created by Lunabee Studio / Date - 6/19/2024 - for the oneSafe6 SDK.
 * Last modified 6/19/24, 10:54 AM
 */

package studio.lunabee.onesafe.storage.model

import androidx.room.ColumnInfo
import androidx.room.Embedded
import studio.lunabee.onesafe.domain.model.camera.CameraSystem
import studio.lunabee.onesafe.domain.model.safe.SafeSettings
import studio.lunabee.onesafe.domain.model.safeitem.ItemLayout
import studio.lunabee.onesafe.domain.model.safeitem.ItemOrder
import studio.lunabee.onesafe.domain.model.verifypassword.VerifyPasswordInterval
import studio.lunabee.onesafe.importexport.model.GoogleDriveSettings
import kotlin.time.Duration
import kotlin.time.Instant

data class RoomSafeSettings(
    @ColumnInfo(name = "material_you")
    val materialYou: Boolean,
    @ColumnInfo(name = "automation")
    val automation: Boolean,
    @ColumnInfo(name = "display_share_warning")
    val displayShareWarning: Boolean,
    @ColumnInfo(name = "allow_screenshot")
    val allowScreenshot: Boolean,
    @ColumnInfo(name = "shake_to_lock")
    val shakeToLock: Boolean,
    @ColumnInfo(name = "bubbles_preview")
    val bubblesPreview: Boolean,
    @ColumnInfo(name = "camera_system")
    val cameraSystem: CameraSystem,
    @ColumnInfo(name = "auto_lock_osk_hidden_delay")
    val autoLockOSKHiddenDelay: Duration,
    @ColumnInfo(name = "verify_password_interval")
    val verifyPasswordInterval: VerifyPasswordInterval,
    @ColumnInfo(name = "last_password_verification")
    val lastPasswordVerification: Instant,
    @ColumnInfo(name = "last_export_date", defaultValue = "NULL")
    val lastExportDate: Instant?,
    @Embedded(prefix = "bubbles_home_card_cta_")
    val bubblesHomeCardCtaState: RoomCtaState,
    @Embedded(prefix = "prevention_warning_cta_")
    val preventionWarningCtaState: RoomCtaState,
    @ColumnInfo(name = "auto_lock_inactivity_delay")
    val autoLockInactivityDelay: Duration,
    @ColumnInfo(name = "auto_lock_app_change_delay")
    val autoLockAppChangeDelay: Duration,
    @ColumnInfo(name = "clipboard_delay")
    val clipboardDelay: Duration,
    @ColumnInfo(name = "bubbles_resend_message_delay")
    val bubblesResendMessageDelay: Duration,
    @ColumnInfo(name = "auto_lock_osk_inactivity_delay")
    val autoLockOSKInactivityDelay: Duration,
    @ColumnInfo(name = "auto_backup_enabled")
    val autoBackupEnabled: Boolean,
    @ColumnInfo(name = "auto_backup_frequency")
    val autoBackupFrequency: Duration,
    @ColumnInfo(name = "auto_backup_max_number")
    val autoBackupMaxNumber: Int,
    @ColumnInfo(name = "cloud_backup_enabled")
    val cloudBackupEnabled: Boolean,
    @ColumnInfo(name = "keep_local_backup_enabled")
    val keepLocalBackupEnabled: Boolean,
    @ColumnInfo(name = "item_ordering")
    val itemOrdering: ItemOrder,
    @ColumnInfo(name = "items_layout_setting")
    val itemLayout: ItemLayout,
    @Embedded(prefix = "drive_")
    val driveSettings: RoomDriveSettings,
    @Embedded(prefix = "enable_auto_backup_cta_")
    val enableAutoBackupCtaState: RoomCtaState,
    @Embedded(prefix = "independent_safe_info_cta_")
    val independentSafeInfoCtaState: RoomCtaState,
) {

    companion object {
        fun fromSafeSettings(safeSettings: SafeSettings, driveSettings: GoogleDriveSettings): RoomSafeSettings = RoomSafeSettings(
            materialYou = safeSettings.materialYou,
            automation = safeSettings.automation,
            displayShareWarning = safeSettings.displayShareWarning,
            allowScreenshot = safeSettings.allowScreenshot,
            shakeToLock = safeSettings.shakeToLock,
            bubblesPreview = safeSettings.bubblesPreview,
            cameraSystem = safeSettings.cameraSystem,
            autoLockOSKHiddenDelay = safeSettings.autoLockOSKHiddenDelay,
            verifyPasswordInterval = safeSettings.verifyPasswordInterval,
            bubblesHomeCardCtaState = RoomCtaState.fromCtaState(safeSettings.bubblesHomeCardCtaState),
            autoLockInactivityDelay = safeSettings.autoLockInactivityDelay,
            autoLockAppChangeDelay = safeSettings.autoLockAppChangeDelay,
            clipboardDelay = safeSettings.clipboardDelay,
            bubblesResendMessageDelay = safeSettings.bubblesResendMessageDelay,
            autoLockOSKInactivityDelay = safeSettings.autoLockOSKInactivityDelay,
            autoBackupEnabled = safeSettings.autoBackupEnabled,
            autoBackupFrequency = safeSettings.autoBackupFrequency,
            autoBackupMaxNumber = safeSettings.autoBackupMaxNumber,
            cloudBackupEnabled = safeSettings.cloudBackupEnabled,
            keepLocalBackupEnabled = safeSettings.keepLocalBackupEnabled,
            itemOrdering = safeSettings.itemOrdering,
            itemLayout = safeSettings.itemLayout,
            enableAutoBackupCtaState = RoomCtaState.fromCtaState(safeSettings.enableAutoBackupCtaState),
            driveSettings = RoomDriveSettings.fromDriveSettings(driveSettings),
            lastPasswordVerification = safeSettings.lastPasswordVerification,
            independentSafeInfoCtaState = RoomCtaState.fromCtaState(safeSettings.independentSafeInfoCtaState),
            preventionWarningCtaState = RoomCtaState.fromCtaState(safeSettings.preventionWarningCtaState),
            lastExportDate = safeSettings.lastExportDate,
        )
    }
}

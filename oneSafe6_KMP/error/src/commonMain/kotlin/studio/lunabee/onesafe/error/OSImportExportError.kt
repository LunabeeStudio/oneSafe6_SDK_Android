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
 *
 * Created by Lunabee Studio / Date - 4/7/2023 - for the oneSafe6 SDK.
 * Last modified 4/7/23, 12:24 AM
 */

package studio.lunabee.onesafe.error

data class OSImportExportError(
    override val code: Code,
    override val message: String = code.message,
    override val cause: Throwable? = null,
) : OSError(message, cause, code) {

    enum class Code(override val message: String) : ErrorCode<Code, OSImportExportError> {
        METADATA_FILE_NOT_FOUND("Metadata file was not found"),
        ARCHIVE_MALFORMED("Unexpected archive content"),
        DATA_FILE_NOT_FOUND("Data file was not found"),
        ID_NOT_FOUND("Unexpected error while retrieving new id"),
        EXPORT_METADATA_FAILURE("Fail to export metadata"),
        EXPORT_DATA_FAILURE("Fail to export data"),
        EXPORT_ICON_FAILURE("Fail to export icons"),
        EXPORT_FILE_ICON_NOT_FOUND("Icon file not found in storage for export"),
        EXPORT_FILE_FIELD_FILE_NOT_FOUND("Field file not found in storage for export"),
        EXPORT_FILE_UNKNOWN_FAILURE("Fail to export files"),
        WRONG_CREDENTIALS("Wrong credentials"),
        UNEXPECTED_ERROR("Unexpected error occurred"),
        METADATA_NOT_IN_CACHE("Metadata not in cache"),
        SALT_INVALID("Salt is empty or invalid"),
        ENGINE_NOT_PREPARED("Export engine is not initialized with required values"),
        BACKUP_FILE_DELETE_FAILED("Fail to delete backup file"),
        BACKUP_ID_NOT_FOUND_IN_DB("No backup found for the provided id"),
        FILE_NOT_A_BACKUP("The file is not a backup"),
        CANNOT_OPEN_URI("Unable to open a stream on the Uri"),
        CANNOT_OPEN_STREAM_WITHOUT_SAFE_ID("Unable to open a stream without loaded safe id"),
        MISSING_MAPPED_BACKUP_ICON("Missing new mapped id for icon"),
        MISSING_MAPPED_BACKUP_FILE("Missing new mapped id for file"),
        BACKUP_SANITY_CHECK_RECOVERABLE_ERROR_FOUND("Sanity check found recoverable errors during backup"),
        BACKUP_SANITY_CHECK_ERROR_FOUND("Sanity check found errors during backup"),
        ;

        override fun get(message: String?, cause: Throwable?): OSImportExportError =
            OSImportExportError(this, message ?: this.message, cause)
    }
}

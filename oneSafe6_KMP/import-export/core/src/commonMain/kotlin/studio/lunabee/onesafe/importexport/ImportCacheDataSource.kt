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

package studio.lunabee.onesafe.importexport

import studio.lunabee.bubbles.domain.model.contact.Contact
import studio.lunabee.bubbles.domain.model.contactkey.ContactLocalKey
import studio.lunabee.messaging.domain.model.EncConversation
import studio.lunabee.messaging.domain.model.SafeMessage
import studio.lunabee.onesafe.domain.model.importexport.ImportMetadata
import studio.lunabee.onesafe.domain.model.safeitem.SafeItem
import studio.lunabee.onesafe.domain.model.safeitem.SafeItemField
import studio.lunabee.onesafe.domain.model.safeitem.SafeItemKey
import studio.lunabee.onesafe.domain.model.search.IndexWordEntry
import kotlinx.io.files.Path
import studio.lunabee.onesafe.proto.Archive
import kotlin.uuid.Uuid

/**
 * This interface is used as a cache object in order to split import correctly.
 * ALL OBJECTS SHOULD BE RESET AS SOON AS POSSIBLE.
 */
interface ImportCacheDataSource {
    /**
     * Metadata exported and mapping from archive.
     */
    var importMetadata: ImportMetadata?

    /**
     * Master key generated with the password entered by user and the salt available in the archive.
     * This salt is in data file (this is not the "default" salt that we used for decrypting data file).
     * This master will be used to decrypt old data.
     */
    var archiveMasterKey: ByteArray?
    var archiveBubblesMasterKey: ByteArray?

    /**
     * Content decrypted from Protobuf data file. This is the full content of decrypted file.
     */
    var archiveContent: Archive?

    // Following variables are used as dictionary for mapping old and news ids.
    val newItemIdsByOldOnes: MutableMap<Uuid, Uuid>
    val newIconIdsByOldOnes: MutableMap<Uuid, Uuid>
    val newFieldIdsByOldOnes: MutableMap<Uuid, Uuid>
    val newFileIdsByOldOnes: MutableMap<Uuid, Uuid>
    val thumbnails: MutableMap<Uuid, ByteArray>
    val reEncryptedSafeItemKeys: MutableMap<Uuid, SafeItemKey?>

    val newContactIdsByOldOnes: MutableMap<Uuid, Uuid>
    val newMessageIdsByOldOnes: MutableMap<Uuid, Uuid>
    var reEncryptedContactKeys: MutableMap<Uuid, ContactLocalKey>
    var oldContactKeys: MutableMap<Uuid, ContactLocalKey>

    // Following variables contains the final object to save in database.
    // All object are now correctly re-encrypted with current user info and with brand new ids.
    val migratedSafeItemsToImport: MutableList<SafeItem>
    var migratedSafeItemFieldsToImport: List<SafeItemField>
    val migratedSearchIndexToImport: MutableList<IndexWordEntry>
    val allItemAlphaIndices: MutableMap<Uuid, Double>
    var rootItemData: Pair<String, Double>?
    var migratedIconsToImport: List<Path>
    var migratedFilesToImport: List<Path>
    val newEncryptedValue: MutableMap<Uuid, ByteArray>

    var migratedSafeMessage: Map<Float, SafeMessage>
    var migratedConversation: List<EncConversation>
    var migratedContacts: List<Contact>

    var isBubblesDataImported: Boolean
    var isItemDataImported: Boolean

    /**
     * Clean cache if an error occurred during authentication phase.
     * Metadata are not cleaned as they should be valid at this point.
     */
    fun cleanOnAuthError() {
        archiveContent = null
        archiveMasterKey = null
    }

    fun clearAll() {
        importMetadata = null
        archiveMasterKey = null
        archiveBubblesMasterKey = null
        archiveContent = null
        newItemIdsByOldOnes.clear()
        newIconIdsByOldOnes.clear()
        newFieldIdsByOldOnes.clear()
        newFileIdsByOldOnes.clear()
        thumbnails.clear()
        reEncryptedSafeItemKeys.clear()
        newContactIdsByOldOnes.clear()
        newMessageIdsByOldOnes.clear()
        reEncryptedContactKeys.clear()
        oldContactKeys.clear()
        migratedSafeItemsToImport.clear()
        migratedSafeItemFieldsToImport = emptyList()
        migratedSearchIndexToImport.clear()
        allItemAlphaIndices.clear()
        rootItemData = null
        migratedIconsToImport = emptyList()
        migratedFilesToImport = emptyList()
        newEncryptedValue.clear()
        migratedSafeMessage = emptyMap()
        migratedConversation = emptyList()
        migratedContacts = emptyList()
        isBubblesDataImported = false
        isItemDataImported = true
    }
}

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
import studio.lunabee.onesafe.di.Inject
import studio.lunabee.onesafe.di.Singleton
import studio.lunabee.onesafe.proto.Archive
import kotlin.uuid.Uuid

@Singleton
class ImportCacheDataSourceImpl @Inject constructor() : ImportCacheDataSource {
    override var importMetadata: ImportMetadata? = null
    override var archiveMasterKey: ByteArray? = null
    override var archiveBubblesMasterKey: ByteArray? = null

    override var archiveContent: Archive? = null

    override var newEncryptedValue: MutableMap<Uuid, ByteArray> = mutableMapOf()
    override var migratedSafeMessage: Map<Float, SafeMessage> = mapOf()
    override var migratedConversation: List<EncConversation> = emptyList()
    override var migratedContacts: List<Contact> = emptyList()
    override val newFileIdsByOldOnes: MutableMap<Uuid, Uuid> = mutableMapOf()
    override val thumbnails: MutableMap<Uuid, ByteArray> = mutableMapOf()
    override var newItemIdsByOldOnes: MutableMap<Uuid, Uuid> = mutableMapOf()
    override var newIconIdsByOldOnes: MutableMap<Uuid, Uuid> = mutableMapOf()
    override var newFieldIdsByOldOnes: MutableMap<Uuid, Uuid> = mutableMapOf()

    override var reEncryptedSafeItemKeys: MutableMap<Uuid, SafeItemKey?> = mutableMapOf()
    override var newContactIdsByOldOnes: MutableMap<Uuid, Uuid> = mutableMapOf()
    override var newMessageIdsByOldOnes: MutableMap<Uuid, Uuid> = mutableMapOf()
    override var reEncryptedContactKeys: MutableMap<Uuid, ContactLocalKey> = mutableMapOf()
    override var oldContactKeys: MutableMap<Uuid, ContactLocalKey> = mutableMapOf()
    override var migratedSafeItemsToImport: MutableList<SafeItem> = mutableListOf()
    override var migratedSafeItemFieldsToImport: List<SafeItemField> = emptyList()
    override var migratedSearchIndexToImport: MutableList<IndexWordEntry> = mutableListOf()
    override var allItemAlphaIndices: MutableMap<Uuid, Double> = mutableMapOf()
    override var rootItemData: Pair<String, Double>? = null
    override var migratedIconsToImport: List<Path> = emptyList()
    override var migratedFilesToImport: List<Path> = emptyList()

    // false by default to avoid bubbles data deletion on item sharing
    override var isBubblesDataImported: Boolean = false
    override var isItemDataImported: Boolean = true
}

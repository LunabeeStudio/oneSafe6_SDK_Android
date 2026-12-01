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

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.FlowCollector
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.withContext
import studio.lunabee.bubbles.domain.model.contact.Contact
import studio.lunabee.bubbles.domain.model.contactkey.ContactLocalKey
import studio.lunabee.bubbles.domain.model.contactkey.ContactSharedKey
import studio.lunabee.bubbles.domain.repository.BubblesCryptoRepository
import studio.lunabee.bubbles.repository.BubblesMainCryptoRepository
import studio.lunabee.core.model.LBFlowResult
import studio.lunabee.core.model.LBResult
import studio.lunabee.logger.LBLogger
import studio.lunabee.messaging.domain.model.EncConversation
import studio.lunabee.messaging.domain.model.MessageDirection
import studio.lunabee.messaging.domain.model.SafeMessage
import studio.lunabee.onesafe.domain.Constant
import studio.lunabee.onesafe.nameWithoutExtension
import studio.lunabee.onesafe.domain.common.FileIdProvider
import studio.lunabee.onesafe.domain.common.IconIdProvider
import studio.lunabee.onesafe.domain.common.ItemIdProvider
import studio.lunabee.onesafe.domain.common.SortedAncestors
import studio.lunabee.onesafe.domain.model.crypto.EncryptEntry
import studio.lunabee.onesafe.domain.model.importexport.ImportMetadata
import studio.lunabee.onesafe.domain.model.importexport.ImportMode
import studio.lunabee.onesafe.domain.model.safe.SafeId
import studio.lunabee.onesafe.domain.model.safeitem.SafeItem
import studio.lunabee.onesafe.domain.model.safeitem.SafeItemField
import studio.lunabee.onesafe.domain.model.safeitem.SafeItemFieldKind
import studio.lunabee.onesafe.domain.model.search.ItemFieldDataToIndex
import studio.lunabee.onesafe.domain.qualifier.FileDispatcher
import studio.lunabee.onesafe.domain.repository.FileRepository
import studio.lunabee.onesafe.domain.repository.IconRepository
import studio.lunabee.onesafe.domain.repository.MainCryptoRepository
import studio.lunabee.onesafe.domain.repository.SafeItemFieldRepository
import studio.lunabee.onesafe.domain.repository.SafeRepository
import studio.lunabee.onesafe.domain.usecase.item.ItemDecryptUseCase
import studio.lunabee.onesafe.domain.usecase.item.MoveToBinItemUseCase
import studio.lunabee.onesafe.domain.usecase.item.SortItemNameUseCase
import studio.lunabee.onesafe.domain.usecase.search.CreateIndexWordEntriesFromItemFieldUseCase
import studio.lunabee.onesafe.domain.usecase.search.CreateIndexWordEntriesFromItemUseCase
import studio.lunabee.onesafe.domain.utils.CrossSafeData
import studio.lunabee.onesafe.error.OSCryptoError
import studio.lunabee.onesafe.error.OSError
import studio.lunabee.onesafe.error.OSImportExportError
import studio.lunabee.onesafe.importexport.engine.ImportEngine
import studio.lunabee.onesafe.importexport.repository.ImportExportBubblesRepository
import studio.lunabee.onesafe.importexport.repository.ImportExportCryptoRepository
import studio.lunabee.onesafe.importexport.repository.ImportExportItemRepository
import studio.lunabee.onesafe.proto.Archive
import studio.lunabee.onesafe.proto.ArchiveBubblesContact
import studio.lunabee.onesafe.proto.ArchiveBubblesConversation
import studio.lunabee.onesafe.proto.ArchiveBubblesMessage
import studio.lunabee.onesafe.proto.ArchiveMetadata
import studio.lunabee.onesafe.proto.ArchiveSafeItem
import studio.lunabee.onesafe.proto.ArchiveSafeItemField
import studio.lunabee.onesafe.toUuid
import studio.lunabee.onesafe.use
import kotlinx.io.IOException
import kotlinx.io.buffered
import kotlinx.io.files.Path
import kotlinx.io.files.SystemFileSystem
import kotlinx.io.readByteArray
import studio.lunabee.onesafe.di.Inject
import studio.lunabee.onesafe.di.Singleton
import kotlin.time.Clock
import kotlin.time.Instant
import kotlin.uuid.Uuid

private val log = LBLogger.get<ImportEngineImpl>()

@Singleton
class ImportEngineImpl @Inject constructor(
    @param:FileDispatcher private val fileDispatcher: CoroutineDispatcher,
    private val importCryptoRepository: ImportExportCryptoRepository,
    private val mainCryptoRepository: MainCryptoRepository,
    private val itemRepository: ImportExportItemRepository,
    private val safeItemFieldRepository: SafeItemFieldRepository,
    private val iconRepository: IconRepository,
    private val fileRepository: FileRepository,
    private val idProvider: ItemIdProvider,
    private val iconIdProvider: IconIdProvider,
    private val fileIdProvider: FileIdProvider,
    private val importCacheDataSource: ImportCacheDataSource,
    private val createIndexWordEntriesFromItemUseCase: CreateIndexWordEntriesFromItemUseCase,
    private val createIndexWordEntriesFromItemFieldUseCase: CreateIndexWordEntriesFromItemFieldUseCase,
    private val moveToBinItemUseCase: MoveToBinItemUseCase,
    private val itemDecryptUseCase: ItemDecryptUseCase,
    private val sortItemNameUseCase: SortItemNameUseCase,
    private val clock: Clock,
    private val safeRepository: SafeRepository,
    private val importExportContactRepository: ImportExportBubblesRepository,
    private val bubblesMainCryptoRepository: BubblesMainCryptoRepository,
    private val bubblesCryptoRepository: BubblesCryptoRepository,
) : ImportEngine {
    override suspend fun getMetadata(archiveExtractedDirectory: Path): ImportMetadata {
        // TODO Until we found a better solution, clear all cache if an new import is started.
        importCacheDataSource.clearAll()
        return withContext(fileDispatcher) {
            val metadataFile = Path(archiveExtractedDirectory, ArchiveConstants.MetadataFile)
            if (SystemFileSystem.exists(metadataFile)) {
                val bytes = SystemFileSystem.source(metadataFile).buffered().use { it.readByteArray() }
                val protoMetadata = ArchiveMetadata.ADAPTER.decode(bytes)
                log.i("Metadata extracted correctly from platform ${protoMetadata.from_platform}")
                val importMetadata = ImportMetadata(
                    isFromOldOneSafe = protoMetadata.is_from_one_safe_plus,
                    archiveKind = protoMetadata.archive_kind.toOSArchiveKind(),
                    itemCount = protoMetadata.items_count,
                    archiveVersion = protoMetadata.archive_version,
                    fromPlatform = protoMetadata.from_platform,
                    createdAt = Instant.parse(protoMetadata.created_at),
                    bubblesContactCount = protoMetadata.bubbles_contacts_count,
                )
                importCacheDataSource.importMetadata = importMetadata
                importMetadata
            } else {
                importCacheDataSource.importMetadata = null
                archiveExtractedDirectory.deleteRecursively()
                throw OSImportExportError(code = OSImportExportError.Code.METADATA_FILE_NOT_FOUND)
            }
        }
    }

    override fun getMetadataFromCache(): LBResult<ImportMetadata> = importCacheDataSource.importMetadata?.let {
        LBResult.Success(it)
    } ?: LBResult.Failure(OSImportExportError(code = OSImportExportError.Code.METADATA_NOT_IN_CACHE))

    override fun authenticateAndExtractData(
        archiveExtractedDirectory: Path,
        password: CharArray,
    ): Flow<LBFlowResult<Unit>> {
        return flow {
            try {
                val dataFile = Path(archiveExtractedDirectory, ArchiveConstants.DataFile)
                if (!SystemFileSystem.exists(dataFile)) {
                    log
                        .e("Data file does not exist in the archive build from ${importCacheDataSource.importMetadata?.fromPlatform}")
                    emit(LBFlowResult.Failure(OSImportExportError(code = OSImportExportError.Code.DATA_FILE_NOT_FOUND)))
                    return@flow
                }

                val dataBytes = SystemFileSystem.source(dataFile).buffered().use { it.readByteArray() }
                val archiveContent = Archive.ADAPTER.decode(dataBytes)
                importCacheDataSource.archiveContent = archiveContent
                importCacheDataSource.archiveMasterKey = password.use {
                    importCryptoRepository.deriveKey(
                        password = password,
                        salt = archiveContent.salt.toByteArrayOrNull() ?: throw OSImportExportError(OSImportExportError.Code.SALT_INVALID),
                    )
                }
                importCacheDataSource.archiveBubblesMasterKey = importCacheDataSource.archiveMasterKey?.let { masterKey ->
                    archiveContent.enc_bubbles_master_key.toByteArrayOrNull()?.let { bubblesMasterKey ->
                        importCryptoRepository.decrypt(bubblesMasterKey, masterKey)
                    }
                }

                // Try to decrypt first key to check credentials
                archiveContent.keys.firstOrNull()?.let { itemKey ->
                    importCryptoRepository.decryptRawItemKey(
                        cipherData = itemKey.value_.toByteArray(),
                        key = importCacheDataSource.archiveMasterKey!!,
                    )
                }

                emit(LBFlowResult.Success(Unit))
            } catch (e: OSCryptoError) {
                finishWithError(OSImportExportError(code = OSImportExportError.Code.WRONG_CREDENTIALS, cause = e))
            } catch (e: OSImportExportError) {
                // Use a separate block to handle this type of error differently (i.e credential might be valid but archive is flaky)
                finishWithError(e)
            } catch (e: IOException) {
                finishWithError(OSImportExportError(OSImportExportError.Code.ARCHIVE_MALFORMED, cause = e))
            }
        }.onStart { emit(LBFlowResult.Loading()) }
    }

    private suspend fun FlowCollector<LBFlowResult<Unit>>.finishWithError(e: OSError) {
        importCacheDataSource.cleanOnAuthError()
        emit(LBFlowResult.Failure(e))
    }

    override fun prepareDataForImport(archiveExtractedDirectory: Path, mode: ImportMode): Flow<LBFlowResult<Unit>> = flow {
        try {
            val safeId = safeRepository.currentSafeId()
            if (importCacheDataSource.isItemDataImported) {
                generateNewIdsForSafeItemsAndFields(safeId)
                generateNewIdsForFiles(Path(archiveExtractedDirectory, ArchiveConstants.FileFolder))
                mapAndReEncryptSafeItemKeyFromArchive(mode = mode, safeId = safeId)
            }
            if (importCacheDataSource.isBubblesDataImported) {
                generateNewIdsForContactAndMessages()
                mapAndReEncryptContactKeyFromArchive()
            }
            finishIdsMigration(archiveExtractedDirectory = archiveExtractedDirectory)
            emit(LBFlowResult.Success(Unit))
        } catch (e: Exception) {
            importCacheDataSource.newItemIdsByOldOnes.clear()
            importCacheDataSource.newIconIdsByOldOnes.clear()
            importCacheDataSource.newFieldIdsByOldOnes.clear()
            importCacheDataSource.reEncryptedSafeItemKeys.clear()
            importCacheDataSource.migratedIconsToImport = emptyList()
            importCacheDataSource.migratedSafeItemsToImport.clear()
            importCacheDataSource.migratedSafeItemFieldsToImport = emptyList()
            importCacheDataSource.migratedSearchIndexToImport.clear()
            importCacheDataSource.allItemAlphaIndices.clear()
            importCacheDataSource.rootItemData = null
            importCacheDataSource.migratedConversation = emptyList()
            importCacheDataSource.migratedContacts = emptyList()
            importCacheDataSource.migratedSafeMessage = emptyMap()
            importCacheDataSource.reEncryptedContactKeys = mutableMapOf()
            importCacheDataSource.oldContactKeys = mutableMapOf()
            emit(LBFlowResult.Failure(OSImportExportError(OSImportExportError.Code.UNEXPECTED_ERROR, cause = e)))
        }
    }.onStart { emit(LBFlowResult.Loading()) }

    override fun saveImportData(mode: ImportMode): Flow<LBFlowResult<Uuid?>> = flow {
        val safeId = safeRepository.currentSafeId()
        try {
            val safeItems = mutableListOf<SafeItem>()
            if (importCacheDataSource.isItemDataImported) {
                saveItemsData(
                    mode = mode,
                    safeItems = safeItems,
                    safeId = safeId,
                )
            }
            if (importCacheDataSource.isBubblesDataImported) {
                importExportContactRepository.save(
                    contacts = importCacheDataSource.migratedContacts,
                    contactsKey = importCacheDataSource.reEncryptedContactKeys,
                    messages = importCacheDataSource.migratedSafeMessage,
                    conversations = importCacheDataSource.migratedConversation,
                    safeId = safeRepository.currentSafeId(),
                )
            }

            importCacheDataSource.clearAll()
            val parentItemId = safeItems.firstOrNull().let { it?.parentId ?: it?.id }
            emit(LBFlowResult.Success(parentItemId))
        } catch (e: Exception) {
            // Nothing to clean in failure state as retry is possible.
            emit(LBFlowResult.Failure(e))
        }
    }.onStart { emit(LBFlowResult.Loading()) }

    override fun setDataToImport(importBubbles: Boolean, importItems: Boolean) {
        importCacheDataSource.isBubblesDataImported = importBubbles
        importCacheDataSource.isItemDataImported = importItems
    }

    override val hasItemsToImport: Boolean
        get() = importCacheDataSource.isItemDataImported

    private suspend fun saveItemsData(mode: ImportMode, safeItems: MutableList<SafeItem>, safeId: SafeId) {
        when (mode) {
            ImportMode.AppendInFolder -> {
                val itemId: Uuid = idProvider()
                val importParentItemKey = mainCryptoRepository.generateKeyForItemId(itemId)
                val rootItemData = importCacheDataSource.rootItemData!!
                val now = clock.now()
                val importParentItem = SafeItem(
                    id = itemId,
                    encName = mainCryptoRepository.encrypt(importParentItemKey, EncryptEntry(rootItemData.first)),
                    parentId = null,
                    isFavorite = false,
                    updatedAt = now,
                    position = 0.0,
                    iconId = null,
                    encColor = null,
                    deletedAt = null,
                    deletedParentId = null,
                    indexAlpha = rootItemData.second,
                    createdAt = now,
                    safeId = safeId,
                )

                val migrated = importCacheDataSource.migratedSafeItemsToImport
                for (i in migrated.indices) {
                    val item = migrated[i]
                    if (item.parentId == null) {
                        migrated[i] = item.copy(parentId = importParentItem.id)
                    }
                }
                importCacheDataSource.migratedSafeItemsToImport += importParentItem
                importCacheDataSource.reEncryptedSafeItemKeys += importParentItemKey.id to importParentItemKey
            }

            ImportMode.Replace -> {
                moveToBinItemUseCase.all()
            }

            ImportMode.Append -> {
                // No op
                // No need to clear everything or to create a folder as above
            }
        }

        // We iterate over all the icons urls to rename them using the new icons ids.
        importCacheDataSource.migratedIconsToImport.map { icon ->
            val oldIconId = icon.nameWithoutExtension.let(Uuid::parse)
            importCacheDataSource.newIconIdsByOldOnes[oldIconId]?.let { newIconId ->
                iconRepository.copyAndDeleteIconFile(iconFile = icon, iconId = newIconId, safeId = safeId)
            } ?: throw OSImportExportError.Code.MISSING_MAPPED_BACKUP_ICON
                .get("Cannot find icon id $oldIconId in new icon id map")
        }

        // We iterate over all the file urls to rename them using the new file ids.
        importCacheDataSource.migratedFilesToImport.map { file ->
            val oldFileId = file.nameWithoutExtension.let(Uuid::parse)
            importCacheDataSource.newFileIdsByOldOnes[oldFileId]?.let { newFileId ->
                fileRepository.copyAndDeleteFile(file = file, fileId = newFileId, safeId = safeId)
            } ?: throw OSImportExportError.Code.MISSING_MAPPED_BACKUP_FILE
                .get("Cannot find file id $oldFileId in new file id map")
        }

        safeItems
            .addAll(
                SortedAncestors(safeItemsNotSorted = importCacheDataSource.migratedSafeItemsToImport)
                    .sortByAncestors(),
            )

        itemRepository.save(
            items = safeItems,
            safeItemKeys = importCacheDataSource.reEncryptedSafeItemKeys.values.filterNotNull(),
            fields = importCacheDataSource.migratedSafeItemFieldsToImport,
            indexWordEntries = importCacheDataSource.migratedSearchIndexToImport,
            updateItemsAlphaIndices = importCacheDataSource.allItemAlphaIndices,
        )
    }

    private suspend fun generateNewIdsForSafeItemsAndFields(safeId: SafeId) {
        val itemList = importCacheDataSource.archiveContent?.items.orEmpty()
        val existingItemsIds: List<Uuid> = itemRepository.getAllSafeItemIds(safeId)
        itemList.associateTo(importCacheDataSource.newItemIdsByOldOnes) { archiveSafeItem ->
            val oldItemId: Uuid = Uuid.parse(archiveSafeItem.id)
            var newItemId: Uuid = idProvider()
            while (existingItemsIds.contains(newItemId)) newItemId = idProvider()
            oldItemId to newItemId
        }

        val itemFieldList = importCacheDataSource.archiveContent?.fields.orEmpty()
        val existingItemFieldIds: List<Uuid> = safeItemFieldRepository.getAllSafeItemFieldIds(safeId)
        itemFieldList.associateTo(importCacheDataSource.newFieldIdsByOldOnes) { archiveSafeItemField ->
            val oldItemFieldId: Uuid = Uuid.parse(archiveSafeItemField.id)
            var newItemFieldId: Uuid = idProvider()
            while (existingItemFieldIds.contains(newItemFieldId)) newItemFieldId = idProvider()
            oldItemFieldId to newItemFieldId
        }
    }

    private suspend fun generateNewIdsForContactAndMessages() {
        val contactLists = importCacheDataSource.archiveContent?.contacts.orEmpty()
        val existingContactIds: List<Uuid> = importExportContactRepository.getAllContactIds()
        contactLists.associateTo(importCacheDataSource.newContactIdsByOldOnes) { archiveContact ->
            val oldContactId = Uuid.parse(archiveContact.id)
            var newContactId = idProvider()
            while (existingContactIds.contains(newContactId)) newContactId = idProvider()
            oldContactId to newContactId
        }

        val messageLists = importCacheDataSource.archiveContent?.messages.orEmpty()
        val existingMessageIds: List<Uuid> = importExportContactRepository.getAllMessageIds()
        messageLists.associateTo(importCacheDataSource.newMessageIdsByOldOnes) { archiveBubblesMessage ->
            val oldMessageId = Uuid.parse(archiveBubblesMessage.id)
            var newMessageId = idProvider()
            while (existingMessageIds.contains(newMessageId)) newMessageId = idProvider()
            oldMessageId to newMessageId
        }
    }

    private suspend fun generateNewIdsForFiles(filesFolder: Path) {
        val itemFieldList = importCacheDataSource.archiveContent?.fields.orEmpty()
        itemFieldList.forEach { archiveSafeItemField ->
            val encKey = importCacheDataSource.archiveContent?.keys?.firstOrNull { it.id == archiveSafeItemField.item_id }
                ?: return@forEach
            val decryptedKey: ByteArray = importCryptoRepository.decryptRawItemKey(
                cipherData = encKey.value_.toByteArray(),
                key = importCacheDataSource.archiveMasterKey!!,
            )
            val itemFieldKind = SafeItemFieldKind.fromString(
                importCryptoRepository
                    .decrypt(
                        cipherData = archiveSafeItemField.enc_kind?.toByteArray() ?: byteArrayOf(),
                        key = decryptedKey,
                    ).decodeToString(),
            )
            val fieldId = Uuid.parse(archiveSafeItemField.id)
            importCacheDataSource.thumbnails[fieldId] = importCryptoRepository.encrypt(
                Constant.ThumbnailPlaceHolderName.toByteArray(),
                decryptedKey,
            )
            if (itemFieldKind.isKindFile()) {
                val decryptedValue = importCryptoRepository
                    .decrypt(
                        cipherData = archiveSafeItemField.enc_value?.toByteArray() ?: byteArrayOf(),
                        key = decryptedKey,
                    ).decodeToString()
                val fileId = decryptedValue.substringBefore(Constant.FileTypeExtSeparator)
                val newId = fileIdProvider()
                val newValue = decryptedValue.replace(fileId, newId.toString())
                val newEncValue = importCryptoRepository.encrypt(newValue.encodeToByteArray(), decryptedKey)
                importCacheDataSource.newEncryptedValue[fieldId] = newEncValue
                importCacheDataSource.newFileIdsByOldOnes[Uuid.parse(fileId)] = newId
            }
        }

        /*
         * FIXME workaround missing mapped id during files import
         *  Investigate missing file id mapping during import. One cause could be a field containing a file but with a wrong kind so the
         *  fileName is not mapped to new one.
         */
        runCatching {
            val unreferencedFiles = if (SystemFileSystem.exists(filesFolder)) {
                SystemFileSystem.list(filesFolder).mapNotNull { entry ->
                    Uuid.parse(entry.name).takeIf { !importCacheDataSource.newFileIdsByOldOnes.contains(it) }
                }
            } else {
                emptyList()
            }

            if (unreferencedFiles.isNotEmpty()) {
                log.e("Found ${unreferencedFiles.size} unreferenced files in archive")
                unreferencedFiles.associateWithTo(importCacheDataSource.newFileIdsByOldOnes) { fileIdProvider() }
            }
        }.onFailure { log.e(it.message.orEmpty(), it) }
    }

    /**
     * Decrypt safe item key with credentials generated during archive creation process and re-encrypt it with current credentials.
     *   - Use the plain safe item key to create search index
     *   - Use the plain safe item name to compute the alphabetic index
     */
    private suspend fun mapAndReEncryptSafeItemKeyFromArchive(mode: ImportMode, safeId: SafeId) {
        val currentPlainItemsName = itemRepository
            .getAllSafeItemIdName(safeId)
            .associate { itemIdName ->
                itemIdName.id to itemIdName.encName
                    ?.let {
                        itemDecryptUseCase(it, itemIdName.id, String::class).getOrThrow()
                    }.orEmpty()
            }

        val plainItemsName = mutableListOf<Pair<Uuid, String>>()
        currentPlainItemsName.mapTo(plainItemsName) { (id, name) -> id to name }

        importCacheDataSource
            .archiveContent
            ?.keys
            .orEmpty()
            .associateTo(importCacheDataSource.reEncryptedSafeItemKeys) { archiveSafeItemKey ->
                val oldId = archiveSafeItemKey.id.let(Uuid::parse)
                val oldRawItemKeyValue: ByteArray = importCryptoRepository.decryptRawItemKey(
                    cipherData = archiveSafeItemKey.value_.toByteArray(),
                    key = importCacheDataSource.archiveMasterKey!!,
                )

                createSearchIndexWithDecryptedSafeItemKey(archiveSafeItemKey.id, oldRawItemKeyValue, plainItemsName)

                val safeItemKey = importCacheDataSource.newItemIdsByOldOnes[oldId]?.let { newId ->
                    mainCryptoRepository.importItemKey(oldRawItemKeyValue, newId)
                }

                if (safeItemKey == null) {
                    log.e("Key as no associated SafeItem. Export archive is corrupted.")
                    log.v("Key $oldId as no associated SafeItem. See above log for platform details.")
                }
                oldId to safeItemKey
            }

        val appendItemSortId = Uuid.fromLongs(0L, 0L)
        val appendItemName = buildAppendItemName()
        if (mode == ImportMode.AppendInFolder) {
            plainItemsName.add(appendItemSortId to appendItemName)
        }

        sortItemNameUseCase(plainItemsName).forEach { (id, index) ->
            if (id == appendItemSortId) {
                importCacheDataSource.rootItemData = appendItemName to index
            } else {
                importCacheDataSource.allItemAlphaIndices += id to index
            }
        }
    }

    private suspend fun mapAndReEncryptContactKeyFromArchive() {
        importCacheDataSource
            .archiveContent
            ?.contact_keys
            .orEmpty()
            .associateTo(importCacheDataSource.oldContactKeys) { archiveContactKey ->
                Uuid.parse(archiveContactKey.contact_id) to ContactLocalKey(
                    archiveContactKey.enc_local_key
                        .toByteArray(),
                )
            }
        importCacheDataSource
            .archiveContent
            ?.contact_keys
            .orEmpty()
            .associateTo(importCacheDataSource.reEncryptedContactKeys) { archiveContactKey ->
                val oldId = Uuid.parse(archiveContactKey.contact_id)
                val oldRawContactKeyValue: ByteArray = importCryptoRepository.decryptRawItemKey(
                    cipherData = archiveContactKey.enc_local_key.toByteArray(),
                    key = importCacheDataSource.archiveBubblesMasterKey!!,
                )
                val contactKey = ContactLocalKey(bubblesMainCryptoRepository.encryptBubbles(oldRawContactKeyValue))
                val newId = importCacheDataSource.newContactIdsByOldOnes[oldId]!!
                newId to contactKey
            }
    }

    /**
     * Take a safeItemKey before re-encryption and create the search for the all the items and fields concerned by the key.
     * Store the index in the [importCacheDataSource]
     */
    private suspend fun createSearchIndexWithDecryptedSafeItemKey(
        safeItemId: String,
        oldRawItemKeyValue: ByteArray,
        plainItemNames: MutableList<Pair<Uuid, String>>,
    ) {
        val oldItemId = safeItemId.let(Uuid::parse)
        val newItemId = importCacheDataSource.newItemIdsByOldOnes[oldItemId]!!

        // Search index for item
        val item = importCacheDataSource.archiveContent!!.items.first { it.id == safeItemId }
        val plainName = importCryptoRepository
            .decrypt(
                cipherData = item.enc_name?.toByteArray() ?: byteArrayOf(),
                key = oldRawItemKeyValue,
            ).decodeToString()
        val itemIndexEntries = createIndexWordEntriesFromItemUseCase(name = plainName, id = newItemId)
        importCacheDataSource.migratedSearchIndexToImport += itemIndexEntries

        // Fill currentPlainItemNames with new items
        plainItemNames += newItemId to plainName

        // Ignore media and files fields for search index
        val fieldsToIgnore = importCacheDataSource.newEncryptedValue.keys
        // Search index for fields
        val archiveSafeItemFields = importCacheDataSource.archiveContent!!.fields.filter {
            it.item_id == safeItemId && !fieldsToIgnore.contains(Uuid.parse(it.id))
        }
        val itemFieldsDataToIndex = archiveSafeItemFields
            .mapNotNull { archiveSafeItemField ->
                val oldFieldIdKey = archiveSafeItemField.id.let(Uuid::parse)
                val newFieldId = importCacheDataSource.newFieldIdsByOldOnes[oldFieldIdKey]!!
                // Filter empty value
                val encValueBytes = archiveSafeItemField.enc_value.toByteArrayOrNull()
                if (encValueBytes != null) {
                    val plainValue = importCryptoRepository
                        .decrypt(
                            cipherData = encValueBytes,
                            key = oldRawItemKeyValue,
                        ).decodeToString()
                    ItemFieldDataToIndex(
                        value = plainValue,
                        isSecured = archiveSafeItemField.is_secured,
                        itemId = newItemId,
                        fieldId = newFieldId,
                    )
                } else {
                    null
                }
            }
        val fieldIndexEntries = createIndexWordEntriesFromItemFieldUseCase(data = itemFieldsDataToIndex)
        importCacheDataSource.migratedSearchIndexToImport += fieldIndexEntries
    }

    private suspend fun finishIdsMigration(archiveExtractedDirectory: Path) {
        if (importCacheDataSource.isItemDataImported) {
            val archiveContent = importCacheDataSource.archiveContent!!
            val newSafeItemIdsByOldOnes = importCacheDataSource.newItemIdsByOldOnes
            val newSafeItemFieldIdsByOldOnes = importCacheDataSource.newFieldIdsByOldOnes
            val safeItemsToImport = mapSafeItemsFromArchive(archiveSafeItems = archiveContent.items)
            val safeItemFieldsToImport = mapSafeItemFieldsFromArchive(archiveSafeFieldItems = archiveContent.fields)

            val iconFolder = Path(archiveExtractedDirectory, ArchiveConstants.IconFolder)
            importCacheDataSource.migratedIconsToImport = if (SystemFileSystem.exists(iconFolder)) {
                SystemFileSystem.list(iconFolder).toList()
            } else {
                emptyList()
            }
            val fileFolder = Path(archiveExtractedDirectory, ArchiveConstants.FileFolder)
            importCacheDataSource.migratedFilesToImport = if (SystemFileSystem.exists(fileFolder)) {
                SystemFileSystem.list(fileFolder).toList()
            } else {
                emptyList()
            }
            // First, we gather all the already used ids.
            @OptIn(CrossSafeData::class)
            val existingIconsIds: List<String> = iconRepository.getAllIcons().map { it.nameWithoutExtension.lowercase() }
            val migratedIconIdsToImport = importCacheDataSource.migratedIconsToImport.map {
                it.nameWithoutExtension.lowercase()
            }

            // We iterate over all the items.
            safeItemsToImport.mapTo(importCacheDataSource.migratedSafeItemsToImport) { item ->
                // Re-generate and map icon ids to avoid collision with existing icons (double import)
                val iconId = item.iconId
                if (iconId != null && migratedIconIdsToImport.contains(iconId.toString())) {
                    // Keep new icon id as Uuid to let Room handle mapping later.
                    var newIconId: Uuid = iconIdProvider()
                    // We create the new icon id.
                    while (existingIconsIds.contains(newIconId.toString().lowercase())) newIconId = iconIdProvider()
                    // We store the old and new ids into the mapping dictionary.
                    importCacheDataSource.newIconIdsByOldOnes[iconId] = newIconId
                    item.copy(iconId = newIconId)
                } else if (iconId != null) {
                    log.e("File not found for icon $iconId referenced in item")
                    item.copy(iconId = null)
                } else {
                    item.copy(iconId = null)
                }
            }

            // Remove potential orphan icons from importCacheDataSource.migratedIconsToImport list
            val oldItemIconsId = importCacheDataSource.newIconIdsByOldOnes.keys.map { it.toString().lowercase() }
            importCacheDataSource.migratedIconsToImport = importCacheDataSource.migratedIconsToImport.filter { file ->
                oldItemIconsId.contains(file.nameWithoutExtension).also { exist ->
                    if (!exist) {
                        log.e("Orphan icon file ${file.name} in archive (file exist but is not referenced by item)")
                    }
                }
            }

            importCacheDataSource.migratedSafeItemFieldsToImport = safeItemFieldsToImport.mapNotNull { field ->
                val oldItemFieldId: Uuid = field.id
                val newItemFieldId = newSafeItemFieldIdsByOldOnes.getValue(key = oldItemFieldId)
                val thumbnail = importCacheDataSource.thumbnails[oldItemFieldId]
                val newItemFieldEncryptedValue = importCacheDataSource.newEncryptedValue[oldItemFieldId] ?: field.encValue
                newSafeItemIdsByOldOnes[field.itemId]
                    ?.let { itemId ->
                        field.copy(
                            id = newItemFieldId,
                            itemId = itemId,
                            encValue = newItemFieldEncryptedValue,
                            encThumbnailFileName = thumbnail,
                        )
                    }.apply {
                        if (this == null) {
                            log.e("Field has no associated SafeItem")
                        }
                    }
            }
        }
        if (importCacheDataSource.isBubblesDataImported) {
            importCacheDataSource.migratedContacts =
                mapContactFromArchive(importCacheDataSource.archiveContent!!.contacts)
            importCacheDataSource.migratedConversation =
                mapConversationFromArchive(importCacheDataSource.archiveContent!!.conversations)
            importCacheDataSource.migratedSafeMessage =
                mapSafeMessageFromArchive(importCacheDataSource.archiveContent!!.messages)
        }
    }

    private suspend fun mapSafeItemsFromArchive(archiveSafeItems: List<ArchiveSafeItem>): List<SafeItem> {
        val newSafeItemIdsByOldOnes = importCacheDataSource.newItemIdsByOldOnes
        val safeId = safeRepository.currentSafeId()
        return archiveSafeItems.map { archiveSafeItem ->
            val oldItemId: Uuid = Uuid.parse(archiveSafeItem.id)
            val newItemId = newSafeItemIdsByOldOnes[oldItemId]!!

            SafeItem(
                id = newItemId,
                encName = archiveSafeItem.enc_name.toByteArrayOrNull(),
                parentId = archiveSafeItem.parent_id
                    ?.ifEmpty { null }
                    ?.let(Uuid::parse)
                    ?.let(newSafeItemIdsByOldOnes::get),
                isFavorite = archiveSafeItem.is_favorite,
                updatedAt = Instant.parse(archiveSafeItem.updated_at),
                position = archiveSafeItem.position,
                iconId = archiveSafeItem.icon_id?.ifEmpty { null }?.let(Uuid::parse),
                encColor = archiveSafeItem.enc_color.toByteArrayOrNull(),
                deletedAt = archiveSafeItem.deleted_at?.ifEmpty { null }?.let { Instant.parse(it) },
                deletedParentId = if (archiveSafeItem.deleted_at?.ifEmpty { null } != null) {
                    archiveSafeItem.deleted_parent_id?.ifEmpty { null }?.let {
                        newSafeItemIdsByOldOnes[Uuid.parse(it)]
                    }
                } else {
                    null
                },
                indexAlpha = importCacheDataSource.allItemAlphaIndices[newItemId]!!,
                createdAt = Instant.parse(archiveSafeItem.created_at),
                safeId = safeId,
            )
        }
    }

    private fun mapSafeItemFieldsFromArchive(
        archiveSafeFieldItems: List<ArchiveSafeItemField>,
    ): List<SafeItemField> = archiveSafeFieldItems.map { archiveSafeItemField ->
        SafeItemField(
            id = Uuid.parse(archiveSafeItemField.id),
            encName = archiveSafeItemField.enc_name.toByteArrayOrNull(),
            position = archiveSafeItemField.position,
            itemId = Uuid.parse(archiveSafeItemField.item_id),
            encPlaceholder = archiveSafeItemField.enc_placeholder.toByteArrayOrNull(),
            encValue = archiveSafeItemField.enc_value.toByteArrayOrNull(),
            showPrediction = archiveSafeItemField.show_prediction,
            encKind = archiveSafeItemField.enc_kind.toByteArrayOrNull(),
            updatedAt = Instant.parse(archiveSafeItemField.updated_at),
            isItemIdentifier = archiveSafeItemField.is_item_identifier,
            encFormattingMask = archiveSafeItemField.formatting_mask.toByteArrayOrNull(),
            encSecureDisplayMask = archiveSafeItemField.secure_display_mask.toByteArrayOrNull(),
            isSecured = archiveSafeItemField.is_secured,
            encThumbnailFileName = null,
        )
    }

    private suspend fun mapContactFromArchive(archiveContacts: List<ArchiveBubblesContact>): List<Contact> = archiveContacts
        .map { contact ->
            val oldContactId = Uuid.parse(contact.id)
            val newContactId = importCacheDataSource.newContactIdsByOldOnes[oldContactId]!!
            Contact(
                id = newContactId,
                encName = contact.enc_name.toByteArray(),
                encSharedKey = contact.enc_shared_key.toByteArrayOrNull()?.let { ContactSharedKey(it) },
                updatedAt = Instant.parse(contact.updated_at),
                encSharingMode = contact.enc_sharing_mode.toByteArray(),
                sharedConversationId = Uuid.parse(contact.shared_conversation_id),
                consultedAt = Instant.parse(contact.consulted_at),
                safeId = safeRepository.currentSafeId().value,
                encResetConversationDate = contact.enc_reset_conversation_date.toByteArrayOrNull(),
            )
        }

    private fun mapConversationFromArchive(
        archiveConversations: List<ArchiveBubblesConversation>,
    ): List<EncConversation> = archiveConversations
        .map { conversation ->
            val oldContactId = Uuid.parse(conversation.id)
            val newConversationId = importCacheDataSource.newContactIdsByOldOnes[oldContactId]!!
            EncConversation(
                id = newConversationId,
                encPersonalPublicKey = conversation.enc_personal_public_key.toByteArray(),
                encPersonalPrivateKey = conversation.enc_personal_private_key.toByteArray(),
                encMessageNumber = conversation.enc_message_number.toByteArray(),
                encSequenceNumber = conversation.enc_sequence_number.toByteArray(),
                encRootKey = conversation.enc_root_key.toByteArrayOrNull(),
                encSendingChainKey = conversation.enc_sending_chain_key.toByteArrayOrNull(),
                encReceiveChainKey = conversation.enc_receive_chain_key.toByteArrayOrNull(),
                encLastContactPublicKey = conversation.enc_last_contact_public_key.toByteArrayOrNull(),
                encReceivedLastMessageNumber = conversation.enc_received_last_message_number.toByteArrayOrNull(),
            )
        }

    private suspend fun mapSafeMessageFromArchive(
        archiveSafeMessages: List<ArchiveBubblesMessage>,
    ): Map<Float, SafeMessage> = archiveSafeMessages
        .associate { safeMessage ->
            val oldContactId = Uuid.parse(safeMessage.from_contact_id)
            val newContactId = importCacheDataSource.newContactIdsByOldOnes[oldContactId]!!
            val oldMessageId = Uuid.parse(safeMessage.id)
            val newMessageId = importCacheDataSource.newMessageIdsByOldOnes[oldMessageId]!!

            safeMessage.order to SafeMessage(
                id = newMessageId,
                fromContactId = newContactId,
                encSentAt = safeMessage.enc_sent_at.toByteArray(),
                encContent = safeMessage.enc_content.toByteArray(),
                direction = when (safeMessage.direction) {
                    ArchiveBubblesMessage.MessageDirection.SENT -> MessageDirection.SENT
                    ArchiveBubblesMessage.MessageDirection.RECEIVED -> MessageDirection.RECEIVED
                },
                encChannel = safeMessage.enc_channel.toByteArrayOrNull(),
                isRead = safeMessage.is_read,
                encSafeItemId = safeMessage.enc_safe_item_id.toByteArrayOrNull()?.let {
                    reEncryptMessageItemId(
                        encSafeItemId = it,
                        oldContactId = oldContactId,
                        newContactId = newContactId,
                    )
                },
            )
        }

    private suspend fun reEncryptMessageItemId(
        encSafeItemId: ByteArray,
        oldContactId: Uuid,
        newContactId: Uuid,
    ): ByteArray? {
        val oldKey = importCacheDataSource.oldContactKeys[oldContactId]!!
        val rawKey = importCryptoRepository.decrypt(oldKey.encKey, importCacheDataSource.archiveBubblesMasterKey!!)
        val oldId = importCryptoRepository.decrypt(encSafeItemId, rawKey).toUuid()
        // we drop the safe item id if the item does not exist in the archive (removed item)
        val newId = importCacheDataSource.newItemIdsByOldOnes[oldId] ?: return null
        val key = importCacheDataSource.reEncryptedContactKeys[newContactId]!!
        return bubblesCryptoRepository.localEncrypt(key, EncryptEntry(newId))
    }

    private fun buildAppendItemName(): String =
        "$DefaultParentItem ${formatAppendItemDateTime(clock.now())}"

    companion object {
        private const val DefaultParentItem: String = "Import"
    }
}

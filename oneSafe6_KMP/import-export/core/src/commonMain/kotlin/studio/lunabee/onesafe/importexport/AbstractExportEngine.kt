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

import com.lunabee.onesafe.proto.ArchiveProtoConstants
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.transform
import kotlinx.io.files.Path
import kotlinx.io.files.SystemFileSystem
import okio.ByteString.Companion.toByteString
import studio.lunabee.bubbles.domain.model.contact.Contact
import studio.lunabee.bubbles.domain.model.contactkey.ContactLocalKey
import studio.lunabee.core.model.LBFlowResult
import studio.lunabee.messaging.domain.model.EncConversation
import studio.lunabee.messaging.domain.model.MessageDirection
import studio.lunabee.messaging.domain.model.SafeMessage
import studio.lunabee.onesafe.domain.model.importexport.ExportProgress
import studio.lunabee.onesafe.domain.model.importexport.OSArchiveKind
import studio.lunabee.onesafe.domain.model.safeitem.SafeItemField
import studio.lunabee.onesafe.domain.model.safeitem.SafeItemKey
import studio.lunabee.onesafe.error.OSImportExportError
import studio.lunabee.onesafe.importexport.engine.ExportEngine
import studio.lunabee.onesafe.importexport.model.ExportData
import studio.lunabee.onesafe.importexport.model.ExportInfo
import studio.lunabee.onesafe.importexport.model.ExportItem
import studio.lunabee.onesafe.importexport.model.ExportSuccessResult
import studio.lunabee.onesafe.proto.Archive
import studio.lunabee.onesafe.proto.ArchiveBubblesContact
import studio.lunabee.onesafe.proto.ArchiveBubblesContactKey
import studio.lunabee.onesafe.proto.ArchiveBubblesConversation
import studio.lunabee.onesafe.proto.ArchiveBubblesMessage
import studio.lunabee.onesafe.proto.ArchiveMetadata
import studio.lunabee.onesafe.proto.ArchiveMetadata.ArchiveKind
import studio.lunabee.onesafe.proto.ArchiveSafeItem
import studio.lunabee.onesafe.proto.ArchiveSafeItemField
import studio.lunabee.onesafe.proto.ArchiveSafeItemKey
import studio.lunabee.onesafe.use
import kotlin.time.Clock

/**
 * Core implementation of [ExportEngine] shared with export and share features
 */
abstract class AbstractExportEngine(
    private val fileDispatcher: CoroutineDispatcher,
) : ExportEngine {

    // TODO factorize flow chaining
    protected fun createExportArchiveContent(
        dataHolderFolder: Path,
        data: ExportData,
        archiveKind: OSArchiveKind,
        exportInfo: ExportInfo,
    ): Flow<LBFlowResult<ExportSuccessResult>> = flow {
        dataHolderFolder.recreateDirectory()
        val errors = mutableListOf<OSImportExportError>()
        val computeFlow = createArchiveMetadataFile(
            folderDestination = dataHolderFolder,
            platformInfo = exportInfo.fromPlatformVersion,
            itemCount = data.safeItemsWithKeys.size,
            archiveKind = archiveKind.toProtoArchiveKind(),
            contactCount = data.bubblesContactsWithKey.size,
        ).transform { result ->
            when (result) {
                is LBFlowResult.Failure -> emit(result)

                is LBFlowResult.Loading -> emit(result)

                is LBFlowResult.Success -> {
                    when (val data = result.successData) {
                        is ExportSuccessResult.Failure -> errors += data.errors

                        ExportSuccessResult.Success -> {
                            // no-op
                        }
                    }
                    emitAll(
                        createArchiveData(
                            folderDestination = dataHolderFolder,
                            safeItemsWithKeys = data.safeItemsWithKeys,
                            safeItemFields = data.safeItemFields,
                            contactsWithKeys = data.bubblesContactsWithKey,
                            bubblesConversations = data.bubblesConversation,
                            bubblesMessages = data.bubblesMessages,
                            exportInfo = exportInfo,
                        ),
                    )
                }
            }
        }.transform { result ->
            when (result) {
                is LBFlowResult.Failure -> emit(result)

                is LBFlowResult.Loading -> emit(result)

                is LBFlowResult.Success -> {
                    when (val data = result.successData) {
                        is ExportSuccessResult.Failure -> errors += data.errors

                        ExportSuccessResult.Success -> {
                            // no-op
                        }
                    }
                    emitAll(
                        copyIconFilesToExportFolder(
                            icons = data.icons,
                            folderDestination = dataHolderFolder,
                        ),
                    )
                }
            }
        }.transform { result ->
            when (result) {
                is LBFlowResult.Failure -> emit(result)

                is LBFlowResult.Loading -> emit(result)

                is LBFlowResult.Success -> {
                    when (val data = result.successData) {
                        is ExportSuccessResult.Failure -> errors += data.errors

                        ExportSuccessResult.Success -> {
                            // no-op
                        }
                    }
                    emitAll(
                        copyFilesToExportFolder(
                            files = data.files,
                            folderDestination = dataHolderFolder,
                        ),
                    )
                }
            }
        }.map { result ->
            when (result) {
                is LBFlowResult.Failure -> result

                is LBFlowResult.Loading -> result

                is LBFlowResult.Success -> {
                    when (val data = result.successData) {
                        is ExportSuccessResult.Failure -> errors += data.errors

                        ExportSuccessResult.Success -> {
                            // no-op
                        }
                    }
                    if (errors.isNotEmpty()) {
                        LBFlowResult.Success(ExportSuccessResult.Failure(errors))
                    } else {
                        LBFlowResult.Success(ExportSuccessResult.Success)
                    }
                }
            }
        }

        emitAll(computeFlow)
    }.flowOn(fileDispatcher)

    /**
     * Create metadata file that will be wrapped into the final archive.
     * This file is not encrypted. It contains data for UI during import.
     */
    private fun createArchiveMetadataFile(
        folderDestination: Path,
        platformInfo: String,
        itemCount: Int,
        contactCount: Int,
        archiveKind: ArchiveKind,
    ): Flow<LBFlowResult<ExportSuccessResult>> = flow {
        emit(LBFlowResult.Loading(progress = ExportProgress.BuildMetadata.value()))
        val archiveMetadata = createArchiveMetadata(
            safeItemCount = itemCount,
            platformInfo = platformInfo,
            kind = archiveKind,
            contactCount = contactCount,
        )
        Path(folderDestination, ArchiveConstants.MetadataFile)
            .writeBytes(ArchiveMetadata.ADAPTER.encode(archiveMetadata))
        emit(LBFlowResult.Success(ExportSuccessResult.Success))
    }.catch { e ->
        emit(
            LBFlowResult
                .Failure(throwable = OSImportExportError(code = OSImportExportError.Code.EXPORT_METADATA_FAILURE, cause = e)),
        )
    }

    /**
     * Create data file that will be wrapped into the final archive.
     */
    @Suppress("LongParameterList")
    private fun createArchiveData(
        folderDestination: Path,
        safeItemsWithKeys: Map<ExportItem, SafeItemKey>,
        safeItemFields: List<SafeItemField>,
        contactsWithKeys: Map<Contact, ContactLocalKey>,
        bubblesConversations: List<EncConversation>,
        bubblesMessages: List<SafeMessage>,
        exportInfo: ExportInfo,
    ) = flow {
        emit(LBFlowResult.Loading(progress = ExportProgress.BuildData.value()))
        val safeItemKeysToExport: List<ArchiveSafeItemKey> =
            createArchiveSafeItemKeys(safeItemsWithKeys.values.toList())
        val safeItemFieldsToExport: List<ArchiveSafeItemField> =
            createArchiveSafeItemFields(safeItemFields)
        val safeItemsToExport: List<ArchiveSafeItem> =
            createArchiveSafeItems(safeItemsWithKeys.keys.toList())
        val contactsToExport: List<ArchiveBubblesContact> = createArchiveBubblesContacts(
            contactsWithKeys.keys
                .toList(),
        )
        val conversationsToExport: List<ArchiveBubblesConversation> = createArchiveBubblesConversations(
            bubblesConversations,
        )
        val messagesToExport: List<ArchiveBubblesMessage> = createArchiveBubblesMessage(bubblesMessages)
        val contactKeysToExport: List<ArchiveBubblesContactKey> = createArchiveContactKey(contactsWithKeys)
        val archiveData = Archive(
            salt = exportInfo.exportSalt.use { it.toByteString() },
            items = safeItemsToExport,
            fields = safeItemFieldsToExport,
            keys = safeItemKeysToExport,
            contacts = contactsToExport,
            messages = messagesToExport,
            contact_keys = contactKeysToExport,
            conversations = conversationsToExport,
            enc_bubbles_master_key = exportInfo.encBubblesMasterKey.toOkioByteStringOrEmpty(),
        )
        Path(folderDestination, ArchiveConstants.DataFile).writeBytes(Archive.ADAPTER.encode(archiveData))
        emit(LBFlowResult.Success(ExportSuccessResult.Success))
    }.catch { e ->
        emit(
            LBFlowResult
                .Failure(throwable = OSImportExportError(code = OSImportExportError.Code.EXPORT_DATA_FAILURE, cause = e)),
        )
    }

    /**
     * Take all the icons files from current installation and copy it into the export icon folder.
     */
    private fun copyIconFilesToExportFolder(icons: Set<Path>, folderDestination: Path): Flow<LBFlowResult<ExportSuccessResult>> = flow {
        emit(LBFlowResult.Loading(progress = ExportProgress.CopyIcons.value()))
        val iconFolder = Path(folderDestination, ArchiveConstants.IconFolder)
        if (!SystemFileSystem.exists(iconFolder)) SystemFileSystem.createDirectories(iconFolder)
        val errors = mutableListOf<OSImportExportError>()
        icons.forEach { file ->
            try {
                file.copyTo(target = Path(iconFolder, file.name))
            } catch (e: Exception) {
                errors += OSImportExportError.Code.EXPORT_FILE_ICON_NOT_FOUND.get(cause = e)
            }
        }
        if (errors.isEmpty()) {
            emit(LBFlowResult.Success(ExportSuccessResult.Success))
        } else {
            emit(LBFlowResult.Success(ExportSuccessResult.Failure(errors)))
        }
    }.catch { e ->
        emit(LBFlowResult.Failure(throwable = OSImportExportError(code = OSImportExportError.Code.EXPORT_FILE_UNKNOWN_FAILURE, cause = e)))
    }

    /**
     * Take all the files from current installation and copy it into the export file folder.
     */
    private fun copyFilesToExportFolder(files: Set<Path>, folderDestination: Path): Flow<LBFlowResult<ExportSuccessResult>> = flow {
        emit(LBFlowResult.Loading(progress = ExportProgress.CopyIcons.value()))
        val fileFolder = Path(folderDestination, ArchiveConstants.FileFolder)
        if (!SystemFileSystem.exists(fileFolder)) SystemFileSystem.createDirectories(fileFolder)
        val errors = mutableListOf<OSImportExportError>()
        files.forEach { file ->
            try {
                file.copyTo(target = Path(fileFolder, file.name))
            } catch (e: Exception) {
                errors += OSImportExportError.Code.EXPORT_FILE_FIELD_FILE_NOT_FOUND.get(cause = e)
            }
        }
        if (errors.isEmpty()) {
            emit(LBFlowResult.Success(ExportSuccessResult.Success))
        } else {
            emit(LBFlowResult.Success(ExportSuccessResult.Failure(errors)))
        }
    }.catch { e ->
        emit(LBFlowResult.Failure(throwable = OSImportExportError(code = OSImportExportError.Code.EXPORT_FILE_UNKNOWN_FAILURE, cause = e)))
    }

    private fun createArchiveSafeItemKeys(safeItemKeys: List<SafeItemKey>): List<ArchiveSafeItemKey> = safeItemKeys
        .map { safeItemKey ->
            ArchiveSafeItemKey(
                id = safeItemKey.id.toString(),
                value_ = safeItemKey.encValue.toByteString(),
            )
        }

    private fun createArchiveSafeItemFields(safeItemFields: List<SafeItemField>): List<ArchiveSafeItemField> = safeItemFields
        .map { safeItemField ->
            ArchiveSafeItemField(
                id = safeItemField.id.toString(),
                created_at = safeItemField.updatedAt.toString(),
                item_id = safeItemField.itemId.toString(),
                enc_kind = safeItemField.encKind.toOkioByteStringOrEmpty(),
                enc_name = safeItemField.encName.toOkioByteStringOrEmpty(),
                enc_placeholder = safeItemField.encPlaceholder.toOkioByteStringOrEmpty(),
                enc_value = safeItemField.encValue.toOkioByteStringOrEmpty(),
                position = safeItemField.position,
                show_prediction = safeItemField.showPrediction,
                // TODO create date in field
                updated_at = safeItemField.updatedAt.toString(),
                is_item_identifier = safeItemField.isItemIdentifier,
                formatting_mask = safeItemField.encFormattingMask.toOkioByteStringOrEmpty(),
                secure_display_mask = safeItemField.encSecureDisplayMask.toOkioByteStringOrEmpty(),
                is_secured = safeItemField.isSecured,
            )
        }

    private fun createArchiveMetadata(
        safeItemCount: Int,
        contactCount: Int,
        platformInfo: String,
        kind: ArchiveKind,
    ): ArchiveMetadata = ArchiveMetadata(
        archive_version = ArchiveProtoConstants.ArchiveSpecVersion,
        archive_kind = kind,
        from_platform = platformInfo,
        is_from_one_safe_plus = false,
        items_count = safeItemCount,
        bubbles_contacts_count = contactCount,
        created_at = Clock.System.now().toString(),
    )

    private fun createArchiveSafeItems(items: List<ExportItem>): List<ArchiveSafeItem> = items.map { item ->
        ArchiveSafeItem(
            id = item.id.toString(),
            created_at = item.createdAt.toString(),
            deleted_at = item.deletedAt?.toString().orEmpty(),
            deleted_parent_id = item.deletedParentId?.toString().orEmpty(),
            enc_color = item.encColor.toOkioByteStringOrEmpty(),
            icon_id = item.iconId?.toString().orEmpty(),
            enc_name = item.encName.toOkioByteStringOrEmpty(),
            parent_id = item.parentId?.toString().orEmpty(),
            is_favorite = item.isFavorite,
            updated_at = item.updatedAt.toString(),
            position = item.position,
        )
    }

    private fun createArchiveBubblesContacts(contacts: List<Contact>): List<ArchiveBubblesContact> = contacts
        .map { contact ->
            ArchiveBubblesContact(
                id = contact.id.toHexDashString(),
                enc_name = contact.encName.toByteString(),
                enc_shared_key = contact.encSharedKey?.encKey.toOkioByteStringOrEmpty(),
                updated_at = contact.updatedAt.toString(),
                enc_sharing_mode = contact.encSharingMode.toByteString(),
                shared_conversation_id = contact.sharedConversationId.toHexDashString(),
                consulted_at = contact.consultedAt?.toString().orEmpty(),
                enc_reset_conversation_date = contact.encResetConversationDate.toOkioByteStringOrEmpty(),
            )
        }

    private fun createArchiveBubblesConversations(
        conversations: List<EncConversation>,
    ): List<ArchiveBubblesConversation> = conversations.map { conversation ->
        ArchiveBubblesConversation(
            id = conversation.id.toHexDashString(),
            enc_personal_public_key = conversation.encPersonalPublicKey.toByteString(),
            enc_personal_private_key = conversation.encPersonalPrivateKey.toByteString(),
            enc_message_number = conversation.encMessageNumber.toByteString(),
            enc_sequence_number = conversation.encSequenceNumber.toByteString(),
            enc_root_key = conversation.encRootKey.toOkioByteStringOrEmpty(),
            enc_sending_chain_key = conversation.encSendingChainKey.toOkioByteStringOrEmpty(),
            enc_receive_chain_key = conversation.encReceiveChainKey.toOkioByteStringOrEmpty(),
            enc_last_contact_public_key = conversation.encLastContactPublicKey.toOkioByteStringOrEmpty(),
            enc_received_last_message_number = conversation.encReceivedLastMessageNumber.toOkioByteStringOrEmpty(),
        )
    }

    private fun createArchiveBubblesMessage(messages: List<SafeMessage>): List<ArchiveBubblesMessage> = messages
        .mapIndexed { index, message ->
            ArchiveBubblesMessage(
                id = message.id.toHexDashString(),
                from_contact_id = message.fromContactId.toHexDashString(),
                enc_content = message.encContent.toByteString(),
                enc_sent_at = message.encSentAt.toByteString(),
                direction = when (message.direction) {
                    MessageDirection.SENT -> ArchiveBubblesMessage.MessageDirection.SENT
                    MessageDirection.RECEIVED -> ArchiveBubblesMessage.MessageDirection.RECEIVED
                },
                enc_channel = message.encChannel.toOkioByteStringOrEmpty(),
                is_read = message.isRead,
                enc_safe_item_id = message.encSafeItemId.toOkioByteStringOrEmpty(),
                order = index.toFloat(),
            )
        }

    private fun createArchiveContactKey(contactKeys: Map<Contact, ContactLocalKey>): List<ArchiveBubblesContactKey> {
        return contactKeys.map { (contact, contactKey) ->
            ArchiveBubblesContactKey(
                contact_id = contact.id.toHexDashString(),
                enc_local_key = contactKey.encKey.toByteString(),
            )
        }
    }
}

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

import android.content.Context
import studio.lunabee.core.model.LBFlowResult
import studio.lunabee.logger.LBLogger
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.android.testing.BindValue
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.UninstallModules
import io.mockk.every
import io.mockk.mockkObject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.last
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import studio.lunabee.bubbles.domain.repository.ContactRepository
import studio.lunabee.bubbles.domain.usecase.ContactLocalDecryptUseCase
import studio.lunabee.compose.androidtest.helper.LbcFolderResource
import studio.lunabee.compose.androidtest.helper.LbcResourcesHelper
import studio.lunabee.di.CryptoConstantsTestModule
import studio.lunabee.messaging.domain.repository.ConversationRepository
import studio.lunabee.messaging.domain.repository.MessageRepository
import studio.lunabee.onesafe.cryptography.android.CryptoConstants
import studio.lunabee.onesafe.cryptography.android.PBKDF2JceHashEngine
import studio.lunabee.onesafe.cryptography.android.PasswordHashEngine
import studio.lunabee.onesafe.domain.Constant
import studio.lunabee.onesafe.domain.model.importexport.ImportMetadata
import studio.lunabee.onesafe.domain.model.importexport.ImportMode
import studio.lunabee.onesafe.domain.model.safeitem.SafeItemFieldKind
import studio.lunabee.onesafe.domain.model.search.IndexWordEntry
import studio.lunabee.onesafe.domain.model.search.ItemFieldDataToIndex
import studio.lunabee.onesafe.domain.repository.IndexWordEntryRepository
import studio.lunabee.onesafe.domain.repository.SafeItemFieldRepository
import studio.lunabee.onesafe.domain.repository.SafeItemRepository
import studio.lunabee.onesafe.domain.usecase.item.ItemDecryptUseCase
import studio.lunabee.onesafe.domain.usecase.item.SortItemNameUseCase
import studio.lunabee.onesafe.domain.usecase.search.CreateIndexWordEntriesFromItemFieldUseCase
import studio.lunabee.onesafe.domain.usecase.search.CreateIndexWordEntriesFromItemUseCase
import studio.lunabee.onesafe.domain.utils.CrossSafeData
import studio.lunabee.onesafe.error.OSImportExportError
import studio.lunabee.onesafe.files.asPath
import studio.lunabee.onesafe.files.exists
import studio.lunabee.onesafe.files.inputStream
import studio.lunabee.onesafe.test.InitialTestState
import studio.lunabee.onesafe.test.OSHiltUnitTest
import studio.lunabee.onesafe.test.assertFailure
import studio.lunabee.onesafe.test.assertSuccess
import studio.lunabee.onesafe.test.assertThrows
import studio.lunabee.onesafe.test.firstSafeId
import studio.lunabee.onesafe.test.testUUIDs
import java.io.File
import java.nio.ByteBuffer
import kotlin.uuid.Uuid
import javax.inject.Inject
import kotlin.random.Random
import kotlin.system.measureTimeMillis
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

private val logger = LBLogger.get<ImportEngineImplTest>()

@HiltAndroidTest
@UninstallModules(CryptoConstantsTestModule::class)
class ImportEngineImplTest : OSHiltUnitTest() {
    @get:Rule
    override val hiltRule: HiltAndroidRule = HiltAndroidRule(this)

    @BindValue
    val hashEngine: PasswordHashEngine = PBKDF2JceHashEngine(Dispatchers.Default, CryptoConstants.PBKDF2Iterations)

    @Inject @ApplicationContext
    lateinit var context: Context

    @Inject lateinit var importEngine: ImportEngineImpl

    @Inject lateinit var safeItemRepository: SafeItemRepository

    @Inject lateinit var decryptUseCase: ItemDecryptUseCase

    @Inject lateinit var safeItemFieldRepository: SafeItemFieldRepository

    override val initialTestState: InitialTestState = InitialTestState.Home()

    @Inject lateinit var createIndexWordEntriesFromItemUseCase: CreateIndexWordEntriesFromItemUseCase

    @Inject lateinit var createIndexWordEntriesFromItemFieldUseCase: CreateIndexWordEntriesFromItemFieldUseCase

    @Inject lateinit var indexWordEntryRepository: IndexWordEntryRepository

    @Inject lateinit var sortItemNameUseCase: SortItemNameUseCase

    @Inject lateinit var contactRepository: ContactRepository

    @Inject lateinit var messageRepository: MessageRepository

    @Inject lateinit var conversationRepository: ConversationRepository

    @Inject lateinit var contactLocalDecryptUseCase: ContactLocalDecryptUseCase

    @Test
    fun import_data_test() {
        runTest {
            val testFolder: File
            val copyResourceExecTime = measureTimeMillis {
                testFolder = File(context.cacheDir, "testArchiveExtracted")
                LbcResourcesHelper.copyFolderResourceToDeviceFile(
                    folderResources = ResourcesToCopy,
                    context = context,
                    deviceDestinationFile = testFolder,
                )
            }
            // TODO use benchmark for additional performance test
            logger.d("[copyLbcFolderResourceToDeviceFile] $copyResourceExecTime ms")

            val metadata: ImportMetadata
            val metadataExecTime = measureTimeMillis {
                metadata = importEngine.getMetadata(testFolder.asPath())
            }
            logger.d("[getMetadata] $metadataExecTime ms")

            val authResult: LBFlowResult<Unit>
            val authExecTime = measureTimeMillis {
                authResult = importEngine
                    .authenticateAndExtractData(
                        archiveExtractedDirectory = testFolder.asPath(),
                        password = "a".toCharArray(),
                    ).last()
            }
            logger.d("[authenticateAndExtractData] $authExecTime ms")
            assertSuccess(authResult)

            importEngine.setDataToImport(importBubbles = true, importItems = true)

            val prepareDataImportResult: LBFlowResult<Unit>
            val prepareDataExecTime = measureTimeMillis {
                prepareDataImportResult = importEngine
                    .prepareDataForImport(
                        archiveExtractedDirectory = testFolder.asPath(),
                        mode = ImportMode.Replace,
                    ).last()
            }
            logger.d("[prepareDataForImport] $prepareDataExecTime ms")
            assertSuccess(prepareDataImportResult)

            val saveImportDataResult: LBFlowResult<Uuid?>
            val saveExecTime = measureTimeMillis {
                saveImportDataResult = importEngine.saveImportData(mode = ImportMode.Replace).last()
            }
            logger.d("[saveImportData] $saveExecTime ms")
            assertSuccess(saveImportDataResult)

            val totalImportTime = metadataExecTime + authExecTime + prepareDataExecTime + saveExecTime
            logger.d("[Total import time for ${metadata.itemCount}] $totalImportTime ms")

            // Check that all elements are saved.
            assertEquals(expected = metadata.itemCount, actual = safeItemRepository.getAllSafeItemIds(firstSafeId).size)

            val expectedSearchIndex = mutableListOf<IndexWordEntry>()
            // Check that all elements are readable.
            val allSafeItems = safeItemRepository.getAllSafeItems(firstSafeId)
            allSafeItems.forEach { safeItem ->
                // Check that name is readable.
                safeItem.encName?.let {
                    val nameResult = decryptUseCase(it, safeItem.id, String::class)
                    assertSuccess(nameResult)
                    nameResult.data?.let { name ->
                        expectedSearchIndex.addAll(createIndexWordEntriesFromItemUseCase(name, safeItem.id))
                    }
                }

                // Check that icon file exists.
                safeItem.iconId?.toString()?.let { iconId ->
                    val file = iconRepository.getIcon(iconId = iconId)
                    file.inputStream().use { inputStream ->
                        assertSuccess(decryptUseCase(inputStream.readBytes(), safeItem.id, ByteArray::class))
                    }
                    assertTrue(file.exists())
                }

                val itemFieldDataToIndex = mutableListOf<ItemFieldDataToIndex>()
                // Check that items fields are readable.
                safeItemFieldRepository.getSafeItemFields(itemId = safeItem.id).forEach { safeItemField ->
                    safeItemField.encName?.let {
                        val nameResult = decryptUseCase(it, safeItem.id, String::class)
                        assertSuccess(nameResult)
                    }
                    var value = ""
                    safeItemField.encValue?.let {
                        val valueResult = decryptUseCase(it, safeItem.id, String::class)
                        value = valueResult.data!!
                        assertSuccess(valueResult)
                    }

                    safeItemField.encKind?.let {
                        val kind = decryptUseCase(it, safeItem.id, String::class).data
                        if (SafeItemFieldKind.fromString(kind!!).isKindFile()) {
                            val file = fileRepository
                                .getFile(fileId = value.substringBefore(Constant.FileTypeExtSeparator))
                            file.inputStream().use { inputStream ->
                                assertSuccess(decryptUseCase(inputStream.readBytes(), safeItem.id, ByteArray::class))
                            }
                            assertTrue(file.exists())
                        } else {
                            itemFieldDataToIndex += ItemFieldDataToIndex(value, safeItemField.isSecured, safeItem.id, safeItemField.id)
                        }
                    }

                    safeItemField.encThumbnailFileName?.let {
                        val valueResult = decryptUseCase(it, safeItem.id, String::class)
                        value = valueResult.data!!
                        assertSuccess(valueResult)
                    }
                }
                expectedSearchIndex.addAll(createIndexWordEntriesFromItemFieldUseCase(itemFieldDataToIndex))
            }

            val allContacts = contactRepository.getAllContactsFlow(firstSafeId.value).first()
            allContacts.forEach { contact ->
                assertSuccess(contactLocalDecryptUseCase(contact.encName, contact.id, String::class))
                assertNotEquals(null, conversationRepository.getConversation(contact.id))
                val allMessages = messageRepository.getAllByContact(contactId = contact.id)
                allMessages.forEach { message ->
                    assertSuccess(contactLocalDecryptUseCase(message.encContent, contactId = contact.id, String::class))
                }
            }

            println(
                allSafeItems
                    .map { item ->
                        item.encName?.let { decryptUseCase(it, item.id, String::class) }?.data!!
                    }.joinToString("\n"),
            )

            // Check alphabetic index respects sortItemNameUseCase
            val idNameList = allSafeItems
                .map { item ->
                    item.id to item.encName?.let { decryptUseCase(it, item.id, String::class) }?.data!!
                }
            val expectedIndex = sortItemNameUseCase(idNameList)
            val actualIndices = allSafeItems
                .associate { item ->
                    item.id to item.indexAlpha
                }
            expectedIndex.forEach { (id, idx) ->
                assertEquals(idx, actualIndices[id])
            }

            // Check index in database vs what we expect to get
            val expected = cryptoRepository.decryptIndexWord(expectedSearchIndex.map { it.encWord }).toHashSet()
            val encWords = indexWordEntryRepository.getAll(firstSafeId).first().map { it.encWord }
            val actual = cryptoRepository.decryptIndexWord(encWords).toHashSet()
            assertEquals(expected, actual)
        }
    }

    @Test
    fun authenticate_test() {
        runTest {
            val testFolder = File(context.cacheDir, "testArchiveExtracted")
            LbcResourcesHelper.copyFolderResourceToDeviceFile(
                folderResources = ResourcesToCopy,
                context = context,
                deviceDestinationFile = testFolder,
            )
            importEngine.getMetadata(testFolder.asPath())

            val authResult: LBFlowResult<Unit> = importEngine
                .authenticateAndExtractData(
                    archiveExtractedDirectory = testFolder.asPath(),
                    password = "a".toCharArray(),
                ).last()

            assertSuccess(authResult)
        }
    }

    @Test
    fun authenticate_wrong_credentials_test() {
        runTest {
            val testFolder = File(context.cacheDir, "testArchiveExtracted")
            LbcResourcesHelper.copyFolderResourceToDeviceFile(
                folderResources = ResourcesToCopy,
                context = context,
                deviceDestinationFile = testFolder,
            )
            importEngine.getMetadata(testFolder.asPath())

            val authResultPassword: LBFlowResult<Unit> = importEngine
                .authenticateAndExtractData(
                    archiveExtractedDirectory = testFolder.asPath(),
                    password = "b".toCharArray(),
                ).last()

            assertFailure(authResultPassword)
        }
    }

    @Test
    fun authenticate_no_data_test() {
        runTest {
            val testFolder = File(context.cacheDir, "testArchiveExtracted")
            LbcResourcesHelper.copyFolderResourceToDeviceFile(
                folderResources = ResourcesToCopy,
                context = context,
                deviceDestinationFile = testFolder,
            )
            File(testFolder, ArchiveConstants.DataFile).delete()
            importEngine.getMetadata(testFolder.asPath())

            val authResult = importEngine
                .authenticateAndExtractData(
                    archiveExtractedDirectory = testFolder.asPath(),
                    password = "b".toCharArray(),
                ).last()

            val error = assertFailure(authResult).throwable as OSImportExportError
            assertEquals(OSImportExportError.Code.DATA_FILE_NOT_FOUND, error.code)
        }
    }

    @Test
    fun getMetadata_no_metadata_test() {
        runTest {
            val testFolder = File(context.cacheDir, "testArchiveExtracted")
            LbcResourcesHelper.copyFolderResourceToDeviceFile(
                folderResources = ResourcesToCopy,
                context = context,
                deviceDestinationFile = testFolder,
            )
            File(testFolder, ArchiveConstants.MetadataFile).delete()
            val error = assertThrows<OSImportExportError> {
                importEngine.getMetadata(testFolder.asPath())
            }
            assertEquals(OSImportExportError.Code.METADATA_FILE_NOT_FOUND, error.code)
        }
    }

    @OptIn(CrossSafeData::class)
    @Test
    fun import_orphan_icon_test() {
        runTest {
            val testFolder = File(context.cacheDir, "testArchiveExtracted")
            LbcResourcesHelper.copyFolderResourceToDeviceFile(
                folderResources = ResourcesToCopy,
                context = context,
                deviceDestinationFile = testFolder,
            )
            val iconDir = File(testFolder, IconFolder)
            val expectedIconsCount = iconDir.list()?.size
            val orphanIconId = testUUIDs.last()
            val orphanIcon = File(iconDir, orphanIconId.toString())
            orphanIcon.writeBytes(ByteArray(50) { it.toByte() })

            val importResult = importFlow(testFolder)
            assertSuccess(importResult)

            val actualIconsCount = iconRepository.getAllIcons().size
            assertEquals(expectedIconsCount, actualIconsCount)
        }
    }

    @Test
    fun import_file_orphan_test() {
        runTest {
            val testFolder = File(context.cacheDir, "testArchiveExtracted")
            LbcResourcesHelper.copyFolderResourceToDeviceFile(
                folderResources = ResourcesToCopy,
                context = context,
                deviceDestinationFile = testFolder,
            )
            val fileDir = File(testFolder, FileFolder)

            val expectedFilesCount = fileDir.list()?.size?.plus(1)
            val orphanFileId = testUUIDs.last()
            val orphanFile = File(fileDir, orphanFileId.toString())
            orphanFile.writeBytes(ByteArray(50) { it.toByte() }) // create an orphan file (file without field associated)

            val importResult = importFlow(testFolder)
            assertSuccess(importResult)

            val encFilesDir = File(context.filesDir, "files")
            val actualFilesCount = encFilesDir.listFiles()?.count() ?: 0
            assertEquals(expectedFilesCount, actualFilesCount)
        }
    }

    @Test
    fun import_file_wrong_kind_test() {
        mockkObject(SafeItemFieldKind.Companion)

        every { SafeItemFieldKind.fromString(any()) } answers {
            if (args[0] == SafeItemFieldKind.Photo.id) {
                SafeItemFieldKind.Unknown("unknown_id") // replace photo kind by Unknown
            } else {
                callOriginal()
            }
        }

        runTest {
            val testFolder = File(context.cacheDir, "testArchiveExtracted")
            LbcResourcesHelper.copyFolderResourceToDeviceFile(
                folderResources = ResourcesToCopy,
                context = context,
                deviceDestinationFile = testFolder,
            )
            val fileDir = File(testFolder, FileFolder)

            val expectedFilesCount = fileDir.list()?.size
            val importResult = importFlow(testFolder)
            assertSuccess(importResult)

            val encFilesDir = File(context.filesDir, "files")
            val actualFilesCount = encFilesDir.listFiles()?.count() ?: 0
            assertEquals(expectedFilesCount, actualFilesCount)
        }
    }

    private suspend fun importFlow(testFolder: File): LBFlowResult<Uuid?> {
        importEngine
            .authenticateAndExtractData(
                archiveExtractedDirectory = testFolder.asPath(),
                password = "a".toCharArray(),
            ).last()

        importEngine.setDataToImport(importBubbles = true, importItems = true)
        importEngine
            .prepareDataForImport(
                archiveExtractedDirectory = testFolder.asPath(),
                mode = ImportMode.Replace,
            ).last()

        val saveImportDataResult = importEngine.saveImportData(mode = ImportMode.Replace).last()
        return saveImportDataResult
    }

    companion object {
        private const val ArchiveFolder: String = "testArchiveExtracted"
        private const val IconFolder: String = "icons"
        private const val FileFolder: String = "files"
        private const val DataFile: String = "data"
        private const val MetadataFile: String = "metadata"

        // Don't use common's testUUIDs to match the test archive
        private val importTestUUIDs: List<Uuid> by lazy {
            val random = Random(0)
            val randomBytes = ByteArray(16)
            val buffer = ByteBuffer.wrap(randomBytes)
            (0..10).map {
                random.nextBytes(randomBytes)
                randomBytes[6] = (randomBytes[6].toInt() and 0x0f).toByte() // clear version
                randomBytes[6] = (randomBytes[6].toInt() or 0x40).toByte() // set to version 4
                randomBytes[8] = (randomBytes[8].toInt() and 0x3f).toByte() // clear variant
                randomBytes[8] = (randomBytes[8].toInt() or 0x80).toByte() // set to IETF variant
                val firstLong = buffer.long
                val secondLong = buffer.long
                buffer.rewind()
                Uuid.fromLongs(firstLong, secondLong)
            }
        }

        private val Icons: List<String> = importTestUUIDs.take(3).map { it.toString() }
        private val Files: List<String> = importTestUUIDs.take(3).map { it.toString() }
        private val ArchiveResource = LbcFolderResource(
            resourceName = ArchiveFolder,
            isDirectory = true,
            parentResource = null,
        )
        private val IconResource = LbcFolderResource(
            resourceName = IconFolder,
            isDirectory = true,
            parentResource = ArchiveResource,
        )
        private val FileResource = LbcFolderResource(
            resourceName = FileFolder,
            isDirectory = true,
            parentResource = ArchiveResource,
        )

        private val ResourcesToCopy: List<LbcFolderResource> = buildList {
            addAll(
                listOf(
                    LbcFolderResource(resourceName = IconFolder, isDirectory = true, parentResource = ArchiveResource),
                    LbcFolderResource(resourceName = FileFolder, isDirectory = true, parentResource = ArchiveResource),
                    LbcFolderResource(resourceName = DataFile, isDirectory = false, parentResource = ArchiveResource),
                    LbcFolderResource(resourceName = MetadataFile, isDirectory = false, parentResource = ArchiveResource),
                ),
            )
            addAll(Icons.map { LbcFolderResource(resourceName = it, isDirectory = false, parentResource = IconResource) })
            addAll(Files.map { LbcFolderResource(resourceName = it, isDirectory = false, parentResource = FileResource) })
        }
    }
}

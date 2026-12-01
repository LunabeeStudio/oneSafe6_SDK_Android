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
 */

package studio.lunabee.onesafe.di

import org.koin.core.module.dsl.singleOf
import org.koin.dsl.module
import studio.lunabee.bubbles.domain.crypto.BubblesCryptoEngine
import studio.lunabee.bubbles.domain.crypto.BubblesDataHashEngine
import studio.lunabee.bubbles.domain.crypto.BubblesKeyExchangeEngine
import studio.lunabee.bubbles.domain.crypto.BubblesRandomKeyProvider
import studio.lunabee.bubbles.domain.repository.BubblesSafeRepository
import studio.lunabee.bubbles.repository.BubblesMainCryptoRepository
import studio.lunabee.bubbles.repository.datasource.ContactKeyLocalDataSource
import studio.lunabee.bubbles.repository.datasource.ContactLocalDataSource
import studio.lunabee.messaging.domain.repository.MessagingSettingsRepository
import studio.lunabee.messaging.repository.datasource.ConversationLocalDatasource
import studio.lunabee.messaging.repository.datasource.DoubleRatchetKeyLocalDatasource
import studio.lunabee.messaging.repository.datasource.EnqueuedMessageLocalDataSource
import studio.lunabee.messaging.repository.datasource.HandShakeDataLocalDatasource
import studio.lunabee.messaging.repository.datasource.MessageLocalDataSource
import studio.lunabee.messaging.repository.datasource.MessageQueueLocalDatasource
import studio.lunabee.messaging.repository.datasource.SentMessageLocalDatasource
import studio.lunabee.onesafe.cryptography.CryptoDataMapper
import kotlin.time.Clock

@Suppress("LongParameterList")
fun logicModule(
    enqueuedMessageLocalDataSource: EnqueuedMessageLocalDataSource,
    handShakeDataLocalDatasource: HandShakeDataLocalDatasource,
    messageLocalDataSource: MessageLocalDataSource,
    sentMessageLocalDatasource: SentMessageLocalDatasource,
    contactKeyLocalDataSource: ContactKeyLocalDataSource,
    contactLocalDataSource: ContactLocalDataSource,
    bubblesSafeRepository: BubblesSafeRepository,
    messagingSettingsRepository: MessagingSettingsRepository,
    bubblesCryptoEngine: BubblesCryptoEngine,
    bubblesMainCryptoRepository: BubblesMainCryptoRepository,
    bubblesDataHashEngine: BubblesDataHashEngine,
    bubblesKeyExchangeEngine: BubblesKeyExchangeEngine,
    conversationLocalDatasource: ConversationLocalDatasource,
    doubleRatchetKeyLocalDatasource: DoubleRatchetKeyLocalDatasource,
    bubblesRandomKeyProvider: BubblesRandomKeyProvider,
    messageQueueLocalDatasource: MessageQueueLocalDatasource,
) = listOf(
    bubblesRepositoryModule(
        bubblesSafeRepository = bubblesSafeRepository,
    ),
    bubblesDatasourceModule(
        contactKeyLocalDataSource = contactKeyLocalDataSource,
        contactLocalDataSource = contactLocalDataSource,
    ),
    messagingDatasourceModule(
        sentMessageLocalDatasource = sentMessageLocalDatasource,
        messageLocalDataSource = messageLocalDataSource,
        handShakeDataLocalDatasource = handShakeDataLocalDatasource,
        enqueuedMessageLocalDataSource = enqueuedMessageLocalDataSource,
        conversationLocalDatasource = conversationLocalDatasource,
        doubleRatchetKeyLocalDatasource = doubleRatchetKeyLocalDatasource,
        messageQueueLocalDatasource = messageQueueLocalDatasource,
    ),
    messagingRepositoryModule(
        messagingSettingsRepository = messagingSettingsRepository,
    ),
    bubblesUseCaseModule,
    messagingUseCaseModule,
    doubleRatchetModule,
    // `roomLocalDataSourceModule` is compiled into the iOS framework but intentionally NOT
    // composed here — iOS consumes the KMP layer only for Bubbles + Messaging, whose datasources
    // are Swift Realm-backed and passed in via `bubblesDatasourceModule(...)` /
    // `messagingDatasourceModule(...)`. The Room-backed module is kept dormant so macOS (and a
    // future iOS migration to the KMP storage stack) can wire it in without re-introducing the
    // file.
    module {
        single<Clock> { Clock.System }
        singleOf(::CryptoDataMapper)
        single<BubblesCryptoEngine> { bubblesCryptoEngine }
        single<BubblesMainCryptoRepository> { bubblesMainCryptoRepository }
        single<BubblesDataHashEngine> { bubblesDataHashEngine }
        single<BubblesKeyExchangeEngine> { bubblesKeyExchangeEngine }
        single<BubblesRandomKeyProvider> { bubblesRandomKeyProvider }
    },
)

package studio.lunabee.onesafe.help.module

import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.flowOf
import studio.lunabee.core.model.LBFlowResult
import studio.lunabee.onesafe.domain.usecase.authentication.FinishSetupDatabaseEncryptionUseCase

@Module
@InstallIn(SingletonComponent::class)
object HelpTestModule {

    // The cipher key prompt runs this check in the background on start, behind a loading overlay that swallows taps and back
    // presses for as long as the real check takes: it finishes at once here so navigation is the only thing under test.
    @Provides
    fun provideFinishSetupDatabaseEncryptionUseCase(): FinishSetupDatabaseEncryptionUseCase = mockk {
        every { this@mockk.invoke() } returns flowOf(LBFlowResult.Success(FinishSetupDatabaseEncryptionUseCase.SuccessState.Noop))
    }
}

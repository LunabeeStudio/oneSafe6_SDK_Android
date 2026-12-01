package studio.lunabee.onesafe.help.lostkey

import androidx.compose.runtime.Composable
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import studio.lunabee.compose.presenter.LBFactorySinglePresenter
import studio.lunabee.onesafe.importexport.usecase.GetCloudInfoUseCase
import javax.inject.Inject

/**
 * LostKeyPresenter
 *
 * @see LostKeyReducer
 * @see LostKeyUiState
 * @see LostKeyAction
 * @see LostKeyNavigation
 */
@HiltViewModel
class LostKeyPresenter @Inject constructor(
    private val getCloudInfoUseCase: GetCloudInfoUseCase,
    reducerFactory: LostKeyReducerFactory,
) : LBFactorySinglePresenter<LostKeyUiState, LostKeyNavigation, LostKeyAction>(reducerFactory = reducerFactory) {

    override val flows: List<Flow<LostKeyAction>> = listOf(
        flow { emit(LostKeyAction.RemoteBackupFolderLoaded(getCloudInfoUseCase.getFirstFolderAvailable())) },
    )

    override fun getInitialState(): LostKeyUiState = LostKeyUiState(
        remoteBackupFolderUri = null,
        snackbarState = null,
        navigateBack = { emitUserAction(LostKeyAction.NavigateBack) },
        accessInternalBackupStorage = { emitUserAction(LostKeyAction.AccessInternalBackupStorage) },
        accessRemoteBackupStorage = { emitUserAction(LostKeyAction.AccessRemoteBackupStorage) },
        backupFilePicked = { uri -> emitUserAction(LostKeyAction.BackupFilePicked(uri)) },
        snackbarShown = { emitUserAction(LostKeyAction.SnackbarShown) },
    )

    override val content: @Composable (LostKeyUiState) -> Unit = { LostKeyScreen(it) }
}

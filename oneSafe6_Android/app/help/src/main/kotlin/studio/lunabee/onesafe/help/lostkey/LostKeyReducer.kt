package studio.lunabee.onesafe.help.lostkey

import android.app.Activity
import android.content.Intent
import androidx.core.net.toUri
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.last
import studio.lunabee.compose.core.LbcTextSpec
import studio.lunabee.compose.presenter.GenerateReducerFactory
import studio.lunabee.compose.presenter.LBSingleReducer
import studio.lunabee.compose.presenter.ReduceResult
import studio.lunabee.compose.presenter.asResult
import studio.lunabee.compose.presenter.withSideEffect
import studio.lunabee.core.model.LBResult
import studio.lunabee.loading.LoadingManager
import studio.lunabee.loading.withLoading
import studio.lunabee.onesafe.commonui.OSString
import studio.lunabee.onesafe.commonui.snackbar.ErrorSnackbarState
import studio.lunabee.onesafe.importexport.usecase.OpenAndroidInternalBackupStorageUseCase
import studio.lunabee.onesafe.importexport.usecase.StoreExternalBackupUseCase
import java.io.File

@GenerateReducerFactory
class LostKeyReducer(
    override val coroutineScope: CoroutineScope,
    override val emitUserAction: (LostKeyAction) -> Unit,
    private val storeExternalBackupUseCase: StoreExternalBackupUseCase,
    private val openInternalBackupStorageUseCase: OpenAndroidInternalBackupStorageUseCase,
    private val loadingManager: LoadingManager,
) : LBSingleReducer<LostKeyUiState, LostKeyNavigation, LostKeyAction>() {
    override suspend fun reduce(
        actualState: LostKeyUiState,
        action: LostKeyAction,
        performNavigation: (LostKeyNavigation.() -> Unit) -> Unit,
        useActivity: (suspend (Activity) -> Unit) -> Unit,
    ): ReduceResult<LostKeyUiState> = when (action) {
        LostKeyAction.NavigateBack -> actualState withSideEffect {
            performNavigation { navigateBack() }
        }

        LostKeyAction.AccessInternalBackupStorage -> actualState withSideEffect {
            useActivity { activity ->
                if (!openInternalBackupStorageUseCase(activity)) {
                    emitUserAction(
                        LostKeyAction.ShowSnackbar(
                            ErrorSnackbarState(LbcTextSpec.StringResource(OSString.common_error_noFileManager)) {},
                        ),
                    )
                }
            }
        }

        LostKeyAction.AccessRemoteBackupStorage -> actualState withSideEffect {
            actualState.remoteBackupFolderUri?.let { folderUri ->
                useActivity { activity -> activity.startActivity(Intent.parseUri(folderUri.value, 0)) }
            }
        }

        is LostKeyAction.RemoteBackupFolderLoaded -> actualState.copy(remoteBackupFolderUri = action.folderUri).asResult()

        is LostKeyAction.BackupFilePicked -> actualState withSideEffect { cacheBackupFile(action, useActivity) }

        is LostKeyAction.ShowSnackbar -> actualState.copy(snackbarState = action.snackbarState).asResult()

        LostKeyAction.SnackbarShown -> actualState.copy(snackbarState = null).asResult()
    }

    private suspend fun cacheBackupFile(
        action: LostKeyAction.BackupFilePicked,
        useActivity: (suspend (Activity) -> Unit) -> Unit,
    ) {
        when (val result = storeExternalBackupUseCase(action.uri).withLoading(loadingManager).last().asResult()) {
            is LBResult.Failure -> emitUserAction(
                LostKeyAction.ShowSnackbar(ErrorSnackbarState(error = result.throwable) {}),
            )

            is LBResult.Success -> {
                val backupUri = File(result.successData.file.toString()).toUri()
                useActivity { activity ->
                    activity.packageManager
                        .getLaunchIntentForPackage(activity.packageName)
                        ?.setData(backupUri)
                        ?.let { intent ->
                            activity.startActivity(intent)
                            activity.finish()
                        }
                }
            }
        }
    }
}

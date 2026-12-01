package studio.lunabee.onesafe.help.lostkey

import android.net.Uri
import androidx.compose.runtime.Stable
import studio.lunabee.compose.presenter.PresenterUiState
import studio.lunabee.onesafe.commonui.snackbar.SnackbarState
import studio.lunabee.onesafe.domain.model.uri.OSUri

@Stable
data class LostKeyUiState(
    val remoteBackupFolderUri: OSUri?,
    val snackbarState: SnackbarState?,
    val navigateBack: () -> Unit,
    val accessInternalBackupStorage: () -> Unit,
    val accessRemoteBackupStorage: () -> Unit,
    val backupFilePicked: (Uri) -> Unit,
    val snackbarShown: () -> Unit,
) : PresenterUiState

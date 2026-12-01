package studio.lunabee.onesafe.help.lostkey

import android.net.Uri
import studio.lunabee.onesafe.commonui.snackbar.SnackbarState
import studio.lunabee.onesafe.domain.model.uri.OSUri

sealed interface LostKeyAction {
    data object NavigateBack : LostKeyAction

    data object AccessInternalBackupStorage : LostKeyAction

    data object AccessRemoteBackupStorage : LostKeyAction

    data class RemoteBackupFolderLoaded(val folderUri: OSUri?) : LostKeyAction

    data class BackupFilePicked(val uri: Uri) : LostKeyAction

    data class ShowSnackbar(val snackbarState: SnackbarState) : LostKeyAction

    data object SnackbarShown : LostKeyAction
}

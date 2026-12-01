package studio.lunabee.onesafe.help.lostkey

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.zIndex
import studio.lunabee.compose.core.LbcTextSpec
import studio.lunabee.onesafe.atom.OSRegularSpacer
import studio.lunabee.onesafe.atom.OSScreen
import studio.lunabee.onesafe.atom.button.OSTextButton
import studio.lunabee.onesafe.commonui.CommonUiConstants
import studio.lunabee.onesafe.commonui.OSString
import studio.lunabee.onesafe.commonui.action.topAppBarOptionNavBack
import studio.lunabee.onesafe.importexport.ImportExportAndroidConstants
import studio.lunabee.onesafe.molecule.ElevatedTopAppBar
import studio.lunabee.onesafe.organism.card.OSMessageCard
import studio.lunabee.onesafe.ui.UiConstants
import studio.lunabee.onesafe.ui.extensions.topAppBarElevation
import studio.lunabee.onesafe.ui.res.OSDimens
import studio.lunabee.onesafe.ui.theme.LocalDesignSystem
import studio.lunabee.onesafe.ui.theme.OSTheme
import studio.lunabee.onesafe.utils.OsDefaultPreview

@Composable
fun LostKeyScreen(
    uiState: LostKeyUiState,
) {
    val uriHandler = LocalUriHandler.current
    val snackbarHostState = remember { SnackbarHostState() }
    val snackbarVisuals = uiState.snackbarState?.snackbarVisuals
    LaunchedEffect(snackbarVisuals) {
        snackbarVisuals?.let {
            snackbarHostState.showSnackbar(it)
            uiState.snackbarShown()
        }
    }

    val pickFileLauncher = rememberLauncherForActivityResult(contract = ActivityResultContracts.GetContent()) { uri ->
        // uri can be null if user cancel the file selection (not an error)
        uri?.let(uiState.backupFilePicked)
    }

    OSScreen(
        testTag = UiConstants.TestTag.Screen.LostKeyScreen,
        background = LocalDesignSystem.current.warningBackgroundGradient(),
    ) {
        val scrollState = rememberScrollState()
        Column(
            modifier = Modifier
                .padding(top = OSDimens.ItemTopBar.Height)
                .verticalScroll(scrollState)
                .padding(OSDimens.SystemSpacing.Regular),
        ) {
            OSMessageCard(
                description = LbcTextSpec.StringResource(OSString.lostKey_explanationCard_message),
                action = {
                    OSTextButton(
                        text = LbcTextSpec.StringResource(OSString.common_askForHelpOndiscord),
                        onClick = { uriHandler.openUri(CommonUiConstants.ExternalLink.Discord) },
                        modifier = Modifier.minTouchVerticalButtonOffset(),
                    )
                },
            )
            OSRegularSpacer()
            LostKeyAccessBackupCard(
                onAccessLocalClick = uiState.accessInternalBackupStorage,
                onAccessRemoteClick = uiState.accessRemoteBackupStorage.takeIf { uiState.remoteBackupFolderUri != null },
                onImportFileClick = { pickFileLauncher.launch(ImportExportAndroidConstants.MimeTypeOs6lsb) },
            )
        }

        ElevatedTopAppBar(
            title = LbcTextSpec.StringResource(OSString.lostKey_title),
            options = listOf(topAppBarOptionNavBack(uiState.navigateBack)),
            elevation = scrollState.topAppBarElevation,
        )

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .zIndex(UiConstants.SnackBar.ZIndex),
        )
    }
}

@Composable
@OsDefaultPreview
private fun LostKeyScreenPreview() {
    OSTheme {
        LostKeyScreen(
            uiState = LostKeyUiState(
                remoteBackupFolderUri = null,
                snackbarState = null,
                navigateBack = {},
                accessInternalBackupStorage = {},
                accessRemoteBackupStorage = {},
                backupFilePicked = {},
                snackbarShown = {},
            ),
        )
    }
}

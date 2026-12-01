---
issue: 571
phase: review
wiki:
note: Quick win — no interview. Found on #523 review, already on develop.
created: 2026-10-06
---

## Context / Decisions

**Source** — review on #523: https://github.com/LunabeeStudio/oneSafe6/pull/523#pullrequestreview-5418690150

`ManageIncomingMessageUseCase` returns `ManagingIncomingMessageResultData.SafeItem` for any message whose content is `MessagingConstant.SafeItemMessageData`. A shared-item message only makes sense with its attachment (`DecryptBubblesSafeItemMessageUseCase` imports the item from the archive file), so when it comes in as plain text the app hits `SafeItem -> error("should not append")` and crashes.

- **Scope: three crash sites on `develop`**
  - `oneSafe6_Android/bubbles/.../ui/barcode/ScanBarcodeViewModel.kt:75`
  - `oneSafe6_Android/bubbles/.../ui/decryptmessage/DecryptMessageViewModel.kt:65`
  - `oneSafe6_Android/app/.../MainActivity.kt:331` (Bubbles deep link; the review didn't mention this one)
- **Show an error, don't route like `Message`.** Without the attachment there's nothing to import, so opening the conversation would show a message with no item. Each site reuses its existing error surface: ScanBarcode → `ErrorDialogState`, DecryptMessage → `DecryptMessageUiState.Error`, deep link → `displaySnackbarMessage`. Use the default error message, with no new string (YAGNI).
- **Fix on `develop` now**, based on `branch.base`. #523 will get a one-line conflict per file in `ScanBarcodeReducer.kt:106` and `DecryptMessageReducer.kt:74`, which is trivial to resolve. This replaces the earlier "after #523" suggestion: blocking a quick win on that large PR isn't worth it.
- `ManageIncomingMessageUseCase` stays untouched; no domain change.

## Acceptance criteria

- [ ] Scanning a QR code that holds a shared-item message shows an error dialog. No crash, and the scanner stays usable after OK.
- [ ] Pasting a shared-item message into Decrypt message shows the error state. No crash.
- [ ] Opening a Bubbles deep link carrying a shared-item message shows an error snackbar. No crash.

## Implementation

Brick 1: each of the 3 `SafeItem -> error("should not append")` branches now shows an error.
- `bubbles/.../barcode/ScanBarcodeReducer.kt` (after the #523 rebase): SafeItem → `ScanFailed(BubblesMessagingError.Code.UNKNOWN_ERROR.get())` → `ErrorDialogState`. `Handled` is now emitted only on the navigating branches, so the scanner keeps accepting input after OK.
- `bubbles/.../decryptmessage/DecryptMessageReducer.kt`: SafeItem → `DecryptFailed(BubblesMessagingError.Code.UNKNOWN_ERROR.get())`. The error is non-null, so the field shows it.
- `app/.../MainActivity.kt`: the Bubbles deep-link SafeItem branch calls `viewModel.displaySnackbarMessage(error_defaultMessage)`.
- `UNKNOWN_ERROR` maps to no string, so `description()` falls back to `error_defaultMessage`. No new code, no new string, no KMP change.

Proof: `./gradlew :app:assembleDevBetaDebug detekt` ✅. No unit tests: the bubbles module has no test source set (YAGNI). `allTests` not run.

## Review

## Verification

Not proven at runtime by the agent. A real shared-item message needs two safes with an established Bubbles conversation and an item shared between them, which isn't feasible on the emulator. No repro hack was used and the app was not launched.
- ❌ ScanBarcode error dialog, scanner usable after OK: not proven.
- ❌ DecryptMessage error in the field: not proven.
- ❌ Deep-link error snackbar: not proven.

## Feedback

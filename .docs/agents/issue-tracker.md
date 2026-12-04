# Issue tracker: Local Markdown

Issues and PRDs for this repo live as markdown files under `.docs/`.

## Conventions

- One feature per directory: `.docs/<feature-slug>/`
- The PRD is `.docs/<feature-slug>/PRD.md`
- Implementation issues are `.docs/<feature-slug>/issues/<NN>-<slug>.md`, numbered from `01`
- A `README.md` inside `.docs/<feature-slug>/issues/` is optional but recommended — it lists the issues in order and shows the dependency graph
- Triage state is recorded as a `Status:` line near the top of each issue file (see `triage-labels.md` for the role strings)
- Comments and conversation history append to the bottom of the file under a `## Comments` heading

## When a skill says "publish to the issue tracker"

Create a new file under `.docs/<feature-slug>/` (creating the directory if needed). Commit it on the working branch.

## When a skill says "fetch the relevant ticket"

Read the file at the referenced path. The user will normally pass the path (e.g. `.docs/room-kmp/issues/03-maindatabase-to-commonmain.md`) directly.

## Existing batches

- `.docs/room-kmp/` — Room KMP migration & macOS support for `:local-room`. 12 issues + PRD.
- `.docs/ios-multi-safe/` — iOS multi-safe, option A (storage aligned on Android, existing Realms only). PRD + 14 phase issues (P0–P13). Storage decisions recorded in `.docs/adr/0001-ios-multi-safe-storage-option-a.md`.

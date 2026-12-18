# Domain Docs

How the engineering skills should consume this repo's domain documentation when exploring the codebase.

This is a **multi-context** repo (Android, iOS, KMP). The layout reflects that.

## Before exploring, read these

- **`CONTEXT-MAP.md`** at the repo root — points at one `CONTEXT.md` per platform context. Read whichever ones are relevant to the topic.
- The per-context **`CONTEXT.md`** files (e.g. `oneSafe6_Android/CONTEXT.md`, `oneSafe6_iOS/CONTEXT.md`, `oneSafe6_KMP/CONTEXT.md`). Each captures the platform-specific domain vocabulary.
- **`.docs/adr/`** — system-wide architectural decisions. Read ADRs that touch the area you're about to work in.
- **Per-context ADRs** when present (e.g. `oneSafe6_Android/docs/adr/`, `oneSafe6_iOS/docs/adr/`, `oneSafe6_KMP/docs/adr/`) — read these when the change is scoped to that platform.

If any of these files don't exist, **proceed silently**. Don't flag their absence; don't suggest creating them upfront. The producer skill (`/grill-with-docs`) creates them lazily when terms or decisions actually get resolved.

## File structure

```
/
├── CONTEXT-MAP.md                       ← points at per-context CONTEXT.md files
├── .docs/adr/                           ← system-wide ADRs
├── oneSafe6_Android/
│   ├── CONTEXT.md                       ← Android-specific glossary
│   └── docs/adr/                        ← Android-only decisions (optional)
├── oneSafe6_iOS/
│   ├── CONTEXT.md                       ← iOS-specific glossary
│   └── docs/adr/                        ← iOS-only decisions (optional)
└── oneSafe6_KMP/
    ├── CONTEXT.md                       ← KMP-specific glossary
    └── docs/adr/                        ← KMP-only decisions (optional)
```

The existing per-platform `CLAUDE.md` files (`oneSafe6_Android/CLAUDE.md`, `oneSafe6_iOS/CLAUDE.md`, `oneSafe6_KMP/CLAUDE.md`) are complementary — they capture *how to build / what tools to use*. The `CONTEXT.md` files focus on *domain vocabulary and concepts* (e.g. "Safe", "SafeItem", "Bubble", "ContactKey", "Double Ratchet", "force upgrade", "autofill provider", "archive format").

## Use the glossary's vocabulary

When your output names a domain concept (in an issue title, a refactor proposal, a hypothesis, a test name), use the term as defined in the relevant `CONTEXT.md`. Don't drift to synonyms the glossary explicitly avoids (e.g. don't write "user record" if the glossary calls it `SafeItem`).

If the concept you need isn't in the glossary yet, that's a signal — either you're inventing language the project doesn't use (reconsider) or there's a real gap (note it for `/grill-with-docs`).

## Cross-context concerns

oneSafe 6 ships feature-for-feature parity across Android and iOS (and soon macOS), so cross-context vocabulary is the norm, not the exception. When a concept appears in two contexts:

- If the meaning is identical, define it once in the most authoritative `CONTEXT.md` (usually `oneSafe6_KMP/CONTEXT.md` since the domain models are shared there) and reference it from the other.
- If the platforms diverge (e.g. autofill provider mechanics differ between Android `AutofillService` and iOS `AutoFill Credential Provider`), define the shared concept in `oneSafe6_KMP/CONTEXT.md` and the platform-specific divergences in each platform's `CONTEXT.md`.

## Flag ADR conflicts

If your output contradicts an existing ADR, surface it explicitly rather than silently overriding:

> _Contradicts ADR-0007 (event-sourced orders) — but worth reopening because…_

Check both the system-wide `.docs/adr/` and the relevant per-context `docs/adr/` (if it exists) before claiming there is no ADR on a given topic.

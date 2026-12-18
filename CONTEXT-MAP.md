# Context map

oneSafe 6 has three contexts, one per platform folder. Each `CONTEXT.md` holds the domain vocabulary of its context; `CLAUDE.md` files hold the build and tooling notes. System-wide decisions are in [`.docs/adr/`](.docs/adr/). The protocol is in [`.docs/agents/domain.md`](.docs/agents/domain.md).

| Context | Glossary | Status |
|---|---|---|
| iOS app (`oneSafe6_iOS/`) | [`oneSafe6_iOS/CONTEXT.md`](oneSafe6_iOS/CONTEXT.md) | Started with the multi-safe work (phases P0 to P4). Holds the shared terms (safe, item, session) until a KMP glossary exists. |
| Android app (`oneSafe6_Android/`) | `oneSafe6_Android/CONTEXT.md` | Not created yet. |
| Kotlin Multiplatform (`oneSafe6_KMP/`) | `oneSafe6_KMP/CONTEXT.md` | Not created yet. The iOS multi-safe work changes nothing under `oneSafe6_KMP/`, so it does not create this file. |

Feature documentation (plan, phase issues and their status) lives under [`.docs/<feature>/`](.docs/); the iOS multi-safe feature is in [`.docs/ios-multi-safe/`](.docs/ios-multi-safe/).

# Wiki — Index

Living knowledge base for this project. Pages link to each other and to tasks
with `[[wikilink]]` syntax (Obsidian-compatible). Keep it current via wiki step.

## Pages

- [[android-tests]] — where Android tests run, Robolectric harness, page objects, pitfalls
- [[dev-actions]] — dev deeplinks for headless debug-drawer actions (66), for AI agents
- [[flaky-tests]] — every CI flaky test, its evidence, fix attempts and root cause, so a fix is never stacked on a fix
- [[glossary]] — one term per thing across UI, code, tasks, PRs
- [[safe-migrations]] — per-safe data migrations at login, on LB migration-core runner

## How to read

- A page describes a domain, decision, or subsystem — the *why* and the *shape*, not a copy of the code.
- Tasks reference wiki pages in their `wiki:` frontmatter; wiki pages can link back to tasks.
- The code is the structural truth; the wiki is the human narrative on top — it explains what reading the source can't tell you.

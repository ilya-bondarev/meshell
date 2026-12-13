# Architecture

## Source layout

| Path | Concern |
| --- | --- |
| `src/services/` | Platform-independent rules; plain inputs and outputs |
| `src/com/mesystem/shell/chat/` | Conversation coordination, context and retry policy |
| `src/com/mesystem/shell/persistence/` | SQLite, migrations, backups and encrypted credentials |
| `src/com/mesystem/shell/environment/` | Shell, files, device and USB adapters; Termux package installer and xz decoder |
| `src/com/mesystem/shell/modules/` | Built-in module implementations and action dispatch |
| `src/com/mesystem/shell/transport/` | HTTP, SSE and the ChatGPT/Codex protocol |
| `src/com/mesystem/shell/presentation/` | Views, drawing, formatting and locale resources |
| `src/com/mesystem/shell/*.java` | Android entry points and lifecycle wiring |
| `native/` | Authenticated broker, PTY and independent command workers |
| `res/values/strings.xml`, `res/values-ru/strings.xml` | English and Russian UI text |
| `tools/`, `build.sh`, `device/` | Build tooling and phone startup/update scripts |

The Java directory groups retain one package. This keeps existing package-private contracts without making every adapter public merely to move files. Directory grouping is not a claim that all Android coordination code is platform-independent. Only `src/services/` has that enforced boundary.

## Owners

- Quota arithmetic: `services.quota.QuotaRules`, [rules](QUOTA_RULES.md).
- Chat admission, task coordination and scoped evidence access: `ChatEngine`; retry and continuation: `RetryPolicy`; context projection and local checkpoint schema: `ContextBudget`; compaction policy: `CompactContext`; action evidence serialization/ranges: `ActionLog`, [rules](CHAT_RULES.md). `OpenAiClient` owns the native compaction HTTP contract, not the context policy.
- Module definitions, permissions and dispatch: `ModuleHub` and `ModuleDefinition`; storage: `ModuleStore`; known action output projections: `services.modules.ActionResult`, [rules](MODULE_RULES.md).
- Catalogue client: `Marketplace`; ordering, search, versions and the issue protocol: `services.market.MarketRules`.
- Device measurements: `TelemetryModule`, [rules](DEVICE_RULES.md).
- File mutations, secret masking and updater: [environment rules](ENVIRONMENT_RULES.md).
- Linked notebooks and directional transcript permissions: `ChatExchange`. `TeamTools` describes optional agent functions. `TurnTools` defines and validates plans, questions and the plan-only allowlist; `TurnPanel` presents the interaction. Scheduling, cancellation and queue advancement remain in `ChatEngine`. Forks, FIFO promotion and v7 migration belong to `ChatStore`.
- ChatGPT identities: `AccountStore` owns the sealed account book and migration; `ChatEngine` serializes selection with account metadata and excludes running tasks.
- Codex Cloud: `CloudSession` owns account-scoped snapshots, navigation and submission state. `ChatEngine` binds workers to the selected identity through `OpenAiClient`. `CloudClient` owns the ThreadService schema, `CloudWire` the bounded protobuf/gRPC codec and `CloudHttp` the Android HTTP/2 adapter. `CloudPage` presents the remote workspace in `ConversationsPage`; it never projects remote threads into `ChatStore`. See [cloud chat rules](CHAT_RULES.md#codex-cloud-preview).
- App release downloads: `AppRelease` validates GitHub metadata and the staged APK before publishing it to Downloads; it cannot install it.
- Explicit post-relaunch selection: `RestartTicket` durably consumes one private return address; `ChatEngine` admits the selected task via `RetryPolicy`. The updater script is the success-side issuer of the return intent.
- Model catalogue and the reported Codex client version: `OpenAiClient`. Settings only triggers the update.
- Workspace appearance: `Themes` owns named presets, private overrides and the active palette. `ThemeStudio` edits a detached draft; `ThemeBackdrop` renders the same wallpaper in preview and workspace. System pickers and the paper reader keep their native surfaces. The Orbit layout flag travels with copies independently of the wallpaper. Existing presets and saved themes do not opt into it automatically.
- `WorkspaceDock` presents the workspace routes. `ThreadRow`, `MessageFrame` and `Composer` own the shared inbox, message and input surfaces. Local and remote pages retain independent stores, dispatch and recovery.
- `SettingsPage` owns the searchable directory and its panel stack. `MainActivity` owns return routes and permission callbacks. `NotificationPanel` is only a view; `TaskNotices` owns Android channel IDs, task notice preferences, visibility policy and notification construction. `AgentService` maintains the foreground lifecycle.
- `ActionLog.Journal` projects saved calls into searchable summaries and supplies paged details. `ChatPage` binds a summary per answer; `ToolHistory` inspects those same snapshots without dispatching tools or querying another thread.
- Chat Markdown presentation: `MarkdownView` (blocks), `MarkdownInline` (inline spans), `MarkdownTables` (table cells), [rules](MARKDOWN_RULES.md).

Views call owner contracts instead of reading another module's database. Store migrations remain with their store. Presentation can format or lay out values; quota thresholds and measurement conversions are not view rules.

## Gates

`tools/RepositoryCheck.java` checks resource parity, placeholders, known secret signatures, forbidden artifacts, platform imports in `services/`, SQL outside persistence and regressions of the extracted rendering rules. Compilation resolves resource and class references; regex occurrence counts are not a liveness check. These gates protect ownership and external contracts, not source-code shape or every possible secret.

`tests/handshake_test.c` and `tests/file_write_test.sh` guard the broker handshake and the file-write lock. Builds run the current-source suite before signing. GitHub's Verify job adds history scanning and Android integration execution. Do not replace these gates with prose-only promises.

Mathematics queue policy: `services.mathematics.MathRules`; module actions: `MathModule`; persistence: `MathStore`; shared TeX presentation: `FormulaView`/`FormulaMarkup`, [rules](MATH_RULES.md). The paper Activity is lifecycle wiring, not a solver. It reuses the existing chat engine for a tutor instead of adding a second agent runtime.

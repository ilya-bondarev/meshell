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
| `terminal/` | Separate local terminal APK: signature-checked session provider and broker lifecycle |
| `res/values/strings.xml`, `res/values-ru/strings.xml` | English and Russian UI text |
| `tools/`, `build.sh`, `device/` | Build tooling and phone startup/update scripts |

The Java directory groups retain one package. This keeps existing package-private contracts without making every adapter public merely to move files. Directory grouping is not a claim that all Android coordination code is platform-independent. Only `src/services/` has that enforced boundary.

## Owners

- Quota arithmetic: `services.quota.QuotaRules`, [rules](QUOTA_RULES.md).
- Chat admission, task coordination and scoped evidence access: `ChatEngine`; retry and continuation: `RetryPolicy`; context projection and local checkpoint schema: `ContextBudget`; compaction policy: `CompactContext`; action evidence serialization/ranges: `ActionLog`, [rules](CHAT_RULES.md). `OpenAiClient` owns the native compaction HTTP contract, not the context policy.
- Foreground voice lifecycle and turn transitions: `VoiceSession`; gesture thresholds, bounds, levels and spoken prose: `services.voice.VoiceRules`. `AndroidVoice`, `VoiceCapture` and `VoiceFocus` adapt the platform. Offline dictation: `services.voice.SpeechPack` owns the pinned catalogue and size rules; `DictationPacks` manages fetch, verification, selection and private storage; `DictationSheet` presents these choices. `LocalDictation` owns recording, pipe and child lifetime; `native/dictate.c` is a standalone PCM-to-JSON filter, not a broker command or JNI library. `VoicePanel`, `VoiceWave` and `VoiceClip` present input, feedback and one shared player per local chat page. `Attachments` owns local files and inline media; `ChatEngine` remains the only admission path. See [voice rules](CHAT_RULES.md#foreground-voice).
- Chat media: `Attachments.Inline` budgets user attachments and `Attachments.Links` resolves only issued links. `ResponseBody` encodes uploads; `ResponseMedia` separates completed output from protocol history. `WorkspaceFile` verifies workspace copies for both `FileLinkSpan` and `MediaFiles`. `MediaFiles` validates and stages private media, `MediaFetch` handles explicit web image requests and `DownloadFiles` publishes finished files through MediaStore. `MediaView` owns visible thumbnails and cards, `MediaViewer` the full-screen viewer. See [chat limits](CHAT_RULES.md#local-file-links) and [reply media](CHAT_RULES.md#media-in-local-replies).
- Module definitions, permissions and dispatch: `ModuleHub` and `ModuleDefinition`; storage: `ModuleStore`; known action output projections: `services.modules.ActionResult`, [rules](MODULE_RULES.md).
- Catalogue client: `Marketplace`; ordering, search, versions and the issue protocol: `services.market.MarketRules`.
- Device measurements: `TelemetryModule`, [rules](DEVICE_RULES.md).
- Terminal selection and signature checks: `LocalTerminal`; path mapping shared by both APKs: `ShellPaths`; authenticated connections: `ShellBroker.Session`. `TerminalInstaller` stages only the bundled companion, `MainActivity` requests Android confirmation and `ShellService` owns the foreground PTY. `Packages` owns CLI installation and network eligibility. See [environment rules](ENVIRONMENT_RULES.md) for shell, file mutations, secret masking and updater boundaries.
- Local folders, project membership, reference grants, user-curated notes and project file manifests: `ProjectStore`. `ProjectDialogs` edits them through store contracts. `ChatEngine` selects the principal per task, rechecks project reads and ties membership to thread lifecycle. `TeamTools` owns analyst job validation and the per-answer limit. See [local spaces](CHAT_RULES.md#local-spaces-and-reference-data).
- Linked notebooks and directional transcript permissions: `ChatExchange`. `TeamTools` describes optional agent functions. `TurnTools` defines and validates plans, questions and the plan-only allowlist; `TurnPanel` presents the interaction. Scheduling, cancellation and queue advancement remain in `ChatEngine`. Forks, FIFO promotion and v7 migration belong to `ChatStore`.
- ChatGPT identities: `AccountStore` owns the sealed account book and migration; `ChatEngine` serializes selection with account metadata and excludes running tasks.
- Codex Cloud: `CloudSession` owns account-scoped snapshots, selections, navigation and submission state. `CloudCatalog` owns read-only Cloud model and environment discovery and filtering. `ChatEngine` binds workers to the selected identity through `OpenAiClient`. `CloudClient` owns the ThreadService schema, `CloudWire` the bounded protobuf/gRPC codec and `CloudHttp` the Android HTTP/2 adapter. `CloudPage` presents the remote workspace in `ConversationsPage`; it never projects remote threads into `ChatStore`. See [cloud chat rules](CHAT_RULES.md#codex-cloud-preview).
- App release downloads: `AppRelease` validates GitHub metadata and the staged APK before publishing it to Downloads. `ReleaseDialog` passes the verified MediaStore URI to Android for confirmation; neither installs updates silently.
- Explicit post-relaunch selection: `RestartTicket` durably consumes one private return address; `ChatEngine` admits the selected task via `RetryPolicy`. The updater script is the success-side issuer of the return intent.
- Model catalogue and the reported Codex client version: `OpenAiClient`. Settings only triggers the update.
- Workspace appearance: `Themes` owns named presets, private overrides and the active palette. `ThemeStudio` edits a detached draft; `ThemeBackdrop` renders the same wallpaper in preview and workspace. System pickers and the paper reader keep their native surfaces. The Orbit layout flag travels with copies independently of the wallpaper. Existing presets and saved themes do not opt into it automatically.
- `WorkspaceLayout` owns mode-specific symbolic destinations, grid preferences and layout persistence. `LayoutEditor` edits a detached draft; `HomePage` and `WorkspaceDock` render the saved layout. `MainActivity` resolves taps to existing screens; module shortcuts do not run actions. `LauncherIcons` owns Android component selection, private images and pinned shortcuts; `IconStudio` edits them.
- `WorkspaceDock` presents the workspace routes. `ThreadRow`, `MessageFrame` and `Composer` own the shared inbox, message and input surfaces. `Composer` fits the placeholder to one line independently of the multiline editor. Local and remote pages retain independent stores, dispatch and recovery.
- `SettingsPage` owns the searchable directory and its panel stack. `MainActivity` owns return routes and permission callbacks. `NotificationPanel` is only a view; `TaskNotices` owns Android channel IDs, task notice preferences, visibility policy and notification construction. `AgentService` maintains the foreground lifecycle.
- `ActionLog.Journal` projects saved calls into searchable summaries and supplies paged details. `ChatPage` binds a summary per answer; `ToolHistory` inspects those same snapshots without dispatching tools or querying another thread.
- Chat Markdown presentation: `MarkdownView` (blocks), `MarkdownInline` (inline spans), `MarkdownTables` (table cells), [rules](MARKDOWN_RULES.md).

Views call owner contracts instead of reading another module's database. Store migrations remain with their store. Presentation can format or lay out values; quota thresholds and measurement conversions are not view rules.

## Repository policy

`tools/RepositoryCheck.java` checks resource parity, placeholders, known secret signatures, forbidden artifacts, platform imports in `services/`, SQL outside persistence and regressions of the extracted rendering rules. Compilation resolves resource and class references; regex occurrence counts are not a liveness check. The Verify workflow also scans history for secrets.

Mathematics queue policy: `services.mathematics.MathRules`; module actions: `MathModule`; persistence: `MathStore`; shared TeX presentation: `FormulaView`/`FormulaMarkup`, [rules](MATH_RULES.md). The paper Activity is lifecycle wiring, not a solver. It reuses the existing chat engine for a tutor instead of adding a second agent runtime.

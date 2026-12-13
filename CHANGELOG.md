# Changes

## 0.18.0

- Share a theme-aware dock, grouped thread list, composer and message layout across the workspace. Keep the dock out of the way of the keyboard on Android 11+.
- Resolve missing cloud titles, support explicit cloud renaming and offer optional Codex-generated titles for local chats.
- Steer a local or cloud turn while it runs. Keep the local queue available separately and preserve interrupted work without automatic replay.
- Use the model's maximum advertised context by default. Add read-only planning, user decisions, child status and cancellation, slash commands and non-destructive conversation branches.

## 0.17.3

- Give the 40 actions of 11 catalogue modules their own controls and animated result cards. Show the reported dice face, battery level, comparable sizes and system readings. Keep original output available and mask generated passwords until requested.
- Reuse the fresh app build for fast on-phone checks. Keep extended offline integration tests in Verify and behind `--full`.

## 0.17.2

- Give 11 catalogue modules individual vector badges and matching action headers. Keep lists still and play a short animation on opening a module only when both the theme and Android allow motion. No extra downloads or permissions.

## 0.17.1

- Keep Chats and Modules side by side in the standard workspace. Feature offline math examples and notes; keep authoring, terminal and agent tools in developer mode.

## 0.17.0

- Open directly to Chats, create a conversation in one tap and keep terminal, modules, agents and model tools behind a reversible Developer mode setting. Respect device language unless explicitly selected.
- Simplify conversation rows, empty states, chat and profile action sheets; preserve access to search, archive, drafts, attachments and model choice. Return safely from an empty archive or search instead of selecting a missing row. Account Back returns to the screen that opened it.
- Keep disabled modules off on open, confirm removal, and show custom action results inline with full output, copy and insert into a draft. Add note search, pausable device updates, direct paper/tutor actions, GitHub repository URL input and a remembered mascot position.

## 0.16.0

- Restart directly into a selected chat, optionally rebuild and install first, and opt in to one continuation with a verified, settled action journal. Other active chats block the restart.
- Keep the Speed row visible, explain missing or unadvertised capabilities, and display provider-reported Fast details rather than promising a fixed multiplier.

## 0.15.0

- Use the account model catalogue for reasoning effort and priority speed. Add opt-in text-only subagents, linked chat notebooks and directional transcript sharing.
- Edit an earlier prompt in a separate branch and jump back to its source. Queue messages while replies run; separate chats continue concurrently.
- Explain incomplete responses, preserve partial text and journal entries, and reconnect boundedly. Chats may explicitly allow one quota-consuming continuation after a broken response stream.

## 0.14.0

- Keep multiple ChatGPT logins in a sealed account book; select the active account explicitly without replacing other sessions.
- Download verified, compatible APK updates from the official GitHub release to Downloads/MeShell. Installation is a separate user action.
- Reuse the chat list and recycle visible rows instead of rebuilding fifty cards on each visit. Exercise a full 105-step tool chain in the offline transport suite.

## 0.13.0

- Add a local theme studio with separate named themes, live preview, wallpapers, mascots, surface opacity, corners, colors and motion.
- Replace the chat action lists with compact icon trays and move context controls behind a second level.

## 0.12.0

- Redesign the workspace around a compact assistant card, labelled navigation and an apricot-on-graphite palette.
- Make module management visible, simplify chat controls and unify icon, field and button treatments.

## 0.11.1

- Remove the reserved status-bar gap from the paper screen and give its window a white background instead of inheriting the dark application theme.
- Exercise the real paper Activity in the offline disposable fixture: fullscreen origin, window background, screen-awake flag and single-step next/previous navigation.

## 0.11.0

- Add the built-in Mathematics module: persistent paper task sets, a white immersive landscape screen, large adjustable type and previous/next navigation; reserve the phone-writing mode as a placeholder.
- Open a reusable mathematics tutor profile/chat through the existing agent runtime, with task-set tools and text/photo solution review instructions. Opening it never sends an API request.
- Bundle offline MathJax TeX-to-SVG for paper conditions and assistant Markdown; protect code/HTML, preserve source and surface formula errors.
- Add queue, persistence, tutor and markup gates plus a disposable no-network WebView rendering fixture in Android CI.

## 0.10.4


- Retain full active tool results while they fit the context budget; shorten oldest text only under pressure instead of applying age-based limits. Keep original screenshots until actual compaction.
- Validate external compaction output at its boundary rather than rescanning locally constructed call/result pairs on every projection.
- Remove source-reference guessing, redundant test assertions and token-reduction scoring; keep ownership, secret, resource and evidence-retention contracts.

## 0.10.3

- Prefer native Responses compaction with complete canonical-window retention; replace fixed small text chunks with token-budget batches and checkpoint each successful prefix.
- Reduce repeated tool-result context using explicit head/tail excerpts, preserve original evidence, and add read-only `read_tool_result` retrieval instead of command replay.
- Compact long active tool chains as well as old turns; retain raw journal events and rebuild from them when switching models.
- Use a low-effort, tools-disabled text fallback only for unsupported compaction; bound compaction requests, account for returned usage and continue after an AutoCompact failure only when the original context still fits.
- Add offline protocol, failure-injection and engine integration tests; document payload fixtures and unverified live latency/quality in `docs/COMPACTION_VALIDATION.md`.

## 0.10.2

- Render nested Markdown links in assistant messages as compact, clickable labels, including headings and tables; preserve text selection and literal code.
- Make bare HTTP(S) URLs clickable without trailing sentence punctuation; keep unfinished streamed Markdown destinations inactive until complete.
- Version code 26 replaces a locally built 0.10.1 (25) that predated the 0.10.0 module database and could not start.

## 0.10.0

- **Module catalogue** in **Modules → Catalogue**: search, categories, popular/top/new sorting, author, permissions, size, downloads, ratings and reviews; one-tap install after a permission prompt, update badges, rating from the app.
- **Permissions** in the module contract (`network`, `storage`, `screen`, `system`, `secrets`, `packages`), detected from commands and fields; undeclared ones are rejected and a module runs only after the user approves them. Modules installed before 0.10.0 keep running.
- `packages` field: Termux packages a module needs, installed before its first run.
- **Publish to catalogue** from the module menu: the submission is filed on GitHub from the connected account or a prefilled browser form; rules are in **Modules → + → Publish to catalogue**.
- **Wanted modules**: open requests from the catalogue with their votes; **Build** hands a request to the chat, so anyone can be its first author.
- **Share** a catalogue module as a link to its entry on the catalogue site.
- Agent tool `module_catalog` searches the catalogue.

## 0.9.7

- **Mascot** module: a floating fox over other apps with the weekly ChatGPT allowance. The display-over-apps permission is requested only when the mascot is turned on.
- **GitHub** module: repositories, issues, pull requests and Actions runs through the official `gh` CLI from Termux, installed on first use. The token is stored in the vault and passed to `gh` only as `GH_TOKEN`.

## 0.9.6

- **Packages**: the Codex CLI, git, curl, OpenSSH and zip install automatically from the official Termux repository the first time the terminal connects on Wi-Fi. **Settings → Packages** installs or updates them and can add clang, Java 21 and aapt2. Downloads are checked against the index SHA-256 sums; no Termux app is needed.
- Agent tool `packages_install` for installing or updating Termux packages by name.
- Built-in xz/LZMA2 decoder for package payloads, with no added libraries.
- The Yandex Metrika module was removed.
- Release APKs on GitHub.

## 0.9.5

First public release.

- Terminal on a native ADB-shell PTY with an authenticated loopback broker.
- ChatGPT/Codex chat with agent tools: shell, files, device UI and screenshots, USB, encrypted vault, modules and self-build/install.
- **Settings → Update Codex** reads the latest `@openai/codex` release version and reports it to the model catalogue, never below the built-in version.
- Built-in modules: Notes and Device. Custom JSON modules with validated import, confirmation and portable export.
- The animated orbit fox: breathing, blinks, ear twitch, head turn toward the finger, hop on tap, orbiting planets and twinkling stars. The resting frame is the original illustration; the same fox is used for the launcher, themed and notification icons.
- English and Russian interface.
- MIT-0 license.

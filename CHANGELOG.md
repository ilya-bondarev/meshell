# Changes

## 0.22.0

- Map local reasoning presets to model-supported Responses values. An advertised `ultra` no longer becomes a literal unsupported API effort. Allow longer local prompts, larger text files and page-by-page reading of longer PDFs.
- Make workspace paths and attachment links actionable. Clearly separate remote sandbox paths from files on the phone. Overlap first Cloud reads, cache a few recent pages per account and let steering pre-empt quiet polling.
- Organize chats with folders and projects. Add editable, opt-in personal and project context, private project file copies and a chat-level off switch.
- Configure parallel analyst groups, inspect roles, steer one analyst or stop the group without cancelling the parent.
- Edit the dock and home grid, including chat, module and project shortcuts. Improve inbox hierarchy, quota display, package progress and navigation labels. Choose a launcher icon or create personal pinned shortcuts.

## 0.21.0

- Replace the four-file inline limit with the selected model’s capabilities, available context and an encoded image budget. Keep excess files accessible through private links.
- Show photos, GIFs, audio and video in local replies, including replies without text. Open a larger view, control playback or save to Downloads. Load web image previews only on tap. Tool-enabled agents can show finished workspace media with `send_media`.
- Keep the shorter steering and queue hints on one line without restricting multiline text in local or Cloud chat.

## 0.20.1

- Remove the four-file selection, draft and sending limit in local chat. Keep excess files as private links the model can open on demand. Show their count without decoding every preview.

## 0.20.0

- For models without audio input, offer on-device dictation with downloadable language packs, keyboard input or explicit Android recognition. Russian, English and Ukrainian share a single pack. Switch languages and remove downloads from the microphone menu.
- Review dictation as an ordinary editable draft. Releasing the mic or finishing hands-free dictation never sends it. Audio-capable models retain voice messages and their existing send gestures. Calls still use Android speech services.

## 0.19.1

- Hold the microphone and release to send, slide left to cancel, or slide up to lock and tap Send when ready. A short tap shows a hint without starting the microphone. Locked recordings still support preview or deletion.

## 0.19.0

- Add microphone input in local chats. Preview and seek in compressed voice messages on audio-capable models, or dictate editable text through Android on other models. Hold and release to send, slide left to cancel.
- Take turns speaking in an existing chat. Review and correct speech in the call, interrupt read-aloud, mute, or steer the running task. Leaving the chat releases audio without cancelling work.

## 0.18.1

- Start a Codex Cloud chat without waiting for the inbox. Choose a Cloud model, reasoning effort and environment. Show preparation separately, keep drafts on cancellation and check history before retrying uncertain submissions.
- Download verified GitHub updates to Downloads and open the APK for Android’s final Install or Update confirmation.
- Set up the terminal directly from an empty inbox or Settings. Install the bundled, separately sandboxed MeShell Terminal with Android confirmation. New workspaces need no ADB, root or computer.
- Run shell commands, file tools, GitHub and compatible custom modules in the selected environment. Keep existing ADB workspaces and their packages separate, with explicit switching for privileged features.
- Start the local shell on demand. Install the core CLI tools automatically on a validated unmetered network, with progress and a manual retry in Codex and packages.

## 0.18.0

- Share a theme-aware dock, grouped thread list, composer and message layout across the workspace. Keep the dock out of the way of the keyboard on Android 11+.
- Resolve missing cloud titles, support explicit cloud renaming and offer optional Codex-generated titles for local chats.
- Steer a local or cloud turn while it runs. Keep the local queue available separately and preserve interrupted work without automatic replay.
- Use the model's maximum advertised context by default. Add read-only planning, user decisions, child status and cancellation, slash commands and non-destructive conversation branches.

## 0.17.3

- Give the 40 actions of 11 catalogue modules their own controls and animated result cards. Show the reported dice face, battery level, comparable sizes and system readings. Keep original output available and mask generated passwords until requested.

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
- Reuse the chat list and recycle visible rows instead of rebuilding fifty cards on each visit.

## 0.13.0

- Add a local theme studio with separate named themes, live preview, wallpapers, mascots, surface opacity, corners, colors and motion.
- Replace the chat action lists with compact icon trays and move context controls behind a second level.

## 0.12.0

- Redesign the workspace around a compact assistant card, labelled navigation and an apricot-on-graphite palette.
- Make module management visible, simplify chat controls and unify icon, field and button treatments.

## 0.11.1

- Remove the reserved status-bar gap from the paper screen and give its window a white background instead of inheriting the dark application theme.

## 0.11.0

- Add the built-in Mathematics module: persistent paper task sets, a white immersive landscape screen, large adjustable type and previous/next navigation; reserve the phone-writing mode as a placeholder.
- Open a reusable mathematics tutor profile/chat through the existing agent runtime, with task-set tools and text/photo solution review instructions. Opening it never sends an API request.
- Bundle offline MathJax TeX-to-SVG for paper conditions and assistant Markdown; protect code/HTML, preserve source and surface formula errors.

## 0.10.4

- Retain full active tool results while they fit the context budget; shorten oldest text only under pressure instead of applying age-based limits. Keep original screenshots until actual compaction.
- Validate external compaction output at its boundary rather than rescanning locally constructed call/result pairs on every projection.
- Remove source-reference guessing and token-reduction scoring; keep ownership, secret, resource and evidence-retention contracts.

## 0.10.3

- Prefer native Responses compaction with complete canonical-window retention; replace fixed small text chunks with token-budget batches and checkpoint each successful prefix.
- Reduce repeated tool-result context using explicit head/tail excerpts, preserve original evidence, and add read-only `read_tool_result` retrieval instead of command replay.
- Compact long active tool chains as well as old turns; retain raw journal events and rebuild from them when switching models.
- Use a low-effort, tools-disabled text fallback only for unsupported compaction; bound compaction requests, account for returned usage and continue after an AutoCompact failure only when the original context still fits.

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

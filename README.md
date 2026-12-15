# MeShell

<p align="center"><img src="docs/fox.gif" width="720" alt="The MeShell fox: it follows your finger, hops when tapped and blinks while planets orbit around it."></p>

An Android chat app for your ChatGPT account. Open **Chats**, tap **New chat**, and write or attach a photo. Local conversations and drafts stay on the phone; messages you send are processed by your account provider. No Gradle or third-party runtime libraries are bundled.

**Chats → Cloud** (Android 14+, preview) opens Codex Cloud separately. Sign in to the same account and workspace as on your computer, open a cloud thread or tap the pencil to start one. The pencil works while the inbox loads. Choose **Model** (including a supported reasoning effort) and **Environment** above the composer, or send with defaults. Settings do not start a thread. If preparation fails, try **Environment → Let Codex choose**. Cancelling preparation keeps your draft. After submission, **Stop waiting** does not cancel cloud work; use **Check history** before considering a retry. Use Refresh to see changes from another device. Cloud conversations are stored by Codex. This text-only view does not upload local chats, show desktop-only sessions or mirror the regular ChatGPT inbox. Access depends on your account. Sending uses your Codex allowance; leaving the tab does not stop cloud work. [Details and recovery](docs/CHAT_RULES.md#codex-cloud-preview).

- Android 10+ (API 29), ARM64.
- English or Russian, initially following the device when supported: **Settings → Language**.
- **Chats and Modules** are the standard workspace. Try notes and sample math problems without signing in or setting up ADB. Shell-based modules can request MeShell Terminal directly. Standard mode does not open an interactive terminal or give the model device tools.
- For the [terminal](#start-the-terminal), module authoring and agents, choose **Settings → Terminal → Enable**. Use **Settings → Workspace mode → Return to standard mode** to close the interactive session and hide developer controls. Finish active chat tasks first. Switching does not delete chats, profiles, drafts, modules or their permission settings.
- **Settings → ChatGPT account → ChatGPT accounts** adds and switches encrypted logins. Local chat history is shared, not copied per account. A running task must finish before switching.
- **Settings → MeShell updates · GitHub** checks the official latest stable release. Tap **Download and open APK** to save the update to `Download/MeShell`. MeShell checks its size, SHA-256 from `SHA256SUMS`, package name, version and signing identity first. Android asks you to confirm **Install** or **Update**. If the app was in the background or the installer did not open, open the saved APK in Downloads. Checking alone never downloads an APK or starts the installer.
- Chat uses your own ChatGPT/Codex sign-in. In developer mode, **Settings → Update Codex** fetches the latest `@openai/codex` release number so the model catalogue matches current Codex clients; it never goes below the built-in version.
- New installations run commands in a separate Android app sandbox, without a computer, root or debugging. The [optional ADB shell](#optional-adb-shell) is still available for device control.

## Customize the workspace

- In **Settings → Workspace layout**, edit and reorder the bottom bar. Remove Terminal without disabling the terminal service. Add a direct link to a module, a conversation, a folder or a project. Rename a chat shortcut by tapping its label. Chats stays available. In developer mode, edit the home widgets and shortcut grid separately. Changes apply on Save; layouts are independent between modes.
- In **Settings → App icon**, choose one of the installed icons. The launcher may move the icon or take a while to refresh. Personal designs from a color and symbol or a photo can be saved, renamed, pinned and disabled. Android adds these as separate shortcuts, not new application icons.

## Projects and memory

- **Chats → Spaces** filters the local list. Use a chat’s menu to assign one folder and one project independently. Creating a chat from a filtered list selects that space. Folders only organize; projects can also contain a manual note and copies of files. Select the project, then tap its name in the filter menu to manage it.
- **Settings → Personal memory** is off by default. Only notes you write are included. Sharing project notes and files is a separate opt-in. A chat can opt out of both. Turning access off does not retract sent data, replies or tool results. Signing out deletes that account’s personal note and disables its project grants, not the projects. Codex Cloud does not receive local memory.
- In developer mode, **`/agents`** lets the main agent start independent analysts (three by default, configurable from one to eight per answer). Each uses account quota. Choose their agent profile or inherit the model. Analysts have no phone tools. Give them access to an enabled project separately if needed. Select a task to redirect or stop it. Stopping analysts does not cancel the main answer.

## Working in a conversation

- Attach photos (up to 12 MiB each), UTF-8 text (256 KiB) or PDFs (12 MiB; more than eight pages read on demand) in local chats. No fixed file count. MeShell fits files into the model’s remaining context and image budget. Extra files become [private links](docs/CHAT_RULES.md#local-file-links) the model can read on demand, not public uploads. Each PDF page counts as an image. A model without vision cannot see it through a link either.
- Tap a workspace file link to save it to `Download/MeShell` or save and open it. A Cloud `sandbox:` path points at another machine, not your phone. If no download URL was supplied, open the original thread in Codex, copy the path or draft a request for an attachment. Nothing is sent automatically.
- Replies in local chat can contain photos, GIFs, audio or video. Tap to open, pinch or double-tap to zoom, and use the download button to save a copy in `Download/MeShell`. A web image shows its host first and only loads on tap. Supported formats depend on Android. Displaying media does not enable image generation on an account.
- Send text while a local answer is streaming to steer that answer. Hold Send to queue a separate turn. Attachments also queue. A running tool finishes first. An interrupted stream may require another model request; nothing already executed is undone.
- Codex can name new local conversations after the first answer. This uses one additional request containing the start of your prompt. Turn off **Automatic chat titles** in chat settings to avoid it. You can also request an individual suggestion or rename a chat yourself. Opening the Cloud list never submits chats for title generation. Rename writable cloud chats while idle; use Send while a turn is running to steer it.
- In developer mode send `/` for shortcuts. `/plan` toggles read-only planning for a tool-enabled chat. `/status` shows the context budget, `/compact` asks before compacting, `/history` opens tool evidence, `/model` opens the model picker, `/config` opens chat settings, `/rename` edits the title, `/resume` opens the inbox, `/agents` manages delegation, `/project` manages membership and memory, `/fork` branches at a completed answer and `/new` starts a fresh chat. Leave the context cap empty for the largest window advertised by the model. Longer contexts can cost more.

### Voice in local chats

- **Microphone** appears in an empty composer after sign-in. What happens depends on the selected model’s advertised inputs, not its name. Hold to speak, slide left to cancel or slide up to lock and continue hands-free.
- **Models with audio input:** release to send a recording. After locking, tap **Send** or Stop to preview, seek, delete or add a caption. A short tap shows a hint. Clips are mono AAC, up to two minutes and 640 KiB each.
- **Text-only models:** tap to choose a language and download just its offline pack, type instead or explicitly choose Android recognition. Russian, English and Ukrainian share one pack (33.7 MiB including the shared voice detector). Tap again to change language or delete a pack. Downloading never starts the microphone. Choose offline dictation or hold the mic after setup. Release or finish a locked dictation to get **editable text, never an automatic send**. Review it and use the normal Send button. Offline dictation processes up to two minutes on the phone after capture, without saving a recording. Sending the resulting prompt still requires a connection.
- **Phone** in the header starts a turn-based conversation. It uses Android speech recognition and text-to-speech in the app language, not a telephone connection or a Realtime API session. The microphone is off while the model responds. Tap the transcript to correct it, interrupt playback to speak, or add details to the current task. Automatic submission after a two-second preview is optional and defaults off in developer mode. Silence pauses listening; tap to continue. Code blocks and long replies are best read in the chat.
- Allow microphone access when prompted. The installed speech services may use the network; check the recognition service, voice and language in Android settings if unavailable. Sent turns use the usual account limits and chat tools. Back, hanging up, losing focus or leaving the chat stops voice, **not** an already submitted task. Use the separate task Stop control to cancel work. [Voice boundaries](docs/CHAT_RULES.md#foreground-voice).

## Install

Download [`MeShell.apk`](https://github.com/ilya-bondarev/meshell/releases/latest/download/MeShell.apk) from the latest [release](https://github.com/ilya-bondarev/meshell/releases), check it against the release's `SHA256SUMS`, and install it. Release APKs share one signing key (its certificate digest is in the release notes), so later releases install as updates. To build your own, see [Build](#build); an APK signed with another key must replace this one rather than update it.

## Start the terminal

1. Tap **Set up terminal** in an empty inbox or open **Settings → Terminal**. Enable MeShell’s developer mode. Android Developer options and USB debugging are **not** needed.
2. Tap **Install MeShell Terminal**. Allow installs from MeShell if Android asks, return to the app and confirm the installation. This separate component (`me.sh.term`) is included in the signed APK, not downloaded. You can revoke the install permission afterwards. Android may show an older-target warning: only the terminal targets API 28 to run executable packages in its own files. MeShell itself targets API 34. Some devices or administrators may restrict installation.
3. The Android shell is ready offline. Keep the terminal connected on unmetered internet for the [CLI tools](#packages). After a reboot, open MeShell again; the local helper starts on demand, not at boot. No pairing is needed.

Upgrading an existing ADB workspace? Open **Settings → Codex and packages → Use on-device terminal**. Switching does not copy or delete either workspace. In local mode, `workspace` goes to `$HOME/projects` in MeShell Terminal’s private storage. Back up projects before clearing its data or uninstalling that component. Chats and the vault live in the main app. Do not expect general `/sdcard` access, screen capture or Android shell privileges in local mode.

## Optional ADB shell

For system control or MeShell self-builds, select **Use ADB shell** under **Settings → Codex and packages** in developer mode. It runs commands as Android shell (uid 2000), not root. Extract the broker and startup script on a computer with `adb`:

```sh
unzip -p MeShell.apk assets/meshelld > meshelld
unzip -p MeShell.apk assets/start.sh > start.sh
unzip -p MeShell.apk assets/mkshrc > mkshrc
adb shell mkdir -p /data/local/tmp/meshell/home
adb push meshelld start.sh /data/local/tmp/meshell/
# Fresh installations only; preserve an existing customized .mkshrc.
adb push mkshrc /data/local/tmp/meshell/home/.mkshrc
adb shell chmod 700 /data/local/tmp/meshell/meshelld
adb shell am start -W -n com.mesystem.shell/.MainActivity
adb shell sh /data/local/tmp/meshell/start.sh
```

Only this mode requires restarting the broker through ADB after a reboot (wireless debugging works). Its workspace is `/sdcard/MeShell`.

## Packages

With the terminal connected on a validated unmetered network, MeShell automatically installs the **Codex CLI**, git, curl, OpenSSH and zip/unzip (roughly 90 MB download, 370 MB on disk; sizes vary). **Settings → Codex and packages → Install or update packages** also works manually on metered internet and optionally adds the build tools: clang, lld, make, Java 21 and aapt2 (about 200 MB more). The agent can do the same with `packages_install`, including other Termux packages by name, for example `python`.

Packages come from the official Termux repository (`packages.termux.dev`); the Termux app is not needed. MeShell resolves dependencies, checks every download against the repository index's SHA-256, rewrites the Termux prefix to the selected terminal’s `$PREFIX`, and extracts packages there. Local and ADB installations have separate package lists. They are on `PATH` in the terminal and in agent commands.

Use Codex in the terminal:

```sh
codex login --device-auth
codex
```

If ChatGPT rejects device sign-in, enable device code authorization for Codex in your ChatGPT security settings.

## Modules

| Module | What it does |
| --- | --- |
| Mathematics | Practice on paper with a task queue, demos and a tutor chat. |
| Notes | Searchable local text notes stored on the phone; send a note to chat. |
| Device | CPU, memory, battery, network traffic and sensor monitor. |
| Mascot | A floating fox over other apps showing the weekly ChatGPT allowance; drag to move, tap to refresh. Asks for the display-over-apps permission only when you turn it on. |
| GitHub | Your repositories, issues, pull requests and Actions runs through the official `gh` CLI, which installs on first use. Uses a fine-grained token kept in the vault. |

Custom modules are JSON definitions of shell actions. Get them from **Modules → Catalogue**, create them in developer mode under **Modules → +**, import a JSON file, or ask the agent to write one.

### Catalogue

**Modules → Catalogue** lists community modules from [`meshell-tools`](https://github.com/ilya-bondarev/meshell-tools) with their author's GitHub account, permissions, size, downloads and a 1–5 rating with reviews. Search, filter by category and sort by popularity, rating or date. Installing shows the permissions first; the download is GitHub's counted release asset and must match the SHA-256 in the catalogue index. Updates appear on the module tile and install only when you confirm them.

Every module declares the permissions its commands need: `network`, `storage` (shared files), `screen` (screenshots and recording), `system` (settings, apps, input), `secrets` (vault values) and `packages` (Termux packages installed before the first run). MeShell detects these from the definition and rejects undeclared ones; a module runs only after you approve them. Declarations make modules readable, they do not sandbox them.

Rate an installed module from its catalogue page. With the GitHub module connected the rating is filed from your account; otherwise GitHub opens with it filled in. One rating per account and module counts.

The agent's tools cover the selected shell, files, USB devices, the encrypted vault, modules and the catalogue. Device UI inspection, screenshots and MeShell’s self-build, install and restart tools require ADB mode. Enabling a module does not grant Android shell privileges.

## Build

Use Linux x86_64 or WSL2, JDK 17+, curl, sha256sum and the Android SDK command-line tools. Install the pinned SDK packages:

```sh
export ANDROID_HOME=/path/to/android-sdk
sdkmanager --package_file=tools/sdk-packages.txt
sh build.sh --unsigned
```

Both desktop and phone builds fetch about 13 MB on first use for the separate ARM64 dictation executable (pinned Rust archive and C header). `tools/voice.sh` checks SHA-256 before linking and reuses verified files in `$BUILD/voice`. No Rust toolchain or language packs are required. See [sources and redistribution terms](THIRD_PARTY.md#local-dictation).

The unsigned, aligned APK is `build/aligned.apk`. Both it and its embedded `assets/Terminal.apk` are unsigned. Do not sign just the outer file; use the [signed build](#signing) below.

### Signing

Use a private keystore outside the repository. A new development key can be created with `keytool -genkeypair -storetype PKCS12 -keystore /private/path/meshell.p12 -alias meshell -keyalg RSA -keysize 3072 -validity 3650`; keytool prompts for the password.

```bash
read -rsp 'Keystore password: ' MESHELL_KEY_PASSWORD; echo
export MESHELL_KEY_PASSWORD
sh build.sh /private/path/meshell.p12
unset MESHELL_KEY_PASSWORD
```

Set `MESHELL_KEY_ALIAS` if your alias differs. The result is `build/MeShell.apk`. The build signs the terminal component first, embeds it, then signs the host with the same key. Keep that key for updates to both apps. A differently signed terminal is rejected.

### On-phone build (ADB workspace)

The supported layout is `/data/local/tmp/meshell/toolusr` (ARM64 tools) and `/data/local/tmp/meshell/home/sdk` (`android.jar`, `d8.jar`, `apksigner.jar`). **Settings → Codex and packages** with build tools fills `toolusr`; the SDK jars in `home/sdk` are copied separately. `device/setup_toolchain.sh` checks the installation. On-phone outputs go to `$HOME/build`. Override the output directory with `MESHELL_BUILD_DIR`.

The agent's `build_self` tool expects the sources in `/data/local/tmp/meshell/home/source` and a vault entry `meshell-signing` (kind `signing`, JSON with `keystore` as base64, `password` and optional `alias`).

## Share modules

Long-press your module → **Publish to catalogue**, choose a category, version and description, and confirm that you wrote it under MIT-0. MeShell files a submission on GitHub from your account (or opens a prefilled one); a maintainer reviews the commands and permissions, and once approved the module appears in the catalogue under your GitHub name. **Modules → + → Publish to catalogue** shows the rules.

Long-press a custom module → **Export JSON** → inspect the definition → **Save file** or **Copy text**. Import from **Modules → + → Import JSON file** or paste JSON; the permissions are shown and approved before installation or replacement. Installation does not run its commands.

Exports remove local working directories and personal vault alias names and declare the detected permissions. Recipients create the referenced vault aliases locally; never put credential values in JSON commands.

## Repository

See [architecture](docs/ARCHITECTURE.md), [security](SECURITY.md), [contributing](CONTRIBUTING.md) and [changes](CHANGELOG.md).

GitHub's **Verify** workflow scans history for secrets and builds the unsigned APK.

## License

Original MeShell code is [MIT-0](LICENSE) unless otherwise marked. The bundled dictation executable and the separately downloadable tinyasr models are **GPL-3.0-or-later**, not MIT-0. Before distributing builds, review the [third-party licenses and corresponding source requirements](THIRD_PARTY.md).

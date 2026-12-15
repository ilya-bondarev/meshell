# Security

MeShell is a command-execution application, not an isolation boundary for untrusted agents or modules. A tool can modify files, Android settings and paid accounts with the authority granted to it. Stopping a task does not undo completed actions; an interrupted command may have executed.

## Boundaries

- The host (target API 34) keeps chats and the vault under its own Android UID. By default, commands run in the separate MeShell Terminal app (`me.sh.term`, INTERNET only). Its older target API 28 permits executing downloaded CLI tools in writable private storage. This is a compatibility and security trade-off; only install tools you trust. Removing the terminal can delete its projects, packages and CLI credentials, not the host’s chats. Removing the host does not remove the terminal.
- `REQUEST_INSTALL_PACKAGES` lets the user open the bundled terminal or a verified MeShell release from GitHub in Android’s installer. The host checks package name and signer first. The terminal provider serves only the bundled APK. The release dialog grants temporary read access to the specific verified download, never an arbitrary path. Android requires user confirmation; the permission can be revoked. Neither flow calls the ADB updater.
- The terminal checks the calling package and signing identity behind a signature permission. The host checks the endpoint’s package, separate UID and signer. The local broker uses a random port and a fresh in-memory key per process. Both modes authenticate loopback connections with a shared-key handshake. Do not expose either broker through a network tunnel.
- Optional ADB mode uses a separately started broker under Android shell (uid 2000), with much wider access to the device. The app never falls back to ADB on a local error. Existing paired installations retain ADB until you switch.
- The ADB bootstrap provider requires Android's DUMP permission and checks for shell/root callers. Do not grant broad access to that provider.
- Credentials are encrypted with Android Keystore. Agent-facing listing returns aliases and types, never values. Aliases themselves can contain personal information. `env_secrets` deliberately passes the requested values to the command in the selected environment. Agents, modules and CLI tools in that environment are not isolated from one another. They may modify executables, read shared project files or disclose credentials passed to them. Output masking cannot prevent this.
- Agent calls share phone files and accounts across chats. A sequence of calls is not a transaction. App and external shell operations do not all share the file-tool lock.
- Self-updates require the existing signing identity. The updater attempts rollback, but cannot guarantee recovery after abrupt termination or power loss.
- Packages are downloaded over HTTPS from `packages.termux.dev` and each file is checked against the SHA-256 in the repository index. The index's GPG signature is not verified, so that check rests on HTTPS to the Termux host. Installed programs run as the selected terminal user. Automatic core downloads require a validated unmetered network; manual and module-triggered downloads may use metered data.
- The GitHub module keeps its token in the vault and passes it to `gh` only through the `GH_TOKEN` environment variable; it is not written to the gh configuration. Use a fine-grained token limited to the repositories and permissions you need.
- HTTPS and Android permissions remain enforced. No safety claim is made for arbitrary imported shell modules.
- Module permissions are declarations checked against known command patterns, not a sandbox: obfuscated commands can evade detection. Catalogue modules are reviewed by a maintainer before publishing; the download must match the SHA-256 in the catalogue index, which identifies the reviewed file but does not make it safe.
- Ratings and submissions are public GitHub issues from the user's account. MeShell sends nothing to the catalogue without an explicit tap.

Chat requests send the selected conversation context and attachments to OpenAI under your ChatGPT account. The separate Cloud tab uses that account to list remote threads, available models and environments. Only Send or a confirmed retry submits your Cloud draft; stopping the wait does not recall it. The Codex update check reads the public npm registry; package installation reads the Termux repository. Review provider terms, retention and costs before use.

Private attachment links are not public URLs. The model can see each linked name and request its content from this input, including when phone tools are disabled. File contents read this way are sent to the provider. Reply media stays in private chat storage unless saved to Downloads. The optional `send_media` tool copies a finished workspace file into the reply; it returns metadata, not the binary file. This does not restrict what other enabled tools can read.

Web image previews are opt-in. Tapping a preview contacts the displayed HTTPS host, which can see your network address and the requested URL. MeShell does not send account credentials or follow redirects for previews. Opening a link externally instead uses the receiving app’s network and privacy settings.

### Microphone and spoken replies

Microphone permission is optional and requested on first use. Audio is foreground-only. In recording mode MeShell keeps one bounded staging file in private cache; a finished clip lives with the local draft or chat attachments. Sending it shares the recording with OpenAI; processing, steering and retrying the same turn can include it again. Deleting the local copy does not retract a request. Branches have independent copies.

Offline dictation requires an explicit download. GitHub sees the model request (including pack name and network metadata), not your speech or account token. Compressed data is checked against pinned Git object IDs and compressed/unpacked size bounds. Only the executable bundled with the APK runs, under the app UID, not through the shell broker. It accepts PCM through a pipe and returns text. Offline dictation does not save or upload a recording. The completed transcript becomes a **local draft**; review it before sending. Removing a language pack does not delete drafts or messages. Failed recognition does not switch to a network service.

For **explicitly selected Android dictation** and calls the Android recognizer receives speech; the selected speech synthesizer can receive final answer text. These services can be network-backed and have their own retention policies. MeShell passes recognized text to the normal chat path, without storing raw call audio. Nearby people may hear replies or be interpreted as giving instructions. Review commands before sending, especially with tools enabled. Muting or ending a call does not revoke submitted instructions. Voice does not answer permission prompts or agent decisions.

## Publishing

Never publish keystores, signing passwords, account tokens, vault files, chat databases, logs or the phone's full HOME. `.gitignore` prevents common accidental additions; it does not clean already-committed history. The Verify workflow scans that history with Gitleaks and uses no release credentials.

## Reporting

Use GitHub's private vulnerability reporting for this repository. Do not put tokens or an operational exploit against a real account in a public issue.

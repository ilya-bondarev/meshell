# Environment ownership

- `SecretFields` classifies sensitive field names. `SecretVault` masks stored values in tool output and module results. Secret values are not catalog metadata.
- `AgentTools` owns file-tool writes; `ShellBroker.tar` packs the private payload passed on stdin. `replace_text` compares the exact observed UTF-8 contents under its shared lock before rename. A conflict returns exit code 3 without changing the destination. Arbitrary shell commands and external editors do not use this lock.
- `ChatEngine` owns task admission. Scheduled installation keeps self-operation admission closed until process replacement. A failed updater must not silently admit tasks while its outcome is uncertain.
- `device/install_self.sh` owns installation. It locks concurrent updaters, snapshots the APK, verifies signing identity, extracts broker/start from that same APK, and attempts rollback after partial failure. A rollback failure is not success.
- `native/meshelld.c` owns authenticated transport. Pending authentication has an incremental deadline and cannot block PTY processing. Independent command workers do not type into the user terminal.
- `build.sh` owns both APKs. `tools/terminal.sh` compiles only the terminal provider and shared paths with the broker and profile; `device/build_phone.sh` delegates to the same build. Sign the companion before embedding it, then sign the host with that same identity. `--unsigned` must not use any release key.

## Terminal modes

- `LocalTerminal` stores the explicit choice. On first read only, a pre-existing bootstrap token selects legacy ADB. Freeze that decision before creating a new token. No failure, module, package install or ADB pairing may silently change the choice. `ChatEngine` excludes mode switches during active tasks, self-operations and package installs.
- Local mode is an ordinary Android UID, not shell. `TerminalInstaller` stages and checks `assets/Terminal.apk` in private cache and grants the Android installer temporary read-only access to that file after user action. Never route release downloads or arbitrary files through this provider. Reject a mismatched package or signing identity. The older target belongs only to the executable package environment, not the host.
- `TerminalProvider` accepts a signed host through Binder, launches `--local` on demand and hands off its ephemeral loopback port and key. The key goes to the child on stdin, never in argv or a file. EOF signals provider death. `ShellBroker.Session` holds a provider client during local use and shares the authenticated protocol for the PTY and independent commands. ADB retains its fixed port and separate bootstrap token.
- `ShellPaths` derives the private local home, projects and same-byte-length Termux prefix from the Android data directory. The ADB root stays `/data/local/tmp/meshell`. Never silently transfer files, CLI credentials or package state across these roots. `AgentTools` describes only the selected environment and gates UI inspection, screenshots and self-operations on ADB.
- `Packages` serializes installations and uses the selected broker for the full operation. `ShellService` requests automatic setup on connection and on eligible network changes. Bind automatic requests to a validated, unmetered default network and recheck before each download. Keep completion and retry state separate per mode. An ordinary failure limits automatic attempts for six hours; do not block explicit retries. Connection loss need not wait out that interval.

## MeShell self-update (ADB mode)

After an unknown installation outcome, check `$HOME/update-result.txt` and installed state before taking action. Do not automatically resume or repeat installation. Recovery after power loss or process kill is not guaranteed.

The same locked runner also supports `--restart-only`: stop/start the app process without building, installing, or replacing the broker. With `--install`, a chat return ticket is delivered only *after* the new broker and APK have succeeded. Failed verification and rollback never receive it. A post-commit navigation failure is reported separately; it cannot roll back a successful installation.

## Reply media

- `MediaFiles` validates content using Android image or media decoders rather than trusting extensions, response headers or model-supplied filenames. Limit each file to 12 MiB, check dimensions and playback duration where applicable, and discard failed staging files. Keep private files under generated IDs.
- `WorkspaceFile` resolves the selected broker workspace and file, checks the opened descriptor, reads bounded chunks and verifies whole-file SHA-256. `send_media` requires private media validation. A Markdown link has no automatic read capability. Only a local user-initiated export may copy a workspace document (up to 2 GiB) or already imported attachment into Downloads; share the published MediaStore URI with temporary read permission only after success.
- `MediaFetch` only handles user-requested HTTPS image previews. Validate the host and resolved addresses, send no account credentials, disable redirects, bound each transfer and inspect the result as an image. Remove abandoned preview files at startup. `DownloadFiles` uses a pending MediaStore entry in `Download/MeShell` for explicitly saved media and verified releases; delete failed entries before reporting failure.

## GitHub release downloads (either mode)

- Checking the latest release is read-only. Only **Download and open APK** requests a download. `AppRelease` accepts only a newer stable release of the official repo. Check the size, SHA256SUMS, actual package name, signing certificates, version name and increasing version code in private staging. Publish the verified copy to `Download/MeShell` through MediaStore, remove failed or cancelled copies and use the returned URI, not a reconstructed filename.
- `ReleaseDialog` may open that specific MediaStore URI once from its focused dialog, with `ACTION_VIEW`, the APK MIME type and a temporary read-only grant. Android owns the unknown-source prompt and final installation decision. Do not retry automatically after cancellation, start from the background, or route releases through `TerminalInstaller` or the ADB updater. If unavailable, show the saved filename and a shortcut to Downloads. No shell or replacement of local build artifacts is involved.

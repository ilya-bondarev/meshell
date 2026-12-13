# Environment ownership

- `SecretFields` classifies sensitive field names. `SecretVault` masks stored values in tool output and module results. Secret values are not catalog metadata.
- `AgentTools` owns file-tool writes; `ShellBroker.tar` packs the private payload passed on stdin. `replace_text` compares the exact observed UTF-8 contents under its shared lock before rename. A conflict returns exit code 3 without changing the destination. Arbitrary shell commands and external editors do not use this lock.
- `ChatEngine` owns task admission. Scheduled installation keeps self-operation admission closed until process replacement. A failed updater must not silently admit tasks while its outcome is uncertain.
- `device/install_self.sh` owns installation. It locks concurrent updaters, snapshots the APK, verifies signing identity, extracts broker/start from that same APK, and attempts rollback after partial failure. A rollback failure is not success.
- `native/meshelld.c` owns authenticated transport. Pending authentication has an incremental deadline and cannot block PTY processing. Independent command workers do not type into the user terminal.
- `build.sh` owns APK construction and signing. `device/build_phone.sh` delegates to it. Before signing, the fast gates use the app jar, resources and DEX just built in that invocation. Do not reuse earlier build artifacts for standalone tests. Full integration fixtures remain available with `--full` and in Verify.

After an unknown installation outcome, check `$HOME/update-result.txt` and installed state before taking action. Do not automatically resume or repeat installation. Recovery after power loss or process kill is not guaranteed.

GitHub release discovery and downloading never trigger installation. `AppRelease` accepts only a newer stable release of the official repo, checks the APK against that release's SHA256SUMS, actual package name, signing certificates, version name and increasing version code. Download to private staging, publish a completed APK through MediaStore only after verification, and clean up failed or cancelled copies. This path does not replace phone build artifacts or need the shell broker.

The same locked runner also supports `--restart-only`: stop/start the app process without building, installing, or replacing the broker. With `--install`, a chat return ticket is delivered only *after* the new broker and APK have succeeded. Failed verification and rollback never receive it. A post-commit navigation failure is reported separately; it cannot roll back a successful installation. `relaunch_test.sh` exercises the script with isolated fake Android commands.

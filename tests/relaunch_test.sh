#!/bin/sh
# Execute the updater with an isolated root and fake Android commands. No real package or broker changes.
set -eu
D=$(mktemp -d "${TMPDIR:-/tmp}/relaunch-test.XXXXXXXX")
trap 'rm -rf "$D"' EXIT
export ROOT_FIXTURE="$D" TRACE="$D/trace" BAD_CERT=0 BROKER_FAIL=0
mkdir -p "$D/home/tmp" "$D/home/build" "$D/toolusr/bin"
sed -e "s|^ROOT=.*|ROOT='$D'|" -e 's|^export PATH=.*|export PATH="$ROOT/toolusr/bin:$PATH"|' -e 's/com\.mesystem\.shell/test.fixture.invalid/g' "$(dirname "$0")/../device/install_self.sh" > "$D/updater"
SH=$(command -v sh)
for cmd in am pm aapt java unzip sleep; do printf '#!%s\n' "$SH" > "$D/toolusr/bin/$cmd"; done
printf '%s\n' 'echo "am $*" >> "$TRACE"' >> "$D/toolusr/bin/am"
printf '%s\n' 'echo "pm $*" >> "$TRACE"; if [ "$1" = path ]; then echo "package:$ROOT_FIXTURE/old.apk"; fi' >> "$D/toolusr/bin/pm"
printf '%s\n' 'echo "package: name='\''test.fixture.invalid'\''"' >> "$D/toolusr/bin/aapt"
cat >> "$D/toolusr/bin/java" <<'STUB'
cert=fixture
case "$*" in */new.apk) [ "$BAD_CERT" = 0 ] || cert=wrong;; esac
echo "Signer #1 certificate SHA-256 digest: $cert"
STUB
cat >> "$D/toolusr/bin/unzip" <<'STUB'
case "$3" in */start.sh) echo 'echo broker >> "$TRACE"; [ "$BROKER_FAIL" = 0 ]';; *) echo fake;; esac
STUB
chmod +x "$D"/toolusr/bin/*
printf 'echo rollback >> "$TRACE"\n' > "$D/start.sh"; echo old > "$D/meshelld"; echo original > "$D/old.apk"; echo new > "$D/home/build/MeShell.apk"
key=00000000-0000-0000-0000-000000000000
: > "$TRACE"; sh "$D/updater" --restart-only "$key" > "$D/result"
grep -q '^SELF_RESTART_OK$' "$D/result"; grep -q 'force-stop' "$TRACE"; ! grep -q '^pm ' "$TRACE" || exit 1; [ "$(grep -c "$key" "$TRACE")" = 1 ]
: > "$TRACE"; BAD_CERT=1; export BAD_CERT
if sh "$D/updater" --install "$key" > "$D/result"; then exit 1; fi
if grep -qE "pm install|$key" "$TRACE"; then exit 1; fi
: > "$TRACE"; BAD_CERT=0; BROKER_FAIL=1; export BAD_CERT BROKER_FAIL
if sh "$D/updater" --install "$key" > "$D/result"; then exit 1; fi
grep -q 'ROLLING_BACK' "$D/result"; grep -q rollback "$TRACE"; if grep -q "$key" "$TRACE"; then exit 1; fi
: > "$TRACE"; BROKER_FAIL=0; export BROKER_FAIL
sh "$D/updater" --install "$key" > "$D/result"; grep -q '^SELF_UPDATE_OK$' "$D/result"
[ "$(grep -c "$key" "$TRACE")" = 1 ]; tail -2 "$TRACE" | head -1 | grep -q '^broker$'; tail -1 "$TRACE" | grep -q "$key"
echo RELAUNCH_TEST_OK

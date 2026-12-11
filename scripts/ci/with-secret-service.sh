#!/usr/bin/env bash
#
# Runs a command with a Secret Service of its own: a private D-Bus session bus and a gnome-keyring daemon with a
# throw-away login keyring, created already unlocked with a fixed password. It lets SystemKeychainProbeTest drive
# the real libsecret binding (LinuxSecretServiceStore) on a Linux CI runner, which has no desktop session and so
# no keyring.
#
# The keyring lives in a temporary XDG_DATA_HOME and the daemon's sockets in a temporary XDG_RUNTIME_DIR, both
# removed afterwards, so the keyring of whoever runs it (a developer trying it locally) is never read or
# written. Needs dbus-run-session (dbus-daemon) and gnome-keyring-daemon on the PATH, and libsecret installed.
#
# Usage: scripts/ci/with-secret-service.sh <command> [args...]
#
set -euo pipefail

if [ $# -eq 0 ]; then
    sed -n '2,/^set -euo/p' "$0" | sed 's/^# \{0,1\}//; /^set -euo/d' >&2
    exit 2
fi
for tool in dbus-run-session gnome-keyring-daemon; do
    command -v "$tool" >/dev/null || { echo "with-secret-service: $tool is not installed" >&2; exit 1; }
done

home="$(mktemp -d)"
trap 'rm -rf "$home"' EXIT
mkdir -p "$home/data" "$home/run"
chmod 700 "$home/run"

# No display: the daemon must never put a password dialog (gcr-prompter) on the screen of whoever runs this. An
# empty password made it prompt for one; a non-empty one creates the login keyring unlocked, with no prompt.
unset DISPLAY WAYLAND_DISPLAY
# Inside the new session bus: start the daemon (it forks and keeps running until the bus goes away with
# dbus-run-session), create and unlock the login keyring with the password read from stdin, then run the command.
export XDG_DATA_HOME="$home/data" XDG_RUNTIME_DIR="$home/run"
# shellcheck disable=SC2016 # expanded by the inner shell
exec_inner='printf "throw-away" | gnome-keyring-daemon --daemonize --unlock --components=secrets >/dev/null && exec "$@"'
set +e
dbus-run-session -- sh -c "$exec_inner" sh "$@"
status=$?
set -e
exit "$status"

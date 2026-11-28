#!/bin/sh
# Editora's command on Linux: the menu entries, the `editora` command and the AppImage start the app through this
# script, which the app image carries as bin/editora beside jpackage's launcher bin/Editora.
#
# glibc gives each thread that meets contention a malloc arena of its own, up to eight per core, and an editor's
# hundred-odd threads keep theirs. Capping them at two cut a large project's resident memory by about a seventh
# (docs/performance.md, "Memory on a big project, measured"). glibc reads the cap when the process starts, before
# the JVM runs any of Editora's code, so it has to come from the environment, and jpackage's launcher cannot set one.
# A value of your own wins.
: "${MALLOC_ARENA_MAX:=2}"
export MALLOC_ARENA_MAX
exec "$(dirname "$(readlink -f "$0")")/Editora" "$@"

#!/usr/bin/env bash
# Runs a test command so that a hang still leaves a log that says where it hung.
#
#   scripts/ci/watch-test-run.sh <seconds> -- <command> [args...]
#
# Why: on Windows a test run that hangs takes its step past every limit. Surefire's -Dsurefire.timeout ends its
# test JVM, but a process the tests started and left running keeps the step's output pipe open, so the step cannot
# end at its own timeout either; the job runs into its limit, is cancelled, and GitHub keeps no log at all (the Full
# tests "FX tests (windows-latest, windows-fx subset)" job, about one run in seven from 2026-11-29). So here:
#
# - The command's output goes to a file, never to the step's pipe, and is copied to the step's output every few
#   seconds. On Windows that is not enough: a new process inherits every inheritable handle of its parent, the
#   step's output pipe included, whatever its own output is redirected to. So there the command is started
#   through WMI (Win32_Process.Create), which hands it nothing of this step's; a process the tests leave behind
#   can then no longer keep the step open.
# - After <seconds> the run is stopped: the test class it was in is named, its JVMs' threads are dumped, every
#   process started during the run is listed with its parent and command line, and the command's own are killed.
#   The step then fails as an ordinary failure, and the steps after it (dumps, reports) still run.
# - When the command ends by itself, any process it started that is still alive is listed (with a warning) and
#   killed, so a leak shows on a green run too.
#
# Exit status: the command's own, or 124 when it was stopped.
set -u

if [ $# -lt 3 ] || [ "$2" != "--" ]; then
    echo "usage: $0 <seconds> -- <command> [args...]" >&2
    exit 2
fi
deadline=$1
shift 2

log=${WATCH_LOG:-target/watched-run.log}
mkdir -p "$(dirname "$log")"
: > "$log"
status_file="$log.status"
runner="$log.run.sh"
rm -f "$status_file"
windows=false
case "$(uname -s)" in MINGW* | MSYS* | CYGWIN*) windows=true ;; esac

# Every process as "pid<TAB>parent<TAB>name<TAB>command line", one per line.
processes() {
    if $windows; then
        timeout 120 powershell.exe -NoProfile -NonInteractive -Command \
            'Get-CimInstance Win32_Process | ForEach-Object { "$($_.ProcessId)`t$($_.ParentProcessId)`t$($_.Name)`t$($_.CommandLine)" }' \
            2> /dev/null | tr -d '\r'
    else
        ps -eo pid=,ppid=,comm=,args= 2> /dev/null |
            awk '{ pid = $1; ppid = $2; name = $3; $1 = $2 = $3 = ""; sub(/^ +/, ""); print pid "\t" ppid "\t" name "\t" $0 }'
    fi
}

before=$(mktemp)
processes | cut -f1 | sort -u > "$before"

# Every process alive now that was not before the command started.
started_since() {
    processes | awk -F'\t' 'NR == FNR { seen[$1] = 1; next } !($1 in seen)' "$before" -
}

# The processes the command started, and theirs: those whose parents lead up to it, or to a process that has
# ended but was itself started during the run (an orphan of the tests, the case this script exists for), except
# this script's own helpers, whose parents (Git Bash subshells) are often gone by the time they are listed.
# Processes that system services started meanwhile lead to a process that was running before, and are left alone.
ours() { # <root pid>
    processes | awk -F'\t' -v root="$1" -f <(cat << 'AWK'
function helper(l,   f, name) {
    split(l, f, "\t"); name = tolower(f[3])
    return name ~ /^(powershell|conhost|wmiprvse|tr|awk|gawk|cut|sort|grep|head|tail|wc|cat|ps|mktemp|sleep|tasklist|taskkill|jps|jcmd|cygpath|iconv|base64|timeout)(\.exe)?$/
}
NR == FNR { before[$1] = 1; next }
{ parent[$1] = $2; line[$1] = $0; alive[$1] = 1 }
END {
    for (p in line) {
        if (p in before) continue
        q = p; mine = (p == root)
        for (i = 0; i < 64 && !mine; i++) {
            up = parent[q]
            if (up == root) { mine = 1; break }
            if (!(up in alive)) { mine = !(up in before) && !helper(line[p]); break }
            if (up in before) break
            q = up
        }
        if (mine) print line[p]
    }
}
AWK
    ) "$before" -
}

kill_listed() { # reads "pid<TAB>…" lines
    while IFS=$'\t' read -r p _; do
        [ -n "$p" ] || continue
        if $windows; then
            taskkill //T //F //PID "$p" > /dev/null 2>&1 || true
        else
            kill -9 "$p" 2> /dev/null || true
        fi
    done
}

# The test class a Surefire run was in: the last "Running X" with no "Tests run: … in X" after it.
running_class() {
    awk '/\[INFO\] Running /{ c = $NF } /Tests run: .* in /{ if ($NF == c) c = "" } END { print (c == "" ? "(between classes)" : c) }' "$log"
}

# The command, its output to the log and its exit status to a file, as a script any bash can run.
{
    printf 'cd %q || exit 1\n' "$PWD"
    printf '%q ' "$@"
    printf '< /dev/null > %q 2>&1\n' "$log"
    printf 'echo $? > %q\n' "$status_file"
} > "$runner"

# Windows: starts the runner through WMI, where it inherits nothing of this step; prints its Windows pid.
start_detached() {
    local bash_exe cmdline quoted_cmd dir script_file script
    bash_exe=$(cygpath -w "$(command -v bash)")
    cmdline="\"$bash_exe\" --noprofile --norc \"$(cygpath -w "$runner")\""
    quoted_cmd=$(printf '%s' "$cmdline" | sed "s/'/''/g") # a PowerShell single-quoted string doubles its quotes
    dir=$(cygpath -w "$PWD")
    # Written to a file, not built in $( ... ): macOS's bash 3.2 cannot parse a here-document with quotes inside a
    # command substitution, and this file is parsed there too (the macOS pure lane), even though only Windows runs it.
    script_file=$(mktemp)
    cat > "$script_file" << PS
\$envs = [string[]](Get-ChildItem env: | ForEach-Object { "\$(\$_.Name)=\$(\$_.Value)" })
\$si = New-CimInstance -ClassName Win32_ProcessStartup -ClientOnly -Property @{ EnvironmentVariables = \$envs; ShowWindow = [uint16]0 }
\$r = Invoke-CimMethod -ClassName Win32_Process -MethodName Create -Arguments @{ CommandLine = '$quoted_cmd'; CurrentDirectory = '$dir'; ProcessStartupInformation = \$si }
if (\$r.ReturnValue -ne 0) { exit 1 }
\$r.ProcessId
PS
    script=$(cat "$script_file")
    rm -f "$script_file"
    timeout 120 powershell.exe -NoProfile -NonInteractive -EncodedCommand \
        "$(printf '%s' "$script" | iconv -f UTF-8 -t UTF-16LE | base64 -w0)" 2> /dev/null |
        tr -d '\r' | grep -E '^[0-9]+$'
}

pid=""
root=""
if $windows; then
    root=$(start_detached)
    [ -n "$root" ] || echo "::warning::watch-test-run: WMI did not start the run; starting it from this step instead"
fi
if [ -z "$root" ]; then
    # A command started with & in a non-interactive shell has SIGINT and SIGQUIT ignored, and every program it starts
    # inherits that: a test's Python then ignores the interrupt Stop sends it, and its finally and atexit never run
    # (ProcessRegistryInterruptProcessTest failed 3/3 on the macOS pure lane). The run gets both back at their defaults.
    if command -v perl > /dev/null 2>&1; then
        perl -e '$SIG{INT} = $SIG{QUIT} = "DEFAULT"; exec @ARGV or die "exec: $!\n"' bash "$runner" &
    else
        bash "$runner" &
    fi
    pid=$!
    root=$pid
    if $windows && [ -r "/proc/$pid/winpid" ]; then
        root=$(cat "/proc/$pid/winpid")
    fi
fi

running() {
    [ -s "$status_file" ] && return 1
    if [ -n "$pid" ]; then
        kill -0 "$pid" 2> /dev/null
    else
        tasklist //FI "PID eq $root" //NH 2> /dev/null | tr -d '\r' | grep -qw "$root"
    fi
}

copied=0
copy_new_output() {
    local size
    size=$(wc -c < "$log")
    if [ "$size" -gt "$copied" ]; then
        tail -c +"$((copied + 1))" "$log" | head -c "$((size - copied))"
        copied=$size
    fi
}

start=$SECONDS
stopped=false
while running; do
    copy_new_output
    if [ $((SECONDS - start)) -ge "$deadline" ]; then
        stopped=true
        break
    fi
    sleep 5
done
copy_new_output

if $stopped; then
    echo
    echo "::error::watch-test-run: still running after ${deadline}s, in $(running_class); stopping it"
    leftovers=$(ours "$root")
    echo "===== thread dumps of the command's JVMs ====="
    for jvm in $(timeout 60 jps -q 2> /dev/null); do
        printf '%s\n' "$leftovers" | cut -f1 | grep -qx "$jvm" || continue
        echo "----- $(timeout 60 jps -l 2> /dev/null | awk -v p="$jvm" '$1 == p') -----"
        timeout 60 jcmd "$jvm" Thread.print 2>&1 || true
    done
    echo "===== every process started during the run (pid, parent, name, command line) ====="
    started_since
    echo "===== of those, the test command's own (killed now) ====="
    echo "$leftovers"
    if $windows; then
        taskkill //T //F //PID "$root" > /dev/null 2>&1 || true
    fi
    [ -n "$pid" ] && kill -9 "$pid" 2> /dev/null
    echo "$leftovers" | kill_listed
    [ -n "$pid" ] && wait "$pid" 2> /dev/null
    rm -f "$before"
    exit 124
fi

[ -n "$pid" ] && wait "$pid"
status=$(cat "$status_file" 2> /dev/null)
case "$status" in
    '' | *[!0-9]*)
        echo "::error::watch-test-run: the run ended without an exit status"
        status=1
        ;;
esac
leftovers=$(ours "$root")
if [ -n "$leftovers" ]; then
    echo
    echo "::warning::watch-test-run: processes the run started are still alive after it ended (killing them):"
    echo "$leftovers"
    echo "$leftovers" | kill_listed
fi
rm -f "$before"
exit "$status"

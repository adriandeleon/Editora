#!/usr/bin/env bash
#
# Does the fix come with a test that fails without it? (AGENTS.md: every bug fix ships a regression test that
# fails before the fix and passes after it.)
#
#   scripts/ci/fail-before.sh [base]      base defaults to origin/master
#
# Takes the test classes the change adds or edits (src/test/java/**/*Test.java), puts them in a scratch worktree
# on top of the base commit's code (src/main, src/native, scripts, .github and user-docs: FailBefore.CODE_ROOTS; files the
# change added there are removed), and runs them there.
# The other test classes are left out of that tree: they may use code the change adds and would stop the compile.
#
# Fails when the change has no test, or when every one of its tests passes on the old code. A test that does not
# compile against the old code (it calls a helper the fix adds) is left out while another of the change's tests
# remains; when none can run, or the rest all pass, the result is inconclusive: a warning, not a failure.
# When they all pass and the change edits pom.xml, they run once more with the base commit's pom.xml too: a fix to
# the build is tested by a test that reads the pom. The new pom comes first because the tests may need what it adds;
# only a test that fails with the old one changes the verdict.
#
# The verdict is ci.FailBefore's; CI runs this on pull requests that are fixes (the `fail-before` job in ci.yml).
#
set -euo pipefail

repo="$(git rev-parse --show-toplevel)"
base_ref="${1:-origin/master}"
base="$(git -C "$repo" merge-base "$base_ref" HEAD)"
work="$(mktemp -d "${TMPDIR:-/tmp}/fail-before.XXXXXX")"
tree="$work/tree"

cleanup() {
  git -C "$repo" worktree remove --force "$tree" >/dev/null 2>&1 || true
  rm -rf "$work"
}
trap cleanup EXIT

git -C "$repo" diff --name-status --no-renames "$base" HEAD > "$work/changes.txt"
java "$repo/scripts/ci/FailBefore.java" tests "$work/changes.txt" > "$work/tests.txt"
if [ ! -s "$work/tests.txt" ]; then
  echo "::error title=No regression test::The change adds or edits no test class (src/test/java/**/*Test.java)." \
    "A fix ships a test that fails without it; if the bug cannot be tested, label the pull request" \
    "no-regression-test and say why in it."
  exit 1
fi
echo "Test classes the change adds or edits:"
sed 's/^/  /' "$work/tests.txt"

git -C "$repo" worktree add --detach --quiet "$tree" HEAD
cd "$tree"

# The code before the fix: the base commit's src/main, src/native, scripts, workflows and guide, without what the change added
# there. Not only src/main: a test that reads a script (ShotScriptTest) ran on the fixed script and passed (#1963).
while IFS= read -r root; do
  if git cat-file -e "$base:${root%/}" 2> /dev/null; then
    git checkout --quiet "$base" -- "$root"
  fi
done < <(java "$repo/scripts/ci/FailBefore.java" roots)
java "$repo/scripts/ci/FailBefore.java" added "$work/changes.txt" | xargs -r rm -f --

sed 's#\.#/#g; s#^#src/test/java/#; s#$#.java#' "$work/tests.txt" > "$work/keep.txt"

# Other test classes may use code the change adds and stop the compile. They cannot simply all go: helpers
# (WindowRig, ProjectPanelRig) call into test classes. So compile, drop the other *Test.java files javac
# complains about, and try again, a few rounds at most. One of the change's own test classes that needs the new
# code goes too while another is left; then no failure is inconclusive ("partial"), since the class left out may
# be the one that shows the bug. An error left in a helper, or in the last of the change's classes, is
# inconclusive.
mvn_args=(-B --no-transfer-progress -Dspotless.check.skip=true -Djacoco.skip=true -Ddocs.render=skip)
compiled=false
partial=false
for round in 1 2 3 4 5; do
  if ./mvnw "${mvn_args[@]}" -q test-compile > "$work/compile.log" 2>&1; then
    compiled=true
    break
  fi
  grep -oE '^\[ERROR\] [^:]*/src/test/java/[^:]*Test\.java' "$work/compile.log" \
    | sed -E 's#^\[ERROR\] .*/(src/test/java/)#\1#' | sort -u > "$work/broken.txt" || true
  grep -vxF -f "$work/keep.txt" "$work/broken.txt" > "$work/drop.txt" || true
  grep -xF -f "$work/keep.txt" "$work/broken.txt" > "$work/mine.txt" || true
  if [ -s "$work/mine.txt" ] && grep -qvxF -f "$work/mine.txt" "$work/keep.txt"; then
    echo "Compile round $round: the change's test classes that need the new code are left out:"
    sed 's/^/  /' "$work/mine.txt"
    cat "$work/mine.txt" >> "$work/drop.txt"
    grep -vxF -f "$work/mine.txt" "$work/keep.txt" > "$work/keep.next" && mv "$work/keep.next" "$work/keep.txt"
    partial=true
  fi
  if [ ! -s "$work/drop.txt" ]; then
    break
  fi
  echo "Compile round $round: leaving out $(wc -l < "$work/drop.txt") test classes that do not compile on the old code"
  xargs -r rm -f -- < "$work/drop.txt"
done
sed 's#^src/test/java/##; s#\.java$##; s#/#.#g' "$work/keep.txt" > "$work/tests.txt"
if [ "$compiled" = true ] && [ "$partial" = true ]; then
  compiled=partial
fi
if [ "$compiled" = false ]; then
  echo "The tests do not compile against the code before the change:"
  grep -E '^\[ERROR\] .*\.java' "$work/compile.log" | sort -u | head -20 || tail -30 "$work/compile.log"
else
  # Their failures are the point here: the exit code is not the verdict, the reports are.
  ./mvnw "${mvn_args[@]}" -Dsurefire.rerunFailingTestsCount=0 -Dsurefire.failIfNoSpecifiedTests=false \
    -Dtest="$(paste -sd, "$work/tests.txt")" test > "$work/test.log" 2>&1 || true
fi

status=0
java "$repo/scripts/ci/FailBefore.java" verdict "$tree/target/surefire-reports" "$compiled" > "$work/verdict.txt" \
  || status=$?
if [ "$status" = 1 ] && [ "$(java "$repo/scripts/ci/FailBefore.java" build "$work/changes.txt")" = yes ]; then
  echo "All of them pass, and the change edits pom.xml: running them again with the pom.xml before it"
  git checkout --quiet "$base" -- pom.xml
  rm -rf target/surefire-reports
  if ./mvnw "${mvn_args[@]}" -q test-compile > "$work/compile.log" 2>&1; then
    ./mvnw "${mvn_args[@]}" -Dsurefire.rerunFailingTestsCount=0 -Dsurefire.failIfNoSpecifiedTests=false \
      -Dtest="$(paste -sd, "$work/tests.txt")" test > "$work/test.log" 2>&1 || true
    # Only a test that failed counts: no report, or every test skipped, leaves the first verdict standing.
    if java "$repo/scripts/ci/FailBefore.java" verdict "$tree/target/surefire-reports" true > "$work/pom-verdict.txt" \
      && grep -q '^Fails before the fix' "$work/pom-verdict.txt"; then
      cat "$work/pom-verdict.txt"
      exit 0
    fi
  fi
fi
cat "$work/verdict.txt"
exit "$status"

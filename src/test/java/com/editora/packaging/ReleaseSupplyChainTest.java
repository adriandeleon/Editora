package com.editora.packaging;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Guards the trust boundaries of the CI and release workflows.
 *
 * <p>None of this is exercised by a local build, and a regression is silent: a workflow with a floating
 * action tag, a write-scoped token on a build leg, or an unverified download runs exactly as well as a
 * correct one — until the day it matters. The checks are textual on purpose (the workflows are YAML that no
 * dependency of this project parses), and each message says what the rule protects.
 */
@Tag("guard")
class ReleaseSupplyChainTest {

    private static final Path REPO = Path.of(System.getProperty("user.dir"));
    private static final Path WORKFLOWS = REPO.resolve(Path.of(".github", "workflows"));

    private static String read(Path path) throws IOException {
        return Files.readString(path).replace("\r\n", "\n");
    }

    private static List<Path> workflows() throws IOException {
        try (var files = Files.list(WORKFLOWS)) {
            return files.filter(p -> p.getFileName().toString().endsWith(".yml"))
                    .sorted()
                    .toList();
        }
    }

    /** {@code job id -> the text of that job}, split on the two-space-indented keys under {@code jobs:}. */
    private static Map<String, String> jobs(String workflow) {
        Map<String, String> jobs = new LinkedHashMap<>();
        String body = workflow.substring(workflow.indexOf("\njobs:\n") + "\njobs:\n".length());
        Matcher m = Pattern.compile("(?m)^  ([A-Za-z0-9_-]+):\\s*$").matcher(body);
        List<int[]> starts = new ArrayList<>();
        List<String> names = new ArrayList<>();
        while (m.find()) {
            starts.add(new int[] {m.start(), m.end()});
            names.add(m.group(1));
        }
        for (int i = 0; i < names.size(); i++) {
            int end = i + 1 < names.size() ? starts.get(i + 1)[0] : body.length();
            jobs.put(names.get(i), body.substring(starts.get(i)[1], end));
        }
        return jobs;
    }

    @Test
    void everyActionIsPinnedToAFullCommitShaWithItsVersionInAComment() throws IOException {
        Pattern uses = Pattern.compile("(?m)^\\s*(?:- )?uses:\\s*(.+)$");
        Pattern pinned = Pattern.compile("[\\w.-]+/[\\w./-]+@[0-9a-f]{40}\\s+#\\s*v?\\d\\S*");
        // This repository's own composite actions come with the checkout, at the commit being built.
        Pattern local = Pattern.compile("\\./(?:editora/)?\\.github/actions/[\\w-]+");
        List<String> floating = new ArrayList<>();
        int seen = 0;
        for (Path workflow : workflows()) {
            Matcher m = uses.matcher(read(workflow));
            while (m.find()) {
                seen++;
                String action = m.group(1).trim();
                if (!pinned.matcher(action).matches() && !local.matcher(action).matches()) {
                    floating.add(workflow.getFileName() + ": " + action);
                }
            }
        }
        assertTrue(seen > 10, "found only " + seen + " `uses:` lines — the scan is broken");
        assertTrue(
                floating.isEmpty(),
                "a tag or branch is mutable; pin each action as `owner/repo@<40-hex sha> # vX.Y.Z`: " + floating);
    }

    @Test
    void theWorkflowTokenIsReadOnlyUnlessAJobAsksForMore() throws IOException {
        for (Path workflow : workflows()) {
            String text = read(workflow);
            assertTrue(
                    text.contains("\npermissions:\n  contents: read\n"),
                    workflow.getFileName() + " must default the token to `contents: read`");
        }
        Map<String, String> release = jobs(read(WORKFLOWS.resolve("release.yml")));
        for (var job : release.entrySet()) {
            boolean writes = job.getValue().contains("contents: write");
            boolean mayWrite = job.getKey().equals("release") || job.getKey().equals("bump");
            assertEquals(mayWrite, writes, "release.yml job `" + job.getKey() + "`: unexpected token scope");
        }
    }

    /**
     * Regression (v0.32.0's release run): the preflight waited for {@code Risk review} on the merge commit, where a
     * check that runs on pull requests only never starts.
     */
    @Test
    void thePreflightReadsPullRequestOnlyChecksFromThePullRequest() throws IOException {
        Matcher names = Pattern.compile("PULL_REQUEST_CHECKS = List\\.of\\(([^)]*)\\)")
                .matcher(read(REPO.resolve(Path.of("scripts", "release", "CheckRelease.java"))));
        assertTrue(names.find(), "CheckRelease.java names no check it reads from the merged pull request");
        assertEquals(
                "\"Risk review\"",
                names.group(1),
                "a check listed here is not looked for on the released commit, so list only one that cannot run there");
        String review = read(WORKFLOWS.resolve("risk-review.yml"));
        assertTrue(review.contains("\n    name: Risk review\n"), "the check is named after this job");
        String triggers = review.substring(review.indexOf("\non:\n"), review.indexOf("\npermissions:\n"));
        assertTrue(triggers.contains("\n  pull_request:\n"), triggers);
        assertFalse(
                triggers.contains("\n  push:"), "it runs on master too now: the preflight can want it on the commit");
        assertTrue(
                jobs(read(WORKFLOWS.resolve("release.yml"))).get("preflight").contains("\n      pull-requests: read"),
                "the preflight's token must be able to read the merged pull request");
    }

    @Test
    void onlyTheJobThatPushesKeepsItsCheckoutCredentials() throws IOException {
        for (Path workflow : workflows()) {
            for (var job : jobs(read(workflow)).entrySet()) {
                String body = job.getValue();
                if (!body.contains("actions/checkout@")) {
                    continue;
                }
                boolean pushes = body.contains("git push");
                assertEquals(
                        !pushes,
                        body.contains("persist-credentials: false"),
                        workflow.getFileName() + " job `" + job.getKey()
                                + "`: a checkout keeps the token in .git/config unless persist-credentials is false,"
                                + " and only a job that pushes needs it");
            }
        }
    }

    @Test
    void everyJobHasATimeout() throws IOException {
        List<String> unbounded = new ArrayList<>();
        for (Path workflow : workflows()) {
            jobs(read(workflow)).forEach((name, body) -> {
                if (!body.contains("\n    timeout-minutes:")) {
                    unbounded.add(workflow.getFileName() + ":" + name);
                }
            });
        }
        assertTrue(unbounded.isEmpty(), "a hung job otherwise holds a runner for six hours: " + unbounded);
    }

    @Test
    void noJobRunsOnTheRetiredMacOs14Image() throws IOException {
        for (Path workflow : workflows()) {
            assertFalse(
                    Pattern.compile("os:\\s*\\[?[^\\n#]*macos-14\\b")
                            .matcher(read(workflow))
                            .find(),
                    workflow.getFileName() + " still schedules a job on macos-14, retired on 2026-11-02");
        }
    }

    @Test
    void ciInstallsRipgrepFromTheChecksummedReleaseNotApt() throws IOException {
        String ci = read(WORKFLOWS.resolve("ci.yml"));
        int start = ci.indexOf("- name: Install ripgrep");
        assertTrue(start >= 0, "ci.yml lost its Install ripgrep step (Find in Files tests would skip silently)");
        int end = ci.indexOf("\n      - name: ", start + 1);
        String step = ci.substring(start, end < 0 ? ci.length() : end);
        // 2026-12-09: some ubuntu-latest (26.04) runner images list only the Microsoft apt source, so
        // `apt-get install ripgrep` failed a whole test shard before any test ran (PR #2206).
        assertFalse(
                step.contains("apt-get install"),
                "ci.yml installs ripgrep with apt; some runner images have no Ubuntu source");
        assertTrue(
                step.contains("sha256sum -c") && step.contains("RG_SHA256:"),
                "ci.yml's ripgrep download must be checked against a pinned SHA-256");
    }

    @Test
    void theShippedPlatformsEachRunThePureSuiteInCi() throws IOException {
        String full = read(WORKFLOWS.resolve("full-tests.yml"));
        String lane = jobs(full).get("pure-tests");
        assertTrue(lane != null, "full-tests.yml lost its Windows/macOS test lane");
        assertTrue(lane.contains("windows-latest") && lane.contains("macos-15"), "pure-tests must cover both");
        assertTrue(lane.contains("-DexcludedGroups=fx"), "pure-tests runs the pure suite");
    }

    @Test
    void windowsRunsTheWindowsFxSliceAndEveryFullTestsJobSharesOneCondition() throws IOException {
        Map<String, String> jobs = jobs(read(WORKFLOWS.resolve("full-tests.yml")));
        String lane = jobs.get("windows-fx-tests");
        assertTrue(lane != null, "full-tests.yml lost its Windows FX lane");
        assertTrue(lane.contains("runs-on: windows-latest"), "windows-fx-tests must run on Windows");
        assertTrue(lane.contains("-Dgroups=windows-fx"), "windows-fx-tests runs the classes tagged windows-fx");
        Pattern condition = Pattern.compile("(?m)^    if: (.+)$");
        Set<String> conditions = new HashSet<>();
        for (Map.Entry<String, String> job : jobs.entrySet()) {
            Matcher m = condition.matcher(job.getValue());
            assertTrue(m.find(), job.getKey() + " has no job-level if: (it would run on every pull request)");
            conditions.add(m.group(1));
        }
        assertEquals(1, conditions.size(), "full-tests.yml's jobs must share one if: " + conditions);
    }

    @Test
    void theWindowsTestRunsGoThroughTheWatcherSoAHangKeepsItsLog() throws IOException {
        Map<String, String> jobs = jobs(read(WORKFLOWS.resolve("full-tests.yml")));
        for (String name : List.of("pure-tests", "windows-fx-tests")) {
            String lane = jobs.get(name);
            assertTrue(lane != null, "full-tests.yml lost " + name);
            int watcher = lane.indexOf("scripts/ci/watch-test-run.sh");
            int tests = lane.indexOf("./mvnw ");
            // 2026-11-29 on: about one Windows FX run in seven held its step's output past every limit, was
            // cancelled at the job's, and GitHub kept no log of where it hung.
            assertTrue(
                    watcher >= 0 && tests > watcher,
                    name + " must run its tests through scripts/ci/watch-test-run.sh, or a hang loses the whole log");
        }
    }

    @Test
    void everyJobThatInstallsJdtlsFetchesItsMavenPluginsBeforeTheTestsRun() throws IOException {
        int seen = 0;
        for (Path workflow : workflows()) {
            for (var job : jobs(read(workflow)).entrySet()) {
                String text = job.getValue();
                int install = text.indexOf("scripts/install-jdtls.sh");
                if (install < 0) {
                    continue;
                }
                seen++;
                String where = workflow.getFileName() + ":" + job.getKey();
                int fetch = text.indexOf("scripts/fetch-jdtls-maven-plugins.sh");
                int tests = text.indexOf("./mvnw ", install);
                // Nightly Full tests 2026-11-29: m2e fetched them from a throttled Maven Central mid-probe.
                assertTrue(
                        fetch > install && (tests < 0 || fetch < tests),
                        where + " must fetch jdtls's Maven plugins after installing it and before the tests");
            }
        }
        assertTrue(seen > 0, "no job installs jdtls any more — the scan is broken");
    }

    @Test
    void aReleaseIsGatedOnTheTagMatchingThePomAndOnEveryAssetBeingPresent() throws IOException {
        String release = read(WORKFLOWS.resolve("release.yml"));
        assertTrue(
                release.contains("tags: ['v[0-9]+.[0-9]+.[0-9]+*']"), "only version-shaped tags may start a release");
        Map<String, String> jobs = jobs(release);
        assertTrue(jobs.get("preflight").contains("CheckRelease.java version"), "the tag/pom preflight is gone");
        assertTrue(
                jobs.get("preflight").contains("CheckRelease.java ci")
                        && jobs.get("preflight").contains("--mode enforce"),
                "the preflight no longer refuses a commit that CI did not pass");
        assertTrue(
                Pattern.compile("CheckRelease\\.java full [^\\n]*--mode enforce")
                        .matcher(jobs.get("preflight"))
                        .find(),
                "the preflight no longer refuses a commit without a green Full tests run (the Windows and macOS"
                        + " suites run nowhere else before a release)");
        for (String job : List.of("build", "native-experimental", "docs-site")) {
            assertTrue(
                    jobs.get(job).contains("needs: preflight") || jobs.get(job).contains("needs: [preflight,"),
                    job + " must wait for the preflight");
        }
        String publish = jobs.get("release");
        int check = publish.indexOf("CheckRelease.java assets");
        int jreleaser = publish.indexOf("jreleaser/release-action@");
        assertTrue(check >= 0, "the release job no longer verifies the expected assets");
        assertTrue(check < jreleaser, "the asset check must run BEFORE JReleaser publishes an immutable release");
        assertTrue(
                Pattern.compile("\\n\\s+version: \\d+\\.\\d+\\.\\d+\\n")
                        .matcher(publish)
                        .find(),
                "the JReleaser version the action downloads must be pinned (its default is `latest`)");
    }

    @Test
    void theUserGuideIsRenderedWithTheWebsiteBranchThatTracksThisRepo() throws IOException {
        // 0.29.0's dry run: editora-website's master still listed screenshots this repo's user-docs/ had renamed,
        // so its build refused the guide. website-next is kept in step with Editora master; master is not.
        String docs = jobs(read(WORKFLOWS.resolve("release.yml"))).get("docs-site");
        assertTrue(
                docs.contains("repository: adriandeleon/editora-website"), "docs-site no longer checks out the site");
        assertTrue(
                docs.contains("ref: website-next"),
                "docs-site must render with editora-website's website-next: its master documents the release"
                        + " already out and can lag user-docs/");
    }

    @Test
    void theMacOsDmgIsSignedBeforeTheBuildAndNotarizedAfterIt() throws IOException {
        String build = jobs(read(WORKFLOWS.resolve("release.yml"))).get("build");
        int importCert = build.indexOf("- name: Import signing certificate (macOS)");
        int dist = build.indexOf("- name: Build native installer (-Pdist)");
        int notarize = build.indexOf("- name: Notarize DMG (macOS)");
        int stage = build.indexOf("- name: Stage artifacts");
        assertTrue(importCert >= 0 && notarize >= 0, "the macOS legs no longer sign and notarize the DMG");
        assertTrue(
                importCert < dist && dist < notarize && notarize < stage,
                "the keychain must exist before -Pdist signs the app, and the DMG must be notarized before it is"
                        + " staged for the release");
        String importStep = build.substring(importCert, dist);
        assertTrue(
                importStep.contains("GITHUB_REF_TYPE\" = \"tag\"") && importStep.contains("exit 1"),
                "a tag without the signing secrets must fail, not publish an unsigned DMG");
        assertTrue(
                importStep.contains("EDITORA_MAC_SIGN_IDENTITY="), "aot_build.java signs only when handed an identity");
        String notarizeStep = build.substring(notarize, stage);
        assertTrue(
                notarizeStep.contains("stapler staple") && notarizeStep.contains("spctl --assess"),
                "notarization must staple the ticket and check the result the way Gatekeeper will");
        assertTrue(
                build.contains("if: always() && steps.macsign.outputs.enabled == 'true'")
                        && build.contains("security delete-keychain"),
                "the keychain holding the private key must be removed even when the leg fails");
    }

    @Test
    void theLinuxPackagesAreSignedOffTheBuildRunnersBeforeTheReleaseSeesThem() throws IOException {
        Map<String, String> jobs = jobs(read(WORKFLOWS.resolve("release.yml")));
        String sign = jobs.get("sign-linux");
        assertTrue(sign != null, "the release no longer signs the Linux packages");
        assertTrue(sign.contains("needs: build"), "sign-linux signs what the build legs uploaded");
        assertFalse(
                jobs.get("build").contains("LINUX_GPG_KEY"),
                "the key must never reach a build leg, which runs whatever Maven resolves");
        assertTrue(
                sign.contains("GITHUB_REF_TYPE\" = \"tag\"") && sign.contains("exit 1"),
                "a tag without the signing key must fail, not publish unsigned packages");
        assertTrue(
                sign.contains("EDITORA_GPG_EXPECTED_KEY=packaging/linux/signing-key.asc"),
                "a tag must be signed by the committed key and no other");
        assertTrue(
                sign.indexOf("sign-linux-packages.sh") < sign.indexOf("check-linux-signatures.sh"),
                "what was signed is checked against the public key alone before it is uploaded");
        for (String target : List.of("linux-x64", "linux-arm64")) {
            assertTrue(
                    sign.contains("name: Editora-${{ steps.ver.outputs.version }}-" + target + "\n")
                            && sign.contains("overwrite: true"),
                    "the signed " + target + " files must replace the build leg's unsigned ones");
        }
        for (String script : List.of("sign-linux-packages.sh", "check-linux-signatures.sh")) {
            String text = read(REPO.resolve(Path.of("scripts", "release", script)));
            assertTrue(
                    text.contains("\"$dir\"/*.tar.gz \"$dir\"/*.jar; do"),
                    script + ": every Linux download, the fat jar included, has a detached signature (REL-16)");
        }
        String publish = jobs.get("release");
        assertTrue(
                publish.contains("needs: [build, sign-linux]")
                        && publish.contains("needs.sign-linux.result == 'success'"),
                "the release must wait for the signed files, and not run without them");
    }

    /** The text of each {@code - uses: actions/setup-java@} step: up to the job's next step. */
    private static List<String> setupJavaSteps(String job) {
        List<String> steps = new ArrayList<>();
        for (String step : job.split("\n      - ")) {
            if (step.contains("uses: actions/setup-java@")) {
                steps.add(step);
            }
        }
        return steps;
    }

    @Test
    void everyJobThatSetsUpAJdkRestoresMavenThroughTheFallbackCacheAndOnlyAMavenJobSavesIt() throws IOException {
        List<String> ownCache = new ArrayList<>();
        List<String> uncached = new ArrayList<>();
        List<String> saving = new ArrayList<>();
        int seen = 0;
        for (Path workflow : workflows()) {
            for (var job : jobs(read(workflow)).entrySet()) {
                String body = job.getValue();
                String where = workflow.getFileName() + ":" + job.getKey();
                List<String> jdks = new ArrayList<>(setupJavaSteps(body));
                for (String step : body.split("\n      - ")) {
                    if (step.contains("uses: graalvm/setup-graalvm@")) {
                        jdks.add(step);
                    }
                }
                if (jdks.isEmpty()) {
                    continue;
                }
                seen++;
                // 2026-12-09/10: setup-java's (and setup-graalvm's) cache restores an exact key or nothing. A pom
                // change, or any pull request against feat/ade, started all ten CI jobs with an empty ~/.m2 at once,
                // and Maven Central answered 429 (maven-enforcer-plugin, maven-clean-plugin, .meta/prefixes.txt).
                for (String step : jdks) {
                    if (Pattern.compile("(?m)^ {10}cache(-read-only|-dependency-path)?:")
                            .matcher(step)
                            .find()) {
                        ownCache.add(where);
                    }
                }
                int checkout = body.indexOf("uses: actions/checkout@");
                int cache = body.indexOf("/.github/actions/maven-cache\n");
                if (cache < 0 || checkout < 0 || checkout > cache) {
                    uncached.add(where);
                    continue;
                }
                // A job with no Maven would save an empty ~/.m2 under the key the building jobs share.
                boolean runsMaven = body.contains("./mvnw ");
                if (!runsMaven && !body.contains("\n          save: 'false'\n")) {
                    saving.add(where);
                }
            }
        }
        assertTrue(seen > 10, "found only " + seen + " jobs that set up a JDK — the scan is broken");
        assertTrue(
                ownCache.isEmpty(),
                "setup-java's own Maven cache has no fallback key; use .github/actions/maven-cache: " + ownCache);
        assertTrue(
                uncached.isEmpty(),
                "every job that sets up a JDK restores ~/.m2 with .github/actions/maven-cache, after its checkout"
                        + " (REL-25's cache, by another action): " + uncached);
        assertTrue(saving.isEmpty(), "a job that runs no Maven only reads the cache (save: 'false'): " + saving);
    }

    /**
     * Git Bash on the Windows runners has no unzip, so mvnw fetched Maven's .tar.gz and checked it against the
     * .zip's distributionSha256Sum: every Windows job failed once the Maven 3.10.3 bump made them download it
     * (2026-12-13). The cache action puts an unzip on PATH there, before any mvnw runs.
     */
    @Test
    void windowsJobsGetAnUnzipSoMvnwChecksTheZipItsSumIsFor() throws IOException {
        Path dir = REPO.resolve(Path.of(".github", "actions", "maven-cache"));
        String action = read(dir.resolve("action.yml"));
        int step = action.indexOf("- name: Give Git Bash an unzip for mvnw (Windows)");
        assertTrue(step >= 0, "the maven-cache action gives the Windows runners an unzip");
        String body = action.substring(step);
        assertTrue(body.contains("if: runner.os == 'Windows'\n"), "on Windows only: " + body);
        assertTrue(body.contains("$GITHUB_ACTION_PATH/unzip") && body.contains(">> \"$GITHUB_PATH\""), body);
        Path shim = dir.resolve("unzip");
        String script = read(shim);
        assertTrue(script.startsWith("#!/usr/bin/env bash\n"), "a script Git Bash runs by its #! line");
        assertTrue(script.contains("System32/tar.exe") && script.contains("-d)"), "takes mvnw's -d and unpacks");
        // Executable where the checkout keeps the bit (Git records it; a Windows checkout has no POSIX permissions).
        if (java.nio.file.FileSystems.getDefault().supportedFileAttributeViews().contains("posix")) {
            assertTrue(
                    java.nio.file.Files.getPosixFilePermissions(shim)
                            .contains(java.nio.file.attribute.PosixFilePermission.OWNER_EXECUTE),
                    "the shim is executable");
        }
        String props = read(REPO.resolve(Path.of(".mvn", "wrapper", "maven-wrapper.properties")));
        assertTrue(props.contains("-bin.zip\n") && props.contains("distributionSha256Sum="), "the sum is the .zip's");
    }

    /**
     * A cache only master saves exists only for the kinds and systems a master run builds. Terminal image builds
     * {@code dist} on Windows and macOS but never ran on master, so none was saved: every run there restored the
     * {@code suite} fallback, fetched the -Pdist plugins from Maven Central, and on PR #2443 (2026-12-14) Central
     * answered 429 through all six retries. Every {@code (system, kind)} a job restores must be saved by a job that
     * runs on master: a scheduled workflow, or one pushed to master.
     */
    @Test
    void everyMavenCacheAJobRestoresIsSavedByAJobOnMaster() throws IOException {
        Set<String> restored = new java.util.TreeSet<>();
        Set<String> saved = new HashSet<>();
        Pattern use = Pattern.compile(
                "/\\.github/actions/maven-cache\\n {8}with:\\n {10}kind: ([a-z]+)\\n(?: {10}save: '(\\w+)'\\n)?");
        for (Path workflow : workflows()) {
            String text = read(workflow);
            String on = text.substring(text.indexOf("\non:\n"), text.indexOf("\njobs:\n"));
            boolean onMaster = on.contains("\n  schedule:\n")
                    || Pattern.compile("\\n  push:\\n    branches: \\[[^]]*\\bmaster\\b")
                            .matcher(on)
                            .find();
            for (var job : jobs(text).entrySet()) {
                String body = job.getValue();
                Matcher cache = use.matcher(body);
                if (!cache.find() || body.contains("\n    if: false\n")) {
                    continue;
                }
                String kind = cache.group(1);
                boolean saves = onMaster
                        && !"false".equals(cache.group(2))
                        && !body.contains("\n    if: github.event_name == 'pull_request'\n");
                for (String os : runnerSystems(workflow.getFileName() + ":" + job.getKey(), body)) {
                    restored.add(os + "-" + kind);
                    if (saves) {
                        saved.add(os + "-" + kind);
                    }
                }
            }
        }
        assertTrue(restored.contains("Windows-dist"), "found no Windows dist job — the scan is broken: " + restored);
        restored.removeAll(saved);
        assertTrue(
                restored.isEmpty(),
                "restored but never saved on master, so every run falls back to the suite cache and fetches the"
                        + " rest from Maven Central: " + restored);
    }

    /** The {@code runner.os} values a job runs on: its {@code runs-on:}, or each {@code os:} of its matrix. */
    private static List<String> runnerSystems(String where, String job) {
        Matcher runsOn = Pattern.compile("(?m)^    runs-on: (.+)$").matcher(job);
        assertTrue(runsOn.find(), where + " has no runs-on");
        List<String> labels = new ArrayList<>();
        if (runsOn.group(1).equals("${{ matrix.os }}")) {
            Matcher list = Pattern.compile("(?m)^ +os: \\[(.+)]$").matcher(job);
            if (list.find()) {
                for (String label : list.group(1).split(",")) {
                    labels.add(label.trim());
                }
            }
            Matcher entry = Pattern.compile("\\bos: ([a-z0-9.-]+)").matcher(job);
            while (entry.find()) {
                labels.add(entry.group(1));
            }
        } else {
            labels.add(runsOn.group(1).trim());
        }
        assertFalse(labels.isEmpty(), where + ": found no runner label");
        List<String> systems = new ArrayList<>();
        for (String label : labels) {
            if (label.startsWith("ubuntu-")) {
                systems.add("Linux");
            } else if (label.startsWith("macos-")) {
                systems.add("macOS");
            } else if (label.startsWith("windows-")) {
                systems.add("Windows");
            } else {
                throw new AssertionError(where + ": unknown runner " + label);
            }
        }
        return systems;
    }

    @Test
    void theMavenCacheFallsBackToTheNewestOfItsKindAndOnlyMasterSavesIt() throws IOException {
        String action = read(REPO.resolve(Path.of(".github", "actions", "maven-cache", "action.yml")));
        String key = "key: maven-v1-${{ runner.os }}-${{ inputs.kind }}-${{ hashFiles('pom.xml', '.mvn/**') }}\n";
        String fallback = "restore-keys: |\n"
                + "          maven-v1-${{ runner.os }}-${{ inputs.kind }}-\n"
                + "          maven-v1-${{ runner.os }}-suite-\n";
        String[] steps = action.split("\n    - name: ");
        assertTrue(steps.length >= 3, "maven-cache must start with two steps: restore-and-save, and restore only");
        String saves = steps[1];
        String restores = steps[2];
        // Without the fallback a pom change is an empty ~/.m2 for every job of the next runs (the bug above).
        for (String step : List.of(saves, restores)) {
            assertTrue(step.contains(key), "the key is the kind and the main build's pom and .mvn: " + step);
            assertTrue(step.contains(fallback), "a miss must fall back to the newest cache of its kind: " + step);
            assertTrue(step.contains("~/.m2/repository\n") && step.contains("~/.m2/wrapper\n"), step);
        }
        // Pull requests saved ~110 MB each, scoped to themselves, and pushed the caches past GitHub's 10 GB:
        // the eviction took master's. Only master saves, and every other ref reads master's.
        assertTrue(
                saves.contains("if: inputs.save == 'true' && github.ref == 'refs/heads/master'\n")
                        && saves.contains("uses: actions/cache@"),
                "only master's runs save the Maven cache");
        assertTrue(
                restores.contains("if: inputs.save != 'true' || github.ref != 'refs/heads/master'\n")
                        && restores.contains("uses: actions/cache/restore@"),
                "every other run only restores it");
        Pattern pinned = Pattern.compile("(?m)^\\s*uses: [\\w.-]+/[\\w./-]+@[0-9a-f]{40}\\s+#\\s*v?\\d\\S*$");
        long uses = Pattern.compile("(?m)^\\s*uses: ").matcher(action).results().count();
        assertTrue(uses >= 2, "the scan is broken");
        assertEquals(uses, pinned.matcher(action).results().count(), "pin each action to a full commit SHA");
    }

    /**
     * On 2026-12-20 Maven Central answered HTTP 429 to single runners from their first request on (a shared IP
     * address others had used up) while the same run's other runners downloaded fine; the five retries in
     * .mvn/maven.config ran out after 75 s and three CI runs failed. The test workflows' Maven jobs fall back to
     * Google's mirror of Central for what Central refuses, through CI-only settings that keep Central first. A
     * release resolves from Central alone.
     */
    @Test
    void theTestWorkflowsFallBackToACentralMirrorAndTheReleaseDoesNot() throws IOException {
        String fallback = "uses: ./.github/actions/maven-central-fallback\n";
        List<String> missing = new ArrayList<>();
        int seen = 0;
        for (String name : List.of("ci.yml", "full-tests.yml")) {
            for (var job : jobs(read(WORKFLOWS.resolve(name))).entrySet()) {
                String body = job.getValue();
                if (!body.contains("./mvnw ")) {
                    continue;
                }
                seen++;
                int setup = body.indexOf("uses: actions/setup-java@");
                int at = body.indexOf(fallback);
                // setup-java writes ~/.m2/settings.xml; the fallback's copy must come after it to count.
                if (setup < 0 || at < setup) {
                    missing.add(name + ":" + job.getKey());
                }
            }
        }
        assertTrue(seen >= 10, "found only " + seen + " Maven jobs in the test workflows — the scan is broken");
        assertTrue(
                missing.isEmpty(),
                "a test workflow's Maven job falls back to the Central mirror, after setup-java: " + missing);

        assertFalse(
                read(WORKFLOWS.resolve("release.yml")).contains("maven-central-fallback"),
                "a release resolves from Maven Central alone, not through the CI mirror");

        String settings = read(REPO.resolve(Path.of(".github", "actions", "maven-central-fallback", "settings.xml")));
        assertTrue(
                settings.contains("<activeProfile>central-fallback</activeProfile>"),
                "the fallback profile must be active");
        for (String kind : List.of("repositories", "pluginRepositories")) {
            String list = settings.substring(settings.indexOf("<" + kind + ">"), settings.indexOf("</" + kind + ">"));
            int central = list.indexOf("<url>https://repo.maven.apache.org/maven2</url>");
            int mirror = list.indexOf("<url>https://maven-central.storage-download.googleapis.com/maven2</url>");
            assertTrue(
                    central >= 0 && mirror > central,
                    kind + ": Maven Central first, so the mirror is asked only for what Central refused");
            assertTrue(
                    list.substring(mirror).contains("<checksumPolicy>fail</checksumPolicy>"),
                    kind + ": a mirror download whose checksum does not match fails the build");
        }
    }

    @Test
    void packageManagersPointAtTheWebsite() throws IOException {
        // JReleaser writes project.links.homepage into the Homebrew cask and the winget manifest; it named the
        // GitHub repository, so `brew info` and winget sent people there instead of to editora-project.dev.
        String jreleaser = read(REPO.resolve("jreleaser.yml"));
        assertTrue(
                jreleaser.contains("\n    homepage: https://editora-project.dev\n"),
                "the packages' homepage must be the website");
    }

    @Test
    void theReleaseNotesAreTheVersionsChangelogSectionNotTheCommits() throws IOException {
        String jreleaser = read(REPO.resolve("jreleaser.yml"));
        assertTrue(
                jreleaser.contains("\n    changelog:\n      external: out/release-notes.md\n"),
                "JReleaser must publish the notes ReleaseNotes.java writes (REL-04, DOCS-05)");
        assertFalse(
                jreleaser.contains("commitShortHash") || jreleaser.contains("commitTitle"),
                "the notes are written for the user, not a list of commits (DOCS-05)");
        for (Path workflow : workflows()) {
            assertFalse(
                    read(workflow).contains("generate_release_notes"),
                    workflow.getFileName() + " asks GitHub to generate the notes from the history (DOCS-05)");
        }
        Map<String, String> jobs = jobs(read(WORKFLOWS.resolve("release.yml")));
        assertTrue(
                jobs.get("preflight").contains("scripts/release/ReleaseNotes.java"),
                "the preflight must refuse a tag whose CHANGELOG.md has no section for it");
        String publish = jobs.get("release");
        int notes = publish.indexOf("scripts/release/ReleaseNotes.java");
        int jreleaserStep = publish.indexOf("jreleaser/release-action@");
        assertTrue(notes >= 0 && notes < jreleaserStep, "the release job writes the notes before JReleaser runs");
        assertTrue(publish.contains("out/release-notes.md"), "and where jreleaser.yml reads them");
    }

    @Test
    void theReleaseOpensTheWingetPullRequestThatJReleaserOnlyPushesABranchFor() throws IOException {
        // JReleaser's winget packager pushes the manifests to a branch of the fork and stops there: 0.29.0's
        // pull request on microsoft/winget-pkgs had to be opened by hand. The release job must open it.
        String jreleaser = read(REPO.resolve("jreleaser.yml"));
        assertTrue(
                jreleaser.contains("        branchPush: 'editora-{{projectVersion}}'\n"),
                "the step below looks for the fork branch by this name");
        String publish = jobs(read(WORKFLOWS.resolve("release.yml"))).get("release");
        int jreleaserStep = publish.indexOf("jreleaser/release-action@");
        int prStep = publish.indexOf("- name: Open the winget pull request\n");
        assertTrue(prStep > jreleaserStep && jreleaserStep >= 0, "the pull request is opened after JReleaser pushes");
        String step = publish.substring(prStep, publish.indexOf("\n      - name: ", prStep + 1));
        assertTrue(
                step.contains("gh pr create -R \"$upstream\"") && step.contains("upstream=microsoft/winget-pkgs"),
                "the step opens the pull request on microsoft/winget-pkgs");
        assertTrue(step.contains("branch=\"editora-$VERSION\""), "from the branch JReleaser pushed");
        assertTrue(
                step.contains("GH_TOKEN: ${{ secrets.PACKAGES_TOKEN }}"),
                "the workflow's own token cannot open a pull request on another repository (REL-14)");
        assertTrue(
                step.contains("continue-on-error: true"),
                "like the packager, a failed submission must never fail a published release");
        assertTrue(
                step.contains("!contains(github.ref_name, '-rc')"),
                "an rc pushes no manifest (`active: RELEASE`), so it opens no pull request");
        assertTrue(
                step.contains("--state open") && step.contains("already open"),
                "a rerun must not open a second pull request for the same version");
    }

    @Test
    void theWingetManifestsUseTheSchemaAndPrivacyUrlTheModeratorsRequire() throws IOException {
        // JReleaser's own templates write schema 1.9.0 and no PrivacyUrl, which held up every Editora
        // submission (microsoft/winget-pkgs#516019); it has a setting for neither, so the templates are ours.
        Path templates = REPO.resolve("src/jreleaser/distributions/editora-windows/winget");
        assertTrue(
                read(REPO.resolve("jreleaser.yml")).contains("\n  editora-windows:\n"),
                "JReleaser finds the templates by the distribution's name");
        for (String name : List.of("installer", "locale", "version")) {
            String template = read(templates.resolve(name + ".yaml.tpl"));
            assertTrue(template.contains(".1.28.0.schema.json\n"), name + ": the $schema line");
            assertTrue(template.contains("\nManifestVersion: 1.28.0\n"), name + ": ManifestVersion");
        }
        assertTrue(
                read(templates.resolve("locale.yaml.tpl"))
                        .contains("\nPrivacyUrl: https://editora-project.dev/privacy/\n"),
                "winget policy 1.5.1 requires the product's privacy policy");
    }

    @Test
    void everyBuildLegStartsThePackagedAppBeforeItIsUploaded() throws IOException {
        String build = jobs(read(WORKFLOWS.resolve("release.yml"))).get("build");
        int tarball = build.indexOf("- name: Build install tarball (Linux)");
        int unix = build.indexOf("- name: Smoke-test the packaged app (Linux, macOS)");
        int windows = build.indexOf("- name: Smoke-test the packaged app (Windows)");
        int upload = build.indexOf("- name: Upload installer");
        assertTrue(unix >= 0 && windows >= 0, "every OS's leg must launch the app it packaged (REL-29)");
        assertTrue(
                tarball < unix && tarball < windows && unix < upload && windows < upload,
                "the smoke test runs after the last package is built from the image, and before the upload");
        String unixStep = build.substring(unix, windows);
        String windowsStep = build.substring(windows, build.indexOf("\n      - ", windows + 1));
        assertTrue(unixStep.contains("if: runner.os != 'Windows'"), "the Linux and macOS legs: " + unixStep);
        assertTrue(windowsStep.contains("if: runner.os == 'Windows'"), "the Windows leg: " + windowsStep);
        for (String step : List.of(unixStep, windowsStep)) {
            assertTrue(step.contains("--version") && step.contains("--check-terminal"), step);
            assertFalse(step.contains("continue-on-error"), "a leg whose app does not start must fail");
        }
        assertTrue(windowsStep.contains("editora-cli.exe"), "the Windows console launcher starts too");
    }

    @Test
    void everyReleaseAssetGetsAProvenanceAttestationBeforeItIsPublished() throws IOException {
        Map<String, String> jobs = jobs(read(WORKFLOWS.resolve("release.yml")));
        for (var job : jobs.entrySet()) {
            boolean mints = job.getValue().contains("id-token: write");
            assertEquals(
                    job.getKey().equals("release"),
                    mints,
                    "release.yml job `" + job.getKey() + "`: only the release job may mint an OIDC token");
        }
        String publish = jobs.get("release");
        assertTrue(publish.contains("attestations: write"), "the release job cannot store its attestations");
        int check = publish.indexOf("CheckRelease.java assets");
        int attest = publish.indexOf("actions/attest-build-provenance@");
        int jreleaser = publish.indexOf("jreleaser/release-action@");
        assertTrue(attest >= 0, "the release assets are no longer attested");
        assertTrue(
                check < attest && attest < jreleaser,
                "attest after the asset check and before JReleaser publishes the immutable release");

        List<String> attested = new ArrayList<>();
        Matcher subjects =
                Pattern.compile("subject-path: \\|\\n((?: {12}\\S.*\\n)+)").matcher(publish.substring(attest));
        assertTrue(subjects.find(), "the attestation step lost its `subject-path:` list");
        subjects.group(1).lines().map(String::trim).forEach(attested::add);
        List<String> released = new ArrayList<>();
        String config = read(REPO.resolve("jreleaser.yml"));
        Matcher globs = Pattern.compile("(?m)^    - pattern: '(.+)'$").matcher(config);
        while (globs.find()) {
            released.add(globs.group(1));
        }
        assertFalse(released.isEmpty(), "found no `files.globs` in jreleaser.yml — the scan is broken");
        // A distribution's file (the Homebrew and winget packagers) is attached to the release too; its path
        // names the version as a template, which the attestation's glob writes as `*`.
        int globbed = released.size();
        Matcher packaged = Pattern.compile("(?m)^      - path: '(.+)'$").matcher(config);
        while (packaged.find()) {
            released.add(packaged.group(1).replace("{{Env.EDITORA_BUILD_VERSION}}", "*"));
        }
        assertEquals(
                globbed + 2,
                released.size(),
                "expected the Apple Silicon DMG and the MSI as jreleaser.yml's distribution artifacts");
        assertEquals(released, attested, "every file JReleaser attaches must also be attested, and no other");
    }

    @Test
    void downloadsThatBecomePartOfABuildArePinnedAndVerified() throws IOException {
        String appimage = read(REPO.resolve(Path.of("scripts", "build-appimage.sh")));
        assertFalse(appimage.contains("/continuous/"), "build-appimage.sh downloads from a rolling release");
        assertTrue(appimage.contains("--runtime-file"), "appimagetool would fetch its runtime unverified");
        Matcher hashes = Pattern.compile("_SHA256=\"[0-9a-f]{64}\"").matcher(appimage);
        int count = 0;
        while (hashes.find()) {
            count++;
        }
        assertEquals(4, count, "appimagetool + type2 runtime, for x86_64 and aarch64");

        String wrapper = read(REPO.resolve(Path.of(".mvn", "wrapper", "maven-wrapper.properties")));
        assertTrue(
                Pattern.compile("(?m)^distributionSha256Sum=[0-9a-f]{64}$")
                        .matcher(wrapper)
                        .find(),
                "the Maven wrapper must verify the distribution it downloads");

        String javaDebug = read(REPO.resolve(Path.of("scripts", "install-java-debug.sh")));
        assertFalse(javaDebug.contains("/latest"), "install-java-debug.sh resolves an unpinned release");
        assertTrue(
                Pattern.compile("PINNED_SHA256=\"[0-9a-f]{64}\"")
                        .matcher(javaDebug)
                        .find(),
                "install-java-debug.sh must verify what it downloads (it runs in pull-request CI)");
    }

    @Test
    void dependabotWatchesMavenAndTheActions() throws IOException {
        Path config = REPO.resolve(Path.of(".github", "dependabot.yml"));
        assertTrue(Files.isRegularFile(config), "no Dependabot configuration");
        String text = read(config);
        for (String ecosystem : List.of("package-ecosystem: maven", "package-ecosystem: github-actions")) {
            assertTrue(text.contains(ecosystem), "dependabot.yml is missing `" + ecosystem + "`");
        }
    }
}

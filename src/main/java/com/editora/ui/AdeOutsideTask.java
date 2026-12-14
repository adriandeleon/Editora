package com.editora.ui;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

import com.editora.git.GitChanges;
import com.editora.session.TranscriptEvent;
import com.editora.session.TranscriptModel;
import com.editora.session.TranscriptView;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * Outside the task (H8 of docs/ade-harness-wants.md): which of the files a worktree session changed look unrelated to
 * what it was asked, for the ship track's step before Commit. A file is listed, with each reason it has, when it is
 *
 * <ul>
 *   <li>in the project's risk list ({@value #RISK_FILE}, read as the {@code Risk review} check reads it: {@code [group]}
 *       headers, globs where {@code *} stays inside a directory and {@code **} crosses them, {@code !} lines that take
 *       paths back out);
 *   <li>CI, build or release config ({@code .github/workflows/**}, {@code pom.xml}, {@code Dockerfile}, …);
 *   <li>a lockfile, or a generated file ({@code *.min.js}, {@code node_modules/}, a top-level {@code dist/}, …);
 *   <li>a formatting-only change: every hunk's removed and added lines are the same once whitespace is left out;
 *   <li>not named in the session's plan, when it has one that names any of the changed files (a plan of tasks that
 *       names no file says nothing about which files are in it, and would flag them all).
 * </ul>
 *
 * <p>It reads the header's own reading of the branch against its base ({@link GitChanges.Result}), so it makes no Git
 * call of its own; {@link #read} adds one small file read, off the FX thread. It warns: nothing here stops a commit.
 * Pure except {@link #read}, {@link #readRisks} (disk) and {@link #planText} (FX).
 */
final class AdeOutsideTask {

    /** Where the risk list's read and the classification run, off the FX thread. */
    static final String SITE = "AdeOutsideTask.read";

    /** The project's risk list, relative to the folder read. */
    static final String RISK_FILE = ".github/risk-paths.txt";

    /** The largest risk list read; a bigger file is not a list of globs. */
    static final long RISK_FILE_MAX = 256 * 1024;

    /** Why a file is outside the task, in the order a row says them. */
    enum Reason {
        RISK,
        CONFIG,
        LOCKFILE,
        GENERATED,
        FORMATTING,
        NOT_IN_PLAN;

        /** Its key in the catalogs: {@code ade.outside.reason.<key>}. */
        String key() {
            return switch (this) {
                case RISK -> "risk";
                case CONFIG -> "config";
                case LOCKFILE -> "lockfile";
                case GENERATED -> "generated";
                case FORMATTING -> "formatting";
                case NOT_IN_PLAN -> "notInPlan";
            };
        }
    }

    /**
     * One listed file: its path relative to the folder read, its reasons (never empty), the risk list's group it is in
     * ("" for none), and its diff, which Undo file puts back.
     */
    record Item(String path, List<Reason> reasons, String riskGroup, GitChanges.FileDiff diff) {
        Item {
            reasons = List.copyOf(reasons);
        }

        /** The reasons as a row says them: "Risk list: secrets, not in the plan". */
        String why() {
            String said = "";
            for (Reason r : reasons) {
                String one = r == Reason.RISK
                        ? tr("ade.outside.reason.risk", riskGroup)
                        : tr("ade.outside.reason." + r.key());
                said = said.isEmpty() ? one : tr("ade.outside.reasonJoin", said, one);
            }
            return said;
        }
    }

    /** A {@code [name]} group of the risk list and its globs. */
    record Group(String name, List<Pattern> globs) {
        Group {
            globs = List.copyOf(globs);
        }
    }

    /** The risk list: its groups, and the {@code !} globs that take paths back out of them. */
    record RiskList(List<Group> groups, List<Pattern> excludes) {
        RiskList {
            groups = List.copyOf(groups);
            excludes = List.copyOf(excludes);
        }

        /**
         * The list in {@code lines}: blank lines and {@code #} comments skipped, a glob before the first group ignored
         * (the check refuses such a file; here it only warns).
         */
        static RiskList parse(List<String> lines) {
            List<Group> groups = new ArrayList<>();
            List<Pattern> excludes = new ArrayList<>();
            String name = null;
            List<Pattern> globs = new ArrayList<>();
            for (String raw : lines) {
                String line = raw.strip();
                if (line.isEmpty() || line.startsWith("#")) {
                    continue;
                }
                if (line.startsWith("[") && line.endsWith("]")) {
                    if (name != null) {
                        groups.add(new Group(name, globs));
                    }
                    name = line.substring(1, line.length() - 1).strip();
                    globs = new ArrayList<>();
                } else if (line.startsWith("!")) {
                    excludes.add(glob(line.substring(1).strip()));
                } else if (name != null) {
                    globs.add(glob(line));
                }
            }
            if (name != null) {
                groups.add(new Group(name, globs));
            }
            return new RiskList(groups, excludes);
        }

        /** The first group {@code path} (relative, {@code /}-separated) falls in, or null: none, or taken back out. */
        @Nullable
        String groupOf(String path) {
            for (Pattern out : excludes) {
                if (out.matcher(path).matches()) {
                    return null;
                }
            }
            for (Group g : groups) {
                for (Pattern in : g.globs()) {
                    if (in.matcher(path).matches()) {
                        return g.name();
                    }
                }
            }
            return null;
        }
    }

    private AdeOutsideTask() {}

    /**
     * {@code glob} as a regular expression over {@code /}-separated paths, the way {@code java.nio}'s glob reads it on
     * Linux (so the answer is the {@code Risk review} check's on every OS): {@code **} crosses directories, {@code *}
     * and {@code ?} stay inside one, {@code {a,b}} is either, {@code [..]} a class ({@code [!..]} its negation).
     */
    static Pattern glob(String glob) {
        StringBuilder re = new StringBuilder();
        boolean inGroup = false;
        for (int i = 0; i < glob.length(); i++) {
            char c = glob.charAt(i);
            switch (c) {
                case '*' -> {
                    if (i + 1 < glob.length() && glob.charAt(i + 1) == '*') {
                        re.append(".*");
                        i++;
                    } else {
                        re.append("[^/]*");
                    }
                }
                case '?' -> re.append("[^/]");
                case '{' -> {
                    re.append("(?:");
                    inGroup = true;
                }
                case '}' -> {
                    re.append(inGroup ? ")" : "\\}");
                    inGroup = false;
                }
                case ',' -> re.append(inGroup ? "|" : ",");
                case '[' -> {
                    int end = glob.indexOf(']', i + 1);
                    if (end < 0) {
                        re.append("\\[");
                    } else {
                        String body = glob.substring(i + 1, end);
                        if (body.startsWith("!")) {
                            body = "^" + body.substring(1);
                        }
                        re.append('[').append(body.replace("\\", "\\\\")).append(']');
                        i = end;
                    }
                }
                case '\\' -> {
                    if (i + 1 < glob.length()) {
                        re.append(Pattern.quote(String.valueOf(glob.charAt(++i))));
                    }
                }
                default -> re.append(Pattern.quote(String.valueOf(c)));
            }
        }
        return Pattern.compile(re.toString());
    }

    // --- what each kind of file is ----------------------------------------------------------------------------------

    private static final Set<String> LOCKFILES = Set.of(
            "package-lock.json",
            "npm-shrinkwrap.json",
            "yarn.lock",
            "pnpm-lock.yaml",
            "bun.lock",
            "bun.lockb",
            "deno.lock",
            "Cargo.lock",
            "go.sum",
            "go.work.sum",
            "poetry.lock",
            "Pipfile.lock",
            "uv.lock",
            "pdm.lock",
            "Gemfile.lock",
            "composer.lock",
            "mix.lock",
            "pubspec.lock",
            "Podfile.lock",
            "packages.lock.json",
            "gradle.lockfile",
            "flake.lock",
            "Package.resolved",
            "conan.lock",
            "MODULE.bazel.lock");

    private static final List<String> GENERATED_SUFFIXES = List.of(
            ".min.js",
            ".min.mjs",
            ".min.css",
            ".js.map",
            ".css.map",
            ".pb.go",
            "_pb2.py",
            "_pb2_grpc.py",
            ".pb.cc",
            ".pb.h",
            ".g.dart",
            ".freezed.dart",
            ".designer.cs",
            ".g.cs");

    /** Directories whose files are generated or fetched, wherever they are. */
    private static final Set<String> GENERATED_DIRS = Set.of(
            "node_modules",
            "__generated__",
            "generated",
            "generated-sources",
            "generated-test-sources",
            "__pycache__",
            ".next",
            ".nuxt",
            ".svelte-kit",
            ".gradle",
            ".dart_tool");

    /** Build output directories, only at the top: {@code src/…/build/} is often source. */
    private static final Set<String> OUTPUT_DIRS = Set.of("target", "build", "dist", "out", "coverage");

    private static final Set<String> CONFIG_NAMES = Set.of(
            // build
            "pom.xml",
            "build.gradle",
            "build.gradle.kts",
            "settings.gradle",
            "settings.gradle.kts",
            "gradle.properties",
            "libs.versions.toml",
            "gradlew",
            "gradlew.bat",
            "mvnw",
            "mvnw.cmd",
            "build.xml",
            "Makefile",
            "makefile",
            "GNUmakefile",
            "CMakeLists.txt",
            "meson.build",
            "BUILD",
            "BUILD.bazel",
            "WORKSPACE",
            "WORKSPACE.bazel",
            "MODULE.bazel",
            ".bazelrc",
            "package.json",
            "Cargo.toml",
            "go.mod",
            "go.work",
            "pyproject.toml",
            "setup.py",
            "setup.cfg",
            "tox.ini",
            "noxfile.py",
            "Gemfile",
            "Rakefile",
            "build.sbt",
            "project.clj",
            "deps.edn",
            "mix.exs",
            "Taskfile.yml",
            "justfile",
            "Justfile",
            // containers
            "Dockerfile",
            "Containerfile",
            ".dockerignore",
            "docker-compose.yml",
            "docker-compose.yaml",
            "compose.yml",
            "compose.yaml",
            // CI
            "Jenkinsfile",
            ".gitlab-ci.yml",
            ".travis.yml",
            "azure-pipelines.yml",
            "bitbucket-pipelines.yml",
            "appveyor.yml",
            ".drone.yml",
            // release and deploy
            ".goreleaser.yml",
            ".goreleaser.yaml",
            "release-please-config.json",
            ".release-please-manifest.json",
            ".releaserc",
            ".releaserc.json",
            "Procfile",
            "netlify.toml",
            "vercel.json",
            "CODEOWNERS",
            "renovate.json");

    private static final List<String> CONFIG_DIRS = List.of(
            ".github/workflows/",
            ".github/actions/",
            ".github/dependabot.yml",
            ".circleci/",
            ".buildkite/",
            ".gitlab/ci/",
            ".mvn/",
            "gradle/wrapper/");

    private static final List<String> CONFIG_SUFFIXES =
            List.of(".dockerfile", ".gemspec", ".csproj", ".fsproj", ".vbproj", ".sln");

    private static String nameOf(String path) {
        int slash = path.lastIndexOf('/');
        return slash < 0 ? path : path.substring(slash + 1);
    }

    /** Whether {@code path} is a package manager's lockfile. */
    static boolean lockfile(String path) {
        return LOCKFILES.contains(nameOf(path));
    }

    /** Whether {@code path} is generated: by its name ({@code *.min.js}) or its directory ({@code node_modules/}). */
    static boolean generated(String path) {
        String name = nameOf(path).toLowerCase(Locale.ROOT);
        for (String suffix : GENERATED_SUFFIXES) {
            if (name.endsWith(suffix)) {
                return true;
            }
        }
        if (name.contains(".generated.")) {
            return true;
        }
        String[] parts = path.split("/");
        if (parts.length > 1 && OUTPUT_DIRS.contains(parts[0])) {
            return true;
        }
        for (int i = 0; i < parts.length - 1; i++) {
            if (GENERATED_DIRS.contains(parts[i])) {
                return true;
            }
        }
        return false;
    }

    /** Whether {@code path} is CI, build or release config. */
    static boolean config(String path) {
        String name = nameOf(path);
        if (CONFIG_NAMES.contains(name) || name.startsWith("Dockerfile.") || name.startsWith("docker-compose.")) {
            return true;
        }
        String lower = name.toLowerCase(Locale.ROOT);
        for (String suffix : CONFIG_SUFFIXES) {
            if (lower.endsWith(suffix)) {
                return true;
            }
        }
        for (String dir : CONFIG_DIRS) {
            if (path.startsWith(dir)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Whether {@code file}'s change is formatting only: a modified text file whose every hunk removes and adds the same
     * text once all whitespace is left out (indentation, spaces in a line, line breaks, blank lines, line endings).
     */
    static boolean formattingOnly(GitChanges.FileDiff file) {
        if (file.binary()
                || file.truncated()
                || file.status() != 'M'
                || file.hunks().isEmpty()) {
            return false;
        }
        if (file.added() + file.removed() == 0) {
            return false;
        }
        StringBuilder removed = new StringBuilder();
        StringBuilder added = new StringBuilder();
        for (GitChanges.Line line : file.lines()) {
            switch (line.kind()) {
                case HUNK -> {
                    if (!same(removed, added)) {
                        return false;
                    }
                    removed.setLength(0);
                    added.setLength(0);
                }
                case REMOVED -> stripped(removed, line.text());
                case ADDED -> stripped(added, line.text());
                default -> {}
            }
        }
        return same(removed, added);
    }

    private static boolean same(StringBuilder a, StringBuilder b) {
        return a.toString().contentEquals(b);
    }

    private static void stripped(StringBuilder into, String text) {
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (!Character.isWhitespace(c)) {
                into.append(c);
            }
        }
    }

    /**
     * Whether {@code plan} names {@code path}: its path, its file name, or its name without the extension (a class's
     * name), as a whole word, case left out. {@code plan} is lower case with {@code /} separators ({@link #planKey}).
     */
    static boolean named(String path, String plan) {
        String p = path.toLowerCase(Locale.ROOT);
        String name = nameOf(p);
        if (mentions(plan, p) || mentions(plan, name)) {
            return true;
        }
        int dot = name.lastIndexOf('.');
        String stem = dot > 0 ? name.substring(0, dot) : "";
        return stem.length() >= 3 && mentions(plan, stem);
    }

    /** {@code plan} as {@link #named} reads it. */
    static String planKey(String plan) {
        return plan.replace('\\', '/').toLowerCase(Locale.ROOT);
    }

    private static boolean mentions(String text, String word) {
        if (word.isEmpty()) {
            return false;
        }
        for (int at = text.indexOf(word); at >= 0; at = text.indexOf(word, at + 1)) {
            int end = at + word.length();
            if ((at == 0 || !wordChar(text.charAt(at - 1))) && (end == text.length() || !wordChar(text.charAt(end)))) {
                return true;
            }
        }
        return false;
    }

    private static boolean wordChar(char c) {
        return Character.isLetterOrDigit(c) || c == '_';
    }

    // --- the list ---------------------------------------------------------------------------------------------------

    /**
     * The files of {@code branch} outside the task, in its (path) order: each with its reasons. {@code plan} is the
     * session's plan text ("" for none), {@code risks} the project's risk list (null for none).
     */
    static List<Item> classify(GitChanges.Result branch, String plan, @Nullable RiskList risks) {
        if (!branch.ok()) {
            return List.of();
        }
        String key = planKey(plan);
        boolean planNamesFiles = false;
        if (!key.isBlank()) {
            for (GitChanges.FileDiff f : branch.files()) {
                if (named(f.path(), key)) {
                    planNamesFiles = true;
                    break;
                }
            }
        }
        List<Item> out = new ArrayList<>();
        for (GitChanges.FileDiff f : branch.files()) {
            String path = f.path().replace('\\', '/');
            List<Reason> reasons = new ArrayList<>();
            String group = risks == null ? null : risks.groupOf(path);
            if (group != null) {
                reasons.add(Reason.RISK);
            }
            if (config(path)) {
                reasons.add(Reason.CONFIG);
            }
            if (lockfile(path)) {
                reasons.add(Reason.LOCKFILE);
            } else if (generated(path)) {
                reasons.add(Reason.GENERATED);
            }
            if (formattingOnly(f)) {
                reasons.add(Reason.FORMATTING);
            }
            if (planNamesFiles && !named(path, key)) {
                reasons.add(Reason.NOT_IN_PLAN);
            }
            if (!reasons.isEmpty()) {
                out.add(new Item(path, reasons, group == null ? "" : group, f));
            }
        }
        return out;
    }

    /**
     * Why Undo file cannot put {@code item} back, as its message key; null when it can. A new file would only be
     * emptied, and a binary file, a diff cut short or a hunk at a file's missing last line end cannot be reverted
     * from the reading.
     */
    static @Nullable String undoRefusal(Item item) {
        GitChanges.FileDiff d = item.diff();
        if (d.status() == 'A' || d.status() == 'U') {
            return "ade.outside.undo.newFile";
        }
        if (d.binary()
                || d.truncated()
                || d.hunks().isEmpty()
                || AdeHunks.hunks(d).size() != d.hunks().size()) {
            return "ade.outside.undo.cannot";
        }
        return null;
    }

    /** {@code folder}'s risk list, or null when it has none (or it cannot be read). Off the FX thread. */
    static @Nullable RiskList readRisks(Path folder) {
        Path file = folder.resolve(RISK_FILE);
        try {
            if (!Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS) || Files.size(file) > RISK_FILE_MAX) {
                return null;
            }
            return RiskList.parse(Files.readAllLines(file, StandardCharsets.UTF_8));
        } catch (IOException | RuntimeException e) {
            return null; // it warns only: an unreadable list is no list
        }
    }

    /** {@link #classify} with {@code folder}'s risk list read first. Off the FX thread. */
    static List<Item> read(Path folder, GitChanges.Result branch, String plan) {
        return classify(branch, plan, readRisks(folder));
    }

    /**
     * Every plan {@code model}'s chat has had since it was last cleared, as one text: the task lists the agent sent (each
     * turn's last, {@link TranscriptModel#plans}), the plans that waited for approval (a plan request's text, a turn that ended in plan mode). "" when it has none. FX
     * thread, as the model is: a replay, attached and detached in one go.
     */
    static String planText(TranscriptModel model) {
        StringBuilder text = new StringBuilder();
        TranscriptView collect = event -> {
            switch (event) {
                case TranscriptEvent.Plan p -> {
                    for (var entry : p.entries()) {
                        text.append(entry.content()).append('\n');
                    }
                }
                case TranscriptEvent.PlanWait w -> text.append(w.text()).append('\n');
                case TranscriptEvent.Permission p -> {
                    if (AdePlanApproval.isPlanRequest(p.request())) {
                        text.append(AdePlanApproval.planText(p.request())).append('\n');
                    }
                }
                case TranscriptEvent.Cleared _ -> text.setLength(0);
                default -> {}
            }
        };
        model.attach(collect);
        model.detach(collect);
        for (TranscriptModel.PlanRun run : model.plans()) { // each turn's last task list, not only the newest
            for (var entry : run.entries()) {
                text.append(entry.content()).append('\n');
            }
        }
        return text.toString();
    }
}

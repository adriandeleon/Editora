package com.editora.build;

import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

import org.jspecify.annotations.Nullable;

/**
 * What a build tool's run checks of the project (C4 of docs/design/ade/comparison-plan.md): that it builds, or what a
 * static analyser says of it. A run that says neither ({@code mvn clean}, {@code npm install}, {@code gradle tasks}) has
 * none, and so does one whose exit code would not say it: told never to fail, to only show what it would do, or to
 * skip the analyser. A test run is told apart first, by {@code com.editora.test.TestRunRecognizer}. Pure.
 */
public enum BuildTaskKind {
    /** It compiles or packages the project. */
    BUILD,
    /** It runs a static analyser, a linter or a style check. */
    ANALYSIS;

    /** A word of a task's name that says an analyser runs: {@code spotbugs:check}, {@code checkstyleMain}, {@code lint:js}. */
    private static final Pattern ANALYSER = Pattern.compile(
            "(?i)(.*[:/_-])?(spotbugs|findbugs|checkstyle|pmd|cpd|errorprone|sonar|spotless(?!.*apply)|detekt|ktlint(?!.*format)"
                    + "|eslint|lint|tslint|stylelint|biome|oxlint|typecheck|type-check|tsc|clippy|vet|staticcheck"
                    + "|golangci-lint|scalafix|scalafmtcheck|clj-kondo|kibit|eastwood|mypy|pyright|ruff|flake8|pylint"
                    + "|japicmp|animal-sniffer|dependency-check|enforcer)([A-Z0-9:._-].*)?");

    private static final Pattern MAVEN_BUILD =
            Pattern.compile("compile|test-compile|process-classes|prepare-package|package|install|deploy");
    private static final Pattern GRADLE_BUILD = Pattern.compile("(.*:)?(build|assemble\\w*|(\\w+C|c)lasses|compile\\w+"
            + "|jar|\\w+Jar|war|bootWar|installDist|distZip|distTar|buildNeeded|buildDependents)");
    private static final Pattern SCRIPT_BUILD = Pattern.compile("(build|compile|bundle|dist|package)([:_-].*)?");
    private static final Pattern PLAIN_BUILD = Pattern.compile(
            "build|check|compile|package|assembly|uberjar|jar|.*[./](compile|assembly|jar)|[Tt]est[:/]compile");

    /** Arguments after which the exit code says nothing: never fail, only show, print and leave. */
    private static final Set<String> NO_VERDICT =
            Set.of("-fn", "--fail-never", "--dry-run", "--help", "--version", "--if-present");

    private static final Pattern SKIPPED_ANALYSER = Pattern.compile(
            "-D[\\w.-]*(\\.skip|\\.failOnError=false|\\.failOnViolation=false|\\.failsOnError=false).*");

    /** Whether {@code tool}'s exit code after {@code args} would say nothing of the project, whatever they run. */
    public static boolean noVerdict(BuildTool tool, List<String> args) {
        return args.stream()
                .anyMatch(a -> NO_VERDICT.contains(a)
                        || (tool == BuildTool.GRADLE && a.equals("-m"))
                        || SKIPPED_ANALYSER.matcher(a).matches());
    }

    /** What {@code tool}'s run of {@code args} checks; null for neither. Ask first whether it is a test run. */
    public static @Nullable BuildTaskKind of(BuildTool tool, List<String> args) {
        if (noVerdict(tool, args)) {
            return null;
        }
        List<String> tasks = args.stream().filter(a -> !a.startsWith("-")).toList();
        if (tasks.stream().anyMatch(t -> ANALYSER.matcher(t).matches())) {
            return ANALYSIS;
        }
        Pattern build = switch (tool) {
            case MAVEN -> MAVEN_BUILD;
            case GRADLE -> GRADLE_BUILD;
            case NPM -> SCRIPT_BUILD;
            case CARGO, GO, SBT, MILL, SCALA_CLI, CLOJURE, LEIN, BABASHKA -> PLAIN_BUILD;
        };
        return tasks.stream().anyMatch(t -> build.matcher(t).matches()) ? BUILD : null;
    }

    /**
     * What the command line {@code label} an agent reported checks ({@code mvn -q package}, {@code npx eslint src}):
     * its tool unknown, so only what its words say; null for neither.
     */
    public static @Nullable BuildTaskKind ofCommand(String label) {
        List<String> words = List.of(label.strip().split("\\s+"));
        for (String w : words) {
            if (ANALYSER.matcher(w).matches()) {
                return ANALYSIS;
            }
        }
        for (String w : words.subList(1, words.size())) {
            if (MAVEN_BUILD.matcher(w).matches()
                    || GRADLE_BUILD.matcher(w).matches()
                    || SCRIPT_BUILD.matcher(w).matches()) {
                return BUILD;
            }
        }
        return words.getFirst().equals("javac") ? BUILD : null;
    }

    /** The task {@code tool} builds a project with when none is named: main and test code where it can, no tests run. */
    public static List<String> defaultBuild(BuildTool tool) {
        return switch (tool) {
            case MAVEN -> List.of("test-compile");
            case GRADLE -> List.of("assemble");
            case NPM -> List.of("run", "build");
            case CARGO -> List.of("build");
            case GO -> List.of("build", "./...");
            case SBT -> List.of("compile");
            case MILL -> List.of("__.compile");
            case SCALA_CLI -> List.of("compile", ".");
            case LEIN -> List.of("compile");
            case CLOJURE -> List.of("-T:build", "jar");
            case BABASHKA -> List.of("run", "build");
        };
    }

    /** The arguments that run {@code tasks} as typed: npm's scripts need its {@code run}. */
    public static List<String> args(BuildTool tool, String tasks) {
        List<String> words = List.of(tasks.strip().split("\\s+"));
        boolean script = tool == BuildTool.NPM || tool == BuildTool.BABASHKA;
        if (script && !words.getFirst().equals("run") && !words.getFirst().startsWith("-")) {
            List<String> out = new java.util.ArrayList<>(List.of("run"));
            out.addAll(words);
            return List.copyOf(out);
        }
        return words;
    }
}

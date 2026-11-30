/// Generates the config-history fixtures: for each release, the config folder that release wrote with the user's
/// choices changed, made by that release's own code. ConfigHistoryMigrationTest loads each with today's code and
/// checks every choice survives; ConfigHistoryFixtureGuardTest fails when the last release has no fixture.
///
/// A JDK 25 compact source file — run it from the repository root, with JDK 25 (Maven runs on it):
///   nice java scripts/ConfigHistoryFixtures.java 0.29.0            # one release (after it is tagged)
///   nice java scripts/ConfigHistoryFixtures.java 0.20.0 0.21.0 ... # several
///
/// For each version it checks the tag v<version> out into a throwaway worktree, compiles it
/// (`./mvnw -q -DskipTests -Djacoco.skip=true -Ddocs.render=skip compile`), runs
/// scripts/confighistory/WriteFixture.java against that build's classes, and copies the result to
/// src/test/resources/com/editora/config/history/<version>/ (config/ plus choices.json), replacing what was there.
/// The worktree is removed afterwards, also when a step fails. About a minute per release.

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;

/** Files a release leaves in its config folder that are not the user's: never part of a fixture. */
static final Set<String> NOT_USER_FILES = Set.of("stores.lock", "instance.lock");

static final Path FIXTURES = Path.of("src/test/resources/com/editora/config/history");

void main(String[] args) throws Exception {
    if (args.length == 0) {
        IO.println("usage: java scripts/ConfigHistoryFixtures.java <version> [<version>...]   (e.g. 0.29.0)");
        System.exit(2);
    }
    Path repo = Path.of("").toAbsolutePath();
    Path writer = repo.resolve("scripts/confighistory/WriteFixture.java");
    if (!Files.isRegularFile(writer) || !Files.isRegularFile(repo.resolve("pom.xml"))) {
        IO.println("Run from the repository root (no " + writer + ")");
        System.exit(2);
    }
    List<String> failed = new ArrayList<>();
    for (String arg : args) {
        String version = arg.startsWith("v") ? arg.substring(1) : arg;
        try {
            generate(repo, writer, version);
            IO.println("ok      " + version + " -> " + FIXTURES.resolve(version));
        } catch (Exception e) {
            failed.add(version);
            IO.println("FAILED  " + version + ": " + e.getMessage());
        }
    }
    if (!failed.isEmpty()) {
        IO.println("Not generated: " + failed + ". Hand-write those from the schema at the tag (see the README).");
        System.exit(1);
    }
}

void generate(Path repo, Path writer, String version) throws Exception {
    Path scratch = Files.createTempDirectory("editora-config-history-" + version + "-");
    Path checkout = scratch.resolve("src");
    try {
        run(repo, "git", "worktree", "add", "--detach", checkout.toString(), "v" + version);
        String mvnw = checkout.resolve(isWindows() ? "mvnw.cmd" : "mvnw").toString();
        run(checkout, mvnw, "-q", "-DskipTests", "-Djacoco.skip=true", "-Ddocs.render=skip", "compile");
        Path cpFile = scratch.resolve("classpath.txt");
        run(checkout, mvnw, "-q", "dependency:build-classpath", "-Dmdep.outputFile=" + cpFile);
        String classpath = checkout.resolve("target/classes") + File.pathSeparator + Files.readString(cpFile).strip();
        Path out = scratch.resolve("out");
        Path home = Files.createDirectories(scratch.resolve("home")); // nothing of the user's is read or written
        String java = ProcessHandle.current().info().command().orElse("java");
        run(
                checkout,
                java,
                "-Duser.home=" + home,
                "--enable-native-access=ALL-UNNAMED",
                "-cp",
                classpath,
                writer.toString(),
                out.toString(),
                version);
        Path target = repo.resolve(FIXTURES).resolve(version);
        deleteTree(target);
        copyTree(out.resolve("config"), target.resolve("config"));
        Files.copy(out.resolve("choices.json"), target.resolve("choices.json"));
    } finally {
        if (Files.exists(checkout)) {
            run(repo, "git", "worktree", "remove", "--force", checkout.toString());
        }
        deleteTree(scratch);
    }
}

void run(Path cwd, String... command) throws IOException, InterruptedException {
    Process p = new ProcessBuilder(command).directory(cwd.toFile()).inheritIO().start();
    int code = p.waitFor();
    if (code != 0) {
        throw new IOException(String.join(" ", command) + " exited " + code);
    }
}

void copyTree(Path from, Path to) throws IOException {
    try (Stream<Path> files = Files.walk(from)) {
        for (Path f : files.sorted().toList()) {
            Path dest = to.resolve(from.relativize(f).toString());
            if (Files.isDirectory(f)) {
                Files.createDirectories(dest);
            } else if (!NOT_USER_FILES.contains(f.getFileName().toString())) {
                Files.copy(f, dest, StandardCopyOption.REPLACE_EXISTING);
            }
        }
    }
}

void deleteTree(Path dir) throws IOException {
    if (!Files.exists(dir)) {
        return;
    }
    try (Stream<Path> files = Files.walk(dir)) {
        for (Path f : files.sorted(Comparator.reverseOrder()).toList()) {
            Files.delete(f);
        }
    }
}

boolean isWindows() {
    return System.getProperty("os.name", "").toLowerCase().startsWith("windows");
}

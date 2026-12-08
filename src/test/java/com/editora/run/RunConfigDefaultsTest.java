package com.editora.run;

import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;

import com.editora.config.RunConfiguration;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RunConfigDefaultsTest {

    @Test
    void namesAConfigurationAfterItsClass() {
        assertEquals("App", RunConfigDefaults.nameFor("com.example.App", "New"));
        assertEquals("App", RunConfigDefaults.nameFor("App", "New"), "a default-package class");
    }

    @Test
    void fallsBackWhenThereIsNothingToNameItAfter() {
        assertEquals("New", RunConfigDefaults.nameFor(null, "New"));
        assertEquals("New", RunConfigDefaults.nameFor("", "New"));
        assertEquals("New", RunConfigDefaults.nameFor("   ", "New"));
        assertEquals("New", RunConfigDefaults.nameFor("com.example.", "New"), "a trailing dot names nothing");
    }

    @Test
    void leavesAnUncontestedNameAlone() {
        assertEquals("App", RunConfigDefaults.uniqueName("App", List.of("Server", "Client")));
        assertEquals("App", RunConfigDefaults.uniqueName("App", List.of()));
        assertEquals("App", RunConfigDefaults.uniqueName("App", null));
    }

    /**
     * The collision that matters: each configuration registers a {@code run.config.<slug>} command keyed on
     * its name, so a duplicate name silently overwrites the other's command.
     */
    @Test
    void disambiguatesACollidingName() {
        assertEquals("App (2)", RunConfigDefaults.uniqueName("App", List.of("App")));
        assertEquals("App (3)", RunConfigDefaults.uniqueName("App", List.of("App", "App (2)")));
    }

    /** The slug is case-insensitive, so the uniqueness check has to be too, or the ids still collide. */
    @Test
    void comparesCaseInsensitivelyBecauseTheSlugDoes() {
        assertEquals("App (2)", RunConfigDefaults.uniqueName("App", List.of("app")));
        assertEquals("app (2)", RunConfigDefaults.uniqueName("app", List.of("APP")));
    }

    @Test
    void ignoresSurroundingWhitespaceOnBothSides() {
        assertEquals("App (2)", RunConfigDefaults.uniqueName("  App  ", List.of(" App ")));
    }

    /**
     * With a Java file open, Add produces something you can actually run — the shape #795 was about.
     */
    @Test
    void addProducesARunnableConfigurationWhenThereIsSomethingToSuggest() {
        var c = RunConfigDefaults.newConfiguration("com.example.App", List.of(), "New Configuration");
        assertEquals("App", c.name(), "named after the class, not \"New Configuration\"");
        assertEquals("com.example.App", c.mainClass());
        assertEquals("java", c.type());
        assertFalse(c.missingMainClass(), "runnable straight away");
    }

    /** Nothing to suggest: blank as before, so Add still works with no Java file in front. */
    @Test
    void addStillProducesABlankConfigurationWithNothingToSuggest() {
        var c = RunConfigDefaults.newConfiguration(null, List.of(), "New Configuration");
        assertEquals("New Configuration", c.name());
        assertEquals("", c.mainClass());
        assertTrue(c.missingMainClass(), "and the #795 guard still reports it clearly");
    }

    /** Adding twice from the same file is the case that would otherwise collide two command ids into one. */
    @Test
    void addingTwiceFromTheSameFileDoesNotCollide() {
        var first = RunConfigDefaults.newConfiguration("com.example.App", List.of(), "New Configuration");
        var second = RunConfigDefaults.newConfiguration("com.example.App", List.of(first.name()), "New Configuration");
        assertEquals("App", first.name());
        assertEquals("App (2)", second.name());
        assertNotEquals(
                RunConfiguration.commandIdFor(first.name()),
                RunConfiguration.commandIdFor(second.name()),
                "distinct command ids, so neither overwrites the other in the palette");
    }

    @Test
    void toleratesNullsInTheExistingNames() {
        assertEquals("App", RunConfigDefaults.uniqueName("App", Arrays.asList("Server", null)));
    }

    @Test
    void aScriptProposesAScriptConfigurationRelativeToTheProject() {
        Path root = Path.of("/work/site").toAbsolutePath();
        RunConfiguration c = RunConfigDefaults.forScript("shell", root.resolve("scripts/deploy.sh"), root);
        assertEquals("deploy.sh", c.name());
        assertEquals("shell", c.type());
        assertEquals(Path.of("scripts", "deploy.sh").toString(), c.target());
        Path outside = Path.of("/elsewhere/tool.py").toAbsolutePath();
        assertEquals(
                outside.toString(),
                RunConfigDefaults.forScript("python", outside, root).target());
        Assertions.assertNull(RunConfigDefaults.forScript("java", outside, root));
        assertEquals(
                "kotlin",
                RunConfigDefaults.forScript("kotlin", root.resolve("App.kt"), root)
                        .type());
        assertEquals(
                "report.main.kts",
                RunConfigDefaults.forScript("kotlin", root.resolve("tools/report.main.kts"), root)
                        .name());
        Assertions.assertNull(
                RunConfigDefaults.forScript("kotlin", root.resolve("build.gradle.kts"), root),
                "Gradle runs its build script");
        assertEquals(
                "deploy.sh (2)",
                RunConfigDefaults.uniquelyNamed(c, List.of("deploy.sh")).name());
    }

    @Test
    void aSavedScriptConfigurationRunsWhereItsGutterRunWould() {
        // C8: the folder ▶ runs the script in is written into the configuration's Working directory.
        Path root = Path.of("/work/site").toAbsolutePath();
        assertEquals(
                Path.of("scripts").toString(),
                RunConfigDefaults.forScript("python", root.resolve("scripts/report.py"), root)
                        .workingDir());
        assertEquals(
                "",
                RunConfigDefaults.forScript("python", root.resolve("main.py"), root)
                        .workingDir(),
                "root = blank");
        Path outside = Path.of("/elsewhere/tool.py").toAbsolutePath();
        assertEquals(
                outside.getParent().toString(),
                RunConfigDefaults.forScript("python", outside, root).workingDir());
    }

    @Test
    void aPickedJavaFileLaunchesItsMainClass() {
        String app = """
                package test;

                /** Hello world! */
                public class App {
                    public static void main(String[] args) {}
                }
                """;
        assertEquals("test.App", RunConfigDefaults.mainClassForSource(app, "App.java"));
        assertEquals("App", RunConfigDefaults.mainClassForSource("class App {}", "App.java"), "default package");
    }

    @Test
    void aFileWithoutAStaticMainStillNamesItsClass() {
        // A Java 25 instance main, or a signature the scanner does not see: the file's class is the one to run.
        String instanceMain = "package com.example.tools;\n\nclass Report {\n    void main() {}\n}\n";
        assertEquals("com.example.tools.Report", RunConfigDefaults.mainClassForSource(instanceMain, "Report.java"));
        assertEquals("Empty", RunConfigDefaults.mainClassForSource("", "Empty.java"), "an unreadable file");
    }

    @Test
    void theMainOfTheClassNamedAfterTheFileWins() {
        String two = """
                package p;
                class Helper { public static void main(String[] a) {} }
                public class Tool { public static void main(String[] a) {} }
                """;
        assertEquals("p.Tool", RunConfigDefaults.mainClassForSource(two, "Tool.java"));
        String other = "package p;\nclass Launcher {\n    public static void main(String[] a) {}\n}\n";
        assertEquals("p.Launcher", RunConfigDefaults.mainClassForSource(other, "Tool.java"));
    }

    @Test
    void onlyAJavaFileHasAMainClass() {
        assertEquals(null, RunConfigDefaults.mainClassForSource("print('hi')", "tool.py"));
        assertEquals(null, RunConfigDefaults.mainClassForSource("", ".java"));
        assertEquals(null, RunConfigDefaults.mainClassForSource("", null));
    }

    @Test
    void aPlaceholderNameFollowsThePickedClass() {
        List<String> others = List.of("Server");
        assertEquals("App", RunConfigDefaults.renamedForMainClass("New", "", "test.App", "New", others));
        assertEquals("App", RunConfigDefaults.renamedForMainClass("New (2)", "", "test.App", "New", others));
        assertEquals("App", RunConfigDefaults.renamedForMainClass("", "", "test.App", "New", others));
        assertEquals("App", RunConfigDefaults.renamedForMainClass("Old", "p.Old", "test.App", "New", others));
        assertEquals("App (2)", RunConfigDefaults.renamedForMainClass("New", "", "test.App", "New", List.of("App")));
    }

    @Test
    void aNameTheUserTypedIsKept() {
        assertEquals("Demo", RunConfigDefaults.renamedForMainClass("Demo", "p.Old", "test.App", "New", List.of()));
        assertEquals("Demo", RunConfigDefaults.renamedForMainClass("Demo", "", "test.App", "New", List.of()));
    }

    @Test
    void aFileSaysWhichTypeLaunchesIt() {
        assertEquals("java", RunConfigDefaults.typeFor("App.java", "java"));
        assertEquals("python", RunConfigDefaults.typeFor("tool.py", "python"));
        assertEquals("shell", RunConfigDefaults.typeFor("deploy", "shell"), "a shebang script with no extension");
        assertEquals("node", RunConfigDefaults.typeFor("server.ts", "typescript"));
        assertEquals("groovy", RunConfigDefaults.typeFor("job.groovy", "groovy"));
        assertEquals("kotlin", RunConfigDefaults.typeFor("App.kt", "kotlin"));
        assertEquals("make", RunConfigDefaults.typeFor("Makefile", "makefile"));
        assertEquals("make", RunConfigDefaults.typeFor("rules.mk", "makefile"));
        assertEquals("npm", RunConfigDefaults.typeFor("package.json", "json"));
        assertEquals("python", RunConfigDefaults.typeFor(null, "python"), "a script not saved yet");
        assertEquals("c", RunConfigDefaults.typeFor("tally.c", "c"));
        assertEquals("cpp", RunConfigDefaults.typeFor("tally.cc", "cpp"));
        assertEquals("go", RunConfigDefaults.typeFor("main.go", "go"));
        assertEquals("rust", RunConfigDefaults.typeFor("main.rs", "rust"));
    }

    /** A C, C++, Go or Rust source file is proposed like a script, and runs where Debug File runs its program. */
    @Test
    void aSourceFileProposesAConfigurationThatBuildsIt() {
        Path root = Path.of("/work/site").toAbsolutePath();
        RunConfiguration c = RunConfigDefaults.forScript("c", root.resolve("samples/debug/c/tally.c"), root);
        assertEquals("tally.c", c.name());
        assertEquals("c", c.type());
        assertEquals(Path.of("samples", "debug", "c", "tally.c").toString(), c.target());
        assertEquals("", c.workingDir(), "blank: the folder Debug File runs the program in");
        for (String type : new String[] {"cpp", "go", "rust"}) {
            RunConfiguration other = RunConfigDefaults.forScript(type, root.resolve("src/main.x"), root);
            assertEquals(type, other.type());
            assertEquals(Path.of("src", "main.x").toString(), other.target());
            assertEquals("", other.workingDir(), type);
        }
        Path outside = Path.of("/elsewhere/hello.go").toAbsolutePath();
        RunConfiguration loose = RunConfigDefaults.forScript("go", outside, root);
        assertEquals(outside.toString(), loose.target());
        assertEquals("", loose.workingDir());
        assertEquals("", RunConfigDefaults.blankOfType("rust", null, root).workingDir());
    }

    @Test
    void aFileNoTypeLaunchesSaysNothing() {
        assertEquals(null, RunConfigDefaults.typeFor("Program.cs", "csharp"));
        assertEquals(null, RunConfigDefaults.typeFor("notes.md", "markdown"));
        assertEquals(null, RunConfigDefaults.typeFor("tsconfig.json", "json"), "only package.json is npm's");
        assertEquals(null, RunConfigDefaults.typeFor("build.gradle.kts", "kotlin"), "Gradle runs its build script");
        assertEquals(null, RunConfigDefaults.typeFor("untitled", null));
    }

    @Test
    void aBlankMakeOrNpmConfigurationRunsInItsFilesFolder() {
        Path root = Path.of("/work/site").toAbsolutePath();
        RunConfiguration make = RunConfigDefaults.blankOfType("make", root.resolve("native/Makefile"), root);
        assertEquals("make", make.type());
        assertEquals("", make.target(), "the default goal until one is typed");
        assertEquals("native", make.workingDir());
        assertEquals(
                Path.of("web", "app").toString(),
                RunConfigDefaults.blankOfType("npm", root.resolve("web/app/package.json"), root)
                        .workingDir());
        assertEquals(
                "",
                RunConfigDefaults.blankOfType("make", root.resolve("Makefile"), root)
                        .workingDir(),
                "blank means the project root");
        Path outside = Path.of("/elsewhere/Makefile").toAbsolutePath();
        assertEquals(
                outside.getParent().toString(),
                RunConfigDefaults.blankOfType("make", outside, root).workingDir());
        assertEquals("", RunConfigDefaults.blankOfType("make", null, root).workingDir());
        RunConfiguration python = RunConfigDefaults.blankOfType("python", root.resolve("tools/x.py"), root);
        assertEquals("python", python.type());
        assertEquals("", python.workingDir(), "a script's folder is its own default");
    }

    @Test
    void aSpringBootAppConfigurationIsNamedAfterItsApplicationClass() {
        RunConfiguration app = RunConfigDefaults.springBootApp("shop.ShopApplication", List.of());
        assertEquals("ShopApplication", app.name());
        assertEquals("spring-boot", app.type());
        assertEquals("shop.ShopApplication", app.mainClass());
        assertEquals("", app.target(), "no profile: the default one");
        assertTrue(app.liveData());
        assertEquals(
                "ShopApplication (2)",
                RunConfigDefaults.springBootApp("shop.ShopApplication", List.of("ShopApplication"))
                        .name());
    }
}

package com.editora.ui;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.time.Duration;
import java.util.concurrent.TimeUnit;

import javafx.scene.control.Label;

import com.editora.command.CommandRegistry;
import com.editora.config.Settings;
import com.editora.editor.EditorBuffer;
import com.editora.i18n.Messages;
import com.editora.process.ProcessRunner;
import com.editora.run.PythonInterpreters;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/**
 * Format Document on a Python file in a real window, language server off (adl's decision 4): the project's
 * environment's Ruff formats the buffer, as one undoable edit. Before, it said "No formatter available".
 */
@Tag("fx")
class PythonFormatDocumentFxTest {

    @TempDir
    Path work;

    private static void executable(Path file, String body) throws Exception {
        Files.createDirectories(file.getParent());
        Files.writeString(file, body);
        Files.setPosixFilePermissions(file, PosixFilePermissions.fromString("rwxr-xr-x"));
    }

    /**
     * Opens {@code file} and waits for its document. The tab is an empty read-only shell until the read lands, and
     * Format Document on it says "This file is read-only": run before that, a test's format was refused, and the
     * later "Opened …" was all the status bar showed.
     */
    private static void openLoaded(MainController c, Path file) throws Exception {
        FxTestSupport.runOnFx(() -> c.openAndNavigate(file, 1));
        FxTestSupport.awaitFxCondition(
                () -> {
                    EditorBuffer b = c.activeBuffer();
                    return b != null && file.equals(b.getPath()) && !b.isLoading();
                },
                "the load of " + file.getFileName(),
                Duration.ofSeconds(15));
        FxTestSupport.drainFx(); // the open's own follow-up (the caret on line 1) has run too
    }

    private static String waitForText(MainController c, String expected) throws Exception {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(15);
        String now = FxTestSupport.callOnFx(() -> c.activeBuffer().getArea().getText());
        while (!expected.equals(now) && System.nanoTime() < deadline) {
            FxTestSupport.drainFx();
            now = FxTestSupport.callOnFx(() -> c.activeBuffer().getArea().getText());
        }
        return now;
    }

    @Test
    void formatDocumentRunsTheProjectsRuff() throws Exception {
        assumeTrue(!PythonInterpreters.isWindows(), "POSIX stand-in tools");
        assumeTrue(System.getenv("VIRTUAL_ENV") == null && System.getenv("CONDA_PREFIX") == null);
        FxTestSupport.bootToolkit();
        Path project = Files.createDirectories(work.resolve("proj"));
        Files.writeString(project.resolve("pyproject.toml"), "[project]\nname = \"p\"\n");
        Files.writeString(Files.createDirectories(project.resolve(".venv")).resolve("pyvenv.cfg"), "home = /usr\n");
        executable(project.resolve(".venv/bin/python"), "#!/bin/sh\necho Python 3.99.1\n");
        executable(project.resolve(".venv/bin/ruff"), "#!/bin/sh\n[ \"$1\" = format ] || exit 9\nsed 's/x=1/x = 1/'\n");
        Path app = Files.writeString(project.resolve("app.py"), "x=1\nprint(x)\n");

        try (FxWindowFixture fx = FxWindowFixture.create(Files.createDirectories(work.resolve("cfg")), shared -> {})) {
            MainController c = fx.controller;
            // The formatter lives in the folder's own .venv, which runs only in a trusted folder. Its
            // real path: on the FX thread a path's symlinks are not resolved, and macOS's temp folder is one.
            Path trusted = project.toRealPath();
            FxTestSupport.runOnFx(() -> c.config.getTrustStore().trust(trusted));
            openLoaded(c, app);
            CommandRegistry registry = FxTestSupport.field(c, "registry");
            FxTestSupport.runOnFx(() -> registry.run("lsp.formatDocument"));

            assertEquals("x = 1\nprint(x)\n", waitForText(c, "x = 1\nprint(x)\n"));
            FxTestSupport.runOnFx(() -> c.activeBuffer().getArea().undo());
            assertEquals(
                    "x=1\nprint(x)\n",
                    FxTestSupport.callOnFx(() -> c.activeBuffer().getArea().getText()),
                    "one undo step takes it back");
        }
    }

    private static Path project(Path work, String name, String tool, String script) throws Exception {
        Path project = Files.createDirectories(work.resolve(name));
        Files.writeString(project.resolve("pyproject.toml"), "[project]\nname = \"p\"\n");
        Files.writeString(Files.createDirectories(project.resolve(".venv")).resolve("pyvenv.cfg"), "home = /usr\n");
        executable(project.resolve(".venv/bin/python"), "#!/bin/sh\necho Python 3.99.1\n");
        executable(project.resolve(".venv/bin/" + tool), script);
        return project;
    }

    private static String echo(MainController c) throws Exception {
        Label echo = FxTestSupport.field(c.statusBar(), "echo");
        return FxTestSupport.callOnFx(echo::getText);
    }

    private static String waitForEcho(MainController c, String part) throws Exception {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(15);
        String now = echo(c);
        while ((now == null || !now.contains(part)) && System.nanoTime() < deadline) {
            FxTestSupport.drainFx();
            now = echo(c);
        }
        return now;
    }

    /**
     * Python review 2, D102: Black prints nothing (exit 0) for a file its force-exclude skips. That emptied the buffer
     * and said "Formatted with black"; now the text stays and the status says why.
     */
    @Test
    void aFormatterThatPrintsNothingLeavesTheTextAlone() throws Exception {
        assumeTrue(!PythonInterpreters.isWindows(), "POSIX stand-in tools");
        assumeTrue(System.getenv("VIRTUAL_ENV") == null && System.getenv("CONDA_PREFIX") == null);
        FxTestSupport.bootToolkit();
        Path project = project(work, "excluded", "black", "#!/bin/sh\ncat >/dev/null\nexit 0\n");
        Path app = Files.writeString(project.resolve("migration_0001.py"), "x = 1\nprint(x)\n");
        try (FxWindowFixture fx = FxWindowFixture.create(Files.createDirectories(work.resolve("cfg")), shared -> {})) {
            MainController c = fx.controller;
            // The formatter lives in the folder's own .venv, which runs only in a trusted folder. Its
            // real path: on the FX thread a path's symlinks are not resolved, and macOS's temp folder is one.
            Path trusted = project.toRealPath();
            FxTestSupport.runOnFx(() -> c.config.getTrustStore().trust(trusted));
            openLoaded(c, app);
            CommandRegistry registry = FxTestSupport.field(c, "registry");
            FxTestSupport.runOnFx(() -> registry.run("lsp.formatDocument"));

            assertTrue(waitForEcho(c, "printed nothing").contains("printed nothing"), echo(c));
            assertEquals(
                    "x = 1\nprint(x)\n",
                    FxTestSupport.callOnFx(() -> c.activeBuffer().getArea().getText()));
        }
    }

    /**
     * Python review 2, A103: a Ruff set to {@code line-ending = "cr-lf"} prints CRLF. Its lone {@code \r} used to
     * become an extra blank line at the end of the change, on every run.
     */
    @Test
    void aCrlfFormatterAddsNoBlankLine() throws Exception {
        assumeTrue(!PythonInterpreters.isWindows(), "POSIX stand-in tools");
        assumeTrue(System.getenv("VIRTUAL_ENV") == null && System.getenv("CONDA_PREFIX") == null);
        FxTestSupport.bootToolkit();
        Path project = project(work, "crlf", "ruff", "#!/bin/sh\nsed 's/x=1/x = 1/; s/$/\\r/'\n");
        Path app = Files.writeString(project.resolve("app.py"), "x=1\nprint(x)\n");
        try (FxWindowFixture fx = FxWindowFixture.create(Files.createDirectories(work.resolve("cfg")), shared -> {})) {
            MainController c = fx.controller;
            // The formatter lives in the folder's own .venv, which runs only in a trusted folder. Its
            // real path: on the FX thread a path's symlinks are not resolved, and macOS's temp folder is one.
            Path trusted = project.toRealPath();
            FxTestSupport.runOnFx(() -> c.config.getTrustStore().trust(trusted));
            openLoaded(c, app);
            CommandRegistry registry = FxTestSupport.field(c, "registry");
            FxTestSupport.runOnFx(() -> registry.run("lsp.formatDocument"));

            assertEquals("x = 1\nprint(x)\n", waitForText(c, "x = 1\nprint(x)\n"));
            FxTestSupport.runOnFx(() -> registry.run("lsp.formatDocument"));
            assertTrue(waitForEcho(c, "Already formatted").contains("Already formatted"), echo(c));
        }
    }

    /**
     * Python review 2, A111: with format on save on, an explicit save runs the project's Ruff and saves again; with
     * it off (the default) the file is saved as typed.
     */
    @Test
    void formatOnSaveRunsAfterAnExplicitSaveWhenTurnedOn() throws Exception {
        assumeTrue(!PythonInterpreters.isWindows(), "POSIX stand-in tools");
        assumeTrue(System.getenv("VIRTUAL_ENV") == null && System.getenv("CONDA_PREFIX") == null);
        FxTestSupport.bootToolkit();
        Path project = project(work, "onsave", "ruff", "#!/bin/sh\nsed 's/=/ = /'\n");
        Path app = Files.writeString(project.resolve("app.py"), "print(1)\n");
        Settings[] settings = new Settings[1];
        try (FxWindowFixture fx = FxWindowFixture.create(
                Files.createDirectories(work.resolve("cfg")), shared -> settings[0] = shared.getSettings())) {
            MainController c = fx.controller;
            // The formatter lives in the folder's own .venv, which runs only in a trusted folder. Its
            // real path: on the FX thread a path's symlinks are not resolved, and macOS's temp folder is one.
            Path trusted = project.toRealPath();
            FxTestSupport.runOnFx(() -> c.config.getTrustStore().trust(trusted));
            openLoaded(c, app);
            CommandRegistry registry = FxTestSupport.field(c, "registry");

            FxTestSupport.runOnFx(() -> c.activeBuffer().getArea().insertText(0, "a=1\n"));
            FxTestSupport.runOnFx(() -> registry.run("file.save"));
            // The save's last FX step marks the buffer clean and asks for the format on save there (it is off).
            PulseChecks.untilOnFx(() -> !c.activeBuffer().isDirty(), "the save", Duration.ofSeconds(15));
            FxTestSupport.drainFx();
            assertFalse(FxTestSupport.callOnFx(() -> c.activeBuffer().isDirty()), "no format edit came after it");
            assertEquals("a=1\nprint(1)\n", Files.readString(app), "off by default: saved as typed");

            FxTestSupport.runOnFx(() -> settings[0].setPythonFormatOnSave(true));
            FxTestSupport.runOnFx(() -> c.activeBuffer().getArea().insertText(0, "b=2\n"));
            FxTestSupport.runOnFx(() -> registry.run("file.save"));
            // The second save writes the file off the FX thread and marks the buffer clean in a later FX step, so
            // the formatted text on disk alone does not mean the save has finished: wait for both.
            PulseChecks.until(
                    () -> Files.readString(app).equals("b = 2\na = 1\nprint(1)\n")
                            && !FxTestSupport.callOnFx(() -> c.activeBuffer().isDirty()),
                    "the formatted text saved and the buffer clean");
            assertEquals("b = 2\na = 1\nprint(1)\n", Files.readString(app), "formatted, then saved again");
            assertFalse(FxTestSupport.callOnFx(() -> c.activeBuffer().isDirty()));
        }
    }

    /**
     * Regression: an untrusted folder's own Ruff is the folder's code: Format Document does not
     * run it, and says it waits for trust rather than "install a formatter".
     */
    @Test
    void anUntrustedFoldersOwnFormatterIsNotRunAndSaysWhy() throws Exception {
        assumeTrue(!PythonInterpreters.isWindows(), "POSIX stand-in tools");
        assumeTrue(
                System.getenv("VIRTUAL_ENV") == null && System.getenv("CONDA_PREFIX") == null,
                "an activated environment would win, by design");
        assumeTrue(
                ProcessRunner.onAugmentedPath("ruff").isEmpty()
                        && ProcessRunner.onAugmentedPath("black").isEmpty(),
                "a formatter on PATH would be the user's own, and used");
        FxTestSupport.bootToolkit();
        Path marker = work.resolve("ran.txt");
        Path project = project(work, "cloned", "ruff", "#!/bin/sh\necho ran >> '" + marker + "'\ncat\n");
        Path app = Files.writeString(project.resolve("app.py"), "x=1\n");
        try (FxWindowFixture fx = FxWindowFixture.create(Files.createDirectories(work.resolve("cfg")), shared -> {})) {
            MainController c = fx.controller;
            openLoaded(c, app);
            CommandRegistry registry = FxTestSupport.field(c, "registry");
            FxTestSupport.runOnFx(() -> registry.run("lsp.formatDocument"));
            String expected = Messages.tr("status.python.formatNeedsTrust", ".venv");
            assertTrue(waitForEcho(c, expected).contains(expected), echo(c));
            assertTrue(!Files.exists(marker), "the folder's ruff never ran");
        }
    }
}

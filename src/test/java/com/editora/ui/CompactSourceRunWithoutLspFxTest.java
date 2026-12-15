package com.editora.ui;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Locale;

import javafx.scene.control.Label;

import com.editora.command.CommandRegistry;
import com.editora.editor.EditorBuffer;
import com.editora.i18n.Messages;
import com.editora.toolchain.JdkToolchain;
import org.fxmisc.richtext.CodeArea;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

@Tag("fx")
class CompactSourceRunWithoutLspFxTest {

    @BeforeAll
    static void boot() throws Exception {
        FxTestSupport.bootToolkit();
    }

    @Test
    void compactFileIsRunnableInSimpleMode(@TempDir Path dir) throws Exception {
        Path file = dir.resolve("Hello.java");
        Files.writeString(file, "void main() { IO.println(\"Hello\"); }\n");
        FxWindowFixture fx = FxWindowFixture.create(
                dir, false, false, true, List.of(new MainController.OpenTarget(file, 0, 0)), true, c -> {});
        try {
            awaitRunnable(fx, "compact-file Run should appear with LSP disabled by Simple mode");
        } finally {
            fx.dispose();
        }
    }

    @Test
    void selectedJdkRunsCompactFileEvenWhenSystemJavaDiffers(@TempDir Path dir) throws Exception {
        assumeTrue(Runtime.version().feature() >= 25, "compact source needs JDK 25+");
        Path file = dir.resolve("Selected.java");
        Files.writeString(file, "void main() { IO.println(\"SELECTED_JDK=\" + Runtime.version().feature()); }\n");
        FxWindowFixture fx = FxWindowFixture.create(
                dir, false, false, true, List.of(new MainController.OpenTarget(file, 0, 0)), true, c -> {});
        try {
            FxTestSupport.runOnFx(() -> fx.shared.getSettings().setMavenJdkHome(System.getProperty("java.home")));
            awaitRunnable(fx, "compact source did not become runnable");
            FxTestSupport.runOnFx(() -> {
                CommandRegistry commands = FxTestSupport.field(fx.controller, "registry");
                commands.run("file.run");
            });
            RunCoordinator run = FxTestSupport.field(fx.controller, "runCoordinator");
            String expected = "SELECTED_JDK=" + Runtime.version().feature();
            EventuallyFx.untilOnFx(
                    "selected JDK should compile and run the compact file", Duration.ofSeconds(30), () -> {
                        CodeArea output = FxTestSupport.field(run.panel(), "output");
                        return output.getText().contains(expected);
                    });
            List<String> command = FxTestSupport.field(run, "lastRunCommand");
            assertEquals(
                    Path.of(System.getProperty("java.home"), "bin", isWindows() ? "java.exe" : "java")
                            .toString(),
                    command.getFirst());
        } finally {
            fx.dispose();
        }
    }

    @Test
    void shebangReportsWhenSourceReleaseExceedsSelectedJdk(@TempDir Path dir) throws Exception {
        assumeTrue(Runtime.version().feature() >= 25);
        int requested = Runtime.version().feature() + 1;
        Path file = dir.resolve("launcher");
        Files.writeString(file, "#!/usr/bin/env -S java --source " + requested + "\nvoid main() {}\n");
        FxWindowFixture fx = FxWindowFixture.create(
                dir, false, false, true, List.of(new MainController.OpenTarget(file, 0, 0)), true, c -> {});
        try {
            FxTestSupport.runOnFx(() -> fx.shared.getSettings().setMavenJdkHome(System.getProperty("java.home")));
            awaitRunnable(fx, "compact source did not become runnable");
            FxTestSupport.runOnFx(() -> {
                CommandRegistry commands = FxTestSupport.field(fx.controller, "registry");
                commands.run("file.run");
            });
            String expected = Messages.tr(
                    "status.run.needJdkVersion", requested, Runtime.version().feature());
            assertStatus(fx, expected); // the selected JDK is too old for the shebang's --source release
        } finally {
            fx.dispose();
        }
    }

    @Test
    void missingSelectedJdkReportsBeforeLaunch(@TempDir Path dir) throws Exception {
        Path file = dir.resolve("Hello.java");
        Files.writeString(file, "void main() {}\n");
        FxWindowFixture fx = FxWindowFixture.create(
                dir, false, false, true, List.of(new MainController.OpenTarget(file, 0, 0)), true, c -> {});
        try {
            Path missing = dir.resolve("missing-jdk");
            FxTestSupport.runOnFx(() -> fx.shared.getSettings().setMavenJdkHome(missing.toString()));
            awaitRunnable(fx);
            FxTestSupport.runOnFx(() -> {
                CommandRegistry commands = FxTestSupport.field(fx.controller, "registry");
                commands.run("file.run");
            });
            String executable = JdkToolchain.javaExecutable(missing.toString());
            assertStatus(fx, Messages.tr("status.run.javaVersionUnreadable", executable));
            RunCoordinator run = FxTestSupport.field(fx.controller, "runCoordinator");
            List<String> command = FxTestSupport.field(run, "lastRunCommand");
            assertTrue(command == null || command.isEmpty(), "invalid JDK must not start a run");
        } finally {
            fx.dispose();
        }
    }

    @Test
    void shebangRejectsSourceReleaseBefore25(@TempDir Path dir) throws Exception {
        Path file = dir.resolve("launcher");
        Files.writeString(file, "#!/usr/bin/env -S java --source 21\nvoid main() {}\n");
        FxWindowFixture fx = FxWindowFixture.create(
                dir, false, false, true, List.of(new MainController.OpenTarget(file, 0, 0)), true, c -> {});
        try {
            awaitRunnable(fx);
            FxTestSupport.runOnFx(() -> {
                CommandRegistry commands = FxTestSupport.field(fx.controller, "registry");
                commands.run("file.run");
            });
            assertStatus(fx, Messages.tr("status.run.needSource25", 21));
        } finally {
            fx.dispose();
        }
    }

    private static void awaitRunnable(FxWindowFixture fx) throws Exception {
        awaitRunnable(fx, "compact source did not become runnable");
    }

    private static void awaitRunnable(FxWindowFixture fx, String why) throws Exception {
        EventuallyFx.untilOnFx(why, Duration.ofSeconds(10), () -> {
            EditorBuffer buffer = (EditorBuffer) FxTestSupport.call(fx.controller, "activeBuffer", new Class<?>[] {});
            return buffer != null && buffer.isRunnable();
        });
    }

    private static void assertStatus(FxWindowFixture fx, String expected) throws Exception {
        EventuallyFx.untilOnFx("status did not show: " + expected, Duration.ofSeconds(10), () -> {
            StatusBar status = FxTestSupport.field(fx.controller, "statusBar");
            Label echo = FxTestSupport.field(status, "echo");
            return expected.equals(echo.getText());
        });
    }

    private static boolean isWindows() {
        return System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("win");
    }
}

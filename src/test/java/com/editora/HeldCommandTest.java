package com.editora;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

import com.editora.ipc.SingleInstance.HoldResult;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class HeldCommandTest {

    private final ByteArrayOutputStream printed = new ByteArrayOutputStream();
    private final PrintStream err = new PrintStream(printed, true);

    @Test
    void aLoneDashIsStandardInputUnlessItNamesAFile() {
        assertTrue(App.stdinArg(List.of("-")));
        assertTrue(App.stdinArg(List.of("a.txt", "-", "--zen")));
        assertFalse(App.stdinArg(List.of("--", "-")));
        assertFalse(App.stdinArg(List.of("./-")));
        assertFalse(App.stdinArg(List.of("--prompt", "-")), "an option's value");
        assertFalse(App.stdinArg(List.of("--diff-ui", "-", "b")), "a diff's side");
    }

    @Test
    void theForwardedLaunchSaysWhatItWaitsForAndTheOptionIsNotOneToType() {
        Path cwd = Path.of("/work").toAbsolutePath();
        assertEquals(
                List.of(cwd.resolve("a.txt") + ":3", "--wait", "--stdin"),
                App.forwardArgs(List.of("-w", "a.txt:3", "-"), cwd));
        assertEquals("--stdin", App.unknownOption(List.of("--stdin")));
        assertNull(App.unknownOption(List.of("--wait", "-w", "-")));
    }

    @Test
    void aLaunchWithNothingToWaitForIsRefused() {
        assertNotNull(HeldCommand.problem(List.of("--wait")));
        assertNotNull(HeldCommand.problem(List.of("--wait", "--project=/p")));
        assertNotNull(HeldCommand.problem(List.of("--wait", "--new-instance", "a.txt")));
        assertNull(HeldCommand.problem(List.of("--wait", "a.txt")));
        assertNull(HeldCommand.problem(List.of("--wait", "--diff-ui", "a", "b")));
        assertNull(HeldCommand.problem(List.of("-")));
    }

    @Test
    void anEditorIsStartedOnlyWhenNoneRunsAndTheLaunchIsSentAgain() {
        AtomicBoolean started = new AtomicBoolean();
        int status = HeldCommand.run(
                () -> started.get() ? HoldResult.DONE : HoldResult.NOT_RUNNING,
                () -> started.compareAndSet(false, true),
                20_000,
                err);
        assertEquals(0, status);
        assertTrue(started.get());

        assertEquals(1, HeldCommand.run(() -> HoldResult.LOST, () -> fail(), 0, err));
        assertEquals(1, HeldCommand.run(() -> HoldResult.TOO_OLD, () -> fail(), 0, err));
        assertEquals(1, HeldCommand.run(() -> HoldResult.NOT_RUNNING, () -> false, 0, err));
        assertTrue(printed.toString().contains("older version"));
    }

    private static boolean fail() {
        throw new AssertionError("an editor is running: none is started");
    }

    @Test
    void aFileInAFolderThatIsNotThereIsReportedInsteadOfWaitedFor(@TempDir Path dir) {
        List<String> args = List.of("--wait", "gone/a.txt");
        assertEquals(1, HeldCommand.run(args, args, dir, dir, new ByteArrayInputStream(new byte[0]), err));
        assertTrue(printed.toString().contains("no such folder"));
    }

    @Test
    void theStartedEditorGetsTheConfigurationButNothingToOpen() {
        Path config = Path.of("/c").toAbsolutePath();
        assertEquals(
                List.of("--config-dir=" + config, "--no-session"),
                HeldCommand.editorArgs(List.of("--wait", "--no-session", "a.txt"), config));
    }
}

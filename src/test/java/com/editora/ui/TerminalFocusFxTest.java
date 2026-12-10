package com.editora.ui;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.function.BooleanSupplier;

import javafx.event.Event;
import javafx.event.EventType;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.stage.Stage;
import javafx.stage.WindowEvent;

import com.editora.base.Os;
import com.editora.command.CommandRegistry;
import com.editora.command.KeymapManager;
import com.editora.i18n.Messages;
import com.editora.terminal.RunningProgram;
import com.editora.terminal.TerminalView;
import com.editora.testkit.Await;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Where the keyboard goes around the Terminal tool window: into the terminal on every path that shows it, back to
 * it from the editor with the toggle, to "New Terminal" when the last shell ends, and into a floating terminal,
 * whose window's keys still work.
 */
@Tag("fx")
@Tag("windows-fx")
class TerminalFocusFxTest {

    @BeforeAll
    static void boot() throws Exception {
        FxTestSupport.bootToolkit();
    }

    /**
     * A file is open, so "the editor" is a text area the keyboard can go back to: on a window that opened on the
     * Welcome tab, {@code focusEditor} has no text area to focus, the keyboard stayed in the terminal (or on one of
     * its buttons), and the toggle rightly hid it — which failed this test on CI whenever the shard's order left the
     * window on Welcome.
     */
    @Test
    void theToggleFocusesAnOpenTerminalAndHidesOnlyAFocusedOne(@TempDir Path dir) throws Exception {
        Path file = dir.resolve("notes.txt");
        Files.writeString(file, "text\n");
        try (FxWindowFixture fx = FxWindowFixture.create(
                dir, false, false, false, List.of(new MainController.OpenTarget(file, 0, 0)), c -> {})) {
            CommandRegistry registry = FxTestSupport.field(fx.controller, "registry");
            ToolWindowManager toolWindows = FxTestSupport.field(fx.controller, "toolWindows");
            ToolWindow window = fx.controller.terminalToolWindow;
            fx.controller.config.getSettings().setTerminalShell(SHELL);
            FxTestSupport.runOnFx(() -> fx.controller.terminalCoordinator.applySettings());

            FxTestSupport.runOnFx(() -> registry.run("tool.terminal"));
            await(() -> focusOwner(fx) instanceof TerminalView, "the terminal has the keyboard");

            FxTestSupport.runOnFx(toolWindows::focusEditor);
            await(() -> inEditorArea(focusOwner(fx)), "the editor has it");

            FxTestSupport.runOnFx(() -> registry.run("tool.terminal"));
            assertTrue(FxTestSupport.callOnFx(() -> toolWindows.isOpen(window)), "an unfocused terminal stays open");
            await(() -> focusOwner(fx) instanceof TerminalView, "and gets the keyboard back");

            FxTestSupport.runOnFx(() -> registry.run("tool.terminal"));
            assertFalse(FxTestSupport.callOnFx(() -> toolWindows.isOpen(window)), "a focused one is hidden");
        }
    }

    /**
     * A click on the terminal gives it the keyboard. The press reaches the view's canvas and the view takes focus in
     * its filter, but the press then bubbled on to the terminal tabs' TabPane, whose behaviour requests focus on every
     * press: the TabPane kept the keyboard, the cursor stayed hollow, and typed text went nowhere (the 2026-12-09
     * Windows smoke, W1; JavaFX does this on every platform).
     */
    @Test
    void aClickOnTheTerminalGivesItTheKeyboard(@TempDir Path dir) throws Exception {
        Path file = dir.resolve("notes.txt");
        Files.writeString(file, "text\n");
        try (FxWindowFixture fx = FxWindowFixture.create(
                dir, false, false, false, List.of(new MainController.OpenTarget(file, 0, 0)), c -> {})) {
            CommandRegistry registry = FxTestSupport.field(fx.controller, "registry");
            ToolWindowManager toolWindows = FxTestSupport.field(fx.controller, "toolWindows");
            fx.controller.config.getSettings().setTerminalShell(SHELL);
            FxTestSupport.runOnFx(() -> fx.controller.terminalCoordinator.applySettings());

            FxTestSupport.runOnFx(() -> registry.run("tool.terminal"));
            await(() -> focusOwner(fx) instanceof TerminalView, "the terminal is open");
            TerminalView view = (TerminalView) focusOwner(fx);
            FxTestSupport.runOnFx(toolWindows::focusEditor);
            await(() -> inEditorArea(focusOwner(fx)), "the editor has the keyboard");

            Node owner = FxTestSupport.callOnFx(() -> {
                // Where the pointer lands: the canvas the view paints on, under the view and its tab pane.
                Node under = view.getChildrenUnmodifiable().getFirst();
                for (var type :
                        List.of(MouseEvent.MOUSE_PRESSED, MouseEvent.MOUSE_RELEASED, MouseEvent.MOUSE_CLICKED)) {
                    Event.fireEvent(under, click(type));
                }
                return focusOwnerOnFx(fx);
            });
            assertSame(view, owner, "the click left the keyboard in " + owner);
        }
    }

    /**
     * The keys typed right after New Terminal belong to the shell. Keys queued behind the command can be dispatched
     * before anything it deferred, and before the shell, which starts off the FX thread, runs: the keyboard was
     * given to the terminal only once it ran, so the first keys typed went into the editor (the packaged-app smoke
     * test's {@code echo} lost its first letters), and a key the terminal got before its shell ran was dropped.
     */
    @Test
    void theKeysTypedRightAfterNewTerminalReachItsShell(@TempDir Path dir) throws Exception {
        try (FxWindowFixture fx = FxWindowFixture.create()) {
            CommandRegistry registry = FxTestSupport.field(fx.controller, "registry");
            ToolWindowManager toolWindows = FxTestSupport.field(fx.controller, "toolWindows");
            fx.controller.config.getSettings().setTerminalShell(SHELL);
            FxTestSupport.runOnFx(() -> fx.controller.terminalCoordinator.applySettings());

            // The first opens the window, the second a tab in the open window. The keys go in the command's own
            // FX turn, so they come before its shell can run.
            for (int n = 1; n <= 2; n++) {
                Path out = dir.resolve("typed-" + n + ".txt");
                String command = "echo held-" + n + "> \"" + out + "\"";
                Node owner = FxTestSupport.callOnFx(() -> {
                    registry.run("terminal.new");
                    Node focused = focusOwnerOnFx(fx);
                    for (char c : command.toCharArray()) {
                        Event.fireEvent(focused, typed(c));
                    }
                    Event.fireEvent(
                            focused,
                            new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.ENTER, false, false, false, false));
                    return focused;
                });
                assertTrue(owner instanceof TerminalView, "terminal.new left the keyboard in " + owner);
                int tab = n;
                await(
                        () -> {
                            try {
                                return Files.readString(out).strip().equals("held-" + tab);
                            } catch (IOException notYet) {
                                return false;
                            }
                        },
                        "the shell ran the command typed as it started");
            }
            FxTestSupport.runOnFx(() -> toolWindows.close(fx.controller.terminalToolWindow));
            FxTestSupport.runOnFx(toolWindows::focusEditor);
            Node owner = FxTestSupport.callOnFx(() -> {
                registry.run("tool.terminal");
                return focusOwnerOnFx(fx);
            });
            assertTrue(owner instanceof TerminalView, "tool.terminal left the keyboard in " + owner);
        }
    }

    @Test
    void theStripePathFocusesTheTerminalAndTheLastShellsExitFocusesNewTerminal() throws Exception {
        try (FxWindowFixture fx = FxWindowFixture.create()) {
            ToolWindowManager toolWindows = FxTestSupport.field(fx.controller, "toolWindows");
            ToolWindow window = fx.controller.terminalToolWindow;
            TerminalCoordinator terminals = fx.controller.terminalCoordinator;
            fx.controller.config.getSettings().setTerminalShell(SHELL);
            FxTestSupport.runOnFx(terminals::applySettings);
            assertTrue(FxTestSupport.callOnFx(() -> terminals.panel() instanceof ToolWindowContent));

            FxTestSupport.runOnFx(() -> toolWindows.open(window)); // the stripe button
            await(() -> call(() -> terminals.panel().terminalCount() == 1), "a shell");
            await(() -> focusOwner(fx) instanceof TerminalView, "the shell has the keyboard, not the panel");
            // The keyboard is the terminal's while its shell still starts (keys are held): wait for the shell itself.
            await(
                    () -> call(() -> terminals.panel().activeView() != null
                            && terminals.panel().activeView().getSession() != null),
                    "the shell started");

            FxTestSupport.runOnFx(
                    () -> terminals.panel().activeView().getSession().sendString("exit" + ENTER));
            await(() -> call(() -> terminals.panel().terminalCount() == 0), "the shell's exit");
            await(() -> call(() -> !toolWindows.isOpen(window)), "the window hiding with its last shell");
            await(
                    () -> !(focusOwner(fx) instanceof Button),
                    "the editor has the keyboard, not a toolbar button: " + focusOwner(fx));
        }
    }

    @Test
    void aFloatingTerminalGetsTheKeyboardAndTheWindowsKeys() throws Exception {
        try (FxWindowFixture fx = FxWindowFixture.create()) {
            CommandRegistry registry = FxTestSupport.field(fx.controller, "registry");
            KeymapManager keymap = FxTestSupport.field(fx.controller, "keymap");
            ToolWindowManager toolWindows = FxTestSupport.field(fx.controller, "toolWindows");
            ToolWindow window = fx.controller.terminalToolWindow;
            TerminalCoordinator terminals = fx.controller.terminalCoordinator;
            fx.controller.config.getSettings().setTerminalShell(SHELL);
            FxTestSupport.runOnFx(terminals::applySettings);
            FxTestSupport.runOnFx(() -> keymap.applyOverrides(Map.of("C-S-f11", "tool.terminal")));

            FxTestSupport.runOnFx(() -> registry.run("tool.terminal"));
            await(() -> call(() -> terminals.panel().terminalCount() == 1), "a shell");
            FxTestSupport.runOnFx(() -> toolWindows.toggleFloating(window));
            assertTrue(FxTestSupport.callOnFx(() -> toolWindows.isFloating(window)));
            await(
                    () -> call(() -> {
                        var scene = terminals.panel().getScene();
                        return scene != null && scene.getFocusOwner() instanceof TerminalView;
                    }),
                    "the floating terminal has the keyboard");

            // The window's own chord, typed in the floating stage, reaches the window's command. Typed where a key
            // goes, the focus owner: the terminal has the keyboard while its shell starts, but activeView() is null
            // until the shell runs (slow on Windows), and the chord must work in that moment too.
            FxTestSupport.runOnFx(() -> Event.fireEvent(
                    terminals.panel().getScene().getFocusOwner(),
                    new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.F11, true, true, false, false)));
            await(() -> call(() -> !toolWindows.isOpen(window)), "tool.terminal from inside the floating terminal");
        }
    }

    @Test
    void closingTheWindowAsksWhenATerminalIsRunningAProgram() throws Exception {
        try (WindowRig w = new WindowRig()) {
            TerminalCoordinator terminals = w.controller.terminalCoordinator;
            w.controller.config.getSettings().setTerminalShell(SHELL);
            FxTestSupport.runOnFx(terminals::applySettings);
            FxTestSupport.runOnFx(() -> w.registry.run("tool.terminal"));
            await(() -> call(() -> terminals.panel().activeView() != null), "a shell");
            long shell = FxTestSupport.callOnFx(
                    () -> terminals.panel().activeView().getSession().pid());
            FxTestSupport.runOnFx(
                    () -> terminals.panel().activeView().getSession().sendString(LONG_PROGRAM + ENTER));
            await(() -> RunningProgram.in(shell).contains(LONG_PROGRAM_NAME), "sleep running");
            // The close question asks the shell's watcher, which reads /proc off the FX thread (PERF-01).
            await(
                    () -> call(() -> {
                        var seen = terminals.panel().activeView().runningPrograms();
                        return seen != null && seen.contains(LONG_PROGRAM_NAME);
                    }),
                    "the watcher saw it");

            CountDownLatch cancel = w.answer(Messages.tr("terminal.closeWindow.header"), "Cancel");
            FxTestSupport.runOnFx(
                    () -> Event.fireEvent(w.stage(), new WindowEvent(w.stage(), WindowEvent.WINDOW_CLOSE_REQUEST)));
            w.async.await(cancel, "the busy-terminal question");
            assertTrue(FxTestSupport.callOnFx(() -> w.stage().isShowing()), "Cancel keeps the window");
            assertTrue(RunningProgram.in(shell).contains(LONG_PROGRAM_NAME), "and the program");
        }
    }

    // The shell, the key that ends a line in it, and a program that runs for a while, on this system.
    private static final boolean WINDOWS = Os.isWindows();
    private static final String SHELL = WINDOWS ? "cmd.exe" : "/bin/sh";
    private static final String ENTER = WINDOWS ? "\r" : "\n";
    private static final String LONG_PROGRAM = WINDOWS ? "ping -n 31 127.0.0.1 > NUL" : "sleep 30";
    private static final String LONG_PROGRAM_NAME = WINDOWS ? "PING.EXE" : "sleep";

    private static Node focusOwner(FxWindowFixture fx) {
        try {
            Stage stage = FxTestSupport.field(fx.controller, "stage");
            return FxTestSupport.callOnFx(() -> stage.getScene().getFocusOwner());
        } catch (Exception e) {
            return null;
        }
    }

    /** A plain primary click a few cells into the terminal's first line. */
    private static MouseEvent click(EventType<MouseEvent> type) {
        double x = 30;
        double y = 8;
        return new MouseEvent(
                type,
                x,
                y,
                x,
                y,
                MouseButton.PRIMARY,
                1,
                false,
                false,
                false,
                false,
                type == MouseEvent.MOUSE_PRESSED,
                false,
                false,
                false,
                false,
                true,
                null);
    }

    private static KeyEvent typed(char c) {
        String s = String.valueOf(c);
        return new KeyEvent(KeyEvent.KEY_TYPED, s, "", KeyCode.UNDEFINED, false, false, false, false);
    }

    /** Whether {@code n} is in an editor text area: the keyboard is out of the terminal and all its buttons. */
    private static boolean inEditorArea(Node n) {
        for (Node p = n; p != null; p = p.getParent()) {
            if (p.getStyleClass().contains("editor-area")) {
                return true;
            }
        }
        return false;
    }

    /** The window's focus owner, read on the FX thread. */
    private static Node focusOwnerOnFx(FxWindowFixture fx) {
        Stage stage = FxTestSupport.field(fx.controller, "stage");
        return stage.getScene().getFocusOwner();
    }

    private static boolean call(Callable<Boolean> c) {
        try {
            return FxTestSupport.callOnFx(c);
        } catch (Exception e) {
            return false;
        }
    }

    private static void await(BooleanSupplier condition, String what) throws Exception {
        Await.until(condition, what, Duration.ofSeconds(10));
    }
}

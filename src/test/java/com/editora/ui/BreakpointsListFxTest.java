package com.editora.ui;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import javafx.event.Event;
import javafx.scene.control.Label;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;

import com.editora.command.CommandRegistry;
import com.editora.command.KeymapManager;
import com.editora.config.Breakpoint;
import com.editora.config.MemberBreakpoint;
import com.editora.editor.EditorBuffer;
import com.editora.editor.debug.BreakpointManager;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;

import static com.editora.i18n.Messages.tr;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Debug: Breakpoints, the list of every breakpoint, through the window: its rows (a tab's, a closed file's, a method
 * breakpoint), a row chosen jumps to its line, Alt+E turns the row off, and a breakpoint is put in a group
 * wherever it lives. No debug session is needed.
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
@Tag("fx")
class BreakpointsListFxTest {

    private FxWindowFixture fx;
    private DebugCoordinator debug;
    private Path script;
    private Path other;
    private Path closed;

    @BeforeAll
    void setUp() throws Exception {
        FxTestSupport.bootToolkit();
        fx = FxWindowFixture.create();
        debug = FxTestSupport.field(fx.controller, "debugCoordinator");
        Path root = Files.createDirectories(fx.configDir.resolve("list")).toRealPath();
        script = Files.writeString(root.resolve("main.py"), "a = 1\nb = 2\nc = 3\nd = 4\n");
        other = Files.writeString(root.resolve("other.py"), "x = 1\ny = 2\n");
        closed = Files.writeString(root.resolve("closed.py"), "z = 1\n"); // never opened in a tab
        FxTestSupport.runOnFx(() -> fx.shared.getSettings().setDebugSupport(true));
    }

    @AfterAll
    void tearDown() throws Exception {
        if (fx != null) {
            fx.dispose();
        }
    }

    @AfterEach
    void clear() throws Exception {
        FxTestSupport.runOnFx(() -> {
            OverlayDriver.dismiss(fx.controller);
            for (EditorBuffer b : buffers()) {
                for (int line : new ArrayList<>(b.getBreakpointManager().lines())) {
                    b.toggleBreakpoint(line);
                }
            }
            ops().breakpointMap().remove(DebugCoordinator.key(other));
            ops().breakpointMap().remove(DebugCoordinator.key(closed));
            debug.memberBreakpoints().all().forEach(debug.memberBreakpoints()::remove);
        });
    }

    @Test
    void theListShowsEveryBreakpointAndAChosenRowJumpsToItsLine() throws Exception {
        EditorBuffer b = open(script);
        BreakpointManager mgr = b.getBreakpointManager();
        FxTestSupport.runOnFx(() -> {
            b.toggleBreakpoint(0);
            b.toggleBreakpoint(2);
            ops().breakpointMap().put(DebugCoordinator.key(other), List.of(Breakpoint.plain(1, "y = 2")));
            debug.memberBreakpoints().add(MemberBreakpoint.method("p.A", "run"));
            b.getFocusedArea().moveTo(0, 0);
        });

        run("debug.breakpoints");
        List<BreakpointsPicker.Entry> entries = FxTestSupport.callOnFx(() -> OverlayDriver.choices(fx.controller));
        assertEquals(4, entries.size(), "two in the tab, one in the closed file, one method breakpoint");
        List<String> rows = FxTestSupport.callOnFx(() -> OverlayDriver.rowTexts(fx.controller));
        assertEquals(entries.size(), rows.size(), "every row is drawn: " + rows);
        for (int i = 0; i < entries.size(); i++) {
            String label = BreakpointsPicker.label(entries.get(i));
            assertTrue(rows.get(i).contains(label), rows.get(i) + " names " + label);
        }
        assertTrue(rows.get(3).contains("A.run") || rows.get(3).contains("run"), rows.get(3));

        // The tab's breakpoint on line 3: the caret goes there.
        BreakpointsPicker.Entry third = entries.stream()
                .filter(e -> script.equals(e.file()) && e.line() == 2)
                .findFirst()
                .orElseThrow();
        FxTestSupport.runOnFx(() -> OverlayDriver.pick(fx.controller, third));
        FxTestSupport.awaitFxCondition(() -> b.getFocusedArea().getCurrentParagraph() == 2, "the caret on line 3");
        assertFalse(FxTestSupport.callOnFx(() -> OverlayDriver.showing(fx.controller)), "choosing closes the list");

        // The closed file's: it is opened, at its line.
        run("debug.breakpoints");
        BreakpointsPicker.Entry otherRow =
                FxTestSupport.<List<BreakpointsPicker.Entry>>callOnFx(() -> OverlayDriver.choices(fx.controller))
                        .stream()
                        .filter(e -> other.equals(e.file()))
                        .findFirst()
                        .orElseThrow();
        FxTestSupport.runOnFx(() -> OverlayDriver.pick(fx.controller, otherRow));
        FxTestSupport.awaitFxCondition(
                () -> {
                    EditorBuffer active = fx.controller.activeBuffer();
                    return active != null
                            && other.equals(active.getPath())
                            && !active.isLoading()
                            && active.getFocusedArea().getCurrentParagraph() == 1;
                },
                "other.py in front at line 2");
        assertTrue(FxTestSupport.callOnFx(() -> mgr.get(0) != null), "the tab's breakpoints stay");

        // The method breakpoint's: found through a Java server's symbols — with none running, it says so.
        run("debug.breakpoints");
        BreakpointsPicker.Entry method =
                FxTestSupport.<List<BreakpointsPicker.Entry>>callOnFx(() -> OverlayDriver.choices(fx.controller))
                        .stream()
                        .filter(e -> e.member() != null)
                        .findFirst()
                        .orElseThrow();
        FxTestSupport.runOnFx(() -> OverlayDriver.pick(fx.controller, method));
        assertEquals(tr("status.debug.memberNotFound", method.member().shortName()), status());
    }

    @Test
    void aBreakpointIsPutInAGroupWhereverItLivesAndAltETurnsTheRowOff() throws Exception {
        EditorBuffer b = open(script);
        BreakpointManager mgr = b.getBreakpointManager();
        FxTestSupport.runOnFx(() -> {
            b.toggleBreakpoint(1);
            ops().breakpointMap().put(DebugCoordinator.key(closed), List.of(Breakpoint.plain(0, "z = 1")));
            debug.memberBreakpoints().add(MemberBreakpoint.method("p.A", "run"));
        });
        BreakpointsPicker picker = FxTestSupport.callOnFx(debug.breakpointMenus::breakpointsPicker);
        FxTestSupport.runOnFx(() -> {
            for (BreakpointsPicker.Entry e : picker.entries()) {
                picker.setGroup(e, "Setup");
            }
        });
        assertEquals("Setup", FxTestSupport.callOnFx(() -> mgr.get(1).group()), "a tab's");
        assertEquals(
                "Setup",
                FxTestSupport.callOnFx(() -> ops().breakpointMap()
                        .get(DebugCoordinator.key(closed))
                        .getFirst()
                        .group()),
                "a closed file's, saved");
        assertEquals(
                "Setup",
                FxTestSupport.callOnFx(
                        () -> debug.memberBreakpoints().all().getFirst().group()),
                "a method breakpoint's");

        // Alt+E on the first row of the list turns that breakpoint off, and the list stays open on the same rows.
        run("debug.breakpoints");
        FxTestSupport.runOnFx(() -> {
            var input = OverlayDriver.card(fx.controller).lookup(".text-field");
            input.requestFocus();
            Event.fireEvent(input, new KeyEvent(KeyEvent.KEY_PRESSED, "e", "e", KeyCode.E, false, false, true, false));
        });
        assertFalse(FxTestSupport.callOnFx(() -> mgr.get(1).enabled()), "the tab's, the first row");
        assertTrue(
                FxTestSupport.callOnFx(
                        () -> debug.memberBreakpoints().all().getFirst().enabled()),
                "only the row's own breakpoint");
        assertTrue(FxTestSupport.callOnFx(() -> OverlayDriver.showing(fx.controller)), "a row key keeps the list");
        assertEquals(
                3,
                FxTestSupport.<List<Object>>callOnFx(() -> OverlayDriver.choices(fx.controller))
                        .size());
    }

    /**
     * Regression: the list's Alt keys never reached it when the keymap had a use for the chord. In Emacs, M-g is the
     * go-to prefix, so Alt+G started a chord and the list waited for its second key; in the other keymaps an unbound
     * plain-Alt chord is swallowed on Windows and Linux (so it cannot open the native menu). The list claims its own
     * keys, so each of them is the list's in every keymap.
     */
    @Test
    void everyRowKeyReachesTheListWhateverTheKeymapBindsTheChordTo() throws Exception {
        EditorBuffer b = open(script);
        BreakpointManager mgr = b.getBreakpointManager();
        FxTestSupport.runOnFx(() -> {
            b.toggleBreakpoint(1);
            b.toggleBreakpoint(2);
            mgr.setGroup(1, "Setup");
            mgr.setGroup(2, "Setup");
        });
        KeymapManager keymap = FxTestSupport.field(fx.controller, "keymap");
        String before = FxTestSupport.callOnFx(() -> fx.shared.getSettings().getKeymap());
        try {
            for (String name : List.of("emacs", "cua", "vscode", "intellij", "sublime")) {
                FxTestSupport.runOnFx(() -> keymap.loadNamed(name));
                // Alt+G on the first row turns its whole group off, then on again; no chord is left pending.
                run("debug.breakpoints");
                altKey(KeyCode.G);
                assertFalse(FxTestSupport.callOnFx(() -> mgr.get(1).enabled()), name + ": Alt+G, the group off");
                assertFalse(FxTestSupport.callOnFx(() -> mgr.get(2).enabled()), name + ": the group's other one");
                assertTrue(
                        FxTestSupport.callOnFx(() -> OverlayDriver.showing(fx.controller)), name + ": the list stays");
                altKey(KeyCode.G);
                assertTrue(FxTestSupport.callOnFx(() -> mgr.get(1).enabled()), name + ": Alt+G again, on");
                // Alt+E: the row alone off and on.
                altKey(KeyCode.E);
                assertFalse(FxTestSupport.callOnFx(() -> mgr.get(1).enabled()), name + ": Alt+E, the row off");
                assertTrue(FxTestSupport.callOnFx(() -> mgr.get(2).enabled()), name + ": only the row");
                altKey(KeyCode.E);
                // Alt+M mutes them all, and again unmutes.
                altKey(KeyCode.M);
                assertTrue(FxTestSupport.callOnFx(() -> debug.breakpointsMuted), name + ": Alt+M mutes");
                altKey(KeyCode.M);
                assertFalse(FxTestSupport.callOnFx(() -> debug.breakpointsMuted), name + ": Alt+M again unmutes");
                FxTestSupport.runOnFx(() -> OverlayDriver.dismiss(fx.controller));
            }
            // Alt+D, last: it removes the row's breakpoint.
            FxTestSupport.runOnFx(() -> keymap.loadNamed("emacs"));
            run("debug.breakpoints");
            altKey(KeyCode.D);
            assertEquals(List.of(2), FxTestSupport.callOnFx(() -> List.copyOf(mgr.lines())), "Alt+D removes the row");
        } finally {
            FxTestSupport.runOnFx(() -> keymap.loadNamed(before));
        }
    }

    /** Alt+{@code code} pressed in the list's query field, as the window delivers it (its key dispatcher first). */
    private void altKey(KeyCode code) throws Exception {
        FxTestSupport.runOnFx(() -> {
            var input = OverlayDriver.card(fx.controller).lookup(".text-field");
            input.requestFocus();
            String text = code.getName().toLowerCase(java.util.Locale.ROOT);
            Event.fireEvent(input, new KeyEvent(KeyEvent.KEY_PRESSED, text, text, code, false, false, true, false));
        });
    }

    @Test
    void anEmptyListSaysSoInItself() throws Exception {
        open(script);
        run("debug.breakpoints");
        String said = FxTestSupport.callOnFx(() -> {
            var card = OverlayDriver.card(fx.controller);
            return card.lookupAll(".palette-hint").stream()
                    .map(n -> ((Label) n).getText())
                    .filter(text -> text != null && text.contains(tr("status.debug.noBreakpoints")))
                    .findFirst()
                    .orElse("");
        });
        assertTrue(said.contains(tr("status.debug.noBreakpoints")), "the list says it is empty: " + said);
    }

    private List<EditorBuffer> buffers() {
        List<EditorBuffer> out = new ArrayList<>();
        FxTestSupport.<CoordinatorHost>field(debug, "host").forEachBuffer(out::add);
        return out;
    }

    private DebugCoordinator.Ops ops() {
        return FxTestSupport.field(debug, "ops");
    }

    private EditorBuffer open(Path file) throws Exception {
        FxTestSupport.runOnFx(() -> fx.controller.fileWorkflows.openPath(file));
        FxTestSupport.awaitFxCondition(
                () -> {
                    EditorBuffer active = fx.controller.activeBuffer();
                    return active != null && file.equals(active.getPath()) && !active.isLoading();
                },
                file.getFileName() + " in front");
        return FxTestSupport.callOnFx(fx.controller::activeBuffer);
    }

    private void run(String command) throws Exception {
        FxTestSupport.runOnFx(() -> ((CommandRegistry) FxTestSupport.field(fx.controller, "registry")).run(command));
    }

    private String status() throws Exception {
        return FxTestSupport.callOnFx(() -> {
            StatusBar bar = FxTestSupport.field(fx.controller, "statusBar");
            return FxTestSupport.<Label>field(bar, "echo").getText();
        });
    }
}

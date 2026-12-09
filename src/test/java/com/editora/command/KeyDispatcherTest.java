package com.editora.command;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;

import javafx.scene.Node;
import javafx.scene.input.KeyCharacterCombination;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyCodeCombination;
import javafx.scene.input.KeyCombination;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Region;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class KeyDispatcherTest {

    private static KeyEvent press(KeyCode code, boolean shift, boolean ctrl, boolean alt, boolean meta) {
        return new KeyEvent(KeyEvent.KEY_PRESSED, "", "", code, shift, ctrl, alt, meta);
    }

    @Test
    void controlLetterChord() {
        assertEquals("C-x", KeyDispatcher.chord(press(KeyCode.X, false, true, false, false)));
    }

    @Test
    void altLetterIsMeta() {
        assertEquals("M-x", KeyDispatcher.chord(press(KeyCode.X, false, false, true, false)));
    }

    @Test
    void modifierOrderIsControlMetaShift() {
        assertEquals("C-S-p", KeyDispatcher.chord(press(KeyCode.P, true, true, false, false)));
    }

    /** A key combination is named as the same keys pressed would be, so a component can claim it by that name. */
    @Test
    void aKeyCombinationIsNamedAsItsPress() {
        KeyCombination altG = new KeyCodeCombination(KeyCode.G, KeyCombination.ALT_DOWN);
        assertEquals(
                KeyDispatcher.chord(press(KeyCode.G, false, false, true, false)), KeyDispatcher.chord(altG, false));
        assertEquals("M-g", KeyDispatcher.chord(altG, true), "Option on macOS is Alt as well");
        KeyCombination all = new KeyCodeCombination(
                KeyCode.ENTER, KeyCombination.CONTROL_DOWN, KeyCombination.ALT_DOWN, KeyCombination.SHIFT_DOWN);
        assertEquals("C-M-S-enter", KeyDispatcher.chord(all, false));
        KeyCombination shortcut = new KeyCodeCombination(KeyCode.K, KeyCombination.SHORTCUT_DOWN);
        assertEquals("C-k", KeyDispatcher.chord(shortcut, false));
        assertEquals("Cmd-k", KeyDispatcher.chord(shortcut, true));
        assertNull(KeyDispatcher.chord(new KeyCharacterCombination("g", KeyCombination.ALT_DOWN), false));
    }

    @Test
    void specialKeyName() {
        assertEquals("C-/", KeyDispatcher.chord(press(KeyCode.SLASH, false, true, false, false)));
    }

    @Test
    void shiftedPunctuationIsSBaseKeyNotTheGlyph() {
        // "?" is Shift+SLASH → "S-/", never "?" (so the Emacs find-references binding must be "M-S-/").
        assertEquals("M-S-/", KeyDispatcher.chord(press(KeyCode.SLASH, true, false, true, false)));
    }

    @Test
    void numpadDigitProducesThePlainDigitToken() {
        // A numpad digit must map to "6" (matching the M-1…M-9 chords), not "Numpad 6" (unmatchable + a space).
        assertEquals("M-6", KeyDispatcher.chord(press(KeyCode.NUMPAD6, false, false, true, false)));
        assertEquals("M-6", KeyDispatcher.chord(press(KeyCode.DIGIT6, false, false, true, false)));
    }

    // --- KEY_TYPED swallow rule (a bound chord's char is eaten; an unbound Option glyph is not) ---

    private static KeyDispatcher dispatcher() {
        KeymapManager km = new KeymapManager();
        km.loadNamed("emacs", false); // C-t is bound to edit.transposeChars
        CommandRegistry registry = new CommandRegistry();
        registry.register(Command.of("edit.transposeChars", "Transpose", () -> {}));
        return new KeyDispatcher(registry, km, s -> {});
    }

    /**
     * One keymap serves the IDE and the ADE windows, and each registers only its own commands: a chord whose command
     * this window does not have is unbound here. Its key goes on to what is focused, rather than being swallowed with
     * nothing done (docs/ade-sessions.md, "Commands and keys").
     */
    @Test
    void aChordWhoseCommandThisWindowLacksFallsThroughAsUnbound() {
        KeymapManager km = new KeymapManager();
        km.loadNamed("cua", false); // C-M-w is ade.nextWaiting, an ADE window's command
        List<String> ran = new ArrayList<>();
        CommandRegistry ide = new CommandRegistry();
        KeyDispatcher inIde = new KeyDispatcher(ide, km, s -> {}, false);
        KeyEvent press = press(KeyCode.W, false, true, true, false);
        inIde.handle(press);
        assertFalse(press.isConsumed(), "not this window's command: the key is left to the focus owner");
        KeyEvent typed = typed("", false);
        inIde.handleTyped(typed);
        assertFalse(typed.isConsumed());

        CommandRegistry ade = new CommandRegistry();
        ade.register(Command.of("ade.nextWaiting", "Next waiting", () -> ran.add("ade.nextWaiting")));
        KeyDispatcher inAde = new KeyDispatcher(ade, km, s -> {}, false);
        KeyEvent again = press(KeyCode.W, false, true, true, false);
        inAde.handle(again);
        assertTrue(again.isConsumed());
        assertEquals(List.of("ade.nextWaiting"), ran);
    }

    private static KeyEvent typed(String ch, boolean alt) {
        return new KeyEvent(KeyEvent.KEY_TYPED, ch, "", KeyCode.UNDEFINED, false, false, alt, false);
    }

    @Test
    void pairedKeyTypedIsSwallowedAfterAConsumedChord() {
        KeyDispatcher d = dispatcher();
        KeyEvent p = press(KeyCode.T, false, true, false, false); // C-t
        d.handle(p);
        assertTrue(p.isConsumed(), "a bound chord consumes its press");
        KeyEvent t = typed("", false);
        d.handleTyped(t);
        assertTrue(t.isConsumed(), "the paired KEY_TYPED must still be swallowed so C-t doesn't also type");
    }

    @Test
    void releaseClearsTheSwallowWhenACommandChordHasNoTypedEvent() {
        KeyDispatcher d = dispatcher();
        KeyEvent p = press(KeyCode.T, false, true, false, false); // C-t
        d.handle(p);
        d.handleReleased(new KeyEvent(KeyEvent.KEY_RELEASED, "", "", KeyCode.T, false, false, false, false));
        KeyEvent next = typed("a", false);
        d.handleTyped(next);
        assertFalse(next.isConsumed(), "the first real character after a Command/Ctrl shortcut must survive");
    }

    @Test
    void normalTypedCharIsNotSwallowed() {
        KeyDispatcher d = dispatcher();
        KeyEvent p = press(KeyCode.A, false, false, false, false); // lone unbound 'a'
        d.handle(p);
        assertFalse(p.isConsumed(), "a lone unbound key falls through");
        KeyEvent t = typed("a", false);
        d.handleTyped(t);
        assertFalse(t.isConsumed(), "normal typing is not swallowed");
    }

    @Test
    void unboundOptionCharIsNotSwallowed() {
        // No consumed press → an Alt/Option-produced glyph (macOS accented/symbol input) must pass through.
        // The old code unconditionally ate it on macOS, breaking Option input.
        KeyDispatcher d = dispatcher();
        KeyEvent t = typed("ƒ", true); // e.g. Option+f producing "ƒ", but unbound
        d.handleTyped(t);
        assertFalse(t.isConsumed(), "an unbound Option/Alt character must reach the editor");
    }

    @Test
    void modifierOnlyEventHasNoChord() {
        assertNull(KeyDispatcher.chord(press(KeyCode.CONTROL, false, true, false, false)));
    }

    @Test
    void editorContextCommandsAreDeferredToFocusedToolWindows() {
        // Only caret/text commands are swallowed by a focused key-owning window…
        assertTrue(KeyDispatcher.isEditorContext("nav.lineDown"));
        assertTrue(KeyDispatcher.isEditorContext("edit.killLine"));
        // …jump/window/view commands stay global so they work while a tool window is focused.
        assertFalse(KeyDispatcher.isEditorContext("palette.show"));
        assertFalse(KeyDispatcher.isEditorContext("tool.project"));
        assertFalse(KeyDispatcher.isEditorContext("tool.jump"));
        assertFalse(KeyDispatcher.isEditorContext("view.toggleZen"));
        assertFalse(KeyDispatcher.isEditorContext(null));
    }

    // --- Windows/Linux Alt menu-mode guard (plainAltActive) ---

    @Test
    void plainAltOnWindowsIsGuarded() {
        // Left-Alt (Meta) held, no Ctrl, non-mac → consumed so Windows can't enter menu mode (which
        // otherwise freezes the keyboard on a bare or unbound Alt key).
        assertTrue(KeyDispatcher.plainAltActive(false, true, false));
    }

    @Test
    void macIsNeverGuarded() {
        // macOS uses Option as Meta and has no menu-activation problem.
        assertFalse(KeyDispatcher.plainAltActive(true, true, false));
    }

    @Test
    void altGrIsNotGuarded() {
        // AltGr is reported as Ctrl+Alt; guarding it would break international character composition,
        // so Alt-down WITH Ctrl-down must NOT be guarded.
        assertFalse(KeyDispatcher.plainAltActive(false, true, true));
    }

    @Test
    void noAltIsNotGuarded() {
        assertFalse(KeyDispatcher.plainAltActive(false, false, false)); // plain key
        assertFalse(KeyDispatcher.plainAltActive(false, false, true)); // Ctrl-only chord
    }

    // --- a focused text field keeps editor-context chords (the Find-bar C-k defect) ---

    @Test
    void aTextFieldKeepsEditorContextChordsButNotCancel() {
        // In a plain text field (not inside a key-owning window) caret/edit chords belong to the field…
        assertTrue(KeyDispatcher.leftToFocusOwner("edit.killLine", false, true));
        assertTrue(KeyDispatcher.leftToFocusOwner("edit.paste", false, true));
        assertTrue(KeyDispatcher.leftToFocusOwner("nav.lineStart", false, true));
        assertTrue(KeyDispatcher.leftToFocusOwner("edit.universalArgument", false, true));
        // …but cancel stays global, so C-g still closes the find bar / palette from inside their fields…
        assertFalse(KeyDispatcher.leftToFocusOwner(KeyDispatcher.CANCEL, false, true));
        // …and so does every non-editor command (find next, palette, tool windows).
        assertFalse(KeyDispatcher.leftToFocusOwner("find.show", false, true));
        assertFalse(KeyDispatcher.leftToFocusOwner("palette.show", false, true));
        assertFalse(KeyDispatcher.leftToFocusOwner(null, false, true));
    }

    @Test
    void aKeyOwningWindowKeepsEveryEditorContextChordIncludingCancel() {
        assertTrue(KeyDispatcher.leftToFocusOwner("nav.lineDown", true, false));
        assertTrue(KeyDispatcher.leftToFocusOwner(KeyDispatcher.CANCEL, true, false));
        assertTrue(KeyDispatcher.leftToFocusOwner(KeyDispatcher.CANCEL, true, true), "owning wins over the field rule");
        assertFalse(KeyDispatcher.leftToFocusOwner("palette.show", true, true));
    }

    @Test
    void theEditorItselfKeepsNothing() {
        assertFalse(KeyDispatcher.leftToFocusOwner("edit.killLine", false, false));
        assertFalse(KeyDispatcher.inTextInput(null));
        assertFalse(KeyDispatcher.inTextInput(new Region()), "a non-text node is not a field");
    }

    // --- AltGr (reported as Ctrl+Alt outside macOS) is typing, not a C-M- chord ---

    @Test
    void altGrTextNeedsTheAltGrKeyAndBothModifiers() {
        assertTrue(KeyDispatcher.altGrText(false, true, true, true));
        // Ctrl+LEFT Alt+letter (US layout, no AltGr key held) stays a chord.
        assertFalse(KeyDispatcher.altGrText(false, true, true, false));
        // A stale AltGr flag never turns a plain Alt or plain Ctrl chord into text.
        assertFalse(KeyDispatcher.altGrText(false, false, true, true));
        assertFalse(KeyDispatcher.altGrText(false, true, false, true));
        // macOS: Option is Meta; its glyphs are handled by the KEY_TYPED rule instead.
        assertFalse(KeyDispatcher.altGrText(true, true, true, true));
    }

    private static final class Recorder {
        final List<String> ran = new ArrayList<>();
        final KeyDispatcher dispatcher;

        Recorder(boolean mac) {
            KeymapManager km = new KeymapManager();
            km.loadNamed("emacs", mac); // C-M-e is nav.endOfDefun
            CommandRegistry registry = new CommandRegistry();
            registry.register(Command.of("nav.endOfDefun", "End of Defun", () -> ran.add("nav.endOfDefun")));
            dispatcher = new KeyDispatcher(registry, km, s -> {}, mac);
        }
    }

    @Test
    void altGrPlusLetterIsLeftToTextInputOnWindows() {
        Recorder r = new Recorder(false);
        // AltGr down: Windows sends a synthetic Ctrl and then the AltGr key itself.
        r.dispatcher.handle(press(KeyCode.CONTROL, false, true, false, false));
        r.dispatcher.handle(press(KeyCode.ALT_GRAPH, false, true, true, false));
        KeyEvent e = press(KeyCode.E, false, true, true, false); // AltGr+E: the euro sign on DE/ES/IT layouts
        r.dispatcher.handle(e);
        assertFalse(e.isConsumed(), "the press must fall through so its KEY_TYPED can type the character");
        assertTrue(r.ran.isEmpty(), "C-M-e (nav.endOfDefun) must not run");
        KeyEvent typed = new KeyEvent(KeyEvent.KEY_TYPED, "€", "", KeyCode.UNDEFINED, false, true, true, false);
        r.dispatcher.handleTyped(typed);
        assertFalse(typed.isConsumed(), "the composed character must reach the focused control");
    }

    @Test
    void controlLeftAltLetterStillDispatchesItsChord() {
        Recorder r = new Recorder(false);
        r.dispatcher.handle(press(KeyCode.CONTROL, false, true, false, false));
        r.dispatcher.handle(press(KeyCode.ALT, false, true, true, false)); // Left Alt, not AltGr
        KeyEvent e = press(KeyCode.E, false, true, true, false);
        r.dispatcher.handle(e);
        assertTrue(e.isConsumed());
        assertEquals(List.of("nav.endOfDefun"), r.ran, "C-M-e on a US layout is unchanged");
    }

    @Test
    void releasingAltGrRestoresControlAltChords() {
        Recorder r = new Recorder(false);
        r.dispatcher.handle(press(KeyCode.ALT_GRAPH, false, true, true, false));
        r.dispatcher.handleReleased(
                new KeyEvent(KeyEvent.KEY_RELEASED, "", "", KeyCode.ALT_GRAPH, false, false, false, false));
        r.dispatcher.handle(press(KeyCode.E, false, true, true, false));
        assertEquals(List.of("nav.endOfDefun"), r.ran);
    }

    @Test
    void aMissedAltGrReleaseDoesNotOutliveTheNextPlainKey() {
        Recorder r = new Recorder(false);
        r.dispatcher.handle(press(KeyCode.ALT_GRAPH, false, true, true, false));
        // The release went to another window. Any key pressed without Alt proves AltGr is no longer held.
        r.dispatcher.handle(press(KeyCode.A, false, false, false, false));
        r.dispatcher.handle(press(KeyCode.E, false, true, true, false));
        assertEquals(List.of("nav.endOfDefun"), r.ran);
    }

    @Test
    void onMacOptionControlChordsAreNeverMistakenForAltGr() {
        Recorder r = new Recorder(true);
        r.dispatcher.handle(press(KeyCode.ALT_GRAPH, false, true, true, false));
        r.dispatcher.handle(press(KeyCode.E, false, true, true, false));
        assertEquals(List.of("nav.endOfDefun"), r.ran);
    }

    // --- a component can claim a bare key over a global binding (the Project tree's F2 = rename file) ---

    private static KeyEvent pressAt(Node target, KeyCode code) {
        return new KeyEvent(target, target, KeyEvent.KEY_PRESSED, "", "", code, false, false, false, false);
    }

    @Test
    void aClaimedKeyIsLeftToItsComponentEvenWhenBoundGlobally() {
        KeymapManager km = new KeymapManager();
        km.loadNamed("vscode", false); // F2 is lsp.rename — a global, non-editor-context command
        assertEquals("lsp.rename", km.commandFor("f2"));
        List<String> ran = new ArrayList<>();
        CommandRegistry registry = new CommandRegistry();
        registry.register(Command.of("lsp.rename", "Rename Symbol", () -> ran.add("lsp.rename")));
        KeyDispatcher d = new KeyDispatcher(registry, km, s -> {}, false);

        Region tree = new Region();
        tree.getProperties().put(KeyDispatcher.CLAIMED_KEYS, Set.of("f2", "delete"));
        Region cell = new Region();
        Pane holder = new Pane(cell);
        tree.getProperties().put("holder", holder); // unrelated properties do not confuse the lookup

        KeyEvent inTree = pressAt(tree, KeyCode.F2);
        d.handle(inTree);
        assertFalse(inTree.isConsumed(), "F2 in the tree is the tree's key");
        assertTrue(ran.isEmpty(), "…so the global lsp.rename must not run");

        KeyEvent elsewhere = pressAt(cell, KeyCode.F2); // a node with no claiming ancestor
        d.handle(elsewhere);
        assertTrue(elsewhere.isConsumed());
        assertEquals(List.of("lsp.rename"), ran, "everywhere else F2 is still the keymap's command");
    }

    @Test
    void aClaimOnlyCoversTheKeysItNames() {
        KeymapManager km = new KeymapManager();
        km.loadNamed("vscode", false);
        List<String> ran = new ArrayList<>();
        CommandRegistry registry = new CommandRegistry();
        registry.register(Command.of("palette.show", "Palette", () -> ran.add("palette.show")));
        KeyDispatcher d = new KeyDispatcher(registry, km, s -> {}, false);
        Region tree = new Region();
        tree.getProperties().put(KeyDispatcher.CLAIMED_KEYS, Set.of("delete"));
        d.handle(pressAt(tree, KeyCode.F1)); // F1 = palette.show in the VS Code keymap, not claimed
        assertEquals(List.of("palette.show"), ran);
    }

    /**
     * A key-owning window keeps the caret chords it handles as keys, but a command it declared it runs itself
     * arrives from a one-key chord too: Ctrl+G is nav.goToLine in the VS Code keymap, and a Project Map card runs
     * Go to Line on its own text.
     */
    @Test
    void aKeyOwningWindowRunsTheEditorContextCommandsItDeclaresFromOneKey() {
        KeymapManager km = new KeymapManager();
        km.loadNamed("emacs", false); // C-n is nav.lineDown, C-M-a is nav.beginningOfDefun
        km.applyOverrides(Map.of("C-g", "nav.goToLine"));
        List<String> ran = new ArrayList<>();
        List<String> asked = new ArrayList<>();
        List<String> own = new ArrayList<>();
        CommandRegistry registry = new CommandRegistry();
        for (String id : List.of("nav.goToLine", "nav.lineDown", "nav.beginningOfDefun")) {
            registry.register(Command.of(id, id, () -> ran.add(id)));
        }
        KeyDispatcher d = new KeyDispatcher(registry, km, s -> {}, false);

        Region text = new Region();
        Pane card = new Pane(text);
        card.getProperties().put("editora.ownsKeys", Boolean.TRUE);
        card.getProperties().put(KeyDispatcher.HANDLED_COMMANDS, (Predicate<String>) id -> {
            asked.add(id);
            return "nav.goToLine".equals(id) && own.add(id);
        });

        KeyEvent goToLine =
                new KeyEvent(text, text, KeyEvent.KEY_PRESSED, "", "", KeyCode.G, false, true, false, false);
        d.handle(goToLine);
        assertEquals(List.of("nav.goToLine"), own, "the window's own Go to Line ran");
        assertTrue(goToLine.isConsumed(), "…so the key is spent");
        KeyEvent paired = typed("", false);
        d.handleTyped(paired);
        assertTrue(paired.isConsumed(), "and its KEY_TYPED with it");

        KeyEvent down = new KeyEvent(text, text, KeyEvent.KEY_PRESSED, "", "", KeyCode.N, false, true, false, false);
        d.handle(down);
        assertFalse(down.isConsumed(), "C-n is not a command the window runs: the key is still left to it");
        assertEquals(List.of("nav.goToLine", "nav.lineDown"), asked);

        KeyEvent defun = new KeyEvent(text, text, KeyEvent.KEY_PRESSED, "", "", KeyCode.A, false, true, true, false);
        d.handle(defun);
        assertFalse(defun.isConsumed(), "nor is C-M-a here");
        assertTrue(ran.isEmpty(), "and no editor-context command ran on the document behind the window");

        // A key the window claimed stays a key, even bound to a command the window runs.
        card.getProperties().put(KeyDispatcher.CLAIMED_KEYS, Set.of("C-g"));
        KeyEvent claimed = new KeyEvent(text, text, KeyEvent.KEY_PRESSED, "", "", KeyCode.G, false, true, false, false);
        d.handle(claimed);
        assertFalse(claimed.isConsumed());
        assertEquals(List.of("nav.goToLine"), own, "not run a second time");

        Region elsewhere = new Region(); // owns no keys
        d.handle(
                new KeyEvent(elsewhere, elsewhere, KeyEvent.KEY_PRESSED, "", "", KeyCode.G, false, true, false, false));
        assertEquals(List.of("nav.goToLine"), ran, "outside the window the key is the keymap's command");
    }

    @Test
    void onlyAKeyOwningWindowIsOfferedItsOwnEditorContextCommandsAndNeverFromATextField() {
        assertTrue(KeyDispatcher.runsOwnCommand("nav.goToLine", true, false));
        assertFalse(KeyDispatcher.runsOwnCommand("nav.goToLine", true, true), "a field in the window edits itself");
        assertFalse(KeyDispatcher.runsOwnCommand("nav.goToLine", false, true), "a bare text field");
        assertFalse(KeyDispatcher.runsOwnCommand("nav.goToLine", false, false), "the editor: dispatched as usual");
        assertFalse(KeyDispatcher.runsOwnCommand("file.save", true, false), "a global command is asked further down");
        assertFalse(KeyDispatcher.runsOwnCommand(null, true, false));
    }

    /** A transient list over the editor takes a chord only while the keymap binds it to the command it stands in for. */
    @Test
    void ownedChordsYieldOnlyTheNamedChordBoundToTheNamedCommand() {
        var chords = Map.of("C-n", "nav.lineDown", "C-g", "edit.cancel");
        assertTrue(KeyDispatcher.chordOwned(chords, "C-n", "nav.lineDown"));
        assertTrue(KeyDispatcher.chordOwned(chords, "C-g", "edit.cancel"));
        assertFalse(KeyDispatcher.chordOwned(chords, "C-a", "nav.lineStart"), "every other chord stays on the keymap");
        assertFalse(KeyDispatcher.chordOwned(chords, "C-g", "nav.goToLine"), "same chord, another keymap's meaning");
        assertFalse(KeyDispatcher.chordOwned(chords, "C-n", null));
        assertFalse(KeyDispatcher.chordOwned(null, "C-n", "nav.lineDown"));
        assertFalse(KeyDispatcher.chordOwned(Boolean.TRUE, "C-n", "nav.lineDown"));
    }
}

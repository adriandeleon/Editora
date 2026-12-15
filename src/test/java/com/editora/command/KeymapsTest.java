package com.editora.command;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.TreeSet;

import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;

import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

/**
 * Guards the bundled keymaps without a GUI: every keymap (incl. the macOS {@code .mac} variants) must
 * parse, reference only real command ids (cross-checked against the {@code command.<id>} i18n keys, the
 * registry-independent source of truth), use canonically-ordered chord tokens, and — for each GUI keymap
 * — bind the same command-id set on both platforms so no accelerator is silently dropped on one OS.
 */
class KeymapsTest {

    /**
     * Strict about duplicate keys: a chord listed twice in one file binds only its last command, so the
     * earlier entry is dead and every catalog generated from the file shows a key that does nothing.
     */
    private static final ObjectMapper MAPPER = new ObjectMapper().enable(JsonParser.Feature.STRICT_DUPLICATE_DETECTION);

    /** Base + macOS-overlay file suffixes for the GUI keymaps (Emacs is single-file). */
    private static final List<String> GUI = List.of("cua", "sublime", "vscode", "intellij");

    /** Modifier prefixes in the exact order {@code KeyDispatcher.chord()} emits them. */
    private static final String[] MOD_ORDER = {"C-", "M-", "Cmd-", "S-"};

    private static Map<String, String> load(String resource) {
        try (InputStream in = KeymapsTest.class.getResourceAsStream(resource)) {
            assertNotNull(in, "missing keymap resource: " + resource);
            return MAPPER.readValue(in, new TypeReference<Map<String, String>>() {});
        } catch (Exception e) {
            throw new RuntimeException("failed to read " + resource, e);
        }
    }

    /** The command ids the app actually defines, derived from the {@code command.*} i18n keys. */
    private static Set<String> validCommandIds() {
        Properties props = new Properties();
        try (InputStream in = KeymapsTest.class.getResourceAsStream("/com/editora/i18n/messages.properties")) {
            assertNotNull(in, "missing base messages.properties");
            props.load(new InputStreamReader(in, StandardCharsets.UTF_8));
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
        Set<String> ids = new HashSet<>();
        for (String key : props.stringPropertyNames()) {
            if (key.startsWith("command.")) {
                ids.add(key.substring("command.".length()));
            }
        }
        assertFalse(ids.isEmpty(), "no command.* i18n keys found");
        return ids;
    }

    private static List<String> allKeymapResources() {
        List<String> r = new ArrayList<>();
        r.add("/com/editora/keymaps/emacs.json");
        for (String id : GUI) {
            r.add("/com/editora/keymaps/" + id + ".json");
            r.add("/com/editora/keymaps/" + id + ".mac.json");
        }
        return r;
    }

    @Test
    void emacsToolWindowSizingBindingsStayOnTheirRequestedChords() {
        Map<String, String> emacs = load("/com/editora/keymaps/emacs.json");
        assertEquals("view.closeFocusedToolWindow", emacs.get("C-x 0"));
        assertEquals("view.resizeBottomToolWindow", emacs.get("C-x S-6"));
        assertEquals("view.resizeHorizontalToolWindowGreater", emacs.get("C-x S-."));
        assertEquals("view.resizeHorizontalToolWindowLess", emacs.get("C-x S-,"));
        assertEquals("view.maximizeToolWindow", emacs.get("C-x f"));
        assertFalse(emacs.containsKey("C-x S-f"));
    }

    /**
     * Chords are matched on the key code plus Shift, so a binding on US punctuation is unreachable where
     * that character sits elsewhere: on ES/DE/IT/PT keyboards "/" is Shift+7, which made {@code C-/} — the
     * Emacs keymap's only undo — impossible to type. Essential commands keep a layout-independent alias.
     */
    @Test
    void emacsUndoAndRedoHaveLayoutIndependentAliases() {
        KeymapManager km = new KeymapManager();
        km.loadNamed("emacs", false);
        assertEquals("edit.undo", km.commandFor("C-/"), "the original binding stays");
        assertEquals("edit.undo", km.commandFor("C-x u"));
        assertEquals("edit.undo", km.commandFor("C-S--"), "C-_ : Shift+minus is the underscore on every one");
        assertEquals("edit.undo", km.commandFor("C-S-7"), "what Ctrl+/ physically is where / is Shift+7");
        assertEquals("edit.redo", km.commandFor("C-M-S--"), "C-M-_");
        // The aliases must not shadow, or be shadowed by, a longer sequence.
        for (String alias : List.of("C-x u", "C-S--", "C-S-7", "C-M-S--")) {
            assertFalse(km.isPrefix(alias), alias + " must not also be a prefix");
        }
        assertTrue(km.isPrefix("C-x"), "C-x u continues the existing C-x prefix");
        assertEquals("edit.upcaseRegion", km.commandFor("C-x C-u"), "C-x u does not disturb C-x C-u");
        assertEquals("view.textZoomOut", km.commandFor("C--"), "C-_ does not disturb C-- (zoom out)");
    }

    /** Every keymap reaches the main LSP actions; CUA had none bound at all. */
    @Test
    void everyKeymapBindsTheMainLanguageServerActions() {
        Map<String, String> cua = load("/com/editora/keymaps/cua.json");
        assertEquals("lsp.rename", cua.get("f2"));
        assertEquals("lsp.gotoDefinition", cua.get("f12"));
        assertEquals("lsp.codeActions", cua.get("C-."));
        assertEquals("lsp.formatDocument", cua.get("M-S-f"));
        assertEquals(
                "lsp.codeActions", load("/com/editora/keymaps/cua.mac.json").get("Cmd-."));
        assertEquals(
                "lsp.formatDocument", load("/com/editora/keymaps/vscode.json").get("M-S-f"));
        assertEquals("lsp.gotoSymbol", load("/com/editora/keymaps/sublime.json").get("C-S-r"));
        assertEquals(
                "lsp.gotoSymbol", load("/com/editora/keymaps/sublime.mac.json").get("Cmd-S-r"));
        assertEquals("lsp.gotoSymbol", load("/com/editora/keymaps/emacs.json").get("M-g s"));
        for (String id : GUI) {
            KeymapManager km = new KeymapManager();
            km.loadNamed(id, false);
            for (String command :
                    List.of("lsp.rename", "lsp.codeActions", "lsp.gotoDefinition", "lsp.formatDocument")) {
                assertTrue(km.bindings().containsValue(command), id + " binds " + command);
            }
        }
    }

    @Test
    void guiKeymapsCanToggleCommentWithoutUsPunctuation() {
        for (String id : GUI) {
            Map<String, String> base = load("/com/editora/keymaps/" + id + ".json");
            assertEquals("edit.toggleComment", base.get("C-/"), id);
            assertEquals("edit.toggleComment", base.get("C-S-7"), id + ": Ctrl+/ where / is Shift+7");
            assertEquals("edit.toggleComment", base.get("C-divide"), id + ": the numpad slash");
            Map<String, String> mac = load("/com/editora/keymaps/" + id + ".mac.json");
            assertEquals("edit.toggleComment", mac.get("Cmd-S-7"), id + ".mac");
            assertEquals("edit.toggleComment", mac.get("Cmd-divide"), id + ".mac");
            // Undo and redo in these keymaps are letter chords, which every layout can type.
            for (Map<String, String> map : List.of(base, mac)) {
                for (String command : List.of("edit.undo", "edit.redo")) {
                    assertTrue(
                            map.entrySet().stream()
                                    .anyMatch(e -> e.getValue().equals(command)
                                            && e.getKey().matches("(C-|M-|Cmd-|S-)*[a-z]")),
                            id + ": " + command + " needs a letter chord");
                }
            }
        }
    }

    @Test
    void theNumpadSlashTokenIsWhatTheDispatcherEmits() {
        assertEquals(
                "C-divide",
                KeyDispatcher.chord(
                        new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.DIVIDE, false, true, false, false)));
        assertEquals(
                "C-S-7",
                KeyDispatcher.chord(
                        new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.DIGIT7, true, true, false, false)));
        assertEquals(
                "C-S--",
                KeyDispatcher.chord(
                        new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.MINUS, true, true, false, false)));
    }

    @Test
    void noKeymapListsTheSameChordTwice() {
        for (String resource : allKeymapResources()) {
            load(resource); // MAPPER rejects a duplicate key with the chord and line in the message
        }
    }

    @Test
    void everyKeymapParsesAndBindsOnlyRealCommandIds() {
        Set<String> valid = validCommandIds();
        for (String resource : allKeymapResources()) {
            Map<String, String> map = load(resource);
            assertFalse(map.isEmpty(), resource + " is empty");
            map.forEach((chord, id) -> {
                assertFalse(id == null || id.isBlank(), resource + ": blank command id for " + chord);
                assertTrue(valid.contains(id), resource + ": unknown command id '" + id + "' (chord " + chord + ")");
            });
        }
    }

    @Test
    void chordTokensAreCanonicallyOrdered() {
        for (String resource : allKeymapResources()) {
            for (String sequence : load(resource).keySet()) {
                for (String token : sequence.split(" ")) {
                    assertFalse(token.isBlank(), resource + ": empty token in '" + sequence + "'");
                    String rest = token;
                    for (String mod : MOD_ORDER) {
                        if (rest.startsWith(mod)) {
                            rest = rest.substring(mod.length());
                        }
                    }
                    // After consuming modifiers in canonical order, no stray/out-of-order modifier may remain.
                    for (String mod : MOD_ORDER) {
                        if (rest.startsWith(mod)) {
                            fail(resource + ": token '" + token + "' has out-of-order/duplicate modifier; "
                                    + "expected order C- M- Cmd- S-");
                        }
                    }
                    assertFalse(rest.isEmpty(), resource + ": token '" + token + "' has no key");
                }
            }
        }
    }

    /**
     * Every token's key-part must be something {@code KeyDispatcher.chord()} can actually emit — else the
     * binding is dead (nothing ever produces that token). {@code chord()} lowercases letters and expresses
     * Shift as a separate {@code S-} prefix, so a bare uppercase letter (e.g. {@code "L"}, should be
     * {@code "S-l"}) or a shifted-punctuation glyph (e.g. {@code "?"}, should be {@code "S-/"}) is never
     * produced. Guards the {@code M-?}/{@code M-g L} class of dead binding.
     */
    @Test
    void everyChordKeyPartIsProducibleByTheDispatcher() {
        String shiftGlyphs = "?!@#$%^&*()_+{}|:\"<>~";
        // Every key name chord() can emit: a token naming any other key ("C-S-period" for "C-S-.") never fires.
        Set<String> names = new TreeSet<>();
        for (KeyCode code : KeyCode.values()) {
            names.add(KeyDispatcher.keyName(code));
        }
        for (String resource : allKeymapResources()) {
            for (String sequence : load(resource).keySet()) {
                for (String token : sequence.split(" ")) {
                    String key = token;
                    for (String mod : MOD_ORDER) {
                        if (key.startsWith(mod)) {
                            key = key.substring(mod.length());
                        }
                    }
                    assertTrue(
                            names.contains(key)
                                    || key.length() == 1 && Character.isUpperCase(key.charAt(0))
                                    || key.length() == 1 && shiftGlyphs.indexOf(key.charAt(0)) >= 0,
                            resource + ": token '" + token + "' names key '" + key + "', which chord() never emits");
                    if (key.length() == 1) {
                        char c = key.charAt(0);
                        assertFalse(
                                c >= 'A' && c <= 'Z',
                                resource + ": token '" + token + "' uses uppercase '" + c
                                        + "' — chord() lowercases letters; use S-" + Character.toLowerCase(c));
                        assertFalse(
                                shiftGlyphs.indexOf(c) >= 0,
                                resource + ": token '" + token + "' uses shift-glyph '" + c
                                        + "' which chord() never emits (use S-<unshifted key>)");
                    }
                }
            }
        }
    }

    @Test
    void guiKeymapsBindSameCommandSetOnBothPlatforms() {
        for (String id : GUI) {
            Set<String> base =
                    new TreeSet<>(load("/com/editora/keymaps/" + id + ".json").values());
            Set<String> mac = new TreeSet<>(
                    load("/com/editora/keymaps/" + id + ".mac.json").values());
            assertTrue(
                    base.equals(mac),
                    id + ": base vs .mac command-id set drift\n  base-only=" + minus(base, mac) + "\n  mac-only="
                            + minus(mac, base));
        }
    }

    /**
     * Git chords are the ones each editor's users already know, and only those: Emacs' {@code vc} prefix
     * ({@code C-x v …}) and IntelliJ's commit / push / update / branches. VS Code, Sublime Text and plain CUA
     * define no chord for push, pull, fetch or switching branch, so none is invented for them.
     */
    @Test
    void gitChordsFollowEachEditorsOwnConvention() {
        Map<String, String> emacs = load("/com/editora/keymaps/emacs.json");
        assertEquals("git.commit", emacs.get("C-x v v")); // vc-next-action
        assertEquals("git.push", emacs.get("C-x v S-p")); // vc-push (C-x v P)
        assertEquals("git.pull", emacs.get("C-x v S-=")); // vc-update (C-x v +)
        assertEquals("git.switchBranch", emacs.get("C-x v b s")); // vc-switch-branch
        assertEquals("git.newBranch", emacs.get("C-x v b c")); // vc-create-branch
        assertEquals("git.fileHistory", emacs.get("C-x v l")); // vc-print-log
        assertEquals("tool.gitLog", emacs.get("C-x v S-l")); // vc-print-root-log (C-x v L)
        assertEquals("git.toggleBlame", emacs.get("C-x v g")); // vc-annotate
        assertEquals("diff.vsHead", emacs.get("C-x v ="));

        Map<String, String> idea = load("/com/editora/keymaps/intellij.json");
        assertEquals("tool.commit", idea.get("C-k"));
        assertEquals("git.push", idea.get("C-S-k"));
        assertEquals("git.pull", idea.get("C-t")); // Update Project
        assertEquals("git.switchBranch", idea.get("C-S-back-quote")); // Branches…
        Map<String, String> ideaMac = load("/com/editora/keymaps/intellij.mac.json");
        assertEquals("tool.commit", ideaMac.get("Cmd-k"));
        assertEquals("git.push", ideaMac.get("Cmd-S-k"));
        assertEquals("git.pull", ideaMac.get("Cmd-t"));
        assertEquals("git.switchBranch", ideaMac.get("C-S-back-quote"));
        // IntelliJ's macOS Generate is ⌘N in the editor; New File moves to ⌃⌘N
        assertEquals("lsp.generate", ideaMac.get("Cmd-n"));
        assertEquals("file.new", ideaMac.get("C-Cmd-n"));
        assertEquals("nav.back", ideaMac.get("Cmd-["));
        // Insert Live Template's chord gives Insert Snippet its own key back
        assertEquals("snippets.insert", ideaMac.get("Cmd-j"));
        assertEquals(
                "snippets.insert", load("/com/editora/keymaps/intellij.json").get("C-j"));

        for (String id : List.of("cua", "sublime", "vscode")) {
            for (String suffix : List.of(".json", ".mac.json")) {
                Map<String, String> map = load("/com/editora/keymaps/" + id + suffix);
                for (String command : List.of("git.push", "git.pull", "git.fetch", "git.switchBranch")) {
                    assertFalse(map.containsValue(command), id + suffix + " invents a chord for " + command);
                }
            }
        }
    }

    /** A chord may not also be the prefix of a longer one — the longer binding could never be typed. */
    @Test
    void noChordIsAPrefixOfAnother() {
        for (String resource : allKeymapResources()) {
            Set<String> chords = load(resource).keySet();
            for (String chord : chords) {
                for (String other : chords) {
                    assertFalse(
                            other.startsWith(chord + " "),
                            resource + ": '" + chord + "' is bound and is also the prefix of '" + other + "'");
                }
            }
        }
    }

    @Test
    void applyOverridesBlankValueUnbinds() {
        KeymapManager km = new KeymapManager();
        km.loadNamed("emacs", false);
        assertTrue(km.commandFor("C-x C-s") != null, "precondition: emacs binds C-x C-s");
        km.applyOverrides(Map.of("C-x C-s", KeymapManager.UNBIND));
        assertTrue(km.commandFor("C-x C-s") == null, "blank override should unbind the chord");
        km.applyOverrides(Map.of("Cmd-s", "file.save"));
        assertTrue("file.save".equals(km.commandFor("Cmd-s")), "non-blank override should bind");
    }

    @Test
    void availableRegistryResolvesToLoadableKeymaps() {
        // Every advertised keymap id must load on both platform paths (mac path falls back to the base file).
        for (String id : KeymapManager.AVAILABLE.keySet()) {
            KeymapManager win = new KeymapManager();
            win.loadNamed(id, false);
            assertFalse(win.bindings().isEmpty(), id + ": empty on non-mac");
            KeymapManager mac = new KeymapManager();
            mac.loadNamed(id, true);
            assertFalse(mac.bindings().isEmpty(), id + ": empty on mac");
        }
    }

    private static Set<String> minus(Set<String> a, Set<String> b) {
        Set<String> r = new TreeSet<>(a);
        r.removeAll(b);
        return r;
    }

    /**
     * Both histories of a file have a chord in every bundled keymap, not only in Emacs: Local History's tool
     * window and Git's history of the file. No editor ships a default for either, so the GUI keymaps share one
     * mnemonic pair (H for history, one more modifier for Git's) that none of them uses for anything else.
     */
    @Test
    void everyKeymapBindsBothHistoriesOfAFile() {
        Map<String, String> emacs = load("/com/editora/keymaps/emacs.json");
        assertEquals("tool.fileHistory", emacs.get("M-g l"));
        assertEquals("git.fileHistory", emacs.get("C-x v l"));
        for (String id : GUI) {
            Map<String, String> base = load("/com/editora/keymaps/" + id + ".json");
            assertEquals("tool.fileHistory", base.get("M-S-h"), id);
            assertEquals("git.fileHistory", base.get("C-M-S-h"), id);
            Map<String, String> mac = load("/com/editora/keymaps/" + id + ".mac.json");
            assertEquals("tool.fileHistory", mac.get("C-Cmd-h"), id + ".mac");
            assertEquals("git.fileHistory", mac.get("C-Cmd-S-h"), id + ".mac");
        }
        for (String resource : allKeymapResources()) {
            Map<String, String> map = load(resource);
            for (String command : List.of("tool.fileHistory", "git.fileHistory")) {
                assertEquals(
                        1,
                        map.values().stream().filter(command::equals).count(),
                        resource + " binds " + command + " exactly once");
            }
        }
    }

    /**
     * Review C8: the CUA and Sublime keymaps had no debugging key at all. They now carry VS Code's F-keys (F11 is
     * Step Into while paused and Full Screen otherwise, as in VS Code), and every GUI keymap has the core set.
     */
    @Test
    void everyGuiKeymapCanStartStepAndToggleABreakpoint() {
        for (String id : List.of("cua", "sublime", "vscode")) {
            for (String variant : List.of(".json", ".mac.json")) {
                Map<String, String> km = load("/com/editora/keymaps/" + id + variant);
                assertEquals("debug.start", km.get("f5"), id + variant);
                assertEquals("debug.stop", km.get("S-f5"), id + variant);
                assertEquals("debug.toggleBreakpoint", km.get("f9"), id + variant);
                assertEquals("debug.stepOver", km.get("f10"), id + variant);
                assertEquals("debug.stepOut", km.get("S-f11"), id + variant);
                assertTrue(km.get("f11").startsWith("debug.stepInto"), id + variant);
            }
        }
        assertEquals(
                "debug.stepIntoOrFullScreen",
                load("/com/editora/keymaps/cua.json").get("f11"));
        assertEquals(
                "window.fullScreen", load("/com/editora/keymaps/cua.json").get("C-M-f"), "full screen keeps a key");
        assertEquals("debug.pause", load("/com/editora/keymaps/vscode.json").get("f6"));
        assertEquals("debug.restart", load("/com/editora/keymaps/intellij.json").get("C-f5"));
        assertEquals(
                "debug.evaluate", load("/com/editora/keymaps/intellij.json").get("M-f8"));
        assertEquals("debug.restart", load("/com/editora/keymaps/emacs.json").get("C-c C-d r"));
    }

    /**
     * The "IntelliJ IDEA" keymap binds IntelliJ's own Java chords (its {@code $default.xml}), the keys an IntelliJ
     * user tries first: Alt+Enter was dead, F2 renamed and Alt+Insert made a new file.
     */
    @org.junit.jupiter.api.Test
    void theIntelliJKeymapHasIntelliJsJavaChords() {
        KeymapManager km = new KeymapManager();
        km.loadNamed("intellij", false);
        Map<String, String> expected = new LinkedHashMap<>();
        expected.put("M-enter", "lsp.codeActions");
        expected.put("S-f6", "lsp.rename");
        expected.put("f2", "lsp.nextProblem");
        expected.put("S-f2", "lsp.previousProblem");
        expected.put("M-insert", "lsp.generate");
        expected.put("C-M-l", "lsp.formatDocument");
        expected.put("C-M-o", "lsp.organizeImports");
        expected.put("C-n", "lsp.gotoSymbol");
        expected.put("C-M-b", "lsp.gotoImplementation");
        expected.put("C-h", "lsp.typeHierarchy");
        expected.put("C-M-h", "lsp.callHierarchy");
        expected.put("C-p", "lsp.signatureHelp");
        expected.put("C-M-left", "nav.back");
        expected.put("C-M-v", "lsp.extractVariable");
        expected.put("C-M-m", "lsp.extractMethod");
        expected.put("f6", "lsp.move");
        expected.put("C-f6", "lsp.changeSignature");
        expected.put("C-M-S-t", "lsp.refactorThis");
        expected.forEach((chord, command) ->
                Assertions.assertEquals(command, km.commandFor(chord), "IntelliJ binds " + chord + " to " + command));
    }

    /** Back and Forward have a chord in every keymap, so Go to Definition has a way back (E2). */
    @org.junit.jupiter.api.Test
    void backAndForwardAreBoundEverywhere() {
        for (String name : List.of("emacs", "cua", "vscode", "intellij", "sublime")) {
            for (boolean mac : new boolean[] {false, true}) {
                KeymapManager km = new KeymapManager();
                km.loadNamed(name, mac);
                Assertions.assertNotNull(km.chordFor("nav.back"), name + (mac ? " mac" : ""));
                Assertions.assertNotNull(km.chordFor("nav.forward"), name + (mac ? " mac" : ""));
            }
        }
    }

    /** VS Code formats a document with Shift+Alt+F (Shift+Option+F on macOS); its keymap used to have no chord (XML C16). */
    @org.junit.jupiter.api.Test
    void vsCodeFormatsWithShiftAltF() {
        for (boolean mac : new boolean[] {false, true}) {
            KeymapManager km = new KeymapManager();
            km.loadNamed("vscode", mac);
            Assertions.assertEquals("lsp.formatDocument", km.commandFor("M-S-f"), "vscode" + (mac ? " mac" : ""));
        }
    }

    /**
     * VS Code's Organize Imports (Shift+Alt+O) and Trigger Parameter Hints (Ctrl+Shift+Space, Shift+Cmd+Space on macOS),
     * and Ctrl+Space completion in CUA, which had none.
     */
    @org.junit.jupiter.api.Test
    void vsCodeOrganizesImportsAndShowsParameterHintsAndCuaCompletes() {
        for (boolean mac : new boolean[] {false, true}) {
            KeymapManager km = new KeymapManager();
            km.loadNamed("vscode", mac);
            Assertions.assertEquals("lsp.organizeImports", km.commandFor("M-S-o"));
            Assertions.assertEquals("lsp.signatureHelp", km.commandFor(mac ? "Cmd-S-space" : "C-S-space"));
            KeymapManager cua = new KeymapManager();
            cua.loadNamed("cua", mac);
            Assertions.assertEquals("edit.completion", cua.commandFor("C-space"));
        }
    }

    /**
     * Every keymap binds a command for the next region of the window and one for the previous: with several
     * panels open, Tab alone walks every control of each before it reaches the next.
     */
    @Test
    void everyKeymapBindsTheNextAndThePreviousRegion() {
        for (String resource : allKeymapResources()) {
            Collection<String> commands = load(resource).values();
            assertTrue(commands.contains("window.other"), resource + " binds window.other");
            assertTrue(commands.contains("window.otherReverse"), resource + " binds window.otherReverse");
        }
    }

    /** The ADE's commands that every keymap gives a key (docs/ade-ui-design.md, "Keyboard"). */
    private static List<String> adeCommands() {
        List<String> ids = new ArrayList<>(List.of(
                "tool.adeDiff",
                "tool.adePlan",
                "tool.adeTerminal",
                "tool.adeFiles",
                "tool.adeRunTest",
                "tool.adeProblems",
                "tool.adePr",
                "tool.adePreview",
                "tool.adeHistory",
                "tool.adeGit",
                "ade.nextWaiting",
                "agent.permission.allow",
                "agent.permission.allowAlways",
                "agent.permission.reject",
                "ade.toggleUnread",
                "ade.togglePin",
                "ade.archiveSession",
                "ade.toggleSplit",
                "agent.selectMode",
                "ade.cycleMode"));
        for (int n = 1; n <= 9; n++) {
            ids.add("ade.goToSession" + n);
        }
        return ids;
    }

    /**
     * Every keymap binds the ADE's commands: the side panes, the next session waiting on you, the permission answers,
     * the session actions and Ctrl+1…9. One chord each, so a press means one thing.
     */
    @Test
    void everyKeymapBindsTheAdeCommands() {
        for (String resource : allKeymapResources()) {
            Map<String, String> map = load(resource);
            for (String id : adeCommands()) {
                long chords = map.values().stream().filter(id::equals).count();
                assertEquals(1, chords, resource + " binds " + id + " " + chords + " times");
            }
        }
    }

    /**
     * Linux re-check 2026-12-10 (N4): in a text field (the ADE composer) GTK's input method takes Ctrl+Shift+U for
     * Unicode entry, so New session never fired there. Every non-Mac keymap keeps Ctrl+Shift+U and adds a second chord
     * the input method leaves alone, listed first so menus and tooltips show it; ⇧⌘U has no such clash on macOS.
     */
    @Test
    void newSessionHasAChordTheLinuxInputMethodDoesNotTake() {
        Map<String, String> second = Map.of(
                "cua", "C-S-n",
                "emacs", "C-S-n",
                "sublime", "C-S-n",
                "vscode", "C-S-n",
                "intellij", "C-M-j"); // C-S-n is Go to File there
        second.forEach((keymap, chord) -> {
            String resource = "/com/editora/keymaps/" + keymap + ".json";
            Map<String, String> map = load(resource);
            assertEquals("agent.newSession", map.get(chord), resource + " " + chord);
            assertEquals("agent.newSession", map.get("C-S-u"), resource + " keeps C-S-u");
            String first = map.entrySet().stream()
                    .filter(e -> e.getValue().equals("agent.newSession"))
                    .findFirst()
                    .orElseThrow()
                    .getKey();
            assertEquals(chord, first, resource + ": the chord a menu shows");
        });
        for (String keymap : GUI) {
            Map<String, String> mac = load("/com/editora/keymaps/" + keymap + ".mac.json");
            assertEquals(
                    List.of("Cmd-S-u"),
                    mac.entrySet().stream()
                            .filter(e -> e.getValue().equals("agent.newSession"))
                            .map(Map.Entry::getKey)
                            .toList(),
                    keymap + ".mac.json is unchanged");
        }
    }

    /** The ADE's chords are the design's: Ctrl+Alt (⌘⌥ on macOS) plus a key, and Ctrl+1…9 (⌘1…9). */
    @Test
    void theAdeChordsAreTheDesignsOnEachPlatform() {
        Map<String, String> cua = load("/com/editora/keymaps/cua.json");
        // ADE UI/UX review 2026-12-11, W19/W20: Diff 1, Plan 2, Terminal 3, Files 4, Run 5, Problems 6, PR 7,
        // Preview 8, History 9 (docs/ade-history.md), Git 0: the stripe's order; Tasks is the Plan pane's now and has
        // no
        // key of its own.
        List<String> panes = List.of(
                "tool.adeDiff",
                "tool.adePlan",
                "tool.adeTerminal",
                "tool.adeFiles",
                "tool.adeRunTest",
                "tool.adeProblems",
                "tool.adePr",
                "tool.adePreview",
                "tool.adeHistory",
                "tool.adeGit");
        Map<String, String> cuaMac = load("/com/editora/keymaps/cua.mac.json");
        for (int n = 1; n <= panes.size(); n++) {
            String digit = String.valueOf(n % 10); // the tenth pane is on 0, the key after 9
            assertEquals(panes.get(n - 1), cua.get("C-M-" + digit), "C-M-" + digit);
            assertEquals(panes.get(n - 1), cuaMac.get("M-Cmd-" + digit), "M-Cmd-" + digit);
        }
        assertEquals(10, panes.size(), "a pane past the tenth has no digit left");
        for (String resource : allKeymapResources()) {
            assertFalse(load(resource).containsValue("tool.adeTasks"), resource + ": Tasks is no pane of its own");
        }
        assertEquals("ade.nextWaiting", cua.get("C-M-w"));
        assertEquals("agent.permission.allow", cua.get("C-M-y"));
        assertEquals("agent.permission.allowAlways", cua.get("C-M-S-y"));
        assertEquals("agent.permission.reject", cua.get("C-M-x"));
        assertEquals("ade.toggleSplit", cua.get("C-M-\\"), "the split view (M6 S8)");
        assertEquals("ade.goToSession1", cua.get("C-1"));
        assertEquals("ade.goToSession9", cua.get("C-9"));
        assertEquals("edit.toggleComment", cua.get("C-/"), "Ctrl+/ lists the keys in the ADE (AdeController)");
        Map<String, String> mac = load("/com/editora/keymaps/cua.mac.json");
        assertEquals("ade.nextWaiting", mac.get("M-Cmd-w"));
        assertEquals("ade.goToSession3", mac.get("Cmd-3"));
        assertEquals("ade.toggleSplit", mac.get("M-Cmd-\\"));
        // IntelliJ's ⌘1…9 are its tool windows: the sessions take ⌃1…9 there.
        Map<String, String> ideaMac = load("/com/editora/keymaps/intellij.mac.json");
        assertEquals("tool.project", ideaMac.get("Cmd-1"));
        assertEquals("ade.goToSession1", ideaMac.get("C-1"));
        Map<String, String> emacs = load("/com/editora/keymaps/emacs.json");
        assertEquals("edit.toggleComment", emacs.get("M-;"), "M-; lists the keys in the ADE (AdeController)");
        // C-h stays free in Emacs: the pickers' own "docs" key (PickerKeys.freeChord) falls back to F1 otherwise.
        assertTrue(
                emacs.keySet().stream().noneMatch(chord -> chord.equals("C-h") || chord.startsWith("C-h ")),
                "no Emacs binding takes C-h");
        assertEquals("ade.nextWaiting", emacs.get("C-M-w"));
        assertEquals("ade.toggleSplit", emacs.get("C-M-\\"));
    }

    /**
     * The mode commands (docs/ade-sessions.md, "Mode and model"): Choose Mode on Ctrl+Alt+. and Next Mode on
     * Ctrl+Alt+Shift+M (⌘⌥. and ⌘⌥⇧M), the same in every keymap. Not Shift+Tab, Claude Code's own key: that moves the
     * focus back (ACC-06). Each chord is taken by nothing else, and no other binding starts with it.
     */
    @Test
    void theModeCommandsHaveChordsNothingElseUses() {
        for (String resource : allKeymapResources()) {
            Map<String, String> map = load(resource);
            boolean mac = resource.endsWith(".mac.json");
            String choose = mac ? "M-Cmd-." : "C-M-.";
            String next = mac ? "M-Cmd-S-m" : "C-M-S-m";
            assertEquals("agent.selectMode", map.get(choose), resource);
            assertEquals("ade.cycleMode", map.get(next), resource);
            for (String chord : List.of(choose, next)) {
                assertTrue(
                        map.keySet().stream().noneMatch(other -> other.startsWith(chord + " ")),
                        resource + ": no sequence starts with " + chord);
            }
            assertTrue(
                    map.entrySet().stream()
                            .noneMatch(e -> e.getValue().equals("ade.cycleMode")
                                    && e.getKey()
                                            .toUpperCase(java.util.Locale.ROOT)
                                            .contains("TAB")),
                    resource + ": Next Mode is not on a Tab key");
            assertFalse(map.containsValue("agent.selectModel"), resource + ": the model picker has no chord");
        }
    }

    /**
     * ADE UI/UX review 2026-12-11, C19: the plan card's Implement and Reject had no chord. Implement is Ctrl+Alt+Shift+I
     * and Reject Ctrl+Alt+Shift+X, the permission's Reject with Shift (⌘⌥⇧I and ⌘⌥⇧X), in all nine keymaps. Each chord
     * is bound once, to that command alone, and no sequence starts with it.
     */
    @Test
    void thePlanCommandsHaveChordsNothingElseUses() {
        List<String> resources = allKeymapResources();
        assertEquals(9, resources.size(), resources.toString());
        for (String resource : resources) {
            Map<String, String> map = load(resource);
            boolean mac = resource.endsWith(".mac.json");
            Map<String, String> chords = Map.of(
                    mac ? "M-Cmd-S-i" : "C-M-S-i", "ade.plan.implement",
                    mac ? "M-Cmd-S-x" : "C-M-S-x", "ade.plan.reject");
            chords.forEach((chord, id) -> {
                assertEquals(id, map.get(chord), resource + " " + chord);
                assertEquals(
                        1, map.values().stream().filter(id::equals).count(), resource + ": " + id + " has one chord");
                assertTrue(
                        map.keySet().stream().noneMatch(other -> other.startsWith(chord + " ")),
                        resource + ": no sequence starts with " + chord);
            });
        }
    }

    /**
     * ADE UI/UX review 2026-12-11, W6: the ADE runs Find in Transcript on the keymap's Find and Search Sessions on its
     * Find in Files, wherever the focus is (AdeController's key aliases), which needs each on one key, not a sequence.
     */
    @Test
    void findAndFindInFilesAreOneKeyInEveryKeymap() {
        for (String resource : allKeymapResources()) {
            Map<String, String> map = load(resource);
            for (String id : List.of("find.show", "search.inFiles")) {
                assertTrue(
                        map.entrySet().stream()
                                .anyMatch(e ->
                                        e.getValue().equals(id) && !e.getKey().contains(" ")),
                        resource + " binds " + id + " to one key");
            }
        }
    }
    /**
     * P10 of docs/ade-redesign-proposals-2026-12-12.md: the ADE's Jump To… is Ctrl+K in the CUA keymap and ⌘K in its
     * macOS one, where nothing else takes it. The other keymaps keep their own Ctrl+K (Emacs' kill-line, IntelliJ's
     * Commit, the VS Code and Sublime chord prefix); there the ADE opens Jump To… on their Search Everywhere key
     * (AdeController.KEY_ALIASES), which every keymap binds to one key.
     */
    @Test
    void jumpToIsCtrlKWhereItIsFreeAndSearchEverywhereEverywhere() {
        assertEquals("ade.jump", load("/com/editora/keymaps/cua.json").get("C-k"));
        assertEquals("ade.jump", load("/com/editora/keymaps/cua.mac.json").get("Cmd-k"));
        assertEquals("edit.killLine", load("/com/editora/keymaps/emacs.json").get("C-k"), "Emacs keeps kill-line");
        assertEquals("tool.commit", load("/com/editora/keymaps/intellij.json").get("C-k"), "IntelliJ keeps Commit");
        for (String resource : allKeymapResources()) {
            Map<String, String> map = load(resource);
            assertTrue(
                    map.entrySet().stream()
                            .anyMatch(e -> e.getValue().equals("search.everywhere")
                                    && !e.getKey().contains(" ")),
                    resource + " binds search.everywhere to one key, which opens Jump To… in the ADE");
            assertTrue(
                    map.values().stream().filter("ade.jump"::equals).count() <= 1,
                    resource + " binds ade.jump at most once");
        }
    }
}

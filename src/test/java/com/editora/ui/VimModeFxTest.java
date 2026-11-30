package com.editora.ui;

import java.util.Map;

import javafx.event.Event;
import javafx.scene.control.TextField;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;

import com.editora.config.ConfigManager;
import com.editora.editor.EditorBuffer;
import com.editora.i18n.Messages;
import com.editora.vim.VimKeys;
import com.editora.vim.VimMode;
import org.fxmisc.richtext.CodeArea;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;

import static com.editora.i18n.Messages.tr;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Vim mode in a real window: keys fired at the editor travel through the scene's key dispatcher, as typed ones do,
 * so the layer, the keymap and the editor's own typing all take their part.
 */
@Tag("fx")
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class VimModeFxTest {

    private EditingFx e;
    private MainController controller;

    @BeforeAll
    void setUp() throws Exception {
        Messages.init("en");
        e = EditingFx.create();
        controller = e.fx.controller;
    }

    @AfterAll
    void tearDown() throws Exception {
        if (e != null) {
            e.dispose();
        }
    }

    @BeforeEach
    void vimOn() throws Exception {
        setVim(true);
    }

    @AfterEach
    void vimOff() throws Exception {
        setVim(false);
    }

    private void setVim(boolean on) throws Exception {
        FxTestSupport.runOnFx(() -> {
            ConfigManager config = FxTestSupport.field(controller, "config");
            config.getSettings().setVimMode(on);
            config.getSettings().setVimCtrlKeys(Map.of());
            controller.onSettingsApplied(config.getSettings());
        });
        e.pulses(4);
    }

    @Test
    void normalModeEditsAndTheStatusBarShowsTheMode() throws Exception {
        EditorBuffer b = e.open("normal.txt", "one two three\n");
        CodeArea area = b.getFocusedArea();
        FxTestSupport.runOnFx(() -> area.moveTo(0));
        keys(area, "wdw");
        assertEquals("one three\n", text(b));
        assertEquals(tr("vim.mode.normal"), vimStatus());
        keys(area, "d");
        assertEquals(tr("vim.mode.normal") + "  d", vimStatus(), "the half-typed command shows");
        keys(area, "<Esc>");
        assertEquals("one three\n", text(b));
    }

    @Test
    void insertModeTypesThroughTheEditorAndDotRepeatsIt() throws Exception {
        EditorBuffer b = e.open("insert.txt", "a\nb\n");
        CodeArea area = b.getFocusedArea();
        FxTestSupport.runOnFx(() -> area.moveTo(0));
        keys(area, "A;");
        assertEquals(VimMode.INSERT, mode());
        assertEquals(tr("vim.mode.insert"), vimStatus());
        keys(area, "<Esc>j.");
        assertEquals("a;\nb;\n", text(b));
        keys(area, "u");
        assertEquals("a;\nb\n", text(b), "u undoes one change");
    }

    @Test
    void theCommandLineRunsInTheStatusBar() throws Exception {
        EditorBuffer b = e.open("cmd.txt", "foo foo\nfoo\n");
        CodeArea area = b.getFocusedArea();
        keys(area, ":%s/foo/bar/g");
        assertEquals(":%s/foo/bar/g", vimStatus());
        keys(area, "<CR>");
        assertEquals("bar bar\nbar\n", text(b));
        assertEquals(VimMode.NORMAL, mode());
    }

    @Test
    void substituteConfirmAsksOnTheStatusBar() throws Exception {
        EditorBuffer b = e.open("confirm.txt", "foo foo\nfoo\n");
        CodeArea area = b.getFocusedArea();
        FxTestSupport.runOnFx(() -> area.moveTo(0));
        keys(area, ":%s/foo/bar/gc<CR>");
        assertEquals(tr("vim.prompt.substitute", "bar"), vimStatus());
        assertEquals("foo", FxTestSupport.callOnFx(area::getSelectedText), "the match asked about is selected");
        keys(area, "yny");
        assertEquals("bar foo\nbar\n", text(b));
        assertEquals(tr("vim.mode.normal"), vimStatus(), "every match answered");
        assertEquals("", FxTestSupport.callOnFx(area::getSelectedText));
    }

    @Test
    void equalsReindentsAsTypingWouldHave() throws Exception {
        EditorBuffer b = e.open("Re.java", "class A {\nvoid f() {\n  x();\n      }\n}\n");
        CodeArea area = b.getFocusedArea();
        FxTestSupport.runOnFx(() -> area.moveTo(0));
        keys(area, "gg=G");
        assertEquals("class A {\n    void f() {\n        x();\n    }\n}\n", text(b));
        assertEquals(VimMode.NORMAL, mode());
        keys(area, "u");
        assertEquals("class A {\nvoid f() {\n  x();\n      }\n}\n", text(b), "one undo step");
        keys(area, "ggjj==");
        assertEquals("class A {\nvoid f() {\n    x();\n      }\n}\n", text(b), "== reindents one line");
        EditorBuffer py = e.open("re.py", "if x:\n  y\n");
        CodeArea pyArea = py.getFocusedArea();
        FxTestSupport.runOnFx(() -> pyArea.moveTo(0));
        keys(pyArea, "=j");
        assertEquals("if x:\n  y\n", text(py), "Python's indentation is its meaning: left alone");
    }

    @Test
    void aCmapOnAControlKeyAndTheCommandLinesCaret() throws Exception {
        EditorBuffer b = e.open("cmap.txt", "a a\n");
        CodeArea area = b.getFocusedArea();
        FxTestSupport.runOnFx(() -> area.moveTo(0));
        keys(area, ":cnoremap <lt>C-a> <lt>Home><CR>");
        keys(area, ":/a/X/<C-a>");
        assertEquals(":\u258F/a/X/", vimStatus(), "Ctrl-A is no command-line key, but a cmap's: the caret moved");
        keys(area, "s<CR>");
        assertEquals("X a\n", text(b));
        keys(area, ":cunmap <lt>C-a><CR>");
    }

    @Test
    void aJumpOverlayTakesItsLabelKeysInVimMode() throws Exception {
        EditorBuffer b = e.open("jump.txt", "one\ntwo\nthree\n");
        CodeArea area = b.getFocusedArea();
        FxTestSupport.runOnFx(() -> {
            area.requestFocus();
            area.moveTo(0);
            b.startAceJumpLine(); // as <Action>(nav.aceJumpLine) does from a mapping
        });
        e.pulses(4);
        String second = com.editora.editops.AceLabels.labels(4, com.editora.editops.AceLabels.DEFAULT_ALPHABET)
                .get(1);
        keys(area, second);
        assertEquals("one\ntwo\nthree\n", text(b), "the label is the overlay's, not a Vim command");
        assertEquals(4, (int) FxTestSupport.callOnFx(area::getCaretPosition), "the caret jumped to the label's line");
        assertEquals(VimMode.NORMAL, mode());
    }

    @Test
    void theCaretIsABlockInNormalModeOnly() throws Exception {
        EditorBuffer b = e.open("caret.txt", "abc\n");
        CodeArea area = b.getFocusedArea();
        keys(area, "l");
        assertTrue(
                caretStyle(area).contains("-fx-stroke-width"),
                "normal mode: a block, was [" + caretStyle(area) + "] mode " + mode() + " status " + vimStatus());
        keys(area, "i");
        assertEquals("", caretStyle(area), "insert mode: the editor's own caret");
        keys(area, "<Esc>");
        setVim(false);
        assertEquals("", caretStyle(area), "Vim mode off: the editor's own caret");
    }

    @Test
    void offTheKeysTypeAsUsual() throws Exception {
        setVim(false);
        EditorBuffer b = e.open("off.txt", "\n");
        CodeArea area = b.getFocusedArea();
        FxTestSupport.runOnFx(() -> area.moveTo(0));
        keys(area, "dw");
        assertEquals("dw\n", text(b));
        assertEquals("", vimStatus(), "no Vim segment");
    }

    @Test
    void aTextFieldKeepsItsKeys() throws Exception {
        EditorBuffer b = e.open("field.txt", "text\n");
        TextField field = new TextField();
        FxTestSupport.runOnFx(() -> {
            CodeArea area = b.getFocusedArea();
            javafx.scene.layout.Pane parent = (javafx.scene.layout.Pane) controller.statusBar.getParent();
            parent.getChildren().add(field);
            field.requestFocus();
            area.getScene();
        });
        e.pulses(3);
        FxTestSupport.runOnFx(() -> {
            Event.fireEvent(field, new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.X, false, false, false, false));
            Event.fireEvent(
                    field, new KeyEvent(KeyEvent.KEY_TYPED, "x", "", KeyCode.UNDEFINED, false, false, false, false));
        });
        e.pulses(3);
        assertEquals("text\n", text(b), "x in a field is not Vim's x");
        assertEquals("x", FxTestSupport.callOnFx(field::getText));
        FxTestSupport.runOnFx(() ->
                ((javafx.scene.layout.Pane) field.getParent()).getChildren().remove(field));
    }

    @Test
    void aTextAreaStartsInInsertModeAndEscapeGivesNormalMode() throws Exception {
        EditorBuffer b = e.open("area.txt", "text\n");
        javafx.scene.control.TextArea area = new javafx.scene.control.TextArea();
        java.util.List<KeyCode> passed = new java.util.ArrayList<>();
        javafx.scene.layout.Pane parent = (javafx.scene.layout.Pane) controller.statusBar.getParent();
        FxTestSupport.runOnFx(() -> {
            parent.getChildren().add(area);
            parent.addEventHandler(KeyEvent.KEY_PRESSED, k -> passed.add(k.getCode()));
            area.requestFocus();
        });
        e.pulses(3);
        assertEquals(tr("vim.mode.insert"), vimStatus(), "a text area is for typing in first");
        keys(area, "one two<Esc>");
        assertEquals("one two", FxTestSupport.callOnFx(area::getText));
        assertEquals(tr("vim.mode.normal"), vimStatus());
        assertTrue(FxTestSupport.callOnFx(() -> area.getPseudoClassStates().stream()
                .anyMatch(p -> p.getPseudoClassName().equals("vim-normal"))));
        keys(area, "bdw");
        assertEquals("one ", FxTestSupport.callOnFx(area::getText), "normal mode edits the field");
        assertEquals("text\n", text(b), "and never the editor behind it");
        FxTestSupport.runOnFx(passed::clear);
        keys(area, "<Esc>");
        assertTrue(FxTestSupport.callOnFx(() -> passed.contains(KeyCode.ESCAPE)), "a second Escape is the dialog's");
        keys(area, "u");
        assertEquals("one two", FxTestSupport.callOnFx(area::getText), "u is the field's own undo");
        FxTestSupport.runOnFx(() -> parent.getChildren().remove(area));
    }

    @Test
    void aOneLineFieldHasTheCommandLineKeys() throws Exception {
        EditorBuffer b = e.open("line.txt", "reg\n");
        CodeArea editor = b.getFocusedArea();
        FxTestSupport.runOnFx(() -> editor.moveTo(0));
        keys(editor, "\"ayiw");
        TextField field = new TextField("git commit --amend");
        javafx.scene.layout.Pane parent = (javafx.scene.layout.Pane) controller.statusBar.getParent();
        FxTestSupport.runOnFx(() -> {
            parent.getChildren().add(field);
            field.requestFocus();
        });
        e.pulses(3);
        FxTestSupport.runOnFx(field::end); // focus selected it all
        keys(field, "<C-w>");
        assertEquals("git commit --", FxTestSupport.callOnFx(field::getText));
        keys(field, "<C-w>");
        assertEquals("git commit ", FxTestSupport.callOnFx(field::getText), "a run of punctuation is a word");
        keys(field, "<C-u>");
        assertEquals("", FxTestSupport.callOnFx(field::getText));
        keys(field, "<C-r>a");
        assertEquals("reg", FxTestSupport.callOnFx(field::getText), "Ctrl-R puts a register in");
        keys(field, "x");
        assertEquals("regx", FxTestSupport.callOnFx(field::getText), "other keys type");
        FxTestSupport.runOnFx(() -> parent.getChildren().remove(field));
    }

    @Test
    void aDialogsTextAreaHasVimToo() throws Exception {
        javafx.scene.control.TextArea area = new javafx.scene.control.TextArea();
        javafx.stage.Stage[] dialog = {null};
        FxTestSupport.runOnFx(() -> {
            dialog[0] = new javafx.stage.Stage();
            dialog[0].setScene(new javafx.scene.Scene(new javafx.scene.layout.StackPane(area), 300, 200));
            dialog[0].show();
            area.requestFocus();
        });
        e.pulses(4);
        try {
            keys(area, "abc<Esc>0x");
            assertEquals("bc", FxTestSupport.callOnFx(area::getText), "the dialog's own scene hands keys to Vim");
        } finally {
            FxTestSupport.runOnFx(() -> dialog[0].close());
        }
    }

    @Test
    void aToolWindowListMovesWithVimsKeys() throws Exception {
        javafx.scene.control.ListView<String> list = new javafx.scene.control.ListView<>(
                javafx.collections.FXCollections.observableArrayList("a", "b", "c", "d", "e", "f"));
        java.util.List<String> opened = new java.util.ArrayList<>();
        list.setOnKeyPressed(k -> {
            if (k.getCode() == KeyCode.ENTER) {
                opened.add(list.getSelectionModel().getSelectedItem());
            }
        });
        javafx.scene.layout.Pane parent = (javafx.scene.layout.Pane) controller.statusBar.getParent();
        FxTestSupport.runOnFx(() -> {
            parent.getChildren().add(list);
            list.requestFocus();
            list.getSelectionModel().select(0);
            list.getFocusModel().focus(0);
        });
        e.pulses(3);
        try {
            keys(list, "j");
            assertEquals(1, selected(list), "j: down");
            keys(list, "3j");
            assertEquals(4, selected(list), "a count");
            keys(list, "k");
            assertEquals(3, selected(list));
            keys(list, "G");
            assertEquals(5, selected(list), "G: the last row");
            keys(list, "g");
            assertEquals(tr("vim.mode.normal") + "  g", vimStatus(), "the half-typed g shows");
            keys(list, "g");
            assertEquals(0, selected(list), "gg: the first");
            keys(list, "3G");
            assertEquals(2, selected(list), "3G: row 3");
            keys(list, "o");
            assertEquals(java.util.List.of("c"), opened, "o opens, as Enter does");
            setVim(false);
            keys(list, "j");
            assertEquals(2, selected(list), "Vim mode off: j is not Vim's");
        } finally {
            FxTestSupport.runOnFx(() -> parent.getChildren().remove(list));
        }
    }

    @Test
    void aToolWindowTreeOpensAndClosesWithHAndLAndSlashFilters() throws Exception {
        javafx.scene.control.TreeItem<String> root = new javafx.scene.control.TreeItem<>("root");
        javafx.scene.control.TreeItem<String> dir = new javafx.scene.control.TreeItem<>("dir");
        dir.getChildren().add(new javafx.scene.control.TreeItem<>("file"));
        root.getChildren().add(dir);
        root.setExpanded(true);
        javafx.scene.control.TreeView<String> tree = new javafx.scene.control.TreeView<>(root);
        TextField filter = new TextField();
        FilterFieldNav.install(filter, tree, () -> {});
        javafx.scene.layout.Pane parent = (javafx.scene.layout.Pane) controller.statusBar.getParent();
        FxTestSupport.runOnFx(() -> {
            parent.getChildren().addAll(filter, tree);
            tree.requestFocus();
            tree.getSelectionModel().select(0);
            tree.getFocusModel().focus(0);
        });
        e.pulses(3);
        try {
            keys(tree, "j");
            assertEquals(
                    "dir",
                    FxTestSupport.callOnFx(
                            () -> tree.getSelectionModel().getSelectedItem().getValue()));
            keys(tree, "l");
            assertTrue(FxTestSupport.callOnFx(dir::isExpanded), "l expands");
            keys(tree, "h");
            assertFalse(FxTestSupport.callOnFx(dir::isExpanded), "h collapses");
            keys(tree, "/");
            assertTrue(FxTestSupport.callOnFx(filter::isFocused), "/ goes to the tool window's filter");
        } finally {
            FxTestSupport.runOnFx(() -> parent.getChildren().removeAll(filter, tree));
        }
    }

    private static int selected(javafx.scene.control.ListView<?> list) throws Exception {
        return FxTestSupport.callOnFx(() -> list.getSelectionModel().getSelectedIndex());
    }

    @Test
    void aCommandRunsAtEveryCaretAsOneUndoStep() throws Exception {
        EditorBuffer b = e.open("carets.txt", "one\ntwo\nthree\n");
        CodeArea area = b.getFocusedArea();
        FxTestSupport.runOnFx(() -> {
            area.requestFocus();
            b.placeOccurrenceCarets(java.util.List.of(new int[] {0, 0}, new int[] {4, 4}, new int[] {8, 8}), 0);
        });
        e.pulses(3);
        keys(area, "x");
        assertEquals("ne\nwo\nhree\n", text(b), "x at each caret");
        assertEquals(3, carets(b), "and the carets stay");
        keys(area, "A;");
        assertEquals(VimMode.INSERT, mode());
        keys(area, "<Esc>");
        assertEquals("ne;\nwo;\nhree;\n", text(b), "A types at every caret");
        assertEquals(VimMode.NORMAL, mode());
        assertEquals(3, carets(b), "Escape keeps the carets");
        keys(area, "u");
        assertEquals("ne\nwo\nhree\n", text(b), "one undo step for A; at all three");
        keys(area, "u");
        assertEquals("one\ntwo\nthree\n", text(b));
        FxTestSupport.runOnFx(() ->
                b.placeOccurrenceCarets(java.util.List.of(new int[] {0, 0}, new int[] {4, 4}, new int[] {8, 8}), 0));
        e.pulses(2);
        keys(area, "d");
        assertEquals(tr("vim.mode.normal") + "  d", vimStatus(), "the half-typed command shows");
        keys(area, "w");
        assertEquals("\n\n\n", text(b), "dw at each caret: a command typed in two keys");
        keys(area, "u");
        FxTestSupport.runOnFx(() -> b.placeOccurrenceCarets(java.util.List.of(new int[] {0, 0}, new int[] {4, 4}), 0));
        e.pulses(2);
        keys(area, "v");
        assertEquals(1, carets(b), "visual mode is about the window: one caret");
        assertEquals(VimMode.VISUAL, mode());
        keys(area, "<Esc>");
    }

    /**
     * Vim off in the middle of an insert at several carets closes its undo span: the span stayed open and every
     * later edit joined it, so one Ctrl+Z took back the whole session (core editor review 2026-11-29, finding 2).
     */
    @Test
    void vimOffDuringAMultiCaretInsertLeavesUndoGroupingAlone() throws Exception {
        EditorBuffer b = e.open("span.txt", "one\ntwo\nthree\n");
        CodeArea area = b.getFocusedArea();
        FxTestSupport.runOnFx(() -> {
            area.requestFocus();
            b.placeOccurrenceCarets(java.util.List.of(new int[] {0, 0}, new int[] {4, 4}, new int[] {8, 8}), 0);
        });
        e.pulses(3);
        keys(area, "A;");
        assertEquals(VimMode.INSERT, mode());
        setVim(false);
        FxTestSupport.runOnFx(() -> {
            b.collapseCarets();
            area.getUndoManager().preventMerge();
            area.moveTo(0);
            area.insertText(0, "x");
            area.getUndoManager().preventMerge();
            area.insertText(0, "y");
            area.getUndoManager().preventMerge();
        });
        String before = text(b);
        FxTestSupport.runOnFx(() -> area.getUndoManager().undo());
        assertEquals(before.substring(1), text(b), "one undo takes back the last edit only");
    }

    /**
     * Vim on and then off again before any key reached the editor: the block caret goes with it (core editor review
     * 2026-11-29, finding 5).
     */
    @Test
    void vimOffTakesTheBlockCaretOffEvenWhenNoKeyWasTyped() throws Exception {
        setVim(false);
        EditorBuffer b = e.open("block-caret.txt", "abc\n");
        CodeArea area = b.getFocusedArea();
        e.pulses(2);
        setVim(true);
        assertTrue(caretStyle(area).contains("-fx-stroke-width"), "Vim on: a block");
        setVim(false);
        assertEquals("", caretStyle(area), "Vim off: the editor's own caret");
        assertFalse(
                FxTestSupport.callOnFx(() ->
                        area.getPseudoClassStates().contains(javafx.css.PseudoClass.getPseudoClass("vim-normal"))),
                "and not the :vim-normal look");
    }

    /**
     * A window is watched once, however often it is shown: each show of a popup added another scene listener, Vim
     * mode on or off (core editor review 2026-11-29, finding 12).
     */
    @Test
    void aPopupShownAgainIsNotWatchedAgain() throws Exception {
        setVim(false);
        boolean[] seen = FxTestSupport.callOnFx(() -> {
            javafx.stage.Popup popup = new javafx.stage.Popup();
            javafx.stage.Window owner = controller.statusBar.getScene().getWindow();
            for (int i = 0; i < 3; i++) {
                popup.show(owner);
                popup.hide();
            }
            // the app's watcher saw it on the first show; a later look is not a first one
            return new boolean[] {VimTextFields.firstWatch(popup), VimTextFields.firstWatch(new javafx.stage.Popup())};
        });
        assertFalse(seen[0], "already watched");
        assertTrue(seen[1], "a new window is");
    }

    @Test
    void visualBlockInsertTypesOnEveryLineThenLeavesOneCaret() throws Exception {
        EditorBuffer b = e.open("block.txt", "a\nb\nc\n");
        CodeArea area = b.getFocusedArea();
        FxTestSupport.runOnFx(() -> {
            area.requestFocus();
            area.moveTo(0);
        });
        keys(area, "<C-v>jjI-<Esc>");
        assertEquals("-a\n-b\n-c\n", text(b));
        assertEquals(1, carets(b), "as Vim's: one caret after the block's Escape");
    }

    private static int carets(EditorBuffer b) throws Exception {
        return FxTestSupport.callOnFx(() -> b.caretSelections().size());
    }

    @Test
    void anEditoraMacroRecordedInNormalModeReplaysAsVimKeys() throws Exception {
        EditorBuffer b = e.open("macro.txt", "abcdef\n");
        CodeArea area = b.getFocusedArea();
        FxTestSupport.runOnFx(() -> {
            area.requestFocus();
            area.moveTo(0);
        });
        e.run("macro.startRecording");
        keys(area, "x");
        e.run("macro.stopRecording");
        assertEquals("bcdef\n", text(b));
        e.run("macro.replayLast");
        assertTrue(e.await(() -> "cdef\n".equals(area.getText())), "replayed x deletes, not types: " + text(b));
    }

    @Test
    void aControlChordGivenToEditoraIsNotVims() throws Exception {
        EditorBuffer b = e.open("ctrl.txt", "x 9\n");
        CodeArea area = b.getFocusedArea();
        FxTestSupport.runOnFx(() -> area.moveTo(0));
        keys(area, "<C-a>");
        assertEquals("x 10\n", text(b), "Ctrl+A is Vim's increment by default");
        FxTestSupport.runOnFx(() -> {
            ConfigManager config = FxTestSupport.field(controller, "config");
            config.getSettings().setVimCtrlKeys(Map.of("n:C-a", "editora"));
            controller.onSettingsApplied(config.getSettings());
        });
        keys(area, "<C-a>");
        assertFalse(text(b).contains("11"), "given to Editora, Ctrl+A does what the keymap says: " + text(b));
    }

    /** Regression (smoke test 2026-11-29): the search highlight stayed where the matches were before an edit. */
    @Test
    void theSearchHighlightFollowsEdits() throws Exception {
        EditorBuffer b = e.open("hl.txt", "x foo\nfoo\n");
        CodeArea area = b.getFocusedArea();
        FxTestSupport.runOnFx(() -> area.moveTo(0));
        keys(area, "/foo<CR>");
        assertEquals("[[2, 5], [6, 9]]", painted());
        keys(area, "ggOnew<Esc>");
        assertEquals("new\nx foo\nfoo\n", text(b));
        assertEquals("[[6, 9], [10, 13]]", painted(), "found again after the insert");
        keys(area, ":noh<CR>");
        assertEquals("[]", painted());
    }

    private String painted() throws Exception {
        return FxTestSupport.callOnFx(() -> controller.vim.painted.stream()
                .map(java.util.Arrays::toString)
                .toList()
                .toString());
    }

    @Test
    void theVimrcMapsKeysAndTheHintListsWhatFollowsTheLeader() throws Exception {
        java.nio.file.Path vimrc = FxTestSupport.callOnFx(() -> controller.vim.vimrcPath());
        java.nio.file.Files.createDirectories(vimrc.getParent());
        java.nio.file.Files.writeString(vimrc, """
                let mapleader = "\\<Space>"
                nnoremap <leader>w dw
                nnoremap <leader>c <Action>(edit.toggleComment)
                inoremap jk <Esc>
                syntax on
                """);
        try {
            EditorBuffer b = e.open("map.txt", "one two\n");
            CodeArea area = b.getFocusedArea();
            FxTestSupport.runOnFx(() -> area.moveTo(0));
            reloadVimrc();
            keys(area, " ");
            assertEquals(tr("vim.mode.normal") + "  <Space>", vimStatus(), "the leader waits");
            java.util.List<String> rows = FxTestSupport.callOnFx(() -> {
                controller.prefixHint.show();
                return controller.prefixHint.rows();
            });
            assertEquals(2, rows.size(), rows.toString());
            assertTrue(rows.get(1).startsWith("w\t"), rows.toString());
            keys(area, "w");
            assertEquals("two\n", text(b));
            assertFalse(FxTestSupport.callOnFx(() -> controller.prefixHint.isShowing()), "the hint goes with the keys");
            keys(area, "ixjk");
            assertEquals("xtwo\n", text(b), "jk left insert mode without typing j or k");
            assertEquals(VimMode.NORMAL, mode());
        } finally {
            java.nio.file.Files.deleteIfExists(vimrc);
            reloadVimrc();
        }
    }

    /** Runs Reload Vimrc and waits for the read, which happens off the FX thread, to be applied. */
    private void reloadVimrc() throws Exception {
        long before = FxTestSupport.callOnFx(() -> controller.vim.vimrcLoads);
        e.run("vim.reloadVimrc");
        FxTestSupport.awaitFxCondition(() -> controller.vim.vimrcLoads > before, "the vimrc applied");
    }

    /**
     * The vimrc's stamp, text and sourced files are read off the FX thread: it was read there on the first key after
     * every tab switch (core editor review 2026-11-29, finding 26).
     */
    @Test
    void theVimrcIsReadOffTheFxThread() throws Exception {
        java.util.List<String> sites = new java.util.concurrent.CopyOnWriteArrayList<>();
        java.util.List<Boolean> onFx = new java.util.concurrent.CopyOnWriteArrayList<>();
        com.editora.perf.OffFx.runnerForTest((name, task) -> {
            sites.add(name);
            Thread.ofVirtual().start(() -> {
                onFx.add(javafx.application.Platform.isFxApplicationThread());
                task.run();
            });
        });
        try {
            EditorBuffer b = e.open("rc.txt", "x\n");
            FxTestSupport.runOnFx(() -> b.getFocusedArea().requestFocus());
            reloadVimrc();
            assertTrue(sites.contains(VimSupport.VIMRC_SITE), sites.toString());
            assertFalse(onFx.contains(Boolean.TRUE));
        } finally {
            com.editora.perf.OffFx.runnerForTest(null);
        }
    }

    @Test
    void ctrlWSplitsAndMovesBetweenTheViewsWhenGivenToVim() throws Exception {
        FxTestSupport.runOnFx(() -> {
            ConfigManager config = FxTestSupport.field(controller, "config");
            config.getSettings().setVimCtrlKeys(Map.of("n:C-w", "vim"));
            controller.onSettingsApplied(config.getSettings());
        });
        EditorBuffer b = e.open("split.txt", "a\nb\n");
        CodeArea area = b.getFocusedArea();
        keys(area, "<C-w>v");
        assertTrue(FxTestSupport.callOnFx(() -> b.getSplitView() != null), "Ctrl-W v splits side by side");
        CodeArea other = FxTestSupport.callOnFx(b::getSplitView);
        keys(area, "<C-w>w");
        assertTrue(FxTestSupport.callOnFx(other::isFocused), "Ctrl-W w moves to the other view");
        keys(other, "<C-w>q");
        assertTrue(FxTestSupport.callOnFx(() -> b.getSplitView() == null), "Ctrl-W q closes the split");
    }

    @Test
    void theOtherHalfOfASplitKeepsInsertMode() throws Exception {
        EditorBuffer b = e.open("halves.txt", "ab\n");
        CodeArea top = b.getFocusedArea();
        FxTestSupport.runOnFx(() -> {
            top.requestFocus();
            top.moveTo(0);
            controller.registry.run("view.splitHorizontal");
        });
        e.pulses(4);
        keys(top, "i");
        assertEquals(VimMode.INSERT, mode());
        CodeArea bottom = FxTestSupport.callOnFx(b::getSplitView);
        FxTestSupport.runOnFx(bottom::requestFocus);
        e.pulses(3);
        assertEquals(tr("vim.mode.insert"), vimStatus(), "the mode goes with the keyboard to the other half");
        keys(bottom, "x");
        assertEquals(VimMode.INSERT, mode(), "still typing, not a normal-mode x");
        FxTestSupport.runOnFx(() -> controller.registry.run("view.unsplit"));
        keys(top, "<Esc>");
    }

    @Test
    void twoCaretsOnOneLineRunALinewiseCommandOnceAndAColonMappingOnce() throws Exception {
        EditorBuffer b = e.open("same-line.txt", "a a\nb\nc\n");
        CodeArea area = b.getFocusedArea();
        FxTestSupport.runOnFx(() -> {
            area.requestFocus();
            b.placeOccurrenceCarets(java.util.List.of(new int[] {0, 0}, new int[] {2, 2}), 0);
        });
        e.pulses(3);
        keys(area, "dd");
        assertEquals("b\nc\n", text(b), "one line, though two carets are on it");
        keys(area, ":nnoremap Q :%s/b/bb/<lt>CR><CR>");
        FxTestSupport.runOnFx(() -> b.placeOccurrenceCarets(java.util.List.of(new int[] {0, 0}, new int[] {2, 2}), 0));
        e.pulses(3);
        keys(area, "Q");
        assertEquals("bb\nc\n", text(b), "an ex mapping runs once, not at each caret");
        keys(area, ":nunmap Q<CR>");
    }

    @Test
    void aListOverTheEditorKeepsItsKeysInNormalModeAndPageDownIsVims() throws Exception {
        EditorBuffer b = e.open("popup.txt", "one\ntwo\n");
        CodeArea area = b.getFocusedArea();
        boolean[] popupGotEnter = {false};
        boolean[] editorGotPageDown = {false};
        javafx.event.EventHandler<KeyEvent> popup = k -> {
            if (k.getCode() == KeyCode.ENTER) {
                popupGotEnter[0] = true;
                k.consume();
            } else if (k.getCode() == KeyCode.PAGE_DOWN) {
                editorGotPageDown[0] = true;
            }
        };
        FxTestSupport.runOnFx(() -> {
            area.requestFocus();
            area.moveTo(0);
            area.addEventFilter(KeyEvent.KEY_PRESSED, popup);
            area.getProperties().put(com.editora.command.KeyDispatcher.OWNED_CHORDS, Map.of("enter", "x"));
            Event.fireEvent(
                    area, new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.ENTER, false, false, false, false));
        });
        e.pulses(3);
        assertTrue(popupGotEnter[0], "the quick-fix list's Enter reaches it, Vim's normal mode notwithstanding");
        FxTestSupport.runOnFx(() -> {
            area.getProperties().remove(com.editora.command.KeyDispatcher.OWNED_CHORDS);
            Event.fireEvent(
                    area, new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.PAGE_DOWN, false, false, false, false));
            area.removeEventFilter(KeyEvent.KEY_PRESSED, popup);
        });
        e.pulses(3);
        assertFalse(editorGotPageDown[0], "Page Down is Vim's Ctrl-F, not handed to the editor");
    }

    @Test
    void aToolWindowCountGoesWhenTheKeyboardLeavesTheList() throws Exception {
        EditorBuffer b = e.open("count.txt", "x\n");
        javafx.scene.control.ListView<String> list =
                new javafx.scene.control.ListView<>(javafx.collections.FXCollections.observableArrayList("a", "b"));
        javafx.scene.layout.Pane parent = (javafx.scene.layout.Pane) controller.statusBar.getParent();
        FxTestSupport.runOnFx(() -> {
            parent.getChildren().add(list);
            list.requestFocus();
        });
        e.pulses(3);
        try {
            keys(list, "5");
            assertEquals(tr("vim.mode.normal") + "  5", vimStatus());
            FxTestSupport.runOnFx(() -> b.getFocusedArea().requestFocus());
            e.pulses(3);
            assertEquals(tr("vim.mode.normal"), vimStatus(), "the list's half-typed 5 is gone");
        } finally {
            FxTestSupport.runOnFx(() -> parent.getChildren().remove(list));
        }
    }

    @Test
    void aTextAreaInAFloatingToolWindowIsHandledOnce() throws Exception {
        javafx.scene.control.TextArea area = new javafx.scene.control.TextArea();
        javafx.stage.Stage[] floating = {null};
        FxTestSupport.runOnFx(() -> {
            com.editora.command.KeyDispatcher d = new com.editora.command.KeyDispatcher(
                    controller.registry, FxTestSupport.field(controller, "keymap"), s -> {});
            d.setModalKeys(controller.vim);
            floating[0] = new javafx.stage.Stage();
            javafx.scene.Scene scene = new javafx.scene.Scene(new javafx.scene.layout.StackPane(area), 300, 200);
            d.install(scene); // as a floated tool window's scene gets the dispatcher
            floating[0].setScene(scene);
            floating[0].show();
            area.requestFocus();
        });
        e.pulses(4);
        try {
            keys(area, "<Esc>Axy<Esc>.");
            assertEquals("xyxy", FxTestSupport.callOnFx(area::getText), "each typed key recorded once, not twice");
        } finally {
            FxTestSupport.runOnFx(() -> floating[0].close());
        }
    }

    // --- helpers ---

    /** Fires each key of {@code notation} at {@code area} as the keyboard would: a press, then its character. */
    private void keys(javafx.scene.Node area, String notation) throws Exception {
        for (String key : VimKeys.parse(notation)) {
            FxTestSupport.runOnFx(() -> fire(area, key));
            e.pulses(2);
        }
        e.pulses(4);
    }

    private static void fire(javafx.scene.Node area, String key) {
        KeyCode code;
        String ch = null;
        boolean ctrl = false;
        boolean shift = false;
        switch (key) {
            case VimKeys.ESC -> code = KeyCode.ESCAPE;
            case VimKeys.CR -> {
                code = KeyCode.ENTER;
                ch = "\r";
            }
            case VimKeys.BS -> code = KeyCode.BACK_SPACE;
            default -> {
                if (key.startsWith("<C-")) {
                    ctrl = true;
                    code = KeyCode.getKeyCode(String.valueOf(Character.toUpperCase(key.charAt(3))));
                } else {
                    char c = key.charAt(0);
                    shift = Character.isUpperCase(c) || "%:$;".indexOf(c) >= 0;
                    KeyCode letter = Character.isLetterOrDigit(c)
                            ? KeyCode.getKeyCode(String.valueOf(Character.toUpperCase(c)))
                            : null;
                    code = letter != null ? letter : KeyCode.UNDEFINED;
                    ch = key;
                }
            }
        }
        Event.fireEvent(area, new KeyEvent(KeyEvent.KEY_PRESSED, "", "", code, shift, ctrl, false, false));
        if (ch != null) {
            Event.fireEvent(
                    area, new KeyEvent(KeyEvent.KEY_TYPED, ch, "", KeyCode.UNDEFINED, shift, ctrl, false, false));
        }
        Event.fireEvent(area, new KeyEvent(KeyEvent.KEY_RELEASED, "", "", code, shift, ctrl, false, false));
    }

    private static String text(EditorBuffer b) throws Exception {
        return FxTestSupport.callOnFx(() -> b.getArea().getText());
    }

    private String vimStatus() throws Exception {
        return FxTestSupport.callOnFx(() -> controller.statusBar.vimText());
    }

    private VimMode mode() throws Exception {
        return FxTestSupport.callOnFx(() -> controller.vim.engine().mode());
    }

    private static String caretStyle(CodeArea area) throws Exception {
        return FxTestSupport.callOnFx(
                () -> area.getCaretSelectionBind().getUnderlyingCaret().getStyle());
    }
}

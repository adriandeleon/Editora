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
            e.run("vim.reloadVimrc");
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
            e.run("vim.reloadVimrc");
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

package com.editora.ui;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import com.editora.config.Settings;
import com.editora.editor.EditorBuffer;
import org.eclipse.lsp4j.Position;
import org.eclipse.lsp4j.Range;
import org.eclipse.lsp4j.TextEdit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Format on save with the language server ({@code lspFormatOnSave}) for a language without a setting of its own: a Go
 * file served by a scripted gopls.
 */
@Tag("fx")
@org.junit.jupiter.api.extension.ExtendWith(OffFxInPlace.class)
class LspFormatOnSaveFxTest {

    private static final String UNTIDY = "package main\n\nfunc main() {\n  run()\n}\n";
    private static final String TIDY = "package main\n\nfunc main() {\n\trun()\n}\n";

    @TempDir
    Path root;

    private LspCoordinatorFixture fx;

    @BeforeEach
    void setUp() throws Exception {
        fx = new LspCoordinatorFixture(root);
        fx.manager.configure(true, Map.of("java", "jdtls", "go", "gopls"));
        fx.run(() -> fx.coordinator.setServerAvailableForTest("go", true));
    }

    @AfterEach
    void tearDown() throws Exception {
        fx.close();
    }

    private EditorBuffer goFile() throws Exception {
        EditorBuffer b = fx.open("main.go", UNTIDY);
        fx.ops.saves = true;
        fx.server().formattingResponse = List.of(new TextEdit(new Range(new Position(3, 0), new Position(3, 2)), "\t"));
        return b;
    }

    @Test
    void aSaveIsFormattedByTheServerAndSavedOnceMore() throws Exception {
        EditorBuffer b = goFile();
        fx.host.settings.setLspFormatOnSave(true);
        fx.ops.savedHook = saved -> fx.coordinator.afterUserSave(saved); // as the app's save does

        fx.run(() -> fx.coordinator.afterUserSave(b));
        fx.settle();

        assertEquals(TIDY, FxTestSupport.callOnFx(b::getContent));
        assertEquals(List.of(b), fx.ops.saved, "saved again with the format");
        assertEquals(1, fx.ops.saved.size(), "the save it made reaches the hook again: no new round");

        FxTestSupport.runOnFx(() -> b.getArea().getUndoManager().undo()); // one Undo gives back what was saved
        assertEquals(UNTIDY, FxTestSupport.callOnFx(b::getContent));
    }

    /**
     * The re-save can be written by a save its own step never hears of (a newer save superseded its ticket): the
     * user's next save is formatted all the same (release review 2026-12-07, EDIT-6).
     */
    @Test
    void aReSaveThatNeverReachesTheHookDoesNotSkipTheNextFormat() throws Exception {
        EditorBuffer b = goFile();
        fx.host.settings.setLspFormatOnSave(true);
        fx.run(() -> fx.coordinator.afterUserSave(b)); // savedHook does nothing: superseded
        fx.settle();
        assertEquals(TIDY, FxTestSupport.callOnFx(b::getContent));
        assertEquals(1, fx.ops.saved.size());

        FxTestSupport.runOnFx(() -> b.getArea().replaceText(UNTIDY + "// more\n")); // not the text on disk
        fx.run(() -> fx.coordinator.afterUserSave(b)); // the user's next explicit save
        fx.settle();
        assertEquals(
                TIDY + "// more\n",
                FxTestSupport.callOnFx(b::getContent),
                "formatted, not skipped as the step's own save");
        assertEquals(2, fx.ops.saved.size());
    }

    @Test
    void offOrLeftOutForTheLanguageItDoesNothing() throws Exception {
        EditorBuffer b = goFile();
        fx.run(() -> fx.coordinator.afterUserSave(b)); // the setting is off by default
        assertEquals(UNTIDY, FxTestSupport.callOnFx(b::getContent));

        fx.host.settings.setLspFormatOnSave(true);
        fx.host.settings.setLspFormatOnSaveOff(List.of("go"));
        fx.run(() -> fx.coordinator.afterUserSave(b));
        assertEquals(UNTIDY, FxTestSupport.callOnFx(b::getContent));
        assertTrue(fx.ops.saved.isEmpty());
    }

    @Test
    void typingWhileTheServerAnswersDropsTheFormatAndSavesNothing() throws Exception {
        EditorBuffer b = goFile();
        fx.host.settings.setLspFormatOnSave(true);
        fx.server().beforeFormattingReply = () -> {
            try {
                FxTestSupport.runOnFx(() -> b.getArea().appendText("// mine"));
            } catch (Exception e) {
                throw new IllegalStateException(e);
            }
        };
        fx.run(() -> fx.coordinator.afterUserSave(b));
        fx.settle();
        assertEquals(UNTIDY + "// mine", FxTestSupport.callOnFx(b::getContent));
        assertTrue(fx.ops.saved.isEmpty(), "what the user typed is theirs to save");
    }

    /** Java has its own format on save (Settings → LSP → Java): the language-server setting leaves it alone. */
    @Test
    void javaKeepsItsOwnSetting() throws Exception {
        EditorBuffer b = fx.open("A.java", "class A {\n  int x;\n}\n");
        fx.ops.saves = true;
        fx.server().formattingResponse =
                List.of(new TextEdit(new Range(new Position(1, 0), new Position(1, 2)), "    "));
        fx.host.settings.setLspFormatOnSave(true);
        fx.run(() -> fx.coordinator.afterUserSave(b));
        assertEquals("class A {\n  int x;\n}\n", FxTestSupport.callOnFx(b::getContent));
        assertTrue(fx.ops.saved.isEmpty());
    }

    @Test
    void whetherItAppliesAndTheLanguageToggle() {
        Settings s = new Settings();
        assertFalse(LspFormatOnSave.applies(s, "go", "go"), "off by default");
        s.setLspFormatOnSave(true);
        assertTrue(LspFormatOnSave.applies(s, "go", "go"));
        assertTrue(LspFormatOnSave.applies(s, "clangd", "cpp"));
        assertFalse(LspFormatOnSave.applies(s, "java", "java"));
        assertFalse(LspFormatOnSave.applies(s, "typescript", "javascript"));
        assertFalse(LspFormatOnSave.applies(s, "python", "python"));
        assertFalse(LspFormatOnSave.applies(s, null, "go"), "no server");

        assertFalse(LspFormatOnSave.toggleLanguage(s, "go"), "now left out");
        assertEquals(List.of("go"), s.getLspFormatOnSaveOff());
        assertFalse(LspFormatOnSave.applies(s, "go", "go"));
        assertTrue(LspFormatOnSave.applies(s, "rust", "rust"), "only that language");
        assertTrue(LspFormatOnSave.toggleLanguage(s, "go"), "on again");
        assertTrue(s.getLspFormatOnSaveOff().isEmpty());
    }
}

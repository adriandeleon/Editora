package com.editora.ui;

import com.editora.editor.EditorBuffer;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.testfx.api.FxToolkit;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The actions on save tell their own edits from the user's (core editor review 2026-11-29, finding 3): the JS/TS
 * round (organize, ESLint's fixes, format) and the Java one share this.
 */
@Tag("fx")
class SaveActionRunFxTest {

    @BeforeAll
    static void bootToolkit() throws Exception {
        FxToolkit.registerPrimaryStage();
    }

    @Test
    void onlyTheActionsOwnEditsKeepTheRoundClean() throws Exception {
        FxTestSupport.runOnFx(() -> {
            EditorBuffer b = new EditorBuffer();
            try {
                b.setInitialContent("a\n");
                SaveActionRun run = new SaveActionRun(b);
                assertTrue(run.onlyActionsEdited(), "nothing happened yet");
                b.getArea().insertText(0, "organized ");
                run.stepDone(true);
                run.stepDone(false); // a step that changed nothing
                b.getArea().insertText(0, "formatted ");
                run.stepDone(true);
                assertTrue(run.onlyActionsEdited(), "every change was an action's");

                SaveActionRun typed = new SaveActionRun(b);
                b.getArea().appendText("typed");
                typed.stepDone(false); // the step dropped its result because of it
                b.getArea().insertText(0, "x");
                typed.stepDone(true);
                assertFalse(typed.onlyActionsEdited(), "the user typed during the round");

                SaveActionRun after = new SaveActionRun(b);
                b.getArea().insertText(0, "y");
                after.stepDone(true);
                b.getArea().appendText("!"); // typed after the last action, before the save
                assertFalse(after.onlyActionsEdited());
            } finally {
                b.dispose();
            }
        });
    }
}

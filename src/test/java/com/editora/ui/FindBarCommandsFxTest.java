package com.editora.ui;

import javafx.scene.control.Label;
import javafx.stage.Stage;

import org.fxmisc.richtext.CodeArea;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static com.editora.i18n.Messages.tr;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Each find bar that is not the editor's has a command of its own: it opens the bar, and run again while the
 * bar is open it steps to the next match.
 */
@Tag("fx")
@org.junit.jupiter.api.extension.ExtendWith(ConsoleFindInPlace.class)
class FindBarCommandsFxTest {

    private static FxWindowFixture fx;

    @BeforeAll
    static void window() throws Exception {
        FxTestSupport.bootToolkit();
        fx = FxWindowFixture.create();
    }

    @AfterAll
    static void close() throws Exception {
        if (fx != null) {
            fx.dispose();
        }
        fx = null;
    }

    private static String echo() {
        StatusBar statusBar = FxTestSupport.field(fx.controller, "statusBar");
        return FxTestSupport.<Label>field(statusBar, "echo").getText();
    }

    /** Runs {@code command} twice over {@code console}: the bar opens on the first match, then steps to the second. */
    private static void opensThenSteps(String command, CodeArea console, ConsoleFindBar bar) {
        MainController c = fx.controller;
        console.replaceText("alpha one\nalpha two\n");
        console.moveTo(0);
        assertFalse(bar.isShowing(), command);
        assertTrue(c.registry.run(command));
        assertTrue(bar.isShowing(), command + " opens its bar");
        bar.field().setText("alpha");
        assertEquals(tr("find.count", 1, "2"), bar.countText(), command);
        assertTrue(c.registry.run(command));
        assertEquals(tr("find.count", 2, "2"), bar.countText(), command + " again steps to the next match");
        bar.close();
    }

    @Test
    void theRunExternalToolsDebugAndTestConsolesEachHaveAFindCommand() throws Exception {
        FxTestSupport.runOnFx(() -> {
            MainController c = fx.controller;
            RunPanel run = c.runCoordinator.panel();
            opensThenSteps("run.findInOutput", FxTestSupport.field(run, "output"), FxTestSupport.field(run, "findBar"));

            ExternalToolPanel tools = c.externalToolCoordinator.panel();
            opensThenSteps(
                    "externalTool.findInOutput",
                    FxTestSupport.field(tools, "output"),
                    FxTestSupport.field(tools, "findBar"));

            TestRunnerPanel tests = c.testRunCoordinator.panel();
            opensThenSteps(
                    "test.findInOutput", FxTestSupport.field(tests, "detail"), FxTestSupport.field(tests, "findBar"));

            c.config.getSettings().setDebugSupport(true);
            try {
                DebugPanel debug = c.debugCoordinator.panel();
                opensThenSteps(
                        "debug.findInConsole",
                        FxTestSupport.field(debug, "console"),
                        FxTestSupport.field(debug, "consoleFindBar"));
            } finally {
                c.config.getSettings().setDebugSupport(false);
            }
        });
    }

    /**
     * Release review RUN-16: Run: Filter Output showed the bar, but what was typed next did not reach its field —
     * the tool window took the keyboard after the bar asked for it.
     */
    @Test
    void theRunFilterCommandLeavesTheKeyboardInItsField() throws Exception {
        MainController c = fx.controller;
        RunPanel run = FxTestSupport.callOnFx(() -> c.runCoordinator.panel());
        javafx.scene.control.TextField pattern =
                FxTestSupport.field(FxTestSupport.callOnFx(() -> run.filter().bar()), "pattern");
        try {
            FxTestSupport.runOnFx(() -> {
                javafx.scene.Node editor = c.activeArea();
                if (editor != null) {
                    editor.requestFocus();
                }
                assertTrue(c.registry.run("run.filterOutput"));
                assertTrue(run.filter().isOpen(), "the bar opens");
            });
            // What the command queued (the tool window shown and given the keyboard) runs, as before the next key.
            for (int i = 0; i < 4; i++) {
                FxTestSupport.drainFx();
            }
            FxTestSupport.runOnFx(() -> assertTrue(
                    pattern == pattern.getScene().getFocusOwner(),
                    "the Filter field has the keyboard, not "
                            + pattern.getScene().getFocusOwner()));
        } finally {
            FxTestSupport.runOnFx(() -> {
                if (run.filter().isOpen()) {
                    run.toggleFilter();
                }
            });
        }
    }

    @Test
    void theOutputCommandSaysWhenThereIsNoConsoleAndTheLogCommandOpensTheLogWithItsBar() throws Exception {
        FxTestSupport.runOnFx(() -> {
            MainController c = fx.controller;
            assertTrue(c.registry.run("buildOutput.find"));
            assertEquals(tr("status.output.noConsole"), echo(), "nothing has run yet: there is no console to search");

            assertTrue(c.registry.run("debugLog.find"));
            DebugLogWindow log = FxTestSupport.field(c, "debugLogWindow");
            Stage stage = FxTestSupport.field(log, "stage");
            try {
                assertTrue(stage.isShowing(), "the command shows the log");
                ConsoleFindBar bar = FxTestSupport.field(log, "findBar");
                assertTrue(bar.isShowing(), "with its find bar open");
            } finally {
                stage.hide();
            }
        });
    }
}

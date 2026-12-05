package com.editora.ui;

import java.util.ArrayList;
import java.util.List;

import javafx.scene.Scene;
import javafx.scene.control.Hyperlink;
import javafx.scene.control.Tooltip;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.StackPane;
import javafx.stage.Stage;

import com.editora.editor.EditorBuffer;
import com.editora.text.LspDiagnostic;
import org.fxmisc.richtext.CodeArea;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static com.editora.i18n.Messages.tr;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The problem tooltip's AI links: Fix with AI and Explain while AI actions are available, each putting the caret on
 * the problem before it runs its command; none while AI is off.
 */
@Tag("fx")
class AiProblemTooltipFxTest {

    private static final String SOURCE = "class A {\n    void f() {\n        int y = value;\n    }\n}\n";

    @BeforeAll
    static void boot() throws Exception {
        FxTestSupport.bootToolkit();
    }

    private record Shown(EditorBuffer buffer, Stage stage, List<String> ran) implements AutoCloseable {
        @Override
        public void close() throws Exception {
            FxTestSupport.runOnFx(() -> {
                stage.hide();
                buffer.dispose();
            });
        }
    }

    private static Shown open(boolean ai) throws Exception {
        List<String> ran = new ArrayList<>();
        return FxTestSupport.callOnFx(() -> {
            EditorBuffer b = new EditorBuffer();
            b.setContent(SOURCE);
            b.setLanguageOverride("java");
            Stage stage = new Stage();
            stage.setScene(new Scene(new StackPane(b.getNode()), 700, 400));
            stage.show();
            b.setLspActive(true);
            b.setLspDiagnostics(List.of(new LspDiagnostic(
                    2, 16, 2, 21, LspDiagnostic.Severity.ERROR, "cannot find symbol value", "", "javac")));
            b.setAiCommandRunner(ran::add);
            b.setAiActionsEnabled(ai);
            return new Shown(b, stage, ran);
        });
    }

    private static Tooltip tooltip(EditorBuffer b) throws Exception {
        return FxTestSupport.callOnFx(() -> FxTestSupport.field(FxTestSupport.field(b, "lspAssists"), "lspTooltip"));
    }

    @Test
    void fixWithAiPutsTheCaretOnTheProblemAndRunsTheFix() throws Exception {
        try (Shown shown = open(true)) {
            CodeArea area = FxTestSupport.callOnFx(() -> shown.buffer().getArea());
            moveOver(area, 2, 18);
            Tooltip tip = tooltip(shown.buffer());
            assertNotNull(tip);
            assertTrue(FxTestSupport.callOnFx(tip::isShowing));
            HBox links = (HBox) FxTestSupport.callOnFx(tip::getGraphic);
            assertNotNull(links, "AI on: the tooltip has its links");
            List<String> texts = FxTestSupport.callOnFx(() -> links.getChildren().stream()
                    .map(n -> ((Hyperlink) n).getText())
                    .toList());
            assertEquals(List.of(tr("lsp.hover.fixWithAi"), tr("lsp.hover.explainWithAi")), texts);

            FxTestSupport.runOnFx(() -> ((Hyperlink) links.getChildren().getFirst()).fire());
            assertEquals(List.of("ai.fixSelection"), shown.ran());
            assertEquals(2, FxTestSupport.callOnFx(area::getCurrentParagraph), "the caret is on the problem");
            assertFalse(FxTestSupport.callOnFx(tip::isShowing));
        }
    }

    @Test
    void withAiOffTheTooltipIsJustTheMessage() throws Exception {
        try (Shown shown = open(false)) {
            CodeArea area = FxTestSupport.callOnFx(() -> shown.buffer().getArea());
            moveOver(area, 2, 18);
            Tooltip tip = tooltip(shown.buffer());
            assertNotNull(tip);
            assertTrue(FxTestSupport.callOnFx(tip::getText).contains("cannot find symbol value"));
            assertNull(FxTestSupport.callOnFx(tip::getGraphic));
            FxTestSupport.runOnFx(tip::hide);
        }
    }

    /** A pointer move over column {@code col} of {@code line} in {@code view}, as the scene would deliver it. */
    private static void moveOver(CodeArea view, int line, int col) throws Exception {
        FxTestSupport.runOnFx(() -> {
            view.layout();
            int at = view.getAbsolutePosition(line, col);
            var screen = view.getCharacterBoundsOnScreen(at, at + 1).orElseThrow();
            double sx = screen.getMinX() + 1;
            double sy = screen.getMinY() + screen.getHeight() / 2;
            var inScene = view.localToScene(view.screenToLocal(sx, sy));
            view.fireEvent(new MouseEvent(
                    MouseEvent.MOUSE_MOVED,
                    inScene.getX(),
                    inScene.getY(),
                    sx,
                    sy,
                    MouseButton.NONE,
                    0,
                    false,
                    false,
                    false,
                    false,
                    false,
                    false,
                    false,
                    false,
                    false,
                    false,
                    null));
        });
    }
}

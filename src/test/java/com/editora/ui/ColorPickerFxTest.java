package com.editora.ui;

import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.BooleanSupplier;

import javafx.event.Event;
import javafx.geometry.Point2D;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.input.PickResult;
import javafx.scene.paint.Color;

import com.editora.editor.EditorBuffer;
import com.editora.editor.lsp.ColorPickerPopup;
import com.editora.lsp.FakeLanguageServer;
import com.editora.lsp.LspTestHooks;
import com.editora.testkit.Await;
import com.editora.text.ColorChoice;
import org.eclipse.lsp4j.ColorInformation;
import org.eclipse.lsp4j.ColorPresentation;
import org.eclipse.lsp4j.ColorPresentationParams;
import org.eclipse.lsp4j.Position;
import org.eclipse.lsp4j.Range;
import org.eclipse.lsp4j.ServerCapabilities;
import org.eclipse.lsp4j.TextEdit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static com.editora.i18n.Messages.tr;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The colour picker through the real wiring, over a scripted server: a swatch (clicked, or {@code lsp.pickColor} at
 * the caret) opens the picker; each picked colour is sent as {@code textDocument/colorPresentation} for the literal's
 * range; the chosen form's edit and its additional edits are written as one undo step; text changed since the picker
 * opened is never edited; and a server that offers no form gets the literal's own hex form.
 */
@Tag("fx")
class ColorPickerFxTest {

    private static final String CSS = "a { color: #ff0000; }\nb { color: red; }\n";

    @TempDir
    Path root;

    private LspCoordinatorFixture fx;

    @BeforeEach
    void setUp() throws Exception {
        ServerCapabilities caps = LspTestHooks.caps();
        caps.setColorProvider(Boolean.TRUE);
        fx = new LspCoordinatorFixture(root, caps);
        FxTestSupport.runOnFx(() -> fx.coordinator.setServerAvailableForTest("css", true));
    }

    @AfterEach
    void tearDown() throws Exception {
        FxTestSupport.runOnFx(() -> {
            ColorPickerPopup p = picker();
            if (p != null) {
                p.hide();
            }
        });
        fx.close();
    }

    private static Range range(int line, int from, int to) {
        return new Range(new Position(line, from), new Position(line, to));
    }

    /** What vscode-css-language-server offers, worked out from the colour asked for, plus an additional edit. */
    private static List<ColorPresentation> forms(ColorPresentationParams p) {
        var c = p.getColor();
        int r = (int) Math.round(c.getRed() * 255);
        int g = (int) Math.round(c.getGreen() * 255);
        int b = (int) Math.round(c.getBlue() * 255);
        String rgb = "rgb(" + r + ", " + g + ", " + b + ")";
        String hex = String.format(Locale.ROOT, "#%02x%02x%02x", r, g, b);
        ColorPresentation withNote = new ColorPresentation("hwb(" + hex + ")");
        withNote.setTextEdit(new TextEdit(p.getRange(), "/*hwb*/" + hex));
        withNote.setAdditionalTextEdits(List.of(new TextEdit(range(0, 0, 0), "/* picked */ ")));
        ColorPresentation plain = new ColorPresentation(rgb); // no text edit: the label is written over the literal
        ColorPresentation hexForm = new ColorPresentation(hex);
        hexForm.setTextEdit(new TextEdit(p.getRange(), hex));
        return List.of(plain, hexForm, withNote);
    }

    private EditorBuffer openWithSwatches() throws Exception {
        EditorBuffer b = fx.open("a.css", CSS);
        FakeLanguageServer server = fx.server();
        server.documentColorResponse = List.of(
                new ColorInformation(range(0, 11, 18), new org.eclipse.lsp4j.Color(1, 0, 0, 1)),
                new ColorInformation(range(1, 11, 14), new org.eclipse.lsp4j.Color(1, 0, 0, 1)));
        server.colorPresentationHandler = ColorPickerFxTest::forms;
        fx.run(() -> fx.coordinator.html.requestColors(b, b.getPath()));
        await("the swatches drawn", () -> swatches(b).size() == 2);
        fx.layout();
        return b;
    }

    private ColorPickerPopup picker() {
        return FxTestSupport.field(fx.coordinator.html, "picker");
    }

    private void await(String what, BooleanSupplier done) throws Exception {
        boolean held = Await.holdsWithin(
                FxTestSupport.unchecked(() -> {
                    fx.settle();
                    return FxTestSupport.callOnFx(done::getAsBoolean);
                }),
                Duration.ofSeconds(10));
        if (!held) {
            throw new AssertionError("timed out waiting for " + what + "; statuses " + fx.host.statuses);
        }
    }

    private List<String> labels() throws Exception {
        return FxTestSupport.callOnFx(
                () -> picker().choices().stream().map(ColorChoice::label).toList());
    }

    @Test
    void thePickedColoursFormsAreAskedAndTheChosenOneIsWrittenAsOneUndoStep() throws Exception {
        EditorBuffer b = openWithSwatches();
        FakeLanguageServer server = fx.server();
        fx.caret(b, 0, 14);
        fx.run(() -> fx.coordinator.pickColorAtCaret());
        await(
                "the server's forms of the colour as it is",
                () -> picker() != null
                        && picker().isShowing()
                        && picker().choices().size() == 3);
        assertEquals(List.of("rgb(255, 0, 0)", "#ff0000", "hwb(#ff0000)"), labels());
        assertEquals(
                "#ff0000",
                FxTestSupport.callOnFx(() -> picker().selected().label()),
                "the form the literal is written in is preselected");
        ColorPresentationParams first = server.colorPresentations.getFirst();
        assertEquals(range(0, 11, 18), first.getRange(), "the literal's whole range");

        FxTestSupport.runOnFx(() -> picker().setColor(Color.rgb(0, 0, 255, 0.5)));
        await(
                "the forms of the picked colour",
                () -> picker().choices().stream().anyMatch(c -> c.label().equals("#0000ff")));
        var asked = server.colorPresentations.getLast();
        assertEquals(0.0, asked.getColor().getRed(), 1e-9);
        assertEquals(1.0, asked.getColor().getBlue(), 1e-9);
        assertEquals(0.5, asked.getColor().getAlpha(), 1e-9);

        FxTestSupport.runOnFx(() -> {
            picker().select(2);
            picker().apply();
        });
        fx.settle();
        assertEquals("/* picked */ a { color: /*hwb*/#0000ff; }\nb { color: red; }\n", FxTestSupport.callOnFx(b::text));
        assertFalse(FxTestSupport.callOnFx(() -> picker().isShowing()), "writing closes the picker");
        assertEquals(tr("status.colorPicker.written", "hwb(#0000ff)"), fx.host.lastStatus());

        FxTestSupport.runOnFx(() -> b.getArea().undo());
        assertEquals(CSS, FxTestSupport.callOnFx(b::text), "one undo takes back the edit and its additional edit");
    }

    @Test
    void theKeyboardMovesThroughTheFormsAndEnterWritesOne() throws Exception {
        EditorBuffer b = openWithSwatches();
        fx.caret(b, 1, 12);
        fx.run(() -> fx.coordinator.pickColorAtCaret());
        await("the forms", () -> picker() != null && picker().choices().size() == 3);
        assertEquals(
                "rgb(255, 0, 0)",
                FxTestSupport.callOnFx(() -> picker().selected().label()),
                "a name matches no form: the server's first");
        // By keyboard: the hex field has the focus; Down/Up move the list, Enter writes.
        FxTestSupport.runOnFx(() -> {
            TextField hex = FxTestSupport.field(picker(), "hex");
            assertTrue(hex.isFocused(), "the hex field takes the keyboard");
            Event.fireEvent(hex, key(KeyCode.DOWN));
            Event.fireEvent(hex, key(KeyCode.DOWN));
            Event.fireEvent(hex, key(KeyCode.UP));
            assertEquals("#ff0000", picker().selected().label());
            Event.fireEvent(hex, key(KeyCode.ENTER));
        });
        fx.settle();
        assertEquals("a { color: #ff0000; }\nb { color: #ff0000; }\n", FxTestSupport.callOnFx(b::text));
    }

    @Test
    void escapeClosesWithoutWriting() throws Exception {
        EditorBuffer b = openWithSwatches();
        fx.caret(b, 1, 12);
        fx.run(() -> fx.coordinator.pickColorAtCaret());
        await("the forms", () -> picker() != null && picker().choices().size() == 3);
        FxTestSupport.runOnFx(() -> Event.fireEvent(FxTestSupport.field(picker(), "hex"), key(KeyCode.ESCAPE)));
        fx.settle();
        assertFalse(FxTestSupport.callOnFx(() -> picker().isShowing()));
        assertEquals(CSS, FxTestSupport.callOnFx(b::text));
    }

    private static KeyEvent key(KeyCode code) {
        return new KeyEvent(KeyEvent.KEY_PRESSED, "", "", code, false, false, false, false);
    }

    @Test
    void textChangedSinceThePickerOpenedIsNeverEdited() throws Exception {
        EditorBuffer b = openWithSwatches();
        fx.caret(b, 0, 14);
        fx.run(() -> fx.coordinator.pickColorAtCaret());
        await("the forms", () -> picker() != null && picker().choices().size() == 3);
        FxTestSupport.runOnFx(() -> b.getArea().insertText(0, "x {}\n"));
        FxTestSupport.runOnFx(() -> picker().apply());
        fx.settle();
        assertEquals("x {}\n" + CSS, FxTestSupport.callOnFx(b::text));
        assertEquals(tr("status.colorPicker.stale"), fx.host.lastStatus());
    }

    @Test
    void withNoFormFromTheServerAHexLiteralIsWrittenInItsOwnForm() throws Exception {
        EditorBuffer b = openWithSwatches();
        fx.server().colorPresentationHandler = p -> List.of();
        fx.caret(b, 0, 12);
        fx.run(() -> fx.coordinator.pickColorAtCaret());
        await("the fallback form", () -> picker() != null && picker().choices().size() == 1);
        FxTestSupport.runOnFx(() -> picker().setColor(Color.rgb(0, 0x80, 0)));
        await(
                "the fallback of the picked colour",
                () -> picker().choices().size() == 1
                        && picker().choices().getFirst().label().equals("#008000"));
        FxTestSupport.runOnFx(() -> picker().apply());
        fx.settle();
        assertEquals("a { color: #008000; }\nb { color: red; }\n", FxTestSupport.callOnFx(b::text));
    }

    @Test
    void noColourAtTheCaretSaysSo() throws Exception {
        EditorBuffer b = openWithSwatches();
        fx.caret(b, 0, 2);
        fx.run(() -> fx.coordinator.pickColorAtCaret());
        assertEquals(tr("status.colorPicker.none"), fx.host.lastStatus());
        assertTrue(picker() == null || !FxTestSupport.callOnFx(() -> picker().isShowing()));
    }

    @Test
    void clickingASwatchOpensThePickerForItsLiteral() throws Exception {
        EditorBuffer b = openWithSwatches();
        FakeLanguageServer server = fx.server();
        FxTestSupport.runOnFx(() -> {
            Label second = swatches(b).stream() // the lower one: line 1's
                    .max(java.util.Comparator.comparingDouble(
                            l -> l.localToScene(l.getBoundsInLocal()).getMinY()))
                    .orElseThrow();
            var bounds = second.localToScene(second.getBoundsInLocal());
            Point2D inArea = b.getArea().sceneToLocal(bounds.getCenterX(), bounds.getCenterY());
            Event.fireEvent(
                    b.getArea(),
                    new MouseEvent(
                            b.getArea(),
                            b.getArea(),
                            MouseEvent.MOUSE_CLICKED,
                            inArea.getX(),
                            inArea.getY(),
                            0,
                            0,
                            MouseButton.PRIMARY,
                            1,
                            false,
                            false,
                            false,
                            false,
                            false,
                            false,
                            false,
                            true,
                            false,
                            true,
                            new PickResult(b.getArea(), inArea.getX(), inArea.getY())));
        });
        await("the picker for the clicked swatch", () -> picker() != null && picker().isShowing());
        await("its forms", () -> !server.colorPresentations.isEmpty());
        assertEquals(range(1, 11, 14), server.colorPresentations.getFirst().getRange(), "the second line's `red`");
        assertNotNull(FxTestSupport.callOnFx(() -> picker().selected()));
    }

    private static List<Label> swatches(EditorBuffer b) {
        List<Label> out = new ArrayList<>();
        for (Node n : b.getArea().lookupAll(".inlay")) {
            if (n instanceof Label l && l.getStyleClass().stream().anyMatch(c -> c.startsWith("swatch-"))) {
                out.add(l);
            }
        }
        return out;
    }
}

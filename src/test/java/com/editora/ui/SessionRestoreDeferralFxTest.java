package com.editora.ui;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.function.BooleanSupplier;

import javafx.scene.control.Label;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;

import com.editora.editor.EditorBuffer;
import com.editora.testkit.Await;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;

import static com.editora.i18n.Messages.tr;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The session's <b>background</b> files are filled only after the selected file has had a frame to paint —
 * and, crucially, they are still all filled.
 *
 * <p>{@code fillSessionFiles} restores one buffer per pulse, which kept those fills landing on the FX thread
 * inside the very pulses that lay out and render the file the user asked for, pushing back the frame they are
 * waiting for. It now yields a couple of frames after the first (front-loaded) file before continuing.
 *
 * <p>The risk that buys is the one worth pinning: the continuation moved onto an {@code AnimationTimer}, so a
 * bug there would strand every background file empty forever — a far worse outcome than the milliseconds it
 * saves. Hence both directions are asserted: not-yet-filled on the first frame, all-filled once settled.
 */
@Tag("fx")
@Tag("windows-fx")
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class SessionRestoreDeferralFxTest {

    private static final String SELECTED_TEXT = "selected-file-content\n";
    private static final String BACKGROUND_TEXT = "background-file-content\n";

    @BeforeAll
    void setUp() throws Exception {
        FxTestSupport.bootToolkit();
    }

    @Test
    void backgroundSessionFilesAreDeferredPastTheFirstFrameButStillAllRestored() throws Exception {
        Path dir = Files.createTempDirectory("editora-session-deferral");
        Path selected = Files.writeString(dir.resolve("selected.txt"), SELECTED_TEXT);
        Path background1 = Files.writeString(dir.resolve("background1.txt"), BACKGROUND_TEXT);
        Path background2 = Files.writeString(dir.resolve("background2.txt"), BACKGROUND_TEXT);
        seedSession(dir, selected, background1, background2);

        List<Integer> filledOnFirstFrame = new ArrayList<>();
        FxWindowFixture fx = FxWindowFixture.create(
                dir,
                false,
                false,
                false,
                List.of(),
                controller ->
                        // Same runnable as the build, so no queued runLater/pulse has executed: nothing is filled yet.
                        filledOnFirstFrame.add(filledBufferCount(controller)));
        try {
            assertEquals(0, filledOnFirstFrame.get(0), "no session file should be filled during the build itself");

            // Settle: every one of the three files must end up with its content, the front-loaded one and
            // the two that now wait on animation frames alike.
            assertTrue(
                    waitUntil(() -> filledBufferCount(fx.controller) == 3),
                    "all 3 session files should be restored; got " + filledBufferCount(fx.controller));
        } finally {
            fx.dispose();
        }
    }

    @Test
    void restoredEditableFileRefreshesTemporaryReadOnlyStatus() throws Exception {
        Path dir = Files.createTempDirectory("editora-session-read-only-status");
        Path selected = Files.writeString(dir.resolve("selected.txt"), SELECTED_TEXT);
        seedSession(dir, selected);

        List<Boolean> initialViewMode = new ArrayList<>();
        List<Boolean> initialEditable = new ArrayList<>();
        FxWindowFixture fx = FxWindowFixture.create(dir, false, false, false, List.of(), controller -> {
            EditorBuffer buffer = selectedBuffer(controller);
            initialViewMode.add(buffer.isViewMode());
            initialEditable.add(buffer.isEditable());
        });
        try {
            assertEquals(List.of(false), initialViewMode, "loading shell must not present itself as View Mode");
            assertEquals(List.of(false), initialEditable, "loading shell must still reject edits");
            assertTrue(
                    waitUntil(() -> selectedBufferIsLoadedAndEditable(fx.controller)),
                    "restored buffer should finish loading as editable");

            StatusBar statusBar = FxTestSupport.field(fx.controller, "statusBar");
            Label readOnly = FxTestSupport.field(statusBar, "readOnly");
            assertEquals(tr("statusbar.editable"), FxTestSupport.callOnFx(readOnly::getText));
            assertFalse(FxTestSupport.callOnFx(() -> readOnly.getStyleClass().contains("active")));
        } finally {
            fx.dispose();
        }
    }

    private static boolean selectedBufferIsLoadedAndEditable(MainController controller) {
        EditorBuffer buffer = selectedBuffer(controller);
        return !buffer.getContent().isEmpty() && buffer.isEditable();
    }

    private static EditorBuffer selectedBuffer(MainController controller) {
        TabPane tabPane = FxTestSupport.field(controller, "tabPane");
        Tab selected = tabPane.getSelectionModel().getSelectedItem();
        return (EditorBuffer) selected.getUserData();
    }

    /** How many open editor buffers currently hold their file's text. */
    private static int filledBufferCount(MainController controller) {
        TabPane tabPane = FxTestSupport.field(controller, "tabPane");
        int filled = 0;
        for (Tab tab : tabPane.getTabs()) {
            if (tab.getUserData() instanceof EditorBuffer buffer
                    && !buffer.getContent().isEmpty()) {
                filled++;
            }
        }
        return filled;
    }

    /** Waits for {@code condition}, read on the FX thread, to hold; false only after {@link Await#DEFAULT_TIMEOUT}. */
    private static boolean waitUntil(BooleanSupplier condition) throws Exception {
        return Await.holdsWithin(() -> onFx(condition::getAsBoolean), Await.DEFAULT_TIMEOUT);
    }

    /** Seeds a session whose open files are {@code files}, with the first one active. */
    private static void seedSession(Path dir, Path... files) throws Exception {
        StringBuilder open = new StringBuilder();
        for (Path f : files) {
            if (!open.isEmpty()) {
                open.append(',');
            }
            open.append("{\"path\":\"")
                    .append(FxTestSupport.json(f.toAbsolutePath()))
                    .append("\"}");
        }
        Files.writeString(
                dir.resolve("workspace-state.json"),
                "{\"schemaVersion\":1,\"openFiles\":[" + open + "],\"activeFile\":\""
                        + FxTestSupport.json(files[0].toAbsolutePath()) + "\"}");
    }

    /** {@code probe}'s answer, read on the FX thread, for a condition {@link Await} checks. */
    private static <T> T onFx(Callable<T> probe) {
        try {
            return FxTestSupport.callOnFx(probe);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }
}

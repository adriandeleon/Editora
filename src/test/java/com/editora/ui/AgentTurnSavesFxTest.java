package com.editora.ui;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

import javafx.scene.control.Button;

import com.editora.editor.EditorBuffer;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static com.editora.i18n.Messages.tr;
import static org.junit.jupiter.api.Assertions.assertEquals;

/** Save All on a turn's summary saves the open files the turn left unsaved, and says how it went. */
@Tag("fx")
class AgentTurnSavesFxTest {

    @BeforeAll
    static void bootToolkit() throws Exception {
        FxTestSupport.bootToolkit();
    }

    private static EditorBuffer buffer(boolean dirty) {
        EditorBuffer b = new EditorBuffer();
        b.setContent("text\n");
        if (dirty) {
            b.getArea().appendText("more\n");
        }
        return b;
    }

    @Test
    void theOpenUnsavedFilesAreSavedAndTheStatusCountsThem() throws Exception {
        List<String> status = new ArrayList<>();
        List<EditorBuffer> saved = new ArrayList<>();
        FxTestSupport.runOnFx(() -> {
            EditorBuffer dirty = buffer(true);
            EditorBuffer clean = buffer(false);
            EditorBuffer failing = buffer(true);
            Map<Path, EditorBuffer> open =
                    Map.of(Path.of("/p/A"), dirty, Path.of("/p/B"), clean, Path.of("/p/F"), failing);
            AgentTurnSaves.save(
                    List.of(Path.of("/p/A"), Path.of("/p/B"), Path.of("/p/Closed"), Path.of("/p/F")),
                    open::get,
                    b -> {
                        saved.add(b);
                        return CompletableFuture.completedFuture(b != failing);
                    },
                    status::add);
            assertEquals(List.of(dirty, failing), saved, "a clean buffer and a closed file are not saved");
        });
        FxTestSupport.drainFx();
        assertEquals(List.of(tr("status.agent.saveFailed", 1, 1)), status);
    }

    @Test
    void nothingToSaveSaysSo() throws Exception {
        List<String> status = new ArrayList<>();
        FxTestSupport.runOnFx(() -> AgentTurnSaves.save(
                List.of(Path.of("/p/Closed")), p -> null, b -> CompletableFuture.completedFuture(true), status::add));
        assertEquals(List.of(tr("status.agent.nothingToSave")), status);
    }

    @Test
    void allSavedAndAFailedSaveCountsAsNotSaved() throws Exception {
        List<String> status = new ArrayList<>();
        FxTestSupport.runOnFx(() -> {
            EditorBuffer a = buffer(true);
            EditorBuffer b = buffer(true);
            AgentTurnSaves.save(
                    List.of(Path.of("/a"), Path.of("/b")),
                    p -> p.equals(Path.of("/a")) ? a : b,
                    buf -> buf == a
                            ? CompletableFuture.completedFuture(true)
                            : CompletableFuture.failedFuture(new java.io.IOException("disk full")),
                    status::add);
        });
        FxTestSupport.drainFx();
        assertEquals(List.of(tr("status.agent.saveFailed", 1, 1)), status);
    }

    @Test
    void theSummarysSaveAllComesAfterKeepAllAndRunsOnce() throws Exception {
        FxTestSupport.runOnFx(() -> {
            int[] saves = {0};
            AgentTurnSummary summary =
                    new AgentTurnSummary(2, () -> {}, () -> {}, () -> {}, l -> {}).withSaveAll(() -> saves[0]++);
            List<String> labels = summary.lookupAll(".button").stream()
                    .map(n -> ((Button) n).getText())
                    .toList();
            assertEquals(
                    List.of(
                            tr("agent.summary.keepAll"),
                            tr("agent.summary.saveAll"),
                            tr("agent.summary.review"),
                            tr("agent.summary.undo")),
                    labels);
            Button save =
                    (Button) summary.lookupAll(".button").stream().toList().get(1);
            save.fire();
            save.fire();
            assertEquals(1, saves[0]);
        });
    }
}

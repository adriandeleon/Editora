package com.editora.ui;

import java.lang.ref.WeakReference;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Set;

import javafx.scene.Scene;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.stage.Stage;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A Map whose window is first laid out by an icon snapshot (the icon warm-up's, at the pulse that shows the window)
 * keeps drawing its card area. The draw in that layout pass met icons it had not rasterised and snapshotted them on
 * the spot, nesting the scene's first synchronisation inside its own layout pass: the card area was marked dirty
 * while the scene had no dirty list yet and was never synchronised again, so cards opened later never reached the
 * screen and every closed card stayed held by it (MapCardCostFxTest: "19 of 24 closed cards still reachable").
 */
@Tag("fx")
class MapIconSnapshotFxTest {

    @TempDir
    Path temp;

    @BeforeAll
    static void boot() throws Exception {
        FxTestSupport.bootToolkit();
    }

    @Test
    void aMapFirstLaidOutByAnIconSnapshotStillLetsAClosedCardGo() throws Exception {
        Path project = Files.createDirectories(temp.resolve("project")).toRealPath();
        Files.createDirectories(project.resolve("docs"));
        Path file = Files.writeString(project.resolve("Main.java"), "class Main {\n    void run() {}\n}\n");
        Path readme = Files.writeString(project.resolve("README.md"), "# Readme\n");
        Files.writeString(project.resolve("build.gradle"), "plugins {}\n");
        List<ProjectMapModel.Entry> entries = ProjectMapModel.loadVisible(project, Set.of(project), false);
        Stage[] stage = new Stage[1];
        ProjectMapView view = FxTestSupport.callOnFx(() -> {
            ProjectMapView made = new ProjectMapView(path -> {}, path -> false, path -> false);
            stage[0] = new Stage();
            stage[0].setScene(new Scene(new StackPane(made), 1000, 700));
            stage[0].show();
            made.setRoot(project);
            Region surface = FxTestSupport.field(made, "surface");
            FxTestSupport.call(surface, "setEntries", new Class<?>[] {List.class, Set.class}, entries, Set.of(project));
            made.cards.openFileCard(readme); // a card coming in: its bounds settle while the scene synchronises
            // The warm-up's snapshot, before any pulse: the draw it lays out needs icons nothing has rasterised yet.
            surface.snapshot(null, null);
            return made;
        });
        try {
            OnFx.pulses(10);
            WeakReference<ProjectMapPreview> closed = openAndClose(view, file);
            assertTrue(collected(closed), "the closed card is let go: the card area is still synchronised");
        } finally {
            FxTestSupport.runOnFx(() -> {
                view.dispose();
                stage[0].close();
            });
        }
    }

    /** Opens {@code file}'s card, waits for its text, closes it; the card itself is held by nothing here. */
    private static WeakReference<ProjectMapPreview> openAndClose(ProjectMapView view, Path file) throws Exception {
        ProjectMapPreview card = FxTestSupport.callOnFx(() -> view.cards.openFileCard(file));
        OnFx.until(() -> card.editor().getLength() > 0, "the card's text", Duration.ofSeconds(30));
        OnFx.pulses(10);
        assertFalse(FxTestSupport.callOnFx(() -> view.cards.openCards().isEmpty()), "the card is open on the map");
        FxTestSupport.runOnFx(() -> view.cards.close(card));
        OnFx.pulses(10);
        return new WeakReference<>(card);
    }

    /** Collects a few times, a few pulses apart; whether {@code ref} was cleared. */
    private static boolean collected(WeakReference<?> ref) throws Exception {
        for (int i = 0; i < 5 && ref.get() != null; i++) {
            System.gc();
            OnFx.pulses(5);
        }
        assertNull(ref.get(), "a closed card is still reachable");
        return true;
    }
}

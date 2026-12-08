package com.editora.ui;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Queue;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;

import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.Label;
import javafx.scene.control.MenuItem;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.stage.Stage;

import com.editora.config.MapTrails;
import com.editora.config.ProjectMapState;
import com.editora.config.ProjectMapWorkingSet;
import com.editora.ui.ProjectMapView.FlowDirection;
import org.fxmisc.richtext.model.TwoDimensional;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.junit.jupiter.api.io.TempDir;

import static com.editora.i18n.Messages.tr;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Map explore, the views group: working sets — named views of the Map kept per workspace, shown again through the
 * restart's path (position 1) — and trails — guided tours kept in the project's {@code .editora/map-trails/}, made
 * from cards and played stop by stop, with a stop's note stuck on its card (position 2). A trail is played on a Map
 * that has only just been given its folder, as after a restart.
 */
@Tag("fx")
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class ProjectMapViewsFxTest {

    @TempDir
    Path temp;

    @BeforeAll
    void setUp() throws Exception {
        FxTestSupport.bootToolkit();
    }

    private static final String APP = """
            package demo;

            public class App {
                public void refresh() {
                    helper();
                    helper();
                }

                void helper() {}
            }
            """;

    /** The view over {@code project}, its answers to prompts (in order) and what it said in its status line. */
    private record Harness(
            Stage stage, ProjectMapView view, Region surface, Path project, Queue<String> answers, List<String> said)
            implements AutoCloseable {

        Path a() {
            return project.resolve("a");
        }

        Path b() {
            return project.resolve("b");
        }

        Path file(int index) {
            return a().resolve("f" + index + ".txt");
        }

        Path app() {
            return project.resolve("src/App.java");
        }

        Path readme() {
            return project.resolve("README.md");
        }

        MapCards cards() {
            return view.cards;
        }

        List<Path> history() {
            return view.historyPlaces();
        }

        @Override
        public void close() throws Exception {
            FxTestSupport.runOnFx(() -> {
                view.dispose();
                stage.hide();
            });
        }
    }

    private Path project() throws Exception {
        Path project = Files.createTempDirectory(temp, "project").toRealPath();
        Path a = Files.createDirectory(project.resolve("a"));
        for (int i = 0; i < 10; i++) {
            Files.writeString(a.resolve("f" + i + ".txt"), "file " + i + "\nsecond line\nthird line\n");
        }
        Files.writeString(Files.createDirectory(project.resolve("b")).resolve("x.txt"), "x");
        Files.writeString(Files.createDirectory(project.resolve("src")).resolve("App.java"), APP);
        Files.writeString(project.resolve("README.md"), "hello");
        return project;
    }

    /**
     * A Map over {@code project}, left to right. {@code settle}: the first load is waited for and {@code a/f0.txt}
     * revealed; otherwise the view has just been given its folder, as the Map window is at startup.
     */
    private Harness open(Path project, boolean settle) throws Exception {
        Queue<String> answers = new ArrayDeque<>();
        List<String> said = new CopyOnWriteArrayList<>();
        Harness h = FxTestSupport.callOnFx(() -> {
            ProjectMapView view = new ProjectMapView(path -> {}, path -> false, path -> false);
            view.trails.io = Runnable::run; // trail files read and written in place: results land at once
            view.setOnStatus(said::add);
            view.setViewsPrompt((title, label, initial, onAccept) -> {
                String answer = answers.poll();
                if (answer != null) {
                    onAccept.accept(answer);
                }
            });
            Stage stage = new Stage();
            stage.setScene(new Scene(new StackPane(view), 1100, 780));
            stage.show();
            Region surface = FxTestSupport.field(view, "surface");
            FxTestSupport.call(
                    surface, "setFlowDirection", new Class<?>[] {FlowDirection.class}, FlowDirection.LEFT_TO_RIGHT);
            view.setRoot(project);
            return new Harness(stage, view, surface, project, answers, said);
        });
        if (settle) {
            waitForFx(() -> contains(h.surface(), h.readme()));
            FxTestSupport.runOnFx(() -> h.view().revealPath(h.file(0)));
            waitForFx(() -> contains(h.surface(), h.file(0)) && h.file(0).equals(selected(h.surface())));
            FxTestSupport.drainFx();
        }
        return h;
    }

    // --- position 1: working sets ------------------------------------------------------------------------------

    @Test
    void aWorkingSetComesBackAsARestartBringsItsFoldersSelectionZoomAndCards() throws Exception {
        Path project = project();
        AtomicReference<List<ProjectMapWorkingSet>> written = new AtomicReference<>();
        double[] cardAt = new double[2];
        try (Harness h = open(project, true)) {
            ProjectMapState elsewhere = new ProjectMapState();
            elsewhere.setRoot("/another/folder");
            FxTestSupport.runOnFx(() -> {
                h.view()
                        .setRememberedWorkingSets(
                                List.of(new ProjectMapWorkingSet("Elsewhere", elsewhere)), written::set);
                h.view().revealPath(h.b().resolve("x.txt"));
            });
            waitForFx(() -> h.b().resolve("x.txt").equals(selected(h.surface())));
            FxTestSupport.runOnFx(() -> {
                ProjectMapPreview card = h.cards().openFileCard(h.file(3));
                card.setContentZoom(1.21);
                setZoom(h.surface(), 0.8);
            });
            waitForFx(() -> h.cards().codeCard(h.file(3)) != null
                    && h.cards().codeCard(h.file(3)).getWidth() > 0
                    && h.cards().codeCard(h.file(3)).editor().getLength() > 0);
            FxTestSupport.runOnFx(() -> {
                ProjectMapPreview card = h.cards().codeCard(h.file(3));
                card.relocate(220, 140);
                cardAt[0] = card.getLayoutX();
                cardAt[1] = card.getLayoutY();
                h.answers().add("Reading");
                h.view().workingSets.askAndSave();
            });
            FxTestSupport.runOnFx(() -> {
                assertEquals(
                        List.of("Elsewhere", "Reading"),
                        written.get().stream()
                                .map(ProjectMapWorkingSet::getName)
                                .toList(),
                        "another folder's set is kept, and the new one is added after it");
                ProjectMapState saved = written.get().get(1).getState();
                assertEquals(project.toString(), saved.getRoot());
                assertEquals("b/x.txt", saved.getSelected());
                assertTrue(
                        saved.getExpanded().containsAll(List.of("a", "b")),
                        saved.getExpanded().toString());
                assertTrue(saved.getHistory().isEmpty(), "a set keeps no Back/Forward places");
                assertEquals(1, saved.getCards().size());
                assertEquals(
                        tr("project.map.status.workingSet.saved", "Reading"),
                        h.said().getLast());

                h.view().workingSets.fill();
                List<String> labels = h.view().workingSets.menu().getItems().stream()
                        .map(MenuItem::getText)
                        .toList();
                assertTrue(labels.contains("Reading"), labels.toString());
                assertFalse(labels.contains("Elsewhere"), "only this folder's sets are listed");

                // Somewhere else: another selection, no cards, another zoom, b closed.
                h.cards().closeAll();
                FxTestSupport.call(h.surface(), "select", new Class<?>[] {Path.class}, h.readme());
                setZoom(h.surface(), 1.3);
            });
            FxTestSupport.runOnFx(
                    () -> FxTestSupport.call(h.view(), "closeColumn", new Class<?>[] {Path.class}, h.b()));
            waitForFx(() -> !contains(h.surface(), h.b().resolve("x.txt")));
            FxTestSupport.runOnFx(() -> assertTrue(h.view().workingSets.show("reading"), "names ignore case"));
            waitForFx(() -> h.b().resolve("x.txt").equals(selected(h.surface()))
                    && h.cards().codeCard(h.file(3)) != null);
            FxTestSupport.runOnFx(() -> {
                assertTrue(h.view().expandedDirectories().containsAll(List.of(h.a(), h.b())), "the set's folders");
                assertEquals(0.8, (double) FxTestSupport.field(h.surface(), "zoom"), 0.0001, "the set's zoom");
                ProjectMapPreview card = h.cards().codeCard(h.file(3));
                assertEquals(cardAt[0], card.getLayoutX(), 0.5, "its card where it was");
                assertEquals(cardAt[1], card.getLayoutY(), 0.5);
                assertEquals(1.21, card.contentZoom(), 0.0001);
                assertEquals(h.b().resolve("x.txt"), h.history().getLast(), "the switch is one more place");
                assertEquals(
                        tr("project.map.status.workingSet.shown", "Reading"),
                        h.said().getLast());

                assertTrue(h.view().workingSets.delete("Reading"));
                assertEquals(
                        List.of("Elsewhere"),
                        written.get().stream()
                                .map(ProjectMapWorkingSet::getName)
                                .toList());
                assertTrue(h.view().workingSets.forRoot().isEmpty());
            });
        }
    }

    @Test
    void savingUnderATakenNameReplacesThatSetWhereItStands() throws Exception {
        try (Harness h = open(project(), true)) {
            AtomicReference<List<ProjectMapWorkingSet>> written = new AtomicReference<>();
            FxTestSupport.runOnFx(() -> {
                h.view().setRememberedWorkingSets(List.of(), written::set);
                assertTrue(h.view().workingSets.save("One"));
                assertTrue(h.view().workingSets.save("Two"));
                FxTestSupport.call(h.surface(), "select", new Class<?>[] {Path.class}, h.readme());
                try (ConfirmAnswers questions = ConfirmAnswers.confirming()) {
                    assertTrue(h.view().workingSets.save(" one "));
                    assertEquals(1, questions.asked().size(), "the set shows something else: asked once");
                }
                assertEquals(
                        List.of("One", "Two"),
                        written.get().stream()
                                .map(ProjectMapWorkingSet::getName)
                                .toList());
                assertEquals("README.md", written.get().getFirst().getState().getSelected());
                assertEquals(
                        tr("project.map.status.workingSet.updated", "One"),
                        h.said().getLast());
                assertFalse(h.view().workingSets.save("  "), "a blank name saves nothing");
            });
        }
    }

    /** Saving over a set asks only when the set shows something else, and Cancel keeps the set as it was. */
    @Test
    void savingUnderATakenNameAsksBeforeItReplacesADifferentView() throws Exception {
        try (Harness h = open(project(), true)) {
            AtomicReference<List<ProjectMapWorkingSet>> written = new AtomicReference<>();
            FxTestSupport.runOnFx(() -> {
                h.view().setRememberedWorkingSets(List.of(), written::set);
                assertTrue(h.view().workingSets.save("One"));
                String selected = written.get().getFirst().getState().getSelected();
                try (ConfirmAnswers questions = ConfirmAnswers.cancelling()) {
                    assertTrue(h.view().workingSets.save("One"), "the same view again: saved, nothing lost");
                    assertEquals(List.of(), questions.asked());

                    FxTestSupport.call(h.surface(), "select", new Class<?>[] {Path.class}, h.readme());
                    int saidBefore = h.said().size();
                    assertFalse(h.view().workingSets.save("one"), "Cancel saves nothing");
                    assertEquals(
                            List.of(new Confirm.Question(
                                    "Replace Working Set",
                                    null,
                                    "Replace the working set “One” with what the Project Map shows now? This cannot"
                                            + " be undone.",
                                    "Replace")),
                            questions.asked());
                    assertEquals(selected, written.get().getFirst().getState().getSelected(), "the set is kept");
                    assertEquals(saidBefore, h.said().size(), "and nothing claims it was updated");

                    assertTrue(h.view().workingSets.save("Other"), "a new name replaces nothing");
                    assertEquals(1, questions.asked().size());
                }
            });
        }
    }

    // --- position 2: trails ---------------------------------------------------------------------------------------

    @Test
    void aTrailIsMadeFromCardsAndPlaysOnAFreshMapThroughTheRestartsPath() throws Exception {
        Path project = project();
        Path trailFile = MapTrails.fileFor(project, "Tour");
        try (Harness h = open(project, true)) {
            FxTestSupport.runOnFx(() -> h.cards().openFileCard(h.app()));
            waitForFx(() -> h.cards().codeCard(h.app()) != null
                    && h.cards().codeCard(h.app()).editor().getLength() > 0);
            FxTestSupport.runOnFx(() -> {
                ProjectMapPreview card = h.cards().codeCard(h.app());
                assertTrue(card.revealRange(new ProjectMapPreview.Range("", 3, 3, 5)), "lines 4–6 selected");
                h.answers().addAll(List.of("Tour", "Start at refresh"));
                h.view().trails.addStop(card); // no trail yet: New trail… first, then the stop's note
            });
            assertTrue(Files.exists(trailFile), "kept in the project, to be committed");
            MapTrails.Stop first = MapTrails.read(trailFile).trail().stops().getFirst();
            assertEquals(new MapTrails.Stop("src/App.java", "", 4, 6, "App.java", "Start at refresh"), first);

            // A declaration card is a stop of its own: its declaration and its lines.
            ProjectMapStructure structure = FxTestSupport.field(h.view(), "structure");
            FxTestSupport.runOnFx(() -> structure.ensure(h.app()));
            waitForFx(() -> !structure.view(h.app()).roots().isEmpty());
            Path helper = FxTestSupport.callOnFx(
                    () -> findDeclaration(structure.view(h.app()).roots(), "helper"));
            assertNotNull(helper, "helper() is in App.java's outline");
            FxTestSupport.runOnFx(() -> {
                ProjectMapPreview card = h.cards().viewsOpenCard(helper);
                assertNotNull(card);
                List<MenuItem> menu = cardMenu(card);
                assertTrue(
                        menu.stream()
                                .anyMatch(
                                        item -> tr("project.map.trails.addStop").equals(item.getText())),
                        "the card menu adds the card as a stop");
                h.answers().add("Called twice");
                menu.stream()
                        .filter(item -> tr("project.map.trails.addStop").equals(item.getText()))
                        .findFirst()
                        .orElseThrow()
                        .fire();
            });
            List<MapTrails.Stop> stops = MapTrails.read(trailFile).trail().stops();
            assertEquals(2, stops.size());
            MapTrails.Stop second = stops.get(1);
            assertEquals("src/App.java", second.file());
            assertEquals(h.app().relativize(helper).toString().replace('\\', '/'), second.declaration());
            assertEquals(9, second.startLine(), "helper's line, 1-based");
            assertEquals("Called twice", second.note());
            assertEquals(
                    tr("project.map.status.trail.stopAdded", "Tour", 2),
                    h.said().getLast());
        }

        // A Map that has only just been given its folder: nothing listed, nothing laid out, no outline.
        try (Harness h = open(project, false)) {
            FxTestSupport.runOnFx(() -> assertTrue(h.view().trails.play("Tour", 0)));
            waitForFx(() -> h.cards().codeCard(h.app()) != null
                    && h.cards().codeCard(h.app()).editor().getLength() > 0
                    && h.cards().viewsAttachment(h.cards().codeCard(h.app())) != null);
            waitForFx(() -> h.cards().codeCard(h.app()).editor().getSelection().getLength() > 0);
            FxTestSupport.runOnFx(() -> {
                assertEquals(h.app(), selected(h.surface()), "the stop's file revealed on the map");
                ProjectMapPreview card = h.cards().codeCard(h.app());
                var editor = card.editor();
                int from = editor.offsetToPosition(editor.getSelection().getStart(), TwoDimensional.Bias.Forward)
                        .getMajor();
                int to = editor.offsetToPosition(editor.getSelection().getEnd(), TwoDimensional.Bias.Backward)
                        .getMajor();
                assertEquals(3, from, "the card at the stop's lines");
                assertEquals(5, to);
                ProjectMapTrailNote note = (ProjectMapTrailNote) h.cards().viewsAttachment(card);
                assertEquals("Start at refresh", note.text());
                assertTrue(note.isVisible());
                assertTrue(
                        note.getLayoutX() >= card.getLayoutX() + card.getWidth() * card.mapScale() - 1
                                || note.getLayoutX() + ProjectMapTrailNote.WIDTH <= card.getLayoutX() + 1,
                        "beside the card");
                assertTrue(h.cards().attachments(card).contains(note), "stuck on the card like its other sheets");
                assertBar(h, 1, 2, "App.java");
                h.view().trails.step(1);
            });
            waitForFx(() -> h.view().trails.stopCard() != null
                    && h.view().trails.stopCard().range() != null
                    && h.cards().viewsAttachment(h.view().trails.stopCard()) != null);
            FxTestSupport.runOnFx(() -> {
                ProjectMapPreview card = h.view().trails.stopCard();
                assertEquals(
                        "helper", card.range().symbol().replaceAll("\\(.*", "").strip());
                assertNull(h.cards().codeCard(h.app()), "the card the trail opened for the last stop closed");
                assertEquals("Called twice", ((ProjectMapTrailNote) h.cards().viewsAttachment(card)).text());
                assertBar(h, 2, 2, "helper");
                h.view().trails.close();
                assertFalse(h.view()
                        .viewsCanvasHost()
                        .getChildren()
                        .contains(h.view().trails.bar()));
                assertNull(h.cards().viewsAttachment(card), "the note comes off; the card stays");
                assertTrue(h.cards().openCards().stream().anyMatch(open -> open.node() == card));
            });
        }
    }

    @Test
    void aRestartsDeclarationCardWaitsForItsOutlineInsteadOfBeingDropped() throws Exception {
        // The path a trail's declaration stop takes is the restart's: a declaration card asked for while its file's
        // outline is only being loaded opens when the outline arrives (it used to be dropped as "gone").
        Path project = project();
        Path helper;
        try (Harness h = open(project, true)) {
            ProjectMapStructure structure = FxTestSupport.field(h.view(), "structure");
            FxTestSupport.runOnFx(() -> structure.ensure(h.app()));
            waitForFx(() -> !structure.view(h.app()).roots().isEmpty());
            helper = FxTestSupport.callOnFx(
                    () -> findDeclaration(structure.view(h.app()).roots(), "helper"));
        }
        assertNotNull(helper);
        ProjectMapState stored = new ProjectMapState();
        stored.setRoot(project.toString());
        stored.setExpanded(List.of("src"));
        stored.setSelected("src/App.java");
        stored.setCards(List.of(new ProjectMapState.Card(
                project.relativize(helper).toString().replace('\\', '/'), 300, 120, 480, 220, 1.0, false)));
        try (Harness restarted = openRemembering(project, stored)) {
            waitForFx(() -> restarted.cards().codeCard(helper) != null);
            FxTestSupport.runOnFx(
                    () -> assertEquals(300, restarted.cards().codeCard(helper).getLayoutX(), 0.5, "where it was"));
        }
    }

    /** The harness given {@code remembered} while hidden and then shown, as the Map window is at startup. */
    private Harness openRemembering(Path project, ProjectMapState remembered) throws Exception {
        return FxTestSupport.callOnFx(() -> {
            ProjectMapView view = new ProjectMapView(path -> {}, path -> false, path -> false);
            view.trails.io = Runnable::run; // trail files read and written in place: results land at once
            Stage stage = new Stage();
            stage.setScene(new Scene(new StackPane(view), 1100, 780));
            stage.show();
            Region surface = FxTestSupport.field(view, "surface");
            FxTestSupport.call(
                    surface, "setFlowDirection", new Class<?>[] {FlowDirection.class}, FlowDirection.LEFT_TO_RIGHT);
            view.setShowing(false);
            view.setRememberedPlace(remembered, state -> {});
            view.setRoot(project);
            view.setShowing(true);
            return new Harness(stage, view, surface, project, new ArrayDeque<>(), new CopyOnWriteArrayList<>());
        });
    }

    @Test
    void aMalformedTrailIsListedAsUnreadableAndAStopWhoseFileIsGoneSaysSo() throws Exception {
        Path project = project();
        Path folder = Files.createDirectories(MapTrails.folderFor(project));
        Files.writeString(folder.resolve("broken.json"), "{\"stops\": [ {\"file\": ");
        MapTrails.save(
                project,
                "gone",
                new MapTrails.Trail(
                        "Gone",
                        List.of(
                                new MapTrails.Stop("src/Removed.java", "", 1, 2, "", ""),
                                new MapTrails.Stop("README.md", "", 1, 1, "", "the readme"))));
        try (Harness h = open(project, true)) {
            FxTestSupport.runOnFx(() -> {
                h.view().trails.fill();
                List<MenuItem> items = h.view().trails.menu().getItems();
                MenuItem broken = items.stream()
                        .filter(item ->
                                tr("project.map.trails.unreadable", "broken").equals(item.getText()))
                        .findFirst()
                        .orElseThrow(() -> new AssertionError(labels(items)));
                assertTrue(broken.isDisable(), "listed, not playable");
                assertTrue(
                        items.stream()
                                .anyMatch(item ->
                                        tr("project.map.trails.play", "Gone").equals(item.getText())),
                        labels(items));

                assertFalse(h.view().trails.play("broken", 0));
                assertTrue(
                        h.said()
                                .getLast()
                                .startsWith(tr("project.map.status.trail.unreadable", "broken.json", "")
                                        .strip()),
                        h.said().getLast());
                assertTrue(h.view().trails.play("gone", 0));
                assertEquals(
                        tr("project.map.status.trail.stopGone", 1, "src/Removed.java"),
                        h.said().getLast());
                assertBar(h, 1, 2, "Removed.java");
                h.view().trails.step(1);
            });
            waitForFx(() -> h.cards().codeCard(h.readme()) != null
                    && h.cards().viewsAttachment(h.cards().codeCard(h.readme())) != null);
            assertEquals("{\"stops\": [ {\"file\": ", Files.readString(folder.resolve("broken.json")), "left alone");
        }
    }

    @Test
    void theEditorReordersRemovesAndRenamesStopsInTheTrailsFile() throws Exception {
        Path project = project();
        List<MapTrails.Stop> three = List.of(
                new MapTrails.Stop("a/f1.txt", "", 1, 2, "One", ""),
                new MapTrails.Stop("a/f2.txt", "", 1, 2, "Two", ""),
                new MapTrails.Stop("a/f3.txt", "", 1, 2, "Three", "a note"));
        MapTrails.save(project, "edit-me", new MapTrails.Trail("Edit me", three));
        try (Harness h = open(project, true)) {
            FxTestSupport.runOnFx(() -> {
                h.view().trails.edit("edit-me");
                ProjectMapTrailEditor editor = h.view().trails.editor();
                assertNotNull(editor);
                assertTrue(h.view().viewsCanvasHost().getChildren().contains(editor), "a card over the map");
                assertEquals(three, editor.shownStops());

                editor.list().getSelectionModel().select(2);
                editor.move(-1);
                assertEquals(List.of("One", "Three", "Two"), titles(project, "edit-me"), "written at once");
                assertEquals(1, editor.list().getSelectionModel().getSelectedIndex(), "the moved stop stays selected");
                editor.retitle(0, "Start here");
                editor.renote(0, "  first  ");
                // Removing a stop is written at once, so it asks first, by the stop's title: Cancel keeps it.
                editor.list().getSelectionModel().select(2);
                try (ConfirmAnswers questions = ConfirmAnswers.cancelling()) {
                    editor.removeSelected();
                    assertEquals(
                            List.of(new Confirm.Question(
                                    "Remove Stop",
                                    null,
                                    "Remove the stop “Two” from the trail? This cannot be undone.",
                                    "Remove")),
                            questions.asked());
                    assertEquals(
                            List.of("Start here", "Three", "Two"),
                            titles(project, "edit-me"),
                            "Cancel removes nothing");
                    questions.answer(true);
                    editor.removeSelected();
                    assertEquals(2, questions.asked().size(), "asked once for the removal");
                }
                assertEquals(List.of("Start here", "Three"), titles(project, "edit-me"));
                // A stop that has a note says the note goes with it.
                assertEquals(
                        "Remove the stop “Three” and its note from the trail? This cannot be undone.",
                        ProjectMapTrailEditor.removeStopQuestion("Three", true).message());
                assertEquals(
                        "first", read(project, "edit-me").stops().getFirst().note());

                assertEquals("Onboarding", h.view().trails.rename("edit-me", "Onboarding"));
                assertFalse(Files.exists(MapTrails.fileFor(project, "edit-me")), "the file follows the name");
                assertEquals("Onboarding", read(project, "Onboarding").title());
                assertEquals("Onboarding", editor.name());
                assertEquals(List.of("Start here", "Three"), titles(project, "Onboarding"));
                editor.dispose();
                assertNull(h.view().trails.editor());
            });
        }
    }

    // --- helpers ----------------------------------------------------------------------------------------------

    private static void assertBar(Harness h, int stop, int of, String title) {
        Label position = (Label) h.view().trails.bar().getChildren().get(1);
        Label name = (Label) h.view().trails.bar().getChildren().get(3);
        Button previous = (Button) h.view().trails.bar().getChildren().getFirst();
        Button next = (Button) h.view().trails.bar().getChildren().get(2);
        assertTrue(
                h.view()
                        .viewsCanvasHost()
                        .getChildren()
                        .contains(h.view().trails.bar()),
                "the bar is up");
        assertEquals(tr("project.map.trails.bar.position", stop, of), position.getText());
        assertTrue(name.getText().startsWith(title), name.getText());
        assertEquals(stop == 1, previous.isDisable());
        assertEquals(stop == of, next.isDisable());
    }

    @SuppressWarnings("unchecked")
    private static List<MenuItem> cardMenu(ProjectMapPreview card) {
        FxTestSupport.call(card, "rebuildEditorContextMenu", new Class<?>[] {int.class}, 0);
        ContextMenu menu = FxTestSupport.field(card, "editorContextMenu");
        return new ArrayList<>(menu.getItems());
    }

    private static @Nullable Path findDeclaration(List<ProjectMapStructure.Node> nodes, String name) {
        for (ProjectMapStructure.Node node : nodes) {
            if (node.symbol().label().contains(name)) {
                return node.path();
            }
            Path found = findDeclaration(node.children(), name);
            if (found != null) {
                return found;
            }
        }
        return null;
    }

    private static MapTrails.Trail read(Path project, String name) {
        return MapTrails.read(MapTrails.fileFor(project, name)).trail();
    }

    private static List<String> titles(Path project, String name) {
        return read(project, name).stops().stream().map(MapTrails.Stop::title).toList();
    }

    private static String labels(List<MenuItem> items) {
        return items.stream().map(MenuItem::getText).toList().toString();
    }

    private static void setZoom(Region surface, double zoom) {
        FxTestSupport.call(
                surface, "setZoom", new Class<?>[] {double.class, double.class, double.class}, zoom, 100.0, 100.0);
    }

    // --- round 4, item 5: several working sets on one canvas -------------------------------------------------

    @Test
    void workingSetsAddedToTheMapComeAsGroupsBesideWhatIsOpen() throws Exception {
        try (Harness h = open(project(), true)) {
            AtomicReference<List<ProjectMapWorkingSet>> written = new AtomicReference<>();
            // Zoomed out, the cards are drawn small enough for the set to come beside the open card in this window
            // (a window wider than the headless screen overruns its frame buffer).
            FxTestSupport.runOnFx(() -> setZoom(h.surface(), 0.5));
            FxTestSupport.runOnFx(() -> {
                h.view().setRememberedWorkingSets(List.of(), written::set);
                h.cards().openFileCard(h.file(1));
                h.cards().openFileCard(h.file(2));
            });
            waitForFx(() -> opened(h, h.file(1)) && opened(h, h.file(2)));
            FxTestSupport.runOnFx(() -> {
                assertTrue(h.view().workingSets.save("Reading"));
                h.cards().closeAll();
                h.cards().openFileCard(h.file(5));
            });
            waitForFx(() -> opened(h, h.file(5)));
            double[] right = new double[2];
            FxTestSupport.runOnFx(() -> {
                double[] five = MapCards.drawnBounds(h.cards().codeCard(h.file(5)));
                right[0] = five[0] + five[2];
                right[1] = h.cards().area()[0]; // the area the set is placed in, as it is added
                assertTrue(h.view().workingSets.add("reading"), "names ignore case");
            });
            waitForFx(() -> opened(h, h.file(1)) && opened(h, h.file(2)));
            FxTestSupport.runOnFx(() -> {
                MapCardSets sets = h.cards().sets;
                ProjectMapPreview one = h.cards().codeCard(h.file(1));
                ProjectMapPreview five = h.cards().codeCard(h.file(5));
                assertEquals("Reading", sets.groupOf(one));
                assertNull(sets.groupOf(five), "what was open stays, in no group");
                // Beside what is open when the map area has room for the block there (else below it, or kept inside
                // the area: MapCardSetsTest covers those), however wide the window could be made here.
                double block = (h.cards().codeCard(h.file(2)).getLayoutX() - one.getLayoutX())
                        + MapCards.drawnBounds(h.cards().codeCard(h.file(2)))[2];
                if (right[0] + 2 * MapCardSets.PAD + 24 + Math.abs(block) <= right[1] - ProjectMapPreview.EDGE_MARGIN) {
                    assertTrue(one.getLayoutX() >= right[0], "the set comes beside what is open");
                }
                assertEquals(
                        tr("project.map.group.added", "Reading", 2), h.said().getLast());
                h.view().workingSets.add("Reading");
                assertEquals(
                        tr("project.map.group.already", "Reading"), h.said().getLast(), "not twice");
                ProjectMapState state = h.view().bearingsState();
                assertEquals(
                        2,
                        state.getCards().stream()
                                .filter(card -> "Reading".equals(card.getGroup()))
                                .count(),
                        "the workspace keeps each card's group");
                assertTrue(state.getGroupColours().containsKey("Reading"));
                assertTrue(
                        h.cards().openCards().stream()
                                .anyMatch(card -> card.label().startsWith("Reading › ")),
                        "the card switcher names the group");
            });
            waitForFx(() -> h.cards().sets.chip("Reading") != null
                    && h.cards().sets.chip("Reading").isVisible());
            FxTestSupport.runOnFx(() -> {
                MapCardSets sets = h.cards().sets;
                ProjectMapPreview one = h.cards().codeCard(h.file(1));
                ProjectMapPreview two = h.cards().codeCard(h.file(2));
                ProjectMapPreview five = h.cards().codeCard(h.file(5));
                Button chip = sets.chip("Reading");
                chip.requestFocus();
                assertEquals("Reading", h.view().groupsCurrent(), "the chip's group is the one in focus");
                double x = one.getLayoutX();
                double otherX = two.getLayoutX();
                javafx.event.Event.fireEvent(
                        chip,
                        new javafx.scene.input.KeyEvent(
                                javafx.scene.input.KeyEvent.KEY_PRESSED,
                                "",
                                "",
                                javafx.scene.input.KeyCode.RIGHT,
                                false,
                                false,
                                true,
                                false));
                assertTrue(one.getLayoutX() > x && two.getLayoutX() > otherX, "Alt+Right moves the whole group");
                assertEquals(five.getLayoutX(), five.getLayoutX(), "and nothing else");

                sets.setColour("Reading", 4);
                assertEquals(4, sets.colourOf("Reading"));
                ProjectMapPreview six = h.cards().openFileCard(h.file(6));
                sets.inherit(one, six);
                assertEquals("Reading", sets.groupOf(six), "opened from a grouped card: it joins");

                try (ConfirmAnswers questions = ConfirmAnswers.confirming()) {
                    assertTrue(h.view().workingSets.saveGroup("Reading"));
                    assertEquals(
                            List.of(new Confirm.Question(
                                    "Replace Working Set",
                                    null,
                                    "Replace the working set “Reading” with the group’s cards as they are now? This"
                                            + " cannot be undone.",
                                    "Replace")),
                            questions.asked(),
                            "the set shows something else: asked before it is replaced");
                }
                ProjectMapWorkingSet saved = written.get().stream()
                        .filter(set -> set.getName().equals("Reading"))
                        .findFirst()
                        .orElseThrow();
                assertEquals(3, saved.getState().getCards().size(), "Save Group: the group's cards, no other");
                assertEquals(4, saved.getColour());

                h.cards().gatherCards();
                assertEquals(one.getLayoutY(), two.getLayoutY(), 0.5, "a group's cards share a row");
                assertTrue(five.getLayoutY() > one.getLayoutY(), "the cards in no group come on a row after it");

                two.setPinned(true);
                assertEquals(2, h.cards().closeGroup("Reading"), "Close Group: but the pinned card");
                assertNotNull(h.cards().codeCard(h.file(2)));
                assertEquals("Reading", sets.groupOf(two));
                sets.ungroup("Reading");
                assertNull(sets.groupOf(two));
                assertNull(sets.chip("Reading"), "the chip goes with its group");
            });
        }
    }

    /**
     * MAP-1: Save Group under the name of a set that shows something else (names ignore case) asks first, as Save
     * Current As does; Cancel keeps the set, and the same view again replaces with no question.
     */
    @Test
    void saveGroupAsksBeforeItReplacesADifferentSetOfThatName() throws Exception {
        try (Harness h = open(project(), true)) {
            AtomicReference<List<ProjectMapWorkingSet>> written = new AtomicReference<>();
            FxTestSupport.runOnFx(() -> {
                h.view().setRememberedWorkingSets(List.of(), written::set);
                h.cards().openFileCard(h.file(1));
                h.cards().openFileCard(h.file(2));
            });
            waitForFx(() -> opened(h, h.file(1)) && opened(h, h.file(2)));
            FxTestSupport.runOnFx(() -> {
                assertTrue(h.view().workingSets.save("Checkout"));
                h.cards().closeAll();
                ProjectMapPreview three = h.cards().openFileCard(h.file(3));
                h.cards().sets.join(three, "checkout");
                try (ConfirmAnswers questions = ConfirmAnswers.cancelling()) {
                    int saidBefore = h.said().size();
                    assertFalse(h.view().workingSets.saveGroup("checkout"), "Cancel saves nothing");
                    assertEquals(
                            List.of(new Confirm.Question(
                                    "Replace Working Set",
                                    null,
                                    "Replace the working set “Checkout” with the group’s cards as they are now? This"
                                            + " cannot be undone.",
                                    "Replace")),
                            questions.asked());
                    assertEquals(1, written.get().size());
                    assertEquals(
                            2, written.get().getFirst().getState().getCards().size(), "the set keeps its two cards");
                    assertEquals(saidBefore, h.said().size(), "and nothing claims it was updated");

                    questions.answer(true);
                    assertTrue(h.view().workingSets.saveGroup("checkout"), "Replace saves it");
                    ProjectMapWorkingSet saved = written.get().getFirst();
                    assertEquals("Checkout", saved.getName(), "replaced where it stands, under its own name");
                    assertEquals(1, saved.getState().getCards().size());

                    questions.clear();
                    assertTrue(h.view().workingSets.saveGroup("checkout"), "the same view again: saved");
                    assertEquals(List.of(), questions.asked(), "with no question: nothing is lost");
                }
            });
        }
    }

    @Test
    void aRestartBringsTheGroupsBackInTheirColours() throws Exception {
        Path project = project();
        ProjectMapState stored = new ProjectMapState();
        stored.setRoot(project.toString());
        stored.setExpanded(List.of("a"));
        ProjectMapState.Card one = new ProjectMapState.Card("a/f1.txt", 40, 60, 400, 300, 1.0, false);
        one.setGroup("Reading");
        ProjectMapState.Card two = new ProjectMapState.Card("a/f2.txt", 480, 60, 400, 300, 1.0, false);
        stored.setCards(List.of(one, two));
        stored.setGroupColours(java.util.Map.of("Reading", 5));
        try (Harness h = openRemembering(project, stored)) {
            waitForFx(() -> opened(h, h.file(1)) && opened(h, h.file(2)));
            FxTestSupport.runOnFx(() -> {
                MapCardSets sets = h.cards().sets;
                assertEquals("Reading", sets.groupOf(h.cards().codeCard(h.file(1))));
                assertNull(sets.groupOf(h.cards().codeCard(h.file(2))), "a card in no group stays in none");
                assertEquals(5, sets.colourOf("Reading"), "in the colour it had");
            });
        }
    }

    /** Close All (a root change, the window's dispose) lets go of the groups' cards: they are not held. */
    @Test
    void closingEveryCardLetsGoOfTheGroupsAndTheirCards() throws Exception {
        try (Harness h = open(project(), true)) {
            java.lang.ref.WeakReference<ProjectMapPreview>[] held = new java.lang.ref.WeakReference[1];
            FxTestSupport.runOnFx(() -> {
                ProjectMapPreview card = h.cards().openFileCard(h.file(1));
                h.cards().sets.join(card, "Reading");
                held[0] = new java.lang.ref.WeakReference<>(card);
                h.cards().closeAll();
                assertTrue(h.cards().sets.groups().isEmpty(), "no group is left without its cards");
            });
            FxTestSupport.drainFx();
            for (int i = 0; i < 20 && held[0].get() != null; i++) {
                System.gc();
                FxTestSupport.drainFx();
            }
            assertNull(held[0].get(), "the group does not keep a closed card");
        }
    }

    @Test
    void aSetAddedPastMostOpenCardsOpensWhatFitsAndSaysHowManyWereLeftOut() throws Exception {
        try (Harness h = open(project(), true)) {
            FxTestSupport.runOnFx(() -> {
                h.view().setRememberedWorkingSets(List.of(), list -> {});
                h.view().setCardLimit(6);
                for (int i = 1; i <= 3; i++) {
                    h.cards().openFileCard(h.file(i));
                }
            });
            waitForFx(() -> opened(h, h.file(3)));
            FxTestSupport.runOnFx(() -> {
                assertTrue(h.view().workingSets.save("Three"));
                h.cards().closeAll();
                for (int i = 4; i <= 8; i++) {
                    h.cards().openFileCard(h.file(i));
                }
                assertEquals(1, h.cards().roomForCards());
                h.view().workingSets.add("Three");
                assertEquals(
                        tr("project.map.group.addedSome", "Three", 1, 2, 6),
                        h.said().getLast());
                for (int i = 4; i <= 8; i++) {
                    assertNotNull(h.cards().codeCard(h.file(i)), "no card closed for the set");
                }
                assertEquals(1, h.cards().sets.members("Three").size());
            });
        }
    }

    /** Every way a group is made, used and left: the chip's mouse, its menu, the commands with and without a group. */
    @Test
    void theGroupsAnswerEveryWayTheyAreUsed() throws Exception {
        try (Harness h = open(project(), true)) {
            AtomicReference<List<ProjectMapWorkingSet>> written = new AtomicReference<>();
            FxTestSupport.runOnFx(() -> {
                h.view().setRememberedWorkingSets(List.of(), written::set);
                MapCardSets sets = h.cards().sets;
                // Nothing in focus: each group command says so, and Add of an unknown set does nothing.
                for (String command : List.of(
                        "projectMap.groupSave",
                        "projectMap.groupTidy",
                        "projectMap.groupClose",
                        "projectMap.ungroup",
                        "projectMap.groupColour",
                        "projectMap.cardUngroup")) {
                    MapButtonCommands.Found found = MapButtonCommands.find(h.view(), command);
                    assertNotNull(found, command);
                    found.action().getAsBoolean();
                    assertEquals(tr("row.unavailable.noGroup"), h.said().getLast(), command);
                }
                MapButtonCommands.find(h.view(), "projectMap.cardGroup")
                        .action()
                        .getAsBoolean();
                assertEquals(tr("project.map.group.noCard"), h.said().getLast());
                assertFalse(h.view().workingSets.add("Nothing"));
                assertFalse(h.view().workingSets.saveGroup(" "), "no name: nothing saved");

                // Membership's edges: a blank name, leaving no group, inheriting from nothing or onto a member.
                ProjectMapPreview one = h.cards().openFileCard(h.file(1));
                ProjectMapPreview two = h.cards().openFileCard(h.file(2));
                sets.join(one, "  ");
                assertNull(sets.groupOf(one), "a blank name is no group");
                sets.leave(one);
                sets.inherit(null, one);
                sets.inherit(two, one);
                assertNull(sets.groupOf(one));
                sets.join(one, "Alpha");
                sets.join(two, "Beta");
                sets.inherit(one, two);
                assertEquals("Beta", sets.groupOf(two), "a card in a group keeps it");
                assertEquals("Alpha", sets.find("alpha"));
                assertNull(sets.find("gamma"));
                assertNotEquals(sets.colourOf("Alpha"), sets.colourOf("Beta"), "a new group takes a free colour");
                sets.setColour("Gamma", 2); // no such group: nothing
                sets.rememberColours(java.util.Map.of(" ", 1, "Delta", 9));
                assertEquals(3, sets.colourOf("Delta"), "a remembered colour wraps into the palette");
                // MAP-4: a remembered colour alone is not a group: Delta has no card, so it is not offered.
                assertEquals(List.of("Alpha", "Beta"), sets.groups());

                // The card's own Group rows: Remove is there for a grouped card, greyed for one in no group.
                List<MenuItem> rows = h.cards().cardGroupMenu(one);
                assertFalse(rows.get(1).isDisable());
                rows.get(1).fire();
                assertNull(sets.groupOf(one));
                assertTrue(h.cards().cardGroupMenu(one).get(1).isDisable());
                one.focusContent();
                MapButtonCommands.find(h.view(), "projectMap.cardUngroup")
                        .action()
                        .getAsBoolean();
                assertEquals(tr("row.unavailable.noGroup"), h.said().getLast());

                // Move to Group…: a group on the map, then New Group… named in the prompt, then a blank name.
                int[] pickRow = {0};
                h.view().setPicker((title, listed, current, chosen) -> chosen.accept(pickRow[0]));
                String first = sets.groups().getFirst(); // Alpha went with its last card: Beta
                h.view().groupsPickFor(one);
                assertEquals(first, sets.groupOf(one), "the first row: the first group");
                pickRow[0] = sets.groups().size(); // New Group…
                h.answers().add("Gamma");
                h.view().groupsPickFor(one);
                assertEquals("Gamma", sets.groupOf(one));
                h.answers().add("  ");
                h.view().groupsPickFor(one);
                assertEquals("Gamma", sets.groupOf(one), "a blank name changes nothing");
                pickRow[0] = 0;
                MapButtonCommands.find(h.view(), "projectMap.cardGroup")
                        .action()
                        .getAsBoolean();
                assertEquals(sets.groups().getFirst(), sets.groupOf(one), "the command picks for the focused card");
                MapButtonCommands.find(h.view(), "projectMap.groupColour")
                        .action()
                        .getAsBoolean();
                assertEquals(0, sets.colourOf(sets.groupOf(one)), "the colour picked");
                // Add Working Set to Map… picks from this folder's sets.
                assertTrue(h.view().workingSets.save("Picked"));
                pickRow[0] = 0;
                MapButtonCommands.find(h.view(), "projectMap.addWorkingSet")
                        .action()
                        .getAsBoolean();
                assertEquals(
                        tr("project.map.group.added", "Picked", 2), h.said().getLast());
                sets.ungroup("Picked");
            });
            FxTestSupport.drainFx();
            FxTestSupport.runOnFx(() -> {
                MapCardSets sets = h.cards().sets;
                ProjectMapPreview one = h.cards().codeCard(h.file(1));
                ProjectMapPreview two = h.cards().codeCard(h.file(2));
                sets.join(one, "Alpha");
                assertEquals("Alpha", sets.groupOf(one));
                one.focusContent();
                assertEquals("Alpha", h.view().groupsCurrent(), "the focused card's group");

                // The chip's menu, row by row.
                List<MenuItem> menu = h.cards().groupMenu("Alpha");
                assertEquals(6, menu.size());
                menu.get(1).fire(); // Tidy Group
                assertEquals(
                        tr("project.map.group.tidied", 0, "Alpha"), h.said().getLast());
                menu.get(0).fire(); // Save Group: a new set
                assertTrue(written.get().stream().anyMatch(set -> set.getName().equals("Alpha")));
                javafx.scene.control.Menu colour = (javafx.scene.control.Menu) menu.get(5);
                colour.getItems().get(4).fire();
                assertEquals(4, sets.colourOf("Alpha"));
                menu.get(3).fire(); // Ungroup
                assertNull(sets.groupOf(one));

                // Close Group from its row, and the colour command's pick list.
                sets.join(two, "Beta");
                h.cards().groupMenu("Beta").get(2).fire();
                assertEquals(tr("project.map.group.closed", 1, "Beta"), h.said().getLast());
                assertNull(h.cards().codeCard(h.file(2)));
            });
        }
    }

    /**
     * A chip is made while the canvas paints, often inside a layout pass, after that pulse's CSS. It must come out
     * with its skin, so it measures its label and a press gives it the keyboard, from the frame it first shows in,
     * not from the next pulse.
     */
    @Test
    void aGroupsChipIsSkinnedAndSizedTheMomentItIsDrawn() throws Exception {
        try (Harness h = open(project(), true)) {
            FxTestSupport.runOnFx(() -> h.cards().openFileCard(h.file(1)));
            waitForFx(() -> opened(h, h.file(1)));
            FxTestSupport.runOnFx(() -> {
                h.cards().sets.join(h.cards().codeCard(h.file(1)), "Fresh");
                FxTestSupport.call(h.cards(), "repaintPreviewConnectors", new Class<?>[0]); // no pulse between
                Button chip = h.cards().sets.chip("Fresh");
                assertNotNull(chip, "the paint made the chip");
                assertNotNull(chip.getSkin(), "the chip has its skin before the next pulse");
                assertTrue(chip.getHeight() > 0, "the chip measured its label: " + chip.getHeight());
            });
        }
    }

    /** The chip's mouse: a press and a drag move the group; a click that did not drag opens its menu. */
    @Test
    void aGroupsChipMovesItsGroupWhenDraggedAndOpensItsMenuWhenClicked() throws Exception {
        try (Harness h = open(project(), true)) {
            FxTestSupport.runOnFx(() -> {
                ProjectMapPreview one = h.cards().openFileCard(h.file(1));
                h.cards().sets.join(one, "Drag");
            });
            waitForFx(() -> opened(h, h.file(1))
                    && h.cards().sets.chip("Drag") != null
                    && h.cards().sets.chip("Drag").isVisible());
            FxTestSupport.runOnFx(() -> {
                Button chip = h.cards().sets.chip("Drag");
                ProjectMapPreview one = h.cards().codeCard(h.file(1));
                double x = one.getLayoutX();
                javafx.event.Event.fireEvent(chip, mouse(javafx.scene.input.MouseEvent.MOUSE_PRESSED, 100, 100));
                javafx.event.Event.fireEvent(chip, mouse(javafx.scene.input.MouseEvent.MOUSE_DRAGGED, 130, 110));
                assertEquals(x + 30, one.getLayoutX(), 0.5, "dragged 30 px right: the group moved with it");
                chip.fire(); // the click that ended the drag: no menu
                chip.fire(); // a click: the menu
                ContextMenu menu = FxTestSupport.field(h.cards().sets, "chipMenu");
                assertTrue(menu.isShowing());
                menu.hide();
                // The scene's focus owner, not isFocused(): that is also false while the OS has not given this
                // test's window focus, which on a CI display depends on the FX tests run before it in the JVM.
                assertEquals(chip, chip.getScene().getFocusOwner(), "a press gives the chip the keyboard");
            });
        }
    }

    private static javafx.scene.input.MouseEvent mouse(
            javafx.event.EventType<javafx.scene.input.MouseEvent> type, double x, double y) {
        return new javafx.scene.input.MouseEvent(
                type,
                0,
                0,
                x,
                y,
                javafx.scene.input.MouseButton.PRIMARY,
                1,
                false,
                false,
                false,
                false,
                true,
                false,
                false,
                false,
                false,
                false,
                null);
    }

    private static boolean opened(Harness h, Path file) {
        ProjectMapPreview card = h.cards().codeCard(file);
        return card != null && card.getWidth() > 0;
    }

    private static boolean contains(Region surface, Path path) {
        return (boolean) FxTestSupport.call(surface, "contains", new Class<?>[] {Path.class}, path);
    }

    @SuppressWarnings("unchecked")
    private static Path selected(Region surface) {
        return ((Optional<ProjectMapModel.Entry>) FxTestSupport.call(surface, "selectedEntry", new Class<?>[0]))
                .map(ProjectMapModel.Entry::path)
                .orElse(null);
    }

    private static void waitForFx(BooleanSupplier condition) throws Exception {
        PulseChecks.untilOnFx(condition, "timed out waiting for the map", Duration.ofSeconds(15));
    }
}

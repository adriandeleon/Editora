package com.editora.ui;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;

import javafx.scene.Node;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.Label;
import javafx.scene.control.Tab;

import com.editora.editor.EditorBuffer;
import com.editora.editor.TabContent;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static com.editora.i18n.Messages.tr;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The questions asked before a tab, or the whole window, closes — a pinned tab, a non-file tab with unsaved
 * work, quitting — answered every way, through the real dialogs.
 */
@Tag("fx")
class CloseCoordinatorFxTest {

    @BeforeAll
    static void boot() throws Exception {
        FxTestSupport.bootToolkit();
    }

    /** A non-file tab's content (a form, a diff being edited) whose unsaved state the test controls. */
    private static final class Form implements TabContent {
        boolean unsaved = true;
        boolean saveWorks = true;
        boolean saveClears = true;
        int saves;

        @Override
        public Node node() {
            return new Label("form");
        }

        @Override
        public String title() {
            return "Request 1";
        }

        @Override
        public boolean hasUnsavedChanges() {
            return unsaved;
        }

        @Override
        public boolean saveBeforeClose() {
            saves++;
            if (saveWorks && saveClears) {
                unsaved = false;
            }
            return saveWorks;
        }

        @Override
        public String closeSaveActionKey() {
            return "dialog.close"; // a content type may name its own save action
        }
    }

    private static Tab tabOf(Form form) {
        Tab tab = new Tab();
        tab.setUserData(form);
        tab.setContent(form.node());
        return tab;
    }

    private static final String FORM_HEADER = "dialog.unsaved.header";

    @Test
    void closingAPinnedTabAsksFirst(@TempDir Path dir) throws Exception {
        Path file = Files.writeString(dir.resolve("pinned.txt"), "text\n");
        try (WindowRig w = new WindowRig()) {
            w.open(file);
            Tab tab = FxTestSupport.callOnFx(() -> w.tabFor(file));
            FxTestSupport.runOnFx(() -> w.controller.pinned.add(tab));
            String header = tr("dialog.pinnedTab.header", "pinned.txt");

            CountDownLatch kept = w.answer(header, tr("dialog.cancel"));
            assertFalse(FxTestSupport.callOnFx(() -> w.controller.closes.confirmClose(tab)));
            w.async.await(kept, "the pinned-tab question");

            CountDownLatch closed = w.answer(header, tr("dialog.close"));
            assertTrue(FxTestSupport.callOnFx(() -> w.controller.closes.confirmClose(tab)));
            w.async.await(closed, "the pinned-tab question");
        }
    }

    @Test
    void aTabThatIsNotAFileIsAskedAboutOnlyWhileItHasUnsavedWork() throws Exception {
        try (WindowRig w = new WindowRig()) {
            CloseCoordinator closes = w.controller.closes;
            String header = tr(FORM_HEADER, "Request 1");
            FxTestSupport.runOnFx(() -> {
                Form clean = new Form();
                clean.unsaved = false;
                assertTrue(closes.confirmClose(tabOf(clean)), "nothing unsaved: no question");
                assertTrue(closes.confirmClose(null), "no tab at all");
                Tab foreign = new Tab();
                foreign.setUserData("not tab content");
                assertTrue(closes.confirmClose(foreign), "a tab with nothing to lose");
            });

            Form cancelled = new Form();
            CountDownLatch cancel = w.answer(header, tr("dialog.cancel"));
            assertFalse(FxTestSupport.callOnFx(() -> closes.confirmClose(tabOf(cancelled))));
            w.async.await(cancel, "the unsaved question");
            assertEquals(0, cancelled.saves);

            Form discarded = new Form();
            CountDownLatch discard = w.answer(header, tr("dialog.discard"));
            assertTrue(FxTestSupport.callOnFx(() -> closes.confirmClose(tabOf(discarded))));
            w.async.await(discard, "the unsaved question");
            assertEquals(0, discarded.saves, "Discard does not save");

            Form saved = new Form();
            CountDownLatch save = w.answer(header, tr("dialog.close"));
            assertTrue(FxTestSupport.callOnFx(() -> closes.confirmClose(tabOf(saved))));
            w.async.await(save, "the unsaved question, with the content's own save label");
            assertEquals(1, saved.saves);

            Form failing = new Form();
            failing.saveWorks = false;
            w.answer(header, tr("dialog.close"));
            assertFalse(
                    FxTestSupport.callOnFx(() -> closes.confirmClose(tabOf(failing))),
                    "a save that fails keeps the tab open");

            Form stillDirty = new Form();
            stillDirty.saveClears = false;
            w.answer(header, tr("dialog.close"));
            assertFalse(
                    FxTestSupport.callOnFx(() -> closes.confirmClose(tabOf(stillDirty))),
                    "so does a save that reports success but leaves work unsaved");
            assertEquals(1, stillDirty.saves);
        }
    }

    @Test
    void quittingIsConfirmed() throws Exception {
        try (WindowRig w = new WindowRig()) {
            CloseCoordinator closes = w.controller.closes;
            CountDownLatch cancel = w.answer(tr("dialog.quit.header"), tr("dialog.cancel"));
            assertFalse(FxTestSupport.callOnFx(() -> closes.confirmQuit()));
            w.async.await(cancel, "the quit question");

            CountDownLatch quit = w.answer(tr("dialog.quit.header"), tr("dialog.quit.button"));
            assertTrue(FxTestSupport.callOnFx(() -> closes.confirmQuit()));
            w.async.await(quit, "the quit question");
        }
    }

    @Test
    void closingTheWindowAsksAboutAnUnsavedFormOnceAndShowsItWhileAsking() throws Exception {
        try (WindowRig w = new WindowRig()) {
            CloseCoordinator closes = w.controller.closes;
            EditorArea area = w.field("editorArea");
            String header = tr(FORM_HEADER, "Request 1");
            Form form = new Form();
            Tab formTab = tabOf(form);
            Tab other = tabOf(cleanForm());
            FxTestSupport.runOnFx(() -> {
                area.add(formTab);
                area.add(other);
                area.select(other);
            });

            CountDownLatch cancel = w.answer(header, tr("dialog.cancel"));
            assertFalse(FxTestSupport.callOnFx(() -> closes.confirmCloseAll()), "Cancel keeps the window open");
            w.async.await(cancel, "the unsaved question");
            assertSame(formTab, FxTestSupport.callOnFx(area::selectedTab), "the tab in question was brought up");

            // Discard: the next validation pass finds the same unsaved state already approved and asks no more.
            CountDownLatch discard = w.answer(header, tr("dialog.discard"));
            assertTrue(FxTestSupport.callOnFx(() -> closes.confirmCloseAll()));
            w.async.await(discard, "the unsaved question");
            assertTrue(form.unsaved);
            assertEquals(0, form.saves);

            CountDownLatch save = w.answer(header, tr("dialog.close"));
            assertTrue(FxTestSupport.callOnFx(() -> closes.confirmCloseAll()));
            w.async.await(save, "the unsaved question");
            assertFalse(form.unsaved, "saved, so there is nothing left to ask about");
            assertEquals(1, form.saves);

            assertTrue(FxTestSupport.callOnFx(() -> closes.confirmCloseAll()), "nothing unsaved: no dialog at all");
        }
    }

    @Test
    void closingTheWindowWithAnEditedFileCanBeCancelledOrDiscarded(@TempDir Path dir) throws Exception {
        Path file = Files.writeString(dir.resolve("draft.txt"), "saved text\n");
        try (WindowRig w = new WindowRig()) {
            EditorBuffer buffer = w.open(file);
            FxTestSupport.runOnFx(() -> buffer.getArea().appendText("unsaved"));
            CloseCoordinator closes = w.controller.closes;
            String header = tr("dialog.unsaved.header", "draft.txt");

            CountDownLatch cancel = w.answer(header, tr("dialog.cancel"));
            assertFalse(FxTestSupport.callOnFx(() -> closes.confirmCloseAll()));
            w.async.await(cancel, "the unsaved question");

            CountDownLatch discard = w.answer(header, tr("dialog.discard"));
            assertTrue(FxTestSupport.callOnFx(() -> closes.confirmCloseAll()));
            w.async.await(discard, "the unsaved question");
            assertEquals("saved text\n", Files.readString(file), "Discard wrote nothing");
            assertTrue(FxTestSupport.callOnFx(buffer::isDirty));

            // A discard answered once is not a standing permission: the next attempt to close asks again.
            FxTestSupport.runOnFx(() -> buffer.getArea().appendText("!"));
            CountDownLatch again = w.answer(header, tr("dialog.cancel"));
            assertFalse(FxTestSupport.callOnFx(() -> closes.confirmCloseAll()));
            w.async.await(again, "the unsaved question, asked again");
        }
    }

    // --- the same questions answered through the hook, with no window ----------------------------------------

    @Test
    void theUnsavedQuestionOfATabIsAnsweredWithNoDialog() throws Exception {
        try (WindowRig w = new WindowRig();
                DialogAnswers answers = DialogAnswers.pressing(ButtonBar.ButtonData.CANCEL_CLOSE)) {
            CloseCoordinator closes = w.controller.closes;
            Confirm.Choice words = CloseCoordinator.unsavedQuestion("Request 1", "dialog.close");

            Form cancelled = new Form();
            assertFalse(FxTestSupport.callOnFx(() -> closes.confirmClose(tabOf(cancelled))), "Cancel keeps the tab");
            Dialogs.Asked asked = answers.only();
            assertEquals(words.title(), asked.title());
            assertEquals(words.header(), asked.header());
            assertEquals(
                    List.of(
                            new Dialogs.Answer(words.answer(0), ButtonBar.ButtonData.OTHER, true, false),
                            new Dialogs.Answer(words.answer(1), ButtonBar.ButtonData.OTHER, false, true),
                            new Dialogs.Answer(words.cancel(), ButtonBar.ButtonData.CANCEL_CLOSE, false, false)),
                    asked.answers(),
                    "the save action is the default; Discard is red and never the default");
            assertEquals(0, cancelled.saves);

            answers.nowClosing();
            Form closed = new Form();
            assertFalse(FxTestSupport.callOnFx(() -> closes.confirmClose(tabOf(closed))), "so does closing it");
            assertEquals(0, closed.saves);

            answers.nowPressing(tr("dialog.discard"));
            Form discarded = new Form();
            assertTrue(FxTestSupport.callOnFx(() -> closes.confirmClose(tabOf(discarded))));
            assertEquals(0, discarded.saves, "Discard does not save");
            assertTrue(discarded.unsaved);

            answers.nowPressing(words.answer(0));
            Form saved = new Form();
            assertTrue(FxTestSupport.callOnFx(() -> closes.confirmClose(tabOf(saved))));
            assertEquals(1, saved.saves, "the content's own save action saves");
            assertEquals(4, answers.asked().size());
        }
    }

    @Test
    void theUnsavedQuestionOfAFileAndTheQuitQuestionAreAnsweredWithNoDialog(@TempDir Path dir) throws Exception {
        Path file = Files.writeString(dir.resolve("draft.txt"), "saved text\n");
        try (WindowRig w = new WindowRig();
                DialogAnswers answers = DialogAnswers.pressing(ButtonBar.ButtonData.CANCEL_CLOSE)) {
            EditorBuffer buffer = w.open(file);
            FxTestSupport.runOnFx(() -> buffer.getArea().appendText("unsaved"));
            CloseCoordinator closes = w.controller.closes;
            Confirm.Choice words = CloseCoordinator.unsavedQuestion("draft.txt", "dialog.save");

            assertFalse(FxTestSupport.callOnFx(() -> closes.confirmCloseIfDirty(buffer)), "Cancel keeps the tab");
            assertEquals(words.header(), answers.only().header());
            assertEquals(
                    List.of(words.answer(0), words.answer(1), words.cancel()),
                    answers.only().answers().stream().map(Dialogs.Answer::label).toList());
            answers.nowClosing();
            assertFalse(FxTestSupport.callOnFx(() -> closes.confirmCloseIfDirty(buffer)), "so does closing it");

            answers.nowPressing(words.answer(1));
            assertTrue(FxTestSupport.callOnFx(() -> closes.confirmCloseIfDirty(buffer)), "Discard lets it close");
            assertEquals("saved text\n", Files.readString(file), "and writes nothing");

            answers.nowPressing(words.answer(0));
            assertTrue(FxTestSupport.callOnFx(() -> closes.confirmCloseIfDirty(buffer)), "Save saves, then closes");
            assertEquals("saved text\nunsaved", Files.readString(file));
            assertFalse(FxTestSupport.callOnFx(buffer::isDirty));

            // Quit, naming the terminals it ends.
            answers.clear();
            answers.nowPressing(ButtonBar.ButtonData.CANCEL_CLOSE);
            List<String> busy = List.of("Terminal 1 (vim)");
            Confirm.Choice quit = CloseCoordinator.quitQuestion(busy);
            assertFalse(FxTestSupport.callOnFx(() -> closes.confirmQuit(busy)), "Cancel does not quit");
            Dialogs.Asked asked = answers.only();
            assertEquals(quit.title(), asked.title());
            assertEquals(quit.header(), asked.header());
            assertEquals(quit.message(), asked.content());
            assertTrue(asked.content().contains("Terminal 1 (vim)"));
            assertEquals(
                    List.of(
                            new Dialogs.Answer(quit.answer(0), ButtonBar.ButtonData.OTHER, false, true),
                            new Dialogs.Answer(quit.cancel(), ButtonBar.ButtonData.CANCEL_CLOSE, true, false)),
                    asked.answers(),
                    "Quit is red and never the default; Cancel is");
            answers.nowClosing();
            assertFalse(FxTestSupport.callOnFx(() -> closes.confirmQuit(busy)), "nor does closing the question");
            answers.nowPressing(quit.answer(0));
            assertTrue(FxTestSupport.callOnFx(() -> closes.confirmQuit(busy)));
        }
    }

    // --- several unsaved files: one question ------------------------------------------------------------------

    /** Two edited files open in {@code w}. */
    private static List<EditorBuffer> twoEdited(WindowRig w, Path dir) throws Exception {
        List<EditorBuffer> out = new ArrayList<>();
        for (String name : List.of("one.txt", "two.txt")) {
            EditorBuffer buffer = w.open(Files.writeString(dir.resolve(name), "saved\n"));
            FxTestSupport.runOnFx(() -> buffer.getArea().appendText("new"));
            out.add(buffer);
        }
        return out;
    }

    @Test
    void severalUnsavedFilesAreAskedAboutOnce(@TempDir Path dir) throws Exception {
        try (WindowRig w = new WindowRig();
                DialogAnswers answers = DialogAnswers.pressing(ButtonBar.ButtonData.CANCEL_CLOSE)) {
            twoEdited(w, dir);
            CloseCoordinator closes = w.controller.closes;
            assertFalse(FxTestSupport.callOnFx(() -> closes.confirmCloseAll()), "Cancel keeps the window open");
            Dialogs.Asked asked = answers.only();
            assertEquals(tr("dialog.unsavedAll.header", 2), asked.header());
            assertEquals("• one.txt\n• two.txt", asked.content());

            answers.clear();
            answers.nowPressing(tr("dialog.discardAll"));
            assertTrue(FxTestSupport.callOnFx(() -> closes.confirmCloseAll()));
            assertEquals(1, answers.asked().size(), "Discard All asks no more");
            assertEquals("saved\n", Files.readString(dir.resolve("one.txt")), "and writes nothing");

            answers.clear();
            answers.nowPressing(tr("dialog.saveAll"));
            assertTrue(FxTestSupport.callOnFx(() -> closes.confirmCloseAll()));
            assertEquals(1, answers.asked().size());
            assertEquals("saved\nnew", Files.readString(dir.resolve("one.txt")));
            assertEquals("saved\nnew", Files.readString(dir.resolve("two.txt")));
        }
    }

    @Test
    void askingAboutEachGoesThroughTheFiles(@TempDir Path dir) throws Exception {
        try (WindowRig w = new WindowRig()) {
            twoEdited(w, dir);
            CloseCoordinator closes = w.controller.closes;
            CountDownLatch all = w.answer(tr("dialog.unsavedAll.header", 2), tr("dialog.unsavedAll.each"));
            CountDownLatch one = w.answer(tr("dialog.unsaved.header", "one.txt"), tr("dialog.discard"));
            CountDownLatch two = w.answer(tr("dialog.unsaved.header", "two.txt"), tr("dialog.save"));
            assertTrue(FxTestSupport.callOnFx(() -> closes.confirmCloseAll()));
            w.async.await(all, "the question about both");
            w.async.await(one, "the question about the first");
            w.async.await(two, "the question about the second");
            assertEquals("saved\n", Files.readString(dir.resolve("one.txt")));
            assertEquals("saved\nnew", Files.readString(dir.resolve("two.txt")));
        }
    }

    @Test
    void saveAllStopsAtATabThatCannotBeSaved(@TempDir Path dir) throws Exception {
        try (WindowRig w = new WindowRig();
                DialogAnswers answers = DialogAnswers.pressing(tr("dialog.saveAll"))) {
            EditorArea area = w.field("editorArea");
            w.open(Files.writeString(dir.resolve("clean.txt"), "x"));
            Form failing = new Form();
            failing.saveWorks = false;
            Form after = new Form();
            Tab failingTab = tabOf(failing);
            FxTestSupport.runOnFx(() -> {
                area.add(failingTab);
                area.add(tabOf(after));
            });
            CloseCoordinator closes = w.controller.closes;
            assertFalse(FxTestSupport.callOnFx(() -> closes.confirmCloseAll()), "nothing closes");
            assertSame(failingTab, FxTestSupport.callOnFx(area::selectedTab), "the one that failed is in front");
            assertEquals(0, after.saves);
            assertEquals(1, answers.asked().size());
        }
    }

    @Test
    void closingAllTabsSavesOrDiscardsThemAllAtOnce(@TempDir Path dir) throws Exception {
        try (WindowRig w = new WindowRig();
                DialogAnswers answers = DialogAnswers.pressing(tr("dialog.saveAll"))) {
            EditorArea area = w.field("editorArea");
            twoEdited(w, dir);
            FxTestSupport.runOnFx(() -> w.controller.tabActions.closeAllTabs());
            FxTestSupport.awaitFxCondition(
                    () -> area.tabs().stream().noneMatch(t -> MainController.bufferOf(t) != null),
                    "both tabs to close");
            assertEquals("saved\nnew", Files.readString(dir.resolve("two.txt")), "saved before it closed");

            answers.nowPressing(tr("dialog.discardAll"));
            twoEdited(w, dir);
            FxTestSupport.runOnFx(() -> w.controller.tabActions.closeAllTabs());
            assertTrue(FxTestSupport.callOnFx(
                    () -> area.tabs().stream().noneMatch(t -> MainController.bufferOf(t) != null)));
            assertEquals("saved\n", Files.readString(dir.resolve("two.txt")), "written by the test, not by the close");
            assertEquals(2, answers.asked().size());
        }
    }

    private static Form cleanForm() {
        Form form = new Form();
        form.unsaved = false;
        return form;
    }
}

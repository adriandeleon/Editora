package com.editora.ui;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;

import javafx.application.Application;
import javafx.application.Platform;
import javafx.event.Event;
import javafx.geometry.Point2D;
import javafx.geometry.Rectangle2D;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.DialogPane;
import javafx.scene.control.Label;
import javafx.scene.control.Labeled;
import javafx.scene.control.ListView;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Spinner;
import javafx.scene.control.TextField;
import javafx.scene.control.ToolBar;
import javafx.scene.control.skin.VirtualFlow;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.stage.Stage;
import javafx.stage.Window;

import com.editora.config.ConfigManager;
import com.editora.config.Settings;
import com.editora.editor.EditorBuffer;
import com.editora.i18n.Messages;
import com.editora.testkit.Await;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The Settings window's frame: how it opens, what a command opening it on a page shows, the sidebar. */
@Tag("fx")
@org.junit.jupiter.api.extension.ExtendWith(OffFxInPlace.class) // searches and filters answer before the call returns
class SettingsFrameFxTest {

    @BeforeAll
    static void boot() throws Exception {
        FxTestSupport.bootToolkit();
    }

    static Object category(ListView<Object> sidebar, String name) {
        return sidebar.getItems().stream()
                .filter(i -> i instanceof Enum<?> e
                        && e.name().equals(name)
                        && !e.getDeclaringClass().getSimpleName().equals("Group"))
                .findFirst()
                .orElseThrow();
    }

    /** The rows of the page on show that the search filter leaves visible. */
    static int visibleRowsOnPage(SettingsWindow window) {
        ScrollPane scroll = FxTestSupport.field(window, "contentScroll");
        Node page = scroll.getContent();
        List<Object> rows = FxTestSupport.field(window, "rows");
        int n = 0;
        for (Object row : rows) {
            Node node = (Node) FxTestSupport.call(row, "node", new Class<?>[0]);
            boolean under = false;
            for (Node p = node; p != null; p = p.getParent()) {
                under |= p == page;
            }
            if (under && node.isVisible()) {
                n++;
            }
        }
        return n;
    }

    @Test
    void aCommandOpeningAPageClearsASearchLeftInTheBox() throws Exception {
        try (var fx = FxWindowFixture.create()) {
            SettingsWindow window = fx.controller.settingsWindow;
            Stage owner = FxTestSupport.field(fx.controller, "stage");
            FxTestSupport.runOnFx(() -> window.show(owner));
            Stage stage = FxTestSupport.field(window, "stage");
            TextField search = FxTestSupport.field(window, "searchField");
            ListView<Object> sidebar = FxTestSupport.field(window, "sidebar");
            FxTestSupport.runOnFx(() -> {
                search.setText("font");
                stage.close(); // the title bar / Close button: the search stays in the box
            });
            for (String[] c : List.of(
                    new String[] {"snippets.manage", "SNIPPETS"},
                    new String[] {"sync.setup", "SYNC"},
                    new String[] {"abbrev.manage", "ABBREVIATIONS"})) {
                FxTestSupport.runOnFx(() -> {
                    search.setText("font");
                    stage.close();
                    fx.controller.registry.run(c[0]);
                });
                FxTestSupport.runOnFx(() -> {
                    assertTrue(stage.isShowing(), c[0]);
                    assertEquals("", search.getText(), c[0] + " clears the search");
                    assertSame(
                            category(sidebar, c[1]), sidebar.getSelectionModel().getSelectedItem(), c[0]);
                    Set<Object> hidden = FxTestSupport.field(window, "searchHiddenCats");
                    assertTrue(hidden.isEmpty(), c[0] + ": no page greyed out");
                    assertTrue(visibleRowsOnPage(window) > 0, c[0] + " shows the page's settings");
                });
            }
            FxTestSupport.runOnFx(stage::hide);
        }
    }

    @Test
    void aPlainReopenKeepsTheSearchSelectedSoTypingReplacesIt() throws Exception {
        try (var fx = FxWindowFixture.create()) {
            SettingsWindow window = fx.controller.settingsWindow;
            Stage owner = FxTestSupport.field(fx.controller, "stage");
            FxTestSupport.runOnFx(() -> window.show(owner));
            Stage stage = FxTestSupport.field(window, "stage");
            TextField search = FxTestSupport.field(window, "searchField");
            FxTestSupport.runOnFx(() -> {
                search.setText("font");
                stage.close();
                window.show(owner);
            });
            FxTestSupport.runOnFx(() -> {
                assertEquals("font", search.getText());
                assertEquals("font", search.getSelectedText(), "the kept search is selected");
                assertSame(search, stage.getScene().getFocusOwner(), "a reopen focuses the search, not nothing");
                stage.hide();
            });
        }
    }

    /** Whether the sidebar's selected row is inside its viewport, once the deferred scroll has run. */
    static boolean selectedRowInView(ListView<Object> sidebar) {
        return rowInView(sidebar, sidebar.getSelectionModel().getSelectedIndex());
    }

    /** Whether row {@code i} of {@code sidebar} is on screen once the list is laid out. */
    static boolean rowInView(ListView<Object> sidebar, int i) {
        sidebar.applyCss();
        sidebar.layout(); // what the next pulse would draw
        var flow = (VirtualFlow<?>) sidebar.lookup(".virtual-flow");
        return flow.getFirstVisibleCell().getIndex() <= i
                && i <= flow.getLastVisibleCell().getIndex();
    }

    static void search(TextField field, String q) throws Exception {
        FxTestSupport.runOnFx(() -> field.setText(q));
        FxTestSupport.drainFx(); // the sidebar reveal is deferred a pulse
        FxTestSupport.drainFx();
    }

    @Test
    void searchOpensThePageWithTheBestHitAndShowsItsSidebarRow() throws Exception {
        try (var fx = FxWindowFixture.create()) {
            SettingsWindow window = fx.controller.settingsWindow;
            FxTestSupport.runOnFx(() -> window.show(FxTestSupport.<Stage>field(fx.controller, "stage")));
            Stage stage = FxTestSupport.field(window, "stage");
            TextField search = FxTestSupport.field(window, "searchField");
            ListView<Object> sidebar = FxTestSupport.field(window, "sidebar");
            FxTestSupport.runOnFx(() -> sidebar.getSelectionModel().select(category(sidebar, "ADVANCED")));
            // "wrap" used to open Workspace (its Trusted Folders keyword "wrapper"); "line numbers" and
            // "minimap" opened Interface (a Simple-mode description) — both only because they come first.
            for (String[] c : List.of(
                    new String[] {"wrap", "EDITOR"},
                    new String[] {"line numbers", "EDITOR"},
                    new String[] {"minimap", "EDITOR"},
                    new String[] {"zoom", "APPEARANCE"},
                    new String[] {"blame", "GIT"},
                    new String[] {"mcp", "MCP"})) {
                search(search, "");
                FxTestSupport.runOnFx(() -> sidebar.getSelectionModel().select(category(sidebar, "ADVANCED")));
                search(search, c[0]);
                FxTestSupport.runOnFx(() -> {
                    assertSame(
                            category(sidebar, c[1]), sidebar.getSelectionModel().getSelectedItem(), c[0]);
                    assertTrue(selectedRowInView(sidebar), c[0] + ": the selected page's row is in view");
                });
            }
            FxTestSupport.runOnFx(() -> sidebar.getSelectionModel().select(category(sidebar, "APPEARANCE")));
            search(search, "");
            FxTestSupport.runOnFx(() -> window.showSync(FxTestSupport.<Stage>field(fx.controller, "stage")));
            FxTestSupport.drainFx();
            FxTestSupport.drainFx();
            FxTestSupport.runOnFx(() -> assertTrue(selectedRowInView(sidebar), "Sync: Set Up shows the Sync row"));
            search(search, "vim");
            FxTestSupport.runOnFx(() -> {
                Label empty = FxTestSupport.field(window, "searchEmpty");
                assertFalse(empty.isVisible(), "Vim mode is on the Keymaps page");
                assertSame(
                        category(sidebar, "KEYMAPS"),
                        sidebar.getSelectionModel().getSelectedItem());
                Label alpha = (Label) stage.getScene().getRoot().lookupAll(".settings-card-pill").stream()
                        .filter(n -> n instanceof Label l && l.getText().equals(Messages.tr("settings.alpha")))
                        .findFirst()
                        .orElseThrow(() -> new AssertionError("the Vim card says Alpha"));
                assertTrue(alpha.isVisible() && alpha.getParent().isVisible());
            });
            search(search, "xyzzyplugh");
            FxTestSupport.runOnFx(() -> {
                Label empty = FxTestSupport.field(window, "searchEmpty");
                assertTrue(empty.isVisible(), "a word no setting has: nothing claims to match it");
                stage.hide();
            });
        }
    }

    /** The pages a search for {@code q} lights up in the sidebar. */
    static Set<Object> hits(SettingsWindow window, TextField search, String q) throws Exception {
        search(search, q);
        return FxTestSupport.callOnFx(() -> {
            ListView<Object> sidebar = FxTestSupport.field(window, "sidebar");
            Set<Object> hidden = FxTestSupport.field(window, "searchHiddenCats");
            Set<Object> out = new LinkedHashSet<>();
            for (Object item : sidebar.getItems()) {
                if (item.getClass().getSimpleName().equals("Category") && !hidden.contains(item)) {
                    out.add(((Enum<?>) item).name());
                }
            }
            return out;
        });
    }

    @Test
    void whatASearchFindsDoesNotDependOnThePagesOpenedBeforeIt() throws Exception {
        List<String> queries = List.of("Duplicate Line", "Java Class", "Edit: Cut", "Time", "Emacs");
        List<Set<Object>> fresh = new ArrayList<>();
        try (var fx = FxWindowFixture.create()) {
            SettingsWindow window = fx.controller.settingsWindow;
            FxTestSupport.runOnFx(() -> window.show(FxTestSupport.<Stage>field(fx.controller, "stage")));
            TextField search = FxTestSupport.field(window, "searchField");
            for (String q : queries) {
                fresh.add(hits(window, search, q));
            }
            // A command name is found through the Keymaps list, and carried into its filter.
            search(search, "Duplicate Line");
            TextField shortcutFilter = SettingsRig.control(window, "shortcutFilter");
            FxTestSupport.runOnFx(() -> assertEquals("Duplicate Line", shortcutFilter.getText()));
            search(search, "");
            FxTestSupport.runOnFx(() -> assertEquals("", shortcutFilter.getText(), "clearing the search clears it"));
            assertTrue(fresh.get(0).contains("KEYMAPS"), "a command name finds the Keymaps page");
            assertTrue(fresh.get(4).contains("KEYMAPS"), "a keymap's name finds the Keymap row");
            FxTestSupport.runOnFx(
                    () -> FxTestSupport.<Stage>field(window, "stage").hide());
        }
        try (var fx = FxWindowFixture.create()) {
            SettingsWindow window = fx.controller.settingsWindow;
            FxTestSupport.runOnFx(() -> window.show(FxTestSupport.<Stage>field(fx.controller, "stage")));
            ListView<Object> sidebar = FxTestSupport.field(window, "sidebar");
            for (String page : List.of("KEYMAPS", "TEMPLATES", "TOOLBAR", "SNIPPETS")) {
                FxTestSupport.runOnFx(() -> sidebar.getSelectionModel().select(category(sidebar, page)));
                FxTestSupport.drainFx();
            }
            TextField search = FxTestSupport.field(window, "searchField");
            for (int i = 0; i < queries.size(); i++) {
                assertEquals(
                        fresh.get(i), hits(window, search, queries.get(i)), queries.get(i) + " after visiting pages");
            }
            FxTestSupport.runOnFx(
                    () -> FxTestSupport.<Stage>field(window, "stage").hide());
        }
    }

    @Test
    void theKeyboardReachesTheSearchFromAnywhere() throws Exception {
        try (var fx = FxWindowFixture.create()) {
            SettingsWindow window = fx.controller.settingsWindow;
            FxTestSupport.runOnFx(() -> window.show(FxTestSupport.<Stage>field(fx.controller, "stage")));
            Stage stage = FxTestSupport.field(window, "stage");
            TextField search = FxTestSupport.field(window, "searchField");
            ListView<Object> sidebar = FxTestSupport.field(window, "sidebar");
            FxTestSupport.runOnFx(() -> {
                sidebar.requestFocus();
                Event.fireEvent(
                        sidebar,
                        new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.F, false, !isMac(), false, isMac()));
                assertSame(search, stage.getScene().getFocusOwner(), "Ctrl/Cmd+F focuses the search");
                Event.fireEvent(
                        search, new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.DOWN, false, false, false, false));
                assertSame(sidebar, stage.getScene().getFocusOwner(), "Down goes on to the pages");
                Event.fireEvent(
                        sidebar,
                        new KeyEvent(KeyEvent.KEY_TYPED, "g", "", KeyCode.UNDEFINED, false, false, false, false));
                assertSame(search, stage.getScene().getFocusOwner(), "a letter typed on the sidebar searches");
                assertEquals("g", search.getText());
                stage.hide();
            });
        }
    }

    private static boolean isMac() {
        return System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("mac");
    }

    /** Polls {@code condition} on the FX thread until it holds (10 s at most). */
    static void await(Callable<Boolean> condition, String what) throws Exception {
        Await.until(() -> onFx(condition), what, Duration.ofSeconds(10));
    }

    @Test
    void savingSettingsJsonInAnEditorTabAppliesItAndSaysWhatWasNotUsed() throws Exception {
        try (var fx = FxWindowFixture.create()) {
            ConfigManager config = FxTestSupport.field(fx.controller, "config");
            FxTestSupport.runOnFx(() -> config.shared().saveSettings());
            Path file = config.getSettingsFile();
            SettingsWindow window = fx.controller.settingsWindow;
            FxTestSupport.runOnFx(() -> window.show(FxTestSupport.<Stage>field(fx.controller, "stage")));
            FileWorkflowCoordinator workflows = FxTestSupport.field(fx.controller, "fileWorkflows");
            EditorBuffer buffer = FxTestSupport.callOnFx(() -> {
                EditorBuffer b = new EditorBuffer();
                b.setPath(file);
                workflows.loadInto(b, file);
                FxTestSupport.call(
                        fx.controller, "addBuffer", new Class<?>[] {EditorBuffer.class, boolean.class}, b, true);
                return b;
            });
            await(() -> buffer.getContent().contains("tabSize"), "the file to load");
            FxTestSupport.runOnFx(() -> {
                String text = buffer.getContent()
                        .replaceFirst("\"tabSize\"\\s*:\\s*\\d+", "\"tabSize\" : 7")
                        .replaceFirst("\\{", "{ \"tabsize\" : 2,");
                buffer.getArea().replaceText(text);
                fx.controller.registry.run("file.save");
            });
            await(() -> config.getSettings().getTabSize() == 7, "the saved file to be applied");
            Spinner<Integer> tabSize = FxTestSupport.field(window, "tabSizeSpinner");
            await(() -> tabSize.getValue() == 7, "the open Settings window to show it");
            SettingsFileNotes notes = FxTestSupport.field(window, "fileNotes");
            FxTestSupport.runOnFx(() -> {
                Label issues = FxTestSupport.field(notes, "issues");
                assertTrue(issues.isVisible() && issues.getText().contains("tabsize"), issues.getText());
                FxTestSupport.<Stage>field(window, "stage").hide();
            });
        }
    }

    @Test
    void choosingALanguageSaysRestartOnTheRowInsteadOfADialogPerStep() throws Exception {
        try (var fx = FxWindowFixture.create()) {
            SettingsWindow window = fx.controller.settingsWindow;
            FxTestSupport.runOnFx(() -> window.show(FxTestSupport.<Stage>field(fx.controller, "stage")));
            ComboBox<String> language = FxTestSupport.field(window, "languageCombo");
            ConfigManager config = FxTestSupport.field(fx.controller, "config");
            String start = config.getSettings().getUiLanguage();
            FxTestSupport.runOnFx(() -> {
                language.requestFocus();
                // Down on a closed combo commits the next language at once: it used to open a modal per step.
                for (int i = 0; i < 2; i++) { // Automatic → English → the next language
                    Event.fireEvent(
                            language,
                            new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.DOWN, false, false, false, false));
                }
            });
            FxTestSupport.drainFx();
            FxTestSupport.runOnFx(() -> {
                assertTrue(
                        Window.getWindows().stream()
                                .noneMatch(w -> w.isShowing() && w.getScene().getRoot() instanceof DialogPane),
                        "no dialog");
                assertTrue(!start.equals(config.getSettings().getUiLanguage()), "the choice is saved");
                Node note = language.getParent().getChildrenUnmodifiable().get(1);
                assertTrue(note.isVisible(), "the row says a restart applies it");
                language.setValue(Messages.current());
                assertTrue(!note.isVisible(), "the running language: nothing to restart for");
                FxTestSupport.<Stage>field(window, "stage").hide();
            });
        }
    }

    @Test
    void aChangeFromAnotherWindowKeepsWhatIsBeingTypedAndDoesNotReprobeGit() throws Exception {
        try (var fx = FxWindowFixture.create()) {
            WindowManager wm = FxTestSupport.field(fx, "windowManager");
            MainController other = FxTestSupport.callOnFx(wm::buildWindowForTest);
            SettingsWindow a = fx.controller.settingsWindow;
            SettingsWindow b = other.settingsWindow;
            FxTestSupport.runOnFx(() -> {
                a.show(FxTestSupport.<Stage>field(fx.controller, "stage"));
                b.show(FxTestSupport.<Stage>field(other, "stage"));
            });
            Label gitStatus = SettingsRig.control(b, "gitStatusLabel");
            String checking = Messages.tr("settings.git.checking");
            await(() -> !gitStatus.getText().equals(checking), "the first git probe");
            TextField gitPath = SettingsRig.control(b, "gitPathField");
            Spinner<Integer> tabA = FxTestSupport.field(a, "tabSizeSpinner");
            Spinner<Integer> tabB = FxTestSupport.field(b, "tabSizeSpinner");
            FxTestSupport.runOnFx(() -> {
                ListView<Object> sidebar = FxTestSupport.field(b, "sidebar");
                sidebar.getSelectionModel().select(category(sidebar, "GIT"));
                gitPath.requestFocus();
                assertSame(gitPath, gitPath.getScene().getFocusOwner());
                gitPath.setText("/opt/git/bin/git"); // typed, not committed yet
                tabA.getValueFactory().setValue(6); // meanwhile, in the other window
            });
            FxTestSupport.runOnFx(() -> {
                assertEquals(6, tabB.getValue(), "the other window follows the change");
                assertEquals("/opt/git/bin/git", gitPath.getText(), "and keeps what was being typed");
                assertTrue(!gitStatus.getText().equals(checking), "no new git probe for the same command");
                FxTestSupport.<Stage>field(b, "stage").close(); // closing commits it
            });
            ConfigManager config = FxTestSupport.field(fx.controller, "config");
            FxTestSupport.runOnFx(
                    () -> assertEquals("/opt/git/bin/git", config.getSettings().getGitPath()));
            FxTestSupport.runOnFx(() -> FxTestSupport.<Stage>field(a, "stage").hide());
        }
    }

    /** Every visible label under {@code root} with exactly {@code text}. */
    static List<Label> labels(Node root, String text, List<Label> out) {
        if (root instanceof Label l && text.equals(l.getText())) {
            out.add(l);
        }
        if (root instanceof Parent p) {
            p.getChildrenUnmodifiable().forEach(c -> labels(c, text, out));
        }
        return out;
    }

    @Test
    void theWindowSaysOnceThatChangesApplyAsTheyAreMade() throws Exception {
        try (var fx = FxWindowFixture.create()) {
            SettingsWindow window = fx.controller.settingsWindow;
            FxTestSupport.runOnFx(() -> window.show(FxTestSupport.<Stage>field(fx.controller, "stage")));
            FxTestSupport.runOnFx(() -> {
                Stage stage = FxTestSupport.field(window, "stage");
                String live = Messages.tr("settings.liveNote");
                Node footer = stage.getScene().getRoot().lookup(".settings-footer");
                assertEquals(1, labels(footer, live, new ArrayList<>()).size(), "in the footer, on every page");
                Map<Object, Region> pages = FxTestSupport.field(window, "pages");
                ListView<Object> sidebar = FxTestSupport.field(window, "sidebar");
                assertTrue(
                        labels(pages.get(category(sidebar, "GIT")), live, new ArrayList<>())
                                .isEmpty(),
                        "not again on the Git page");
                stage.hide();
            });
        }
    }

    /**
     * Answers the next dialog titled {@code title} to open: {@code inspect} sees its pane first, then {@code
     * button} is fired. Only that dialog: one another test class left showing in this JVM is not this test's.
     * Runs off the FX thread, because the dialog's showAndWait holds the FX call that opened it; what went wrong
     * in there is left in {@code failure} for the test to rethrow after joining.
     */
    static Thread answerDialog(
            String title, Consumer<DialogPane> inspect, ButtonType button, AtomicReference<Throwable> failure) {
        Thread t = new Thread(() -> {
            try {
                Await.until(() -> answered(title, inspect, button), "the \"" + title + "\" dialog");
            } catch (Throwable e) {
                failure.set(e);
            }
        });
        t.setDaemon(true);
        t.start();
        return t;
    }

    /** Answers the showing dialog titled {@code title}, if there is one, with {@code button} after {@code inspect}. */
    private static boolean answered(String title, Consumer<DialogPane> inspect, ButtonType button) {
        boolean[] done = {false};
        FxTestSupport.runOnFxUnchecked(() -> {
            for (Window w : Window.getWindows().stream().toList()) {
                if (w.isShowing()
                        && w instanceof Stage stage
                        && title.equals(stage.getTitle())
                        && w.getScene().getRoot() instanceof DialogPane pane) {
                    inspect.accept(pane);
                    ButtonType match = pane.getButtonTypes().stream()
                            .filter(bt -> bt.getText().equals(button.getText()))
                            .findFirst()
                            .orElseThrow();
                    Platform.runLater(() -> ((Button) pane.lookupButton(match)).fire());
                    done[0] = true;
                    return;
                }
            }
        });
        return done[0];
    }

    @Test
    void resetSaysWhatItClearsKeepsCredentialsDefaultsToCancelAndCanBeUndone() throws Exception {
        try (var fx = FxWindowFixture.create()) {
            SettingsWindow window = fx.controller.settingsWindow;
            ConfigManager config = FxTestSupport.field(fx.controller, "config");
            FxTestSupport.runOnFx(() -> {
                config.getSettings().setFontSize(21);
                config.getSettings().setAiApiKey("sk-test-not-real");
                config.getSettings().setSyncRepoUrl("git@example.invalid:me/sync.git");
                config.save();
                window.show(FxTestSupport.<Stage>field(fx.controller, "stage"));
            });
            String[] seen = new String[2];
            AtomicReference<Throwable> answerFailed = new AtomicReference<>();
            Thread answer = answerDialog(
                    Messages.tr("settings.reset.title"),
                    pane -> {
                        seen[0] = pane.getContentText();
                        Button cancel = FxDialogs.button(pane, ButtonBar.ButtonData.CANCEL_CLOSE);
                        seen[1] = String.valueOf(cancel.isDefaultButton());
                    },
                    findButton("settings.reset.button"),
                    answerFailed);
            FxTestSupport.runOnFx(() -> FxTestSupport.call(window, "resetAll", new Class<?>[0]));
            answer.join();
            if (answerFailed.get() != null) {
                throw new AssertionError("answering the reset question", answerFailed.get());
            }
            assertTrue(seen[0].contains("settings.json.before-reset-"), "the dialog names the backup: " + seen[0]);
            assertTrue(seen[0].contains(Messages.tr("settings.restore.button")), "and how to undo it");
            assertEquals("true", seen[1], "Enter cancels");
            // The backup is written on the config writer's thread first; the reset follows when it lands.
            SettingsRig.awaitFx("the reset", () -> config.getSettings().getFontSize() == new Settings().getFontSize());
            FxTestSupport.runOnFx(() -> {
                assertEquals(new Settings().getFontSize(), config.getSettings().getFontSize());
                assertEquals("sk-test-not-real", config.getSettings().getAiApiKey(), "credentials are kept");
                assertEquals(
                        "git@example.invalid:me/sync.git", config.getSettings().getSyncRepoUrl());
            });
            assertEquals(1, SettingsResetFlow.backups(config.getSettingsFile()).size());

            // Restore from Backup… puts the reset settings back (and backs up the defaults first).
            // The backup is asked for in a picker over the Settings window itself, newest first.
            FxTestSupport.runOnFx(() -> ((SettingsResetFlow) FxTestSupport.call(window, "resetFlow", new Class<?>[0]))
                    .restore(FxTestSupport.<Stage>field(window, "stage")));
            // The backups are listed off the FX thread; the picker shows when the list lands.
            SettingsRig.awaitFx("the backup picker", () -> {
                try {
                    return OverlayDriver.card(FxTestSupport.<OverlayHost>field(window, "overlay")) != null;
                } catch (RuntimeException | AssertionError notYet) {
                    return false;
                }
            });
            FxTestSupport.runOnFx(() -> {
                Node card = OverlayDriver.card(FxTestSupport.<OverlayHost>field(window, "overlay"));
                @SuppressWarnings("unchecked")
                ListView<Path> backups = (ListView<Path>) card.lookup(".list-view");
                assertEquals(SettingsResetFlow.backups(config.getSettingsFile()), List.copyOf(backups.getItems()));
                OverlayDriver.pick(card, backups.getItems().get(0));
            });
            // Backed up, copied back and re-read on the config writer's thread; applied when that lands.
            SettingsRig.awaitFx("the restore", () -> config.getSettings().getFontSize() == 21);
            FxTestSupport.runOnFx(() -> {
                assertEquals(21, config.getSettings().getFontSize(), "the backup is in force again");
                Spinner<Integer> fontSize = FxTestSupport.field(window, "fontSize");
                assertEquals(21, fontSize.getValue(), "and shown");
                FxTestSupport.<Stage>field(window, "stage").hide();
            });
            assertEquals(2, SettingsResetFlow.backups(config.getSettingsFile()).size());
        }
    }

    /** A dialog button whose label is the catalog text of {@code key} (matched by text, see answerDialog). */
    static ButtonType findButton(String key) {
        return new ButtonType(Messages.tr(key), ButtonBar.ButtonData.OK_DONE);
    }

    @Test
    void aReopenIsCentredOnTheEditorAgainAtTheSizeTheUserLeft() throws Exception {
        try (var fx = FxWindowFixture.create()) {
            SettingsWindow window = fx.controller.settingsWindow;
            Stage owner = FxTestSupport.field(fx.controller, "stage");
            FxTestSupport.runOnFx(() -> window.show(owner));
            Stage stage = FxTestSupport.field(window, "stage");
            FxTestSupport.runOnFx(() -> {
                stage.setX(12);
                stage.setY(34);
                stage.setWidth(910);
                stage.setHeight(500);
                stage.close();
                owner.setX(owner.getX() + 40); // the editor moved while Settings was closed
                owner.setY(owner.getY() + 20);
                window.show(owner);
            });
            FxTestSupport.runOnFx(() -> {
                Point2D centred = WindowPlacement.centered(
                        new Rectangle2D(owner.getX(), owner.getY(), owner.getWidth(), owner.getHeight()),
                        910,
                        500,
                        WindowPlacement.screenOf(owner));
                assertEquals(centred.getX(), stage.getX(), 0.5, "centred on where the editor is now");
                assertEquals(centred.getY(), stage.getY(), 0.5);
                assertEquals(910, stage.getWidth(), 0.5, "at the size the user left it");
                stage.hide();
            });
        }
    }

    @Test
    void chordChipsFollowTheAppThemeNotTheEditorTheme() throws Exception {
        try (var fx = FxWindowFixture.create(Files.createTempDirectory("editora-fx-test"), shared -> {
            shared.getSettings().setTheme("Editora Dark"); // the editor theme stays Editora Light
        })) {
            SettingsWindow window = fx.controller.settingsWindow;
            FxTestSupport.runOnFx(() -> window.show(FxTestSupport.<Stage>field(fx.controller, "stage")));
            FxTestSupport.runOnFx(() -> {
                // The app theme in force, as the app sets it at startup (the fixture leaves the default).
                Application.setUserAgentStylesheet(Themes.stylesheetFor("Editora Dark"));
                ListView<Object> sidebar = FxTestSupport.field(window, "sidebar");
                sidebar.getSelectionModel().select(category(sidebar, "KEYMAPS"));
                Stage stage = FxTestSupport.field(window, "stage");
                stage.getScene().getRoot().applyCss();
                stage.getScene().getRoot().layout(); // the rows on screen are made by the list's layout
                stage.getScene().getRoot().applyCss();
                Node chip = stage.getScene().getRoot().lookup(".shortcut-chord");
                assertTrue(chip != null, "a bound command shows its chord");
                Color ink = (Color) ((Labeled) chip).getTextFill();
                // The dark window's own periwinkle; StyleContrastTest holds that it reads there (ICON-14).
                assertEquals(ChordChipThemeFxTest.keyInk(stage), ink, "the app theme's periwinkle, not the editor's");
                stage.hide();
                Application.setUserAgentStylesheet(Themes.stylesheetFor(Themes.DEFAULT));
            });
        }
    }

    @Test
    void betaPagesSayItOnceBesideTheirTitleAndTextGrowsWithTheRootFont() throws Exception {
        try (var fx = FxWindowFixture.create()) {
            SettingsWindow window = fx.controller.settingsWindow;
            FxTestSupport.runOnFx(() -> window.show(FxTestSupport.<Stage>field(fx.controller, "stage")));
            FxTestSupport.runOnFx(() -> {
                Map<Object, Region> pages = FxTestSupport.field(window, "pages");
                ListView<Object> sidebar = FxTestSupport.field(window, "sidebar");
                String beta = Messages.tr("settings.beta");
                for (String name : List.of("REMOTE", "SYNC", "MCP", "AI_GENERAL")) {
                    VBox page = (VBox) pages.get(category(sidebar, name));
                    assertEquals(
                            1,
                            labels(page.getChildren().get(0), beta, new ArrayList<>())
                                    .size(),
                            name);
                }
                // Language servers and debugging are out of beta: no pill, like any settled page.
                for (String name : List.of("APPEARANCE", "LSP", "DEBUG")) {
                    VBox page = (VBox) pages.get(category(sidebar, name));
                    assertTrue(
                            labels(page.getChildren().get(0), beta, new ArrayList<>())
                                    .isEmpty(),
                            name);
                }

                // Sizes are relative: a larger root font (a user stylesheet, a zoom) reaches the rows' text too.
                Stage stage = FxTestSupport.field(window, "stage");
                Parent root = stage.getScene().getRoot();
                root.applyCss();
                double before =
                        ((Labeled) root.lookup(".settings-row-title")).getFont().getSize();
                root.setStyle("-fx-font-size: 18px;");
                root.applyCss();
                double after =
                        ((Labeled) root.lookup(".settings-row-title")).getFont().getSize();
                assertTrue(after > before + 3, before + " -> " + after);
                stage.hide();
            });
            // No chord baked into a description: they depend on the keymap.
            for (String key : List.of("settings.toolWindows.stripeNote", "settings.abbrev.note")) {
                String text = Messages.tr(key);
                assertTrue(!text.contains("M-1") && !text.contains("C-x"), key + ": " + text);
            }
        }
    }

    @Test
    void aViewSwitchReachesTheBuffersWithoutRebuildingTheRestOfTheWindow() throws Exception {
        try (var fx = FxWindowFixture.create()) {
            SettingsWindow window = fx.controller.settingsWindow;
            FxTestSupport.runOnFx(() -> window.show(FxTestSupport.<Stage>field(fx.controller, "stage")));
            ToolBar bar = FxTestSupport.field(fx.controller, "toolBar");
            CheckBox minimap = FxTestSupport.field(window, "minimapCheck");
            CheckBox git = SettingsRig.control(window, "gitCheck");
            Path file = Files.writeString(Files.createTempFile("editora-reapply", ".txt"), "text\n");
            FileWorkflowCoordinator workflows = FxTestSupport.field(fx.controller, "fileWorkflows");
            EditorBuffer buffer = FxTestSupport.callOnFx(() -> {
                EditorBuffer b = new EditorBuffer();
                b.setPath(file);
                workflows.loadInto(b, file);
                FxTestSupport.call(
                        fx.controller, "addBuffer", new Class<?>[] {EditorBuffer.class, boolean.class}, b, true);
                return b;
            });
            FxTestSupport.runOnFx(() -> {
                minimap.setSelected(!minimap.isSelected()); // the first re-apply is a full one (nothing known yet)
                List<Node> items = List.copyOf(bar.getItems());
                minimap.setSelected(!minimap.isSelected());
                assertEquals(minimap.isSelected(), (boolean) FxTestSupport.<Boolean>field(buffer, "minimapVisible"));
                assertEquals(items, bar.getItems(), "a view switch does not rebuild the toolbar");
                git.setSelected(!git.isSelected());
                assertTrue(!items.equals(bar.getItems()), "a feature switch still re-applies everything");
                git.setSelected(!git.isSelected());
                FxTestSupport.<Stage>field(window, "stage").hide();
            });
        }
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

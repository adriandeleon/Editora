package com.editora.ui;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.TimeUnit;

import javafx.event.Event;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;

import com.editora.ade.AdeController;
import com.editora.command.Command;
import com.editora.command.KeymapManager;
import com.editora.session.SessionCatalog;
import com.editora.session.SessionCatalogs;
import com.editora.session.SessionRecord;
import com.editora.session.TranscriptLog;
import com.editora.testkit.Await;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The ADE window's Jump To… (Ctrl+K; P10 of docs/ade-redesign-proposals-2026-12-12.md): its chord opens the palette on
 * the sessions, projects and commands, ranked together; archived sessions come last and say so; the sigils narrow the
 * list to one kind; and the words of another session's transcript are found off the FX thread, a place chosen showing
 * that session with the find bar on the very message.
 */
@Tag("fx")
class AdeJumpFxTest {

    @TempDir
    Path dir;

    private FxWindowFixture fx;
    private Path project;
    private SessionRecord login;
    private SessionRecord walrus;
    private SessionRecord notes;

    @BeforeAll
    static void boot() throws Exception {
        FxTestSupport.bootToolkit();
        ConsoleFindBar.typingPauseForTest(0);
    }

    @AfterEach
    void tearDown() throws Exception {
        if (fx != null) {
            FxTestSupport.runOnFx(() -> {
                AdeController ade = fx.ade();
                if (ade != null) {
                    ade.close();
                }
            });
            fx.dispose();
        }
    }

    /**
     * An ADE window on project "editora" with three sessions: "Fix the login form" (the newest, on a branch), "Explain
     * the shelf sample" (its reply quotes the walrus) and the archived "Write the release notes". Each has a log.
     */
    private AdeSessions openAde() throws Exception {
        project = Files.createDirectories(dir.resolve("editora"));
        fx = FxWindowFixture.create(
                dir.resolve("config"), shared -> shared.getSettings().setKeymap("cua"));
        FxTestSupport.runOnFx(() -> {
            fx.shared.projects().createOrGet("editora", project);
            fx.shared.saveProjectsQueued();
        });
        long now = System.currentTimeMillis();
        login = SessionRecord.create("claude", project.toString(), "Fix the login form", now)
                .withWorktree(null, "agent/fix-login", "main");
        walrus = SessionRecord.create("claude", project.toString(), "Explain the shelf sample", now - 60_000);
        notes = SessionRecord.create("claude", project.toString(), "Write the release notes", now - 120_000)
                .withArchived(true);
        java.util.concurrent.atomic.AtomicReference<SessionCatalog> opened =
                new java.util.concurrent.atomic.AtomicReference<>();
        SessionCatalogs.of(fx.shared)
                .run(c -> {
                    c.add(login);
                    c.add(walrus);
                    c.add(notes);
                    opened.set(c);
                })
                .get(30, TimeUnit.SECONDS);
        SessionCatalog catalog = opened.get();
        TranscriptLog.append(
                catalog.transcriptFile(login.id()),
                List.of(
                        line("prompt", "The login form forgets the user name"),
                        line("reply", "Fixed: the form keeps the name now.")));
        TranscriptLog.append(
                catalog.transcriptFile(walrus.id()),
                List.of(
                        line("prompt", "Tell me what the walrus does in the shelf sample"),
                        line(
                                "reply",
                                "Shelf.java holds the stock.\nThe Walrus and the Carpenter count the oysters there."),
                        line("prompt", "Thanks")));
        TranscriptLog.append(catalog.transcriptFile(notes.id()), List.of(line("prompt", "Draft the release notes")));
        FxTestSupport.runOnFx(() -> fx.windowManager.openAde(project));
        Await.until(
                () -> onFx(() -> fx.ade() != null
                        && fx.ade().isBuilt()
                        && fx.ade().content() instanceof AdeSessions s
                        && s.catalog() != null
                        && s.list().select(login.id())),
                "the ADE window built and its sessions listed");
        return FxTestSupport.callOnFx(() -> (AdeSessions) fx.ade().content());
    }

    private static String line(String type, String text) {
        return "{\"v\":1,\"type\":\"" + type + "\",\"text\":" + json(text) + "}";
    }

    private static String json(String text) {
        return "\"" + text.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n") + "\"";
    }

    private static boolean onFx(Callable<Boolean> check) {
        try {
            return FxTestSupport.callOnFx(check);
        } catch (Exception e) {
            return false;
        }
    }

    private CommandPalette palette() {
        return FxTestSupport.field(fx.ade(), "palette");
    }

    /** Types {@code query} into the open jump and waits for its rows, the transcripts' places included. */
    private List<Command> typed(String query) throws Exception {
        FxTestSupport.runOnFx(() -> palette().typeForTest(query));
        Await.until(
                () -> onFx(() -> !palette().filtering() && !palette().searchingText()),
                "the rows for '" + query + "' landed");
        return FxTestSupport.callOnFx(() -> palette().listedRows());
    }

    private static PaletteJump.@Nullable Row row(List<Command> rows, PaletteJump.Kind kind, String title) {
        for (Command c : rows) {
            if (c instanceof PaletteJump.Row r && r.kind() == kind && r.title().equals(title)) {
                return r;
            }
        }
        return null;
    }

    private static KeyEvent ctrlK() {
        boolean mac = KeymapManager.isMac();
        return new KeyEvent(KeyEvent.KEY_PRESSED, "k", "k", KeyCode.K, false, !mac, false, mac);
    }

    @Test
    void ctrlKOpensThePaletteToJumpAndClosesItAgain() throws Exception {
        openAde();
        FxTestSupport.runOnFx(() -> {
            AdeController ade = fx.ade();
            assertFalse(ade.paletteShown());
            Scene scene = ade.stage().getScene();
            Event.fireEvent(scene.getRoot(), ctrlK());
            assertTrue(ade.paletteShown(), "Ctrl+K (⌘K) opened the palette");
            assertTrue(ade.jumpShown(), "to jump: sessions, projects, commands and text");
            assertEquals(
                    tr("palette.jump.prompt"),
                    FxTestSupport.<javafx.scene.control.TextField>field(palette(), "input")
                            .getPromptText());
        });
        Await.until(
                () -> onFx(() -> fx.ade().stage().getScene().getFocusOwner() instanceof javafx.scene.control.TextField),
                "the query field has the keyboard");
        FxTestSupport.runOnFx(() -> {
            Node focus = fx.ade().stage().getScene().getFocusOwner();
            Event.fireEvent(focus, ctrlK()); // typed again in the field: closes it, as the palette's own chord does
            assertFalse(fx.ade().paletteShown(), "Ctrl+K again closed it");
        });
    }

    @Test
    void sessionsProjectsAndCommandsAreRankedTogetherAndTheArchivedComeLastMarked() throws Exception {
        openAde();
        FxTestSupport.runOnFx(() -> fx.ade().registry().run(AdeController.JUMP));
        List<Command> all = FxTestSupport.callOnFx(() -> palette().listedRows());
        // No query: the sessions (active, newest first, then the archived), then the projects, then the commands.
        assertInstanceOf(PaletteJump.Row.class, all.get(0));
        assertEquals("Fix the login form", all.get(0).title());
        assertEquals("Explain the shelf sample", all.get(1).title());
        PaletteJump.Row archived = (PaletteJump.Row) all.get(2);
        assertEquals("Write the release notes", archived.title());
        assertTrue(archived.archived(), "the archived session says so");
        assertFalse(((PaletteJump.Row) all.get(0)).archived());
        assertEquals("editora · agent/fix-login", ((PaletteJump.Row) all.get(0)).detail(), "project and branch");
        PaletteJump.Row heading = (PaletteJump.Row) all.get(3);
        assertEquals(PaletteJump.Kind.PROJECT, heading.kind());
        assertEquals("editora", heading.title());
        assertFalse(all.get(all.size() - 1) instanceof PaletteJump.Row, "the commands come last");
        assertTrue(all.stream().anyMatch(c -> c.id().equals("app.quit")), "every command is listed");

        List<Command> login = typed("login");
        assertEquals("Fix the login form", login.get(0).title(), "the session leads: its title holds the words");
        List<Command> quit = typed("quit");
        assertEquals("app.quit", quit.get(0).id(), "a command whose title is the query leads");
        List<Command> editora = typed("editora");
        assertEquals(PaletteJump.Kind.PROJECT, ((PaletteJump.Row) editora.get(0)).kind(), "the project leads");
        List<Command> release = typed("release notes");
        PaletteJump.Row first = (PaletteJump.Row) release.get(0);
        assertEquals("Write the release notes", first.title());
        assertTrue(first.archived(), "an archived session is still found, marked");

        // Choosing a session shows it.
        FxTestSupport.runOnFx(() -> palette().typeForTest("#shelf"));
        Await.until(() -> onFx(() -> !palette().filtering()), "the rows for #shelf");
        FxTestSupport.runOnFx(() -> palette().acceptForTest());
        Await.until(() -> onFx(() -> walrus.id().equals(((AdeSessions) fx.ade().content()).shownId())), "shown");
        assertFalse(FxTestSupport.callOnFx(() -> fx.ade().paletteShown()), "the card closed first");
    }

    @Test
    void theSigilsNarrowTheListToOneKind() throws Exception {
        openAde();
        FxTestSupport.runOnFx(() -> fx.ade().registry().run(AdeController.JUMP));
        List<Command> commands = typed(">");
        assertFalse(commands.isEmpty());
        assertTrue(commands.stream().noneMatch(c -> c instanceof PaletteJump.Row), "> lists commands only");
        assertTrue(typed("> qui").stream().anyMatch(c -> c.id().equals("app.quit")));
        List<Command> sessions = typed("#");
        assertEquals(3, sessions.size(), "# lists the sessions only: " + sessions);
        assertTrue(sessions.stream()
                .allMatch(c -> c instanceof PaletteJump.Row r && r.kind() == PaletteJump.Kind.SESSION));
        List<Command> projects = typed("@");
        assertTrue(!projects.isEmpty()
                && projects.stream()
                        .allMatch(c -> c instanceof PaletteJump.Row r && r.kind() == PaletteJump.Kind.PROJECT));
        List<Command> text = typed("\"oysters\"");
        assertEquals(1, text.size(), "\" lists the places in the transcripts only: " + text);
        assertEquals(PaletteJump.Kind.TEXT, ((PaletteJump.Row) text.get(0)).kind());
        assertTrue(typed("\"login").stream()
                .allMatch(c -> c instanceof PaletteJump.Row r && r.kind() == PaletteJump.Kind.TEXT));
    }

    @Test
    void wordsInAnotherSessionAreFoundAndTheirMessageIsShownFound() throws Exception {
        AdeSessions sessions = openAde();
        FxTestSupport.runOnFx(() -> {
            assertEquals(login.id(), sessions.shownId(), "another session is shown");
            fx.ade().registry().run(AdeController.JUMP);
        });
        List<Command> rows = typed("walrus");
        List<PaletteJump.Row> places = rows.stream()
                .filter(c -> c instanceof PaletteJump.Row r && r.kind() == PaletteJump.Kind.TEXT)
                .map(c -> (PaletteJump.Row) c)
                .toList();
        assertEquals(2, places.size(), "the prompt and the reply that hold it: " + places);
        PaletteJump.Row reply = places.get(1);
        assertEquals("Explain the shelf sample", reply.title(), "the place names its session");
        assertEquals(
                "walrus",
                reply.detail().substring(reply.markFrom(), reply.markTo()).toLowerCase(java.util.Locale.ROOT),
                "the snippet marks the words found");
        assertFalse(reply.detail().contains("\n"), "one line");

        FxTestSupport.runOnFx(() -> {
            CommandPalette p = palette();
            javafx.scene.control.ListView<Command> list = FxTestSupport.field(p, "list");
            list.getSelectionModel().select(reply);
            p.acceptForTest();
        });
        Await.until(
                () -> onFx(() -> walrus.id().equals(sessions.shownId())
                        && center() instanceof AdePastChat past
                        && past.transcript() != null
                        && past.transcript().findHit() != null),
                "the session is shown and its message found");
        FxTestSupport.runOnFx(() -> {
            AdeTranscript shown = java.util.Objects.requireNonNull(((AdePastChat) center()).transcript());
            AdeTranscriptEntry hit = java.util.Objects.requireNonNull(shown.findHit());
            String text = java.util.Objects.requireNonNull(hit.copyText());
            assertTrue(text.contains("Carpenter"), "the reply chosen is the message found, not the prompt: " + text);
            assertTrue(shown.findBar().isShowing(), "the find bar shows the words there");
        });
    }

    /** What the focused side shows in the middle: a chat's transcript, or a closed chat's read-only view. */
    private @Nullable Node center() {
        Node root = fx.ade().stage().getScene().getRoot();
        Node past = root.lookup(".ade-past-chat");
        return past != null ? past : root.lookup(".ade-transcript");
    }

    private static String tr(String key) {
        return com.editora.i18n.Messages.tr(key);
    }
}

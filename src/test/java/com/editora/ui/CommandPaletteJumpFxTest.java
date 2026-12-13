package com.editora.ui;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import javafx.application.Platform;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.layout.StackPane;

import com.editora.command.Command;
import com.editora.command.CommandRegistry;
import com.editora.command.KeymapManager;
import com.editora.i18n.Messages;
import com.editora.testkit.Await;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The Command Palette opened to jump (P10), against a stand-in source: the transcripts are searched off the FX thread,
 * their places stream in under the rows that land at once, and a new query interrupts the search of the last one, none
 * of whose places is listed after. A palette given no source (the IDE window's) is the palette it was.
 */
@Tag("fx")
class CommandPaletteJumpFxTest {

    @BeforeAll
    static void boot() throws Exception {
        FxTestSupport.bootToolkit();
    }

    /** A source whose transcript search for "slow…" waits until it is interrupted, then tries to hand on a place. */
    private static class Stand implements PaletteJump.Source {
        final List<Thread> searchedOn = new CopyOnWriteArrayList<>();
        final List<String> queries = new CopyOnWriteArrayList<>();
        final CountDownLatch slowStarted = new CountDownLatch(1);
        final CountDownLatch slowInterrupted = new CountDownLatch(1);

        @Override
        public List<PaletteJump.Row> sessions() {
            return List.of(PaletteJump.Row.of(
                    PaletteJump.Kind.SESSION, "jump.session.1", "Fix the slow search", "editora", false, () -> {}));
        }

        @Override
        public List<PaletteJump.Row> projects() {
            return List.of();
        }

        @Override
        public PaletteJump.TextSearch text(String query) {
            return emit -> {
                searchedOn.add(Thread.currentThread());
                queries.add(query);
                if (query.startsWith("slow")) {
                    slowStarted.countDown();
                    try {
                        new CountDownLatch(1).await(30, TimeUnit.SECONDS);
                    } catch (InterruptedException e) {
                        slowInterrupted.countDown();
                        Thread.currentThread().interrupt();
                    }
                    emit.accept(List.of(place("too late: " + query))); // superseded: never listed
                    return;
                }
                emit.accept(List.of(place("first " + query)));
                emit.accept(List.of(place("second " + query)));
            };
        }

        static PaletteJump.Row place(String snippet) {
            return new PaletteJump.Row(
                    PaletteJump.Kind.TEXT, "jump.text." + snippet, "A session", snippet, false, 0, 5, "", () -> {});
        }
    }

    private static boolean onFx(java.util.concurrent.Callable<Boolean> check) {
        try {
            return FxTestSupport.callOnFx(check);
        } catch (Exception e) {
            return false;
        }
    }

    private static CommandPalette palette(CommandRegistry reg, PaletteJump.@Nullable Source source) throws Exception {
        return FxTestSupport.callOnFx(() -> {
            CommandPalette p = new CommandPalette(reg, new KeymapManager());
            OverlayHost overlay = new OverlayHost();
            overlay.install(new StackPane());
            p.setOverlayHost(overlay);
            if (source != null) {
                p.setJumpSource(source, "ade.jump");
            }
            return p;
        });
    }

    private static CommandRegistry registry() {
        CommandRegistry reg = new CommandRegistry();
        reg.register(Command.of("app.quit", "File: Quit", () -> {}));
        reg.register(Command.of("edit.copy", "Edit: Copy", () -> {}));
        return reg;
    }

    private static int sizeOf(CommandPalette p) {
        try {
            return details(p).size();
        } catch (Exception e) {
            return -1;
        }
    }

    private static List<String> details(CommandPalette p) throws Exception {
        return FxTestSupport.callOnFx(() -> {
            List<String> out = new ArrayList<>();
            for (Command c : p.listedRows()) {
                if (c instanceof PaletteJump.Row r && r.kind() == PaletteJump.Kind.TEXT) {
                    out.add(r.detail());
                }
            }
            return out;
        });
    }

    @Test
    void theTranscriptsAreSearchedOffTheFxThreadAndANewQueryCancelsTheLastSearch() throws Exception {
        Stand stand = new Stand();
        CommandPalette p = palette(registry(), stand);
        FxTestSupport.runOnFx(() -> {
            p.showJump();
            assertTrue(p.showsJump());
            assertEquals(3, p.listedRows().size(), "the session and the commands, at once");
            assertTrue(stand.queries.isEmpty(), "no query: no transcript is searched");
            p.typeForTest("sl");
        });
        Await.until(() -> onFx(() -> !p.filtering()), "the rows for 'sl'");
        assertTrue(stand.queries.isEmpty(), "two characters: no transcript is searched");

        FxTestSupport.runOnFx(() -> p.typeForTest("slow"));
        assertTrue(stand.slowStarted.await(10, TimeUnit.SECONDS), "the search started");
        Await.until(() -> onFx(() -> !p.filtering()), "the rows for 'slow'");
        FxTestSupport.runOnFx(() -> {
            assertTrue(p.searchingText(), "still searching");
            assertEquals("Fix the slow search", p.listedRows().get(0).title(), "the session did not wait for it");
            ListViewPlaceholder.check(p);
            p.typeForTest("walrus"); // a new query
        });
        assertTrue(stand.slowInterrupted.await(10, TimeUnit.SECONDS), "the last query's search was interrupted");
        Await.until(() -> onFx(() -> !p.searchingText()), "the new search ended");
        FxTestSupport.drainFx(); // what the interrupted one handed on as it stopped has reached the FX thread
        Await.until(() -> sizeOf(p) == 2, "the places stream in, one batch at a time");
        assertEquals(List.of("first walrus", "second walrus"), details(p), "nothing of the cancelled search");
        assertEquals(List.of("slow", "walrus"), stand.queries);
        for (Thread t : stand.searchedOn) {
            assertFalse(t.getName().contains("JavaFX Application Thread"), "searched on " + t.getName());
        }
        assertTrue(stand.searchedOn.stream().allMatch(t -> t.getName().equals(PaletteJump.TEXT_THREAD)));

        FxTestSupport.runOnFx(() -> {
            p.hide();
            assertFalse(p.showsJump());
        });
    }

    /** The empty list says the transcripts are still searched. */
    private static final class ListViewPlaceholder {
        static void check(CommandPalette p) {
            javafx.scene.control.ListView<Command> list = FxTestSupport.field(p, "list");
            assertTrue(list.getPlaceholder() instanceof Label l
                    && l.getText().equals(Messages.tr("palette.jump.searching")));
        }
    }

    @Test
    void aPaletteWithNoSourceIsTheIdePaletteItWas() throws Exception {
        CommandPalette p = palette(registry(), null);
        FxTestSupport.runOnFx(() -> {
            p.show();
            TextField input = FxTestSupport.field(p, "input");
            Label hint = FxTestSupport.field(p, "hint");
            javafx.scene.control.ListView<Command> list = FxTestSupport.field(p, "list");
            assertEquals(Messages.tr("palette.prompt"), input.getPromptText(), "Run command… (PAL-10)");
            assertFalse(hint.getText().contains(Messages.tr("palette.jump.sigils")), "no sigils in its legend");
            assertEquals(null, list.getPlaceholder());
            assertEquals(List.of("app.quit", "edit.copy"), ids(p.listedRows()), "the registry's order (PAL-04)");
            assertFalse(p.showsJump());
            p.hide();
            p.showJump(); // asked to jump with nothing to jump to: the commands alone
            assertFalse(p.showsJump());
            assertTrue(p.listedRows().stream().noneMatch(c -> c instanceof PaletteJump.Row));
            assertEquals(Messages.tr("palette.prompt"), input.getPromptText());
            p.typeForTest("> quit"); // a sigil is a character of the query, as it always was
        });
        Await.until(() -> onFx(() -> !p.filtering()), "the rows for '> quit'");
        assertEquals(
                ids(CommandPalette.orderedMatches(registry().all(), "> quit")),
                ids(FxTestSupport.callOnFx(p::listedRows)),
                "the IDE's palette matches the query as typed");

        // Opened to jump and then as the palette: the palette's own prompt, legend and rows come back.
        CommandPalette both = palette(registry(), new Stand());
        FxTestSupport.runOnFx(() -> {
            both.showJump();
            both.hide();
            both.show();
            TextField input = FxTestSupport.field(both, "input");
            Label hint = FxTestSupport.field(both, "hint");
            assertEquals(Messages.tr("palette.prompt"), input.getPromptText());
            assertFalse(hint.getText().contains(Messages.tr("palette.jump.sigils")));
            assertEquals(List.of("app.quit", "edit.copy"), ids(both.listedRows()));
        });
    }

    private static List<String> ids(List<Command> rows) {
        return rows.stream().map(Command::id).toList();
    }

    @Test
    void enterWhileTheRowsAreStillComingRunsTheFirstOnceTheyLand() throws Exception {
        List<String> ran = new CopyOnWriteArrayList<>();
        Stand stand = new Stand() {
            @Override
            public List<PaletteJump.Row> sessions() {
                return List.of(PaletteJump.Row.of(
                        PaletteJump.Kind.SESSION,
                        "jump.session.1",
                        "Fix the login",
                        "",
                        false,
                        () -> ran.add("login")));
            }
        };
        CommandPalette p = palette(registry(), stand);
        CountDownLatch done = new CountDownLatch(1);
        Platform.runLater(() -> {
            p.showJump();
            p.typeForTest("login");
            p.acceptForTest(); // before the ranked rows land
            done.countDown();
        });
        assertTrue(done.await(10, TimeUnit.SECONDS));
        Await.until(() -> !ran.isEmpty(), "the session chosen once its row landed");
        assertEquals(List.of("login"), ran);
        assertNotNull(stand);
    }
}

package com.editora.ui;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;
import java.util.function.Function;

import com.editora.editor.EditorBuffer;
import com.editora.editor.EditorFx;
import com.editora.editor.PluginMarkup;
import com.editora.plugin.Decorations;
import com.editora.plugin.Decorations.Range;
import com.editora.plugin.Decorator;
import com.editora.plugin.DecoratorHandle;
import com.editora.plugin.DocumentInfo;
import com.editora.plugin.DocumentSnapshot;
import com.editora.testkit.Await;
import com.editora.text.LspDiagnostic;
import com.editora.text.SemanticToken;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static com.editora.i18n.Messages.tr;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Plugins' decorators in a window (plugin API level 2): when a file is asked about, what of an answer is drawn and
 * where, what an edit, a failure, a refresh or the Settings switch does. Passes run on a queue the test drains, so
 * each step is exact.
 */
@Tag("fx")
class PluginDecorationsFxTest {

    @BeforeAll
    static void boot() throws Exception {
        EditorFx.boot();
    }

    @TempDir
    Path dir;

    /** Passes waiting to run: the test runs them with {@link #runPasses}. */
    private final ConcurrentLinkedQueue<Runnable> passes = new ConcurrentLinkedQueue<>();

    private final List<EditorBuffer> buffers = new ArrayList<>();
    private @Nullable EditorBuffer active;
    private final Set<String> off = new HashSet<>();
    private final List<EditorBuffer> problemsChanged = new CopyOnWriteArrayList<>();
    private final List<String> errors = new CopyOnWriteArrayList<>();
    private PluginDecorations decorations;

    @BeforeEach
    void setUp() {
        PluginDecorations.executorForTest(passes::add);
        decorations = new PluginDecorations(new PluginDecorations.Ops() {
            @Override
            public @Nullable EditorBuffer activeBuffer() {
                return active;
            }

            @Override
            public void forEachBuffer(Consumer<EditorBuffer> action) {
                List.copyOf(buffers).forEach(action);
            }

            @Override
            public Set<String> switchedOff() {
                return Set.copyOf(off);
            }

            @Override
            public void problemsChanged(EditorBuffer buffer) {
                problemsChanged.add(buffer);
                buffer.setLspDiagnostics(decorations.rejoined(buffer));
            }

            @Override
            public void error(String message) {
                errors.add(message);
            }
        });
    }

    @AfterEach
    void tearDown() throws Exception {
        PluginDecorations.executorForTest(null);
        EditorFx.onFx(() -> buffers.forEach(EditorBuffer::dispose));
    }

    /** A buffer on {@code name} in the temp folder, wired, in front. */
    private EditorBuffer open(String name, String text) throws Exception {
        return EditorFx.callFx(() -> {
            EditorBuffer b = new EditorBuffer();
            b.setPath(dir.resolve(name));
            b.getArea().replaceText(text);
            buffers.add(b);
            decorations.wire(b);
            active = b;
            return b;
        });
    }

    /** Runs every waiting pass, then lets their answers land on the FX thread. */
    private void runPasses() throws Exception {
        Runnable r;
        while ((r = passes.poll()) != null) {
            r.run();
        }
        EditorFx.drain();
    }

    /** A decorator that answers with {@code answer} and counts its passes. */
    private static final class Fake implements Decorator {
        final AtomicInteger passes = new AtomicInteger();
        final List<String> clicks = new CopyOnWriteArrayList<>();
        volatile Function<DocumentSnapshot, Decorations> answer;
        volatile boolean applies = true;

        Fake(Function<DocumentSnapshot, Decorations> answer) {
            this.answer = answer;
        }

        @Override
        public boolean appliesTo(DocumentInfo doc) {
            return applies;
        }

        @Override
        public Decorations decorate(DocumentSnapshot doc) {
            passes.incrementAndGet();
            return answer.apply(doc);
        }

        @Override
        public void clicked(DocumentInfo doc, String key, int line) {
            clicks.add(doc.path().getFileName() + ":" + key + "@" + line);
        }
    }

    private DecoratorHandle register(String id, String plugin, Decorator d) throws Exception {
        return EditorFx.callFx(
                () -> decorations.register("plugin." + plugin + "." + id, plugin, plugin + " Name", d, null));
    }

    /** Every TODO on a line: washed, marked, reported, noted, and its word coloured as a keyword. */
    private static Decorations todos(DocumentSnapshot doc) {
        var b = Decorations.builder();
        for (int i = 0; i < doc.lineCount(); i++) {
            int at = doc.line(i).indexOf("TODO");
            if (at >= 0) {
                Range r = Range.of(i, at, at + 4);
                b.token(r, Decorations.TokenRole.KEYWORD)
                        .highlight(r, Decorations.Tint.WARNING)
                        .problem(r, Decorations.Severity.INFO, "a TODO")
                        .note(Decorations.InlineNote.endOfLine(i, "old", Decorations.Tint.MUTED))
                        .gutter(new Decorations.GutterMark(
                                i, Decorations.GutterIcon.FLAG, Decorations.Tint.WARNING, "TODO", "todo"));
            }
        }
        return b.build();
    }

    @Test
    void aShownFileIsAskedAndTheAnswerDrawnWhereEachKindGoes() throws Exception {
        EditorBuffer b = open("a.txt", "one\nTODO two\n");
        Fake fake = new Fake(PluginDecorationsFxTest::todos);
        register("todos", "todo", fake);
        runPasses();
        assertEquals(1, fake.passes.get());
        EditorFx.onFx(() -> {
            PluginMarkup m = b.pluginMarkup();
            assertEquals(List.of(new PluginMarkup.Wash(1, 0, 1, 4, "warning")), m.washes());
            assertEquals("flag", m.marks().get(1).icon());
            assertEquals("plugin.todo.todos", m.marks().get(1).owner());
            assertEquals("old", m.notes().get(1).get(0).text());
            LspDiagnostic p = m.problems().get(0);
            assertEquals("todo Name", p.source(), "a problem's source is the plugin's name");
            assertEquals(LspDiagnostic.Severity.INFO, p.severity());
            assertEquals(List.of(b), problemsChanged);
            assertEquals(List.of(p), decorations.rejoined(b));
        });
    }

    @Test
    void anAnswerForTextThatHasSinceChangedIsDropped() throws Exception {
        EditorBuffer b = open("a.txt", "TODO\n");
        register("todos", "todo", new Fake(PluginDecorationsFxTest::todos));
        EditorFx.onFx(() -> b.getArea().insertText(0, "x")); // typed before the pass ran
        runPasses();
        EditorFx.onFx(() -> assertTrue(b.pluginMarkup().isEmpty(), "asked about the old text: not drawn"));
        Await.until(() -> !passes.isEmpty(), "asked again a pause after the edit");
        runPasses();
        EditorFx.onFx(() -> assertEquals(1, b.pluginMarkup().washes().size()));
    }

    @Test
    void aPassOfTheSameFileCancelsTheOneBeforeIt() throws Exception {
        open("a.txt", "TODO\n");
        Fake fake = new Fake(doc -> Decorations.none());
        DecoratorHandle h = register("todos", "todo", fake);
        EditorFx.onFx(h::refresh); // a second pass before the first ran
        assertEquals(1, passes.size(), "the second waits for the first to return: one pass per file at a time");
        passes.poll().run(); // the first: it was cancelled, so it does not even ask
        EditorFx.drain();
        assertEquals(0, fake.passes.get());
        assertEquals(1, passes.size(), "the second starts once the first returned");
        runPasses();
        assertEquals(1, fake.passes.get());
    }

    /**
     * A pass the decorator is still in when the file is asked again: the new pass does not run beside it, as {@link
     * Decorator#decorate} promises; it runs once the first returns (release review 2026-12-07, EDIT-4).
     */
    @Test
    void aSecondPassNeverRunsBesideTheFirst() throws Exception {
        open("a.txt", "TODO\n");
        AtomicInteger inside = new AtomicInteger();
        AtomicInteger most = new AtomicInteger();
        CountDownLatch entered = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        Fake fake = new Fake(doc -> {
            most.accumulateAndGet(inside.incrementAndGet(), Math::max);
            entered.countDown();
            try {
                release.await(10, TimeUnit.SECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            inside.decrementAndGet();
            return Decorations.none();
        });
        DecoratorHandle h = register("todos", "todo", fake);
        Thread first = new Thread(passes.poll());
        first.start();
        assertTrue(entered.await(10, TimeUnit.SECONDS));
        EditorFx.onFx(h::refresh); // asked again while the first is inside decorate
        EditorFx.onFx(h::refresh);
        assertTrue(passes.isEmpty(), "no second pass beside the first: " + passes.size());
        release.countDown();
        first.join(10_000);
        EditorFx.drain();
        assertEquals(1, passes.size(), "one pass for the two asks, after the first returned");
        runPasses();
        assertEquals(2, fake.passes.get());
        assertEquals(1, most.get(), "never two at once");
    }

    /**
     * A pass that does not return is named and its decorator rests, in every file, until it does; then it is asked
     * again (EDIT-4).
     */
    @Test
    void aHungPassIsNamedAndItsDecoratorRestsUntilItReturns() throws Exception {
        PluginDecorations.hungAfterForTest(100);
        try {
            EditorBuffer a = open("a.txt", "TODO\n");
            CountDownLatch release = new CountDownLatch(1);
            Fake fake = new Fake(doc -> {
                try {
                    release.await(10, TimeUnit.SECONDS);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
                return PluginDecorationsFxTest.todos(doc);
            });
            DecoratorHandle h = register("todos", "todo", fake);
            Thread stuck = new Thread(passes.poll());
            stuck.start();
            String hung = tr("status.plugins.decoratorHung", "todo Name", 1);
            Await.until(() -> errors.contains(hung), "named in the status line: " + errors);
            assertTrue(PluginDecorations.hung("plugin.todo.todos"));

            EditorBuffer b = open("b.txt", "TODO\n"); // another file, in front
            EditorFx.onFx(h::refresh);
            assertTrue(passes.isEmpty(), "a hung decorator is not asked again");

            release.countDown();
            stuck.join(10_000);
            EditorFx.drain();
            assertFalse(PluginDecorations.hung("plugin.todo.todos"));
            assertEquals(1, errors.stream().filter(hung::equals).count(), "named once");
            EditorFx.onFx(() -> decorations.shownNow(b));
            runPasses(); // b's pass, and a's again when it counts as shown (the refresh is owed to it)
            EditorFx.onFx(() -> assertEquals(1, a.pluginMarkup().washes().size(), "a's answer is drawn"));
            EditorFx.onFx(() -> assertEquals(
                    1, b.pluginMarkup().washes().size(), "asked again once it returned: " + fake.passes.get()));
        } finally {
            PluginDecorations.hungAfterForTest(0);
        }
    }

    @Test
    void aDecoratorIsAskedOnlyAboutTheFilesItAppliesToAndOnlyShownOnes() throws Exception {
        EditorBuffer hidden = open("b.txt", "TODO\n");
        EditorBuffer front = open("a.txt", "TODO\n");
        EditorFx.onFx(() -> hidden.setRenderingActive(false));
        Fake fake = new Fake(PluginDecorationsFxTest::todos);
        register("todos", "todo", fake);
        runPasses();
        assertEquals(1, fake.passes.get(), "the background tab waits");
        EditorFx.onFx(() -> {
            assertFalse(front.pluginMarkup().isEmpty());
            assertTrue(hidden.pluginMarkup().isEmpty());
            active = hidden;
            decorations.shownNow(hidden);
        });
        runPasses();
        assertEquals(2, fake.passes.get(), "asked when shown");
        EditorFx.onFx(() -> decorations.shownNow(hidden));
        runPasses();
        assertEquals(2, fake.passes.get(), "shown again with nothing new: not asked again");

        fake.applies = false;
        EditorFx.onFx(() -> {
            hidden.getArea().insertText(0, "x");
            decorations.shownNow(hidden);
        });
        runPasses();
        assertEquals(2, fake.passes.get(), "a file it does not apply to is not asked about");
        EditorFx.onFx(() -> assertTrue(hidden.pluginMarkup().isEmpty(), "and what it drew there goes"));
    }

    @Test
    void untitledLargeAndNarrowedFilesAreNotAsked() throws Exception {
        EditorBuffer b = open("a.txt", "TODO\nTODO\n");
        EditorBuffer untitled = EditorFx.callFx(() -> {
            EditorBuffer u = new EditorBuffer();
            u.getArea().replaceText("TODO\n");
            buffers.add(u);
            decorations.wire(u);
            return u;
        });
        Fake fake = new Fake(PluginDecorationsFxTest::todos);
        register("todos", "todo", fake);
        runPasses();
        EditorFx.onFx(() -> {
            assertFalse(b.pluginMarkup().isEmpty());
            active = untitled;
            decorations.shownNow(untitled);
        });
        runPasses();
        assertEquals(1, fake.passes.get(), "an untitled buffer has no file to tell the decorator of");
        EditorFx.onFx(() -> {
            active = b;
            assertTrue(b.narrowTo(0, 5));
        });
        Await.until(EditorFx.checkOnFx(() -> b.pluginMarkup().isEmpty()), "narrowed: its decorations are taken back");
        runPasses();
        assertEquals(1, fake.passes.get());
    }

    @Test
    void aFailingDecoratorIsNamedOnceAndRestsAfterThreeFailuresUntilAnEdit() throws Exception {
        EditorBuffer b = open("a.txt", "TODO\n");
        Fake fake = new Fake(doc -> {
            throw new IllegalStateException("boom");
        });
        DecoratorHandle h = register("todos", "todo", fake);
        runPasses();
        assertEquals(List.of(tr("status.plugins.decoratorFailed", "todo Name", "boom")), errors);
        for (int i = 0; i < 4; i++) {
            EditorFx.onFx(h::refresh);
            runPasses();
        }
        assertEquals(PluginDecorations.MAX_FAILURES, fake.passes.get(), "three in a row, then it rests");
        assertEquals(1, errors.size(), "said once");

        fake.answer = PluginDecorationsFxTest::todos;
        EditorFx.onFx(() -> b.getArea().insertText(0, " "));
        Await.until(() -> !passes.isEmpty(), "an edit gives it another go");
        runPasses();
        EditorFx.onFx(() -> assertFalse(b.pluginMarkup().isEmpty()));
    }

    @Test
    void appliesToThrowingCountsAsAFailure() throws Exception {
        open("a.txt", "TODO\n");
        register("todos", "todo", new Decorator() {
            @Override
            public boolean appliesTo(DocumentInfo doc) {
                throw new IllegalArgumentException();
            }

            @Override
            public Decorations decorate(DocumentSnapshot doc) {
                return Decorations.none();
            }
        });
        runPasses();
        assertEquals(List.of(tr("status.plugins.decoratorFailed", "todo Name", "IllegalArgumentException")), errors);
    }

    @Test
    void refreshAsksAgainAndRemoveTakesEverythingBack() throws Exception {
        EditorBuffer b = open("a.txt", "TODO\n");
        Fake fake = new Fake(PluginDecorationsFxTest::todos);
        DecoratorHandle h = register("todos", "todo", fake);
        runPasses();
        EditorFx.onFx(() -> h.refresh(dir.resolve("other.txt")));
        runPasses();
        assertEquals(1, fake.passes.get(), "a file not open here: nothing to ask");
        EditorFx.onFx(() -> h.refresh(dir.resolve("a.txt")));
        runPasses();
        assertEquals(2, fake.passes.get());
        problemsChanged.clear();
        EditorFx.onFx(h::remove);
        EditorFx.drain();
        EditorFx.onFx(() -> {
            assertTrue(b.pluginMarkup().isEmpty());
            assertEquals(List.of(b), problemsChanged, "its problems leave the Problems window too");
            assertFalse(decorations.active());
        });
        EditorFx.onFx(h::refresh);
        runPasses();
        assertEquals(2, fake.passes.get(), "a removed decorator is not asked again");
    }

    @Test
    void theSettingsSwitchTakesAPluginsDecorationsBackAndBringsThemAgain() throws Exception {
        EditorBuffer b = open("a.txt", "TODO\n");
        Fake fake = new Fake(PluginDecorationsFxTest::todos);
        register("todos", "todo", fake);
        runPasses();
        assertTrue(PluginDecorations.decorates("todo"), "Settings offers the switch for it");
        off.add("todo");
        EditorFx.onFx(decorations::settingsChanged);
        EditorFx.onFx(() -> assertTrue(b.pluginMarkup().isEmpty()));
        EditorFx.onFx(() -> decorations.shownNow(b));
        runPasses();
        assertEquals(1, fake.passes.get(), "switched off: not asked");
        off.clear();
        EditorFx.onFx(decorations::settingsChanged);
        runPasses();
        assertEquals(2, fake.passes.get());
        EditorFx.onFx(() -> assertFalse(b.pluginMarkup().isEmpty()));
        EditorFx.onFx(decorations::settingsChanged); // nothing changed: nothing asked
        assertTrue(passes.isEmpty());
    }

    @Test
    void twoDecoratorsAreDrawnTogetherAndTheFirstMarkOfALineWins() throws Exception {
        EditorBuffer b = open("a.txt", "TODO\n");
        register("todos", "todo", new Fake(PluginDecorationsFxTest::todos));
        register(
                "stars",
                "star",
                new Fake(doc -> Decorations.builder()
                        .gutter(new Decorations.GutterMark(
                                0, Decorations.GutterIcon.STAR, Decorations.Tint.ACCENT, null, null))
                        .token(Range.of(0, 0, 2), Decorations.TokenRole.STRING)
                        .build()));
        runPasses();
        EditorFx.onFx(() -> {
            assertEquals("flag", b.pluginMarkup().marks().get(0).icon(), "registered first, drawn");
            assertEquals(1, b.pluginMarkup().washes().size());
        });
        EditorFx.onFx(() -> decorations.removePlugin("todo"));
        EditorFx.onFx(() -> assertEquals("star", b.pluginMarkup().marks().get(0).icon(), "the other's mark now"));
    }

    @Test
    void aFreshAnswerWaitsForTheOthersSoNoneIsDrawnWhereItsTextWas() throws Exception {
        EditorBuffer b = open("a.txt", "TODO\n");
        Fake first = new Fake(PluginDecorationsFxTest::todos);
        Fake second = new Fake(doc -> Decorations.builder()
                .highlight(Range.of(0, 0, 2), Decorations.Tint.SUCCESS)
                .build());
        register("todos", "todo", first);
        register("starts", "start", second);
        runPasses();
        EditorFx.onFx(() -> b.getArea().insertText(0, "new first line\n"));
        Await.until(() -> passes.size() == 2, "both asked again after the pause");
        passes.poll().run(); // the first decorator answers; the second has not yet
        EditorFx.drain();
        EditorFx.onFx(() -> assertTrue(
                b.pluginMarkup().washes().isEmpty(),
                "nothing redrawn yet: the second's answer is for the old text, its wash would land on the new line 0 "
                        + b.pluginMarkup().washes()));
        runPasses();
        EditorFx.onFx(() -> assertEquals(
                List.of(new PluginMarkup.Wash(1, 0, 1, 4, "warning"), new PluginMarkup.Wash(0, 0, 0, 2, "success")),
                b.pluginMarkup().washes(),
                "both answered for this text: drawn together"));

        EditorFx.onFx(() -> b.getArea().insertText(0, "x"));
        Await.until(() -> passes.size() == 2, "asked again");
        passes.clear(); // neither pass runs: the decorators are still busy
        EditorFx.onFx(() -> decorations.removePlugin("start"));
        EditorFx.onFx(() -> assertFalse(
                b.pluginMarkup().washes().isEmpty(), "the first's answer is coming: nothing redrawn from old answers"));
    }

    @Test
    void aClickOnAMarkOrNoteTellsItsDecorator() throws Exception {
        EditorBuffer b = open("a.txt", "x\nTODO\n");
        Fake fake = new Fake(PluginDecorationsFxTest::todos);
        register("todos", "todo", fake);
        runPasses();
        EditorFx.onFx(() -> {
            PluginMarkup.Mark mark = b.pluginMarkup().marks().get(1);
            ClickProbe.click(b, mark);
        });
        assertEquals(List.of("a.txt:todo@1"), fake.clicks);
    }

    @Test
    void anAnswerIsClampedToTheTextAndCappedAndItsTokensSplitPerLine() throws Exception {
        PluginDecorations.Snapshot doc =
                new PluginDecorations.Snapshot(dir.resolve("a.txt"), "plaintext", "abc\nde\n", 1, new AtomicBoolean());
        assertEquals(3, doc.lineCount());
        assertEquals("de", doc.line(1));
        assertEquals("", doc.line(2));
        assertThrows(IndexOutOfBoundsException.class, () -> doc.line(3));
        List<Decorations.Highlight> many = new ArrayList<>();
        for (int i = 0; i < Decorations.MAX_HIGHLIGHTS + 5; i++) {
            many.add(new Decorations.Highlight(Range.of(0, 0, 1), Decorations.Tint.INFO));
        }
        Decorations raw = new Decorations(
                List.of(
                        new Decorations.TokenStyle(new Range(0, 1, 1, 9), Decorations.TokenRole.STRING, false, true),
                        new Decorations.TokenStyle(Range.of(7, 0, 1), Decorations.TokenRole.KEYWORD)),
                many,
                List.of(new Decorations.Problem(new Range(1, 0, 9, 3), Decorations.Severity.ERROR, "x", "E", null)),
                List.of(new Decorations.InlineNote(0, 1, "two\nlines", Decorations.Tint.SUCCESS, null, null)),
                List.of(new Decorations.GutterMark(5, Decorations.GutterIcon.DOT, Decorations.Tint.MUTED, null, null)));
        PluginDecorations.Answer a = decorations.convert(raw, doc, "P", "plugin.p.d");
        assertEquals(
                List.of(
                        new SemanticToken(0, 1, 2, "string plugin-italic"),
                        new SemanticToken(1, 0, 2, "string plugin-italic")),
                a.tokens(),
                "a range over two lines is a token on each, cut at each line's end; one past the text is left out");
        assertEquals(Decorations.MAX_HIGHLIGHTS, a.washes().size());
        LspDiagnostic p = a.problems().get(0);
        assertEquals(2, p.endLine(), "a problem running past the text ends on its last line");
        assertEquals(0, p.endCol());
        assertEquals("E", p.code());
        assertEquals("two lines", a.notes().get(0).text(), "a note is one line");
        assertTrue(a.marks().isEmpty(), "a mark past the last line is left out");
        assertEquals(PluginDecorations.Answer.NONE, decorations.convert(Decorations.none(), doc, "P", "o"));
        for (Decorations.TokenRole role : Decorations.TokenRole.values()) {
            assertTrue(PluginDecorations.TOKEN_CLASSES.containsKey(role), role + " has a class");
        }
    }

    @Test
    void theServersProblemsAreRememberedAndJoined() throws Exception {
        EditorBuffer b = open("a.txt", "TODO\n");
        LspDiagnostic server = new LspDiagnostic(0, 0, 0, 1, LspDiagnostic.Severity.ERROR, "s", null, "srv");
        EditorFx.onFx(() -> {
            assertEquals(List.of(server), decorations.joined(b, List.of(server)), "no plugin answered: as it was");
            assertEquals(List.of(server), decorations.joined(null, List.of(server)));
        });
        register("todos", "todo", new Fake(PluginDecorationsFxTest::todos));
        runPasses();
        EditorFx.onFx(() -> {
            List<LspDiagnostic> joined = decorations.joined(b, List.of(server));
            assertEquals(2, joined.size());
            assertEquals(server, joined.get(0));
            assertEquals(joined, decorations.rejoined(b));
        });
    }

    /** Fires a click on a plugin mark's gutter slot, as the user would. */
    private static final class ClickProbe {
        static void click(EditorBuffer b, PluginMarkup.Mark mark) {
            var row = b.getArea().getParagraphGraphicFactory().apply(mark.line());
            var node = row.lookup(".plugin-gutter-mark");
            node.getParent()
                    .fireEvent(new javafx.scene.input.MouseEvent(
                            javafx.scene.input.MouseEvent.MOUSE_CLICKED,
                            0,
                            0,
                            0,
                            0,
                            javafx.scene.input.MouseButton.PRIMARY,
                            1,
                            false,
                            false,
                            false,
                            false,
                            true,
                            false,
                            false,
                            true,
                            false,
                            true,
                            null));
        }
    }
}

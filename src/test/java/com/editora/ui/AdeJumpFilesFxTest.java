package com.editora.ui;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import com.editora.ade.AdeController;
import com.editora.command.Command;
import com.editora.perf.BlockingSites;
import com.editora.search.SearchQuery;
import com.editora.search.SearchService;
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
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The shown session's folder in the ADE's Jump To… (T5 of docs/ade-ide-tools.md): its files and the lines of its code
 * that hold the words are listed in two sections under the sessions, projects and commands and above the transcripts'
 * places; nothing is searched before a query is typed, nor the code before three characters; the next character
 * cancels the walk and the search for the last query; a row chosen shows its file in the Files pane at the line with
 * the words marked; and Alt+Enter puts it in the composer as an {@code @} mention.
 */
@Tag("fx")
class AdeJumpFilesFxTest {

    @TempDir
    Path dir;

    private FxWindowFixture fx;
    private Path project;
    private Path shelf;
    private SessionRecord login;

    @BeforeAll
    static void boot() throws Exception {
        FxTestSupport.bootToolkit();
    }

    @AfterEach
    void tearDown() throws Exception {
        BlockingSites.listenForTest(null);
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
     * An ADE window on project "editora", its one session shown. The project holds {@code src/Shelf.java} (the walrus on
     * line 5), {@code docs/walrus.md}, and {@code build/Walrus.java}, which its {@code .gitignore} leaves out; the
     * session's transcript names the walrus too.
     */
    private AdeSessions openAde() throws Exception {
        project = Files.createDirectories(dir.resolve("editora"));
        shelf = write(
                "src/Shelf.java",
                "package shelf;\n\n/** Holds the stock. */\nclass Shelf {\n    int walrusCount;\n}\n");
        write("docs/walrus.md", "# Notes\n\nThe walrus counts the oysters.\n");
        write("build/Walrus.java", "class Walrus { int walrus; }\n");
        write(".gitignore", "build/\n");
        fx = FxWindowFixture.create(
                dir.resolve("config"), shared -> shared.getSettings().setKeymap("cua"));
        FxTestSupport.runOnFx(() -> {
            fx.shared.projects().createOrGet("editora", project);
            fx.shared.saveProjectsQueued();
        });
        login = SessionRecord.create("claude", project.toString(), "Fix the login form", System.currentTimeMillis());
        AtomicReference<SessionCatalog> opened = new AtomicReference<>();
        SessionCatalogs.of(fx.shared)
                .run(c -> {
                    c.add(login);
                    opened.set(c);
                })
                .get(30, TimeUnit.SECONDS);
        TranscriptLog.append(
                opened.get().transcriptFile(login.id()),
                List.of("{\"v\":1,\"type\":\"prompt\",\"text\":\"What does the walrus count?\"}"));
        FxTestSupport.runOnFx(() -> fx.windowManager.openAde(project));
        Await.until(
                () -> onFx(() -> fx.ade() != null
                        && fx.ade().isBuilt()
                        && fx.ade().content() instanceof AdeSessions s
                        && s.catalog() != null
                        && s.list().select(login.id())),
                "the ADE window built and its session listed");
        AdeSessions sessions =
                FxTestSupport.callOnFx(() -> (AdeSessions) fx.ade().content());
        Await.until(() -> onFx(() -> login.id().equals(sessions.shownId())), "the session shown");
        return sessions;
    }

    private Path write(String rel, String text) throws Exception {
        Path p = project.resolve(rel);
        Files.createDirectories(p.getParent());
        Files.writeString(p, text);
        return p;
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

    private void openJump() throws Exception {
        FxTestSupport.runOnFx(() -> fx.ade().registry().run(AdeController.JUMP));
    }

    /** Types {@code query} into the open jump and waits for its rows, every section's included. */
    private List<Command> typed(String query) throws Exception {
        FxTestSupport.runOnFx(() -> palette().typeForTest(query));
        return landed(query);
    }

    private List<Command> landed(String query) throws Exception {
        Await.until(
                () -> onFx(() -> !palette().filtering() && !palette().searchingText()),
                "the rows for '" + query + "' landed");
        return FxTestSupport.callOnFx(() -> palette().listedRows());
    }

    private static List<PaletteJump.Row> of(List<Command> rows, PaletteJump.Kind kind) {
        List<PaletteJump.Row> out = new ArrayList<>();
        for (Command c : rows) {
            if (c instanceof PaletteJump.Row r && r.kind() == kind) {
                out.add(r);
            }
        }
        return out;
    }

    private static int first(List<Command> rows, PaletteJump.Kind kind) {
        for (int i = 0; i < rows.size(); i++) {
            if (rows.get(i) instanceof PaletteJump.Row r && r.kind() == kind) {
                return i;
            }
        }
        return -1;
    }

    private static int last(List<Command> rows, PaletteJump.Kind kind) {
        int at = -1;
        for (int i = 0; i < rows.size(); i++) {
            if (rows.get(i) instanceof PaletteJump.Row r && r.kind() == kind) {
                at = i;
            }
        }
        return at;
    }

    private void select(PaletteJump.Row row) throws Exception {
        FxTestSupport.runOnFx(() -> {
            javafx.scene.control.ListView<Command> list = FxTestSupport.field(palette(), "list");
            list.getSelectionModel().select(row);
        });
    }

    @Test
    void theFolderIsListedInTwoSectionsBetweenTheRankedRowsAndTheTranscripts() throws Exception {
        openAde();
        openJump();
        List<Command> rows = typed("walrus");
        List<PaletteJump.Row> files = of(rows, PaletteJump.Kind.FILE);
        assertEquals(1, files.size(), "the one file named so; build/ is gitignored: " + files);
        assertEquals("walrus.md", files.getFirst().title());
        assertEquals("docs", files.getFirst().detail(), "its folder in the session's folder");
        List<PaletteJump.Row> code = of(rows, PaletteJump.Kind.CODE);
        assertEquals(
                List.of("Shelf.java:5", "walrus.md:3"),
                code.stream().map(PaletteJump.Row::title).sorted().toList(),
                "the lines that hold the words, the ignored file's left out");
        PaletteJump.Row line = code.stream()
                .filter(r -> r.title().equals("Shelf.java:5"))
                .findFirst()
                .orElseThrow();
        assertEquals("int walrusCount;", line.detail(), "the line, its indent dropped");
        assertEquals("walrus", line.detail().substring(line.markFrom(), line.markTo()), "the words marked");
        assertFalse(of(rows, PaletteJump.Kind.TEXT).isEmpty(), "the transcript's place is still found");
        assertTrue(last(rows, PaletteJump.Kind.FILE) < first(rows, PaletteJump.Kind.CODE), "files, then code: " + rows);
        assertTrue(last(rows, PaletteJump.Kind.CODE) < first(rows, PaletteJump.Kind.TEXT), "then transcripts");
        int commands = -1;
        for (int i = 0; i < rows.size(); i++) {
            if (!(rows.get(i) instanceof PaletteJump.Row)) {
                commands = i;
            }
        }
        assertTrue(commands < first(rows, PaletteJump.Kind.FILE), "the ranked rows lead");
        FxTestSupport.runOnFx(() -> assertEquals(
                tr("palette.jump.prompt"),
                FxTestSupport.<javafx.scene.control.TextField>field(palette(), "input")
                        .getPromptText()));
    }

    @Test
    void theSlashSigilListsTheFolderAloneItsFilesAndItsCode() throws Exception {
        openAde();
        Set<String> sites = ConcurrentHashMap.newKeySet();
        BlockingSites.listenForTest((site, thread) -> sites.add(site));
        openJump();
        List<Command> rows = typed("/walrus");
        assertEquals(
                List.of("walrus.md"),
                of(rows, PaletteJump.Kind.FILE).stream()
                        .map(PaletteJump.Row::title)
                        .toList());
        assertEquals(2, of(rows, PaletteJump.Kind.CODE).size(), "the two lines: " + rows);
        assertTrue(
                rows.stream()
                        .allMatch(c -> c instanceof PaletteJump.Row r
                                && (r.kind() == PaletteJump.Kind.FILE || r.kind() == PaletteJump.Kind.CODE)),
                "no session, project, command or transcript: " + rows);
        assertFalse(sites.contains(AdeTranscriptSearch.SITE), "the transcripts are not searched");
    }

    @Test
    void nothingIsSearchedBeforeAQueryNorTheCodeBeforeThreeCharacters() throws Exception {
        openAde();
        Set<String> sites = ConcurrentHashMap.newKeySet();
        BlockingSites.listenForTest((site, thread) -> sites.add(site));
        openJump();
        landed("");
        assertFalse(sites.contains(AdeJumpFolder.FILES_SITE), "the jump opened walks nothing");
        assertFalse(sites.contains(AdeJumpFolder.CODE_SITE));
        typed("wa");
        assertTrue(sites.contains(AdeJumpFolder.FILES_SITE), "a query walks the folder for its names");
        assertFalse(sites.contains(AdeJumpFolder.CODE_SITE), "two characters search no code");
        List<Command> rows = typed("wal");
        assertTrue(sites.contains(AdeJumpFolder.CODE_SITE), "three do");
        assertFalse(of(rows, PaletteJump.Kind.CODE).isEmpty());
    }

    @Test
    void theNextCharacterCancelsTheWalkAndTheSearchForTheLastQuery() throws Exception {
        openAde();
        CountDownLatch never = new CountDownLatch(1);
        Map<String, Thread> held = new ConcurrentHashMap<>();
        Set<String> interrupted = ConcurrentHashMap.newKeySet();
        BlockingSites.listenForTest((site, thread) -> {
            if (!site.equals(AdeJumpFolder.FILES_SITE) && !site.equals(AdeJumpFolder.CODE_SITE)) {
                return;
            }
            if (held.putIfAbsent(site, thread) != null) {
                return; // only the first query's walk and search are held
            }
            try {
                never.await(); // held until the next character interrupts it
            } catch (InterruptedException e) {
                interrupted.add(site);
                Thread.currentThread().interrupt();
            }
        });
        openJump();
        FxTestSupport.runOnFx(() -> palette().typeForTest("walru"));
        Await.until(() -> held.size() == 2, "the walk and the search for 'walru' started");
        List<Command> rows = typed("walrus");
        Await.until(() -> interrupted.size() == 2, "both were interrupted by the next character");
        assertEquals(Set.of(AdeJumpFolder.FILES_SITE, AdeJumpFolder.CODE_SITE), interrupted);
        assertEquals(1, of(rows, PaletteJump.Kind.FILE).size(), "the rows are the latest query's: " + rows);
        assertEquals(2, of(rows, PaletteJump.Kind.CODE).size(), "and listed once: " + rows);
    }

    @Test
    void aLineChosenShowsItsFileInTheFilesPaneAtTheLineWithTheWordsMarked() throws Exception {
        AdeSessions sessions = openAde();
        openJump();
        PaletteJump.Row line = of(typed("walrusCount"), PaletteJump.Kind.CODE).getFirst();
        assertEquals("Shelf.java:5", line.title());
        select(line);
        FxTestSupport.runOnFx(() -> palette().acceptForTest());
        AdePanes panes = FxTestSupport.field(sessions, "panes");
        Await.until(
                () -> onFx(() -> "files".equals(panes.shown())
                        && filesPane(panes) instanceof AdeFilesPane files
                        && shelf.equals(files.viewing())
                        && !files.viewer().getSelectedText().isEmpty()),
                "the Files pane shows Shelf.java with the words selected");
        FxTestSupport.runOnFx(() -> {
            assertFalse(fx.ade().paletteShown(), "the card closed");
            AdeFilesPane files = (AdeFilesPane) java.util.Objects.requireNonNull(filesPane(panes));
            assertEquals("walrusCount", files.viewer().getSelectedText());
            assertEquals(4, files.viewer().getCurrentParagraph(), "line 5");
        });

        // A file chosen opens at its top, the pane already shown.
        openJump();
        PaletteJump.Row file = of(typed("walrus"), PaletteJump.Kind.FILE).getFirst();
        select(file);
        FxTestSupport.runOnFx(() -> palette().acceptForTest());
        Await.until(
                () -> onFx(() -> filesPane(panes) instanceof AdeFilesPane files
                        && project.resolve("docs/walrus.md").equals(files.viewing())
                        && files.viewer().getText().contains("oysters")),
                "walrus.md shown");
        FxTestSupport.runOnFx(() -> {
            assertEquals("files", panes.shown(), "the pane stayed (its command toggles it, so it was not run again)");
            AdeFilesPane files = (AdeFilesPane) java.util.Objects.requireNonNull(filesPane(panes));
            assertEquals(0, files.viewer().getCurrentParagraph());
            assertEquals("", files.viewer().getSelectedText());
        });
    }

    private static @Nullable AdePane filesPane(AdePanes panes) {
        Map<String, AdePane> built = FxTestSupport.field(panes, "built");
        return built.get("files");
    }

    @Test
    void altEnterPutsTheLineOrTheFileInTheComposerAsAMention() throws Exception {
        AdeSessions sessions = openAde();
        openJump();
        PaletteJump.Row line = of(typed("walrusCount"), PaletteJump.Kind.CODE).getFirst();
        assertNotNull(line.mention());
        select(line);
        FxTestSupport.runOnFx(() -> palette().mentionForTest());
        FxTestSupport.runOnFx(() -> {
            assertFalse(fx.ade().paletteShown(), "the card closed");
            List<AgentMention> mentions = sessions.composer().mentions();
            assertEquals(1, mentions.size(), String.valueOf(mentions));
            AgentMention m = mentions.getFirst();
            assertEquals(AgentMention.Kind.FILE, m.kind());
            assertEquals(shelf, m.path());
            assertEquals(5, m.line(), "the line, sent as the file at that line");
            assertEquals("Shelf.java:5", m.label());
        });

        openJump();
        PaletteJump.Row file = of(typed("Shelf"), PaletteJump.Kind.FILE).getFirst();
        select(file);
        FxTestSupport.runOnFx(() -> palette().mentionForTest());
        FxTestSupport.runOnFx(() -> {
            AgentMention m = sessions.composer().mentions().getLast();
            assertEquals(shelf, m.path());
            assertEquals(0, m.line(), "a file is the whole file");
            assertEquals("Shelf.java", m.label());
        });

        // A session row cannot be mentioned: Alt+Enter leaves the card open and the prompt as it was.
        openJump();
        PaletteJump.Row session = of(typed("#login"), PaletteJump.Kind.SESSION).getFirst();
        assertNull(session.mention());
        select(session);
        FxTestSupport.runOnFx(() -> {
            palette().mentionForTest();
            assertTrue(fx.ade().paletteShown());
            assertEquals(2, sessions.composer().mentions().size());
        });
    }

    @Test
    @org.junit.jupiter.api.condition.DisabledOnOs(org.junit.jupiter.api.condition.OS.WINDOWS) // a shell-script "rg"
    void theCodeIsSearchedWithRipgrepWhenFindInFilesUsesIt() throws Exception {
        openAde();
        // A stand-in for rg: it notes how it was run, then fails as a rejected pattern does, so the search falls back
        // to the walker and still lists the lines. What it noted says whether ripgrep was asked.
        Path marker = dir.resolve("rg-runs.txt");
        Path fake = dir.resolve("fake-rg.sh");
        Files.writeString(fake, "#!/bin/sh\nprintf '%s\\n' \"$*\" >> '" + marker + "'\nexit 2\n");
        assertTrue(fake.toFile().setExecutable(true));

        FxTestSupport.runOnFx(() -> {
            fx.shared.getSettings().setRipgrepCommand(fake.toString());
            fx.shared.getSettings().setRipgrepSearch(false);
        });
        openJump();
        assertEquals(2, of(typed("walrus"), PaletteJump.Kind.CODE).size());
        assertFalse(Files.exists(marker), "the setting off: ripgrep is not even looked for");

        FxTestSupport.runOnFx(() -> fx.shared.getSettings().setRipgrepSearch(true));
        List<Command> rows = typed("oysters");
        String runs = Files.readString(marker);
        assertTrue(runs.contains("--version"), "looked for, as the IDE's probe does: " + runs);
        assertTrue(runs.contains("oysters"), "and asked to search: " + runs);
        assertEquals(1, of(rows, PaletteJump.Kind.CODE).size(), "the walker answered after it failed: " + rows);

        typed("walrus");
        long probes = Files.readAllLines(marker).stream()
                .filter(l -> l.contains("--version"))
                .count();
        assertEquals(1, probes, "looked for once per command");
    }

    @Test
    void aCancelledSearchOfTheCodeNeverAnswers() throws Exception {
        openAde();
        SearchService service = new SearchService();
        try {
            AtomicInteger answered = new AtomicInteger();
            AtomicInteger dropped = new AtomicInteger();
            SearchService.Channel channel = service.newChannel();
            FxTestSupport.runOnFx(() -> {
                service.search(
                        channel,
                        new SearchQuery("walrus", false, false, false),
                        project,
                        Map.of(),
                        List.of(),
                        List.of(),
                        o -> answered.incrementAndGet(),
                        dropped::incrementAndGet);
                service.cancel(channel); // on the FX thread: its answer cannot have been handed over yet
            });
            assertEquals(1, dropped.get(), "its owner hears it was dropped");
            // A later search on the same channel still answers, after the cancelled one ran out.
            List<String> later = Collections.synchronizedList(new ArrayList<>());
            FxTestSupport.runOnFx(() -> service.search(
                    channel,
                    new SearchQuery("oysters", false, false, false),
                    project,
                    Map.of(),
                    List.of(),
                    List.of(),
                    o -> later.add(String.valueOf(o.totalMatches())),
                    null));
            Await.until(() -> !later.isEmpty(), "the next search answered");
            FxTestSupport.runOnFx(() -> {}); // whatever the cancelled search posted has run by now
            assertEquals(0, answered.get(), "the cancelled search never answered");
            assertEquals(List.of("1"), later);
        } finally {
            service.shutdown();
        }
    }

    private static String tr(String key) {
        return com.editora.i18n.Messages.tr(key);
    }
}

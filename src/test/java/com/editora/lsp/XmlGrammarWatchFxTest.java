package com.editora.lsp;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.TimeUnit;

import javafx.application.Platform;

import com.editora.testkit.Await;
import org.eclipse.lsp4j.FileEvent;
import org.eclipse.lsp4j.ServerCapabilities;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.testfx.api.FxToolkit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A schema changed on disk where the Project panel does not look — a collapsed folder — reaches the XML server,
 * which revalidates against it; its errors stayed stale until the next keystroke.
 */
@Tag("fx")
class XmlGrammarWatchFxTest {

    @BeforeAll
    static void bootToolkit() throws Exception {
        FxToolkit.registerPrimaryStage();
    }

    @TempDir
    Path root;

    private LspManager manager;
    private final List<FakeLanguageServer> fakes = new CopyOnWriteArrayList<>();

    @BeforeEach
    void setUp() {
        manager = new LspManager((f, d) -> {}, (t, m) -> {});
        manager.setSessionStarterForTest(session -> {
            FakeLanguageServer fake = new FakeLanguageServer();
            fakes.add(fake);
            session.attachForTest(fake, new ServerCapabilities());
        });
    }

    @AfterEach
    void tearDown() {
        manager.close();
    }

    @Test
    void aSchemaChangedInAFolderNobodyWatchesReachesTheXmlServer() throws Exception {
        Path xsd = Files.createDirectories(root.resolve("xsd")).resolve("note.xsd");
        Files.writeString(xsd, "<xs:schema/>\n");
        Path xml = Files.writeString(root.resolve("note.xml"), "<note/>\n");
        manager.configure(true, Map.of("xml", "lemminx"));
        manager.openDocument(xml, root, "xml", "<note/>\n");
        // the whole tree, project or not: the Project panel watches only its expanded folders
        assertEquals(Set.of(root.toAbsolutePath().normalize()), manager.watchedRoots());

        Files.writeString(root.resolve("readme.txt"), "not a grammar\n");
        Files.writeString(xsd, "<xs:schema><!-- urgent added --></xs:schema>\n");
        String uri = xsd.toUri().toString();
        List<FileEvent> seen = new CopyOnWriteArrayList<>();
        Await.holdsWithin(
                () -> {
                    try {
                        seen.clear();
                        seen.addAll(onFx(() -> List.copyOf(fakes.get(0).watchedFiles)).stream()
                                .flatMap(p -> p.getChanges().stream())
                                .toList());
                    } catch (Exception e) {
                        throw new IllegalStateException(e);
                    }
                    return seen.stream().anyMatch(e -> e.getUri().equals(uri));
                },
                Duration.ofSeconds(15));
        assertTrue(seen.stream().anyMatch(e -> e.getUri().equals(uri)), "the schema change: " + seen);

        manager.close();
        assertTrue(manager.watchedRoots().isEmpty(), "closed with the window");
    }

    private static <T> T onFx(Callable<T> task) throws Exception {
        var f = new CompletableFuture<T>();
        Platform.runLater(() -> {
            try {
                f.complete(task.call());
            } catch (Exception e) {
                f.completeExceptionally(e);
            }
        });
        return f.get(10, TimeUnit.SECONDS);
    }

    @Test
    void grammarFilesAreKnownByName() {
        assertTrue(LspFileWatching.xmlGrammarFile(Path.of("a/b/note.XSD")));
        assertTrue(LspFileWatching.xmlGrammarFile(Path.of("doc.dtd")));
        assertTrue(LspFileWatching.xmlGrammarFile(Path.of("s.rnc")));
        assertFalse(LspFileWatching.xmlGrammarFile(Path.of("note.xml")));
        assertFalse(LspFileWatching.xmlGrammarFile(Path.of("xsd")));
    }
}

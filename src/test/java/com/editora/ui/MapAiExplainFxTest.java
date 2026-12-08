package com.editora.ui;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

import javafx.scene.Scene;
import javafx.scene.control.MenuItem;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.stage.Stage;

import com.editora.ai.AiRequests;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static com.editora.i18n.Messages.tr;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Explain with AI on the Project Map (Map gaps round 3, item 7): a card's code and a folder, streamed into a card. */
@Tag("fx")
class MapAiExplainFxTest {

    @TempDir
    Path temp;

    @BeforeAll
    static void boot() throws Exception {
        FxTestSupport.bootToolkit();
    }

    /** An AI the test answers: what it was asked, and where its answer streams. */
    private static final class Fake implements ProjectMapView.MapAi {
        volatile boolean available;
        final List<String> asked = new CopyOnWriteArrayList<>();
        volatile @Nullable Consumer<String> stream;

        @Override
        public boolean available() {
            return available;
        }

        @Override
        public boolean explainCode(Path file, String language, String code, Consumer<String> soFar) {
            asked.add("code " + file.getFileName() + " " + language + " " + code.strip());
            stream = soFar;
            return true;
        }

        @Override
        public boolean explainFolder(
                Path folder, List<String> entries, @Nullable String readme, Consumer<String> soFar) {
            asked.add("folder " + folder.getFileName() + " " + entries + " " + (readme == null ? "-" : readme.strip()));
            stream = soFar;
            return true;
        }
    }

    @Test
    void aFoldersListingLeavesHiddenEntriesOutAndReadsItsReadme() throws Exception {
        Path folder = Files.createDirectories(temp.resolve("lib"));
        Files.createDirectories(folder.resolve("sub"));
        Files.writeString(folder.resolve("A.java"), "class A {}\n");
        Files.writeString(folder.resolve(".secret"), "x\n");
        Files.writeString(folder.resolve("README.md"), "# The library\n");
        ProjectMapView.FolderListing listing = ProjectMapView.folderListing(folder);
        assertEquals(List.of("A.java", "README.md", "sub/"), listing.entries());
        assertEquals("# The library\n", listing.readme());
        assertNull(ProjectMapView.folderListing(folder.resolve("sub")).readme());
        String user = AiRequests.explainFolderUser("lib", listing.entries(), listing.readme());
        assertTrue(user.contains("- sub/") && user.contains("# The library"), user);
        assertFalse(AiRequests.explainFolderUser("lib", List.of(), null).contains("README"));
    }

    @Test
    void aBinaryOrHugeReadmeIsNotSentAsText() throws Exception {
        // AI-8: any readme* file was read whole and sent as UTF-8, a README.pdf or readme.png included
        Path folder = Files.createDirectories(temp.resolve("docs"));
        Files.write(folder.resolve("README.pdf"), new byte[] {'%', 'P', 'D', 'F', 0, 1, 2});
        Files.write(folder.resolve("readme.png"), new byte[] {(byte) 0x89, 'P', 'N', 'G', 0});
        assertNull(ProjectMapView.folderListing(folder).readme(), "neither is a text README");

        Files.write(folder.resolve("README"), new byte[] {'a', 0, 'b'});
        assertNull(ProjectMapView.folderListing(folder).readme(), "a NUL byte says binary");

        Files.writeString(folder.resolve("README"), "x".repeat(ProjectMapView.EXPLAIN_MAX_README * 4));
        assertEquals(
                ProjectMapView.EXPLAIN_MAX_README,
                ProjectMapView.folderListing(folder).readme().length(),
                "only the head is read");

        assertTrue(ProjectMapView.readmeName("README.md"));
        assertTrue(ProjectMapView.readmeName("readme.rst"));
        assertTrue(ProjectMapView.readmeName("README"));
        assertFalse(ProjectMapView.readmeName("README.pdf"));
        assertFalse(ProjectMapView.readmeName("readme.png"));
        assertFalse(ProjectMapView.readmeName("readmeGenerator.java"));
    }

    @Test
    void aCardsCodeAndAFolderAreExplainedInTheDocumentationCard() throws Exception {
        Path project = Files.createDirectories(temp.resolve("project")).toRealPath();
        Path app = Files.writeString(
                Files.createDirectories(project.resolve("src")).resolve("App.java"), "class App {}\n");
        Fake ai = new Fake();
        Stage[] stage = new Stage[1];
        ProjectMapView view = FxTestSupport.callOnFx(() -> {
            ProjectMapView made = new ProjectMapView(path -> {}, path -> false, path -> false);
            made.setMapAi(ai);
            made.setLinkSource((root, request, answer) -> {}); // as the window's: the card has its code menu
            stage[0] = new Stage();
            stage[0].setScene(new Scene(new StackPane(made), 1300, 860));
            stage[0].show();
            made.setRoot(project);
            return made;
        });
        try {
            Region surface = FxTestSupport.callOnFx(() -> FxTestSupport.field(view, "surface"));
            waitFor(() -> (boolean)
                    FxTestSupport.call(surface, "contains", new Class<?>[] {Path.class}, project.resolve("src")));
            ProjectMapPreview card = FxTestSupport.callOnFx(() -> view.cards.openFileCard(app));
            waitFor(() -> card.editor().getLength() > 0);
            FxTestSupport.runOnFx(() -> {
                MenuItem row = row(card);
                assertTrue(row.isDisable(), "no AI: the row says why");
                ai.available = true;
                row = row(card);
                assertFalse(row.isDisable());
                row.fire();
                assertEquals(List.of("code App.java java class App {}"), ai.asked);
                assertNull(view.cards.docCard(), "the card opens with the first words");
                ai.stream.accept("It is ");
                ai.stream.accept("It is an empty class.");
                ProjectMapDocCard doc = view.cards.docCard();
                assertNotNull(doc);
                assertTrue(doc.explanation());
                assertEquals(tr("project.map.explain.title", card.title()), doc.title());
            });
            waitFor(() -> "It is an empty class.".equals(view.cards.docCard().markdown()));

            // A folder: its listing, then the same card.
            FxTestSupport.runOnFx(() -> view.explainFolder(project.resolve("src")));
            waitFor(() -> ai.asked.size() == 2);
            assertEquals("folder src [App.java] -", ai.asked.get(1));
            FxTestSupport.runOnFx(() -> ai.stream.accept("Sources."));
            waitFor(() -> "Sources.".equals(view.cards.docCard().markdown()));
            FxTestSupport.runOnFx(() -> assertEquals(
                    tr("project.map.explain.title", "src/"),
                    view.cards.docCard().title()));
        } finally {
            FxTestSupport.runOnFx(() -> {
                view.dispose();
                stage[0].close();
            });
        }
    }

    private static MenuItem row(ProjectMapPreview card) {
        @SuppressWarnings("unchecked")
        List<MenuItem> items = (List<MenuItem>) FxTestSupport.call(card, "linkMenuItems", new Class<?>[0]);
        return ProjectMapPreview.flatten(items).stream()
                .filter(item -> tr("project.map.explain.menu").equals(item.getText()))
                .findFirst()
                .orElseThrow();
    }

    private static void waitFor(BooleanSupplier condition) throws Exception {
        OnFx.until(condition::getAsBoolean, "the condition", Duration.ofSeconds(15));
    }
}

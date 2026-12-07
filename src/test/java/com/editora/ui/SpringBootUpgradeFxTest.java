package com.editora.ui;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

import com.editora.config.ConfigManager;
import com.editora.config.Settings;
import com.editora.editor.EditorBuffer;
import com.editora.lsp.FakeLanguageServer;
import com.editora.lsp.LspManager;
import com.editora.lsp.LspTestHooks;
import com.editora.lsp.SpringBootServer;
import com.editora.lsp.SpringBootUpgrade;
import com.editora.testkit.Await;
import com.google.gson.JsonParser;
import org.eclipse.lsp4j.Position;
import org.eclipse.lsp4j.Range;
import org.eclipse.lsp4j.ServerCapabilities;
import org.eclipse.lsp4j.TextDocumentEdit;
import org.eclipse.lsp4j.TextEdit;
import org.eclipse.lsp4j.VersionedTextDocumentIdentifier;
import org.eclipse.lsp4j.WorkspaceEdit;
import org.eclipse.lsp4j.jsonrpc.messages.Either;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The Spring Boot upgrade lens (Spring Boot plan): a Spring Boot project's pom gets the Spring Boot server beside its
 * own, which is asked for its offer; the offer is drawn on the pom's Spring Boot version; clicked, the server is asked
 * for the upgrade, and the edit it sends back is shown for review, applied only when accepted.
 */
@Tag("fx")
class SpringBootUpgradeFxTest {

    @BeforeAll
    static void bootToolkit() throws Exception {
        FxTestSupport.bootToolkit();
    }

    @TempDir
    Path root;

    private LspManager manager;
    private List<FakeLanguageServer> fakes;
    private LspCoordinator coordinator;
    private final FakeHost host = new FakeHost();
    private final FakeOps ops = new FakeOps();
    private final CompletableFuture<Object> commandDone = new CompletableFuture<>();

    /** A pom of a Spring Boot 3.5.3 project, its version on line 9 as in the project the real server was asked about. */
    static final String POM = """
            <?xml version="1.0" encoding="UTF-8"?>
            <project xmlns="http://maven.apache.org/POM/4.0.0">
              <modelVersion>4.0.0</modelVersion>



              <parent>
                <groupId>org.springframework.boot</groupId>
                <artifactId>spring-boot-starter-parent</artifactId>
                <version>3.5.3</version>
                <relativePath/>
              </parent>
            </project>
            """;

    private static final class FakeHost extends CoordinatorHostStub {
        final Settings settings = new Settings();
        final List<EditorBuffer> buffers = new ArrayList<>();
        final List<String> statuses = new ArrayList<>();

        @Nullable
        EditorBuffer active;

        @Override
        public Settings settings() {
            return settings;
        }

        @Override
        public void forEachBuffer(Consumer<EditorBuffer> action) {
            new ArrayList<>(buffers).forEach(action);
        }

        @Override
        public @Nullable EditorBuffer activeBuffer() {
            return active;
        }

        @Override
        public void setStatus(@Nullable String message) {
            statuses.add(String.valueOf(message));
        }
    }

    /** What a review was shown. */
    record Review(
            String who,
            Path file,
            String before,
            String after,
            String why,
            LspCoordinator.Link link,
            CompletableFuture<ProposalPane.Decision> decided) {}

    private final class FakeOps extends LspOpsStub {
        @Nullable
        ConfigManager config;

        @Override
        public @Nullable EditorBuffer bufferForPath(@Nullable Path path) {
            return host.buffers.stream()
                    .filter(b -> path != null && path.equals(b.getPath()))
                    .findFirst()
                    .orElse(null);
        }

        final CompletableFuture<Review> review = new CompletableFuture<>();

        @Override
        public @Nullable ConfigManager config() {
            return config;
        }

        @Override
        public void reviewEdit(
                String who,
                Path file,
                String before,
                String after,
                String why,
                LspCoordinator.Link link,
                CompletableFuture<ProposalPane.Decision> decided) {
            review.complete(new Review(who, file, before, after, why, link, decided));
        }
    }

    @BeforeEach
    void setUp() throws Exception {
        String hints = new String(
                LspTestHooks.class
                        .getResourceAsStream("spring-boot-upgrade-hints.json")
                        .readAllBytes(),
                java.nio.charset.StandardCharsets.UTF_8);
        manager = new LspManager((f, d) -> {}, (t, m) -> {});
        fakes = LspTestHooks.useFakeSessionsWithRawRequests(manager, new ServerCapabilities(), fake -> {
            fake.rawHandler =
                    raw -> "textDocument/inlayHint".equals(raw.method()) ? JsonParser.parseString(hints) : null;
            fake.executeCommandPending = commandDone; // as the real server: answered once its edit was
        });
        manager.configure(true, Map.of("xml", "lemminx", SpringBootServer.SERVER_ID, "java -jar spring.jar"));
        ops.config = new ConfigManager(root.resolve("config"));
        ops.config.getTrustStore().trust(root);
        FxTestSupport.runOnFx(() -> {
            coordinator = new LspCoordinator(host, manager, ops);
            coordinator.setServerAvailableForTest("xml", true);
            coordinator.setServerAvailableForTest("maven-pom", false);
            coordinator.setServerAvailableForTest(SpringBootServer.SERVER_ID, true);
        });
    }

    @AfterEach
    void tearDown() throws Exception {
        commandDone.complete(null);
        FxTestSupport.runOnFx(manager::close);
    }

    private static <T> T fx(java.util.concurrent.Callable<T> task) {
        try {
            return FxTestSupport.callOnFx(task);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    /** The project's pom, open and active, with the Spring Boot server beside lemminx and its offer drawn. */
    private EditorBuffer pomWithOffer() throws Exception {
        Path project = Files.createDirectories(root.resolve("greeting"));
        Path file = Files.writeString(project.resolve("pom.xml"), POM);
        return pomWithOffer(FxTestSupport.callOnFx(() -> {
            EditorBuffer b = new EditorBuffer();
            b.setPath(file);
            b.setContent(POM);
            host.buffers.add(b);
            host.active = b;
            return b;
        }));
    }

    /** {@code pom}, synced until the Spring Boot server is beside lemminx and its offer drawn. */
    private EditorBuffer pomWithOffer(EditorBuffer pom) throws Exception {
        Path file = pom.getPath();
        Await.until(
                () -> {
                    fx(() -> {
                        coordinator.syncBuffer(pom);
                        return null;
                    });
                    return fx(() -> manager.hasCompanion(file));
                },
                "the pom opened on the Spring Boot server too");
        Await.until(() -> !fx(() -> pom.codeLensesOn(9)).isEmpty(), "the offer drawn");
        return pom;
    }

    private FakeLanguageServer spring() {
        return fakes.stream().filter(f -> !f.rawRequests.isEmpty()).findFirst().orElseThrow();
    }

    /** The edit the real server sends: line 9 rewritten, for the version of the pom it has. */
    private WorkspaceEdit serverEdit(Path pom) {
        int version = spring().opened.get(0).getTextDocument().getVersion();
        TextDocumentEdit edit = new TextDocumentEdit(
                new VersionedTextDocumentIdentifier(LspTestHooks.uri(pom), version),
                List.of(Either.<TextEdit, org.eclipse.lsp4j.SnippetTextEdit>forLeft(new TextEdit(
                        new Range(new Position(9, 0), new Position(10, 0)), "    <version>3.5.16</version>\n"))));
        return new WorkspaceEdit(List.of(Either.forLeft(edit)));
    }

    @Test
    void theOfferIsDrawnOnThePomAndAnAcceptedUpgradeIsApplied() throws Exception {
        EditorBuffer pom = pomWithOffer();
        Path file = pom.getPath();
        assertEquals(
                List.of("Upgrade Spring Boot to 3.5.16…"),
                fx(() -> pom.codeLensesOn(9).stream()
                        .map(EditorBuffer.CodeLens::label)
                        .toList()));
        FakeLanguageServer spring = spring();
        assertEquals("xml", spring.opened.get(0).getTextDocument().getLanguageId(), "the server is sent a pom");
        assertEquals("textDocument/inlayHint", spring.rawRequests.get(0).method());

        FxTestSupport.runOnFx(() -> pom.activateCodeLens(9));
        Await.until(() -> !spring.executedCommands.isEmpty(), "the upgrade asked for");
        assertEquals(SpringBootUpgrade.COMMAND, spring.executedCommands.get(0).getCommand());
        assertEquals(
                List.of("file:/work/greeting/", "3.5.16", "false"),
                spring.executedCommands.get(0).getArguments().stream()
                        .map(a -> a instanceof com.google.gson.JsonPrimitive p ? p.getAsString() : String.valueOf(a))
                        .toList());

        CompletableFuture<Boolean> applied = LspTestHooks.companionAppliesEdit(manager, file, serverEdit(file));
        Review review = ops.review.get(10, TimeUnit.SECONDS);
        assertFalse(applied.isDone(), "nothing applied before the user answers");
        assertEquals("Spring Boot", review.who());
        assertEquals(file, review.file());
        assertEquals(POM, review.before());
        assertEquals(POM.replace("3.5.3", "3.5.16"), review.after());
        assertEquals("Upgrades Spring Boot from 3.5.3 to 3.5.16, its latest patch release.", review.why());
        assertEquals(
                "https://github.com/spring-projects/spring-boot/releases/tag/v3.5.16",
                review.link().url());

        review.decided().complete(ProposalPane.Decision.accept());
        assertTrue(applied.get(10, TimeUnit.SECONDS), "the server hears it was applied");
        assertEquals(POM.replace("3.5.3", "3.5.16"), fx(pom::text));
        assertTrue(fx(() -> pom.codeLensesOn(9)).isEmpty(), "done: the lens goes");
    }

    @Test
    void aRejectedUpgradeChangesNothingAndTheServerIsToldSo() throws Exception {
        EditorBuffer pom = pomWithOffer();
        Path file = pom.getPath();
        FxTestSupport.runOnFx(() -> pom.activateCodeLens(9));
        Await.until(() -> !spring().executedCommands.isEmpty(), "the upgrade asked for");

        CompletableFuture<Boolean> applied = LspTestHooks.companionAppliesEdit(manager, file, serverEdit(file));
        ops.review.get(10, TimeUnit.SECONDS).decided().complete(ProposalPane.Decision.reject(""));
        assertFalse(applied.get(10, TimeUnit.SECONDS));
        assertEquals(POM, fx(pom::text));
        assertFalse(fx(() -> pom.codeLensesOn(9)).isEmpty(), "still offered");
    }

    @Test
    void theEditIsCheckedAgainstTheTextTheSpringServerHadNotLemminxsVersion() throws Exception {
        // The pom open on lemminx, and changed there, before the Spring Boot server is installed: the two servers
        // then count the pom's versions differently, and the edit names the Spring Boot server's.
        FxTestSupport.runOnFx(() -> coordinator.setServerAvailableForTest(SpringBootServer.SERVER_ID, false));
        Path project = Files.createDirectories(root.resolve("greeting"));
        Path file = Files.writeString(project.resolve("pom.xml"), POM);
        EditorBuffer early = FxTestSupport.callOnFx(() -> {
            EditorBuffer b = new EditorBuffer();
            b.setPath(file);
            b.setContent(POM);
            host.buffers.add(b);
            host.active = b;
            coordinator.syncBuffer(b);
            return b;
        });
        Await.until(() -> fx(() -> manager.isManaged(file)), "the pom open on lemminx");
        FxTestSupport.runOnFx(() -> {
            manager.changeDocument(file, POM + "<!-- -->\n");
            manager.changeDocument(file, POM);
        });
        FxTestSupport.runOnFx(() -> coordinator.setServerAvailableForTest(SpringBootServer.SERVER_ID, true));
        EditorBuffer pom = pomWithOffer(early);
        assertTrue(
                fx(() -> manager.documentVersion(file))
                        > spring().opened.get(0).getTextDocument().getVersion(),
                "the versions differ");

        FxTestSupport.runOnFx(() -> pom.activateCodeLens(9));
        Await.until(() -> !spring().executedCommands.isEmpty(), "the upgrade asked for");
        CompletableFuture<Boolean> applied = LspTestHooks.companionAppliesEdit(manager, file, serverEdit(file));
        ops.review.get(10, TimeUnit.SECONDS).decided().complete(ProposalPane.Decision.accept());
        assertTrue(applied.get(10, TimeUnit.SECONDS));
        assertEquals(POM.replace("3.5.3", "3.5.16"), fx(pom::text));
    }

    @Test
    void aReviewChangedBeforeAcceptIsAppliedAsChanged() throws Exception {
        EditorBuffer pom = pomWithOffer();
        Path file = pom.getPath();
        FxTestSupport.runOnFx(() -> pom.activateCodeLens(9));
        Await.until(() -> !spring().executedCommands.isEmpty(), "the upgrade asked for");
        CompletableFuture<Boolean> applied = LspTestHooks.companionAppliesEdit(manager, file, serverEdit(file));
        String mine = POM.replace("3.5.3", "3.5.15");
        ops.review.get(10, TimeUnit.SECONDS).decided().complete(ProposalPane.Decision.acceptEdited(mine));
        assertTrue(applied.get(10, TimeUnit.SECONDS));
        assertEquals(mine, fx(pom::text));
    }

    /**
     * With no XML server installed the pom has no server of its own to be the Spring Boot server's companion of: the
     * Spring Boot server serves it alone, so the offer is still drawn, and an accepted upgrade still applied.
     */
    @Test
    void withNoXmlServerTheSpringBootServerServesThePomAloneAndStillOffersTheUpgrade() throws Exception {
        FxTestSupport.runOnFx(() -> coordinator.setServerAvailableForTest("xml", false));
        Path project = Files.createDirectories(root.resolve("greeting"));
        Path file = Files.writeString(project.resolve("pom.xml"), POM);
        EditorBuffer pom = FxTestSupport.callOnFx(() -> {
            EditorBuffer b = new EditorBuffer();
            b.setPath(file);
            b.setContent(POM);
            host.buffers.add(b);
            host.active = b;
            return b;
        });
        Await.until(
                () -> {
                    fx(() -> {
                        coordinator.syncBuffer(pom);
                        return null;
                    });
                    return fx(() -> manager.isManaged(file));
                },
                "the pom opened on the Spring Boot server");
        assertEquals(SpringBootServer.SERVER_ID, fx(() -> manager.managedServerId(file)));
        assertFalse(fx(() -> manager.hasCompanion(file)), "alone: no companion");
        Await.until(() -> !fx(() -> pom.codeLensesOn(9)).isEmpty(), "the offer drawn");
        assertEquals("xml", spring().opened.get(0).getTextDocument().getLanguageId(), "the server is sent a pom");

        FxTestSupport.runOnFx(() -> pom.activateCodeLens(9));
        Await.until(() -> !spring().executedCommands.isEmpty(), "the upgrade asked for");
        CompletableFuture<Boolean> applied = LspTestHooks.ownServerAppliesEdit(manager, file, serverEdit(file));
        ops.review.get(10, TimeUnit.SECONDS).decided().complete(ProposalPane.Decision.accept());
        assertTrue(applied.get(10, TimeUnit.SECONDS));
        assertEquals(POM.replace("3.5.3", "3.5.16"), fx(pom::text));
    }

    /** An XML server found later takes the pom back, and the Spring Boot server goes beside it as before. */
    @Test
    void anXmlServerFoundLaterTakesThePomBack() throws Exception {
        FxTestSupport.runOnFx(() -> coordinator.setServerAvailableForTest("xml", false));
        Path project = Files.createDirectories(root.resolve("greeting"));
        Path file = Files.writeString(project.resolve("pom.xml"), POM);
        EditorBuffer pom = FxTestSupport.callOnFx(() -> {
            EditorBuffer b = new EditorBuffer();
            b.setPath(file);
            b.setContent(POM);
            host.buffers.add(b);
            host.active = b;
            return b;
        });
        Await.until(
                () -> {
                    fx(() -> {
                        coordinator.syncBuffer(pom);
                        return null;
                    });
                    return SpringBootServer.SERVER_ID.equals(fx(() -> manager.managedServerId(file)));
                },
                "the pom opened on the Spring Boot server alone");

        FxTestSupport.runOnFx(() -> coordinator.setServerAvailableForTest("xml", true));
        pomWithOffer(pom);
        assertEquals("xml", fx(() -> manager.managedServerId(file)));
    }
}

package com.editora.ui;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;

import com.editora.editor.EditorBuffer;
import com.editora.lsp.WorkspaceEditMapper;
import com.editora.testkit.Await;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** {@link LspSpringBoot}'s own decisions: which folders are a Spring Boot project's, and which upgrade edit is taken. */
@Tag("fx")
class LspSpringBootFxTest {

    @BeforeAll
    static void boot() throws Exception {
        FxTestSupport.bootToolkit();
    }

    @TempDir
    Path work;

    private final List<EditorBuffer> buffers = new CopyOnWriteArrayList<>();
    private final List<EditorBuffer> settled = new CopyOnWriteArrayList<>();

    private LspSpringBoot springBoot() {
        CoordinatorHostStub host = new CoordinatorHostStub() {
            @Override
            public void forEachBuffer(Consumer<EditorBuffer> action) {
                buffers.forEach(action);
            }
        };
        LspSpringBoot.Host lsp = new LspSpringBoot.Host() {
            @Override
            public boolean serverUsable() {
                return true;
            }

            @Override
            public boolean folderTrusted(Path folder) {
                return true;
            }

            @Override
            public @Nullable Path javaRoot(EditorBuffer buffer) {
                return null;
            }

            @Override
            public @Nullable Path lspPath(EditorBuffer buffer) {
                return buffer.getPath();
            }

            @Override
            public void projectSettled(EditorBuffer buffer) {
                settled.add(buffer);
            }

            @Override
            public void redrawLenses(Path file) {}

            @Override
            public boolean startAllowed(Path root) {
                return true;
            }

            @Override
            public @Nullable String serverIdForBuffer(EditorBuffer buffer) {
                return null;
            }
        };
        return new LspSpringBoot(host, null, null, lsp, null, Runnable::run);
    }

    /**
     * Spring Boot review L3: whether a folder is in a Spring Boot project was found once for the whole run, so Spring
     * Boot added to the pom was not taken up until a restart.
     */
    @Test
    void savingTheBuildLooksAgainWhetherItsFoldersAreSpringBoot() throws Exception {
        Path root = work.resolve("app");
        Path resources = Files.createDirectories(root.resolve("src/main/resources"));
        Files.createDirectories(root.resolve(".git"));
        Path pom = root.resolve("pom.xml");
        Files.writeString(pom, "<project><artifactId>app</artifactId></project>");
        Path config = resources.resolve("application.properties");
        Files.writeString(config, "server.port=8080\n");
        EditorBuffer buffer = FxTestSupport.callOnFx(() -> {
            EditorBuffer b = new EditorBuffer();
            b.setPath(config);
            return b;
        });
        buffers.add(buffer);
        LspSpringBoot boot = springBoot();

        FxTestSupport.runOnFx(() -> boot.project(buffer, config));
        Await.until(() -> boot.knownProject(config) != null, "found"); // a concurrent map
        assertEquals(Boolean.FALSE, FxTestSupport.callOnFx(() -> boot.knownProject(config)), "no Spring Boot yet");

        Files.writeString(
                pom,
                "<project><parent><groupId>org.springframework.boot</groupId>"
                        + "<artifactId>spring-boot-starter-parent</artifactId></parent></project>");
        settled.clear();
        FxTestSupport.runOnFx(() -> boot.buildSaved(pom));
        assertTrue(settled.contains(buffer), "the open file syncs again");
        FxTestSupport.runOnFx(() -> boot.project(buffer, config));
        Await.until(() -> Boolean.TRUE.equals(boot.knownProject(config)), "Spring Boot taken up without a restart");
    }

    /** Spring Boot review L1: the upgrade review showed and applied an edit of any one file as the pom's. */
    @Test
    void onlyAnEditOfThePomIsTakenAsTheUpgrade() {
        Path pom = work.resolve("app/pom.xml");
        WorkspaceEditMapper.FileEdit ofPom = new WorkspaceEditMapper.FileEdit(pom, List.of());
        WorkspaceEditMapper.FileEdit ofOther =
                new WorkspaceEditMapper.FileEdit(work.resolve("app/src/Main.java"), List.of());
        assertNotNull(LspSpringBoot.pomEdit(new WorkspaceEditMapper.Mapped(List.of(ofPom), List.of()), pom));
        assertNotNull(LspSpringBoot.pomEdit(
                new WorkspaceEditMapper.Mapped(
                        List.of(new WorkspaceEditMapper.FileEdit(work.resolve("app/./pom.xml"), List.of())), List.of()),
                pom));
        assertNull(LspSpringBoot.pomEdit(new WorkspaceEditMapper.Mapped(List.of(ofOther), List.of()), pom));
        assertNull(LspSpringBoot.pomEdit(new WorkspaceEditMapper.Mapped(List.of(ofPom, ofOther), List.of()), pom));
    }
}

package com.editora.ui;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;

import com.editora.collab.Invite;
import com.editora.collab.net.HostSession;
import com.editora.command.CommandRegistry;
import com.editora.completion.CompletionResult;
import com.editora.config.ConfigManager;
import com.editora.editor.EditorBuffer;
import com.editora.lsp.FakeLanguageServer;
import com.editora.lsp.LspManager;
import com.editora.lsp.LspTestHooks;
import com.editora.text.LspDiagnostic;
import org.eclipse.lsp4j.CompletionItem;
import org.eclipse.lsp4j.CompletionList;
import org.eclipse.lsp4j.Diagnostic;
import org.eclipse.lsp4j.DiagnosticSeverity;
import org.eclipse.lsp4j.Hover;
import org.eclipse.lsp4j.Location;
import org.eclipse.lsp4j.MarkupContent;
import org.eclipse.lsp4j.Position;
import org.eclipse.lsp4j.PublishDiagnosticsParams;
import org.eclipse.lsp4j.Range;
import org.eclipse.lsp4j.TextEdit;
import org.eclipse.lsp4j.jsonrpc.messages.Either;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A guest's language features come from the host's language server (phase 3c), over real TLS on the loopback
 * interface, host and guest in one window, the host's server a scripted fake: hover, completion, problems,
 * go-to-definition into another shared file and into a library's source, and nothing that would change a file.
 */
@Tag("fx")
class CollabLanguageFxTest {

    static final String MAIN = "class Main {\n    void run() { helper(); }\n}\n";
    static final String HELPER = "class Helper {\n\n    static void helper() {}\n}\n";

    @TempDir
    Path dir;

    private Path root;
    private FxWindowFixture fx;
    private List<FakeLanguageServer> fakes;
    private LspManager lsp;

    @BeforeEach
    void setUp() throws Exception {
        FxTestSupport.bootToolkit();
        root = Files.createDirectories(dir.resolve("proj"));
        Files.createDirectories(root.resolve("src"));
        Files.writeString(root.resolve("src/Main.java"), MAIN);
        Files.writeString(root.resolve("src/Helper.java"), HELPER);
        Files.writeString(root.resolve(".gitignore"), "node_modules/\n");
        Path cfg = Files.createDirectories(dir.resolve("config"));
        String anExecutable = ProcessHandle.current().info().command().orElseThrow();
        List<List<FakeLanguageServer>> made = new ArrayList<>();
        fx = FxWindowFixture.create(cfg, false, false, false, List.of(), controller -> {
            LspManager manager = FxTestSupport.field(controller, "lspManager");
            made.add(LspTestHooks.useFakeSessionsWithRawRequests(manager, LspTestHooks.caps()));
            ConfigManager c = FxTestSupport.field(controller, "config");
            c.getSettings().setLspSupport(true);
            c.getSettings().setJavaLspEnabled(true);
            c.getSettings().setJavaLspCommand(anExecutable);
            LspCoordinator coordinator = FxTestSupport.field(controller, "lspCoordinator");
            coordinator.applySupport();
        });
        fakes = made.getFirst();
        lsp = fx.controller.lspManager;
        fx.shared.getTrustStore().trust(root);
        System.setProperty("editora.collab.bind", "127.0.0.1");
        CollabCoordinator.admitForTest = r -> CompletableFuture.completedFuture(HostSession.Answer.EDITOR);
        FxTestSupport.runOnFx(
                () -> FxTestSupport.call(fx.controller, "setProjectRoot", new Class<?>[] {Path.class}, root));
    }

    @AfterEach
    void tearDown() throws Exception {
        CollabCoordinator.admitForTest = null;
        System.clearProperty("editora.collab.bind");
        if (fx != null) {
            FxTestSupport.runOnFx(() -> fx.controller.collab.closeAll());
            fx.dispose();
        }
    }

    /** Shares the project, joins it as Ana and opens src/Main.java: Ana's copy, once its features are on. */
    private EditorBuffer guestMain(CollabJoined[] joined) throws Exception {
        CommandRegistry registry = FxTestSupport.field(fx.controller, "registry");
        FxTestSupport.runOnFx(() -> registry.run("collab.shareProject"));
        CollabHosting h = FxTestSupport.callOnFx(() -> fx.controller.collab.projectHosting());
        assertNotNull(h, "sharing the project");
        Invite invite = FxTestSupport.callOnFx(() -> h.session().invite("127.0.0.1"));
        CollabNetworkFxTest.Ed25519Key key = new CollabNetworkFxTest.Ed25519Key();
        FxTestSupport.runOnFx(() -> fx.controller.collab.joinWith(invite, "Ana", key));
        OnFx.until(() -> !fx.controller.collab.joins().isEmpty(), "joined");
        CollabJoined j =
                FxTestSupport.callOnFx(() -> fx.controller.collab.joins().getFirst());
        joined[0] = j;
        FxTestSupport.runOnFx(() -> j.open("src/Main.java", true));
        OnFx.until(() -> lsp.isManaged(root.resolve("src/Main.java")), "the host's server has the file");
        OnFx.until(
                () -> j.copyOf("src/Main.java") != null
                        && j.copyOf("src/Main.java").isLspActive(),
                "the guest's copy has the host's language features");
        return FxTestSupport.callOnFx(() -> j.copyOf("src/Main.java"));
    }

    private FakeLanguageServer server() {
        return fakes.getLast();
    }

    private static Range range(int l1, int c1, int l2, int c2) {
        return new Range(new Position(l1, c1), new Position(l2, c2));
    }

    @Test
    void hoverCompletionAndProblemsComeFromTheHostsServer() throws Exception {
        CollabJoined[] j = new CollabJoined[1];
        guestMain(j);
        Path guest = FxTestSupport.callOnFx(() -> j[0].lspPathOf("src/Main.java"));
        Path host = root.resolve("src/Main.java");
        FakeLanguageServer s = server();

        s.hoverFuture = CompletableFuture.completedFuture(new Hover(new MarkupContent("markdown", "**helper**")));
        List<String> hovers = new ArrayList<>();
        FxTestSupport.runOnFx(() -> lsp.hover(guest, 1, 19, hovers::add));
        OnFx.until(() -> !hovers.isEmpty(), "the hover answer");
        assertTrue(hovers.getFirst().contains("helper"), hovers.getFirst());
        HoverCheck.at(s, lsp.serverUri(host), 1, 19);

        CompletionItem item = new CompletionItem("helper");
        item.setTextEdit(Either.forLeft(new TextEdit(range(1, 17, 1, 19), "helper()")));
        s.completionFuture =
                CompletableFuture.completedFuture(Either.forRight(new CompletionList(false, List.of(item))));
        List<CompletionResult> results = new ArrayList<>();
        FxTestSupport.runOnFx(() -> lsp.completion(guest, 1, 19, 1, null, i -> null, results::add));
        OnFx.until(() -> !results.isEmpty(), "the completion answer");
        assertEquals("helper", results.getFirst().items().getFirst().label());
        assertNotNull(results.getFirst().items().getFirst().replaceRange(), "its range, carried to the guest");

        // The host's server finds a problem: the guest's tab has it, where it is in the guest's text.
        Diagnostic d = new Diagnostic(range(1, 17, 1, 23), "helper is not defined");
        d.setSeverity(DiagnosticSeverity.Error);
        FxTestSupport.runOnFx(() -> LspTestHooks.publishDiagnostics(
                lsp, host, new PublishDiagnosticsParams(lsp.serverUri(host), List.of(d))));
        OnFx.until(() -> !lsp.diagnosticsOf(guest).isEmpty(), "the problem reaches the guest");
        LspDiagnostic seen =
                FxTestSupport.callOnFx(() -> lsp.diagnosticsOf(guest).getFirst());
        assertEquals("helper is not defined", seen.message());
        assertEquals(1, seen.startLine());
        assertEquals(17, seen.startCol());

        // What would change a file is not offered to a guest.
        assertFalse(FxTestSupport.callOnFx(() -> lsp.supportsRename(guest)));
        assertFalse(FxTestSupport.callOnFx(() -> lsp.supportsCodeActions(guest)));
        assertFalse(FxTestSupport.callOnFx(() -> lsp.supportsFormatting(guest)));
    }

    /** What the fake server was asked for its last hover. */
    static final class HoverCheck {
        static void at(FakeLanguageServer s, String uri, int line, int ch) {
            var p = s.hovers.getLast();
            assertEquals(uri, p.getTextDocument().getUri());
            assertEquals(new Position(line, ch), p.getPosition());
        }
    }

    @Test
    void goToDefinitionOpensAnotherSharedFileOrALibrarysSourceButNeverASecret() throws Exception {
        CollabJoined[] j = new CollabJoined[1];
        guestMain(j);
        Path guest = FxTestSupport.callOnFx(() -> j[0].lspPathOf("src/Main.java"));
        FakeLanguageServer s = server();
        Path lib = Files.createDirectories(root.resolve("node_modules/lib"));
        Path typings = Files.writeString(lib.resolve("index.d.ts"), "export declare function helper(): void;\n");
        Path ssh = Files.createDirectories(dir.resolve("home/.ssh"));
        Path key = Files.writeString(ssh.resolve("id_ed25519"), "secret\n");

        Files.writeString(ssh.resolve("notes.js"), "// secret\n");
        // A linked folder in node_modules leading into ~/.ssh: its path looks like a library's source.
        Path linked = root.resolve("node_modules/evil");
        boolean links = true;
        try {
            Files.createSymbolicLink(linked, ssh);
        } catch (UnsupportedOperationException | java.io.IOException noLinks) {
            links = false;
        }
        s.definitionResponse = List.of(
                new Location(lsp.serverUri(root.resolve("src/Helper.java")), range(2, 16, 2, 22)),
                new Location(lsp.serverUri(typings), range(0, 24, 0, 30)),
                new Location(lsp.serverUri(key), range(0, 0, 0, 1)),
                new Location(lsp.serverUri(linked.resolve("notes.js")), range(0, 0, 0, 1)));
        List<List<LspManager.Target>> answers = new ArrayList<>();
        FxTestSupport.runOnFx(() -> lsp.definition(guest, 1, 19, answers::add));
        OnFx.until(() -> !answers.isEmpty(), "the definition answer");
        List<LspManager.Target> targets = answers.getFirst();
        assertEquals(3, targets.size(), "the key under .ssh is left out: " + targets);

        LspManager.Target helper = targets.getFirst();
        assertEquals(FxTestSupport.callOnFx(() -> j[0].lspPathOf("src/Helper.java")), helper.file());
        assertEquals(2, helper.line());
        FxTestSupport.runOnFx(() -> fx.controller.openAndGoto(helper.file(), helper.line(), helper.character()));
        OnFx.until(() -> j[0].copyOf("src/Helper.java") != null, "the shared file opens for the guest");
        EditorBuffer opened = FxTestSupport.callOnFx(() -> j[0].copyOf("src/Helper.java"));
        OnFx.until(() -> opened.getArea().getCurrentParagraph() == 2, "at the definition");
        assertNull(FxTestSupport.callOnFx(opened::getPath), "a copy: the guest has no file of it");

        LspManager.Target library = targets.get(1);
        assertNull(library.file());
        assertTrue(library.classFileUri().startsWith(CollabLanguage.LIBRARY_SCHEME), library.classFileUri());
        List<String> texts = new ArrayList<>();
        FxTestSupport.runOnFx(() -> lsp.classFileContents(guest, library.classFileUri(), texts::add));
        OnFx.until(() -> !texts.isEmpty(), "the library's text");
        assertEquals(Files.readString(typings), texts.getFirst());

        if (links) {
            List<String> throughLink = new ArrayList<>();
            String uri = targets.get(2).classFileUri();
            FxTestSupport.runOnFx(() -> lsp.classFileContents(guest, uri, t -> throughLink.add(String.valueOf(t))));
            OnFx.until(() -> !throughLink.isEmpty(), "an answer about the file through the link");
            assertEquals("null", throughLink.getFirst(), "followed, it is in ~/.ssh: not sent");
        }

        List<String> refused = new ArrayList<>();
        FxTestSupport.runOnFx(() -> lsp.classFileContents(
                guest, CollabLanguage.LIBRARY_SCHEME + "99/x", t -> refused.add(String.valueOf(t))));
        OnFx.until(() -> !refused.isEmpty(), "an answer to a library never handed out");
        assertEquals("null", refused.getFirst());
    }
}

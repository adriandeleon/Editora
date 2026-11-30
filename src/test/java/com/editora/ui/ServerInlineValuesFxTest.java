package com.editora.ui;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import com.editora.config.ConfigManager;
import com.editora.dap.DapClient;
import com.editora.dap.DapManager;
import com.editora.dap.FakeDebugAdapter;
import com.editora.editor.EditorBuffer;
import com.editora.editor.debug.InlineValuesOverlay.Piece;
import com.editora.lsp.FakeLanguageServer;
import com.editora.lsp.LspManager;
import com.editora.lsp.LspTestHooks;
import org.eclipse.lsp4j.InlineValue;
import org.eclipse.lsp4j.InlineValueEvaluatableExpression;
import org.eclipse.lsp4j.InlineValueParams;
import org.eclipse.lsp4j.InlineValueText;
import org.eclipse.lsp4j.InlineValueVariableLookup;
import org.eclipse.lsp4j.Position;
import org.eclipse.lsp4j.Range;
import org.eclipse.lsp4j.ServerCapabilities;
import org.eclipse.lsp4j.debug.EvaluateArguments;
import org.eclipse.lsp4j.jsonrpc.ResponseErrorException;
import org.eclipse.lsp4j.jsonrpc.messages.ResponseError;
import org.eclipse.lsp4j.jsonrpc.messages.ResponseErrorCode;
import org.fxmisc.richtext.CodeArea;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * LSP {@code textDocument/inlineValue} as the debugger's inline values, in a real window: the file's language server
 * (a fake jdtls that offers {@code inlineValueProvider}) is asked when the program stops, its three kinds of answer are
 * resolved against {@link FakeDebugAdapter} and painted in place of the guess; a null answer, an error or a server
 * without the provider leaves the guess; an answer for a stop that is over is dropped; an edit and a
 * {@code workspace/inlineValue/refresh} ask again.
 */
@Tag("fx")
class ServerInlineValuesFxTest {

    // 0: class, 1: main, 2: count, 3: Name, 4: total, 5: println (the stop, 1-based line 6)
    private static final String SOURCE = "public class App {\n"
            + "  public static void main(String[] args) {\n"
            + "    int count = 2;\n"
            + "    String Name = \"x\";\n"
            + "    int total = count * 2;\n"
            + "    System.out.println(total);\n"
            + "  }\n"
            + "}\n";

    private FxWindowFixture fx;
    private Path file;
    private LspManager lspManager;
    private List<FakeLanguageServer> fakes;
    private DapManager dap;
    private FakeDebugAdapter adapter;
    private EditorBuffer buffer;
    private FakeDebugAdapter.Session session;

    /** A window with a fake jdtls ({@code provider}: offering inline values) and a session stopped in main. */
    private void start(boolean provider, java.util.function.Consumer<FakeLanguageServer> server) throws Exception {
        FxTestSupport.bootToolkit();
        Path dir = Files.createTempDirectory("editora-inline-values-test");
        Path cfg = Files.createDirectories(dir.resolve("config"));
        file = dir.resolve("proj/src/main/java/App.java");
        Files.createDirectories(file.getParent());
        Files.writeString(file, SOURCE);
        String anExecutable = ProcessHandle.current().info().command().orElseThrow();
        ServerCapabilities caps = LspTestHooks.caps();
        if (provider) {
            caps.setInlineValueProvider(true);
        }
        @SuppressWarnings("unchecked")
        List<FakeLanguageServer>[] made = new List[1];
        fx = FxWindowFixture.create(cfg, false, false, false, List.of(), controller -> {
            LspManager manager = FxTestSupport.field(controller, "lspManager");
            made[0] = LspTestHooks.useFakeSessionsWithRawRequests(manager, caps);
            ConfigManager c = FxTestSupport.field(controller, "config");
            c.getSettings().setLspSupport(true);
            c.getSettings().setJavaLspEnabled(true);
            c.getSettings().setJavaLspCommand(anExecutable);
            c.getSettings().setDebugSupport(true);
            LspCoordinator coordinator = FxTestSupport.field(controller, "lspCoordinator");
            coordinator.applySupport();
        });
        fakes = made[0];
        lspManager = FxTestSupport.field(fx.controller, "lspManager");
        dap = FxTestSupport.field(fx.controller, "dapManager");
        adapter = new FakeDebugAdapter(false);
        buffer = open(file);
        await("jdtls to manage the file", () -> FxTestSupport.callOnFx(() -> lspManager.isManaged(file)));
        for (FakeLanguageServer fake : fakes) {
            fake.rawHandler = raw -> null;
            server.accept(fake);
        }
        session = connect();
        session.variables.put(
                FakeDebugAdapter.Session.LOCALS,
                List.of(
                        FakeDebugAdapter.Session.variable("args", "String[0]", 0),
                        FakeDebugAdapter.Session.variable("count", "2", 0),
                        FakeDebugAdapter.Session.variable("Name", "\"x\"", 0),
                        FakeDebugAdapter.Session.variable("total", "4", 0)));
        session.framePath = file.toString();
        session.frameLine = 6;
    }

    @AfterEach
    void tearDown() throws Exception {
        if (dap != null) {
            FxTestSupport.runOnFx(dap::stop);
        }
        if (fx != null) {
            fx.dispose();
        }
        if (adapter != null) {
            adapter.close();
        }
    }

    // --- harness --------------------------------------------------------------------------------------

    private interface ThrowingCheck {
        boolean holds() throws Exception;
    }

    private static void await(String what, ThrowingCheck condition) throws Exception {
        EventuallyFx.until(what + " never happened", Duration.ofSeconds(20), condition::holds);
    }

    private static void set(Object target, String name, Object value) {
        try {
            var f = target.getClass().getDeclaredField(name);
            f.setAccessible(true);
            f.set(target, value);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }

    private EditorBuffer open(Path path) throws Exception {
        FxTestSupport.runOnFx(() -> FxTestSupport.call(
                FxTestSupport.field(fx.controller, "fileWorkflows"), "openPath", new Class[] {Path.class}, path));
        EditorBuffer[] found = new EditorBuffer[1];
        await("the file to open", () -> {
            found[0] = FxTestSupport.callOnFx(fx.controller::activeBuffer);
            return found[0] != null
                    && path.equals(found[0].getPath())
                    && !FxTestSupport.callOnFx(found[0]::getContent).isEmpty();
        });
        return found[0];
    }

    private FakeDebugAdapter.Session connect() throws Exception {
        long epoch = (Long) FxTestSupport.callOnFx(() -> FxTestSupport.call(dap, "beginSession", new Class<?>[] {}));
        DapClient client = new DapClient(
                (DapClient.Host) FxTestSupport.call(dap, "sessionHost", new Class<?>[] {long.class}, epoch));
        client.connect(adapter.port(), "java").get(10, TimeUnit.SECONDS);
        assertTrue((Boolean)
                FxTestSupport.call(dap, "publishClient", new Class<?>[] {long.class, DapClient.class}, epoch, client));
        FxTestSupport.runOnFx(() -> {
            set(dap, "debugFile", file);
            FxTestSupport.call(dap, "setState", new Class<?>[] {DapManager.State.class}, DapManager.State.RUNNING);
        });
        return adapter.awaitSession();
    }

    private void stop() throws Exception {
        session.stop(7, "breakpoint");
        await("the stop", () -> FxTestSupport.callOnFx(dap::state) == DapManager.State.SUSPENDED);
    }

    private Object overlay() throws Exception {
        return FxTestSupport.callOnFx(() -> FxTestSupport.field(buffer, "inlineValues"));
    }

    /** The server's values painted, by line; null when the guess is. */
    @SuppressWarnings("unchecked")
    private Map<Integer, List<Piece>> served() throws Exception {
        Object overlay = overlay();
        return overlay == null
                ? null
                : FxTestSupport.callOnFx(
                        () -> (Map<Integer, List<Piece>>) FxTestSupport.call(overlay, "serverValues", new Class<?>[0]));
    }

    /** The guessed values (name → value) the overlay holds; null when none. */
    private Map<String, String> guessed() throws Exception {
        Object overlay = overlay();
        return overlay == null ? null : FxTestSupport.callOnFx(() -> FxTestSupport.field(overlay, "values"));
    }

    private List<InlineValueParams> asked() {
        return fakes.stream().flatMap(f -> f.inlineValues.stream()).toList();
    }

    private static Range range(int line, int from, int to) {
        return new Range(new Position(line, from), new Position(line, to));
    }

    private static List<InlineValue> answer() {
        return List.of(
                new InlineValue(new InlineValueVariableLookup(range(2, 8, 13), true)), // "count", by its place
                new InlineValue(new InlineValueVariableLookup(range(3, 11, 15), false, "name")), // Name, any case
                new InlineValue(new InlineValueText(range(4, 8, 13), "total = 4 (server)")),
                new InlineValue(new InlineValueEvaluatableExpression(range(4, 16, 25))), // "count * 2"
                new InlineValue(new InlineValueEvaluatableExpression(range(5, 4, 30), "launch()"))); // a call
    }

    // --- the server's answer --------------------------------------------------------------------------

    @Test
    void theServersValuesReplaceTheGuess() throws Exception {
        start(true, fake -> fake.inlineValueResponse = answer());
        stop();
        await("the server's values", () -> served() != null);

        assertEquals(
                Map.of(
                        2, List.of(new Piece("count", "2")),
                        3, List.of(new Piece("Name", "\"x\"")),
                        4, List.of(new Piece(null, "total = 4 (server)"), new Piece("count * 2", "val(count * 2)"))),
                served());
        InlineValueParams params = asked().get(0);
        assertEquals(1, params.getContext().getFrameId(), "the stopped frame");
        assertEquals(5, params.getContext().getStoppedLocation().getStart().getLine());
        assertTrue(params.getRange().getStart().getLine() <= 5
                && params.getRange().getEnd().getLine() >= 5);
        assertTrue(params.getTextDocument().getUri().endsWith("App.java"));
        List<EvaluateArguments> evaluated = List.copyOf(session.evaluateRequests);
        assertTrue(
                evaluated.stream()
                        .anyMatch(e -> e.getExpression().equals("count * 2") && "hover".equals(e.getContext())),
                "a side-effect-free expression is evaluated as a hover is: " + evaluated);
        assertFalse(
                evaluated.stream().anyMatch(e -> e.getExpression().contains("launch")),
                "a call is never evaluated for an inline value");
    }

    @Test
    void aNullAnswerLeavesTheGuess() throws Exception {
        start(true, fake -> fake.inlineValueResponse = null);
        stop();
        await("the guess", () -> guessed() != null && "2".equals(guessed().get("count")));
        await("the server to be asked", () -> asked().size() == 1);
        FxTestSupport.drainFx();
        assertNull(served());
    }

    @Test
    void anErrorLeavesTheGuess() throws Exception {
        start(
                true,
                fake -> fake.inlineValueHandler = p -> CompletableFuture.failedFuture(
                        new ResponseErrorException(new ResponseError(ResponseErrorCode.InternalError, "no", null))));
        stop();
        await("the guess", () -> guessed() != null && "2".equals(guessed().get("count")));
        assertEquals(1, asked().size());
        assertNull(served());
    }

    @Test
    void aServerWithoutTheProviderIsNotAsked() throws Exception {
        start(false, fake -> fake.inlineValueResponse = answer());
        stop();
        await("the guess", () -> guessed() != null && "2".equals(guessed().get("count")));
        assertTrue(asked().isEmpty(), "inlineValue is sent only to a server that offers it");
        assertNull(served());
    }

    @Test
    void aSlowServerGetsTheGuessFirstThenReplacesIt() throws Exception {
        CompletableFuture<List<InlineValue>> late = new CompletableFuture<>();
        start(true, fake -> fake.inlineValueHandler = p -> late);
        stop();
        await(
                "the guess after the wait",
                () -> guessed() != null && "2".equals(guessed().get("count")));
        assertNull(served());
        late.complete(answer());
        await("the server's values", () -> served() != null);
    }

    // --- stale answers ---------------------------------------------------------------------------------

    @Test
    void anAnswerForAStopThatIsOverIsDropped() throws Exception {
        CompletableFuture<List<InlineValue>> late = new CompletableFuture<>();
        start(true, fake -> fake.inlineValueHandler = p -> late);
        stop();
        await("the server to be asked", () -> asked().size() == 1);
        session.continued(7, true);
        await("the program to run", () -> FxTestSupport.callOnFx(dap::state) == DapManager.State.RUNNING);
        assertTrue(late.isCancelled(), "the request is cancelled when the program runs on");
        FxTestSupport.drainFx();
        assertNull(served());
    }

    @Test
    void anEditDropsTheServersValuesAndAsksAgain() throws Exception {
        start(true, fake -> fake.inlineValueResponse = answer());
        stop();
        await("the server's values", () -> served() != null);
        FxTestSupport.runOnFx(() -> {
            CodeArea area = buffer.getArea();
            area.insertText(0, area.getParagraph(0).length(), " // edited");
        });
        assertNull(served(), "their lines were for the text before the edit");
        await("the server to be asked again", () -> asked().size() == 2);
        await("the server's values again", () -> served() != null);
    }

    @Test
    void aRefreshAsksAgain() throws Exception {
        start(true, fake -> fake.inlineValueResponse = answer());
        stop();
        await("the server's values", () -> served() != null);
        for (FakeLanguageServer fake : fakes) {
            fake.inlineValueResponse = List.of(new InlineValue(new InlineValueText(range(2, 0, 1), "refreshed")));
        }
        LspTestHooks.refresh(lspManager, file, "inlineValues");
        await(
                "the refreshed values",
                () -> Map.of(2, List.of(new Piece(null, "refreshed"))).equals(served()));
        assertEquals(2, asked().size());
    }
}

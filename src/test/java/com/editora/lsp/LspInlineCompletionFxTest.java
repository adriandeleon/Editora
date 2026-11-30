package com.editora.lsp;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import javafx.application.Platform;

import com.editora.completion.InlineSuggestion;
import com.editora.testkit.Await;
import com.google.gson.JsonParser;
import org.eclipse.lsp4j.Command;
import org.eclipse.lsp4j.ExecuteCommandOptions;
import org.eclipse.lsp4j.InlineCompletionItem;
import org.eclipse.lsp4j.InlineCompletionList;
import org.eclipse.lsp4j.InlineCompletionTriggerKind;
import org.eclipse.lsp4j.Position;
import org.eclipse.lsp4j.Range;
import org.eclipse.lsp4j.Registration;
import org.eclipse.lsp4j.RegistrationParams;
import org.eclipse.lsp4j.ServerCapabilities;
import org.eclipse.lsp4j.StringValue;
import org.eclipse.lsp4j.jsonrpc.messages.Either;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.testfx.api.FxToolkit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@code textDocument/inlineCompletion} through {@link LspManager} to a fake server at the other end of a pair of pipes,
 * as a real one is: what the request carries, both answer shapes, cancellation reaching the server, and an accepted
 * item's command going back to it.
 */
@Tag("fx")
class LspInlineCompletionFxTest {

    @BeforeAll
    static void bootToolkit() throws Exception {
        FxToolkit.registerPrimaryStage();
    }

    @TempDir
    Path root;

    private LspManager manager;
    private List<FakeLanguageServer> fakes;
    private Path file;

    private FakeLanguageServer open(ServerCapabilities caps) throws Exception {
        manager = new LspManager((f, d) -> {}, (t, m) -> {});
        fakes = LspTestHooks.useWiredFakeSessions(manager, caps);
        manager.configure(true, Map.of("java", "jdtls"));
        file = root.resolve("A.java");
        Files.writeString(file, "class A {\n    void go() {\n        prin\n    }\n}\n");
        manager.openDocument(file, root, "java", Files.readString(file));
        Await.until(() -> !fakes.isEmpty() && manager.isReady(file), "a ready session");
        return fakes.get(0);
    }

    @AfterEach
    void tearDown() {
        if (manager != null) {
            manager.shutdownAll();
        }
    }

    private static ServerCapabilities offering() {
        var caps = new ServerCapabilities();
        caps.setInlineCompletionProvider(true);
        caps.setExecuteCommandProvider(new ExecuteCommandOptions(List.of("copilot.accepted")));
        return caps;
    }

    private List<InlineSuggestion> ask(boolean invoked, InlineSuggestion.Selected selected, List<String> editorCommands)
            throws Exception {
        var result = new AtomicReference<List<InlineSuggestion>>();
        var latch = new CountDownLatch(1);
        Platform.runLater(() -> manager.inlineCompletion(file, 2, 12, invoked, selected, editorCommands::add, items -> {
            result.set(items);
            latch.countDown();
        }));
        assertTrue(latch.await(10, TimeUnit.SECONDS), "no answer");
        return result.get();
    }

    @Test
    void theRequestCarriesThePositionTheTriggerKindAndTheSelectedRow() throws Exception {
        FakeLanguageServer fake = open(offering());
        assertTrue(manager.supportsInlineCompletion(file));
        var item = new InlineCompletionItem(Either.forLeft("println();"));
        item.setRange(new Range(new Position(2, 8), new Position(2, 12)));
        fake.inlineCompletionResponse = Either.forLeft(List.of(item));

        var selected = new InlineSuggestion.Selected(new InlineSuggestion.Range(2, 8, 2, 12), "println");
        List<InlineSuggestion> automatic = ask(false, selected, List.of());
        List<InlineSuggestion> invoked = ask(true, null, List.of());

        var first = fake.inlineCompletions.get(0);
        assertEquals(LspTestHooks.uri(file), first.getTextDocument().getUri());
        assertEquals(new Position(2, 12), first.getPosition());
        assertEquals(InlineCompletionTriggerKind.Automatic, first.getContext().getTriggerKind());
        assertEquals("println", first.getContext().getSelectedCompletionInfo().getText());
        assertEquals(
                new Range(new Position(2, 8), new Position(2, 12)),
                first.getContext().getSelectedCompletionInfo().getRange());
        var second = fake.inlineCompletions.get(1);
        assertEquals(InlineCompletionTriggerKind.Invoked, second.getContext().getTriggerKind());
        assertNull(second.getContext().getSelectedCompletionInfo(), "no list open: none sent");

        assertEquals(1, automatic.size());
        assertEquals("println();", automatic.get(0).insertText());
        assertEquals(new InlineSuggestion.Range(2, 8, 2, 12), automatic.get(0).range());
        assertEquals(automatic, invoked);
    }

    @Test
    void aListAnswerAndASnippetComeOverTheWire() throws Exception {
        FakeLanguageServer fake = open(offering());
        var snippet = new InlineCompletionItem();
        snippet.setInsertText(new StringValue("snippet", "println(${1:x});"));
        fake.inlineCompletionResponse = Either.forRight(new InlineCompletionList(List.of(snippet)));
        List<InlineSuggestion> got = ask(false, null, List.of());
        assertEquals(1, got.size());
        assertTrue(got.get(0).snippet());
        assertEquals("println(${1:x});", got.get(0).insertText());
    }

    @Test
    void anAcceptedItemsCommandGoesToTheServerOrTheEditor() throws Exception {
        FakeLanguageServer fake = open(offering());
        var toServer = new InlineCompletionItem(Either.forLeft("a"));
        toServer.setCommand(new Command("accepted", "copilot.accepted", List.of("id-1")));
        var toEditor = new InlineCompletionItem(Either.forLeft("b("));
        toEditor.setCommand(new Command("hints", "editor.action.triggerParameterHints"));
        var unknown = new InlineCompletionItem(Either.forLeft("c"));
        unknown.setCommand(new Command("?", "not.offered"));
        fake.inlineCompletionResponse = Either.forLeft(List.of(toServer, toEditor, unknown));
        List<String> editorCommands = new CopyOnWriteArrayList<>();
        List<InlineSuggestion> got = ask(false, null, editorCommands);

        Platform.runLater(() -> got.forEach(s -> s.onAccept().run()));
        Await.until(() -> !fake.executedCommands.isEmpty(), "the server ran the command");
        assertEquals("copilot.accepted", fake.executedCommands.get(0).getCommand());
        assertEquals(
                "id-1",
                JsonParser.parseString(String.valueOf(
                                fake.executedCommands.get(0).getArguments().get(0)))
                        .getAsString());
        Await.until(() -> !editorCommands.isEmpty(), "the editor ran its own");
        assertEquals(List.of("editor.action.triggerParameterHints"), editorCommands);
        assertEquals(1, fake.executedCommands.size(), "a command the server does not list is not sent");
    }

    @Test
    void cancellingReachesTheServerAndDropsTheAnswer() throws Exception {
        FakeLanguageServer fake = open(offering());
        fake.holdInlineCompletions = true;
        List<List<InlineSuggestion>> answers = new CopyOnWriteArrayList<>();
        var cancel = new AtomicReference<Runnable>();
        Platform.runLater(() -> cancel.set(manager.inlineCompletion(file, 2, 12, false, null, id -> {}, answers::add)));
        Await.until(() -> fake.heldInline.size() == 1, "the request reached the server");
        Platform.runLater(() -> cancel.get().run());
        Await.until(() -> fake.heldInline.get(0).isCancelled(), "$/cancelRequest cancelled it on the server");
        // Whatever the server still sends is not shown.
        fake.heldInline.get(0).complete(Either.forLeft(List.of(new InlineCompletionItem(Either.forLeft("late")))));
        var drained = new CountDownLatch(1);
        Platform.runLater(drained::countDown);
        assertTrue(drained.await(5, TimeUnit.SECONDS));
        assertEquals(List.of(), answers);
    }

    @Test
    void aServerThatRegistersItLaterTurnsItOn() throws Exception {
        open(new ServerCapabilities());
        assertFalse(manager.supportsInlineCompletion(file), "not offered");
        LanguageServerSession s = manager.sessionForTest(file);
        s.registerCapability(new RegistrationParams(List.of(new Registration(
                "inline", "textDocument/inlineCompletion", JsonParser.parseString("{\"documentSelector\":null}")))));
        assertTrue(manager.supportsInlineCompletion(file), "registered");
        assertNotNull(s.capabilities().getInlineCompletionProvider());
    }
}

package com.editora.dap;

import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletionException;

import com.editora.i18n.Messages;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.eclipse.lsp4j.jsonrpc.ResponseErrorException;
import org.eclipse.lsp4j.jsonrpc.messages.ResponseError;
import org.eclipse.lsp4j.jsonrpc.messages.ResponseErrorCode;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DapErrorsTest {

    @AfterEach
    void english() {
        Messages.init("en");
    }

    @Test
    void theJavaExceptionNamesAnAdapterPutsBeforeItsMessageAreDropped() {
        assertEquals(
                "generated value is not a String",
                DapErrors.userText("org.eclipse.debug.core.DebugException: com.sun.jdi.InvalidTypeException: "
                        + "generated value is not a String"));
        assertEquals(
                "Thread is not suspended",
                DapErrors.userText("com.sun.jdi.IncompatibleThreadStateException: " + "Thread is not suspended"));
        assertEquals("out of memory", DapErrors.userText("java.lang.OutOfMemoryError: out of memory"));
    }

    @Test
    void textThatIsNotAClassNameIsLeftAsItIs() {
        for (String text : List.of(
                "Main class 'App' not found",
                "Error: Could not find or load main class demo.App",
                "Cannot evaluate because of compilation error(s): x cannot be resolved.",
                "/home/me/App.java:3: error: ';' expected",
                "C:\\work\\App.java: not found")) {
            assertEquals(text, DapErrors.userText(text));
        }
        assertEquals("", DapErrors.userText(null));
        // Nothing after the class name: the name is all there is to say.
        assertEquals("java.lang.IllegalStateException:", DapErrors.userText("java.lang.IllegalStateException: "));
    }

    @Test
    void theStatusBarGetsTheFirstLineOfAReportThatHasSeveral() {
        assertFalse(DapErrors.multiLine("launch failed: no class"));
        assertFalse(DapErrors.multiLine("one line\n\n"));
        assertTrue(DapErrors.multiLine("Could not compile:\nApp.java:3: error"));
        assertEquals("Could not compile:", DapErrors.firstLine("\n  Could not compile:\nApp.java:3: error"));
        assertEquals("", DapErrors.firstLine(null));
    }

    @Test
    void theKnownExceptionFiltersAreShownInTheUiLanguageAndOthersAsTheAdapterNamesThem() {
        Messages.init("de");
        List<DapModels.ExceptionFilterOption> java = ExceptionFilterCatalog.known("java");
        assertEquals(
                List.of("Abgefangene Ausnahmen", "Nicht abgefangene Ausnahmen"),
                java.stream().map(ExceptionFilterCatalog::displayLabel).toList());
        assertEquals(
                "Promise Rejects",
                ExceptionFilterCatalog.displayLabel(
                        new DapModels.ExceptionFilterOption("promiseRejects", "Promise Rejects", false)));
    }

    @Test
    void jsDebugsBodyOnlyErrorIsRead() {
        // js-debug answers a failed evaluation with no message, only body.error.format: lsp4j then
        // puts "Unset error message." where the text should be.
        JsonObject body = JsonParser.parseString(
                        "{\"error\":{\"id\":9238,\"format\":\"Uncaught ReferenceError ReferenceError: undefinedThing"
                                + " is not defined\\n    at eval (repl:1:1)\\n\",\"showUser\":false}}")
                .getAsJsonObject();
        assertEquals(
                "ReferenceError: undefinedThing is not defined", DapErrors.responseText("Unset error message.", body));
        assertEquals("refused", DapErrors.responseText("refused", body)); // a real message wins
        assertEquals(
                "Cannot find file a.js",
                DapErrors.responseText(
                        "",
                        Map.of(
                                "error",
                                Map.of("format", "Cannot find file {path}", "variables", Map.of("path", "a.js")))));
        assertEquals(null, DapErrors.responseText("Unset error message.", null));
    }

    @Test
    void anAttachNothingAnsweredNamesTheAddress() {
        assertEquals(
                "localhost:38147",
                DapErrors.refusedAttach("Failed to attach to remote debuggee VM. Reason: java.io.IOException: Failed to"
                        + " attach to localhost:38147 (attach timeout 30000, handshake timeout 0)"));
        assertNull(DapErrors.refusedAttach("Failed to attach to remote debuggee VM. Reason: handshake failed"));
        assertNull(DapErrors.refusedAttach(null));
    }

    /** DAP's {@code showUser}, {@code url} and {@code urlLabel} were ignored (LSP/DAP review 2026-12-06, U19). */
    @Test
    void aRefusalsShowUserAndLinkAreRead() {
        JsonObject body = JsonParser.parseString("{\"error\":{\"id\":7,\"format\":\"x\",\"showUser\":false,"
                        + "\"url\":\"https://example.org/help\",\"urlLabel\":\"Read the help\"}}")
                .getAsJsonObject();
        ResponseErrorException refused =
                new ResponseErrorException(new ResponseError(ResponseErrorCode.RequestFailed, "x", body));
        DapErrors.Detail detail = DapErrors.detail(new CompletionException(refused));
        assertFalse(detail.showUser());
        assertEquals("https://example.org/help", detail.url());
        assertEquals("Read the help", detail.linkLabel());

        // A Map body (as a test adapter sends it), no label: the address is its own label; showUser absent shows it.
        DapErrors.Detail plain = DapErrors.detailOf(Map.of("error", Map.of("url", "http://example.org/a")));
        assertTrue(plain.showUser());
        assertEquals("http://example.org/a", plain.linkLabel());
        assertNull(plain.urlLabel());

        // Only web addresses: no link for any other scheme, and its label goes with it.
        for (String url : List.of("file:///etc/passwd", "javascript:alert(1)", "command:x", "https://", "not a url")) {
            DapErrors.Detail d = DapErrors.detailOf(Map.of("error", Map.of("url", url, "urlLabel", "Open")));
            assertNull(d.url(), url);
            assertNull(d.urlLabel(), url);
        }
        assertEquals(DapErrors.Detail.PLAIN, DapErrors.detail(new IllegalStateException("not a refusal")));
        assertEquals(DapErrors.Detail.PLAIN, DapErrors.detail(null));
        assertEquals(DapErrors.Detail.PLAIN, DapErrors.detailOf(Map.of()));
    }
}

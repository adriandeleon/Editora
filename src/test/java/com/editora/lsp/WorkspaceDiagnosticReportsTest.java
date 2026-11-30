package com.editora.lsp;

import java.time.Duration;
import java.util.List;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CompletionException;

import com.google.gson.JsonParser;
import org.eclipse.lsp4j.DiagnosticRegistrationOptions;
import org.eclipse.lsp4j.DiagnosticServerCancellationData;
import org.eclipse.lsp4j.DiagnosticSeverity;
import org.eclipse.lsp4j.ProgressParams;
import org.eclipse.lsp4j.ServerCapabilities;
import org.eclipse.lsp4j.jsonrpc.ResponseErrorException;
import org.eclipse.lsp4j.jsonrpc.messages.ResponseError;
import org.eclipse.lsp4j.jsonrpc.messages.ResponseErrorCode;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The pure decisions behind {@code workspace/diagnostic}: capability, partial results on the wire, retries. */
class WorkspaceDiagnosticReportsTest {

    @Test
    void onlyAProviderThatSaysWorkspaceDiagnosticsIsAsked() {
        assertFalse(WorkspaceDiagnosticReports.supported(null));
        var caps = new ServerCapabilities();
        assertFalse(WorkspaceDiagnosticReports.supported(caps), "no diagnostic provider");
        caps.setDiagnosticProvider(new DiagnosticRegistrationOptions(true, false));
        assertFalse(WorkspaceDiagnosticReports.supported(caps), "document pulls only (Pyright's open-files mode)");
        var provider = new DiagnosticRegistrationOptions(true, true);
        provider.setIdentifier("Pyright");
        caps.setDiagnosticProvider(provider);
        assertTrue(WorkspaceDiagnosticReports.supported(caps));
        assertEquals("Pyright", WorkspaceDiagnosticReports.identifier(caps));
    }

    /**
     * A batch as Pyright 1.1.414 sends it on {@code $/progress} under the request's partial-result token: LSP4J reads
     * the value as plain JSON (it only knows work-done progress), and the reports must come out of it whole.
     */
    @Test
    void aPartialResultOnTheWireIsReadAsReports() {
        String wire = """
                {"token":"editora/workspaceDiagnostic/1","value":{"items":[
                  {"uri":"file:///p/a.py","version":null,"kind":"full","resultId":"r1","items":[
                    {"range":{"start":{"line":0,"character":9},"end":{"line":0,"character":12}},
                     "message":"Type is not assignable","severity":1,"code":"reportAssignmentType","source":"Pyright"}]},
                  {"uri":"file:///p/b.py","version":4,"kind":"unchanged","resultId":"r2"},
                  {"uri":"file:///p/c.py","version":null,"kind":"full","items":[]}]}}
                """;
        ProgressParams params = LanguageServerSession.LSP_GSON.fromJson(wire, ProgressParams.class);
        assertTrue(params.getValue().isRight(), "not taken for work-done progress");

        var batch = WorkspaceDiagnosticReports.partial(params.getValue().getRight());

        assertNotNull(batch);
        assertEquals(3, batch.getItems().size());
        var a = batch.getItems().get(0).getWorkspaceFullDocumentDiagnosticReport();
        assertEquals("file:///p/a.py", a.getUri());
        assertEquals("r1", a.getResultId());
        assertNull(a.getVersion());
        assertEquals(1, a.getItems().size());
        assertEquals(DiagnosticSeverity.Error, a.getItems().get(0).getSeverity());
        assertEquals(0, a.getItems().get(0).getRange().getStart().getLine());
        assertEquals(9, a.getItems().get(0).getRange().getStart().getCharacter());
        var b = batch.getItems().get(1);
        assertTrue(b.isWorkspaceUnchangedDocumentDiagnosticReport());
        assertEquals("r2", b.getWorkspaceUnchangedDocumentDiagnosticReport().getResultId());
        assertEquals(4, b.getWorkspaceUnchangedDocumentDiagnosticReport().getVersion());
        assertEquals(
                List.of(),
                batch.getItems()
                        .get(2)
                        .getWorkspaceFullDocumentDiagnosticReport()
                        .getItems());
    }

    @Test
    void somethingElseUnderTheTokenIsNoBatch() {
        assertNull(WorkspaceDiagnosticReports.partial(null));
        assertNull(WorkspaceDiagnosticReports.partial(JsonParser.parseString("[1,2]")));
        assertNull(WorkspaceDiagnosticReports.partial(JsonParser.parseString("{\"kind\":\"begin\"}")));
        assertNull(WorkspaceDiagnosticReports.partial(JsonParser.parseString("{\"items\":\"nope\"}")));
    }

    private static ResponseErrorException error(ResponseErrorCode code, Object data) {
        return new ResponseErrorException(new ResponseError(code, "x", data));
    }

    @Test
    void aServerCancelledRequestIsAskedAgainWithBackoff() {
        var cancelled = new CompletionException(error(ResponseErrorCode.ServerCancelled, null));
        assertEquals(Duration.ofSeconds(1), WorkspaceDiagnosticReports.retryDelay(cancelled, 1));
        assertEquals(Duration.ofSeconds(2), WorkspaceDiagnosticReports.retryDelay(cancelled, 2));
        assertEquals(Duration.ofSeconds(4), WorkspaceDiagnosticReports.retryDelay(cancelled, 3));
        assertEquals(Duration.ofSeconds(16), WorkspaceDiagnosticReports.retryDelay(cancelled, 5));
        assertNull(WorkspaceDiagnosticReports.retryDelay(cancelled, WorkspaceDiagnosticReports.MAX_RETRIES + 1));
        assertEquals(
                Duration.ofSeconds(1),
                WorkspaceDiagnosticReports.retryDelay(error(ResponseErrorCode.ContentModified, null), 1));
    }

    @Test
    void aServerThatSaysNotToRetriggerIsNotAskedAgain() {
        var no = error(ResponseErrorCode.ServerCancelled, new DiagnosticServerCancellationData(false));
        assertNull(WorkspaceDiagnosticReports.retryDelay(no, 1));
        var noOnTheWire =
                error(ResponseErrorCode.ServerCancelled, JsonParser.parseString("{\"retriggerRequest\":false}"));
        assertNull(WorkspaceDiagnosticReports.retryDelay(noOnTheWire, 1));
        var yes = error(ResponseErrorCode.ServerCancelled, JsonParser.parseString("{\"retriggerRequest\":true}"));
        assertEquals(Duration.ofSeconds(1), WorkspaceDiagnosticReports.retryDelay(yes, 1));
    }

    @Test
    void otherFailuresAndOwnCancellationsAreNotRetried() {
        assertNull(WorkspaceDiagnosticReports.retryDelay(error(ResponseErrorCode.InternalError, null), 1));
        assertNull(WorkspaceDiagnosticReports.retryDelay(error(ResponseErrorCode.RequestCancelled, null), 1));
        assertNull(WorkspaceDiagnosticReports.retryDelay(new CancellationException(), 1));
        assertNull(WorkspaceDiagnosticReports.retryDelay(new IllegalStateException("gone"), 1));
        assertNull(WorkspaceDiagnosticReports.retryDelay(null, 1));
    }
}

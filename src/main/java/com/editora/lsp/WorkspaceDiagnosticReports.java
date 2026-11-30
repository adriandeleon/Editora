package com.editora.lsp;

import java.time.Duration;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ExecutionException;

import com.google.gson.JsonElement;
import com.google.gson.JsonParseException;
import org.eclipse.lsp4j.DiagnosticRegistrationOptions;
import org.eclipse.lsp4j.DiagnosticServerCancellationData;
import org.eclipse.lsp4j.ServerCapabilities;
import org.eclipse.lsp4j.WorkspaceDiagnosticReportPartialResult;
import org.eclipse.lsp4j.jsonrpc.ResponseErrorException;
import org.eclipse.lsp4j.jsonrpc.messages.ResponseError;
import org.eclipse.lsp4j.jsonrpc.messages.ResponseErrorCode;
import org.jspecify.annotations.Nullable;

/**
 * Pure decisions behind {@link WorkspaceDiagnostics}: whether a server answers {@code workspace/diagnostic}, what a
 * partial-result batch on {@code $/progress} holds, and when a failed request is asked again.
 */
final class WorkspaceDiagnosticReports {

    private WorkspaceDiagnosticReports() {}

    /** Times a request the server cancelled is asked again in a row before giving up until the next trigger. */
    static final int MAX_RETRIES = 5;

    /** The first wait before asking again; it doubles each time, up to {@link #MAX_RETRY_DELAY}. */
    static final Duration FIRST_RETRY_DELAY = Duration.ofSeconds(1);

    static final Duration MAX_RETRY_DELAY = Duration.ofSeconds(30);

    /**
     * Whether a server advertises (or registered) {@code diagnosticProvider.workspaceDiagnostics}: only then does it
     * answer {@code workspace/diagnostic}. Pyright registers it only in its workspace diagnostic mode.
     */
    static boolean supported(@Nullable ServerCapabilities capabilities) {
        DiagnosticRegistrationOptions provider = capabilities == null ? null : capabilities.getDiagnosticProvider();
        return provider != null && provider.isWorkspaceDiagnostics();
    }

    /** The identifier the server gave its diagnostic provider, sent back with the request; null when none. */
    static @Nullable String identifier(@Nullable ServerCapabilities capabilities) {
        DiagnosticRegistrationOptions provider = capabilities == null ? null : capabilities.getDiagnosticProvider();
        return provider == null ? null : provider.getIdentifier();
    }

    /**
     * A {@code $/progress} value sent under a {@code workspace/diagnostic} partial-result token, as a batch of reports;
     * null when it is not one. LSP4J hands such a value over as JSON (it only knows work-done progress), so it is read
     * here with LSP4J's own type adapters.
     */
    static @Nullable WorkspaceDiagnosticReportPartialResult partial(@Nullable Object value) {
        if (value == null) {
            return null;
        }
        try {
            JsonElement json =
                    value instanceof JsonElement element ? element : LanguageServerSession.LSP_GSON.toJsonTree(value);
            if (!json.isJsonObject()) {
                return null;
            }
            WorkspaceDiagnosticReportPartialResult batch =
                    LanguageServerSession.LSP_GSON.fromJson(json, WorkspaceDiagnosticReportPartialResult.class);
            return batch == null || batch.getItems() == null ? null : batch;
        } catch (JsonParseException | IllegalStateException | ClassCastException e) {
            return null;
        }
    }

    /**
     * How long to wait before asking again after {@code error} ended the request, on the {@code attempt}-th failure in
     * a row (from 1); null when it is not asked again. A server cancels a request it cannot answer now
     * ({@code ServerCancelled}, -32802, asking for a retry unless its data says {@code retriggerRequest: false}) or
     * whose content changed under it ({@code ContentModified}, -32801); anything else is a real failure, and a
     * cancellation is the client's own doing.
     */
    static @Nullable Duration retryDelay(@Nullable Throwable error, int attempt) {
        if (attempt < 1 || attempt > MAX_RETRIES) {
            return null;
        }
        Throwable cause = unwrap(error);
        if (!(cause instanceof ResponseErrorException rpc) || rpc.getResponseError() == null) {
            return null;
        }
        ResponseError response = rpc.getResponseError();
        int code = response.getCode();
        boolean retry = code == ResponseErrorCode.ContentModified.getValue()
                || code == ResponseErrorCode.ServerCancelled.getValue() && retrigger(response.getData());
        if (!retry) {
            return null;
        }
        long millis = FIRST_RETRY_DELAY.toMillis() << Math.min(attempt - 1, 20);
        return Duration.ofMillis(Math.min(millis, MAX_RETRY_DELAY.toMillis()));
    }

    /** Whether a {@code ServerCancelled} error's data asks for the request again; it does when it says nothing. */
    static boolean retrigger(@Nullable Object data) {
        if (data == null) {
            return true;
        }
        try {
            JsonElement json =
                    data instanceof JsonElement element ? element : LanguageServerSession.LSP_GSON.toJsonTree(data);
            if (!json.isJsonObject() || !json.getAsJsonObject().has("retriggerRequest")) {
                return true;
            }
            DiagnosticServerCancellationData parsed =
                    LanguageServerSession.LSP_GSON.fromJson(json, DiagnosticServerCancellationData.class);
            return parsed == null || parsed.isRetriggerRequest();
        } catch (JsonParseException | IllegalStateException | ClassCastException e) {
            return true;
        }
    }

    /** The error under the wrappers a future adds. */
    static @Nullable Throwable unwrap(@Nullable Throwable error) {
        Throwable t = error;
        while ((t instanceof CompletionException || t instanceof ExecutionException) && t.getCause() != null) {
            t = t.getCause();
        }
        return t;
    }
}

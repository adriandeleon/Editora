package com.editora.lsp;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import org.eclipse.lsp4j.Diagnostic;
import org.eclipse.lsp4j.Position;
import org.eclipse.lsp4j.PublishDiagnosticsParams;
import org.eclipse.lsp4j.Range;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * jdtls's "Illegal redefinition of parameter, inherited method … does not constrain this parameter" for an override
 * of an unannotated library method in a {@code @NullMarked} package is dropped as it arrives; every other null
 * report stays (the r/java review, 2026-11-28; the real-server check is {@link JdtlsNullAnalysisProbeTest}).
 */
class JdtlsNullNoiseTest {

    private static Diagnostic problem(String code, String message) {
        var d = new Diagnostic(new Range(new Position(0, 0), new Position(0, 1)), message);
        d.setCode(code);
        d.setSource("Java");
        return d;
    }

    private static final Diagnostic UNCONSTRAINED = problem(
            "67109780",
            "Illegal redefinition of parameter stage, inherited method from Application does not constrain this"
                    + " parameter");
    private static final Diagnostic AGAINST_NULLABLE = problem(
            "67109779",
            "Illegal redefinition of parameter s, inherited method from Base declares this parameter as @Nullable");
    private static final Diagnostic MISMATCH =
            problem("16778126", "Null type mismatch: required '@NonNull String' but the provided value is null");

    @Test
    void onlyTheUnconstrainedSupertypeRedefinitionIsDropped() {
        var list = new ArrayList<>(List.of(UNCONSTRAINED, AGAINST_NULLABLE, MISMATCH));
        JdtlsNullNoise.drop(list);
        assertEquals(List.of(AGAINST_NULLABLE, MISMATCH), list);
    }

    @Test
    void jdtlsDiagnosticsArriveWithoutItAndOtherServersAreUntouched() {
        for (String server : List.of("java", "kotlin")) {
            var heard = new CopyOnWriteArrayList<PublishDiagnosticsParams>();
            var session = new LanguageServerSession(
                    new LspServerRegistry.ServerSpec(server, List.of("unused"), List.of()),
                    Path.of("/p"),
                    heard::add,
                    (type, message) -> {},
                    null);
            session.publishDiagnostics(new PublishDiagnosticsParams(
                    "file:///p/App.java", new ArrayList<>(List.of(UNCONSTRAINED, MISMATCH))));
            assertEquals(
                    "java".equals(server) ? List.of(MISMATCH) : List.of(UNCONSTRAINED, MISMATCH),
                    heard.get(0).getDiagnostics(),
                    server);
        }
    }
}

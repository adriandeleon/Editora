package com.editora.lsp;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import javafx.application.Platform;

import org.eclipse.lsp4j.ConfigurationItem;
import org.eclipse.lsp4j.PublishDiagnosticsParams;
import org.jspecify.annotations.Nullable;

/**
 * jdtls's quirks: its {@code java} settings carry the project's style, the chosen clean-ups and filtered types, the
 * JDKs, library sources and, on an untrusted folder, the imports kept off — read off the FX thread; its
 * {@code java.format} questions are answered per document; its null-analysis noise is dropped
 * ({@link JdtlsNullNoise}); and it imports a project after its handshake.
 */
final class JdtlsQuirks implements ServerQuirks {

    /** Where a Java server's settings push reads the project's style: one thread, so pushes stay in order. */
    private static final ExecutorService JAVA_STYLE = Executors.newSingleThreadExecutor(
            Thread.ofPlatform().daemon().name("java-style").factory());

    @Override
    public void settingChanged(LanguageServerSession session, Setting setting) {
        if (setting == Setting.JAVA && session.ready()) {
            session.pushConfiguration();
        }
    }

    /**
     * jdtls's settings carry the project's style, read from its build file, formatter profile and .editorconfig:
     * read and pushed on a thread of its own, in order (PERF-01, Pauta 6.2.0).
     */
    @Override
    public boolean pushElsewhere(Runnable push) {
        if (onFxThread()) {
            JAVA_STYLE.execute(push);
            return true;
        }
        return false;
    }

    private static boolean onFxThread() {
        try {
            return Platform.isFxApplicationThread();
        } catch (RuntimeException | LinkageError e) {
            return false;
        }
    }

    /** The server's own {@code java} settings, merged with the project's style and the chosen clean-ups. */
    @Override
    public @Nullable Map<String, Object> settingsPush(LanguageServerSession session) {
        Map<String, Object> settings = ServerQuirks.super.settingsPush(session);
        if (settings == null || !(settings.get("java") instanceof Map<?, ?> javaMap)) {
            return settings;
        }
        SessionSettings s = session.settings();
        WireUris uris = session.uris();
        @SuppressWarnings("unchecked")
        Map<String, Object> own = (Map<String, Object>) javaMap;
        Map<String, Object> merged = JavaProjectSettings.merge(
                own,
                JavaProjectSettings.withJdtlsDefaults(
                        JavaProjectSettings.forRoot(session.root(), uris == WireUris.LOCAL ? null : uris::toWire)));
        // The clean-ups java/cleanup runs; never jdtls's own on-save switch (Editora runs them after a save).
        merged.put("cleanup", Map.of("actions", s.javaCleanups()));
        Map<String, Object> completion = new HashMap<>();
        if (merged.get("completion") instanceof Map<?, ?> c) {
            c.forEach((k, v) -> completion.put(String.valueOf(k), v));
        }
        completion.put("filteredTypes", s.javaFilteredTypes());
        merged.put("completion", completion);
        JavaLibrarySources.into(merged, s.javaDownloadSources());
        merged = ServerInitOptions.withRuntimes(merged, s.javaRuntimes()); // the JDKs, and which one is the default
        if (session.buildImportsOff()) {
            merged = UntrustedBuilds.withImportsOff(merged); // an untrusted folder's build stays unloaded
        }
        return Map.of("java", merged); // the project's own style, and the chosen clean-ups
    }

    /** jdtls's {@code java.format.tabSize} / {@code insertSpaces}, per document. */
    @Override
    public @Nullable Object configurationAnswer(LanguageServerSession session, ConfigurationItem item) {
        Object answer = ServerQuirks.super.configurationAnswer(session, item);
        if (answer == null && item.getScopeUri() != null) {
            answer = LspServerSettings.javaFormatAnswer(item.getSection(), session.indentForUri(item.getScopeUri()));
        }
        return answer;
    }

    @Override
    public void adjustDiagnostics(LanguageServerSession session, PublishDiagnosticsParams diagnostics) {
        JdtlsNullNoise.drop(diagnostics.getDiagnostics());
    }

    @Override
    public boolean importsProject() {
        return true;
    }
}

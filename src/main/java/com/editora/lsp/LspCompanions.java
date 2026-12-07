package com.editora.lsp;

import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import com.editora.text.LspDiagnostic;
import org.eclipse.lsp4j.CompletionItem;
import org.jspecify.annotations.Nullable;

/**
 * A document's <b>companion</b> server: one more server that serves an open document besides the one that owns it
 * (its <i>primary</i>, in {@link LspManager#sessionByDocUri}). The Spring Boot server is the companion of jdtls for a
 * Spring Boot project's {@code .java} files: jdtls stays the Java server, and Spring's adds what it knows of the
 * project (completion in {@code @Value("${…}")}, its bean and request-mapping symbols, its checks).
 *
 * <p>What a companion takes part in, and how: it is sent the document's open, changes, saves and close; its
 * diagnostics are shown with the primary's ({@link #merge}); its completion items are offered after the primary's,
 * and resolved by it ({@link #ownsItem}); its hover follows the primary's; its workspace symbols are listed with the
 * primary's. Everything else (definition, rename, code actions, formatting, the outline) is the primary's alone.
 *
 * <p>At most one companion per document. Thread-safe maps: a publish arrives on a reader thread.
 */
final class LspCompanions {

    /** Each document's companion, by managed document URI. */
    private final Map<String, LanguageServerSession> byDoc = new ConcurrentHashMap<>();

    /** The folder key ({@code serverId|root}) each companion document is served under, for idle eviction. */
    private final Map<String, String> folderKeys = new ConcurrentHashMap<>();

    /** The diagnostics each server last gave a document that has a companion: primary's and companion's apart. */
    private final Map<String, List<LspDiagnostic>> primaryShown = new ConcurrentHashMap<>();

    private final Map<String, List<LspDiagnostic>> companionShown = new ConcurrentHashMap<>();

    /** The items the companion gave the last completion of each document, by identity: resolved by it. */
    private final Map<String, Set<CompletionItem>> lastItems = new ConcurrentHashMap<>();

    /** {@code uri}'s companion, or null. */
    @Nullable
    LanguageServerSession of(String uri) {
        return byDoc.get(uri);
    }

    /** Whether {@code session} is {@code uri}'s companion. */
    boolean is(String uri, LanguageServerSession session) {
        return byDoc.get(uri) == session;
    }

    /** Records {@code session} as {@code uri}'s companion, served under {@code folderKey}. */
    void put(String uri, LanguageServerSession session, String folderKey) {
        byDoc.put(uri, session);
        folderKeys.put(uri, folderKey);
    }

    /**
     * Records {@code shown} as what {@code uri}'s primary last gave, for a companion that opens after the primary has
     * published: its first report is merged with them rather than shown alone.
     */
    void seedPrimary(String uri, List<LspDiagnostic> shown) {
        if (byDoc.containsKey(uri)) {
            primaryShown.put(uri, List.copyOf(shown));
        }
    }

    /** Forgets {@code uri}'s companion and what it said; returns the session it was, or null. */
    @Nullable
    LanguageServerSession remove(String uri) {
        folderKeys.remove(uri);
        primaryShown.remove(uri);
        companionShown.remove(uri);
        lastItems.remove(uri);
        return byDoc.remove(uri);
    }

    /** The folder key {@code uri}'s companion serves it under, or null. */
    @Nullable
    String folderKey(String uri) {
        return folderKeys.get(uri);
    }

    /** Whether {@code session} is any document's companion under {@code key} ({@code primaryKey}: its own). */
    boolean servesUnder(LanguageServerSession session, String key, String primaryKey) {
        for (Map.Entry<String, LanguageServerSession> e : byDoc.entrySet()) {
            if (e.getValue() == session && key.equals(folderKeys.getOrDefault(e.getKey(), primaryKey))) {
                return true;
            }
        }
        return false;
    }

    /** Whether {@code session} is any document's companion. */
    boolean serves(LanguageServerSession session) {
        return byDoc.containsValue(session);
    }

    /** The documents {@code session} is the companion of. */
    List<String> documentsOf(LanguageServerSession session) {
        List<String> out = new ArrayList<>();
        byDoc.forEach((uri, s) -> {
            if (s == session) {
                out.add(uri);
            }
        });
        return out;
    }

    /** Forgets every companion: the window's sessions all ended. */
    void clear() {
        byDoc.clear();
        folderKeys.clear();
        primaryShown.clear();
        companionShown.clear();
        lastItems.clear();
    }

    /** Drops every document's companion that is {@code session} (it was disposed). */
    void drop(LanguageServerSession session) {
        for (String uri : documentsOf(session)) {
            remove(uri);
        }
    }

    /**
     * What to show for {@code uri} now that {@code fromCompanion} (or its primary) gave it {@code given}: the
     * primary's diagnostics followed by the companion's, each server's latest. {@code given} unchanged for a
     * document with no companion. Pure apart from what it records.
     */
    List<LspDiagnostic> merge(String uri, boolean fromCompanion, List<LspDiagnostic> given) {
        if (!byDoc.containsKey(uri)) {
            return given;
        }
        (fromCompanion ? companionShown : primaryShown).put(uri, given);
        List<LspDiagnostic> primary = primaryShown.getOrDefault(uri, List.of());
        List<LspDiagnostic> companion = companionShown.getOrDefault(uri, List.of());
        if (companion.isEmpty()) {
            return primary;
        }
        if (primary.isEmpty()) {
            return companion;
        }
        List<LspDiagnostic> out = new ArrayList<>(primary.size() + companion.size());
        out.addAll(primary);
        out.addAll(companion);
        return List.copyOf(out);
    }

    /** The diagnostics {@code uri}'s primary last gave, while it has a companion; null when it has none. */
    @Nullable
    List<LspDiagnostic> primaryDiagnostics(String uri) {
        return byDoc.containsKey(uri) ? primaryShown.getOrDefault(uri, List.of()) : null;
    }

    /** Remembers the companion's items of {@code uri}'s latest completion. */
    void rememberItems(String uri, List<CompletionItem> items) {
        Set<CompletionItem> set = Collections.newSetFromMap(new IdentityHashMap<>());
        set.addAll(items);
        lastItems.put(uri, set);
    }

    /** Whether {@code item} came from {@code uri}'s companion (so its resolve goes there). */
    boolean ownsItem(String uri, CompletionItem item) {
        Set<CompletionItem> set = lastItems.get(uri);
        return set != null && set.contains(item);
    }

    /** {@code primary}'s hover with {@code companion}'s after it, a rule between; either alone when the other is blank. */
    static String hover(@Nullable String primary, @Nullable String companion) {
        String p = primary == null || primary.isBlank() ? "" : primary;
        String c = companion == null || companion.isBlank() ? "" : companion;
        if (!p.isEmpty() && !c.isEmpty()) {
            return p + "\n\n---\n\n" + c;
        }
        return p.isEmpty() ? c : p;
    }
}

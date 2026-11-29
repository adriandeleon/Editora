package com.editora.editor.highlight;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import com.editora.testkit.Await;
import org.eclipse.tm4e.core.grammar.IGrammar;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GrammarRegistryTest {

    /**
     * HEEx's first load warned six times about the Sass, Stylus and PostCSS grammars it embeds and Editora does not
     * bundle; tm4e's registry and rule factory now report errors only (core editor review 2026-11-29, finding 23).
     */
    @Test
    void anEmbeddedGrammarThatIsNotBundledLogsNoWarnings() {
        GrammarRegistry.shared();
        List<java.util.logging.LogRecord> logged = new java.util.concurrent.CopyOnWriteArrayList<>();
        java.util.logging.Handler capture = new java.util.logging.Handler() {
            @Override
            public void publish(java.util.logging.LogRecord r) {
                logged.add(r);
            }

            @Override
            public void flush() {}

            @Override
            public void close() {}
        };
        java.util.logging.Logger registry =
                java.util.logging.Logger.getLogger("org.eclipse.tm4e.core.registry.Registry");
        java.util.logging.Logger rules =
                java.util.logging.Logger.getLogger("org.eclipse.tm4e.core.internal.rule.RuleFactory");
        registry.addHandler(capture);
        rules.addHandler(capture);
        try {
            assertEquals(java.util.logging.Level.SEVERE, registry.getLevel());
            assertEquals(java.util.logging.Level.SEVERE, rules.getLevel());
            registry.warning("No grammar source for scope [source.sass]"); // what tm4e says, at its level
            assertTrue(logged.isEmpty(), "a warning is not published");
            registry.severe("a real failure");
            assertEquals(1, logged.size(), "an error still is");
        } finally {
            registry.removeHandler(capture);
            rules.removeHandler(capture);
        }
    }

    @Test
    void forLanguageNameResolvesBundledLanguages() {
        assertNotNull(GrammarRegistry.shared().forLanguageName("java"));
        assertNotNull(GrammarRegistry.shared().forLanguageName("python"));
        assertNotNull(GrammarRegistry.shared().forLanguageName("csharp"));
        assertNotNull(GrammarRegistry.shared().forLanguageName("astro"));
    }

    @Test
    void forLanguageNameIsCaseInsensitive() {
        assertNotNull(GrammarRegistry.shared().forLanguageName("Java"));
    }

    @Test
    void forLanguageNameUnknownOrNullIsNull() {
        assertNull(GrammarRegistry.shared().forLanguageName("klingon"));
        assertNull(GrammarRegistry.shared().forLanguageName(null));
        assertNull(GrammarRegistry.shared().forLanguageName("plaintext"));
    }

    /** Groovy's Javadoc include resolves: a doc comment gets its scopes and its tags. */
    @Test
    void groovysJavadocCommentIsHighlighted() {
        var groovy = GrammarRegistry.shared().forFileName("build.gradle");
        assertNotNull(groovy);
        var tokens = groovy.tokenizeLine("/** Builds it. @since 2 */", null, Duration.ZERO)
                .getTokens();
        assertTrue(
                Arrays.stream(tokens).anyMatch(t -> t.getScopes().contains("keyword.other.documentation.javadoc")),
                Arrays.toString(tokens));
        assertFalse(GrammarRegistry.shared().availableLanguageNames().contains("javadoc"), "embedded only");
    }

    @Test
    void systemdUnitFilesLoadTheSystemdGrammar() {
        // Loads the bundled systemd.tmLanguage.json end-to-end (JSON parse + Oniguruma compile).
        assertNotNull(GrammarRegistry.shared().forLanguageName("systemd"));
        assertNotNull(GrammarRegistry.shared().forFileName("foo.service"));
        assertNotNull(GrammarRegistry.shared().forFileName("/etc/systemd/system/web.socket"));
        assertNotNull(GrammarRegistry.shared().forFileName("backup.timer"));
        assertNotNull(GrammarRegistry.shared().forFileName("eth0.network"));
    }

    @Test
    void logGrammarLoads() {
        // Loads the bundled log.tmLanguage.json end-to-end (JSON parse + Oniguruma compile).
        assertNotNull(GrammarRegistry.shared().forLanguageName("log"));
        assertNotNull(GrammarRegistry.shared().forFileName("server.log"));
        assertNotNull(GrammarRegistry.shared().forFileName("/var/log/app.log"));
    }

    @Test
    void csvGrammarLoads() {
        // Loads csv.tmLanguage.json end-to-end (JSON parse + Oniguruma compile — incl. the number
        // pattern's field-boundary lookbehind) and resolves for both .csv and .tsv.
        assertNotNull(GrammarRegistry.shared().forLanguageName("csv"));
        assertNotNull(GrammarRegistry.shared().forFileName("data.csv"));
        assertNotNull(GrammarRegistry.shared().forFileName("export.tsv"));
    }

    @Test
    void markwhenGrammarLoads() {
        // Loads markwhen.tmLanguage.json end-to-end (JSON parse + Oniguruma compile) for both extensions.
        assertNotNull(GrammarRegistry.shared().forLanguageName("markwhen"));
        assertNotNull(GrammarRegistry.shared().forFileName("timeline.mw"));
        assertNotNull(GrammarRegistry.shared().forFileName("history.markwhen"));
    }

    @Test
    void linuxConfigGrammarsLoad() {
        // Each loads end-to-end (JSON parse + Oniguruma compile) and resolves by name/extension.
        assertNotNull(GrammarRegistry.shared().forLanguageName("desktop"));
        assertNotNull(GrammarRegistry.shared().forFileName("app.desktop"));
        assertNotNull(GrammarRegistry.shared().forFileName("mime.directory"));

        assertNotNull(GrammarRegistry.shared().forLanguageName("dotenv"));
        assertNotNull(GrammarRegistry.shared().forFileName(".env"));
        assertNotNull(GrammarRegistry.shared().forFileName(".env.production"));
        assertNotNull(GrammarRegistry.shared().forFileName("config.env"));

        assertNotNull(GrammarRegistry.shared().forLanguageName("ssh-config"));
        assertNotNull(GrammarRegistry.shared().forFileName("ssh_config"));
        assertNotNull(GrammarRegistry.shared().forFileName("sshd_config"));
        // A bare "config" must NOT be treated as ssh-config (too generic on basename alone).
        assertNull(GrammarRegistry.shared().forFileName("config"));
    }

    @Test
    void moreLinuxConfigGrammarsLoad() {
        // caddyfile (MIT), crontab + git-config (TextMate, plist->JSON), in-house fstab/hosts.
        assertNotNull(GrammarRegistry.shared().forLanguageName("caddyfile"));
        assertNotNull(GrammarRegistry.shared().forFileName("Caddyfile"));
        assertNotNull(GrammarRegistry.shared().forLanguageName("crontab"));
        assertNotNull(GrammarRegistry.shared().forFileName("backup.cron"));
        assertNotNull(GrammarRegistry.shared().forLanguageName("git-config"));
        assertNotNull(GrammarRegistry.shared().forFileName(".gitconfig"));
        assertNotNull(GrammarRegistry.shared().forLanguageName("fstab"));
        assertNotNull(GrammarRegistry.shared().forFileName("/etc/fstab"));
        assertNotNull(GrammarRegistry.shared().forLanguageName("hosts"));
        // ".properties" has its own Java-properties grammar (see plainTextFormatGrammarsLoad).
        assertNotNull(GrammarRegistry.shared().forFileName("app.properties"));
        assertNotNull(GrammarRegistry.shared().forLanguageName("properties"));
    }

    @Test
    void plainTextFormatGrammarsLoad() {
        // Unified diffs / patches (vendored source.diff).
        assertNotNull(GrammarRegistry.shared().forLanguageName("diff"));
        assertNotNull(GrammarRegistry.shared().forFileName("changes.diff"));
        assertNotNull(GrammarRegistry.shared().forFileName("fix.patch"));
        // Makefile — bare names via ConfigFileType, plus the .mk extension.
        assertNotNull(GrammarRegistry.shared().forLanguageName("makefile"));
        assertNotNull(GrammarRegistry.shared().forFileName("Makefile"));
        assertNotNull(GrammarRegistry.shared().forFileName("GNUmakefile"));
        assertNotNull(GrammarRegistry.shared().forFileName("rules.mk"));
        // justfile.
        assertNotNull(GrammarRegistry.shared().forLanguageName("just"));
        assertNotNull(GrammarRegistry.shared().forFileName("justfile"));
        assertNotNull(GrammarRegistry.shared().forFileName(".justfile"));
        // Protocol Buffers + GraphQL.
        assertNotNull(GrammarRegistry.shared().forLanguageName("proto"));
        assertNotNull(GrammarRegistry.shared().forFileName("api.proto"));
        assertNotNull(GrammarRegistry.shared().forLanguageName("graphql"));
        assertNotNull(GrammarRegistry.shared().forFileName("schema.graphql"));
        assertNotNull(GrammarRegistry.shared().forFileName("query.gql"));
        // Java .properties — its own grammar now (no longer the INI grammar).
        assertNotNull(GrammarRegistry.shared().forLanguageName("properties"));
        assertNotNull(GrammarRegistry.shared().forFileName("app.properties"));
        // .gitattributes (in-house grammar) + the repo-local .git/info/attributes.
        assertNotNull(GrammarRegistry.shared().forLanguageName("gitattributes"));
        assertNotNull(GrammarRegistry.shared().forFileName(".gitattributes"));
        assertNotNull(GrammarRegistry.shared().forFileName("/repo/.git/info/attributes"));
    }

    @Test
    void projectConfigFilesResolveToGrammars() {
        // .editorconfig -> INI grammar; .gitignore -> the in-house ignore grammar; mvnw -> shell;
        // .classpath/.project -> XML. Each resolves to a loadable grammar (parse + Oniguruma compile).
        assertNotNull(GrammarRegistry.shared().forFileName(".editorconfig"));
        assertNotNull(GrammarRegistry.shared().forLanguageName("ignore"));
        assertNotNull(GrammarRegistry.shared().forFileName(".gitignore"));
        assertNotNull(GrammarRegistry.shared().forFileName(".dockerignore"));
        assertNotNull(GrammarRegistry.shared().forFileName("mvnw"));
        assertNotNull(GrammarRegistry.shared().forFileName(".classpath"));
        assertNotNull(GrammarRegistry.shared().forFileName(".project"));
    }

    @Test
    void debianGrammarsLoad() {
        // In-house deb822 / apt-sources / interfaces / debian-changelog grammars load end-to-end.
        assertNotNull(GrammarRegistry.shared().forLanguageName("deb822"));
        assertNotNull(GrammarRegistry.shared().forFileName("/etc/apt/sources.list.d/debian.sources"));
        assertNotNull(GrammarRegistry.shared().forLanguageName("apt-sources"));
        assertNotNull(GrammarRegistry.shared().forFileName("/etc/apt/sources.list"));
        assertNotNull(GrammarRegistry.shared().forLanguageName("interfaces"));
        assertNotNull(GrammarRegistry.shared().forFileName("/etc/network/interfaces"));
        assertNotNull(GrammarRegistry.shared().forLanguageName("debian-changelog"));
        assertNotNull(GrammarRegistry.shared().forFileName("/pkg/debian/changelog"));
    }

    @Test
    void fullPathRulesResolveByLocation() {
        // The marquee fix: ~/.ssh/config now highlights (matched via its .ssh ancestor).
        assertNotNull(GrammarRegistry.shared().forFileName("/home/u/.ssh/config"));
        assertNotNull(GrammarRegistry.shared().forFileName("/repo/.git/config"));
        assertNotNull(GrammarRegistry.shared().forFileName("/etc/hosts"));
        // A bare "config" / "hosts" must stay unmatched (no false-positives).
        assertNull(GrammarRegistry.shared().forFileName("config"));
        assertNull(GrammarRegistry.shared().forFileName("hosts"));
    }

    @Test
    void availableLanguageNamesListsBundledOnly() {
        Set<String> names = GrammarRegistry.shared().availableLanguageNames();
        assertTrue(names.contains("java"));
        assertTrue(names.contains("markdown"));
        assertTrue(names.contains("csharp"));
        assertTrue(names.contains("astro"));
        assertFalse(names.contains("plaintext"));
    }

    @Test
    void javaScriptIsAPickableLanguageAndUsesTheTsxGrammarLikeVsCode() {
        GrammarRegistry r = GrammarRegistry.shared();
        assertTrue(r.pickableLanguageNames().contains("javascript"), "the status-bar picker offers JavaScript");
        assertTrue(r.pickableLanguageNames().contains("javascriptreact"));
        assertFalse(r.availableLanguageNames().contains("javascript"), "no grammar file of its own");
        for (String file : new String[] {"a.js", "a.mjs", "a.cjs", "a.jsx"}) {
            assertEquals("source.tsx", r.forFileName(file).getScopeName(), file);
        }
        assertEquals("source.tsx", r.forLanguageName("javascript").getScopeName());
        for (String file : new String[] {"a.ts", "a.mts", "a.cts"}) {
            assertEquals("source.ts", r.forFileName(file).getScopeName(), file); // `<T>x` stays a cast
        }
    }

    @Test
    void aGrammarLoadInProgressDoesNotBlockLookupsOfLoadedGrammars() throws Exception {
        GrammarRegistry registry = GrammarRegistry.shared();
        IGrammar loaded = registry.forLanguageName("java");
        assertNotNull(loaded);
        // A cold load holds the load lock for as long as the grammar takes to compile. Hold it here the
        // same way and ask, from another thread, the questions the FX thread asks when a tab gets its
        // path: every registry method used to be synchronized on the registry, so they all waited.
        ExecutorService asker = Executors.newSingleThreadExecutor();
        try {
            registry.loadLock.lock();
            try {
                synchronized (registry) {
                    Future<Boolean> answered = asker.submit(() -> registry.hasGrammarFor("B.java")
                            && registry.cachedForFileName("B.java") == loaded
                            && registry.forFileName("/src/B.java") == loaded
                            && registry.forLanguageName("java") == loaded
                            && registry.cachedForFileName("notes.unknownext") == null
                            && registry.availableLanguageNames().contains("java"));
                    assertTrue(
                            answered.get(30, TimeUnit.SECONDS),
                            "lookups of an already-loaded grammar answered while a load was in progress");
                }
            } finally {
                registry.loadLock.unlock();
            }
        } finally {
            asker.shutdownNow();
        }
    }

    /**
     * The warm-up loads every bundled grammar, taking the load lock again for each. A load a tab asks for meanwhile
     * goes next, not after the rest of the warm-up: the lock is fair. An unfair one let the warm-up's loop take it back
     * at once each time, and the first file opened waited (and held its window) for most of the warm-up.
     */
    @Test
    void aLoadAskedForDuringTheWarmUpGoesBeforeTheWarmUpsNextGrammar() throws Exception {
        GrammarRegistry registry = new GrammarRegistry(); // cold: nothing loaded yet
        String language = "java";
        assertNull(registry.cachedForLanguageName(language));
        ExecutorService asker = Executors.newSingleThreadExecutor();
        try {
            Future<IGrammar> asked;
            registry.loadLock.lock(); // the warm-up, loading a grammar
            try {
                asked = asker.submit(() -> registry.forLanguageName(language));
                Await.until(registry.loadLock::hasQueuedThreads, "the asked load waiting");
            } finally {
                registry.loadLock.unlock();
            }
            registry.loadLock.lock(); // the warm-up's next grammar
            try {
                assertNotNull(registry.cachedForLanguageName(language), "the asked load went first: " + language);
            } finally {
                registry.loadLock.unlock();
            }
            assertNotNull(asked.get(30, TimeUnit.SECONDS));
        } finally {
            asker.shutdownNow();
        }
    }

    @Test
    void concurrentFirstRequestsLoadAGrammarOnce() throws Exception {
        GrammarRegistry registry = GrammarRegistry.shared();
        int threads = 8;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        try {
            CountDownLatch start = new CountDownLatch(1);
            List<Future<IGrammar>> loaded = new ArrayList<>();
            for (int i = 0; i < threads; i++) {
                loaded.add(pool.submit(() -> {
                    start.await();
                    return registry.forLanguageName("lua");
                }));
            }
            start.countDown();
            IGrammar first = loaded.get(0).get(60, TimeUnit.SECONDS);
            assertNotNull(first);
            for (var f : loaded) {
                assertTrue(first == f.get(60, TimeUnit.SECONDS), "one instance for every caller");
            }
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void scalaAndClojureFilesLoadTheirGrammars() {
        for (String file : List.of("Main.scala", "script.sc", "build.sbt", "build.mill")) {
            assertNotNull(GrammarRegistry.shared().forFileName(file), file);
            Assertions.assertEquals(
                    "source.scala", GrammarRegistry.shared().forFileName(file).getScopeName(), file);
        }
        for (String file : List.of("core.clj", "app.cljs", "shared.cljc", "old.cljx", "deps.edn", "x.bb")) {
            assertNotNull(GrammarRegistry.shared().forFileName(file), file);
            Assertions.assertEquals(
                    "source.clojure", GrammarRegistry.shared().forFileName(file).getScopeName(), file);
        }
        assertNotNull(GrammarRegistry.shared().forLanguageName("scala"));
        assertNotNull(GrammarRegistry.shared().forLanguageName("clojure"));
    }

    /** JSON Lines: its own grammar, which includes JSON's, so every line is coloured as a JSON value. */
    @Test
    void jsonLinesFilesColourEachLineAsJson() {
        for (String file : List.of("events.jsonl", "log.ndjson", "data.jsonlines")) {
            assertNotNull(GrammarRegistry.shared().forFileName(file), file);
            Assertions.assertEquals(
                    "source.json.lines",
                    GrammarRegistry.shared().forFileName(file).getScopeName(),
                    file);
        }
        var jsonl = GrammarRegistry.shared().forLanguageName("jsonl");
        assertNotNull(jsonl);
        var first = jsonl.tokenizeLine("{\"a\": 1}", null, Duration.ZERO);
        var second = jsonl.tokenizeLine("[true, \"x\"]", first.getRuleStack(), Duration.ZERO);
        assertTrue(
                Arrays.stream(first.getTokens())
                        .anyMatch(t -> t.getScopes().contains("support.type.property-name.json")),
                Arrays.toString(first.getTokens()));
        assertTrue(
                Arrays.stream(second.getTokens()).anyMatch(t -> t.getScopes().contains("constant.language.json")),
                Arrays.toString(second.getTokens()));
    }
}

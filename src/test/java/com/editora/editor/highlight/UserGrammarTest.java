package com.editora.editor.highlight;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Arrays;
import java.util.List;

import com.editora.text.LanguageRegistry;
import com.editora.text.UserLanguages;
import org.eclipse.tm4e.core.grammar.IGrammar;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** A grammar of the user's colours their files, is read again when it changes, and never replaces a bundled one. */
class UserGrammarTest {

    @AfterEach
    void nothingInstalled() {
        UserLanguages.install(List.of());
    }

    private static final String GRAMMAR = """
            {"name": "Zig", "scopeName": "source.zig", "fileTypes": ["zig"],
             "patterns": [{"match": "\\\\b(fn|const)\\\\b", "name": "%s"}]}
            """;

    private static void install(Path config) {
        UserLanguages.install(
                UserLanguages.load(config, LanguageRegistry.builtInNames()).languages());
    }

    private static boolean hasScope(IGrammar g, String line, String scope) {
        var tokens = g.tokenizeLine(line, null, Duration.ZERO).getTokens();
        return Arrays.stream(tokens).anyMatch(t -> t.getScopes().contains(scope));
    }

    @Test
    void aDroppedGrammarColoursItsFilesAndIsReadAgainWhenChanged(@TempDir Path config) throws Exception {
        Path grammar = Files.createDirectories(config.resolve("grammars")).resolve("zig.tmLanguage.json");
        Files.writeString(grammar, GRAMMAR.formatted("keyword.control.zig"));
        install(config);
        GrammarRegistry registry = new GrammarRegistry();
        registry.userLanguagesChanged();

        assertTrue(registry.hasGrammarFor("/src/main.zig"));
        assertTrue(registry.availableLanguageNames().contains("zig"), "the language picker offers it");
        IGrammar zig = registry.forFileName("/src/main.zig");
        assertNotNull(zig);
        assertTrue(hasScope(zig, "const x = 1;", "keyword.control.zig"));
        assertNotNull(registry.forLanguageName("zig"));

        Files.writeString(grammar, GRAMMAR.formatted("storage.type.zig"));
        install(config);
        registry.userLanguagesChanged();
        IGrammar again = registry.forFileName("/src/main.zig");
        assertNotNull(again);
        assertTrue(hasScope(again, "const x = 1;", "storage.type.zig"), "the changed file, not the loaded grammar");
    }

    @Test
    void aUserGrammarNeverReplacesABundledScope(@TempDir Path config) throws Exception {
        Path grammars = Files.createDirectories(config.resolve("grammars"));
        Files.writeString(
                grammars.resolve("j.json"),
                "{\"scopeName\": \"source.java\", \"fileTypes\": [\"jj\"], \"patterns\": []}");
        Files.writeString(config.resolve("languages.json"), """
                [{"id": "jj", "grammar": "grammars/j.json", "extensions": ["jj"]}]
                """);
        install(config);
        GrammarRegistry registry = new GrammarRegistry();
        assertTrue(registry.isBundledScope("source.java"));
        IGrammar java = registry.forFileName("Main.java");
        assertNotNull(java);
        // the user's grammar has no patterns: one token for the line. Java's own splits it.
        assertTrue(java.tokenizeLine("class A {}", null, Duration.ZERO).getTokens().length > 1, "Java's own grammar");
        IGrammar jj = registry.forFileName("x.jj");
        assertNotNull(jj);
        assertTrue(jj.tokenizeLine("class A {}", null, Duration.ZERO).getTokens().length > 1, "Java's, not the file's");
        assertFalse(registry.isBundledScope("source.zig"));
    }

    @Test
    void withNothingInstalledItIsAsBefore() {
        GrammarRegistry registry = new GrammarRegistry();
        assertFalse(registry.hasGrammarFor("main.zig"));
        assertNull(registry.forLanguageName("zig"));
        assertEquals("plaintext", LanguageRegistry.forFileName("main.zig"));
    }
}

package com.editora.text;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.editora.editops.Commenter;
import com.editora.editops.Indenter;
import com.editora.fold.FoldRegions;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The user's own languages: {@code languages.json}, a grammar dropped into {@code grammars/}, and what reads them. */
class UserLanguagesTest {

    private static final Path CONFIG = Path.of("/cfg");

    @AfterEach
    void nothingInstalled() {
        UserLanguages.install(List.of());
    }

    private static UserLanguages.Parsed parse(String json) {
        return UserLanguages.parse(json, CONFIG, LanguageRegistry.builtInNames(), p -> "source.zig");
    }

    private static UserLanguages.Language zig() {
        UserLanguages.Parsed parsed = parse("""
                {
                  // comments and trailing commas, as VS Code allows
                  "languages": [{
                    "id": "zig", "name": "Zig", "grammar": "grammars/zig.tmLanguage.json",
                    "extensions": [".ZIG", "zon"], "fileNames": ["build.zig.zon"],
                    "lineComment": "//", "blockComment": ["/*", "*/"],
                  }]
                }
                """);
        assertEquals(List.of(), parsed.problems());
        return parsed.languages().getFirst();
    }

    @Test
    void anEntryNamesItsGrammarExtensionsAndComments() {
        UserLanguages.Language zig = zig();
        assertEquals("zig", zig.id());
        assertEquals("Zig", zig.name());
        assertEquals(Path.of("/cfg/grammars/zig.tmLanguage.json"), zig.grammar());
        assertEquals("source.zig", zig.scopeName());
        assertEquals(List.of("zig", "zon"), zig.extensions(), "lower case, no dot");
        assertEquals(List.of("build.zig.zon"), zig.fileNames());
        assertEquals(UserLanguages.Indentation.BRACES, zig.indentation(), "the default");
        assertTrue(zig.hasGrammar());
        UserLanguages.install(List.of(zig));
        assertEquals("Zig", LanguageNames.display("zig"), "the status bar shows its name");
        UserLanguages.install(List.of(new UserLanguages.Language(
                "odin",
                "ODIN lang",
                zig.grammar(),
                "source.odin",
                List.of(),
                List.of(),
                null,
                null,
                null,
                UserLanguages.Indentation.NONE)));
        assertEquals("ODIN lang", LanguageNames.display("odin"));
    }

    /**
     * The grammars are kept in the order installed: of two with one scope the first is the one the highlighter loads,
     * the same on every run (release review 2026-12-07, EDIT-5).
     */
    @Test
    void theGrammarsKeepTheirOrder() {
        List<UserLanguages.Language> languages = new java.util.ArrayList<>();
        for (int i = 0; i < 24; i++) {
            languages.add(new UserLanguages.Language(
                    "lang" + i,
                    "Lang " + i,
                    Path.of("/cfg/grammars/lang" + i + ".json"),
                    "source.lang" + (i % 2),
                    List.of(),
                    List.of(),
                    null,
                    null,
                    null,
                    UserLanguages.Indentation.NONE));
        }
        UserLanguages.install(languages);
        assertEquals(
                languages.stream().map(UserLanguages.Language::id).toList(),
                UserLanguages.withGrammars().stream()
                        .map(UserLanguages.Language::id)
                        .toList());
    }

    @Test
    void entriesThatCannotBeUsedAreRefusedWithTheReason() {
        UserLanguages.Parsed parsed = parse("""
                [
                  {"id": "Zig", "grammar": "g.json"},
                  {"id": "java", "grammar": "g.json"},
                  {"id": "nim"},
                  {"id": "odin", "grammar": "g.json", "indentation": "tabs"},
                  {"id": "gleam", "grammar": "g.json"},
                  {"id": "gleam", "grammar": "g.json"}
                ]
                """);
        assertEquals(
                List.of("gleam"),
                parsed.languages().stream().map(UserLanguages.Language::id).toList());
        assertEquals(5, parsed.problems().size(), parsed.problems().toString());
        assertTrue(
                parsed.problems().get(1).contains("Editora's own"),
                parsed.problems().get(1));
    }

    @Test
    void aBrokenFileSaysWhyAndAddsNothing() {
        UserLanguages.Parsed parsed = parse("{ \"languages\": [ ");
        assertTrue(parsed.languages().isEmpty());
        assertTrue(
                parsed.problems().getFirst().startsWith(UserLanguages.FILE_NAME),
                parsed.problems().toString());
        assertTrue(parse("").problems().isEmpty(), "an empty file is no languages");
    }

    @Test
    void anEntryWithoutAGrammarAddsNamesToALanguage() {
        UserLanguages.Parsed parsed =
                parse("{\"languages\": [{\"id\": \"groovy\", \"fileNames\": [\"Jenkinsfile\"]}]}");
        assertEquals(List.of(), parsed.problems());
        UserLanguages.install(parsed.languages());
        assertEquals("groovy", LanguageRegistry.forFileName("/repo/Jenkinsfile"));
        assertNull(UserLanguages.byId("groovy"), "an association is not a language of the user's");
    }

    @Test
    void theUsersNamesWinOverEditorasOwn() {
        UserLanguages.install(List.of(zig()));
        assertEquals("zig", LanguageRegistry.forFileName("/src/main.ZIG"));
        assertEquals("zig", LanguageRegistry.forFileName("build.zig.zon"), "the whole name before the extension");
        UserLanguages.Parsed nginx =
                parse("[{\"id\": \"nginx\", \"grammar\": \"n.json\", \"extensions\": [\"conf\"]}]");
        UserLanguages.install(nginx.languages());
        assertEquals("nginx", LanguageRegistry.forFileName("/etc/nginx/site.conf"), "was INI");
        assertTrue(LanguageRegistry.names().contains("nginx"));
        UserLanguages.install(List.of());
        assertEquals("ini", LanguageRegistry.forFileName("/etc/nginx/site.conf"), "and back");
    }

    @Test
    void aDroppedGrammarIsALanguageByItsOwnHeader() {
        UserLanguages.GrammarHeader header = UserLanguages.header("""
                {"name": "Odin", "scopeName": "source.odin", "fileTypes": ["odin", "Odinfile.x"], "patterns": []}
                """);
        assertNotNull(header);
        UserLanguages.Language odin =
                UserLanguages.fromGrammar(Path.of("/cfg/grammars/odin.json"), header, LanguageRegistry.builtInNames());
        assertNotNull(odin);
        assertEquals("odin", odin.id());
        assertEquals("Odin", odin.name());
        assertEquals(List.of("odin"), odin.extensions());
        assertEquals(List.of("Odinfile.x"), odin.fileNames());
        assertNull(UserLanguages.header("{\"patterns\": []}"), "no scopeName: not a grammar");
        UserLanguages.GrammarHeader java =
                UserLanguages.header("{\"scopeName\": \"source.java\", \"fileTypes\": [\"j\"]}");
        assertNotNull(java);
        assertNull(UserLanguages.fromGrammar(Path.of("j.json"), java, LanguageRegistry.builtInNames()), "Editora's");
    }

    @Test
    void loadReadsTheFileAndTheGrammarsNoEntryNames(@TempDir Path config) throws Exception {
        Path grammars = Files.createDirectories(config.resolve(UserLanguages.GRAMMAR_DIR));
        Files.writeString(
                grammars.resolve("zig.tmLanguage.json"), "{\"scopeName\": \"source.zig\", \"fileTypes\": [\"zig\"]}");
        Files.writeString(
                grammars.resolve("odin.tmLanguage.json"),
                "{\"scopeName\": \"source.odin\", \"fileTypes\": [\"odin\"]}");
        Files.writeString(config.resolve(UserLanguages.FILE_NAME), """
                {"languages": [
                  {"id": "zig", "grammar": "grammars/zig.tmLanguage.json", "extensions": ["zig"], "lineComment": "//"},
                  {"id": "nope", "grammar": "grammars/missing.json", "scopeName": "source.nope", "extensions": ["nope"]}
                ]}
                """);
        UserLanguages.Parsed loaded = UserLanguages.load(config, LanguageRegistry.builtInNames());
        assertEquals(
                Set.of("zig", "nope", "odin"),
                Set.copyOf(loaded.languages().stream()
                        .map(UserLanguages.Language::id)
                        .toList()));
        assertEquals("source.zig", loaded.languages().getFirst().scopeName(), "read from the grammar");
        assertEquals(1, loaded.problems().size(), loaded.problems().toString());
        assertTrue(
                loaded.problems().getFirst().contains("no grammar file"),
                loaded.problems().toString());
    }

    @Test
    void commentsIndentationAndFoldsFollowTheEntry() {
        UserLanguages.Parsed parsed = parse("""
                [{"id": "zig", "grammar": "z.json", "extensions": ["zig"], "lineComment": "//", "blockComment": ["/*", "*/"]},
                 {"id": "nimish", "grammar": "n.json", "extensions": ["nimish"], "lineComment": "#", "indentation": "indent"},
                 {"id": "flat", "grammar": "f.json", "extensions": ["flat"], "indentation": "none"}]
                """);
        UserLanguages.install(parsed.languages());
        Commenter.CommentStyle zig = Commenter.styleFor("zig");
        assertEquals("//", zig.line());
        assertEquals("/*", zig.blockStart());
        assertEquals("#", Commenter.styleFor("nimish").line());
        assertEquals(Indenter.Style.BRACES, Indenter.styleFor("zig"));
        assertEquals(Indenter.Style.PLAIN, Indenter.styleFor("nimish"));

        assertEquals(
                1,
                FoldRegions.detect("fn main() {\n    run();\n    stop();\n}\n", "zig")
                        .size());
        // by indentation: each header folds the lines indented under it, the blank line between them included
        assertEquals(
                List.of(new FoldRegions.Region(0, 4), new FoldRegions.Region(5, 6)),
                FoldRegions.detect("proc a =\n  b()\n\n  c()\n  d()\nproc e =\n  f()\n", "nimish"));
        // a brace in a # comment is no fold of a brace language whose comments start with #
        List<UserLanguages.Language> withHashy = new java.util.ArrayList<>(parsed.languages());
        withHashy.addAll(parse("""
                [{"id": "hashy", "grammar": "h.json", "extensions": ["hashy"], "lineComment": "#"}]
                """).languages());
        UserLanguages.install(withHashy);
        assertEquals(List.of(new FoldRegions.Region(0, 4)), FoldRegions.detect("a {\n  # }\n  b\n  c\n}\n", "hashy"));
        assertTrue(FoldRegions.detect("a {\n b\n c\n}\n", "flat").isEmpty());
        assertTrue(FoldRegions.detect("a {\n b\n c\n}\n", "unknown").isEmpty(), "nothing for another language");
        assertEquals(Indenter.Style.PLAIN, Indenter.styleFor("unknown"));
        assertFalse(Commenter.styleFor("unknown").hasLine());
    }

    /** Every language {@link ConfigFileType#resolve} returns is in its {@code LANGUAGES}, which a user's may not take. */
    @Test
    void configFileTypeListsEveryLanguageItReturns() throws Exception {
        String source = Files.readString(Path.of("src/main/java/com/editora/text/ConfigFileType.java"));
        String body = source.substring(source.indexOf("public static @Nullable String resolve("));
        Set<String> returned = new TreeSet<>();
        Matcher m = Pattern.compile("return \"([a-z0-9-]+)\"").matcher(body);
        while (m.find()) {
            returned.add(m.group(1));
        }
        assertFalse(returned.isEmpty());
        assertEquals(returned, new TreeSet<>(ConfigFileType.LANGUAGES));
        assertTrue(LanguageRegistry.builtInNames().containsAll(returned));
    }
}

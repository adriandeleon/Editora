package com.editora.ui;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import com.editora.command.KeyRules;
import com.editora.editor.EditorBuffer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static com.editora.i18n.Messages.tr;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The key rules file: opened with an explanation, in force when saved, and asked about the file in front. */
@Tag("fx")
class KeyRulesFileFxTest {

    @BeforeAll
    static void boot() throws Exception {
        FxTestSupport.bootToolkit();
    }

    @AfterEach
    void noRules(@TempDir Path empty) throws Exception {
        load(empty, new CopyOnWriteArrayList<>()); // the rules are shared by every window: leave none behind
        FxTestSupport.awaitFxCondition(() -> KeyRulesFile.active().isEmpty(), "no rules");
    }

    private static KeyRulesFile load(Path config, List<String> said) throws Exception {
        KeyRulesFile rules = new KeyRulesFile(config, said::add, said::add);
        FxTestSupport.runOnFx(() -> rules.load(true));
        return rules;
    }

    @Test
    void theFileStartsWithAnExplanationThatIsAValidEmptyList(@TempDir Path config) throws Exception {
        List<String> said = new CopyOnWriteArrayList<>();
        List<Path> opened = new CopyOnWriteArrayList<>();
        KeyRulesFile rules = new KeyRulesFile(config, said::add, said::add);
        FxTestSupport.runOnFx(() -> rules.edit(opened::add));
        FxTestSupport.awaitFxCondition(() -> !opened.isEmpty(), "the file opened");
        Path file = config.resolve(KeyRulesFile.NAME);
        assertEquals(List.of(file), opened);
        KeyRules.Parsed parsed = KeyRules.parse(Files.readString(file));
        assertTrue(parsed.rules().isEmpty() && parsed.problems().isEmpty());

        Files.writeString(file, "[]");
        FxTestSupport.runOnFx(() -> rules.edit(opened::add));
        FxTestSupport.awaitFxCondition(() -> opened.size() == 2, "the file opened again");
        assertEquals("[]", Files.readString(file), "what is in it stays");
    }

    @Test
    void savingItPutsItsRulesInForceAndNamesTheOnesLeftOut(@TempDir Path config) throws Exception {
        List<String> said = new CopyOnWriteArrayList<>();
        Path file = config.resolve(KeyRulesFile.NAME);
        KeyRulesFile rules = new KeyRulesFile(config, said::add, said::add);
        Files.writeString(file, "[{\"key\": \"C-t\", \"when\": \"language == python\", \"command\": \"a\"}]");
        FxTestSupport.runOnFx(() -> rules.fileSaved(config.resolve("other.json")));
        FxTestSupport.runOnFx(() -> rules.fileSaved(file));
        FxTestSupport.awaitFxCondition(() -> !said.isEmpty(), "the rules in force");
        assertEquals(List.of(tr("status.keyRules.loaded", KeyRulesFile.NAME)), said);

        FxTestSupport.runOnFx(() -> {
            EditorBuffer buffer = new EditorBuffer();
            buffer.setLanguageOverride("python");
            assertEquals("a", KeyRulesFile.active().commandFor("C-t", KeyRulesFile.facts(buffer, () -> false)));
            assertEquals(null, KeyRulesFile.active().commandFor("C-t", KeyRulesFile.facts(null, () -> false)));
        });

        Files.writeString(file, "[{\"key\": \"C-t\", \"when\": \"selecton\", \"command\": \"a\"}]");
        FxTestSupport.runOnFx(() -> rules.fileSaved(file));
        FxTestSupport.awaitFxCondition(() -> said.size() == 2, "the problem");
        assertEquals(tr("status.keyRules.problems", KeyRulesFile.NAME, "1: selecton"), said.get(1));
    }

    @Test
    void theFactsAreThoseOfTheFileInFront() throws Exception {
        FxTestSupport.runOnFx(() -> {
            EditorBuffer buffer = new EditorBuffer();
            buffer.getArea().replaceText("one two");
            assertEquals("false", KeyRulesFile.facts(buffer, () -> true).apply("selection"));
            buffer.getArea().selectRange(0, 3);
            assertEquals("true", KeyRulesFile.facts(buffer, () -> true).apply("selection"));
            assertEquals("false", KeyRulesFile.facts(buffer, () -> true).apply("multipleCursors"));
            assertEquals("true", KeyRulesFile.facts(buffer, () -> true).apply("debugging"));
            assertEquals("false", KeyRulesFile.facts(null, () -> false).apply("readOnly"));
        });
    }

    @Test
    void aWindowReadsTheRulesFileOfItsConfigFolder() throws Exception {
        try (AsyncTestScope async = new AsyncTestScope()) {
            FxWindowFixture fx = async.own(FxWindowFixture.create());
            Path file = fx.shared.getConfigDir().resolve(KeyRulesFile.NAME);
            Files.writeString(file, "[{\"key\": \"C-t\", \"command\": \"a\"}]");
            FxTestSupport.runOnFx(() -> fx.controller.keyRules.fileSaved(file));
            FxTestSupport.awaitFxCondition(() -> !KeyRulesFile.active().isEmpty(), "the window's rules");
        }
    }
}

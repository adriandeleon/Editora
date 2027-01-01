package com.editora.command;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Key rules: conditions, the rules file, and what the dispatcher does with them. */
class KeyRulesTest {

    private final Map<String, String> here =
            new HashMap<>(Map.of("language", "python", "file", "Main.test.py", "selection", "true"));
    private final Function<String, String> facts = name -> here.getOrDefault(name, "false");

    @ParameterizedTest
    @CsvSource(
            delimiter = ';',
            quoteCharacter = '"',
            value = {
                "language == python; true",
                "language == Python; true",
                "language != python; false",
                "language == 'java'; false",
                "file == *.test.py; true",
                "file == '*.py'; true",
                "file == *.p; false",
                "file == Main?test.*; true",
                "selection; true",
                "!selection; false",
                "readOnly || selection; true",
                "readOnly && selection || selection; true",
                "selection || readOnly && readOnly; true",
                "(selection || readOnly) && readOnly; false",
                "!(readOnly || debugging); true",
                "language==python&&!readOnly; true"
            })
    void aConditionIsReadAsWritten(String condition, boolean holds) {
        assertEquals(holds, KeyCondition.parse(condition).holds(facts), condition);
    }

    @Test
    void noConditionAlwaysHolds() {
        assertTrue(KeyCondition.parse(" ").holds(facts));
        assertTrue(KeyCondition.parse(null).holds(facts));
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "selecton",
                "language ==",
                "(selection",
                "selection)",
                "selection readOnly",
                "&& selection",
                "language = java",
                "language == &&",
                "file == 'a",
                "!"
            })
    void aConditionWithAMistakeIsRefused(String condition) {
        assertThrows(IllegalArgumentException.class, () -> KeyCondition.parse(condition));
    }

    @Test
    void theLastRuleThatFitsWinsAndABadRuleIsLeftOutByNumber() {
        KeyRules.Parsed parsed = KeyRules.parse("""
                // mine
                [
                  {"key": "C-c  C-c", "command": "a"},
                  {"key": "C-c C-c", "when": "language == python", "command": "b"},
                  {"key": "C-c C-c", "when": "readOnly", "command": "c"},
                  {"key": "x", "command": "typed"},
                  {"key": "C-t", "when": "selecton", "command": "d"},
                  {"key": "C-t"},
                ]
                """);
        assertEquals("b", parsed.rules().commandFor("C-c C-c", facts));
        here.put("language", "java");
        assertEquals("a", parsed.rules().commandFor("C-c C-c", facts));
        assertNull(parsed.rules().commandFor("C-t", facts));
        assertEquals(List.of("4: key \"x\"", "5: selecton", "6: command"), parsed.problems());
    }

    @ParameterizedTest
    @CsvSource({"C-F12, C-f12", "M-C-x, C-M-x", "S-F4, S-f4", "C-K C-S-Enter, C-k C-S-enter", "C--, C--"})
    void aKeyIsReadHoweverItIsSpelled(String written, String fires) {
        KeyRules.Parsed parsed = KeyRules.parse("[{\"key\": \"" + written + "\", \"command\": \"a\"}]");
        assertEquals(List.of(), parsed.problems());
        assertEquals("a", parsed.rules().commandFor(fires, facts));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "x", "S-a", "space", "C-nokey", "Ctrl+T", "C-x C-nokey"})
    void aKeyThatCannotFireIsReported(String written) {
        KeyRules.Parsed parsed = KeyRules.parse("[{\"key\": \"" + written + "\", \"command\": \"a\"}]");
        assertTrue(parsed.rules().isEmpty());
        assertEquals(List.of("1: key \"" + written + "\""), parsed.problems());
    }

    @Test
    void aFileThatIsNoListHasNoRules() {
        assertTrue(KeyRules.parse("").problems().isEmpty());
        for (String bad : List.of("{}", "[", "[{\"key\" \"C-c\"}]")) {
            KeyRules.Parsed parsed = KeyRules.parse(bad);
            assertTrue(parsed.rules().isEmpty(), bad);
            assertEquals(1, parsed.problems().size(), bad);
        }
    }

    @Test
    void theDispatcherAsksTheRulesAsEachKeyIsPressed() {
        KeymapManager km = new KeymapManager();
        km.loadNamed("emacs", false);
        km.applyOverrides(Map.of("C-t", "stock", "C-q", "stock"));
        List<String> ran = new ArrayList<>();
        CommandRegistry registry = new CommandRegistry();
        for (String id : List.of("stock", "py", "deep")) {
            registry.register(Command.of(id, () -> ran.add(id)));
        }
        KeyRules rules = KeyRules.parse("""
                [{"key": "C-t", "when": "language == python", "command": "py"},
                 {"key": "C-q", "when": "language == python", "command": ""},
                 {"key": "M-f12 C-t", "when": "language == python", "command": "deep"}]
                """).rules();
        KeyDispatcher d = new KeyDispatcher(registry, km, s -> {}, false);
        d.setRules(() -> rules, () -> facts);

        d.handle(press(KeyCode.T, true, false));
        KeyEvent unbound = press(KeyCode.Q, true, false);
        d.handle(unbound);
        d.handle(press(KeyCode.F12, false, true));
        d.handle(press(KeyCode.T, true, false));
        assertEquals(List.of("py", "deep"), ran);
        assertFalse(unbound.isConsumed(), "a key with no command goes on to what is focused");

        here.put("language", "java");
        d.handle(press(KeyCode.T, true, false));
        d.handle(press(KeyCode.Q, true, false));
        d.handle(press(KeyCode.F12, false, true)); // no rule holds: not a prefix here
        d.handle(press(KeyCode.T, true, false));
        assertEquals(List.of("py", "deep", "stock", "stock", "stock"), ran);
    }

    @Test
    void theListOfNextKeysFollowsTheRules() {
        KeyRules rules = KeyRules.parse("""
                [{"key": "C-x z", "when": "selection", "command": "mine"},
                 {"key": "C-x a", "when": "readOnly", "command": "never"}]
                """).rules();
        assertEquals(
                Map.of("C-x z", "mine", "C-x a", "stock"),
                rules.over(Map.of("C-x z", "stock", "C-x a", "stock"), facts));
    }

    private static KeyEvent press(KeyCode code, boolean ctrl, boolean alt) {
        return new KeyEvent(KeyEvent.KEY_PRESSED, "", "", code, false, ctrl, alt, false);
    }
}

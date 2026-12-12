package com.editora.ui;

import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Branch names by day and as typed (ADE UI/UX review 2026-12-11, W11): a non-Latin task's date and short id, the same
 * for the same text, and a typed or read-back name left as the user (or an older Editora) made it.
 */
class AgentWorktreesNamingTest {

    private final Path root = Path.of("/work/shop").toAbsolutePath();

    @Test
    void aNonLatinTaskIsNamedByTheDayAndTheSameTextGetsTheSameName() {
        // Regression (ADE UI/UX review 2026-12-11, W11): Russian, Chinese and Hindi prompts all named agent/chat.
        LocalDate day = LocalDate.of(2026, 12, 11);
        String ru = AgentWorktrees.name("Исправь ошибку в парсере", day);
        String zh = AgentWorktrees.name("修复解析器中的错误", day);
        String hi = AgentWorktrees.name("पार्सर की त्रुटि ठीक करें", day);
        for (String name : List.of(ru, zh, hi)) {
            assertTrue(name.matches("2026-12-11-[0-9a-f]{4}"), name);
        }
        assertEquals(3, Set.of(ru, zh, hi).size(), "three prompts, three names");
        assertEquals(ru, AgentWorktrees.name("Исправь ошибку в парсере", day), "the same prompt, the same name");
        assertEquals(
                "npe", AgentWorktrees.name("Исправь NPE в парсере", day), "ASCII words are kept when there are some");
        assertEquals(ru, AgentWorktrees.typed(ru, day), "a date name read back is the same name");
    }

    @Test
    void aTypedNameKeepsItsWordsAndANameReadBackIsUnchanged() {
        LocalDate day = LocalDate.of(2026, 12, 11);
        assertEquals("my-fix-for-the", AgentWorktrees.typed(" My fix for the ", day), "the user's words stay");
        assertTrue(AgentWorktrees.typed("ветка", day).startsWith("2026-12-11-"));
        assertEquals("chat", AgentWorktrees.typed("", day));
        for (String old : List.of("trim-the-spaces-in-the", "plan-the-cart-work-planask", "fix-the-parser-s-npe")) {
            assertEquals(old, AgentWorktrees.typed(old, day), "an existing branch's folder is found again");
        }
        assertEquals(
                Path.of("/work/shop-agent-trim-the-spaces-in-the").toAbsolutePath(),
                AgentWorktrees.placeNamed(root, "trim-the-spaces-in-the", p -> false)
                        .folder());
    }
}

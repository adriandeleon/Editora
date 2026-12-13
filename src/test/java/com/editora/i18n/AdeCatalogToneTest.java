package com.editora.i18n;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.regex.Pattern;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * The ADE's strings keep the register the catalogs moved to on master (0.31.0): German addresses the user as "Sie",
 * and Portuguese is Brazilian ("arquivo", not "ficheiro"). The ADE's strings were written before that move, and the
 * master readiness review (docs/ade-master-readiness-2026-12-11.md) found "Wartet auf dich" and "ficheiro" among them.
 * A prompt Editora sends to the agent on the user's behalf (a key ending in {@code Prompt}, or {@code .agent.}) speaks
 * to the agent, not to the user, and is left out.
 */
@Tag("guard")
class AdeCatalogToneTest {

    private static final Pattern ADE_KEY =
            Pattern.compile("^(ade|command\\.ade|menutitle\\.ade|settings\\.startWith|settings\\.ade)[.A-Za-z_]*");

    private static final Pattern TO_THE_AGENT = Pattern.compile(".*(Prompt|\\.agent\\..*)$");

    private static Properties catalog(String suffix) throws Exception {
        Properties p = new Properties();
        try (InputStream in = Messages.class.getResourceAsStream("messages" + suffix + ".properties")) {
            p.load(new InputStreamReader(in, StandardCharsets.UTF_8));
        }
        return p;
    }

    private static List<String> matching(Properties p, Pattern wrong) {
        List<String> out = new ArrayList<>();
        for (String key : p.stringPropertyNames()) {
            if (ADE_KEY.matcher(key).matches()
                    && !TO_THE_AGENT.matcher(key).matches()
                    && wrong.matcher(p.getProperty(key)).find()) {
                out.add(key + "=" + p.getProperty(key));
            }
        }
        out.sort(null);
        return out;
    }

    @Test
    void germanAdeStringsSaySie() throws Exception {
        Pattern du = Pattern.compile(
                "\\b(du|dich|dir|dein|deine|deinen|deinem|deiner|sieh|versuche|wähle|drücke|setze|speichere)\\b");
        assertEquals(List.of(), matching(catalog("_de"), du));
    }

    @Test
    void portugueseAdeStringsAreBrazilian() throws Exception {
        Pattern european = Pattern.compile("(?i)(\\b(ficheiros?|ecrã|utilizador(es)?|fornecedor(es)?)\\b|«)");
        assertEquals(List.of(), matching(catalog("_pt"), european));
    }

    /** Every key only the ADE shows: its own strings, its commands, its panes' commands and its menu titles. */
    private static final Pattern ADE_ONLY_KEY = Pattern.compile(
            "^(ade|command\\.ade|command\\.tool\\.ade|menutitle\\.ade|menutitle\\.tool\\.ade)[.A-Za-z_0-9]*");

    /**
     * Each catalog's word for "chat", as its ADE strings used it before the sweep. Chinese 对话 also makes "dialog"
     * (对话框), "transcript" (对话记录) and the agent's "conversation" (对话历史: what Rewind and a forked side session
     * take along), which are not a chat; Russian чат is matched at a word's start only, so "начать" (to start) is no
     * hit.
     */
    private static final Map<String, Pattern> CHAT = Map.ofEntries(
            Map.entry("", word("\\bchats?\\b")),
            Map.entry("_de", word("\\bchats?\\b")),
            Map.entry("_es", word("\\bchats?\\b")),
            Map.entry("_fr", word("\\b(chats?|discussions?)\\b")),
            Map.entry("_hi", word("चैट")),
            Map.entry("_it", word("\\bchat\\b")),
            Map.entry("_nl", word("\\bchats?\\b")),
            Map.entry("_pl", word("\\bczat")),
            Map.entry("_pt", word("\\bchats?\\b")),
            Map.entry("_ru", word("(?<![а-яё])чат")),
            Map.entry("_zh", word("聊天|对话(?!框|记录|历史)")));

    private static Pattern word(String regex) {
        return Pattern.compile(regex, Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CHARACTER_CLASS);
    }

    /**
     * The ADE calls an agent conversation a session, in every language (ADE UI/UX review 2026-12-11, W2, decision 2):
     * its sidebar, header, menus and dialogs said session while its panes and side-session strings said chat. The
     * IDE's Agent panel keeps its own word; its keys are not the ADE's.
     */
    @Test
    void adeStringsSaySessionNotChat() throws Exception {
        List<String> found = new ArrayList<>();
        for (Map.Entry<String, Pattern> e : CHAT.entrySet()) {
            Properties p = catalog(e.getKey());
            for (String key : p.stringPropertyNames()) {
                if (ADE_ONLY_KEY.matcher(key).matches()
                        && e.getValue().matcher(p.getProperty(key)).find()) {
                    found.add("messages" + e.getKey() + ": " + key + "=" + p.getProperty(key));
                }
            }
        }
        found.sort(null);
        assertEquals(List.of(), found);
    }

    /**
     * The IDE's agent commands the ADE's Session menu lists each have the ADE's own title, in every catalog, so the
     * menu and the palette (which takes the same titles) name them alike: New Session was the one row left on the
     * IDE's "Agent: …" title (ADE UI/UX review 2026-12-11, W1).
     */
    @Test
    void theSessionMenusAgentCommandsHaveTheAdesOwnTitles() throws Exception {
        List<String> missing = new ArrayList<>();
        for (String suffix : CHAT.keySet()) {
            Properties p = catalog(suffix);
            for (String id : List.of("newSession", "previousChat", "nextChat", "focusChat", "stop", "selectMode")) {
                String title = p.getProperty("ade.menutitle.agent." + id);
                if (title == null || title.contains(":")) {
                    missing.add("messages" + suffix + ": ade.menutitle.agent." + id + "=" + title);
                }
            }
        }
        missing.sort(null);
        assertEquals(List.of(), missing);
    }

    /**
     * The earlier task lists live in the Plan pane now (F6, W19), so their Copy command carries the Plan pane's prefix,
     * not the old Tasks pane's, in every catalog (ADE UI/UX review 2026-12-11, W1).
     */
    @Test
    void theTaskListCopyCommandIsThePlanPanes() throws Exception {
        List<String> wrong = new ArrayList<>();
        for (String suffix : CHAT.keySet()) {
            Properties p = catalog(suffix);
            String plan = p.getProperty("command.ade.plan.copyPlan");
            String copy = p.getProperty("command.ade.tasks.copyList");
            String prefix = plan.substring(0, plan.indexOf(':') + 1);
            if (!copy.startsWith(prefix)) {
                wrong.add("messages" + suffix + ": " + copy + " (the Plan pane's prefix is " + prefix + ")");
            }
        }
        wrong.sort(null);
        assertEquals(List.of(), wrong);
    }
}

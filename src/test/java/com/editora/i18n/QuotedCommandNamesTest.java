package com.editora.i18n;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * A message that tells the user to run a command quotes it by its name: in every language, the name that language
 * gives the command, so it can be found in the palette. Translations drifted — "Riavvia i server di linguaggio"
 * for a command called "Riavvia i language server", "Debug-Log" for the window called "Anwendungsprotokoll"
 * (LSP/DAP review 2026-12-06, U16). The English message decides which command is meant: a quoted name there that is
 * a command's title (without its "LSP:"-style group) is looked for, translated, in the same message of each language.
 */
class QuotedCommandNamesTest {

    private static final Pattern QUOTED = Pattern.compile("[“\"«„]\\s?([^”\"»“]{3,80}?)\\s?[”\"»“]");

    private static Properties load(String suffix) throws IOException {
        Properties p = new Properties();
        try (InputStream in = QuotedCommandNamesTest.class.getResourceAsStream(
                "/com/editora/i18n/messages" + suffix + ".properties")) {
            p.load(new InputStreamReader(in, StandardCharsets.UTF_8));
        }
        return p;
    }

    /** A command's title without its group ("LSP: Restart Server…" → "Restart Server…"). */
    static String bareTitle(String title) {
        int colon = title.indexOf(':');
        return colon > 0 && colon < 30 ? title.substring(colon + 1).strip() : title.strip();
    }

    @Test
    void aQuotedCommandIsNamedAsThatLanguageNamesIt() throws IOException {
        Properties english = load("");
        Map<String, String> commandByTitle = new HashMap<>();
        for (String key : english.stringPropertyNames()) {
            if (key.startsWith("command.") && !key.endsWith(".desc")) {
                commandByTitle.putIfAbsent(bareTitle(english.getProperty(key)), key);
            }
        }
        Map<String, String> commandOfMessage = new HashMap<>(); // message key → the command it quotes
        for (String key : english.stringPropertyNames()) {
            if (key.startsWith("command.")) {
                continue;
            }
            Matcher m = QUOTED.matcher(english.getProperty(key));
            while (m.find()) {
                String command = commandByTitle.get(m.group(1).strip());
                if (command != null) {
                    commandOfMessage.put(key, command);
                }
            }
        }
        List<String> wrong = new ArrayList<>();
        for (String suffix : Catalogs.SUFFIXES) {
            if (suffix.isEmpty()) {
                continue;
            }
            Properties bundle = load(suffix);
            commandOfMessage.forEach((key, command) -> {
                String message = bundle.getProperty(key);
                String title = bundle.getProperty(command);
                if (message != null && title != null && !message.contains(bareTitle(title))) {
                    wrong.add("messages" + suffix + " " + key + " should name “" + bareTitle(title) + "”");
                }
            });
        }
        wrong.sort(null);
        assertEquals(List.of(), wrong);
    }
}

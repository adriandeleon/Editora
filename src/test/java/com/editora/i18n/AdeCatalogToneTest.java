package com.editora.i18n;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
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
}

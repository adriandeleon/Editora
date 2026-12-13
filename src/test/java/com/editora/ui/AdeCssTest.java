package com.editora.ui;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The ADE's stylesheet (docs/ade-ui-design.md, "Visual system"): every {@code .ade-} rule lives in {@code ade.css},
 * none in {@code app.css}, and {@code ade.css} colours only by the theme's looked-up colours, so every bundled theme
 * (Editora light and dark, Primer, High contrast, …) draws the ADE.
 */
@Tag("guard")
class AdeCssTest {

    private static String read(String name) throws IOException {
        try (InputStream in = AdeCssTest.class.getResourceAsStream("/com/editora/styles/" + name)) {
            assertNotNull(in, name + " is bundled");
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    /** The selectors of {@code css}, comments taken out. */
    static List<String> selectors(String css) {
        String plain = css.replaceAll("(?s)/\\*.*?\\*/", "");
        List<String> out = new ArrayList<>();
        Matcher rule = Pattern.compile("([^{}]+)\\{[^{}]*}").matcher(plain);
        while (rule.find()) {
            for (String s : rule.group(1).split(",")) {
                out.add(s.strip());
            }
        }
        return out;
    }

    @Test
    void everyAdeRuleIsInAdeCssAndNoneInAppCss() throws IOException {
        List<String> inApp = selectors(read("app.css")).stream()
                .filter(s -> s.contains(".ade-"))
                .toList();
        assertEquals(List.of(), inApp, "ADE rules left in app.css");
        List<String> own = selectors(read("ade.css"));
        assertTrue(own.size() > 300, "ade.css holds the ADE's rules: " + own.size());
        List<String> stray = own.stream().filter(s -> !s.contains(".ade-")).toList();
        assertEquals(List.of(), stray, "ade.css holds only rules scoped to an .ade- class");
    }

    @Test
    void adeCssHasNoFixedColour() throws IOException {
        String css = read("ade.css").replaceAll("(?s)/\\*.*?\\*/", "");
        Matcher fixed = Pattern.compile("#[0-9a-fA-F]{3,8}\\b|\\b(?:rgba?|hsba?)\\s*\\(")
                .matcher(css);
        List<String> found = new ArrayList<>();
        while (fixed.find()) {
            found.add(fixed.group());
        }
        assertEquals(List.of(), found, "ade.css colours only by -color-* and the state tokens");
    }

    @Test
    void theAdeSheetsAreAppCssThenAdeCss() {
        List<String> sheets = AdeChrome.sheets();
        assertEquals(2, sheets.size());
        assertTrue(sheets.get(0).endsWith("/styles/app.css"), sheets.toString());
        assertTrue(sheets.get(1).endsWith("/styles/ade.css"), sheets.toString());
    }
}

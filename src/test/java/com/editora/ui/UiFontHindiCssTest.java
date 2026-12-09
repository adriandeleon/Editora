package com.editora.ui;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A Hindi interface draws no text in Inter: Inter has no Devanagari, and JavaFX's fallback drew bold Devanagari as
 * garbage. ui-font-hi.css re-points every stylesheet rule that names Inter, under {@code .root} so it wins whatever
 * the order of the sheets; a new rule that names Inter without a twin there would bring the garbage back.
 */
class UiFontHindiCssTest {

    private static final Path STYLES = Path.of("src/main/resources/com/editora/styles");

    private static final Pattern RULE = Pattern.compile("([^{}]+)\\{([^{}]*)}");

    private static final Pattern NAMES_INTER = Pattern.compile("-fx-font-family\\s*:[^;]*\\bInter\\b");

    /** Sheets that are not the JavaFX interface's: the font sheets themselves and the HTML export's CSS. */
    private static final List<String> NOT_INTERFACE = List.of("ui-font.css", "ui-font-hi.css", "markdown-export.css");

    @Test
    void everyRuleThatNamesInterHasAHindiTwin() throws IOException {
        String hindi = uncommented(Files.readString(STYLES.resolve("ui-font-hi.css")));
        List<String> twins = selectors(hindi);
        List<String> missing = new ArrayList<>();
        try (Stream<Path> sheets = Files.list(STYLES)) {
            for (Path sheet :
                    sheets.filter(p -> p.toString().endsWith(".css")).sorted().toList()) {
                if (NOT_INTERFACE.contains(sheet.getFileName().toString())) {
                    continue;
                }
                Matcher m = RULE.matcher(uncommented(Files.readString(sheet)));
                while (m.find()) {
                    if (!NAMES_INTER.matcher(m.group(2)).find()) {
                        continue;
                    }
                    for (String selector : m.group(1).split(",")) {
                        String twin =
                                ".root " + String.join(" ", selector.strip().split("\\s+"));
                        if (!twins.contains(twin)) {
                            missing.add(sheet.getFileName() + ": " + twin);
                        }
                    }
                }
            }
        }
        assertEquals(List.of(), missing, "add these selectors to styles/ui-font-hi.css");
        assertTrue(twins.contains(".root"), "ui-font-hi.css sets the root family");
        assertTrue(hindi.contains("\"" + Fonts.DEVANAGARI_UI + "\""), "ui-font-hi.css names " + Fonts.DEVANAGARI_UI);
        assertTrue(!NAMES_INTER.matcher(hindi).find(), "ui-font-hi.css must not name Inter");
    }

    private static List<String> selectors(String css) {
        List<String> out = new ArrayList<>();
        Matcher m = RULE.matcher(css);
        while (m.find()) {
            for (String selector : m.group(1).split(",")) {
                out.add(String.join(" ", selector.strip().split("\\s+")));
            }
        }
        return out;
    }

    private static String uncommented(String css) {
        return css.replaceAll("(?s)/\\*.*?\\*/", "");
    }
}

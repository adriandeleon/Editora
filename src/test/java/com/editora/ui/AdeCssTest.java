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

    /** Each rule of {@code css}, comments taken out: its selector group and its declarations. */
    record Rule(String selector, String body) {}

    static List<Rule> rules(String css) {
        String plain = css.replaceAll("(?s)/\\*.*?\\*/", "");
        List<Rule> out = new ArrayList<>();
        Matcher rule = Pattern.compile("([^{}]+)\\{([^{}]*)}").matcher(plain);
        while (rule.find()) {
            out.add(new Rule(rule.group(1).strip(), rule.group(2)));
        }
        return out;
    }

    /** The values of {@code property} in {@code body}, each as it is written. */
    private static List<String> values(String body, String property) {
        List<String> out = new ArrayList<>();
        Matcher m = Pattern.compile("(?:^|[;\\s])" + Pattern.quote(property) + "\\s*:\\s*([^;]+)")
                .matcher(body);
        while (m.find()) {
            out.add(m.group(1).strip());
        }
        return out;
    }

    /** Spacing on a 4/8 px grid: every pixel padding and spacing is 0, 2 (the half step) or a multiple of 4. */
    @Test
    void spacingIsOnTheFourEightGrid() throws IOException {
        List<String> off = new ArrayList<>();
        for (Rule r : rules(read("ade.css"))) {
            for (String property : List.of("-fx-padding", "-fx-spacing")) {
                for (String value : values(r.body(), property)) {
                    if (value.contains("em")) {
                        continue; // a glyph's own em-sized nudge, which follows its text
                    }
                    for (String n : value.split("\\s+")) {
                        double v = Double.parseDouble(n.replace("px", ""));
                        if (v != 0 && v != 2 && v % 4 != 0) {
                            off.add(r.selector() + " " + property + ": " + value);
                        }
                    }
                }
            }
        }
        assertEquals(List.of(), off, "off the 4/8 px grid");
    }

    /**
     * Radii are 8 px; 4 px only for a key cap (the Go to Session digit, a chord chip); pills are 1em. Two surfaces drawn
     * joined (the decision dock on the composer's field, P3) round their outer corners by 8 px and square the ones where
     * they meet. The composer card (P4) is the one 12 px surface, and the dock joined to it follows it. The prompt's
     * bubble (P2) has a 4 px corner at its bottom end.
     */
    @Test
    void radiiAreEightPixels() throws IOException {
        List<String> off = new ArrayList<>();
        for (Rule r : rules(read("ade.css"))) {
            for (String property : List.of("-fx-background-radius", "-fx-border-radius")) {
                for (String value : values(r.body(), property)) {
                    if (value.endsWith("em") || value.equals("0") || value.equals("8")) {
                        continue;
                    }
                    if (value.matches("[08](\\s+[08]){3}")) {
                        continue; // two surfaces joined (the decision dock on the composer's field): 8 px or square
                    }
                    if (r.selector().contains("ade-prompt") && value.equals("8 8 4 8")) {
                        continue; // the prompt's bubble: its corner at the bottom end is smaller (P2)
                    }
                    boolean composerCard = r.selector().contains("ade-composer-card")
                            || r.selector().contains(".ade-composer .ade-dock");
                    if (composerCard && value.matches("(0|12)(\\s+(0|12)){0,3}")) {
                        continue; // the composer card (P4) has 12 px, and the dock joined to it squares where they meet
                    }
                    boolean keyCap =
                            r.selector().contains("digit") || r.selector().contains("chord-chip");
                    if (!(keyCap && value.equals("4"))) {
                        off.add(r.selector() + " " + property + ": " + value);
                    }
                }
            }
        }
        assertEquals(List.of(), off, "radii other than 8 px (4 px for a key cap)");
    }

    /**
     * Four type sizes, in pixels the UI zoom scales: 12 meta, 13.5 UI, 14.5 transcript body, 15 title. An em size is
     * left only to a glyph mark sized by its row's text (the row's dot, the ready badge, the debug pause mark).
     */
    @Test
    void fontSizesAreOnTheTypeScale() throws IOException {
        List<String> scale = List.of("12px", "13.5px", "14.5px", "15px");
        List<String> off = new ArrayList<>();
        for (Rule r : rules(read("ade.css"))) {
            for (String value : values(r.body(), "-fx-font-size")) {
                boolean glyph = r.selector().contains(".ade-dot")
                        || r.selector().contains("ready-badge")
                        || r.selector().contains("pause-mark");
                if (!scale.contains(value) && !(glyph && value.endsWith("em"))) {
                    off.add(r.selector() + ": " + value);
                }
            }
        }
        assertEquals(List.of(), off, "font sizes off the scale " + scale);
        assertTrue(
                rules(read("ade.css")).stream()
                        .anyMatch(r ->
                                r.selector().equals(".ade-window") && r.body().contains("-fx-font-size: 13.5px")),
                "the window's own size is the UI size");
    }

    /**
     * One surface per region: the window's regions (header, status bar, session header, composer, PR banner, the
     * plan usage at the sidebar's foot) and the lists inside the sidebar and the side pane draw no border line; tone
     * parts them.
     */
    @Test
    void noRegionDrawsABorderLine() throws IOException {
        List<String> regions = List.of(
                ".ade-header",
                ".ade-status-bar",
                ".ade-session-header",
                ".ade-composer",
                ".ade-pr-banner",
                ".ade-plan-usage",
                ".ade-past-header");
        List<String> lined = new ArrayList<>();
        List<Rule> all = rules(read("ade.css"));
        for (Rule r : all) {
            for (String selector : r.selector().split(",")) {
                if (regions.contains(selector.strip()) && r.body().contains("-fx-border-color")) {
                    lined.add(selector.strip());
                }
            }
        }
        assertEquals(List.of(), lined, "regions with a border line");
        for (String list : List.of(".ade-sessions", ".ade-diff-list", ".ade-plan-list", ".ade-files-tree")) {
            assertTrue(
                    all.stream()
                            .anyMatch(r -> List.of(r.selector().split(",")).stream()
                                            .anyMatch(s -> s.strip().equals(list))
                                    && r.body().contains("-fx-border-width: 0")),
                    list + " takes off the list's own border");
        }
    }

    @Test
    void theAdeSheetsAreAppCssThenAdeCss() {
        List<String> sheets = AdeChrome.sheets();
        assertEquals(2, sheets.size());
        assertTrue(sheets.get(0).endsWith("/styles/app.css"), sheets.toString());
        assertTrue(sheets.get(1).endsWith("/styles/ade.css"), sheets.toString());
    }
}

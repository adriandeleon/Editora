package com.editora.ui;

import java.net.URL;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import javafx.application.Application;
import javafx.scene.paint.Color;

import atlantafx.base.theme.CupertinoDark;
import atlantafx.base.theme.CupertinoLight;
import atlantafx.base.theme.Dracula;
import atlantafx.base.theme.NordDark;
import atlantafx.base.theme.NordLight;
import atlantafx.base.theme.PrimerDark;
import atlantafx.base.theme.PrimerLight;
import atlantafx.base.theme.Theme;
import com.editora.editor.UiZoom;
import com.editora.i18n.Messages;
import org.jspecify.annotations.Nullable;

/** Catalog of AtlantaFX themes available in the Settings window. */
public final class Themes {

    /**
     * First-run default: the "Caret & Ink" flagship theme (UI Kit v1). Existing installs keep the
     * theme already written into {@code settings.json} — Jackson persists every modeled field, so
     * only a fresh config dir picks this up. It is also the fallback for an unrecognized theme name.
     */
    public static final String DEFAULT = "Editora Light";

    /**
     * Community themes vendored from the MIT-licensed
     * <a href="https://github.com/dlsc-software-consulting-gmbh/atlantafx-themes">dlsc atlantafx-themes</a>
     * collection: display name -> {css base name (under {@code styles/atlantafx-themes/}), dark flag,
     * base background hex (the theme's {@code -color-bg-default})}. The community ones are all served by
     * the single {@code adaptive} editor theme (see {@link EditorThemes}), whose syntax palette is expressed
     * in the theme's own {@code -color-*} variables; the flagship Editora pair below is authored here and
     * carries its own editor stylesheets. The GitHub colorblind/tritanopia variants are deliberately
     * omitted — their point is carefully distinguishable token colors that the adaptive palette can't
     * honor, and {@code github-light-default} duplicates Primer Light.
     */
    static final Map<String, String[]> BUNDLED = Map.ofEntries(
            // The flagship "Caret & Ink" pair (UI Kit v1) — authored here, not vendored: the palette is
            // derived from branding/editora-icon.svg. Unlike the community themes it pairs with its own
            // editor theme rather than the shared adaptive one (see EditorThemes).
            Map.entry("Editora Light", new String[] {"editora-light", "false", "#ffffff"}),
            Map.entry("Editora Dark", new String[] {"editora-dark", "true", "#1b1e2a"}),
            // The high-contrast pair (ACC-09): the Caret & Ink pair's component rules over a palette of black, white
            // and saturated states at 7:1 or better (StyleContrastTest). Followed while Windows' high-contrast mode
            // is on (SystemTheme), and picked by hand like any theme.
            Map.entry(SystemTheme.HIGH_CONTRAST_LIGHT, new String[] {"high-contrast-light", "false", "#ffffff"}),
            Map.entry(SystemTheme.HIGH_CONTRAST_DARK, new String[] {"high-contrast-dark", "true", "#000000"}),
            Map.entry("Army Light", new String[] {"army-light", "false", "#e8eccc"}),
            Map.entry("Army Dark", new String[] {"army-dark", "true", "#1c2214"}),
            Map.entry("Autumn", new String[] {"autumn", "true", "#304c64"}),
            Map.entry("Blacky", new String[] {"blacky", "true", "#000000"}),
            Map.entry("Blue Light", new String[] {"blue-light", "false", "#ffffff"}),
            Map.entry("Blue Dark", new String[] {"blue-dark", "true", "#142342"}),
            Map.entry("Browny", new String[] {"browny", "true", "#332524"}),
            Map.entry("Fall Light", new String[] {"fall-light", "false", "#fdf8f0"}),
            Map.entry("Fall Dark", new String[] {"fall-dark", "true", "#1e0c06"}),
            Map.entry("Navy Light", new String[] {"navy-light", "false", "#ffffff"}),
            Map.entry("Navy Dark", new String[] {"navy-dark", "true", "#1a2744"}),
            Map.entry("News", new String[] {"news", "true", "#0f172a"}),
            Map.entry("Spring Light", new String[] {"spring-light", "false", "#ffffff"}),
            Map.entry("Spring Dark", new String[] {"spring-dark", "true", "#0c1a10"}),
            Map.entry("Summer Light", new String[] {"summer-light", "false", "#ffffff"}),
            Map.entry("Summer Dark", new String[] {"summer-dark", "true", "#081430"}),
            Map.entry("Winter Light", new String[] {"winter-light", "false", "#ffffff"}),
            Map.entry("Winter Dark", new String[] {"winter-dark", "true", "#080c18"}),
            Map.entry("Yacht", new String[] {"yacht", "false", "#f2f0ef"}));

    /**
     * The built-in themes, each a real stylesheet. {@link SystemTheme#SYSTEM}, which picks one of them, is not
     * among them: {@link #names()} lists it first.
     */
    public static final List<String> NAMES = List.of(
            "Editora Light",
            "Editora Dark",
            SystemTheme.HIGH_CONTRAST_LIGHT,
            SystemTheme.HIGH_CONTRAST_DARK,
            "Primer Light",
            "Primer Dark",
            "Nord Light",
            "Nord Dark",
            "Cupertino Light",
            "Cupertino Dark",
            "Dracula",
            "Army Light",
            "Army Dark",
            "Autumn",
            "Blacky",
            "Blue Light",
            "Blue Dark",
            "Browny",
            "Fall Light",
            "Fall Dark",
            "Navy Light",
            "Navy Dark",
            "News",
            "Spring Light",
            "Spring Dark",
            "Summer Light",
            "Summer Dark",
            "Winter Light",
            "Winter Dark",
            "Yacht");

    private Themes() {}

    /** Discovers user-defined themes under the config dir ({@code themes/} + {@code editor-themes/}). */
    public static void loadUserThemes(Path configDir) {
        UserThemes.load(configDir);
    }

    /**
     * All selectable app-theme names: {@link SystemTheme#SYSTEM} (follow the system, ICON-16), the built-ins, then
     * any user themes in {@code <configDir>/themes/}.
     */
    public static List<String> names() {
        List<String> out = new ArrayList<>();
        out.add(SystemTheme.SYSTEM);
        out.addAll(NAMES);
        out.addAll(UserThemes.controlThemes().keySet());
        return out;
    }

    /** What a theme choice is called on screen: "System" in the UI's language, else the theme's own name. */
    public static String label(String name) {
        return SystemTheme.SYSTEM.equals(name) ? Messages.tr("settings.theme.system") : name;
    }

    /**
     * Theme instance for a theme's own name, falling back to {@link #DEFAULT} for unknowns. The name is taken as it
     * is: {@link #stylesheetFor}, {@link #isDark} and {@link #backgroundFor} resolve a saved name first.
     */
    public static Theme themeFor(String name) {
        String key = name == null ? "" : name;
        String[] bundled = BUNDLED.get(key);
        if (bundled != null) {
            return new BundledTheme(
                    key, "/com/editora/styles/atlantafx-themes/" + bundled[0] + ".css", "true".equals(bundled[1]));
        }
        UserThemes.Entry user = UserThemes.controlThemes().get(key);
        if (user != null) {
            return new BundledTheme(key, user.stylesheetUrl(), user.dark()); // stylesheetUrl is a file: URL
        }
        return switch (key) {
            case "Primer Light" -> new PrimerLight();
            case "Primer Dark" -> new PrimerDark();
            case "Nord Light" -> new NordLight();
            case "Nord Dark" -> new NordDark();
            case "Cupertino Light" -> new CupertinoLight();
            case "Cupertino Dark" -> new CupertinoDark();
            case "Dracula" -> new Dracula();
            // Unknown name → DEFAULT, which lives in BUNDLED. Resolve it directly rather than
            // recursing, so a DEFAULT that ever falls out of BUNDLED degrades to Primer Light
            // instead of looping.
            default -> {
                String[] fallback = BUNDLED.get(DEFAULT);
                yield fallback == null
                        ? new PrimerLight()
                        : new BundledTheme(
                                DEFAULT,
                                "/com/editora/styles/atlantafx-themes/" + fallback[0] + ".css",
                                "true".equals(fallback[1]));
            }
        };
    }

    /** The Primer Light user-agent stylesheet URL — used to force a light render for preview → PDF/print
     *  snapshots (so a dark-theme user still gets a light, ink-friendly export). */
    public static String lightUserAgentStylesheet() {
        return new PrimerLight().getUserAgentStylesheet();
    }

    /** Normalized display name (returns {@link #DEFAULT} for unrecognized input, incl. a since-removed user theme). */
    public static String normalize(String name) {
        return name != null
                        && (SystemTheme.SYSTEM.equals(name)
                                || NAMES.contains(name)
                                || UserThemes.controlThemes().containsKey(name))
                ? name
                : DEFAULT;
    }

    /**
     * The stylesheet URL of the theme saved name {@code name} gives now: resolved first ({@link SystemTheme#resolve}),
     * so "System" is the light or dark Caret &amp; Ink theme, and Windows' high-contrast mode gives the
     * high-contrast pair.
     */
    public static @Nullable String stylesheetFor(String name) {
        Theme theme = themeFor(SystemTheme.resolve(name));
        String sheet = theme.getUserAgentStylesheet();
        if (sheet == null) {
            return null;
        }
        // AtlantaFX returns a classpath resource *path* (e.g. "/atlantafx/base/theme/primer-light.css"),
        // not a URL. Application.setUserAgentStylesheet can load that during startup, but when called at
        // runtime (switching the theme from a UI event) the context ClassLoader JavaFX would use to
        // resolve a bare path is null → NullPointerException, which aborts the switch and leaves the UI
        // half-restyled. Resolve it to a full URL ourselves so runtime theme switching works. (If a
        // future AtlantaFX returns a real URL already, pass it through unchanged.)
        if (hasUrlScheme(sheet)) {
            return sheet;
        }
        // Resolve against the theme instance's own class/module: built-in themes live in atlantafx-base,
        // the bundled community themes (BundledTheme) live in this module so their vendored CSS is found.
        URL url = theme.getClass().getResource(sheet);
        return url != null ? url.toExternalForm() : sheet;
    }

    /**
     * The precompiled binary form of a bundled {@code .css} resource path, or {@code null} when none is
     * bundled. The build writes a {@code .bss} beside each stylesheet ({@code scripts/css2bss.java}); JavaFX
     * finds it by itself when the {@code .css} is named, so this is informational — nothing loads it by
     * this name — and a user theme (a {@code file:} URL) has none.
     */
    static @Nullable String binaryStylesheetFor(String cssPath) {
        if (cssPath == null || !cssPath.endsWith(".css") || hasUrlScheme(cssPath)) {
            return null;
        }
        String bss = cssPath.substring(0, cssPath.length() - 4) + ".bss";
        return Themes.class.getResource(bss) != null ? bss : null;
    }

    private static boolean hasUrlScheme(String s) {
        return s.startsWith("jar:")
                || s.startsWith("file:")
                || s.startsWith("http:")
                || s.startsWith("https:")
                || s.startsWith("data:")
                || s.startsWith("jrt:");
    }

    /** Whether a theme is dark, judged by its base background ({@link #backgroundFor}). */
    public static boolean isDark(String name) {
        return backgroundFor(name).getBrightness() < 0.5;
    }

    /**
     * Makes {@code name} the app theme: its user-agent stylesheet, and the light or dark scheme every window
     * is told so the window frame and buttons JavaFX draws match it (see {@link WindowColorScheme}).
     */
    public static void applyAppTheme(String name) {
        Application.setUserAgentStylesheet(userAgentStylesheetFor(name));
        UiZoom.themeChanged();
        WindowColorScheme.apply(isDark(name));
    }

    /**
     * Follows a change of the OS's appearance ({@link SystemTheme#onChange}): applies app theme {@code appTheme}
     * again when the change gives it another stylesheet, and answers whether either theme now resolves to another
     * one, so the caller re-applies the editor theme. FX thread.
     */
    public static boolean followSystem(
            String appTheme, String editorTheme, SystemTheme.Appearance before, SystemTheme.Appearance after) {
        boolean app = SystemTheme.changes(appTheme, before, after);
        if (app) {
            applyAppTheme(appTheme);
        }
        return app || SystemTheme.changes(editorTheme, before, after);
    }

    /** The theme in force, so a change of UI zoom can set its sheet again at the new size. */
    private static String appTheme = DEFAULT;

    /**
     * The user-agent sheet of theme {@code name} at the current UI zoom ({@link UiZoom#sheet}), remembered as
     * the theme in force. {@link #stylesheetFor} is the same sheet at 100%, which print and export use.
     */
    public static @Nullable String userAgentStylesheetFor(String name) {
        appTheme = name;
        String sheet = stylesheetFor(name);
        return sheet == null ? null : UiZoom.sheet(sheet);
    }

    /**
     * Sets the UI zoom and restyles every open window at once: the theme's sheet, every window's own sheets
     * and every size the code fixes follow it. FX thread.
     *
     * @return whether the zoom changed
     */
    public static boolean applyUiZoom(int percent) {
        if (!UiZoom.apply(percent)) {
            return false;
        }
        Application.setUserAgentStylesheet(userAgentStylesheetFor(appTheme));
        UiZoom.themeChanged();
        return true;
    }

    /**
     * The theme's base window background ({@code -color-bg-default}). Used to pre-fill the scene so
     * the first frame paints in the theme color instead of JavaFX's default light gray (avoids a
     * light→dark flash on startup with a dark theme).
     */
    public static Color backgroundFor(String name) {
        String norm = normalize(SystemTheme.resolve(name));
        String[] bundled = BUNDLED.get(norm);
        if (bundled != null) {
            return Color.web(bundled[2]);
        }
        UserThemes.Entry user = UserThemes.controlThemes().get(norm);
        if (user != null) {
            return user.background();
        }
        String hex = switch (norm) {
            case "Primer Dark" -> "#1c2128";
            case "Nord Light" -> "#eceff4";
            case "Nord Dark" -> "#2e3440";
            case "Cupertino Light" -> "#ffffff";
            case "Cupertino Dark" -> "#1e1e1e";
            case "Dracula" -> "#282a36";
            default -> "#ffffff"; // Primer Light
        };
        return Color.web(hex);
    }

    /** An AtlantaFX {@link Theme} backed by a stylesheet resource bundled inside this module. */
    private record BundledTheme(String name, String path, boolean dark) implements Theme {
        @Override
        public String getName() {
            return name;
        }

        @Override
        public String getUserAgentStylesheet() {
            return path;
        }

        @Override
        public @Nullable String getUserAgentStylesheetBSS() {
            return binaryStylesheetFor(path);
        }

        @Override
        public boolean isDarkMode() {
            return dark;
        }
    }
}

package com.editora.ui;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;

import javafx.animation.AnimationTimer;
import javafx.application.Platform;
import javafx.scene.text.Font;

import com.editora.i18n.Messages;
import com.editora.terminal.TerminalView;
import org.jspecify.annotations.Nullable;

/**
 * Loads the editor's bundled monospace fonts so they're available by family name regardless of what
 * is installed on the system.
 *
 * <p>Font files live under {@code resources/com/editora/fonts/<family>/}. Each family ships Regular,
 * Bold, Italic, and BoldItalic where available (Fira Code has no italic — JavaFX synthesizes it), so
 * the syntax theme's bold/italic spans render with real glyphs.
 *
 * <p>Startup registers only what the first frame can show ({@link #loadForFirstPaint}): the UI-chrome
 * family, the family {@code app.css} names as its monospace default, and the configured editor family.
 * The other families (about 4 MB of TrueType to read and parse) are registered after the first painted
 * frame on a daemon thread ({@link #loadRemainingAsync}); {@link Font#loadFont} is static and safe to call
 * off the FX thread. Anything that lists or applies a family a user may pick — the Settings font picker,
 * a font-setting change — calls {@link #ensureAllLoaded()} first, which finishes the deferred load (or
 * does it inline when nothing started it). {@link #load()} is the eager form for tests and tools.
 */
public final class Fonts {

    /** Bundled font families, in picker order; the first is the default for new configs. */
    public static final List<String> BUNDLED =
            List.of("JetBrains Mono", "Cascadia Code", "Fira Code", "IBM Plex Mono", "Source Code Pro");

    public static final String DEFAULT = "JetBrains Mono";

    /**
     * The UI chrome's font (UI Kit v1): a sans-serif, so intentionally absent from {@link #BUNDLED}. It is
     * also the Markdown preview's and PDF prose font, bundled so it is always available by family name:
     * AtlantaFX ships no Inter, JavaFX won't fall through a CSS font-family list to a fallback, and the
     * macOS system font has no bold face JavaFX can rasterize cleanly (it faux-bolds .AppleSystemUIFont,
     * mangling glyphs). Loading it before any stylesheet is applied is what makes styles/ui-font.css resolve.
     */
    public static final String UI = "Inter";

    /**
     * The UI chrome's font when the interface is in Hindi. Inter has no Devanagari, and JavaFX drew bold Devanagari
     * through its fallback with the wrong glyphs (it shaped with one fallback face and drew with another), so tab
     * titles and headings came out as garbage. IBM Plex Sans Devanagari has Latin and Devanagari in both weights,
     * so nothing falls back. Read only when the interface is in Hindi ({@link #loadUiFamily}); styles/ui-font-hi.css
     * puts it where ui-font.css and app.css name Inter.
     */
    public static final String DEVANAGARI_UI = "IBM Plex Sans Devanagari";

    /**
     * The integrated terminal's icon face (Symbols Nerd Font Mono): the floor for the private-use code points eza, lsd
     * and powerline prompts print, on a machine with no Nerd Font of its own. No letters, so it is never an editor font
     * (see {@link FontChoices}). Loaded with the deferred families, or at once for a terminal
     * ({@link #loadFamilyAsync}).
     */
    public static final String ICONS = TerminalView.ICON_FONT_FAMILY;

    /** Family -> its font files, in load order. */
    private static final Map<String, List<String>> FILES = files();

    private static Map<String, List<String>> files() {
        Map<String, List<String>> m = new LinkedHashMap<>();
        m.put(
                "JetBrains Mono",
                List.of(
                        "jetbrains-mono/JetBrainsMono-Regular.ttf",
                        "jetbrains-mono/JetBrainsMono-Bold.ttf",
                        "jetbrains-mono/JetBrainsMono-Italic.ttf",
                        "jetbrains-mono/JetBrainsMono-BoldItalic.ttf"));
        m.put(
                "Cascadia Code",
                List.of(
                        "cascadia-code/CascadiaCode-Regular.ttf",
                        "cascadia-code/CascadiaCode-Bold.ttf",
                        "cascadia-code/CascadiaCode-Italic.ttf",
                        "cascadia-code/CascadiaCode-BoldItalic.ttf"));
        m.put("Fira Code", List.of("fira-code/FiraCode-Regular.ttf", "fira-code/FiraCode-Bold.ttf"));
        m.put(
                "IBM Plex Mono",
                List.of(
                        "ibm-plex-mono/IBMPlexMono-Regular.ttf",
                        "ibm-plex-mono/IBMPlexMono-Bold.ttf",
                        "ibm-plex-mono/IBMPlexMono-Italic.ttf",
                        "ibm-plex-mono/IBMPlexMono-BoldItalic.ttf"));
        m.put(
                "Source Code Pro",
                List.of(
                        "source-code-pro/SourceCodePro-Regular.ttf",
                        "source-code-pro/SourceCodePro-Bold.ttf",
                        "source-code-pro/SourceCodePro-Italic.ttf",
                        "source-code-pro/SourceCodePro-BoldItalic.ttf"));
        m.put(
                UI,
                List.of(
                        "inter/Inter-Regular.ttf",
                        "inter/Inter-Bold.ttf",
                        "inter/Inter-Italic.ttf",
                        "inter/Inter-BoldItalic.ttf"));
        m.put(ICONS, List.of("symbols-nerd-font/SymbolsNerdFontMono-Regular.ttf"));
        return m;
    }

    /** The Hindi UI face's files: not in {@link #FILES}, which every language loads, but read by {@link #loadUiFamily}. */
    private static final List<String> DEVANAGARI_UI_FILES = List.of(
            "ibm-plex-sans-devanagari/IBMPlexSansDevanagari-Regular.ttf",
            "ibm-plex-sans-devanagari/IBMPlexSansDevanagari-Bold.ttf");

    /** Families a loader has claimed (guarded by the class lock); {@link #DONE} once their files are in. */
    private static final Set<String> LOADED = new HashSet<>();

    /** Families whose files are registered with the toolkit (guarded by the class lock). */
    private static final Set<String> DONE = new HashSet<>();

    /** The deferred load in flight or done; null until {@link #loadRemainingAsync} starts one. */
    private static @Nullable CompletableFuture<Void> remaining;

    private Fonts() {}

    /** Registers every bundled font with the JavaFX toolkit. Failures are skipped silently. */
    public static void load() {
        loadFamilies(FILES.keySet());
    }

    /** The UI chrome's font family in the active language: {@link #UI}, or {@link #DEVANAGARI_UI} in Hindi. */
    public static String uiFamily() {
        return uiFamilyFor(Messages.current());
    }

    /**
     * The UI-font stylesheets of the active language, in the order a scene adds them: {@code styles/ui-font.css}
     * (the {@code .root} Inter rule), and in Hindi {@code styles/ui-font-hi.css} after it.
     */
    public static List<String> uiFontSheets() {
        String base = sheet("ui-font.css");
        return DEVANAGARI_UI.equals(uiFamily()) ? List.of(base, sheet("ui-font-hi.css")) : List.of(base);
    }

    private static String sheet(String name) {
        return Fonts.class.getResource("/com/editora/styles/" + name).toExternalForm();
    }

    /** The UI chrome's font family in {@code language}. Pure. */
    static String uiFamilyFor(String language) {
        return "hi".equals(language) ? DEVANAGARI_UI : UI;
    }

    /**
     * Registers the active language's UI font now, once the language is known: the first-paint load can run before
     * the catalog is chosen, and only Hindi needs a face of its own.
     */
    public static void loadUiFamily() {
        loadFamilies(List.of(uiFamily()));
    }

    /**
     * The families the first frame can show: the UI chrome's, the one {@code app.css} names as its monospace
     * fallback, and the configured editor family when it is a bundled one (a system family needs no load).
     * Pure, so the choice is testable without a toolkit.
     */
    static List<String> firstPaintFamilies(@Nullable String editorFamily) {
        List<String> out = new ArrayList<>(List.of(UI, DEFAULT));
        if (editorFamily != null && FILES.containsKey(editorFamily) && !out.contains(editorFamily)) {
            out.add(editorFamily);
        }
        return out;
    }

    /**
     * Registers the first frame's families that no setting picks (the UI chrome's and {@code app.css}'s monospace
     * fallback): a launch does it while it waits for the settings, so {@link #loadForFirstPaint} then has at most
     * the configured editor family left to read.
     */
    public static void loadSettingsIndependent() {
        loadFamilies(firstPaintFamilies(null));
    }

    /** Registers only the families the first painted frame needs; see {@link #firstPaintFamilies}. */
    public static void loadForFirstPaint(String editorFamily) {
        loadFamilies(firstPaintFamilies(editorFamily));
    }

    /**
     * Registers every family not yet loaded on a daemon thread. Idempotent: a second call returns the load
     * already started. Callers that must see every family wait through {@link #ensureAllLoaded()}.
     */
    public static synchronized CompletableFuture<Void> loadRemainingAsync() {
        if (remaining == null) {
            if (DONE.containsAll(FILES.keySet())) {
                remaining = CompletableFuture.completedFuture(null);
            } else {
                CompletableFuture<Void> future = new CompletableFuture<>();
                Thread t = new Thread(
                        () -> {
                            try {
                                load();
                            } finally {
                                future.complete(null);
                            }
                        },
                        "fonts-load");
                t.setDaemon(true);
                t.start();
                remaining = future;
            }
        }
        return remaining;
    }

    /**
     * Starts {@link #loadRemainingAsync} once a frame has painted. A pulse's timer tick runs at the start of a
     * pulse, before it renders, so the second tick is the first proof that a frame in between completed —
     * the same two-tick rule {@code WindowSessionCoordinator.afterNextPaint} uses. FX thread.
     */
    public static void loadRemainingAfterNextPaint() {
        new AnimationTimer() {
            private int ticks;

            @Override
            public void handle(long now) {
                if (++ticks >= 2) {
                    stop();
                    loadRemainingAsync();
                }
            }
        }.start();
    }

    /**
     * Blocks until every bundled family is registered: joins a deferred load in flight, or loads inline when
     * none started. For the font picker and for applying a font setting, so a family a user picks exists.
     */
    public static void ensureAllLoaded() {
        CompletableFuture<Void> pending;
        synchronized (Fonts.class) {
            if (DONE.containsAll(FILES.keySet())) {
                return;
            }
            pending = remaining;
        }
        if (onFx()) {
            // Never on the FX thread (PERF-01, Pauta 6.2.0): the rest load on fonts-load, and whoever needs them
            // hears it through whenFamiliesLoaded.
            (pending != null ? pending : loadRemainingAsync()).thenRun(Fonts::announceLoaded);
            return;
        }
        if (pending != null) {
            pending.join();
        } else {
            load();
        }
    }

    /** Run on the FX thread whenever a family the FX thread asked for has been registered off it. */
    private static final List<Runnable> LOADED_LISTENERS = new CopyOnWriteArrayList<>();

    /**
     * Runs {@code r} on the FX thread each time families the FX thread asked for ({@link #ensureFamily},
     * {@link #ensureAllLoaded}) land: a window applies its font again then, since until they are registered a
     * family a user picked shows in the fallback face.
     */
    public static void whenFamiliesLoaded(Runnable r) {
        LOADED_LISTENERS.add(r);
    }

    private static void announceLoaded() {
        Platform.runLater(() -> LOADED_LISTENERS.forEach(Runnable::run));
    }

    private static boolean onFx() {
        try {
            return Platform.isFxApplicationThread();
        } catch (RuntimeException | LinkageError e) {
            return false;
        }
    }

    /**
     * Registers one bundled family now if it is not yet (a system family needs nothing). For applying a font
     * setting: cheap when the family is in, and one family's files otherwise — never the whole deferred set.
     */
    public static void ensureFamily(String family) {
        if (family == null || !FILES.containsKey(family)) {
            return;
        }
        synchronized (Fonts.class) {
            if (DONE.contains(family)) {
                return;
            }
            if (LOADED.contains(family)) {
                // Claimed by the deferred loader, which is parsing it now: wait for that rather than racing it.
                family = null;
            }
        }
        if (family == null) {
            ensureAllLoaded();
        } else if (onFx()) {
            // A bundled family registered after the first frame: on a thread of its own (PERF-01, Pauta 6.2.0).
            loadFamilyAsync(family).thenRun(Fonts::announceLoaded);
        } else {
            loadFamilies(List.of(family));
        }
    }

    /**
     * Registers one bundled family off the FX thread, if it is not yet: for a family something needs before the
     * deferred load would get to it (the terminal's icon face). Completes at once when it is in; joins the deferred
     * load when that has already claimed it.
     */
    public static CompletableFuture<Void> loadFamilyAsync(String family) {
        synchronized (Fonts.class) {
            if (!FILES.containsKey(family) || DONE.contains(family)) {
                return CompletableFuture.completedFuture(null);
            }
        }
        return CompletableFuture.runAsync(
                () -> ensureFamily(family),
                r -> Thread.ofVirtual().name("fonts-load-" + family).start(r));
    }

    /** Whether every bundled family has been registered. */
    public static synchronized boolean allLoaded() {
        return DONE.containsAll(FILES.keySet());
    }

    /** The families registered so far, for tests. */
    static synchronized Set<String> loadedFamilies() {
        return Set.copyOf(DONE);
    }

    private static void loadFamilies(Iterable<String> families) {
        for (String family : families) {
            List<String> files;
            synchronized (Fonts.class) {
                // Claim it; a second loader skips it.
                files = LOADED.add(family)
                        ? (DEVANAGARI_UI.equals(family) ? DEVANAGARI_UI_FILES : FILES.get(family))
                        : null;
            }
            if (files == null) {
                continue;
            }
            for (String file : files) {
                try (InputStream in = Fonts.class.getResourceAsStream("/com/editora/fonts/" + file)) {
                    if (in != null) {
                        Font.loadFont(in, 12);
                    }
                } catch (Exception ignored) {
                    // A missing/unreadable font just won't be available; keep loading the rest.
                }
            }
            synchronized (Fonts.class) {
                DONE.add(family);
            }
        }
    }
}

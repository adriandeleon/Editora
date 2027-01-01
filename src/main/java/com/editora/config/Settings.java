package com.editora.config;

import java.io.IOException;
import java.net.URI;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;

import com.editora.ai.AiProvider;
import com.editora.dap.PythonTemplates;
import com.editora.dap.StepFilter;
import com.editora.dap.TypeRenderer;
import com.editora.editops.Filler;
import com.editora.externaltool.ExternalTool;
import com.editora.todo.TodoColors;
import com.editora.todo.TodoPattern;
import com.editora.todo.TodoPatterns;
import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.jspecify.annotations.Nullable;

/** User preferences, (de)serialized to {@code settings.json}. Session/state lives in {@link WorkspaceState}. */
@JsonIgnoreProperties(ignoreUnknown = true)
public class Settings {

    /**
     * Restores every preference on {@code live} to its default, in place — {@code live} is the one instance
     * every window holds, so it must be mutated, not replaced. Backs Settings → Advanced → "Reset to
     * Defaults". Deliberately preserves the two things that page doesn't own: {@link #getFontZoom() fontZoom}
     * (the editor's Ctrl-+/- text zoom) and the user's {@link #getKeyBindings() key bindings} (the Keymaps
     * page's own "Reset all"). The reset does put the keymap back to the default, and key bindings belong to
     * the keymap they were made in, so the ones made in the keymap just left stay with it.
     *
     * <p>Driven off the serialized form rather than a hand-written list of setters. The list version had gone
     * stale: it restored <b>23 of 181</b> fields, so "Reset to Defaults" silently left ~87% of preferences
     * alone — every setting added since it was written (all of AI, LSP, Debug, Mermaid, TODO, the previews,
     * the build tools, Simple mode, the keymap, the UI language…) was simply missed. Copying the properties
     * Jackson already persists means a new field is covered the day it is added.
     */
    public static void resetToDefaults(Settings live) {
        double fontZoom = live.getFontZoom();
        Map<String, Map<String, List<String>>> keyBindings = live.getKeyBindings();
        Map<String, Map<String, List<String>>> keyBindingsMacOnly = live.getKeyBindingsMacOnly();
        ObjectMapper mapper = new ObjectMapper();
        try {
            mapper.readerForUpdating(live).readValue(mapper.writeValueAsBytes(new Settings()));
        } catch (IOException e) {
            throw new IllegalStateException("Could not reset settings to their defaults", e);
        }
        live.setFontZoom(fontZoom);
        // Key bindings are kept per keymap, so the ones made in the keymap just left wait there for it.
        live.setKeyBindings(keyBindings);
        live.setKeyBindingsMacOnly(keyBindingsMacOnly);
    }

    /** Current on-disk schema version of {@code settings.json}; bump when the format changes (+ a migration). */
    public static final int SCHEMA_VERSION = 225;

    private int schemaVersion = SCHEMA_VERSION;

    /** Default plugin-registry index URL (a curated {@code index.json} on GitHub); user-overridable. */
    public static final String DEFAULT_PLUGIN_REGISTRY =
            "https://raw.githubusercontent.com/adriandeleon/editora-plugins/main/index.json";

    /** Default Maven archetype catalog (Maven Central's); user-overridable. */
    public static final String DEFAULT_MAVEN_ARCHETYPE_CATALOG =
            "https://repo.maven.apache.org/maven2/archetype-catalog.xml";

    /** The public Spring Initializr, which New Spring Boot Project uses unless another is set. */
    public static final String DEFAULT_SPRING_INITIALIZR = "https://start.spring.io";

    /**
     * Bounds applied by the numeric setters, so a hand-edited {@code settings.json} cannot load a value the
     * editor's arithmetic cannot use ({@code "tabSize": 0} divided by zero in the indent helpers). Each range
     * is the widest one any UI path offers: the Settings spinners and the palette prompts.
     */
    public static final int MIN_FONT_SIZE = 6;

    public static final int MAX_FONT_SIZE = 72;
    public static final double MIN_FONT_ZOOM = 0.5;
    public static final double MAX_FONT_ZOOM = 3.0;
    /** The UI zoom, in percent: the whole interface, not the editor's text ({@link #fontZoom}). */
    public static final int DEFAULT_UI_ZOOM = 100;

    public static final int MIN_UI_ZOOM = 80;
    public static final int MAX_UI_ZOOM = 200;
    public static final int MIN_TAB_SIZE = 1;
    public static final int MAX_TAB_SIZE = 16;

    // One range per numeric preference, shared by its Settings spinner and its palette prompt: a control with
    // a narrower range than the command shows a value that is not the one in force.
    public static final int MIN_FILL_COLUMN = 1;
    public static final int MAX_FILL_COLUMN = 1000;
    public static final int MIN_AUTO_SAVE_DELAY_SECONDS = 1;
    public static final int MAX_AUTO_SAVE_DELAY_SECONDS = 3600;
    public static final int MAX_HISTORY_PER_FILE = 1000;
    public static final int MAX_HISTORY_AGE_DAYS = 3650;
    public static final int MAX_HISTORY_TOTAL_MB = 10_000;
    public static final int MAX_LARGE_FILE_THRESHOLD = 10_000_000;
    /** The default of {@link #largeFileThreshold}; settings files stored the old 10,000 (moved by v177 → v178). */
    public static final int DEFAULT_LARGE_FILE_THRESHOLD = 50_000;

    /** Author name used by file templates' {@code ${author}}; blank = the OS user (see getter). */
    private String authorName = "";

    private String fontFamily = "JetBrains Mono";
    private int fontSize = 14;
    /** Text zoom factor applied on top of {@link #fontSize} (1.0 = 100%). A quick, persisted zoom that
     *  is intentionally NOT shown in the Settings window; effective size = round(fontSize * fontZoom). */
    private double fontZoom = 1.0;
    /** The UI zoom in percent (100 = the sizes the interface is drawn at): menus, toolbar, tabs, panels and
     *  status bar scale together. Independent of {@link #fontZoom}, which changes the editor's text alone. */
    private int uiZoom = DEFAULT_UI_ZOOM;

    /** App (AtlantaFX) theme. First-run default is the "Caret & Ink" flagship — see {@code Themes.DEFAULT}
     *  (kept as a literal here so config stays free of a {@code ui} dependency). An existing install keeps
     *  whatever is already in {@code settings.json}: Jackson persists every modeled field, so only a fresh
     *  config dir picks up a changed default. */
    private String theme = "Editora Light";
    /** Editor color theme (syntax + surface). Follows {@link #theme} until the user picks one. */
    private String editorTheme = "Editora Light";
    /** True once the user explicitly picks an editor theme; stops it auto-following the app theme. */
    private boolean editorThemeUserSet;

    private int tabSize = 4;
    /** Line count above which a file enters the intermediate "large source file" tier: its language server
     *  is not started (highlighting, the minimap and editing stay), unless the language keeps it longer
     *  ({@code LspServerRegistry.heavyFileLspLineLimit}). {@code 0} disables the tier. Distinct from large-file
     *  mode ({@code EditorBuffer.LARGE_FILE_LINES}). Was 10,000 until measured (2026-11-22): the minimap costs
     *  nothing measurable up to 200,000 lines, and the servers measured keep 50,000-line files. */
    private int largeFileThreshold = DEFAULT_LARGE_FILE_THRESHOLD;
    /**
     * Global indent unit for Tab/Enter: {@code "detect"} (per-file auto-detection, default), {@code "space"}
     * (force {@link #tabSize} spaces), or {@code "tab"}. A file's {@code .editorconfig} {@code indent_style}
     * still wins over this when EditorConfig is enabled.
     */
    private String indentStyle = "detect";
    /** Target column for the Emacs-style fill commands (M-q / fill-region); Emacs default. */
    private int fillColumn = Filler.DEFAULT_FILL_COLUMN;

    private String keymap = "emacs";
    /**
     * Whether the user has picked a keymap — on the Welcome page's first-run card, with Keymap: Select… or in
     * Settings. Until then the Welcome page offers the five. Off for a fresh config; the v189→190 step turns it on
     * for every install that already existed, whose keymap was in use.
     */
    private boolean keymapChosen = false;
    /**
     * Vim mode: Vim's modal editing over the active keymap, whose chords stay in force for everything Vim does not
     * take (see {@code com.editora.vim}). Off by default.
     */
    private boolean vimMode = false;
    /**
     * Who gets each Control chord Vim knows, where the user changed the default: {@code "n:C-d" → "vim"} or
     * {@code "editora"} ({@code n} normal and visual, {@code i} insert). See {@code VimCtrlKeys}.
     */
    private Map<String, String> vimCtrlKeys = new LinkedHashMap<>();
    /** UI language code (e.g. {@code "es"}); empty = auto (system language if bundled, else English). */
    private String uiLanguage = "";

    private boolean showColumnRuler = true;
    /** The ruler columns (see {@code editor/RulerColumns}); {@code .editorconfig max_line_length} replaces the first. */
    private List<Integer> rulers = new ArrayList<>(List.of(80));
    /** Ruler columns per language id, used instead of {@link #rulers} for that language; an empty list = none. */
    private Map<String, List<Integer>> languageRulers = new LinkedHashMap<>();
    /** Faint vertical lines at each indentation level of the text. */
    private boolean showIndentGuides = true;

    private boolean highlightCurrentLine = true;
    private boolean showLineNumbers = true;
    private boolean showMinimap = true;
    private boolean showWhitespace = false;
    /** Soft-wrap long lines in code (every language but Markdown and plain text). Off by default. */
    private boolean wordWrap = false;
    /** Soft-wrap long lines in Markdown and plain text, where a line is a paragraph. On by default. */
    private boolean wordWrapProse = true;
    /** Save-as-administrator: offer to write a non-writable file via the OS auth agent (pkexec, Linux). Off. */
    private boolean adminSave = false;
    /** Personal Notes feature: on by default — the tool window, commands, gutter/highlight, and the editor
     *  "Add Personal Note" menu items. */
    private boolean notesSupport = true;
    /** Personal Notes gutter markers + in-editor highlight; on by default (only effective when
     *  {@link #notesSupport} is on). */
    private boolean showNoteIndicators = true;
    /** Review threads in each repository's {@code .editora/reviews.json} (shareable) instead of the config folder. */
    private boolean reviewsInProject = false;
    /** Markdown preview color theme, independent of the app/editor theme: "" = follow app (until first
     *  toggled), then "light" or "dark". Toggled via the preview's floating sun/moon control. */
    private String markdownPreviewTheme = "";
    /** Show the floating format bar on a text selection in Markdown buffers. */
    private boolean markdownFormatBar = true;
    /** When the Markdown preview loads remote ({@code http}/{@code https}) images: "always", "ask" (a bar in
     *  the preview offers to load them for this document) or "never" (alt text, nothing fetched). It replaced
     *  the boolean {@code markdownRemoteImages} at schema 121; {@link #isMarkdownRemoteImages()} is a view of it.
     *  "ask" by default since 0.27.1: a README from a cloned repository could otherwise fetch a tracking image the
     *  moment it was previewed. */
    private String markdownRemoteImagePolicy = DEFAULT_REMOTE_IMAGE_POLICY;
    /** Recognise wiki links ({@code [[note]]}, {@code [[note|label]]}, {@code [[note#heading]]}) in Markdown. */
    private boolean markdownWikiLinks = true;
    /** On save, move to the trash an image pasted in this session that the document no longer references. */
    private boolean markdownTrashUnusedPastedImages = true;
    /** Folder, relative to the document, that pasted and dropped images are written to. */
    private String markdownAssetsFolder = "assets";
    /** Shallowest and deepest heading level listed by "Markdown: Insert/Update Table of Contents" (1–6). */
    private int markdownTocMinLevel = 1;

    private int markdownTocMaxLevel = 6;
    /** View a Markdown file opens in when it has no remembered mode: "editor", "split" or "preview". */
    private String markdownDefaultViewMode = "editor";
    /** Base font size of the Markdown preview in px; 0 = the built-in size. */
    private int markdownPreviewFontSize = 0;
    /** Maximum width of the preview's text column in px; 0 = the built-in width. */
    private int markdownPreviewWidth = 0;
    /** Keep the editor and the preview aligned in Split. */
    private boolean markdownScrollSync = true;
    /** Hide the front-matter block in the preview. */
    private boolean markdownHideFrontMatter = false;
    /** Type curly quotes, dashes and an ellipsis in Markdown prose. */
    private boolean markdownSmartTypography = false;
    /** Leave the document title out of a generated table of contents. */
    private boolean markdownTocSkipTitle = false;
    /** Generate the table of contents as a numbered list. */
    private boolean markdownTocOrdered = false;
    /** Regenerate an existing table of contents when the file is saved. */
    private boolean markdownTocUpdateOnSave = false;
    /** Base file name for pasted images (a counter is added on a clash). */
    private String markdownImageNamePattern = "pasted-image";
    /** Ask for alt text when an image is pasted or dropped. */
    private boolean markdownImageAltPrompt = false;
    /** Run "Markdown Lint: Fix Issues" when a Markdown file is saved. */
    private boolean markdownLintFixOnSave = false;
    /** Markdown-lint rules that are off by default and the user has turned on. */
    private List<String> markdownLintEnabledRules = new ArrayList<>();
    /** Per-rule severity ({@code MDxxx} to "error", "warning" or "hint"); absent = warning. */
    private Map<String, String> markdownLintSeverities = new LinkedHashMap<>();
    /** Update Markdown links when a file is renamed or moved: "ask", "always" or "never". */
    private String markdownUpdateLinksOnRename = "ask";
    /** Keep the caret line vertically centred while typing. */
    private boolean typewriterMode = false;
    /** Show the word count of a Markdown or plain-text file in the status bar. */
    private boolean statusBarWordCount = true;
    /** Embed local images in an exported HTML page. */
    private boolean htmlExportEmbedImages = true;
    /** Syntax-highlight code blocks in an exported HTML page. */
    private boolean htmlExportHighlightCode = true;
    /** Multiple cursors + Alt+drag column/box selection (RichTextFX fork). Transparent with one caret. */
    private boolean multiCaret = true;
    /** With no selection, Copy/Cut act on the whole current line (VS Code {@code editor.emptySelectionClipboard}). */
    private boolean copyLineWhenNoSelection = true;
    /** Also put a syntax-highlighted HTML flavor on the clipboard when copying (VS Code
     *  {@code editor.copyWithSyntaxHighlighting}), so a paste into Slack/a doc keeps colors. */
    private boolean copyWithSyntaxHighlighting = true;
    /** Check GitHub for a newer release on startup (at most once/day). Contacts the GitHub API over HTTPS. */
    private boolean updateCheck = true;
    /**
     * Whether the user has answered whether to check for updates: until then nothing is asked of GitHub, and the
     * Welcome page asks (2026-11-27: the check ran on the first launch, before it could be turned off).
     * Off for a fresh install; v191→192 turns it on for an older file, whose install has checked all along.
     */
    private boolean updateCheckAsked = false;
    /** Epoch millis of the last background update check (throttles to once/day); 0 = never checked. */
    private long lastUpdateCheckEpoch = 0;
    /** The version whose update notice the user dismissed (so it isn't re-shown); "" = none dismissed. */
    private String dismissedUpdateVersion = "";
    /** The newest release the last successful update check found ("" = none yet), and its release page: what
     *  the About panel and the status bar go on until the next check, across restarts. */
    private String latestReleaseVersion = "";

    private String latestReleaseUrl = "";
    /** Epoch millis of the last update check that got an answer (0 = none): the About panel's "Last checked". */
    private long lastUpdateCheckOkEpoch = 0;

    private boolean spellCheck = true;
    /** Honor the personal dictionary ({@code dictionary.txt}) during spell check; off re-flags those words. */
    private boolean personalDictionary = true;
    /** Honor the bundled technical-terms dictionary during spell check; off re-flags those terms. */
    private boolean technicalDictionary = true;
    /** Default spell-check dictionary language id (e.g. {@code en_US}); per-file overrides live in WorkspaceState. */
    private String spellLanguage = "en_US";
    /**
     * Languages (as {@code LanguageRegistry} names them) that spell check is switched off for while
     * {@link #spellCheck} is on. Data and configuration formats are off out of the box: their "words" are
     * keys, package names and identifiers, and checking them only produced noise.
     */
    public static final List<String> DEFAULT_SPELL_DISABLED_LANGUAGES = List.of(
            "json",
            "jsonl",
            "yaml",
            "toml",
            "xml",
            "csv",
            "ini",
            "properties",
            "dotenv",
            "systemd",
            "desktop",
            "ssh-config",
            "git-config",
            "gitattributes",
            "ignore",
            "hosts",
            "fstab",
            "crontab",
            "apt",
            "apt-sources",
            "interfaces",
            "network",
            "etc",
            "debian",
            "log",
            "diff");

    private List<String> spellDisabledLanguages = new ArrayList<>(DEFAULT_SPELL_DISABLED_LANGUAGES);
    /** Autocomplete master switch (gates all sources); on by default. */
    private boolean autocomplete = true;
    /** Per-source autocomplete toggles (gated by {@link #autocomplete}); on by default. */
    private boolean autocompleteProse = true;

    private boolean autocompleteSnippets = true;
    /** Tab expands the snippet trigger before the caret; off leaves snippets to the popup and the picker. */
    private boolean snippetTabExpansion = true;

    /**
     * Whether the tools Editora drives may run on the host of a remote folder. On by default since v122; each
     * host is still asked once (the connection store keeps the answer) before anything runs there.
     */
    private boolean remoteExecution = true;

    /**
     * The container engine's command, for a folder whose tools run in a container: blank is {@code docker};
     * {@code podman} takes the same arguments. A command line is allowed ({@code flatpak-spawn --host docker}).
     */
    private String containerEngine = "";

    /**
     * Folders whose tools run in a container the user named, by the folder's path: container name or id. A
     * folder not listed is matched to a running dev container started for it, when there is one.
     */
    private Map<String, String> containerBindings = new LinkedHashMap<>();
    /** Mermaid keyword + snippet autocomplete in .mmd buffers; on by default but only effective when
     *  Mermaid support is enabled and the tools are detected. */
    private boolean autocompleteMermaid = true;
    /** Auto-show the IntelliJ-style documentation popup beside the completion list (Ctrl+Q toggles it). */
    private boolean completionDoc = true;
    /** Overlay LSP semantic tokens on the syntax highlight (resolved types/params/deprecated, …); on by
     *  default but only effective when LSP is enabled and the server advertises range semantic tokens. */
    private boolean semanticHighlight = true;
    /** LSP inlay hints (parameter names / inferred types) drawn after each line; default off (#681). */
    private boolean inlayHints = false;
    /** How aggressively parameter-name hints are suppressed: {@code literals} (keep only those labelling a
     *  literal argument) or {@code all}. Only effective while {@link #inlayHints} is on, and type hints are
     *  never filtered. Defaults to {@code literals}, matching VS Code's Java extension: a hint on every
     *  argument of every call is mostly noise, the more so while hints render at end-of-line (#823). */
    private String inlayHintMode = "literals";
    /** LSP code lenses — reference and implementation counts drawn after a declaration; default off. */
    private boolean codeLens = false;
    /** A lightbulb in the gutter on the caret line when the server has quick fixes or quick actions there. */
    private boolean lspLightbulb = true;
    /** The file's error and warning counts at the top right of the editor, with previous/next arrows. */
    private boolean problemCounter = true;
    /** Re-indent the current line when a language server's trigger character is typed ({@code ;}, {@code }},
     *  Enter). Default <b>off</b>: it acts on very common keystrokes and overlaps the local auto-indent
     *  assists, so it is opt-in until it has proven itself in the field (#740). */
    private boolean lspOnTypeFormatting = false;
    /** Auto-import for pasted code via jdtls's paste event (#742): on by default, as in VS Code. */
    private boolean lspPasteImports = true;
    /** Smart-semicolon detection (#746): OFF by default, as in VS Code — it moves a typed character. */
    private boolean lspSmartSemicolon;
    /** Ghost-text suggestions from a language server that offers them ({@code textDocument/inlineCompletion}, the
     *  Copilot language server): on, which changes nothing until such a server is configured. */
    private boolean lspInlineCompletion = true;
    /** After an explicit save of a Java file, organize its imports through jdtls and save again if that changed
     *  it (IntelliJ's Actions on Save, Optimize Imports). Off by default; an autosave never does it. */
    private boolean javaOrganizeImportsOnSave;
    /** As above, formatting the file (IntelliJ's Actions on Save, Reformat Code). Off by default. */
    private boolean javaFormatOnSave;
    /** As above, running jdtls's clean-ups ({@link #javaCleanups}) first. Off by default. */
    private boolean javaCleanupOnSave;
    /** The jdtls clean-up ids that Clean Up File and clean-up on save run ({@code java.cleanup.actions}). */
    private List<String> javaCleanups = new ArrayList<>(DEFAULT_JAVA_CLEANUPS);

    /** Clean-ups that only state what the code already means: on by default once clean-up is switched on. */
    public static final List<String> DEFAULT_JAVA_CLEANUPS =
            List.of("addOverride", "addDeprecated", "redundantModifiers", "redundantSuperCall");
    /** Types jdtls never offers in completion or imports ({@code java.completion.filteredTypes}). */
    private List<String> javaExcludedTypes = new ArrayList<>(DEFAULT_JAVA_EXCLUDED_TYPES);

    /** vscode-java's default list, {@code java.awt.*} (for {@code List}) included: {@code LspServerSettings.FILTERED_TYPES}. */
    public static final List<String> DEFAULT_JAVA_EXCLUDED_TYPES =
            List.of("java.awt.*", "com.sun.*", "sun.*", "jdk.*", "org.graalvm.*", "io.micrometer.shaded.*");
    /** Honor a project's {@code .editorconfig} (indent, EOL, charset, trim/final-newline, max line length). */
    private boolean editorConfigSupport = true;
    /** Highlight configured patterns (TODO/FIXME/…) in the editor + list them in the TODO tool window. */
    private boolean todoHighlight = true;
    /** The highlight patterns (regex + color); defaults to TODO (amber) + FIXME (red). */
    private List<TodoPattern> todoPatterns = TodoPatterns.defaults();
    /** The TODO tool window's "Group by" dimension (FILE/PRIORITY/TAG/KEYWORD); persisted across sessions. */
    private String todoGroupBy = "FILE";
    /** Per-part highlight colors for a structured TODO comment (web hex); defaults from {@code TodoColors}. */
    private String todoTagColor = TodoColors.TAG_COLOR;

    private @Nullable String todoPriorityCriticalColor = TodoColors.priorityColor("critical");
    private @Nullable String todoPriorityHighColor = TodoColors.priorityColor("high");
    private @Nullable String todoPriorityMediumColor = TodoColors.priorityColor("medium");
    private @Nullable String todoPriorityLowColor = TodoColors.priorityColor("low");

    private List<ExternalTool> externalTools = new ArrayList<>();
    private boolean abbrevMode = false; // auto-expand abbreviations as you type on a word terminator
    /**
     * The user's customized main-toolbar layout (item ids + {@code "|"} separator tokens from {@code
     * com.editora.toolbar.ToolbarCatalog}). Empty ⇒ use {@code ToolbarCatalog.defaultLayout()}, so the
     * shipped default needs no stored value and Reset-to-Defaults restores it for free.
     */
    private List<String> toolbarLayout = new ArrayList<>();
    /** Lint Markdown buffers (squiggles + the Markdown Lint tool window). */
    private boolean markdownLint = true;
    /** Markdown-lint rule codes ({@code MDxxx}) the user has turned off; empty = all rules enabled. */
    private List<String> markdownLintDisabledRules = new ArrayList<>();
    /** Render LaTeX math ({@code $…$} / {@code $$…$$}) in the Markdown preview/PDF. On by default. */
    private boolean mathSupport = true;

    private boolean showMenuBar = true;
    private boolean showToolbar = true;
    private boolean showStatusBar = true;
    private boolean showTabBar = true;
    private boolean showBreadcrumb = true;
    /** Show the tool stripes (the side icon bars). UI only — tool windows still open via keys/palette.
     *  Hiding the stripe takes precedence over each tool window's individual visibility. */
    private boolean showToolStripe = true;
    /** Simple UI mode: hides a curated set of chrome (extra toolbar groups, project selector, line-number
     *  gutter, minimap, and several status-bar segments) for a minimal editing surface. Persisted; the
     *  {@code --simple} CLI flag is a session-only override on top of this. */
    private boolean simpleMode = false;
    /** Auto-save mode: "off" | "afterDelay" | "onFocusChange" (parsed leniently; unknown ⇒ off). */
    private String autoSave = "off";

    private int autoSaveDelayMillis = 1000;
    /**
     * Projects feature: <b>on</b>. Off would hide all project UI/commands until enabled.
     *
     * <p>It shipped opt-in, which turned out to be the wrong default: most of what Editora has grown since —
     * the project tree, per-project bookmarks and notes, find-in-files scope, run configurations, per-project
     * settings — is anchored to a project, and a user who never found the checkbox never met any of it.
     */
    private boolean projectSupport = true;
    /**
     * Show hidden (dot) files and folders in the Project tool window's tree, the Map and the filter search. On by
     * default since 0.27.1: off hid {@code .github/}, {@code .editorconfig}, {@code .gitignore} and {@code .env},
     * which are project files. The repository's own {@code .git} is never listed either way.
     */
    private boolean projectShowHidden = true;
    /** Git integration: on by default — the status-bar VCS segment, Commit tool window, gutter change bars,
     *  and Git commands/keybindings. Self-gates on detection: when {@code git} isn't on PATH it stays inert
     *  (so this is effectively "on when Git is installed"). */
    private boolean gitSupport = true;
    /** GitHub integration via the {@code gh} CLI: on by default — PR checkout, PR diff review, create PR,
     *  open-on-GitHub. Self-gates on detection: inert until {@code gh} is on PATH and authenticated
     *  ({@code gh auth status}). Rides on the Git integration + the user's own {@code gh} credentials —
     *  Editora never handles a token. */
    private boolean githubSupport = true;
    /** Path/command for the GitHub CLI; blank = resolve {@code gh} on PATH. */
    private String ghPath = "";
    /** GitLab integration via the {@code glab} CLI — the GitHub integration's twin for GitLab (merge requests,
     *  issues, pipelines). An alpha: off by default. Self-gates like GitHub's: inert until {@code glab} is on PATH
     *  and signed in. Editora never handles a token. */
    private boolean gitlabSupport;
    /** Path/command for the GitLab CLI; blank = resolve {@code glab} on PATH. */
    private String glabPath = "";
    /** git command/path override; blank = the {@code git} found on the (augmented) PATH. */
    private String gitPath = "";
    /**
     * How {@code git pull} integrates the remote's commits: {@code ff-only} (the default, and what every
     * version before this setting did), {@code rebase} or {@code merge}; see {@code git.GitPullMode}.
     */
    private String gitPullMode = "ff-only";
    /**
     * "Fetch automatically": a background {@code git fetch --prune} of the active repository every
     * {@link #gitAutoFetchMinutes} minutes. Off by default — it would contact a Git remote the user never asked
     * Editora to reach, and it only ever runs in a trusted folder or a repository the user has fetched, pulled or
     * pushed in during the session (see ADR 0002).
     */
    private boolean gitAutoFetch = false;
    /** Minutes between automatic fetches; at least 1. */
    private int gitAutoFetchMinutes = 10;
    /**
     * Settings sync: keeps snippets, abbreviations, templates and the personal dictionary in step with the
     * Git repository at {@link #syncRepoUrl}. Off by default. Every {@code sync*} key describes <em>this</em>
     * installation's connection and is never itself synced.
     */
    private boolean syncEnabled = false;
    /** The repository settings sync pushes to and fetches from; blank = not set up. */
    private String syncRepoUrl = "";
    /** The branch of {@link #syncRepoUrl} that holds the data. */
    private String syncBranch = "main";
    /** Which kinds of data are synced; all of them by default but macros. */
    private boolean syncSnippets = true;

    private boolean syncAbbreviations = true;
    private boolean syncTemplates = true;
    private boolean syncDictionary = true;
    /** The key-binding overrides of every keymap (not which keymap is active); see {@code sync.KeybindingsFile}. */
    private boolean syncKeybindings = true;
    /** The named keyboard macros. Off by default: a macro holds whatever was typed while it was recorded. */
    private boolean syncMacros = false;
    /** Sync on startup, shortly after a local change, and every {@link #syncIntervalMinutes} minutes. */
    private boolean syncAuto = true;
    /** Minutes between automatic syncs; at least 1. */
    private int syncIntervalMinutes = 15;
    /** Inline git blame: off by default — when Git is on, paints a GitLens-style annotation
     *  ("author, N days ago • summary") after the caret line. */
    private boolean gitBlameInline = false;
    /** Local File History: on by default — silently snapshots local files on save/auto-save/external
     *  reload so prior versions can be browsed, diffed, and restored independently of VCS. */
    private boolean localHistory = true;
    /** Keeps the undo steps of a saved file under {@code <config>/undo/} until it is opened again. Off by default: they
     *  hold text the user deleted, in plain text. */
    private boolean savedUndoHistory = false;
    /** Crash recovery: on by default — while a buffer has unsaved changes a copy of its text is kept under
     *  {@code <config>/recovery/} and offered back on the next launch if Editora did not close normally. */
    private boolean crashRecovery = true;
    /** Max revisions kept per file (oldest pruned beyond this); ≤0 = unbounded. */
    private int historyMaxPerFile = 50;
    /** Max age in days for a revision (older pruned, newest always kept); ≤0 = no age limit. */
    private int historyMaxAgeDays = 30;
    /** Max total uncompressed history bytes kept per project (oldest evicted beyond this); ≤0 = unbounded. */
    private int historyMaxTotalMb = 50;
    /** Plugin support: off by default — plugins run full-trust, untrusted code, so they only load when
     *  this master gate is on (and the individual plugin is enabled in {@code plugins.json}). */
    private boolean pluginSupport = false;
    /** Registry index URL for browsing/installing plugins (HTTPS); overridable, defaults to
     *  {@link #DEFAULT_PLUGIN_REGISTRY}. */
    private String pluginRegistryUrl = "";
    /** Require the registry index to be signed by the bundled key before installing (default on; turn off
     *  to use an unsigned or custom registry). */
    private boolean pluginRequireSignature = true;
    /** Mermaid diagram support: on by default — renders .mmd files and ```mermaid Markdown blocks in the
     *  preview. Self-gates on detection: needs the external mmdc (render/export) and maid (validation) CLIs,
     *  so it stays inert until mmdc is found (effectively "on when the mermaid CLI is found"). */
    private boolean mermaidSupport = true;
    /** Path to the mmdc (mermaid-cli) executable; blank = resolve "mmdc" on PATH. */
    private String mmdcPath = "";
    /** Path to the maid (probelabs/maid linter) executable; blank = resolve "maid" on PATH. */
    private String maidPath = "";
    /** Diagram-as-code preview (Graphviz DOT + PlantUML): on by default — renders .dot/.gv and
     *  .puml/.plantuml files in the 3-mode preview via external CLIs. Self-gates on detection, so it stays
     *  inert until the tool (dot/plantuml) is found. Mirrors {@link #mermaidSupport}. */
    private boolean diagramSupport = true;
    /** Path to the Graphviz dot executable; blank = resolve "dot" on PATH. */
    private String dotPath = "";
    /** Path to the plantuml executable/command; blank = resolve "plantuml" on PATH. */
    private String plantumlPath = "";
    /** Typst document support: a 3-mode (multi-page) rendered preview of .typ files via the typst CLI.
     *  On by default; self-gates on detection (inert until typst is found). Its own seam (not a diagram) since
     *  a Typst document paginates — see {@code editor/TypstImages}. */
    private boolean typstSupport = true;
    /** Path to the typst executable/command; blank = resolve "typst" on PATH. */
    private String typstPath = "";
    /** Maven support (a toolbar icon + actions popup parsed from the active project's pom.xml, streaming
     *  goal/phase runs to a console): on by default — self-gates on detection, so it stays inert (the
     *  toolbar button hidden) until a pom.xml is actually found for the current project/file. */
    private boolean mavenSupport = true;
    /** Override command for launching Maven; blank = auto (prefer the project's ./mvnw wrapper, else
     *  resolve "mvn" on PATH). */
    private String mavenCommand = "";

    /** JDK home used by Maven project runs/debugs and Maven invocations; blank = system/default Java. */
    private String mavenJdkHome = "";

    /** Where "Load full catalog…" in the New Maven Project wizard fetches archetypes from; blank =
     *  {@link #DEFAULT_MAVEN_ARCHETYPE_CATALOG}. */
    private String mavenArchetypeCatalogUrl = "";
    /** npm support (a toolbar icon + actions popup of package.json scripts, streaming runs to a console): on
     *  by default — self-gates on detection, so the toolbar button stays hidden until a package.json is
     *  actually found for the current project/file. */
    private boolean npmSupport = true;
    /** Override command for launching npm; blank = auto (the detected package manager — npm/yarn/pnpm/bun). */
    private String npmCommand = "";
    /** Cargo support (a toolbar icon + actions popup of Cargo.toml subcommands/targets, streaming to a
     *  console): on by default — self-gates on detection (the button stays hidden until a Cargo.toml is found). */
    private boolean cargoSupport = true;
    /** Override command for launching Cargo; blank = resolve "cargo" on PATH. */
    private String cargoCommand = "";
    /** Go support (a toolbar icon + actions popup of standard go subcommands, streaming to a console): on by
     *  default — self-gates on detection (the button stays hidden until a go.mod/go.work is found). */
    private boolean goSupport = true;
    /** Override command for launching Go; blank = resolve "go" on PATH. */
    private String goCommand = "";
    /** Gradle support (a toolbar icon + actions popup of common tasks + an on-demand full task list, streaming
     *  to a console): on by default — self-gates on detection (hidden until a build.gradle[.kts] is found). */
    private boolean gradleSupport = true;
    /** Override command for launching Gradle; blank = auto (prefer the project's ./gradlew wrapper, else
     *  resolve "gradle" on PATH). */
    private String gradleCommand = "";

    /** Whether the sbt build tool (build.sbt) is offered: its toolbar button, actions popup and console. */
    private boolean sbtSupport = true;

    /** Override command for launching sbt; blank = resolve "sbt" on PATH. */
    private String sbtCommand = "";

    /** Whether the Mill build tool (build.mill, build.sc) is offered. */
    private boolean millSupport = true;

    /** Override command for launching Mill; blank = the project's ./mill, else "mill" on PATH. */
    private String millCommand = "";

    /** Whether the Scala CLI build tool (project.scala) is offered. */
    private boolean scalaCliSupport = true;

    /** Override command for launching Scala CLI; blank = resolve "scala-cli" on PATH. */
    private String scalaCliCommand = "";
    /** Clojure CLI support (a toolbar icon + actions popup of a deps.edn's aliases, streaming to a console): on
     *  by default — self-gates on detection (hidden until a deps.edn is found). */
    private boolean clojureCliSupport = true;
    /** Override command for launching the Clojure CLI; blank = resolve "clojure" on PATH. */
    private String clojureCliCommand = "";
    /** Leiningen support (a toolbar icon + actions popup of the common lein tasks): on by default — self-gates
     *  on detection (hidden until a project.clj is found). */
    private boolean leiningenSupport = true;
    /** Override command for launching Leiningen; blank = resolve "lein" on PATH. */
    private String leiningenCommand = "";
    /** Babashka support (a toolbar icon + actions popup of a bb.edn's tasks): on by default — self-gates on
     *  detection (hidden until a bb.edn is found). */
    private boolean babashkaSupport = true;
    /** Override command for launching Babashka; blank = resolve "bb" on PATH. */
    private String babashkaCommand = "";
    /** Test Results window: intercept a build tool's {@code test} run and show an IntelliJ-style results tree
     *  (per-test pass/fail/skip + stack traces) instead of only the raw Output console. On by default;
     *  suppressed in Simple UI mode. */
    private boolean testRunner = true;
    /** Build before Run and Debug: in a Maven or Gradle project, compile with the build tool before a main class
     *  runs or is debugged, unless the configuration has a before-launch step of its own. */
    private boolean buildBeforeRun = true;
    /** Use ripgrep to accelerate Find in Files when it's detected on PATH (default on; falls back otherwise). */
    private boolean ripgrepSearch = true;
    /** Path/command for ripgrep; blank = resolve "rg" on PATH. */
    private String ripgrepCommand = "";

    /** Path/command for GnuPG; blank = resolve "gpg" on PATH and in the installers' folders. */
    private String encryptionGpgPath = "";
    /** Encrypting a file also encrypts it for the user's own key, so they can open it again. */
    private boolean encryptionIncludeSelf = true;
    /** Fingerprint of the user's own key for "include me" and signing; blank = their first secret key. */
    private String encryptionDefaultKey = "";
    /** Who asks for a secret key's passphrase: {@code "agent"} (gpg-agent's pinentry) or {@code "editora"}. */
    private String encryptionPassphrasePrompt = PASSPHRASE_PROMPT_AGENT;
    /**
     * Which window a launch opens when its command line does not say: {@link #START_WITH_IDE} (the editor),
     * {@link #START_WITH_ADE} (the agent sessions window, alpha) or {@link #START_WITH_BOTH}. See docs/ade-launch.md.
     */
    private String startWith = START_WITH_IDE;
    /**
     * How the ADE's sessions sidebar grouped its chats: always {@code "project"} now. Kept so settings.json keeps its
     * shape and schema; see {@link #getAdeSidebarSort}.
     */
    private String adeSidebarSort = ADE_SORT_PROJECT;
    /** After you answer a session waiting on you in the ADE, the next one waiting comes forward. */
    private boolean adeAutoAdvance = true;
    /** The ADE keeps the computer from sleeping while one of its sessions works (docs/ade-sessions.md). */
    private boolean adeKeepAwake = true;
    /**
     * Every turn's work shows open in the ADE transcript, while it runs and once it ended; off (the default) a finished
     * turn's work folds to its one line (docs/ade-transcript.md, "Turns"; P2 of the ADE redesign, D1).
     */
    private boolean adeAlwaysExpandWork;
    /**
     * The ADE window does not move: no pulse while a session works, no flash on a row, no fade as something appears
     * (docs/ade-ui-design.md, "Motion"; P11 of the ADE redesign). Off (the default) it follows the system's
     * reduced-motion setting.
     */
    private boolean adeReduceMotion;
    /**
     * While the ADE window is open, an icon in the system tray (the menu bar on macOS) says whether its sessions work
     * or wait on you, and its menu lists those that wait (docs/ade-tray.md). On by default.
     */
    private boolean adeTrayIcon = true;
    /**
     * Closing the ADE window hides it in the tray instead, and its sessions go on working; the tray icon's Show ADE
     * brings it back (docs/ade-tray.md). Off by default, and only where the tray icon is shown.
     */
    private boolean adeCloseToTray;
    /**
     * When the ADE starts at login, it comes up behind its tray icon ({@code --minimized} in the login entry, which is
     * itself the one truth of whether it starts: docs/ade-tray.md, "Start at login"). On by default.
     */
    private boolean adeStartInTray = true;
    /**
     * How tightly the ADE window is spaced: {@link #ADE_DENSITY_COMFORTABLE} (the default) or {@link
     * #ADE_DENSITY_COMPACT}, tighter rows in the sidebar, the transcript, the header, the composer and the rail
     * (docs/ade-ui-design.md, "Density and reading width"; P12 of the ADE redesign).
     */
    private String adeDensity = ADE_DENSITY_COMFORTABLE;
    /**
     * How wide the ADE transcript's reading column is at most, before the UI zoom: one of {@link
     * #ADE_READING_WIDTH_CHOICES}, {@link #ADE_READING_NORMAL} (720 px) by default (P12 of the ADE redesign).
     */
    private String adeReadingWidth = ADE_READING_NORMAL;
    /**
     * What Enter (Send) does in a Claude Code session of the ADE while a turn runs: {@link #ADE_ENTER_QUEUE} (the
     * prompt waits for the turn to end) or {@link #ADE_ENTER_STEER} (it goes into the turn; docs/ade-sessions.md).
     */
    private String adeEnterDuringTurn = ADE_ENTER_QUEUE;
    /**
     * What the branch of a new ADE session's worktree starts with ({@code agent/fix-login}); may be empty. Only new
     * worktrees take it: a session finds its own by the branch its record names (docs/ade-worktrees.md).
     */
    private String adeBranchPrefix = ADE_BRANCH_PREFIX_DEFAULT;
    /** An ADE session is archived when its pull request merges (its worktree is left; removing it is its own step). */
    private boolean adeArchiveOnMerge = true;
    /** When the ADE posts a desktop notification for a session waiting on you: one of {@link #ADE_NOTIFY_CHOICES}. */
    private String adeNotifyNeedsYou = ADE_NOTIFY_NOT_VIEWING;
    /** When the ADE posts a desktop notification for a session whose turn ended. */
    private String adeNotifyDone = ADE_NOTIFY_NOT_VIEWING;
    /** When the ADE posts a desktop notification for a session whose turn failed. */
    private String adeNotifyFailed = ADE_NOTIFY_NOT_VIEWING;
    /** Auto-fix turns per pull request in a rolling hour, 1 to 10 (docs/ade-autofix.md, D6). */
    private int adeAutofixPerHour = ADE_AUTOFIX_PER_HOUR;
    /** Auto-fix stops once the same check fails on this many heads it pushed, 2 to 10 (D6). */
    private int adeAutofixStopAfter = ADE_AUTOFIX_STOP_AFTER;
    /** Whether a merge conflict with the base wakes a chat Auto-fix watches (D1). */
    private boolean adeAutofixConflicts = true;
    /** Whose review comments wake a chat Auto-fix watches: one of {@link #ADE_AUTOFIX_COMMENT_CHOICES} (D2). */
    private String adeAutofixComments = ADE_AUTOFIX_COMMENTS_WRITE;
    /** Check names (globs, {@code *} and {@code ?}, comma-separated) Auto-fix never acts on, in every project (D12). */
    private String adeAutofixIgnoredChecks = "";
    /** Turn Auto-fix on for a pull request opened or adopted from the ADE (D11). */
    private boolean adeAutofixNewPrs = false;
    /** When the ADE posts a desktop notification for what Auto-fix did: pushed, held, paused or stopped. */
    private String adeNotifyAutofix = ADE_NOTIFY_NOT_VIEWING;
    /** When the ADE posts a desktop notification as an Auto-fix turn starts (never, by default). */
    private String adeNotifyAutofixStarted = ADE_NOTIFY_OFF;
    /**
     * The mode a new ADE session starts in, by agent id ({@code claude-cli} → {@code auto}): the New session dialog's
     * last choice for that agent. An agent absent starts in its own default.
     */
    private Map<String, String> adeStartModes = new LinkedHashMap<>();
    /** The model a new ADE session starts with, by agent id; absent: the agent's own default. */
    private Map<String, String> adeStartModels = new LinkedHashMap<>();
    /**
     * The modes each agent offered when its session last opened in the ADE, by agent id, each mode's id to its name in
     * the agent's order: what the New session dialog offers before the agent runs (modes are known only after
     * {@code session/new}).
     */
    private Map<String, Map<String, String>> adeKnownModes = new LinkedHashMap<>();
    /** The models each agent offered when its session last opened in the ADE, as {@link #adeKnownModes}. */
    private Map<String, Map<String, String>> adeKnownModels = new LinkedHashMap<>();
    /**
     * The program of the ADE's browser (docs/ade-browser.md): a Chrome, Edge, Chromium, Brave or Vivaldi to start
     * headless. Blank: the first of those found.
     */
    private String adeBrowserProgram = "";
    /** Language servers may read encrypted files' decrypted text (off: their text stays in Editora). */
    private boolean encryptionLanguageServers = false;
    /** Fingerprints of the people most recently encrypted for, newest first: the recipient picker lists them early. */
    private List<String> encryptionRecentRecipients = new ArrayList<>();
    /** Exclude files/folders matched by the project's {@code .gitignore} from Find in Files (default on). */
    private boolean searchRespectGitignore = true;
    /** HTTP Client support (run {@code .http} requests via the built-in JDK HTTP client): on by default. */
    private boolean httpClientSupport = true;
    /**
     * Run the JavaScript response handlers ({@code > {% … %}}, {@code > ./check.js}) of {@code .http} requests on
     * Node.js — only from trusted folders: on by default.
     */
    private boolean httpScriptsEnabled = true;
    /** The Node.js that runs HTTP response handlers: blank = {@code node} on the PATH. */
    private String httpNodePath = "";
    /**
     * The Node.js Run, run configurations, Debug, npm scripts and the TypeScript server use (and HTTP response
     * handlers when {@link #httpNodePath} is blank): blank = automatic — a {@code .nvmrc}/{@code .node-version}
     * version nvm has, else {@code node} on the PATH (see {@code toolchain/NodeRuntimes}).
     */
    private String nodePath = "";
    /**
     * The jkit program (jkit-project.dev) Editora drives for the project's JDK, Maven, Gradle, sbt and GraalVM:
     * blank = automatic, {@code jkit} on the PATH or where its packages install it.
     */
    private String jkitPath = "";
    /**
     * Let the TypeScript server download type definitions for plain JavaScript (automatic type acquisition: runs
     * {@code npm install} against the registry into {@code ~/.cache/typescript}): off by default.
     */
    private boolean typescriptTypeAcquisition = false;
    /**
     * tsserver's heap limit in MiB, sent to typescript-language-server as {@code maxTsServerMemory} (Node's
     * {@code --max-old-space-size}): 0 = Node's default (4 GB on a 64-bit machine with 16 GB or more). Raised for a
     * project too large for that heap, where tsserver otherwise aborts with no diagnostics.
     */
    private int typescriptMaxMemory = 0;
    /**
     * Run the project's own ESLint ({@code node_modules/.bin/eslint}) on JavaScript and TypeScript files of a
     * trusted folder that has an ESLint configuration, and show its problems: on by default (it runs only there).
     */
    private boolean eslintEnabled = true;
    /** After an explicit save of a JS/TS file, apply ESLint's fixes and save again if that changed it. Off by default. */
    private boolean eslintFixOnSave;
    /**
     * What formats JavaScript and TypeScript: one of {@link #JS_FORMATTERS} — {@code auto} = the project's own
     * Prettier or Biome when it has one (trusted folders), else the TypeScript server.
     */
    private String jsFormatter = "auto";
    /** After an explicit save of a JS/TS file, format it and save again if that changed it. Off by default. */
    private boolean jsFormatOnSave;
    /** After an explicit save of a JS/TS file, organize its imports through the TypeScript server. Off by default. */
    private boolean jsOrganizeImportsOnSave;
    /** After an explicit save of a Python file, format it with Ruff or Black and save again if that changed it. Off by default. */
    private boolean pythonFormatOnSave;
    /**
     * After an explicit save, format the file with its language server, where the server formats, and save again:
     * every language but Java, JavaScript/TypeScript and Python, which have settings of their own. Off.
     */
    private boolean lspFormatOnSave;
    /** Tab expands an Emmet abbreviation ({@code ul>li*3}) in HTML where no snippet's trigger ends. On. */
    private boolean emmet = true;
    /** Plugin ids whose decorations (plugin API level 2) are not drawn: Settings → Plugins, "Show decorations". */
    private List<String> pluginDecorationsOff = new ArrayList<>();
    /** Language ids {@link #lspFormatOnSave} leaves alone ({@code lsp.toggleFormatOnSaveForLanguage}). */
    private List<String> lspFormatOnSaveOff = new ArrayList<>();
    /**
     * Show code coverage from the coverage reports the project's tools wrote (LCOV, Cobertura, JaCoCo, Go): marks in
     * the gutter and the file's percentage in the status bar. On; nothing shows where no report is found.
     */
    private boolean coverage = true;
    /** Your name in live-collaboration sessions; blank: {@link #authorName}, else "Host". */
    private String collabName = "";
    /** The SHA-256 fingerprint of the SSH key Live Collab: Join selects first; blank: the first one found. */
    private String collabKey = "";
    /** The port a shared session listens on (1–65535); 0: any free port. */
    private int collabPort = 0;
    /** The address a shared session listens on; blank: every interface. */
    private String collabBindAddress = "";
    /** The address invitations point guests to; blank: this machine's first site-local IPv4 address. */
    private String collabInviteAddress = "";
    /** How long a participant's name flag stays up after they last typed or moved, in milliseconds (0–30,000). */
    private int collabFlagMillis = 3_000;
    /** How long text someone else typed stays tinted in their colour, in milliseconds (0–30,000). */
    private int collabWashMillis = 2_500;
    /** Seconds one HTTP response handler may run before it is stopped (1–600). */
    private int httpScriptTimeoutSeconds = 10;
    /**
     * Show each {@code .http} request's last result after its method/URL line, and colour its ▶ by the outcome: on
     * by default.
     */
    private boolean httpInlineResults = true;
    /** HTML Live Preview (serve an HTML file over a loopback HttpServer + open it in a browser): on by default. */
    private boolean htmlPreviewSupport = true;
    /** The last-used browser id for the HTML preview ({@code ""} until the user picks one). */
    private String htmlPreviewBrowser = "";
    /** Server-log viewer (level highlighting + tail-follow + huge-log tail load) for {@code .log} files: on by default. */
    private boolean logViewer = true;
    /** CSV/TSV grid preview tool window (read-only spreadsheet view of {@code .csv}/{@code .tsv}): on by default. */
    private boolean csvPreview = true;
    /** Rainbow per-column coloring in the editor for {@code .csv}/{@code .tsv} files: on by default. */
    private boolean csvRainbow = true;
    /** Tint each bracket by nesting depth (VS Code's bracket-pair colorization): on by default, as there. */
    private boolean bracketColors = true;
    /** Structured-data preview (JSON/YAML/TOML tree + OpenAPI/Swagger docs) in the 3-mode view: on by default. */
    private boolean structuredPreview = true;
    /** Rendered image preview for .svg files in the 3-mode view: on by default (JSVG, no external tool). */
    private boolean svgPreview = true;
    /** Crontab schedule preview (English decode + next run times) in the 3-mode view: on by default. */
    private boolean crontabPreview = true;
    /** fstab mount preview (per-line plain-English decode of /etc/fstab) in the 3-mode view: on by default. */
    private boolean fstabPreview = true;
    /** systemd unit preview (directive glosses + OnCalendar decode) in the 3-mode view: on by default. */
    private boolean systemdPreview = true;
    /** SSH client-config preview (per-Host connection summary) in the 3-mode view: on by default. */
    private boolean sshConfigPreview = true;
    /** Jupyter notebook preview (cells, outputs) of .ipynb files in the 3-mode view: on by default. */
    private boolean notebookPreview = true;
    /** Dockerfile stage preview (per-stage digest) in the 3-mode view: on by default. */
    private boolean dockerfilePreview = true;
    /** GitHub Actions workflow preview (triggers + jobs digest, content-detected YAML): on by default. */
    private boolean githubActionsPreview = true;
    /** Maven pom.xml summary preview (properties/dependencies/plugins, instead of the XML tree): on by default. */
    private boolean pomPreview = true;
    /**
     * Draw the menu bar inside the window's own title bar ({@code StageStyle.EXTENDED}), reclaiming a
     * whole row of chrome. On by default (Pauta WIN-03: the family starts with the menu in the title bar on
     * Windows and Linux); off falls back to a decorated window with the menu bar below the title bar. macOS
     * ignores it, its menus being in the system menu bar — see {@code ui/ExtendedWindow}. Read once per window
     * at construction, so it applies on restart. Existing configs that stored the old default are moved to it
     * by {@code ConfigMigrations.extendedWindowOn} (v177 → v178).
     */
    private boolean extendedWindow = true;
    /**
     * Pin the enclosing scope headers above the viewport as you scroll (VS Code's sticky scroll): on by
     * default. Suppressed in large-file mode along with the other per-viewport work.
     */
    private boolean stickyScroll = true;
    /**
     * The server-free project symbol index behind "Go to Symbol in Project": on by default, but built
     * lazily on first use, so an install that never asks it anything never pays for it.
     */
    private boolean symbolIndex = true;
    /**
     * Make the command palette's chord open Search Everywhere instead: off by default. Search Everywhere
     * is a superset of the palette, but which picker {@code M-x} opens is muscle memory, so the swap is
     * something a user opts into rather than something a release does to them.
     */
    private boolean paletteUsesSearchEverywhere = false;
    /** Auto-rename the paired HTML/XML tag when a tag name is edited: on by default. */
    private boolean autoRenameTag = true;

    private boolean autoFill = false; // Emacs auto-fill-mode: break prose lines at the fill column as you type
    /** Auto-close HTML/XML tags (typing an open tag's {@code >} inserts the closer): on by default. */
    private boolean autoCloseTags = true;
    /**
     * Editora's own HTML markup check — unclosed elements, stray end tags, links to missing files — on an HTML page,
     * with or without its language server: on by default.
     */
    private boolean htmlMarkupChecks = true;
    /** MCP server (expose live editor state + the command registry to an LLM agent over a loopback
     *  HTTP JSON-RPC endpoint, gated by a bearer token): off by default. */
    private boolean mcpSupport = false;
    /**
     * Every MCP agent edit ({@code edit_buffer}) shown as a proposal to accept or reject first; off: applied at once.
     * On by default since v191, existing installs included.
     */
    private boolean mcpEditsNeedApproval = true;
    /**
     * Every command an MCP agent runs ({@code execute_command}) asked about first, unless it is in
     * {@link #mcpAllowedCommands}: a command can run a program, write files or push. On by default (v191).
     */
    private boolean mcpCommandsNeedApproval = true;
    /** Command ids the user answered "Always Allow" for: an MCP agent runs them without asking. */
    private List<String> mcpAllowedCommands = new ArrayList<>();
    /**
     * The AI agent's permission requests the user answered "Always allow in this project", by project folder
     * ({@link PathKeys#key}): each a rule key of {@code com.editora.agent.PermissionScopes} ({@code shell:git status},
     * {@code edit:project}). Settings → AI Agent lists them and takes them back. Kept here, in the editor's own
     * configuration, never in the project, which the agent can write.
     */
    private Map<String, List<String>> agentAllowRules = new LinkedHashMap<>();
    /** Experimental: Claude Code may connect to a window as to an IDE (a lock file in ~/.claude/ide). Off. */
    private boolean claudeIdeTrial = false;
    /** Master AI kill switch: off by default. When off, {@link #agentSupport}/{@link #aiSupport} (and
     *  everything they gate — the AI Agent chat window, commit-message generation, explain/rewrite
     *  selection, inline ghost-text completion) are effectively disabled regardless of their own
     *  settings, mirroring the autocomplete master/sub-toggle pattern. Deliberately does not cover
     *  {@link #mcpSupport} — that lets an *external* agent drive Editora, not Editora calling out to AI. */
    private boolean aiEnabled = false;
    /** Embedded AI agent (an ACP agent — e.g. Claude Code — in the AI Agent chat tool window): off by
     *  default. The agent is an external, user-installed CLI, never bundled. */
    private boolean agentSupport = false;
    /** The ACP agent command (tokenized, quote-aware); blank = {@code claude-agent-acp} on PATH — specifically CLAUDE's command override (kept under its original name to avoid migrating existing user data). */
    private String agentCommand = "";
    // Per-client command overrides for the other ACP agents (blank = that agent's registry default).
    // (Claude's override stays the pre-existing agentCommand field above, to avoid migrating existing data.)
    private String geminiAgentCommand = "";
    private String copilotAgentCommand = "";
    private String codexAgentCommand = "";
    private String qwenAgentCommand = "";
    private String opencodeAgentCommand = "";
    private String lmstudioAgentCommand = "";
    /** The Claude Code CLI agent's program (and any arguments before Editora's): "" finds {@code claude}. */
    private String claudeCliAgentCommand = "";
    /** The persisted active ACP agent client id (blank = "claude" via AcpAgentRegistry.from). Mirrors aiProvider. */
    private String agentClient = "";
    /** Prefix each agent prompt with a one-line "Context: &lt;path&gt;, cursor at line N[, selected:
     *  &quot;…&quot;]" header (not shown as if the user typed it) so the agent knows the active buffer
     *  without asking: on by default. */
    private boolean agentIncludeContext = true;
    /** The AI Agent panel's agent gets Editora's own MCP tools (while the MCP server is on). On. */
    private boolean agentEditoraTools = true;
    /**
     * With Editora's tools offered, the Claude Code CLI agent is asked (a few lines appended to its system prompt) to
     * prefer them where they fit: diagnostics, language-server navigation, test results, Local History. On.
     */
    private boolean agentPreferEditoraTools = true;
    /**
     * A desktop notification when the AI Agent of a window you are not using asks you something or finishes its
     * turn (a chat in a worktree's window, say). On.
     */
    private boolean agentNotify = true;
    /** AI actions via an API provider or Codex (commit-message generation, explain/rewrite): off by default. */
    private boolean aiSupport = false;
    /** AI action model id; blank = provider default (claude-opus-4-8 for Anthropic, Codex default for Codex). */
    private String aiModel = "";
    /** Anthropic API key override; blank = the ANTHROPIC_API_KEY environment variable. Per-provider: this is the
     *  Anthropic key only, so switching to the OpenAI provider never sends it to that endpoint (see
     *  {@link #getApiKeyFor}). The three key fields are read from an older settings.json and never written to one
     *  ({@code WRITE_ONLY}: Jackson sets them, never serializes them): {@link ApiKeyVault} moves what they hold to
     *  the system keychain or its encrypted file (SET-13, Pauta 6.2.0). Without a vault they hold a key for the
     *  session only. */
    @com.fasterxml.jackson.annotation.JsonProperty(access = JsonProperty.Access.WRITE_ONLY)
    private String aiApiKey = "";
    /** The OpenAI-compatible provider's API key override (a hosted OpenAI-compatible host — OpenRouter,
     *  Together, Groq — needs one; a local LM Studio/Ollama server does not). Kept separate from
     *  {@link #aiApiKey} so a key configured for one provider is never disclosed to the other's endpoint. */
    @com.fasterxml.jackson.annotation.JsonProperty(access = JsonProperty.Access.WRITE_ONLY)
    private String aiApiKeyOpenai = "";
    /** AI inline ghost-text completion (a short continuation after a typing pause): off by default;
     *  effective only when {@link #aiSupport} is on and an API key is available. */
    private boolean aiInlineCompletion = false;
    /** The model for inline completion; blank = the built-in default (claude-haiku-4-5 — latency). */
    private String aiCompletionModel = "";
    /** The AI provider: {@code "anthropic"} (default), {@code "openai"} for a compatible HTTP server,
     *  {@code "lmstudio"} for isolated Bionic settings, {@code "codex"} for the ACP adapter, or
     *  {@code "claude_cli"} for the Claude Code CLI (the user's Claude plan). */
    private String aiProvider = "";
    /** The Anthropic (and Codex) endpoint URL; blank = Anthropic's API. */
    private String aiEndpoint = "";
    /** The OpenAI-compatible provider's endpoint, model and inline model, kept apart from the Anthropic ones
     *  ({@link #aiEndpoint}, {@link #aiModel}, {@link #aiCompletionModel}): with one shared endpoint, switching
     *  provider sent the Anthropic key to the OpenAI-compatible server (and the other way round). */
    private String aiEndpointOpenai = "";

    private String aiModelOpenai = "";
    private String aiCompletionModelOpenai = "";
    /** LM Studio / Bionic configuration shared by AI actions and the OpenCode ACP preset.
     * Kept separate so selecting local inference never reuses a cloud endpoint, model, or credential. */
    private String aiLmStudioEndpoint = "";

    private String aiLmStudioModel = "";
    private String aiLmStudioCompletionModel = "";

    @com.fasterxml.jackson.annotation.JsonProperty(access = JsonProperty.Access.WRITE_ONLY)
    private String aiApiKeyLmstudio = "";
    /** Codex's model id (blank = the Codex default). Its own field: it shared the Anthropic one. */
    private String aiModelCodex = "";
    /** The Claude Code CLI's model for AI Actions (blank = the CLI's own default). */
    private String aiModelClaudeCli = "";
    /**
     * Whether the AI keys were moved to the system keychain ({@link ApiKeyVault}). Kept so that a session in which
     * the keychain does not answer can say the keys are there, not lost.
     */
    private boolean aiApiKeysInKeychain = false;
    /**
     * The Editora Agent's model provider: {@code deepseek}, {@code openrouter}, {@code lmstudio} or {@code custom}
     * (see {@code ai.AgentProviders}). Its own settings, never shared with AI Actions.
     */
    private String agentProvider = "deepseek";
    /** The agent's chat-completions endpoint; blank uses the provider's own. */
    private String agentEndpoint = "";
    /** The agent's model id; blank uses the provider's default model. */
    private String agentModel = "";
    /** What one agent chat may spend, in US dollars, before it stops and asks; 0 = no cap. */
    private double agentCostCapUsd = 0.50;
    /** The agent's key, read from an older or hand-edited file only: it lives in the vault. */
    @com.fasterxml.jackson.annotation.JsonProperty(access = JsonProperty.Access.WRITE_ONLY)
    private String agentApiKey = "";
    /** The Editora Agent's keys per provider when no vault is open: for the session only, never saved. */
    @JsonIgnore
    private final transient java.util.Map<KeySlot, String> sessionAgentKeys =
            new java.util.concurrent.ConcurrentHashMap<>();

    /** Where the AI keys live this session; null (no vault opened) means the fields above, for the session only. */
    @JsonIgnore
    private transient @Nullable ApiKeyVault apiKeyVault;
    /**
     * Debugging (DAP) master switch, for every debugger: Java, Python ({@link #pythonDebugEnabled}) and JavaScript
     * ({@link #jsDebugEnabled}). On by default since 0.27.1 — each debugger self-gates on its adapter being found.
     * Java debugging also needs LSP on, the java server enabled/detected and the java-debug plugin jar.
     */
    private boolean debugSupport = true;
    /**
     * Java debugging: Editora starts the debugged program itself (as the Run console does) instead of
     * leaving that to the debug adapter inside jdtls, so the program has a standard input — lines typed in
     * the Debug console reach it. On by default; off restores the adapter-started program, which cannot be
     * typed to. Only a launch is affected, not an attach, and not the Python/JavaScript adapters.
     */
    private boolean debugProgramConsole = true;
    /**
     * With {@link #debugProgramConsole}: the program Editora starts for a debug session runs in a Terminal tab (a
     * real terminal, for programs that draw on the screen or read keys) instead of the Debug console. Off by default.
     */
    private boolean debugProgramInTerminal = false;
    /**
     * Java debugging: when a saved change reaches the running program (hot code replace) — {@code auto} on
     * every save during a session, {@code manual} only on Debug: Apply Code Changes, {@code off} never on its
     * own (the command still applies). Read by {@code DapManager.CodeReplaceMode.of}.
     */
    private String debugHotCodeReplace = "auto";
    /** Integrated terminal: the shell a new tab runs (blank = the login shell, {@code $SHELL -l}). */
    private String terminalShell = "";
    /** Integrated terminal: lines of history kept above the screen (applies from the next tab). */
    private int terminalScrollback = 5000;
    /** Integrated terminal: text size, 0 = the editor's. The face is always the editor's. */
    private int terminalFontSize = 0;
    /** Integrated terminal: the cursor shape a program has not asked to change ({@code block|underline|bar}). */
    private String terminalCursor = "block";
    /** Integrated terminal: flash on the bell character. */
    private boolean terminalBell = true;
    /** Integrated terminal: ask before closing a tab whose shell is running a program. */
    private boolean terminalConfirmClose = true;
    /**
     * Integrated terminal: start bash and zsh with Editora's shell integration, so the terminal knows the shell's
     * directory (links, New Terminal Here) and where each command's output is. Users' own files are not changed.
     */
    private boolean terminalShellIntegration = true;
    /** Integrated terminal: paint keystrokes before a slow shell echoes them (only once echoes take over 100 ms). */
    private boolean terminalTypeAhead = true;
    /** "Open in Terminal" starts the system's terminal application instead of a tab in the Terminal tool window. */
    private boolean terminalUseExternal = false;
    /**
     * macOS: the Option key is Meta in a terminal (ESC + key, readline's M-b/M-f) instead of composing characters.
     * Off by default, as in Terminal.app: on many layouts @ [ ] { } | ~ are Option chords. Alt is always Meta on
     * Linux and Windows, where AltGr composes.
     */
    private boolean terminalMacOptionIsMeta = false;
    /** Ask before pasting several lines into a program that has not turned on bracketed paste. */
    private boolean terminalConfirmMultilinePaste = true;
    /** Integrated terminal: a selection goes to the clipboard as soon as it is made. */
    private boolean terminalCopyOnSelect = false;
    /** Integrated terminal: programs may put text on the clipboard (OSC 52). They can never read it. */
    private boolean terminalClipboardWrites = true;
    /** Integrated terminal: a program's notification (OSC 9, OSC 777) reaches the desktop. Its tab is marked anyway. */
    private boolean terminalNotifications = true;
    /**
     * Integrated terminal: its colour scheme, by name ({@code TerminalThemes.NAMES}); blank uses the editor theme's
     * colours. A name this version does not know also follows the editor theme.
     */
    private String terminalTheme = "";

    /** The most scrollback a terminal keeps: about a megabyte per thousand lines, per tab. */
    public static final int TERMINAL_SCROLLBACK_MAX = 50_000;

    /**
     * The commands a focused terminal still lets through; every other key goes to the shell. Exact ids or
     * {@code prefix.*}. Mirrors {@code TerminalKeys.DEFAULT_IDE_COMMANDS} (a test keeps them equal).
     */
    public static final List<String> DEFAULT_TERMINAL_IDE_COMMANDS =
            List.of("tool.*", "palette.show", "search.everywhere", "terminal.*");

    private List<String> terminalIdeCommands = new ArrayList<>(DEFAULT_TERMINAL_IDE_COMMANDS);
    /**
     * Java debugging: Step Into skips JDK classes and synthetic methods (java-debug's step filters) — what
     * IntelliJ and VS Code do by default. Off steps into everything, JDK internals included.
     */
    private boolean debugStepFilters = true;
    /** Java debugging: a class's static fields are shown among the variables (java-debug hides them otherwise). */
    private boolean debugShowStatics = true;
    /**
     * Java debugging: objects show their {@code toString()} in Variables ({@code Point[x=3, y=4]}), which runs the
     * program's own code at every stop (java-debug's {@code showToString}). Off shows {@code Type@id}, as IntelliJ's
     * "Enable toString() object view" does when cleared.
     */
    private boolean debugShowToString = true;
    /**
     * Java debugging: a breakpoint, exception or step stops every thread of the program, and Continue resumes them
     * all (java-debug's {@code suspendAllThreads}; IntelliJ's "Suspend: All"). Off stops only the thread that hit it.
     */
    private boolean debugSuspendAllThreads = false;

    /**
     * The browser web pages are debugged in (a {@link com.editora.web.Browsers} id: Chrome, Edge or another
     * Chromium browser); {@code ""} picks one ({@link com.editora.dap.BrowserLaunch#pick}).
     */
    private String debugBrowser = "";
    /**
     * Python debugging: a subprocess the program starts ({@code multiprocessing}, {@code subprocess} running Python)
     * is debugged too, in a session of its own (debugpy's {@code subProcess}). Off, subprocesses run without the
     * debugger, as before.
     */
    private boolean debugPythonSubprocesses = true;
    /**
     * Python: breakpoints in Django and Jinja templates — "auto" (each engine's when the project uses it), "on" or
     * "off" ({@code PythonTemplates}): debugpy's {@code django} and {@code jinja} switches.
     */
    private String debugPythonTemplates = "auto";
    /** Debug History: how many stops a session keeps to go back to (0 = none). In memory only, never saved. */
    private int debugHistoryStops = 200;
    /**
     * The time limit, in seconds, on an evaluation that runs the program (a watch, the Debug console, a hover): a call
     * that never returns is stopped by the debugger and the program stays paused where it was. Told to GDB and
     * debugpy as a session starts ({@code EvaluationLimits}); 0 leaves each debugger to its own.
     */
    private int debugEvaluationTimeLimit = 10;
    /** Go: the runtime's own goroutines are left out of the Threads view (Delve's {@code hideSystemGoroutines}). */
    private boolean debugGoHideRuntimeGoroutines = true;
    /**
     * Go: the pprof label keys a goroutine's name in the Threads view shows, separated by commas ({@code *}: every
     * label it has; "": none). Delve's {@code showPprofLabels}.
     */
    private String debugGoPprofLabels = "*";
    /** Go: Delve's goroutine filter for the Threads view ({@code -with label job=*}; "": every goroutine). */
    private String debugGoGoroutineFilter = "";
    /**
     * Visual Studio's PerfTips: after a step or Continue, the time the program ran until it stopped, shown faintly
     * after the line it stopped on.
     */
    private boolean debugStepTiming = true;

    /**
     * Type renderers: how the debugger shows a value of a type, as an expression of the value and its children as
     * named expressions (IntelliJ's Java Type Renderers). See {@link com.editora.dap.TypeRenderer}.
     */
    private List<TypeRenderer> debugTypeRenderers = new ArrayList<>();

    /**
     * Don't step into: classes, modules, functions or files that Step Into goes over, for every language or one. See
     * {@link com.editora.dap.StepFilters}.
     */
    private List<StepFilter> debugStepFilterList = new ArrayList<>();
    /**
     * Java debugging: the exception classes the exception breakpoints are limited to, separated by commas
     * (e.g. {@code java.lang.IllegalStateException}); blank = every exception.
     */
    private String debugExceptionTypes = "";
    /** Path to the {@code com.microsoft.java.debug.plugin-*.jar} (a jar, or a dir to scan); blank =
     *  auto-detect common install locations (VS Code java extension, mason, …). */
    private String javaDebugPluginPath = "";
    /** Python debugging (debugpy over stdio): on by default, only effective when the master
     *  {@code debugSupport} is on and debugpy is importable by the configured/PATH python. */
    private boolean pythonDebugEnabled = true;
    /** Python interpreter that runs {@code -m debugpy.adapter}; blank = resolve "python3" on PATH. */
    private String pythonDebugCommand = "";
    /** JavaScript (Node) debugging (vscode-js-debug over a socket): on by default, only effective when
     *  {@code debugSupport} is on and the js-debug {@code dapDebugServer.js} + node are found. */
    private boolean jsDebugEnabled = true;
    /** Path to vscode-js-debug's {@code dapDebugServer.js} (or a dir to scan); blank = auto-detect
     *  (Editora's plugins dir, mason, VS Code js-debug extension). */
    private String jsDebugPath = "";
    /** Go debugging (Delve's {@code dlv dap}): on by default, only effective when {@code debugSupport} is on and Delve
     *  is found. */
    private boolean goDebugEnabled = true;
    /** Delve's {@code dlv} (a path, or a command on the PATH); blank = {@code dlv} on the PATH (with {@code ~/go/bin}). */
    private String goDebugPath = "";
    /** Rust debugging (CodeLLDB): on by default, only effective when {@code debugSupport} is on and CodeLLDB is found. */
    private boolean rustDebugEnabled = true;
    /** CodeLLDB's {@code codelldb} (the program, or its extension's folder); blank = Editora's install, VS Code's, PATH. */
    private String rustDebugPath = "";
    /** C and C++ debugging (CodeLLDB, the one Rust's path names): on by default. */
    private boolean cppDebugEnabled = true;
    /** C and C++'s debugger: {@code codelldb} (the default, Rust's) or {@code gdb} (GDB's own DAP mode). */
    private String cppDebugger = "codelldb";
    /** GDB ({@code gdb}, 14 or later, for its DAP mode); blank = {@code gdb} on the PATH. */
    private String gdbPath = "";
    /** C# debugging (netcoredbg): on by default, only effective when {@code debugSupport} is on and netcoredbg is found. */
    private boolean csharpDebugEnabled = true;
    /** netcoredbg (the program, or its folder); blank = Editora's install, a VS Code extension's, the PATH. */
    private String csharpDebugPath = "";
    /** Ruby debugging (the debug gem's rdbg): on by default, only effective when rdbg is found. */
    private boolean rubyDebugEnabled = true;
    /** rdbg; blank = {@code rdbg} on the PATH or where the gem put it. */
    private String rubyDebugPath = "";
    /** PHP debugging (Xdebug through vscode-php-debug): on by default, only effective when the adapter is found. */
    private boolean phpDebugEnabled = true;
    /** vscode-php-debug's {@code phpDebug.js} (or its folder); blank = Editora's install, VS Code's extension. */
    private String phpDebugPath = "";
    /** Bash debugging (bashdb through vscode-bash-debug): on by default, only effective when the adapter is found. */
    private boolean bashDebugEnabled = true;
    /** vscode-bash-debug's {@code bashDebug.js} (or its folder); blank = Editora's install, VS Code's extension. */
    private String bashDebugPath = "";
    /** Lua debugging (local-lua-debugger): on by default, only effective when the adapter is found. */
    private boolean luaDebugEnabled = true;
    /** local-lua-debugger's {@code debugAdapter.js} (or its folder); blank = Editora's install, VS Code's extension. */
    private String luaDebugPath = "";
    /** Firefox debugging (vscode-firefox-debug): on by default, only effective when the adapter is found. */
    private boolean firefoxDebugEnabled = true;
    /** vscode-firefox-debug's {@code adapter.bundle.js} (or its folder); blank = Editora's install, VS Code's extension. */
    private String firefoxDebugPath = "";
    /** Elixir debugging (ElixirLS's debug adapter): on by default, only effective when ElixirLS is found. */
    private boolean elixirDebugEnabled = true;
    /** ElixirLS's {@code debug_adapter.sh} (or its folder); blank = Editora's install, VS Code's extension. */
    private String elixirDebugPath = "";
    /** PowerShell debugging (PowerShell Editor Services): on by default, only effective when PSES is found. */
    private boolean powershellDebugEnabled = true;
    /** PSES's {@code Start-EditorServices.ps1} (or its release's folder); blank = Editora's install, VS Code's extension. */
    private String powershellDebugPath = "";
    /** Dart and Flutter debugging (the SDK's own adapters): on by default, only effective when {@code dart} is found. */
    private boolean dartDebugEnabled = true;
    /** {@code dart} (its {@code debug_adapter}); blank = {@code dart} on the PATH. */
    private String dartDebugPath = "";
    /** {@code flutter} (its {@code debug_adapter}, for a Flutter app's file); blank = {@code flutter} on the PATH. */
    private String flutterDebugPath = "";
    /** The device a Flutter app is run and debugged on ({@code flutter devices}); blank = this computer's desktop. */
    private String flutterDevice = "";
    /**
     * Language Server Protocol support (code intelligence through each language's server): on by default since
     * 0.27.1. Each server self-gates on being installed, and the install banner offers the missing ones. Off, a new
     * user opening a Java or TypeScript file was never told it existed. A server that runs a folder's build to load
     * it waits for that folder's trust ({@code lsp.UntrustedBuilds}).
     */
    private boolean lspSupport = true;
    /** Show the in-editor "install language support?" banner when an enabled language's server is missing
     *  (Java/Python/JS LSP, or the Mermaid CLI). Default on; the user can silence the nudge. */
    private boolean lspInstallPrompts = true;
    /** Command to launch the Java language server (JDT LS); blank = resolve "jdtls" on PATH. */
    private String javaLspCommand = "";

    private String typescriptLspCommand = "";
    private String pythonLspCommand = "";
    private String xmlLspCommand = "";
    private String jsonLspCommand = "";
    private String bashLspCommand = "";
    private String yamlLspCommand = "";
    private String goLspCommand = "";
    private String rustLspCommand = "";
    private String phpLspCommand = "";
    private String rubyLspCommand = "";
    private String clangdLspCommand = "";
    private String htmlLspCommand = "";
    private String cssLspCommand = "";
    private String kotlinLspCommand = "";
    private String groovyLspCommand = "";
    private String springBootLspCommand = "";
    private String scalaLspCommand = "";
    private String clojureLspCommand = "";
    private String luaLspCommand = "";
    private String dartLspCommand = "";
    private String elixirLspCommand = "";
    private String powershellLspCommand = "";
    private String dockerfileLspCommand = "";
    private String sqlLspCommand = "";
    private String terraformLspCommand = "";
    private String tomlLspCommand = "";
    private String csharpLspCommand = "";
    private String typstLspCommand = "";
    private String astroLspCommand = "";
    /** The Maven-aware pom.xml server (JVM lemminx + lemminx-maven). Blank until the install recipe writes the
     *  {@code java -cp "<dir>/*" org.eclipse.lemminx.XMLServerLauncher} command; blank ⇒ not installed. */
    private String mavenPomLspCommand = "";

    // --- bash-language-server's own settings (its "bashIde" configuration section) ------------------------
    /** ShellCheck executable; blank = the one Editora installed (plugins/tools/shellcheck), else "shellcheck". */
    private String bashShellcheckPath = "";
    /** Extra ShellCheck arguments (e.g. {@code --severity=warning}); the server adds --shell/--format/-x. */
    private String bashShellcheckArguments = "";
    /** shfmt executable; blank = the one Editora installed (plugins/tools/shfmt), else "shfmt". */
    private String bashShfmtPath = "";
    /** shfmt's dialect: auto, bash, posix, mksh or bats. */
    private String bashShfmtDialect = "auto";

    private boolean bashShfmtSimplify;
    private boolean bashShfmtBinaryNextLine;
    private boolean bashShfmtCaseIndent;
    private boolean bashShfmtFuncNextLine;
    private boolean bashShfmtSpaceRedirects;
    private boolean bashShfmtKeepPadding;
    /** Use only these options, even when an .editorconfig carries shfmt properties. */
    private boolean bashShfmtIgnoreEditorconfig;
    /** Most workspace scripts the server reads in the background; 0 turns background analysis off. */
    private int bashBackgroundAnalysisMaxFiles = BASH_BACKGROUND_ANALYSIS_DEFAULT;
    /** Symbols from every workspace script, not only from sourced files (completion, rename, …). */
    private boolean bashIncludeAllWorkspaceSymbols;
    /** explainshell server for hover help on flags; blank = off (it receives the whole command line). */
    private String bashExplainshellEndpoint = "";
    /** Lint shell scripts with ShellCheck; off = the server is sent an empty ShellCheck path. */
    private boolean bashShellcheckEnabled = true;
    /** Format shell scripts with shfmt; off = the server is sent an empty shfmt path. */
    private boolean bashShfmtEnabled = true;
    /** A hint on {@code source} lines the server cannot follow (its enableSourceErrorDiagnostics). */
    private boolean bashSourceErrorDiagnostics = true;

    private boolean javaLspEnabled = true;
    private boolean typescriptLspEnabled = true;
    private boolean pythonLspEnabled = true;
    private boolean xmlLspEnabled = true;
    private boolean jsonLspEnabled = true;
    private boolean bashLspEnabled = true;
    private boolean yamlLspEnabled = true;
    private boolean goLspEnabled = true;
    private boolean rustLspEnabled = true;
    private boolean phpLspEnabled = true;
    private boolean rubyLspEnabled = true;
    private boolean clangdLspEnabled = true;
    private boolean htmlLspEnabled = true;
    private boolean cssLspEnabled = true;
    private boolean kotlinLspEnabled = true;
    private boolean groovyLspEnabled = true;
    private boolean springBootLspEnabled = true;
    /** The Spring Initializr New Spring Boot Project uses (a company's own); blank = {@link #DEFAULT_SPRING_INITIALIZR}. */
    private String springInitializrUrl = "";

    private boolean scalaLspEnabled = true;
    private boolean clojureLspEnabled = true;
    private boolean luaLspEnabled = true;
    private boolean dartLspEnabled = true;
    private boolean elixirLspEnabled = true;
    private boolean powershellLspEnabled = true;
    private boolean dockerfileLspEnabled = true;
    private boolean sqlLspEnabled = true;
    private boolean terraformLspEnabled = true;
    private boolean tomlLspEnabled = true;
    private boolean csharpLspEnabled = true;
    private boolean typstLspEnabled = true;
    private boolean astroLspEnabled = true;
    /** Whether the Maven-aware pom.xml server is enabled (only effective once installed — see
     *  {@link #mavenPomLspCommand} — and under the global LSP enable). */
    private boolean mavenPomLspEnabled = true;
    /** Whether lemminx-maven may search Maven Central (search.maven.org, sent what is typed) when completing
     *  pom.xml coordinates; off = completion from the local repository ({@code ~/.m2}) only. */
    private boolean mavenPomCentralIndex = false;
    /** Whether jdtls downloads every Maven or Gradle dependency's sources when it imports a project. */
    private boolean javaDownloadSources = false;
    /** Whether a Java file has offered {@link #javaDownloadSources} once (shown at a project's first healthy import). */
    private boolean javaSourcesOffered = false;
    /**
     * Whether the XML server (lemminx) may download the schemas, DTDs and RelaxNG grammars a file names over the
     * network: {@code never}, {@code trusted} (only for a file in a trusted folder) or {@code always}.
     */
    private String xmlSchemaDownloads = "trusted";
    /** How lemminx reports an XML file with no grammar: {@code ignore}, {@code hint} or {@code warning}. */
    private String xmlNoGrammar = "ignore";
    /** OASIS XML catalogs lemminx resolves schemas through (paths; a relative one is under each project root). */
    private List<String> xmlCatalogs = new ArrayList<>();
    /** File pattern (glob) → the schema/DTD/RelaxNG grammar lemminx binds such files to (a path or a URL). */
    private Map<String, String> xmlFileAssociations = new LinkedHashMap<>();
    /** XML Format Document wraps long text content at the fill column; off = text is left on its lines. */
    private boolean xmlFormatWrap = false;
    /**
     * The elements whose text the XML server's Format Document leaves exactly as written ({@code
     * xml.format.preserveSpace}); in the others it joins runs of spaces and line breaks. vscode-xml's list.
     */
    private List<String> xmlFormatPreserveSpace = new ArrayList<>(XML_PRESERVE_SPACE_DEFAULT);
    /** How XML Format Document lays out attributes: {@code preserve}, {@code splitNewLine}, {@code alignWithFirstAttr}. */
    private String xmlFormatSplitAttributes = "preserve";
    /** What XML Format Document does with empty elements: {@code ignore}, {@code collapse} or {@code expand}. */
    private String xmlFormatEmptyElements = "ignore";
    /** XML Format Document writes {@code <a />} (on) or {@code <a/>} (off). */
    private boolean xmlFormatSpaceBeforeEmptyCloseTag = true;
    /** The most XML elements Structure and folding list for one file ({@code xml.symbols.maxItemsComputed}). */
    private int xmlSymbolLimit = XML_SYMBOL_LIMIT_DEFAULT;
    /**
     * The column HTML Format Document wraps at ({@code html.format.wrapLineLength}); 0 = never wraps. A file's
     * EditorConfig {@code max_line_length} wins.
     */
    private int htmlFormatWrapLineLength = HTML_WRAP_LINE_LENGTH_DEFAULT;
    /** How HTML Format Document wraps attributes ({@code html.format.wrapAttributes}): one of {@link #HTML_WRAP_ATTRIBUTES}. */
    private String htmlFormatWrapAttributes = "auto";
    /** The elements whose content HTML Format Document leaves as written, comma-separated (VS Code's list). */
    private String htmlFormatContentUnformatted = HTML_CONTENT_UNFORMATTED_DEFAULT;
    /** The quotes an attribute completed by the HTML server gets: {@code doublequotes}, {@code singlequotes}, {@code empty}. */
    private String htmlAttributeQuotes = "doublequotes";
    /** The HTML server reports problems in embedded scripts. */
    private boolean htmlValidateScripts = true;
    /** The HTML server reports problems in embedded styles. */
    private boolean htmlValidateStyles = true;
    /** PDF export: include the line-number gutter (code PDFs). */
    private boolean pdfLineNumbers = true;
    /** PDF export: apply syntax-highlighting colors (code PDFs); off = plain monospace. */
    private boolean pdfSyntaxHighlighting = true;
    /** Print and PDF export: the footer of each page — the document name and "Page n of N". */
    private boolean pdfPageFooter = true;
    /**
     * PDF export page size: "letter" or "a4". A new installation starts with the paper of its region (see
     * {@link PdfPageSizes}); a stored value always wins.
     */
    private String pdfPageSize = PdfPageSizes.systemDefault();
    /** PDF export orientation: "portrait" (default) or "landscape". Text PDFs only — see the getter. */
    private String pdfOrientation = "portrait";
    /**
     * PDF export margins: "normal" (default — each writer's own margin, 40 pt for source text and 50 pt for
     * Markdown and tables), "narrow" or "wide". Text PDFs only.
     */
    private String pdfMargins = "normal";
    /** PDF export: the monospace size of a source-text PDF in points, 7–12 (default 9). */
    private int pdfCodeFontSize = DEFAULT_PDF_CODE_FONT_SIZE;

    /**
     * The user's own key bindings, once for every operating system: keymap id -&gt; command id -&gt; the chords
     * the user gave that command (an empty list: they unbound it). Chords are written as Windows and Linux
     * write them; a keymap with a macOS variant reads {@code C-} as {@code Cmd-} there. What each system's
     * keymap unbinds is worked out when it loads, from that system's own defaults, so nothing here is specific
     * to one system (see {@code com.editora.command.UserKeyBindings}).
     *
     * <p>Kept per keymap because a chord means something else in another keymap (CUA's {@code C-f} is Find,
     * Emacs' is forward-char): the bindings made in one wait there while another is active.
     */
    private Map<String, Map<String, List<String>>> keyBindings = new LinkedHashMap<>();

    /**
     * The chords only a Mac can type (the real Control key in a keymap that swaps it for Command, or Command
     * in the Emacs keymap), in macOS notation and used on macOS alone: keymap id -&gt; command id -&gt; chords.
     * A command listed here uses these on a Mac in place of its entry in {@link #keyBindings}.
     */
    private Map<String, Map<String, List<String>>> keyBindingsMacOnly = new LinkedHashMap<>();

    public int getSchemaVersion() {
        return schemaVersion;
    }

    public void setSchemaVersion(int schemaVersion) {
        this.schemaVersion = schemaVersion;
    }

    public String getFontFamily() {
        return fontFamily;
    }

    public void setFontFamily(String fontFamily) {
        this.fontFamily = fontFamily;
    }

    public int getFontSize() {
        return fontSize;
    }

    public void setFontSize(int fontSize) {
        this.fontSize = Math.clamp(fontSize, MIN_FONT_SIZE, MAX_FONT_SIZE);
    }

    public double getFontZoom() {
        return fontZoom;
    }

    public void setFontZoom(double fontZoom) {
        this.fontZoom = Double.isNaN(fontZoom) ? 1.0 : Math.clamp(fontZoom, MIN_FONT_ZOOM, MAX_FONT_ZOOM);
    }

    public int getUiZoom() {
        return uiZoom;
    }

    public void setUiZoom(int uiZoom) {
        this.uiZoom = clampUiZoom(uiZoom);
    }

    /** {@code percent} within the range the UI zoom takes. Pure. */
    public static int clampUiZoom(int percent) {
        return Math.clamp(percent, MIN_UI_ZOOM, MAX_UI_ZOOM);
    }

    public String getTheme() {
        return theme;
    }

    public void setTheme(String theme) {
        this.theme = theme;
    }

    public String getEditorTheme() {
        return editorTheme;
    }

    public void setEditorTheme(String editorTheme) {
        this.editorTheme = editorTheme;
    }

    public boolean isEditorThemeUserSet() {
        return editorThemeUserSet;
    }

    public void setEditorThemeUserSet(boolean editorThemeUserSet) {
        this.editorThemeUserSet = editorThemeUserSet;
    }

    public int getTabSize() {
        return tabSize;
    }

    public int getLargeFileThreshold() {
        return largeFileThreshold;
    }

    public void setLargeFileThreshold(int largeFileThreshold) {
        this.largeFileThreshold = Math.max(0, largeFileThreshold);
    }

    public void setTabSize(int tabSize) {
        this.tabSize = Math.clamp(tabSize, MIN_TAB_SIZE, MAX_TAB_SIZE);
    }

    /** {@code "detect"} (default), {@code "space"}, or {@code "tab"}. */
    public String getIndentStyle() {
        return indentStyle == null ? "detect" : indentStyle;
    }

    public void setIndentStyle(String indentStyle) {
        this.indentStyle = indentStyle;
    }

    public int getFillColumn() {
        return fillColumn < 1 ? Filler.DEFAULT_FILL_COLUMN : fillColumn;
    }

    public void setFillColumn(int fillColumn) {
        this.fillColumn = Math.min(fillColumn, MAX_FILL_COLUMN); // below 1 still reads back as the default
    }

    public String getKeymap() {
        return keymap;
    }

    public void setKeymap(String keymap) {
        this.keymap = keymap;
    }

    public boolean isKeymapChosen() {
        return keymapChosen;
    }

    public void setKeymapChosen(boolean keymapChosen) {
        this.keymapChosen = keymapChosen;
    }

    public boolean isVimMode() {
        return vimMode;
    }

    public void setVimMode(boolean vimMode) {
        this.vimMode = vimMode;
    }

    public Map<String, String> getVimCtrlKeys() {
        return vimCtrlKeys == null ? Map.of() : Map.copyOf(vimCtrlKeys);
    }

    public void setVimCtrlKeys(Map<String, String> vimCtrlKeys) {
        Map<String, String> kept = new LinkedHashMap<>();
        if (vimCtrlKeys != null) {
            vimCtrlKeys.forEach((chord, owner) -> {
                if (chord != null && ("vim".equals(owner) || "editora".equals(owner))) {
                    kept.put(chord, owner);
                }
            });
        }
        this.vimCtrlKeys = kept;
    }

    public String getUiLanguage() {
        return uiLanguage == null ? "" : uiLanguage;
    }

    public void setUiLanguage(String uiLanguage) {
        this.uiLanguage = uiLanguage == null ? "" : uiLanguage;
    }

    /**
     * The configured author name, or the OS user name when blank (used by template {@code ${author}}).
     *
     * <p>Not serialized: Jackson writes through getters, so persisting this resolved value stored the OS user
     * name on the first save and ended the "blank = follow the OS user" mode. {@link #getAuthorNameRaw()} is
     * the persisted form.
     */
    @JsonIgnore
    public String getAuthorName() {
        return authorName == null || authorName.isBlank() ? System.getProperty("user.name", "") : authorName;
    }

    /** The raw configured author name (may be blank, meaning "follow the OS user"). */
    @JsonProperty("authorName")
    public String getAuthorNameRaw() {
        return authorName == null ? "" : authorName;
    }

    @JsonProperty("authorName")
    public void setAuthorName(String authorName) {
        this.authorName = authorName == null ? "" : authorName;
    }

    public boolean isHttpClientSupport() {
        return httpClientSupport;
    }

    public void setHttpClientSupport(boolean httpClientSupport) {
        this.httpClientSupport = httpClientSupport;
    }

    public boolean isHttpScriptsEnabled() {
        return httpScriptsEnabled;
    }

    public void setHttpScriptsEnabled(boolean httpScriptsEnabled) {
        this.httpScriptsEnabled = httpScriptsEnabled;
    }

    public boolean isHttpInlineResults() {
        return httpInlineResults;
    }

    public void setHttpInlineResults(boolean httpInlineResults) {
        this.httpInlineResults = httpInlineResults;
    }

    public String getJkitPath() {
        return jkitPath == null ? "" : jkitPath;
    }

    public void setJkitPath(String jkitPath) {
        this.jkitPath = jkitPath == null ? "" : jkitPath.strip();
    }

    public String getNodePath() {
        return nodePath == null ? "" : nodePath;
    }

    public void setNodePath(String nodePath) {
        this.nodePath = nodePath == null ? "" : nodePath.strip();
    }

    public boolean isTypescriptTypeAcquisition() {
        return typescriptTypeAcquisition;
    }

    public void setTypescriptTypeAcquisition(boolean typescriptTypeAcquisition) {
        this.typescriptTypeAcquisition = typescriptTypeAcquisition;
    }

    /** The smallest {@link #typescriptMaxMemory} kept, in MiB (0 aside): below it tsserver cannot load its types. */
    public static final int TYPESCRIPT_MIN_MEMORY = 1024;

    /** The largest {@link #typescriptMaxMemory} kept, in MiB. */
    public static final int TYPESCRIPT_MAX_MEMORY = 65536;

    /** tsserver's heap limit in MiB, 0 for Node's default; a stored value out of range reads as the nearest kept. */
    public int getTypescriptMaxMemory() {
        return typescriptMaxMemory <= 0
                ? 0
                : Math.clamp(typescriptMaxMemory, TYPESCRIPT_MIN_MEMORY, TYPESCRIPT_MAX_MEMORY);
    }

    /** Sets tsserver's heap limit in MiB: 0 or less is Node's default, else it is kept within the range. */
    public void setTypescriptMaxMemory(int mib) {
        this.typescriptMaxMemory = mib <= 0 ? 0 : Math.clamp(mib, TYPESCRIPT_MIN_MEMORY, TYPESCRIPT_MAX_MEMORY);
    }

    /** The {@link #jsFormatter} values, the default first. */
    public static final List<String> JS_FORMATTERS = List.of("auto", "prettier", "biome", "server");

    public boolean isEslintEnabled() {
        return eslintEnabled;
    }

    public void setEslintEnabled(boolean eslintEnabled) {
        this.eslintEnabled = eslintEnabled;
    }

    public boolean isEslintFixOnSave() {
        return eslintFixOnSave;
    }

    public void setEslintFixOnSave(boolean eslintFixOnSave) {
        this.eslintFixOnSave = eslintFixOnSave;
    }

    public String getJsFormatter() {
        return oneOf(jsFormatter, JS_FORMATTERS);
    }

    public void setJsFormatter(@Nullable String jsFormatter) {
        this.jsFormatter = oneOf(jsFormatter, JS_FORMATTERS);
    }

    public boolean isJsFormatOnSave() {
        return jsFormatOnSave;
    }

    public void setJsFormatOnSave(boolean jsFormatOnSave) {
        this.jsFormatOnSave = jsFormatOnSave;
    }

    public boolean isPythonFormatOnSave() {
        return pythonFormatOnSave;
    }

    public boolean isEmmet() {
        return emmet;
    }

    public void setEmmet(boolean emmet) {
        this.emmet = emmet;
    }

    public boolean isLspFormatOnSave() {
        return lspFormatOnSave;
    }

    public void setLspFormatOnSave(boolean lspFormatOnSave) {
        this.lspFormatOnSave = lspFormatOnSave;
    }

    public List<String> getPluginDecorationsOff() {
        return pluginDecorationsOff == null ? List.of() : pluginDecorationsOff;
    }

    public void setPluginDecorationsOff(List<String> pluginDecorationsOff) {
        this.pluginDecorationsOff =
                pluginDecorationsOff == null ? new ArrayList<>() : new ArrayList<>(pluginDecorationsOff);
    }

    public List<String> getLspFormatOnSaveOff() {
        return lspFormatOnSaveOff == null ? List.of() : lspFormatOnSaveOff;
    }

    public void setLspFormatOnSaveOff(List<String> lspFormatOnSaveOff) {
        this.lspFormatOnSaveOff = lspFormatOnSaveOff == null ? new ArrayList<>() : new ArrayList<>(lspFormatOnSaveOff);
    }

    public boolean isCoverage() {
        return coverage;
    }

    public String getCollabName() {
        return collabName;
    }

    public void setCollabName(String collabName) {
        this.collabName = collabName == null ? "" : collabName.strip();
    }

    public String getCollabKey() {
        return collabKey;
    }

    public void setCollabKey(String collabKey) {
        this.collabKey = collabKey == null ? "" : collabKey.strip();
    }

    public int getCollabPort() {
        return collabPort;
    }

    public void setCollabPort(int collabPort) {
        this.collabPort = collabPort < 0 || collabPort > 65_535 ? 0 : collabPort;
    }

    public String getCollabBindAddress() {
        return collabBindAddress;
    }

    public void setCollabBindAddress(String collabBindAddress) {
        this.collabBindAddress = collabBindAddress == null ? "" : collabBindAddress.strip();
    }

    public String getCollabInviteAddress() {
        return collabInviteAddress;
    }

    public void setCollabInviteAddress(String collabInviteAddress) {
        this.collabInviteAddress = collabInviteAddress == null ? "" : collabInviteAddress.strip();
    }

    public int getCollabFlagMillis() {
        return collabFlagMillis;
    }

    public void setCollabFlagMillis(int millis) {
        this.collabFlagMillis = Math.max(0, Math.min(30_000, millis));
    }

    public int getCollabWashMillis() {
        return collabWashMillis;
    }

    public void setCollabWashMillis(int millis) {
        this.collabWashMillis = Math.max(0, Math.min(30_000, millis));
    }

    public void setCoverage(boolean coverage) {
        this.coverage = coverage;
    }

    public void setPythonFormatOnSave(boolean pythonFormatOnSave) {
        this.pythonFormatOnSave = pythonFormatOnSave;
    }

    public boolean isJsOrganizeImportsOnSave() {
        return jsOrganizeImportsOnSave;
    }

    public void setJsOrganizeImportsOnSave(boolean jsOrganizeImportsOnSave) {
        this.jsOrganizeImportsOnSave = jsOrganizeImportsOnSave;
    }

    public String getHttpNodePath() {
        return httpNodePath;
    }

    public void setHttpNodePath(String httpNodePath) {
        this.httpNodePath = httpNodePath == null ? "" : httpNodePath.strip();
    }

    public int getHttpScriptTimeoutSeconds() {
        return httpScriptTimeoutSeconds;
    }

    public void setHttpScriptTimeoutSeconds(int seconds) {
        this.httpScriptTimeoutSeconds = Math.max(1, Math.min(600, seconds));
    }

    public boolean isHtmlPreviewSupport() {
        return htmlPreviewSupport;
    }

    public boolean isCsvPreview() {
        return csvPreview;
    }

    public void setCsvPreview(boolean csvPreview) {
        this.csvPreview = csvPreview;
    }

    public boolean isStructuredPreview() {
        return structuredPreview;
    }

    public void setStructuredPreview(boolean structuredPreview) {
        this.structuredPreview = structuredPreview;
    }

    public boolean isSvgPreview() {
        return svgPreview;
    }

    public void setSvgPreview(boolean svgPreview) {
        this.svgPreview = svgPreview;
    }

    public boolean isCrontabPreview() {
        return crontabPreview;
    }

    public void setCrontabPreview(boolean crontabPreview) {
        this.crontabPreview = crontabPreview;
    }

    public boolean isFstabPreview() {
        return fstabPreview;
    }

    public void setFstabPreview(boolean fstabPreview) {
        this.fstabPreview = fstabPreview;
    }

    public boolean isSystemdPreview() {
        return systemdPreview;
    }

    public void setSystemdPreview(boolean systemdPreview) {
        this.systemdPreview = systemdPreview;
    }

    public boolean isSshConfigPreview() {
        return sshConfigPreview;
    }

    public void setSshConfigPreview(boolean sshConfigPreview) {
        this.sshConfigPreview = sshConfigPreview;
    }

    public boolean isNotebookPreview() {
        return notebookPreview;
    }

    public void setNotebookPreview(boolean notebookPreview) {
        this.notebookPreview = notebookPreview;
    }

    public boolean isDockerfilePreview() {
        return dockerfilePreview;
    }

    public void setDockerfilePreview(boolean dockerfilePreview) {
        this.dockerfilePreview = dockerfilePreview;
    }

    public boolean isGithubActionsPreview() {
        return githubActionsPreview;
    }

    public void setGithubActionsPreview(boolean githubActionsPreview) {
        this.githubActionsPreview = githubActionsPreview;
    }

    public boolean isSymbolIndex() {
        return symbolIndex;
    }

    public void setSymbolIndex(boolean symbolIndex) {
        this.symbolIndex = symbolIndex;
    }

    public boolean isPaletteUsesSearchEverywhere() {
        return paletteUsesSearchEverywhere;
    }

    public void setPaletteUsesSearchEverywhere(boolean paletteUsesSearchEverywhere) {
        this.paletteUsesSearchEverywhere = paletteUsesSearchEverywhere;
    }

    public boolean isExtendedWindow() {
        return extendedWindow;
    }

    public void setExtendedWindow(boolean extendedWindow) {
        this.extendedWindow = extendedWindow;
    }

    public boolean isStickyScroll() {
        return stickyScroll;
    }

    public void setStickyScroll(boolean stickyScroll) {
        this.stickyScroll = stickyScroll;
    }

    public boolean isPomPreview() {
        return pomPreview;
    }

    public void setPomPreview(boolean pomPreview) {
        this.pomPreview = pomPreview;
    }

    public boolean isCsvRainbow() {
        return csvRainbow;
    }

    public void setCsvRainbow(boolean csvRainbow) {
        this.csvRainbow = csvRainbow;
    }

    public boolean isBracketColors() {
        return bracketColors;
    }

    public void setBracketColors(boolean bracketColors) {
        this.bracketColors = bracketColors;
    }

    public boolean isAutoRenameTag() {
        return autoRenameTag;
    }

    public void setAutoRenameTag(boolean autoRenameTag) {
        this.autoRenameTag = autoRenameTag;
    }

    public boolean isAutoFill() {
        return autoFill;
    }

    public void setAutoFill(boolean autoFill) {
        this.autoFill = autoFill;
    }

    public boolean isAutoCloseTags() {
        return autoCloseTags;
    }

    public void setAutoCloseTags(boolean autoCloseTags) {
        this.autoCloseTags = autoCloseTags;
    }

    public boolean isHtmlMarkupChecks() {
        return htmlMarkupChecks;
    }

    public void setHtmlMarkupChecks(boolean htmlMarkupChecks) {
        this.htmlMarkupChecks = htmlMarkupChecks;
    }

    public boolean isLogViewer() {
        return logViewer;
    }

    public void setLogViewer(boolean logViewer) {
        this.logViewer = logViewer;
    }

    public void setHtmlPreviewSupport(boolean htmlPreviewSupport) {
        this.htmlPreviewSupport = htmlPreviewSupport;
    }

    public String getHtmlPreviewBrowser() {
        return htmlPreviewBrowser == null ? "" : htmlPreviewBrowser;
    }

    public void setHtmlPreviewBrowser(String htmlPreviewBrowser) {
        this.htmlPreviewBrowser = htmlPreviewBrowser == null ? "" : htmlPreviewBrowser;
    }

    public boolean isClaudeIdeTrial() {
        return claudeIdeTrial;
    }

    public void setClaudeIdeTrial(boolean claudeIdeTrial) {
        this.claudeIdeTrial = claudeIdeTrial;
    }

    public boolean isMcpEditsNeedApproval() {
        return mcpEditsNeedApproval;
    }

    public void setMcpEditsNeedApproval(boolean mcpEditsNeedApproval) {
        this.mcpEditsNeedApproval = mcpEditsNeedApproval;
    }

    public boolean isMcpCommandsNeedApproval() {
        return mcpCommandsNeedApproval;
    }

    public void setMcpCommandsNeedApproval(boolean mcpCommandsNeedApproval) {
        this.mcpCommandsNeedApproval = mcpCommandsNeedApproval;
    }

    public List<String> getMcpAllowedCommands() {
        if (mcpAllowedCommands == null) {
            mcpAllowedCommands = new ArrayList<>();
        }
        return mcpAllowedCommands;
    }

    public void setMcpAllowedCommands(List<String> mcpAllowedCommands) {
        this.mcpAllowedCommands = mcpAllowedCommands == null ? new ArrayList<>() : mcpAllowedCommands;
    }

    public Map<String, List<String>> getAgentAllowRules() {
        if (agentAllowRules == null) {
            agentAllowRules = new LinkedHashMap<>();
        }
        return agentAllowRules;
    }

    public void setAgentAllowRules(Map<String, List<String>> agentAllowRules) {
        this.agentAllowRules = agentAllowRules == null ? new LinkedHashMap<>() : new LinkedHashMap<>(agentAllowRules);
    }

    /** Whether rule {@code rule} was answered "Always allow" in the project keyed {@code project}. */
    public boolean agentAlwaysAllows(String project, String rule) {
        List<String> rules = getAgentAllowRules().get(project);
        return rules != null && rules.contains(rule);
    }

    /** Records "Always allow in this project" for {@code rule}. False when it was already kept. */
    public boolean addAgentAllowRule(String project, String rule) {
        List<String> rules = getAgentAllowRules().computeIfAbsent(project, k -> new ArrayList<>());
        if (rules.contains(rule)) {
            return false;
        }
        rules.add(rule);
        return true;
    }

    /** Takes back {@code rule} in {@code project}; a project left with none is dropped. False when it was not kept. */
    public boolean removeAgentAllowRule(String project, String rule) {
        List<String> rules = getAgentAllowRules().get(project);
        if (rules == null || !rules.remove(rule)) {
            return false;
        }
        if (rules.isEmpty()) {
            getAgentAllowRules().remove(project);
        }
        return true;
    }

    /** Whether an MCP agent may run command {@code id} without being asked first. */
    public boolean mcpMayRunUnasked(String id) {
        return !mcpCommandsNeedApproval || getMcpAllowedCommands().contains(id);
    }

    /** Records "Always Allow" for command {@code id}. */
    public void allowMcpCommand(String id) {
        if (!getMcpAllowedCommands().contains(id)) {
            getMcpAllowedCommands().add(id);
        }
    }

    public boolean isMcpSupport() {
        return mcpSupport;
    }

    public void setMcpSupport(boolean mcpSupport) {
        this.mcpSupport = mcpSupport;
    }

    public boolean isAiEnabled() {
        return aiEnabled;
    }

    public void setAiEnabled(boolean aiEnabled) {
        this.aiEnabled = aiEnabled;
    }

    public boolean isAgentSupport() {
        return agentSupport;
    }

    public void setAgentSupport(boolean agentSupport) {
        this.agentSupport = agentSupport;
    }

    public String getAgentCommand() {
        return agentCommand == null ? "" : agentCommand;
    }

    public void setAgentCommand(String agentCommand) {
        this.agentCommand = agentCommand;
    }

    public String getGeminiAgentCommand() {
        return geminiAgentCommand == null ? "" : geminiAgentCommand;
    }

    public void setGeminiAgentCommand(String v) {
        this.geminiAgentCommand = v;
    }

    public String getCopilotAgentCommand() {
        return copilotAgentCommand == null ? "" : copilotAgentCommand;
    }

    public void setCopilotAgentCommand(String v) {
        this.copilotAgentCommand = v;
    }

    public String getCodexAgentCommand() {
        return codexAgentCommand == null ? "" : codexAgentCommand;
    }

    public void setCodexAgentCommand(String v) {
        this.codexAgentCommand = v;
    }

    public String getQwenAgentCommand() {
        return qwenAgentCommand == null ? "" : qwenAgentCommand;
    }

    public void setQwenAgentCommand(String v) {
        this.qwenAgentCommand = v;
    }

    public String getOpencodeAgentCommand() {
        return opencodeAgentCommand == null ? "" : opencodeAgentCommand;
    }

    public void setOpencodeAgentCommand(String v) {
        this.opencodeAgentCommand = v;
    }

    public String getClaudeCliAgentCommand() {
        return claudeCliAgentCommand == null ? "" : claudeCliAgentCommand;
    }

    public void setClaudeCliAgentCommand(String value) {
        claudeCliAgentCommand = value;
    }

    public String getLmstudioAgentCommand() {
        return lmstudioAgentCommand == null ? "" : lmstudioAgentCommand;
    }

    public void setLmstudioAgentCommand(String value) {
        lmstudioAgentCommand = value;
    }

    public String getAgentClient() {
        return agentClient == null ? "" : agentClient;
    }

    public void setAgentClient(String agentClient) {
        this.agentClient = agentClient;
    }

    public boolean isAgentIncludeContext() {
        return agentIncludeContext;
    }

    public boolean isAgentEditoraTools() {
        return agentEditoraTools;
    }

    public void setAgentEditoraTools(boolean agentEditoraTools) {
        this.agentEditoraTools = agentEditoraTools;
    }

    public boolean isAgentPreferEditoraTools() {
        return agentPreferEditoraTools;
    }

    public void setAgentPreferEditoraTools(boolean agentPreferEditoraTools) {
        this.agentPreferEditoraTools = agentPreferEditoraTools;
    }

    public void setAgentIncludeContext(boolean agentIncludeContext) {
        this.agentIncludeContext = agentIncludeContext;
    }

    public boolean isAgentNotify() {
        return agentNotify;
    }

    public void setAgentNotify(boolean agentNotify) {
        this.agentNotify = agentNotify;
    }

    public boolean isAiSupport() {
        return aiSupport;
    }

    public void setAiSupport(boolean aiSupport) {
        this.aiSupport = aiSupport;
    }

    public String getAiModel() {
        return aiModel == null ? "" : aiModel;
    }

    public void setAiModel(String aiModel) {
        this.aiModel = aiModel;
    }

    public String getAiApiKey() {
        return aiApiKey == null ? "" : aiApiKey;
    }

    public void setAiApiKey(String aiApiKey) {
        this.aiApiKey = aiApiKey;
    }

    public String getAiApiKeyOpenai() {
        return aiApiKeyOpenai == null ? "" : aiApiKeyOpenai;
    }

    public void setAiApiKeyOpenai(String aiApiKeyOpenai) {
        this.aiApiKeyOpenai = aiApiKeyOpenai;
    }

    /**
     * The API key for {@code provider}: from the vault ({@link ApiKeyVault}: the system keychain or its encrypted
     * file), else from this provider's own field, held for the session. Codex always has none. Kept per provider so
     * switching provider never sends one provider's credential to another's (user-supplied) endpoint.
     * {@code provider} null → Anthropic.
     */
    public String getApiKeyFor(AiProvider provider) {
        if (provider == AiProvider.CODEX || provider == AiProvider.CLAUDE_CLI) {
            return "";
        }
        if (provider == AiProvider.AGENT) {
            return getAgentApiKey();
        }
        ApiKeyVault vault = apiKeyVault;
        return vault != null ? vault.get(aiSlot(provider)) : rawApiKey(aiSlot(provider));
    }

    /**
     * The Editora Agent's API key for its selected provider ({@link #getAgentProvider}): from the vault, else held
     * for the session. Each agent provider has its own, so switching provider never sends one provider's key to
     * another's endpoint. AI Actions use it only when their provider is {@link AiProvider#AGENT}.
     */
    public String getAgentApiKey() {
        return getAgentApiKey(getAgentProvider());
    }

    /** The Editora Agent's API key for agent provider {@code providerId} ("deepseek", "openrouter", …). */
    public String getAgentApiKey(String providerId) {
        KeySlot slot = KeySlot.agent(providerId);
        ApiKeyVault vault = apiKeyVault;
        if (vault != null) {
            return vault.get(slot);
        }
        moveLegacyAgentKey();
        return rawApiKey(slot);
    }

    /**
     * How Jackson reads {@code agentApiKey} from an older or hand-edited {@code settings.json}: into the one shared
     * slot of older versions ({@link KeySlot#AGENT}), never through {@link #setAgentApiKey(String)}. That setter
     * would file it under the provider read so far (DeepSeek by default, or an {@code agentProvider} written above
     * it), so an OpenRouter key could go to another provider's endpoint. From the old slot it moves, once the whole
     * file is read, to the provider it was entered for ({@link KeySlot#legacyAgentKeyOwner}).
     */
    @JsonProperty(value = "agentApiKey", access = JsonProperty.Access.WRITE_ONLY)
    private void readLegacyAgentApiKey(@Nullable String key) {
        agentApiKey = key == null ? "" : key;
    }

    /** Sets the Editora Agent's API key for its selected provider. */
    @JsonIgnore
    public void setAgentApiKey(String key) {
        setAgentApiKey(getAgentProvider(), key);
    }

    /**
     * Sets the Editora Agent's API key for agent provider {@code providerId}: into the vault (written off the
     * caller's thread), else for the session.
     */
    public void setAgentApiKey(String providerId, String key) {
        KeySlot slot = KeySlot.agent(providerId);
        ApiKeyVault vault = apiKeyVault;
        if (vault != null) {
            vault.put(slot, key);
        } else {
            moveLegacyAgentKey();
            setRawApiKey(slot, key);
        }
    }

    /** With no vault: the one agent key of an older file goes to the provider it was entered for. */
    private void moveLegacyAgentKey() {
        String legacy = rawApiKey(KeySlot.AGENT);
        if (!legacy.isBlank()) {
            KeySlot owner = KeySlot.legacyAgentKeyOwner(legacy, getAgentProvider());
            if (rawApiKey(owner).isBlank()) {
                setRawApiKey(owner, legacy);
            }
            setRawApiKey(KeySlot.AGENT, "");
        }
    }

    /**
     * Sets the API key for {@code provider}: into the vault, which writes its store off the caller's thread, else
     * into its field for the session (never saved to settings.json).
     */
    public void setApiKeyFor(AiProvider provider, String key) {
        if (provider == AiProvider.CODEX || provider == AiProvider.CLAUDE_CLI || provider == AiProvider.AGENT) {
            return; // Codex and the Claude Code CLI have their own logins; the agent's key is set on its card
        }
        ApiKeyVault vault = apiKeyVault;
        if (vault != null) {
            vault.put(aiSlot(provider), key);
        } else {
            setRawApiKey(aiSlot(provider), key);
        }
    }

    /** The key field of {@code provider} as an older {@code settings.json} held it (blank once moved). */
    String rawApiKey(AiProvider provider) {
        return rawApiKey(KeySlot.of(provider));
    }

    void setRawApiKey(AiProvider provider, String key) {
        setRawApiKey(KeySlot.of(provider), key);
    }

    /** The key field of {@code slot} as a {@code settings.json} held it (blank once moved to the vault). */
    String rawApiKey(KeySlot slot) {
        return switch (slot) {
            case LMSTUDIO -> getAiApiKeyLmstudio();
            case OPENAI -> getAiApiKeyOpenai();
            case AGENT -> agentApiKey == null ? "" : agentApiKey;
            case ANTHROPIC -> getAiApiKey();
            case AGENT_DEEPSEEK, AGENT_OPENROUTER, AGENT_LMSTUDIO, AGENT_CUSTOM ->
                sessionAgentKeys.getOrDefault(slot, "");
        };
    }

    void setRawApiKey(KeySlot slot, String key) {
        switch (slot) {
            case LMSTUDIO -> setAiApiKeyLmstudio(key);
            case OPENAI -> setAiApiKeyOpenai(key);
            case AGENT -> agentApiKey = key;
            case ANTHROPIC -> setAiApiKey(key);
            case AGENT_DEEPSEEK, AGENT_OPENROUTER, AGENT_LMSTUDIO, AGENT_CUSTOM -> {
                if (key == null || key.isBlank()) {
                    sessionAgentKeys.remove(slot);
                } else {
                    sessionAgentKeys.put(slot, key);
                }
            }
        }
    }

    public String getAgentProvider() {
        return agentProvider == null || agentProvider.isBlank() ? "deepseek" : agentProvider;
    }

    public void setAgentProvider(String value) {
        agentProvider = value;
    }

    public String getAgentEndpoint() {
        return agentEndpoint == null ? "" : agentEndpoint;
    }

    public void setAgentEndpoint(String value) {
        agentEndpoint = value;
    }

    public String getAgentModel() {
        return agentModel == null ? "" : agentModel;
    }

    public void setAgentModel(String value) {
        agentModel = value;
    }

    public double getAgentCostCapUsd() {
        return Double.isFinite(agentCostCapUsd) && agentCostCapUsd >= 0 ? agentCostCapUsd : 0.50;
    }

    public void setAgentCostCapUsd(double value) {
        agentCostCapUsd = value;
    }

    /** Attaches the vault the keys are read from and written to (see {@link ApiKeyVault#open}). */
    void useApiKeyVault(ApiKeyVault vault) {
        this.apiKeyVault = vault;
    }

    /** Where the AI keys live this session: in memory for the session when no vault was opened. */
    public ApiKeyVault.Storage apiKeyStorage() {
        ApiKeyVault vault = apiKeyVault;
        return vault == null ? ApiKeyVault.Storage.SESSION_ONLY : vault.storage();
    }

    /** The vault, for the AI page to say where the keys are and what went wrong; null when none was opened. */
    public @Nullable ApiKeyVault apiKeyVault() {
        return apiKeyVault;
    }

    /** The keychain's name, for the AI Actions page ("macOS Keychain", …); empty without a vault. */
    public String apiKeyStoreName() {
        ApiKeyVault vault = apiKeyVault;
        return vault == null ? "" : vault.storeName();
    }

    public boolean isAiApiKeysInKeychain() {
        return aiApiKeysInKeychain;
    }

    public void setAiApiKeysInKeychain(boolean aiApiKeysInKeychain) {
        this.aiApiKeysInKeychain = aiApiKeysInKeychain;
    }

    public String getAiModelClaudeCli() {
        return aiModelClaudeCli == null ? "" : aiModelClaudeCli;
    }

    public void setAiModelClaudeCli(String value) {
        aiModelClaudeCli = value;
    }

    public String getAiModelCodex() {
        return aiModelCodex == null ? "" : aiModelCodex;
    }

    public void setAiModelCodex(String value) {
        aiModelCodex = value;
    }

    public boolean isAiInlineCompletion() {
        return aiInlineCompletion;
    }

    public void setAiInlineCompletion(boolean aiInlineCompletion) {
        this.aiInlineCompletion = aiInlineCompletion;
    }

    public String getAiCompletionModel() {
        return aiCompletionModel == null ? "" : aiCompletionModel;
    }

    public void setAiCompletionModel(String aiCompletionModel) {
        this.aiCompletionModel = aiCompletionModel;
    }

    public String getAiProvider() {
        return aiProvider == null ? "" : aiProvider;
    }

    public void setAiProvider(String aiProvider) {
        this.aiProvider = aiProvider;
    }

    public String getAiEndpoint() {
        return aiEndpoint == null ? "" : aiEndpoint;
    }

    public void setAiEndpoint(String aiEndpoint) {
        this.aiEndpoint = aiEndpoint;
    }

    public String getAiLmStudioEndpoint() {
        return aiLmStudioEndpoint == null ? "" : aiLmStudioEndpoint;
    }

    public void setAiLmStudioEndpoint(String value) {
        aiLmStudioEndpoint = value;
    }

    public String getAiLmStudioModel() {
        return aiLmStudioModel == null ? "" : aiLmStudioModel;
    }

    public void setAiLmStudioModel(String value) {
        aiLmStudioModel = value;
    }

    public String getAiLmStudioCompletionModel() {
        return aiLmStudioCompletionModel == null ? "" : aiLmStudioCompletionModel;
    }

    public void setAiLmStudioCompletionModel(String value) {
        aiLmStudioCompletionModel = value;
    }

    public String getAiApiKeyLmstudio() {
        return aiApiKeyLmstudio == null ? "" : aiApiKeyLmstudio;
    }

    public void setAiApiKeyLmstudio(String value) {
        aiApiKeyLmstudio = value;
    }

    public String getAiEndpointOpenai() {
        return aiEndpointOpenai == null ? "" : aiEndpointOpenai;
    }

    public void setAiEndpointOpenai(String value) {
        aiEndpointOpenai = value;
    }

    public String getAiModelOpenai() {
        return aiModelOpenai == null ? "" : aiModelOpenai;
    }

    public void setAiModelOpenai(String value) {
        aiModelOpenai = value;
    }

    public String getAiCompletionModelOpenai() {
        return aiCompletionModelOpenai == null ? "" : aiCompletionModelOpenai;
    }

    public void setAiCompletionModelOpenai(String value) {
        aiCompletionModelOpenai = value;
    }

    /** {@code provider}'s own endpoint: each provider keeps one, so a switch never reuses another's server. */
    public String getAiEndpointFor(AiProvider provider) {
        if (provider == AiProvider.AGENT) {
            com.editora.ai.AgentProviders.Provider p = com.editora.ai.AgentProviders.from(getAgentProvider());
            return com.editora.ai.AgentProviders.endpoint(p, getAgentEndpoint());
        }
        return switch (aiSlot(provider)) {
            case LMSTUDIO -> getAiLmStudioEndpoint();
            case OPENAI -> getAiEndpointOpenai();
            default -> getAiEndpoint();
        };
    }

    public void setAiEndpointFor(AiProvider provider, String value) {
        if (provider == AiProvider.AGENT) {
            return; // the agent's own field, set on its card
        }
        switch (aiSlot(provider)) {
            case LMSTUDIO -> setAiLmStudioEndpoint(value);
            case OPENAI -> setAiEndpointOpenai(value);
            default -> setAiEndpoint(value);
        }
    }

    public String getAiModelFor(AiProvider provider) {
        if (provider == AiProvider.AGENT) {
            return agentModelResolved();
        }
        return switch (aiSlot(provider)) {
            case LMSTUDIO -> getAiLmStudioModel();
            case OPENAI -> getAiModelOpenai();
            case CODEX -> getAiModelCodex();
            case CLAUDE_CLI -> getAiModelClaudeCli();
            default -> getAiModel();
        };
    }

    public void setAiModelFor(AiProvider provider, String value) {
        if (provider == AiProvider.AGENT) {
            return;
        }
        switch (aiSlot(provider)) {
            case LMSTUDIO -> setAiLmStudioModel(value);
            case OPENAI -> setAiModelOpenai(value);
            case CODEX -> setAiModelCodex(value);
            case CLAUDE_CLI -> setAiModelClaudeCli(value);
            default -> setAiModel(value);
        }
    }

    public String getAiCompletionModelFor(AiProvider provider) {
        if (provider == AiProvider.AGENT) {
            return agentModelResolved(); // one model for both: the agent's
        }
        return switch (aiSlot(provider)) {
            case LMSTUDIO -> getAiLmStudioCompletionModel();
            case OPENAI -> getAiCompletionModelOpenai();
            default -> getAiCompletionModel();
        };
    }

    public void setAiCompletionModelFor(AiProvider provider, String value) {
        if (provider == AiProvider.AGENT) {
            return;
        }
        switch (aiSlot(provider)) {
            case LMSTUDIO -> setAiLmStudioCompletionModel(value);
            case OPENAI -> setAiCompletionModelOpenai(value);
            default -> setAiCompletionModel(value);
        }
    }

    /** The Editora Agent's model, or its provider's default when none is set. */
    private String agentModelResolved() {
        return com.editora.ai.AgentProviders.modelId(
                com.editora.ai.AgentProviders.from(getAgentProvider()), getAgentModel());
    }

    /** The provider whose fields hold {@code provider}'s values (null = Anthropic, the default). */
    private static AiProvider aiSlot(AiProvider provider) {
        return provider == null ? AiProvider.ANTHROPIC : provider;
    }

    public List<Integer> getRulers() {
        return rulers;
    }

    public void setRulers(List<Integer> rulers) {
        this.rulers = rulers == null ? new ArrayList<>() : new ArrayList<>(rulers);
    }

    public Map<String, List<Integer>> getLanguageRulers() {
        return languageRulers;
    }

    public void setLanguageRulers(Map<String, List<Integer>> languageRulers) {
        this.languageRulers = languageRulers == null ? new LinkedHashMap<>() : new LinkedHashMap<>(languageRulers);
    }

    public boolean isShowIndentGuides() {
        return showIndentGuides;
    }

    public void setShowIndentGuides(boolean showIndentGuides) {
        this.showIndentGuides = showIndentGuides;
    }

    public boolean isShowColumnRuler() {
        return showColumnRuler;
    }

    public void setShowColumnRuler(boolean showColumnRuler) {
        this.showColumnRuler = showColumnRuler;
    }

    public boolean isHighlightCurrentLine() {
        return highlightCurrentLine;
    }

    public void setHighlightCurrentLine(boolean highlightCurrentLine) {
        this.highlightCurrentLine = highlightCurrentLine;
    }

    public boolean isShowLineNumbers() {
        return showLineNumbers;
    }

    public void setShowLineNumbers(boolean showLineNumbers) {
        this.showLineNumbers = showLineNumbers;
    }

    public boolean isShowMinimap() {
        return showMinimap;
    }

    public void setShowMinimap(boolean showMinimap) {
        this.showMinimap = showMinimap;
    }

    public boolean isWordWrap() {
        return wordWrap;
    }

    public void setWordWrap(boolean wordWrap) {
        this.wordWrap = wordWrap;
    }

    public boolean isWordWrapProse() {
        return wordWrapProse;
    }

    public void setWordWrapProse(boolean wordWrapProse) {
        this.wordWrapProse = wordWrapProse;
    }

    /** Whether lines wrap in a buffer of {@code language} (a {@code LanguageRegistry} name; null = plain text). */
    public boolean wrapsLanguage(String language) {
        return isProseLanguage(language) ? wordWrapProse : wordWrap;
    }

    /** Markdown and plain text: the languages whose lines are paragraphs, governed by {@link #wordWrapProse}. */
    public static boolean isProseLanguage(@Nullable String language) {
        return language == null || language.equals("plaintext") || language.equals("markdown");
    }

    public boolean isAdminSave() {
        return adminSave;
    }

    public void setAdminSave(boolean adminSave) {
        this.adminSave = adminSave;
    }

    public boolean isShowWhitespace() {
        return showWhitespace;
    }

    public void setShowWhitespace(boolean showWhitespace) {
        this.showWhitespace = showWhitespace;
    }

    public boolean isNotesSupport() {
        return notesSupport;
    }

    public void setNotesSupport(boolean notesSupport) {
        this.notesSupport = notesSupport;
    }

    public boolean isReviewsInProject() {
        return reviewsInProject;
    }

    public void setReviewsInProject(boolean reviewsInProject) {
        this.reviewsInProject = reviewsInProject;
    }

    public boolean isShowNoteIndicators() {
        return showNoteIndicators;
    }

    public void setShowNoteIndicators(boolean showNoteIndicators) {
        this.showNoteIndicators = showNoteIndicators;
    }

    public boolean isSpellCheck() {
        return spellCheck;
    }

    public void setSpellCheck(boolean spellCheck) {
        this.spellCheck = spellCheck;
    }

    public boolean isPersonalDictionary() {
        return personalDictionary;
    }

    public void setPersonalDictionary(boolean personalDictionary) {
        this.personalDictionary = personalDictionary;
    }

    public boolean isTechnicalDictionary() {
        return technicalDictionary;
    }

    public void setTechnicalDictionary(boolean technicalDictionary) {
        this.technicalDictionary = technicalDictionary;
    }

    public boolean isAutocomplete() {
        return autocomplete;
    }

    public void setAutocomplete(boolean autocomplete) {
        this.autocomplete = autocomplete;
    }

    public boolean isAutocompleteProse() {
        return autocompleteProse;
    }

    public void setAutocompleteProse(boolean autocompleteProse) {
        this.autocompleteProse = autocompleteProse;
    }

    public boolean isAutocompleteSnippets() {
        return autocompleteSnippets;
    }

    public void setAutocompleteSnippets(boolean autocompleteSnippets) {
        this.autocompleteSnippets = autocompleteSnippets;
    }

    /**
     * Whether commands for a remote (SFTP) folder may run on its host. Off by default: connecting to a
     * server to edit its files must not, by itself, let the editor start programs there.
     */
    public boolean isRemoteExecution() {
        return remoteExecution;
    }

    public String getContainerEngine() {
        return containerEngine;
    }

    public void setContainerEngine(String containerEngine) {
        this.containerEngine = containerEngine == null ? "" : containerEngine.strip();
    }

    public Map<String, String> getContainerBindings() {
        return Map.copyOf(containerBindings);
    }

    public void setContainerBindings(Map<String, String> containerBindings) {
        Map<String, String> kept = new LinkedHashMap<>();
        if (containerBindings != null) {
            containerBindings.forEach((folder, container) -> {
                if (folder != null && !folder.isBlank() && container != null && !container.isBlank()) {
                    kept.put(folder.strip(), container.strip());
                }
            });
        }
        this.containerBindings = kept;
    }

    public void setRemoteExecution(boolean remoteExecution) {
        this.remoteExecution = remoteExecution;
    }

    public boolean isSnippetTabExpansion() {
        return snippetTabExpansion;
    }

    public void setSnippetTabExpansion(boolean snippetTabExpansion) {
        this.snippetTabExpansion = snippetTabExpansion;
    }

    public boolean isAutocompleteMermaid() {
        return autocompleteMermaid;
    }

    public void setAutocompleteMermaid(boolean autocompleteMermaid) {
        this.autocompleteMermaid = autocompleteMermaid;
    }

    public boolean isCompletionDoc() {
        return completionDoc;
    }

    public void setCompletionDoc(boolean completionDoc) {
        this.completionDoc = completionDoc;
    }

    public boolean isSemanticHighlight() {
        return semanticHighlight;
    }

    public void setSemanticHighlight(boolean semanticHighlight) {
        this.semanticHighlight = semanticHighlight;
    }

    public boolean isLspOnTypeFormatting() {
        return lspOnTypeFormatting;
    }

    public boolean isLspPasteImports() {
        return lspPasteImports;
    }

    public void setLspPasteImports(boolean lspPasteImports) {
        this.lspPasteImports = lspPasteImports;
    }

    public boolean isLspInlineCompletion() {
        return lspInlineCompletion;
    }

    public void setLspInlineCompletion(boolean lspInlineCompletion) {
        this.lspInlineCompletion = lspInlineCompletion;
    }

    public boolean isLspSmartSemicolon() {
        return lspSmartSemicolon;
    }

    public void setLspSmartSemicolon(boolean lspSmartSemicolon) {
        this.lspSmartSemicolon = lspSmartSemicolon;
    }

    public boolean isJavaOrganizeImportsOnSave() {
        return javaOrganizeImportsOnSave;
    }

    public void setJavaOrganizeImportsOnSave(boolean javaOrganizeImportsOnSave) {
        this.javaOrganizeImportsOnSave = javaOrganizeImportsOnSave;
    }

    public boolean isJavaFormatOnSave() {
        return javaFormatOnSave;
    }

    public void setJavaFormatOnSave(boolean javaFormatOnSave) {
        this.javaFormatOnSave = javaFormatOnSave;
    }

    public boolean isJavaCleanupOnSave() {
        return javaCleanupOnSave;
    }

    public void setJavaCleanupOnSave(boolean javaCleanupOnSave) {
        this.javaCleanupOnSave = javaCleanupOnSave;
    }

    public List<String> getJavaCleanups() {
        return javaCleanups == null ? List.of() : javaCleanups;
    }

    public void setJavaCleanups(List<String> javaCleanups) {
        this.javaCleanups = javaCleanups == null ? new ArrayList<>() : new ArrayList<>(javaCleanups);
    }

    public List<String> getJavaExcludedTypes() {
        return javaExcludedTypes == null ? List.of() : javaExcludedTypes;
    }

    public void setJavaExcludedTypes(List<String> javaExcludedTypes) {
        this.javaExcludedTypes = javaExcludedTypes == null ? new ArrayList<>() : new ArrayList<>(javaExcludedTypes);
    }

    public void setLspOnTypeFormatting(boolean lspOnTypeFormatting) {
        this.lspOnTypeFormatting = lspOnTypeFormatting;
    }

    public boolean isLspLightbulb() {
        return lspLightbulb;
    }

    public void setLspLightbulb(boolean lspLightbulb) {
        this.lspLightbulb = lspLightbulb;
    }

    public boolean isProblemCounter() {
        return problemCounter;
    }

    public void setProblemCounter(boolean problemCounter) {
        this.problemCounter = problemCounter;
    }

    public boolean isCodeLens() {
        return codeLens;
    }

    public void setCodeLens(boolean codeLens) {
        this.codeLens = codeLens;
    }

    public boolean isInlayHints() {
        return inlayHints;
    }

    public void setInlayHints(boolean inlayHints) {
        this.inlayHints = inlayHints;
    }

    public String getInlayHintMode() {
        return inlayHintMode == null ? "literals" : inlayHintMode;
    }

    public void setInlayHintMode(String inlayHintMode) {
        this.inlayHintMode = inlayHintMode;
    }

    public boolean isEditorConfigSupport() {
        return editorConfigSupport;
    }

    public void setEditorConfigSupport(boolean editorConfigSupport) {
        this.editorConfigSupport = editorConfigSupport;
    }

    public boolean isTodoHighlight() {
        return todoHighlight;
    }

    public void setTodoHighlight(boolean todoHighlight) {
        this.todoHighlight = todoHighlight;
    }

    public boolean isMarkdownLint() {
        return markdownLint;
    }

    public void setMarkdownLint(boolean markdownLint) {
        this.markdownLint = markdownLint;
    }

    public List<String> getMarkdownLintDisabledRules() {
        return markdownLintDisabledRules;
    }

    public void setMarkdownLintDisabledRules(List<String> markdownLintDisabledRules) {
        this.markdownLintDisabledRules =
                markdownLintDisabledRules == null ? new ArrayList<>() : markdownLintDisabledRules;
    }

    public boolean isMathSupport() {
        return mathSupport;
    }

    public void setMathSupport(boolean mathSupport) {
        this.mathSupport = mathSupport;
    }

    public List<TodoPattern> getTodoPatterns() {
        return todoPatterns == null ? List.of() : todoPatterns;
    }

    public void setTodoPatterns(List<TodoPattern> todoPatterns) {
        this.todoPatterns = todoPatterns;
    }

    public String getTodoGroupBy() {
        return todoGroupBy == null ? "FILE" : todoGroupBy;
    }

    public void setTodoGroupBy(String todoGroupBy) {
        this.todoGroupBy = todoGroupBy;
    }

    public String getTodoTagColor() {
        return todoTagColor;
    }

    public void setTodoTagColor(String todoTagColor) {
        this.todoTagColor = todoTagColor;
    }

    public @Nullable String getTodoPriorityCriticalColor() {
        return todoPriorityCriticalColor;
    }

    public void setTodoPriorityCriticalColor(String c) {
        this.todoPriorityCriticalColor = c;
    }

    public @Nullable String getTodoPriorityHighColor() {
        return todoPriorityHighColor;
    }

    public void setTodoPriorityHighColor(String c) {
        this.todoPriorityHighColor = c;
    }

    public @Nullable String getTodoPriorityMediumColor() {
        return todoPriorityMediumColor;
    }

    public void setTodoPriorityMediumColor(String c) {
        this.todoPriorityMediumColor = c;
    }

    public @Nullable String getTodoPriorityLowColor() {
        return todoPriorityLowColor;
    }

    public void setTodoPriorityLowColor(String c) {
        this.todoPriorityLowColor = c;
    }

    public List<ExternalTool> getExternalTools() {
        return externalTools == null ? List.of() : externalTools;
    }

    public void setExternalTools(List<ExternalTool> externalTools) {
        this.externalTools = externalTools;
    }

    public boolean isAbbrevMode() {
        return abbrevMode;
    }

    public void setAbbrevMode(boolean abbrevMode) {
        this.abbrevMode = abbrevMode;
    }

    public List<String> getToolbarLayout() {
        return toolbarLayout == null ? List.of() : toolbarLayout;
    }

    public void setToolbarLayout(List<String> toolbarLayout) {
        this.toolbarLayout = toolbarLayout == null ? new ArrayList<>() : new ArrayList<>(toolbarLayout);
    }

    public String getSpellLanguage() {
        return spellLanguage == null || spellLanguage.isBlank() ? "en_US" : spellLanguage;
    }

    public void setSpellLanguage(String spellLanguage) {
        this.spellLanguage = spellLanguage == null || spellLanguage.isBlank() ? "en_US" : spellLanguage;
    }

    public List<String> getSpellDisabledLanguages() {
        return spellDisabledLanguages;
    }

    /** Null is "nothing is switched off"; the defaults apply only to a file that has no such key at all. */
    public void setSpellDisabledLanguages(List<String> languages) {
        this.spellDisabledLanguages = languages == null ? new ArrayList<>() : languages;
    }

    /** The values of {@link #getMarkdownPreviewTheme()}: follow the app theme, light, dark. */
    public static final List<String> MARKDOWN_PREVIEW_THEMES = List.of("", "light", "dark");

    /** Default of {@link #getMarkdownAssetsFolder()}. */
    public static final String DEFAULT_MARKDOWN_ASSETS_FOLDER = "assets";

    /**
     * "" (follow app theme), "light", or "dark" — the Markdown preview's independent color theme. Any other
     * stored value reads as "" (a hand-edited file must not leave the preview without a theme).
     */
    public String getMarkdownPreviewTheme() {
        return markdownPreviewTheme != null && MARKDOWN_PREVIEW_THEMES.contains(markdownPreviewTheme)
                ? markdownPreviewTheme
                : "";
    }

    public void setMarkdownPreviewTheme(String markdownPreviewTheme) {
        this.markdownPreviewTheme = markdownPreviewTheme == null ? "" : markdownPreviewTheme;
    }

    public boolean isMarkdownFormatBar() {
        return markdownFormatBar;
    }

    public void setMarkdownFormatBar(boolean markdownFormatBar) {
        this.markdownFormatBar = markdownFormatBar;
    }

    /** The values of {@link #getMarkdownRemoteImagePolicy()}; the first is the default. */
    public static final List<String> REMOTE_IMAGE_POLICIES = List.of("always", "ask", "never");

    /** What {@link #markdownRemoteImagePolicy} starts as, and what an unknown value reads as. */
    public static final String DEFAULT_REMOTE_IMAGE_POLICY = "ask";

    /**
     * Whether remote images may be fetched at all — everything but "never". A view of the policy, not a
     * stored key (it was one until schema 121).
     */
    @JsonIgnore
    public boolean isMarkdownRemoteImages() {
        return !"never".equals(getMarkdownRemoteImagePolicy());
    }

    /** The old on/off switch: off is "never", on is "always" (leaving "ask" alone when it is already on). */
    @JsonIgnore
    public void setMarkdownRemoteImages(boolean on) {
        if (on != isMarkdownRemoteImages()) {
            this.markdownRemoteImagePolicy = on ? "always" : "never";
        }
    }

    /** One of {@link #REMOTE_IMAGE_POLICIES}; a hand-edited value that is none of them reads as the default. */
    public String getMarkdownRemoteImagePolicy() {
        String p = markdownRemoteImagePolicy == null
                ? ""
                : markdownRemoteImagePolicy.strip().toLowerCase(Locale.ROOT);
        return REMOTE_IMAGE_POLICIES.contains(p) ? p : DEFAULT_REMOTE_IMAGE_POLICY;
    }

    public void setMarkdownRemoteImagePolicy(String markdownRemoteImagePolicy) {
        this.markdownRemoteImagePolicy = markdownRemoteImagePolicy;
    }

    public boolean isMarkdownWikiLinks() {
        return markdownWikiLinks;
    }

    public void setMarkdownWikiLinks(boolean markdownWikiLinks) {
        this.markdownWikiLinks = markdownWikiLinks;
    }

    public boolean isMarkdownTrashUnusedPastedImages() {
        return markdownTrashUnusedPastedImages;
    }

    public void setMarkdownTrashUnusedPastedImages(boolean markdownTrashUnusedPastedImages) {
        this.markdownTrashUnusedPastedImages = markdownTrashUnusedPastedImages;
    }

    /**
     * The folder pasted and dropped images go to, relative to the document, with {@code /} separators. A
     * value that is blank or would leave the document's folder (absolute, a drive, a {@code ..} segment)
     * reads as the default: an image is never written somewhere a typo or a hand-edited file points to.
     */
    public String getMarkdownAssetsFolder() {
        return normalizeAssetsFolder(markdownAssetsFolder);
    }

    public void setMarkdownAssetsFolder(String markdownAssetsFolder) {
        this.markdownAssetsFolder = normalizeAssetsFolder(markdownAssetsFolder);
    }

    /** See {@link #getMarkdownAssetsFolder()}. Pure. */
    public static String normalizeAssetsFolder(String folder) {
        if (folder == null) {
            return DEFAULT_MARKDOWN_ASSETS_FOLDER;
        }
        String f = folder.strip().replace('\\', '/');
        while (f.startsWith("./")) {
            f = f.substring(2);
        }
        while (f.endsWith("/")) {
            f = f.substring(0, f.length() - 1);
        }
        boolean escapes = f.isEmpty()
                || f.startsWith("/")
                || f.startsWith("~")
                || f.matches("^[A-Za-z]:.*")
                || f.chars().anyMatch(c -> c < 0x20 || "<>:\"|?*".indexOf(c) >= 0);
        for (String segment : f.split("/", -1)) {
            escapes |= segment.isBlank() || segment.equals("..") || segment.equals(".");
        }
        return escapes ? DEFAULT_MARKDOWN_ASSETS_FOLDER : f;
    }

    /** 1–6, and never deeper than {@link #getMarkdownTocMaxLevel()}. */
    public int getMarkdownTocMinLevel() {
        return Math.min(Math.clamp(markdownTocMinLevel, 1, 6), Math.clamp(markdownTocMaxLevel, 1, 6));
    }

    public void setMarkdownTocMinLevel(int markdownTocMinLevel) {
        this.markdownTocMinLevel = Math.clamp(markdownTocMinLevel, 1, 6);
    }

    /** 1–6, and never shallower than the stored minimum. */
    public int getMarkdownTocMaxLevel() {
        return Math.clamp(markdownTocMaxLevel, 1, 6);
    }

    public void setMarkdownTocMaxLevel(int markdownTocMaxLevel) {
        this.markdownTocMaxLevel = Math.clamp(markdownTocMaxLevel, 1, 6);
    }

    /** The values of {@link #getMarkdownDefaultViewMode()}. */
    public static final List<String> MARKDOWN_VIEW_MODES = List.of("editor", "split", "preview");

    /** The values of {@link #getMarkdownUpdateLinksOnRename()}. */
    public static final List<String> LINK_UPDATE_MODES = List.of("ask", "always", "never");

    /** The values of {@link #markdownLintSeverity}; the first is the default. */
    public static final List<String> LINT_SEVERITIES = List.of("warning", "error", "hint");

    /** Markdown-lint rules that are off until the user turns them on ({@link #markdownLintEnabledRules}). */
    public static final Set<String> MARKDOWN_LINT_DEFAULT_OFF = Set.of("MD013", "MD033");

    public static final String DEFAULT_MARKDOWN_IMAGE_NAME = "pasted-image";
    public static final int MIN_PREVIEW_FONT_SIZE = 8;
    public static final int MAX_PREVIEW_FONT_SIZE = 40;
    public static final int MIN_PREVIEW_WIDTH = 320;
    public static final int MAX_PREVIEW_WIDTH = 4000;

    /** "editor", "split" or "preview"; any other stored value reads as "editor". */
    public String getMarkdownDefaultViewMode() {
        return markdownDefaultViewMode != null && MARKDOWN_VIEW_MODES.contains(markdownDefaultViewMode)
                ? markdownDefaultViewMode
                : "editor";
    }

    public void setMarkdownDefaultViewMode(String markdownDefaultViewMode) {
        this.markdownDefaultViewMode = markdownDefaultViewMode;
    }

    /** 0 (the built-in size) or {@link #MIN_PREVIEW_FONT_SIZE}–{@link #MAX_PREVIEW_FONT_SIZE} px. */
    public int getMarkdownPreviewFontSize() {
        return markdownPreviewFontSize <= 0
                ? 0
                : Math.clamp(markdownPreviewFontSize, MIN_PREVIEW_FONT_SIZE, MAX_PREVIEW_FONT_SIZE);
    }

    public void setMarkdownPreviewFontSize(int markdownPreviewFontSize) {
        this.markdownPreviewFontSize = markdownPreviewFontSize;
    }

    /** 0 (the built-in width) or {@link #MIN_PREVIEW_WIDTH}–{@link #MAX_PREVIEW_WIDTH} px. */
    public int getMarkdownPreviewWidth() {
        return markdownPreviewWidth <= 0 ? 0 : Math.clamp(markdownPreviewWidth, MIN_PREVIEW_WIDTH, MAX_PREVIEW_WIDTH);
    }

    public void setMarkdownPreviewWidth(int markdownPreviewWidth) {
        this.markdownPreviewWidth = markdownPreviewWidth;
    }

    public boolean isMarkdownScrollSync() {
        return markdownScrollSync;
    }

    public void setMarkdownScrollSync(boolean markdownScrollSync) {
        this.markdownScrollSync = markdownScrollSync;
    }

    public boolean isMarkdownHideFrontMatter() {
        return markdownHideFrontMatter;
    }

    public void setMarkdownHideFrontMatter(boolean markdownHideFrontMatter) {
        this.markdownHideFrontMatter = markdownHideFrontMatter;
    }

    public boolean isMarkdownSmartTypography() {
        return markdownSmartTypography;
    }

    public void setMarkdownSmartTypography(boolean markdownSmartTypography) {
        this.markdownSmartTypography = markdownSmartTypography;
    }

    public boolean isMarkdownTocSkipTitle() {
        return markdownTocSkipTitle;
    }

    public void setMarkdownTocSkipTitle(boolean markdownTocSkipTitle) {
        this.markdownTocSkipTitle = markdownTocSkipTitle;
    }

    public boolean isMarkdownTocOrdered() {
        return markdownTocOrdered;
    }

    public void setMarkdownTocOrdered(boolean markdownTocOrdered) {
        this.markdownTocOrdered = markdownTocOrdered;
    }

    public boolean isMarkdownTocUpdateOnSave() {
        return markdownTocUpdateOnSave;
    }

    public void setMarkdownTocUpdateOnSave(boolean markdownTocUpdateOnSave) {
        this.markdownTocUpdateOnSave = markdownTocUpdateOnSave;
    }

    /**
     * The base file name (no extension, no folder) of a pasted image. A value that is blank or not a plain
     * file name — a path separator, a character a file system refuses, a leading dot — reads as the default.
     */
    public String getMarkdownImageNamePattern() {
        return normalizeImageName(markdownImageNamePattern);
    }

    public void setMarkdownImageNamePattern(String markdownImageNamePattern) {
        this.markdownImageNamePattern = normalizeImageName(markdownImageNamePattern);
    }

    /** See {@link #getMarkdownImageNamePattern()}. Pure. */
    public static String normalizeImageName(String name) {
        String n = name == null ? "" : name.strip();
        boolean bad = n.isEmpty()
                || n.length() > 80
                || n.startsWith(".")
                || n.endsWith(".")
                || n.chars().anyMatch(c -> c < 0x20 || "/\\<>:\"|?*".indexOf(c) >= 0);
        return bad ? DEFAULT_MARKDOWN_IMAGE_NAME : n;
    }

    public boolean isMarkdownImageAltPrompt() {
        return markdownImageAltPrompt;
    }

    public void setMarkdownImageAltPrompt(boolean markdownImageAltPrompt) {
        this.markdownImageAltPrompt = markdownImageAltPrompt;
    }

    public boolean isMarkdownLintFixOnSave() {
        return markdownLintFixOnSave;
    }

    public void setMarkdownLintFixOnSave(boolean markdownLintFixOnSave) {
        this.markdownLintFixOnSave = markdownLintFixOnSave;
    }

    public List<String> getMarkdownLintEnabledRules() {
        if (markdownLintEnabledRules == null) {
            markdownLintEnabledRules = new ArrayList<>();
        }
        return markdownLintEnabledRules;
    }

    public void setMarkdownLintEnabledRules(List<String> markdownLintEnabledRules) {
        this.markdownLintEnabledRules = markdownLintEnabledRules == null ? new ArrayList<>() : markdownLintEnabledRules;
    }

    public Map<String, String> getMarkdownLintSeverities() {
        if (markdownLintSeverities == null) {
            markdownLintSeverities = new LinkedHashMap<>();
        }
        return markdownLintSeverities;
    }

    public void setMarkdownLintSeverities(Map<String, String> markdownLintSeverities) {
        this.markdownLintSeverities = markdownLintSeverities == null ? new LinkedHashMap<>() : markdownLintSeverities;
    }

    /**
     * Whether the user's settings have Markdown-lint rule {@code code} on: a rule that is on by default
     * unless it is in the disabled list, one that is off by default ({@link #MARKDOWN_LINT_DEFAULT_OFF}) only
     * when it is in the enabled list. Codes compare without regard to case. (A project's own config is
     * applied on top of this by the linter.)
     */
    public boolean isMarkdownLintRuleOn(String code) {
        String c = code == null ? "" : code.strip().toUpperCase(Locale.ROOT);
        Predicate<List<String>> lists =
                list -> list != null && list.stream().anyMatch(x -> x != null && c.equalsIgnoreCase(x.strip()));
        return MARKDOWN_LINT_DEFAULT_OFF.contains(c)
                ? lists.test(markdownLintEnabledRules)
                : !lists.test(getMarkdownLintDisabledRules());
    }

    /** Turns rule {@code code} on or off in whichever of the two lists governs it. */
    public void setMarkdownLintRuleOn(String code, boolean on) {
        String c = code.strip().toUpperCase(Locale.ROOT);
        boolean optIn = MARKDOWN_LINT_DEFAULT_OFF.contains(c);
        List<String> list = new ArrayList<>(optIn ? getMarkdownLintEnabledRules() : getMarkdownLintDisabledRules());
        list.removeIf(x -> x == null || c.equalsIgnoreCase(x.strip()));
        if (on == optIn) {
            list.add(c);
        }
        if (optIn) {
            setMarkdownLintEnabledRules(list);
        } else {
            setMarkdownLintDisabledRules(list);
        }
    }

    /** "warning" (the default), "error" or "hint" for rule {@code code}; an unknown stored value is "warning". */
    public String markdownLintSeverity(String code) {
        if (code != null && markdownLintSeverities != null) {
            for (Map.Entry<String, String> e : markdownLintSeverities.entrySet()) {
                if (e.getKey() != null
                        && code.strip().equalsIgnoreCase(e.getKey().strip())
                        && e.getValue() != null) {
                    String v = e.getValue().strip().toLowerCase(Locale.ROOT);
                    return LINT_SEVERITIES.contains(v) ? v : LINT_SEVERITIES.get(0);
                }
            }
        }
        return LINT_SEVERITIES.get(0);
    }

    /** Sets rule {@code code}'s severity; the default ("warning") is stored as no entry at all. */
    public void setMarkdownLintSeverity(String code, String severity) {
        String c = code.strip().toUpperCase(Locale.ROOT);
        Map<String, String> map = new LinkedHashMap<>(getMarkdownLintSeverities());
        map.keySet().removeIf(k -> k == null || c.equalsIgnoreCase(k.strip()));
        String v = severity == null ? "" : severity.strip().toLowerCase(Locale.ROOT);
        if (LINT_SEVERITIES.contains(v) && !v.equals(LINT_SEVERITIES.get(0))) {
            map.put(c, v);
        }
        setMarkdownLintSeverities(map);
    }

    /** "ask", "always" or "never"; any other stored value reads as "ask". */
    public String getMarkdownUpdateLinksOnRename() {
        return markdownUpdateLinksOnRename != null && LINK_UPDATE_MODES.contains(markdownUpdateLinksOnRename)
                ? markdownUpdateLinksOnRename
                : "ask";
    }

    public void setMarkdownUpdateLinksOnRename(String markdownUpdateLinksOnRename) {
        this.markdownUpdateLinksOnRename = markdownUpdateLinksOnRename;
    }

    public boolean isTypewriterMode() {
        return typewriterMode;
    }

    public void setTypewriterMode(boolean typewriterMode) {
        this.typewriterMode = typewriterMode;
    }

    public boolean isStatusBarWordCount() {
        return statusBarWordCount;
    }

    public void setStatusBarWordCount(boolean statusBarWordCount) {
        this.statusBarWordCount = statusBarWordCount;
    }

    public boolean isHtmlExportEmbedImages() {
        return htmlExportEmbedImages;
    }

    public void setHtmlExportEmbedImages(boolean htmlExportEmbedImages) {
        this.htmlExportEmbedImages = htmlExportEmbedImages;
    }

    public boolean isHtmlExportHighlightCode() {
        return htmlExportHighlightCode;
    }

    public void setHtmlExportHighlightCode(boolean htmlExportHighlightCode) {
        this.htmlExportHighlightCode = htmlExportHighlightCode;
    }

    public boolean isMultiCaret() {
        return multiCaret;
    }

    public void setMultiCaret(boolean multiCaret) {
        this.multiCaret = multiCaret;
    }

    public boolean isCopyWithSyntaxHighlighting() {
        return copyWithSyntaxHighlighting;
    }

    public void setCopyWithSyntaxHighlighting(boolean copyWithSyntaxHighlighting) {
        this.copyWithSyntaxHighlighting = copyWithSyntaxHighlighting;
    }

    public boolean isCopyLineWhenNoSelection() {
        return copyLineWhenNoSelection;
    }

    public void setCopyLineWhenNoSelection(boolean copyLineWhenNoSelection) {
        this.copyLineWhenNoSelection = copyLineWhenNoSelection;
    }

    public boolean isUpdateCheck() {
        return updateCheck;
    }

    public void setUpdateCheck(boolean updateCheck) {
        this.updateCheck = updateCheck;
    }

    public boolean isUpdateCheckAsked() {
        return updateCheckAsked;
    }

    public void setUpdateCheckAsked(boolean updateCheckAsked) {
        this.updateCheckAsked = updateCheckAsked;
    }

    /** The user's own answer to "check for updates?": the setting, and that it was asked. */
    public void chooseUpdateCheck(boolean on) {
        updateCheck = on;
        updateCheckAsked = true;
    }

    public long getLastUpdateCheckEpoch() {
        return lastUpdateCheckEpoch;
    }

    public void setLastUpdateCheckEpoch(long lastUpdateCheckEpoch) {
        this.lastUpdateCheckEpoch = lastUpdateCheckEpoch;
    }

    public String getDismissedUpdateVersion() {
        return dismissedUpdateVersion == null ? "" : dismissedUpdateVersion;
    }

    public void setDismissedUpdateVersion(String dismissedUpdateVersion) {
        this.dismissedUpdateVersion = dismissedUpdateVersion == null ? "" : dismissedUpdateVersion;
    }

    public String getLatestReleaseVersion() {
        return latestReleaseVersion == null ? "" : latestReleaseVersion;
    }

    public void setLatestReleaseVersion(String latestReleaseVersion) {
        this.latestReleaseVersion = latestReleaseVersion == null ? "" : latestReleaseVersion;
    }

    public String getLatestReleaseUrl() {
        return latestReleaseUrl == null ? "" : latestReleaseUrl;
    }

    public void setLatestReleaseUrl(String latestReleaseUrl) {
        this.latestReleaseUrl = latestReleaseUrl == null ? "" : latestReleaseUrl;
    }

    public long getLastUpdateCheckOkEpoch() {
        return lastUpdateCheckOkEpoch;
    }

    public void setLastUpdateCheckOkEpoch(long lastUpdateCheckOkEpoch) {
        this.lastUpdateCheckOkEpoch = lastUpdateCheckOkEpoch;
    }

    public boolean isShowMenuBar() {
        return showMenuBar;
    }

    public void setShowMenuBar(boolean showMenuBar) {
        this.showMenuBar = showMenuBar;
    }

    public boolean isShowToolbar() {
        return showToolbar;
    }

    public void setShowToolbar(boolean showToolbar) {
        this.showToolbar = showToolbar;
    }

    public boolean isShowStatusBar() {
        return showStatusBar;
    }

    public void setShowStatusBar(boolean showStatusBar) {
        this.showStatusBar = showStatusBar;
    }

    public boolean isShowTabBar() {
        return showTabBar;
    }

    public void setShowTabBar(boolean showTabBar) {
        this.showTabBar = showTabBar;
    }

    public boolean isShowBreadcrumb() {
        return showBreadcrumb;
    }

    public void setShowBreadcrumb(boolean showBreadcrumb) {
        this.showBreadcrumb = showBreadcrumb;
    }

    public boolean isShowToolStripe() {
        return showToolStripe;
    }

    public void setShowToolStripe(boolean showToolStripe) {
        this.showToolStripe = showToolStripe;
    }

    public boolean isSimpleMode() {
        return simpleMode;
    }

    public void setSimpleMode(boolean simpleMode) {
        this.simpleMode = simpleMode;
    }

    public String getAutoSave() {
        return autoSave;
    }

    public void setAutoSave(String autoSave) {
        this.autoSave = autoSave;
    }

    public int getAutoSaveDelayMillis() {
        return autoSaveDelayMillis;
    }

    /** Clamped to the range Settings offers, so a hand-edited file cannot set a delay of 0 or of days. */
    public void setAutoSaveDelayMillis(int autoSaveDelayMillis) {
        this.autoSaveDelayMillis =
                Math.clamp(autoSaveDelayMillis, MIN_AUTO_SAVE_DELAY_SECONDS * 1000, MAX_AUTO_SAVE_DELAY_SECONDS * 1000);
    }

    public boolean isProjectSupport() {
        return projectSupport;
    }

    public void setProjectSupport(boolean projectSupport) {
        this.projectSupport = projectSupport;
    }

    public boolean isProjectShowHidden() {
        return projectShowHidden;
    }

    public void setProjectShowHidden(boolean projectShowHidden) {
        this.projectShowHidden = projectShowHidden;
    }

    public boolean isGitSupport() {
        return gitSupport;
    }

    public void setGitSupport(boolean gitSupport) {
        this.gitSupport = gitSupport;
    }

    public boolean isGithubSupport() {
        return githubSupport;
    }

    public void setGithubSupport(boolean githubSupport) {
        this.githubSupport = githubSupport;
    }

    public String getGhPath() {
        return ghPath;
    }

    public void setGhPath(String ghPath) {
        this.ghPath = ghPath == null ? "" : ghPath;
    }

    public boolean isGitlabSupport() {
        return gitlabSupport;
    }

    public void setGitlabSupport(boolean gitlabSupport) {
        this.gitlabSupport = gitlabSupport;
    }

    public String getGlabPath() {
        return glabPath;
    }

    public void setGlabPath(String glabPath) {
        this.glabPath = glabPath == null ? "" : glabPath;
    }

    public String getGitPath() {
        return gitPath;
    }

    public void setGitPath(String gitPath) {
        this.gitPath = gitPath == null ? "" : gitPath;
    }

    public String getGitPullMode() {
        return gitPullMode;
    }

    public void setGitPullMode(String gitPullMode) {
        this.gitPullMode = gitPullMode == null || gitPullMode.isBlank() ? "ff-only" : gitPullMode.strip();
    }

    public boolean isGitAutoFetch() {
        return gitAutoFetch;
    }

    public void setGitAutoFetch(boolean gitAutoFetch) {
        this.gitAutoFetch = gitAutoFetch;
    }

    public int getGitAutoFetchMinutes() {
        return gitAutoFetchMinutes;
    }

    public void setGitAutoFetchMinutes(int gitAutoFetchMinutes) {
        this.gitAutoFetchMinutes = Math.max(1, Math.min(MAX_GIT_AUTO_FETCH_MINUTES, gitAutoFetchMinutes));
    }

    public boolean isSyncEnabled() {
        return syncEnabled;
    }

    public void setSyncEnabled(boolean syncEnabled) {
        this.syncEnabled = syncEnabled;
    }

    public String getSyncRepoUrl() {
        return syncRepoUrl;
    }

    public void setSyncRepoUrl(String syncRepoUrl) {
        this.syncRepoUrl = syncRepoUrl == null ? "" : syncRepoUrl.strip();
    }

    public String getSyncBranch() {
        return syncBranch;
    }

    public void setSyncBranch(String syncBranch) {
        this.syncBranch = syncBranch == null || syncBranch.isBlank() ? "main" : syncBranch.strip();
    }

    public boolean isSyncSnippets() {
        return syncSnippets;
    }

    public void setSyncSnippets(boolean syncSnippets) {
        this.syncSnippets = syncSnippets;
    }

    public boolean isSyncAbbreviations() {
        return syncAbbreviations;
    }

    public void setSyncAbbreviations(boolean syncAbbreviations) {
        this.syncAbbreviations = syncAbbreviations;
    }

    public boolean isSyncTemplates() {
        return syncTemplates;
    }

    public void setSyncTemplates(boolean syncTemplates) {
        this.syncTemplates = syncTemplates;
    }

    public boolean isSyncDictionary() {
        return syncDictionary;
    }

    public void setSyncDictionary(boolean syncDictionary) {
        this.syncDictionary = syncDictionary;
    }

    public boolean isSyncKeybindings() {
        return syncKeybindings;
    }

    public void setSyncKeybindings(boolean syncKeybindings) {
        this.syncKeybindings = syncKeybindings;
    }

    public boolean isSyncMacros() {
        return syncMacros;
    }

    public void setSyncMacros(boolean syncMacros) {
        this.syncMacros = syncMacros;
    }

    public boolean isSyncAuto() {
        return syncAuto;
    }

    public void setSyncAuto(boolean syncAuto) {
        this.syncAuto = syncAuto;
    }

    public int getSyncIntervalMinutes() {
        return syncIntervalMinutes;
    }

    public void setSyncIntervalMinutes(int syncIntervalMinutes) {
        this.syncIntervalMinutes = Math.max(1, Math.min(MAX_GIT_AUTO_FETCH_MINUTES, syncIntervalMinutes));
    }

    /** A day: beyond that "automatically" means nothing. */
    public static final int MAX_GIT_AUTO_FETCH_MINUTES = 24 * 60;

    public boolean isGitBlameInline() {
        return gitBlameInline;
    }

    public void setGitBlameInline(boolean gitBlameInline) {
        this.gitBlameInline = gitBlameInline;
    }

    public boolean isLocalHistory() {
        return localHistory;
    }

    public void setLocalHistory(boolean localHistory) {
        this.localHistory = localHistory;
    }

    public boolean isSavedUndoHistory() {
        return savedUndoHistory;
    }

    public void setSavedUndoHistory(boolean savedUndoHistory) {
        this.savedUndoHistory = savedUndoHistory;
    }

    public boolean isCrashRecovery() {
        return crashRecovery;
    }

    public void setCrashRecovery(boolean crashRecovery) {
        this.crashRecovery = crashRecovery;
    }

    public int getHistoryMaxPerFile() {
        return historyMaxPerFile;
    }

    /** Clamped to the range Settings offers: at least one snapshot is kept for a file. */
    public void setHistoryMaxPerFile(int historyMaxPerFile) {
        this.historyMaxPerFile = Math.clamp(historyMaxPerFile, 1, MAX_HISTORY_PER_FILE);
    }

    public int getHistoryMaxAgeDays() {
        return historyMaxAgeDays;
    }

    /** Clamped to the range Settings offers; 0 keeps snapshots whatever their age. */
    public void setHistoryMaxAgeDays(int historyMaxAgeDays) {
        this.historyMaxAgeDays = Math.clamp(historyMaxAgeDays, 0, MAX_HISTORY_AGE_DAYS);
    }

    public int getHistoryMaxTotalMb() {
        return historyMaxTotalMb;
    }

    /** Clamped to the range Settings offers. */
    public void setHistoryMaxTotalMb(int historyMaxTotalMb) {
        this.historyMaxTotalMb = Math.clamp(historyMaxTotalMb, 1, MAX_HISTORY_TOTAL_MB);
    }

    public boolean isPluginSupport() {
        return pluginSupport;
    }

    public void setPluginSupport(boolean pluginSupport) {
        this.pluginSupport = pluginSupport;
    }

    /** The registry index URL in force: the configured one, or {@link #DEFAULT_PLUGIN_REGISTRY} when blank. */
    @JsonIgnore
    public String getPluginRegistryUrl() {
        return pluginRegistryUrl == null || pluginRegistryUrl.isBlank() ? DEFAULT_PLUGIN_REGISTRY : pluginRegistryUrl;
    }

    /** The persisted form: the URL as configured, blank meaning "use the built-in registry". */
    @JsonProperty("pluginRegistryUrl")
    public String getPluginRegistryUrlRaw() {
        return pluginRegistryUrl == null ? "" : pluginRegistryUrl;
    }

    /**
     * Sets the registry URL. The built-in URL is stored as blank ("follow the default"), whether it comes
     * from the Settings field (which shows the URL in force and hands it back) or from a file an earlier
     * build froze it into — otherwise such an install would keep the old address after the default moves.
     *
     * <p>Anything that is not blank and not an {@code https://} address with a host is refused here, for every
     * caller: the registry in use stays. The Settings field checked this itself, but the palette's "Plugins: Set
     * Registry URL…" saved {@code http://…} or plain text, which Browse then refused.
     */
    @JsonProperty("pluginRegistryUrl")
    public void setPluginRegistryUrl(String pluginRegistryUrl) {
        if (!isAcceptableRegistryUrl(pluginRegistryUrl)) {
            return;
        }
        this.pluginRegistryUrl = pluginRegistryUrl != null && DEFAULT_PLUGIN_REGISTRY.equals(pluginRegistryUrl.strip())
                ? ""
                : pluginRegistryUrl;
    }

    /** Whether {@link #setPluginRegistryUrl} takes {@code url}: blank (the default), or https with a host. */
    public static boolean isAcceptableRegistryUrl(String url) {
        if (url == null || url.isBlank()) {
            return true;
        }
        String u = url.strip();
        if (!u.toLowerCase(Locale.ROOT).startsWith("https://")) {
            return false;
        }
        try {
            String host = URI.create(u).getHost();
            return host != null && !host.isBlank();
        } catch (IllegalArgumentException notAUri) {
            return false;
        }
    }

    public boolean isPluginRequireSignature() {
        return pluginRequireSignature;
    }

    public void setPluginRequireSignature(boolean pluginRequireSignature) {
        this.pluginRequireSignature = pluginRequireSignature;
    }

    public boolean isMermaidSupport() {
        return mermaidSupport;
    }

    public void setMermaidSupport(boolean mermaidSupport) {
        this.mermaidSupport = mermaidSupport;
    }

    public String getMmdcPath() {
        return mmdcPath == null ? "" : mmdcPath;
    }

    public void setMmdcPath(String mmdcPath) {
        this.mmdcPath = mmdcPath == null ? "" : mmdcPath;
    }

    public String getMaidPath() {
        return maidPath == null ? "" : maidPath;
    }

    public void setMaidPath(String maidPath) {
        this.maidPath = maidPath == null ? "" : maidPath;
    }

    public boolean isDiagramSupport() {
        return diagramSupport;
    }

    public void setDiagramSupport(boolean diagramSupport) {
        this.diagramSupport = diagramSupport;
    }

    public String getDotPath() {
        return dotPath == null ? "" : dotPath;
    }

    public void setDotPath(String dotPath) {
        this.dotPath = dotPath == null ? "" : dotPath;
    }

    public String getPlantumlPath() {
        return plantumlPath == null ? "" : plantumlPath;
    }

    public void setPlantumlPath(String plantumlPath) {
        this.plantumlPath = plantumlPath == null ? "" : plantumlPath;
    }

    public boolean isTypstSupport() {
        return typstSupport;
    }

    public void setTypstSupport(boolean typstSupport) {
        this.typstSupport = typstSupport;
    }

    public String getTypstPath() {
        return typstPath == null ? "" : typstPath;
    }

    public void setTypstPath(String typstPath) {
        this.typstPath = typstPath == null ? "" : typstPath;
    }

    public boolean isMavenSupport() {
        return mavenSupport;
    }

    public void setMavenSupport(boolean mavenSupport) {
        this.mavenSupport = mavenSupport;
    }

    public boolean isTestRunner() {
        return testRunner;
    }

    public void setTestRunner(boolean testRunner) {
        this.testRunner = testRunner;
    }

    public boolean isBuildBeforeRun() {
        return buildBeforeRun;
    }

    public void setBuildBeforeRun(boolean buildBeforeRun) {
        this.buildBeforeRun = buildBeforeRun;
    }

    public String getMavenCommand() {
        return mavenCommand == null ? "" : mavenCommand;
    }

    public void setMavenCommand(String mavenCommand) {
        this.mavenCommand = mavenCommand == null ? "" : mavenCommand;
    }

    public String getMavenJdkHome() {
        return mavenJdkHome == null ? "" : mavenJdkHome;
    }

    public void setMavenJdkHome(String mavenJdkHome) {
        this.mavenJdkHome = mavenJdkHome == null ? "" : mavenJdkHome;
    }

    /** The catalog URL in force: the configured one, or {@link #DEFAULT_MAVEN_ARCHETYPE_CATALOG} when blank. */
    @JsonIgnore
    public String getMavenArchetypeCatalogUrl() {
        return mavenArchetypeCatalogUrl == null || mavenArchetypeCatalogUrl.isBlank()
                ? DEFAULT_MAVEN_ARCHETYPE_CATALOG
                : mavenArchetypeCatalogUrl;
    }

    /** The persisted form: the URL as configured, blank meaning "use the built-in catalog". */
    @JsonProperty("mavenArchetypeCatalogUrl")
    public String getMavenArchetypeCatalogUrlRaw() {
        return mavenArchetypeCatalogUrl == null ? "" : mavenArchetypeCatalogUrl;
    }

    /**
     * Sets the catalog URL. The built-in URL is stored as blank ("follow the default"), as for
     * {@link #setPluginRegistryUrl}: the Settings field shows the URL in force and hands it back.
     */
    @JsonProperty("mavenArchetypeCatalogUrl")
    public void setMavenArchetypeCatalogUrl(String mavenArchetypeCatalogUrl) {
        this.mavenArchetypeCatalogUrl = mavenArchetypeCatalogUrl == null
                        || DEFAULT_MAVEN_ARCHETYPE_CATALOG.equals(mavenArchetypeCatalogUrl.strip())
                ? ""
                : mavenArchetypeCatalogUrl;
    }

    public boolean isNpmSupport() {
        return npmSupport;
    }

    public void setNpmSupport(boolean npmSupport) {
        this.npmSupport = npmSupport;
    }

    public String getNpmCommand() {
        return npmCommand == null ? "" : npmCommand;
    }

    public void setNpmCommand(String npmCommand) {
        this.npmCommand = npmCommand == null ? "" : npmCommand;
    }

    public boolean isCargoSupport() {
        return cargoSupport;
    }

    public void setCargoSupport(boolean cargoSupport) {
        this.cargoSupport = cargoSupport;
    }

    public String getCargoCommand() {
        return cargoCommand == null ? "" : cargoCommand;
    }

    public void setCargoCommand(String cargoCommand) {
        this.cargoCommand = cargoCommand == null ? "" : cargoCommand;
    }

    public boolean isGoSupport() {
        return goSupport;
    }

    public void setGoSupport(boolean goSupport) {
        this.goSupport = goSupport;
    }

    public String getGoCommand() {
        return goCommand == null ? "" : goCommand;
    }

    public void setGoCommand(String goCommand) {
        this.goCommand = goCommand == null ? "" : goCommand;
    }

    public boolean isGradleSupport() {
        return gradleSupport;
    }

    public void setGradleSupport(boolean gradleSupport) {
        this.gradleSupport = gradleSupport;
    }

    public String getGradleCommand() {
        return gradleCommand == null ? "" : gradleCommand;
    }

    public void setGradleCommand(String gradleCommand) {
        this.gradleCommand = gradleCommand == null ? "" : gradleCommand;
    }

    public boolean isSbtSupport() {
        return sbtSupport;
    }

    public void setSbtSupport(boolean sbtSupport) {
        this.sbtSupport = sbtSupport;
    }

    public String getSbtCommand() {
        return sbtCommand == null ? "" : sbtCommand;
    }

    public void setSbtCommand(String sbtCommand) {
        this.sbtCommand = sbtCommand == null ? "" : sbtCommand;
    }

    public boolean isMillSupport() {
        return millSupport;
    }

    public void setMillSupport(boolean millSupport) {
        this.millSupport = millSupport;
    }

    public String getMillCommand() {
        return millCommand == null ? "" : millCommand;
    }

    public void setMillCommand(String millCommand) {
        this.millCommand = millCommand == null ? "" : millCommand;
    }

    public boolean isScalaCliSupport() {
        return scalaCliSupport;
    }

    public void setScalaCliSupport(boolean scalaCliSupport) {
        this.scalaCliSupport = scalaCliSupport;
    }

    public String getScalaCliCommand() {
        return scalaCliCommand == null ? "" : scalaCliCommand;
    }

    public void setScalaCliCommand(String scalaCliCommand) {
        this.scalaCliCommand = scalaCliCommand == null ? "" : scalaCliCommand;
    }

    public boolean isClojureCliSupport() {
        return clojureCliSupport;
    }

    public void setClojureCliSupport(boolean clojureCliSupport) {
        this.clojureCliSupport = clojureCliSupport;
    }

    public String getClojureCliCommand() {
        return clojureCliCommand == null ? "" : clojureCliCommand;
    }

    public void setClojureCliCommand(String clojureCliCommand) {
        this.clojureCliCommand = clojureCliCommand == null ? "" : clojureCliCommand;
    }

    public boolean isLeiningenSupport() {
        return leiningenSupport;
    }

    public void setLeiningenSupport(boolean leiningenSupport) {
        this.leiningenSupport = leiningenSupport;
    }

    public String getLeiningenCommand() {
        return leiningenCommand == null ? "" : leiningenCommand;
    }

    public void setLeiningenCommand(String leiningenCommand) {
        this.leiningenCommand = leiningenCommand == null ? "" : leiningenCommand;
    }

    public boolean isBabashkaSupport() {
        return babashkaSupport;
    }

    public void setBabashkaSupport(boolean babashkaSupport) {
        this.babashkaSupport = babashkaSupport;
    }

    public String getBabashkaCommand() {
        return babashkaCommand == null ? "" : babashkaCommand;
    }

    public void setBabashkaCommand(String babashkaCommand) {
        this.babashkaCommand = babashkaCommand == null ? "" : babashkaCommand;
    }

    /** gpg-agent's own pinentry asks for passphrases (Editora never sees them). */
    public static final String PASSPHRASE_PROMPT_AGENT = "agent";
    /** Editora asks, and hands the passphrase to gpg by loopback (it is never stored). */
    public static final String PASSPHRASE_PROMPT_EDITORA = "editora";

    public String getEncryptionGpgPath() {
        return encryptionGpgPath == null ? "" : encryptionGpgPath;
    }

    public void setEncryptionGpgPath(String encryptionGpgPath) {
        this.encryptionGpgPath = encryptionGpgPath == null ? "" : encryptionGpgPath.strip();
    }

    public boolean isEncryptionIncludeSelf() {
        return encryptionIncludeSelf;
    }

    public void setEncryptionIncludeSelf(boolean encryptionIncludeSelf) {
        this.encryptionIncludeSelf = encryptionIncludeSelf;
    }

    public String getEncryptionDefaultKey() {
        return encryptionDefaultKey == null ? "" : encryptionDefaultKey;
    }

    public void setEncryptionDefaultKey(String encryptionDefaultKey) {
        this.encryptionDefaultKey = encryptionDefaultKey == null ? "" : encryptionDefaultKey.strip();
    }

    public String getEncryptionPassphrasePrompt() {
        return PASSPHRASE_PROMPT_EDITORA.equals(encryptionPassphrasePrompt)
                ? PASSPHRASE_PROMPT_EDITORA
                : PASSPHRASE_PROMPT_AGENT;
    }

    public void setEncryptionPassphrasePrompt(String encryptionPassphrasePrompt) {
        this.encryptionPassphrasePrompt = PASSPHRASE_PROMPT_EDITORA.equals(encryptionPassphrasePrompt)
                ? PASSPHRASE_PROMPT_EDITORA
                : PASSPHRASE_PROMPT_AGENT;
    }

    /** "Start with": the IDE window only (the default, and what every launch did before the ADE). */
    public static final String START_WITH_IDE = "ide";
    /** "Start with": the ADE window only. */
    public static final String START_WITH_ADE = "ade";
    /** "Start with": the IDE window and the ADE window. */
    public static final String START_WITH_BOTH = "both";
    /** The "Start with" values, in the order the Settings row and the palette list them. */
    public static final List<String> START_WITH_CHOICES = List.of(START_WITH_IDE, START_WITH_ADE, START_WITH_BOTH);

    /** The ADE sidebar groups chats by project: its one grouping since the status grouping went. */
    public static final String ADE_SORT_PROJECT = "project";

    /**
     * How the ADE's sessions sidebar groups its chats: {@link #ADE_SORT_PROJECT}, whatever the file says. The By
     * status grouping went with decision 3 of docs/ade-projects.md (a Needs you group sits over the projects); a
     * {@code "status"} kept from before reads as the project tree, with no schema change. Nothing reads it.
     */
    public String getAdeSidebarSort() {
        return ADE_SORT_PROJECT;
    }

    /** Kept for settings.json's shape: any value, {@code "status"} too, is the project tree. */
    public void setAdeSidebarSort(@Nullable String sort) {
        this.adeSidebarSort = ADE_SORT_PROJECT;
    }

    public boolean isAdeAutoAdvance() {
        return adeAutoAdvance;
    }

    public void setAdeAutoAdvance(boolean adeAutoAdvance) {
        this.adeAutoAdvance = adeAutoAdvance;
    }

    public boolean isAdeKeepAwake() {
        return adeKeepAwake;
    }

    public void setAdeKeepAwake(boolean adeKeepAwake) {
        this.adeKeepAwake = adeKeepAwake;
    }

    public boolean isAdeAlwaysExpandWork() {
        return adeAlwaysExpandWork;
    }

    public void setAdeAlwaysExpandWork(boolean adeAlwaysExpandWork) {
        this.adeAlwaysExpandWork = adeAlwaysExpandWork;
    }

    public boolean isAdeReduceMotion() {
        return adeReduceMotion;
    }

    public void setAdeReduceMotion(boolean adeReduceMotion) {
        this.adeReduceMotion = adeReduceMotion;
    }

    public boolean isAdeTrayIcon() {
        return adeTrayIcon;
    }

    public void setAdeTrayIcon(boolean adeTrayIcon) {
        this.adeTrayIcon = adeTrayIcon;
    }

    public boolean isAdeCloseToTray() {
        return adeCloseToTray;
    }

    public void setAdeCloseToTray(boolean adeCloseToTray) {
        this.adeCloseToTray = adeCloseToTray;
    }

    public boolean isAdeStartInTray() {
        return adeStartInTray;
    }

    public void setAdeStartInTray(boolean adeStartInTray) {
        this.adeStartInTray = adeStartInTray;
    }

    /** The ADE's spacing as it always was (the default). */
    public static final String ADE_DENSITY_COMFORTABLE = "comfortable";
    /** The ADE's tighter spacing: more rows and more of the transcript on the screen. */
    public static final String ADE_DENSITY_COMPACT = "compact";
    /** The ADE's densities, in the order the Settings row and the palette list them. */
    public static final List<String> ADE_DENSITY_CHOICES = List.of(ADE_DENSITY_COMFORTABLE, ADE_DENSITY_COMPACT);

    /** The ADE window's density: one of {@link #ADE_DENSITY_CHOICES}. */
    public String getAdeDensity() {
        return ADE_DENSITY_CHOICES.contains(adeDensity) ? adeDensity : ADE_DENSITY_COMFORTABLE;
    }

    public void setAdeDensity(@Nullable String value) {
        this.adeDensity = value != null && ADE_DENSITY_CHOICES.contains(value) ? value : ADE_DENSITY_COMFORTABLE;
    }

    /** The ADE transcript's reading column at 600 px. */
    public static final String ADE_READING_NARROW = "narrow";
    /** The ADE transcript's reading column at 720 px (the default). */
    public static final String ADE_READING_NORMAL = "normal";
    /** The ADE transcript's reading column at 960 px. */
    public static final String ADE_READING_WIDE = "wide";
    /** The ADE transcript's reading column as wide as the transcript. */
    public static final String ADE_READING_FULL = "full";
    /** The ADE's reading widths, narrowest first, as the Settings row and the palette list them. */
    public static final List<String> ADE_READING_WIDTH_CHOICES =
            List.of(ADE_READING_NARROW, ADE_READING_NORMAL, ADE_READING_WIDE, ADE_READING_FULL);

    /** The ADE transcript's reading width: one of {@link #ADE_READING_WIDTH_CHOICES}. */
    public String getAdeReadingWidth() {
        return ADE_READING_WIDTH_CHOICES.contains(adeReadingWidth) ? adeReadingWidth : ADE_READING_NORMAL;
    }

    public void setAdeReadingWidth(@Nullable String value) {
        this.adeReadingWidth = value != null && ADE_READING_WIDTH_CHOICES.contains(value) ? value : ADE_READING_NORMAL;
    }

    /**
     * The reading column's width in logical pixels at 100 % zoom for {@code choice}: 600, 720, 960, or
     * {@link Double#MAX_VALUE} for {@link #ADE_READING_FULL}; an unknown choice is {@link #ADE_READING_NORMAL}'s. Pure.
     */
    public static double adeReadingColumn(@Nullable String choice) {
        return switch (choice == null ? ADE_READING_NORMAL : choice) {
            case ADE_READING_NARROW -> 600;
            case ADE_READING_WIDE -> 960;
            case ADE_READING_FULL -> Double.MAX_VALUE;
            default -> 720;
        };
    }

    /** Enter while a turn runs queues the prompt for after it (the default). */
    public static final String ADE_ENTER_QUEUE = "queue";
    /** Enter while a turn runs sends the prompt into it, in a session whose agent takes one (the Claude Code CLI). */
    public static final String ADE_ENTER_STEER = "steer";
    /** What Enter while a turn runs may do, in the order the Settings row and the palette list them. */
    public static final List<String> ADE_ENTER_CHOICES = List.of(ADE_ENTER_QUEUE, ADE_ENTER_STEER);

    /** What Enter does while a turn runs: one of {@link #ADE_ENTER_CHOICES}. */
    public String getAdeEnterDuringTurn() {
        return ADE_ENTER_CHOICES.contains(adeEnterDuringTurn) ? adeEnterDuringTurn : ADE_ENTER_QUEUE;
    }

    public void setAdeEnterDuringTurn(@Nullable String value) {
        this.adeEnterDuringTurn = value != null && ADE_ENTER_CHOICES.contains(value) ? value : ADE_ENTER_QUEUE;
    }

    /** The branch prefix a new ADE session's worktree gets when none is set: {@code agent/}. */
    public static final String ADE_BRANCH_PREFIX_DEFAULT = "agent/";

    /**
     * The branch prefix of a new ADE session's worktree, as stored (may be empty); the ADE checks it as a Git ref
     * prefix before use and takes {@link #ADE_BRANCH_PREFIX_DEFAULT} for one that is not.
     */
    public String getAdeBranchPrefix() {
        return adeBranchPrefix == null ? ADE_BRANCH_PREFIX_DEFAULT : adeBranchPrefix;
    }

    /** Null keeps the default; anything else is kept stripped, an empty prefix included. */
    public void setAdeBranchPrefix(@Nullable String prefix) {
        this.adeBranchPrefix = prefix == null ? ADE_BRANCH_PREFIX_DEFAULT : prefix.strip();
    }

    public boolean isAdeArchiveOnMerge() {
        return adeArchiveOnMerge;
    }

    public void setAdeArchiveOnMerge(boolean adeArchiveOnMerge) {
        this.adeArchiveOnMerge = adeArchiveOnMerge;
    }

    /** An ADE notification is never posted. */
    public static final String ADE_NOTIFY_OFF = "off";
    /** An ADE notification is posted unless you are looking at that session in the ADE window (the default). */
    public static final String ADE_NOTIFY_NOT_VIEWING = "notViewing";
    /** An ADE notification is always posted. */
    public static final String ADE_NOTIFY_ALWAYS = "always";
    /** The ADE notification choices, in the order the Settings rows and the palette list them. */
    public static final List<String> ADE_NOTIFY_CHOICES =
            List.of(ADE_NOTIFY_OFF, ADE_NOTIFY_NOT_VIEWING, ADE_NOTIFY_ALWAYS);

    /** {@code value} as an ADE notification choice: one of {@link #ADE_NOTIFY_CHOICES}, "when not viewing" else. */
    static String adeNotifyOf(@Nullable String value) {
        return value != null && ADE_NOTIFY_CHOICES.contains(value) ? value : ADE_NOTIFY_NOT_VIEWING;
    }

    public String getAdeNotifyNeedsYou() {
        return adeNotifyOf(adeNotifyNeedsYou);
    }

    public void setAdeNotifyNeedsYou(@Nullable String value) {
        this.adeNotifyNeedsYou = adeNotifyOf(value);
    }

    public String getAdeNotifyDone() {
        return adeNotifyOf(adeNotifyDone);
    }

    public void setAdeNotifyDone(@Nullable String value) {
        this.adeNotifyDone = adeNotifyOf(value);
    }

    public String getAdeNotifyFailed() {
        return adeNotifyOf(adeNotifyFailed);
    }

    public void setAdeNotifyFailed(@Nullable String value) {
        this.adeNotifyFailed = adeNotifyOf(value);
    }

    /** Auto-fix's default turns per pull request in a rolling hour. */
    public static final int ADE_AUTOFIX_PER_HOUR = 3;
    /** Auto-fix's default count of pushed heads the same check may fail on before it stops. */
    public static final int ADE_AUTOFIX_STOP_AFTER = 3;
    /** No review comment wakes the chat. */
    public static final String ADE_AUTOFIX_COMMENTS_OFF = "off";
    /** Comments from people who can write to the repository wake it (the default). */
    public static final String ADE_AUTOFIX_COMMENTS_WRITE = "writeAccess";
    /** Comments from people who can write, and from apps, wake it. */
    public static final String ADE_AUTOFIX_COMMENTS_APPS = "writeAccessAndApps";
    /** The comment choices, in the order the Settings row and the palette list them. */
    public static final List<String> ADE_AUTOFIX_COMMENT_CHOICES =
            List.of(ADE_AUTOFIX_COMMENTS_OFF, ADE_AUTOFIX_COMMENTS_WRITE, ADE_AUTOFIX_COMMENTS_APPS);

    public int getAdeAutofixPerHour() {
        return Math.clamp(adeAutofixPerHour, 1, 10);
    }

    public void setAdeAutofixPerHour(int value) {
        this.adeAutofixPerHour = Math.clamp(value, 1, 10);
    }

    public int getAdeAutofixStopAfter() {
        return Math.clamp(adeAutofixStopAfter, 2, 10);
    }

    public void setAdeAutofixStopAfter(int value) {
        this.adeAutofixStopAfter = Math.clamp(value, 2, 10);
    }

    public boolean isAdeAutofixConflicts() {
        return adeAutofixConflicts;
    }

    public void setAdeAutofixConflicts(boolean value) {
        this.adeAutofixConflicts = value;
    }

    public String getAdeAutofixComments() {
        return ADE_AUTOFIX_COMMENT_CHOICES.contains(adeAutofixComments)
                ? adeAutofixComments
                : ADE_AUTOFIX_COMMENTS_WRITE;
    }

    public void setAdeAutofixComments(@Nullable String value) {
        this.adeAutofixComments =
                value != null && ADE_AUTOFIX_COMMENT_CHOICES.contains(value) ? value : ADE_AUTOFIX_COMMENTS_WRITE;
    }

    public String getAdeAutofixIgnoredChecks() {
        return adeAutofixIgnoredChecks;
    }

    public void setAdeAutofixIgnoredChecks(@Nullable String value) {
        this.adeAutofixIgnoredChecks = value == null ? "" : value.strip();
    }

    /** {@code value}, Settings' comma-separated globs, as a list without blanks. */
    public static List<String> globsOf(String value) {
        List<String> out = new ArrayList<>();
        for (String g : value.split(",")) {
            if (!g.isBlank()) {
                out.add(g.strip());
            }
        }
        return List.copyOf(out);
    }

    public boolean isAdeAutofixNewPrs() {
        return adeAutofixNewPrs;
    }

    public void setAdeAutofixNewPrs(boolean value) {
        this.adeAutofixNewPrs = value;
    }

    public String getAdeNotifyAutofix() {
        return adeNotifyOf(adeNotifyAutofix);
    }

    public void setAdeNotifyAutofix(@Nullable String value) {
        this.adeNotifyAutofix = adeNotifyOf(value);
    }

    public String getAdeNotifyAutofixStarted() {
        return adeNotifyAutofixStarted != null && ADE_NOTIFY_CHOICES.contains(adeNotifyAutofixStarted)
                ? adeNotifyAutofixStarted
                : ADE_NOTIFY_OFF;
    }

    public void setAdeNotifyAutofixStarted(@Nullable String value) {
        this.adeNotifyAutofixStarted = value != null && ADE_NOTIFY_CHOICES.contains(value) ? value : ADE_NOTIFY_OFF;
    }

    /** The mode a new ADE session starts in, by agent id (the New session dialog's last choice). */
    public Map<String, String> getAdeStartModes() {
        if (adeStartModes == null) {
            adeStartModes = new LinkedHashMap<>();
        }
        return adeStartModes;
    }

    public void setAdeStartModes(@Nullable Map<String, String> modes) {
        this.adeStartModes = modes == null ? new LinkedHashMap<>() : new LinkedHashMap<>(modes);
    }

    /** The model a new ADE session starts with, by agent id (the New session dialog's last choice). */
    public Map<String, String> getAdeStartModels() {
        if (adeStartModels == null) {
            adeStartModels = new LinkedHashMap<>();
        }
        return adeStartModels;
    }

    public void setAdeStartModels(@Nullable Map<String, String> models) {
        this.adeStartModels = models == null ? new LinkedHashMap<>() : new LinkedHashMap<>(models);
    }

    /** The modes each agent last offered in the ADE: agent id → (mode id → name), in the agent's order. */
    public Map<String, Map<String, String>> getAdeKnownModes() {
        if (adeKnownModes == null) {
            adeKnownModes = new LinkedHashMap<>();
        }
        return adeKnownModes;
    }

    public void setAdeKnownModes(@Nullable Map<String, Map<String, String>> modes) {
        this.adeKnownModes = modes == null ? new LinkedHashMap<>() : new LinkedHashMap<>(modes);
    }

    /** The models each agent last offered in the ADE: agent id → (model id → name), in the agent's order. */
    public Map<String, Map<String, String>> getAdeKnownModels() {
        if (adeKnownModels == null) {
            adeKnownModels = new LinkedHashMap<>();
        }
        return adeKnownModels;
    }

    public void setAdeKnownModels(@Nullable Map<String, Map<String, String>> models) {
        this.adeKnownModels = models == null ? new LinkedHashMap<>() : new LinkedHashMap<>(models);
    }

    /** The program of the ADE's browser; blank: the first Chromium-family browser found. */
    public String getAdeBrowserProgram() {
        return adeBrowserProgram == null ? "" : adeBrowserProgram;
    }

    public void setAdeBrowserProgram(@Nullable String program) {
        this.adeBrowserProgram = program == null ? "" : program.strip();
    }

    /** Which window a launch opens when its command line does not say: one of {@link #START_WITH_CHOICES}. */
    public String getStartWith() {
        return startWithOf(startWith);
    }

    /** Sets "Start with"; anything but {@code "ade"} or {@code "both"} (a hand edit, a typo) is the IDE. */
    public void setStartWith(@Nullable String startWith) {
        this.startWith = startWithOf(startWith);
    }

    /** {@code value} as a "Start with" value: one of {@link #START_WITH_CHOICES}, the IDE when it is none. Pure. */
    static String startWithOf(@Nullable String value) {
        String v = value == null ? "" : value.strip().toLowerCase(Locale.ROOT);
        return START_WITH_CHOICES.contains(v) ? v : START_WITH_IDE;
    }

    public boolean isEncryptionLanguageServers() {
        return encryptionLanguageServers;
    }

    public void setEncryptionLanguageServers(boolean encryptionLanguageServers) {
        this.encryptionLanguageServers = encryptionLanguageServers;
    }

    public List<String> getEncryptionRecentRecipients() {
        return encryptionRecentRecipients == null ? List.of() : encryptionRecentRecipients;
    }

    public void setEncryptionRecentRecipients(List<String> recent) {
        this.encryptionRecentRecipients = recent == null ? new ArrayList<>() : new ArrayList<>(recent);
    }

    /** Puts {@code used} first in the recent-recipients list, keeping at most 20. */
    public void rememberEncryptionRecipients(List<String> used) {
        List<String> next = new ArrayList<>(used);
        for (String id : getEncryptionRecentRecipients()) {
            if (!next.contains(id)) {
                next.add(id);
            }
        }
        encryptionRecentRecipients = new ArrayList<>(next.subList(0, Math.min(20, next.size())));
    }

    public boolean isRipgrepSearch() {
        return ripgrepSearch;
    }

    public void setRipgrepSearch(boolean ripgrepSearch) {
        this.ripgrepSearch = ripgrepSearch;
    }

    public String getRipgrepCommand() {
        return ripgrepCommand == null ? "" : ripgrepCommand;
    }

    public void setRipgrepCommand(String ripgrepCommand) {
        this.ripgrepCommand = ripgrepCommand == null ? "" : ripgrepCommand;
    }

    public boolean isSearchRespectGitignore() {
        return searchRespectGitignore;
    }

    public void setSearchRespectGitignore(boolean searchRespectGitignore) {
        this.searchRespectGitignore = searchRespectGitignore;
    }

    public boolean isLspSupport() {
        return lspSupport;
    }

    public void setLspSupport(boolean lspSupport) {
        this.lspSupport = lspSupport;
    }

    public boolean isLspInstallPrompts() {
        return lspInstallPrompts;
    }

    public void setLspInstallPrompts(boolean lspInstallPrompts) {
        this.lspInstallPrompts = lspInstallPrompts;
    }

    public boolean isDebugSupport() {
        return debugSupport;
    }

    public void setDebugSupport(boolean debugSupport) {
        this.debugSupport = debugSupport;
    }

    public boolean isDebugStepFilters() {
        return debugStepFilters;
    }

    public void setDebugStepFilters(boolean debugStepFilters) {
        this.debugStepFilters = debugStepFilters;
    }

    public boolean isDebugShowStatics() {
        return debugShowStatics;
    }

    public void setDebugShowStatics(boolean debugShowStatics) {
        this.debugShowStatics = debugShowStatics;
    }

    public boolean isDebugShowToString() {
        return debugShowToString;
    }

    public void setDebugShowToString(boolean debugShowToString) {
        this.debugShowToString = debugShowToString;
    }

    public int getDebugHistoryStops() {
        return Math.max(0, Math.min(debugHistoryStops, MAX_DEBUG_HISTORY_STOPS));
    }

    public void setDebugHistoryStops(int debugHistoryStops) {
        this.debugHistoryStops = Math.max(0, Math.min(debugHistoryStops, MAX_DEBUG_HISTORY_STOPS));
    }

    /** The most stops Debug History may keep. */
    public static final int MAX_DEBUG_HISTORY_STOPS = 5_000;

    public boolean isDebugGoHideRuntimeGoroutines() {
        return debugGoHideRuntimeGoroutines;
    }

    public void setDebugGoHideRuntimeGoroutines(boolean hide) {
        this.debugGoHideRuntimeGoroutines = hide;
    }

    public String getDebugGoPprofLabels() {
        return debugGoPprofLabels == null ? "" : debugGoPprofLabels;
    }

    public void setDebugGoPprofLabels(String labels) {
        this.debugGoPprofLabels = labels == null ? "" : labels.strip();
    }

    public String getDebugGoGoroutineFilter() {
        return debugGoGoroutineFilter == null ? "" : debugGoGoroutineFilter;
    }

    public void setDebugGoGoroutineFilter(String filter) {
        this.debugGoGoroutineFilter = filter == null ? "" : filter.strip();
    }

    public String getDebugPythonTemplates() {
        return PythonTemplates.Mode.of(debugPythonTemplates).setting();
    }

    public void setDebugPythonTemplates(String mode) {
        this.debugPythonTemplates = PythonTemplates.Mode.of(mode).setting();
    }

    public int getDebugEvaluationTimeLimit() {
        return Math.max(0, Math.min(debugEvaluationTimeLimit, MAX_DEBUG_EVALUATION_TIME_LIMIT));
    }

    public void setDebugEvaluationTimeLimit(int seconds) {
        this.debugEvaluationTimeLimit = Math.max(0, Math.min(seconds, MAX_DEBUG_EVALUATION_TIME_LIMIT));
    }

    /** The longest evaluation time limit, in seconds. */
    public static final int MAX_DEBUG_EVALUATION_TIME_LIMIT = 3_600;

    public boolean isDebugStepTiming() {
        return debugStepTiming;
    }

    public void setDebugStepTiming(boolean debugStepTiming) {
        this.debugStepTiming = debugStepTiming;
    }

    public List<TypeRenderer> getDebugTypeRenderers() {
        return debugTypeRenderers == null ? List.of() : debugTypeRenderers;
    }

    public void setDebugTypeRenderers(List<TypeRenderer> debugTypeRenderers) {
        this.debugTypeRenderers = debugTypeRenderers == null ? new ArrayList<>() : debugTypeRenderers;
    }

    public List<StepFilter> getDebugStepFilterList() {
        return debugStepFilterList == null ? List.of() : debugStepFilterList;
    }

    public void setDebugStepFilterList(List<StepFilter> debugStepFilterList) {
        this.debugStepFilterList = debugStepFilterList == null ? new ArrayList<>() : debugStepFilterList;
    }

    public boolean isDebugPythonSubprocesses() {
        return debugPythonSubprocesses;
    }

    public void setDebugPythonSubprocesses(boolean debugPythonSubprocesses) {
        this.debugPythonSubprocesses = debugPythonSubprocesses;
    }

    public boolean isDebugSuspendAllThreads() {
        return debugSuspendAllThreads;
    }

    public void setDebugSuspendAllThreads(boolean debugSuspendAllThreads) {
        this.debugSuspendAllThreads = debugSuspendAllThreads;
    }

    public String getDebugBrowser() {
        return debugBrowser == null ? "" : debugBrowser;
    }

    public void setDebugBrowser(@Nullable String debugBrowser) {
        this.debugBrowser = debugBrowser == null ? "" : debugBrowser;
    }

    public String getDebugExceptionTypes() {
        return debugExceptionTypes == null ? "" : debugExceptionTypes;
    }

    public void setDebugExceptionTypes(String debugExceptionTypes) {
        this.debugExceptionTypes = debugExceptionTypes == null ? "" : debugExceptionTypes.strip();
    }

    public boolean isDebugProgramConsole() {
        return debugProgramConsole;
    }

    public void setDebugProgramConsole(boolean debugProgramConsole) {
        this.debugProgramConsole = debugProgramConsole;
    }

    public String getDebugHotCodeReplace() {
        return debugHotCodeReplace == null || debugHotCodeReplace.isBlank() ? "auto" : debugHotCodeReplace;
    }

    public void setDebugHotCodeReplace(String debugHotCodeReplace) {
        this.debugHotCodeReplace = debugHotCodeReplace;
    }

    public String getTerminalShell() {
        return terminalShell == null ? "" : terminalShell;
    }

    public void setTerminalShell(String terminalShell) {
        this.terminalShell = terminalShell == null ? "" : terminalShell.strip();
    }

    /** Clamped on read too: a hand-edited million-line scrollback would exhaust memory at the next tab. */
    public int getTerminalScrollback() {
        return Math.clamp(terminalScrollback, 0, TERMINAL_SCROLLBACK_MAX);
    }

    public void setTerminalScrollback(int terminalScrollback) {
        this.terminalScrollback = Math.clamp(terminalScrollback, 0, TERMINAL_SCROLLBACK_MAX);
    }

    public int getTerminalFontSize() {
        return terminalFontSize <= 0 ? 0 : Math.clamp(terminalFontSize, 6, 72);
    }

    public void setTerminalFontSize(int terminalFontSize) {
        this.terminalFontSize = terminalFontSize <= 0 ? 0 : Math.clamp(terminalFontSize, 6, 72);
    }

    public String getTerminalCursor() {
        return switch (terminalCursor == null ? "" : terminalCursor) {
            case "underline", "bar" -> terminalCursor;
            default -> "block";
        };
    }

    public void setTerminalCursor(String terminalCursor) {
        this.terminalCursor = terminalCursor;
    }

    public boolean isTerminalBell() {
        return terminalBell;
    }

    public void setTerminalBell(boolean terminalBell) {
        this.terminalBell = terminalBell;
    }

    public boolean isTerminalConfirmClose() {
        return terminalConfirmClose;
    }

    public void setTerminalConfirmClose(boolean terminalConfirmClose) {
        this.terminalConfirmClose = terminalConfirmClose;
    }

    public boolean isTerminalShellIntegration() {
        return terminalShellIntegration;
    }

    public void setTerminalShellIntegration(boolean terminalShellIntegration) {
        this.terminalShellIntegration = terminalShellIntegration;
    }

    public boolean isTerminalTypeAhead() {
        return terminalTypeAhead;
    }

    public void setTerminalTypeAhead(boolean terminalTypeAhead) {
        this.terminalTypeAhead = terminalTypeAhead;
    }

    public boolean isDebugProgramInTerminal() {
        return debugProgramInTerminal;
    }

    public void setDebugProgramInTerminal(boolean debugProgramInTerminal) {
        this.debugProgramInTerminal = debugProgramInTerminal;
    }

    public boolean isTerminalUseExternal() {
        return terminalUseExternal;
    }

    public void setTerminalUseExternal(boolean terminalUseExternal) {
        this.terminalUseExternal = terminalUseExternal;
    }

    public boolean isTerminalMacOptionIsMeta() {
        return terminalMacOptionIsMeta;
    }

    public void setTerminalMacOptionIsMeta(boolean terminalMacOptionIsMeta) {
        this.terminalMacOptionIsMeta = terminalMacOptionIsMeta;
    }

    public boolean isTerminalConfirmMultilinePaste() {
        return terminalConfirmMultilinePaste;
    }

    public void setTerminalConfirmMultilinePaste(boolean terminalConfirmMultilinePaste) {
        this.terminalConfirmMultilinePaste = terminalConfirmMultilinePaste;
    }

    public boolean isTerminalCopyOnSelect() {
        return terminalCopyOnSelect;
    }

    public void setTerminalCopyOnSelect(boolean terminalCopyOnSelect) {
        this.terminalCopyOnSelect = terminalCopyOnSelect;
    }

    public boolean isTerminalClipboardWrites() {
        return terminalClipboardWrites;
    }

    public void setTerminalClipboardWrites(boolean terminalClipboardWrites) {
        this.terminalClipboardWrites = terminalClipboardWrites;
    }

    public boolean isTerminalNotifications() {
        return terminalNotifications;
    }

    public void setTerminalNotifications(boolean terminalNotifications) {
        this.terminalNotifications = terminalNotifications;
    }

    public String getTerminalTheme() {
        return terminalTheme == null ? "" : terminalTheme;
    }

    public void setTerminalTheme(String terminalTheme) {
        this.terminalTheme = terminalTheme == null ? "" : terminalTheme.strip();
    }

    public List<String> getTerminalIdeCommands() {
        return terminalIdeCommands == null ? DEFAULT_TERMINAL_IDE_COMMANDS : terminalIdeCommands;
    }

    public void setTerminalIdeCommands(List<String> terminalIdeCommands) {
        this.terminalIdeCommands =
                terminalIdeCommands == null ? new ArrayList<>() : new ArrayList<>(terminalIdeCommands);
    }

    public String getJavaDebugPluginPath() {
        return javaDebugPluginPath == null ? "" : javaDebugPluginPath;
    }

    public void setJavaDebugPluginPath(String javaDebugPluginPath) {
        this.javaDebugPluginPath = javaDebugPluginPath == null ? "" : javaDebugPluginPath;
    }

    public boolean isPythonDebugEnabled() {
        return pythonDebugEnabled;
    }

    public void setPythonDebugEnabled(boolean pythonDebugEnabled) {
        this.pythonDebugEnabled = pythonDebugEnabled;
    }

    public String getPythonDebugCommand() {
        return pythonDebugCommand == null ? "" : pythonDebugCommand;
    }

    public void setPythonDebugCommand(String pythonDebugCommand) {
        this.pythonDebugCommand = pythonDebugCommand == null ? "" : pythonDebugCommand;
    }

    public boolean isJsDebugEnabled() {
        return jsDebugEnabled;
    }

    public void setJsDebugEnabled(boolean jsDebugEnabled) {
        this.jsDebugEnabled = jsDebugEnabled;
    }

    public String getJsDebugPath() {
        return jsDebugPath == null ? "" : jsDebugPath;
    }

    public void setJsDebugPath(String jsDebugPath) {
        this.jsDebugPath = jsDebugPath == null ? "" : jsDebugPath;
    }

    public boolean isGoDebugEnabled() {
        return goDebugEnabled;
    }

    public void setGoDebugEnabled(boolean goDebugEnabled) {
        this.goDebugEnabled = goDebugEnabled;
    }

    public String getGoDebugPath() {
        return goDebugPath == null ? "" : goDebugPath;
    }

    public void setGoDebugPath(String goDebugPath) {
        this.goDebugPath = goDebugPath == null ? "" : goDebugPath;
    }

    public boolean isRustDebugEnabled() {
        return rustDebugEnabled;
    }

    public void setRustDebugEnabled(boolean rustDebugEnabled) {
        this.rustDebugEnabled = rustDebugEnabled;
    }

    public String getRustDebugPath() {
        return rustDebugPath == null ? "" : rustDebugPath;
    }

    public void setRustDebugPath(String rustDebugPath) {
        this.rustDebugPath = rustDebugPath == null ? "" : rustDebugPath;
    }

    public boolean isCppDebugEnabled() {
        return cppDebugEnabled;
    }

    public void setCppDebugEnabled(boolean cppDebugEnabled) {
        this.cppDebugEnabled = cppDebugEnabled;
    }

    public String getCppDebugger() {
        return "gdb".equals(cppDebugger) ? "gdb" : "codelldb";
    }

    public void setCppDebugger(String cppDebugger) {
        this.cppDebugger = "gdb".equals(cppDebugger) ? "gdb" : "codelldb";
    }

    public String getGdbPath() {
        return gdbPath == null ? "" : gdbPath;
    }

    public void setGdbPath(String gdbPath) {
        this.gdbPath = gdbPath == null ? "" : gdbPath;
    }

    public boolean isCsharpDebugEnabled() {
        return csharpDebugEnabled;
    }

    public void setCsharpDebugEnabled(boolean csharpDebugEnabled) {
        this.csharpDebugEnabled = csharpDebugEnabled;
    }

    public String getCsharpDebugPath() {
        return csharpDebugPath == null ? "" : csharpDebugPath;
    }

    public void setCsharpDebugPath(String csharpDebugPath) {
        this.csharpDebugPath = csharpDebugPath == null ? "" : csharpDebugPath;
    }

    public boolean isRubyDebugEnabled() {
        return rubyDebugEnabled;
    }

    public void setRubyDebugEnabled(boolean rubyDebugEnabled) {
        this.rubyDebugEnabled = rubyDebugEnabled;
    }

    public String getRubyDebugPath() {
        return rubyDebugPath == null ? "" : rubyDebugPath;
    }

    public void setRubyDebugPath(String rubyDebugPath) {
        this.rubyDebugPath = rubyDebugPath == null ? "" : rubyDebugPath;
    }

    public boolean isLuaDebugEnabled() {
        return luaDebugEnabled;
    }

    public void setLuaDebugEnabled(boolean luaDebugEnabled) {
        this.luaDebugEnabled = luaDebugEnabled;
    }

    public String getLuaDebugPath() {
        return luaDebugPath == null ? "" : luaDebugPath;
    }

    public void setLuaDebugPath(String luaDebugPath) {
        this.luaDebugPath = luaDebugPath == null ? "" : luaDebugPath;
    }

    public boolean isFirefoxDebugEnabled() {
        return firefoxDebugEnabled;
    }

    public void setFirefoxDebugEnabled(boolean firefoxDebugEnabled) {
        this.firefoxDebugEnabled = firefoxDebugEnabled;
    }

    public String getFirefoxDebugPath() {
        return firefoxDebugPath == null ? "" : firefoxDebugPath;
    }

    public void setFirefoxDebugPath(String firefoxDebugPath) {
        this.firefoxDebugPath = firefoxDebugPath == null ? "" : firefoxDebugPath;
    }

    public boolean isElixirDebugEnabled() {
        return elixirDebugEnabled;
    }

    public void setElixirDebugEnabled(boolean elixirDebugEnabled) {
        this.elixirDebugEnabled = elixirDebugEnabled;
    }

    public String getElixirDebugPath() {
        return elixirDebugPath == null ? "" : elixirDebugPath;
    }

    public void setElixirDebugPath(String elixirDebugPath) {
        this.elixirDebugPath = elixirDebugPath == null ? "" : elixirDebugPath;
    }

    public boolean isPowershellDebugEnabled() {
        return powershellDebugEnabled;
    }

    public void setPowershellDebugEnabled(boolean powershellDebugEnabled) {
        this.powershellDebugEnabled = powershellDebugEnabled;
    }

    public String getPowershellDebugPath() {
        return powershellDebugPath == null ? "" : powershellDebugPath;
    }

    public void setPowershellDebugPath(String powershellDebugPath) {
        this.powershellDebugPath = powershellDebugPath == null ? "" : powershellDebugPath;
    }

    public boolean isDartDebugEnabled() {
        return dartDebugEnabled;
    }

    public void setDartDebugEnabled(boolean dartDebugEnabled) {
        this.dartDebugEnabled = dartDebugEnabled;
    }

    public String getDartDebugPath() {
        return dartDebugPath == null ? "" : dartDebugPath;
    }

    public void setDartDebugPath(String dartDebugPath) {
        this.dartDebugPath = dartDebugPath == null ? "" : dartDebugPath;
    }

    public String getFlutterDebugPath() {
        return flutterDebugPath == null ? "" : flutterDebugPath;
    }

    public void setFlutterDebugPath(String flutterDebugPath) {
        this.flutterDebugPath = flutterDebugPath == null ? "" : flutterDebugPath;
    }

    public String getFlutterDevice() {
        return flutterDevice == null ? "" : flutterDevice;
    }

    public void setFlutterDevice(String flutterDevice) {
        this.flutterDevice = flutterDevice == null ? "" : flutterDevice.strip();
    }

    public boolean isBashDebugEnabled() {
        return bashDebugEnabled;
    }

    public void setBashDebugEnabled(boolean bashDebugEnabled) {
        this.bashDebugEnabled = bashDebugEnabled;
    }

    public String getBashDebugPath() {
        return bashDebugPath == null ? "" : bashDebugPath;
    }

    public void setBashDebugPath(String bashDebugPath) {
        this.bashDebugPath = bashDebugPath == null ? "" : bashDebugPath;
    }

    public boolean isPhpDebugEnabled() {
        return phpDebugEnabled;
    }

    public void setPhpDebugEnabled(boolean phpDebugEnabled) {
        this.phpDebugEnabled = phpDebugEnabled;
    }

    public String getPhpDebugPath() {
        return phpDebugPath == null ? "" : phpDebugPath;
    }

    public void setPhpDebugPath(String phpDebugPath) {
        this.phpDebugPath = phpDebugPath == null ? "" : phpDebugPath;
    }

    public String getJavaLspCommand() {
        return javaLspCommand == null ? "" : javaLspCommand;
    }

    public void setJavaLspCommand(String javaLspCommand) {
        this.javaLspCommand = javaLspCommand == null ? "" : javaLspCommand;
    }

    public String getTypescriptLspCommand() {
        return typescriptLspCommand == null ? "" : typescriptLspCommand;
    }

    public void setTypescriptLspCommand(String typescriptLspCommand) {
        this.typescriptLspCommand = typescriptLspCommand == null ? "" : typescriptLspCommand;
    }

    public boolean isJavaLspEnabled() {
        return javaLspEnabled;
    }

    public void setJavaLspEnabled(boolean javaLspEnabled) {
        this.javaLspEnabled = javaLspEnabled;
    }

    public boolean isTypescriptLspEnabled() {
        return typescriptLspEnabled;
    }

    public void setTypescriptLspEnabled(boolean typescriptLspEnabled) {
        this.typescriptLspEnabled = typescriptLspEnabled;
    }

    public String getPythonLspCommand() {
        return pythonLspCommand == null ? "" : pythonLspCommand;
    }

    public void setPythonLspCommand(String pythonLspCommand) {
        this.pythonLspCommand = pythonLspCommand == null ? "" : pythonLspCommand;
    }

    public boolean isPythonLspEnabled() {
        return pythonLspEnabled;
    }

    public void setPythonLspEnabled(boolean pythonLspEnabled) {
        this.pythonLspEnabled = pythonLspEnabled;
    }

    public String getXmlLspCommand() {
        return xmlLspCommand == null ? "" : xmlLspCommand;
    }

    public void setXmlLspCommand(String xmlLspCommand) {
        this.xmlLspCommand = xmlLspCommand == null ? "" : xmlLspCommand;
    }

    public boolean isXmlLspEnabled() {
        return xmlLspEnabled;
    }

    public void setXmlLspEnabled(boolean xmlLspEnabled) {
        this.xmlLspEnabled = xmlLspEnabled;
    }

    public String getJsonLspCommand() {
        return jsonLspCommand == null ? "" : jsonLspCommand;
    }

    public void setJsonLspCommand(String jsonLspCommand) {
        this.jsonLspCommand = jsonLspCommand == null ? "" : jsonLspCommand;
    }

    public boolean isJsonLspEnabled() {
        return jsonLspEnabled;
    }

    public void setJsonLspEnabled(boolean jsonLspEnabled) {
        this.jsonLspEnabled = jsonLspEnabled;
    }

    public String getBashLspCommand() {
        return bashLspCommand == null ? "" : bashLspCommand;
    }

    public void setBashLspCommand(String bashLspCommand) {
        this.bashLspCommand = bashLspCommand == null ? "" : bashLspCommand;
    }

    public boolean isBashLspEnabled() {
        return bashLspEnabled;
    }

    public void setBashLspEnabled(boolean bashLspEnabled) {
        this.bashLspEnabled = bashLspEnabled;
    }

    /** bash-language-server's own default for its background-analysis file cap. */
    public static final int BASH_BACKGROUND_ANALYSIS_DEFAULT = 500;

    /** The largest background-analysis cap accepted. */
    public static final int BASH_BACKGROUND_ANALYSIS_MAX = 100_000;

    /** The shfmt dialects bash-language-server accepts. */
    public static final List<String> BASH_SHFMT_DIALECTS = List.of("auto", "bash", "posix", "mksh", "bats");

    public String getBashShellcheckPath() {
        return bashShellcheckPath == null ? "" : bashShellcheckPath;
    }

    public void setBashShellcheckPath(String path) {
        this.bashShellcheckPath = path == null ? "" : path.strip();
    }

    public String getBashShellcheckArguments() {
        return bashShellcheckArguments == null ? "" : bashShellcheckArguments;
    }

    public void setBashShellcheckArguments(String arguments) {
        this.bashShellcheckArguments = arguments == null ? "" : arguments.strip();
    }

    public String getBashShfmtPath() {
        return bashShfmtPath == null ? "" : bashShfmtPath;
    }

    public void setBashShfmtPath(String path) {
        this.bashShfmtPath = path == null ? "" : path.strip();
    }

    public String getBashShfmtDialect() {
        return bashShfmtDialect != null && BASH_SHFMT_DIALECTS.contains(bashShfmtDialect) ? bashShfmtDialect : "auto";
    }

    public void setBashShfmtDialect(String dialect) {
        this.bashShfmtDialect = dialect != null && BASH_SHFMT_DIALECTS.contains(dialect) ? dialect : "auto";
    }

    public boolean isBashShfmtSimplify() {
        return bashShfmtSimplify;
    }

    public void setBashShfmtSimplify(boolean on) {
        this.bashShfmtSimplify = on;
    }

    public boolean isBashShfmtBinaryNextLine() {
        return bashShfmtBinaryNextLine;
    }

    public void setBashShfmtBinaryNextLine(boolean on) {
        this.bashShfmtBinaryNextLine = on;
    }

    public boolean isBashShfmtCaseIndent() {
        return bashShfmtCaseIndent;
    }

    public void setBashShfmtCaseIndent(boolean on) {
        this.bashShfmtCaseIndent = on;
    }

    public boolean isBashShfmtFuncNextLine() {
        return bashShfmtFuncNextLine;
    }

    public void setBashShfmtFuncNextLine(boolean on) {
        this.bashShfmtFuncNextLine = on;
    }

    public boolean isBashShfmtSpaceRedirects() {
        return bashShfmtSpaceRedirects;
    }

    public void setBashShfmtSpaceRedirects(boolean on) {
        this.bashShfmtSpaceRedirects = on;
    }

    public boolean isBashShfmtKeepPadding() {
        return bashShfmtKeepPadding;
    }

    public void setBashShfmtKeepPadding(boolean on) {
        this.bashShfmtKeepPadding = on;
    }

    public boolean isBashShfmtIgnoreEditorconfig() {
        return bashShfmtIgnoreEditorconfig;
    }

    public void setBashShfmtIgnoreEditorconfig(boolean on) {
        this.bashShfmtIgnoreEditorconfig = on;
    }

    public int getBashBackgroundAnalysisMaxFiles() {
        return Math.clamp(bashBackgroundAnalysisMaxFiles, 0, BASH_BACKGROUND_ANALYSIS_MAX);
    }

    public void setBashBackgroundAnalysisMaxFiles(int max) {
        this.bashBackgroundAnalysisMaxFiles = Math.clamp(max, 0, BASH_BACKGROUND_ANALYSIS_MAX);
    }

    public boolean isBashIncludeAllWorkspaceSymbols() {
        return bashIncludeAllWorkspaceSymbols;
    }

    public void setBashIncludeAllWorkspaceSymbols(boolean on) {
        this.bashIncludeAllWorkspaceSymbols = on;
    }

    public String getBashExplainshellEndpoint() {
        return bashExplainshellEndpoint == null ? "" : bashExplainshellEndpoint;
    }

    public void setBashExplainshellEndpoint(String endpoint) {
        this.bashExplainshellEndpoint = endpoint == null ? "" : endpoint.strip();
    }

    public boolean isBashShellcheckEnabled() {
        return bashShellcheckEnabled;
    }

    public void setBashShellcheckEnabled(boolean on) {
        this.bashShellcheckEnabled = on;
    }

    public boolean isBashShfmtEnabled() {
        return bashShfmtEnabled;
    }

    public void setBashShfmtEnabled(boolean on) {
        this.bashShfmtEnabled = on;
    }

    public boolean isBashSourceErrorDiagnostics() {
        return bashSourceErrorDiagnostics;
    }

    public void setBashSourceErrorDiagnostics(boolean on) {
        this.bashSourceErrorDiagnostics = on;
    }

    public String getYamlLspCommand() {
        return yamlLspCommand == null ? "" : yamlLspCommand;
    }

    public void setYamlLspCommand(String yamlLspCommand) {
        this.yamlLspCommand = yamlLspCommand == null ? "" : yamlLspCommand;
    }

    public boolean isYamlLspEnabled() {
        return yamlLspEnabled;
    }

    public void setYamlLspEnabled(boolean yamlLspEnabled) {
        this.yamlLspEnabled = yamlLspEnabled;
    }

    public String getGoLspCommand() {
        return goLspCommand == null ? "" : goLspCommand;
    }

    public void setGoLspCommand(String goLspCommand) {
        this.goLspCommand = goLspCommand == null ? "" : goLspCommand;
    }

    public boolean isGoLspEnabled() {
        return goLspEnabled;
    }

    public void setGoLspEnabled(boolean goLspEnabled) {
        this.goLspEnabled = goLspEnabled;
    }

    public String getRustLspCommand() {
        return rustLspCommand == null ? "" : rustLspCommand;
    }

    public void setRustLspCommand(String rustLspCommand) {
        this.rustLspCommand = rustLspCommand == null ? "" : rustLspCommand;
    }

    public boolean isRustLspEnabled() {
        return rustLspEnabled;
    }

    public void setRustLspEnabled(boolean rustLspEnabled) {
        this.rustLspEnabled = rustLspEnabled;
    }

    public String getPhpLspCommand() {
        return phpLspCommand == null ? "" : phpLspCommand;
    }

    public void setPhpLspCommand(String phpLspCommand) {
        this.phpLspCommand = phpLspCommand == null ? "" : phpLspCommand;
    }

    public boolean isPhpLspEnabled() {
        return phpLspEnabled;
    }

    public void setPhpLspEnabled(boolean phpLspEnabled) {
        this.phpLspEnabled = phpLspEnabled;
    }

    public String getRubyLspCommand() {
        return rubyLspCommand == null ? "" : rubyLspCommand;
    }

    public void setRubyLspCommand(String rubyLspCommand) {
        this.rubyLspCommand = rubyLspCommand == null ? "" : rubyLspCommand;
    }

    public boolean isRubyLspEnabled() {
        return rubyLspEnabled;
    }

    public void setRubyLspEnabled(boolean rubyLspEnabled) {
        this.rubyLspEnabled = rubyLspEnabled;
    }

    public String getClangdLspCommand() {
        return clangdLspCommand == null ? "" : clangdLspCommand;
    }

    public void setClangdLspCommand(String clangdLspCommand) {
        this.clangdLspCommand = clangdLspCommand == null ? "" : clangdLspCommand;
    }

    public boolean isClangdLspEnabled() {
        return clangdLspEnabled;
    }

    public void setClangdLspEnabled(boolean clangdLspEnabled) {
        this.clangdLspEnabled = clangdLspEnabled;
    }

    public String getHtmlLspCommand() {
        return htmlLspCommand == null ? "" : htmlLspCommand;
    }

    public void setHtmlLspCommand(String htmlLspCommand) {
        this.htmlLspCommand = htmlLspCommand == null ? "" : htmlLspCommand;
    }

    public boolean isHtmlLspEnabled() {
        return htmlLspEnabled;
    }

    public void setHtmlLspEnabled(boolean htmlLspEnabled) {
        this.htmlLspEnabled = htmlLspEnabled;
    }

    public String getCssLspCommand() {
        return cssLspCommand == null ? "" : cssLspCommand;
    }

    public void setCssLspCommand(String cssLspCommand) {
        this.cssLspCommand = cssLspCommand == null ? "" : cssLspCommand;
    }

    public boolean isCssLspEnabled() {
        return cssLspEnabled;
    }

    public void setCssLspEnabled(boolean cssLspEnabled) {
        this.cssLspEnabled = cssLspEnabled;
    }

    public String getKotlinLspCommand() {
        return kotlinLspCommand == null ? "" : kotlinLspCommand;
    }

    public void setKotlinLspCommand(String kotlinLspCommand) {
        this.kotlinLspCommand = kotlinLspCommand == null ? "" : kotlinLspCommand;
    }

    public boolean isKotlinLspEnabled() {
        return kotlinLspEnabled;
    }

    public void setKotlinLspEnabled(boolean kotlinLspEnabled) {
        this.kotlinLspEnabled = kotlinLspEnabled;
    }

    public String getGroovyLspCommand() {
        return groovyLspCommand == null ? "" : groovyLspCommand;
    }

    public void setGroovyLspCommand(String groovyLspCommand) {
        this.groovyLspCommand = groovyLspCommand == null ? "" : groovyLspCommand;
    }

    public boolean isGroovyLspEnabled() {
        return groovyLspEnabled;
    }

    public void setGroovyLspEnabled(boolean groovyLspEnabled) {
        this.groovyLspEnabled = groovyLspEnabled;
    }

    /** The Spring Boot language server's command ({@code java … -jar <jar>}); blank = not installed. */
    public String getSpringBootLspCommand() {
        return springBootLspCommand == null ? "" : springBootLspCommand;
    }

    public void setSpringBootLspCommand(String springBootLspCommand) {
        this.springBootLspCommand = springBootLspCommand == null ? "" : springBootLspCommand;
    }

    public boolean isSpringBootLspEnabled() {
        return springBootLspEnabled;
    }

    public void setSpringBootLspEnabled(boolean springBootLspEnabled) {
        this.springBootLspEnabled = springBootLspEnabled;
    }

    /** The Initializr in force: the configured one, or {@link #DEFAULT_SPRING_INITIALIZR} when blank. */
    @JsonIgnore
    public String getSpringInitializrUrl() {
        return springInitializrUrl == null || springInitializrUrl.isBlank()
                ? DEFAULT_SPRING_INITIALIZR
                : springInitializrUrl.strip();
    }

    /** The persisted form: the URL as configured, blank meaning "use start.spring.io". */
    @JsonProperty("springInitializrUrl")
    public String getSpringInitializrUrlRaw() {
        return springInitializrUrl == null ? "" : springInitializrUrl;
    }

    /**
     * Sets the Initializr. The built-in one is stored as blank ("follow the default"), as for
     * {@link #setPluginRegistryUrl}. Anything {@link #isAcceptableInitializrUrl} refuses is not taken: the
     * Initializr in use stays, since the project it sends is opened and its build wrapper run.
     */
    @JsonProperty("springInitializrUrl")
    public void setSpringInitializrUrl(String springInitializrUrl) {
        if (!isAcceptableInitializrUrl(springInitializrUrl)) {
            return;
        }
        String u = springInitializrUrl == null ? "" : springInitializrUrl.strip();
        while (u.endsWith("/")) {
            u = u.substring(0, u.length() - 1);
        }
        this.springInitializrUrl = DEFAULT_SPRING_INITIALIZR.equals(u) ? "" : u;
    }

    /**
     * Whether {@link #setSpringInitializrUrl} takes {@code url}: blank (the default), an {@code https://} address
     * with a host, or {@code http://} to this computer (an Initializr run locally), with no query or fragment.
     */
    public static boolean isAcceptableInitializrUrl(@Nullable String url) {
        if (url == null || url.isBlank()) {
            return true;
        }
        try {
            URI uri = URI.create(url.strip());
            String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(Locale.ROOT);
            String host = uri.getHost();
            if (host == null || host.isBlank() || uri.getRawQuery() != null || uri.getRawFragment() != null) {
                return false;
            }
            return scheme.equals("https")
                    || (scheme.equals("http")
                            && (host.equalsIgnoreCase("localhost")
                                    || host.equals("127.0.0.1")
                                    || host.equals("[::1]")));
        } catch (IllegalArgumentException notAUri) {
            return false;
        }
    }

    public String getScalaLspCommand() {
        return scalaLspCommand == null ? "" : scalaLspCommand;
    }

    public void setScalaLspCommand(String scalaLspCommand) {
        this.scalaLspCommand = scalaLspCommand == null ? "" : scalaLspCommand;
    }

    public boolean isScalaLspEnabled() {
        return scalaLspEnabled;
    }

    public void setScalaLspEnabled(boolean scalaLspEnabled) {
        this.scalaLspEnabled = scalaLspEnabled;
    }

    public String getClojureLspCommand() {
        return clojureLspCommand == null ? "" : clojureLspCommand;
    }

    public void setClojureLspCommand(String clojureLspCommand) {
        this.clojureLspCommand = clojureLspCommand == null ? "" : clojureLspCommand;
    }

    public boolean isClojureLspEnabled() {
        return clojureLspEnabled;
    }

    public void setClojureLspEnabled(boolean clojureLspEnabled) {
        this.clojureLspEnabled = clojureLspEnabled;
    }

    public String getDartLspCommand() {
        return dartLspCommand == null ? "" : dartLspCommand;
    }

    public void setDartLspCommand(String dartLspCommand) {
        this.dartLspCommand = dartLspCommand == null ? "" : dartLspCommand;
    }

    public boolean isDartLspEnabled() {
        return dartLspEnabled;
    }

    public void setDartLspEnabled(boolean dartLspEnabled) {
        this.dartLspEnabled = dartLspEnabled;
    }

    public String getElixirLspCommand() {
        return elixirLspCommand == null ? "" : elixirLspCommand;
    }

    public void setElixirLspCommand(String elixirLspCommand) {
        this.elixirLspCommand = elixirLspCommand == null ? "" : elixirLspCommand;
    }

    public boolean isElixirLspEnabled() {
        return elixirLspEnabled;
    }

    public void setElixirLspEnabled(boolean elixirLspEnabled) {
        this.elixirLspEnabled = elixirLspEnabled;
    }

    public String getPowershellLspCommand() {
        return powershellLspCommand == null ? "" : powershellLspCommand;
    }

    public void setPowershellLspCommand(String powershellLspCommand) {
        this.powershellLspCommand = powershellLspCommand == null ? "" : powershellLspCommand;
    }

    public boolean isPowershellLspEnabled() {
        return powershellLspEnabled;
    }

    public void setPowershellLspEnabled(boolean powershellLspEnabled) {
        this.powershellLspEnabled = powershellLspEnabled;
    }

    public String getLuaLspCommand() {
        return luaLspCommand == null ? "" : luaLspCommand;
    }

    public void setLuaLspCommand(String luaLspCommand) {
        this.luaLspCommand = luaLspCommand == null ? "" : luaLspCommand;
    }

    public boolean isLuaLspEnabled() {
        return luaLspEnabled;
    }

    public void setLuaLspEnabled(boolean luaLspEnabled) {
        this.luaLspEnabled = luaLspEnabled;
    }

    public String getDockerfileLspCommand() {
        return dockerfileLspCommand == null ? "" : dockerfileLspCommand;
    }

    public void setDockerfileLspCommand(String dockerfileLspCommand) {
        this.dockerfileLspCommand = dockerfileLspCommand == null ? "" : dockerfileLspCommand;
    }

    public boolean isDockerfileLspEnabled() {
        return dockerfileLspEnabled;
    }

    public void setDockerfileLspEnabled(boolean dockerfileLspEnabled) {
        this.dockerfileLspEnabled = dockerfileLspEnabled;
    }

    public String getSqlLspCommand() {
        return sqlLspCommand == null ? "" : sqlLspCommand;
    }

    public void setSqlLspCommand(String sqlLspCommand) {
        this.sqlLspCommand = sqlLspCommand == null ? "" : sqlLspCommand;
    }

    public boolean isSqlLspEnabled() {
        return sqlLspEnabled;
    }

    public void setSqlLspEnabled(boolean sqlLspEnabled) {
        this.sqlLspEnabled = sqlLspEnabled;
    }

    public String getTerraformLspCommand() {
        return terraformLspCommand == null ? "" : terraformLspCommand;
    }

    public void setTerraformLspCommand(String terraformLspCommand) {
        this.terraformLspCommand = terraformLspCommand == null ? "" : terraformLspCommand;
    }

    public boolean isTerraformLspEnabled() {
        return terraformLspEnabled;
    }

    public void setTerraformLspEnabled(boolean terraformLspEnabled) {
        this.terraformLspEnabled = terraformLspEnabled;
    }

    public String getTomlLspCommand() {
        return tomlLspCommand == null ? "" : tomlLspCommand;
    }

    public void setTomlLspCommand(String tomlLspCommand) {
        this.tomlLspCommand = tomlLspCommand == null ? "" : tomlLspCommand;
    }

    public boolean isTomlLspEnabled() {
        return tomlLspEnabled;
    }

    public void setTomlLspEnabled(boolean tomlLspEnabled) {
        this.tomlLspEnabled = tomlLspEnabled;
    }

    public String getCsharpLspCommand() {
        return csharpLspCommand == null ? "" : csharpLspCommand;
    }

    public void setCsharpLspCommand(String csharpLspCommand) {
        this.csharpLspCommand = csharpLspCommand == null ? "" : csharpLspCommand;
    }

    public boolean isCsharpLspEnabled() {
        return csharpLspEnabled;
    }

    public void setCsharpLspEnabled(boolean csharpLspEnabled) {
        this.csharpLspEnabled = csharpLspEnabled;
    }

    public String getTypstLspCommand() {
        return typstLspCommand == null ? "" : typstLspCommand;
    }

    public void setTypstLspCommand(String typstLspCommand) {
        this.typstLspCommand = typstLspCommand == null ? "" : typstLspCommand;
    }

    public boolean isTypstLspEnabled() {
        return typstLspEnabled;
    }

    public void setTypstLspEnabled(boolean typstLspEnabled) {
        this.typstLspEnabled = typstLspEnabled;
    }

    public String getAstroLspCommand() {
        return astroLspCommand == null ? "" : astroLspCommand;
    }

    public void setAstroLspCommand(String astroLspCommand) {
        this.astroLspCommand = astroLspCommand == null ? "" : astroLspCommand;
    }

    public boolean isAstroLspEnabled() {
        return astroLspEnabled;
    }

    public void setAstroLspEnabled(boolean astroLspEnabled) {
        this.astroLspEnabled = astroLspEnabled;
    }

    public String getMavenPomLspCommand() {
        return mavenPomLspCommand == null ? "" : mavenPomLspCommand;
    }

    public void setMavenPomLspCommand(String mavenPomLspCommand) {
        this.mavenPomLspCommand = mavenPomLspCommand == null ? "" : mavenPomLspCommand;
    }

    public boolean isMavenPomLspEnabled() {
        return mavenPomLspEnabled;
    }

    public void setMavenPomLspEnabled(boolean mavenPomLspEnabled) {
        this.mavenPomLspEnabled = mavenPomLspEnabled;
    }

    public boolean isMavenPomCentralIndex() {
        return mavenPomCentralIndex;
    }

    public void setMavenPomCentralIndex(boolean mavenPomCentralIndex) {
        this.mavenPomCentralIndex = mavenPomCentralIndex;
    }

    public boolean isJavaDownloadSources() {
        return javaDownloadSources;
    }

    public void setJavaDownloadSources(boolean javaDownloadSources) {
        this.javaDownloadSources = javaDownloadSources;
    }

    public boolean isJavaSourcesOffered() {
        return javaSourcesOffered;
    }

    public void setJavaSourcesOffered(boolean javaSourcesOffered) {
        this.javaSourcesOffered = javaSourcesOffered;
    }

    public static final List<String> XML_SCHEMA_DOWNLOADS = List.of("never", "trusted", "always");
    public static final List<String> XML_NO_GRAMMAR = List.of("ignore", "hint", "warning");
    public static final List<String> XML_SPLIT_ATTRIBUTES = List.of("preserve", "splitNewLine", "alignWithFirstAttr");
    public static final List<String> XML_EMPTY_ELEMENTS = List.of("ignore", "collapse", "expand");
    /** vscode-xml's {@code xml.format.preserveSpace}: XSLT text output and DocBook/HTML verbatim elements. */
    public static final List<String> XML_PRESERVE_SPACE_DEFAULT = List.of(
            "xsl:text",
            "xsl:comment",
            "xsl:processing-instruction",
            "literallayout",
            "programlisting",
            "screen",
            "synopsis",
            "pre",
            "xd:pre");

    /** VS Code's {@code html.format.wrapAttributes} values, its default first. */
    public static final List<String> HTML_WRAP_ATTRIBUTES = List.of(
            "auto",
            "force",
            "force-aligned",
            "force-expand-multiline",
            "aligned-multiple",
            "preserve",
            "preserve-aligned");
    /** VS Code's {@code html.completion.attributeDefaultValue} values, its default first. */
    public static final List<String> HTML_ATTRIBUTE_QUOTES = List.of("doublequotes", "singlequotes", "empty");

    public static final int HTML_WRAP_LINE_LENGTH_DEFAULT = 120;
    public static final int HTML_WRAP_LINE_LENGTH_MAX = 10_000;
    /** VS Code's {@code html.format.contentUnformatted}. */
    public static final String HTML_CONTENT_UNFORMATTED_DEFAULT = "pre,code,textarea";

    /** A list of element names as the HTML server reads it: comma-separated, no blanks, no repeats. */
    public static String normalizeTagList(@Nullable String names) {
        LinkedHashSet<String> kept = new LinkedHashSet<>();
        if (names != null) {
            for (String n : names.split("[,;\\s]+")) {
                if (!n.isBlank()) {
                    kept.add(n.strip());
                }
            }
        }
        return String.join(",", kept);
    }

    public static final int XML_SYMBOL_LIMIT_DEFAULT = 5_000;
    public static final int XML_SYMBOL_LIMIT_MAX = 1_000_000;

    private static String oneOf(@Nullable String value, List<String> allowed) {
        return value != null && allowed.contains(value) ? value : allowed.get(0);
    }

    public String getXmlSchemaDownloads() {
        return xmlSchemaDownloads != null && XML_SCHEMA_DOWNLOADS.contains(xmlSchemaDownloads)
                ? xmlSchemaDownloads
                : "trusted";
    }

    public void setXmlSchemaDownloads(@Nullable String mode) {
        this.xmlSchemaDownloads = mode != null && XML_SCHEMA_DOWNLOADS.contains(mode) ? mode : "trusted";
    }

    public String getXmlNoGrammar() {
        return oneOf(xmlNoGrammar, XML_NO_GRAMMAR);
    }

    public void setXmlNoGrammar(@Nullable String severity) {
        this.xmlNoGrammar = oneOf(severity, XML_NO_GRAMMAR);
    }

    public List<String> getXmlCatalogs() {
        return xmlCatalogs == null ? List.of() : xmlCatalogs;
    }

    public void setXmlCatalogs(java.util.@Nullable List<String> catalogs) {
        this.xmlCatalogs = new ArrayList<>();
        if (catalogs != null) {
            catalogs.stream()
                    .filter(c -> c != null && !c.isBlank())
                    .map(String::strip)
                    .forEach(xmlCatalogs::add);
        }
    }

    public Map<String, String> getXmlFileAssociations() {
        return xmlFileAssociations == null ? Map.of() : xmlFileAssociations;
    }

    public void setXmlFileAssociations(java.util.@Nullable Map<String, String> associations) {
        this.xmlFileAssociations = new LinkedHashMap<>();
        if (associations != null) {
            associations.forEach((pattern, schema) -> {
                if (pattern != null && !pattern.isBlank() && schema != null && !schema.isBlank()) {
                    xmlFileAssociations.put(pattern.strip(), schema.strip());
                }
            });
        }
    }

    public boolean isXmlFormatWrap() {
        return xmlFormatWrap;
    }

    public void setXmlFormatWrap(boolean wrap) {
        this.xmlFormatWrap = wrap;
    }

    public List<String> getXmlFormatPreserveSpace() {
        return xmlFormatPreserveSpace == null ? XML_PRESERVE_SPACE_DEFAULT : xmlFormatPreserveSpace;
    }

    /** Element names; blanks are dropped and duplicates kept once. */
    public void setXmlFormatPreserveSpace(java.util.@Nullable List<String> names) {
        LinkedHashSet<String> kept = new LinkedHashSet<>();
        if (names != null) {
            names.stream()
                    .filter(n -> n != null && !n.isBlank())
                    .map(String::strip)
                    .forEach(kept::add);
        }
        this.xmlFormatPreserveSpace = new ArrayList<>(kept);
    }

    public String getXmlFormatSplitAttributes() {
        return oneOf(xmlFormatSplitAttributes, XML_SPLIT_ATTRIBUTES);
    }

    public void setXmlFormatSplitAttributes(@Nullable String mode) {
        this.xmlFormatSplitAttributes = oneOf(mode, XML_SPLIT_ATTRIBUTES);
    }

    public String getXmlFormatEmptyElements() {
        return oneOf(xmlFormatEmptyElements, XML_EMPTY_ELEMENTS);
    }

    public void setXmlFormatEmptyElements(@Nullable String mode) {
        this.xmlFormatEmptyElements = oneOf(mode, XML_EMPTY_ELEMENTS);
    }

    public boolean isXmlFormatSpaceBeforeEmptyCloseTag() {
        return xmlFormatSpaceBeforeEmptyCloseTag;
    }

    public void setXmlFormatSpaceBeforeEmptyCloseTag(boolean space) {
        this.xmlFormatSpaceBeforeEmptyCloseTag = space;
    }

    public int getHtmlFormatWrapLineLength() {
        return Math.clamp(htmlFormatWrapLineLength, 0, HTML_WRAP_LINE_LENGTH_MAX);
    }

    public void setHtmlFormatWrapLineLength(int column) {
        this.htmlFormatWrapLineLength = Math.clamp(column, 0, HTML_WRAP_LINE_LENGTH_MAX);
    }

    public String getHtmlFormatWrapAttributes() {
        return oneOf(htmlFormatWrapAttributes, HTML_WRAP_ATTRIBUTES);
    }

    public void setHtmlFormatWrapAttributes(@Nullable String mode) {
        this.htmlFormatWrapAttributes = oneOf(mode, HTML_WRAP_ATTRIBUTES);
    }

    public String getHtmlFormatContentUnformatted() {
        return htmlFormatContentUnformatted == null
                ? HTML_CONTENT_UNFORMATTED_DEFAULT
                : normalizeTagList(htmlFormatContentUnformatted);
    }

    /** Element names, separated by commas, semicolons or spaces; empty = none (the server still keeps scripts). */
    public void setHtmlFormatContentUnformatted(@Nullable String names) {
        this.htmlFormatContentUnformatted = normalizeTagList(names);
    }

    public String getHtmlAttributeQuotes() {
        return oneOf(htmlAttributeQuotes, HTML_ATTRIBUTE_QUOTES);
    }

    public void setHtmlAttributeQuotes(@Nullable String quotes) {
        this.htmlAttributeQuotes = oneOf(quotes, HTML_ATTRIBUTE_QUOTES);
    }

    public boolean isHtmlValidateScripts() {
        return htmlValidateScripts;
    }

    public void setHtmlValidateScripts(boolean validate) {
        this.htmlValidateScripts = validate;
    }

    public boolean isHtmlValidateStyles() {
        return htmlValidateStyles;
    }

    public void setHtmlValidateStyles(boolean validate) {
        this.htmlValidateStyles = validate;
    }

    /** At least 1; a stored 0 or less (hand-edited) reads as the default. */
    public int getXmlSymbolLimit() {
        return xmlSymbolLimit < 1 ? XML_SYMBOL_LIMIT_DEFAULT : Math.min(xmlSymbolLimit, XML_SYMBOL_LIMIT_MAX);
    }

    public void setXmlSymbolLimit(int limit) {
        this.xmlSymbolLimit = limit < 1 ? XML_SYMBOL_LIMIT_DEFAULT : Math.min(limit, XML_SYMBOL_LIMIT_MAX);
    }

    public boolean isPdfLineNumbers() {
        return pdfLineNumbers;
    }

    public void setPdfLineNumbers(boolean pdfLineNumbers) {
        this.pdfLineNumbers = pdfLineNumbers;
    }

    public boolean isPdfSyntaxHighlighting() {
        return pdfSyntaxHighlighting;
    }

    public void setPdfSyntaxHighlighting(boolean pdfSyntaxHighlighting) {
        this.pdfSyntaxHighlighting = pdfSyntaxHighlighting;
    }

    public boolean isPdfPageFooter() {
        return pdfPageFooter;
    }

    public void setPdfPageFooter(boolean pdfPageFooter) {
        this.pdfPageFooter = pdfPageFooter;
    }

    /** "letter" or "a4"; unknown values normalize to "letter". */
    public String getPdfPageSize() {
        return "a4".equalsIgnoreCase(pdfPageSize) ? "a4" : "letter";
    }

    public void setPdfPageSize(String pdfPageSize) {
        this.pdfPageSize = "a4".equalsIgnoreCase(pdfPageSize) ? "a4" : "letter";
    }

    /** The orientations a text PDF can have, default first. */
    public static final List<String> PDF_ORIENTATIONS = List.of("portrait", "landscape");
    /** The margin presets of a text PDF, default first. */
    public static final List<String> PDF_MARGINS = List.of("normal", "narrow", "wide");
    /** The point sizes offered for the source-text PDF. */
    public static final List<Integer> PDF_CODE_FONT_SIZES = List.of(7, 8, 9, 10, 11, 12);

    public static final int DEFAULT_PDF_CODE_FONT_SIZE = 9;

    /**
     * "portrait" or "landscape"; unknown values normalize to "portrait". Applies to the PDFs laid out as
     * text (source text, Markdown, CSV tables). Printing takes its orientation from Page Setup, and an
     * image or tree PDF turns each page to fit its picture.
     */
    public String getPdfOrientation() {
        return oneOf(PDF_ORIENTATIONS, pdfOrientation);
    }

    public void setPdfOrientation(String pdfOrientation) {
        this.pdfOrientation = oneOf(PDF_ORIENTATIONS, pdfOrientation);
    }

    /** "normal", "narrow" or "wide"; unknown values normalize to "normal". Text PDFs only. */
    public String getPdfMargins() {
        return oneOf(PDF_MARGINS, pdfMargins);
    }

    public void setPdfMargins(String pdfMargins) {
        this.pdfMargins = oneOf(PDF_MARGINS, pdfMargins);
    }

    /** One of {@link #PDF_CODE_FONT_SIZES}; any other value normalizes to 9. Source-text PDFs only. */
    public int getPdfCodeFontSize() {
        return PDF_CODE_FONT_SIZES.contains(pdfCodeFontSize) ? pdfCodeFontSize : DEFAULT_PDF_CODE_FONT_SIZE;
    }

    public void setPdfCodeFontSize(int pdfCodeFontSize) {
        this.pdfCodeFontSize =
                PDF_CODE_FONT_SIZES.contains(pdfCodeFontSize) ? pdfCodeFontSize : DEFAULT_PDF_CODE_FONT_SIZE;
    }

    /** {@code value} in the spelling of {@code allowed} when it is one of them, else the first (the default). */
    private static String oneOf(List<String> allowed, String value) {
        String v = value == null ? "" : value.strip().toLowerCase(Locale.ROOT);
        return allowed.contains(v) ? v : allowed.get(0);
    }

    public Map<String, Map<String, List<String>>> getKeyBindings() {
        return keyBindings;
    }

    public void setKeyBindings(Map<String, Map<String, List<String>>> keyBindings) {
        this.keyBindings = keyBindings == null ? new LinkedHashMap<>() : keyBindings;
    }

    public Map<String, Map<String, List<String>>> getKeyBindingsMacOnly() {
        return keyBindingsMacOnly;
    }

    public void setKeyBindingsMacOnly(Map<String, Map<String, List<String>>> keyBindingsMacOnly) {
        this.keyBindingsMacOnly = keyBindingsMacOnly == null ? new LinkedHashMap<>() : keyBindingsMacOnly;
    }
}

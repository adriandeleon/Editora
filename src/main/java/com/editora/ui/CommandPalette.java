package com.editora.ui;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.Supplier;

import javafx.beans.property.BooleanProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.value.ObservableValue;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.geometry.Pos;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.OverrunStyle;
import javafx.scene.control.TextField;
import javafx.scene.control.Tooltip;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.text.Text;
import javafx.scene.text.TextFlow;

import com.editora.base.AppInfo;
import com.editora.command.Command;
import com.editora.command.CommandRegistry;
import com.editora.command.KeyDispatcher;
import com.editora.command.KeymapManager;
import com.editora.command.OtherIdeNames;
import com.editora.command.TextInputKeymap;
import com.editora.editor.ControlNames;
import com.editora.editor.UiZoom;
import com.editora.perf.BlockingSites;
import com.editora.search.FuzzyMatch;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * A fuzzy-filtered command palette (bound to {@code M-x}). Shown as an <em>in-scene</em> overlay in the
 * main window's scene-root {@link StackPane} — <strong>not</strong> a {@link javafx.stage.Popup}. A Popup
 * is a separate native window, and on Windows it doesn't reliably take OS keyboard focus: {@code
 * input.requestFocus()} then orphans keyboard focus between the popup's scene and the main window, so the
 * whole app stops receiving keystrokes (mouse still works) until restart. Living in the main scene keeps
 * focus on the one window, which works on every platform (the find bar does the same).
 */
public class CommandPalette {

    /**
     * Base URL for per-command documentation on the website; the command id is appended. The docs are
     * versioned per app release ({@code /docs/v-<appVersion>/commands/<command-id>}), so the running
     * version's docs are opened. Uses {@code releaseVersion()}, not the raw version: a snapshot build's
     * {@code -SNAPSHOT} suffix is never a published docs path, so it would always 404 — the release it is
     * working toward at least resolves once that version ships.
     */
    private static final String DOCS_BASE = AppInfo.docsUrl() + "/commands/";

    private final CommandRegistry registry;
    private final KeymapManager keymap;
    /** Injected: opens a URL in the system default browser (the highlighted command's docs, on C-h). */
    private Consumer<String> docsOpener = url -> {};

    private Map<String, String> commandToKey;

    /** Where the chords shown come from: the keymap's, or a window's own map ({@link #setChords}). */
    private Supplier<Map<String, String>> chords;

    /**
     * The title a window gives a command of its own, shown and matched instead of the command's: the ADE's "Next
     * Session" for "Agent: Next Chat", the title its menu bar shows (ADE UI/UX review 2026-12-11, W1). Null: none.
     */
    private @Nullable Function<String, @Nullable String> ownTitles;

    /** The commands listed while the card is open, retitled by {@link #ownTitles}; made as it opens. */
    private @Nullable List<Command> listed;
    /**
     * Builds the enabled-predicate for one pass over the command list. A command matching the predicate is
     * <em>enabled</em> (actionable); one that fails it is still listed but rendered grayed out and skipped
     * by the selection cursor (e.g. a Git command while Git is off, or a Markdown command in a Java file) —
     * so the user sees the command exists and its keybinding rather than it silently missing (#532).
     *
     * <p>A <b>supplier</b>, not a bare predicate, so the caller can snapshot expensive live state (feature
     * gates, active-buffer type, repo root) <em>once per refresh</em> instead of once per command: this runs
     * over the whole registry — several hundred commands — on every keystroke in the query field, so a
     * per-command snapshot re-derives the same answer hundreds of times per keypress. See
     * {@link #enabledSnapshot}.
     */
    private final Supplier<Predicate<Command>> enabledPolicy;

    /** The query of the current filter pass, read by the cells to highlight the matched characters. */
    private String currentQuery = "";

    /** The current pass's predicate, refreshed by {@link #filter} and read by the cells while they render. */
    private Predicate<Command> enabledSnapshot = c -> true;

    /**
     * Explains why a grayed-out command can't run ("Git is turned off — run …"), shown as the row's tooltip.
     * Returns null/blank when there is nothing useful to say, in which case no tooltip is installed.
     * Injected rather than derived here so {@link CommandPalette} stays free of the feature-gate model.
     */
    private Function<Command, @Nullable String> disabledReason = c -> null;

    // The card's nodes are made by build(), on the first show(): a window that never opens the palette holds none.
    private TextField input;
    /** The input row's chord chip: the chord bound to {@code palette.show}. */
    private Label prefixChip;
    /** The navigation legend under the list; rebuilt from the live keymap (see {@link #refreshKeyHints}). */
    private Label hint;
    /** The raw chord token that opens the highlighted command's docs, or null if the keymap leaves none free. */
    private @Nullable String docsChord;

    private ListView<Command> list;
    private final ObservableList<Command> items = FXCollections.observableArrayList();
    /** One-line description of the highlighted command, shown above the navigation hint. */
    private Label desc;

    /** Whether only the commands that have a key are listed ({@link #showKeys}). */
    private boolean keysOnly;

    /** Whether {@link #build} has run. */
    private boolean built;

    /** The palette card (header + input + list + hint); shown via the shared {@link OverlayHost}. */
    private VBox content;
    /** Shared in-scene overlay host (injected); shows the card centered with a dim backdrop. */
    private @Nullable OverlayHost overlayHost;
    /** Shown state for the toolbar button + MainController; flipped by show()/the host's onHidden hook. */
    private final BooleanProperty showing = new SimpleBooleanProperty(false);

    // --- jumping (the ADE's Ctrl+K, P10): sessions, projects and transcript text beside the commands ----------------

    /** Where the rows besides the commands come from; null: the palette lists commands only (the IDE's). */
    private PaletteJump.@Nullable Source jumpSource;

    /** The command that opens the palette to jump: its chord is the input row's chip while it does. */
    private String jumpCommand = "palette.show";

    /** Whether the card is open to jump ({@link #showJump}) rather than to run a command. */
    private boolean jumping;

    /** The sessions and projects listed while the card is open to jump; taken as it opens. */
    private List<PaletteJump.Row> jumpSessions = List.of();

    private List<PaletteJump.Row> jumpProjects = List.of();

    /**
     * One section of rows searched for off the FX thread as the query changes: its search, and its rows for the query
     * shown in the order they came. The sections are listed under the ranked rows in this order: the shown session's
     * files, the lines of its code that hold the words, the places in the transcripts (T5 of docs/ade-ide-tools.md).
     */
    private static final class Section {
        final PaletteJump.Streamer streamer;
        final List<PaletteJump.Row> rows = new ArrayList<>();

        Section(String thread) {
            streamer = new PaletteJump.Streamer(thread);
        }
    }

    /** The shown session's files whose names match the query. */
    private final Section files = new Section(PaletteJump.FILES_THREAD);

    /** The lines of the shown session's code that hold the query. */
    private final Section code = new Section(PaletteJump.CODE_THREAD);

    /** The places in transcripts found for the query shown. */
    private final Section text = new Section(PaletteJump.TEXT_THREAD);

    /** The streamed sections, in the order they are listed. */
    private final List<Section> sections = List.of(files, code, text);

    /** Whether the ranked rows for the latest query have landed: the rows streamed in wait for them. */
    private boolean rankedLanded;

    /** How many ranked rows lead the list: the streamed sections come after them. */
    private int rankedCount;

    /** What the list shows while it has no row: nothing matches, or the transcripts are still searched. */
    private Label placeholder;

    public CommandPalette(CommandRegistry registry, KeymapManager keymap) {
        this(registry, keymap, c -> true);
    }

    /** Constant policy — the predicate never changes between passes (used by tests and the no-gate ctor). */
    public CommandPalette(CommandRegistry registry, KeymapManager keymap, Predicate<Command> enabled) {
        this(registry, keymap, () -> enabled);
    }

    public CommandPalette(CommandRegistry registry, KeymapManager keymap, Supplier<Predicate<Command>> enabledPolicy) {
        this.registry = registry;
        this.keymap = keymap;
        this.chords = keymap::displayChords;
        this.commandToKey = keymap.displayChords();
        this.enabledPolicy = enabledPolicy;
    }

    /**
     * Shows the chords {@code chords} gives, by command id, instead of the keymap's: a window whose commands run on
     * another command's key (the ADE's Find in Transcript on the keymap's Find) shows that key on its row.
     */
    public void setChords(Supplier<Map<String, String>> chords) {
        this.chords = chords;
        this.commandToKey = chords.get();
    }

    /**
     * Shows and matches each command under the title {@code ownTitles} gives for its id, when it gives one: the
     * titles the window's menu bar shows, so a command has one name in both (ADE UI/UX review 2026-12-11, W1).
     */
    public void setOwnTitles(Function<String, @Nullable String> ownTitles) {
        this.ownTitles = ownTitles;
    }

    /** The registry's commands as the palette lists them: retitled where the window gives a title of its own. */
    private List<Command> commands() {
        Function<String, @Nullable String> own = ownTitles;
        if (own == null) {
            return List.copyOf(registry.all());
        }
        List<Command> out = new ArrayList<>();
        for (Command c : registry.all()) {
            String title = own.apply(c.id());
            out.add(title == null ? c : new Retitled(c, title));
        }
        return out;
    }

    /** A command under the title its window gives it; everything else is the command's. */
    private record Retitled(Command command, String title) implements Command {
        @Override
        public String id() {
            return command.id();
        }

        @Override
        public void run() {
            command.run();
        }

        @Override
        public String description() {
            return command.description();
        }

        @Override
        public String keywords() {
            return command.keywords();
        }
    }

    private boolean isEnabled(Command c) {
        return c instanceof PaletteJump.Row || enabledSnapshot.test(c);
    }

    /**
     * Lets the palette open to jump ({@link #showJump}): {@code source} gives the sessions, projects and transcript
     * text it lists beside the commands, and {@code command} is the command that opens it so (its chord is the input
     * row's chip then). Until this is called the palette lists commands only, as the IDE window's does.
     */
    public void setJumpSource(PaletteJump.Source source, String command) {
        this.jumpSource = source;
        this.jumpCommand = command;
    }

    /**
     * Shows the palette to jump: the sessions, then the projects, then the commands, ranked together as the user types,
     * and the places in the transcripts that hold the query streaming in under them (P10). Lists commands only when no
     * {@linkplain #setJumpSource source} was set.
     */
    public void showJump() {
        keysOnly = false;
        jumping = jumpSource != null;
        open();
    }

    /** Whether the palette is open to jump. */
    public boolean showsJump() {
        return jumping && isShown();
    }

    /** Rebuilds the chord hints from the current keymap (after a live keymap switch). */
    public void refreshBindings() {
        this.commandToKey = chords.get();
        if (built) { // an unbuilt card reads the chords when it is built
            refreshKeyHints();
            list.refresh();
        }
    }

    /** The prefix chip, the docs key and the legend — everything on the card that names a key. */
    private void refreshKeyHints() {
        // The chord that opens the palette (the kit's "M-x" prefix chip); keymap-accurate, and absent rather
        // than wrong when the user has unbound it.
        String opener = commandToKey.get(jumping ? jumpCommand : "palette.show");
        prefixChip.setText(opener == null ? "" : opener);
        prefixChip.setVisible(opener != null);
        prefixChip.setManaged(opener != null);
        // "Docs" is the palette's own key, so it must be one the keymap leaves alone: C-h is free in the
        // Emacs keymap but is Replace in the CUA/VS Code/Sublime ones, where the dispatcher would take it.
        docsChord = PickerKeys.freeChord(keymap, "C-h", "f1", "S-f1");
        String legend = PickerKeys.legend(
                keymap,
                PickerKeys.hint("run", "↵"),
                jumping ? PickerKeys.hint("mention", keymap.display(MENTION_CHORD)) : null,
                PickerKeys.hint("docs", docsChord == null ? null : keymap.display(docsChord)));
        // Open to jump, the legend also names the sigils that narrow the list to one kind (P10).
        hint.setText(jumping ? legend + "   " + tr("palette.jump.sigils") : legend);
    }

    /** Height of one command row, and how many the list shows before it scrolls. */
    static final double ROW_HEIGHT = 36;

    static final int VISIBLE_ROWS = 8;

    /** The list height that shows exactly {@link #VISIBLE_ROWS} rows inside {@code insets} of chrome. Pure. */
    static double listHeight(double insets) {
        return VISIBLE_ROWS * ROW_HEIGHT + insets;
    }

    /** Builds the card now if nothing has yet: the first show does, and a test that reads the card before one. */
    void ensureBuilt() {
        if (!built) {
            build();
            built = true;
        }
    }

    @Initializer
    private void build() {
        input = new TextField();
        prefixChip = new Label();
        hint = new Label();
        list = new ListView<>();
        desc = new Label();
        input.setPromptText(tr("palette.prompt"));
        input.setAccessibleText(tr("palette.prompt"));
        list.setItems(items);
        list.setAccessibleText(tr("command.palette.show"));
        // A whole number of rows: a fixed 280px cut the eighth row in half.
        UiZoom.follow(list, () -> {
            list.setFixedCellSize(UiZoom.px(ROW_HEIGHT));
            list.setPrefHeight(UiZoom.px(listHeight(0))
                    + (list.getInsets().getTop() + list.getInsets().getBottom()));
        });
        list.insetsProperty()
                .addListener(
                        (o, was, in) -> list.setPrefHeight(UiZoom.px(listHeight(0)) + (in.getTop() + in.getBottom())));
        list.setCellFactory(v -> new CommandCell());
        placeholder = new Label(); // the list's while it is open to jump (open())
        placeholder.getStyleClass().add("ade-jump-placeholder");

        input.textProperty().addListener((obs, old, now) -> {
            runWhenLanded = false; // typed on after Enter: the Enter was for the query before
            filter(now);
        });
        input.addEventFilter(KeyEvent.KEY_PRESSED, this::onKey);
        // Emacs caret movement + basic editing in the query field. Registered after onKey so the palette's own
        // list navigation / C-h docs (C-n/C-p/C-g/C-h) consume those chords first and the keymap yields to it.
        TextInputKeymap.install(input, keymap);
        // (The opening chord's own KEY_TYPED — macOS Option+x => "≈" — is swallowed by the global
        // KeyDispatcher, and TextInputKeymap drops Command/Control by-products; an Option-composed
        // character typed into the query is text and passes through.)

        // Kit shape: no title header — the first row IS the input, led by a small chip naming the
        // chord that opened the palette (so the palette introduces itself by its keyboard identity).
        prefixChip.getStyleClass().add("palette-prefix");
        input.getStyleClass().add("palette-input");
        HBox inputRow = UiZoom.spacing(new HBox(prefixChip, input), 9);
        inputRow.setAlignment(Pos.CENTER_LEFT);
        inputRow.getStyleClass().add("palette-input-row");
        HBox.setHgrow(input, Priority.ALWAYS);
        // Description of the highlighted command, between the list and the navigation hint. Single line
        // with a fixed height (so the card doesn't jitter as descriptions vary in length) and ellipsis.
        desc.getStyleClass().add("palette-desc");
        desc.setMaxWidth(Double.MAX_VALUE);
        desc.setTextOverrun(OverrunStyle.ELLIPSIS);
        list.getSelectionModel().selectedItemProperty().addListener((obs, old, sel) -> {
            String d = sel == null ? "" : sel.description();
            desc.setText(d.isEmpty() ? " " : d); // keep one line tall so the card never collapses/jitters
        });
        hint.getStyleClass().add("palette-hint");
        refreshKeyHints();
        content = UiZoom.spacing(new VBox(inputRow, list, desc, hint), 6);
        content.getStyleClass().add("command-palette");
        UiZoom.prefWidth(content, 620);
        UiZoom.maxSize(content, 620, Region.USE_PREF_SIZE); // hug its content; don't stretch to fill the overlay
        // Editor-context chords (C-n/C-p/arrows) are left to the palette's own handler while it's open.
        content.getProperties().put("editora.ownsKeys", Boolean.TRUE);
        // What is typed here picks a command, and a macro records that command — not the keys that found it.
        content.getProperties().put(MacroCoordinator.OPAQUE, Boolean.TRUE);
        // (No MOUSE_CLICKED consume on the card: the backdrop dismisses on MOUSE_PRESSED targeted at
        // itself, so a click inside the card never reaches it — and consuming MOUSE_CLICKED here would
        // swallow the result cells' own click-to-run handler.)
    }

    /**
     * Injects the explainer for grayed-out rows (see {@link #disabledReason}). Only consulted for a command
     * that already failed the enabled predicate, so it costs nothing on the common path.
     */
    public void setDisabledReason(Function<Command, @Nullable String> disabledReason) {
        this.disabledReason = disabledReason == null ? c -> null : disabledReason;
    }

    /** Injects the shared overlay host used to show the palette card. */
    public void setOverlayHost(OverlayHost overlayHost) {
        this.overlayHost = overlayHost;
    }

    /** Injects the system-browser opener used by C-h to show the highlighted command's online docs. */
    public void setDocsOpener(Consumer<String> docsOpener) {
        this.docsOpener = docsOpener == null ? url -> {} : docsOpener;
    }

    private void onKey(KeyEvent e) {
        if (jumping
                && e.getCode() == javafx.scene.input.KeyCode.ENTER
                && e.isAltDown()
                && !e.isControlDown()
                && !e.isMetaDown()
                && !e.isShiftDown()) {
            mentionSelected(); // Alt+Enter: the file or line as an @ mention in the composer (T5)
            e.consume();
            return;
        }
        PickerKeys.Action action = PickerKeys.action(e, keymap, true);
        switch (action) {
            case CANCEL -> hide();
            case ACCEPT -> runSelected();
            default -> {
                // The cursor only ever rests on an ENABLED command; grayed-out ones are stepped over.
                if (PickerKeys.navigate(list, action, this::isEnabled)) {
                    break;
                }
                if (docsChord == null || !docsChord.equals(KeyDispatcher.chord(e))) {
                    return;
                }
                openDocs();
            }
        }
        e.consume();
    }

    /** Alt+Enter while jumping: the highlighted file or line goes into the composer as an {@code @} mention. */
    private void mentionSelected() {
        if (list != null && list.getSelectionModel().getSelectedItem() instanceof PaletteJump.Row row) {
            Runnable mention = row.mention();
            if (mention != null) {
                hide(); // the card first: the mention moves the focus to the composer
                mention.run();
            }
        }
    }

    /** The docs key: open the highlighted command's online documentation in the system default browser. */
    private void openDocs() {
        Command command = list.getSelectionModel().getSelectedItem();
        if (command == null) {
            return;
        }
        hide();
        docsOpener.accept(docsUrl(command.id()));
    }

    /**
     * The online-docs URL for a command. Shared with Search Everywhere so the two pickers can never point
     * at different pages — the version in the path is the subtlety worth having in one place.
     */
    static String docsUrl(String commandId) {
        return DOCS_BASE + commandId;
    }

    private void runSelected() {
        if (search.pending()) {
            runWhenLanded = true; // the rows shown answer an older query: run the first of the latest once it lands
            return;
        }
        runHighlighted();
    }

    /** Runs the highlighted command (a click runs the row clicked, which is shown and so known). */
    private void runHighlighted() {
        Command command = list.getSelectionModel().getSelectedItem();
        if (command instanceof PaletteJump.Row row) {
            hide(); // the card first, as for a command: what the row opens may move the focus
            row.run();
            return;
        }
        if (command != null && isEnabled(command)) { // a grayed-out (disabled) command is not actionable (#532)
            hide();
            registry.run(command.id());
        }
    }

    /** Where a typed query is matched against the commands: a picker thread, never the FX thread. */
    static final String FILTER_SITE = "CommandPalette.filter";

    /** The filter in flight: a newer keystroke supersedes it, and only the latest answer is shown. */
    private final LatestOnly search = PickerSearch.latest();

    /** Enter was pressed while the rows for the query were still coming: run the first once they land. */
    private boolean runWhenLanded;

    private void filter(String query) {
        // One snapshot of the live feature/context state for this whole pass — see enabledPolicy.
        enabledSnapshot = enabledPolicy.get();
        String q = query == null ? "" : query.trim();
        List<Command> all = listed;
        if (all == null) {
            all = commands();
            listed = all;
        }
        if (jumping) {
            jumpFilter(q, all);
            return;
        }
        List<Command> commands = keysOnly
                ? all.stream()
                        .filter(c -> commandToKey.containsKey(c.id()))
                        .sorted(java.util.Comparator.comparing(Command::title, String.CASE_INSENSITIVE_ORDER))
                        .toList()
                : all;
        if (q.isEmpty()) {
            // Nothing to match: the registry's own order, as it is.
            search.cancel();
            currentQuery = q;
            items.setAll(commands);
            selectFirstEnabled();
            return;
        }
        // Matched off the FX thread (PERF-01, Pauta 6.2.0): several hundred commands, scored by title, keywords and
        // other IDEs' names. The rows shown stay until the latest query's answer lands.
        search.submit(
                () -> {
                    BlockingSites.enter(FILTER_SITE);
                    return orderedMatches(commands, q);
                },
                matches -> {
                    currentQuery = q;
                    items.setAll(matches);
                    selectFirstEnabled();
                    if (runWhenLanded) {
                        runWhenLanded = false;
                        runHighlighted();
                    }
                });
    }

    /** Whether the rows shown are not yet those for the query typed (a test waits on it). */
    boolean filtering() {
        return search.pending();
    }

    /** The chord the legend names for Alt+Enter, a jump row's {@code @} mention: the palette's own key, as Enter is. */
    static final String MENTION_CHORD = "M-enter";

    /** Where a jump query is ranked against the sessions, projects and commands: a picker thread, never the FX thread. */
    static final String JUMP_SITE = "CommandPalette.jump";

    /**
     * The jump filter (P10): the sessions, projects and commands ranked together for {@code raw} off the FX thread
     * (they come with no disk look, so they land at once), and, for a query of {@link PaletteJump#MIN_TEXT} characters
     * or more, the transcripts searched on a thread of their own, the places found added under them as they come. A new
     * query cancels the search of the last one.
     */
    private void jumpFilter(String raw, List<Command> commands) {
        PaletteJump.Scope scope = PaletteJump.scopeOf(raw);
        List<PaletteJump.Row> sessions = jumpSessions;
        List<PaletteJump.Row> projects = jumpProjects;
        cancelSections(); // the next character cancels the searches for the last query (T5: the walk included)
        rankedLanded = false;
        PaletteJump.Source source = jumpSource;
        if (source != null) {
            String q = scope.query();
            stream(files, scope.searchesFiles() ? source.files(q) : null);
            stream(code, scope.searchesCode() ? source.code(q) : null);
            stream(text, scope.searchesText() ? source.text(q) : null);
        }
        if (scope.query().isEmpty()) {
            // Nothing to match: the sessions, the projects and the commands as they are, at once.
            search.cancel();
            rankedLanded(scope.query(), PaletteJump.rank(sessions, projects, commands, scope));
            return;
        }
        search.submit(
                () -> {
                    BlockingSites.enter(JUMP_SITE);
                    return PaletteJump.rank(sessions, projects, commands, scope);
                },
                ranked -> {
                    rankedLanded(scope.query(), ranked);
                    if (runWhenLanded) {
                        runWhenLanded = false;
                        runHighlighted();
                    }
                });
    }

    /** Stops every section's search and forgets its rows. */
    private void cancelSections() {
        for (Section s : sections) {
            s.streamer.cancel();
            s.rows.clear();
        }
    }

    /** Starts {@code search} for {@code section}, if there is one: its rows come in under the ranked rows. */
    private void stream(Section section, PaletteJump.@Nullable TextSearch search) {
        if (search != null) {
            section.streamer.start(search, batch -> sectionLanded(section, batch), this::showPlaceholder);
        }
    }

    /** The ranked rows for {@code query} landed: they are listed, the rows already streamed in under them. */
    private void rankedLanded(String query, List<Command> ranked) {
        currentQuery = query;
        rankedLanded = true;
        rankedCount = ranked.size();
        List<Command> rows = new ArrayList<>(ranked);
        for (Section s : sections) {
            rows.addAll(s.rows);
        }
        items.setAll(rows);
        selectFirstEnabled();
        showPlaceholder();
    }

    /**
     * Rows found for the latest query in {@code section}: listed under the ranked rows once those are, after the
     * sections before it, so each section's rows stay together whichever search ends first.
     */
    private void sectionLanded(Section section, List<PaletteJump.Row> batch) {
        int at = rankedCount;
        for (Section s : sections) {
            at += s.rows.size();
            if (s == section) {
                break;
            }
        }
        section.rows.addAll(batch);
        if (rankedLanded) {
            boolean none = items.isEmpty();
            Command selected = list == null ? null : list.getSelectionModel().getSelectedItem();
            items.addAll(Math.min(at, items.size()), batch);
            if (none) {
                selectFirstEnabled();
            } else if (selected != null && list.getSelectionModel().getSelectedItem() != selected) {
                list.getSelectionModel().select(selected); // rows put in above it never move the row in front
            }
        }
        showPlaceholder();
    }

    /** What the empty list says: the folder or the transcripts are still searched, or nothing matches. */
    private void showPlaceholder() {
        if (placeholder != null) {
            String key = files.streamer.pending() || code.streamer.pending()
                    ? "palette.jump.searchingFolder"
                    : text.streamer.pending() ? "palette.jump.searching" : "palette.jump.none";
            placeholder.setText(tr(key));
        }
    }

    /** Whether a section is still searched for the query typed: files, code or transcripts (a test waits on it). */
    boolean searchingText() {
        for (Section s : sections) {
            if (s.streamer.pending()) {
                return true;
            }
        }
        return false;
    }

    /** The rows listed now, in order (tests). */
    List<Command> listedRows() {
        return List.copyOf(items);
    }

    /** The row selected, or null (tests). */
    @Nullable
    Command selectedRow() {
        return list == null ? null : list.getSelectionModel().getSelectedItem();
    }

    /** Types {@code query} into the open card's field, as the user would (tests). */
    void typeForTest(String query) {
        input.setText(query);
    }

    /** Presses Enter in the open card (tests). */
    void acceptForTest() {
        runSelected();
    }

    /** Presses Alt+Enter in the open card (tests). */
    void mentionForTest() {
        input.fireEvent(new KeyEvent(
                KeyEvent.KEY_PRESSED, "", "", javafx.scene.input.KeyCode.ENTER, false, false, true, false));
    }

    /**
     * The canonical command ordering shared by the Command Palette and Search Everywhere. An empty query
     * preserves registry order; a real query uses fuzzy score, then shorter and alphabetical titles.
     */
    static List<Command> orderedMatches(Collection<Command> commands, String query) {
        String q = query == null ? "" : query.trim();
        if (q.isEmpty()) {
            return new ArrayList<>(commands);
        }
        // Score every command and order by that score, so the best match leads rather than merely some
        // match. Ties fall back to the shorter then alphabetical title, which keeps the order stable
        // across keystrokes instead of letting equal-scoring rows shuffle under the cursor.
        record Scored(Command command, int score) {}
        List<Scored> scored = new ArrayList<>();
        for (Command command : commands) {
            int score = scoreOf(command, q);
            if (score != FuzzyMatch.NO_SCORE) {
                scored.add(new Scored(command, score));
            }
        }
        scored.sort(Comparator.comparingInt(Scored::score)
                .reversed()
                .thenComparingInt((Scored s) -> s.command().title().length())
                .thenComparing(s -> s.command().title(), String.CASE_INSENSITIVE_ORDER));
        List<Command> matches = new ArrayList<>(scored.size());
        for (Scored s : scored) {
            matches.add(s.command());
        }
        return matches;
    }

    /**
     * The score {@link #orderedMatches} ranks {@code command} by for the stripped query {@code q}: its title's fuzzy
     * score, else its keywords' or another IDE's name's (below every title match), raised when the query is most of
     * its title or of another IDE's name; {@link FuzzyMatch#NO_SCORE} when nothing matches. Pure.
     */
    static int scoreOf(Command command, String q) {
        int score = FuzzyMatch.scoreOf(command.title(), q);
        if (score == FuzzyMatch.NO_SCORE) {
            score = keywordScore(command, q);
        }
        if (score == FuzzyMatch.NO_SCORE) {
            score = otherIdeScore(command, q);
        }
        return Math.max(score, Math.max(otherIdePhraseScore(command, q), titlePhraseScore(command, q)));
    }

    /** What a match through a keyword loses against any match on the title: more than a title can score. */
    static final int KEYWORD_PENALTY = 1_000_000;

    /**
     * The score of {@code command} for a query that did not match its title, through its
     * {@link Command#keywords()}: the query has to begin with (the start of) a keyword, and is then matched
     * against "keyword title" — "markdown table" finds "Table: Add Row" of {@code markdown.tableAddRow}.
     * Always below a title match. The haystack is only built for a command whose keyword the query starts
     * with, so a keystroke in the palette does not allocate a string per command.
     */
    static int keywordScore(Command command, String query) {
        String keywords = command.keywords();
        if (keywords.isEmpty()) {
            return FuzzyMatch.NO_SCORE;
        }
        int token = query.indexOf(' ');
        int head = Math.min(token < 0 ? query.length() : token, keywords.length());
        if (head == 0 || !keywords.regionMatches(true, 0, query, 0, head)) {
            return FuzzyMatch.NO_SCORE;
        }
        int score = FuzzyMatch.scoreOf(keywords + " " + command.title(), query);
        return score == FuzzyMatch.NO_SCORE ? score : score - KEYWORD_PENALTY;
    }

    /**
     * The score of {@code command} through what IntelliJ or VS Code call it ({@link
     * com.editora.command.OtherIdeNames}), for a query that matched neither its title nor its keywords: "optimize
     * imports" finds Organize Imports. The query's first word must begin a word of the name, and
     * it ranks below every title match.
     */
    static int otherIdeScore(Command command, String query) {
        int token = query.indexOf(' ');
        String first = (token < 0 ? query : query.substring(0, token)).toLowerCase(Locale.ROOT);
        int best = FuzzyMatch.NO_SCORE;
        for (String name : OtherIdeNames.of(command.id())) {
            String lower = name.toLowerCase(Locale.ROOT);
            if (first.isEmpty() || !(lower.startsWith(first) || lower.contains(" " + first))) {
                continue;
            }
            int score = FuzzyMatch.scoreOf(name, query);
            if (score != FuzzyMatch.NO_SCORE) {
                best = Math.max(best, score - KEYWORD_PENALTY);
            }
        }
        return best;
    }

    /**
     * The score of {@code command} when the query is most of what IntelliJ or VS Code call it, from its start: above
     * every fuzzy title match. "go to test" is a fuzzy match of dozens of titles, so Related File, which IntelliJ
     * calls Go to Test, came 73rd of 73.
     */
    static int otherIdePhraseScore(Command command, String query) {
        String q = query.toLowerCase(Locale.ROOT);
        int best = FuzzyMatch.NO_SCORE;
        for (String name : OtherIdeNames.of(command.id())) {
            String lower = name.toLowerCase(Locale.ROOT);
            if (lower.startsWith(q) && q.length() * 5 >= lower.length() * 3) {
                int score = FuzzyMatch.scoreOf(name, query);
                if (score != FuzzyMatch.NO_SCORE) {
                    best = Math.max(best, score + KEYWORD_PENALTY);
                }
            }
        }
        return best;
    }

    /**
     * The score of {@code command} when the query is most of its own title, from the start of what follows its
     * category ("LSP: "): above any other IDE's name, so "go to declaration" lists Go to Declaration before Go to
     * Definition, whose VS Code name is "Go to Declaration or Usages". One word only when it is
     * the whole title: "rename" no longer chooses the terminal's Rename Tab over Rename Symbol, and
     * "project" or "terminal" still open their tool windows.
     */
    static int titlePhraseScore(Command command, String query) {
        String title = command.title();
        int colon = title.indexOf(": ");
        String bare = (colon < 0 ? title : title.substring(colon + 2)).toLowerCase(Locale.ROOT);
        String q = query.strip().toLowerCase(Locale.ROOT);
        boolean word = q.indexOf(' ') < 0;
        if (word ? !bare.equals(q) : !bare.startsWith(q) || q.length() * 5 < bare.length() * 3) {
            return FuzzyMatch.NO_SCORE;
        }
        int score = FuzzyMatch.scoreOf(title, query);
        return score == FuzzyMatch.NO_SCORE ? score : score + 2 * KEYWORD_PENALTY;
    }

    /** Selects the first <em>enabled</em> result (the cursor never rests on a grayed-out command). */
    private void selectFirstEnabled() {
        for (int i = 0; i < items.size(); i++) {
            if (isEnabled(items.get(i))) {
                list.getSelectionModel().select(i);
                list.scrollTo(i);
                PickerKeys.announce(list); // typing changed the row in front
                return;
            }
        }
        list.getSelectionModel().clearSelection(); // all matches are disabled
    }

    public void show() {
        keysOnly = false;
        jumping = false;
        open();
    }

    /**
     * Shows the palette listing only the commands that have a key, by title, each with its key: the window's list of
     * every key (the ADE's Keyboard Shortcuts, UX item 16). Typing filters it as usual.
     */
    public void showKeys() {
        keysOnly = true;
        jumping = false;
        open();
    }

    /** Whether the palette lists only the commands that have a key. */
    public boolean showsKeysOnly() {
        return keysOnly && isShown();
    }

    private void open() {
        if (overlayHost == null) {
            return; // setOverlayHost() not called yet
        }
        ensureBuilt();
        listed = null; // read again: commands registered, or the language changed, since it last opened
        commandToKey = chords.get();
        PaletteJump.Source source = jumpSource;
        if (jumping && source != null) {
            jumpSessions = List.copyOf(source.sessions()); // as they are now: sessions started meanwhile are listed
            jumpProjects = List.copyOf(source.projects());
        }
        if (jumping || hintsForJump) { // a palette never opened to jump keeps its prompt and legend untouched
            String prompt = tr(jumping ? "palette.jump.prompt" : "palette.prompt");
            input.setPromptText(prompt);
            input.setAccessibleText(prompt);
            list.setPlaceholder(jumping ? placeholder : null);
            hintsForJump = jumping;
            refreshKeyHints();
        }
        // Alt+Enter (a jump row's @ mention) is the query field's own while it jumps: else the window's key dispatcher
        // takes an unbound plain-Alt chord from it (so it cannot open the native menu), or runs what the keymap binds.
        if (jumping) {
            input.getProperties().put(KeyDispatcher.CLAIMED_KEYS, java.util.Set.of(MENTION_CHORD));
        } else {
            input.getProperties().remove(KeyDispatcher.CLAIMED_KEYS);
        }
        input.clear();
        filter("");
        showing.set(true);
        overlayHost.show(content, input::requestFocus, () -> {
            showing.set(false);
            search.cancel(); // a filter landing after the card closed shows nothing and runs nothing
            cancelSections(); // and the searches of the folder and the transcripts stop
            runWhenLanded = false;
        });
    }

    /** Whether the prompt and the legend are the jump's, set when the card last opened. */
    private boolean hintsForJump;

    public void hide() {
        if (overlayHost != null) {
            overlayHost.hide(); // the host's onHidden hook clears `showing`
        }
    }

    public boolean isShown() {
        return showing.get();
    }

    /** The title the open card lists command {@code id} under; null when it is not listed (tests). */
    public @Nullable String listedTitle(String id) {
        for (Command c : items) {
            if (c.id().equals(id)) {
                return c.title();
            }
        }
        return null;
    }

    /** The key the card shows for command {@code id}; "" when none (tests). */
    public String listedKey(String id) {
        return commandToKey.getOrDefault(id, "");
    }

    public ObservableValue<Boolean> showingProperty() {
        return showing;
    }

    /**
     * The emboldened runs for a row. These are {@link FuzzyMatch}'s <em>own</em> ranges — the same call
     * that scored the row — so the highlight can never point at different characters than the ranking
     * reasoned about, which it could when the two came from separate matchers.
     */
    private List<Text> buildTitle(String text) {
        return MatchText.runs(text, currentQuery);
    }

    private final class CommandCell extends ListCell<Command> {
        private final TextFlow title = new TextFlow();
        private final Label key = new Label();
        private final HBox box = UiZoom.spacing(new HBox(title, spacer(), key), 10);
        /** A jump row's nodes (a session, a project, a place found): made the first time the cell shows one. */
        private @Nullable JumpParts jump;

        CommandCell() {
            box.setAlignment(Pos.CENTER_LEFT);
            key.getStyleClass().add("keybinding");
            // Click an ENABLED command to run it (the keyboard runs the selected item on Enter). A grayed-out
            // (disabled-feature) command is inert — clicking it does nothing (#532).
            setOnMouseClicked(e -> {
                if (e.getButton() == MouseButton.PRIMARY && !isEmpty() && getItem() != null && isEnabled(getItem())) {
                    getListView().getSelectionModel().select(getItem());
                    runHighlighted();
                }
            });
        }

        private Region spacer() {
            Region r = new Region();
            HBox.setHgrow(r, Priority.ALWAYS);
            return r;
        }

        @Override
        protected void updateItem(Command item, boolean empty) {
            super.updateItem(item, empty);
            if (empty || item == null) {
                setGraphic(null);
                return;
            }
            if (item instanceof PaletteJump.Row row) {
                JumpParts parts = jump;
                if (parts == null) {
                    parts = new JumpParts();
                    jump = parts;
                }
                setTooltip(null);
                // Never wider than the list, as QuickOpen's rows: the detail gives way with an ellipsis, and the
                // list gets no horizontal scroll bar from a long snippet or path.
                setPrefWidth(0);
                setAccessibleText(parts.show(row));
                setGraphic(parts.box);
                return;
            }
            setPrefWidth(Region.USE_COMPUTED_SIZE); // a command's row, as it always was
            title.getChildren().setAll(buildTitle(item.title()));
            key.setText(commandToKey.getOrDefault(item.id(), ""));
            box.getStyleClass().remove("palette-disabled");
            setTooltip(null); // cells are recycled — never leave a previous row's explanation behind
            // A row drawn from nodes has no text of its own: a screen reader is told its title and its keys.
            String spoken = MainMenuBar.accessibleRowText(item.title(), key.getText());
            setAccessibleText(spoken);
            if (!isEnabled(item)) {
                box.getStyleClass().add("palette-disabled"); // grayed + non-actionable (#532)
                // Say why it's grayed, and which command would fix it — a gray row with no explanation
                // reads as a bug rather than a state.
                String why = disabledReason.apply(item);
                // And say it to a screen reader, which cannot see the gray: the row cannot run, and why.
                setAccessibleText(spoken + ". " + (why == null || why.isBlank() ? tr("palette.unavailable") : why));
                if (why != null && !why.isBlank()) {
                    Tooltip tip = ControlNames.tooltip(why);
                    tip.setWrapText(true);
                    tip.setMaxWidth(UiZoom.px(380));
                    tip.getStyleClass().add("palette-disabled-tooltip");
                    setTooltip(tip);
                }
            }
            setGraphic(box);
        }
    }
    /** Most characters of a jump row's title shown, so its detail keeps room on the one line (PAL-10's 36 px row). */
    static final int JUMP_TITLE_CHARS = 56;

    /** Most characters of a transcript place's session title shown: the snippet is what the row is about. */
    static final int JUMP_PLACE_TITLE_CHARS = 28;

    /**
     * A jump row (P10): the kind's tag ("Session", "Project", "File", "Code", "Transcript"), the title with the query's characters
     * marked, the detail muted after it (a session's project and branch, a project's folder, or the snippet of a
     * transcript with the words found marked), and "Archived" on an archived session.
     */
    private final class JumpParts {
        private final Label tag = new Label();
        private final TextFlow title = new TextFlow();
        private final Label before = new Label();
        private final Label mark = new Label();
        private final Label after = new Label();
        private final HBox detail = new HBox(before, mark, after);
        private final Label badge = new Label(tr("palette.jump.archived"));
        private final HBox box;

        JumpParts() {
            tag.getStyleClass().add("ade-jump-tag");
            tag.setMinWidth(Region.USE_PREF_SIZE);
            title.setMinWidth(Region.USE_PREF_SIZE);
            for (Label l : List.of(before, mark, after)) {
                l.getStyleClass().add("ade-jump-detail");
            }
            mark.getStyleClass().add("ade-jump-found");
            before.setMinWidth(Region.USE_PREF_SIZE);
            mark.setMinWidth(Region.USE_PREF_SIZE);
            after.setTextOverrun(OverrunStyle.ELLIPSIS);
            after.setMinWidth(0);
            detail.setAlignment(Pos.CENTER_LEFT);
            detail.setMinWidth(0);
            HBox.setHgrow(detail, Priority.ALWAYS);
            badge.getStyleClass().add("ade-jump-archived");
            badge.setMinWidth(Region.USE_PREF_SIZE);
            box = UiZoom.spacing(new HBox(tag, title, detail, badge), 8);
            box.setAlignment(Pos.CENTER_LEFT);
            box.getStyleClass().add("ade-jump-row");
        }

        /** Shows {@code row}; answers what a screen reader is told of it. */
        String show(PaletteJump.Row row) {
            String kind = tr("palette.jump.kind." + row.kind().name().toLowerCase(java.util.Locale.ROOT));
            tag.setText(kind);
            tag.getStyleClass().removeIf(c -> c.startsWith("ade-jump-tag-"));
            tag.getStyleClass().add("ade-jump-tag-" + row.kind().name().toLowerCase(java.util.Locale.ROOT));
            // A place found leaves most of the line to its snippet: its session's title is cut shorter.
            boolean place = row.kind() == PaletteJump.Kind.TEXT || row.kind() == PaletteJump.Kind.CODE;
            int most = place ? JUMP_PLACE_TITLE_CHARS : JUMP_TITLE_CHARS;
            String shown = row.title().length() > most
                    ? row.title().substring(0, most - 1).stripTrailing() + "…"
                    : row.title();
            // A place found (or a line of code) marks its words in the snippet, not the title.
            title.getChildren().setAll(MatchText.runs(shown, place ? "" : currentQuery));
            String d = row.detail();
            int from = row.markFrom();
            int to = row.markTo();
            if (from >= 0 && to > from && to <= d.length()) {
                before.setText(d.substring(0, from));
                mark.setText(d.substring(from, to));
                after.setText(d.substring(to));
            } else {
                before.setText("");
                mark.setText("");
                after.setText(d);
            }
            for (Label l : List.of(before, mark)) {
                boolean has = !l.getText().isEmpty();
                l.setVisible(has);
                l.setManaged(has);
            }
            badge.setVisible(row.archived());
            badge.setManaged(row.archived());
            StringBuilder spoken = new StringBuilder(kind).append(": ").append(row.title());
            if (!d.isEmpty()) {
                spoken.append(", ").append(d);
            }
            if (row.archived()) {
                spoken.append(", ").append(badge.getText());
            }
            return spoken.toString();
        }
    }
}

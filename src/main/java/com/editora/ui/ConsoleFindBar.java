package com.editora.ui;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import javafx.animation.PauseTransition;
import javafx.application.Platform;
import javafx.beans.value.ChangeListener;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.control.TextInputControl;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.util.Duration;

import com.editora.command.KeyDispatcher;
import com.editora.command.KeymapManager;
import com.editora.command.TextInputKeymap;
import com.editora.editor.search.SearchHighlightOverlay;
import com.editora.perf.OffFx;
import com.editora.text.SearchMatches;
import org.fxmisc.richtext.CodeArea;
import org.fxmisc.richtext.model.TwoDimensional;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * A find bar for read-only text: a console {@link CodeArea} (the build, Run, External Tools and Debug
 * consoles) or a log shown in a plain text area (the Debug Log window). A query, match case, the count,
 * previous/next and close. The editor's {@link FindReplaceBar} works on an {@code EditorBuffer} and the
 * Terminal's on a scrollback, so neither fits; this is the {@link TerminalFindBar} shape over plain text. It is
 * a node of the window it searches, never a popup.
 *
 * <p>Stateless between steps: every search scans a snapshot of the console's current text off the FX thread
 * (PERF-01, Pauta 6.2.0; {@link #SEARCH_SITE}), the latest ask winning and an answer for text that changed
 * meanwhile worked out again, so output that arrives while the bar is open is searched too and no stale match
 * index is kept. Typing searches once it pauses. Every match is painted
 * while the bar is open, the active one more strongly, over a console that was given the layer for it
 * ({@link #withMarks}); a plain text control draws one selection and nothing else. Enter goes to the next
 * match after the selection, Shift+Enter to the previous one, Escape closes the bar and gives the keyboard
 * back to the text. Typing refines from where the caret was when the bar opened, so narrowing the query does
 * not run away down the text. The chord the keymap binds to {@code find.show}, pressed again while the bar is
 * open, steps to the next match.
 */
final class ConsoleFindBar extends HBox {

    /** More matches than this are counted as "{@value}+". */
    static final int MAX_MATCHES = 10_000;

    private final TextField query = new TextField();
    private final CheckBox matchCase = new CheckBox("Aa");
    private final Label count = new Label();
    private final Supplier<@Nullable Target> target;
    private @Nullable Runnable onClose;
    /** Where the caret was when the bar opened: typing searches from here, not from the last match. */
    private int anchor;

    /** The text whose matches are painted now, so that they can be taken off it when the bar closes or moves. */
    private @Nullable Target painted;

    /** Stops listening to the text for output that arrives while the bar is open. */
    private Runnable unwatch = () -> {};

    private boolean repaintQueued;

    /** The place that searches the console's text, heard off the FX thread ({@code BlockingSites}). */
    static final String SEARCH_SITE = "ConsoleFindBar.search";

    /** How long typing must pause before the query is searched. TEST SEAM: 0 searches as each character lands. */
    static final int TYPING_PAUSE_MS = 80;

    private static volatile int typingPauseMs = TYPING_PAUSE_MS;

    /** TEST SEAM — sets {@link #typingPauseMs}. */
    static void typingPauseForTest(int ms) {
        typingPauseMs = ms;
    }

    /** Waits for typing to pause before a refine. */
    private final PauseTransition typing = new PauseTransition();

    /** The latest search asked for: an answer for an earlier one is dropped. */
    private long generation;

    /** What the search under way was asked for, or null. */
    private @Nullable Ask pending;

    /** Counts the changes heard to the text searched while the bar is open: an answer for older text is redone. */
    private long changes;

    /** The matches already found, kept current as the console changes, so a repaint searches only what is new. */
    private final ConsoleKnownMatches known = new ConsoleKnownMatches();

    /** The changes made since the latest search took its snapshot, replayed onto its answer when it lands. */
    private List<int[]> inflight = new ArrayList<>();

    /** Whether a change since the latest snapshot could not say what it was (a plain text control). */
    private boolean inflightBlind;

    /** Where the match the find is on starts, or -1: output that arrives can take the selection off it. */
    private int activeStart = -1;

    /** The key under which a console keeps the layer that paints its matches ({@link #marks}). */
    private static final Object MARKS = new Object();

    /**
     * The layer that paints every match of {@code area}, for the caller to lay over the console's scroll pane
     * (a panel that already stacks things over its console adds it to that stack).
     */
    static SearchHighlightOverlay marks(CodeArea area) {
        SearchHighlightOverlay marks = new SearchHighlightOverlay(area);
        area.getProperties().put(MARKS, marks);
        return marks;
    }

    /** {@code scroll}, the console's scroll pane, under the layer that paints its matches: laid out in its place. */
    static StackPane withMarks(CodeArea area, Node scroll) {
        return new StackPane(scroll, marks(area));
    }

    /** The text a bar searches: what it reads, where its selection is, and how it selects and takes focus. */
    interface Target {
        String text();

        /** The control this reads: two targets over the same control are the same text. */
        default Object source() {
            return this;
        }

        /** The text's length, without copying it. */
        default int length() {
            return text().length();
        }

        /** The text from {@code from} to its end, copying only that. */
        default String textFrom(int from) {
            return text().substring(from);
        }

        /** Where the line holding {@code offset} starts. */
        default int lineStart(int offset) {
            return text().lastIndexOf('\n', offset - 1) + 1;
        }

        int selectionStart();

        void select(int start, int end);

        void focus();

        /** Paints every one of {@code matches}, {@code active} more strongly; none clears them. */
        default void paint(List<int[]> matches, int active) {}

        /**
         * Calls {@code changed} whenever the text changes, with {@code {position, removed, inserted}} lengths or
         * null when it cannot say what changed; the returned action stops that.
         */
        default Runnable watch(Consumer<int @Nullable []> changed) {
            return () -> {};
        }

        static @Nullable Target of(@Nullable CodeArea area) {
            if (area == null) {
                return null;
            }
            return new Target() {
                @Override
                public String text() {
                    return area.getText();
                }

                @Override
                public Object source() {
                    return area;
                }

                @Override
                public int length() {
                    return area.getLength();
                }

                @Override
                public String textFrom(int from) {
                    return area.getText(from, area.getLength());
                }

                @Override
                public int lineStart(int offset) {
                    int paragraph = area.offsetToPosition(offset, TwoDimensional.Bias.Forward)
                            .getMajor();
                    return area.getAbsolutePosition(paragraph, 0);
                }

                @Override
                public int selectionStart() {
                    return area.getSelection().getStart();
                }

                @Override
                public void select(int start, int end) {
                    area.selectRange(start, end);
                    area.requestFollowCaret();
                }

                @Override
                public void focus() {
                    area.requestFocus();
                }

                @Override
                public void paint(List<int[]> matches, int active) {
                    if (area.getProperties().get(MARKS) instanceof SearchHighlightOverlay marks) {
                        marks.setMatches(SearchMatches.ofPairs(matches), active);
                    }
                }

                @Override
                public Runnable watch(Consumer<int @Nullable []> changed) {
                    return area.multiPlainChanges().subscribe(list -> {
                        for (var c : list) {
                            changed.accept(new int[] {
                                c.getPosition(),
                                c.getRemoved().length(),
                                c.getInserted().length()
                            });
                        }
                    })::unsubscribe;
                }
            };
        }

        /** A plain text control, which draws one selection and nothing else: the active match is that selection. */
        static @Nullable Target of(@Nullable TextInputControl control) {
            if (control == null) {
                return null;
            }
            return new Target() {
                @Override
                public String text() {
                    return control.getText() == null ? "" : control.getText();
                }

                @Override
                public Object source() {
                    return control;
                }

                @Override
                public int length() {
                    return control.getLength();
                }

                @Override
                public int selectionStart() {
                    return control.getSelection().getStart();
                }

                @Override
                public void select(int start, int end) {
                    control.selectRange(start, end); // the caret ends at the match's end; the control scrolls to it
                }

                @Override
                public void focus() {
                    control.requestFocus();
                }

                @Override
                public Runnable watch(Consumer<int @Nullable []> changed) {
                    ChangeListener<String> listener = (o, was, now) -> changed.accept(null);
                    control.textProperty().addListener(listener);
                    return () -> control.textProperty().removeListener(listener);
                }
            };
        }
    }

    /** @param target the console searched — a supplier, so a panel showing another buffer retargets the bar */
    ConsoleFindBar(Supplier<@Nullable CodeArea> target) {
        this(() -> Target.of(target.get()), true);
    }

    /** A bar over any {@link Target}: the ADE transcript's find, and tests. */
    static ConsoleFindBar overTarget(Supplier<@Nullable Target> target) {
        return new ConsoleFindBar(target, true);
    }

    /** A bar over a log shown in a plain text control (the Debug Log window's text area). */
    static ConsoleFindBar overText(Supplier<? extends @Nullable TextInputControl> text) {
        return new ConsoleFindBar(() -> Target.of(text.get()), true);
    }

    /**
     * A bar over {@code area}, wired to the keyboard: the chord the keymap binds to {@code find.show}, pressed
     * in the console, opens it seeded with a one-line selection, and steps to the next match once it is open.
     * The caller adds the returned bar to its layout, above the console.
     */
    static ConsoleFindBar install(CodeArea area) {
        ConsoleFindBar bar = new ConsoleFindBar(() -> area);
        ConsoleNav.onCommand(area, "find.show", () -> bar.openOrNext(area.getSelectedText()));
        return bar;
    }

    private ConsoleFindBar(Supplier<@Nullable Target> target, boolean ignored) {
        this.target = target;
        getStyleClass().addAll("find-bar", "console-find-bar");
        setAlignment(Pos.CENTER_LEFT);
        setMaxWidth(Region.USE_PREF_SIZE);
        setMaxHeight(Region.USE_PREF_SIZE);
        query.setPromptText(tr("find.prompt"));
        query.setAccessibleText(tr("find.prompt"));
        query.setPrefColumnCount(18);
        count.getStyleClass().add("find-count");
        count.setMinWidth(Region.USE_PREF_SIZE);

        Button previous = iconButton(Icons.findPrevious(), tr("find.prev"));
        Button next = iconButton(Icons.findNext(), tr("find.next"));
        Button close = iconButton(Icons.closeTab(), tr("find.close"));
        previous.setOnAction(e -> step(false));
        next.setOnAction(e -> step(true));
        close.setOnAction(e -> close());
        // The editor's Find Previous / Next and the case toggle, run while the keyboard is in this bar.
        FocusCommands.press(this, "find.previous", previous);
        FocusCommands.press(this, "find.next", next);
        FocusCommands.press(this, "edit.cancel", close); // what closes the editor's find bar closes this one
        FocusCommands.bindIf(this, "find.toggleCase", PanelCommands.toggle(matchCase));

        typing.setOnFinished(e -> refine());
        query.textProperty().addListener((o, was, now) -> {
            int pause = typingPauseMs;
            if (pause <= 0) {
                refine();
            } else {
                typing.setDuration(Duration.millis(pause));
                typing.playFromStart();
            }
        });
        matchCase.selectedProperty().addListener((o, was, now) -> refine());
        query.addEventFilter(KeyEvent.KEY_PRESSED, e -> {
            if (e.getCode() == KeyCode.ENTER) {
                step(!e.isShiftDown());
                e.consume();
            } else if (e.getCode() == KeyCode.ESCAPE) {
                close();
                e.consume();
            } else if (isFindChord(e)) {
                step(true); // Find again, with the bar already open: the next match
                e.consume();
            }
        });
        // The keymap's caret and editing chords (C-a, C-e, C-k, C-y; Ctrl+V/X/C/Z) act on the field.
        TextInputKeymap.installShared(query);

        getChildren().addAll(query, OptionToggle.viewOf(matchCase, tr("search.caseTip")), count, previous, next, close);
        setVisible(false);
        setManaged(false);
    }

    /** Whether {@code e} is the chord the active keymap binds to {@code find.show}. */
    static boolean isFindChord(KeyEvent e) {
        KeymapManager keymap = TextInputKeymap.sharedKeymap();
        String chord = KeyDispatcher.chord(e);
        return keymap != null && chord != null && "find.show".equals(keymap.commandFor(chord));
    }

    /** Where Escape and the close button go, in place of the default (the text the bar searches). */
    void setOnClose(@Nullable Runnable onClose) {
        this.onClose = onClose;
    }

    /** Shows the bar, seeding the query with {@code seed} (a one-line selection) when there is one. */
    void open(@Nullable String seed) {
        Target text = target.get();
        anchor = text == null ? 0 : text.selectionStart();
        if (seed != null && !seed.isBlank() && !seed.contains("\n")) {
            query.setText(seed);
        }
        setVisible(true);
        setManaged(true);
        watch(text);
        refine();
        query.requestFocus();
        query.selectAll();
    }

    /** Follows {@code text} for output that arrives while the bar is open: its matches are painted too. */
    private void watch(@Nullable Target text) {
        unwatch.run();
        known.forget();
        unwatch = text == null
                ? () -> {}
                : text.watch(change -> {
                    changes++;
                    if (change == null) {
                        known.forget();
                        inflightBlind = true;
                    } else {
                        known.changed(change[0], change[1], change[2]);
                        inflight.add(change);
                    }
                    repaintSoon();
                });
    }

    /** The text changed under an open bar: paint its matches again, once for a burst of output. */
    private void repaintSoon() {
        if (repaintQueued) {
            return;
        }
        repaintQueued = true;
        Platform.runLater(() -> {
            repaintQueued = false;
            Target text = target.get();
            if (text == null || !isShowing() || query.getText().isEmpty()) {
                return; // nothing to find: nothing is painted, and the console is not copied at every drain
            }
            search(Ask.REPAINT, 0);
        });
    }

    private void paint(@Nullable Target text, List<int[]> matches, int at) {
        Target before = painted;
        if (before != null && before != text) {
            before.paint(List.of(), -1);
        }
        painted = matches.isEmpty() ? null : text;
        if (text != null) {
            text.paint(matches, at);
        }
    }

    /** Find, asked for again: opens the bar, or with the bar already open steps to the next match. */
    void openOrNext(@Nullable String seed) {
        if (isShowing()) {
            step(true);
            query.requestFocus();
        } else {
            open(seed);
        }
    }

    boolean isShowing() {
        return isVisible();
    }

    /** Hides the bar and gives the keyboard back to the text it searched; a search under way is dropped. */
    void close() {
        typing.stop();
        generation++;
        pending = null;
        setVisible(false);
        setManaged(false);
        unwatch.run();
        unwatch = () -> {};
        paint(null, List.of(), -1);
        Runnable after = onClose;
        if (after != null) {
            after.run();
        } else {
            Target text = target.get();
            if (text != null) {
                text.focus();
            }
        }
    }

    /** The console shown changed (the previous run's buffer, say): search it instead. */
    void retarget() {
        if (isShowing()) {
            paint(null, List.of(), -1); // off the console that was showing
            watch(target.get());
            refine();
        }
    }

    TextField field() {
        return query;
    }

    String countText() {
        return count.getText();
    }

    /** The match at or after the anchor, else the first — what typing into the field keeps in view. */
    private void refine() {
        typing.stop();
        Target area = target.get();
        if (area == null || !isShowing()) {
            return;
        }
        search(Ask.REFINE, 0);
    }

    /** The next match after the selection ({@code forward}) or the last one before it, wrapping around. */
    private void step(boolean forward) {
        typing.stop();
        if (target.get() == null) {
            return;
        }
        search(forward ? Ask.NEXT : Ask.PREVIOUS, 0);
    }

    /** What a search was asked for: where it leaves the find once its matches land. */
    private enum Ask {
        REFINE,
        NEXT,
        PREVIOUS,
        REPAINT
    }

    /**
     * Searches a snapshot of the text off the FX thread and applies the answer to the text it was found in
     * (PERF-01, Pauta 6.2.0). A later ask supersedes it (a repaint never supersedes a step or a refine, which
     * paints too); text that changed meanwhile is searched again, up to three times, and then the latest answer is
     * applied anyway, the queued repaint of the newer text following it.
     */
    private void search(Ask ask, int tries) {
        Target area = target.get();
        if (area == null) {
            return;
        }
        if (ask == Ask.REPAINT && pending != null && pending != Ask.REPAINT) {
            return; // the step or refine under way paints when it lands
        }
        String needle = query.getText();
        boolean caseSensitive = matchCase.isSelected();
        int selectionStart = area.selectionStart();
        long mine = ++generation;
        long version = changes;
        inflight = new ArrayList<>();
        inflightBlind = false;
        if (needle.isEmpty()) {
            pending = null;
            apply(ask, area, List.of(), area.length(), selectionStart);
            return;
        }
        Object source = area.source();
        if (ask == Ask.REPAINT && known.knows(source, needle, caseSensitive)) {
            repaintAppended(area, needle, caseSensitive, mine);
            return;
        }
        String text = area.text();
        List<int[]> changedSince = inflight;
        pending = ask;
        OffFx.then(SEARCH_SITE, () -> matches(text, needle, caseSensitive), answer -> {
            Target now = target.get();
            if (mine != generation || now == null || now.source() != area.source()) {
                return; // superseded, or the bar now searches another console
            }
            pending = null;
            List<int[]> found = answer.or(List.of());
            boolean blind = inflightBlind;
            if (!blind) {
                known.set(source, needle, caseSensitive, found, text.length(), found.size() >= MAX_MATCHES);
                known.replay(changedSince);
            }
            if (version != changes && tries < 3 && (blind || ask != Ask.REPAINT)) {
                search(ask, tries + 1);
                return;
            }
            if (ask == Ask.REFINE && !isShowing()) {
                return;
            }
            if (ask == Ask.REPAINT && !blind && found.size() < MAX_MATCHES) {
                found = known.before(known.end()); // as the text is now; the queued repaint searches the rest
            }
            apply(ask, area, found, text.length(), selectionStart);
        });
    }

    /**
     * A repaint that searches only the text after the last line already searched: the matches
     * before it are known, kept current as output was appended and its oldest lines cut. A query never spans a
     * line, so the line that was still growing is searched again from its start.
     */
    private void repaintAppended(Target area, String needle, boolean caseSensitive, long mine) {
        int from = area.lineStart(Math.min(known.end(), area.length()));
        List<int[]> before = known.before(from);
        String tail = area.textFrom(from);
        int end = from + tail.length();
        Object source = area.source();
        List<int[]> changedSince = inflight;
        pending = Ask.REPAINT;
        OffFx.then(
                SEARCH_SITE,
                () -> {
                    List<int[]> all = new ArrayList<>(before);
                    for (int[] m : matches(tail, needle, caseSensitive)) {
                        if (all.size() >= MAX_MATCHES) {
                            break;
                        }
                        all.add(new int[] {m[0] + from, m[1] + from});
                    }
                    return all;
                },
                answer -> {
                    Target now = target.get();
                    if (mine != generation || now == null || now.source() != source) {
                        return;
                    }
                    pending = null;
                    List<int[]> found = answer.or(List.of());
                    if (inflightBlind) {
                        known.forget(); // the text was replaced meanwhile: the queued repaint searches it all
                        return;
                    }
                    known.set(source, needle, caseSensitive, found, end, found.size() >= MAX_MATCHES);
                    known.replay(changedSince);
                    // In the text as it is now: the matches still standing, the rest painted by the queued repaint.
                    List<int[]> current = found.size() >= MAX_MATCHES ? found : known.before(known.end());
                    apply(Ask.REPAINT, area, current, area.length(), area.selectionStart());
                });
    }

    private void apply(Ask ask, Target area, List<int[]> matches, int length, int selectionStart) {
        if (matches.isEmpty()) {
            show(area, matches, -1);
            return;
        }
        switch (ask) {
            case REFINE -> {
                int from = Math.min(anchor, length);
                int at = 0;
                for (int i = 0; i < matches.size(); i++) {
                    if (matches.get(i)[0] >= from) {
                        at = i;
                        break;
                    }
                }
                select(area, matches, at);
            }
            case NEXT -> {
                int at = 0;
                for (int i = 0; i < matches.size(); i++) {
                    if (matches.get(i)[0] > selectionStart) {
                        at = i;
                        break;
                    }
                }
                select(area, matches, at);
            }
            case PREVIOUS -> {
                int at = matches.size() - 1;
                for (int i = matches.size() - 1; i >= 0; i--) {
                    if (matches.get(i)[0] < selectionStart) {
                        at = i;
                        break;
                    }
                }
                select(area, matches, at);
            }
            case REPAINT -> {
                int at = -1;
                for (int i = 0; i < matches.size() && at < 0; i++) {
                    at = matches.get(i)[0] == activeStart ? i : -1;
                }
                if (at >= 0) {
                    show(area, matches, at); // the count grows with the output, the find staying on its match
                } else {
                    paint(area, matches, -1); // its match was trimmed away: the count stays until the next step
                }
            }
        }
    }

    private void select(Target area, List<int[]> matches, int at) {
        int[] match = matches.get(at);
        if (match[1] > area.length()) {
            paint(area, matches, -1); // the text was cut since it was searched: the repaint it queued follows
            return;
        }
        area.select(match[0], match[1]);
        activeStart = match[0];
        show(area, matches, at);
    }

    private void show(Target area, List<int[]> matches, int at) {
        if (at < 0) {
            activeStart = -1;
        }
        paint(area, matches, at);
        if (query.getText().isEmpty()) {
            count.setText("");
        } else if (matches.isEmpty()) {
            count.setText(tr("search.none"));
        } else {
            String total = matches.size() >= MAX_MATCHES ? MAX_MATCHES + "+" : Integer.toString(matches.size());
            count.setText(tr("find.count", at + 1, total));
        }
    }

    /** Every {@code [start, end)} of the query in {@code text}, at most {@link #MAX_MATCHES} of them. */
    List<int[]> matches(String text) {
        return matches(text, query.getText(), matchCase.isSelected());
    }

    /** As {@link #matches(String)} for a query given, on any thread. */
    static List<int[]> matches(@Nullable String text, String needle, boolean caseSensitive) {
        List<int[]> out = new ArrayList<>();
        if (needle.isEmpty() || text == null || text.isEmpty()) {
            return out;
        }
        // A quoted pattern rather than a lower-cased indexOf: case folding can change a string's length.
        int flags = caseSensitive ? 0 : Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE;
        Matcher m = Pattern.compile(Pattern.quote(needle), flags).matcher(text);
        while (m.find() && out.size() < MAX_MATCHES) {
            out.add(new int[] {m.start(), m.end()});
        }
        return out;
    }

    private static Button iconButton(Node graphic, String name) {
        Button button = new Button();
        button.setGraphic(graphic);
        Icons.name(button, name);
        button.setFocusTraversable(false);
        button.getStyleClass().addAll("button-icon", "flat", "find-bar-icon");
        return button;
    }
}

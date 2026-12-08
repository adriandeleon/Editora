package com.editora.ui;

import java.util.ArrayDeque;
import java.util.Collection;
import java.util.List;
import java.util.function.Supplier;

import javafx.application.Platform;
import javafx.beans.property.ReadOnlyBooleanProperty;
import javafx.beans.property.ReadOnlyBooleanWrapper;

import com.editora.logviewer.LogFilter;
import com.editora.logviewer.LogLevel;
import com.editora.logviewer.LogQuery;
import com.editora.logviewer.LogRecordFilter;
import org.fxmisc.richtext.CodeArea;
import org.fxmisc.richtext.model.PlainTextChange;
import org.fxmisc.richtext.model.StyleSpans;
import org.fxmisc.richtext.model.StyleSpansBuilder;
import org.jspecify.annotations.Nullable;
import org.reactfx.Subscription;

/**
 * Filters a console's output (Run, the Output tabs) the way the log viewer filters a log: a minimum level and a
 * pattern of records to show and one to hide ({@link LogControlBar}, {@link LogRecordFilter}), so a stack trace
 * stays with the ERROR line it belongs to. The console itself keeps every line; while a filter is set, a second
 * read-only area — {@link #view()} — shows the lines that pass, with their colours, and the panel shows it in the
 * console's place ({@link #filteringProperty()}).
 *
 * <p>The view keeps up as output arrives: only the lines added since the last pass are fed to the filter, once per
 * pulse however many drains came in. The oldest lines the console drops at its cap are dropped from the view
 * without filtering again; anything else that takes text out of the middle of what was already read (a cleared
 * console, the previous run's buffer swapped in) filters the whole console again. A line still being written — a
 * prompt, a {@code \r} progress bar — waits until its newline. Nothing listens to the console while no filter is
 * set, so an unfiltered console pays nothing.
 */
final class ConsoleFilter {

    private final Supplier<CodeArea> source;
    private final CodeArea view;
    private final LogControlBar bar;
    private final ReadOnlyBooleanWrapper filtering = new ReadOnlyBooleanWrapper(this, "filtering");

    private boolean open;
    private @Nullable LogLevel level;
    private LogQuery query = LogQuery.NONE;

    /** The console being watched, and the subscription to its changes; null while nothing is filtered. */
    private @Nullable CodeArea watched;

    private @Nullable Subscription watch;

    private LogRecordFilter filter = new LogRecordFilter(null, LogFilter.Patterns.NONE);
    /** Lines of the console dropped from its top since the filter last started over. */
    private int base;
    /** The console's lines already fed to the filter: {@code [0, consumed)}, in the console's current numbering. */
    private int consumed;
    /** For each line of the view, the console line it came from, counted from the start (base included). */
    private final ArrayDeque<Integer> shown = new ArrayDeque<>();

    private boolean rebuild;
    private boolean queued;

    /**
     * @param source the console shown when nothing is filtered (a supplier: the Output tab may show its previous
     *     run instead)
     * @param view the area the filtered lines go into, set up by the panel like its console
     * @param onLeave gives the keyboard back to the console (Escape in a pattern field)
     */
    ConsoleFilter(Supplier<CodeArea> source, CodeArea view, Runnable onLeave) {
        this.source = source;
        this.view = view;
        this.bar = new LogControlBar(following -> {}, this::setFilter, onLeave);
        bar.withoutFollow();
        bar.getStyleClass().add("console-filter-bar");
        bar.setVisible(false);
        bar.setManaged(false);
    }

    /** The bar of filter controls, for the panel to lay above its console. Hidden until {@link #open()}. */
    LogControlBar bar() {
        return bar;
    }

    /** The area that shows the lines that pass the filter. */
    CodeArea view() {
        return view;
    }

    /** True while a filter is set and the view stands in for the console. */
    ReadOnlyBooleanProperty filteringProperty() {
        return filtering.getReadOnlyProperty();
    }

    boolean isOpen() {
        return open;
    }

    /** Shows the bar and puts the keyboard in its pattern field; the filter it had last is set again. */
    void open() {
        open = true;
        bar.setVisible(true);
        bar.setManaged(true);
        bar.focusPattern();
        // A bar made visible in this pulse may have no skin yet to take the focus, and the command that opened it
        // gives its tool window the keyboard afterwards: ask again once both are done (RUN-16, typed text was lost).
        Platform.runLater(() -> {
            if (open) {
                bar.focusPattern();
            }
        });
        apply();
    }

    /** Hides the bar; the console shows all of its output again (the bar keeps what was typed). */
    void close() {
        open = false;
        bar.setVisible(false);
        bar.setManaged(false);
        apply();
    }

    /** Opens the bar, or closes it when it is open (the Filter toggle and its command). */
    void toggle() {
        if (open) {
            close();
        } else {
            open();
        }
    }

    /** The console to filter changed (the previous run shown, or the live console again): filters it afresh. */
    void sourceChanged() {
        if (filtering.get()) {
            unwatch();
            apply();
        }
    }

    /** What the bar asked for. */
    void setFilter(@Nullable LogLevel level, LogQuery query) {
        this.level = level;
        this.query = query.normalized();
        bar.showFilter(level, this.query); // a filter set from code shows in the bar too (no echo back)
        apply();
    }

    private void apply() {
        boolean on = open && (level != null || !query.isEmpty());
        if (!on) {
            unwatch();
            view.clear();
            shown.clear();
            bar.showState(false, 0, 0, false, false);
            filtering.set(false);
            return;
        }
        CodeArea console = source.get();
        if (watched != console) {
            unwatch();
            watched = console;
            watch = console.plainTextChanges().subscribe(this::changed);
        }
        rebuild = true;
        update();
        filtering.set(true);
    }

    private void unwatch() {
        if (watch != null) {
            watch.unsubscribe();
            watch = null;
        }
        watched = null;
    }

    /** A change to the watched console: what it means for the lines already read, then one pass per pulse. */
    private void changed(PlainTextChange change) {
        CodeArea console = watched;
        if (console == null || rebuild) {
            return;
        }
        String removed = change.getRemoved();
        if (!removed.isEmpty()) {
            if (console.getLength() == 0) {
                rebuild = true; // cleared: a new run, or Clear
            } else if (change.getPosition() == 0 && change.getInserted().isEmpty()) {
                trimTop(count(removed, '\n'));
            } else if (consumed > 0 && change.getPosition() < startOf(console, Math.min(consumed, lastLine(console)))) {
                rebuild = true; // text taken out of what was read: start over
            }
        }
        if (!queued) {
            queued = true;
            Platform.runLater(this::update);
        }
    }

    /** The console dropped its oldest {@code lines}: so does the view, without filtering again. */
    private void trimTop(int lines) {
        if (lines == 0) {
            return;
        }
        base += lines;
        consumed = Math.max(0, consumed - lines);
        int drop = 0;
        while (!shown.isEmpty() && shown.peekFirst() < base) {
            shown.pollFirst();
            drop++;
        }
        if (drop > 0) {
            view.deleteText(
                    0, drop >= view.getParagraphs().size() ? view.getLength() : view.getAbsolutePosition(drop, 0));
        }
    }

    /** Feeds the lines the console has completed since the last pass to the filter, and shows those that pass. */
    void update() {
        queued = false;
        CodeArea console = watched;
        if (console == null) {
            return;
        }
        if (rebuild) {
            rebuild = false;
            filter = new LogRecordFilter(level, LogFilter.compile(query));
            base = 0;
            consumed = 0;
            shown.clear();
            view.clear();
        }
        int last = lastLine(console); // the line after the last newline is still being written
        if (last <= consumed) {
            showState(console);
            return;
        }
        StringBuilder text = new StringBuilder();
        StyleSpansBuilder<Collection<String>> spans = new StyleSpansBuilder<>();
        for (int i = consumed; i < last; i++) {
            filter.accept(console.getParagraph(i).getText(), base + i, (line, index, lineLevel) -> {
                int at = index - base;
                if (at < 0) {
                    return; // held back, then dropped from the top before it could be kept
                }
                if (!line.isEmpty()) {
                    StyleSpans<Collection<String>> own = console.getStyleSpans(at);
                    if (own.length() == line.length()) {
                        spans.addAll(own);
                    } else {
                        spans.add(List.of(), line.length());
                    }
                }
                spans.add(List.of(), 1);
                text.append(line).append('\n');
                shown.addLast(index);
            });
        }
        consumed = last;
        if (!text.isEmpty()) {
            boolean follow = view.getCaretPosition() >= view.getLength();
            int start = view.getLength();
            view.appendText(text.toString());
            view.setStyleSpans(start, spans.create());
            if (follow) {
                view.moveTo(view.getLength());
                view.requestFollowCaret();
            }
        }
        showState(console);
    }

    private void showState(CodeArea console) {
        bar.showState(true, shown.size(), consumed, base > 0, filter.slow());
    }

    /** The index of the console's last line, the one not yet ended by a newline (empty when output ended in one). */
    private static int lastLine(CodeArea console) {
        return console.getParagraphs().size() - 1;
    }

    private static int startOf(CodeArea console, int line) {
        return console.getAbsolutePosition(line, 0);
    }

    private static int count(String s, char c) {
        int n = 0;
        for (int i = s.indexOf(c); i >= 0; i = s.indexOf(c, i + 1)) {
            n++;
        }
        return n;
    }
}

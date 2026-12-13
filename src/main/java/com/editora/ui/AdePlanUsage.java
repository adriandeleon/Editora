package com.editora.ui;

import java.time.Duration;
import java.time.Instant;
import java.time.InstantSource;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import javafx.animation.Animation;
import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.application.Platform;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressBar;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

import com.editora.agent.AcpAgentRegistry;
import com.editora.claudecli.ClaudePlanUsage;
import com.editora.editor.ControlNames;
import com.editora.editor.UiZoom;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * The plan usage limits at the foot of the ADE's sessions sidebar (docs/ade-plan-usage.md), as Claude Code Desktop
 * shows them: how much of the Claude plan's current session (5 hours) and week is used, and when each starts over.
 * Folded, a line under its name gives the session's and the week's share, over a bar for the window nearest its limit;
 * unfolded, a
 * row per window with its bar, share and reset, then when the figures were read and the account's extra usage. Past a
 * window's warning threshold the line turns amber, at the limit red, and the composers of Claude Code sessions say it
 * over the field ({@link #warning}). Hidden until a Claude Code CLI has answered once in this run ({@link ClaudePlanUsage}).
 *
 * <p>Folded or not is kept for the window's life only. A minute's tick keeps "resets in" and "updated" true while
 * figures are shown. FX thread, but for the store's listener, which hands each snapshot to the FX thread.
 */
final class AdePlanUsage {

    /** How often the relative times are written again. */
    static final javafx.util.Duration TICK = javafx.util.Duration.minutes(1);

    private final ClaudePlanUsage store;
    private final InstantSource clock;
    private final Warn warn;
    private final VBox view = new VBox();
    private final Button toggle = new Button();
    private final Label summary = new Label();
    private final Label chevron = new Label();
    private final ProgressBar headlineBar = new ProgressBar(0);
    private final VBox details = new VBox();
    private final Runnable unlisten;
    private final Timeline tick = new Timeline(new KeyFrame(TICK, e -> refresh()));
    private ClaudePlanUsage.@Nullable Snapshot shown;
    /** The session headers' rings (P9), one per header: filled with the footer, from the same figures. */
    private final List<AdeUsageRing> rings = new ArrayList<>();

    private boolean open;
    private boolean disposed;

    /** Where the composers' warning line goes. */
    @FunctionalInterface
    interface Warn {
        /** Says {@code text} ({@link #warning}; null: none), red when {@code refused} (at the limit). */
        void warn(@Nullable String text, boolean refused);
    }

    /**
     * Shows {@code store}'s figures, reading the time from {@code clock}; {@code warn} is told the composers' warning
     * line each time it may have changed.
     */
    AdePlanUsage(ClaudePlanUsage store, InstantSource clock, Warn warn) {
        this.store = store;
        this.clock = clock;
        this.warn = warn;
        view.getStyleClass().add("ade-plan-usage");
        view.managedProperty().bind(view.visibleProperty());
        view.setVisible(false);
        UiZoom.spacing(view, 4);

        Label name = new Label(tr("ade.planUsage.title"));
        name.getStyleClass().add("ade-plan-usage-name");
        summary.getStyleClass().add("ade-plan-usage-summary");
        // The figures have a line of their own: beside the name they did not fit the sidebar's 260 px. Narrower, they
        // end in "…" (the toggle's accessible text keeps them whole).
        summary.setMinWidth(0);
        chevron.getStyleClass().add("ade-plan-usage-chevron");
        HBox line = new HBox(chevron, name);
        line.setAlignment(Pos.CENTER_LEFT);
        UiZoom.spacing(line, 4);
        headlineBar.getStyleClass().add("ade-plan-usage-bar");
        headlineBar.setMaxWidth(Double.MAX_VALUE);
        headlineBar.setFocusTraversable(false);
        headlineBar.managedProperty().bind(headlineBar.visibleProperty());
        VBox face = new VBox(line, summary, headlineBar);
        UiZoom.spacing(face, 3);
        toggle.setGraphic(face);
        toggle.getStyleClass().addAll("flat", "ade-plan-usage-toggle");
        toggle.setMaxWidth(Double.MAX_VALUE);
        face.prefWidthProperty().bind(toggle.widthProperty().subtract(UiZoom.px(16)));
        toggle.setOnAction(e -> setOpen(!open));

        details.getStyleClass().add("ade-plan-usage-details");
        details.managedProperty().bind(details.visibleProperty());
        details.setVisible(false);
        UiZoom.spacing(details, 6);
        view.getChildren().addAll(toggle, details);

        tick.setCycleCount(Animation.INDEFINITE);
        unlisten = store.listen(s -> Platform.runLater(() -> {
            if (!disposed) {
                show(s);
            }
        }));
        ClaudePlanUsage.Snapshot known = store.latest();
        if (known != null) {
            show(known);
        } else {
            render();
        }
    }

    /** The footer: hidden until there are figures. */
    Region view() {
        return view;
    }

    /**
     * A ring for a session header (P9 of docs/ade-redesign-proposals-2026-12-12.md): the share of the window nearest
     * its limit, its tooltip every window's figure, kept up to date with this footer. The footer stays as it is.
     */
    AdeUsageRing ring() {
        AdeUsageRing ring = new AdeUsageRing();
        rings.add(ring);
        fill(ring, shown, clock.instant());
        return ring;
    }

    /** Fills {@code ring} from {@code s} (null or no window: no figures, hidden). */
    private void fill(AdeUsageRing ring, ClaudePlanUsage.@Nullable Snapshot s, Instant now) {
        if (s == null || s.windows().isEmpty()) {
            ring.set(0, null, null);
            return;
        }
        ClaudePlanUsage.Window headline = s.headline(now);
        ClaudePlanUsage.Window live = headline != null && !headline.resetBy(now) ? headline : null;
        String tone = null;
        if (live != null && live.rejected()) {
            tone = "plan-danger";
        } else if (live != null && live.warning()) {
            tone = "plan-warn";
        }
        ring.set(
                live != null ? live.used() : 0,
                tone,
                ringWords(s, now, ZoneId.systemDefault(), Locale.getDefault(Locale.Category.FORMAT)));
    }

    /**
     * The ring's tooltip: "Claude plan usage", then each window's name and figure on a line of its own ("Current
     * session: 34% used · resets in 2 h 13 min"). Pure.
     */
    static String ringWords(ClaudePlanUsage.Snapshot s, Instant now, ZoneId zone, Locale locale) {
        StringBuilder b = new StringBuilder(tr("ade.planUsage.title"));
        for (ClaudePlanUsage.Window w : s.windows()) {
            b.append('\n').append(title(w.id())).append(": ").append(figure(w, now, zone, locale));
        }
        return b.toString();
    }

    /** Whether the rows per window show (tests). */
    boolean isOpen() {
        return open;
    }

    /** Folds or unfolds the rows per window. */
    void setOpen(boolean open) {
        this.open = open;
        render();
    }

    /** Stops listening and ticking: the window closed. */
    void dispose() {
        disposed = true;
        unlisten.run();
        tick.stop();
    }

    /** The folded line's text and the rows' text as shown, one per line (tests). */
    String text() {
        if (!view.isVisible()) {
            return "";
        }
        StringBuilder b = new StringBuilder(summary.getText());
        for (var n : details.getChildren()) {
            if (n instanceof VBox row) {
                for (var c : row.getChildren()) {
                    if (c instanceof Label l) {
                        b.append('\n').append(l.getText());
                    }
                }
            } else if (n instanceof Label l) {
                b.append('\n').append(l.getText());
            }
        }
        return b.toString();
    }

    /** The toggle (tests, and the accessible name's check). */
    Button toggle() {
        return toggle;
    }

    private void show(ClaudePlanUsage.Snapshot s) {
        shown = s;
        if (tick.getStatus() != Animation.Status.RUNNING) {
            tick.play();
        }
        render();
    }

    private void refresh() {
        if (!disposed) {
            render();
        }
    }

    private void render() {
        ClaudePlanUsage.Snapshot s = shown;
        Instant now = clock.instant();
        for (AdeUsageRing ring : rings) {
            fill(ring, s, now);
        }
        view.setVisible(s != null && !s.windows().isEmpty());
        if (s == null || s.windows().isEmpty()) {
            warn.warn(null, false);
            return;
        }
        ZoneId zone = ZoneId.systemDefault();
        Locale locale = Locale.getDefault(Locale.Category.FORMAT);
        ClaudePlanUsage.Window headline = s.headline(now);
        summary.setText(summary(s, now));
        if (headline != null && !headline.resetBy(now)) {
            headlineBar.setVisible(true);
            headlineBar.setProgress(Math.min(1, headline.used()));
            tone(headlineBar, headline);
        } else {
            headlineBar.setVisible(false);
        }
        tone(view, headline != null && !headline.resetBy(now) ? headline : null);
        chevron.setText(open ? "▾" : "▸");
        String accessible = accessible(s, now, zone, locale);
        toggle.setAccessibleText(accessible);
        ControlNames.tip(toggle, open ? tr("ade.planUsage.hide") : tr("ade.planUsage.show"));

        details.setVisible(open);
        List<javafx.scene.Node> rows = new ArrayList<>();
        if (open) {
            for (ClaudePlanUsage.Window w : s.windows()) {
                rows.add(row(w, now, zone, locale));
            }
            Label updated = new Label(updated(s, now));
            updated.getStyleClass().add("ade-plan-usage-note");
            updated.setWrapText(true);
            rows.add(updated);
            String extra = extraUsage(s);
            if (extra != null) {
                Label overage = new Label(extra);
                overage.getStyleClass().add("ade-plan-usage-note");
                overage.setWrapText(true);
                rows.add(overage);
            }
        }
        details.getChildren().setAll(rows);
        warn.warn(
                warning(s, now, zone, locale),
                s.refused() || (headline != null && headline.rejected() && !headline.resetBy(now)));
    }

    private VBox row(ClaudePlanUsage.Window w, Instant now, ZoneId zone, Locale locale) {
        Label name = new Label(title(w.id()));
        name.getStyleClass().add("ade-plan-usage-window");
        ProgressBar bar = new ProgressBar(w.resetBy(now) ? 0 : Math.min(1, w.used()));
        bar.getStyleClass().add("ade-plan-usage-bar");
        bar.setMaxWidth(Double.MAX_VALUE);
        bar.setFocusTraversable(false);
        tone(bar, w.resetBy(now) ? null : w);
        Label figure = new Label(figure(w, now, zone, locale));
        figure.getStyleClass().add("ade-plan-usage-note");
        figure.setWrapText(true);
        VBox row = new VBox(name, bar, figure);
        UiZoom.spacing(row, 2);
        row.setAccessibleText(name.getText() + ": " + figure.getText());
        return row;
    }

    /** Marks {@code node} amber past a warning threshold, red at the limit (ACC-05: the text says it too). */
    private static void tone(javafx.scene.Node node, ClaudePlanUsage.@Nullable Window w) {
        node.getStyleClass().removeAll("plan-warn", "plan-danger");
        if (w != null && w.rejected()) {
            node.getStyleClass().add("plan-danger");
        } else if (w != null && w.warning()) {
            node.getStyleClass().add("plan-warn");
        }
    }

    /** A window's name, as Claude Code's {@code /usage} writes it ("Current session"). Pure. */
    static String title(String id) {
        return switch (id) {
            case ClaudePlanUsage.FIVE_HOUR -> tr("ade.planUsage.window.session");
            case ClaudePlanUsage.SEVEN_DAY -> tr("ade.planUsage.window.week");
            case "seven_day_opus" -> tr("ade.planUsage.window.weekModel", "Opus");
            case "seven_day_sonnet" -> tr("ade.planUsage.window.weekModel", "Sonnet");
            case "seven_day_overage_included" -> tr("ade.planUsage.window.weekModel", "Fable");
            default -> tr("ade.planUsage.window.other", id);
        };
    }

    /** A window's short name for the folded line ("Session", "Week"), else its {@link #title}. Pure. */
    static String shortTitle(String id) {
        return switch (id) {
            case ClaudePlanUsage.FIVE_HOUR -> tr("ade.planUsage.short.session");
            case ClaudePlanUsage.SEVEN_DAY -> tr("ade.planUsage.short.week");
            default -> title(id);
        };
    }

    /** A share as a whole percent ("59%"); past the cap it says so ("104%"). Pure. */
    static String percent(double used) {
        return tr("ade.context.percent", Math.round(100 * used));
    }

    /**
     * The folded line: the session's and the week's share ("Session 34% · Week 59%"), or the window nearest its limit
     * when the account has neither. A window already reset reads "—". Pure.
     */
    static String summary(ClaudePlanUsage.Snapshot s, Instant now) {
        List<String> parts = new ArrayList<>();
        for (String id : List.of(ClaudePlanUsage.FIVE_HOUR, ClaudePlanUsage.SEVEN_DAY)) {
            ClaudePlanUsage.Window w = s.window(id);
            if (w != null) {
                parts.add(tr("ade.planUsage.share", shortTitle(id), share(w, now)));
            }
        }
        if (parts.isEmpty()) {
            ClaudePlanUsage.Window w = s.headline(now);
            if (w != null) {
                parts.add(tr("ade.planUsage.share", shortTitle(w.id()), share(w, now)));
            }
        }
        return String.join(" · ", parts);
    }

    private static String share(ClaudePlanUsage.Window w, Instant now) {
        return w.resetBy(now) ? "—" : percent(w.used());
    }

    /**
     * A window's line under its bar: "34% used · resets in 2 h 13 min", "Limit reached · resets Thu 10:00", or, once
     * its reset time has passed, that it started over and the next answer brings its figure. Pure.
     */
    static String figure(ClaudePlanUsage.Window w, Instant now, ZoneId zone, Locale locale) {
        Instant at = w.resetsAt();
        if (at != null && w.resetBy(now)) {
            return tr("ade.planUsage.wasReset", resetTime(at, now, zone, locale));
        }
        String used = w.rejected() ? tr("ade.planUsage.reached") : tr("ade.planUsage.used", percent(w.used()));
        return at == null ? used : used + " · " + resets(at, now, zone, locale);
    }

    /**
     * When a window starts over, as Claude Code says it: within a day "resets in 2 h 13 min" (or "in 45 min"),
     * further off the weekday and time ("resets Thu 10:00"). Pure.
     */
    static String resets(Instant at, Instant now, ZoneId zone, Locale locale) {
        Duration left = Duration.between(now, at);
        if (left.isNegative() || left.isZero()) {
            return tr("ade.planUsage.resetsOn", resetTime(at, now, zone, locale));
        }
        long minutes = Math.max(1, (left.toSeconds() + 59) / 60);
        if (minutes < 60) {
            return tr("ade.planUsage.resetsInMinutes", minutes);
        }
        if (left.compareTo(Duration.ofHours(24)) < 0) {
            return tr("ade.planUsage.resetsInHours", minutes / 60, minutes % 60);
        }
        return tr("ade.planUsage.resetsOn", resetTime(at, now, zone, locale));
    }

    /** {@code at} as the locale writes a weekday and a short time ("Thu 10:00"); the time alone on {@code now}'s day. */
    static String resetTime(Instant at, Instant now, ZoneId zone, Locale locale) {
        var time = at.atZone(zone);
        String clock = DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT)
                .withLocale(locale)
                .format(time);
        if (time.toLocalDate().equals(now.atZone(zone).toLocalDate())) {
            return clock;
        }
        return tr(
                "ade.planUsage.dayTime",
                DateTimeFormatter.ofPattern("EEE", locale).format(time),
                clock);
    }

    /** "Updated 3 minutes ago, from Claude Code's answers". Pure. */
    static String updated(ClaudePlanUsage.Snapshot s, Instant now) {
        return tr(
                "ade.planUsage.updated",
                AgentCoordinator.relativeTimeLabel(s.observedAt().getEpochSecond(), now.getEpochSecond()));
    }

    /** The account's extra usage, or null when the CLI said nothing of it. Pure. */
    static @Nullable String extraUsage(ClaudePlanUsage.Snapshot s) {
        if (s.usingOverage()) {
            return tr("ade.planUsage.extra.inUse");
        }
        return switch (s.overageStatus()) {
            case "allowed", "allowed_warning" -> tr("ade.planUsage.extra.on");
            case "rejected" -> tr("ade.planUsage.extra.off");
            default -> null;
        };
    }

    /**
     * The composers' line, or null. It names whose limit it is, as Claude's own words do, so it does not read as the
     * ADE session's (C16): at the limit "Claude plan: 5-hour limit reached · resets in 1 h 5 min"; past a warning
     * threshold "Claude plan: 91% of the weekly limit used · resets Thu 10:00". Pure.
     */
    static @Nullable String warning(ClaudePlanUsage.Snapshot s, Instant now, ZoneId zone, Locale locale) {
        ClaudePlanUsage.Window w = s.headline(now);
        if (w == null || w.resetBy(now) || !w.warning()) {
            return null;
        }
        Instant at = w.resetsAt();
        String when = at == null ? "" : " · " + resets(at, now, zone, locale);
        if (w.rejected() || s.refused()) {
            return tr("ade.planUsage.warn.reached", limitName(w.id())) + when;
        }
        return tr("ade.planUsage.warn.near", limitName(w.id()), percent(w.used())) + when;
    }

    /**
     * A window as a limit, for the composers' line: "5-hour limit", "weekly limit", "weekly Opus limit"; another
     * window by its {@link #title}. Pure.
     */
    static String limitName(String id) {
        return switch (id) {
            case ClaudePlanUsage.FIVE_HOUR -> tr("ade.planUsage.limit.fiveHour");
            case ClaudePlanUsage.SEVEN_DAY -> tr("ade.planUsage.limit.week");
            case "seven_day_opus" -> tr("ade.planUsage.limit.weekModel", "Opus");
            case "seven_day_sonnet" -> tr("ade.planUsage.limit.weekModel", "Sonnet");
            case "seven_day_overage_included" -> tr("ade.planUsage.limit.weekModel", "Fable");
            default -> title(id);
        };
    }

    /**
     * Whether {@code agent} bills the Claude plan, so the plan's limits concern a session that runs it (C16): Claude
     * Code, over ACP or as the CLI. Pure.
     */
    static boolean billsClaudePlan(AcpAgentRegistry.AgentDef agent) {
        return agent == AcpAgentRegistry.AgentDef.CLAUDE || agent == AcpAgentRegistry.AgentDef.CLAUDE_CLI;
    }

    /** What a screen reader says for the toggle: each window's name and figure, and whether the rows show. */
    private String accessible(ClaudePlanUsage.Snapshot s, Instant now, ZoneId zone, Locale locale) {
        List<String> parts = new ArrayList<>();
        parts.add(tr("ade.planUsage.title"));
        for (ClaudePlanUsage.Window w : s.windows()) {
            parts.add(title(w.id()) + ": " + figure(w, now, zone, locale));
        }
        parts.add(open ? tr("ade.planUsage.hide") : tr("ade.planUsage.show"));
        return String.join(". ", parts);
    }
}

package com.editora.ui;

import java.util.Locale;

import com.editora.github.ChecksParser;
import com.editora.github.Forge;
import com.editora.github.PrViewParser;
import com.editora.session.SessionRecord;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * What a chat row's state glyph says (docs/ade-sessions.md, "The sidebar's rows"): its pull request's state, as the
 * window last read it, and a dot for what the chat is doing, whether it is unread, done or idle; {@link #leadOf} picks
 * the one the row leads with. Each state has a shape of its own as well as a colour, a tooltip and words in the row's
 * accessible text (ACC-05). Pure.
 */
final class AdeRowMarks {

    private AdeRowMarks() {}

    /** A pull request's state as the row draws it; {@link #UNKNOWN}: the record names one this window has not read. */
    enum PrState {
        OPEN,
        DRAFT,
        MERGED,
        CLOSED,
        UNKNOWN;

        /** The style class that colours the icon. */
        String styleClass() {
            return "ade-pr-" + name().toLowerCase(Locale.ROOT);
        }

        /** The state as the tooltip says it: "open", "merged". */
        String word() {
            return tr("ade.sessions.pr." + name().toLowerCase(Locale.ROOT));
        }
    }

    /** The pull request's checks, rolled up: failing wins over pending, pending over passing. */
    enum Checks {
        NONE,
        PASSING,
        FAILING,
        PENDING;

        static Checks of(ChecksParser.ChecksSummary s) {
            if (s.fail() > 0) {
                return FAILING;
            }
            if (s.pending() > 0) {
                return PENDING;
            }
            return s.pass() > 0 ? PASSING : NONE;
        }
    }

    /**
     * A chat's pull request as its row shows it: {@code state}, {@code number}, the {@code forge} it is on (for "#12"
     * or "!12") and its {@code checks} when read.
     */
    record Pr(PrState state, int number, @Nullable Forge forge, Checks checks) {

        /** "PR #12 · open · checks passing". */
        String tooltip() {
            String head = tr("ade.sessions.pr.tooltip", AdePr.mark(forge, number), state.word());
            return checks == Checks.NONE
                    ? head
                    : tr(
                            "ade.pr.banner.checks",
                            head,
                            tr("ade.sessions.pr.checks." + checks.name().toLowerCase(Locale.ROOT)));
        }
    }

    /** The state of {@code pr} as its icon draws it. */
    static PrState stateOf(PrViewParser.PrDetail pr) {
        String s = pr.state() == null ? "" : pr.state().strip().toUpperCase(Locale.ROOT);
        return switch (s) {
            case "MERGED" -> PrState.MERGED;
            case "CLOSED" -> PrState.CLOSED;
            case "DRAFT" -> PrState.DRAFT;
            default -> pr.draft() ? PrState.DRAFT : PrState.OPEN;
        };
    }

    /**
     * The row's pull request for what the window's watch read ({@link AdePrWatch}): null when the chat's branch has
     * none.
     */
    static @Nullable Pr of(AdePrWatch.Snapshot s) {
        PrViewParser.PrDetail pr = s.status().pr();
        if (pr == null || pr.number() <= 0) {
            return null;
        }
        return new Pr(stateOf(pr), pr.number(), s.forge(), Checks.of(s.status().summary()));
    }

    /** A pull request the record names but no watch of this window has read: its state is not known. */
    static Pr unread(SessionRecord r) {
        return new Pr(PrState.UNKNOWN, r.prNumber(), forge(r.forge()), Checks.NONE);
    }

    /** The forge {@code id} names ({@code github}, {@code gitlab}); null for none or an unknown one. */
    static @Nullable Forge forge(@Nullable String id) {
        if (id != null) {
            for (Forge f : Forge.values()) {
                if (f.id().equals(id)) {
                    return f;
                }
            }
        }
        return null;
    }

    /**
     * Auto-fix on the row (docs/ade-autofix.md, "The sidebar row"): a small wrench on the pull request's icon, plain
     * while it watches, in a ring while an Auto-fix turn runs, struck through when it paused or stopped by itself.
     */
    enum Autofix {
        NONE,
        ON,
        FIXING,
        PAUSED,
        STOPPED;

        /**
         * Chat {@code r}'s mark with its switch {@code on} or off as the window has it now, which the record catches up
         * with only after the catalog's write; the record says the rest (paused, or why it stopped). {@code fixing}:
         * an Auto-fix turn of it runs now.
         */
        static Autofix of(SessionRecord r, boolean on, boolean fixing) {
            com.editora.session.AutofixRecord a = r.autofix();
            if (!on) {
                return a != null
                                && !a.on()
                                && a.state() == com.editora.session.AutofixRecord.State.STOPPED
                                && !a.reason().isEmpty()
                        ? STOPPED
                        : NONE; // turned off by the user: nothing to say
            }
            if (fixing) {
                return FIXING;
            }
            return a != null && a.state() == com.editora.session.AutofixRecord.State.PAUSED ? PAUSED : ON;
        }

        /** The style class that draws it. */
        String styleClass() {
            return "ade-autofix-" + name().toLowerCase(Locale.ROOT);
        }

        /** What the row's tooltip and accessible text add; {@code ""} for none. */
        String words() {
            return this == NONE ? "" : tr("ade.autofix.row." + name().toLowerCase(Locale.ROOT));
        }
    }

    /** The state glyph's dot: what the chat is doing, else whether it is unread, done or idle. */
    enum Dot {
        /** Nothing drawn (a row not drawn yet). */
        NONE,
        /** A turn ended that you have not looked at: a filled dot. */
        UNREAD,
        /** A turn runs: an open ring, as a spinner draws it; it does not turn, it pulses on the window's clock (P11). */
        WORKING,
        /** The chat waits on your answer: "!" in an amber dot. */
        NEEDS_YOU,
        /** The turn failed: "×" in a red dot. */
        FAILED,
        /** The last turn ended and you have seen it: a muted check (green means only "verified", ICON-18). */
        DONE,
        /** No turn has run, or it was stopped: a hollow dot. */
        IDLE;

        /** The style class that draws it. */
        String styleClass() {
            return "ade-dot-" + name().toLowerCase(Locale.ROOT).replace('_', '-');
        }

        /** The glyph inside the dot: its shape, so the state is not colour alone (ACC-05). */
        String glyph() {
            return switch (this) {
                case NEEDS_YOU -> "!";
                case FAILED -> "×";
                case DONE -> "✓";
                default -> "";
            };
        }

        /** What its tooltip says; {@code ""} for none. */
        String tooltip() {
            return this == NONE ? "" : tr("ade.sessions.dot." + name().toLowerCase(Locale.ROOT));
        }

        /** Whether the dot says what the chat does now, ahead of its pull request: waiting on you, failed, working. */
        boolean urgent() {
            return this == NEEDS_YOU || this == FAILED || this == WORKING;
        }
    }

    /**
     * The dot for a chat in {@code status} ({@code unread}: a turn ended you have not seen): waiting on you, failed or
     * working as the status says; else unread, which the bold title says too; else done or idle.
     */
    static Dot dotOf(SessionRecord.Status status, boolean unread) {
        return switch (status) {
            case NEEDS_YOU -> Dot.NEEDS_YOU;
            case FAILED -> Dot.FAILED;
            case WORKING -> Dot.WORKING;
            case DONE -> unread ? Dot.UNREAD : Dot.DONE;
            case IDLE -> unread ? Dot.UNREAD : Dot.IDLE;
        };
    }

    /**
     * The one glyph a row leads with (P6 of docs/ade-redesign-proposals-2026-12-12.md): the most important state wins,
     * in this order. Waiting on you, failed and working say what the chat needs or does now; then its pull request,
     * failing checks first, then ready to merge, then its state (open, draft, merged, closed, not read yet); then unread,
     * done, idle.
     */
    enum Lead {
        NEEDS_YOU,
        FAILED,
        WORKING,
        CHECKS_FAILING,
        READY,
        PR,
        UNREAD,
        DONE,
        IDLE,
        NONE;

        /** Whether the pull request's glyph (a button that shows the PR pane) draws this lead, not the dot. */
        boolean pullRequest() {
            return this == CHECKS_FAILING || this == READY || this == PR;
        }
    }

    /**
     * The glyph a row leads with for {@code dot} (its status, see {@link #dotOf}), its pull request {@code pull} (null:
     * none) and whether it is {@code ready} to merge. Pure.
     */
    static Lead leadOf(Dot dot, @Nullable Pr pull, boolean ready) {
        if (dot.urgent()) {
            return dot == Dot.NEEDS_YOU ? Lead.NEEDS_YOU : dot == Dot.FAILED ? Lead.FAILED : Lead.WORKING;
        }
        if (pull != null
                && pull.checks() == Checks.FAILING
                && pull.state() != PrState.MERGED
                && pull.state() != PrState.CLOSED) {
            return Lead.CHECKS_FAILING;
        }
        if (ready) {
            return Lead.READY;
        }
        if (pull != null) {
            return Lead.PR;
        }
        return switch (dot) {
            case UNREAD -> Lead.UNREAD;
            case DONE -> Lead.DONE;
            case IDLE -> Lead.IDLE;
            default -> Lead.NONE;
        };
    }
}

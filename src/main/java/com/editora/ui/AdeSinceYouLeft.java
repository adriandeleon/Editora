package com.editora.ui;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import javafx.geometry.Pos;
import javafx.scene.AccessibleRole;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;

import com.editora.editor.ControlNames;
import com.editora.editor.UiZoom;
import com.editora.session.TranscriptEvent;
import com.editora.session.TurnEvidence;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * The "Since you left" line (docs/ade-harness-wants.md, H12; docs/ade-sessions.md): a session shown again after it
 * changed while another was shown says, in one line over its transcript, how many turns ended, how many files they
 * changed, the newest turn's evidence chip (H6) and what waits on you. Where the chat was when it was left is kept on
 * the chat ({@link AdeChat#awayTurn}); the summary is worked out once, as it is shown again. FX thread for the strip.
 */
final class AdeSinceYouLeft {

    /** The style class of the strip, over the transcript. */
    static final String STYLE = "ade-since-you-left";

    private AdeSinceYouLeft() {}

    /** What waits on you as the session is shown again, at most one, the most pressing first. */
    enum Waiting {
        NONE,
        /** A permission or a question waits for your answer. */
        ANSWER,
        /** A plan waits for your approval. */
        PLAN,
        /** The running turn looks stuck (H7). */
        STUCK,
        /** The newest turn failed. */
        FAILED
    }

    /**
     * What changed while the session was not shown: {@code ended} turns ended, {@code files} distinct files changed by
     * them (a turn whose files are still being read counted by its summary's file count), {@code evidence} the newest
     * finished turn's chip (null for none), {@code working} a turn still runs, and what {@code waiting}.
     */
    record Summary(int ended, int files, TurnEvidence.@Nullable Verdict evidence, boolean working, Waiting waiting) {

        /** Whether there is anything to say: a turn ended or started, or something waits on you. */
        boolean worthSaying() {
            return ended > 0 || working || waiting != Waiting.NONE;
        }
    }

    /**
     * Pure: what changed in a transcript of {@code entries} (oldest first) since it was left at prompt turn
     * {@code awayTurn}, {@code awayBusy} when that turn still ran. {@code turn} is the transcript's turn now and
     * {@code busy} whether it runs; {@code reply} its newest reply; {@code waiting} what waits on you now. Null when it
     * was never left (an {@code awayTurn} below 0) or nothing happened since.
     */
    static @Nullable Summary since(
            List<TranscriptEvent> entries,
            int awayTurn,
            boolean awayBusy,
            int turn,
            boolean busy,
            @Nullable String reply,
            Waiting waiting) {
        if (awayTurn < 0) {
            return null;
        }
        // The first turn that could end after you left: the one running then, else the next.
        int first = awayBusy ? awayTurn : awayTurn + 1;
        int lastEnded = busy ? turn - 1 : turn;
        int ended = Math.max(0, lastEnded - first + 1);
        boolean started = turn > awayTurn;
        Set<Path> files = new LinkedHashSet<>();
        // A turn's summary goes in as it ends, its per-file TurnFiles only once the files were read off the FX
        // thread: a chat shown again in between counts that turn by its summary's file count.
        Map<Long, Integer> unread = new HashMap<>();
        boolean in = false;
        for (TranscriptEvent e : entries) {
            if (e instanceof TranscriptEvent.UserPrompt p && !p.duringTurn()) {
                in = p.turn() >= first;
            } else if (in && e instanceof TranscriptEvent.TurnSummary t) {
                unread.put(t.id(), t.fileCount());
            } else if (in && e instanceof TranscriptEvent.TurnFiles t) {
                unread.remove(t.summaryId());
                for (TranscriptEvent.FileChange f : t.files()) {
                    files.add(f.file());
                }
            }
        }
        int fileCount = files.size();
        for (int n : unread.values()) {
            fileCount += n;
        }
        TurnEvidence.Verdict evidence = ended > 0 && !busy ? AdeTurnEvidence.latest(entries, reply) : null;
        Summary s = new Summary(ended, fileCount, evidence, busy && started, waiting);
        return s.worthSaying() ? s : null;
    }

    /** The line's words: "Since you left: 2 turns ended · 5 files changed · ○ Not verified · Waits for your answer". */
    static String text(Summary s) {
        List<String> parts = new ArrayList<>(5);
        if (s.ended() > 0) {
            parts.add(tr("ade.since.turns", s.ended()));
        }
        if (s.files() > 0) {
            parts.add(tr("ade.since.files", s.files()));
        }
        TurnEvidence.Verdict v = s.evidence();
        if (v != null) {
            parts.add(AdeTurnEvidence.glyph(v) + " " + AdeTurnEvidence.text(v));
        }
        if (s.working()) {
            parts.add(tr("ade.since.working"));
        }
        switch (s.waiting()) {
            case ANSWER -> parts.add(tr("ade.since.answer"));
            case PLAN -> parts.add(tr("ade.since.plan"));
            case STUCK -> parts.add(tr("ade.since.stuck"));
            case FAILED -> parts.add(tr("ade.since.failed"));
            case NONE -> {}
        }
        return tr("ade.since.line", String.join(" · ", parts));
    }

    /** The strip: the line, and a × that takes it away ({@code dismiss}). */
    static HBox strip(Summary s, Runnable dismiss) {
        String said = text(s);
        Label line = new Label(said);
        line.getStyleClass().add("ade-since-text");
        line.setWrapText(true);
        line.setMinWidth(0);
        HBox.setHgrow(line, Priority.ALWAYS);
        Button close = new Button("×");
        close.getStyleClass().addAll("flat", "ade-since-close");
        close.setMinWidth(Region.USE_PREF_SIZE);
        ControlNames.tip(close, tr("ade.since.dismiss"));
        close.setAccessibleText(tr("ade.since.dismiss"));
        close.setOnAction(e -> dismiss.run());
        HBox strip = UiZoom.spacing(new HBox(line, close), 8);
        strip.setAlignment(Pos.CENTER_LEFT);
        strip.getStyleClass().add(STYLE);
        strip.setAccessibleRole(AccessibleRole.TEXT);
        strip.setAccessibleText(said);
        return strip;
    }
}

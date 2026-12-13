package com.editora.ui;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import com.editora.config.AdeWindowState;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * The recap's question and buttons for an ADE chat (UX comparison item 8, M5; docs/ade-transcript.md, "Recap
 * buttons"): the {@link AdeTurnCards.Asker} the ADE sets on each chat's wrap-up card.
 *
 * <p>Where they come from, in order:
 *
 * <ol>
 *   <li><b>The agent's offer.</b> The agent may end its last reply with one HTML comment, which the transcript does
 *       not show: {@code <!-- editora:ask {"question": "…", "buttons": [{"label": "…", "reply": "…"},
 *       {"label": "…", "command": "tool.adeDiff"}]} -->}. Its question is the recap's question; its first two
 *       buttons are the recap's buttons.
 *   <li><b>Editora's own recap</b> ({@link AdeTurnCards#WRAP_UP}): Review and Undo when the turn changed files, when
 *       the agent offered no buttons.
 * </ol>
 *
 * <p>A <em>reply</em> button sends its text as the chat's next prompt ({@code reply}, else its label). A
 * <em>command</em> button runs the named ADE command only when it is on {@link #ALLOWED}: commands that show a side
 * pane, and the {@link #ACTIONS}, each of which opens the same flow as its menu entry, one that asks first (Commit…,
 * Open PR…, Merge into Base…), drafts a prompt it does not send (Fix Checks), or offers Undo (Archive). An action's
 * button is labelled with Editora's own name for it, never the agent's, so a button cannot say one thing and do
 * another; one that cannot act now is grayed, its tooltip saying why, and pressing it says why instead of running (gap
 * G3 of docs/ade-ccd-gaps-2026-12-11.md, decision 2). Anything else the agent names is shown as text and never run.
 * The agent's text is never trusted further than that: labels and replies are cut to {@link #MAX_LABEL} and
 * {@link #MAX_REPLY} characters.
 */
final class AdeRecapAsker implements AdeTurnCards.Asker {

    /** The comment's marker. */
    static final String MARK = "editora:ask";

    /**
     * The commands a recap button may run: the side panes' show commands ({@code tool.adeDiff} for Open Diff,
     * {@code tool.adePr} for Open PR, {@code tool.adeRunTest} for the Run / Test pane, …). Each only shows a pane.
     */
    static final Set<String> PANES =
            AdeWindowState.PANES.stream().map(AdeWindow::paneCommand).collect(Collectors.toUnmodifiableSet());

    /**
     * The window's actions a recap button may open, by their real command ids: Commit…, Open PR…, Merge into Base…,
     * Fix Checks, Archive and New Side Session… Each runs the command its menu entry runs, which asks first.
     */
    static final Set<String> ACTIONS = Set.of(
            AdeSessions.COMMIT,
            AdeSessions.OPEN_PR,
            AdeSessions.MERGE,
            AdeSessions.FIX_CHECKS,
            AdeSessions.ARCHIVE_SESSION,
            AdeSessions.NEW_SIDE_SESSION);

    /** Every command a recap button may run: {@link #PANES} and {@link #ACTIONS}. */
    static final Set<String> ALLOWED =
            java.util.stream.Stream.concat(PANES.stream(), ACTIONS.stream()).collect(Collectors.toUnmodifiableSet());

    /** Most characters of the reply searched for the offer: it must end the reply. */
    static final int TAIL = 4_000;

    static final int MAX_QUESTION = 200;
    static final int MAX_LABEL = 40;
    static final int MAX_REPLY = 2_000;

    private static final ObjectMapper JSON = new ObjectMapper();

    /** One button the agent offered: a reply to send, or a command to run. */
    record Button(
            String label, @Nullable String reply, @Nullable String command) {}

    /** What the agent offered: a question (null for none) and its buttons, at most two. */
    record Offer(@Nullable String question, List<Button> buttons) {
        static final Offer NONE = new Offer(null, List.of());
    }

    /** What the buttons act on: the chat. FX thread. */
    interface Host {
        /** The agent's last reply of the turn, or null. */
        @Nullable
        String lastReply();

        /** Sends {@code text} as the chat's next prompt (now, or when a turn that runs ends). */
        void reply(String text);

        /** Runs allowed command {@code id}; false when the window has no such command. */
        boolean run(String id);

        /** Why allowed command {@code id} cannot act on this chat now, or null: its button is grayed with it. */
        default @Nullable String unavailable(String id) {
            return null;
        }

        /** Says {@code text} in the window's echo area: why a grayed button did nothing. */
        default void say(String text) {}
    }

    private final Host host;
    /** Puts a text in the chat's composer, for Enter to send (decision 7 of the 2026-12-11 UI/UX review). */
    private final java.util.function.Consumer<String> draft;

    /** Buttons whose text is not their label send it as they did before decision 7 (tests of the sending path). */
    AdeRecapAsker(Host host) {
        this(host, host::reply);
    }

    /**
     * Buttons of {@code host}'s chat; a reply that differs from its button's label goes to {@code draft} (the composer,
     * for Enter) instead of being sent (ADE UI/UX review 2026-12-11, C22, decision 7).
     */
    AdeRecapAsker(Host host, java.util.function.Consumer<String> draft) {
        this.host = host;
        this.draft = draft;
    }

    @Override
    public AdeTurnCards.Ask ask(AdeTurnCards.Recap recap) {
        Offer offer = parse(host.lastReply());
        if (offer.buttons().isEmpty()) {
            AdeTurnCards.Ask own = AdeTurnCards.WRAP_UP.ask(recap);
            return offer.question() == null ? own : new AdeTurnCards.Ask(offer.question(), own.actions());
        }
        List<AdeTurnCards.Action> actions = new ArrayList<>();
        for (Button b : offer.buttons()) {
            actions.add(action(b));
        }
        return new AdeTurnCards.Ask(offer.question(), actions);
    }

    /**
     * The button as the wrap-up card draws it: a reply, an allowed command, or text. Its tooltip says what it sends; a
     * reply that is its label is sent at once, one that differs (up to {@link #MAX_REPLY} characters the agent wrote)
     * goes into the composer, where it is read before Enter sends it (C22, decision 7).
     */
    AdeTurnCards.Action action(Button b) {
        String command = b.command();
        if (command == null) {
            String given = b.reply();
            String reply = given == null ? b.label() : given;
            if (sendsLabel(b.label(), reply)) {
                return new AdeTurnCards.Action(b.label(), () -> host.reply(reply), tr("ade.recap.replyHelp", reply));
            }
            return new AdeTurnCards.Action(b.label(), () -> draft.accept(reply), tr("ade.recap.draftHelp", reply));
        }
        if (!ALLOWED.contains(command)) {
            return AdeTurnCards.Action.text(b.label(), tr("ade.recap.notRun", command));
        }
        if (!ACTIONS.contains(command)) {
            return new AdeTurnCards.Action(
                    b.label(), () -> host.run(command), tr("ade.recap.commandHelp", tr("command." + command)));
        }
        String label = actionLabel(command);
        Runnable run = () -> {
            String why = host.unavailable(command);
            if (why != null) {
                host.say(why); // pressed while grayed (a key, or the recap command): says why, runs nothing
            } else {
                host.run(command);
            }
        };
        return new AdeTurnCards.Action(label, run, tr("ade.recap.help." + command), () -> host.unavailable(command));
    }

    /** Editora's own name for action {@code command} on a recap button: what its menu entry says. */
    static String actionLabel(String command) {
        return switch (command) {
            case AdeSessions.COMMIT -> tr("ade.header.commit");
            case AdeSessions.OPEN_PR -> tr("ade.pr.openPr");
            case AdeSessions.MERGE -> tr("ade.recap.action.merge");
            case AdeSessions.FIX_CHECKS -> tr("ade.header.fixChecks");
            case AdeSessions.ARCHIVE_SESSION -> tr("ade.recap.action.archive");
            case AdeSessions.NEW_SIDE_SESSION -> tr("ade.session.newSideSession");
            default -> throw new IllegalArgumentException(command);
        };
    }

    /** Whether a reply button sends what its label says: its text is the label, but for case and spaces. Pure. */
    static boolean sendsLabel(String label, String reply) {
        return label.strip()
                .replaceAll("\\s+", " ")
                .equalsIgnoreCase(reply.strip().replaceAll("\\s+", " "));
    }

    /**
     * The offer that ends {@code reply}: the last {@code <!-- editora:ask … -->} comment, when nothing but white space
     * follows it. {@link Offer#NONE} for none, or for one that is not well formed. Pure.
     */
    static Offer parse(@Nullable String reply) {
        if (reply == null) {
            return Offer.NONE;
        }
        String tail = reply.length() > TAIL ? reply.substring(reply.length() - TAIL) : reply;
        String trimmed = tail.stripTrailing();
        if (!trimmed.endsWith("-->")) {
            return Offer.NONE;
        }
        int open = trimmed.lastIndexOf("<!--");
        if (open < 0) {
            return Offer.NONE;
        }
        String body = trimmed.substring(open + 4, trimmed.length() - 3).strip();
        if (!body.startsWith(MARK)) {
            return Offer.NONE;
        }
        JsonNode root;
        try {
            root = JSON.readTree(body.substring(MARK.length()).strip());
        } catch (Exception malformed) {
            return Offer.NONE;
        }
        if (root == null || !root.isObject()) {
            return Offer.NONE;
        }
        String question = text(root.get("question"), MAX_QUESTION);
        List<Button> buttons = new ArrayList<>();
        JsonNode list = root.get("buttons");
        if (list != null && list.isArray()) {
            for (JsonNode n : list) {
                if (buttons.size() == 2) {
                    break; // the recap offers at most two
                }
                String label = text(n.get("label"), MAX_LABEL);
                if (label == null) {
                    continue;
                }
                String command = text(n.get("command"), MAX_LABEL * 2);
                String replyText = command == null ? text(n.get("reply"), MAX_REPLY) : null;
                buttons.add(new Button(label, replyText, command));
            }
        }
        return new Offer(question, buttons);
    }

    /** {@code n}'s text, cut to {@code max} characters and on one line; null when it is not a non-blank string. */
    private static @Nullable String text(@Nullable JsonNode n, int max) {
        if (n == null || !n.isTextual()) {
            return null;
        }
        String s = n.asText().replaceAll("\\s+", " ").strip();
        if (s.isEmpty()) {
            return null;
        }
        return s.length() > max ? s.substring(0, max - 1) + "…" : s;
    }
}

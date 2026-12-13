package com.editora.ui;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.LongSupplier;
import java.util.function.UnaryOperator;

import com.editora.session.SessionCatalog;
import com.editora.session.SessionExtras;
import com.editora.session.SessionRecord;
import com.editora.session.TranscriptEvent;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * Side sessions an agent proposed with {@code propose_session} (docs/ade-side-sessions.md, "Proposals"): kept in the
 * proposing chat's record ({@link SessionExtras#proposals}) until the user starts or dismisses them, at most
 * {@link SessionExtras#MAX_PROPOSALS} open per chat, and gone after {@link SessionExtras#PROPOSAL_DAYS} days. Start is
 * exactly New Side Session from that chat, with the brief as its first prompt and the proposal's title: the user's,
 * started by the user, shown. Nothing starts without that press. FX thread.
 */
final class AdeProposals {

    /** What proposals need of the window. */
    interface Host {
        /** Chat {@code id} as the window has it. */
        Optional<SessionRecord> record(String id);

        /** The catalog, or null while it is not read. */
        @Nullable
        SessionCatalog catalog();

        /** Writes {@code change} to chat {@code id}'s record. */
        void update(String id, UnaryOperator<SessionRecord> change);

        /** Starts {@code request} as a side session of chat {@code parentId}, by the user, titled {@code title}. */
        void start(AdeNewSessionDialog.Request request, String parentId, String title);

        /** Says {@code text} in the echo area. */
        void say(String text);

        /** The transcripts showing chat {@code id} now (none, one, or both sides of the split view). */
        List<AdeTranscript> transcripts(String id);
    }

    private final Host host;
    private final LongSupplier clock;

    /**
     * Proposals made here whose write to the record may not have landed yet, by chat: {@link Host#update} writes off
     * the FX thread, so a record read right after a proposal may not hold it. The cap counts these too, or an agent
     * that proposes several at once gets past it. Each goes once its record shows it, or once started or dismissed.
     */
    private final Map<String, Map<String, SessionExtras.Proposal>> sent = new HashMap<>();

    AdeProposals(Host host) {
        this(host, System::currentTimeMillis);
    }

    AdeProposals(Host host, LongSupplier clock) {
        this.host = host;
        this.clock = clock;
    }

    /** A new proposal's id: short, and unique enough within one chat. */
    static String newId() {
        return "p-" + UUID.randomUUID().toString().substring(0, 8);
    }

    /**
     * Why chat {@code caller} may not propose another side session now, in the agent's words, or null: it may. A chat
     * that could not start a side session (too deep, archived) may not propose one either, and one with
     * {@link SessionExtras#MAX_PROPOSALS} open must wait.
     */
    @Nullable
    String refusal(SessionRecord caller) {
        SessionCatalog catalog = host.catalog();
        if (catalog != null) {
            Optional<SessionCatalog.Refusal> link = catalog.refusalForChildOf(caller.id());
            if (link.isPresent()) {
                return "This session may not have side sessions (" + link.get().reason() + "), so it proposes none.";
            }
        }
        if (open(caller).size() >= SessionExtras.MAX_PROPOSALS) {
            return "This session already has " + SessionExtras.MAX_PROPOSALS + " proposals waiting for the user: wait"
                    + " until they start or dismiss one.";
        }
        return null;
    }

    /** {@code r}'s proposals still open now (not expired), with those made here that its record does not hold yet. */
    List<SessionExtras.Proposal> open(SessionRecord r) {
        long now = clock.getAsLong();
        List<SessionExtras.Proposal> kept = r.extras().withoutExpired(now).proposals();
        Map<String, SessionExtras.Proposal> inFlight = sent.get(r.id());
        if (inFlight == null) {
            return kept;
        }
        for (SessionExtras.Proposal p : kept) {
            inFlight.remove(p.id()); // written: the record counts it now
        }
        inFlight.values().removeIf(p -> p.expired(now));
        if (inFlight.isEmpty()) {
            sent.remove(r.id());
            return kept;
        }
        List<SessionExtras.Proposal> out = new ArrayList<>(kept);
        out.addAll(inFlight.values());
        return out;
    }

    /** Proposal {@code id} of chat {@code chatId} was started or dismissed: no longer counted as on its way. */
    private void forget(String chatId, String id) {
        Map<String, SessionExtras.Proposal> inFlight = sent.get(chatId);
        if (inFlight != null && inFlight.remove(id) != null && inFlight.isEmpty()) {
            sent.remove(chatId);
        }
    }

    /**
     * Keeps proposal {@code title} / {@code brief} in chat {@code callerId}'s record and returns its event, for the
     * caller's transcript. The caller is checked first ({@link #refusal}).
     */
    TranscriptEvent.Proposal propose(String callerId, String title, String brief, boolean worktree) {
        long now = clock.getAsLong();
        SessionExtras.Proposal p = new SessionExtras.Proposal(newId(), title, brief, worktree, now);
        SessionRecord seen = host.record(callerId).orElse(null);
        if (seen != null && open(seen).size() < SessionExtras.MAX_PROPOSALS) { // past the cap its write drops it too
            sent.computeIfAbsent(callerId, k -> new LinkedHashMap<>()).put(p.id(), p);
        }
        host.update(callerId, r -> {
            SessionExtras kept = r.extras().withoutExpired(now);
            return kept.proposals().size() >= SessionExtras.MAX_PROPOSALS
                    ? r.withExtras(kept)
                    : r.withExtras(kept.withProposal(p));
        });
        return new TranscriptEvent.Proposal(p.id(), title, brief, worktree, now);
    }

    /** What chat {@code chatId}'s proposal cards do. */
    AdeProposalCard.Actions actionsFor(String chatId) {
        return new AdeProposalCard.Actions() {
            @Override
            public boolean open(String id) {
                SessionRecord r = host.record(chatId).orElse(null);
                if (r == null || r.archived()) {
                    return false;
                }
                SessionExtras.Proposal p = r.extras().proposal(id);
                return p != null && !p.expired(clock.getAsLong());
            }

            @Override
            public void start(String id) {
                AdeProposals.this.start(chatId, id);
            }

            @Override
            public void dismiss(String id) {
                AdeProposals.this.dismiss(chatId, id);
            }
        };
    }

    /**
     * Starts proposal {@code id} of chat {@code chatId}: a side session of it, by the user, with the proposal's title
     * and brief, in a new worktree when it asked for one. A proposal no longer open, or a chat that may not start a
     * side session now, says why instead.
     */
    void start(String chatId, String id) {
        SessionRecord parent = host.record(chatId).orElse(null);
        SessionExtras.Proposal p = parent == null ? null : parent.extras().proposal(id);
        if (parent == null || p == null || p.expired(clock.getAsLong())) {
            host.say(tr("ade.proposal.gone"));
            settle(chatId, id, AdeProposalCard.Outcome.CLOSED);
            return;
        }
        SessionCatalog catalog = host.catalog();
        Optional<SessionCatalog.Refusal> refused =
                catalog == null ? Optional.empty() : catalog.refusalForChildOf(parent.id());
        if (refused.isPresent()) {
            host.say(AdeSideSessions.refusal(parent, refused.get()));
            return;
        }
        forget(chatId, id);
        host.update(chatId, r -> r.withExtras(r.extras().withoutProposal(id)));
        settle(chatId, id, AdeProposalCard.Outcome.STARTED);
        host.start(request(parent, p), parent.id(), p.title());
    }

    /** Dismisses proposal {@code id} of chat {@code chatId}: it goes from the record, and its card folds. */
    void dismiss(String chatId, String id) {
        forget(chatId, id);
        host.update(chatId, r -> r.withExtras(r.extras().withoutProposal(id)));
        settle(chatId, id, AdeProposalCard.Outcome.DISMISSED);
        host.say(tr("ade.proposal.dismissed"));
    }

    /** The chats' records were listed again: proposals past their days go from their records. */
    void listed(List<SessionRecord> all) {
        long now = clock.getAsLong();
        for (SessionRecord r : all) {
            for (SessionExtras.Proposal p : r.extras().proposals()) {
                if (p.expired(now)) {
                    settle(r.id(), p.id(), AdeProposalCard.Outcome.CLOSED);
                }
            }
            if (r.extras().withoutExpired(now) != r.extras()) {
                host.update(r.id(), x -> x.withExtras(x.extras().withoutExpired(now)));
            }
        }
    }

    private void settle(String chatId, String id, AdeProposalCard.Outcome outcome) {
        for (AdeTranscript t : host.transcripts(chatId)) {
            t.settleProposal(id, outcome);
        }
    }

    /**
     * What New Side Session would start for {@code p} on {@code parent}: the parent's project, agent, model and mode,
     * a new worktree from the parent's branch when {@code p} asks for one, the brief as the first prompt. Pure.
     */
    static AdeNewSessionDialog.Request request(SessionRecord parent, SessionExtras.Proposal p) {
        AdeSideSessions.Offer offer = AdeSideSessions.Offer.of(parent);
        Path folder = offer.folder();
        return new AdeNewSessionDialog.Request(
                folder,
                offer.agent(),
                p.brief(),
                p.worktree() && folder != null,
                "",
                offer.base(),
                offer.model(),
                offer.mode());
    }
}

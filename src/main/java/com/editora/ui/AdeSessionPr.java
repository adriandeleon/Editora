package com.editora.ui;

import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.BooleanSupplier;
import java.util.function.UnaryOperator;

import javafx.stage.Window;

import com.editora.command.CommandRegistry;
import com.editora.command.KeymapManager;
import com.editora.config.Settings;
import com.editora.config.SharedConfig;
import com.editora.session.SessionCatalogs;
import com.editora.session.SessionRecord;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * The shown chat's pull request in an ADE window: the watch that reads it, the banner over the transcript, Open PR,
 * Fix checks, and archiving a chat once its pull request merged (docs/ade-side-panes.md). It reads the window's chats
 * and sides; archiving and the catalog go through the {@link Host}. FX thread.
 */
final class AdeSessionPr {

    /** What the pull request asks of the window. */
    interface Host {
        AdeWindow.Echo echo();

        /** The dialogs' owner, and whether the window has the focus; null before the window is built. */
        @Nullable
        Window window();

        /** The window's commands, for the PR pane; null before they are registered. */
        @Nullable
        CommandRegistry registry();

        Optional<SessionRecord> record(String id);

        /** Every chat's record, as last listed. */
        List<SessionRecord> records();

        void update(String id, UnaryOperator<SessionRecord> change);

        /** Whether the catalog is open: no chat is archived before. */
        boolean catalogOpen();

        /** False, having asked, when a program still runs in chat {@code id}'s Terminal pane and is to keep running. */
        boolean mayEndTerminalsOf(String id, String header, String action);

        /** Lets go of chat {@code record}: shown nowhere, its agent stopped. */
        void letGo(SessionRecord record);

        /** The composer of the side that shows chat {@code id}, or null when no side does. */
        @Nullable
        AdeComposer composerOf(String id);

        /** {@link AdeAutofix.Host#chatNow}. */
        AdeAutofix.@Nullable ChatNow chatNow(String id);

        /** {@link AdeAutofix.Host#fire}. */
        boolean fire(String id, String prompt, String about);

        /** {@link AdeAutofix.Host#notice}. */
        void notice(String id, AdeAutofix.Notice kind, String text);

        /** {@link AdeAutofix.Host#redact}. */
        String redact(String text);
    }

    private final AdePrHost prHost;
    /** The shown chat's branch and pull request: the PR pane's and the banner's. */
    final AdePrWatch watch;

    final AdePrBanner banner;
    final AdeOpenPr open;
    /** The chats' Auto-fix switches (docs/ade-autofix.md). */
    final AdeAutofixSwitch autofix;

    private final SharedConfig shared;
    private final Map<String, AdeChat> chats;
    private final AdeSides sides;
    private final AdePanes panes;
    private final Host host;

    /** Chats archived here because their pull request merged: an Undo keeps them out for the window's life. */
    private final Set<String> autoArchived = new HashSet<>();
    /** A chat whose pull request merged while a turn ran: archived when the turn ends. */
    private @Nullable String mergedWhileBusy;

    AdeSessionPr(
            AdePrHost prHost,
            SharedConfig shared,
            KeymapManager keymap,
            Map<String, AdeChat> chats,
            AdeSides sides,
            AdePanes panes,
            BooleanSupplier windowFocused,
            Host host) {
        this.prHost = prHost;
        this.shared = shared;
        this.chats = chats;
        this.sides = sides;
        this.panes = panes;
        this.host = host;
        this.watch = new AdePrWatch(prHost, windowFocused, prEvents());
        this.autofix = new AdeAutofixSwitch(
                prHost,
                new AdeAutofixSwitch.Host() {
                    @Override
                    public Optional<SessionRecord> record(String id) {
                        return host.record(id);
                    }

                    @Override
                    public List<SessionRecord> records() {
                        return host.records();
                    }

                    @Override
                    public void update(String id, UnaryOperator<SessionRecord> change) {
                        host.update(id, change);
                    }

                    @Override
                    public AdeAutofix.@Nullable ChatNow chatNow(String id) {
                        return host.chatNow(id);
                    }

                    @Override
                    public boolean fire(String id, String prompt, String about) {
                        return host.fire(id, prompt, about);
                    }

                    @Override
                    public void notice(String id, AdeAutofix.Notice kind, String text) {
                        host.notice(id, kind, text);
                    }

                    @Override
                    public String redact(String text) {
                        return host.redact(text);
                    }

                    @Override
                    public Settings settings() {
                        return shared.getSettings();
                    }
                },
                System::currentTimeMillis,
                () -> watch);
        this.open = new AdeOpenPr(
                prHost,
                host::echo,
                host::window,
                keymap,
                (id, change) -> {
                    host.update(id, change);
                    newPullRequest(id);
                },
                watch::refresh);
        this.banner = new AdePrBanner(this::fixChecks, this::showPrPane, autofix::on);
        banner.listen(watch);
        autofix.listen(banner::refresh);
        watch.listen(this::autofixNewPullRequest);
        panes.prParts(watch, prHost, snap -> open.open(snap.record(), snap.folder()), autofix);
    }

    /** The catalog listed {@code all}: Auto-fix resumes a switch kept on, and stops for archived or deleted chats. */
    void listed(List<SessionRecord> all) {
        autofix.listed(all);
    }

    /** Auto-fix for the shown chat, on or off ({@code ade.autofix.toggle}); says why when it cannot be turned on. */
    void toggleAutofix() {
        String why = autofix.toggle(watch.now());
        if (!why.isEmpty()) {
            host.echo().say(why);
        }
    }

    /**
     * Fix anyway (D7): the shown chat's uncommitted changes do not hold Auto-fix's next turn. Says why not when its
     * switch is off or nothing holds it.
     */
    void fixAnyway() {
        SessionRecord r = watch.now().record();
        com.editora.session.AutofixRecord a = r == null ? null : r.autofix();
        if (r == null
                || !autofix.on(r.id())
                || a == null
                || a.state() != com.editora.session.AutofixRecord.State.HELD
                || !a.reason().equals("ade.autofix.held.dirty")) {
            host.echo().say(tr("ade.autofix.fixAnyway.why"));
            return;
        }
        autofix.fixAnyway(r.id());
    }

    /** Turn off Auto-fix everywhere ("stop everything"): every switch in this window, saying how many. */
    void turnOffAllAutofix() {
        int on = 0;
        for (SessionRecord r : host.records()) {
            if (autofix.on(r.id())) {
                on++;
            }
        }
        autofix.turnOffAll();
        host.echo().say(tr("ade.autofix.turnedOffAll", on));
    }

    /** Chats whose pull request was just opened or adopted here, for Settings' {@code adeAutofixNewPrs} (D11). */
    private final java.util.Set<String> autofixNew = new java.util.HashSet<>();

    /** Chat {@code id} has a new pull request: Auto-fix turns on for it once the watch reads it, if Settings say so. */
    private void newPullRequest(String id) {
        if (shared.getSettings().isAdeAutofixNewPrs()) {
            autofixNew.add(id);
        }
    }

    /**
     * The watch read the shown chat's pull request: one opened or adopted here turns Auto-fix on (D11), unless its
     * switch may not be (Plan mode, a bypass mode, another chat watching it), which the PR pane then says.
     */
    private void autofixNewPullRequest(AdePrWatch.Snapshot s) {
        SessionRecord r = s.record();
        if (r == null || !autofixNew.contains(r.id()) || s.status().pr() == null || s.reading()) {
            return;
        }
        autofixNew.remove(r.id());
        if (!autofix.on(r.id()) && autofix.whyNot(s).isEmpty()) {
            autofix.toggle(s);
        }
    }

    /** Open PR: the dialog for the shown chat's branch. */
    void openShown() {
        AdePrWatch.Snapshot s = watch.now();
        open.open(s.record(), s.folder());
    }

    /** The window closes: the banner, the watch and the forge's processes go. */
    void dispose() {
        autofix.dispose();
        banner.dispose();
        watch.dispose();
        prHost.dispose();
    }

    private AdePrWatch.Events prEvents() {
        return new AdePrWatch.Events() {
            @Override
            public void adopt(SessionRecord record, int number, com.editora.github.Forge forge) {
                if (record.prNumber() == 0) {
                    newPullRequest(record.id());
                }
                host.update(record.id(), r -> r.prNumber() == 0 ? r.withPullRequest(number, forge.id()) : r);
            }

            @Override
            public void merged(SessionRecord record) {
                archiveOnMerge(record);
            }
        };
    }

    /**
     * The chat's pull request merged: the chat is archived, with Undo, as Archive does, but its worktree is left as it
     * is (removing it stays its own action). A chat whose turn still runs is archived when the turn ends. An Undo keeps
     * the chat out of this for the rest of the window's life. With Archive when the pull request merges off
     * ({@code adeArchiveOnMerge}, G14), the chat stays and the echo area says once that its pull request merged.
     */
    void archiveOnMerge(SessionRecord record) {
        if (record.archived() || autoArchived.contains(record.id()) || !host.catalogOpen()) {
            return;
        }
        AdeChat chat = chats.get(record.id());
        if (chat != null && chat.transcript().busy()) {
            mergedWhileBusy = record.id();
            return;
        }
        autoArchived.add(record.id()); // asked once: a No below keeps it for the window's life too
        if (!shared.getSettings().isAdeArchiveOnMerge()) {
            // The switch is off (G14): the session stays where it is, and the echo says once that its PR merged.
            host.echo()
                    .say(tr(
                            "ade.pr.mergedKept",
                            AdeSessionList.titleOf(record),
                            AdePr.mark(watch.now().forge(), record.prNumber())));
            return;
        }
        if (!host.mayEndTerminalsOf(
                record.id(), tr("ade.terminals.archiveHeader"), tr("ade.terminals.archiveAction"))) {
            return; // a program in its Terminal pane still runs (round 2, K1)
        }
        host.letGo(record);
        SessionCatalogs.of(shared).run(c -> c.archive(record.id(), true));
        Runnable undo = () -> SessionCatalogs.of(shared).run(c -> c.archive(record.id(), false));
        String mark = AdePr.mark(watch.now().forge(), record.prNumber());
        host.echo()
                .sayWithAction(
                        tr("ade.pr.archivedOnMerge", AdeSessionList.titleOf(record), mark), tr("ade.undo"), undo);
    }

    /**
     * A turn of chat {@code id}, shown or not, ended: Auto-fix reads its pull request at once, and runs the check
     * after an Auto-fix turn ({@code autofixEnded}, null for any other turn).
     */
    void anyTurnEnded(String id, SessionRecord.@Nullable Status autofixEnded) {
        if (autofixEnded != null) {
            autofix.autofixTurnEnded(id, autofixEnded);
        } else {
            autofix.turnEnded(id);
        }
    }

    /** The shown chat's turn ended: its branch may have moved, and a merge seen during the turn archives it now. */
    void turnEnded(AdeChat chat) {
        autofix.turnEnded(chat.id); // its push may have moved the pull request: Auto-fix reads it at once
        if (chat.id.equals(mergedWhileBusy)) {
            mergedWhileBusy = null;
            host.record(chat.id).ifPresent(this::archiveOnMerge);
            return;
        }
        watch.refresh();
    }

    /**
     * Fix checks: the names of the shown chat's failing checks and the end of their log, as the forge gives it, drafted
     * as a prompt in the composer. It is never sent: the user reads it, edits it and sends it.
     */
    void fixChecks() {
        AdePrWatch.Snapshot s = watch.now();
        com.editora.github.PrViewParser.PrDetail pr = s.status().pr();
        com.editora.github.Forge forge = s.forge();
        Path folder = s.folder();
        if (pr == null || forge == null || folder == null) {
            host.echo().say(tr("ade.pr.fix.noPr"));
            return;
        }
        List<com.editora.github.ChecksParser.CheckRun> failing = s.status().failing();
        if (failing.isEmpty()) {
            host.echo().say(tr("ade.pr.fix.noneFailing"));
            return;
        }
        String id = sides.focused.shownId;
        host.echo().say(tr("ade.pr.fix.reading"));
        prHost.failedLog(folder, forge, failing, log -> {
            AdeComposer side = id == null ? null : host.composerOf(id); // the focus may have moved to the other side
            if (side == null) {
                return; // the chat is not shown now: no composer is this one's
            }
            side.draft(AdePr.fixChecksPrompt(forge, pr.number(), failing, log));
            if (side == sides.focused.composer) {
                side.focusInput();
            }
            host.echo().say(tr("ade.pr.fix.drafted"));
        });
    }

    /** Shows the PR pane through the window's own command. */
    private void showPrPane() {
        CommandRegistry r = host.registry();
        if (r != null && !"pr".equals(panes.shown())) {
            r.run(AdeWindow.paneCommand("pr"));
        }
    }
}

package com.editora.ui;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import com.editora.session.SessionCatalog;
import com.editora.session.SessionRecord;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * What the ADE window's jump palette lists besides its commands (Ctrl+K; P10 of
 * docs/ade-redesign-proposals-2026-12-12.md, idea 6 of docs/ade-ux-comparison-round2-2026-12-12.md): every session
 * the window lists, the active ones first and the archived ones marked; the projects and folders a new session can start
 * in; and the places in the sessions' transcript logs that hold the words typed ({@link AdeTranscriptSearch}, off the
 * FX thread). Choosing a session shows it, a project starts the New session flow in it, and a place shows its session
 * with the transcript's find bar on the words there. FX thread, but for the search it hands out.
 */
final class AdeJump implements PaletteJump.Source {

    /** What the jump needs from the window's sessions. FX thread. */
    interface Host {
        /** Every session the window lists, archived ones included. */
        List<SessionRecord> records();

        /** The title a session is listed under. */
        String titleOf(SessionRecord record);

        /** The name of the project or folder heading {@code record} is listed under, or null. */
        @Nullable
        String placeOf(SessionRecord record);

        /** The projects and folders of the sidebar, in its order. */
        List<AdeSessionList.Group> headings();

        /** Session {@code id}'s transcript log, or null while the catalog is not read. */
        @Nullable
        Path logOf(String id);

        /** Shows {@code record} and selects its row. */
        void show(SessionRecord record);

        /** Shows {@code record} with the transcript's find bar on {@code phrase}: the place found. */
        void showAt(SessionRecord record, String phrase);

        /** Starts the New session flow in {@code group}'s project or folder. */
        void newSessionIn(AdeSessionList.Group group);
    }

    private final Host host;

    AdeJump(Host host) {
        this.host = host;
    }

    /** The sessions in the order they are listed: the active ones most recent first, then the archived ones. */
    private List<SessionRecord> ordered() {
        List<SessionRecord> active = new ArrayList<>();
        List<SessionRecord> archived = new ArrayList<>();
        for (SessionRecord r : host.records()) {
            (r.archived() ? archived : active).add(r);
        }
        active.sort(SessionCatalog.RECENT_FIRST);
        archived.sort(SessionCatalog.RECENT_FIRST);
        active.addAll(archived);
        return active;
    }

    @Override
    public List<PaletteJump.Row> sessions() {
        List<PaletteJump.Row> out = new ArrayList<>();
        for (SessionRecord r : ordered()) {
            String detail = detailOf(r);
            out.add(PaletteJump.Row.of(
                    PaletteJump.Kind.SESSION,
                    "jump.session." + r.id(),
                    host.titleOf(r),
                    detail,
                    r.archived(),
                    () -> host.show(r)));
        }
        return out;
    }

    /** A session's project (or folder) and branch, "editora · agent/fix-login": what its row says after the title. */
    private String detailOf(SessionRecord r) {
        String place = host.placeOf(r);
        String branch = r.branch();
        if (place == null || place.isBlank()) {
            return branch == null ? "" : branch;
        }
        return branch == null || branch.isBlank() ? place : place + " · " + branch;
    }

    @Override
    public List<PaletteJump.Row> projects() {
        List<PaletteJump.Row> out = new ArrayList<>();
        for (AdeSessionList.Group g : host.headings()) {
            out.add(PaletteJump.Row.of(
                    PaletteJump.Kind.PROJECT,
                    "jump.project." + g.key(),
                    g.name(),
                    tr("palette.jump.newSessionIn", shortPath(g.folder())),
                    false,
                    () -> host.newSessionIn(g)));
        }
        return out;
    }

    /** {@code folder} with the user's home as "~". Pure but for the home's property. */
    static String shortPath(String folder) {
        String home = System.getProperty("user.home");
        if (home != null && !home.isEmpty() && folder.startsWith(home)) {
            String rest = folder.substring(home.length());
            if (rest.isEmpty() || rest.startsWith("/") || rest.startsWith("\\")) {
                return "~" + rest;
            }
        }
        return folder;
    }

    @Override
    public PaletteJump.@Nullable TextSearch text(String query) {
        List<AdeTranscriptSearch.Target> targets = new ArrayList<>();
        for (SessionRecord r : ordered()) {
            Path file = host.logOf(r.id());
            if (file != null) {
                targets.add(new AdeTranscriptSearch.Target(r, host.titleOf(r), file));
            }
        }
        if (targets.isEmpty()) {
            return null;
        }
        return emit -> AdeTranscriptSearch.search(targets, query, places -> emit.accept(rowsOf(places)));
    }

    /** The rows of the places found; each shows its session at the place. Any thread. */
    private List<PaletteJump.Row> rowsOf(List<AdeTranscriptSearch.Place> places) {
        List<PaletteJump.Row> out = new ArrayList<>(places.size());
        int n = 0;
        for (AdeTranscriptSearch.Place p : places) {
            SessionRecord r = p.target().record();
            out.add(new PaletteJump.Row(
                    PaletteJump.Kind.TEXT,
                    "jump.text." + r.id() + "." + p.markFrom() + "." + (n++) + "."
                            + p.phrase().hashCode(),
                    p.target().title(),
                    p.snippet(),
                    r.archived(),
                    p.markFrom(),
                    p.markTo(),
                    "",
                    () -> host.showAt(r, p.phrase())));
        }
        return out;
    }
}

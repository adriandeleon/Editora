package com.editora.ui;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Supplier;
import java.util.function.UnaryOperator;
import java.util.logging.Level;
import java.util.logging.Logger;

import javafx.application.Platform;

import com.editora.config.SharedConfig;
import com.editora.session.SessionCatalog;
import com.editora.session.SessionCatalogs;
import com.editora.session.SessionRecord;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * The session catalog as one ADE window hears it (docs/ade-sessions.md): the catalog once it is open, the records as
 * last listed, a failed open tried again and a failed write said once (ADE full review 2026-12-10, L8). Every change
 * is written off the FX thread through the catalog's ordered write chain; the window hears it back. FX thread.
 */
final class AdeSessionRecords {

    private static final Logger LOG = Logger.getLogger(AdeSessionRecords.class.getName());

    private final SharedConfig shared;
    /** Opens the catalog, or gives the one open: {@link SessionCatalogs#open()}. */
    private final Supplier<CompletableFuture<SessionCatalog>> opener;

    private final Supplier<AdeWindow.Echo> echo;
    private final BooleanSupplier disposed;
    /** Told, with the records as they were, each time the catalog lists its chats anew. */
    private final Consumer<List<SessionRecord>> listed;

    private @Nullable SessionCatalog catalog;
    private @Nullable Runnable unobserve;

    private List<SessionRecord> records = List.of();

    /**
     * Chats made in this window whose record the catalog has not listed yet, by id: kept in {@link #all} until a
     * listing has them. A listing written before a chat's add can be heard after the chat started; without them it
     * would read as deleted elsewhere, and the chat be let go mid-turn (the AdeIdleReleaseFxTest flake, 2026-12-10).
     */
    private final Map<String, SessionRecord> unlisted = new LinkedHashMap<>();

    /** Whether the catalog's open failed: New session tries it again rather than wait for good (L8). FX thread. */
    private boolean catalogFailed;

    /** Whether a failed catalog write was said in the echo area: once per window (L8). FX thread. */
    private boolean saveFailureSaid;

    /** Stops the catalog telling this window of its failed writes; null until adopted. */
    private @Nullable Runnable unwatchSaveFailures;

    /**
     * {@code listed} hears the records as they were before each listing ({@link #all} has the new ones); nothing is
     * heard once {@code disposed} says the window has gone. {@code opener} opens the catalog: {@code
     * SessionCatalogs.of(shared)::open}, or a test's (an open that fails).
     */
    AdeSessionRecords(
            SharedConfig shared,
            Supplier<CompletableFuture<SessionCatalog>> opener,
            Supplier<AdeWindow.Echo> echo,
            BooleanSupplier disposed,
            Consumer<List<SessionRecord>> listed) {
        this.shared = shared;
        this.opener = opener;
        this.echo = echo;
        this.disposed = disposed;
        this.listed = listed;
    }

    /** Opens the session catalog (or takes the one open) and lists it; a failure is said and can be retried. */
    void open() {
        opener.get()
                .whenComplete((opened, failure) -> Platform.runLater(() -> {
                    if (failure != null) {
                        LOG.log(Level.WARNING, "The session catalog could not be opened", failure);
                        catalogFailed = true;
                        if (!disposed.getAsBoolean()) {
                            echo.get().error(tr("ade.catalog.failed"));
                        }
                        return;
                    }
                    adopt(opened);
                }));
    }

    /** When the catalog's open failed, opens it again, so it is not "still loading" for good (L8). */
    void retryIfFailed() {
        if (catalogFailed) {
            catalogFailed = false;
            open();
        }
    }

    /** A write of the catalog failed: the log has it, and the echo area says so once (ADE full review, L8). */
    private void saveFailed(java.io.IOException failure) {
        if (disposed.getAsBoolean() || saveFailureSaid) {
            return;
        }
        saveFailureSaid = true;
        echo.get().error(tr("ade.catalog.saveFailed", String.valueOf(failure.getMessage())));
    }

    private void adopt(SessionCatalog opened) {
        if (disposed.getAsBoolean()) {
            return;
        }
        catalog = opened;
        unobserve = opened.observe(all -> Platform.runLater(() -> heard(all)));
        unwatchSaveFailures = opened.watchSaveFailures(e -> Platform.runLater(() -> saveFailed(e)));
        heard(opened.list());
    }

    /** The catalog's chats changed (here, in an IDE window, or as it opened). FX thread. */
    private void heard(List<SessionRecord> all) {
        if (disposed.getAsBoolean()) {
            return;
        }
        List<SessionRecord> before = records;
        records = withUnlisted(all);
        listed.accept(before);
    }

    /** {@code all}, as the catalog listed it, with the chats made here that it does not list yet. */
    private List<SessionRecord> withUnlisted(List<SessionRecord> all) {
        for (SessionRecord r : all) {
            unlisted.remove(r.id());
        }
        if (unlisted.isEmpty()) {
            return List.copyOf(all);
        }
        List<SessionRecord> out = new ArrayList<>(all);
        out.addAll(unlisted.values());
        return List.copyOf(out);
    }

    /** Stops hearing the catalog: its listings and its failed writes. Each is a step of the window's close. */
    void stop(CloseSteps steps) {
        Runnable stop = unobserve;
        if (stop != null) {
            steps.run(stop);
        }
        Runnable unwatch = unwatchSaveFailures;
        if (unwatch != null) {
            steps.run(unwatch);
        }
    }

    /** The catalog, or null while it opens (or failed to). */
    @Nullable
    SessionCatalog catalog() {
        return catalog;
    }

    /** Whether the catalog is open: until it is, nothing is written. */
    boolean isOpen() {
        return catalog != null;
    }

    /** The catalog's records as this window last heard them, with those it added or changed since. */
    List<SessionRecord> all() {
        return records;
    }

    /** The record of chat {@code id}, as last heard. */
    Optional<SessionRecord> record(String id) {
        return records.stream().filter(r -> r.id().equals(id)).findFirst();
    }

    /**
     * Puts {@code added} among the records now, in place of the one with its id, before the catalog lists it back: a
     * chat just made, or one changed, reads as it is from here on.
     */
    void put(SessionRecord added) {
        records = withRecord(records, added);
        unlisted.computeIfPresent(added.id(), (id, r) -> added); // a listing from before the change keeps it
    }

    /** Puts a chat just made here among the records, and keeps it there until the catalog lists it. */
    void added(SessionRecord record) {
        put(record);
        unlisted.put(record.id(), record);
    }

    /** Chat {@code id} was deleted here: a listing from before its add does not bring it back. */
    void forget(String id) {
        unlisted.remove(id);
    }

    private static List<SessionRecord> withRecord(List<SessionRecord> all, SessionRecord added) {
        List<SessionRecord> out = new ArrayList<>(all);
        out.removeIf(r -> r.id().equals(added.id()));
        out.add(added);
        return out;
    }

    /** Changes chat {@code id} in the catalog, off the FX thread; the list hears it back. */
    void update(String id, UnaryOperator<SessionRecord> change) {
        SessionCatalog open = catalog;
        if (open == null) {
            return;
        }
        SessionCatalogs.of(shared).run(c -> c.update(id, change));
    }
}

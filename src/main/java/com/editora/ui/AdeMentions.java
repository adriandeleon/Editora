package com.editora.ui;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.LongSupplier;

import com.editora.index.SymbolIndex;
import com.editora.perf.OffFx;
import com.editora.search.GitignoreFilter;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * What the ADE composer's {@code @} list offers for a chat's folder (ADE review 2026-12-10, U4): the folder's Git
 * changes, then its files and symbols. The ADE has no IDE window and so no project index; the folder is walked and its
 * declarations scanned the way the IDE's index does ({@link IndexCoordinator#walk}), off the FX thread, the first time
 * {@code @} is typed for it, and searched with the IDE's own ranking ({@link AgentCoordinator#indexMentions}). What was
 * walked is kept for {@link #FRESH_MILLIS} and then walked again in the background, the old rows answering meanwhile.
 * One window's chats share it. FX thread.
 */
final class AdeMentions {

    /** Most files a folder's walk lists, as the IDE's index. */
    static final int MAX_FILES = 50_000;

    /** How long a folder's walk answers before the next {@code @} walks it again. */
    static final long FRESH_MILLIS = 30_000;

    /** The name the walk runs under, off the FX thread. */
    static final String WALK_SITE = "AdeMentions.walk";

    /** The name a search of a walked folder runs under, off the FX thread. */
    static final String SEARCH_SITE = "AdeMentions.search";

    /** A folder's walk: what it found, when, and whether another walk of it runs now. */
    private static final class Walk {
        IndexCoordinator.@Nullable Corpus corpus;
        long at;
        boolean walking;
        /** The latest query asked while the first walk ran: answered when it lands. */
        @Nullable
        Pending waiting;
    }

    private record Pending(String query, Consumer<List<AgentMention>> then) {}

    private final Map<Path, Walk> walks = new HashMap<>();
    private final LongSupplier clock;

    AdeMentions() {
        this(System::currentTimeMillis);
    }

    /** With {@code clock} for the freshness (tests). */
    AdeMentions(LongSupplier clock) {
        this.clock = clock;
    }

    /**
     * Answers {@code then} with what {@code @query} offers in {@code folder} (null: only what needs no folder, which is
     * nothing). The Git changes row answers at once; files and symbols once the folder is walked. {@code then} may hear
     * twice: first what is known now, then the rows of a walk that landed.
     */
    void search(@Nullable Path folder, String query, Consumer<List<AgentMention>> then) {
        if (folder == null) {
            then.accept(List.of());
            return;
        }
        List<AgentMention> fixed = fixedRows(folder, query);
        Walk walk = walks.computeIfAbsent(folder, f -> new Walk());
        IndexCoordinator.Corpus corpus = walk.corpus;
        boolean stale = corpus == null || clock.getAsLong() - walk.at > FRESH_MILLIS;
        if (corpus == null) {
            then.accept(fixed);
            walk.waiting = new Pending(query, then); // answered when the first walk lands
        } else {
            answer(corpus, fixed, query, then); // a stale walk answers until the next one lands
        }
        if (stale && !walk.walking) {
            rewalk(folder, walk);
        }
    }

    /**
     * The row said under the {@code @} list for {@code folder} (C18): that the session has no folder, so files are
     * attached instead; or, while the folder's first walk runs, that its files are being found. Null otherwise.
     */
    @Nullable
    String note(@Nullable Path folder) {
        if (folder == null) {
            return tr("ade.mention.noFolder");
        }
        Walk walk = walks.get(folder);
        if (walk != null && walk.walking && walk.corpus == null) {
            Path name = folder.getFileName();
            return tr("ade.mention.finding", name == null ? folder.toString() : name.toString());
        }
        return null;
    }

    /** The rows that need no walk: the folder's Git changes, when the folder is a Git checkout and the name matches. */
    static List<AgentMention> fixedRows(Path folder, String query) {
        List<AgentMention> out = new ArrayList<>();
        String q = query.toLowerCase(Locale.ROOT);
        String label = tr("agent.mention.gitChanges");
        if (Files.exists(folder.resolve(".git"))
                && (q.isEmpty() || label.toLowerCase(Locale.ROOT).contains(q))) {
            out.add(new AgentMention(
                    AgentMention.Kind.GIT_DIFF, label, tr("agent.mention.gitChangesDetail"), null, 0, null));
        }
        return out;
    }

    private void rewalk(Path folder, Walk walk) {
        walk.walking = true;
        OffFx.then(WALK_SITE, () -> corpusOf(folder), answer -> {
            walk.walking = false;
            IndexCoordinator.Corpus found = answer.value();
            if (found == null) {
                return; // unreadable: the next @ tries again
            }
            walk.corpus = found;
            walk.at = clock.getAsLong();
            Pending waiting = walk.waiting;
            walk.waiting = null;
            if (waiting != null) {
                answer(found, fixedRows(folder, waiting.query()), waiting.query(), waiting.then());
            }
        });
    }

    private static void answer(
            IndexCoordinator.Corpus corpus, List<AgentMention> fixed, String query, Consumer<List<AgentMention>> then) {
        OffFx.then(SEARCH_SITE, () -> AgentCoordinator.indexMentions(corpus, query), found -> {
            List<AgentMention> all = new ArrayList<>(fixed);
            List<AgentMention> rows = found.value();
            if (rows != null) {
                all.addAll(rows);
            }
            then.accept(all);
        });
    }

    /** {@code folder} walked and its declarations scanned, as a corpus the IDE's searches read. Off the FX thread. */
    static IndexCoordinator.Corpus corpusOf(Path folder) {
        IndexCoordinator.Walked walked = IndexCoordinator.walk(folder, GitignoreFilter.load(folder), MAX_FILES);
        SymbolIndex symbols = new SymbolIndex();
        for (IndexCoordinator.Scanned s : walked.scanned()) {
            symbols.put(s.file(), s.symbols());
        }
        return new IndexCoordinator.Corpus(
                true,
                folder,
                folder,
                walked.files(),
                IndexCoordinator.relativize(folder, walked.files()),
                symbols.freeze(),
                null);
    }

    /** Forgets every walk (the window closed). */
    void clear() {
        walks.clear();
    }
}

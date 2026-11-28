package com.editora.ui;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;

import com.editora.command.Command;
import com.editora.index.SymbolIndex;
import com.editora.lsp.LspManager;
import com.editora.search.FuzzyMatch;
import com.editora.search.SearchEverywhere;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * What {@link SearchEverywherePopup} needs from a window, resolved from {@link MainController} when called. It
 * lived inside {@code MainController} as an anonymous class; it is a file of its own only because of that
 * file's size (see {@link WindowCommandHost}).
 */
final class SearchEverywhereHost implements SearchEverywherePopup.Ops {

    private final MainController mc;

    SearchEverywhereHost(MainController mc) {
        this.mc = mc;
    }

    /**
     * The commands, files and symbols as they are now, to search off the FX thread (PERF-01, Pauta 6.2.0): taken on
     * the FX thread, it asks each command once whether it can run and copies the key chords, searches nothing; the
     * index's corpus is its unchanging lists ({@link IndexCoordinator#corpus}).
     */
    @Override
    public SearchEverywherePopup.Sources sources() {
        var gates = mc.paletteGates();
        var context = mc.paletteContext();
        // Hoisted: inverting the keymap allocates a map of every binding, so doing it per matching
        // command turned a one-character query into hundreds of rebuilds of the same map.
        Map<String, String> chords = mc.invertBindings();
        List<Command> commands = List.copyOf(mc.registry.all());
        Set<String> enabled = new HashSet<>();
        for (Command c : commands) {
            // A command whose feature is off is listed, grayed, with an explanation — the same choice
            // the palette makes (#532). Hiding it means the user never learns it exists, which matters
            // most here precisely because this picker can stand in for the palette.
            if (Chrome.paletteEnabled(c.id(), gates, context)) {
                enabled.add(c.id());
            }
        }
        IndexCoordinator.Corpus corpus = mc.indexCoordinator.corpus();
        return new SearchEverywherePopup.Sources() {
            @Override
            public List<SearchEverywhere.Item> commands(String query) {
                return commandItems(commands, enabled, chords, query);
            }

            @Override
            public List<SearchEverywhere.Item> files(String query) {
                return corpus.fileItems(query);
            }

            @Override
            public List<SearchEverywhere.Item> symbols(String query) {
                return corpus.symbolItems(query);
            }
        };
    }

    /** The command rows for {@code query}, from a copy of the commands: runs on any thread. */
    static List<SearchEverywhere.Item> commandItems(
            List<Command> commands, Set<String> enabled, Map<String, String> chords, String query) {
        List<SearchEverywhere.Item> out = new ArrayList<>();
        boolean all = query == null || query.isBlank();
        for (Command c : CommandPalette.orderedMatches(commands, query)) {
            FuzzyMatch.Match m = all ? null : FuzzyMatch.of(c.title(), query);
            if (all || m != null) {
                out.add(new SearchEverywhere.Item(
                        SearchEverywhere.Kind.COMMAND,
                        c.title(),
                        chords.getOrDefault(c.id(), ""),
                        c.description(),
                        m == null ? 0 : m.score(),
                        enabled.contains(c.id()),
                        c));
            }
        }
        return out;
    }

    @Override
    public List<SearchEverywhere.Item> commands(String query) {
        return sources().commands(query);
    }

    @Override
    public List<SearchEverywhere.Item> files(String query) {
        return sources().files(query);
    }

    @Override
    public List<SearchEverywhere.Item> symbols(String query) {
        return sources().symbols(query);
    }

    @Override
    public void laterSymbols(String query, Consumer<List<SearchEverywhere.Item>> cb) {
        mc.lspCoordinator.libraryTypeItems(query, cb);
    }

    @Override
    public void ensureIndex(Runnable then) {
        mc.indexCoordinator.ensureSearchable(then); // the symbol index and the project index's files
    }

    @Override
    public @Nullable String disabledReason(SearchEverywhere.Item item) {
        // Only a command can be listed-but-inert; a file or symbol row is always actionable.
        return item.payload() instanceof Command c ? mc.disabledCommandReason(c.id()) : null;
    }

    @Override
    public void openDocs(SearchEverywhere.Item item) {
        if (item.payload() instanceof Command c) {
            mc.openExternalUrl(CommandPalette.docsUrl(c.id()));
        } else {
            mc.setStatus(tr("status.searchEverywhere.noDocs"));
        }
    }

    @Override
    public boolean showInMap(SearchEverywhere.Item item) {
        return mc.projectsEnabled() && mc.projectPanel().showInMap(item.payload()); // Map review 3 E9
    }

    @Override
    public void choose(SearchEverywhere.Item item) {
        switch (item.payload()) {
            case Command c -> mc.registry.run(c.id());
            case Path file -> mc.fileWorkflows.openPath(file);
            case SymbolIndex.Hit hit ->
                mc.openAndGoto(hit.file(), hit.symbol().line(), hit.symbol().column());
            case LspManager.WorkspaceSymbolMatch library -> mc.lspCoordinator.openLibraryType(library);
            default -> {
                // Unreachable: every Item this window builds carries one of the three above.
            }
        }
    }
}

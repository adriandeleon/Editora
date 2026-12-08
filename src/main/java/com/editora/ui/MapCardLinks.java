package com.editora.ui;

import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.regex.Pattern;

import javafx.animation.PauseTransition;
import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Region;
import javafx.scene.paint.Color;
import javafx.util.Duration;

import com.editora.config.PathDisplay;
import com.editora.config.ProjectMapState;
import com.editora.dap.DapModels;
import com.editora.lsp.LspManager;
import com.editora.search.ProjectWalk;
import com.editora.text.LspDiagnostic;
import com.editora.text.SemanticToken;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * Linked reference cards (Project Map explore, position 5): "Show References as Cards" and "Show Callers as Cards" on
 * a code card or a declaration row ask the language server that runs for the file — the file lent to it without an
 * editor ({@link com.editora.lsp.LspManager#lendDocument}) — for the declaration's references or incoming calls, or,
 * with no server, match its name in the project's files of its language. The places found are grouped by the
 * declaration that holds them (the file's outline, as the Map's Structure columns read it); the first
 * {@link #MAX_CARDS} groups open as declaration cards beside the card they were asked from, each joined to it by a
 * labelled edge — "calls", "references", or a dashed "by name" — and the rest are listed by a "+N more" chip under it.
 *
 * <p>The edges of one question are an {@link EdgeSet}, a {@link CardAttachment} of the card asked from: they are drawn
 * on the cards' connector canvas with the other connectors, rise and close with that card, and a result card closed or
 * evicted takes its own edge away. The result cards are ordinary declaration cards; nothing else about them differs.
 */
final class MapCardLinks {

    /**
     * Result cards opened per question by default; the rest are listed by the "+N more" chip. Under another ⋯ → Most
     * Open Cards bound, {@link Cards#answerCards} (two fewer than the bound).
     */
    static final int MAX_CARDS = 6;
    /** Files whose outline is read to group their places by declaration; places in later files group per file. */
    static final int MAX_OUTLINED_FILES = 12;
    /** How long a question waits for those outlines before it groups what it has. */
    static final Duration OUTLINE_WAIT = Duration.seconds(4);
    /** How wide a result card opens at most, unzoomed: six of them fit around the card they were found from. */
    static final double CARD_WIDTH = 460;

    /**
     * What is asked for: the editor's code navigation, answered as cards on the Map. A kind that {@link #leads}
     * answers where the asked name leads (its definition, its supertypes): the edge runs from the card asked from to
     * the result, and the keyboard follows to the first result card, so a chain of Go to Definition walks the code.
     * The others answer what leads to it (its references, callers, implementations, subtypes): their edges run from
     * the result to the card asked from. Callees lead (the edge runs from the caller) but, like the supertypes, are
     * many: the keyboard stays.
     */
    enum Kind {
        /** Every place that names the declaration. */
        REFERENCES("references", false),
        /** The declarations that call it. */
        CALLERS("callers", false),
        /** The declarations it calls (Call Hierarchy, outgoing). */
        CALLEES("callees", true),
        /** Where the name is defined (Go to Definition). */
        DEFINITION("definition", true),
        /** Where the name is declared (Go to Declaration). */
        DECLARATION("declaration", true),
        /** The declaration of its type (Go to Type Definition). */
        TYPE_DEFINITION("typeDefinition", true),
        /** What implements or overrides it (Go to Implementation). */
        IMPLEMENTATIONS("implementations", false),
        /** The method it overrides, or the class a type extends (Go to Super Method). */
        SUPER_METHOD("superMethod", true),
        /** The types it extends or implements (Type Hierarchy, up). */
        SUPERTYPES("supertypes", true),
        /** The types that extend or implement it (Type Hierarchy, down). */
        SUBTYPES("subtypes", false);

        /** The middle of its message keys, {@code project.map.links.<stem>.…}. */
        final String stem;
        /** Whether it answers where the name leads (see the type). */
        final boolean leads;

        Kind(String stem, boolean leads) {
            this.stem = stem;
            this.leads = leads;
        }

        /**
         * Whether the keyboard follows to its first result, as the editor's caret goes to a definition: the Go to
         * kinds, not the type hierarchy, whose supertypes are asked together with its subtypes, nor the callees, a
         * list of what a declaration calls rather than one place to go.
         */
        boolean goesTo() {
            return leads && this != SUPERTYPES && this != CALLEES;
        }

        /** Whether its result has the asked name too, so the name is selected there (a subtype's is its own). */
        boolean sameName() {
            return this != TYPE_DEFINITION && this != SUPERTYPES && this != SUBTYPES && this != CALLEES;
        }
    }

    /**
     * The card commands of the editor's code navigation (Go to Definition, Find Usages, …), each with the kind it asks
     * for on the Map; Type Hierarchy asks both ways. {@link #CALLEES_COMMAND} is the Map's own: the editor's Call
     * Hierarchy panel turns its direction itself. In the menus' order.
     */
    static final Map<String, List<Kind>> NAVIGATION_COMMANDS = navigationCommands();

    /** Show Callees as Cards typed in a card or on a declaration row: what it calls (no default key). */
    static final String CALLEES_COMMAND = "projectMap.showCallees";

    private static Map<String, List<Kind>> navigationCommands() {
        Map<String, List<Kind>> commands = new LinkedHashMap<>();
        commands.put("lsp.gotoDefinition", List.of(Kind.DEFINITION));
        commands.put("lsp.peekDefinition", List.of(Kind.DEFINITION));
        commands.put("lsp.gotoDeclaration", List.of(Kind.DECLARATION));
        commands.put("lsp.gotoTypeDefinition", List.of(Kind.TYPE_DEFINITION));
        commands.put("lsp.gotoImplementation", List.of(Kind.IMPLEMENTATIONS));
        commands.put("lsp.gotoSuperMethod", List.of(Kind.SUPER_METHOD));
        commands.put("lsp.findReferences", List.of(Kind.REFERENCES));
        commands.put(CALLEES_COMMAND, List.of(Kind.CALLEES));
        return Collections.unmodifiableMap(commands);
    }

    /**
     * Call Hierarchy and Type Hierarchy typed in a card or on a declaration row: the hierarchy as a tree beside the
     * card ({@link MapHierarchyTree}), first the callers or the subtypes, as deep as the reader opens it.
     */
    static final Map<String, Kind> HIERARCHY_COMMANDS =
            Map.of("lsp.callHierarchy", Kind.CALLERS, "lsp.typeHierarchy", Kind.SUBTYPES);

    /** The menus' hierarchy items, in order: Show Call Hierarchy (the callers first), Show Type Hierarchy. */
    static final List<Kind> HIERARCHY_MENU_KINDS = List.of(Kind.CALLERS, Kind.SUBTYPES);

    /** A hierarchy menu item's label: Show Call Hierarchy or Show Type Hierarchy. */
    static String hierarchyMenuLabel(Kind kind) {
        return tr(
                kind == Kind.CALLERS || kind == Kind.CALLEES
                        ? "project.map.hierarchy.showCalls"
                        : "project.map.hierarchy.showTypes");
    }

    /** The menus' Map navigation items, in order: the kinds a card or a declaration row offers. */
    static final List<Kind> MENU_KINDS = List.of(
            Kind.DEFINITION,
            Kind.DECLARATION,
            Kind.TYPE_DEFINITION,
            Kind.IMPLEMENTATIONS,
            Kind.SUPER_METHOD,
            Kind.REFERENCES,
            Kind.CALLERS,
            Kind.CALLEES,
            Kind.SUPERTYPES,
            Kind.SUBTYPES);

    /** A menu item's label for {@code kind}. */
    static String menuLabel(Kind kind) {
        return switch (kind) {
            case REFERENCES -> tr("project.map.links.showReferences");
            case CALLERS -> tr("project.map.links.showCallers");
            default -> tr("project.map.links." + kind.stem + ".show");
        };
    }

    /** What the status line says while {@code kind} of {@code name} (null: not known yet) is being looked up. */
    static String findingText(Kind kind, @Nullable String name) {
        boolean unnamed = name == null || name.isBlank();
        return switch (kind) {
            case REFERENCES ->
                unnamed
                        ? tr("project.map.links.findingReferencesUnnamed")
                        : tr("project.map.links.findingReferences", name);
            case CALLERS ->
                unnamed ? tr("project.map.links.findingCallersUnnamed") : tr("project.map.links.findingCallers", name);
            default ->
                unnamed
                        ? tr("project.map.links.findingUnnamed")
                        : tr("project.map.links." + kind.stem + ".finding", name);
        };
    }

    /** What the status line says when nothing of {@code kind} was found. */
    static String noneText(Kind kind, @Nullable String name) {
        boolean unnamed = name == null || name.isBlank();
        return switch (kind) {
            case REFERENCES ->
                unnamed ? tr("project.map.links.noReferencesUnnamed") : tr("project.map.links.noReferences", name);
            case CALLERS ->
                unnamed ? tr("project.map.links.noCallersUnnamed") : tr("project.map.links.noCallers", name);
            default ->
                unnamed ? tr("project.map.links.noneUnnamed") : tr("project.map.links." + kind.stem + ".none", name);
        };
    }

    /** The status line's summary of an answer: {@code total} places in {@code groups} cards, {@code more} listed. */
    static String foundText(Kind kind, int total, @Nullable String name, int groups, int more) {
        String key = switch (kind) {
            case REFERENCES -> "project.map.links.foundReferencesChip";
            case CALLERS -> "project.map.links.foundCallersChip";
            default -> "project.map.links." + kind.stem + ".found";
        };
        return tr(key, total, name == null ? "" : name, groups, more);
    }

    /** The "+N more" chip's accessible text. */
    static String moreText(Kind kind, int more, @Nullable String name) {
        String key = switch (kind) {
            case REFERENCES -> "project.map.links.moreReferences";
            case CALLERS -> "project.map.links.moreCallers";
            default -> "project.map.links.moreFound";
        };
        return tr(key, more, name == null ? "" : name);
    }

    /** How the places were found: by a language server, or by matching the name (edges dashed, "by name"). */
    enum Via {
        SERVER,
        NAME
    }

    /**
     * A question: {@code kind} of the declaration at the 0-based {@code line} and {@code column} of {@code file} — a
     * negative column means "{@code name} on that line" — with the editor's {@code text} of the file when a tab has
     * it open (else it is read from disk).
     */
    record Request(
            Kind kind,
            Path file,
            int line,
            int column,
            @Nullable String name,
            @Nullable String text) {}

    /**
     * One place found: a reference's position, or a caller's declaration ({@code name} is then the caller's, and
     * {@code count} its call sites).
     */
    record Hit(
            Path file,
            int line,
            int column,
            int count,
            @Nullable String name) {}

    /**
     * What a {@link Source} found: the places, how, whether it stopped short (a budget), and what the user should be
     * told besides (no server ran, a request failed).
     */
    record Answer(
            List<Hit> hits,
            Via via,
            boolean partial,
            @Nullable String note,
            @Nullable String name) {
        Answer {
            hits = hits == null ? List.of() : List.copyOf(hits);
        }

        /** Nothing found, with why. */
        static Answer none(Via via, @Nullable String note) {
            return none(via, note, null);
        }

        /** Nothing found for {@code name}, with why (C12: the status names what was asked about). */
        static Answer none(Via via, @Nullable String note, @Nullable String name) {
            return new Answer(List.of(), via, false, note, name);
        }
    }

    /**
     * Quick Documentation at a place: the server's hover text (Markdown), or null with why there is none, and the
     * name it was asked about.
     */
    record Hover(
            @Nullable String markdown,
            @Nullable String note,
            @Nullable String name) {}

    /** Where the places come from; {@link ProjectMapLinkSearch} is the editor's. */
    @FunctionalInterface
    interface Source {
        /** Answers {@code request} about a file under {@code root} by calling {@code answer} once, on the FX thread. */
        void find(Path root, Request request, Consumer<Answer> answer);

        /**
         * Whether asking {@code kind} about {@code file} can find anything now — its running server answers it, or
         * the name is matched in a language with declarations — so a menu offers only what fits the file: a
         * {@code pom.xml} has no callers. Starts nothing. Every kind by default.
         */
        default boolean offers(Path file, Kind kind) {
            return true;
        }

        /** Whether Quick Documentation of {@code file} can answer now: its running server documents. Yes by default. */
        default boolean documents(Path file) {
            return true;
        }

        /**
         * Whether the editor's {@code commandId} (Go to Definition, Call Hierarchy, …) fits {@code file}: what its
         * running server answers, else whether the editor would have a server or a name match for its language.
         */
        default boolean editorOffers(Path file, String commandId) {
            return true;
        }

        /** Quick Documentation at {@code request}'s place, answered once on the FX thread; none by default. */
        default void hover(Path root, Request request, Consumer<Hover> answer) {
            answer.accept(new Hover(null, tr("project.map.links.hover.noServer"), request.name()));
        }

        /**
         * Keeps {@code file}, whose text is {@code text}, before its running language server and tells {@code
         * problems} its diagnostics — the ones known now, then each new set — on the FX thread; the handle that stops.
         * Null when no server runs for it: nothing is started. None by default.
         */
        default @Nullable Runnable watchProblems(Path file, String text, Consumer<List<LspDiagnostic>> problems) {
            return null;
        }

        /**
         * How many times each of {@code declarations} of {@code file} is used, by declaration line, given once on
         * the FX thread; null when no running server can say (nothing is started). Map code browser gap 11. Once
         * {@code wanted} says false (asked again since, or the file no longer shown) nothing more is sent to the
         * server, and the answer may never come.
         */
        default void usages(
                Path file,
                List<MapUsageCounts.Declaration> declarations,
                BooleanSupplier wanted,
                Consumer<java.util.@Nullable Map<Integer, Integer>> answer) {
            answer.accept(null);
        }

        /**
         * Which of {@code declarations} of {@code file} override something ({@link MapUsageCounts#OVERRIDES}) or are
         * overridden ({@link MapUsageCounts#IMPLEMENTED}), by declaration line, given once on the FX thread; null when
         * no running server can say (nothing is started). Stops sending once {@code wanted} says false. Round 3, item 4.
         */
        default void markers(
                Path file,
                List<MapUsageCounts.Declaration> declarations,
                BooleanSupplier wanted,
                Consumer<java.util.@Nullable Map<Integer, Integer>> answer) {
            answer.accept(null);
        }

        /**
         * The semantic tokens of {@code file} — {@code lineCount} lines, its last {@code lastLineLength} long — from
         * the server that holds it (a card lends it), once on the FX thread; none without one (nothing is started).
         */
        default void semanticTokens(
                Path file, int lineCount, int lastLineLength, Consumer<List<SemanticToken>> tokens) {
            tokens.accept(List.of());
        }

        /**
         * The inlay hints of {@code file}'s 0-based lines {@code startLine..endLine} from the server that holds it,
         * once on the FX thread; none without one.
         */
        default void inlayHints(
                Path file,
                int startLine,
                int endLine,
                int lineCount,
                int lastLineLength,
                Consumer<List<LspManager.InlayHintSpan>> hints) {
            hints.accept(List.of());
        }
    }

    /**
     * A card to be: the declaration that holds the places (its node in its file's outline), or — for places outside
     * any declaration, or in a file with no outline — the file at its first place. {@code count} places in all;
     * {@code line} is the first (0-based).
     */
    record Group(
            Path file,
            ProjectMapStructure.@Nullable Node declaration,
            String label,
            int line,
            int count,
            @Nullable String mark) {
        Group(Path file, ProjectMapStructure.@Nullable Node declaration, String label, int line, int count) {
            this(file, declaration, label, line, count, null);
        }

        /** The key its card is open under. */
        Path key() {
            ProjectMapStructure.Node node = declaration;
            return node != null ? node.path() : file;
        }
    }

    /** What the links need of the cards ({@link MapCards} implements it). */
    interface Cards {
        /** Result cards opened per question: {@link #MAX_CARDS}, or two fewer than ⋯ → Most Open Cards' bound. */
        default int answerCards() {
            return MAX_CARDS;
        }

        @Nullable
        Path root();

        /** Opens (or brings up) the card of a declaration of an outlined file. */
        @Nullable
        ProjectMapPreview openDeclaration(ProjectMapStructure.Node node);

        /** Opens (or brings up) the card of a whole file; null when it was refused (every card is pinned). */
        @Nullable
        ProjectMapPreview openFile(Path file);

        /** Whether {@code card} is still open. */
        boolean isOpen(ProjectMapPreview card);

        /** The code card open under {@code key}, or null (review 4: a card open before the question is not its own). */
        @Nullable
        ProjectMapPreview card(Path key);

        /** Counts as use of {@code card}: it is not the one evicted to make room for its results. */
        void touch(ProjectMapPreview card);

        void status(String message);

        /** Something the edges meet moved: the connectors are drawn once for the pulse. */
        void connectorsMoved();

        Color accent();

        /** Every column on screen as {@code {x, y, w, h, 1}}. */
        List<double[]> columns();

        void openAt(Path file, int line);

        /**
         * The code was followed from {@code from} to {@code to} (Go to Definition and the other kinds that lead): the
         * keyboard goes to {@code to}, brought into view, and the step is remembered for Back. {@code to} may be
         * {@code from} itself, its caret moved.
         */
        default void follow(ProjectMapPreview from, ProjectMapPreview to) {}

        /**
         * Whether {@code card} is kept rather than replaced by the next Go to from it while a preview: pinned, moved or
         * resized by the user, or its Structure column out.
         */
        default boolean keeps(ProjectMapPreview card) {
            return true;
        }

        /** Closes {@code card} (a preview another Go to replaced). */
        default void close(ProjectMapPreview card) {}

        /** The side {@code card}'s Structure column stands on, or null while it has none: a hierarchy tree goes past it. */
        default CardAttachment.@Nullable Side structureSide(ProjectMapPreview card) {
            return null;
        }

        /** Whether a debugger stop opens its callers' cards too (⋯ "Show Callers as Cards"): the frame chain. */
        default boolean callerCards() {
            return false;
        }
    }

    private final Cards cards;
    private final ProjectMapStructure structure;
    private final Pane canvasHost;
    /** The connector canvas: edge labels go just above it, under every card. */
    private final Node connectorLayer;

    private @Nullable Source source;
    private long requestSequence;
    /** The newest question per card and kind: an older answer is dropped. */
    private final Map<ProjectMapPreview, Map<Kind, Long>> asked = new IdentityHashMap<>();
    /** The edge sets, by the card they were asked from. */
    private final Map<ProjectMapPreview, Map<Kind, EdgeSet>> sets = new IdentityHashMap<>();
    /** Answers waiting for their files' outlines. */
    private final List<Pending> pending = new ArrayList<>();
    /** Result cards to place beside the card they were asked from, by key, until placed. */
    private final Map<Path, ProjectMapPreview> placeBeside = new HashMap<>();
    /** The answer whose result card is opening now: its card and its other results are not evicted for it (C4). */
    private @Nullable EdgeSet filling;
    /** The hierarchy trees, by the card they were asked from (one each). */
    private final Map<ProjectMapPreview, MapHierarchyTree> trees = new IdentityHashMap<>();
    /**
     * The cards a hierarchy tree's rows opened, by the card the tree was asked from: kept while that card is open, as
     * an answer's result cards are, so no folder closing on the map closes them.
     */
    private final Map<ProjectMapPreview, Set<ProjectMapPreview>> treeOpened = new IdentityHashMap<>();
    /**
     * Go to results that are previews (Map code browser gap 6): the next Go to from one, while nothing keeps it, opens
     * its result where it stands and closes it, so following the code does not leave a card per step.
     */
    private final Set<ProjectMapPreview> previewCards = Collections.newSetFromMap(new IdentityHashMap<>());
    /** Where the result of a Go to from a preview goes, by its key: that preview's bounds as drawn. */
    private final Map<Path, double[]> takePlace = new HashMap<>();
    /** A hierarchy tree's levels waiting for their files' outlines. */
    private final List<LevelWaiting> levels = new ArrayList<>();

    MapCardLinks(Cards cards, ProjectMapStructure structure, Pane canvasHost, Node connectorLayer) {
        this.cards = cards;
        this.structure = structure;
        this.canvasHost = canvasHost;
        this.connectorLayer = connectorLayer;
    }

    /** Where questions are answered; null takes the menu items away. */
    void setSource(@Nullable Source source) {
        this.source = source;
    }

    /** Where questions are answered, or null. */
    @Nullable
    Source source() {
        return source;
    }

    /** Whether questions can be asked (the menu items are shown). */
    boolean available() {
        return source != null;
    }

    /**
     * Asks {@code request} for the card {@code from}: the answer opens result cards beside it, with edges to it. A
     * question asked again of the same card and kind replaces the earlier one's edges (its cards stay open).
     */
    void show(ProjectMapPreview from, Request request) {
        Source answering = source;
        Path root = cards.root();
        if (answering == null || root == null || !cards.isOpen(from)) {
            return;
        }
        if (!request.kind().goesTo()) {
            keepCard(from); // asked something else: a card the reader works with, not a preview
        }
        long id = ++requestSequence;
        asked.computeIfAbsent(from, ignored -> new EnumMap<>(Kind.class)).put(request.kind(), id);
        // A file card's name is found only once its text is read: until then the status names no file (C12).
        cards.status(findingText(request.kind(), request.name()));
        answering.find(root, request, answer -> answered(from, request, id, answer));
    }

    private void answered(ProjectMapPreview from, Request request, long id, Answer answer) {
        Map<Kind, Long> newest = asked.get(from);
        if (newest == null || !Objects.equals(newest.get(request.kind()), id) || !cards.isOpen(from)) {
            return; // asked again since, or the card was closed
        }
        String name = answer.name() != null ? answer.name() : request.name();
        if (answer.hits().isEmpty()) {
            String none = noneText(request.kind(), name);
            String note = answer.note();
            cards.status(note == null ? none : note + " " + none);
            return;
        }
        Pending waiting = new Pending(from, request, id, answer, name);
        Path root = cards.root();
        for (Path file : filesInOrder(answer.hits(), root)) {
            if (waiting.outlined.size() >= MAX_OUTLINED_FILES) {
                break;
            }
            if (!structure.supports(file)) {
                continue;
            }
            waiting.outlined.add(file);
            structure.ensure(file);
            if (structure.view(file).problem() == ProjectMapStructure.Problem.LOADING) {
                waiting.waitingFor.add(file);
            }
        }
        if (waiting.waitingFor.isEmpty()) {
            finish(waiting);
            return;
        }
        pending.add(waiting);
        waiting.timeout.setOnFinished(event -> {
            if (pending.remove(waiting)) {
                finish(waiting);
            }
        });
        waiting.timeout.playFromStart();
    }

    /** The files an answer's places are in, in path order (the order its groups are listed in). */
    private static List<Path> filesInOrder(List<Hit> hits, @Nullable Path root) {
        Set<Path> files = new LinkedHashSet<>();
        sorted(hits, root).forEach(hit -> files.add(hit.file()));
        return List.copyOf(files);
    }

    private static List<Hit> sorted(List<Hit> hits, @Nullable Path root) {
        List<Hit> ordered = new ArrayList<>(hits);
        ordered.sort(Comparator.comparing((Hit hit) -> relative(root, hit.file()))
                .thenComparingInt(Hit::line)
                .thenComparingInt(Hit::column));
        return ordered;
    }

    private static String relative(@Nullable Path root, Path file) {
        return root != null && file.startsWith(root) ? ProjectWalk.relativize(root, file) : file.toString();
    }

    /** The outline of {@code file} arrived: the questions that waited for it go on once they have all theirs. */
    void outlineChanged(Path file) {
        if (structure.view(file).problem() == ProjectMapStructure.Problem.LOADING) {
            return;
        }
        PlaceWaiting place = placeWaiting;
        if (place != null && place.file().equals(file)) {
            placeArrived(place);
        }
        HitWaiting hit = hitWaiting;
        if (hit != null && hit.file().equals(file)) {
            hitArrived(hit);
        }
        StopWaiting stop = stopWaiting;
        if (stop != null && stop.file().equals(file)) {
            stopArrived(stop);
        }
        ChainWaiting chainWait = chainWaiting;
        if (chainWait != null
                && chainWait.files().remove(file)
                && chainWait.files().isEmpty()) {
            chainArrived(chainWait);
        }
        for (Pending waiting : List.copyOf(pending)) {
            if (waiting.waitingFor.remove(file) && waiting.waitingFor.isEmpty()) {
                pending.remove(waiting);
                waiting.timeout.stop();
                finish(waiting);
            }
        }
        for (LevelWaiting waiting : List.copyOf(levels)) {
            if (waiting.waitingFor.remove(file) && waiting.waitingFor.isEmpty()) {
                levels.remove(waiting);
                waiting.timeout.stop();
                finishLevel(waiting);
            }
        }
    }

    /** The files whose outlines the links need kept: those of the questions, and the picked place, still waiting. */
    Set<Path> outlineFiles() {
        Set<Path> files = new LinkedHashSet<>();
        pending.forEach(waiting -> files.addAll(waiting.outlined));
        levels.forEach(waiting -> files.addAll(waiting.outlined));
        PlaceWaiting place = placeWaiting;
        if (place != null) {
            files.add(place.file());
        }
        HitWaiting hit = hitWaiting;
        if (hit != null) {
            files.add(hit.file());
        }
        StopWaiting stop = stopWaiting;
        if (stop != null) {
            files.add(stop.file());
        }
        ChainWaiting chainWait = chainWaiting;
        if (chainWait != null) {
            files.addAll(chainWait.files());
        }
        return files;
    }

    private void finish(Pending waiting) {
        ProjectMapPreview from = waiting.from;
        Map<Kind, Long> newest = asked.get(from);
        if (newest == null || !Objects.equals(newest.get(waiting.request.kind()), waiting.id) || !cards.isOpen(from)) {
            return;
        }
        Path root = cards.root();
        List<Group> groups = group(
                waiting.answer.hits(),
                waiting.answer.via(),
                waiting.request,
                waiting.name,
                file -> waiting.outlined.contains(file) ? outlineOf(file) : null,
                root);
        Path fromKey = from.range() == null ? from.path() : null;
        Kind kind = waiting.request.kind();
        // Where the name leads may be on the card asked from (a definition further down the same file): the card
        // goes there rather than opening itself again.
        Group here = kind.leads
                ? groups.stream()
                        .filter(group -> shows(from, group))
                        .findFirst()
                        .orElse(null)
                : null;
        groups = linksRank(
                groups.stream()
                        .filter(group -> !group.key().equals(fromKey) && !isCardOf(from, group))
                        .filter(group -> !kind.leads || !shows(from, group))
                        .toList(),
                waiting.request.file(),
                root);
        if (groups.isEmpty() && here != null) {
            cards.follow(from, from); // where its caret was, for Back, before it moves
            from.linksRevealPlace(here.line(), markOf(kind, here, waiting.name));
            String note = waiting.answer.note();
            String summary = foundText(kind, here.count(), waiting.name, 1, 0);
            cards.status((note == null ? "" : note + " ") + summary);
            return;
        }
        EdgeSet set = replaceSet(from, kind, waiting.answer.via(), waiting.name);
        set.hits = waiting.answer.hits();
        set.groups = groups;
        int opened = 0;
        boolean refused = false;
        ProjectMapPreview first = null;
        // A Go to from a preview opens its result where the preview stands, and closes the preview (gap 6).
        boolean replacing = kind.goesTo() && reusable(from);
        for (Group group : groups) {
            if (opened < cards.answerCards() && !refused) {
                if (replacing && opened == 0 && cards.card(group.key()) == null) {
                    takePlace.put(group.key(), MapCards.drawnBounds(from));
                }
                Opened done = set.open(group);
                takePlace.remove(group.key());
                if (done == Opened.OPENED) {
                    if (first == null && !set.edges.isEmpty()) {
                        first = set.edges.getLast().target;
                    }
                    opened++;
                } else if (done == Opened.REFUSED) {
                    refused = true; // no room (pinned cards): it and every later place go on the chip (C4)
                    set.more.add(group);
                }
            } else {
                set.more.add(group);
            }
        }
        set.updateChip();
        String replaced = "";
        if (kind.goesTo() && first != null) {
            boolean fresh = set.owned.contains(first);
            if (fresh) {
                previewCards.add(first);
                first.setPreview(true);
            }
            cards.follow(from, first); // the keyboard follows the code: F12 again goes on from there
            if (replacing && fresh && set.edges.size() == 1 && set.more.isEmpty()) {
                // The preview gives way: its result is the answer of the card the preview was found from, if any.
                set.owned.remove(first);
                EdgeSet holder = ownerOf(from);
                if (holder != null) {
                    holder.owned.add(first);
                }
                cards.close(from);
                replaced = " " + tr("project.map.links.previewReplaced");
            }
        }
        int total = groups.stream().mapToInt(Group::count).sum();
        String summary = foundText(kind, total, waiting.name, groups.size(), set.more.size());
        String note = waiting.answer.note();
        String partial = waiting.answer.partial() ? " " + tr("project.map.links.partial") : "";
        String noRoom = refused ? " " + tr("project.map.links.noRoom") : "";
        cards.status((note == null ? "" : note + " ") + summary + noRoom + partial + replaced);
        cards.connectorsMoved();
    }

    /** Whether a Go to from {@code card} replaces it: a preview nothing keeps, asked nothing else, with no tree. */
    private boolean reusable(ProjectMapPreview card) {
        if (!previewCards.contains(card) || cards.keeps(card) || trees.containsKey(card)) {
            return false;
        }
        Map<Kind, EdgeSet> of = sets.get(card);
        return of == null || of.keySet().stream().allMatch(Kind::goesTo);
    }

    /** {@code card} is no preview any more: the next Go to from it opens beside it. */
    void keepCard(ProjectMapPreview card) {
        if (previewCards.remove(card)) {
            card.setPreview(false);
        }
    }

    /** Whether {@code card} is a preview a Go to from it may replace. */
    boolean isPreview(ProjectMapPreview card) {
        return previewCards.contains(card);
    }

    /** Where the Go to result of {@code key} goes when it replaces a preview, as drawn; null otherwise. Takes it. */
    double @Nullable [] takePlace(Path key) {
        return takePlace.remove(key);
    }

    /** The answer that opened {@code card}, or null. */
    private @Nullable EdgeSet ownerOf(ProjectMapPreview card) {
        for (Map<Kind, EdgeSet> of : sets.values()) {
            for (EdgeSet set : of.values()) {
                if (set.owned.contains(card)) {
                    return set;
                }
            }
        }
        return null;
    }

    /**
     * The groups in the order their cards open: those outside test folders and test files before the
     * rest (unless the question was asked from a test), then nearest the asked file's folder — the most path
     * segments in common — then in path and line order. A popular name's first cards are the code beside it, not
     * whatever the file walk met first. Pure.
     */
    static List<Group> linksRank(List<Group> groups, Path asked, @Nullable Path root) {
        boolean fromTest = linksLooksLikeTest(relative(root, asked));
        Path near = asked.getParent();
        List<Group> ranked = new ArrayList<>(groups);
        ranked.sort(Comparator.comparingInt(
                        (Group group) -> !fromTest && linksLooksLikeTest(relative(root, group.file())) ? 1 : 0)
                .thenComparingInt(group -> -linksShared(near, group.file().getParent())));
        return ranked; // a stable sort: path and line order within each rank
    }

    /** How many leading path segments {@code a} and {@code b} share (0 when either is null). Pure. */
    static int linksShared(@Nullable Path a, @Nullable Path b) {
        if (a == null || b == null) {
            return 0;
        }
        int shared = 0;
        int count = Math.min(a.getNameCount(), b.getNameCount());
        while (shared < count && a.getName(shared).equals(b.getName(shared))) {
            shared++;
        }
        return shared;
    }

    /** Folder names that hold tests. */
    private static final Set<String> TEST_FOLDERS =
            Set.of("test", "tests", "__tests__", "spec", "specs", "testdata", "testing");

    /**
     * Whether a project-relative path ({@code /}-separated) looks like a test: a folder named for tests on the way, or
     * a file named {@code FooTest.java}, {@code foo_test.go}, {@code test_foo.py}, {@code foo.test.ts},
     * {@code foo.spec.js}. Pure.
     */
    static boolean linksLooksLikeTest(String relative) {
        String[] parts = relative.replace('\\', '/').split("/");
        for (int i = 0; i < parts.length - 1; i++) {
            if (TEST_FOLDERS.contains(parts[i].toLowerCase(Locale.ROOT))) {
                return true;
            }
        }
        String name = parts.length == 0 ? "" : parts[parts.length - 1];
        int dot = name.indexOf('.');
        String base = dot > 0 ? name.substring(0, dot) : name;
        String rest = dot > 0 ? name.substring(dot) : "";
        return base.length() > 4 && (base.endsWith("Test") || base.endsWith("Tests") || base.endsWith("Spec"))
                || base.endsWith("_test")
                || base.startsWith("test_")
                || rest.startsWith(".test.")
                || rest.startsWith(".spec.");
    }

    /** Whether {@code from} shows {@code group}'s place: its file, and the line among those it holds. */
    private static boolean shows(ProjectMapPreview from, Group group) {
        if (!group.file().equals(from.path())) {
            return false;
        }
        ProjectMapPreview.Range shown = from.range();
        return shown == null || shown.startLine() <= group.line() && group.line() <= shown.endLine();
    }

    /** Whether {@code group} is the very declaration {@code from} shows (a recursive call, the declaration itself). */
    private static boolean isCardOf(ProjectMapPreview from, Group group) {
        ProjectMapPreview.Range shown = from.range();
        ProjectMapStructure.Node node = group.declaration();
        return shown != null
                && node != null
                && group.file().equals(from.path())
                && node.symbol().line() == shown.line();
    }

    private @Nullable List<ProjectMapStructure.Node> outlineOf(Path file) {
        ProjectMapStructure.View view = structure.view(file);
        return view.problem() == ProjectMapStructure.Problem.NONE ? view.roots() : null;
    }

    /** A place picked with Go to Symbol, waiting for its file's outline to open in its declaration's card. */
    private record PlaceWaiting(
            Path file,
            int line,
            @Nullable String name,
            Consumer<@Nullable ProjectMapPreview> opened,
            PauseTransition timeout) {}

    private @Nullable PlaceWaiting placeWaiting;

    /**
     * Opens the card of {@code file}'s 0-based {@code line} and hands it to {@code opened} (null when refused: every
     * card is pinned) — Go to Symbol and Go to File typed on the Map. The card is the one of the declaration holding
     * the line, as a linked card's answer: an outlinable file's outline is asked for and waited for first (up to
     * {@link #OUTLINE_WAIT}, then the file's card); {@code name} is selected on that line. A negative line opens the
     * whole file at once. A newer place replaces one still waiting.
     */
    void openPlace(Path file, int line, @Nullable String name, Consumer<@Nullable ProjectMapPreview> opened) {
        PlaceWaiting older = placeWaiting;
        if (older != null) {
            older.timeout().stop();
            placeWaiting = null;
        }
        if (line >= 0 && structure.supports(file)) {
            structure.ensure(file);
            if (structure.view(file).problem() == ProjectMapStructure.Problem.LOADING) {
                PauseTransition timeout = new PauseTransition(OUTLINE_WAIT);
                PlaceWaiting waiting = new PlaceWaiting(file, line, name, opened, timeout);
                timeout.setOnFinished(event -> placeArrived(waiting));
                placeWaiting = waiting;
                timeout.playFromStart();
                return;
            }
        }
        opened.accept(openPlaceNow(file, line, name));
    }

    /** {@code waiting}'s outline arrived, or the wait ran out: its card opens now, if it is still the one waiting. */
    private void placeArrived(PlaceWaiting waiting) {
        if (placeWaiting != waiting) {
            return;
        }
        placeWaiting = null;
        waiting.timeout().stop();
        waiting.opened().accept(openPlaceNow(waiting.file(), waiting.line(), waiting.name()));
    }

    // --- A text search's hits on the Map (Map code browser gap 10) -------------------------------------------------

    /** The card the last hit stepped to opened, a preview the next step replaces; null for none. */
    private @Nullable ProjectMapPreview hitPreview;

    /**
     * A text search's hit: the card of the declaration that holds {@code file}'s 0-based {@code line} (the file's
     * when it has none), the first match of {@code mark} from that line selected. Stepping to the next hit replaces
     * the card the last one opened, where it stood, unless something keeps it (moved, pinned, asked from); with
     * {@code keep} the card stays. Nothing opens when every open card is pinned.
     */
    void openSearchHit(Path file, int line, Pattern mark, boolean keep, Consumer<@Nullable ProjectMapPreview> opened) {
        Path normalized = file.toAbsolutePath().normalize();
        HitWaiting older = hitWaiting;
        if (older != null) {
            older.timeout().stop(); // the step before: never opened now
            hitWaiting = null;
        }
        if (structure.supports(normalized)) {
            structure.ensure(normalized); // its declarations, for the card that holds the line
            if (structure.view(normalized).problem() == ProjectMapStructure.Problem.LOADING) {
                PauseTransition timeout = new PauseTransition(OUTLINE_WAIT);
                HitWaiting waiting = new HitWaiting(normalized, line, mark, keep, opened, timeout);
                timeout.setOnFinished(event -> hitArrived(waiting));
                hitWaiting = waiting;
                timeout.playFromStart();
                return;
            }
        }
        openSearchHitNow(normalized, line, mark, keep, opened);
    }

    /** A hit waiting for its file's outline, to open in the card of the declaration that holds it. */
    private record HitWaiting(
            Path file,
            int line,
            Pattern mark,
            boolean keep,
            Consumer<@Nullable ProjectMapPreview> opened,
            PauseTransition timeout) {}

    private @Nullable HitWaiting hitWaiting;

    /** {@code waiting}'s outline arrived, or the wait ran out: its card opens now, if it is still the step waiting. */
    private void hitArrived(HitWaiting waiting) {
        if (hitWaiting != waiting) {
            return;
        }
        hitWaiting = null;
        waiting.timeout().stop();
        openSearchHitNow(waiting.file(), waiting.line(), waiting.mark(), waiting.keep(), waiting.opened());
    }

    private void openSearchHitNow(
            Path normalized, int line, Pattern mark, boolean keep, Consumer<@Nullable ProjectMapPreview> opened) {
        List<ProjectMapStructure.Node> roots = outlineOf(normalized);
        ProjectMapStructure.Node node = roots == null ? null : enclosing(roots, line);
        Path key = node != null ? node.path() : normalized;
        ProjectMapPreview last = hitPreview;
        // The last hit's preview, if nothing keeps it: the new card takes its place.
        ProjectMapPreview previous = last != null && cards.isOpen(last) && reusable(last) ? last : null;
        boolean existed = cards.card(key) != null;
        if (previous != null && !existed) {
            takePlace.put(key, MapCards.drawnBounds(previous));
        }
        ProjectMapPreview card;
        try {
            card = node != null ? cards.openDeclaration(node) : cards.openFile(normalized);
        } finally {
            takePlace.remove(key);
        }
        if (card != null) {
            card.linksRevealPlace(line, mark);
            if (keep) {
                keepCard(card);
            } else if (!existed) {
                previewCards.add(card);
                card.setPreview(true);
            }
            if (previous != null && !existed) {
                cards.close(previous); // never the card just opened: that one did not exist
            }
            hitPreview = keep ? null : card;
        }
        opened.accept(card);
    }

    // --- The debugger's stop on the Map -----------------------------------------------

    /** The card the debugger's last stop opened or marked, or null. */
    private @Nullable ProjectMapPreview stopCard;
    /** The call stack beside {@link #callStackCard}, or null. */
    private @Nullable MapCallStack callStack;

    private @Nullable ProjectMapPreview callStackCard;

    /** A stop waiting for its file's outline, to open in the card of the declaration that holds its line. */
    private record StopWaiting(
            Path file,
            MapDebugStop stop,
            Consumer<DapModels.StackFrameInfo> pick,
            Consumer<ProjectMapPreview> opened,
            PauseTransition timeout) {}

    private @Nullable StopWaiting stopWaiting;

    /**
     * The debugger shows {@code stop}'s frame: the card of the declaration that holds its line (the file's when it has
     * none) marks the line, with the call stack beside it, where picking a frame hands it to {@code pick}. Like a text
     * search's hits, each stop's card is a preview the next one replaces where it stood, unless something keeps it.
     * The keyboard stays where it is. With no frame (the program runs) the mark and the call stack go; a frame with no
     * file the Map can show leaves the card unmarked, its call stack still listed.
     */
    void showStop(MapDebugStop stop, Consumer<DapModels.StackFrameInfo> pick, Consumer<ProjectMapPreview> opened) {
        StopWaiting older = stopWaiting;
        if (older != null) {
            older.timeout().stop();
            stopWaiting = null;
        }
        var frame = stop.frame();
        Path file = frame == null ? null : frame.file();
        if (frame == null || file == null || cards.root() == null) {
            ProjectMapPreview last = stopCard;
            if (last != null && cards.isOpen(last)) {
                last.clearExecutionLine();
                if (frame != null) {
                    showCallStack(last, stop, pick);
                }
            }
            if (frame == null) {
                closeCallStack();
            }
            showChain(stop, null, true); // a frame with no file of its own: its callers in the project still show
            if (stop.ended()) {
                sessionEnded();
            }
            return;
        }
        Path normalized = file.toAbsolutePath().normalize();
        if (frame.line() >= 0 && structure.supports(normalized)) {
            structure.ensure(normalized);
            if (structure.view(normalized).problem() == ProjectMapStructure.Problem.LOADING) {
                PauseTransition timeout = new PauseTransition(OUTLINE_WAIT);
                StopWaiting waiting = new StopWaiting(normalized, stop, pick, opened, timeout);
                timeout.setOnFinished(event -> stopArrived(waiting));
                stopWaiting = waiting;
                timeout.playFromStart();
                return;
            }
        }
        showStopNow(normalized, stop, pick, opened);
    }

    /** {@code waiting}'s outline arrived, or the wait ran out: its card opens now, if it is still the stop waiting. */
    private void stopArrived(StopWaiting waiting) {
        if (stopWaiting != waiting) {
            return;
        }
        stopWaiting = null;
        waiting.timeout().stop();
        showStopNow(waiting.file(), waiting.stop(), waiting.pick(), waiting.opened());
    }

    private void showStopNow(
            Path normalized,
            MapDebugStop stop,
            Consumer<DapModels.StackFrameInfo> pick,
            Consumer<ProjectMapPreview> opened) {
        var frame = stop.frame();
        if (frame == null) {
            return;
        }
        int line = Math.max(0, frame.line());
        List<ProjectMapStructure.Node> roots = outlineOf(normalized);
        ProjectMapStructure.Node node = roots == null ? null : enclosing(roots, line);
        Path key = node != null ? node.path() : normalized;
        ProjectMapPreview last = stopCard;
        ProjectMapPreview previous = last != null && cards.isOpen(last) && reusable(last) ? last : null;
        boolean keepEarlier = cards.callerCards();
        if (keepEarlier) {
            previous =
                    null; // the frame chain shows it still, or keeps it as an earlier stop: neither replaced nor closed
        }
        boolean existed = cards.card(key) != null;
        if (previous != null && !existed) {
            takePlace.put(key, MapCards.drawnBounds(previous));
        } else if (keepEarlier && !existed && last != null && cards.isOpen(last)) {
            placeBeside.put(key, last); // the next stop's card beside the last one's, as a callee's beside its caller
        }
        ProjectMapPreview card;
        try {
            card = node != null ? cards.openDeclaration(node) : cards.openFile(normalized);
        } finally {
            takePlace.remove(key);
            placeBeside.remove(key);
        }
        if (last != null && last != card && cards.isOpen(last)) {
            if (keepEarlier && !chainWants(stop, last)) {
                retire(last); // an earlier stop: its line and values stay, dimmed
            } else {
                last.clearExecutionLine();
            }
        }
        if (card == null) {
            return; // every card pinned: the status line says so
        }
        if (!existed) {
            previewCards.add(card);
            card.setPreview(true);
        }
        card.linksRevealPlace(line, null);
        card.setExecutionLine(line, stop.exception());
        if (previous != null && previous != card && !existed) {
            if (callStackCard == previous) {
                closeCallStack();
            }
            cards.close(previous); // never the card just opened: that one did not exist
        }
        stopCard = card;
        showCallStack(card, stop, pick);
        cards.touch(card);
        showChain(stop, card, true);
        opened.accept(card);
    }

    /** Lists {@code stop}'s call stack beside {@code card}, moving the column there from another card. */
    private void showCallStack(ProjectMapPreview card, MapDebugStop stop, Consumer<DapModels.StackFrameInfo> pick) {
        var frame = stop.frame();
        if (frame == null || stop.stack().isEmpty()) {
            closeCallStack();
            return;
        }
        MapCallStack column = callStack;
        if (column == null || callStackCard != card) {
            closeCallStack();
            column = new MapCallStack(
                    card,
                    canvasHost,
                    pick,
                    () -> {
                        closeCallStack();
                        card.focusContent();
                    },
                    () -> cards.touch(card),
                    cards::connectorsMoved);
            callStack = column;
            callStackCard = card;
            column.show(cards.structureSide(card) != CardAttachment.Side.LEFT, false);
        }
        column.show(stop.stack(), frame.id());
        cards.connectorsMoved();
    }

    /** Takes the call stack away, if shown (× or Escape on it shows it again at the next stop). */
    void closeCallStack() {
        MapCallStack shown = callStack;
        callStack = null;
        callStackCard = null;
        if (shown != null) {
            shown.dispose();
            cards.connectorsMoved();
        }
    }

    /**
     * Whether the debugger is paused on {@code card}: it is the stop card, marking the stop's line or with the call
     * stack beside it. Such a card stays while its folder is not open on the Map (the next stop replaces it, a resume
     * lets it go), or every reload's orphan check would close the card a stop just opened.
     */
    boolean holdsStop(Region card) {
        ProjectMapPreview stop = stopCard;
        return stop != null && card == stop && (stop.executionLine() >= 0 || callStackCard == card)
                || chain.stream()
                        .anyMatch(shown -> shown.card() == card && shown.card().executionLine() >= 0)
                || earlier.contains(card);
    }

    // --- The debugger's frame chain (Map gaps round 4, item 1) ---------------------------

    /**
     * A frame of the frame chain on the Map: its card, its index in the stop's stack, its 0-based line, and whether the
     * card is a caller's the chain opened or found ({@code caller}) rather than the stop card.
     */
    record ChainFrame(ProjectMapPreview card, DapModels.StackFrameInfo frame, int index, int line, boolean caller) {}

    /** A frame the chain shows, before its card opens: where it is, and the card it goes in ({@code key}). */
    private record ChainTarget(
            DapModels.StackFrameInfo frame,
            int index,
            Path file,
            int line,
            ProjectMapStructure.@Nullable Node node,
            Path key) {}

    /**
     * The frames shown as cards, top first — the stop card's among them — or, while nothing is paused, those of the
     * last stop, unmarked (the next stop closes the ones it does not want).
     */
    private List<ChainFrame> chain = List.of();

    /** Counts the stops the chain showed: a frame's values answered for an earlier one are dropped. */
    private int chainStop;

    /** The chain's cards while it opens them, the stop card's too: none is evicted to make room for another. */
    private final Set<ProjectMapPreview> chainOpening = Collections.newSetFromMap(new IdentityHashMap<>());

    /** A stop whose chain is shown again once the outlines of {@code files} arrive, or its wait runs out. */
    private record ChainWaiting(MapDebugStop stop, Set<Path> files, PauseTransition timeout) {}

    private @Nullable ChainWaiting chainWaiting;

    /** The arrows drawn last, each {@code {x1, y1, x2, y2, direct}}: caller's card to callee's. For tests. */
    private List<double[]> chainDrawn = List.of();

    /**
     * Shows {@code stop}'s frame chain: each frame of the project on the stack (at most {@link MapFrameChain#MAX_CARDS})
     * in the card of the declaration that holds its line — a preview, opened beside its callee's card — that marks the
     * call, grey, the one the debugger shows being {@code shownCard} with its own mark; each card paints the locals of
     * its frame. With "Show Callers as Cards" off only {@code shownCard} paints its frame's. Cards of the last stop it
     * no longer wants lose their mark and, previews, close. {@code patient}: a frame whose file's outline is still
     * loading is left out, and the chain is shown again when it arrives (or the wait runs out).
     */
    private void showChain(MapDebugStop stop, @Nullable ProjectMapPreview shownCard, boolean patient) {
        ChainWaiting waiting = chainWaiting;
        if (waiting != null) {
            waiting.timeout().stop();
            chainWaiting = null;
        }
        int stopNumber = ++chainStop;
        List<ChainFrame> old = chain;
        DapModels.StackFrameInfo shown = stop.frame();
        if (shown == null) {
            old.forEach(frame -> {
                if (cards.isOpen(frame.card())) {
                    frame.card().clearExecutionLine(); // running: unmarked, kept for the next stop to reuse or close
                }
            });
            chainDrawn = List.of();
            cards.connectorsMoved();
            return;
        }
        List<ChainFrame> now = new ArrayList<>();
        Set<Path> loading = new LinkedHashSet<>();
        chainOpening.clear();
        if (shownCard != null) {
            chainOpening.add(shownCard);
        }
        try {
            ProjectMapPreview beside = null;
            for (ChainTarget target : chainTargets(stop, shownCard)) {
                ProjectMapPreview card;
                if (target.frame().id() == shown.id()) {
                    card = shownCard;
                } else {
                    ChainTarget outlined = withOutline(target);
                    if (patient && outlined == null) {
                        loading.add(target.file());
                        continue;
                    }
                    card = openChainCard(outlined == null ? target : outlined, beside);
                }
                if (card == null) {
                    continue; // no room: every other card pinned
                }
                chainOpening.add(card);
                now.add(new ChainFrame(card, target.frame(), target.index(), target.line(), card != shownCard));
                beside = card;
            }
        } finally {
            chainOpening.clear();
        }
        chain = List.copyOf(now);
        Set<ProjectMapPreview> marked = Collections.newSetFromMap(new IdentityHashMap<>());
        if (shownCard != null) {
            marked.add(shownCard);
        }
        for (ChainFrame frame : now) {
            if (marked.add(frame.card())) { // a recursive call's second frame in one card: the first one's mark
                frame.card().setCallerLine(frame.line());
                frame.card().linksRevealPlace(frame.line(), null);
            }
        }
        earlier.removeIf(marked::contains); // shown again by this stop: live, not earlier
        if (!cards.callerCards()) {
            dismissEarlier();
        }
        for (ChainFrame frame : old) {
            ProjectMapPreview card = frame.card();
            if (frame.caller() && !marked.contains(card) && card != stopCard && cards.isOpen(card)) {
                if (cards.callerCards()) {
                    retire(card); // a caller this stop does not show: kept as an earlier stop
                } else {
                    card.clearExecutionLine();
                    if (reusable(card)) {
                        cards.close(card); // a caller's preview this stop does not show
                    }
                }
            }
        }
        for (ChainFrame frame : now) {
            stop.values().ask(frame.frame(), values -> {
                ProjectMapPreview card = frame.card();
                if (chainStop == stopNumber && cards.isOpen(card) && card.executionLine() == frame.line()) {
                    card.setFrameValues(values, frame.line());
                }
            });
        }
        if (!loading.isEmpty()) {
            ChainWaiting wait = new ChainWaiting(stop, loading, new PauseTransition(OUTLINE_WAIT));
            wait.timeout().setOnFinished(event -> chainArrived(wait));
            chainWaiting = wait;
            wait.timeout().playFromStart();
        }
        cards.connectorsMoved();
    }

    /**
     * The cards of earlier stops still on the Map, the latest first (Debugger Canvas keeps its earlier bubbles): dimmed,
     * each with the line it marked grey and the locals it showed then. At most {@link MapFrameChain#MAX_EARLIER}.
     */
    private final ArrayDeque<ProjectMapPreview> earlier = new ArrayDeque<>();

    /**
     * {@code card}, which the debugger has left, becomes an earlier stop's: its mark and values stay, the card dimmed.
     * Past {@link MapFrameChain#MAX_EARLIER} the oldest one goes — closed when nothing keeps it, else only unmarked.
     */
    private void retire(ProjectMapPreview card) {
        card.markEarlierStop();
        earlier.remove(card);
        earlier.addFirst(card);
        while (earlier.size() > MapFrameChain.MAX_EARLIER) {
            letGo(earlier.removeLast());
        }
    }

    /**
     * The session ended (MAP-7): its earlier stops' cards and its callers' cards go (closed when nothing keeps them,
     * else unmarked), their locals with them, and its last stop card is not an earlier stop of the next run.
     */
    private void sessionEnded() {
        dismissEarlier();
        for (ChainFrame frame : chain) {
            if (frame.caller()) {
                letGo(frame.card());
            }
        }
        chain = List.of();
        chainDrawn = List.of();
        if (cards.callerCards()) {
            stopCard = null; // else the next run's first stop would keep it, dimmed, as one of its earlier stops
        }
        cards.connectorsMoved();
    }

    /** Lets every earlier stop's card go ("Show callers as cards" turned off). */
    private void dismissEarlier() {
        while (!earlier.isEmpty()) {
            letGo(earlier.removeLast());
        }
    }

    private void letGo(ProjectMapPreview card) {
        if (!cards.isOpen(card)) {
            return;
        }
        card.clearExecutionLine();
        if (reusable(card)) {
            cards.close(card);
        }
    }

    /** The earlier stops' cards, the latest first. For tests. */
    List<ProjectMapPreview> earlierStops() {
        return List.copyOf(earlier);
    }

    /** The outlines {@code wait} waited for arrived, or the wait ran out: the chain is shown again, the rest opening. */
    private void chainArrived(ChainWaiting wait) {
        if (chainWaiting != wait) {
            return;
        }
        chainWaiting = null;
        wait.timeout().stop();
        ProjectMapPreview card = stopCard;
        showChain(wait.stop(), card != null && cards.isOpen(card) ? card : null, false);
    }

    /**
     * The frames of {@code stop} the chain shows, top first: those {@link MapFrameChain#frames} picks with "Show
     * Callers as Cards" on, and the frame shown when it has a card ({@code shownCard}) — every one with its card's key
     * as its file's outline has it now.
     */
    private List<ChainTarget> chainTargets(MapDebugStop stop, @Nullable ProjectMapPreview shownCard) {
        DapModels.StackFrameInfo shown = stop.frame();
        Path root = cards.root();
        if (shown == null || root == null) {
            return List.of();
        }
        Path base = root.toAbsolutePath().normalize();
        List<Integer> indexes = new ArrayList<>(
                cards.callerCards()
                        ? MapFrameChain.frames(
                                stop.stack(),
                                shown.id(),
                                file -> file.toAbsolutePath().normalize().startsWith(base),
                                MapFrameChain.MAX_CARDS)
                        : List.of());
        if (shownCard != null) {
            int at = -1;
            for (int i = 0; i < stop.stack().size(); i++) {
                if (stop.stack().get(i).id() == shown.id()) {
                    at = i;
                    break;
                }
            }
            if (at >= 0 && !indexes.contains(at)) {
                indexes.add(at);
                indexes.sort(Comparator.naturalOrder());
            }
        }
        List<ChainTarget> targets = new ArrayList<>();
        for (int index : indexes) {
            DapModels.StackFrameInfo frame = stop.stack().get(index);
            Path file = frame.file();
            if (file == null) {
                continue;
            }
            Path normalized = file.toAbsolutePath().normalize();
            int line = Math.max(0, frame.line());
            List<ProjectMapStructure.Node> roots = outlineOf(normalized);
            ProjectMapStructure.Node node = roots == null ? null : enclosing(roots, line);
            targets.add(new ChainTarget(frame, index, normalized, line, node, node != null ? node.path() : normalized));
        }
        return targets;
    }

    /**
     * {@code target} with its declaration, once its file's outline is in — asked for now if it is not — or as it is
     * when its file has no outline to wait for; null while the outline is still loading.
     */
    private @Nullable ChainTarget withOutline(ChainTarget target) {
        if (target.node() != null || !structure.supports(target.file())) {
            return target;
        }
        structure.ensure(target.file());
        ProjectMapStructure.View view = structure.view(target.file());
        if (view.problem() == ProjectMapStructure.Problem.LOADING) {
            return null;
        }
        ProjectMapStructure.Node node =
                view.problem() == ProjectMapStructure.Problem.NONE ? enclosing(view.roots(), target.line()) : null;
        return node == null
                ? target
                : new ChainTarget(target.frame(), target.index(), target.file(), target.line(), node, node.path());
    }

    /** The card of {@code target}: the one open under its key, else a new preview placed beside {@code beside}. */
    private @Nullable ProjectMapPreview openChainCard(ChainTarget target, @Nullable ProjectMapPreview beside) {
        ProjectMapPreview open = cards.card(target.key());
        if (open != null) {
            return open;
        }
        if (beside != null) {
            placeBeside.put(target.key(), beside);
        }
        ProjectMapPreview card;
        try {
            ProjectMapStructure.Node node = target.node();
            card = node != null ? cards.openDeclaration(node) : cards.openFile(target.file());
        } finally {
            placeBeside.remove(target.key());
        }
        if (card != null) {
            previewCards.add(card);
            card.setPreview(true);
        }
        return card;
    }

    /** Whether {@code stop}'s frame chain shows {@code card} for a frame other than the one shown. */
    private boolean chainWants(MapDebugStop stop, ProjectMapPreview card) {
        DapModels.StackFrameInfo shown = stop.frame();
        return shown != null
                && chainTargets(stop, null).stream()
                        .anyMatch(target -> target.frame().id() != shown.id() && cards.card(target.key()) == card);
    }

    /**
     * Draws the chain's arrows on {@code g}: from each caller's card, at its call, to its callee's card, at the line
     * that runs there — solid when the one called the other, dashed when frames the Map does not show lie between.
     */
    void drawFrameChain(GraphicsContext g) {
        List<double[]> drawn = new ArrayList<>();
        List<ChainFrame> frames = chain;
        g.save();
        g.setStroke(cards.accent());
        g.setFill(cards.accent());
        g.setLineWidth(2);
        for (int i = 1; i < frames.size(); i++) {
            ChainFrame callee = frames.get(i - 1);
            ChainFrame caller = frames.get(i);
            if (caller.card() == callee.card() || !chainShows(caller) || !chainShows(callee)) {
                continue;
            }
            double[] ends = chainEnds(caller, callee);
            boolean direct = MapFrameChain.direct(callee.index(), caller.index());
            if (direct) {
                g.setLineDashes((double[]) null);
            } else {
                g.setLineDashes(6, 5);
            }
            g.strokeLine(ends[0], ends[1], ends[2], ends[3]);
            arrowHead(g, ends);
            drawn.add(new double[] {ends[0], ends[1], ends[2], ends[3], direct ? 1 : 0});
        }
        g.restore();
        chainDrawn = List.copyOf(drawn);
    }

    /** Whether {@code frame}'s card is open, drawn, and still marks its line. */
    private boolean chainShows(ChainFrame frame) {
        ProjectMapPreview card = frame.card();
        return cards.isOpen(card) && card.isVisible() && card.getWidth() > 0 && card.executionLine() == frame.line();
    }

    /**
     * Where an arrow of the chain runs, {@code {x1, y1, x2, y2}}: from the side of the caller's card facing the
     * callee's, at the call, to the near side of the callee's, at its marked line; between their nearest edges when
     * one card stands above the other.
     */
    private static double[] chainEnds(ChainFrame caller, ChainFrame callee) {
        double[] a = MapCards.drawnBounds(caller.card());
        double[] b = MapCards.drawnBounds(callee.card());
        boolean right = b[0] >= a[0] + a[2];
        boolean left = b[0] + b[2] <= a[0];
        if (!right && !left) {
            return edgeEnds(a, b);
        }
        double y1 = caller.card().noteAnchorY(caller.line());
        double y2 = callee.card().noteAnchorY(callee.line());
        return new double[] {
            right ? a[0] + a[2] : a[0],
            Double.isNaN(y1) ? a[1] + a[3] / 2 : y1,
            right ? b[0] : b[0] + b[2],
            Double.isNaN(y2) ? b[1] + b[3] / 2 : y2
        };
    }

    /** The frame chain shown, top first. For tests. */
    List<ChainFrame> frameChain() {
        return chain;
    }

    /** The chain's arrows as last drawn, {@code {x1, y1, x2, y2, direct}}. For tests. */
    List<double[]> frameChainDrawn() {
        return chainDrawn;
    }

    /** The card the debugger's last stop marked, or null. For tests. */
    @Nullable
    ProjectMapPreview stopCard() {
        return stopCard;
    }

    /** The call stack beside the stop card, or null. For tests. */
    @Nullable
    MapCallStack callStack() {
        return callStack;
    }

    private @Nullable ProjectMapPreview openPlaceNow(Path file, int line, @Nullable String name) {
        List<ProjectMapStructure.Node> roots = line < 0 ? null : outlineOf(file);
        ProjectMapStructure.Node node = roots == null ? null : enclosing(roots, line);
        ProjectMapPreview card = node != null ? cards.openDeclaration(node) : cards.openFile(file);
        if (card != null && line >= 0) {
            card.linksRevealPlace(
                    line, name == null || name.isBlank() ? null : ProjectMapLinkSearch.namePattern(name, false));
        }
        return card;
    }

    /**
     * The places of an answer grouped by the declaration that holds them — the deepest of {@code outline}'s
     * declarations whose lines hold the place — in path and line order, each with how many places it holds. A file
     * whose outline is not given (null) or a place outside every declaration groups by file. Matched by name, a
     * place that is itself the declaration of that name (or the asked declaration's own line) is no use and is left
     * out. Pure.
     */
    static List<Group> group(
            List<Hit> hits,
            Via via,
            Request request,
            @Nullable String name,
            Function<Path, @Nullable List<ProjectMapStructure.Node>> outline,
            @Nullable Path root) {
        Map<Path, Group> byKey = new LinkedHashMap<>();
        for (Hit hit : sorted(hits, root)) {
            if (via == Via.NAME
                    && !request.kind().leads
                    && hit.file().equals(request.file())
                    && hit.line() == request.line()) {
                continue; // the declaration asked about
            }
            List<ProjectMapStructure.Node> roots = outline.apply(hit.file());
            ProjectMapStructure.Node node = roots == null ? null : enclosing(roots, hit.line());
            if (via == Via.NAME
                    && !request.kind().leads
                    && node != null
                    && node.symbol().line() == hit.line()
                    && name != null
                    && name.equals(ProjectMapView.followName(node.symbol().label()))) {
                continue; // another declaration of that name: not a use of it
            }
            String caller = hit.name();
            String label = node != null
                    ? node.symbol().label()
                    : caller != null && !caller.isBlank() ? caller : PathDisplay.fileName(hit.file());
            Group group = new Group(hit.file(), node, label, hit.line(), Math.max(1, hit.count()), hit.name());
            byKey.merge(
                    group.key(),
                    group,
                    (held, more) -> new Group(
                            held.file(),
                            held.declaration(),
                            held.label(),
                            held.line(),
                            held.count() + more.count(),
                            held.mark()));
        }
        return List.copyOf(byKey.values());
    }

    /**
     * The innermost declaration among {@code roots} and all their descendants whose own lines hold {@code line} — the
     * one starting nearest above it, then the shortest — or null. The whole outline is searched, not only inside
     * parents that hold the line: a Go type's lines are its struct's, and its methods, listed under it, lie outside
     * them.
     */
    static ProjectMapStructure.@Nullable Node enclosing(List<ProjectMapStructure.Node> roots, int line) {
        ProjectMapStructure.Node found = null;
        int foundStart = Integer.MIN_VALUE;
        int foundEnd = Integer.MAX_VALUE;
        ArrayDeque<ProjectMapStructure.Node> todo = new ArrayDeque<>(roots);
        while (!todo.isEmpty()) {
            ProjectMapStructure.Node node = todo.pop();
            ProjectMapModel.Symbol symbol = node.symbol();
            int start = Math.min(symbol.startLine(), symbol.line());
            int end = Math.max(symbol.endLine(), symbol.line());
            if (start <= line && line <= end && (start > foundStart || start == foundStart && end <= foundEnd)) {
                found = node; // a tie goes to the later, deeper one: a child listed after its parent
                foundStart = start;
                foundEnd = end;
            }
            List<ProjectMapStructure.Node> children = node.children();
            if (children != null) {
                for (int i = children.size() - 1; i >= 0; i--) {
                    todo.push(children.get(i));
                }
            }
        }
        return found;
    }

    /** The edge set of {@code kind} asked from {@code from}, new: one asked before is taken off (its cards stay). */
    private EdgeSet replaceSet(ProjectMapPreview from, Kind kind, Via via, @Nullable String name) {
        Map<Kind, EdgeSet> of = sets.computeIfAbsent(from, ignored -> new EnumMap<>(Kind.class));
        EdgeSet old = of.remove(kind);
        EdgeSet set = new EdgeSet(from, kind, via, name);
        if (old != null) {
            old.owned.stream().filter(cards::isOpen).forEach(set.owned::add); // asked again: still its cards
            old.dispose();
        }
        of.put(kind, set);
        return set;
    }

    // --- Answers kept in working sets and across a restart (Map code browser gap 9) ------------------------------

    /** How many places of one answer are kept for its list: a working set is a view, not an index. */
    static final int MAX_SAVED_PLACES = 500;

    /** A restored answer's edge to a card not open yet: added when its card is brought back. */
    private record RestoredEdge(EdgeSet set, Group group, boolean owned) {}

    private final Map<Path, List<RestoredEdge>> restoredEdges = new HashMap<>();

    /**
     * The answers asked from {@code card} as a working set or a restart keeps them: each one's kind, how it was found
     * and its name, its groups as ranked (with whether each had an edge, and whether the answer opened its card), and
     * up to {@link #MAX_SAVED_PLACES} of its places, paths relative to {@code root}. What lies outside {@code root} (a
     * library class) is left out.
     */
    List<ProjectMapState.Answer> savedAnswers(ProjectMapPreview card, Path root) {
        Map<Kind, EdgeSet> of = sets.get(card);
        if (of == null) {
            return List.of();
        }
        List<ProjectMapState.Answer> saved = new ArrayList<>();
        for (EdgeSet set : of.values()) {
            ProjectMapState.Answer answer = new ProjectMapState.Answer();
            answer.setKind(set.kind.name());
            answer.setVia(set.via.name());
            answer.setName(set.name);
            List<ProjectMapState.Group> groups = new ArrayList<>();
            for (Group group : set.groups) {
                String key = ProjectMapView.bearingsRelative(root, group.key());
                String file = ProjectMapView.bearingsRelative(root, group.file());
                if (key == null || file == null) {
                    continue;
                }
                Edge edge = set.edges.stream()
                        .filter(e -> e.group == group)
                        .findFirst()
                        .orElse(null);
                ProjectMapState.Group kept = new ProjectMapState.Group();
                kept.setPath(key);
                kept.setFile(file);
                kept.setLabel(group.label());
                kept.setLine(group.line());
                kept.setCount(group.count());
                kept.setMark(group.mark());
                kept.setEdge(edge != null);
                kept.setOwned(edge != null && set.owned.contains(edge.target));
                groups.add(kept);
            }
            answer.setGroups(groups);
            List<ProjectMapState.Place> places = new ArrayList<>();
            for (Hit hit : set.hits) {
                String file = ProjectMapView.bearingsRelative(root, hit.file());
                if (file == null) {
                    continue;
                }
                if (places.size() == MAX_SAVED_PLACES) {
                    break;
                }
                ProjectMapState.Place place = new ProjectMapState.Place();
                place.setFile(file);
                place.setLine(hit.line());
                place.setColumn(hit.column());
                place.setCount(hit.count());
                place.setName(hit.name());
                places.add(place);
            }
            answer.setPlaces(places);
            saved.add(answer);
        }
        return saved;
    }

    /**
     * Brings back {@code answers} — kept by {@link #savedAnswers} — on {@code from}, a card just restored, without
     * asking again: an edge to each of its cards that is open, the others on the chip until their cards come back
     * ({@link #cardRestored}), and its places for its list. An answer of an unknown kind is skipped.
     */
    void restoreAnswers(ProjectMapPreview from, List<ProjectMapState.Answer> answers, Path root) {
        for (ProjectMapState.Answer answer : answers) {
            Kind kind = enumOf(Kind.class, answer.getKind());
            Via via = enumOf(Via.class, answer.getVia());
            if (kind == null || via == null) {
                continue;
            }
            EdgeSet set = replaceSet(from, kind, via, answer.getName());
            List<Hit> hits = new ArrayList<>();
            for (ProjectMapState.Place place : answer.getPlaces()) {
                Path file = ProjectMapView.bearingsResolve(root, place.getFile());
                if (file != null) {
                    hits.add(new Hit(file, place.getLine(), place.getColumn(), place.getCount(), place.getName()));
                }
            }
            set.hits = List.copyOf(hits);
            List<Group> groups = new ArrayList<>();
            for (ProjectMapState.Group kept : answer.getGroups()) {
                Path key = ProjectMapView.bearingsResolve(root, kept.getPath());
                Path file = ProjectMapView.bearingsResolve(root, kept.getFile());
                if (key == null || file == null) {
                    continue;
                }
                ProjectMapStructure.Node node = structure.node(key); // null for a file
                Group group = new Group(file, node, kept.getLabel(), kept.getLine(), kept.getCount(), kept.getMark());
                groups.add(group);
                ProjectMapPreview target = kept.isEdge() ? cards.card(key) : null;
                if (target != null) { // never the card asked from: an answer leads away from it
                    set.addEdge(target, group, kept.isOwned());
                } else {
                    set.more.add(group);
                    if (kept.isEdge()) {
                        restoredEdges
                                .computeIfAbsent(key, ignored -> new ArrayList<>())
                                .add(new RestoredEdge(set, group, kept.isOwned()));
                    }
                }
            }
            set.groups = List.copyOf(groups);
            set.updateChip();
        }
    }

    /** {@code card}, the card of {@code key}, was brought back: the restored answers' edges waiting for it join it. */
    void cardRestored(Path key, ProjectMapPreview card) {
        List<RestoredEdge> waiting = restoredEdges.remove(key);
        if (waiting == null) {
            return;
        }
        for (RestoredEdge edge : waiting) {
            EdgeSet set = edge.set();
            Map<Kind, EdgeSet> of = sets.get(set.from);
            if (of != null && of.get(set.kind) == set && set.more.remove(edge.group())) {
                set.addEdge(card, edge.group(), edge.owned());
                set.updateChip();
            }
        }
    }

    /** Forgets the restored edges still waiting for their cards (every card closed: a working set shown). */
    void forgetRestored() {
        restoredEdges.clear();
    }

    private static <E extends Enum<E>> @Nullable E enumOf(Class<E> type, String name) {
        try {
            return Enum.valueOf(type, name);
        } catch (IllegalArgumentException unknown) {
            return null;
        }
    }

    /** The edge sets stuck on {@code card} (its questions' answers), and its hierarchy tree. */
    List<CardAttachment> attachments(ProjectMapPreview card) {
        Map<Kind, EdgeSet> of = sets.get(card);
        List<CardAttachment> all = new ArrayList<>(of == null ? List.of() : of.values());
        if (of != null) {
            of.values().stream().map(set -> set.list).filter(Objects::nonNull).forEach(all::add);
        }
        MapHierarchyTree tree = trees.get(card);
        if (tree != null) {
            all.add(tree);
        }
        MapCallStack stack = callStack;
        if (stack != null && callStackCard == card) {
            all.add(stack);
        }
        return all;
    }

    /** Every edge set and hierarchy tree. */
    List<CardAttachment> allAttachments() {
        List<CardAttachment> all = new ArrayList<>();
        sets.values().forEach(of -> all.addAll(of.values()));
        sets.values()
                .forEach(of -> of.values().stream()
                        .map(set -> set.list)
                        .filter(Objects::nonNull)
                        .forEach(all::add));
        all.addAll(trees.values());
        MapCallStack stack = callStack;
        if (stack != null) {
            all.add(stack);
        }
        return all;
    }

    /**
     * {@code card} closed: its edge sets go, any question it asked is forgotten, and the edge to it from another
     * card's answer goes. Returns the result cards its answers opened, which close with it unless pinned (review 4,
     * C11: they no longer linger until an unrelated reload closes them all at once).
     */
    List<ProjectMapPreview> cardClosed(ProjectMapPreview card) {
        List<ProjectMapPreview> results = linksEndQuestions(card);
        for (Map<Kind, EdgeSet> of : sets.values()) {
            for (EdgeSet set : of.values()) {
                set.owned.remove(card);
                set.linksDropEdge(card);
            }
        }
        placeBeside.values().removeIf(from -> from == card);
        treeOpened.values().forEach(opened -> opened.remove(card));
        previewCards.remove(card);
        if (callStackCard == card) {
            closeCallStack();
        }
        if (stopCard == card) {
            stopCard = null;
        }
        if (chain.stream().anyMatch(frame -> frame.card() == card)) {
            chain = chain.stream().filter(frame -> frame.card() != card).toList();
        }
        earlier.remove(card);
        return results;
    }

    /**
     * {@code card} now shows another declaration (‹ › stepping): what its questions found was about the
     * declaration it showed, so their edges go and the result cards they opened are returned to be closed, as when it
     * closes; and the edge another card's answer drew to it goes with its link text, though it stays that answer's
     * card (it closes with that answer's card).
     */
    List<ProjectMapPreview> cardChanged(ProjectMapPreview card) {
        List<ProjectMapPreview> results = linksEndQuestions(card);
        for (Map<Kind, EdgeSet> of : sets.values()) {
            for (EdgeSet set : of.values()) {
                set.linksDropEdge(card);
            }
        }
        cards.connectorsMoved();
        return results;
    }

    /** Ends the questions asked from {@code card}: their edge sets go; the result cards they opened are returned. */
    private List<ProjectMapPreview> linksEndQuestions(ProjectMapPreview card) {
        asked.remove(card);
        treeOpened.remove(card);
        MapHierarchyTree tree = trees.remove(card);
        if (tree != null) {
            tree.dispose(); // about the declaration it showed: closed with it, or gone with what it showed
        }
        List<ProjectMapPreview> results = new ArrayList<>();
        Map<Kind, EdgeSet> of = sets.remove(card);
        if (of != null) {
            for (EdgeSet set : of.values()) {
                set.closeList();
                set.owned.stream()
                        .filter(result -> result != card && cards.isOpen(result) && !results.contains(result))
                        .forEach(results::add);
                set.dispose();
            }
        }
        pending.removeIf(waiting -> {
            if (waiting.from == card) {
                waiting.timeout.stop();
                return true;
            }
            return false;
        });
        return results;
    }

    /**
     * Whether a card being opened now for an answer may not be evicted to make room: the card that answer was asked
     * from and the answer's other results (C4: a question no longer evicts its own first results).
     */
    boolean linksKeepsWhileOpening(Region card) {
        EdgeSet set = filling;
        return set != null && (card == set.from || set.owned.contains(card) || set.linksTargets(card))
                || chainOpening.contains(card);
    }

    /** Puts every open answer's "+N more" chip back above the cards (one rose or opened over it: C3). */
    void linksRaiseChips() {
        sets.values()
                .forEach(of -> of.values().forEach(set -> {
                    if (set.chip.isVisible() || !set.more.isEmpty()) {
                        set.chip.toFront();
                    }
                }));
    }

    /** Every card closed (a root change, the window's dispose). */
    void closeAll() {
        sets.values().forEach(of -> of.values().forEach(EdgeSet::dispose));
        sets.clear();
        trees.values().forEach(MapHierarchyTree::dispose);
        trees.clear();
        treeOpened.clear();
        previewCards.clear();
        takePlace.clear();
        levels.forEach(waiting -> waiting.timeout.stop());
        levels.clear();
        asked.clear();
        pending.forEach(waiting -> waiting.timeout.stop());
        pending.clear();
        PlaceWaiting place = placeWaiting;
        if (place != null) {
            place.timeout().stop();
            placeWaiting = null;
        }
        placeBeside.clear();
        closeCallStack();
        stopCard = null;
        chain = List.of();
        chainDrawn = List.of();
        earlier.clear();
        ChainWaiting chainWait = chainWaiting;
        if (chainWait != null) {
            chainWait.timeout().stop();
            chainWaiting = null;
        }
        StopWaiting stop = stopWaiting;
        if (stop != null) {
            stop.timeout().stop();
            stopWaiting = null;
        }
    }

    // --- hierarchy trees (Map code browser gap 4) ------------------------------------------------------------

    /**
     * Shows {@code request}'s hierarchy — its callers, callees, subtypes or supertypes — as a tree beside {@code from},
     * replacing one shown there before, with the keyboard in it. Its first level is asked at once.
     */
    void showHierarchy(ProjectMapPreview from, Request request) {
        Path root = cards.root();
        if (source == null || root == null || !cards.isOpen(from)) {
            return;
        }
        closeSideColumns(from); // one column beside a card: the tree replaces a list
        keepCard(from);
        MapHierarchyTree tree = new MapHierarchyTree(
                from,
                canvasHost,
                request,
                this::askLevel,
                (group, kind, name) -> openFromTree(from, group, kind, name),
                () -> {
                    closeHierarchy(from);
                    from.focusContent();
                },
                () -> cards.touch(from),
                cards::connectorsMoved);
        trees.put(from, tree);
        CardAttachment.Side structure = cards.structureSide(from);
        tree.show(structure != CardAttachment.Side.LEFT); // past the card's Structure column
        cards.touch(from);
        cards.connectorsMoved();
    }

    /** Takes away what stands beside {@code card}: its hierarchy tree and its answers' lists. */
    private void closeSideColumns(ProjectMapPreview card) {
        closeHierarchy(card);
        Map<Kind, EdgeSet> of = sets.get(card);
        if (of != null) {
            of.values().forEach(EdgeSet::closeList);
        }
    }

    /** The list of {@code card}'s answer of {@code kind}, or null. For tests. */
    @Nullable
    MapResultsList list(ProjectMapPreview card, Kind kind) {
        Map<Kind, EdgeSet> of = sets.get(card);
        EdgeSet set = of == null ? null : of.get(kind);
        return set == null ? null : set.list;
    }

    /** Takes {@code from}'s hierarchy tree away, if it has one. */
    void closeHierarchy(ProjectMapPreview from) {
        MapHierarchyTree tree = trees.remove(from);
        if (tree != null) {
            tree.dispose();
            cards.connectorsMoved();
        }
    }

    /** The hierarchy tree beside {@code card}, or null. */
    @Nullable
    MapHierarchyTree hierarchy(ProjectMapPreview card) {
        return trees.get(card);
    }

    /**
     * One level of a hierarchy — for a hierarchy tree and the Symbol Graph card: {@code request}'s answer grouped by the declarations that hold its places, as
     * the cards are — once the outlines of its first files are read — ranked as the cards are, handed to {@code then}.
     */
    void askLevel(Request request, Consumer<MapHierarchyTree.Level> then) {
        Source answering = source;
        Path root = cards.root();
        if (answering == null || root == null) {
            then.accept(new MapHierarchyTree.Level(List.of(), Via.NAME, null, false, request.name()));
            return;
        }
        answering.find(root, request, answer -> {
            String name = answer.name() != null ? answer.name() : request.name();
            if (answer.hits().isEmpty()) {
                then.accept(new MapHierarchyTree.Level(List.of(), answer.via(), answer.note(), answer.partial(), name));
                return;
            }
            LevelWaiting waiting = new LevelWaiting(request, answer, name, then);
            for (Path file : filesInOrder(answer.hits(), cards.root())) {
                if (waiting.outlined.size() >= MAX_OUTLINED_FILES) {
                    break;
                }
                if (!structure.supports(file)) {
                    continue;
                }
                waiting.outlined.add(file);
                structure.ensure(file);
                if (structure.view(file).problem() == ProjectMapStructure.Problem.LOADING) {
                    waiting.waitingFor.add(file);
                }
            }
            if (waiting.waitingFor.isEmpty()) {
                finishLevel(waiting);
                return;
            }
            levels.add(waiting);
            waiting.timeout.setOnFinished(event -> {
                if (levels.remove(waiting)) {
                    finishLevel(waiting);
                }
            });
            waiting.timeout.playFromStart();
        });
    }

    private void finishLevel(LevelWaiting waiting) {
        Path root = cards.root();
        List<Group> groups = group(
                waiting.answer.hits(),
                waiting.answer.via(),
                waiting.request,
                waiting.name,
                file -> waiting.outlined.contains(file) ? outlineOf(file) : null,
                root);
        waiting.then.accept(new MapHierarchyTree.Level(
                linksRank(groups, waiting.request.file(), root),
                waiting.answer.via(),
                waiting.answer.note(),
                waiting.answer.partial(),
                waiting.name));
    }

    /**
     * A row of {@code from}'s hierarchy tree opened: its declaration's card beside {@code from}, at the place —
     * the call in a caller, selected as find selects a match — with the keyboard following (Back returns).
     */
    private void openFromTree(ProjectMapPreview from, Group group, Kind kind, @Nullable String name) {
        if (!cards.isOpen(from)) {
            return;
        }
        ProjectMapStructure.Node node = group.declaration();
        placeBeside.put(group.key(), from);
        ProjectMapPreview card;
        try {
            card = node != null ? cards.openDeclaration(node) : cards.openFile(group.file());
        } finally {
            placeBeside.remove(group.key());
        }
        if (card == null) {
            cards.status(tr("project.map.links.noRoom"));
            return;
        }
        cards.touch(from);
        if (card != from) {
            treeOpened
                    .computeIfAbsent(from, ignored -> Collections.newSetFromMap(new IdentityHashMap<>()))
                    .add(card);
        }
        cards.follow(from, card); // where from's caret was, for Back, before the place moves a caret
        card.linksRevealPlace(group.line(), markOf(kind, group, name));
    }

    /** Whether {@code card} is the result card of an open edge set: it stays while that set's card does. */
    boolean isResult(@Nullable Region card) {
        if (card == null) {
            return false;
        }
        for (Set<ProjectMapPreview> opened : treeOpened.values()) {
            if (opened.contains(card)) {
                return true;
            }
        }
        for (Map<Kind, EdgeSet> of : sets.values()) {
            for (EdgeSet set : of.values()) {
                if (set.owned.contains(card) || set.linksTargets(card)) {
                    return true;
                }
            }
        }
        return false;
    }

    /** The card {@code key}'s card is being opened from (a result, the next stop's), or null: nothing is taken. */
    @Nullable
    ProjectMapPreview sourceOf(Path key) {
        return placeBeside.get(key);
    }

    /**
     * Whether {@code key}'s card is a result card still to be placed beside the card it was asked from. Unlike {@link
     * #besideSource} it takes nothing: a check before the placement does not move the card from beside its source.
     */
    boolean placesBeside(Path key) {
        return placeBeside.containsKey(key);
    }

    /**
     * Where a result card opened for a question goes: beside the card it was asked from, as a card goes beside its
     * row's column. Null for any other card, and once the card has been placed: this takes it, so only the placement
     * itself asks ({@link #placesBeside} only checks).
     */
    MapCards.@Nullable Site besideSource(Path key) {
        ProjectMapPreview from = placeBeside.remove(key);
        if (from == null || !cards.isOpen(from) || !from.isVisible() || from.getWidth() <= 0) {
            return null;
        }
        double[] drawn = MapCards.drawnBounds(from);
        return new MapCards.Site(drawn, drawn, drawn, cards.columns());
    }

    /** How opening a result card went. */
    enum Opened {
        OPENED,
        /** No room: every card that could go is pinned or holds this answer. */
        REFUSED,
        /** Nothing to open: the card asked from closed, or the place is that card. */
        SKIPPED
    }

    /** One edge: a result card, what joins it to the card asked from, and its label. */
    private static final class Edge {
        final ProjectMapPreview target;
        final Group group;
        final Label label = new Label();
        double[] drawn = new double[0];

        Edge(ProjectMapPreview target, Group group) {
            this.target = target;
            this.group = group;
        }
    }

    /**
     * The answer to one question, stuck on the card it was asked from: an edge to each result card, and the "+N
     * more" chip under the card listing the groups that did not get one.
     */
    final class EdgeSet implements CardAttachment {
        final ProjectMapPreview from;
        final Kind kind;
        final Via via;
        final @Nullable String name;
        final List<Edge> edges = new ArrayList<>();
        final List<Group> more = new ArrayList<>();
        /** Every place of the answer, and its groups as ranked: what its list shows (gap 7). */
        List<Hit> hits = List.of();

        List<Group> groups = List.of();
        /** The list of every place, shown by the chip, or null. */
        @Nullable
        MapResultsList list;

        final Button chip = new Button();
        /** The result cards this answer opened (not those open before it): they close with its card (C11). */
        final Set<ProjectMapPreview> owned = Collections.newSetFromMap(new IdentityHashMap<>());

        EdgeSet(ProjectMapPreview from, Kind kind, Via via, @Nullable String name) {
            this.from = from;
            this.kind = kind;
            this.via = via;
            this.name = name;
            chip.getStyleClass().add("project-map-link-more");
            chip.setManaged(false);
            chip.setVisible(false);
            chip.setFocusTraversable(true);
            chip.setMnemonicParsing(false);
            chip.setOnAction(event -> showList());
            canvasHost.getChildren().add(chip);
        }

        /** Opens the card of {@code group} beside the card asked from, with its edge, and says how that went. */
        Opened open(Group group) {
            ProjectMapStructure.Node node = group.declaration();
            if (!cards.isOpen(from)) {
                return Opened.SKIPPED;
            }
            boolean existed = cards.card(group.key()) != null;
            placeBeside.put(group.key(), from);
            ProjectMapPreview card;
            EdgeSet outer = filling;
            filling = this; // the card asked from and this answer's cards are not the ones evicted for it (C4)
            try {
                card = node != null ? cards.openDeclaration(node) : cards.openFile(group.file());
            } finally {
                filling = outer;
            }
            if (card != null && card != from) {
                // At the place itself — the call or the use, selected as find selects a match — now, or once a new
                // card's text is shown and its opening line applied (C2: a declaration card opened at its top).
                card.linksRevealPlace(group.line(), markOf(kind, group, name));
            }
            cards.touch(from); // used: never the card evicted to make room for the next result
            boolean placedHere = !placeBeside.containsKey(group.key()); // a new card, placed beside it
            placeBeside.remove(group.key());
            if (card == null) {
                return Opened.REFUSED;
            }
            if (card == from) {
                return Opened.SKIPPED;
            }
            if (placedHere) {
                card.keepPlacedWidth();
            }
            addEdge(card, group, !existed);
            return Opened.OPENED;
        }

        /**
         * An edge of this answer to {@code card}, the card of {@code group}, with its label and the card's link text;
         * {@code ownedCard}: the answer opened the card, which then closes with the card asked from (C11).
         */
        void addEdge(ProjectMapPreview card, Group group, boolean ownedCard) {
            if (ownedCard) {
                owned.add(card);
            }
            Edge edge = new Edge(card, group);
            edge.label.getStyleClass().addAll("project-map-link-label", via == Via.NAME ? "by-name" : "by-server");
            edge.label.setManaged(false);
            edge.label.setMouseTransparent(true);
            edge.label.setText(edgeText(kind, via, group.count()));
            String description = edgeDescription(kind, via, group.label(), from.title(), group.count());
            edge.label.setAccessibleText(description);
            card.setLinkDescription(description); // after its name, and in its title's tooltip
            int layer = canvasHost.getChildren().indexOf(connectorLayer);
            // Under every card, as the edge itself is: a label never covers a card's text.
            canvasHost.getChildren().add(layer < 0 ? canvasHost.getChildren().size() : layer + 1, edge.label);
            edges.add(edge);
        }

        /** Whether an edge of this answer runs to {@code card}. */
        boolean linksTargets(Region card) {
            return edges.stream().anyMatch(edge -> edge.target == card);
        }

        /** Takes the edge to {@code card} away, with its label and the card's link text. */
        void linksDropEdge(ProjectMapPreview card) {
            edges.removeIf(edge -> {
                if (edge.target != card) {
                    return false;
                }
                canvasHost.getChildren().remove(edge.label);
                card.setLinkDescription(null);
                return true;
            });
        }

        void updateChip() {
            chip.setText(tr("project.map.links.more", more.size()));
            chip.setAccessibleText(moreText(kind, more.size(), name));
            chip.setVisible(!more.isEmpty() && from.isVisible());
            if (!more.isEmpty()) {
                chip.toFront(); // over the result cards that just opened (C3)
                // Its command (KBD-01), with the keyboard in the card: the list of the latest answer with a chip.
                MapButtonCommands.bindIf(from, "projectMap.allPlaces", () -> {
                    if (!chip.isVisible() || !canvasHost.getChildren().contains(chip)) {
                        return false;
                    }
                    chip.fire();
                    return true;
                });
            }
            cards.connectorsMoved();
        }

        /**
         * The chip's list (gap 7): every place of the answer, grouped by file with its line's text, filtered, beside
         * the card asked from — replacing that card's other side column. Picking a place opens its card there.
         */
        void showList() {
            if (!cards.isOpen(from)) {
                return;
            }
            closeSideColumns(from);
            MapResultsList shown = new MapResultsList(
                    from,
                    canvasHost,
                    cards.root(),
                    name == null || name.isBlank() ? tr("project.map.hierarchy.unnamed") : name,
                    this::openPlace,
                    group -> edges.stream().anyMatch(edge -> edge.group.key().equals(group.key())),
                    () -> {
                        closeList();
                        from.focusContent();
                    },
                    () -> cards.touch(from),
                    cards::connectorsMoved);
            list = shown;
            shown.show(cards.structureSide(from) != CardAttachment.Side.LEFT);
            shown.show(hits, groups, Platform::runLater);
            cards.touch(from);
            cards.connectorsMoved();
        }

        /** Takes the list away, if shown. */
        void closeList() {
            MapResultsList shown = list;
            list = null;
            if (shown != null) {
                shown.dispose();
                cards.connectorsMoved();
            }
        }

        /**
         * A place picked in the list: its group's card — opened with its edge, or the one already open — at that very
         * place, the keyboard following. False when there is no room (every other card pinned): it stays listed.
         */
        boolean openPlace(MapResultsList.Place place) {
            Group group = place.group();
            if (!cards.isOpen(from)) {
                return false;
            }
            ProjectMapPreview card = edges.stream()
                    .filter(edge -> edge.group.key().equals(group.key()) && cards.isOpen(edge.target))
                    .map(edge -> edge.target)
                    .findFirst()
                    .orElse(null);
            if (card == null) {
                int before = edges.size();
                Opened done = open(group);
                if (done == Opened.REFUSED) {
                    cards.status(tr("project.map.links.noRoom"));
                    return false;
                }
                more.remove(group);
                updateChip();
                card = done == Opened.OPENED && edges.size() > before ? edges.getLast().target : from;
            }
            card.linksRevealPlace(place.line(), markOf(kind, group, name));
            if (card != from) {
                cards.follow(from, card);
            }
            return true;
        }

        @Override
        public ProjectMapPreview card() {
            return from;
        }

        @Override
        public double reserved(Side side) {
            return 0; // the edges cross the map; the chip sits under the card
        }

        @Override
        public void raise() {
            chip.toFront(); // the labels stay under the cards, with the edges
        }

        @Override
        public boolean contains(@Nullable Node node) {
            for (Node current = node; current != null; current = current.getParent()) {
                if (current == chip) {
                    return true;
                }
            }
            return false;
        }

        @Override
        public double @Nullable [] bounds() {
            return chip.isVisible() && chip.getWidth() > 0
                    ? new double[] {chip.getLayoutX(), chip.getLayoutY(), chip.getWidth(), chip.getHeight()}
                    : null;
        }

        @Override
        public void drawConnectors(GraphicsContext g) {
            edges.removeIf(edge -> {
                if (!cards.isOpen(edge.target)) {
                    canvasHost.getChildren().remove(edge.label); // its card was closed or evicted
                    return true;
                }
                return false;
            });
            boolean shown = from.isVisible() && from.getWidth() > 0;
            double[] a = MapCards.drawnBounds(from);
            placeChip(shown, a);
            g.save();
            g.setStroke(cards.accent());
            g.setFill(cards.accent());
            g.setLineWidth(1.5);
            for (Edge edge : edges) {
                boolean visible = shown && edge.target.isVisible() && edge.target.getWidth() > 0;
                boolean shownNow = visible && !edge.label.isVisible();
                edge.label.setVisible(visible);
                if (!visible) {
                    edge.drawn = new double[0];
                    continue;
                }
                double[] b = MapCards.drawnBounds(edge.target);
                // From the result card to the card asked from ("X calls this"), or the other way for where the code
                // leads ("this is defined there").
                double[] ends = kind.leads ? edgeEnds(a, b) : edgeEnds(b, a);
                edge.drawn = ends;
                if (via == Via.NAME) {
                    g.setLineDashes(6, 5); // by name: dashed
                } else {
                    g.setLineDashes((double[]) null);
                }
                g.strokeLine(ends[0], ends[1], ends[2], ends[3]);
                arrowHead(g, ends);
                if (shownNow || edge.label.getSkin() == null) { // not on every repaint of a pan or a zoom
                    edge.label.applyCss();
                }
                edge.label.autosize();
                double mx = (ends[0] + ends[2]) / 2;
                double my = (ends[1] + ends[3]) / 2;
                edge.label.relocate(mx - edge.label.getWidth() / 2, my - edge.label.getHeight() / 2);
            }
            g.restore();
        }

        private void placeChip(boolean shown, double[] a) {
            boolean visible = shown && !more.isEmpty();
            boolean shownNow = visible && !chip.isVisible();
            chip.setVisible(visible);
            if (!visible) {
                return;
            }
            if (shownNow || chip.getSkin() == null) { // not on every repaint of a pan or a zoom (PERF-10)
                chip.applyCss();
            }
            chip.autosize();
            double y = a[1] - chip.getHeight() - 4; // on the card's top edge, by its title
            if (y < 0) {
                y = a[1] + a[3] + 4; // no room over the card: under it
            }
            chip.relocate(a[0] + 8, y);
        }

        @Override
        public void dispose() {
            if (filling == this) {
                filling = null;
            }
            closeList();
            canvasHost.getChildren().remove(chip);
            edges.forEach(edge -> {
                canvasHost.getChildren().remove(edge.label);
                if (cards.isOpen(edge.target)) {
                    edge.target.setLinkDescription(null); // nothing joins it to that card any more
                }
            });
            edges.clear();
            more.clear();
            cards.connectorsMoved();
        }

        /** Each edge's result card and line as last drawn ({@code {x1, y1, x2, y2}}, empty when hidden). For tests. */
        Map<ProjectMapPreview, double[]> drawnForTest() {
            Map<ProjectMapPreview, double[]> drawn = new IdentityHashMap<>();
            edges.forEach(edge -> drawn.put(edge.target, edge.drawn));
            return drawn;
        }

        /** The labels of the edges, in order. For tests. */
        List<Label> labelsForTest() {
            return edges.stream().map(edge -> edge.label).toList();
        }
    }

    /** The edge sets asked from {@code card}, by kind. For tests. */
    Map<Kind, EdgeSet> setsForTest(ProjectMapPreview card) {
        Map<Kind, EdgeSet> of = sets.get(card);
        return of == null ? Map.of() : Map.copyOf(of);
    }

    /** What an edge's label says: "calls", "references" or "by name", with the count when more than one. */
    static String edgeText(Kind kind, Via via, int count) {
        String word = tr(
                via == Via.NAME
                        ? "project.map.links.edge.byName"
                        : switch (kind) {
                            case CALLERS -> "project.map.links.edge.calls";
                            case REFERENCES -> "project.map.links.edge.references";
                            default -> "project.map.links." + kind.stem + ".edge";
                        });
        return count > 1 ? tr("project.map.links.edge.count", word, count) : word;
    }

    /** What a screen reader hears of an edge, on its label and on its result card. */
    static String edgeDescription(Kind kind, Via via, String target, String source, int count) {
        String key = via == Via.NAME
                ? "project.map.links.accessible.byName"
                : switch (kind) {
                    case CALLERS -> "project.map.links.accessible.calls";
                    case REFERENCES -> "project.map.links.accessible.references";
                    default -> "project.map.links." + kind.stem + ".accessible";
                };
        return tr(key, target, source, count);
    }

    /**
     * What is selected at a result's place: the asked name where the result has it too (a call, a definition), else
     * the result's own name (a subtype, the type of a variable), else nothing (the line is).
     */
    static java.util.regex.@Nullable Pattern markOf(Kind kind, Group group, @Nullable String name) {
        String mark = kind.sameName() ? name : group.mark();
        return mark == null || mark.isBlank() ? null : ProjectMapLinkSearch.namePattern(mark, kind == Kind.CALLERS);
    }

    /**
     * The line between two boxes {@code {x, y, w, h}}: from the edge of {@code from} to the edge of {@code to}, along
     * the line between their middles, as {@code {x1, y1, x2, y2}}. Boxes that overlap give their middles. Pure.
     */
    static double[] edgeEnds(double[] from, double[] to) {
        double fx = from[0] + from[2] / 2;
        double fy = from[1] + from[3] / 2;
        double tx = to[0] + to[2] / 2;
        double ty = to[1] + to[3] / 2;
        double[] start = boxExit(from, fx, fy, tx - fx, ty - fy);
        double[] end = boxExit(to, tx, ty, fx - tx, fy - ty);
        boolean overlap = from[0] < to[0] + to[2]
                && to[0] < from[0] + from[2]
                && from[1] < to[1] + to[3]
                && to[1] < from[1] + from[3];
        return overlap ? new double[] {fx, fy, tx, ty} : new double[] {start[0], start[1], end[0], end[1]};
    }

    /** Where a ray from the middle {@code cx, cy} of {@code box} going {@code dx, dy} leaves the box. */
    private static double[] boxExit(double[] box, double cx, double cy, double dx, double dy) {
        double half = box[2] / 2;
        double halfHeight = box[3] / 2;
        double scale = Double.MAX_VALUE;
        if (Math.abs(dx) > 1e-9) {
            scale = Math.min(scale, half / Math.abs(dx));
        }
        if (Math.abs(dy) > 1e-9) {
            scale = Math.min(scale, halfHeight / Math.abs(dy));
        }
        if (scale == Double.MAX_VALUE) {
            return new double[] {cx, cy};
        }
        return new double[] {cx + dx * scale, cy + dy * scale};
    }

    /** An arrow head at the end of {@code ends}, pointing along it. */
    private static void arrowHead(GraphicsContext g, double[] ends) {
        double angle = Math.atan2(ends[3] - ends[1], ends[2] - ends[0]);
        double size = 8;
        double x = ends[2];
        double y = ends[3];
        g.setLineDashes((double[]) null);
        g.fillPolygon(
                new double[] {x, x - size * Math.cos(angle - 0.45), x - size * Math.cos(angle + 0.45)},
                new double[] {y, y - size * Math.sin(angle - 0.45), y - size * Math.sin(angle + 0.45)},
                3);
    }

    /** A hierarchy tree's level waiting for its files' outlines. */
    private static final class LevelWaiting {
        final Request request;
        final Answer answer;
        final @Nullable String name;
        final Consumer<MapHierarchyTree.Level> then;
        final Set<Path> outlined = new LinkedHashSet<>();
        final Set<Path> waitingFor = new LinkedHashSet<>();
        final PauseTransition timeout = new PauseTransition(OUTLINE_WAIT);

        LevelWaiting(Request request, Answer answer, @Nullable String name, Consumer<MapHierarchyTree.Level> then) {
            this.request = request;
            this.answer = answer;
            this.name = name;
            this.then = then;
        }
    }

    /** An answer waiting for the outlines of its first files. */
    private static final class Pending {
        final ProjectMapPreview from;
        final Request request;
        final long id;
        final Answer answer;
        final @Nullable String name;
        final Set<Path> outlined = new LinkedHashSet<>();
        final Set<Path> waitingFor = new LinkedHashSet<>();
        final PauseTransition timeout = new PauseTransition(OUTLINE_WAIT);

        Pending(ProjectMapPreview from, Request request, long id, Answer answer, @Nullable String name) {
            this.from = from;
            this.request = request;
            this.id = id;
            this.answer = answer;
            this.name = name;
        }
    }
}

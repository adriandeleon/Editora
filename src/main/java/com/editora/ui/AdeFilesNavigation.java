package com.editora.ui;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;

import javafx.animation.PauseTransition;
import javafx.application.Platform;
import javafx.geometry.Point2D;
import javafx.geometry.Pos;
import javafx.scene.AccessibleRole;
import javafx.scene.control.Button;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.MenuButton;
import javafx.scene.control.MenuItem;
import javafx.scene.control.SeparatorMenuItem;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyCodeCombination;
import javafx.scene.input.KeyCombination;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.stage.Popup;

import com.editora.command.KeyDispatcher;
import com.editora.command.KeymapManager;
import com.editora.editops.LineEndings;
import com.editora.editor.ControlNames;
import com.editora.editor.RowReasons;
import com.editora.editor.UiZoom;
import com.editora.editor.markdown.MarkdownRenderer;
import com.editora.lsp.LspManager;
import com.editora.lsp.LspServerRegistry;
import com.editora.project.ProjectServices;
import com.editora.project.ProjectServicesRegistry;
import com.editora.text.LanguageRegistry;
import org.fxmisc.richtext.CodeArea;
import org.fxmisc.richtext.event.MouseOverTextEvent;
import org.fxmisc.richtext.model.TwoDimensional;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * Code navigation in the ADE Files pane's read-only viewer (T4 of docs/ade-ide-tools.md; D4: navigation and quoting
 * only, edits open the IDE). Above the text an <b>outline</b> strip: the folder's language server's document symbols,
 * else the structure the Structure tool window builds without one ({@link StructureOutline}), named by the symbol the
 * caret is in. The mouse resting on a name shows its <b>hover</b>; Ctrl+click (⌘-click on a Mac) goes to its
 * <b>definition</b> in the same viewer, and <b>Back</b> returns; <b>references</b> list under the viewer. <b>Quote in
 * Composer</b> (Ctrl+L, ⌘L) puts the selection in the shown session's composer as a fenced block with its path and
 * lines, unsent. Go to Definition, Find References, Show Hover and Back also answer the keymap's own keys for them
 * while the viewer has the keyboard.
 *
 * <p>Cost: the language server is reached only through a lease on the folder's services ({@link AdePaneHost#lease}),
 * taken while the viewer shows a file a server serves and released when it shows none or the pane hides. The file is
 * opened on the folder's headless manager as the agent's windowless tools open it, so the heavy-server slots and the
 * cold-index queue apply (docs/ade-lsp-memory-2026-12.md), and closed when another file is shown. Without a running
 * server the outline comes from the structure provider and the rest is greyed, with the reason in the strip. While a
 * server starts, its readiness is checked once a second, and only while the file is shown. FX thread.
 */
final class AdeFilesNavigation {

    /** What the navigation needs from the Files pane. */
    interface Pane {
        /** The folder the pane shows, or null. */
        @Nullable
        Path folder();

        /** {@code file} as the pane names it: relative to the folder when inside it. */
        String relative(Path file);

        /** Shows {@code file} in the viewer with its caret at 1-based {@code line} and {@code column}. */
        void show(Path file, int line, int column);

        /** Puts {@code prompt} in the shown session's composer, unsent (Ask the Agent's path, W24). */
        void ask(String prompt);
    }

    /** Where the viewer was before a jump, 1-based: Back returns there. */
    record Place(Path file, int line, int column) {}

    /** A reference or definition found: its file, 0-based line and column, and that line's text ("" unread). */
    record Ref(Path file, int line, int column, String text) {}

    /** What the language server can do for the file shown. Only {@link #READY} answers; the rest say why not. */
    enum Server {
        /** No file, or none read. */
        NONE,
        /** No language server serves this kind of file. */
        UNSERVED,
        /** Language servers are off in Settings. */
        OFF,
        /** The folder's services have no language servers (no lease, or a host without them). */
        UNAVAILABLE,
        /** The file's server did not start: not installed, or the folder is not trusted. */
        NOT_STARTED,
        /** The server is starting, or waiting for a heavy-server slot or its turn to index. */
        STARTING,
        READY
    }

    /** One row of the outline: a symbol, its 0-based line and its depth in the tree. */
    record OutlineRow(String label, @Nullable String kind, int line, int depth) {}

    /** Most references or definitions listed. */
    static final int MAX_REFS = 500;

    /** Most outline rows in the strip's menu. */
    static final int MAX_OUTLINE_ROWS = 400;

    /** Most places Back remembers. */
    static final int MAX_BACK = 50;

    /** How long the mouse rests on a name before its hover is asked for. */
    static final java.time.Duration HOVER_DELAY = java.time.Duration.ofMillis(500);

    /** How often a starting server is checked for readiness while its file is shown. */
    static final javafx.util.Duration READY_CHECK = javafx.util.Duration.seconds(1);

    /** The commands of the keymap the viewer runs itself while it has the keyboard ({@link KeyDispatcher}). */
    static final String DEFINITION = "lsp.gotoDefinition";

    static final String REFERENCES = "lsp.findReferences";
    static final String HOVER = "lsp.hover";
    static final String BACK = "nav.back";

    /** Quote in Composer: Ctrl+L (⌘L on a Mac), Antigravity's key, the viewer's own whatever the keymap binds it to. */
    static final KeyCombination QUOTE_KEY = new KeyCodeCombination(KeyCode.L, KeyCombination.SHORTCUT_DOWN);

    private final AdePaneHost host;
    private final CodeArea viewer;
    private final Pane pane;
    private final AdeViewerGutter gutter;

    private final HBox strip;
    private final Button back = new Button();
    private final MenuButton outlineButton = new MenuButton();
    private final Button quoteButton = new Button();
    private final Label status = new Label();

    private final VBox refsBox;
    private final Label refsTitle = new Label();
    private final ListView<Ref> refs = new ListView<>();
    private final Label refsNote = new Label();

    private final ContextMenu menu = new ContextMenu();
    private final MenuItem definitionItem;
    private final MenuItem referencesItem;
    private final MenuItem hoverItem;
    private final MenuItem backItem;

    private final PauseTransition readyCheck = new PauseTransition(READY_CHECK);
    private final PauseTransition hoverLeave = new PauseTransition(javafx.util.Duration.millis(300));
    private final Deque<Place> history = new ArrayDeque<>();

    /** The file shown and its text (null: unread), or null. */
    private @Nullable Path file;

    private @Nullable String text;
    /** Bumped for each file or text shown: an answer for an earlier one is dropped. */
    private int generation;

    private Server server = Server.NONE;
    private ProjectServicesRegistry.@Nullable Lease lease;
    private @Nullable LspManager lsp;
    /** The file this navigation opened on the server, and the text it sent; null when it opened none. */
    private @Nullable Path opened;

    private String sent = "";
    private List<StructureNode> outline = List.of();
    private boolean outlineFromServer;
    private @Nullable Popup hover;

    AdeFilesNavigation(AdePaneHost host, CodeArea viewer, Pane pane) {
        this.host = host;
        this.viewer = viewer;
        this.pane = pane;
        this.gutter = new AdeViewerGutter(viewer);
        viewer.setParagraphGraphicFactory(gutter);

        back.setGraphic(Icons.chevronLeft());
        back.getStyleClass().addAll("flat", "small", "ade-files-back");
        back.setAccessibleText(tr("ade.filesNav.back"));
        back.setOnAction(e -> back());
        back.setDisable(true);
        outlineButton.setGraphic(Icons.outline());
        outlineButton.getStyleClass().addAll("flat", "small", "ade-files-outline");
        outlineButton.setMinWidth(0);
        outlineButton.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(outlineButton, Priority.SOMETIMES);
        outlineButton.setOnShowing(e -> fillOutlineMenu());
        quoteButton.setText(tr("ade.filesNav.quote"));
        quoteButton.getStyleClass().addAll("flat", "small", "ade-files-quote");
        quoteButton.setMinWidth(Region.USE_PREF_SIZE);
        quoteButton.setOnAction(e -> quote());
        status.getStyleClass().addAll("ade-placeholder", "ade-files-nav-status");
        status.setMinWidth(0);
        status.setMaxWidth(Double.MAX_VALUE);
        status.setFocusTraversable(true); // reachable, so a screen reader reads why the rest is greyed
        status.setAccessibleRole(AccessibleRole.TEXT);
        HBox.setHgrow(status, Priority.ALWAYS);
        strip = UiZoom.spacing(new HBox(back, outlineButton, quoteButton, status), 6);
        strip.setAlignment(Pos.CENTER_LEFT);
        strip.getStyleClass().add("ade-files-nav");
        tips();

        refsTitle.getStyleClass().add("ade-files-refs-title");
        refsTitle.setMinWidth(0);
        refsTitle.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(refsTitle, Priority.ALWAYS);
        Button closeRefs = Icons.button(Icons.closeSmall(), tr("ade.filesNav.refs.close"), this::closeRefs, "flat");
        HBox refsHead = UiZoom.spacing(new HBox(refsTitle, closeRefs), 6);
        refsHead.setAlignment(Pos.CENTER_LEFT);
        refs.getStyleClass().add("ade-files-refs");
        refs.setAccessibleText(tr("ade.filesNav.refs.list"));
        refs.setCellFactory(v -> new RefCell());
        refs.setPrefHeight(160);
        refsNote.getStyleClass().add("ade-placeholder");
        refsNote.setWrapText(true);
        refs.setPlaceholder(refsNote);
        refs.setOnKeyPressed(e -> {
            if (e.getCode() == KeyCode.ENTER && refs.getSelectionModel().getSelectedItem() != null) {
                openRef(refs.getSelectionModel().getSelectedItem());
                e.consume();
            } else if (e.getCode() == KeyCode.ESCAPE) {
                closeRefs();
                e.consume();
            }
        });
        refs.setOnMouseClicked(e -> {
            Ref r = refs.getSelectionModel().getSelectedItem();
            if (e.getButton() == MouseButton.PRIMARY && r != null) {
                openRef(r);
            }
        });
        RowMenus.install(
                refs,
                () -> refs.getSelectionModel().getSelectedItem() != null,
                RowMenus.row(AdePanes.OPEN_SELECTED, Icons.project(), this::openRefInIde),
                RowMenus.row(AdePanes.COPY_SELECTED, "edit.copy", Icons.copy(), this::copyRef));
        RowMenus.onCopyKey(refs, this::copyRef);
        refsBox = UiZoom.spacing(new VBox(refsHead, refs), 4);
        refsBox.getStyleClass().add("ade-files-refs-box");
        AdeFolderPane.shown(refsBox, false);

        definitionItem = RowMenus.row(DEFINITION, null, this::definitionAtCaret);
        referencesItem = RowMenus.row(REFERENCES, Icons.findInFiles(), this::referencesAtCaret);
        hoverItem = RowMenus.row(HOVER, Icons.documentation(), this::hoverAtCaret);
        backItem = RowMenus.row(BACK, Icons.chevronLeft(), this::back);
        MenuItem quoteItem = RowMenus.row(AdePanes.QUOTE_IN_COMPOSER, Icons.attach(), this::quote);
        MenuItem copy = RowMenus.row("edit.copy", Icons.copy(), viewer::copy);
        menu.getItems()
                .setAll(
                        definitionItem,
                        referencesItem,
                        hoverItem,
                        new SeparatorMenuItem(),
                        quoteItem,
                        copy,
                        new SeparatorMenuItem(),
                        backItem);
        menu.setOnShowing(e -> {
            String why =
                    server == Server.READY ? null : file == null ? tr("row.unavailable.emptyView") : reason(server);
            RowReasons.set(definitionItem, why);
            RowReasons.set(referencesItem, why);
            RowReasons.set(hoverItem, why);
            RowReasons.because(backItem, history.isEmpty() ? "row.unavailable.historyEmpty" : null);
            RowReasons.because(quoteItem, file == null || text == null ? "row.unavailable.emptyView" : null);
            RowReasons.because(copy, viewer.getSelection().getLength() == 0 ? "row.unavailable.noSelection" : null);
        });
        viewer.setContextMenu(menu);

        viewer.getProperties().put(KeyDispatcher.HANDLED_COMMANDS, (Predicate<String>) this::runs);
        viewer.getProperties()
                .put(KeyDispatcher.CLAIMED_KEYS, Set.of(String.valueOf(KeyDispatcher.chord(QUOTE_KEY, mac()))));
        viewer.addEventHandler(KeyEvent.KEY_PRESSED, e -> {
            if (QUOTE_KEY.match(e)) {
                quote();
                e.consume();
            }
        });
        viewer.addEventFilter(MouseEvent.MOUSE_PRESSED, e -> {
            if (e.getButton() == MouseButton.PRIMARY && e.isShortcutDown() && !e.isShiftDown()) {
                e.consume(); // the caret and the selection stay where they are
                try {
                    definitionAt(viewer.hit(e.getX(), e.getY()).getInsertionIndex());
                } catch (RuntimeException offTheText) {
                    // a click past the text has no name under it
                }
            }
        });
        viewer.setMouseOverTextDelay(HOVER_DELAY);
        viewer.addEventHandler(MouseOverTextEvent.MOUSE_OVER_TEXT_BEGIN, this::mouseRests);
        viewer.addEventHandler(MouseOverTextEvent.MOUSE_OVER_TEXT_END, e -> hoverLeave.playFromStart());
        hoverLeave.setOnFinished(e -> {
            Popup p = hover;
            if (p != null
                    && !p.getContent().isEmpty()
                    && !p.getContent().getFirst().isHover()) {
                p.hide();
            }
        });
        viewer.currentParagraphProperty().addListener((o, was, now) -> showOutlineName());
        readyCheck.setOnFinished(e -> checkReady());
        showServer(Server.NONE);
    }

    private static boolean mac() {
        return KeymapManager.isMac();
    }

    /** The tooltips that name a key: the keymap's chords, read again when they change. */
    void tips() {
        String quoteChord = mac() ? "⌘L" : "Ctrl+L";
        ControlNames.tip(quoteButton, tr("ade.filesNav.quoteTip", quoteChord));
        quoteButton.setAccessibleText(tr("ade.filesNav.quoteTip", quoteChord));
        Place last = history.peek();
        ControlNames.tip(back, last == null ? tr("ade.filesNav.back") : tr("ade.filesNav.backTip", where(last)));
    }

    /** The outline strip, over the viewer. */
    HBox strip() {
        return strip;
    }

    /** The list of references, under the viewer: shown only once references are asked for. */
    VBox references() {
        return refsBox;
    }

    /** The viewer's gutter, which the debugger's breakpoint column will join (docs/ade-debugger.md). */
    AdeViewerGutter gutter() {
        return gutter;
    }

    // --- the file shown ---------------------------------------------------------------------------------------------

    /**
     * The viewer shows {@code shown}'s {@code fileText} now (null: a sentence saying why it is not shown): its outline
     * is built and its language server reached through the folder's lease, or the reason why not shown.
     */
    void shown(Path shown, @Nullable String fileText) {
        int gen = ++generation;
        if (!shown.equals(file)) {
            closeOpened(); // the file shown before: its server may go idle now
            hideHover();
            outline = List.of();
            outlineFromServer = false;
        }
        file = shown;
        text = fileText;
        quoteButton.setDisable(fileText == null);
        if (fileText == null) {
            outline = List.of();
            showOutline();
            showServer(Server.NONE);
            release();
            return;
        }
        structureOutline(gen, shown, fileText);
        String name = String.valueOf(shown.getFileName());
        String language = LanguageRegistry.forFileName(name);
        String serverId = LspServerRegistry.serverIdFor(language);
        Path folder = pane.folder();
        if (serverId == null || folder == null) {
            showServer(Server.UNSERVED);
            release(); // no server for it: no lease taken
            return;
        }
        ProjectServicesRegistry.Lease held = lease;
        if (held == null) {
            held = host.lease(folder);
            lease = held;
        }
        if (held == null) {
            showServer(Server.UNAVAILABLE);
            return;
        }
        ProjectServicesRegistry.Lease leased = held;
        String lf = LineEndings.toLf(fileText);
        host.io().execute(() -> {
            LspManager manager;
            Path root;
            try {
                ProjectServices services = leased.services();
                manager = services.lsp(); // built off the FX thread the first time
                String head = LspServerRegistry.JAVA_SERVER_ID.equals(serverId) ? lf : "";
                Path disk = LspCoordinator.diskRoot(
                        new LspRootMemo.Key(services.root(), shown, serverId, manager.looseRoot()), head);
                root = disk != null ? disk : services.root();
            } catch (RuntimeException none) {
                Platform.runLater(() -> {
                    if (gen == generation) {
                        showServer(Server.UNAVAILABLE);
                    }
                });
                return;
            }
            Platform.runLater(() -> open(gen, manager, shown, root, language, lf));
        });
    }

    /** Opens {@code shown} on {@code manager} (or sends it its text again), then sees what the server can do. */
    private void open(int gen, LspManager manager, Path shown, Path root, String language, String lf) {
        if (gen != generation || lease == null) {
            return;
        }
        lsp = manager;
        if (!manager.isEnabled()) {
            showServer(Server.OFF);
            return;
        }
        if (!manager.isManaged(shown)) {
            manager.openDocument(shown, root, language, lf);
            if (manager.isManaged(shown)) {
                opened = shown;
                sent = lf;
            }
        } else if (shown.equals(opened) && !sent.equals(lf)) {
            manager.changeDocument(shown, lf); // the agent changed the file: the server answers for its new text
            sent = lf;
        }
        checkReady();
    }

    /** Whether the server of the file shown is ready; checked again in a moment while it starts. */
    private void checkReady() {
        readyCheck.stop();
        LspManager manager = lsp;
        Path shown = file;
        if (manager == null || shown == null || lease == null || text == null) {
            return;
        }
        if (!manager.isManaged(shown)) {
            showServer(Server.NOT_STARTED);
        } else if (manager.isReady(shown)) {
            showServer(Server.READY);
            serverOutline(generation, manager, shown);
        } else {
            showServer(Server.STARTING);
            readyCheck.playFromStart();
        }
    }

    /** The viewer shows no file now: the server's document is closed and the lease let go. */
    void cleared() {
        generation++;
        file = null;
        text = null;
        outline = List.of();
        quoteButton.setDisable(true);
        showOutline();
        hideHover();
        release();
        showServer(Server.NONE);
    }

    /** The pane hides or shows another folder: nothing is held, nothing runs, Back forgets. */
    void leave() {
        cleared();
        history.clear();
        back.setDisable(true);
        tips();
        closeRefs();
    }

    private void release() {
        readyCheck.stop();
        closeOpened();
        lsp = null;
        ProjectServicesRegistry.Lease held = lease;
        lease = null;
        if (held != null) {
            held.close();
        }
    }

    private void closeOpened() {
        Path was = opened;
        LspManager manager = lsp;
        opened = null;
        sent = "";
        if (was != null && manager != null && !manager.isClosed()) {
            manager.closeDocument(was);
        }
    }

    private void showServer(Server now) {
        server = now;
        String why = reason(now);
        status.setText(why);
        status.setAccessibleText(why);
        ControlNames.tip(status, why.isEmpty() ? null : why);
    }

    /** The sentence that says why hover, definition and references are greyed; "" when they are not. Pure. */
    static String reason(Server server) {
        return switch (server) {
            case NONE, READY -> "";
            case UNSERVED -> tr("ade.filesNav.lsp.unserved");
            case OFF -> tr("ade.filesNav.lsp.off");
            case UNAVAILABLE -> tr("ade.filesNav.lsp.unavailable");
            case NOT_STARTED -> tr("ade.filesNav.lsp.notStarted");
            case STARTING -> tr("ade.filesNav.lsp.starting");
        };
    }

    /** Says {@code message} in the strip for now (an answer, or why there is none; why a breakpoint was not set). */
    void say(String message) {
        status.setText(message);
        status.setAccessibleText(message);
        ControlNames.tip(status, message.isEmpty() ? null : message);
    }

    // --- outline --------------------------------------------------------------------------------------------------

    /** The structure the Structure tool window builds without a server, off the FX thread, unless a server's came. */
    private void structureOutline(int gen, Path shown, String fileText) {
        String name = String.valueOf(shown.getFileName());
        if (!StructureOutline.supports(name)) {
            outline = List.of();
            showOutline();
            return;
        }
        host.io().execute(() -> {
            List<StructureNode> built;
            try {
                built = StructureOutline.build(
                        StructureOutline.Source.file(name, fileText).analyzed());
            } catch (RuntimeException | LinkageError e) {
                built = List.of(); // an outline that fails leaves the strip empty, never the file unshown
            }
            List<StructureNode> nodes = built;
            Platform.runLater(() -> {
                if (gen == generation && !outlineFromServer) {
                    outline = nodes;
                    showOutline();
                }
            });
        });
    }

    /** The server's document symbols, in place of the structure's when it answers with some. */
    private void serverOutline(int gen, LspManager manager, Path shown) {
        manager.documentSymbols(shown, symbols -> {
            if (gen != generation || symbols.isEmpty()) {
                return;
            }
            outline = StructureOutline.fromLsp(symbols);
            outlineFromServer = true;
            showOutline();
        });
    }

    private void showOutline() {
        ControlNames.tip(
                outlineButton,
                outline.isEmpty()
                        ? tr("ade.filesNav.outlineEmpty")
                        : tr(
                                outlineFromServer
                                        ? "ade.filesNav.outlineFromServer"
                                        : "ade.filesNav.outlineFromStructure"));
        outlineButton.setDisable(outline.isEmpty());
        showOutlineName();
    }

    /** Names the outline button by the symbols the caret is in ("Main › run"), else by the outline's size. */
    private void showOutlineName() {
        if (outline.isEmpty()) {
            outlineButton.setText(tr("ade.filesNav.outline"));
        } else {
            List<String> path = pathAt(outline, viewer.getCurrentParagraph());
            outlineButton.setText(
                    path.isEmpty()
                            ? tr(
                                    "ade.filesNav.outlineCount",
                                    rows(outline, MAX_OUTLINE_ROWS).size())
                            : String.join(" › ", path));
        }
        outlineButton.setAccessibleText(tr("ade.filesNav.outlineSpoken", outlineButton.getText()));
    }

    private void fillOutlineMenu() {
        List<MenuItem> items = new ArrayList<>();
        Path shown = file;
        for (OutlineRow row : rows(outline, MAX_OUTLINE_ROWS)) {
            MenuItem item = new MenuItem("    ".repeat(row.depth()) + row.label());
            item.setMnemonicParsing(false);
            item.setOnAction(e -> {
                if (shown != null && shown.equals(file)) {
                    pane.show(shown, row.line() + 1, 1);
                    viewer.requestFocus();
                }
            });
            items.add(item);
        }
        outlineButton.getItems().setAll(items);
    }

    /** {@code nodes} as rows, depth first, at most {@code max}. Pure. */
    static List<OutlineRow> rows(List<StructureNode> nodes, int max) {
        List<OutlineRow> out = new ArrayList<>();
        addRows(nodes, 0, max, out);
        return out;
    }

    private static void addRows(List<StructureNode> nodes, int depth, int max, List<OutlineRow> out) {
        for (StructureNode n : nodes) {
            if (out.size() >= max) {
                return;
            }
            out.add(new OutlineRow(n.label(), n.kind(), n.line(), depth));
            addRows(n.children(), depth + 1, max, out);
        }
    }

    /**
     * The labels of the symbols that hold 0-based {@code line}, outermost first: the innermost symbol whose range holds
     * it, under its parents; a symbol with no range holds only its own line. Pure.
     */
    static List<String> pathAt(List<StructureNode> nodes, int line) {
        List<String> path = new ArrayList<>();
        List<StructureNode> level = nodes;
        while (true) {
            StructureNode in = null;
            for (StructureNode n : level) {
                com.editora.fold.FoldRegions.Region r = n.region();
                boolean holds =
                        r != null ? line >= Math.min(n.line(), r.startLine()) && line <= r.endLine() : line == n.line();
                if (holds) {
                    in = n; // the last that holds it: the nearest before it when ranges nest loosely
                }
            }
            if (in == null) {
                return path;
            }
            path.add(in.label());
            level = in.children();
        }
    }

    // --- hover ----------------------------------------------------------------------------------------------------

    private void mouseRests(MouseOverTextEvent event) {
        hoverLeave.stop();
        if (server != Server.READY || viewer.getLength() == 0) {
            return;
        }
        int offset = Math.max(0, Math.min(event.getCharacterIndex(), viewer.getLength() - 1));
        hoverAt(offset, event.getScreenPosition());
    }

    /** Show Hover at the caret (the keymap's key for it, the menu). */
    void hoverAtCaret() {
        if (server != Server.READY) {
            say(reason(server));
            return;
        }
        hoverAt(viewer.getCaretPosition(), null);
    }

    private void hoverAt(int offset, @Nullable Point2D mouse) {
        LspManager manager = lsp;
        Path shown = file;
        if (manager == null || shown == null) {
            return;
        }
        int gen = generation;
        var at = viewer.offsetToPosition(offset, TwoDimensional.Bias.Forward);
        manager.hoverAt(
                shown,
                null,
                at.getMajor(),
                at.getMinor(),
                answer -> {
                    if (gen != generation || answer == null || answer.isBlank()) {
                        if (gen == generation && mouse == null) {
                            say(tr("ade.filesNav.noHover"));
                        }
                        return;
                    }
                    showHover(gen, answer, mouse);
                },
                why -> {
                    if (gen == generation && mouse == null) {
                        say(tr("ade.filesNav.failed", why));
                    }
                });
    }

    private void showHover(int gen, String markdown, @Nullable Point2D mouse) {
        MarkdownRenderer.parseLater(markdown, ast -> {
            if (gen != generation || viewer.getScene() == null) {
                return;
            }
            javafx.scene.Node content = null;
            if (ast != null) {
                try {
                    content = MarkdownRenderer.renderPopup(ast, host::openUrl);
                } catch (RuntimeException e) {
                    content = null;
                }
            }
            if (content == null) {
                Label plain = new Label(markdown);
                plain.setWrapText(true);
                content = plain;
            }
            hideHover();
            // The scroll estimate settles first: after a reveal it stays stale (90 px on a five-line file) until the
            // next layout pass, which the card's own showing ran, and the card closed itself as if scrolled.
            viewer.layout();
            Popup[] shown = new Popup[1];
            shown[0] = HoverCard.show(
                    viewer,
                    content,
                    markdown,
                    () -> {
                        if (hover == shown[0]) {
                            hover = null;
                        }
                    },
                    mouse);
            hover = shown[0];
        });
    }

    private void hideHover() {
        hoverLeave.stop();
        Popup p = hover;
        hover = null;
        if (p != null) {
            p.hide();
        }
    }

    // --- definition, references, Back -------------------------------------------------------------------------------

    /** Go to Definition at the caret (the keymap's key for it, the menu). */
    void definitionAtCaret() {
        definitionAt(viewer.getCaretPosition());
    }

    /** Goes to the definition of the name at {@code offset}: in this viewer, Back returning here. */
    void definitionAt(int offset) {
        LspManager manager = lsp;
        Path shown = file;
        if (server != Server.READY || manager == null || shown == null) {
            say(reason(server));
            return;
        }
        int gen = generation;
        var at = viewer.offsetToPosition(Math.min(offset, viewer.getLength()), TwoDimensional.Bias.Forward);
        String name = nameAt(viewer.getParagraph(at.getMajor()).getText(), at.getMinor());
        manager.definition(
                shown,
                at.getMajor(),
                at.getMinor(),
                targets -> {
                    if (gen != generation) {
                        return;
                    }
                    List<Ref> found = local(targets);
                    if (found.isEmpty()) {
                        boolean library = targets.stream().anyMatch(t -> t.classFileUri() != null);
                        say(tr(library ? "ade.filesNav.libraryDefinition" : "ade.filesNav.noDefinition", name));
                    } else if (found.size() == 1) {
                        say("");
                        jump(found.getFirst());
                    } else {
                        say("");
                        listRefs(tr("ade.filesNav.defs.title", name, found.size()), found);
                    }
                },
                why -> {
                    if (gen == generation) {
                        say(tr("ade.filesNav.failed", why));
                    }
                });
    }

    /** Find References at the caret: listed under the viewer. */
    void referencesAtCaret() {
        LspManager manager = lsp;
        Path shown = file;
        if (server != Server.READY || manager == null || shown == null) {
            say(reason(server));
            return;
        }
        int gen = generation;
        int line = viewer.getCurrentParagraph();
        int column = viewer.getCaretColumn();
        String name = nameAt(viewer.getParagraph(line).getText(), column);
        showRefs(tr("ade.filesNav.refs.title", name, "…"));
        refsNote.setText(tr("ade.filesNav.refs.searching"));
        refs.getItems().clear();
        manager.references(
                shown,
                line,
                column,
                targets -> {
                    if (gen == generation) {
                        listRefs(
                                tr("ade.filesNav.refs.title", name, String.valueOf(Math.min(targets.size(), MAX_REFS))),
                                local(targets));
                    }
                },
                why -> {
                    if (gen == generation) {
                        refsNote.setText(tr("ade.filesNav.failed", why));
                    }
                });
    }

    /** The targets that are files on this computer, at most {@link #MAX_REFS}. Pure. */
    static List<Ref> local(List<LspManager.Target> targets) {
        List<Ref> out = new ArrayList<>();
        for (LspManager.Target t : targets) {
            Path f = t.file();
            if (f != null && out.size() < MAX_REFS) {
                out.add(new Ref(f.toAbsolutePath().normalize(), t.line(), t.character(), ""));
            }
        }
        return out;
    }

    private void showRefs(String title) {
        refsTitle.setText(title);
        refsTitle.setAccessibleText(title);
        AdeFolderPane.shown(refsBox, true);
    }

    /** Lists {@code found} under {@code title}, each row with its line's text, read off the FX thread. */
    private void listRefs(String title, List<Ref> found) {
        showRefs(title);
        refsNote.setText(found.isEmpty() ? tr("ade.filesNav.refs.none") : tr("ade.filesNav.refs.searching"));
        refs.getItems().clear();
        if (found.isEmpty()) {
            return;
        }
        int gen = generation;
        host.io().execute(() -> {
            List<Ref> read = withText(found);
            Platform.runLater(() -> {
                if (gen == generation) {
                    refs.getItems().setAll(read);
                }
            });
        });
    }

    /** {@code found} with each row's line read from its file, one read per file. Off the FX thread. */
    static List<Ref> withText(List<Ref> found) {
        Map<Path, List<String>> lines = new LinkedHashMap<>();
        List<Ref> out = new ArrayList<>();
        for (Ref r : found) {
            List<String> of = lines.computeIfAbsent(r.file(), AdeFilesNavigation::readLines);
            String line =
                    r.line() >= 0 && r.line() < of.size() ? of.get(r.line()).strip() : "";
            out.add(new Ref(r.file(), r.line(), r.column(), line));
        }
        return out;
    }

    private static List<String> readLines(Path f) {
        try {
            if (Files.size(f) > AdeFilesPane.MAX_VIEW_BYTES) {
                return List.of();
            }
            return List.of(Files.readString(f, StandardCharsets.UTF_8).split("\\R", -1));
        } catch (IOException | RuntimeException e) {
            return List.of(); // gone or unreadable: the row shows its place alone
        }
    }

    private void closeRefs() {
        AdeFolderPane.shown(refsBox, false);
        refs.getItems().clear();
    }

    private void openRef(Ref r) {
        jump(r);
    }

    /** Whether the list of references has the keyboard: the pane's Open in IDE and Copy then act on its row. */
    boolean refsFocused() {
        return refs.isFocused();
    }

    /** The selected reference in the IDE window on the folder, at its line. */
    void openRefInIde() {
        Ref r = refs.getSelectionModel().getSelectedItem();
        Path f = pane.folder();
        if (r != null && f != null) {
            host.openInIde(f, r.file(), r.line() + 1);
        }
    }

    /** Copies the selected reference as "path:line  text"; false when none is selected. */
    boolean copyRef() {
        Ref r = refs.getSelectionModel().getSelectedItem();
        if (r == null) {
            return false;
        }
        String place = pane.relative(r.file()) + ":" + (r.line() + 1);
        return RowMenus.copy(r.text().isEmpty() ? place : place + "  " + r.text());
    }

    /** Shows {@code target} in the viewer; Back returns to where the caret was. */
    private void jump(Ref target) {
        Path from = file;
        if (from != null) {
            history.push(new Place(from, viewer.getCurrentParagraph() + 1, viewer.getCaretColumn() + 1));
            while (history.size() > MAX_BACK) {
                history.removeLast();
            }
        }
        back.setDisable(history.isEmpty());
        tips();
        pane.show(target.file(), target.line() + 1, target.column() + 1);
    }

    /** Back: the place the last jump left. */
    void back() {
        Place to = history.poll();
        back.setDisable(history.isEmpty());
        tips();
        if (to != null) {
            pane.show(to.file(), to.line(), to.column());
        }
    }

    private String where(Place place) {
        return pane.relative(place.file()) + ":" + place.line();
    }

    /** What the viewer runs of the keymap's commands while it has the keyboard. */
    private boolean runs(String command) {
        switch (command) {
            case DEFINITION -> definitionAtCaret();
            case REFERENCES -> referencesAtCaret();
            case HOVER -> hoverAtCaret();
            case BACK -> back();
            default -> {
                return false;
            }
        }
        return true;
    }

    /** The name around 0-based {@code column} of {@code line} (letters, digits, _ and $), or "" for none. Pure. */
    static String nameAt(String line, int column) {
        int at = Math.max(0, Math.min(column, line.length()));
        int from = at;
        while (from > 0 && part(line.charAt(from - 1))) {
            from--;
        }
        int to = at;
        while (to < line.length() && part(line.charAt(to))) {
            to++;
        }
        return line.substring(from, to);
    }

    private static boolean part(char c) {
        return Character.isLetterOrDigit(c) || c == '_' || c == '$';
    }

    // --- Quote in Composer ------------------------------------------------------------------------------------------

    /** Quote in Composer: the selection (else the caret's line) in the composer, with its path and lines. */
    void quote() {
        Path shown = file;
        if (shown == null || text == null) {
            return;
        }
        var selection = viewer.getSelection();
        int fromLine;
        int toLine;
        String quoted;
        if (selection.getLength() == 0) {
            fromLine = viewer.getCurrentParagraph();
            toLine = fromLine;
            quoted = viewer.getParagraph(fromLine).getText();
        } else {
            var start = viewer.offsetToPosition(selection.getStart(), TwoDimensional.Bias.Forward);
            var end = viewer.offsetToPosition(selection.getEnd(), TwoDimensional.Bias.Backward);
            fromLine = start.getMajor();
            toLine = end.getMinor() == 0 && end.getMajor() > fromLine ? end.getMajor() - 1 : end.getMajor();
            quoted = viewer.getSelectedText();
        }
        String language = LanguageRegistry.forFileName(String.valueOf(shown.getFileName()));
        pane.ask(quoteOf(pane.relative(shown), fromLine + 1, toLine + 1, quoted, language));
    }

    /**
     * {@code text}, lines {@code from}–{@code to} (1-based) of {@code path}, as the composer gets it: a line naming them,
     * then the text in a fence longer than any it holds, tagged with {@code language} (none for plain text). Its
     * indentation is kept; trailing line breaks go. Pure.
     */
    static String quoteOf(String path, int from, int to, String text, String language) {
        String head =
                from == to ? tr("ade.filesNav.quoteLine", path, from) : tr("ade.filesNav.quoteLines", path, from, to);
        String body = text.replace("\r\n", "\n").replaceAll("\n+$", "");
        String fence = "```";
        while (body.contains(fence)) {
            fence += "`";
        }
        String tag = LanguageRegistry.PLAINTEXT.equals(language) ? "" : language;
        return head + "\n\n" + fence + tag + "\n" + body + "\n" + fence;
    }

    // --- for tests ---------------------------------------------------------------------------------------------------

    Server server() {
        return server;
    }

    boolean leased() {
        return lease != null;
    }

    @Nullable
    Path opened() {
        return opened;
    }

    List<StructureNode> outline() {
        return outline;
    }

    boolean outlineFromServer() {
        return outlineFromServer;
    }

    MenuButton outlineButton() {
        return outlineButton;
    }

    Button backButton() {
        return back;
    }

    Label status() {
        return status;
    }

    ListView<Ref> refList() {
        return refs;
    }

    String refsTitle() {
        return refsTitle.getText();
    }

    ContextMenu menu() {
        return menu;
    }

    @Nullable
    Popup hoverPopup() {
        return hover;
    }

    /** A row of the references: its place, then its line's text. */
    private final class RefCell extends ListCell<Ref> {
        @Override
        protected void updateItem(@Nullable Ref r, boolean empty) {
            super.updateItem(r, empty);
            if (empty || r == null) {
                setText(null);
                setAccessibleText(null);
                return;
            }
            String place = pane.relative(r.file()) + ":" + (r.line() + 1);
            setText(r.text().isEmpty() ? place : place + "  " + r.text());
            setTextOverrun(javafx.scene.control.OverrunStyle.ELLIPSIS);
            setAccessibleText(tr("ade.filesNav.ref.spoken", pane.relative(r.file()), r.line() + 1, r.text()));
        }
    }
}

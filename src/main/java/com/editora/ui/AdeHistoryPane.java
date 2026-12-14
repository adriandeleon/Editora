package com.editora.ui;

import java.nio.file.Path;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import javafx.beans.property.ReadOnlyBooleanWrapper;
import javafx.beans.value.ObservableBooleanValue;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.collections.transformation.FilteredList;
import javafx.geometry.Pos;
import javafx.scene.AccessibleRole;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.TextField;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.stage.Window;

import com.editora.agent.TranscriptImage;
import com.editora.editor.ControlNames;
import com.editora.editor.UiZoom;
import com.editora.perf.BlockingSites;
import com.editora.perf.OffFx;
import com.editora.session.ChatHistory;
import com.editora.session.ChatHistoryReader;
import com.editora.session.SessionRecord;
import com.editora.session.TranscriptEvent;
import com.editora.session.TranscriptModel;
import com.editora.session.TranscriptView;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * The ADE's History pane (docs/ade-history.md): every prompt a session was sent and every artifact its turns left —
 * files changed, pictures, plans and links — for the session shown or for all of them, newest first, with a filter.
 *
 * <p>It reads the sessions' transcript logs ({@code sessions/<id>.jsonl}), not what a transcript holds, so a closed
 * session, an archived one and the start of a long chat the transcript let go of are all there. A log is read off the
 * FX thread and only from where the last read stopped ({@link ChatHistoryReader}). While it shows, it follows the shown
 * chat's transcript and reads again as a prompt is sent or a turn ends.
 *
 * <p>Going somewhere is the point: in This Session, selecting a row scrolls the transcript to its prompt's card, so the
 * arrow keys walk the chat; Enter or a double-click shows the row's session at that prompt (All Sessions), or opens an
 * artifact: a file in the IDE, a picture full size, a link in the browser. Its row menu shows it in its session, opens
 * it, copies it, or puts a prompt back in the composer as a draft. FX thread.
 */
final class AdeHistoryPane implements AdePane, TranscriptView {

    /** The name its log reads are heard by, off the FX thread (PERF-01, Pauta 6.2.0). */
    static final String READ_SITE = "AdeHistoryPane.read";

    /** Characters of a prompt a row shows: the rest is in its session, and Copy takes it all. */
    static final int ROW_CHARS = 280;

    /** How long after a prompt or a turn's end it reads again: one read for a burst of events. */
    static final int REFRESH_MILLIS = 500;

    /** What the pane needs from the window. */
    interface Host {
        /** Every session the window lists, archived ones included. */
        List<SessionRecord> records();

        String titleOf(SessionRecord record);

        /** Session {@code id}'s transcript log, or null while the catalog is not read. */
        @Nullable
        Path logOf(String id);

        /** Hands every live chat's unwritten lines to its log, then runs {@code then} on the FX thread. */
        void flushThen(Runnable then);

        /**
         * Shows {@code record} with the transcript at {@code prompt}'s card, the newest {@code fromEnd} places after it;
         * a session already shown only scrolls.
         */
        void showPrompt(SessionRecord record, ChatHistory.Prompt prompt, int fromEnd);

        /** Puts {@code text} in the shown session's composer, unsent. */
        void draft(String text);

        /** Opens {@code file} in the IDE. */
        void openFile(Path file);

        /** Opens {@code url}: this computer's in the Preview pane, others in the browser. */
        void openUrl(String url);

        /** The window, for the picture viewer. */
        @Nullable
        Window window();
    }

    /** Which list shows. */
    enum Tab {
        PROMPTS,
        ARTIFACTS
    }

    /** Whose history it lists. */
    enum Scope {
        SESSION,
        ALL
    }

    /** One row: a prompt, or an artifact with the prompt it came under. */
    sealed interface Item permits PromptItem, ArtifactItem {
        SessionRecord record();

        /** The prompt it is, or came under (null: an artifact from before any prompt). */
        ChatHistory.@Nullable Prompt prompt();

        /** Its prompt's place counted from the session's newest prompt (0: the newest); -1 for none. */
        int fromEnd();

        /** What Copy takes. */
        String copyText();

        /** What the filter reads. */
        String filterText();

        /** Names it among the rows, for keeping the selection over a read. */
        String key();
    }

    record PromptItem(SessionRecord record, ChatHistory.Prompt prompt, int fromEnd) implements Item {
        @Override
        public String copyText() {
            return prompt.text();
        }

        @Override
        public String filterText() {
            return prompt.text();
        }

        @Override
        public String key() {
            return record.id() + "/p" + prompt.ordinal();
        }
    }

    record ArtifactItem(
            SessionRecord record, ChatHistory.Artifact artifact, ChatHistory.@Nullable Prompt prompt, int fromEnd)
            implements Item {
        @Override
        public String copyText() {
            return artifact.text();
        }

        @Override
        public String filterText() {
            return artifact.name() + "\n" + artifact.text();
        }

        @Override
        public String key() {
            return record.id() + "/" + artifact.kind() + "/" + artifact.text().hashCode() + "/" + artifact.prompt();
        }
    }

    private final Host host;
    private final ChatHistoryReader reader;

    private final VBox root;
    private final ToggleGroup tabs = new ToggleGroup();
    private final ToggleButton promptsTab = new ToggleButton(tr("ade.history.prompts"));
    private final ToggleButton artifactsTab = new ToggleButton(tr("ade.history.artifacts"));
    private final ToggleGroup scopes = new ToggleGroup();
    private final ToggleButton sessionScope = new ToggleButton(tr("ade.history.thisSession"));
    private final ToggleButton allScope = new ToggleButton(tr("ade.history.allSessions"));
    private final Button refresh = new Button();
    private final TextField filter = new TextField();
    private final ObservableList<Item> items = FXCollections.observableArrayList();
    private final FilteredList<Item> shownItems = new FilteredList<>(items);
    private final ListView<Item> list = new ListView<>(shownItems);
    private final Label placeholder = new Label();
    private final ReadOnlyBooleanWrapper reading = new ReadOnlyBooleanWrapper(false);
    private final FxThrottle refreshSoon;

    private Tab tab = Tab.PROMPTS;
    private Scope scope = Scope.SESSION;
    private @Nullable Context chat;
    private @Nullable TranscriptModel model;
    /** The read last asked for: an answer to an older one is dropped. */
    private int generation;
    /** Whether the pane is on screen: it reads only then. */
    private boolean following;
    /** The model's replay while attaching: its events ask for no read. */
    private boolean attaching;
    /** The row selected when the last press came: a click on it again goes there again. */
    private @Nullable Item clickedOn;

    /** Set while the list is filled again: a selection made then goes nowhere. */
    private boolean quiet;
    /** Each session's history as read last, by record id: what the rows are built from. */
    private Map<String, ChatHistory.Snapshot> read = Map.of();

    private boolean disposed;

    AdeHistoryPane(Host host) {
        this(host, new ChatHistoryReader());
    }

    AdeHistoryPane(Host host, ChatHistoryReader reader) {
        this.host = host;
        this.reader = reader;
        this.refreshSoon = new FxThrottle(REFRESH_MILLIS, true, this::refresh);

        pill(promptsTab, tabs, "left-pill");
        pill(artifactsTab, tabs, "right-pill");
        promptsTab.setSelected(true);
        pill(sessionScope, scopes, "left-pill");
        pill(allScope, scopes, "right-pill");
        sessionScope.setSelected(true);
        ControlNames.tip(promptsTab, tr("ade.history.promptsTip"));
        ControlNames.tip(artifactsTab, tr("ade.history.artifactsTip"));
        ControlNames.tip(sessionScope, tr("ade.history.thisSessionTip"));
        ControlNames.tip(allScope, tr("ade.history.allSessionsTip"));
        tabs.selectedToggleProperty().addListener((o, was, now) -> {
            if (now == null) {
                was.setSelected(true); // one is always chosen
                return;
            }
            setTab(now == artifactsTab ? Tab.ARTIFACTS : Tab.PROMPTS);
        });
        scopes.selectedToggleProperty().addListener((o, was, now) -> {
            if (now == null) {
                was.setSelected(true);
                return;
            }
            setScope(now == allScope ? Scope.ALL : Scope.SESSION);
        });

        refresh.setGraphic(Icons.refresh());
        refresh.getStyleClass().addAll("flat", "small", "ade-history-refresh");
        refresh.setFocusTraversable(false);
        refresh.setOnAction(e -> refresh());
        ControlNames.name(refresh, DebugPanelText.bareTitle(tr("command." + AdePanes.HISTORY_REFRESH)));

        Region gap = new Region();
        HBox.setHgrow(gap, Priority.ALWAYS);
        HBox head = UiZoom.spacing(
                new HBox(new HBox(promptsTab, artifactsTab), gap, new HBox(sessionScope, allScope), refresh), 8);
        head.setAlignment(Pos.CENTER_LEFT);
        head.getStyleClass().add("ade-history-head");

        filter.setPromptText(tr("ade.history.filter"));
        filter.setAccessibleText(tr("ade.history.filter"));
        filter.getStyleClass().add("ade-history-filter");
        filter.textProperty().addListener((o, was, now) -> applyFilter());
        filter.addEventFilter(KeyEvent.KEY_PRESSED, e -> {
            if (e.getCode() == KeyCode.DOWN && !shownItems.isEmpty()) {
                list.requestFocus();
                if (list.getSelectionModel().isEmpty()) {
                    list.getSelectionModel().selectFirst();
                }
                e.consume();
            } else if (e.getCode() == KeyCode.ESCAPE && !filter.getText().isEmpty()) {
                filter.clear();
                e.consume();
            }
        });

        list.getStyleClass().add("ade-history-list");
        list.setCellFactory(v -> new Row(this, list));
        list.getSelectionModel().selectedItemProperty().addListener((o, was, now) -> {
            if (!quiet && now != null && scope == Scope.SESSION) {
                show(now); // the arrow keys walk the chat: its transcript follows the row
            }
        });
        list.addEventFilter(KeyEvent.KEY_PRESSED, e -> {
            Item at = list.getSelectionModel().getSelectedItem();
            if (e.getCode() == KeyCode.ENTER && at != null && !e.isShortcutDown()) {
                open(at);
                e.consume();
            }
        });
        list.addEventFilter(
                javafx.scene.input.MouseEvent.MOUSE_PRESSED,
                e -> clickedOn = list.getSelectionModel().getSelectedItem());
        list.setOnMouseClicked(e -> {
            Item at = list.getSelectionModel().getSelectedItem();
            if (e.getButton() == MouseButton.PRIMARY && at != null) {
                if (e.getClickCount() == 2) {
                    open(at);
                } else if (scope == Scope.SESSION && at == clickedOn) {
                    show(at); // a click on the row already selected goes there again (the transcript scrolled since)
                }
            }
        });
        RowMenus.install(
                list,
                () -> list.getSelectionModel().getSelectedItem() != null,
                RowMenus.row(AdePanes.HISTORY_SHOW, Icons.history(), this::showSelected),
                ListRowCommands.enabledWhen(
                        RowMenus.row(AdePanes.HISTORY_OPEN, null, this::openSelected),
                        () -> list.getSelectionModel().getSelectedItem() instanceof ArtifactItem,
                        "ade.history.why.notArtifact"),
                ListRowCommands.enabledWhen(
                        RowMenus.row(AdePanes.HISTORY_DRAFT, null, this::draftSelected),
                        () -> list.getSelectionModel().getSelectedItem() instanceof PromptItem,
                        "ade.history.why.notPrompt"),
                RowMenus.row(AdePanes.HISTORY_COPY, "edit.copy", Icons.copy(), this::copySelected));
        RowMenus.onCopyKey(list, this::copySelected);
        VBox.setVgrow(list, Priority.ALWAYS);

        placeholder.getStyleClass().add("ade-placeholder");
        placeholder.setWrapText(true);
        placeholder.setFocusTraversable(true); // reachable, so a screen reader reads why the pane is empty
        placeholder.setAccessibleRole(AccessibleRole.TEXT);

        StackPane body = new StackPane(list, placeholder);
        StackPane.setAlignment(placeholder, Pos.TOP_LEFT);
        VBox.setVgrow(body, Priority.ALWAYS);
        root = UiZoom.spacing(UiZoom.padding(new VBox(head, filter, body), 0, 12, 12, 12), 8);
        root.getStyleClass().add("ade-history-pane");
        updateNames();
        showEmpty();
    }

    private static void pill(ToggleButton button, ToggleGroup group, String style) {
        button.setToggleGroup(group);
        button.getStyleClass().addAll(style, "small");
        button.setMinWidth(Region.USE_PREF_SIZE);
    }

    @Override
    public Region view() {
        return root;
    }

    @Override
    public ObservableBooleanValue busy() {
        return reading.getReadOnlyProperty();
    }

    /**
     * Follows the shown chat while the pane is on screen (null: no chat shows). This Session lists that chat's history;
     * All Sessions keeps its list and reads again, since the chat shown may have grown. Coming back on screen always
     * reads again: a read costs only what the logs gained.
     */
    @Override
    public void followChat(@Nullable Context next) {
        Context was = chat;
        boolean wasOn = following;
        chat = next;
        if (next == null) {
            // On screen with no chat shown (or the window going away): All Sessions still lists every session.
            offScreen();
            following = !disposed;
            if (scope == Scope.ALL) {
                refresh();
            } else {
                items.clear();
                read = Map.of();
                showEmpty();
            }
            return;
        }
        listen(next.preview() ? null : next.transcript());
        following = true;
        boolean sameSession = was != null && sameRecord(was.record(), next.record());
        if (scope == Scope.SESSION && !sameSession) {
            items.clear();
            read = Map.of();
            refresh();
        } else if (!wasOn || items.isEmpty()) {
            refresh();
        } else {
            refreshSoon.request();
        }
    }

    private static boolean sameRecord(@Nullable SessionRecord a, @Nullable SessionRecord b) {
        return a != null && b != null && a.id().equals(b.id());
    }

    /** {@code null}: the pane went off screen, and listens to nothing; else as {@link #followChat}. */
    @Override
    public void follow(@Nullable TranscriptModel next) {
        if (next == null) {
            offScreen();
        } else {
            followChat(Context.of(next));
        }
    }

    /** Stops listening and reading: off screen, or no chat. What it listed stays for its return. */
    private void offScreen() {
        listen(null);
        following = false;
        generation++; // a read under way lands nowhere
        reading.set(false);
        refreshSoon.cancel();
    }

    /** Listens to {@code next}'s events (null: none), to read again as a prompt is sent or a turn ends. */
    private void listen(@Nullable TranscriptModel next) {
        TranscriptModel old = model;
        if (old == next) {
            return;
        }
        if (old != null) {
            old.detach(this);
        }
        model = next;
        if (next != null) {
            attaching = true;
            try {
                next.attach(this);
            } finally {
                attaching = false;
            }
        }
    }

    @Override
    public void apply(TranscriptEvent event) {
        if (attaching || disposed) {
            return;
        }
        boolean ends = event instanceof TranscriptEvent.Busy b && !b.busy();
        if (event instanceof TranscriptEvent.UserPrompt
                || event instanceof TranscriptEvent.TurnFiles
                || event instanceof TranscriptEvent.PlanWait
                || ends) {
            refreshSoon.request();
        }
    }

    @Override
    public void focus() {
        if (!shownItems.isEmpty()) {
            list.requestFocus();
            if (list.getSelectionModel().isEmpty()) {
                quiet = true;
                try {
                    list.getSelectionModel().selectFirst();
                } finally {
                    quiet = false;
                }
            }
        } else {
            placeholder.requestFocus();
        }
    }

    @Override
    public void dispose() {
        disposed = true;
        refreshSoon.cancel();
        followChat(null);
    }

    // --- tabs and scope -----------------------------------------------------------------------------------------

    void setTab(Tab next) {
        if (tab == next) {
            return;
        }
        tab = next;
        (next == Tab.ARTIFACTS ? artifactsTab : promptsTab).setSelected(true);
        updateNames();
        rebuild();
    }

    void setScope(Scope next) {
        if (scope == next) {
            return;
        }
        scope = next;
        (next == Scope.ALL ? allScope : sessionScope).setSelected(true);
        updateNames();
        items.clear();
        read = Map.of();
        refresh(); // shows the empty state itself when there is nothing to read
    }

    Tab tab() {
        return tab;
    }

    Scope scope() {
        return scope;
    }

    private void updateNames() {
        String what = tr(tab == Tab.PROMPTS ? "ade.history.prompts" : "ade.history.artifacts");
        String whose = tr(scope == Scope.SESSION ? "ade.history.thisSession" : "ade.history.allSessions");
        list.setAccessibleText(tr("ade.history.list", what, whose));
    }

    // --- reading ------------------------------------------------------------------------------------------------

    /**
     * Reads the history again: the shown session's log (This Session) or every listed session's (All Sessions), off
     * the FX thread, from where each read last stopped; then fills the list, keeping the row selected.
     */
    void refresh() {
        refreshSoon.cancel();
        if (disposed || !following) {
            return;
        }
        Context c = chat;
        List<SessionRecord> records = new ArrayList<>();
        if (scope == Scope.ALL) {
            records.addAll(host.records());
        } else if (c != null && c.record() != null) {
            records.add(c.record());
        }
        if (records.isEmpty()) {
            items.clear();
            read = Map.of();
            showEmpty();
            return;
        }
        Map<String, Path> files = new LinkedHashMap<>();
        for (SessionRecord r : records) {
            Path log = host.logOf(r.id());
            if (log != null) {
                files.put(r.id(), log);
            }
        }
        boolean all = scope == Scope.ALL;
        int asked = ++generation;
        reading.set(true);
        if (items.isEmpty()) {
            placeholder.setText(tr("ade.history.reading"));
            placeholder.setVisible(true);
            list.setVisible(false);
        }
        host.flushThen(() -> OffFx.then(
                READ_SITE,
                () -> {
                    BlockingSites.enter(READ_SITE);
                    Map<String, ChatHistory.Snapshot> out = new HashMap<>();
                    for (Map.Entry<String, Path> e : files.entrySet()) {
                        out.put(e.getKey(), reader.read(e.getValue()));
                    }
                    if (all) {
                        reader.retain(new HashSet<>(files.values()));
                    }
                    return out;
                },
                answer -> {
                    if (asked != generation || disposed) {
                        return; // asked again since, or the pane went away
                    }
                    reading.set(false);
                    Map<String, ChatHistory.Snapshot> got = answer.value();
                    read = got == null ? Map.of() : got;
                    rebuild(records);
                }));
    }

    private void rebuild() {
        Context c = chat;
        List<SessionRecord> records = new ArrayList<>();
        if (scope == Scope.ALL) {
            records.addAll(host.records());
        } else if (c != null && c.record() != null) {
            records.add(c.record());
        }
        rebuild(records);
    }

    /** Fills the list from what was read for {@code records}, newest first, keeping the selected row. */
    private void rebuild(List<SessionRecord> records) {
        Item selected = list.getSelectionModel().getSelectedItem();
        String keep = selected == null ? null : selected.key();
        List<Item> next = tab == Tab.PROMPTS ? prompts(records) : artifacts(records);
        quiet = true;
        try {
            items.setAll(next);
            if (keep != null) {
                for (int i = 0; i < shownItems.size(); i++) {
                    if (shownItems.get(i).key().equals(keep)) {
                        list.getSelectionModel().select(i);
                        break;
                    }
                }
            }
        } finally {
            quiet = false;
        }
        showEmpty();
    }

    private List<Item> prompts(List<SessionRecord> records) {
        List<Item> out = new ArrayList<>();
        for (SessionRecord r : records) {
            ChatHistory.Snapshot s = read.get(r.id());
            if (s == null) {
                continue;
            }
            int total = s.prompts().size();
            for (ChatHistory.Prompt p : s.prompts()) {
                out.add(new PromptItem(r, p, total - 1 - p.ordinal()));
            }
        }
        out.sort(newestFirst());
        return out;
    }

    private List<Item> artifacts(List<SessionRecord> records) {
        List<Item> out = new ArrayList<>();
        for (SessionRecord r : records) {
            ChatHistory.Snapshot s = read.get(r.id());
            if (s == null) {
                continue;
            }
            int total = s.prompts().size();
            // Newest first: what the latest turn left, and within a turn the last seen first.
            List<ChatHistory.Artifact> all = new ArrayList<>(s.artifacts());
            java.util.Collections.reverse(all);
            for (ChatHistory.Artifact a : all) {
                ChatHistory.Prompt p =
                        a.prompt() >= 0 && a.prompt() < total ? s.prompts().get(a.prompt()) : null;
                out.add(new ArtifactItem(r, a, p, p == null ? -1 : total - 1 - p.ordinal()));
            }
        }
        out.sort(newestFirst());
        return out;
    }

    /**
     * Newest first: by when the row's prompt was sent; one with no time known after those that have one; at equal
     * times (one session's rows), the later prompt first. A sort that keeps order, so a turn's artifacts stay as built.
     */
    private static Comparator<Item> newestFirst() {
        return Comparator.<Item>comparingLong(i -> i.prompt() == null
                        ? Long.MIN_VALUE
                        : Math.max(0, i.prompt().at()))
                .thenComparingInt(i -> i.prompt() == null ? -1 : i.prompt().ordinal())
                .reversed();
    }

    private void applyFilter() {
        String q = filter.getText() == null ? "" : filter.getText().strip().toLowerCase(Locale.ROOT);
        quiet = true;
        try {
            shownItems.setPredicate(
                    q.isEmpty()
                            ? null
                            : i -> i.filterText().toLowerCase(Locale.ROOT).contains(q)
                                    || (scope == Scope.ALL
                                            && host.titleOf(i.record())
                                                    .toLowerCase(Locale.ROOT)
                                                    .contains(q)));
        } finally {
            quiet = false;
        }
        showEmpty();
    }

    /** Shows the list, or the sentence that says why there is nothing in it. */
    private void showEmpty() {
        boolean none = shownItems.isEmpty();
        String key;
        if (!none) {
            key = null;
        } else if (reading.get() && items.isEmpty()) {
            key = "ade.history.reading";
        } else if (scope == Scope.SESSION && (chat == null || chat.record() == null)) {
            key = "ade.history.noSession";
        } else if (!items.isEmpty()) {
            key = null; // the filter hides them all: said below, with the words
        } else if (tab == Tab.PROMPTS) {
            key = scope == Scope.ALL ? "ade.history.noPromptsAll" : "ade.history.noPrompts";
        } else {
            key = scope == Scope.ALL ? "ade.history.noArtifactsAll" : "ade.history.noArtifacts";
        }
        if (none && key == null) {
            placeholder.setText(tr("ade.history.noMatch", filter.getText().strip()));
        } else if (key != null) {
            placeholder.setText(tr(key));
        }
        placeholder.setVisible(none);
        placeholder.setManaged(none);
        list.setVisible(!none);
    }

    // --- acting on a row ------------------------------------------------------------------------------------------

    /** Shows {@code item}'s session at its prompt's card. */
    void show(Item item) {
        ChatHistory.Prompt p = item.prompt();
        if (p != null) {
            host.showPrompt(item.record(), p, item.fromEnd());
        }
    }

    /**
     * Enter and a double-click: a prompt is shown in its session; an artifact is opened (a plan, which is a card in
     * the transcript, is shown there).
     */
    void open(Item item) {
        if (item instanceof ArtifactItem a) {
            openArtifact(a);
        } else {
            show(item);
        }
    }

    private void openArtifact(ArtifactItem item) {
        ChatHistory.Artifact a = item.artifact();
        switch (a.kind()) {
            case FILE -> {
                Path file = a.file();
                if (file != null) {
                    host.openFile(file);
                }
            }
            case IMAGE -> {
                TranscriptImage image = a.image();
                if (image != null) {
                    AgentImageViewer.show(host.window(), image, a.name());
                }
            }
            case LINK -> host.openUrl(a.text());
            case PLAN -> show(item);
        }
    }

    void showSelected() {
        Item at = list.getSelectionModel().getSelectedItem();
        if (at != null) {
            show(at);
        }
    }

    void openSelected() {
        Item at = list.getSelectionModel().getSelectedItem();
        if (at != null) {
            open(at);
        }
    }

    void draftSelected() {
        if (list.getSelectionModel().getSelectedItem() instanceof PromptItem p) {
            host.draft(p.prompt().text());
        }
    }

    void copySelected() {
        Item at = list.getSelectionModel().getSelectedItem();
        RowMenus.copy(at == null ? null : at.copyText());
    }

    /** Puts the filter's caret in its field (the pane's own Find). */
    void focusFilter() {
        filter.requestFocus();
        filter.selectAll();
    }

    // --- rows -----------------------------------------------------------------------------------------------------

    /** What a row's first line says: a prompt's words on one line, cut; an artifact's name. Pure. */
    static String headline(Item item) {
        String text = switch (item) {
            case PromptItem p -> p.prompt().text();
            case ArtifactItem a -> a.artifact().name();
        };
        String one = text.strip().replaceAll("\\s+", " ");
        return one.length() > ROW_CHARS ? one.substring(0, ROW_CHARS) + "…" : one;
    }

    /** What a row's second line says: what kind it is, its turn, its time, and its session last (All Sessions). */
    String meta(Item item) {
        List<String> parts = new ArrayList<>();
        if (item instanceof ArtifactItem a) {
            parts.add(kindText(a.artifact()));
        }
        ChatHistory.Prompt p = item.prompt();
        if (p != null) {
            parts.add(tr("ade.history.turn", p.turn()));
            if (p.at() > 0) {
                parts.add(when(p.at(), System.currentTimeMillis()));
            }
            if (item instanceof PromptItem) {
                if (p.autofix()) {
                    parts.add(tr("ade.history.autofix"));
                }
                if (p.duringTurn()) {
                    parts.add(tr("ade.history.duringTurn"));
                }
                if (p.images() > 0) {
                    parts.add(tr("ade.history.images", p.images()));
                }
            }
        }
        if (scope == Scope.ALL) {
            parts.add(host.titleOf(item.record())); // last: a long title is what the row's width cuts
        }
        return String.join(" · ", parts);
    }

    /** An artifact's kind, as its row says it: a file with its lines, a picture, a plan, a link. */
    static String kindText(ChatHistory.Artifact a) {
        return switch (a.kind()) {
            case FILE -> {
                String lines = a.added() + a.removed() > 0 ? " +" + a.added() + " −" + a.removed() : "";
                yield tr(a.created() ? "ade.history.kind.fileCreated" : "ade.history.kind.file") + lines;
            }
            case IMAGE -> tr("ade.history.kind.image");
            case PLAN -> tr("ade.history.kind.plan");
            case LINK -> tr("ade.history.kind.link");
        };
    }

    private static Node icon(Item item) {
        if (item instanceof ArtifactItem a) {
            return switch (a.artifact().kind()) {
                case FILE -> Icons.fileSheet();
                case IMAGE -> Icons.image();
                case PLAN -> Icons.outline();
                case LINK -> Icons.htmlPreview();
            };
        }
        return Icons.history();
    }

    /** Characters of a prompt the find bar looks for when its card is not in the transcript any more. */
    static final int FIND_CHARS = 60;

    /**
     * What to find for a prompt the transcript no longer shows as a card: its first line that says something, cut at
     * {@link #FIND_CHARS} on a word's end. Pure.
     */
    static String findPhrase(String prompt) {
        String line = "";
        for (String l : prompt.split("\n")) {
            if (!l.isBlank()) {
                line = l.strip().replaceAll("\\s+", " ");
                break;
            }
        }
        if (line.length() <= FIND_CHARS) {
            return line;
        }
        int cut = line.lastIndexOf(' ', FIND_CHARS);
        return line.substring(0, cut > FIND_CHARS / 2 ? cut : FIND_CHARS);
    }

    /** When a prompt was sent: its time today, else its date and time. Pure but for the clock and zone. */
    static String when(long at, long now) {
        ZoneId zone = ZoneId.systemDefault();
        ZonedDateTime t = Instant.ofEpochMilli(at).atZone(zone);
        boolean today = t.toLocalDate().equals(LocalDate.ofInstant(Instant.ofEpochMilli(now), zone));
        DateTimeFormatter f = today
                ? DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT)
                : DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT);
        return f.withLocale(Locale.getDefault()).format(t);
    }

    private static final class Row extends ListCell<Item> {
        private final AdeHistoryPane pane;
        private final Label head = new Label();
        private final Label meta = new Label();
        private final StackPane glyph = new StackPane();
        private final HBox box;

        Row(AdeHistoryPane pane, ListView<Item> list) {
            this.pane = pane;
            head.getStyleClass().add("ade-history-text");
            head.setWrapText(true);
            head.setMinWidth(0);
            meta.getStyleClass().add("ade-history-meta");
            meta.setWrapText(true);
            meta.setMinWidth(0);
            glyph.getStyleClass().add("ade-history-glyph");
            glyph.setMinWidth(Region.USE_PREF_SIZE);
            VBox words = UiZoom.spacing(new VBox(head, meta), 2);
            words.setMinWidth(0);
            HBox.setHgrow(words, Priority.ALWAYS);
            box = UiZoom.spacing(new HBox(glyph, words), 8);
            box.setAlignment(Pos.TOP_LEFT);
            prefWidthProperty().bind(list.widthProperty().subtract(UiZoom.px(20)));
            setMaxWidth(Region.USE_PREF_SIZE);
            setAccessibleRole(AccessibleRole.LIST_ITEM);
        }

        @Override
        protected void updateItem(@Nullable Item item, boolean empty) {
            super.updateItem(item, empty);
            if (empty || item == null) {
                setGraphic(null);
                setText(null);
                setAccessibleText(null);
                return;
            }
            String line = headline(item);
            String about = pane.meta(item);
            head.setText(line);
            meta.setText(about);
            glyph.getChildren().setAll(icon(item));
            setText(null);
            setGraphic(box);
            setAccessibleText(line + ". " + about);
        }
    }

    // --- tests --------------------------------------------------------------------------------------------------

    /** The rows the list shows now, filtered (tests). */
    List<Item> shownItems() {
        return List.copyOf(shownItems);
    }

    ListView<Item> list() {
        return list;
    }

    TextField filter() {
        return filter;
    }

    Label placeholder() {
        return placeholder;
    }

    /** The ids of the sessions it read last (tests). */
    Set<String> readIds() {
        return Set.copyOf(read.keySet());
    }
}

package com.editora.ui;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.BasicFileAttributes;
import java.nio.file.attribute.PosixFileAttributes;
import java.nio.file.attribute.PosixFilePermission;
import java.nio.file.attribute.PosixFilePermissions;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.Set;

import javafx.application.Platform;
import javafx.beans.value.ChangeListener;
import javafx.geometry.HPos;
import javafx.geometry.Pos;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextField;
import javafx.scene.control.TitledPane;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

import com.editora.editor.EditorBuffer;
import com.editora.editor.UiZoom;
import com.editora.editorconfig.EditorConfigCharset;
import com.editora.markdown.WordCount;
import com.editora.text.LanguageRegistry;
import org.fxmisc.richtext.model.TwoDimensional;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * Tool window content showing live information about the active editor: file metadata,
 * text settings, counts, caret position, and the character under the caret.
 */
public class FileInformationPanel extends VBox implements ToolWindowContent {

    private static final DateTimeFormatter DATE_FORMAT =
            DateTimeFormatter.ofPattern("d MMM uuuu 'at' h:mm a", Locale.getDefault());

    private final TextField createdValue = value();
    private final TextField modifiedValue = value();
    private final TextField sizeValue = value();
    private final TextField tagsValue = value();
    private final TextField permissionsValue = value();
    private final TextField ownerValue = value();
    private final TextField fullPathValue = value();

    private final TextField encodingValue = value();
    private final TextField lineEndingsValue = value();
    private final TextField modeValue = value();

    private final TextField linesValue = value();
    private final TextField charsValue = value();
    private final TextField wordsValue = value();
    private final TextField locationValue = value();
    private final TextField lineValue = value();
    private final TextField columnValue = value();

    private final TextField codePointValue = value();
    private final TextField charNameValue = value();
    private final TextField charBlockValue = value();
    private final TextField charCategoryValue = value();

    private @Nullable EditorBuffer attached;
    /** Generation of the latest disk read / word count; a result for an older one is dropped (FX thread). */
    private long fileGen;

    private long wordGen;

    private final ChangeListener<Number> caretListener = (o, w, n) -> refreshCaret();
    // Edits fire the whole-document word count, so ride the debounced delta stream (not textProperty, which
    // materializes the whole document on every keystroke just to notify) — and only while the panel is visible.
    private org.reactfx.@Nullable Subscription textSub;

    public FileInformationPanel() {
        getStyleClass().add("file-info-panel");
        UiZoom.spacing(this, 6);
        buildUI();
        // A closed tool window is removed from the scene (getScene() == null), so the caret/edit refreshes below
        // no-op while hidden; refresh once when it's (re)opened so a freshly-shown panel is current.
        sceneProperty().addListener((o, was, now) -> {
            if (now != null) {
                refresh();
            }
        });
        refresh();
    }

    /** The panel does real work only while its tool window is open (its node is in the scene). */
    private boolean visible() {
        return getScene() != null;
    }

    @Override
    public void focusFirstItem() {
        // No navigable list here — just move focus into the panel (it's read-only info).
        setFocusTraversable(true);
        requestFocus();
    }

    public void attach(@Nullable EditorBuffer buffer) {
        if (attached != null) {
            attached.getArea().caretPositionProperty().removeListener(caretListener);
        }
        if (textSub != null) {
            textSub.unsubscribe();
            textSub = null;
        }
        attached = buffer;
        if (buffer != null) {
            buffer.getArea().caretPositionProperty().addListener(caretListener);
            textSub = buffer.getArea()
                    .plainTextChanges()
                    .successionEnds(Duration.ofMillis(200))
                    .subscribe(ignore -> refreshText());
        }
        refresh();
    }

    // --- UI construction ---

    private void buildUI() {
        Region fileView = buildFileView();
        getChildren().add(fileView);
        VBox.setVgrow(fileView, Priority.ALWAYS);
    }

    private Region buildFileView() {
        VBox box = UiZoom.spacing(
                new VBox(
                        section(tr("fileinfo.section.file"), buildFileGrid()),
                        section(tr("fileinfo.section.textSettings"), buildTextSettingsGrid()),
                        section(tr("fileinfo.section.count"), buildCountBox()),
                        section(tr("fileinfo.section.character"), buildCharacterGrid())),
                10);
        UiZoom.padding(box, 8);
        ScrollPane scroll = new ScrollPane(box);
        scroll.setFitToWidth(true);
        scroll.getStyleClass().add("file-info-scroll");
        return scroll;
    }

    private TitledPane section(String title, Region content) {
        TitledPane pane = new TitledPane(title, content);
        pane.getStyleClass().add("file-info-section");
        pane.setExpanded(true);
        return pane;
    }

    private GridPane buildFileGrid() {
        GridPane g = grid();
        int r = 0;
        addRow(g, r++, tr("fileinfo.row.created"), createdValue);
        addRow(g, r++, tr("fileinfo.row.modified"), modifiedValue);
        addRow(g, r++, tr("fileinfo.row.size"), sizeValue);
        addRow(g, r++, tr("fileinfo.row.tags"), tagsValue);
        addRow(g, r++, tr("fileinfo.row.permissions"), permissionsValue);
        addRow(g, r++, tr("fileinfo.row.owner"), ownerValue);
        addRow(g, r, tr("fileinfo.row.fullPath"), fullPathValue);
        return g;
    }

    private GridPane buildTextSettingsGrid() {
        GridPane g = grid();
        addRow(g, 0, tr("fileinfo.row.encoding"), encodingValue);
        addRow(g, 1, tr("fileinfo.row.lineEndings"), lineEndingsValue);
        addRow(g, 2, tr("fileinfo.row.mode"), modeValue);
        return g;
    }

    private VBox buildCountBox() {
        GridPane totals = grid();
        addRow(totals, 0, tr("fileinfo.row.lines"), linesValue);
        addRow(totals, 1, tr("fileinfo.row.characters"), charsValue);
        addRow(totals, 2, tr("fileinfo.row.words"), wordsValue);

        GridPane caret = grid();
        addRow(caret, 0, tr("fileinfo.row.location"), locationValue);
        addRow(caret, 1, tr("fileinfo.row.line"), lineValue);
        addRow(caret, 2, tr("fileinfo.row.column"), columnValue);

        return UiZoom.spacing(new VBox(totals, caret), 10);
    }

    private GridPane buildCharacterGrid() {
        GridPane g = grid();
        addRow(g, 0, tr("fileinfo.row.codePoint"), codePointValue);
        addRow(g, 1, tr("fileinfo.row.name"), charNameValue);
        addRow(g, 2, tr("fileinfo.row.block"), charBlockValue);
        addRow(g, 3, tr("fileinfo.row.category"), charCategoryValue);
        return g;
    }

    private GridPane grid() {
        GridPane g = new GridPane();
        g.getStyleClass().add("file-info-grid");
        UiZoom.gaps(g, 12, 6);
        GridPane.setHgrow(new Region(), Priority.ALWAYS);
        return g;
    }

    private void addRow(GridPane g, int row, String key, TextField valueField) {
        Label k = new Label(key);
        k.getStyleClass().add("file-info-key");
        k.setLabelFor(valueField); // the value reads as its key
        GridPane.setHgrow(valueField, Priority.ALWAYS);
        GridPane.setHalignment(valueField, HPos.RIGHT);
        g.add(k, 0, row);
        g.add(valueField, 1, row);
    }

    /**
     * A value field rendered as a read-only, borderless text field so values can be selected and
     * copied. {@code minWidth = 0} lets it shrink, so a long value (e.g. the full path) can't force
     * the grid wider than the tool window and trigger scrollbars / truncate the key labels.
     */
    private TextField value() {
        TextField f = new TextField("–");
        f.setEditable(false);
        f.getStyleClass().add("file-info-value");
        f.setAlignment(Pos.CENTER_RIGHT);
        f.setMaxWidth(Double.MAX_VALUE);
        f.setMinWidth(0);
        f.setPrefColumnCount(0);
        return f;
    }

    // --- Live refresh ---

    private void refresh() {
        if (!visible()) {
            return; // hidden tool window: nothing on screen to update; refreshed on open via the scene listener
        }
        if (attached == null) {
            clearAll();
            return;
        }
        refreshFile(attached.getPath()); // reads disk attributes — only on attach (tab switch) while shown, not edits
        refreshTextSettings(attached);
        refreshCounts(attached);
        refreshCharacter(attached);
    }

    /** Caret moved: only the position, selection, and character-under-caret change — never the word total (which
     *  changes only on an edit) and never a whole-document materialize or a file read. No-op while hidden. */
    private void refreshCaret() {
        if (attached == null || !visible()) {
            return;
        }
        refreshPositionAndTotals(attached); // cheap: getLength()/paragraphs count, no word count, no getText()
        refreshCharacter(attached);
    }

    /** Text edited (debounced): re-derive the in-memory counts (incl. the O(n) word count) + char info; disk
     *  metadata only changes on save (which re-attaches), so still no file read here. No-op while hidden. */
    private void refreshText() {
        if (attached == null) {
            clearAll();
            return;
        }
        if (!visible()) {
            return;
        }
        refreshTextSettings(attached);
        refreshCounts(attached);
        refreshCharacter(attached);
    }

    private void clearAll() {
        for (TextField l : new TextField[] {
            createdValue,
            modifiedValue,
            sizeValue,
            tagsValue,
            permissionsValue,
            ownerValue,
            fullPathValue,
            encodingValue,
            lineEndingsValue,
            modeValue,
            linesValue,
            charsValue,
            wordsValue,
            locationValue,
            lineValue,
            columnValue,
            codePointValue,
            charNameValue,
            charBlockValue,
            charCategoryValue
        }) {
            l.setText("–");
        }
    }

    /**
     * The disk facts of {@code path}. They are read away from the FX thread — a stat can stall on a cold
     * network mount, and for an SFTP file it is a server round trip — and applied when they arrive, unless a
     * newer attach has superseded them; until then the previous values stay (a few milliseconds, no flash).
     */
    private void refreshFile(@Nullable Path path) {
        tagsValue.setText("–");
        long gen = ++fileGen;
        if (path == null) {
            showFileFacts(FileFacts.NONE);
            fullPathValue.setText(tr("common.untitled"));
            return;
        }
        fullPathValue.setText(path.toString());
        Thread.ofVirtual().name("editora-file-info").start(() -> {
            FileFacts facts = FileFacts.read(path);
            Platform.runLater(() -> {
                if (gen == fileGen) {
                    showFileFacts(facts);
                }
            });
        });
    }

    private void showFileFacts(FileFacts facts) {
        createdValue.setText(facts.created());
        modifiedValue.setText(facts.modified());
        sizeValue.setText(facts.size());
        permissionsValue.setText(facts.permissions());
        ownerValue.setText(facts.owner());
    }

    /** What the panel shows about a file on disk, formatted; read on a worker thread by {@link #read}. */
    record FileFacts(String created, String modified, String size, String permissions, String owner) {

        static final FileFacts NONE = new FileFacts("–", "–", "–", "–", "–");

        /** Reads {@code path}'s attributes; a fact the filesystem does not report, or a missing file, is a dash. */
        static FileFacts read(Path path) {
            String created = "–";
            String modified = "–";
            String size = "–";
            try {
                BasicFileAttributes basic = Files.readAttributes(path, BasicFileAttributes.class);
                // SFTP (and some filesystems) don't report a creation/modified time — guard the nulls.
                created = basic.creationTime() != null
                        ? formatTime(basic.creationTime().toInstant())
                        : "–";
                modified = basic.lastModifiedTime() != null
                        ? formatTime(basic.lastModifiedTime().toInstant())
                        : "–";
                size = formatSize(basic.size());
            } catch (IOException | RuntimeException e) {
                // a file that is gone, or a provider that refuses: dashes
            }
            String permissions = "–";
            String owner = "–";
            try {
                PosixFileAttributes posix = Files.readAttributes(path, PosixFileAttributes.class);
                // SFTP returns POSIX attributes but with a null owner/permissions — guard them.
                permissions = posix.permissions() != null ? formatPermissions(posix.permissions()) : "–";
                owner = posix.owner() != null ? posix.owner().getName() : "–";
            } catch (IOException | RuntimeException e) {
                // UnsupportedOperationException on a non-POSIX filesystem; a vanished file
            }
            return new FileFacts(created, modified, size, permissions, owner);
        }
    }

    private void refreshTextSettings(EditorBuffer buffer) {
        String charset = buffer.getEffectiveCharset();
        encodingValue.setText(
                EditorConfigCharset.UTF_8.equals(charset)
                        ? tr("fileinfo.encoding.utf8")
                        : EditorConfigCharset.displayName(charset));
        lineEndingsValue.setText(buffer.getLineEnding());
        modeValue.setText(modeLabel(buffer));
    }

    private static String modeLabel(EditorBuffer buffer) {
        String lang = buffer.getLanguage();
        if (lang == null || lang.isEmpty() || lang.equals(LanguageRegistry.plaintext())) {
            return tr("fileinfo.mode.general");
        }
        return lang.substring(0, 1).toUpperCase(Locale.ROOT) + lang.substring(1);
    }

    /**
     * Full counts: the cheap position/totals now, and the O(n) word count on a worker thread. Only on an edit
     * (debounced) or on attach/open — never per caret move. The text is the buffer's versioned snapshot, shared
     * with every other whole-document consumer rather than copied out of RichTextFX again; the count of a
     * superseded snapshot (a newer attach or edit) is dropped.
     */
    private void refreshCounts(EditorBuffer buffer) {
        refreshPositionAndTotals(buffer);
        String text = buffer.getContent();
        long gen = ++wordGen;
        Thread.ofVirtual().name("editora-file-info").start(() -> {
            int words = WordCount.words(text); // the status bar's count, so the two agree
            Platform.runLater(() -> {
                if (gen == wordGen && attached == buffer) {
                    wordsValue.setText(formatNum(words));
                }
            });
        });
    }

    /** How many lines a selection from paragraph {@code first} to column {@code endColumn} of paragraph
     *  {@code last} counts, as {@code String.lines()} counts its text. Pure. */
    static int selectedLines(int first, int last, int endColumn) {
        return Math.max(1, endColumn == 0 ? last - first : last - first + 1);
    }

    /** Line/char totals, selection, and caret location — all cheap (no whole-document {@code getText()}: char count
     *  comes from {@code getLength()} and line count from the paragraph list). Safe to run on every caret move. */
    private void refreshPositionAndTotals(EditorBuffer buffer) {
        var area = buffer.getArea();
        int lineCount = area.getParagraphs().size();
        int charCount = area.getLength();

        int selectedChars = area.getSelection().getLength();
        int selectedLines;
        if (selectedChars > 0) {
            // From the paragraphs the ends are in, not a copy of the selection (a Select All then made every
            // Shift+arrow copy the document: PERF-08, Pauta 6.2.0). As String.lines(): a selection that ends
            // just after a line break does not count the line it ends on.
            var sel = area.getSelection();
            var from = area.offsetToPosition(sel.getStart(), TwoDimensional.Bias.Forward);
            var to = area.offsetToPosition(sel.getEnd(), TwoDimensional.Bias.Forward);
            selectedLines = selectedLines(from.getMajor(), to.getMajor(), to.getMinor());
        } else {
            selectedLines = 0;
        }

        linesValue.setText(
                selectedLines > 0 ? formatNum(lineCount) + " (" + selectedLines + ")" : formatNum(lineCount));
        charsValue.setText(
                selectedChars > 0 ? formatNum(charCount) + " (" + selectedChars + ")" : formatNum(charCount));

        locationValue.setText(formatNum(area.getCaretPosition()));
        lineValue.setText(formatNum(area.getCurrentParagraph() + 1));
        columnValue.setText(formatNum(area.getCaretColumn() + 1));
    }

    private void refreshCharacter(EditorBuffer buffer) {
        var area = buffer.getArea();
        int caret = area.getCaretPosition();
        int len = area.getLength();
        if (caret < 0 || caret >= len) {
            codePointValue.setText("–");
            charNameValue.setText("–");
            charBlockValue.setText("–");
            charCategoryValue.setText("–");
            return;
        }
        // Read just the char(s) at the caret (up to a surrogate pair) — not the whole document.
        String at = area.getText(caret, Math.min(caret + 2, len));
        int codePoint = at.codePointAt(0);
        codePointValue.setText(String.format("U+%04X", codePoint));
        String name = Character.getName(codePoint);
        charNameValue.setText(name == null ? "–" : name);
        Character.UnicodeBlock block = Character.UnicodeBlock.of(codePoint);
        charBlockValue.setText(block == null ? "–" : friendlyBlockName(block));
        charCategoryValue.setText(categoryName(Character.getType(codePoint)));
    }

    // --- Formatting helpers ---

    private static String formatTime(Instant instant) {
        return DATE_FORMAT.format(instant.atZone(ZoneId.systemDefault()));
    }

    private static String formatSize(long bytes) {
        if (bytes < 1024) {
            return bytes + " bytes";
        }
        if (bytes < 1024 * 1024) {
            return String.format("%,d kB (%,d bytes)", bytes / 1024, bytes);
        }
        return String.format("%.1f MB (%,d bytes)", bytes / (1024.0 * 1024.0), bytes);
    }

    private static String formatNum(long n) {
        return String.format("%,d", n);
    }

    private static String formatPermissions(Set<PosixFilePermission> perms) {
        int octal = 0;
        if (perms.contains(PosixFilePermission.OWNER_READ)) octal |= 0400;
        if (perms.contains(PosixFilePermission.OWNER_WRITE)) octal |= 0200;
        if (perms.contains(PosixFilePermission.OWNER_EXECUTE)) octal |= 0100;
        if (perms.contains(PosixFilePermission.GROUP_READ)) octal |= 040;
        if (perms.contains(PosixFilePermission.GROUP_WRITE)) octal |= 020;
        if (perms.contains(PosixFilePermission.GROUP_EXECUTE)) octal |= 010;
        if (perms.contains(PosixFilePermission.OTHERS_READ)) octal |= 04;
        if (perms.contains(PosixFilePermission.OTHERS_WRITE)) octal |= 02;
        if (perms.contains(PosixFilePermission.OTHERS_EXECUTE)) octal |= 01;
        return String.format("%o (-%s)", octal, PosixFilePermissions.toString(perms));
    }

    private static String friendlyBlockName(Character.UnicodeBlock block) {
        String raw = block.toString();
        StringBuilder out = new StringBuilder(raw.length());
        boolean nextUpper = true;
        for (char c : raw.toCharArray()) {
            if (c == '_') {
                out.append(' ');
                nextUpper = true;
            } else if (nextUpper) {
                out.append(c);
                nextUpper = false;
            } else {
                out.append(Character.toLowerCase(c));
            }
        }
        return out.toString();
    }

    private static String categoryName(int type) {
        return switch (type) {
            case Character.UPPERCASE_LETTER -> tr("char.cat.Lu");
            case Character.LOWERCASE_LETTER -> tr("char.cat.Ll");
            case Character.TITLECASE_LETTER -> tr("char.cat.Lt");
            case Character.MODIFIER_LETTER -> tr("char.cat.Lm");
            case Character.OTHER_LETTER -> tr("char.cat.Lo");
            case Character.NON_SPACING_MARK -> tr("char.cat.Mn");
            case Character.COMBINING_SPACING_MARK -> tr("char.cat.Mc");
            case Character.ENCLOSING_MARK -> tr("char.cat.Me");
            case Character.DECIMAL_DIGIT_NUMBER -> tr("char.cat.Nd");
            case Character.LETTER_NUMBER -> tr("char.cat.Nl");
            case Character.OTHER_NUMBER -> tr("char.cat.No");
            case Character.SPACE_SEPARATOR -> tr("char.cat.Zs");
            case Character.LINE_SEPARATOR -> tr("char.cat.Zl");
            case Character.PARAGRAPH_SEPARATOR -> tr("char.cat.Zp");
            case Character.CONTROL -> tr("char.cat.Cc");
            case Character.FORMAT -> tr("char.cat.Cf");
            case Character.SURROGATE -> tr("char.cat.Cs");
            case Character.PRIVATE_USE -> tr("char.cat.Co");
            case Character.UNASSIGNED -> tr("char.cat.Cn");
            case Character.DASH_PUNCTUATION -> tr("char.cat.Pd");
            case Character.START_PUNCTUATION -> tr("char.cat.Ps");
            case Character.END_PUNCTUATION -> tr("char.cat.Pe");
            case Character.CONNECTOR_PUNCTUATION -> tr("char.cat.Pc");
            case Character.OTHER_PUNCTUATION -> tr("char.cat.Po");
            case Character.INITIAL_QUOTE_PUNCTUATION -> tr("char.cat.Pi");
            case Character.FINAL_QUOTE_PUNCTUATION -> tr("char.cat.Pf");
            case Character.MATH_SYMBOL -> tr("char.cat.Sm");
            case Character.CURRENCY_SYMBOL -> tr("char.cat.Sc");
            case Character.MODIFIER_SYMBOL -> tr("char.cat.Sk");
            case Character.OTHER_SYMBOL -> tr("char.cat.So");
            default -> tr("char.cat.unknown");
        };
    }
}

package com.editora.editor.markdown;

import java.util.List;
import java.util.Locale;
import java.util.function.BooleanSupplier;

import javafx.scene.Node;
import javafx.scene.control.Menu;
import javafx.scene.control.MenuItem;
import javafx.scene.control.SeparatorMenuItem;

import com.editora.editor.EditorBuffer;
import com.editora.editor.MenuChords;
import com.editora.editor.MenuIcons;
import com.editora.editor.RowReasons;
import com.editora.markdown.MarkdownTable;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * The "Markdown" submenu of the editor's right-click menu: inline markers, link, lists, heading level, the
 * Table submenu and the table of contents — the same actions the palette commands run.
 *
 * <p>Items are labelled with the command's title without its group prefix: under "Markdown ▸ Table" an
 * item reads "Add Row", not "Table: Add Row". Table items that need the caret in a table are disabled
 * when it is not, instead of doing nothing when chosen.
 */
public final class MarkdownMenus {

    private MarkdownMenus() {}

    /**
     * A palette title without its group: {@code "Markdown: Bold"} → {@code "Bold"}, {@code "Tableau :
     * Insérer…"} → {@code "Insérer…"}. A title with no group is returned as it is. Pure.
     */
    public static String label(String commandTitle) {
        int colon = commandTitle.indexOf(':');
        if (colon <= 0 || colon > 24 || colon + 1 >= commandTitle.length()) {
            return commandTitle;
        }
        String rest = commandTitle.substring(colon + 1).strip();
        if (rest.isEmpty()) {
            return commandTitle;
        }
        return rest.substring(0, 1).toUpperCase(Locale.ROOT) + rest.substring(1);
    }

    public static List<MenuItem> items(EditorBuffer b) {
        return items(b, null);
    }

    /** @param insertImage opens the image chooser (it lives in {@code ui}); null when none is wired */
    public static List<MenuItem> items(EditorBuffer b, @Nullable Runnable insertImage) {
        MarkdownEditing md = b.markdown();
        // Read from the caret's line alone: a reference's definition is looked up by the command, off FX.
        boolean onLink = md.looksLikeLinkAtCaret();
        return List.of(
                item("command.markdown.bold", MenuIcons.bold(), () -> md.formatInline("**")),
                item("command.markdown.italic", MenuIcons.italic(), () -> md.formatInline("*")),
                item("command.markdown.strikethrough", MenuIcons.strikethrough(), () -> md.formatInline("~~")),
                item("command.markdown.code", MenuIcons.code(), () -> md.formatInline("`")),
                new SeparatorMenuItem(),
                item("command.markdown.link", MenuIcons.link(), md::formatLinkFromClipboard),
                item("command.markdown.editLink", null, md::editLinkInteractive),
                enabledWhen(
                        item("command.markdown.removeLink", null, md::removeLink),
                        () -> onLink,
                        "row.unavailable.notOnLink"),
                enabledWhen(
                        item("command.markdown.linkToReference", null, () -> md.convertLink(false)),
                        () -> onLink,
                        "row.unavailable.notOnLink"),
                enabledWhen(
                        item("command.markdown.linkToInline", null, () -> md.convertLink(true)),
                        () -> onLink,
                        "row.unavailable.notOnLink"),
                enabledWhen(
                        item("command.markdown.convertWikiLink", null, md::convertWikiLink),
                        () -> onLink,
                        "row.unavailable.notOnWikiLink"),
                enabledWhen(
                        item("command.markdown.openLink", null, () -> b.openLinkUnderCaret(opened -> {})),
                        () -> onLink,
                        "row.unavailable.notOnLink"),
                new SeparatorMenuItem(),
                item("command.markdown.bulletList", MenuIcons.bulletList(), md::formatBulletList),
                item("command.markdown.orderedList", MenuIcons.orderedList(), md::formatOrderedList),
                item("command.markdown.taskList", MenuIcons.taskList(), md::formatTaskList),
                item("command.markdown.toggleTaskDone", null, md::toggleTaskDone),
                item("command.markdown.renumberList", null, () -> md.renumberList(false)),
                item("command.markdown.blockquote", MenuIcons.quote(), md::formatBlockquote),
                item("command.markdown.codeFence", MenuIcons.code(), md::formatCodeFence),
                item("command.markdown.headingPromote", null, () -> md.formatHeading(-1)),
                item("command.markdown.headingDemote", null, () -> md.formatHeading(1)),
                new SeparatorMenuItem(),
                tableMenu(md),
                item("command.markdown.toc", MenuIcons.bulletList(), md::insertOrUpdateToc),
                item(
                        "command.markdown.numberHeadings",
                        null,
                        () -> MarkdownFormatting.numberHeadings(b, outcome -> {})),
                item(
                        "command.markdown.removeHeadingNumbers",
                        null,
                        () -> MarkdownFormatting.removeHeadingNumbers(b, outcome -> {})),
                item(
                        "command.markdown.formatDocument",
                        null,
                        () -> MarkdownFormatting.formatDocument(b, outcome -> {})),
                item(
                        "command.markdown.formatSelection",
                        null,
                        () -> MarkdownFormatting.formatSelection(b, outcome -> {})),
                item("command.markdown.insertFootnote", null, md::insertFootnote),
                item("command.markdown.insertDate", null, md::insertDate),
                item("command.markdown.insertHorizontalRule", null, md::insertHorizontalRule),
                enabledWhen(
                        item("command.markdown.insertImage", MenuIcons.download(), insertImage),
                        () -> insertImage != null,
                        "row.unavailable.noImageChooser"),
                item(
                        "command.markdown.pasteAsMarkdown",
                        MenuIcons.paste(),
                        () -> md.pasteAsMarkdown(true, markdown -> {
                            if (markdown != null) {
                                b.insertAtCaret(markdown);
                            }
                        })));
    }

    /** The "Table" submenu: insert, reformat, rows and columns, column alignment, CSV in and out. */
    private static Menu tableMenu(MarkdownEditing md) {
        boolean inTable = md.caretInTable();
        BooleanSupplier onTable = () -> inTable;
        Menu menu = new Menu(tr("menu.markdown.table"));
        menu.setGraphic(MenuIcons.table());
        menu.getItems()
                .addAll(
                        item("command.markdown.insertTable", MenuIcons.table(), md::insertTableInteractive),
                        enabledWhen(
                                item("command.markdown.reflowTable", null, md::reflowTable),
                                onTable,
                                "row.unavailable.notInTable"),
                        new SeparatorMenuItem(),
                        enabledWhen(
                                item("command.markdown.tableAddRow", MenuIcons.add(), md::tableAddRow),
                                onTable,
                                "row.unavailable.notInTable"),
                        enabledWhen(
                                item("command.markdown.tableAddRowAbove", MenuIcons.add(), md::tableAddRowAbove),
                                onTable,
                                "row.unavailable.notInTable"),
                        enabledWhen(
                                item("command.markdown.tableMoveRowUp", null, () -> md.tableMoveRow(true)),
                                onTable,
                                "row.unavailable.notInTable"),
                        enabledWhen(
                                item("command.markdown.tableMoveRowDown", null, () -> md.tableMoveRow(false)),
                                onTable,
                                "row.unavailable.notInTable"),
                        enabledWhen(
                                item("command.markdown.tableDeleteRow", MenuIcons.remove(), md::tableDeleteRow),
                                onTable,
                                "row.unavailable.notInTable"),
                        enabledWhen(
                                item("command.markdown.tableAddColumn", MenuIcons.add(), md::tableAddColumn),
                                onTable,
                                "row.unavailable.notInTable"),
                        enabledWhen(
                                item("command.markdown.tableDeleteColumn", MenuIcons.remove(), md::tableDeleteColumn),
                                onTable,
                                "row.unavailable.notInTable"),
                        enabledWhen(
                                item("command.markdown.tableAddColumnLeft", MenuIcons.add(), md::tableAddColumnLeft),
                                onTable,
                                "row.unavailable.notInTable"),
                        enabledWhen(
                                item("command.markdown.tableMoveColumnLeft", null, () -> md.tableMoveColumn(true)),
                                onTable,
                                "row.unavailable.notInTable"),
                        enabledWhen(
                                item("command.markdown.tableMoveColumnRight", null, () -> md.tableMoveColumn(false)),
                                onTable,
                                "row.unavailable.notInTable"),
                        new SeparatorMenuItem(),
                        enabledWhen(
                                item("command.markdown.tableSortAscending", null, () -> md.tableSort(true)),
                                onTable,
                                "row.unavailable.notInTable"),
                        enabledWhen(
                                item("command.markdown.tableSortDescending", null, () -> md.tableSort(false)),
                                onTable,
                                "row.unavailable.notInTable"),
                        enabledWhen(
                                item("command.markdown.tableDelete", MenuIcons.remove(), md::tableDelete),
                                onTable,
                                "row.unavailable.notInTable"),
                        new SeparatorMenuItem(),
                        enabledWhen(
                                item(
                                        "command.markdown.tableAlignLeft",
                                        MenuIcons.alignLeft(),
                                        () -> md.tableSetAlignment(MarkdownTable.Align.LEFT)),
                                onTable,
                                "row.unavailable.notInTable"),
                        enabledWhen(
                                item(
                                        "command.markdown.tableAlignCenter",
                                        MenuIcons.alignCenter(),
                                        () -> md.tableSetAlignment(MarkdownTable.Align.CENTER)),
                                onTable,
                                "row.unavailable.notInTable"),
                        enabledWhen(
                                item(
                                        "command.markdown.tableAlignRight",
                                        MenuIcons.alignRight(),
                                        () -> md.tableSetAlignment(MarkdownTable.Align.RIGHT)),
                                onTable,
                                "row.unavailable.notInTable"),
                        new SeparatorMenuItem(),
                        item("command.markdown.tableFromCsv", MenuIcons.paste(), md::tableFromCsv),
                        enabledWhen(
                                item("command.markdown.tableToCsv", MenuIcons.copy(), md::tableToCsv),
                                onTable,
                                "row.unavailable.notInTable"),
                        new SeparatorMenuItem(),
                        enabledWhen(
                                item(
                                        "command.markdown.tableExportCsv",
                                        MenuIcons.download(),
                                        () -> md.exportTableFile("csv")),
                                onTable,
                                "row.unavailable.notInTable"),
                        enabledWhen(
                                item(
                                        "command.markdown.tableExportExcel",
                                        MenuIcons.download(),
                                        () -> md.exportTableFile("xlsx")),
                                onTable,
                                "row.unavailable.notInTable"),
                        enabledWhen(
                                item(
                                        "command.markdown.tableExportOds",
                                        MenuIcons.download(),
                                        () -> md.exportTableFile("ods")),
                                onTable,
                                "row.unavailable.notInTable"));
        return menu;
    }

    private static MenuItem item(String commandKey, @Nullable Node icon, @Nullable Runnable action) {
        MenuItem mi = new MenuItem(label(tr(commandKey)));
        if (commandKey.startsWith("command.")) {
            MenuChords.tag(mi, commandKey.substring("command.".length()));
        }
        if (icon != null) {
            mi.setGraphic(icon);
        }
        mi.setOnAction(e -> {
            if (action != null) {
                action.run();
            }
        });
        return mi;
    }

    /** {@code item}, unavailable saying {@code reasonKey}'s sentence while {@code enabled} is false. */
    private static MenuItem enabledWhen(MenuItem item, BooleanSupplier enabled, String reasonKey) {
        return RowReasons.when(item, enabled.getAsBoolean(), reasonKey);
    }
}

package com.editora.editor.markdown;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;

import javafx.event.Event;
import javafx.geometry.Bounds;
import javafx.scene.Node;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.MenuItem;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.SeparatorMenuItem;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.stage.WindowEvent;

import com.editora.editor.EditorBuffer;
import com.editora.editor.MenuChords;
import com.editora.editor.MenuIcons;
import com.editora.editor.RowReasons;
import com.editora.perf.OffFx;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * The right-click menu of a buffer's rendered preview: Copy (rendered text), the link or code block under the
 * pointer, the exports that apply to the buffer's kind, Print. One per buffer; it owns the export and print actions
 * the window injects ({@link #setExportPdf} and the rest) and what the pointer was on when it was asked for, and
 * builds the menu itself on first use.
 *
 * <p>In Simple UI mode the menu keeps the copy actions, Go to Source, Enlarge, Export to PDF and Print — as the
 * Simple File menu keeps Print and Export to PDF — and hides Copy HTML, the other export formats (Word,
 * OpenDocument, PNG, SVG, Markwhen JSON). Checked on every showing, as the menu outlives a toggle.
 */
public final class PreviewMenu {

    private static final Runnable NONE = () -> {};

    private final EditorBuffer b;
    private final Supplier<@Nullable MarkdownPreview> preview;

    private Runnable exportPdf = NONE;
    private Runnable exportPng = NONE;
    private Runnable exportSvg = NONE;
    private Runnable print = NONE;
    private Runnable exportDocx = NONE;
    private Runnable exportOdt = NONE;
    private Runnable exportJson = NONE;

    /** The link / code block / node under the pointer (and its scene y) when the menu was asked for. */
    private @Nullable String link;

    private @Nullable String code;
    private @Nullable Node hit;
    private double hitY;
    private @Nullable ContextMenu menu;

    /**
     * @param buffer  the buffer whose preview this is
     * @param preview its Markdown preview, null until one is built
     */
    public PreviewMenu(EditorBuffer buffer, Supplier<@Nullable MarkdownPreview> preview) {
        this.b = buffer;
        this.preview = preview;
    }

    private static Runnable orNone(@Nullable Runnable action) {
        return action == null ? NONE : action;
    }

    /** Export to PDF (the window's command); null: nothing. Also the tree previews' menu item. */
    public void setExportPdf(@Nullable Runnable action) {
        exportPdf = orNone(action);
    }

    /** Typst's Export to PNG. */
    public void setExportPng(@Nullable Runnable action) {
        exportPng = orNone(action);
    }

    /** Typst's Export to SVG. */
    public void setExportSvg(@Nullable Runnable action) {
        exportSvg = orNone(action);
    }

    /** Print. Also the tree previews' menu item. */
    public void setPrint(@Nullable Runnable action) {
        print = orNone(action);
    }

    /** Markdown's Export to Word (.docx). */
    public void setExportDocx(@Nullable Runnable action) {
        exportDocx = orNone(action);
    }

    /** Markdown's Export to OpenDocument (.odt). */
    public void setExportOdt(@Nullable Runnable action) {
        exportOdt = orNone(action);
    }

    /** Markwhen's Export to JSON. */
    public void setExportJson(@Nullable Runnable action) {
        exportJson = orNone(action);
    }

    /** Runs the injected Export to PDF. */
    public void exportPdf() {
        exportPdf.run();
    }

    /** Runs the injected Print. */
    public void print() {
        print.run();
    }

    /**
     * Shows the menu for a right-click on {@code target} (the node the pointer was on, null for none) at scene y
     * {@code sceneY}, at screen {@code (screenX, screenY)} over {@code owner}.
     */
    public void show(Node owner, @Nullable Node target, double sceneY, double screenX, double screenY) {
        link = MarkdownRenderer.property(target, MarkdownRenderer.LINK_KEY);
        code = MarkdownRenderer.property(target, MarkdownRenderer.CODE_KEY);
        hit = target;
        hitY = sceneY;
        if (menu == null) {
            menu = build();
        }
        menu.show(owner, screenX, screenY);
    }

    /**
     * The menu's rows as a command fires them ({@code preview.copyAll} and the others, each row tagged with its
     * command): as a right-click on the node the preview's selection starts on would offer them, so Copy Link, Copy
     * Code, Go to Source and Enlarge are offered for what the selection is in, and not without a selection.
     */
    public List<MenuItem> commandMenu() {
        MarkdownPreview p = b.isMarkdown() ? preview.get() : null;
        PreviewSelection.Pos at =
                p != null && p.selection().isActive() ? p.selection().anchor() : null;
        Node target = at == null ? null : at.leaf();
        double y = 0;
        if (target != null) {
            Bounds bounds = target.localToScene(target.getLayoutBounds());
            y = (bounds.getMinY() + bounds.getMaxY()) / 2;
        }
        link = MarkdownRenderer.property(target, MarkdownRenderer.LINK_KEY);
        code = MarkdownRenderer.property(target, MarkdownRenderer.CODE_KEY);
        hit = target;
        hitY = y;
        ContextMenu m = menu;
        if (m == null) {
            m = build();
            menu = m;
        }
        Event.fireEvent(m, new WindowEvent(m, WindowEvent.WINDOW_SHOWING));
        return m.getItems();
    }

    /**
     * Copies the preview to the clipboard: the selection when the rendered Markdown has one, else all of it —
     * rendered plain text for Markdown, the source for a diagram.
     *
     * <p>Markdown additionally carries a {@code text/html} flavor ({@link MarkdownClipboardHtml}), so the same
     * copy pastes as <em>formatted</em> text into Word / Teams / Outlook / Gmail while a plain-text target
     * still gets the markup-stripped text. Both flavors always go on together: the consumer picks.
     */
    public void copy() {
        MarkdownPreview p = preview.get();
        if (p != null && b.isMarkdown() && p.copySelection()) {
            return;
        }
        copyAll();
    }

    private void copyAll() {
        String content = b.getContent();
        boolean markdown = b.isMarkdown();
        boolean math = MathImages.isEnabled();
        Path file = b.getPath();
        // Rendered, and its local images read, off the FX thread (PERF-01, Pauta 6.2.0); the clipboard is filled
        // when that is done.
        OffFx.then(
                "preview-copy-html",
                () -> new String[] {
                    markdown ? MarkdownRenderer.plainText(content) : content,
                    markdown ? MarkdownClipboardHtml.toHtml(content, math, file) : null
                },
                copied -> {
                    String[] both = copied.value();
                    ClipboardContent cc = new ClipboardContent();
                    cc.putString(both == null || both[0] == null ? content : both[0]);
                    if (both != null && both[1] != null) {
                        cc.putHtml(both[1]);
                    }
                    Clipboard.getSystemClipboard().setContent(cc);
                });
    }

    /**
     * Copies the preview's HTML <em>markup</em> as plain text (for pasting into an HTML file), as opposed to
     * {@link #copy}, which puts rendered rich text on the clipboard. Markdown only.
     */
    public boolean copyHtmlSource() {
        if (!b.isMarkdown()) {
            return false;
        }
        String content = b.getContent();
        boolean math = MathImages.isEnabled();
        // Parsed and rendered off the FX thread (PERF-01, Pauta 6.2.0); the clipboard is filled when that is done.
        OffFx.then(COPY_HTML_SITE, () -> MarkdownClipboardHtml.toMarkup(content, math), markup -> {
            if (markup.value() != null) {
                ClipboardContent cc = new ClipboardContent();
                cc.putString(markup.value());
                Clipboard.getSystemClipboard().setContent(cc);
            }
        });
        return true;
    }

    /** Where Copy HTML renders the document's markup: heard off the FX thread (PERF-01). */
    public static final String COPY_HTML_SITE = "PreviewMenu.copyHtmlSource";

    /**
     * The editor's Copy or Select All command, when the rendered Markdown is where the user is — only the
     * preview is showing, or its {@code pane} has the focus: Select All selects the preview's text, Copy copies its
     * selection. False (nothing done) anywhere else, and for Copy when nothing is selected there.
     */
    public boolean editCommand(@Nullable ScrollPane pane, boolean selectAll) {
        MarkdownPreview p = preview.get();
        if (p == null || !b.isMarkdown() || pane == null || !p.isShowing()) {
            return false;
        }
        if (!b.isPreviewOnly() && !pane.isFocused()) {
            return false;
        }
        return selectAll ? p.selection().selectAll() : p.copySelection();
    }

    /** What one of the editor's fold commands asks of the rendered Markdown ({@link #foldCommand}). */
    public enum Fold {
        FOLD,
        UNFOLD,
        TOGGLE,
        FOLD_ALL,
        UNFOLD_ALL
    }

    /**
     * The editor's Fold, Unfold, Toggle Fold, Fold All or Unfold All, when the rendered Markdown is where the user
     * is — only the preview is showing, or its {@code pane} has the focus (as {@link #editCommand}): the preview's
     * sections fold instead of the hidden or unfocused source. Fold, Unfold and Toggle act on the section at the
     * top of the view. False (nothing done) anywhere else: the editor's own command applies.
     */
    public boolean foldCommand(@Nullable ScrollPane pane, Fold what) {
        MarkdownPreview p = preview.get();
        if (p == null || !b.isMarkdown() || pane == null || !p.isShowing()) {
            return false;
        }
        if (!b.isPreviewOnly() && !pane.isFocused()) {
            return false;
        }
        switch (what) {
            case FOLD -> p.foldHere(true);
            case UNFOLD -> p.foldHere(false);
            case TOGGLE -> p.foldHere(null);
            case FOLD_ALL -> p.foldAll();
            case UNFOLD_ALL -> p.unfoldAll();
        }
        return true;
    }

    /** Runs {@code action} on the Markdown preview; nothing when there is none yet. */
    private void withPreview(Consumer<MarkdownPreview> action) {
        MarkdownPreview p = preview.get();
        if (p != null) {
            action.accept(p);
        }
    }

    private ContextMenu build() {
        MenuItem copyAll = new MenuItem(tr("previewmenu.copyAll"));
        copyAll.setGraphic(MenuIcons.copy());
        copyAll.setOnAction(ev -> copyAll());
        MenuChords.tag(copyAll, "preview.copyAll");
        ContextMenu m = new ContextMenu(copyAll);
        List<MenuItem> fullOnly = new ArrayList<>(); // hidden in Simple UI mode
        if (b.isMarkdown()) {
            // The selection: Copy is offered while there is one; Select All makes one.
            MenuItem copy = MenuChords.tag(new MenuItem(tr("previewmenu.copy")), "preview.copy");
            copy.setGraphic(MenuIcons.copy());
            copy.setOnAction(ev -> withPreview(MarkdownPreview::copySelection));
            MenuItem selectAll = new MenuItem(tr("previewmenu.selectAll"));
            selectAll.setOnAction(ev -> withPreview(p -> p.selection().selectAll()));
            // The editor's Select All does this while the preview has the keyboard, as it has after a right-click.
            MenuChords.tag(selectAll, "edit.selectAll");
            MenuItem toSource = new MenuItem(tr("previewmenu.goToSource"));
            toSource.setOnAction(ev -> withPreview(p -> p.jumpToSourceAt(hit, hitY)));
            MenuChords.tag(toSource, "preview.goToSource");
            MenuItem enlarge = new MenuItem(tr("previewmenu.enlarge"));
            enlarge.setOnAction(ev -> withPreview(p -> p.enlarge(MarkdownPreview.enlargeableAt(hit))));
            MenuChords.tag(enlarge, "preview.enlarge");
            m.getItems().add(0, copy);
            m.getItems().addAll(selectAll, toSource, enlarge);
            // Folding: the section the pointer is in (or the folded heading it is on), and all of them.
            MenuItem foldSection = MenuChords.tag(new MenuItem(tr("previewmenu.foldSection")), "preview.foldSection");
            foldSection.setOnAction(ev -> withPreview(p -> p.setFolded(p.sectionAt(hit), true)));
            MenuItem unfoldSection =
                    MenuChords.tag(new MenuItem(tr("previewmenu.unfoldSection")), "preview.unfoldSection");
            unfoldSection.setOnAction(ev -> withPreview(p -> p.setFolded(p.sectionAt(hit), false)));
            MenuItem foldAll = MenuChords.tag(new MenuItem(tr("previewmenu.foldAll")), "view.foldAll");
            foldAll.setOnAction(ev -> withPreview(MarkdownPreview::foldAll));
            MenuItem unfoldAll = MenuChords.tag(new MenuItem(tr("previewmenu.unfoldAll")), "view.unfoldAll");
            unfoldAll.setOnAction(ev -> withPreview(MarkdownPreview::unfoldAll));
            SeparatorMenuItem foldRule = new SeparatorMenuItem();
            m.getItems().addAll(foldRule, foldSection, unfoldSection, foldAll, unfoldAll);
            m.addEventHandler(WindowEvent.WINDOW_SHOWING, ev -> {
                MarkdownPreview p = preview.get();
                int section = p == null ? -1 : p.sectionAt(hit);
                boolean folded = p != null && p.isFolded(section);
                foldSection.setVisible(p != null && !folded && p.isFoldable(section));
                unfoldSection.setVisible(folded);
                boolean headings = p != null && p.hasFoldable();
                foldAll.setVisible(headings);
                unfoldAll.setVisible(headings);
                foldRule.setVisible(headings);
            });
            m.addEventHandler(WindowEvent.WINDOW_SHOWING, ev -> {
                MarkdownPreview p = preview.get();
                copy.setVisible(p != null && p.selection().isActive());
                RowReasons.when(selectAll, p != null, "row.unavailable.noPreview");
                Node picture = MarkdownPreview.enlargeableAt(hit);
                enlarge.setVisible(p != null && picture != null && PreviewLightbox.imageOf(picture) != null);
                toSource.setVisible(p != null && p.sourceLineAt(hit, hitY) >= 0);
            });
            // What the pointer was on when the menu opened: shown only when it was on one.
            MenuItem copyLink = new MenuItem(tr("previewmenu.copyLink"));
            copyLink.setGraphic(MenuIcons.copy());
            copyLink.setOnAction(ev -> MarkdownRenderer.copyToClipboard(link));
            MenuChords.tag(copyLink, "preview.copyLink");
            MenuItem copyCode = new MenuItem(tr("previewmenu.copyCode"));
            copyCode.setGraphic(MenuIcons.copy());
            copyCode.setOnAction(ev -> MarkdownRenderer.copyToClipboard(code));
            MenuChords.tag(copyCode, "preview.copyCode");
            m.getItems().addAll(0, List.of(copyLink, copyCode));
            m.setOnShowing(ev -> {
                copyLink.setVisible(link != null);
                copyCode.setVisible(code != null);
            });
            // Copy puts rendered rich text on the clipboard; this one puts the HTML markup itself.
            MenuItem copyHtml = MenuChords.tag(new MenuItem(tr("previewmenu.copyHtml")), "preview.copyHtml");
            copyHtml.setGraphic(MenuIcons.code());
            copyHtml.setOnAction(ev -> copyHtmlSource());
            m.getItems().add(copyHtml);
            fullOnly.add(copyHtml);
        }
        m.getItems().add(new SeparatorMenuItem());
        if (b.isMarkwhen()) {
            // Markwhen: JSON export + a timeline⇄calendar view switch (PDF/Word/Print don't apply).
            MenuItem json = MenuChords.tag(new MenuItem(tr("command.markwhen.exportJson")), "markwhen.exportJson");
            json.setGraphic(MenuIcons.download());
            json.setOnAction(ev -> exportJson.run());
            MenuItem viewToggle = MenuChords.tag(new MenuItem(), "markwhen.toggleView");
            viewToggle.setGraphic(MenuIcons.table());
            viewToggle.setOnAction(ev -> b.toggleMarkwhenView());
            MenuItem pdf = MenuChords.tag(new MenuItem(tr("previewmenu.exportPdf")), "preview.exportPdf");
            pdf.setGraphic(MenuIcons.download());
            pdf.setOnAction(ev -> exportPdf.run());
            MenuItem printItem = MenuChords.tag(new MenuItem(tr("previewmenu.print")), "preview.print");
            printItem.setGraphic(MenuIcons.print());
            printItem.setOnAction(ev -> print.run());
            m.getItems().addAll(json, viewToggle, new SeparatorMenuItem(), pdf, printItem);
            fullOnly.add(json);
            m.setOnShowing(ev -> viewToggle.setText(
                    b.getMarkwhenView() == EditorBuffer.MarkwhenView.TIMELINE
                            ? tr("markwhen.switchToCalendar")
                            : tr("markwhen.switchToTimeline")));
        } else {
            MenuItem pdf = MenuChords.tag(new MenuItem(tr("previewmenu.exportPdf")), "preview.exportPdf");
            pdf.setGraphic(MenuIcons.download());
            pdf.setOnAction(ev -> exportPdf.run());
            m.getItems().add(pdf);
            // Typst also exports to PNG / SVG natively (typst -f png/svg).
            if (b.isTypst()) {
                MenuItem png = MenuChords.tag(new MenuItem(tr("command.typst.exportPng")), "typst.exportPng");
                png.setGraphic(MenuIcons.download());
                png.setOnAction(ev -> exportPng.run());
                MenuItem svg = MenuChords.tag(new MenuItem(tr("command.typst.exportSvg")), "typst.exportSvg");
                svg.setGraphic(MenuIcons.download());
                svg.setOnAction(ev -> exportSvg.run());
                m.getItems().addAll(png, svg);
                fullOnly.addAll(List.of(png, svg));
            }
            // Word / OpenDocument export — Markdown only (not standalone diagrams).
            if (b.isMarkdown()) {
                MenuItem docx = MenuChords.tag(new MenuItem(tr("previewmenu.exportDocx")), "preview.exportDocx");
                docx.setGraphic(MenuIcons.download());
                docx.setOnAction(ev -> exportDocx.run());
                MenuItem odt = MenuChords.tag(new MenuItem(tr("previewmenu.exportOdt")), "preview.exportOdt");
                odt.setGraphic(MenuIcons.download());
                odt.setOnAction(ev -> exportOdt.run());
                m.getItems().addAll(docx, odt);
                fullOnly.addAll(List.of(docx, odt));
            }
            MenuItem printItem = MenuChords.tag(new MenuItem(tr("previewmenu.print")), "preview.print");
            printItem.setGraphic(MenuIcons.print());
            printItem.setOnAction(ev -> print.run());
            m.getItems().addAll(new SeparatorMenuItem(), printItem);
        }
        // An event handler, not setOnShowing: the branches above each install their own onShowing.
        m.addEventHandler(WindowEvent.WINDOW_SHOWING, ev -> {
            boolean full = !b.isSimpleMenu();
            fullOnly.forEach(item -> item.setVisible(full));
        });
        m.getStyleClass().add("editor-context-menu");
        return m;
    }
}

package com.editora.editor.markdown;

import java.io.ByteArrayOutputStream;
import java.lang.ref.WeakReference;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import javafx.application.Platform;
import javafx.collections.ObservableList;
import javafx.geometry.Pos;
import javafx.geometry.VPos;
import javafx.scene.AccessibleRole;
import javafx.scene.Cursor;
import javafx.scene.Group;
import javafx.scene.Node;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Label;
import javafx.scene.control.Separator;
import javafx.scene.control.Tooltip;
import javafx.scene.image.ImageView;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.shape.SVGPath;
import javafx.scene.text.Text;
import javafx.scene.text.TextAlignment;
import javafx.scene.text.TextFlow;

import com.editora.editor.ControlNames;
import com.editora.editor.LazyTooltip;
import com.editora.editor.PressableBox;
import com.editora.editor.highlight.CodeSniff;
import com.editora.editor.highlight.GrammarRegistry;
import com.editora.editor.highlight.SnippetHighlighter;
import com.editora.editor.highlight.TextMateHighlighter;
import com.editora.i18n.Messages;
import com.editora.markdown.MarkdownAlerts;
import com.editora.markdown.MarkdownDefinitions;
import com.editora.markdown.MarkdownEmoji;
import com.editora.markdown.MarkdownMarks;
import com.editora.markdown.MarkdownMath;
import com.editora.markdown.MarkdownWikiLinks;
import com.editora.perf.Looked;
import com.editora.perf.OffFx;
import org.commonmark.Extension;
import org.commonmark.ext.autolink.AutolinkExtension;
import org.commonmark.ext.footnotes.FootnoteDefinition;
import org.commonmark.ext.footnotes.FootnoteReference;
import org.commonmark.ext.footnotes.FootnotesExtension;
import org.commonmark.ext.footnotes.InlineFootnote;
import org.commonmark.ext.front.matter.YamlFrontMatterBlock;
import org.commonmark.ext.front.matter.YamlFrontMatterExtension;
import org.commonmark.ext.front.matter.YamlFrontMatterNode;
import org.commonmark.ext.gfm.strikethrough.Strikethrough;
import org.commonmark.ext.gfm.strikethrough.StrikethroughExtension;
import org.commonmark.ext.gfm.tables.TableBlock;
import org.commonmark.ext.gfm.tables.TableCell;
import org.commonmark.ext.gfm.tables.TableHead;
import org.commonmark.ext.gfm.tables.TableRow;
import org.commonmark.ext.gfm.tables.TablesExtension;
import org.commonmark.ext.ins.Ins;
import org.commonmark.ext.ins.InsExtension;
import org.commonmark.ext.task.list.items.TaskListItemMarker;
import org.commonmark.ext.task.list.items.TaskListItemsExtension;
import org.commonmark.node.AbstractVisitor;
import org.commonmark.node.BlockQuote;
import org.commonmark.node.BulletList;
import org.commonmark.node.Code;
import org.commonmark.node.CustomNode;
import org.commonmark.node.Emphasis;
import org.commonmark.node.FencedCodeBlock;
import org.commonmark.node.HardLineBreak;
import org.commonmark.node.Heading;
import org.commonmark.node.HtmlBlock;
import org.commonmark.node.HtmlInline;
import org.commonmark.node.Image;
import org.commonmark.node.IndentedCodeBlock;
import org.commonmark.node.Link;
import org.commonmark.node.ListItem;
import org.commonmark.node.OrderedList;
import org.commonmark.node.Paragraph;
import org.commonmark.node.SoftLineBreak;
import org.commonmark.node.SourceSpan;
import org.commonmark.node.StrongEmphasis;
import org.commonmark.node.ThematicBreak;
import org.commonmark.parser.IncludeSourceSpans;
import org.commonmark.parser.Parser;
import org.commonmark.renderer.text.TextContentRenderer;
import org.eclipse.tm4e.core.grammar.IGrammar;
import org.fxmisc.richtext.model.StyleSpan;
import org.fxmisc.richtext.model.StyleSpans;
import org.jspecify.annotations.Nullable;

/**
 * Renders Markdown to native JavaFX nodes for the in-editor preview. Parsing (CommonMark + GFM
 * extensions: tables, strikethrough, task lists, autolinks) is a pure off-thread step
 * ({@link #parseToDocument}); building the JavaFX node tree must run on the FX thread
 * ({@link #renderDocument}). Colors/sizes come from CSS ({@code .markdown-preview} + {@code .md-*}
 * classes), so the preview follows the active editor theme.
 */
public final class MarkdownRenderer {

    /** Readable column width (GitHub-style): the content is capped to this and centered in the pane. */
    private static final double MAX_CONTENT_WIDTH = PreviewPrefs.BASE_WIDTH;

    /** An image is shown at its own size up to the text width of the column (its 24px side padding off):
     *  the reader's column in the live preview, the built-in one on paper and in popups. */
    private static double maxImageWidth(RenderContext ctx) {
        return (ctx.live() != null ? PreviewPrefs.contentWidth() : MAX_CONTENT_WIDTH) - 48;
    }
    /** Point sizes passed to JLaTeXMath for inline {@code $…$} and display {@code $$…$$} math. */
    static final double INLINE_MATH_SIZE = 16;

    static final double DISPLAY_MATH_SIZE = 20;

    /** Parser/text extensions, shared so the AST and the plain-text rendering stay in sync. (The
     *  heading-anchor extension is renderer-only — it's added to the HTML renderer in {@code
     *  MarkdownHtmlExport}, not here.) */
    static final List<Extension> EXTENSIONS = List.of(
            TablesExtension.create(),
            StrikethroughExtension.create(),
            TaskListItemsExtension.create(),
            AutolinkExtension.create(),
            YamlFrontMatterExtension.create(),
            FootnotesExtension.create(),
            InsExtension.create());

    private static final Parser PARSER = Parser.builder().extensions(EXTENSIONS).build();

    /**
     * The parse this class <em>renders</em> (preview, print, the popups): the shared extensions, plus inline
     * footnotes ({@code ^[note]}), parser-level math ({@link MarkdownMath}) when {@code math}, and the source
     * lines of every block — which is what lets the preview reuse an unchanged block's nodes and line itself up
     * with the editor. The exporters (HTML, clipboard, DOCX, ODT, PDF) read the same parse, so a formula is
     * the same formula in all of them.
     */
    private static Parser renderParser(boolean math, boolean wiki) {
        int at = (math ? 1 : 0) + (wiki ? 2 : 0);
        synchronized (RENDER_PARSERS) {
            if (RENDER_PARSERS[at] == null) {
                RENDER_PARSERS[at] = newRenderParser(math, wiki);
            }
            return RENDER_PARSERS[at];
        }
    }

    /** The render parsers, by {@code (math ? 1 : 0) + (wikiLinks ? 2 : 0)}; each built on first use. */
    private static final Parser[] RENDER_PARSERS = new Parser[4];

    private static Parser newRenderParser(boolean math, boolean wiki) {
        return Parser.builder()
                .extensions(renderExtensions(math, wiki))
                .includeSourceSpans(IncludeSourceSpans.BLOCKS)
                .build();
    }

    /**
     * The extensions of {@link #parseForRender}: what a renderer of that parse (the HTML export's) must be
     * built with to know its nodes.
     */
    public static List<Extension> renderExtensions(boolean math) {
        return renderExtensions(math, wikiLinks());
    }

    /** {@link #renderExtensions(boolean)} with wiki links recognised or not, whatever the switch says. */
    public static List<Extension> renderExtensions(boolean math, boolean wiki) {
        List<Extension> ext = new ArrayList<>();
        for (Extension e : EXTENSIONS) {
            if (!(e instanceof FootnotesExtension) && !(e instanceof StrikethroughExtension)) {
                ext.add(e);
            }
        }
        ext.add(FootnotesExtension.builder().inlineFootnotes(true).build());
        // ==highlight==, ^sup^, and ~sub~ attached to a word. The marks take the single tilde over from the
        // strikethrough extension and still make every other ~pair~ a strikethrough (MarkdownMarks).
        ext.add(StrikethroughExtension.builder().requireTwoTildes(true).build());
        ext.add(MarkdownMarks.extension());
        if (math) {
            ext.add(MarkdownMath.extension());
        }
        ext.add(MarkdownAlerts.extension()); // > [!NOTE] … GitHub alerts
        ext.add(MarkdownEmoji.extension()); // :rocket:
        ext.add(MarkdownDefinitions.extension()); // Term / : definition
        if (wiki) {
            ext.add(MarkdownWikiLinks.extension()); // [[note]], ![[image.png]]
        }
        return ext;
    }

    /** Switches wiki links on or off for every later {@link #parseForRender} and {@link #renderExtensions}. */
    public static void setWikiLinks(boolean on) {
        PreviewPrefs.setWikiLinks(on);
    }

    /** Whether {@code [[note]]} is a wiki link ({@code Settings.markdownWikiLinks}; on by default). */
    public static boolean wikiLinks() {
        return PreviewPrefs.wikiLinks();
    }

    /** Renders the same AST to plain text (markup stripped) — "what you see" in the preview, for copy. */
    private static final TextContentRenderer TEXT_RENDERER =
            TextContentRenderer.builder().extensions(EXTENSIONS).build();

    private MarkdownRenderer() {}

    /** Parses Markdown to a CommonMark AST. Pure CPU — safe to call off the FX thread. */
    public static org.commonmark.node.Node parseToDocument(String markdown) {
        return PARSER.parse(markdown == null ? "" : markdown);
    }

    /** Parses Markdown for {@link #renderDocument}/{@link #renderForPrint}: math is recognised by the parser
     *  (when the feature is on) and blocks carry their source lines. Pure CPU — safe off the FX thread. */
    public static org.commonmark.node.Node parseForRender(String markdown) {
        return parseForRender(markdown, MathImages.isEnabled());
    }

    /**
     * Rasterizes the formulas of {@code ast} into {@link MathImages}' cache, for the app theme ({@code dark} null) or
     * the one given, so the FX thread that builds the nodes finds them there (PERF-01, Pauta 6.2.0). Off the FX thread
     * only: the threads that parse a document for the preview, a popup or the agent panel call it after the parse.
     */
    public static void warmMath(org.commonmark.node.@Nullable Node ast, @Nullable Boolean dark) {
        if (ast == null || !MathImages.isEnabled() || Platform.isFxApplicationThread()) {
            return; // on the FX thread the nodes rasterize off it themselves
        }
        forEachFormula(ast, (latex, display) -> {
            if (display) {
                MathImages.warm(latex, true, DISPLAY_MATH_SIZE, dark);
            }
            MathImages.warm(latex, false, INLINE_MATH_SIZE, dark); // a $$…$$ inside a paragraph shows inline
        });
    }

    /** Each closed formula of {@code ast}: its LaTeX and whether it is written as a display formula. */
    static void forEachFormula(org.commonmark.node.Node ast, BiConsumer<String, Boolean> each) {
        ArrayDeque<org.commonmark.node.Node> todo = new ArrayDeque<>();
        todo.push(ast);
        while (!todo.isEmpty()) {
            org.commonmark.node.Node n = todo.pop();
            if (n instanceof MarkdownMath.Block b && b.isClosed()) {
                each.accept(b.getLatex(), Boolean.TRUE);
            } else if (n instanceof MarkdownMath.Inline m) {
                each.accept(m.getLatex(), m.isDisplay());
            }
            for (org.commonmark.node.Node c = n.getLastChild(); c != null; c = c.getPrevious()) {
                todo.push(c);
            }
        }
    }

    /** The parse of a popup's Markdown (hover, signature and completion docs, a note), named for BlockingSites. */
    public static final String POPUP_PARSE_SITE = "MarkdownRenderer.popupParse";

    /**
     * Parses {@code markdown} for a popup off the FX thread (PERF-01, Pauta 6.2.0) and hands the AST, or null when
     * it could not be parsed, to {@code onFx} on the FX thread. The caller checks there that its popup still wants
     * it.
     */
    public static void parseLater(String markdown, Consumer<org.commonmark.node.@Nullable Node> onFx) {
        OffFx.then(
                POPUP_PARSE_SITE,
                () -> {
                    org.commonmark.node.Node ast = parseForRender(markdown);
                    warmMath(ast, null);
                    return ast;
                },
                a -> onFx.accept(a.ok() ? a.value() : null));
    }

    /**
     * A node that shows {@code markdown} as plain wrapped text at once and its rendering once the parse made off the
     * FX thread lands ({@link #parseLater}); {@code render} builds the rendering from the AST on the FX thread. A
     * rendering that fails leaves the plain text.
     */
    public static Node renderedLater(String markdown, Function<org.commonmark.node.Node, Node> render) {
        Label plain = new Label(markdown);
        plain.setWrapText(true);
        StackPane holder = new StackPane(plain);
        holder.setAlignment(Pos.TOP_LEFT);
        parseLater(markdown, ast -> {
            if (ast == null) {
                return;
            }
            try {
                holder.getChildren().setAll(render.apply(ast));
            } catch (RuntimeException unrendered) {
                // the plain text stays
            }
        });
        return holder;
    }

    /** {@link #parseForRender(String)} with math recognised or not, whatever the feature switch says. */
    public static org.commonmark.node.Node parseForRender(String markdown, boolean math) {
        return renderParser(math, wikiLinks()).parse(markdown == null ? "" : markdown);
    }

    /** The Markdown rendered to plain text (the visible text with markup removed) — for "Copy" from the
     *  preview. Pure CPU; safe to call off the FX thread. */
    public static String plainText(String markdown) {
        return TEXT_RENDERER.render(parseToDocument(markdown));
    }

    /** Builds a JavaFX node tree from a parsed AST. MUST run on the FX thread (creates Text/ImageView). */
    public static Node renderDocument(org.commonmark.node.Node ast, @Nullable Path baseDir) {
        return renderDocument(ast, baseDir, null);
    }

    /**
     * Overload that also wires links to a click handler — invoked with the link's raw destination
     * (as written in the Markdown; never resolved/normalized) when a rendered link is clicked. Used by the
     * live, interactive preview so a link opens in the system browser; pass {@code null} for
     * non-interactive renders (print/PDF don't build this JavaFX tree at all). A popup over the editor uses
     * {@link #renderPopup} instead, whose links are never keyboard-focused.
     */
    public static Node renderDocument(
            org.commonmark.node.Node ast,
            @Nullable Path baseDir,
            java.util.function.@Nullable Consumer<String> onLinkClick) {
        return renderDocument(ast, baseDir, onLinkClick, ImagePolicy.DOCUMENT);
    }

    /**
     * Which images a render may load. An image loads the moment it is rendered, with no click — so on a
     * surface whose Markdown the user did not write, {@code ![](https://host/?d=<secret>)} is an outbound
     * request somebody else chose. A prompt-injected agent can exfiltrate through it past its own network
     * permissions; a language server's hover text or a pull-request body can do the same.
     */
    public enum ImagePolicy {
        /** The user's own document (preview, print): files beside it, {@code data:} URIs, and public
         *  {@code http(s)} hosts through {@link PreviewImageLoader}'s internal-address guard. */
        DOCUMENT,
        /** Text from elsewhere — agent replies, LSP hover / completion docs, PR bodies: only self-contained
         *  {@code data:} URIs load; anything else renders as a placeholder naming the alt text and URL. */
        DATA_ONLY;

        /** Whether an image at {@code url} (already resolved to an absolute URL) may load. Pure; unit-tested. */
        boolean allows(@Nullable String url) {
            if (url == null || url.isBlank()) {
                return false;
            }
            if (this == DOCUMENT) {
                // (the one switch the user has: no http(s) image is fetched while it is off)
                return PreviewImageLoader.remoteImages() || !PreviewImageLoader.isRemote(url);
            }
            return url.stripLeading().regionMatches(true, 0, "data:", 0, 5);
        }
    }

    /** As {@link #renderDocument(org.commonmark.node.Node, Path, java.util.function.Consumer)}, with an
     *  explicit {@link ImagePolicy} — every surface that renders Markdown it did not get from the user's own
     *  file passes {@link ImagePolicy#DATA_ONLY}. */
    public static Node renderDocument(
            org.commonmark.node.Node ast,
            @Nullable Path baseDir,
            java.util.function.@Nullable Consumer<String> onLinkClick,
            ImagePolicy images) {
        return renderDocument(
                ast,
                new RenderContext(
                        baseDir,
                        onLinkClick,
                        images == null ? ImagePolicy.DATA_ONLY : images,
                        false,
                        null,
                        null,
                        null,
                        null,
                        false,
                        null,
                        false,
                        false));
    }

    /**
     * As {@link #renderDocument(org.commonmark.node.Node, Path, java.util.function.Consumer, ImagePolicy)} for text
     * that is still arriving (an agent reply): {@code diagramKeys} names each Mermaid fence by its source line
     * (see {@link RenderContext#diagramKey}), and with {@code streaming} a fence not closed yet is shown as plain
     * code — no diagram render and no highlighting job for a fence that grows at every render (perf review P1,
     * P5). It is drawn in full once it closes.
     */
    public static Node renderDocument(
            org.commonmark.node.Node ast,
            @Nullable Path baseDir,
            java.util.function.@Nullable Consumer<String> onLinkClick,
            ImagePolicy images,
            java.util.function.@Nullable IntFunction<String> diagramKeys,
            boolean streaming) {
        return renderDocument(ast, baseDir, onLinkClick, images, diagramKeys, streaming, false);
    }

    /**
     * As {@link #renderDocument(org.commonmark.node.Node, Path, java.util.function.Consumer, ImagePolicy,
     * java.util.function.IntFunction, boolean)} for a caller that takes the top-level blocks out of the result and
     * keeps the ones it already shows ({@link #replaceBlocks}): with {@code keepShown}, a top-level code block still
     * arriving whose node a render before handed out and that is still in a parent comes back as a stand-in, not
     * taken from where it is shown. The caller passes each block through {@link #shown}.
     */
    public static Node renderDocument(
            org.commonmark.node.Node ast,
            @Nullable Path baseDir,
            java.util.function.@Nullable Consumer<String> onLinkClick,
            ImagePolicy images,
            java.util.function.@Nullable IntFunction<String> diagramKeys,
            boolean streaming,
            boolean keepShown) {
        return renderDocument(
                ast,
                new RenderContext(
                        baseDir,
                        onLinkClick,
                        images == null ? ImagePolicy.DATA_ONLY : images,
                        false,
                        null,
                        null,
                        null,
                        null,
                        false,
                        diagramKeys,
                        streaming,
                        keepShown));
    }

    /**
     * The render for a popup over the editor — a hover, a completion's documentation, signature help: a click on a
     * link follows it, but nothing in it is a Tab stop. A JavaFX popup takes the owner window's key events first,
     * and its first focus-traversable node becomes its focus owner, so a link there took the Enter or Tab meant for
     * the completion list (it opened MDN instead of accepting {@code <button>}), and the popup opened scrolled to
     * that link at its bottom. Images as {@code images} allows; text from a language server
     * passes {@link ImagePolicy#DATA_ONLY}.
     */
    public static Node renderPopup(
            org.commonmark.node.Node ast,
            @Nullable Path baseDir,
            java.util.function.@Nullable Consumer<String> onLinkClick,
            ImagePolicy images) {
        return renderDocument(
                ast,
                new RenderContext(
                        baseDir, onLinkClick, images, false, null, null, null, null, true, null, false, false));
    }

    /** {@link #renderPopup(org.commonmark.node.Node, Path, java.util.function.Consumer, ImagePolicy)} for text
     *  from a language server: no base folder, {@code data:} images only. */
    public static Node renderPopup(
            org.commonmark.node.Node ast, java.util.function.@Nullable Consumer<String> onLinkClick) {
        return renderPopup(ast, null, onLinkClick, ImagePolicy.DATA_ONLY);
    }

    /**
     * Builds the node tree for <b>print</b>: the same blocks as the preview, but final the moment this returns.
     *
     * <p>The preview fills images, Mermaid diagrams and syntax colours in later, from background loads. A
     * printed page is measured, packed and sent in one pulse, so "later" is after the paper: fences printed
     * uncoloured, and an image that measured 0px while loading grew afterwards and pushed the rest of its
     * page off the sheet. Here they come from {@code assets}, resolved beforehand off the FX thread
     * ({@link MarkdownPrintAssets#resolve}); an image that did not load prints as its alt text.
     *
     * <p>Print is also always light, so math is rasterised dark-on-white whatever the app theme is, and a
     * code block is one node per line so the paginator can cut it between lines (see {@link #printCodeBlock}).
     *
     * <p>With {@code assets} null the document was not resolved: images and diagrams then load in the
     * background as the preview's do and code prints uncoloured. Only for callers that cannot block first.
     */
    public static Node renderForPrint(
            org.commonmark.node.Node ast, @Nullable Path baseDir, @Nullable MarkdownPrintAssets assets) {
        return renderDocument(
                ast,
                new RenderContext(
                        baseDir,
                        null,
                        ImagePolicy.DOCUMENT,
                        true,
                        assets,
                        null,
                        null,
                        null,
                        false,
                        null,
                        false,
                        false));
    }

    private static Node renderDocument(org.commonmark.node.Node ast, RenderContext ctx) {
        VBox content = newColumn();
        if (ast != null) {
            RenderContext numbered = new RenderContext(
                    ctx.baseDir(),
                    ctx.onLinkClick(),
                    ctx.images(),
                    ctx.print(),
                    ctx.assets(),
                    ctx.dark(),
                    footnoteNumbers(ast),
                    ctx.live(),
                    ctx.popup(),
                    ctx.diagramKeys(),
                    ctx.streaming(),
                    ctx.keepShown());
            appendBlocks(ast.getFirstChild(), null, content, numbered, ctx.keepShown());
        }
        return wrapColumn(content);
    }

    /**
     * The node {@code block} stands for: a block a caller of {@link #renderDocument(org.commonmark.node.Node, Path,
     * java.util.function.Consumer, ImagePolicy, java.util.function.IntFunction, boolean, boolean)} with {@code
     * keepShown} already shows, else {@code block} itself.
     */
    public static Node shown(Node block) {
        return block.hasProperties() && block.getProperties().get(STANDS_FOR) instanceof Node real ? real : block;
    }

    /**
     * Replaces {@code blocks} from {@code from} on with {@code fresh} (top-level blocks, {@link #shown} applied),
     * leaving a node that is in both where it is. Moved, even out of its parent and straight back, a node loses its
     * scene and its whole subtree has its CSS applied again: for a code block still arriving, every run at every
     * render (docs/ade-transcript.md).
     */
    public static void replaceBlocks(List<Node> blocks, int from, List<Node> fresh) {
        java.util.Set<Node> again = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
        again.addAll(fresh);
        int same = 0;
        while (from + same < blocks.size() && same < fresh.size() && blocks.get(from + same) == fresh.get(same)) {
            same++;
        }
        blocks.subList(from + same, blocks.size()).removeIf(old -> !again.contains(old));
        int at = from + same;
        for (Node block : fresh.subList(same, fresh.size())) {
            if (at < blocks.size() && blocks.get(at) == block) {
                at++;
                continue;
            }
            int was = blocks.indexOf(block);
            if (was >= 0) { // out of order: it moves after all
                blocks.remove(was);
                if (was < at) {
                    at--;
                }
            }
            blocks.add(at++, block);
        }
    }

    /** The empty reading column blocks are added to. */
    static VBox newColumn() {
        return styleColumn(new VBox());
    }

    /** Gives {@code content} the column's style class and width cap. */
    static <T extends VBox> T styleColumn(T content) {
        content.getStyleClass().add("markdown-preview");
        // Cap the readable column width so long lines don't stretch across a wide window (GitHub-style).
        content.setMaxWidth(MAX_CONTENT_WIDTH);
        return content;
    }

    /** Centers the capped-width column within the (fit-to-width) preview pane. A StackPane clamps the content
     *  to the available width when the viewport is narrower than the cap, so it never overflows. */
    static StackPane wrapColumn(VBox content) {
        StackPane wrap = new StackPane(content);
        wrap.getStyleClass().add("markdown-preview-wrap");
        StackPane.setAlignment(content, Pos.TOP_CENTER);
        return wrap;
    }

    /** The context of the live document preview. {@code dark} is the preview's own theme when it has one
     *  (the light/dark toggle), or null to follow the app theme. */
    static RenderContext previewContext(
            @Nullable Path baseDir,
            Consumer<String> onLinkClick,
            @Nullable Boolean dark,
            Map<String, Integer> footnotes,
            Live live) {
        return previewContext(baseDir, onLinkClick, dark, footnotes, live, null);
    }

    /** As {@link #previewContext(Path, java.util.function.Consumer, Boolean, Map, Live)}, its Mermaid fences named
     *  by {@code diagramKeys} (see {@link RenderContext#diagramKey}). */
    static RenderContext previewContext(
            @Nullable Path baseDir,
            Consumer<String> onLinkClick,
            @Nullable Boolean dark,
            Map<String, Integer> footnotes,
            Live live,
            java.util.function.@Nullable IntFunction<String> diagramKeys) {
        return new RenderContext(
                baseDir,
                onLinkClick,
                ImagePolicy.DOCUMENT,
                false,
                null,
                dark,
                footnotes,
                live,
                false,
                diagramKeys,
                false,
                false);
    }

    /**
     * What only the live document preview offers, and a popup or a printed page does not: a task box that can
     * be ticked ({@code onTask} is told which box, and says whether the source took the change), a picture
     * that opens enlarged ({@code onEnlarge}), and the reader's choice to leave front matter out.
     */
    record Live(
            Predicate<CheckBox> onTask,
            Consumer<Node> onEnlarge,
            boolean hideFrontMatter,
            boolean remoteGranted,
            boolean diagrams) {

        /** Whether the reader allowed this document's remote images where the policy is to ask first. */
        boolean loadsRemote(String url) {
            return remoteGranted
                    && PreviewImageLoader.remotePolicy() == PreviewImageLoader.RemotePolicy.ASK
                    && PreviewImageLoader.isRemote(url);
        }
    }

    /** Node property of a task box: the source line of its list item when it was built ({@link Live}). */
    static final String TASK_LINE = "editora.md.taskLine";

    /** The first source line of {@code block}, or -1 when the parse recorded none. */
    static int lineOf(org.commonmark.node.Node block) {
        List<SourceSpan> spans = block.getSourceSpans();
        return spans.isEmpty() ? -1 : spans.get(0).getLineIndex();
    }

    private static final Pattern TASK_BOX = Pattern.compile("^\\s*(?:>\\s*)*(?:[-*+]|\\d{1,9}[.)])\\s+\\[([ xX])\\]");

    /** The offset in {@code line} of the character inside a task item's {@code [ ]} / {@code [x]}, or -1 when
     *  the line is not a task item. Pure. */
    static int taskBoxOffset(String line) {
        if (line == null) {
            return -1;
        }
        Matcher m = TASK_BOX.matcher(line);
        return m.find() ? m.start(1) : -1;
    }

    /**
     * The number of each footnote, by label: 1, 2, 3… in the order the document first refers to them — what a
     * reader expects to see instead of the author's labels ({@code [^long-note]} is "2"). A definition nobody
     * refers to has no number. Pure.
     */
    static Map<String, Integer> footnoteNumbers(org.commonmark.node.Node ast) {
        Map<String, Integer> numbers = new LinkedHashMap<>();
        ast.accept(new AbstractVisitor() {
            @Override
            public void visit(CustomNode node) {
                if (node instanceof FootnoteReference ref && ref.getLabel() != null) {
                    numbers.putIfAbsent(footnoteKey(ref.getLabel()), numbers.size() + 1);
                }
                visitChildren(node);
            }
        });
        return numbers;
    }

    /** A footnote label as compared (labels match case-insensitively, like link references). */
    static String footnoteKey(String label) {
        return label == null ? "" : label.strip().toLowerCase(Locale.ROOT);
    }

    /** The in-document anchor of footnote {@code label}'s definition, and of the place that refers to it. */
    static String footnoteAnchor(String label) {
        return "fn-" + footnoteKey(label);
    }

    static String footnoteBackAnchor(String label) {
        return "fnref-" + footnoteKey(label);
    }

    /** Threaded through every block/inline renderer alongside {@code baseDir} (for image resolution) so a
     *  link's click handler reaches the {@code Link} node without a parameter per call — the pure-{@code
     *  baseDir} idiom this file already used, extended to carry one more per-render input. */
    record RenderContext(
            @Nullable Path baseDir,
            java.util.function.@Nullable Consumer<String> onLinkClick,
            ImagePolicy images,
            boolean print,
            @Nullable MarkdownPrintAssets assets,
            @Nullable Boolean dark,
            @Nullable Map<String, Integer> footnotes,
            @Nullable Live live,
            boolean popup,
            java.util.function.@Nullable IntFunction<String> diagramKeys,
            boolean streaming,
            boolean keepShown) {

        /**
         * The diagram surface key of the Mermaid fence that starts on source line {@code line} of the parsed text,
         * or null when this render has none: a newer render of the same fence supersedes a queued one (perf review
         * P1), so typing in a fence or streaming one does not queue an {@code mmdc} run per version.
         */
        @Nullable
        String diagramKey(int line) {
            return diagramKeys == null || line < 0 ? null : diagramKeys.apply(line);
        }

        /** What a reference to (or the definition of) footnote {@code label} shows: its number, else the label. */
        String footnoteMark(String label) {
            Integer n = footnotes == null ? null : footnotes.get(footnoteKey(label));
            return n == null ? (label == null ? "" : label) : String.valueOf(n);
        }

        /**
         * Whether math and diagrams are drawn light-on-dark: never on paper; as the surface's own theme says
         * when it has one; otherwise as the app theme does (null). They are bitmaps, so the preview's CSS
         * theme cannot recolour them — drawn for the app theme on a preview toggled the other way, a formula
         * was dark on dark.
         */
        @Nullable
        Boolean glyphsDark() {
            return print ? Boolean.FALSE : dark;
        }

        Node blockMath(String latex) {
            if (textOnly) {
                return new Region();
            }
            Boolean d = glyphsDark();
            MathImages.Rendered printed = // print: rasterized with its other assets, off the FX thread
                    assets == null || d == null ? null : assets.math(MathImages.key(latex, true, DISPLAY_MATH_SIZE, d));
            if (printed != null) {
                return MathImages.nodeOf(printed, latex, true);
            }
            return d == null
                    ? MathImages.blockNode(latex, DISPLAY_MATH_SIZE)
                    : MathImages.blockNode(latex, DISPLAY_MATH_SIZE, d);
        }

        Node inlineMath(String latex) {
            if (textOnly) {
                return new Region();
            }
            Boolean d = glyphsDark();
            MathImages.Rendered printed =
                    assets == null || d == null ? null : assets.math(MathImages.key(latex, false, INLINE_MATH_SIZE, d));
            if (printed != null) {
                return MathImages.nodeOf(printed, latex, false);
            }
            return d == null
                    ? MathImages.inlineNode(latex, INLINE_MATH_SIZE)
                    : MathImages.inlineNode(latex, INLINE_MATH_SIZE, d);
        }
    }

    // --- block level ---------------------------------------------------------------------------

    private static void appendBlocks(org.commonmark.node.Node parent, Pane container, RenderContext ctx) {
        appendBlocks(parent.getFirstChild(), null, container, ctx);
    }

    /** Renders the siblings from {@code first} up to (not including) {@code end} into {@code container}. */
    private static void appendBlocks(
            org.commonmark.node.Node first, org.commonmark.node.@Nullable Node end, Pane container, RenderContext ctx) {
        appendBlocks(first, end, container, ctx, false);
    }

    /**
     * As {@link #appendBlocks(org.commonmark.node.Node, org.commonmark.node.Node, Pane, RenderContext)}; with {@code
     * keepShown} (the document's own column, for a caller that keeps its blocks in place) a block still arriving that
     * is shown already goes in as a stand-in ({@link #shown}), so it is not taken from where it is shown.
     */
    private static void appendBlocks(
            org.commonmark.node.Node first,
            org.commonmark.node.@Nullable Node end,
            Pane container,
            RenderContext ctx,
            boolean keepShown) {
        for (org.commonmark.node.Node n = first; n != null && n != end; ) {
            org.commonmark.node.Node last = groupEnd(n, ctx.print());
            Node fx = renderGroup(n, last, ctx);
            if (fx != null) {
                container.getChildren().add(keepShown && isShownStreamBlock(fx) ? standIn(fx) : fx);
            }
            n = last.getNext();
        }
    }

    /** Whether {@code fx} is the node of a code block still arriving that a render before handed out, still shown. */
    private static boolean isShownStreamBlock(Node fx) {
        return fx.getParent() != null
                && fx.hasProperties()
                && fx.getProperties().containsKey(STREAM_BLOCK);
    }

    /** An empty node that {@link #shown} turns back into {@code real}. */
    private static Node standIn(Node real) {
        Region standIn = new Region();
        standIn.getProperties().put(STANDS_FOR, real);
        return standIn;
    }

    /** Node property of a stand-in: the node it stands for. */
    private static final String STANDS_FOR = "editora.md.standsFor";

    /** Node property of the outermost node of a code block still arriving ({@link #streamingCodeBlock}). */
    private static final String STREAM_BLOCK = "editora.md.streamBlock";

    /**
     * The last sibling of the unit that starts at {@code n}: {@code n} itself, except for an HTML block that
     * opens a {@code <details>} it does not close — then the block that closes it, so the Markdown blocks in
     * between become the body of one collapsible element. Print keeps every block on its own.
     */
    static org.commonmark.node.Node groupEnd(org.commonmark.node.Node n, boolean print) {
        if (print || !(n instanceof HtmlBlock open)) {
            return n;
        }
        int depth = MarkdownHtml.detailsDepth(open.getLiteral());
        if (depth <= 0) {
            return n;
        }
        for (org.commonmark.node.Node s = n.getNext(); s != null; s = s.getNext()) {
            if (s instanceof HtmlBlock hb) {
                depth += MarkdownHtml.detailsDepth(hb.getLiteral());
                if (depth <= 0) {
                    return s;
                }
            }
        }
        return n; // never closed: nothing to fold
    }

    /** While true (FX thread only), no picture, formula or diagram is made: {@link #renderTextOnly}. */
    private static boolean textOnly;

    /**
     * As {@link #renderGroup}, for the text alone: pictures, formulas and diagrams are empty regions, so
     * nothing is loaded, rasterized or handed to a tool. Find in the preview reads a block that is not on
     * screen this way (PERF-08, Pauta 6.2.0). FX thread.
     */
    static @Nullable Node renderTextOnly(
            org.commonmark.node.Node first, org.commonmark.node.Node last, RenderContext ctx) {
        boolean was = textOnly;
        textOnly = true;
        try {
            return renderGroup(first, last, ctx);
        } finally {
            textOnly = was;
        }
    }

    /** Renders the unit {@code first}…{@code last} (see {@link #groupEnd}); null when it shows nothing. */
    static @Nullable Node renderGroup(
            org.commonmark.node.Node first, org.commonmark.node.Node last, RenderContext ctx) {
        return first == last ? renderBlock(first, ctx) : detailsBlock((HtmlBlock) first, last, ctx);
    }

    private static @Nullable Node renderBlock(org.commonmark.node.Node node, RenderContext ctx) {
        if (node instanceof Heading h) {
            TextFlow tf = inlineFlow(h, ctx);
            tf.getStyleClass().add("md-h" + Math.min(6, Math.max(1, h.getLevel())));
            tf.setAccessibleRole(AccessibleRole.TEXT);
            tf.setAccessibleText(textOf(tf));
            return tf;
        }
        if (node instanceof MarkdownMath.Block math) {
            if (math.isClosed()) {
                return displayMath(math.getLatex(), ctx);
            }
            // Never closed: it is not a formula yet — show what was typed.
            TextFlow tf = new TextFlow(styledText(MarkdownMath.source(math), List.of()));
            tf.getStyleClass().add("md-paragraph");
            return tf;
        }
        if (node instanceof Paragraph p) {
            // A paragraph that is just $$…$$ renders as a centered block formula.
            if (p.getFirstChild() instanceof MarkdownMath.Inline m && m.getNext() == null && m.isDisplay()) {
                return displayMath(m.getLatex(), ctx);
            }
            // A paragraph that is just an image renders as a block image (not squeezed into a TextFlow).
            if (p.getFirstChild() instanceof Image img && img.getNext() == null) {
                // Fits a pane narrower than the image instead of widening the whole column.
                return new ShrinkToFit(imageNode(img, ctx));
            }
            TextFlow tf = inlineFlow(p, ctx);
            tf.getStyleClass().add("md-paragraph");
            return tf;
        }
        if (node instanceof BlockQuote) {
            VBox box = new VBox();
            box.getStyleClass().add("md-quote");
            appendBlocks(node, box, ctx);
            return box;
        }
        if (node instanceof MarkdownAlerts.Alert alert) {
            return alertBlock(alert, ctx);
        }
        if (node instanceof MarkdownDefinitions.DefinitionList) {
            VBox box = new VBox();
            box.getStyleClass().add("md-deflist");
            for (org.commonmark.node.Node n = node.getFirstChild(); n != null; n = n.getNext()) {
                TextFlow tf = inlineFlow(n, ctx);
                tf.getStyleClass().add(n instanceof MarkdownDefinitions.Term ? "md-def-term" : "md-def-desc");
                box.getChildren().add(tf);
            }
            return box;
        }
        if (node instanceof BulletList bl) {
            return renderList(bl, ctx, false, 1);
        }
        if (node instanceof OrderedList ol) {
            Integer start = ol.getMarkerStartNumber();
            return renderList(ol, ctx, true, start == null ? 1 : start);
        }
        if (node instanceof FencedCodeBlock f) {
            if (ctx.streaming() && f.getClosingFenceLength() == null && !ctx.print()) {
                // Still arriving: no diagram, and coloured only from where its last pass ended (an agent reply's
                // block, small enough: streamingCodeBlock), not tokenized whole at every render of the stream.
                String key = ctx.diagramKey(lineOf(f));
                return key == null
                        ? codeCorner(codeBlock(f.getLiteral()), f.getInfo(), ctx)
                        : streamingCodeBlock(f.getLiteral(), f.getInfo(), "stream:" + key, ctx);
            }
            // An encrypted file's diagrams stay code: rendering one hands its source to mmdc in a file.
            if (isMermaidInfo(f.getInfo())
                    && MermaidImages.isEnabled()
                    && (ctx.live() == null || ctx.live().diagrams())) {
                if (textOnly) {
                    return new Region();
                }
                if (ctx.assets() != null) { // print: already rendered (light), so its size is final now
                    return new ShrinkToFit(MermaidImages.printNode(
                            ctx.assets().diagram(stripTrailingNewline(f.getLiteral())),
                            lw -> Math.min(lw, MAX_CONTENT_WIDTH)));
                }
                // Show at natural size, but never wider than the reading column — and scaled down further
                // when the pane itself is narrower (Split view), so the diagram never widens the column.
                double cap = ctx.live() != null ? PreviewPrefs.contentWidth() : MAX_CONTENT_WIDTH;
                return enlargeable(
                        new ShrinkToFit(MermaidImages.node(
                                stripTrailingNewline(f.getLiteral()),
                                lw -> Math.min(lw, cap),
                                ctx.diagramKey(lineOf(f)),
                                ctx.dark())),
                        ctx);
            }
            if (ctx.print()) {
                String code = stripTrailingNewline(f.getLiteral());
                return printCodeBlock(
                        code, ctx.assets() == null ? null : ctx.assets().runs(f.getInfo(), code));
            }
            return codeCorner(
                    highlightedCodeBlock(f.getLiteral(), f.getInfo(), ctx.diagramKeys() != null), f.getInfo(), ctx);
        }
        if (node instanceof IndentedCodeBlock i) {
            // Indented blocks carry no language: plain, with only the copy button in the corner.
            return ctx.print() ? codeBlock(i.getLiteral(), ctx) : codeCorner(codeBlock(i.getLiteral()), null, ctx);
        }
        if (node instanceof ThematicBreak) {
            Separator s = new Separator();
            s.getStyleClass().add("md-hr");
            return s;
        }
        if (node instanceof HtmlBlock hb) {
            if (ctx.print()) {
                // Print keeps its one-node-per-block shapes: comments invisible, other raw HTML as its source.
                return isHtmlComment(hb.getLiteral()) ? null : codeBlock(hb.getLiteral(), ctx);
            }
            return htmlBlock(MarkdownHtml.tokens(hb.getLiteral()), ctx); // the safe subset; the rest is dropped
        }
        if (node instanceof TableBlock tb) {
            return renderTable(tb, ctx);
        }
        if (node instanceof YamlFrontMatterBlock fm) {
            // The reader's choice to leave it out holds for the preview and for its print; a popup shows it.
            boolean hidden =
                    ctx.live() != null ? ctx.live().hideFrontMatter() : ctx.print() && PreviewPrefs.hideFrontMatter();
            return hidden ? null : frontMatterBlock(fm);
        }
        if (node instanceof FootnoteDefinition def) {
            return footnoteDefinition(def, ctx);
        }
        // Unknown block container: render its children.
        VBox box = new VBox();
        appendBlocks(node, box, ctx);
        return box.getChildren().isEmpty() ? null : box;
    }

    /** Whether a raw-HTML literal is nothing but HTML comments ({@code <!-- … -->}) — rendered invisibly.
     *  A comment followed by content on its line ({@code <!-- note --> text}) is not: the text shows. Pure. */
    public static boolean isHtmlComment(String literal) {
        return literal != null
                && literal.strip().startsWith("<!--")
                && MarkdownHtml.strip(literal).isBlank();
    }

    /** The 24dp glyph of each alert kind: info, light bulb, announcement, warning triangle, stop octagon. */
    private static final Map<MarkdownAlerts.Kind, String> ALERT_ICONS = Map.of(
            MarkdownAlerts.Kind.NOTE,
            "M11 7h2v2h-2zm0 4h2v6h-2zm1-9C6.48 2 2 6.48 2 12s4.48 10 10 10 10-4.48 10-10S17.52 2 12 2zm0 18c-4.41"
                    + " 0-8-3.59-8-8s3.59-8 8-8 8 3.59 8 8-3.59 8-8 8z",
            MarkdownAlerts.Kind.TIP,
            "M9 21c0 .55.45 1 1 1h4c.55 0 1-.45 1-1v-1H9v1zm3-19C8.14 2 5 5.14 5 9c0 2.38 1.19 4.47 3 5.74V17c0"
                    + " .55.45 1 1 1h6c.55 0 1-.45 1-1v-2.26c1.81-1.27 3-3.36 3-5.74 0-3.86-3.14-7-7-7z",
            MarkdownAlerts.Kind.IMPORTANT,
            "M20 2H4c-1.1 0-2 .9-2 2v18l4-4h14c1.1 0 2-.9 2-2V4c0-1.1-.9-2-2-2zm-7 12h-2v-2h2v2zm0-4h-2V6h2v4z",
            MarkdownAlerts.Kind.WARNING,
            "M1 21h22L12 2 1 21zm12-3h-2v-2h2v2zm0-4h-2v-4h2v4z",
            MarkdownAlerts.Kind.CAUTION,
            "M15.73 3H8.27L3 8.27v7.46L8.27 21h7.46L21 15.73V8.27L15.73 3zM12 17.3c-.72 0-1.3-.58-1.3-1.3"
                    + " 0-.72.58-1.3 1.3-1.3.72 0 1.3.58 1.3 1.3 0 .72-.58 1.3-1.3 1.3zm1-4.3h-2V7h2v6z");

    /**
     * A GitHub alert: a block with a coloured rule down its side, an icon and its title ("Note", "Warning", …
     * in the UI language) in the kind's colour, then the content. The colour is one looked-up colour per kind
     * ({@code .md-alert-note} … in app.css), defined for the app theme and for both preview themes.
     */
    private static Node alertBlock(MarkdownAlerts.Alert alert, RenderContext ctx) {
        MarkdownAlerts.Kind kind = alert.getKind();
        SVGPath glyph = new SVGPath();
        glyph.setContent(ALERT_ICONS.get(kind));
        glyph.getStyleClass().add("md-alert-icon");
        glyph.setScaleX(0.7);
        glyph.setScaleY(0.7);
        Label title = new Label(Messages.tr("markdown.alert." + kind.slug()), new Group(glyph));
        title.getStyleClass().add("md-alert-title");
        VBox box = new VBox(title);
        box.getStyleClass().addAll("md-alert", "md-alert-" + kind.slug());
        box.setAccessibleRole(AccessibleRole.TEXT);
        box.setAccessibleText(title.getText());
        appendBlocks(alert, box, ctx);
        return box;
    }

    /**
     * Adds highlighted ({@code ==text==}) content. A {@code Text} has no background, and one label for the
     * whole run could not wrap, so each run of text is cut at its spaces into labels that share the marker
     * background: side by side they read as one stroke of a highlighter, and the line can still break.
     */
    private static void appendHighlight(
            org.commonmark.node.Node mark, TextFlow flow, List<String> styles, RenderContext ctx) {
        int from = flow.getChildren().size();
        appendInline(mark, flow, with(styles, "md-mark"), ctx);
        for (int i = from; i < flow.getChildren().size(); i++) {
            if (!(flow.getChildren().get(i) instanceof Text text)
                    || text.getText().equals("\n")) {
                continue;
            }
            List<Node> words = new ArrayList<>();
            for (String piece : text.getText().split("(?<= )(?=[^ ])")) { // after a run of spaces: "two " "words"
                Label word = new Label(piece);
                word.getStyleClass().addAll(text.getStyleClass());
                word.getStyleClass().add("md-mark-word");
                words.add(word);
            }
            flow.getChildren().remove(i);
            flow.getChildren().addAll(i, words);
            i += words.size() - 1;
        }
    }

    /** A display formula on a line of its own, centered; a long one shrinks rather than widening the column. */
    private static Node displayMath(String latex, RenderContext ctx) {
        StackPane wrap = new StackPane(ctx.blockMath(latex));
        wrap.getStyleClass().add("md-math-block-wrap");
        return new ShrinkToFit(wrap);
    }

    /**
     * A block of raw HTML, as far as the safe subset goes ({@link MarkdownHtml}): text in paragraphs and
     * headings, {@code align="center"}, the inline formatting tags, {@code <br>}, {@code <hr>}, {@code <img>},
     * {@code <a href>} and {@code <pre>}. Unknown tags are dropped and their text kept; null when nothing is
     * left to show (a comment, an empty wrapper).
     */
    private static @Nullable Node htmlBlock(List<MarkdownHtml.Token> tokens, RenderContext ctx) {
        HtmlBlocks b = new HtmlBlocks(ctx);
        tokens.forEach(b::add);
        return b.finish();
    }

    /** Builds the nodes of one HTML block token by token: a new text flow per block-level tag. */
    private static final class HtmlBlocks {
        private final RenderContext ctx;
        private final VBox out = new VBox();
        private final InlineHtml inline = new InlineHtml();
        /** Open block-level tags, innermost last: name, and whether it centres its content. */
        private final List<MarkdownHtml.Tag> frames = new ArrayList<>();

        private @Nullable TextFlow flow;
        private @Nullable StringBuilder pre;

        HtmlBlocks(RenderContext ctx) {
            this.ctx = ctx;
            out.getStyleClass().add("md-html");
        }

        void add(MarkdownHtml.Token token) {
            if (token instanceof MarkdownHtml.Chars chars) {
                text(chars.text());
            } else if (token instanceof MarkdownHtml.Tag tag) {
                tag(tag);
            }
        }

        private void text(String raw) {
            if (pre != null) {
                pre.append(raw);
                return;
            }
            String text = MarkdownHtml.collapse(raw);
            if (flow == null || flow.getChildren().isEmpty()) {
                text = text.stripLeading();
            }
            if (!text.isEmpty()) {
                emitText(text, flow(), inline.styles(List.of()), ctx);
            }
        }

        private void tag(MarkdownHtml.Tag tag) {
            String name = tag.name();
            if (pre != null) {
                if (name.equals("pre") && tag.close()) {
                    String code = pre.toString();
                    pre = null;
                    out.getChildren().add(codeBlock(code.startsWith("\n") ? code.substring(1) : code));
                }
                return; // tags inside <pre> are dropped, their text kept
            }
            if (name.equals("pre") && !tag.close()) {
                endFlow();
                pre = new StringBuilder();
            } else if (name.equals("hr")) {
                endFlow();
                Separator rule = new Separator();
                rule.getStyleClass().add("md-hr");
                out.getChildren().add(rule);
            } else if (MarkdownHtml.isBlockTag(name)) {
                endFlow();
                if (!tag.close()) {
                    frames.add(tag);
                } else {
                    for (int i = frames.size() - 1; i >= 0; i--) {
                        if (frames.get(i).name().equals(name)) {
                            frames.subList(i, frames.size()).clear();
                            break;
                        }
                    }
                }
            } else {
                if (name.equals("br") || name.equals("img") || (name.equals("a") && !tag.close())) {
                    flow(); // these add to (or start) the current line
                }
                inline.tag(tag, flow == null ? new TextFlow() : flow, ctx);
            }
        }

        private TextFlow flow() {
            if (flow == null) {
                flow = new TextFlow();
                int heading = 0;
                boolean center = false;
                for (MarkdownHtml.Tag frame : frames) {
                    heading = Math.max(heading, MarkdownHtml.headingLevel(frame.name()));
                    center |= MarkdownHtml.centered(frame);
                }
                flow.getStyleClass().add(heading > 0 ? "md-h" + heading : "md-paragraph");
                if (center) {
                    flow.setTextAlignment(TextAlignment.CENTER);
                }
            }
            return flow;
        }

        private void endFlow() {
            if (flow != null) {
                inline.close(flow, ctx);
                if (!flow.getChildren().isEmpty()) {
                    out.getChildren().add(flow);
                }
                flow = null;
            }
        }

        @Nullable
        Node finish() {
            if (pre != null) {
                out.getChildren().add(codeBlock(pre.toString()));
                pre = null;
            }
            endFlow();
            return switch (out.getChildren().size()) {
                case 0 -> null;
                case 1 -> out.getChildren().get(0);
                default -> out;
            };
        }
    }

    /**
     * {@code <details>} … {@code </details>} around Markdown blocks: a disclosure that shows its
     * {@code <summary>} and folds the rest, closed unless the tag says {@code open}. {@code open} is the HTML
     * block with the opening tag, {@code close} the one with the closing tag; the siblings between them are
     * the body, rendered like any other blocks.
     */
    private static Node detailsBlock(HtmlBlock open, org.commonmark.node.Node close, RenderContext ctx) {
        List<MarkdownHtml.Token> tokens = MarkdownHtml.tokens(open.getLiteral());
        boolean expanded = false;
        List<MarkdownHtml.Token> summary = new ArrayList<>();
        List<MarkdownHtml.Token> rest = new ArrayList<>();
        int state = 0; // 0 before <details>, 1 inside it, 2 inside <summary>, 3 after </summary>
        for (MarkdownHtml.Token t : tokens) {
            MarkdownHtml.Tag tag = t instanceof MarkdownHtml.Tag x ? x : null;
            if (state == 0) {
                if (tag != null && tag.name().equals("details") && !tag.close()) {
                    expanded = tag.attrs().containsKey("open");
                    state = 1;
                } else {
                    rest.add(t);
                }
            } else if (state == 1 && tag != null && tag.name().equals("summary") && !tag.close()) {
                state = 2;
            } else if (state == 2) {
                if (tag != null && tag.name().equals("summary")) {
                    state = 3;
                } else {
                    summary.add(t);
                }
            } else {
                rest.add(t);
            }
        }
        TextFlow title = new TextFlow();
        InlineHtml inline = new InlineHtml();
        for (MarkdownHtml.Token t : summary) {
            if (t instanceof MarkdownHtml.Chars c) {
                emitText(MarkdownHtml.collapse(c.text()), title, inline.styles(List.of("md-bold")), ctx);
            } else if (t instanceof MarkdownHtml.Tag tag) {
                inline.tag(tag, title, ctx);
            }
        }
        if (title.getChildren().isEmpty()) {
            title.getChildren().add(styledText(Messages.tr("markdown.preview.details"), List.of("md-bold")));
        }
        Label arrow = new Label();
        arrow.getStyleClass().add("md-details-arrow");
        // A popup's keys belong to the editor (renderPopup): there the summary is no Tab stop.
        PressableBox header = new PressableBox(() -> {}, !ctx.popup());
        header.getChildren().addAll(arrow, title);
        header.getStyleClass().add("md-details-summary");
        HBox.setHgrow(title, Priority.ALWAYS);
        VBox body = new VBox();
        body.getStyleClass().add("md-details-body");
        Node lead = htmlBlock(rest, ctx);
        if (lead != null) {
            body.getChildren().add(lead);
        }
        appendBlocks(open.getNext(), close, body, ctx);
        VBox box = new VBox(header, body);
        box.getStyleClass().add("md-details");
        Runnable apply = () -> {
            boolean on = body.isVisible();
            arrow.setText(on ? "\u25BE" : "\u25B8");
            header.setAccessibleText(textOf(title));
        };
        body.setVisible(expanded);
        body.setManaged(expanded);
        apply.run();
        Runnable toggle = () -> {
            boolean on = !body.isVisible();
            body.setVisible(on);
            body.setManaged(on);
            apply.run();
        };
        header.setCursor(Cursor.HAND);
        header.setAction(toggle); // a click, Enter or Space, or a screen reader's press (ACC-02)
        return box;
    }

    /** The visible text of a rendered flow (its {@code Text} and label runs), for accessible names. */
    private static String textOf(TextFlow flow) {
        StringBuilder sb = new StringBuilder();
        for (Node n : flow.getChildren()) {
            if (n instanceof Text t) {
                sb.append(t.getText());
            } else if (n instanceof Label l && l.getText() != null) {
                sb.append(l.getText());
            }
        }
        return sb.toString().strip();
    }

    private static Node renderList(org.commonmark.node.Node list, RenderContext ctx, boolean ordered, int start) {
        VBox box = new VBox();
        box.getStyleClass().add("md-list");
        int n = start;
        for (org.commonmark.node.Node item = list.getFirstChild(); item != null; item = item.getNext()) {
            if (!(item instanceof ListItem)) {
                continue;
            }
            HBox row = new HBox();
            row.getStyleClass().add("md-list-item");
            TaskListItemMarker task = firstTaskMarker(item);
            Node marker;
            if (task != null) {
                CheckBox cb = new CheckBox();
                cb.setSelected(task.isChecked());
                cb.getStyleClass().add("md-task");
                int line = lineOf(item);
                if (ctx.live() instanceof Live live && live.onTask() != null && line >= 0) {
                    // Ticking it edits the source; when the source refuses (read-only), the box goes back.
                    cb.getProperties().put(TASK_LINE, line);
                    cb.setCursor(Cursor.HAND);
                    cb.setOnAction(e -> {
                        if (!live.onTask().test(cb)) {
                            cb.setSelected(!cb.isSelected());
                        }
                    });
                } else {
                    cb.setDisable(true); // shows the source's state; full strength (.md-task in app.css)
                    cb.setFocusTraversable(false);
                }
                marker = cb;
            } else {
                Label m = new Label(ordered ? (n + ".") : "•");
                m.getStyleClass().add("md-list-marker");
                marker = m;
            }
            VBox content = new VBox();
            content.getStyleClass().add("md-list-content");
            HBox.setHgrow(content, Priority.ALWAYS);
            appendBlocks(item, content, ctx);
            row.getChildren().addAll(marker, content);
            box.getChildren().add(row);
            n++;
        }
        return box;
    }

    /** A table column never narrower/wider than this many "characters" of weight (keeps short columns
     *  readable and stops one long cell from starving the rest). */
    private static final int MIN_COL_WEIGHT = 6;

    private static final int MAX_COL_WEIGHT = 40;

    /** The horizontal padding on each table cell, expressed in average text-character widths. */
    private static final int TABLE_CELL_PADDING_WEIGHT = 3;

    private static Node renderTable(TableBlock tb, RenderContext ctx) {
        GridPane grid = new GridPane();
        grid.getStyleClass().add("md-table");
        // Fill the preview column so the percent-based ColumnConstraints below have a definite width to
        // distribute; without constraints a long cell forces the others to collapse to ~1 char wide.
        grid.setMaxWidth(Double.MAX_VALUE);

        List<Integer> colWeights = new ArrayList<>();
        List<Integer> colWords = new ArrayList<>();
        int row = 0;
        for (org.commonmark.node.Node section = tb.getFirstChild(); section != null; section = section.getNext()) {
            boolean header = section instanceof TableHead;
            for (org.commonmark.node.Node r = section.getFirstChild(); r != null; r = r.getNext()) {
                if (!(r instanceof TableRow)) {
                    continue;
                }
                int col = 0;
                for (org.commonmark.node.Node c = r.getFirstChild(); c != null; c = c.getNext()) {
                    if (!(c instanceof TableCell cell)) {
                        continue;
                    }
                    TextFlow tf = inlineFlow(cell, ctx);
                    tf.getStyleClass().add(header ? "md-table-header" : "md-table-cell");
                    tf.setMaxWidth(Double.MAX_VALUE);
                    if (cell.getAlignment() == TableCell.Alignment.CENTER) {
                        tf.setTextAlignment(TextAlignment.CENTER);
                    } else if (cell.getAlignment() == TableCell.Alignment.RIGHT) {
                        tf.setTextAlignment(TextAlignment.RIGHT);
                    }
                    grid.add(tf, col, row);
                    int len = cellTextLength(cell);
                    int word = longestToken(cell);
                    if (col < colWeights.size()) {
                        colWeights.set(col, Math.max(colWeights.get(col), len));
                        colWords.set(col, Math.max(colWords.get(col), word));
                    } else {
                        colWeights.add(len);
                        colWords.add(word);
                    }
                    col++;
                }
                row++;
            }
        }

        int cols = colWeights.size();
        double total = 0;
        double[] clamped = new double[cols];
        for (int i = 0; i < cols; i++) {
            clamped[i] = tableColumnWeight(colWeights.get(i));
            total += clamped[i];
        }
        double[] share = new double[cols];
        for (int i = 0; i < cols; i++) {
            share[i] = total > 0 ? clamped[i] / total : 1.0 / Math.max(1, cols);
            ColumnConstraints cc = new ColumnConstraints();
            cc.setPercentWidth(share[i] * 100.0);
            cc.setHgrow(Priority.ALWAYS);
            grid.getColumnConstraints().add(cc);
        }
        if (ctx.print()) {
            return grid; // the print layout fits columns to the sheet itself
        }
        // On screen the table is never narrower than its columns need for their longest word; a pane narrower
        // than that scrolls the table sideways instead of breaking "v15" into "v1" / "5".
        grid.setMinWidth(tableMinWidth(colWords, share));
        return new SideScroll(grid);
    }

    /** Average width of a character of table text at the base font, and a cell's padding + border, in px. */
    private static final double TABLE_CHAR_PX = 8.5;

    private static final double TABLE_CELL_CHROME_PX = 20;
    /** A word longer than this may break inside a cell; a column is never asked to fit more on one line. */
    private static final int MAX_UNBROKEN_WORD = 28;

    /**
     * The narrowest a table can be so that every column, at its percentage {@code share} of the width, still
     * fits its longest word ({@code words}, in characters) on one line. Pure; unit-tested.
     */
    static double tableMinWidth(List<Integer> words, double[] share) {
        double min = 0;
        for (int i = 0; i < share.length && i < words.size(); i++) {
            double need = Math.min(words.get(i), MAX_UNBROKEN_WORD) * TABLE_CHAR_PX + TABLE_CELL_CHROME_PX;
            if (share[i] > 0) {
                min = Math.max(min, need / share[i]);
            }
        }
        return Math.ceil(min);
    }

    /** The longest run of non-space characters in a cell's text; an inline-code run counts as its longest
     *  piece (see {@link #codeChunks}), since the pieces are what cannot break. */
    private static int longestToken(org.commonmark.node.Node node) {
        int longest = 0;
        for (org.commonmark.node.Node n = node.getFirstChild(); n != null; n = n.getNext()) {
            if (n instanceof org.commonmark.node.Text t) {
                for (String word : t.getLiteral().split("\\s+")) {
                    longest = Math.max(longest, word.length());
                }
            } else if (n instanceof Code c) {
                for (String chunk : codeChunks(c.getLiteral())) {
                    longest = Math.max(longest, chunk.length() + 1);
                }
            } else {
                longest = Math.max(longest, longestToken(n));
            }
        }
        return longest;
    }

    /**
     * Converts a cell's content length to a proportional table-column width. The visible content needs
     * room in addition to the fixed left and right cell padding; omitting that allowance makes concise
     * columns such as {@code ID}, {@code Priority}, and {@code Smoke} wrap one character at a time.
     */
    static int tableColumnWeight(int textLength) {
        return Math.min(Math.max(textLength + TABLE_CELL_PADDING_WEIGHT, MIN_COL_WEIGHT), MAX_COL_WEIGHT);
    }

    /** Total length of the cell's plain text (across inline markup), used to weight column widths. */
    private static int cellTextLength(org.commonmark.node.Node node) {
        int len = 0;
        for (org.commonmark.node.Node n = node.getFirstChild(); n != null; n = n.getNext()) {
            if (n instanceof org.commonmark.node.Text t) {
                len += t.getLiteral().length();
            } else if (n instanceof Code c) {
                len += c.getLiteral().length();
            } else {
                len += cellTextLength(n);
            }
        }
        return len;
    }

    private static Node codeBlock(String literal, RenderContext ctx) {
        return ctx.print() ? printCodeBlock(stripTrailingNewline(literal), null) : codeBlock(literal);
    }

    /**
     * A code block for print: a box of lines, each its own {@code TextFlow} of token runs.
     *
     * <p>The preview's block is a single node — a wrapping {@code Label}, or one {@code TextFlow} holding
     * the whole listing — and neither survives a page boundary. The label is measured inside a page-high
     * scene, so a 150-line block reported one page of height, was never recognised as over-tall and printed
     * its first 30 lines followed by "...". The flow was recognised, but the paginator could only cut it at
     * its runs or at a space: mid-line, and the rebuilt pieces lost the block's font and colours.
     *
     * <p>One node per line gives the paginator the only cut that is right for code — between lines — and
     * makes the block's height the sum of its lines, so a long listing is split by arithmetic rather than by
     * repeated layout. {@code runs} are the fence's tokens ({@link #tokenizeRuns}), or null to print plain.
     */
    static Node printCodeBlock(String code, @Nullable List<Run> runs) {
        VBox box = new VBox();
        box.getStyleClass().addAll("md-code-block", "md-code-lines");
        box.setMaxWidth(Double.MAX_VALUE);
        for (List<Run> line : codeLines(runs == null ? List.of(new Run(code, List.of())) : runs)) {
            TextFlow flow = new TextFlow();
            for (Run run : line) {
                Text t = new Text(run.text());
                t.getStyleClass().add("text"); // token rules are `.text.<class>`; plain runs get the fallback
                t.getStyleClass().addAll(run.classes());
                flow.getChildren().add(t);
            }
            box.getChildren().add(flow);
        }
        return box;
    }

    /**
     * Regroups tokenised {@code runs} by source line, splitting any run that spans a line break. An empty
     * line keeps a single space so it still has a line's height when laid out. Pure; unit-tested.
     */
    static List<List<Run>> codeLines(List<Run> runs) {
        List<List<Run>> lines = new ArrayList<>();
        List<Run> cur = new ArrayList<>();
        for (Run run : runs) {
            String text = run.text();
            int from = 0;
            for (int nl = text.indexOf('\n'); nl >= 0; nl = text.indexOf('\n', from)) {
                addRun(cur, text, from, nl, run.classes());
                lines.add(closeLine(cur));
                cur = new ArrayList<>();
                from = nl + 1;
            }
            addRun(cur, text, from, text.length(), run.classes());
        }
        lines.add(closeLine(cur));
        return lines;
    }

    private static void addRun(List<Run> line, String text, int from, int to, List<String> classes) {
        int end = to > from && text.charAt(to - 1) == '\r' ? to - 1 : to; // CRLF: the CR is not content
        if (end > from) {
            line.add(new Run(text.substring(from, end), classes));
        }
    }

    private static List<Run> closeLine(List<Run> line) {
        return line.isEmpty() ? List.of(new Run(" ", List.of())) : line;
    }

    private static Node codeBlock(String literal) {
        String code = stripTrailingNewline(literal);
        Label label = new Label(code);
        label.getStyleClass().add("md-code-block");
        label.setMaxWidth(Double.MAX_VALUE);
        return sideScrollingCode(label, code);
    }

    /** Node property holding a code block's text, for the preview menu's "Copy Code Block". */
    public static final String CODE_KEY = "editora.md.code";
    /** Node property holding a link's destination, for the preview menu's "Copy Link Address". */
    public static final String LINK_KEY = "editora.md.link";

    /**
     * A code block on screen keeps its lines: it is as wide as its longest line and scrolls sideways in a
     * narrower column ({@link SideScroll}) rather than wrapping, which misstates a diff, a log or Python.
     */
    private static Node sideScrollingCode(Region block, String code) {
        block.setMinWidth(Region.USE_PREF_SIZE);
        SideScroll scroll = new SideScroll(block);
        scroll.getProperties().put(CODE_KEY, code);
        return scroll;
    }

    /** Above this many characters a fenced block renders as plain text (avoids tokenizing a huge block). */
    static final int MAX_HIGHLIGHT_CHARS = 50_000;

    /** One tokenized run: its text + the token style classes ({@code .text.<class>}) to apply. */
    record Run(String text, List<String> classes) {}

    /** Off-FX daemon worker for code-block tokenization (tm4e access must not run on the FX thread). */
    private static final ExecutorService CODE_HIGHLIGHT_POOL = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "md-code-highlight");
        t.setDaemon(true);
        return t;
    });

    /**
     * A fenced code block, syntax-highlighted with the TextMate grammar for its info string (`{@code ```java}`)
     * when one is bundled. The code shows immediately as plain text; tokenizing runs <strong>off the FX
     * thread</strong> (tm4e access must not happen on the FX thread — it would contend/deadlock with the
     * editor's background highlighters and blocks the UI) and the styled {@code Text} runs (carrying the same
     * {@code .text.<class>} classes the editor uses, so it tracks the active theme) are filled in on the FX
     * thread when ready — mirroring {@code MermaidImages}' placeholder-then-fill. Falls back to the plain
     * {@link #codeBlock} when the language is unknown/absent or the block is huge. In an agent's reply ({@code
     * agent}) a block with no language tag is coloured when it plainly is JSON, XML or HTML ({@link #sniffedInfo}).
     */
    private static Node highlightedCodeBlock(String literal, String info, boolean agent) {
        String code = stripTrailingNewline(literal);
        boolean console = ConsoleSession.isConsole(info); // a terminal session: prompts, commands, output
        // An agent's untagged block that is plainly JSON, XML or HTML is coloured as that.
        String grammarInfo = console ? "sh" : agent && infoLanguage(info) == null ? sniffedInfo(code) : info;
        if (code.isEmpty() || code.length() > MAX_HIGHLIGHT_CHARS || !hasGrammarForInfo(grammarInfo)) {
            return codeBlock(literal);
        }
        TextFlow flow = new TextFlow();
        flow.getStyleClass().add("md-code-block");
        flow.setMaxWidth(Double.MAX_VALUE);
        // Only a grammar already loaded is asked for here (PERF-01, Pauta 6.2.0): a cold one is loaded on the
        // highlight worker, which then colours the block as it would have.
        IGrammar cached = cachedGrammarForInfo(grammarInfo);
        if (cached != null) {
            List<Run> known = TOKEN_CACHE.get(tokenKey(console, cached, code));
            if (known != null) {
                flow.getChildren().setAll(tokenNodes(known)); // seen before: coloured at once, no flash of plain text
                return sideScrollingCode(flow, code);
            }
        }
        Text initial = new Text(code);
        initial.getStyleClass().add("text");
        flow.getChildren().add(initial);
        CODE_HIGHLIGHT_POOL.execute(() -> {
            IGrammar grammar = cached != null ? cached : grammarForInfo(grammarInfo);
            if (grammar == null) {
                return; // not loadable after all — leave the plain text
            }
            String cacheKey = tokenKey(console, grammar, code);
            // The same block queued again before the first tokenize landed (a re-render while it waited) is
            // coloured from the first one's runs, not tokenized again.
            List<Run> runs = TOKEN_CACHE.get(cacheKey);
            if (runs == null) {
                runs = console ? ConsoleSession.runs(code, grammar) : tokenizeRuns(code, grammar);
                if (runs == null) {
                    return; // tokenize failed — leave the plain text
                }
                TOKEN_CACHE.put(cacheKey, runs);
            }
            List<Run> found = runs;
            Platform.runLater(() -> flow.getChildren().setAll(tokenNodes(found)));
        });
        return sideScrollingCode(flow, code);
    }

    /**
     * The language word for an untagged block that plainly is JSON (checked whole), XML or HTML ({@link CodeSniff}),
     * else "" (it stays plain). Pure.
     */
    static String sniffedInfo(String code) {
        String name = CodeSniff.fileNameFor(code);
        if (name == null || (name.endsWith(".json") && !SnippetHighlighter.isJson(code))) {
            return "";
        }
        return name.substring(name.indexOf('.') + 1);
    }

    /** Most lines of a block still arriving that are coloured as it arrives; past them it is plain until it closes. */
    static final int STREAM_HIGHLIGHT_LINES = 150;

    /** Most characters of a block still arriving that are coloured as it arrives. */
    static final int STREAM_HIGHLIGHT_CHARS = 8_000;

    /** The newest node of each block still arriving, by its stream key: an older render's node is not coloured. */
    private static final Map<String, WeakReference<TextFlow>> STREAM_FLOWS = new LinkedHashMap<>(16, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, WeakReference<TextFlow>> eldest) {
            return size() > 16;
        }
    };

    /** Flow properties of a block still arriving: the text it shows, its fence's info, and its outermost node. */
    private static final String STREAM_CODE = "editora.md.streamCode";

    private static final String STREAM_INFO = "editora.md.streamInfo";
    private static final String STREAM_OUTER = "editora.md.streamOuter";

    /**
     * A fenced block of an agent's reply that has not closed yet, under {@code key} (its reply and line, the same at
     * every render), with its corner ({@link #codeCorner}). The lines a previous pass coloured show coloured at once,
     * the rest plain; then one pass over the new lines ({@link SnippetHighlighter#streaming}) colours them, at most one
     * waiting per block whatever the tokens' rate. Plain, as before, when its language has no grammar or it is past
     * {@link #STREAM_HIGHLIGHT_LINES} or {@link #STREAM_HIGHLIGHT_CHARS}. FX thread.
     *
     * <p>While the block grows, every render returns the same node, its runs brought up to date ({@link
     * #replaceChangedRuns}): a caller that leaves a node it already shows in place (the tail renders of the ADE
     * transcript and the AI Agent panel, through {@code keepShown} and {@link #replaceBlocks}) pays CSS and layout for
     * the new lines only. A new node each render cost every run its CSS again: 26 % more FX time per streaming tick in
     * a code-heavy reply.
     */
    private static Node streamingCodeBlock(String literal, String info, String key, RenderContext ctx) {
        String code = stripTrailingNewline(literal);
        SnippetHighlighter.Lang lang = ConsoleSession.isConsole(info) ? null : fenceLang(info);
        if (lang == null || code.isEmpty() || !streamSmall(code)) {
            return codeCorner(codeBlock(literal), info, ctx);
        }
        WeakReference<TextFlow> before = STREAM_FLOWS.get(key);
        TextFlow kept = before == null ? null : before.get();
        Node outer;
        TextFlow flow;
        if (kept != null
                && info.equals(kept.getProperties().get(STREAM_INFO))
                && kept.getProperties().get(STREAM_CODE) instanceof String had
                && code.startsWith(had)
                && kept.getProperties().get(STREAM_OUTER) instanceof Node o) {
            flow = kept;
            outer = o;
            if (flow.getParent() != null) {
                flow.getParent().getProperties().put(CODE_KEY, code);
            }
            outer.getProperties().put(CODE_KEY, code);
        } else {
            flow = new TextFlow();
            flow.getStyleClass().add("md-code-block");
            flow.setMaxWidth(Double.MAX_VALUE);
            outer = codeCorner(sideScrollingCode(flow, code), info, ctx);
            flow.getProperties().put(STREAM_INFO, info);
            flow.getProperties().put(STREAM_OUTER, outer);
            outer.getProperties().put(STREAM_BLOCK, Boolean.TRUE);
            STREAM_FLOWS.put(key, new WeakReference<>(flow));
        }
        flow.getProperties().put(STREAM_CODE, code);
        boolean[] answered = {false};
        List<List<SnippetHighlighter.Span>> known = SnippetHighlighter.streaming(key, lang, code, lines -> {
            WeakReference<TextFlow> latest = STREAM_FLOWS.get(key);
            if (latest != null
                    && latest.get() == flow
                    && code.equals(flow.getProperties().get(STREAM_CODE))) {
                replaceChangedRuns(flow, streamNodes(code, lines)); // the text this render shows, not older
                answered[0] = true;
            }
        });
        if (!answered[0]) { // not already answered in place
            replaceChangedRuns(flow, streamNodes(code, known));
        }
        return outer;
    }

    /**
     * Puts {@code fresh} in {@code flow}, keeping the runs it already shows the same (text and colour) at its start,
     * so a pass that coloured the newest lines costs their nodes' CSS, not the whole block's again.
     */
    static void replaceChangedRuns(TextFlow flow, List<Text> fresh) {
        ObservableList<Node> shown = flow.getChildren();
        int same = 0;
        while (same < shown.size()
                && same < fresh.size()
                && shown.get(same) instanceof Text t
                && t.getText().equals(fresh.get(same).getText())
                && t.getStyleClass().equals(fresh.get(same).getStyleClass())) {
            same++;
        }
        if (same == shown.size() && same == fresh.size()) {
            return;
        }
        shown.remove(same, shown.size());
        shown.addAll(fresh.subList(same, fresh.size()));
    }

    /** Whether a block still arriving is within {@link #STREAM_HIGHLIGHT_CHARS} and {@link #STREAM_HIGHLIGHT_LINES}. */
    static boolean streamSmall(String code) {
        if (code.length() > STREAM_HIGHLIGHT_CHARS) {
            return false;
        }
        int lines = 1;
        for (int i = code.indexOf('\n'); i >= 0; i = code.indexOf('\n', i + 1)) {
            if (++lines > STREAM_HIGHLIGHT_LINES) {
                return false;
            }
        }
        return true;
    }

    /**
     * Pure: the runs of {@code code} with {@code lines} (a pass over a text it starts with) coloured while a line's
     * text is the same and ended, and the rest, from the first line that is not, plain.
     */
    static List<Text> streamNodes(String code, List<List<SnippetHighlighter.Span>> lines) {
        Runs runs = new Runs();
        int pos = 0;
        for (List<SnippetHighlighter.Span> line : lines) {
            int nl = code.indexOf('\n', pos);
            if (nl < 0) {
                break; // the last line may still grow: plain
            }
            int end = nl > pos && code.charAt(nl - 1) == '\r' ? nl - 1 : nl;
            StringBuilder had = new StringBuilder();
            line.forEach(s -> had.append(s.text()));
            if (!code.regionMatches(pos, had.toString(), 0, had.length()) || pos + had.length() != end) {
                break;
            }
            line.forEach(s -> runs.add(s.text(), s.classes()));
            runs.add(code.substring(end, nl + 1), List.of());
            pos = nl + 1;
        }
        if (pos < code.length()) {
            runs.add(code.substring(pos), List.of());
        }
        return runs.nodes();
    }

    /**
     * Text runs built with as few nodes as the colours allow, as a closed block's are (its spans run across line
     * breaks): a plain run joins a plain one before it, and blank space (a line break, an indent) joins whatever run
     * is before it, since it shows no colour. A block still arriving is built again at every render, and each node
     * costs its CSS and layout there.
     */
    private static final class Runs {
        private final List<Text> nodes = new ArrayList<>();
        private final StringBuilder text = new StringBuilder();
        private List<String> classes = List.of();

        void add(String run, List<String> runClasses) {
            if (run.isEmpty()) {
                return;
            }
            boolean joins = !text.isEmpty() && (runClasses.equals(classes) || run.isBlank());
            if (!joins) {
                flush();
                classes = runClasses;
            }
            text.append(run);
        }

        private void flush() {
            if (!text.isEmpty()) {
                Text t = new Text(text.toString());
                t.getStyleClass().add("text");
                t.getStyleClass().addAll(classes);
                nodes.add(t);
                text.setLength(0);
            }
        }

        List<Text> nodes() {
            flush();
            return nodes;
        }
    }

    /**
     * The language a fence's info string names, as {@link SnippetHighlighter} takes it, or null when no grammar is
     * bundled for it. Loads nothing.
     */
    public static SnippetHighlighter.@Nullable Lang fenceLang(@Nullable String info) {
        String lang = infoLanguage(info);
        if (lang == null || info == null || !hasGrammarForInfo(info)) {
            return null;
        }
        return new SnippetHighlighter.Lang(
                "info:" + lang, () -> cachedGrammarForInfo(info), () -> grammarForInfo(info), null);
    }

    private static List<Text> tokenNodes(List<Run> runs) {
        List<Text> nodes = new ArrayList<>(runs.size());
        for (Run run : runs) {
            Text t = new Text(run.text());
            t.getStyleClass().add("text"); // token rules are `.text.<class>`; plain runs get the fallback
            t.getStyleClass().addAll(run.classes());
            nodes.add(t);
        }
        return nodes;
    }

    /** Most characters of code whose tokens are remembered (keys hold the code, so this bounds the memory). */
    static final int TOKEN_CACHE_CHARS = 2_000_000;

    /**
     * Tokens of fences already highlighted, by grammar scope and code. A re-render used to tokenise every
     * fence of the document again and show each one uncoloured in the meantime; an unchanged fence is now
     * coloured the moment it is built. Least recently used entries go once the cached code passes
     * {@link #TOKEN_CACHE_CHARS}.
     */
    static final TokenCache TOKEN_CACHE = new TokenCache(TOKEN_CACHE_CHARS);

    /** A character-bounded LRU of token runs. Thread-safe: filled on the highlight worker, read on FX. */
    static final class TokenCache {
        private final int maxChars;
        private final LinkedHashMap<String, List<Run>> map = new LinkedHashMap<>(64, 0.75f, true);
        private long chars;

        TokenCache(int maxChars) {
            this.maxChars = maxChars;
        }

        synchronized @Nullable List<Run> get(String key) {
            return map.get(key);
        }

        synchronized void put(String key, List<Run> runs) {
            if (key.length() > maxChars) {
                return;
            }
            if (map.put(key, runs) == null) {
                chars += key.length();
            }
            var it = map.entrySet().iterator();
            while (chars > maxChars && it.hasNext()) {
                chars -= it.next().getKey().length();
                it.remove();
            }
        }

        synchronized int size() {
            return map.size();
        }
    }

    /** Off-thread: tokenizes {@code code} into styled runs, or {@code null} on failure. */
    static @Nullable List<Run> tokenizeRuns(String code, IGrammar grammar) {
        try {
            StyleSpans<Collection<String>> spans = TextMateHighlighter.compute(code, grammar);
            if (spans == null) {
                return null; // empty code
            }
            List<Run> runs = new ArrayList<>();
            int pos = 0;
            for (StyleSpan<Collection<String>> span : spans) {
                int end = Math.min(code.length(), pos + span.getLength());
                if (end <= pos) {
                    continue;
                }
                runs.add(new Run(code.substring(pos, end), List.copyOf(span.getStyle())));
                pos = end;
            }
            if (pos < code.length()) {
                runs.add(new Run(code.substring(pos), List.of()));
            }
            return runs;
        } catch (RuntimeException e) {
            return null;
        }
    }

    /** Common fence info-string aliases → a file extension the {@link GrammarRegistry} recognizes. */
    private static final Map<String, String> INFO_EXT = Map.ofEntries(
            Map.entry("javascript", "js"),
            Map.entry("js", "js"),
            Map.entry("node", "js"),
            Map.entry("typescript", "ts"),
            Map.entry("ts", "ts"),
            Map.entry("jsx", "jsx"),
            Map.entry("tsx", "tsx"),
            Map.entry("python", "py"),
            Map.entry("py", "py"),
            Map.entry("ruby", "rb"),
            Map.entry("elixir", "ex"),
            Map.entry("ex", "ex"),
            Map.entry("exs", "exs"),
            Map.entry("rb", "rb"),
            Map.entry("rust", "rs"),
            Map.entry("rs", "rs"),
            Map.entry("golang", "go"),
            Map.entry("go", "go"),
            Map.entry("dart", "dart"),
            Map.entry("bash", "sh"),
            Map.entry("shell", "sh"),
            Map.entry("shellscript", "sh"), // VS Code's language id
            Map.entry("sh", "sh"),
            Map.entry("zsh", "sh"),
            Map.entry("cpp", "cpp"),
            Map.entry("c++", "cpp"),
            Map.entry("csharp", "cs"),
            Map.entry("cs", "cs"),
            Map.entry("c#", "cs"),
            Map.entry("kotlin", "kt"),
            Map.entry("kt", "kt"),
            Map.entry("kts", "kts"),
            Map.entry("sc", "sc"), // Scala CLI / Ammonite
            Map.entry("clj", "clj"),
            Map.entry("cljs", "cljs"),
            Map.entry("yml", "yaml"),
            Map.entry("yaml", "yaml"),
            Map.entry("markdown", "md"),
            Map.entry("md", "md"));

    /** The bundled grammar for a fence info string (first token, case-insensitive), or {@code null}. */
    private static String tokenKey(boolean console, IGrammar grammar, String code) {
        return (console ? "console\u0000" : "") + grammar.getScopeName() + '\u0000' + code;
    }

    /** The language word of a fence's info string ({@code "java"} of {@code "java title=x"}), or null. */
    private static @Nullable String infoLanguage(@Nullable String info) {
        if (info == null || info.isBlank()) {
            return null;
        }
        return info.trim().split("\\s+")[0].toLowerCase(Locale.ROOT);
    }

    /** Whether {@link #grammarForInfo} would find a grammar for {@code info}; loads nothing (safe on FX). */
    static boolean hasGrammarForInfo(String info) {
        String lang = infoLanguage(info);
        if (lang == null) {
            return false;
        }
        GrammarRegistry reg = GrammarRegistry.shared();
        return reg.hasGrammarForLanguage(lang) || reg.hasGrammarFor("x." + INFO_EXT.getOrDefault(lang, lang));
    }

    /** {@link #grammarForInfo}, answered only from grammars already loaded: never loads (safe on FX). */
    static @Nullable IGrammar cachedGrammarForInfo(String info) {
        String lang = infoLanguage(info);
        if (lang == null) {
            return null;
        }
        GrammarRegistry reg = GrammarRegistry.shared();
        if (reg.hasGrammarForLanguage(lang)) {
            return reg.cachedForLanguageName(lang);
        }
        return reg.cachedForFileName("x." + INFO_EXT.getOrDefault(lang, lang));
    }

    /**
     * The grammar for a fence's info string, loading it when it is not loaded yet: call it off the FX thread (the
     * renderer's highlight worker, an export). On the FX thread use {@link #cachedGrammarForInfo}.
     */
    public static @Nullable IGrammar grammarForInfo(String info) {
        if (info == null || info.isBlank()) {
            return null;
        }
        String lang = info.trim().split("\\s+")[0].toLowerCase(Locale.ROOT);
        GrammarRegistry reg = GrammarRegistry.shared();
        IGrammar g = reg.forLanguageName(lang); // full language names: java, python, shell, typescript, …
        if (g == null) {
            g = reg.forFileName("x." + INFO_EXT.getOrDefault(lang, lang)); // extension-style: js, py, sh, …
        }
        return g;
    }

    /**
     * YAML front matter as a two-column table at the top of the document: the key, then its value (a list's
     * items one under the other). Null when it has no entries.
     */
    private static @Nullable Node frontMatterBlock(YamlFrontMatterBlock fm) {
        GridPane grid = new GridPane();
        grid.getStyleClass().add("md-frontmatter");
        int row = 0;
        for (org.commonmark.node.Node n = fm.getFirstChild(); n != null; n = n.getNext()) {
            if (n instanceof YamlFrontMatterNode meta) {
                Label key = new Label(meta.getKey());
                key.getStyleClass().add("md-frontmatter-key");
                key.setMinWidth(Region.USE_PREF_SIZE);
                Label value = new Label(String.join("\n", meta.getValues()));
                value.getStyleClass().add("md-frontmatter-value");
                value.setWrapText(true);
                GridPane.setValignment(key, VPos.TOP);
                GridPane.setHgrow(value, Priority.ALWAYS);
                grid.addRow(row++, key, value);
            }
        }
        return row == 0 ? null : grid;
    }

    /** Node property of a code block's wrapper holding the fence's language, as written. */
    public static final String LANGUAGE_KEY = "editora.md.language";

    /**
     * A code block's corner: the fence's language ({@code ```java} says "java"), the first word of the info
     * string as written, and a copy button that shows while the pointer is over the block. A popup (a hover's
     * signature, a completion's documentation) gets no copy button; a block with neither is returned as it is.
     */
    private static Node codeCorner(Node block, @Nullable String info, RenderContext ctx) {
        String language = fenceLanguage(info);
        String code = block.hasProperties() && block.getProperties().get(CODE_KEY) instanceof String s ? s : null;
        boolean copy = !ctx.popup() && code != null;
        if (language.isEmpty() && !copy) {
            return block;
        }
        HBox corner = new HBox();
        corner.getStyleClass().add("md-code-corner");
        corner.setAlignment(Pos.CENTER_RIGHT);
        corner.setPickOnBounds(false); // between the button and the label, a press still selects the code
        corner.setMaxSize(Region.USE_PREF_SIZE, Region.USE_PREF_SIZE);
        StackPane wrap = new StackPane(block, corner);
        wrap.getStyleClass().add("md-code-wrap");
        StackPane.setAlignment(corner, Pos.TOP_RIGHT);
        if (copy && code != null) {
            String first = code;
            corner.getChildren()
                    .add(CodeCopyButton.create(
                            () -> wrap.getProperties().get(CODE_KEY) instanceof String now ? now : first,
                            wrap.hoverProperty()));
            wrap.getProperties().put(CODE_KEY, code);
        }
        if (!language.isEmpty()) {
            Label label = new Label(language);
            label.getStyleClass().add("md-code-lang");
            label.setMouseTransparent(true);
            corner.getChildren().add(label);
            wrap.getProperties().put(LANGUAGE_KEY, language);
        }
        return wrap;
    }

    /** The language a fence's info string names: its first word, "" for none or one too long to be one. Pure. */
    static String fenceLanguage(@Nullable String info) {
        String language = info == null ? "" : info.strip().split("\\s+", 2)[0];
        if (language.startsWith("{")) { // ```{.python} / ```{r, echo=FALSE}
            language = language.replaceAll("^\\{\\.?|[,}].*$", "");
        }
        return language.length() > 24 ? "" : language;
    }

    /** Node property marking a picture or diagram that a click opens enlarged. */
    static final String ENLARGE_KEY = "editora.md.enlarge";

    /** In the live preview, a click on {@code picture} (an image's slot, a diagram) opens it enlarged. */
    private static Node enlargeable(Node picture, RenderContext ctx) {
        if (ctx.live() == null || ctx.live().onEnlarge() == null) {
            return picture;
        }
        Consumer<Node> open = ctx.live().onEnlarge();
        picture.getProperties().put(ENLARGE_KEY, Boolean.TRUE);
        picture.setCursor(Cursor.HAND);
        picture.setOnMouseClicked(e -> {
            if (e.getButton() == MouseButton.PRIMARY && e.isStillSincePress()) {
                open.accept(picture);
                e.consume();
            }
        });
        // The keyboard's way in: a Tab stop, opened with Enter or Space (Esc closes what opens).
        picture.setFocusTraversable(true);
        picture.getStyleClass().add("md-enlargeable");
        picture.setAccessibleRole(AccessibleRole.BUTTON);
        picture.setAccessibleHelp(Messages.tr("previewmenu.enlarge"));
        picture.addEventHandler(KeyEvent.KEY_PRESSED, e -> {
            boolean opens = e.getCode() == KeyCode.ENTER || e.getCode() == KeyCode.SPACE;
            if (opens && !picture.getProperties().containsKey(LINK_KEY)) { // a linked picture: the link's key
                open.accept(picture);
                e.consume();
            }
        });
        return picture;
    }

    /** A footnote definition: its label marker followed by the definition's block content. */
    private static Node footnoteDefinition(FootnoteDefinition def, RenderContext ctx) {
        HBox row = new HBox();
        row.getStyleClass().add("md-footnote-def");
        Label marker = new Label("[" + ctx.footnoteMark(def.getLabel()) + "]");
        marker.getStyleClass().add("md-footnote-def-marker");
        VBox content = new VBox();
        content.getStyleClass().add("md-footnote-def-content");
        HBox.setHgrow(content, Priority.ALWAYS);
        appendBlocks(def, content, ctx);
        row.getChildren().addAll(marker, content);
        if (ctx.onLinkClick() != null
                && ctx.footnotes() != null
                && ctx.footnotes().containsKey(footnoteKey(def.getLabel()))) {
            // Back to where the note was referred to (the surface that follows links scrolls there).
            TextFlow back = new TextFlow(styledText("\u21A9", List.of("md-link", "md-footnote-back")));
            wireLink(back, 0, "#" + footnoteBackAnchor(def.getLabel()), null, ctx);
            row.getChildren().add(back);
        }
        return row;
    }

    /** An inline footnote reference, rendered as a small raised {@code [label]} marker. */
    private static Text footnoteRef(String mark) {
        Text t = new Text("[" + mark + "]");
        t.getStyleClass().addAll("md-text", "md-footnote-ref");
        return t;
    }

    /** Whether a fenced block's info string marks it as Mermaid (first token, case-insensitive). */
    static boolean isMermaidInfo(String info) {
        if (info == null) {
            return false;
        }
        String first = info.strip().split("\\s+", 2)[0];
        return first.equalsIgnoreCase("mermaid");
    }

    // --- inline level --------------------------------------------------------------------------

    private static TextFlow inlineFlow(org.commonmark.node.Node block, RenderContext ctx) {
        TextFlow flow = new TextFlow();
        appendInline(block, flow, List.of(), ctx);
        return flow;
    }

    private static void appendInline(
            org.commonmark.node.Node parent, TextFlow flow, List<String> styles, RenderContext ctx) {
        InlineHtml html = null;
        for (org.commonmark.node.Node n = parent.getFirstChild(); n != null; n = n.getNext()) {
            if (n instanceof HtmlInline h) {
                if (html == null) {
                    html = new InlineHtml();
                }
                html.tag(MarkdownHtml.tag(h.getLiteral()), flow, ctx); // comments and unknown tags: dropped
            } else {
                emitInline(n, flow, html == null ? styles : html.styles(styles), ctx);
            }
        }
        if (html != null) {
            html.close(flow, ctx);
        }
    }

    /**
     * The inline HTML tags open at one point of a run of inline nodes. CommonMark hands {@code <kbd>Ctrl</kbd>}
     * over as three siblings — a tag, text, a tag — so the tags seen so far decide how the nodes after them
     * are styled. Only the safe subset means anything ({@link MarkdownHtml#styleOf}, {@code <br>},
     * {@code <img>}, {@code <a href>}); every other tag is dropped and its text kept.
     */
    private static final class InlineHtml {
        private final List<String> open = new ArrayList<>();
        private @Nullable String href;
        private @Nullable String title;
        private int linkFrom;

        List<String> styles(List<String> base) {
            if (open.isEmpty() && href == null) {
                return base;
            }
            List<String> out = new ArrayList<>(base);
            out.addAll(open);
            if (href != null) {
                out.add("md-link");
            }
            return out;
        }

        void tag(MarkdownHtml.@Nullable Tag tag, TextFlow flow, RenderContext ctx) {
            if (tag == null) {
                return;
            }
            String style = MarkdownHtml.styleOf(tag.name());
            if (style != null) {
                if (tag.close()) {
                    int at = open.lastIndexOf(style);
                    if (at >= 0) {
                        open.remove(at);
                    }
                } else {
                    open.add(style);
                }
                return;
            }
            switch (tag.name()) {
                case "br" -> flow.getChildren().add(new Text("\n"));
                case "img" -> {
                    if (!tag.close()) {
                        flow.getChildren().add(htmlImage(tag, ctx));
                    }
                }
                case "a" -> {
                    close(flow, ctx);
                    if (!tag.close()
                            && tag.attr("href") != null
                            && !tag.attr("href").isBlank()) {
                        href = tag.attr("href");
                        title = tag.attr("title");
                        linkFrom = flow.getChildren().size();
                    }
                }
                default -> {}
            }
        }

        /** Ends an open {@code <a>}: wires the nodes added since it opened as one link. */
        void close(TextFlow flow, RenderContext ctx) {
            if (href != null) {
                wireLink(flow, Math.min(linkFrom, flow.getChildren().size()), href, title, ctx);
                href = null;
            }
        }
    }

    private static void emitInline(org.commonmark.node.Node n, TextFlow flow, List<String> styles, RenderContext ctx) {
        if (n instanceof org.commonmark.node.Text t) {
            emitText(t.getLiteral(), flow, styles, ctx);
        } else if (n instanceof MarkdownMath.Inline m) {
            flow.getChildren().add(ctx.inlineMath(m.getLatex()));
        } else if (n instanceof Code c) {
            addInlineCode(flow, c.getLiteral(), ctx);
        } else if (n instanceof Emphasis) {
            appendInline(n, flow, with(styles, "md-italic"), ctx);
        } else if (n instanceof StrongEmphasis) {
            appendInline(n, flow, with(styles, "md-bold"), ctx);
        } else if (n instanceof Strikethrough) {
            appendInline(n, flow, with(styles, "md-strike"), ctx);
        } else if (n instanceof Ins) {
            appendInline(n, flow, with(styles, "md-ins"), ctx);
        } else if (n instanceof MarkdownMarks.Highlight) {
            appendHighlight(n, flow, styles, ctx);
        } else if (n instanceof MarkdownMarks.Superscript) {
            appendInline(n, flow, with(styles, "md-sup"), ctx);
        } else if (n instanceof MarkdownMarks.Subscript) {
            appendInline(n, flow, with(styles, "md-sub"), ctx);
        } else if (n instanceof MarkdownEmoji.Emoji emoji) {
            Text glyph = styledText(emoji.getEmoji(), with(styles, "md-emoji"));
            glyph.setAccessibleText(emoji.getShortcode().replace('_', ' '));
            flow.getChildren().add(glyph);
        } else if (n instanceof FootnoteReference ref) {
            int from = flow.getChildren().size();
            flow.getChildren().add(footnoteRef(ctx.footnoteMark(ref.getLabel())));
            if (ctx.footnotes() != null && ctx.footnotes().containsKey(footnoteKey(ref.getLabel()))) {
                wireLink(flow, from, "#" + footnoteAnchor(ref.getLabel()), null, ctx); // to its definition
            }
        } else if (n instanceof InlineFootnote) {
            appendInline(n, flow, with(styles, "md-footnote-ref"), ctx);
        } else if (n instanceof Link link) {
            int from = flow.getChildren().size();
            appendInline(n, flow, with(styles, "md-link"), ctx);
            wireLink(flow, from, link.getDestination(), link.getTitle(), ctx);
            String target = ctx.print() ? printedLinkTarget(link.getDestination(), linkText(link)) : null;
            if (target != null) {
                // Paper cannot be clicked: say where the link goes. One run, so it wraps wherever it must.
                flow.getChildren().add(styledText(" (" + target + ")", List.of("md-link-url")));
            }
        } else if (n instanceof MarkdownWikiLinks.WikiLink wiki) {
            appendWikiLink(wiki, flow, styles, ctx);
        } else if (n instanceof Image img) {
            flow.getChildren().add(imageNode(img, ctx));
        } else if (n instanceof SoftLineBreak) {
            flow.getChildren().add(new Text(" "));
        } else if (n instanceof HardLineBreak) {
            flow.getChildren().add(new Text("\n"));
        } else if (n instanceof TaskListItemMarker) {
            // rendered as a CheckBox by renderList — skip here
        } else {
            appendInline(n, flow, styles, ctx); // unknown inline: descend
        }
    }

    /**
     * A wiki link: a link like any other, to the address {@link WikiLinkTargets#address} gives it, marked
     * {@code md-wikilink-missing} when nothing answers to its target; an embed of a picture
     * ({@code ![[image.png]]}) is the picture, found by the same resolver.
     */
    private static void appendWikiLink(
            MarkdownWikiLinks.WikiLink wiki, TextFlow flow, List<String> styles, RenderContext ctx) {
        Path file = wiki.getTarget().isEmpty() ? null : WikiLinkTargets.resolve(ctx.baseDir(), wiki.getTarget());
        if (wiki.isEmbed() && WikiLinkTargets.isImage(wiki.getTarget())) {
            String dest = file != null ? file.toUri().toString() : MarkdownWikiLinks.encode(wiki.getTarget());
            flow.getChildren().add(imageNode(dest, wiki.getText(), null, 0, ctx));
            return;
        }
        boolean missing = file == null && !wiki.getTarget().isEmpty();
        int from = flow.getChildren().size();
        emitText(
                wiki.getText(),
                flow,
                with(with(styles, "md-link"), missing ? "md-wikilink-missing" : "md-wikilink"),
                ctx);
        String says = missing
                ? Messages.tr("status.wikilink.unresolved", wiki.getTarget())
                : file == null
                        ? "#" + wiki.getHeading()
                        : file.getFileName() + (wiki.getHeading() == null ? "" : "#" + wiki.getHeading());
        wireLinkSaying(flow, from, WikiLinkTargets.address(wiki), says, ctx);
        if (ctx.print()
                && !wiki.getText().equals(wiki.getReference())
                && !wiki.getTarget().isEmpty()) {
            flow.getChildren().add(styledText(" (" + wiki.getReference() + ")", List.of("md-link-url")));
        }
    }

    /** Inline code as a {@code Label} so it can carry a GitHub-style rounded gray background (a
     *  {@link Text} can only fill its glyphs). Flows inline inside the surrounding {@link TextFlow}. */
    private static Label inlineCode(String literal) {
        Label code = new Label(literal);
        code.getStyleClass().add("md-inline-code");
        return code;
    }

    /** Inline code no longer than this prints as one pill; longer code is cut into pieces of at most this. */
    static final int CODE_CHUNK = 16;

    /**
     * Adds inline code to {@code flow}: one pill in the preview, and in print a row of pieces the line can
     * break between.
     *
     * <p>A {@code Label} inside a {@code TextFlow} is a single box — it cannot wrap — so a command or a path
     * longer than the line ran straight off the right edge of the paper. The preview scrolls and resizes;
     * a sheet does neither. The pieces are labels still, each carrying the pill's background, so on one line
     * they read as the same pill ({@code md-code-first/-mid/-last} square off the inner corners).
     */
    private static void addInlineCode(TextFlow flow, String literal, RenderContext ctx) {
        List<String> chunks = codeChunks(literal);
        if (chunks.size() < 2) {
            flow.getChildren().add(inlineCode(literal));
            return;
        }
        for (int i = 0; i < chunks.size(); i++) {
            if (i > 0) {
                // A break opportunity. Without one the row of labels is a single word to the line breaker,
                // which starts it on a line of its own before cutting it; a zero-width space is not taken
                // as one, so this is a real space set too small to see (.md-code-break).
                Text gap = new Text(" ");
                gap.getStyleClass().add("md-code-break");
                flow.getChildren().add(gap);
            }
            Label part = inlineCode(chunks.get(i));
            part.getStyleClass()
                    .add(i == 0 ? "md-code-first" : i == chunks.size() - 1 ? "md-code-last" : "md-code-mid");
            flow.getChildren().add(part);
        }
    }

    /**
     * Cuts inline code into pieces of at most {@link #CODE_CHUNK} characters for print, preferring to cut
     * after a space, then after punctuation a reader expects a break at ({@code / - . = ,} …), and only then
     * mid-word. Code that fits one piece comes back as that one piece. Pure; unit-tested.
     */
    static List<String> codeChunks(String literal) {
        if (literal == null || literal.length() <= CODE_CHUNK) {
            return List.of(literal == null ? "" : literal);
        }
        List<String> out = new ArrayList<>();
        int from = 0;
        while (literal.length() - from > CODE_CHUNK) {
            int cut = -1;
            int soft = -1;
            for (int i = from + 1; i <= from + CODE_CHUNK; i++) {
                char before = literal.charAt(i - 1);
                if (Character.isWhitespace(before) && !Character.isWhitespace(literal.charAt(i))) {
                    cut = i;
                } else if (i - from >= 4 && "/\\-_.,;:=&?+|)]}>".indexOf(before) >= 0) {
                    soft = i;
                }
            }
            int end = cut > 0 ? cut : soft > 0 ? soft : from + CODE_CHUNK;
            if (Character.isLowSurrogate(literal.charAt(end)) && Character.isHighSurrogate(literal.charAt(end - 1))) {
                end--; // never between the two halves of one character
            }
            out.add(literal.substring(from, end));
            from = end;
        }
        out.add(literal.substring(from));
        return out;
    }

    /** The plain text a link shows: its text and inline-code children, images left out. */
    private static String linkText(org.commonmark.node.Node node) {
        StringBuilder sb = new StringBuilder();
        for (org.commonmark.node.Node c = node.getFirstChild(); c != null; c = c.getNext()) {
            if (c instanceof org.commonmark.node.Text t) {
                sb.append(t.getLiteral());
            } else if (c instanceof Code code) {
                sb.append(code.getLiteral());
            } else if (!(c instanceof Image)) {
                sb.append(linkText(c));
            }
        }
        return sb.toString();
    }

    /**
     * What a printed link shows in parentheses after its text so the destination survives on paper, or null
     * when nothing should be added: the link stays inside the document ({@code #anchor}) or is a relative
     * file, its text already is the address (an autolink, or {@code [example.org](https://example.org/)}),
     * or it has no text at all (a linked badge image). {@code mailto:} is shown as the bare address.
     * Pure; unit-tested.
     */
    static @Nullable String printedLinkTarget(String destination, String text) {
        if (destination == null || text == null || text.isBlank()) {
            return null;
        }
        String dest = destination.strip();
        String lower = dest.toLowerCase(Locale.ROOT);
        String shown;
        if (lower.startsWith("mailto:")) {
            shown = dest.substring("mailto:".length());
        } else if (lower.startsWith("http://") || lower.startsWith("https://")) {
            shown = dest;
        } else {
            return null;
        }
        return shown.isBlank() || bareAddress(shown).equalsIgnoreCase(bareAddress(text)) ? null : shown;
    }

    /** An address without its scheme and trailing slash, for telling "the text is the URL" apart. */
    private static String bareAddress(String s) {
        String t = s.strip().replaceFirst("(?i)^(https?://|mailto:)", "");
        return t.endsWith("/") ? t.substring(0, t.length() - 1) : t;
    }

    /**
     * Adds a run of text. Inside {@code <kbd>} it is a key cap, inside {@code <code>}/{@code <samp>} an inline
     * code pill ({@link InlineHtml}); otherwise plain styled text.
     */
    private static void emitText(String literal, TextFlow flow, List<String> styles, RenderContext ctx) {
        if (literal.isEmpty()) {
            return;
        }
        if (styles.contains("md-kbd")) {
            Label key = inlineCode(literal);
            key.getStyleClass().add("md-kbd");
            flow.getChildren().add(key);
        } else if (styles.contains("md-html-code")) {
            addInlineCode(flow, literal, ctx);
        } else {
            flow.getChildren().add(styledText(literal, styles));
        }
    }

    private static Text styledText(@Nullable String s, List<String> styles) {
        Text t = new Text(s);
        t.getStyleClass().add("md-text");
        t.getStyleClass().addAll(styles);
        return t;
    }

    /**
     * Makes the nodes of {@code flow} from {@code from} on one link to {@code dest}: a tooltip (the link's
     * title, then where it goes), and — when the surface follows links — a hand cursor, a primary-button
     * click, and keyboard focus with Enter/Space, named as a hyperlink for assistive technology. The
     * destination is also left on each node ({@link #LINK_KEY}) for "Copy Link Address".
     */
    private static void wireLink(TextFlow flow, int from, String dest, @Nullable String title, RenderContext ctx) {
        wireLinkSaying(flow, from, dest, dest == null ? null : linkTooltip(title, dest), ctx);
    }

    /** {@link #wireLink} with the tooltip (and accessible) text given, for a link whose address is not what a
     *  reader should be shown (a wiki link's). */
    private static void wireLinkSaying(TextFlow flow, int from, String dest, @Nullable String says, RenderContext ctx) {
        if (dest == null || dest.isBlank()) {
            return;
        }
        Tooltip tip = ControlNames.tooltip(says);
        Consumer<String> onLinkClick = ctx.onLinkClick();
        boolean first = true;
        for (int i = from; i < flow.getChildren().size(); i++) {
            Node child = flow.getChildren().get(i);
            Tooltip.install(child, tip);
            child.getProperties().put(LINK_KEY, dest);
            if (onLinkClick == null) {
                continue; // print / popups: shown as a link, not followed
            }
            child.setCursor(Cursor.HAND);
            child.setOnMouseClicked(e -> {
                if (followsLink(e.getButton(), e.isStillSincePress())) {
                    onLinkClick.accept(dest);
                }
            });
            if (first && !ctx.popup()) { // a popup's links are clicked, never focused (renderPopup)
                // One Tab stop per link, on its first run.
                child.setFocusTraversable(true);
                child.setAccessibleRole(AccessibleRole.HYPERLINK);
                child.setAccessibleText(says);
                child.setOnKeyPressed(e -> {
                    if (e.getCode() == KeyCode.ENTER || e.getCode() == KeyCode.SPACE) {
                        onLinkClick.accept(dest);
                        e.consume();
                    }
                });
                first = false;
            }
        }
    }

    /** The value of property {@code key} on {@code from} or its nearest ancestor that has one, else null —
     *  what the pointer is on ({@link #LINK_KEY}, {@link #CODE_KEY}) when the preview menu opens. */
    public static @Nullable String property(@Nullable Node from, String key) {
        for (Node n = from; n != null; n = n.getParent()) {
            if (n.hasProperties() && n.getProperties().get(key) instanceof String value) {
                return value;
            }
        }
        return null;
    }

    /** Puts {@code text} on the system clipboard as plain text (nothing when null). FX thread. */
    public static void copyToClipboard(@Nullable String text) {
        if (text != null) {
            ClipboardContent content = new ClipboardContent();
            content.putString(text);
            Clipboard.getSystemClipboard().setContent(content);
        }
    }

    /** A link is followed by a plain primary click only: not by the secondary button (that opens the menu,
     *  it must not also open the browser) and not by the release that ends a drag. Pure. */
    static boolean followsLink(MouseButton button, boolean stillSincePress) {
        return button == MouseButton.PRIMARY && stillSincePress;
    }

    /** A link's tooltip: its title when it has one, then its destination. Pure. */
    static String linkTooltip(@Nullable String title, String dest) {
        return title == null || title.isBlank() ? dest : title.strip() + "\n" + dest;
    }

    private static Node imageNode(Image img, RenderContext ctx) {
        return imageNode(img.getDestination(), imageAlt(img), img.getTitle(), -1, ctx);
    }

    /** An {@code <img src alt title width>} of the HTML subset: the same loader and {@link ImagePolicy}. */
    private static Node htmlImage(MarkdownHtml.Tag tag, RenderContext ctx) {
        return imageNode(
                tag.attr("src"),
                tag.attr("alt") == null ? "" : tag.attr("alt"),
                tag.attr("title"),
                MarkdownHtml.pixels(tag.attr("width")),
                ctx);
    }

    /**
     * An image at {@code dest}, {@code width} px wide when the author said so (HTML {@code width}), else at its
     * own size up to the column. One that cannot be shown — blocked by the policy, missing, unreachable, not
     * an image — is replaced by a placeholder naming its alt text, so a wrong path is visible as such.
     */
    private static Node imageNode(
            @Nullable String dest, String alt, @Nullable String title, double width, RenderContext ctx) {
        String url = resolveUrl(dest, ctx.baseDir());
        if (url == null) {
            return inlineCode(imagePlaceholder(alt, null));
        }
        boolean granted = ctx.images() == ImagePolicy.DOCUMENT
                && ctx.live() != null
                && ctx.live().loadsRemote(url);
        if (!ctx.images().allows(url) && !granted) {
            return inlineCode(imagePlaceholder(alt, dest)); // shown, never fetched
        }
        if (textOnly) {
            return new Region();
        }
        ImageView view = new ImageView();
        view.getStyleClass().add("md-image");
        view.setPreserveRatio(true);
        double cap = maxImageWidth(ctx);
        double max = width > 0 ? Math.min(width, cap) : cap;
        if (ctx.assets() != null) {
            // Print: the image was loaded beforehand, so its size is final when the page is measured. One
            // that did not load prints as its alt text — on paper an empty slot says nothing at all.
            PreviewImageLoader.Loaded loaded = ctx.assets().image(url);
            if (loaded == null) {
                return inlineCode(imagePlaceholder(alt, null));
            }
            view.setImage(loaded.image());
            view.setFitWidth(width > 0 ? max : Math.min(loaded.logicalWidth(), max));
            return view;
        }
        // Loads off the FX thread and rasterizes SVG (e.g. badges) that JavaFX's own decoder can't read;
        // sizes the view to the image's logical width, capped to the pane.
        StackPane slot = new StackPane(view);
        slot.getStyleClass().add("md-image-slot");
        slot.setAlignment(Pos.BOTTOM_LEFT);
        slot.setMaxSize(Region.USE_PREF_SIZE, Region.USE_PREF_SIZE);
        PreviewImageLoader.loadInto(view, url, max, width > 0, () -> {
            Label missing = inlineCode(imagePlaceholder(alt, null));
            missing.getStyleClass().add("md-image-missing");
            LazyTooltip.install(missing, () -> dest);
            slot.getChildren().setAll(missing);
        });
        String tip = title != null && !title.isBlank() ? title : alt;
        if (tip != null && !tip.isBlank()) {
            LazyTooltip.install(view, () -> tip);
            view.setAccessibleText(tip);
        }
        return enlargeable(slot, ctx);
    }

    /** Longest URL tail shown in a blocked-image placeholder (a query string can be kilobytes). */
    private static final int PLACEHOLDER_URL_MAX = 96;

    /** The text shown in place of an image that is not loaded: {@code [image: alt]}, followed by the URL when
     *  the image was <em>blocked</em> by the {@link ImagePolicy} (so the reader sees what was asked for). Pure. */
    static String imagePlaceholder(String alt, @Nullable String blockedUrl) {
        String label = alt == null || alt.isBlank()
                ? Messages.tr("markdown.preview.image")
                : Messages.tr("markdown.preview.imageAlt", alt.strip());
        if (blockedUrl == null || blockedUrl.isBlank()) {
            return label;
        }
        String url = blockedUrl.strip();
        return label + " " + (url.length() > PLACEHOLDER_URL_MAX ? url.substring(0, PLACEHOLDER_URL_MAX) + "…" : url);
    }

    /** The alt text of an image: all the text inside its brackets, whatever inline markup wraps it. */
    private static String imageAlt(Image img) {
        return linkText(img);
    }

    /** A {@code /path} image destination written beside the document in {@code baseDir}. */
    private record Rooted(Path baseDir, String path) {}

    /**
     * Where a {@code /path} image is: from the filesystem root when it is there, else the nearest folder above the
     * document that holds it. Looked at off the FX thread as the preview plans its blocks, answered from memory as an
     * image node is built (PERF-01, Pauta 6.2.0). Null when nowhere: the path from the document's folder is kept.
     */
    private static final Looked<Rooted, Path> ROOTED = new Looked<>("MarkdownRenderer.resolveUrl", rooted -> {
        Path target = rooted.baseDir().resolve(rooted.path()).normalize();
        if (Files.exists(target)) {
            return target;
        }
        String rel = rooted.path().replaceFirst("^/+", "");
        for (Path dir = rooted.baseDir(); dir != null && !rel.isEmpty(); dir = dir.getParent()) {
            Path candidate = dir.resolve(rel).normalize();
            if (Files.isRegularFile(candidate)) {
                return candidate;
            }
        }
        return null;
    });

    /**
     * The URL an image destination is loaded from: an {@code http(s)}/{@code file}/{@code data} URL as it is,
     * anything else as a path beside the document. A path is written for the web, so its {@code %20} escapes
     * are decoded and a {@code ?query} or {@code #fragment} dropped ({@code img/a.png?raw=true}); one that
     * starts with {@code /} and names nothing from the filesystem root is looked up from the folders above
     * the document, nearest first — the repository-root convention of a README. Null when there is nothing to
     * resolve against.
     */
    static @Nullable String resolveUrl(@Nullable String dest, @Nullable Path baseDir) {
        if (dest == null || dest.isBlank()) {
            return null;
        }
        if (dest.matches("(?i)^(https?|file|data):.*")) {
            return dest;
        }
        if (baseDir == null) {
            return null;
        }
        try {
            String path = localPath(dest);
            if (path.isEmpty()) {
                return null;
            }
            Path target = baseDir.resolve(path).normalize();
            if (path.startsWith("/") && baseDir.getFileSystem() == FileSystems.getDefault()) {
                Rooted key = new Rooted(baseDir.toAbsolutePath(), path);
                if (Platform.isFxApplicationThread() && !ROOTED.knows(key)) {
                    // Never looked up the folders on the FX thread (PERF-01, Pauta 6.2.0): a note's hover asks
                    // here; it shows the path as written, and the next render finds the looked-up one.
                    Thread.ofVirtual().name("markdown-rooted-look").start(() -> ROOTED.lookAgain(key));
                } else {
                    Path found = ROOTED.get(key);
                    target = found != null ? found : target;
                }
            }
            return target.toUri().toString();
        } catch (RuntimeException e) {
            return null;
        }
    }

    /** A relative image destination as a filesystem path: query and fragment cut, {@code %XX} decoded as
     *  UTF-8 (a malformed escape, and a {@code +}, are kept as written). Pure. */
    static String localPath(String dest) {
        String s = dest.strip();
        int cut = -1;
        for (int i = 0; i < s.length(); i++) {
            if (s.charAt(i) == '?' || s.charAt(i) == '#') {
                cut = i;
                break;
            }
        }
        if (cut >= 0) {
            s = s.substring(0, cut);
        }
        if (s.indexOf('%') < 0) {
            return s;
        }
        ByteArrayOutputStream out = new ByteArrayOutputStream(s.length());
        byte[] bytes = s.getBytes(StandardCharsets.UTF_8);
        for (int i = 0; i < bytes.length; i++) {
            int hi = i + 2 < bytes.length ? Character.digit(bytes[i + 1], 16) : -1;
            int lo = i + 2 < bytes.length ? Character.digit(bytes[i + 2], 16) : -1;
            if (bytes[i] == '%' && hi >= 0 && lo >= 0) {
                out.write(hi * 16 + lo);
                i += 2;
            } else {
                out.write(bytes[i]);
            }
        }
        return out.toString(StandardCharsets.UTF_8);
    }

    private static @Nullable TaskListItemMarker firstTaskMarker(org.commonmark.node.Node listItem) {
        // commonmark-java inserts the marker as the list item's first child (a sibling of the paragraph).
        if (listItem.getFirstChild() instanceof TaskListItemMarker m) {
            return m;
        }
        return null;
    }

    private static List<String> with(List<String> base, String extra) {
        List<String> out = new ArrayList<>(base);
        out.add(extra);
        return out;
    }

    static String stripTrailingNewline(String s) {
        if (s == null) {
            return "";
        }
        int end = s.length();
        while (end > 0 && (s.charAt(end - 1) == '\n' || s.charAt(end - 1) == '\r')) {
            end--;
        }
        return s.substring(0, end);
    }
}

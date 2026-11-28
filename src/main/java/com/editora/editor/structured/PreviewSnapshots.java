package com.editora.editor.structured;

import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;
import java.io.ByteArrayOutputStream;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.logging.Level;
import java.util.logging.Logger;
import javax.imageio.ImageIO;

import javafx.application.Platform;
import javafx.geometry.Bounds;
import javafx.geometry.Insets;
import javafx.scene.Group;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.SnapshotParameters;
import javafx.scene.image.PixelFormat;
import javafx.scene.image.WritableImage;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.text.Text;
import javafx.scene.text.TextFlow;
import javafx.scene.transform.Transform;

import com.editora.cron.Crontab;
import com.editora.dockerfile.Dockerfile;
import com.editora.editor.EditorBuffer;
import com.editora.editor.UiZoom;
import com.editora.fstab.Fstab;
import com.editora.fstab.FstabEntry;
import com.editora.ghactions.Workflow;
import com.editora.markwhen.MarkwhenParser;
import com.editora.markwhen.Timeline;
import com.editora.maven.PomSummary;
import com.editora.perf.BlockingSites;
import com.editora.perf.OffFx;
import com.editora.sshconfig.SshConfig;
import com.editora.structured.StructuredNode;
import com.editora.structured.StructuredParser;
import com.editora.structured.XmlNode;
import com.editora.structured.XmlParser;
import com.editora.systemd.SystemdUnit;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * Preview → print/PDF snapshots (Markwhen / JSON-YAML-TOML / XML / the summary previews): the whole
 * tree/timeline — not just the visible viewport — rendered off-screen, always light, as PNG images that
 * know their density and where they may be cut ({@link Chunk}). The code behind
 * {@link EditorBuffer#snapshotPreviewChunks}; it lives here to keep that file under its size cap.
 *
 * <p>Laying out and snapshotting need the FX thread, so the work is cut up to keep the window alive: a row
 * list is taken one {@linkplain #ROWS_PER_CHUNK chunk} per runnable, and every image is PNG-encoded on a
 * worker thread; the next chunk starts only when the last one is encoded, so at most one chunk's raw pixels
 * exist at a time.
 */
public final class PreviewSnapshots {

    /**
     * Image pixels per logical pixel. 2× is 144 dpi at one logical pixel per point (the 1100 px previews,
     * fitted to a page, come out near 300 dpi). 3× would be sharper still but costs 2.25× the pixels at
     * every step, and the row cap makes that the limit: {@link #MAX_PRINT_ROWS} rows of a typical tree are
     * about 450 × 88,000 logical pixels — 160 million pixels at 2×, 360 million at 3× — to snapshot on the FX
     * thread, encode, decode again and draw.
     */
    public static final double SCALE = 2.0;

    /** Max rows captured for a tree (the parser already caps nodes at 50k; this bounds the image size). */
    static final int MAX_PRINT_ROWS = 4000;

    /**
     * Rows per snapshot chunk — each chunk is one bounded image (about 4,400 px tall at 2×), so a big tree
     * can't build a giant texture, and one chunk is a short stay on the FX thread.
     */
    static final int ROWS_PER_CHUNK = 100;

    /** Fixed width the Markwhen timeline and the summary previews are re-laid-out to for their snapshot. */
    static final double EXPORT_WIDTH = 1100;

    /** Width of the OpenAPI docs snapshot: running text, so narrower than the diagram-like previews. */
    public static final double DOCS_WIDTH = 760;

    /** A single (non-chunked) preview drops below {@link #SCALE} — never below 1× — past this many pixels. */
    static final long MAX_SINGLE_PIXELS = 24_000_000;

    private static final Logger LOG = Logger.getLogger(PreviewSnapshots.class.getName());

    private static final ExecutorService ENCODER = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "preview-snapshot");
        t.setDaemon(true);
        return t;
    });

    private PreviewSnapshots() {}

    /**
     * One snapshot: a PNG at {@code scale} image pixels per logical pixel, the pixel rows it may be cut at
     * ({@code cuts}, null when it has no rows), and whether it {@code continues} the chunk before it. The
     * print and PDF side turns it into its own page image — this package does not depend on that one.
     */
    public record Chunk(byte[] png, double scale, int[] cuts, boolean continues) {}

    /**
     * The images of one preview, top to bottom. For a tree, {@code shownRows} of its {@code totalRows} rows
     * were captured (both 0 for a preview that is not a row list).
     */
    public record Result(List<Chunk> images, int shownRows, int totalRows) {
        /** The tree was longer than the row cap: the output ends with a line saying so. */
        public boolean truncated() {
            return shownRows < totalRows;
        }
    }

    /** What a buffer's preview is, for a snapshot: one laid-out node, or a list of rows to chunk. */
    private record Plan(
            @Nullable Node single,
            @Nullable List<Node> rows,
            int totalRows,
            @Nullable String treeClass) {
        static Plan of(VBox box) {
            box.getStyleClass().add("markdown-preview");
            return new Plan(box, null, 0, null);
        }
    }

    /**
     * Snapshots {@code b}'s preview and hands {@code done} the result — or {@code null} for a buffer whose
     * preview isn't snapshot-based (Markdown/CSV/Mermaid/diagram export semantically / via their CLI
     * instead), does not parse, or failed to render. Call on the FX thread; {@code progress} (chunks done,
     * chunks in all) and {@code done} are called on it too, {@code done} always later than this call.
     */
    public static void capture(
            EditorBuffer b, String lightUa, BiConsumer<Integer, Integer> progress, Consumer<Result> done) {
        Request request;
        Scene scene;
        try {
            request = request(b);
            scene = request == null ? null : scene(b, lightUa);
        } catch (RuntimeException e) {
            LOG.log(Level.WARNING, "preview snapshot failed", e);
            request = null;
            scene = null;
        }
        if (request == null || scene == null) {
            Platform.runLater(() -> done.accept(null));
            return;
        }
        // The text is parsed off the FX thread (PERF-01, Pauta 6.2.0): a document of the user's size, and a pom's
        // parents and imported BOMs read from the disk. The nodes are built and shot on the FX thread.
        Request asked = request;
        Scene sc = scene;
        OffFx.then("preview-snapshot-parse", () -> parse(asked), parsed -> {
            Plan plan;
            try {
                plan = parsed.ok() ? build(asked, parsed.value()) : null;
            } catch (RuntimeException e) {
                LOG.log(Level.WARNING, "preview snapshot failed", e);
                plan = null;
            }
            shootPlan(plan, sc, progress, done);
        });
    }

    private static void shootPlan(
            @Nullable Plan plan, Scene scene, BiConsumer<Integer, Integer> progress, Consumer<Result> done) {
        if (plan == null) {
            Platform.runLater(() -> done.accept(null));
        } else if (plan.single() instanceof Node node) {
            step(done, () -> {
                Shot shot = shoot(scene, node, true);
                encode(shot, done, (s, png) -> {
                    progress.accept(1, 1);
                    Chunk image = new Chunk(png, s.scale(), s.cuts(), false);
                    done.accept(new Result(List.of(image), 0, 0));
                });
            });
        } else if (plan.rows() instanceof List<Node> rows) {
            new RowCapture(plan, rows, scene, progress, done).next();
        } else {
            Platform.runLater(() -> done.accept(null));
        }
    }

    /** What kind of preview a buffer has, for a snapshot. */
    private enum Kind {
        GITHUB_ACTIONS,
        STRUCTURED,
        POM,
        XML,
        CRONTAB,
        FSTAB,
        SYSTEMD,
        SSH_CONFIG,
        DOCKERFILE,
        MARKWHEN
    }

    /** What the FX thread hands the parse: the buffer's text and what its preview shows. Memory only. */
    private record Request(
            Kind kind,
            String text,
            java.nio.file.@Nullable Path path,
            StructuredParser.@Nullable Format format,
            boolean apiDocs,
            boolean calendar) {}

    private static @Nullable Request request(EditorBuffer b) {
        Kind kind = b.hasGithubActionsPreview()
                ? Kind.GITHUB_ACTIONS
                : b.isStructured()
                        ? Kind.STRUCTURED
                        : b.hasPomPreview()
                                ? Kind.POM
                                : b.isXml()
                                        ? Kind.XML
                                        : b.isCrontab()
                                                ? Kind.CRONTAB
                                                : b.isFstab()
                                                        ? Kind.FSTAB
                                                        : b.isSystemd()
                                                                ? Kind.SYSTEMD
                                                                : b.isSshConfig()
                                                                        ? Kind.SSH_CONFIG
                                                                        : b.isDockerfile()
                                                                                ? Kind.DOCKERFILE
                                                                                : b.isMarkwhen() ? Kind.MARKWHEN : null;
        if (kind == null) {
            return null;
        }
        return new Request(
                kind,
                b.getArea().getText(),
                b.getPath(),
                kind == Kind.STRUCTURED ? b.structuredFormat() : null,
                kind == Kind.STRUCTURED && b.showsApiDocs(),
                kind == Kind.MARKWHEN && b.getMarkwhenView() == EditorBuffer.MarkwhenView.CALENDAR);
    }

    /** The model {@code r}'s text holds. Off the FX thread: parses, and reads a pom's neighbours. */
    private static Object parse(Request r) {
        BlockingSites.enter("PreviewSnapshots.parse");
        String text = r.text();
        return switch (r.kind()) {
            case GITHUB_ACTIONS -> Workflow.parse(text);
            case STRUCTURED -> StructuredParser.parse(text, r.format());
            case POM -> PomSummary.parse(text, r.path());
            case XML -> XmlParser.parse(text);
            case CRONTAB -> Crontab.parse(text);
            case FSTAB -> Fstab.parse(text);
            case SYSTEMD -> SystemdUnit.parse(text);
            case SSH_CONFIG -> SshConfig.parse(text);
            case DOCKERFILE -> Dockerfile.parse(text);
            case MARKWHEN -> MarkwhenParser.parse(text);
        };
    }

    /** The nodes to shoot for {@code model}. FX thread. */
    private static @Nullable Plan build(Request r, @Nullable Object model) {
        if (model == null) {
            return null;
        }
        switch (r.kind()) {
            case GITHUB_ACTIONS -> {
                return Plan.of(GithubActionsPreview.content((Workflow) model, EXPORT_WIDTH));
            }
            case STRUCTURED -> {
                StructuredParser.Parsed p = (StructuredParser.Parsed) model;
                StructuredNode root = p.root();
                if (root == null || !p.ok()) {
                    return null;
                }
                if (p.isOpenApi() && r.apiDocs()) { // what the preview shows: the docs, not the tree behind them
                    VBox docs = OpenApiDoc.content(p.openApi());
                    docs.setPrefWidth(DOCS_WIDTH);
                    return new Plan(docs, null, 0, null);
                }
                return new Plan(
                        null,
                        StructuredTree.printableRows(root, MAX_PRINT_ROWS),
                        StructuredTree.rowCount(root),
                        "structured-tree");
            }
            case POM -> {
                return Plan.of(PomPreview.content((PomSummary) model, EXPORT_WIDTH));
            }
            case XML -> {
                XmlParser.Parsed p = (XmlParser.Parsed) model;
                return p.ok() && p.root() instanceof XmlNode root
                        ? new Plan(
                                null, XmlTree.printableRows(root, MAX_PRINT_ROWS), XmlTree.rowCount(root), "xml-tree")
                        : null;
            }
            case CRONTAB -> {
                return Plan.of(CrontabPreview.content((Crontab) model, LocalDateTime.now(), EXPORT_WIDTH));
            }
            case FSTAB -> {
                @SuppressWarnings("unchecked")
                List<FstabEntry> entries = (List<FstabEntry>) model;
                return Plan.of(FstabPreview.content(entries, EXPORT_WIDTH));
            }
            case SYSTEMD -> {
                return Plan.of(SystemdPreview.content((SystemdUnit) model, LocalDateTime.now(), EXPORT_WIDTH));
            }
            case SSH_CONFIG -> {
                @SuppressWarnings("unchecked")
                List<SshConfig.Block> blocks = (List<SshConfig.Block>) model;
                return Plan.of(SshConfigPreview.content(blocks, EXPORT_WIDTH));
            }
            case DOCKERFILE -> {
                return Plan.of(DockerfilePreview.content((Dockerfile) model, EXPORT_WIDTH));
            }
            case MARKWHEN -> {
                Timeline timeline = (Timeline) model;
                Node node = r.calendar()
                        ? MarkwhenCalendar.build(timeline, 1.0, EXPORT_WIDTH)
                        : MarkwhenTimeline.build(timeline, 1.0, EXPORT_WIDTH);
                return Plan.of(new VBox(node));
            }
        }
        return null;
    }

    /**
     * The throwaway off-screen scene the snapshots are laid out in, carrying the buffer's app/syntax
     * stylesheets so the token CSS resolves. Its user-agent stylesheet is forced to {@code lightUa} (Primer
     * Light) when given, so the {@code -color-*}-based tree/timeline colors resolve to an ink-friendly light
     * palette regardless of the app theme (a snapshot PDF/print is always light, like the native-vector
     * exporters); a null falls back to the inherited/global UA (e.g. in a headless test).
     */
    private static Scene scene(EditorBuffer b, String lightUa) {
        Scene sc = new Scene(new Group());
        Scene live = b.getNode().getScene();
        if (live != null) {
            // The 100% sheets: a snapshot is for print or export, laid out at the sizes the page was measured at.
            sc.getStylesheets().setAll(UiZoom.bases(live.getStylesheets()));
        }
        if (lightUa != null) {
            sc.setUserAgentStylesheet(lightUa);
        } else if (live != null && live.getUserAgentStylesheet() != null) {
            sc.setUserAgentStylesheet(live.getUserAgentStylesheet());
        }
        return sc;
    }

    /** A snapshot's pixels (in {@code image}'s own array), its density and its row boundaries. */
    private record Shot(BufferedImage image, double scale, int[] cuts) {}

    /**
     * Lays {@code node} out in {@code scene} at its preferred size and snapshots it on white at
     * {@link #SCALE} ({@code mayReduce}: less for a very large single preview). The pixels are read straight
     * into a {@code BufferedImage} — one bulk copy — which is what the encoder thread compresses. FX thread.
     */
    private static @Nullable Shot shoot(Scene scene, Node node, boolean mayReduce) {
        Group holder = (Group) scene.getRoot();
        holder.getChildren().setAll(node);
        holder.applyCss();
        holder.layout();
        Bounds bounds = node.getLayoutBounds();
        double scale = SCALE;
        double pixels = bounds.getWidth() * bounds.getHeight() * scale * scale;
        if (mayReduce && pixels > MAX_SINGLE_PIXELS) {
            scale = Math.max(1.0, scale * Math.sqrt(MAX_SINGLE_PIXELS / pixels));
        }
        SnapshotParameters sp = new SnapshotParameters();
        sp.setFill(Color.WHITE); // backstop behind any transparent margins
        sp.setTransform(Transform.scale(scale, scale));
        WritableImage img = node.snapshot(sp, null);
        int[] cuts = rowCuts(node, scale, img == null ? 0 : (int) img.getHeight());
        holder.getChildren().clear();
        if (img == null || img.getWidth() < 1 || img.getHeight() < 1) {
            return null;
        }
        int w = (int) img.getWidth();
        int h = (int) img.getHeight();
        BufferedImage buf = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB); // opaque: the fill is white
        int[] data = ((DataBufferInt) buf.getRaster().getDataBuffer()).getData();
        img.getPixelReader().getPixels(0, 0, w, h, PixelFormat.getIntArgbInstance(), data, 0, w);
        return new Shot(buf, scale, cuts);
    }

    /**
     * The pixel rows of {@code node}'s snapshot at which it may be cut without splitting content: the gaps
     * between the children of a {@code VBox}, and of the {@code VBox}es stacked directly inside it (those
     * span its width, so a cut between their children crosses nothing else). Empty for any other node.
     */
    private static int[] rowCuts(Node node, double scale, int pixelHeight) {
        TreeSet<Integer> cuts = new TreeSet<>();
        if (node instanceof VBox box) {
            collectCuts(box, box, scale, pixelHeight, cuts);
        }
        return cuts.stream().mapToInt(Integer::intValue).toArray();
    }

    private static void collectCuts(VBox root, VBox box, double scale, int pixelHeight, Set<Integer> cuts) {
        double top = root.getLayoutBounds().getMinY();
        Node previous = null;
        for (Node child : box.getChildren()) {
            if (!child.isManaged() || !child.isVisible()) {
                continue;
            }
            if (previous != null) {
                double above = root.sceneToLocal(previous.localToScene(previous.getBoundsInLocal()))
                        .getMaxY();
                double below = root.sceneToLocal(child.localToScene(child.getBoundsInLocal()))
                        .getMinY();
                int cut = (int) Math.round(((above + below) / 2 - top) * scale);
                if (cut > 0 && cut < pixelHeight) {
                    cuts.add(cut);
                }
            }
            if (child instanceof VBox nested) {
                collectCuts(root, nested, scale, pixelHeight, cuts);
            }
            previous = child;
        }
    }

    /** Runs one FX-thread stage later (so the caller returns first); a failure ends the capture with null. */
    private static void step(Consumer<Result> done, Runnable stage) {
        Platform.runLater(() -> {
            try {
                stage.run();
            } catch (RuntimeException | OutOfMemoryError e) {
                LOG.log(Level.WARNING, "preview snapshot failed", e);
                done.accept(null);
            }
        });
    }

    /** PNG-encodes {@code shot} on the worker thread and continues with {@code then} on the FX thread. */
    private static void encode(@Nullable Shot shot, Consumer<Result> done, BiConsumer<Shot, byte[]> then) {
        if (shot == null) {
            done.accept(null);
            return;
        }
        ENCODER.submit(() -> {
            byte[] png = null;
            try {
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                if (ImageIO.write(shot.image(), "png", out)) {
                    png = out.toByteArray();
                }
            } catch (Throwable e) { // Throwable: an Error on a submit()'d task is otherwise swallowed
                LOG.log(Level.WARNING, "preview snapshot encoding failed", e);
            }
            byte[] encoded = png;
            Platform.runLater(() -> {
                if (encoded == null) {
                    done.accept(null);
                } else {
                    then.accept(shot, encoded);
                }
            });
        });
    }

    /** One row list being captured chunk by chunk; FX thread only. */
    private static final class RowCapture {
        private final Plan plan;
        private final List<Node> rows;
        private final Scene scene;
        private final BiConsumer<Integer, Integer> progress;
        private final Consumer<Result> done;
        private final List<Chunk> images = new ArrayList<>();
        private final int shown;
        private final int chunks;
        private int at;

        RowCapture(
                Plan plan, List<Node> rows, Scene scene, BiConsumer<Integer, Integer> progress, Consumer<Result> done) {
            this.plan = plan;
            this.rows = rows;
            this.scene = scene;
            this.progress = progress;
            this.done = done;
            this.shown = Math.min(rows.size(), MAX_PRINT_ROWS);
            this.chunks = Math.max(1, (shown + ROWS_PER_CHUNK - 1) / ROWS_PER_CHUNK);
        }

        void next() {
            step(done, () -> {
                int end = Math.min(at + ROWS_PER_CHUNK, shown);
                VBox chunk = new VBox();
                chunk.getStyleClass().add(plan.treeClass());
                chunk.setFillWidth(false);
                // The 6 px frame of the whole list: its top on the first chunk, its bottom on the last.
                chunk.setPadding(new Insets(at == 0 ? 6 : 0, 6, end >= shown ? 6 : 0, 6));
                chunk.getChildren().addAll(rows.subList(at, end));
                if (end >= shown && shown < plan.totalRows()) {
                    chunk.getChildren().add(truncationRow(shown, plan.totalRows()));
                }
                boolean first = at == 0;
                Shot shot = shoot(scene, chunk, false);
                chunk.getChildren().clear(); // the rows are done with: let them go chunk by chunk
                encode(shot, done, (s, png) -> {
                    images.add(new Chunk(png, s.scale(), s.cuts(), !first));
                    at = end;
                    progress.accept(images.size(), chunks);
                    if (at < shown) {
                        next();
                    } else {
                        done.accept(new Result(List.copyOf(images), shown, plan.totalRows()));
                    }
                });
            });
        }
    }

    /** The last line of a capped tree: says in the output itself that rows are missing. */
    private static Node truncationRow(int shown, int total) {
        Text note = new Text(tr("preview.snapshot.truncated", shown, total));
        note.getStyleClass().add("structured-punct");
        TextFlow row = new TextFlow(note);
        row.getStyleClass().add("structured-row");
        row.setPadding(new Insets(8, 0, 0, 0));
        return row;
    }
}

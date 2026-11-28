package com.editora.editor.markdown;

import java.awt.Component;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.InetAddress;
import java.net.Proxy;
import java.net.ProxySelector;
import java.net.URI;
import java.net.URLConnection;
import java.net.URLDecoder;
import java.net.UnknownHostException;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.logging.Level;
import java.util.logging.Logger;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;

import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.image.PixelFormat;
import javafx.scene.image.PixelReader;
import javafx.scene.image.WritableImage;

import com.editora.perf.BlockingSites;
import com.github.weisj.jsvg.SVGDocument;
import com.github.weisj.jsvg.parser.LoaderContext;
import com.github.weisj.jsvg.parser.SVGLoader;
import com.github.weisj.jsvg.view.ViewBox;
import org.jspecify.annotations.Nullable;

/**
 * Loads images for the Markdown preview off the FX thread, adding support JavaFX's own decoder lacks:
 * <b>SVG</b> (e.g. shields.io / GitHub badge images, which are served as {@code image/svg+xml}). It
 * fetches the bytes (http(s)/file/data URLs), rasterizes SVG via {@link SVGLoader JSVG} and decodes
 * everything else with JavaFX, then applies the result on the FX thread. Results are cached per URL,
 * and recent failures are remembered briefly so a re-render doesn't hammer an unreachable host.
 *
 * <p>Off the hot paths: all network/parse/raster work runs on a small daemon pool; only the final
 * {@code setImage} touches the FX thread.
 */
public final class PreviewImageLoader {

    private static final int TIMEOUT_MS = 6000;
    /** Don't re-attempt a failed URL for this long (lets an offline → online retry eventually succeed). */
    private static final long FAILURE_TTL_MS = 60_000;
    /** SVGs render at this device scale for crispness, then display at their logical size. */
    private static final double RASTER_SCALE = 2.0;
    /** Cap on the bytes of one image, from any source — a preview image is content of any size, and an
     *  endless response (or {@code /dev/zero} behind a link) must not be read into the heap. */
    static final int MAX_IMAGE_BYTES = 32 * 1024 * 1024;
    /** Cap on an SVG's raster, in pixels (16 MP ≈ 64 MB of ARGB): {@code width="100000" height="100000"} in a
     *  200-byte file would otherwise ask for a 160 GB bitmap. Larger documents are scaled down to fit. */
    static final long MAX_RASTER_PIXELS = 16L * 1024 * 1024;
    /** Cap on either side of that raster, so a sliver ({@code width="1e9" height="0.001"}) is bounded too. */
    static final int MAX_RASTER_SIDE = 16_384;

    /**
     * Strong reference to JSVG's logger. Badges often embed a logo as a nested SVG {@code <image>}, which
     * JSVG can't decode-in-decode; it logs a WARNING (with a stack trace) per occurrence. The badge itself
     * still renders, so we quiet that noise to SEVERE. The field must be {@code static final} (not a bare
     * {@code Logger.getLogger(...)} call): {@code java.util.logging} holds only a <em>weak</em> reference to
     * a logger, so without a strong ref of our own the logger is eventually GC'd, the SEVERE level is lost,
     * and the warning leaks back through at the inherited level. (Mirrors {@code App.TM4E_LOG}/{@code LSP4J_LOG}.)
     */
    private static final Logger JSVG_LOG = Logger.getLogger("com.github.weisj.jsvg");

    static {
        JSVG_LOG.setLevel(Level.SEVERE);
    }

    /** Cap on cached decoded images. Each holds a GPU texture, so the cache is bounded (LRU) instead
     *  of growing unbounded as more Markdown files with images/badges are previewed. Entry count is only
     *  half the bound — see {@link ImageCacheBudget} for the byte cap that backs it up, since a preview
     *  image is user content of any size. */
    private static final int MAX_CACHED_IMAGES = 64;

    private static final Map<String, Loaded> CACHE =
            Collections.synchronizedMap(new LinkedHashMap<String, Loaded>(32, 0.75f, true) {
                @Override
                protected boolean removeEldestEntry(Map.Entry<String, Loaded> eldest) {
                    return size() > MAX_CACHED_IMAGES;
                }
            });
    /** Most failed URLs remembered; the map only spares a retry within the failure TTL, so old ones may go. */
    static final int MAX_FAILED = 256;

    /** When each URL last failed. Bounded (LRU): it grew by one entry per broken link ever previewed. */
    private static final Map<String, Long> FAILED = failureMemory(MAX_FAILED);

    /** A synchronized, access-ordered map that forgets its least recently used entry beyond {@code max}. */
    static Map<String, Long> failureMemory(int max) {
        return Collections.synchronizedMap(new LinkedHashMap<String, Long>(32, 0.75f, true) {
            @Override
            protected boolean removeEldestEntry(Map.Entry<String, Long> eldest) {
                return size() > max;
            }
        });
    }

    private static final ExecutorService EXEC = Executors.newFixedThreadPool(3, r -> {
        Thread t = new Thread(r, "md-image-loader");
        t.setDaemon(true);
        return t;
    });

    /** A decoded image plus its logical (CSS-pixel) width, used to size the {@link ImageView}. */
    public record Loaded(Image image, double logicalWidth) {}

    private PreviewImageLoader() {}

    /** Loads {@code url} into {@code view} (cached), sizing it to its logical width capped at {@code maxWidth}. */
    static void loadInto(ImageView view, String url, double maxWidth) {
        loadInto(view, url, maxWidth, false, null);
    }

    /**
     * As {@link #loadInto(ImageView, String, double)}; with {@code exactWidth} the view is {@code maxWidth}
     * wide whatever the image's own size (an HTML {@code width}). {@code onFail} runs on the FX thread when
     * the image cannot be shown — missing, unreachable, blocked, not an image — so the caller can say so
     * instead of leaving a 0×0 view that looks like nothing was written there.
     */
    static void loadInto(ImageView view, String url, double maxWidth, boolean exactWidth, @Nullable Runnable onFail) {
        Loaded hit = CACHE.get(url);
        if (hit != null) {
            apply(view, hit, maxWidth, exactWidth);
            if (!isFileUrl(url)) {
                return;
            }
            // Whether the file was replaced since it was decoded is looked at off the FX thread (PERF-01, Pauta
            // 6.2.0): the picture it holds now replaces the one shown when it differs.
            EXEC.submit(() -> {
                if (!fileStamp(url).equals(STAMPS.getOrDefault(url, ""))) {
                    CACHE.remove(url);
                    Loaded fresh = loadAndCache(url);
                    if (fresh != null) {
                        Platform.runLater(() -> apply(view, fresh, maxWidth, exactWidth));
                    } else if (onFail != null) {
                        Platform.runLater(onFail);
                    }
                }
            });
            return;
        }
        Long failedAt = FAILED.get(url);
        boolean recentlyFailed = failedAt != null && System.currentTimeMillis() - failedAt < FAILURE_TTL_MS;
        EXEC.submit(() -> {
            // recently unreachable — don't refetch on every re-render (a local file is cheap to try again)
            if (recentlyFailed && fileStamp(url).isEmpty()) {
                if (onFail != null) {
                    Platform.runLater(onFail);
                }
                return;
            }
            Loaded loaded = loadAndCache(url);
            if (loaded != null) {
                Platform.runLater(() -> apply(view, loaded, maxWidth, exactWidth));
            } else if (onFail != null) {
                Platform.runLater(onFail);
            }
        });
    }

    private static boolean isFileUrl(String url) {
        return url.regionMatches(true, 0, "file:", 0, 5);
    }

    private static final String BASE_WIDTH = "editora.md.baseWidth";
    private static final String ZOOM = "editora.md.zoom";

    /**
     * Shows {@code view} {@code baseWidth} px wide at 100% zoom — and at the preview's zoom when it has one
     * ({@link #zoom}). An image, a formula or a diagram is not text: the preview's font size does not reach it,
     * so at 180% the prose grew and everything else stayed small.
     */
    static void fit(ImageView view, double baseWidth) {
        view.getProperties().put(BASE_WIDTH, baseWidth);
        Object zoom = view.getProperties().get(ZOOM);
        view.setFitWidth(Math.max(1, baseWidth * (zoom instanceof Double z ? z : 1.0)));
    }

    /** Sets the zoom {@code view} is shown at; applied at once when its size is known, else when it loads. */
    static void zoom(ImageView view, double zoom) {
        view.getProperties().put(ZOOM, zoom);
        if (view.getProperties().get(BASE_WIDTH) instanceof Double base) {
            view.setFitWidth(Math.max(1, base * zoom));
        }
    }

    /** Applies {@code zoom} to every image under {@code root} that is sized through {@link #fit}; a diagram
     *  host still waiting for its render is told too, and passes it on ({@link #zoomOf}). */
    static void zoomAll(Node root, double zoom) {
        if (root instanceof ImageView view) {
            zoom(view, zoom);
        } else if (root instanceof Parent parent) {
            if (parent.getStyleClass().contains("md-mermaid")) {
                parent.getProperties().put(ZOOM, zoom);
            }
            for (Node child : parent.getChildrenUnmodifiable()) {
                zoomAll(child, zoom);
            }
        }
    }

    /** The zoom recorded on {@code host} by {@link #zoomAll}, or 1. */
    static double zoomOf(Node host) {
        return host.getProperties().get(ZOOM) instanceof Double z ? z : 1.0;
    }

    /** Size and modification time of each cached {@code file:} image when it was read (see {@link #fileStamp}). */
    private static final Map<String, String> STAMPS = new ConcurrentHashMap<>();

    /**
     * What identifies the current content of the local file behind a {@code file:} URL — its size and
     * modification time — or "" for any other URL, or a file that is not there. The cache is keyed by URL, and
     * a URL says nothing about a file that was exported again: without this a changed image kept showing its
     * old picture until the app restarted. A {@code stat}, made off the FX thread (PERF-01, Pauta 6.2.0).
     */
    static String fileStamp(@Nullable String url) {
        if (url == null || !url.regionMatches(true, 0, "file:", 0, 5)) {
            return "";
        }
        try {
            Path file = Path.of(URI.create(url));
            if (file.getFileSystem() != FileSystems.getDefault()) {
                return "";
            }
            BlockingSites.enter("PreviewImageLoader.fileStamp");
            BasicFileAttributes a = Files.readAttributes(file, BasicFileAttributes.class);
            return a.size() + ":" + a.lastModifiedTime().toMillis();
        } catch (IOException | RuntimeException e) {
            return "";
        }
    }

    /** Loads {@code url} on the calling thread and records the outcome in the cache or the failure memory. */
    private static @Nullable Loaded loadAndCache(String url) {
        String stamp = fileStamp(url); // before the read: a write that lands meanwhile is then seen as a change
        Loaded loaded = load(url);
        if (loaded == null) {
            FAILED.put(url, System.currentTimeMillis());
            return null;
        }
        FAILED.remove(url);
        if (stamp.isEmpty()) {
            STAMPS.remove(url);
        } else {
            STAMPS.put(url, stamp);
            if (STAMPS.size() > 4 * MAX_CACHED_IMAGES) {
                STAMPS.keySet().retainAll(Set.copyOf(CACHE.keySet())); // forget evicted images
                STAMPS.put(url, stamp);
            }
        }
        CACHE.put(url, loaded);
        synchronized (CACHE) { // byte cap behind the count cap: one huge image is not 1/64th of a budget
            ImageCacheBudget.trim(
                    CACHE, l -> ImageCacheBudget.footprint(l.image()), ImageCacheBudget.PREVIEW_BUDGET_BYTES);
        }
        return loaded;
    }

    /**
     * Loads every one of {@code urls} and waits for them, for at most {@code timeoutMs} in total — for print,
     * which has to know each image's size before it paginates and cannot wait on a host that never answers.
     * A URL that failed, or was still loading at the deadline, is simply absent from the result. Blocks; call
     * off the FX thread.
     */
    static Map<String, Loaded> loadAll(Collection<String> urls, long timeoutMs) {
        Map<String, Loaded> out = new HashMap<>();
        List<String> pending = new ArrayList<>();
        for (String url : urls) {
            Loaded hit = CACHE.get(url);
            if (hit != null) {
                out.put(url, hit);
            } else {
                pending.add(url);
            }
        }
        if (pending.isEmpty()) {
            return out;
        }
        List<Callable<Loaded>> tasks = new ArrayList<>();
        for (String url : pending) {
            tasks.add(() -> loadAndCache(url));
        }
        try {
            List<Future<Loaded>> done = EXEC.invokeAll(tasks, Math.max(1, timeoutMs), TimeUnit.MILLISECONDS);
            for (int i = 0; i < done.size(); i++) {
                Loaded loaded = finished(done.get(i));
                if (loaded != null) {
                    out.put(pending.get(i), loaded);
                }
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        return out;
    }

    private static @Nullable Loaded finished(Future<Loaded> f) throws InterruptedException {
        try {
            return f.isCancelled() ? null : f.get();
        } catch (ExecutionException e) {
            return null;
        }
    }

    private static void apply(ImageView view, Loaded loaded, double maxWidth, boolean exactWidth) {
        view.setImage(loaded.image());
        fit(view, exactWidth ? maxWidth : Math.min(loaded.logicalWidth(), maxWidth));
    }

    private static @Nullable Loaded load(String url) {
        try {
            byte[] bytes = fetch(url);
            if (bytes == null || bytes.length == 0) {
                return null;
            }
            if (looksLikeSvg(bytes)) {
                return rasterizeSvg(bytes, url);
            }
            // A picture far wider than it can ever be shown is decoded at a bounded width: 32 MB of JPEG can be
            // a gigabyte of pixels, and the preview caps what it shows at the column anyway.
            int natural = naturalWidth(bytes);
            double decodeWidth = decodeWidth(natural);
            Image img = decodeWidth > 0
                    ? new Image(new ByteArrayInputStream(bytes), decodeWidth, 0, true, true)
                    : new Image(new ByteArrayInputStream(bytes));
            if (img.isError() || img.getWidth() <= 0) {
                return null;
            }
            return new Loaded(img, decodeWidth > 0 ? natural : img.getWidth());
        } catch (Exception | LinkageError | OutOfMemoryError e) {
            // unreachable host, malformed SVG, decode failure, or a decompression bomb whose bitmap does not
            // fit — leave the image blank (an OOM here is one failed allocation, not a wrecked heap)
            return null;
        }
    }

    /** The widest an image is kept in memory: twice the widest it is shown (HiDPI), rounded up. */
    static final int MAX_DECODE_WIDTH = 2400;

    /** The width to decode an image {@code natural} px wide at, or 0 to decode it as it is. Pure. */
    static double decodeWidth(int natural) {
        return natural > MAX_DECODE_WIDTH ? MAX_DECODE_WIDTH : 0;
    }

    /** The pixel width in an image's header, read without decoding it; 0 when the format is unknown here. */
    static int naturalWidth(byte[] bytes) {
        try (ImageInputStream in = ImageIO.createImageInputStream(new ByteArrayInputStream(bytes))) {
            Iterator<ImageReader> readers = ImageIO.getImageReaders(in);
            if (!readers.hasNext()) {
                return 0;
            }
            ImageReader reader = readers.next();
            try {
                reader.setInput(in, true, true);
                return reader.getWidth(0);
            } finally {
                reader.dispose();
            }
        } catch (IOException | RuntimeException e) {
            return 0;
        }
    }

    /** Sniffs whether {@code bytes} is SVG (XML prolog/comment then an {@code <svg} tag). Pure; unit-tested. */
    public static boolean looksLikeSvg(byte[] bytes) {
        int n = Math.min(bytes.length, 1024);
        String head = new String(bytes, 0, n, StandardCharsets.UTF_8).toLowerCase(Locale.ROOT);
        return head.contains("<svg");
    }

    /**
     * Fetches image bytes for a URL — an {@code http(s)} download (with a timeout + User-Agent) or a
     * {@code data:} URI decoded inline. For a browser-image drop; call off the FX thread.
     */
    public static byte @Nullable [] fetchBytes(String url) throws IOException {
        return fetch(url);
    }

    /**
     * Image bytes for an <b>export</b> (PDF / DOCX / ODT), or {@code null}: a {@code data:}, {@code http(s)} or
     * {@code file:} URL goes through the same guarded {@link #fetch} the preview uses (internal-address block
     * re-checked on every redirect hop, UNC refusal, byte cap); anything else is a path, resolved against
     * {@code baseDir} and read only when it is a regular file within the cap. One fetcher for every surface,
     * so an exported document cannot reach what the preview refuses. Call off the FX thread.
     */
    public static byte @Nullable [] fetchForExport(String src, @Nullable Path baseDir) {
        if (src == null || src.isBlank()) {
            return null;
        }
        String s = src.strip();
        try {
            if (isRemote(s) && !remoteImages()) {
                return null; // remote images are switched off: an export does not fetch what the preview will not
            }
            if (s.matches("(?i)^(https?|file|data):.*")) {
                return fetch(s);
            }
            if (isUncLike(s)) {
                return null; // \\host\share\x.png — an SMB connection (and a NetNTLM hash) on Windows
            }
            Path p = Path.of(s);
            if (!p.isAbsolute()) {
                if (baseDir == null) {
                    return null; // nothing to anchor a relative path to; never the process cwd
                }
                p = baseDir.resolve(p);
            }
            return readLocal(p);
        } catch (Exception | LinkageError e) {
            return null;
        }
    }

    /** True when {@code path} starts with two (or more) slashes or backslashes in any mix — a UNC path on
     *  Windows, however it was spelled ({@code //host/share}, {@code \\host\share}, {@code /\host}). Pure. */
    static boolean isUncLike(String path) {
        return path != null
                && path.length() >= 2
                && (path.charAt(0) == '/' || path.charAt(0) == '\\')
                && (path.charAt(1) == '/' || path.charAt(1) == '\\');
    }

    /** The bytes of a local regular file within {@link #MAX_IMAGE_BYTES}, else {@code null} (a directory, a
     *  device or FIFO, a missing or oversized file). */
    private static byte @Nullable [] readLocal(Path file) throws IOException {
        if (!Files.isRegularFile(file) || Files.size(file) > MAX_IMAGE_BYTES) {
            return null;
        }
        try (InputStream in = Files.newInputStream(file)) {
            return readCapped(in);
        }
    }

    /** Reads {@code in} to EOF, or returns {@code null} once it exceeds {@link #MAX_IMAGE_BYTES}. */
    static byte @Nullable [] readCapped(InputStream in) throws IOException {
        byte[] bytes = in.readNBytes(MAX_IMAGE_BYTES + 1);
        return bytes.length > MAX_IMAGE_BYTES ? null : bytes;
    }

    /**
     * Encodes a JavaFX {@code Image} to PNG bytes via headless Java2D (no {@code javafx.swing}): reads the
     * pixels through a {@code PixelReader} into an ARGB {@link BufferedImage}, then {@code ImageIO}. Returns
     * {@code null} when the image has no reader (still loading / broken). Read the pixels on the FX thread.
     */
    public static byte @Nullable [] imageToPng(Image img) {
        if (img == null || img.getPixelReader() == null) {
            return null;
        }
        int w = (int) Math.round(img.getWidth());
        int h = (int) Math.round(img.getHeight());
        if (w <= 0 || h <= 0) {
            return null;
        }
        try {
            PixelReader reader = img.getPixelReader();
            BufferedImage buf = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
            int[] row = new int[w];
            for (int y = 0; y < h; y++) {
                for (int x = 0; x < w; x++) {
                    row[x] = reader.getArgb(x, y);
                }
                buf.setRGB(0, y, w, 1, row, 0, w);
            }
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            return ImageIO.write(buf, "png", out) ? out.toByteArray() : null;
        } catch (RuntimeException | IOException e) {
            return null;
        }
    }

    /** Cap on redirect hops we'll follow (each re-checked against the SSRF guard). */
    private static final int MAX_REDIRECTS = 5;

    private static byte @Nullable [] fetch(String url) throws IOException {
        URI uri = URI.create(url);
        if (isBlockedTarget(uri)) {
            return null; // SSRF / internal-network / UNC-credential-leak guard — see isBlockedTarget
        }
        if ("data".equalsIgnoreCase(uri.getScheme())) {
            return decodeDataUri(url);
        }
        if ("file".equalsIgnoreCase(uri.getScheme())) {
            return readLocal(Path.of(uri)); // regular files only: never a directory listing or a device
        }
        // Follow redirects manually so EACH hop is re-checked: a public URL must not be able to 30x-pivot to a
        // loopback/internal target past the guard. Each hop connects to the address that passed the check
        // (PinnedHttp), not to whatever the name resolves to a moment later.
        for (int hop = 0; hop < MAX_REDIRECTS; hop++) {
            InetAddress address = publicAddress(uri);
            if (address == null) {
                return null; // SSRF / internal-network guard — see isBlockedTarget
            }
            PinnedHttp.Response response =
                    viaProxy(uri) ? proxied(uri) : PinnedHttp.get(uri, address, TIMEOUT_MS, MAX_IMAGE_BYTES);
            if (response.status() >= 300) {
                if (response.location() == null) {
                    return null;
                }
                uri = uri.resolve(response.location());
                continue;
            }
            return response.body();
        }
        return null; // too many redirects
    }

    /**
     * True when fetching {@code uri} could hit the local host / internal network (blind SSRF) or leak
     * credentials via a UNC path — so the preview image loader must refuse it.
     *
     * <p>Reachable automatically: the live Markdown/CSV preview loads every {@code ![](…)} the moment it
     * renders, and the source can be an untrusted file. Without this, {@code ![](http://169.254.169.254/…)}
     * (cloud metadata), {@code http://10.0.0.1/…} (internal hosts), or {@code file://attacker/share} (an SMB
     * NetNTLM-hash leak on Windows) fire with no consent. Only {@code data:}, a <em>local</em> {@code file:}
     * (relative markdown images resolve to {@code file:///…}), and {@code http(s)} to a public host are
     * allowed; the host classification is the pure, unit-tested {@link #isInternalAddress}.
     */
    static boolean isBlockedTarget(URI uri) {
        String scheme = uri.getScheme();
        if (scheme == null) {
            return true;
        }
        scheme = scheme.toLowerCase(Locale.ROOT);
        switch (scheme) {
            case "data" -> {
                return false;
            }
            case "file" -> {
                // A local file is fine (that's how relative markdown images load). A non-empty authority means
                // a UNC/remote path (\\host\share) — the credential-leak vector — so refuse it. So does a path
                // that itself starts with two slashes (file:////host/share, file:///%5C%5Chost/share): there is
                // no authority to catch, but Windows resolves it to the same \\host\share. An opaque
                // file:name.png has no path at all and would resolve against the process cwd.
                String path = uri.getPath();
                return uri.getRawAuthority() != null && !uri.getRawAuthority().isBlank()
                        || path == null
                        || path.isEmpty()
                        || isUncLike(path)
                        || isUncLike(path.substring(1));
            }
            case "http", "https" -> {
                String host = uri.getHost();
                if (host == null || host.isBlank()) {
                    return true;
                }
                try {
                    for (InetAddress addr : InetAddress.getAllByName(host)) {
                        if (isInternalAddress(addr)) {
                            return true; // literal internal IP, or a hostname that resolves to one
                        }
                    }
                    return false;
                } catch (UnknownHostException e) {
                    return true; // can't resolve → don't reach out
                }
            }
            default -> {
                return true; // ftp/jar/… — not an image source we serve
            }
        }
    }

    /** Whether the system sends {@code uri} through a proxy: then the proxy makes the connection, not us. */
    static boolean viaProxy(URI uri) {
        try {
            ProxySelector selector = ProxySelector.getDefault();
            if (selector == null) {
                return false;
            }
            for (Proxy proxy : selector.select(uri)) {
                if (proxy.type() != Proxy.Type.DIRECT) {
                    return true;
                }
            }
            return false;
        } catch (RuntimeException e) {
            return false;
        }
    }

    /**
     * One hop through the configured proxy, by {@code URLConnection} (which knows how to talk to one). The
     * address cannot be pinned here — the proxy resolves the name — but neither can a rebound name reach this
     * machine: the request leaves from the proxy.
     */
    private static PinnedHttp.Response proxied(URI uri) throws IOException {
        URLConnection con = uri.toURL().openConnection();
        con.setConnectTimeout(TIMEOUT_MS);
        con.setReadTimeout(TIMEOUT_MS);
        con.setRequestProperty("User-Agent", "Editora"); // some CDNs (shields.io) reject a missing UA
        if (con instanceof HttpURLConnection http) {
            http.setInstanceFollowRedirects(false);
            int code = http.getResponseCode();
            if (code >= 300 && code < 400) {
                String location = http.getHeaderField("Location");
                http.disconnect();
                return new PinnedHttp.Response(code, location, null);
            }
        }
        try (InputStream in = con.getInputStream()) {
            return new PinnedHttp.Response(200, null, readCapped(in));
        }
    }

    /**
     * The address to fetch an {@code http(s)} {@code uri} from: the first one its host resolves to, provided
     * <em>every</em> address it resolves to is public — else null (also for another scheme, or no host).
     */
    static java.net.@Nullable InetAddress publicAddress(URI uri) {
        String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(Locale.ROOT);
        String host = uri.getHost();
        if (!(scheme.equals("http") || scheme.equals("https")) || host == null || host.isBlank()) {
            return null;
        }
        try {
            InetAddress[] all = InetAddress.getAllByName(host);
            for (InetAddress a : all) {
                if (isInternalAddress(a)) {
                    return null;
                }
            }
            return all.length == 0 ? null : all[0];
        } catch (UnknownHostException e) {
            return null;
        }
    }

    /**
     * When a document's {@code http(s)} images are fetched ({@code Settings.markdownRemoteImagePolicy}).
     * {@link #ALWAYS} (the default): as they are met. {@link #ASK}: not until the reader says so for the
     * document being previewed — nothing leaves the machine by opening a file; print and the exports, which
     * have nobody to ask, do not fetch. {@link #NEVER}: a remote image is its alt text and address, and
     * nothing leaves the machine when a document is previewed, printed or exported.
     */
    public enum RemotePolicy {
        ALWAYS,
        ASK,
        NEVER;

        /** The policy a setting names ({@code "always"} / {@code "ask"} / {@code "never"}, any case);
         *  anything else is {@link #ALWAYS}, the default. Pure. */
        public static RemotePolicy of(String setting) {
            String name = setting == null ? "" : setting.strip().toUpperCase(Locale.ROOT);
            for (RemotePolicy p : values()) {
                if (p.name().equals(name)) {
                    return p;
                }
            }
            return ALWAYS;
        }
    }

    private static volatile RemotePolicy remotePolicy = RemotePolicy.ALWAYS;

    public static void setRemotePolicy(RemotePolicy policy) {
        remotePolicy = policy == null ? RemotePolicy.ALWAYS : policy;
    }

    public static RemotePolicy remotePolicy() {
        return remotePolicy;
    }

    /** The on/off form of {@link #setRemotePolicy}: {@link RemotePolicy#ALWAYS} or {@link RemotePolicy#NEVER}. */
    public static void setRemoteImages(boolean fetch) {
        remotePolicy = fetch ? RemotePolicy.ALWAYS : RemotePolicy.NEVER;
    }

    /** Whether remote images are fetched without asking. */
    public static boolean remoteImages() {
        return remotePolicy == RemotePolicy.ALWAYS;
    }

    /** Whether {@code url} is an {@code http(s)} URL — the kind the setting above is about. Pure. */
    public static boolean isRemote(String url) {
        if (url == null) {
            return false;
        }
        String u = url.stripLeading();
        return u.regionMatches(true, 0, "http://", 0, 7) || u.regionMatches(true, 0, "https://", 0, 8);
    }

    /** Pure: an address the preview must not fetch from — loopback, link-local (incl. {@code 169.254.169.254}
     *  cloud metadata), any-local, multicast, IPv4 site-local (RFC-1918), or IPv6 ULA ({@code fc00::/7}). */
    static boolean isInternalAddress(InetAddress a) {
        if (a.isLoopbackAddress()
                || a.isLinkLocalAddress()
                || a.isAnyLocalAddress()
                || a.isMulticastAddress()
                || a.isSiteLocalAddress()) {
            return true;
        }
        byte[] bytes = a.getAddress();
        if (bytes.length == 4 && (bytes[0] & 0xFF) == 100 && (bytes[1] & 0xC0) == 64) {
            return true; // 100.64.0.0/10: carrier-grade NAT (RFC 6598) — a provider's or a VPN's inside
        }
        return bytes.length == 16 && (bytes[0] & 0xFE) == 0xFC; // IPv6 unique-local (fc00::/7)
    }

    /** Decodes a {@code data:} URI's payload (base64 or percent-encoded). */
    private static byte @Nullable [] decodeDataUri(String url) {
        int comma = url.indexOf(',');
        if (comma < 0) {
            return null;
        }
        String meta = url.substring(5, comma);
        String data = url.substring(comma + 1);
        if (meta.toLowerCase(Locale.ROOT).contains(";base64")) {
            return Base64.getMimeDecoder().decode(data);
        }
        return URLDecoder.decode(data, StandardCharsets.UTF_8).getBytes(StandardCharsets.UTF_8);
    }

    /**
     * Rasterizes SVG source bytes to a JavaFX {@link Loaded} (image + logical width) via JSVG, for the
     * standalone {@code .svg} file preview ({@code editor/SvgImages}). Returns {@code null} on a
     * parse/render failure so the caller can show an error. Call off the FX thread (touches Java2D).
     */
    public static @Nullable Loaded rasterizeSvg(byte[] bytes) {
        try {
            return rasterizeSvg(bytes, null);
        } catch (RuntimeException | LinkageError e) {
            return null;
        }
    }

    /**
     * Parses SVG bytes into a JSVG document, or {@code null} when it cannot be read.
     *
     * <p>Split out so the standalone {@code .svg} preview can render the document natively through
     * {@code FXSVGCanvas} instead of rasterizing it — the parse is the expensive half and is toolkit-free,
     * so it stays off the FX thread either way. {@link LoaderContext#createDefault()} is what refuses the
     * external references an SVG can carry; keep it, or a previewed document can fetch a URL of its
     * choosing (its policy is embedded-data-only, verified against jsvg 2.1.0).
     */
    public static @Nullable SVGDocument parseSvg(byte[] bytes) {
        try {
            return new SVGLoader().load(new ByteArrayInputStream(bytes), null, LoaderContext.createDefault());
        } catch (RuntimeException | LinkageError e) {
            return null;
        }
    }

    private static @Nullable Loaded rasterizeSvg(byte[] bytes, @Nullable String url) {
        SVGDocument doc =
                new SVGLoader().load(new ByteArrayInputStream(bytes), uriOrNull(url), LoaderContext.createDefault());
        if (doc == null) {
            return null;
        }
        Raster r = rasterFor(doc.size().width, doc.size().height);
        // backing bitmap is 2× (less when clamped); ImageView displays it at logical width w
        return new Loaded(toFxImage(paint(doc, r)), r.logicalWidth());
    }

    /** The bitmap an SVG of a given logical size is painted into: pixel dimensions and the scale to paint at. */
    record Raster(double logicalWidth, double logicalHeight, int pixelWidth, int pixelHeight, double scale) {}

    /**
     * Sizes the raster for an SVG's declared {@code width}/{@code height}: {@link #RASTER_SCALE}× for crispness,
     * scaled down uniformly when that would exceed {@link #MAX_RASTER_PIXELS}. The dimensions come straight
     * from the document, so they are clamped here rather than trusted — an absent, non-finite or negative size
     * falls back to a badge-sized default. Pure; unit-tested.
     */
    static Raster rasterFor(double width, double height) {
        return rasterFor(width, height, RASTER_SCALE);
    }

    /** As {@link #rasterFor(double, double)} at {@code wanted}× instead of the preview's 2× (print and PDF). */
    static Raster rasterFor(double width, double height, double wanted) {
        double w = width > 0 && Double.isFinite(width) ? width : 100;
        double h = height > 0 && Double.isFinite(height) ? height : 20;
        double scale = Math.min(wanted, Math.min(MAX_RASTER_SIDE / w, MAX_RASTER_SIDE / h));
        double pixels = (w * scale) * (h * scale);
        if (pixels > MAX_RASTER_PIXELS) {
            scale *= Math.sqrt(MAX_RASTER_PIXELS / pixels);
        }
        int pw = (int) Math.max(1, Math.min(MAX_RASTER_SIDE, Math.ceil(w * scale)));
        int ph = (int) Math.max(1, Math.min(MAX_RASTER_SIDE, Math.ceil(h * scale)));
        while ((long) pw * ph > MAX_RASTER_PIXELS) { // rounding up can overshoot the cap by a row or column
            if (pw >= ph) {
                pw--;
            } else {
                ph--;
            }
        }
        return new Raster(w, h, pw, ph, scale);
    }

    private static BufferedImage paint(SVGDocument doc, Raster r) {
        BufferedImage buf = new BufferedImage(r.pixelWidth(), r.pixelHeight(), BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = buf.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
        g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
        g.scale(r.scale(), r.scale());
        doc.render((Component) null, g, new ViewBox(0, 0, (float) r.logicalWidth(), (float) r.logicalHeight()));
        g.dispose();
        return buf;
    }

    /**
     * Rasterizes SVG bytes to PNG bytes via JSVG, for consumers that need a bitmap rather than a JavaFX
     * {@code Image} (e.g. the PDF/print writers, which embed via PDFBox and can't decode SVG). Returns
     * {@code null} when the SVG can't be parsed/rendered, so callers degrade gracefully.
     */
    public static byte @Nullable [] svgToPng(byte[] svg) {
        SvgPng r = svgToPng(svg, RASTER_SCALE);
        return r == null ? null : r.png();
    }

    /** A rasterized SVG and its density: {@code pixelScale} bitmap pixels per unit of the SVG's own size. */
    public record SvgPng(byte[] png, double pixelScale) {}

    /** The scale an SVG is rasterized at for paper: 288 dpi at its natural size, where the pixel cap allows. */
    public static final double PRINT_RASTER_SCALE = 4.0;

    /**
     * As {@link #svgToPng(byte[])} at {@code wanted}× the SVG's declared size (less when
     * {@link #MAX_RASTER_PIXELS} clamps it), returning the scale actually used so the caller can draw the
     * bitmap at the SVG's logical size. Blocking — a large SVG takes hundreds of milliseconds; never call it
     * on the FX thread.
     */
    public static @Nullable SvgPng svgToPng(byte[] svg, double wanted) {
        try {
            SVGDocument doc = new SVGLoader().load(new ByteArrayInputStream(svg), null, LoaderContext.createDefault());
            if (doc == null) {
                return null;
            }
            Raster r = rasterFor(doc.size().width, doc.size().height, wanted);
            BufferedImage buf = paint(doc, r);
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            return ImageIO.write(buf, "png", out) ? new SvgPng(out.toByteArray(), r.scale()) : null;
        } catch (RuntimeException | IOException | OutOfMemoryError e) {
            return null;
        }
    }

    private static @Nullable URI uriOrNull(@Nullable String url) {
        try {
            return URI.create(url);
        } catch (RuntimeException e) {
            return null;
        }
    }

    /** Copies an ARGB {@link BufferedImage} into a JavaFX {@link WritableImage} (no javafx.swing needed).
     *  Public so the PDF viewer can convert PDFBox-rasterized pages the same way. Call on the FX thread. */
    public static Image toFxImage(BufferedImage buf) {
        int w = buf.getWidth();
        int h = buf.getHeight();
        WritableImage out = new WritableImage(w, h);
        int[] row = new int[w];
        var writer = out.getPixelWriter();
        var fmt = PixelFormat.getIntArgbInstance();
        for (int y = 0; y < h; y++) {
            buf.getRGB(0, y, w, 1, row, 0, w);
            writer.setPixels(0, y, w, 1, fmt, row, 0, w);
        }
        return out;
    }
}

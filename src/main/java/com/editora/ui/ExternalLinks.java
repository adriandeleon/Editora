package com.editora.ui;

import java.io.ByteArrayOutputStream;
import java.net.URI;
import java.net.URISyntaxException;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.concurrent.Callable;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import javafx.application.Platform;

import com.editora.base.AppInfo;
import com.editora.io.PathContainment;
import com.editora.perf.OffFx;
import com.editora.web.AppDocs;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * The single choke point for "open this link": decides where a link string may go before anything is handed
 * to the operating system.
 *
 * <p>Link strings arrive from content the user did not write — a README's {@code [setup](…)} clicked in the
 * Markdown preview, a URL printed by a build, a plugin's {@code openUrl}, a release's page from the update
 * check. The OS opener ({@code HostServices.showDocument} → {@code open} / {@code xdg-open} /
 * {@code rundll32 url.dll}) does whatever the string's scheme is registered for: {@code file:///…/setup.command}
 * runs it, {@code smb://host/share} mounts it (and offers credentials), a custom scheme launches its app, and a
 * scheme-less string is resolved against the process working directory or read as an option. So:
 *
 * <ul>
 *   <li>{@code http}, {@code https} and {@code mailto} go to the OS opener ({@link Browser}).
 *   <li>A relative path or a {@code file:} URL is resolved against the document it was clicked in and opened
 *       <em>inside the editor</em> ({@link InEditor}) — only when it is a regular file canonically under the
 *       project root or the document's own folder.
 *   <li>Everything else is refused with a status message ({@link Refused}); nothing scheme-less ever reaches
 *       the OS.
 * </ul>
 *
 * <p>{@link #classify} is the pure decision (it stats the local filesystem for the in-editor case);
 * {@link #open} applies it. Unit-tested.
 */
final class ExternalLinks {

    /** What to do with a link. */
    sealed interface Target permits Browser, InEditor, InDocument, Refused {}

    /** Hand {@code url} to the OS opener — an {@code http(s)} or {@code mailto} URL, nothing else. */
    record Browser(String url) implements Target {}

    /** Open {@code file} in an editor tab. */
    record InEditor(Path file) implements Target {}

    /**
     * Go to the place {@code fragment} names (a heading's anchor, without the {@code #}) in {@code file} — or,
     * when {@code file} is null, in the document the link was clicked in. Only {@link #classify(String, Path,
     * Path, boolean)} with {@code anchors} set produces it.
     */
    record InDocument(@Nullable Path file, String fragment) implements Target {}

    /** Do nothing but say why: {@code messageKey} is a catalog key taking {@code detail} as its argument. */
    record Refused(String messageKey, String detail) implements Target {}

    static final String KEY_SCHEME = "status.link.refusedScheme";
    static final String KEY_OUTSIDE = "status.link.outside";
    static final String KEY_MISSING = "status.link.missing";
    static final String KEY_INVALID = "status.link.invalid";

    /** RFC 3986 scheme. A one-letter "scheme" is a Windows drive ({@code C:\docs\a.md}), i.e. a path. */
    private static final Pattern SCHEME = Pattern.compile("^([A-Za-z][A-Za-z0-9+.-]+):");

    private static final Pattern WEB = Pattern.compile("(?i)^https?://[^\\s/?#]+.*");
    private static final Pattern MAILTO = Pattern.compile("(?i)^mailto:[^\\s]+");

    /** Longest link echoed back in a status message. */
    private static final int DETAIL_MAX = 120;

    private ExternalLinks() {}

    /**
     * Decides what {@code link} may do. {@code documentFile} is the file the link was clicked in (null: no
     * document — a URL from a tool, a plugin, the update check; or an unsaved/remote buffer), {@code
     * projectRoot} the window's project root (null: none).
     */
    static Target classify(String link, Path documentFile, Path projectRoot) {
        return classify(link, documentFile, projectRoot, false);
    }

    /**
     * {@link #classify(String, Path, Path)} for a caller that can follow a link to a place <em>inside</em> a
     * document ({@code anchors}): {@code #installation} is then {@link InDocument} in the clicked document —
     * saved or not — and {@code guide.md#installation} is {@link InDocument} in that file once the file
     * itself has passed the same checks as any relative link. Without {@code anchors} a bare fragment is
     * refused and a file's fragment is dropped, as before.
     */
    static Target classify(String link, @Nullable Path documentFile, @Nullable Path projectRoot, boolean anchors) {
        Target target = classify0(link, documentFile, projectRoot, anchors);
        if (anchors && target instanceof InEditor(Path file)) {
            String fragment = fragmentOf(link.strip());
            if (!fragment.isEmpty()) {
                return new InDocument(file, fragment);
            }
        }
        return target;
    }

    /**
     * The percent-decoded {@code #fragment} of a scheme-less link or a {@code file:} URL, or "" when it has none.
     * A language server's hover links are {@code file:} URLs naming a line ({@code …/pom.xml#L28,22}), which used to
     * open the file at its top.
     */
    private static String fragmentOf(String link) {
        Matcher scheme = SCHEME.matcher(link);
        if (scheme.find() && !"file".equalsIgnoreCase(scheme.group(1))) {
            return "";
        }
        int hash = link.indexOf('#');
        return hash < 0 ? "" : percentDecode(link.substring(hash + 1)).strip();
    }

    private static Target classify0(
            String link, @Nullable Path documentFile, @Nullable Path projectRoot, boolean anchors) {
        if (link == null || link.isBlank()) {
            return new Refused(KEY_INVALID, "");
        }
        String s = link.strip();
        if (s.chars().anyMatch(c -> c < 0x20 || c == 0x7F)) {
            return new Refused(KEY_INVALID, detail(s.replaceAll("\\p{Cntrl}", "?")));
        }
        Matcher m = SCHEME.matcher(s);
        if (!m.find()) {
            if (anchors && s.startsWith("#") && !fragmentOf(s).isEmpty()) {
                return new InDocument(null, fragmentOf(s));
            }
            return local(s, s, false, documentFile, projectRoot);
        }
        String scheme = m.group(1).toLowerCase(Locale.ROOT);
        switch (scheme) {
            case "http", "https" -> {
                return WEB.matcher(s).matches()
                        ? new Browser(s.replace(" ", "%20").replace("\"", "%22"))
                        : new Refused(KEY_INVALID, detail(s));
            }
            case "mailto" -> {
                return MAILTO.matcher(s).matches() ? new Browser(s) : new Refused(KEY_INVALID, detail(s));
            }
            case "file" -> {
                String path = filePath(s);
                return path == null
                        ? new Refused(KEY_INVALID, detail(s))
                        : local(s, path, true, documentFile, projectRoot);
            }
            default -> {
                return new Refused(KEY_SCHEME, scheme);
            }
        }
    }

    /**
     * The local path a {@code file:} URL names (percent-decoded), or null when it is not a plain local file
     * reference: an authority ({@code file://host/share} — a UNC/SMB path on Windows) or an unparseable URL.
     */
    private static @Nullable String filePath(String url) {
        try {
            URI uri = new URI(url);
            if (uri.getRawAuthority() != null && !uri.getRawAuthority().isEmpty()) {
                return null;
            }
            String path = uri.isOpaque() ? uri.getSchemeSpecificPart() : uri.getPath();
            if (path == null || path.isEmpty()) {
                return null;
            }
            // file:///C:/docs/a.md → "/C:/docs/a.md": drop the slash in front of a drive letter.
            return path.matches("^/[A-Za-z]:[/\\\\].*") ? path.substring(1) : path;
        } catch (URISyntaxException e) {
            return null;
        }
    }

    /**
     * A scheme-less link ({@code decoded} false: still carrying its {@code #fragment}/{@code ?query} and
     * {@code %20} escapes) or the path of a {@code file:} URL ({@code decoded} true): a file to open in the
     * editor, if it is ours to open.
     */
    private static Target local(
            String original, String rawPath, boolean decoded, @Nullable Path documentFile, @Nullable Path projectRoot) {
        String path = rawPath;
        if (!decoded) {
            int cut = indexOfAny(path, '#', '?');
            path = percentDecode(cut < 0 ? path : path.substring(0, cut));
        }
        if (path.isBlank()) {
            return new Refused(KEY_INVALID, detail(original)); // "#section": an in-document anchor
        }
        if (isUncLike(path)) {
            return new Refused(KEY_OUTSIDE, detail(original)); // \\host\share — never even stat it
        }
        Path docDir = documentFile == null || documentFile.getFileSystem() != FileSystems.getDefault()
                ? null
                : documentFile.toAbsolutePath().getParent();
        Path target;
        try {
            Path p = Path.of(path);
            if (!p.isAbsolute() && docDir == null) {
                return new Refused(KEY_INVALID, detail(original)); // nothing to resolve against; never the cwd
            }
            target = (p.isAbsolute() || docDir == null ? p : docDir.resolve(p)).normalize();
            // "/docs/guide.md" in a repository's README means "from the repository root" (forge convention).
            if (!allowed(target, docDir, projectRoot) && projectRoot != null && path.startsWith("/")) {
                Path fromRoot = projectRoot.resolve(path.substring(1)).normalize();
                if (allowed(fromRoot, docDir, projectRoot) && Files.isRegularFile(fromRoot)) {
                    target = fromRoot; // only stats a path inside the project
                }
            }
        } catch (RuntimeException e) {
            return new Refused(KEY_INVALID, detail(original));
        }
        if (!allowed(target, docDir, projectRoot)) {
            return new Refused(KEY_OUTSIDE, detail(original)); // decided before existence: no probing outside
        }
        return Files.isRegularFile(target) ? new InEditor(target) : new Refused(KEY_MISSING, detail(original));
    }

    /** Canonically under the project root or the document's own folder (symlinks resolved). */
    private static boolean allowed(Path target, @Nullable Path docDir, @Nullable Path projectRoot) {
        return (projectRoot != null && PathContainment.isWithin(projectRoot, target))
                || (docDir != null && PathContainment.isWithin(docDir, target));
    }

    private static boolean isUncLike(String path) {
        return path.length() >= 2
                && (path.charAt(0) == '/' || path.charAt(0) == '\\')
                && (path.charAt(1) == '/' || path.charAt(1) == '\\');
    }

    private static int indexOfAny(String s, char a, char b) {
        int i = s.indexOf(a);
        int j = s.indexOf(b);
        return i < 0 ? j : j < 0 ? i : Math.min(i, j);
    }

    /** Decodes {@code %XX} escapes as UTF-8 ({@code +} stays a plus); a malformed escape is kept verbatim. */
    static String percentDecode(String s) {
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

    private static String detail(String link) {
        return link.length() > DETAIL_MAX ? link.substring(0, DETAIL_MAX) + "…" : link;
    }

    /**
     * Applies {@link #classify}: {@code browser} receives an allowed URL (null: no OS opener available — the
     * link is dropped), {@code editor} a file to open in a tab, {@code status} the message for a refusal.
     */
    static void open(
            String link,
            @Nullable Path documentFile,
            @Nullable Path projectRoot,
            @Nullable Consumer<String> browser,
            Consumer<Path> editor,
            Consumer<String> status) {
        open(link, documentFile, projectRoot, browser, editor, null, status);
    }

    /**
     * {@link #open(String, Path, Path, Consumer, Consumer, Consumer)} for a caller that can go to a heading:
     * {@code anchor} receives the file (null: the clicked document) and the fragment of an
     * {@link InDocument} link. Null {@code anchor}: such links are classified as they always were.
     */
    static void open(
            String link,
            @Nullable Path documentFile,
            @Nullable Path projectRoot,
            @Nullable Consumer<String> browser,
            Consumer<Path> editor,
            java.util.function.@Nullable BiConsumer<Path, String> anchor,
            Consumer<String> status) {
        if (link == null) {
            return; // nothing was asked for (an item with no URL) — not a refusal worth reporting
        }
        // Classifying a local link stats it and resolves its real path: off the FX thread (PERF-01, Pauta 6.2.0).
        // A link into this version's docs opens the copy the build carries, when it has one: that may start the
        // local docs server, which is why it happens here too (com.editora.web.AppDocs).
        looked(
                "link-classify",
                () -> {
                    Target target = classify(link, documentFile, projectRoot, anchor != null);
                    return new Looked(localDocs(target), docsHint(target));
                },
                looked -> {
                    if (looked != null && looked.target() != null) {
                        dispatch(looked.target(), browser, editor, anchor, status);
                        if (looked.hint() != null) {
                            status.accept(looked.hint());
                        }
                    }
                });
    }

    /** What the classifier found, and a line for the status bar about it (null: nothing to say). */
    private record Looked(@Nullable Target target, @Nullable String hint) {}

    /**
     * Why a development build sends a link into this version's docs to the website rather than to its own copy:
     * it has none ({@code .docs-site/} was never rendered) or one for another version. Null for anything else.
     */
    private static @Nullable String docsHint(@Nullable Target target) {
        if (!(target instanceof Browser(String url)) || !AppDocs.isThisVersionsDocs(url)) {
            return null;
        }
        return docsHint(AppInfo.isSnapshot(), AppDocs.bundledVersion(), AppInfo.releaseVersion());
    }

    /**
     * {@link #docsHint(Target)} for a docs link, pure: null in a release build (the release always carries the
     * guide, and its users cannot render one) and when {@code bundled} is {@code release}. Package-private for tests.
     */
    static @Nullable String docsHint(boolean snapshot, @Nullable String bundled, String release) {
        if (!snapshot) {
            return null;
        }
        if (bundled == null) {
            return tr("status.docs.notBundled");
        }
        return bundled.equals(release) ? null : tr("status.docs.otherVersion", bundled, release);
    }

    /** A browser target into this version's docs, pointed at the bundled copy when the build has one. */
    private static @Nullable Target localDocs(@Nullable Target target) {
        return target instanceof Browser(String url) ? new Browser(AppDocs.localize(url)) : target;
    }

    private static void dispatch(
            Target target,
            @Nullable Consumer<String> browser,
            Consumer<Path> editor,
            java.util.function.@Nullable BiConsumer<Path, String> anchor,
            Consumer<String> status) {
        switch (target) {
            case InDocument d -> { // only classified when anchor != null
                if (anchor != null) {
                    anchor.accept(d.file(), d.fragment());
                }
            }
            case Browser b -> {
                if (browser != null) {
                    browser.accept(b.url());
                }
            }
            case InEditor e -> editor.accept(e.file());
            case Refused r -> status.accept(tr(r.messageKey(), r.detail()));
        }
    }

    /**
     * Runs {@code look} (it touches the disk) and hands its answer to {@code then}: on the JavaFX thread the look
     * runs on a virtual thread named {@code name} and {@code then} runs back on the FX thread (PERF-01, Pauta
     * 6.2.0); off it, both run here and now. A look that throws answers null.
     */
    static <T> void looked(String name, Callable<T> look, Consumer<@Nullable T> then) {
        boolean fx;
        try {
            fx = Platform.isFxApplicationThread();
        } catch (RuntimeException | LinkageError e) {
            fx = false;
        }
        if (fx) {
            OffFx.then(name, look, answer -> then.accept(answer.value()));
            return;
        }
        @Nullable T value;
        try {
            value = look.call();
        } catch (Exception e) {
            value = null;
        }
        then.accept(value);
    }

    /** {@link #open} with the JavaFX {@code HostServices} as the OS opener (it may be null before startup). */
    static void open(
            String link,
            @Nullable Path documentFile,
            @Nullable Path projectRoot,
            javafx.application.@Nullable HostServices hostServices,
            Consumer<Path> editor,
            Consumer<String> status) {
        open(link, documentFile, projectRoot, hostServices == null ? null : hostServices::showDocument, editor, status);
    }

    /** {@link #open(String, Path, Path, Consumer, Consumer, java.util.function.BiConsumer, Consumer)} with the JavaFX {@code HostServices}. */
    static void open(
            String link,
            @Nullable Path documentFile,
            @Nullable Path projectRoot,
            javafx.application.@Nullable HostServices hostServices,
            Consumer<Path> editor,
            BiConsumer<Path, String> anchor,
            Consumer<String> status) {
        Consumer<String> browser = hostServices == null ? null : hostServices::showDocument;
        open(link, documentFile, projectRoot, browser, editor, anchor, status);
    }
}

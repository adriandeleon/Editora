package com.editora.markdown;

import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.Predicate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.jspecify.annotations.Nullable;

/**
 * Pure helpers for inserting a pasted/dropped image into a Markdown buffer: pick a unique file name
 * within the sibling {@code assets/} directory, compute the forward-slashed relative link, and build
 * the {@code ![](…)} snippet. The actual disk write + clipboard access live in the controller; these
 * bits are stateless and unit-tested.
 */
public final class MarkdownImagePaste {

    /** The sibling directory (next to the Markdown file) that pasted images are written into. */
    public static final String ASSETS_DIR = "assets";

    private MarkdownImagePaste() {}

    /**
     * The folder pasted and dropped images go into for a document in {@code baseDir}: {@code folder} (the
     * "assets folder" setting) relative to it. A blank value, an absolute path or one that climbs out with
     * {@code ..} falls back to {@link #ASSETS_DIR}; {@code "."} is the document's own folder.
     */
    public static Path assetsDir(Path baseDir, String folder) {
        String f = folder == null ? "" : folder.strip().replace('\\', '/');
        boolean usable = !f.isEmpty() && !f.startsWith("/") && !f.matches("^[A-Za-z]:.*");
        for (String part : f.split("/")) {
            usable &= !part.equals("..");
        }
        return baseDir.resolve(usable ? f : ASSETS_DIR).normalize();
    }

    /**
     * The files among {@code files} that {@code text} — a document in {@code baseDir} — does not mention: not
     * by their path relative to the document (as written, with {@code %20} for blanks, or with backslashes),
     * and not by their bare file name either. Mentioning is enough, wherever it is: a link, an image, an
     * {@code <img>}, a reference definition, a comment. So a file is reported only when nothing in the text
     * could be pointing at it.
     */
    public static List<Path> unreferenced(String text, Path baseDir, Collection<Path> files) {
        List<Path> out = new ArrayList<>();
        for (Path file : files) {
            String name = file.getFileName().toString();
            String rel = relativePath(baseDir, file);
            boolean mentioned = text.contains(name)
                    || text.contains(rel)
                    || text.contains(rel.replace(" ", "%20"))
                    || text.contains(name.replace(" ", "%20"))
                    || text.contains(rel.replace('/', '\\'));
            if (!mentioned) {
                out.add(file);
            }
        }
        return out;
    }

    /** The base name pasted images get when the pattern setting is blank or yields nothing usable. */
    public static final String DEFAULT_NAME = "pasted-image";

    /**
     * The file base name (no extension) for a pasted image, from the "image name pattern" setting:
     * {@code {name}} is the document's file name without its extension, {@code {date}} today as
     * {@code yyyy-MM-dd}, {@code {time}} the time as {@code HHmmss}; anything else is literal. Characters a
     * file name cannot hold everywhere become {@code -}; a blank result is {@link #DEFAULT_NAME}. A name that
     * is taken gets {@code -1}, {@code -2}… from {@link #uniqueFileName}.
     */
    public static String baseName(String pattern, String documentFileName, LocalDateTime now) {
        String doc = documentFileName == null ? "" : documentFileName;
        int dot = doc.lastIndexOf('.');
        doc = dot > 0 ? doc.substring(0, dot) : doc;
        String p = pattern == null || pattern.isBlank() ? DEFAULT_NAME : pattern.strip();
        String name = p.replace("{name}", doc)
                .replace("{date}", now.toLocalDate().toString())
                .replace("{time}", now.format(DateTimeFormatter.ofPattern("HHmmss")))
                .replaceAll("[\\\\/:*?\"<>|\\p{Cntrl}]+", "-")
                .replaceAll("^[.\\s-]+|[.\\s-]+$", "");
        return name.isEmpty() ? DEFAULT_NAME : name;
    }

    /** A non-colliding file name {@code base.ext} / {@code base-N.ext}; {@code exists} tests the target dir. */
    public static String uniqueFileName(Predicate<String> exists, String base, String ext) {
        String name = base + "." + ext;
        if (!exists.test(name)) {
            return name;
        }
        for (int i = 1; i < 10_000; i++) {
            String candidate = base + "-" + i + "." + ext;
            if (!exists.test(candidate)) {
                return candidate;
            }
        }
        return base + "-" + System.identityHashCode(exists) + "." + ext; // pathological fallback
    }

    /** The forward-slashed path of {@code target} relative to {@code baseDir} (for the Markdown link). */
    public static String relativePath(Path baseDir, Path target) {
        Path rel = baseDir.toAbsolutePath()
                .normalize()
                .relativize(target.toAbsolutePath().normalize());
        return rel.toString().replace('\\', '/');
    }

    /**
     * The Markdown image snippet {@code ![alt](relPath)} (alt may be empty), written so that it parses back to
     * exactly that alt text and that path.
     *
     * <p>A bare link destination cannot contain whitespace or unbalanced parentheses, so
     * {@code ![shot](assets/Screenshot 2026-10-01 at 10.15.32.png)} or {@code (assets/image (1).png)} — the
     * default names for screenshots and duplicate downloads — is not an image at all: the preview showed the
     * raw text while the file sat, already copied, in {@code assets/}. Such a path is wrapped in the
     * angle-bracket form {@code ![alt](<assets/image (1).png>)}, which CommonMark reads back as the same
     * path (so the preview, the PDF and the office exports all resolve it unchanged). Markup characters in
     * the alt text are escaped for the same reason.
     */
    public static String snippet(String relPath, String alt) {
        return "![" + escapeAlt(alt == null ? "" : alt) + "](" + destination(relPath) + ")";
    }

    /** {@code path} as a link destination: bare when that is valid, else {@code <…>} with {@code <>\} escaped. */
    static String destination(String path) {
        boolean needsBrackets = path.isEmpty();
        for (int i = 0; i < path.length() && !needsBrackets; i++) {
            char c = path.charAt(i);
            needsBrackets = Character.isWhitespace(c) || c == '(' || c == ')' || c == '<' || c == '>' || c < 0x20;
        }
        if (!needsBrackets) {
            return path;
        }
        StringBuilder sb = new StringBuilder(path.length() + 4).append('<');
        for (int i = 0; i < path.length(); i++) {
            char c = path.charAt(i);
            if (c == '<' || c == '>' || c == '\\') {
                sb.append('\\');
            }
            sb.append(c == '\n' || c == '\r' ? ' ' : c); // a destination cannot span lines
        }
        return sb.append('>').toString();
    }

    /**
     * Backslash-escapes what would otherwise be read as markup inside the alt text — brackets (a {@code ]}
     * ends it), inline HTML, code, emphasis and entities — so a file called {@code plot [final].png} or
     * {@code a<b>.png} keeps its name as the alt. An underscore inside a word ({@code screen_shot}) is never
     * emphasis and is left alone.
     */
    private static String escapeAlt(String alt) {
        StringBuilder sb = new StringBuilder(alt.length());
        for (int i = 0; i < alt.length(); i++) {
            char c = alt.charAt(i);
            boolean escape = switch (c) {
                case '[', ']', '\\', '<', '>', '*', '`', '~' -> true;
                case '&' ->
                    i + 1 < alt.length() && (Character.isLetterOrDigit(alt.charAt(i + 1)) || alt.charAt(i + 1) == '#');
                case '_' ->
                    !(i > 0
                            && i + 1 < alt.length()
                            && Character.isLetterOrDigit(alt.charAt(i - 1))
                            && Character.isLetterOrDigit(alt.charAt(i + 1)));
                default -> false;
            };
            if (escape) {
                sb.append('\\');
            }
            sb.append(c == '\n' || c == '\r' ? ' ' : c);
        }
        return sb.toString();
    }

    private static final Set<String> IMAGE_EXTS =
            Set.of("png", "jpg", "jpeg", "gif", "webp", "svg", "bmp", "ico", "avif", "apng");
    private static final Pattern IMG_SRC =
            Pattern.compile("<img\\b[^>]*?\\bsrc\\s*=\\s*[\"']([^\"']+)[\"']", Pattern.CASE_INSENSITIVE);

    private static final Pattern ANCHOR =
            Pattern.compile("<a\\b[^>]*>(.*?)</a>", Pattern.CASE_INSENSITIVE | Pattern.DOTALL);

    /** Whether {@code name} ends in an image extension — the one list drop, paste and download agree on. */
    public static boolean isImageFileName(String name) {
        int dot = name == null ? -1 : name.lastIndexOf('.');
        return dot >= 0 && IMAGE_EXTS.contains(name.substring(dot + 1).toLowerCase(Locale.ROOT));
    }

    /**
     * The image a browser drag carries, or {@code null} when it carries none: an {@code <img src>} in the
     * dragged {@code html}, else the drag {@code url} or {@code string} when that is a {@code data:image} URI
     * or an http(s) address ending in an image extension. An ordinary link is not an image — taking every
     * http(s) URL for one downloaded the page it pointed to and saved the HTML as {@code assets/page.png}.
     */
    public static @Nullable String imageUrlFromDrag(
            @Nullable String url, @Nullable String html, @Nullable String string) {
        String u = firstNonBlank(url);
        if (u != null && isImageRef(u)) {
            return u.trim();
        }
        if (html != null) {
            Matcher m = IMG_SRC.matcher(html);
            if (m.find()) {
                String src = m.group(1).trim();
                if (isWebRef(src)) {
                    return src;
                }
            }
        }
        String s = firstNonBlank(string);
        return s != null && isImageRef(s) ? s.trim() : null;
    }

    /**
     * The Markdown for a dragged hyperlink, or {@code null} when the drag carries no http(s)/mailto URL:
     * {@code [text](url)} with the anchor text of the dragged {@code html}, else the bare {@code <url>}.
     */
    public static @Nullable String linkFromDrag(@Nullable String url, @Nullable String html) {
        String u = firstNonBlank(url);
        if (u == null || !u.trim().matches("(?i)(https?://|mailto:)\\S+")) {
            return null;
        }
        u = u.trim();
        String text = "";
        if (html != null) {
            Matcher m = ANCHOR.matcher(html);
            if (m.find()) {
                text = m.group(1)
                        .replaceAll("<[^>]*>", "")
                        .replaceAll("\\s+", " ")
                        .strip();
            }
        }
        if (text.isEmpty() || text.equals(u)) {
            return "<" + u + ">";
        }
        return "[" + MarkdownInline.escapeUnbalancedBrackets(text) + "](" + destination(u) + ")";
    }

    /** A {@code data:image} URI or an http(s) address: something an {@code <img>} may point at. */
    private static boolean isWebRef(@Nullable String s) {
        if (s == null) {
            return false;
        }
        String t = s.trim().toLowerCase(Locale.ROOT);
        return t.startsWith("data:image/")
                || ((t.startsWith("http://") || t.startsWith("https://")) && !t.contains("\n"));
    }

    /** True if {@code s} names an image by itself: a {@code data:image} URI, or an http(s) URL with an image extension. */
    private static boolean isImageRef(String s) {
        if (!isWebRef(s) || s.trim().indexOf(' ') >= 0) {
            return false;
        }
        return s.trim().toLowerCase(Locale.ROOT).startsWith("data:image/") || extensionForUrl(s, null) != null;
    }

    /**
     * The image type of {@code bytes} by their first bytes ({@code png}, {@code jpg}, {@code gif},
     * {@code webp}, {@code bmp}, {@code ico}, {@code avif}, {@code svg}), or {@code null} when they are not an
     * image — which is how a download that turned out to be a web page is told from a picture.
     */
    public static @Nullable String sniffImageType(byte[] bytes) {
        if (bytes == null || bytes.length < 4) {
            return null;
        }
        if (starts(bytes, 0x89, 'P', 'N', 'G')) {
            return "png";
        }
        if (starts(bytes, 0xFF, 0xD8, 0xFF)) {
            return "jpg";
        }
        if (starts(bytes, 'G', 'I', 'F', '8')) {
            return "gif";
        }
        if (starts(bytes, 'B', 'M')) {
            return "bmp";
        }
        if (starts(bytes, 0, 0, 1, 0)) {
            return "ico";
        }
        if (bytes.length >= 12 && starts(bytes, 'R', 'I', 'F', 'F') && bytes[8] == 'W' && bytes[9] == 'E') {
            return "webp";
        }
        if (bytes.length >= 12 && bytes[4] == 'f' && bytes[5] == 't' && bytes[6] == 'y' && bytes[7] == 'p') {
            return "avif";
        }
        String head =
                new String(bytes, 0, Math.min(bytes.length, 512), StandardCharsets.UTF_8).toLowerCase(Locale.ROOT);
        return head.contains("<svg") ? "svg" : null;
    }

    private static boolean starts(byte[] bytes, int... magic) {
        for (int i = 0; i < magic.length; i++) {
            if ((bytes[i] & 0xFF) != magic[i]) {
                return false;
            }
        }
        return true;
    }

    private static @Nullable String firstNonBlank(@Nullable String s) {
        return s == null || s.isBlank() ? null : s;
    }

    /**
     * A file extension for a downloaded image URL: from a {@code data:image/<ext>} MIME, else the URL
     * path's extension when it is a known image type, else {@code fallback}. Query/fragment are ignored.
     */
    public static @Nullable String extensionForUrl(String url, @Nullable String fallback) {
        if (url == null) {
            return fallback;
        }
        String u = url.trim().toLowerCase(Locale.ROOT);
        if (u.startsWith("data:image/")) {
            String mime = u.substring("data:image/".length());
            int end = mime.indexOf(';');
            if (end < 0) {
                end = mime.indexOf(',');
            }
            String ext = end >= 0 ? mime.substring(0, end) : mime;
            if (ext.equals("svg+xml")) {
                ext = "svg";
            }
            if (ext.equals("jpeg")) {
                ext = "jpg";
            }
            return IMAGE_EXTS.contains(ext) ? ext : fallback;
        }
        String path = u;
        int q = path.indexOf('?');
        if (q >= 0) {
            path = path.substring(0, q);
        }
        int h = path.indexOf('#');
        if (h >= 0) {
            path = path.substring(0, h);
        }
        int dot = path.lastIndexOf('.');
        int slash = path.lastIndexOf('/');
        if (dot > slash && dot < path.length() - 1) {
            String ext = path.substring(dot + 1);
            if (ext.equals("jpeg")) {
                ext = "jpg";
            }
            if (IMAGE_EXTS.contains(ext)) {
                return ext;
            }
        }
        return fallback;
    }
}

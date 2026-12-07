package com.editora.lsp;

import java.net.URI;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;

import org.eclipse.lsp4j.DidChangeWatchedFilesRegistrationOptions;
import org.eclipse.lsp4j.FileChangeType;
import org.eclipse.lsp4j.FileEvent;
import org.eclipse.lsp4j.FileSystemWatcher;
import org.eclipse.lsp4j.Registration;
import org.eclipse.lsp4j.RelativePattern;
import org.jspecify.annotations.Nullable;

/**
 * Which external file changes one session's server is told of ({@code workspace/didChangeWatchedFiles}), for
 * {@link LanguageServerSession} (LSP/DAP review 2026-12-06, S11):
 *
 * <ul>
 *   <li>Only those its registered watchers ask for: their globs ({@code **}, {@code *}, {@code ?}, {@code {a,b}},
 *       {@code [...]}, a string or a {@code RelativePattern}) and their kinds. A server that registered none is told
 *       of every change, as before: it never said what it wants.
 *   <li>Each change once, though the windows that share the server each hear it from their own watchers: a change
 *       another window sent for the same file a moment ago is not sent again. A window never drops its own
 *       repeats, so a file written twice is sent twice.
 * </ul>
 */
final class WatchedFileFilter {

    static final String METHOD = "workspace/didChangeWatchedFiles";

    /** How long a change one window sent stands for the same change another window hears. */
    static final long REPEAT_NANOS = TimeUnit.SECONDS.toNanos(2);

    /** Files remembered before the ones heard longer ago than {@link #REPEAT_NANOS} are let go. */
    private static final int MAX_HEARD = 4096;

    /** The {@code WatchKind} bits: create, change, delete. */
    private static final int ALL_KINDS = 7;

    /** One registered watcher: a pattern over the whole path, or over the path below {@code base}. */
    record Watcher(Pattern glob, @Nullable String base, int kinds) {}

    private @Nullable List<Watcher> watchers;

    private record Heard(FileChangeType type, Object source, long at) {}

    private final Map<String, Heard> heard = new HashMap<>();

    /** The server registered or withdrew watchers: read them again on the next batch (any thread). */
    synchronized void registrationsChanged() {
        watchers = null;
    }

    /** The {@code events} the server's watchers among {@code registrations} take; all of them when it has none. */
    List<FileEvent> wanted(List<FileEvent> events, Collection<Registration> registrations) {
        List<Watcher> w;
        synchronized (this) {
            w = watchers;
            if (w == null) {
                w = watchers(registrations);
                watchers = w;
            }
        }
        if (w.isEmpty()) {
            return events;
        }
        List<Watcher> registered = w;
        return events.stream().filter(e -> wanted(registered, e)).toList();
    }

    /**
     * The {@code events} {@code source} (one window's watching) heard that no other source sent in the last {@link
     * #REPEAT_NANOS}, as of {@code now}; they are remembered as sent by {@code source}.
     */
    synchronized List<FileEvent> firstHearing(List<FileEvent> events, Object source, long now) {
        if (heard.size() > MAX_HEARD) {
            heard.values().removeIf(h -> now - h.at() > REPEAT_NANOS);
            if (heard.size() > MAX_HEARD) {
                heard.clear(); // a branch switch's worth inside the window: forget rather than grow
            }
        }
        List<FileEvent> out = new ArrayList<>(events.size());
        for (FileEvent e : events) {
            if (e == null || e.getUri() == null) {
                continue;
            }
            Heard h = heard.get(e.getUri());
            if (h != null && h.source() != source && h.type() == e.getType() && now - h.at() <= REPEAT_NANOS) {
                continue; // another window sent this one just now
            }
            heard.put(e.getUri(), new Heard(e.getType(), source, now));
            out.add(e);
        }
        return out;
    }

    /** The watchers of {@code registrations} for {@link #METHOD}; those that cannot be read are left out. Pure. */
    static List<Watcher> watchers(Collection<Registration> registrations) {
        List<Watcher> out = new ArrayList<>();
        for (Registration r : registrations) {
            if (r == null || !METHOD.equals(r.getMethod()) || r.getRegisterOptions() == null) {
                continue;
            }
            DidChangeWatchedFilesRegistrationOptions options;
            try {
                options = LanguageServerSession.LSP_GSON.fromJson(
                        LanguageServerSession.LSP_GSON.toJsonTree(r.getRegisterOptions()),
                        DidChangeWatchedFilesRegistrationOptions.class);
            } catch (RuntimeException e) {
                continue;
            }
            if (options == null || options.getWatchers() == null) {
                continue;
            }
            for (FileSystemWatcher fw : options.getWatchers()) {
                Watcher w = fw == null ? null : watcher(fw);
                if (w != null) {
                    out.add(w);
                }
            }
        }
        return List.copyOf(out);
    }

    private static @Nullable Watcher watcher(FileSystemWatcher fw) {
        int kinds = fw.getKind() == null ? ALL_KINDS : fw.getKind();
        var glob = fw.getGlobPattern();
        if (glob == null) {
            return null;
        }
        if (glob.isLeft()) {
            String g = glob.getLeft();
            if (g == null) {
                return null;
            }
            g = drive(g.replace('\\', '/'));
            if (!g.startsWith("/") && !g.startsWith("**/")) {
                g = "**/" + g; // matched against the whole path: "*.rs" anywhere, as the file operations' filters
            }
            Pattern p = compile(g);
            return p == null ? null : new Watcher(p, null, kinds);
        }
        RelativePattern rel = glob.getRight();
        if (rel == null || rel.getPattern() == null || rel.getBaseUri() == null) {
            return null;
        }
        String baseUri = rel.getBaseUri().isLeft()
                ? rel.getBaseUri().getLeft() == null
                        ? null
                        : rel.getBaseUri().getLeft().getUri()
                : rel.getBaseUri().getRight();
        String base = baseUri == null ? null : pathOf(baseUri);
        Pattern p = compile(rel.getPattern().replace('\\', '/'));
        if (base == null || p == null) {
            return null;
        }
        return new Watcher(p, base.endsWith("/") ? base.substring(0, base.length() - 1) : base, kinds);
    }

    /** Whether one of {@code watchers} takes {@code event}: its kind, and its path by the glob. */
    static boolean wanted(List<Watcher> watchers, FileEvent event) {
        String path = event.getUri() == null ? null : pathOf(event.getUri());
        if (path == null || event.getType() == null) {
            return true; // not a path or a kind we can read: let the server decide
        }
        int kind = switch (event.getType()) {
            case Created -> 1;
            case Changed -> 2;
            case Deleted -> 4;
        };
        for (Watcher w : watchers) {
            if ((w.kinds() & kind) == 0) {
                continue;
            }
            String subject = path;
            String base = w.base();
            if (base != null) {
                if (!path.startsWith(base + "/")) {
                    continue;
                }
                subject = path.substring(base.length() + 1);
            }
            if (w.glob().matcher(subject).matches()) {
                return true;
            }
        }
        return false;
    }

    /** The path of a URI, {@code /}-separated, a Windows drive letter in lower case; null when it has none. */
    static @Nullable String pathOf(String uri) {
        try {
            URI u = URI.create(uri);
            String path = u.getPath();
            return path == null || path.isEmpty() ? null : drive(path);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    /** {@code C:/x} and {@code /C:/x} as {@code /c:/x}, so a glob and a URI agree on the drive. */
    private static String drive(String path) {
        int at = path.startsWith("/") ? 1 : 0;
        if (path.length() > at + 1 && path.charAt(at + 1) == ':' && Character.isLetter(path.charAt(at))) {
            return "/" + Character.toLowerCase(path.charAt(at)) + path.substring(at + 1);
        }
        return path;
    }

    /**
     * An LSP glob as a regex over a {@code /}-separated path: {@code **} any folders, {@code *} and {@code ?} within
     * one name, {@code {a,b}} alternatives (nested too), {@code [...]} and {@code [!...]} a character class. Null for
     * a glob it cannot read (an unclosed brace). Pure.
     */
    static @Nullable Pattern compile(String glob) {
        StringBuilder re = new StringBuilder();
        int depth = 0;
        int n = glob.length();
        for (int i = 0; i < n; i++) {
            char c = glob.charAt(i);
            switch (c) {
                case '*' -> {
                    if (i + 1 < n && glob.charAt(i + 1) == '*') {
                        while (i + 1 < n && glob.charAt(i + 1) == '*') {
                            i++;
                        }
                        if (i + 1 < n && glob.charAt(i + 1) == '/') {
                            i++;
                            re.append("(?:.*/)?"); // **/ — any folders, or none
                        } else {
                            re.append(".*");
                        }
                    } else {
                        re.append("[^/]*");
                    }
                }
                case '?' -> re.append("[^/]");
                case '{' -> {
                    depth++;
                    re.append("(?:");
                }
                case '}' -> {
                    if (depth > 0) {
                        depth--;
                        re.append(')');
                    } else {
                        re.append("\\}");
                    }
                }
                case ',' -> re.append(depth > 0 ? "|" : ",");
                case '[' -> {
                    int close = glob.indexOf(']', i + 2);
                    if (close < 0) {
                        re.append("\\[");
                    } else {
                        re.append('[');
                        int j = i + 1;
                        if (glob.charAt(j) == '!' || glob.charAt(j) == '^') {
                            re.append('^');
                            j++;
                        }
                        for (; j < close; j++) {
                            char k = glob.charAt(j);
                            if (k == '\\' || k == '[' || k == '&' || k == '^') {
                                re.append('\\');
                            }
                            re.append(k);
                        }
                        re.append(']');
                        i = close;
                    }
                }
                default -> {
                    if (c >= 128 || Character.isLetterOrDigit(c) || c == '/' || c == '_' || c == ' ') {
                        re.append(c); // a non-ASCII character is never a regex metacharacter
                    } else {
                        re.append('\\').append(c);
                    }
                }
            }
        }
        if (depth != 0) {
            return null;
        }
        try {
            return Pattern.compile(re.toString());
        } catch (IllegalArgumentException e) {
            return null;
        }
    }
}

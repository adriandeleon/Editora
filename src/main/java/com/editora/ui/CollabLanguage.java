package com.editora.ui;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.logging.Level;
import java.util.logging.Logger;

import javafx.animation.PauseTransition;
import javafx.util.Duration;

import com.editora.collab.GuestEndpoint;
import com.editora.collab.HostEndpoint;
import com.editora.fold.FoldRegions;
import com.editora.lsp.LspManager;
import com.editora.lsp.RemoteDocument;
import com.editora.lsp.RemoteDocument.Feature;
import com.editora.lsp.SymbolNode;
import com.editora.perf.OffFx;
import com.editora.text.LspDiagnostic;
import com.editora.text.LspTextEdit;
import com.editora.text.OccurrenceSpan;
import com.editora.text.SemanticToken;
import com.editora.web.LivePreviewServer;
import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import org.eclipse.lsp4j.CompletionItem;
import org.eclipse.lsp4j.SignatureHelp;
import org.eclipse.lsp4j.jsonrpc.json.MessageJsonHandler;
import org.fxmisc.richtext.CodeArea;
import org.fxmisc.richtext.model.TwoDimensional.Bias;
import org.jspecify.annotations.Nullable;

/**
 * A shared file's language features for its guests, answered by the host's language server (phase 3c of live
 * collaboration). {@link Host} answers the guests' questions about one of the host's shared buffers with the host's
 * {@link LspManager}; {@link Guest} is a guest's copy as a {@link RemoteDocument}, so the guest's editor asks about
 * it as about a file of its own and gets the host's answers.
 *
 * <p>Positions travel as offsets in the shared document: the guest asks only once the host has its edits, the host
 * carries the question's positions past newer edits and answers on its document as it is then, and the guest carries
 * the answer's positions past the edits it has made since ({@link GuestEndpoint.Positions}). Only questions that
 * read are answered: nothing a guest asks changes a file.
 *
 * <p>A target outside the shared files (a library's source) is sent as text, read-only, and only when it is a
 * library's — under a dependency or toolchain folder, or ignored under the project — and not a secret.
 */
final class CollabLanguage {

    private static final Logger LOG = Logger.getLogger(CollabLanguage.class.getName());

    /** The lsp4j types as JSON, as a server writes them. */
    static final Gson GSON = new MessageJsonHandler(Map.of()).getGson();

    /** How long the host waits for its server before telling the guest there is no answer. */
    static final Duration ANSWER_WAIT = Duration.seconds(20);

    /** The largest library text sent to a guest. */
    static final long MAX_LIBRARY = 4L * 1024 * 1024;

    /** Questions that are not one of the features: resolving a completion item, a library's text. */
    static final String RESOLVE = "RESOLVE";

    static final String RESOLVE_DOC = "RESOLVE_DOC";
    static final String LIBRARY = "LIBRARY";

    /** How a library text a guest was pointed at is named: {@code editora-collab:<n>/<file name>}. */
    static final String LIBRARY_SCHEME = "editora-collab:";

    private CollabLanguage() {}

    // ---- positions --------------------------------------------------------------------------------------------------

    /** The offset of a 0-based line and column of {@code area}, clamped into the text. */
    static int offset(CodeArea area, int line, int column) {
        int lines = area.getParagraphs().size();
        if (line < 0 || lines == 0) {
            return 0;
        }
        if (line >= lines) {
            return area.getLength();
        }
        return area.getAbsolutePosition(line, Math.max(0, Math.min(column, area.getParagraphLength(line))));
    }

    /** The 0-based line and column of offset {@code offset} of {@code area}, clamped into the text. */
    static int[] lineColumn(CodeArea area, int offset) {
        var p = area.offsetToPosition(Math.max(0, Math.min(offset, area.getLength())), Bias.Forward);
        return new int[] {p.getMajor(), p.getMinor()};
    }

    /** Every lsp4j position ({@code {"line","character"}}) in {@code json} as an offset of {@code area} ({@code {"o"}}). */
    static JsonElement toOffsets(JsonElement json, CodeArea area) {
        if (json.isJsonArray()) {
            JsonArray out = new JsonArray();
            json.getAsJsonArray().forEach(e -> out.add(toOffsets(e, area)));
            return out;
        }
        if (!json.isJsonObject()) {
            return json;
        }
        JsonObject o = json.getAsJsonObject();
        if (o.size() == 2 && isInt(o.get("line")) && isInt(o.get("character"))) {
            JsonObject at = new JsonObject();
            at.addProperty(
                    "o",
                    offset(area, o.get("line").getAsInt(), o.get("character").getAsInt()));
            return at;
        }
        JsonObject out = new JsonObject();
        // An item's data is the server's own, sent back as it was when the item is resolved: never rewritten.
        o.entrySet()
                .forEach(e ->
                        out.add(e.getKey(), DATA.equals(e.getKey()) ? e.getValue() : toOffsets(e.getValue(), area)));
        return out;
    }

    /**
     * {@link #toOffsets} undone on the guest: every {@code {"o"}} carried into this document and made an lsp4j
     * position again; null when one does not fit.
     */
    static @Nullable JsonElement toPositions(JsonElement json, GuestEndpoint.Positions positions, CodeArea area) {
        if (json.isJsonArray()) {
            JsonArray out = new JsonArray();
            for (JsonElement e : json.getAsJsonArray()) {
                JsonElement local = toPositions(e, positions, area);
                if (local == null) {
                    return null;
                }
                out.add(local);
            }
            return out;
        }
        if (!json.isJsonObject()) {
            return json;
        }
        JsonObject o = json.getAsJsonObject();
        if (o.size() == 1 && isInt(o.get("o"))) {
            int local = positions.local(o.get("o").getAsInt(), false);
            if (local < 0) {
                return null;
            }
            int[] lc = lineColumn(area, local);
            JsonObject p = new JsonObject();
            p.addProperty("line", lc[0]);
            p.addProperty("character", lc[1]);
            return p;
        }
        JsonObject out = new JsonObject();
        for (var e : o.entrySet()) {
            JsonElement local = DATA.equals(e.getKey()) ? e.getValue() : toPositions(e.getValue(), positions, area);
            if (local == null) {
                return null;
            }
            out.add(e.getKey(), local);
        }
        return out;
    }

    /** The field of an lsp4j item that holds the server's own data. */
    private static final String DATA = "data";

    private static boolean isInt(@Nullable JsonElement e) {
        return e != null && e.isJsonPrimitive() && e.getAsJsonPrimitive().isNumber();
    }

    private static int intOf(JsonObject o, String key, int otherwise) {
        JsonElement e = o.get(key);
        return isInt(e) ? e.getAsInt() : otherwise;
    }

    private static @Nullable String stringOf(JsonObject o, String key) {
        JsonElement e = o.get(key);
        return e != null && e.isJsonPrimitive() && e.getAsJsonPrimitive().isString() ? e.getAsString() : null;
    }

    private static boolean boolOf(JsonObject o, String key) {
        JsonElement e = o.get(key);
        return e != null && e.isJsonPrimitive() && e.getAsJsonPrimitive().isBoolean() && e.getAsBoolean();
    }

    private static JsonArray arrayOf(JsonObject o, String key) {
        JsonElement e = o.get(key);
        return e != null && e.isJsonArray() ? e.getAsJsonArray() : new JsonArray();
    }

    private static @Nullable JsonObject parse(String json) {
        try {
            JsonElement e = JsonParser.parseString(json);
            return e.isJsonObject() ? e.getAsJsonObject() : null;
        } catch (RuntimeException malformed) {
            return null;
        }
    }

    // ---- the libraries a guest may read -----------------------------------------------------------------------------

    /**
     * The files outside the shared ones that the host's server pointed a guest at, by number: only those can be read,
     * and only if they are a library's.
     */
    static final class Libraries {

        /**
         * Folder names whose files are a dependency's or a toolchain's, wherever they are. Not {@code .cache}: far
         * more than library sources is kept there.
         */
        static final Set<String> LIBRARY_FOLDERS = Set.of(
                "node_modules",
                ".m2",
                ".gradle",
                ".ivy2",
                ".cargo",
                ".rustup",
                "site-packages",
                "dist-packages",
                "typeshed",
                ".pyenv",
                ".nvm",
                ".sdkman",
                ".jkit");

        /** Folder names never read from, whatever else holds. */
        static final Set<String> NEVER = Set.of(".git", ".hg", ".svn", ".ssh", ".gnupg", ".aws", ".kube", ".docker");

        /**
         * The extensions of the source files a server points at in a library. Configuration ({@code .properties},
         * {@code .xml}, {@code .toml}, {@code .json}…) is never one: in those folders it holds the host's credentials
         * ({@code ~/.gradle/gradle.properties}, {@code ~/.m2/settings.xml}, {@code ~/.cargo/credentials.toml}).
         */
        static final Set<String> SOURCE_EXTENSIONS = Set.of(
                "java", "kt", "kts", "scala", "sc", "groovy", "clj", "cljs", "cljc", "js", "mjs", "cjs", "jsx", "ts",
                "mts", "cts", "tsx", "py", "pyi", "rs", "go", "c", "h", "cc", "cpp", "cxx", "hpp", "hh", "hxx", "inl",
                "m", "mm", "swift", "rb", "php", "cs", "fs", "lua", "dart", "ex", "exs", "erl", "hrl", "hs", "ml",
                "mli", "zig", "nim", "jl", "vue", "svelte", "proto");

        /** Credential stores by name, refused even if a server pointed at one. */
        static final Set<String> CREDENTIALS = Set.of(
                "gradle.properties",
                "settings.xml",
                "settings-security.xml",
                "credentials",
                "credentials.toml",
                ".credentials.toml",
                ".npmrc",
                ".yarnrc",
                ".yarnrc.yml",
                ".pypirc",
                ".netrc",
                ".git-credentials");

        private final Map<Integer, Path> byNumber = new HashMap<>();
        private final Map<Path, Integer> numbers = new HashMap<>();

        /** The URI a guest reads {@code file} by, once {@link #readable} said it may. */
        String uriOf(Path file) {
            Path key = file.toAbsolutePath().normalize();
            Integer n = numbers.computeIfAbsent(key, k -> {
                int next = byNumber.size() + 1;
                byNumber.put(next, k);
                return next;
            });
            Path name = key.getFileName();
            return LIBRARY_SCHEME + n + "/" + (name == null ? "" : name);
        }

        /** The file {@code uri} names, if this session handed it out. */
        @Nullable
        Path fileOf(String uri) {
            if (!uri.startsWith(LIBRARY_SCHEME)) {
                return null;
            }
            String rest = uri.substring(LIBRARY_SCHEME.length());
            int slash = rest.indexOf('/');
            try {
                return byNumber.get(Integer.parseInt(slash < 0 ? rest : rest.substring(0, slash)));
            } catch (NumberFormatException e) {
                return null;
            }
        }

        /**
         * Whether {@code file} is a library's source: a source file ({@link #SOURCE_EXTENSIONS}) under a dependency
         * or toolchain folder or the running JDK — not a secret or a credential store, nor in a folder of
         * credentials. A project file outside a dependency folder never is: the shared ones are opened as documents,
         * and the others are what the share hides (Git-ignored files). Pure on the path's names; the read checks it
         * is a regular file and not a link.
         */
        boolean readable(Path file) {
            Path p = file.toAbsolutePath().normalize();
            Path name = p.getFileName();
            if (name == null || LivePreviewServer.isSecretName(name.toString())) {
                return false;
            }
            String lower = name.toString().toLowerCase(java.util.Locale.ROOT);
            int dot = lower.lastIndexOf('.');
            if (CREDENTIALS.contains(lower) || dot < 0 || !SOURCE_EXTENSIONS.contains(lower.substring(dot + 1))) {
                return false;
            }
            boolean library = false;
            for (Path segment : p) {
                String s = segment.toString().toLowerCase(java.util.Locale.ROOT); // .SSH is .ssh on macOS and Windows
                if (NEVER.contains(s) || s.equals(".env") || s.startsWith(".env.")) {
                    return false;
                }
                library |= LIBRARY_FOLDERS.contains(s);
            }
            String javaHome = System.getProperty("java.home");
            if (javaHome != null
                    && p.startsWith(Path.of(javaHome).toAbsolutePath().normalize())) {
                library = true;
            }
            return library;
        }

        /**
         * Reads {@code file} off the FX thread for a guest; null if it is not a regular file, is a link, is big, or is
         * somewhere else once links on its way are followed (a linked folder in {@code node_modules} pointing at
         * {@code ~/.ssh}) and not a library's there.
         */
        void read(Path file, Consumer<@Nullable String> cb) {
            OffFx.then(
                    "CollabLanguage.read",
                    () -> {
                        if (!Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS)
                                || !readable(file.toRealPath())
                                || Files.size(file) > MAX_LIBRARY) {
                            return null;
                        }
                        try {
                            return Files.readString(file);
                        } catch (IOException | RuntimeException e) {
                            return null; // not text
                        }
                    },
                    a -> cb.accept(a.ok() ? a.value() : null));
        }
    }

    // ---- the host ---------------------------------------------------------------------------------------------------

    /** Answers the guests' questions about one shared buffer with the host's language server. FX thread. */
    static final class Host implements HostEndpoint.Language {

        private final LspManager lsp;
        private final Path file;
        private final CodeArea area;
        private final @Nullable CollabShareRules rules;
        private final Libraries libraries;

        Host(LspManager lsp, Path file, CodeArea area, @Nullable CollabShareRules rules, Libraries libraries) {
            this.lsp = lsp;
            this.file = file;
            this.area = area;
            this.rules = rules;
            this.libraries = libraries;
        }

        @Override
        public @Nullable String state() {
            JsonObject o = new JsonObject();
            boolean on = lsp.isManaged(file);
            String id = on ? lsp.managedServerId(file) : null;
            if (id != null) {
                o.addProperty("server", id);
            }
            JsonArray features = new JsonArray();
            if (on) {
                for (Feature f : supported()) {
                    features.add(f.name());
                }
                o.addProperty("trigger", chars(lsp.triggerCharacters(file)));
                o.addProperty("signature", chars(lsp.signatureTriggerCharacters(file)));
            }
            o.add("features", features);
            JsonArray problems = new JsonArray();
            for (LspDiagnostic d : lsp.diagnosticsOf(file)) {
                JsonObject p = new JsonObject();
                p.addProperty("s", offset(area, d.startLine(), d.startCol()));
                p.addProperty("e", offset(area, d.endLine(), d.endCol()));
                p.addProperty("v", d.severity().name());
                p.addProperty("m", d.message());
                if (d.code() != null) {
                    p.addProperty("c", d.code());
                }
                p.addProperty("src", d.source());
                if (d.href() != null) {
                    p.addProperty("h", d.href());
                }
                p.addProperty("u", d.unnecessary());
                p.addProperty("d", d.deprecated());
                problems.add(p);
            }
            o.add("problems", problems);
            return o.toString();
        }

        private Set<Feature> supported() {
            Set<Feature> f = EnumSet.of(Feature.HOVER, Feature.COMPLETION, Feature.DEFINITION);
            if (lsp.supportsSignatureHelp(file)) f.add(Feature.SIGNATURE_HELP);
            if (lsp.supportsDeclaration(file)) f.add(Feature.DECLARATION);
            if (lsp.supportsTypeDefinition(file)) f.add(Feature.TYPE_DEFINITION);
            if (lsp.supportsImplementation(file)) f.add(Feature.IMPLEMENTATION);
            if (lsp.supportsReferences(file)) f.add(Feature.REFERENCES);
            if (lsp.supportsDocumentHighlight(file)) f.add(Feature.HIGHLIGHTS);
            if (lsp.supportsDocumentSymbols(file)) f.add(Feature.SYMBOLS);
            if (lsp.supportsFoldingRanges(file)) f.add(Feature.FOLDING);
            if (lsp.supportsSemanticTokens(file)) f.add(Feature.SEMANTIC_TOKENS);
            if (lsp.supportsInlayHints(file)) f.add(Feature.INLAY_HINTS);
            return f;
        }

        private static String chars(Set<Character> cs) {
            StringBuilder b = new StringBuilder();
            cs.forEach(b::append);
            return b.toString();
        }

        @Override
        public void ask(String peer, String what, int[] at, String args, Consumer<@Nullable String> reply) {
            JsonObject a = parse(args);
            if (a == null || !lsp.isManaged(file)) {
                reply.accept(null);
                return;
            }
            // A server that never answers must not hold the guest's question forever (its limit counts it).
            PauseTransition wait = new PauseTransition(ANSWER_WAIT);
            boolean[] done = new boolean[1];
            Consumer<@Nullable JsonObject> answer = result -> {
                if (!done[0]) {
                    done[0] = true;
                    wait.stop();
                    reply.accept(result == null ? null : result.toString());
                }
            };
            wait.setOnFinished(e -> answer.accept(null));
            wait.play();
            int[] lc = at.length > 0 ? lineColumn(area, at[0]) : new int[] {0, 0};
            switch (what) {
                case "HOVER" ->
                    lsp.hover(
                            file,
                            lc[0],
                            lc[1],
                            text -> answer.accept(object("text", text)),
                            failure -> answer.accept(object("failure", failure)));
                case "COMPLETION" ->
                    lsp.completionItems(
                            file, lc[0], lc[1], intOf(a, "kind", 1), stringOf(a, "trigger"), (items, incomplete) -> {
                                JsonObject o = new JsonObject();
                                o.add("items", toOffsets(GSON.toJsonTree(items), area));
                                o.addProperty("incomplete", incomplete);
                                answer.accept(o);
                            });
                case RESOLVE -> {
                    CompletionItem item = item(a);
                    if (item == null) {
                        answer.accept(null);
                    } else {
                        lsp.resolveCompletion(file, item, edits -> answer.accept(edits(edits)));
                    }
                }
                case RESOLVE_DOC -> {
                    CompletionItem item = item(a);
                    if (item == null) {
                        answer.accept(null);
                    } else {
                        lsp.resolveCompletionDoc(file, item, doc -> answer.accept(object("text", doc)));
                    }
                }
                case "SIGNATURE_HELP" -> {
                    SignatureHelp active = null;
                    try {
                        active = a.has("active") ? GSON.fromJson(a.get("active"), SignatureHelp.class) : null;
                    } catch (RuntimeException malformed) {
                        // asked as if there were none
                    }
                    lsp.signatureHelp(
                            file, lc[0], lc[1], stringOf(a, "trigger"), boolOf(a, "retrigger"), active, help -> {
                                JsonObject o = new JsonObject();
                                if (help != null) {
                                    o.add("help", GSON.toJsonTree(help));
                                }
                                answer.accept(o);
                            });
                }
                case "DEFINITION" -> lsp.definition(file, lc[0], lc[1], t -> targets(t, answer));
                case "DECLARATION" -> lsp.declaration(file, lc[0], lc[1], t -> targets(t, answer));
                case "TYPE_DEFINITION" -> lsp.typeDefinition(file, lc[0], lc[1], t -> targets(t, answer));
                case "IMPLEMENTATION" -> lsp.implementation(file, lc[0], lc[1], t -> targets(t, answer));
                case "REFERENCES" -> lsp.references(file, lc[0], lc[1], t -> targets(t, answer));
                case LIBRARY -> library(stringOf(a, "uri"), text -> answer.accept(object("text", text)));
                case "HIGHLIGHTS" ->
                    lsp.documentHighlights(file, lc[0], lc[1], spans -> {
                        JsonArray out = new JsonArray();
                        for (OccurrenceSpan s : spans) {
                            JsonArray span = new JsonArray();
                            span.add(offset(area, s.startLine(), s.startCol()));
                            span.add(offset(area, s.endLine(), s.endCol()));
                            span.add(s.write());
                            out.add(span);
                        }
                        answer.accept(object("spans", out));
                    });
                case "SYMBOLS" ->
                    lsp.documentSymbols(file, symbols -> answer.accept(object("symbols", symbols(symbols))));
                case "FOLDING" ->
                    lsp.foldingRanges(file, regions -> {
                        JsonArray out = new JsonArray();
                        for (FoldRegions.Region r : regions) {
                            JsonArray region = new JsonArray();
                            region.add(offset(area, r.startLine(), 0));
                            region.add(offset(area, r.endLine(), 0));
                            out.add(region);
                        }
                        answer.accept(object("regions", out));
                    });
                case "SEMANTIC_TOKENS" -> {
                    int[] end = lineColumn(area, at.length > 1 ? at[1] : area.getLength());
                    lsp.requestSemanticTokens(file, lc[0], end[0], lineCount(), lastLineLength(), tokens -> {
                        JsonArray out = new JsonArray();
                        for (SemanticToken t : tokens) {
                            JsonArray token = new JsonArray();
                            token.add(offset(area, t.line(), t.startChar()));
                            token.add(t.length());
                            token.add(t.cssClasses());
                            out.add(token);
                        }
                        answer.accept(object("tokens", out));
                    });
                }
                case "INLAY_HINTS" -> {
                    int[] end = lineColumn(area, at.length > 1 ? at[1] : area.getLength());
                    lsp.requestInlayHints(file, lc[0], end[0], lineCount(), lastLineLength(), hints -> {
                        JsonArray out = new JsonArray();
                        for (LspManager.InlayHintSpan h : hints) {
                            JsonObject hint = new JsonObject();
                            hint.addProperty("o", offset(area, h.line(), h.col()));
                            hint.addProperty("label", h.label());
                            hint.addProperty("p", h.parameter());
                            hint.addProperty("pl", h.paddingLeft());
                            hint.addProperty("pr", h.paddingRight());
                            if (h.tooltip() != null) {
                                hint.addProperty("tip", h.tooltip());
                            }
                            JsonObject e = edits(h.edits());
                            hint.add("edits", e.get("edits"));
                            out.add(hint);
                        }
                        answer.accept(object("hints", out));
                    });
                }
                default -> answer.accept(null); // not a question a guest may ask
            }
        }

        private int lineCount() {
            return Math.max(1, area.getParagraphs().size());
        }

        private int lastLineLength() {
            return area.getParagraphLength(lineCount() - 1);
        }

        private static @Nullable CompletionItem item(JsonObject a) {
            try {
                return a.has("item") ? GSON.fromJson(a.get("item"), CompletionItem.class) : null;
            } catch (RuntimeException malformed) {
                return null;
            }
        }

        private JsonObject edits(List<LspTextEdit> edits) {
            JsonArray out = new JsonArray();
            for (LspTextEdit e : edits) {
                JsonArray edit = new JsonArray();
                edit.add(offset(area, e.startLine(), e.startCol()));
                edit.add(offset(area, e.endLine(), e.endCol()));
                edit.add(e.newText());
                out.add(edit);
            }
            return object("edits", out);
        }

        private JsonArray symbols(List<SymbolNode> symbols) {
            JsonArray out = new JsonArray();
            for (SymbolNode s : symbols) {
                JsonObject o = new JsonObject();
                o.addProperty("name", s.name());
                o.addProperty("detail", s.detail());
                o.addProperty("kind", s.kind());
                o.addProperty("l", offset(area, s.line(), 0));
                o.addProperty("e", offset(area, s.endLine(), 0));
                o.add("children", symbols(s.children()));
                out.add(o);
            }
            return out;
        }

        /**
         * Each target as the guest can follow it — here, in another shared file, or a library's text — else left
         * out. Whether a file is shared reads the project's ignore files, so that is looked at off the FX thread.
         */
        private void targets(List<LspManager.Target> targets, Consumer<@Nullable JsonObject> answer) {
            Path self = file.toAbsolutePath().normalize();
            List<LspManager.Target> here = new ArrayList<>();
            List<LspManager.Target> elsewhere = new ArrayList<>();
            for (LspManager.Target t : targets) {
                Path f = t.file();
                (f != null && f.toAbsolutePath().normalize().equals(self) ? here : elsewhere).add(t);
            }
            CollabShareRules r = rules;
            OffFx.then(
                    "CollabLanguage.targets",
                    () -> {
                        List<@Nullable String> docs = new ArrayList<>();
                        List<Boolean> readable = new ArrayList<>();
                        for (LspManager.Target t : elsewhere) {
                            Path f = t.file();
                            String doc = f == null || r == null ? null : r.sharedIdOf(f);
                            docs.add(doc);
                            readable.add(f != null && doc == null && libraries.readable(f));
                        }
                        return new Classified(docs, readable);
                    },
                    a -> {
                        if (!a.ok() || a.value() == null) {
                            answer.accept(null);
                            return;
                        }
                        Classified c = a.value();
                        JsonArray out = new JsonArray();
                        for (LspManager.Target t : here) { // on the text as it is now, as the reply says
                            JsonObject o = new JsonObject();
                            o.addProperty("o", offset(area, t.line(), t.character()));
                            out.add(o);
                        }
                        for (int k = 0; k < elsewhere.size(); k++) {
                            LspManager.Target t = elsewhere.get(k);
                            JsonObject o = new JsonObject();
                            String uri = t.classFileUri();
                            String doc = c.docs().get(k);
                            Path f = t.file();
                            if (f == null && uri != null && uri.startsWith("jdt://")) {
                                o.addProperty("lib", uri);
                            } else if (doc != null) {
                                o.addProperty("doc", doc);
                            } else if (f != null && c.readable().get(k)) {
                                o.addProperty("lib", libraries.uriOf(f));
                            } else {
                                continue; // not the guest's to read
                            }
                            o.addProperty("line", t.line());
                            o.addProperty("ch", t.character());
                            out.add(o);
                        }
                        answer.accept(object("targets", out));
                    });
        }

        /** Which of the other files are shared (their ids), and which are a library's text a guest may read. */
        private record Classified(List<@Nullable String> docs, List<Boolean> readable) {}

        private void library(@Nullable String uri, Consumer<@Nullable String> cb) {
            if (uri == null) {
                cb.accept(null);
            } else if (uri.startsWith("jdt://")) {
                lsp.classFileContents(file, uri, cb::accept);
            } else {
                Path f = libraries.fileOf(uri);
                if (f == null || !libraries.readable(f)) {
                    cb.accept(null);
                } else {
                    libraries.read(f, cb);
                }
            }
        }

        private static JsonObject object(String key, @Nullable Object value) {
            JsonObject o = new JsonObject();
            if (value instanceof JsonElement e) {
                o.add(key, e);
            } else if (value != null) {
                o.add(key, new JsonPrimitive(value.toString()));
            }
            return o;
        }
    }

    // ---- the guest --------------------------------------------------------------------------------------------------

    /** A guest's copy of a shared file, answered by the host's language server. FX thread. */
    static final class Guest implements RemoteDocument {

        private final CodeArea area;
        private final Supplier<@Nullable GuestEndpoint> endpoint;
        /** A shared file's id → the made-up path its copy is known by here (open or not). */
        private final Function<String, Path> pathOf;

        private final Path self;
        /** Told when the host's server said something new: true when what it answers changed, not just problems. */
        private final Consumer<Boolean> changed;

        private Set<Feature> features = EnumSet.noneOf(Feature.class);
        private @Nullable String serverId;
        private Set<Character> trigger = Set.of();
        private Set<Character> signature = Set.of();
        private List<LspDiagnostic> problems = List.of();

        Guest(
                CodeArea area,
                Supplier<@Nullable GuestEndpoint> endpoint,
                Function<String, Path> pathOf,
                Path self,
                Consumer<Boolean> changed) {
            this.area = area;
            this.endpoint = endpoint;
            this.pathOf = pathOf;
            this.self = self;
            this.changed = changed;
        }

        /** What the host's server says about the document now ({@link HostEndpoint.Language#state()}). */
        void language(String state, GuestEndpoint.Positions positions) {
            JsonObject o = parse(state);
            if (o == null) {
                return;
            }
            Set<Feature> f = EnumSet.noneOf(Feature.class);
            for (JsonElement e : arrayOf(o, "features")) {
                try {
                    f.add(Feature.valueOf(e.getAsString()));
                } catch (RuntimeException unknown) {
                    // a feature a newer host answers: not asked
                }
            }
            String id = stringOf(o, "server");
            Set<Character> t = charSet(stringOf(o, "trigger"));
            Set<Character> sig = charSet(stringOf(o, "signature"));
            boolean answersChanged = !f.equals(features)
                    || !java.util.Objects.equals(id, serverId)
                    || !t.equals(trigger)
                    || !sig.equals(signature);
            features = f;
            serverId = id;
            trigger = t;
            signature = sig;
            List<LspDiagnostic> found = new ArrayList<>();
            for (JsonElement e : arrayOf(o, "problems")) {
                if (!e.isJsonObject()) {
                    continue;
                }
                JsonObject p = e.getAsJsonObject();
                int s = positions.local(intOf(p, "s", -1), false);
                int end = positions.local(intOf(p, "e", -1), false);
                if (s < 0 || end < 0) {
                    continue;
                }
                int[] a = lineColumn(area, s);
                int[] b = lineColumn(area, Math.max(s, end));
                LspDiagnostic.Severity severity;
                try {
                    severity = LspDiagnostic.Severity.valueOf(String.valueOf(stringOf(p, "v")));
                } catch (IllegalArgumentException unknown) {
                    severity = LspDiagnostic.Severity.INFO;
                }
                String message = stringOf(p, "m");
                String source = stringOf(p, "src");
                found.add(new LspDiagnostic(
                        a[0],
                        a[1],
                        b[0],
                        b[1],
                        severity,
                        message == null ? "" : message,
                        stringOf(p, "c"),
                        source == null ? "" : source,
                        stringOf(p, "h"),
                        boolOf(p, "u"),
                        boolOf(p, "d")));
            }
            problems = List.copyOf(found);
            changed.accept(answersChanged);
        }

        private static Set<Character> charSet(@Nullable String s) {
            Set<Character> out = new LinkedHashSet<>();
            if (s != null) {
                for (char c : s.toCharArray()) {
                    out.add(c);
                }
            }
            return Set.copyOf(out);
        }

        /**
         * Asks the host {@code what} at offsets {@code at} with {@code args}; {@code answer} gets the reply's JSON and
         * how to carry its positions here, or nothing (none came, or it does not fit) — then {@code none} runs.
         */
        private void ask(
                String what,
                int[] at,
                JsonObject args,
                BiConsumer<JsonObject, GuestEndpoint.Positions> answer,
                Runnable none) {
            GuestEndpoint e = endpoint.get();
            if (e == null) {
                none.run();
                return;
            }
            e.ask(what, at, args.toString(), a -> {
                JsonObject result = a == null ? null : parse(a.result());
                if (result == null || a == null) {
                    none.run();
                    return;
                }
                try {
                    answer.accept(result, a.positions());
                } catch (RuntimeException malformed) {
                    LOG.log(Level.FINE, "An answer about a shared file did not fit: " + malformed);
                    none.run();
                }
            });
        }

        private int[] at(int line, int character) {
            return new int[] {offset(area, line, character)};
        }

        @Override
        public boolean supports(Feature feature) {
            return features.contains(feature);
        }

        @Override
        public @Nullable String serverId() {
            return serverId;
        }

        @Override
        public Set<Character> triggerCharacters() {
            return trigger;
        }

        @Override
        public Set<Character> signatureTriggerCharacters() {
            return signature;
        }

        @Override
        public List<LspDiagnostic> diagnostics() {
            return problems;
        }

        @Override
        public void hover(int line, int character, Consumer<String> cb, Consumer<String> onFailure) {
            ask(
                    Feature.HOVER.name(),
                    at(line, character),
                    new JsonObject(),
                    (r, p) -> {
                        String failure = stringOf(r, "failure");
                        if (failure != null) {
                            onFailure.accept(failure);
                        } else {
                            String text = stringOf(r, "text");
                            cb.accept(text == null ? "" : text);
                        }
                    },
                    () -> cb.accept(""));
        }

        @Override
        public Runnable completion(
                int line,
                int character,
                int triggerKind,
                @Nullable String triggerCharacter,
                BiConsumer<List<CompletionItem>, Boolean> cb) {
            boolean[] cancelled = new boolean[1];
            JsonObject args = new JsonObject();
            args.addProperty("kind", triggerKind);
            if (triggerCharacter != null) {
                args.addProperty("trigger", triggerCharacter);
            }
            ask(
                    Feature.COMPLETION.name(),
                    at(line, character),
                    args,
                    (r, p) -> {
                        if (cancelled[0]) {
                            return;
                        }
                        JsonElement items = r.get("items");
                        JsonElement local = items == null ? null : toPositions(items, p, area);
                        List<CompletionItem> list = new ArrayList<>();
                        if (local != null && local.isJsonArray()) {
                            for (JsonElement e : local.getAsJsonArray()) {
                                CompletionItem item = GSON.fromJson(e, CompletionItem.class);
                                if (item != null) {
                                    list.add(item);
                                }
                            }
                        }
                        cb.accept(list, boolOf(r, "incomplete"));
                    },
                    () -> {
                        if (!cancelled[0]) {
                            cb.accept(List.of(), false);
                        }
                    });
            return () -> cancelled[0] = true;
        }

        @Override
        public void resolveCompletion(CompletionItem item, Consumer<List<LspTextEdit>> cb) {
            JsonObject args = new JsonObject();
            args.add("item", GSON.toJsonTree(item));
            ask(
                    RESOLVE,
                    new int[0],
                    args,
                    (r, p) -> cb.accept(edits(arrayOf(r, "edits"), p)),
                    () -> cb.accept(List.of()));
        }

        private List<LspTextEdit> edits(JsonArray edits, GuestEndpoint.Positions p) {
            List<LspTextEdit> out = new ArrayList<>();
            for (JsonElement e : edits) {
                JsonArray edit = e.getAsJsonArray();
                int s = p.local(edit.get(0).getAsInt(), false);
                int end = p.local(edit.get(1).getAsInt(), false);
                if (s < 0 || end < s) {
                    return List.of(); // one that does not fit: none, rather than some
                }
                int[] a = lineColumn(area, s);
                int[] b = lineColumn(area, end);
                out.add(new LspTextEdit(a[0], a[1], b[0], b[1], edit.get(2).getAsString()));
            }
            return out;
        }

        @Override
        public void resolveCompletionDoc(CompletionItem item, Consumer<@Nullable String> cb) {
            JsonObject args = new JsonObject();
            args.add("item", GSON.toJsonTree(item));
            ask(RESOLVE_DOC, new int[0], args, (r, p) -> cb.accept(stringOf(r, "text")), () -> cb.accept(null));
        }

        @Override
        public void signatureHelp(
                int line,
                int character,
                @Nullable String triggerCharacter,
                boolean retrigger,
                @Nullable SignatureHelp active,
                Consumer<@Nullable SignatureHelp> cb) {
            JsonObject args = new JsonObject();
            if (triggerCharacter != null) {
                args.addProperty("trigger", triggerCharacter);
            }
            args.addProperty("retrigger", retrigger);
            if (active != null) {
                args.add("active", GSON.toJsonTree(active));
            }
            ask(
                    Feature.SIGNATURE_HELP.name(),
                    at(line, character),
                    args,
                    (r, p) -> cb.accept(r.has("help") ? GSON.fromJson(r.get("help"), SignatureHelp.class) : null),
                    () -> cb.accept(null));
        }

        @Override
        public void targets(Feature kind, int line, int character, Consumer<List<LspManager.Target>> cb) {
            ask(
                    kind.name(),
                    at(line, character),
                    new JsonObject(),
                    (r, p) -> {
                        List<LspManager.Target> out = new ArrayList<>();
                        for (JsonElement e : arrayOf(r, "targets")) {
                            JsonObject t = e.getAsJsonObject();
                            if (t.has("o")) {
                                int local = p.local(intOf(t, "o", -1), false);
                                if (local >= 0) {
                                    int[] lc = lineColumn(area, local);
                                    out.add(new LspManager.Target(self, lc[0], lc[1]));
                                }
                                continue;
                            }
                            int line0 = Math.max(0, intOf(t, "line", 0));
                            int ch = Math.max(0, intOf(t, "ch", 0));
                            String doc = stringOf(t, "doc");
                            String lib = stringOf(t, "lib");
                            if (doc != null) {
                                out.add(new LspManager.Target(pathOf.apply(doc), line0, ch));
                            } else if (lib != null) {
                                out.add(new LspManager.Target(null, line0, ch, lib));
                            }
                        }
                        cb.accept(out);
                    },
                    () -> cb.accept(List.of()));
        }

        @Override
        public void libraryText(String uri, Consumer<@Nullable String> cb) {
            JsonObject args = new JsonObject();
            args.addProperty("uri", uri);
            ask(LIBRARY, new int[0], args, (r, p) -> cb.accept(stringOf(r, "text")), () -> cb.accept(null));
        }

        @Override
        public void highlights(int line, int character, Consumer<List<OccurrenceSpan>> cb) {
            ask(
                    Feature.HIGHLIGHTS.name(),
                    at(line, character),
                    new JsonObject(),
                    (r, p) -> {
                        List<OccurrenceSpan> out = new ArrayList<>();
                        for (JsonElement e : arrayOf(r, "spans")) {
                            JsonArray s = e.getAsJsonArray();
                            int a = p.local(s.get(0).getAsInt(), false);
                            int b = p.local(s.get(1).getAsInt(), false);
                            if (a >= 0 && b >= a) {
                                int[] x = lineColumn(area, a);
                                int[] y = lineColumn(area, b);
                                out.add(new OccurrenceSpan(
                                        x[0], x[1], y[0], y[1], s.get(2).getAsBoolean()));
                            }
                        }
                        cb.accept(out);
                    },
                    () -> cb.accept(List.of()));
        }

        @Override
        public void symbols(Consumer<List<SymbolNode>> cb) {
            ask(
                    Feature.SYMBOLS.name(),
                    new int[0],
                    new JsonObject(),
                    (r, p) -> cb.accept(symbols(arrayOf(r, "symbols"), p)),
                    () -> cb.accept(List.of()));
        }

        private List<SymbolNode> symbols(JsonArray in, GuestEndpoint.Positions p) {
            List<SymbolNode> out = new ArrayList<>();
            for (JsonElement e : in) {
                JsonObject s = e.getAsJsonObject();
                int a = p.local(intOf(s, "l", -1), false);
                int b = p.local(intOf(s, "e", -1), false);
                if (a < 0 || b < 0) {
                    continue;
                }
                String name = stringOf(s, "name");
                String detail = stringOf(s, "detail");
                String kind = stringOf(s, "kind");
                out.add(new SymbolNode(
                        name == null ? "" : name,
                        detail == null ? "" : detail,
                        kind == null ? "" : kind,
                        lineColumn(area, a)[0],
                        lineColumn(area, Math.max(a, b))[0],
                        symbols(arrayOf(s, "children"), p)));
            }
            return out;
        }

        @Override
        public void folding(Consumer<List<FoldRegions.Region>> cb) {
            ask(
                    Feature.FOLDING.name(),
                    new int[0],
                    new JsonObject(),
                    (r, p) -> {
                        List<FoldRegions.Region> out = new ArrayList<>();
                        for (JsonElement e : arrayOf(r, "regions")) {
                            JsonArray region = e.getAsJsonArray();
                            int a = p.local(region.get(0).getAsInt(), false);
                            int b = p.local(region.get(1).getAsInt(), false);
                            int start = a < 0 ? -1 : lineColumn(area, a)[0];
                            int end = b < 0 ? -1 : lineColumn(area, b)[0];
                            if (start >= 0 && end > start) {
                                out.add(new FoldRegions.Region(start, end));
                            }
                        }
                        cb.accept(out);
                    },
                    () -> cb.accept(List.of()));
        }

        @Override
        public void semanticTokens(int startLine, int endLine, Consumer<List<SemanticToken>> cb) {
            ask(
                    Feature.SEMANTIC_TOKENS.name(),
                    new int[] {offset(area, startLine, 0), offset(area, endLine, Integer.MAX_VALUE)},
                    new JsonObject(),
                    (r, p) -> {
                        List<SemanticToken> out = new ArrayList<>();
                        for (JsonElement e : arrayOf(r, "tokens")) {
                            JsonArray t = e.getAsJsonArray();
                            int local = p.local(t.get(0).getAsInt(), true);
                            if (local >= 0) {
                                int[] lc = lineColumn(area, local);
                                out.add(new SemanticToken(
                                        lc[0],
                                        lc[1],
                                        t.get(1).getAsInt(),
                                        t.get(2).getAsString()));
                            }
                        }
                        cb.accept(out);
                    },
                    () -> cb.accept(List.of()));
        }

        @Override
        public void inlayHints(int startLine, int endLine, Consumer<List<LspManager.InlayHintSpan>> cb) {
            ask(
                    Feature.INLAY_HINTS.name(),
                    new int[] {offset(area, startLine, 0), offset(area, endLine, Integer.MAX_VALUE)},
                    new JsonObject(),
                    (r, p) -> {
                        List<LspManager.InlayHintSpan> out = new ArrayList<>();
                        for (JsonElement e : arrayOf(r, "hints")) {
                            JsonObject h = e.getAsJsonObject();
                            int local = p.local(intOf(h, "o", -1), false);
                            if (local < 0) {
                                continue;
                            }
                            int[] lc = lineColumn(area, local);
                            String label = stringOf(h, "label");
                            out.add(new LspManager.InlayHintSpan(
                                    lc[0],
                                    lc[1],
                                    label == null ? "" : label,
                                    boolOf(h, "p"),
                                    boolOf(h, "pl"),
                                    boolOf(h, "pr"),
                                    stringOf(h, "tip"),
                                    null,
                                    0,
                                    0,
                                    edits(arrayOf(h, "edits"), p)));
                        }
                        cb.accept(out);
                    },
                    () -> cb.accept(List.of()));
        }
    }
}

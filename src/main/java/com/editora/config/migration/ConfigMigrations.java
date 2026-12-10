package com.editora.config.migration;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.IntFunction;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.editora.base.Os;
import com.editora.command.KeymapManager;
import com.editora.command.UserKeyBindings;
import com.editora.config.PluginStore;
import com.editora.config.Settings;
import com.editora.macro.MacroIds;
import com.editora.perf.BlockingSites;
import com.editora.todo.TodoPattern;
import com.editora.todo.TodoPatterns;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.fasterxml.jackson.databind.node.TextNode;
import org.jspecify.annotations.Nullable;

/**
 * The config schema-migration engine. On load a file is parsed to a Jackson tree, its stored
 * {@code schemaVersion} is read, registered {@link Migration} steps are applied in sequence up to the
 * {@link ConfigSchema}'s current version, and the tree is then deserialized onto the defaults POJO. Files
 * newer than this build are backed up and skipped (defaults are used) so an older Editora never clobbers a
 * newer config. All methods are static and side-effect-free except {@link #readVersioned}/{@link #backup}.
 */
public final class ConfigMigrations {

    private static final Logger LOG = Logger.getLogger(ConfigMigrations.class.getName());

    /** Cap on how many numbered backups of one file we keep before reusing the last name. */
    private static final int MAX_BACKUPS = 20;

    private ConfigMigrations() {}

    /**
     * The schema version of a parsed tree: a bare array ⇒ {@code 0} (the legacy {@code recent-files.json}
     * form); an object's {@code schemaVersion} number if present; otherwise {@code assumedLegacy} (the
     * pre-versioning baseline).
     */
    public static int versionOf(JsonNode tree, int assumedLegacy) {
        if (tree == null || tree.isMissingNode() || tree.isNull()) {
            return assumedLegacy;
        }
        if (tree.isArray()) {
            return 0;
        }
        if (tree.isObject()) {
            JsonNode v = tree.get("schemaVersion");
            return v != null && v.isNumber() ? v.asInt() : assumedLegacy;
        }
        return assumedLegacy;
    }

    /**
     * Applies the migration chain for {@code schema} to {@code tree} and returns the migrated object with
     * its {@code schemaVersion} stamped to the current version. Throws {@link NewerThanSupportedException}
     * if the file is newer than this build supports.
     */
    public static ObjectNode upgrade(ConfigSchema schema, JsonNode tree, ObjectMapper mapper) {
        int current = schema.currentVersion();
        int stored = versionOf(tree, schema.versionWithoutMarker(tree));
        if (stored > current) {
            throw new NewerThanSupportedException(schema, stored, current);
        }
        JsonNode node = applySteps(tree, stored, current, schema::step);
        ObjectNode obj = node != null && node.isObject() ? (ObjectNode) node : mapper.createObjectNode();
        obj.put("schemaVersion", current);
        return obj;
    }

    /** Applies the {@code from → to} migration chain in order, one step per version. Pure. */
    static JsonNode applySteps(JsonNode tree, int from, int to, IntFunction<Migration> stepFor) {
        JsonNode node = tree;
        for (int v = from; v < to; v++) {
            Migration step = stepFor.apply(v);
            if (step == null) {
                throw new IllegalStateException("Missing migration v" + v + " -> v" + (v + 1));
            }
            node = step.apply(node);
        }
        return node;
    }

    /**
     * Reads {@code file} with {@code mapper}, migrating it to {@code schema}'s current version, then merges
     * the result onto {@code defaults}. Missing/unreadable/malformed ⇒ {@code defaults}; a file newer than
     * this build ⇒ backed up to {@code <name>.v<n>.bak} and {@code defaults} returned.
     */
    public static <T> T readVersioned(Path file, ObjectMapper mapper, T defaults, ConfigSchema schema) {
        return readVersioned(file, mapper, defaults, schema, problem -> {});
    }

    /**
     * As {@link #readVersioned(Path, ObjectMapper, Object, ConfigSchema)}, reporting anything that could not be
     * read as written to {@code problems} so the caller can tell the user and decide whether the file may be
     * saved again (see {@link ConfigLoadProblem#mustNotOverwrite}).
     *
     * <p>A value of the wrong type (a hand edit such as {@code "showMinimap": "yes"}) is <b>not</b> fatal: that
     * one top-level property keeps its default and every other property is still read. Jackson's bulk update
     * stops at the first bad value, which used to leave every later property — key bindings, API keys — at its
     * default and let the next save write that loss back to disk.
     */
    public static <T> T readVersioned(
            Path file, ObjectMapper mapper, T defaults, ConfigSchema schema, Consumer<ConfigLoadProblem> problems) {
        if (file == null) {
            return defaults;
        }
        BlockingSites.enter("readVersioned " + file.getFileName());
        restoreSetAsideCopy(file, mapper, defaults, schema, problems);
        if (!Files.isReadable(file)) {
            return defaults;
        }
        JsonNode tree;
        boolean bytesReplaced;
        try {
            Decoded decoded = decode(file);
            bytesReplaced = decoded.bytesReplaced();
            tree = mapper.readTree(decoded.text());
        } catch (IOException e) {
            // Unreadable, or not even valid JSON/TOML. Returning defaults means the next save writes an EMPTY
            // store straight over it — so preserve what's there first (see keepCorrupt).
            problems.accept(unreadable(file));
            return defaults;
        }
        if (!isStoreShape(tree, schema)) {
            // Empty, blank, or valid JSON that is not a store ("null", a string, a number). A store that
            // exists is never written empty, so this is damage — a write the OS never flushed before a power
            // cut, a sync tool's placeholder, an emptied buffer saved by another editor — not "no config
            // yet". Loading defaults in silence let the next save make the loss permanent.
            problems.accept(unreadable(file));
            return defaults;
        }
        ObjectNode migrated;
        try {
            migrated = upgrade(schema, tree, mapper);
        } catch (NewerThanSupportedException e) {
            problems.accept(new ConfigLoadProblem(
                    file, ConfigLoadProblem.Kind.NEWER_VERSION, List.of(), backupQuietly(file, e.storedVersion())));
            return defaults;
        } catch (RuntimeException e) {
            // A misconfigured migration: fall back to defaults rather than crash — but keep a copy first,
            // because the very next save overwrites the file.
            problems.accept(unreadable(file));
            return defaults;
        }
        if (bytesReplaced) {
            // The file loads, but not as written, and the next save makes the replacement permanent. Say so,
            // and keep the original bytes — except beside the Local History index, where any backup stops
            // blob collection (HistoryIndexGuard) although this index still lists every revision.
            problems.accept(new ConfigLoadProblem(
                    file,
                    ConfigLoadProblem.Kind.NOT_UTF8,
                    List.of(),
                    schema.keepsCopyOfUndecodableFile() ? keepCorrupt(file) : null));
        }
        try {
            return mapper.readerForUpdating(defaults).readValue(migrated);
        } catch (IOException | RuntimeException bulkFailure) {
            List<String> skipped = new ArrayList<>();
            T merged = readPropertyByProperty(mapper, defaults, migrated, skipped);
            if (!skipped.isEmpty()) {
                problems.accept(
                        new ConfigLoadProblem(file, ConfigLoadProblem.Kind.VALUES_SKIPPED, skipped, keepCorrupt(file)));
            }
            return merged;
        }
    }

    /**
     * Merges {@code migrated} onto {@code target} one top-level property at a time, so a property whose value
     * cannot be deserialized is skipped (its name added to {@code skipped}) without affecting the others. Only
     * used after the bulk update failed; properties that update already applied are simply applied again.
     */
    private static <T> T readPropertyByProperty(
            ObjectMapper mapper, T target, ObjectNode migrated, List<String> skipped) {
        T merged = target;
        for (Map.Entry<String, JsonNode> property : migrated.properties()) {
            ObjectNode single = mapper.createObjectNode();
            single.set(property.getKey(), property.getValue());
            try {
                merged = mapper.readerForUpdating(merged).readValue(single);
            } catch (IOException | RuntimeException badValue) {
                skipped.add(property.getKey());
            }
        }
        return merged;
    }

    /**
     * The text of a config file, decoded so that an encoding detail does not cost the whole file: a leading
     * UTF-8 byte-order mark (Windows Notepad's "UTF-8 with BOM", older PowerShell) is dropped, and a byte that
     * is not valid UTF-8 (a file saved as Windows-1252 with one accented name) becomes U+FFFD in that one value.
     *
     * <p>{@code Files.readString} throws on the stray byte, and a parser handed a {@code String} rejects the
     * BOM as an unexpected character. Either way the file used to read as unparseable, so every value in it
     * fell back to its default and the next save wrote those defaults over it.
     */
    public static String readText(Path file) throws IOException {
        return decode(file).text();
    }

    /** A config file's text and whether decoding it had to replace bytes that are not UTF-8. */
    private record Decoded(String text, boolean bytesReplaced) {}

    /** {@link #readText} for bytes already in hand (a store re-read in order to merge with it). */
    public static String decodeText(byte @Nullable [] bytes) {
        return decode(null, bytes).text();
    }

    private static Decoded decode(Path file) throws IOException {
        return decode(file, Files.readAllBytes(file));
    }

    private static Decoded decode(@Nullable Path file, byte @Nullable [] bytes) {
        String text = new String(bytes, StandardCharsets.UTF_8);
        boolean replaced = text.indexOf('\uFFFD') >= 0 && !isValidUtf8(bytes);
        if (replaced && file != null) {
            LOG.log(Level.WARNING, "Config file {0} is not valid UTF-8; the undecodable bytes were replaced", file);
        }
        return new Decoded(!text.isEmpty() && text.charAt(0) == '\uFEFF' ? text.substring(1) : text, replaced);
    }

    private static boolean isValidUtf8(byte @Nullable [] bytes) {
        try {
            StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(bytes));
            return true;
        } catch (CharacterCodingException malformed) {
            return false;
        }
    }

    /** {@code .v<n>.bak}, optionally numbered ({@code .v<n>.bak.2}): a file {@link #backup} moved aside. */
    private static final Pattern SET_ASIDE = Pattern.compile("\\.v(\\d+)\\.bak(\\.\\d+)?");

    /**
     * Brings back a copy of {@code file} that an older build moved aside, when this build can read it.
     *
     * <p>Running an older Editora once moves every store it does not understand to {@code <name>.v<n>.bak}
     * and starts that store from defaults. Going back to the newer build used to leave things that way for
     * good: the defaults file loads as a perfectly valid older config, and nothing ever read the
     * {@code .bak} again — preferences, key bindings, API keys, notes and projects stayed "lost" until the
     * user found the copies and renamed them by hand.
     *
     * <p>So, before a store is read: if a set-aside copy with a schema this build supports is beside it, and
     * the file in its place is absent, empty or still holds nothing but defaults, the copy is moved back
     * ({@link ConfigLoadProblem.Kind#NEWER_COPY_RESTORED}). When the file in its place has been changed, there
     * are two sets of data and no way to choose for the user; the file in use is loaded and the copy is
     * reported ({@link ConfigLoadProblem.Kind#NEWER_COPY_KEPT}). A copy newer than this build is left alone.
     * Called by {@link #readVersioned}; public for an owner that must decide something before it reads.
     */
    public static <T> void restoreSetAsideCopy(
            Path file, ObjectMapper mapper, T defaults, ConfigSchema schema, Consumer<ConfigLoadProblem> problems) {
        Path copy;
        try {
            copy = newestSetAsideCopy(file, schema.currentVersion());
        } catch (IOException | RuntimeException e) {
            return;
        }
        if (copy == null) {
            return;
        }
        try {
            if (holdsOnlyDefaults(file, mapper, defaults, schema)) {
                try {
                    Files.move(copy, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
                } catch (AtomicMoveNotSupportedException notAtomic) {
                    Files.move(copy, file, StandardCopyOption.REPLACE_EXISTING);
                }
                LOG.log(Level.INFO, "Restored config file {0} from {1}", new Object[] {file, copy});
                problems.accept(
                        new ConfigLoadProblem(file, ConfigLoadProblem.Kind.NEWER_COPY_RESTORED, List.of(), null));
            } else {
                problems.accept(new ConfigLoadProblem(file, ConfigLoadProblem.Kind.NEWER_COPY_KEPT, List.of(), copy));
            }
        } catch (IOException | RuntimeException e) {
            LOG.log(Level.WARNING, "Could not restore config file {0} from {1}: {2}", new Object[] {file, copy, e});
            problems.accept(new ConfigLoadProblem(file, ConfigLoadProblem.Kind.NEWER_COPY_KEPT, List.of(), copy));
        }
    }

    /**
     * The set-aside copy of {@code file} to restore: of those whose schema version this build supports, the
     * one with the newest version, then the one moved aside last. {@code null} when there is none.
     */
    static @Nullable Path newestSetAsideCopy(Path file, int currentVersion) throws IOException {
        Path dir = file.toAbsolutePath().getParent();
        if (dir == null || !Files.isDirectory(dir)) {
            return null;
        }
        String name = file.getFileName().toString();
        Path best = null;
        int bestVersion = -1;
        long bestTime = Long.MIN_VALUE;
        try (DirectoryStream<Path> copies = Files.newDirectoryStream(dir, name + ".v*.bak*")) {
            for (Path candidate : copies) {
                String suffix = candidate.getFileName().toString().substring(name.length());
                Matcher m = SET_ASIDE.matcher(suffix);
                if (!m.matches() || !Files.isRegularFile(candidate)) {
                    continue;
                }
                int version;
                try {
                    version = Integer.parseInt(m.group(1));
                } catch (NumberFormatException tooLong) {
                    continue;
                }
                if (version > currentVersion) {
                    continue; // still newer than this build: it stays where it is
                }
                long time = Files.getLastModifiedTime(candidate).toMillis();
                if (version > bestVersion || (version == bestVersion && time >= bestTime)) {
                    best = candidate;
                    bestVersion = version;
                    bestTime = time;
                }
            }
        }
        return best;
    }

    /**
     * Whether {@code file} is absent, has no content, or holds only values equal to {@code defaults}' —
     * apart from its version stamp and the keys the app maintains by itself
     * ({@link ConfigSchema#selfMaintainedKeys}). A file that cannot be parsed is not "only defaults".
     */
    static <T> boolean holdsOnlyDefaults(Path file, ObjectMapper mapper, T defaults, ConfigSchema schema)
            throws IOException {
        if (!Files.exists(file)) {
            return true;
        }
        String text = readText(file);
        if (text.isBlank()) {
            return true;
        }
        JsonNode live = mapper.readTree(text);
        if (live == null || !live.isObject()) {
            return false;
        }
        live = upgrade(schema, live, mapper);
        JsonNode pristine = mapper.readTree(mapper.writeValueAsBytes(defaults));
        for (Map.Entry<String, JsonNode> property : live.properties()) {
            String key = property.getKey();
            if ("schemaVersion".equals(key) || schema.selfMaintainedKeys().contains(key)) {
                continue;
            }
            if (!property.getValue().equals(pristine.get(key))) {
                return false;
            }
        }
        return true;
    }

    /**
     * Whether a parsed file can be a store at all: a JSON object, or — for the one store whose first format
     * was one ({@code recent-files.json}, schema 0) — a bare array. Everything else, including "no content",
     * is damage.
     */
    static boolean isStoreShape(JsonNode tree, ConfigSchema schema) {
        if (tree == null || tree.isMissingNode()) {
            return false;
        }
        return tree.isObject() || (tree.isArray() && schema.step(0) != null);
    }

    /**
     * Keeps a copy of {@code file} beside it ({@code <name>.corrupt.bak}, numbered when taken, reused when
     * identical) before something replaces content that could not be read.
     *
     * @return the copy's path, or {@code null} when no copy could be made
     */
    public static @Nullable Path keepCopy(Path file) {
        return keepCorrupt(file);
    }

    /**
     * An {@link ConfigLoadProblem.Kind#UNREADABLE} problem for {@code file}, keeping a copy of it beside it
     * first. For an owner that knows a file is damaged when {@link #readVersioned} cannot — a zero-length
     * Local History index beside stored revision bodies, which reads as "an empty file".
     */
    public static ConfigLoadProblem unreadable(Path file) {
        return new ConfigLoadProblem(file, ConfigLoadProblem.Kind.UNREADABLE, List.of(), keepCorrupt(file));
    }

    /**
     * Renames {@code file} out of the way as {@code <name>.v<storedVersion>.bak}. When that name is taken a
     * counter is appended rather than <em>skipping the move</em> (the old behavior): the file being displaced
     * is NEWER than this build understands, and we're about to load defaults over it — so skipping meant a
     * second downgrade overwrote a re-customized config with defaults while the only backup on disk was the
     * stale one from the first downgrade. The user's settings were lost with no copy at all.
     *
     * @return the backup's path
     */
    public static Path backup(Path file, int storedVersion) throws IOException {
        Path target = freeName(file, ".v" + storedVersion + ".bak");
        Files.move(file, target);
        return target;
    }

    /**
     * Keeps a copy of {@code file} as {@code <name>.corrupt.bak} (see {@link #keepCorrupt}) for a store that reads
     * its own entries one by one and is about to drop the ones it could not read. Returns the copy, or null.
     */
    public static @Nullable Path keepCopyOfDamaged(Path file) {
        return keepCorrupt(file);
    }

    /**
     * Keeps a copy of a config file we could not parse — overwhelmingly a torn write (a crash, a full disk, or
     * a kill mid-save). The caller loads defaults, and the next save writes those defaults over the file, so
     * without this the partially-written bookmarks/notes/projects are gone for good.
     *
     * @return the copy's path, or {@code null} when no copy could be made
     */
    private static @Nullable Path keepCorrupt(Path file) {
        try {
            Path existing = identicalBackup(file, ".corrupt.bak");
            if (existing != null) {
                return existing; // the same damage as last launch: one copy of it is enough
            }
            Path kept = freeName(file, ".corrupt.bak");
            Files.copy(file, kept);
            LOG.log(Level.WARNING, "Could not read all of config file {0} — kept a copy at {1}", new Object[] {
                file, kept
            });
            return kept;
        } catch (IOException | RuntimeException e) {
            LOG.log(Level.WARNING, "Could not keep a copy of config file {0}: {1}", new Object[] {file, e});
            return null;
        }
    }

    /**
     * An existing {@code file + suffix[.n]} backup whose content equals {@code file}, or {@code null}.
     *
     * <p>A store that is only rewritten when the user changes it (connections, macros, plugins, trusted
     * folders, abbreviations) stays damaged from one launch to the next. Copying it again each time filled all
     * {@link #MAX_BACKUPS} names with the same bytes; the next launch could then make no copy, and the file
     * became write-protected — so saving a connection silently did nothing.
     */
    private static @Nullable Path identicalBackup(Path file, String suffix) throws IOException {
        Path candidate = file.resolveSibling(file.getFileName() + suffix);
        for (int i = 2; Files.exists(candidate); i++) {
            if (Files.isRegularFile(candidate) && Files.mismatch(file, candidate) == -1) {
                return candidate;
            }
            if (i > MAX_BACKUPS) {
                break;
            }
            candidate = file.resolveSibling(file.getFileName() + suffix + "." + i);
        }
        return null;
    }

    /**
     * {@code file + suffix}, with a counter appended when that name is already taken. Once all
     * {@link #MAX_BACKUPS} names are taken the last one is returned as is; the copy or move then fails with
     * {@code FileAlreadyExistsException}, which callers report as a failed backup rather than replacing one.
     */
    private static Path freeName(Path file, String suffix) {
        Path candidate = file.resolveSibling(file.getFileName() + suffix);
        for (int i = 2; Files.exists(candidate) && i <= MAX_BACKUPS; i++) {
            candidate = file.resolveSibling(file.getFileName() + suffix + "." + i);
        }
        return candidate;
    }

    /** {@link #backup}, returning {@code null} instead of throwing when the file could not be moved aside. */
    private static @Nullable Path backupQuietly(Path file, int storedVersion) {
        try {
            return backup(file, storedVersion);
        } catch (IOException | RuntimeException e) {
            // The newer file is still in place. The caller reports the failed backup so its owner stops
            // saving the file for this session (ConfigLoadProblem.mustNotOverwrite) instead of replacing it.
            LOG.log(Level.WARNING, "Could not back up newer config file {0}: {1}", new Object[] {file, e});
            return null;
        }
    }

    /**
     * A no-op step for a purely <b>additive</b> schema bump (new field with a default): the read path
     * merges onto defaults, so old files need no transform — they just get re-stamped to the new version.
     */
    static JsonNode identity(JsonNode input) {
        return input;
    }

    /**
     * An XML command an install from before the pin wrote: Editora's per-platform lemminx copy and nothing else — the
     * path whole, in double or single quotes or bare, with no argument after it (the program's name has no space).
     */
    private static final Pattern PRE_PIN_XML = Pattern.compile("^(?:\"([^\"]+)\"|'([^']+)'|(.+))$");

    /** The program file of {@link #PRE_PIN_XML}: {@code …/plugins/lsp/xml/lemminx-<platform>[.exe]}. */
    private static final Pattern PRE_PIN_XML_PATH =
            Pattern.compile(".*[/\\\\]plugins[/\\\\]lsp[/\\\\]xml[/\\\\]lemminx-(?:linux|osx|win32)[^/\\\\\\s\"']*");

    /**
     * v151 → v152 for {@code settings.json}: blanks {@code xmlLspCommand} when it is the path an install from before
     * the pin stored ({@code <config>/plugins/lsp/xml/lemminx-linux-x86_64} and the like) and nothing else. A blank
     * command runs that same copy (or the pinned one once installed), and the path stopped counting as the user's own
     * choice in Settings' Modified badge. Any other command is the user's and is kept — the
     * same path with an argument of the user's ({@code -Xmx512m}) too.
     */
    static JsonNode blankPrePinXmlCommand(JsonNode input) {
        if (input instanceof ObjectNode o
                && o.get("xmlLspCommand") instanceof TextNode t
                && isPrePinXmlCommand(t.asText())) {
            o.put("xmlLspCommand", "");
        }
        return input;
    }

    /** Whether {@code command} is exactly the path a pre-pin XML install stored (see {@link #PRE_PIN_XML}). Pure. */
    static boolean isPrePinXmlCommand(String command) {
        Matcher m = PRE_PIN_XML.matcher(command.strip());
        if (!m.matches()) {
            return false;
        }
        String path = m.group(1) != null ? m.group(1) : m.group(2) != null ? m.group(2) : m.group(3);
        return path != null && PRE_PIN_XML_PATH.matcher(path).matches();
    }

    /** v0 → v1 for {@code recent-files.json}: wrap the legacy bare array into {@code { "files": [ … ] }}. */
    static JsonNode wrapRecentFilesArray(JsonNode input) {
        ObjectNode o = JsonNodeFactory.instance.objectNode();
        o.set("files", input != null && input.isArray() ? input : JsonNodeFactory.instance.arrayNode());
        return o;
    }

    /**
     * v7 → v8 for a session file: seed {@code openToolWindows} from the three single-id fields, which is
     * what a side's open set was before a side could hold two windows.
     *
     * <p>A seeding step rather than a plain identity because the read path has no other way to know what
     * was open: the map is the source of truth from v8 on, so an un-seeded upgrade would silently restore
     * a session with every tool window closed.
     */
    static JsonNode seedOpenToolWindows(JsonNode input) {
        if (!(input instanceof ObjectNode o) || o.has("openToolWindows")) {
            return input;
        }
        ObjectNode open = JsonNodeFactory.instance.objectNode();
        record Legacy(String side, String field) {}
        for (Legacy l : List.of(
                new Legacy("LEFT", "openLeftToolWindow"),
                new Legacy("RIGHT", "openRightToolWindow"),
                new Legacy("BOTTOM", "openBottomToolWindow"))) {
            JsonNode id = o.get(l.field());
            if (id != null && id.isTextual() && !id.asText().isEmpty()) {
                open.set(l.side(), JsonNodeFactory.instance.arrayNode().add(id.asText()));
            }
        }
        o.set("openToolWindows", open);
        return o;
    }

    /**
     * v177 → v178 for a settings file: a stored {@code largeFileThreshold} of 10,000 becomes 50,000.
     *
     * <p>10,000 was the default from v44 and was written into every file, so a stored 10,000 cannot be told apart
     * from one nobody picked. Measured on 2026-11-22, the tier's minimap saving was nothing and the language
     * servers measured keep 50,000-line files, so the old default only cost features. Other values were chosen
     * and are kept. Safe to repeat.
     */
    static JsonNode raiseLargeFileThreshold(JsonNode input) {
        if (input instanceof ObjectNode o
                && o.path("largeFileThreshold").isInt()
                && o.get("largeFileThreshold").asInt() == 10_000) {
            o.put("largeFileThreshold", Settings.DEFAULT_LARGE_FILE_THRESHOLD);
        }
        return input;
    }

    /**
     * v25 → v26 for a workspace file: a stored {@code projectMapFlow} of {@code "RIGHT_TO_LEFT"} becomes
     * {@code "LEFT_TO_RIGHT"}.
     *
     * <p>Right-to-left was the default from v11, and the default was written into the file, so a stored
     * right-to-left cannot be told apart from one nobody picked. v13 changed the default but kept stored flows;
     * this step makes left-to-right the start for every workspace. The vertical flows were always a choice and
     * are kept. Safe to repeat.
     */
    static JsonNode resetRightToLeftMapFlow(JsonNode input) {
        if (input instanceof ObjectNode o
                && o.path("projectMapFlow").isTextual()
                && "RIGHT_TO_LEFT".equals(o.get("projectMapFlow").asText())) {
            o.put("projectMapFlow", "LEFT_TO_RIGHT");
        }
        return input;
    }

    /**
     * The names the auto-saved last recording was stored under before v2 — one per UI language. They were
     * the entry's identity, so switching language orphaned it; these literals are frozen here (not read from
     * the catalogs, which may change) only to recognize the old entries.
     */
    private static final Set<String> LEGACY_UNNAMED_MACRO = Set.of(
            "unnamed macro",
            "macro sin nombre",
            "macro sans nom",
            "unbenanntes Makro",
            "macro senza nome",
            "macro sem nome");

    /**
     * v1 → v2 for {@code macros.json}.
     *
     * <ul>
     *   <li>Each macro gets an {@code id}: the slug its {@code macro.run.<slug>} command (and so any key
     *       binding) already used. Where several names shared a slug the <em>last</em> keeps it — that is the
     *       one the shared command ran — and the earlier ones, unreachable until now, get a suffix.
     *   <li>The auto-saved "unnamed macro" entry becomes {@code lastId} with an empty name. If the user had
     *       switched language there may be several; the last one is the live one, the rest keep their names.
     *   <li>A tab, newline or carriage return inside a text step becomes a {@code TAB}/{@code ENTER} key
     *       step, which replays through the same handlers as the key.
     * </ul>
     */
    static JsonNode macrosGainIds(JsonNode input) {
        if (!(input instanceof ObjectNode o) || !(o.get("macros") instanceof ArrayNode macros)) {
            return input;
        }
        Set<String> taken = new HashSet<>();
        String lastId = "";
        ObjectNode last = null;
        for (int i = macros.size() - 1; i >= 0; i--) {
            if (!(macros.get(i) instanceof ObjectNode m)) {
                continue;
            }
            JsonNode nameNode = m.get("name");
            String name = nameNode != null && nameNode.isTextual() ? nameNode.asText() : "";
            String id = MacroIds.unique(MacroIds.legacySlug(name), taken);
            taken.add(id);
            m.put("id", id);
            if (last == null && LEGACY_UNNAMED_MACRO.contains(name)) {
                last = m;
                lastId = id;
            }
            if (m.get("steps") instanceof ArrayNode steps) {
                m.set("steps", splitControlText(steps));
            }
        }
        if (last != null) {
            last.put("name", "");
        }
        o.put("lastId", lastId);
        return o;
    }

    /** Rewrites text steps holding a tab/newline as text and {@code TAB}/{@code ENTER} key steps, in order. */
    private static ArrayNode splitControlText(ArrayNode steps) {
        ArrayNode out = JsonNodeFactory.instance.arrayNode();
        for (JsonNode step : steps) {
            JsonNode kind = step.get("kind");
            JsonNode value = step.get("value");
            boolean text = kind == null || !kind.isTextual() || "text".equals(kind.asText());
            if (!text || value == null || !value.isTextual()) {
                out.add(step);
                continue;
            }
            String s = value.asText();
            StringBuilder run = new StringBuilder();
            for (int i = 0; i < s.length(); i++) {
                char c = s.charAt(i);
                if (c != '\t' && c != '\n' && c != '\r') {
                    run.append(c);
                    continue;
                }
                if (!run.isEmpty()) {
                    out.add(macroStep("text", run.toString()));
                    run.setLength(0);
                }
                if (c == '\r' && i + 1 < s.length() && s.charAt(i + 1) == '\n') {
                    i++; // one Enter, however the line end was spelled
                }
                out.add(macroStep("key", c == '\t' ? "TAB" : "ENTER"));
            }
            if (!run.isEmpty()) {
                out.add(macroStep("text", run.toString()));
            }
        }
        return out;
    }

    private static ObjectNode macroStep(String kind, String value) {
        ObjectNode n = JsonNodeFactory.instance.objectNode();
        n.put("kind", kind);
        n.put("value", value);
        return n;
    }

    /**
     * v1 → v2 for {@code plugins.json}: every enabled plugin gets {@code consent: "*"}, which the next launch
     * replaces with the fingerprint of the plugin installed under that id (the one the user enabled), or drops
     * when its folder is gone.
     */
    static JsonNode pluginConsentAdopt(JsonNode input) {
        if (!(input instanceof ObjectNode o)) {
            return input;
        }
        ObjectNode consent = o.get("consent") instanceof ObjectNode c ? c : JsonNodeFactory.instance.objectNode();
        JsonNode enabled = o.get("enabled");
        if (enabled instanceof ObjectNode e) {
            e.properties().forEach(entry -> {
                if (entry.getValue().isBoolean() && entry.getValue().booleanValue() && !consent.has(entry.getKey())) {
                    consent.put(entry.getKey(), PluginStore.ADOPT);
                }
            });
        }
        o.set("consent", consent);
        return o;
    }

    /**
     * v1 → v2 for {@code projects.json}: seed the new {@code openProjectIds} (the open-window set) from the
     * single {@code activeProjectId} that pre-multi-window installs tracked, so the previously-active
     * project reopens as its own window on first launch. No active project ⇒ an empty set (the global
     * window opens by default).
     */
    static JsonNode seedOpenProjectIds(JsonNode input) {
        if (!(input instanceof ObjectNode o) || o.has("openProjectIds")) {
            return input;
        }
        ArrayNode ids = JsonNodeFactory.instance.arrayNode();
        JsonNode active = o.get("activeProjectId");
        if (active != null && active.isTextual() && !active.asText().isEmpty()) {
            ids.add(active.asText());
        }
        o.set("openProjectIds", ids);
        return o;
    }

    /**
     * v49 → v50 for the settings file: grow an existing user's {@code todoPatterns} to include the new
     * built-in keyword defaults (HACK / NOTE / XXX / DONE) that joined TODO / FIXME, appending any whose
     * {@code name} isn't already present (custom entries are untouched, order preserved). Absent
     * {@code todoPatterns} needs nothing — the read path merges onto {@link com.editora.todo.TodoPatterns#defaults()},
     * which already lists every keyword.
     */
    static JsonNode growTodoDefaultKeywords(JsonNode input) {
        if (!(input instanceof ObjectNode o)) {
            return input;
        }
        JsonNode node = o.get("todoPatterns");
        if (node == null || !node.isArray()) {
            return input;
        }
        ArrayNode arr = (ArrayNode) node;
        Set<String> present = new HashSet<>();
        for (JsonNode e : arr) {
            JsonNode nm = e.get("name");
            if (nm != null && nm.isTextual()) {
                present.add(nm.asText());
            }
        }
        for (TodoPattern p : TodoPatterns.defaults()) {
            if (present.contains(p.getName())) {
                continue;
            }
            ObjectNode t = JsonNodeFactory.instance.objectNode();
            t.put("name", p.getName());
            t.put("pattern", p.getPattern());
            t.put("color", p.getColor());
            t.put("caseSensitive", p.isCaseSensitive());
            t.put("enabled", p.isEnabled());
            arr.add(t);
        }
        return o;
    }

    /**
     * v80 → v81 for the settings file: split the single {@code keybindings} override map into per-platform
     * maps ({@code keybindings} = Ctrl-based Windows/Linux, {@code keybindingsMac} = Cmd-based macOS), so a config
     * synced between OSes no longer double-binds a rebound command (#439). A rebind's UNBIND suppressor keys to
     * the resolved chord, so a mac-written {@code Cmd-S UNBIND} doesn't suppress the {@code Ctrl-S} default on
     * Windows, leaving it live alongside the (platform-neutral) new chord. We assume the existing map belongs to
     * the platform running the migration and move it into that slot, clearing the other so the leak can't happen.
     */
    static JsonNode splitKeybindingsByPlatform(JsonNode input) {
        boolean mac = Os.isMac();
        return input instanceof ObjectNode o ? splitKeybindings(o, mac) : input;
    }

    private static final ObjectMapper MAPPER = new ObjectMapper();

    /** The four keys key bindings were kept under before v171: by chord, apart for macOS, active and parked. */
    private static final List<String> SPLIT_KEYBINDING_KEYS =
            List.of("keybindings", "keybindingsMac", "keymapKeybindings", "keymapKeybindingsMac");

    /**
     * v170 → v171 for the settings file: the user's key bindings become one set for every operating system.
     * They were overrides by chord, kept apart for macOS and for Windows and Linux (v81), so a chord rebound on
     * one system was not rebound on the other. Now they are kept by command, per keymap, in {@code keyBindings}
     * (and {@code keyBindingsMacOnly} for the chords only a Mac can type); what each system unbinds is worked
     * out when its keymap loads ({@link UserKeyBindings}). Nothing is lost: a binding both systems agree on is
     * stored once, one made on a single system becomes everyone's, and where the two differ the Mac keeps its
     * own beside the shared one ({@link UserKeyBindings#fromSplit}).
     *
     * <p>Safe to repeat: a file without the old keys is left as it is, and a keymap that already has bindings
     * in the new shape keeps them.
     */
    static JsonNode keyBindingsByCommand(JsonNode input) {
        if (!(input instanceof ObjectNode o) || SPLIT_KEYBINDING_KEYS.stream().noneMatch(o::has)) {
            return input;
        }
        // An unknown configured name ran as the default keymap, so that is where its overrides were made.
        String active = KeymapManager.resolveName(o.path("keymap").asText(KeymapManager.DEFAULT));
        Map<String, Map<String, String>> windowsLinux = new LinkedHashMap<>();
        Map<String, Map<String, String>> mac = new LinkedHashMap<>();
        parked(o.get("keymapKeybindings"), active, windowsLinux);
        parked(o.get("keymapKeybindingsMac"), active, mac);
        windowsLinux.put(active, chordMap(o.get("keybindings")));
        mac.put(active, chordMap(o.get("keybindingsMac")));

        ObjectNode shared = o.get("keyBindings") instanceof ObjectNode s ? s : JsonNodeFactory.instance.objectNode();
        ObjectNode macOnly =
                o.get("keyBindingsMacOnly") instanceof ObjectNode m ? m : JsonNodeFactory.instance.objectNode();
        Set<String> keymaps = new LinkedHashSet<>(windowsLinux.keySet());
        keymaps.addAll(mac.keySet());
        for (String keymap : keymaps) {
            UserKeyBindings.Store store = UserKeyBindings.fromSplit(
                    windowsLinux.getOrDefault(keymap, Map.of()),
                    mac.getOrDefault(keymap, Map.of()),
                    KeymapManager.stockOf(keymap, false),
                    KeymapManager.stockOf(keymap, true),
                    KeymapManager.AVAILABLE.containsKey(keymap) && KeymapManager.hasMacVariant(keymap));
            if (!store.shared().isEmpty() && !shared.has(keymap)) {
                shared.set(keymap, MAPPER.valueToTree(store.shared()));
            }
            if (!store.macOnly().isEmpty() && !macOnly.has(keymap)) {
                macOnly.set(keymap, MAPPER.valueToTree(store.macOnly()));
            }
        }
        o.set("keyBindings", shared);
        o.set("keyBindingsMacOnly", macOnly);
        SPLIT_KEYBINDING_KEYS.forEach(o::remove);
        return o;
    }

    /**
     * The overrides parked for the keymaps other than {@code active}, each under its keymap. One under a name
     * that is not a bundled keymap (a newer Editora's, synced here) keeps its bindings too; only its bare
     * unbinds go, as there are no defaults to say which command each one unbound.
     */
    private static void parked(@Nullable JsonNode byKeymap, String active, Map<String, Map<String, String>> into) {
        if (byKeymap == null || !byKeymap.isObject()) {
            return;
        }
        byKeymap.fields().forEachRemaining(e -> {
            // The active keymap's overrides are the live maps, never the parked ones.
            if (!e.getKey().equals(active) && !e.getKey().isBlank()) {
                into.put(e.getKey(), chordMap(e.getValue()));
            }
        });
    }

    /** A chord → command object as a map; a blank command is an unbind. Anything else in it is dropped. */
    private static Map<String, String> chordMap(@Nullable JsonNode node) {
        Map<String, String> out = new LinkedHashMap<>();
        if (node != null && node.isObject()) {
            node.fields().forEachRemaining(e -> {
                if (!e.getKey().isBlank()
                        && (e.getValue().isTextual() || e.getValue().isNull())) {
                    out.put(
                            e.getKey(),
                            e.getValue().isNull() ? "" : e.getValue().asText());
                }
            });
        }
        return out;
    }

    /**
     * Pure core of {@link #splitKeybindingsByPlatform}. On non-macOS the existing {@code keybindings} already is
     * the Ctrl slot (and {@code keybindingsMac} defaults empty), so it's identity. On macOS the existing map is
     * Cmd-based: move it to {@code keybindingsMac} and empty {@code keybindings}, so a later Windows/Linux load of
     * the same file starts from defaults instead of stale Cmd-chord overrides.
     */
    static ObjectNode splitKeybindings(ObjectNode o, boolean mac) {
        if (!mac || o.has("keybindingsMac")) {
            // Already split (the step is re-run for a current-shape file that lost its schemaVersion marker):
            // moving again would replace the user's Cmd overrides with the Ctrl map and empty that one.
            return o;
        }
        JsonNode existing = o.get("keybindings");
        o.set(
                "keybindingsMac",
                existing != null && existing.isObject() ? existing.deepCopy() : JsonNodeFactory.instance.objectNode());
        o.set("keybindings", JsonNodeFactory.instance.objectNode());
        return o;
    }

    /**
     * v88 → v89: turns the Projects feature on for existing installs.
     *
     * <p>Changing the field's default only reaches a fresh config dir. Jackson writes every modelled field on
     * save, so anyone who has ever run Editora has {@code projectSupport = false} stored explicitly and would
     * keep it forever.
     *
     * <p><b>This cannot tell "never enabled it" from "deliberately turned it off"</b> — the stored file looks
     * identical either way — so it turns the feature on for both. That is the intent: Projects went from
     * opt-in to on, and one checkbox turns it back off. It only writes when the stored value is {@code false},
     * so a config already carrying {@code true} is untouched.
     */
    static JsonNode enableProjectSupport(JsonNode input) {
        if (!(input instanceof ObjectNode o)) {
            return input;
        }
        JsonNode current = o.get("projectSupport");
        if (current != null && current.isBoolean() && !current.asBoolean()) {
            o.put("projectSupport", true);
        }
        return o;
    }

    /**
     * v100→101: puts {@code toolbar.recent} back into a <em>saved</em> toolbar layout.
     *
     * <p>Recent moved out of the toolbar's fixed tail and into the customizable icon cluster, where it is now
     * part of {@code ToolbarCatalog.defaultLayout}. A user who never customized the toolbar has an empty
     * saved layout and picks the default up for free — but a saved layout is used verbatim, so for anyone who
     * had rearranged their bar the button would simply have vanished from both halves. Nothing sheds an item
     * <em>in</em> the way {@code ToolbarLayout.sanitize} sheds unknown ids out, so it has to be inserted here.
     *
     * <p>Inserted directly after {@code file.saveAs}, its position in the shipped default; appended if the
     * layout has no Save As (someone can have removed it). A layout that already names it — and an empty one,
     * which means "use the default" — is left exactly as it is, so the step is idempotent and never disturbs a
     * user who has already placed Recent somewhere of their own choosing.
     */
    static JsonNode restoreRecentToToolbarLayout(JsonNode input) {
        if (!(input instanceof ObjectNode o)) {
            return input;
        }
        JsonNode layout = o.get("toolbarLayout");
        if (!(layout instanceof ArrayNode arr) || arr.isEmpty()) {
            return o; // never customized ⇒ the default layout applies, which already has Recent
        }
        for (JsonNode n : arr) {
            if (n.isTextual() && "toolbar.recent".equals(n.asText())) {
                return o; // already there — do not move what the user placed
            }
        }
        ArrayNode out = o.arrayNode();
        boolean inserted = false;
        for (JsonNode n : arr) {
            out.add(n);
            if (!inserted && n.isTextual() && "file.saveAs".equals(n.asText())) {
                out.add("toolbar.recent");
                inserted = true;
            }
        }
        if (!inserted) {
            out.add("toolbar.recent");
        }
        o.set("toolbarLayout", out);
        return o;
    }

    /**
     * v104 → v105 for the settings file: drops two keys that were only ever written by accident or never read.
     *
     * <p>{@code authorNameRaw} was not a setting: Jackson serialized the {@code getAuthorNameRaw()} helper
     * next to {@code authorName}, which itself was written through the <em>resolving</em> getter — so a blank
     * "follow the OS user" author name was persisted as the OS user name on the first save. Where the junk key
     * still records that the configured name was blank, the blank is restored; that is the only case the file
     * proves, so an {@code authorName} that merely equals the OS user name is left alone.
     *
     * <p>{@code ijhttpCommand} was never read by any feature (the HTTP client is built in).
     */
    static JsonNode retireUnusedSettingsKeys(JsonNode input) {
        if (!(input instanceof ObjectNode o)) {
            return input;
        }
        JsonNode raw = o.remove("authorNameRaw");
        if (raw != null && raw.isTextual() && raw.asText().isBlank()) {
            o.put("authorName", "");
        }
        o.remove("ijhttpCommand");
        return o;
    }

    /** The plugin-registry URL every build up to schema 106 shipped, and froze into a fresh settings file. */
    static final String FROZEN_PLUGIN_REGISTRY =
            "https://raw.githubusercontent.com/adriandeleon/editora-plugins/main/index.json";
    /** The Maven archetype catalog URL every build up to schema 106 shipped and wrote out as a literal. */
    static final String FROZEN_MAVEN_ARCHETYPE_CATALOG = "https://repo.maven.apache.org/maven2/archetype-catalog.xml";

    /**
     * v106 → v107 for the settings file: a {@code pluginRegistryUrl} or {@code mavenArchetypeCatalogUrl} that
     * is the built-in address of the build that wrote it becomes blank, which now means "the built-in
     * default".
     *
     * <p>Both were written as literals by the first save, so every install carries them whether or not the
     * user ever opened the page. The setters recognise the <em>current</em> default, but once a default
     * moves they cannot recognise the old one: such a file would keep the stale address for good. The old
     * addresses are spelled out here for that reason, not read from {@code Settings}.
     *
     * <p>Only an exact match is blanked. A URL the user chose is a different string and is left alone; a
     * user who typed the built-in address chose what blank resolves to. Safe to repeat.
     */
    static JsonNode blankFrozenDefaultUrls(JsonNode input) {
        if (!(input instanceof ObjectNode o)) {
            return input;
        }
        blankIfEqual(o, "pluginRegistryUrl", FROZEN_PLUGIN_REGISTRY);
        blankIfEqual(o, "mavenArchetypeCatalogUrl", FROZEN_MAVEN_ARCHETYPE_CATALOG);
        return o;
    }

    /**
     * v115 → v116 for the settings file: a file with no {@code pdfPageSize} gets {@code "letter"}.
     *
     * <p>From this version a missing key means "the paper of this region" (see
     * {@code PdfPageSizes}), which is right for a new installation but would silently switch an existing
     * one to A4 outside the Letter countries. Every earlier build exported Letter when the key was absent,
     * so that is written down. A stored value — either size — is the user's and is not touched. Safe to
     * repeat.
     */
    static JsonNode keepLegacyPdfPageSize(JsonNode input) {
        if (input instanceof ObjectNode o && !o.hasNonNull("pdfPageSize")) {
            o.put("pdfPageSize", "letter");
        }
        return input;
    }

    /**
     * v120→121: the on/off {@code markdownRemoteImages} became {@code markdownRemoteImagePolicy}. A stored
     * {@code false} is written as {@code "never"} and a stored {@code true} as {@code "always"} (no longer the
     * default since 0.27.1), unless a policy is already there (a file a newer build wrote); the old key is
     * dropped either way. Safe to repeat.
     */
    static JsonNode remoteImagesToPolicy(JsonNode input) {
        if (input instanceof ObjectNode o) {
            JsonNode old = o.remove("markdownRemoteImages");
            if (old != null && old.isBoolean() && !o.hasNonNull("markdownRemoteImagePolicy")) {
                o.put("markdownRemoteImagePolicy", old.asBoolean() ? "always" : "never");
            }
        }
        return input;
    }

    /**
     * v189→190: {@code keymapChosen} on for a settings file that has no such key. The key is new and off by default,
     * so the Welcome page offers a fresh install the five keymaps; a file written before it belongs to an install
     * whose keymap has been in use all along, and is not offered them. A stored value is kept. Safe to repeat.
     */
    static JsonNode keymapChosenForExistingInstalls(JsonNode input) {
        if (input instanceof ObjectNode o && !o.has("keymapChosen")) {
            o.put("keymapChosen", true);
        }
        return input;
    }

    /**
     * v193→194: a settings file whose {@code keymap} is {@code "vim"} (edited by hand, before there was a Vim mode;
     * until now it fell back to Emacs with an error) gets Vim mode, over the VS Code keymap. Safe to repeat: after
     * the first run the keymap is no longer {@code "vim"}.
     */
    static JsonNode vimKeymapToVimMode(JsonNode input) {
        if (input instanceof ObjectNode o
                && o.path("keymap").isTextual()
                && o.get("keymap").asText().strip().equalsIgnoreCase("vim")) {
            o.put("keymap", "vscode");
            o.put("vimMode", true);
        }
        return input;
    }

    /**
     * v190→191: asks before an MCP agent's edits apply, for an existing install too ({@code mcpEditsNeedApproval} on).
     * The setting was off by default and every file stores it, so a stored false cannot be told from a choice; the
     * safer answer is the one an agent cannot undo, and the switch turns it back off. (The new
     * {@code mcpCommandsNeedApproval} is on by default: absent is on.) Safe to repeat.
     */
    static JsonNode mcpEditApprovalForExistingInstalls(JsonNode input) {
        if (input instanceof ObjectNode o) {
            o.put("mcpEditsNeedApproval", true);
        }
        return input;
    }

    /**
     * v191→192: {@code updateCheckAsked} on for a settings file that has no such key. The key is new and off by
     * default, so a fresh install is asked on the Welcome page before anything is sent to GitHub; a file written
     * before it belongs to an install that has checked all along (or turned it off), and is not asked. A stored value
     * is kept. Safe to repeat.
     */
    static JsonNode updateCheckAskedForExistingInstalls(JsonNode input) {
        if (input instanceof ObjectNode o && !o.has("updateCheckAsked")) {
            o.put("updateCheckAsked", true);
        }
        return input;
    }

    /**
     * v178→179: turns the extended window (the menu bar in the title bar) on for existing installs, now that it
     * is the default on Windows and Linux (Pauta WIN-03).
     *
     * <p>Jackson writes every field on save, so every install that ever ran stored the old default,
     * {@code extendedWindow = false}, and changing the field's default alone would reach only a fresh config
     * folder. A stored {@code false} cannot be told apart from one the user chose; the setting was experimental
     * and off by default until now, so nearly every stored {@code false} is the untouched default, and the step
     * turns it on, as {@link #enableProjectSupport} did. One checkbox (or {@code view.toggleExtendedWindow})
     * turns it back off. macOS ignores the setting. A config without the key gets the new default; one with
     * {@code true} is untouched. Safe to repeat.
     */
    static JsonNode extendedWindowOn(JsonNode input) {
        if (input instanceof ObjectNode o) {
            JsonNode current = o.get("extendedWindow");
            if (current != null && current.isBoolean() && !current.asBoolean()) {
                o.put("extendedWindow", true);
            }
        }
        return input;
    }

    /** v121→122: {@code remoteExecution} on (see the step's note in {@link ConfigSchema}). Safe to repeat. */
    static JsonNode remoteExecutionOn(JsonNode input) {
        if (input instanceof ObjectNode o && o.has("remoteExecution")) {
            o.put("remoteExecution", true);
        }
        return input;
    }

    private static void blankIfEqual(ObjectNode o, String key, String frozen) {
        JsonNode value = o.get(key);
        if (value != null && value.isTextual() && frozen.equals(value.asText().strip())) {
            o.put(key, "");
        }
    }

    /**
     * v159→160: {@code "jsonl"} joins a saved {@code spellDisabledLanguages} that holds {@code "json"} — JSON Lines
     * files were plain text before, and are data like JSON. Safe to repeat: it is added once.
     */
    static JsonNode spellSkipJsonLinesLikeJson(JsonNode input) {
        if (input instanceof ObjectNode o && o.get("spellDisabledLanguages") instanceof ArrayNode list) {
            boolean json = false;
            boolean jsonl = false;
            for (JsonNode n : list) {
                json |= "json".equals(n.asText());
                jsonl |= "jsonl".equals(n.asText());
            }
            if (json && !jsonl) {
                list.add("jsonl");
            }
        }
        return input;
    }

    /** v133→134: a terminal scrollback above the new 50,000-line maximum becomes the maximum. */
    static JsonNode clampTerminalScrollback(JsonNode input) {
        if (input instanceof ObjectNode o) {
            JsonNode v = o.get("terminalScrollback");
            if (v != null && v.isNumber() && v.asLong() > Settings.TERMINAL_SCROLLBACK_MAX) {
                o.put("terminalScrollback", Settings.TERMINAL_SCROLLBACK_MAX);
            }
        }
        return input;
    }

    /**
     * v126→127: the OpenAI-compatible provider's endpoint, model and inline model move out of the fields it
     * shared with Anthropic ({@code aiEndpoint}, {@code aiModel}, {@code aiCompletionModel}) into
     * {@code aiEndpointOpenai}, {@code aiModelOpenai}, {@code aiCompletionModelOpenai}. With the provider set to
     * OpenAI all three belonged to it, so they move and the Anthropic ones are cleared. Under any other provider
     * an endpoint of the OpenAI shape ({@code …/chat/completions}) is a leftover from an earlier OpenAI setup —
     * the very URL the Anthropic key was being sent to — so it moves too; an Anthropic proxy URL stays. Safe to
     * repeat: nothing moves into a field that already has a value.
     */
    static JsonNode splitOpenaiEndpoint(JsonNode input) {
        if (!(input instanceof ObjectNode o)) {
            return input;
        }
        JsonNode provider = o.get("aiProvider");
        boolean openai = provider != null
                && provider.isTextual()
                && provider.asText().strip().equalsIgnoreCase("openai");
        String endpoint = textOf(o, "aiEndpoint");
        if (openai || endpoint.strip().replaceAll("/+$", "").endsWith("/chat/completions")) {
            moveIfBlank(o, "aiEndpoint", "aiEndpointOpenai");
        }
        if (openai) {
            moveIfBlank(o, "aiModel", "aiModelOpenai");
            moveIfBlank(o, "aiCompletionModel", "aiCompletionModelOpenai");
        }
        return o;
    }

    private static String textOf(ObjectNode o, String key) {
        JsonNode v = o.get(key);
        return v != null && v.isTextual() ? v.asText() : "";
    }

    /** Moves a non-blank {@code from} into a blank {@code to} and clears {@code from}. */
    private static void moveIfBlank(ObjectNode o, String from, String to) {
        String value = textOf(o, from);
        if (!value.isBlank() && textOf(o, to).isBlank()) {
            o.put(to, value);
            o.put(from, "");
        }
    }

    /**
     * v133→134: Codex gets its own model field. It used {@code aiModel}, the Anthropic one, so the value there is
     * copied: each provider keeps the model it had. Safe to repeat — a file that has the field is left alone.
     */
    static JsonNode splitCodexModel(JsonNode input) {
        if (input instanceof ObjectNode o && !o.has("aiModelCodex")) {
            JsonNode model = o.get("aiModel");
            o.put("aiModelCodex", model != null && model.isTextual() ? model.asText() : "");
        }
        return input;
    }

    /**
     * v77 -> v78 for the settings file: split the single {@code aiApiKey} onto per-provider fields. The
     * key was a single field shared by both AI providers, so switching provider silently sent one provider's
     * credential to the other's endpoint. {@code aiApiKey} now holds the <em>Anthropic</em> key and
     * {@code aiApiKeyOpenai} the OpenAI-compatible one. A user whose saved provider was OpenAI had their
     * OpenAI-endpoint key in {@code aiApiKey}, so move it to {@code aiApiKeyOpenai} and clear {@code aiApiKey}
     * (else it would be resurrected as an Anthropic key). Anthropic was the default, so the common case — a
     * key saved under Anthropic — already lands in the right field and is left untouched.
     */
    static JsonNode splitAiApiKeyByProvider(JsonNode input) {
        if (!(input instanceof ObjectNode o)) {
            return input;
        }
        JsonNode providerNode = o.get("aiProvider");
        boolean openaiActive = providerNode != null
                && providerNode.isTextual()
                && providerNode.asText().strip().equalsIgnoreCase("openai");
        JsonNode keyNode = o.get("aiApiKey");
        boolean hasKey =
                keyNode != null && keyNode.isTextual() && !keyNode.asText().isBlank();
        JsonNode openaiKeyNode = o.get("aiApiKeyOpenai");
        boolean openaiKeyAlreadySet = openaiKeyNode != null
                && openaiKeyNode.isTextual()
                && !openaiKeyNode.asText().isBlank();
        if (openaiActive && hasKey && !openaiKeyAlreadySet) {
            o.put("aiApiKeyOpenai", keyNode.asText());
            o.put("aiApiKey", "");
        }
        return o;
    }

    /**
     * v1 -> v2 for {@code agent-sessions.json}: backfill {@code agentId} on every remembered session that
     * predates multi-agent support. Before this feature Claude Code was the only ACP agent, so any existing
     * entry was created by it — set {@code "agentId":"claude"} on entries missing/blank it. An entry that
     * already carries a non-blank {@code agentId} is left untouched (defensive, for partially-migrated data).
     */
    static JsonNode addDefaultAgentIdToSessions(JsonNode input) {
        if (!(input instanceof ObjectNode o)) {
            return input;
        }
        JsonNode node = o.get("sessions");
        if (node == null || !node.isArray()) {
            return input;
        }
        for (JsonNode e : (ArrayNode) node) {
            if (!(e instanceof ObjectNode entry)) {
                continue;
            }
            JsonNode id = entry.get("agentId");
            if (id == null || !id.isTextual() || id.asText().isBlank()) {
                entry.put("agentId", "claude");
            }
        }
        return input;
    }
}

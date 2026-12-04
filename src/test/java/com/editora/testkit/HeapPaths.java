package com.editora.testkit;

import java.io.IOException;
import java.lang.management.ManagementFactory;
import java.lang.ref.Reference;
import java.nio.MappedByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.function.LongPredicate;

import com.sun.management.HotSpotDiagnosticMXBean;
import org.jspecify.annotations.Nullable;

/**
 * Names what keeps an object in memory: the shortest chain of strong references from a GC root (a thread's stack,
 * a class's static field, a JNI handle) to each live instance of a class, read from a heap dump. For a leak test
 * whose weak reference was not cleared, so its failure says what held the object instead of only that something
 * did.
 *
 * <p>{@link #explain} dumps this JVM's live heap and reads the dump in a JVM of its own (this class's {@link #main}),
 * so a test JVM already short of memory is not asked for more; the dump is deleted afterwards. Weak, soft and
 * phantom references are not followed ({@code Reference.referent}).
 */
public final class HeapPaths {

    private HeapPaths() {}

    /**
     * The paths from a GC root to at most {@code max} live instances of {@code className} (binary name, {@code
     * a.b.Outer$Inner}), as text; what went wrong instead when the dump could not be made or read.
     */
    public static String explain(String className, int max) {
        return dumpAndRead(className, Integer.toString(max));
    }

    /**
     * The path from a GC root to the object {@code ref} still refers to, as text; what went wrong instead when the
     * dump could not be made or read. Where {@link #explain(String, int)} names the first live instances of a class
     * it meets, which in a test JVM may be another test's object, this names the one the test is waiting for.
     */
    public static String explainReferent(Reference<?> ref) {
        watched = ref;
        try {
            return dumpAndRead(WATCHED, "1");
        } finally {
            watched = null;
        }
    }

    /** What {@link #explainReferent} asks the reader for in place of a class name. */
    private static final String WATCHED = "--watched";

    /**
     * The reference {@link #explainReferent} is explaining, while it does: the reader finds it here, by this class's
     * static field, and follows its referent. The reference itself does not keep the referent in memory.
     */
    private static volatile @Nullable Reference<?> watched;

    private static String dumpAndRead(String wanted, String max) {
        Path dump = null;
        try {
            Path dir = Files.createDirectories(Path.of("target", "heap-paths"));
            dump = dir.resolve("leak-" + ProcessHandle.current().pid() + "-" + System.nanoTime() + ".hprof");
            ManagementFactory.getPlatformMXBean(HotSpotDiagnosticMXBean.class).dumpHeap(dump.toString(), true);
            Path java = Path.of(System.getProperty("java.home"), "bin", "java");
            Path out = dir.resolve(dump.getFileName() + ".txt");
            Process p = new ProcessBuilder(
                            java.toString(),
                            "-Xmx3g",
                            "-cp",
                            System.getProperty("java.class.path"),
                            HeapPaths.class.getName(),
                            dump.toString(),
                            wanted,
                            max)
                    .redirectErrorStream(true)
                    .redirectOutput(out.toFile())
                    .start();
            if (!p.waitFor(5, TimeUnit.MINUTES)) {
                p.destroyForcibly();
                return "heap paths: the reader did not finish in 5 minutes";
            }
            String text = Files.readString(out);
            Files.deleteIfExists(out);
            return text;
        } catch (IOException | RuntimeException e) {
            return "heap paths: " + e;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return "heap paths: interrupted";
        } finally {
            if (dump != null) {
                try {
                    Files.deleteIfExists(dump);
                } catch (IOException ignored) {
                    // a dump left in target/ is only disk space
                }
            }
        }
    }

    /** {@code HeapPaths <dump.hprof> <class name> [max]}: prints the paths to standard output. */
    public static void main(String[] args) throws IOException {
        Reader r = new Reader(Path.of(args[0]));
        r.read();
        if (WATCHED.equals(args[1])) {
            System.out.println(r.pathToWatched());
            return;
        }
        String wanted = args[1].replace('.', '/');
        int max = args.length > 2 ? Integer.parseInt(args[2]) : 3;
        System.out.println(r.paths(wanted, max));
    }

    /** One HPROF 1.0.2 file, mapped: its strings, classes, roots and where each object's record starts. */
    private static final class Reader {
        private static final long SEGMENT = 1L << 30;
        private static final int OBJECT = 2;

        private final MappedByteBuffer[] maps;
        private final long length;
        private int idSize;

        private final Map<Long, String> strings = new HashMap<>();
        private final Map<Long, String> classNames = new HashMap<>(); // class object id -> name
        private final Map<Long, Long> classBySerial = new HashMap<>();
        private final Map<Long, ClassInfo> classes = new HashMap<>();
        private final LongMap offsets = new LongMap(1 << 22);
        private final List<long[]> roots = new ArrayList<>(); // {object id, kind, thread serial, frame depth}
        private final Map<Long, Long> threadObjectBySerial = new HashMap<>();
        private final Map<Long, Long> traceByThreadSerial = new HashMap<>();
        private final Map<Long, long[]> traces = new HashMap<>(); // trace serial -> frame ids
        private final Map<Long, String> frames = new HashMap<>(); // frame id -> Class.method:line

        private record ClassInfo(long superId, long[] fieldNames, int[] fieldTypes, List<long[]> statics) {}

        Reader(Path file) throws IOException {
            try (FileChannel ch = FileChannel.open(file)) {
                length = ch.size();
                maps = new MappedByteBuffer[(int) ((length + SEGMENT - 1) / SEGMENT)];
                for (int i = 0; i < maps.length; i++) {
                    long start = i * SEGMENT;
                    maps[i] = ch.map(FileChannel.MapMode.READ_ONLY, start, Math.min(SEGMENT, length - start));
                }
            }
        }

        private int u1(long p) {
            return maps[(int) (p / SEGMENT)].get((int) (p % SEGMENT)) & 0xff;
        }

        private int u2(long p) {
            return (u1(p) << 8) | u1(p + 1);
        }

        private long u4(long p) {
            long v = 0;
            for (int i = 0; i < 4; i++) {
                v = (v << 8) | u1(p + i);
            }
            return v;
        }

        private long id(long p) {
            long v = 0;
            for (int i = 0; i < idSize; i++) {
                v = (v << 8) | u1(p + i);
            }
            return v;
        }

        private int size(int type) {
            return switch (type) {
                case OBJECT -> idSize;
                case 4, 8 -> 1;
                case 5, 9 -> 2;
                case 6, 10 -> 4;
                case 7, 11 -> 8;
                default -> throw new IllegalStateException("unknown field type " + type);
            };
        }

        void read() {
            long p = 0;
            while (u1(p) != 0) {
                p++;
            }
            idSize = (int) u4(p + 1);
            p += 1 + 4 + 8;
            while (p < length) {
                int tag = u1(p);
                long len = u4(p + 5);
                long body = p + 9;
                switch (tag) {
                    case 0x01 -> {
                        byte[] b = new byte[(int) (len - idSize)];
                        for (int i = 0; i < b.length; i++) {
                            b[i] = (byte) u1(body + idSize + i);
                        }
                        strings.put(id(body), new String(b, StandardCharsets.UTF_8));
                    }
                    case 0x02 -> {
                        long classId = id(body + 4);
                        classBySerial.put(u4(body), classId);
                        classNames.put(classId, strings.get(id(body + 4 + idSize + 4)));
                    }
                    case 0x04 -> {
                        long frame = id(body);
                        long serial = u4(body + 4L * idSize);
                        int line = (int) u4(body + 4L * idSize + 4);
                        Long cls = classBySerial.get(serial);
                        frames.put(
                                frame,
                                (cls == null ? "?" : classNames.get(cls)) + "." + strings.get(id(body + idSize)) + ":"
                                        + line);
                    }
                    case 0x05 -> {
                        long serial = u4(body);
                        int n = (int) u4(body + 8);
                        long[] ids = new long[n];
                        for (int i = 0; i < n; i++) {
                            ids[i] = id(body + 12 + (long) i * idSize);
                        }
                        traces.put(serial, ids);
                    }
                    case 0x0C, 0x1C -> heap(body, body + len);
                    default -> {}
                }
                p = body + len;
            }
        }

        private void heap(long start, long end) {
            long p = start;
            while (p < end) {
                long record = p;
                int sub = u1(p++);
                switch (sub) {
                    case 0xFF, 0x05, 0x07 -> {
                        roots.add(new long[] {id(p), sub, -1, -1});
                        p += idSize;
                    }
                    case 0x01 -> {
                        roots.add(new long[] {id(p), sub, -1, -1});
                        p += 2L * idSize;
                    }
                    case 0x02, 0x03 -> {
                        roots.add(new long[] {id(p), sub, u4(p + idSize), u4(p + idSize + 4)});
                        p += idSize + 8;
                    }
                    case 0x04, 0x06 -> {
                        roots.add(new long[] {id(p), sub, u4(p + idSize), -1});
                        p += idSize + 4;
                    }
                    case 0x08 -> {
                        long thread = id(p);
                        threadObjectBySerial.put(u4(p + idSize), thread);
                        traceByThreadSerial.put(u4(p + idSize), u4(p + idSize + 4));
                        roots.add(new long[] {thread, sub, u4(p + idSize), -1});
                        p += idSize + 8;
                    }
                    case 0x20 -> p = classDump(record, p);
                    case 0x21 -> {
                        offsets.put(id(p), record);
                        p += idSize + 4 + idSize + 4 + u4(p + idSize + 4 + idSize);
                    }
                    case 0x22 -> {
                        offsets.put(id(p), record);
                        p += idSize + 4 + 4 + idSize + u4(p + idSize + 4) * idSize;
                    }
                    case 0x23 -> {
                        offsets.put(id(p), record);
                        p += idSize + 4 + 4 + 1 + u4(p + idSize + 4) * size(u1(p + idSize + 8));
                    }
                    default -> throw new IllegalStateException("unknown heap record " + sub + " at " + record);
                }
            }
        }

        private long classDump(long record, long start) {
            long p = start;
            long classId = id(p);
            offsets.put(classId, record);
            long superId = id(p + idSize + 4);
            p += idSize + 4 + 6L * idSize + 4;
            int constants = u2(p);
            p += 2;
            for (int i = 0; i < constants; i++) {
                p += 3 + size(u1(p + 2));
            }
            int staticCount = u2(p);
            p += 2;
            List<long[]> statics = new ArrayList<>();
            for (int i = 0; i < staticCount; i++) {
                long name = id(p);
                int type = u1(p + idSize);
                p += idSize + 1;
                if (type == OBJECT) {
                    statics.add(new long[] {name, id(p)});
                }
                p += size(type);
            }
            int fieldCount = u2(p);
            p += 2;
            long[] names = new long[fieldCount];
            int[] types = new int[fieldCount];
            for (int i = 0; i < fieldCount; i++) {
                names[i] = id(p);
                types[i] = u1(p + idSize);
                p += idSize + 1;
            }
            classes.put(classId, new ClassInfo(superId, names, types, statics));
            return p;
        }

        /** Each reference {@code object} holds, with what holds it there (a field name, an index, a static). */
        private void eachReference(long object, Edge edge) {
            long off = offsets.get(object);
            if (off < 0) {
                return;
            }
            switch (u1(off)) {
                case 0x21 -> {
                    long pos = off + 1 + idSize + 4 + idSize + 4;
                    for (long c = id(off + 1 + idSize + 4); c != 0; ) {
                        ClassInfo info = classes.get(c);
                        if (info == null) {
                            return;
                        }
                        boolean reference = "java/lang/ref/Reference".equals(classNames.get(c));
                        for (int i = 0; i < info.fieldNames().length; i++) {
                            if (info.fieldTypes()[i] == OBJECT) {
                                String name = strings.get(info.fieldNames()[i]);
                                if (!(reference && ("referent".equals(name) || "discovered".equals(name)))) {
                                    edge.to(id(pos), name);
                                }
                            }
                            pos += size(info.fieldTypes()[i]);
                        }
                        c = info.superId();
                    }
                }
                case 0x22 -> {
                    long n = u4(off + 1 + idSize + 4);
                    long base = off + 1 + idSize + 4 + 4 + idSize;
                    for (long i = 0; i < n; i++) {
                        edge.to(id(base + i * idSize), "[" + i + "]");
                    }
                }
                case 0x20 -> {
                    ClassInfo info = classes.get(object);
                    if (info != null) {
                        for (long[] s : info.statics()) {
                            edge.to(s[1], "static " + strings.get(s[0]));
                        }
                    }
                }
                default -> {}
            }
        }

        private interface Edge {
            void to(long target, String via);
        }

        String paths(String wanted, int max) {
            long wantedClass = classId(wanted);
            if (wantedClass < 0) {
                return "heap paths: no class " + wanted + " is loaded";
            }
            StringBuilder out = new StringBuilder();
            int found = search(
                    object -> {
                        long off = offsets.get(object);
                        return off >= 0 && u1(off) == 0x21 && id(off + 1 + idSize + 4) == wantedClass;
                    },
                    max,
                    out);
            if (found == 0) {
                out.append("heap paths: no strongly reachable ").append(wanted).append(" in the dump\n");
            }
            return out.toString();
        }

        /** The path to the referent of {@link HeapPaths#watched}, read from this class's static field in the dump. */
        String pathToWatched() {
            long self = classId(HeapPaths.class.getName().replace('.', '/'));
            ClassInfo info = self < 0 ? null : classes.get(self);
            long ref = -1;
            if (info != null) {
                for (long[] s : info.statics()) {
                    if ("watched".equals(strings.get(s[0]))) {
                        ref = s[1];
                    }
                }
            }
            long target = ref <= 0 ? -1 : referent(ref);
            if (target <= 0) {
                return "heap paths: the watched object was collected before the dump";
            }
            StringBuilder out = new StringBuilder();
            if (search(object -> object == target, 1, out) == 0) {
                out.append("heap paths: ")
                        .append(describe(target))
                        .append(" is not strongly reachable in the dump (only weakly: it is on its way out)\n");
            }
            return out.toString();
        }

        private long classId(String name) {
            return classNames.entrySet().stream()
                    .filter(e -> name.equals(e.getValue()))
                    .map(Map.Entry::getKey)
                    .findFirst()
                    .orElse(-1L);
        }

        /** The {@code referent} of the {@link Reference} {@code ref}, which {@link #eachReference} leaves out. */
        private long referent(long ref) {
            long off = offsets.get(ref);
            if (off < 0 || u1(off) != 0x21) {
                return -1;
            }
            long pos = off + 1 + idSize + 4 + idSize + 4;
            for (long c = id(off + 1 + idSize + 4); c != 0; ) {
                ClassInfo info = classes.get(c);
                if (info == null) {
                    return -1;
                }
                boolean reference = "java/lang/ref/Reference".equals(classNames.get(c));
                for (int i = 0; i < info.fieldNames().length; i++) {
                    if (reference && "referent".equals(strings.get(info.fieldNames()[i]))) {
                        return id(pos);
                    }
                    pos += size(info.fieldTypes()[i]);
                }
                c = info.superId();
            }
            return -1;
        }

        /**
         * Walks the strong references breadth-first from every GC root and describes the shortest path to each object
         * {@code wanted} accepts, up to {@code max} of them. Returns how many it found.
         */
        private int search(LongPredicate wanted, int max, StringBuilder out) {
            LongMap parent = new LongMap(1 << 22);
            Map<Long, String> via = new HashMap<>();
            Map<Long, long[]> rootOf = new HashMap<>();
            ArrayDeque<Long> queue = new ArrayDeque<>();
            for (long[] root : roots) {
                if (root[0] != 0 && !parent.contains(root[0])) {
                    parent.put(root[0], -1);
                    rootOf.put(root[0], root);
                    queue.add(root[0]);
                }
            }
            int found = 0;
            while (!queue.isEmpty() && found < max) {
                long object = queue.poll();
                if (wanted.test(object)) {
                    found++;
                    describePath(object, parent, via, rootOf, out);
                }
                eachReference(object, (target, name) -> {
                    if (target != 0 && !parent.contains(target)) {
                        parent.put(target, object);
                        via.put(target, name);
                        queue.add(target);
                    }
                });
            }
            return found;
        }

        private void describePath(
                long object, LongMap parent, Map<Long, String> via, Map<Long, long[]> rootOf, StringBuilder out) {
            List<Long> chain = new ArrayList<>();
            for (long c = object; c != -1; c = parent.get(c)) {
                chain.add(c);
            }
            Collections.reverse(chain);
            out.append("a live ").append(describe(object)).append(", held by:\n");
            out.append("  root: ")
                    .append(describeRoot(rootOf.get(chain.get(0))))
                    .append('\n');
            for (int i = 0; i < chain.size(); i++) {
                long c = chain.get(i);
                out.append("  ")
                        .append(i == 0 ? "" : "." + via.get(c) + " -> ")
                        .append(describe(c))
                        .append('\n');
            }
        }

        private String describeRoot(long[] root) {
            String kind = switch ((int) root[1]) {
                case 0x01 -> "JNI global";
                case 0x02 -> "JNI local";
                case 0x03 -> "Java frame";
                case 0x04 -> "native stack";
                case 0x05 -> "system class";
                case 0x06 -> "thread block";
                case 0x07 -> "monitor";
                case 0x08 -> "thread";
                default -> "unknown";
            };
            if (root[2] < 0) {
                return kind;
            }
            Long thread = threadObjectBySerial.get(root[2]);
            String where = kind + " of thread " + (thread == null ? "?" : threadName(thread));
            if (root[3] >= 0) {
                long[] trace = traces.get(traceByThreadSerial.getOrDefault(root[2], -1L));
                if (trace != null && root[3] < trace.length) {
                    where += " at " + frames.get(trace[(int) root[3]]);
                }
            }
            return where;
        }

        private String describe(long object) {
            long off = offsets.get(object);
            if (off < 0) {
                return "?" + Long.toHexString(object);
            }
            return switch (u1(off)) {
                case 0x21 -> classNames.get(id(off + 1 + idSize + 4)) + "@" + Long.toHexString(object);
                case 0x22 -> classNames.get(id(off + 1 + idSize + 4 + 4)) + "@" + Long.toHexString(object);
                case 0x20 -> "class " + classNames.get(object);
                default -> "array@" + Long.toHexString(object);
            };
        }

        /** A thread's name, read from its {@code name} field (a Latin-1 or UTF-16 string). */
        private String threadName(long thread) {
            long name = field(thread, "name");
            long value = name <= 0 ? -1 : field(name, "value");
            long off = value <= 0 ? -1 : offsets.get(value);
            if (off < 0 || u1(off) != 0x23) {
                return "?";
            }
            int n = (int) u4(off + 1 + idSize + 4);
            byte[] b = new byte[n];
            for (int i = 0; i < n; i++) {
                b[i] = (byte) u1(off + 1 + idSize + 4 + 4 + 1 + i);
            }
            long coder = byteField(name, "coder");
            return new String(b, coder == 1 ? StandardCharsets.UTF_16LE : StandardCharsets.ISO_8859_1);
        }

        private long field(long object, String wanted) {
            long[] found = {-1};
            eachReference(object, (target, name) -> {
                if (found[0] < 0 && wanted.equals(name)) {
                    found[0] = target;
                }
            });
            return found[0];
        }

        private long byteField(long object, String wanted) {
            long off = offsets.get(object);
            if (off < 0 || u1(off) != 0x21) {
                return -1;
            }
            long pos = off + 1 + idSize + 4 + idSize + 4;
            for (long c = id(off + 1 + idSize + 4); c != 0; ) {
                ClassInfo info = classes.get(c);
                if (info == null) {
                    return -1;
                }
                for (int i = 0; i < info.fieldNames().length; i++) {
                    if (wanted.equals(strings.get(info.fieldNames()[i])) && info.fieldTypes()[i] == 8) {
                        return u1(pos);
                    }
                    pos += size(info.fieldTypes()[i]);
                }
                c = info.superId();
            }
            return -1;
        }
    }

    /** An open-addressing map from object id to a long; {@code -1} for a missing key. */
    private static final class LongMap {
        private static final long EMPTY = Long.MIN_VALUE;
        private long[] keys;
        private long[] values;
        private int size;

        LongMap(int capacity) {
            keys = new long[capacity];
            values = new long[capacity];
            Arrays.fill(keys, EMPTY);
        }

        private int slot(long key) {
            return (int) (((key * 0x9E3779B97F4A7C15L) >>> 20) & (keys.length - 1));
        }

        void put(long key, long value) {
            if (size * 2 >= keys.length) {
                grow();
            }
            int i = slot(key);
            while (keys[i] != EMPTY && keys[i] != key) {
                i = (i + 1) & (keys.length - 1);
            }
            if (keys[i] == EMPTY) {
                size++;
            }
            keys[i] = key;
            values[i] = value;
        }

        long get(long key) {
            for (int i = slot(key); keys[i] != EMPTY; i = (i + 1) & (keys.length - 1)) {
                if (keys[i] == key) {
                    return values[i];
                }
            }
            return -1;
        }

        boolean contains(long key) {
            for (int i = slot(key); keys[i] != EMPTY; i = (i + 1) & (keys.length - 1)) {
                if (keys[i] == key) {
                    return true;
                }
            }
            return false;
        }

        private void grow() {
            long[] oldKeys = keys;
            long[] oldValues = values;
            keys = new long[oldKeys.length * 2];
            values = new long[oldKeys.length * 2];
            Arrays.fill(keys, EMPTY);
            size = 0;
            for (int i = 0; i < oldKeys.length; i++) {
                if (oldKeys[i] != EMPTY) {
                    put(oldKeys[i], oldValues[i]);
                }
            }
        }
    }
}

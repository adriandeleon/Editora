package com.editora.ui;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.SplittableRandom;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import com.editora.editops.LineEndings;
import com.editora.editor.InitialDocument;
import com.editora.editorconfig.EditorConfigCharset;
import com.editora.io.AtomicFileWrite;
import com.editora.testkit.PropertyRuns;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Randomized model-based test of the save and reload path: random files (LF, CRLF, CR or mixed line endings, with or
 * without a byte-order mark, UTF-8 / UTF-16 / Latin-1, non-ASCII and surrogate pairs, empty and very long lines,
 * with and without a final line break) are opened as the editor opens them ({@link EditorConfigCharset#decodeLossless},
 * {@link InitialDocument#ofText}), edited, converted and saved as it saves them ({@link MixedLineEndings#decide},
 * {@link LineEndings#apply}, {@link SaveEncoding#plan}, {@link AtomicFileWrite#writeDocument}) into a temporary folder,
 * then read back. The model is the document text, its line ending and its charset; it says what the bytes and the
 * reloaded document must be.
 *
 * <p>Each case prints its seed when it fails; replay it with {@code -Deditora.propertySeed=<seed>}, and run more
 * cases with {@code -Deditora.propertyCases=<n>} ({@link PropertyRuns}).
 */
class SaveReloadPropertyTest {

    private static final int CASES = 200;
    private static final int OPS = 6;

    /** How a file's charset is known: by its BOM, by an {@code .editorconfig} rule, or the UTF-8 default. */
    enum Encoding {
        UTF_8(EditorConfigCharset.UTF_8, null, true),
        UTF_8_BOM(EditorConfigCharset.UTF_8_BOM, null, true),
        UTF_16LE(EditorConfigCharset.UTF_16LE, null, true),
        UTF_16BE(EditorConfigCharset.UTF_16BE, null, true),
        UTF_16LE_NO_BOM(EditorConfigCharset.UTF_16LE, EditorConfigCharset.UTF_16LE, false),
        LATIN1(EditorConfigCharset.LATIN1, EditorConfigCharset.LATIN1, true);

        final String charset;
        final @Nullable String declared;
        final boolean bom;

        Encoding(String charset, @Nullable String declared, boolean bom) {
            this.charset = charset;
            this.declared = declared;
            this.bom = bom;
        }
    }

    /** Line text pieces; no line break, no BOM character, nothing a binary sniff would reject. */
    private static final String[] UNICODE = {"a", "Zz", " ", "\t", "é", "中文", "😀", "�", "ß", "x=1;"};

    private static final String[] LATIN = {"a", "Zz", " ", "\t", "é", "ß", "ÿ", "x=1;", "©"};

    private static final String[] TERMINATORS = {"\n", "\r\n", "\r"};

    enum Kind {
        EDIT,
        CONVERT,
        SAVE_AND_RELOAD
    }

    record Op(Kind kind, long sub) {
        @Override
        public String toString() {
            return kind.name().toLowerCase(Locale.ROOT) + (kind == Kind.SAVE_AND_RELOAD ? "" : "(" + sub + ")");
        }
    }

    @TempDir
    Path dir;

    @Test
    void savedFilesReloadAsTheTextLineEndingAndEncodingTheyWereSavedWith() {
        AtomicInteger files = new AtomicInteger();
        PropertyRuns.check("save/reload", CASES, r -> {
            Encoding encoding = Encoding.values()[r.nextInt(Encoding.values().length)];
            String content = randomFile(r, encoding);
            List<Op> ops = new ArrayList<>();
            for (int i = 0; i < OPS; i++) {
                Kind kind = i == OPS - 1 ? Kind.SAVE_AND_RELOAD : Kind.values()[r.nextInt(Kind.values().length)];
                ops.add(new Op(kind, r.nextLong()));
            }
            String setup = encoding + " " + quote(content.length() > 200 ? content.substring(0, 200) + "…" : content)
                    + " (" + content.length() + " chars)";
            return new PropertyRuns.Case<>(
                    setup,
                    ops,
                    list -> run(dir.resolve("f" + files.incrementAndGet() + ".txt"), encoding, content, list));
        });
    }

    /** What the editor holds for an open file. */
    private record Doc(
            String text,
            String lineEnding,
            String charset,
            boolean lineEndingConverted,
            MixedLineEndings.@Nullable Source mixed) {}

    private static @Nullable String run(Path file, Encoding encoding, String content, List<Op> ops) {
        byte[] original = EditorConfigCharset.encode(content, encoding.charset, encoding.bom);
        try {
            Files.write(file, original);
            AtomicReference<Doc> doc = new AtomicReference<>();
            String failure = open(file, encoding, content, doc);
            if (failure != null) {
                return "open: " + failure;
            }
            for (int i = 0; i < ops.size(); i++) {
                Op op = ops.get(i);
                Doc d = doc.get();
                SplittableRandom r = new SplittableRandom(op.sub);
                switch (op.kind) {
                    case EDIT -> {
                        String piece = pieces(encoding)[r.nextInt(pieces(encoding).length)];
                        String insert = r.nextBoolean() ? piece : piece + "\n";
                        int at = r.nextInt(d.text.length() + 1);
                        if (at > 0 && at < d.text.length() && Character.isLowSurrogate(d.text.charAt(at))) {
                            at--; // the editor never puts a caret inside a surrogate pair
                        }
                        String text = d.text.substring(0, at) + insert + d.text.substring(at);
                        doc.set(new Doc(text, d.lineEnding, d.charset, d.lineEndingConverted, d.mixed));
                    }
                    case CONVERT -> {
                        String label = List.of(LineEndings.LF, LineEndings.CRLF, LineEndings.CR)
                                .get(r.nextInt(3));
                        doc.set(new Doc(
                                d.text,
                                label,
                                d.charset,
                                d.lineEndingConverted || !label.equals(d.lineEnding),
                                d.mixed));
                    }
                    case SAVE_AND_RELOAD -> {
                        failure = saveAndReload(file, encoding, doc);
                        if (failure != null) {
                            return "op #" + i + " " + op + " of " + quote(d.text) + " as " + d.lineEnding + ": "
                                    + failure;
                        }
                    }
                }
            }
            return null;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** Opens the file as the editor does and checks what it holds against the model of {@code content}. */
    private static @Nullable String open(Path file, Encoding encoding, String content, AtomicReference<Doc> doc)
            throws IOException {
        byte[] bytes = Files.readAllBytes(file);
        EditorConfigCharset.Decoded decoded = EditorConfigCharset.decodeLossless(bytes, encoding.declared);
        InitialDocument loaded = InitialDocument.ofText(decoded.text());
        Terminators t = Terminators.of(content);
        if (!decoded.charset().equals(encoding.charset) || decoded.assumed()) {
            return "decoded as " + decoded.charset() + (decoded.assumed() ? " (assumed)" : "") + ", expected "
                    + encoding.charset;
        }
        if (!loaded.text().equals(t.lfText)) {
            return "text " + quote(loaded.text()) + ", expected " + quote(t.lfText);
        }
        if (!loaded.lineEnding().equals(t.dominant()) || loaded.mixedLineEndings() != t.mixed()) {
            return "line ending " + loaded.lineEnding() + (loaded.mixedLineEndings() ? " (mixed)" : "") + ", expected "
                    + t.dominant() + (t.mixed() ? " (mixed)" : "") + " for " + t;
        }
        MixedLineEndings.Source mixed = loaded.mixedLineEndings()
                ? new MixedLineEndings.Source(
                        file, bytes, loaded.text(), loaded.lineEnding(), false, new AtomicReference<>())
                : null;
        doc.set(new Doc(loaded.text(), loaded.lineEnding(), decoded.charset(), false, mixed));
        return null;
    }

    /** Saves the document through the editor's save path, then checks the bytes and the reloaded document. */
    private static @Nullable String saveAndReload(Path file, Encoding encoding, AtomicReference<Doc> doc)
            throws IOException {
        Doc d = doc.get();
        byte[] before = Files.readAllBytes(file);
        MixedLineEndings.Decision decision = MixedLineEndings.decide(d.mixed, d.text, d.lineEnding, false, file);
        byte[] bytes;
        if (decision == MixedLineEndings.Decision.KEEP_BYTES) {
            bytes = d.mixed == null ? before : d.mixed.bytes();
        } else {
            String text = LineEndings.apply(d.text, d.lineEnding);
            boolean utf16 =
                    d.charset.equals(EditorConfigCharset.UTF_16LE) || d.charset.equals(EditorConfigCharset.UTF_16BE);
            SaveEncoding.Plan plan = SaveEncoding.plan(text, d.charset, false, !(utf16 && !encoding.bom));
            if (plan.bytes() == null || plan.fallbackFrom() != null) {
                return "the save was refused or fell back: " + plan;
            }
            bytes = plan.bytes();
        }
        AtomicFileWrite.Outcome outcome = AtomicFileWrite.writeDocument(file, bytes, () -> true, file.getParent());
        if (outcome == AtomicFileWrite.Outcome.SKIPPED) {
            return "the write was skipped";
        }
        byte[] written = Files.readAllBytes(file);
        if (!Arrays.equals(written, bytes)) {
            return "the file does not hold the bytes written";
        }
        boolean unchanged = d.mixed == null
                ? d.text.equals(Terminators.of(decodedText(before, encoding)).lfText) && !d.lineEndingConverted
                : decision == MixedLineEndings.Decision.KEEP_BYTES;
        if (unchanged && !Arrays.equals(written, before)) {
            return "an unedited document was not written back byte for byte";
        }

        // Reload, and compare with the model: the same text, the line ending saved, the same charset.
        String reloadedContent = decodedText(written, encoding);
        AtomicReference<Doc> again = new AtomicReference<>();
        String failure = open(file, encoding, reloadedContent, again);
        if (failure != null) {
            return "reload: " + failure;
        }
        Doc r = again.get();
        if (!r.text.equals(d.text)) {
            return "reloaded " + quote(r.text) + ", saved " + quote(d.text);
        }
        if (!r.charset.equals(d.charset)) {
            return "reloaded as " + r.charset + ", saved as " + d.charset;
        }
        String expectedEnding = decision == MixedLineEndings.Decision.KEEP_BYTES
                ? d.mixed == null ? d.lineEnding : d.mixed.lineEnding()
                : d.text.indexOf('\n') < 0 ? LineEndings.LF : d.lineEnding;
        if (!r.lineEnding.equals(expectedEnding)) {
            return "reloaded with " + r.lineEnding + ", saved with " + expectedEnding;
        }
        if ((r.mixed != null) != (decision == MixedLineEndings.Decision.KEEP_BYTES)) {
            return r.mixed != null ? "a normalising save left the file mixed" : "kept bytes are no longer mixed";
        }
        doc.set(r);
        return null;
    }

    private static String decodedText(byte[] bytes, Encoding encoding) {
        return EditorConfigCharset.decodeLossless(bytes, encoding.declared).text();
    }

    /** The model's own reading of a file's line breaks: each {@code \r\n}, lone {@code \r} or {@code \n}. */
    record Terminators(String lfText, int lf, int crlf, int cr) {
        static Terminators of(String content) {
            StringBuilder lfText = new StringBuilder();
            int lf = 0;
            int crlf = 0;
            int cr = 0;
            for (int i = 0; i < content.length(); i++) {
                char c = content.charAt(i);
                if (c == '\r' && i + 1 < content.length() && content.charAt(i + 1) == '\n') {
                    crlf++;
                    i++;
                    lfText.append('\n');
                } else if (c == '\r') {
                    cr++;
                    lfText.append('\n');
                } else {
                    lf += c == '\n' ? 1 : 0;
                    lfText.append(c);
                }
            }
            return new Terminators(lfText.toString(), lf, crlf, cr);
        }

        /** The most frequent line break; LF on a tie with LF or when there is none, CRLF on a CRLF/CR tie. */
        String dominant() {
            if (crlf > lf && crlf >= cr) {
                return LineEndings.CRLF;
            }
            return cr > lf && cr > crlf ? LineEndings.CR : LineEndings.LF;
        }

        boolean mixed() {
            return (lf > 0 ? 1 : 0) + (crlf > 0 ? 1 : 0) + (cr > 0 ? 1 : 0) > 1;
        }

        @Override
        public String toString() {
            return "LF=" + lf + " CRLF=" + crlf + " CR=" + cr;
        }
    }

    private static String[] pieces(Encoding encoding) {
        return encoding == Encoding.LATIN1 ? LATIN : UNICODE;
    }

    /** A file: lines of random pieces (sometimes empty, once in a while very long), each with a line break. */
    private static String randomFile(SplittableRandom r, Encoding encoding) {
        String[] pieces = pieces(encoding);
        int style = r.nextInt(4); // LF, CRLF, CR, or mixed
        int lines = r.nextInt(10);
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < lines; i++) {
            int count = r.nextInt(5) == 0 ? 0 : r.nextInt(6);
            if (r.nextInt(25) == 0) {
                count = 5_000 + r.nextInt(20_000); // a very long line
            }
            for (int k = 0; k < count; k++) {
                sb.append(pieces[r.nextInt(pieces.length)]);
            }
            boolean last = i == lines - 1;
            if (!last || r.nextBoolean()) {
                sb.append(style < 3 ? TERMINATORS[style] : TERMINATORS[r.nextInt(TERMINATORS.length)]);
            }
        }
        return sb.toString();
    }

    private static String quote(String s) {
        StringBuilder sb = new StringBuilder("\"");
        for (char c : s.toCharArray()) {
            switch (c) {
                case '\n' -> sb.append("\\n");
                case '\r' -> sb.append("\\r");
                case '\t' -> sb.append("\\t");
                default -> {
                    if (c < 0x20 || c > 0x7E) {
                        sb.append(String.format("\\u%04X", (int) c));
                    } else {
                        sb.append(c);
                    }
                }
            }
        }
        return sb.append('"').toString();
    }
}

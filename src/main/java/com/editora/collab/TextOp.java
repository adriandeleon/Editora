package com.editora.collab;

import java.util.ArrayList;
import java.util.List;

import org.jspecify.annotations.Nullable;

/**
 * One edit to a whole document, as live collaboration sends and transforms it: a run of parts that together walk
 * the document from start to end — keep ({@link Retain}) some characters, {@link Insert} text, {@link Delete} some
 * characters. Lengths are UTF-16 code units, the units RichTextFX positions use, so they mean the same on every
 * peer.
 *
 * <p>An operation applies to a document of exactly {@link #baseLength()} characters and leaves one of
 * {@link #targetLength()}. Its parts are kept in one canonical form (no empty part, no two of a kind next to each
 * other, an insert before a delete at the same place), so two operations that do the same thing are
 * {@link #equals equal}.
 *
 * <p>Immutable and pure. The transform is the plain-text one of the Jupiter / {@code ot.js} model: with a host
 * that orders every edit, it is all the sync needs.
 */
public final class TextOp {

    /** A part of an operation. */
    public sealed interface Part permits Retain, Insert, Delete {
        /** Characters of the document this part walks over (retain, delete) or adds (insert). */
        int length();
    }

    /** Keeps {@code count} characters as they are. */
    public record Retain(int count) implements Part {
        public Retain {
            if (count <= 0) {
                throw new IllegalArgumentException("retain " + count);
            }
        }

        @Override
        public int length() {
            return count;
        }
    }

    /** Inserts {@code text} here. */
    public record Insert(String text) implements Part {
        public Insert {
            if (text.isEmpty()) {
                throw new IllegalArgumentException("empty insert");
            }
        }

        @Override
        public int length() {
            return text.length();
        }
    }

    /** Deletes the next {@code count} characters. */
    public record Delete(int count) implements Part {
        public Delete {
            if (count <= 0) {
                throw new IllegalArgumentException("delete " + count);
            }
        }

        @Override
        public int length() {
            return count;
        }
    }

    /** Two operations transformed past each other: {@code a} now applies after {@code b}, {@code b} after {@code a}. */
    public record Pair(TextOp a, TextOp b) {}

    /**
     * One replacement as an editor reports it: at {@code position} (in the document as it was when this replacement
     * ran, after the earlier ones of its batch), {@code removed} was replaced with {@code inserted}.
     */
    public record Replacement(int position, String removed, String inserted) {}

    /** A replacement of the range {@code [start, end)} of the operation's base document with {@code text}. */
    public record Splice(int start, int end, String text) {}

    /** Reads part of a document: {@code [start, end)}. Lets {@link #invert} read only what it needs. */
    @FunctionalInterface
    public interface TextSlice {
        String slice(int start, int end);

        static TextSlice of(CharSequence text) {
            return (start, end) -> text.subSequence(start, end).toString();
        }
    }

    private final List<Part> parts;
    private final int baseLength;
    private final int targetLength;

    private TextOp(List<Part> parts, int baseLength, int targetLength) {
        this.parts = parts;
        this.baseLength = baseLength;
        this.targetLength = targetLength;
    }

    /** The operation that changes nothing in a document of {@code length} characters. */
    public static TextOp identity(int length) {
        return builder().retain(length).build();
    }

    public static Builder builder() {
        return new Builder();
    }

    /** The parts, in canonical form. */
    public List<Part> parts() {
        return parts;
    }

    /** The length of the document this operation applies to. */
    public int baseLength() {
        return baseLength;
    }

    /** The length of the document it leaves. */
    public int targetLength() {
        return targetLength;
    }

    /** Whether it changes nothing. */
    public boolean isNoop() {
        for (Part p : parts) {
            if (!(p instanceof Retain)) {
                return false;
            }
        }
        return true;
    }

    /** The document after this operation. */
    public String apply(String doc) {
        if (doc.length() != baseLength) {
            throw new IllegalArgumentException("operation for " + baseLength + " chars applied to " + doc.length());
        }
        StringBuilder out = new StringBuilder(targetLength);
        int i = 0;
        for (Part p : parts) {
            switch (p) {
                case Retain r -> {
                    out.append(doc, i, i + r.count());
                    i += r.count();
                }
                case Insert s -> out.append(s.text());
                case Delete d -> i += d.count();
            }
        }
        return out.toString();
    }

    /**
     * This operation, then {@code next}, as one operation.
     *
     * @throws IllegalArgumentException if {@code next} does not apply to the document this one leaves
     */
    public TextOp compose(TextOp next) {
        if (targetLength != next.baseLength) {
            throw new IllegalArgumentException("compose: " + targetLength + " then " + next.baseLength);
        }
        Builder out = builder();
        Walk wa = new Walk(parts);
        Walk wb = new Walk(next.parts);
        Part a = wa.next();
        Part b = wb.next();
        while (a != null || b != null) {
            if (a instanceof Delete d) {
                out.delete(d.count());
                a = wa.next();
                continue;
            }
            if (b instanceof Insert s) {
                out.insert(s.text());
                b = wb.next();
                continue;
            }
            if (a == null || b == null) {
                throw new IllegalStateException("compose: parts out of step");
            }
            int n = Math.min(a.length(), b.length());
            if (a instanceof Retain && b instanceof Retain) {
                out.retain(n);
            } else if (a instanceof Insert s && b instanceof Retain) {
                out.insert(s.text().substring(0, n));
            } else if (a instanceof Retain && b instanceof Delete) {
                out.delete(n);
            } // an insert the next operation deletes: neither is left
            a = rest(a, n, wa);
            b = rest(b, n, wb);
        }
        return out.build();
    }

    /**
     * Transforms two operations made on the same document so each applies after the other, and both orders end in
     * the same document. Where both insert at one place, {@code a}'s text goes first: the host passes the incoming
     * guest edit as {@code a} and a guest its own pending edit, so every peer breaks the tie the same way.
     */
    public static Pair transform(TextOp a, TextOp b) {
        if (a.baseLength != b.baseLength) {
            throw new IllegalArgumentException("transform: " + a.baseLength + " vs " + b.baseLength);
        }
        Builder a2 = builder();
        Builder b2 = builder();
        Walk wa = new Walk(a.parts);
        Walk wb = new Walk(b.parts);
        Part pa = wa.next();
        Part pb = wb.next();
        while (pa != null || pb != null) {
            if (pa instanceof Insert s) {
                a2.insert(s.text());
                b2.retain(s.length());
                pa = wa.next();
                continue;
            }
            if (pb instanceof Insert s) {
                a2.retain(s.length());
                b2.insert(s.text());
                pb = wb.next();
                continue;
            }
            if (pa == null || pb == null) {
                throw new IllegalStateException("transform: parts out of step");
            }
            int n = Math.min(pa.length(), pb.length());
            if (pa instanceof Retain && pb instanceof Retain) {
                a2.retain(n);
                b2.retain(n);
            } else if (pa instanceof Delete && pb instanceof Retain) {
                a2.delete(n);
            } else if (pa instanceof Retain && pb instanceof Delete) {
                b2.delete(n);
            } // both delete the same characters: nothing left to do for either
            pa = rest(pa, n, wa);
            pb = rest(pb, n, wb);
        }
        return new Pair(a2.build(), b2.build());
    }

    /**
     * The operation that undoes this one, applied to the document this one leaves. {@code before} is the document
     * this one applied to; only the deleted ranges are read from it.
     */
    public TextOp invert(TextSlice before) {
        Builder out = builder();
        int i = 0;
        for (Part p : parts) {
            switch (p) {
                case Retain r -> {
                    out.retain(r.count());
                    i += r.count();
                }
                case Insert s -> out.delete(s.length());
                case Delete d -> {
                    out.insert(before.slice(i, i + d.count()));
                    i += d.count();
                }
            }
        }
        return out.build();
    }

    /** {@link #invert(TextSlice)} reading from the whole document. */
    public TextOp invert(String before) {
        return invert(TextSlice.of(before));
    }

    /**
     * Where position {@code pos} of the base document is in the document this operation leaves. Text deleted
     * around it pulls it to the deletion point. Text inserted exactly at it pushes it past the insert when
     * {@code stickAfter}, and leaves it in front otherwise.
     */
    public int transformPosition(int pos, boolean stickAfter) {
        if (pos < 0 || pos > baseLength) {
            throw new IllegalArgumentException("position " + pos + " outside 0.." + baseLength);
        }
        int i = 0;
        int o = 0;
        for (Part p : parts) {
            switch (p) {
                case Retain r -> {
                    if (pos < i + r.count()) {
                        return o + (pos - i);
                    }
                    i += r.count();
                    o += r.count();
                }
                case Insert s -> {
                    if (i == pos && !stickAfter) {
                        return o;
                    }
                    o += s.length();
                }
                case Delete d -> {
                    if (pos < i + d.count()) {
                        return o;
                    }
                    i += d.count();
                }
            }
        }
        return o;
    }

    /**
     * The operation that makes {@code replacements} — an editor's batch, each at the position it had when it ran —
     * on a document of {@code length} characters.
     *
     * @throws IllegalArgumentException if a replacement falls outside the document as it then stood
     */
    public static TextOp fromReplacements(int length, List<Replacement> replacements) {
        TextOp op = identity(length);
        int current = length;
        for (Replacement r : replacements) {
            int removed = r.removed().length();
            if (r.position() < 0 || r.position() + removed > current) {
                throw new IllegalArgumentException("replacement at " + r.position() + "+" + removed + " in " + current);
            }
            TextOp one = builder()
                    .retain(r.position())
                    .delete(removed)
                    .insert(r.inserted())
                    .retain(current - r.position() - removed)
                    .build();
            op = op.compose(one);
            current = one.targetLength;
        }
        return op;
    }

    /**
     * The inverse of {@link #fromReplacements}{@code (length, replacements)}, without reading any document: each
     * replacement taken back, last first. {@code length} is the document's length before the batch.
     */
    public static TextOp inverseOf(int length, List<Replacement> replacements) {
        int after = length;
        for (Replacement r : replacements) {
            after += r.inserted().length() - r.removed().length();
        }
        List<Replacement> back = new ArrayList<>(replacements.size());
        for (int i = replacements.size() - 1; i >= 0; i--) {
            Replacement r = replacements.get(i);
            back.add(new Replacement(r.position(), r.inserted(), r.removed()));
        }
        return fromReplacements(after, back);
    }

    /** The ranges of the document this operation leaves that it inserted, first to last, as {start, end}. */
    public List<int[]> insertedRanges() {
        List<int[]> out = new ArrayList<>();
        int o = 0;
        for (Part p : parts) {
            if (p instanceof Insert s) {
                out.add(new int[] {o, o + s.length()});
            }
            if (!(p instanceof Delete)) {
                o += p.length();
            }
        }
        return out;
    }

    /** Where in the document this operation leaves its first change is, or -1 if it changes nothing. */
    public int firstChange() {
        int o = 0;
        for (Part p : parts) {
            if (!(p instanceof Retain)) {
                return o;
            }
            o += p.length();
        }
        return -1;
    }

    /**
     * This operation as replacements of ranges of its base document, last first: applied in that order, each one's
     * range is still where it was, which is how an editor's multi-change applies them.
     */
    public List<Splice> toSplices() {
        List<Splice> out = new ArrayList<>();
        int i = 0;
        int start = -1;
        StringBuilder text = new StringBuilder();
        for (Part p : parts) {
            if (p instanceof Retain r) {
                if (start >= 0) {
                    out.add(new Splice(start, i, text.toString()));
                    start = -1;
                    text.setLength(0);
                }
                i += r.count();
                continue;
            }
            if (start < 0) {
                start = i;
            }
            if (p instanceof Insert s) {
                text.append(s.text());
            } else {
                i += p.length();
            }
        }
        if (start >= 0) {
            out.add(new Splice(start, i, text.toString()));
        }
        return out.reversed();
    }

    @Override
    public boolean equals(@Nullable Object o) {
        return o instanceof TextOp other
                && baseLength == other.baseLength
                && targetLength == other.targetLength
                && parts.equals(other.parts);
    }

    @Override
    public int hashCode() {
        return parts.hashCode() * 31 + baseLength;
    }

    @Override
    public String toString() {
        StringBuilder b = new StringBuilder("TextOp[");
        for (Part p : parts) {
            switch (p) {
                case Retain r -> b.append(r.count()).append(' ');
                case Insert s ->
                    b.append('"').append(s.text().replace("\n", "\\n")).append("\" ");
                case Delete d -> b.append(-d.count()).append(' ');
            }
        }
        return b.toString().trim() + "]";
    }

    /** What is left of {@code p} after its first {@code n} characters, or the walk's next part if nothing is. */
    private static @Nullable Part rest(Part p, int n, Walk walk) {
        if (p.length() == n) {
            return walk.next();
        }
        return switch (p) {
            case Retain r -> new Retain(r.count() - n);
            case Insert s -> new Insert(s.text().substring(n));
            case Delete d -> new Delete(d.count() - n);
        };
    }

    /** Steps through a part list. */
    private static final class Walk {
        private final List<Part> parts;
        private int index;

        Walk(List<Part> parts) {
            this.parts = parts;
        }

        @Nullable
        Part next() {
            return index < parts.size() ? parts.get(index++) : null;
        }
    }

    /** Builds an operation in canonical form; empty parts are skipped. */
    public static final class Builder {
        private final ArrayList<Part> parts = new ArrayList<>();
        private int base;
        private int target;

        private Builder() {}

        public Builder retain(int count) {
            if (count < 0) {
                throw new IllegalArgumentException("retain " + count);
            }
            if (count == 0) {
                return this;
            }
            base = Math.addExact(base, count);
            target = Math.addExact(target, count);
            if (!parts.isEmpty() && parts.getLast() instanceof Retain last) {
                parts.set(parts.size() - 1, new Retain(last.count() + count));
            } else {
                parts.add(new Retain(count));
            }
            return this;
        }

        public Builder insert(String text) {
            if (text.isEmpty()) {
                return this;
            }
            target = Math.addExact(target, text.length());
            int size = parts.size();
            if (size > 0 && parts.get(size - 1) instanceof Insert last) {
                parts.set(size - 1, new Insert(last.text() + text));
            } else if (size > 0 && parts.get(size - 1) instanceof Delete) {
                // Canonical form: the insert goes before a delete at the same place (same result either way).
                if (size > 1 && parts.get(size - 2) instanceof Insert before) {
                    parts.set(size - 2, new Insert(before.text() + text));
                } else {
                    parts.add(size - 1, new Insert(text));
                }
            } else {
                parts.add(new Insert(text));
            }
            return this;
        }

        public Builder delete(int count) {
            if (count < 0) {
                throw new IllegalArgumentException("delete " + count);
            }
            if (count == 0) {
                return this;
            }
            base = Math.addExact(base, count);
            if (!parts.isEmpty() && parts.getLast() instanceof Delete last) {
                parts.set(parts.size() - 1, new Delete(last.count() + count));
            } else {
                parts.add(new Delete(count));
            }
            return this;
        }

        public TextOp build() {
            return new TextOp(List.copyOf(parts), base, target);
        }
    }
}

package com.editora.collab;

import java.util.List;
import java.util.Random;

/** Random documents and operations for the collaboration tests. Seeded by the caller, so a failure replays. */
final class OpFuzz {

    /** Insert tokens: letters, a line break, an accented letter and a surrogate pair kept whole. */
    static final List<String> TOKENS = List.of("a", "b", "c", "x", "\n", "é", "😀");

    private OpFuzz() {}

    static String randomText(Random r, List<String> tokens, int maxTokens) {
        StringBuilder b = new StringBuilder();
        int n = 1 + r.nextInt(maxTokens);
        for (int i = 0; i < n; i++) {
            b.append(tokens.get(r.nextInt(tokens.size())));
        }
        return b.toString();
    }

    static String randomDoc(Random r) {
        return r.nextInt(5) == 0 ? "" : randomText(r, TOKENS, 30);
    }

    /** A random edit of {@code doc} that never splits a surrogate pair. */
    static TextOp randomOp(Random r, String doc) {
        return randomOp(r, doc, TOKENS, true);
    }

    /** A random edit of {@code doc}, inserting {@code tokens}, deleting only when {@code deletes}. */
    static TextOp randomOp(Random r, String doc, List<String> tokens, boolean deletes) {
        TextOp.Builder b = TextOp.builder();
        int i = 0;
        int n = doc.length();
        boolean changed = false;
        while (i < n) {
            int k = 1 + r.nextInt(Math.min(n - i, 6));
            if (i + k < n && Character.isLowSurrogate(doc.charAt(i + k))) {
                k++;
            }
            int choice = r.nextInt(6);
            if (choice == 0 && deletes) {
                b.delete(k);
                i += k;
                changed = true;
            } else if (choice == 1) {
                b.insert(randomText(r, tokens, 3));
                changed = true;
            } else {
                b.retain(k);
                i += k;
            }
        }
        if (!changed || r.nextInt(4) == 0) {
            b.insert(randomText(r, tokens, 3));
        }
        return b.build();
    }

    static boolean hasLoneSurrogate(String s) {
        return CollabCodec.hasLoneSurrogate(s);
    }
}

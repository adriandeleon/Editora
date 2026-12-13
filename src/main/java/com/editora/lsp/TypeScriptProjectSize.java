package com.editora.lsp;

import java.nio.file.Path;
import java.util.Set;

/**
 * Whether a TypeScript / JavaScript root is large enough for a tsserver with a raised heap to count against the
 * heavy-server caps ({@link LspSlots}).
 *
 * <p>Measured on 2026-12-09 ({@code docs/ade-lsp-memory-2026-12.md}): the semantic tsserver holds the whole program, 1.15
 * GB on Playwright (1,422 files) and 7.5 GB on VS Code (12,622 files), about 0.56 MB a file over a 0.35 GB base. A heap
 * raised for one large project applies to every project, but a small one never fills it: below about
 * {@link LspSlots#LARGE_TYPESCRIPT_FILES} files the program stays under one slot's worth (1.6 GB), so its tsserver
 * never waits however large the heap.
 *
 * <p>The count takes TypeScript and JavaScript sources ({@code .ts .tsx .mts .cts .js .jsx .mjs .cjs}, declaration
 * files included) and skips hidden folders, package folders ({@code node_modules}, {@code bower_components},
 * {@code jspm_packages}: tsconfig's default excludes) and the usual build output ({@code dist}, {@code out}, which hold
 * the same program again as JavaScript). It stops at the threshold, and after {@link PythonProjectSize#MAX_ENTRIES}
 * entries without reaching it. Reads the disk: never on the FX thread.
 */
final class TypeScriptProjectSize {

    private static final Set<String> SKIPPED =
            Set.of("node_modules", "bower_components", "jspm_packages", "dist", "out");

    private static final Set<String> SOURCES = Set.of("ts", "tsx", "mts", "cts", "js", "jsx", "mjs", "cjs");

    private TypeScriptProjectSize() {}

    /** Whether {@code root} holds at least {@code threshold} TypeScript / JavaScript sources outside the excludes. */
    static boolean large(Path root, int threshold) {
        return count(root, threshold, PythonProjectSize.MAX_ENTRIES) >= threshold;
    }

    /**
     * The TypeScript / JavaScript sources under {@code root}, counted until {@code stopAt} or until {@code maxEntries}
     * files and folders have been looked at. 0 when {@code root} is not a folder.
     */
    static int count(Path root, int stopAt, int maxEntries) {
        return SourceCount.count(
                root,
                stopAt,
                maxEntries,
                dir -> {
                    String n = SourceCount.name(dir);
                    return n.startsWith(".") || SKIPPED.contains(n);
                },
                n -> {
                    int dot = n.lastIndexOf('.');
                    return dot > 0 && SOURCES.contains(n.substring(dot + 1));
                });
    }
}

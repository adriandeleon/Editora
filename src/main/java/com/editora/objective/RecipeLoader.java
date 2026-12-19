package com.editora.objective;

import java.io.IOException;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

import org.jspecify.annotations.Nullable;

/**
 * Reads a project's workflow recipes (O9): the {@code .json} files of its {@code .editora/workflows/}, each checked
 * ({@link Recipe#parse}) and fingerprinted. And what may happen with one ({@link #gate}): used only once its folder is
 * trusted and this very file approved, as {@code .editora/worktree.json} is. Reads block: call it off the FX thread.
 */
public final class RecipeLoader {

    /** Where a project keeps its recipes. */
    public static final String FOLDER = ".editora/workflows";

    /** The resource a starter recipe is copied from (C3: the composer's "No recipes: create one"). */
    static final String STARTER = "starter-recipe.json";

    /**
     * Writes a starter recipe in {@code project}'s {@link #FOLDER}, never over a file: {@code feature.json}, else
     * {@code feature-2.json} and on. Returns the file written. Blocks: off the FX thread.
     */
    public static Path createStarter(Path project) throws java.io.IOException {
        Path dir = project.resolve(FOLDER);
        Files.createDirectories(dir);
        byte[] text;
        try (java.io.InputStream in = RecipeLoader.class.getResourceAsStream(STARTER)) {
            if (in == null) {
                throw new java.io.IOException("The starter recipe is missing from this build");
            }
            text = in.readAllBytes();
        }
        for (int n = 1; n < 100; n++) {
            Path file = dir.resolve(n == 1 ? "feature.json" : "feature-" + n + ".json");
            try {
                Files.write(file, text, java.nio.file.StandardOpenOption.CREATE_NEW);
                return file;
            } catch (java.nio.file.FileAlreadyExistsException taken) {
                // the next name
            }
        }
        throw new java.io.IOException("Too many feature recipes in " + dir);
    }

    /** Most files read from one project; the rest are left out, the first by name kept. */
    public static final int MAX_FILES = 50;

    /** A recipe's file name: plain, so it is shown and kept as it is. */
    private static final Pattern NAME = Pattern.compile("[A-Za-z0-9][A-Za-z0-9._-]{0,63}\\.json");

    private RecipeLoader() {}

    /**
     * One file read.
     *
     * @param file its name in {@link #FOLDER}
     * @param fingerprint {@link Recipe#fingerprint} of its text; empty when it could not be read
     * @param parsed its recipe, or why it has none
     */
    public record Entry(String file, String fingerprint, Recipe.Parsed parsed) {

        /** Its recipe; null when it has none. */
        public @Nullable Recipe recipe() {
            return parsed.recipe();
        }

        /** Its recipe as chosen, the fingerprint with it; null when it has none. */
        public Recipe.@Nullable Chosen chosen() {
            Recipe r = parsed.recipe();
            return r == null ? null : new Recipe.Chosen(file, fingerprint, r);
        }
    }

    /** What may happen with a project's recipe. */
    public enum Gate {
        /** Trusted, and this very file approved: it is used when chosen. */
        USE,
        /** Trusted, but this file was never approved, or changed since: shown and asked about when chosen. */
        ASK,
        /** The folder is not trusted: it is not offered. */
        UNTRUSTED
    }

    /**
     * What may happen with a file of {@code fingerprint} in a folder that is {@code trusted}, {@code approved} the
     * fingerprint approved for it (null: none). Pure.
     */
    public static Gate gate(boolean trusted, @Nullable String approved, String fingerprint) {
        if (!trusted) {
            return Gate.UNTRUSTED;
        }
        return !fingerprint.isEmpty() && fingerprint.equals(approved) ? Gate.USE : Gate.ASK;
    }

    /**
     * {@code project}'s recipes, by file name; empty when it has none. A file that is a link, too big, not UTF-8 or not
     * a recipe is listed with why. Blocks.
     */
    public static List<Entry> list(Path project) {
        Path dir = project.resolve(FOLDER);
        if (!Files.isDirectory(dir, LinkOption.NOFOLLOW_LINKS)) {
            return List.of();
        }
        List<Path> files = new ArrayList<>();
        try (DirectoryStream<Path> stream = Files.newDirectoryStream(dir, "*.json")) {
            for (Path p : stream) {
                Path name = p.getFileName();
                if (name != null && NAME.matcher(name.toString()).matches()) {
                    files.add(p);
                }
            }
        } catch (IOException e) {
            return List.of();
        }
        files.sort(java.util.Comparator.comparing(p -> String.valueOf(p.getFileName())));
        List<Entry> out = new ArrayList<>();
        for (Path p : files.subList(0, Math.min(MAX_FILES, files.size()))) {
            out.add(read(p));
        }
        return out;
    }

    /** One file as an entry. Blocks. */
    static Entry read(Path file) {
        String name = String.valueOf(file.getFileName());
        try {
            if (!Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS)) {
                return problem(name, "link");
            }
            if (Files.size(file) > Recipe.MAX_BYTES) {
                return problem(name, "size", Recipe.MAX_BYTES / 1024);
            }
            byte[] bytes = Files.readAllBytes(file);
            String text = StandardCharsets.UTF_8
                    .newDecoder()
                    .decode(java.nio.ByteBuffer.wrap(bytes))
                    .toString();
            return new Entry(name, Recipe.fingerprint(text), Recipe.parse(text));
        } catch (CharacterCodingException e) {
            return problem(name, "json");
        } catch (IOException e) {
            return problem(name, "unreadable");
        }
    }

    private static Entry problem(String name, String key, Object... args) {
        return new Entry(name, "", new Recipe.Parsed(null, Recipe.Problem.of(key, args)));
    }
}

package com.editora.objective;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Locale;
import java.util.function.UnaryOperator;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.editora.io.AtomicFileWrite;

/**
 * A decision written as an architecture decision record (C6): a numbered Markdown file in the project's own folder of
 * them, else in {@link #FOLDER}. Its headings are English, the format's own words; what it says is the agent's and the
 * developer's. It never writes over a file.
 */
public final class DecisionRecord {

    /** Where records go in a project that has none. */
    public static final String FOLDER = "docs/adr";

    /** Where projects keep them, the likeliest first: a folder counts when it has a numbered record. */
    static final List<String> FOLDERS = List.of(
            FOLDER,
            "docs/adrs",
            "docs/decisions",
            "docs/architecture/decisions",
            "docs/architecture/adr",
            "doc/adr",
            "doc/decisions",
            "doc/architecture/decisions",
            "adr",
            "decisions");

    /** A record's file name: its number, then its title. */
    private static final Pattern NUMBERED = Pattern.compile("(\\d{1,6})[-_ ].*\\.(?:md|markdown|adoc)");

    /** The longest title in a file name. */
    private static final int MAX_SLUG = 60;

    private DecisionRecord() {}

    /**
     * Writes {@code d}, a decision the developer made, as a record under {@code project}: numbered after the highest
     * there. Returns the file. Blocks: off the FX thread.
     */
    public static Path write(Path project, Objective objective, Decision d, UnaryOperator<String> redact)
            throws IOException {
        Path dir = folder(project);
        Files.createDirectories(dir);
        if (!dir.toRealPath().startsWith(project.toRealPath())) {
            throw new IOException("The records' folder is outside the project: " + dir);
        }
        int[] last = last(dir);
        String slug = slug(redact.apply(d.question()));
        for (int n = last[0] + 1; n <= last[0] + 100; n++) {
            String number = String.format(Locale.ROOT, "%0" + last[1] + "d", n);
            Path file = dir.resolve(number + "-" + slug + ".md");
            byte[] text =
                    text(number, objective, d, redact, ZoneId.systemDefault()).getBytes(StandardCharsets.UTF_8);
            try {
                AtomicFileWrite.createNew(file, text, () -> true);
                return file;
            } catch (java.nio.file.FileAlreadyExistsException taken) {
                // the next number
            }
        }
        throw new IOException("No free number for a decision record in " + dir);
    }

    /** The folder {@code project} keeps its records in: the first with a numbered record, else {@link #FOLDER}. */
    static Path folder(Path project) throws IOException {
        for (String name : FOLDERS) {
            Path dir = project.resolve(name);
            if (Files.isDirectory(dir) && last(dir)[0] > 0) {
                return dir;
            }
        }
        return project.resolve(FOLDER);
    }

    /** The highest number of a record in {@code dir}, 0 for none, and how many digits its numbers have (4 for none). */
    private static int[] last(Path dir) throws IOException {
        int highest = 0;
        int digits = 4;
        try (var files = Files.newDirectoryStream(dir)) {
            for (Path f : files) {
                Matcher m = NUMBERED.matcher(String.valueOf(f.getFileName()));
                if (m.matches() && Integer.parseInt(m.group(1)) > highest) {
                    highest = Integer.parseInt(m.group(1));
                    digits = m.group(1).length();
                }
            }
        } catch (java.nio.file.DirectoryIteratorException e) {
            throw e.getCause();
        }
        return new int[] {highest, digits};
    }

    /** {@code title} for a file name: its letters and digits, lower case, a hyphen for the rest, cut at a word. */
    static String slug(String title) {
        String plain = title.toLowerCase(Locale.ROOT)
                .replaceAll("[^\\p{L}\\p{M}\\p{N}]+", "-")
                .replaceAll("^-|-$", "");
        if (plain.length() > MAX_SLUG) {
            int cut = plain.lastIndexOf('-', MAX_SLUG);
            int end = cut > 0 ? cut : MAX_SLUG;
            if (Character.isHighSurrogate(plain.charAt(end - 1))) {
                end--;
            }
            plain = plain.substring(0, end);
        }
        return plain.isEmpty() ? "decision" : plain;
    }

    /** The record's text. Pure. */
    static String text(String number, Objective objective, Decision d, UnaryOperator<String> redact, ZoneId zone) {
        LocalDate date = Instant.ofEpochMilli(d.answeredAt()).atZone(zone).toLocalDate();
        StringBuilder sb = new StringBuilder("# ")
                .append(number)
                .append(" — ")
                .append(line(redact.apply(d.question())))
                .append("\n\n**Status:** ")
                .append(d.status() == Decision.Status.REJECTED ? "Rejected" : "Accepted")
                .append("\n\n**Date:** ")
                .append(date)
                .append("\n\n## Context\n\n")
                .append(
                        d.context().isEmpty()
                                ? "Asked while working toward: " + line(redact.apply(objective.outcome()))
                                : redact.apply(d.context()))
                .append("\n\n");
        if (!d.options().isEmpty()) {
            sb.append("## Options\n\n");
            for (int i = 0; i < d.options().size(); i++) {
                Decision.Option o = d.options().get(i);
                sb.append("- **").append(line(redact.apply(o.label()))).append("**");
                if (i == d.recommended()) {
                    sb.append(" (the agent’s recommendation)");
                }
                if (!o.tradeoffs().isEmpty()) {
                    sb.append(": ").append(line(redact.apply(o.tradeoffs())));
                }
                sb.append('\n');
            }
            sb.append('\n');
        }
        String answer = redact.apply(d.answer());
        sb.append("## Decision\n\n");
        if (d.status() == Decision.Status.REJECTED) {
            sb.append(answer.isEmpty() ? "None of the options." : "None of the options: " + answer);
        } else {
            sb.append(answer);
        }
        sb.append("\n\n## Consequences\n\n");
        if (d.affects().isEmpty() && d.risk().isEmpty()) {
            sb.append("None stated.\n");
        }
        if (!d.affects().isEmpty()) {
            sb.append("- Affects: ")
                    .append(line(redact.apply(String.join(", ", d.affects()))))
                    .append('\n');
        }
        if (!d.risk().isEmpty()) {
            sb.append("- Risk: ").append(line(redact.apply(d.risk()))).append('\n');
        }
        return sb.append("\nAsked by the agent and decided by the developer in Editora (decision ")
                .append(d.id())
                .append(" of the objective “")
                .append(line(redact.apply(objective.outcome())))
                .append("”).\n")
                .toString();
    }

    private static String line(String text) {
        return text.strip().replaceAll("\\s*\\R\\s*", " ");
    }
}

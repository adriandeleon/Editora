package com.editora.ui;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

import com.editora.plugin.PluginLanguages;
import com.editora.plugin.PluginManifest;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * What the consent dialog says a plugin can do, built from its manifest: the Java code it ships (main class and
 * every jar its loader reads), each external command with its title, its exact argv and where it runs, each
 * chord in the user's notation with what it replaces, each language server with its exact argv and languages, each
 * language with its extensions, file names and grammar, and the snippets and templates it adds. Pure aside from
 * {@code tr(...)}, so the wording is unit-tested.
 *
 * <p>Every manifest string is {@linkplain #clean escaped and capped} first. They used to go into the dialog
 * as they were: a name with newlines printed a fake "snippets only" disclosure at the top and pushed the real
 * one, and the OK button, a screen height down; a right-to-left override reordered an argv.
 */
final class PluginDisclosure {

    private PluginDisclosure() {}

    /** The longest a name, title or command part may be shown before it is cut. */
    static final int MAX_FIELD = 160;

    /** How the dialog names chords and commands in this window. */
    interface Keys {
        /** {@code chord} in the active keymap's notation. */
        String display(String chord);

        /** The title of the command {@code chord} runs now, or null when it is free. */
        @Nullable
        String boundTitle(String chord);

        /** The title of command {@code id} (a built-in's, a declared one's), or the id when it has none. */
        String commandTitle(String id);

        /**
         * What binding {@code chord} does to multi-key shortcuts ({@link #conflictNote}), or null when nothing.
         * An exact match is {@link #boundTitle}'s.
         */
        default @Nullable String conflictNote(String chord) {
            return null;
        }
    }

    /**
     * What binding {@code chord} does to the multi-key shortcuts in {@code bindings}, or null when nothing: it
     * hides the group of shortcuts that start with it ({@code C-c C-h} over {@code C-c C-h p}), or it is never
     * reached because a shorter chord it starts with runs a command first ({@code C-c C-e} behind {@code C-c} =
     * Copy). The dispatcher runs an exact match before it waits for more keys, so both happen without a word;
     * only an exact match used to be named.
     */
    static @Nullable String conflictNote(
            Map<String, String> bindings,
            String chord,
            Function<String, String> display,
            Function<String, String> title) {
        if (chord == null || chord.isBlank()) {
            return null;
        }
        String[] tokens = chord.strip().split("\\s+");
        StringBuilder prefix = new StringBuilder();
        for (int i = 0; i < tokens.length - 1; i++) {
            if (i > 0) {
                prefix.append(' ');
            }
            prefix.append(tokens[i]);
            String runs = bindings.get(prefix.toString());
            if (runs != null && !runs.isBlank()) {
                return tr(
                        "plugins.cap.neverReached",
                        clean(display.apply(prefix.toString()), MAX_FIELD),
                        clean(title.apply(runs), MAX_FIELD));
            }
        }
        String group = String.join(" ", tokens) + " ";
        List<String> hidden = new ArrayList<>();
        int count = 0;
        for (Map.Entry<String, String> e : bindings.entrySet()) {
            if (e.getKey().startsWith(group)
                    && e.getValue() != null
                    && !e.getValue().isBlank()) {
                if (count++ < 3) {
                    hidden.add(clean(title.apply(e.getValue()), MAX_FIELD));
                }
            }
        }
        if (count == 0) {
            return null;
        }
        String names = String.join(", ", hidden) + (count > hidden.size() ? ", …" : "");
        return tr("plugins.cap.hidesGroup", clean(display.apply(String.join(" ", tokens)), MAX_FIELD), names);
    }

    /** Raw notation and ids: for tests and for callers without a window. */
    static final Keys RAW = new Keys() {
        @Override
        public String display(String chord) {
            return chord;
        }

        @Override
        public @Nullable String boundTitle(String chord) {
            return null;
        }

        @Override
        public String commandTitle(String id) {
            return id;
        }
    };

    /**
     * {@code s} safe to show on one line: line breaks, tabs and other control characters become visible escapes
     * ({@code \n}, {@code \t}, {@code <U+0007>}), and so do invisible format characters — bidi overrides and
     * isolates, zero-width joiners — which can reorder or hide text. Longer than {@code max}: cut with "…".
     */
    static String clean(String s, int max) {
        if (s == null) {
            return "";
        }
        StringBuilder out = new StringBuilder();
        int count = 0;
        for (int i = 0; i < s.length(); ) {
            int cp = s.codePointAt(i);
            i += Character.charCount(cp);
            if (count >= max) {
                out.append('…');
                break;
            }
            String piece;
            if (cp == '\n') {
                piece = "\\n";
            } else if (cp == '\r') {
                piece = "\\r";
            } else if (cp == '\t') {
                piece = "\\t";
            } else if (Character.isISOControl(cp)
                    || Character.getType(cp) == Character.FORMAT
                    || Character.getType(cp) == Character.LINE_SEPARATOR
                    || Character.getType(cp) == Character.PARAGRAPH_SEPARATOR) {
                piece = String.format("<U+%04X>", cp);
            } else {
                piece = new String(Character.toChars(cp));
            }
            out.append(piece);
            count++;
        }
        return out.toString();
    }

    /**
     * {@code argv} as a JSON-style list, each part quoted, so {@code ["a b"]} and {@code ["a", "b"]} differ.
     * Escaped but never cut: a part cut at {@link #MAX_FIELD} hid what a long {@code bash -c} line ran after its
     * first 160 characters, and the dialog's text area scrolls.
     */
    static String quoted(List<String> argv) {
        StringBuilder sb = new StringBuilder("[");
        for (int i = 0; argv != null && i < argv.size(); i++) {
            if (i > 0) {
                sb.append(", ");
            }
            String part = argv.get(i) == null ? "" : argv.get(i);
            sb.append('"')
                    .append(clean(part.replace("\\", "\\\\").replace("\"", "\\\""), Integer.MAX_VALUE))
                    .append('"');
        }
        return sb.append(']').toString();
    }

    /**
     * The capability list: one bullet per kind, details indented below it.
     *
     * @param m            the manifest
     * @param jars         the jars its loader would read ({@code x.jar}, {@code lib/y.jar})
     * @param hasSnippets  whether it ships a {@code snippets/} folder
     * @param hasTemplates whether it ships a {@code templates/} folder
     * @param keymapId     the active keymap, whose chords are listed first
     * @param keys         names chords and commands in this window
     */
    static String capabilities(
            PluginManifest m,
            List<String> jars,
            boolean hasSnippets,
            boolean hasTemplates,
            String keymapId,
            Keys keys) {
        List<String> lines = new ArrayList<>();
        if (m.main != null && !m.main.isBlank()) {
            lines.add(tr("plugins.cap.code"));
            lines.add("    " + tr("plugins.cap.mainClass", clean(m.main.strip(), MAX_FIELD)));
            lines.add("    "
                    + tr(
                            "plugins.cap.jars",
                            jars == null || jars.isEmpty()
                                    ? tr("plugins.cap.noJars")
                                    : clean(String.join(", ", jars), MAX_FIELD * 2)));
            lines.add("    " + tr("plugins.cap.codeAlso"));
        }
        List<PluginManifest.DeclaredCommand> commands = new ArrayList<>();
        for (PluginManifest.DeclaredCommand c :
                m.commands == null ? List.<PluginManifest.DeclaredCommand>of() : m.commands) {
            if (c != null && c.id != null && !c.id.isBlank() && c.run != null && !c.run.isEmpty()) {
                commands.add(c); // a blank id is never registered, an empty argv never runs: nothing to disclose
            }
        }
        if (!commands.isEmpty()) {
            lines.add(tr("plugins.cap.commands"));
            for (PluginManifest.DeclaredCommand c : commands) {
                String title = c.title == null || c.title.isBlank() ? c.id : c.title;
                lines.add("    " + clean(title, MAX_FIELD) + ": " + quoted(c.run));
                if (c.dir != null && !c.dir.isBlank()) {
                    lines.add("        " + tr("plugins.cap.inDir", clean(c.dir, Integer.MAX_VALUE)));
                }
            }
        }
        Map<String, String> active = m.keymapFor(keymapId);
        if (!active.isEmpty()) {
            lines.add(tr("plugins.cap.keymap"));
            active.forEach((chord, command) -> lines.add("    " + chordLine(m.id, chord, command, keys)));
        }
        if (m.keymaps != null && m.keymaps.containsKey(keymapId) && m.keymap != null && !m.keymap.isEmpty()) {
            // The flat keymap applies in every keymap without an entry of its own: listed, since switching to one
            // of those binds it. It used to be left out whenever the active keymap had its own entry.
            lines.add(tr("plugins.cap.keymapFallback"));
            m.keymap.forEach((chord, command) -> lines.add("    " + otherLine(chord, command)));
        }
        if (m.keymaps != null) {
            m.keymaps.forEach((name, chords) -> {
                if (!name.equals(keymapId) && chords != null && !chords.isEmpty()) {
                    lines.add(tr("plugins.cap.keymapOther", clean(name, 40)));
                    chords.forEach((chord, command) -> lines.add("    " + otherLine(chord, command)));
                }
            });
        }
        List<PluginLanguages.DeclaredServer> servers = PluginLanguages.declaredServers(m);
        if (!servers.isEmpty()) {
            // A language server is a program: its exact command line, as a declared command's is shown.
            lines.add(tr("plugins.cap.servers"));
            for (PluginLanguages.DeclaredServer server : servers) {
                lines.add("    " + clean(server.name(), MAX_FIELD) + ": " + quoted(server.command()));
                lines.add("        "
                        + tr("plugins.cap.serverFor", clean(String.join(", ", server.languages()), MAX_FIELD)));
            }
        }
        List<PluginLanguages.DeclaredLanguage> languages = PluginLanguages.declaredLanguages(m);
        if (!languages.isEmpty()) {
            lines.add(tr("plugins.cap.languages"));
            for (PluginLanguages.DeclaredLanguage language : languages) {
                List<String> names = new ArrayList<>();
                language.extensions().forEach(e -> names.add(e.startsWith(".") ? e : "." + e));
                names.addAll(language.fileNames());
                String line = "    " + clean(language.name(), MAX_FIELD) + " (" + clean(language.id(), 40) + ")";
                if (!names.isEmpty()) {
                    line += ": " + clean(String.join(", ", names), MAX_FIELD * 2);
                }
                lines.add(line);
                if (!language.grammar().isBlank()) {
                    lines.add("        " + tr("plugins.cap.grammar", clean(language.grammar(), MAX_FIELD)));
                }
            }
        }
        if (hasSnippets) {
            lines.add(tr("plugins.cap.snippets"));
        }
        if (hasTemplates) {
            lines.add(tr("plugins.cap.templates"));
        }
        if (lines.isEmpty()) {
            lines.add(tr("plugins.cap.nothing"));
        }
        return String.join("\n", lines);
    }

    /** A chord of a keymap that is not active, in raw notation: "C-c x → plugin.fmt.run". */
    private static String otherLine(String chord, @Nullable String command) {
        return clean(chord, MAX_FIELD) + " → "
                + (command == null || command.isBlank() ? tr("plugins.cap.unbindsRaw") : clean(command, MAX_FIELD));
    }

    /** "C-x C-s → Format: Pretty (replaces Save)", "unbinds C-x C-s (Save)". */
    private static String chordLine(String pluginId, String chord, String command, Keys keys) {
        String shown = clean(keys.display(chord), MAX_FIELD);
        String current = keys.boundTitle(chord);
        if (command == null || command.isBlank()) {
            return current == null
                    ? tr("plugins.cap.unbinds", shown)
                    : tr("plugins.cap.unbindsNamed", shown, clean(current, MAX_FIELD));
        }
        String target = PluginManifest.qualify(pluginId, command);
        String own = "plugin." + pluginId + ".";
        String named = keys.commandTitle(target);
        // A command the plugin's code registers once it runs has no title yet: say so rather than show its id.
        String title = named.equals(target) && target.startsWith(own)
                ? tr("plugins.cap.ownCommand", clean(target.substring(own.length()), MAX_FIELD))
                : clean(named, MAX_FIELD);
        if (current == null || current.equals(named)) {
            String note = keys.conflictNote(chord);
            return note == null ? shown + " → " + title : shown + " → " + title + " (" + note + ")";
        }
        return tr("plugins.cap.replaces", shown, title, clean(current, MAX_FIELD));
    }
}

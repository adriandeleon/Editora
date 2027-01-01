package com.editora.ui;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Function;

import com.editora.command.KeyRules;
import com.editora.editor.EditorBuffer;
import com.editora.perf.OffFx;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * The user's key rules file ({@code key-rules.json} in the config folder): read off the FX thread (PERF-01, Pauta
 * 6.2.0) as a window opens and again when it is saved in the editor, and shared by every window.
 */
final class KeyRulesFile {

    static final String NAME = "key-rules.json";

    /** {@link com.editora.perf.BlockingSites} name of the file's reads and its first write. */
    static final String SITE = "KeyRulesFile.io";

    private static final String TEMPLATE = """
            // Keys that do something only where a condition holds, over your keymap. Saving this file applies it.
            //
            //   key      as the Emacs keymap writes keys: C- is Ctrl, M- is Alt or Option, S- is Shift, Cmd- is Command
            //   when     language, file, selection, multipleCursors, readOnly, debugging
            //            with == != && || ! ( ), and * in a value for any text
            //   command  a command's id; "" makes the key do nothing there
            //
            // The last rule that fits wins. Example:
            //   { "key": "C-c C-c", "when": "language == python && !debugging", "command": "run.context" },
            [
            ]
            """;

    private static volatile KeyRules active = KeyRules.NONE;

    private final Path file;
    private final Consumer<String> status;
    private final Consumer<String> error;

    KeyRulesFile(Path configDir, Consumer<String> status, Consumer<String> error) {
        this.file = configDir.resolve(NAME);
        this.status = status;
        this.error = error;
    }

    /** The rules in force, in every window. */
    static KeyRules active() {
        return active;
    }

    /** What a condition can ask about {@code buffer} (null: no file in front). */
    static Function<String, String> facts(@Nullable EditorBuffer buffer, BooleanSupplier debugging) {
        return name -> switch (name) {
            case "debugging" -> String.valueOf(debugging.getAsBoolean());
            case "language" -> buffer == null ? "" : String.valueOf(buffer.getLanguage());
            case "file" -> buffer == null ? "" : buffer.getTitle();
            case "selection" -> String.valueOf(buffer != null && buffer.anyCaretSelection());
            case "multipleCursors" -> String.valueOf(buffer != null && buffer.hasMultipleCarets());
            case "readOnly" -> String.valueOf(buffer != null && !buffer.isEditable());
            default -> "";
        };
    }

    /** Reads the file and puts its rules in force; {@code announce}: says so when all is well. */
    void load(boolean announce) {
        OffFx.then(
                SITE,
                () -> Files.exists(file)
                        ? KeyRules.parse(Files.readString(file))
                        : new KeyRules.Parsed(KeyRules.NONE, List.of()),
                answer -> {
                    KeyRules.Parsed parsed = answer.value();
                    if (parsed == null) {
                        error.accept(tr("status.keyRules.unreadable", NAME, answer.why()));
                        return;
                    }
                    active = parsed.rules();
                    if (!parsed.problems().isEmpty()) {
                        error.accept(tr("status.keyRules.problems", NAME, String.join("; ", parsed.problems())));
                    } else if (announce) {
                        status.accept(tr("status.keyRules.loaded", NAME));
                    }
                });
    }

    /** A file was saved in the editor: when it is this one, its rules are in force at once. */
    void fileSaved(Path saved) {
        if (file.toAbsolutePath().normalize().equals(saved.toAbsolutePath().normalize())) {
            load(true);
        }
    }

    /** Opens the file, written with an explanation first when there is none. */
    void edit(Consumer<Path> open) {
        OffFx.then(
                SITE,
                () -> {
                    if (!Files.exists(file)) {
                        Files.createDirectories(file.getParent());
                        Files.writeString(file, TEMPLATE);
                    }
                    return file;
                },
                answer -> {
                    if (answer.ok()) {
                        open.accept(file);
                    } else {
                        error.accept(tr("status.keyRules.unreadable", NAME, answer.why()));
                    }
                });
    }
}

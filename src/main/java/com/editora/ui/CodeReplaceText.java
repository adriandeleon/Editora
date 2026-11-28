package com.editora.ui;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;

import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/** Pure: the words Editora uses for a hot code replace (see {@code JavaCodeChanges.applyCodeChanges}). */
final class CodeReplaceText {

    /** At most this many class names are listed; the rest are counted. */
    static final int MAX_NAMED = 4;

    private CodeReplaceText() {}

    /**
     * What a replace that worked names: its classes, or — java-debug sends none with its "obsolete methods" warning
     * — the saved files, so the message never reads "Code changes applied: ".
     */
    static String appliedNames(List<String> classes, Collection<Path> files) {
        String names = classList(classes);
        if (!names.isEmpty() || files == null || files.isEmpty()) {
            return names;
        }
        List<String> fileNames = new ArrayList<>();
        for (Path f : files) {
            if (f != null && f.getFileName() != null) {
                String name = f.getFileName().toString();
                fileNames.add(name.endsWith(".java") ? name.substring(0, name.length() - 5) : name);
            }
        }
        return classList(fileNames);
    }

    /**
     * The replaced classes by simple name ({@code com.acme.Main$Inner} → {@code Main$Inner}), in their order,
     * the first {@link #MAX_NAMED} named and the rest counted.
     */
    static String classList(List<String> classes) {
        if (classes == null || classes.isEmpty()) {
            return "";
        }
        StringBuilder out = new StringBuilder();
        int shown = Math.min(MAX_NAMED, classes.size());
        for (int i = 0; i < shown; i++) {
            String name = classes.get(i) == null ? "" : classes.get(i).strip();
            int dot = name.lastIndexOf('.');
            if (i > 0) {
                out.append(", ");
            }
            out.append(dot >= 0 ? name.substring(dot + 1) : name);
        }
        if (classes.size() > shown) {
            out.append(' ').append(tr("debug.hcr.andMore", classes.size() - shown));
        }
        return out.toString();
    }

    /**
     * What to print in the Debug console for one of java-debug's {@code hotcodereplace} events, or {@code null}
     * for one that needs no words. Progress ({@code STARTING}, {@code END}, {@code BUILD_COMPLETE}) is not
     * printed: Editora reports the outcome itself. The one warning java-debug words for its own developers —
     * frames it could not drop still run the replaced methods — is said plainly.
     */
    static @Nullable String notice(String changeType, String message) {
        String text = message == null ? "" : message.strip();
        if (!"ERROR".equals(changeType) && !"WARNING".equals(changeType)) {
            return null;
        }
        if (text.toLowerCase(Locale.ROOT).contains("obsolete methods")) {
            return tr("debug.hcr.obsoleteMethods");
        }
        return text.isEmpty() ? null : text;
    }

    /**
     * Whether a failed replace's {@code reason} adds nothing to the {@code ERROR} event java-debug already sent
     * ({@code noticed}, printed when it arrived): java-debug words both from the same failure, the answer often
     * as "Failed to redefine classes: " plus the event's text. Also true when the answer gives no reason at all.
     */
    static boolean saidAlready(@Nullable String reason, String noticed) {
        String r = reason == null ? "" : reason.strip();
        String n = noticed == null ? "" : noticed.strip();
        return r.isEmpty() || (!n.isEmpty() && r.contains(n));
    }

    /**
     * What to say after a replace left running methods on their old code, given the stopped
     * thread's frame names as java-debug gives them after the replace (top first; a method left on its old code
     * reads {@code Main.Obsolete method()[native method]}). Restart Frame runs a method again only when something
     * called it: when the one old-code frame is the bottom one ({@code main}), the hint says it keeps the old code
     * until the program restarts. With no such frame known, the Restart Frame hint.
     */
    static String oldCodeHint(List<String> frames) {
        if (frames == null || frames.isEmpty()) {
            return tr("debug.hcr.restartFrameHint");
        }
        for (int i = 0; i < frames.size() - 1; i++) {
            if (DebugPanelText.isObsoleteFrame(frames.get(i))) {
                return tr("debug.hcr.restartFrameHint");
            }
        }
        String bottom = frames.get(frames.size() - 1);
        if (DebugPanelText.isObsoleteFrame(bottom)) {
            String cls = frameClass(bottom);
            return tr("debug.hcr.restartProgramHint", cls == null ? "" : cls);
        }
        return tr("debug.hcr.restartFrameHint");
    }

    /** The simple class of a frame named {@code a.b.Main.work(int)} or {@code Main.Obsolete method()} — {@code Main}. */
    static @Nullable String frameClass(String frame) {
        if (frame == null) {
            return null;
        }
        int paren = frame.indexOf('(');
        String head = paren < 0 ? frame : frame.substring(0, paren);
        int dot = head.lastIndexOf('.');
        if (dot <= 0) {
            return null;
        }
        String cls = head.substring(0, dot);
        return cls.substring(cls.lastIndexOf('.') + 1);
    }
}

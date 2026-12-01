package com.editora.text;

import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

import org.jspecify.annotations.Nullable;

/**
 * One way to write a picked colour in place of a colour literal: what the picker lists ({@code label}, such as
 * {@code rgb(255, 0, 0)} or {@code #ff0000}) and the edits that write it, the literal's own first, applied together as
 * one undo step. Kept free of lsp4j; built from a server's {@code textDocument/colorPresentation} answer or, when the
 * server offers none, from the literal's own hex form ({@link #sameHexForm}).
 */
public record ColorChoice(String label, List<LspTextEdit> edits) {

    private static final Pattern HEX = Pattern.compile("#(?:[0-9a-fA-F]{3,4}|[0-9a-fA-F]{6}|[0-9a-fA-F]{8})");

    public ColorChoice {
        edits = List.copyOf(edits);
    }

    /**
     * {@code picked} written over {@code literal} (the literal's text) in the literal's own hex form, or null when the
     * literal is not a hex colour ({@code #rgb}, {@code #rgba}, {@code #rrggbb}, {@code #rrggbbaa}). The short forms
     * stay short when the colour fits them; an alpha is added only when the colour is not opaque or the literal had
     * one; upper-case digits stay upper-case. Pure.
     */
    public static @Nullable ColorChoice sameHexForm(String literal, ColorSwatch picked) {
        if (!HEX.matcher(literal).matches()) {
            return null;
        }
        int digits = literal.length() - 1;
        int[] channels = {
            channel(picked.red()), channel(picked.green()), channel(picked.blue()), channel(picked.alpha())
        };
        boolean alpha = digits == 4 || digits == 8 || channels[3] != 255;
        int count = alpha ? 4 : 3;
        boolean shortForm = digits <= 4;
        for (int i = 0; i < count && shortForm; i++) {
            shortForm = channels[i] / 16 == channels[i] % 16;
        }
        StringBuilder out = new StringBuilder("#");
        for (int i = 0; i < count; i++) {
            out.append(
                    shortForm
                            ? Integer.toHexString(channels[i] % 16)
                            : String.format(Locale.ROOT, "%02x", channels[i]));
        }
        boolean upper = !literal.equals(literal.toLowerCase(Locale.ROOT));
        String text = upper ? out.toString().toUpperCase(Locale.ROOT) : out.toString();
        return new ColorChoice(
                text,
                List.of(new LspTextEdit(picked.line(), picked.column(), picked.endLine(), picked.endColumn(), text)));
    }

    private static int channel(double v) {
        return (int) Math.round(Math.max(0, Math.min(1, Double.isNaN(v) ? 0 : v)) * 255);
    }
}

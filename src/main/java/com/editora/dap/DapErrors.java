package com.editora.dap;

import java.net.URI;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ExecutionException;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.editora.i18n.Messages;
import com.google.gson.JsonNull;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import org.eclipse.lsp4j.jsonrpc.ResponseErrorException;
import org.jspecify.annotations.Nullable;

/**
 * How an error an adapter or jdtls reports is said to the user. java-debug answers a refused request with
 * the text of the Java exception behind it, class names and all — {@code
 * org.eclipse.debug.core.DebugException: com.sun.jdi.InvalidTypeException: generated value is not a
 * String} — and those names say nothing to the user. Pure (unit-tested).
 */
public final class DapErrors {

    private DapErrors() {}

    /**
     * One leading {@code a.b.SomeException: } (or {@code …Error: }) — a fully qualified Java class name that
     * names a throwable, then a colon. A bare word ("Error: …") or a path with a colon is left alone.
     */
    private static final Pattern CLASS_PREFIX =
            Pattern.compile("^\\s*(?:[a-zA-Z_$][\\w$]*\\.)+[A-Z][\\w$]*(?:Exception|Error|Throwable)\\s*:\\s*");

    /** java-debug's failed evaluation: {@code Cannot evaluate because of <what>}. */
    private static final String CANNOT_EVALUATE = "Cannot evaluate because of ";

    /** What an evaluation threw, after the class names: {@code java.lang.NullPointerException at length().} */
    private static final Pattern THREW =
            Pattern.compile("^(?:[a-zA-Z_$][\\w$]*\\.)*([A-Z][\\w$]*(?:Exception|Error|Throwable))(?: at (.+?))?\\.?$");

    /** {@code text} without the Java exception class names it starts with; {@code text} itself when it is only that. */
    public static String userText(@Nullable String text) {
        if (text == null) {
            return "";
        }
        String evaluation = evaluationText(text.strip());
        if (evaluation != null) {
            return evaluation;
        }
        String out = text;
        for (int i = 0; i < 8; i++) { // nested causes repeat the prefix; a few is all any adapter sends
            String next = CLASS_PREFIX.matcher(out).replaceFirst("");
            if (next.equals(out)) {
                break;
            }
            if (next.isBlank()) {
                return out.strip(); // nothing after the class name: it is the only thing there is to say
            }
            out = next;
        }
        return out;
    }

    /**
     * java-debug's failed evaluation said plainly: {@code Cannot evaluate because of
     * org.eclipse.debug.core.DebugException: java.lang.NullPointerException at length().} becomes "The expression
     * threw NullPointerException in length()"; other Eclipse wrappers lose their class names ("Cannot evaluate:
     * …"). A compile error ("Cannot evaluate because of compilation error(s): …") reads well and is kept. Null
     * when {@code text} is not such a message.
     */
    static @Nullable String evaluationText(String text) {
        if (!text.startsWith(CANNOT_EVALUATE)) {
            return null;
        }
        String reason = text.substring(CANNOT_EVALUATE.length());
        if (!CLASS_PREFIX.matcher(reason).lookingAt()) {
            return null; // "compilation error(s): x cannot be resolved" — already plain
        }
        String inner = userText(reason);
        Matcher threw = THREW.matcher(inner.strip());
        if (threw.matches()) {
            return threw.group(2) == null
                    ? Messages.tr("debug.eval.threw", threw.group(1))
                    : Messages.tr("debug.eval.threwIn", threw.group(1), threw.group(2));
        }
        return Messages.tr("debug.eval.cannot", inner.strip());
    }

    /** What lsp4j puts in a refused request's message when the adapter's answer has none. */
    static final String LSP4J_UNSET = "Unset error message.";

    private static final Pattern REPEATED_ERROR_NAME = Pattern.compile("^(?:Uncaught )?([A-Z]\\w*) \\1: ");

    private static final Pattern PLACEHOLDER = Pattern.compile("\\{(\\w+)}");

    /**
     * The text of an adapter's refusal: its {@code message}, or — when it sent none, as vscode-js-debug does for a
     * failed evaluation (lsp4j then says "Unset error message.") — the protocol's {@code body.error.format} with
     * its {@code {name}} variables filled in, first line only, and js-debug's
     * {@code Uncaught ReferenceError ReferenceError: x} said once ({@code ReferenceError: x}). {@code body} is the
     * response body as lsp4j hands it over (a gson {@code JsonObject} or a {@code Map}). Null when neither says
     * anything.
     */
    public static @Nullable String responseText(String message, Object body) {
        if (message != null && !message.isBlank() && !LSP4J_UNSET.equals(message.strip())) {
            return message;
        }
        Object error = member(body, "error");
        Object format = member(error, "format");
        String text = format == null ? null : string(format);
        if (text == null || text.isBlank()) {
            return null;
        }
        Object variables = member(error, "variables");
        Matcher m = PLACEHOLDER.matcher(text);
        StringBuilder filled = new StringBuilder();
        while (m.find()) {
            Object v = member(variables, m.group(1));
            m.appendReplacement(filled, Matcher.quoteReplacement(v == null ? m.group() : string(v)));
        }
        m.appendTail(filled);
        String first = firstLine(filled.toString());
        return REPEATED_ERROR_NAME.matcher(first).replaceFirst("$1: ");
    }

    private static @Nullable Object member(@Nullable Object container, String name) {
        if (container instanceof JsonObject o) {
            return o.has(name) ? o.get(name) : null;
        }
        if (container instanceof Map<?, ?> map) {
            return map.get(name);
        }
        return null;
    }

    private static String string(Object value) {
        if (value instanceof JsonPrimitive p) {
            return p.getAsString();
        }
        if (value instanceof JsonNull) {
            return "";
        }
        return String.valueOf(value);
    }

    /**
     * What an adapter's refusal asks of the window beyond its text — the protocol's {@code body.error} {@code
     * showUser}, {@code url} and {@code urlLabel}: {@code showUser} false keeps the error out of the user's way (it
     * goes to the Debug console), and {@code url} — an http or https address only, null otherwise — is offered as a
     * link labelled {@code urlLabel}. They were ignored (LSP/DAP review 2026-12-06, U19).
     */
    public record Detail(
            boolean showUser,
            @Nullable String url,
            @Nullable String urlLabel) {

        /** An error that says nothing beyond its text: shown, no link. */
        public static final Detail PLAIN = new Detail(true, null, null);

        /** The link's text: {@code urlLabel}, or the address itself when the adapter gave no label. */
        public String linkLabel() {
            return urlLabel != null && !urlLabel.isBlank() ? urlLabel.strip() : url == null ? "" : url;
        }
    }

    /**
     * The {@link Detail} of the adapter refusal behind {@code error} (unwrapped from the futures' wrappers); {@link
     * Detail#PLAIN} when {@code error} is not a refusal or its body says nothing more.
     */
    public static Detail detail(@Nullable Throwable error) {
        for (Throwable t = error; t != null; t = t.getCause()) {
            if (t instanceof ResponseErrorException refused) {
                return refused.getResponseError() == null
                        ? Detail.PLAIN
                        : detailOf(refused.getResponseError().getData());
            }
            if (!(t instanceof CompletionException || t instanceof ExecutionException)) {
                break;
            }
        }
        return Detail.PLAIN;
    }

    /** {@link #detail} read from a response body (a gson {@code JsonObject} or a {@code Map}). */
    static Detail detailOf(@Nullable Object body) {
        Object error = member(body, "error");
        if (error == null) {
            return Detail.PLAIN;
        }
        Object show = member(error, "showUser");
        boolean showUser =
                show == null || !"false".equalsIgnoreCase(string(show).strip());
        Object url = member(error, "url");
        Object label = member(error, "urlLabel");
        String web = url == null ? null : webUrl(string(url));
        String text = label == null ? null : firstLine(string(label));
        return new Detail(showUser, web, web == null || text == null || text.isEmpty() ? null : text);
    }

    /** {@code url} when it is an absolute http or https address with a host; null for anything else. */
    static @Nullable String webUrl(@Nullable String url) {
        if (url == null || url.isBlank()) {
            return null;
        }
        try {
            URI uri = new URI(url.strip());
            String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(Locale.ROOT);
            if ((scheme.equals("http") || scheme.equals("https")) && uri.getHost() != null) {
                return uri.toString();
            }
        } catch (java.net.URISyntaxException e) {
            return null;
        }
        return null;
    }

    /** The first non-blank line of {@code text}, stripped ("" for none). */
    public static String firstLine(String text) {
        if (text == null) {
            return "";
        }
        for (String line : text.split("\\R")) {
            if (!line.isBlank()) {
                return line.strip();
            }
        }
        return "";
    }

    /** Whether {@code text} has more than one non-blank line — too much for the one-line status bar. */
    public static boolean multiLine(String text) {
        if (text == null) {
            return false;
        }
        int lines = 0;
        for (String line : text.split("\\R")) {
            if (!line.isBlank() && ++lines > 1) {
                return true;
            }
        }
        return false;
    }

    /** java-debug's text for an attach nothing answered: {@code Failed to attach to localhost:5005 (attach timeout …}. */
    private static final Pattern ATTACH_REFUSED = Pattern.compile("Failed to attach to (\\S+?:\\d{1,5})\\b");

    /**
     * The {@code host:port} of an attach that failed because nothing answered there, read from java-debug's
     * error text; null for any other error. Its text — "Failed to attach to remote debuggee VM. Reason:
     * java.io.IOException: Failed to attach to localhost:38147 (attach timeout 30000, handshake timeout 0)" — was
     * the whole message.
     */
    public static @Nullable String refusedAttach(@Nullable String text) {
        if (text == null) {
            return null;
        }
        Matcher m = ATTACH_REFUSED.matcher(text);
        return m.find() ? m.group(1) : null;
    }
}

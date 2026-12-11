package com.editora.browser;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

import com.fasterxml.jackson.databind.JsonNode;
import org.jspecify.annotations.Nullable;

/**
 * Chrome's console and network events, as a tab's {@link PageLog} keeps them (B4): {@code Runtime.consoleAPICalled},
 * {@code Runtime.exceptionThrown}, {@code Log.entryAdded} and {@code Network.requestWillBeSent}, {@code
 * responseReceived}, {@code loadingFinished} and {@code loadingFailed}. Everything else is ignored at once. Pure: tested
 * with recorded Chrome traffic.
 */
final class CdpLogEvents {

    private CdpLogEvents() {}

    /** Whether {@code method} is one {@link #apply} keeps: the tab listens for nothing else. */
    static boolean wanted(String method) {
        return switch (method) {
            case "Runtime.consoleAPICalled",
                    "Runtime.exceptionThrown",
                    "Log.entryAdded",
                    "Network.requestWillBeSent",
                    "Network.responseReceived",
                    "Network.loadingFinished",
                    "Network.loadingFailed" -> true;
            default -> false;
        };
    }

    /** Keeps event {@code method} with {@code p} in {@code log}; {@code targetId} is the tab's (its main frame's id). */
    static void apply(PageLog log, String targetId, String method, JsonNode p) {
        switch (method) {
            case "Runtime.consoleAPICalled" -> console(log, p);
            case "Runtime.exceptionThrown" -> exception(log, p);
            case "Log.entryAdded" -> {
                JsonNode e = p.path("entry");
                log.message(
                        (long) e.path("timestamp").asDouble(),
                        PageLog.level(e.path("level").asText("")),
                        e.path("text").asText(""),
                        where(e.path("url").asText(""), e.path("lineNumber"), null),
                        stack(e.path("stackTrace")),
                        "network".equals(e.path("source").asText("")));
            }
            case "Network.requestWillBeSent" -> {
                String id = p.path("requestId").asText("");
                double at = p.path("timestamp").asDouble();
                JsonNode redirect = p.path("redirectResponse");
                if (redirect.isObject()) {
                    log.redirected(
                            id,
                            redirect.path("status").asInt(),
                            redirect.path("statusText").asText(""),
                            headers(redirect.path("headers")),
                            at);
                }
                JsonNode r = p.path("request");
                String type = p.path("type").asText("Other");
                boolean newPage = "Document".equals(type)
                        && id.equals(p.path("loaderId").asText(""))
                        && targetId.equals(p.path("frameId").asText(""));
                log.sent(
                        id,
                        (long) (p.path("wallTime").asDouble() * 1000),
                        at,
                        r.path("method").asText("GET"),
                        r.path("url").asText("") + r.path("urlFragment").asText(""),
                        type,
                        headers(r.path("headers")),
                        newPage);
            }
            case "Network.responseReceived" -> {
                JsonNode r = p.path("response");
                log.responded(
                        p.path("requestId").asText(""),
                        r.path("status").asInt(),
                        r.path("statusText").asText(""),
                        headers(r.path("headers")));
            }
            case "Network.loadingFinished" ->
                log.finished(p.path("requestId").asText(""), p.path("timestamp").asDouble());
            case "Network.loadingFailed" -> {
                String blocked = p.path("blockedReason").asText("");
                String error = p.path("errorText").asText("");
                log.failed(
                        p.path("requestId").asText(""),
                        blocked.isEmpty() ? error : error + " (blocked: " + blocked + ")",
                        p.path("canceled").asBoolean(false),
                        p.path("timestamp").asDouble());
            }
            default -> {
                // not the log's
            }
        }
    }

    /** {@code console.log} and its kin: the arguments as text, a format string's {@code %s}, {@code %d}, … filled. */
    private static void console(PageLog log, JsonNode p) {
        String type = p.path("type").asText("log");
        List<String> args = new ArrayList<>();
        for (JsonNode a : p.path("args")) {
            args.add(remote(a));
        }
        String text = format(args);
        if (type.equals("assert")) {
            text = text.isEmpty() ? "Assertion failed" : "Assertion failed: " + text;
        }
        List<String> stack = stack(p.path("stackTrace"));
        log.message(
                (long) p.path("timestamp").asDouble(),
                PageLog.level(type),
                text,
                stack.isEmpty()
                        ? ""
                        : frameWhere(p.path("stackTrace").path("callFrames").path(0)),
                type.equals("trace") || type.equals("assert") ? stack : List.of());
    }

    /** An exception the page did not catch: "Uncaught TypeError: …", where it was thrown and its stack. */
    private static void exception(PageLog log, JsonNode p) {
        JsonNode d = p.path("exceptionDetails");
        String text = d.path("text").asText("Uncaught");
        JsonNode ex = d.path("exception");
        String thrown = ex.isObject() ? firstLine(remote(ex)) : "";
        if (!thrown.isEmpty() && !text.contains(thrown)) {
            text = text + " " + thrown;
        }
        List<String> stack = stack(d.path("stackTrace"));
        String url = d.path("url").asText("");
        String where = !url.isEmpty()
                ? where(url, d.path("lineNumber"), d.path("columnNumber"))
                : stack.isEmpty()
                        ? ""
                        : frameWhere(d.path("stackTrace").path("callFrames").path(0));
        log.message((long) p.path("timestamp").asDouble(), PageLog.Level.ERROR, text, where, stack);
    }

    /** A {@code Runtime.RemoteObject} as text: a primitive's value, else the browser's description of it. */
    static String remote(JsonNode o) {
        JsonNode v = o.get("value");
        if (v != null) {
            return v.isTextual() ? v.asText() : v.toString();
        }
        JsonNode unserializable = o.get("unserializableValue");
        if (unserializable != null) {
            return unserializable.asText();
        }
        JsonNode description = o.get("description");
        if (description != null) {
            return description.asText();
        }
        return o.path("type").asText("undefined");
    }

    /** {@code console.log}'s arguments as one text: {@code %s %d %i %f %o %O} take the next, {@code %c} drops one. */
    static String format(List<String> args) {
        if (args.isEmpty()) {
            return "";
        }
        Iterator<String> rest = args.subList(1, args.size()).iterator();
        String first = args.getFirst();
        StringBuilder out = new StringBuilder();
        if (first.indexOf('%') < 0) {
            out.append(first);
        } else {
            for (int i = 0; i < first.length(); i++) {
                char c = first.charAt(i);
                if (c == '%' && i + 1 < first.length()) {
                    char f = first.charAt(i + 1);
                    if ("sdifoOc".indexOf(f) >= 0 && rest.hasNext()) {
                        String arg = rest.next();
                        if (f != 'c') {
                            out.append(arg);
                        }
                        i++;
                        continue;
                    }
                    if (f == '%') {
                        out.append('%');
                        i++;
                        continue;
                    }
                }
                out.append(c);
            }
        }
        while (rest.hasNext()) {
            out.append(' ').append(rest.next());
        }
        return out.toString();
    }

    /** A stack trace's frames as {@code function (url:line:column)}, the top first, at most {@link PageLog#STACK_MAX}. */
    private static List<String> stack(JsonNode trace) {
        JsonNode frames = trace.path("callFrames");
        List<String> out = new ArrayList<>();
        for (int i = 0; i < frames.size() && i < PageLog.STACK_MAX; i++) {
            JsonNode f = frames.get(i);
            String function = f.path("functionName").asText("");
            String at = frameWhere(f);
            out.add(function.isEmpty() ? at : function + " (" + at + ")");
        }
        return out;
    }

    private static String frameWhere(JsonNode f) {
        return where(f.path("url").asText(""), f.path("lineNumber"), f.path("columnNumber"));
    }

    /** {@code url:line:column}, counted from 1 (the protocol counts from 0); "" with no url. */
    private static String where(String url, JsonNode line, @Nullable JsonNode column) {
        if (url.isEmpty()) {
            return "";
        }
        StringBuilder w = new StringBuilder(url);
        if (line.isNumber()) {
            w.append(':').append(line.asInt() + 1);
            if (column != null && column.isNumber()) {
                w.append(':').append(column.asInt() + 1);
            }
        }
        return w.toString();
    }

    private static String firstLine(String s) {
        int nl = s.indexOf('\n');
        return nl < 0 ? s : s.substring(0, nl);
    }

    /** A headers object ({@code {"Name": "value"}}) as the log keeps it ({@link PageLog#headers}). */
    static List<PageLog.Header> headers(JsonNode object) {
        if (!object.isObject() || object.isEmpty()) {
            return List.of();
        }
        List<Map.Entry<String, String>> raw = new ArrayList<>(object.size());
        for (Map.Entry<String, JsonNode> e : object.properties()) {
            raw.add(Map.entry(e.getKey(), e.getValue().asText("")));
        }
        return PageLog.headers(raw);
    }
}

package com.editora.editor.highlight;

import java.util.Locale;

import org.jspecify.annotations.Nullable;

/**
 * Pure: what language a piece of text with no name is, when it plainly is one: a tool's output, a code block with no
 * language tag. It looks only at the text's ends and at a closing tag, so it is cheap on the FX thread, and it answers
 * only for JSON, XML and HTML. Anything else stays plain: a wrong colour misleads more than no colour. JSON is
 * checked whole before it is coloured ({@link SnippetHighlighter.Lang#ofGuess}).
 */
public final class CodeSniff {

    private CodeSniff() {}

    /** A file name whose grammar suits {@code text} ({@code x.json}, {@code x.xml}, {@code x.html}), or null. */
    public static @Nullable String fileNameFor(@Nullable String text) {
        if (text == null) {
            return null;
        }
        int start = 0;
        int end = text.length();
        while (start < end && Character.isWhitespace(text.charAt(start))) {
            start++;
        }
        while (end > start && Character.isWhitespace(text.charAt(end - 1))) {
            end--;
        }
        if (end - start < 2) {
            return null;
        }
        char first = text.charAt(start);
        char last = text.charAt(end - 1);
        if ((first == '{' && last == '}') || (first == '[' && last == ']')) {
            return jsonStart(text, start, end) ? "x.json" : null;
        }
        if (first == '<' && last == '>') {
            String head = text.substring(start, Math.min(end, start + 64)).toLowerCase(Locale.ROOT);
            if (head.startsWith("<!doctype html") || head.startsWith("<html")) {
                return "x.html";
            }
            if (head.startsWith("<?xml")) {
                return "x.xml";
            }
            boolean tag = start + 1 < end && Character.isLetter(text.charAt(start + 1));
            boolean closes = text.indexOf("</", start) >= 0 || text.indexOf("/>", start) >= 0;
            if (tag && closes) {
                return htmlTag(head) ? "x.html" : "x.xml";
            }
        }
        return null;
    }

    /**
     * Whether what follows the opening bracket can start JSON: {@code {"} or {@code {}}, an array's first value. Rules
     * out "[INFO] Building" and "{ status }", which a log or a sentence starts with.
     */
    private static boolean jsonStart(String text, int start, int end) {
        int i = start + 1;
        while (i < end && Character.isWhitespace(text.charAt(i))) {
            i++;
        }
        if (i >= end) {
            return false;
        }
        char c = text.charAt(i);
        if (text.charAt(start) == '{') {
            return c == '"' || c == '}';
        }
        return c == '{'
                || c == '['
                || c == '"'
                || c == ']'
                || c == '-'
                || Character.isDigit(c)
                || text.startsWith("true", i)
                || text.startsWith("false", i)
                || text.startsWith("null", i);
    }

    private static boolean htmlTag(String head) {
        for (String t : new String[] {"<head", "<body", "<div", "<table", "<p>", "<p ", "<span", "<ul", "<section"}) {
            if (head.startsWith(t)) {
                return true;
            }
        }
        return false;
    }
}

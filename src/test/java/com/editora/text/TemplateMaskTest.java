package com.editora.text;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

/** Template tags blanked out where they are: values as a word of underscores, statements and comments as spaces. */
class TemplateMaskTest {

    /** A value tag as the mask leaves it: an underscore for each character. */
    private static String value(String tag) {
        return "_".repeat(tag.length());
    }

    /** A statement or comment as the mask leaves it: a space for each character but a line break. */
    private static String blank(String tag) {
        return tag.replaceAll("[^\\r\\n]", " ");
    }

    private static void masks(String template, String expected) {
        String masked = TemplateMask.mask(template);
        assertEquals(expected, masked);
        assertEquals(template.length(), masked.length(), "every character where it was");
    }

    @Test
    void jinjaTwigAndDjango() {
        masks(
                "<ul class=\"{{ cls }}\">{% for i in items %}<li>{{ i.name|e }}</li>{% endfor %}{# done #}</ul>",
                "<ul class=\"" + value("{{ cls }}") + "\">" + blank("{% for i in items %}") + "<li>"
                        + value("{{ i.name|e }}") + "</li>" + blank("{% endfor %}") + blank("{# done #}") + "</ul>");
        masks("{{- x -}}{%- if y -%}", value("{{- x -}}") + blank("{%- if y -%}"));
    }

    @Test
    void erbEjsAndEex() {
        masks(
                "<p><%= @user.name %></p><% if admin? %><b>x</b><% end %><%# note %><%- raw %><%== html %>",
                "<p>" + value("<%= @user.name %>") + "</p>" + blank("<% if admin? %>") + "<b>x</b>" + blank("<% end %>")
                        + blank("<%# note %>") + value("<%- raw %>") + value("<%== html %>"));
    }

    @Test
    void mustacheAndHandlebarsSections() {
        masks(
                "{{#each items}}{{{ html }}}{{! c }}{{^none}}{{/each}}{{~#if a}}",
                blank("{{#each items}}")
                        + value("{{{ html }}}")
                        + blank("{{! c }}")
                        + blank("{{^none}}")
                        + blank("{{/each}}")
                        + blank("{{~#if a}}"));
    }

    @Test
    void scriptAndStyleStillParse() {
        masks("<script>var n = {{ count }};</script>", "<script>var n = " + value("{{ count }}") + ";</script>");
        masks("<style>a { color: {{ c }}; }</style>", "<style>a { color: " + value("{{ c }}") + "; }</style>");
    }

    @Test
    void lineBreaksStayAndAnOpenTagIsLeftAlone() {
        masks("{% if a\n  and b %}x\n{{ y", blank("{% if a\n  and b %}") + "x\n{{ y");
        masks("a\r\n{#\r\n#}b", "a\r\n" + blank("{#\r\n#}") + "b");
    }

    @Test
    void plainHtmlIsTheSameString() {
        String html = "<p class=\"a\">plain</p>";
        assertSame(html, TemplateMask.mask(html));
        masks("<style>p { margin: 0 }</style>", "<style>p { margin: 0 }</style>");
    }
}

package com.editora.lsp;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.editora.text.LspDiagnostic;
import org.eclipse.lsp4j.Diagnostic;
import org.eclipse.lsp4j.DiagnosticSeverity;
import org.eclipse.lsp4j.DiagnosticTag;
import org.eclipse.lsp4j.DocumentDiagnosticReport;
import org.eclipse.lsp4j.MarkupContent;
import org.eclipse.lsp4j.Range;
import org.jspecify.annotations.Nullable;

/** Pure mapping from LSP {@link Diagnostic}s to the editor's flat {@link LspDiagnostic} value type. */
public final class DiagnosticMapper {

    private DiagnosticMapper() {}

    /**
     * Maps a pull-diagnostics report ({@code textDocument/diagnostic} result) to editor diagnostics, or
     * {@code null} for an <em>unchanged</em> report (the caller should keep the file's current diagnostics).
     */
    public static @Nullable List<LspDiagnostic> mapReport(DocumentDiagnosticReport report) {
        if (report == null) {
            return List.of();
        }
        var full = report.getRelatedFullDocumentDiagnosticReport();
        if (full == null) {
            return null; // "unchanged" report → nothing to apply; leave the existing diagnostics in place
        }
        return map(full.getItems());
    }

    /** Maps a server's diagnostic list (may be null) to editor diagnostics, skipping malformed entries. */
    public static List<LspDiagnostic> map(List<Diagnostic> diagnostics) {
        List<LspDiagnostic> out = new ArrayList<>();
        if (diagnostics == null) {
            return out;
        }
        for (Diagnostic d : diagnostics) {
            Range r = d.getRange();
            if (r == null || r.getStart() == null || r.getEnd() == null) {
                continue;
            }
            out.add(new LspDiagnostic(
                    r.getStart().getLine(),
                    r.getStart().getCharacter(),
                    r.getEnd().getLine(),
                    r.getEnd().getCharacter(),
                    severity(d.getSeverity()),
                    xmlMessage(d.getSource(), message(d)),
                    code(d),
                    d.getSource(),
                    href(d),
                    d.getTags() != null && d.getTags().contains(DiagnosticTag.Unnecessary),
                    d.getTags() != null && d.getTags().contains(DiagnosticTag.Deprecated)));
        }
        return out;
    }

    /** Maps LSP severity (null ⇒ ERROR per the spec's "client decides", we treat as ERROR). */
    public static LspDiagnostic.Severity severity(DiagnosticSeverity s) {
        if (s == null) {
            return LspDiagnostic.Severity.ERROR;
        }
        return switch (s) {
            case Error -> LspDiagnostic.Severity.ERROR;
            case Warning -> LspDiagnostic.Severity.WARNING;
            case Information -> LspDiagnostic.Severity.INFO;
            case Hint -> LspDiagnostic.Severity.HINT;
        };
    }

    /**
     * The diagnostic's text. LSP 3.18 widened {@code message} to an
     * {@code Either<String, MarkupContent>}; the editor renders diagnostics as plain text (tooltip,
     * Problems row, stripe), so a markup message contributes its raw {@code value} rather than being
     * dropped — losing the text entirely would leave a squiggle with nothing to explain it.
     */
    private static String message(Diagnostic d) {
        var m = d.getMessage();
        if (m == null) {
            return "";
        }
        if (m.isLeft()) {
            return m.getLeft() == null ? "" : m.getLeft();
        }
        MarkupContent mc = m.getRight();
        return mc == null || mc.getValue() == null ? "" : mc.getValue();
    }

    /** lemminx's message tail that VS Code completes with the rendered code: "…\n\nCode:", "…\nwith code:". */
    private static final Pattern XML_CODE_TAIL =
            Pattern.compile("\\s*\\R[ \\t]*(?:with[ \\t]+)?code[ \\t]*:\\s*$", Pattern.CASE_INSENSITIVE);

    /**
     * lemminx ends its enhanced messages with "Code:" or "with code:", written for VS Code, which puts
     * {@code xml(cvc-…)} after the message. Here the code has its own place (the Problems row's brackets, the
     * tooltip), so the dangling tail is cut. Messages from other servers are untouched.
     */
    static String xmlMessage(@Nullable String source, String message) {
        if (!"xml".equalsIgnoreCase(source == null ? "" : source.strip())) {
            return message;
        }
        Matcher tail = XML_CODE_TAIL.matcher(message);
        return tail.find() ? message.substring(0, tail.start()) : message;
    }

    /**
     * The rule's documentation page ({@code codeDescription.href}) when it is a web address — ShellCheck's
     * diagnostics link each SC code to its wiki page — else null.
     */
    private static @Nullable String href(Diagnostic d) {
        String href =
                d.getCodeDescription() == null ? null : d.getCodeDescription().getHref();
        if (href == null) {
            return null;
        }
        String lower = href.strip().toLowerCase(Locale.ROOT);
        return lower.startsWith("https://") || lower.startsWith("http://") ? href.strip() : null;
    }

    /** The diagnostic code as a string (LSP code is an Either&lt;String,Integer&gt;), or null. */
    private static @Nullable String code(Diagnostic d) {
        if (d.getCode() == null) {
            return null;
        }
        if (d.getCode().isLeft()) {
            return d.getCode().getLeft();
        }
        Integer n = d.getCode().getRight();
        return n == null ? null : n.toString();
    }
}

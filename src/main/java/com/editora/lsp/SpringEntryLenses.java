package com.editora.lsp;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.IntFunction;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.editora.lsp.LspManager.CodeLensKind;
import com.editora.lsp.LspManager.CodeLensSpan;

/**
 * Which of jdtls's "0 references" code lenses a Spring app hides: on its entry points, which Spring calls and no code
 * does, the count reads as dead code. Those are a {@code @SpringBootApplication} class's {@code main}; a method
 * annotated as a request mapping, {@code @Bean}, {@code @EventListener} or {@code @Scheduled}; and a class annotated
 * with a stereotype ({@code @Component}, {@code @Service}, {@code @RestController}, …). Decided from the annotations
 * on the declaration's line before its name and on the lines just above it, so a lens counting one or more references
 * stays. Pure; reads a handful of lines per lens.
 */
public final class SpringEntryLenses {

    /** The annotations (simple names) that make a declaration a Spring entry point. */
    static final Set<String> ENTRY_ANNOTATIONS = Set.of(
            "Component",
            "Service",
            "Repository",
            "Controller",
            "RestController",
            "ControllerAdvice",
            "RestControllerAdvice",
            "Configuration",
            "SpringBootApplication",
            "SpringBootConfiguration",
            "RequestMapping",
            "GetMapping",
            "PostMapping",
            "PutMapping",
            "DeleteMapping",
            "PatchMapping",
            "Bean",
            "EventListener",
            "Scheduled");

    /** How far above a declaration its annotations are looked for (Javadoc lines are passed over, not counted). */
    static final int ANNOTATION_REACH = 40;

    /** How far above {@code main} its class's declaration is looked for. */
    static final int CLASS_REACH = 400;

    private static final Pattern ZERO = Pattern.compile("0(\\s.*)?");
    private static final Pattern ANNOTATION = Pattern.compile("@\\s*([\\w.$]+)");
    private static final Pattern MAIN = Pattern.compile("\\bvoid\\s+main\\s*\\(");
    private static final Pattern TYPE = Pattern.compile("\\b(class|record|enum|interface)\\s+\\w");

    private SpringEntryLenses() {}

    /**
     * {@code spans} without the "0 references" lenses on Spring entry points; {@code spans} itself when none goes.
     * {@code line} gives a 0-based line's text ("" past the end).
     */
    public static List<CodeLensSpan> shown(List<CodeLensSpan> spans, IntFunction<String> line) {
        List<CodeLensSpan> out = null;
        for (int i = 0; i < spans.size(); i++) {
            CodeLensSpan span = spans.get(i);
            if (hidden(span, line)) {
                if (out == null) {
                    out = new ArrayList<>(spans.subList(0, i));
                }
            } else if (out != null) {
                out.add(span);
            }
        }
        return out == null ? spans : out;
    }

    /** Whether {@code span} is a "0 references" lens on a Spring entry point. */
    static boolean hidden(CodeLensSpan span, IntFunction<String> line) {
        return span.kind() == CodeLensKind.REFERENCES
                && ZERO.matcher(span.title().strip()).matches()
                && entryPoint(span.line(), span.col(), line);
    }

    /** Whether the declaration whose name starts at {@code col} of {@code declLine} is a Spring entry point. */
    static boolean entryPoint(int declLine, int col, IntFunction<String> line) {
        Set<String> annotations = annotations(declLine, col, line);
        for (String a : annotations) {
            if (ENTRY_ANNOTATIONS.contains(a)) {
                return true;
            }
        }
        if (!MAIN.matcher(line.apply(declLine)).find()) {
            return false;
        }
        int type = enclosingType(declLine, line);
        return type >= 0 && annotations(type, -1, line).contains("SpringBootApplication");
    }

    /**
     * The simple names of the annotations on a declaration: those on its own line before {@code col} (the whole line
     * when {@code col} is outside it), and those on the lines above it up to the previous member or statement
     * (a line ending in {@code ;}, <code>{</code> or <code>}</code>). Comment lines are passed over.
     */
    static Set<String> annotations(int declLine, int col, IntFunction<String> line) {
        Set<String> out = new HashSet<>();
        String own = line.apply(declLine);
        collect(col > 0 && col <= own.length() ? own.substring(0, col) : own, out);
        int stop = Math.max(0, declLine - ANNOTATION_REACH);
        for (int l = declLine - 1; l >= stop; l--) {
            String t = line.apply(l).strip();
            if (t.isEmpty() || t.startsWith("//") || t.startsWith("/*") || t.startsWith("*")) {
                continue;
            }
            if (t.endsWith(";") || t.endsWith("{") || t.endsWith("}")) {
                break;
            }
            collect(t, out);
        }
        return out;
    }

    private static void collect(String text, Set<String> out) {
        if (text.indexOf('@') < 0) {
            return;
        }
        Matcher m = ANNOTATION.matcher(text);
        while (m.find()) {
            String name = m.group(1);
            int dot = name.lastIndexOf('.');
            out.add(dot < 0 ? name : name.substring(dot + 1));
        }
    }

    /** The line of the nearest type declaration above {@code from}, or -1 within {@link #CLASS_REACH} lines. */
    private static int enclosingType(int from, IntFunction<String> line) {
        int stop = Math.max(0, from - CLASS_REACH);
        for (int l = from - 1; l >= stop; l--) {
            String t = line.apply(l).strip();
            if (!t.startsWith("//")
                    && !t.startsWith("*")
                    && !t.startsWith("/*")
                    && TYPE.matcher(t).find()) {
                return l;
            }
        }
        return -1;
    }
}

package com.editora.ui;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;

import com.editora.editor.EditorBuffer;
import com.editora.editor.highlight.GrammarRegistry;
import com.editora.editor.highlight.TextMateHighlighter;
import com.editora.testkit.Await;
import org.fxmisc.richtext.CodeArea;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * End-to-end coverage of bracket-pair colorization against a real grammar. The depth arithmetic is
 * unit-tested in {@code BracketColorsTest}; what only a live buffer can prove is the half that pure tests
 * take as <em>input</em>:
 *
 * <ul>
 *   <li>the depth spans actually survive the overlay onto the token spans and reach the document, and
 *   <li>the string/comment skip really fires — that depends on the token class names matching what
 *       {@code TextMateHighlighter} emits, so a rename there would leave every pure test green while
 *       brackets in strings silently shifted the colour of everything below them.
 * </ul>
 */
@Tag("fx")
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class BracketColorsFxTest {

    // A "(" in a string and a ")" in a comment sit between the outer braces on purpose: if either were
    // counted, the closing brace of the class would not come back to depth 0.
    private static final String SRC = "class C {\n"
            + "    void m() {\n"
            + "        int x = (1 + (2));\n"
            + "    }\n"
            + "    // ) not a bracket\n"
            + "    String s = \"(\";\n"
            + "}\n";

    /** Uncaught FX-thread exceptions, collected so a throw inside a runLater apply is not invisible. */
    private static final List<Throwable> fxUncaught = Collections.synchronizedList(new ArrayList<>());

    @BeforeAll
    void setUp() throws Exception {
        FxTestSupport.bootToolkit();
        // The highlight apply runs inside Platform.runLater; if it throws (e.g. a bad overlay), the
        // exception goes to the FX thread's uncaught handler and the symptom is indistinguishable from
        // "the pass never ran". Chain a collector in front of whatever handler is installed.
        FxTestSupport.runOnFx(() -> {
            Thread fx = Thread.currentThread();
            Thread.UncaughtExceptionHandler prev = fx.getUncaughtExceptionHandler();
            fx.setUncaughtExceptionHandler((t, e) -> {
                fxUncaught.add(e);
                if (prev != null) {
                    prev.uncaughtException(t, e);
                }
            });
        });
    }

    /**
     * The threads that could explain a highlight pass never applying: the shared {@code editor-highlighter}
     * pool (are its workers idle, or stuck — and where?), plus any other thread currently inside
     * com.editora/tm4e code (a holder of the shared grammar monitor would show up here).
     */
    private static String interestingThreads() {
        StringBuilder sb = new StringBuilder();
        for (var entry : Thread.getAllStackTraces().entrySet()) {
            Thread t = entry.getKey();
            StackTraceElement[] stack = entry.getValue();
            boolean pool = t.getName().startsWith("editor-highlighter");
            boolean inOurCode = false;
            for (StackTraceElement f : stack) {
                String cn = f.getClassName();
                if (cn.startsWith("com.editora") || cn.startsWith("org.eclipse.tm4e") || cn.startsWith("org.joni")) {
                    inOurCode = true;
                    break;
                }
            }
            if (!pool && !inOurCode) {
                continue;
            }
            sb.append("\n  ")
                    .append(t.getName())
                    .append(" [")
                    .append(t.getState())
                    .append("]");
            int limit = Math.min(stack.length, 12);
            for (int i = 0; i < limit; i++) {
                sb.append("\n    at ").append(stack[i]);
            }
        }
        return sb.length() == 0 ? "\n  (no highlighter/editora/tm4e threads found)" : sb.toString();
    }

    private EditorBuffer javaBuffer() throws Exception {
        return FxTestSupport.callOnFx(() -> {
            EditorBuffer b = new EditorBuffer();
            b.setLanguageOverride("java");
            b.getNode();
            b.setContent(SRC);
            b.setBracketColorsEnabled(true);
            return b;
        });
    }

    /** The style classes on the character at {@code i}. */
    private static Collection<String> styleAt(EditorBuffer b, int i) throws Exception {
        return FxTestSupport.callOnFx(() -> {
            CodeArea area = FxTestSupport.field(b, "area");
            return area.getStyleOfChar(i);
        });
    }

    /** The {@code bracket-depth-N} code on the character at {@code i}, or -1 for no bracket class. */
    private static int depthAt(EditorBuffer b, int i) throws Exception {
        for (String c : styleAt(b, i)) {
            if (c.startsWith("bracket-depth-")) {
                return Integer.parseInt(c.substring("bracket-depth-".length()));
            }
        }
        return -1;
    }

    /**
     * Highlighting is debounced and applied from a background pass, so poll rather than assume it has
     * landed. Returns as soon as the first brace carries a depth class.
     *
     * <p>The deadline is generous because the pass is queued behind a shared, per-grammar-serialized
     * highlight pool whose width scales with core count — two threads on a CI runner against four here — so
     * a deadline tuned to a developer machine reports a scheduling delay as a broken feature.
     *
     * <p>On timeout it reports whether <em>any</em> character carries a style at all. That is the difference
     * between "this feature's overlay is broken" and "the highlight pipeline underneath it never applied",
     * which the bare timeout could not distinguish — and only one of those is this change's fault.
     */
    private static void awaitColored(EditorBuffer b, int probe) throws Exception {
        if (Await.holdsWithin(holds(() -> depthAt(b, probe) >= 0), Duration.ofSeconds(30))) {
            return;
        }
        String diagnosis = FxTestSupport.callOnFx(() -> {
            CodeArea area = FxTestSupport.field(b, "area");
            int styled = 0;
            for (int i = 0; i < area.getLength(); i++) {
                if (!area.getStyleOfChar(i).isEmpty()) {
                    styled++;
                }
            }
            // These separate the remaining candidates, which the style counts alone cannot:
            //   highlightLines null while highlightGen > 0 → passes dispatched but none ever applied
            //   highlightLines non-null                    → a pass applied but produced no styles
            //   bracketColors false                        → the per-buffer flag never took
            return "hasHighlighting=" + b.hasHighlighting() + " length=" + area.getLength() + " styledChars=" + styled
                    + " styleAtProbe=" + area.getStyleOfChar(probe) + " bracketColors="
                    + FxTestSupport.field(FxTestSupport.field(b, "highlighter"), "bracketColors") + " highlightGen="
                    + FxTestSupport.field(FxTestSupport.field(b, "highlighter"), "highlightGen") + " highlightDirty="
                    + FxTestSupport.field(FxTestSupport.field(b, "highlighter"), "highlightDirty") + " highlightLines="
                    + FxTestSupport.field(FxTestSupport.field(b, "highlighter"), "highlightLines");
        });
        // highlightGen>0 with highlightLines=null means passes were handed to the pool and none ever applied.
        // The thread dump says whether the pool's workers are stuck (and on what — the shared grammar
        // monitor is the prime suspect: CLAUDE.md records a full-suite-only deadlock on it before), or
        // idle (⇒ the task threw and was swallowed, or the apply threw — see fxUncaught).
        throw new AssertionError("bracket colours never reached the document after 30s — " + diagnosis
                + "\ndirectTokenize=" + directTokenize() + "\nfxUncaught=" + fxUncaught + "\nthreads:"
                + interestingThreads());
    }

    /**
     * Makes, from a fresh thread, exactly the call the pool task makes. The pool task wraps it in a silent
     * {@code catch (Exception | LinkageError)}, so if the workers turn out idle with nothing applied, this
     * is the only way to see what the tokenize actually does in this environment — succeed, throw, or block
     * (a bounded join, so a hang is reported rather than hanging the diagnosis).
     */
    private static String directTokenize() {
        AtomicReference<String> out = new AtomicReference<>();
        Thread t = new Thread(
                () -> {
                    try {
                        var g = GrammarRegistry.shared().forLanguageName("java");
                        if (g == null) {
                            out.set("grammar=null");
                            return;
                        }
                        var a = TextMateHighlighter.analyzeFrom(SRC, g, 0, null);
                        out.set(
                                a == null
                                        ? "analysis=null"
                                        : "ok spansLength=" + a.spans().length() + " endStates="
                                                + a.endStates().size());
                    } catch (Throwable e) {
                        out.set("threw " + e);
                    }
                },
                "bracket-colors-direct-tokenize");
        t.setDaemon(true);
        t.start();
        try {
            t.join(10_000);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        return out.get() != null ? out.get() : "hung >10s (blocked on the shared grammar monitor?)";
    }

    @Test
    void bracketsAreTintedByNestingDepth() throws Exception {
        EditorBuffer b = javaBuffer();
        int classBrace = SRC.indexOf('{');
        awaitColored(b, classBrace);

        assertEquals(0, depthAt(b, classBrace), "the class brace is the outermost");

        int methodBrace = SRC.indexOf('{', SRC.indexOf("void m()"));
        assertEquals(1, depthAt(b, methodBrace), "the method body is one level in");

        int outerParen = SRC.indexOf("(1 + (2))");
        assertEquals(2, depthAt(b, outerParen));
        assertEquals(3, depthAt(b, outerParen + 5), "the inner ( is a level deeper");
        assertEquals(3, depthAt(b, outerParen + 7), "a closer takes its opener's depth");
        assertEquals(2, depthAt(b, outerParen + 8));
    }

    @Test
    void bracketsInStringsAndCommentsAreNotColouredAndDoNotShiftTheRest() throws Exception {
        EditorBuffer b = javaBuffer();
        int classBrace = SRC.indexOf('{');
        awaitColored(b, classBrace);

        int commentParen = SRC.indexOf("// ) not") + 3;
        assertEquals(')', SRC.charAt(commentParen));
        assertEquals(-1, depthAt(b, commentParen), "a bracket inside a comment carries no depth class");

        int stringParen = SRC.indexOf("\"(\"") + 1;
        assertEquals('(', SRC.charAt(stringParen));
        assertEquals(-1, depthAt(b, stringParen), "a bracket inside a string carries no depth class");

        // The real check: the class's closing brace is back at depth 0. Had either of the above counted,
        // it would not be — which is what makes this the assertion worth having.
        int closingBrace = SRC.lastIndexOf('}');
        assertEquals(0, depthAt(b, closingBrace), "the outer pair still matches at depth 0");
    }

    @Test
    void aColouredBracketCarriesOnlyItsDepthClassSoNoThemeCanOutrankIt() throws Exception {
        EditorBuffer b = javaBuffer();
        int classBrace = SRC.indexOf('{');
        awaitColored(b, classBrace);

        Collection<String> style = styleAt(b, classBrace);
        assertNotNull(style);
        assertEquals(
                1,
                style.size(),
                "the overlay replaces rather than unions, so the fill cannot be decided by a theme's "
                        + "punctuation rule: " + style);
        assertTrue(style.contains("bracket-depth-0"));
    }

    @Test
    void turningItOffRemovesTheDepthClasses() throws Exception {
        EditorBuffer b = javaBuffer();
        int classBrace = SRC.indexOf('{');
        awaitColored(b, classBrace);

        FxTestSupport.runOnFx(() -> b.setBracketColorsEnabled(false));
        Await.until(holds(() -> depthAt(b, classBrace) < 0), "the class brace re-highlighted without a depth");
        assertEquals(-1, depthAt(b, classBrace), "disabling re-highlights the buffer without depth classes");
    }

    @Test
    void anEditReColoursTheLinesBelowIt() throws Exception {
        // The incremental path: the depth carried per line has to splice in step with the grammar
        // end-states, or a pass starting at the edited line resumes from another line's depth.
        EditorBuffer b = javaBuffer();
        int classBrace = SRC.indexOf('{');
        awaitColored(b, classBrace);

        // Wrap the method body in one more brace level by opening a block on its own line.
        int methodBrace = SRC.indexOf('{', SRC.indexOf("void m()"));
        FxTestSupport.runOnFx(() -> {
            CodeArea area = FxTestSupport.field(b, "area");
            area.insertText(methodBrace + 1, "{");
        });

        int outerParen = SRC.indexOf("(1 + (2))") + 1; // shifted by the inserted char
        Await.until(holds(() -> depthAt(b, outerParen) == 3), "the outer paren pushed to depth 3");
        assertEquals(3, depthAt(b, outerParen), "the added level pushed everything below it one deeper");
    }
    /**
     * A shell {@code case} pattern ends in a lone {@code )} that pairs with nothing. Counted as a bracket it
     * closed the function's {@code {}, so the pattern took the brace's colour, the next pattern and the closing
     * brace were "unmatched" (the danger colour), and the {@code [[ ]]} after the case read one level too shallow.
     */
    @Test
    void shellCasePatternParensAreNotBrackets() throws Exception {
        String sh = "deploy() {\n"
                + "  case \"$1\" in\n"
                + "    web|api) echo w ;;\n"
                + "    *) echo other ;;\n"
                + "  esac\n"
                + "  if [[ -n $x ]]; then :; fi\n"
                + "}\n";
        EditorBuffer b = FxTestSupport.callOnFx(() -> {
            EditorBuffer x = new EditorBuffer();
            x.setLanguageOverride("shell");
            x.getNode();
            x.setContent(sh);
            x.setBracketColorsEnabled(true);
            return x;
        });
        int brace = sh.indexOf('{');
        awaitColored(b, brace);

        assertEquals(0, depthAt(b, brace), "the function brace is the outermost");
        assertEquals(1, depthAt(b, sh.indexOf("[[")), "[[ inside the function is one level in");
        assertEquals(0, depthAt(b, sh.lastIndexOf('}')), "the closing brace pairs with the opening one");
        for (String pattern : new String[] {"api)", "*)"}) {
            int paren = sh.indexOf(pattern) + pattern.length() - 1;
            assertEquals(-1, depthAt(b, paren), pattern + " is not a bracket");
            assertTrue(!styleAt(b, paren).contains("bracket-unmatched"), pattern + " is not an unmatched bracket");
        }
    }

    /** {@code condition} for {@link Await}, a checked exception it throws rethrown unchecked. */
    private static BooleanSupplier holds(Callable<Boolean> condition) {
        return () -> {
            try {
                return condition.call();
            } catch (RuntimeException | Error e) {
                throw e;
            } catch (Exception e) {
                throw new IllegalStateException(e);
            }
        };
    }
}

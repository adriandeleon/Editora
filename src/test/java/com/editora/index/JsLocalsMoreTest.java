package com.editora.index;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** More of {@link JsLocals}: scope choice, TypeScript parameter lists and return types, and unbalanced text. */
class JsLocalsMoreTest {

    /** The offset of the declaration the use marked {@code |} refers to; the marker is removed first. */
    private static int resolve(String marked, String name, String language) {
        int at = marked.indexOf('|');
        return JsLocals.declarationOf(marked.replace("|", ""), at, name, language);
    }

    private static int resolve(String marked, String name) {
        return resolve(marked, name, "javascript");
    }

    private static int ts(String marked, String name) {
        return resolve(marked, name, "typescript");
    }

    /** Where {@code needle} is in {@code marked} once the marker is removed. */
    private static int at(String marked, String needle) {
        int i = marked.replace("|", "").indexOf(needle);
        assertTrue(i >= 0, needle);
        return i;
    }

    @Test
    void theLanguagesItReadsAndEmptyText() {
        assertFalse(JsLocals.supports(null));
        assertTrue(JsLocals.supports("typescriptreact"));
        assertTrue(JsLocals.supports("javascriptreact"));
        assertFalse(JsLocals.supports("java"));
        assertEquals(-1, JsLocals.declarationOf("", 0, "x", "javascript"));
    }

    // --- which declaration wins ---

    @Test
    void ofTwoInTheSameScopeTheNearestAboveWins() {
        String twice = "var x = 1;\nvar x = 2;\nuse(|x);\n";
        assertEquals(at(twice, "x = 2"), resolve(twice, "x"));
        String later = "var x = 1;\nuse(|x);\nvar x = 2;\n";
        assertEquals(at(later, "x = 1"), resolve(later, "x"), "one above beats one below");
    }

    @Test
    void aDeclarationBelowTheUseIsFoundWhenNoneIsAbove() {
        String src = "x;\nvar x = 1;\n";
        assertEquals(at(src, "x = 1"), JsLocals.declarationOf(src, 0, "x", "javascript"));
    }

    @Test
    void anInnerBlocksDeclarationBeatsTheEnclosingFunctionsParameter() {
        String src = "function f(x) {\n  {\n    const x = 1;\n    use(|x);\n  }\n}\n";
        assertEquals(at(src, "x = 1"), resolve(src, "x"));
    }

    @Test
    void aUseBeforeOrAfterABlockIsNotInItsScope() {
        assertEquals(-1, resolve("use(|y);\nif (a) {\n  let y = 1;\n}\n", "y"));
        assertEquals(-1, resolve("if (a) {\n  let y = 1;\n}\nuse(|y);\n", "y"));
    }

    @Test
    void aDeclarationInABlockLeftOpenReachesTheEndOfTheText() {
        String src = "function f() {\n  const v = 1;\n  use(|v);\n";
        assertEquals(at(src, "v = 1"), resolve(src, "v"));
    }

    // --- the name at the use ---

    @Test
    void namesWithDollarsAndUnderscoresAreReadWhole() {
        String dollar = "const $el = q();\nuse($e|l);\n";
        assertEquals(at(dollar, "$el ="), resolve(dollar, "$el"));
        String under = "let _tmp = 0;\nuse(_t|mp);\n";
        assertEquals(at(under, "_tmp ="), resolve(under, "_tmp"));
    }

    @Test
    void aSpreadIsAUseButAPropertyIsNot() {
        String spread = "function f(...args) {\n  return g(...ar|gs);\n}\n";
        assertEquals(at(spread, "args)"), resolve(spread, "args"), "the rest parameter's dots are skipped too");
        assertEquals(-1, resolve(".x|", "x"), "a property at the very start");
        assertEquals(-1, resolve("var b = 1;\na.|b;\n", "b"));
    }

    // --- variables ---

    @Test
    void aDefaultOrAPropertyInAPatternIsNotABinding() {
        String dflt = "const b = 0;\nconst { a = b } = o;\nuse(|b);\n";
        assertEquals(at(dflt, "b = 0"), resolve(dflt, "b"));
        String prop = "const b = 0;\nconst { a = o.b } = o;\nuse(|b);\n";
        assertEquals(at(prop, "b = 0"), resolve(prop, "b"));
        String nested = "function f({ a: { b } }, c) {\n  return |b;\n}\n";
        assertEquals(at(nested, "b }"), resolve(nested, "b"));
    }

    @Test
    void anUnclosedPatternOrUnbalancedBracketsBindNothingExtra() {
        assertEquals(-1, resolve("use(|a);\nconst { a", "a"));
        String stray = ")\nconst a = 1;\nfoo(|a\n";
        assertEquals(at(stray, "a = 1"), resolve(stray, "a"));
    }

    // --- parameters ---

    @Test
    void typeArgumentsAndFunctionTypesDoNotSplitAParameterList() {
        String generic = "function f(m: Map<string, number>, key: string) {\n  return m.get(ke|y);\n}\n";
        assertEquals(at(generic, "key:"), ts(generic, "key"));
        String fnType = "const g = (cb: (v) => void, n) => cb(|n);\n";
        assertEquals(at(fnType, "n) =>"), ts(fnType, "n"));
        String tuple = "function t(pair: [number, string], last) {\n  return |last;\n}\n";
        assertEquals(at(tuple, "last)"), ts(tuple, "last"));
    }

    @Test
    void parameterPropertiesAndDecoratorsAreReadPast() {
        String props =
                "class P {\n  constructor(private readonly name: string, public age) {\n    use(na|me, age);\n  }\n}\n";
        assertEquals(at(props, "name:"), ts(props, "name"));
        assertEquals(at(props, "age)"), ts(props.replace("|", "").replace("use(name, age", "use(name, |age"), "age"));
        String decorated = "class S {\n  constructor(@Inject(T) svc, log) {\n    use(lo|g);\n  }\n}\n";
        assertEquals(at(decorated, "log)"), ts(decorated, "log"));
    }

    @Test
    void anUnderscoredFunctionNameIsNotAKeyword() {
        String src = "function do_it (a) {\n  return |a;\n}\n";
        assertEquals(at(src, "a)"), resolve(src, "a"));
    }

    @Test
    void aTypeScriptReturnTypeIsReadToTheBody() {
        String generic = "async function f(a): Promise<number> {\n  return |a;\n}\n";
        assertEquals(at(generic, "a)"), ts(generic, "a"));
        String arrow = "const g = (a): number => |a;\n";
        assertEquals(at(arrow, "a)"), ts(arrow, "a"));
        String fnReturn = "function h(a): (x: number) => void {\n  return |a;\n}\n";
        assertEquals(at(fnReturn, "a)"), ts(fnReturn, "a"));
        String indexed = "function k(a): string[] {\n  return |a;\n}\n";
        assertEquals(at(indexed, "a)"), ts(indexed, "a"));
    }

    @Test
    void anObjectTypeInAReturnTypesArgumentsIsNotTheBody() {
        String src = "function f(a): Array<{ id: number }> {\n  return |a;\n}\n";
        assertEquals(at(src, "a)"), ts(src, "a"));
    }

    @Test
    void aReturnTypeIsReadForAtMostFourHundredCharacters() {
        String near = "function f(a): " + "T".repeat(300) + " {\n  return |a;\n}\n";
        assertEquals(at(near, "a)"), ts(near, "a"));
        String far = "function f(a): " + "T".repeat(450) + " {\n  return |a;\n}\n";
        assertEquals(-1, ts(far, "a"));
        assertEquals(-1, ts("use(|a);\nfunction f(a): T", "a"), "a return type that ends the text");
        assertEquals(-1, ts("use(|a);\nfunction f(a): T =", "a"));
    }

    @Test
    void aParameterListAtTheStartOfTheText() {
        assertEquals(1, resolve("(a) => |a;\n", "a"));
    }

    @Test
    void anArrayPatternInsideAnObjectPatternAndBracketsBeforeADeclaration() {
        String nested = "function f({ a: [b, c] }) {\n  return |c;\n}\n";
        assertEquals(at(nested, "c]"), resolve(nested, "c"));
        String after = "function f() {\n  g([1], (2), {k: 3});\n  const z = 1;\n  use(|z);\n}\nuse(z);\n";
        assertEquals(at(after, "z = 1"), resolve(after, "z"));
    }

    @Test
    void aSignatureWithNoBodyOrACallIsNoParameterList() {
        assertEquals(-1, ts("declare function f(a): void;\nuse(|a);\n", "a"), "an overload or declare has no body");
        assertEquals(-1, ts("g(c ? f(a): b, use(|a));\n", "a"), "a conditional's : is no return type");
        String atEnd = "const a = 1;\nfoo(|a)   ";
        assertEquals(at(atEnd, "a = 1"), resolve(atEnd, "a"), "a call that ends the text");
    }

    @Test
    void anArrowsBodyLeftOpenOrUnwrittenReachesTheEnd() {
        String open = "const f = (a) => {\n  return |a;\n";
        assertEquals(at(open, "a)"), resolve(open, "a"));
        String unwritten = "use(|a);\nconst f = (a) =>";
        assertEquals(-1, resolve(unwritten, "a"), "a parameter's scope starts at its list");
        String single = "const xs = items.map(item => item.id);\nuse(|item);\n";
        assertEquals(-1, resolve(single, "item"), "an expression body ends with the call around it");
    }

    // --- imports ---

    @Test
    void anImportRenamedWithATabIsItsNewName() {
        String src = "import { x as\ty } from 'm';\nuse(|y);\n";
        assertEquals(at(src, "y }"), resolve(src, "y"));
        assertEquals(-1, resolve("import { x as\ty } from 'm';\nuse(|x);\n", "x"));
        String type = "import type { T } from './t';\nlet v: |T;\n";
        assertEquals(at(type, "T }"), ts(type, "T"));
    }
    // --- regressions ---

    @Test
    void aPromisesCatchCallIsNoCatchClause() {
        String src = "const handler = make();\np.catch(handler);\nuse(|handler);\n";
        assertEquals(at(src, "handler = make"), resolve(src, "handler"));
        String spaced = "const handler = make();\np?.catch (handler);\nuse(|handler);\n";
        assertEquals(at(spaced, "handler = make"), resolve(spaced, "handler"));
        String clause = "try { f(); } catch (e) {\n  use(|e);\n}\n";
        assertEquals(at(clause, "e)"), resolve(clause, "e"), "a real catch clause still declares its name");
    }

    @Test
    void anArrowInsideAReturnTypesAngleBracketsDoesNotEndIt() {
        String src = "function f(a): Promise<(x) => void> { return |a; }\n";
        assertEquals(at(src, "a)"), ts(src, "a"));
        String arrow = "const g = (a): Map<string, (y: number) => void> => |a;\n";
        assertEquals(at(arrow, "a)"), ts(arrow, "a"));
    }
}

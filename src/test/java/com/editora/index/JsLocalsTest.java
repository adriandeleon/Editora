package com.editora.index;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class JsLocalsTest {

    /** The offset of the declaration the use marked {@code |} refers to; the marker is removed first. */
    private static int resolve(String marked, String name, String language) {
        int at = marked.indexOf('|');
        return JsLocals.declarationOf(marked.replace("|", ""), at, name, language);
    }

    private static int resolve(String marked, String name) {
        return resolve(marked, name, "javascript");
    }

    @Test
    void aLocalInTheSecondFunctionIsItsOwn() {
        String src = "function a() {\n  const result = 1;\n  return result;\n}\n"
                + "function b() {\n  const result = 2;\n  return res|ult;\n}\n";
        assertEquals(src.replace("|", "").lastIndexOf("result = 2"), resolve(src, "result"));
    }

    @Test
    void aParameterShadowsATopLevelVariable() {
        String src = "function f(input: string) {\n  return inp|ut.trim();\n}\nconst input = 3;\n";
        assertEquals(src.indexOf("input:"), resolve(src, "input", "typescript"));
        String arrow = "const g = async (req, res) => {\n  res.end(re|q.url);\n};\nconst req = 1;\n";
        assertEquals(arrow.indexOf("req,"), resolve(arrow, "req"));
        String single = "items.map(item => it|em.id);\nconst item = 0;\n";
        assertEquals(single.indexOf("item =>"), resolve(single, "item"));
    }

    @Test
    void destructuredNamesAndRenamesBind() {
        String src = "const { alpha, beta: b2 } = load();\nconsole.log(b|2, alpha);\n";
        assertEquals(src.indexOf("b2"), resolve(src, "b2"));
        String keyOnly = "const { beta: b2 } = load();\nconsole.log(be|ta);\n";
        assertEquals(-1, resolve(keyOnly, "beta"), "a key is not a binding");
        String param = "function f({ a, b = 2 }, [c]) {\n  return a + |c;\n}\n";
        assertEquals(param.indexOf("[c]") + 1, resolve(param, "c"));
    }

    @Test
    void importsForAndCatchBind() {
        String imp = "import fs, { readFile as rf, stat } from \"node:fs\";\nawait r|f(\"a\");\n";
        assertEquals(imp.indexOf("rf,"), resolve(imp, "rf"));
        assertEquals(-1, resolve("import { readFile as rf } from \"x\";\nreadFi|le();\n", "readFile"));
        String loop = "for (const x of xs) {\n  use(|x);\n}\n";
        assertEquals(loop.indexOf("x of"), resolve(loop, "x"));
        String caught = "try { go(); } catch (err) {\n  log(e|rr);\n}\n";
        assertEquals(caught.indexOf("err)"), resolve(caught, "err"));
    }

    @Test
    void aBlockScopedNameIsNotVisibleOutsideItsBlock() {
        String src = "function f() {\n  if (a) {\n    const tmp = 1;\n  }\n  return t|mp;\n}\n";
        assertEquals(-1, resolve(src, "tmp"));
    }

    @Test
    void aPropertyIsLeftToTheIndex() {
        String src = "class A {\n  start() {}\n  run(start) { return this.st|art(); }\n}\n";
        assertEquals(-1, resolve(src, "start"), "this.start is the method, not the parameter");
    }

    @Test
    void callsAndControlStatementsAreNotParameterLists() {
        String src = "const x = 1;\nfoo(x);\nif (x) {\n  log(|x);\n}\n";
        assertEquals(src.indexOf("x = 1"), resolve(src, "x"));
    }

    @Test
    void otherLanguagesAreNotRead() {
        assertEquals(-1, resolve("x = 1\nprint(|x)\n", "x", "python"));
    }

    @Test
    void typeScriptParameterModifiersGenericsRestAndDefaultsBind() {
        String ctor = "class S {\n  constructor(private readonly repo: Repo<A, B>, public log) {\n"
                + "    this.x = re|po;\n  }\n}\n";
        assertEquals(ctor.indexOf("repo:"), resolve(ctor, "repo", "typescript"), "past the modifiers");
        String rest = "function f(first, ...others) {\n  return oth|ers.length;\n}\n";
        assertEquals(rest.indexOf("others"), resolve(rest, "others"), "past a rest parameter's dots");
        String generic = "function g<T>(map: Map<string, T>, key: string): T {\n  return map.get(k|ey);\n}\n";
        assertEquals(
                generic.indexOf("key:"), resolve(generic, "key", "typescript"), "a comma inside <> splits nothing");
        String arrowDefault = "const h = (a = x => x + 1, b) => {\n  return |b;\n};\n";
        assertEquals(arrowDefault.indexOf("b)"), resolve(arrowDefault, "b"), "an arrow's > closes no bracket");
        String trailing = "function t(a, ) {\n  return |a;\n}\n";
        assertEquals(trailing.indexOf("a,"), resolve(trailing, "a"), "an empty last parameter is nothing");
    }

    @Test
    void nestedPatternsDefaultsAndRestInDestructuringBind() {
        String src = "const { a: { inner }, list: [first, second], d = other } = load();\n"
                + "use(inn|er, first, second, d);\n";
        assertEquals(src.indexOf("inner"), resolve(src, "inner"));
        String second = src.replace("inn|er", "inner").replace("second, d", "sec|ond, d");
        assertEquals(second.indexOf("second]"), resolve(second, "second"));
        String deflt = "const { d = other } = load();\nuse(oth|er);\n";
        assertEquals(-1, resolve(deflt, "other"), "a default's value is no binding");
        String array = "let [x, [y]] = pairs;\nuse(|y);\n";
        assertEquals(array.indexOf("y]"), resolve(array, "y"));
        String using = "using res = open();\nuse(r|es);\n";
        assertEquals(using.indexOf("res ="), resolve(using, "res"));
    }

    @Test
    void theNearestDeclarationAboveWinsInOneScopeAndOneBelowIsTheLastResort() {
        String twice = "var n = 1;\nvar n = 2;\nuse(|n);\n";
        assertEquals(twice.indexOf("n = 2"), resolve(twice, "n"), "the nearer one above");
        String hoisted = "use(|late);\nvar late = 1;\n";
        assertEquals(
                hoisted.replace("|", "").indexOf("late = 1"), resolve(hoisted, "late"), "declared below: still it");
    }

    @Test
    void importTypeNamespaceAndDefaultImportsBindTheirLocalNames() {
        String ns = "import * as path from \"node:path\";\npa|th.join();\n";
        assertEquals(ns.indexOf("path from"), resolve(ns, "path"));
        String type = "import type { Opts } from \"./opts\";\nlet o: Op|ts;\n";
        assertEquals(type.indexOf("Opts"), resolve(type, "Opts", "typescript"));
        String tab = "import { a as\tb } from \"x\";\n|b();\n";
        assertEquals(tab.indexOf("b }"), resolve(tab, "b"));
        assertEquals(-1, resolve(tab, "a"), "renamed away");
    }

    @Test
    void aCatchBindingAndAnEmptyOrUnknownTextAnswerNothingElsewhere() {
        String caught = "try {\n  go();\n} catch ({ message }) {\n  log(mess|age);\n}\n";
        assertEquals(caught.indexOf("message"), resolve(caught, "message"));
        assertEquals(-1, JsLocals.declarationOf("", 0, "x", "javascript"));
        assertEquals(-1, JsLocals.declarationOf("const x = 1;", 0, "x", null));
        assertEquals(
                "const ".length(),
                JsLocals.declarationOf("const x = 1;", 12, "x", "typescriptreact"),
                "at the very end");
        String spread = "const all = 1;\nf(...a|ll);\n";
        assertEquals(spread.indexOf("all = 1"), resolve(spread, "all"), "a spread is a use, not a property");
        String unclosed = "function f(a {\n  return |a;\n";
        assertEquals(-1, resolve(unclosed, "a"), "an unclosed list binds nothing");
    }
}

package com.editora.text;

import java.nio.file.Path;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Supplier;

import com.editora.fold.FoldRegions;
import com.editora.logviewer.LogFileNames;

/**
 * Resolves a file name to a short language identifier. Syntax highlighting itself is handled by
 * {@code GrammarRegistry} (TextMate grammars via tm4e); this registry only supplies the language
 * <em>name</em> used by the fold engine ({@link FoldRegions}) to pick a folding strategy and by the
 * File Information panel for display. Unknown extensions resolve to {@code "plaintext"}.
 */
public final class LanguageRegistry {

    public static final String PLAINTEXT = "plaintext";

    /** Lower-case file extension -> language name. */
    private static final Map<String, String> BY_EXTENSION = Map.ofEntries(
            // Markup (fold by element nesting / fenced sections).
            Map.entry("xml", "xml"),
            Map.entry("xsd", "xml"),
            Map.entry("xsl", "xml"),
            Map.entry("xslt", "xml"),
            Map.entry("svg", "xml"),
            Map.entry("fxml", "xml"),
            Map.entry("pom", "xml"),
            Map.entry("rss", "xml"),
            Map.entry("wsdl", "xml"),
            // XML dialects, so they reach the XML grammar and server: DTDs and their entity and
            // module files (lemminx tells a DTD by its URI), RELAX NG, XSLT-FO, XSpec and Schematron, MSBuild and
            // NuGet project files, .NET resources and XAML, XLIFF, property lists, Mozilla XUL, KML and GPX, JSP
            // tag libraries, Java Web Start, XMI and DITA. A go.mod is not a DTD module: see forFileName.
            Map.entry("dtd", "xml"),
            Map.entry("ent", "xml"),
            Map.entry("mod", "xml"),
            Map.entry("rng", "xml"),
            Map.entry("fo", "xml"),
            Map.entry("xspec", "xml"),
            Map.entry("sch", "xml"),
            Map.entry("csproj", "xml"),
            Map.entry("vbproj", "xml"),
            Map.entry("fsproj", "xml"),
            Map.entry("props", "xml"),
            Map.entry("targets", "xml"),
            Map.entry("nuspec", "xml"),
            Map.entry("resx", "xml"),
            Map.entry("xaml", "xml"),
            Map.entry("xlf", "xml"),
            Map.entry("xliff", "xml"),
            Map.entry("plist", "xml"),
            Map.entry("xul", "xml"),
            Map.entry("kml", "xml"),
            Map.entry("gpx", "xml"),
            Map.entry("tld", "xml"),
            Map.entry("jnlp", "xml"),
            Map.entry("xmi", "xml"),
            Map.entry("ditamap", "xml"),
            Map.entry("dita", "xml"),
            Map.entry("html", "html"),
            Map.entry("htm", "html"),
            Map.entry("xhtml", "html"),
            // HTML templates: the HTML grammar and Editora's tag features, never the HTML server
            // (the template syntax would come back as errors and formatting edits); Handlebars, which the server
            // serves too, under its own id. A name like config.yaml.j2 is the inner file's language: see forFileName.
            Map.entry("erb", HtmlElements.TEMPLATE_LANGUAGE),
            Map.entry("eex", HtmlElements.TEMPLATE_LANGUAGE), // Elixir's EEx (Phoenix's .html.eex)
            Map.entry("leex", HtmlElements.TEMPLATE_LANGUAGE),
            Map.entry("heex", HtmlElements.TEMPLATE_LANGUAGE), // Phoenix's HEEx
            Map.entry("ejs", HtmlElements.TEMPLATE_LANGUAGE),
            Map.entry("njk", HtmlElements.TEMPLATE_LANGUAGE),
            Map.entry("jinja", HtmlElements.TEMPLATE_LANGUAGE),
            Map.entry("jinja2", HtmlElements.TEMPLATE_LANGUAGE),
            Map.entry("j2", HtmlElements.TEMPLATE_LANGUAGE),
            Map.entry("twig", HtmlElements.TEMPLATE_LANGUAGE),
            Map.entry("liquid", HtmlElements.TEMPLATE_LANGUAGE),
            Map.entry("mustache", HtmlElements.TEMPLATE_LANGUAGE),
            Map.entry("hbs", HtmlElements.HANDLEBARS_LANGUAGE),
            Map.entry("handlebars", HtmlElements.HANDLEBARS_LANGUAGE),
            Map.entry("astro", "astro"),
            Map.entry("md", "markdown"),
            Map.entry("markdown", "markdown"),
            Map.entry("mdown", "markdown"),
            Map.entry("mkd", "markdown"),
            // Other spellings of the extension, and Markdown dialects: MDX, R Markdown and Quarto documents are
            // Markdown with extras, and reading them as Markdown (preview, outline, lint) beats plain text.
            Map.entry("mkdn", "markdown"),
            Map.entry("mdwn", "markdown"),
            Map.entry("mdx", "markdown"),
            Map.entry("rmd", "markdown"),
            Map.entry("qmd", "markdown"),
            Map.entry("mmd", "mermaid"),
            Map.entry("mermaid", "mermaid"),
            Map.entry("mw", "markwhen"),
            Map.entry("markwhen", "markwhen"),
            // Diagram-as-code (rendered in the 3-mode preview via an external CLI: dot / plantuml).
            Map.entry("dot", "dot"),
            Map.entry("gv", "dot"),
            Map.entry("puml", "plantuml"),
            Map.entry("plantuml", "plantuml"),
            Map.entry("pu", "plantuml"),
            Map.entry("iuml", "plantuml"),
            // Typst document (rendered to a multi-page image preview via the typst CLI).
            Map.entry("typ", "typst"),
            // Brace-delimited languages (fold by matched {} / []).
            Map.entry("java", "java"),
            // JS/TS — the language name doubles as the LSP languageId (javascript/typescript/…react).
            Map.entry("js", "javascript"),
            Map.entry("mjs", "javascript"),
            Map.entry("cjs", "javascript"),
            Map.entry("jsx", "javascriptreact"),
            Map.entry("ts", "typescript"),
            Map.entry("mts", "typescript"),
            Map.entry("cts", "typescript"),
            Map.entry("tsx", "typescriptreact"),
            Map.entry("json", "json"),
            Map.entry("ipynb", "json"), // Jupyter notebooks: JSON text, previewed as their cells (Notebook)
            Map.entry("jsonc", "json"),
            Map.entry("code-workspace", "json"), // VS Code workspace files: JSONC
            Map.entry("json5", "json"),
            // JSON Lines / NDJSON: a JSON value per line (logs, datasets) — its own language, as the JSON server
            // and a whole-document parse would call every line after the first an error.
            Map.entry("jsonl", "jsonl"),
            Map.entry("ndjson", "jsonl"),
            Map.entry("jsonlines", "jsonl"),
            Map.entry("c", "c"),
            Map.entry("h", "c"),
            Map.entry("cpp", "cpp"),
            Map.entry("cc", "cpp"),
            Map.entry("cxx", "cpp"),
            Map.entry("hpp", "cpp"),
            Map.entry("hh", "cpp"),
            Map.entry("hxx", "cpp"),
            Map.entry("c++", "cpp"),
            Map.entry("h++", "cpp"),
            Map.entry("ipp", "cpp"),
            Map.entry("inl", "cpp"),
            Map.entry("rs", "rust"),
            Map.entry("go", "go"),
            Map.entry("dart", "dart"),
            Map.entry("kt", "kotlin"),
            Map.entry("kts", "kotlin"),
            Map.entry("groovy", "groovy"),
            Map.entry("gradle", "groovy"),
            Map.entry("gvy", "groovy"),
            Map.entry("scala", "scala"),
            Map.entry("sc", "scala"), // Scala CLI / Ammonite script
            Map.entry("sbt", "scala"),
            Map.entry("mill", "scala"),
            // Clojure is a Lisp: folds by its own paren folder, not the brace one.
            Map.entry("clj", "clojure"),
            Map.entry("cljs", "clojure"),
            Map.entry("cljc", "clojure"),
            Map.entry("cljx", "clojure"),
            Map.entry("edn", "clojure"),
            Map.entry("bb", "clojure"), // Babashka script
            Map.entry("cs", "csharp"),
            Map.entry("csx", "csharp"),
            Map.entry("css", "css"),
            // PHP — brace-delimited; the bundled grammar (source.php) embeds HTML/CSS/SQL.
            Map.entry("php", "php"),
            Map.entry("phtml", "php"),
            Map.entry("php3", "php"),
            Map.entry("php4", "php"),
            Map.entry("php5", "php"),
            Map.entry("phps", "php"),
            // Line/indentation-based languages (no delimiter folding).
            Map.entry("py", "python"),
            Map.entry("pyw", "python"),
            Map.entry("pyi", "python"),
            // Cython and Starlark (Bazel, Buck, Tilt) read as Python: its grammar, comments and indentation.
            Map.entry("pyx", "cython"),
            Map.entry("pxd", "cython"),
            Map.entry("pxi", "cython"),
            Map.entry("bzl", "starlark"),
            Map.entry("star", "starlark"),
            Map.entry("rb", "ruby"),
            Map.entry("ru", "ruby"), // a Rack app's config.ru
            Map.entry("rake", "ruby"),
            Map.entry("gemspec", "ruby"),
            Map.entry("ex", "elixir"),
            Map.entry("exs", "elixir"),
            // Shell extensions come from ShellFiles (shared with GrammarRegistry), see forFileName.
            Map.entry("ps1", "powershell"),
            Map.entry("psm1", "powershell"),
            Map.entry("psd1", "powershell"),
            Map.entry("bat", "batchfile"),
            Map.entry("cmd", "batchfile"),
            Map.entry("yaml", "yaml"),
            Map.entry("yml", "yaml"),
            Map.entry("ini", "ini"),
            Map.entry("cfg", "ini"),
            Map.entry("conf", "ini"),
            Map.entry("sql", "sql"),
            Map.entry("ddl", "sql"),
            Map.entry("dml", "sql"),
            Map.entry("lua", "lua"),
            Map.entry("dockerfile", "dockerfile"),
            // Terraform / HCL — brace-delimited blocks.
            Map.entry("tf", "terraform"),
            Map.entry("tfvars", "terraform"),
            Map.entry("hcl", "terraform"),
            // TOML — its own grammar + the taplo LSP (was previously highlighted via the INI grammar).
            Map.entry("toml", "toml"),
            Map.entry("tml", "toml"),
            // HTTP request files (JetBrains/VS Code REST format).
            Map.entry("http", "http"),
            Map.entry("rest", "http"),
            // Delimiter-separated values — one grammar handles comma/semicolon/tab/pipe.
            Map.entry("csv", "csv"),
            Map.entry("tsv", "csv"),
            // systemd unit files — INI-like; no delimiter folding (like ini).
            Map.entry("service", "systemd"),
            Map.entry("socket", "systemd"),
            Map.entry("device", "systemd"),
            Map.entry("mount", "systemd"),
            Map.entry("automount", "systemd"),
            Map.entry("swap", "systemd"),
            Map.entry("target", "systemd"),
            Map.entry("path", "systemd"),
            Map.entry("timer", "systemd"),
            Map.entry("slice", "systemd"),
            Map.entry("scope", "systemd"),
            Map.entry("network", "systemd"),
            Map.entry("netdev", "systemd"),
            Map.entry("link", "systemd"),
            Map.entry("nspawn", "systemd"),
            // XDG desktop entries / KDE .directory files.
            Map.entry("desktop", "desktop"),
            Map.entry("directory", "desktop"),
            // Java .properties — its own grammar (Unicode escapes, ':' separator, continuations).
            Map.entry("properties", "properties"),
            // Server/application logs — the log viewer skins these (level highlighting, tail-follow).
            Map.entry("log", "log"),
            // Unified diffs / patches.
            Map.entry("diff", "diff"),
            Map.entry("patch", "diff"),
            // Makefiles — bare "Makefile"/"GNUmakefile" handled by ConfigFileType.
            Map.entry("mk", "makefile"),
            Map.entry("mak", "makefile"),
            Map.entry("make", "makefile"),
            // just command-runner files — bare "justfile" handled by ConfigFileType.
            Map.entry("just", "just"),
            // Protocol Buffers (brace-delimited; folds like C-family sources).
            Map.entry("proto", "proto"),
            // GraphQL schemas/queries (brace-delimited).
            Map.entry("graphql", "graphql"),
            Map.entry("gql", "graphql"),
            Map.entry("graphqls", "graphql"));

    private LanguageRegistry() {}

    /** The language name for {@code fileName} (by extension, plus a few extension-less filename rules
     *  like {@code Dockerfile}), or {@code "plaintext"} if unrecognized. */
    public static String forFileName(String fileName) {
        if (fileName == null) {
            return PLAINTEXT;
        }
        // An encrypted file is in the language of the file inside it: notes.md.gpg is Markdown.
        fileName = EncryptedNames.languageName(fileName);
        // Reduce a path to its last segment so filename rules work regardless of how the caller passes it.
        String base = fileName;
        int slash = Math.max(base.lastIndexOf('/'), base.lastIndexOf('\\'));
        if (slash >= 0) {
            base = base.substring(slash + 1);
        }
        // A name the user maps (languages.json, a grammar of theirs) wins over Editora's own mapping.
        String user = UserLanguages.languageFor(base);
        if (user != null) {
            return user;
        }
        return builtInFor(fileName, base);
    }

    /**
     * The language Editora itself gives {@code fileName} (a file name, or a path's last segment), the user's and the
     * plugins' languages left out, or null when that is plain text: what a plugin's language may not take over.
     */
    public static @org.jspecify.annotations.Nullable String builtInLanguageFor(String fileName) {
        String language = builtInFor(fileName, fileName);
        return PLAINTEXT.equals(language) ? null : language;
    }

    /** {@link #forFileName} without the user's mapping: {@code fileName} as given, {@code base} its last segment. */
    private static String builtInFor(String fileName, String base) {
        // Name/location-determined config files (Dockerfile, dotenv, ssh/git config, hosts, ...).
        String special = ConfigFileType.resolve(fileName);
        if (special != null) {
            return special;
        }
        // Rotated and extensionless logs (app.log.1, access_log, syslog): the extension is a number or absent.
        if (LogFileNames.isLog(base)) {
            return "log";
        }
        int dot = base.lastIndexOf('.');
        if (dot < 0 || dot == base.length() - 1) {
            return PLAINTEXT;
        }
        String ext = base.substring(dot + 1).toLowerCase(Locale.ROOT);
        if (isGoModule(base)) {
            return PLAINTEXT; // .mod is a DTD module, but Go's go.mod is not XML
        }
        String inner = templateInnerExtension(base);
        if (inner != null) {
            ext = inner;
        }
        return ShellFiles.isShellExtension(ext) ? "shell" : BY_EXTENSION.getOrDefault(ext, PLAINTEXT);
    }

    /**
     * For a template named after the file it renders — {@code nginx.conf.j2}, {@code config.yml.erb},
     * {@code theme.css.liquid} — the inner extension, whose language the file is (an Ansible or Chef template is not
     * HTML); null for any other name, {@code page.html.erb} and {@code view.ejs} included, and for an inner extension
     * Editora does not know. Shared with the grammar table so colours and language agree.
     */
    public static @org.jspecify.annotations.Nullable String templateInnerExtension(String baseName) {
        int dot = baseName.lastIndexOf('.');
        if (dot <= 0) {
            return null;
        }
        String ext = baseName.substring(dot + 1).toLowerCase(Locale.ROOT);
        if (!HtmlElements.isTemplateLanguage(BY_EXTENSION.get(ext))) {
            return null;
        }
        int inner = baseName.lastIndexOf('.', dot - 1);
        if (inner < 0 || inner == dot - 1) {
            return null;
        }
        String innerExt = baseName.substring(inner + 1, dot).toLowerCase(Locale.ROOT);
        if (innerExt.equals("html") || innerExt.equals("htm") || innerExt.equals("xhtml")) {
            return null;
        }
        boolean known = ShellFiles.isShellExtension(innerExt)
                || (BY_EXTENSION.containsKey(innerExt) && !HtmlElements.isTemplateLanguage(BY_EXTENSION.get(innerExt)));
        return known ? innerExt : null;
    }

    /** Whether {@code baseName} is Go's module file, whose {@code .mod} extension otherwise reads as a DTD module. */
    public static boolean isGoModule(String baseName) {
        return baseName != null && baseName.equalsIgnoreCase("go.mod");
    }

    public static String plaintext() {
        return PLAINTEXT;
    }

    /**
     * Extensions XML shares with other formats: a DTD module and a Modula-2 module ({@code .mod}), Schematron and a
     * KiCad schematic ({@code .sch}), MSBuild and Java/INI-style properties ({@code .props}, {@code .targets}),
     * XSL-FO and other {@code .fo} files. Such a file is XML only when its text says so.
     */
    private static final Set<String> SNIFFED_XML_EXTENSIONS = Set.of("mod", "sch", "props", "targets", "fo");

    /**
     * The language a buffer for {@code file}, now in {@code current}, moves to once its text starts with
     * {@code head}, or null to keep it: a file {@link #xmlBySniff} names goes between XML and plain text by
     * {@link #sniffXml}. Any other language (the user's pick, a shebang's) is kept.
     */
    public static @org.jspecify.annotations.Nullable String sniffedXmlLanguage(
            Path file, String current, Supplier<String> head) {
        Path name = file.getFileName();
        if (!(PLAINTEXT.equals(current) || "xml".equals(current)) || name == null || !xmlBySniff(name.toString())) {
            return null; // read only for these few extensions: this runs after every settled edit
        }
        String want = sniffXml(head.get());
        return want == null || want.equals(current) ? null : want;
    }

    /** Whether {@code fileName} maps to XML only by an extension other formats use too (see {@link #sniffXml}). */
    public static boolean xmlBySniff(String fileName) {
        if (fileName == null || !"xml".equals(forFileName(fileName))) {
            return false;
        }
        int dot = fileName.lastIndexOf('.');
        return dot >= 0
                && SNIFFED_XML_EXTENSIONS.contains(fileName.substring(dot + 1).toLowerCase(Locale.ROOT));
    }

    /**
     * For a file {@link #xmlBySniff} names: {@code "xml"} when the first non-blank character of {@code head} (the
     * start of its text; a byte-order mark is skipped) is {@code <}, plain text when it is anything else, and null
     * when there is nothing but blanks yet to tell by.
     */
    public static @org.jspecify.annotations.Nullable String sniffXml(CharSequence head) {
        for (int i = 0; i < head.length(); i++) {
            char c = head.charAt(i);
            if (!Character.isWhitespace(c) && c != '\uFEFF') {
                return c == '<' ? "xml" : PLAINTEXT;
            }
        }
        return null;
    }

    /** Every language name an extension maps to (not the file-name rules of {@link ConfigFileType}). */
    public static Set<String> names() {
        Set<String> names = new TreeSet<>(BY_EXTENSION.values());
        names.add("shell");
        UserLanguages.withGrammars().forEach(l -> names.add(l.id()));
        return names;
    }

    /**
     * The ids a user language may not take: every language Editora knows by an extension, by a file's name
     * ({@link ConfigFileType}) or as plain text. A user language is never among them.
     */
    public static Set<String> builtInNames() {
        Set<String> names = new TreeSet<>(BY_EXTENSION.values());
        names.add("shell");
        names.add(PLAINTEXT);
        names.add("log");
        names.addAll(ConfigFileType.LANGUAGES);
        return names;
    }

    /** Every extension mapped to a language (lower case, no dot), the shell ones included. */
    public static Set<String> extensions() {
        Set<String> all = new TreeSet<>(BY_EXTENSION.keySet());
        all.addAll(ShellFiles.EXTENSIONS);
        return all;
    }
}

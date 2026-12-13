module com.editora {
    // Null annotations, compile time only (NullAway; see docs/conventions.md).
    requires static org.jspecify;
    requires javafx.controls;
    requires javafx.fxml;
    requires org.fxmisc.richtext;
    requires org.fxmisc.flowless;
    requires org.fxmisc.undo;
    requires reactfx;
    requires atlantafx.base;
    requires com.fasterxml.jackson.databind;
    requires com.fasterxml.jackson.dataformat.toml;
    requires com.fasterxml.jackson.dataformat.yaml;
    requires org.eclipse.tm4e.core;
    // Apache Lucene's pure-Java Hunspell spell checker (analysis.common) + its store/FST (core).
    requires org.apache.lucene.analysis.common;
    requires org.apache.lucene.core;
    // Lets Lucene read JVM internals for its optimizations (silences a startup warning); jlink bundles it.
    requires jdk.management;
    requires org.commonmark;
    // SVG rasterizer for the Markdown preview's badge images (renders via AWT → java.desktop).
    requires com.github.weisj.jsvg;
    // Native FX rendering for the standalone .svg preview; the AWT path above still serves
    // Markdown badges and the PNG-bytes consumers (PDF/print/office).
    requires com.github.weisj.jsvg.javafx;
    requires jlatexmath; // pure-Java LaTeX math rendering for the Markdown preview/PDF
    requires java.desktop;
    requires com.editora.http; // the .http engine (io.github.adriandeleon:editora-http), shared with Arana
    requires java.net.http; // built-in HTTP client (the AI clients, update checks, ...)
    requires jdk.httpserver; // built-in HttpServer for the HTML Live Preview (com.editora.web), loopback only
    requires java.xml; // JDK DOM parser for pom.xml discovery (com.editora.maven) — no third-party XML dependency
    // Apache PDFBox: PDF export. An automatic module (Automatic-Module-Name only) — moditect injects a
    // real descriptor for the jlink dist build (pdfbox + pdfbox-io + fontbox + commons-logging).
    requires org.apache.pdfbox;
    requires org.apache.fontbox; // system fallback fonts from .ttc collections (com.editora.pdf.PdfGlyphs)
    // Apache POI XWPF: Markdown preview → MS Word (.docx) export (com.editora.office). Automatic modules
    // (poi-ooxml + poi); moditect injects real descriptors for the jlink dist build (poi/xmlbeans/commons*).
    requires org.apache.poi.ooxml;
    requires org.apache.poi.poi;
    requires org.commonmark.ext.gfm.tables;
    requires org.commonmark.ext.gfm.strikethrough;
    requires org.commonmark.ext.task.list.items;
    requires org.commonmark.ext.autolink;
    requires org.commonmark.ext.front.matter; // YAML front matter
    requires org.commonmark.ext.footnotes;
    requires org.commonmark.ext.heading.anchor; // heading id generation for HTML export
    requires org.commonmark.ext.ins; // ++underline++
    requires java.logging;
    // Date and number formats for every UI language: java.base carries English alone, so without this a packaged
    // (jlink) build wrote "2026 Dec 8" in German, Russian or Chinese. The dist build keeps only the UI languages'
    // locales (--include-locales in pom.xml), which LocaleDataInImageTest holds to Messages.available().
    requires jdk.localedata;
    // Exports nothing: required so jlink always links the extended charsets (ISO-2022-JP, windows-1255…1258,
    // MacRoman, …) that Reopen / Save with Encoding offer — java.base alone has a smaller set that differs per OS.
    requires jdk.charsets;
    // Language Server Protocol client (LSP4J) + its JSON-RPC transport. Automatic modules
    // (filename-derived names) — moditect injects real descriptors for the jlink dist build.
    requires org.eclipse.lsp4j;
    requires org.eclipse.lsp4j.jsonrpc;
    // Debug Adapter Protocol client (LSP4J DAP). Automatic module, moditect-patched like lsp4j above.
    requires org.eclipse.lsp4j.debug;
    // JDI, the JDK's debugger API: Editora's JVM debug adapter (com.editora.dap.jvm) attaches to the program.
    requires jdk.jdi;
    // TCP keepalive timings for a remote debug attach (com.editora.dap.DapClient#keepAlive); jlink bundles it.
    requires jdk.net;
    // Gson (already a transitive module via jsonrpc) — the DAP layer parses jdtls's untyped
    // workspace/executeCommand results, which lsp4j hands back as gson JsonElements.
    requires com.google.gson;
    // java-diff-utils: Myers line diff + unified-diff generation for the diff viewer (com.editora.diff).
    // Automatic module — moditect injects a real descriptor for the jlink dist build.
    requires io.github.javadiffutils;
    // Apache MINA SSHD: SFTP client + nio FileSystemProvider for remote (SFTP) file access
    // (com.editora.vfs). The combined sshd-osgi bundle (org.apache.sshd.osgi) avoids the
    // sshd-common/sshd-core split-package conflict; sshd-sftp adds the SFTP FileSystemProvider.
    // Automatic modules — moditect injects descriptors for the jlink dist build.
    requires org.apache.sshd.osgi;
    requires org.apache.sshd.sftp;
    // Bouncy Castle, for MINA SSHD's ed25519 (keys and host keys). Editora does not use it itself; required
    // here so the module is resolved at run time — MINA only reaches it by name.
    requires org.bouncycastle.provider;
    // Integrated terminal (ADR 0014): JediTerm core emulates VT/xterm, pty4j opens the pseudo-terminal. Both are
    // automatic modules written in Kotlin that log through slf4j. An automatic module reads every module in the
    // graph but pulls none into it, so kotlin.stdlib and org.slf4j are required here by name; without them the
    // build is clean and the first emulator call fails with NoClassDefFoundError (`editora --check-terminal`).
    requires jediterm.core;
    requires pty4j;
    requires kotlin.stdlib;
    requires org.slf4j;
    // ...and SLF4J's java.util.logging provider, found by ServiceLoader; required by name so the module is in the
    // jlinked image (jlink links what is required, not what provides a service). Without it SLF4J logs nothing.
    requires org.slf4j.jul;
    // macOS has no /proc, so reading a local shell's working directory means proc_pidinfo through JNA
    // (terminal/ProcessCwd). JNA is on the path for pty4j, but arriving through another module does not make it
    // readable by this one.
    requires com.sun.jna;

    // The keychain bindings (secrets/) pass JNA Structures, which JNA reads and writes by reflection.
    opens com.editora.secrets to
            com.sun.jna;
    // The Recycle Bin binding (io/WindowsRecycleBin) passes a JNA Structure too; Jackson reads and writes the
    // FileIdentity records kept in the session and the per-project stores.
    opens com.editora.io to
            com.sun.jna,
            com.fasterxml.jackson.databind;
    opens com.editora to
            javafx.fxml;
    opens com.editora.ui to
            javafx.fxml;
    opens com.editora.config to
            com.fasterxml.jackson.databind;
    opens com.editora.vfs to
            com.fasterxml.jackson.databind; // RemoteConnection record in connections.json
    opens com.editora.todo to
            com.fasterxml.jackson.databind; // TodoPattern POJO in settings.json (todoPatterns array)
    opens com.editora.externaltool to
            com.fasterxml.jackson.databind; // ExternalTool POJO in settings.json (externalTools array)
    opens com.editora.macro to
            com.fasterxml.jackson.databind; // Macro/MacroStep records and the MacroStore in macros.json
    opens com.editora.history to
            com.fasterxml.jackson.databind; // HistoryRevision records in Local History's index.json
    opens com.editora.snippet to
            com.fasterxml.jackson.databind; // UserSnippetFile/SnippetJson POJOs in snippets/<lang>.json
    // Jackson reflects on the plugin manifest DTO (PluginManifest); the public plugin API also lives here.
    opens com.editora.plugin to
            com.fasterxml.jackson.databind;
    // tm4e (a separate module) reads these grammar resources via Class.getResourceAsStream;
    // without opening the package, JPMS encapsulates the .tmLanguage.json files and grammar
    // loading silently fails, falling back to the legacy regex highlighter.
    opens com.editora.grammars to
            org.eclipse.tm4e.core;
    // LSP4J dispatches notifications/requests to our LanguageClient via reflection, and Gson (used by
    // jsonrpc) reflectively reads our custom @JsonNotification param DTO (language/status →
    // LanguageStatus). Gson runs in the unnamed module on the classpath under `mvn javafx:run` (and as
    // com.google.gson under jlink), so this must be an UNQUALIFIED opens — a qualified opens to
    // org.eclipse.lsp4j.jsonrpc alone leaves Gson unable to set the DTO fields accessible.
    opens com.editora.lsp;
    // Same as com.editora.lsp: the DAP client (com.editora.dap) receives events via reflection and Gson
    // reflectively reads the DAP DTOs — UNQUALIFIED opens for the unnamed-module Gson under javafx:run.
    opens com.editora.dap;
    // Editora's own JVM debug adapter (Groovy, and the other JVM languages java-debug cannot map): lsp4j's DAP
    // server endpoint reaches it by reflection, and it drives the debugged JVM through JDI.
    opens com.editora.dap.jvm;

    exports com.editora;
    exports com.editora.command;
    exports com.editora.config;
    exports com.editora.editor;
    exports com.editora.ui;
    // The plugin API (Plugin, PluginContext, ActiveEditor, ToolWindowSide) — implemented by plugin jars.
    exports com.editora.plugin;

    // The ADE window: ui opens it through this service, so ui never names com.editora.ade (a package cycle, and a
    // class an IDE-only launch would load). Also listed in META-INF/services for a class-path launch;
    // AdeWindowOpenerTest.
    uses com.editora.ui.AdeWindowOpener;

    provides com.editora.ui.AdeWindowOpener with
            com.editora.ade.AdeOpener;
}

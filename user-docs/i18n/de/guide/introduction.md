---
title: Einführung
description: "Was Editora ist und wie die Dokumentation aufgebaut ist."
source: 58cd23009fde
---

**Editora** ist ein schneller, tastaturgesteuerter, plattformübergreifender Texteditor für Programmierer.
Jede Aktion ist ein registrierter Befehl, erreichbar über die Tastenbelegung Ihrer Wahl
(Emacs, CUA, Sublime Text, VS Code oder IntelliJ IDEA) oder über eine unscharfe Befehlspalette.
Editora ist kostenlos und quelloffen unter der MIT-Lizenz.

Es läuft unter macOS, Windows und Linux, bringt in den nativen Installationsprogrammen
eine eigene Java-Laufzeitumgebung mit und hält alles lokal: keine Konten, keine Telemetrie, keine
Analyseaufrufe.

Editora wird mit Claude Code geschrieben, unter Leitplanken, die der Build durchsetzt (Null-Prüfungen
als Build-Fehler, Architekturregeln als Tests, ein Regressionstest für jede Korrektur): Wie das geht,
steht mit den Zahlen in der [README](https://github.com/adriandeleon/Editora#how-its-built).

![Das Editora-Fenster: Menüleiste und Symbolleiste, zwei Java-Tabs mit ChordFormat.java im Editor, rechts das Strukturpanel mit den Feldern und Methoden der Klasse, unten die Leiste der Werkzeugfenster und die Statusleiste mit Branch, Cursorposition, Sprache, Einrückung und Kodierung](/screenshots/docs/main-window.png "Das Hauptfenster: der Editor in der Mitte, Werkzeugfenster an den Seiten und unten, darunter die Statusleiste.")

## Hier beginnen

- **[Erste Schritte](/docs/getting-started)**: Editora installieren und die
  Handvoll Tasten lernen, mit denen es sich schnell anfühlt.
- **[Konfiguration](/docs/configuration)**: der Konfigurationsordner, `settings.json`
  und wie Einstellungen und Sitzungszustand gespeichert werden.
- **[Tastenbelegungen & Tastenkürzel](/docs/keymaps)**: die Tastenbelegung wechseln oder alles neu belegen.

## Nach Bereich

Diese Liste folgt den Gruppen in der Seitenleiste.

Erste Schritte:

- **[Erste Schritte](/docs/getting-started)**, **[Tastenbelegungen &
  Tastenkürzel](/docs/keymaps)** und **[Konfiguration](/docs/configuration)**,
  oben unter *Hier beginnen* aufgeführt.

Bearbeiten:

- **[Bearbeiten](/docs/editing)**: mehrere Cursor, automatisches Einrücken, Klammern,
  Kommentare und die kleinen Textoperationen.
- **[Snippets & Vorlagen](/docs/snippets-templates)**: Standardtext einfügen und
  neue Dateien anlegen.
- **[Markdown, Mermaid & Vorschau](/docs/markdown)**: die Live-Vorschau, die
  Formatleiste, Mermaid und der Export als PDF.
- **[EditorConfig](/docs/editorconfig)**: die `.editorconfig` eines Projekts beachten.
- **[Tastaturmakros](/docs/macros)**: Bearbeitungen aufzeichnen und wiedergeben.
- **[Rückgängig-Verlauf](/docs/undo-history)**: zu jedem kürzlichen Prüfpunkt zurückspringen
  und ungespeicherte Bearbeitungen nach einem Absturz wiederherstellen.
- **[Diagramme als Code](/docs/diagrams)**: Vorschau und Export für DOT und PlantUML.
- **[Intelligente Dateivorschauen](/docs/previews)**: JSON/YAML/TOML/XML-Bäume, OpenAPI-Dokumentation
  und dekodierte Konfigurationsdateien.

Code-Intelligenz:

- **[Hervorhebung, Vervollständigung & Rechtschreibung](/docs/languages)**: Grammatiken, unterstützte
  Sprachen und Autovervollständigung.
- **[Sprachserver (LSP)](/docs/lsp)**: Definitionen, Referenzen, Diagnosen
  und Vervollständigung.

Navigation:

- **[Navigation & Suche](/docs/navigation)**: Sprungauswahl, Suchen und
  projektweite Suche.
- **[Code-Navigation](/docs/code-navigation)**: zu Symbol springen, Definition einsehen,
  Sticky Scroll und verwandte Dateien.

Ausführen & Debuggen:

- **[Programme ausführen](/docs/run-debug)**: Dateien, die Hauptklasse eines Projekts
  und gespeicherte Ausführungskonfigurationen ausführen, lokal, auf einem entfernten Host oder in einem Container.
- **[Debuggen](/docs/debugging)**: Haltepunkte, schrittweise Ausführung, Werte, Überwachungsausdrücke und
  Threads in jeder Sprache mit einem Debug-Adapter, von Java, Python und
  JavaScript bis Go, Rust, C und C++, C#, Ruby, PHP, Dart, Lua, Elixir, Bash
  und PowerShell.
- **[Build-Werkzeuge](/docs/build-tools)**: Maven, npm, Cargo, Go und Gradle.
- **[HTTP-Client](/docs/http-client)**: Anfragen aus `.http`-Dateien senden.
- **[Deployments](/docs/deployments)**: ein Projekt hier behalten und es auf einem
  SSH-Host ausführen oder debuggen.

Sprachen:

- Was nur eine Sprache betrifft (ihr Sprachserver, wie sie ausgeführt wird, wie sie
  debuggt wird, ihre Test-Frameworks), steht auf einer eigenen Seite, etwa [Java](/docs/java),
  [Python](/docs/python), [JavaScript &
  TypeScript](/docs/javascript-typescript), [Go](/docs/go) und
  [Rust](/docs/rust).
- **[HTML](/docs/html)**: Tags bearbeiten, Links, Markup-Prüfungen, der HTML-Sprachserver
  und eine Live-Vorschau in Ihrem Browser.
- **[CSS & JSON](/docs/html-css-json)**: die Sprachserver für CSS und JSON.
- **[Typst](/docs/typst)**: Live-Vorschau und Export für `.typ`-Dateien.

Versionskontrolle:

- **[Git](/docs/git)**: die eingebaute Git-Integration.
- **[Diff & Merge](/docs/diff-merge)**: der Diff-Viewer und der Merge-Resolver.
- **[GitHub](/docs/github)**: Pull Requests, Reviews und CI-Logs über die
  `gh`-CLI.

Arbeitsbereich:

- **[Projekte, Fenster & Dateien](/docs/workspace)**: Arbeitsbereiche, Tabs, Editorgruppen,
  Fokusmodi und Local History.
- **[Project Map](/docs/project-map)**: das Projekt als Spalten aus Ordnern,
  Dateien und Symbolen, mit Codekarten, die Sie nebeneinander öffnen können.
- **[Lesezeichen & Notizen](/docs/bookmarks-notes)**: Zeilen markieren und Code kommentieren.
- **[Entfernte Dateien (SFTP)](/docs/remote)**: über SSH bearbeiten und Git, Builds,
  Sprachserver und Debugger auf dem Host ausführen.
- **[TODO-Hervorhebung](/docs/todo)**: TODO/FIXME-Muster hervorheben und auflisten.

Werkzeuge:

- **[Terminal](/docs/terminal)**: Shells in einem Werkzeugfenster, im Design des Editors.
- **[Server-Log-Viewer](/docs/log-viewer)**: Hervorhebung nach Schweregrad, Mitverfolgen und Filtern für `.log`-Dateien.
- **[CSV & TSV](/docs/csv)**: Regenbogenspalten und ein bearbeitbares Raster für Datendateien.
- **[Drucken & PDF-Export](/docs/print-pdf)**: eine Datei, eine Auswahl, eine Vorschau
  oder eine Tabelle drucken oder exportieren, mit Druckvorschau und Seiteneinstellungen.
- **[Verschlüsselte Dateien](/docs/encrypted-files)**: mit GnuPG verschlüsselte Dateien als
  Text öffnen und speichern sowie signieren und prüfen.

Anpassung:

- **[Designs & Schriften](/docs/themes-fonts)**: Erscheinungsbild und Zoom.
- **[Einstellungen synchronisieren](/docs/settings-sync)**: dieselben Snippets, Abkürzungen,
  Vorlagen, dasselbe Wörterbuch und dieselben Tastenkürzel auf jedem Computer.
- **[Externe Werkzeuge](/docs/external-tools)**: Ihre eigenen CLI-Befehle ausführen.

Integrationen:

- **[KI-Unterstützung](/docs/ai)**: KI-Aktionen und ein eingebetteter Coding-Agent.
- **[ADE](/docs/ade)** (Alpha): ein Fenster, in dem Agent-Sitzungen nebeneinander laufen,
  jede in einem eigenen Worktree.
- **[MCP-Server](/docs/mcp)**: einen LLM-Agenten den Editor beobachten und steuern lassen.
- **[Plug-ins](/docs/plugins)**: Erweiterungen installieren und schreiben.

Hilfe:

- **[FAQ](/docs/faq)**, **[Fehlerbehebung](/docs/troubleshooting)**,
  **[Doctor](/docs/doctor)** (der Statusbericht über die Werkzeuge, die Editora nutzt) und
  **[Kommandozeile](/docs/cli)**.

Über:

- **[Pauta-Konformität](/docs/pauta)**: die Ausgabe von Pauta, den Richtlinien,
  denen Editoras App-Familie folgt, wie vollständig Editora sie erfüllt, und jede Regel,
  die es nicht wie geschrieben erfüllt.

## Diese Anleitung in Editora

**Hilfe ▸ Dokumentation** (`help.documentation`) öffnet diese Anleitung in Ihrem
Browser aus der Kopie, die mit Editora ausgeliefert wird: dieselben Seiten wie auf der Website,
mit ihren Bildern, der Suche und der Seite jedes Befehls, für die Version, die Sie
verwenden, und ohne Netzwerkverbindung. Die Seite eines Befehls aus der
Befehlspalette (die Hilfetaste, die ihre Fußzeile nennt, auf dem ausgewählten Befehl), die
Links *Hilfe zu* in den Einstellungen und die Pauta-Konformität öffnen sie ebenfalls. Links auf Seiten, die sie
nicht enthält, etwa die News, führen zur Website. **Hilfe ▸
Online-Dokumentation** (`help.onlineDocumentation`) öffnet stattdessen die Kopie der Website für Ihre
Version. Ein Build ohne Kopie, etwa einer, der aus dem Quellcode
ohne die Website daneben gebaut wurde, öffnet für beides die Website.

## Referenz

- **[Befehle](/commands)**: jeder Befehl, nach Bereich gruppiert.
- **[Tastenkürzel](/keybindings)**: die Standard-Tastenbelegung Emacs und die vier anderen.

Editora wird öffentlich entwickelt. Quellcode, Issues und Changelog finden Sie auf
[GitHub](https://github.com/adriandeleon/Editora).

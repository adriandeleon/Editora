---
title: Dart
description: "Dart und Flutter: Code-Intelligenz vom Analyse-Server von Dart, Datei ausführen, Tests und Debuggen mit dem eigenen Debugger des SDK."
source: 204f9d1a622f
---

Editora kennt Dart: Syntaxfärbung, Kommentare, Einrückung und Faltung, das
Fenster Struktur und Zu Symbol springen, Snippets, eine Vorlage für Neue Datei und sein Dateisymbol.
Der Rest kommt vom Dart-SDK oder dem in Flutter enthaltenen: Installieren Sie
eines davon und legen Sie `dart` (und `flutter`, für Flutter-Apps) in Ihren `PATH`.

Eine Datei gehört zum **Paket** im nächstgelegenen Ordner über ihr mit einer
`pubspec.yaml`. Ein Paket, dessen `pubspec.yaml` vom SDK von Flutter abhängt, ist eine
**Flutter-App**; eines, das nur `flutter_test` unter seinen Entwicklungsabhängigkeiten nennt,
ist keine.

## Sprachserver

<a id="code-intelligence"></a>Der eigene Analyse-Server von Dart (`dart language-server`) ist der
[Sprachserver](/docs/lsp) von Dart: Fehler und Warnungen, Vervollständigung, Navigation,
Umbenennen und Formatierung. Seine Karte ist **Dart** unter **Einstellungen → LSP**;
ein leerer Befehl startet das `dart` in Ihrem `PATH`.

Eine `analysis_options.yaml` kann Analyzer-Plugins nennen, die der Server ausführt, daher
wartet der Server in einem Ordner, dem Sie nicht [vertraut](/docs/trusted-folders) haben,
solange der Ordner eine solche Datei hat
(siehe [Server, die den Build eines Projekts laden](/docs/lsp#servers-that-load-a-projects-build)).

## Ausführen

Eine Dart-Datei mit einem `main` auf oberster Ebene hat ein ▶ in dieser Zeile. **Datei ausführen**
(`file.run`: `C-c r` in der Emacs-Tastaturbelegung, Ctrl+Shift+B (⌘⇧B unter macOS) in VS Code) führt sie aus:

- ein reines Dart-Programm mit `dart run`, im Ordner seines Pakets (oder im
  eigenen Ordner der Datei außerhalb eines Pakets);
- eine Datei einer Flutter-App mit `flutter run -t`, im Ordner der App, auf dem Desktop
  dieses Computers (`linux`, `macos` oder `windows`) oder auf dem Gerät, das
  unter **Flutter-Gerät** auf der Dart-Karte unter **Einstellungen → Debuggen** genannt ist: eine
  Geräte-ID, wie `flutter devices` sie auflistet, etwa `chrome` oder ein Emulator.

Die mit **Datei: Mit Argumenten ausführen…** gesetzten Argumente gehen an das Programm. Dart-Ausführungskonfigurationen
werden auf dieselbe Weise ausgeführt und debuggt.

![bin/shelf_sample.dart im Editor mit einer Ausführungsmarkierung neben main, das Fenster Struktur mit main und das Fenster Ausführen mit den Zeilen für Summe und Nachbestellung des Programms und Process finished with exit code 0](/screenshots/docs/lang-dart.png "Datei ausführen auf einem Dart-Programm.")

## Tests

Eine Testdatei (`_test.dart`) läuft unter `dart test` oder in einem Flutter-Paket unter `flutter test`,
und ihre Ergebnisse gehen in [Testergebnisse](/docs/test-runner).
**Test an Cursorposition ausführen** (`test.runAtCaret`) führt nur den `test`, `testWidgets`
oder `group` aus, in dem der Cursor steht (`--plain-name`); außerhalb davon jeden Test der
Datei.

## Debuggen

**Debuggen: Starten / Fortsetzen** (`debug.start`: `C-c C-d d` in der Emacs-Tastaturbelegung,
F5 in den Tastaturbelegungen VS Code, CUA und Sublime Text, Shift+F9 (⌃D unter macOS) in der Tastaturbelegung IntelliJ IDEA) oder **Datei debuggen** debuggt eine
Dart-Datei mit dem eigenen Debugger des SDK: `dart debug_adapter` für ein Dart-Programm,
`flutter debug_adapter` für eine Datei einer Flutter-App, auf demselben Gerät wie Datei
ausführen.

- **Haltepunkte**, mit Bedingungen, und Logpoints.
- **Schrittweise Ausführung**, die **Aufrufliste**, **Variablen**, Überwachungen und Hovers.
- **Ausnahmen**: Das Programm hält bei einer nicht abgefangenen Ausnahme an, wie in VS Code;
  in der Liste Haltepunkte hält **Alle Ausnahmen** bei jeder geworfenen Ausnahme an.
- Halte bleiben in Ihrem eigenen Code: Die Bibliotheken des SDK und anderer Pakete werden
  übersprungen.

**Test an Cursorposition debuggen** in einer `_test.dart`-Datei debuggt den `test`, `testWidgets`
oder `group`, in dem der Cursor steht, allein, mit dem Test-Runner von Dart (oder Flutter);
außerhalb davon jeden Test der Datei.

## Installieren

Das Dart-SDK oder das von Flutter bringt den Sprachserver und den Debugger mit: Legen Sie
`dart` (und `flutter`) in Ihren `PATH` oder setzen Sie ihre Pfade. Die Dart-Karte unter
**Einstellungen → Debuggen**, **Dart und Flutter (dart debug_adapter)**, hat die Felder
**Pfad zu dart** und **Pfad zu flutter** (leer: das in Ihrem `PATH`),
**Flutter-Gerät** und **Dart- und Flutter-Debuggen aktivieren**. Weder sie noch
die Dart-Karte unter Einstellungen → LSP hat eine Schaltfläche Installieren.
[Doctor](/docs/doctor) hat Zeilen für `dart` und
`flutter`.

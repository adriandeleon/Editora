---
title: Dart
description: "Dart en Flutter: code-intelligentie van de analysis server van Dart, Bestand uitvoeren, tests, en debuggen op de eigen debugger van de SDK."
source: 204f9d1a622f
---

Editora kent Dart: syntaxiskleuring, commentaar, inspringen en samenvouwen, het
paneel Structuur en Ga naar symbool, fragmenten, een sjabloon voor Nieuw bestand en een eigen
bestandspictogram. De rest komt van de Dart SDK, of die in Flutter: installeer
een van beide en zet `dart` (en `flutter`, voor Flutter-apps) op je `PATH`.

Een bestand hoort bij het **package** in de dichtstbijzijnde map erboven met een
`pubspec.yaml`. Een package waarvan de `pubspec.yaml` afhangt van de SDK van Flutter, is een
**Flutter-app**; een package dat alleen `flutter_test` noemt bij zijn dev-dependencies,
is dat niet.

## Taalserver

<a id="code-intelligence"></a>De eigen analysis server van Dart (`dart language-server`) is de
[taalserver](/docs/lsp) van Dart: fouten en waarschuwingen, aanvulling, navigatie,
hernoemen en opmaak. De kaart ervan is **Dart** op **Instellingen → LSP**;
een lege opdracht voert de `dart` op je `PATH` uit.

Een `analysis_options.yaml` kan analyzer-plug-ins noemen, die de server uitvoert, dus
in een map die je niet hebt [vertrouwd](/docs/trusted-folders) wacht de server
zolang de map er een heeft
(zie [Servers die de build van een project laden](/docs/lsp#servers-that-load-a-projects-build)).

## Uitvoeren

Een Dart-bestand met een `main` op het hoogste niveau heeft een ▶ op die regel. **Bestand uitvoeren**
(`file.run`: `C-c r` in het Emacs-sneltoetsenschema, Ctrl+Shift+B (⌘⇧B op macOS) in VS Code) voert het uit:

- een gewoon Dart-programma met `dart run`, in de map van zijn package (of de eigen map
  van het bestand buiten een package);
- een bestand van een Flutter-app met `flutter run -t`, in de map van de app, op de desktop
  van deze computer (`linux`, `macos` of `windows`), of op het apparaat dat is opgegeven
  in **Flutter-apparaat** op de Dart-kaart van **Instellingen → Debugging**: een apparaat-id
  zoals `flutter devices` het toont, zoals `chrome` of een emulator.

De argumenten die zijn ingesteld met **Bestand: Uitvoeren met argumenten…** gaan naar het programma.
Dart-uitvoerconfiguraties worden op dezelfde manier uitgevoerd en gedebugd.

![bin/shelf_sample.dart in de editor met een uitvoermarkering naast main, het paneel Structuur met main, en het paneel Uitvoeren met de totaal- en restock-regels van het programma en Process finished with exit code 0](/screenshots/docs/lang-dart.png "Bestand uitvoeren op een Dart-programma.")

## Tests

Een testbestand (`_test.dart`) draait onder `dart test`, of `flutter test` in een
Flutter-package, en de resultaten gaan naar [Testresultaten](/docs/test-runner).
**Test bij cursor uitvoeren** (`test.runAtCaret`) voert alleen de `test`, `testWidgets`
of `group` uit waarin de cursor staat (`--plain-name`); daarbuiten elke test van het
bestand.

## Debuggen

**Debuggen: Starten / Hervatten** (`debug.start`: `C-c C-d d` in het Emacs-sneltoetsenschema,
F5 in de sneltoetsenschema's van VS Code, CUA en Sublime Text, Shift+F9 (⌃D op macOS) in het sneltoetsenschema van IntelliJ IDEA) of **Bestand debuggen** debugt een
Dart-bestand op de eigen debugger van de SDK: `dart debug_adapter` voor een Dart-programma,
`flutter debug_adapter` voor een bestand van een Flutter-app, op hetzelfde apparaat als Bestand
uitvoeren.

- **Breakpoints**, met voorwaarden, en logpoints.
- **Stappen**, de **aanroepstack**, **Variabelen**, watches en hovers.
- **Uitzonderingen**: het programma stopt bij een niet-opgevangen uitzondering, zoals in VS Code;
  in de lijst Breakpoints stopt **Alle uitzonderingen** bij elke gegooide uitzondering.
- Stops blijven in je eigen code: over de bibliotheken van de SDK en van andere packages wordt
  heen gestapt.

**Test bij cursor debuggen** in een `_test.dart`-bestand debugt de `test`, `testWidgets`
of `group` waarin de cursor staat, alleen, op de testrunner van Dart (of Flutter);
daarbuiten elke test van het bestand.

## Installeren

De Dart SDK, of die van Flutter, brengt de taalserver en de debugger mee: zet
`dart` (en `flutter`) op je `PATH`, of stel hun paden in. De Dart-kaart van
**Instellingen → Debugging**, **Dart en Flutter (dart debug_adapter)**, heeft de velden
**Pad van dart** en **Pad van flutter** (leeg: die op je `PATH`),
**Flutter-apparaat**, en **Dart- en Flutter-debugging inschakelen**. Noch deze kaart noch
de Dart-kaart van Instellingen → LSP heeft een knop Installeren.
[Doctor](/docs/doctor) heeft rijen voor `dart` en
`flutter`.

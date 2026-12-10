---
title: Code mit einem Server ändern
description: "Code-Aktionen, Schnellkorrekturen, Umbenennen mit Vorschau, Java-Refactorings, Formatierung sowie die Faltbereiche und Auswahlbereiche des Servers."
source: b0415fdb00d6
---

Was ein [Sprachserver](/docs/lsp) zum Ändern von Code beiträgt.

## Den Code ändern

| Funktion | Befehl | Emacs-Taste | Andere Tastenbelegungen |
| --- | --- | --- | --- |
| Code-Aktionen / Schnellkorrekturen | `lsp.codeActions` | `C-c l a` | CUA, Sublime Text, VS Code: Ctrl+.; IntelliJ: Alt+Enter, Ctrl+. |
| Generieren (Java) | `lsp.generate` | `C-c l g` | IntelliJ: Alt+Insert |
| Refactoring hier (Java) | `lsp.refactorThis` | `C-c l t` | IntelliJ: Ctrl+Alt+Shift+T |
| Letztes Refactoring rückgängig | `lsp.undoRefactoring` | `C-c l u` | — |
| Symbol umbenennen | `lsp.rename` | `C-c l r` | CUA, Sublime Text, VS Code: F2; IntelliJ: Shift+F6 |
| Dokument formatieren (oder die Auswahl) | `lsp.formatDocument` | `C-c l f` | CUA, Sublime Text, VS Code: Alt+Shift+F; IntelliJ: Ctrl+Alt+L |
| Importe organisieren | `lsp.organizeImports` | `C-c l o` | VS Code: Alt+Shift+O; IntelliJ: Ctrl+Alt+O |
| Datei bereinigen (Java) | `lsp.cleanUp` | (Palette) | — |
| Typgerechte Vervollständigung (Java) | `lsp.smartTypeCompletion` | (Palette) | IntelliJ: Ctrl+Shift+Space |
| Vollqualifizierten Namen kopieren | `lsp.copyQualifiedName` | (Palette) | IntelliJ: Ctrl+Alt+Shift+C |
| Projektkonfiguration neu laden | `lsp.reloadProject` | (Palette) | — |
| Beim Tippen neu einrücken | `view.toggleOnTypeFormatting` | (Palette) | — |
| Importe für eingefügtes Java ergänzen | `view.togglePasteImports` | (Palette) | — |
| Intelligente Semikolon-Platzierung | `view.toggleSmartSemicolon` | (Palette) | — |

**Code-Aktionen** fragen den Server, was er am Cursor oder an der Auswahl tun kann: Schnellkorrekturen
für die Diagnosen dort, Hilfen sowie Extrahieren- und Inline-Refactorings.
Die Liste **öffnet sich am Cursor**, wo Sie hinschauen, mit den Korrekturen zuerst,
dann Hilfen, Refactorings und Quellaktionen; jede Zeile ist in Worten als **Korrektur**,
**Hilfe**, **Refactoring** oder **Generieren** gekennzeichnet, und ein Titel, den der Server doppelt anbietet, wird
einmal aufgeführt. Die Korrekturen für das Problem einer Zeile werden von überall in dieser Zeile angeboten, nicht
nur auf der Wellenlinie. Tippen schränkt die Liste auf Titel ein, die das Getippte enthalten
(Backspace erweitert sie wieder), statt den Code dahinter zu bearbeiten; die Pfeiltasten oder
`C-n` / `C-p` bewegen, Enter wendet an, Escape oder `C-g` schließt. Jede Form von Aktion wird unterstützt, auch ein serverseitiger Befehl, dessen
Änderungen
über `workspace/applyEdit` zurückkommen. Eine Änderung an der geöffneten Datei ist ein Rückgängig-Schritt;
eine, die andere Dateien ändert, wird als ein
[Refactoring](/docs/java#java-refactorings-that-ask-a-question) angewendet und gespeichert und gemeinsam rückgängig gemacht. `Ctrl-.` / `Cmd-.` ist in den Tastenbelegungen VS Code, CUA, Sublime und IntelliJ
belegt und `C-c l a` in der Emacs-Tastenbelegung; der Befehl steht in jeder Tastenbelegung in der Palette und
im Kontextmenü.

**Importe organisieren** arbeitet so, wie es der Server der Datei tut: mit der eigenen
Anfrage von jdtls, dem Befehl zum Organisieren der Importe von Pyright oder der Code-Aktion des Servers zum
Organisieren der Importe. Hat der Server nichts davon, sagt die Statusleiste das. In einer
Python-Datei verwendet **Dokument formatieren** Ruff oder Black; siehe
[Python formatieren](/docs/python#formatting-python). Pyright bietet keine eigenen
Schnellkorrekturen, daher ergänzt Editora in einer Python-Datei **importieren**, **Unbenutzten Import entfernen** und
**in dieser Zeile ignorieren**; siehe [Python-Schnellkorrekturen](/docs/python#python-quick-fixes).

Eine Änderung über mehrere Dateien wird **vollständig oder gar nicht** angewendet. Eine Aktion, die
einen Ordner löschen oder eine vorhandene Datei ersetzen würde, fragt zuerst und nennt die Pfade, und
alles, was eine Änderung löscht oder ersetzt, wird vorher in den
[lokalen Verlauf](/docs/local-history) kopiert (Textdateien
bis 5 MB, solange der lokale Verlauf eingeschaltet ist). Wird Editora
mitten in einer Änderung unterbrochen, die Dateien verschiebt oder löscht, bietet beim nächsten
Öffnen des Projekts ein Dialog **Unterbrochenes Refactoring** an, die
Dateien zurückzulegen.

![Shelf.java mit dem Cursor auf einer Zeile mit falschem Typ und der am Cursor geöffneten Liste der Code-Aktionen: zwei Korrektur-Zeilen, Change type of label to double und Change type of total to String, dann eine Hilfe-Zeile, Add final modifier for label, jede in Worten gekennzeichnet](/screenshots/docs/lsp-code-actions.png "Code-Aktionen öffnen sich am Cursor: zuerst Korrekturen, dann Hilfen und Refactorings.")

Die **Java-Codegenerierung** hat eine eigene Liste, **Generieren…** (`lsp.generate`,
Alt+Insert in der IntelliJ-Tastenbelegung): **Generate toString()**, **Generate
hashCode() and equals()**, **Generate Constructors**, **Generate Getters and
Setters**, **Generate Delegate Methods** und **Methoden überschreiben/implementieren**
(`lsp.overrideMethods`, Ctrl+O in der IntelliJ-Tastenbelegung). Für Java werden sie in der
Liste der Schnellkorrekturen nicht wiederholt. Jeder Eintrag öffnet eine Liste mit Kontrollkästchen, in der Sie wählen, welche
Felder oder Methoden aufgenommen werden, mit Leertaste zum Umschalten und Enter zum Generieren;
hashCode() and equals() beginnt mit allen Feldern angehakt, und Enter ohne
Haken sagt das. Delegate Methods fragt zuerst nach dem Feld, an das delegiert wird, und
listet dann die Methoden dieses Felds. Der Server bietet diese nur an, wenn der Editor
erklärt, dass er die Auswahl steuern kann, und Editora tut das.

![Die Liste Generieren… über Shelf.java: Generate Getters, Generate Constructors…, Generate hashCode() and equals()…, Generate toString()…, Override/Implement Methods… und Generate Delegate Methods…, jeweils als Generieren gekennzeichnet](/screenshots/docs/lsp-generate.png "Generieren… auf einer Java-Klasse.")

**Refactorings haben eigene Befehle**, im Untermenü **Code ▸ Refactoring**
und in der Palette: **Refactoring hier…** (`lsp.refactorThis`) listet die am
Cursor verfügbaren auf, und **Variable extrahieren**, **Konstante extrahieren**, **Feld extrahieren**,
**Methode extrahieren**, **Parameter einführen**, **Inline**, **Verschieben…** und **Signatur
ändern…** (`lsp.extractVariable`, `lsp.extractConstant`, `lsp.extractField`,
`lsp.extractMethod`, `lsp.introduceParameter`, `lsp.inline`, `lsp.move`,
`lsp.changeSignature`) führen jeweils das aus, das jdtls dort anbietet.

Die Extrahieren-Refactorings funktionieren **an einem bloßen Cursor**: Ist nichts ausgewählt, fragt Editora
den Server, welche Ausdrücke dort stehen, und lässt Sie einen wählen, wenn es
mehrere sind. Extract to Field und Convert Local to Field fragen, wo das
Feld initialisiert werden soll, wenn es eine Wahl gibt. Nach einer Extraktion **öffnet sich Umbenennen auf dem Namen, den der
Server gewählt hat** (`d`, `getTotal`), sodass Sie ihn gleich benennen können.

Java hat drei weitere Refactorings, die zuerst eine Frage stellen (Verschieben, Interface
extrahieren und Signatur ändern): siehe
[Java-Refactorings, die eine Frage stellen](/docs/java#java-refactorings-that-ask-a-question).

**Ein Refactoring ist eine Änderung über Dateien hinweg.** Jede Datei, die ein Refactoring umbenennt,
verschiebt oder anlegt, wird gespeichert, sodass das Projekt sofort kompiliert, und eine Datei, die es
nur zum Bearbeiten geöffnet hat, wird gespeichert und ihr Tab geschlossen. Eine `.java`-Datei im
Projektbaum umzubenennen oder sie (oder einen Paketordner) in ein anderes Paket zu ziehen, ist ebenfalls ein solches
Refactoring: Die Klasse wird mit umbenannt oder ihre Paketzeile angepasst, und
die Dateien, die sie verwenden, werden aktualisiert; **Verschieben rückgängig machen** verschiebt sie auf dieselbe Weise zurück.
Mehrere Dateien zu ziehen ist ein Refactoring: **Verschieben rückgängig machen** und **Letztes
Refactoring rückgängig** nehmen jeweils alle zurück, und jedes der beiden beendet das andere. Werden
nur Dateien gezogen, für die jdtls nichts zu ändern hat, etwa eine Textdatei, ist das kein
Refactoring; das vorherige bleibt also rückgängig zu machen. Es läuft immer nur ein Ziehen auf einmal: Ein Ablegen,
während eines läuft, fordert auf, erneut abzulegen, wenn es fertig ist, und Verschieben rückgängig machen fordert auf,
es rückgängig zu machen, wenn es fertig ist. Solange jdtls noch lädt oder
nicht antwortet, fragt Editora einmal nach, bevor es Java-Dateien verschiebt, ohne
ihre Paketzeilen anzupassen. **Rückgängig** in einer dieser Dateien
bietet an, das Refactoring in allen rückgängig zu machen, und **Letztes
Refactoring rückgängig** (`lsp.undoRefactoring`) tut das von überall aus, verschiebt umbenannte
Dateien zurück und entfernt angelegte. Eine Umbenennung auf einen Namen, der schon vergeben ist,
wird gemeldet, nachdem sie erfolgt ist, mit dem Weg zurück.

Drei Befehle stehen außerhalb des Menüs: **Importe organisieren** sortiert und bereinigt die
Importe einer Datei direkt (in Java, JavaScript und TypeScript), **Vollqualifizierten Namen kopieren** legt den vollständigen Namen des
Symbols am Cursor in die Zwischenablage, und **Projektkonfiguration neu laden** lässt
den Server `pom.xml` oder `build.gradle` neu lesen, auch aus dem Tab der `pom.xml`
selbst. Eine Build-Datei, die Sie speichern, wird von selbst übernommen, daher ist Neu laden selten
nötig. In Java fragt Importe organisieren, welche Klasse ein mehrdeutiger Name wie
`Date` oder `List` meint, und ebenso die Schnellkorrektur **Add all missing imports**.
Die Frage wartet auf Sie: Sie läuft nicht ab, solange sie offen ist, und verschwindet,
wenn der Server anhält (ein Neustart). Ein zweites Importe organisieren, während sie
offen ist, fordert auf, sie zuerst zu beantworten, und ein Speichern organisiert die Datei darunter nicht.
Ändert sich die Datei, während die Frage offen ist, gilt die Antwort nicht mehr, und
der Status fordert auf, Importe organisieren erneut auszuführen.
Nach einem fehlgeschlagenen Gradle-Import importiert das Speichern der korrigierten Build-Datei das Projekt
erneut, so wie es **Projektkonfiguration neu laden** aus jedem seiner Tabs tut.

**Symbol umbenennen** benennt im ganzen Arbeitsbereich um. Die Eingabe ist mit dem
aktuellen Namen vorausgefüllt, und der Server prüft die Stelle zuerst, sodass Sie
vorab erfahren, wenn sich etwas nicht umbenennen lässt. Das Umbenennen einer öffentlichen Java-Klasse
**verschiebt auch ihre `.java`-Datei**, und Tab, Sitzungszustand und Sprachserver
folgen alle dem neuen Pfad. Das Umbenennen einer `.java`-Datei oder eines Paketordners im
**Projekt**-Baum benennt auch die Klasse oder das Paket um, sodass Referenzen, `package`-Zeilen
und Importe folgen. `F2` ist in den Tastenbelegungen VS Code, CUA und Sublime
belegt, `Shift+F6` in der IntelliJ-Tastenbelegung und `C-c l r` in der Emacs-Tastenbelegung.

![Die Eingabe Symbol umbenennen über Shelf.java: ein Feld Neuer Name, vorausgefüllt mit discountFor, dem Symbol unter dem Cursor, mit den Schaltflächen Abbrechen und OK](/screenshots/docs/lsp-rename.png "Symbol umbenennen: Die Eingabe ist vorausgefüllt, und der Server hat die Stelle bereits geprüft.")

<a id="rename-preview"></a>Eine Umbenennung, die **über die gerade angezeigte Datei hinausreicht**, zeigt Ihnen zuerst, was sie
tun wird: jede betroffene Datei, die Anzahl ihrer Änderungen und wohin sie verschoben wird, mit
einem Haken neben jeder, sodass Sie eine Datei auslassen können. Die Vorschau listet auch jede
Datei und jeden Ordner auf, den die Umbenennung **löschen würde**, und jede vorhandene Datei, die sie **ersetzen
würde**, jeweils als solche gekennzeichnet. Eine Umbenennung, die auf die aktuelle Datei beschränkt ist, wird
sofort angewendet, weil das Ergebnis auf dem Bildschirm steht und mit einem Rückgängig wieder weg ist.

**Dokument formatieren** formatiert die ganze Datei über den Server neu, wenn er
Formatierung ankündigt (rückgängig zu machen, über die Palette oder das Kontextmenü), auch `.json`, `.css` und
`.html` (für HTML siehe [Formatierung](/docs/html#formatting) auf der HTML-Seite:
`<pre>`, `<code>` und `<textarea>` bleiben, wie sie geschrieben sind, und ohne den Server formatiert Editora
selbst). Mit einer Auswahl formatiert es nur die ausgewählten Zeilen. Es teilt dem Server die eigene Einrückung der Datei mit: `indent_style` und
`indent_size` aus [EditorConfig](/docs/editorconfig), wenn es welche gibt, sonst
das, was die Datei schon verwendet, nicht die globale Tabulatorgröße. Ein Skript mit zwei Leerzeichen bleibt
bei zwei Leerzeichen. Es übergibt auch `trim_trailing_whitespace` und
`insert_final_newline` der Datei (oder die Speicherregeln des Projekts), sodass die formatierte Datei
schon so aussieht, wie das Speichern sie schreibt; der XML-Server fügt den abschließenden Zeilenumbruch
nur hinzu, wenn er darum gebeten wird. In einer Sprache, deren Server Bereichsformatierung unterstützt, rückt **Tab** außerdem
die aktuelle Zeile nach der Konvention des Servers ein.

<a id="format-on-save"></a>**Beim Speichern mit dem Sprachserver formatieren** (Einstellungen → LSP, standardmäßig aus) führt
nach jedem Speichern, das Sie auslösen, **Dokument formatieren** aus, für jede Datei, deren Server formatiert: Go über gopls, Rust,
C und C++, Shell-Skripte über shfmt, TOML, YAML, XML, HTML, CSS, JSON, Lua, Dart, C#, Terraform und die
anderen. Das Formatieren und Ihr Speichern sind ein Rückgängig-Schritt, und die Datei wird mit der Formatierung erneut gespeichert. Automatisches Speichern
formatiert nie, und Tippen, während der Server antwortet, verwirft die Formatierung, statt das Getippte zu speichern.
**LSP: Formatieren beim Speichern für diese Sprache umschalten** (`lsp.toggleFormatOnSaveForLanguage`) nimmt die Sprache der aktiven
Datei aus oder wieder auf; die ausgenommenen Sprachen sind die Einstellung *Sprachen, die beim Speichern nicht formatiert
werden* (`lspFormatOnSaveOff` in `settings.json`), die auch die Palette bearbeitet. Java,
JavaScript und TypeScript sowie Python haben ein eigenes Formatieren beim Speichern auf ihren Karten, das diese Einstellung
unberührt lässt: [Java](/docs/java#java-only-assists),
[JavaScript und TypeScript](/docs/javascript-typescript#actions-on-save) und
[Python](/docs/python#formatting-python).

## Falten und Auswahl

Wo ein Server läuft, **stammt das Falten von Code aus dem eigenen Verständnis des Servers
von der Datei** statt aus dem Abtasten von Klammern und Einrückung: Ein Importblock
wird als ein Bereich eingeklappt, Javadoc- und Blockkommentare lassen sich einklappen, und mehrzeilige Ausdrücke
sind richtig verschachtelt. [Auswahl erweitern und
verkleinern](/docs/editing#expand-and-shrink-selection) verwendet dieselbe Quelle und
beachtet daher Strings und Kommentare, statt Klammern zu erraten.

Beide fallen auf das eingebaute Verhalten zurück, wann immer LSP ausgeschaltet ist, die Datei auf einem
[entfernten Host](/docs/remote) liegt, der keine Befehle ausführen darf, oder der Server keines von beiden bietet; eine Datei lässt sich mit einem Server also nie schlechter einklappen
als ohne.

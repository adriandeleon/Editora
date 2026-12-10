---
title: Häufige Fragen
description: "Lizenz, Telemetrie, Plattformen, Signaturen, welche Funktionen standardmäßig eingeschaltet sind, externe Werkzeuge, Startgeschwindigkeit und Anpassung."
source: c922200a798d
---

## Ist Editora kostenlos und quelloffen?

Ja, es ist kostenlos und unter der MIT-Lizenz veröffentlicht. Der Quellcode liegt auf
[GitHub](https://github.com/adriandeleon/Editora).

## Telefoniert es nach Hause oder sammelt es Telemetrie?

Es gibt keine Konten, keine Telemetrie, keine Analysen und keine Absturz-Uploads (ein
Problembericht ist eine Datei, die Sie selbst anhängen). Es wird nichts über Sie oder Ihren Code
gesammelt. Das ist alles, was Editora selbst über das Netzwerk sendet:

- **Die Update-Prüfung.** Beim ersten Start fragt die Willkommensseite, ob nach neuen Versionen
  gesucht werden soll, und es wird nichts gesendet, bis Sie antworten. Haben Sie zugestimmt, fragt
  Editora einige Sekunden nach dem Start und höchstens einmal am Tag die API von GitHub, ob es eine
  neuere Version gibt. Die Anfrage enthält nichts über Sie oder Ihre Dateien; GitHub sieht Ihre
  IP-Adresse, wie bei jeder Anfrage, und die Version von Editora im User-Agent. Es ist ein
  Kontrollkästchen unter **Einstellungen → Erweitert → Updates**, oder starten Sie mit
  `-Deditora.updateCheck=off`. **Über Editora** zeigt die Antwort unter der
  Version, wann die letzte Prüfung geantwortet hat, und einen Link **Jetzt prüfen**.
- **GitHub, über Ihr eigenes `gh`.** Wenn die [GitHub CLI](/docs/github)
  installiert und angemeldet ist, listet das Öffnen eines GitHub-Repositorys dessen Pull-Requests,
  Issues und Workflow-Läufe sowie die Checks des aktuellen Branches auf, mit Ihren
  `gh`-Zugangsdaten und nur an GitHub. Schalten Sie **GitHub** in den Einstellungen aus, um das zu
  beenden.
- **Was ein Ordner anfordert, dem Sie vertrauen.** Sobald Sie [einem Ordner vertrauen](/docs/trusted-folders),
  laden sein Maven- oder Gradle-Build und die Sprachserver, die ihn laden, die Abhängigkeiten des
  Projekts herunter, und der XML-Server holt die Schemas, die eine Datei nennt
  (Einstellungen → LSP → XML: *Schemas herunterladen*).
- **Was Sie anklicken.** Das Installieren eines Sprachservers oder Debuggers, **Nach neueren
  Versionen suchen** in Doctor, **Versionen aktualisieren** bei Maven, Remote-Bilder in einer
  Markdown-Vorschau (es wird vorher gefragt), die Plug-in-Registry und alles, was Sie ausführen.
- **Die KI-Funktionen**, die standardmäßig ausgeschaltet sind. Wenn Sie sie einschalten, wird der
  Text, auf den Sie sie anwenden, an den Endpunkt gesendet, den Sie konfigurieren (ein lokales Modell
  oder ein Anbieter, für den Sie einen Schlüssel angeben). So funktioniert die Funktion, und es ist der
  einzige Teil von Editora, der Ihren Code überträgt, deshalb bleibt sie eine Opt-in-Funktion.

Die Werkzeuge, die Editora für Sie startet (Ausführungen, Builds, das Terminal, Sprachserver),
sind Ihre eigenen Programme. Dem .NET SDK und PowerShell wird mitgeteilt, ihre Telemetrie
abzuschalten (`DOTNET_CLI_TELEMETRY_OPTOUT=1`, `POWERSHELL_TELEMETRY_OPTOUT=1`),
sofern Sie diese Variablen nicht selbst setzen; jedes andere Werkzeug behält seine eigenen Einstellungen.

Die [Einstellungssynchronisierung](/docs/settings-sync), ebenfalls standardmäßig aus, sendet Ihre
Snippets, Abkürzungen, Vorlagen, Ihr Wörterbuch und die Tastenkürzel, die Sie geändert haben, an ein
Git-Repository, das Sie benennen und das Ihnen gehört, und nirgendwohin sonst.

Plug-ins, die Sie installieren, laufen mit vollem Zugriff und können tun, was sie wollen (siehe unten).

## Welche Plattformen werden unterstützt?

macOS (Intel & Apple Silicon), Windows (x64) und Linux (x64 & arm64).
Windows on ARM führt das x64-Installationsprogramm in Emulation aus.

## Muss Java installiert sein?

Nicht für die normalen Installationsprogramme der Plattformen; sie bringen ihre eigene
Java-Laufzeitumgebung mit. Das portable Fat-JAR braucht dagegen JDK 25 (`java -jar`).

Um Ihren eigenen Java-Code auszuführen, brauchen Sie ein JDK, aber nicht unbedingt JDK 25. Ein
Programm aus einer einzigen Datei, dessen `main` `public` ist, läuft ab JDK 11; eine kompakte
Quelldatei (ein `void main` auf oberster Ebene) oder ein `main`, das nicht `public` ist, braucht
JDK 25. Ein Projekt kann sein eigenes JDK angeben (in `.jkit.toml`, `.sdkmanrc` und
Ähnlichem); andernfalls verwendet Editora das Standard-JDK unter **Einstellungen → Build-Werkzeuge**,
sonst das `java` in Ihrem `PATH`. Siehe
[Programme ausführen](/docs/run-debug#running-files) und
[Das JDK des Projekts](/docs/build-tools#the-projects-jdk-maven-gradle-sbt-and-graalvm).

## Das Installationsprogramm sagt, es stamme von einem nicht verifizierten Entwickler.

Das ist das Windows-Installationsprogramm, das nicht signiert ist. SmartScreen hält die `.msi` an,
bis Sie sie zulassen, und die darauf folgende Administratorabfrage (es installiert für
alle Benutzer) nennt als Herausgeber *Unbekannt*. Die Schritte stehen unter
[Fehlerbehebung](/docs/troubleshooting#a-launcher-is-blocked-on-first-run).

Die macOS-App ist von Apple signiert und notarisiert: macOS fragt einmal, ob eine aus dem Internet
geladene App geöffnet werden soll, und mehr nicht. Die Linux-Downloads
tragen OpenPGP-Signaturen, und jede Release-Datei hat eine Bestätigung der Build-Herkunft
(Build Provenance Attestation): [Einen Download prüfen](/docs/getting-started#checking-a-download).

## Welche Funktionen sind standardmäßig ausgeschaltet?

Weniger, als Sie vielleicht erwarten: nur die wenigen, die Code ausführen oder ins Netzwerk gehen,
etwa Plug-ins und die KI-Funktionen. Alles andere ist eingeschaltet. Die Funktionen, die ein externes
Werkzeug steuern, etwa Git oder einen Sprachserver, bleiben verborgen, bis Editora dieses Werkzeug
findet, sodass eine frische Installation aufgeräumt ist und die Funktion von selbst erscheint, wenn Sie
das Werkzeug später installieren.

[Die größeren Funktionen einschalten](/docs/getting-started#turning-on-the-bigger-features)
listet beide Gruppen auf, mit dem, was jede Funktion braucht. Projekte sind ebenfalls von Anfang an
eingeschaltet; **Einstellungen → Arbeitsbereich** schaltet sie aus.

## Was passiert mit ungespeicherten Änderungen, wenn Editora abstürzt?

Solange ein Tab ungespeicherte Änderungen hat, hält Editora eine Wiederherstellungskopie seines Textes
im Konfigurationsordner, unbenannte Puffer eingeschlossen. Wird der Editor nicht normal geschlossen
(ein Absturz, ein Kill, eine Abmeldung, ein Stromausfall), listet der nächste Start diese
Kopien auf und bietet an, sie als ungespeicherte Tabs wiederherzustellen. Das Wiederherstellen schreibt
nie in Ihre Dateien. Siehe [Wiederherstellung nach Abstürzen](/docs/undo-history#crash-recovery).

Gespeicherte Versionen sind eine andere Sache: Jedes Speichern, das die Datei ändert, wird im
[Lokalen Verlauf](/docs/local-history) festgehalten.

## Kann ich dieselben Snippets und Vorlagen auf mehreren Computern verwenden?

Ja, mit der [Einstellungssynchronisierung](/docs/settings-sync) (Beta, standardmäßig aus). Sie hält
Snippets, Abkürzungen, Vorlagen, Ihr persönliches Wörterbuch und die
Tastenkürzel, die Sie geändert haben (in jeder Tastenbelegung), auf jedem Computer gleich, über ein
privates Git-Repository, das Ihnen gehört. Welche Tastenbelegung Sie verwenden, wird nicht
synchronisiert, ebenso wenig Ihre übrigen Einstellungen, Makros und Designs; um diese zu übertragen,
kopieren Sie den [Konfigurationsordner](/docs/configuration) oder verwenden Sie **Konfiguration
exportieren…**.

## Wie füge ich eine Sprache, ein Snippet oder ein Wort im Wörterbuch hinzu?

Sprachen: Legen Sie eine TextMate-Grammatik (`.tmLanguage.json`) in den Ordner
`grammars` des Konfigurationsordners, und ihre Dateien öffnen sich damit; `languages.json` gibt ihr
weitere Dateiendungen, ihre Kommentarzeichen und ihre Einrückung
([eigene Sprachen](/docs/languages#languages-of-your-own)). Ein eigener Sprachserver dafür
kommt in `language-servers.json`
([eigene Sprachserver](/docs/lsp#language-servers-of-your-own)). Für
eine einzelne Datei klicken Sie auf die Sprache in der Statusleiste oder führen **Puffer: Sprache
festlegen…** (`buffer.setLanguage`) aus. Um eine Sprache vorzuschlagen, die mit Editora ausgeliefert
werden soll, [eröffnen Sie ein Issue](https://github.com/adriandeleon/Editora/issues).

Snippets: Legen Sie eine `snippets/<language>.json` in Ihren Konfigurationsordner (sie übersteuern
die mitgelieferten). Rechtschreibprüfung: „Zum Wörterbuch hinzufügen“ speichert in `dictionary.txt`,
und mit „Rechtschreibung: Sprache festlegen…“ wählen Sie eine Sprache pro Datei. Siehe
[Konfiguration](/docs/configuration) und
[Hervorhebung, Vervollständigung & Rechtschreibung](/docs/languages).

## Muss ich noch etwas anderes installieren?

Nein, für das Bearbeiten, Vorschauen und alles, was mit reinem Text funktioniert. Ja, für
die Funktionen, die ein externes Werkzeug steuern, und zwar mit Absicht: Editora ruft
`git`, `ripgrep`, Sprachserver und Diagrammwerkzeuge auf, die schon auf Ihrem Rechner sind,
statt eigene Kopien mitzubringen, sodass Sie Ihre Versionen und Ihre Konfiguration bekommen.

Es geht nichts kaputt, wenn ein Werkzeug fehlt. Die Funktion bleibt verborgen, bis es
auftaucht. Führen Sie **Doctor** (`view.doctor`) aus, um zu sehen, was gefunden wurde, was nur
halb eingerichtet ist und was fehlt, mit einer Installationsschaltfläche bei denen, die Editora
für Sie holen kann. Siehe [Doctor](/docs/doctor).

## Ist das ein Emacs-Klon? Muss ich Emacs kennen?

Nein und nein. Emacs ist die Standard-Tastenbelegung, weil das Bearbeitungsmodell von Emacs
geerbt ist: ein Kill-Ring, ein Mark-Ring, `C-x r`-Rechtecke, Narrowing,
Query-Replace, `C-u`-Präfixargumente. Wenn das Ihr Muskelgedächtnis ist, ist das meiste davon
schon da, und [Emacs-Erbe](/features/emacs-heritage) listet, was übernommen wurde und was
bewusst nicht.

Wenn nicht, wählen Sie unter **Einstellungen → Tastenbelegungen** CUA, Sublime Text, VS Code oder
IntelliJ IDEA, und Sie werden nie einer `C-x`-Tastenfolge begegnen. Es gibt kein Elisp, und jeder
Befehl lässt sich in der Palette nach Namen finden, statt dass Sie ihn im Voraus kennen müssten.
Für modales Bearbeiten schalten Sie den [Vim-Modus](/docs/vim) ein.

## Wie schneidet es im Vergleich zu VS Code oder IntelliJ ab?

Dafür gibt es eine eigene Seite: [Editora im Vergleich](/compare). Sie behandelt Startmessungen,
die auf einem Rechner mit einer Methode durchgeführt wurden, wo jeder Editor stärker ist,
und einen Abschnitt darüber, wann Editora für Sie wahrscheinlich die falsche Wahl ist.

## Kann ich Tasten neu belegen oder eine andere Tastenbelegung verwenden?

Ja. Unter **Einstellungen → Tastenbelegungen** können Sie zwischen Emacs (Standard), CUA,
Sublime Text, VS Code und IntelliJ IDEA wechseln und jeden Befehl mit dem eingebauten Editor neu
belegen. Änderungen gelten sofort und werden in `settings.json` gespeichert. Siehe
[Tastenbelegungen & Tastenkürzel](/docs/keymaps).

## Sind Plug-ins sicher?

Plug-ins sind standardmäßig ausgeschaltet und laufen mit vollem Zugriff (ohne Sandbox), wie eine
VS-Code- oder IntelliJ-Erweiterung. Die Registry fügt Schutzmaßnahmen hinzu (eine Offenlegung der
Fähigkeiten, bevor Sie eines aktivieren, SHA-256-Prüfung der Downloads und ein mit Ed25519 signierter
Index), aber Sie sollten trotzdem nur Plug-ins installieren, denen Sie vertrauen. Siehe
[Plug-ins](/docs/plugins).

## Wo sind meine Einstellungen und wie setze ich sie zurück?

In einem Konfigurationsordner (standardmäßig `~/.editora/`). Sein aktueller Pfad steht unter **Über
Editora**. Unter **Einstellungen → Erweitert** können Sie ihn exportieren oder auf die Standardwerte
zurücksetzen, und mit `--dev` oder `--config-dir` eine Wegwerf-Konfiguration verwenden. Ein
Zurücksetzen speichert die bisherigen Einstellungen zuerst als
`settings.json.before-reset-<date>.bak` in diesem Ordner. Siehe [Konfiguration](/docs/configuration).

## Startet es langsam? Es ist eine Java-App.

Das ist die übliche Annahme, daher hier Messungen, durchgeführt mit Editora 0.22.0
im Oktober 2026. Auf einem 14-Zoll-MacBook-Pro mit Apple M5 hatte Editora beim Öffnen einer
einzelnen Datei sein Fenster nach
etwa 0,52 Sekunden offen, gegenüber 0,59 für VS Code und 2,2 für IntelliJ IDEA. Beim Öffnen
eines echten Projektordners brauchte es etwa 0,58 Sekunden gegenüber 0,66 für VS Code und
3,2 für IntelliJ. Ein Vorsprung von weniger als einer Zehntelsekunde vor VS Code ist real, aber
keiner, den Sie spüren werden, und es handelt sich um warme Neustarts, gemessen bis zum Erscheinen
des Fensters, nicht um Kaltstarts oder Indizierung. Rechner, Methode, Einschränkungen
und die Streuung zwischen den Läufen stehen alle unter [Editora im Vergleich](/compare).

Die nativen Builds enthalten einen AOT-Klassencache, der allein etwa ein Drittel der
Startzeit ausmacht. Wenn sich Start oder Bearbeitung jemals langsam anfühlen, siehe
[Fehlerbehebung](/docs/troubleshooting#performance).

## Warum JavaFX?

Editora ist eine einzige Codebasis für macOS, Windows und Linux, ausgeliefert als App pro
Plattform mit eigener Java-Laufzeitumgebung und ohne Browser-Engine darin. JavaFX
macht diese eine Codebasis möglich:

- **Es zeichnet mit der GPU und gestaltet mit CSS** auf allen drei Plattformen; darauf beruhen
  die Designs, die eigene Titelleiste und die eigenen Oberflächen des Editors.
- **Die JVM hat die meisten Teile eines Editors schon:** LSP4J spricht mit den
  Sprachservern, Apache MINA SSHD übernimmt die Remote-Entwicklung, JediTerm und
  pty4j bilden das Terminal, und Jackson liest jede Konfigurationsdatei. Die meisten
  lohnenden Sprachserver (jdtls, die Server für Kotlin und Groovy, Metals,
  lemminx) sind ebenfalls JVM-Programme.
- **Die Java-Werkzeuge halten eine große Codebasis im Griff:** Null-Prüfungen sind ein
  Build-Fehler (NullAway), und Architekturregeln sind Tests, die den Build scheitern lassen.

Was es kostet, ganz offen:

- **Speicher.** Etwa 600 MB mit geöffneter Willkommensseite, und mehr bei einem großen
  Projekt. Ein Sprachserver wie jdtls ist eine zweite JVM mit eigenem Heap.
  Ein Editor in nativem Code braucht weniger.
- **Start.** Eine JVM startet langsamer als nativer Code. Die paketierten Builds verwenden eine
  verkleinerte Laufzeitumgebung (jlink) und einen AOT-Klassencache, um das Fenster in etwa einer
  Sekunde anzuzeigen; siehe [Startet es langsam?](#is-it-slow-to-start-its-a-java-app).
- **Die Textfläche brauchte Arbeit.** Editora bearbeitet mit RichTextFX und liefert eigene
  Forks davon (für Inline-Hinweise) und von Flowless, der virtuellen Liste darunter
  (für Layout-Geschwindigkeit bei langen Dateien) aus.

Keine Antwort gefunden?
[Eröffnen Sie ein Issue](https://github.com/adriandeleon/Editora/issues).

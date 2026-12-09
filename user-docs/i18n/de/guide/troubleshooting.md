---
title: Fehlerbehebung
description: "Ein blockierter erster Start, externe Werkzeuge finden, Doctor, fehlschlagende Plug-ins, das Anwendungsprotokoll, Wiederherstellung nach einem Absturz, Leistung und das Zurücksetzen der Konfiguration."
source: d44e5e5c7c4e
---

## Ein Startprogramm wird beim ersten Start blockiert

Das Windows-Installationsprogramm ist nicht signiert, daher hält Windows es an, bis Sie es zulassen.
Das müssen Sie nur einmal tun.

- **Windows**: Wenn Sie die heruntergeladene `.msi` ausführen, zeigt SmartScreen *Der Computer
  wurde durch Windows geschützt* (*Windows protected your PC*). Klicken Sie auf **Weitere
  Informationen** und dann auf **Trotzdem ausführen**. Das Installationsprogramm installiert Editora
  für alle Benutzer des Computers, daher fragt Windows anschließend nach Administratorrechten, und
  seine Abfrage nennt als Herausgeber *Unbekannt*.
  Nach der Installation startet Editora ohne diese Abfragen.
- **macOS**: Die App ist von Apple signiert und notarisiert. Beim ersten Öffnen fragt macOS einmal,
  ob eine aus dem Internet geladene App geöffnet werden soll;
  klicken Sie auf **Öffnen**.

Um zu prüfen, ob ein Download der ist, den der Release-Workflow gebaut hat, siehe
[Einen Download prüfen](/docs/getting-started#checking-a-download).

## Externe Werkzeuge werden nicht gefunden

Sprachserver, Debug-Adapter, `git`, `mmdc` und der Datei-Runner sind
externe Programme, die Editora startet. Eine über die grafische Oberfläche gestartete App erbt einen
reduzierten `PATH`, dem oft die Verzeichnisse von Homebrew, npm und Versionsmanagern fehlen, sodass
ein Werkzeug, das in Ihrem Terminal funktioniert, in der App als „nicht gefunden“ erscheinen kann.

Editora baut den `PATH` aus Ihrer Login-Shell plus den üblichen Installationsorten neu auf, bevor es
irgendetwas startet, was die meisten Einrichtungen abdeckt (einschließlich der versionsspezifischen
bin-Ordner von nvm/fnm/asdf). Eine Python-Umgebung, die Sie vor dem Start von Editora aktiviert haben
(`$VIRTUAL_ENV`, `$CONDA_PREFIX`), bleibt an erster Stelle in diesem `PATH`.
[Doctor](#doctor) zeigt den Befehl, den jede Funktion gefunden hat, oder dass sie keinen gefunden hat.
Wird ein Werkzeug trotzdem nicht gefunden:

- Legen Sie seinen absoluten Pfad auf der passenden Einstellungsseite fest (LSP, Debuggen, Mermaid).
- Prüfen Sie, ob es in einer einfachen Login-Shell läuft, denn das ist der `PATH`, den Editora liest.
- Unter Windows gibt es keine Login-Shell-Konvention, legen Sie dort also lieber absolute Pfade fest.

## Doctor

**Ansicht: Doctor** (`view.doctor`, im Menü **Werkzeuge**) öffnet einen Zustandsbericht als eigenen
Tab über jeden externen Befehl, auf den Editoras Funktionen angewiesen sind: ob jedes Werkzeug
installiert ist, in welcher Version und ob Editora auf die richtige Kopie schaut,
mit der Abhilfe **Installieren…**, **Einschalten** oder **Einstellungen…** in den Zeilen, die eine brauchen.
Beginnen Sie dort, wenn etwas, das funktionieren sollte, nicht funktioniert, und verwenden Sie
**Bericht kopieren**, um den ganzen Bericht in einen Fehlerbericht einzufügen. Jede Zeile und jede
Schaltfläche ist unter [Doctor](/docs/doctor) beschrieben.

### Aktualisieren… für Server, die älter als die von Editora sind

Ein Server oder Werkzeug, das Editora in der Version installiert, mit der es getestet wird, bekommt in
Doctor eine Schaltfläche **Aktualisieren…**, wenn Ihre Kopie älter ist. Siehe
[Aktualisieren… für Server, die älter als die von Editora sind](/docs/doctor#update-for-servers-older-than-editoras).

## Ein Sprachserver startet, tut aber nichts

Die Statusleiste zeigt ein Segment **LSP: \<server\>** mit dem, was der Server gerade
tut (**· startet**, **· arbeitet**, **· indiziert**, **· antwortet nicht**, **· angehalten**), und
einen Ladebalken, während er initialisiert. **· indiziert** ist nach dem Bereinigen des
Java-Arbeitsbereichs oder beim ersten Öffnen normal: Ein großes Java-Projekt kann mehrere Minuten zum
Indizieren brauchen, und Suchen und Referenzen warten darauf. *LSP: Serverprotokoll anzeigen…*
(`lsp.showServerLog`) zeigt, was er ausgegeben hat, und das nennt meist das Problem. Kommt er nie zur
Ruhe, starten Sie ihn mit *LSP: Server neu starten…* (`lsp.restartServer`) neu, oder alle Server
mit *LSP: Sprachserver neu starten* (`lsp.restartServers`). Speziell bei Java kann ein veralteter
`jdtls`-Prozess aus einem früheren Lauf die Sperre seines Arbeitsbereichs halten; dass der Ladebalken
verschwindet, ist das Zeichen, dass der Handshake abgeschlossen ist. Ein Server, der startet, dann aber
bei seinen Anfragen fehlschlägt, wird in der Statusleiste gemeldet (`lemminx-maven: internal error on
hover — see the log`), nach drei Fehlschlägen in Folge gestoppt und in Doctor als Warnung angezeigt,
mit **Installieren…** bei einem Server, den Editora installiert;
der Maven-Server für `pom.xml`, in dessen Ordner JARs fehlen, wird unter Einstellungen → LSP und in
Doctor als *unvollständig* gemeldet, und sein **Installieren…** repariert ihn.

Ein Server, dessen Anfragen zweimal in Folge ablaufen, wird einmal gemeldet, mit seinem
Namen: *Antwortet nicht: Seine Anfragen laufen ab. Führen Sie „Server neu starten…“ aus, um ihn neu
zu starten.* Antwortet er wieder, meldet die Statusleiste *Antwortet wieder*.
Zeitüberschreitungen zählen nicht, solange der Server beschäftigt ist: solange jdtls noch ein Projekt
importiert oder solange ein Server laufende Arbeit meldet. Anfragen, die gesendet wurden, bevor der
Server fertig gestartet war, zählen ebenfalls nicht.

**Dokument formatieren** sagt, warum es nichts geändert hat. *Bereits formatiert* bedeutet, dass der
Server ohne Änderungen geantwortet hat oder mit Änderungen, die zusammen nichts ändern
(etwa bei einer HTML-Seite, die bereits so endet, wie es `insert_final_newline` in ihrer
EditorConfig verlangt); es bleibt kein Rückgängig-Schritt zurück. Andernfalls meldet es
*Formatieren fehlgeschlagen: Der Sprachserver hat nicht rechtzeitig geantwortet*, *Formatieren
fehlgeschlagen: Der Sprachserver wurde vor seiner Antwort beendet* oder *Formatieren fehlgeschlagen:*
mit dem eigenen Fehler des Servers.

## Java zeigt bei jedem Import Fehler, oder ein Server startet nie

In einem Ordner, dem Sie nicht [vertrauen](/docs/trusted-folders), werden Sprachserver
zurückgehalten, die zum Laden des Projekts dessen Build ausführen würden. Javas
jdtls startet ohne den Maven- oder Gradle-Build, sodass die Abhängigkeiten und anderen Module des
Projekts nicht aufgelöst werden; die Server für Kotlin, Scala, Rust, Ruby, C# und Clojure
starten überhaupt nicht. Die Datei sagt das, mit **Ordner vertrauen**. Vertrauen Sie dem Ordner,
startet der Server mit dem Build neu. Siehe
[Server, die den Build eines Projekts laden](/docs/lsp#servers-that-load-a-projects-build).

## JavaScript in einer HTML-Seite vervollständigt nichts

Bietet die Vervollständigung nach `document.` in einem `<script>` nichts an und gibt es keine
Parameterhilfe, findet der HTML-Server die Bibliotheken von TypeScript nicht (sein Protokoll
meldet *Unable to load library*). Das passiert bei einer Kopie von
vscode-langservers-extracted, die man selbst mit npm installiert hat, etwa mit
`npm install -g`. Die erste HTML-Seite, die ein Fenster öffnet, zeigt das in einem Banner an, und
die HTML-Zeile in Doctor ebenfalls: Klicken Sie in einem von beiden auf **Aktualisieren** oder auf der
HTML-Karte unter Einstellungen → LSP auf **Installieren…**, um Editoras eigene Kopie zu installieren,
und lassen Sie den HTML-Befehl leer, damit sie verwendet wird. Siehe
[Installation](/docs/html-language-server#installing-it).

## Sprachserver verwenden das falsche Node.js

Das auf der Karte **Node.js** unter **Einstellungen → Build-Werkzeuge** gewählte Node.js
führt jeden mit npm installierten Sprachserver aus, nicht nur den für TypeScript: die Server für
HTML, CSS, JSON, YAML und Bash, Pyright und die anderen. Bleibt es leer,
laufen sie mit dem `node` aus dem `PATH`. Eine `.nvmrc` oder `.node-version` des Projekts
ändert daran nichts, sodass ein altes, für das Projekt festgelegtes Node.js sie nicht kaputt machen
kann; nur der TypeScript-Server folgt der Versionsdatei des Projekts (über nvm), so wie
[Ausführen](/docs/javascript-typescript#running) es tut. Eine Serverzeile, die vor einem fehlenden
Node.js warnen würde, tut das nicht, wenn diese Einstellung eines nennt, das existiert.

Die Installation verwendet das npm neben diesem Node.js, wenn es eines gibt, sodass sich über npm
installierte Server auch dann installieren lassen, wenn nichts im `PATH` liegt. Ein Server, der mit
`npm install -g` in dieses Node.js installiert wurde (Bash, YAML, Pyright und die anderen
npm-Server), wird in dessen Ordner gefunden, auch wenn dieser Ordner nicht im
`PATH` liegt: Die Einstellungen, Doctor und die Installationsprüfung des Banners suchen dort nach dem
`PATH`. Ist npm so eingerichtet, dass globale Pakete woanders landen, schlägt die Installation fehl
und sagt, wo sie gelandet sind: *npm hat es installiert, aber Editora findet
yaml-language-server nicht — npm hat es in …/bin abgelegt. Fügen Sie diesen Ordner dem PATH hinzu oder
wählen Sie das dortige Node.js unter Einstellungen → Build-Werkzeuge → Node.js und versuchen Sie es
dann erneut*.

Die Zeile **Installer-Voraussetzungen** in Doctor zählt dieses Node.js und das npm daneben
ebenfalls mit, sodass ein Rechner ohne `node` oder `npm` im `PATH` nicht als Rechner gemeldet wird,
dem sie fehlen; sie erscheinen als *npm, node (aus Einstellungen → Build-Werkzeuge →
Node.js)*.

## TypeScript-Funktionen sind aus oder zeigen falsche Fehler

JavaScript und TypeScript brauchen ein TypeScript mit einem `tsserver`, und Editora
installiert sein eigenes: **Installieren…** auf der Karte TypeScript / JavaScript unter
**Einstellungen → LSP** legt typescript-language-server 5.3.0 und TypeScript 5.9.3
in den Konfigurationsordner von Editora, nicht in Ihren globalen npm-Ordner. Installieren Sie kein
neueres TypeScript global, um den Server zu reparieren:

- **TypeScript 6** lässt `@types/node` und die anderen installierten `@types`-Pakete
  weg, sofern keine tsconfig sie aufführt. Node.js-Code zeigt dann falsche Fehler
  wie *Cannot find name 'process'*, und JavaScript zeigt die APIs von Node beim Hovern als
  `any`. Die Zeile TypeScript / JavaScript in Doctor und die Zeile **TypeScript** der Karte
  warnen: *TypeScript 6.0.3: lässt @types-Pakete weg*.
- **TypeScript 7** hat keinen `tsserver`, sodass der Server nicht starten kann. Die Statusleiste
  meldet *JavaScript- und TypeScript-Funktionen sind aus: TypeScript 7.0.2 hat keinen
  tsserver*, und die Zeile in Doctor warnt ebenfalls.

Klicken Sie in beiden Fällen auf **Aktualisieren…** in der Zeile in Doctor oder auf **Installieren…**
auf der Karte. Editoras eigenes TypeScript wird dann sogar von einem Server verwendet, den Sie selbst
installiert haben, außer in einem vertrauenswürdigen Ordner, der sein eigenes hat. Welches TypeScript
läuft und in welcher Reihenfolge gesucht wird, steht unter
[TypeScript und JavaScript](/docs/javascript-typescript#language-server).

Meldet die Statusleiste, *das einzige TypeScript hier ist das eigene dieses Ordners, und
dem Ordner wird nicht vertraut*, vertrauen Sie dem Ordner entweder mit *Projekt: Einstellungen dieses
Projekts vertrauen* (`lsp.trustProjectSettings`) oder installieren Sie Editoras eigenes
TypeScript.

## Zu viele offene Dateien in einem großen JavaScript-Projekt

In einem großen JavaScript- oder TypeScript-Projekt können dem TypeScript-Server die
Dateiüberwachungen ausgehen: Er überwacht jeden `node_modules`-Ordner, den er liest. Unter Linux
äußert sich das als *too many open files* oder als erreichtes Limit für Dateiüberwachungen, und
Änderungen auf der Festplatte erreichen den Server möglicherweise nicht mehr. Editora kann
`tsserver` keine Überwachungsoptionen übergeben, legen Sie sie also im Projekt fest. Fügen Sie dies zu
`tsconfig.json` (oder `jsconfig.json`) hinzu:

```json
"watchOptions": {
  "excludeDirectories": ["**/node_modules"]
}
```

Oder erhöhen Sie das Limit des Systems, zum Beispiel mit
`sudo sysctl fs.inotify.max_user_watches=524288`, und schreiben Sie
`fs.inotify.max_user_watches=524288` in eine Datei unter `/etc/sysctl.d/`, damit es
erhalten bleibt. Führen Sie dann **LSP: Sprachserver neu starten** aus.

## Python-Importe werden als Fehler angezeigt

`Import "requests" could not be resolved` bei einem Paket, das Sie installiert haben,
bedeutet, dass Pyright auf ein anderes Python schaut als das, in dem das Paket liegt.

- Sehen Sie sich das Interpreter-Element in der Statusleiste an, zum Beispiel
  `Python 3.13.5 (PATH)`. `(PATH)` bedeutet, dass keine Projektumgebung gefunden wurde.
- Klicken Sie darauf oder führen Sie **Python: Interpreter auswählen** (`python.selectInterpreter`)
  aus und wählen Sie die Umgebung des Projekts, oder navigieren Sie mit **Durchsuchen…** zum
  `python` der Umgebung. Der Server übernimmt die Änderung sofort. Die Statusleiste zeigt den
  Interpreter, mit dem Pyright analysiert.
- Eine `.venv`, die nach dem Öffnen des Projekts angelegt wurde, und mit
  `pip install` hinzugefügte Pakete erreichen Pyright innerhalb weniger Sekunden. Der Server muss
  nicht neu gestartet werden.
- Ein Ordner mit eigener `pyproject.toml`, `setup.py`, `setup.cfg` oder
  `pyrightconfig.json` bekommt sein eigenes Pyright, das die `.venv` dieses Ordners verwendet.
  Ein Mitglied eines uv-Workspace verwendet die `.venv` seines Workspace, mit oder ohne geöffnetes
  Projekt.
- Eine Umgebung, die anders heißt als `.venv`, `venv`, `env` oder `.env`, oder
  eine außerhalb des Projekts, wird nicht von selbst gefunden: Wählen Sie sie einmal aus, und das
  Projekt behält sie.
- Ein `pyrightconfig.json` oder ein Abschnitt `[tool.pyright]`, der `venv` setzt, hat innerhalb von
  Pyright Vorrang vor der Auswahl.
- Die Zeile **Python-Interpreter** in Doctor zeigt denselben Interpreter, seine Version
  und warum er gewählt wurde. Ihr **Einstellungen…** öffnet die Python-Karte unter
  **Einstellungen → LSP**, wo der Ersatz-Interpreter festgelegt wird.

Siehe [den Python-Interpreter](/docs/python#the-python-interpreter).

## Dokument formatieren ändert in Python nichts

Dokument formatieren führt bei einer Python-Datei Ruff oder Black aus, zuerst aus der Umgebung des
Projekts, dann aus Ihrem `PATH`. Bleibt der Text unverändert, sagt die Statusleiste, warum:

- **Kein Python-Formatierer gefunden**: Installieren Sie `ruff` oder `black` in der Umgebung des
  Projekts oder in Ihrem `PATH`.
- **hat nichts ausgegeben, der Text bleibt unverändert**: Der Formatierer hat die Datei übersprungen,
  meist weil sie zur Einstellung `force-exclude` von Black oder Ruff passt.
- **Das Ergebnis ist größer als 10 MB**: Die Ausgabe wurde abgeschnitten und wird daher nicht
  übernommen.
- **Zum Formatieren den Puffer erweitern**: Der Puffer ist eingegrenzt.
- **Ruff und Black können Dateien auf einem anderen Rechner noch nicht formatieren**: Die Datei liegt
  auf einem entfernten Host, in WSL oder in einem Container. Ein Python-Sprachserver, der
  formatiert, formatiert sie trotzdem.

Eine schreibgeschützte Datei wird ebenfalls nicht formatiert, und die Statusleiste sagt das.

## Die Werkzeuge eines Projekts laufen nicht in seinem Container

Die Werkzeuge eines Projekts [laufen in einem Container](/docs/remote#tools-in-a-container) nur,
wenn all dies zutrifft:

- **Befehle auf dem entfernten Host ausführen** ist unter Einstellungen → Remote eingeschaltet.
- Der Container läuft, und eines seiner Bind-Mounts deckt den Projektordner ab. Ein Dev-Container
  wird nur gefunden, wenn der Projektordner selbst einen Ordner `.devcontainer` oder eine
  Datei `.devcontainer.json` hat.
- Sie haben diesen Container zugelassen. **Nicht jetzt** gilt, bis Sie Editora neu starten, und
  ebenso der Schritt zurück mit *Container: Werkzeuge dieses Projekts hier ausführen*. Die Auswahl
  des Containers mit *Container: Werkzeuge dieses Projekts in einem Container ausführen…*
  lässt ihn sofort zu.

Editora sucht nach einem Dev-Container, wenn das Projekt geöffnet wird und wenn sein Fenster
wieder in den Vordergrund kommt, höchstens alle 30 Sekunden, sodass ein zwischenzeitlich gestarteter
erkannt wird, sobald Sie zum Fenster zurückwechseln. Meldet die Auswahl, dass keine Container
laufen, prüfen Sie, ob die **Container-Engine** unter Einstellungen → Remote die
Engine nennt, die Sie verwenden (`docker` oder `podman`), und ob diese Ihren Container in einem
Terminal auflistet.

Eine Debug-Sitzung, die ihren Port im Container oder in der WSL-Distribution nicht erreicht,
braucht dort `nc`, `bash` oder `python3`; siehe
[Ports und Debugger](/docs/remote#ports-and-debuggers).

## Ein WSL-Projekt verpasst Änderungen von außen

Windows kann einen Ordner auf der Freigabe `\\wsl.localhost` nicht überwachen. Editora überwacht ein
WSL-Projekt von innerhalb der Distribution, aber nur, solange die
[Werkzeuge des Projekts dort laufen](/docs/remote#tools-in-wsl-windows). Lassen Sie die Distribution
zu, wenn Sie gefragt werden, und installieren Sie darin `inotify-tools`, damit Änderungen sofort
statt innerhalb weniger Sekunden erscheinen. Siehe
[Änderungen von außen in WSL](/docs/remote#outside-changes-in-wsl).

## Shell-Skripte zeigen keine Probleme oder werden nicht formatiert

Der Bash-Sprachserver braucht zwei Hilfsprogramme: **ShellCheck** für
Diagnosen und **shfmt** für Dokument formatieren. Ohne sie sieht ein Skript fehlerfrei aus, und
Dokument formatieren ändert nichts. Ein Banner über dem Skript sagt das,
mit **Installieren**, und die Karte **Bash / Shell** unter **Einstellungen → LSP** sowie
Doctor zeigen, ob jedes davon gefunden wird. Installieren Sie sie mit den Schaltflächen Installieren…
dort oder mit **Installieren: ShellCheck und shfmt** (`install.shellTools`) in der
Palette. Haben Sie **Mit ShellCheck prüfen** oder **Mit shfmt formatieren** auf der
Karte Bash / Shell ausgeschaltet, schalten Sie es wieder ein. Siehe [ShellCheck und shfmt](/docs/shell#shellcheck-and-shfmt).

Läuft ShellCheck, ignoriert aber eine `.shellcheckrc`, liegt die Datei vermutlich in einem
Unterordner des Projekts; ShellCheck liest sie nur aus dem Projektordner oder
darüber. Siehe [Wo ShellCheck .shellcheckrc findet](/docs/shell#where-shellcheck-finds-shellcheckrc).

Ein Skript, bei dem die ShellCheck-Probleme zu fehlen scheinen, während andere ihre zeigen,
ist möglicherweise ein zsh-Skript: ShellCheck kann zsh nicht prüfen, und der Problemzähler
zeigt **Nicht geprüft**. Ein `PKGBUILD` zeigt absichtlich kein SC2034 oder SC2154.

Die eigenen Warnungen des Servers, etwa über ein Hilfsprogramm, das er nicht finden konnte, stehen im
Anwendungsprotokoll (siehe unten).

## Java-Debugging startet nicht oder übernimmt keine Änderungen

Lautet die Statuszeile des Debug-Fensters *Nicht gestartet: Der Import ist fehlgeschlagen*, konnte
der Java-Sprachserver das Maven- oder Gradle-Projekt nicht importieren, daher wurde nichts
gebaut oder gestartet. Die Debug-Konsole listet die Fehler des Imports auf. Korrigieren Sie die
Build-Datei und debuggen Sie erneut. Nennen die Fehler eine Java-Version, wählen Sie unter
**Einstellungen → Build-Werkzeuge** ein anderes **Standard-JDK**.

*Nicht gestartet: Der Build ist fehlgeschlagen* bedeutet, dass das Projekt Kompilierfehler hat; die
Debug-Konsole listet sie auf, mit einem Link zu jeder Zeile.

Meldet ein Speichern während einer Sitzung *Codeänderungen nicht übernommen: Das Programm läuft mit
Java N, aber der Code wurde für Java M gebaut*, läuft das Programm mit einem anderen JDK
als dem, für das der Sprachserver baut. Wählen Sie das JDK des Programms als
**Standard-JDK** oder starten Sie die Debug-Sitzung neu. Mit welchem JDK ein Programm läuft, steht
unter [Build-Werkzeuge](/docs/build-tools).

## Ein Plug-in tut nichts oder verhindert den Start von Editora

Die Zeile eines Plug-ins unter **Einstellungen → Plug-ins** sagt, warum es nicht geladen oder
gestartet wurde, und
[`--disable-plugins`](/docs/cli#flags) startet Editora ohne jedes Plug-in. Siehe
[Plug-ins: Fehlerbehebung](/docs/plugins#troubleshooting).

## Fehler in einem paketierten Build sehen

Eine paketierte App hat keine sichtbare Konsole. Editora erfasst seine Protokollausgaben und nicht
abgefangenen Ausnahmen in einem **Anwendungsprotokoll**. Es ist Editoras eigenes Protokoll, nicht die
Ausgabe eines Programms, das Sie debuggen; diese steht in der Debug-Konsole.

- Öffnen Sie es mit **Einstellungen → Erweitert → Anwendungsprotokoll anzeigen…** oder
  **Ansicht: Anwendungsprotokoll** (`view.debugLog`).
- Es wird außerdem nach `editora-session.log` in Ihrem Konfigurationsordner gespiegelt, sodass es
  einen Absturz für einen Fehlerbericht übersteht. Die vorige Sitzung behält ihre Datei als
  `editora-session.prev.log`, sodass ein erneutes Öffnen von Editora nach einem Absturz das
  Protokoll, das ihn aufgezeichnet hat, nicht löscht. Keine der beiden Dateien landet in einem
  Konfigurationsexport.

Das **Nachrichtenprotokoll** (klicken Sie auf die Meldung in der Statusleiste, oder `view.messageLog`)
behält für die Sitzung den Verlauf der flüchtigen Statusleisten-Meldungen. Das Kontextmenü einer
Meldung hat **Kopieren** (*Nachrichtenprotokoll: Kopieren*, `messageLog.copySelected`); Ctrl+C (⌘C)
oder die Kopier-Tastenfolge Ihrer Tastenbelegung (`M-w` in Emacs) kopiert ebenfalls. Esc oder die
Abbrechen-Tastenfolge Ihrer Tastenbelegung (`C-g` in Emacs) schließt es. *Nachrichtenprotokoll:
Leeren* leert es.

## Ein Problem melden

**Hilfe → Problem melden…** (`help.reportProblem`, auch eine Schaltfläche im Fenster
Anwendungsprotokoll) bereitet aus dem Anwendungsprotokoll dieser und der vorigen Sitzung einen
Fehlerbericht vor. Er führt außerdem die Version von Editora, das Java, mit dem es läuft, Ihr
Betriebssystem und Ihre Plug-ins auf und schließt diesen Block mit einer Zeile *Settings:* ab, die
beschreibt, wie Editora eingerichtet ist: das Design, die Sprache, die Tastenbelegung, der Zoom der
Oberfläche, die Schriftgröße, welche Leisten sichtbar sind und welche Funktionen eingeschaltet sind
(Sprachserver, Debuggen, Git, Plug-ins, KI und so weiter). Diese Zeile enthält keinen Pfad, keine
Adresse und keinen Schlüssel. Bevor Sie den Bericht sehen, ersetzt Editora, was privat aussieht:
Pfade in Ihrem Home-Ordner, Ihren Benutzernamen, E-Mail-Adressen, Zugangsdaten in URLs,
Authentifizierungs-Header und Werte, die wie Tokens aussehen. Das Fenster sagt, wie viele es
ersetzt hat.

Der Bericht wird angezeigt, und Sie können ihn bearbeiten, bevor irgendetwas Ihren Computer verlässt.
Editora sendet nichts von selbst:

- **GitHub-Issue öffnen** kopiert den Bericht und öffnet in Ihrem Browser ein neues Issue, in das er
  bereits eingetragen ist. Ein Bericht, der für den Link zu lang ist, bleibt stattdessen in Ihrer
  Zwischenablage, damit Sie ihn in das Feld *Problem report* des Issues einfügen. Beschreiben Sie, was
  passiert ist, und reichen Sie das Issue dann selbst ein.
- **Kopieren** und **Speichern…** sind für jeden anderen Weg da, ihn zu senden.

Das Issue ist öffentlich, lesen Sie den Bericht also zuerst und löschen Sie alles, was Sie
lieber nicht teilen möchten.

Wenn Editora nicht startet, führen Sie stattdessen `editora --report` aus (siehe
[Kommandozeilen-Optionen](/docs/cli#flags)). Es schreibt denselben Bericht in den aktuellen
Ordner, gibt dessen Pfad und den Link eines neuen Issues aus und öffnet beides. Seine
Zeile *Settings:* stammt aus der Einstellungsdatei und sagt es, wenn diese Datei
nicht gelesen werden kann.

## Nach einem Absturz oder einem unterbrochenen Speichern

- **Ungespeicherte Änderungen.** Wurde Editora nicht normal geschlossen (ein Absturz, ein Kill, eine
  Abmeldung, ein Stromausfall), öffnet der nächste Start **Ungespeicherte Änderungen
  wiederherstellen** mit dem Text jedes Tabs, der ungespeicherte Änderungen hatte. Siehe
  [Wiederherstellung nach Abstürzen](/docs/undo-history#crash-recovery). Öffnen Sie die Liste
  jederzeit erneut mit `file.recoverUnsavedEdits`.
- **Ein Speichern, das nicht fertig wurde.** Manche Dateien werden an Ort und Stelle überschrieben
  statt ersetzt. Während das geschieht, wird ihr vorheriger Inhalt in
  `save-backups/` im Konfigurationsordner gehalten. Hält Editora mittendrin an, zeigt der nächste
  Start einen Dialog **Unvollständiges Speichern**, der die Sicherung nennt und
  **Vorherigen Inhalt wiederherstellen**, **Aktuelle Datei behalten** oder **Später entscheiden**
  anbietet. Aktuelle Datei behalten löscht die Sicherung. Ist die Datei selbst weg, ist die
  Sicherung die einzige verbliebene Kopie, und diese Schaltfläche heißt **Sicherung löschen**.
- **Als Administrator speichern.** Die Datei wird neben sich selbst gesichert
  (`<name>.editora-backup`), bevor sie überschrieben wird, und zurückgelegt, wenn das Schreiben
  fehlschlägt. Lässt sie sich auch nicht zurücklegen, nennt die Statusleiste die Sicherung, und
  das nächste Speichern dieser Datei als Administrator wird abgelehnt, bis Sie sie wiederherstellen
  oder entfernen.
- **Ein Refactoring, das Dateien verschiebt oder löscht.** Wird Editora mitten in einem solchen
  unterbrochen, zeigt das erneute Öffnen des Projekts einen Dialog **Unterbrochenes
  Refactoring**, der die beiseitegelegten Dateien auflistet und anbietet, sie
  zurückzulegen.
- **Eine beschädigte Konfigurationsdatei.** Eine Konfigurationsdatei, die beim Start leer oder
  unlesbar ist, wird nach `<name>.corrupt.bak` kopiert und in der Statusleiste gemeldet,
  statt stillschweigend zurückgesetzt zu werden. Siehe
  [Konfiguration](/docs/configuration#safety-copies).

## Zwei Editoren zeigen unterschiedliche Einstellungen

Zwei Editora-Prozesse mit demselben Konfigurationsordner (der zweite mit
`--new-instance` gestartet) überschreiben nicht gegenseitig ihre Daten, aber jeder liest die
Änderungen des anderen erst beim Start. Starten Sie den neu, der veraltet wirkt. Siehe
[Konfiguration](/docs/configuration#two-editors-on-one-config-folder).

## Die Einstellungssynchronisierung zeigt „Sync ⚠“

Das Segment in der Statusleiste bedeutet, dass die letzte automatische Synchronisierung
fehlgeschlagen ist; klicken Sie darauf, um **Einstellungen → Synchronisierung** zu öffnen, wo die
Zeile Status den Grund nennt. Automatische Synchronisierungen fragen nie nach Zugangsdaten, daher
schlägt ein Repository, das ein Passwort oder eine SSH-Passphrase braucht, fehl, bis ein
Credential-Helper oder ein SSH-Agent sie liefern kann. Führen Sie
**Einstellungssynchronisierung: Jetzt synchronisieren** (`sync.now`) aus, um es mit Ihrem
Credential-Helper zu versuchen. Siehe
[Einstellungssynchronisierung](/docs/settings-sync#credentials-and-failures).

## Eine Datei zeigt falsche Zeichen

Editora liest eine Datei als UTF-8, sofern nicht eine Byte-Order-Mark oder eine `charset`-Regel in
einer `.editorconfig` etwas anderes sagt. Eine Datei in einer anderen Kodierung öffnet sich trotzdem,
ohne Bytes zu verlieren, aber ihr Text mit Akzenten oder in nicht lateinischer Schrift kann
verstümmelt aussehen, und die Kodierung in der Statusleiste wird in der Warnfarbe gezeichnet.
Klicken Sie darauf und wählen Sie **Mit Kodierung erneut öffnen…** mit der tatsächlichen Kodierung der
Datei (Shift_JIS, windows-1251, GBK und so weiter). Editora merkt sich die
Wahl für diese Datei. Siehe [Dateikodierungen](/docs/workspace#file-encodings).

## Leistung

Editora soll auch bei großen Dateien reaktionsfähig bleiben. Es verzichtet bei einer Datei ab diesen
Größen auf die aufwendigen Funktionen und sagt das:

| Eine Datei mit | Öffnet sich |
| --- | --- |
| 50.000 Zeilen oder mehr | Mit allem außer ihrem Sprachserver, sofern die Sprache ihn nicht länger behält (siehe [Sprachserver](/docs/lsp)); **Einstellungen → Editor → Leistung** legt diese Zeilenzahl fest |
| 200.000 Zeilen oder mehr, oder 16 MB oder mehr | Im Modus für große Dateien und im [Ansichtsmodus](/docs/editing#read-only-and-view-mode), ohne Hervorhebung, Faltung, Struktur, Rechtschreibprüfung, Minimap, Rückgängig und Sprachserver; die Statuszeile listet, was aus ist, und das Fenster Struktur sagt, warum es leer ist |
| Eine Zeile mit einer Million Zeichen oder mehr, oder minifizierter Code | Im [Ansichtsmodus](/docs/editing#read-only-and-view-mode), mit dem Grund |
| Etwa 50 MB oder mehr | Schreibgeschützt, mit begrenztem Laden |
| Mehr als der verbleibende Speicher (typischerweise eine zweite oder dritte sehr große Datei) | Schreibgeschützt, als Ausschnitt ihres ersten Teils; schließen Sie andere große Tabs und öffnen Sie sie erneut, um sie zu bearbeiten |

Eine Datei, die aus einem dieser Gründe im Ansichtsmodus ist, bearbeiten Sie mit **Bearbeitung
aktivieren**; die Statusleiste meldet dann **Bearbeitbar, ohne Rückgängig**, solange Rückgängig aus ist.

Innerhalb einer Datei:

| Was | Wirkung |
| --- | --- |
| Eine Zeile mit mehr als 20.000 Zeichen | Keine Syntaxhervorhebung; der Rest der Datei wird hervorgehoben |
| Eine Zeile mit 2.000 Zeichen oder mehr und mehr als 400 Tokens, oder eine, deren Einfärbung zu lange dauert | Ohne Hervorhebung angezeigt |
| Eine Zeile mit 10.000 Zeichen oder eine lange Folge ohne Leerzeichen (minifizierter Code, ein eingebettetes Bild) | Die Datei öffnet sich ohne Umbruch, auch wenn der [Zeilenumbruch](/docs/editing#word-wrap) eingeschaltet ist; *Ansicht: Zeilenumbruch umschalten* bricht sie trotzdem um |
| Suchen in einer sehr großen Datei | Sucht im Hintergrund und hält höchstens 100.000 Treffer um den aktuellen herum, sodass die Zählung „N von 100.000+“ lauten kann; Weiter, Zurück, Ersetzen und Alle ersetzen erreichen trotzdem jeden Treffer |

Wenn sich Bearbeiten oder Scrollen schwerfällig anfühlt:

- Prüfen Sie, ob ein Sprachserver beschäftigt ist (der LSP-Ladebalken).
- Probieren Sie den **einfachen UI-Modus** (`view.toggleSimpleMode`), der den Rand,
  die Minimap und die schwereren Funktionen weglässt.
- Die nativen Builds setzen zurückhaltende Heap- und GC-Optionen und enthalten einen AOT-Klassencache
  für einen schnelleren Start; fehlt der Cache, wird einfach normal gestartet.

### Das ganze Fenster hängt nach (Menüs, Scrollen, Tippen)

[Aktivität](/docs/activity) zeigt, wohin die Zeit geht: die **Verzögerung des UI-Threads**, Editoras
eigene CPU-Last und ob ein Sprachserver, ein Build oder ein Plug-in gerade beschäftigt ist.

Fühlt sich alles langsam an, nicht nur eine Datei, zeichnet Editora vielleicht auf der CPU. Es
fordert bei JavaFX zuerst die GPU an; kann diese nicht starten, fällt JavaFX auf
Software-Rendering zurück. Editora meldet das dann einmal in der Statusleiste, die Zeile
**Grafikdarstellung** in [Doctor](#doctor) zeigt **Software (CPU)**, und
Menüs öffnen sich ohne Schatten, dessen Neuzeichnen auf der CPU teuer ist.

Unter Linux ist die übliche Ursache ein Grafiktreiber, der ohne Neustart aktualisiert wurde: Die
Bibliotheken des Treibers passen nicht mehr zum noch geladenen Kernelmodul, und OpenGL
kann nicht starten. `nvidia-smi` meldet dann `Driver/library version mismatch`.
Starten Sie den Computer neu. Ein entferntes X-Display (`ssh -X`), eine virtuelle Maschine ohne
3D-Beschleunigung oder ein fehlender Treiber verursachen es ebenfalls. Um JavaFX' eigenen Grund zu
sehen, starten Sie Editora aus einem Terminal mit `-Dprism.verbose=true` in seinen Java-Optionen.

## Die Konfiguration zurücksetzen oder isolieren

- **Auf Standard zurücksetzen** unter **Einstellungen → Erweitert** setzt jede Einstellung zurück,
  einschließlich der Wahl der Tastenbelegung, die wieder zu Emacs wird. Der Text-Zoom bleibt erhalten,
  und Ihre Tastenneubelegungen bleiben bei der Tastenbelegung gespeichert, in der Sie sie vorgenommen
  haben, sodass sie wieder gelten, wenn Sie zu ihr zurückwechseln.
  Die bisherigen Einstellungen werden zuerst als
  `settings.json.before-reset-<date>.bak` im Konfigurationsordner gespeichert, und die Statusleiste
  nennt die Datei; kopieren Sie sie bei geschlossenem Editora zurück über `settings.json`, um das
  Zurücksetzen rückgängig zu machen.
- **Konfiguration exportieren…** packt den aktiven Konfigurationsordner als ZIP für eine Sicherung
  oder einen Fehlerbericht.
- Starten Sie mit `--dev` oder `--config-dir <path>`, um eine separate Konfiguration zu verwenden, ohne
  Ihre alltägliche anzurühren. Siehe [Konfiguration](/docs/configuration) und die
  [Kommandozeilen-Referenz](/docs/cli).

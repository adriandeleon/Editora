---
title: Server-Log-Viewer
description: "Logdateien mit Farben nach Schweregrad, eine Schaltfläche Folgen, die Log-Rotation übersteht, riesige Logs am Ende geöffnet und Live-Filter nach Level und Text."
source: 18b5e39a9d8f
---

Öffnen Sie eine Logdatei, und Editora wechselt in einen eigenen Log-Modus, der zum
Lesen von Serverausgaben gemacht ist. Er ist **standardmäßig eingeschaltet** (Einstellungen → Editor → Logs; umschalten
mit *Ansicht: Log-Viewer umschalten*).

![Ein Log mit Stacktraces im Ansichtsmodus: ERROR-Einträge rot getönt, Stackframes aus Java, Python und Node und die Steuerleiste des Logs mit einem Level-Filter und einem Textfilter](/screenshots/features/log-viewer.png "Eine Logdatei im Log-Viewer, mit dem Level- und dem Textfilter der Steuerleiste.")

## Welche Dateien als Log geöffnet werden

Eine Datei öffnet sich im Log-Modus, wenn ihr Name sagt, dass sie ein Log ist:

- `*.log`.
- Rotierte Logs: `app.log.1`, `app.log.2026-10-06` und Namen, die auf `.old` oder `.bak` enden.
- Namen im Apache-Stil: `access_log`, `error_log`, auch mit einer Rotationsnummer.
- `syslog`, `dmesg`, `catalina.out` und `nohup.out`, auch mit einer Rotationsnummer
  (`syslog.1`).

Ein Log, das logrotate komprimiert hat (`app.log.2.gz`, `syslog.3.gz`), öffnet sich ebenfalls,
entpackt und schreibgeschützt, sodass Sie es wie jedes Log filtern können, ohne es vorher
auszupacken. Bis zu 16 MB davon werden angezeigt; bei einem größeren sind das die letzten 16 MB,
also die neuesten Zeilen. Jede andere `.gz`-Datei öffnet sich ebenfalls entpackt und schreibgeschützt.
Folgen ist für ein komprimiertes Log nicht verfügbar, da es nicht mehr wächst. Archive
aus mehreren Dateien (`.tar.gz`, `.zip`) öffnen sich nicht auf diese Weise.

Eine reine Textdatei, deren Name es nicht entscheidet, etwa `server.out`,
`worker.err` oder eine Datei ohne Endung (wie die meisten in `/var/log`), wird
am Inhalt geprüft: Sie öffnet sich als Log, wenn genug ihrer ersten Zeilen ein Level tragen oder
mit einem Zeitstempel beginnen.

Für alles andere zeigt **Log: Als Log anzeigen** (`log.viewAsLog`) die aktuelle Datei
als Log. Der Befehl ist ein Umschalter: Führen Sie ihn erneut aus, um zur normalen Ansicht zurückzukehren. Editora
merkt sich die Wahl für diese Datei, auch wenn Sie eine Datei ausschalten, die
an ihrem Inhalt erkannt wurde.

## Hervorhebung nach Schweregrad

Zeilen werden nach Level eingefärbt (ERROR / WARN / INFO / DEBUG / TRACE, wobei FATAL
wie ERROR dargestellt wird), sowohl in der Zeile als auch
als **Balken am linken Rand**, der selbst bei riesigen Logs funktioniert. Erkannt werden gängige
Formate: Logback / Log4j, `java.util.logging`, syslog, nginx, strukturiert / JSON,
zerolog und Access-Logs.

Außerdem erkannt werden:

- Der **.NET-Konsolenlogger** (`trce:`, `dbug:`, `info:`, `warn:`, `fail:`,
  `crit:`).
- Ein **kleingeschriebenes Level nach einem Zeitstempel** (`2026-10-06T12:00:00Z error …`).
- **syslog-Zeilen mit einem Level-Präfix in der Meldung** (`… sshd[123]: error: …`).
- **klog** (Kubernetes), wo das Level der erste Buchstabe der Zeile ist
  (`E1006 12:00:00.000000 …`).
- **Numerische Level von pino / bunyan** (`"level":50`).
- Ein **JSON-Level-Schlüssel irgendwo in der Zeile** (`level`, `lvl`, `severity`,
  `levelname`), da die Schlüssel eines JSON-Eintrags in beliebiger Reihenfolge kommen.
- **Access-Logs** nach Statuscode: 5xx als Fehler, 4xx als Warnung.

Innerhalb einer Zeile bekommen die Teile eigene Farben: der Zeitstempel, das Level,
die Prozess-ID von Spring Boot und `---`, ein Thread in Klammern, der Logger, die
Exception-Klassen, die eine Meldung nennt, `Caused by:` und ein Stackframe mit seiner
Position `File.java:12`. Die Konsolen Ausführen und Ausgabe färben Programmausgaben
genauso ein und filtern sie mit derselben Leiste (siehe
[Programme ausführen](/docs/run-debug)).

Außerhalb dieser Positionen muss ein Level-Wort großgeschrieben sein, damit das Wort „error“
in einer Meldung keine INFO-Zeile umfärbt. Eine Zeile ohne Level, etwa ein
Stacktrace-Frame, gehört zum Eintrag darüber und übernimmt dessen Farbe.

### Warnungen und Fehler auf der Bildlaufleiste

Ein schmaler Streifen über der Bildlaufleiste markiert jede WARN-Zeile in Bernstein und jede
ERROR- oder FATAL-Zeile in Rot, wobei das ganze Log auf ihre Höhe abgebildet wird, sodass Sie
sehen, wo die Probleme liegen, ohne zu scrollen. Fahren Sie mit der Maus über eine Markierung, um ihre Zeile zu lesen, und
klicken Sie darauf, um dorthin zu springen. Ist ein Filter aktiv, markiert der Streifen die Zeilen, die der Filter
behalten hat. Ein Stacktrace wird einmal markiert, an der ersten Zeile seines Eintrags.

## Die Steuerleiste

Der Log-Modus fügt über dem Text eine Leiste mit diesen Bedienelementen hinzu, alle mit Tab erreichbar:

- Eine beschriftete Schaltfläche **Folgen**.
- Eine **Level-Liste**: *Alle Level*, *Trace und höher*, *Debug und höher*, *Info und höher*,
  *Warn und höher*, *Error und höher* und *Nur Fatal*.
- Ein **Filterfeld** für die Einträge, die angezeigt werden sollen.
- Ein **Ausblendfeld** für die Einträge, die ausgeblendet werden sollen.
- **Aa**, womit beide Felder Groß-/Kleinschreibung beachten.

Während ein Filter aktiv ist, zeigt die Leiste, wie viel vom Log sichtbar ist, zum Beispiel
*65 von 185 Zeilen*. **Log: Zum Filter** (`log.focusFilter`) setzt die Tastatur in
das Filterfeld, und Escape kehrt zum Log zurück. Solange die Tastatur in der
Leiste ist, schaltet die Taste für Groß-/Kleinschreibung der Suche **Aa** ein und aus.

Die Leiste und die Befehle der Palette zeigen denselben Zustand: Ein Level oder Muster, das
mit **Log: Nach Level filtern**, **Log: Nach Muster filtern** oder **Log: Passende
Einträge ausblenden** gesetzt wurde, erscheint in der Leiste.

## Folgen und große Logs

- **Folgen** (`tail -f`): Die Schaltfläche Folgen in der Steuerleiste streamt neue Zeilen,
  während die Datei wächst, und scrollt automatisch ans Ende. Sie streamt weiter, auch während
  der Puffer schreibgeschützt ist.
- **Am Ende öffnen**: Sehr große Logs öffnen sich schreibgeschützt am Ende, damit Sie nicht
  warten, bis eine Datei von mehreren Gigabyte von oben geladen ist.

Logs öffnen sich standardmäßig im **Ansichtsmodus** (schreibgeschützt mit einem Banner *Bearbeitung aktivieren*),
da sie zum Lesen gedacht sind.

### Was Folgen tut, während Sie lesen

Neue Zeilen werden angehängt, ohne den Cursor zu bewegen oder Ihre Auswahl aufzuheben. Die
Ansicht bleibt nur am Ende verankert, solange Sie am Ende sind; scrollen Sie zum Lesen nach oben, und
sie bleibt, wo Sie sind. Wenn Sie Folgen pausieren und wieder einschalten, geht es dort weiter, wo
es aufgehört hat, sodass dazwischen geschriebene Zeilen nicht übersprungen werden.

Ein Log, dem gefolgt wird, löst die Abfrage „Datei auf der Festplatte geändert“ nicht aus, und
verfolgte Zeilen werden nicht als Bearbeitungen aufgezeichnet: Der Tab wird nicht ungespeichert, und Rückgängig
entfernt sie nicht.

Folgen ist nur für lokale Dateien verfügbar.

### Rotation

Folgen läuft über eine Log-Rotation hinweg weiter. Wird die Datei per Umbenennen weggeschoben oder
gekürzt, wartet Folgen, solange die Datei fehlt, liest dann die neue Datei von
ihrem Anfang und zeigt sie anstelle der alten. Die Statusleiste meldet, dass das Log
rotiert wurde.

Haben Sie ungespeicherte Änderungen in das Log getippt, ersetzt eine Rotation sie nicht.
Folgen stoppt stattdessen, mit einer Meldung, dass es angehalten hat, um Ihre Änderungen zu behalten.

### Die Grenze von 12 MB für Folgen

Um den Speicher zu begrenzen, fügt Folgen höchstens **12 MB** zu dem hinzu, was der Tab beim Start von Folgen
enthielt. Die Grenze zählt nur, was Folgen anhängt, sodass ein großes Log, das
bereits offen war, seinen Anfang behält. Sobald der angehängte Text die Grenze überschreitet, werden die ältesten
Zeilen verworfen, und die Steuerleiste vermerkt *ältere Zeilen verworfen*.

Ein Tab, der Zeilen verworfen hat, enthält nur das Ende des Logs, daher verweigert Editora das
Speichern: Speichern würde die Datei auf der Festplatte kürzen.

## Live-Logs von anderen Orten

**Log: Log-Stream öffnen…** (`log.openStream`) zeigt ein Log, das ein Befehl
fortlaufend ausgibt, in einem neuen schreibgeschützten Tab mit den Level-Farben, Filtern
und Folgen des Log-Viewers. Wählen Sie, woher es kommt:

| Quelle | Was ausgeführt wird | Was Sie eingeben |
| --- | --- | --- |
| Container… | `docker logs -f --tail 1000` (oder die in den Einstellungen gesetzte Container-Engine) | einen laufenden Container, aus einer Liste gewählt |
| Kubernetes… | `kubectl logs -f --tail=1000` | `pod/name`, `deploy/api -n shop` |
| systemd-Unit… | `journalctl -f -n 1000 -o short-iso -u` | `nginx` |
| Datei über SSH… | `ssh host tail -n 1000 -F path` | `user@host:/var/log/app.log` |
| Befehl… | der Befehl, den Sie eingeben | `docker compose logs -f api` |

Jede Quelle beginnt mit den letzten 1000 Zeilen. Ein Befehl und eine systemd-Unit laufen dort, wo
die Werkzeuge des Projekts laufen, also bei einem Remote-Projekt auf dem Server; die anderen
laufen auf diesem Computer. Datei über SSH verwendet das `ssh` Ihres Systems mit
`BatchMode=yes` und braucht daher einen Schlüssel oder einen Agenten, kein Passwort.

Folgen aus pausiert den Tab: Der Befehl läuft weiter, und seine neuen Zeilen warten
(bis zu 12 MB), bis Sie wieder folgen. Das Schließen des Tabs beendet den Befehl. Wenn
der Befehl endet, meldet die Statusleiste das mit seinem Exit-Code.

## Zusammenfassung eines Logs

**Log: Zusammenfassen** (`log.summarize`) öffnet einen Markdown-Bericht über das aktive Log
in einem neuen Tab, und zwar über das ganze Log, auch während ein Filter aktiv ist:

- Wie viele Zeilen und Einträge es hat und welchen Zeitraum es abdeckt.
- Wie viele Einträge es auf jedem Level gibt.
- Einträge über die Zeit: eine Zeile je Intervall (von einer Sekunde bis zu einem Tag, so gewählt, dass
  es höchstens 40 Zeilen sind), mit der Zahl der Warnungen oder Fehler darunter
  und einem Balken, der die Häufungen auf einen Blick zeigt.
- Die häufigsten Meldungen, gezählt nach ihrer *Vorlage*: der Zeile ohne ihren
  Zeitstempel und mit maskierten Zahlen, Hex-IDs, UUIDs und Werten in Anführungszeichen,
  sodass `user 41 timed out after 3000 ms` und `user 7 timed out after 2500 ms`
  als eine zählen. Zu jeder gibt es die Zeile, in der sie zuerst vorkommt.
- Die längsten Pausen: die größten Lücken zwischen einer Zeile mit Zeit und der nächsten,
  mit ihren Zeilennummern.

Der Bericht ist eine gewöhnliche Markdown-Datei: Zeigen Sie seine Vorschau an, bearbeiten Sie ihn oder speichern Sie ihn,
um ihn zu behalten.

![app.log.1 Zusammenfassung.md im Vorschaumodus neben dem eigenen Tab des Logs: eine Tabelle mit 20 Zeilen, 9 Einträgen, der ersten und letzten Zeit und einem Zeitraum von 1 min 58 s, dann eine Level-Tabelle, die FATAL-, ERROR-, WARN- und INFO-Einträge zählt](/screenshots/docs/log-summary.png "Log: Zusammenfassen an einem kurzen Anwendungslog.")

## Logs zusammenführen

**Log: Logs zusammenführen…** (`log.mergeLogs`) öffnet zwei oder mehr Logdateien als eine,
schreibgeschützt, mit ihren Einträgen in der Reihenfolge, in der sie geschrieben wurden: das Log einer API
und das ihrer Datenbank oder derselbe Dienst auf zwei Rechnern. Jede Zeile hat am rechten Rand einen
Streifen in der Farbe ihrer Datei und den Namen der Datei daneben.

Editora ordnet Einträge nach ihren Zeitstempeln ein (siehe **Zeiten** unten), sodass ein Stacktrace
bei der Zeile bleibt, die ihn protokolliert hat. Jede Datei behält ihre eigene Reihenfolge: Eine
Zeile, die ein Thread etwas verspätet geschrieben hat, wird nicht vor die Zeilen darüber gezogen.
Haben zwei Einträge dieselbe Zeit, kommt die zuerst gewählte Datei zuerst. Zeilen
vor dem ersten Zeitstempel einer Datei haben keine Zeit und stehen oben. Ein komprimiertes
Log (`.gz`) wird entpackt gelesen, und von einer großen Datei werden die letzten 16 MB verwendet.

Der zusammengeführte Tab lässt sich filtern, durchsuchen und Problem für Problem durchgehen wie jedes Log.

## Live-Filter

Filtern Sie beim Tippen nach einer **Level-Untergrenze**, einem Muster für Einträge, die **angezeigt** werden, und einem
Muster für Einträge, die **ausgeblendet** werden. Jedes Muster ist ein regulärer Ausdruck oder eine
wörtliche Teilzeichenkette, wenn es kein gültiger ist. Ein Stacktrace erbt das Level seines
Eintrags, sodass eine Exception sichtbar bleibt, wenn Sie auf `WARN` und höher filtern.

Muster ignorieren Groß-/Kleinschreibung, außer wenn **Aa** eingeschaltet ist. Ist ein Muster kein gültiger regulärer
Ausdruck, bekommt das Feld einen bernsteinfarbenen Rahmen, und sein Tooltip sagt, dass es als
reiner Text verglichen wird. Um mehrere Dinge anzuzeigen oder auszublenden, fassen Sie sie mit `|` in einem Muster
zusammen: `timeout|refused`.

Während ein Filter Einträge nach einem Muster anzeigt, werden seine Treffer in den
sichtbaren Zeilen hervorgehoben, so wie die Suche ihre Treffer hervorhebt.

Jedes Log behält seine Level-Untergrenze und seine Muster: Wenn Sie es erneut öffnen, in dieser
Sitzung oder der nächsten, öffnet es sich so gefiltert, wie Sie es verlassen haben. Setzen Sie den
Filter zurück, und es öffnet sich wieder vollständig.

### Nach Einträgen filtern

Ein Filter behält oder verbirgt ganze **Einträge**, nicht einzelne Zeilen. Ein Eintrag ist eine Zeile
mit einem Level plus die Zeilen ohne Level danach, etwa ein Stacktrace.

- Die Level-Untergrenze behält einen Eintrag, wenn seine erste Zeile auf oder über dem Level liegt.
- Ein Muster, das auf **irgendeine Zeile** eines Eintrags passt, zeigt ihn ganz an. Ein Treffer in
  einem Stacktrace bringt die Zeile mit, die sagt, was fehlgeschlagen ist, und eine getroffene ERROR-Zeile
  behält ihren Stacktrace.

Das Ausblendmuster wirkt ebenfalls auf Einträge:

- Passt die **erste Zeile** eines Eintrags, wird der ganze Eintrag ausgeblendet, samt
  Stacktrace. `HealthCheck` blendet die Health-Check-Einträge aus.
- Jede **andere Zeile**, die passt, wird für sich allein ausgeblendet. `at org.springframework`
  kürzt einen Stacktrace und lässt den Fehler stehen, zu dem er gehört.
- Ausblenden hat Vorrang: Ein Eintrag, auf den beide Muster passen, wird ausgeblendet.

Ein Eintrag wird nach seiner ersten Zeile beurteilt, nicht nach einer Zeile weiter unten, damit ein
verfolgtes Log einen neuen Eintrag zeigen kann, sobald er ankommt.

### Ein Muster, das zu lange braucht

Manche Muster, etwa `(a+)+$` oder `(.*a){20}`, können bei einer Zeile, auf die sie
fast passen, Minuten brauchen. Editora bricht den Vergleich einer Zeile nach 50 ms ab und wertet sie als nicht
passend. Nach drei solchen Zeilen verwendet es das Muster nicht mehr, und die Leiste meldet
*Muster bei einigen Zeilen zu langsam*. Ändern Sie das Muster, um wieder zu filtern.

Gefilterte Zeilen behalten ihre echten Zeilennummern in der Randspalte, und das Anwenden oder
Zurücksetzen eines Filters lässt Sie auf der Zeile, auf der Sie waren. Filtern funktioniert zusammen
mit Folgen: Neue Einträge werden gefiltert, sobald sie ankommen.

## Zeiten

Editora liest die Zeit, zu der jede Zeile geschrieben wurde, aus ihrem Zeitstempel: ISO- und
Logback-Daten (`2026-11-24 10:05:30,123`, `2026-11-24T10:05:30Z`), Tomcats
`24-Nov-2026 10:05:30.123`, syslogs `Nov 24 10:05:30`, klogs
`I1124 10:05:30.000000`, das `[24/Nov/2026:10:05:30 +0000]` eines Access-Logs und
`time`, `timestamp` oder `ts` einer JSON-Zeile, als Text oder als Epoch-Zahl. Eine Zeile
ohne Zeitstempel, etwa ein Stacktrace-Frame, wurde zur Zeit der Zeile
darüber geschrieben. Eine Zeit ohne Zone gilt in der Zone Ihres Computers, und ein syslog-Datum
ohne Jahr gilt im aktuellen Jahr.

- **Log: Gehe zu Zeit…** fragt nach einer Zeit und springt zur ersten Zeile, die zu dieser Zeit
  oder später geschrieben wurde. Geben Sie eine Uhrzeit ein (`10:05`, `10:05:30.250`), die am Datum der
  Cursorzeile gilt, oder ein volles Datum mit Uhrzeit.
- **Log: Nach Zeit filtern…** zeigt nur die Einträge, die zwischen zwei Zeiten geschrieben wurden:
  `10:05 - 10:20`, `2026-11-24 22:00 .. 2026-11-25 02:00`. Lassen Sie eine Seite leer,
  wenn es dort keine Grenze geben soll (`10:05 ..`). Das Ende umfasst alles, was es nennt, daher
  reicht `10:20` bis 10:20:59. Die Steuerleiste zeigt den Zeitraum neben der Zeilenzahl.
- **Log: Ab Cursorzeile zeigen** und **Log: Bis Cursorzeile zeigen** setzen ein Ende
  des Zeitraums auf die Zeit der Zeile am Cursor.
- **Log: Zeitraum entfernen** entfernt den Zeitraum und behält den Rest des Filters;
  **Log: Filter zurücksetzen** entfernt alles.

Der Zeitraum wirkt zusammen mit der Level-Untergrenze und den Mustern: Ein Eintrag muss
alle passieren. Zeilen vor dem ersten Zeitstempel haben keine Zeit, daher blendet ein Zeitraum
sie aus.

## Befehle

In einem Log gehen **Nächstes Problem** und **Vorheriges Problem** die Zeilen mit
Level Warnung oder höher durch, da ein Log keinen Sprachserver hat, der Probleme meldet.
Die Tasten sind F8 und Shift+F8, F2 und Shift+F2 in den IntelliJ-Tastenbelegungen und
`M-g M-n` und `M-g M-p` in Emacs.

| Aktion | Befehl | Standardtaste |
| --- | --- | --- |
| Folgen umschalten (tail -f) | `log.toggleFollow` | Ctrl+Alt+Shift+L (macOS: ⌥⌘⇧L; Emacs: `C-c C-l t`) |
| Das Filterfeld fokussieren | `log.focusFilter` | Ctrl+Alt+Shift+F (macOS: ⌥⌘⇧F; Emacs: `C-c C-l f`) |
| Nach Level filtern | `log.setLevelFilter` | |
| Nach Muster filtern | `log.setRegexFilter` | |
| Einträge ausblenden, die auf ein Muster passen | `log.setHideFilter` | |
| Den Filter zurücksetzen | `log.clearFilter` | |
| Zur ersten Zeile zu einer Zeit springen | `log.goToTime` | |
| Nach Zeitraum filtern | `log.setTimeRange` | |
| Ab / bis zur Zeit der Cursorzeile zeigen | `log.showFromCaret` / `log.showUpToCaret` | |
| Den Zeitraum entfernen | `log.clearTimeRange` | |
| Ein Live-Log aus einem Container, Pod, einer Unit, über SSH oder aus einem Befehl öffnen | `log.openStream` | |
| Das Log zusammenfassen (Level, Verlauf über die Zeit, wiederholte Meldungen, Pausen) | `log.summarize` | |
| Mehrere Logs nach Zeit zu einem zusammenführen | `log.mergeLogs` | |
| Nächste / vorherige Zeile mit Level Warnung oder höher (**Log: Nächste Warnung oder nächster Fehler**, **Log: Vorherige Warnung oder vorheriger Fehler**) | `log.nextError` / `log.previousError` | Nächstes / Vorheriges Problem |
| Die Datei als Log anzeigen oder damit aufhören (Umschalter) | `log.viewAsLog` | |
| Die Funktion ein-/ausschalten | `view.toggleLogViewer` | |

---
title: Bereitstellungen
description: "Ein Projekt auf diesem Rechner behalten und es auf einem SSH-Host ausführen, bauen und debuggen, wobei vor jeder Ausführung das Geänderte dorthin kopiert wird."
source: 9f595f4f2f43
---

Eine **Bereitstellung** lässt Sie an einem Projekt auf diesem Rechner arbeiten und seine
Programme auf einem anderen ausführen: einem Server mit der Datenbank, einem GPU-Rechner oder einem Rechner
mit dem richtigen Betriebssystem oder der richtigen Architektur. Die Quellen bleiben hier, zusammen
mit Ihren Sprachservern, Git und dem lokalen Verlauf. Vor einer Ausführung kopiert Editora,
was sich im Projekt geändert hat, in einen Ordner auf einem **SSH-Host** und führt dann die
Konfiguration **dort, in dieser Kopie** aus.

Es ist das Gegenstück zu einem [Remote-Ordner](/docs/remote), bei dem das Projekt selbst
auf dem Host liegt und Sie es über SFTP bearbeiten. Verwenden Sie einen Remote-Ordner, wenn die Dateien
auf den Host gehören. Verwenden Sie eine Bereitstellung, wenn sie hierher gehören und nur das Programm
dort laufen muss.

Eine Bereitstellung verwendet dieselbe SSH-Verbindung, dieselben Anmeldungen, Hostschlüssel und
dieselbe [Erlaubnis zum Ausführen von Befehlen](/docs/remote#allowing-a-host-to-run-commands) wie ein
Remote-Ordner. Auf dem Host wird nichts installiert, und dieser Rechner braucht weder
`ssh` noch `rsync`.

## Eine einrichten

Die Bereitstellungen eines Projekts stehen im Fenster **Bereitstellungen**: **Ausführen →
Bereitstellung → Bereitstellungen bearbeiten…** (`deploy.edit`) oder **Bereitstellungen…** neben
**Ausführen auf** im Fenster Ausführungskonfigurationen. **Hinzufügen** erstellt eine und **Entfernen**
löscht eine. Jedes Feld wird gespeichert, wenn Sie es verlassen; es gibt keine Schaltfläche Speichern.

| Feld | Was es enthält |
| --- | --- |
| **Name** | Wie Ausführungskonfigurationen und Befehle sich auf sie beziehen. Sie umzubenennen, benennt sie in jeder Konfiguration um, die sie verwendet. |
| **Host**, **Port** | Der SSH-Server. **Aus gespeicherter Site** füllt Host, Port, Benutzer, Authentifizierung und Schlüsseldatei aus einer Ihrer [gespeicherten Sites](/docs/remote#saved-sites) und den Ordner aus dem letzten Pfad der Site, wenn der Ordner noch leer ist. |
| **Benutzer** | Das Konto auf dem Host. |
| **Authentifizierung**, **Schlüsseldatei** | Ihre Standardschlüssel in `~/.ssh`, eine bestimmte Schlüsseldatei oder ein Passwort, wie bei einem [Remote-Ordner](/docs/remote#authentication). Ein Passwort oder eine Passphrase wird beim Öffnen der Verbindung abgefragt und nie gespeichert. |
| **Ordner auf dem Host** | Ein absoluter Ordner, der die Kopie enthält, etwa `/home/you/apps/project`. Er wird bei der ersten Bereitstellung erstellt, falls er fehlt. Ein Ordner, der sich nicht verwenden lässt, wird schon beim Tippen markiert ([siehe unten](#what-a-deploy-never-does)). |
| **Auslassen** | Muster für Dateien, die nicht gesendet werden sollen, eines pro Zeile ([siehe unten](#what-is-sent)). |
| **Optionen** | **Nur senden, was Git verfolgt oder verfolgen würde (.gitignore)**, **Aus dem Projekt gelöschte Dateien entfernen** und **Beim Speichern hochladen**. Die ersten beiden sind bei einer neuen Bereitstellung an. |

![Das Fenster Bereitstellungen mit einer Bereitstellung, staging: Host staging.example.com, Port 22, Benutzer ada, automatische Authentifizierung, Ordner auf dem Host /srv/apps/shelf, eine leere Liste Auslassen und die Kontrollkästchen unter Optionen, mit den Schaltflächen Jetzt bereitstellen und Schließen](/screenshots/docs/deployments.png "Eine ausgefüllte Bereitstellung auf einen Staging-Host.")

Bereitstellungen gehören zu einem Projekt auf diesem Rechner. In einem Remote-Projekt oder im
Fenster „Kein Projekt“ sagen die Bereitstellungsbefehle, dass Sie das Fenster eines lokalen Projekts
öffnen sollen.

## Auf einer Bereitstellung ausführen

Im Fenster **Ausführungskonfigurationen** (`run.editConfigs`) wählt **Ausführen auf**,
wo eine Konfiguration läuft: **Diesem Rechner** (die Vorgabe) oder eine der
Bereitstellungen des Projekts. Auswahllisten, die Konfigurationen auflisten, etwa **Ausführen: Ausführungskonfiguration…**,
zeigen sie hinter dem, was die Konfiguration startet:
*com.example.App · auf app-server*.

Wenn Sie eine Konfiguration, die auf einer Bereitstellung läuft, mit **Ausführen** starten, macht Editora Folgendes:

1. Es speichert jede bearbeitete Datei des Projekts.
2. Es stellt bereit: Es kopiert, was sich geändert hat, in den Ordner der Bereitstellung. Die Ausführungskonsole
   zeigt den Fortschritt, und ihre erste Zeile ist die Zusammenfassung der Bereitstellung, etwa
   *Bereitgestellt nach app-server: 3 gesendet, 1 entfernt, 412 aktuell*. Stoppen bricht die
   Bereitstellung nach der gerade gesendeten Datei ab.
3. Es führt den [Schritt vor dem Start](/docs/run-debug#a-step-before-the-launch) der Konfiguration
   und dann das Programm auf dem Host aus, in der Kopie.

Ein weiteres Ausführen, während einer dieser Schritte läuft, wird abgelehnt und lässt die
Bereitstellung und den Start, wie sie sind: Stoppen bricht sie weiterhin ab.

Das Programm läuft so, wie es in einem [Remote-Projekt](/docs/run-debug#running-on-a-remote-host) laufen würde:
mit den Interpretern, dem JDK, den Werkzeugen und der Anmeldeumgebung des Hosts und mit Ausgabe,
Eingabe und Stoppen über dieselbe Verbindung. Ein Skript, ein Arbeitsverzeichnis oder
ein anderer Pfad, der eine Datei im Projekt nennt, wird auf dieselbe Stelle
in der Kopie umgesetzt, und ein relativer Pfad ist relativ zum Ordner der Bereitstellung. Die
**JDK-Überschreibung** der Konfiguration nennt einen Ordner auf diesem Rechner und wird daher dort nicht
verwendet; legen Sie stattdessen **JDK-Verzeichnis** für den Host unter
[Einstellungen → Remote → Dieser Host](/docs/remote#what-runs-on-the-host) fest.

Dateilinks in der Ausführungskonsole, etwa die eines Stacktraces, öffnen die lokalen Dateien,
da sie dieselben wie die Kopie sind. **Erneut ausführen** stellt vor der Ausführung erneut bereit.

### Java auf einer Bereitstellung

Eine Java-Konfiguration wird **auf dem Host gebaut**, aus den kopierten Quellen, mit
dem eigenen Build-Werkzeug des Hosts:

- **Maven**: Das `mvn` des Hosts kompiliert das Projekt und liefert den Klassenpfad
  (wie in einem Remote-Projekt das aus dem `PATH` statt eines Wrappers `./mvnw`).
- **Gradle**: Das `./gradlew` des Projekts, wenn es einen Wrapper hat, sonst das
  `gradle` des Hosts.

Ein Java-Projekt mit keinem von beiden kann nicht auf einer Bereitstellung laufen, und Ausführen sagt das. Um
ein auf andere Weise gebautes JAR auszuführen, verwenden Sie eine Shell-Skript-Konfiguration, die es ausführt.

### Auf einer Bereitstellung debuggen

**Debuggen** bei einer Java-Konfiguration stellt bereit, baut auf dem Host und startet das
Programm dort unter dem Debugger, wobei es nur auf dem eigenen Loopback des Hosts lauscht.
Editora tunnelt diesen Port durch die SSH-Verbindung und hängt sich daran an, sodass
Haltepunkte, schrittweises Ausführen, Variablen und die Aufrufliste mit den lokalen Dateien funktionieren, wie
in jeder [Java-Debug-Sitzung](/docs/java#debugging). Der Tunnel schließt sich,
wenn das Programm endet.

Debuggen braucht eine in einem Tab geöffnete Java-Datei des Projekts, über die der Debugger
arbeitet. Debuggen auf einer Bereitstellung gibt es nur für Java.

## Was gesendet wird

Eine Bereitstellung sendet nur die Dateien, deren **Inhalt** sich seit der letzten Bereitstellung
in diesen Ordner geändert hat. Editora merkt sich auf diesem Rechner, was jede Bereitstellung dort abgelegt hat,
und fragt den Host mit einem einzigen Befehl nach den Dateigrößen und -zeiten des Ordners. Daher kostet eine
Bereitstellung, bei der sich nichts geändert hat, einen Hin- und Rückweg, und ein Branch-Wechsel, der nur
Dateizeiten berührt hat, sendet nichts. Die Dateien gehen als ein komprimierter Datenstrom in
das `tar` des Hosts (Datei für Datei über SFTP, wenn der Host kein `tar` hat) und behalten
ihre lokalen Änderungszeiten.

Welche Dateien als die des Projekts gelten:

- Mit eingeschaltetem **Nur senden, was Git verfolgt oder verfolgen würde (.gitignore)** und dem
  Projekt in einem Git-Repository die Dateien, die Git verfolgt, plus die neuen, die es nicht
  ignoriert. Andernfalls jede Datei im Projektordner.
- Einige Ordner und Dateien werden immer ausgelassen: `.git/`, `.hg/`, `.svn/`,
  `.idea/`, `.DS_Store`, `Thumbs.db`, `target/`, `build/`, `out/`, `.gradle/`,
  `node_modules/`, `.venv/`, `venv/`, `__pycache__/`, `*.pyc`, `*.class`,
  `*.hprof`, `*~` und `*.swp`. Der Host baut sein eigenes `target/` oder
  `node_modules/`; Ihre lokalen werden nicht gesendet.
- **Auslassen** fügt eigene Muster hinzu, geschrieben wie Zeilen in `.gitignore`:
  `*.log`, `data/`, `/docs/*.pdf`. Eine Zeile `!pattern` sendet eines der immer ausgelassenen
  doch: `!build/` sendet den Ordner `build/`.

Geheimnisse sind Dateien wie alle anderen: Eine `.env`, eine `http-client.private.env.json`
oder eine Schlüsseldatei im Projekt wird gesendet, sofern **Auslassen** sie nicht nennt oder Git
sie nicht ignoriert, während **Nur senden, was Git verfolgt oder verfolgen würde** an ist.

Mit eingeschaltetem **Aus dem Projekt gelöschte Dateien entfernen** wird eine Datei, die eine Bereitstellung auf den
Host gelegt hat und die das Projekt nicht mehr hat, vom Host entfernt, zusammen mit jedem
Ordner, der dadurch leer wird.

**Beim Speichern hochladen** stellt jedes Mal bereit, wenn Sie eine Datei des Projekts speichern, kurz
nach dem Speichern, ohne etwas auszuführen. Eine Bereitstellung, deren Hochladen fehlschlägt, wird nicht
bei jedem Speichern erneut versucht; die nächste erfolgreiche Bereitstellung schaltet es wieder ein.

## Was eine Bereitstellung nie tut

Eine Bereitstellung geht vorsichtig mit Dateien um, die sie nicht dort abgelegt hat:

- **Sie entfernt nur die eigenen Dateien von Editora.** Eine Datei wird nur entfernt, wenn eine Bereitstellung
  sie gesendet hat, das Projekt sie nicht mehr hat und die Kopie auf dem Host noch die
  gesendete ist. Build-Ausgaben, Logs, Uploads und alles andere, was der Host erzeugt hat, werden nie
  entfernt.
- **Sie fragt, bevor sie eine auf dem Host geänderte Datei ersetzt.** Wenn eine Datei, die eine Bereitstellung
  gesendet hat, seitdem auf dem Host geändert wurde, listet **Auf dem Host geändert** sie auf und bietet
  **Überschreiben** mit der Datei des Projekts, **Die des Hosts behalten** oder Abbrechen an.
  Eine Datei, die Sie behalten, wird als die des Hosts gemerkt: Spätere Bereitstellungen lassen sie in Ruhe und
  entfernen sie nie, während die Datei des Projekts so bleibt, wie sie war. Bearbeiten Sie sie im
  Projekt, und die nächste Bereitstellung fragt erneut. Verliert der Host die Datei, wird sie
  erneut gesendet.
- **Eine erste Bereitstellung in einen Ordner, der bereits Dateien enthält, fragt zuerst.** Wenn der
  Ordner Dateien enthält, die das Projekt ersetzen würde, listet **Ordner nicht leer** sie auf,
  und **Ersetzen** fährt fort. Dateien, die bereits gleich sind, bleiben, wie sie
  sind, ohne sie erneut zu senden.
- **Sie lehnt einen zu weit gefassten Ordner ab.** Der Ordner muss absolut sein und
  darf nicht `/` sein, kein Systemordner wie `/usr`, `/etc`, `/var` oder `/tmp`, nicht der
  Home-Ordner des Kontos und kein Ordner darüber. Wählen Sie einen eigenen Ordner darunter,
  etwa `~/apps/project`.

## Befehle

Alle stehen unter **Ausführen → Bereitstellung**. Jeder wirkt auf die Bereitstellung der
in der Werkzeugleiste ausgewählten Konfiguration oder auf die einzige Bereitstellung des Projekts und
fragt andernfalls, welche.

| Aktion | Befehl |
| --- | --- |
| Jetzt bereitstellen: die Kopie auf den neuesten Stand bringen, ohne etwas auszuführen | `deploy.now` |
| Mit bereitgestellter Datei vergleichen: die aktive Datei neben ihrer Kopie auf dem Host, im [Diff-Viewer](/docs/diff-merge) | `deploy.compare` |
| Terminal in der Bereitstellung öffnen: ein [Terminal](/docs/terminal)-Tab auf dem Host, im Ordner der Bereitstellung | `deploy.terminal` |
| Bereitstellungen bearbeiten… | `deploy.edit` |

Das Fenster Bereitstellungen hat seine eigene Schaltfläche **Jetzt bereitstellen** für die dort
ausgewählte Bereitstellung.

## Sie teilen

Bereitstellungen werden zusammen mit den Ausführungskonfigurationen des Projekts auf diesem Rechner gespeichert.
**Konfigurationen ins Projekt exportieren** (`run.exportConfigs`) schreibt sie zusammen mit den Konfigurationen nach
`.editora/run-configurations.json`, und
**Importieren** (`run.importConfigs`) holt sie zurück, wie unter
[Mit Ihrem Team teilen](/docs/run-debug#sharing-them-with-your-team) beschrieben. Eine
Bereitstellung enthält kein Passwort und keine Passphrase, nur den Host, den Benutzer, die Authentifizierungsmethode,
den Pfad der Schlüsseldatei und den Ordner. Der Pfad der Schlüsseldatei ist der dieses Computers, prüfen Sie also
[was die Datei enthält](/docs/run-debug#what-the-file-holds), bevor Sie
sie committen.

## Was der Host braucht

- Einen **OpenSSH**- oder **dropbear**-Server unter Linux oder macOS mit einer POSIX-Login-Shell,
  wie bei [Remote-Befehlen](/docs/remote#hosts-it-works-with). Windows-Hosts
  werden nicht unterstützt.
- **`sh`**, **`find`** und **`tar`**, dazu `gzip`, um den Datenstrom zu komprimieren.
  Die Versionen von GNU, BSD und BusyBox funktionieren alle. Ohne `tar` werden Dateien einzeln
  über SFTP gesendet.
- Die Erlaubnis, Befehle auszuführen. Die erste Bereitstellung auf einen Host, den Sie nicht erlaubt haben,
  fragt einmal **Befehle auf** dem Host **ausführen?**, wie es ein Remote-Ordner tut. **Befehle auf dem entfernten
  Host ausführen** unter Einstellungen → Remote muss an sein; solange es
  aus ist, kann nichts bereitgestellt werden.
- Für Java ein JDK und Maven oder Gradle (ein Gradle-Wrapper im Projekt
  genügt).

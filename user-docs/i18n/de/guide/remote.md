---
title: Remote-Dateien (SFTP)
description: "Dateien auf einem SSH-Host bearbeiten und dort, in einem Container oder in WSL Git, Builds, Sprachserver und Debugger ausführen."
source: 7f8a20a4bcd7
---

Editora kann Dateien auf einem entfernten Host über **SSH/SFTP** bearbeiten. Ein Remote-Ordner
öffnet sich als Projekt in einem eigenen Fenster, und von dort aus funktionieren Bearbeiten,
Syntaxhervorhebung, Suche, Lesezeichen, Notizen und Vorschau über die Leitung. Speichern
schreibt direkt zurück, ohne Dialog, wenn die Kopie auf dem Server unverändert ist. Hat sie sich
geändert, seit Sie die Datei geöffnet oder zuletzt gespeichert haben, fragt Editora, bevor es sie
überschreibt.

Auf einem Host, dem Sie das Ausführen von Befehlen erlauben, laufen die Werkzeuge, die Editora steuert, **auf diesem
Host**, über dieselbe SSH-Verbindung: Git und `gh`, ripgrep, Builds, Tests und
Ausführen, [externe Werkzeuge](/docs/external-tools), Sprachserver, Debugger und
die Überwachung auf Änderungen von außen. Siehe
[Was entfernt funktioniert und was nicht](#what-works-remotely-and-what-doesnt).

Auch ein Projekt auf diesem Rechner kann seine Werkzeuge anderswo laufen lassen, während Sie
seine Dateien hier bearbeiten: in einem Docker- oder Podman-Container, in den der Ordner eingebunden ist (siehe
[Werkzeuge in einem Container](#tools-in-a-container)), oder unter Windows in der
WSL-Distribution, in der der Ordner liegt (siehe
[Werkzeuge in WSL (Windows)](#tools-in-wsl-windows)).

Oder das Projekt bleibt auf diesem Rechner, und nur seine Programme laufen auf einem Host: Eine
[Bereitstellung](/docs/deployments) kopiert vor jeder Ausführung, was sich geändert hat, in einen Ordner dort,
und führt das Programm dann in dieser Kopie aus, baut und debuggt es.

## Verbinden

| Aktion | Befehl |
| --- | --- |
| Mit einem Host verbinden | `remote.connect` |
| Gespeicherte Verbindungen verwalten | `remote.manageConnections` |
| Eine Remote-Datei über ihre URI öffnen | `remote.openFile` |
| Trennen | `remote.disconnect` |

![Der Dialog „Mit SFTP verbinden“ über dem Editor, mit den Feldern Host, Port, Benutzer, Authentifizierung, Schlüsseldatei, Geheimnis und Pfad](/screenshots/docs/remote-connect.png "Verbindung mit einem Host über SFTP.")

`remote.connect` (*Remote: Mit SFTP verbinden…*) öffnet ein Formular für Host, Port,
Benutzer, die Anmeldemethode und den zu öffnenden Ordner (leer ist das Home-Verzeichnis). Das
Formular hat kein Passwortfeld: Ein Passwort, die Passphrase eines Schlüssels oder ein 2FA-Code wird
während der Anmeldung abgefragt, wenn der Server oder der Schlüssel ihn braucht (siehe
[Authentifizierung](#authentication)). Bei Erfolg öffnet sich der Remote-Ordner als
[Projekt in einem eigenen Fenster](#remote-folders-as-projects), und das Werkzeugfenster Projekt
zeigt seinen Baum. Das Fenster, aus dem Sie sich verbunden haben, bleibt, wie es war. Sind
Projekte ausgeschaltet (Einstellungen → Arbeitsbereich), wird der Ordner stattdessen als
Projektbaum des aktuellen Fensters eingebunden. Verbindungen werden in
`connections.json` gespeichert.

### Hosts aus Ihrer SSH-Konfiguration

Nennt `~/.ssh/config` Hosts, hat das Formular eine Schaltfläche **Aus ssh config**, die
sie auflistet: jeden einzelnen Hostnamen einer `Host`-Zeile, in der Reihenfolge der Datei (Muster
wie `*.example.com` werden ausgelassen). Wählen Sie einen oder tippen Sie einen Namen, den die Konfiguration
kennt, und das Formular zeigt unter den Feldern, was die Konfiguration über ihn sagt, als
`From ~/.ssh/config: HostName … · ProxyJump … · IdentityFile …`, und füllt
**Benutzer** und **Port** aus, bis Sie selbst etwas in diese Felder tippen.

Die Anmeldung folgt dann der Konfiguration so, wie `ssh` es tut:

- **HostName**, **Port** und **User** bestimmen, wohin sie geht und als wer.
- **ProxyJump** verbindet sich zuerst über den Sprung-Host. Auch der Schlüssel des Sprung-Hosts wird
  mit `known_hosts` abgeglichen und auf dieselbe Weise erfragt, wenn er
  neu ist.
- **IdentityFile**-Schlüssel werden von einer automatischen Anmeldung angeboten, vor den
  Standardschlüsseln; **IdentitiesOnly yes** lässt die Standardschlüssel weg.
- **IdentityAgent** wählt den [SSH-Agenten](#ssh-agent).
- **Include**-Zeilen werden verfolgt, auch Globs (`Include conf.d/*`, auch unter
  Windows). Ein relativer Name liegt unter `~/.ssh`, und die Dateien eines Globs werden in
  Namensreihenfolge gelesen.

`Match`-Abschnitte werden übersprungen, da Editora ihre Bedingungen nicht auswerten kann,
und der Rest der Datei wird gelesen; Optionen, die nur in einem `Match`-Abschnitt gesetzt sind, gelten
nicht. `ProxyCommand` wird nicht unterstützt. Eine Konfiguration, die sich gar nicht lesen lässt, wird
ignoriert, und die Verbindung läuft weiter, als gäbe es keine. Die Datei und jede
Datei, die sie einbindet, wird erneut gelesen, wenn sie sich ändert.

![Das Formular „Mit SFTP verbinden“ über shelf.py: Host staging aus dem Menü Aus ssh config gewählt, Port 2222 und Benutzer ada aus der Konfiguration ausgefüllt, Anmeldung Automatisch (wie ssh), Pfad /srv/shelf, und unter den Feldern die Zeile From ~/.ssh/config: HostName staging.example.com · IdentityFile /home/ada/.ssh/id_ed25519](/screenshots/docs/remote-ssh-config.png "Ein Host aus ~/.ssh/config: Das Formular zeigt, was die Konfiguration über ihn sagt.")

### Wenn eine Verbindung fehlschlägt

Eine fehlgeschlagene Verbindung sagt, warum, in einem Dialog mit Ratschlägen und der zugrunde liegenden
Meldung:

- **_Host_ ist nicht erreichbar**: kein solcher Name, nichts lauscht auf dem Port,
  oder kein Weg aus diesem Netz.
- **_Host_ hat nicht rechtzeitig geantwortet**.
- **Der Hostschlüssel von _Host_ hat sich geändert**: siehe
  [Prüfung des Hostschlüssels](#host-key-verification).
- **_Host_ hat die Anmeldung nicht akzeptiert**: Keiner der versuchten Wege wurde akzeptiert.

Alles andere lautet **Verbindung zu _Host_ fehlgeschlagen**, mit der Meldung des
Servers. Wenn Sie eine Anmeldefrage abbrechen oder den Schlüssel eines neuen Hosts ablehnen, steht nur
**Anmeldung bei _Host_ abgebrochen** in der Statusleiste.

**Trennen** schließt jede Verbindung des Fensters, nicht nur die eingebundene,
und schließt die SSH-Verbindung selbst statt nur ihres Dateikanals. Haben
Remote-Tabs ungespeicherte Änderungen, nennt es sie und fragt zuerst; ihre Tabs bleiben
offen, lassen sich aber nicht speichern, bis Sie sich wieder verbinden.

## Remote-Ordner als Projekte

Ein Remote-Ordner ist ein Projekt wie ein lokales: Er steht mit Ihren anderen
Projekten in der Projektauswahl (`project.switch`), und er hat ein eigenes Fenster,
eigene gespeicherte Tabs und eine eigene Anordnung sowie ein eigenes [Vertrauen](/docs/trusted-folders).
Einem Ordner auf einem Server und einem lokalen Ordner mit demselben Pfad wird
getrennt vertraut.

Wenn Sie sich aus einem anderen Fenster mit einem Remote-Ordner verbinden, melden Sie sich einmal an. Das Fenster
des Projekts übernimmt
die Verbindung, mit der Sie sich gerade angemeldet haben, sodass ein Passwort oder eine Passphrase einmal
abgefragt wird und ein Server, der einen einmaligen 2FA-Code verlangt, nur einen braucht. Wenn Sie
das Fenster schließen, aus dem Sie sich verbunden haben, bleibt das Fenster des Projekts verbunden. Nur wenn
das Fenster, aus dem Sie sich verbunden haben, noch Tabs auf diesem Host offen hat, behält es seine
Verbindung, und das Fenster des Projekts meldet sich dann selbst an.

Wenn Sie ein Remote-Projekt wieder öffnen, über die Projektauswahl oder wenn Editora beim Start
seine Fenster wiederherstellt, öffnet sich sein Fenster und zeigt das für seinen Host ausgefüllte
Verbindungsformular, da Ihr Passwort oder Ihre Passphrase nie gespeichert wird. Bis die Verbindung
steht, zeigt das Panel Projekt **Nicht mit _Host_ verbunden**, mit einer
Schaltfläche **Erneut verbinden**. Die Tabs, die Sie offen hatten, kommen mit der Verbindung zurück,
mit ihren Cursorpositionen.

Dasselbe Panel erscheint, wenn die Verbindung verloren geht, und nach **Trennen**.
Editora fragt den Server alle 30 Sekunden, ob er noch da ist, und gibt
nach drei unbeantworteten Anfragen auf, sodass ein Netz, das die Verbindung stillschweigend fallen lässt,
in etwa anderthalb Minuten bemerkt wird statt erst dann, wenn das TCP-Timeout des Systems
greift.

![Ein Projektfenster für den Remote-Ordner shelf: Der Projektbaum listet seine Python-Dateien, test_shelf.py ist im Editor geöffnet, mit einer Wolke auf ihrem Tab, und die Statusleiste zeigt SFTP und No Git](/screenshots/docs/remote-project.png "Ein Remote-Ordner, als Projekt in einem eigenen Fenster geöffnet.")

## Gespeicherte Sites

Gespeicherte Sites haben neben der Auswahl in der Palette drei weitere Oberflächen:

- Ein Werkzeugfenster **Remote-Sites** (`tool.remote`; `M-g r` in der Emacs-Tastenbelegung), das jede gespeicherte
  Site auflistet, mit Neu, Verbinden und Entfernen.
- Eine Seite **Einstellungen → Remote** (`remote.settings`), um Sites hinzuzufügen, zu bearbeiten und zu entfernen:
  Bezeichnung, Host, Port, Benutzer, Authentifizierungsmethode und Schlüsselpfad sowie, unter **Dieser
  Host**, ob der Host [Befehle ausführen](#allowing-a-host-to-run-commands) darf
  und welche Werkzeugbefehle dort verwendet werden.
- Eine Schnellverbindungsliste **Remote-Sites** auf der [Willkommensseite](/docs/workspace).

Die Wahl einer Site öffnet das vorausgefüllte Verbindungsformular. Ein Passwort oder die Passphrase eines Schlüssels
wird bei jeder Anmeldung abgefragt, die es braucht, und nie gespeichert.

Auf der Einstellungsseite wird jedes Feld gespeichert, wenn Sie es verlassen oder Enter drücken;
es gibt keine Schaltfläche zum Speichern. Ein Wert, der nicht funktionieren kann, färbt sein Feld rot, mit dem
Grund im Tooltip, und die Site behält ihre letzten gültigen Werte, bis Sie ihn korrigieren:
**Port** nimmt eine Zahl von 1 bis 65535 (leer bedeutet 22), **Host** nimmt nur
den Namen oder die Adresse des Servers (keine Leerzeichen, kein `user@`, kein Port und kein `sftp://`),
und **Benutzer** nimmt keine Leerzeichen, kein `@` und keinen `:`. Eine **Schlüsseldatei**, geschrieben als
`~/.ssh/...`, wird mit ausgeschriebenem Home-Verzeichnis gespeichert, und **Durchsuchen…** öffnet sich
in `~/.ssh`. Eine Schlüsseldatei, die sich nicht lesen lässt, wird mit einer Warnung markiert, aber behalten,
da der Schlüssel auf einem Laufwerk liegen kann, das noch nicht eingebunden ist. **Verbinden…** speichert,
was eingetippt ist, und öffnet das Verbindungsformular für die ausgewählte Site. **Entfernen** fragt
zuerst **„_Site_“ löschen?**; Abbrechen ist die Standardschaltfläche.

## Authentifizierung

Die Wahl **Authentifizierung** im Formular entscheidet, was die Anmeldung verwenden darf:

- **Automatisch (wie ssh)**, die Standardeinstellung, meldet sich so an, wie `ssh` es tut: zuerst mit den
  Schlüsseln, die Ihr [SSH-Agent](#ssh-agent) hält, dann mit den `IdentityFile`-Schlüsseln, die
  `~/.ssh/config` für den Host nennt, dann mit den vorhandenen Standardschlüsseln in `~/.ssh`
  (`id_ed25519`, `id_ecdsa`, `id_rsa`, sofern die Konfiguration nicht
  `IdentitiesOnly yes` sagt), und dann mit einem Passwort oder den eigenen Fragen des Servers, falls
  der Server diese anbietet.
- **Privater Schlüssel** bietet nur diesen Schlüssel an: keinen Agenten und keine andere Schlüsseldatei. Ein
  Server, der nach dem Schlüssel einen 2FA-Code verlangt, bekommt trotzdem seine Fragen.
- **Passwort** meldet sich mit einem Passwort und den eigenen Fragen des Servers an und
  bietet gar keinen Schlüssel an.

Geheimnisse werden nie gespeichert, nur die Verbindungsdaten (Host, Benutzer, letzter Pfad
und welche Methode verwendet wird). Ein Passwort oder eine Passphrase, die Sie eintippen, wird nie
auf die Festplatte geschrieben, und sie und die Schlüssel werden aus der SSH-Sitzung entfernt, sobald die
Anmeldung abgeschlossen ist.

Schlüssel jedes Typs, den `ssh-keygen` erzeugt, funktionieren, ed25519 (sein Standard) eingeschlossen, und
ebenso ein Server, der nur einen ed25519-Hostschlüssel anbietet.

### Fragen während einer Anmeldung

Was eine Anmeldung braucht, wird in einem Dialog **Anmelden** abgefragt, in dem Moment, in dem der
Server oder der Schlüssel es braucht, so wie `ssh` im Terminal fragt:

- **Passwort für** *user@host*, wenn der Server ein Passwort will.
- **Passphrase für den Schlüssel** *Datei*, nur wenn sich ein Schlüssel als verschlüsselt erweist
  und gleich verwendet werden soll.
- Die eigenen Fragen des Servers, etwa nach einem 2FA- oder Einmalcode oder einer Duo-Antwort,
  in seinen eigenen Worten, jede in einem eigenen Feld. Eine Antwort wird beim Tippen verborgen,
  sofern der Server nicht sagt, dass sie angezeigt werden darf.

Eine Antwort, die nicht akzeptiert wird, wird erneut erfragt, und der Dialog sagt **Das
wurde nicht akzeptiert. Versuchen Sie es erneut.** Nur dieselbe erneut gestellte Frage zählt als
Wiederholung: Bei einem Server, der in Runden fragt (ein Passwort, dann ein Code), erscheint die Frage nach dem Code
als neue Frage. Ein Passwort und die Passphrase jedes Schlüssels haben drei
Versuche. Wenn Sie eine Passphrase abbrechen, wird dieser Schlüssel übersprungen, und die Anmeldung geht mit dem nächsten Weg
weiter. Wenn Sie ein Passwort oder eine Frage des Servers abbrechen, endet die Anmeldung, und nur die
Statusleiste sagt das. Eine Frage, die zwei Minuten unbeantwortet bleibt, gilt als
abgebrochen, und ihr Dialog schließt sich; die Frage nach dem Hostschlüssel verhält sich genauso. Ein Server, der ein neues Passwort verlangt, weil das alte abgelaufen ist,
wird nicht unterstützt: Die Anmeldung schlägt fehl.

Die Zeit, die Sie mit Antworten verbringen, die Frage nach dem Hostschlüssel und das Berühren eines Sicherheitsschlüssels
eingeschlossen, zählt nicht zum Zeitlimit der Anmeldung, sodass ein Code, den Sie von einem
Telefon ablesen, nicht zu einer Zeitüberschreitung der Verbindung führt.

### SSH-Agent

Eine automatische Anmeldung verwendet die Schlüssel, die Ihr SSH-Agent hält, vor jeder Schlüsseldatei:
`ssh-agent`, 1Password, Secretive, gpg-agent oder den OpenSSH-Agenten von Windows. So
meldet sich auch ein Schlüssel auf einem Sicherheitsschlüssel (FIDO) oder einer Smartcard oder einer, der in einem
Passwortmanager liegt, an, und ein Schlüssel, den der Agent entsperrt hat, braucht keine Passphrase.
Das Warten auf die Berührung eines Sicherheitsschlüssels oder die Freigabe eines Passwortmanagers führt
nicht zu einer Zeitüberschreitung der Anmeldung.

Der Agent wird so gefunden, wie `ssh` ihn findet:

1. Das `IdentityAgent` des Hosts in `~/.ssh/config`, wenn es einen nennt: einen
   Socket-Pfad (er darf mit `~` beginnen und `%d` für Ihr Home-Verzeichnis und `%u` für
   Ihren Benutzernamen verwenden), `SSH_AUTH_SOCK` oder eine Variable wie `$MY_AGENT_SOCK`.
   `IdentityAgent none` schaltet den Agenten für diesen Host aus.
2. Sonst `$SSH_AUTH_SOCK`.
3. Sonst, unter Windows, die Pipe des OpenSSH-Agenten
   (`\\.\pipe\openssh-ssh-agent`), die auch 1Password bedienen kann.

Ein Agent, der nicht läuft, wird stillschweigend übergangen, und die Anmeldung geht mit
den Schlüsseldateien weiter. Wenn eine automatische Anmeldung über einen `ProxyJump`-Sprung-Host läuft,
wird auch beim Sprung-Host mit dem Agenten angemeldet. Anmeldungen mit Privater Schlüssel und Passwort
fragen nie den Agenten, und der Agent wird nie an den Server weitergeleitet.

## Prüfung des Hostschlüssels

Editora prüft den Hostschlüssel des Servers gegen `~/.ssh/known_hosts`, die
Standarddatei, die `ssh` verwendet, sodass sich ein Host, den Sie im Terminal schon akzeptiert haben,
ohne Rückfrage verbindet. Hostnamen werden so abgeglichen, wie `ssh` sie abgleicht, ohne Beachtung der
Groß-/Kleinschreibung, gehashte Einträge eingeschlossen. Das ist die einzige gelesene Datei: Eine `UserKnownHostsFile`
in Ihrer SSH-Konfiguration und die systemweite `ssh_known_hosts` werden nicht gelesen, sodass ein Host,
der nur dort bekannt ist, einmal nachfragt. Ein Host, mit dem Sie sich noch nie verbunden haben, zeigt seinen Fingerabdruck und fragt
zuerst (**Unbekannter Hostschlüssel**); **Verbinden** speichert den Schlüssel in `known_hosts`, sodass Sie
nicht erneut gefragt werden, und eine Ablehnung beendet die Verbindung mit nur einem Hinweis in der
Statusleiste. Über einen `ProxyJump` wird der Schlüssel des Sprung-Hosts auf dieselbe Weise geprüft.

Ein Host, dessen Schlüssel sich **geändert** hat, wird glatt abgewiesen, ohne eine Schaltfläche, um
ihn durchzuwinken, da ein geänderter Schlüssel genau so aussieht wie ein Täuschungsversuch.
Der Fehler sagt das und nennt den Befehl, der den alten Eintrag entfernt
(`ssh-keygen -R host`, oder `ssh-keygen -R [host]:port` für einen anderen Port als
22), für den Fall, dass der Server neu installiert oder sein Schlüssel absichtlich ersetzt wurde.

![Die Frage Unbekannter Hostschlüssel: Die Echtheit von Host staging.example.com kann nicht bestätigt werden, sein ssh-ed25519-Schlüsselfingerabdruck, der Rat, ihn vor dem Verbinden mit dem des Servers zu vergleichen, und die Schaltflächen Abbrechen und Verbinden](/screenshots/docs/remote-host-key.png "Die erste Verbindung mit einem Host fragt nach seinem Schlüssel.")

## Was entfernt funktioniert und was nicht

Die Dateifunktionen funktionieren in einem Remote-Ordner immer: Bearbeiten, Hervorhebung, Suchen
und Ersetzen, In Dateien suchen, Lesezeichen, Notizen, Vorschau sowie PDF oder Drucken. Die zuletzt verwendeten
Dateien behalten Remote-Dateien und öffnen sie wieder, sobald die Verbindung steht.

Alles, was ein Programm ausführt, braucht die Erlaubnis des Hosts, Befehle auszuführen.
Hat ein Host sie, laufen diese Werkzeuge **auf dem Host**, unter dem Konto, mit dem Sie sich
angemeldet haben, jedes auf einem eigenen Kanal derselben SSH-Verbindung. Dort wird nichts
installiert.

### Einem Host das Ausführen von Befehlen erlauben

Wenn Sie zum ersten Mal einen Ordner auf einem Host öffnen, fragt Editora einmal: **Befehle
auf _Host_ ausführen?** Die Frage nennt den Host und das Konto und sagt, dass der
Java-Sprachserver seinen Index dort in `~/.cache/editora` ablegt.

- **Erlauben** wird für diesen Host (Benutzer, Host und Port) gespeichert, zusammen mit den
  gespeicherten Sites.
- **Nicht jetzt** gilt, bis Sie Editora neu starten; die Dateifunktionen funktionieren
  weiter.

Um einem Host die Erlaubnis zu entziehen, öffnen Sie **Einstellungen → Remote**
(`remote.settings`), wählen Sie die Site und deaktivieren Sie **Befehle auf diesem Host ausführen
lassen** unter **Dieser Host**. Dort können Sie auch einen Host erlauben, zu dem Sie
Nicht jetzt gesagt haben. Änderungen erreichen sofort jedes offene Fenster: Git, Sprachserver und
die Überwachung auf Änderungen von außen starten oder stoppen entsprechend.

Wenn Sie eine Site unter Einstellungen → Remote entfernen, wird angeboten, auch die Erlaubnis des Hosts zu vergessen
(**Auch vergessen, dass Editora Befehle auf _Host_ ausführen darf**, angehakt), wenn
der Host erlaubt war und keine andere gespeicherte Site ihn verwendet; eine erneute Verbindung fragt dann
zuerst. Wenn Sie eine Site aus dem Werkzeugfenster Remote-Sites entfernen oder dieses Kästchen
nicht anhaken, bleiben ihre Antwort und ihre Werkzeugbefehle erhalten, sodass ein erneutes Hinzufügen weder
noch einmal fragt noch sie verliert.

Der Schalter für alle Hosts ist **Befehle auf dem entfernten Host ausführen** auf
Einstellungen → Remote, unter den gespeicherten Sites, außerdem **Remote: Ausführen von Befehlen auf dem Host
umschalten**
(`remote.toggleExecution`). Er ist standardmäßig an; ausgeschaltet führt kein Host
etwas aus, was auch immer ihm erlaubt wurde, und der Abschnitt **Dieser Host** jeder Site
ist ausgegraut. Wird er bei geöffnetem Remote-Ordner wieder eingeschaltet,
fragt Editora für diesen Host nach, falls er noch nicht erlaubt wurde. Derselbe Schalter gilt für
[Container](#tools-in-a-container) und [WSL-Distributionen](#tools-in-wsl-windows):
Solange er aus ist, laufen die Werkzeuge eines Projekts auf diesem Rechner.

Die Erlaubnis umfasst die Werkzeuge, die Editora ohnehin steuert, unten aufgeführt,
und das [Terminal](/docs/terminal#terminals-on-a-host-in-a-container-or-in-wsl),
das eine Shell auf dem Host öffnet, wenn Sie danach fragen. Editora startet keinen
KI-Agenten auf dem Host. Es schreibt auf dem Host nur
dort, wo diese Werkzeuge schreiben, sowie in `~/.cache/editora` (den Index des Java-Sprachservers,
das java-debug-Plug-in und für das Debuggen kompilierte Klassen).

### Was auf dem Host läuft

| Funktion | Auf einem Host, der Befehle ausführen darf |
| --- | --- |
| [Git](/docs/git) | Status, Änderungsbalken, Log, Blame, Staging (auch einzelner Blöcke), Commit, Branches, Stashes, Fetch / Pull / Push, Klonen und Init, alles durch das `git` des Hosts mit den Zugangsdaten des Hosts. Automatisches Fetch funktioniert wie bei einem lokalen Repository. Blame verwendet die `.git-blame-ignore-revs` des Repositorys, und die Git-Aktionen des Projektbaums für ein verschachteltes Repository, ein Submodul oder einen Worktree wirken auf dieses Repository. |
| [GitHub](/docs/github) | Das eigene `gh` des Hosts, dort angemeldet. Links öffnen sich in Ihrem lokalen Browser. |
| [In Dateien suchen](/docs/navigation#find-in-files) | Das ripgrep des Hosts durchsucht den Ordner mit einem Befehl, wenn *Ripgrep verwenden, wenn verfügbar* an ist und der Host `rg` hat. Sonst wird jede Datei über SFTP gelesen. |
| Dateien in [Überall suchen](/docs/navigation#search-everywhere) | Der Host listet die Dateien des Projekts auf und überspringt ignorierte wie bei einem lokalen Projekt. Für ein Remote-Projekt gibt es keine Symbole. |
| [Ausführen, Builds und Tests](/docs/run-debug#running-on-a-remote-host) | Ausführen einer Datei (ein Shell-Skript unter dem Interpreter, den seine Shebang-Zeile auf dem Host nennt, ein Python-Skript unter dem venv des Projekts auf dem Host), einer Hauptklasse, von Skript- / make- / npm-Konfigurationen, mit Ausgabe, Eingabe und Stoppen wie lokal; dazu Maven-, Gradle-, npm-, Cargo- und Go-Builds und -Testläufe, mit Ausgabe und Stoppen (die Ausgabekonsole nimmt keine Eingabe an). Der Maven-Build einer Hauptklasse läuft auf dem Host und erscheint fortlaufend in der Ausführungskonsole. |
| [Sprachserver](/docs/lsp) | Jeder Server läuft auf dem Host: Vervollständigung, Hover, Diagnosen, Gehe zur Definition, Umbenennen und der Rest. In einem Ordner, dem Sie nicht vertraut haben, warten Server, die den Build des Projekts laden, wie lokal ([Details](/docs/lsp#servers-that-load-a-projects-build)). |
| [Debuggen](/docs/debugging) | Python (debugpy), JavaScript (vscode-js-debug) und Java (java-debug im `jdtls` des Hosts). |
| [Terminal](/docs/terminal#terminals-on-a-host-in-a-container-or-in-wsl) | Ein echtes Terminal auf dem Host, im Ordner des Projekts, mit [Shell-Integration](/docs/terminal#shell-integration). Terminal hier öffnen auf einem Remote-Ordner öffnet sich dort. Eine abgebrochene Verbindung behält den Text des Tabs und bietet Neu verbinden an. |
| Änderungen von außen | Der Projektordner wird auf dem Host überwacht, sodass ein `git pull` oder ein Build dort den Projektbaum, Git, die Sprachserver und eine offene Datei aktualisiert, die sich geändert hat. Ein Host mit `inotifywait` meldet sofort; andere werden alle paar Sekunden geprüft. |

Die Werkzeuge sind die, die der eigene `PATH` des Hosts findet. Findet er das falsche
oder gar keines, legen Sie den Befehl für diesen Host unter **Einstellungen → Remote → Dieser Host** fest:
**Git**, **GitHub CLI**, **ripgrep**, **JDK-Verzeichnis**, **Maven**, **Node.js**,
**Python für Ausführen und Tests**, **Python zum Debuggen**, **JavaScript-Debugger
(vscode-js-debug)**, **java-debug-Plug-in (JAR)** und **Sprachserver**, eine
`server = command`-Zeile pro Server (zum Beispiel
`python = basedpyright-langserver --stdio`). Befehle und Pfade sind so, wie der Host
sie kennt; eine Änderung gilt für den nächsten Befehl oder Server, der dort gestartet wird.
**Maven** ist das `mvn`, das ein Maven-Build auf diesem Host ausführt, wenn das Projekt keinen
Wrapper hat; die Classpath-Auflösung von Ausführen und der Build vor einem Start verwenden es auch
und schreiben den aufgelösten Classpath in eine Datei im `/tmp` des Hosts.
**Python für Ausführen und Tests** wird verwendet, wenn das Projekt auf dem Host kein venv hat
und kein Interpreter dafür gewählt wurde; bleibt es leer, führt meist das `python3` des Hosts
Python-Dateien aus (die vollständige Reihenfolge steht unter
[Auf einem entfernten Host ausführen](/docs/run-debug#running-on-a-remote-host)).
Einstellungen, die Programme auf diesem Rechner nennen, etwa Ihren lokalen Git-Befehl oder das
Standard-JDK, werden nie an einen Host gesendet.

Befehle laufen mit der Anmeldeumgebung des Kontos: dem `PATH` und der Locale seiner
Login-Shell und jeder Variablen, die sein Login-Profil (`~/.bash_profile`,
`~/.zprofile` oder `~/.profile`) exportiert, etwa `JAVA_HOME`, `MAVEN_OPTS`,
`GOPATH` oder die eines Versionsmanagers. Variablen, die zur Anmeldesitzung
selbst gehören (der Prompt, der Verlauf, `SSH_*`, das Display), bleiben außen vor.

### Weiterhin nur lokal

Diese funktionieren nur mit Dateien auf diesem Rechner, was auch immer ein Host erlaubt:

- [Lokaler Verlauf](/docs/local-history)
- der [HTTP-Client](/docs/http-client) und die
  [HTML-Live-Vorschau](/docs/html-live-preview): Eine Remote-HTML-Datei hat keinen Globus,
  und die Befehle der HTML-Vorschau sagen, dass sie auf einem entfernten Host liegt
- *Im Dateimanager anzeigen* und *Als Administrator speichern*
- das Verfolgen einer wachsenden [Log-Datei](/docs/log-viewer), die vom Host geöffnet wurde; um
  einer auf einem Host zu folgen, verwenden Sie **Log: Log-Stream öffnen…** mit
  [Datei über SSH](/docs/log-viewer#live-logs-from-other-places)
- die committete `.editora/settings.json` eines Projekts
- Gehe zu Symbol im Projekt, das jede Quelldatei über das
  Netz lesen müsste
- der Astro-Sprachserver und das Debuggen anderer Sprachen als Python,
  JavaScript und Java

### Hosts, mit denen es funktioniert

Remote-Befehle funktionieren mit **OpenSSH**-Servern, unter Linux und unter macOS (wo
die Entfernte Anmeldung einer ist), und mit **dropbear**. Die Login-Shell des Kontos muss
eine POSIX-Shell sein (`sh`, `bash`, `dash`, `zsh`); Windows-Hosts sowie fish- oder csh-
Login-Shells werden nicht unterstützt. Stoppen beendet ein Programm zusammen mit allem, was es
gestartet hat (unter dropbear, wenn der Host `setsid` hat), und eine verlorene Verbindung beendet es
auch auf dem Host.

## Speichern

- **Speichern** schreibt zurück auf den Server und fragt zuerst, wenn sich die Kopie auf dem Server
  geändert hat, seit Sie sie geöffnet oder zuletzt gespeichert haben.
- Eine Datei **ohne Schreibrecht** auf dem Server öffnet sich im
  [Ansichtsmodus](/docs/editing#read-only-and-view-mode). Sie wird nie
  stillschweigend ersetzt: Speichern fragt zuerst, und das automatische Speichern schreibt sie nicht.
- **Speichern unter** auf einem Remote-Tab schreibt eine **lokale Kopie**, und der Tab wird zu dieser
  lokalen Datei. Das funktioniert auch, wenn die Verbindung weg ist, sodass ungespeicherte
  Remote-Arbeit immer behalten werden kann.
- Eine Remote-Datei folgt der [`.editorconfig`](/docs/editorconfig) über ihr auf
  dem Host, ihren Zeichensatz eingeschlossen, wie eine lokale Datei. Ohne eine solche braucht eine Datei in
  einer anderen Kodierung als UTF-8 eine
  [gewählte Kodierung](/docs/workspace#file-encodings), mit *Puffer: Mit Kodierung
  erneut öffnen…* oder *Mit Kodierung speichern…*. Die Wahl wird für diese Datei gespeichert,
  wie für eine lokale.
- Eine Remote-Markdown-Datei wird nach der
  [markdownlint-Konfiguration](/docs/markdown#project-configuration) über ihr auf dem
  Host geprüft, wie eine lokale Datei. Was die Ordner eines Hosts enthalten, wird eine Minute lang vorgehalten; eine
  in Editora gespeicherte Konfiguration gilt sofort.

Persönliche Notizen zu einer Remote-Datei werden unter dem Pfad gespeichert, über den Sie sie geöffnet haben, nicht
unter dem Ziel eines symbolischen Links, sodass eine Datei, die über einen symbolischen Link und über ihren echten
Pfad geöffnet wird, für jeden davon getrennte Notizen hat.

## Hinter den Kulissen

Ein Remote-Pfad ist ein echter `java.nio.file.Path` auf einem SFTP-Dateisystem, sodass dieselben
Codepfade zum Öffnen, Speichern, Auflisten und Suchen unverändert funktionieren. Der Transport ist Apache
MINA SSHD. Beim Speichern wird ein atomares Umbenennen auf dem Server verwendet, wenn der Host es unterstützt. Lässt sich
eine sichere Ersetzung nicht abschließen, behält Editora die vorherige Remote-Kopie,
statt eine unvollständige Datei zu riskieren.

Jedes Fenster verbindet sich über einen gemeinsamen SSH-Client, der es einer
angemeldeten Verbindung erlaubt, in das Fenster des Projekts zu wechseln; jedes Fenster prüft trotzdem
Hostschlüssel selbst und stellt seine Anmeldefragen selbst. Editora erreicht den SSH-Agenten
über dessen Unix-Socket oder, unter Windows, über dessen Named Pipe ohne native Bibliothek,
und bietet dem Server keine Agent-Weiterleitung an.

## Werkzeuge in einem Container

Ein Projektordner auf diesem Rechner, der per Bind-Mount in einen laufenden **Docker**-
oder **Podman**-Container eingebunden ist, kann seine Werkzeuge **im Container** laufen lassen: Git
und `gh`, Ausführen, Builds und Tests, Sprachserver und Debugger, jeweils mit dem
eigenen `PATH`, der eigenen Umgebung und dem eigenen Benutzer des Containers. Die Dateien bleiben, wo sie sind, und
Sie bearbeiten sie hier wie in jedem lokalen Projekt; nur die Befehle ziehen um.

### Welcher Container

- **Der Dev-Container des Projekts.** Hat der Projektordner eine
  Dev-Container-Konfiguration (`.devcontainer/devcontainer.json`, `.devcontainer.json` oder einen
  `.devcontainer`-Ordner) und hat die Dev Containers CLI oder VS Code einen
  Container dafür gestartet, findet Editora diesen Container über den Ordner, für den er gestartet
  wurde. Nach einem Projekt ohne eine solche Konfiguration wird nie gesucht, sodass sein Öffnen
  keinen Befehl der Engine ausführt.
- **Ein Container, den Sie wählen.** **Container: Werkzeuge dieses Projekts in einem
  Container ausführen…** (`container.attach`) listet die laufenden Container auf, und der,
  den Sie wählen, wird für den Projektordner gespeichert.

So oder so muss einer der Bind-Mounts des Containers den Projektordner abdecken;
ein benanntes Volume zählt nicht. Wählen Sie einen, der das nicht tut, sagt Editora, dass der
Container nicht läuft oder den Ordner nicht einbindet. Der Befehl funktioniert im Fenster eines
Projekts auf diesem Rechner; überall sonst bittet er Sie, zuerst eines zu öffnen.

Editora sucht nach dem Container, wenn sich das Projekt öffnet, und erneut, wenn sein
Fenster wieder in den Vordergrund kommt (höchstens alle 30 Sekunden), sodass ein Dev-Container,
der zwischenzeitlich gestartet oder gestoppt wurde, bemerkt wird. Die Statusleiste sagt, wann die Werkzeuge des
Projekts beginnen, in einem Container zu laufen, und wann sie wieder auf diesem Rechner laufen.
Befehle laufen als `remoteUser` (oder `containerUser`) des Dev-Containers, sonst als
der eigene Benutzer des Images.

### Einen Container erlauben

Wenn die Werkzeuge eines Projekts zum ersten Mal in einem Container laufen könnten, fragt Editora einmal
(**Werkzeuge in einem Container ausführen**), ob sie dort laufen sollen. Die Frage nennt den
Container, den Ordner und den Befehl der Engine und sagt, dass Editora dort
Arbeitsdateien in `~/.cache/editora` ablegt.

- **Erlauben** wird für diesen Container gespeichert, nach Namen, zusammen mit den Antworten der Hosts
  in `connections.json`.
- **Nicht jetzt** behält die Werkzeuge des Projekts auf diesem Rechner und wird nicht erneut gefragt,
  bis Sie Editora neu starten.

Einen Container mit *Werkzeuge dieses Projekts in einem Container ausführen…* zu wählen, ist
selbst die Zustimmung, daher fragt es nichts.

**Container: Werkzeuge dieses Projekts hier ausführen** (`container.detach`) geht zurück: Es
vergisst den für das Projekt gewählten Container, zieht die Zustimmung zurück, und die
Werkzeuge laufen wieder auf diesem Rechner. Nach einem Dev-Container, den Sie auf diese Weise verlassen, wird
nicht erneut gefragt, bis Sie Editora neu starten.

Bis ein Container erlaubt ist, und solange
[Befehle auf dem entfernten Host ausführen](#allowing-a-host-to-run-commands) aus ist, laufen die
Werkzeuge des Projekts auf diesem Rechner, wie bei jedem lokalen Ordner.

### Was im Container läuft

| Funktion | In einem Container |
| --- | --- |
| [Git](/docs/git) | Alles, was Git tut, durch das `git` des Containers mit der Konfiguration und den Zugangsdaten des Containers. Die ignore-revs-Einstellungen von Blame funktionieren wie auf einem SSH-Host. |
| [GitHub](/docs/github) | Das eigene `gh` des Containers, dort angemeldet. |
| [Ausführen, Builds und Tests](/docs/run-debug#running-in-a-container-or-wsl) | Ausführen einer Datei, einer Hauptklasse, von Ausführungskonfigurationen, mit Ausgabe, Eingabe und Stoppen wie lokal; dazu Maven-, Gradle-, npm-, Cargo- und Go-Builds und -Testläufe, mit Ausgabe und Stoppen (die Ausgabekonsole nimmt keine Eingabe an). Java ist das eigene des Containers. |
| [Sprachserver](/docs/lsp#language-servers-in-a-container-or-wsl) | Jeder Server läuft im Container, der, den dessen `PATH` findet. jdtls für Java legt seinen Index im Container ab. In einem Ordner, dem Sie nicht vertraut haben, warten Server, die den Build des Projekts laden, wie lokal ([Details](/docs/lsp#servers-that-load-a-projects-build)). |
| [Debuggen](/docs/debugging-adapters#debugging-in-a-container-or-wsl) | Python (debugpy), JavaScript (vscode-js-debug) und Java (java-debug im jdtls des Containers), wie auf einem SSH-Host. |
| [Externe Werkzeuge](/docs/external-tools#running) | Jedes Werkzeug, mit den Pfaden des Containers in seinen Makros. |

Die Werkzeuge sind die, die der `PATH` des Containers findet; die Werkzeugbefehle pro Host
unter **Einstellungen → Remote → Dieser Host** gehören zu gespeicherten SSH-Sites. Einstellungen, die
Programme auf diesem Rechner nennen, etwa Ihren lokalen Git-Befehl oder das Standard-JDK,
werden für ein Projekt, dessen Werkzeuge in einem Container laufen, nicht verwendet.

Alles, was die Dateien liest, arbeitet hier mit ihnen, wie in jedem lokalen Projekt:
Bearbeiten, Suche (In Dateien suchen verwendet das ripgrep dieses Rechners), Lokaler Verlauf und
die Überwachung auf Änderungen von außen, da ein per Bind-Mount eingebundener Ordner diesem Rechner
selbst gehört.

### Ports und Debugger

Ein Debugger, der auf einem Port im Container lauscht, etwa vscode-js-debug
oder der Java-Debug-Port, den jdtls öffnet, ist von hier aus erreichbar, wie auch immer das Netzwerk des
Containers aussieht, rootless Podman und Docker Desktop eingeschlossen. Für jede
Verbindung führt Editora ein kleines Relay im Container aus, das eines von
`nc`, `bash` oder `python3` braucht. Die meisten Images haben zumindest `bash`; in einem ohne alle
drei lässt sich der Port nicht erreichen, und die Debug-Sitzung meldet, warum.

### Dateien von Editora im Container

Editora legt seine Arbeitsdateien in `~/.cache/editora` im Home-Verzeichnis des Containers ab:
den Index des Java-Sprachservers, das java-debug-Plug-in, das es mitliefert, die Klassen, die es
kompiliert, um eine Java-Datei außerhalb eines Projekts zu debuggen, und die
ignore-revs-Konfiguration von Blame. So übersteht der Index einen Neustart von Editora, und Debuggen funktioniert bei einer
einzelnen Java-Datei und mit dem eigenen java-debug-Plug-in von Editora, wie auf einem SSH-Host. Der
Ordner lebt so lange wie der Container: Ein neu erstellter Container beginnt
ohne ihn, und jdtls baut seinen Index erneut auf.

### Wenn Editora beendet wird

Beim normalen Beenden stoppt Editora die Programme, die es im Container gestartet hat. Das Beenden
von Editoras Seite der Verbindung beendet sie nicht; wird Editora also abgeschossen oder
stürzt es ab, stoppt der nächste Start jeden Sprachserver, Debugger, Build oder jede Ausführung, die es
im Container zurückgelassen hat, nachdem geprüft wurde, dass der Prozess noch der ist, den Editora
gestartet hat.

### Docker oder Podman

Die Engine ist der Befehl **Container-Engine** unter **Einstellungen → Remote**, unter
*Befehle auf dem entfernten Host ausführen*: `docker` (auch wenn das Feld leer ist) oder `podman`,
das dieselben Argumente nimmt. Es darf eine Befehlszeile sein, etwa
`flatpak-spawn --host docker`. Editora führt ihn auf diesem Rechner mit dem `PATH` aus,
den es aus Ihrer Login-Shell rekonstruiert, sodass eine Engine, die Ihr Terminal findet, auch gefunden wird,
wenn Editora vom Desktop aus gestartet wird.

## Werkzeuge in WSL (Windows)

Unter Windows kann ein Projekt in einer WSL-Distribution, geöffnet über seinen Windows-Pfad
`\\wsl.localhost\Ubuntu\home\ana\app` (oder das ältere `\\wsl$\Ubuntu\…`),
seine Werkzeuge **in dieser Distribution** laufen lassen: Git und `gh`, Ausführen, Builds und Tests,
Sprachserver und Debugger, mit den eigenen Linux-Werkzeugen der Distribution und
der Anmeldeumgebung ihres Kontos, statt dass Windows-Programme die Dateien
über die Freigabe lesen. Was dort läuft, ist dasselbe wie bei einem
[Container](#what-runs-in-the-container).

### Eine Distribution erlauben

Wenn sich ein solches Projekt zum ersten Mal öffnet, fragt Editora einmal (**Werkzeuge in WSL ausführen**),
ob seine Werkzeuge in der Distribution laufen sollen. Die Frage nennt die
Distribution und den Ordner und sagt, dass Editora dort Arbeitsdateien in
`~/.cache/editora` ablegt.

- **Erlauben** wird für diese Distribution gespeichert, zusammen mit den Antworten der Hosts.
- **Nicht jetzt** behält die Werkzeuge des Projekts unter Windows, bis Sie Editora neu starten.

**Container: Werkzeuge dieses Projekts hier ausführen** (`container.detach`) nimmt die
Antwort zurück, und die Werkzeuge laufen wieder unter Windows. Wie bei Containern muss der Schalter
[Befehle auf dem entfernten Host ausführen](#allowing-a-host-to-run-commands) an sein.

### In der Distribution

Eine Datei in der Distribution wird ihren Werkzeugen über ihren Linux-Pfad übergeben
(`/home/ana/app/…`), und eine Datei auf einem Windows-Laufwerk über ihren `/mnt/c/…`-Pfad
(die Standardeinbindung der Laufwerke in WSL). Der
erste Befehl kann warten, während WSL die Distribution startet. Die Arbeitsdateien von Editora,
etwa der Index des Java-Sprachservers und das java-debug-Plug-in, liegen
in `~/.cache/editora` im Home-Verzeichnis der Distribution. Der Port eines Debuggers in der
Distribution wird wie in einem Container erreicht, über ein Relay, das dort `nc`,
`bash` oder `python3` braucht. Wird Editora abgeschossen, stoppt der nächste Start, was es
in der Distribution laufen gelassen hat, mit derselben Prüfung wie bei einem Container.

### Änderungen von außen in WSL

Windows kann einen Ordner auf der Freigabe `\\wsl.localhost` nicht überwachen, daher überwacht Editora
stattdessen den Projektordner in der Distribution: Ein `git pull` oder ein Build, der dort
läuft, erreicht den Projektbaum, Git und die Sprachserver. Mit
`inotifywait` in der Distribution (dem Paket `inotify-tools`) werden Änderungen
sofort gemeldet; ohne es wird der Ordner alle paar Sekunden geprüft. Solange die Werkzeuge des Projekts unter Windows laufen, werden Änderungen, die außerhalb von Editora
in einem solchen Ordner vorgenommen werden, nicht bemerkt.

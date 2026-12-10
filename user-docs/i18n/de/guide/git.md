---
title: Git
description: "Die eingebaute Git-Integration: Branches, Änderungsbalken, Commits, Konflikte, Pull und Push, Verlauf, Blame, Stashes, Tags und Patches."
source: 5ba83cc7ed4c
---

Die Git-Unterstützung von Editora ruft Ihr installiertes `git` auf, ohne eine mitgelieferte
Bibliothek. Sie ist **standardmäßig eingeschaltet**; schalten Sie sie in **Einstellungen → Versionsverwaltung →
Git** oder mit `view.toggleGit` aus. Ist `git` nicht installiert, bleibt die Integration
untätig.

## Git-Integration

- Die **Statusleiste** zeigt den aktuellen Branch mit den Zählern für voraus/zurück. Ein Klick darauf
  öffnet eine Auswahlliste, um Branches zu wechseln oder anzulegen und um Pull, Fetch und Push auszuführen. Außerhalb eines
  Repositorys steht dort „Kein Git“, und sie bietet an, eines zu klonen oder ein neues zu initialisieren. Solange ein Merge,
  Rebase, Cherry-Pick oder Revert läuft, nennt sie ihn (`main · MERGING`).
  Ein Repository, in dem Git nicht arbeiten will (zum Beispiel wegen „dubious ownership“), wird
  mit dem Grund von Git in der Statusleiste und im Commit-Fenster gemeldet.
- **Änderungsbalken in der Randspalte** markieren hinzugefügte und geänderte Zeilen gegenüber HEAD; gelöschte
  Zeilen erscheinen als Eckfähnchen oben an der Zeile, die ihnen folgt. Fahren Sie mit der Maus über einen
  Balken, um den Diff dieses Blocks zu sehen, oder klicken Sie darauf, um eine Karte mit Aktionen zu öffnen (siehe
  [Änderungen im Editor](#changes-in-the-editor)). Editor-Tabs werden nach dem
  Git-Status ihrer Datei eingefärbt, und die Minimap markiert geänderte Zeilen.
- Der **Projektbaum markiert Dateien nach Git-Status**, wie in IntelliJ: ein Buchstabe als
  Präfix (M / A / D / R / U) und eine Farbe, hinzugefügt (grün), geändert (blau), gelöscht
  (grau), umbenannt (violett), nicht verfolgt (oliv), wobei geänderte Ordner eingefärbt werden. Die
  Zeilen des Commit-Fensters verwenden dieselben Buchstaben und Farben, sodass beide gleich
  zu lesen sind. Er aktualisiert sich, während Sie bearbeiten, vormerken, committen oder Branches wechseln.
- Das Werkzeugfenster **Commit** (`M-4` in Emacs, Alt+0 oder Ctrl+K in IntelliJ
  IDEA) gruppiert bereitgestellte, geänderte und nicht verfolgte Dateien
  mit Vormerken, Vormerkung aufheben, Verwerfen und einem Commit-Feld (Ctrl/Cmd+Enter zum Committen).
  Siehe [Das Commit-Fenster](#the-commit-window).
- Ein Werkzeugfenster **Git-Verlauf** (`C-x v S-l`), der Git-Verlauf der aktiven Datei
  (**Git-Verlauf der Datei anzeigen**, `git.fileHistory`, `C-x v l`), **Blame-Anmerkungen** in
  einer Spalte der Randspalte (umschalten mit `git.toggleBlame`) und **Stashes**
  (`git.stashes`).

Doppelklicken Sie im Git-Verlauf einer Datei auf einen Commit oder drücken Sie Enter, um zu öffnen, was dieser
Commit an der Datei geändert hat. **Mit Arbeitskopie vergleichen** im Menü der Zeile
öffnet stattdessen den bearbeitbaren Vergleich: den vollständigen Diff-Viewer, mit Steuerelementen für Zeilen,
Blöcke, die ganze Datei, Ergebnis, Rückgängig und Speichern. Siehe
[Git-Verlauf einer Datei](#git-history-of-one-file). Versionen, die Editora
bei jedem Speichern selbst aufzeichnet, sind eine eigene Funktion,
[Lokaler Verlauf](/docs/local-history).

| Aktion | Befehl | Emacs-Taste | Andere Tastenbelegungen |
| --- | --- | --- | --- |
| Commit (das Commit-Fenster öffnen) | `git.commit` | `C-x v v` | VS Code: Ctrl+Shift+G |
| Branch wechseln (Auswahlliste) | `git.switchBranch` | `C-x v b s` | IntelliJ: Ctrl+Shift+\` |
| Neuer Branch | `git.newBranch` | `C-x v b c` | — |
| Pull | `git.pull` | `C-x v S-=` | IntelliJ: Ctrl+T |
| Push | `git.push` | `C-x v S-p` | IntelliJ: Ctrl+Shift+K |
| Fetch | `git.fetch` | (Palette) | — |
| Nächste / vorherige Änderung in der Datei | `git.nextChange` / `git.previousChange` | `C-x v ]` / `C-x v [` | VS Code: Alt+F5 / Alt+Shift+F5; IntelliJ: Ctrl+Alt+Shift+Down / Ctrl+Alt+Shift+Up |
| Git-Verlauf | `tool.gitLog` | `C-x v S-l` | IntelliJ: Alt+9 |
| Git-Verlauf der Datei anzeigen (die Commits der aktiven Datei) | `git.fileHistory` | `C-x v l` | CUA, Sublime Text, VS Code, IntelliJ: Ctrl+Alt+Shift+H |
| Blame-Anmerkungen umschalten | `git.toggleBlame` | `C-x v g` | — |
| Ein Repository klonen | `git.clone` | (Palette) | — |
| Ein Repository in einem Ordner anlegen | `git.init` | (Palette) | — |
| Aktualisieren | `git.refresh` | (Palette) | — |

Die Spalte **Emacs-Taste** ist die Standard-Emacs-Tastenbelegung; **Andere Tastenbelegungen** nennt
die Tastenkürzel, die die Tastenbelegungen CUA, Sublime Text, VS Code und IntelliJ IDEA vergeben (— wo
keine es tut). Unter macOS verwenden diese meist ⌘ statt Ctrl; die
[Tastenkürzel-Referenz](/keybindings) listet jede Tastenbelegung auf.

Das Menü **Git** hält die täglichen Aktionen auf oberster Ebene (Commit, Commit und
Push, Push, Pull, Fetch, Branch wechseln, Git-Verlauf sowie Fortsetzen / Überspringen / Abbrechen)
und fasst den Rest in Untermenüs zusammen: Änderungen, Branches, Remotes und Arbeitsverzeichnisse, Tags,
Stash, Patches, Verlauf und Blame, Lokaler Verlauf, Vergleichen und GitHub.

Das Klonen fragt nach einer URL und einem Ziel und öffnet dann eine Datei aus dem Klon (seine
README, sofern vorhanden), sodass Git aktiv wird, ohne ein Projekt anzulegen. Das Klon-Formular
nimmt außerdem einen Branch (leer ist der Standard des Remotes), eine flache Tiefe (leer ist
der gesamte Verlauf) und eine Option, Submodule mitzuklonen. Das Ziel kann mit
`~` beginnen oder relativ sein; fehlende übergeordnete Ordner werden angelegt, und ein vorhandener leerer
Ordner wird akzeptiert.

**Git: Repository initialisieren…** (`git.init`) legt ein Repository in einem Ordner an, den Sie
auswählen. Ein Ordner, der bereits in einem Git-Repository liegt, wird abgelehnt, und die
Statusleiste nennt das Repository, zu dem er gehört, sodass nie versehentlich ein Repository
in einem anderen angelegt wird.

Branch-Wechsel, Pull und Push laden unveränderte geöffnete Puffer neu, deren Dateien sich auf der
Festplatte geändert haben. Branch-Wechsel, Verwerfen und Stash ersetzen nie stillschweigend eine geöffnete Kopie mit ungespeicherten Änderungen;
gelöschte und bearbeitete Puffer bleiben zur Wiederherstellung verfügbar. Das Zurücknehmen oder
Verwerfen der Änderungen einer Datei bewahrt ihren aktuellen Text zuerst im
[Lokalen Verlauf](/docs/local-history) auf und wird abgelehnt, wenn diese
Kopie nicht angelegt werden kann. Git-Pfade werden
wörtlich übergeben, auch Namen, die wie Optionen aussehen oder ungewöhnliche
Zeichen enthalten, und Einträge mit Konflikten bleiben sichtbar, solange ein Merge ungelöst ist.
Änderungen am Verlauf und Aktualisierungen prüfen außerdem die aktive Datei und den Zustand der Arbeitskopie
erneut, bevor sie ihr Ergebnis anwenden.

Editora verwendet das `git` in Ihrem `PATH`; **Git: Git-Befehl festlegen**
(`git.setCommand`) oder das Feld **Git-Befehl** auf der Seite Einstellungen → Versionsverwaltung →
Git verweist es auf ein anderes, und ein leerer Wert kehrt zu dem aus dem `PATH` zurück. Die
Zeile **Erkannt** auf dieser Seite zeigt die gefundene Version oder, wenn unter dem
festgelegten Pfad nichts läuft, **Kein git unter** diesem Pfad. **Git aktivieren** bleibt in beiden Fällen
bedienbar. Solange Git ausgeschaltet ist, sind die Zeilen für Blame, **Pull-Modus** und **Automatisch abrufen
(Fetch)** der Seite ausgegraut; der Befehlspfad bleibt bearbeitbar.

### Anmeldedaten

Editora fragt nie selbst nach einem Passwort, einer Schlüssel-Passphrase oder einer
Bestätigung des Host-Schlüssels, und Git-Befehle starten nie einen externen Editor und warten nie auf ein
Terminal: Ein Befehl, der dort eine Eingabe bräuchte, schlägt stattdessen mit dem Grund von Git
fehl. Richten Sie die Authentifizierung zuerst außerhalb von Editora ein: einen Credential Helper für HTTPS-Remotes,
einen SSH-Agenten, der Ihren Schlüssel hält, und eine Verbindung aus einem Terminal, damit der
Host-Schlüssel bekannt ist. Ein grafisches Askpass-Programm (`SSH_ASKPASS`) fragt weiterhin in seinem
eigenen Fenster, wenn Sie klonen, Fetch, Pull oder Push ausführen. Wenn ein Remote Ihre Anmeldung
ablehnt, sagt die Fehlermeldung, was einzurichten ist.

Signierte Commits und Tags (`commit.gpgSign`, `tag.gpgSign`) brauchen ein grafisches
Pinentry, etwa pinentry-gnome3, pinentry-qt oder pinentry-mac. Ein reines Terminal-Pinentry
(pinentry-curses oder pinentry-tty) fragt womöglich in dem Terminal, aus dem gpg-agent
gestartet wurde, wo niemand hinsieht, und der Commit wartet dann, bis die Zeit
abläuft.

## Das Commit-Fenster

Das Commit-Fenster (`tool.commit`; `M-4` in Emacs, Alt+0 oder Ctrl+K in IntelliJ
IDEA, ⌘K unter macOS) listet **Bereitgestellt**, **Änderungen** und
**Nicht verfolgt** auf, jede Zeile mit ihrer Zahl hinzugefügter und entfernter Zeilen. Sein Kopf
zeigt, wie viele Commits darauf warten, gepusht oder gepullt zu werden, oder dass der Branch
noch nicht veröffentlicht ist. Wenn es nichts zu committen gibt, der Branch aber
Commits hat, die seinem Upstream fehlen, sagt die Liste das unter *Nichts zu committen — Arbeitsverzeichnis
sauber* (*2 Commits zu pushen nach origin/main*) mit einer Schaltfläche **Push**; ein
Branch ohne Upstream belässt es beim `↑ publish` im Kopf.

![Das Werkzeugfenster Commit neben dem Editor: Shelf.java unter Änderungen mit den Zeilenzahlen +3 −2, zwei nicht verfolgte Einträge, die Kontrollkästchen Amend und Sign-off und eine Commit-Nachricht, die gerade getippt wird; die Randspalte des Editors markiert die geänderten Zeilen](/screenshots/docs/git-commit.png "Das Commit-Fenster listet Änderungen und nicht verfolgte Dateien mit ihren Zeilenzahlen auf; die Randspalte des Editors zeigt dieselben Änderungen.")

- Die **Leertaste** merkt die ausgewählten Zeilen vor oder hebt ihre Vormerkung auf; auf einer Gruppenüberschrift wirkt sie auf
  die ganze Gruppe. Die Gruppenmenüs bieten **Alle in der Gruppe vormerken**, **Alle Vormerkungen aufheben**
  (`git.unstageAll`) und **Alle Änderungen verwerfen…** (`git.discardAll`), das
  verfolgte Dateien auf den letzten Commit zurücksetzt und nicht verfolgte Dateien nach einer
  Bestätigung löscht. Beide bewahren zuerst eine Kopie jeder Datei im [Lokalen Verlauf](/docs/local-history)
  auf, und nichts wird verworfen, wenn eine Kopie nicht angelegt werden kann.
- **Amend** (`git.commitAmend`) lässt den nächsten Commit den letzten ersetzen.
  Um nur seine Nachricht zu ändern, muss nichts vorgemerkt sein. Liegt der Commit
  bereits auf dem Remote, sagt das Fenster, dass nach dem Ändern ein Force-Push
  nötig ist.
- **Commit und Push** (`git.commitAndPush`) committet und pusht dann den Branch.
  Ein fehlgeschlagener Commit pusht nicht.
- **Sign-off** (`git.toggleSignOff`) fügt eine Zeile `Signed-off-by` hinzu
  (`git commit -s`). Die Wahl wird für das Repository gemerkt, bis Editora
  geschlossen wird.
- **Jetzt committen** (`git.commitNow`) committet die vorgemerkten Änderungen mit der Nachricht aus dem
  Feld, wie die Schaltfläche Commit, von wo auch immer die Tastatur gerade ist.
- Eine **Längenhilfe** unter der Nachricht zeigt die Länge der Betreffzeile und zählt lange
  Zeilen im Nachrichtentext, nach der 50/72-Konvention. Sie ist nur ein Hinweis und blockiert nie
  einen Commit.
- **Letzte Commit-Nachrichten…** (`git.commitMessageHistory`) setzt eine Nachricht, die Sie
  in dieser Sitzung schon committet haben, wieder in das Feld. Hat das Repository eine
  `commit.template`, beginnt das Feld damit, und ihre Kommentarzeilen werden im
  Commit weggelassen.
- **Letzten Commit rückgängig machen…** (`git.undoLastCommit`) nimmt den letzten Commit vom
  Branch, behält seine Änderungen vorgemerkt und setzt seine Nachricht wieder in das Commit-Feld
  (`git reset --soft HEAD~1`). Er fragt vorher nach und warnt, wenn der Commit
  bereits auf dem Remote liegt. Ein Merge-Commit oder der erste Commit eines Branches wird auf diese Weise nicht
  rückgängig gemacht.

Ctrl/Cmd+Enter tut nichts, wenn nichts vorgemerkt ist oder während ein Commit
läuft. Die Liste behält ihre Auswahl, eingeklappte Gruppen und die Bildlaufposition, während
sich der Status aktualisiert.

## Laufende Vorgänge und Konflikte

Ein Merge, Rebase, Cherry-Pick oder Revert, der auf halbem Weg anhält, wird in der
Statusleiste und als Banner oben im Commit-Fenster angezeigt, mit **Fortsetzen**,
**Überspringen** und **Abbrechen**.

| Aktion | Befehl | Emacs-Taste |
| --- | --- | --- |
| Fortsetzen, sobald die Konflikte gelöst sind | `git.continueOperation` | (Palette) |
| Den Commit überspringen, an dem ein Rebase, Cherry-Pick oder Revert angehalten hat | `git.skipOperation` | (Palette) |
| Abbrechen und zum Zustand davor zurückkehren | `git.abortOperation` | (Palette) |
| Den Konfliktlöser für die aktive Datei öffnen | `merge.resolve` | (Palette) |

Jeder Git-Befehl, der bei Konflikten anhält (Pull, Merge, Rebase, Revert,
Cherry-Pick, Stash Pop oder ein 3-Wege-Patch), öffnet das Commit-Fenster mit den
Dateien mit Konflikten in einer eigenen Gruppe **Konflikte**. Jede hat:

- **Konflikte lösen…**, das den
  [Drei-Wege-Konfliktlöser](/docs/diff-merge#merge-conflicts) öffnet. Das Anwenden einer vollständigen
  Lösung speichert die Datei und merkt sie vor, wodurch sie aus der Gruppe verschwindet.
- Aktionen, die eine Seite vollständig behalten. Sie sind danach benannt, was die Seiten im
  aktuellen Vorgang bedeuten: **Unsere übernehmen** / **Ihre übernehmen** bei einem Merge,
  **Version des Upstreams behalten** / **Version meines Commits behalten** bei einem Rebase und
  **Version des Commits übernehmen** bei einem Cherry-Pick oder Revert.
- **Als gelöst markieren**, für eine Datei, die Sie von Hand korrigiert haben.

Sind mehrere Dateien mit Konflikten ausgewählt, lösen **Unsere Seite für ausgewählte Konflikte übernehmen…**
(`git.acceptOursSelected`) und **Fremde Seite für ausgewählte Konflikte übernehmen…**
(`git.acceptTheirsSelected`) sie alle mit einer Seite, nach einer Rückfrage.

Committen ist gesperrt, solange Konflikte ungelöst sind. Wenn ein Merge abgeschlossen werden kann,
ist das Commit-Feld mit der Nachricht vorausgefüllt, die Git vorbereitet hat.

## Pull und Push

Der **Pull-Modus** (Einstellungen → Versionsverwaltung → Git oder `git.setPullMode`) legt fest,
wie `git.pull` die Commits des Remotes holt:

- **Nur Fast-Forward** (der Standard) schreibt nie etwas um und mergt nie etwas. Wenn
  der Branch und sein Upstream auseinandergelaufen sind, bietet der Pull **Rebase** oder
  **Merge** für diesen einen Pull an.
- **Rebase** spielt Ihre lokalen Commits erneut auf die Commits des Remotes auf.
- **Merge** verbindet die beiden Verläufe mit einem Merge-Commit.

`git.pullRebase` und `git.pullMerge` pullen unabhängig von der Einstellung auf eine bestimmte Art.
Pulls mit Rebase oder Merge nehmen nicht committete Änderungen mit `--autostash` mit und
melden, was mit ihnen geschehen ist; führt das Zurückspielen zu Konflikten, bleiben sie im
Stash, und die Konflikte erscheinen im Commit-Fenster.

| Aktion | Befehl | Emacs-Taste | Andere Tastenbelegungen |
| --- | --- | --- | --- |
| Den aktuellen Branch pushen | `git.push` | `C-x v S-p` | IntelliJ: Ctrl+Shift+K |
| Auf ein anderes Remote oder unter einem anderen Branch-Namen pushen | `git.pushTo` | (Palette) | — |
| Jeden lokalen Tag pushen, der dem Remote fehlt | `git.pushTags` | (Palette) | — |

Der erste Push eines Branches veröffentlicht ihn auf dem in Git konfigurierten Push-Remote
(dem `pushRemote` des Branches, dann dem `pushDefault` des Repositorys) oder auf dem
einzigen Remote des Repositorys. Ein Branch, dessen Upstream anders heißt (`feat`
verfolgt `origin/main`), wird auf einen Branch seines eigenen Namens auf diesem Remote gepusht,
der dann sein Upstream wird; er wird nie auf den anderen Branch gepusht. Ein Push, der
abgelehnt wird, weil das Remote Commits hat, die Sie nicht haben, bietet **Pull, dann Push**,
**Erzwingen (mit Lease)** oder Abbrechen an; einen eigenen Befehl für einen Force-Push gibt es nicht. Der
erzwungene Push verwendet immer `--force-with-lease` (und `--force-if-includes` mit Git
2.30 oder neuer) und nennt den einen Branch, den er ersetzt: Er wird abgelehnt, wenn sich der Remote-Branch
seit Ihrem letzten Fetch bewegt hat oder wenn ein Fetch im Hintergrund Commits geholt hat,
die Sie lokal nie hatten.

Klonen, Fetch, Pull und Push warten nie auf eine Antwort in einem Terminal, und unter
Linux läuft Git ohne steuerndes Terminal. Ist ein grafisches Askpass-Programm
gesetzt (`SSH_ASKPASS`, unter Linux mit einem Display), fragt ssh in dessen Fenster nach einer Schlüssel-Passphrase oder
einem neuen Host-Schlüssel. Andernfalls läuft ssh im Batch-Modus, sofern Sie keinen eigenen
ssh-Befehl festlegen (`core.sshCommand` oder `GIT_SSH_COMMAND`): Ein Host-Schlüssel, der
noch nicht bekannt ist, oder ein Schlüssel, dessen Passphrase nicht in Ihrem ssh-Agenten liegt, schlägt
sofort mit der Meldung von ssh fehl („Host key verification failed.“) — verbinden Sie sich einmal aus einem
Terminal oder fügen Sie den Schlüssel Ihrem Agenten hinzu, und versuchen Sie es dann erneut. Unter Windows verwendet der Batch-Modus
das ssh, das mit Git for Windows kommt. Ein Remote, dessen Push-Refspecs
(`remote.<name>.push`) alle `HEAD` pushen, etwa das `HEAD:refs/for/main` von Gerrit,
behält sie, auch bei erzwungenen Pushes. Andere Push-Refspecs (Notes, ein fester Branch,
`refs/heads/*`) entscheiden nicht, wohin der aktuelle Branch geht: Editora nennt den
Branch, sodass ein Push nie nur Notes sendet oder jeden Branch per Force-Push überschreibt.

### Automatischer Fetch

**Automatisch abrufen (Fetch)** (Einstellungen → Versionsverwaltung → Git oder
`git.toggleAutoFetch`) führt im Hintergrund einen Fetch des aktiven Repositorys aus, sodass
eingehende Commits erscheinen, ohne dass Sie fragen. Es ist standardmäßig aus; das Intervall beträgt 10
Minuten, sofern Sie es nicht ändern (`git.setAutoFetchInterval`). Der Fetch im Hintergrund
fragt nie nach und läuft nur in einem vertrauenswürdigen Ordner oder in einem Repository, in dem Sie während der Sitzung
Fetch, Pull oder Push ausgeführt haben. Ein Repository auf einem
[entfernten Host](#repositories-on-a-remote-host) wird auf diesem Host abgerufen, von dessen
`git`, nach derselben Regel.

## Branches

Die Branch-Auswahlliste hat ein Suchfeld über drei Abschnitten: **Aktionen** (Neuer
Branch, Pull, Fetch, Push und dergleichen), dann **Lokal** mit den lokalen Branches, der
aktuelle zuerst, dann **Remote** mit den Remote-Branches, nach Remote gruppiert, wenn es
mehrere gibt. Sie öffnet sich mit dem aktuellen Branch ausgewählt (bei einem losgelösten HEAD oder
eingeklapptem **Lokal** ist nichts ausgewählt, was Enter ausführen würde). Ein Klick auf eine Zeile
checkt den Branch aus. Die Wahl eines Remote-Branches wechselt zu einem lokalen Branch,
der ihn verfolgt, wie auch immer dieser Branch heißt (der gleichnamige
zuerst). Ein Branch, der in einem anderen [Worktree](#remotes-and-worktrees) ausgecheckt ist, wird
übergangen, da Git denselben Branch nicht zweimal auscheckt. Wenn kein freier lokaler
Branch ihn verfolgt, wird ein neuer verfolgender Branch unter dem Namen des Remote-Branches
angelegt; existiert bereits ein lokaler Branch dieses Namens (er verfolgt etwas
anderes, verfolgt nichts oder ist in einem anderen Worktree ausgecheckt), fragt sie stattdessen nach einem
Namen für den neuen verfolgenden Branch. Die Schaltfläche `⋯` einer Zeile, ein
Rechtsklick oder die Menütaste öffnet ihre Aktionen; dieselben Aktionen stehen in der
Palette und unter **Git ▸ Branches**.

Jeder Abschnitt lässt sich auf seine Überschrift einklappen: Klicken Sie auf die Überschrift, oder wählen Sie sie aus und drücken Sie
Enter, ← oder →. Eine eingeklappte Überschrift zeigt, wie viele Zeilen sie verbirgt, und die Wahl wird
mit dem Arbeitsbereich gemerkt. Eine Eingabe im Suchfeld durchsucht jeden
Abschnitt, ob eingeklappt oder nicht.

![Das Branch-Popup über einer Java-Datei: ein Suchfeld, ein Abschnitt Aktionen mit Neuer Branch, Projekt aktualisieren (Pull), Fetch, Push, Änderungen stashen, Unstash und Commit samt ihren Tastenkürzeln, dann Lokal mit abgehaktem master und seinem Upstream origin/master, und Remote mit origin/master](/screenshots/docs/git-branches.png "Das Branch-Popup: zuerst die Aktionen, dann lokale und Remote-Branches, jeder Abschnitt einklappbar.")

| Aktion | Befehl |
| --- | --- |
| Neuer Branch von einem beliebigen Branch oder Tag, mit oder ohne Wechsel dorthin | `git.newBranchFrom` |
| Einen Tag, Branch oder Commit nach Namen auschecken | `git.checkoutRevision` |
| Einen lokalen Branch umbenennen | `git.renameBranch` |
| Einen Branch in den aktuellen mergen | `git.mergeBranch` |
| Den aktuellen Branch auf einen anderen rebasen | `git.rebaseOnto` |
| Die letzten Commits des Branches umschreiben ([interaktiver Rebase](#interactive-rebase)) | `git.interactiveRebase` |
| Die Dateien prüfen, die sich vom aktuellen Branch unterscheiden | `git.compareBranch` |
| Den Upstream festlegen oder entfernen | `git.setUpstream` / `git.unsetUpstream` |
| Einen lokalen Branch löschen | `git.deleteBranch` |
| Einen Branch auf seinem Remote löschen | `git.deleteRemoteBranch` |

Das Löschen eines lokalen Branches fragt immer zuerst nach; hat er Commits, die nicht
in den aktuellen Branch gemergt sind, nennt die Frage ihre Anzahl. Ein Branch, der in
einem anderen Worktree ausgecheckt ist, wird nicht zum Löschen angeboten, und seine Zeile zum Löschen sagt,
wo er ausgecheckt ist. Das Löschen auf dem Remote fragt immer nach. Ein lokaler Branch,
dessen Upstream gelöscht wurde, ist mit „(verloren)“ markiert.

Ein neuer Branch, der aus einem anderen angelegt wird (**Neuer Branch von**), verfolgt nie, wo er
begonnen hat, auch nicht von einem Remote-Branch wie `origin/main`; legen Sie seinen Upstream fest, wenn
Sie ihn pushen. Merge und Rebase nehmen nicht committete Änderungen mit
`--autostash` mit, wie Pulls es tun; führt das Zurückspielen zu Konflikten, bleiben sie im
Stash, und die Konflikte erscheinen im Commit-Fenster. Das Auschecken eines Tags oder eines
Commits meldet den losgelösten HEAD. Das Verlassen eines losgelösten HEAD mit Commits, die kein
Branch und kein Tag hält — durch einen Branch-Wechsel, das Auschecken einer Revision, eines Tags oder eines
Remote-Branches, das Anlegen eines neuen Branches mit Wechsel dorthin oder das Umwandeln eines Stashes in
einen Branch —, fragt zuerst nach, da
danach nur noch das Reflog zu ihnen führt.

### Interaktiver Rebase

**Git: Interaktiver Rebase…** (`git.interactiveRebase`) fragt nach dem ältesten
umzuschreibenden Commit, aus den letzten hundert des Branches zurück bis zu seinem neuesten Merge
(ein Merge und die Commits dahinter lassen sich hier nicht umschreiben); im Git-Verlauf
beginnt **Interaktiver Rebase ab hier…** im Menü eines Commits
(`git.log.interactiveRebase`) bei diesem Commit. Das Formular listet ihn und
jeden Commit danach auf, den ältesten zuerst. Jede Zeile ist eines von:

| Aktion | Taste | Was sie tut |
| --- | --- | --- |
| Übernehmen | `p` | Behält den Commit, wie er ist |
| Umformulieren | `r` | Behält ihn mit der Nachricht, die Sie im Feld darunter schreiben |
| Zusammenfassen | `s` | Faltet ihn in den Commit darüber und behält beide Nachrichten |
| Einarbeiten | `f` | Faltet ihn in den Commit darüber und verwirft seine Nachricht |
| Verwerfen | `d`, `Delete` | Lässt ihn weg |

`Alt+Up` und `Alt+Down` oder die Pfeilschaltflächen verschieben den ausgewählten Commit.
**Rebase starten** (`Ctrl+Enter`) führt den Plan aus; die Schaltfläche bleibt ausgegraut, solange der
Plan nicht laufen kann, etwa bei einem Zusammenfassen ohne behaltenen Commit darüber, und sagt, warum.
Wenn einige der Commits bereits im Upstream des Branches liegen, sagt das Formular über der Liste,
wie viele: Sie umzuschreiben ändert einen Verlauf, den andere vielleicht schon
haben, und der Branch braucht dann einen Force-Push. Ein Plan, der für eine Befehlszeile
zu lang ist (viele Commits mit langen Nachrichten; Windows erlaubt weit weniger als Linux oder
macOS), wird abgelehnt, bevor git startet.
Nicht committete Änderungen werden mitgenommen, wie ein Pull sie mitnimmt; führt ihr Zurückspielen
zu Konflikten, bleiben sie im Stash, das Commit-Fenster öffnet sich mit den
Konflikten, und die Statusleiste sagt es.

Unterwegs öffnet sich kein Editor: Die Nachrichten, die Sie geschrieben haben, sind die, die die Commits
erhalten, was auch immer `GIT_EDITOR` oder `GIT_SEQUENCE_EDITOR` nennt. Ein Konflikt hält den
Rebase an, wie jeder Rebase anhält, und das Commit-Fenster führt Sie hindurch
([laufende Vorgänge](#operations-in-progress-and-conflicts)). Wenn Sie einen
umformulierten oder zusammengefassten Commit überspringen, der an einem Konflikt angehalten hat, geht seine neue Nachricht
mit ihm: Kein anderer Commit wird geändert. Ein Bereich
mit einem Merge-Commit darin wird abgelehnt: Der interaktive Rebase schreibt hier keine
Merges um.

## Remotes und Worktrees

**Remotes verwalten…** (`git.remotes`) listet die Remotes des Repositorys mit ihren
Fetch- und Push-URLs auf und kann sie hinzufügen, umbenennen, neu ausrichten (URL festlegen), abrufen, bereinigen und
entfernen; jede Aktion ist auch ein Befehl (`git.addRemote`,
`git.renameRemote`, `git.setRemoteUrl`, `git.pruneRemote`, `git.removeRemote`),
der auf das in der Verwaltung ausgewählte Remote wirkt, solange sie offen ist, oder auf eines, das Sie
auswählen. **Git ▸ Remotes und Arbeitsverzeichnisse** enthält die Pull-Varianten, Push nach, Tags pushen,
Remote abrufen, den automatischen Fetch und die beiden Verwaltungen. **Remote abrufen…**
(`git.fetchRemote`) führt einen Fetch eines Remotes aus und bereinigt seine gelöschten Branches; ein Fetch
oder eine Bereinigung, die aus der Verwaltung gestartet wird, meldet sich in der Statusleiste und lässt die
Verwaltung geschlossen.

**Worktrees verwalten…** (`git.worktrees`) listet die Worktrees des Repositorys auf und kann
einen hinzufügen (für einen vorhandenen Branch oder einen neuen; ein relativer Ordner wird
neben dem Repository angelegt), einen in einem neuen Fenster öffnen, einen entfernen und Einträge bereinigen,
deren Ordner fehlt (`git.addWorktree`, `git.openWorktree`,
`git.removeWorktree`, `git.pruneWorktrees`). Das Hinzufügen braucht einen Branch: den Namen des neuen
Branches oder den vorhandenen Branch oder Commit, der ausgecheckt werden soll. Das Entfernen eines Worktrees
löscht seinen Ordner und behält seinen Branch und seine Commits; einer, der geänderte oder
nicht verfolgte Dateien enthält, fragt noch einmal nach, bevor er sie löscht. Ein Worktree, der in einem neuen
Fenster geöffnet wird, wird zu einem Projekt; wenn Editora diesen Worktree in derselben
Sitzung entfernt oder bereinigt, verschwindet auch das Projekt, das er angelegt hat (ein Projekt, das Sie schon hatten, bleibt).
In einem Repository auf einem [entfernten Host](#repositories-on-a-remote-host) werden Worktrees
auf diesem Host hinzugefügt und entfernt, und In neuem Fenster öffnen sagt, dass es nur lokale
Worktrees öffnet.

## Tags

| Aktion | Befehl |
| --- | --- |
| Neuer Tag am im Git-Verlauf ausgewählten Commit oder an HEAD | `git.tag.create` |
| Einen Tag auschecken | `git.tag.checkout` |
| Einen Tag pushen | `git.tag.push` |
| Einen Tag löschen | `git.tag.delete` |

Dieselben Aktionen stehen im Kontextmenü einer Commit-Zeile im Git-Verlauf. Ein neuer Tag
mit einer Nachricht ist annotiert; eine leere Nachricht ergibt einen leichtgewichtigen Tag.
Das Löschen eines Tags entfernt ihn nur lokal.

## Änderungen im Editor

Die Markierungen in der Randspalte sind auch der Weg, an einer Änderung nach der anderen zu arbeiten, verglichen
mit HEAD.

| Aktion | Befehl | Emacs-Taste | Andere Tastenbelegungen |
| --- | --- | --- | --- |
| Zur nächsten / vorherigen Änderung gehen | `git.nextChange` / `git.previousChange` | `C-x v ]` / `C-x v [` | VS Code: Alt+F5 / Alt+Shift+F5; IntelliJ: Ctrl+Alt+Shift+Down / Ctrl+Alt+Shift+Up |
| Die Änderung am Cursor ansehen | `git.peekChange` | (Palette) | — |
| Die Änderung am Cursor zurücksetzen | `git.revertHunk` | (Palette) | — |
| Die Änderung am Cursor vormerken | `git.stageHunk` | (Palette) | — |
| Die ganze Datei vormerken / Vormerkung aufheben | `git.stageFile` / `git.unstageFile` | (Palette) | — |
| Die Änderungen der Datei verwerfen | `git.discardFile` | (Palette) | — |

Nächste und vorherige springen an den Enden der Datei um und melden die Position
(„Änderung 2 von 5“). Ein Klick auf einen Änderungsbalken oder **Änderung am Cursor ansehen** öffnet eine
Karte mit den alten und neuen Zeilen und den Schaltflächen **Block zurücksetzen**, **Block vormerken**, **Alten
Text kopieren**, **Diff öffnen** sowie Vorherige / Nächste. Solange die Karte offen ist, verschieben **Nächste
Änderung ansehen** und **Vorherige Änderung ansehen** (`git.peekNextChange`,
`git.peekPreviousChange`) sie, und `git.copyPeekedOldLines` kopiert ihre alten
Zeilen.

![Shelf.java mit zwei geänderten Zeilen, die in der Randspalte markiert sind, und der Vorschaukarte für die am Cursor: Hinzugefügt, Änderung 2 von 2, die Zeile der Arbeitskopie in Grün und die Schaltflächen Vorherige, Nächste, Block zurücksetzen, Block vormerken, Alten Text kopieren und Diff öffnen](/screenshots/docs/git-peek-change.png "Änderung am Cursor ansehen zeigt einen Block gegenüber HEAD mit den Schaltflächen, um ihn zurückzusetzen oder vorzumerken.")

**Block zurücksetzen** setzt die Zeilen aus HEAD als gewöhnliche, rückgängig machbare
Bearbeitung wieder in den Puffer; nichts wird auf die Festplatte geschrieben. **Block vormerken** speichert die Datei zuerst
und merkt dann nur diese Änderung vor. Änderungsbalken und Blame-Anmerkungen folgen
ungespeicherten Einfügungen und Löschungen, während Sie tippen.

## Git-Verlauf

Der Git-Verlauf (`tool.gitLog`, `C-x v S-l`) listet die Commits des aktuellen Branches auf und
lädt beim Scrollen weitere, eine Seite nach der anderen, sodass er den ganzen Verlauf erreicht
(`git.log.loadMore` tut dasselbe über die Tastatur).

![Der maximierte Git-Verlauf: ein Commit-Graph neben dem Hash jeder Zeile, Branch- und Tag-Labels, Betreff, Autor und Datum, und darunter die Details und geänderten Dateien des ausgewählten Merge-Commits](/screenshots/docs/git-log.png "Der Git-Verlauf mit seinem Commit-Graphen; Details und Dateien des ausgewählten Commits stehen darunter.")

- **Alle Branches** (`git.log.toggleAllBranches`) listet die Commits jedes
  Branches, Remotes und Tags auf.
- Ein **Commit-Graph** wird neben den Zeilen gezeichnet, wenn die Liste ein schlichter Gang durch
  den Verlauf ist. Für einen Dateiverlauf, ein Suchergebnis und eine gefilterte
  Liste ist er ausgeblendet.
- Der **Detailbereich** zeigt die vollständige Nachricht, den Autor, das Datum,
  den Hash, die Eltern und die Refs des ausgewählten Commits, über den Dateien, die er geändert hat.
- **Enter** auf einem Commit (`git.log.reviewCommit`) öffnet alles, was er geändert hat, als
  ein Review über mehrere Dateien. Mit zwei ausgewählten Commits prüft **Ausgewählte Commits vergleichen**
  (`git.log.compareSelected`) den Unterschied zwischen ihnen.
- Das Kontextmenü eines Commits enthält Hash kopieren, Auschecken, Neuer Branch ab hier…, Neuer
  Tag…, Commit zurücknehmen, Cherry-Pick, Aktuellen Branch hierher zurücksetzen und Patch
  erstellen…. Das Zurücknehmen oder Cherry-Picken eines Merge-Commits fragt zuerst, welcher Elternteil
  die Hauptlinie ist. Die passenden Befehle `Git Log: …` der Palette wirken auf den Commit, der
  im sichtbaren Verlauf ausgewählt ist; ist der Verlauf ausgeblendet, öffnen sie ihn und fragen nach einem Commit.
- Der **Dateiverlauf** folgt der Datei über Umbenennungen hinweg.

### Git-Verlauf einer Datei

**Git-Verlauf der Datei anzeigen** (`git.fileHistory`; `C-x v l` oder Ctrl+Alt+Shift+H in den
anderen Tastenbelegungen, ⌃⇧⌘H unter macOS) listet die Commits auf, die die aktive Datei geändert haben, im
Werkzeugfenster Git-Verlauf unter einem Chip **Git-Verlauf: Name**. Der Befehl steht auch im Menü eines Tabs, im
Projektbaum und unter **Git ▸ Verlauf und Blame**.

- **Enter** oder ein Doppelklick auf einen Commit öffnet, was er an dieser Datei geändert hat.
  Das Menü der Zeile beginnt mit **Unterschiede anzeigen** und **Mit Arbeitskopie vergleichen**
  und enthält weiterhin **Commit prüfen** für den ganzen Commit.
- Das **✕** des Chips oder Escape in der Commit-Liste kehrt zum Verlauf des Branches zurück.
- **Mehr laden** setzt den ganzen Verlauf der Datei fort, eine Seite von 200
  Commits nach der anderen.
- Eine Suche findet auch Commits aus der Zeit vor einer Umbenennung. Sie umfasst die neuesten 5.000
  Commits des Dateiverlaufs, und die Liste sagt es, wenn ältere nicht
  durchsucht wurden. Ein Suchbegriff `path:` wird in einem Dateiverlauf ignoriert, und die Statusleiste sagt
  es.
- Bei einer Datei, die nicht verfolgt oder noch nicht committet ist, heißt es, dass sie keine Commits hat, und ein
  flacher Klon sagt unter seiner letzten Zeile, dass älterer Verlauf lokal nicht
  verfügbar ist.
- In der Liste der Dateien unter dem Commit vergleicht Enter diese Revision mit der
  Datei in der Arbeitskopie. Existiert die Datei in der Arbeitskopie nicht mehr, zeigt es
  stattdessen die Änderung des Commits.

Eine Eingabe im Filterfeld grenzt die bereits geladenen Commits ein. **Enter**
dort (oder **Git: Gesamten Verlauf durchsuchen**, `git.log.searchHistory`) durchsucht den
ganzen Verlauf nach dem, was im Feld steht; `git.log.search` fragt zuerst nach den
Begriffen:

| Begriff | Bedeutung |
| --- | --- |
| jedes andere Wort | Text der Nachricht; jedes Wort muss passen |
| `author:name` | Name oder E-Mail des Autors enthält `name` |
| `content:text` | Commits, die `text` hinzufügen oder entfernen |
| `since:date`, `until:date` | alles, was Git als Datum liest |
| `path:glob` | Commits, die einen passenden Pfad berühren, vom Stamm des Repositorys aus |

Begriffe werden durch Leerzeichen getrennt, doppelte Anführungszeichen halten Leerzeichen innerhalb eines Begriffs, und
der Abgleich ignoriert Groß- und Kleinschreibung. Eine laufende Suche wird abgebrochen, wenn Sie sie ersetzen oder
leeren.

**Zurücksetzen** (Soft, Mixed oder Hard) nennt, wie viele Commits den Branch verlassen und
wie viele davon nicht im Upstream liegen, und fragt nach, bevor einer davon verwaist.
Das Zurücknehmen eines Merge-Commits fragt, welcher Elternteil die Hauptlinie ist.

## Blame

`git.toggleBlame` (`C-x v g`) zeigt den letzten Commit, den Autor und das Datum jeder Zeile
in einer Spalte der Randspalte; **Aktuelle Datei annotieren** (`git.annotate`) schaltet sie ein. `git.blameShowCommit` öffnet den Diff des Commits, der die Zeile am Cursor
zuletzt geändert hat.

![Eine Java-Datei mit eingeschalteter Blame-Spalte: Jede Zeile zeigt ihren Autor und ihr Datum, und die drei geänderten Zeilen zeigen You · Uncommitted changes](/screenshots/docs/git-blame.png "Blame-Anmerkungen in der Randspalte; Zeilen, die Sie noch nicht committet haben, sagen es.")

- **Vorherige Revision annotieren** (`git.blamePreviousRevision`) öffnet die Datei so,
  wie sie vor dem Commit war, dem die Zeile am Cursor zugeschrieben wird, ihrerseits annotiert, sodass
  Sie eine Zeile durch den Verlauf zurückverfolgen können.
- **Leerraumänderungen ignorieren** (`git.blame.ignoreWhitespace`) sieht über
  Commits hinweg, die nur Leerraum geändert haben (`git blame -w`).
- **Verschobene und kopierte Zeilen erkennen** (`git.blame.detectMoves`) folgt Zeilen,
  die innerhalb von Dateien und zwischen Dateien verschoben oder kopiert wurden (`git blame -M -C`).
- Eine Datei `.git-blame-ignore-revs` im Stamm des Repositorys wird automatisch verwendet,
  wenn die Git-Einstellung `blame.ignoreRevsFile` keine Datei nennt. Ein `blame.ignoreRevsFile`
  in Ihrer globalen Git-Konfiguration, das eine Datei nennt, die diesem Repository fehlt, wird
  übergangen, sodass es Blame hier nicht aufhält. Dasselbe gilt auf einem
  [entfernten Host](#repositories-on-a-remote-host), wo die Git-Konfiguration
  des Hosts gelesen wird.

Die beiden Schalter gelten für das Fenster, in dem sie gesetzt werden.

## Permalinks

**Permalink kopieren** (`git.copyPermalink`, unter **Git ▸ Verlauf und Blame**) kopiert
die Webadresse der aktuellen Datei am HEAD-Commit, mit den ausgewählten Zeilen
(oder der Zeile des Cursors) markiert, bereit zum Einfügen in einen Chat oder ein Issue. Auf der
[Projektkarte](/docs/project-map) steht er im Menü einer Code-Karte und im
Menü einer Datei oder eines Ordners (`projectMap.copyPermalink`).

- Er funktioniert mit Remotes auf GitHub, GitLab, Bitbucket (Cloud sowie Server / Data Center),
  Gitea, Forgejo, Codeberg, sourcehut und Azure DevOps, auf dem Remote, das der
  Branch verfolgt (sonst `origin`, sonst dem ersten). Ein SSH-Remote, dessen Host ein
  Alias aus `~/.ssh/config` ist (`git@github-work:org/repo.git`), verweist auf den Host, für den der
  Alias steht, und `ssh.github.com` auf github.com.
- Auf GitHub öffnet ein Link mit Zeilen in eine Datei, die GitHub gerendert anzeigt (Markdown, ein
  Notebook, SVG, CSV), deren Quellansicht, in der die Zeilen markiert sind.
- Die Zeilen bleiben richtig, wenn die Datei darüber ungespeicherte oder nicht committete Änderungen
  hat. Sind die ausgewählten Zeilen alle nicht committet, verweist der Link auf die ganze
  Datei.
- Die Statusleiste zeigt den kopierten Link, sagt, wenn HEAD noch nicht gepusht ist
  (der Link funktioniert, sobald er es ist), und sagt, warum es keinen gibt: kein Repository, kein
  Commit, kein Remote auf einem Web-Host oder eine noch nicht committete Datei.

## Stashes

**Änderungen stashen…** (`git.stash`) nimmt eine optionale Nachricht und drei Optionen:
nicht verfolgte Dateien einschließen, nur die bereitgestellten Änderungen stashen (Git 2.35 oder neuer) und
die bereitgestellten Änderungen im Index behalten.

**Stashes…** (`git.stashes`) listet jeden Stash mit den Dateien auf, die er enthält. Enter
zeigt die Änderungen eines Stashes als Review, und jeder Stash lässt sich anwenden, per Pop anwenden und entfernen,
verwerfen, in einen Branch umwandeln oder seinen Namen kopieren. `git.stashPop` wendet
den neuesten Stash an und entfernt ihn, `git.unstash` wendet einen an, den Sie auswählen, und
`git.stashDrop` löscht einen. Die anderen Aktionen wählen jeweils zuerst einen Stash: **Stash
anwenden und entfernen…** (`git.stashPopChosen`), **Stash-Änderungen anzeigen…** (`git.stashShow`),
**Branch aus Stash…** (`git.stashBranch`) und **Stash-Namen kopieren…**
(`git.stashCopyName`).

Ein Stash, der sich mit Konflikten anwenden lässt, wird behalten, und die Dateien mit Konflikten erscheinen im
Commit-Fenster. Ein Stash, der lokale Änderungen überschreiben würde, wird nicht angewendet.

## Patches

**Patch erstellen…** (`git.createPatch`) schreibt die vorgemerkten Änderungen, die nicht vorgemerkten
Änderungen oder einen Commit Ihrer Wahl als Patch in eine Datei oder in einen neuen unbenannten Puffer.
**Patch erstellen…** auf einer Zeile des Git-Verlaufs (`git.log.createPatch`) tut dasselbe für
diesen Commit.

**Patch anwenden…** (`git.applyPatch`) wendet eine `.patch`/`.diff`-Datei oder den
aktiven Puffer, sofern er ein Patch ist, auf die Arbeitskopie oder auf den Index an. Der Patch
wird zuerst geprüft: Einer, der nicht passt, ändert nichts, zeigt die Meldung von Git
und bietet **3-Wege-Merge versuchen** an, das anwendet, was passt, und Konfliktmarkierungen
hinterlässt, wo es nicht passt. Diese Konflikte erscheinen im Commit-Fenster wie alle
anderen.

Um einen Patch zu lesen, bevor Sie ihn anwenden, siehe
[Diff & Merge](/docs/diff-merge#diff-viewer).

## Repositorys auf einem entfernten Host

Ein Repository in einem [entfernten Ordner](/docs/remote) funktioniert wie ein lokales, sobald
sein Host [Befehle ausführen darf](/docs/remote#allowing-a-host-to-run-commands):
Branch und Zähler für voraus/zurück, geänderte Dateien, Änderungsbalken, Verlauf und Blame,
Vormerken ganzer Dateien oder einzelner Blöcke, Committen, Branches, Stashes sowie Fetch,
Pull und Push. Jeder Befehl ist das eigene `git` des Hosts, ausgeführt über dieselbe
SSH-Verbindung mit den Anmeldedaten des Hosts (seinen SSH-Schlüsseln und Credential Helpern);
nichts fragt nach, sodass ein HTTPS-Remote, das ein Passwort braucht, fehlschlägt, statt
danach zu fragen. Um ein anderes `git` als das im `PATH` des Hosts zu verwenden, legen Sie
**Git** für diesen Host unter Einstellungen → Remote fest; *Git: Git-Befehl festlegen* gilt nur für diesen
Rechner.

Ein entferntes Projekt kann weitere Repositorys enthalten: ein verschachteltes Repository, ein Submodul
oder einen weiteren Worktree. Die Git-Aktionen des Projektbaums und des Tab-Menüs auf ihren
Dateien wirken auf das Repository, zu dem die Datei gehört, wie lokal auch. Editora fragt
den Host, wo die Repositorys des Projekts liegen, wenn das Projekt sich öffnet, nach einem
Klonen oder Initialisieren und wenn der Projektbaum aktualisiert wird. Bis der Host
geantwortet hat, zählt eine Datei im Ordner des aktuellen Repositorys als Teil davon.

Im Fenster eines entfernten Projekts klont **Klonen** auf diesem Host in einen Ordner, den Sie
so eingeben, wie der Host ihn nennt (`~` ist dort das Home-Verzeichnis des Kontos); das Formular schlägt
den übergeordneten Ordner des Projekts vor, und die Schaltfläche Durchsuchen…, die einen lokalen Ordner auswählt,
ist ausgeblendet. **Ein Repository anlegen** (`git.init`) legt es
ebenfalls auf dem Host an. Das Werkzeugfenster und die Befehle von [GitHub](/docs/github) verwenden das
eigene `gh` des Hosts, dort angemeldet.

Ein Repository in einem Projekt, dessen Werkzeuge [in einem Container laufen](/docs/remote#tools-in-a-container)
oder [in einer WSL-Distribution](/docs/remote#tools-in-wsl-windows), funktioniert genauso,
mit dem dort gefundenen `git` und dessen Konfiguration und Anmeldedaten. Die
Ignore-Revs-Einstellungen von Blame funktionieren dort wie auf einem Host.

## Was automatisch läuft

Manche Git-Befehle laufen, ohne dass Sie sie anfordern: Status, der Diff der Randspalte, Verlauf, Blame
und das Nachschlagen von Dateiinhalten geschehen, während Sie Dateien öffnen und Tabs wechseln. Editora führt
diese Lesevorgänge im Hintergrund so aus, dass die eigene Konfiguration eines Repositorys über sie kein
Programm starten kann. `core.fsmonitor` und Hooks werden übersteuert, externe Diff-
und Textconv-Treiber werden abgeschaltet, und Git wartet nie auf eine Eingabe im Terminal.
Ein partieller Klon wird außerdem angewiesen, fehlende Objekte nicht bei Bedarf zu holen; das braucht
Git 2.45 oder neuer (oder eine Wartungsversion 2.39.4–2.44.1), und ältere Versionen
ignorieren es.

Filtertreiber, die über `.gitattributes` gewählt werden, laufen, wenn Git eine geänderte Datei
neu hashen muss. In einem Ordner, dem Sie nicht [vertraut](/docs/trusted-folders) haben,
leeren die Lesevorgänge im Hintergrund die, die die eigene `.git/config` des Repositorys definiert,
sodass ein aus einem Archiv entpacktes Repository auf diese Weise kein auszuführendes Programm nennen kann;
die aus Ihrer eigenen Git-Konfiguration (zum Beispiel Git LFS) laufen wie gewohnt. In einem
vertrauenswürdigen Ordner laufen alle Filter.

Befehle, die Sie selbst starten (Commit, Checkout, Pull, Push und die übrigen), sind
nicht eingeschränkt, sodass Ihre Hooks so laufen wie in einem Terminal. Ein Revisionsname,
der mit `-` beginnt, wird abgelehnt, statt an Git übergeben zu werden, wo er
als Option gelesen würde.

Keiner der automatischen Lesevorgänge kontaktiert ein Remote. Der einzige Netzwerkbefehl, den Editora
von sich aus startet, ist der optionale [automatische Fetch](#automatic-fetch), der
standardmäßig aus ist.

## Sehen, was ausgeführt wurde

Die Konsole **Ausgabe** (`tool.buildOutput`) hat einen Tab **Git** mit einem
Protokoll dessen, was Editora in Ihrem Auftrag ausgeführt hat: die Befehlszeile, ihre Ausgabe sowie
ihren Exit-Code und ihre Dauer.

Er protokolliert die Befehle, die Sie *angefordert haben*: Commit, Push, Pull, Fetch, Checkout,
Stash und Klonen. Er lässt die Lesevorgänge `status` und `diff` weg, die bei jedem
Tab-Wechsel, Fokuswechsel und Speichern erneut laufen und die anderen verschütten würden.

Klonen, Fetch, Pull und Push öffnen den Tab Git, sobald sie starten, und zeigen den
laufenden Befehl: die Befehlszeile von `git`, dann den eigenen Fortschritt von Git (Zählen,
Empfangen, Auflösen, Schreiben), der sich an Ort und Stelle aktualisiert, dann die Exit-Zeile. Während einer
läuft, bricht ihn die Schaltfläche **Stoppen** des Tabs oder `git.cancel` ab. Ein Befehl, der fehlschlägt,
holt den Tab ebenfalls nach vorn. Ein lokaler Befehl, der gelingt, tut das nicht, sodass eine Aktion im
Git-Verlauf den Verlauf sichtbar lässt und das Protokoll da ist, wenn Sie das
Fenster öffnen.

Ein Push, Pull, Commit oder anderer Git-Befehl, der noch läuft, wenn Sie sein
Fenster schließen, läuft von selbst zu Ende. Schlägt er dann fehl, öffnet sich kein Dialog, da ihn niemand sehen könnte. Ein anderes geöffnetes
Editora-Fenster sagt es stattdessen, in seiner Statusleiste und seinem Meldungsprotokoll als ungelesener
Fehler mit dem Namen des Projekts und der Ausgabe von Git in einer Zeile: *Push fehlgeschlagen (im inzwischen
geschlossenen Fenster von site): remote: rejected by policy · …*. Ist kein anderes
Fenster geöffnet, geht der Fehler in das
[Anwendungsprotokoll](/docs/troubleshooting#seeing-errors-in-a-packaged-build).

Nach einem Pull listet das Protokoll die Dateien auf, die er geändert hat. Ein Klick auf den
Änderungsgraphen einer Datei (`4 ++--`) öffnet einen Diff dieser Datei zwischen dem Commit, auf dem Sie waren,
und dem, den der Pull gebracht hat; ein Klick auf den Dateinamen öffnet die Datei.

Zum Vergleichen von Dateien und zum Lösen von Merge-Konflikten siehe
[Diff & Merge](/docs/diff-merge). Für Pull Requests, Reviews und CI-Läufe siehe
[GitHub](/docs/github).

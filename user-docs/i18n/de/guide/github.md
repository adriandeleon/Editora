---
title: GitHub
description: "Pull Requests prüfen, auschecken und erstellen, Reviews absenden, CI-Prüfungen verfolgen und fehlgeschlagene CI-Protokolle lesen, alles über Ihre eigene gh-CLI."
source: 334ebb1c0733
---

Editora spricht mit GitHub über die [`gh`-CLI](https://cli.github.com), die Sie
bereits installiert und angemeldet haben. **Editora verarbeitet niemals ein Token.** Es
ruft `gh` auf, so wie die [Git-Integration](/docs/git) `git`
aufruft, sodass Editora alles erreicht, was `gh` erreicht, einschließlich GitHub
Enterprise, ohne eigene Host-Konfiguration.

Die Integration ist **standardmäßig eingeschaltet**, schaltet sich aber selbst frei, sodass sie unsichtbar bleibt, bis
alle diese Bedingungen erfüllt sind:

1. Die GitHub-Integration ist in **Einstellungen → Versionsverwaltung → GitHub** aktiviert,
   und die [Git-Unterstützung](/docs/git) ist eingeschaltet.
2. `gh` liegt in Ihrem `PATH` (oder sein Ort ist in **gh-Befehl / -Pfad** auf
   dieser Einstellungsseite festgelegt oder mit **GitHub: gh-Befehl festlegen…**, `github.setCommand`;
   ein Pfad mit Leerzeichen funktioniert). Läuft unter dem festgelegten Pfad nichts, sagt die
   Zeile **Erkannt** der Seite **Kein gh unter** diesem Pfad.
3. `gh` ist angemeldet (`gh auth status`).
4. Eines der Remotes des Repositorys verweist auf einen GitHub-Host.
5. Das Repository hat einen offenen Pull Request, ein offenes Issue oder einen Workflow-Lauf.

Schlägt eine davon fehl, erscheinen das Werkzeugfenster und die Anzeige in der Statusleiste nicht, und
jeder Befehl meldet den Grund.

### Voraussetzungen und Hosts

- **`gh` 2.50 oder neuer** wird für die [Prüfungsanzeige in der
  Statusleiste](#ci-checks-in-the-status-bar) und **GitHub: Pull-Request-Prüfungen
  anzeigen** benötigt. Mit einem älteren `gh` funktioniert alles andere; die Einstellungen, Doctor und der
  Prüfungsbefehl sagen, welche Version nötig ist.
- **`gh` 2.81 oder neuer** wird für den Kontonamen in der
  [Infozeile](#the-info-row) des Werkzeugfensters benötigt.
- **Jedes Remote zählt**, nicht nur `origin`, und beide URL-Formen werden erkannt,
  einschließlich der scp-Form ohne Benutzer (`github.example.com:org/repo`).
- **SSH-Host-Aliasse und Port 443**: Ein Remote wie `git@github-work:org/repo.git`,
  dessen Host ein `Host`-Alias in `~/.ssh/config` ist (zwei Konten auf einer Site), wird
  anhand des Hosts erkannt, für den der Alias steht, wie `ssh -G` ihn meldet (bei einem entfernten Ordner auf dem
  Rechner, auf dem das Repository liegt). Die
  SSH-über-443-Adresse von GitHub, `ssh.github.com`, zählt als github.com. Nachdem Sie
  `~/.ssh/config` bearbeitet haben oder eine Datei, die sie mit `Include` einbindet, werden die neuen Aliasse
  von selbst übernommen; **GitHub:
  Aktualisieren** fragt `ssh` erneut.
- **GitHub Enterprise**: Ein Host wird als GitHub behandelt, wenn `gh` ein Konto darauf
  hat, sodass ein Enterprise-Host, für den Sie `gh auth login --hostname` ausgeführt haben, wie
  github.com funktioniert.
- **Entfernte Ordner**: Ein Repository in einem [entfernten Ordner](/docs/remote) verwendet das
  eigene `gh` des Hosts, dort angemeldet (ein Befehl **GitHub CLI** pro Host lässt sich
  unter Einstellungen → Remote festlegen). Links öffnen sich weiterhin in Ihrem lokalen Browser.
- **Container und WSL**: Ein Projekt, dessen Werkzeuge [in einem Container laufen](/docs/remote#tools-in-a-container)
  oder in einer WSL-Distribution, verwendet das dort gefundene `gh`, dort angemeldet.

### Wenn die Git-Unterstützung aus ist oder GitHub nicht erreichbar ist

GitHub baut auf der Git-Integration auf. Ist die Git-Unterstützung aus, sagt jeder GitHub-Befehl,
dass die GitHub-Funktionen die Git-Unterstützung benötigen, und nennt den Befehl, der sie
einschaltet (**Ansicht: Git-Unterstützung umschalten**, `view.toggleGit`).

Offline zu sein schaltet die Integration nicht ab. Hat `gh` ein Konto, aber GitHub
ist nicht erreichbar, um die Anmeldung zu prüfen, bleiben die Befehle und das Werkzeugfenster
verfügbar, die Einstellungen zeigen, dass die Anmeldung nicht geprüft werden konnte, und ein Befehl,
der GitHub weiterhin nicht erreicht, zeigt den eigenen Netzwerkfehler von `gh`. Eine Anmeldung, die
GitHub ablehnt, wird als solche gemeldet, mit dem Rat, `gh auth refresh` auszuführen.
Mit Konten auf mehreren Hosts sagt ein Repository auf dem Host, dessen Anmeldung
abgelehnt wurde, genau das, mit dem Befehl für diesen Host (`gh auth refresh -h <host>`),
statt dass das Werkzeugfenster einfach verborgen bleibt. Ein Fork mit einem Remote auf diesem Host
und einem auf einem angemeldeten Host funktioniert weiter, es sei denn, das Remote, das `gh`
verwenden würde (`upstream` zuerst, dann `github`, dann `origin`), ist das abgelehnte. Eine Organisation, die
Single Sign-On (SAML) für das Token von `gh` verlangt, wird einmal gemeldet, mit dem Rat,
`gh` zu autorisieren; Editora fragt nicht ständig erneut, bis Sie **GitHub: Aktualisieren** ausführen.

## Anmelden

Die Authentifizierung findet außerhalb des Editors statt. Führen Sie aus:

```bash
gh auth login
```

Editora liest das Ergebnis, speichert aber nie eigene Anmeldedaten, fragt nie danach und überträgt
keine. Ein fehlendes oder abgemeldetes `gh` wird beim nächsten Mal erneut geprüft,
wenn ein GitHub-Befehl es braucht, sodass die Installation von `gh` oder die Anmeldung ohne
Neustart wirkt. **GitHub: Aktualisieren** (`github.refresh`) erkennt es bei
Bedarf neu.

## Einen Pull Request prüfen

**GitHub: Pull-Request-Diff ansehen…** (`github.viewPrDiff`) listet die offenen Pull
Requests auf und öffnet den gewählten als Tab mit den geänderten Dateien (**Files changed**), nach dem Vorbild der
Review-Ansicht von GitHub selbst:

- Jede geänderte Datei wird mit ihrem Statusbuchstaben und den Zählern `+` / `−`
  pro Datei aufgelistet.
- Die Beschreibung des Pull Requests wird als **Markdown** in einer Karte über der Liste dargestellt.
  Lange Beschreibungen klappen hinter einem Schalter *Mehr anzeigen* zusammen.
- Ein Klick auf eine Datei öffnet den **schreibgeschützten Diff** dieser Datei (Basis gegen Head).
- **Alle … Dateien öffnen** öffnet jede Datei auf einmal. Ab einem Dutzend Dateien fragt es zuerst nach.

Der Tab trägt außerdem die Links *Auf GitHub öffnen*, *Review absenden…* und *Aktualisieren*
(`github.openReviewedPr`, `github.submitReview`, `github.refreshReviewedPr`),
und **Alle … Dateien öffnen** ist in der Palette **GitHub: Alle geprüften Dateien öffnen**
(`github.openReviewedFiles`). Ein
Pull Request mit nur einer Datei öffnet denselben Tab, sodass seine Beschreibung und diese Links
erreichbar bleiben. Wenn Sie den Befehl erneut für einen Pull Request ausführen, den Sie schon geöffnet haben,
wird dieser Tab wieder ausgewählt und aktualisiert, statt einen zweiten zu öffnen.

![Ein Tab mit den geänderten Dateien eines Pull Requests: die Beschreibung als Markdown in einer Karte, die Links Auf GitHub öffnen, Review absenden… und Aktualisieren und die geänderten Dateien mit ihren Statusbuchstaben und Plus- und Minuszählern](/screenshots/docs/github-pr-review.png "Pull-Request-Diff ansehen: die Beschreibung, die Dateiliste und ein schreibgeschützter Diff, nur einen Klick entfernt.")

In jedem schreibgeschützten Diff springen `n` und `p` zur nächsten und vorherigen Änderung, sodass
Sie eine Datei von Anfang bis Ende lesen können, ohne zur Maus zu greifen. Jeder Block wird
mit seinen echten Zeilennummern angezeigt, und ein fehlender Zeilenumbruch am Dateiende wird markiert.

### Angesehene Dateien und Änderungen seit Ihrem letzten Review

Jede Dateizeile hat ein Kästchen **Angesehen**, und der Kopf zählt, wie viele Dateien Sie
angesehen haben. Die Markierungen sind die von GitHub selbst, dieselben wie auf der Website: Sie
folgen Ihnen auf andere Rechner, und GitHub entfernt die Markierung einer Datei, die sich
ändert, nachdem Sie sie angesehen haben.

Hat der Pull Request seit Ihrem letzten abgesendeten Review neue Commits, öffnet
**Änderungen seit deinem letzten Review** einen Review-Tab mit nur dem, was sich
zwischen dem geprüften Commit und dem Head geändert hat. Wurde der Branch seitdem rebased oder
gemergt, vergleicht GitHub die beiden Commits so, wie sie sind, sodass auch Änderungen aus dem
Basis-Branch erscheinen können; die Statusleiste sagt es. Hat ein Force-Push den
geprüften Commit entfernt, kann GitHub ihn nicht vergleichen, und Editora sagt es.

### Große Pull Requests

GitHub weigert sich, einen einzigen Diff für einen Pull Request mit mehr als 300
Dateien oder 20.000 Zeilen zu erzeugen. Editora baut das Review dann stattdessen aus der Dateiliste von GitHub
auf, und ein Hinweis im Review-Tab sagt es. Dateien, deren Änderungen für diese Liste zu
groß sind, werden im Hinweis gezählt und lassen sich auf GitHub öffnen. Wird die
Liste selbst gekürzt, sagt der Tab, wie viele Dateien er zeigt.

Die Auswahllisten hinter **Pull-Request-Diff ansehen…** und **Pull Request auschecken…**
führen die ersten 200 offenen Pull Requests auf und sagen es, wenn es mehr gibt; das Werkzeugfenster
kann den Rest laden.

### Ein Review absenden

**GitHub: Pull-Request-Review absenden…** (`github.submitReview`) oder der Link *Review
absenden…* im Review-Tab öffnet ein kleines Formular: Wählen Sie **Genehmigen**, **Änderungen
anfordern** oder **Kommentieren** und fügen Sie einen Text hinzu. Das Formular beginnt mit **Kommentieren**, sodass
das Absenden ohne Eingabe nichts tut; eine Genehmigung muss gewählt werden, und
nur dann darf der Text leer sein. Das Formular bleibt offen, während `gh` läuft, und behält,
was Sie getippt haben, wenn das Absenden fehlschlägt.

Ein aus dem Review-Tab abgesendetes Review gilt für den Commit, den der Tab gezeigt hat: Wurden
während Ihres Lesens neue Commits gepusht, gilt Ihre Genehmigung für den Commit, den Sie
geprüft haben, nicht für diese. Aktualisieren Sie den Tab, um den neuesten Commit zu prüfen. Kann die
Aktualisierung die Angaben des Pull Requests nicht erneut lesen, behält der Tab die Dateien, die er
gezeigt hat, und sagt es, statt neue Änderungen unter dem alten Commit zu zeigen; aktualisieren Sie
erneut, bevor Sie absenden. Werden Commits gepusht, während der Tab lädt, können die
Dateien zu einem anderen Commit gehören als die Angaben: Der Tab sagt es, und bis
Sie ihn aktualisieren, ist ein Review daraus an keinen Commit gebunden. Ein Review eines Pull
Requests unter einer GitHub-Enterprise-Adresse mit Portnummer ist ebenfalls an keinen
Commit gebunden.

### Zeilenkommentare und Threads

Der Diff einer Datei, der aus dem Review-Tab geöffnet wird, zeigt die Review-Threads des Pull Requests
von GitHub: eine Markierung in der Randspalte der Seite und Zeile, auf der jeder liegt.
Klicken Sie darauf, um den Thread zu lesen, zu antworten, ihn als **Erledigt** zu markieren oder **Wieder öffnen** oder ihn auf
GitHub zu öffnen. Die Zusammenfassungszeile des Review-Tabs zählt die offenen und erledigten Threads.

Um Zeilen zu kommentieren, setzen Sie den Cursor darauf (oder wählen Sie einen Bereich aus), auf einer der beiden Seiten,
und führen Sie **Review-Kommentar hinzufügen** (`review.addComment`) aus, oder klicken Sie **Hier kommentieren**
auf der Karte einer Zeile. Der Kommentar ist ein **Entwurf**: Er wird im Review-Tab aufbewahrt, nicht
gesendet. Ein `suggestion`-Block darin wird zu einer vorgeschlagenen Änderung auf GitHub. Entwürfe sind
wie Threads markiert, und ihre Karte lässt Sie sie bearbeiten oder löschen. **Review
absenden…** sendet sie alle mit dem Review, als dessen Zeilenkommentare, für den Commit,
den der Tab gezeigt hat. Das Schließen des Review-Tabs mit Entwürfen fragt zuerst nach: **Entwürfe behalten**
lässt ihn offen.

Entwürfe werden außerdem gespeichert, sodass ein Absturz sie nicht verliert: Beim nächsten Öffnen des
Pull Requests kommen sie zurück. Hat er bis dahin einen neueren Head-Commit, haben sich ihre Zeilen
möglicherweise verschoben, also werden sie im Review-Tab zum Lesen oder Löschen angezeigt und
nie gesendet. Solange Entwürfe warten, bringt **Aktualisieren** den Tab nicht auf einen
neueren Head-Commit; senden Sie sie zuerst ab oder löschen Sie sie. Ein Kommentar auf einem Bereich bleibt innerhalb eines Blocks
des Diffs.

Ein Thread, dessen Zeilen nicht mehr im Diff stehen (GitHub nennt ihn veraltet), hat keine
Zeile zum Markieren. Der Review-Tab listet diese Unterhaltungen unter seiner Zusammenfassung auf, wo
Sie sie lesen, beantworten und als erledigt markieren können.

Antworten und Erledigen gehen an GitHub, sobald Sie sie anklicken; Entwürfe gehen nur mit dem
Review, das Sie absenden. Eine Antwort, die fehlschlägt, bleibt in ihrer Karte, und die Statusleiste sagt,
was `gh` gemeldet hat. Dauert eine Antwort oder ein Review so lange, dass sie abgebrochen wird, kann sie
GitHub trotzdem erreicht haben: Die Threads werden erneut gelesen, also prüfen Sie nach, bevor Sie
sie noch einmal senden.

## Mit Pull Requests arbeiten

- **GitHub: Pull Request auschecken…** (`github.checkoutPr`) wählt einen offenen Pull
  Request aus und checkt seinen Branch aus. Geöffnete Dateien, die unverändert sind, werden von der
  Festplatte neu geladen, und die Git-Ansichten aktualisieren sich, wie beim Wechsel des Branches.
  Von einem losgelösten HEAD aus fragt Editora zuerst, ob die dort angelegten Commits,
  die kein Branch und kein Tag hält, zurückgelassen werden sollen, wie bei jedem anderen Auschecken.
- **GitHub: Pull Request erstellen…** (`github.createPr`) erstellt einen aus dem
  aktuellen Branch. Siehe [Einen Pull Request erstellen](#creating-a-pull-request).
- **GitHub: Datei auf GitHub öffnen** (`github.openOnGitHub`) öffnet die aktive Datei
  in Ihrem Browser an der Zeile des Cursors, auf dem aktuellen Branch. Das läuft über
  `gh browse`, sodass es auf GitHub Enterprise und bei Repositorys, deren
  Standard-Branch umbenannt wurde, richtig bleibt.

### Einen Pull Request erstellen

**GitHub: Pull Request erstellen…** (auch die Schaltfläche *Pull Request erstellen…* in der
Werkzeugleiste des Werkzeugfensters) prüft zuerst den Branch und öffnet dann ein Formular, das bereits
ausgefüllt ist.

Bevor sich das Formular öffnet:

- Der **Standard-Branch** des Repositorys wird abgelehnt, mit einer Meldung, die Sie bittet,
  zu dem Branch zu wechseln, den Sie prüfen lassen wollen. Ebenso ein losgelöster HEAD.
- Hat der Branch **bereits einen offenen Pull Request**, zeigt Editora dessen Nummer
  und Titel und bietet **Pull Request öffnen** an, statt eines Formulars, das `gh`
  ablehnen würde.

Das Formular geht von dem aus, was der Branch enthält:

- **Titel und Beschreibung** stammen aus den Commits des Branches. Ein Commit liefert seinen
  Betreff und seinen Text. Mehrere Commits liefern einen aus dem Branch-Namen gebildeten Titel und eine
  Aufzählung der Commit-Betreffe, den ältesten zuerst.
- Hat das Repository eine **Pull-Request-Vorlage**, ist stattdessen die Vorlage die
  Beschreibung.
- **Von Branch** zeigt den Branch, aus dem der Pull Request kommt.
- **Basis-Branch** ist eine Auswahl mit den Branches des Remotes, wobei der
  Standard-Branch des Repositorys ausgewählt ist. Sie können auch einen Branch-Namen eintippen; bleibt das Feld
  leer, wird der Standard-Branch verwendet.
- **Reviewer**, **Zuständige** und **Labels** nehmen kommagetrennte Werte, und
  **Als Entwurf erstellen** öffnet den Pull Request als Entwurf.
- Hat der Branch keinen Upstream oder ist ihm voraus, wird ein Kontrollkästchen **Branch … zuerst
  nach origin pushen** angeboten, bereits abgehakt, sodass der Pull Request
  Ihre neuesten Commits enthält.

Das Formular bleibt offen, während `gh` läuft. Schlägt das Erstellen fehl, behält es, was Sie getippt haben.

## Das Werkzeugfenster

Das Werkzeugfenster **GitHub** (`M-g p` oder `tool.github`) hat vier Segmente:

- **Pull Requests** und **Issues**, in denen ein Doppelklick oder `Enter` den Diff des Pull
  Requests prüft oder das Issue in Ihrem Browser öffnet. Das Rechtsklickmenü jeder Zeile
  bietet Auschecken, Diff ansehen, Auf GitHub öffnen und URL kopieren.
- **Läufe**, mit den letzten Workflow-Läufen von GitHub Actions samt einem Zustandssymbol. Das
  Zeilenmenü bietet Fehlerprotokoll anzeigen, Erneut ausführen, Fehlgeschlagene Jobs erneut ausführen, Lauf abbrechen, Öffnen und
  URL kopieren, jeweils nur aktiviert, wo es für den Zustand dieses Laufs sinnvoll ist. Ein Lauf,
  der auf GitHub auf eine Freigabe wartet (⏸, zum Beispiel der Pull Request eines erstmaligen Mitwirkenden),
  ist kein Fehlschlag: Er hat kein Protokoll und hier nichts, was erneut ausgeführt werden könnte; öffnen Sie ihn
  auf GitHub, um ihn freizugeben.
- **Benachrichtigungen**, Ihre GitHub-Benachrichtigungen für dieses Repository; siehe
  [Benachrichtigungen](#notifications).

**GitHub: Pull Requests anzeigen** (`github.showPrs`), **GitHub: Issues anzeigen**
(`github.showIssues`), **GitHub: Workflow-Läufe anzeigen** (`github.showRuns`) und
**GitHub: Benachrichtigungen anzeigen** (`github.showNotifications`) öffnen das Fenster auf einem
bestimmten Segment. Die Zeilenmenüs öffnen sich auch mit der Menütaste,
und die Segmentschaltflächen sind mit Tab erreichbar. Ein Ladeindikator in der Werkzeugleiste ist sichtbar,
während `gh` arbeitet.

![Das Werkzeugfenster GitHub auf seinem Segment Läufe: die Schaltflächen Pull Requests, Issues und Läufe, eine Infozeile mit der Repository-URL, dem Branch master und dem Konto adriandeleon, ein Filterfeld und die letzten Workflow-Läufe, jeder mit Zustandssymbol, Workflow-Name und Commit-Betreff](/screenshots/docs/github-tool-window.png "Das Werkzeugfenster GitHub: Pull Requests, Issues und Workflow-Läufe, direkt aus gh.")

Das Fenster ist **an das Repository gebunden, nicht an die Datei**, sodass es stehen bleibt, während Sie
Tabs wechseln, auch auf den Tab Willkommen.

### Die Infozeile

Eine Zeile unter der Werkzeugleiste zeigt, was das Fenster betrachtet:

- Die **URL des Repositorys**, wie `gh` sie für diesen Ordner ermittelt hat. Klicken Sie darauf, um
  das Repository auf GitHub zu öffnen; ein Rechtsklick kopiert die URL. **GitHub: Repository
  auf GitHub öffnen** (`github.openRepository`) und **GitHub: Repository-URL
  kopieren** (`github.copyRepositoryUrl`) tun dasselbe aus der Palette.
  Die Listen und jede Lauf-Aktion beziehen sich auf dieses Repository.
- Der ausgecheckte **Branch**.
- Das **GitHub-Konto**, mit dem `gh` auf diesem Host angemeldet ist (braucht `gh` 2.81 oder
  neuer).

### Status, „Meine“ und mehr laden

Die Listen der Pull Requests und Issues werden für jeweils einen Status abgerufen. Die
Statusauswahl in der Werkzeugleiste bietet **Offen** (der Standard), **Geschlossen**, **Gemergt**
(nur Pull Requests) und **Alle**. **Meine** (`github.toggleMine`) grenzt die
Liste auf die ein, die Sie geöffnet haben; es gilt für Pull Requests und Issues gemeinsam.
Läufe haben keines der beiden Steuerelemente, und Benachrichtigungen haben nur die Statusauswahl, mit
**Ungelesen** (der Standard) und **Alle**. **GitHub: Liste aktualisieren** (`github.refreshList`)
ruft die angezeigte Liste erneut ab.

Eine Liste zeigt die ersten 50 Pull Requests, Issues oder Benachrichtigungen oder die ersten 30 Läufe. Gibt es
mehr, lautet die letzte Zeile *Die ersten N werden angezeigt — mehr laden*; ihre Aktivierung
ruft den nächsten Schwung ab.

### Filtern und Tasten

Alle Segmente teilen sich **ein Filterfeld**. Es gleicht alles ab, was eine Zeile
zeigt oder im Tooltip trägt (Nummer, Titel, Autor, Branch, Status, Labels sowie Art und Grund einer
Benachrichtigung), und ein vorangestelltes
`#` ist optional, sodass `42` und `#42` beide PR 42 finden. Der Filter wird geleert, wenn Sie das
Segment wechseln (eine Abfrage gegen Pull Requests bedeutet nichts für Läufe), und übersteht
eine Aktualisierung.

Der Filter durchsucht die bereits geladenen Zeilen. Findet er keine davon und
hat GitHub mehr, bietet eine Zeile an, **auf GitHub** nach dem Text **zu suchen** (Pull Requests
und Issues), was auflistet, was GitHub findet, Beschreibungen eingeschlossen. Bei den Pull
Requests bietet eine Nummer wie `#1234` stattdessen an, diesen Pull Request zu öffnen.
Eine Änderung des Filters kehrt zur einfachen Liste zurück.

Das Fenster öffnet sich mit dem Fokus im Filter und der ersten Zeile ausgewählt. `C-n` /
`C-p` bewegen die Auswahl, **ohne das Feld zu verlassen**, Down wechselt in die Liste (wo
auch `n` / `p` allein bewegen, da die Liste keine Texteingabe hat), und Enter öffnet.

### Die ausgewählte Zeile aus der Palette bedienen

Diese Befehle wirken auf die im Werkzeugfenster ausgewählte Zeile, sodass sie sich
aus der Palette ausführen oder an Tasten binden lassen:

- **GitHub: Ausgewählte Zeile auf GitHub öffnen** (`github.openSelected`) öffnet den
  ausgewählten Pull Request, das Issue oder den Lauf im Browser.
- **GitHub: Ausgewählten Pull Request prüfen** (`github.reviewSelectedPr`) und
  **GitHub: Ausgewählten Pull Request auschecken** (`github.checkoutSelectedPr`)
  prüfen den ausgewählten Pull Request oder checken ihn aus.
- **GitHub: Fehlerprotokoll des ausgewählten Laufs anzeigen** (`github.viewSelectedRunLog`)
  zeigt das Protokoll der fehlgeschlagenen Jobs des ausgewählten Laufs.
- **GitHub: Jobs des ausgewählten Laufs anzeigen** (`github.showRunJobs`) und **GitHub:
  Artefakte des ausgewählten Laufs herunterladen** (`github.downloadRunArtifacts`) gehen
  in den ausgewählten Lauf hinein; siehe [Jobs und Artefakte eines Laufs](#a-runs-jobs-and-artifacts).

- **GitHub: Ausgewählten Workflow-Lauf erneut ausführen** (`github.rerunRun`) führt den
  ausgewählten Lauf erneut aus. Ein Lauf, der noch läuft, muss erst fertig werden oder abgebrochen sein.
- **GitHub: Fehlgeschlagene Jobs des ausgewählten Laufs erneut ausführen** (`github.rerunFailedJobs`)
  führt nur die fehlgeschlagenen Jobs eines fehlgeschlagenen Laufs erneut aus.
- **GitHub: Ausgewählten Workflow-Lauf abbrechen** (`github.cancelRun`) bricht einen wartenden
  oder laufenden Lauf ab, nach einer Rückfrage: Ein abgebrochener Lauf lässt sich nicht fortsetzen, nur erneut
  von vorn ausführen.
- **GitHub: URL der ausgewählten Zeile kopieren** (`github.copyUrl`) kopiert die GitHub-URL
  des ausgewählten Pull Requests, Issues, Laufs oder der ausgewählten Benachrichtigung.
- **GitHub: Ausgewählte Benachrichtigung als gelesen markieren** (`github.markNotificationRead`)
  markiert die ausgewählte Benachrichtigung auf GitHub als gelesen.

Ist keine Zeile ausgewählt, sagt jeder davon das und bittet Sie, zuerst eine Zeile auszuwählen.

## Benachrichtigungen

Das Segment **Benachrichtigungen** listet Ihre GitHub-Benachrichtigungen nur für dieses
Repository auf (die anderer Repositorys bleiben auf GitHub), die neuesten zuerst. Jede Zeile
zeigt einen Punkt, solange sie ungelesen ist, worum es in der Benachrichtigung geht (Pull Request,
Issue, Workflow-Lauf oder Check-Suite, Release, Diskussion, Commit), ihren Titel, warum
Sie sie erhalten haben (Review angefragt, erwähnt, zugewiesen, Autor, Kommentar, CI-Aktivität,
Statusänderung, abonniert, Team erwähnt, …) und wie lange ihre letzte Änderung her ist. Die
Statusauswahl wechselt zwischen **Ungelesen** und **Alle**.

Ein Doppelklick oder `Enter` öffnet die Benachrichtigung: Ein Pull Request öffnet seinen Review-Tab,
wie seine Zeile unter Pull Requests, und alles andere öffnet sich auf GitHub in Ihrem
Browser (ein Workflow-Lauf oder eine Check-Suite öffnet die Seite Actions des Repositorys).
Das Öffnen einer Benachrichtigung markiert sie auf GitHub als gelesen. Das Zeilenmenü bietet **Als gelesen
markieren**, Auf GitHub öffnen und URL kopieren.

- **GitHub: Ausgewählte Benachrichtigung als gelesen markieren** (`github.markNotificationRead`)
  markiert die ausgewählte Zeile als gelesen, ohne sie zu öffnen.
- **GitHub: Alle Benachrichtigungen als gelesen markieren** (`github.markAllNotificationsRead`)
  markiert jede Benachrichtigung dieses Repositorys als gelesen und listet sie dann erneut auf.

Benachrichtigungen brauchen ein `gh`-Token mit dem Scope `notifications` (oder `repo`). Fehlt
er dem Token, sagt das Segment es; führen Sie `gh auth refresh -s notifications` aus
und aktualisieren Sie die Liste. Editora fragt Benachrichtigungen nicht regelmäßig ab und zeigt kein Abzeichen für
sie: Die Liste wird abgerufen, wenn Sie das Segment öffnen oder aktualisieren.

Das Fenster von GitLab hat an dieser Stelle ein Segment **To-do-Liste**; siehe
[GitLab](/docs/gitlab#the-to-do-list).

## Einen fehlgeschlagenen CI-Lauf lesen

Ein Doppelklick auf einen fehlgeschlagenen Lauf oder
das Ausführen von **GitHub: CI-Fehlerprotokoll anzeigen…** (`github.viewRunLog`) holt das
Fehlerprotokoll dieses Laufs in einen Tab **CI** der gemeinsamen
Konsole [Ausgabe](/docs/build-tools), mit farbig hervorgehobenen Fehlern und Warnungen.

**Die Stack-Frames sind anklickbar.** Ein CI-Protokoll gibt Pfade so aus, wie sie
auf dem Runner existierten, etwa
`/home/runner/work/your-repo/your-repo/src/main/java/…`, was es auf
Ihrem Rechner nicht gibt. Editora bildet diese auf Ihren lokalen Checkout ab, indem es
schrittweise kürzere, auf das Repository bezogene Pfadenden abgleicht, sodass ein Klick auf einen Frame in einem roten
Build die Datei an dieser Zeile öffnet.

Protokolle werden einmal abgerufen, denn das Protokoll eines beendeten Laufs wächst nicht mehr. Ein sehr großes
Protokoll wird auf seine letzten 3.000 Zeilen gekürzt, wo der Fehler steht, mit einem
Hinweis, dass frühere Ausgabe weggelassen wurde. Die Schaltfläche **Stoppen** der Konsole hält `gh` an,
während ein Protokoll noch heruntergeladen wird, und das tut auch die Anforderung eines anderen Protokolls.

## Jobs und Artefakte eines Laufs

Das Zeilenmenü eines Laufs enthält außerdem **Jobs anzeigen…** und **Artefakte herunterladen…**, für jeden
Lauf, egal in welchem Zustand.

**Jobs anzeigen…** (`github.showRunJobs`) listet die Jobs des Laufs mit ihrem Zustand auf und
wie lange jeder lief (oder *läuft*, *nicht gestartet*). Wählen Sie einen, um sein **ganzes
Protokoll** im Tab CI zu sehen, mit denselben anklickbaren Stack-Frames und demselben 3.000-Zeilen-Ende
wie ein Fehlerprotokoll. Das ist der Weg in einen Job, der bestanden hat. GitHub gibt das Protokoll eines
Jobs erst heraus, wenn der ganze Lauf abgeschlossen ist (`gh run view --log` lehnt
vorher ab), daher sagt bei einem Job, der noch läuft, oder einem Job eines noch laufenden Laufs die
Statusleiste das stattdessen; auf GitLab wird das Protokoll eines laufenden Jobs so angezeigt, wie es
bisher ist.

**Artefakte herunterladen…** (`github.downloadRunArtifacts`) listet auf, was der Lauf
hochgeladen hat, mit der Größe jedes Artefakts. Wählen Sie eines und dann einen Ordner: Editora
lädt es dorthin herunter und entpackt es (`gh run download`) in einen Ordner mit dem Namen des
Artefakts, und die Statusleiste sagt, wo. Ein Artefakt, dessen Aufbewahrungsfrist
abgelaufen ist, wird als *abgelaufen* geführt und nicht heruntergeladen, da GitHub seine
Dateien nicht mehr hat. In einem entfernten Projekt (SSH, WSL oder ein Container) ist Artefakte herunterladen
noch nicht verfügbar: `gh` läuft auf dem entfernten Host und würde die Dateien dort speichern.

Die Pipelines von GitLab haben beides ebenfalls; siehe [GitLab](/docs/gitlab#a-pipelines-jobs-and-artifacts).

## CI-Prüfungen in der Statusleiste

Hat der aktuelle Branch einen Pull Request, zeigt die Statusleiste eine kompakte
Prüfungsanzeige (ein Haken, ein Kreuz oder ein Kreis, dazu die Zahl der Fehlschläge), die den
Pull Request mit seiner Nummer nennt. Sie erscheint von selbst: Editora ruft die Prüfungen einmal
pro Repository und Branch ab, ohne auf einen Befehl zu warten. Ihr Tooltip nennt die Zahlen der
bestandenen, fehlgeschlagenen, ausstehenden und übersprungenen Prüfungen.

Solange eine Prüfung noch aussteht, aktualisiert sich die Anzeige von selbst. Editora fragt
nach 15 Sekunden erneut, dann nach 30 Sekunden, 1 Minute und 2 Minuten, dann alle 5
Minuten, und hört nach etwa zwei Stunden auf. Eine Abfrage, die fällig wird, während das Fenster
keinen Fokus hat, wartet, bis es wieder den Fokus hat. Steht nichts mehr aus, gibt es
**keine Abfrage im Hintergrund**; **GitHub: Aktualisieren** ruft die Prüfungen erneut ab.

Die Anzeige braucht `gh` 2.50 oder neuer.

### Die Liste der Prüfungen

Klicken Sie auf die Anzeige oder führen Sie **GitHub: Pull-Request-Prüfungen anzeigen**
(`github.showChecks`) aus, um eine Liste der Prüfungen des Pull Requests zu öffnen. Fehlgeschlagene Prüfungen
kommen zuerst, dann ausstehende. Jede Zeile zeigt den Zustand der Prüfung, ihren Namen und
ihren Workflow, mit:

- **Öffnen**, das diese Prüfung auf GitHub öffnet.
- **Fehlerprotokoll anzeigen**, bei einem fehlgeschlagenen Job von GitHub Actions, das das Protokoll in
  den Tab **CI** lädt, wie unter [Einen fehlgeschlagenen
  CI-Lauf lesen](#reading-a-failed-ci-run) beschrieben. Eine Prüfung, die ein externer Dienst meldet, hat kein
  Protokoll, das `gh` abrufen kann, und bietet daher nur den Link an.

Die Liste hat ihre eigene Schaltfläche **Aktualisieren** und lässt sich mit der Tastatur bedienen (Tab,
Enter, Escape).

Wenn `gh` die Prüfungen nicht nachschlagen kann (offline, ein Ratenlimit, eine abgelehnte Anmeldung),
wird das nicht so verstanden, dass der Branch keinen Pull Request hat: Die Anzeige behält, was
sie gezeigt hat, die Liste sagt, warum das Nachschlagen fehlgeschlagen ist, und Editora versucht es nach
einigen Minuten erneut (höchstens dreimal, danach bei **GitHub: Aktualisieren**). Ein erneuter Versuch, der
fällig wird, während das Fenster keinen Fokus hat, wartet, bis es wieder den Fokus hat.

### Was Editora GitHub von sich aus fragt

Neben den Prüfungen ruft Editora `gh` in einem Fall ungefragt auf. Um zu entscheiden, ob
das Werkzeugfenster angezeigt wird, prüft es, ob `gh` angemeldet ist, und fragt einmal pro
Repository GitHub, ob es einen offenen Pull Request, ein offenes Issue oder
einen Workflow-Lauf gibt. Diese Aufrufe im Hintergrund drehen den Ladeindikator des Werkzeugfensters nicht und
werden nicht in das Protokoll **GitHub** der Konsole Ausgabe geschrieben.

## Das Menü Git

**Git ▸ GitHub** ist ein Untermenü mit den GitHub-Befehlen: das Werkzeugfenster und
seine Segmente, Erstellen, Prüfen, Auschecken und Review absenden, die Liste der Prüfungen
und das CI-Fehlerprotokoll, die Lauf-Aktionen, **Datei auf GitHub öffnen**, **URL der
ausgewählten Zeile kopieren** und **Aktualisieren**.

## Befehle

| Befehl | ID |
| --- | --- |
| GitHub: Pull-Request-Diff ansehen… | `github.viewPrDiff` |
| GitHub: Pull-Request-Review absenden… | `github.submitReview` |
| GitHub: Pull Request auschecken… | `github.checkoutPr` |
| GitHub: Pull Request erstellen… | `github.createPr` |
| GitHub: Datei auf GitHub öffnen | `github.openOnGitHub` |
| GitHub: Pull Requests anzeigen | `github.showPrs` |
| GitHub: Issues anzeigen | `github.showIssues` |
| GitHub: Workflow-Läufe anzeigen | `github.showRuns` |
| GitHub: Benachrichtigungen anzeigen | `github.showNotifications` |
| GitHub: Ausgewählte Benachrichtigung als gelesen markieren | `github.markNotificationRead` |
| GitHub: Alle Benachrichtigungen als gelesen markieren | `github.markAllNotificationsRead` |
| GitHub: Pull-Request-Prüfungen anzeigen | `github.showChecks` |
| GitHub: CI-Fehlerprotokoll anzeigen… | `github.viewRunLog` |
| GitHub: Ausgewählten Workflow-Lauf erneut ausführen | `github.rerunRun` |
| GitHub: Fehlgeschlagene Jobs des ausgewählten Laufs erneut ausführen | `github.rerunFailedJobs` |
| GitHub: Ausgewählten Workflow-Lauf abbrechen | `github.cancelRun` |
| GitHub: Jobs des ausgewählten Laufs anzeigen | `github.showRunJobs` |
| GitHub: Artefakte des ausgewählten Laufs herunterladen | `github.downloadRunArtifacts` |
| GitHub: URL der ausgewählten Zeile kopieren | `github.copyUrl` |
| GitHub: Aktualisieren | `github.refresh` |
| Werkzeugfenster: GitHub | `tool.github` (`M-g p`) |
| GitHub: Umschalten | `view.toggleGithub` |

## Grenzen

Die Integration kann nur, was `gh` kann, einschließlich seiner Aufrufe von `gh api`. Kommentare zu Dateien, die nicht im Diff des Pull Requests
stehen, werden nicht unterstützt. Diffs von Pull Requests werden als Ganzes abgerufen statt pro Datei
(siehe [Große Pull Requests](#large-pull-requests) für die Ausnahme), und eine Datei
ohne Textänderungen, etwa eine Umbenennung, eine Änderung des Modus oder eine Binärdatei, hat keinen
Diff zum Anzeigen.

Die Integration ist außerdem im [Einfachen UI-Modus](/docs/workspace) ausgeschaltet, zusammen mit
den anderen schwereren Funktionen.

---
title: GitLab (Alpha)
description: "Merge Requests, Issues und Pipelines über Ihre eigene glab-CLI: prüfen, auschecken, erstellen, genehmigen, kommentieren und fehlgeschlagene Jobs lesen."
source: 228a9646f752
---

> **Alpha.** Die GitLab-Integration ist neu und hat noch Ecken und Kanten. Sie ist **standardmäßig
> ausgeschaltet**: Schalten Sie sie in **Einstellungen → Versionsverwaltung → GitLab** (markiert als
> *Alpha*) oder mit **GitLab: Umschalten** (`view.toggleGitlab`) ein.

Editora spricht mit GitLab über die [`glab`-CLI](https://gitlab.com/gitlab-org/cli),
die Sie bereits installiert und angemeldet haben. **Editora verarbeitet niemals ein Token.** Es
ruft `glab` auf, so wie die [GitHub-Integration](/docs/github) `gh` aufruft, sodass
gitlab.com und selbst verwaltete GitLab-Instanzen beide funktionieren, ohne eigene
Host-Konfiguration.

Sie funktioniert wie die GitHub-Integration, mit den Begriffen von GitLab: ein **Merge Request**,
wo GitHub einen Pull Request hat, eine **Pipeline**, wo GitHub einen Workflow-Lauf hat,
und die **Jobs** der Head-Pipeline, wo GitHub Prüfungen hat. Alles, was hier nicht
beschrieben ist, funktioniert so, wie es die [Seite GitHub](/docs/github) beschreibt.

Sobald sie eingeschaltet ist, bleibt sie unsichtbar, bis alle diese Bedingungen erfüllt sind:

1. Die [Git-Unterstützung](/docs/git) ist eingeschaltet.
2. `glab` liegt in Ihrem `PATH` (oder sein Ort ist in **glab-Befehl / -Pfad** auf
   der Einstellungsseite festgelegt oder mit **GitLab: glab-Befehl festlegen…**, `gitlab.setCommand`).
3. `glab` ist angemeldet (`glab auth status`).
4. Eines der Remotes des Repositorys verweist auf einen GitLab-Host: einen Host mit `gitlab`
   im Namen oder einen beliebigen Host, auf dem `glab` ein Konto hat.
5. Das Repository hat einen offenen Merge Request, ein offenes Issue oder eine Pipeline.

Schlägt eine davon fehl, erscheinen das Werkzeugfenster GitLab und die Anzeige in der Statusleiste nicht,
und jeder Befehl meldet den Grund.

## Anmelden

Die Authentifizierung findet außerhalb des Editors statt. Führen Sie aus:

```bash
glab auth login
```

Für eine selbst verwaltete Instanz fügen Sie `--hostname gitlab.example.com` hinzu. Führen Sie dann
**GitLab: Aktualisieren** (`gitlab.refresh`) aus oder verwenden Sie einfach einen beliebigen GitLab-Befehl: Ein
Befehl, der `glab` fehlend oder abgemeldet vorfindet, prüft erneut.

## Das Werkzeugfenster GitLab

**Werkzeugfenster: GitLab** (`tool.gitlab`) öffnet ein Fenster wie das von GitHub, mit
vier Segmenten:

- **Merge Requests**: Ein Doppelklick (oder **Diff ansehen**) öffnet den Merge Request in
  einem Review-Tab; **Auschecken** führt `glab mr checkout` aus.
- **Issues**: öffnen sich im Browser.
- **Läufe** (Pipelines): **Fehlerprotokoll anzeigen** gibt das Protokoll der fehlgeschlagenen Jobs der Pipeline
  (nicht derer, die fehlschlagen dürfen) im Tab CI der Konsole Ausgabe aus; **Fehlgeschlagene
  Jobs erneut ausführen** wiederholt ihre fehlgeschlagenen und abgebrochenen Jobs; **Erneut ausführen** startet eine neue
  Pipeline auf demselben Branch oder Tag; **Lauf abbrechen** fragt zuerst nach. Eine Pipeline,
  die auf einen manuellen Job wartet, wird als wartend angezeigt; sie wird auf GitLab gestartet.
- **To-do-Liste**: Ihre GitLab-To-dos für dieses Projekt; siehe
  [Die To-do-Liste](#the-to-do-list).

Der Statusfilter, **Meine** (die Merge Requests und Issues, die Sie geöffnet haben), das
Filterfeld, seine Suche auf GitLab und **mehr laden** funktionieren wie auf GitHub.

## Die To-do-Liste

Das Segment **To-do-Liste** (**GitLab: To-do-Liste anzeigen**,
`gitlab.showNotifications`, auch unter Git ▸ GitLab) ist das Gegenstück von GitLab zu den
Benachrichtigungen von GitHub. Es listet Ihre To-dos nur für dieses Projekt auf
(`glab api todos?project_id=:id`), die neuesten zuerst; die anderer Projekte bleiben
auf GitLab. Jede Zeile zeigt einen Punkt, solange das To-do offen ist, worum es geht
(Merge Request, Issue, Commit, Epic, Design, Alarm, …), seinen Titel, warum es
angelegt wurde (Review angefragt, zugewiesen, erwähnt, an Sie gerichtet, Pipeline fehlgeschlagen,
Genehmigung erforderlich, nicht zusammenführbar, von Ihnen hinzugefügt, …) und wie lange seine letzte Änderung
her ist. Die Statusauswahl wechselt zwischen **Offen** und **Alle**, das auch
die bereits erledigten auflistet.

Ein Doppelklick oder `Enter` öffnet das To-do: Ein Merge Request öffnet seinen Review-Tab, wie
seine Zeile unter Merge Requests, und alles andere öffnet sich auf GitLab in Ihrem
Browser. Das Öffnen eines offenen To-dos markiert es auf GitLab als erledigt. Das Zeilenmenü bietet
**Als erledigt markieren**, Auf GitLab öffnen und URL kopieren.

- **GitLab: Ausgewähltes To-do als erledigt markieren** (`gitlab.markNotificationRead`)
  markiert das ausgewählte To-do als erledigt, ohne es zu öffnen.
- **GitLab: Alle To-dos dieses Projekts als erledigt markieren**
  (`gitlab.markAllNotificationsRead`) markiert die offenen To-dos dieses Projekts als erledigt,
  eines nach dem anderen, und listet sie dann erneut auf. Das eigene „Alle als erledigt markieren“ von GitLab würde
  auch die To-dos jedes anderen Projekts als erledigt markieren und wird daher nicht verwendet. Ein To-do, das
  eintrifft, während dies läuft, bleibt offen.

Die To-do-Liste braucht ein `glab`-Token mit dem Scope `api`. Wenn GitLab
das Token wegen seines Scopes ablehnt, sagt das Segment es; melden Sie sich mit `glab auth login`
und einem solchen Token erneut an. Jede andere Ablehnung (ein Projekt, das Sie nicht sehen dürfen, ein gesperrtes
Konto) wird so angezeigt, wie GitLab sie liefert. Editora fragt To-dos nicht regelmäßig ab und zeigt kein Abzeichen für sie.

## Jobs und Artefakte einer Pipeline

Das Zeilenmenü einer Pipeline enthält außerdem **Jobs anzeigen…** und **Artefakte herunterladen…**, für
jede Pipeline, egal in welchem Zustand. In der Palette heißen sie **GitLab: Jobs
der ausgewählten Pipeline anzeigen** (`gitlab.showRunJobs`) und **GitLab: Artefakte der
ausgewählten Pipeline herunterladen** (`gitlab.downloadRunArtifacts`).

**Jobs anzeigen…** listet die Jobs der Pipeline auf, jeden mit seiner Stage, seinem Zustand und wie
lange er lief (oder *läuft*, *nicht gestartet*). Wählen Sie einen, um sein **ganzes Protokoll** im
Tab CI zu sehen, so wie es in diesem Moment ist, mit denselben anklickbaren Stack-Frames und
demselben 3.000-Zeilen-Ende wie ein Fehlerprotokoll. Das ist der Weg in einen Job, der bestanden hat, oder in einen Job
einer noch laufenden Pipeline. Ein wiederholter Job wird einmal angezeigt, als sein letzter Versuch.

**Artefakte herunterladen…** listet die Jobs der Pipeline auf, die ein Artefakt-Archiv behalten haben,
jeden nach seinem Job benannt und mit der Größe des Archivs. Wählen Sie einen und dann einen
Ordner: Editora lädt das Archiv dieses Jobs herunter
(`glab api projects/:fullpath/jobs/<id>/artifacts`) und entpackt es dort, in einen Ordner mit
dem Namen des Jobs, und die Statusleiste sagt, wo. Das Archiv wird über die
ID des Jobs abgerufen, sodass es immer der Job dieser Pipeline ist, nicht der neueste dieses Namens auf
dem Branch. Ein Archiv mit einem Eintrag, der außerhalb dieses Ordners landen würde (ein
`../`-Pfad, ein absoluter Pfad oder ein Pfad durch einen symbolischen Link), wird
als Ganzes abgelehnt, und nichts wird entpackt. Ein Archiv nach seinem Ablaufdatum wird als
*abgelaufen* geführt und nicht heruntergeladen, da GitLab seine Dateien nicht mehr hat.

## Einen Merge Request prüfen

Der Review-Tab zeigt die Beschreibung und die geänderten Dateien des Merge Requests, gelesen
aus der GitLab-API. **Review absenden…** bietet **Kommentieren** und **Genehmigen** an (GitLab
hat kein Review „Änderungen anfordern“, das ein API-Client senden kann). Ein Review aus dem Tab
ist an den Head-Commit gebunden, den er geladen hat: Zeilenkommentare, die Sie in seinen Datei-Diffs
entworfen haben, werden als Diff-Diskussionen auf diesen Zeilen gesendet, dann der Kommentar, dann die
Genehmigung, die GitLab ablehnt, wenn inzwischen neue Commits gepusht wurden. Hat sich der
Head bewegt, bevor Sie absenden, wird nichts gesendet, und die Statuszeile sagt, dass Sie
aktualisieren sollen.

Diff-Diskussionen, die schon am Merge Request hängen, sind auf ihren Zeilen markiert, mit
**Antworten** und **Erledigt** / **Wieder öffnen**. Eine Diskussion auf einem früheren Head wird
als veraltet aufgeführt, mit ihrer ursprünglichen Zeile.

GitLab führt keine Markierung „angesehen“ pro Benutzer, die `glab` lesen kann, daher hat der Review-Tab
keine Kästchen **Angesehen** und keinen Link **Änderungen seit deinem letzten Review**.

## Pipeline-Status in der Statusleiste

Auf einem Branch mit einem offenen Merge Request zeigt die Statusleiste die Jobs seiner
Head-Pipeline, zusammengefasst wie auf GitHub (✓, ✗ oder ○ mit den Zahlen), und fragt regelmäßig nach,
solange einer aussteht. Merge Requests werden so geschrieben, wie GitLab sie schreibt
(`!12`), hier und überall sonst in Editora. Klicken Sie darauf (oder führen Sie **GitLab: Merge-Request-Prüfungen anzeigen** aus,
`gitlab.showChecks`), um die Liste der Jobs zu sehen, mit einem Link zu jedem und dem Protokoll eines
fehlgeschlagenen.

## Einen Merge Request erstellen

**GitLab: Merge Request erstellen…** (`gitlab.createPr`) öffnet dasselbe Formular wie auf
GitHub, ausgefüllt aus den Commits des Branches und der Standardvorlage des Projekts
(`.gitlab/merge_request_templates/Default.md`). Ziel-Branch, Entwurf,
Reviewer, Zuständige und Labels gehen an `glab mr create`; die Beschreibung geht über
dessen Standardeingabe.

## Auf GitLab öffnen

**GitLab: Datei auf GitLab öffnen** (`gitlab.openOnGitLab`) öffnet die aktive Datei an
der Zeile des Cursors auf dem aktuellen Branch.

## Bekannte Grenzen der Alpha

- Die Texte in anderen Sprachen als Englisch wurden aus denen für GitHub abgeleitet und brauchen die Durchsicht
  durch Muttersprachler.
- Ein Merge Request in einem Projekt, dessen Instanz über einen Nicht-Standard-Port erreicht wird,
  wird über das Remote geprüft, das `glab` wählt, nicht über die eigene Adresse des Merge
  Requests.
- Eine GitLab-Instanz, die unter einem Unterpfad installiert ist (`example.com/gitlab/…`), wird für
  Reviews noch nicht unterstützt.

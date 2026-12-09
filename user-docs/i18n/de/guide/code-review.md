---
title: Code-Review
description: "Zeilen der Dateien Ihres Repositorys kommentieren, Änderungen vorschlagen und Review-Threads beantworten, erledigen oder ablehnen, im Editor und in Diffs."
source: 53ce029cbda3
---

Mit Editora prüfen Sie Code dort, wo Sie ihn lesen. Ein **Review-Thread** ist ein
Kommentar zu einer oder mehreren Zeilen einer Datei in einem Git-Repository, samt den Antworten
darauf. Threads folgen ihren Zeilen, wenn sich die Datei ändert, und sagen Bescheid, wenn der Code,
um den es ging, verschwunden ist. Sie gehören Ihnen und bleiben auf diesem Computer, es sei denn, Sie
entscheiden sich, [sie im Projekt zu speichern](#keeping-threads-in-the-project).

## Zeilen kommentieren

Markieren Sie die Zeilen (oder setzen Sie den Cursor auf eine) und führen Sie **Review-Kommentar hinzufügen**
(`review.addComment`) aus, über die Befehlspalette oder das Kontextmenü des Editors.
Schreiben Sie den Kommentar in das Feld, das sich öffnet; er ist Markdown. **Kommentieren**
speichert ihn.

**Änderung vorschlagen** (`review.suggestChange`) beginnt den Kommentar mit den
markierten Zeilen in einem Vorschlagsblock, wie auf GitHub:

````markdown
Use a clearer name.

```suggestion
    int retryCount = 3;
```
````

Ändern Sie die Zeilen im Block so, wie sie sein sollen. Jeder Kommentar kann
auf diese Weise einen Vorschlag enthalten, auch eine Antwort.

## Einen Thread lesen und beantworten

Ein Thread erscheint als Markierung nach seiner letzten Zeile, wie die Code-Lens eines Sprachservers:
`💬 2 · Use a clearer name.` nennt die Zahl der Kommentare und den Anfang
des ersten. Klicken Sie darauf, oder führen Sie **Review-Thread anzeigen** (`review.showThread`) mit
dem Cursor auf seinen Zeilen aus, um seine Karte unter den Zeilen zu öffnen. Die Karte zeigt jeden
Kommentar mit Autor und Uhrzeit und das, was ein Vorschlag vorschlägt. Von dort aus
können Sie:

| Schaltfläche | Was sie tut |
| --- | --- |
| **Antworten** | Fügt hinzu, was Sie in das Feld geschrieben haben. Eine Antwort auf einen erledigten oder abgelehnten Thread öffnet ihn wieder. |
| **Erledigt** / **Wieder öffnen** | Markiert den Thread als erledigt oder als nicht mehr erledigt. |
| **Ablehnen…** | Schließt den Thread, ohne darauf einzugehen, mit dem Grund, den Sie angeben. Der Grund wird aufbewahrt. |
| **Vorschlag übernehmen** | Ersetzt die Zeilen des Threads durch den neuesten Vorschlag, als eine Bearbeitung, die Rückgängig zurücknimmt, und markiert den Thread als erledigt. Gespeichert wird erst, wenn Sie speichern. |
| **Bearbeiten** | Ändert Ihren neuesten Kommentar im Thread. |
| **Löschen** | Löscht den Thread und alle seine Kommentare, nach einer Rückfrage. |

**Nächster Review-Kommentar** (`review.next`) und **Vorheriger Review-Kommentar**
(`review.previous`) bewegen den Cursor von Thread zu Thread in der Datei und
springen an den Enden zum anderen Ende.

![Ein Review-Thread, geöffnet über Zeile 50 von Shelf.java: Pfad und Zeile, der Kommentar „Round the subtotal to cents before it goes into total“ mit Autor und Uhrzeit, ein Antwortfeld und die Schaltflächen Antworten, Erledigt, Ablehnen, Vorschlag übernehmen, Mit Agent beheben, Bearbeiten und Löschen](/screenshots/docs/review-comment.png "Der Thread eines Kommentars, an seiner Zeile geöffnet.")

## Wenn sich der Code ändert

Ein Thread ist am Text seiner Zeilen und ein wenig von deren Umgebung verankert,
wie eine [persönliche Notiz](/docs/bookmarks-notes). Bearbeitungen verschieben seine Markierung
mit den Zeilen; beim Speichern wird der Thread dort festgehalten, wo seine Zeilen jetzt stehen.
Werden seine Zeilen geändert oder gelöscht, ist der Thread **veraltet**: Seine Karte
sagt das, und **Vorschlag übernehmen** wird abgelehnt, da die Zeilen, die er ersetzen würde,
nicht mehr da sind. Kommen die Zeilen zurück, durch ein Rückgängig oder ein Zurücksetzen, kommt auch der
Thread zurück.

Eine Datei, die Sie im Werkzeugfenster Projekt umbenennen oder verschieben, nimmt ihre Threads mit,
ebenso ein Ordner. **Speichern unter** legt eine Kopie ohne eigene Threads an: Das
Original behält sie.

## In einem Diff

In einem Diff nebeneinander, dessen eine Seite Ihre Datei ist, wie sie auf der Festplatte liegt (eine Datei
verglichen mit HEAD, einem Branch oder einer Revision, oder eine Änderung im Arbeitsbaum), markiert
der Rand dieser Seite die Zeilen mit einem Thread. Ein Klick auf die Markierung öffnet die
Datei am Thread mit seiner Karte. **Review-Kommentar hinzufügen** und **Änderung
vorschlagen** funktionieren dort ebenfalls, mit dem Cursor oder der Auswahl auf der Seite Ihrer Datei.

## Mehrere Dateien prüfen

Ein Review mehrerer Dateien (**Arbeitskopie prüfen**, **Bereitgestellte Änderungen
prüfen**, ein Stash, zwei Revisionen oder eine Patch-Datei) listet sie nach Art auf: zuerst
Quellcode, dann Tests, Konfiguration, Dokumentation und generierte Dateien wie Lock-Dateien
und minifizierte oder gebaute Ausgaben. Innerhalb des Quellcodes und innerhalb der Tests steht eine Datei, die
eine andere Datei des Reviews verwendet, vor jener Datei, sodass Sie das Verwendete
vor dem Verwendenden lesen: Eine Datei gilt als verwendet, wenn eine andere sie nennt (ihren
Dateinamen ohne Endung, als ganzes Wort). Reine Textdateien und Dateien, deren
Namen kürzer als drei Zeichen sind, bleiben dabei außen vor, und Dateien, die
sich gegenseitig oder gar nichts verwenden, behalten ihre Reihenfolge.

Generierte Dateien sind zunächst ausgeblendet: **N generierte Dateien anzeigen** unter der Liste
holt sie gedimmt zurück, und **Generierte Dateien ausblenden** blendet sie wieder aus. Ein Review,
das nur aus generierten Dateien besteht, zeigt sie alle. Hat das Review mehr als eine
Art, markiert eine kleine Überschrift, wo jede Art beginnt.

**Diff: Agent um eine Führung durchs Review bitten** schickt die Diffs des Reviews in dieser
Reihenfolge an den [KI-Agenten](/docs/ai) und fragt, was die Änderung bewirkt, wo sie
am wahrscheinlichsten falsch ist und in welcher Reihenfolge man sie lesen sollte. Der Agent wird gebeten, keine
Datei zu ändern. Ist der KI-Agent aus, die KI-Aktionen aber an, schreiben stattdessen die KI-Aktionen
die Führung; sind beide aus, sagt die Statusleiste, was einzuschalten ist. Bis zu 80.000 Zeichen
Diff werden gesendet; der Prompt sagt, wie viele Dateien ausgelassen wurden.

**Diff: Führung durchs Review mit KI-Aktionen** verwendet immer die KI-Aktionen (den
Anbieter und das Modell unter Einstellungen → KI-Aktionen): Die Führung erscheint fortlaufend in einem neuen
Tab `walkthrough.md`, als Markdown-Vorschau angezeigt, wie bei **KI: Auswahl
erklären**, und endet mit dem Anbieter und dem Modell, die sie geschrieben haben.

## Angesehene Dateien

Ein Review mehrerer Dateien (**Arbeitskopie prüfen**, **Bereitgestellte Änderungen
prüfen**, ein Stash oder zwei Revisionen) hat neben jeder Datei ein Kästchen, um sie als angesehen zu markieren,
und zählt die bisher angesehenen Dateien. Wenn Sie die Datei markieren, die Sie gerade lesen, geht es
zur nächsten, die Sie noch nicht angesehen haben. **Diff: Datei im Review als angesehen markieren**
tut dasselbe über die Tastatur.

Die Markierungen werden pro Repository im Konfigurationsordner von Editora aufbewahrt, nie im
Projekt, sodass ein Review, das Sie erneut öffnen, sie noch kennt. Eine Datei, deren Diff sich
geändert hat, seit Sie sie markiert haben, erscheint wieder als nicht angesehen. Zu Pull-Requests siehe
[GitHub](/docs/github): Deren Markierungen sind die von GitHub.

## Das Fenster Review-Kommentare

**Werkzeugfenster: Review-Kommentare** (`tool.reviews`) listet die Threads des
Repositorys der aktiven Datei auf, nach Datei. Tippen Sie, um nach Pfad, Text oder Autor zu filtern.
**Erledigte und abgelehnte** zeigt auch diese. **Enter** oder ein Doppelklick öffnet
einen Thread an seinen Zeilen mit seiner Karte, **Delete** löscht ihn, und das Menü jeder Zeile
hat **Öffnen**, **Erledigt** oder **Wieder öffnen** und **Löschen**.

![Shelf.java mit einer Kommentarmarkierung und ihren ersten Wörtern am Ende von Zeile 50, rechts das Fenster Review-Kommentare, das diesen offenen Thread unter seiner Datei auflistet, mit einem Filterfeld und einem Schalter für Erledigte](/screenshots/docs/review-comments-window.png "Das Fenster Review-Kommentare listet die Threads des Projekts nach Datei auf.")

## Agenten

Ein über [MCP](/docs/mcp#review-comments) verbundener Agent, etwa Claude Code,
kann die Threads lesen, eigene an Zeilen hinzufügen, die er geprüft hat, antworten und einen
Thread als erledigt markieren, sobald er getan hat, worum der Thread bittet, mit einer Notiz, die das sagt. Seine
Kommentare tragen seinen Namen; ein Befund, den er mit einem Schweregrad markiert, zeigt diesen zuerst,
`◆ IMPORTANT · Off by one`, und seine Karte nennt die Kategorie. Sie beantworten sie, markieren sie als erledigt
oder lehnen sie ab wie jeden anderen Thread.

In Claude Code bittet `/mcp__editora__review_changes` ihn, Ihre
nicht committeten Änderungen zu prüfen und seine Befunde hier zu hinterlassen, und
`/mcp__editora__fix_open_comments` bittet ihn, die offenen Threads abzuarbeiten
(siehe [MCP-Prompts](/docs/mcp#prompts)).

## Befunde

Ein Befund ist ein Thread, den ein Agent mit einem Schweregrad markiert hat: blocker, important,
minor oder nit. **Befunde** im Fenster Review-Kommentare
(`review.toggleFindings`) listet nur diese auf, aus allen Dateien zusammen, die schwersten
zuerst. Das Menü jeder Zeile hat, wie die Karte:

| Zeile | Was sie tut |
| --- | --- |
| **Mit Agent beheben** | Schickt dem Panel [KI-Agent](/docs/ai#ai-agent), was zu beheben ist: die Datei und ihre Zeilen, wie sie jetzt sind, jeden Kommentar und den Vorschlag, falls es einen gibt. Markieren Sie den Thread als erledigt, sobald das getan ist. |
| **Behebungs-Prompt kopieren** | Kopiert denselben Text, um ihn in einen Agenten in einem Terminal einzufügen, etwa Claude Code. Er enthält die ID des Threads, sodass ein Agent mit den MCP-Werkzeugen von Editora den Thread selbst als erledigt markieren kann. |
| **Ablehnen…** | Schließt den Befund mit Ihrem Grund. |

**Review-Thread mit Agent beheben** (`review.fixWithAgent`) und **Behebungs-Prompt
kopieren** (`review.copyFixPrompt`) tun dasselbe für den Thread am Cursor.
Sie funktionieren bei jedem Thread, auch bei einem Kommentar von Ihnen.

Ein abgelehnter Befund bleibt abgelehnt: Ein Agent, der erneut einen Befund an
denselben Zeilen hinzufügen will, wird abgewiesen und erfährt Ihren Grund.

### Alle Ihre Kommentare auf einmal senden

**Review-Kommentare an den Agenten senden** (`review.sendWaitingToAgent`, unter KI →
Mit Agent prüfen, und **An Agenten senden** oben im Fenster Review-Kommentare) schickt dem KI-Agenten
jeden offenen Thread des Repositorys, das Sie prüfen und in dem das letzte Wort
Ihres ist, in einer Nachricht, Datei für Datei und Zeile für Zeile. Kommentieren Sie die Zeilen eines
Diffs beim Lesen und senden Sie dann alle: Die Korrekturen des Agenten kommen als sein
nächster Zug zurück, den Sie wie jeden anderen prüfen. Die Schaltfläche zählt die wartenden
Threads. Jeder Thread wird einmal gesendet; antworten Sie darauf (etwa nachdem der Agent geantwortet hat),
und er wartet wieder. Ein eigener Befund des Agenten wird ihm erst zurückgeschickt, wenn Sie
antworten. Markieren Sie jeden Thread als erledigt, sobald er erledigt ist.

## Threads im Projekt speichern

Threads werden in `reviews.json` im
[Konfigurationsordner](/docs/configuration) von Editora aufbewahrt, pro Repository: privat für Sie und diesen
Computer. Schalten Sie **Einstellungen → Git → Review-Kommentare im Projekt speichern** ein, um
die Threads jedes Repositorys stattdessen in dessen eigener `.editora/reviews.json` aufzubewahren,
die Sie committen und teilen können. Bereits geschriebene Threads bleiben, wo sie
geschrieben wurden.

Alle Fenster teilen eine Kopie der Threads eines Repositorys. Ändert sich die Datei
auf der Festplatte (ein Pull, ein Branch-Wechsel, der Commit eines Teammitglieds), werden Ihre Änderungen
Thread für Thread und Kommentar für Kommentar mit ihr zusammengeführt, sodass keine Seite etwas verliert. Kann
die Datei nicht gelesen werden, etwa weil ein Merge Konfliktmarkierungen darin hinterlassen hat
oder eine neuere Editora-Version sie geschrieben hat, überschreibt Editora sie nie: Die Statusleiste
sagt, warum, Ihre neuen Kommentare bleiben im Speicher, und sie werden der Datei hinzugefügt,
sobald sie wieder gelesen werden kann (wenn Sie das nächste Mal eine der Dateien des Repositorys
öffnen).

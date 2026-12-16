---
title: ADE (Agent-Sitzungen)
description: "Ein zweites Editora-Fenster rund um Agent-Sitzungen: eine Liste davon über Projekte hinweg, jede in einem eigenen Git-Worktree, mit Plan, Diff, Terminal, Dateien, Tests und Problemen neben dem Verlauf."
source: f1d5413a2915
---

Die **ADE** (agentische Entwicklungsumgebung) ist eine zweite Art von Editora-Fenster,
gemacht, um Coding-Agenten laufen zu lassen. Während das IDE-Fenster um Ihre
Dateien herum aufgebaut ist, ist die ADE um **Sitzungen** herum aufgebaut. Eine Sitzung ist der Name der ADE
für einen Agent-Chat, wie ihn das Panel KI-Agent der IDE nennt. Die ADE listet sie
über alle Ihre Projekte hinweg auf, zeigt in der Mitte den Verlauf der offenen Sitzung
und daneben einen Seitenbereich mit dem, was diese Sitzung tut: ihr Plan, ihre
Änderungen, ein Terminal in ihrem Ordner, ihre Tests und ihre Probleme.

Sie führt dieselben Agenten aus wie das Panel [KI-Agent](/docs/ai#ai-agent), im selben
Editora, über dieselben Sitzungen. Sie ist **Alpha**: Der Kopf sagt es, und Teile,
die unter [Noch nicht da](#not-there-yet) stehen, kommen noch.

## Wann Sie sie verwenden

| Verwenden Sie das Panel KI-Agent in einem IDE-Fenster, wenn… | Verwenden Sie die ADE, wenn… |
| --- | --- |
| Sie selbst am Code arbeiten und den Agenten nebenbei um Hilfe bitten | der Agent die Arbeit macht und Sie zusehen, antworten und prüfen |
| eine Sitzung auf einmal genügt | mehrere Sitzungen gleichzeitig laufen, in einem Projekt oder in mehreren |
| Sie die Änderungen des Agenten sofort in Ihren geöffneten Puffern haben wollen | jede Sitzung auf einem eigenen Branch arbeiten soll, getrennt von Ihren Dateien |
| Sie selbst schrittweise durch einen Debugger gehen wollen oder in der Sitzung die Spring-Werkzeuge oder Änderungsvorschläge brauchen | Sie vor allem Verläufe lesen, Freigaben beantworten und Blöcke behalten oder rückgängig machen |

Sie können beides verwenden. Eine Sitzung, die im einen begonnen wurde, erscheint im anderen, und das Öffnen einer Datei
aus der ADE bringt Sie in ein IDE-Fenster.

## Bevor Sie beginnen

Die ADE führt den Agenten aus, den Sie für das Panel KI-Agent eingerichtet haben:

1. Schalten Sie KI und den KI-Agenten ein. Beide sind in einem neuen Editora aus. Solange sie
   aus sind, zeigen das leere Fenster der ADE und der Dialog **Neue Sitzung** **KI ist in Editora
   ausgeschaltet** mit einer Schaltfläche **KI einschalten**, die beides einschaltet, so wie
   **KI aktivieren** und **KI-Agent aktivieren** unter **Einstellungen → KI** (siehe
   [Einschalten](/docs/ai#turning-it-on)). Der Agent ist ein Programm auf Ihrem
   Computer: Er sendet Ihre Prompts und die Dateien, die er liest, an seinen Anbieter
   (Anthropic, bei Claude Code). **Starten** bleibt aus, bis KI eingeschaltet ist. Die
   Karte des leeren Fensters hat außerdem **Den Agenten die Werkzeuge von Editora geben**,
   angehakt: Sitzungen bekommen mit KI die eigenen Werkzeuge von Editora (Diagnosen,
   Code-Navigation, Testergebnisse, den Browser). Nur die Sitzungen der ADE erreichen sie: Der
   [MCP-Server](/docs/mcp) für andere Programme bleibt so, wie Sie ihn in den Einstellungen gesetzt haben.
   Nehmen Sie den Haken weg, um Sitzungen ohne sie zu starten.
2. Installieren Sie einen ACP-Agenten und prüfen Sie seinen Befehl unter **Einstellungen → KI-Agent**.
   Das leere Fenster der ADE listet die Agenten auf, die es auf diesem Computer gefunden hat. Findet es
   keinen, sagt es, wie Sie Claude Code installieren, mit einem Link auf die Seite dieses Handbuchs
   zum Einrichten eines Agenten.

Die Hauptschaltfläche des leeren Fensters ist der erste Schritt, der noch zu tun ist: **KI einschalten**,
solange KI aus ist, keine, solange kein Agent gefunden wird, und danach **Neue Sitzung**.
In einem niedrigen Fenster scrollt seine Spalte.

Wird KI später ausgeschaltet, sagt das Öffnen einer Sitzung oder das Senden an sie *KI ist ausgeschaltet, daher kann kein
Agent laufen*, mit **KI einschalten** daneben.

Ist die ADE das erste Fenster, das Editora überhaupt öffnet, fragt ihr leeres Fenster auch,
welche Tasten Ihre Finger kennen, wie es die Willkommensseite der IDE tut: Wählen Sie eine Tastenbelegung, oder
behalten Sie die vorhandene.

### Dauerhafte Anweisungen

Was Sie jedem Agenten jedes Mal sagen würden (*führe die Tests aus, bevor du sagst, dass
du fertig bist*, *pushe nie, ohne zu fragen*), gehört in Ihre dauerhaften
Anweisungen. Führen Sie **ADE: Dauerhafte Anweisungen bearbeiten** in der Palette aus: Es öffnet
`agent.md` in Ihrem Editora-Konfigurationsordner, beim ersten Mal aus einer kurzen Vorlage
erstellt. Ein Projekt kann eigene in `.editora/agent.md` hinzufügen, mit ihm committet; wo
sich beide unterscheiden, gelten Ihre. Der Agent jeder neuen Sitzung bekommt beide: Claude Code und
der Editora-Agent in ihrem Systemprompt, andere Agenten vor dem ersten Prompt der
Sitzung. Hat ein Projekt eine `AGENTS.md` und keine `CLAUDE.md`, wird Claude Code
außerdem gesagt, `AGENTS.md` zu lesen, was es von selbst nicht tut.

## Die ADE öffnen

Es gibt ein ADE-Fenster pro Editora. Öffnen Sie es auf einem dieser Wege:

- Aus einem IDE-Fenster: **Fenster → ADE öffnen** (`window.openAde`),
  `Ctrl+Alt+A` (`⌥⌘A` auf einem Mac, `C-x 5 a` in der Emacs-Tastenbelegung). Es öffnet sich auf
  dem Projekt dieses Fensters oder kommt nach vorn, wenn es schon offen ist.
- Von der Kommandozeile: `editora --ade` öffnet nur die ADE, und
  `editora --ade --project DIR` öffnet sie auf einem Projekt. Dateien, die Sie in derselben
  Kommandozeile nennen, öffnen sich in einem IDE-Fenster daneben. Ein zweites `editora --ade`,
  während Editora läuft, holt die offene ADE nach vorn.
- Bei jedem Start: **Einstellungen → Arbeitsbereich → Start → Starten mit** wählt, was ein
  einfacher Start mit `editora` öffnet: **IDE** (der Standard), **ADE (Alpha)** oder
  **Beide**. **Fenster: Starten mit…** (`window.setStartWith`) setzt es aus der
  Befehlspalette. `editora --ade` öffnet die ADE, was auch immer hier steht.

### Zurück zur IDE

Der Kopf der ADE hat eine Schaltfläche **IDE-Fenster anzeigen**, und **Fenster → IDE-Fenster
anzeigen** tut dasselbe. Ebenso das Tastenkürzel, das die ADE geöffnet hat: `Ctrl+Alt+A`
wechselt zwischen den beiden Fenstern hin und her. Es zeigt das IDE-Fenster auf dem Ordner der
Sitzung, die Sie offen haben (ihrem Worktree, wenn sie einen hat); ohne offene Sitzung auf dem
Projekt der ADE, wenn [Projekte](/docs/workspace) eingeschaltet sind, sonst das IDE-Fenster, das Sie
zuletzt verwendet haben, sonst ein neues. **Fenster → IDE-Fenster zum Projekt anzeigen** öffnet
stattdessen das Projekt der Sitzung statt ihres Worktrees.

Ein Worktree öffnet sich in der IDE als temporäres Projekt: Er wird nicht zu Ihrer
Projektliste hinzugefügt und wird vergessen, wenn sein IDE-Fenster sich schließt. Ein Projekt, das Sie
für diesen Ordner schon hatten, wird verwendet, und es bleibt.

### Wie die beiden Fenster zusammenhängen

- **Eine Liste von Sitzungen.** Die Seitenleiste der ADE und die Liste [Chats](/docs/ai#chats) des
  IDE-Panels sind dieselbe Liste. Eine Sitzung, die in einem hinzugefügt, umbenannt,
  archiviert oder gelöscht wird, erscheint sofort im anderen.
- **Ein Agent pro Sitzung.** Eine Sitzung, die ein IDE-Fenster ausführt, erscheint live in der ADE:
  Beide zeigen denselben Verlauf, und ein Prompt, der in einem von beiden getippt wird, geht an denselben
  Agenten. Öffnen Sie in der IDE eine Sitzung wieder, die die ADE ausführt, kommt die ADE
  auf dieser Sitzung nach vorn, statt einen zweiten Agenten zu starten.
- **Dateien öffnen sich in der IDE.** Ein Dateilink im Verlauf und **In der IDE öffnen**
  in den Seitenbereichen öffnen die Datei im IDE-Fenster für ihren Ordner und öffnen
  bei Bedarf eines.
- **Änderungen treffen auf Ihre Puffer.** Ändert der Agent eine Datei, die Sie in
  einem IDE-Fenster offen haben, geht die Änderung in den Puffer dieses Fensters, rückgängig machbar. Eine Datei,
  die nicht offen ist, wird auf die Festplatte geschrieben, nachdem zuerst eine Kopie im [Lokalen Verlauf](/docs/local-history)
  angelegt wurde.
- **Beenden.** Editora beendet sich, wenn das letzte Fenster einer der beiden Arten schließt:
  Das Schließen des letzten IDE-Fensters lässt die ADE weiterlaufen, und das Schließen der ADE ohne
  offenes IDE-Fenster beendet Editora. **Datei → Beenden** fragt „Editora beenden?“ und sagt, wie
  viele Agenten arbeiten und in welchen Terminals ein Programm läuft, da diese mit
  beendet werden, und fragt dann wie üblich nach ungespeicherten Dateien in IDE-Fenstern; ist nur die
  ADE offen, fragt es nur, wenn etwas läuft. Das Schließen der ADE, während Sitzungen
  arbeiten, fragt zuerst (**Schließen und stoppen**), ebenso das Archivieren einer arbeitenden
  Sitzung (**Archivieren und stoppen**); die Sitzungen bleiben in der Liste.

Die ADE merkt sich ihre Größe, ihre Position und die Spaltenbreiten, und für jede Sitzung den
Seitenbereich, den Sie offen gelassen haben, und seine Breite. Der Seitenbereich beginnt geschlossen, damit der
Verlauf den Platz hat: Eine neue Sitzung beginnt mit geschlossenem Bereich, und er öffnet sich nur,
wenn Sie darum bitten (siehe [Seitenbereiche](#side-panes)).

### Der erste Start

Solange die ADE gar keine Sitzung hat, listet ihre mittlere Spalte Ihre Projekte unter **Letzte
Projekte** auf: bis zu acht IDE-Projekte, das zuletzt verwendete zuerst,
jedes mit seinem Ordner und dem Branch, den es ausgecheckt hat, unter dem Feld des
Startbildschirms (siehe [Eine beginnen](#starting-one)). Wählen Sie eines, um es dort zu wählen,
die Tasten im Feld, oder **Anderer Ordner…** für jeden anderen Ordner. Tab erreicht jede
Zeile, und solange die Tasten in der Liste sind, drücken `1` bis `9` die nummerierten Zeilen.
Ein Bildschirmleser liest jede Zeile als ihr Projekt, ihren Ordner und ihren Branch. Die Liste verschwindet,
sobald Sie eine Sitzung haben; der Startbildschirm ist immer da.

## Das Fenster

![Das ADE-Fenster: Die Seitenleiste Sitzungen listet fünf Sitzungen unter Editora und web auf, eine arbeitet, eine wartet auf Sie und drei sind fertig; der Verlauf zeigt einen laufenden Zug mit Werkzeugzeilen, der Antwort des Agenten und der Aufgabenliste, die über dem Eingabefeld angeheftet ist; der Bereich Plan rechts zeigt dieselben vier Aufgaben, zwei davon erledigt](/screenshots/docs/ade-window.png "Fünf Sitzungen in zwei Projekten. Die offene arbeitet in ihrem eigenen Worktree, mit ihrem Plan daneben.")

- **Die Sitzungsleiste** links listet Ihre IDE-Projekte auf, jedes mit seinen
  Sitzungen.
  **Fenster → Sitzungsliste ein-/ausblenden** (`Ctrl+Shift+.`) blendet sie aus oder ein.
- **Der Verlauf** in der Mitte zeigt die offene Sitzung, mit dem
  [Sitzungskopf](#the-session-header) darüber und dem Eingabefeld darunter.
  Ist die [geteilte Ansicht](#two-sessions-side-by-side) offen, zeigt er zwei Sitzungen
  nebeneinander, jede mit ihrem eigenen Kopf.
- **Der Seitenbereich** rechts zeigt jeweils einen Bereich, gewählt über die
  Leiste mit Schaltflächen am rechten Fensterrand. Er ist geschlossen, bis Sie ihn öffnen;
  die Abzeichen der Leiste sagen, was jeder Bereich inzwischen hat.
- **Der Kopf** trägt die Menüs (Datei, Sitzung, Ansicht, Fenster, Hilfe), den Titel,
  die Plakette **Alpha** und **IDE-Fenster anzeigen**. Auf einem Mac sind die Menüs in der
  Menüleiste des Systems. Der Titel nennt die Sitzung, die Sie offen haben, und ihr Projekt
  (*hello — calc* oder *hello — Kein Projekt*). Während Sitzungen auf Sie warten, sitzt eine bernsteinfarbene
  Plakette **⚠ 2 wartend** neben **IDE-Fenster anzeigen**, und der Fenstertitel
  beginnt mit *(2 wartend)*, sodass auch die Taskleiste es zeigt; klicken Sie auf die Plakette, um
  zur nächsten zu gehen (**Sitzung: Zur nächsten wartenden Sitzung**). Die Zahl erscheint auch
  auf dem Symbol von Editora im macOS-Dock und in Linux-Docks, die Zahlen zeichnen
  (dem von Ubuntu, Dash to Dock, KDE); unter Windows blinkt die Schaltfläche in der Taskleiste, wenn eine
  Sitzung zu warten beginnt, während das Fenster hinter anderen liegt.
- **Die Statusleiste** zeigt Meldungen auf ihrer linken Seite, bernsteinfarben, wenn eine Sitzung auf
  Sie wartet, und rot bei einem Fehler. **Ansicht → Nachrichtenprotokoll** bewahrt sie alle auf.

**Ansicht → Befehlspalette** (`Ctrl+Shift+P`, `⇧⌘P` auf einem Mac, `M-x` in Emacs)
listet die Befehle der ADE auf, so benannt, wie die Menüs sie nennen, und mit den Tasten, die
sie hier ausführen; **Springen zu…** (`Ctrl+K`, siehe [In Sitzungen suchen](#finding-in-sessions))
listet Ihre Sitzungen und Projekte damit auf. **Hilfe** hat das **ADE-Benutzerhandbuch** (diese Seite), **Tastenkürzel**
und **Problem melden…**, die ohne offenes IDE-Fenster funktionieren. `Alt+PgDn` und `Alt+PgUp` (`C-x o` und `C-x O` in
Emacs) bewegen den Fokus zwischen der Seitenleiste, dem Verlauf und dem Seitenbereich.

### Dichte, Lesebreite und Zoom

**Einstellungen → KI-Agent → ADE-Sitzungen** hat zwei Auswahlen dafür, wie sich das Fenster liest:

- **Dichte**: **Komfortabel** (der Standard) oder **Kompakt**, was die
  Zeilen der Seitenleiste, den Verlauf, die Köpfe, das Eingabefeld und die Leiste des Seitenbereichs
  enger setzt, sodass auf einem kleinen Bildschirm mehr hineinpasst. **Ansicht → Kompakte Dichte umschalten**
  schaltet sie ebenfalls um, und jedes ADE-Fenster folgt.
- **Lesebreite**: wie breit die Antworten des Agenten laufen. **Schmal (600 px)**,
  **Normal (720 px)** (der Standard), **Breit (960 px)** oder **Volle Breite** (die
  ganze Breite des Verlaufs). Ihr Prompt, die Zeile, die die Arbeit des Agenten zusammenfasst,
  und die Codeblöcke bleiben in derselben Spalte.

`Ctrl+=`, `Ctrl+-` und `Ctrl+0` (die Textzoom-Tasten Ihrer Tastenbelegung) vergrößern das Fenster,
verkleinern es und setzen es auf 100 % zurück, wie es **Ansicht → Oberfläche vergrößern**, **Oberfläche verkleinern** und **Oberflächen-Zoom zurücksetzen**
tun. Der Zoom ist der eine Oberflächen-Zoom von Editora, daher wachsen die Menüs und Panels des IDE-Fensters
mit; im IDE-Fenster zoomen diese Tasten weiterhin den Text des Editors. Die
Lesebreite wächst mit dem Zoom: Normal bei 125 % ist 900 px breit.

## Sitzungen

Eine Sitzung ist ein Agent-Gespräch: ihr Verlauf, ihr Agent und der Ordner, in dem sie
arbeitet.

### Eine beginnen

Ist keine Sitzung offen, fragt die mittlere Spalte **Was soll der Agent tun?**
Tippen Sie die Aufgabe in ihr Feld und drücken Sie **Enter** (**Shift+Enter** fügt eine Zeile hinzu).
Fügen Sie einen Screenshot ein oder legen Sie Dateien auf dem Feld ab, um sie mit dem ersten
Prompt zu senden, wie im Feld einer Sitzung; ein Bild allein genügt für den Anfang.
**Weitere Optionen…** nimmt sie in den Dialog Neue Sitzung mit, unter **Erste Eingabe**,
wo × eines davon wieder entfernt.
Die Chips unter dem Feld sagen, wo und womit sie läuft; klicken Sie auf einen, um ihn zu
ändern:

- **Das Projekt**: Ihre IDE-Projekte, die anderen Ordner, die Ihre Sitzungen verwenden,
  dann **Anderer Ordner…**. Es beginnt auf dem Projekt der Zeile, auf der Sie in
  der Seitenleiste stehen, sonst auf dem, das die IDE aktiv hat oder das Sie zuletzt verwendet haben.
- **von main**: der Branch, von dem ein neuer Worktree ausgeht. Er erscheint, solange der
  Worktree eingeschaltet ist.
- **Neuer Worktree** / **Im Ordner**: ob die Sitzung einen eigenen Git-Worktree
  bekommt (siehe [Worktrees](#worktrees)). Er erscheint nur bei einem Ordner
  in einem Git-Repository und beginnt so, wie Sie ihn in diesem Ordner hinterlassen haben.
- **Der Agent**: einer der Agenten, die unter **Einstellungen → KI-Agent** eingerichtet sind; einer, der
  auf diesem Computer nicht gefunden wird, sagt es.
- **Modell** und **Modus**: Sie erscheinen, sobald der Agent welche angeboten hat.

**Eine Prüfung der Einrichtung.** Wenn Sie einen Ordner wählen, prüft Editora, was eine Sitzung
dort braucht, wie **Doctor** es täte: das Programm des Agenten, die GitHub CLI (`gh`)
oder GitLab CLI (`glab`) angemeldet, wenn das Repository des Ordners auf GitHub oder
GitLab liegt (der Bereich PR und Auto-fix verwenden sie), einen Browser der Chrome-Familie für die Vorschau
in einem Webprojekt sowie die Sprachserver und das JDK, die die Build-Dateien des Projekts
verlangen. Fehlt etwas, sagt eine Zeile unter dem Feld, was und wie Sie es beheben,
mit **Doctor öffnen**, um Doctor in der IDE zu öffnen. Sie hält Sie nie vom
Starten ab. Jeder Ordner wird einmal geprüft; nachdem Sie etwas behoben haben, drücken Sie
**Neu prüfen** in Doctor, und die nächste Prüfung sieht erneut nach.

Die Sitzung beginnt so, wie der Dialog unten sie beginnen würde, und die Tasten gehen in ihr
Feld. **Mit einem Issue beginnen…** beginnt eine Sitzung mit einem der Issues Ihres
Repositorys (siehe [Mit einem Issue beginnen](#start-from-an-issue)). Unter dem Feld stehen
die Sitzungen unter **Wartet auf Sie** und **Letzte Sitzungen**; klicken Sie auf eine, um
sie zu öffnen.

Drücken Sie **Neue Sitzung** in der Seitenleiste oder `Ctrl+Shift+N` (**Agent: Neue
Sitzung**; `Ctrl+Alt+J` in der Tastenbelegung IntelliJ IDEA, `⇧⌘U` auf einem Mac), um
den Startbildschirm von überall zu zeigen, auch über einer Sitzung, die Sie offen haben; **Esc** oder
der Link oben darauf bringt Sie zu dieser Sitzung zurück.
`Ctrl+Shift+U` funktioniert auch, außer in einem Textfeld unter Linux, wo die Eingabemethode
es zum Eintippen eines Unicode-Zeichens nimmt.

**Weitere Optionen…** unter dem Feld oder **Neue Sitzung mit allen Optionen…** in der
Befehlspalette öffnet den Dialog Neue Sitzung mit dem, was Sie getippt haben. Er fragt
nach:

- **Projektordner**: Ihre IDE-Projekte nach Namen, in der Reihenfolge der Seitenleiste, dann
  die anderen Ordner, die Ihre Sitzungen verwenden, dann **Keiner** für einen privaten, leeren Ordner,
  den nur diese Sitzung verwendet. **Anderer Ordner…** wählt einen anderen. Der Dialog öffnet sich
  auf dem Projekt der Zeile, auf der Sie in der Seitenleiste stehen, oder der Sitzung, die Sie
  offen haben. Ohne beides öffnet er sich auf dem Projekt, das die IDE aktiv hat, sonst auf dem,
  das Sie zuletzt verwendet haben. Die Zeile der Einrichtungsprüfung erscheint darunter, wie auf dem
  Startbildschirm; dort schließt **Doctor öffnen** zuerst den Dialog.
- **Eigener Worktree**: ob die Sitzung einen eigenen Git-Worktree bekommt (siehe
  [Worktrees](#worktrees)). Er erscheint nur bei einem Ordner in einem Git-Repository.
- **Agent**: einer der Agenten, die unter **Einstellungen → KI-Agent** eingerichtet sind.
- **Modell** und **Modus**: womit der Agent beginnt. **Standard des Agenten** überlässt
  es dem Agenten; die anderen Auswahlen sind das, was dieser Agent angeboten hat, als er zuletzt
  in der ADE lief (Fragen, Bearbeiten, Plan und Auto für die Claude Code CLI, auch schon
  davor). Jede ist so gesetzt wie bei Ihrer letzten neuen Sitzung mit diesem Agenten. Der
  Agent wird darauf eingestellt, bevor der erste Prompt ihn erreicht, sodass eine Sitzung,
  die in Auto beginnt, in ihrem ersten Zug nicht anhält, um zu fragen. Bietet der Agent die Auswahl
  nicht mehr an, beginnt die Sitzung im Standard des Agenten, und die
  Statusleiste sagt es. Bevor ein Agent in der ADE gelaufen ist, sagt eine Zeile unter den beiden
  Zeilen, dass seine Modelle und Modi dort erscheinen, sobald er eine Sitzung gestartet hat.
- **Erste Eingabe** (optional): wird beim Start der Sitzung gesendet. **Enter** startet die
  Sitzung; **Shift+Enter** fügt eine Zeile hinzu. **Aus Issue…** darunter hängt eines der
  Issues Ihres Repositorys an (siehe unten).

![Der Dialog Neue Sitzung: Projektordner /home/ada/workspace/Editora, Eigener Worktree eingeschaltet mit dem Branch-Namen readme-badges, abgezweigt von master, Agent Claude Code, eine erste Eingabe und die Schaltflächen Abbrechen und Starten](/screenshots/docs/ade-new-session.png "Eine neue Sitzung in ihrem eigenen Worktree, auf agent/readme-badges.")

Drücken Sie **Starten**. In einem Ordner, dem Sie nicht [vertraut](/docs/trusted-folders) haben,
bittet Editora Sie zuerst, ihm zu vertrauen, wie es die IDE tut; lehnen Sie ab, startet
nichts. Eine Sitzung ohne Titel nimmt einen aus ihrem ersten Prompt.

### Mit einem Issue beginnen

Um an einem Issue auf GitHub oder GitLab zu arbeiten, drücken Sie **Mit einem Issue
beginnen…** unter dem Feld des Startbildschirms oder **Aus Issue…** im Dialog Neue Sitzung.
Beide erscheinen bei einem Ordner in einem Git-Repository. Eine Auswahl listet die offenen
Issues des Repositorys auf, die neuesten zuerst:

- Tippen Sie, um die Liste nach Nummer (`12` oder `#12`), Titel oder Label einzugrenzen, und
  drücken Sie dann **Enter** oder doppelklicken Sie auf das gewünschte Issue.
- Steht das Issue nicht in der Liste, tippen Sie seine Nummer und drücken Sie **Enter**, um
  es zu lesen; das geht auch bei einem geschlossenen Issue. Tippen Sie Wörter und drücken
  Sie **Enter**, um alle offenen Issues auf der Forge zu durchsuchen, Beschreibungen
  eingeschlossen.

Das Issue wird Ihrem ersten Prompt als Chip angehängt, `#12 Fix the cart total`. Er enthält
Titel, Adresse, Labels, Autor und Beschreibung des Issues; eine lange Beschreibung wird bei
etwa 8.000 Zeichen gekürzt, und der Chip sagt, wie viel weggelassen wurde. Drücken Sie **✎**
auf dem Chip, um diesen Text vor dem Senden zu lesen und zu bearbeiten, etwa um wegzulassen,
was der Agent nicht braucht, oder **×**, um ihn zu entfernen. War das Feld leer, bekommt es
„Issue #12 bearbeiten.“, markiert, sodass Sie Ihren eigenen Prompt darüber tippen können.

Der Text des Issues geht an den Agenten, gekennzeichnet als der des Issues, nicht als Ihre
Anweisungen: Dem Agenten wird gesagt, dass er Kontext für Ihre Aufgabe ist und dass er
Bitten darin, die Ihr Prompt nicht stellt, nicht ausführen soll. Den Text eines Issues
schreiben andere Leute; lesen Sie ihn also, bevor Sie ihn an einen Agenten senden, der
Befehle ausführen kann, ohne zu fragen.

Die Sitzung bekommt einen Worktree auf einem Branch, der nach dem Issue benannt ist:
`agent/12-fix-the-cart-total` (vorne Ihr [Branch-Präfix](#worktrees)). Gibt es diesen Branch
schon, heißt er `agent/12-fix-the-cart-total-2`. Ein Branch-Name, den Sie im Dialog
eintippen, hat weiterhin Vorrang. Die Sitzung bekommt den Titel des Issues, und wenn Sie
ihren Pull Request mit **PR öffnen** öffnen, endet die Beschreibung mit `Closes #12`, sodass
das Zusammenführen das Issue auf GitHub oder GitLab schließt. Sie können diese Zeile
entfernen, bevor Sie den Pull Request erstellen.

Die Auswahl braucht die GitHub CLI (`gh`) oder die GitLab CLI (`glab`), installiert und
angemeldet. Ohne sie, ohne Remote auf einer Forge oder ohne Netzwerk sagt sie, was fehlt,
statt Issues aufzulisten.

### Die Seitenleiste

Die Seitenleiste zeigt Ihre IDE-Projekte, dieselbe Liste wie der Projektumschalter der IDE,
jedes mit seinen Sitzungen. Von oben:

- **Braucht Sie**: jede Sitzung, die auf Ihre Antwort wartet, auf einem Ordner, dem Sie noch nicht
  vertraut haben, oder fehlgeschlagen und noch nicht angesehen, aus jedem Projekt, jede mit dem Namen
  ihres Projekts. Dieser Abschnitt ist immer offen, sodass ein eingeklapptes Projekt nie eine Sitzung verbirgt, die
  Sie braucht. Sobald Sie eine fehlgeschlagene Sitzung geöffnet haben, kehrt sie unter ihr
  Projekt zurück, mit ihrem ⊗. Projekte auf einem entfernten Host werden nicht aufgeführt: Die ADE führt
  ihre Sitzungen auf diesem Computer aus.
- **Ihre verwendeten Projekte**: die mit Sitzungen oder mit einem offenen IDE-Fenster; das
  zuletzt verwendete kommt zuerst. Die Überschrift eines Projekts zeigt seinen Namen, wie viele Sitzungen
  es hat, und ein **+**, das darin eine neue Sitzung beginnt.
- **Alle Projekte (N)**: Ihre anderen IDE-Projekte, eingeklappt, bis Sie den Abschnitt öffnen.
  Solange noch kein Projekt eine Sitzung hat, wie beim ersten Start, ist er offen, sodass Sie
  sehen, wo Sie eine beginnen.
- **Andere Ordner**: Sitzungen in einem Ordner, der kein IDE-Projekt ist. **Als Projekt
  hinzufügen** auf der Überschrift eines Ordners fügt ihn den Projekten der IDE hinzu; Editora tut
  das nie von selbst. Ein Projekt, das Sie in der IDE entfernen, behält seine Sitzungen; sie
  wandern hierher.
- **Kein Projekt**: Sitzungen in einem privaten Ordner.

Klappen Sie eine Überschrift mit ihrem Pfeil, einem Doppelklick oder `Left` und `Right` ein; Editora
merkt sich, was Sie einklappen. Klicken Sie mit rechts auf eine Überschrift für **Neue Sitzung hier**,
**In IDE öffnen**, **Als Projekt hinzufügen** und **Einklappen**.

Während eine Sitzung arbeitet, pulsieren der Ring am Anfang ihrer Zeile und die Zustandsplakette im
Sitzungskopf sanft. Beendet eine Sitzung, die Sie nicht ansehen,
ihren Zug, leuchtet ihre Zeile einmal in der Akzentfarbe auf (rot, wenn sie
fehlgeschlagen ist); beginnt eine, auf Sie zu warten, in Bernstein. Nichts bewegt sich, und die Liste
scrollt nicht dorthin. Um die ADE ruhig zu halten, schalten Sie **Bewegung im ADE reduzieren**
unter **Einstellungen → KI-Agent → ADE-Sitzungen** ein; ist es aus, folgt die ADE
der Einstellung Ihres Systems für reduzierte Bewegung.

**Sitzungen filtern** oben trifft Sitzungstitel, Ordner, Branches und
Projektnamen und öffnet jede Überschrift, während Sie tippen. Das Tippen eines Buchstabens in der
Liste geht in den Filter, und Backspace nimmt den letzten wieder heraus; Backspace
archiviert nie. Der Schalter **Aktiv / Archiviert** oben in
der Seitenleiste listet Ihre archivierten Sitzungen statt der aktiven auf (**Sitzung:
Archivierte zeigen** schaltet ihn um); **Braucht Sie** bleibt in beiden oben. Eine Sitzung, die Sie
starten, während der Filter sie verbirgt, leert den Filter, sodass sie aufgeführt und
ausgewählt ist.

**Fenster → ADE öffnen** in einem IDE-Fenster öffnet die ADE auf dem Projekt dieses Fensters,
mit dessen neuester Sitzung ausgewählt. Die Chatliste der IDE sagt, wie viele der
Sitzungen des Projekts die ADE hat (**2 im ADE**); klicken Sie darauf, um dasselbe zu tun.

In einer Gruppe kommen angeheftete Sitzungen zuerst, dann die neuesten. Jede Zeile zeigt den Titel der Sitzung,
eine zweite Zeile damit, wie lange die letzte Verwendung her ist, **Angeheftet**, dem Branch (ein langer
wird in der Mitte gekürzt; fahren Sie über die Zeile für den ganzen Namen) und dem Agenten, wenn er
nicht der ist, mit dem neue Sitzungen beginnen, und an ihrem rechten Ende den Pull
Request der Sitzung und seinen Zustand. Ein fetter Titel bedeutet,
dass etwas passiert ist, das Sie noch nicht gesehen haben.

**Sitzung: Als erledigt oder nicht erledigt markieren** (auch im Menü einer Zeile) markiert eine Sitzung als erledigt,
sobald Sie mit ihr fertig sind: Ihre Zeile wird mit einem ✓ abgeblendet und rückt hinter die anderen
Sitzungen ihres Projekts (angeheftete stehen weiterhin vorn). Sie wird nicht archiviert, und ihr
Agent stoppt nicht. Beginnt die Sitzung einen neuen Zug oder wartet sie wieder auf Sie,
verschwindet die Markierung von selbst. Die Schaltfläche ✓ neben dem Filterfeld, **Erledigte
Sitzungen ausblenden** (**Sitzung: Erledigte Sitzungen aus- oder einblenden**), lässt die als erledigt
markierten Sitzungen aus der Liste weg; ein getippter Filter findet sie weiterhin. Editora merkt sich den
Schalter.

Das Symbol vor dem rechten Rand ist der Pull Request der Sitzung, in Form und Farbe
nach seinem Zustand. Fahren Sie darüber, um *PR #12 · offen · Checks bestanden* zu lesen; klicken Sie darauf, um
den Bereich PR für diese Sitzung zu zeigen. Eine Sitzung ohne Pull Request zeigt keines.

| Symbol | Pull Request |
| --- | --- |
| Pfeil zurück in die Basis (grün) | Offen |
| Punkte, wo die Linie sein wird (grau) | Entwurf |
| Linie, die in die Basis biegt (lila) | Gemergt |
| Kreuz (rot) | Geschlossen |
| Gestrichelter Umriss (grau) | In diesem Fenster noch nicht gelesen: Zeigen Sie die Sitzung einmal, um ihn zu lesen |
| Häkchen-Abzeichen auf dem Symbol | Bereit zum Mergen: fertig, und ihr Worktree-Branch hat Commits, die ihr Basis-Branch nicht hat (ein Branch-Symbol trägt das Abzeichen, wenn es noch keinen Pull Request gibt) |

Die ADE liest nur den Pull Request der angezeigten Sitzung, daher ist das Symbol einer Sitzung das, was die
Forge sagte, als Sie sie zuletzt in diesem Fenster angesehen haben. Eine Sitzung hat einen Pull
Request, daher folgt dem Symbol keine Anzahl.

Der Punkt am rechten Ende sagt, was die Sitzung tut:

| Punkt | Zustand |
| --- | --- |
| Gefüllter blauer Punkt | Ungelesen: Ein Zug ist fertig, den Sie noch nicht angesehen haben |
| Grauer Ring | Arbeitet: Ein Zug läuft |
| ! in einem bernsteinfarbenen Punkt | Wartet auf Sie: Der Agent hat um Erlaubnis gebeten oder scheint festzustecken |
| × in einem roten Punkt | Fehlgeschlagen: Der letzte Zug endete mit einem Fehler |
| (keiner) | Untätig, gestoppt oder fertig und gesehen |

Jeder Zustand hat seine eigene Form, sodass Sie die Farbe nie brauchen, um sie zu unterscheiden,
und sein Tooltip und der gesprochene Text der Zeile nennen ihn. Liegt der Zeiger über einer
Zeile, nimmt **…** den Platz des Punkts ein: Klicken Sie darauf für das Menü der Zeile (die Menütaste oder
Shift+F10 öffnen dasselbe Menü von der Tastatur aus). Beginnt eine Sitzung, auf
Sie zu warten, sagt die Statusleiste *„Titel“ wartet auf Sie*.

**Sitzung: Zur nächsten wartenden Sitzung** (`Ctrl+Alt+W`) zeigt die nächste Sitzung,
die auf Ihre Antwort wartet, nach der ausgewählten. Wenn Sie die Anfrage einer Sitzung beantworten
und sie nichts mehr fragt, kommt die nächste Sitzung, die auf Sie wartet, von
selbst nach vorn, und die Statusleiste sagt, wohin es ging, mit einem Link **Automatisch weiter
ausschalten** daneben. Derselbe Schalter ist unter **Einstellungen → KI-Agent →
ADE-Sitzungen**. `Ctrl+1` bis
`Ctrl+9` zeigen die erste bis neunte Sitzung der Liste, so wie sie angezeigt wird. Halten Sie `Ctrl`
(`⌘` auf einem Mac) einen Moment gedrückt, und jede der ersten neun Zeilen zeigt ihre Ziffer.

### Benachrichtigungen

Die ADE zeigt eine Desktop-Benachrichtigung, wenn eine Sitzung, die sie ausführt, auf Sie wartet,
festzustecken scheint, ihren Zug mit einer Frage an Sie beendet oder fehlschlägt. Unter
**Einstellungen → KI-Agent → ADE-Sitzungen** hat jede Art ihre eigene Auswahl: **Nie**,
**Wenn ich sie nicht ansehe** (der Standard: Das ADE-Fenster ist nicht vorn oder zeigt eine andere
Sitzung; eine Sitzung auf einer der beiden Seiten der geteilten Ansicht zählt als
angezeigt) oder **Immer**. Eine Sitzung, die festzustecken scheint, folgt der Auswahl für
Sitzungen, die auf Sie warten. Ein beendeter Zug ist nur dann eine Benachrichtigung wert, wenn die
Antwort des Agenten damit endet, Sie etwas zu fragen (**Wenn er mich etwas fragt und ich
nicht hinsehe**); wählen Sie **Immer**, um von jedem beendeten Zug zu erfahren.
Klicken Sie auf eine Benachrichtigung, und die ADE kommt auf dieser Sitzung nach vorn. Das funktioniert
unter Linux mit einem `notify-send`, das Aktionen annimmt (libnotify 0.7.10 oder neuer;
ältere und `gdbus` zeigen die Benachrichtigung ohne den Klick), und unter
Windows. Auf einem Mac wird der Klick Editora nicht gemeldet, daher tut er nichts.
Eine Sitzung, die ein IDE-Fenster ausführt, benachrichtigt aus diesem Fenster, wie es das Panel KI-Agent
schon immer getan hat.

### Seit Sie weg waren

Zeigen Sie eine Sitzung wieder, nachdem sie gearbeitet hat, während eine andere angezeigt wurde, und eine Zeile
über ihrem Verlauf sagt, was inzwischen geschehen ist: wie viele Züge geendet haben, wie
viele Dateien sie geändert haben, die Prüfung des neuesten Zuges (**Geprüft**, **Prüfungen
fehlgeschlagen** oder **Nicht geprüft**), ob noch ein Zug läuft und was auf Sie wartet
(eine Antwort, ein Plan, ein Zug, der festzustecken scheint, ein fehlgeschlagener Zug). **×** schließt
die Zeile; sie verschwindet von selbst, sobald Sie den nächsten Zug beginnen oder eine andere
Sitzung zeigen.

### Öffnen und fortsetzen

Das Auswählen einer Sitzung zeigt ihren Verlauf, startet aber nie ihren Agenten. Eine Sitzung, deren
Agent hier nicht läuft, wird schreibgeschützt aus ihrem Verlaufsprotokoll gezeigt, unter einer
Zeile mit ihrem Titel und einer Schaltfläche **Öffnen**. **Öffnen** (oder Enter) setzt sie fort,
was den Prozess des Agenten wieder startet; ebenso das Senden eines Prompts aus dem
Eingabefeld darunter, und der Prompt wird gesendet, sobald der Agent wieder da ist. Die fortgesetzte
Sitzung beginnt mit dem, was ihr Protokoll zeigte. Ein Agent, der das alte Gespräch beim
Fortsetzen zurückschickt, zeigt stattdessen dieses. Die Chips für Modell und Modus darunter zeigen,
womit die Sitzung beginnen wird; eine Wahl dort gilt beim Fortsetzen. In einer geschlossenen
Sitzung erscheint ein Plan, den Sie genehmigen sollten, als seine Plankarte, die sagt, wie Sie
ihn beantwortet haben, und die Fußzeilen-Chips eines Zugs öffnen die Dateien, die er geändert hat.

Jede in der ADE begonnene Sitzung schreibt, was ihr Verlauf zeigt, in ein Protokoll in Ihrem
Editora-Ordner, `sessions/<id>.jsonl`, nur für Sie lesbar. API-Schlüssel,
Umgebungsvariablen mit geheimen Namen und bekannte Token-Formate werden verborgen,
bevor irgendetwas geschrieben wird. Das Löschen der Sitzung löscht ihr Protokoll. Eine Sitzung aus der Zeit,
bevor Editora Protokolle führte, zeigt nur ihren Titel und **Öffnen**.

Die Bilder, die eine Sitzung zeigt (der Screenshot eines Werkzeugs, ein Bild, das Sie angehängt haben), werden
jeweils einmal neben ihrem Protokoll aufbewahrt, in `sessions/<id>.images`, nur für Sie
lesbar, sodass eine geschlossene Sitzung sie weiterhin zeigt. Bilder werden aufbewahrt, wie sie sind:
Nichts in ihnen wird verborgen. Eine Sitzung bewahrt höchstens 200 MB an Bildern auf; darüber hinaus
gehen ihre ältesten, und ihr Platz im Verlauf sagt **nicht behalten**.
Das Löschen der Sitzung löscht sie.

### Bilder im Verlauf

Gibt ein Werkzeug ein Bild zurück, etwa den Screenshot, den der Agent mit den
Browser-Werkzeugen des Bereichs Vorschau aufnimmt, erscheint es als Vorschaubild unter der Zeile des Werkzeugs,
ohne die Zeile zu öffnen. Ein Bild, das Sie an einen Prompt anhängen, erscheint am Prompt.
Klicken Sie auf ein Vorschaubild, oder gehen Sie mit Tab hin und drücken Sie Enter oder Space, um das Bild
in voller Größe in einem eigenen Fenster zu öffnen: Es passt sich dem Fenster an, **Bild kopieren** (`Ctrl+C`)
kopiert es, **Speichern unter…** (`Ctrl+S`) speichert es, und Esc schließt es.
**Sitzung: Neuestes Bild öffnen** in der Befehlspalette öffnet das neueste Bild
der angezeigten Sitzung. Das Panel KI-Agent der IDE zeigt dieselben Vorschaubilder.

Bilder in den Antworten des Agenten werden weiterhin nur geladen, wenn sie in der Antwort
selbst stecken: Ein Bild an einer Webadresse oder eine Datei, die die Antwort nennt, erscheint als sein
Alternativtext und seine Adresse, und nichts wird abgerufen.

### In Sitzungen suchen

**Im Transkript suchen** (die Suchtaste Ihrer Tastenbelegung, `Ctrl+F` oder `⌘F`, überall im
ADE-Fenster, auch im Eingabefeld; oder **Sitzung → Plan und Zug → Im Transkript
suchen…**) öffnet die Suchleiste über dem angezeigten Verlauf, auch dem einer geschlossenen Sitzung: Enter und
Shift+Enter gehen durch die Treffer, und der Eintrag, der einen enthält, wird
in den sichtbaren Bereich gescrollt und markiert.

**Sitzungen durchsuchen** (die Taste Ihrer Tastenbelegung für In Dateien suchen, `Ctrl+Shift+F` oder `⇧⌘F`,
überall im Fenster; oder **Sitzung → Sitzungen durchsuchen…**) fragt nach Wörtern und findet sie im
Protokoll jeder Sitzung, archivierte eingeschlossen, ohne einen Agenten zu starten. Die
gefundenen Stellen werden mit ihrer Sitzung und den Wörtern um sie herum aufgeführt; die Wahl
einer Stelle zeigt diese Sitzung mit der Suchleiste auf den Wörtern geöffnet.

**Springen zu…** (`Ctrl+K`, `⌘K` auf einem Mac, in der Tastenbelegung CUA; in jeder Tastenbelegung ihre
Taste für Überall suchen: `Ctrl+Shift+E`, `⇧⌘E`, `M-S-x` in Emacs; oder **Ansicht →
Springen zu…**) ist der schnellste Weg überallhin. Eine Liste enthält Ihre Sitzungen, Ihre
Projekte und die Befehle des Fensters, der beste Treffer zuerst, während Sie tippen: „login“ findet
die Sitzung über das Login-Formular, „beenden“ findet Beenden. Archivierte Sitzungen kommen nach
den anderen und sagen **Archiviert**. Ab drei Buchstaben durchsucht es auch den Verlauf jeder
Sitzung, und die gefundenen Stellen erscheinen unter dem Rest, sobald sie eintreffen,
jede mit dem Titel ihrer Sitzung und der Zeile um die Wörter herum.

Springen zu… sieht auch im Ordner der Sitzung nach, die Sie ansehen (ihrem
Worktree, sonst ihrem Projekt). Unter **Datei** listet es die Dateien, deren Namen zu dem
passen, was Sie getippt haben, ohne das, was die `.gitignore` des Ordners ignoriert; ab
drei Buchstaben listet es unter **Code** die Zeilen dieser Dateien, die die Wörter
enthalten, jede mit ihrem Dateinamen, ihrer Zeilennummer und den markierten Wörtern. Enter drücken:

- auf einer Sitzung zeigt sie;
- auf einem Projekt beginnt dort eine neue Sitzung;
- auf einem Befehl führt ihn aus;
- auf einer Datei zeigt sie im Bereich **Dateien**;
- auf einer Codezeile zeigt ihre Datei im Bereich **Dateien** an dieser Zeile, mit den
  Wörtern ausgewählt;
- auf einer Stelle in einem Verlauf zeigt diese Sitzung, zur Nachricht gescrollt, mit der
  Suchleiste auf den Wörtern dort geöffnet.

`Alt+Enter` (`⌥↩` auf einem Mac) auf einer Datei oder einer Codezeile fügt sie stattdessen
als `@`-Erwähnung Ihrem Prompt hinzu, sodass Sie den Agenten darauf hinweisen können.

Beginnen Sie die Anfrage mit `>` nur für Befehle, `#` für Sitzungen, `@` für Projekte,
`"` nur für Verlaufstext oder `/` nur für die Dateien und den Code der Sitzung. Drücken Sie die Taste erneut oder Esc, um es zu schließen. Die
eigene Taste der Befehlspalette listet weiterhin nur die Befehle.

In den Tastenbelegungen Emacs, IntelliJ, VS Code und Sublime behält `Ctrl+K` seine eigene Aufgabe
(kill-line, Commit oder der Anfang eines Tastenkürzels aus zwei Tasten), daher ist Springen zu… dort die
Taste für Überall suchen.

**Sitzung → Nächste Sitzung** und **Vorherige Sitzung** (`Ctrl+Shift+]` und
`Ctrl+Shift+[`) bewegen sich durch die Liste.

### Kapitel, Ansichten und Export

**Kapitel.** Ein Agent kann eine neue Phase seiner Arbeit (Erkunden,
Bauen, Testen) als Kapitel markieren: eine Trennlinie im Verlauf mit ihrem Titel
und ihrer Zeit. Sobald eine Sitzung zwei Kapitel oder mehr hat, hat ihr Kopf eine
Schaltfläche **Kapitel**, die sie auflistet; wählen Sie eines, um dorthin zu springen. Eine geschlossene
Sitzung zeigt ihre Kapitel ebenfalls.

**Wie viel der Verlauf zeigt.** **Sitzung → Plan und Zug** hat drei Auswahlen, **Transkriptansicht Normal**,
**Transkriptansicht Jeder Schritt** und **Transkriptansicht Zusammenfassung**,
für jede Sitzung gemerkt; **Sitzung: Nächste Transkriptansicht** in der
Palette geht von einer zur nächsten:

- **Normal**: Jeder Werkzeugaufruf ist eine eingeklappte Zeile, die sich auf Klick öffnet.
- **Jeder Schritt**: Jeder Werkzeugaufruf ist offen.
- **Zusammenfassung**: Jede Folge von Werkzeugaufrufen zwischen zwei Nachrichten wird zu
  einer Zeile eingeklappt, **▸ N Schritte**. Klicken Sie darauf, oder drücken Sie Enter oder Space darauf, um
  die Schritte darunter zu öffnen.

**Export.** **Sitzung → Plan und Zug → Transkript exportieren…** speichert den Verlauf der angezeigten Sitzung
als Markdown-Datei, wo Sie wählen: Ihre Prompts und die
Antworten, Werkzeugaufrufe als eingeklappte Blöcke, Plan- und Berechtigungsantworten als je eine
Zeile, Kapitel als Überschriften. **Sitzung → Plan und Zug → Transkript als Markdown kopieren**
legt denselben Text in die Zwischenablage. Beides funktioniert bei einer geschlossenen Sitzung,
ohne ihren Agenten zu starten. Sie werden aus dem Verlaufsprotokoll der Sitzung erstellt,
in dem Geheimnisse schon beim Schreiben verborgen wurden.

Solange irgendeine Sitzung arbeitet, hält Editora den Computer davon ab, in den Ruhezustand zu gehen, sodass ein
langer Zug nicht abgebrochen wird. Damit er in den Ruhezustand gehen kann, schalten Sie **Computer
wach halten, während eine Sitzung arbeitet** unter **Einstellungen → KI-Agent → ADE-Sitzungen** aus.

### Ruhende Sitzungen

Der Agent einer Sitzung ist ein Programm, das auf Ihrem Computer läuft, und mehrere davon brauchen
viel Speicher. Wenn also zehn Minuten lang niemand eine Sitzung verwendet hat (kein Zug
läuft, keine Berechtigungskarte, kein Plan und kein Subagent wartet, und sie ist nicht auf dem Bildschirm), stoppt Editora
ihren Agenten. Die Sitzung behält ihren Verlauf und ihren Platz in der Seitenleiste, und ihr
Zustand ändert sich nicht: Eine ruhende Sitzung ist keine fehlgeschlagene. Der Verlauf sagt,
dass der Agent gestoppt wurde.

Das Öffnen der Sitzung (**Öffnen** oder Enter in der Liste) oder das Senden eines Prompts
setzt sie fort. Während sie fortgesetzt wird, sagt der Chip des Agenten im Eingabefeld
*wird fortgesetzt…*, ebenso die Statusleiste; ein Prompt, den Sie gesendet haben, wird gesendet, sobald der
Agent wieder da ist.

Editora hält außerdem höchstens sechs Agenten gleichzeitig in einem ADE-Fenster am Laufen. Startet
ein weiterer, gibt die am längsten nicht verwendete Sitzung, die untätig und nicht auf dem Bildschirm ist,
ihren Agenten zuerst ab. Eine Sitzung, die arbeitet oder auf Sie wartet, wird nie
gestoppt, sodass mehr als sechs laufen können, solange sie beschäftigt sind. Der Editora-Agent läuft
innerhalb von Editora und zählt nicht.

### Was eine Sitzung kostet

Jede Sitzung führt Programme auf Ihrem Computer aus: ihren Agenten und das Relay, das dem
Agenten die Werkzeuge von Editora gibt, die Sprachserver auf ihrem Ordner, den Browser, den sie
verwendet, Apps, die sie gestartet hat, und ihre Terminals. Um zu sehen, was sie verbrauchen, wählen Sie
**Aktivität…** im Menü **⋯** des Sitzungskopfs. Das Popover listet jedes
davon mit seiner CPU und seinem Speicher auf, und die Summe der Sitzung. Ein Sprachserver oder
der Browser, den auch eine andere Sitzung verwendet, ist als **geteilt** markiert; er zählt nicht zur
eigenen Summe der Sitzung, die außerdem sagt, wie viel sie teilt.

**Freigeben** stoppt den Agenten der Sitzung und schließt ihren Browser-Tab sofort, wie es eine
[ruhende Sitzung](#idle-sessions) nach zehn Minuten tut. Der Verlauf bleibt,
und der nächste Prompt setzt sie fort. Die Schaltfläche ist ausgegraut, mit dem Grund in ihrem Tooltip,
solange ein Zug läuft oder die Sitzung auf Sie wartet.

**Sitzung: Aktivität aller Sitzungen anzeigen** (in **Springen zu…** und unter Sitzung →
Agent) listet jede Sitzung des Fensters nach dem Speicher, den sie
verbraucht, die schwerste zuerst, dann die Prozesse, die Sitzungen teilen, jeden einmal gezählt.
Wählen Sie dort eine Sitzung, um sie zu zeigen. Fahren Sie in der Seitenleiste über eine Sitzung, um
ihre Summe im Tooltip zu sehen.

Editora misst nur, solange eines davon offen ist, alle zwei Sekunden, wie es die
Ansicht [Aktivität](/docs/activity) tut. Der Tooltip der Seitenleiste misst einmal,
wenn er erscheint, und gar nicht, solange sein Wert frisch ist.

### Zwei Sitzungen nebeneinander

**Sitzung: Geteilte Ansicht umschalten** öffnet eine zweite Seite in der mittleren Spalte,
neben der Sitzung, die Sie offen haben. Jede Seite hat ihren eigenen Verlauf, ihren eigenen Abschlusskasten
und ihr eigenes Eingabefeld, sodass Sie einem Agenten bei der Arbeit zusehen können, während Sie dem
anderen antworten.

- Ein Streifen über jeder Seite nennt die Sitzung, die sie zeigt. Der Streifen der fokussierten Seite
  hat einen gefüllten Punkt und eine dickere Oberkante; der der anderen Seite hat einen hohlen
  Punkt. Ein Bildschirmleser hört *Linke Seite (fokussiert)* oder *Rechte Seite* vor dem
  Namen der Sitzung.
- Ein Klick in eine Seite oder das Bewegen der Tastatur hinein gibt ihr den Fokus.
- Das Auswählen einer Sitzung in der Seitenleiste zeigt sie auf der fokussierten Seite, und der Seitenbereich
  folgt der Sitzung der fokussierten Seite.
- Eine Sitzung erscheint nur auf einer Seite: Die Wahl der Sitzung, die die andere Seite zeigt, verschiebt
  stattdessen den Fokus dorthin.
- Ziehen Sie die Zeile einer Sitzung aus der Seitenleiste auf eine Seite, um sie dort zu zeigen; die Seite
  unter dem Zeiger wird umrandet, während Sie ziehen. Bei geschlossener Teilung legen Sie sie
  auf der linken oder rechten Hälfte der mittleren Spalte ab: Die Teilung öffnet sich mit der
  Sitzung auf dieser Hälfte. `Esc` bricht das Ziehen ab. Ziehen ordnet die Liste nie um und
  verschiebt nie eine Sitzung in ein anderes Projekt.
- **Sitzung: Daneben öffnen** (auch im Menü einer Zeile) tut dasselbe von der
  Tastatur aus: Es zeigt die ausgewählte Sitzung auf der anderen Seite und öffnet die Teilung,
  wenn sie geschlossen ist.
- `Alt+PgDn` und `Alt+PgUp` (`C-x o` und `C-x O` in Emacs) besuchen beide Seiten.
- **Sitzung: Geteilte Ansicht umschalten** schließt erneut die Seite, die nicht den Fokus hat.
  Zeigt die fokussierte Seite keine Sitzung und die andere schon (Sie haben die
  Teilung geöffnet und wieder geschlossen), bleibt die Seite mit der Sitzung.

Jede Seite behält Platz für ihren Verlauf und ihr ganzes Eingabefeld, die runde
Schaltfläche und die Chips für Modell und Modus eingeschlossen: Das Öffnen der Teilung verschmälert den Seitenbereich, und
wenn das nicht reicht (wie bei der Standardgröße des Fensters), blendet es ihn aus und sagt
es. Seine Schaltfläche in der Leiste zeigt ihn wieder. Das Schließen der Teilung gibt dem Bereich seine
Breite zurück.

Die ADE merkt sich die Teilung, die Sitzungen auf jeder Seite und die Position des Trenners
und öffnet sich beim nächsten Mal mit ihnen. Bei geschlossener Teilung öffnet sie sich mit der
Sitzung, die Sie offen hatten.

### Umbenennen, anheften, archivieren, löschen

Klicken Sie mit rechts auf eine Sitzung, oder verwenden Sie das Menü **Sitzung**, das auf die in der Liste
ausgewählte Sitzung wirkt:

| Aktion | Befehl | In der Liste |
| --- | --- | --- |
| Umbenennen | **Sitzung: Umbenennen…** | F2 |
| Anheften oder lösen | **Sitzung: Anheften oder lösen** | |
| Als gelesen markieren, oder als ungelesen, um später darauf zurückzukommen | **Sitzung: Als gelesen oder ungelesen markieren** | |
| Als erledigt markieren, oder als nicht erledigt: mit einem ✓ abgeblendet, hinter den anderen | **Sitzung: Als erledigt oder nicht erledigt markieren** | |
| Sie auf der anderen Seite der geteilten Ansicht zeigen | **Sitzung: Daneben öffnen** | |
| Archivieren: Der Agent stoppt, und die Sitzung verlässt die Liste | **Sitzung: Archivieren** | Delete (`⌘⌫` auf einem Mac) |
| Eine archivierte Sitzung zurückholen | **Sitzung: Archivieren** oder **Zurückholen** in ihrem Menü | |
| Nach Rückfrage aus der Liste löschen | **Sitzung: Löschen…** | Delete (`⌘⌫` auf einem Mac) bei einer archivierten Sitzung |
| Daraus eine [Nebensitzung](#side-sessions) starten | **Sitzung: Neue Nebensitzung…** | |

Der Agent einer Sitzung kann die Sitzung selbst benennen, sobald seine Aufgabe klar ist, und
der Verlauf sagt „Umbenannt in …“. Einen Namen, den Sie ihr mit Umbenennen gegeben haben, ändert der
Agent nie.

Das Archivieren bietet **Rückgängig** in der Statusleiste an. Das Löschen lässt sich nicht rückgängig machen; die
eigenen Sitzungsdateien des Agenten bleiben dort, wo der Agent sie aufbewahrt. Hat die Sitzung einen
Worktree, fragt das Archivieren oder Löschen auch nach dem Worktree (siehe
[Einen Worktree entfernen](#removing-a-worktree)).

### Nebensitzungen

Eine Nebensitzung ist eine Sitzung, die aus einer anderen Sitzung gestartet wird, für eine Arbeit, die
neben ihr laufen soll: ein Test, der portiert werden soll, eine Frage, die zu prüfen ist, eine Korrektur, die in
einem eigenen Branch ausprobiert werden soll. Sie ist eine gewöhnliche Sitzung mit eigenem Agenten und Worktree. Wenn
ihr Zug endet, erfährt die Sitzung, die sie gestartet hat (ihre übergeordnete Sitzung), davon.

**Eine starten.** Verwenden Sie **Sitzung: Neue Nebensitzung…** im Menü Sitzung oder in
der Palette, oder **Neue Nebensitzung…** im Zeilenmenü einer Sitzung. Der Dialog Neue Sitzung
öffnet sich, gefüllt aus der übergeordneten Sitzung: ihr Projekt, Agent, Modell und Modus und
ein neuer Worktree, abgezweigt vom Branch der übergeordneten Sitzung. Eine Zeile nennt die übergeordnete Sitzung. Hat
der Worktree der übergeordneten Sitzung nicht committete Dateien, sagt eine Zeile es: Sie bleiben
dort, und die Nebensitzung beginnt beim letzten Commit der übergeordneten Sitzung. Bei einer
übergeordneten Sitzung mit Claude Code startet **Mit der Unterhaltung dieser Sitzung beginnen** (standardmäßig
aus) den Agenten der Nebensitzung mit einer Kopie der bisherigen Unterhaltung der übergeordneten
Sitzung, dann Ihrem ersten Prompt; sie läuft in ihrem eigenen Worktree, und
die Unterhaltung der übergeordneten Sitzung wird nicht verändert. Ihr Verlauf sagt es. Eine Sitzung,
die archiviert ist oder selbst eine Nebensitzung einer Nebensitzung ist,
startet keine, und die Statusleiste sagt, warum.

**Vom Agenten gestartet.** Auch der Agent einer Sitzung kann Nebensitzungen starten, mit
dem Werkzeug `start_session` von Editora. Der Editora-Agent hat es eingebaut; andere
Agenten bekommen es mit den MCP-Werkzeugen von Editora. Er fragt Sie zuerst: Eine Karte in seinem Verlauf,
**Eine Nebensitzung „…“ starten**, sagt, wo die Nebensitzung arbeiten wird, und
zeigt den Auftrag, den der Agent für sie geschrieben hat. **Starten** startet sie; **Starten und
für diese Sitzung erlauben** startet sie und lässt den Agenten dieser Sitzung weitere ohne
Nachfrage starten, bis der Agent der Sitzung stoppt; **Jetzt nicht** sagt dem Agenten Nein. Eine
Nebensitzung, die ein Agent startet, verwendet den Agenten und das Modell der übergeordneten Sitzung, im
Modus der übergeordneten Sitzung oder einem weniger freizügigen, den er verlangt hat, nie einem freizügigeren. Sie
wird nicht für Sie geöffnet: Sie erscheint in der Seitenleiste unter ihrer übergeordneten Sitzung. Ein Agent
kann keine starten, wenn die Sitzung schon vier Nebensitzungen hat, die arbeiten oder
auf Sie warten, nicht aus einer Nebensitzung einer Nebensitzung und nicht über das Worktree-Limit des Projekts
hinaus; der Verlauf sagt, warum. Ein Agent von Claude Code kann verlangen, dass die
Nebensitzung mit der Unterhaltung dieser Sitzung beginnt (`context: "fork"`);
andere Agenten können das nicht und erfahren, warum. Der Agent kann seinen
Nebensitzungen außerdem Nachrichten senden (als vom Agenten der übergeordneten Sitzung markiert, nicht von Ihnen) und sie
auflisten. Der Agent einer Nebensitzung kann seiner übergeordneten Sitzung eine Nachricht senden, die als
Notiz ankommt. Nur Sie beantworten die Berechtigungskarten einer Nebensitzung, stoppen, archivieren,
löschen oder mergen sie.

**Vom Agenten vorgeschlagen.** Ein Agent kann auch eine Folgearbeit vorschlagen, ohne
etwas zu starten: Eine Karte in seinem Verlauf, **Vorgeschlagen: …**, sagt, wo
die Nebensitzung arbeiten würde, und zeigt den Auftrag eingeklappt (**Ganzen Auftrag
zeigen** öffnet ihn). **Starten** startet sie, als hätten Sie Neue Nebensitzung bei
dieser Sitzung gewählt, mit dem Auftrag als erstem Prompt und dem Titel des Vorschlags;
**Verwerfen** verwirft ihn. Bis Sie antworten, wird der Vorschlag abgeblendet unter seiner
Sitzung in der Seitenleiste als **Vorgeschlagen: …** aufgeführt; das Auswählen der Zeile zeigt die Karte,
und ihr Menü hat Starten und Verwerfen. Eine Sitzung hat höchstens drei
offene Vorschläge, und ein Vorschlag verschwindet nach sieben Tagen.

**In der Seitenleiste** werden Nebensitzungen eine Stufe eingerückt unter ihrer
übergeordneten Sitzung aufgeführt. Die übergeordnete Sitzung zeigt **⑂** und wie viele sie hat. Klicken Sie auf ihren Pfeil, oder
drücken Sie Left und Right, um sie ein- und auszuklappen. **Nebensitzungen ausblenden** und
**Nebensitzungen anzeigen** in ihrem Menü tun dasselbe. Der Punkt einer eingeklappten übergeordneten Sitzung zeigt
den dringendsten Zustand der Familie. Eine Nebensitzung, die auf Sie wartet, erscheint immer
in **Braucht Sie**, als „Übergeordnete › Nebensitzung“, auch wenn ihre übergeordnete Sitzung
eingeklappt ist. Eine Nebensitzung, deren übergeordnete Sitzung archiviert ist, wird eigenständig aufgeführt, mit
„von \<übergeordnete\>“ in ihrer zweiten Zeile.

**Wo sie begann.** Wenn eine Nebensitzung startet, durch Sie oder durch den Agenten,
bekommt der Verlauf ihrer übergeordneten Sitzung an dieser Stelle eine Karte: den Titel der Nebensitzung,
ihren aktuellen Zustand (arbeitet, braucht Sie, fertig, fehlgeschlagen, untätig,
archiviert oder gelöscht) und ihren Branch, mit **Öffnen** und **Daneben öffnen**. Die
Karte folgt der Nebensitzung: Ihr Zustand ändert sich, während Sie zusehen, wie in
der Seitenleiste. Sie sagt dem Agenten der übergeordneten Sitzung nichts und markiert die
übergeordnete Sitzung nicht als ungelesen.

**Die Notiz.** Wenn der Zug einer Nebensitzung endet oder sie auf Sie wartet, bekommt der Verlauf ihrer
übergeordneten Sitzung eine Notiz. Die Notiz zeigt ihren Titel und Zustand, den
Anfang ihrer letzten Nachricht, ihren Branch, die Zeilen, die sie geändert hat, und die Zeit, zu der sie
kam. **Öffnen**
zeigt die Nebensitzung. **Daneben öffnen** zeigt sie auf der anderen Seite der geteilten
Ansicht. **Änderungen prüfen** öffnet ihre Änderungen im Bereich Diff. Eine übergeordnete Sitzung, die Sie
nicht ansehen, wird als ungelesen markiert. Eine Notiz, die sagt, dass die Nebensitzung auf
Sie wartet, ist bernsteinfarben, bis die Nebensitzung weitermacht; dann sagt sie **✓ Beantwortet**.

**Was der Agent der übergeordneten Sitzung erfährt.** Die Notizen gehen an den Agenten der übergeordneten Sitzung mit
Ihrem nächsten Prompt an die übergeordnete Sitzung, ihm vorangestellt, als Berichte von
Nebensitzungen markiert und nicht als Ihre Worte. Eine Zeile im Verlauf sagt, wie viele mitgingen.
Jede Notiz geht einmal.

**Die übergeordnete Sitzung wird geweckt.** Endet der Zug einer Nebensitzung, während ihre übergeordnete Sitzung
untätig ist und keine der anderen Nebensitzungen der übergeordneten Sitzung noch arbeitet, startet die ADE
einen Zug der übergeordneten Sitzung nur mit den Notizen. Der Verlauf sagt
„Gestartet von 1 Bericht einer Nebensitzung, ohne Prompt von Ihnen“. Höchstens fünf
solche Züge laufen hintereinander; danach warten die Notizen auf Ihren nächsten Prompt an die
übergeordnete Sitzung, und jeder Prompt von Ihnen beginnt die Zählung von vorn. Eine übergeordnete Sitzung, deren
Agent nicht im ADE-Fenster läuft, wartet ebenfalls auf Sie.

**Köpfe.** Der [Kopf](#the-session-header) einer übergeordneten Sitzung hat ein Menü
**Nebensitzungen**, das sagt, wie viele arbeiten, warten, fertig oder fehlgeschlagen sind, und
jede davon öffnet. Der Kopf einer Nebensitzung hat einen Link **⑂ Nebensitzung von …** zurück
zu ihrer übergeordneten Sitzung.

**Archivieren und Löschen.** Das Archivieren einer übergeordneten Sitzung fragt, ob ihre
Nebensitzungen mitgehen: **Alle archivieren** oder **Nur diese Sitzung**. Nebensitzungen, die noch
arbeiten, werden genannt, und archivierte werden gestoppt. Das Zurückholen der übergeordneten Sitzung
fragt dasselbe zu den mit ihr archivierten Nebensitzungen. Das Löschen einer übergeordneten Sitzung
löscht nur die übergeordnete Sitzung, es sei denn, Sie haken **Auch seine Nebensitzungen löschen** an;
die behaltenen Nebensitzungen werden zu eigenständigen Sitzungen. Jeder Worktree wird
wie üblich zum Entfernen angeboten.

Im Panel KI-Agent der IDE bleibt die Liste **Chats** flach: Die zweite Zeile einer Nebensitzung
sagt, welche Sitzung sie gestartet hat.

## Worktrees

Auf einem Projekt in einem Git-Repository arbeitet eine neue Sitzung standardmäßig in einem **eigenen
Git-Worktree**: einem separaten Checkout des Repositorys, auf einem neuen Branch,
sodass die Änderungen des Agenten von Ihrer Arbeitskopie und von anderen Sitzungen getrennt bleiben.

Im Dialog Neue Sitzung:

- **Eigener Worktree** ist der Schalter. Die erste Sitzung eines Projekts hat ihn eingeschaltet; danach
  beginnt er so, wie die letzte Sitzung des Projekts ihn hinterlassen hat.
- **Branch-Name** folgt dem Branch-Präfix, `agent/`, sofern Sie es nicht ändern
  (**Einstellungen → KI-Agent → ADE-Sitzungen → Branch-Präfix für den Worktree einer neuen
  Sitzung**; jedes Git-Branch-Präfix oder keines). Lassen Sie ihn leer, und der
  Branch wird nach dem ersten Prompt benannt (`agent/fix-login`, dann
  `agent/fix-login-2`, falls dieser vergeben ist): seine ersten Wörter bis etwa 30
  Buchstaben, ohne ein kurzes Wort wie „the“ oder „in“ am Ende und ohne
  die eigenen `#word`-Markierungen des Prompts. Ein Prompt ohne lateinische Buchstaben, etwa auf Russisch,
  Chinesisch oder Hindi, wird nach dem Datum und einem kurzen Code benannt
  (`agent/2026-12-11-a3f0`). Die Zeile unter der Zeile sagt den Namen, den der Branch
  bekommt, bevor Sie **Starten** drücken. Ein Name, den Sie tippen und den ein Branch schon
  hat, wird abgelehnt.
- **Basis-Branch** (nach **von**) ist der Ausgangspunkt des Branches: eine Liste der
  Branches des Projekts, der ausgecheckte zuerst, als „main (ausgecheckt)“.
  Lassen Sie diesen stehen, um von dem Branch auszugehen, den das Projekt beim Start der Sitzung
  ausgecheckt hat; wählen Sie einen anderen, oder tippen Sie einen Branch oder einen Commit ein.

Der Ordner des Worktrees wird **neben dem Repository** angelegt, benannt
`<repository>-agent-<name>`, an derselben Stelle, die die
[Worktree-Chats](/docs/ai#chats-in-worktrees-of-their-own) der IDE verwenden. Die Sitzung wird
unter ihrem Projekt aufgeführt, und ihre Zeile zeigt den Branch. Dem Worktree wird
vertraut, wenn dem Projekt vertraut wird.

Der Worktree beginnt beim letzten Commit. Hat Ihr Projekt nicht committete
Änderungen, sagt die erste Zeile der Sitzung, wie viele davon ihr fehlen und wo sie
bleiben.

Kann der Worktree nicht angelegt werden (die Basis ist kein Branch oder Commit, das
Repository hat noch keinen Commit, der Name ist vergeben, oder Git schlägt fehl), sagt die Statusleiste
in Rot, warum, und nichts startet, bis Sie **Ohne Worktree starten** wählen,
was dieselbe Sitzung im Projektordner startet.

Schalten Sie **Eigener Worktree** aus, damit der Agent im Projektordner selbst arbeitet.

Ein neues Branch-Präfix gilt nur für neue Worktrees. Eine Sitzung findet ihren eigenen
Worktree und Branch über ihren Eintrag, daher arbeiten die, die sie hat, weiter,
was auch immer das Präfix jetzt ist.

### Wo eine neue Sitzung läuft, im Eingabefeld

Wenn Sie eine Sitzung ohne ersten Prompt (und ohne getippten Branch-Namen) beginnen,
bleibt offen, wo sie läuft, bis Sie einen senden. Ein Chip in der Chipzeile des Eingabefelds, nach **+**, sagt **Projektordner**
oder **Neuer Worktree von main**; sein Menü bietet die beiden an, dann die Branches des Projekts,
von denen der Worktree abzweigen kann, den ausgecheckten zuerst. Er beginnt so, wie der
Dialog Neue Sitzung ihn hinterlassen hat. Wenn Sie den ersten Prompt senden, wird dann ein neuer Worktree
angelegt und nach diesem Prompt benannt; die Sitzung zieht hinein, und der Prompt
geht. Kann der Worktree nicht angelegt werden, kommt der Prompt zurück ins Eingabefeld, und
die Statusleiste bietet **Ohne Worktree starten** an. Die Wahl wird
pro Projekt gemerkt, wie die des Dialogs.

Der Chip erscheint nur vor dem ersten Prompt und nur bei einem Projekt in einem
Git-Repository; danach verschiebt [Übergeben](#handing-off) eine Sitzung.
**Sitzung: Wo die Sitzung läuft…** (im Menü Sitzung unter Branch) öffnet
das Menü des Chips von der Tastatur aus.

### Einen neuen Worktree einrichten

Ein frischer Worktree hat nur, was Git verfolgt: keine `.env`, kein `node_modules`, keine
Build-Ausgabe. Ein Projekt kann in einer Datei, die es committet, sagen, was seine Worktrees brauchen:
`.editora/worktree.json` im Projektordner:

```json
{
  "setup": ["npm ci", "cp config.example.json config.json"],
  "teardown": "docker compose down",
  "windows": { "setup": "npm ci" },
  "copy": [".env*", "config/local.yml"],
  "ports": "3000-3099"
}
```

- **`setup`** läuft in jedem neuen Worktree vor dem ersten Zug des Agenten: ein
  Befehl oder eine Liste, über Ihre Shell (`bash`, oder `cmd` unter Windows). Der erste
  Befehl, der fehlschlägt, beendet ihn.
- **`teardown`** läuft im Worktree, kurz bevor Editora ihn entfernt (wenn Sie
  die Sitzung archivieren oder löschen oder Worktrees aufräumen). Er wird nach zwei
  Minuten gestoppt, und ein Fehlschlag behält den Worktree nie.
- **`windows`** enthält ein `setup` oder `teardown`, das unter Windows stattdessen verwendet wird.
- **`copy`** listet Globs von Dateien, die aus Ihrem Projektordner in den neuen
  Worktree kopiert werden, wenn er sie nicht hat: die Dateien, die Git ignoriert, wie `.env`.
  `*` bleibt in einem Ordner, `**` geht über Ordner hinweg; ein Glob, der einen Ordner nennt, kopiert
  ihn ganz. Eine Datei, die der Worktree hat, wird nie überschrieben, und Links werden nicht
  kopiert.
- **`ports`** ist ein Bereich (oder ein Port). Jede Sitzung bekommt daraus einen eigenen Port,
  einen, den keine andere Sitzung hält und auf dem nichts lauscht, als Umgebungsvariable
  `EDITORA_PORT`: Der Agent und jeder Befehl, den er ausführt, sehen sie, ebenso
  die Einrichtung, der Abbau und was Sie aus dem Bereich Ausführen der Sitzung starten. Sagen Sie
  Ihrem Dev-Server, auf ihm zu lauschen (`npm run dev -- --port $EDITORA_PORT`), und
  zwei Sitzungen können die App gleichzeitig ausführen.

Während die Einrichtung läuft, zeigt der Verlauf der Sitzung sie als Schritt, ihre Ausgabe steht
im [Bereich Ausführen](#run) unter **Läuft** (mit **Log** und **Stoppen**), und der
erste Prompt wartet. Ist sie fertig, geht der Prompt. Schlägt sie fehl, sagt der
Verlauf es mit dem Exit-Code und wo ihre Ausgabe ist, und die Sitzung
startet trotzdem. Die Einrichtung wird nach 30 Minuten gestoppt.

Das sind Befehle aus dem Repository, ausgeführt mit Ihren Rechten, daher verwendet Editora
nichts in der Datei, bis:

- **dem Projekt vertraut wird**; wenn nicht, fragt Editora zuerst, wie es der Agent der
  Sitzung täte; und
- **Sie genau diese Datei freigegeben haben.** Beim ersten Mal, wenn ein Worktree des Projekts sie verwendet,
  und erneut, sobald sich die Datei ändert, zeigt Editora die Befehle, die Globs und
  die Ports und fragt einmal. **Einrichtung ausführen** gibt sie frei; **Abbrechen** führt nichts aus,
  und der nächste neue Worktree fragt erneut.

Die Datei wird immer aus Ihrem Projektordner gelesen, nie aus dem Worktree, sodass
ein Agent nicht ändern kann, was läuft. Wird einem Ordner das Vertrauen entzogen, wird auch seine
Freigabe vergessen.

### Einen Worktree entfernen

Wenn Sie eine Sitzung archivieren oder löschen, die einen Worktree hat, prüft Editora, was der
Worktree enthält, und fragt. **Abbrechen** ist immer der Standard.

- **Nichts zu verlieren** (keine nicht committeten Änderungen, keine Commits nur auf seinem Branch):
  **Worktree entfernen** entfernt den Ordner und seinen Branch.
- **Er enthält Arbeit**: Die Frage nennt den Ordner und den Branch und sagt, was
  verloren ginge: nicht committete Änderungen, Commits, die kein Remote hat, oder beides. **Worktree
  löschen** entfernt den Ordner und mit ihm die nicht committeten Änderungen. Ein
  Branch mit eigenen Commits wird immer behalten.

So oder so nennt die Frage auch die ignorierten Dateien des Worktrees (etwa
`.env`), da sie mit dem Ordner gehen.

Antworten Sie mit Nein, bleibt der Worktree. Rückgängig nach einem Archivieren holt die Sitzung zurück und
behält den Worktree, wenn Sie rückgängig machen, bevor Sie geantwortet haben; ein bis dahin entfernter Worktree
bleibt entfernt. Bevor er geht, bewahrt Editora den Stand des Worktrees auf, und das erneute Öffnen
der Sitzung legt den Worktree daraus wieder an. Hat sich sein Branch
inzwischen weiterbewegt, kommt der Worktree dort zurück, wo er war, auf einem losgelösten HEAD, und die
Statusleiste bietet an, den Branch auszuchecken.

Ist dem Projektordner noch nicht vertraut, fragt die erste Sitzung in einem Worktree
einmal, ob Sie dem Projekt und seinen Agent-Worktrees vertrauen; die später angelegten
Worktrees fragen nichts.

### Worktrees aufräumen

**Sitzung → Worktrees → Worktrees aufräumen…** (**Sitzung: Worktrees
aufräumen…** in der Befehlspalette) listet jeden Agent-Worktree auf, den Editora angelegt hat,
in jedem Projekt: seine Sitzung (oder *keine Sitzung*, wenn die Sitzung gelöscht wurde),
den Zustand der Sitzung, den Branch, wann er sich zuletzt geändert hat, seine Größe auf der Festplatte und
was sein Entfernen verlieren würde. Die Liste füllt sich, während jeder Worktree gelesen wird; die
Größen kommen zuletzt. Die Zeile unter der Liste zählt sie zusammen.

- Worktrees, deren Sitzung archiviert oder weg ist und die nichts zu verlieren haben, sind
  für Sie angehakt.
- Ein Worktree, der Arbeit enthält (nicht committete Änderungen, Commits, die kein Remote hat), wird
  nie für Sie angehakt, und seine letzte Spalte sagt, was verloren ginge. Haken Sie ihn
  selbst an, und **Entfernen** fragt noch einmal und nennt jeden.
- Der Worktree einer angehefteten oder laufenden Sitzung oder einer, auf dem ein IDE-Fenster offen ist, wird
  aufgeführt, kann aber nicht angehakt werden; fahren Sie über seine Zeile, um zu lesen, warum.

**Entfernen** nimmt die angehakten Worktrees einen nach dem anderen, jeden so, wie das Archivieren
einen entfernt: Sein Stand wird zuerst in einem Schnappschuss aufbewahrt, und ein Branch mit eigenen
Commits wird behalten. Eine Zeile unter der Liste sagt, welcher gerade geht. **Abbrechen**
während des Entfernens hält nach dem laufenden Worktree an. Space hakt die ausgewählte
Zeile von der Tastatur aus an.

### Der Sitzungskopf

Eine Zeile über dem Verlauf sagt, wo die Sitzung arbeitet:

- **In einem Worktree**: das Projekt, der Basis-Branch → der Branch des Worktrees und
  **+N −M**, die gegenüber der Basis hinzugefügten und entfernten Zeilen, nicht committete Änderungen
  eingeschlossen. Die Zahlen folgen den Änderungen des Agenten, einen Moment, nachdem sie sich gesetzt haben.
- **Im Projektordner**: das Projekt und sein Branch.

Klicken Sie auf den Branch, um seinen Namen zu kopieren; die Statusleiste sagt es. **Prüfen** öffnet den
[Prüfmodus](#review-mode) für die Änderungen der Sitzung. Das Menü **Branch** enthält
**Committen…**, die Wege zurück, **PR öffnen…** (und **Checks beheben**, solange ein Check
ihres Pull Requests fehlschlägt), Übergeben und **Worktree in IDE öffnen**, das
diesen Ordner in einem IDE-Fenster öffnet. Bei einer Sitzung im Projektordner enthält es
**Committen…**, Übergeben und **Projekt in IDE öffnen**. Hat die Sitzung einen Pull
Request, sitzt sein [Banner](#pr) direkt
unter dieser Zeile.

Nach einem Squash oder Cherry-Pick zählen die Zahlen nur, was sich seitdem geändert hat: Die
zusammengefasste Arbeit ist schon in der Basis. Ein Befehl, der gerade nicht wirken kann, ist
in den Menüs und der Palette ausgegraut, und sein Tooltip sagt, warum. Ist die Zeile
schmal, wie in der geteilten Ansicht, bleiben der Branch und das Menü **Branch**; der
Rest macht Platz, und **Prüfen** wandert ins Menü.

#### Der Lieferweg

Nach dem Zustand der Sitzung zeigt eine Worktree-Sitzung, wie weit ihr Branch auf
seinem Weg zum Merge ist: **Arbeitet** · **Prüfen** · **Committet** · **PR offen** ·
**Gemergt**. Die durchlaufenen Schritte sind getönt, der Schritt, auf dem sie gerade steht, ist gefüllt,
die noch kommenden sind grau.

- **Arbeitet**: Der Agent arbeitet oder hat noch nichts geändert.
- **Prüfen**: Dateien sind geändert, und einige sind nicht committet.
- **Committet**: Jede geänderte Datei ist auf dem Branch committet.
- **PR offen**: Der Pull Request der Sitzung ist offen.
- **Gemergt**: Ihr Pull Request wurde gemergt, oder Sie haben den Branch aus dem
  Kopf gemergt.

Klicken Sie auf **Prüfen** oder **Committet**, um den Prüfmodus zu öffnen, auf **PR offen** oder
**Gemergt**, um den [Bereich PR](#pr) zu öffnen. Ist die Zeile schmal, bleibt nur der
aktuelle Schritt. Eine Sitzung im Projektordner hat keinen Lieferweg.

Bevor Sie committen, kann zwischen **Prüfen** und **Committet** ein bernsteinfarbener Schritt
**Außerhalb der Aufgabe** erscheinen, mit einer Zahl. Er listet die Dateien, die die Sitzung
geändert hat und die nichts mit dem zu tun zu haben scheinen, worum sie gebeten wurde, jede mit dem Grund:

- **Risikoliste**: Der Pfad steht in der `.github/risk-paths.txt` des Projekts, falls es
  eine hat (ihre `[group]`-Überschriften, Globs und `!`-Zeilen).
- **CI-, Build- oder Release-Konfiguration**: Workflows, `pom.xml`, `build.gradle`,
  `package.json`, `Makefile`, ein `Dockerfile` und Ähnliches.
- **Lockfile**: `package-lock.json`, `yarn.lock`, `Cargo.lock`, `go.sum` und
  die Locks der anderen Paketmanager.
- **Generierte Datei**: minifizierte Dateien, Source Maps, generierter Code und
  alles unter `node_modules/` oder einem obersten `dist/`, `build/` oder
  `target/`.
- **Nur Formatierung**: Die Änderung betrifft nur Leerraum, etwa Einrückung,
  Abstände oder Zeilenumbrüche.
- **Nicht im Plan**: Der Plan der Sitzung nennt einige der geänderten Dateien,
  aber nicht diese.

Jede Datei hat **Datei rückgängig machen**, das sie so zurücksetzt, wie der Basis-Branch sie hat (mit
**Rückgängig** in der Statusleiste), und **Behalten**, das sie für diese Sitzung ausblendet.
Eine Datei, die die Sitzung angelegt hat, lässt sich hier nicht rückgängig machen; löschen Sie sie, wenn sie nicht
dazugehört. Der Schritt warnt nur: **Committen** funktioniert immer.

Daneben erscheint ein bernsteinfarbener Schritt **Liegen geblieben**, wenn
die Änderungen der Sitzung Kommentare TODO, FIXME, XXX, HACK oder NOTE oder
übersprungene Tests hinzugefügt haben (`@Disabled`, `@Ignore`, `it.skip(`, `pytest.skip(`, `t.Skip(`
und Ähnliches). Er liest die Änderungen des Branches aus Git, committet oder nicht, sodass
er nach einem Neustart von Editora dasselbe sagt; Zeilen, die der Basis-Branch schon hatte, zählen
nicht. Klicken Sie darauf für die Liste: Eine Zeile öffnet die Ansicht **Branch** des Bereichs Diff
an dieser Änderung, und **Den Agenten bitten, sie fertigzustellen oder zu entfernen** legt einen Prompt
mit der Liste ins Eingabefeld, damit Sie ihn lesen und senden. Der Prompt bittet
den Agenten, einen NOTE-Kommentar zu behalten, der nur etwas erklärt. Es ist nur eine
Warnung: Sie können trotzdem committen, und die Frage **Committen…** nennt dieselbe
Zahl. Der Schritt verschwindet, wenn nichts liegen geblieben ist. Ein Agent kann dieselbe Liste selbst
mit der Option `added_by_session` des Werkzeugs `todo_scan` prüfen.

#### Weitere Ordner

Eine Sitzung der Claude Code CLI kann in mehr Ordnern als ihrem eigenen arbeiten: einer Bibliothek
neben der App, einem Docs-Repository. Fügen Sie sie in **Neue Sitzung** hinzu (**Weitere
Ordner → Hinzufügen…**) oder später mit **Ordner hinzufügen…** im Menü **Branch** oder
**Sitzung → Agent** (**Sitzung: Ordner hinzufügen…** in der Palette); **Ordner
entfernen…** nimmt einen weg. Jedem Ordner wird zuerst vertraut, gefragt wie beim
eigenen Ordner der Sitzung. Der Agent bekommt sie als `--add-dir`, wenn er startet: Die
CLI kann keinen annehmen, während sie läuft, daher startet der Agent einer untätigen Sitzung bei
Ihrem nächsten Prompt neu und ein beschäftigter nach seinem Zug. Der Tooltip des Projekts im
Kopf listet sie auf. Andere Agenten können über ACP keine weiteren Ordner annehmen,
daher sind die Befehle für sie ausgegraut und sagen es.

#### Tools und MCP-Server

**Tools und MCP-Server…** (das Menü **Branch**, **Sitzung → Agent** oder
**Sitzung: Tools und MCP-Server…**) öffnet ein Popover am Kopf: ob
der Agent die eigenen Werkzeuge von Editora hat, dann jeden MCP-Server, den der Agent meldet,
mit seinem Zustand: verbunden, verbindet, fehlgeschlagen (der Tooltip sagt, warum), Anmeldung
nötig oder aus. Für Claude Code hat jeder einen Schalter **An**; die CLI merkt sich den
Schalter für diesen Ordner, sodass spätere Sitzungen hier ebenfalls damit beginnen. Andere Agenten
melden ihre Server nicht über ACP, und das Popover sagt es.

### Committen

**Committen…** (im Menü **Branch**, im Menü **Sitzung** und in der
Befehlspalette) committet, was die Sitzung geändert hat, auf ihrem eigenen Branch: in ihrem
Worktree oder im Projektordner bei einer Sitzung, die dort arbeitet. Es bringt
nichts zurück in die Basis und pusht nie.

Die Frage listet die geänderten Dateien auf, jede angehakt: Entfernen Sie einen Haken, um die Datei
aus dem Commit herauszulassen. Die Commit-Nachricht ist für Sie ausgefüllt: der Titel der Sitzung
als erste Zeile, dann der Anfang der letzten Antwort des Agenten. Ändern Sie sie
nach Belieben; darunter sagt eine Zählung, wie lang die erste Zeile ist, und wird zu einer
Warnung über 72 Zeichen, wo Git und die Forges sie abschneiden. Hat ein IDE-Fenster
ungespeicherte Änderungen an Dateien in diesem Ordner, sagt die Frage es: Der Commit
nimmt, was auf der Festplatte steht. Haben die Änderungen der Sitzung Kommentare TODO, FIXME, XXX, HACK
oder NOTE oder übersprungene Tests hinzugefügt, sagt die Frage, wie viele, wie es der Schritt
**Liegen geblieben** des Lieferwegs tut (im Projektordner: die in dem, was Sie
committen). Es ist nur eine Warnung: **Committen** funktioniert trotzdem.

Committen führt die Hooks des Repositorys aus, wie es ein Commit in der IDE tut. Schlägt ein
Pre-Commit-Hook fehl, wird nichts committet, und ein Fenster zeigt, was der Hook
gemeldet hat. Committen ändert nie einen Commit (amend) und überspringt nie die Hooks. Es ist ausgegraut,
während der Agent arbeitet, und hat sich eine Datei geändert, während die Frage offen war,
wird nichts committet: Sehen Sie noch einmal hin und führen Sie es erneut aus. Danach werden die
**+N −M** des Kopfs und der [Bereich Diff](#diff) erneut gelesen. Sie können auch aus dem
[Prüfmodus](#review-mode) committen, mit der Nachricht, die Sie dort geschrieben haben.

### Prüfmodus

**Prüfen** im Sitzungskopf (oder **Sitzung: Änderungen prüfen**, **Prüfen** in der
Zusammenfassung eines Zugs oder **Prüfmodus öffnen** im Bereich Diff) legt die ganze
Prüfung über die Mitte des Fensters. Der Seitenbereich schließt sich währenddessen; die
Sitzungsliste bleibt. Drücken Sie **Esc**, klicken Sie auf **Zurück**, oder führen Sie Prüfen erneut aus, um
zum Verlauf zurückzukehren, mit dem Seitenbereich, wie er war.

![Der Prüfmodus: die geänderten Dateien links, der Diff mit einem Kommentar unter seiner Zeile, und rechts die Zusammenfassung, die Commit-Nachricht sowie Committen, Pushen und PR öffnen](/screenshots/docs/ade-review-mode.png "Der Prüfmodus bei einer Worktree-Sitzung.")

- **Oben** steht, was verglichen wird: der Branch, die nicht committeten Änderungen, die
  noch nicht behaltenen Änderungen des Agenten oder ein Zug, wie im [Bereich Diff](#diff). Ein
  aus dem [Bereich PR](#pr) geöffneter Commit zeigt, was dieser Commit geändert hat, oben
  benannt. Er ist nur zum Lesen: Behalten, Rückgängig, Als geprüft markieren und Kommentare
  werden nicht angeboten. Wählen Sie oben einen Umfang, um ihn zu verlassen.
- **Links** die geänderten Dateien, jede mit `+` (neu), `−` (gelöscht) oder
  `●` (geändert), ihren `+N −M` und einem Häkchen, sobald sie geprüft ist. Tippen Sie in den Filter, um
  eine zu finden; klicken Sie auf eine, um sie im Diff zu zeigen.
- **In der Mitte** der Diff, mit Zeilennummern. Behalten, Rückgängig, Als geprüft markieren
  und ihre Tasten sind die des Bereichs Diff. Um eine Zeile zu kommentieren, doppelklicken Sie darauf,
  oder drücken Sie `C` (oder **Kommentieren** an einem Block) für die erste geänderte Zeile des Blocks;
  schreiben Sie den Kommentar und drücken Sie **Kommentieren** (`Ctrl+Enter`, `⌘↩` unter macOS). Er ist
  ein Review-Kommentar, wie in der IDE, und erscheint unter seiner Zeile.
- **Rechts**, was der Agent nach eigener Aussage getan hat, dann:
  - **N Kommentare an den Agenten senden**: jeder offene Kommentar zu den Dateien der Sitzung,
    als ein Prompt.
  - **Alle als geprüft markieren**: jede aufgeführte Datei.
  - **Commit-Nachricht**: für Sie aus dem Titel der Sitzung und der letzten Antwort des
    Agenten geschrieben. Bearbeiten Sie sie nach Belieben; **Neu entwerfen** schreibt sie erneut.
  - **Committen…**, **Pushen…** und **PR öffnen…**: dieselben wie im Menü **Branch**,
    jede mit Rückfrage. Sie sind ausgegraut, während der Agent arbeitet, und PR öffnen,
    sobald die Sitzung einen Pull Request hat; der Grund steht darunter.

### Die Arbeit zurückholen

Bei einer Sitzung in einem Worktree bringt das Menü **Branch** (und die gleichnamigen Befehle **Sitzung**)
die Arbeit zurück auf den Basis-Branch:

- **In Basis mergen…** fügt einen Merge-Commit hinzu oder einen **zusammengefassten** Commit. Die
  Frage bietet beides an und wählt das, was Sie zuletzt für das Projekt gewählt haben.
- **Cherry-Pick auf Basis…** kopiert die Commits des Branches einzeln auf die Basis
  und behält ihre Autoren.
- **Branch pushen…** pusht den Branch zu seinem Remote und setzt beim ersten Mal seinen Upstream,
  wie es der Push der IDE tut.

Jeder fragt zuerst, und die Frage listet die Commits, die Dateien, die sich
ändern, und wo der Basis-Branch ausgecheckt ist: nirgends, in einem sauberen Ordner
oder in einem Ordner mit nicht committeten Änderungen an anderen Dateien, die bleiben, wie sie
sind. Nicht committete Änderungen im Worktree werden zuerst auf seinem Branch committet;
die Frage sagt es, und **Branch pushen…** nennt sie. Ihre Commit-Nachricht ist
ein Feld in der Frage, mit dem Titel der Sitzung ausgefüllt: Ändern Sie sie dort.
Der Commit eines Squash beginnt mit derselben Nachricht (bei einem Merge-Commit und
nichts nicht Committetem wartet das Feld, bis Sie den Squash wählen). Keiner davon läuft,
während der Zug des Agenten läuft, und ändert sich der Worktree, während die Frage
offen ist, landet nichts: Sehen Sie noch einmal hin und führen Sie ihn erneut aus.

Nichts bleibt je halb gemergt. Würde der Merge oder ein Commit Konflikte erzeugen, oder hat
der Ordner, in dem die Basis ausgecheckt ist, nicht committete Änderungen an denselben
Dateien, sagt Editora, warum, und ändert nichts: Mergen Sie zuerst die Basis in den Branch
(oder bitten Sie den Agenten darum), oder committen Sie diese Änderungen dort.

Nach einem Merge zeigt der Kopf **In … gemergt** mit dem Namen der Basis, und die Statusleiste
bietet **Archivieren und Worktree entfernen…** an.

### Übergeben

Eine Sitzung kann zwischen dem Projektordner und einem Worktree wechseln, in beide Richtungen, und
dort mit demselben Gespräch weitermachen:

- **An Worktree übergeben…**, bei einer Sitzung im Projektordner, legt einen
  Worktree an und nimmt die nicht committeten Änderungen des Projekts mit. Der Projektordner
  bleibt sauber zurück.
- **An Projektordner übergeben…**, bei einer Sitzung in einem Worktree, bringt die
  Commits und Änderungen des Worktrees als nicht committete Änderungen zurück in den Projektordner,
  damit Sie sie prüfen und committen. Der Projektordner muss sauber sein, und
  die Änderungen dürfen nicht mit ihm in Konflikt stehen; sonst bewegt sich nichts, und die
  Statusleiste sagt, warum. Der Worktree bleibt, bis Sie ihn entfernen.

Eine Sitzung wechselt nur zwischen Zügen und nur, wenn kein IDE-Fenster ungespeicherte Dateien
in dem Ordner hat, den sie verlässt. Eine Sitzung mit einem anderen Agenten als dem Editora-Agenten kann
nur vor ihrem ersten Prompt wechseln: Solche Agenten behalten ihre Sitzung in dem Ordner,
in dem sie begonnen haben.

## Das Eingabefeld

Das Prompt-Feld unter dem Verlauf ist eine abgerundete Karte. Darin, von oben:
was Sie angehängt haben, als Chips; das Feld („Den Agenten fragen, oder @ für eine Datei
tippen…“); dann eine Zeile mit Chips:

- **+** öffnet ein kleines Menü: **Dateien anhängen…**, **Bild anhängen…** und
  **Datei erwähnen** (das `@` für Sie tippt).
- Vor dem ersten Prompt, wo die Sitzung läuft (siehe
  [Wo eine neue Sitzung läuft, im Eingabefeld](#where-a-new-session-runs-in-the-composer)).
- Der Agent der Sitzung. Eine Sitzung behält ihren Agenten; beginnen Sie eine neue Sitzung für
  einen anderen.
- Das Modell und der Modus, jeweils ein Menü (siehe
  [Modus und Modell](#mode-and-model)), und der Aufwand, wenn der Agent
  Stufen anbietet (**Aufwand: Hoch**).

Rechts in der Zeile stehen der Kontextring (siehe
[Kontext und Verbrauch](#context-and-usage)) und eine runde Schaltfläche:

| Die Schaltfläche | Wann | Bewirkt |
| --- | --- | --- |
| ↑ **Senden** | kein Zug läuft | Sendet den Prompt (Enter) |
| ■ **Stopp** | ein Zug läuft und das Feld ist leer | Stoppt den Zug (Esc); eingereihte Prompts warten |
| **Einreihen** (↑ mit einem kleinen Stapel) | ein Zug läuft und Sie haben etwas getippt | Reiht den Prompt ein (Enter); in einer Claude-Code-Sitzung, die während des Zuges senden soll, ist sie **Senden** und sendet in den Zug |

Fahren Sie über das Feld für seine Tasten:

| Taste | Bewirkt |
| --- | --- |
| Enter | Den Prompt senden (**Senden**); während ein Zug läuft, ihn einreihen (oder, in einer Claude-Code-Sitzung, in den Zug senden: siehe [Die Warteschlange](#the-queue)) |
| Shift+Enter | Eine neue Zeile |
| Esc | Den laufenden Zug stoppen (**Stopp**); eingereihte Prompts warten |
| `@` | Eine Datei, ein Symbol oder die Git-Änderungen erwähnen |
| `/` | Die eigenen Befehle von Editora, dann die des Agenten |
| ↑ / ↓ | Ihre früheren Prompts in dieser Sitzung (in einem leeren Feld) |

`Ctrl+Shift+J` (**Sitzung → Zur Eingabe**) setzt den Fokus von überall im Fenster in das Eingabefeld.
Läuft die Sitzung in einem IDE-Fenster, sagt das Eingabefeld
es, und was Sie senden, geht an den Agenten dieses Fensters.

Das Prompt-Feld wächst mit dem, was Sie schreiben, bis zu etwa 40 % der Spalte; ein
längerer Prompt scrollt darin.

Ist die Chipzeile kurz, zum Beispiel bei offenem Seitenbereich oder auf einer
Seite der geteilten Ansicht, wird der Chip des Agenten ausgeblendet; die Zeile der Sitzung in der Seitenleiste
nennt ihren Agenten weiterhin. **+**, die Chips für Modell und Modus und die runde Schaltfläche
bleiben vollständig.

### Erwähnungen, Anhänge und Befehle

Wie im Agent-Panel der IDE:

- Tippen Sie `@`, um eine der Dateien oder eines der Symbole des Sitzungsordners oder seine Git-Änderungen
  zu erwähnen; der Agent bekommt, was Sie erwähnen, mit dem Prompt. Das erste `@` in einem
  Ordner liest diesen ein, daher dauert ein großer Ordner einen Moment; währenddessen sagt die Liste
  **Dateien in … werden gesucht**. Eine Sitzung ohne Ordner hat nichts zu
  erwähnen: Die Liste sagt es, und Sie hängen stattdessen Dateien an.
- Wählen Sie **+ → Dateien anhängen…** oder **+ → Bild anhängen…**, fügen Sie Dateien oder ein
  Bild (einen Screenshot) ein, oder ziehen Sie Dateien oder ein Bild aus einem Webbrowser auf das
  Feld, um sie anzuhängen. Ein Bild erscheint als Vorschaubild über dem Feld (klicken Sie darauf, um
  es ganz zu sehen), jede andere Datei als Chip; × oder Backspace in einem leeren Feld nimmt
  das letzte wieder weg. Der Prompt im Verlauf sagt, was mit ihm ging, und zeigt ein
  angehängtes Bild als Vorschaubild.
- Tippen Sie `/` zuerst für die eigenen Befehle von Editora: `/new` (eine neue Sitzung), `/side`
  (eine Nebensitzung aus dieser), `/model`, `/mode`, `/review` und `/undo`
  (die Änderungen des letzten Zugs), `/rewind` (zu einem früheren Prompt) und `/copy` (die
  letzte Antwort). Die eigenen Befehle des Agenten folgen (etwa `/compact` von Claude Code).
  Bis der Agent gestartet ist und sie angeboten hat, sagt es die letzte Zeile der Liste.
- ↑ in einem leeren Feld holt Ihre früheren Prompts in dieser Sitzung zurück.

### Die Warteschlange

Tippen Sie, während der Agent arbeitet, wird die runde Schaltfläche zu **Einreihen**: Drücken Sie sie
oder Enter, und der Prompt wartet in einer Warteschlange über der Karte, je eine kompakte Zeile
(der Prompt auf eine Zeile gekürzt; fahren Sie darüber für den ganzen). Er geht, wenn der Zug
endet, einer nach dem anderen, in Reihenfolge. Jeder eingereihte Prompt hat
**Jetzt senden** (den Zug stoppen und diesen zuerst senden), **Bearbeiten** (zurück ins
Feld) und **Entfernen**.

**Während des Zuges senden.** In einer Claude-Code-Sitzung hat ein eingereihter Prompt außerdem
**Während des Zuges senden**, solange ein Zug läuft. Der Prompt geht sofort an den Agenten,
ohne ihn zu stoppen: Der Agent nimmt ihn bei seinem nächsten Schritt auf (etwa nach dem Werkzeug, das er
gerade ausführt), und der Zug geht damit weiter. Der Verlauf zeigt ihn als Ihren
Prompt, markiert mit **Während des Zuges gesendet**, und die Antwort des Agenten folgt ihm. Was
Sie angehängt oder erwähnt haben, geht mit, wie bei jedem Prompt. Endet der Zug,
bevor der Agent ihn aufnimmt, geht der Prompt zurück an den Anfang der Warteschlange und wird
als nächster Zug gesendet. Ein während eines Zuges gesendeter Prompt ist Teil dieses Zuges: Spulen Sie
zum eigenen Prompt des Zuges zurück, um ihn zurückzunehmen. Von der Tastatur aus tut **Sitzung: Ersten
eingereihten Prompt während des Zuges senden** in der Befehlspalette dasselbe für
den ersten eingereihten Prompt.

Damit Enter das für jeden Prompt tut, den Sie senden, während ein Zug läuft, setzen Sie
**Einstellungen → KI-Agent → ADE-Sitzungen → Während ein Zug läuft, Eingabe** auf **Sendet ihn während des
Zuges** (der Standard ist **Reiht den Prompt ein**). Andere Agenten können keinen
Prompt während eines Zuges annehmen: Ihre eingereihten Prompts haben kein **Während des Zuges senden**,
der Tooltip von **Jetzt senden** sagt, warum, und Enter reiht immer ein.

**Stopp** (die runde Schaltfläche bei leerem Feld, oder Esc) hält die Warteschlange an: Der Zug endet, die eingereihten Prompts bleiben,
und **Warteschlange angehalten** erscheint über ihnen; nichts wird gesendet. Ein fehlgeschlagener Zug hält
die Warteschlange ebenfalls an, da das, was Sie eingereiht haben, auf ihm aufbauen kann. Um weiterzumachen, drücken Sie **Jetzt
senden** bei einem Prompt, was ihn und dann den Rest sendet, oder senden Sie einen neuen Prompt aus dem
Feld, der zuerst geht, und die Warteschlange folgt. **Bearbeiten** und **Entfernen** funktionieren,
während sie angehalten ist.

Hat der Agent gestoppt, wartet die Warteschlange auf Sie: **Jetzt
senden** setzt den Prompt zurück ins Feld und startet den Agenten wieder, und Enter
sendet ihn.

Die Warteschlange wird mit der Sitzung aufbewahrt. Schließen Sie die ADE (oder Editora) mit eingereihten
Prompts, und sie sind wieder da, wenn Sie die Sitzung erneut öffnen, angehalten unter
**Warteschlange angehalten**: Nach einem Neustart geht nichts von selbst. Die Prompts, die Sie gesendet haben,
werden ebenfalls aufbewahrt, sodass **Up** in einem leeren Feld sie weiterhin zurückholt.

### Komprimierung und Entscheidungen

Wenn sich der Kontext des Agenten füllt, *komprimiert* der Agent ihn: Er fasst das
bisherige Gespräch zusammen und macht mit der Zusammenfassung weiter. Der Verlauf zeigt mit einer
Trennlinie, wo das geschah: **Kontext komprimiert** (oder **Kontext mit /compact
komprimiert**, wenn Sie darum gebeten haben), mit der Zahl der Tokens, die der Kontext vorher
hatte, und dem Zeitpunkt. Claude Code und der Editora-Agent melden es beide.

Eine Zusammenfassung kann verlieren, was Sie entschieden haben. Daher führt die Sitzung eine eigene kurze
Liste **Entscheidungen**:

- die Antworten, die Sie auf die Fragen des Agenten gegeben haben,
- die Pläne, die Sie genehmigt oder zurückgeschickt haben,
- die Werkzeuge, die Sie dauerhaft erlaubt (**Immer erlauben**) oder abgelehnt haben,
- und jede Ihrer eigenen Nachrichten, die Sie anheften: Zeigen Sie auf einen Ihrer Prompts und drücken
  Sie die Schaltfläche zum Anheften in der Zeile darunter (oder klicken Sie mit rechts darauf und wählen Sie
  **An Entscheidungen anheften**).

Nach einer Komprimierung nimmt der nächste Prompt, den Sie senden, die Liste einmal zum Agenten mit,
vor Ihren Worten, und eine Zeile unter Ihrem Prompt sagt es. Der Prompt
danach geht allein. Die Liste behält ihre neuesten Entscheidungen innerhalb von 2.000
Zeichen; eine lange Nachricht wird beim Anheften gekürzt. Sie wird mit der Sitzung aufbewahrt
und übersteht so auch das Schließen der ADE.

Der Bereich [Plan](#plan) zeigt die Liste unter dem Plan, mit der Art jeder Entscheidung;
**×** nimmt eine heraus.

### Kontext und Verbrauch

Neben der runden Schaltfläche füllt sich ein kleiner Ring, während die Sitzung das Kontextfenster des Agenten
verwendet, bernsteinfarben ab 80 % und rot ab 95 %; sein Tooltip enthält den Anteil,
die Tokens und was die Sitzung gekostet hat, wenn der Agent es sagt.

Klicken Sie auf den Ring, oder führen Sie **Sitzung: Kontextnutzung anzeigen** (Sitzung → Agent) aus, um
zu sehen, was das Fenster füllt. Mit Claude Code bekommen Sie einen Balken und eine Zeile pro Teil,
wie sein Befehl `/context` sie auflistet: den Systemprompt, die Systemwerkzeuge, die MCP-Werkzeuge,
die Speicherdateien, die Skills, die Nachrichten, den für das Komprimieren freigehaltenen Puffer
und den freien Platz, jeweils mit seinen Tokens und seinem Anteil. Eine neue Sitzung zeigt
sie vor Ihrem ersten Prompt, und sie werden nach jedem Zug erneut gelesen. Andere
Agenten melden nur die Summe. Drücken Sie Esc oder klicken Sie woandershin, um es zu schließen.

### Claude-Nutzungslimits

Mit Claude Code zeigt der Fuß der Seitenleiste, wie viel Ihres Claude-Plans
verbraucht ist, wie es Claude Code Desktop tut: das **5-Stunden-Limit** (*5 Std.*) und das
**Wochenlimit** (*Woche*), jeweils als Anteil. Das sind die Limits von Claude, nicht die
Sitzungen der ADE. Klicken Sie darauf, oder drücken Sie Enter darauf, für eine Zeile pro Limit mit ihrem
Balken und wann es sich zurücksetzt, die Zeit, zu der die Zahlen gelesen wurden, und ob zusätzliche
Nutzung an ist.

Über einer Warnschwelle werden die Zahlen bernsteinfarben, und in einer Claude-Code-Sitzung
sagt eine Zeile über dem Eingabefeld, wie viel von welchem Limit verbraucht ist und wann es sich
zurücksetzt („Claude-Plan: 91 % vom Wochenlimit genutzt“); am Limit werden sie
rot, und die Zeile sagt, dass das Limit erreicht ist („Claude-Plan: 5-Stunden-Limit
erreicht“). Sitzungen anderer Agenten zeigen keine solche Zeile: Die Limits sind die von Claude.

Die Zahlen kommen mit den eigenen Antworten von Claude Code, daher fragt Editora Ihr Konto
dafür nichts weiter. Sie erscheinen, sobald eine Claude-Code-Sitzung oder KI-Aktion
geantwortet hat, seit Editora gestartet ist, und andere Agenten tragen nichts dazu bei.

### Modus und Modell

In der Chipzeile des Eingabefelds zeigen zwei Chips das **Modell** und den **Modus** der Sitzung. Der Modus
sagt, wie weit der Agent gehen darf, ohne zu fragen: Bei Claude Code fragt **Fragen**
vor jeder Änderung und jedem Befehl, **Bearbeiten** ändert Dateien ohne Nachfrage,
**Plan** schaut nur und plant, und **Auto** entscheidet jede Berechtigung selbst.
Andere Agenten listen ihre eigenen Modi und Modelle. Klicken Sie auf einen Chip, oder gehen Sie mit Tab hin und
drücken Space, um einen anderen zu wählen; der Chip folgt, wenn der Agent von
selbst wechselt (etwa nachdem Sie einen Plan genehmigt haben).

- **Modus wählen…** (`Ctrl+Alt+.`, `⌥⌘.` auf einem Mac) und **Modell wählen…** öffnen dieselben
  Auswahlen in einer Auswahlliste; **Nächster Modus** (`Ctrl+Alt+Shift+M`, `⌥⇧⌘M`) geht zum
  nächsten Modus, wie es Shift+Tab in Claude Code tut. Sie stehen unter **Sitzung →
  Agent**. Shift+Tab selbst bewegt den Fokus weiterhin zurück.
- Ein Modus, der Freigabefragen überspringt (Auto, bypass), erscheint bernsteinfarben mit ⚠: Der
  Agent handelt, ohne Sie zu fragen.
- Bietet der Agent eine Denkstufe an, wählt ein dritter Chip, **Aufwand** (er lautet etwa
  **Aufwand: Hoch**), sie.
  Bei Claude Code listet er die Stufen, die das Modell der Sitzung unterstützt (**Niedrig**,
  **Mittel**, **Hoch**, **Sehr hoch**, **Maximal**), nach **Standard**, der eigenen Stufe von Claude
  Code für das Modell. Eine Wahl wirkt ab der nächsten Anfrage des Agenten, und die
  Sitzung behält sie: Öffnen Sie sie wieder, beginnt Claude Code mit
  derselben Stufe.
- Ein Modus oder Modell, das der Agent verwendet, aber nicht auflistet, wird als dessen eigenes angezeigt.
- Jede Sitzung behält ihren eigenen Modus und ihr eigenes Modell, auf beiden Seiten der geteilten Ansicht
  und nachdem Sie Editora beendet und wieder gestartet haben.
- Eine Sitzung, deren Agent ruht ([ruhend](#idle-sessions)), bietet weiterhin an, was
  ihr Agent zuletzt angeboten hat; Ihre Wahl gilt, wenn der Agent zurückkommt, bevor
  Ihr nächster Prompt ihn erreicht.
- Gibt es nichts zu wählen (der Agent bietet keine Modi an, oder er ist noch nicht gelaufen
  und Editora weiß nichts über ihn), ist der Chip ausgegraut, und sein Tooltip sagt,
  warum.

Im Verlauf scrollen Page Up und Page Down, und `Ctrl+Home` und
`Ctrl+End` (`⌘` auf einem Mac) gehen an den Anfang und das Ende. Nach oben scrollen hält den
Verlauf davon ab, neuem Text zu folgen; zurück ans Ende gehen oder einen Prompt senden
setzt das wieder in Gang. Während Sie weiter oben lesen und mehr ankommt, erscheint **↓ Neueste**
unten rechts; es wird bernsteinfarben, **↓ Wartet auf Sie**, wenn eine
Berechtigung oder ein Plan auf Sie wartet, und die Ansicht bleibt, wo Sie lesen.
Klicken Sie darauf, oder drücken Sie Enter darauf, um ans Ende zu gehen. Eine sehr lange Sitzung behält ihre
neuesten Züge im Blick; ihre erste Zeile sagt dann, dass die früheren nicht gezeigt werden,
und **Sitzungen durchsuchen** findet sie im Protokoll.

#### Züge

Jeder Zug einer Sitzung liest sich in vier Teilen, in einer Spalte etwa so breit wie eine
Seite:

1. **Ihr Prompt**, als Sprechblase rechts.
2. **Was der Agent getan hat**, als eine Zeile. Während der Zug läuft, sagt die Zeile unter
   dem Verlauf, was der Agent gerade tut, wie lange der Zug schon läuft
   und wie viele Schritte er gebraucht hat (*README.md wird bearbeitet · 0:07 · 3 Schritte*), oder
   *Wartet auf Sie*, solange eine Berechtigung oder ein Plan auf Ihre Antwort wartet. Sobald
   der Zug endet, sagt die Zeile, was er getan hat, zum Beispiel *41 s gearbeitet · 3 Dateien
   gelesen · `mvn test` ausgeführt · 1 Datei bearbeitet*. Klicken Sie auf die Zeile, oder gehen Sie mit Tab hin und
   drücken Sie Enter oder Space, um die Werkzeugaufrufe, Gedanken und Subagenten des Agenten
   darunter zu sehen; tun Sie es erneut, um sie einzuklappen.
3. **Die Antwort des Agenten.**
4. **Eine Fußzeile**: ein Chip für jede Datei, die der Zug geändert hat, mit den hinzugefügten
   und entfernten Zeilen, dann **Prüfen**, **Rückgängig**, ob die Änderung geprüft wurde (siehe
   [Geprüft oder nicht geprüft](#checked-or-not-verified)), wie lange der Zug gedauert hat, und eine
   Schaltfläche zum Kopieren der Antwort. Klicken Sie auf einen Chip, um die Änderung dieser Datei aus diesem Zug
   im Bereich [Diff](#diff) zu sehen.

Ist einer der Schritte des Agenten fehlgeschlagen, zeigt die Zeile ✗ und sagt es, und die
Schritte bleiben beim fehlgeschlagenen offen. Um die Schritte jedes Zugs offen zu sehen, während
er läuft und danach, schalten Sie **Arbeit des Agenten immer aufklappen** unter **Einstellungen →
KI-Agent → ADE-Sitzungen** ein. **Transkriptansicht Jeder Schritt** zeigt sie ebenfalls alle
offen.

Ein langer Prompt (über 15 Zeilen oder 2.000 Zeichen) zeigt seine ersten Zeilen, mit
**Den ganzen Prompt zeigen** darunter, und **Prompt einklappen** klappt ihn wieder ein.

Der Link einer Datei im Verlauf (in der Karte eines Werkzeugs oder einer Antwort) zeigt diese Datei
im Bereich [Diff](#diff), wenn der Agent sie geändert und Sie sie noch nicht geprüft
haben; jede andere Datei öffnet sich in einem IDE-Fenster. Shift+Klick oder Shift+Enter
öffnet sie immer in einem IDE-Fenster. Ein Zug, der viele Dateien geändert hat, zeigt die
ersten acht Chips in seiner Fußzeile, dann **+N weitere**, was den Rest zeigt.

Code im Verlauf steht in den Syntaxfarben Ihres Editor-Designs: die Zeilen, die eine
Write- oder Edit-Karte zeigt (in der Sprache der Datei, entfernte Zeilen ebenfalls, jede weiterhin
mit `+` oder `-` markiert), ein Codeblock in einer Antwort (nach seiner Sprachangabe; einer ohne
Angabe nur, wenn er eindeutig JSON, XML oder HTML ist) und die Ausgabe eines Werkzeugs, wenn sie
JSON, XML oder HTML ist. Alles andere bleibt schlicht, ebenso ein sehr langer Block,
bis er vollständig ist.

Zeigen Sie auf einen Prompt oder eine Antwort (oder gehen Sie mit Tab hin), um die Zeile darunter zu zeigen: wann
sie gesendet wurde (zeigen Sie auf die Uhrzeit für das volle Datum), **Kopieren** und bei einem Prompt
**In den Eingabebereich kopieren** (setzt seinen Text ins Eingabefeld, hinter das, was Sie
geschrieben haben) und **↶** (siehe [Bis zu einem Prompt zurückspulen](#rewinding-to-a-prompt)). Eine
wieder geöffnete Sitzung behält ihre Zeiten; eine, die ihr Agent erneut abgespielt hat, zeigt sie für
die Prompts, die er zuordnen kann.

Während ein Zug läuft, ist die aktuelle Aufgabenliste des Agenten über dem Verlauf angeheftet
(*Aufgaben · 2 von 4*), und sie klappt auf eine Zeile zusammen, wenn der Zug endet.

Hat der Agent einen Plan, den Sie genehmigen sollen, zeigt der Verlauf ihn auf einer
**Plankarte**: den Plan selbst (die ersten 20 Zeilen, abgeschnitten, wo ein Absatz, ein
Listenpunkt oder ein Codeblock endet, mit **Den ganzen Plan zeigen** bei einem längeren
und **Plan einklappen**, um ihn wieder einzuklappen), dann **Umsetzen**, **Nur genehmigen**, **Ablehnen**
und **Plan öffnen**. Ein Agent, der in eigenen Worten fragt, wie Claude Code es tut,
hat diese Antworten unter **Mehr**. Ein im Planmodus geschriebener Plan ist die Antwort
direkt über der Karte. Sobald Sie antworten, verschwinden die Schaltflächen, und die Karte sagt, was
aus dem Plan wurde (*Der Agent setzt ihn um*, *Ihr nächster Prompt startet die
Arbeit*, *Plan abgelehnt*); der Plan bleibt dort zum erneuten Lesen. Der Plan wartet, bis Sie
ihn beantworten, auch während Sie eine andere Sitzung ansehen, und der Agent wird
in der Zwischenzeit nicht gestoppt. Die Wahl eines anderen Modus im Eingabefeld zählt ebenfalls als Antwort. Jeder Zug, der Dateien geändert hat, endet mit einer Zusammenfassung: **Alle
behalten** markiert jede Datei als geprüft, **Prüfen** öffnet den Bereich [Diff](#diff) auf
diesem Zug, **Rückgängig** setzt die Dateien des Zugs zurück (nach Rückfrage und mit Nennung späterer
Züge, die dieselben Dateien geändert haben: Eine offene Datei bekommt eine rückgängig machbare Änderung, eine
geschlossene Datei wird auf die Festplatte geschrieben, nachdem zuerst eine Kopie im Lokalen Verlauf angelegt wurde), und
**Alle speichern** speichert die Dateien, die ein IDE-Fenster
mit ungespeicherten Änderungen offen hat.

#### Geprüft oder nicht geprüft

Ein Zug, der Code geändert hat, sagt in seiner Fußzeile, ob der Agent die
Änderung nach seiner letzten Bearbeitung geprüft hat:

- **✓ Geprüft**: Ein Build, ein Test, Diagnosen oder eine Browserprüfung liefen nach der
  letzten Bearbeitung und waren erfolgreich.
- **✗ Prüfungen fehlgeschlagen**: Die letzte solche Prüfung ist fehlgeschlagen.
- **○ Nicht geprüft**: Der Code hat sich geändert, und danach lief keine Prüfung.

Ein Zug, der nichts oder nur Dokumentation (Markdown, Text, eine README) geändert hat,
zeigt keinen Chip. Editora liest die eigenen Werkzeugaufrufe des Zugs: Befehle wie
`mvn test`, `npm test`, `pytest`, `go test`, `cargo test`, `gradle test` oder
`make test` sowie die Werkzeuge **test_results**, **get_diagnostics** und die Browser-Werkzeuge
von Editora. Zeigen Sie auf den Chip, um zu sehen, auf welcher Prüfung er beruht.

Sagt die Antwort des Agenten, die Arbeit sei fertig (*Tests bestehen*, *behoben*, *fertig*),
der Chip aber **Prüfungen fehlgeschlagen** oder **Nicht geprüft**, nimmt der Chip die
Akzentfarbe an, und der Rückblick bietet **Agenten um Prüfung bitten** an. Das legt eine
Nachricht ins Eingabefeld, die den Agenten bittet, seine Prüfungen auszuführen oder sich die
fehlgeschlagene anzusehen. Nichts wird gesendet, bis Sie es senden, und nichts wartet darauf:
Der Chip informiert Sie nur. Der Befehl **Sitzung: Agenten um Prüfung bitten** in
der Befehlspalette tut dasselbe.

### Bis zu einem Prompt zurückspulen

Zeigen Sie auf einen Ihrer Prompts im Verlauf und drücken Sie die Schaltfläche **↶** in
der Zeile darunter, oder klicken Sie mit rechts darauf und wählen Sie **Bis hierher zurückspulen…**, um rückgängig zu machen, was der Agent ab
diesem Prompt getan hat. Von der Tastatur aus drücken Sie die Menütaste oder Shift+F10 im
Verlauf: Das öffnet dieses Menü für den neuesten Prompt auf dem Bildschirm oder für die Karte,
zu der Sie sich mit `Alt+↑` und `Alt+↓` bewegt haben. **Sitzung → Plan und Zug → Zurückspulen…** tut dasselbe für jeden
Prompt: Es listet die Prompts auf, die Sie noch zurückspulen können, den neuesten zuerst, damit Sie
einen wählen.

- Die Dateien, die der Zug dieses Prompts und jeder spätere Zug geändert haben, kehren in den Zustand
  vor diesem Zug zurück. Dateien, die der Agent nicht geändert hat, werden nicht angefasst.
- Zuerst listet eine Frage jede Datei auf, benannt vom Ordner der Sitzung aus, und was
  mit ihr passiert. Nichts ändert sich, bis Sie **Zurückspulen und bearbeiten** wählen.
- Eine Datei, die Sie bearbeitet haben, nachdem der Agent sie verlassen hat, kehrt zu ihrer Kopie im Lokalen Verlauf
  von vor diesem Zug zurück, und die Frage sagt, dass Ihre Änderungen seitdem
  ersetzt werden. Eine Datei, die der Agent angelegt hat, bleibt für Sie zum Löschen liegen.
- Eine offene Datei wird als eine Änderung zurückgesetzt, die Sie rückgängig machen können. Eine geschlossene Datei bekommt
  zuerst eine Kopie im Lokalen Verlauf.
- In einem Git-Repository legt Editora außerdem zu Beginn jedes Zugs einen Schnappschuss der Dateien der Sitzung
  an. Eine Datei, die der Agent geändert hat, ohne dass Editora es gesehen hat (mit einem
  Shell-Befehl wie `sed -i` oder `npm install` oder durch einen Agenten, der Dateien selbst
  schreibt), kehrt zu diesem Schnappschuss zurück, und eine Datei, die er in diesen Zügen angelegt hat, wird
  entfernt. Ignorierte Dateien (die in `.gitignore`) sind nicht in den Schnappschüssen und
  bleiben, wie sie sind. Die Schnappschüsse berühren nie Ihren Branch, Ihre gestageten
  Änderungen oder Ihren Stash, und sie werden gelöscht, wenn Sie die Sitzung archivieren oder
  löschen.
- Die zurückgespulten Prompts werden mit **↶ Zurückgespult** markiert, und der erste kommt zurück
  ins Eingabefeld, sodass Sie ihn bearbeiten und erneut senden können.
- Konnten einige Dateien nicht zurückgesetzt werden (eine, in die Sie inzwischen getippt haben), sagt der
  Verlauf, welche, und die Prompts werden nicht markiert: Führen Sie **Bis hierher
  zurückspulen…** erneut für den Rest aus.

**In einer Claude-Code-Sitzung** bietet die Frage zwei Antworten an:

- **Dateien und Unterhaltung** (der Standard) setzt die Dateien zurück und nimmt den
  Agenten ebenfalls zurück: Er vergisst diese Züge, als wären sie nicht gelaufen. Der
  Verlauf sagt **Auch die Unterhaltung des Agenten wurde zurückgespult**. Eine Sitzung, deren
  Agent im Ruhezustand beendet wurde, wird beim Fortsetzen zurückgespult.
- **Nur Dateien** setzt die Dateien zurück und lässt den Agenten sich an die Züge erinnern,
  wie bei anderen Agenten.

**Bei anderen Agenten** (und bei **Nur Dateien**) vergisst der Agent diese Züge nicht:
Diese Agenten haben keine Möglichkeit, sie zurückzunehmen. Ihr nächster Prompt sagt ihm,
welche Dateien zurückgesetzt wurden, und dieser Hinweis erscheint unter dem Prompt. Während ein Zug läuft, ist **↶** ausgegraut, und sein Tooltip sagt, warum: Stoppen Sie
zuerst den Zug, oder lassen Sie ihn enden. Ein Prompt, der lief, bevor die Sitzung in
diesem Fenster geöffnet wurde (einer, den ihr Protokoll oder ihr Agent erneut zeigt), hat kein **↶**: Editora hat
keine Aufzeichnung darüber, was er geändert hat.

### Einen Prompt bearbeiten und erneut ausführen

**Bearbeiten und erneut ausführen…** in der Zeile eines Prompts (oder in seinem Kontextmenü) erledigt ein Zurückspulen
und einen neuen Prompt in einem Schritt. Die Karte des Prompts wird zu einem Editor mit
ihrem Text. Ändern Sie ihn und drücken Sie **Enter** (**Shift+Enter** beginnt eine neue Zeile,
**Esc** stellt die Karte wieder her). Nichts wird zurückgespult, bevor Sie Enter drücken.

- Die Dateien werden so zurückgesetzt, wie **Bis hierher zurückspulen…** sie zurücksetzt. Würde sich eine
  Datei ändern, wird zuerst dieselbe Liste von Dateien gezeigt; würde sich keine ändern, wird keine
  Frage gestellt.
- In einer Claude-Code-Sitzung geht auch die Unterhaltung des Agenten zurück: Es gibt keine
  Wahl zu treffen, da das erneute Ausführen eines Prompts bedeutet, dass sein Zug nie stattgefunden hat. Bei
  anderen Agenten trägt der bearbeitete Prompt den Hinweis, der sagt, was zurückgesetzt
  wurde, und die Zeile unter dem Editor sagt es.
- Können die Dateien nicht zurückgesetzt werden oder antworten Sie mit Nein, wartet Ihr bearbeiteter Text im
  Eingabefeld, ungesendet.

### Eine Sitzung von einem Zug abzweigen

**Von hier abzweigen** in der Zeile eines Prompts (oder **Von hier abzweigen** in seinem
Kontextmenü) beginnt eine neue Sitzung so, wie diese war, als dieser Zug endete. Es wird
angeboten, sobald der Zug geendet hat.

- In einem Git-Repository bekommt die neue Sitzung einen eigenen Worktree, abgezweigt vom
  Branch, auf dem diese Sitzung arbeitet. Ihre Dateien werden so gemacht, wie sie am Ende
  dieses Zugs waren (aus dem Schnappschuss des Zugs), gezeigt als nicht committete Änderungen. Änderungen,
  die seitdem gemacht wurden, hier oder von späteren Zügen, sind nicht in der Abzweigung. Ohne einen Schnappschuss
  dieses Zugs hat der Worktree den letzten Commit seines Branches, und der Verlauf sagt
  es. Außerhalb eines Git-Repositorys arbeitet die Abzweigung im selben Ordner.
- In einer Claude-Code-Sitzung beginnt der Agent der neuen Sitzung mit der Unterhaltung dieser Sitzung
  bis zum Ende dieses Zugs, als seiner eigenen. Andere Agenten können
  keine Unterhaltung kopieren: Die früheren Prompts und Antworten (ihre letzten 6.000
  Zeichen) gehen als Hinweis mit Ihrem ersten Prompt, und der Verlauf sagt es.
- Die Abzweigung wartet auf Ihren ersten Prompt, mit demselben Agenten, Modell und Modus.

### Die Schaltflächen des Rückblicks

Wenn ein Zug endet, schließt seine Fußzeile den Verlauf ab. Über der Fußzeile des letzten
Zugs sagt ein Rückblick, was die Fußzeile nicht sagt: dass der Zug fehlgeschlagen ist, wie viele seiner
Aufgaben erledigt sind und wie Sie seinen Plan beantwortet haben. Der nächste Prompt nimmt den
Rückblick weg; jeder Zug behält seine Fußzeile.

Jede Schaltfläche auf der Plankarte und in der Fußzeile ist auch ein Befehl in der
Befehlspalette und im Menü **Sitzung**: **Plan umsetzen**, **Plan nur
genehmigen**, **Plan ablehnen…**, **Plan öffnen**, **Letzten Zug
prüfen**, **Letzten Zug rückgängig machen…** und **Fehlgeschlagenen Zug erneut versuchen**. Die Palette hat außerdem
**Rückblick-Aktion 1 ausführen** und **Rückblick-Aktion 2 ausführen**, die erste
und zweite Schaltfläche des Rückblicks (**Prüfen** und **Rückgängig** des letzten Zugs, wenn der Agent
keine eigenen anbietet). **Plan
umsetzen** (`Ctrl+Alt+Shift+I`) und **Plan ablehnen…** (`Ctrl+Alt+Shift+X`) haben
Tasten; die anderen haben keine eigenen, und Sie können ihnen in Ihrer
[Tastenbelegung](/docs/keymaps) welche geben. Solange eine
Karte nicht angezeigt wird, sind ihre Befehle ausgegraut und sagen, warum.

Ein Agent kann stattdessen eine Frage und bis zu zwei eigene Schaltflächen anbieten. Er
tut das, indem er seine Antwort mit einem Kommentar beendet, den der Verlauf nicht zeigt:

```text
<!-- editora:ask {"question": "Run the tests now?", "buttons": [
  {"label": "Yes, run them", "reply": "Yes, run the tests."},
  {"label": "Open Diff", "command": "tool.adeDiff"}]} -->
```

Zeigen Sie auf eine Schaltfläche, um zu sehen, was sie sendet oder öffnet. Eine Schaltfläche mit **reply**, deren
Text ihre Beschriftung ist, sendet ihn als Ihren nächsten Prompt. Eine, deren Text mehr sagt als
ihre Beschriftung, setzt den Text stattdessen ins Eingabefeld, damit Sie ihn lesen und
Enter drücken. Eine Schaltfläche mit **command** zeigt einen der Seitenbereiche: Diff
(`tool.adeDiff`), PR (`tool.adePr`), Ausführen (`tool.adeRunTest`), Plan, Terminal,
Dateien oder Probleme. Oder sie öffnet eines hiervon, genau wie ihr Menüeintrag:

| Befehl | Schaltfläche | Was sie öffnet |
| --- | --- | --- |
| `ade.commit` | Committen… | Die Frage [Committen](#committing) |
| `ade.openPr` | PR öffnen… | Die Frage [PR öffnen](#pr) |
| `ade.session.merge` | In Basis mergen… | Die Frage [In Basis mergen](#taking-the-work-back) |
| `ade.pr.fixChecks` | Checks beheben | Einen Prompt zu den fehlgeschlagenen Checks, im Eingabefeld, nicht gesendet |
| `ade.archiveSession` | Sitzung archivieren | Archivieren, mit Rückgängig in der Statusleiste |
| `ade.newSideSession` | Neue Nebensitzung… | Den Dialog [Neue Nebensitzung](#side-sessions) |

Jede davon fragt Sie, bevor sich etwas ändert, und die Schaltfläche zeigt
den eigenen Namen von Editora dafür, wie auch immer der Agent sie genannt hat. Eine, die
gerade nicht wirken kann (der Agent arbeitet noch, die Sitzung hat keinen Pull Request oder keinen
Worktree), ist ausgegraut, und das Zeigen darauf sagt, warum. Ein Agent, der
eine Korrektur fertiggestellt hat, könnte zum Beispiel so enden:

```text
<!-- editora:ask {"question": "Commit the fix?", "buttons": [
  {"label": "Commit", "command": "ade.commit"},
  {"label": "Open Diff", "command": "tool.adeDiff"}]} -->
```

Der Kasten zeigt jeden anderen Befehl als einfachen Text und führt ihn nie aus: Pushen,
Cherry-Pick und Löschen sind nie Schaltflächen. Agenten in der ADE, die die
Werkzeuge von Editora verwenden, erfahren von diesen Schaltflächen. Bei anderen Agenten bitten Sie in
der `AGENTS.md` oder `CLAUDE.md` des Projekts darum.

## Subagenten

Manche Agenten geben Teile einer Aufgabe an Subagenten ab (zum Beispiel das Werkzeug `Agent` von Claude Code),
einen oder mehrere gleichzeitig, manchmal im Hintergrund. Jeder ist eine
Karte im Verlauf an der Stelle, an der der Agent ihn gestartet hat, eingeklappt:

- Ihr Kopf sagt **Agent**, den Namen des Subagenten und was er tut (weggelassen, wenn
  der Name schon damit beginnt), wie viele Schritte er gebraucht und wie lange er
  gearbeitet hat. Die Zeit, die er auf Ihre Antwort gewartet hat, wird nicht gezählt.
- Während er läuft, zeigt die Zeile unter dem Kopf seinen neuesten Schritt, und **Stoppen**
  stoppt nur diesen Subagenten (wenn der Agent Sie lässt); ein Bildschirmleser hört
  *Subagent … stoppen* mit seinem Namen.
- Sobald er endet, zeigt die Zeile den Anfang seines Berichts, die Antwort, die der Agent
  zurückbekommen hat.

Klicken Sie auf den Kopf, oder drücken Sie **Enter** oder **Space** darauf, um die Karte zu öffnen;
**Right** öffnet sie und **Left** klappt sie ein. Offen listet sie die eigenen
Schritte des Subagenten darunter auf, eingerückt, und eine eingeklappte Zeile **Nachrichten** mit dem, was er geschrieben hat,
als formatierter Text gezeigt. Sobald er endet, endet die offene Karte mit seinem **Bericht**,
lange eingeklappt, und **Kopieren** auf der Karte kopiert den Bericht.
Im Verlauf bewegen Sie die Tastatur mit `Alt+↑` und `Alt+↓` zu einer Karte und
verwenden dann dieselben Tasten. Die Schritte eines Subagenten erscheinen nie als die eigenen des Agenten.

Das Agent-Panel des IDE-Fensters zeigt dieselbe Karte, nur eingeklappt, mit **Schritte im
ADE zeigen**, was die ADE öffnet.

## Freigaben

Will der Agent einen Befehl ausführen, eine Datei ändern oder ein Werkzeug verwenden, das eine
Erlaubnis braucht, zeigt die Sitzung **!**, und die Anfrage dockt oben am
Eingabefeld an, bernsteinfarben, bis Sie antworten: *`mvn test` erlauben?*, mit **Einmal erlauben**,
**Erlauben…** und **Ablehnen**. Fragt einer der Subagenten des Agenten (zum Beispiel das Werkzeug
`Agent` von Claude Code), nennt die Zeile darunter den Subagenten:
*Subagent „Check the tests“*. Warten mehrere, zeigt das Dock die älteste
und sagt *1 von 3 wartend*; ↑ und ↓ (oder die kleinen Pfeile des Docks) gehen zwischen
ihnen hin und her. Wählen Sie, wie lange die Antwort gilt:

- **Einmal erlauben** (oder Enter im leeren Eingabefeld): nur diese Anfrage.
- **Erlauben… → Für diese Sitzung erlauben**: bis der Agent dieser Sitzung stoppt (sein Agent
  beendet sich, Sie archivieren die Sitzung oder Sie schließen das Fenster). Andere Sitzungen fragen weiterhin.
- **Erlauben… → In diesem Projekt immer erlauben**: für jede Sitzung in diesem Projekt, in der ADE
  und in IDE-Fenstern gleichermaßen.

Bei einem Befehl deckt eine gemerkte Antwort das Programm und seinen Unterbefehl ab
(`git status` zu erlauben erlaubt nicht `git push`); das Menü **Erlauben…** sagt,
was sie abdeckt. **Ablehnen** oder Esc am Dock verweigert dieses eine Mal. Um mit einer
Begründung abzulehnen, tippen Sie sie ins Eingabefeld, während die Anfrage angedockt ist, und drücken Sie
Enter: Die Anfrage wird verweigert, und was Sie geschrieben haben, geht als Ihr nächster
Prompt an den Agenten. Dort, wo die Anfrage gestellt wurde, behält der Verlauf eine Zeile, die sagt,
was gefragt wurde, wie Sie geantwortet haben und wann (*✓ `mvn test` einmal erlaubt ·
14:02*). Die Regeln sind dieselben wie in der IDE, deren Panel KI-Agent die
Anfrage als Karte zeigt: siehe die Seite [KI-Agent](/docs/ai#ai-agent).

**Agent: Erlauben** (`Ctrl+Alt+Y`), **Agent: Für diese Sitzung erlauben**
(`Ctrl+Alt+Shift+Y`) und **Agent: Ablehnen** (`Ctrl+Alt+X`) beantworten die älteste wartende Anfrage
der offenen Sitzung, in der ADE und in einem IDE-Fenster gleichermaßen. Eine Anfrage,
die in einem Fenster beantwortet wurde, erscheint im anderen als beantwortet.

Um eine Antwort „Immer“ zurückzunehmen, öffnen Sie **Einstellungen → KI-Agent → Immer erlaubte
Anfragen** (aus einem IDE-Fenster) und **Entfernen** Sie sie; der Agent fragt wieder.

### Aktionen nach außen

Manche Befehle reichen über Ihren Rechner hinaus: einen Branch pushen, einen Pull Request öffnen oder
mergen, ein Release erstellen, ein Paket veröffentlichen, bereitstellen, E-Mails
senden. In der ADE fragen diese immer zuerst, **in jedem Modus, Auto eingeschlossen**,
und selbst wenn eine frühere Antwort den Befehl erlaubt hätte. Die Anfrage
dockt wie gewohnt an, mit einer Zeile darunter, die sagt, welche Art von Aktion es ist:
*↗ Aktion nach außen: Pushes auf andere Branches*. Ihr Menü **Erlauben…** bietet
**Pushes auf andere Branches in diesem Projekt immer erlauben** (oder die Klasse, in der der
Befehl liegt) statt „für diese Sitzung“ an; **Einstellungen → KI-Agent →
Immer erlaubte Anfragen** listet es, und **Entfernen** nimmt es zurück.

Den eigenen Branch der Sitzung zu pushen (den ihres Worktrees, wie mit
`git push -u origin HEAD`), fragt nicht. Ein Push auf jeden anderen Branch fragt, ebenso
`git push origin HEAD:main`, ein erzwungener Push, ein Tag oder jeder Push aus einer Sitzung,
die im Projektordner statt in ihrem eigenen Worktree arbeitet.

Editora liest jede Befehlszeile, verkettete Befehle eingeschlossen, aber nicht, was ein
Skript oder Alias ausführt. Claude Code, der Editora-Agent und Agenten, die vor
ihren Befehlen fragen, werden an der Karte angehalten. Ein Agent, der seine Befehle
ohne Nachfrage ausführt, wird nicht gestoppt: Der Zug zeigt stattdessen eine Zeile, *↗ Aktion nach außen
ohne Nachfrage ausgeführt (Pull Requests, Issues und Releases): gh release
create v1.0.0*.

### Fragen des Agenten

Claude Code bittet Sie manchmal um eine Wahl, bevor es weitermacht: welcher Ansatz
genommen werden soll, welche Dateien abzudecken sind. Seine Fragen docken oben am Eingabefeld an (im
Panel KI-Agent der IDE sind sie eine Karte), und die Sitzung wartet auf Sie, genau wie bei
einer Berechtigung: **!** in der Seitenleiste, **Braucht Sie**, eine Benachrichtigung, **Zur nächsten
wartenden Sitzung** und **↓ Wartet auf Sie** zählen sie alle.

Die Karte enthält eine bis vier Fragen, jede unter einer kurzen Überschrift. Wählen Sie eine
Antwort, oder so viele Sie möchten, wo die Karte **Beliebig viele wählen** sagt; oder
wählen Sie **Andere** und tippen Sie Ihre eigene. Hat der Agent mit seinen
Optionen eine Vorschau gesendet, erscheint die Vorschau der Option, auf der Sie stehen, darunter.

- ↑ und ↓ gehen von Option zu Option, Space wählt oder hakt die an, auf der Sie stehen,
  und Enter wählt sie und geht zur nächsten Frage weiter oder antwortet, sobald jede
  Frage eine Antwort hat. **Antworten** tut dasselbe mit der Maus.
- Esc, **Ablehnen** oder **Agent: Ablehnen** sagt dem Agenten, dass Sie nicht antworten werden;
  er macht ohne die Antworten weiter. **Agent: Erlauben** beantwortet nie eine Frage.
- Enter im leeren Eingabefeld oder `Alt+↑` und `Alt+↓` im Verlauf setzen
  Sie auf die erste Option. Text, der im Eingabefeld getippt und gesendet wird, lehnt die
  Fragen ab und geht als Ihre Antwort an den Agenten.
- Eine lange Reihe von Fragen macht das Dock höher, bis zu etwa 40 % des
  Verlaufs, und scrollt darin.

Dort, wo der Agent gefragt hat, behält der Verlauf eine Zeile mit dem, was Sie gewählt haben,
*✓ Beantwortet: Color: Blue · Tests: Unit, FX*. Eine geschlossene Sitzung zeigt sie
genauso.

### Wenn der Agent festzustecken scheint

Ein Agent dreht sich manchmal im Kreis: Er führt denselben Befehl wieder und
wieder aus oder liest und sucht, ohne voranzukommen. Die ADE beobachtet die Werkzeugaufrufe jedes
Agenten, während ein Zug läuft, und die Sitzung **scheint festzustecken**, wenn der
Agent Folgendes macht:

- denselben Aufruf (dasselbe Werkzeug mit denselben Argumenten) dreimal,
- denselben Aufruf, und er schlägt dreimal fehl, oder
- zwanzig Aufrufe in Folge, die keine Datei ändern und keine Datei lesen, die er nicht schon
  gelesen hatte.

Die ADE stoppt den Zug nie für Sie. Die Sitzung zeigt **!** mit *Scheint
festzustecken* in der Seitenleiste, zählt als auf Sie wartend (**Braucht Sie**, **Zur nächsten
wartenden Sitzung** und die Zahl der Wartenden), und eine Karte dockt oben am Eingabefeld an:

- **Anstoßen** sagt dem Agenten, was er tut, und bittet ihn, etwas anderes zu
  versuchen. Claude Code bekommt den Hinweis in dem Zug, der läuft; jeder andere Agent bekommt ihn
  als Ihren nächsten Prompt, in der Warteschlange, sobald der Zug endet.
- **Weiterlaufen lassen** blendet die Karte aus und beobachtet den Zug ab jetzt erneut.
- **Stoppen** stoppt den Zug, wie es die Stopp-Schaltfläche tut.

Die Karte blockiert das Eingabefeld nicht: Was Sie tippen und senden, geht wie gewohnt an den
Agenten. Der Editora-Agent hat seinen eigenen Schutz und stoppt einen Zug, der denselben
Aufruf fünfmal wiederholt.

## Seitenbereiche

Die Leiste am rechten Fensterrand hat eine Schaltfläche pro Bereich, in der Reihenfolge
ihrer Tasten: Diff, Plan, Terminal, Dateien, Ausführen, Probleme, PR, Vorschau, Verlauf
und Git (`Ctrl+Alt+1` … `9`, dann `0`), dann Debuggen, das keine eigene Taste
hat. Zeigen Sie auf eine Schaltfläche, um den Namen und die Taste ihres Bereichs zu sehen. Drücken Sie
eine, um diesen Bereich zu zeigen und hineinzuwechseln; drücken Sie die
Schaltfläche des angezeigten Bereichs, um die Spalte auszublenden und zum Verlauf zurückzukehren. Das
**×** in der Titelzeile des Bereichs blendet ihn ebenfalls aus. Die Taste eines Bereichs wechselt hinein, wenn er
angezeigt wird, die Tastatur aber woanders ist, und blendet ihn aus, wenn die Tastatur schon
darin ist. **Fenster → Seitenbereiche** und die Befehlspalette (**Seitenbereich: Diff**,
**Seitenbereich: Plan**, …) tun dasselbe. Die Bereiche folgen der im
Verlauf offenen Sitzung; die Ordnerbereiche folgen dem Ordner, in dem sie arbeitet (ihrem Worktree,
sonst ihrem Projekt).

Der Seitenbereich ist geschlossen, bis Sie ihn öffnen, und er öffnet sich nie von selbst, wenn
der Agent eine Datei ändert oder etwas ausführt. Stattdessen tragen die Schaltflächen der
Leiste, solange er geschlossen ist, Abzeichen zu der Sitzung, die Sie ansehen:

- **Diff**: wie viele Dateien der Agent geändert hat, die Sie noch nicht behalten haben.
- **Probleme**: wie viele Fehler und Warnungen die Sprachserver in den
  Dateien gefunden haben, die diese Sitzung geändert hat; bernsteinfarben bei Warnungen, rot, sobald es einen Fehler gibt.
- **Ausführen**: ein grüner Punkt, während der Agent einen Befehl ausführt oder die Tests des Ordners laufen;
  sonst, bernsteinfarben, wie viele Zeilen die Sitzung geändert hat, von denen der
  Abdeckungsbericht des Ordners sagt, dass kein Test sie ausgeführt hat ([Ungetestete Änderungen](#untested-changes)).
- **PR**: ein Punkt für die Checks des Pull Requests: grün, wenn sie bestehen, bernsteinfarben, während
  sie laufen, rot, wenn einer fehlschlägt.
- **Plan**: wie viele Aufgaben des Plans erledigt sind, als *2/5*.
- **Git**: worauf der Branch wartet. Eine rote Zahl der Konflikte; sonst ein
  bernsteinfarbener Punkt, während ein Merge oder Rebase läuft; sonst die Commits zum Pushen,
  als *↑2* (*↑2↓1* bernsteinfarben, wenn es auch Commits zum Pullen gibt, *↓1*, wenn es
  nur solche gibt). Nichts, wenn der Branch auf dem Stand des Branches ist, dem er
  folgt.
- **Debuggen**: ein grüner Punkt, während im Ordner eine Debug-Sitzung läuft, bernsteinfarben,
  während eine angehalten ist.

Der Tooltip der Schaltfläche sagt dasselbe in Worten. Jede Sitzung merkt sich ihren eigenen
Seitenbereich: ob er offen war, welcher Bereich und wie breit. Wechseln Sie die Sitzung, und
jede kommt so zurück, wie Sie sie verlassen haben; eine neue Sitzung beginnt mit geschlossenem Bereich.

In einem Fenster, das schmaler als 1.100 Pixel ist, liegt der Seitenbereich von rechts über dem Verlauf,
statt ihn zu verdrängen. **Esc** oder ein Klick außerhalb schließt
ihn (in den Bereichen Terminal und Vorschau geht Esc zuerst an die Shell oder die Seite).
Verbreitern Sie das Fenster, und er sitzt wieder neben dem Verlauf.

Ein Bereich, in dem noch nichts steht, bietet an, was als Nächstes zu tun ist: Der Bereich Ausführen hat vor jedem
Lauf **Tests ausführen** und, wenn das Projekt eine Ausführungskonfiguration hat, die die ADE
starten kann (oder ein IDE-Fenster auf dem Ordner), **App ausführen**; der Bereich PR bietet **PR öffnen…** an, sobald der
Branch der Sitzung Commits hat; Vorschau setzt die Tasten in sein Adressfeld und bietet die
Adresse einer App an, die aus dem Ordner läuft.

Der Agent der Sitzung, die Sie ansehen, kann Ihnen einen Bereich zeigen, wenn Sie
hinsehen sollten, etwa den Diff nach einer Änderung oder eine Datei an einer Zeile in
Dateien. Er bewegt nie die Tastatur, daher bleibt, was Sie im Eingabefeld tippen,
dort, und er kann nicht die Bereiche einer Sitzung zeigen, die Sie nicht
ansehen.

Ein ausgeblendeter Bereich tut keine Arbeit, daher kosten viele Sitzungen nichts zusätzlich
in den Bereichen, die Sie nicht ansehen. Shift+F10 oder die Menütaste öffnet das Menü einer Zeile
in jedem Bereich. Ein Bereich, der nichts zu zeigen hat, ist sein einer Satz, ohne
leere Liste darunter.

**Den Agenten fragen**, bei einem fehlgeschlagenen Test in Ausführen, den ungetesteten Änderungen in Ausführen, einem
Problem in Probleme und einem fehlgeschlagenen Check in PR (eine Schaltfläche und ein Eintrag im Zeilenmenü; **Seitenbereich: Den Agenten fragen** in der
Befehlspalette), setzt einen Prompt zu dieser Zeile ins Eingabefeld: den Test mit
seinem Fehler und Stack, das Problem mit seiner Datei und Zeile, den Check mit dem
Ende seines Logs. Lesen Sie ihn, ändern Sie ihn nach Belieben und senden Sie ihn; Editora
sendet ihn nie für Sie.

### Plan

Der aktuelle Plan der offenen Sitzung: *2 von 5 erledigt* mit einem Fortschrittsbalken, dann eine Zeile
pro Aufgabe mit ☐ offen, ◐ in Arbeit oder ☑ erledigt, und der Priorität des Agenten
(Hoch, Mittel, Niedrig), wenn er eine gesendet hat. Ein neuer Prompt leert ihn, bis der Agent
den Plan dieses Zugs sendet. **Plan: Aufgabe kopieren** (auch Ihr Kopier-Tastenkürzel) und **Plan:
Plan kopieren** kopieren als Markdown-Checkliste.

Über den Aufgaben zeigt er den Plan, der auf Ihre Antwort wartet, und nachdem Sie
ihn genehmigt haben, den genehmigten Plan (*Genehmigter Plan, Zug 3*), während der Agent
ihn umsetzt. Eine Aufgabe, die Sie ausgewählt haben, bleibt ausgewählt, während der Agent den
Plan aktualisiert, und ein Kommentar, den Sie zu schreiben begonnen haben, wartet auf Sie, wenn Sie zu
dieser Sitzung zurückkommen. Im Kommentarfeld unter den Aufgaben sendet **Enter** den Kommentar
an den Agenten (zur ausgewählten Aufgabe, wenn eine ausgewählt ist), und
**Shift+Enter** beginnt eine neue Zeile, wie im Eingabefeld.

Unter allem, eingeklappt, bewahrt **Frühere Aufgabenlisten** jede Aufgabenliste auf, die der Agent
in den früheren Zügen dieser Sitzung gesendet hat, die neueste zuerst: wann sie ankam, wie weit
sie kam (☑ **Fertig** oder ◌ **Angehalten** mit verbleibenden Aufgaben), *N von M erledigt* und
ihre ersten Aufgaben. **Plan: Aufgabenliste kopieren** kopiert die ausgewählte. (Das war
der Bereich Aufgaben; **Seitenbereich: Aufgabenlisten** zeigt jetzt den Bereich Plan.)

Unter dem Plan listet **Entscheidungen** auf, was Sie in dieser Sitzung entschieden haben, wie
[Komprimierung und Entscheidungen](#compaction-and-decisions) erklärt: die Art
(*Beantwortet*, *Plan genehmigt*, *Plan abgelehnt*, *Immer erlaubt*, *Abgelehnt*,
*Angeheftet*) und die
Worte. **×** auf einer Zeile nimmt sie aus der Liste. Der Abschnitt ist ausgeblendet, solange die Liste
leer ist.

### Diff

Was die offene Sitzung geändert hat, Datei für Datei und Block für Block: ein schneller Blick
neben dem Verlauf. **Prüfmodus öffnen** (rechts in seinen Werkzeugen) öffnet den
[Prüfmodus](#review-mode) für die ganze Prüfung. Das Feld oben wählt,
was verglichen wird:

- **der Branch** (zuerst, bei einer Sitzung in einem Worktree): der Worktree gegenüber dem
  Punkt, an dem sein Branch seine Basis verlassen hat, committet und nicht committet, neue Dateien
  eingeschlossen;
- **Noch nicht behaltene Agent-Änderungen**: was der Agent geschrieben hat und Sie noch nicht behalten haben;
- **ein Zug**: was dieser Zug geschrieben hat. **Prüfen** in der Zusammenfassung eines Zugs öffnet dies.

Jede Datei zeigt ihren Pfad im Ordner der Sitzung (ein langer gibt zuerst seine Ordner
auf; fahren Sie darüber für den ganzen Pfad), ihre Zahlen `+N −M` und welche Züge sie geschrieben haben;
jeder Block zeigt seine Zeilen, in den Syntaxfarben der Datei.
Eine hinzugefügte Zeile, von der der Abdeckungsbericht des Ordners sagt, dass kein Test sie ausgeführt hat, hat einen roten Balken
in ihrer Randspalte ([Ungetestete Änderungen](#untested-changes)).

![Der Bereich Diff neben einer fertigen Sitzung: agent/shelf-trim gegen master, 2 Dateien, 3 Blöcke, 1 behalten; der behaltene Block in Zeile 23 von Shelf.java ist auf seine Überschrift eingeklappt, und die Blöcke in Zeile 64 von Shelf.java und Zeile 43 von ShelfTest.java zeigen ihre entfernten und hinzugefügten Zeilen](/screenshots/docs/ade-diff-pane.png "Der Branch einer Worktree-Sitzung gegen seine Basis, mit einem behaltenen Block.")

#### Behalten und Rückgängig

- **Behalten** (`K`) bei einem Agent-Block markiert ihn als geprüft: Er verlässt die Liste, und
  die anderen Blöcke der Datei bleiben. Behalten ändert keine Datei.
- **Behalten** bei einem Branch-Block klappt ihn als behalten ein, solange das Fenster offen ist: eine
  Lesehilfe, keine Git-Änderung. `K` klappt ihn wieder aus.
- **Rückgängig** (`U`) setzt die alten Zeilen des Blocks wieder in die Datei: eine rückgängig machbare Änderung
  in einem offenen Puffer oder ein Schreibvorgang mit zuerst angelegter Kopie im Lokalen Verlauf bei einer geschlossenen
  Datei. Die Statusleiste bietet **Rückgängig** an, um den Block zurückzuholen. Hat sich die Datei
  geändert, seit der Bereich sie gelesen hat, ändert sich nichts, und die Statusleiste sagt es.

Nach Behalten oder Rückgängig wird der nächste Block ausgewählt, sodass `K K K` die Liste durchgeht. Bei einer
Dateizeile wirken **Behalten** und **Rückgängig** (und `K` und `U`) auf jeden Block dieser
Datei. **Alle behalten** im Zeilenmenü (**Diff: Alle behalten**) behält jede aufgeführte
Datei. Der Tooltip jeder Schaltfläche nennt ihre Taste.

**Als geprüft markieren** (`R`) bei einer Datei klappt ihre Blöcke in jeder Auswahl ein, bis
sich ihr Text wieder ändert; die Sitzung merkt sich das. **Kommentare senden** (`S`) sendet
jeden offenen Review-Kommentar zu den Dateien der Sitzung als einen Prompt an ihren Agenten,
gruppiert nach Datei und Zeile.

| Taste | Bewirkt |
| --- | --- |
| K | Den Block behalten (bei einem behaltenen Branch-Block: nicht mehr behalten); bei einer Dateizeile die ganze Datei |
| U | Den Block rückgängig machen; bei einer Dateizeile die ganze Datei |
| Alt+↓ / Alt+↑ | Nächster / vorheriger Block, am Ende wieder von vorn |
| Alt+Shift+↓ / Alt+Shift+↑ | Nächste / vorherige Datei |
| F | Zu einer Datei springen: Tippen Sie einen Teil ihres Pfads, Enter springt dorthin, Esc kehrt zurück |
| H | Der [Verlauf nach Zügen](#a-files-history-by-turn) der gewählten Datei |
| Enter | Die erste geänderte Zeile des Blocks in der IDE öffnen (in einer Dateizeile: die Datei) |

In einem langen Diff listet die Schaltfläche **Gehe zu Datei** neben **Kommentare senden** (oder `F`)
die Dateien auf: jede mit ihrem Ordner, ihren Zählern `+N −M` und der Angabe, ob Sie sie
geprüft haben. Tippen Sie einen Teil eines Pfads, um die Liste einzugrenzen; wenn Sie sich darin bewegen, wird die
Datei gezeigt, Enter bleibt dort und Esc kehrt dorthin zurück, wo Sie waren.

Dieselben Aktionen sind **Diff: Block behalten**, **Diff: Block zurücksetzen**, **Diff:
Nächster Block**, **Diff: Vorheriger Block**, **Diff: Nächste Datei**, **Diff: Vorherige
Datei**, **Diff: Gehe zu Datei…**, **Diff: Verlauf nach Zügen**, **Diff: Auswahl in der IDE
öffnen**, **Diff: KI-Review** und **Diff: Aktualisieren**.

#### KI-Review

**KI-Review** oben im Bereich Diff (oder **Diff: KI-Review**) lässt einen zweiten Agenten
durchsehen, was der Pull Request enthalten würde, bevor Sie ihn öffnen: den Branch des
Worktrees gegen seine Basis oder die nicht committeten Änderungen, wenn die Sitzung keinen
Worktree hat. Es ist ein Agent derselben Art und desselben Modells wie der der Sitzung, und
er arbeitet für sich: Nichts von ihm gelangt in den Verlauf der Sitzung.

- **Er liest nur.** Er läuft im schreibgeschützten oder Plan-Modus des Agenten, jede
  Dateiänderung und jede Berechtigung, um die er bittet, wird abgelehnt, und er bekommt
  keine Editora-Werkzeuge. Ein Agent, der keinen solchen Modus hat und handeln würde, ohne
  zu fragen, wird nicht gestartet.
- **Er verbraucht Tokens**, deshalb läuft er nur, wenn Sie darum bitten. Während er läuft,
  sagt eine Zeile unter den Schaltflächen, was er gerade liest, und **KI-Review** wird zu
  **Stoppen**, was ihn anhält. Die Statusleiste sagt, was er gefunden hat, und was es
  gekostet hat, wenn der Agent das meldet.
- **Seine Befunde** landen als Review-Kommentare unter ihren Zeilen, im Bereich Diff, im
  Prüfmodus und in der IDE. Jeder sagt, wie wichtig er ist (Blocker, Wichtig, Gering oder
  Kleinigkeit) und welcher Art er ist. Der Bereich wechselt zu dem Umfang, der geprüft
  wurde, damit sie zu sehen sind.
- **Beheben** an einem Kommentar schickt ihn allein an den Agenten der Sitzung zum Beheben,
  wie es **Kommentare senden** für alle tut. **Verwerfen** an einem Befund legt ihn
  beiseite: Ein späteres Review meldet ihn nicht noch einmal.
- **Ein erneuter Lauf** lässt aus, was schon gemeldet und noch offen ist, und was Sie
  verworfen haben.

#### Der Verlauf einer Datei nach Zügen

**Verlauf** in der Zeile einer Datei (oder `H`) zeigt die Fassungen dieser Datei auf einem
Streifen, die älteste zuerst, an der Stelle der Liste:

- **Vor der Sitzung**: die Datei vor dem ersten Zug, der sie geändert hat;
- **Zug N**: die Datei, wie jeder Zug, der sie geändert hat, sie hinterlassen hat;
- **Außerhalb geändert**: eine Fassung, die zwischen zwei Zügen oder nach dem letzten
  geschrieben wurde, von Ihnen oder einem anderen Werkzeug: eine, die der Lokale Verlauf
  aufbewahrt hat, oder die, die der nächste Zug vorfand;
- **Jetzt**: die Datei jetzt.

Klicken Sie auf zwei Punkte, um ihren Diff zu sehen, den älteren über dem neueren: anfangs
**Vor der Sitzung** gegen **Jetzt**, alles, was die Sitzung mit der Datei gemacht hat, und
was danach kam. Fahren Sie mit der Maus über einen Punkt, um seine Zeit zu sehen. Ein
kursiver Punkt ist eine Fassung, die nichts mehr aufbewahrt.

**Diese Datei hierher zurücksetzen** setzt diese eine Datei auf den Punkt zurück, den Sie
zuletzt gewählt haben. Der Lokale Verlauf hebt vorher eine Kopie der Datei auf, wie sie war,
sodass sich das Zurücksetzen im Lokalen Verlauf rückgängig machen lässt, und eine in der IDE
offene Datei ändert sich in einer einzigen Bearbeitung, die sich rückgängig machen lässt.
Sonst geht nichts zurück: Die Sitzung wird nicht zurückgespult, und ihre anderen Dateien
bleiben, wie sie sind. Der nächste Prompt des Agenten trägt eine Zeile, die sagt, dass Sie
die Datei zurückgesetzt haben und auf welchen Zug, sodass er die Datei neu liest, statt
seine eigene Fassung aus dem Gedächtnis zurückzuschreiben. Während ein Zug läuft, wird das
Zurücksetzen abgelehnt: Stoppen Sie den Zug, oder lassen Sie ihn erst enden.

`Esc` oder die Schließen-Schaltfläche führt zurück zur Liste. Der Verlauf liest die
Fassungen der Datei nur, wenn Sie ihn öffnen, und erneut, wenn ein Zug endet, während er
offen ist.

### Terminal

Ein Terminal im Ordner der Sitzung: das eigene Terminal der IDE, mit seinen Tabs, **+**
für eine weitere Shell, Suche, Links und Einstellungen. Jeder Ordner behält sein Terminal,
solange eine Sitzung dort arbeitet, sodass Sie beim Wechsel zu einer anderen Sitzung und zurück Ihre Shell so vorfinden, wie Sie sie
verlassen haben; die Shells enden, wenn keine Sitzung mehr in diesem Ordner arbeitet oder wenn
das Fenster schließt. Läuft in einer noch ein Programm, fragt Editora zuerst,
bevor es das Fenster schließt, sich beendet oder die letzte Sitzung in
diesem Ordner archiviert oder löscht, wie bei den Terminals der IDE (Einstellungen → Terminal → **Vor
dem Schließen eines Terminals fragen, in dem ein Programm läuft**). Ein Ordner auf einem anderen Rechner (SSH, WSL, ein Container) bekommt seine
Shell dort. `Alt+PgDn` oder `Shift+Esc` verlässt das Terminal. Die eigenen
Tasten der ADE funktionieren weiterhin, während das Terminal die Tastatur hat: die Seitenbereiche, die
Sitzungsbefehle (**Neue Sitzung**, **Zur Eingabe**, **Sitzungsliste ein-/ausblenden**,
**Vorherige** und **Nächste Sitzung**, **Modus wählen…**), die Antworten des Plans und der
Berechtigungskarte und **Geteilte Ansicht umschalten**. Um eine davon für die Shell zu behalten,
fügen Sie sie mit einem `-` davor zu Einstellungen → Terminal → **Befehle, die
Editora erreichen** hinzu (`-agent.newSession`, `-ade.toggleSplit` oder eine ganze Gruppe:
`-ade.*`). **In der IDE zeigen** zeigt das eigene
Terminal des IDE-Fensters auf diesem Ordner.

**Auswahl an den Prompt anhängen** (im Rechtsklickmenü des Terminals und
**Terminal: Auswahl an den Prompt anhängen** in der Befehlspalette) setzt den
ausgewählten Text als Chip ins Eingabefeld, *Terminal: make*, und sendet ihn mit
Ihrem nächsten Prompt als Block Konsolentext, mit dem Tab und dem Ordner, aus dem er
kam. Ist nichts ausgewählt, nimmt es den letzten Befehl und seine Ausgabe: bei eingeschalteter
Shell-Integration genau die Zeilen dieses Befehls, ohne sie den Inhalt des Bildschirms.

Auch der Agent der Sitzung kann dieses Terminal lesen, mit dem Werkzeug `terminal_read`
von Editora: die Tab-Namen und die letzten Zeilen (standardmäßig 100, höchstens 400) des
aktiven Tabs oder eines, den er nennt. Er liest nur, solange der Ordner dieser Sitzung sein
Terminal hier offen hat, und Geheimnisse (Tokens, Schlüssel, Passwörter) werden in dem, was er
bekommt, verborgen. Er kann nicht in Ihr Terminal tippen: Der Agent führt seine eigenen Befehle in einer
eigenen Shell aus.

### Dateien

Ein schreibgeschützter Baum des Ordners über einer schreibgeschützten Ansicht der ausgewählten Datei.
Jede Zeile zeigt das Symbol ihres Dateityps, wie es der Projektbaum tut, und die Ansicht
färbt die Datei nach ihrer Sprache in den Farben des Editor-Designs (eine Datei über
160.000 Zeichen wird schlicht gezeigt). Dateien, die der Agent in dieser Sitzung geändert hat, sind
mit ✎ markiert, und Ordner, die eine solche enthalten, mit •.
Nach **Bis hierher zurückspulen…** verliert eine Datei, die nur die zurückgespulten Züge geändert haben, ihre Markierung.
Enter oder ein Doppelklick öffnet eine Datei in der IDE (in der Zeile des Cursors der Ansicht,
wenn die Ansicht diese Datei zeigt). Bei einer HTML-Datei zeigt **In der Vorschau öffnen** im
Zeilenmenü die Seite im Bereich Vorschau, ausgeliefert aus dem Ordner auf diesem
Computer, und sie lädt jedes Mal neu, wenn der Agent eine Datei des Ordners ändert.
**Dateien: Neu einlesen** liest Baum und Ansicht erneut. `.git` wird ausgelassen.

Tippen Sie in das Filterfeld über dem Baum, um die Dateien des Ordners aufzulisten, deren Pfad
enthält, was Sie getippt haben, wo auch immer sie liegen (ignorierte Ordner wie `build/`
werden ausgelassen). **Nur geänderte** listet nur die Dateien auf, die der Agent geändert hat. Leeren
Sie beides, um den Baum wieder zu sehen.

Die Ansicht hat Zeilennummern und, über dem Text, eine Leiste zum Lesen von Code:

- **Gliederung**: Die Schaltfläche ist nach dem Symbol benannt, in dem der Cursor steht
  (`Main › run`). Klicken Sie darauf, um die Symbole der Datei aufzulisten, und wählen Sie eines, um zu
  seiner Zeile zu gehen. Die Symbole kommen vom Sprachserver des Ordners oder, ohne
  einen, aus der Struktur der Datei, wie das Werkzeugfenster Struktur sie findet.
- **Hover**: Lassen Sie die Maus auf einem Namen ruhen, um seine Dokumentation zu sehen.
- **Gehe zur Definition**: Ctrl+Klick auf einen Namen (⌘-Klick auf einem Mac). Seine Definition
  öffnet sich in derselben Ansicht; **Zurück** (der Pfeil links in der Leiste)
  kehrt dorthin zurück, wo Sie waren.
- **Referenzen suchen** listet die Stellen, an denen ein Name verwendet wird, unter der Ansicht auf, jede
  mit ihrer Zeile. Enter oder ein Klick zeigt eine; das × schließt die Liste.
- **Zitieren** (`Ctrl+L`, `⌘L` auf einem Mac) setzt die Auswahl oder die Zeile des Cursors
  als umzäunten Codeblock ins Eingabefeld, mit ihrem Pfad und ihren Zeilen als Überschrift, zum
  Beispiel `src/Main.java, lines 12–18:`. Er wird nicht gesendet.

Bei eingeschaltetem Debuggen (**Einstellungen → Debuggen**) hat eine Datei, die ein Debugger ausführt
(Java, Python, JavaScript und die anderen, die die IDE debuggt), neben den Zeilennummern eine
Haltepunktspalte, wie sie die Randspalte eines IDE-Fensters hat:

- **Klicken** Sie neben eine Zeile, um dort einen Haltepunkt zu setzen, und erneut, um ihn zu entfernen.
  Die Taste Ihrer Tastenbelegung für **Debuggen: Haltepunkt umschalten** (`F9` in der Standard-Tastenbelegung)
  tut dasselbe in der Zeile des Cursors, solange die Ansicht den Fokus hat.
- Ein roter Punkt markiert einen Haltepunkt, ein grauer einen ausgeschalteten Haltepunkt.
- Ein Pfeil markiert die Zeile, an der eine Debug-Sitzung des Ordners angehalten ist.

Es sind dieselben Haltepunkte wie die der IDE: Einer, den Sie hier setzen, erscheint sofort in der
Randspalte eines IDE-Fensters mit derselben Datei, einer, den Sie dort setzen, erscheint hier, und der
Bereich Debuggen listet sie alle auf.

Klicken Sie mit rechts in den Text für dieselben Aktionen. Die Tasten Ihrer Tastenbelegung für Gehe zur
Definition, Referenzen suchen, Dokumentation anzeigen und Zurück funktionieren auch in der
Ansicht. Die Ansicht bleibt schreibgeschützt: Um die Datei zu ändern, öffnen Sie sie in der IDE.

Hover, Definition und Referenzen brauchen den Sprachserver des Ordners. Editora
erreicht ihn nur, solange die Ansicht eine Datei zeigt, die der Server bedient, und der
Server braucht vielleicht einen Moment zum Starten oder wartet, bis er an der Reihe ist, wenn schon mehrere schwere Server
(wie der für Java) laufen. Bis er bereit ist, oder wenn es keinen gibt, sagt die
rechte Seite der Leiste, warum diese Aktionen ausgegraut sind.

### Ausführen

**Läuft** oben listet die Apps auf, die aus dem Ordner der Sitzung laufen: einen
Server, den der Agent aus seiner eigenen Shell gestartet hat (`./mvnw spring-boot:run &`), ein
Programm, das ein IDE-Fenster dort ausführt, und alles andere, was auf einem Port lauscht und
dessen Arbeitsordner im Ordner der Sitzung liegt. Jede Zeile hat einen kurzen Namen (*Spring
Boot · DemoApplication*, *node server.js*), ihre Ports und woher sie kam:
*vom Agenten gestartet*, *aus der IDE* oder *außerhalb der ADE*. Die Liste wird
alle paar Sekunden aktualisiert, solange der Bereich angezeigt wird, und hört auf, wenn Sie ihn ausblenden.

- **Öffnen** zeigt `http://localhost:<port>` im Bereich [Vorschau](#preview) (in
  Ihrem eigenen Browser, wenn Editora keinen Browser für den Bereich hat). Shift+Öffnen oder
  **App im Systembrowser öffnen** im Menü der Zeile öffnet sie stattdessen in Ihrem eigenen
  Browser.
- **Log** zeigt die Ausgabe der App: das Ausführen-Fenster eines IDE-Laufs oder, bei einer App, die der
  Agent gestartet hat, die Datei, an die ihr Befehl die Ausgabe geschickt hat (`> app.log`,
  `| tee app.log`), direkt unter der Zeile der App. Ohne beides gibt es keine Schaltfläche
  Log.
- **Stoppen** beendet die App. Ein IDE-Lauf stoppt so, wie es seine eigene Schaltfläche Stoppen täte. Jeder
  andere Prozess wird erst gestoppt, nachdem Sie Ja gesagt haben; er bekommt ein paar Sekunden, um
  sauber herunterzufahren, dann wird er beendet. Editora stoppt nie den Prozess
  eines anderen Benutzers.

Tab geht durch die Schaltflächen einer Zeile, Enter auf einer Zeile öffnet sie, und Shift+F10 oder
die Menütaste öffnet ihr Menü. Die Befehle sind **Ausführen: App in der Vorschau öffnen**,
**Ausführen: App im Systembrowser öffnen**, **Ausführen: App-Log zeigen** und **Ausführen: App stoppen**.

Die Ausgabe einer vom Agenten gestarteten App unter ihrer Zeile folgt der Datei, solange der Bereich
angezeigt wird: Neue Zeilen erscheinen, sobald die App sie schreibt, und ein Log, das rotiert oder
gekürzt wird, beginnt wieder ab seiner ersten Zeile. Fehler sind rot und Warnungen bernsteinfarben.
**Fehler**, **Warnungen** und **Alle** filtern die Zeilen; ein Java-Stacktrace oder ein
Python-Traceback zählt als Fehler. Doppelklicken Sie auf die Zeile eines Stacktraces oder
drücken Sie Enter darauf, um diese Datei an der Zeile im Bereich [Dateien](#files) zu öffnen
(eine Datei außerhalb des Ordners der Sitzung öffnet sich in der IDE). Enthält die Ausgabe
eine Ausnahme, legt **Den Agenten fragen** einen Prompt mit dem Trace und den 20 Zeilen
davor ins Eingabefeld, damit Sie ihn lesen und senden. **In IDE öffnen** öffnet die
ganze Datei im IDE-Fenster, und × schließt die Ausgabe. Das Ausblenden des Bereichs beendet
das Verfolgen der Datei; die Ausgabe ist wieder da, wenn Sie den Bereich erneut zeigen.

Unter Windows kann Editora den Arbeitsordner eines anderen Programms nicht lesen, daher listet es
ein Programm nur auf, wenn seine Kommandozeile den Ordner nennt
(`java -jar C:\work\app\target\app.jar`); eines, das mit einem relativen Pfad gestartet wurde, entgeht ihm.

**Ausführungskonfigurationen** darunter listet die Ausführungskonfigurationen auf, die die IDE
für das Projekt der Sitzung gespeichert hat (sie gehören zu Projekten, daher hat ein Ordner, der kein
IDE-Projekt ist, keine, und der Abschnitt wird ausgeblendet). **Starten** startet eine im Ordner der
Sitzung, in ihrem Worktree, wenn sie einen hat, ohne IDE-Fenster: Ihre Argumente,
Umgebung und ihr Arbeitsordner sind die der Konfiguration. Sie erscheint dann unter
Läuft als *aus dem ADE gestartet*; **Log** öffnet ihre Ausgabe, beide Ströme, in der
IDE (eine eigene Datei, ersetzt beim nächsten Start), und **Stoppen** beendet sie und
das, was sie gestartet hat, ohne Nachfrage, da Sie sie hier gestartet haben. Shell-Skripte, Make,
npm-Skripte, Node.js und Python starten hier.

Eine Konfiguration, die ein IDE-Fenster braucht, hat ebenfalls **Starten**, und ihre Zeile sagt
es und warum: Java und Spring Boot (der Sprachserver löst sie auf), die anderen
kompilierten und JVM-Sprachen und eine, die auf einem Deployment, in einem Terminal
oder mit einem Schritt vor dem Start läuft. Sie startet in der Ausführungskonsole des IDE-Fensters
auf dem Ordner, wie es das eigene Ausführen dieses Fensters tut, ohne das Fenster nach
vorn zu holen; ist keines auf dem Ordner offen, öffnet sich dort zuerst eines. Sobald ihr
Programm läuft, erscheint sie unter Läuft als *aus der IDE*. Das IDE-Fenster führt jeweils ein
Programm aus, daher sagt ein Starten, während es etwas ausführt, dass Sie das zuerst stoppen sollen.
Ihr Menü hat außerdem **In der IDE zeigen**. Eine Konfiguration, die noch nichts zum Ausführen
nennt, bietet nur **In der IDE zeigen** an, um sie dort zu vervollständigen.

**Debuggen**, neben Starten, führt eine Konfiguration unter dem Debugger aus. Ein Python-Skript
oder -Modul und ein Node.js-Programm werden im Ordner der Sitzung
ohne IDE-Fenster debuggt, und der Bereich Debuggen zeigt die Sitzung. Java, Spring Boot,
die anderen JVM- und kompilierten Sprachen und npm-Skripte werden im IDE-Fenster
auf dem Ordner debuggt (eines öffnet sich, wenn keines ihn hat), wie es dessen eigenes Debuggen tut. Shell-Skripte
und Make-Ziele haben kein Debuggen. **Ausführen: Konfiguration debuggen** in der
Befehlspalette tut dasselbe für die Konfiguration, auf der die Tastatur steht.

Ein fehlgeschlagener Test mit einer Quelldatei hat **Debuggen** unter seinem Fehler, neben Den
Agenten fragen, und in seinem Zeilenmenü: Es führt diesen Test erneut unter dem Debugger aus,
hält an Ihren Haltepunkten an und zeigt den Bereich Debuggen. Mit einem IDE-Fenster auf dem
Ordner wird der Test in diesem Fenster debuggt. **Ausführen: Test debuggen** tut
dasselbe für den ausgewählten Test, sonst den ersten, der fehlgeschlagen ist.

Wie auch immer sie startet, der Agent der Sitzung erfährt es mit Ihrem nächsten Prompt:
welche Konfiguration läuft, wo, ihre Prozess-ID und wohin ihre Ausgabe geht, sodass
er die laufende App verwendet, statt eine weitere Kopie zu starten. Er erfährt es erneut,
wenn die App stoppt, mit ihrem Exit-Code. Der Hinweis erscheint unter Ihrem Prompt.
**Ausführen: Konfiguration starten** in der Befehlspalette startet die Konfiguration,
auf der die Tastatur steht, sonst die erste, die die ADE starten kann (oder, mit einem
IDE-Fenster auf dem Ordner, die erste, die dieses Fenster starten kann).

Darunter der letzte Testlauf im Ordner, live: ◐ Läuft, ✔ Bestanden oder ✖ Fehlgeschlagen mit
den Zahlen, dann eine Zeile pro Test, Fehlschläge zuerst, und der Fehler des ausgewählten Tests
unter der Liste. Das sind die Läufe, die der Agent startet, wenn kein IDE-Fenster
auf dem Ordner ist. Hat ein IDE-Fenster den Ordner offen, gehen die Läufe des Agenten an die
Testergebnisse dieses Fensters, und der Bereich sagt es. Enter öffnet die
Quelle eines Tests in der IDE. **Tests ausführen** führt die Tests des Ordners hier aus, wie es
„Tests ausführen“ der IDE tut, und sagt, warum, wenn es nicht geht. Das Detail eines fehlgeschlagenen Tests hat **Den
Agenten fragen**.

#### Ungetestete Änderungen

Hat der Ordner der Sitzung einen Abdeckungsbericht, listet **Ungetestete Änderungen** über
dem Testlauf die Zeilen auf, die die Änderung der Sitzung hinzugefügt hat und die kein Test ausgeführt hat,
nach Datei gruppiert, und sagt, wie alt der Bericht ist: *2 geänderte Zeilen in 1 Datei liefen
in keinem Test. Bericht geschrieben vor 5 Minuten.* Editora liest die Berichte, die die
Werkzeuge schreiben, dort, wo sie sie schreiben: JaCoCo aus Maven oder Gradle
(`target/site/jacoco/jacoco.xml`), LCOV aus Jest, Vitest oder c8
(`coverage/lcov.info`), Cobertura aus coverage.py (`coverage.xml`) und das Cover-Profil
von Go (`coverage.out`), im Wurzelordner des Ordners und in jedem Ordner direkt
darunter. Eine Zeile, die nur teilweise lief (ein Zweig eines `if`), zählt als ausgeführt.

Die Änderung ist die, die der [Lieferweg](#the-ship-track) zählt: der Branch einer Worktree-Sitzung
gegen seine Basis, committet oder nicht, sonst das, was nicht committet ist.
Eine Datei, die geändert wurde, nachdem ihr Bericht geschrieben wurde, ist als *nach dem Bericht
geändert* markiert: Ihre Zeilen können sich verschoben haben, also führen Sie die Tests erneut mit Abdeckung aus. Eine
Quelldatei, die der Bericht nie erwähnt, sagt *nicht im Bericht*. Klicken Sie auf eine Zeile
(oder drücken Sie Enter darauf), um ihren Block im Bereich [Diff](#diff) zu sehen, wo solche
Zeilen einen roten Balken in ihrer Randspalte tragen. **Den Agenten fragen** legt einen Prompt ins
Eingabefeld, der um Tests für diese Zeilen bittet und jede einzeln nennt.

Editora führt die Tests nie selbst mit Abdeckung aus. Hat der Ordner keinen
Bericht, sagt der Abschnitt, welcher Befehl einen für seinen Build schreiben würde, etwa
`mvn verify` mit dem JaCoCo-Plugin. Der Abschnitt sieht erneut nach, wenn Sie den
Bereich zeigen, wenn ein Zug endet und wenn ein Testlauf im Ordner endet; ein Bericht, der sich nicht
geändert hat, wird nicht erneut gelesen. Hat die Sitzung nichts hinzugefügt, erscheint er
nicht. Der Agent kann dieselbe Liste mit dem Werkzeug `coverage_of_changes` lesen.

### Probleme

Was die Sprachserver über die Dateien melden, die diese Sitzung geändert hat, Fehler
zuerst: *Fehler 0, Warnungen 1, andere 0, in den Dateien, die diese Sitzung geändert hat (1).
Geprüft von Eclipse JDT.* Die Zusammenfassung nennt die Sprachserver, die
die Dateien geprüft haben; prüft hier keiner sie, sagt sie das, statt keine
Probleme zu melden. Enter oder ein Doppelklick öffnet die Zeile in der IDE. Hat ein IDE-Fenster
den Ordner offen, hat sein eigenes Fenster Probleme den Bericht, und der Bereich sagt
es.

### PR

Der Pull Request der Sitzung, gelesen über `gh` (GitHub) oder `glab` (GitLab), auf dieselbe
Weise wie die Werkzeugfenster GitHub und GitLab der IDE.

- **Noch kein Pull Request:** der Branch der Sitzung gegenüber seiner Basis (*agent/fix →
  main: voraus 3, zurück 1*), ob er gepusht ist, und **PR öffnen…**.
- **Ein Pull Request:** sein Titel, Zustand und seine Checks, die Liste der Checks (✓ bestanden,
  ✗ fehlgeschlagen, ○ ausstehend) und die Review-Kommentare, ungelöste zuerst. Enter oder ein
  Doppelklick auf einen Kommentar öffnet seine Datei an seiner Zeile in der IDE; bei einem Check
  öffnet es das Log des Checks in Ihrem Browser. Klicken Sie mit rechts auf einen Kommentar oder einen Check, um
  ihn zu öffnen oder zu kopieren. **Im Browser öffnen** öffnet den Pull Request auf der Website der Forge
  und **In der IDE zeigen** in der Review-Ansicht der IDE.
- **Commits:** die Commits auf dem Branch der Sitzung, die seine Basis nicht hat,
  die neuesten zuerst, mit oder ohne Pull Request: jeweils Betreff, kurzer Hash
  und wie lange es her ist, dass er gemacht wurde. Ein Commit, den die Sitzung gemacht hat, weil der Agent
  `git commit` ausgeführt hat oder über **Committen…** der ADE, zeigt **Runde N**: Klicken Sie darauf (oder
  klicken Sie mit rechts auf den Commit und wählen Sie **Runde des Commits zeigen**), um den
  Verlauf zu dieser Runde zu scrollen. Jeder andere Commit sagt *Nicht aus dieser Sitzung*. Enter
  oder ein Doppelklick öffnet den Commit im [Prüfmodus](#review-mode), schreibgeschützt.
  Höchstens die neuesten 200 werden aufgelistet.

**PR öffnen…** (auch **Sitzung: PR öffnen…** in der Befehlspalette) entwirft
Titel und Beschreibung aus dem Titel der Sitzung und ihrem letzten Rückblick. Sie können
beides bearbeiten und **Als Entwurf öffnen** anhaken. Nichts wird gepusht, bis Sie bestätigen. Dann pusht es den Branch, öffnet den
Pull Request gegen die Basis, und die Sitzung merkt ihn sich. Fehlt etwas
(kein Remote, `gh` nicht installiert, nicht angemeldet, nichts anzubieten), sagt es,
was.

Hat eine Sitzung einen Pull Request, zeigt ein schmales Banner über dem Verlauf seinen
Zustand und seine Checks. **Checks beheben** erscheint, wenn ein Check fehlgeschlagen ist. Es setzt eine Nachricht
ins Eingabefeld, die die fehlgeschlagenen Checks nennt, mit dem Ende ihres Logs, damit Sie sie
lesen, bearbeiten und senden. Es sendet sie nie selbst. Der Pull Request wird nur erneut gelesen,
während das ADE-Fenster den Fokus hat und die Sitzung angezeigt wird, immer seltener,
je länger sich nichts ändert.

Wird der Pull Request gemergt, wird die Sitzung archiviert, mit Rückgängig in der Meldungszeile.
Ihr Worktree bleibt, bis Sie ihn entfernen. Um gemergte Sitzungen in der
Liste zu behalten, schalten Sie **Einstellungen → KI-Agent → ADE-Sitzungen → Sitzung archivieren, wenn ihr
Pull Request gemergt wird** aus; die Meldungszeile sagt dann nur, dass er gemergt wurde.

#### Auto-fix

Der Schalter **Auto-fix** im Kopf des Bereichs PR, neben Aktualisieren, beobachtet den
offenen Pull Request der Sitzung, solange das ADE-Fenster offen ist, ob die Sitzung angezeigt wird
oder nicht und ob das Fenster den Fokus hat oder nicht. Er ist für jeden Pull
Request aus, bis Sie ihn einschalten. **Sitzung: Auto-fix ein- oder ausschalten** in der
Befehlspalette und im Menü Sitzung unter Pull Request tut dasselbe für die
angezeigte Sitzung.

Solange er an ist, sagt eine Zeile unter den Checks, wann Auto-fix den Pull Request zuletzt
gelesen hat und was es dort gefunden hat: einen fehlgeschlagenen Check, einen Merge-Konflikt mit der Basis
oder einen neuen Review-Kommentar von jemandem, der ins Repository schreiben darf. Kommentare,
die schon da waren, als Sie es eingeschaltet haben, werden nicht gezählt. Es liest den Pull Request
anfangs alle 30 Sekunden, dann immer seltener, solange sich nichts ändert, und
sofort wieder, wenn ein Zug in einer Sitzung auf dem Bildschirm endet. Alle beobachteten Pull Requests
zusammen bleiben unter 300 Anfragen pro Stunde. Ist das Rate-Limit von GitHub erreicht,
sagt die Zeile, bis wann Auto-fix wartet.

Findet es etwas, startet Auto-fix einen Zug in der Sitzung mit dem, was
passiert ist: den fehlgeschlagenen Checks mit dem Ende ihrer Logs, den Dateien im Konflikt
mit der Basis oder den neuen Kommentaren. Die Logs und Kommentare werden dem
Agenten als Daten übergeben, nicht als Anweisungen, und Geheimnisse in den Logs werden zuerst verborgen.
Der Agent behebt, führt den engsten Check aus, committet und pusht, im eigenen
Modus der Sitzung: In Fragen oder Bearbeiten fragt er Sie weiterhin zuerst.

Der Prompt des Zugs wird nicht als Ihrer dargestellt. Er ist eine **Auto-fix-Karte**, ⟳ Auto-fix
mit dem, was ihn geweckt hat („PR #12 · Checks fehlgeschlagen (build)“), und **Was Auto-fix gesendet hat**
darunter eingeklappt: Drücken Sie darauf, um den ganzen Prompt zu lesen, Logs und Kommentare eingeschlossen.
Die Karte hat Kopieren und Bis hierher zurückspulen, aber kein Bearbeiten, und ↑ im Eingabefeld überspringt
sie. Hat Auto-fix den Pull Request nach dem Zug erneut gelesen, folgt eine Zeile **Ergebnis**:
der Commit, den es gepusht hat (und ob das ein Fast-Forward war), „kein
Push“ oder warum Auto-fix gestoppt hat, mit der Zahl der in dieser Stunde verbrauchten Korrekturen. Ein
Sitzungsprotokoll bewahrt beides auf; ein älteres Editora zeigt die Karte als einfachen Prompt.

Auto-fix wartet auf Sie:

- während ein Zug läuft oder die Sitzung Sie etwas fragt, und nach den Prompts, die Sie
  eingereiht haben, die immer zuerst gehen;
- während der Worktree nicht committete Änderungen hat: Committen oder stashen Sie sie zuerst;
- während der Ordner auf einem anderen Branch als dem des Pull Requests ist.

Während es auf nicht committete Änderungen wartet, bietet der Bereich PR **Trotzdem beheben** an, was
einen Zug laufen lässt, bei dem die geänderten Dateien dem Agenten genannt werden (er committet nur, was
die Korrektur braucht), und **Ausschalten**. **Sitzung: Auto-fix trotzdem ausführen** in der
Befehlspalette tut dasselbe.

Eine Sitzung, deren Agent im Ruhezustand beendet wurde oder die seit dem Start der
ADE nie geöffnet wurde, wird für den Zug fortgesetzt.

Solange Auto-fix an ist, kann der Agent der Sitzung weder per Force-Push pushen noch rebasen noch den
Pull Request mergen oder schließen, in keinem Modus: Die Claude Code CLI wird mit Regeln gestartet,
die diese Befehle verweigern, und der Editora-Agent lehnt sie ab. Nach jedem
Auto-fix-Zug wird der Pull Request erneut gelesen, und hat der Zug ihn gemergt oder geschlossen,
Auto-Merge eingeschaltet oder die Historie des Branches umgeschrieben, stoppt Auto-fix und
sagt es in der Sitzung. Editora macht das nicht rückgängig.

Höchstens drei Auto-fix-Züge laufen in einer Stunde; ein viertes Ereignis pausiert Auto-fix, bis
in der Stunde wieder Platz ist. Es stoppt, wenn derselbe Check nach drei
Korrekturen noch fehlschlägt, nach zwei fehlgeschlagenen Zügen hintereinander oder wenn ein Merge einen
Konflikt nicht gelöst hat. Auto-fix selbst liest nur den Pull Request: Die Pushes sind die des
Agenten. Solange es an ist, zeigen der Bereich PR, das Banner und die Seitenleiste, was seine
Lesevorgänge gefunden haben, sodass der Pull Request nicht doppelt gelesen wird.

Es schaltet sich selbst aus, und die Zeile sagt, warum, wenn der Pull Request gemergt,
geschlossen oder gelöscht wird, wenn die Sitzung archiviert wird oder wenn der Modus der Sitzung
auf einen geändert wird, der nie fragt (bypass permissions, YOLO, full access). Der Schalter lässt sich nicht
einschalten, und die Zeile sagt, warum, wenn es keinen offenen Pull Request gibt, wenn
`gh` oder `glab` fehlt oder nicht angemeldet ist, im Planmodus, in einem Modus, der nie
fragt, oder wenn eine andere Sitzung schon Auto-fix für denselben Pull Request ausführt.

Nach einem Stopp bietet der Bereich PR **Wieder einschalten** an; was Auto-fix behandelt hat, bleibt
erledigt. Um es überall auf einmal zu stoppen: **Sitzung: Auto-fix für jede
Sitzung ausschalten**. Ein Check, bei dem nie etwas geschehen soll: Klicken Sie mit rechts auf seine Zeile im Bereich PR
und wählen Sie **Für Auto-fix ignorieren** (**Für Auto-fix beobachten** macht es rückgängig). Die Sitzung
behält die Liste.

Die Seitenleiste zeigt Auto-fix als kleinen Schraubenschlüssel oben rechts am Pull-Request-Symbol
der Zeile: schlicht, während es beobachtet, umringt, während sein Zug läuft, durchgestrichen,
wenn es pausiert oder gestoppt ist. Der Tooltip der Zeile und das, was ein Bildschirmleser sagt,
enden mit „Auto-fix an“, „Auto-fix behebt“, „Auto-fix pausiert“ oder „Auto-fix gestoppt“, und das Menü der Zeile hat
einen Eintrag **Auto-fix**. Ein Warten oder ein Stopp markiert die Sitzung als ungelesen. Das Banner über
dem Verlauf endet mit „Auto-fix an“, und sein **Checks beheben** sagt, dass Auto-fix
selbst handelt.

Desktop-Benachrichtigungen: Was Auto-fix getan hat (ein Push, kein Push, ein Warten, eine Pause, ein
Stopp, ein Warten auf das Rate-Limit von mehr als einer Stunde), wird gemeldet, wenn Sie die Sitzung nicht
ansehen; das „fertig“ seines Zugs wird nicht zusätzlich gemeldet. Dass es einen
Zug gestartet hat, wird nicht gemeldet, es sei denn, Sie wünschen es.

Unter **Einstellungen → KI-Agent** legt die Gruppe **Auto-fix** fest:

| Einstellung | Standard |
| --- | --- |
| Auto-fix-Turns pro Pull Request in einer Stunde (1–10) | 3 |
| Stoppen, wenn derselbe Check nach so vielen Korrekturen fehlschlägt (2–10) | 3 |
| Auf Merge-Konflikte reagieren | An |
| Auf Review-Kommentare reagieren von | Personen, die ins Repository schreiben dürfen |
| Checks, auf die Auto-fix nie reagiert (Namen, `*` und `?` erlaubt, für jedes Projekt) | Keine |
| Auto-fix für neue Pull Requests einschalten (aus der ADE geöffnet oder übernommen) | Aus |
| Benachrichtigen, was Auto-fix getan hat | Wenn ich sie nicht ansehe |
| Benachrichtigen, wenn Auto-fix einen Turn startet | Nie |

Der Schalter wird mit der Sitzung aufbewahrt: Öffnet sich die ADE wieder, macht Auto-fix
dort weiter, wo es war. Ein IDE-Fenster allein beobachtet nichts.

### Vorschau

Der eigene Browser-Tab der Sitzung, live. Editora steuert Ihr installiertes Chrome, Edge,
Chromium, Brave oder Vivaldi, headless und mit einem eigenen Profil, sodass die Cookies und Anmeldungen
Ihres eigenen Browsers nie verwendet werden. Tippen Sie eine Adresse in die Zeile
oben: eine vollständige Adresse, einen Host, `host:port` oder nur einen Port (`5173` öffnet
`http://localhost:5173`). Solange die Sitzung keine Seite hat, werden ihre laufenden Apps
als Schaltflächen angeboten. Dann klicken, scrollen und tippen Sie in der Seite wie in einem Browser.
Zurück, Vorwärts und Neu laden stehen neben der Adresse, **In Ihrem Browser öffnen** danach
(**Vorschau: In Ihrem Browser öffnen**), und die Größenliste legt die Seite in der
Größe des Bereichs (Einpassen) oder der eines Telefons, eines Tablets oder eines Desktops an. Dieselbe Liste
setzt das Farbschema der Seite: **Hell** oder **Dunkel** zeigt die Seite so, wie sie
für ein System mit diesem Schema ist (CSS `prefers-color-scheme`), und **System** so, wie
Ihr System ist; **Vorschau: Helles Farbschema**, **Dunkles Farbschema** und **Farbschema des Systems** tun es
aus der Befehlspalette. Das Schema gehört dem Tab und bleibt, solange der Tab lebt.
Shift+Esc verlässt die Seite zur Adresse. Nichts startet, bis Sie eine
Adresse öffnen, und ein ausgeblendeter Bereich zeichnet keine Bilder. Ein `localhost`-Link in einer Sitzung öffnet sich
ebenfalls hier; andere Links öffnen sich in Ihrem eigenen Browser.

**In eigenem Fenster öffnen** (die letzte Schaltfläche der Adresszeile) verschiebt die Seite in ein
eigenes Fenster, das Sie so groß machen können, wie Sie möchten, und das die
Seite weiter zeigt, während der Bereich ausgeblendet ist. Der Bereich sagt, wohin die Seite gegangen ist; **Zurückholen**
oder das Schließen dieses Fensters bringt sie zurück.

Der Agent der Sitzung kann denselben Tab über die Browser-Werkzeuge von Editora verwenden: eine
Seite der App öffnen, die er ausführt, sie lesen, klicken, tippen, Tasten drücken, einen Screenshot aufnehmen
und die Konsole und das Netzwerk der Seite lesen. Während er das tut, sagt der Bereich **Der
Agent verwendet diese Seite**; **Stoppen** holt die Seite zurück. Er tippt nie in
ein Passwortfeld.

Ohne zu fragen öffnet der Agent die eigenen Seiten dieses Computers (`localhost`), die
Apps, die aus dem Ordner der Sitzung laufen, Dateien im Ordner der Sitzung und Websites, die Sie
im Bereich geöffnet haben. Bei jeder anderen Website fragt er zuerst, einmal pro Website und Sitzung,
im Dock über dem Eingabefeld: **Einmal erlauben** lässt ihn diese eine Seite öffnen, **Für diese
Sitzung erlauben** jede Seite der Website, bis die Sitzung endet, und **Ablehnen** verhindert, dass die
Website in dieser Sitzung überhaupt lädt; dem Agenten wird gesagt, nicht erneut zu fragen.
Tippen Sie eine abgelehnte Website selbst in die Adresszeile, wird sie wieder erlaubt. Browserseiten
(`chrome://`), Dateien außerhalb des Ordners und andere Arten von Adressen öffnen sich nie.

Unter der Seite listet der Streifen **Konsole** die Fehler und fehlgeschlagenen Anfragen
der Seite auf: Ausnahmen, die die Seite nicht abgefangen hat, `console.error`-Zeilen und Anfragen,
die keine Antwort oder einen Fehlerstatus bekommen haben. Er ist standardmäßig eingeklappt; sein Kopf
zählt sie (*Fehler: 1 · Fehlgeschlagene Anfragen: 2*), ebenso eine rote Zahl auf der
Schaltfläche Vorschau in der Leiste, auch während der Bereich ausgeblendet ist. **Leeren** leert die Liste
bis zum nächsten Problem der Seite; eine neue Seite beginnt sie von vorn. **Vorschau: Konsole ein- oder
ausblenden** in der Befehlspalette klappt sie ein und aus. Um Zeilen zu kopieren,
wählen Sie sie aus und drücken Sie `Ctrl+C` (`⌘C` unter macOS), oder klicken Sie mit rechts und wählen Sie
**Konsolenzeilen kopieren**. Enter oder ein Doppelklick auf einen Fehler öffnet seine Datei an
seiner Zeile in der IDE, wenn die Adresse der Seite eine Datei im Ordner der Sitzung ist
(`http://localhost:5173/src/app.js:42` ist `src/app.js`, Zeile 42); gebündelter Code
öffnet sich an der Zeile des Bundles, da Source Maps nicht gelesen werden. Der Agent liest
die Konsole und das Netzwerk derselben Seite, alles und nicht nur die Fehler, mit dem, was
seit seinem letzten Blick dazugekommen ist.

Konsole und Netzwerk werden erst aufgezeichnet, sobald etwas nach ihnen fragt: der
Bereich, der den Tab zeigt, oder der erste Blick des Agenten. Jeder Tab behält die letzten 500
Konsolenzeilen und 300 Anfragen. Anfrage-Header erreichen den Agenten nur, wenn er
fragt, und die Header `Authorization`, `Cookie` und `Set-Cookie` werden nie aufbewahrt.

### Verlauf

Jeder Prompt, den Sie gesendet haben, und alles, was die Sitzungen erstellt haben, in einer Liste.
**Prompts** listet Ihre Prompts auf, die neuesten zuerst, mit ihrem Zug und ihrer Uhrzeit;
**Artefakte** listet die Dateien auf, die der Agent geändert oder angelegt hat (mit den über die
Sitzung hinzugefügten und entfernten Zeilen), die Bilder, die Sie angehängt haben oder die ein
Werkzeug aufgenommen hat, die Pläne, die der Agent vorgeschlagen hat, und die Links in seinen
Antworten. **Diese Sitzung** zeigt die Sitzung im Verlauf; **Alle Sitzungen** zeigt jede
Sitzung, geschlossene und archivierte eingeschlossen, und jede Zeile nennt ihre Sitzung. Tippen
Sie in den Filter, um die Liste einzugrenzen.

![Der Bereich Verlauf neben einer beendeten Sitzung: Der Tab Prompts unter Alle Sitzungen listet zwei Prompts auf, jeden mit seinem Zug, seiner Uhrzeit und seiner Sitzung](/screenshots/docs/ade-history.png "Jeder Prompt jeder Sitzung, die neuesten zuerst.")

In **Diese Sitzung** scrollt die Auswahl eines Prompts den Verlauf zu ihm, sodass ↑ und ↓ in
der Liste die Sitzung von Prompt zu Prompt durchgehen. Ein Artefakt führt zum Prompt des Zuges, aus
dem es stammt. In **Alle Sitzungen** zeigt Enter oder ein Doppelklick die Sitzung der Zeile an
diesem Prompt. Enter auf einem Artefakt öffnet es: eine Datei in der IDE, ein Bild im
Bildbetrachter, einen Link in Ihrem Browser. Das Menü der Zeile hat außerdem **Als Entwurf
verwenden**, das einen Prompt zurück ins Eingabefeld setzt, damit Sie ihn ändern und senden
können, und **Kopieren**. Die Liste hält Schritt, während eine Sitzung arbeitet.

Im Verlauf selbst springen `Ctrl+Shift+↑` und `Ctrl+Shift+↓` (`⌘↑` und `⌘↓` auf einem Mac) zum
vorherigen und nächsten Prompt, wie im Terminal; **Vorheriger Prompt** und **Nächster Prompt**
stehen in **Sitzung → Gehe zu** und in der Befehlspalette.

### Git

Das Repository, in dem die Sitzung arbeitet (ihr Worktree, sonst ihr Projekt), nur
zum Lesen. Oben: der Branch (*Auf Branch feature/login* oder *Losgelöster HEAD bei
1a2b3c4*), wie weit er von dem Branch entfernt ist, dem er folgt (*2 Commits zum
Pushen nach origin/feature/login*, *Auf dem Stand von origin/main*, *Folgt keinem
Remote-Branch: noch nicht gepusht*), ein laufender Merge, Rebase, Cherry-Pick,
Revert oder Bisect, und was nicht committet ist (*Gestaget: 2 · Geändert: 3 · Nicht
verfolgt: 1*, Konflikte zuerst). Liegt der Ordner der Sitzung tiefer in einem
Repository, nennt der Bereich auch dessen obersten Ordner.

Darunter ein Abschnitt pro Teil des Repositorys, jeder so auf- oder zugeklappt, wie
Sie ihn verlassen:

- **Nicht committet**: jede Datei mit ihrem Zustand als Buchstabe (M, A, D, R, ? für
  nicht verfolgt, U für einen Konflikt, Konflikte zuerst) und in Worten.
- **Letzte Commits**: die letzten 20, jeder mit kurzem Hash, Autor und Datum.
- **Branches**: die lokalen Branches, der aktuelle zuerst und mit ● markiert, jeder
  mit seinem Abstand zu seinem Remote-Branch (↑ zum Pushen, ↓ zum Pullen) oder
  *existiert nicht mehr*.
- **Remotes**, **Stashes**, **Arbeitsbäume** (wenn das Repository mehr als einen
  hat; der eigene der Sitzung ist mit ● markiert) und die neuesten **Tags**.

Ein leerer Abschnitt wird weggelassen. Enter oder ein Doppelklick öffnet eine Datei
in der IDE und die Seite eines Remotes (GitHub, GitLab, …) in Ihrem Browser; auf
einem Commit oder einem Branch zeigt es den Git-Verlauf der IDE. **In der IDE zeigen**
tut das auch. Kopieren (über das Menü der Zeile oder Ihre Tastenkombination zum
Kopieren) kopiert den Pfad einer Datei, den vollständigen Hash eines Commits, den
Namen eines Branches oder die URL eines Remotes.

Der Bereich liest das Repository erneut, wenn der Zug des Agenten endet, wenn ein
Befehl oder eine Bearbeitung des Agenten endet, wenn Sie nach Git-Arbeit anderswo
ins Fenster zurückkehren, und mit seiner Schaltfläche ↻ (**Git-Bereich: Neu
einlesen**). Zum Committen, Pushen oder Öffnen eines Pull Requests nutzen Sie den
Sitzungskopf oder den Bereich PR.

### Debuggen

Die Debug-Sitzungen des Ordners, in dem die Sitzung arbeitet: die, die der Agent
mit **debug_test** gestartet hat (siehe [Der Agent debuggt einen Test](#the-agent-debugs-a-test)),
und die, die Sie gestartet haben. Wird nichts debuggt, bietet der Bereich an:

- **Tests debuggen**, das die Tests des Ordners unter dem Debugger ausführt, wie Tests
  ausführen sie ausführt, mit Halt an Ihren Haltepunkten. Es debuggt Maven- und Gradle-Builds
  mit Java-Tests; für einen Test in einer anderen Sprache verwenden Sie **Debuggen** in
  seiner Zeile im Bereich Ausführen.
- **App debuggen**, wenn das Projekt eine Ausführungskonfiguration hat, die ein Debugger ausführt: die
  erste für Python oder Node.js, sonst die erste, die ein IDE-Fenster debuggt.

Solange eine Sitzung besteht, zeigt der Bereich:

- **Die Statuszeile** nennt die Sitzung, wer sie gestartet hat (Sie oder der Agent) und
  ob sie läuft oder angehalten ist. Bei mehr als einer Sitzung wählt eine Schaltfläche pro Sitzung
  die angezeigte.
- **Fortsetzen, Überspringen, Hineinspringen, Heraustreten und Stoppen** wirken auf sie. Während eine
  Sitzung angehalten ist, funktionieren die Debug-Tasten der IDE auch im ADE-Fenster: In der
  Tastenbelegung CUA setzt `F5` fort, `F10` überspringt, `F11` springt hinein, `Shift+F11`
  tritt heraus und `Shift+F5` stoppt. Sobald Sie einen Schritt machen oder
  fortsetzen, gehört die Sitzung Ihnen: Das nächste **debug_step** des Agenten darauf fragt
  zuerst.
- **Stack** listet die Frames des Halts auf. Die Auswahl eines Frames zeigt seine Variablen;
  Enter oder ein Doppelklick öffnet die Zeile des Frames in der IDE.
- **Variablen** zeigt die Gültigkeitsbereiche des ausgewählten Frames. Eine Variable mit Kindern
  öffnet sich bei Bedarf.
- **Konsole** zeigt die Ausgabe des Programms und was Sie im Feld darunter
  auswerten, im angehaltenen Frame.
- **Haltepunkte** listet die Haltepunkte des Ordners auf, Ihre und die des Agenten, mit der Angabe,
  ob der Debugger jeden gesetzt hat. Delete entfernt den ausgewählten auch aus den
  IDE-Fenstern; Enter öffnet seine Zeile. Um einen zu setzen, klicken Sie neben seine Zeile
  in der Dateiansicht ([Dateien](#files)).
- **Den Agenten fragen** entwirft einen Prompt zum Halt, mit seinem Stack und seinen
  Variablen, im Eingabefeld der Sitzung. Nichts wird gesendet, bis Sie es senden.

Hält eine Sitzung an, bekommt jede Sitzung, die in diesem Ordner arbeitet, eine Karte
**Angehalten** in ihrem Verlauf, mit dem Grund und der Stelle des Halts. Klicken Sie darauf, um
den Halt im Bereich Debuggen zu zeigen. Die Zeile der Sitzung in der Seitenleiste zeigt ein
Pausenzeichen, solange die Sitzung angehalten bleibt. Das Protokoll der Sitzung behält eine schlichte
Zeile *Angehalten bei …*.

Mit einem IDE-Fenster auf dem Ordner zeigt der Bereich die Sitzung dieses Fensters, und seine
Schaltflächen wirken auf sie; das Fenster Debuggen des Fensters hat den Rest. Während eine ADE-Sitzung
den Ordner debuggt, sagt das Fenster Debuggen des IDE-Fensters es, und das
Fenster startet keine eigene Debug-Sitzung, bis die der ADE endet.

**Die Änderungen des Agenten in einem laufenden Java-Programm.** Ändert der Agent eine Java-Datei,
während eine Java-Sitzung läuft, übernimmt das Programm die Änderung so, wie es
**Einstellungen → Debuggen → Codeänderungen in ein laufendes Java-Programm übernehmen** sagt: *Beim Speichern* lädt sie sofort,
*Nur mit „Debuggen: Codeänderungen übernehmen“* wartet auf **Codeänderungen übernehmen** im Bereich, und *Nie* behält den alten Code.
Die Konsole sagt, wie es lief, ebenso das nächste Ergebnis eines Debug-Werkzeugs des Agenten,
sodass der Agent weiß, ob das laufende Programm seine Änderung hat. Eine Methode, die schon
läuft, behält ihren alten Code, bis sie erneut aufgerufen wird; eine Änderung, die Java nicht laden kann
(eine neue Methode oder ein neues Feld), braucht eine neue Sitzung.

**Wie lange eine Sitzung lebt.** Eine Sitzung endet, wenn ihr Programm endet, wenn Sie
oder der Agent sie stoppen oder wenn ihr Chat endet. Eine, die 30 Minuten angehalten bleibt, ohne dass
jemand einen Schritt macht, sie liest oder sie im Bereich Debuggen zeigt, endet ebenfalls, mit
einer Zeile in ihrem Chat, die es sagt. Solange die eigene Sitzung des Agenten lebt, zählt sein Chat
nicht als untätig, sodass der Agent nicht unter ihr freigegeben wird.

## Tastenreferenz

Die ADE verwendet Ihre [Tastenbelegung](/docs/keymaps). Die Tastenkürzel unten sind die der Tastenbelegung CUA
(Ctrl wird auf einem Mac zu ⌘) und der Tastenbelegung Emacs; die Tastenbelegungen IntelliJ IDEA, VS Code und
Sublime Text entsprechen CUA, außer wo vermerkt.

| Aktion | Befehl | CUA | Mac | Emacs |
| --- | --- | --- | --- | --- |
| Die ADE öffnen / IDE-Fenster anzeigen | `window.openAde` | `Ctrl+Alt+A` | `⌥⌘A` | `C-x 5 a` |
| Neue Sitzung | `agent.newSession` | `Ctrl+Shift+N` oder `Ctrl+Shift+U` (IntelliJ IDEA: `Ctrl+Alt+J`) | `⇧⌘U` | `C-S-n` oder `C-S-u` |
| Fokus ins Eingabefeld | `agent.focusChat` | `Ctrl+Shift+J` | `⇧⌘J` | `C-S-j` |
| Seitenleiste ein- oder ausblenden | `agent.toggleChats` | `Ctrl+Shift+.` | `⇧⌘.` | `C-S-.` |
| Vorherige / nächste Sitzung | `agent.previousChat`, `agent.nextChat` | `Ctrl+Shift+[` / `]` | `⇧⌘[` / `]` | `C-S-[` / `]` |
| Nächster / vorheriger Bereich | `window.other`, `window.otherReverse` | `Alt+PgDn` / `Alt+PgUp` | `⌥PgDn` / `⌥PgUp` | `C-x o` / `C-x O` |
| Befehlspalette | `palette.show` | `Ctrl+Shift+P` | `⇧⌘P` | `M-x` |
| Jede Taste, in einer Liste | `help.keyboardShortcuts` | `Ctrl+/` | `⌘/` | `M-;` |
| Nächste Sitzung, die auf Sie wartet | `ade.nextWaiting` | `Ctrl+Alt+W` | `⌥⌘W` | `C-M-w` |
| Erste bis neunte Sitzung der Liste | `ade.goToSession1` … `9` | `Ctrl+1` … `9` | `⌘1` … `9` | `C-1` … `9` |
| Bereich Diff, Plan, Terminal, Dateien, Ausführen, Probleme, PR, Vorschau, Verlauf, Git | `tool.adeDiff` … `tool.adeGit` | `Ctrl+Alt+1` … `9`, `0` | `⌥⌘1` … `9`, `0` | `C-M-1` … `9`, `0` |
| Einmal erlauben | `agent.permission.allow` | `Ctrl+Alt+Y` | `⌥⌘Y` | `C-M-y` |
| Für diese Sitzung erlauben | `agent.permission.allowAlways` | `Ctrl+Alt+Shift+Y` | `⌥⇧⌘Y` | `C-M-S-y` |
| Ablehnen | `agent.permission.reject` | `Ctrl+Alt+X` | `⌥⌘X` | `C-M-x` |
| Als gelesen oder ungelesen markieren | `ade.toggleUnread` | `Ctrl+Alt+U` | `⌥⌘U` | `C-M-u` |
| Anheften oder lösen | `ade.togglePin` | `Ctrl+Alt+Shift+P` | `⌥⇧⌘P` | `C-M-S-p` |
| Archivieren | `ade.archiveSession` | `Ctrl+Alt+Shift+A` | `⌥⇧⌘A` | `C-M-S-a` |
| Geteilte Ansicht öffnen oder schließen | `ade.toggleSplit` | `Ctrl+Alt+\` | `⌥⌘\` | `C-M-\` |
| Den Modus wählen | `agent.selectMode` | `Ctrl+Alt+.` | `⌥⌘.` | `C-M-.` |
| Nächster Modus | `ade.cycleMode` | `Ctrl+Alt+Shift+M` | `⌥⇧⌘M` | `C-M-S-m` |
| Den Plan umsetzen | `ade.plan.implement` | `Ctrl+Alt+Shift+I` | `⌥⇧⌘I` | `C-M-S-i` |
| Den Plan ablehnen | `ade.plan.reject` | `Ctrl+Alt+Shift+X` | `⌥⇧⌘X` | `C-M-S-x` |
| Im Verlauf suchen | `ade.transcript.find` | `Ctrl+F` | `⌘F` | `C-s` |
| Sitzungen durchsuchen | `ade.searchSessions` | `Ctrl+Shift+F` | `⇧⌘F` | `C-S-f` |

In der Tastenbelegung Sublime Text unter Linux und Windows sind vorherige und nächste Sitzung
`Ctrl+Alt+Shift+[` und `]`. Die Palette der Tastenbelegung IntelliJ IDEA ist
`Ctrl+Shift+A`, und die von VS Code öffnet sich auch mit F1. In der Tastenbelegung IntelliJ IDEA auf
einem Mac bleiben `⌘1` … `⌘9` ihre Werkzeugfenster, daher sind die Sitzungen `⌃1` … `⌃9`.

In der ADE listet die Taste, die im Editor einen Kommentar umschaltet (`Ctrl+/` oder `M-;`
in Emacs), stattdessen jede Taste des Fensters auf: die Befehlspalette, die
nur die Befehle zeigt, die eine Taste haben. Die Tasten Ihrer Tastenbelegung für Suchen und In Dateien suchen
suchen im Verlauf und durchsuchen die Sitzungen, von überall im Fenster.
Die Tooltips der Chips für Modus und Modell im Eingabefeld und von **Senden** nennen ihre
Tasten, und die Menüs der Chips öffnen sich nach oben, über den Verlauf. Diese Tasten tun in einem IDE-Fenster nichts,
wo der Befehl nicht vorhanden ist: Die Taste geht weiter an das, was den Fokus hat.
**Sitzung → Zug stoppen** hat kein eigenes Tastenkürzel; Esc im Eingabefeld stoppt den Zug.
In der Dateiansicht ist `Ctrl+L` (`⌘L`) immer **Zitieren**, auch in den Tastenbelegungen,
die es an etwas anderes binden (Zeile auswählen in VS Code und Sublime Text,
recenter in Emacs); anderswo im Fenster behält es die Bedeutung Ihrer Tastenbelegung.

Tasten in einer fokussierten Liste oder einem fokussierten Feld:

| Wo | Tasten |
| --- | --- |
| Sitzungsliste | Enter öffnet, F2 benennt um, Delete (`⌘⌫` auf einem Mac) archiviert (löscht eine archivierte Sitzung), ↑ ↓ überspringen die Überschriften, Tippen geht in den Filter und Backspace bearbeitet ihn, Shift+F10 oder die Menütaste öffnet das Zeilenmenü |
| Eingabefeld | Enter sendet (reiht ein, während ein Zug läuft), Shift+Enter fügt eine Zeile hinzu, Esc stoppt (und hält die Warteschlange an), `@` erwähnt, `/` Befehle, ↑ ↓ frühere Prompts |
| Bereich Diff | K behält, U macht rückgängig, Alt+↓ / Alt+↑ nächster / vorheriger Block, Alt+Shift+↓ / Alt+Shift+↑ nächste / vorherige Datei, F springt zu einer Datei, H zeigt den Verlauf der Datei nach Zügen, Enter öffnet in der IDE |
| Verlauf | Page Up / Page Down, Ctrl+Home / Ctrl+End; Enter oder Space öffnet einen Werkzeugaufruf oder das Vorschaubild eines Bildes; Alt+↑ / Alt+↓ gehen zur vorherigen / nächsten Karte, die Menütaste öffnet ihr Menü, Esc lässt los; Ctrl+Shift+↑ / Ctrl+Shift+↓ (⌘↑ / ⌘↓) springen zum vorherigen / nächsten Prompt; Ctrl+F (die Suche Ihrer Tastenbelegung) sucht darin |
| Bildbetrachter | Ctrl+C kopiert das Bild, Ctrl+S speichert es, Esc schließt |
| Am Eingabefeld angedockte Anfrage | Enter im leeren Eingabefeld erlaubt einmal, Text und Enter lehnt mit dieser Begründung ab; am Dock wählen ← →, Enter antwortet, Esc lehnt ab, ↑ ↓ gehen zwischen wartenden Anfragen hin und her |
| Dialog Neue Sitzung | Space oder Enter legt den Schalter **Eigener Worktree** um |
| Bereich Verlauf | ↑ ↓ gehen die Prompts durch (Diese Sitzung), Enter zeigt den Prompt oder öffnet das Artefakt, ↓ im Filter wechselt in die Liste, Esc leert den Filter |
| Dateiansicht | `Ctrl+L` (`⌘L`) zitiert die Auswahl ins Eingabefeld, Ctrl+Klick (⌘-Klick) geht zur Definition, die Tasten Ihrer Tastenbelegung für Gehe zur Definition, Referenzen suchen, Dokumentation anzeigen und Zurück wirken auf den Cursor; in der Referenzliste zeigt Enter die Stelle, Esc schließt die Liste |

## Was ein IDE-Fenster braucht

Die ADE ist dafür da, Agenten laufen zu lassen und zu prüfen. Verwenden Sie hierfür ein IDE-Fenster
(**IDE-Fenster anzeigen**):

- **Dateien selbst bearbeiten.** Der Bereich Dateien und der Bereich Diff lesen nur und
  behalten oder machen rückgängig; jedes **In der IDE öffnen** führt zu einem IDE-Fenster.
- **Einstellungen**, einschließlich der Tastenbelegungen und der immer erlaubten Anfragen. **Ansicht →
  Einstellungen…** öffnet die Einstellungen eines IDE-Fensters auf **KI-Agent → ADE-Sitzungen**.
  Ist kein IDE-Fenster offen, bietet es sofort die eigenen Einstellungen der ADE an (**ADE:
  Einstellung ändern…**: ihre Benachrichtigungen, Automatisch weiter, Wachhalten, das Branch-Präfix
  eines neuen Worktrees und das Archivieren beim Merge), mit einem
  Link, der ein IDE-Fenster mit allen Einstellungen öffnet. Einige andere stehen ebenfalls in
  der Befehlspalette der ADE, unter den Namen der IDE, sodass sie ohne offenes IDE-Fenster
  funktionieren: **Agent: Dem Agenten die Werkzeuge von Editora geben** (die Werkzeuge von Editora für die
  Agenten der Sitzungen), **Agent: Den Agenten bitten,
  die Werkzeuge von Editora vorzuziehen** sowie **Design: App-Design festlegen…**, **Design:
  Editor-Design festlegen…** und **Design: Eigene Designs neu laden**. Eine neue Sitzung folgt einem
  Schalter sofort. Eine laufende Sitzung bekommt die Werkzeuge oder die Bevorzugung, wenn ihr
  Agent neu startet; ausgeschaltet erreichen die Werkzeuge keine Sitzung, die danach gestartet wird.
- **Die Werkzeuge des Agenten, die nur mit Fenster gehen.** Eine Sitzung ohne IDE-Fenster auf ihrem Ordner
  kann lesen, suchen, bearbeiten, Git, die Sprachserver, den Lokalen Verlauf und Review-Kommentare
  verwenden, Tests ausführen und [sie debuggen](#the-agent-debugs-a-test), bekommt aber keine Spring-Boot-Werkzeuge,
  keine Änderungsvorschläge und kein Anzeigen einer Datei angeboten. Öffnen Sie den Ordner in einem IDE-Fenster, um
  dem Agenten diese zu geben.
- **Programmläufe und Testergebnisse für einen Ordner, den ein IDE-Fenster offen hat.** Die
  Testergebnisse des Bereichs Ausführen und der Bereich Probleme zeigen nur, was ohne
  Fenster läuft; der Abschnitt Läuft des Bereichs Ausführen listet auch die eigenen Läufe des Fensters auf.
- **Ausführungskonfigurationen für Java, Spring Boot und kompilierte Sprachen** sowie jede
  Ausführungskonfiguration auf einem Deployment, in einem Terminal oder mit einem Schritt vor dem Start
  laufen in einem IDE-Fenster. **Starten** im Bereich Ausführen führt Shell-, Make-, npm-,
  Node.js- und Python-Konfigurationen selbst aus und startet die anderen im IDE-Fenster auf
  dem Ordner, wobei es eines öffnet, wenn keines offen ist.

Die eigenen Werkzeuge von Editora brauchen weder ein IDE-Fenster noch eine MCP-Einstellung: Der Agent einer Sitzung
bekommt sie (Diagnosen, Definitionen und Referenzen, Testergebnisse, lokaler
Verlauf), und eine Suche oder Frage, die keine Datei nennt, betrifft den Ordner der
Sitzung. Ist der [MCP-Server](/docs/mcp) in den Einstellungen aus, läuft der Server für die
Sitzungen der ADE trotzdem, aber nur sie können ihn aufrufen: Der Agent jeder Sitzung hat einen
eigenen Schlüssel, und seine Aufrufe bleiben in seinem eigenen Ordner. Ihre anderen MCP-Clients
brauchen die Einstellung eingeschaltet, wie bisher.

## Der Agent debuggt einen Test

Der Agent einer Sitzung kann einen fehlschlagenden Test unter dem Debugger ausführen, um zu sehen, warum er
fehlschlägt, ohne offenes IDE-Fenster: Java-Tests (Maven oder Gradle), Python-Tests
(pytest oder unittest) und Node-Tests (`node --test`). Er verwendet dieselben Werkzeuge wie
in einem IDE-Fenster: **debug_test** führt den Test mit den Haltepunkten aus, die er wählt,
und bekommt zurück, wo er angehalten hat (den Aufrufstapel und die Variablen), dann
**evaluate**, **debug_step**, **debug_state** und **debug_stop**, und
**breakpoints** listet, setzt und entfernt Haltepunkte. Der Editora-Agent hat
sie eingebaut; Claude Code, Codex und andere Agenten bekommen sie vom
[MCP-Server](/docs/mcp#debugging) von Editora.

- **Sie werden zuerst gefragt.** Das Starten eines Debug-Laufs fragt, ebenso jeder
  Ausdruck, den der Agent auswertet, da er Code im Programm ausführen kann. Schritte,
  Stopps und Haltepunkte fragen nicht. Im Modus Plan liest der Agent nur.
- **Haltepunkte gehören Ihnen.** Die Haltepunkte des Agenten kommen in dieselbe Liste wie
  die, die Sie in einem IDE-Fenster setzen: Sie erscheinen in dessen Randspalte, und Ihre halten
  auch den Lauf des Agenten an.
- **Die Sitzung geht nach dem Zug weiter,** bis der Agent oder Sie sie stoppen, sodass der
  Agent sie im nächsten Zug erneut lesen kann. Jeder Ordner führt höchstens vier
  Debug-Sitzungen aus und Editora acht; ein Start darüber hinaus wird abgelehnt, und nichts
  wird gestoppt, um Platz zu machen.
- **Mit einem IDE-Fenster auf dem Ordner** debuggt der Agent in diesem Fenster: Der
  Lauf erscheint in dessen Fenster Debuggen, wo Sie Schritte machen oder ihn übernehmen können. Solange eine
  Debug-Sitzung, die die ADE gestartet hat, noch auf dem Ordner läuft, bleiben die Aufrufe des Agenten
  in der ADE, bis sie endet. Ein IDE-Fenster auf dem Haupt-Checkout übernimmt nicht
  den Worktree einer Sitzung.

Sie verfolgen und steuern die Sitzung des Agenten im [Bereich Debuggen](#debug).

## Noch nicht da

Die ADE ist Alpha. Diese Dinge kommen noch:

- Branch-Blöcke, die über Sitzungen hinweg behalten bleiben.

## Fehlerbehebung

**Nichts passiert, wenn ich eine Sitzung öffne oder an sie sende.** Die Statusleiste sagt *KI ist
ausgeschaltet, daher kann kein Agent laufen*: Drücken Sie **KI einschalten** daneben, oder schalten Sie
**KI aktivieren** und den **KI-Agenten** unter [Einstellungen → KI](/docs/ai#turning-it-on)
aus einem IDE-Fenster ein.

**Der Agent ist nicht gestartet: Dem Ordner wird nicht vertraut.** Sie haben die Vertrauensfrage
abgelehnt. Öffnen Sie die Sitzung erneut und vertrauen Sie dem Ordner, oder vertrauen Sie ihm unter
[Vertrauenswürdige Ordner](/docs/trusted-folders).

**Die IDE sagt, der Chat „Läuft bereits woanders“.** Die ADE (oder ein anderes
IDE-Fenster) führt diesen Chat aus, und Editora hat ihn nach vorn geholt, statt
einen zweiten Agenten zu starten. Verwenden Sie ihn dort, oder stoppen Sie ihn zuerst dort.

**Eine fortgesetzte Sitzung zeigt keine früheren Züge.** Die Sitzung wurde begonnen, bevor
Editora Verlaufsprotokolle führte, und ihr Agent schickt das alte Gespräch nicht
zurück, wenn eine Sitzung fortgesetzt wird. Neue Prompts funktionieren weiterhin, und der Agent hat weiterhin seinen
Kontext.

**Der Worktree konnte nicht angelegt werden.** Lesen Sie die rote Meldung in der Statusleiste oder
unter **Ansicht → Nachrichtenprotokoll**: eine Basis, die keinen Branch nennt, ein Repository ohne
Commit oder ein Branch-Name, der schon verwendet wird. Korrigieren Sie das Feld und beginnen Sie erneut, oder
wählen Sie **Ohne Worktree starten**.

**Rückgängig im Bereich Diff hat nichts getan.** Die Datei hat sich geändert, seit der Bereich sie gelesen hat.
Die Statusleiste sagt es; sehen Sie sich den Block erneut an, oder verwenden Sie **Diff: Aktualisieren**.

**Die angezeigten Tasten sind Emacs-Tasten.** Editora beginnt mit der Emacs-Tastenbelegung, bis
Sie auf der Willkommensseite der IDE oder unter **Einstellungen → Tastenbelegungen** eine andere wählen. Ist
die ADE das einzige Fenster, öffnen Sie ein IDE-Fenster (`C-x 5 a`), um eine zu wählen.

**Das Fenster bleibt leer, bis ich klicke (Windows).** Einmal beobachtet, als ein anderes Fenster
die ADE beim Start verdeckte. Klicken Sie in das Fenster; passiert es wieder, bitte
[melden Sie es](/docs/troubleshooting).

---
title: ADE (Agent-Sitzungen)
description: "Ein zweites Editora-Fenster rund um Agent-Sitzungen: eine Liste von Chats über Projekte hinweg, jeder in einem eigenen Git-Worktree, mit Plan, Diff, Terminal, Dateien, Tests und Problemen neben dem Verlauf."
source: d716d48ffda0
---

Die **ADE** (agentische Entwicklungsumgebung) ist eine zweite Art von Editora-Fenster,
gemacht, um Coding-Agenten laufen zu lassen. Während das IDE-Fenster um Ihre
Dateien herum aufgebaut ist, ist die ADE um **Sitzungen** herum aufgebaut: eine Liste von Agent-Chats
über alle Ihre Projekte hinweg, in der Mitte der Verlauf des geöffneten Chats und ein
Seitenbereich mit dem, was dieser Chat tut: sein Plan, seine Änderungen, ein Terminal in
seinem Ordner, seine Tests und seine Probleme.

Sie führt dieselben Agenten aus wie das Panel [KI-Agent](/docs/ai#ai-agent), im selben
Editora, über dieselben Chats. Sie ist **Alpha**: Der Kopf sagt es, und Teile,
die unter [Noch nicht da](#not-there-yet) stehen, kommen noch.

## Wann Sie sie verwenden

| Verwenden Sie das Panel KI-Agent in einem IDE-Fenster, wenn… | Verwenden Sie die ADE, wenn… |
| --- | --- |
| Sie selbst am Code arbeiten und den Agenten nebenbei um Hilfe bitten | der Agent die Arbeit macht und Sie zusehen, antworten und prüfen |
| ein Chat auf einmal genügt | mehrere Chats gleichzeitig laufen, in einem Projekt oder in mehreren |
| Sie die Änderungen des Agenten sofort in Ihren geöffneten Puffern haben wollen | jeder Chat auf einem eigenen Branch arbeiten soll, getrennt von Ihren Dateien |
| Sie im Chat den Debugger, die Spring-Werkzeuge oder Änderungsvorschläge brauchen | Sie vor allem Verläufe lesen, Freigaben beantworten und Blöcke behalten oder rückgängig machen |

Sie können beides verwenden. Ein Chat, der im einen begonnen wurde, erscheint im anderen, und das Öffnen einer Datei
aus der ADE bringt Sie in ein IDE-Fenster.

## Bevor Sie beginnen

Die ADE führt den Agenten aus, den Sie für das Panel KI-Agent eingerichtet haben:

1. Schalten Sie KI und den KI-Agenten ein. Beide sind in einem neuen Editora aus. Solange sie
   aus sind, zeigen das leere Fenster der ADE und der Dialog **Neue Sitzung** **KI ist in Editora
   ausgeschaltet** mit einer Schaltfläche **KI einschalten**, die beides einschaltet, so wie
   **KI aktivieren** und **KI-Agent aktivieren** unter **Einstellungen → KI** (siehe
   [Einschalten](/docs/ai#turning-it-on)). Der Agent ist ein Programm auf Ihrem
   Computer: Er sendet Ihre Prompts und die Dateien, die er liest, an seinen Anbieter
   (Anthropic, bei Claude Code). **Starten** bleibt aus, bis KI eingeschaltet ist.
2. Installieren Sie einen ACP-Agenten und prüfen Sie seinen Befehl unter **Einstellungen → KI-Agent**.
   Das leere Fenster der ADE listet die Agenten auf, die es auf diesem Computer gefunden hat.

Wird KI später ausgeschaltet, sagt das Öffnen eines Chats oder das Senden an ihn *KI ist ausgeschaltet, daher kann kein
Agent laufen*, mit **KI einschalten** daneben.

Ist die ADE das erste Fenster, das Editora überhaupt öffnet, fragt ihr leeres Fenster auch,
welche Tasten Ihre Finger kennen, wie es die Willkommensseite der IDE tut: Wählen Sie eine Tastenbelegung, oder
behalten Sie die vorhandene.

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
wechselt zwischen den beiden Fenstern hin und her. Es zeigt das IDE-Fenster auf dem Ordner des
Chats, den Sie offen haben (seinem Worktree, wenn er einen hat); ohne offenen Chat auf dem
Projekt der ADE, wenn [Projekte](/docs/workspace) eingeschaltet sind, sonst das IDE-Fenster, das Sie
zuletzt verwendet haben, sonst ein neues. **Fenster → IDE-Fenster zum Projekt anzeigen** öffnet
stattdessen das Projekt des Chats statt seines Worktrees.

Ein Worktree öffnet sich in der IDE als temporäres Projekt: Er wird nicht zu Ihrer
Projektliste hinzugefügt und wird vergessen, wenn sein IDE-Fenster sich schließt. Ein Projekt, das Sie
für diesen Ordner schon hatten, wird verwendet, und es bleibt.

### Wie die beiden Fenster zusammenhängen

- **Eine Liste von Chats.** Die Seitenleiste der ADE und die Liste [Chats](/docs/ai#chats) des
  IDE-Panels sind dieselbe Liste. Ein Chat, der in einem hinzugefügt, umbenannt,
  archiviert oder gelöscht wird, erscheint sofort im anderen.
- **Ein Agent pro Chat.** Ein Chat, den ein IDE-Fenster ausführt, erscheint live in der ADE:
  Beide zeigen denselben Verlauf, und ein Prompt, der in einem von beiden getippt wird, geht an denselben
  Agenten. Öffnen Sie in der IDE einen Chat wieder, den die ADE ausführt, kommt die ADE
  auf diesem Chat nach vorn, statt einen zweiten Agenten zu starten.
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
  ADE offen, fragt es nur, wenn etwas läuft. Das Schließen der ADE, während Chats
  arbeiten, fragt zuerst (**Schließen und stoppen**), ebenso das Archivieren einer arbeitenden
  Sitzung (**Archivieren und stoppen**); die Chats bleiben in der Liste.

Die ADE merkt sich ihre Größe, ihre Position, die Spaltenbreiten und den Seitenbereich, den Sie
offen gelassen haben.

## Das Fenster

![Das ADE-Fenster: Die Seitenleiste Sitzungen listet fünf Chats unter Editora und web auf, einer arbeitet, einer wartet auf Sie und drei sind fertig; der Verlauf zeigt einen laufenden Zug mit Werkzeugzeilen, der Antwort des Agenten und der Aufgabenliste, die über dem Eingabefeld angeheftet ist; der Bereich Plan rechts zeigt dieselben vier Aufgaben, zwei davon erledigt](/screenshots/docs/ade-window.png "Fünf Chats in zwei Projekten. Der offene arbeitet in seinem eigenen Worktree, mit seinem Plan daneben.")

- **Die Sitzungsleiste** links listet Ihre IDE-Projekte auf, jedes mit seinen
  Chats.
  **Fenster → Chatliste ein-/ausblenden** (`Ctrl+Shift+.`) blendet sie aus oder ein.
- **Der Verlauf** in der Mitte zeigt den offenen Chat, mit dem
  [Sitzungskopf](#the-session-header) darüber und dem Eingabefeld darunter.
  Ist die [geteilte Ansicht](#two-sessions-side-by-side) offen, zeigt er zwei Chats
  nebeneinander, jeden mit seinem eigenen Kopf.
- **Der Seitenbereich** rechts zeigt jeweils einen Bereich, gewählt über die
  Leiste mit Schaltflächen am rechten Fensterrand.
- **Der Kopf** trägt die Menüs (Datei, Sitzung, Ansicht, Fenster), den Titel,
  die Plakette **Alpha** und **IDE-Fenster anzeigen**. Auf einem Mac sind die Menüs in der
  Menüleiste des Systems. Der Titel nennt den Chat, den Sie offen haben, und sein Projekt
  (*hello — calc* oder *hello — Kein Projekt*).
- **Die Statusleiste** zeigt Meldungen auf ihrer linken Seite, bernsteinfarben, wenn ein Chat auf
  Sie wartet, und rot bei einem Fehler. **Ansicht → Nachrichtenprotokoll** bewahrt sie alle auf.

**Ansicht → Befehlspalette** (`Ctrl+Shift+P`, `⇧⌘P` auf einem Mac, `M-x` in Emacs)
listet die Befehle der ADE auf. `Alt+PgDn` und `Alt+PgUp` (`C-x o` und `C-x O` in
Emacs) bewegen den Fokus zwischen der Seitenleiste, dem Verlauf und dem Seitenbereich.

## Sitzungen

Eine Sitzung ist ein Agent-Chat: sein Verlauf, sein Agent und der Ordner, in dem er
arbeitet.

### Eine beginnen

Drücken Sie **Neue Sitzung** in der Seitenleiste oder `Ctrl+Shift+N` (**Agent: Neue
Sitzung**; `Ctrl+Alt+J` in der Tastenbelegung IntelliJ IDEA, `⇧⌘U` auf einem Mac).
`Ctrl+Shift+U` funktioniert auch, außer in einem Textfeld unter Linux, wo die Eingabemethode
es zum Eintippen eines Unicode-Zeichens nimmt. Der Dialog fragt nach:

- **Projektordner**: Ihre IDE-Projekte nach Namen, in der Reihenfolge der Seitenleiste, dann
  die anderen Ordner, die Ihre Chats verwenden, dann **Keiner** für einen privaten, leeren Ordner,
  den nur dieser Chat verwendet. **Anderer Ordner…** wählt einen anderen. Der Dialog öffnet sich
  auf dem Projekt der Zeile, auf der Sie in der Seitenleiste stehen, oder des Chats, den Sie
  offen haben.
- **Eigener Worktree**: ob der Chat einen eigenen Git-Worktree bekommt (siehe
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
- **Erste Eingabe** (optional): wird beim Start der Sitzung gesendet.

![Der Dialog Neue Sitzung: Projektordner /home/ada/workspace/Editora, Eigener Worktree eingeschaltet mit dem Branch-Namen readme-badges, abgezweigt von master, Agent Claude Code, eine erste Eingabe und die Schaltflächen Abbrechen und Starten](/screenshots/docs/ade-new-session.png "Ein neuer Chat in seinem eigenen Worktree, auf agent/readme-badges.")

Drücken Sie **Starten**. In einem Ordner, dem Sie nicht [vertraut](/docs/trusted-folders) haben,
bittet Editora Sie zuerst, ihm zu vertrauen, wie es die IDE tut; lehnen Sie ab, startet
nichts. Ein Chat ohne Titel nimmt einen aus seinem ersten Prompt.

### Die Seitenleiste

Die Seitenleiste zeigt Ihre IDE-Projekte, dieselbe Liste wie der Projektumschalter der IDE,
jedes mit seinen Chats. Von oben:

- **Braucht Sie**: jeder Chat, der auf Ihre Antwort wartet, auf einem Ordner, dem Sie noch nicht
  vertraut haben, oder fehlgeschlagen und noch nicht angesehen, aus jedem Projekt, jeder mit dem Namen
  seines Projekts. Dieser Abschnitt ist immer offen, sodass ein eingeklapptes Projekt nie einen Chat verbirgt, der
  Sie braucht. Sobald Sie einen fehlgeschlagenen Chat geöffnet haben, kehrt er unter sein
  Projekt zurück, mit seinem ⊗. Projekte auf einem entfernten Host werden nicht aufgeführt: Die ADE führt
  ihre Chats auf diesem Computer aus.
- **Ihre verwendeten Projekte**: die mit Chats oder mit einem offenen IDE-Fenster; das
  zuletzt verwendete kommt zuerst. Die Überschrift eines Projekts zeigt seinen Namen, wie viele Chats
  es hat, und ein **+**, das darin eine neue Sitzung beginnt.
- **Alle Projekte (N)**: Ihre anderen IDE-Projekte, eingeklappt, bis Sie den Abschnitt öffnen.
- **Andere Ordner**: Chats in einem Ordner, der kein IDE-Projekt ist. **Als Projekt
  hinzufügen** auf der Überschrift eines Ordners fügt ihn den Projekten der IDE hinzu; Editora tut
  das nie von selbst. Ein Projekt, das Sie in der IDE entfernen, behält seine Chats; sie
  wandern hierher.
- **Kein Projekt**: Chats in einem privaten Ordner.

Klappen Sie eine Überschrift mit ihrem Pfeil, einem Doppelklick oder `Left` und `Right` ein; Editora
merkt sich, was Sie einklappen. Klicken Sie mit rechts auf eine Überschrift für **Neue Sitzung hier**,
**In IDE öffnen**, **Als Projekt hinzufügen** und **Einklappen**. Beginnen Sie in der Liste zu tippen,
um sie zu filtern: Der Filter trifft Chattitel, Ordner, Branches und Projektnamen
und öffnet jede Überschrift, während Sie tippen.

**Fenster → ADE öffnen** in einem IDE-Fenster öffnet die ADE auf dem Projekt dieses Fensters,
mit dessen neuestem Chat ausgewählt. Die Chatliste der IDE sagt, wie viele der
Chats des Projekts die ADE hat (**2 im ADE**); klicken Sie darauf, um dasselbe zu tun.

In einer Gruppe kommen angeheftete Chats zuerst, dann die neuesten. Jede Zeile zeigt den Titel des Chats,
eine zweite Zeile mit **Angeheftet**, dem Branch, wie lange die letzte Verwendung her ist, und dem Agenten,
und an ihrem rechten Ende den Pull Request des Chats und seinen Zustand. Ein fetter Titel bedeutet,
dass etwas passiert ist, das Sie noch nicht gesehen haben.

Das Symbol vor dem rechten Rand ist der Pull Request des Chats, in Form und Farbe
nach seinem Zustand. Fahren Sie darüber, um *PR #12 · offen · Checks bestanden* zu lesen; klicken Sie darauf, um
den Bereich PR für diesen Chat zu zeigen. Ein Chat ohne Pull Request zeigt keines.

| Symbol | Pull Request |
| --- | --- |
| Pfeil zurück in die Basis (grün) | Offen |
| Punkte, wo die Linie sein wird (grau) | Entwurf |
| Linie, die in die Basis biegt (lila) | Gemergt |
| Kreuz (rot) | Geschlossen |
| Gestrichelter Umriss (grau) | In diesem Fenster noch nicht gelesen: Zeigen Sie den Chat einmal, um ihn zu lesen |
| Häkchen-Abzeichen auf dem Symbol | Bereit zum Mergen: fertig, und sein Worktree-Branch hat Commits, die sein Basis-Branch nicht hat (ein Branch-Symbol trägt das Abzeichen, wenn es noch keinen Pull Request gibt) |

Die ADE liest nur den Pull Request des angezeigten Chats, daher ist das Symbol eines Chats das, was die
Forge sagte, als Sie ihn zuletzt in diesem Fenster angesehen haben. Ein Chat hat einen Pull
Request, daher folgt dem Symbol keine Anzahl.

Der Punkt am rechten Ende sagt, was der Chat tut:

| Punkt | Zustand |
| --- | --- |
| Gefüllter blauer Punkt | Ungelesen: Ein Zug ist fertig, den Sie noch nicht angesehen haben |
| Grauer Ring | Arbeitet: Ein Zug läuft |
| ! in einem bernsteinfarbenen Punkt | Wartet auf Sie: Der Agent hat um Erlaubnis gebeten |
| × in einem roten Punkt | Fehlgeschlagen: Der letzte Zug endete mit einem Fehler |
| (keiner) | Untätig, gestoppt oder fertig und gesehen |

Jeder Zustand hat seine eigene Form, sodass Sie die Farbe nie brauchen, um sie zu unterscheiden,
und sein Tooltip und der gesprochene Text der Zeile nennen ihn. Liegt der Zeiger über einer
Zeile, nimmt **…** den Platz des Punkts ein: Klicken Sie darauf für das Menü der Zeile (die Menütaste oder
Shift+F10 öffnen dasselbe Menü von der Tastatur aus). Beginnt ein Chat auf
Sie zu warten, sagt die Statusleiste *„Titel“ wartet auf Sie*.

**Sitzung: Zur nächsten wartenden Sitzung** (`Ctrl+Alt+W`) zeigt den nächsten Chat,
der auf Ihre Antwort wartet, nach dem ausgewählten. Wenn Sie die Anfrage eines Chats beantworten
und er nichts mehr fragt, kommt der nächste Chat, der auf Sie wartet, von
selbst nach vorn; schalten Sie das unter **Einstellungen → KI-Agent → ADE-Sitzungen** aus. `Ctrl+1` bis
`Ctrl+9` zeigen den ersten bis neunten Chat der Liste, so wie sie angezeigt wird.

### Benachrichtigungen

Die ADE zeigt eine Desktop-Benachrichtigung, wenn ein Chat, den sie ausführt, auf Sie wartet,
seinen Zug beendet oder fehlschlägt. Unter **Einstellungen → KI-Agent → ADE-Sitzungen** hat jeder
der drei Fälle seine eigene Auswahl: **Nie**, **Wenn ich sie nicht ansehe** (der
Standard: Das ADE-Fenster ist nicht vorn oder zeigt einen anderen Chat; ein Chat auf
einer der beiden Seiten der geteilten Ansicht zählt als angezeigt) oder **Immer**.
Ein Chat, den ein IDE-Fenster ausführt, benachrichtigt aus diesem Fenster, wie es das Panel KI-Agent
schon immer getan hat.

**Sitzungen filtern** oben trifft Titel, Ordner und Branches. Das Tippen eines
Buchstabens in der Liste geht in den Filter. **Archivierte zeigen** schaltet die Liste auf
Ihre archivierten Chats um.

### Öffnen und fortsetzen

Das Auswählen eines Chats zeigt seinen Verlauf, startet aber nie seinen Agenten. Ein Chat, dessen
Agent hier nicht läuft, wird schreibgeschützt aus seinem Verlaufsprotokoll gezeigt, unter einer
Zeile mit seinem Titel und einer Schaltfläche **Öffnen**. **Öffnen** (oder Enter) setzt ihn fort,
was den Prozess des Agenten wieder startet; ebenso das Senden eines Prompts aus dem
Eingabefeld darunter, und der Prompt wird gesendet, sobald der Agent wieder da ist. Der fortgesetzte
Chat beginnt mit dem, was sein Protokoll zeigte. Ein Agent, der das alte Gespräch beim
Fortsetzen zurückschickt, zeigt stattdessen dieses.

Jeder in der ADE begonnene Chat schreibt, was sein Verlauf zeigt, in ein Protokoll in Ihrem
Editora-Ordner, `sessions/<id>.jsonl`, nur für Sie lesbar. API-Schlüssel,
Umgebungsvariablen mit geheimen Namen und bekannte Token-Formate werden verborgen,
bevor irgendetwas geschrieben wird. Das Löschen des Chats löscht sein Protokoll. Ein Chat aus der Zeit,
bevor Editora Protokolle führte, zeigt nur seinen Titel und **Öffnen**.

### In Chats suchen

**Im Transkript suchen** (`Ctrl+F` im Verlauf, die Suchtaste Ihrer Tastenbelegung oder
**Sitzung → Plan und Zug → Im Transkript suchen…**)
öffnet die Suchleiste über dem angezeigten Verlauf, auch dem eines geschlossenen Chats: Enter und
Shift+Enter gehen durch die Treffer, und der Eintrag, der einen enthält, wird
in den sichtbaren Bereich gescrollt und markiert.

**Sitzungen durchsuchen** (**Sitzung → Sitzungen durchsuchen…**) fragt nach Wörtern und findet sie im
Protokoll jedes Chats, archivierte eingeschlossen, ohne einen Agenten zu starten. Die
gefundenen Stellen werden mit ihrem Chat und den Wörtern um sie herum aufgeführt; die Wahl
einer Stelle zeigt diesen Chat mit der Suchleiste auf den Wörtern geöffnet.

**Agent: Nächster Chat** und **Agent: Vorheriger Chat** (`Ctrl+Shift+]` und
`Ctrl+Shift+[`) bewegen sich durch die Liste.

Solange irgendein Chat arbeitet, hält Editora den Computer davon ab, in den Ruhezustand zu gehen, sodass ein
langer Zug nicht abgebrochen wird.

### Ruhende Sitzungen

Der Agent eines Chats ist ein Programm, das auf Ihrem Computer läuft, und mehrere davon brauchen
viel Speicher. Wenn also zehn Minuten lang niemand einen Chat verwendet hat (kein Zug
läuft, keine Berechtigungskarte, kein Plan und kein Subagent wartet, und er ist nicht auf dem Bildschirm), stoppt Editora
seinen Agenten. Der Chat behält seinen Verlauf und seinen Platz in der Seitenleiste, und sein
Zustand ändert sich nicht: Ein ruhender Chat ist kein fehlgeschlagener. Der Verlauf sagt,
dass der Agent gestoppt wurde.

Das Öffnen des Chats (**Öffnen** oder Enter in der Liste) oder das Senden eines Prompts
setzt ihn fort. Während er fortgesetzt wird, sagt der Name des Agenten unter dem Eingabefeld
*wird fortgesetzt…*, ebenso die Statusleiste; ein Prompt, den Sie gesendet haben, wird gesendet, sobald der
Agent wieder da ist.

Editora hält außerdem höchstens sechs Agenten gleichzeitig in einem ADE-Fenster am Laufen. Startet
ein weiterer, gibt der am längsten nicht verwendete Chat, der untätig und nicht auf dem Bildschirm ist,
seinen Agenten zuerst ab. Ein Chat, der arbeitet oder auf Sie wartet, wird nie
gestoppt, sodass mehr als sechs laufen können, solange sie beschäftigt sind. Der Editora-Agent läuft
innerhalb von Editora und zählt nicht.

### Zwei Sitzungen nebeneinander

**Sitzung: Geteilte Ansicht umschalten** öffnet eine zweite Seite in der mittleren Spalte,
neben dem Chat, den Sie offen haben. Jede Seite hat ihren eigenen Verlauf, ihren eigenen Abschlusskasten
und ihr eigenes Eingabefeld, sodass Sie einem Agenten bei der Arbeit zusehen können, während Sie dem
anderen antworten.

- Eine Seite hat den Fokus: Ein Streifen darüber zeigt einen gefüllten Punkt, sagt
  *(fokussiert)* und hat eine dickere Oberkante. Der Streifen der anderen Seite zeigt einen hohlen
  Punkt.
- Ein Klick in eine Seite oder das Bewegen der Tastatur hinein gibt ihr den Fokus.
- Das Auswählen eines Chats in der Seitenleiste zeigt ihn auf der fokussierten Seite, und der Seitenbereich
  folgt dem Chat der fokussierten Seite.
- Ein Chat erscheint nur auf einer Seite: Die Wahl des Chats, den die andere Seite zeigt, verschiebt
  stattdessen den Fokus dorthin.
- `Alt+PgDn` und `Alt+PgUp` (`C-x o` und `C-x O` in Emacs) besuchen beide Seiten.
- **Sitzung: Geteilte Ansicht umschalten** schließt erneut die Seite, die nicht den Fokus hat.

Jede Seite behält Platz für ihren Verlauf und ihr ganzes Eingabefeld, Senden und die
Chips für Modell und Modus eingeschlossen: Das Öffnen der Teilung verschmälert den Seitenbereich, und
wenn das nicht reicht (wie bei der Standardgröße des Fensters), blendet es ihn aus und sagt
es. Seine Schaltfläche in der Leiste zeigt ihn wieder. Das Schließen der Teilung gibt dem Bereich seine
Breite zurück.

Die ADE merkt sich die Teilung, die Chats auf jeder Seite und die Position des Trenners
und öffnet sich beim nächsten Mal mit ihnen. Bei geschlossener Teilung öffnet sie sich mit dem
Chat, den Sie offen hatten.

### Umbenennen, anheften, archivieren, löschen

Klicken Sie mit rechts auf einen Chat, oder verwenden Sie das Menü **Sitzung**, das auf den in der Liste
ausgewählten Chat wirkt:

| Aktion | Befehl | In der Liste |
| --- | --- | --- |
| Umbenennen | **Sitzung: Umbenennen…** | F2 |
| Anheften oder lösen | **Sitzung: Anheften oder lösen** | |
| Als gelesen markieren, oder als ungelesen, um später darauf zurückzukommen | **Sitzung: Als gelesen oder ungelesen markieren** | |
| Archivieren: Der Agent stoppt, und der Chat verlässt die Liste | **Sitzung: Archivieren** | Delete oder Backspace |
| Einen archivierten Chat zurückholen | **Sitzung: Archivieren** oder **Zurückholen** in seinem Menü | |
| Nach Rückfrage aus der Liste löschen | **Sitzung: Löschen…** | Delete oder Backspace bei einem archivierten Chat |

Das Archivieren bietet **Rückgängig** in der Statusleiste an. Das Löschen lässt sich nicht rückgängig machen; die
eigenen Sitzungsdateien des Agenten bleiben dort, wo der Agent sie aufbewahrt. Hat der Chat einen
Worktree, fragt das Archivieren oder Löschen auch nach dem Worktree (siehe
[Einen Worktree entfernen](#removing-a-worktree)).

## Worktrees

Auf einem Projekt in einem Git-Repository arbeitet eine neue Sitzung standardmäßig in einem **eigenen
Git-Worktree**: einem separaten Checkout des Repositorys, auf einem neuen Branch,
sodass die Änderungen des Agenten von Ihrer Arbeitskopie und von anderen Chats getrennt bleiben.

Im Dialog Neue Sitzung:

- **Eigener Worktree** ist der Schalter. Die erste Sitzung eines Projekts hat ihn eingeschaltet; danach
  beginnt er so, wie die letzte Sitzung des Projekts ihn hinterlassen hat.
- **Branch-Name** folgt einem festen Präfix `agent/`. Lassen Sie ihn leer, und der
  Branch wird nach dem ersten Prompt benannt (`agent/fix-login`, dann
  `agent/fix-login-2`, falls dieser vergeben ist). Ein Name, den Sie tippen und den ein Branch schon
  hat, wird abgelehnt.
- **Basis-Branch** (nach **von**) ist der Ausgangspunkt des Branches. Leer bedeutet den
  Branch, den Ihr Projekt ausgecheckt hat; Sie können einen anderen Branch oder einen Commit eintippen.

Der Ordner des Worktrees wird **neben dem Repository** angelegt, benannt
`<repository>-agent-<name>`, an derselben Stelle, die die
[Worktree-Chats](/docs/ai#chats-in-worktrees-of-their-own) der IDE verwenden. Der Chat wird
unter seinem Projekt aufgeführt, und seine Zeile zeigt den Branch. Dem Worktree wird
vertraut, wenn dem Projekt vertraut wird.

Der Worktree beginnt beim letzten Commit. Hat Ihr Projekt nicht committete
Änderungen, sagt die erste Zeile des Chats, wie viele davon ihm fehlen und wo sie
bleiben.

Kann der Worktree nicht angelegt werden (die Basis ist kein Branch oder Commit, das
Repository hat noch keinen Commit, der Name ist vergeben, oder Git schlägt fehl), sagt die Statusleiste
in Rot, warum, und nichts startet, bis Sie **Ohne Worktree starten** wählen,
was denselben Chat im Projektordner startet.

Schalten Sie **Eigener Worktree** aus, damit der Agent im Projektordner selbst arbeitet.

### Einen Worktree entfernen

Wenn Sie einen Chat archivieren oder löschen, der einen Worktree hat, prüft Editora, was der
Worktree enthält, und fragt. **Abbrechen** ist immer der Standard.

- **Nichts zu verlieren** (keine nicht committeten Änderungen, keine Commits nur auf seinem Branch):
  **Worktree entfernen** entfernt den Ordner und seinen Branch.
- **Er enthält Arbeit**: Die Frage nennt den Ordner und den Branch und sagt, was
  verloren ginge: nicht committete Änderungen, Commits, die kein Remote hat, oder beides. **Worktree
  löschen** entfernt den Ordner und mit ihm die nicht committeten Änderungen. Ein
  Branch mit eigenen Commits wird immer behalten.

So oder so nennt die Frage auch die ignorierten Dateien des Worktrees (etwa
`.env`), da sie mit dem Ordner gehen.

Antworten Sie mit Nein, bleibt der Worktree. Rückgängig nach einem Archivieren holt den Chat zurück und
behält den Worktree, wenn Sie rückgängig machen, bevor Sie geantwortet haben; ein bis dahin entfernter Worktree
bleibt entfernt. Bevor er geht, bewahrt Editora den Stand des Worktrees auf, und das erneute Öffnen
des Chats legt den Worktree daraus wieder an. Hat sich sein Branch
inzwischen weiterbewegt, kommt der Worktree dort zurück, wo er war, auf einem losgelösten HEAD, und die
Statusleiste bietet an, den Branch auszuchecken.

Ist dem Projektordner noch nicht vertraut, fragt der erste Chat in einem Worktree
einmal, ob Sie dem Projekt und seinen Agent-Worktrees vertrauen; die später angelegten
Worktrees fragen nichts.

### Der Sitzungskopf

Eine Zeile über dem Verlauf sagt, wo der Chat arbeitet:

- **In einem Worktree**: das Projekt, der Basis-Branch → der Branch des Worktrees und
  **+N −M**, die gegenüber der Basis hinzugefügten und entfernten Zeilen, nicht committete Änderungen
  eingeschlossen. Die Zahlen folgen den Änderungen des Agenten, einen Moment, nachdem sie sich gesetzt haben.
- **Im Projektordner**: das Projekt und sein Branch.

Klicken Sie auf den Branch, um diesen Ordner in einem IDE-Fenster zu öffnen. **Prüfen** zeigt die
Änderungen des Chats im [Bereich Diff](#diff). Das Menü **Branch** enthält die Wege
zurück und das Übergeben, siehe unten. Hat der Chat einen Pull Request, sitzt sein
[Banner](#pr) direkt unter dieser Zeile.

Nach einem Squash oder Cherry-Pick zählen die Zahlen nur, was sich seitdem geändert hat: Die
zusammengefasste Arbeit ist schon in der Basis. Ein Befehl, der gerade nicht wirken kann, ist
in den Menüs und der Palette ausgegraut, und sein Tooltip sagt, warum. Ist die Zeile
schmal, wie in der geteilten Ansicht, bleiben der Branch und das Menü **Branch**; der
Rest macht Platz, und **Prüfen** wandert ins Menü.

### Die Arbeit zurückholen

Bei einem Chat in einem Worktree bringt das Menü **Branch** (und die gleichnamigen Befehle **Sitzung**)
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
die Frage sagt es, und **Branch pushen…** nennt sie. Keiner davon läuft,
während der Zug des Agenten läuft, und ändert sich der Worktree, während die Frage
offen ist, landet nichts: Sehen Sie noch einmal hin und führen Sie ihn erneut aus.

Nichts bleibt je halb gemergt. Würde der Merge oder ein Commit Konflikte erzeugen, oder hat
der Ordner, in dem die Basis ausgecheckt ist, nicht committete Änderungen an denselben
Dateien, sagt Editora, warum, und ändert nichts: Mergen Sie zuerst die Basis in den Branch
(oder bitten Sie den Agenten darum), oder committen Sie diese Änderungen dort.

Nach einem Merge zeigt der Kopf **In … gemergt** mit dem Namen der Basis, und die Statusleiste
bietet **Archivieren und Worktree entfernen…** an.

### Übergeben

Ein Chat kann zwischen dem Projektordner und einem Worktree wechseln, in beide Richtungen, und
dort mit demselben Gespräch weitermachen:

- **An Worktree übergeben…**, bei einem Chat im Projektordner, legt einen
  Worktree an und nimmt die nicht committeten Änderungen des Projekts mit. Der Projektordner
  bleibt sauber zurück.
- **An Projektordner übergeben…**, bei einem Chat in einem Worktree, bringt die
  Commits und Änderungen des Worktrees als nicht committete Änderungen zurück in den Projektordner,
  damit Sie sie prüfen und committen. Der Projektordner muss sauber sein, und
  die Änderungen dürfen nicht mit ihm in Konflikt stehen; sonst bewegt sich nichts, und die
  Statusleiste sagt, warum. Der Worktree bleibt, bis Sie ihn entfernen.

Ein Chat wechselt nur zwischen Zügen und nur, wenn kein IDE-Fenster ungespeicherte Dateien
in dem Ordner hat, den er verlässt. Ein Chat mit einem anderen Agenten als dem Editora-Agenten kann
nur vor seinem ersten Prompt wechseln: Solche Agenten behalten ihre Sitzung in dem Ordner,
in dem sie begonnen haben.

## Das Eingabefeld

Das Prompt-Feld unter dem Verlauf:

| Taste | Bewirkt |
| --- | --- |
| Enter | Den Prompt senden (**Senden**); während ein Zug läuft, ihn einreihen |
| Shift+Enter | Eine neue Zeile |
| Esc | Den laufenden Zug stoppen (**Stopp**) |
| `@` | Eine Datei, ein Symbol oder die Git-Änderungen erwähnen |
| `/` | Die eigenen Befehle des Agenten |
| ↑ / ↓ | Ihre früheren Prompts in diesem Chat (in einem leeren Feld) |

`Ctrl+Shift+J` (**Agent: Zum Chat**) setzt den Fokus von überall im Fenster in das Eingabefeld.
Läuft der Chat in einem IDE-Fenster, sagt das Eingabefeld
es, und was Sie senden, geht an den Agenten dieses Fensters.

Ist die Zeile unter dem Prompt-Feld kurz, zum Beispiel bei offenem Seitenbereich
oder auf einer Seite der geteilten Ansicht, zeigt **📎 Dateien anhängen** nur seine Büroklammer. Ist
noch weniger Platz, wird der Name des Agenten ausgeblendet; die Zeile des Chats in der Seitenleiste
nennt seinen Agenten weiterhin. Die Auswahlen für Modell und Modus und **Senden** bleiben vollständig.

### Erwähnungen, Anhänge und Befehle

Wie im Agent-Panel der IDE:

- Tippen Sie `@`, um eine der Dateien oder eines der Symbole des Chat-Ordners oder seine Git-Änderungen
  zu erwähnen; der Agent bekommt, was Sie erwähnen, mit dem Prompt. Das erste `@` in einem
  Ordner liest diesen ein, daher dauert ein großer Ordner einen Moment.
- Klicken Sie auf 📎, fügen Sie Dateien oder ein Bild ein, oder ziehen Sie Dateien auf das Feld, um sie anzuhängen.
  Jede erscheint als Chip über dem Feld; × oder Backspace in einem leeren Feld nimmt sie
  wieder weg. Der Prompt im Verlauf sagt, was mit ihm ging.
- Tippen Sie `/` für die eigenen Befehle des Agenten (etwa `/compact` von Claude Code).
- ↑ in einem leeren Feld holt Ihre früheren Prompts in diesem Chat zurück.

### Die Warteschlange

Senden Sie, während der Agent arbeitet, wartet der Prompt in einer Warteschlange über dem Feld; er
geht, wenn der Zug endet, einer nach dem anderen, in Reihenfolge. Jeder eingereihte Prompt hat
**Jetzt senden** (den Zug stoppen und diesen zuerst senden), **Bearbeiten** (zurück ins
Feld) und **Entfernen**. Hat der Agent gestoppt, wartet die Warteschlange auf Sie: **Jetzt
senden** setzt den Prompt zurück ins Feld und startet den Agenten wieder, und Enter
sendet ihn.

### Kontext und Verbrauch

Neben **Senden** zeigt eine Anzeige, wie viel vom Kontextfenster des Agenten der Chat
verwendet, bernsteinfarben ab 80 % und rot ab 95 %; ihr Tooltip enthält die Tokens und was
die Sitzung gekostet hat, wenn der Agent es sagt.

### Modus und Modell

Neben **Senden** zeigen zwei Chips das **Modell** und den **Modus** der Sitzung. Der Modus
sagt, wie weit der Agent gehen darf, ohne zu fragen: Bei Claude Code fragt **Fragen**
vor jeder Änderung und jedem Befehl, **Bearbeiten** ändert Dateien ohne Nachfrage,
**Plan** schaut nur und plant, und **Auto** entscheidet jede Berechtigung selbst.
Andere Agenten listen ihre eigenen Modi und Modelle. Klicken Sie auf einen Chip, oder gehen Sie mit Tab hin und
drücken Space, um einen anderen zu wählen; der Chip folgt, wenn der Agent von
selbst wechselt (etwa nachdem Sie einen Plan genehmigt haben).

- **Modus wählen…** (`Ctrl+Alt+.`, `⌥⌘.` auf einem Mac) und **Modell wählen…** öffnen dieselben
  Auswahlen in einer Auswahlliste; **Nächster Modus** (`Ctrl+Alt+Shift+M`, `⌥⇧⌘M`) geht zum
  nächsten Modus, wie es Shift+Tab in Claude Code tut. Sie stehen unter **Sitzung → Modus
  und Modell**. Shift+Tab selbst bewegt den Fokus weiterhin zurück.
- Ein Modus, der Freigabefragen überspringt (Auto, bypass), erscheint bernsteinfarben mit ⚠: Der
  Agent handelt, ohne Sie zu fragen.
- Bietet der Agent eine Denkstufe an, wählt ein dritter Chip, **Aufwand**, sie.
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
setzt das wieder in Gang.

Code im Verlauf steht in den Syntaxfarben Ihres Editor-Designs: die Zeilen, die eine
Write- oder Edit-Karte zeigt (in der Sprache der Datei, entfernte Zeilen ebenfalls, jede weiterhin
mit `+` oder `-` markiert), ein Codeblock in einer Antwort (nach seiner Sprachangabe; einer ohne
Angabe nur, wenn er eindeutig JSON, XML oder HTML ist) und die Ausgabe eines Werkzeugs, wenn sie
JSON, XML oder HTML ist. Alles andere bleibt schlicht, ebenso ein sehr langer Block,
bis er vollständig ist.

Während ein Zug läuft, ist die aktuelle Aufgabenliste des Agenten über dem Verlauf angeheftet
(*Aufgaben · 2 von 4*), und sie klappt auf eine Zeile zusammen, wenn der Zug endet.

Hat der Agent einen Plan, den Sie genehmigen sollen, zeigt der Verlauf ihn auf einer
**Plankarte**: den Plan selbst (die ersten 20 Zeilen, mit **Den ganzen Plan
zeigen** bei einem längeren), dann **Umsetzen**, **Nur genehmigen**, **Ablehnen**
und **Plan öffnen**. Ein Agent, der in eigenen Worten fragt, wie Claude Code es tut,
hat diese Antworten unter **Mehr**. Ein im Planmodus geschriebener Plan ist die Antwort
direkt über der Karte. Sobald Sie antworten, verschwinden die Schaltflächen, und die Karte sagt, was
aus dem Plan wurde (*Der Agent setzt ihn um*, *Ihr nächster Prompt startet die
Arbeit*, *Plan abgelehnt*); der Plan bleibt dort zum erneuten Lesen. Der Plan wartet, bis Sie
ihn beantworten, auch während Sie einen anderen Chat ansehen, und der Agent wird
in der Zwischenzeit nicht gestoppt. Die Wahl eines anderen Modus im Eingabefeld zählt ebenfalls als Antwort. Jeder Zug, der Dateien geändert hat, endet mit einer Zusammenfassung: **Alle
behalten** markiert jede Datei als geprüft, **Prüfen** öffnet den Bereich [Diff](#diff) auf
diesem Zug, **Rückgängig** setzt die Dateien des Zugs zurück (nach Rückfrage und mit Nennung späterer
Züge, die dieselben Dateien geändert haben: Eine offene Datei bekommt eine rückgängig machbare Änderung, eine
geschlossene Datei wird auf die Festplatte geschrieben, nachdem zuerst eine Kopie im Lokalen Verlauf angelegt wurde), und
**Alle speichern** speichert die Dateien, die ein IDE-Fenster
mit ungespeicherten Änderungen offen hat.

### Bis zu einem Prompt zurückspulen

Zeigen Sie auf einen Ihrer Prompts im Verlauf und drücken Sie seine Schaltfläche **↶**, oder
klicken Sie mit rechts darauf und wählen Sie **Bis hierher zurückspulen…**, um rückgängig zu machen, was der Agent ab
diesem Prompt getan hat. Von der Tastatur aus drücken Sie die Menütaste oder Shift+F10 im
Verlauf: Das öffnet dieses Menü für den neuesten Prompt auf dem Bildschirm oder für die Karte,
zu der Sie sich mit `Alt+↑` und `Alt+↓` bewegt haben. **Sitzung ▸ Bis hierher zurückspulen…** tut dasselbe für jeden
Prompt: Es listet die Prompts auf, die Sie noch zurückspulen können, den neuesten zuerst, damit Sie
einen wählen.

- Die Dateien, die der Zug dieses Prompts und jeder spätere Zug geändert haben, kehren in den Zustand
  vor diesem Zug zurück. Dateien, die der Agent nicht geändert hat, werden nicht angefasst.
- Zuerst listet eine Frage jede Datei auf, benannt vom Ordner des Chats aus, und was
  mit ihr passiert. Nichts ändert sich, bis Sie **Zurückspulen und bearbeiten** wählen.
- Eine Datei, die Sie bearbeitet haben, nachdem der Agent sie verlassen hat, kehrt zu ihrer Kopie im Lokalen Verlauf
  von vor diesem Zug zurück, und die Frage sagt, dass Ihre Änderungen seitdem
  ersetzt werden. Eine Datei, die der Agent angelegt hat, bleibt für Sie zum Löschen liegen.
- Eine offene Datei wird als eine Änderung zurückgesetzt, die Sie rückgängig machen können. Eine geschlossene Datei bekommt
  zuerst eine Kopie im Lokalen Verlauf.
- Die zurückgespulten Prompts werden mit **↶ Zurückgespult** markiert, und der erste kommt zurück
  ins Eingabefeld, sodass Sie ihn bearbeiten und erneut senden können.
- Konnten einige Dateien nicht zurückgesetzt werden (eine, in die Sie inzwischen getippt haben), sagt der
  Verlauf, welche, und die Prompts werden nicht markiert: Führen Sie **Bis hierher
  zurückspulen…** erneut für den Rest aus.

Der Agent vergisst diese Züge nicht: Agenten haben keine Möglichkeit, sie zurückzunehmen.
Ihr nächster Prompt sagt ihm, welche Dateien zurückgesetzt wurden, und dieser Hinweis erscheint unter
dem Prompt. Während ein Zug läuft, wartet das Zurückspulen: Stoppen Sie zuerst den Zug, oder lassen Sie ihn
enden.

### Die Schaltflächen des Rückblicks

Wenn ein Zug endet, schließt eine Rückblickkarte den Verlauf ab: ob der Zug
fertig wurde, seine Aufgaben und die Dateien, die er geändert hat. Hat der Zug Dateien geändert, hat sie
auch **Prüfen** und **Rückgängig**. Der nächste Prompt nimmt die Karte weg.

Jede Schaltfläche auf der Plankarte und der Rückblickkarte ist auch ein Befehl in der
Befehlspalette und im Menü **Sitzung**: **Plan umsetzen**, **Plan nur
genehmigen**, **Plan ablehnen…**, **Plan öffnen**, **Letzten Zug
prüfen**, **Letzten Zug rückgängig machen…** und **Fehlgeschlagenen Zug erneut versuchen**. Die Palette hat außerdem
**Erste Schaltfläche des Rückblicks** und **Zweite Schaltfläche des Rückblicks**. Sie haben keine eigenen
Tasten; Sie können ihnen in Ihrer [Tastenbelegung](/docs/keymaps) welche geben. Solange eine
Karte nicht angezeigt wird, sind ihre Befehle ausgegraut und sagen, warum.

Ein Agent kann stattdessen eine Frage und bis zu zwei eigene Schaltflächen anbieten. Er
tut das, indem er seine Antwort mit einem Kommentar beendet, den der Verlauf nicht zeigt:

```text
<!-- editora:ask {"question": "Run the tests now?", "buttons": [
  {"label": "Yes, run them", "reply": "Yes, run the tests."},
  {"label": "Open Diff", "command": "tool.adeDiff"}]} -->
```

Eine Schaltfläche mit **reply** sendet ihren Text als Ihren nächsten Prompt. Eine Schaltfläche mit **command**
zeigt nur einen der Seitenbereiche: Diff (`tool.adeDiff`), PR (`tool.adePr`),
Ausführen (`tool.adeRunTest`), Plan, Aufgaben, Terminal, Dateien oder Probleme. Der
Kasten zeigt jeden anderen Befehl als einfachen Text und führt ihn nie aus. Um diese
Schaltflächen zu bekommen, bitten Sie Ihren Agenten in der `AGENTS.md` oder `CLAUDE.md` des Projekts darum.

## Freigaben

Will der Agent einen Befehl ausführen, eine Datei ändern oder ein Werkzeug verwenden, das eine
Erlaubnis braucht, zeigt der Chat **!**, und der Verlauf zeigt dieselbe Berechtigungskarte
wie das IDE-Panel. Fragt einer der Subagenten des Agenten (zum Beispiel das Werkzeug
`Agent` von Claude Code), beginnt die Karte mit seinem Namen: *Subagent „Check
the tests“: Run mvn test*. Wählen Sie, wie lange die Antwort gilt:

- **Einmal erlauben**: nur diese Anfrage.
- **Für diese Sitzung erlauben**: bis die Agent-Sitzung dieses Chats endet (sein Agent
  beendet sich, Sie archivieren den Chat oder Sie schließen das Fenster). Andere Chats fragen weiterhin.
- **In diesem Projekt immer erlauben**: für jeden Chat in diesem Projekt, in der ADE
  und in IDE-Fenstern gleichermaßen.

Bei einem Befehl deckt eine gemerkte Antwort das Programm und seinen Unterbefehl ab
(`git status` zu erlauben erlaubt nicht `git push`); die Karte sagt, was sie
abdeckt. Ablehnen oder Esc auf der Karte verweigert dieses eine Mal. **Mit Begründung
ablehnen…** öffnet ein Feld: Was Sie schreiben, geht als Ihr nächster
Prompt an den Agenten, nachdem die Anfrage verweigert wurde. Eine beantwortete Karte klappt auf eine Zeile zusammen, die
sagt, was gefragt wurde und wie Sie geantwortet haben. Die Regeln der Karte sind
dieselben wie in der IDE: siehe den Abschnitt [KI-Agent](/docs/ai#ai-agent).

**Agent: Erlauben** (`Ctrl+Alt+Y`), **Agent: Für diese Sitzung erlauben**
(`Ctrl+Alt+Shift+Y`) und **Agent: Ablehnen** (`Ctrl+Alt+X`) beantworten die älteste wartende Anfrage
des offenen Chats, in der ADE und in einem IDE-Fenster gleichermaßen. Eine Anfrage,
die in einem Fenster beantwortet wurde, erscheint im anderen als beantwortet.

Um eine Antwort „Immer“ zurückzunehmen, öffnen Sie **Einstellungen → KI-Agent → Immer erlaubte
Anfragen** (aus einem IDE-Fenster) und **Entfernen** Sie sie; der Agent fragt wieder.

## Seitenbereiche

Die Leiste am rechten Fensterrand hat eine Schaltfläche pro Bereich. Drücken Sie eine, um
diesen Bereich zu zeigen und hineinzuwechseln; drücken Sie sie erneut, um die Spalte auszublenden und zum
Verlauf zurückzukehren. **Fenster → Seitenbereiche** und die Befehlspalette (**Seitenbereich:
Diff**, **Seitenbereich: Plan**, …) tun dasselbe. Die Bereiche folgen dem im
Verlauf offenen Chat; die Ordnerbereiche folgen dem Ordner, in dem er arbeitet (seinem Worktree,
sonst seinem Projekt).

Ein ausgeblendeter Bereich tut keine Arbeit, daher kosten viele Chats nichts zusätzlich
in den Bereichen, die Sie nicht ansehen. Shift+F10 oder die Menütaste öffnet das Menü einer Zeile
in jedem Bereich.

### Plan

Der aktuelle Plan des offenen Chats: *2 von 5 erledigt* mit einem Fortschrittsbalken, dann eine Zeile
pro Aufgabe mit ☐ offen, ◐ in Arbeit oder ☑ erledigt, und der Priorität des Agenten
(Hoch, Mittel, Niedrig), wenn er eine gesendet hat. Ein neuer Prompt leert ihn, bis der Agent
den Plan dieses Zugs sendet. **Plan: Aufgabe kopieren** (auch Ihr Kopier-Tastenkürzel) und **Plan:
Plan kopieren** kopieren als Markdown-Checkliste.

Über den Aufgaben zeigt er den Plan, der auf Ihre Antwort wartet, und nachdem Sie
ihn genehmigt haben, den genehmigten Plan (*Genehmigter Plan, Zug 3*), während der Agent
ihn umsetzt. Eine Aufgabe, die Sie ausgewählt haben, bleibt ausgewählt, während der Agent den
Plan aktualisiert, und ein Kommentar, den Sie zu schreiben begonnen haben, wartet auf Sie, wenn Sie zu
diesem Chat zurückkommen.

### Aufgaben

Jede Aufgabenliste, die der Agent in dieser Sitzung gesendet hat, die neueste zuerst: wann sie
ankam, wie weit sie kam (◐ **Läuft**, ☑ **Fertig**, ◌ **Angehalten** mit verbleibenden
Aufgaben), *N von M erledigt* und ihre ersten Aufgaben. **Aufgaben: Aufgabenliste kopieren** kopiert die
ausgewählte.

### Diff

Was der offene Chat geändert hat, Datei für Datei und Block für Block. Das Feld oben
wählt, was verglichen wird:

- **der Branch** (zuerst, bei einem Chat in einem Worktree): der Worktree gegenüber dem
  Punkt, an dem sein Branch seine Basis verlassen hat, committet und nicht committet, neue Dateien
  eingeschlossen;
- **Noch nicht behaltene Agent-Änderungen**: was der Agent geschrieben hat und Sie noch nicht behalten haben;
- **ein Zug**: was dieser Zug geschrieben hat. **Prüfen** in der Zusammenfassung eines Zugs öffnet dies.

Jede Datei zeigt ihre Zahlen `+N −M` und welche Züge sie geschrieben haben; jeder Block zeigt
seine Zeilen, in den Syntaxfarben der Datei.

![Der Bereich Diff neben einem fertigen Chat: agent/shelf-trim gegen master, 2 Dateien, 3 Blöcke, 1 behalten; der behaltene Block in Zeile 23 von Shelf.java ist auf seine Überschrift eingeklappt, und die Blöcke in Zeile 64 von Shelf.java und Zeile 43 von ShelfTest.java zeigen ihre entfernten und hinzugefügten Zeilen](/screenshots/docs/ade-diff-pane.png "Der Branch eines Worktree-Chats gegen seine Basis, mit einem behaltenen Block.")

#### Behalten und Rückgängig

- **Behalten** (`K`) bei einem Agent-Block markiert ihn als geprüft: Er verlässt die Liste, und
  die anderen Blöcke der Datei bleiben. Behalten ändert keine Datei.
- **Behalten** bei einem Branch-Block klappt ihn als behalten ein, solange das Fenster offen ist: eine
  Lesehilfe, keine Git-Änderung. `K` klappt ihn wieder aus.
- **Rückgängig** (`U`) setzt die alten Zeilen des Blocks wieder in die Datei: eine rückgängig machbare Änderung
  in einem offenen Puffer oder ein Schreibvorgang mit zuerst angelegter Kopie im Lokalen Verlauf bei einer geschlossenen
  Datei. Die Statusleiste bietet **Rückgängig** an, um den Block zurückzuholen. Hat sich die Datei
  geändert, seit der Bereich sie gelesen hat, ändert sich nichts, und die Statusleiste sagt es.

Nach Behalten oder Rückgängig wird der nächste Block ausgewählt, sodass `K K K` die Liste durchgeht.

**Als geprüft markieren** (`R`) bei einer Datei klappt ihre Blöcke in jeder Auswahl ein, bis
sich ihr Text wieder ändert; der Chat merkt sich das. **Kommentare senden** (`S`) sendet
jeden offenen Review-Kommentar zu den Dateien des Chats als einen Prompt an seinen Agenten,
gruppiert nach Datei und Zeile.

| Taste | Bewirkt |
| --- | --- |
| K | Den Block behalten (bei einem behaltenen Branch-Block: nicht mehr behalten) |
| U | Den Block rückgängig machen |
| Alt+↓ / Alt+↑ | Nächster / vorheriger Block, am Ende wieder von vorn |
| Enter | Die erste geänderte Zeile des Blocks in der IDE öffnen (in einer Dateizeile: die Datei) |

Dieselben Aktionen sind **Diff: Block behalten**, **Diff: Block zurücksetzen**, **Diff: Nächster
Block**, **Diff: Vorheriger Block**, **Diff: In der IDE öffnen** und **Diff: Aktualisieren**.

### Terminal

Ein Terminal im Ordner des Chats: das eigene Terminal der IDE, mit seinen Tabs, **+**
für eine weitere Shell, Suche, Links und Einstellungen. Jeder Ordner behält sein Terminal,
solange ein Chat dort arbeitet, sodass Sie beim Wechsel zu einem anderen Chat und zurück Ihre Shell so vorfinden, wie Sie sie
verlassen haben; die Shells enden, wenn kein Chat mehr in diesem Ordner arbeitet oder wenn
das Fenster schließt. Läuft in einer noch ein Programm, fragt Editora zuerst,
bevor es das Fenster schließt, sich beendet oder den letzten Chat in
diesem Ordner archiviert oder löscht, wie bei den Terminals der IDE (Einstellungen → Terminal → **Vor
dem Schließen eines Terminals fragen, in dem ein Programm läuft**). Ein Ordner auf einem anderen Rechner (SSH, WSL, ein Container) bekommt seine
Shell dort. `Alt+PgDn` oder `Shift+Esc` verlässt das Terminal. Die eigenen
Tasten der ADE funktionieren weiterhin, während das Terminal die Tastatur hat: die Seitenbereiche, die
Sitzungsbefehle, die Antworten des Plans und der Berechtigungskarte und **Geteilte Ansicht
umschalten**. Um eine davon für die Shell zu behalten, fügen Sie sie mit einem `-` davor
zu Einstellungen → Terminal → **Befehle, die Editora erreichen** hinzu (`-ade.toggleSplit`
oder eine ganze Gruppe: `-ade.*`). **In der IDE öffnen** zeigt das eigene
Terminal des IDE-Fensters auf diesem Ordner.

### Dateien

Ein schreibgeschützter Baum des Ordners über einer schreibgeschützten Ansicht der ausgewählten Datei.
Dateien, die der Agent in diesem Chat geändert hat, sind mit ✎ markiert, und Ordner, die eine solche enthalten, mit •.
Nach **Bis hierher zurückspulen** verliert eine Datei, die nur die zurückgespulten Züge geändert haben, ihre Markierung.
Enter oder ein Doppelklick öffnet eine Datei in der IDE (in der Zeile des Cursors der Ansicht,
wenn die Ansicht diese Datei zeigt).
**Dateien: Neu einlesen** liest Baum und Ansicht erneut. `.git` wird ausgelassen.

### Ausführen

**Läuft** oben listet die Apps auf, die aus dem Ordner des Chats laufen: einen
Server, den der Agent aus seiner eigenen Shell gestartet hat (`./mvnw spring-boot:run &`), ein
Programm, das ein IDE-Fenster dort ausführt, und alles andere, was auf einem Port lauscht und
dessen Arbeitsordner im Ordner des Chats liegt. Jede Zeile hat einen kurzen Namen (*Spring
Boot · DemoApplication*, *node server.js*), ihre Ports und woher sie kam:
*vom Agenten gestartet*, *aus der IDE* oder *außerhalb der ADE*. Die Liste wird
alle paar Sekunden aktualisiert, solange der Bereich angezeigt wird, und hört auf, wenn Sie ihn ausblenden.

- **Öffnen** öffnet `http://localhost:<port>` in Ihrem Browser.
- **Log** zeigt die Ausgabe der App: das Ausführen-Fenster eines IDE-Laufs oder die Datei, an die der
  Befehl des Agenten sie geschickt hat (`> app.log`, `| tee app.log`). Ohne beides
  gibt es keine Schaltfläche Log.
- **Stoppen** beendet die App. Ein IDE-Lauf stoppt so, wie es seine eigene Schaltfläche Stoppen täte. Jeder
  andere Prozess wird erst gestoppt, nachdem Sie Ja gesagt haben; er bekommt ein paar Sekunden, um
  sauber herunterzufahren, dann wird er beendet. Editora stoppt nie den Prozess
  eines anderen Benutzers.

Tab geht durch die Schaltflächen einer Zeile, Enter auf einer Zeile öffnet sie, und Shift+F10 oder
die Menütaste öffnet ihr Menü. Die Befehle sind **Ausführen: App im Browser öffnen**,
**Ausführen: App-Log zeigen** und **Ausführen: App stoppen**.

Unter Windows kann Editora den Arbeitsordner eines anderen Programms nicht lesen, daher listet es
ein Programm nur auf, wenn seine Kommandozeile den Ordner nennt (`java -jar C:\work\app\target\app.jar`); eines, das mit einem relativen Pfad gestartet wurde, entgeht ihm.

Darunter der letzte Testlauf im Ordner, live: ◐ Läuft, ✔ Bestanden oder ✖ Fehlgeschlagen mit
den Zahlen, dann eine Zeile pro Test, Fehlschläge zuerst, und der Fehler des ausgewählten Tests
unter der Liste. Das sind die Läufe, die der Agent startet, wenn kein IDE-Fenster
auf dem Ordner ist. Hat ein IDE-Fenster den Ordner offen, gehen die Läufe des Agenten an die
Testergebnisse dieses Fensters, und der Bereich sagt es. Enter öffnet die
Quelle eines Tests in der IDE.

### Probleme

Was die Sprachserver über die Dateien melden, die dieser Chat geändert hat, Fehler
zuerst: *Fehler 0, Warnungen 1, andere 0, in den Dateien, die dieser Chat geändert hat (1)*.
Enter oder ein Doppelklick öffnet die Zeile in der IDE. Hat ein IDE-Fenster den
Ordner offen, hat sein eigenes Fenster Probleme den Bericht, und der Bereich sagt es.

### PR

Der Pull Request des Chats, gelesen über `gh` (GitHub) oder `glab` (GitLab), auf dieselbe
Weise wie die Werkzeugfenster GitHub und GitLab der IDE.

- **Noch kein Pull Request:** der Branch des Chats gegenüber seiner Basis (*agent/fix →
  main: voraus 3, zurück 1*), ob er gepusht ist, und **PR öffnen…**.
- **Ein Pull Request:** sein Titel, Zustand und seine Checks, die Liste der Checks (✓ bestanden,
  ✗ fehlgeschlagen, ○ ausstehend) und die Review-Kommentare, ungelöste zuerst. Enter oder ein
  Doppelklick auf einen Kommentar öffnet seine Datei an seiner Zeile in der IDE. Klicken Sie mit rechts auf einen
  Kommentar oder einen Check, um ihn zu öffnen oder zu kopieren. **In der IDE öffnen** öffnet den Pull Request
  in der Review-Ansicht der IDE.

**PR öffnen…** (auch **Sitzung: PR öffnen…** in der Befehlspalette) entwirft
Titel und Beschreibung aus dem Titel des Chats und seinem letzten Rückblick. Sie können
beides bearbeiten. Nichts wird gepusht, bis Sie bestätigen. Dann pusht es den Branch, öffnet den
Pull Request gegen die Basis, und der Chat merkt ihn sich. Fehlt etwas
(kein Remote, `gh` nicht installiert, nicht angemeldet, nichts anzubieten), sagt es,
was.

Hat ein Chat einen Pull Request, zeigt ein schmales Banner über dem Verlauf seinen
Zustand und seine Checks. **Checks beheben** erscheint, wenn ein Check fehlgeschlagen ist. Es setzt eine Nachricht
ins Eingabefeld, die die fehlgeschlagenen Checks nennt, mit dem Ende ihres Logs, damit Sie sie
lesen, bearbeiten und senden. Es sendet sie nie selbst. Der Pull Request wird nur erneut gelesen,
während das ADE-Fenster den Fokus hat und der Chat angezeigt wird, immer seltener,
je länger sich nichts ändert.

Wird der Pull Request gemergt, wird der Chat archiviert, mit Rückgängig in der Meldungszeile.
Sein Worktree bleibt, bis Sie ihn entfernen.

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
einem Commit oder einem Branch zeigt es das Git-Log der IDE. **In der IDE zeigen**
tut das auch. Kopieren (über das Menü der Zeile oder Ihre Tastenkombination zum
Kopieren) kopiert den Pfad einer Datei, den vollständigen Hash eines Commits, den
Namen eines Branches oder die URL eines Remotes.

Der Bereich liest das Repository erneut, wenn der Zug des Agenten endet, wenn ein
Befehl oder eine Bearbeitung des Agenten endet, wenn Sie nach Git-Arbeit anderswo
ins Fenster zurückkehren, und mit seiner Schaltfläche ↻ (**Git-Bereich: Neu
einlesen**). Zum Committen, Pushen oder Öffnen eines Pull Requests nutzen Sie den
Sitzungskopf oder den Bereich PR.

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
| Vorheriger / nächster Chat | `agent.previousChat`, `agent.nextChat` | `Ctrl+Shift+[` / `]` | `⇧⌘[` / `]` | `C-S-[` / `]` |
| Nächster / vorheriger Bereich | `window.other`, `window.otherReverse` | `Alt+PgDn` / `Alt+PgUp` | `⌥PgDn` / `⌥PgUp` | `C-x o` / `C-x O` |
| Befehlspalette | `palette.show` | `Ctrl+Shift+P` | `⇧⌘P` | `M-x` |
| Jede Taste, in einer Liste | `help.keyboardShortcuts` | `Ctrl+/` | `⌘/` | `M-;` |
| Nächster Chat, der auf Sie wartet | `ade.nextWaiting` | `Ctrl+Alt+W` | `⌥⌘W` | `C-M-w` |
| Erster bis neunter Chat der Liste | `ade.goToSession1` … `9` | `Ctrl+1` … `9` | `⌘1` … `9` | `C-1` … `9` |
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

In der Tastenbelegung Sublime Text unter Linux und Windows sind vorheriger und nächster Chat
`Ctrl+Alt+Shift+[` und `]`. Die Palette der Tastenbelegung IntelliJ IDEA ist
`Ctrl+Shift+A`, und die von VS Code öffnet sich auch mit F1. In der Tastenbelegung IntelliJ IDEA auf
einem Mac bleiben `⌘1` … `⌘9` ihre Werkzeugfenster, daher sind die Chats `⌃1` … `⌃9`.

In der ADE listet die Taste, die im Editor einen Kommentar umschaltet (`Ctrl+/` oder `M-;`
in Emacs), stattdessen jede Taste des Fensters auf: die Befehlspalette, die
nur die Befehle zeigt, die eine Taste haben. Diese Tasten tun in einem IDE-Fenster nichts,
wo der Befehl nicht vorhanden ist: Die Taste geht weiter an das, was den Fokus hat.
**Agent: Stopp** hat kein eigenes Tastenkürzel; Esc im Eingabefeld stoppt den Zug.

Tasten in einer fokussierten Liste oder einem fokussierten Feld:

| Wo | Tasten |
| --- | --- |
| Sitzungsliste | Enter öffnet, F2 benennt um, Delete oder Backspace archiviert (löscht einen archivierten Chat), ↑ ↓ überspringen die Überschriften, Tippen geht in den Filter, Shift+F10 oder die Menütaste öffnet das Zeilenmenü |
| Eingabefeld | Enter sendet (reiht ein, während ein Zug läuft), Shift+Enter fügt eine Zeile hinzu, Esc stoppt, `@` erwähnt, `/` Befehle, ↑ ↓ frühere Prompts |
| Bereich Diff | K behält, U macht rückgängig, Alt+↓ / Alt+↑ nächster / vorheriger Block, Enter öffnet in der IDE |
| Verlauf | Page Up / Page Down, Ctrl+Home / Ctrl+End; Enter oder Space öffnet einen Werkzeugaufruf; Alt+↑ / Alt+↓ gehen zur vorherigen / nächsten Karte, die Menütaste öffnet ihr Menü, Esc lässt los; Ctrl+F (die Suche Ihrer Tastenbelegung) sucht darin |
| Berechtigungskarte | ↑ ↓ wählen, Enter antwortet, Esc verweigert |
| Dialog Neue Sitzung | Space oder Enter legt den Schalter **Eigener Worktree** um |

## Was ein IDE-Fenster braucht

Die ADE ist dafür da, Agenten laufen zu lassen und zu prüfen. Verwenden Sie hierfür ein IDE-Fenster
(**IDE-Fenster anzeigen**):

- **Dateien selbst bearbeiten.** Der Bereich Dateien und der Bereich Diff lesen nur und
  behalten oder machen rückgängig; jedes **In der IDE öffnen** führt zu einem IDE-Fenster.
- **Einstellungen**, einschließlich der Tastenbelegungen und der immer erlaubten Anfragen.
- **Die Werkzeuge des Agenten, die nur mit Fenster gehen.** Ein Chat ohne IDE-Fenster auf seinem Ordner
  kann lesen, suchen, bearbeiten, Git, die Sprachserver, den Lokalen Verlauf und Review-Kommentare
  verwenden und Tests ausführen, bekommt aber kein Debuggen, keine Spring-Boot-Werkzeuge,
  keine Änderungsvorschläge und kein Anzeigen einer Datei angeboten. Öffnen Sie den Ordner in einem IDE-Fenster, um
  dem Agenten diese zu geben.
- **Programmläufe und Testergebnisse für einen Ordner, den ein IDE-Fenster offen hat.** Die
  Testergebnisse des Bereichs Ausführen und der Bereich Probleme zeigen nur, was ohne
  Fenster läuft; der Abschnitt Läuft des Bereichs Ausführen listet auch die eigenen Läufe des Fensters auf.

Die eigenen Werkzeuge von Editora brauchen kein IDE-Fenster: Solange der [MCP-Server](/docs/mcp)
eingeschaltet ist, bekommt der Agent eines Chats sie (Diagnosen, Definitionen und Referenzen,
Testergebnisse, lokaler Verlauf), und eine Suche oder Frage, die keine Datei nennt, betrifft
den Ordner des Chats.

## Noch nicht da

Die ADE ist Alpha. Diese Dinge kommen noch:

- Branch-Blöcke, die über Sitzungen hinweg behalten bleiben;
- die Wahl zwischen dem Projektordner und einem neuen Worktree direkt im Eingabefeld
  und eine Branch-Liste für die Basis;
- eine Einstellung, mit der die ADE den Computer nicht mehr wach hält, während ein Chat arbeitet;
- der Erststart-Bildschirm des Entwurfs, mit Ihren zuletzt verwendeten Projekten zur Auswahl.

## Fehlerbehebung

**Nichts passiert, wenn ich einen Chat öffne oder an ihn sende.** Die Statusleiste sagt *KI ist
ausgeschaltet, daher kann kein Agent laufen*: Drücken Sie **KI einschalten** daneben, oder schalten Sie
**KI aktivieren** und den **KI-Agenten** unter [Einstellungen → KI](/docs/ai#turning-it-on)
aus einem IDE-Fenster ein.

**Der Agent ist nicht gestartet: Dem Ordner wird nicht vertraut.** Sie haben die Vertrauensfrage
abgelehnt. Öffnen Sie den Chat erneut und vertrauen Sie dem Ordner, oder vertrauen Sie ihm unter
[Vertrauenswürdige Ordner](/docs/trusted-folders).

**Die IDE sagt, der Chat „Läuft bereits woanders“.** Die ADE (oder ein anderes
IDE-Fenster) führt diesen Chat aus, und Editora hat ihn nach vorn geholt, statt
einen zweiten Agenten zu starten. Verwenden Sie ihn dort, oder stoppen Sie ihn zuerst dort.

**Ein fortgesetzter Chat zeigt keine früheren Züge.** Der Chat wurde begonnen, bevor
Editora Verlaufsprotokolle führte, und sein Agent schickt das alte Gespräch nicht
zurück, wenn ein Chat fortgesetzt wird. Neue Prompts funktionieren weiterhin, und der Agent hat weiterhin seinen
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

**Die Menüs zeigen „Chatliste ein-/ausblenden“.** Das ist der Befehl der Seitenleiste, benannt
nach der Chatliste des IDE-Panels; er blendet die Sitzungsleiste ein und aus.

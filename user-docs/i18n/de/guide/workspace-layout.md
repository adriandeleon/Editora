---
title: "Anordnung, Fenster & Fokusmodi"
description: "Editorgruppen und zwei Ansichten einer Datei, die Anordnung der Werkzeugfenster, die Willkommensseite, die Fokusmodi Zen und Einfache UI sowie Fensterelemente und Symbolleiste."
source: a4af86f17b1a
---

Teil von [Projekte, Fenster & Dateien](/docs/workspace): wie ein Fenster aufgebaut ist und wie viel davon Sie sehen.

## Editorgruppen: zwei Dateien auf einmal

Der Editorbereich teilt sich in unabhängige **Editorgruppen**, jede mit eigenen
Tabs und eigener Auswahl, sodass ein Header neben seiner Implementierung oder ein
Test neben dem stehen kann, was er testet.

| Aktion | Befehl | Emacs-Taste |
| --- | --- | --- |
| Die Gruppe nach rechts teilen | `view.splitEditorRight` | (Palette) |
| Die Gruppe nach unten teilen | `view.splitEditorDown` | (Palette) |
| Die Datei in die nächste Gruppe verschieben | `view.moveToNextGroup` | (Palette) |
| Die nächste Gruppe fokussieren | `view.focusNextGroup` | (Palette) |
| Alle Gruppen wieder zu einer zusammenführen | `view.unsplitEditorGroups` | (Palette) |

Alle fünf lassen sich unter Einstellungen → Tastenbelegungen belegen wie jeder andere Befehl.

- Teilungen lassen sich **verschachteln**, sodass ein Paar nebeneinander ein Paar übereinander enthalten kann und Sie
  eine L-förmige Anordnung bauen können. Zweimal in **dieselbe** Richtung zu teilen verbreitert die
  vorhandene Reihe, statt zu verketten, was drei gleich breite Spalten ergibt statt
  einer Spalte und eines schrumpfenden Rests.
- **Ziehen Sie einen Tab auf eine andere Gruppe**, um ihn dorthin zu verschieben, oder auf den **Rand** einer Gruppe,
  um diese Gruppe zu teilen und die Datei auf dieser Seite abzulegen; eine durchscheinende Hervorhebung
  zeigt, wo sie landen wird.
- Das Schließen der letzten Datei einer Gruppe **klappt** sie **zusammen**, sodass Sie nie
  auf einen leeren Bereich schauen.
- Die Anordnung wird **mit der Sitzung gespeichert** und beim nächsten Start wiederhergestellt. Eine
  Datei, die inzwischen verschwunden ist, hinterlässt keinen leeren Bereich.

![Zwei Editorgruppen nebeneinander: Shelf.java links und ShelfTest.java rechts, jede mit eigener Tab-Leiste, eigenem Cursor und eigener Bildlaufleiste](/screenshots/docs/editor-groups.png "Editorgruppe nach rechts teilen: ein Test neben dem, was er testet, jede Gruppe mit eigenen Tabs.")

### Zwei Ansichten einer Datei

Unabhängig von Editorgruppen können Sie die *aktuelle Datei* in zwei Ansichten
desselben Puffers teilen, was nützlich ist, um einen Teil zu lesen, während Sie einen anderen bearbeiten. Beides
lässt sich kombinieren.

Beide Ansichten teilen sich **einen Rückgängig-Verlauf**: Eine Bearbeitung in einem Bereich lässt sich
aus dem anderen rückgängig machen, genau einmal, und Rückgängig bewegt den Cursor des Bereichs, in dem es
ausgelöst wurde.

| Teilung | Befehl | Emacs-Taste | Andere Tastenbelegungen |
| --- | --- | --- | --- |
| Nebeneinander | `view.splitVertical` | `C-x 3` | VS Code: Ctrl+\ |
| Übereinander | `view.splitHorizontal` | `C-x 2` | — |
| Teilung aufheben | `view.unsplit` | `C-x 1` | — |

Diese Befehle sind auf Tabs deaktiviert, die keine Textpuffer sind: die Willkommens- und
die Doctor-Seite sowie die Bild-, Hex-, PDF- und Diff-Viewer.

## Anordnung der Werkzeugfenster

Werkzeugfenster sitzen auf drei Leisten (links, rechts und unten), und Sie können
sie umordnen, ohne die Tastatur zu verlassen oder eine Einstellung zu suchen.

| Aktion | Befehl | Emacs-Taste |
| --- | --- | --- |
| Das Werkzeugfenster maximieren / wiederherstellen | `view.maximizeToolWindow` | `C-x f` |
| Es in ein eigenes Fenster abdocken | `view.floatToolWindow` | (Palette) |
| Ein zweites Fenster auf einer Seite öffnen | `view.splitToolWindow` | (Palette) |
| Ein fokussiertes Werkzeugfenster schließen | `view.closeFocusedToolWindow` | `C-x 0`, oder `M-g`, während das Werkzeugfenster den Fokus hat |

Maximieren und Abdocken haben außerdem je eine Schaltfläche im Kopf des Werkzeugfensters, und das
Kontextmenü des Kopfs enthält alle drei. Jede wirkt auf das fokussierte Werkzeugfenster
oder auf das einzige offene; sind zwei offen und liegt der Fokus anderswo, sagt der Befehl
das, statt zu raten.

- **Maximieren** vergrößert ein Werkzeugfenster über seine Teilung und schaltet zurück. Es gilt
  nur für die Sitzung und wird nie gespeichert, sodass ein maximiertes Fenster beim nächsten Start
  nicht den Editor verdeckend wieder aufgehen kann.
- **Andocken an anderer Stelle durch Ziehen seiner Leistenschaltfläche** auf eine andere Leiste. Wenn Sie sie auf
  einer vorhandenen Schaltfläche ablegen, wird sie davor oder danach eingefügt; auf leerem Platz der Leiste
  wird sie an diese Seite angehängt. Ein Fenster, das offen war, bleibt auf seiner neuen
  Seite offen.
- **Zwei Fenster können sich eine Seite teilen**, zum Beispiel Projekt über Struktur. Verwenden Sie **Geteilt
  öffnen** aus dem Kontextmenü der Leistenschaltfläche oder `view.splitToolWindow`,
  das nur die Fenster auflistet, die sich gerade einer Seite anschließen könnten. Links
  und rechts wird senkrecht geteilt; unten wird **waagerecht** geteilt, sodass zwei
  Konsolen nebeneinander beide lesbar bleiben. Ein drittes Fenster verdrängt
  den Begleiter, nicht das Hauptfenster. Ein Werkzeugfenster auf jede andere Weise zu öffnen
  *ersetzt* das auf seiner Seite.
- **Abdocken** setzt ein Werkzeugfenster in ein eigenes Fenster, das dem Editor gehört. Es
  schwebt über dem Editor, wird mit ihm minimiert und mit ihm geschlossen. Die Abmessungen werden gespeichert
  und nur wiederverwendet, wenn sie noch einen Bildschirm überlappen, sodass ein Fenster, das auf einem
  inzwischen abgesteckten Monitor gespeichert wurde, neu zentriert wird, statt irgendwo geöffnet zu werden, wo Sie es nicht
  erreichen. Das Schließen eines abgedockten Fensters schließt das Werkzeugfenster; öffnen Sie es wieder über die
  Leiste, wird es wieder angedockt.

Jedes Werkzeugfenster merkt sich **seine eigene Größe**, statt sich eine Zahl pro
Seite zu teilen, und die ganze Anordnung wird mit der Sitzung gespeichert.

Die Leistenschaltfläche eines Werkzeugfensters führt den Befehl des Fensters aus, sodass eine Schaltfläche, deren
Funktion aus ist, oder das TODO-Fenster bei einer Datei ohne Treffer, in der Statusleiste sagt, warum,
statt sich zu öffnen. Ein sichtbares Fenster wird über seine Schaltfläche ausgeblendet, und jeder
Befehl „Werkzeugfenster:“ (auch Git-Log und die der Build-Werkzeuge) blendet sein Fenster aus, wenn er
erneut ausgeführt wird. Der Tooltip einer Schaltfläche folgt dem Titel ihres Fensters.

**Einstellungen → Werkzeugfenster** listet die Fenster unter **Links**, **Rechts** und
**Unten** auf, in der Reihenfolge, in der ihre Schaltflächen auf jeder Leiste stehen. Jede Zeile hat einen
Schalter, der die Leistenschaltfläche des Fensters ein- oder ausblendet, die Seite, an der es andockt,
und ▲ ▼, um es unter den auf dieser Seite angezeigten Schaltflächen um eine Stelle zu verschieben; die Liste
folgt jeder Änderung. Auch die Seite eines ausgeblendeten Fensters lässt sich festlegen. Ein Fenster,
dessen Funktion aus ist (Projekt, Commit, Persönliche Notizen, Probleme, Debuggen), hat eine
ausgegraute Zeile, mit der Einstellungsseite, die es einschaltet. Die Zeile **Anordnung**
sagt, dass die Anordnung pro Projekt gespeichert wird (oder pro Fenster, wenn kein Projekt
offen ist), sodass andere Projekte ihre eigene behalten, und dass **Auf Standard zurücksetzen** sie nicht
ändert. Ihre Schaltfläche **Standardlayout wiederherstellen** setzt jedes Fenster zurück auf seine
eigene Seite, ein- oder ausgeblendet wie bei einer frischen Installation, in der Standardreihenfolge; sie fragt
zuerst nach, es sei denn, die Anordnung ist bereits die Standardanordnung.

![Die Einstellungen auf der Seite Werkzeugfenster: eine Zeile Anordnung mit Standardlayout wiederherstellen, darunter die Fenster unter Links und Rechts, jede Zeile mit einem Schalter, einem Seitenmenü und Pfeilen nach oben und unten](/screenshots/docs/settings-tool-windows.png "Einstellungen → Werkzeugfenster: die Schaltfläche jedes Fensters ein- oder ausblenden, seine Seite wählen und die Leisten ordnen.")

## Die Willkommensseite

Gibt es keine Sitzung wiederherzustellen, öffnet Editora eine **Willkommensseite** (ein echter Tab).
Öffnen Sie sie erneut über **Hilfe → Willkommensseite** (`view.welcome`). Von oben nach unten enthält sie:

![Der Tab Willkommen mit dem Editora-Logo, einer Liste Start (Neue Datei, Datei öffnen, Ordner als Projekt öffnen, Git-Repository klonen, Befehlspalette) mit Tastenkürzeln sowie den Listen Zuletzt verwendete Projekte und Zuletzt verwendete Dateien](/screenshots/docs/welcome.png "Die Willkommensseite, mit dem Werkzeugfenster Projekt daneben.")

- **Start**: Neue Datei, Datei öffnen…, Ordner öffnen… (als Projekt), Git-Repository
  klonen… und die Befehlspalette, jeweils mit ihrem Tastenkürzel, wenn die Tastenbelegung
  eines vergibt.
- **Zuletzt verwendete Projekte**, die neuesten zuerst. Ein Klick auf eines öffnet das Fenster
  dieses Projekts oder holt es nach vorn. Ein Projekt, dessen Ordner nicht mehr existiert, wird ausgelassen.
- **Zuletzt verwendete Dateien**. Jede Zeile zeigt den Dateinamen, das Projekt, zu dem sie gehört
  (oder den Host einer Remote-Datei), und ihren Ordner: relativ zum Projekt oder
  beginnend mit `~`. Ein langer Ordner wird von vorn gekürzt. Klicken Sie mit der rechten Maustaste auf eine
  Zeile, um ihren Pfad zu kopieren oder sie aus der Liste zu entfernen.
- **Remote-Sites**: Ihre gespeicherten SFTP-Sites; ein Klick auf eine öffnet das ausgefüllte
  Verbindungsformular.
- **Anpassen**: die aktuelle Tastenbelegung und das aktuelle Design; klicken Sie auf eines davon, um es zu ändern. Mit
  der Emacs-Tastenbelegung erklärt dieser Block auch die Schreibweise (`C-` ist Ctrl, `M-` ist Alt).
  Beim ersten Start, bevor es etwas Zuletzt verwendetes gibt, steht dieser Block direkt unter
  Start.
- **Hilfe**: Dokumentation, Neuigkeiten (die Versionshinweise der Version, die Sie
  verwenden) und Doctor.

Die ersten neun Projekte und Dateien sind nummeriert: Drücken Sie **1**–**9**, um eines zu öffnen.
Wenn sich die Seite öffnet, hat der erste Eintrag den Fokus, sodass Enter ihn öffnet. Lange
Listen zeigen fünf Einträge und einen Link „N weitere anzeigen“.

Das Schließen des letzten Tabs bringt die Willkommensseite nicht zurück. Der Editorbereich
zeigt stattdessen eine kurze Liste (Datei öffnen, Ordner öffnen, Befehlspalette, Willkommensseite)
mit ihren Tastenkürzeln.

## Fokusmodi

- Der **Zen-Modus** blendet die Fensterelemente für ablenkungsfreies Schreiben aus, mit einem kleinen
  schwebenden „Z“ zum Beenden. Schalten Sie ihn über die Palette (`view.toggleZen`), `C-c z`
  um, oder starten Sie mit dem Schalter `--zen`.
- Der **Expertenmodus** ist ein leichterer Fokusmodus als Zen: Er entfernt nur die Fensterelemente
  (Menüleiste, Symbolleiste, Tab-Leiste, Brotkrumen, Werkzeugleisten, Leerraum-Hilfslinien), aber
  **behält die vollständige Editoransicht**, Zeilennummern, Statusleiste, Minimap, Lineale,
  Einrückungslinien und die Hervorhebung der aktuellen Zeile, sodass Sie die Orientierung behalten. Schalten Sie ihn
  über die Palette (`view.toggleExpert`), `C-c C-e`, Einstellungen → Oberfläche → Modi, die
  schwebende Schaltfläche „E“ oder den Schalter `--expert` um. Experte und Zen schließen sich gegenseitig
  aus, und wie Zen gilt er pro Fenster und ändert nie Ihre gespeicherten Einstellungen.
  Ist die Menüleiste in die Titelleiste eingefügt, verschwinden nur die Menüs; der Fenstertitel
  und die Schaltflächen bleiben. Befehle bleiben auf ihren Tasten und in der Palette.
- Der **Einfache UI-Modus** reduziert den Editor auf das Wesentliche: Er blendet die zusätzlichen
  Symbolleistengruppen, die Werkzeugfensterleiste, die Brotkrumen, den Rand und die
  Minimap aus und schaltet die schwereren Funktionen ab (LSP, Debuggen, Git, mehrere
  Cursor), für eine ruhige Oberfläche. Schalten Sie ihn über Einstellungen → Oberfläche → Modi, die
  Schaltfläche in der Symbolleiste ganz rechts neben Einstellungen (sie wandert nie in das
  Überlaufmenü), die Palette
  (`view.toggleSimpleMode`) oder den Schalter `--simple` (nur für die Sitzung) um. Das Ausschalten
  stellt alles wieder her.

  Er **behält eine Menüleiste**, reduziert auf Datei, Bearbeiten, Suchen, Ansicht und Hilfe: Die
  Menüs für Funktionen, die der Modus abschaltet (Code-Intelligenz, Ausführen und
  Debuggen, Versionsverwaltung, Werkzeugfenster), werden entfernt. Das reduzierte Menü Ansicht
  behält den Schalter für den Einfachen UI-Modus, sodass Sie den Modus auf demselben Weg verlassen können,
  auf dem Sie ihn betreten haben.

  Die Kontextmenüs werden auf dieselbe Weise gekürzt:

  - **Tab:** Speichern, Speichern unter…, Verschlüsseln… (Datei sperren bei einer verschlüsselten Datei), Drucken…,
    Als PDF exportieren…, Schließen, Andere Tabs schließen, Alle Tabs schließen, In der Karte anzeigen (wenn Projekte
    an sind), Im Dateimanager anzeigen, Pfad kopieren und Datei umbenennen…. Tab lösen bleibt auf einem Tab,
    der zuvor angeheftet wurde.
  - **Editor:** Ein-/Auskommentieren, die Rechtschreibvorschläge, Ausschneiden, Kopieren,
    Einfügen, Rückgängig, Wiederholen, Alles auswählen, Drucken… und Als PDF exportieren….
  - **Projektbaum:** Neu (eine Datei oder ein Ordner), Umbenennen…, Verschieben rückgängig machen, Löschen…,
    In der Karte anzeigen und Im Dateimanager anzeigen.
  - **Vorschau** (Markdown, Typst, Markwhen, Diagramme): die Kopieraktionen, Zur
    Quellzeile gehen, Größer anzeigen, Als PDF exportieren… und Drucken…. Als HTML kopieren und die anderen
    Exportformate sind ausgeblendet.

  Git, Lokaler Verlauf, die Vergleichsaktionen, Terminal hier öffnen, Tab anheften, Lesezeichen und
  Notizen, Externe Werkzeuge und Einträge von Plug-ins sowie die Untermenüs für Ausführen, Debuggen, Sprachserver,
  Build, KI, Markdown und Typst bleiben weg. Das Ausschalten des Einfachen Modus bringt jeden Eintrag zurück.

## Fensterelemente

Jede Reihe der Fensterelemente lässt sich einzeln ausblenden, unter **Einstellungen → Oberfläche →
Fensterelemente**: Menüleiste, Symbolleiste, Statusleiste, Tab-Leiste, Brotkrumen und
Werkzeugleiste. (Das Ausblenden der Werkzeugleiste blendet die Schaltflächen aller Werkzeugfenster aus,
egal was auf der Seite Werkzeugfenster eingestellt ist; die Fenster öffnen sich weiterhin über ihre
Tastenkürzel und die Palette.)

**Menüleiste in die Titelleiste einfügen** geht einen Schritt weiter: Das Fenster wird
ohne System-Titelleiste gezeichnet, und die Menüs, der Fenstertitel und die
Systemschaltflächen teilen sich diese eine Reihe, was dem Editor eine volle Leiste an senkrechtem
Platz zurückgibt. Minimieren, Maximieren, Schließen, Ziehen zum Verschieben, Doppelklick zum Maximieren,
Größenänderung an den Kanten und Einrasten bleiben alle die der Plattform; nur die Position der
Menüs ändert sich. Das Fenster lässt sich am
Titel in der Mitte der Leiste ziehen sowie an ihren leeren Stellen.

Die Option ist **standardmäßig an** und **wirkt nach einem Neustart**, weil der Stil eines Fensters
feststeht, sobald es angezeigt wurde. Schalten Sie sie aus, um die System-Titelleiste mit der
Menüleiste darunter zu erhalten. **Nur Linux und Windows:** Unter
macOS sind die Menüs in der System-Menüleiste, daher ist das Kontrollkästchen deaktiviert, mit einem
Hinweis, der sagt, warum. Auch in der Palette als `view.toggleExtendedWindow`.

Die **Brotkrumen** sitzen direkt unter dem Editorbereich, so breit wie der Editor.
Sie schreiben Ihr Home-Verzeichnis als einzelnes Glied `~`, das trotzdem dorthin
navigiert. In einer Markdown-Datei setzen sie sich mit dem Pfad der Überschriften am
Cursor fort.

In der **Statusleiste** sind Einrückung, Zeilenenden und Kodierung ein Segment
(`Tab 4 · LF · UTF-8`). Jeder Teil ist ein eigenes Klickziel, mit eigenem Tooltip
und eigenem Befehl, und das Segment erscheint nur, wenn eine Datei geöffnet ist. In einer
Python-Datei, die Tabs und Leerzeichen so mischt, wie Python es ablehnt, zeigt der Einrückungsteil
`Tab 4 · mixed indent` in der Warnfarbe (siehe
[Bearbeiten](/docs/editing#python)). Die Kodierung
wird in der Warnfarbe gezeichnet, wenn Editora sie raten musste; siehe
[Dateikodierungen](/docs/workspace#file-encodings). Eine Datei, deren
Zeilen nicht alle gleich enden, zeigt **Gemischt** mit ihrem vorherrschenden Zeilenende, zum
Beispiel `Mixed (LF)`; siehe
[Dateien mit gemischten Zeilenenden](/docs/editorconfig#files-with-mixed-line-endings).

### Die Symbolleiste

**Einstellungen → Symbolleiste** fügt Symbole hinzu, entfernt sie und ordnet sie neu an; klicken Sie mit der rechten Maustaste auf die
Symbolleiste und wählen Sie *Symbolleiste anpassen…*, um sie direkt auf der Leiste zu ziehen (ziehen Sie
eines herunter, um es zu entfernen). *Standardlayout wiederherstellen* stellt sie wieder her.

Die Leiste besteht aus zwei Containern in einer Reihe. Die **Symbolgruppe** ist das, was Sie
anpassen, und sie ist das, was in den Überlauf-Winkel zusammenklappt, wenn das Fenster
schmal wird. Das **Ende** ist am rechten Rand fixiert und läuft nie über, sodass ein
schmales Fenster das Steuerelement nicht verbergen kann, das eine Ausführung startet. Es enthält die
Auswahl der Ausführungskonfiguration mit ihren Schaltflächen Ausführen, Debuggen und Stoppen, die
Projektauswahl, Ordner öffnen, die Build-Plaketten und Einstellungen. Die Auswahl und ihre Schaltflächen Ausführen,
Debuggen und Stoppen sind keine ziehbaren Elemente unter Einstellungen → Symbolleiste.

Eine Schaltfläche, deren Befehl nicht wirken kann (Speichern unter ohne Datei im Vordergrund, Commit außerhalb
eines Repositorys), ist ausgegraut, wie ihre Menüzeile. Jede Schaltfläche ist nach ihrem
Befehl benannt, mit ihrer Taste im Tooltip, und Tab springt an den Schaltflächen der Leiste vorbei.

**Zuletzt verwendete Dateien sitzt in der Symbolgruppe**, zwischen Speichern unter und Rückgängig, und kann
an eine andere Stelle gezogen oder entfernt werden wie jedes andere Symbol.

Seine Aufklappliste ist so breit wie der längste Dateiname, bis zu einer Grenze, mit der
Projektbezeichnung jeder Datei in einer Spalte ausgerichtet. Fahren Sie mit der Maus über eine Zeile, um den vollständigen
Pfad der Datei zu sehen. Das Papierkorbsymbol einer Zeile fragt nach, bevor es diese Datei aus der Liste entfernt, und die
Frage zeigt den vollständigen Pfad, sodass sich zwei Dateien mit demselben Namen leicht
unterscheiden lassen.

Ausschneiden, Kopieren und Einfügen sind nicht in der Standardanordnung. Sie sind Katalogelemente, die Sie
auf die Leiste ziehen können.

---
title: Diff & Merge
description: "Datei-, Ordner-, Patch- und Git-Reviews; bearbeitbare Ergebnisse; Aktionen für Blöcke; und das Auflösen von Konflikten im Drei-Wege-Merge."
source: 734d5d8b4c11
---

Editora hat einen eingebauten Diff-Viewer und einen Auflöser für Merge-Konflikte. Die Vergleiche
mit Git brauchen ein eingeschaltetes [Git](/docs/git); der Vergleich zweier beliebiger Dateien
nicht.

## Diff-Viewer

Vergleichen Sie Dateien in einem eigenen Tab, **nebeneinander** oder **vereinheitlicht**, mit Hintergründen
pro Zeile, Hervorhebung der Wörter innerhalb einer Zeile, Änderungsbändern zwischen zusammengehörigen Blöcken
und einer Übersicht über das ganze Dokument am rechten Rand.

![Ein Diff von Themes.java nebeneinander, HEAD links und der Arbeitsbaum rechts, mit einer hervorgehobenen geänderten Zeile, Hervorhebung auf Wortebene darin und eingeklappten unveränderten Zeilen](/screenshots/features/diff-merge.png "Der Diff-Viewer nebeneinander, mit eingeklappten unveränderten Zeilen.")

| Vergleichen | Befehl | Emacs-Taste |
| --- | --- | --- |
| Mit HEAD | `diff.vsHead` | `C-x v =` |
| Mit einem Commit | `diff.vsCommit` | (Palette) |
| Mit einem Branch | `diff.vsBranch` | (Palette) |
| Mit einem Tag | `diff.vsTag` | (Palette) |
| Mit einer anderen Datei | `diff.compareWith` | (Palette) |
| Zwischenablage oder leeren Text mit der aktiven Datei | `diff.compareClipboard` / `diff.compareBlank` | (Palette) |
| Zwei Ordner rekursiv | `diff.compareDirectories` | (Palette) |
| Alle bereitgestellten Änderungen | `diff.reviewStaged` | (Palette / Fenster Commit) |
| Alle nicht bereitgestellten und nicht verfolgten Änderungen | `diff.reviewUnstaged` | (Palette / Fenster Commit) |
| Eine `.patch`/`.diff` im Viewer öffnen | `diff.openPatchFile` | (Palette) |

Die anderen Tastenbelegungen binden standardmäßig keinen dieser Befehle; die
[Tastenkürzel-Referenz](/keybindings) listet jede Tastenbelegung auf.

Ist eine Datei geöffnet, dient ihr aktueller (möglicherweise ungespeicherter) Text als
Arbeitsseite. Eine vereinheitlichte `.patch`/`.diff`-Datei öffnet sich als ein navigierbares Review über mehrere Dateien
mit Status und Statistik pro Datei, und jeder Block trägt die Zeilennummern, die sein
Kopf angibt, sodass ein Block bei Zeile 500 ab 500 nummeriert ist und die Lücke zwischen
zwei Blöcken sichtbar wird. Git-Reviews bieten dieselbe Navigation über jede
bereitgestellte oder im Arbeitsbaum geänderte Datei. Offene Diffs **aktualisieren sich live**, wenn sich die
zugrunde liegenden Dateien auf der Festplatte ändern oder nach einer Git-Änderung wie einem Commit, einem Stage
oder einem Checkout, und behalten dabei die ausgewählte Änderung, die Bildlaufpositionen, die fokussierte
Seite und den Teiler der Dateiliste bei.

Die Vergleichssteuerung kann Leerraum oder Groß-/Kleinschreibung ignorieren, eine intelligente Zeilenausrichtung verwenden,
unveränderten Kontext einklappen, lange Zeilen umbrechen, die Anordnung wechseln, die Seiten tauschen und
einen Patch exportieren. Binäre und sehr große Eingaben werden auf sichere Metadaten oder begrenzte
Zeilenvergleiche reduziert, statt dekodiert oder als gewöhnlicher Text dargestellt zu werden, und
diese reduzierten Vergleiche bleiben schreibgeschützt. In einem Block umgeschriebener Zeilen werden die
entfernten Zeilen zuerst aufgeführt und ihre Ersetzungen danach, mit oder
ohne intelligente Ausrichtung.

Die Steuerelemente sind auch Befehle und wirken auf den Diff, in dem die Tastatur ist:

| Aktion | Befehl |
| --- | --- |
| Leerraum exakt, gekürzt oder gar nicht vergleichen | `diff.cycleWhitespace` |
| Die unveränderten Zeilen einklappen oder anzeigen | `diff.toggleCollapseContext` |
| Lange Zeilen umbrechen | `diff.toggleWrapLines` |
| Die geänderten Wörter in geänderten Zeilen markieren | `diff.toggleWordHighlight` |
| Nächste / vorherige Datei eines Patch- oder Ordner-Reviews | `diff.nextFile` / `diff.previousFile` |
| Die Datei an der geänderten Zeile am Cursor öffnen | `diff.openLineInEditor` |
| Den Vergleich als Patch exportieren | `diff.exportPatch` |

**Patch exportieren…** speichert den aktuellen Vergleich als vereinheitlichte `.patch`-Datei. Der
Patch behält die eigenen Zeilenenden jeder Seite bei, sodass ein Patch aus einer Datei mit Windows-Zeilenenden
(CRLF) auf diese Datei passt, und er bewahrt ein fehlendes abschließendes Zeilenende auf
jeder geänderten Seite. Eine Datei in einer Ein-Byte-Kodierung wie Latin-1 oder
Windows-1252 erhält ihren Patch in dieser Kodierung; sonst ist der Patch UTF-8. Der
Patch wird im Hintergrund berechnet, und zwei Texte, die fast nichts gemeinsam
haben, werden als ein Block geschrieben. Der Export ist nicht verfügbar, wenn eine Seite binär oder
zu groß zum Laden ist.

Eine `.patch`/`.diff`, die zum Review geöffnet ist, kann aus dem Viewer angewendet werden:
**Diff: Geprüften Patch auf den Arbeitsbaum anwenden** (`diff.applyPatchToWorkingTree`)
oder **Diff: Geprüften Patch auf den Index anwenden** (`diff.applyPatchToIndex`).

Um einen Patch aus bereitgestellten Änderungen, nicht bereitgestellten Änderungen oder einem Commit zu erstellen oder um
einen auf den Arbeitsbaum oder den Index anzuwenden, siehe [Git-Patches](/docs/git#patches).

### Code-Intelligenz in einem Diff

Ist eine Seite eines Diffs Ihre Datei (eine Änderung im Arbeitsbaum oder eine Datei,
verglichen mit HEAD, einem Branch oder einer Revision), funktionieren diese Befehle von dieser
Seite aus, nebeneinander:

- **Dokumentation anzeigen (Hover)** antwortet über dem Diff, am Cursor.
- **Gehe zur Definition** und **Referenzen suchen** öffnen die Datei an Zeile und Spalte des
  Cursors und laufen von dort aus.
- **In der Karte anzeigen** (`projectMap.revealActiveFile`) zeigt diese Datei auf der
  Projektkarte.

Sie verwenden Ihre üblichen Tastenkürzel und funktionieren überall dort, wo der Cursor auf einer Zeile
Ihrer Datei steht: auf ihrer Seite, auf den unveränderten Zeilen der anderen Seite (es sind dieselben
Zeilen) und in der vereinheitlichten Ansicht auf unveränderten und hinzugefügten Zeilen.

Auf einer Zeile, die Ihre Datei nicht hat, etwa einer geänderten Zeile der Revision oder einer
entfernten Zeile in der vereinheitlichten Ansicht, fragen **Dokumentation anzeigen (Hover)** und **Gehe zur Definition**
nach der Revision selbst. Editora gibt den Text der Revision dem Sprachserver Ihrer Datei
als temporäres Dokument, neben der Datei, aber nie auf die Festplatte geschrieben,
stellt die eine Frage und schließt es wieder. Eine Definition innerhalb der
Revision bewegt den Cursor des Diffs dorthin; eine Definition anderswo öffnet sich wie gewohnt.
Der Sprachserver der Datei muss laufen (öffnen Sie die Datei einmal, falls er es
nicht tut), und eine Revision, die zu groß für ihn ist, wird nicht gesendet. Die meisten Server antworten für
ein solches Dokument. Der Java-Server antwortet nur in einem Ordner, dem Sie vertrauen, wo er
Ihren Build lädt; anderswo sieht er jede Datei für sich. gopls liest es als Teil des Pakets der Datei und meldet daher einen Moment lang
die Deklarationen der Revision als doppelt deklariert. rust-analyzer gibt
keine Antwort, weil das Dokument nicht Teil des Crates ist. **Referenzen suchen** und **In der Karte anzeigen** sagen, dass die Zeile
nicht in Ihrer Datei ist. In einem Diff zweier Revisionen gibt es keine Datei, und die
Befehle funktionieren wie überall sonst.

## Ordnervergleiche

Klicken Sie mit der rechten Maustaste auf einen Ordner im Projektbaum, um ihn rekursiv mit HEAD, einem
Branch, einem Tag oder einer gewählten Revision zu vergleichen. `git.compareBranch` prüft jede Datei, die
sich zwischen einem Branch und dem aktuellen unterscheidet, und das Git-Log prüft einen Commit
oder den Unterschied zwischen zwei ausgewählten Commits (siehe
[Git-Log](/docs/git#git-log)). Sie können auch zwei beliebige Verzeichnisse vergleichen mit
`editora --diff-ui DIR DIR`. Der Scan läuft im Hintergrund, beachtet die Ignorier-Regeln von Git
auf beiden Seiten, schließt `.git` aus und listet nur geänderte, nur links oder
nur rechts vorhandene Dateien in einem verzögert geladenen Review auf.

`editora --diff-ui LEFT RIGHT` startet einen isolierten Vergleichsarbeitsbereich, ohne
eine normale Editora-Sitzung wiederherzustellen. Verwenden Sie die Schaltfläche mit dem Editora-Zeichen in seiner Symbolleiste
(oder **Diff: Nur-Diff-Fenster verlassen**, `diff.exitDiffMode`), um die volle
Oberfläche wiederherzustellen, ohne den Vergleich zu schließen oder neu zu laden. Läuft Editora bereits,
öffnet sich der Vergleich in einem eigenen Fenster dieses Editors
(siehe [Ein Editor, nicht zwei](/docs/cli#one-editor-not-two)).

## Änderungen übernehmen

Auf der bearbeitbaren Seite können Sie mit Pfeilen am Rand **Änderungen Block für Block übernehmen**: ein
einfacher Winkel an jeder geänderten Zeile und ein doppelter Winkel am Anfang eines ganzen
Blocks. **Alle übernehmen** in der Symbolleiste ersetzt die bearbeitbare Datei vollständig durch die andere Seite
(nach einer Bestätigung). Git-Vergleiche bieten außerdem die Aktionen Vormerken, Aus Index entfernen
und Zurücksetzen für den ausgewählten Block oder die ausgewählte Zeile, dazu Block kopieren und Geänderte Zeile
im Editor öffnen.

Übernahmen laufen über einen Puffer mit Rückgängig, sodass **Rückgängig** und **Speichern** in der Symbolleiste
auf sie wirken und nichts auf die Festplatte geschrieben wird, bis Sie speichern. Welche Seite
bearbeitbar ist, hängt vom Vergleich ab (die Arbeitsdatei bei Vergleichen mit HEAD und mit einem Commit,
Ihre lokale Datei bei „Vergleichen mit“). Zeilenenden und der Zustand des abschließenden Zeilenendes werden
beibehalten, und veralteter lokaler Inhalt wird abgelehnt statt überschrieben.

Bei einem lokalen Vergleich öffnet **Lokales Ergebnis bearbeiten** einen Entwurf des Ergebnisses mit Syntaxhervorhebung
unter dem Diff. Das Bearbeiten des Entwurfs erstellt nach einer kurzen Pause einen neuen Diff; das Übernehmen
ändert den echten Editor in einem geschützten Vorgang, der sich rückgängig machen lässt. Er wird nie
stillschweigend gespeichert. Ergebnisentwürfe nehmen am Schutz beim Schließen von Tabs und Fenstern teil, sodass ein
bearbeitetes Ergebnis nicht ohne dieselbe Wahl zwischen Speichern / Verwerfen / Abbrechen verschwinden kann
wie ein gewöhnlicher Puffer. Veraltete Git-/Index-Blöcke werden abgelehnt, statt
auf einen neueren Arbeitsbaum angewendet zu werden.

Dieselben Aktionen funktionieren über die Tastatur:

| Aktion | Befehl |
| --- | --- |
| Die Änderung am Cursor, oder nur ihre Zeile, in die lokale Datei übernehmen | `diff.applyChange` / `diff.applyLine` |
| Das abschließende Zeilenende der anderen Seite übernehmen, oder dessen Fehlen | `diff.applyFinalNewline` |
| Die zuletzt übernommene Änderung zurücknehmen | `diff.undoApplied` |
| Die Datei speichern, in die die Änderungen übernommen wurden | `diff.saveResult` |
| Nur die Zeile am Cursor vormerken, aus dem Index entfernen oder zurücksetzen | `diff.stageLine` / `diff.unstageLine` / `diff.revertLine` |
| Das bearbeitete Ergebnis übernehmen oder zurücksetzen | `diff.applyResult` / `diff.resetResult` |

## Merge-Konflikte

Hat Git nicht zusammengeführte Index-Stufen, öffnet `merge.resolve` einen Drei-Wege-Auflöser
mit dem gemeinsamen Vorfahren, der eigenen und der fremden Version. Unabhängige und identische
Änderungen werden automatisch kombiniert; auseinanderlaufende Bereiche bieten die Wahl zwischen Basis, Unsere und Ihre
über einem bearbeitbaren Ergebnis. Das Übernehmen lässt sich rückgängig machen und ist gegen einen
Puffer geschützt, der sich geändert hat, während der Auflöser offen war. Sobald Sie das Ergebnis von
Hand bearbeiten, kann die Wahl einer anderen Auflösung diese Änderungen nicht stillschweigend löschen.

Der Auflöser gruppiert Änderungen so, wie Git es tut: Änderungen an benachbarten Zeilen sind
ein Konflikt, sodass jeder Bereich, den Git als Konflikt gemeldet hat, angezeigt und keiner
ungesehen kombiniert wird. Jeder Konflikt kann **Unsere übernehmen**, **Ihre übernehmen**,
**Beide übernehmen** oder **Basis übernehmen** erhalten, und der Kopf zählt, wie viele
aufgelöst sind. Ein Konflikt, den Sie ungelöst lassen, wird genau so zurückgeschrieben, wie er war.

Weicht die Datei von Gits Merge der drei Versionen ab, zum Beispiel
weil Sie einige Konflikte bereits von Hand aufgelöst haben, arbeitet der Auflöser mit
den Konfliktmarkierungen, die die Datei noch hat, und was Sie aufgelöst haben, bleibt aufgelöst.
Kann er nicht erkennen, was Sie wollen, meist weil die Datei keine Markierungen
mehr hat und schon aufgelöst aussieht, fragt er: **Mit Gits Versionen beginnen** zeigt
jeden Konflikt erneut, und das Übernehmen dieses Ergebnisses ersetzt den Inhalt der Datei;
**Markierungen der Datei verwenden** wird angeboten, wenn die Datei noch Markierungen hat; Abbrechen
lässt die Datei unberührt.

Ist die Datei eine der Dateien des Repositorys mit Konflikten und hat das Ergebnis keinen
Konflikt mehr, speichert das Übernehmen die Datei auch und merkt sie vor, wodurch sie
aus der Gruppe Konflikte des Fensters Commit verschwindet. Eine teilweise Auflösung wird nur
in den Puffer geschrieben. Im Fenster Commit werden Dateien mit Konflikten aufgelistet, mit
Aktionen, um eine Seite zu behalten, und Als gelöst markieren, sowie den Steuerelementen Fortsetzen / Überspringen / Abbrechen
für den laufenden Vorgang; siehe
[Laufende Vorgänge und Konflikte](/docs/git#operations-in-progress-and-conflicts).

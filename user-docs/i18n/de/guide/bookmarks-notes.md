---
title: Lesezeichen & Notizen
description: "Lesezeichen und persönliche Notizen an Code oder Projektordnern, mit dateiübergreifender Navigation."
source: 02f6fa88ab9d
---

Zwei Arten, Code zu markieren. Beide gelten je Projekt und werden außerhalb Ihrer
Dateien gespeichert.

## Lesezeichen

Setzen oder entfernen Sie ein Lesezeichen in einer Zeile mit `C-c m` oder über das Kontextmenü des Editors
(**Lesezeichen hinzufügen** / **Lesezeichen entfernen**, bezogen auf die angeklickte Zeile). Es zeigt eine Markierung
in der Randspalte und kann eine kurze Notiz tragen. Die Markierung selbst dient nur der Anzeige. Ein Klick in
die Randspalte setzt oder entfernt kein Lesezeichen, weil der Haltepunktstreifen und das Ausführen-▶
schmale Ziele in derselben Randspalte sind und ein leicht danebenliegender Klick ein
versehentliches Lesezeichen setzen würde, statt zu treffen, worauf Sie gezielt haben.

![Das Lesezeichen-Werkzeugfenster neben Shelf.java: Lesezeichen gruppiert unter dem aktuellen Projekt und dann nach Datei, jeweils mit Zeilentext und Zeilennummer; die Randspalte des Editors markiert die Zeile mit dem Lesezeichen](/screenshots/docs/bookmarks.png "Das Lesezeichen-Werkzeugfenster gruppiert Lesezeichen nach Projekt und Datei.")

Die Menüs des Projektbaums und der Projektkarte können ein Lesezeichen in die erste Zeile einer Datei setzen, ohne
sie vorher zu öffnen, oder ein Lesezeichen direkt an einen Ordner hängen. Beide zeigen
eine kompakte Lesezeichen-Markierung hinter dem Datei- oder Ordnernamen.

| Aktion | Befehl | Emacs-Taste |
| --- | --- | --- |
| Lesezeichen setzen/entfernen | `bookmarks.toggle` | `C-c m` |
| Nächstes / vorheriges in der Datei | `bookmarks.next` / `previous` | `C-c ]` / `C-c [` |
| Springen (dateiübergreifend) | `bookmarks.jump` | `M-g b` |
| Ein Kürzel zuweisen | `bookmarks.setMnemonic` | (Palette) |

### Kürzel

Ein Lesezeichen kann ein **einzelnes Zeichen** tragen, und dieses Zeichen wird zu einem
Kürzel, das von überall im Projekt dorthin springt. Weisen Sie es mit
`bookmarks.setMnemonic` in der Zeile mit dem Lesezeichen zu; eine leere Antwort löscht es. In einem
[eingeschränkten](/docs/editing#the-emacs-editing-model) Puffer bittet Sie der Befehl,
zuerst zu erweitern.

Ein Kürzel ist **innerhalb eines Projekts eindeutig**, sodass `3` eine Stelle im
Projekt bedeutet und nicht eine Stelle je Datei. So springt sein Tastenkürzel immer an genau eine
Stelle. Wenn Sie eines zuweisen, das schon vergeben ist, wird es verschoben, ohne Fehlermeldung.

Jede der zehn Ziffern hat einen eigenen Befehl, `bookmarks.gotoMnemonic0` bis
`bookmarks.gotoMnemonic9`, sodass Sie jeden unter **Einstellungen → Tastenbelegungen** auf ein einzelnes Tastenkürzel legen
und mit einem Tastendruck ohne Nachfrage springen können.
Auch Buchstaben funktionieren als Kürzel und sind über die Lesezeichen-Auswahl erreichbar; nur
die Ziffern haben einen eigenen belegbaren Befehl.

Das Fenster zeigt das Kürzel **am Anfang der Zeile**, weil es der einzige Teil
eines Lesezeichens ist, der sonst unsichtbar wäre.

### Das Lesezeichen-Fenster

Das Werkzeugfenster **Lesezeichen** (`M-2`) listet sie dateiübergreifend in einer Reihenfolge auf, die Sie
bestimmen: Verschieben Sie ein Lesezeichen oder eine ganze Dateigruppe mit Alt+Up/Down, mit Verschieben im
Kontextmenü oder per Ziehen und Ablegen. Es gruppiert nach Projekt, zeigt immer die Gruppe **Allgemein**
(ohne Projekt) und das **aktuelle Projekt**, mit einem Schalter **Aus allen Projekten anzeigen**
(`bookmarks.toggleAllProjects`), um die Lesezeichen aller anderen Projekte einzublenden und zu ihnen
zu springen. Die Zeilenaktionen sind auch Befehle und wirken auf die ausgewählte
Zeile: `bookmarks.moveSelectedUp` / `bookmarks.moveSelectedDown`,
`bookmarks.editSelectedNote`, `bookmarks.deleteSelected` und
`bookmarks.deleteAllInSelectedFile`. Lesezeichen folgen
ihrem Inhalt durch Bearbeitungen, und sie werden am gespeicherten Zeilentext neu verankert, wenn
sich eine Datei außerhalb des Editors ändert, sodass sie externe Änderungen überstehen. Sie liegen in
`bookmarks.json`.

## Persönliche Notizen

Persönliche Notizen hängen eine Anmerkung an ein **Wort, eine Zeile, einen Bereich oder einen
Projektordner**, gespeichert *außerhalb* der Datei. Sie sind für schreibgeschützten, generierten oder
gemeinsam genutzten Code gedacht und für Projektkontext, der nicht in eine Quelldatei gehört.
Notizen sind **standardmäßig eingeschaltet**; schalten Sie sie unter **Einstellungen → Arbeitsbereich → Funktionen**
um (*Persönliche Notizen aktivieren*).

![Das Werkzeugfenster Persönliche Notizen neben Shelf.java mit einer Notiz in Zeile 48, Check the discount rounding before the release; die Zeile mit der Notiz ist im Editor getönt und in der Randspalte markiert](/screenshots/docs/notes.png "Eine persönliche Notiz an einer Zeile: im Editor getönt, im Werkzeugfenster Persönliche Notizen aufgelistet.")

| Aktion | Befehl | Emacs-Taste |
| --- | --- | --- |
| Eine Notiz hinzufügen | `notes.add` | `C-c n` |
| Die Notiz am Cursor bearbeiten | `notes.editNote` | `C-c e` |
| Die Notiz erledigen / wieder öffnen | `notes.toggleResolved` | (Palette) |
| Nächste / vorherige | `notes.next` / `previous` | (Palette) |
| Springen (dateiübergreifend) | `notes.jump` | `M-g n` |
| Volltextsuche | `notes.search` | (Palette) |
| Notiz in der Zeile löschen | `notes.delete` | (Palette) |
| Notizen als JSON exportieren | `notes.export` | (Palette) |

Fügen Sie eine über das Kontextmenü des Editors hinzu (*Persönliche Notiz hinzufügen* / *Notiz zur
Auswahl hinzufügen*) oder mit `C-c n`. Ein Bereich mit Notiz bekommt eine sanfte Hervorhebung und eine bernsteinfarbene Anfangsmarkierung,
die Sie **zum Bearbeiten anklicken** können, und beim Darüberfahren erscheint der Text der Notiz, gerendert als
Markdown. Notiztexte werden in einem mehrzeiligen Dialog bearbeitet (Ctrl/Cmd+Enter speichert),
der die Cursortasten Ihrer Tastenbelegung beachtet.

Sie können auch aus dem Menü des Projektbaums oder der Projektkarte eine Notiz an die erste Zeile einer Datei oder eine Notiz direkt an einen Ordner
hängen. Eine Markierung hinter dem Namen macht Pfade mit Notizen
beim Navigieren sichtbar. Ordnernotizen erscheinen als Tooltips im Projektbaum;
wenn Sie im Notizenfenster einen Ordnereintrag aktivieren, öffnet sich der Projekt-Explorer mit
diesem Ordner ausgewählt.

Notizen folgen ihrem Anker durch Bearbeitungen und finden sich über den umgebenden
Text wieder, wenn sich eine Datei extern ändert; als verwaist markieren sie sich nur, wenn der
Anker verschwindet. Das Werkzeugfenster **Persönliche Notizen** (`M-5`) gruppiert sie je Datei
mit einem Filter, und wie Lesezeichen gruppiert es nach Projekt, Allgemein plus das aktuelle,
mit einem Schalter **Notizen aller Projekte anzeigen** (`notes.toggleAllProjects`). Seine Zeilenaktionen
wirken auch aus der Palette auf die ausgewählte Notiz: `notes.editSelected`,
`notes.toggleSelectedResolved`, `notes.deleteSelected` und
`notes.deleteAllInSelectedFile`. Datei- und Ordnerzeilen verwenden passende
Symbole, damit ihre Ziele klar bleiben. Sie liegen in `notes.json`. Ein zweiter
Schalter, **Text mit persönlicher Notiz hervorheben** (**Einstellungen → Editor → Anzeige** oder
`view.toggleNoteIndicators`), blendet nur die Hervorhebung und ihre Anfangsmarkierung aus,
während die Notizen eingeschaltet bleiben. Die Hervorhebung deckt in jeder Zeile einer umbrochenen
Zeile nur den eigenen Text der Notiz ab, und eine Notiz in einer eingeklappten Zeile erscheint, sobald der Faltbereich
geöffnet ist.

Quellverweise im Notizenfenster verwenden denselben kompakten, zurückhaltenden Zeilennummern-Stil
wie Struktur und Lesezeichen, sodass der Notiztext optisch im Vordergrund bleibt.

---
title: Einstellungssynchronisierung
description: "Halten Sie Snippets, Abkürzungen, Vorlagen, Ihr persönliches Wörterbuch und Ihre Tastenkürzel auf jedem Rechner gleich, über ein privates Git-Repository, das Ihnen gehört."
source: 10f8ed2b8623
---

Die Einstellungssynchronisierung hält fünf Arten persönlicher Daten auf jedem Rechner gleich, auf dem Sie
Editora verwenden. Die Daten wandern über ein **Git-Repository, das Ihnen gehört**; es gibt
kein Editora-Konto und keinen Editora-Server. Sie ist **standardmäßig aus**.

## Was synchronisiert wird

| Daten | Datei im [Konfigurationsordner](/docs/configuration) |
| --- | --- |
| Snippets | `snippets/<language>.json` |
| Abkürzungen | `abbreviations.json` |
| Vorlagen | `templates/<id>.json` |
| Persönliches Wörterbuch | `dictionary.txt` |
| Tastenkürzel | Teil von `settings.json`; `keybindings.json` im Repository |

Jede der fünf hat ihren eigenen Schalter unter **Was synchronisiert wird**, sodass Sie eine
davon auslassen können.

Sonst wird nichts synchronisiert. Ihre übrigen Einstellungen in `settings.json` (auch
welche Tastenbelegung Sie verwenden), Makros, Designs, Plug-ins und der Sitzungszustand bleiben auf dem
Rechner, auf dem sie entstanden sind. Die Karte **Was synchronisiert wird** sagt das ebenfalls.

### Tastenkürzel

**Tastenkürzel** synchronisiert die Tastenbelegungen, die Sie auf der
[Seite Tastenbelegungen](/docs/keymaps#rebinding-commands) geändert haben: jede Neubelegung, jedes Tastenkürzel,
das Sie entfernt haben, und jedes Zurücksetzen. Es umfasst die Änderungen, die Sie in **jeder
Tastenbelegung** vorgenommen haben: Editora führt für jede Tastenbelegung einen Satz für alle Systeme, sodass ein
Tastenkürzel, das Sie auf einem Mac ändern, auch unter Linux und Windows geändert ist (Ctrl auf dem einen ist Cmd auf dem
anderen, in den Tastenbelegungen mit einer macOS-Form). Eine `keybindings.json` aus dieser Version
wird von einem älteren Editora nicht gelesen.

Welche Tastenbelegung ein Rechner verwendet, entscheidet er selbst, und das wird nicht synchronisiert. Ein Rechner,
der eine andere Tastenbelegung verwendet, behält zum Beispiel Ihre Änderungen an der Emacs-Tastenbelegung und
verwendet sie, wenn Sie ihn auf Emacs umstellen.

Ein Tastenkürzel für ein Makro, ein externes Werkzeug oder eine Ausführungskonfiguration wird synchronisiert
wie jedes andere, das Makro, das Werkzeug oder die Ausführungskonfiguration selbst aber nicht. Auf einem
Rechner, der es nicht hat, tut das Tastenkürzel nichts.

## Einrichten

Sie brauchen ein installiertes `git` und ein Git-Repository, das entweder leer ist oder bereits
von einem anderen Ihrer Rechner zur Synchronisierung verwendet wird. Verwenden Sie ein **privates** Repository:
Snippets und Vorlagen können privaten Text enthalten.

1. Öffnen Sie **Einstellungen → Synchronisierung**, oder führen Sie **Einstellungssynchronisierung: Einrichten…** (`sync.setup`) aus.
2. Fügen Sie die URL des Repositorys in **Repository** ein, zum Beispiel
   `git@github.com:you/editora-sync.git`, und prüfen Sie den **Branch**.
   Wenn die [GitHub CLI](/docs/github) installiert und angemeldet ist, fragt **Auf
   GitHub erstellen…** nach einem Namen, legt ein privates Repository an und trägt die URL
   ein.
3. Klicken Sie auf **Verbinden**.

![Die Seite Synchronisierung im Einstellungsfenster: ein Feld für die Repository-URL, ein Branch-Feld mit der Schaltfläche Verbinden, eine Statuszeile mit Nicht verbunden und den Schaltflächen Jetzt synchronisieren und Sync-Ordner öffnen, und die ersten Schalter unter Was synchronisiert wird für Snippets, Abkürzungen, Vorlagen und das persönliche Wörterbuch](/screenshots/docs/settings-sync.png "Einstellungen → Synchronisierung vor dem Verbinden.")

Das Feld **Repository** nimmt keine URL mit einem Passwort oder Token darin an
(`https://me:TOKEN@host/…`, oder ein Token als Benutzername): Das Feld wird
rot, nennt den Grund, und nichts wird gespeichert. Eine solche URL stünde im Klartext in Ihren
Einstellungen. Melden Sie sich stattdessen über einen Git-Credential-Helper an (für GitHub
`gh auth setup-git`), oder verwenden Sie eine SSH-URL. Ein **Branch**-Name, den Git
ablehnen würde, etwa `a..b`, färbt dieses Feld ebenso rot und wird nicht gespeichert.

Verbinden sieht sich das Repository an, bevor sich etwas ändert. Enthält es bereits
Daten, nennt ein Dialog, wie viele Einträge auf diesem Rechner ankämen, wie viele
dieser Rechner senden würde und wie viele auf beiden Seiten abweichen. Durch das Verbinden wird auf
keiner Seite etwas entfernt. Während es nachsieht, beendet **Abbrechen** das Warten; auf keiner
Seite ändert sich etwas.

Kann Verbinden nicht fortfahren (das Repository oder der Branch fehlt, das Repository
ist nicht erreichbar, oder GitHub meldet einen Fehler), nennt die Zeile **Status** den Grund. Der
Grund bleibt dort stehen, bis Sie das Repository bearbeiten, es erneut versuchen oder die Verbindung trennen.

Wiederholen Sie dieselben Schritte auf jedem weiteren Rechner, mit derselben URL.
**Trennen** beendet die Synchronisierung auf diesem Rechner und lässt das Repository und
Ihre lokalen Dateien, wie sie sind.

## Wann synchronisiert wird

Mit eingeschaltetem **Automatisch synchronisieren** synchronisiert Editora:

- wenige Sekunden nach dem Start,
- etwa eine halbe Minute, nachdem Sie ein Snippet, eine Abkürzung, eine Vorlage,
  das Wörterbuch oder ein Tastenkürzel geändert haben (eine Neubelegung, ein Zurücksetzen oder einen Wechsel der Tastenbelegung), und
- in dem auf der Seite eingestellten Intervall (standardmäßig 15 Minuten), solange ein Editora-Fenster
  den Fokus hat.

**Einstellungssynchronisierung: Jetzt synchronisieren** (`sync.now`) und die Schaltfläche **Jetzt synchronisieren** führen eine
Synchronisierung auf Abruf aus. Eine Datei, die Sie im Konfigurationsordner von Hand bearbeiten, wird von der nächsten
zeitgesteuerten Synchronisierung übernommen.

Während eine Synchronisierung läuft, hält **Abbrechen** auf der Seite Synchronisierung sie an, bis zu dem Moment, in dem sie
beginnt, die zusammengeführten Dateien auf diesem Rechner zu schreiben. Eine abgebrochene Synchronisierung ändert
hier nichts, und die nächste beginnt von vorn. Sobald die Dateien geschrieben werden,
ist es zu spät: Die Seite sagt das, und die Synchronisierung wird abgeschlossen.

Die Zeile **Status** beginnt mit einer Plakette:

- grün **Verbunden**, mit dem Zeitpunkt der letzten Synchronisierung (*vor 5 Min. synchronisiert* oder *noch
  nicht synchronisiert*);
- gelb **Nicht verbunden**: Die Synchronisierung ist nicht eingerichtet oder ausgeschaltet, ein anderes
  Editora auf demselben Konfigurationsordner übernimmt die Synchronisierung, oder das Repository war nicht
  erreichbar und die nächste Synchronisierung versucht es von selbst erneut;
- rot **Synchronisierung schlägt fehl**: Sie werden gebraucht, zum Beispiel weil die Anmeldung
  abgelehnt wurde, das Repository nicht da ist, `git` fehlt oder eine große Entfernung
  auf **Trotzdem synchronisieren** wartet.

Während eine Synchronisierung läuft, ergänzt die Plakette *wird synchronisiert…*. Die Zeile darunter nennt den
Grund, aus dem eine Synchronisierung fehlschlug, oder was die letzte getan hat, zum Beispiel „3 empfangen,
1 gesendet“. Ankommende Änderungen werden in jedem offenen Fenster ohne
Neustart übernommen.

## Wie Änderungen zusammengeführt werden

Änderungen werden **Eintrag für Eintrag** zusammengeführt, nicht Datei für Datei: ein Snippet, eine
Abkürzung, ein Wort im Wörterbuch, ein Tastenkürzel. Zwei Rechner, die jeweils ein
Snippet zur selben Sprache hinzugefügt haben, haben am Ende beide, und zwei Rechner, die jeweils
einen anderen Befehl neu belegt haben, behalten beide Neubelegungen. Eine Vorlage wird als
ganze Datei zusammengeführt.

Wurde **derselbe Eintrag** auf zwei Rechnern geändert, behält der Rechner, der synchronisiert,
seine eigene Version. Die andere Version geht nicht verloren: Sie bleibt im
Git-Verlauf des Repositorys. Die Statuszeile nennt die Einträge, bei denen das geschah.

Eine Datei, die auf einer der beiden Seiten nicht gelesen werden kann oder die von einem neueren
Editora geschrieben wurde, bleibt auf beiden Seiten unangetastet und wird in der Statuszeile genannt.

Eine Synchronisierung, die mehr als die Hälfte einer Kategorie mit zehn oder mehr
Einträgen entfernen würde, hält an und fragt zuerst: Die Seite Synchronisierung zeigt **Trotzdem synchronisieren**. So
kann eine beschädigte Datei auf einem Rechner die anderen nicht leeren.

## Sicherungen

Bevor eine Synchronisierung eine Datei in Ihrem Konfigurationsordner ersetzt oder löscht, kopiert sie diese
Datei nach `sync/backups/<timestamp>/` im Konfigurationsordner. Tastenkürzel, die sie ersetzt,
werden dort als `keybindings.json` gespeichert. Die letzten zehn Sätze werden
aufbewahrt. **Sync-Ordner öffnen** auf der Seite Synchronisierung öffnet den Ordner.

## Zugangsdaten und Fehler

Editora meldet sich beim Repository mit **Ihren eigenen Git-Zugangsdaten oder Ihrem SSH-Schlüssel**
an, denselben, die `git` in einem Terminal verwendet, und speichert keine eigenen.

Enthält die gespeicherte Repository-URL ein Passwort oder Token, zum Beispiel eine
von Hand in `settings.json` geschriebene, zeigt die Seite Synchronisierung über dem
Repository eine Warnung mit zwei Schaltflächen. **Aus der URL entfernen** speichert die URL ohne das
Geheimnis; die nächste Synchronisierung meldet sich mit Ihrem Credential-Helper oder SSH-Schlüssel an, richten Sie also
vorher einen ein. **Vorerst behalten** blendet die Warnung aus, bis Editora neu startet.
**Konfiguration exportieren…** lässt ein solches Geheimnis immer aus dem Archiv heraus.

Mit mehr als einem Konto in der [GitHub CLI](/docs/github) (einem privaten und einem
Arbeitskonto, umgeschaltet mit `gh auth switch`) hängt die Synchronisierung nicht davon ab, welches
gerade aktiv ist. Sie ermittelt, welches Ihrer `gh`-Konten das
Repository lesen kann, merkt sich den Namen dieses Kontos auf diesem Rechner und meldet sich
fortan damit an; die Zeile **Status** unter Einstellungen → Synchronisierung nennt das Konto. Das
gilt für ein `https://`-Repository auf einem Host, bei dem `gh` angemeldet ist. Eine SSH-URL
oder ein anderer Credential-Helper meldet sich so an, wie Ihr `git` es tut. In beiden Fällen fragt Git
`gh` nach dem Token, und Editora sieht oder speichert es nie.

Eine Git-Konfiguration, die die Repository-URL umschreibt (eine insteadOf-Regel, zum
Beispiel eine, die HTTPS-URLs von GitHub in SSH-URLs umwandelt), wirkt sich nicht auf die Synchronisierung aus:
Das Repository wird an der URL erkannt, die Sie eingegeben haben.

Eine automatische Synchronisierung fragt nie nach einem Passwort oder einer Passphrase und öffnet nie einen
Dialog. Schlägt sie fehl, erscheint der Grund einmal in der Statusleiste, und ein
Segment **Sync ⚠** bleibt dort, bis eine Synchronisierung gelingt; ein Klick darauf öffnet
Einstellungen → Synchronisierung. Eine Synchronisierung, die Sie selbst mit Jetzt synchronisieren starten, darf Ihren
Git-Credential-Helper verwenden.

Kann eine Synchronisierung das Repository nicht erreichen, ändert sich lokal nichts, und die nächste
Synchronisierung versucht es erneut. Eine mittendrin unterbrochene Synchronisierung wird von der nächsten
vollständig wiederholt.

Wenn sich zwei Editora-Prozesse einen Konfigurationsordner teilen (siehe
[`--new-instance`](/docs/cli#one-editor-not-two)), synchronisiert nur der erste.

## Befehle

| Aktion | Befehl | Standardtaste |
| --- | --- | --- |
| Einstellungen auf der Seite Synchronisierung öffnen | `sync.setup` | (Palette) |
| Einmal synchronisieren | `sync.now` | (Palette) |
| Automatische Synchronisierung ein- oder ausschalten | `sync.toggleAuto` | (Palette) |

## Verwandte Themen

- [Snippets & Vorlagen](/docs/snippets-templates) und
  [Konfiguration](/docs/configuration) beschreiben die Dateien, die synchronisiert werden.
- [Tastaturbelegung & Tastenkürzel](/docs/keymaps) beschreibt, wie man einen Befehl neu belegt.
- **Konfiguration exportieren…** erstellt ein einmaliges Archiv des gesamten
  Konfigurationsordners; siehe [Exportieren und zurücksetzen](/docs/configuration#export-and-reset).

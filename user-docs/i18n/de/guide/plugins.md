---
title: Plug-ins
description: "Plug-ins aus der Registry installieren, eines reparieren, das nicht funktioniert, und eigene schreiben, um Editora zu erweitern."
source: 0f1f04b1462d
---

Editora lässt sich mit **Plug-ins** erweitern, die Befehle, Tastenbelegungen, Werkzeugfenster,
Einträge im Editor-Menü und Segmente der Statusleiste hinzufügen. Im
[Plug-in-Katalog](/plugins) sehen Sie, was es gibt, oder Sie schreiben Ihr eigenes.

> Plug-ins sind in der **Beta**: Die API ist ausgereift genug, um darauf aufzubauen, und ein Plug-in funktioniert
> über Releases hinweg weiter, aber rechnen Sie von Release zu Release mit neuen Erweiterungspunkten. Plug-ins sind
> **standardmäßig aus** und laufen mit vollem Zugriff (keine Sandbox). Installieren Sie nur Plug-ins, denen Sie vertrauen.

## Installieren

1. Aktivieren Sie Plug-ins unter **Einstellungen → Plug-ins** (oder mit **Ansicht: Plug-ins umschalten**,
   `view.togglePlugins`). Im einfachen UI-Modus sind Plug-ins aus.
2. **Plug-ins durchsuchen…** (oder der Befehl `plugins.browse`) installiert aus der
   offiziellen Registry; **Aus Datei installieren…** (`plugins.installFromDisk`)
   installiert eine lokale `.zip`. Beide Schaltflächen sind ausgegraut, solange Plug-ins aus sind. Die
   Plug-in-Liste öffnet sich im Hauptfenster: Das Einstellungsfenster tritt beiseite, wenn
   sie erscheint, und kommt auf der Seite Plug-ins zurück, wenn sie sich schließt.
3. Lesen Sie den Dialog **Dieses Plug-in aktivieren?**, der auflistet, was das Plug-in tun wird
   (siehe [Was der Zustimmungsdialog zeigt](#what-the-consent-dialog-shows)), und
   wählen Sie **Aktivieren**. Bis dahin ändert sich nichts in Ihrem Plug-in-Ordner: Wenn
   Sie abbrechen, wird nichts installiert.
4. Starten Sie Editora neu, um es zu laden.

Sie können auch selbst einen Plug-in-Ordner nach `plugins/<id>/` in Ihrem Konfigurationsordner
kopieren, auf **Plug-ins neu laden** klicken und es ankreuzen (hinter demselben Dialog).

![Einstellungen auf der Seite Plug-ins: Plug-ins aktivieren eingeschaltet, der Bereich Installierte Plug-ins mit Plug-ins neu laden und dem Plug-in-Ordner, die Schaltflächen Plug-ins durchsuchen und Aus Datei installieren sowie die Registry-URL](/screenshots/docs/settings-plugins.png "Einstellungen → Plug-ins mit eingeschalteten Plug-ins und noch keinem installierten.")

„Durchsuchen“ markiert jeden Eintrag der Registry: **Installieren**, **Installiert**, **Update
verfügbar** (mit der Version, die Sie haben), **Neuere Version installiert**,
**Braucht Plug-in-API** *N* (ausgegraut, nicht installierbar, bis Editora aktualisiert ist) oder **Veraltet**
mit der Begründung der Registry. Vor dem Herunterladen fragt Editora, ob es das Plug-in
**installieren**, **aktualisieren** (alte → neue Version), **neu installieren** oder **zurückstufen** soll,
und vergleicht Versionen nach Semver: `1.10` ist neuer als `1.9`, `rc10` neuer als
`rc2`, eine Vorabversion älter als ihr Release, ein führendes `v` und `+build`-Metadaten
werden ignoriert. Ein Eintrag aus einer anderen als der eingebauten Registry nennt diese
Registry in der Frage, und bei ausgeschalteter Option **Signierte Registry erforderlich** sagt die
Frage, wenn die Registry nicht mit dem vertrauenswürdigen Schlüssel signiert ist.

Installierte Plug-ins liegen in Ihrem Konfigurationsordner unter `plugins/<id>/`, wobei der
Ordnername die ID des Plug-ins ist, und die aktivierten werden in
`plugins.json` festgehalten.

![Die Liste Plug-ins durchsuchen über dem Editor: ein Filterfeld und die Plug-ins der Registry, jedes mit Version, Installieren, Herausgeber und Beschreibung, etwa Example Plugin, Lorem Ipsum, Text Tools, Insert Tools, Scratchpad und Format Runner](/screenshots/docs/plugin-browse.png "Plug-ins durchsuchen: die Plug-ins der offiziellen Registry.")

### Aktualisieren und Entfernen

Ein Update ersetzt den Ordner des Plug-ins, behält aber `plugins/<id>/data/`, wo ein
Plug-in seine eigenen Dateien ablegt. Lehnen Sie ein Update ab, bleibt die Version, die Sie hatten,
installiert, und aktiviert, wenn sie es war.

Deklariert ein anderes Plug-in die ID eines installierten, fragt Editora zuerst
*A* **durch** *B* **ersetzen?**: Es träte an die Stelle dieses Plug-ins und der
Daten, die es gespeichert hat.

**Entfernen** in einer Zeile löscht das Plug-in dieser Zeile, nachdem es mit dem Namen des Plug-ins
gefragt hat und, wenn es gespeicherte Daten hat, gesagt hat, dass auch die Daten gelöscht werden. Seine `plugin.json` wird
zuletzt gelöscht, sodass ein Ordner, der sich nicht vollständig löschen lässt, weiter aufgeführt wird und
erneut entfernt werden kann.

Über die Tastatur wählen **Plug-ins: Plug-in aktivieren…**, **Plug-ins: Plug-in deaktivieren…**
und **Plug-ins: Plug-in entfernen…** in der Befehlspalette ein Plug-in aus und tun,
was das Kontrollkästchen seiner Zeile und **Entfernen** tun.

„Konfiguration exportieren“ lässt die Daten, die Plug-ins gespeichert haben, weg, es sei denn, Sie kreuzen
**Von Plug-ins gespeicherte Daten einschließen** an (das wird nur gefragt, wenn ein Plug-in Daten gespeichert
hat). Der Datenordner eines Plug-ins kann Tokens, Schlüssel oder Notizen enthalten, also lassen Sie das aus
für einen Export, den Sie weitergeben. Die Staging-Ordner des Installers werden nie
exportiert.

### Nach einem Editora-Update

Installierte Plug-ins funktionieren weiter, wenn Editora aktualisiert wird: Ihre Ordner, Einstellungen und Ihre Zustimmung bleiben, wie sie
waren. Ein Plug-in wird nur dann nicht mehr geladen, wenn es eine neuere Plug-in-API braucht, als Ihr Editora hat; seine Zeile sagt dann
„Braucht Plug-in-API N“, und ein Update von Editora bringt es zurück.

### Wann Änderungen wirksam werden

Plug-ins werden einmal geladen, beim Start, und jedes Fenster einer Sitzung führt die
Plug-ins aus, die beim Start geladen wurden, auch Fenster, die Sie später öffnen. Installieren,
Aktualisieren, Aktivieren, Deaktivieren oder Entfernen eines Plug-ins wird beim nächsten
Start wirksam. Das JAR eines laufenden Plug-ins bleibt geöffnet, daher wird sein Update oder Entfernen beim
nächsten Start angewendet, bevor irgendetwas geladen wird.

Die [Sprachen und Sprachserver](#languages-and-language-servers) eines Plug-ins
sind die Ausnahme: Sie folgen sofort, in jedem Fenster. Wird es aktiviert oder installiert,
erhalten offene Dateien mit seinen Endungen seine Sprache, und sein Server startet, wenn
einer gebraucht wird; wird es deaktiviert oder entfernt, werden sie wieder reiner Text (oder Editoras eigene
Sprache), und sein Server stoppt. Ein Update, das auf einen Neustart wartet, behält bis dahin die
Sprachen der laufenden Version.

Jede Zeile unter **Installierte Plug-ins** sagt, was ein Neustart ändern wird, mit einer
Schaltfläche **Jetzt neu starten** daneben:

- **Neustart nötig**: ein Plug-in, das Sie ein- oder ausgeschaltet haben.
- **Version** *N* **läuft nach einem Neustart**: ein Update, das darauf wartet, die
  laufende Version zu ersetzen.
- **Wird beim Neustart von Editora entfernt**: ein laufendes Plug-in, das Sie entfernt haben.
- **Seit dem Aktivieren geändert: Häkchen setzen, um zu sehen, was es jetzt tut**: siehe
  [Sicherheit](#security). Diese Zeile hat kein „Jetzt neu starten“; kreuzen Sie sie an, um erneut zuzustimmen.

### Die Einstellungsseite

**Einstellungen → Plug-ins** hat drei Teile:

- Den Hinweis, dass Plug-ins mit vollem Zugriff laufen, **Plug-ins aktivieren** und einen Hinweis,
  dass Änderungen nach einem Neustart gelten.
- **Installierte Plug-ins**: **Plug-ins neu laden**, den Plug-in-Ordner und eine Zeile pro
  Plug-in mit Kontrollkästchen, Version, ID, **Entfernen**, einem ausstehenden Neustart und
  einem etwaigen Problem. Ein Plug-in, dessen `plugin.json` sich nicht lesen lässt, wird mit dem
  Grund aufgeführt (und der Zeile und Spalte, an der das Lesen abbrach, wenn bekannt) und kann nicht
  angekreuzt werden; der eigene Text des Parsers wird darunter gezeigt. Eine Sprache oder ein Sprachserver
  des Plug-ins, der nicht verwendet werden konnte (eine Grammatik, die es nicht lesen kann, ein Pfad
  außerhalb seines Ordners, eine Sprache, die ein anderes Plug-in zuerst mitbringt), wird ebenfalls unter seiner
  Zeile genannt, und im Nachrichtenprotokoll; seine anderen Sprachen und Beiträge werden trotzdem
  geladen. Unter einem Plug-in, das Dateien dekoriert, schaltet **Markierungen anzeigen** seine
  Farben, Markierungen und Probleme aus (und wieder ein), ohne das Plug-in
  auszuschalten. Die Zeilen sind ausgegraut, solange **Plug-ins aktivieren** aus ist.
- **Durchsuchen & installieren**: **Plug-ins durchsuchen…**, **Aus Datei installieren…**, die
  **Registry-URL** und **Signierte Registry erforderlich**.

Das Ergebnis eines hier gestarteten Durchsuchens oder Installierens wird unter seinen Schaltflächen gezeigt,
und außerdem in der Statusleiste. Installations- und Registry-Fehler sind Sätze in Ihrer
Sprache, in einem Dialog mit dem Titel **Plug-ins**; ein Plug-in, das nicht startet oder
dessen Hauptklasse fehlt, wird im Nachrichtenprotokoll und in seiner Zeile gemeldet.

## Sicherheit

Plug-ins laufen nicht in einer Sandbox: Ein aktiviertes Plug-in läuft mit demselben Zugriff auf Ihre
Dateien und Ihr System wie Editora selbst. Was Editora prüft, ist, woher ein Plug-in
stammt und dass Sie ihm zugestimmt haben.

- **Signierte Registry.** Die `index.json` der Registry wird gegen einen mit Editora
  mitgelieferten öffentlichen Ed25519-Schlüssel geprüft. **Signierte Registry erforderlich**
  (Einstellungen → Plug-ins, standardmäßig an; **Plug-ins: Signierte Registry erforderlich umschalten**,
  `plugins.toggleRequireSignature`) blockiert das Durchsuchen und Installieren aus einer
  Registry, deren Signatur fehlt oder sich nicht verifizieren lässt. Eine `.zip`, die Sie aus einer Datei
  installieren, wird nicht geprüft. Eine eigene Registry
  (`plugins.setRegistryUrl`) kann nicht mit diesem Schlüssel signiert sein, also heißt ihre Verwendung,
  die Anforderung auszuschalten.
- **Prüfsumme.** Ein aus der Registry heruntergeladenes Plug-in muss zu der SHA-256
  passen, die im Index steht, und muss das Plug-in und die Version sein, die sein Eintrag nennt. Die
  Registry und ihre Downloads sind nur über HTTPS erreichbar. Das Feld **Registry-URL** und
  **Plug-ins: Registry-URL festlegen…** nehmen nur eine `https://`-Adresse an: Alles andere
  wird abgelehnt (das Feld wird rot), und die verwendete Registry bleibt. Eine `.zip`,
  die aus einer Datei installiert wird, hat keine Prüfsumme zum Abgleichen. Das Lesen eines Registry-Index bricht
  nach einer Minute ab und das Lesen eines Downloads nach fünf Minuten, sodass ein Server, der
  hängt, die Installation nicht blockieren kann; ein Archiv über 128 MB wird abgelehnt, und eine
  ausgewählte Datei dieser Größe wird abgelehnt, bevor sie gelesen wird.
- **Gestufte Installation.** Ein Archiv wird in einen Staging-Ordner neben den
  Plug-ins entpackt, und in `plugins/` ändert sich nichts, bis Sie gesehen haben, was es tut,
  und **Aktivieren** gewählt haben. Staging-Ordner, die ein Absturz zurückgelassen hat, werden beim
  Start entfernt. Eine Installation über einen Plug-in-Ordner, der ein Link auf einen Ordner anderswo ist
  (ein Plug-in, das Sie entwickeln), wird abgelehnt.
- **Zustimmung.** Bevor ein Plug-in aktiviert wird, listet ein Dialog auf, was es tun kann. Jedes
  Plug-in hat seinen eigenen Schalter, und ein Plug-in, dessen Fähigkeiten sich nicht
  zeigen lassen, bleibt deaktiviert.
- **Die Zustimmung gehört zum Ordner.** Die ID eines Plug-ins ist der Name seines Ordners. Ein
  Ordner, dessen `plugin.json` eine andere ID deklariert, wird mit einem Fehler aufgeführt („benennen Sie
  den Ordner um in …“) und nie geladen, sodass ein zweiter Ordner nicht unter der
  Zustimmung laufen kann, die dem Plug-in gegeben wurde, dessen ID er kopiert hat.
- **Die Zustimmung gehört zu dem, was Ihnen gezeigt wurde.** `plugins.json` speichert mit jeder Zustimmung einen
  Fingerabdruck der Offenlegung: die Hauptklasse, die Namen der
  JARs, jeden Befehl, jedes Tastenkürzel und jede Sprache und jeden Sprachserver (dessen
  Befehl und Sprachen), aber nicht den Namen oder die Version. Ein Plug-in,
  dessen Offenlegung von dem abweicht, dem Sie zugestimmt haben (ein Update, das Code, einen
  Befehl, ein Tastenkürzel, eine Sprache oder einen Server hinzufügt), wird nicht geladen; seine Zeile sagt **Seit dem Aktivieren
  geändert**, und das Ankreuzen zeigt die neue Offenlegung. Ein Release, das nur seine
  Version ändert, behält Ihre Zustimmung. Einträge von Plug-ins, deren Ordner verschwunden ist, werden
  beim Start verworfen, sodass eine veraltete Zustimmung nicht scharf schalten kann, was später unter diesem
  Namen auftaucht.
- **Agenten.** MCP-Clients können keine Plug-ins einschalten, die Anforderung der signierten Registry
  ändern, die Registry festlegen oder Plug-ins installieren oder entfernen; siehe
  [MCP-Server](/docs/mcp#security).

Eine gültige Signatur sagt Ihnen, wer die Registry veröffentlicht hat. Sie macht ein
Plug-in nicht sicher.

### Was der Zustimmungsdialog zeigt

Der Dialog listet auf:

- ob das Plug-in ausführbaren Code ausführt: seine **Hauptklasse** und **jedes JAR**,
  das es lädt;
- jeden **externen Befehl**, mit seinem Titel, seinen genauen Argumenten (nie
  gekürzt) und dem Ordner, in dem er läuft;
- jedes **Tastenkürzel**, das es belegt, in der Schreibweise Ihrer Tastenbelegung, mit dem Befehl, den es
  ersetzt, oder dem Tastenkürzel, das es entfernt, einschließlich der Tastenkürzel für andere Tastenbelegungen und
  derer, die für jede Tastenbelegung ohne eigene Tastenkürzel gelten. Ein Tastenkürzel, das
  eine Gruppe von Mehrtasten-Kürzeln verdeckt (etwa `C-c C-h`, das `C-c C-h p` verdeckt)
  oder das nie auslösen kann, weil ein kürzeres zuerst ausgeführt wird (etwa
  `C-c C-e`, wenn `C-c` Kopieren ist), sagt das;
- jeden **Sprachserver**, mit seiner genauen Befehlszeile und den Sprachen, die er
  bedient: Ein Server ist ein Programm, das startet, wenn Sie eine Datei seiner Sprachen öffnen;
- jede **Sprache**, mit ihren Endungen, Dateinamen und ihrer Grammatikdatei. Eine Grammatik
  ist Daten, kein Code;
- ob es Snippets oder Dateivorlagen hinzufügt.

Text aus dem Manifest wird maskiert (Zeilenumbrüche, Tabulatoren, Steuer- und
bidirektionale Zeichen werden angezeigt, nicht befolgt), Namen und Titel werden
gekürzt, wenn sie lang sind, die
Liste scrollt in einem Kasten fester Höhe, und **Abbrechen** ist die Standardschaltfläche.

![Der Dialog Word Count 1.2.0 aktivieren?: Dieses Plug-in wird externe Befehle ausführen, mit dem Titel des Befehls und den genauen Argumenten, Tastenkürzel neu zuordnen, C-c w auf den Befehl des Plug-ins statt Ansicht: Verborgene Zeichen umschalten, und Snippets hinzufügen; ein Hinweis, dass Plug-ins mit vollem Zugriff laufen, und Abbrechen, die Standardschaltfläche, und Aktivieren](/screenshots/docs/plugin-consent.png "Der Zustimmungsdialog eines Plug-ins mit einem Befehl, einem Tastenkürzel und Snippets.")

## Was ein Plug-in kann

Ein Plug-in kann:

- **Befehle registrieren** (sie erscheinen in der Palette, mit den ihnen zugewiesenen Tastenkürzeln) und ihnen
  **Tasten zuweisen**.
- **Ein Werkzeugfenster hinzufügen** (links / rechts / unten) mit eigener Oberfläche. Sein Umschalter
  heißt **Werkzeugfenster:**, gefolgt vom Titel des Fensters.
- **Einträge im Rechtsklickmenü des Editors hinzufügen**, in einer eigenen Gruppe des Menüs, und
  **Segmente der Statusleiste**, die sich per Tastatur erreichen lassen und im Tooltip ihr Plug-in
  nennen.
- **Snippets und Dateivorlagen mitbringen**, die mit den eingebauten Sammlungen zusammengeführt werden. Der
  Eintrag eines Plug-ins ersetzt einen mitgelieferten mit demselben Namen oder derselben ID, und Ihr eigener
  ersetzt beide.
- **Externe Werkzeuge ausführen** (Formatierer, Task-Runner) über einen Unterprozess. Was ein
  deklarierter Befehl ausgibt, wird in der Statusleiste und im Nachrichtenprotokoll gezeigt.
- **Eine Sprache mitbringen**: eine TextMate-Grammatik mit ihren Endungen, Kommentarzeichen
  und ihrer Einrückung, und einen Sprachserver dafür, so wie bei
  [Ihren eigenen Sprachen](/docs/languages#languages-of-your-own) und
  [Servern](/docs/lsp#language-servers-of-your-own). Siehe
  [Sprachen und Sprachserver](#languages-and-language-servers).
- **Dateien dekorieren**, während Sie tippen: Wörter als Schlüsselwörter, Typen oder Strings einfärben,
  einen Bereich in einer Designfarbe hinterlegen, Probleme melden (unterstrichen, auf der
  Scrollleiste und unter **Probleme**, mit dem Namen des Plug-ins als Quelle), Notizen
  inline hinzufügen und anklickbare Markierungen in die Randspalte setzen. Sie folgen
  dem Text, während Sie bearbeiten, und werden abseits Ihres Tippens berechnet. Die Farben eines Sprachservers
  gewinnen gegen die eines Plug-ins, wo beide dasselbe Wort einfärben. Ein
  Plug-in, dessen Dekorationen über zehn Sekunden brauchen, wird in der Statusleiste genannt
  und erst wieder gefragt, wenn es fertig ist.

Die Befehle und Werkzeugfenster eines Plug-ins liegen immer in seinem eigenen Namensraum: Ihre IDs
sind `plugin.<id>.<name>`, sodass ein Plug-in weder einen eingebauten Befehl noch den
eines anderen Plug-ins ersetzen kann. Ein ohne Titel registrierter Befehl zeigt den Namen des Plug-ins.
Ein Befehl, Menüeintrag oder Statussegment, der fehlschlägt, wird mit dem Namen des Plug-ins
gemeldet.

Ihre eigenen Tastenbelegungen gewinnen immer gegen die eines Plug-ins. Ein Tastenkürzel, das ein Plug-in
einem anderen Befehl wegnimmt, wird beim Laden des Plug-ins in der Statusleiste genannt.

## Ein Plug-in schreiben

Ein Plug-in ist ein Ordner mit einem Manifest `plugin.json` und optional einem Java-JAR
sowie den Verzeichnissen `snippets/` / `templates/`. Die einfachsten Plug-ins sind rein
**deklarativ** (Befehle, die einen Shell-Befehl ausführen, Tastenbelegungen, Asset-Ordner);
umfangreichere implementieren die Schnittstelle `Plugin` gegen die exportierte
API `com.editora.plugin`.

Die `id` des Manifests muss, falls angegeben, der Name des Ordners sein: ASCII-Buchstaben,
Ziffern, `-`, `_` und `.`, beginnend mit einem Buchstaben oder einer Ziffer, nicht mit einem Punkt endend
und kein Windows-Gerätename wie `con` oder `com1`. Sein `keymap` belegt
Tastenkürzel in jeder Tastenbelegung; `keymaps` gibt die Tastenkürzel nur für eine Tastenbelegung an
(`emacs`, `cua`, `vscode`, `intellij` oder `sublime`), die **anstelle von**
`keymap` verwendet werden, solange diese Tastenbelegung aktiv ist:

```json
{
  "keymap": { "C-M-S-e": "insertStamp" },
  "keymaps": { "emacs": { "C-c C-x s": "insertStamp" } }
}
```

Ein bloßer Befehlsname (`insertStamp`) ist ein eigener Befehl des Plug-ins; eine ID mit Punkten ist
ein eingebauter. Tastenkürzel bedeuten je nach Tastenbelegung Verschiedenes (`C-c` kopiert in CUA, beginnt
aber in Emacs ein Präfix), daher passt eine flache Zuordnung selten zu allen.

### Sprachen und Sprachserver

Ein Plug-in bringt Sprachen mit `"languages"` und Sprachserver mit
`"languageServers"` in seiner `plugin.json` mit, jeder Eintrag so geschrieben wie in
[`languages.json`](/docs/languages#languages-of-your-own) und
[`language-servers.json`](/docs/lsp#language-servers-of-your-own). Es wird kein Code
gebraucht:

```json
{
  "id": "gemtext",
  "name": "Gemtext",
  "version": "1.0.0",
  "languages": [
    {
      "id": "gemtext",
      "name": "Gemtext",
      "grammar": "grammars/gemtext.tmLanguage.json",
      "extensions": ["gmi", "gemini"],
      "indentation": "none"
    }
  ],
  "languageServers": [
    { "id": "gemini-ls", "command": ["bin/gemini-ls", "--stdio"], "languages": ["gemtext"] }
  ]
}
```

- Eine `grammar` ist ein Pfad im Ordner des Plug-ins. Ein absoluter Pfad, ein `..`
  und ein Link, der aus dem Ordner herausführt, werden abgelehnt.
- Der `command` eines Servers ist ein Programm in Ihrem `PATH` (`"zls"`), ein Pfad zu einem
  (`"/usr/bin/zls"`) oder eines, das das Plug-in mitbringt, als Pfad relativ zu seinem Ordner
  (`"bin/gemini-ls"`), der darin bleiben muss.
- Ein Plug-in fügt Sprachen hinzu; es kann die von Editora nicht ersetzen. Seine Sprache darf weder
  die ID oder den Grammatik-Scope einer Sprache von Editora übernehmen noch eine Endung oder einen Dateinamen,
  den Editora einer anderen Sprache gibt, und sein Server darf keine Sprache übernehmen, die einer der
  Server von Editora bedient.
- Ihre eigenen Einträge gewinnen: Eine Sprache, Endung, ein Dateiname oder eine Server-ID von Ihnen
  ersetzt die des Plug-ins. Bringen zwei Plug-ins dieselbe Sprach-ID,
  Endung, denselben Dateinamen oder Server mit, bekommt ihn das erste nach Plug-in-ID, und die Zeile des anderen
  sagt das.
- Ein Grammatik-Scope gehört einer einzigen Sprache: Eine Plug-in-Sprache, deren Grammatik den
  Scope einer Ihrer Sprachen hat oder den eines früheren Plug-ins, wird weggelassen, und
  ihre Zeile sagt das.
- Ältere Editora-Versionen ignorieren diese Felder: Ein solches Plug-in lädt dort ohne seine
  Sprachen. Sie brauchen keine neuere `apiVersion`.

Das [`examples/gemtext-plugin`](https://github.com/adriandeleon/Editora/tree/master/examples/gemtext-plugin) des Repositorys
ist ein Plug-in mit einer Grammatik und sonst nichts.

Das `start` eines Java-Plug-ins läuft im JavaFX-Thread, während sich jedes Fenster öffnet, also
muss es schnell zurückkehren. Editora misst die Zeit: Eines, das 250 ms oder länger braucht, wird im
Nachrichtenprotokoll, in seiner Zeile in den Einstellungen und im Doctor genannt. Wirft `start` eine Ausnahme, wird zurückgenommen, was
es hinzugefügt hatte (Befehle, Tastenkürzel, Werkzeugfenster, Menüeinträge, Statussegmente), und sein `stop` wird
aufgerufen. Aufrufe der Plug-in-API gehören in den JavaFX-Thread: Aus einem anderen Thread wird ein Schreibzugriff
an ihn übergeben, und ein Lesezugriff wirft eine Ausnahme.

`activeEditor()` gibt den Puffer zurück, der beim Aufruf aktiv ist, und bleibt
bei ihm: Ein Formatierer, der in einem Worker-Thread fertig wird, schreibt in die Datei, in der er
begonnen hat, nie in den Tab, der bis dahin vorne liegt. Sobald dieser Tab
geschlossen ist, liest er sich als leer und ignoriert Schreibzugriffe; fragen Sie erneut nach dem aktuellen Tab.
`caretLine()` zählt auch in einem eingeengten Puffer vom Anfang der Datei.

Beginnen Sie mit dem **[Example Plugin](https://github.com/adriandeleon/editora-plugins/tree/main/plugins/example)**,
das jeden Erweiterungspunkt nutzt. Die Kopie im Repository von Editora
([`examples/example-plugin`](https://github.com/adriandeleon/Editora/tree/master/examples/example-plugin))
belegt Ctrl+Alt+Shift+E und Ctrl+Alt+Shift+Y, Tastenkürzel, die in jeder
Tastenbelegung frei sind. Lesen Sie die vollständige Anleitung zum Schreiben von Plug-ins in
[`docs/plugins.md`](https://github.com/adriandeleon/Editora/blob/master/docs/plugins.md).

## Veröffentlichen

Die offizielle Registry ist
[adriandeleon/editora-plugins](https://github.com/adriandeleon/editora-plugins),
eine kuratierte `index.json` sowie der Quellcode jedes Plug-ins und eine herunterladbare `.zip`
(bei der Installation per SHA-256 geprüft). Öffnen Sie dort einen Pull Request, um Ihres hinzuzufügen. `id` und `version` jedes
Eintrags müssen zur `plugin.json` in seinem Archiv passen.

Ein Plug-in der Registry, dessen Funktion in Editora gewandert ist, wird stillgelegt: Eine installierte Kopie
wird beim Start entfernt, und seine ID wird nie wieder aufgeführt, installiert oder geladen.
Bisher stillgelegt:

- das GnuPG-Plug-in (`gpg-tools`), da
  [Verschlüsselte Dateien](/docs/encrypted-files) eingebaut sind; sein gpg-Pfad und der letzte
  Empfänger bleiben erhalten;
- das Markdown-TOC-Plug-in (`markdown-toc`), da **Markdown: Inhaltsverzeichnis
  einfügen/aktualisieren** (`markdown.toc`) eingebaut ist; es hatte nichts zu behalten.

## Fehlerbehebung

### Ein Plug-in tut nichts

Sehen Sie sich zuerst seine Zeile unter **Einstellungen → Plug-ins** an. Ein Plug-in, das nicht geladen wurde,
sagt dort, warum: Seine `plugin.json` ließ sich nicht lesen, seine Hauptklasse wurde nicht
gefunden, es ist beim Start fehlgeschlagen, oder es hat sich seit dem Aktivieren geändert. Eine Zeile, die sagt,
dass ein Neustart etwas ändern wird, bedeutet, dass das Plug-in, das Sie sehen, noch nicht das ist, das
läuft. Der Bereich **Plug-ins** des Doctor (**Ansicht: Doctor**) listet die
Plug-ins auf, die nicht geladen werden oder nicht starten konnten, und ein Plug-in, das nicht startet, wird außerdem
im Nachrichtenprotokoll genannt.

### Ein Tastenkürzel eines Plug-ins tut nichts

Ihre eigenen Tastenbelegungen gewinnen gegen die eines Plug-ins, daher verdeckt eine eigene Belegung auf demselben
Tastenkürzel es. Ein Plug-in kann außerdem Tastenkürzel nur für eine Tastenbelegung angeben (siehe
[Ein Plug-in schreiben](#writing-a-plugin)), die in einer anderen Tastenbelegung nichts tun.
Ein Mehrtasten-Kürzel, dessen erste Taste in Ihrer Tastenbelegung einen Befehl ausführt, löst nie aus:
`C-c C-e` tut nichts in einer Tastenbelegung, in der `C-c` Kopieren ist. Der Zustimmungsdialog
und die Statusleiste sagen das, wenn das Plug-in es belegt. Der Befehl steht in jedem Fall
in der Palette.

### Wenn ein Plug-in den Start verhindert

Starten Sie Editora mit [`--disable-plugins`](/docs/cli#flags), um für diese Sitzung kein Plug-in
zu laden; nichts wird gespeichert, und Einstellungen → Plug-ins sowie der Doctor sagen, dass die Option
aktiv ist. Schalten Sie dann das Plug-in aus oder entfernen Sie es, und starten Sie neu. **Jetzt neu starten** aus
dieser Sitzung startet Editora ohne die Option.

Der Bereich **Plug-ins** des Doctor zeigt, wie viele Plug-ins laufen und wie viele
installiert sind, und hat eine Zeile für jedes Plug-in, das nicht geladen werden konnte, nicht starten konnte
oder langsam gestartet ist, mit einem Link zu Einstellungen → Plug-ins.

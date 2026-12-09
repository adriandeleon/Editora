---
title: Verschlüsselte Dateien
description: "Öffnen, bearbeiten und speichern Sie mit GnuPG verschlüsselte .gpg-, .pgp- und .asc-Dateien als den Text darin, legen Sie fest, wer sie lesen kann, und signieren und prüfen Sie Text, mit Ihrem eigenen gpg."
source: 3922f7f8a88d
---

Editora öffnet mit [GnuPG](https://gnupg.org/) verschlüsselte Dateien als den Text
darin und speichert sie wieder verschlüsselt. Öffnen Sie `notes.md.gpg`, und Sie bearbeiten eine
Markdown-Datei, mit Markdown-Hervorhebung und Vorschau; drücken Sie Speichern, und die Datei
auf der Festplatte ist für dieselben Personen im selben Format verschlüsselt wie zuvor. Der
Klartext wird nie auf die Festplatte geschrieben, und Editora hält ihn von den Orten fern, an die es
sonst den Text einer geöffneten Datei kopieren würde.

Editora verwendet das `gpg`, das Sie auf diesem Rechner installiert haben, mit Ihrem eigenen
Schlüsselbund, Ihren Vertrauenseinstellungen, Smartcards und Ihrem Passphrase-Cache. Es verlangt nie, dass Sie
einen Schlüssel exportieren. Ist GnuPG noch nicht installiert, siehe
[GnuPG installieren](#install-gnupg).

## Eine verschlüsselte Datei öffnen

Eine Datei, deren Name auf `.gpg`, `.pgp` oder `.asc` endet und deren Inhalt eine
verschlüsselte OpenPGP-Nachricht ist, öffnet sich entschlüsselt. Der Name ohne die Verschlüsselungs-Endung
bestimmt die Sprache: `notes.md.gpg` ist Markdown, `config.yaml.asc`
ist YAML, `secrets.gpg` ist Klartext. Editora erkennt verschlüsselte Dateien am
Namen, daher öffnet sich eine verschlüsselte Datei mit einer anderen Endung als gewöhnliche
(binäre) Datei.

Eine `.asc`-Datei, die keine verschlüsselte Nachricht ist, öffnet sich als der Text, der sie ist. Enthält
sie einen öffentlichen OpenPGP-Schlüssel, bietet ein Banner **Schlüssel importieren** an.

Wenn Sie eine verschlüsselte Datei öffnen, fragt GnuPG eventuell nach Ihrer Passphrase (siehe
[Passphrasen](#passphrases)). Editora entschlüsselt im Hintergrund; der Tab zeigt
**Wird entschlüsselt…** mit einer Schaltfläche **Abbrechen**, bis es fertig ist.

### Das Schloss und das Statuselement „Verschlüsselt“

Der Tab einer verschlüsselten Datei trägt ein Schloss, und die Statusleiste zeigt, für wen die Datei
verschlüsselt ist:

| Statuselement | Bedeutung |
| --- | --- |
| **Verschlüsselt · 2** | Für die öffentlichen Schlüssel von zwei Personen verschlüsselt. |
| **Verschlüsselt · Passphrase** | Mit einer Passphrase verschlüsselt. |
| **Verschlüsselt · 2 (nicht gespeichert)** | Sie haben die Empfänger geändert; die Änderung gilt beim Speichern. |
| **Gesperrt** | Der Tab ist gesperrt: Sein Text ist nicht entschlüsselt. |

Klicken Sie auf das Element oder führen Sie **Verschlüsselung: Details anzeigen**
(`crypto.showInfo`) aus, um die Detailkarte **Mit GnuPG verschlüsselt** zu öffnen:

- **Lesbar für**: jede Person, für die die Datei verschlüsselt ist, bei Ihren eigenen Schlüsseln mit
  **Sie** gekennzeichnet und mit **Verifiziert** oder **Nicht verifiziert** gemäß Ihren
  GnuPG-Vertrauenseinstellungen. Eine Person, deren öffentlicher Schlüssel nicht in Ihrem Schlüsselbund ist, ist mit
  **Schlüssel fehlt** gekennzeichnet; eine Passphrase-Datei zeigt **Alle mit der
  Passphrase**.
- **Datei**, **Format** (**Binär (.gpg)** oder **ASCII-Armor (.asc)**) und
  **Signatur**, wenn die Datei signiert ist.
- **Absturzwiederherstellung**: **Aus bei verschlüsselten Dateien** (siehe
  [Was Editora fernhält](#what-editora-keeps-out-of-an-encrypted-file)).

Die Karte hat die Schaltflächen **Empfänger ändern…**, **Verschlüsselung entfernen…** und **Datei sperren**.

![release.md.gpg als Markdown geöffnet, mit einem Schloss auf dem Tab und Verschlüsselt · 2 in der Statusleiste, dazu die Karte Mit GnuPG verschlüsselt: Lesbar für Ada, gekennzeichnet mit Sie und Verifiziert, und Sam, Verifiziert; Format Binär (.gpg); Absturzwiederherstellung Aus bei verschlüsselten Dateien; und die Schaltflächen Empfänger ändern…, Verschlüsselung entfernen… und Datei sperren](/screenshots/docs/encrypted-details.png "Eine verschlüsselte Markdown-Datei und ihre Detailkarte.")

### Gesperrte Tabs

Ein Tab, dessen Datei nicht entschlüsselt ist, ist *gesperrt*: Er zeigt, was passiert ist, und den
nächsten Schritt statt der Bytes der Datei.

| Der Tab sagt | Warum | Schaltfläche |
| --- | --- | --- |
| *Sie haben die Passphrase-Abfrage abgebrochen.* | Sie haben die Abfrage von GnuPG geschlossen. | **Entschlüsseln** |
| *Diese Passphrase hat die Datei nicht geöffnet.* | Falsche Passphrase. | **Erneut versuchen** |
| *Keiner Ihrer Schlüssel kann diese Datei öffnen.* | Die Datei ist für keinen geheimen Schlüssel auf diesem Rechner verschlüsselt. | (keine) |
| *GnuPG kann hier nicht nach Ihrer Passphrase fragen.* | gpg-agent hat keine Abfrage, die es zeigen kann. | **Entschlüsseln** (Editora fragt) |
| *GnuPG ist nicht installiert* | Editora findet `gpg` nicht. Der Tab sagt, wie Sie es auf Ihrem System installieren. | **Doctor öffnen**, **gpg-Pfad festlegen…** |
| *Die entschlüsselte Datei ist kein Text.* | Ein verschlüsseltes Bild, Archiv oder eine andere Binärdatei. | **In Datei entschlüsseln…** |
| *Diese Datei ist zu groß, um im Editor entschlüsselt zu werden.* | Größer als 8 MB. | **In Datei entschlüsseln…** |
| *GnuPG konnte die Datei nicht entschlüsseln.* | Alles andere; **Details** zeigt die eigene Meldung von GnuPG. | **Erneut versuchen** |

Ein gesperrter Tab hat meist auch **Verschlüsselten Text zeigen**: Eine Datei mit ASCII-Armor zeigt
ihr Armor im Tab, eine binäre öffnet sich in einer Hex-Ansicht.

**Wiederhergestellte Tabs bleiben gesperrt.** Tabs, die aus Ihrer letzten Sitzung wiederhergestellt werden, sind gesperrt,
bis Sie sie entschlüsseln, damit der Start nie eine ganze Reihe
von Passphrasen abfragt. Ein solcher Tab sagt *Mit Eingabe entschlüsseln. Beim Schließen des Tabs
bleibt nichts zurück.* Drücken Sie Enter oder klicken Sie auf **Entschlüsseln**.

**Verschlüsselung: Datei sperren** (`crypto.lockFile`), auch im Rechtsklickmenü des Tabs
und auf der Detailkarte, legt eine geöffnete verschlüsselte Datei weg: Ihr Text verlässt den
Speicher, bis Sie sie erneut entschlüsseln. Speichern Sie die Datei vorher; Editora sperrt keine
Datei mit ungespeicherten Änderungen.

Ändert sich eine geöffnete verschlüsselte Datei auf der Festplatte, lädt Editora sie wie üblich neu
und entschlüsselt den neuen Inhalt.

![Ein gesperrter Tab für vendor.yaml.gpg: ein Schloss, vendor.yaml.gpg ist gesperrt, Verschlüsselt für Release Team, Keiner Ihrer Schlüssel kann diese Datei öffnen, eine Schaltfläche Verschlüsselten Text zeigen und ein Link Details; die Statusleiste zeigt Gesperrt](/screenshots/docs/encrypted-locked.png "Eine Datei, die für jemand anderen verschlüsselt ist, bleibt gesperrt.")

## Eine Datei verschlüsseln

**Verschlüsselung: Datei verschlüsseln…** (`crypto.encryptFile`) verschlüsselt die aktive Datei.
Der Befehl steht unter **Werkzeuge ▸ Verschlüsselung** und als
**Verschlüsseln…** im Rechtsklickmenü eines Tabs und im Rechtsklickmenü einer Datei im
Projektbaum. Er öffnet die [Empfängerauswahl](#the-recipient-picker)
und schreibt dann die verschlüsselte Datei neben das Original: Aus `notes.md` wird
`notes.md.gpg` oder `notes.md.asc`, wenn Sie das Format **ASCII-Armor (.asc)**
wählen. Der Tab wechselt zur verschlüsselten Datei.

Das unverschlüsselte Original bleibt auf der Festplatte, bis Sie entscheiden. Ein Banner weist darauf hin und bietet
**Original in den Papierkorb** oder **Behalten** an; verfolgt Git das Original, ergänzt das
Banner, dass Git auch dessen frühere Versionen hat. Enthält der
[Lokale Verlauf](/docs/local-history) unverschlüsselte Kopien des
Originals, nennt das Banner ihre Zahl und bietet **Verlauf löschen…** an, das
nachfragt, bevor es sie löscht.

**Speichern unter** mit einem Namen, der auf `.gpg` oder `.asc` endet, verschlüsselt ebenfalls: Editora öffnet
vor dem Schreiben die Auswahl. Ein unbenannter Tab wird auf diese Weise verschlüsselt.

## Die Empfängerauswahl

Die Auswahl legt fest, wer die Datei öffnen kann. Sie hat zwei Modi, **Öffentliche Schlüssel**
und **Passphrase**.

**Öffentliche Schlüssel** listet die Schlüssel in Ihrem GnuPG-Schlüsselbund auf: zuerst Ihre eigenen Schlüssel, dann
die Personen, für die Sie zuletzt verschlüsselt haben, dann alle anderen nach Name. Tippen Sie, um
nach Name, E-Mail oder Schlüssel-ID zu suchen, bewegen Sie sich mit ↑ und ↓, wählen Sie mit Space aus, übernehmen Sie
mit Enter und brechen Sie mit Esc ab. Sie können mehrere Personen auf einmal wählen; jede
kann die Datei mit ihrem eigenen geheimen Schlüssel öffnen.

![Die Auswahl README.md verschlüsseln im Modus Öffentliche Schlüssel: Ada Lovelace und Sam Rivera angehakt und als Chips angezeigt, Release Team nicht angehakt, ein Schlüssel nur zum Signieren ausgegraut ganz unten, ein Menü Format und eine Schaltfläche Für 2 Personen verschlüsseln](/screenshots/docs/encrypt-recipients.png "Die Empfängerauswahl mit zwei gewählten Personen; ein Schlüssel, der nur signieren kann, steht zuletzt.")

- **Ihr eigener Schlüssel ist standardmäßig dabei**, damit Sie die Datei wieder öffnen können.
  Schalten Sie das unter [Einstellungen ▸ Verschlüsselung](#settings) aus (**Meinen Schlüssel immer
  einschließen**). Lassen Sie Ihren Schlüssel weg, warnt die Auswahl *Sie selbst werden diese Datei
  nicht öffnen können.*, und ihre Schaltfläche lautet **Ohne meinen Schlüssel verschlüsseln**.
- **Schlüssel, die Sie nicht verifiziert haben**, sind mit **Nicht verifiziert** gekennzeichnet. Wählen Sie
  einen davon, zeigt die Auswahl seinen vollständigen Fingerabdruck und bittet Sie, ihn mit
  seinem Besitzer zu vergleichen, bevor Sie Geheimnisse teilen.
- **Schlüssel, die nicht verschlüsseln können**, stehen zuletzt, mit dem Grund: **Abgelaufen**,
  **Widerrufen**, **Deaktiviert**, **Ungültig** oder **Nur Signieren**.
- **Öffentlichen Schlüssel importieren…** fügt einen Schlüssel aus einer Datei hinzu, ohne die Auswahl zu verlassen.

Gibt es gar keine Schlüssel, sagt die Auswahl das und bietet **Stattdessen Passphrase
verwenden** und **Öffentlichen Schlüssel importieren…** an.

**Passphrase** verschlüsselt mit einer Passphrase statt mit Schlüsseln (symmetrische
Verschlüsselung): Wer die Passphrase kennt, kann die Datei öffnen. Geben Sie sie zweimal ein.
Editora behält die Passphrase im Speicher, solange die Datei offen ist, damit das Speichern
nicht erneut fragt, und vergisst sie, wenn Sie den Tab schließen.

Wenn Sie eine Datei verschlüsseln, bietet die Auswahl außerdem das **Format** an: **Binär
(.gpg)** oder **ASCII-Armor (.asc)**, die Textform, die Sie in eine E-Mail einfügen können.

### Ordnervorgaben: .gpg-id

Ein Ordner kann seine Standardempfänger in einer `.gpg-id`-Datei nennen: eine Schlüssel-ID oder ein
Fingerabdruck pro Zeile, das Format, das der Passwortmanager [`pass`](https://www.passwordstore.org/)
verwendet. Wenn Sie eine noch nicht verschlüsselte Datei verschlüsseln,
beginnt die Auswahl mit den Personen aus der nächstgelegenen `.gpg-id` im Ordner der Datei
oder darüber (plus Ihrem eigenen Schlüssel). So verschlüsselt ein in Editora geöffneter Passwortspeicher
neue Einträge für dieselben Personen, für die `pass` es tun würde.

Bei einer Datei auf diesem Computer hat die Auswahl ein Kontrollkästchen **Diese Empfänger für neue
Dateien in *Ordner*/ verwenden**, das die `.gpg-id` des Ordners schreibt.

### Ändern, wer eine Datei lesen kann

**Verschlüsselung: Empfänger ändern…** (`crypto.changeRecipients`) öffnet die Auswahl
für die aktive verschlüsselte Datei, ausgehend von ihren aktuellen Empfängern. Die Änderung
gilt beim nächsten Speichern (die Schaltfläche der Auswahl lautet **Beim Speichern anwenden**,
und das Statuselement zeigt *(nicht gespeichert)*). **Datei verschlüsseln…** auf einer bereits
verschlüsselten Datei bewirkt dasselbe.

## Eine verschlüsselte Datei speichern

**Speichern verschlüsselt die Datei neu** für ihre Empfänger, in ihrem Format (binär oder
ASCII-Armor), bevor irgendetwas die Festplatte erreicht: Die Sicherungs- und Speicherschutzschritte von Editora
sehen immer nur die verschlüsselten Bytes.

**Ein Speichern, das nicht verschlüsselt werden kann, schreibt nichts.** Der Tab zeigt ein Banner, das
mit *Nicht gespeichert.* beginnt und den Grund nennt, zum Beispiel:

- *Der öffentliche Schlüssel von … ist nicht in Ihrem Schlüsselbund, daher kann die Datei nicht
  für sie verschlüsselt werden. Importieren Sie den Schlüssel oder ändern Sie die Empfänger.*
- *Diese Datei öffnet sich mit einer Passphrase, die Editora nicht kennt. Legen Sie eine
  mit „Empfänger ändern“ fest.*
- *Der Schlüssel eines Empfängers kann nicht verschlüsseln: Er ist abgelaufen, widerrufen oder
  nur zum Signieren.*
- *GnuPG ist nicht installiert, daher konnte die Datei nicht verschlüsselt werden.*

Ihre Änderungen bleiben im Tab; beheben Sie die Ursache und speichern Sie erneut.

**Speichern unter mit einem unverschlüsselten Namen fragt zuerst.** Den Text einer verschlüsselten Datei unter einem
Namen ohne `.gpg`, `.pgp` oder `.asc` zu speichern zeigt *Ohne Verschlüsselung speichern?*: Die neue
Datei ist Klartext, den jeder lesen kann, der den Ordner lesen kann. Klicken Sie auf **Ohne
Verschlüsselung speichern**, um fortzufahren; das verschlüsselte Original bleibt unverändert. Speichern
unter mit einem anderen `.gpg`- oder `.asc`-Namen hält die Datei verschlüsselt, in dem Format, das der
neue Name angibt.

**Verschlüsselung: Verschlüsselung entfernen…** (`crypto.removeEncryption`) tut dasselbe
absichtlich: Nach einer Rückfrage speichert es den Text als unverschlüsselte Datei daneben
(`notes.md.gpg` → `notes.md`), und der Tab wird zu dieser Datei.

## Verschlüsselungsbefehle

Alle diese Befehle stehen unter **Werkzeuge ▸ Verschlüsselung** und in der Befehlspalette. Der einfache UI-Modus
hat kein Menü Werkzeuge, dort finden Sie sie also in der Palette.

| Aktion | Befehl |
| --- | --- |
| Die aktive Datei verschlüsseln | `crypto.encryptFile` |
| Ändern, für wen die aktive Datei verschlüsselt ist | `crypto.changeRecipients` |
| Die aktive verschlüsselte Datei als Klartext speichern | `crypto.removeEncryption` |
| Die aktive verschlüsselte Datei sperren | `crypto.lockFile` |
| Die Detailkarte der Verschlüsselung zeigen | `crypto.showInfo` |
| Den ausgewählten Text verschlüsseln | `crypto.encryptSelection` |
| Die Nachricht mit ASCII-Armor am Cursor entschlüsseln | `crypto.decryptBlock` |
| Den entschlüsselten Inhalt in eine Datei schreiben | `crypto.decryptToFile` |
| Den aktiven Text klarsignieren | `crypto.clearSign` |
| Eine separate Signatur für die aktive Datei schreiben | `crypto.signDetached` |
| Eine Signatur prüfen | `crypto.verifySignature` |
| Öffentliche Schlüssel in Ihren Schlüsselbund importieren | `crypto.importPublicKey` |
| Die gesperrte Datei im aktiven Tab entschlüsseln (ihre Schaltfläche **Entschlüsseln** oder **Erneut versuchen**) | `crypto.decryptLocked` |
| Eine laufende Entschlüsselung stoppen | `crypto.cancelDecrypt` |
| Das unverschlüsselte Original, das das Banner des Tabs nennt, in den Papierkorb verschieben | `crypto.trashOriginal` |
| Das Programm `gpg` festlegen | `crypto.setGpgPath` |
| Eine Verschlüsselungseinstellung aus der Palette ändern | `crypto.changeSetting` |

Keiner hat eine Standardtaste; legen Sie eine unter [Tastaturbelegung & Tastenkürzel](/docs/keymaps/) fest.

### Ein Teil eines Texts

**Verschlüsselung: Auswahl verschlüsseln…** (`crypto.encryptSelection`) ersetzt den
ausgewählten Text durch eine Nachricht mit ASCII-Armor für die Personen, die Sie wählen, zum
Beispiel ein Geheimnis in einer sonst unverschlüsselten Notiz oder E-Mail. Ändert sich der Text,
während GnuPG arbeitet, wird nichts ersetzt.

**Verschlüsselung: Block an der Einfügemarke entschlüsseln** (`crypto.decryptBlock`) entschlüsselt die
Nachricht mit ASCII-Armor (`-----BEGIN PGP MESSAGE-----` … `-----END PGP MESSAGE-----`),
in der der Cursor steht, und zeigt ihren Text in einer schreibgeschützten Karte **Entschlüsselte Nachricht**
mit **Kopieren**, **Block durch Text ersetzen** und **Schließen** (`crypto.copyPeeked`,
`crypto.replacePeeked`). Das Ersetzen in einer
verschlüsselten Datei ist sicher: Beim Speichern wird die ganze Datei wieder verschlüsselt. Das Ersetzen in einer
unverschlüsselten Datei legt das Geheimnis als Klartext in diese Datei, und die Karte weist darauf hin.

**Verschlüsselung: In Datei entschlüsseln…** (`crypto.decryptToFile`) schreibt den entschlüsselten
Inhalt einer verschlüsselten Datei in eine Datei Ihrer Wahl, für Inhalte, die kein Text oder
zu groß zum Bearbeiten sind. Es funktioniert auch in einem gesperrten Tab.

### Schlüssel

**Verschlüsselung: Öffentlichen Schlüssel importieren…** (`crypto.importPublicKey`) fügt die öffentlichen
Schlüssel aus einer Datei Ihrer Wahl oder aus der geöffneten `.asc`-Datei Ihrem GnuPG-Schlüsselbund hinzu
und sagt, wie viele neu waren. Ein geöffneter öffentlicher `.asc`-Schlüssel bietet außerdem **Schlüssel
importieren** in einem Banner an.

### Signaturen

Das Signieren verwendet Ihren geheimen Schlüssel, daher fragt GnuPG eventuell nach dessen Passphrase.

- **Verschlüsselung: Text klarsignieren** (`crypto.clearSign`) umschließt den aktiven Text mit
  einer Klartextsignatur (`-----BEGIN PGP SIGNED MESSAGE-----`): Der Text bleibt
  lesbar, und jeder mit Ihrem öffentlichen Schlüssel kann prüfen, dass er sich nicht verändert hat.
- **Verschlüsselung: Datei signieren (separat)** (`crypto.signDetached`) schreibt
  `file.asc` neben die gespeicherte Datei, eine separate Signatur, die andere prüfen können. Speichern Sie
  die Datei vorher, damit die Signatur zum Inhalt auf der Festplatte passt.
- **Verschlüsselung: Signatur prüfen** (`crypto.verifySignature`) prüft einen
  klarsignierten Text, die aktive Datei gegen die `.asc` oder `.sig` daneben
  oder, in einer geöffneten Signaturdatei, die Datei, die sie signiert. Das Ergebnis nennt den Unterzeichner
  und sagt, ob die Signatur gültig ist, ob sein Schlüssel verifiziert ist und
  ob die Signatur oder der Schlüssel abgelaufen ist oder widerrufen wurde. Eine *Ungültige Signatur*
  bedeutet, dass der Text nach dem Signieren geändert wurde.

## Passphrasen

Standardmäßig **fragt GnuPG nach Passphrasen**, mit der eigenen Abfrage von gpg-agent (seinem
*pinentry*), und der Passphrase-Cache von GnuPG funktioniert wie in einem Terminal.
Editora sieht die Passphrase nie.

**Editora fragt** in seiner eigenen Abfrage und gibt die Passphrase direkt an GnuPG weiter,
ohne sie zu behalten, wenn:

- gpg-agent hier keine Abfrage zeigen kann, weil sein pinentry ein Terminal braucht oder
  es keines gibt. Die Abfrage weist darauf hin.
- die Datei nur mit einer Passphrase verschlüsselt ist. Editora behält diese Passphrase
  im Speicher, solange der Tab offen ist, damit das Speichern nicht erneut fragt, und vergisst sie,
  wenn Sie den Tab schließen.
- Sie **Editora** als **Passphrase-Abfrage** unter
  [Einstellungen ▸ Verschlüsselung](#settings) wählen.

Um statt eines Terminal-pinentry den eigenen Dialog von GnuPG zu verwenden, installieren Sie ein grafisches
pinentry (`pinentry-mac`, `pinentry-gnome3` oder `pinentry-qt`) und setzen
`pinentry-program` in `~/.gnupg/gpg-agent.conf`. Die Zeile **Passphrase-Abfrage** in Doctor
zeigt, welches gpg-agent verwendet.

![Die Passphrase-Abfrage von Editora über dem Tab von wifi.txt.gpg, einer nur mit Passphrase verschlüsselten Datei: Geben Sie die Passphrase für wifi.txt.gpg ein, ein Passphrase-Feld und die Schaltflächen Abbrechen und Entschlüsseln](/screenshots/docs/encrypted-passphrase.png "Eine Datei nur mit Passphrase: Editora fragt selbst nach der Passphrase.")

## Was Editora von einer verschlüsselten Datei fernhält

Solange eine verschlüsselte Datei geöffnet ist, behandelt Editora ihren Text als vertraulich und hält
ihn von allem fern, was es sonst anderswohin schreiben oder senden würde:

- **Keine Absturzwiederherstellung.** Editora behält keine Wiederherstellungskopie der ungespeicherten
  Änderungen einer verschlüsselten Datei, sie gehen also verloren, wenn Editora abstürzt. Speichern Sie oft oder schalten Sie
  das automatische Speichern ein. (Eine Kopie, die vor dem Verschlüsseln der Datei angelegt wurde, wird gelöscht.)
- **Kein lokaler Verlauf.** Für verschlüsselte Dateien wird nichts aufgezeichnet. Eine `.asc`-Datei,
  die keine verschlüsselte Nachricht ist, etwa ein öffentlicher Schlüssel oder eine Signatur,
  wird wie jede andere Textdatei aufgezeichnet.
- **Lesezeichen und Haltepunkte** behalten nur Zeilennummern, nicht den Text der Zeile.
- **Keine persönlichen Notizen**: Eine Notiz speichert eine unverschlüsselte Kopie des Texts, auf den sie
  sich bezieht.
- **Keine Sprachserver**, außer Sie schalten **Sprachserver dürfen verschlüsselte Dateien
  lesen** unter Einstellungen ▸ Verschlüsselung ein. Ein Sprachserver bekommt den ganzen
  entschlüsselten Text und behält ihn eventuell in seinen eigenen Caches oder Logs.
- **Keine Agenten, MCP-Clients oder KI-Aktionen**: Der eingebettete Agent und MCP-Clients
  können die Datei nicht lesen, und KI-Aktionen senden ihren Text nirgendwohin.
- **Keine HTML-Live-Vorschau**: Eine verschlüsselte Seite hat keinen Globus, der entschlüsselte Text
  erreicht nie den Vorschauserver, und `.gpg`-, `.asc`- und `.pgp`-Dateien werden
  nie ausgeliefert, da jedes Skript, das eine Seite in der Vorschau ausführt, sie lesen könnte. Das
  gilt auch für eine Datei, die Sie verschlüsseln, während die Vorschau läuft: Nach **Datei verschlüsseln…**
  liefert die alte Adresse nur die unverschlüsselte Datei aus, die auf der Festplatte geblieben ist, falls Sie sie behalten haben,
  nie Ihre Änderungen (siehe [HTML-Live-Vorschau](/docs/html-live-preview#encrypted-files)).
- **Keine Git-Änderungsbalken und kein Blame**, keine Diagrammvorschauen (sie rendern über
  temporäre Dateien; Mermaid-Blöcke in einer verschlüsselten Markdown-Datei erscheinen als Code),
  und „In Dateien ersetzen“ schreibt verschlüsselte Dateien, die nicht geöffnet sind, nicht um.
- **Exportieren, Drucken und externe Werkzeuge fragen zuerst**, einmal pro Tab: Exportieren oder
  Drucken schreibt den Text unverschlüsselt, und ein externes Werkzeug erhält den entschlüsselten
  Text.

Verschlüsselte Dateien auf einem [Remote-Host](/docs/remote/), in einem Container oder in WSL werden
als verschlüsselte Bytes gelesen und geschrieben; entschlüsselt werden sie auf Ihrem Computer, wo
Ihre Schlüssel sind.

## Einstellungen

**Einstellungen ▸ Verschlüsselung**:

| Einstellung | Was sie tut |
| --- | --- |
| **gpg-Pfad** | Leer lassen, um `gpg` im PATH und in den üblichen Installationsordnern (GPG Suite, Gpg4win, Git for Windows) zu finden. Die Seite zeigt, welches `gpg` gefunden wurde. |
| **Meinen Schlüssel immer einschließen** | Standardmäßig an: Eine Datei, die Sie für andere verschlüsseln, ist auch für Sie verschlüsselt. |
| **Passphrase-Abfrage** | **GnuPG (gpg-agent)** (Standard) oder **Editora**. Editora fragt immer bei Dateien nur mit Passphrase und immer dann, wenn GnuPG seine eigene Abfrage nicht zeigen kann. |
| **Sprachserver dürfen verschlüsselte Dateien lesen** | Standardmäßig aus. |

## Doctor

**Ansicht: Doctor** hat einen Abschnitt **Verschlüsselung** mit zwei Zeilen:

- **GnuPG**: das `gpg`, das Editora verwendet, und seine Version, oder *Nicht installiert. Nur
  verschlüsselte Dateien benötigen es.*
- **Passphrase-Abfrage**: das pinentry, das gpg-agent verwendet. Eine Warnung bedeutet, dass GnuPG
  seine Abfrage nicht in Editora zeigen kann (ein Terminal-pinentry oder keines), daher fragt
  stattdessen Editora; sie sagt, wie Sie ein grafisches installieren. Ist in den Einstellungen **Editora**
  gewählt, sagt die Zeile *Editora fragt (Einstellungen)*.

## GnuPG installieren

GnuPG wird nur für verschlüsselte Dateien gebraucht. Installieren Sie es und öffnen Sie dann die Datei erneut (oder
klicken Sie auf **Entschlüsseln**); findet Editora es immer noch nicht, setzen Sie den **gpg-Pfad** unter
Einstellungen ▸ Verschlüsselung.

- **macOS**: `brew install gnupg` mit [Homebrew](https://brew.sh/) oder installieren Sie
  [GPG Suite](https://gpgtools.org/), das einen grafischen Passphrase-Dialog
  mitbringt. Das GnuPG von Homebrew kommt meist mit einem Terminal-pinentry, daher fragt Editora
  selbst nach Passphrasen; für den eigenen Dialog von GnuPG führen Sie
  `brew install pinentry-mac` aus und setzen es als `pinentry-program` in `~/.gnupg/gpg-agent.conf`.
- **Linux**: Installieren Sie das Paket `gnupg`: `sudo apt install gnupg` unter Debian
  und Ubuntu, `sudo dnf install gnupg2` unter Fedora. Die meisten Desktops haben es bereits,
  mit einem grafischen pinentry.
- **Windows**: Installieren Sie [Gpg4win](https://www.gpg4win.org/). Editora findet außerdem
  das `gpg`, das mit Git for Windows kommt.

Haben Sie noch keinen Schlüssel, erstellen Sie einen mit `gpg --full-generate-key` (oder
Kleopatra unter Windows, GPG Keychain unter macOS), oder verschlüsseln Sie stattdessen mit einer
Passphrase.

## Das GnuPG-Plug-in

Die Verschlüsselung ist Teil von Editora, kein Plug-in. Das Plug-in `gpg-tools` aus der Registry
ist ausgemustert: siehe [ausgemusterte Plug-ins](/docs/plugins#publishing).

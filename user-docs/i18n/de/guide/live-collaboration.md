---
title: Live Collab
description: "Bearbeiten Sie dasselbe Projekt in Echtzeit mit anderen, jede Person in ihrem eigenen Editora, mit ihren Cursorn, Namen und Sprachfunktionen – ohne Konto und ohne einen Server von uns."
source: f4feeb5c2ce2
---

Mit Live Collab können mehrere Personen dieselben Dateien gleichzeitig bearbeiten, jede
in ihrer eigenen Kopie von Editora auf ihrem eigenen Computer. Alle sehen die Cursor
und Auswahlen der anderen in deren Farbe, mit deren Namen, und was jemand gerade getippt hat,
bleibt einen Moment lang getönt.

Eine Person ist **Gastgeber**: Ihr Projekt und ihre Dateien sind die, die bearbeitet werden,
gespeichert auf ihrer Festplatte. Die anderen **treten bei**, mit einem Einladungslink und einem SSH-Schlüssel.
Es gibt kein Editora-Konto und keinen Editora-Server: Die Gäste verbinden sich direkt mit dem
Gastgeber oder über einen SSH-Host, bei dem Sie sich alle anmelden können, und die Verbindung
ist durchgehend verschlüsselt.

| Aktion | Befehl |
| --- | --- |
| Das Projekt dieses Fensters teilen | `collab.shareProject` |
| Das Projekt über einen SSH-Host teilen | `collab.shareProjectSsh` |
| Nur die aktive Datei teilen | `collab.share` |
| Eine neue Einladung kopieren | `collab.copyInvite` |
| Beitreten | `collab.join` |
| Das Teilen beenden oder die Sitzung verlassen | `collab.stop` |
| Das Werkzeugfenster Live Collab | `tool.collaboration` |

## Gastgeben

Öffnen Sie das Projekt und führen Sie **Live Collab: Projekt teilen** aus. Editora beginnt
zu lauschen und kopiert einen Einladungslink in die Zwischenablage; schicken Sie ihn einem Gast.
Jeder Link gilt für eine Person, einmal, zehn Minuten lang: **Einladung kopieren**
erzeugt einen weiteren.

Wenn ein Gast ankommt, fragt Editora Sie, ob Sie ihn hereinlassen: als
**Bearbeiter**, als **Zuschauer**, der nur zuschaut, oder gar nicht. Es zeigt den Namen,
den er angegeben hat, und den Fingerabdruck seines SSH-Schlüssels und kann sich den Schlüssel merken, sodass dieselbe
Person das nächste Mal ohne Nachfrage hereinkommt. Ein Gast wartet drei Minuten auf Ihre
Antwort; danach schließt sich die Frage, und eine späte Antwort lässt niemanden herein. Ein
Name mit Zeilenumbrüchen oder anderen Steuerzeichen wird bereinigt, und einer mit dem
`·` aus dem Namen eines KI-Agenten verliert es, sodass sich kein Gast als Agent einer anderen Person ausgeben kann.

Die Gäste erreichen Ihren Computer über die Adresse in der Einladung: im selben
Netzwerk, über ein VPN oder Tailscale oder über einen SSH-Host (unten). Editora wählt
die lokale Adresse des Netzwerks, über das Ihr Computer das Internet erreicht,
und übergeht dabei Container- und VM-Bridges (`docker0`, `virbr0`,
`vboxnet0`…); Einstellungen → Live Collab legt eine andere fest, ebenso den Port.

### Was Gäste sehen können

Gäste durchsuchen die Ordner Ihres Projekts im Werkzeugfenster Live Collab und öffnen
Dateien von dort. Sie sehen nie:

- was Git ignoriert (Ihre `.gitignore`-Dateien, auch verschachtelte, und
  `node_modules`),
- `.git`, `.env`- und `.env.*`-Dateien, die Ordner `.ssh` und `.gnupg`,
- Schlüssel, Zugangsdaten und verschlüsselte Dateien,
- Links und nichts außerhalb des Projekts, in keiner Schreibweise (eine andere
  Groß-/Kleinschreibung erreicht unter macOS und Windows dieselbe Datei und wird wie die Datei
  auf der Festplatte geprüft).

Eine Datei, die ein Gast öffnet, öffnet sich auf Ihrer Seite als Hintergrund-Tab, der sich wieder schließt,
wenn kein Gast die Datei mehr offen hat (oder Sie das Teilen beenden), es sei denn, Sie haben
sie angesehen oder sie hat ungespeicherte Änderungen. Ein Gast kann bis zu 64 Dateien gleichzeitig
offen haben. Das Speichern liegt bei Ihnen:
**Speichern** im Tab eines Gastes bittet Sie zu speichern, mit Ihren Einstellungen (Kodierung, Zeilen-
enden, Formatieren beim Speichern), und der Tab des Gastes zeigt, wenn Ihre Kopie ungespeicherte
Änderungen hat. Schließen Sie den Tab einer Datei auf Ihrer Seite, enden die Kopien der Gäste von dieser Datei.

Ein Gast kann keine Datei speichern, die beim Speichern Code auf Ihrem Computer ausführt:
Build-Skripte und Wrapper (`build.gradle`, `settings.gradle`, `pom.xml`,
`package.json`, `Cargo.toml`, `build.rs`, `Makefile`, `*.sbt`…) und die Dateien in
`.editora/`, `.vscode/` und `.mvn/`. Bearbeiter können sie trotzdem ändern; die Änderungen
bleiben in Ihrer ungespeicherten Kopie, die Statusleiste sagt Ihnen, wer gefragt hat, und Sie prüfen
sie und speichern selbst.

### Über einen SSH-Host

Wenn Ihre Gäste Ihren Computer nicht erreichen können, führen Sie **Live Collab: Projekt über SSH-Host
teilen…** aus und geben Sie einen SSH-Host an, bei dem Sie und die Gäste sich alle anmelden können:
`host`, `user@host:port` oder einen `Host` aus Ihrer `~/.ssh/config`. Editora meldet sich
so an, wie es das für [Remote-Dateien](/docs/remote) tut, und leitet einen Port auf diesem Host an
Ihre Sitzung weiter; die Einladung nennt den Host. Jeder Gast meldet sich dort mit seinem
eigenen Konto an.

Auf diesem Rechner wird nichts installiert, und kein Port wird zum Netzwerk hin geöffnet. Der
SSH-Host sieht nur verschlüsselten Verkehr und kann sich nicht als Sie ausgeben: Die Einladung
pinnt das Zertifikat Ihrer Sitzung. Er muss TCP-Weiterleitung erlauben, wie es OpenSSH
standardmäßig tut. Bricht Ihre SSH-Verbindung ab, meldet sich Editora erneut an und behält
denselben Port, sodass bereits verschickte Einladungen weiter funktionieren.

## Beitreten

Kopieren Sie den Einladungslink, führen Sie **Live Collab: Beitreten** aus und prüfen Sie den Link, Ihren
Namen und den SSH-Schlüssel, mit dem Sie beweisen, wer Sie sind (aus Ihrem SSH-Agenten oder `~/.ssh`).
Sobald der Gastgeber Sie hereinlässt, zeigt das Werkzeugfenster Live Collab die Dateien des Projekts;
öffnen Sie sie von dort (`Enter`, ein Doppelklick oder Kontextmenü ▸ Öffnen).

Ihre Tabs sind Kopien: Die Dateien bleiben auf dem Computer des Gastgebers. Vervollständigung, Hover,
Gehe zur Definition, Verweise, die Gliederung, Faltung, semantische Hervorhebung, Inlay-Hinweise
und die Probleme kommen alle vom Sprachserver des **Gastgebers**, als wäre das
Projekt Ihres. Was Dateien ändern würde, die der Gastgeber Ihnen nicht gezeigt hat –
Umbenennen, Schnellkorrekturen, Formatieren –, wird Gästen nicht angeboten. Gehe zur Definition
in eine Bibliothek öffnet deren Quelltext schreibgeschützt: nur eine Quelldatei in einem
Abhängigkeits- oder Toolchain-Ordner (`node_modules`, `~/.m2`, `~/.gradle`,
`~/.cargo`, `site-packages`…), nie eine Datei, die Ihre Freigabe verbirgt, und keine Datei mit Zugangsdaten
wie `gradle.properties` oder `settings.xml`.

Bricht Ihre Verbindung ab, verbindet sich Editora zwei Minuten lang neu und holt
jede Datei zurück, die Sie offen hatten, ohne dass etwas verloren geht.

## Wer ist wo

Das Werkzeugfenster Live Collab listet alle in der Sitzung auf, die Datei, in der jede Person
ist, und ihre Rolle. Geteilte Tabs und Dateien im Baum eines beigetretenen Projekts tragen
einen Punkt in der Farbe jeder Person, die dort ist.

- **Folgen** öffnet die Datei, in der jemand ist, und hält dessen Cursor im Blick. Tippen
  oder Klicken im Editor beendet das Folgen.
- **Entfernen** (nur Gastgeber) trennt einen Gast, der sich ohne eine
  neue Einladung nicht wieder verbinden kann; Editora fragt zuerst. Ein Gast, dessen Verbindung abgebrochen ist, wird
  als **verbindet neu** aufgeführt und kann ebenfalls entfernt werden.
- **Teilen beenden** beendet die Sitzung für alle; **Verlassen** beendet sie für Sie.

## KI-Agenten

Ein KI-Agent, der über Ihr Editora arbeitet – Claude Code oder ein anderer Client des
[MCP-Servers von Editora](/docs/mcp) oder das Agent-Panel –, nimmt an der
Sitzung als eigener Teilnehmer teil. Bearbeitet er eine geteilte Datei, sehen alle
seinen Text in seiner eigenen Farbe getönt, seinen Cursor mit seinem Namen, etwa
**Claude Code · Hana**, und eine Zeile für ihn im Werkzeugfenster Live Collab, die
sagt, wessen Agent er ist. Sie können ihm folgen wie jeder anderen Person.

Ein Agent ist immer nach der Person benannt, über deren Editora er arbeitet, sodass er
sich nicht als jemand anderes ausgeben kann. Er verlässt die Sitzung, wenn diese Person sie verlässt, und
er hat keine eigene Schaltfläche Entfernen: Das Entfernen der Person entfernt ihre Agenten.
Der Agent eines Gastes kann nur bearbeiten, wenn der Gast Bearbeiter ist, nicht Zuschauer.

## Einstellungen

Einstellungen → Live Collab:

- **Ihr Name**: was die anderen sehen. Leer verwendet Ihren Autorennamen.
- **SSH-Schlüssel zum Beitreten**: der Schlüssel, den Live Collab: Beitreten zuerst auswählt.
- **Port** und **Lauschen auf**: wo Ihre Sitzung lauscht, wenn Sie Gastgeber sind (`0`:
  ein beliebiger freier Port; leer: jede Netzwerkschnittstelle).
- **Adresse in Einladungen**: die Adresse, über die Gäste Sie erreichen, wenn es
  nicht Ihre erste lokale ist (etwa eine VPN- oder Tailscale-Adresse).
- **Namensfähnchen** und **Neuer Text anderer**: wie lange ein Name über dem Cursor
  einer Person bleibt, nachdem sie ihn bewegt hat, und wie lange das, was sie getippt hat, getönt bleibt.

## Grenzen

- Die Sitzung endet, wenn der Gastgeber geht; die Gastgeberrolle lässt sich nicht übergeben.
- Nur ein Projekt auf dem eigenen Computer des Gastgebers kann geteilt werden, nicht eines, das über
  SFTP geöffnet ist.
- Eine Datei, deren Text mehr als 16 MB umfasst, wird nicht geteilt. Eine geteilte Datei, die
  über das hinauswächst, was eine Nachricht tragen kann (32 MB, etwa durch ein riesiges Einfügen auf der
  Seite des Gastgebers), beendet die Kopien der Gäste von ihr.
- Gäste können keine Builds, Tests, Debug-Sitzungen oder Terminals des Gastgebers starten.
- Einen **Bearbeiter** zuzulassen heißt, ihm Code anzuvertrauen, der auf Ihrem
  Rechner läuft, so wie jemandem, der in Ihr Repository pushen kann: Er kann
  jede geteilte Quelldatei ändern, und was er ändert, läuft, wenn Sie bauen, testen
  oder ausführen. Build- und Ausführungsdateien brauchen Ihr Speichern (oben), aber prüfen Sie,
  was ein Bearbeiter geändert hat, bevor Sie etwas ausführen. Lassen Sie Personen, denen Sie nicht
  so weit vertrauen, als Zuschauer zu.

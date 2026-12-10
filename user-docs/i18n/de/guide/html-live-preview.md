---
title: "HTML-Live-Vorschau"
description: "Eine HTML-Seite vom lokalen Server von Editora im Browser öffnen und beim Tippen neu laden lassen, für lokale, verschlüsselte und entfernte Dateien."
source: 4bfadb57a413
---

Teil von [HTML](/docs/html).

In einer HTML-Datei öffnet eine schwebende **Globus**-Schaltfläche oben rechts im Editor
die Seite in einem Browser, bereitgestellt von einem kleinen Webserver in Editora, den
nur dieser Rechner erreicht. Die Seite lädt beim Bearbeiten neu.

- **HTML-Vorschau: Im Browser öffnen** (`htmlPreview.open`) öffnet die Seite im
  zuletzt verwendeten Browser oder in dem, der in den Einstellungen gewählt ist.
- **HTML-Vorschau: Im Browser öffnen…** (`htmlPreview.openIn`) wählt einen der
  erkannten Browser.
- Die Vorschau ist **standardmäßig an**. Schalten Sie sie mit **HTML-Live-Vorschau
  aktivieren** auf der Karte **HTML-Vorschau** unter Einstellungen → Web aus, oder mit *Ansicht:
  HTML-Live-Vorschau umschalten* (`view.toggleHtmlPreview`). **Vorschau öffnen in**
  auf derselben Karte wählt den Browser (den Systemstandard, bis Sie einen
  wählen).

Der Globus erscheint bei `.html`-, `.htm`- und `.xhtml`-Dateien und bei einer Datei, die sich
anhand ihrer ersten Zeilen oder ihrer Modeline als HTML öffnet, nicht bei Vorlagen oder
[verschlüsselten Dateien](#encrypted-files). Eine neue, unbenannte
Seite muss einmal gespeichert werden, damit ihre Stylesheets und Bilder einen Ordner haben, aus dem sie
geladen werden: *Speichern Sie zuerst die HTML-Datei, damit ihre Ressourcen geladen werden können.*

Die Vorschau folgt einer Datei zu ihrem neuen Namen. Nach **Speichern unter**, **Datei
verschlüsseln…** oder einem Umbenennen (aus dem Tab-Menü oder dem Projektbaum, einschließlich eines verschobenen Ordners,
in dem die Datei liegt) stellt die alte Adresse die Datei auf der Festplatte bereit, oder nichts,
sobald sie weg ist, und der neue Name stellt Ihre Änderungen bereit; die Website lädt neu. Nach
Datei verschlüsseln… wird der neue `.gpg`-Name nie bereitgestellt, und Ihre Änderungen erreichen keinen der beiden
Namen (siehe [Verschlüsselte Dateien](#encrypted-files)).

## Was bereitgestellt wird

Die Vorschau stellt die ganze **Website** der Seite bereit, sodass `../css/site.css` und
wurzelrelative Links wie `/img/logo.png` laden. Die Wurzel der Website ist:

- für eine Datei im Projekt der Projektordner;
- sonst der Ordner, der beim Aufsteigen vom Ordner der Datei gefunden wird: der nächste
  Ordner, der eine `index.html` enthält, und dann weiter nach oben, solange der Ordner darüber
  ebenfalls eine hat. `site/blog/post.html` wird aus `site/` bereitgestellt, wenn sowohl `site/` als auch
  `site/blog/` eine `index.html` haben, und eine gespeicherte Seite weiter oben, in Downloads
  oder `~/src`, wird jenseits eines Ordners ohne eine nicht erreicht. Der Aufstieg geht nie
  in Ihren Home-Ordner oder darüber, nach Downloads, Desktop, Dokumente oder in einen temporären
  Ordner;
- sonst der eigene Ordner der Datei.

[Gehe zur Definition](/docs/html#following-links) auf einem `/css/…`-Link, die
[Markup-Prüfungen](/docs/html#markup-checks) und der
[HTML-Sprachserver](/docs/html-language-server) gehen in diesen Fällen vom selben Ordner aus
und öffnen daher die Datei, die der Browser lädt:

- eine Seite im Projekt, außer das Projekt ist Ihr Home-Ordner, Downloads,
  Desktop, Dokumente oder ein temporärer Ordner: Die Vorschau verwendet dann die Regeln
  für eine lose Datei, während Ctrl-Klick und der Server vom Projekt ausgehen;
- eine Seite außerhalb des Projekts ohne `package.json` oder `.git` in ihrem Ordner oder
  einem Ordner darüber (eine in Ihrem Home-Ordner oder darüber zählt nicht):
  Beide verwenden die oben genannte Wurzel der Website.

Hat eine solche Seite doch ein `package.json` oder `.git` über sich, gehen Ctrl-Klick und
der Server von diesem Ordner aus, und die Vorschau stellt weiterhin die Wurzel der Website bereit.
Die beiden stimmen nur überein, wenn dieser Ordner die Wurzel der Website ist; bei einer Seite im
Ordner `docs/` eines Repositorys etwa stellt die Vorschau `docs/` bereit, während
Ctrl-Klick `/css/site.css` ganz oben im Repository sucht.

Ordneradressen funktionieren wie auf einem statischen Host: `/` und ein Ordnerlink wie
`blog/` liefern die `index.html` dieses Ordners, und `blog` ohne Schrägstrich
leitet auf `blog/` um. Es gibt keine Ordnerauflistung: Ein Ordner ohne
`index.html`, die Wurzel der Website eingeschlossen, wird nicht gefunden.

Manche Dateien werden nie bereitgestellt, egal, was die Seite anfordert; sie antworten mit *nicht
gefunden*:

- versteckte Dateien und Ordner (`.env`, `.git/`, `.ssh/`, `.npmrc`…), außer
  `.well-known`;
- private Schlüssel: `*.pem`, `*.key` und Dateien nach Art von `id_rsa` ohne
  Endung oder mit der Endung `.pub`;
- Zertifikats- und Passwortspeicher (`*.p12`, `*.pfx`, `*.kdbx`), Terraform-Zustand
  und -Variablen (`*.tfstate`, `*.tfstate.backup`, `*.tfvars`),
  Datenbanken (`*.sqlite`, `*.sqlite3`, `*.db`), `credentials*.json` und
  `secrets.*`;
- [verschlüsselte Dateien](#encrypted-files) (`*.gpg`, `*.asc`, `*.pgp`).

Eine Seite, die Sie in einem versteckten Ordner wie `.github/` oder `.vitepress/` in der Vorschau öffnen, wird
mit den Dateien ihres eigenen Ordners bereitgestellt, weiterhin ohne die Dotfiles und
Geheimnisse darin. Nichts in `.git`, `.ssh`, `.gnupg`, `.aws`, `.docker`, `.kube`
oder einem `.env…`-Ordner wird jemals bereitgestellt.

Eine Seite, die direkt in Ihrem Home-Ordner, in Downloads, Desktop oder Dokumente liegt
(auch in deren OneDrive-Formen, unter `~/OneDrive` oder in den Ordnern, die `%OneDrive%`
unter Windows nennt), in einem temporären Ordner (`/tmp`, `/var/tmp`, `/dev/shm`,
`/private/tmp` von macOS und dem eigenen des Systems) oder ganz oben auf einem Laufwerk, wird
abgelehnt, weil der ganze Ordner bereitgestellt würde: *… wird nicht bereitgestellt: Der Vorschauserver
gibt den gesamten Ordner der Datei frei. Verschiebe die HTML-Datei zuerst in einen eigenen Ordner.*
Ist das Projekt Ihr Home-Ordner, gelten stattdessen die Regeln für eine lose Datei.

Video und Audio lassen sich abspielen und spulen (auch in Safari), weil Dateien
mit Byte-Bereichen gestreamt werden. Nur HTML-Seiten bis 20 MB und der ungespeicherte Text offener
Dateien werden im Speicher von Editora zusammengesetzt, einige wenige gleichzeitig; alles andere wird
von der Festplatte gestreamt, Textdateien eingeschlossen. Fordert etwas solche Seiten an und
hört auf, sie zu lesen, warten andere Seiten höchstens 10 Sekunden, bis sie an der Reihe sind, und
antworten dann mit *503 Service Unavailable*, statt zu hängen; sie laden wieder, sobald diese
Verbindungen geschlossen sind. Gestreamte Dateien und das Live-Neuladen werden nicht aufgehalten. Eine Datei, die
im [Großdatei-Modus](/docs/troubleshooting#performance) offen ist oder mehr als
etwa 4 Millionen Zeichen hat, wird ohne ihre ungespeicherten Änderungen von der Festplatte bereitgestellt. Jede
Seite behält ihre eigene Zeichenkodierung.

## Live-Neuladen

Die Seite lädt neu, wenn Sie sie bearbeiten, wenn Sie sie speichern und wenn Sie eine
andere Datei ihrer Website bearbeiten oder speichern, die in Editora offen ist: ein Stylesheet, ein Skript,
eine andere Seite. Eine Datei zu öffnen, ohne sie zu bearbeiten, lädt nichts neu. Ungespeicherte Änderungen
werden beim Tippen bereitgestellt. Eine Änderung an einem Stylesheet tauscht nur die eigenen
Stylesheets der Seite ohne Neuladen aus, sodass die Seite ihre Scrollposition und ihren Zustand behält;
Stylesheets von einem CDN oder einer anderen Website bleiben unberührt. Wird eine Datei geschlossen, wird sie
wieder von der Festplatte bereitgestellt. Dateien, die außerhalb von Editora geändert werden, etwa von einem Build-Werkzeug, das
`dist/` schreibt, werden nicht überwacht.

Jede Website in der Vorschau hat ihre eigene Adresse, mit eigenem Port auf `127.0.0.1` und
eigenem zufälligem Pfad. Der Browser hält Websites unter verschiedenen Adressen auseinander, sodass
eine Seite, die Sie später in der Vorschau öffnen, etwa eine heruntergeladene, nicht die Dateien oder
ungespeicherten Änderungen einer anderen Website lesen kann. Eine Seite einer bereits bereitgestellten Website verwendet diese wieder.
Bis zu 32 Websites werden gleichzeitig bereitgestellt; darüber hinaus wird die am längsten nicht genutzte
beendet. Jedes **Öffnen** öffnet einen neuen Browser-Tab. Die Tabs funktionieren weiter, bis der
Server stoppt: wenn die Vorschau ausgeschaltet oder das Fenster geschlossen wird. Die Adresse
ändert sich bei jedem Start des Servers. Ein Tab, dessen Server gestoppt hat, wartet eine Weile
und sagt dann *Der Vorschauserver von Editora wurde beendet. Öffnen Sie die Vorschau erneut
aus Editora.*

## Browser

Editora erkennt Safari, Google Chrome, Chromium, Firefox, Firefox Developer
Edition, Microsoft Edge, Brave, Vivaldi, Opera und Arc. Unter Linux findet es auch
Flatpak- und Snap-Installationen und andere Webbrowser über ihre Desktop-Starter: einen
Starter in der Kategorie `WebBrowser` (oder einen, der sowohl Webadressen als auch
HTML-Dateien öffnet), der nicht versteckt und für Ihren Desktop gedacht ist. Ein Starter, dessen
`TryExec`-Programm fehlt, wird nicht aufgeführt, ob es ein Programm in Ihrem
`PATH` oder einen Pfad wie ein AppImage oder einen Browser in `/opt` nennt, sodass ein Browser, den Sie
entfernt haben, aus dem Browsermenü und aus Doctor verschwindet. Eine App, die nur Links öffnet,
etwa eine Chat-App, wird nicht aufgeführt. Unter Windows findet es auch Installationen pro Benutzer. Ein
später installierter Browser erscheint, ohne dass Sie das Fenster neu öffnen. Die Zeile **Webbrowser**
in Doctor listet auf, was gefunden wurde.

Ist der gewählte Browser nicht mehr installiert, verwendet **Öffnen** den
Standardbrowser des Systems und sagt *Brave wurde nicht gefunden, daher hat der Standardbrowser
die Vorschau geöffnet: …*. Ihre Wahl bleibt erhalten, daher zeigt Einstellungen → Web sie als *Brave
(nicht gefunden)*, bis Sie einen anderen wählen oder ihn neu installieren.

## Statusmeldungen

Die Statusleiste sagt, was passiert ist:

- *Wird in Firefox geöffnet…*, dann *HTML-Vorschau unter http://127.0.0.1:…*.
- *Der Vorschauserver konnte nicht gestartet werden: …* bei einem Serverproblem.
- *Browser konnte nicht geöffnet werden: …* bei einem Browser, der nicht gestartet werden konnte.
- *Brave wurde nicht gefunden, daher hat der Standardbrowser die Vorschau geöffnet: …*, wenn der
  gewählte Browser verschwunden ist.
- *Firefox wurde sofort beendet (Exit-Code 1). Die Vorschau liegt unter …*, mit der
  Adresse zum Öffnen von Hand.

## Verschlüsselte Dateien

Die Vorschau stellt nie eine [verschlüsselte Datei](/docs/encrypted-files) bereit, weil
jedes Skript, das die Seite ausführt, ein CDN- oder Analyse-Skript eingeschlossen, lesen könnte,
was es bekommt. Eine verschlüsselte Seite hat keinen Globus, und die Befehle der HTML-Vorschau
sagen *Die HTML-Live-Vorschau stellt keine verschlüsselten Dateien bereit: Jedes Skript der Seite
könnte den entschlüsselten Text lesen.* Der entschlüsselte Text einer verschlüsselten Datei, die
Sie offen haben, erreicht die Vorschau nie, und die verschlüsselte Datei selbst wird nicht
gefunden.

Das gilt auch, wenn eine Datei verschlüsselt wird, während die Vorschau läuft. Nach
**Datei verschlüsseln…** stellt die alte Adresse Ihre Änderungen nicht mehr bereit: Sie stellt die
unverschlüsselte Datei bereit, die noch auf der Festplatte liegt, falls Sie sie behalten haben, und nichts, sobald sie gelöscht ist.
Text, den Sie vor dem Verschlüsseln getippt und nie unverschlüsselt gespeichert haben, wird nicht bereitgestellt.

## Entfernte Dateien

Die Vorschau stellt nur lokale Dateien bereit. Eine Datei auf einem [SFTP-Host](/docs/remote) hat
keinen Globus, und die Befehle der HTML-Vorschau sagen *Die HTML-Live-Vorschau stellt nur lokale
Dateien bereit; diese Datei liegt auf einem entfernten Rechner.*

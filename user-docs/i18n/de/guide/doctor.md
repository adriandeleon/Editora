---
title: Doctor
description: "Der Doctor-Zustandsbericht: was er prüft, wie Sie eine Zeile lesen und darauf reagieren, die Zeilen der Sprachserver und das Aktualisieren festgelegter Server und Werkzeuge."
source: 19641fb79bc9
---

**`View: Doctor`** (**Ansicht: Doctor**, im Menü **Werkzeuge** und in der Befehlspalette, verlinkt
von der Willkommensseite und von der Schaltfläche **Doctor öffnen** im Meldungsprotokoll) öffnet einen
Zustandsbericht als eigenen Tab, der jeden externen Befehl abdeckt, auf den Editoras Funktionen
angewiesen sind, im Geiste von `flutter doctor`. Er umfasst Git und die GitHub CLI (einschließlich
der Frage, ob `gh` angemeldet ist), ripgrep, GnuPG und seine Passphrase-Abfrage für verschlüsselte
Dateien, die Vorschau- und Diagrammwerkzeuge (`mmdc`, `maid`, Graphviz, PlantUML, die
Typst-CLI), jeden aktivierten Sprachserver, den Python-Formatierer, ShellCheck und
shfmt, ESLint, Prettier und Biome eines JavaScript-Projekts, jeden Debug-Adapter, den
Editora unterstützt, die Interpreter für das Ausführen (mit einer JDK-25-Prüfung für Java sowie dem
Python-Interpreter und Node.js, die Ausführen, Debuggen und die Sprachserver gemeinsam nutzen), das
Node.js für HTTP-Skripte, die Build-Werkzeuge, den KI-Anbieter und den Agenten, die Container-Engine
(und WSL unter Windows), das Speichern als Administrator, Browser, die Voraussetzungen des
integrierten Installers, ob das Fenster auf der GPU zeichnet
([Grafikdarstellung](/docs/troubleshooting#the-whole-window-lags-menus-scrolling-typing))
und Plug-ins, die nicht geladen oder gestartet werden konnten.

Beginnen Sie hier, wenn etwas, das funktionieren sollte, nicht funktioniert: Der Bericht beantwortet
„Ist das Werkzeug installiert, ist es die Version, die ich vermute, und schaut Editora auf das
richtige?“ in einem Durchgang. Um zu sehen, was diese Werkzeuge gerade tun und was sie kosten,
öffnen Sie [Aktivität](/docs/activity). **Bericht kopieren** legt den ganzen Bericht in die
Zwischenablage, bereit zum Einfügen in einen Fehlerbericht.

![Der Doctor-Tab, gescrollt bis zu den Build-Werkzeugen: Maven, npm, Cargo, die Go-Toolchain, Clojure CLI, Leiningen und jkit 0.4.0 OK und fünf weitere nicht installiert; KI & Agenten ausgeschaltet mit Einschalten; die übrigen Abschnitte jeweils zu einer OK-Zeile zusammengeklappt](/screenshots/docs/doctor.png "Doctor stellt an den Anfang, was Aufmerksamkeit braucht, und klappt die Abschnitte zusammen, in denen alles OK ist.")

## Den Bericht lesen

Ein fehlendes Werkzeug ist nur dann ein Problem, wenn das Fenster es braucht: Eine Datei dieser
Sprache ist geöffnet, das Projekt hat die Markierungsdatei des Werkzeugs, oder Sie haben seinen
Befehl festgelegt. Alles andere erscheint als **Nicht installiert** und wird nicht gezählt. Die Zeile
**Python-Formatierer** (Ruff oder Black) ist auf dieselbe Weise optional: Sie ist nur eine Warnung,
solange **Beim Speichern formatieren (Ruff/Black)** eingeschaltet ist. Probleme und Warnungen
werden oben unter **Braucht Aufmerksamkeit** gesammelt; Abschnitte, in denen alles OK ist, werden zu
einer Zeile zusammengeklappt.

Jede Zeile zeigt den aufgelösten Befehl und seine Version oder seinen Pfad. Wenn etwas nicht stimmt,
trägt die Zeile einen Hinweis in einfacher Sprache und die passende Abhilfe: **Installieren…** (der
integrierte Installer), **Einschalten** für eine ausgeschaltete Funktion, **So installieren** und
**Einstellungen…**, das direkt zur richtigen Seite führt. Während eine Installation herunterlädt, zeigt
die Statuszeile, wie viel schon angekommen ist; **Installieren: Abbrechen** (`install.cancel`) stoppt
sie, und ein Download, der eine Minute lang nichts sendet, wird aufgegeben. Hinter einem Proxy laufen
Downloads über den, den `HTTPS_PROXY` nennt. Alle Prüfungen laufen außerhalb des UI-Threads, und
nur, wenn Sie den Bildschirm öffnen oder aktualisieren.

Die Schaltflächen einer Zeile sind auch Befehle und wirken auf die Zeile, in der die Tastatur ist:
**Doctor: Werkzeug der Prüfung installieren oder aktualisieren** (`doctor.installRow`),
**Installationsanleitung der Prüfung öffnen** (`doctor.howToInstallRow`), **Einstellungen der
Prüfung öffnen** (`doctor.openRowSettings`) und **Cache der Prüfung leeren**
(`doctor.clearRow`); **Prüfung kopieren** (`doctor.copyRow`), **Pfad der Prüfung kopieren**
(`doctor.copyRowPath`) und **Pfad der Prüfung im Dateimanager zeigen**
(`doctor.revealRowPath`) stehen in ihrem Kontextmenü.

## Zeilen der Sprachserver

Unter dem XML-Sprachserver zeigt die Zeile **XML-Schema-Cache**, wie viel der Server heruntergeladen
hat (die Schemas und DTDs, die XML-Dateien nennen) und wo er es ablegt, nämlich in `cache/lemminx`
im Konfigurationsordner von Editora, mit einer Schaltfläche **Leeren**. Ist der XML-Server
ausgeschaltet, steht die Zeile stattdessen unter dem Maven-Server für `pom.xml`, und in beiden Fällen
folgt sie ihrem Server nach **Braucht Aufmerksamkeit**. Unter dem Maven-Server zeigt die Zeile
**Artefaktspeicher von lemminx-maven** die Größe des Ordners `.lemminx-maven`, in dem lemminx-maven
ablegt, was es auflöst (neben Ihrem lokalen Maven-Repository: `~/.m2/.lemminx-maven`, oder neben dem
Ordner, den `<localRepository>` in `~/.m2/settings.xml` nennt, mit aufgelöstem `${env.…}`), mit
**Leeren**, und **Im Dateimanager anzeigen** in ihrem Kontextmenü. Die Zeile des XML-Servers
nennt den Java-Ersatz (*Java lemminx 0.30.1 (fallback)*), wenn XML darauf läuft, und ist ein Fehler,
wenn der XML-Befehl lemminx-maven laden würde, was Editora nicht startet. Ein
Sprachserver, der immer wieder abstürzt oder dessen Anfragen fehlschlagen, ist eine Warnung mit einer
Schaltfläche **Installieren…**, die ihn erneut installiert, und einer Schaltfläche **Server neu
starten**, die nur diesen Server neu startet; dasselbe gilt für einen Server, den dieses Fenster nach
wiederholten Abstürzen nicht mehr neu gestartet hat, und für einen Node.js-Server (bash-language-server,
Pyright, die Server für JSON, YAML und andere npm-Server), wenn kein `node` gefunden wird. Die Zeilen
von über npm installierten Servern zeigen die installierte Paketversion. Ein Sprachserver, der sich
gleich nach dem Start beendet, zeigt statt *OK*, was er ausgegeben hat; für lemminx unter einem Linux,
das älter als glibc 2.34 ist, siehe
[lemminx installieren](/docs/xml#installing-lemminx). Ein Server, der immer wieder
fehlschlägt, während er einen Befehl ausführt, den Sie in den Einstellungen festgelegt haben, bekommt
kein **Installieren…**, da eine Installation diesen Befehl nicht ändern würde: Sein Hinweis rät, den
Befehl zu korrigieren oder ihn zu leeren, um den Standard zu verwenden, und dann auf **Server neu
starten** zu klicken.

Die Zeile **HTML** warnt, wenn die verwendete Kopie von vscode-langservers-extracted
die Bibliotheken von TypeScript nicht laden kann, was bei jeder Kopie der Fall ist, die man selbst
mit npm installiert hat: JavaScript in `<script>` hat dann kein DOM und keine Standardbibliothek,
nach `document.` wird nichts vervollständigt, und es gibt keine Parameterhilfe.
**Aktualisieren…** installiert Editoras eigene Kopie, die sie enthält, und ein leerer HTML-Befehl
verwendet sie. Ein Befehl, der nur aus dem Standardtext besteht
(`vscode-html-language-server --stdio`), zählt als leer, daher wird Aktualisieren auch dafür
angeboten. Ist der HTML-Befehl Ihr eigener, rät der Hinweis, seinen Befehl in den Einstellungen zu
leeren und dann auf Aktualisieren zu klicken. Editoras eigene Kopie erscheint in der Zeile mit ihrem
Programm, als *vscode-html-language-server --stdio (Editoras Kopie)*, statt mit ihrem langen
Pfad im Konfigurationsordner. Siehe
[Installation](/docs/html-language-server#installing-it).

Die Zeile **Node.js** zählt die geöffneten, über npm installierten Server (HTML, CSS, JSON,
YAML, Bash, Pyright…) als auf Node.js angewiesen, nicht nur JavaScript und TypeScript.
Fehlt Node.js und braucht einer davon es, nennt der Hinweis diesen Server oder, wenn mehrere es
brauchen, nennt er sie und sagt, dass es Node.js-Skripte sind, und rät, Node.js zu installieren oder
eines auf der Karte **Node.js** unter **Einstellungen → Build-Werkzeuge** auszuwählen. Die eigene Zeile
eines Servers, der ohne Node.js nicht starten kann, sagt dasselbe: Node.js installieren (oder Editora
dort starten, wo es im `PATH` liegt) oder eines unter Einstellungen → Build-Werkzeuge → Node.js
auswählen und dann auf **Server neu starten** klicken.

Die Zeile **TypeScript / JavaScript** zeigt das TypeScript, das der Server ausführt, und wo es liegt.
Sie warnt, wenn dieses TypeScript Version 6 oder neuer ist: TypeScript 6 lässt
`@types/node` und die anderen installierten `@types`-Pakete weg, sofern keine tsconfig sie
aufführt, und TypeScript 7 hat kein `tsserver`, sodass der Server damit nicht starten kann.
**Aktualisieren…** installiert Editoras eigenes TypeScript 5.9, das der Server dann
verwendet. Ist der Befehl des Servers Ihr eigener, rät der Hinweis, stattdessen **Installieren…**
auf der TypeScript-Karte unter Einstellungen → LSP zu verwenden; Ihr Befehl verwendet dann
Editoras TypeScript. Siehe
[TypeScript-Funktionen sind aus oder zeigen falsche Fehler](/docs/troubleshooting#typescript-features-are-off-or-show-false-errors).


## ESLint, Prettier und Biome

Für ein Projekt mit einer `package.json` im Wurzelordner hat **Formatierung & Linting**
je eine Zeile für **ESLint**, **Prettier** und **Biome**. Jede liest das Werkzeug aus dem eigenen
`node_modules` des Projekts und seine Version aus der `package.json` des Werkzeugs;
es wird nichts ausgeführt.

- **OK**: Das Werkzeug ist installiert und der Ordner ist vertrauenswürdig. Die Zeile zeigt seine
  Version und seinen Pfad.
- **Nicht installiert** (wird nicht gezählt): Das Projekt hat keine ESLint-Konfiguration oder
  verwendet Prettier bzw. Biome nicht.
- **Warnung**: Das Projekt hat eine Konfiguration (oder Prettier in seinen Abhängigkeiten, oder das
  Werkzeug ist als **Formatierer** gewählt), aber das Werkzeug ist nicht installiert; führen Sie
  `npm install` im Projekt aus. Oder das Werkzeug ist installiert, aber der Ordner ist nicht
  vertrauenswürdig, und die Werkzeuge laufen nur in vertrauenswürdigen Ordnern.
- **Aus**: **Mit ESLint prüfen** ist in den Einstellungen ausgeschaltet (nur die ESLint-Zeile).

Ihre Schaltfläche **Einstellungen…** öffnet Einstellungen → LSP; siehe
[ESLint](/docs/javascript-typescript#eslint) und
[JavaScript und TypeScript formatieren](/docs/javascript-typescript#formatting-javascript-and-typescript).

## Aktualisieren… für Server, die älter als die von Editora sind

Editora installiert einige Server und Werkzeuge in genau der Version, mit der es getestet wird:
jdtls (Java), den JavaScript-Debugger (js-debug), lemminx (XML), den Maven-Server für
`pom.xml` (lemminx-maven), gls (Groovy), Metals (Scala), den Kotlin-Server, clojure-lsp,
bash-language-server, vscode-langservers-extracted (die Server für HTML, CSS und JSON),
ShellCheck und shfmt. Ein neueres Editora kann bei einem davon auf eine neuere Version wechseln.
Ist Ihre Kopie älter als die, mit der dieses Editora getestet wird, ist ihre Doctor-Zeile eine
Warnung, die beide Versionen nennt, und ihre Schaltfläche **Installieren…** heißt
**Aktualisieren…**.

**Aktualisieren…** lädt die Version herunter, mit der Editora getestet wird, ersetzt die alte Kopie
und startet den Server damit neu. Schlägt der Download fehl, startet der Server wieder mit der
alten Kopie. Installieren… in den Einstellungen ersetzt Editoras eigene Kopie ebenfalls, wenn sie
bekanntermaßen älter ist.

Was die Warnung sagt, hängt davon ab, wem die Kopie gehört:

- **Editora hat sie installiert.** Zum Beispiel *Editora hat 0.10.0 installiert; diese Version
  von Editora wird mit 0.11.0 getestet.* Aktualisieren ersetzt sie.
- **Von einem früheren Editora installiert.** Editora vermerkt die Version jeder Kopie, die es
  installiert. Für eine Kopie ohne Vermerk liest Doctor die Version, wo möglich, aus ihren Dateien
  oder aus dem, was das Programm ausgibt. Wo es das nicht feststellen kann
  (etwa bei einem Kotlin-Server aus einem früheren Editora), sagt die Zeile, die Kopie sei
  möglicherweise älter, und bietet Aktualisieren an, das die getestete Version installiert.
- **Ihre eigene Kopie ist älter.** Ein Sprachserver, den Sie selbst installiert haben, oder ein
  ShellCheck oder shfmt aus Ihrem `PATH`: Aktualisieren installiert Editoras eigene Kopie
  und verwendet stattdessen diese, und Ihre Kopie bleibt, wo sie ist. Doctor warnt bei Ihrer
  eigenen Kopie nur, wenn es deren Version feststellen kann; andernfalls bleibt die Zeile OK.
- **Ein in den Einstellungen festgelegter Pfad zu ShellCheck oder shfmt.** Sie bekommen die
  Warnung, aber kein Aktualisieren, da die Einstellungen diese Kopie absichtlich nennen.
  Aktualisieren Sie diese Kopie selbst, oder leeren Sie den Pfad unter **Einstellungen → LSP**,
  um Editoras eigene zu verwenden.

bash-language-server ist ein globales npm-Paket, keine Kopie in Editoras Ordner.
Seine Zeile warnt, wenn er älter als 5.7 ist, die älteste Version, die gut mit Editora
zusammenarbeitet, und Aktualisieren installiert die getestete 5.8.1.

vscode-langservers-extracted wird mit npm nach `plugins/lsp/web` im Konfigurationsordner von
Editora installiert, in Version 4.10.0. Bei einer eigenen Kopie liest Doctor die Version aus
deren `package.json`.

## Nach neueren Versionen suchen

Viele andere Server und Werkzeuge installiert Editora in ihrer jeweils neuesten Version, daher gibt es
keine getestete Version zum Vergleich. **Nach neueren Versionen suchen** im Kopfbereich von Doctor
fragt dort, wo jedes davon veröffentlicht wird (npm, der Go-Modul-Proxy, GitHub und
HashiCorp), nach der neuesten Version. Das umfasst Pyright, die Server für YAML, Dockerfile, TOML
und Astro, gopls, clangd, lua-language-server, tinymist, terraform-ls
und die Mermaid-CLI (`mmdc`), und nur die, die installiert sind und funktionieren.
typescript-language-server wird nicht nachgeschlagen: Editora installiert ihn in Version 5.3.0 mit
TypeScript 5.9.3 (siehe [TypeScript und JavaScript](/docs/javascript-typescript#language-server)),
und **Installieren…** ersetzt Editoras eigene Kopie, wenn sie älter ist.

Nachgeschlagen wird erst, wenn Sie auf die Schaltfläche klicken: Das Öffnen von Doctor oder ein Klick
auf **Aktualisieren** fragt nie nach neueren Versionen. Die Statusleiste sagt dann, was die Suche
ergeben hat: neuere Versionen für einige Ihrer Sprachserver und Werkzeuge, dass alle auf dem neuesten
Stand sind, oder dass einige nicht geprüft werden konnten (wenn Sie zum Beispiel offline sind).

Eine Zeile mit einer neueren Version wandert nach **Updates verfügbar**, unterhalb von **Braucht
Aufmerksamkeit**, und die Zusammenfassung verlinkt dorthin. Die Zeile bleibt OK, sagt, welche Version
installiert und welche die neueste ist, und hat eine Schaltfläche **Aktualisieren…**,
die die neueste Version installiert. Editora behält das Ergebnis der Suche, bis Sie das Fenster
schließen, daher zeigt auch ein erneutes Aktualisieren die Gruppe noch an.

Die [oben](#update-for-servers-older-than-editoras) genannten festgelegten Server und Werkzeuge
werden nie nachgeschlagen: Eine neue Version von Editora bringt ihre neueren Versionen mit, und
**Aktualisieren…** in ihren Zeilen installiert sie. Server, die eine Toolchain aktuell hält,
etwa rust-analyzer über rustup, werden ebenfalls nicht nachgeschlagen.

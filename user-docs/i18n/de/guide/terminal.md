---
title: Terminal
description: "Shells auf diesem Rechner, einem Remote-Host, in einem Container oder in WSL, mit Shell-Integration, Suche im Verlauf, anklickbaren Links und Programmen, die in einem Tab ausgeführt oder debuggt werden."
source: 05085f5a6a11
---

Das Werkzeugfenster **Terminal** führt Shells in Editora aus, eine pro Tab, unten
im Fenster: auf Ihrem Computer oder dort, wo die Befehle eines Projekts laufen,
auf einem [Remote-Host](#terminals-on-a-host-in-a-container-or-in-wsl), in einem Dev-Container
oder in einer WSL-Distribution. Ein fokussiertes Terminal hat die Tastatur für sich, daher
funktionieren Ctrl+C, Escape und die eigenen Tastenkürzel Ihrer Shell wie in jedem Terminal.
Seine Farben folgen dem Editor-Design, außer Sie
[wählen ein Terminal-Farbschema](#colors-and-font), seine Schrift ist die des Editors, und ein
Ctrl+Klick (⌘-Klick unter macOS) auf einen Dateinamen in der Ausgabe öffnet diese Datei im
Editor.

## Ein Terminal öffnen

**Werkzeugfenster: Terminal** (`tool.terminal`) zeigt das Werkzeugfenster und startet eine
Shell, falls keine läuft. Ist das Terminal offen, die Tastatur aber
woanders, holt der Befehl die Tastatur ins Terminal; aus dem Terminal heraus ausgeführt,
blendet er das Fenster aus. Die Shells eines ausgeblendeten Terminals laufen weiter, und das
nächste Umschalten bringt sie zurück. Das Menü Fenster hat **Terminal** und **Neues
Terminal**, und das Menü Datei hat **Terminal hier öffnen**.

![Das Werkzeugfenster Terminal unter dem Editor, mit git status --short und git log --oneline im Projektordner](/screenshots/docs/terminal.png "Das Werkzeugfenster Terminal, im Projektordner gestartet.")

| Aktion | Befehl | Emacs | IntelliJ IDEA | VS Code, CUA, Sublime Text |
| --- | --- | --- | --- | --- |
| Das Terminal zeigen, fokussieren oder ausblenden | `tool.terminal` | `M-0` | Alt+F12 (⌥F12 unter macOS) | Ctrl+\` |
| Ein weiteres Terminal öffnen | `terminal.new` | (Palette) | (Palette) | Ctrl+Shift+\` |
| Zurück zum Editor, das Terminal bleibt offen | `terminal.focusEditor` | Shift+Escape | Shift+Escape | Shift+Escape |
| Das ausgewählte Terminal schließen | `terminal.close` | (Palette) | (Palette) | (Palette) |
| Im ausgewählten Terminal suchen | `terminal.find` | (Palette) | (Palette) | (Palette) |
| Nächster oder vorheriger Terminal-Tab | `terminal.next`, `terminal.previous` | (Palette) | (Palette) | (Palette) |
| Den ausgewählten Tab umbenennen | `terminal.rename` | (Palette) | (Palette) | (Palette) |
| Den ausgewählten Tab nach links oder rechts verschieben | `terminal.moveTabLeft`, `terminal.moveTabRight` | (Palette) | (Palette) | (Palette) |

Ctrl+\` ist auch unter macOS die Control-Taste, wie in VS Code. Führen Sie die mit
(Palette) markierten Befehle aus der Befehlspalette aus, die auch aus einem
Terminal heraus funktioniert (siehe [Tasten](#keys)). In einem Terminal haben Suchen, Tab-Wechsel und
Tab-Verschieben außerdem eigene Tasten, in jeder Tastenbelegung dieselben: siehe
[Die eigenen Tasten des Terminals](#the-terminals-own-keys). Das **+** am rechten Ende
der Tableiste öffnet ebenfalls ein weiteres Terminal.

Ein Terminal, das beim Beenden von Editora offen war, ist beim nächsten Start wieder offen, mit
einer neuen Shell; es startet, ohne dem Editor die Tastatur zu nehmen.

## Terminal-Tabs

Jeder Tab trägt ein Kennzeichen, das sagt, wo seine Shell läuft (**Lokal** oder der Name des Hosts,
Containers oder der Distribution). Sein Titel ist der Titel, den die Shell oder ihr
Programm setzt; sonst, während die Shell etwas ausführt, der Name dieses Programms
(`vim`, `npm`, `ssh`); sonst der Name ihres aktuellen Ordners. Zeigen Sie auf den Tab,
sehen Sie den ganzen Ordner. Tabs mit demselben Titel werden nummeriert: `project`,
`project (2)`. Der Programmname wird auf diesem Computer gelesen, daher zeigt ein Tab auf einem Host,
in einem Container oder in WSL stattdessen seinen Ordner.

Das Rechtsklickmenü eines Tabs hat **Tab umbenennen…**, **Neues Terminal**, **Schließen**,
**Andere Tabs schließen**, **Tabs rechts schließen**, **Tab nach links verschieben**,
**Tab nach rechts verschieben** und [**In den Editor verschieben**](#a-terminal-in-an-editor-tab).
**Terminal: Andere Terminals schließen** (`terminal.closeOthers`) und **Terminal:
Terminals rechts schließen** (`terminal.closeRight`) tun dasselbe aus der
Palette. Ein umbenannter Tab behält seinen Namen, egal was seine Shell setzt;
ein Umbenennen in einen leeren Namen gibt ihm den Titel der Shell zurück. Ziehen Sie einen Tab an
seinem Reiter, um ihn zu verschieben.

Lässt ein Programm in einem Tab, den Sie nicht sehen, die Glocke ertönen, wird der Tab markiert, bis
Sie ihn ansehen. Eine [Benachrichtigung](#notifications-and-the-clipboard) eines
Programms markiert ihn ebenfalls, in der Akzentfarbe.

Ein Tab schließt sich, wenn Sie auf sein **✕** klicken, **Terminal: Terminal schließen** ausführen oder die
Shell endet (`exit` oder Ctrl+D an einer leeren Eingabeaufforderung). Endet die letzte Shell
oder schließt sich ihr Tab, wird das Werkzeugfenster Terminal ausgeblendet, und der Editor hat wieder die
Tastatur. Das Schließen des Fensters beendet seine Shells. Das Schließen eines Tabs, eines Fensters oder
von Editora, während eine Shell ein Programm ausführt,
[fragt zuerst nach](#closing-a-busy-terminal).

## Ein Terminal in einem Editor-Tab

**In den Editor verschieben**, im Rechtsklickmenü eines Terminal-Tabs, im Menü Fenster
oder als **Terminal: In den Editor verschieben** (`terminal.moveToEditor`), zeigt das
ausgewählte Terminal als Editor-Tab neben Ihren Dateien, wie es das Terminal von IntelliJ
tut. Seine Shell läuft weiter und behält, was sie ausgegeben hat. Ist kein Terminal offen,
öffnet In den Editor verschieben ein neues im Editor.

Das Rechtsklickmenü des Editor-Tabs benennt ihn um, schließt ihn oder bringt ihn zurück mit
**In das Terminal-Werkzeugfenster verschieben** (`terminal.moveToToolWindow`), das das
Terminal mit diesem Tab ausgewählt öffnet. Das Schließen fragt zuerst nach, wenn seine Shell etwas
ausführt, wie im Werkzeugfenster, und das Schließen des Fensters listet ihn mit den
anderen auf.

## Terminal hier öffnen

**Terminal hier öffnen** öffnet einen neuen Terminal-Tab in einem bestimmten Ordner. Es steht im
Rechtsklickmenü eines Tabs, im Rechtsklickmenü des Projektbaums, im Menü der
Dateipfad-Leiste und im Menü Datei, und es ist der Befehl **Datei: Terminal hier
öffnen** (`file.openTerminal`), der den Ordner der aktiven Datei verwendet. Auf einem
Ordner im Projektbaum verwendet es diesen Ordner; auf einer Datei den Ordner der Datei.
Hatte das Werkzeugfenster Terminal noch keine Shell, öffnet es sich nur mit diesem Tab, nicht
mit einer zweiten Shell im Projektordner daneben.

Um stattdessen die Terminal-App Ihres Systems zu verwenden, schalten Sie **Einstellungen → Terminal →
„Terminal hier öffnen“ verwendet das Systemterminal** ein. Terminal hier öffnen startet dann
die Terminalanwendung Ihres Systems, und das Werkzeugfenster Terminal bleibt unberührt.

Auf einer Datei oder einem Ordner eines [Remote-Projekts](/docs/remote) öffnet Terminal hier öffnen
ein Terminal auf diesem Host, in diesem Ordner, egal was die Einstellung für das Systemterminal
sagt. Im [einfachen UI-Modus](/docs/workspace-layout#focus-modes) lassen die gekürzten
Rechtsklickmenüs es weg; der Befehl funktioniert trotzdem.

Für eine [Bereitstellung](/docs/deployments) öffnet **Ausführen → Bereitstellung → Terminal in der
Bereitstellung öffnen** (`deploy.terminal`) einen Tab auf dem Host, im Ordner der
Bereitstellung.

## Wo eine Shell startet

Eine neue Shell, die aus dem Werkzeugfenster Terminal gestartet wird und nicht über Terminal
hier öffnen, startet im ersten dieser Orte, der zutrifft:

1. Im Ordner des Projekts: auf diesem Computer oder auf seinem Host bei einem
   [Remote-Projekt](/docs/remote).
2. Im Ordner der aktiven Datei, wenn sie eine Datei auf diesem Computer ist.
3. In Ihrem Home-Ordner.

Auf diesem Computer ist die Shell diejenige, die **Einstellungen → Terminal → Shell** nennt,
sonst Ihre eigene:

- **macOS und Linux:** Ihre Login-Shell (`$SHELL`), als Login-Shell gestartet,
  damit sie Ihr Profil liest. Ohne `$SHELL` ist es zsh unter macOS und bash unter
  Linux, sonst `sh`.
- **Windows:** PowerShell 7 (`pwsh`), wenn es installiert ist, sonst Windows
  PowerShell, sonst die Eingabeaufforderung (`%COMSPEC%`, `cmd.exe`).

Die Einstellung nimmt einen Pfad oder ein Programm in Ihrem `PATH`, gefolgt von beliebigen
Argumenten, etwa `/bin/bash --norc` oder `pwsh -NoLogo`. Eine ohne Argumente genannte Shell
startet als Login-Shell (unter Windows tun das nur bash und zsh). Lässt sich
die genannte Shell nicht finden oder ausführen, startet das Terminal stattdessen Ihre eigene Shell,
und die Statusleiste nennt den Grund.

Die Shell läuft mit denselben `PATH`-Ergänzungen wie Programme, die Editora ausführt, und
mit gesetztem `TERM=xterm-256color`, `COLORTERM=truecolor`, `TERM_PROGRAM=Editora` und
`TERM_PROGRAM_VERSION`.

## Terminals auf einem Host, in einem Container oder in WSL

Ein Ordner, dessen Befehle woanders laufen, bekommt sein Terminal ebenfalls dort: Das Terminal eines
Remote-Projekts ist eine Shell auf seinem SSH-Host, und ein Ordner, dessen Werkzeuge
in einem [Dev-Container](/docs/remote#tools-in-a-container) oder einer
[WSL-Distribution](/docs/remote#tools-in-wsl-windows) laufen, bekommt eine Shell darin.
Das Kennzeichen des Tabs nennt Host, Container oder Distribution, sodass Sie auf einen
Blick sehen, wo ein Befehl laufen wird. Das gehört zu [Remote](/docs/remote),
das sich in der Beta befindet.

- **Es ist ein echtes Terminal.** vim, htop, less und Größenänderungen funktionieren, wie in `ssh`.
- **Es ist dort die Login-Shell des Kontos**: `$SHELL`, sonst bash, sonst sh.
  Einstellungen → Terminal → Shell nennt ein Programm auf diesem Computer und wird daher nie
  an einen Host gesendet.
- **Nur an erlaubten Orten.** Ein Terminal führt dort Befehle aus, daher öffnet es sich nur
  dort, wo Editora Befehle ausführen darf: auf einem Host, den Sie
  [erlaubt haben](/docs/remote#allowing-a-host-to-run-commands), oder in einem erlaubten
  [Container](/docs/remote#allowing-a-container) oder einer erlaubten
  [Distribution](/docs/remote#allowing-a-distribution). Es ist dieselbe Erlaubnis, die
  Ausführen, Git und Sprachserver verwenden.
- **Es öffnet sich, ohne das Fenster einzufrieren.** Der Tab zeigt *Verbindung zu … wird hergestellt*,
  bis die Shell da ist.
- **Jedes Terminal auf einem SSH-Host verwendet einen der Kanäle der Verbindung für
  lang laufende Programme**, wie es ein Ausführen oder ein Sprachserver tut. Sind alle
  belegt, meldet das Öffnen eines weiteren das; schließen Sie zuerst ein Terminal oder stoppen Sie ein Programm.

**Bricht die Verbindung ab**, beendet der Host die Shell und die Programme in ihrem
Vordergrund, wie bei einer abgebrochenen `ssh`-Sitzung. Programme, die mit
`nohup` oder in tmux oder screen gestartet wurden, überleben. Der Tab behält, was er ausgegeben hat, unter einem
Banner **Verbindung verloren** mit **Neu verbinden**, das eine neue Shell im
selben Ordner startet, sobald die Verbindung wieder da ist.

In einem Container oder in WSL gibt es keine Verbindung, die abbrechen könnte: Stoppt der Container,
endet die Shell, und ihr Tab schließt sich. Das Schließen eines Terminals beendet auch die Shell im
Container.

## Shell-Integration

Mit bash oder zsh weiß das Terminal, wo die Shell ist und wo jeder Befehl
beginnt und endet. Editora startet die Shell mit einem eigenen kleinen Skript, das
zuerst Ihre üblichen Startdateien ausführt (`~/.bash_profile`, `~/.zshrc` und den
Rest), sodass Ihre Eingabeaufforderung, Aliase und Ihr `PATH` wie immer sind und keine Ihrer
Dateien geändert wird. Es funktioniert genauso auf einem Host, in einem Container und in WSL,
wo das Skript in `~/.cache/editora` liegt.

Was sie Ihnen bringt:

- **Der Tab folgt dem Ordner der Shell**, auf jedem Rechner, und relative Pfade
  in der Ausgabe öffnen die richtige Datei (siehe
  [Dateien und Links öffnen](#open-files-and-links-from-the-output)).
- **Neues Terminal hier** im Rechtsklickmenü des Terminals öffnet einen weiteren Tab im
  aktuellen Ordner der Shell.
- **Zwischen Eingabeaufforderungen springen** mit **Ctrl+Shift+Up** und **Ctrl+Shift+Down**
  (**⌘↑** und **⌘↓** unter macOS), um dorthin zurückzuscrollen, wo jeder Befehl begann.
- **Ausgabe des letzten Befehls kopieren** im Rechtsklickmenü kopiert, was der letzte
  Befehl ausgegeben hat. Der Eintrag ist nur da, wenn die Shell ihre
  Eingabeaufforderungen markiert hat.

Sie ist standardmäßig eingeschaltet; schalten Sie sie mit **Einstellungen → Terminal → Shell-Integration**
aus, was ab dem nächsten geöffneten Terminal gilt. Ein Terminal
startet ohne sie:

- mit anderen Shells, etwa fish oder PowerShell;
- mit einer bash oder zsh, die direkt unter Windows läuft, etwa Git Bash (ein WSL-Terminal
  hat sie);
- wenn **Einstellungen → Terminal → Shell** der Shell eigene Argumente mitgibt,
  etwa `/bin/bash --norc`. Nur eine allein genannte Shell oder eine mit nur `-l`
  bekommt sie.

## Im Terminal suchen

**Ctrl+Shift+F** (**⌘F** unter macOS), **Terminal: Suchen** (`terminal.find`) oder
**Suchen…** im Rechtsklickmenü des Terminals öffnet eine Suchleiste über dem
Terminal. Jeder Treffer im Verlauf und auf dem Bildschirm wird hervorgehoben, und
der aktuelle beginnt beim jüngsten Treffer:

- **Enter** geht zum nächsten Treffer nach oben, zu älterer Ausgabe, und **Shift+Enter**
  nach unten. Beide springen am Ende wieder zum Anfang.
- **Aa** beachtet Groß-/Kleinschreibung.
- **Escape** schließt die Leiste und gibt die Tastatur an die Shell zurück.

Die Leiste zählt die Treffer, bis zu 1.000; darüber hinaus zeigt sie *1000+* und behält
die neuesten. Treffer bleiben auf ihrem Text, während weitere Ausgabe hereinscrollt. Ist
Text in einer Zeile ausgewählt, beginnt die Leiste mit ihm.

![Das Werkzeugfenster Terminal nach git log --oneline, mit der Suchleiste darüber: map eingegeben, jeder Treffer in den Commit-Betreffs hervorgehoben, 4 von 4, ein Schalter Aa, Pfeile nach oben und unten und eine Schließen-Schaltfläche](/screenshots/docs/terminal-find.png "Die Suche im Terminal hebt jeden Treffer im Verlauf hervor und zählt sie.")

## Tasten

Solange ein Terminal den Fokus hat, gehen Tasten an die Shell, nicht an Editora:

- **Ctrl+C** unterbricht das laufende Programm, **Ctrl+W** löscht ein Wort, und
  **Ctrl+R** durchsucht den Verlauf der Shell.
- **Escape** erreicht vim, less und andere Vollbildprogramme. Mit **Shift+Escape**
  (`terminal.focusEditor`) kommen Sie zurück zum Editor, ohne das
  Terminal zu schließen.
- Tastenfolgen gehören der Shell: In der Emacs-Tastenbelegung sind `C-x` und die
  `M-g …`-Folgen im Terminal die von Emacs oder readline, nicht die von
  Editora.

Nur wenige Befehle erreichen Editora noch aus einem Terminal. Standardmäßig sind das:

- die Werkzeugfenster-Umschalter (`tool.*`), damit Sie den Projektbaum öffnen oder das
  Terminal ausblenden können, ohne es zu verlassen;
- die Befehlspalette (`palette.show`);
- Überall suchen (`search.everywhere`);
- die Terminal-Befehle (`terminal.*`).

Selbst diese erreichen Editora nur über eine Taste, mit der eine Shell nichts anfängt, etwa eine
Ctrl+Shift- oder Alt+Shift-Kombination, Ctrl+\` oder Alt+F12. Eine Taste, die eine Shell verwendet, geht an
die Shell, egal was die Tastenbelegung ihr zuweist: ein einfaches Ctrl+Buchstabe, Ctrl+Ziffer,
Alt+Buchstabe oder Alt+Ziffer und jede Taste ohne Ctrl oder Alt, F-Tasten eingeschlossen. Daher
gehen Ctrl+K von IntelliJ, Ctrl+B und F1 von VS Code, `M-1` … `M-9` der Emacs-Tastenbelegung
und die Werkzeugfenster-Tasten Alt+1 … Alt+9 von IntelliJ an die Shell. Ein Befehl kommt
nur durch, wenn sein Tastenkürzel eine einzelne Kombination ist.

Von den Befehlen auf der Liste kommen zwei Arten mit jeder Taste durch:

- die eigenen Befehle des Terminals (`tool.terminal` und `terminal.*`), damit es
  immer einen Ausweg gibt: `M-0` in der Emacs-Tastenbelegung und Shift+Escape in jeder
  Tastenbelegung funktionieren aus einem Terminal heraus;
- `M-x` der Emacs-Tastenbelegung, das die Befehlspalette aus einem Terminal öffnet.

Unter macOS erreicht außerdem jedes ⌘-Tastenkürzel Editora, ob gelistet oder nicht, da eine Shell
mit ⌘ nichts anfängt. Die eigenen ⌘-Tasten des Terminals, siehe unten, bleiben beim Terminal.

Ändern Sie die Liste unter **Einstellungen → Terminal → Befehle, die Editora erreichen**:
durch Kommas getrennte Einträge, wobei ein Eintrag eine Befehls-ID ist oder auf `.*` endet,
um jeden Befehl abzudecken, der damit beginnt. Ein Eintrag kann auch eine Taste sein,
geschrieben wie in den Tastenbelegungen von Editora, etwa `M-1`: Diese Taste erreicht dann
Editora, egal an welchen Befehl sie gebunden ist. Jede andere Taste bleibt bei der Shell.
Änderungen gelten für offene Terminals.

### Die eigenen Tasten des Terminals

Diese gehören dem Terminal selbst, in jeder Tastenbelegung, und erreichen weder die
Shell noch die Tastenbelegung von Editora:

| Aktion | Linux und Windows | macOS |
| --- | --- | --- |
| Die Auswahl kopieren | Ctrl+Shift+C, Ctrl+Insert | ⌘C |
| Einfügen | Ctrl+Shift+V, Shift+Insert | ⌘V |
| [Suchen](#find-in-the-terminal) | Ctrl+Shift+F | ⌘F |
| [Zur vorherigen oder nächsten Eingabeaufforderung springen](#shell-integration) | Ctrl+Shift+Up, Ctrl+Shift+Down | ⌘↑, ⌘↓ |
| Nächster oder vorheriger Terminal-Tab | Ctrl+PageDown, Ctrl+PageUp | Ctrl+PageDown, Ctrl+PageUp |
| Den ausgewählten Tab nach rechts oder links verschieben | Ctrl+Shift+PageDown, Ctrl+Shift+PageUp | Ctrl+Shift+PageDown, Ctrl+Shift+PageUp |
| Im Verlauf eine Seite nach oben oder unten scrollen | Shift+PageUp, Shift+PageDown | Shift+PageUp, Shift+PageDown |
| Zum Anfang des Verlaufs oder zurück zur Eingabeaufforderung scrollen | Shift+Home, Shift+End | Shift+Home, Shift+End |

Die Verlaufstasten scrollen den Verlauf des Terminals. In einem Vollbildprogramm
wie vim oder less, das keinen Verlauf hat, gehen sie an das Programm.

### Programme, die mehr Tasten verlangen

Ein Terminal kann manche Tasten normalerweise nicht unterscheiden: Ctrl+I ist Tab, Ctrl+M ist Enter,
und Escape ist der Anfang jeder Alt-Taste. Programme, die das **kitty-Tastaturprotokoll**
kennen, etwa Neovim, Helix, fish und nushell, verlangen vom Terminal
eindeutige Tasten, und das Terminal von Editora liefert sie: Escape für sich allein,
Ctrl+I getrennt von Tab, Shift+Enter als eigene Taste und, wenn das Programm
es verlangt, Tastenwiederholungen und das Loslassen von Tasten. Einschalten müssen Sie nichts. Ein Programm, das
nicht danach fragt, und Ihre Shell an ihrer Eingabeaufforderung bekommen die üblichen Terminaltasten, und die
Anforderung eines Vollbildprogramms endet mit ihm.

### Alt und Option

Unter Linux und Windows ist Alt die Meta-Taste der Shell: Alt+B und Alt+F bewegen sich in readline
wortweise, wie `M-b` und `M-f`. Unter macOS tippt Option die Zeichen, die
Ihr Tastaturlayout darauf legt, etwa @ [ ] { } bei vielen Layouts. Schalten Sie
**Einstellungen → Terminal → Option-Taste als Meta (macOS)** ein, damit Option stattdessen die
Meta-Taste der Shell ist.

### Kopieren und Einfügen

Das eigene Kopieren und Einfügen des Terminals sind **Ctrl+Shift+C** und **Ctrl+Shift+V**
(**⌘C** und **⌘V** unter macOS) sowie **Ctrl+Insert** und **Shift+Insert** wie in
anderen Terminals. Einfaches Ctrl+C und Ctrl+V gehören der Shell. In einem Programm, das
die Maus liest, etwa htop, vim oder tmux, halten Sie **Shift**, um Text auszuwählen,
statt in das Programm zu klicken.

Text auswählen:

- **Ziehen** wählt aus. Die Auswahl endet an der Grenze zwischen Zeichen, die
  dem Zeiger am nächsten liegt, und was hervorgehoben ist, wird genau so kopiert.
- **Doppelklick** wählt ein Wort aus und **Dreifachklick** eine Zeile.
- **Über den oberen oder unteren Rand hinausziehen** scrollt den Verlauf des Terminals, während
  Sie auswählen; je weiter draußen der Zeiger ist, desto schneller scrollt er.
- **Alt+Ziehen** (**Option+Ziehen** unter macOS) wählt einen Spaltenblock aus, etwa
  eine Spalte von `ls -l`; er wird mit einer Zeile pro Reihe kopiert. Wo Ihr Desktop
  Fenster mit Alt+Ziehen verschiebt, wie GNOME und KDE, verwenden Sie **Ctrl+Alt+Ziehen**.
- Tippen hebt die Auswahl nicht auf, sodass Sie einen Befehl unter einer
  Auswahl der Ausgabe darüber tippen können. Die Auswahl verschwindet, wenn der Text darunter
  neu gezeichnet wird, und bleibt auf ihrem Text, wenn Sie die Größe des Terminals ändern.
- **Einstellungen → Terminal → Beim Auswählen kopieren** kopiert eine Auswahl in die Zwischenablage,
  sobald Sie sie treffen.

Unter Linux ist eine Auswahl auch die *primäre Auswahl*, die andere Linux-Apps
mit der mittleren Maustaste einfügen, und ein **Mittelklick** im Terminal fügt die
primäre Auswahl ein. Dafür werden `wl-copy` und `wl-paste` unter Wayland oder `xclip` bzw.
`xsel` unter X11 verwendet; ohne sie sowie unter macOS und Windows fügt ein Mittelklick
die Zwischenablage ein.

Das Rechtsklickmenü des Terminals hat Kopieren, Einfügen, Alles auswählen, Ausgabe des letzten
Befehls kopieren, Verlauf löschen, Neues Terminal hier und Suchen… sowie, auf einem Link, Link
öffnen und Linkadresse kopieren (siehe
[Dateien und Links öffnen](#open-files-and-links-from-the-output)). Verlauf
löschen verwirft den Verlauf und behält, was auf dem Bildschirm steht.

Ein Einfügen ist Text, nie Tastenanschläge: Steuerzeichen in der Zwischenablage werden
verworfen, sodass ein Einfügen weder von sich aus einen Befehl ausführen noch das Bracketed Paste von bash
vorzeitig beenden kann. Das Einfügen mehrerer Zeilen in ein Programm, das jede Zeile beim
Eintreffen ausführen würde, etwa `sh`, eine REPL oder eine ältere Remote-Shell, fragt zuerst nach, mit
**Abbrechen** als Standard. bash und zsh kennzeichnen ein Einfügen und fragen nie. **Nicht mehr
fragen** in der Frage schaltet **Einstellungen → Terminal → Einfügen mehrerer Zeilen
bestätigen** aus.

## Dateien und Links aus der Ausgabe öffnen

Halten Sie **Ctrl** (**⌘** unter macOS) und zeigen Sie auf einen Dateinamen, einen Pfad oder eine URL in der
Ausgabe des Terminals: Sie wird unterstrichen, wenn sie sich öffnen lässt. Klicken Sie, um sie zu öffnen:

- **Eine Datei** öffnet sich im Editor. Eine Position dahinter, wie Compiler, Test-Runner
  und Stacktraces sie ausgeben (`src/Main.java:42` oder
  `src/Main.java:42:7`), setzt den Cursor auf diese Zeile und Spalte.
- **Ein Ordner** wird im Projektbaum angezeigt.
- **Eine URL** (`http`, `https`, `ftp`, `ftps` oder `mailto`) öffnet sich in Ihrem Browser
  oder Ihrer Mail-App. Eine `file://`-URL wird als der Pfad behandelt, den sie nennt, auch eine,
  die diesen Computer nennt, wie `ls --hyperlink` sie schreibt.

Ein relativer Pfad wird gegen den aktuellen Ordner der Shell gelesen, daher funktioniert ein bloßer Name aus
`ls` oder ein Pfad aus `grep -n` so, wie er ausgegeben wird. Auf einem Host ist es ein Pfad auf dem
Host, und die Datei öffnet sich von dort. Nur ein Pfad, der existiert, wird
unterstrichen, sodass gewöhnliche Wörter nie zu Links werden. Auf einem Link hat das
Rechtsklickmenü des Terminals **Link öffnen**, das dasselbe tut wie der Klick, und
**Linkadresse kopieren**.

**Hyperlinks, die Programme ausgeben**, funktionieren genauso. Werkzeuge wie
`ls --hyperlink`, gcc und git können Text als Link auf eine Adresse ihrer
Wahl kennzeichnen (OSC-8-Hyperlinks); Ctrl+Klick öffnet diese Adresse. Ist der Text
nicht die Adresse selbst, zeigt das Daraufzeigen mit gehaltenem Ctrl zuerst die echte Adresse.
Nur `http`-, `https`-, `ftp`-, `mailto`- und `file`-Links öffnen sich.

Ein einfacher Klick öffnet nie einen Link: Er beginnt eine Auswahl oder geht an ein Programm
wie vim oder tmux, das die Maus liest.

## Benachrichtigungen und die Zwischenablage

**Benachrichtigungen.** Ein Programm kann eine Desktop-Benachrichtigung anfordern, wie es ein langer
Build oder Testlauf tut, wenn er fertig ist; Editora versteht die beiden gängigen
Formen, OSC 9 und OSC 777. Zum Beispiel:

```sh
make; printf '\e]777;notify;make;finished\a'
```

Der Tab der Benachrichtigung wird markiert, wenn Sie ihn nicht sehen, und die Benachrichtigung
erreicht Ihren Desktop, außer Sie sehen sich gerade dieses Terminal im fokussierten
Fenster an. Sie wird unter Linux mit `notify-send` angezeigt (oder direkt über den
Benachrichtigungsdienst des Desktops, wenn dieses Werkzeug nicht installiert ist), unter macOS mit der
Mitteilungszentrale und unter Windows als Toast. Ein Terminal sendet höchstens
eine Benachrichtigung alle zwei Sekunden; die übrigen markieren nur seinen Tab. Schalten Sie den
Desktop-Teil mit **Einstellungen → Terminal → Desktop-Benachrichtigungen** aus.

**Die Zwischenablage.** Ein Programm kann Text in Ihre Zwischenablage legen (OSC 52), so
kopieren tmux und Terminal-Editoren über SSH. Ein Programm kann die
Zwischenablage nie lesen: Eine solche Anfrage bleibt unbeantwortet. Schalten Sie das Schreiben mit **Einstellungen →
Terminal → Programme dürfen in die Zwischenablage kopieren** aus.

## Tippen über eine langsame Verbindung

Bei einer langsamen Verbindung zu einem Host erscheint, was Sie tippen, sofort und abgeblendet, bevor die
Shell es zurückgibt, und wird durch das echte Echo ersetzt, wenn es ankommt. Das ist die
**Vorausanzeige beim Tippen**. Sie beginnt erst, wenn Echos länger als 100 ms brauchen, daher ist eine Shell auf
diesem Computer nie betroffen, und sie hält sich aus Vollbildprogrammen wie
vim heraus. Schalten Sie sie mit **Einstellungen → Terminal → Vorausanzeige beim Tippen** aus.

## Programme in einem Terminal ausführen und debuggen

Programme, die auf den Bildschirm zeichnen, einzelne Tasten lesen oder nach einem Passwort fragen, brauchen
ein echtes Terminal, und das sind die Konsolen Ausführen und Debuggen nicht. Für diese:

- **Konsole: In einem Terminal-Tab ausführen** einer
  [Ausführungskonfiguration](/docs/run-debug#run-configurations) führt ihr Programm im Werkzeugfenster Terminal aus. Ein
  Schritt vor dem Start läuft weiterhin in der Konsole Ausführen.
- **Programm stattdessen in einem Terminal-Tab ausführen**, auf der Karte **Debuggte Programme**
  unter **Einstellungen → Debuggen**, tut dasselbe für ein Java-, Python- oder
  JavaScript-Programm, das Sie debuggen. Dafür muss **Das debuggte Programm in der
  Debug-Konsole ausführen (Programmeingabe)** daneben ebenfalls eingeschaltet sein (siehe
  [Programmeingabe](/docs/debugging#program-input-in-the-debug-console)). Die
  erste Zeile der Debug-Konsole nennt den Tab, in dem das Programm läuft.

Das Programm läuft dort, wo seine Konfiguration oder Datei läuft: auf diesem Computer, auf dem
Host des Projekts oder in seinem Container oder seiner WSL-Distribution. Sein Tab ist nach
der Konfiguration oder Datei benannt, und die Stopp-Schaltfläche und der
Streifen des Werkzeugfensters Ausführen folgen ihm. Die Umgebungsvariablen der Konfiguration haben Vorrang vor denen, die das
Login-Profil setzt, und ein Arbeitsordner, der nicht existiert, lässt den Lauf scheitern, wie
in der Konsole.

Endet das Programm, bleibt der Tab, mit dem, was es ausgegeben hat, und seinem Exit-Code in
der Ecke. Der nächste Lauf derselben Konfiguration nimmt den Platz dieses Tabs ein,
statt einen weiteren zu öffnen; ein noch laufender Lauf behält seinen Tab. Das Schließen des Tabs,
während das Programm noch läuft, fragt zuerst nach.

## Farben und Schrift

Das Terminal nimmt seine Farben aus dem aktiven
[Editor-Design](/docs/themes-fonts): Die Schlüsselwortfarbe des Designs wird das
Rot des Terminals, seine Zahlenfarbe das Blau und so weiter, mit der Hintergrund- und
Textfarbe des Editors dahinter und davor. Ein Designwechsel färbt
offene Terminals sofort neu.

Um dem Terminal eigene Farben zu geben, wählen Sie ein Schema unter **Einstellungen →
Terminal → Farbschema**. **Editor-Design**, die Standardeinstellung, ist das Verhalten oben. Die
anderen Optionen sind feste Terminal-Farbschemata, aufgelistet unter den Überschriften **Hell** und
**Dunkel**:

- **Editora Dark** und **Editora Light**: die Terminalfarben der Haupt-Designs des Editors,
  beibehalten, egal was der Editor zeigt
- **Solarized Dark** und **Solarized Light**
- **Dracula**
- **Nord**
- **Gruvbox Dark** und **Gruvbox Light**
- **One Half Dark** und **One Half Light**
- **Tango Dark** und **Tango Light**
- **Campbell**, der Standard von Windows Terminal

Ein Schema verwendet die sechzehn Farben, die seine Autoren veröffentlichen, sodass eine Shell so aussieht
wie in anderen Terminals mit diesem Schema. Es bleibt gleich, wenn Sie das
Editor-Design wechseln, sodass ein heller Editor neben einem dunklen Terminal stehen kann. Die Wahl eines
Schemas färbt offene Terminals sofort neu. Text, der vor dem Hintergrund eines Schemas zu blass ist,
wird gerade so weit abgedunkelt oder aufgehellt, dass er lesbar bleibt.

Die Schrift ist immer die des Editors. **Einstellungen → Terminal → Textgröße** setzt die
Größe des Terminals eigenständig; 0 behält die Größe des Editors. So oder so folgt das
Terminal dem Text-Zoom des Editors.

Die Symbole, die Werkzeuge wie `eza`, `lsd` und Powerline-Eingabeaufforderungen ausgeben, werden in einer
[Nerd Font](https://www.nerdfonts.com) gezeichnet: der Nerd-Font-Version der Editor-Schrift,
wenn Sie sie installiert haben, sonst Symbols Nerd Font, die mit
Editora kommt, sodass die Symbole erscheinen, ohne dass Sie etwas installieren. Ihre Symbole werden etwas
breiter als ein Zeichen gezeichnet, wie es die Nerd-Font-Versionen von Textschriften tun;
Powerline-Trennzeichen bleiben in Textgröße.

## Ein beschäftigtes Terminal schließen

Das Schließen eines Terminals, dessen Shell ein Programm ausführt, etwa einen Build oder einen
Server, fragt zuerst nach und nennt das Programm. **Abbrechen** ist der Standard; **Schließen**
beendet das Programm mit der Shell. Auf einem Host, in einem Container oder in WSL fragt Editora
diesen Rechner, welche Programme die Shell ausführt; antwortet der Rechner nicht
innerhalb weniger Sekunden, schließt sich der Tab ohne Nachfrage. Ein Tab, der ein
Programm aus Ausführen oder Debuggen ausführt, fragt genauso, solange das Programm läuft.

Das Schließen eines Fensters oder das Beenden von Editora fragt einmal für alle Terminals, in denen
Programme laufen, und listet jeden Tab und was darin läuft. Schalten Sie beide Fragen
mit **Einstellungen → Terminal → Vor dem Schließen eines Terminals fragen, in dem ein Programm
läuft** aus.

## Einstellungen

**Einstellungen → Terminal** (unter Sprachen & Werkzeuge) oder **Terminal: Einstellung
ändern…** (`terminal.changeSetting`), um eine aus der Palette zu wählen:

| Einstellung | Standard | Was sie tut |
| --- | --- | --- |
| Shell | (leer) | Die Shell, die auf diesem Computer gestartet wird, mit beliebigen Argumenten. Leer verwendet Ihre eigene Shell; siehe [Wo eine Shell startet](#where-a-shell-starts). |
| Shell-Integration | An | Startet bash und zsh mit der [Shell-Integration](#shell-integration) von Editora. |
| Vorausanzeige beim Tippen | An | Zeigt Getipptes, bevor eine langsame Shell es zurückgibt; siehe [Tippen über eine langsame Verbindung](#typing-over-a-slow-connection). |
| „Terminal hier öffnen“ verwendet das Systemterminal | Aus | Aus: [Terminal hier öffnen](#open-terminal-here) öffnet einen Tab im Werkzeugfenster Terminal. An: Es startet die Terminalanwendung Ihres Systems. |
| Farbschema | Editor-Design | Die Farben des Terminals. Editor-Design folgt dem Design des Editors; jede andere Wahl ist ein festes Farbschema. Siehe [Farben und Schrift](#colors-and-font). |
| Textgröße | 0 | Die Textgröße des Terminals, 6 bis 72. 0 verwendet die Größe des Editors. |
| Cursor | Block | Block, Unterstrich oder Strich. |
| Beim Glockenzeichen aufblinken | An | Lässt das Terminal aufblinken, wenn ein Programm die Glocke ertönen lässt, und markiert seinen Tab, wenn er nicht zu sehen ist. |
| Verlaufszeilen | 5.000 | Zeilen Verlauf, die über dem Bildschirm behalten werden, bis zu 50.000. Jedes Terminal kann etwa 1 MB pro 1.000 Zeilen belegen. |
| Befehle, die Editora erreichen | `tool.*, palette.show, search.everywhere, terminal.*` | Siehe [Tasten](#keys). |
| Option-Taste als Meta (macOS) | Aus | An: Option+Taste ist die Meta-Taste der Shell. Aus: Option tippt die Zeichen Ihres Layouts. Siehe [Alt und Option](#alt-and-option). |
| Einfügen mehrerer Zeilen bestätigen | An | Fragt vor dem Einfügen mehrerer Zeilen in ein Programm, das jede sofort ausführen würde; siehe [Kopieren und Einfügen](#copy-and-paste). |
| Beim Auswählen kopieren | Aus | Kopiert eine Auswahl in die Zwischenablage, sobald sie getroffen wird; siehe [Kopieren und Einfügen](#copy-and-paste). |
| Programme dürfen in die Zwischenablage kopieren | An | Programme dürfen Text in die Zwischenablage legen (OSC 52); siehe [Benachrichtigungen und die Zwischenablage](#notifications-and-the-clipboard). |
| Desktop-Benachrichtigungen | An | Die Benachrichtigung eines Programms erreicht den Desktop und markiert zudem seinen Tab; siehe [Benachrichtigungen und die Zwischenablage](#notifications-and-the-clipboard). |
| Vor dem Schließen eines Terminals fragen, in dem ein Programm läuft | An | Siehe [Ein beschäftigtes Terminal schließen](#closing-a-busy-terminal). |

Farbschema, Textgröße, Cursor, Glocke, Vorausanzeige beim Tippen, die Befehlsliste, die Option-Taste, die
Frage beim Einfügen, Beim Auswählen kopieren, die Schalter für Zwischenablage und Benachrichtigungen und die
Frage beim Schließen gelten für offene Terminals. Shell, Shell-Integration
und Verlaufszeilen gelten ab dem nächsten geöffneten Terminal.

## Bekannte Einschränkungen

- **Eingabeaufforderungen, die für dunkle Terminals gebaut sind, sind in hellen Designs schwer zu lesen.** Manche
  Prompt-Designs, etwa *agnoster* von Oh My Bash, zeichnen Text in der Standardfarbe
  auf einem schwarzen Segment, was unter einem hellen Editor-Design dunkel auf dunkel ist.
  Keine Terminalpalette behebt das; verwenden Sie ein Prompt-Design, das zu hellen
  Hintergründen passt, ein dunkles Editor-Design oder ein dunkles
  [Terminal-Farbschema](#colors-and-font).
- Ohne [Shell-Integration](#shell-integration) (eine andere Shell, eine bash oder
  zsh unter Windows wie Git Bash, eine Shell-Einstellung mit eigenen Argumenten
  oder die Einstellung ausgeschaltet) liest Editora den aktuellen Ordner einer Shell nur unter Linux und macOS.
  Unter Windows folgen die Tab-Titel dann nicht dem Ordner, und nur absolute Pfade
  und URLs in der Ausgabe werden zu Links, keine relativen Pfade. Ein Terminal auf einem Host
  braucht für den Ordner überhaupt die Shell-Integration.
- Das eigene `/bin/bash` von macOS ist Version 3.2, die nicht markieren kann, wo die Ausgabe eines Befehls
  beginnt: Ausgabe des letzten Befehls kopieren braucht zsh oder bash 4.4 oder neuer.
- Die Suche findet Treffer innerhalb einer Bildschirmzeile. Text, der in die nächste
  Zeile umgebrochen ist, sind für sie zwei Zeilen.
- Shells überleben Editora nicht: Ein beim nächsten Start wieder geöffnetes Terminal hat neue
  Shells, ohne die Ausgabe der alten.

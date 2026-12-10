---
title: Vim-Modus
description: "Das modale Bearbeiten von Vim über jeder Tastenbelegung, mit seinen Bewegungen, Operatoren, Registern, Makros und seiner Befehlszeile."
source: 5ad622c9f7f1
---

Der Vim-Modus gibt Editora das modale Bearbeiten von Vim: Normal-, Einfüge- und Visual-Modus,
Operatoren mit Bewegungen und Textobjekten, Zähler, Register, `.`, Makros und die
`:`-Befehlszeile. Er läuft über der Tastenbelegung, die Sie verwenden, sodass alles, was Vim nicht
beansprucht, etwa die Befehlspalette, die Suche in Dateien und die Werkzeugfenster, die Kürzel der
Tastenbelegung behält.

**Der Vim-Modus ist im Alpha-Stadium.** Er ist neu: Er wird gegen Neovim geprüft, hat aber
noch Ecken und Kanten und Lücken (am Ende dieser Seite aufgeführt). Bitte melden Sie, was
nicht funktioniert oder sich anders als Vim verhält.

## Einschalten

- Wählen Sie auf der Karte für den ersten Start auf der Willkommensseite **Vim (Alpha)**. Das schaltet den Vim-Modus
  über der VS-Code-Tastenbelegung ein.
- Oder schalten Sie **Einstellungen → Tastenbelegungen → Vim → Vim-Modus** ein, über der Tastenbelegung, die
  darüber ausgewählt ist.
- Oder führen Sie **Tastenbelegung: Vim-Modus ein/aus (Alpha)** (`vim.toggleVimMode`) aus der Palette aus.

Solange er an ist, zeigt das linke Ende der Statusleiste den Modus (`NORMAL`,
`INSERT`, `VISUAL`, …), den Befehl, den Sie halb getippt haben, und
`recording @a`, während `q` aufzeichnet. Im Normal-Modus ist der Cursor ein Block über dem
Zeichen, auf dem er steht. Klicken Sie auf den Modus, um die Vim-Einstellungen zu öffnen.

Der Vim-Modus funktioniert im Text des aktiven Editors, in beiden Hälften einer Teilung,
in den eigenen Textfeldern von Editora (siehe [Textfelder](#text-fields)) und in den
Listen und Bäumen der Werkzeugfenster (siehe [Werkzeugfenster](#tool-windows)). Das Terminal und die
Karten der Projektkarte behalten ihre eigenen Tasten. In einem schreibgeschützten
Dokument können Sie sich bewegen, es aber nicht ändern.

## Was er kann

Die Engine wird gegen Neovim geprüft: Jeder Fall ihrer Testsuite wurde
durch Neovim 0.10 geschickt, und Editora muss mit demselben Text, Cursor und Modus enden.

- **Modi:** Normal, Einfügen, Ersetzen (`R`), Visual zeichenweise (`v`), zeilenweise
  (`V`) und als Block (`Ctrl+V`) sowie die Befehlszeile. `Ctrl+O` im Einfüge-Modus
  führt einen Befehl des Normal-Modus aus.
- **Zähler und Register:** `3dw`, `d3w`, `2"ayy`, das unbenannte Register, `a`–`z`
  (`A`–`Z` hängen an), `0`–`9`, `-`, `_` (verwerfen) sowie `+` / `*` für die
  Zwischenablage des Systems. `:set clipboard=unnamedplus` macht die Zwischenablage zum Standard.
- **Operatoren:** `d`, `c`, `y`, `>`, `<`, `g~`, `gu`, `gU`, `gc` (kommentieren,
  über „Kommentar umschalten“ von Editora), `gq` (umbrechen, über „Bereich umbrechen“), `=`
  (neu einrücken, über „Zeilen neu einrücken“) und die verdoppelten Formen (`dd`, `yy`, `cc`,
  `>>`, `gcc`, `gUU`, `==`).
- **Bewegungen:** `h j k l`, `w b e ge` und ihre WORD-Formen, `0 ^ $ g_ |`,
  `f F t T ; ,`, `gg G`, `{ }`, `( )`, `%` (und `50%`), `H M L`, `+ - _`,
  Marken mit `` ` `` und `'` sowie Suchen mit `/`, `?`, `n`, `N`, `*`, `#`.
- **Textobjekte:** `iw aw iW aW`, Sätze `is as`, Absätze `ip ap`,
  Klammern `i( a( i[ a[ i{ a{ i< a<` (und `ib`, `iB`), Anführungszeichen
  `` i" a" i' a' i` a` `` und Tags `it at`.
- **Bearbeitungen:** `x X s S C D Y`, `p P gp gP`, `J gJ`, `r`, `~`, `o O`,
  `i a I A gi gI`, `Ctrl+A` / `Ctrl+X` auf Zahlen, `u` und `Ctrl+R` sowie `.`.
- **Visual-Modus:** jeder Operator, `o` zum Wechseln der Enden, `gv` zum erneuten Auswählen,
  `p` zum Ersetzen der Auswahl, `r`, `J`, `u` / `U` / `~`, `Ctrl+A` und
  `g Ctrl+A` und, bei einem Block, `I`, `A` (mit `$`) und `c`, die auf jeder Zeile tippen.
- **Makros:** `qa` … `q`, `@a`, `@@`, ein Zähler, `@:` für die letzte Befehlszeile.
- **Scrollen und Faltungen:** `Ctrl+D Ctrl+U Ctrl+F Ctrl+B Ctrl+E Ctrl+Y`,
  `zz zt zb` sowie `zo zc za zR zM` auf den Faltungen von Editora.
- **In Editora hinein:** `gd` geht zur Definition, `gr` listet Referenzen auf, `K`
  zeigt den Hover, `gR` benennt um, `[d` und `]d` springen zwischen Problemen, `gf` öffnet
  die Datei, deren Name unter dem Cursor steht, `gt` / `gT` wechseln Tabs, und `Ctrl+O` /
  `Ctrl+I` gehen zurück und vorwärts durch die Stellen, von denen Sie gesprungen sind.

Rückgängig ist das des Editors: Eine Einfügesitzung oder eine Änderung im Normal-Modus ist
ein Rückgängig-Schritt, und das Dokument ist wieder unverändert, wenn Sie bis zu dem Punkt rückgängig machen, an dem Sie
gespeichert haben. Im Einfüge-Modus tippt der Editor wie immer, mit automatischer Einrückung,
schließenden Klammern, Snippets und Vervollständigung. Escape schließt zuerst eine offene
Vervollständigungsliste und verlässt beim zweiten Mal den Einfüge-Modus.

## Die Befehlszeile

`:` öffnet sie in der Statusleiste. `Up` und `Down` (oder `Ctrl+P` und `Ctrl+N`) gehen
durch ihren Verlauf, `Tab` vervollständigt den Namen eines Befehls, und `Ctrl+R` gefolgt von
einem Register fügt dieses Register ein. `Left`, `Right`, `Home` und `End` (oder
`Ctrl+B` und `Ctrl+E`) bewegen den Cursor, der als dünner Strich erscheint, sobald er nicht mehr
am Ende steht; Tippen, `Backspace`, `Delete`, `Ctrl+W` und `Ctrl+U` wirken an ihm. Ein Bereich steht vorn, wie in Vim: `%`, `.`, `$`, Zeilennummern, `'a`,
`'<,'>` für die Visual-Auswahl, `/pattern/` und Versätze wie `.,+3`.

| Befehl | Wirkung |
| --- | --- |
| `:w`, `:wa`, `:q`, `:wq`, `:x`, `:qa`, `ZZ`, `ZQ` | Speichern, alle speichern, den Tab schließen, beenden (nach ungespeicherten Dateien wird gefragt, wie in Editora) |
| `:e file`, `:e!`, `:enew`, `:sp`, `:vs` | Eine Datei öffnen, zurücksetzen, eine neue Datei, den Editor teilen |
| `:s/pat/rep/flags`, `:&`, `:&&`, `&` | Ersetzen, mit den Flags `g`, `c`, `i`, `I`, `n`, `e` und `&` |
| `:g/pat/cmd`, `:v/pat/cmd` | Einen Befehl auf jeder Zeile ausführen, die passt (oder nicht passt) |
| `:d`, `:y`, `:m`, `:t` / `:co`, `:j`, `:>`, `:<`, `:pu` | Zeilenbefehle |
| `:sort`, `:sort n`, `:sort u`, `:sort!` | Zeilen sortieren |
| `:norm keys` | Tasten des Normal-Modus auf jeder Zeile des Bereichs ausführen |
| `:noh`, `:set` | Die Suchhervorhebung löschen; eine Option setzen |
| `:cmd edit.toggleComment` | Einen beliebigen Editora-Befehl über seine ID ausführen |

Muster verwenden die Syntax von Vim, für Java übersetzt: `\(…\)` gruppiert, `\|`, `\+`,
`\=`, `\{n,m}`, `\<` und `\>`, `\v` für „very magic“, `\c` und `\C`. In einer
Ersetzung ist `&` der Treffer, `\1` eine Gruppe und `\r` ein Zeilenumbruch. Eine Suche
kann einen Versatz tragen (`/foo/e`, `/foo/+1`).

Mit dem Flag `c` fragt `:s` bei jedem Treffer einzeln nach. Der Treffer wird ausgewählt,
und die Statusleiste fragt `replace with … (y/n/a/q/l/^E/^Y)?`: `y` ersetzt ihn,
`n` lässt ihn stehen, `a` ersetzt ihn und alle übrigen, `l` ersetzt ihn und hört auf, und
`q` oder `Esc` hört auf. `Ctrl+E` und `Ctrl+Y` scrollen. Jede Ersetzung ist ein eigener
Rückgängig-Schritt, wie in Vim. Innerhalb von `:g` kann es nicht laufen.

`:set` kennt `ignorecase`, `smartcase`, `hlsearch`, `incsearch`, `wrapscan`,
`clipboard`, `timeoutlen`, `surround`, `number` und `wrap` (die letzten beiden sind
die Zeilennummern und der Zeilenumbruch von Editora).

`:registers` listet die Register auf, die etwas enthalten; wählen Sie eines, um es hinter
dem Cursor einzufügen. `:marks` listet die Marken auf; wählen Sie eine, um zu ihr zu springen. Marken behalten ihre
Zeile und Spalte wie die von Vim: Darüber hinzugefügte oder gelöschte Zeilen verschieben eine Marke, und eine
Marke geht mit ihrer Zeile, wenn die Zeile gelöscht wird.

![Shelf.java im Vim-Modus mit drei im zeilenweisen Visual-Modus ausgewählten Zeilen und der Befehlszeile in der Statusleiste mit :'<,'>s/total/sum/g](/screenshots/docs/vim-mode.png "Eine Ersetzung über einer zeilenweisen Visual-Auswahl, auf der Befehlszeile getippt.")

## Ihre vimrc

Der Vim-Modus liest `vimrc` im Konfigurationsordner von Editora (`~/.editora/vimrc`).
**Tastenbelegung: vimrc des Vim-Modus bearbeiten** (`vim.editVimrc`) öffnet sie und schreibt beim ersten Mal
eine Startversion mit Beispielen. Sie wird gelesen, wenn der Vim-Modus startet, und
erneut, wenn Sie nach dem Speichern den Tab wechseln; **Tastenbelegung: vimrc des Vim-Modus neu
laden** liest sie sofort, ebenso `:source $MYVIMRC`.

```vim
let mapleader = "\<Space>"
nnoremap <leader>w :w<CR>
nnoremap <leader>p <Action>(palette.show)
nnoremap <leader>f <Cmd>nav.gotoFile<CR>
inoremap jk <Esc>
cnoremap <C-a> <Home>
set ignorecase smartcase
source ~/.vimrc
```

- **Zuordnungen:** `map`, `noremap` und ihre Formen `n`, `v`, `x`, `o`, `i` und `c`
  (Befehlszeile), `map!` und `noremap!` (Einfüge-Modus und Befehlszeile),
  `unmap` und `mapclear` in denselben Formen, `<leader>`, `<Nop>` sowie
  `<silent>`, `<buffer>` und `<nowait>`, die angenommen werden und sonst nichts bewirken.
  Eine Taste, die eine längere Zuordnung beginnt, wartet auf den Rest, bis zu `timeoutlen`
  (eine Sekunde), und der Hinweis unten im Fenster listet auf, was folgen kann:
  Drücken Sie `<Space>` und warten Sie, um Ihre Leader-Zuordnungen zu sehen.
- **Die Befehle von Editora:** `<Action>(id)` wie in IdeaVim oder `<Cmd>id<CR>`. Die
  Seite [Befehle](/commands) listet jeden Befehl mit seiner ID auf.
- **`<expr>`-Zuordnungen und `let`:** Die rechte Seite einer `<expr>`-Zuordnung
  ist ein Ausdruck, und sein Wert sind die Tasten. Zum Beispiel
  `nnoremap <expr> j v:count ? 'j' : 'gj'` und `nnoremap <expr> n 'Nn'[v:searchforward]`.
  Ausdrücke kennen Zahlen und Zeichenketten (mit `"\<Esc>"` für eine Taste), `?:`,
  `&&`, `||`, Vergleiche einschließlich `=~`, Arithmetik, `.` und `..`, Indizierung
  und Slicing, `v:count`, `v:count1`, `v:searchforward`, `v:register`, Optionen
  (`&ignorecase`) und mit `let g:name = …` gesetzte Variablen. Die Funktionen sind
  `mode()`, `col()`, `line()`, `getline()`, `getcmdtype()`, `getcmdline()`,
  `getcmdpos()`, `expand('%')` (sowie `%:p`, `%:t`, `%:h`, `<cword>`), `has()`,
  `exists()`, `len()`, `empty()`, `toupper()`, `tolower()`, `repeat()` und ein
  paar weitere. Eigene Vimscript-Funktionen (`function!`) werden nicht gelesen.
- **Eine Datei für jeden Editor:** Zeilen, die der Vim-Modus nicht verwenden kann, werden übersprungen und
  einmal im Nachrichtenprotokoll gezählt; Plug-in- und Anzeigezeilen (`Plug`,
  `syntax`, `colorscheme`, `autocmd`, …) werden stillschweigend übergangen. Zeilen innerhalb von
  `if has('editora')` (oder `has('ide')` von IdeaVim) werden gelesen, andere `if`-Blöcke
  nicht, sodass `if has('nvim')`-Abschnitte Neovim gehören.

## Surround und Fenster

Die Befehle von vim-surround sind eingebaut (`:set nosurround` schaltet sie aus):

| Tasten | Wirkung |
| --- | --- |
| `ysiw)` | Ein Wort mit `(` `)` umgeben; `ys` nimmt jede Bewegung und jedes Textobjekt |
| `yss]` | Den Text der Zeile umgeben |
| `cs"'` | Das umgebende `"` in `'` ändern |
| `cst<em>` | Das umgebende Tag in `<em>` ändern |
| `ds(` | Die umgebenden runden Klammern löschen, samt den Leerzeichen darin |
| `S"` im Visual-Modus | Die Auswahl umgeben (in `V` auf eigenen Zeilen) |

`(`, `[` und `{` umgeben mit einem Leerzeichen innen, `)`, `]`, `}` (oder `b`, `r`,
`B`) ohne; `<` oder `t` fragt nach einem Tag.

`Ctrl+W` gefolgt von `s` oder `v` teilt den Editor, `w`, `p` oder `h j k l`
wechselt in die andere Hälfte, `q` oder `c` schließt die Teilung, und `o` behält nur diese
eine. `Ctrl+W` gehört im Normal-Modus Editora, bis Sie es unter
**Einstellungen → Tastenbelegungen → Vim** an Vim geben.

## Mehrere Cursor

Mit mehreren Cursorn (hinzugefügt mit `Alt`+Klick, **Cursor oberhalb/unterhalb hinzufügen** oder
**Alle Vorkommen auswählen**) läuft ein Befehl des Normal-Modus an jedem Cursor:

- `x`, `dw`, `ciw`, `yss)`, ein Zähler, ein Register oder `.` wirken an jedem Cursor, und
  `u` macht sie alle auf einmal rückgängig.
- Ein Befehl, der den Einfüge-Modus startet (`A`, `o`, `cw`), tippt an jedem Cursor, und
  `Esc` setzt jeden Cursor um ein Zeichen zurück, wie es Vim tut. Ein zweites `Esc`
  lässt einen Cursor übrig.
- Der Visual-Modus, die `:`-Befehlszeile, die Suche mit `/` und `?`, Rückgängig und
  das Aufzeichnen eines Makros betreffen das Fenster, nicht einen Cursor. Sie laufen einmal, am
  primären Cursor, und die anderen Cursor verschwinden.
- Ein Yank an mehreren Cursorn behält den Text des letzten im Register.

## Textfelder

Ein Textfeld zum Schreiben, etwa die Commit-Nachricht, der Text eines Pull Requests oder einer
Notiz oder die Eingabe für den Agenten, hat ebenfalls die Modi von Vim. Es startet im Einfüge-Modus,
sodass Sie gleich tippen können. `Esc` wechselt in den Normal-Modus, in dem der Text
leicht eingefärbt wird, und die Statusleiste zeigt den Modus, solange das Feld die
Tastatur hat. Ist nichts halb getippt, tut ein zweites `Esc`, was es ohne
Vim tut (schließt den Dialog), und `Tab` springt weiterhin zum nächsten Steuerelement. `u` ist das
eigene Rückgängig des Felds. Register, Optionen und die Zuordnungen Ihrer vimrc sind die des Editors.
Befehle, die auf Dateien wirken, etwa `:w`, tun dort nichts.

Ein einzeiliges Feld, etwa die Suche, die Befehlspalette oder eine Abfrage, hat keine
Modi. Es bekommt die Bearbeitungstasten der Befehlszeile von Vim: `Ctrl+W` löscht das
Wort vor dem Cursor, `Ctrl+U` alles davor, `Ctrl+H` ein Zeichen,
und `Ctrl+R` gefolgt von einem Registernamen fügt dieses Register ein. Jede davon wirkt
nur, solange die Tabelle für den Einfüge-Modus unten diese Taste Vim gibt. Jede andere Taste
tippt wie gewohnt.

## Werkzeugfenster

In der Liste, dem Baum oder der Tabelle eines Werkzeugfensters, etwa dem Projektbaum, „Struktur“,
„Lesezeichen“, „Probleme“ oder dem Git-Verlauf, bewegen die Bewegungen von Vim die Auswahl:

| Tasten | Wirkung |
|------|------|
| `j` / `k` | Eine Zeile nach unten / oben, mit Zähler (`5j`) |
| `h` / `l` | In einem Baum: einklappen oder zum übergeordneten Element / ausklappen oder hineingehen |
| `gg` / `G` | Die erste / letzte Zeile; `5G` Zeile 5 |
| `Ctrl+D` / `Ctrl+U` | Eine Seite nach unten / oben |
| `o` | Die Zeile öffnen, wie es `Enter` tut |
| `/` | Zum Filterfeld des Werkzeugfensters gehen, wenn es eines hat |

Jede Taste tut, was die entsprechende Pfeiltaste oder `Enter` in diesem Werkzeugfenster tut,
daher gilt seine eigene Behandlung weiterhin. Jede andere Taste gehört dem Werkzeugfenster, wie
ohne Vim, und `Esc` verwirft einen halb getippten Zähler.

## Sneak und easymotion

vim-sneak und vim-easymotion sind eingebaut und aus, bis Sie sie einschalten, wie
in IdeaVim. Verwenden Sie `:set sneak` und `:set easymotion`, oder behalten Sie die Zeilen
`Plug 'justinmk/vim-sneak'` und `Plug 'easymotion/vim-easymotion'` Ihrer vimrc,
die sie einschalten.

- **Sneak:** `s` und zwei Zeichen springen dorthin, wo sie als Nächstes vorkommen, und `S` dorthin,
  wo sie zuvor vorkamen. Es funktioniert über Zeilen hinweg, ein Zähler wählt einen späteren Treffer, und
  die Suche beachtet Groß- und Kleinschreibung, wie die Vorgabe von vim-sneak. `;` und `,` wiederholen den
  letzten Sneak (bis zu einem `f` oder `t`), und `s` gefolgt von `Enter` tut es erneut. Nach einem
  Operator ist es `z` / `Z` (`dzab` löscht bis `ab`), und im Visual-Modus
  `s` / `Z`. Solange es an ist, sind `s` und `S` nicht mehr die Ersetzungsbefehle
  von Vim; verwenden Sie `cl` und `cc`.
- **easymotion:** `<leader><leader>` gefolgt von `w`, `b`, `e`, `ge`, `W`, `B`,
  `E` oder `gE` beschriftet jedes sichtbare Wort (**Gehe zu: AceJump-Wort**). `j` oder `k`
  beschriftet jede sichtbare Zeile, und `f`, `F`, `t`, `T` oder `s` fragt zuerst nach einem
  Zeichen. Tippen Sie eine Beschriftung, um zu springen. Die Beschriftungen decken den ganzen sichtbaren
  Text ab, nicht nur eine Richtung, und sie folgen keinem Operator.

## Control-Tasten

Manche Control-Tasten bedeuten für Vim etwas anderes als für Ihre Tastenbelegung: `Ctrl+D`
scrollt in Vim und fügt in VS Code den nächsten Treffer hinzu, `Ctrl+P` bewegt in Vim nach oben und
öffnet in den meisten Editoren Dateien. **Einstellungen → Tastenbelegungen → Vim** listet jede Control-Taste
auf, die der Vim-Modus kennt, für den Normal-Modus und für den Einfüge-Modus, und lässt Sie jede
einzelne Vim oder Editora geben; **Tastenbelegung: Ctrl-Taste für Vim festlegen…** (`vim.setControlKey`)
tut dasselbe aus der Palette. Eine Editora gegebene Taste tut, was die Tastenbelegung
darüber ihr zuordnet.

Die Vorgaben geben Vim die Tasten, nach denen seine Benutzer greifen, ohne nachzudenken:
Scrollen, Wiederherstellen, die Sprungliste, Hoch- und Herunterzählen, Blockauswahl und,
im Einfüge-Modus, das Löschen des Worts oder der Zeile vor dem Cursor. Sie lassen
Editora das Kopieren (`Ctrl+C`), die Befehlspalette und Dateien (`Ctrl+P`), `Ctrl+G`,
`Ctrl+N`, `Ctrl+H` und `Ctrl+W` des Normal-Modus. Alt- und ⌘-Kürzel bleiben immer
bei Editora.

## Was noch fehlt

- Der Beschriftungsmodus von Sneak, easymotion nach einem Operator und eigene Vimscript-Funktionen
  (`function!`), Listen und Dictionaries.
- `=` in Python und reinem Text.
- In Textfeldern: Blockauswahlen (ein Feld hat eine Auswahl), die Suchhervorhebung
  und `:`-Befehle, die auf Dateien wirken.
- Die Lua-Plug-ins von Neovim, die außerhalb des Umfangs liegen.

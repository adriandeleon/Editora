---
title: Vim-modus
description: "De modale bewerking van Vim bovenop elk sneltoetsenschema, met zijn bewegingen, operatoren, registers, macro's en opdrachtregel."
source: 5ad622c9f7f1
---

Vim-modus geeft Editora de modale bewerking van Vim: de modi normaal, invoegen en visueel,
operatoren met bewegingen en tekstobjecten, aantallen, registers, `.`, macro's en de
`:`-opdrachtregel. Het draait bovenop het sneltoetsenschema dat je gebruikt, dus alles wat Vim niet
overneemt, zoals het opdrachtpalet, Zoeken in bestanden en toolvensters, houdt de
toetscombinaties van het sneltoetsenschema.

**Vim-modus is alfa.** Het is nieuw: het wordt getoetst aan Neovim, maar het heeft
ruwe randjes en gaten (opgesomd aan het eind van deze pagina). Meld alsjeblieft wat
stukgaat of zich anders gedraagt dan Vim.

## Aanzetten

- Kies op de kaart voor de eerste start op de Welkomstpagina **Vim**. Dat zet Vim-modus aan
  bovenop het VS Code-sneltoetsenschema.
- Of zet **Instellingen → Sneltoetsenschema's → Vim → Vim-modus** aan, bovenop het sneltoetsenschema dat
  erboven is geselecteerd.
- Of voer **Sneltoetsenschema: Vim-modus in-/uitschakelen (alfa)** (`vim.toggleVimMode`) uit vanuit het palet.

Zolang het aan staat, toont het linkeruiteinde van de statusbalk de modus (`NORMAL`,
`INSERT`, `VISUAL`, …), de opdracht die je half hebt getypt, en
`recording @a` terwijl `q` opneemt. In de normale modus is de cursor een blok over het
teken waarop hij staat. Klik op de modus om de instellingen van Vim te openen.

Vim-modus werkt in de tekst van de actieve editor, in beide helften van een splitsing,
in de eigen tekstvelden van Editora (zie [Tekstvelden](#text-fields)), en in de lijsten en bomen van
toolvensters (zie [Toolvensters](#tool-windows)). De terminal en de
kaarten van de Projectkaart houden hun eigen toetsen. In een alleen-lezen
document kun je je verplaatsen, maar niets wijzigen.

## Wat het doet

De engine wordt getoetst aan Neovim: elk geval in de testsuite is uitgevoerd
in Neovim 0.10, en Editora moet eindigen met dezelfde tekst, cursor en modus.

- **Modi:** normaal, invoegen, vervangen (`R`), visueel per teken (`v`), per regel
  (`V`) en per blok (`Ctrl+V`), en de opdrachtregel. `Ctrl+O` in de invoegmodus
  voert één opdracht van de normale modus uit.
- **Aantallen en registers:** `3dw`, `d3w`, `2"ayy`, het naamloze register, `a`–`z`
  (`A`–`Z` voegen toe), `0`–`9`, `-`, `_` (weggooien), en `+` / `*` voor het
  klembord van het systeem. `:set clipboard=unnamedplus` maakt het klembord de standaard.
- **Operatoren:** `d`, `c`, `y`, `>`, `<`, `g~`, `gu`, `gU`, `gc` (commentaar,
  via Commentaar in-/uitschakelen van Editora), `gq` (opvullen, via Gebied opvullen), `=`
  (opnieuw inspringen, via Regels opnieuw laten inspringen), en de verdubbelde vormen (`dd`, `yy`, `cc`,
  `>>`, `gcc`, `gUU`, `==`).
- **Bewegingen:** `h j k l`, `w b e ge` en hun WORD-vormen, `0 ^ $ g_ |`,
  `f F t T ; ,`, `gg G`, `{ }`, `( )`, `%` (en `50%`), `H M L`, `+ - _`,
  markeringen met `` ` `` en `'`, en zoeken met `/`, `?`, `n`, `N`, `*`, `#`.
- **Tekstobjecten:** `iw aw iW aW`, zinnen `is as`, alinea's `ip ap`,
  haakjes `i( a( i[ a[ i{ a{ i< a<` (en `ib`, `iB`), aanhalingstekens
  `` i" a" i' a' i` a` ``, en tags `it at`.
- **Bewerkingen:** `x X s S C D Y`, `p P gp gP`, `J gJ`, `r`, `~`, `o O`,
  `i a I A gi gI`, `Ctrl+A` / `Ctrl+X` op getallen, `u` en `Ctrl+R`, en `.`.
- **Visuele modus:** elke operator, `o` om van uiteinde te wisselen, `gv` om opnieuw te selecteren,
  `p` om de selectie te vervangen, `r`, `J`, `u` / `U` / `~`, `Ctrl+A` en
  `g Ctrl+A`, en, op een blok, `I`, `A` (met `$`) en `c` die op elke regel typen.
- **Macro's:** `qa` … `q`, `@a`, `@@`, een aantal, `@:` voor de laatste opdrachtregel.
- **Scrollen en vouwen:** `Ctrl+D Ctrl+U Ctrl+F Ctrl+B Ctrl+E Ctrl+Y`,
  `zz zt zb`, en `zo zc za zR zM` op de vouwgebieden van Editora.
- **Naar Editora:** `gd` gaat naar de definitie, `gr` toont verwijzingen, `K`
  toont de hover, `gR` hernoemt, `[d` en `]d` gaan tussen problemen heen en weer, `gf` opent
  het bestand waarvan de naam onder de cursor staat, `gt` / `gT` wisselen van tabblad, en `Ctrl+O` /
  `Ctrl+I` gaan terug en vooruit door de plekken vanwaar je bent gesprongen.

Ongedaan maken is dat van de editor zelf: één invoegsessie, of één wijziging in de normale modus, is
één stap ongedaan maken, en het document is weer ongewijzigd als je terug ongedaan maakt tot waar je
het hebt opgeslagen. In de invoegmodus typt de editor zoals altijd, met automatisch inspringen,
sluitende haakjes, fragmenten en aanvullen. Escape sluit eerst een aanvullijst die
open is, en verlaat de invoegmodus de tweede keer.

## De opdrachtregel

`:` opent hem in de statusbalk. `Up` en `Down` (of `Ctrl+P` en `Ctrl+N`) gaan
door de geschiedenis, `Tab` vult de naam van een opdracht aan, en `Ctrl+R` gevolgd door
een register voegt dat register in. `Left`, `Right`, `Home` en `End` (of
`Ctrl+B` en `Ctrl+E`) verplaatsen de cursor, die als een dun streepje verschijnt zodra hij niet meer
aan het eind staat; typen, `Backspace`, `Delete`, `Ctrl+W` en `Ctrl+U` werken op die plek. Een bereik komt eerst, zoals in Vim: `%`, `.`, `$`, regelnummers, `'a`,
`'<,'>` voor de visuele selectie, `/pattern/`, en verschuivingen zoals `.,+3`.

| Opdracht | Doet |
| --- | --- |
| `:w`, `:wa`, `:q`, `:wq`, `:x`, `:qa`, `ZZ`, `ZQ` | Opslaan, alles opslaan, het tabblad sluiten, afsluiten (naar niet-opgeslagen bestanden wordt gevraagd, zoals in Editora) |
| `:e file`, `:e!`, `:enew`, `:sp`, `:vs` | Een bestand openen, terugdraaien, een nieuw bestand, de editor splitsen |
| `:s/pat/rep/flags`, `:&`, `:&&`, `&` | Vervangen, met de vlaggen `g`, `c`, `i`, `I`, `n`, `e` en `&` |
| `:g/pat/cmd`, `:v/pat/cmd` | Een opdracht uitvoeren op elke regel die overeenkomt (of niet) |
| `:d`, `:y`, `:m`, `:t` / `:co`, `:j`, `:>`, `:<`, `:pu` | Regelopdrachten |
| `:sort`, `:sort n`, `:sort u`, `:sort!` | Regels sorteren |
| `:norm keys` | Toetsen van de normale modus uitvoeren op elke regel van het bereik |
| `:noh`, `:set` | De zoekmarkering wissen; een optie instellen |
| `:cmd edit.toggleComment` | Elke opdracht van Editora uitvoeren via haar id |

Patronen gebruiken de syntaxis van Vim, vertaald voor Java: `\(…\)`-groepen, `\|`, `\+`,
`\=`, `\{n,m}`, `\<` en `\>`, `\v` voor "very magic", `\c` en `\C`. In een
vervanging is `&` de overeenkomst, `\1` een groep en `\r` een regeleinde. Een zoekopdracht
kan een verschuiving hebben (`/foo/e`, `/foo/+1`).

Met de vlag `c` vraagt `:s` per overeenkomst wat er moet gebeuren. De overeenkomst wordt geselecteerd,
en de statusbalk vraagt `replace with … (y/n/a/q/l/^E/^Y)?`: `y` vervangt hem,
`n` laat hem staan, `a` vervangt hem en alle volgende, `l` vervangt hem en stopt, en
`q` of `Esc` stopt. `Ctrl+E` en `Ctrl+Y` scrollen. Elke vervanging is een eigen
stap ongedaan maken, zoals in Vim. Het kan niet binnen `:g` worden uitgevoerd.

`:set` kent `ignorecase`, `smartcase`, `hlsearch`, `incsearch`, `wrapscan`,
`clipboard`, `timeoutlen`, `surround`, `number` en `wrap` (de laatste twee zijn
de regelnummers en de regelterugloop van Editora).

`:registers` toont de registers die iets bevatten; kies er een om het na de
cursor te plakken. `:marks` toont de markeringen; kies er een om ernaartoe te springen. Markeringen houden hun
regel en kolom zoals die van Vim: regels die erboven worden toegevoegd of verwijderd, verplaatsen een markering, en een
markering gaat mee met haar regel als de regel wordt verwijderd.

![Shelf.java in Vim-modus met drie regels geselecteerd in de modus Visual Line en de opdrachtregel in de statusbalk met :'<,'>s/total/sum/g](/screenshots/docs/vim-mode.png "Een vervanging over een selectie in Visual Line, getypt op de opdrachtregel.")

## Je vimrc

Vim-modus leest `vimrc` in de configuratiemap van Editora (`~/.editora/vimrc`).
**Sneltoetsenschema: vimrc van Vim-modus bewerken** (`vim.editVimrc`) opent hem, en schrijft de eerste keer een
beginversie met voorbeelden. Hij wordt gelezen als Vim-modus start en
opnieuw als je van tabblad wisselt nadat je hem hebt opgeslagen; **Sneltoetsenschema: vimrc van Vim-modus
opnieuw laden** leest hem meteen, en dat doet `:source $MYVIMRC` ook.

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

- **Mappings:** `map`, `noremap`, en hun vormen `n`, `v`, `x`, `o`, `i` en `c`
  (opdrachtregel), `map!` en `noremap!` (invoegmodus en de opdrachtregel),
  `unmap` en `mapclear` in dezelfde vormen, `<leader>`, `<Nop>`, en
  `<silent>`, `<buffer>` en `<nowait>`, die worden geaccepteerd en verder niets doen.
  Een toets waarmee een langere mapping begint, wacht op de rest, tot `timeoutlen`
  (een seconde), en de hint onderaan het venster toont wat kan volgen:
  druk op `<Space>` en wacht om je leader-mappings te zien.
- **Opdrachten van Editora:** `<Action>(id)`, zoals in IdeaVim, of `<Cmd>id<CR>`. De
  pagina [Opdrachten](/commands) toont elke opdracht met haar id.
- **`<expr>`-mappings en `let`:** de rechterkant van een `<expr>`-mapping
  is een expressie, en de waarde ervan zijn de toetsen. Bijvoorbeeld
  `nnoremap <expr> j v:count ? 'j' : 'gj'` en `nnoremap <expr> n 'Nn'[v:searchforward]`.
  Expressies kennen getallen en strings (met `"\<Esc>"` voor een toets), `?:`,
  `&&`, `||`, vergelijkingen inclusief `=~`, rekenkunde, `.` en `..`, indexeren
  en slicen, `v:count`, `v:count1`, `v:searchforward`, `v:register`, opties
  (`&ignorecase`) en variabelen die met `let g:name = …` zijn ingesteld. De functies zijn
  `mode()`, `col()`, `line()`, `getline()`, `getcmdtype()`, `getcmdline()`,
  `getcmdpos()`, `expand('%')` (en `%:p`, `%:t`, `%:h`, `<cword>`), `has()`,
  `exists()`, `len()`, `empty()`, `toupper()`, `tolower()`, `repeat()` en een
  paar andere. Eigen Vimscript-functies (`function!`) worden niet gelezen.
- **Eén bestand voor elke editor:** regels die Vim-modus niet kan gebruiken, worden overgeslagen en
  één keer geteld, in het berichtenlog; plug-in- en weergaveregels (`Plug`,
  `syntax`, `colorscheme`, `autocmd`, …) worden stilzwijgend overgeslagen. Regels binnen
  `if has('editora')` (of `has('ide')` van IdeaVim) worden gelezen en andere `if`-blokken
  niet, dus secties met `if has('nvim')` blijven van Neovim.

## Surround en vensters

De opdrachten van vim-surround zijn ingebouwd (`:set nosurround` zet ze uit):

| Toetsen | Doet |
| --- | --- |
| `ysiw)` | Een woord omringen met `(` `)`; `ys` neemt elke beweging of elk tekstobject |
| `yss]` | De tekst van de regel omringen |
| `cs"'` | De omringende `"` veranderen in `'` |
| `cst<em>` | De omringende tag veranderen in `<em>` |
| `ds(` | De omringende haakjes verwijderen, en de spaties erbinnen |
| `S"` in de visuele modus | De selectie omringen (op eigen regels in `V`) |

`(`, `[` en `{` omringen met een spatie erbinnen, `)`, `]`, `}` (of `b`, `r`,
`B`) zonder; `<` of `t` vraagt om een tag.

`Ctrl+W` gevolgd door `s` of `v` splitst de editor, `w`, `p` of `h j k l`
gaat naar de andere helft, `q` of `c` sluit de splitsing, en `o` houdt alleen deze
over. `Ctrl+W` is in de normale modus van Editora totdat je hem aan Vim geeft in
**Instellingen → Sneltoetsenschema's → Vim**.

## Meerdere cursors

Met meerdere cursors (toegevoegd met `Alt`+klik, **Cursor erboven/eronder toevoegen** of
**Alle voorkomens selecteren**) wordt een opdracht van de normale modus bij elke cursor uitgevoerd:

- `x`, `dw`, `ciw`, `yss)`, een aantal, een register of `.` werken bij elke cursor, en
  `u` maakt ze allemaal tegelijk ongedaan.
- Een opdracht die de invoegmodus start (`A`, `o`, `cw`), typt bij elke cursor, en
  `Esc` zet elke cursor één teken terug, zoals in Vim. Een tweede `Esc`
  laat één cursor over.
- Visuele modus, de `:`-opdrachtregel, zoeken met `/` en `?`, ongedaan maken en
  een macro opnemen gaan over het venster, niet over een cursor. Ze worden één keer uitgevoerd, bij de
  primaire cursor, en de andere cursors verdwijnen.
- Een yank bij meerdere cursors bewaart de tekst van de laatste in het register.

## Tekstvelden

Een tekstvak om in te schrijven, zoals het commitbericht, de tekst van een pull request of van een
notitie, of de prompt van de agent, heeft ook de modi van Vim. Het begint in de invoegmodus,
zodat je meteen kunt typen. `Esc` geeft de normale modus, waarin de tekst
een lichte tint krijgt, en de statusbalk toont de modus zolang het vak het
toetsenbord heeft. Is er niets half getypt, dan doet een tweede `Esc` wat het zonder
Vim doet (het dialoogvenster sluiten), en `Tab` gaat nog steeds naar het volgende besturingselement. `u` is het
eigen ongedaan maken van het vak. Registers, opties en de mappings van je vimrc zijn die van de editor.
Opdrachten die op bestanden werken, zoals `:w`, doen daar niets.

Een veld van één regel, zoals Zoeken, het opdrachtpalet of een prompt, heeft geen
modi. Het krijgt de bewerkingstoetsen van de opdrachtregel van Vim: `Ctrl+W` verwijdert het
woord vóór de cursor, `Ctrl+U` alles ervoor, `Ctrl+H` één teken,
en `Ctrl+R` gevolgd door de naam van een register plakt dat register. Elk werkt
alleen zolang de tabel voor de invoegmodus hieronder die toets aan Vim geeft. Elke andere toets
typt, zoals gewoonlijk.

## Toolvensters

In de lijst, boom of tabel van een toolvenster, zoals de projectboom, Structuur,
Bladwijzers, Problemen of het Git-log, verplaatsen de bewegingen van Vim de selectie:

| Toetsen | Doet |
|------|------|
| `j` / `k` | Een rij omlaag / omhoog, met een aantal (`5j`) |
| `h` / `l` | In een boom: samenvouwen of naar de ouder gaan / uitvouwen of erin gaan |
| `gg` / `G` | De eerste / laatste rij; `5G` rij 5 |
| `Ctrl+D` / `Ctrl+U` | Een pagina omlaag / omhoog |
| `o` | De rij openen, zoals `Enter` doet |
| `/` | Naar het filterveld van het toolvenster gaan, als het er een heeft |

Elke toets doet wat de bijbehorende pijltoets of `Enter` in dat toolvenster doet,
dus de eigen afhandeling ervan blijft gelden. Elke andere toets is van het toolvenster, zoals
zonder Vim, en `Esc` laat een half getypt aantal vallen.

## Sneak en easymotion

vim-sneak en vim-easymotion zijn ingebouwd, en staan uit totdat je ze aanzet, zoals
in IdeaVim. Gebruik `:set sneak` en `:set easymotion`, of houd de regels
`Plug 'justinmk/vim-sneak'` en `Plug 'easymotion/vim-easymotion'` in je vimrc,
die ze aanzetten.

- **Sneak:** `s` en twee tekens springen naar waar ze de volgende keer voorkomen, en `S` naar
  waar ze daarvoor voorkwamen. Het werkt over regels heen, een aantal kiest een latere overeenkomst, en
  het zoeken is hoofdlettergevoelig, zoals de standaard van vim-sneak. `;` en `,` herhalen de
  laatste sneak (tot een `f` of `t`), en `s` gevolgd door `Enter` doet het opnieuw. Na een
  operator is het `z` / `Z` (`dzab` verwijdert tot `ab`), en in de visuele modus
  `s` / `Z`. Zolang het aan staat, zijn `s` en `S` niet langer de vervangopdrachten
  van Vim; gebruik `cl` en `cc`.
- **easymotion:** `<leader><leader>` gevolgd door `w`, `b`, `e`, `ge`, `W`, `B`,
  `E` of `gE` labelt elk zichtbaar woord (**Ga naar: AceJump-woord**). `j` of `k`
  labelt elke zichtbare regel, en `f`, `F`, `t`, `T` of `s` vraagt eerst om een
  teken. Typ een label om te springen. De labels beslaan de hele zichtbare
  tekst, niet maar één richting, en ze volgen niet op een operator.

## Control-toetsen

Sommige Control-toetsen betekenen voor Vim iets anders dan voor je sneltoetsenschema: `Ctrl+D`
scrolt in Vim en voegt in VS Code de volgende overeenkomst toe, `Ctrl+P` gaat in Vim omhoog en
opent in de meeste editors bestanden. **Instellingen → Sneltoetsenschema's → Vim** toont elke Control-toets
die Vim-modus kent, voor de normale modus en voor de invoegmodus, en laat je elke
toets aan Vim of aan Editora geven; **Sneltoetsenschema: Control-toets van Vim instellen…** (`vim.setControlKey`)
doet hetzelfde vanuit het palet. Een toets die aan Editora is gegeven, doet wat het sneltoetsenschema
erboven eraan toewijst.

De standaardinstellingen geven Vim de toetsen waar zijn gebruikers zonder nadenken naar grijpen:
scrollen, opnieuw uitvoeren, de spronglijst, ophogen en verlagen, blokselectie, en
in de invoegmodus het woord of de regel vóór de cursor verwijderen. Ze laten
Editora kopiëren (`Ctrl+C`), het opdrachtpalet en bestanden (`Ctrl+P`), `Ctrl+G`,
`Ctrl+N`, `Ctrl+H`, en `Ctrl+W` van de normale modus. Toetscombinaties met Alt en ⌘ blijven altijd
van Editora.

## Wat er nog niet is

- De labelmodus van Sneak, easymotion na een operator, en eigen Vimscript-functies
  (`function!`), lijsten en woordenboeken.
- `=` in Python en platte tekst.
- In tekstvelden: blokselecties (een veld heeft één selectie), de
  zoekmarkering, en `:`-opdrachten die op bestanden werken.
- De Lua-plug-ins van Neovim, die buiten het bereik vallen.

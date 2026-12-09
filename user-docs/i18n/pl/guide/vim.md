---
title: Tryb Vim
description: "Modalna edycja Vima nad dowolną mapą klawiszy, z ruchami, operatorami, rejestrami, makrami i linią poleceń."
source: 5ad622c9f7f1
---

Tryb Vim daje Editorze modalną edycję Vima: tryb normalny, wstawiania i wizualny,
operatory z ruchami i obiektami tekstowymi, liczniki, rejestry, `.`, makra oraz
linię poleceń `:`. Działa nad używaną mapą klawiszy, więc wszystko, czego Vim nie
zabiera, na przykład paleta poleceń, Znajdź w plikach i okna narzędzi, zachowuje
kombinacje mapy klawiszy.

**Tryb Vim jest w wersji alfa.** Jest nowy: jest sprawdzany względem Neovima, ale ma
niedoróbki i luki (wymienione na końcu tej strony). Zgłaszaj, proszę, co
się psuje albo zachowuje inaczej niż w Vimie.

## Włączanie

- Na karcie pierwszego uruchomienia na stronie powitalnej wybierz **Vim**. To włącza tryb Vim
  nad mapą klawiszy VS Code.
- Albo włącz **Ustawienia → Mapy klawiszy → Vim → Tryb Vim**, nad mapą klawiszy
  wybraną powyżej.
- Albo uruchom z palety **Skróty klawiszowe: Przełącz tryb Vim (alfa)** (`vim.toggleVimMode`).

Gdy tryb jest włączony, lewy koniec paska stanu pokazuje tryb (`NORMAL`,
`INSERT`, `VISUAL`, …), polecenie, które wpisałeś do połowy, oraz
`recording @a`, gdy `q` nagrywa. W trybie normalnym kursor jest blokiem nad
znakiem, na którym stoi. Kliknij tryb, aby otworzyć ustawienia Vima.

Tryb Vim działa w tekście aktywnego edytora, w obu połówkach podziału,
we własnych polach tekstowych Editory (zobacz [Pola tekstowe](#text-fields)) oraz
w listach i drzewach okien narzędzi (zobacz [Okna narzędzi](#tool-windows)). Terminal i
karty Mapy projektu zachowują własne klawisze. Po dokumencie tylko do odczytu
można się poruszać, ale nie można go zmieniać.

## Co potrafi

Silnik jest sprawdzany względem Neovima: każdy przypadek z jego zestawu testów został przepuszczony
przez Neovima 0.10, a Editora musi skończyć z tym samym tekstem, kursorem i trybem.

- **Tryby:** normalny, wstawiania, zastępowania (`R`), wizualny znakowy (`v`), wierszowy
  (`V`) i blokowy (`Ctrl+V`) oraz linia poleceń. `Ctrl+O` w trybie wstawiania
  uruchamia jedno polecenie trybu normalnego.
- **Liczniki i rejestry:** `3dw`, `d3w`, `2"ayy`, rejestr nienazwany, `a`–`z`
  (`A`–`Z` dopisują), `0`–`9`, `-`, `_` (odrzucanie) oraz `+` / `*` dla schowka
  systemowego. `:set clipboard=unnamedplus` czyni schowek domyślnym.
- **Operatory:** `d`, `c`, `y`, `>`, `<`, `g~`, `gu`, `gU`, `gc` (komentarz,
  przez polecenie Przełącz komentarz Editory), `gq` (wypełnianie, przez Wypełnij zaznaczony obszar), `=`
  (ponowne wcięcie, przez Przeformatuj wcięcia wierszy) oraz formy podwojone (`dd`, `yy`, `cc`,
  `>>`, `gcc`, `gUU`, `==`).
- **Ruchy:** `h j k l`, `w b e ge` i ich formy dla WORD, `0 ^ $ g_ |`,
  `f F t T ; ,`, `gg G`, `{ }`, `( )`, `%` (i `50%`), `H M L`, `+ - _`,
  znaczniki z `` ` `` i `'` oraz wyszukiwanie z `/`, `?`, `n`, `N`, `*`, `#`.
- **Obiekty tekstowe:** `iw aw iW aW`, zdania `is as`, akapity `ip ap`,
  nawiasy `i( a( i[ a[ i{ a{ i< a<` (oraz `ib`, `iB`), cudzysłowy
  `` i" a" i' a' i` a` `` oraz znaczniki `it at`.
- **Edycja:** `x X s S C D Y`, `p P gp gP`, `J gJ`, `r`, `~`, `o O`,
  `i a I A gi gI`, `Ctrl+A` / `Ctrl+X` na liczbach, `u` i `Ctrl+R` oraz `.`.
- **Tryb wizualny:** każdy operator, `o` do zamiany końców, `gv` do ponownego zaznaczenia,
  `p` do zastąpienia zaznaczenia, `r`, `J`, `u` / `U` / `~`, `Ctrl+A` i
  `g Ctrl+A`, a na bloku `I`, `A` (z `$`) i `c` wpisujące w każdym wierszu.
- **Makra:** `qa` … `q`, `@a`, `@@`, licznik, `@:` dla ostatniego polecenia z linii poleceń.
- **Przewijanie i zwinięcia:** `Ctrl+D Ctrl+U Ctrl+F Ctrl+B Ctrl+E Ctrl+Y`,
  `zz zt zb` oraz `zo zc za zR zM` na zwinięciach Editory.
- **Do Editory:** `gd` przechodzi do definicji, `gr` wyświetla odwołania, `K`
  pokazuje dymek informacji, `gR` zmienia nazwę, `[d` i `]d` przechodzą między problemami, `gf` otwiera
  plik o nazwie pod kursorem, `gt` / `gT` przełączają karty, a `Ctrl+O` /
  `Ctrl+I` cofają się i idą dalej po miejscach, z których wykonano skok.

Cofanie należy do edytora: jedna sesja wstawiania lub jedna zmiana w trybie normalnym to
jeden krok cofania, a dokument znów jest czysty, gdy cofniesz się do miejsca, w którym
go zapisałeś. W trybie wstawiania edytor wpisuje tekst jak zawsze, z automatycznym wcięciem,
zamykaniem nawiasów, fragmentami kodu i uzupełnianiem. Escape najpierw zamyka otwartą listę
uzupełniania, a za drugim razem opuszcza tryb wstawiania.

## Linia poleceń

`:` otwiera ją na pasku stanu. `Up` i `Down` (lub `Ctrl+P` i `Ctrl+N`) przechodzą
przez jej historię, `Tab` uzupełnia nazwę polecenia, a `Ctrl+R`, po którym następuje
rejestr, wstawia ten rejestr. `Left`, `Right`, `Home` i `End` (lub
`Ctrl+B` i `Ctrl+E`) przesuwają kursor, który wyświetla się jako cienka kreska, gdy nie jest
na końcu; wpisywanie, `Backspace`, `Delete`, `Ctrl+W` i `Ctrl+U` działają w jego miejscu. Zakres podaje się najpierw, jak w Vimie: `%`, `.`, `$`, numery wierszy, `'a`,
`'<,'>` dla zaznaczenia wizualnego, `/pattern/` oraz przesunięcia takie jak `.,+3`.

| Polecenie | Działanie |
| --- | --- |
| `:w`, `:wa`, `:q`, `:wq`, `:x`, `:qa`, `ZZ`, `ZQ` | Zapisz, zapisz wszystko, zamknij kartę, zakończ (o niezapisane pliki Editora pyta jak zwykle) |
| `:e file`, `:e!`, `:enew`, `:sp`, `:vs` | Otwórz plik, przywróć, nowy plik, podziel edytor |
| `:s/pat/rep/flags`, `:&`, `:&&`, `&` | Zastąp, z flagami `g`, `c`, `i`, `I`, `n`, `e` i `&` |
| `:g/pat/cmd`, `:v/pat/cmd` | Uruchom polecenie na każdym wierszu, który pasuje (lub nie pasuje) |
| `:d`, `:y`, `:m`, `:t` / `:co`, `:j`, `:>`, `:<`, `:pu` | Polecenia wierszowe |
| `:sort`, `:sort n`, `:sort u`, `:sort!` | Sortuj wiersze |
| `:norm keys` | Wykonaj klawisze trybu normalnego w każdym wierszu zakresu |
| `:noh`, `:set` | Wyczyść wyróżnienie wyszukiwania; ustaw opcję |
| `:cmd edit.toggleComment` | Uruchom dowolne polecenie Editory po jego identyfikatorze |

Wzorce używają składni Vima, przetłumaczonej na Javę: grupy `\(…\)`, `\|`, `\+`,
`\=`, `\{n,m}`, `\<` i `\>`, `\v` dla trybu „very magic”, `\c` i `\C`. W
zastąpieniu `&` to dopasowanie, `\1` grupa, a `\r` podział wiersza. Wyszukiwanie
może mieć przesunięcie (`/foo/e`, `/foo/+1`).

Z flagą `c` polecenie `:s` pyta o każde dopasowanie po kolei. Dopasowanie jest zaznaczone,
a pasek stanu pyta `replace with … (y/n/a/q/l/^E/^Y)?`: `y` je zastępuje,
`n` je zostawia, `a` zastępuje je i wszystkie pozostałe, `l` zastępuje je i kończy, a
`q` lub `Esc` kończy. `Ctrl+E` i `Ctrl+Y` przewijają. Każde zastąpienie to osobny
krok cofania, jak w Vimie. Nie działa wewnątrz `:g`.

`:set` zna `ignorecase`, `smartcase`, `hlsearch`, `incsearch`, `wrapscan`,
`clipboard`, `timeoutlen`, `surround`, `number` i `wrap` (dwie ostatnie to
numery wierszy i zawijanie wierszy Editory).

`:registers` wyświetla rejestry, które coś zawierają; wybierz jeden, aby wstawić go za
kursorem. `:marks` wyświetla znaczniki; wybierz jeden, aby do niego skoczyć. Znaczniki zachowują
wiersz i kolumnę tak jak w Vimie: wiersze dodane lub usunięte powyżej znacznika go przesuwają, a
znacznik idzie razem ze swoim wierszem, gdy wiersz zostaje usunięty.

![Shelf.java w trybie Vim z trzema wierszami zaznaczonymi w trybie Visual Line i linią poleceń na pasku stanu z treścią :'<,'>s/total/sum/g](/screenshots/docs/vim-mode.png "Zastąpienie na zaznaczeniu Visual Line, wpisane w linii poleceń.")

## Twój vimrc

Tryb Vim czyta plik `vimrc` w folderze konfiguracji Editory (`~/.editora/vimrc`).
**Skróty klawiszowe: Edytuj vimrc trybu Vim** (`vim.editVimrc`) otwiera go, a za pierwszym razem zapisuje
początkowy plik z przykładami. Jest czytany przy starcie trybu Vim i
ponownie, gdy po jego zapisaniu przełączysz kartę; **Skróty klawiszowe: Wczytaj ponownie vimrc
trybu Vim** czyta go od razu, podobnie jak `:source $MYVIMRC`.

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

- **Mapowania:** `map`, `noremap` i ich formy `n`, `v`, `x`, `o`, `i` i `c`
  (linia poleceń), `map!` i `noremap!` (tryb wstawiania i linia
  poleceń), `unmap` i `mapclear` w tych samych formach, `<leader>`, `<Nop>` oraz
  `<silent>`, `<buffer>` i `<nowait>`, które są akceptowane i nic więcej nie robią.
  Klawisz rozpoczynający dłuższe mapowanie czeka na resztę, najwyżej przez `timeoutlen`
  (sekundę), a podpowiedź u dołu okna wymienia, co może nastąpić:
  naciśnij `<Space>` i poczekaj, aby zobaczyć swoje mapowania z leaderem.
- **Polecenia Editory:** `<Action>(id)`, jak w IdeaVim, lub `<Cmd>id<CR>`. Strona
  [Polecenia](/commands) wymienia każde polecenie wraz z jego identyfikatorem.
- **Mapowania `<expr>` i `let`:** prawa strona mapowania `<expr>`
  to wyrażenie, a jego wartość to klawisze. Na przykład
  `nnoremap <expr> j v:count ? 'j' : 'gj'` i `nnoremap <expr> n 'Nn'[v:searchforward]`.
  Wyrażenia mają liczby i łańcuchy (z `"\<Esc>"` dla klawisza), `?:`,
  `&&`, `||`, porównania, w tym `=~`, arytmetykę, `.` i `..`, indeksowanie
  i wycinanie, `v:count`, `v:count1`, `v:searchforward`, `v:register`, opcje
  (`&ignorecase`) oraz zmienne ustawione przez `let g:name = …`. Funkcje to
  `mode()`, `col()`, `line()`, `getline()`, `getcmdtype()`, `getcmdline()`,
  `getcmdpos()`, `expand('%')` (oraz `%:p`, `%:t`, `%:h`, `<cword>`), `has()`,
  `exists()`, `len()`, `empty()`, `toupper()`, `tolower()`, `repeat()` i
  kilka innych. Własne funkcje Vimscriptu (`function!`) nie są czytane.
- **Jeden plik dla każdego edytora:** wiersze, których tryb Vim nie może użyć, są pomijane i
  liczone raz, w dzienniku komunikatów; wiersze wtyczek i wyświetlania (`Plug`,
  `syntax`, `colorscheme`, `autocmd`, …) są pomijane po cichu. Wiersze wewnątrz
  `if has('editora')` (lub `has('ide')` z IdeaVim) są czytane, a inne bloki `if`
  nie, więc sekcje `if has('nvim')` pozostają dla Neovima.

## Surround i okna

Polecenia vim-surround są wbudowane (`:set nosurround` je wyłącza):

| Klawisze | Działanie |
| --- | --- |
| `ysiw)` | Otocz słowo przez `(` `)`; `ys` przyjmuje dowolny ruch lub obiekt tekstowy |
| `yss]` | Otocz tekst wiersza |
| `cs"'` | Zmień otaczające `"` na `'` |
| `cst<em>` | Zmień otaczający znacznik na `<em>` |
| `ds(` | Usuń otaczające nawiasy oraz spacje wewnątrz nich |
| `S"` w trybie wizualnym | Otocz zaznaczenie (w `V` w osobnych wierszach) |

`(`, `[` i `{` otaczają ze spacją wewnątrz, `)`, `]`, `}` (lub `b`, `r`,
`B`) bez niej; `<` lub `t` pyta o znacznik.

`Ctrl+W`, a po nim `s` lub `v` dzieli edytor, `w`, `p` lub `h j k l`
przechodzi do drugiej połowy, `q` lub `c` zamyka podział, a `o` zostawia tylko tę
jedną. `Ctrl+W` należy w trybie normalnym do Editory, dopóki nie oddasz go Vimowi w
**Ustawienia → Mapy klawiszy → Vim**.

## Kilka kursorów

Przy kilku kursorach (dodanych przez `Alt`+kliknięcie, **Dodaj kursor powyżej/poniżej** lub
**Zaznacz wszystkie wystąpienia**) polecenie trybu normalnego działa przy każdym kursorze:

- `x`, `dw`, `ciw`, `yss)`, licznik, rejestr lub `.` działają przy każdym kursorze, a
  `u` cofa je wszystkie naraz.
- Polecenie rozpoczynające tryb wstawiania (`A`, `o`, `cw`) wpisuje przy każdym kursorze, a
  `Esc` cofa każdy kursor o jeden znak, jak w Vimie. Drugi `Esc`
  zostawia jeden kursor.
- Tryb wizualny, linia poleceń `:`, wyszukiwanie z `/` i `?`, cofanie i
  nagrywanie makra dotyczą okna, a nie kursora. Działają raz, przy
  kursorze głównym, a pozostałe kursory znikają.
- Kopiowanie (yank) przy kilku kursorach zostawia w rejestrze tekst ostatniego z nich.

## Pola tekstowe

Pole tekstowe do pisania, takie jak komunikat commita, treść pull requesta lub
notatki albo monit agenta, też ma tryby Vima. Zaczyna w trybie
wstawiania, więc możesz od razu pisać. `Esc` przełącza do trybu normalnego, w którym tekst
dostaje lekkie zabarwienie, a pasek stanu pokazuje tryb, dopóki pole ma
klawiaturę. Gdy nic nie jest wpisane do połowy, drugi `Esc` robi to, co robi bez
Vima (zamyka okno dialogowe), a `Tab` nadal przechodzi do następnej kontrolki. `u` to
własne cofanie pola. Rejestry, opcje i mapowania z vimrc są wspólne z edytorem.
Polecenia działające na plikach, takie jak `:w`, nic tam nie robią.

Pole jednowierszowe, takie jak Znajdź, paleta poleceń lub monit, nie ma
trybów. Dostaje klawisze edycji linii poleceń Vima: `Ctrl+W` usuwa
słowo przed kursorem, `Ctrl+U` wszystko przed nim, `Ctrl+H` jeden znak,
a `Ctrl+R`, po którym następuje nazwa rejestru, wstawia ten rejestr. Każdy z nich działa
tylko wtedy, gdy poniższa tabela trybu wstawiania oddaje ten klawisz Vimowi. Każdy inny klawisz
wpisuje tekst jak zwykle.

## Okna narzędzi

W liście, drzewie lub tabeli okna narzędzi, takiego jak drzewo Projekt, Struktura,
Zakładki, Problemy czy log Gita, ruchy Vima przesuwają zaznaczenie:

| Klawisze | Działanie |
|------|------|
| `j` / `k` | Wiersz w dół / w górę, z licznikiem (`5j`) |
| `h` / `l` | W drzewie: zwiń lub przejdź do rodzica / rozwiń lub wejdź do środka |
| `gg` / `G` | Pierwszy / ostatni wiersz; `5G` wiersz 5 |
| `Ctrl+D` / `Ctrl+U` | Strona w dół / w górę |
| `o` | Otwórz wiersz, jak robi to `Enter` |
| `/` | Przejdź do pola filtru okna narzędzi, jeśli je ma |

Każdy klawisz robi to, co w danym oknie narzędzi robi odpowiadający mu klawisz strzałki lub `Enter`,
więc nadal obowiązuje własna obsługa okna. Każdy inny klawisz należy do okna narzędzi, jak
bez Vima, a `Esc` porzuca wpisany do połowy licznik.

## Sneak i easymotion

vim-sneak i vim-easymotion są wbudowane i wyłączone, dopóki ich nie włączysz, jak
w IdeaVim. Użyj `:set sneak` i `:set easymotion` albo zachowaj w vimrc wiersze
`Plug 'justinmk/vim-sneak'` i `Plug 'easymotion/vim-easymotion'`,
które je włączają.

- **Sneak:** `s` i dwa znaki skaczą do ich następnego wystąpienia, a `S` do
  poprzedniego. Działa między wierszami, licznik wybiera dalsze dopasowanie, a
  dopasowanie uwzględnia wielkość liter, jak domyślnie w vim-sneak. `;` i `,` powtarzają
  ostatni sneak (do czasu `f` lub `t`), a `s`, po którym następuje `Enter`, robi to ponownie. Po
  operatorze to `z` / `Z` (`dzab` usuwa do `ab`), a w trybie wizualnym
  `s` / `Z`. Gdy jest włączony, `s` i `S` nie są już poleceniami zastępowania
  Vima; używaj `cl` i `cc`.
- **easymotion:** `<leader><leader>`, a po nim `w`, `b`, `e`, `ge`, `W`, `B`,
  `E` lub `gE` oznacza etykietami każde widoczne słowo (**Przejdź: AceJump do słowa**). `j` lub `k`
  oznacza każdy widoczny wiersz, a `f`, `F`, `t`, `T` lub `s` najpierw pyta o
  znak. Wpisz etykietę, aby skoczyć. Etykiety obejmują cały widoczny
  tekst, nie tylko jeden kierunek, i nie działają po operatorze.

## Klawisze Control

Niektóre klawisze Control znaczą co innego dla Vima, a co innego dla Twojej mapy klawiszy: `Ctrl+D`
przewija w Vimie i dodaje następne dopasowanie w VS Code, `Ctrl+P` przesuwa w górę w Vimie i
otwiera pliki w większości edytorów. **Ustawienia → Mapy klawiszy → Vim** wymienia każdy klawisz
Control znany trybowi Vim, dla trybu normalnego i trybu wstawiania, i pozwala oddać każdy
z nich Vimowi lub Editorze; **Skróty klawiszowe: Ustaw klawisz Control Vima…** (`vim.setControlKey`)
robi to samo z palety. Klawisz oddany Editorze robi to, do czego przypisuje go mapa klawiszy
powyżej.

Ustawienia domyślne dają Vimowi klawisze, po które jego użytkownicy sięgają bez zastanowienia:
przewijanie, ponawianie, listę skoków, zwiększanie i zmniejszanie liczb, zaznaczanie blokowe oraz,
w trybie wstawiania, usuwanie słowa lub wiersza przed kursorem. Zostawiają
Editorze kopiowanie (`Ctrl+C`), paletę poleceń i pliki (`Ctrl+P`), `Ctrl+G`,
`Ctrl+N`, `Ctrl+H` oraz `Ctrl+W` trybu normalnego. Kombinacje z Alt i ⌘ zawsze zostają
przy Editorze.

## Czego jeszcze nie ma

- Trybu etykiet w Sneak, easymotion po operatorze oraz własnych funkcji
  Vimscriptu (`function!`), list i słowników.
- `=` w Pythonie i zwykłym tekście.
- W polach tekstowych: zaznaczeń blokowych (pole ma jedno zaznaczenie), wyróżnienia
  wyszukiwania i poleceń `:` działających na plikach.
- Wtyczek Lua dla Neovima, które są poza zakresem.

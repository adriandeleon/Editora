---
title: HTML
description: "Automatyczne zamykanie i zmiana nazwy znaczników, komentarze i wcięcia w style i script, linki, za którymi można podążać, kontrole znaczników, szablony i formatowanie."
source: 645205c73e42
---

Pliki z rozszerzeniem `.html`, `.htm` i `.xhtml` otwierają się jako HTML. Większość tego,
co opisuje ta strona, działa od razu: podświetlanie, edycja znaczników, komentarze,
zwijanie, Struktura, sprawdzanie pisowni, fragmenty kodu, podążanie za linkami, kontrole znaczników
i Formatuj dokument nie wymagają niczego do zainstalowania.
[Serwer języka HTML](/docs/html-language-server) dodaje uzupełnianie, podpowiedzi po najechaniu,
problemy w osadzonym CSS i JavaScript oraz własny formater.
[Podgląd na żywo](/docs/html-live-preview) otwiera stronę w przeglądarce i odświeża ją,
gdy edytujesz.

## Otwieranie plików HTML

Oprócz tych trzech rozszerzeń plik, którego nazwa nic nie mówi (bez rozszerzenia),
otwiera się jako HTML, gdy zaczyna się od `<!doctype html` lub znacznika `<html>`, pisanych dowolną
wielkością liter, po opcjonalnym znaczniku kolejności bajtów, pustych wierszach i komentarzach `<!-- -->`.
Plik `.txt` zostaje zwykłym tekstem.

**Szablony** też otwierają się jako HTML:

- Pliki Jinja, Nunjucks, Twig, Liquid, Mustache, ERB, EJS oraz EEx i HEEx
  z Elixira (`.html.erb`, `.erb`, `.ejs`, `.njk`, `.jinja`, `.jinja2`, `.j2`,
  `.twig`, `.liquid`, `.mustache`, `.html.eex`, `.leex`, `.heex`) mają na pasku stanu
  język **HTML Template**. EEx i HEEx kolorują zawarty w nich kod Elixira jako
  Elixir: `<%= %>`, a w HEEx także `{@assigns}` i atrybuty takie jak
  `:if={…}`, ze znacznikami `<.component>`.
- Pliki Handlebars (`.hbs`, `.handlebars`) to **Handlebars**.

Oba rodzaje dostają kolory HTML, automatyczne zamykanie i zmianę nazwy znaczników, zwijanie, Strukturę,
sprawdzanie pisowni, fragmenty kodu HTML i komentarze `<!-- -->` (wiersz z kodem szablonu
dostaje własny komentarz silnika; zobacz
[Komentarze i wcięcia](#comments-and-indentation)). Serwer języka HTML
czyta HTML Template z wymazanymi znacznikami szablonu, więc
HTML wokół nich dostaje uzupełnianie, podpowiedzi, pary znaczników i konspekt, a
składnia szablonu nigdy nie jest zgłaszana jako błąd. Szablony nie są formatowane
(zobacz [Szablony HTML na serwerze](/docs/html-language-server#html-templates)).
Pliki Handlebars dostają uzupełnianie, podpowiedzi i formatowanie serwera bez
zmian. Szablon nazwany od pliku, który generuje,
taki jak `nginx.conf.j2`, `config.yml.erb` czy `theme.css.liquid`, otwiera się zamiast tego w języku
tego pliku, więc szablon Ansible lub Chef nie jest nazywany HTML.
`page.html.erb` zostaje HTML Template. Aby samodzielnie wybrać język, kliknij
język na pasku stanu (zobacz [Języki](/docs/languages#when-the-file-name-says-nothing)).

## Edycja znaczników

- **Automatyczne zamykanie.** Wpisanie `>` kończącego znacznik początkowy wstawia jego znacznik końcowy
  za kursorem: `<section>` daje `<section>|</section>`. Elementy puste,
  takie jak `<br>`, `<img>` i `<input>`, nie dostają żadnego.
- **Wpisywanie znacznika końcowego mimo to.** Jeśli z przyzwyczajenia wpiszesz `</section>`, `/`
  łączy się z istniejącym już znacznikiem końcowym, a reszta go przeskakuje, więc
  nie powstaje drugi. Łączony jest tylko znacznik końcowy zamykanego elementu:
  wpisanie `</b>` wewnątrz `<p>Hello <b>world|</p>` zapisuje `</b>` przed
  `</p>`. Nazwy znaczników pasują przy dowolnej wielkości liter. Podczas przepisywania
  nie wyskakuje lista uzupełniania.
- **Automatyczna zmiana nazwy.** Edycja nazwy znacznika początkowego zmienia nazwę jego znacznika końcowego i
  odwrotnie. Tam, gdzie serwer języka wie, które znaczniki tworzą pary (serwer
  HTML, lemminx dla XML, serwer TypeScript dla znaczników JSX i TSX,
  łącznie z fragmentami, oraz serwer Astro), Editora pyta go, gdy kursor
  zatrzyma się w nazwie znacznika, i stosuje jego odpowiedź. Wpisanie spacji lub czegokolwiek innego,
  co nie może być częścią nazwy, kończy parowanie, więc `<div class` nie
  zmienia nazwy znacznika końcowego. Jedno cofnięcie wycofuje naciśnięcie klawisza razem
  ze zmianą nazwy jego partnera.
- **Cudzysłowy atrybutów.** W znaczniku początkowym wpisanie `=` zaraz po nazwie atrybutu
  wstawia cudzysłowy wybrane w **Cudzysłowy po wpisanym lub uzupełnionym =**
  (Ustawienia → Edytor → Edycja, obok **Automatycznie zamykaj znaczniki HTML/XML**), z
  kursorem w środku: `<a class=` daje `<a class="|">` przy *Cudzysłowy podwójne* (to
  domyślne) lub `<a class='|'>` przy *Cudzysłowy pojedyncze*; *Bez cudzysłowów* zostawia `=`
  w spokoju. Ten sam wybór dotyczy atrybutu wybranego z uzupełniania serwera
  języka i można go zmienić przy wyłączonych serwerach języka.
  - Wiązania Angulara liczą się jako nazwy atrybutów: `=` po `(click)`, `[value]`,
    `[(ngModel)]` lub `*ngIf` też dostaje swoje cudzysłowy, jak w
    `<button (click)="|">`.
  - Jeśli zaraz potem sam wpiszesz ten sam cudzysłów, zostanie on uznany za cudzysłów
    otwierający, więc wpisanie `class="x"` nadal daje `class="x"`.
  - Wpisanie drugiego rodzaju cudzysłowu zastępuje parę, więc wpisanie `class='x'` daje
    `class='x'` nawet przy wybranych cudzysłowach podwójnych.
  - Spacja lub `>` wpisane, gdy para jest jeszcze pusta, wycofują parę,
    więc wpisanie `a=>` daje `a=>`.
  - Cudzysłowy nie są dodawane wewnątrz znaczników szablonu (`{% %}`, `{{ }}`, `<% %>`) ani
    w kodzie `<script>`, nawet długiego.

  To część automatycznego zamykania, w stronach HTML i szablonach, nie w XML.

Automatyczne zamykanie i automatyczna zmiana nazwy są domyślnie włączone. Wyłączysz je przez **Automatycznie zamykaj
znaczniki HTML/XML** i **Automatycznie zmieniaj nazwę sparowanego znacznika HTML/XML** w Ustawienia → Edytor →
Edycja albo przez *Widok: Przełącz automatyczne zamykanie znaczników* (`view.toggleAutoCloseTags`)
i *Widok: Przełącz automatyczną zmianę nazwy znacznika* (`view.toggleAutoRenameTag`).

## Komentarze i wcięcia

**Edycja: Przełącz komentarz** (`edit.toggleComment`; `M-;` w mapie klawiszy Emacs,
Ctrl+/ w pozostałych, ⌘/ w macOS) używa składni miejsca, w którym jest zaznaczenie:

- `<!-- -->` w znacznikach,
- `/* */` wewnątrz `<style>`,
- `//` wewnątrz `<script>`.

W wierszu, który zawiera także znaczniki, takim jak `<script>init()</script>`, komentowany jest tylko
kod, przez `/* */`. Zaznaczenie przechodzące ze znaczników do
skryptu lub stylu jest odrzucane, a pasek stanu mówi *Zaznaczenie przechodzi z HTML do bloku skryptu, stylu lub PHP: zakomentuj każdą część osobno*.
Zawartość `<script type="text/x-template">` liczy się jako znaczniki.

**W szablonie** wiersz zawierający kod szablonu (`{% %}`, `{{ }}`, `{# #}`,
`<% %>`) jest komentowany we własnej składni silnika, ponieważ komentarz HTML nie
zatrzymuje silnika szablonów: `<!-- {% include "x" %} -->` nadal dołącza, a
`<!-- <% deleteAll() %> -->` nadal się wykonuje.

| Silnik | Pliki | Komentarz |
| --- | --- | --- |
| Jinja, Twig, Nunjucks | `.jinja`, `.jinja2`, `.j2`, `.twig`, `.njk` | `{# … #}` |
| Liquid | `.liquid` | `{% comment %} … {% endcomment %}` |
| ERB, EJS | `.erb`, `.ejs` | każdy znacznik staje się znacznikiem komentarza: `<%= x %>` daje `<%#= x %>` |
| Handlebars | `.hbs`, `.handlebars` | `{{!-- … --}}` |
| Mustache | `.mustache` | `<!-- … -->`, a każdy znacznik staje się znacznikiem komentarza: `{{x}}` daje `{{!x}}` |

Mustache nie ma komentarza blokowego: jego `{{! }}` kończy się na pierwszym `}}`, więc
zakomentowany wiersz skończyłby się zbyt wcześnie. Zamiast tego każdy znacznik w wierszu staje się znacznikiem komentarza
(`{{{x}}}` daje `{{!{x}}`, a komentarz `{{! c}}` daje `{{!! c}}`),
a wiersz jest objęty `<!-- -->`. Odkomentowanie cofa jedno i drugie.

W ERB i EJS znacznik, który już jest komentarzem (`<%# note %>`), dostaje drugi
`#`, gdy komentujesz blok, w którym się znajduje, a odkomentowanie zdejmuje jeden `#` z
każdego znacznika, więc zakomentowanie i odkomentowanie bloku przywraca twoje własne
komentarze `<%# … %>`.

Strona `.html` jest oceniana po tym, czego używa:

- `<% %>` to ERB.
- `{%` lub `{#` to Liquid na stronie z front matter albo pod `_includes/` lub
  `_layouts/` (Jekyll). W przeciwnym razie to Django lub Jinja, a każdy wiersz dostaje
  własne `{# #}`, ponieważ komentarz Django obejmuje tylko jeden wiersz.
- Bloki Handlebars (`{{#each}}`, `{{/if}}`) dostają `{{!-- --}}`.
- Akcje szablonów Go (`{{ if }}`, `{{ range }}` z Hugo) dostają `{{/* */}}`.
- Strona tylko z `{{ value }}` Angulara lub Vue zachowuje `<!-- -->`.

Wiersze bez kodu szablonu zachowują `<!-- -->`, a komentarz, który byłby zagnieżdżony, jest
odrzucany.

**W pliku PHP** część HTML jest komentowana przez `<!-- -->`, a kod
wiersza otwierającego blok PHP jest komentowany wewnątrz niego: `<?php echo 1; ?>` daje
`<?php /* echo 1; */ ?>`. Zaznaczenie zaczynające się w wierszu z samym `<?php`
komentuje wiersze kodu pod nim. W wierszu z samym `<?php` lub z echo `<?=`
pasek stanu mówi *Ten wiersz otwiera blok PHP: zakomentuj kod po znaczniku otwierającym lub zaznacz wiersze pod nim*.

**Enter** po znaczniku początkowym robi wcięcie następnego wiersza. Wewnątrz `<script>` lub
`<style>` Enter stosuje zamiast tego reguły nawiasów klamrowych: robi wcięcie po `{`, a
wpisany `}` wyrównuje się do swojego otwarcia. Enter między `<style>` a `</style>` (lub
`<script>` a `</script>`) otwiera wcięty wiersz i stawia znacznik końcowy we
własnym wierszu poniżej.

**Tab** w początkowych białych znakach wiersza ponownie go wcina:

- We wbudowanym `<script>` lub `<style>` Tab stosuje nawiasy klamrowe tamtejszego
  kodu. Pierwszy wiersz kodu jest o jeden poziom wewnątrz znacznika początkowego, a
  `</script>` wyrównuje się do `<script>`.
- W wierszu wewnątrz `<pre>` lub `<textarea>` (albo `<listing>`, `<xmp>`,
  `<plaintext>`) Tab zachowuje białe znaki wiersza i przenosi kursor na
  koniec jego wcięcia. W pustym wierszu albo z kursorem w środku wiersza wstawia
  jedno wcięcie.

Te wiersze nigdy nie są wysyłane do serwera języka do ponownego wcięcia, więc kod i
tekst preformatowany nie są przesuwane do wcięcia znaczników.

Enter i Tab znajdują `<script>` lub `<style>`, w którym są, tak jak robi to przeglądarka,
czytając wstecz do 100 000 znaków: długi wbudowany skrypt zachowuje
reguły nawiasów aż do końca, a ciąg znaków w skrypcie zawierający `'<style>'`
lub `'<pre>'` go nie kończy, bo kończy go tylko `</script>`.

## Zwijanie i Struktura

Elementy obejmujące kilka wierszy dają się zwijać. Bez serwera języka Editora
zwija je sama: nazwy znaczników pasują przy dowolnej wielkości liter (`<DIV>`…`</div>`), elementy
puste niczego nie otwierają, a zawartość `<script>` i `<style>` jest pomijana,
więc skrypt zawierający `a < b` nie psuje zwijania poniżej. Gdy serwer
działa, używane są jego zakresy zwijania (zobacz
[Zwijanie i zaznaczanie](/docs/lsp-editing#folding-and-selection)).

**Struktura** pokazuje konspekt strony:

- **Z serwerem** Struktura, **Struktura: Przejdź…** i okruszki wymieniają
  każdy element, łącznie z powtarzającym się rodzeństwem (każdy link w `<nav>`, drugi
  `<script>`), oraz funkcje każdego wbudowanego skryptu.
- **Bez niego** Editora nazywa elementy tak jak serwer
  (`header#hero.card`: znacznik, potem `#id`, potem `.class`) i wymienia elementy
  obejmujące kilka wierszy, a także jednowierszowe nagłówki (od `<h1>` do `<h6>`) i elementy
  z `id`. Pominięte znaczniki końcowe, elementy puste i zawartość skryptów są obsługiwane.
  **Limit elementów struktury** serwera XML (zobacz
  [Ustawienia XML](/docs/xml#xml-settings), domyślnie 5000) ogranicza, ile elementów
  jest wymienianych.

![widget.html z otwartym oknem narzędziowym Struktura i bez serwera języka: html, head, body, main.widget, h1, p#count.count i div.buttons, każdy ze swoim wierszem](/screenshots/docs/html-structure.png "Struktura bez serwera języka: elementy opisane znacznikiem, potem #id, potem .class.")

## Sprawdzanie pisowni

Na stronie HTML sprawdzany jest tekst czytany przez odwiedzających oraz komentarze. Znaczniki i
nazwy atrybutów nie są sprawdzane, podobnie jak większość wartości atrybutów. Wartości,
które odwiedzający czytają, są sprawdzane: `alt`, `title`, `placeholder`, `aria-label` i
`aria-description`. Zawartość `<script>`, `<style>`, `<pre>`, `<code>`,
`<kbd>`, `<samp>` i `<var>` jest pomijana, natomiast reszta wiersza zawierającego
wbudowany `<script>` nadal jest sprawdzana. Znacznik wspomniany w komentarzu nie
wyłącza sprawdzania, a jego nazwa nie jest sprawdzana jako słowo. Wyrażenia
i znaczniki szablonów (`{{ … }}`, `{% … %}`, `<% … %>`) są pomijane wszędzie, gdzie
są, także w wartościach `title` i `alt`; komentarze szablonów (`{# #}`,
`<%# %>`) są sprawdzane jak proza. Zobacz
[Sprawdzanie pisowni](/docs/languages#spell-checking).

## Fragmenty kodu i nowe pliki

Fragmenty kodu obejmują elementy według nazwy, z formami `div.` i `div#`, `!` i
`html5` dla całej strony oraz fragmenty CSS i JavaScript wewnątrz `<style>` i
`<script>`; zobacz [Fragmenty kodu HTML](/docs/snippets-templates#html-snippets).

**Nowy plik z szablonu** (`template.new`) ma **HTML Page** (minimalną
stronę HTML5) i **HTML Page + CSS** (stronę i arkusz stylów, do którego linkuje), obie
z `<!DOCTYPE html>`, `UTF-8` i metaznacznikiem viewport. **Plik: Nowy plik wybranego
typu…** (`file.newFileOfType`) → **HTML** tworzy stronę tego samego rodzaju.

## Emmet

Tab po skrócie [Emmet](https://emmet.io) rozwija go, w plikach HTML
i szablonach HTML:

| Wpisujesz | Dostajesz |
| --- | --- |
| `ul>li.item$*3` | listę trzech elementów z klasami od `item1` do `item3` |
| `nav>a{Home}+a{About}` | nav z dwoma linkami |
| `.card>h2+p` | `div` z klasą `card` zawierający nagłówek i akapit |
| `table>tr*2>td*3` | tabelę z dwoma wierszami i trzema kolumnami |
| `form>label+input[type=email name=email]` | formularz z opisanym polem |

Składnia jest składnią Emmet: nazwa elementu (jej brak daje `div` albo to, co wynika z rodzica:
`li` w liście, `td` w wierszu), `#id`, `.class`, `[attr=value]` i
`{text}`; `>` wchodzi do środka, `+` dodaje rodzeństwo, `^` wychodzi na zewnątrz, `*N` powtarza, a
`(…)` grupuje. `$` numeruje powtarzany element (`$$` dopełnia go zerami, `$@3` zaczyna od 3,
`$@-` liczy w dół). Puste atrybuty i elementy są punktami tabulacji: Tab przechodzi
między nimi jak we fragmencie kodu. Tekst w nawiasach klamrowych może zawierać spacje.

Tab rozwija tylko to, co jest wyraźnie skrótem: taki, który używa operatora albo
nazywa pojedynczy element HTML. Zwykłe słowo, takie jak `hello`, `file.txt` czy
`self-contained`, zostaje tak, jak je wpisano, podobnie jak wszystko w `<script>`,
`<style>`, wewnątrz znacznika lub wewnątrz znacznika szablonu (`{{ … }}`, `{% … %}`). Gdy
wyzwalacz fragmentu kodu kończy skrót (`ul>li`), rozwijany jest cały skrót;
wyzwalacz wpisany samodzielnie (`a`) nadal jest fragmentem kodu. **Emmet: Rozwiń skrót** (`emmet.expandAbbreviation`)
rozwija dowolny skrót, łącznie z niestandardowym elementem, takim jak `my-card`. **Rozwijaj
skróty Emmet klawiszem Tab w HTML** w Ustawienia → Fragmenty kodu wyłącza rozwijanie
klawiszem Tab.

## Podążanie za linkami

**Przejdź do definicji** (`lsp.gotoDefinition`: `M-.` w mapie klawiszy Emacs, F12 w
mapach klawiszy VS Code, CUA i Sublime, Ctrl+B w mapie IntelliJ) lub **Ctrl/Cmd-kliknięcie**
atrybutu `href`, `src`, `poster`, `action` lub podobnego otwiera plik, który
wskazuje. Działa to z serwerem języka HTML lub bez niego, a także przy wyłączonym LSP.

Editora najpierw sama rozwiązuje link, tak jak przeglądarka, i pyta serwer
języka tylko wtedy, gdy nie wskazuje on niczego na dysku:

- Stosowany jest `<base href>` strony, `?query` jest odrzucane, a `%20`, `%23` i
  inne sekwencje ucieczki są dekodowane. Dzięki temu `style.css?v=3` z parametrem przeciw pamięci podręcznej, strona
  używająca `<base href>` i plik o nazwie `C#notes.html` (linkowany jako
  `C%23notes.html`) otwierają swój plik, także gdy działa serwer HTML.
- Link względny wobec katalogu głównego (`/css/site.css`) zaczyna od katalogu głównego, który
  [serwer języka HTML](/docs/html-language-server) ma dla strony, niezależnie
  od tego, czy serwer działa: dla strony w projekcie jest to projekt. Dla strony spoza
  projektu jest to najbliższy folder, od folderu strony w górę, z
  `package.json` lub `.git` (taki w twoim folderze domowym lub wyżej się nie
  liczy), a w przeciwnym razie własna witryna strony, czyli folder z jej najwyższym `index.html`,
  tak jak znajduje go [podgląd na żywo](/docs/html-live-preview#what-is-served).
  [Kontrole znaczników](#markup-checks) używają tego samego katalogu głównego.
- Link z `#fragment` otwiera plik przy elemencie, którego `id` (lub
  `<a name>`) pasuje. Link będący samym `#top` przesuwa w obrębie strony. Fragment,
  który nie wskazuje żadnego elementu, daje komunikat *Brak elementu o identyfikatorze "top"*.
- Link do folderu otwiera jego `index.html`. Folder bez niego daje komunikat
  *pages/ jest folderem bez index.html*.
- Adres internetowy za każdym razem pyta **Otworzyć https://… w przeglądarce?** z przyciskiem **Otwórz**,
  a następnie otwiera się w przeglądarce.
- Link do nieistniejącego pliku daje komunikat *Nie znaleziono pliku: missing.html*.
  `mailto:`, `javascript:` i wartości szablonu (`{{ url }}`) dają komunikat *Nie ma czego
  otworzyć dla …*.

## Kontrole znaczników

Editora sama sprawdza znaczniki strony HTML i oznacza trzy rzeczy jako
ostrzeżenia:

- element, który nigdy nie jest zamknięty: *Element \<div\> nie jest zamknięty*;
- znacznik końcowy, który niczego nie zamyka: *Znacznik końcowy \</span\> nie zamyka żadnego otwartego elementu*;
- link do nieistniejącego pliku lokalnego: *Nie znaleziono pliku: missing.html*.

Elementy, których znacznik końcowy jest opcjonalny (`<li>`, `<p>`, `<td>`, `<option>` i
inne, na które HTML pozwala), elementy puste, komentarze i zawartość `<script>` i
`<style>` nigdy się nie liczą. Jak w przeglądarce, `/>` zamyka tylko element pusty albo
element wewnątrz `<svg>` lub `<math>`: `<div/>` i `<x-icon/>` otwierają swój element,
a zminifikowane `<a href=/about/>` to zwykły znacznik początkowy.

**Szablony Angular** są kompilowane przez Angulara, który zamyka dowolny element przez
`/>`, więc `<app-header />` jest tam zamknięty. Strona liczy się jako szablon Angular,
gdy jest plikiem `*.component.html`, gdy w folderze nad nią (aż do katalogu głównego projektu)
leży `angular.json` lub gdy używa składni Angulara (`@if (…) {`,
`@for`, `@switch`, `@defer`, `*ngIf=`, `[value]="…"`, `(click)="…"`) poza
kodem, który tylko pokazuje. Zwykła strona HTML nadal zgłasza `<my-el />` jako niezamknięty.

Kontrola brakujących plików patrzy tylko na linki, których ostatnia część ma rozszerzenie, więc
trasy takie jak `/about` i `docs/` nie są oznaczane, i pomija adresy internetowe,
`action` formularzy oraz `<base>`. Działa tylko dla stron na tym komputerze. Link nie jest
zgłaszany, gdy plik jest tam dla narzędzia budowania witryny:

- link względny wobec katalogu głównego (lub dowolny link pod `<base href>` względnym wobec katalogu głównego) wskazuje
  plik w folderze `public/` lub `static/` projektu (Vite, Create React
  App, Angular, SvelteKit, Hugo); bez projektu liczą się te foldery obok
  strony;
- link względny wobec strony wskazuje plik pod tą samą ścieżką w `public/` lub
  `static/`, w projekcie, którego katalog główny ma plik narzędzia budowania: `package.json`,
  `angular.json`, `vite.config.*`, `svelte.config.*`, `hugo.toml` (`.yaml`,
  `.json`) lub `config.toml`. Na zwykłej statycznej witrynie, bez żadnego z nich,
  link względny wobec strony, którego plik istnieje tylko w `public/`, jest zgłaszany jako
  brakujący, bo nic go stamtąd nie będzie serwować;
- `assets/` nie należy do tych folderów (Angular serwuje `src/assets` pod
  `/assets/`, a Hugo buduje swoje `assets/`, zamiast je publikować): link
  do `img/logo.png`, którego plik jest tylko w `assets/img/logo.png`, jest zgłaszany jako
  brakujący;
- w szablonie Angular link względny wobec strony wskazuje plik w folderze źródeł aplikacji
  (najbliższym folderze powyżej zawierającym `index.html`, zwykle `src/`) albo
  w `public/` lub `static/` projektu, więc `assets/logo.svg` komponentu
  zostaje znalezione w `src/assets/`;
- link zawiera symbol zastępczy budowania, taki jak `%PUBLIC_URL%`;
- brakujący `.css` ma źródło `.scss`, `.sass` lub `.less` o tej samej nazwie
  w tym samym folderze (Jekyll buduje z niego `assets/css/style.css`).

Link względny wobec katalogu głównego zaczyna od tego samego katalogu głównego co
[Przejdź do definicji](#following-links), także dla strony spoza projektu.

Oznaczenia podążają za dyskiem: utworzenie, usunięcie lub zmiana nazwy linkowanego pliku aktualizuje
je bez edycji strony.

**Strony szablonów.** Strona `.html` używająca składni szablonów (Django, Jinja,
Jekyll, Hugo, Handlebars, ERB: `{% %}`, `{# #}`, `<% %>`, `{{#each}}`,
`{{ if }}`…) nie jest sprawdzana pod kątem niezamkniętych elementów i zbędnych znaczników końcowych, ponieważ
jej znaczniki są rozdzielone między pliki; jej linki nadal są sprawdzane. To samo dotyczy strony
w folderze szablonów (`templates/`, `_includes/`, `_layouts/`, `layouts/`,
`partials/`, `_partials/` lub `includes/`) między katalogiem głównym projektu a
stroną. Strona, która ma tylko `{{ value }}` Angulara lub Vue, jest sprawdzana normalnie.
Składnia szablonów liczy się tylko we własnych znacznikach strony, nie w kodzie, który ona pokazuje lub
przechowuje jako dane: strona pokazująca `{% if %}` w `<pre>` lub `<code>` (albo w
`<textarea>`, komentarzu, `<style>` lub `<script>`) albo trzymająca szablon Underscore
w `<script type="text/template">` nadal jest sprawdzana pod kątem niezamkniętych
elementów i nadal się formatuje.

Z serwerem języka HTML te ostrzeżenia dołączają do własnej
diagnostyki serwera w oknie Problemy i w liczniku problemów, z `editora` jako
źródłem. Bez niego pokazują się jako faliste podkreślenia na stronie, z komunikatem
po najechaniu, ale nie w oknie Problemy.

Kontrole dotyczą plików `.html` i `.htm`, nie `.xhtml` ani szablonów. Są
domyślnie włączone; wyłączysz je przez **Kontrole znaczników HTML** w Ustawienia →
Edytor → Edycja.

## Powiązany plik

**Przejdź: Powiązany plik** (`nav.relatedFile`) ze strony proponuje najpierw arkusze stylów i
skrypty, które ona wczytuje (`<link href>`, `<script src>`), te, które istnieją.
Z pliku `.css`, `.js` lub `.mjs` proponuje strony projektu, które go wczytują.
Ten kierunek czyta zindeksowane strony projektu, więc wymaga
[indeksu symboli](/docs/code-navigation#go-to-symbol-in-project). Zobacz
[Przejdź do powiązanego pliku](/docs/code-navigation#go-to-related-file).

## Formatowanie

**Formatuj dokument** (`lsp.formatDocument`: `C-c l f` w mapie klawiszy Emacs,
Shift+Alt+F w mapach klawiszy VS Code, CUA i Sublime, Ctrl+Alt+L w mapie IntelliJ)
formatuje plik HTML z serwerem języka lub bez niego.

**Z serwerem** używany jest jego formater, z ustawieniami z
[karty HTML](/docs/html-language-server#settings--lsp--html):

- Zawartość `<pre>`, `<code>` i `<textarea>` zostaje dokładnie taka, jak ją zapisano,
  więc przykłady kodu i domyślna wartość pola textarea zachowują swoje spacje. Kod `<script>`
  nigdy nie jest przeformatowywany jako HTML; jest formatowany jako JavaScript.
- Końcowy znak nowego wiersza zachowuje sama Editora, a nie serwer: plik
  kończy się nim, gdy tak mówi `insert_final_newline` z jego EditorConfig, a w przeciwnym razie, gdy
  obiekt `html` projektu ustawia `format.endWithNewline`, a w przeciwnym razie, gdy miał go
  wcześniej. Dzięki temu przed każdym `</style>` nie pojawia się pusty wiersz, a formatowanie
  już sformatowanej strony mówi *Już sformatowano* i nie zostawia kroku cofania,
  także przy `insert_final_newline = true`.
- Kod w `<script>` dostaje odstępy JavaScript z VS Code
  (`function f() { return 1 }`), a `<style>` formatowanie CSS z VS Code.
- Długie wiersze są zawijane na `max_line_length` z EditorConfig pliku (nigdy przy
  `off`), a w przeciwnym razie na **Zawijaj wiersze w kolumnie** (domyślnie 120).
- Wcięcie jest własnym wcięciem pliku: `indent_style` i
  `indent_size` z EditorConfig, a w przeciwnym razie to, którego plik już używa.

**Formatuj zaznaczenie** formatuje tylko zaznaczone wiersze. Gdy serwerowi skończy się
czas, zatrzyma się lub odmówi, pasek stanu mówi *Formatowanie nie powiodło się: …* z powodem,
a nie *Już sformatowano*.

**Bez serwera** (LSP wyłączony lub brak działającego serwera HTML) własny
formater Editory stawia jeden element blokowy na wiersz i robi wcięcia według zagnieżdżenia, w
jednostce wcięcia pliku.

- Własny wiersz dostają tylko elementy blokowe. Wszystko inne zostaje w
  wierszu tekstu, w którym jest: `<select>`, `<textarea>`, `<svg>`, `<video>`, elementy
  niestandardowe i komentarz w środku słowa (`foo<!-- x -->bar`), więc formatowanie nie dodaje
  spacji do wyrenderowanej strony.
- Zawartość `<pre>` i `<textarea>` jest zachowywana dokładnie. Kod w
  `<style>` albo w `<script>` z JavaScript lub JSON zachowuje własne względne
  wcięcia i przesuwa się razem ze swoim znacznikiem początkowym, o jeden poziom wewnątrz niego, a znacznik końcowy we
  własnym wierszu wyrównuje się do znacznika początkowego. Gdy ciąg znaków w kodzie obejmuje kilka
  wierszy, przesuwa się tylko znacznik końcowy.
- Każdy inny skrypt, taki jak `<script type="text/x-template">` zawierający
  szablon Vue lub Underscore, zostaje dokładnie taki, jak go zapisano.
- Na stronie używającej przepływu sterowania Angulara wiersze bloku `@if`, `@for`,
  `@switch`, `@case` lub `@defer` (i po `} @else {`) są wcięte
  o jeden poziom wewnątrz niego, a kończący go `}` wyrównuje się do jego `@`.
- Twoje podziały wierszy wokół tekstu są zachowywane, podobnie jak maksymalnie jeden pusty wiersz z rzędu.

Mówi wtedy *Sformatowano wbudowanym formatterem HTML*. Gdy znacznik, komentarz,
skrypt lub `<pre>` pozostaje niezamknięty, mówi *Nie sformatowano: znacznik, komentarz, skrypt
lub \<pre\> jest niezamknięty* i niczego nie zmienia.

**Strony szablonów nie są formatowane**, ani z serwerem, ani bez niego: strona `.html`,
która używa składni szablonów (Django, Jinja, Hugo, Handlebars, ERB: `{% %}`,
`<% %>`, `{{#each}}`, `{{ if }}`…) we własnych znacznikach, tak jak przy
[kontrolach znaczników](#markup-checks), zostaje nietknięta z komunikatem *Nie sformatowano: ta strona
używa składni szablonów*, ponieważ formater zepsułby jej znaczniki. W pliku HTML
Template (Jinja, Twig, ERB…), którego nie czyta żaden serwer, Formatuj dokument mówi
*Brak formatera dla tego pliku*, przy włączonym lub wyłączonym LSP. Pliki Handlebars
(`.hbs`) nadal są formatowane przez serwer.

## Więcej o HTML

- [Serwer języka HTML](/docs/html-language-server): instalacja serwera języka HTML, uzupełnianie, podpowiedzi i kontrole, które dodaje, selektor kolorów, jego ustawienia i to, czego nie robi.
- [Podgląd HTML na żywo](/docs/html-live-preview): otwieranie strony HTML w przeglądarce z lokalnego serwera Editory i odświeżanie jej podczas pisania, dla plików lokalnych, zaszyfrowanych i zdalnych.

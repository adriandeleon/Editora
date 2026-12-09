---
title: Serwer języka HTML
description: "Instalacja serwera języka HTML, uzupełnianie, podpowiedzi i kontrole, które dodaje, selektor kolorów, jego ustawienia i to, czego nie robi."
source: f42e420f7a7a
---

Część strony [HTML](/docs/html).

Serwerem HTML jest **vscode-html-language-server** z pakietu npm
**vscode-langservers-extracted**: serwery HTML, CSS i JSON
wyjęte z VS Code. Jedna instalacja daje wszystkie trzy
(także `vscode-css-language-server` i `vscode-json-language-server`). To
program Node.js, więc wymaga **Node.js**.

Gdy serwery języka są wyłączone, pierwszy plik HTML (lub CSS) otwarty w oknie pyta
**Włączyć inteligencję kodu HTML?**, z przyciskami **Włącz** i **Nie teraz**.
Przełącznikiem jest **Włącz LSP (serwery języka)** w Ustawienia → LSP. Zobacz
[Serwery języka](/docs/lsp).

Serwer czyta pliki `.html`, `.htm` i `.xhtml`, pliki Handlebars i
szablony HTML (zobacz [Szablony HTML](#html-templates)). Działa raz na katalog główny obszaru roboczego: projekt, a w przeciwnym razie najbliższy
folder z `package.json` lub `.git` (taki w twoim folderze domowym lub wyżej
się nie liczy). Luźna strona statycznej witryny bez żadnego z nich ma katalog główny w
[katalogu głównym witryny](/docs/html-live-preview#what-is-served), tym samym folderze, który serwuje podgląd na żywo. To, które
przypadki dzielą katalog główny z podglądem, opisuje sekcja
[Co jest serwowane](/docs/html-live-preview#what-is-served). Pliki HTML zachowują swój serwer do 50 000
wierszy.

## Instalacja

**Zainstaluj** na banerze pliku HTML, **Zainstaluj…** na karcie HTML w
Ustawienia → LSP, **Zainstaluj…** w Doctor lub **Instalacja: Serwer języka…**
(`install.languageServer`) uruchamia npm, aby umieścić **vscode-langservers-extracted
4.10.0** we własnym folderze Editory, `plugins/lsp/web` w
[folderze konfiguracji](/docs/configuration), a nie przez `npm install -g`. 4.10.0 to
wersja, z którą Editora jest testowana, a nie najnowsza wersja z npm. Potrzebne są tylko Node.js i npm.
Baner mówi, co zrobi Zainstaluj, zanim klikniesz:

> Serwer języka HTML nie jest zainstalowany. Instalacja dodaje
> vscode-langservers-extracted 4.10.0 za pomocą npm (wymaga Node.js) do
> własnego folderu Editory; ten jeden pakiet przynosi serwery HTML, CSS i JSON.

Gdy na karcie **Node.js** w **Ustawienia → Narzędzia
budowania** wybrano Node.js, obok którego jest npm, Zainstaluj używa tego npm, więc działa
bez niczego w twoim `PATH`; w przeciwnym razie używa npm z twojego `PATH`. Gdy nie
znaleziono żadnego, baner mówi o tym, zanim klikniesz: npm *nie znaleziono ani w PATH,
ani obok Node.js wybranego w Ustawieniach*, z radą, by zainstalować Node.js
lub wybrać go w Ustawieniach.

Instalacja linkuje też biblioteki TypeScriptu, których szuka serwer HTML, więc
JavaScript na stronie dostaje DOM i bibliotekę standardową. Kopia zainstalowana
samodzielnie przez npm (`npm install -g vscode-langservers-extracted`) nie może ich
wczytać: po `document.` nic się nie uzupełnia i nie ma pomocy dla parametrów.
Gdy używany serwer HTML jest taką kopią, pierwsza strona HTML otwarta w oknie
mówi o tym na banerze, jeden raz:

> Ta kopia serwera języka HTML (z wcześniejszej instalacji npm) nie może
> wczytać bibliotek TypeScriptu, więc JavaScript w \<script\> nie dostaje uzupełniania DOM
> ani biblioteki standardowej. Aktualizacja instaluje własną kopię Editory, która
> je ma.

Jego przycisk **Aktualizuj** instaluje kopię Editory i przenosi na nią działające serwery.
Baner nie jest pokazywany, gdy polecenie HTML jest twoje własne.
Wiersz HTML w [Doctor](/docs/doctor) też ostrzega przed taką kopią
i proponuje **Aktualizuj**.

Gdy polecenia HTML, CSS i JSON w Ustawienia → LSP są puste, Editora
uruchamia najpierw własną kopię, a potem tę z twojego `PATH`. Polecenie ustawione przez ciebie zawsze
wygrywa; polecenie, które jest tylko domyślnym tekstem
(`vscode-html-language-server --stdio`), liczy się jako puste. Serwer działa na
Node.js wybranym na karcie **Node.js** w **Ustawienia → Narzędzia budowania**, a w przeciwnym razie na
`node` z twojego `PATH`. `.nvmrc` ani `.node-version` projektu tego nie
zmieniają, więc stary Node.js przypięty dla projektu nie może zepsuć serwera.

## Co dodaje serwer

- **Uzupełnianie** elementów, atrybutów i ich wartości, z dokumentacją MDN
  każdej pozycji obok listy jako sformatowany tekst z działającym linkiem **MDN
  Reference**. CSS w `<style>` lub `style=""` uzupełnia się jak
  arkusz stylów, a JavaScript w `<script>` lub atrybucie `on…=""` dostaje DOM
  i bibliotekę standardową: uzupełnianie po `document.`, pomoc dla parametrów i
  podpowiedzi. Przy włączonym automatycznym zamykaniu lista nie proponuje znacznika końcowego, który Editora
  już wstawiła. **Enter** i **Tab** akceptują zaznaczoną pozycję, gdy
  widać dokumentację; linki w niej otwierają się kliknięciem. Panel dokumentacji
  jest tak wysoki jak jej tekst, do pewnego limitu, więc długi opis nie jest
  ucinany.
- **Uzupełnianie dwuetapowe.** Zaakceptowanie właściwości CSS otwiera listę jej
  wartości, a zaakceptowanie folderu w `href` lub `src` otwiera listę jego
  plików. Druga lista zostaje otwarta, tak jakbyś poprosił tam o
  uzupełnianie.
- **Podpowiedzi** z dokumentacją elementów, atrybutów i właściwości CSS, otwierane
  na początku jej tekstu.
- **Problemy** w osadzonych skryptach i stylach (każde można wyłączyć, poniżej),
  z dodanymi [kontrolami znaczników](/docs/html#markup-checks) Editory.
- **Próbki kolorów.** Kolor w `<style>`, atrybucie `style=""` lub pliku
  CSS pokazuje przed sobą mały kwadrat w swoim kolorze. Kwadraty przesuwają się z
  tekstem, gdy piszesz przed nimi; kwadrat, którego kolor zastąpisz, znika,
  dopóki serwer znowu nie odpowie. Kwadrat otwiera
  [selektor kolorów](#colour-picker).
- **Struktura** każdego elementu, jak [wyżej](/docs/html#folding-and-structure).
- **Formatuj dokument** i **Formatuj zaznaczenie**, jak [wyżej](/docs/html#formatting).

## Selektor kolorów

Kliknij próbkę koloru albo uruchom **LSP: Wybierz kolor…** (w menu **Kod**)
z kursorem na kolorze lub tuż za nim, aby go zmienić:

- Wybierz kolor suwakami **Odcień**, **Nasycenie**, **Jasność** i
  **Krycie** albo wpisz go w polu szesnastkowym (`#f00`, `#ff000080` …).
- **Zapisz jako** wymienia sposoby, w jakie serwer języka zapisuje ten kolor. Serwer
  CSS proponuje `rgb()`, zapis szesnastkowy, `hsl()`, `hwb()`, `lab()`, `lch()`, `oklab()` i
  `oklch()`; zaznaczona jest forma, w której kolor jest teraz zapisany.
- **Enter** zapisuje wybraną formę w miejsce koloru, jako jeden krok cofania;
  **Escape** lub kliknięcie poza selektorem zamyka go bez zapisywania. **Tab** przechodzi
  między polem szesnastkowym, suwakami i listą, a **Up** i **Down** w
  polu szesnastkowym przechodzą po liście.

Nic nie jest zapisywane, jeśli plik zmienił się, gdy selektor był otwarty. Serwer,
który nie proponuje żadnej formy dla koloru, nadal pozwala przepisać kolor szesnastkowy w jego
własnej formie (`#f00` zostaje trzycyfrowe, gdy nowy kolor się w tym mieści).

## Ustawienia → LSP → HTML

Karta HTML w Ustawienia → LSP ma przełącznik serwera, jego polecenie i wiersz
**Wykryto** oraz dwie grupy własnych ustawień serwera:

| Ustawienie | Domyślnie | Co robi |
| --- | --- | --- |
| **Formatowanie (serwer HTML)** | | |
| Zawijaj wiersze w kolumnie | 120 | Formatuj dokument zawija wiersze dłuższe niż ta wartość; 0 nigdy nie zawija. Wygrywa `max_line_length` z EditorConfig pliku |
| Atrybuty podczas formatowania | Zawijaj tylko, gdy wiersz jest zbyt długi | Jak układane są atrybuty elementu: także *Po jednym w wierszu po pierwszym*, *Po jednym w wierszu, wyrównane do pierwszego*, *Po jednym w wierszu, każdy w nowym wierszu*, *Zawijaj, gdy zbyt długie, wyrównane do pierwszego*, *Zachowaj bez zmian* i *Zachowaj bez zmian, wyrównane do pierwszego* |
| Zachowaj zawartość bez zmian w | `pre`, `code`, `textarea` | Elementy, których zawartość Formatuj dokument zostawia dokładnie taką, jak ją zapisano, oddzielone przecinkami. Kod `<script>` jest zawsze formatowany jako JavaScript, nigdy jako HTML |
| **Kod osadzony (serwer HTML)** | | |
| Sprawdzaj osadzone skrypty | Włączone | Zgłasza problemy w elementach `<script>` pliku HTML |
| Sprawdzaj osadzone style | Włączone | Zgłasza problemy w elementach `<style>` pliku HTML |

Cudzysłowy, które atrybut dostaje po swoim `=`, wpisanym lub wybranym z uzupełniania,
ustawia się w Ustawienia → Edytor → Edycja, w **Cudzysłowy po wpisanym lub uzupełnionym
=** obok **Automatycznie zamykaj znaczniki HTML/XML** (zobacz [Cudzysłowy atrybutów](/docs/html#editing-tags)).
Wyszukanie w Ustawieniach *attribute quotes* je znajduje.

Projekt może ustawić je dla każdego, kto go otworzy, obiektem `html` w swoim
`.editora/settings.json` (zobacz
[Konfiguracja](/docs/configuration#inside-a-project)). Używa on nazw
ustawień `html.*` z VS Code, bez przedrostka `html.`:

```json
{
  "html": {
    "format": { "wrapAttributes": "force-aligned", "wrapLineLength": 100 },
    "validate": { "scripts": false }
  }
}
```

Działają też klucze z kropkami z VS Code, wewnątrz obiektu (`"format.wrapAttributes"`)
lub na najwyższym poziomie pliku z przedrostkiem, jak w
`settings.json` z VS Code:

```json
{
  "html.format.wrapAttributes": "force-aligned",
  "html.validate.scripts": false
}
```

Kluczami są obiekt `format` (`wrapLineLength`, `wrapAttributes`,
`contentUnformatted`, `unformatted`, `indentInnerHtml`, `preserveNewLines`,
`maxPreserveNewLines`, `indentHandlebars`, `extraLiners`, `templating`,
`unformattedContentDelimiter`, `endWithNewline`, `wrapAttributesIndentSize`,
`indentScripts`), `validate` (`scripts`, `styles`), `suggest` (`html5`),
`hover` (`documentation`, `references`) i `completion`
(`attributeDefaultValue`). `format.endWithNewline` nie jest wysyłane do serwera:
to własny wybór końcowego znaku nowego wiersza Editory, gdy EditorConfig pliku nic nie
mówi (zobacz [Formatowanie](/docs/html#formatting)). Klucz pominięty przez projekt zachowuje twoje
własne ustawienie.

Ustawienia `html` projektu obowiązują, gdy tylko jego okno otworzy stronę, łącznie z
pierwszą, więc Formatuj dokument używa ich od początku.

Klucz, którego Editora nie używa, lub wartość złego typu są ignorowane, a
pasek stanu podaje go jeden raz, gdy tylko okno otworzy stronę, tu dla
błędnie zapisanego klucza: *Nieużywane z
.editora/settings.json (html): format.wrapAtributes*. Dotyczy to także
`customData` i `dataPaths`, które nie są obsługiwane, oraz `autoClosingTags`,
który zawsze podąża za własnym przełącznikiem Editory **Automatycznie zamykaj znaczniki HTML/XML**.

Nic w obiekcie nie uruchamia programu, więc obowiązuje on także w niezaufanych folderach.
Obowiązuje
tylko dla własnych plików projektu: strona z innego folderu otwarta w tym samym
oknie zachowuje twoje ustawienia. `max_line_length` i
`insert_final_newline` z EditorConfig pliku nadal wygrywają.

## Szablony HTML

Szablon HTML (Jinja, Django, Twig, Nunjucks, Liquid, Mustache, ERB, EJS,
EEx i HEEx; zobacz [HTML](/docs/html)) trafia do serwera jako HTML, z
wymazanymi znacznikami szablonu i każdym znakiem na swoim miejscu:

- Znacznik wstawiający wartość na stronę (`{{ user.name }}`, `{{{ html }}}`,
  `<%= @title %>`, `<%- raw %>`) staje się słowem z podkreślników. Wewnątrz
  `<script>` i `<style>` otaczający go kod nadal się parsuje, więc
  `var count = {{ items|length }};` nie jest zgłaszane jako błąd, a
  `class="{{ cls }}"` nadal jest wartością atrybutu.
- Instrukcja lub komentarz (`{% for %}`, `{# note #}`, `<% if %>`,
  `<%# note %>`, `{{#each}}`, `{{! note }}`) staje się spacjami.

Dzięki temu HTML wokół kodu szablonu działa jak na zwykłej stronie:
- uzupełnianie elementów i atrybutów, nawet wewnątrz `{% for %}` lub
  `<% if %>`;
- podpowiedzi;
- pary elementów, które **automatyczna zmiana nazwy znacznika** edytuje razem;
- konspekt w Strukturze;
- linki i kolory;
- kontrole serwera dla `<script>` i `<style>` strony.

Sam język szablonów nie jest rozumiany. Nie ma uzupełniania
zmiennych ani filtrów szablonu, a element otwarty w jednej gałęzi `{% if %}`
i zamknięty w innej jest odczytywany jako dwa osobne elementy.

**Serwer nigdy nie formatuje szablonów.** Widzi tylko wymazany tekst,
więc formatowanie zastąpiłoby kod szablonu pustymi miejscami. **Formatuj dokument**
i formatowanie przy zapisie zostawiają szablon bez zmian.

## Czego nie robi

- **Brak walidacji znaczników.** Serwer nie zgłasza nieznanych elementów ani
  atrybutów, złego zagnieżdżenia ani zepsutych kotwic; jego jedyne problemy pochodzą z
  osadzonych `<style>` i `<script>`. Własne
  [kontrole znaczników](/docs/html#markup-checks) Editory obejmują niezamknięte elementy, zbędne znaczniki końcowe i
  brakujące pliki lokalne.
- **Brak Emmet z serwera.** Editora sama rozwija skróty Emmet; zobacz
  [Emmet](/docs/html#emmet).
- **Brak formatowania szablonów HTML.** Zobacz [Szablony HTML](#html-templates).

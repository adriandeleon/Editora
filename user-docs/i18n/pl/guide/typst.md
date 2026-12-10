---
title: Typst
description: "Trójtrybowy podgląd na żywo plików .typ, serwer języka tinymist, edycja w stylu Markdown i eksport do PDF, PNG lub SVG."
source: 0ba0bf5f600c
---

Samodzielne pliki `.typ` ([Typst](https://typst.app)) dostają ten sam widok w 3 trybach
(Edytor / Podział / Podgląd) co Markdown, renderowany poza wątkiem interfejsu przez zewnętrzne
CLI **`typst`** jako **wielostronicowy** stos, jeden obraz na stronę.

Ostatni udany render zostaje na ekranie podczas edycji, bez migotania, a
błąd kompilacji zostawia strony widoczne pod małym
banerem. Powiększenie zmienia rozmiar stron.

![Plik Typst w trybie Podział: źródło po lewej i wyrenderowana strona po prawej z wyśrodkowanym tytułem, numerowanym nagłówkiem, tekstem i złożonym wzorem](/screenshots/features/typst.png "Dokument Typst w trybie Podział.")

## Edycja

Pliki Typst dostają wygodę edycji w stylu Markdown:

- Enter kontynuuje listę `-` / `+` / `N.`.
- Zaznaczenie tekstu wyświetla **pasek formatowania** (pogrubienie `*`, wyróżnienie `_`, surowy tekst `` ` ``,
  odnośnik, punktor, nagłówek), z odpowiadającymi mu akcjami w menu prawego przycisku i w palecie
  (`typst.bold`, `typst.emph`, `typst.raw`, `typst.link`, `typst.bulletList`,
  `typst.headingPromote` / `Demote`).
- Wstaw tabelę, obraz lub spis treści (`typst.insertTable`,
  `typst.insertImage`, `typst.outline`).
- Dołączone fragmenty kodu obejmują rysunki, tabele i inne.

Akcje edycji są zebrane w jednym podmenu **Typst** w menu prawego przycisku
edytora. Uruchom i Debuguj zostają na najwyższym poziomie menu.

## Serwer języka

Analiza kodu pochodzi z serwera języka **tinymist**. Editora może
go zainstalować za ciebie: kliknij **Zainstaluj** na banerze, który pojawia się, gdy otworzysz
plik `.typ` bez niego, użyj **Zainstaluj…** obok niego w **Ustawienia → LSP** albo uruchom
**Instalacja: Serwer języka…** (`install.languageServer`); zobacz
[Instalacja jednym kliknięciem](/docs/lsp#one-click-install). Aby zainstalować go samodzielnie, użyj
`brew install tinymist` lub pliku binarnego z
[wydań tinymist](https://github.com/Myriad-Dreamin/tinymist/releases) w
twoim `PATH`.

## Struktura i zwijanie

Plik `.typ` **zwija się i ma konspekt według sekcji**. Nagłówki (`=`, `==`, …) sterują
jednym i drugim, więc okno Struktura czyta się jak własny spis treści dokumentu, a
sekcja zwija się jak całość. Zwijanie przy nawiasach `#align` / `#table` nadal
działa obok tego, a długi osadzony listing zwija się przy swoim ogrodzeniu ` ``` `,
które zwykle najbardziej chcesz usunąć z widoku.

Powiązania `#let` i `#show` trafiają do konspektu w kolejności dokumentu, każde zagnieżdżone
pod sekcją, w której je zapisano (to nad pierwszym nagłówkiem zostaje na
najwyższym poziomie), więc plik szablonu złożony głównie z powiązań nadal ma konspekt.

Pominięte są trzy formy:

- **`#set`**, które konfiguruje dokument, a nie definiuje czegokolwiek. Seria
  `#set page` / `#set text` zajęłaby górę większości plików.
- **Wcięte `#let`** wewnątrz ciała funkcji, nazywające coś, co poza nią nic
  nie znaczy.
- **Destrukturyzacja i formy `#show:`**, które nie nazywają niczego, do czego można by przejść.

Parser musi odróżnić znacznik sekcji od każdego innego `=` w pliku Typst
(przypisania w `#let x = 1`, równości w matematyce, linii ze znaków `=`)
oraz od wszystkiego, co zapisano w bloku surowym, komentarzu wierszowym lub jednym
z zagnieżdżalnych komentarzy blokowych Typst. Zwijanie i konspekt używają jednego
parsera, więc nie mogą się różnić co do tego, gdzie zaczyna się sekcja.

## Eksport

Eksportuj dokument przez `typst.export`: **PDF** (natywny pojedynczy plik), **PNG**
lub **SVG** (także `typst.exportPng` / `typst.exportSvg`). Drukowanie dzieli
dokument na strony.

PNG i SVG zapisują jeden plik na stronę. Dokument **jednostronicowy** jest zapisywany pod
wybraną przez ciebie nazwą (`report.png`); dłuższy staje się numerowanymi plikami stron
(`report-1.png`, `report-2.png`, …). Gdy któreś z tych plików stron już istnieją,
eksport je wymienia i pyta przed ich zastąpieniem; anulowanie niczego
nie zastępuje.

PDF układa sam Typst, więc rozmiar strony, orientacja i marginesy
pochodzą z dokumentu (`#set page(…)`), a nie z
[ustawień Eksport i drukowanie](/docs/print-pdf#settings) Editory.

## Włączanie

Jest **domyślnie włączony**, ale zależy od wykrycia, więc pozostaje bezczynny, dopóki
nie zostanie znalezione CLI `typst`. Zainstaluj je menedżerem pakietów
(`brew install typst`, `cargo install typst-cli`) lub przyciskiem **Zainstaluj…**
w aplikacji (`install.typstCli`). Przełącznik i ścieżka do narzędzia są w **Ustawienia →
Typst**, z wierszem **Wykryto** pod ścieżką, na przykład *typst: znaleziono
(/usr/local/bin/typst)* lub *typst: nie znaleziono* obok przycisku Zainstaluj….

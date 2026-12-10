---
title: CSV & TSV
description: "Tęczowe kolumny, numer pola na pasku stanu i edytowalny podgląd siatki CSV z sortowaniem, filtrem i eksportem, a także wyrównywanie i zwijanie kolumn oraz współpraca z tabelami Markdown."
source: 4d6de2faaad9
---

Pliki `.csv` i `.tsv` otwierają się z narzędziami w stylu arkusza kalkulacyjnego,
nałożonymi na właściwe podświetlanie składni CSV/TSV.

![people.csv w podglądzie siatki CSV: wiersz nagłówka, sześć wierszy z imionami, działami i pensjami, pole filtra oraz liczba wierszy i kolumn](/screenshots/features/csv.png "Podgląd siatki CSV małego pliku.")

## W edytorze

- **Tęczowe kolumny**: każda kolumna ma własny kolor (cykl co osiem), więc
  wiersze układają się w oczach od razu. Domyślnie włączone; przełącz w
  **Ustawienia → Edytor → CSV** lub poleceniem *Widok: Przełącz tęczowe kolumny CSV*.
- **Numer pola**: pasek stanu pokazuje *Pole N z M* dla kolumny, w której stoi kursor.
- **Wyrównywanie / zwijanie**: *CSV: Wyrównaj kolumny* (`csv.align`) dopełnia pola
  spacjami, tak aby separatory wypadały jeden pod drugim w edytorze o stałej
  szerokości znaków; *CSV: Zwiń kolumny* (`csv.shrink`) usuwa to dopełnienie. Obie
  operacje są odwracalne i zachowują pola w cudzysłowach.

## Siatka CSV

**Siatka CSV** pokazuje aktywny plik jako arkusz kalkulacyjny. Nie jest oknem
narzędzi: to podgląd pliku, osadzony w edytorze, z tymi samymi trzema trybami
widoku (Edytor / Podział / Podgląd) co Markdown. Tryby przełączasz pływającym
przełącznikiem w prawym górnym rogu edytora albo poleceniami `view.togglePreview`
i `view.toggleSplitPreview`.

- Szerokości kolumn dopasowane do zawartości, **pole filtra**, **sortowanie
  kolumn** i wyróżnianie niespójnych wierszy.
- **Edytowalne** komórki i nagłówki, zapisywane prosto do pliku.
- Kliknij prawym przyciskiem, aby **wyeksportować do PDF / wydrukować / wyeksportować do Excela (`.xlsx`) / ODF (`.ods`)**.

Działania siatki są też poleceniami i działają na komórce z fokusem:

| Działanie | Polecenie |
| --- | --- |
| Sortowanie według kolumny z fokusem, od najmniejszej lub od największej wartości | `csv.sortAscending` / `csv.sortDescending` |
| Powrót do kolejności wierszy z pliku | `csv.clearSort` |
| Zmiana nazwy kolumny z fokusem (jak dwukrotne kliknięcie jej nagłówka) | `csv.renameColumn` |
| Traktowanie pierwszego wiersza jako tytułów kolumn lub nie | `csv.toggleHeaderRow` |
| Przeniesienie kursora edytora do tekstu komórki z fokusem | `csv.revealFocusedCell` |

Siatka jest domyślnie włączona dla plików CSV/TSV (**Ustawienia → Edytor → CSV**
lub *Widok: Przełącz podgląd siatki CSV*).

## Drukowanie i eksport

| Działanie | Polecenie | Klawisz Emacs |
| --- | --- | --- |
| Wydrukowanie tabeli | `csv.print` | (paleta) |
| Eksport tabeli do PDF | `csv.exportPdf` | (paleta) |
| Eksport do Excela (`.xlsx`) | `csv.exportExcel` | (paleta) |
| Eksport do arkusza ODF (`.ods`) | `csv.exportOds` | (paleta) |

Te same cztery działania są w menu kontekstowym siatki, a *Plik: Drukuj
wyrenderowany podgląd…* / *Plik: Eksportuj podgląd do PDF…* drukują lub
eksportują tabelę w pliku CSV.

Gdy siatka jest widoczna, wszystkie cztery **wypisują to, co pokazuje siatka**:
tylko wiersze, które filtr zostawia widoczne, w wyświetlanej kolejności
sortowania i z ustawieniem siatki *Pierwszy wiersz to nagłówek*. Gdy filtr jest
aktywny, pasek stanu podaje liczbę wierszy, aby częściowego eksportu nie wziąć za
cały plik. W trybie źródła, przy ukrytej siatce, wypisują **cały plik** z wierszem
1 jako nagłówkiem.

Wydrukowana lub wyeksportowana tabela wyższa niż strona dzieli się między
wierszami i powtarza nagłówek na każdej stronie; komórka wyższa niż strona
ciągnie się na następnej, a bardzo szeroka tabela jest zagęszczana, by się
zmieściła. Strony są zawsze jasne. Rozmiar strony, orientację, marginesy i
stopkę ustawiasz w **Ustawienia → Edytor → Eksport i drukowanie**; zobacz
[Drukowanie i eksport do PDF](/docs/print-pdf).

## Współpraca z tabelami Markdown

- *CSV: Kopiuj jako tabelę Markdown* (`csv.copyAsMarkdownTable`) kopiuje cały plik
  jako tabelę GFM.
- Tabelę Markdown możesz przekształcić z CSV i do CSV (`markdown.tableFromCsv` /
  `markdown.tableToCsv`) albo wyeksportować do CSV, Excela lub ODF (zobacz
  stronę [Markdown, Mermaid i podgląd](/docs/markdown#tables)).

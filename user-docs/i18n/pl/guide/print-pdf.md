---
title: Drukowanie i eksport do PDF
description: "Drukuj lub eksportuj dowolny plik, zaznaczenie, wyrenderowany podgląd, tabelę CSV, obraz lub Mapę projektu, z podglądem wydruku i ustawieniami strony."
source: 9285a07a9035
---

Editora drukuje i eksportuje do PDF w dwóch postaciach: **tekst** pliku, tak jak
widzisz go w edytorze, oraz **wyrenderowany podgląd** pliku, który go ma
(Markdown, diagram, drzewo danych, tabela CSV). Wydrukowane strony i
wyeksportowane pliki PDF są zawsze jasne, bez względu na motyw edytora.

![Podgląd wydruku pliku Java: pierwsza strona z numerami wierszy i zawiniętymi wierszami, nawigacja po stronach pokazująca Strona 1 z 5 oraz przyciski Drukuj i Zamknij](/screenshots/features/export-pdf-print.png "Podgląd wydruku, jasny bez względu na motyw edytora.")

## Polecenia

| Działanie | Polecenie | Klawisz Emacs | Inne mapy klawiszy |
| --- | --- | --- | --- |
| Wydrukowanie tekstu bieżącego pliku | `editor.print` | (paleta) | CUA: Ctrl+P |
| Eksport tekstu bieżącego pliku do PDF | `editor.exportPdf` | (paleta) | — |
| Wydrukowanie zaznaczonych wierszy | `editor.printSelection` | (paleta) | — |
| Eksport zaznaczonych wierszy do PDF | `editor.exportSelectionPdf` | (paleta) | — |
| Wydrukowanie wyrenderowanego podglądu | `preview.print` | (paleta) | — |
| Eksport wyrenderowanego podglądu do PDF | `preview.exportPdf` | (paleta) | — |
| Anulowanie trwającego eksportu do PDF | `file.cancelPdfExport` | (paleta) | — |
| Otwarcie ostatnio wyeksportowanego pliku | `file.openLastExport` | (paleta) | — |

Kolumna **Klawisz Emacs** to domyślna mapa klawiszy Emacs; **Inne mapy klawiszy**
podaje skróty, które przypisują mapy CUA, Sublime Text, VS Code i IntelliJ IDEA
(— gdy żadna tego nie robi). W macOS zwykle używają one ⌘ zamiast Ctrl;
[spis skrótów klawiszowych](/keybindings) wymienia każdą mapę klawiszy.

**Drukuj…** dla bieżącego pliku jest w menu **Plik**, a **Eksportuj do PDF…**
w **Plik ▸ Eksportuj** razem z formatami eksportu podglądu (tryb uproszczonego
interfejsu trzyma oba bezpośrednio w swoim menu Plik). Oba są też w menu
kontekstowym karty i w menu kontekstowym edytora. Menu kontekstowe edytora ma
ponadto **Drukuj zaznaczenie…** i **Eksportuj zaznaczenie do PDF…**.

W palecie polecenia podglądu to *Plik: Drukuj wyrenderowany podgląd…* i
*Plik: Eksportuj podgląd do PDF…*. Są niedostępne, gdy aktywny plik nie ma
podglądu, który da się wyeksportować, gdy plik JSON, YAML, TOML lub XML nie daje
się sparsować, oraz dla plików `.http`. Własne menu kontekstowe podglądu też
oferuje eksport.

## Co jest drukowane

- **Tekst źródłowy** drukuje się czcionką o stałej szerokości z numerami wierszy
  i podświetlaniem składni (oba opcjonalne). Długi wiersz zawija się na spacji,
  jeśli jakaś jest; PDF oznacza zawinięty wiersz znakiem `↪`.
- **Zaznaczenie** drukuje zaznaczone wiersze, ponumerowane tak jak w pliku.
- **Markdown** drukuje się jako sformatowany dokument. Co zawiera, opisuje sekcja
  [Eksport i drukowanie](/docs/markdown#export-and-print) strony o Markdown.
- **CSV i TSV** drukują się jako tabela, która dzieli się między wierszami i
  powtarza nagłówek na każdej stronie. Zobacz [CSV & TSV](/docs/csv#print-and-export).
- **Karty obrazów** drukują i eksportują obraz. Szeroki obraz obraca stronę PDF
  do orientacji poziomej, a bardzo szeroki jest dzielony na kilka stron.
- **Podglądy drzewa, osi czasu i podsumowania** (JSON, YAML, TOML, XML, pliki pom
  i dekodowane pliki konfiguracyjne) łamią strony między wierszami. Plik OpenAPI
  wypisuje widok dokumentacji, gdy to właśnie pokazuje podgląd. Drzewo kończy się
  na 4000 wierszy, a pasek stanu o tym informuje.
- Pliki PDF z **Mermaid, Graphviz, PlantUML i Typst** tworzą te narzędzia,
  które same wybierają rozmiar strony.
- **Mapa projektu** drukuje i eksportuje całą mapę. Zobacz
  [Drukowanie i eksportowanie mapy](/docs/project-map-review#printing-and-exporting-the-map).

Karta bez tekstu, taka jak przeglądarka PDF czy przeglądarka szesnastkowa, nie
ma czego drukować, a pusty dokument zgłasza „Nie ma nic do wydrukowania”.

## Podgląd wydruku

Drukowanie najpierw otwiera **Podgląd wydruku**, a to, co pokazuje podgląd, jest
tym, co zostanie wydrukowane. Arkusz jest rysowany w rozmiarze papieru, z jego
marginesami, a okno podaje używaną drukarkę, papier i orientację.

- **Ustawienia strony…** zmieniają papier, orientację i marginesy; podgląd
  układa się na nowo dla nowej strony. Jeśli układ zmieni się w systemowym
  oknie drukowania, nic nie zostanie wydrukowane, dopóki nie zobaczysz nowego
  podglądu i ponownie nie wybierzesz **Drukuj…**.
- **Powiększenie**: Dopasuj do strony, Dopasuj do szerokości lub 50–400%, z `Ctrl` + kółko myszy
  i `Ctrl +` / `Ctrl −` / `Ctrl 0`.
- **Przewijanie stron**: `Page Up` / `Page Down`, `Left` / `Right` oraz `Home` / `End`,
  albo wpisz numer strony w polu strony.
- Zakres stron wybrany w systemowym oknie drukowania jest respektowany.
- Podczas trwania zadania okno pokazuje „Drukowanie strony n z N…” z przyciskiem
  **Anuluj**.

Podgląd blokuje tylko okno, do którego należy, i zachowuje swój rozmiar oraz
powiększenie do końca sesji. Odnośniki w wydrukowanym dokumencie pokazują swój
adres, bo papieru nie da się kliknąć.

Bez zainstalowanej drukarki Drukuj oferuje w zamian **Eksportuj do PDF…**.

## Eksport do PDF

Okno zapisu otwiera się obok dokumentu (a dla pliku bez folderu w ostatnim
folderze eksportu). Dodaje rozszerzenie `.pdf`, gdy je pominiesz, i pyta przed
zastąpieniem istniejącego pliku. To samo dotyczy okien eksportu do HTML, Word,
OpenDocument, arkusza kalkulacyjnego i CSV.

Pasek stanu pokazuje zapisywaną stronę. Drugi eksport uruchomiony w trakcie
pierwszego trafia do kolejki, a pasek stanu podaje, ile eksportów jest przed
nim. *Plik: Anuluj eksport PDF* zatrzymuje trwający eksport i wszystkie
czekające za nim. *Plik: Otwórz ostatnio wyeksportowany plik* otwiera plik, który
okno wyeksportowało jako ostatni: PDF lub stronę HTML w karcie, plik Word,
OpenDocument lub arkusz kalkulacyjny w aplikacji, w której otwiera go twój system.

Wyeksportowany PDF zawiera:

- **Klikalne odnośniki**: adresy internetowe i e-mail oraz odnośniki `#heading`
  wewnątrz dokumentu.
- **Zakładki** zbudowane z nagłówków dokumentu, dla panelu konspektu czytnika.
- **Metadane**: tytuł, twórcę i datę.

PDF otwarty w karcie wczytuje się ponownie, gdy eksport zastąpi jego plik.

## Ustawienia

**Ustawienia → Edytor → Eksport i drukowanie** zawiera opcje strony. Drukowanie
bierze papier, orientację i marginesy z Ustawień strony, więc kilka z tych opcji
dotyczy tylko PDF.

| Ustawienie | Dotyczy |
| --- | --- |
| **Dołącz numery wierszy** | Tekstu źródłowego, drukowanego i eksportowanego |
| **Podświetlanie składni** | Tekstu źródłowego, drukowanego i eksportowanego |
| **Stopka strony** (nazwa dokumentu i „Strona n z N”) | Tekstu źródłowego, Markdown i tabel CSV, drukowanych i eksportowanych |
| **Rozmiar strony PDF** (Letter lub A4) | Plików PDF, które Editora składa sama: tekstu źródłowego, Markdown, tabel CSV, obrazów i podglądów drzewa |
| **Orientacja PDF** (Pionowa lub Pozioma) | Plików PDF z tekstem źródłowym, Markdown i tabelami CSV |
| **Marginesy PDF** (Normalne, Wąskie 0,5 cala, Szerokie 1 cal) | Plików PDF z tekstem źródłowym, Markdown i tabelami CSV |
| **Rozmiar czcionki kodu w PDF** (7–12 pt) | Plików PDF z tekstem źródłowym |

- **Rozmiar strony PDF** w świeżej instalacji odpowiada papierowi w danym
  regionie: Letter tam, gdzie to codzienny format, A4 gdzie indziej.
- Pliki PDF z obrazami i drzewami obracają każdą stronę tak, by pasowała do
  obrazu, i zachowują własny margines, więc orientacja i marginesy ich nie
  dotyczą; nie mają też stopki.
- Pliki PDF z Mermaid, Graphviz, PlantUML i Typst mają rozmiar ustalany przez
  ich narzędzia i ignorują te ustawienia.

Trzy pola wyboru są też poleceniami palety (`view.togglePdfLineNumbers`,
`view.togglePdfSyntaxHighlighting`, `view.togglePageFooter`), a
`editor.setPdfPageSize` wybiera rozmiar strony.

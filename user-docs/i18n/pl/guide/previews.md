---
title: Inteligentne podglądy plików
description: "Wyrenderowane i opisane prostym językiem podglądy plików danych i konfiguracji: od drzew JSON, YAML i TOML oraz dokumentacji OpenAPI po pliki systemd, ssh i crontab."
source: 67fdd1b02919
---

Wiele typów plików ma ten sam podgląd w 3 trybach (Edytor / Podział / Podgląd) co
Markdown, który zamienia surowe dane i konfigurację w coś czytelnego. Każdy jest **domyślnie
włączony**, a każdy typ podglądu ma własny przełącznik na karcie **Podglądy plików**
w **Ustawienia → Edytor**.

Niezależnie od pliku widok przełączają te same dwa polecenia: **`view.togglePreview`**
przełącza między edytorem a pełnym podglądem, a **`view.toggleSplitPreview`**
między edytorem a podziałem na edytor i podgląd. Działają na tym, jako co
aktywny plik jest podglądany, więc nie trzeba pamiętać niczego osobno dla każdego typu. Pływający
przełącznik 3 trybów pojawia się też w prawym górnym rogu każdego pliku, który ma podgląd.

## Dane strukturalne i dokumentacja API

- `.json`, `.yaml` i `.toml` renderują zwijane, kolorowane według typów **drzewo danych**.
- JSON Lines (`.jsonl`, `.ndjson`, `.jsonlines`) renderuje swoje rekordy jako drzewo
  z kluczami według numerów wierszy; wiersz, który nie jest jedną wartością JSON, pokazuje
  zamiast tego odnośnik do niego.
- `.xml` (xsd, xsl, fxml, wsdl, rss itd.) renderuje wierne **drzewo DOM**
  znaczników, atrybutów i tekstu. `pom.xml` dostaje zamiast tego [własne
  renderowanie](#maven-poms). Gdy pliku XML nie da się wyrenderować,
  podgląd pokazuje komunikat parsera z odnośnikiem **Wiersz N, kolumna M**, który
  przenosi do tego miejsca (widok samego podglądu przełącza się na Podział, aby je pokazać). DTD
  (`.dtd`, `.ent`, `.mod`) nie jest dokumentem, więc nie ma podglądu; zamiast tego jego
  Struktura wymienia jego deklaracje (zobacz
  [Bez serwera XML](/docs/xml#without-the-xml-server)).
- Plik JSON lub YAML rozpoznany jako specyfikacja **OpenAPI 3 / Swagger 2** renderuje się
  zamiast tego jako przeglądalna **dokumentacja API**: punkty końcowe z kolorowymi plakietkami metod,
  parametry, odpowiedzi i schematy. Między drzewem a dokumentacją przełączasz poleceniem
  `structured.toggleView`.

![petstore.yaml w widoku podzielonym: YAML po lewej, a po prawej dokumentacja API zatytułowana Pet Store 1.0.0 z serwerem oraz kartami punktów końcowych GET i POST wymieniającymi parametry i odpowiedzi](/screenshots/docs/openapi-preview.png "Specyfikacja OpenAPI w podglądzie jako dokumentacja API obok źródła.")

## Pliki pom Maven

`pom.xml` ma podgląd w postaci **podsumowania** zamiast ogólnego drzewa XML, które
rozkłada każdą zależność na cztery zagnieżdżone wiersze. Dostajesz współrzędne, rodzica,
URL i SCM, a następnie moduły, zależności, zarządzane zależności, wtyczki, zarządzane
wtyczki, wtyczki raportujące, repozytoria, właściwości i własny zestaw każdego
profilu. Nazwa artefaktu i jego wersja są w wyrównanych kolumnach, więc wersje
można czytać w dół kolumny, a nazwa nigdy nie jest łamana w środku słowa w wąskim
podziale. Wiersz repozytorium jest oznaczony *repozytorium wtyczek*, gdy nim jest, oraz
*nie Maven Central*, gdy jego URL wskazuje gdzie indziej. Wiersz profilu mówi, kiedy
Maven go aktywuje (*aktywuje się, gdy: jdk [17,), property env.CI*), obok oznaczenia
*domyślnie aktywny*.

Podsumowanie rozwiązuje pośrednie odwołania, które inaczej odsyłają cię w górę pliku:

- **Wersja `${property}` jest rozwiązywana**, a odwołanie pozostaje obok niej
  (`5.10.2  ${junit.version}`), także dla właściwości zdefiniowanych przez inne
  właściwości oraz wbudowanych `project.*`.
- **Pusta wersja jest uzupełniana** z własnego `<dependencyManagement>`
  lub `<pluginManagement>` pliku i oznaczana *zarządzane* (`2.0.17  managed`).
- W przypadku pliku lokalnego odczytywany jest też **łańcuch rodziców obok niego**, przez
  `<relativePath>` (domyślnie w Maven `../pom.xml`) lub, gdy to zawiedzie,
  pom rodzica w twoim lokalnym repozytorium, a także **BOM-y**, które plik
  importuje, wyszukiwane w lokalnym repozytorium. Wersja, którą one zarządzają, pokazuje
  swój numer wraz ze źródłem: *z reactor-parent 2.0.0*, *z junit-bom 5.11.0
  (import)*. Wiersz rodzica wymienia odczytane pliki.

Tam, gdzie pliki nie dają odpowiedzi, podsumowanie o tym mówi: pusta wersja pod
zadeklarowanym `<parent>`, którego nie znaleziono, ma etykietę *odziedziczone*, wiszące `${…}`
ma etykietę *nierozstrzygnięte*, a wersja, którą prawdopodobnie zarządza BOM, ale której podsumowanie
nie potrafi ustalić, ma etykietę *prawdopodobnie z* tym BOM-em. Plik zdalny (SFTP) zachowuje
odczyt pojedynczego pliku. Podsumowanie nadal nie jest efektywnym pom-em: profile, BOM-y
importowane przez rodzica i przepisania `<relativePath>` przez ustawienia nie są
uwzględniane.

Podsumowanie jest miejscem do pracy, a nie tylko do czytania. Wiersz przenosi cię do
swojego elementu w edytorze, tytuł sekcji zwija jej wiersze (**Właściwości**
są zwinięte na starcie w pliku pom mającym ich więcej niż dwanaście), a pole **Filtruj wiersze…**
na górze zawęża każdą sekcję do wierszy zawierających podany tekst. Plik pom, który
nie daje się sparsować, podaje wiersz i kolumnę błędu, a komunikat jest
odnośnikiem do tego miejsca.

Kwalifikuje się każdy plik o nazwie `pom.xml` lub `*.pom` oraz wszystko, co po zawartości wygląda na
pom, więc `pom-template.xml` czy `effective-pom.xml` dostaje ten sam widok.
**`pom.toggleView`** albo **Pokaż jako drzewo XML** w menu kontekstowym podglądu
przełącza na standardowe renderowanie XML i z powrotem. Ustawienia → Edytor → Podglądy
plików całkowicie wyłącza podsumowanie.

Pliki pom mają też w menu kontekstowym [podmenu Maven](/docs/maven#the-maven-submenu).

![pom.xml w trybie Podgląd: nazwa artefaktu shelf-debug-demo i jego współrzędne, następnie Zależności z junit-jupiter 5.13.4 w zakresie test, Wtyczki z wersjami w kolumnie i Właściwości z ich wartościami, pod filtrem wierszy](/screenshots/docs/pom-preview.png "Podgląd podsumowania pom.xml: wersje czyta się w dół jednej kolumny.")

## Pliki konfiguracyjne opisane prostym językiem

![deploy.crontab w widoku podzielonym: każdy harmonogram opisany po prawej, na przykład Every 15 minutes i At 02:30, Monday through Friday, z najbliższymi uruchomieniami, oraz błędny wiersz oznaczony komunikatem o minucie 99 poza zakresem](/screenshots/docs/crontab-preview.png "Rozszyfrowany crontab: każdy harmonogram prostym językiem z najbliższymi uruchomieniami i oznaczony błędny wiersz.")

- **crontab** (`crontab`, `*.cron`, `cron.d/*`): każdy harmonogram prostym językiem
  (`30 2 * * 1-5` staje się „At 02:30, Monday through Friday”), najbliższe czasy uruchomienia
  oraz makra `@reboot` / `@daily`. Błędne wiersze są oznaczane z błędem
  pola.
- **fstab**: każdy wiersz montowania rozszyfrowany: specyfikacja urządzenia (UUID / LABEL / ścieżka / CIFS
  / NFS), punkt montowania, system plików i opcje.
- Jednostki **systemd** (`.service` / `.timer` / `.socket` / …): każda dyrektywa
  objaśniona, a `OnCalendar=` w `.timer` rozszyfrowane na zwykły język wraz z najbliższymi
  wyzwoleniami.
- **Konfiguracja SSH**: jednowierszowe podsumowanie połączenia dla każdego bloku `Host` oraz objaśnienia
  opcji.
- **Dockerfile**: streszczenie każdego etapu budowania (obraz bazowy, porty, katalog roboczy, użytkownik,
  entrypoint, health check).
- Przepływy pracy **GitHub Actions** (wykrywane po zawartości): streszczenie prostym językiem
  wyzwalaczy (z rozszyfrowanymi cronami `schedule:`) oraz runnera i kroków każdego zadania.

## Osie czasu Markwhen

Plik [Markwhen](https://markwhen.com) (`.mw` lub `.markwhen`) ma podgląd w postaci
**osi czasu**. Każdy wiersz to zdarzenie: data lub zakres, dwukropek, a potem
tekst, jak w `2026-02 / 2026-04: Design and prototype #Work`. Nagłówek `#`
rozpoczyna grupę, wiersz `#Tag: color` w nagłówku koloruje zdarzenia z tym
tagiem, a `title:` nadaje osi czasu nazwę. Wiersz, którego podgląd nie potrafi odczytać, jest pomijany, więc
częściowo wpisany plik nadal pokazuje resztę.

- **Przełącz widok osi czasu / kalendarza** (`markwhen.toggleView`, także w
  menu kontekstowym podglądu) przełącza na miesięczny **kalendarz**. Editora
  zapamiętuje widok dla każdego pliku. Zdarzenia obejmujące ponad dziesięć lat są
  zbyt szerokie dla kalendarza, który wtedy proponuje użycie osi czasu.
- **Eksportuj oś czasu do JSON…** (`markwhen.exportJson`, także w menu
  kontekstowym) zapisuje sparsowaną oś czasu: jej tytuł, kolory tagów, grupy oraz dla każdego
  zdarzenia etykietę, tagi, wiersz i daty.
- [Szablon pliku](/docs/snippets-templates#file-templates) **Markwhen Timeline**
  rozpoczyna rok z grupami, zakresami i kolorowymi tagami.

## Notatniki Jupyter

Notatnik Jupyter (`.ipynb`) otwiera się jako tekst JSON. Jego podgląd pokazuje
notatnik tak, jak robi to Jupyter, zamiast drzewa JSON:

- **Komórki Markdown** są renderowane jako Markdown, z obrazami dołączonymi do
  komórki.
- **Komórki kodu** są podświetlane w języku notatnika pod swoim
  `In [n]:`. `In [ ]:` oznacza komórkę, która nigdy nie została uruchomiona.
- **Wyniki** pojawiają się po swojej komórce:
  - wypisany tekst oraz to, co trafiło na `stderr`;
  - każda wartość w postaci tekstowej, tak jak wyświetla się tabela pandas; własna
    wartość komórki (jej ostatnie wyrażenie) pojawia się pod `Out [n]:`, tak jak w
    Jupyter;
  - obrazy (PNG, JPEG, GIF i SVG);
  - ślad stosu błędu, bez kodów kolorów.

Nic w notatniku nie jest uruchamiane. Wynik, który jest wyłącznie HTML, pokazuje swój tekst, a
interaktywny widżet jest nazwany, a nie narysowany. Podgląd jest tylko do odczytu:
edytuj JSON w edytorze albo notatnik w Jupyter, a podgląd za tym
podąży. Jego wiersze nie odpowiadają wierszom JSON, więc nie przewija się razem z
edytorem, a dwukrotne kliknięcie nie przenosi do źródła. Drukuje się i eksportuje
do PDF jak plik Markdown.

Notatnik w nbformat 3 lub starszym albo taki, który nie jest poprawnym JSON, pokazuje, dlaczego
nie da się go odczytać. Wyłącz podgląd opcją **Podgląd notatników Jupyter (komórki i wyniki)** na karcie
**Podglądy plików**; notatnik dostaje wtedy drzewo JSON.

## Przeglądarki

- Pliki `.pdf` otwierają się w **przeglądarce stron** tylko do odczytu (rasteryzowanej przez PDFBox). Jej
  górny pasek przewraca strony i powiększa: −, +, **Dopasuj** i **1:1**. Kółko
  myszy powiększa wokół wskaźnika, Ctrl/Cmd+kółko powiększa szybciej, a uszczypnięcie
  na touchpadzie też powiększa; Shift+kółko przesuwa w poziomie, Alt+kółko przesuwa w dół, przesunięcie
  palcami w bok przesuwa, podobnie jak przeciąganie, jak na [Mapie projektu](/docs/project-map#panning-and-zooming).
- Obrazy (`.png`, `.jpg`, `.gif` i `.bmp`) otwierają się w **przeglądarce obrazów**
  tylko do odczytu z tymi samymi przyciskami −, +, **Dopasuj** i **1:1**; Ctrl+kółko powiększa.
- Pliki `.svg` pozostają edytowalnym XML, ale zyskują **wektorowy** podgląd na żywo: jest rysowany
  przez kanwę JavaFX biblioteki JSVG i odrysowywany w rozmiarze, w jakim jest wyświetlany, więc
  pozostaje ostry przy każdym powiększeniu, zamiast rozmywać się powyżej 200%, jak skalowana
  bitmapa. Pliki przezroczyste mają za sobą szachownicę, więc biała ikona
  na przezroczystym tle jest widoczna, zamiast wyglądać jak pusty panel.
  SVG, którego nie da się narysować, pokazuje komunikat parsera i odnośnik **Wiersz N, kolumna
  M** do błędu, jak podgląd XML.
  Plakietki Markdown i każda ścieżka eksportu (PDF, druk, Word, ODF) nadal rasteryzują.
- Pliki binarne otwierają się jako [zrzut szesnastkowy](/docs/editing#hex-viewer) tylko do odczytu.

Gdy na aktywnej karcie jest PDF lub obraz, **Widok: Powiększ tekst**, **Widok: Pomniejsz
tekst** i **Widok: Przywróć rozmiar tekstu** (`view.textZoomIn`, `view.textZoomOut`,
`view.textZoomReset`) oraz ich klawisze powiększają go, tak jak jego przyciski −, + i 1:1.

Każdy podgląd można **wyeksportować do PDF** z jego menu kontekstowego, a *Plik:
Drukuj wyrenderowany podgląd…* (`preview.print`) i *Plik: Eksportuj podgląd do
PDF…* (`preview.exportPdf`) działają na tym, jako co aktywny plik jest podglądany. Podglądy
drzew i podsumowań dzielą strony między wierszami, plik OpenAPI eksportuje widok
dokumentacji, gdy to on jest wyświetlany, a plik, który nie daje się sparsować,
nie ma nic do wyeksportowania, dopóki błąd składni nie zostanie poprawiony. Bardzo długie drzewo kończy się na
4000 wierszy i o tym informuje. Karty z obrazami drukuje się i eksportuje przez *Plik: Drukuj…* i
*Plik: Eksportuj do PDF…*. Zobacz [Drukowanie i eksport do PDF](/docs/print-pdf).

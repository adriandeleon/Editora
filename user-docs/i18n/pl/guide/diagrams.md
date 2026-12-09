---
title: Diagramy jako kod
description: "Podgląd na żywo w 3 trybach dla plików Graphviz DOT i PlantUML, z eksportem do SVG, PNG lub PDF."
source: 400da693859b
---

Samodzielne pliki **Graphviz DOT** (`.dot` / `.gv`) i **PlantUML** (`.puml` /
`.plantuml`) mają ten sam podgląd w 3 trybach (Edytor / Podział / Podgląd) co
Markdown i Mermaid.

Renderowanie działa poza wątkiem interfejsu, przez zewnętrzne narzędzia wiersza
poleceń **`dot`** i **`plantuml`**. Oba natywnie rasteryzują do PNG, więc nie
jest potrzebna przeglądarka bez interfejsu, a wyniki są buforowane według skrótu
źródła, dzięki czemu niezmieniony diagram nie jest renderowany ponownie.
Powiększanie zmienia rozmiar obrazu.

![Plik Graphviz DOT w trybie podziału: źródło po lewej i wyrenderowany graf po prawej, z klastrem podpisanym cache](/screenshots/features/diagrams.png "Graf DOT wyrenderowany obok swojego źródła.")

PlantUML działa z `PLANTUML_SECURITY_PROFILE=SANDBOX`, więc diagram nie może
dołączać przez `!include` plików lokalnych ani adresów URL. Aby wybrać inny profil,
wyeksportuj tę zmienną samodzielnie przed uruchomieniem Editory. Renderery
startują też bez zmiennych środowiskowych, które wyglądają na sekrety.

## Eksport

Wyeksportuj diagram do **SVG**, **PNG** lub **PDF** poleceniem `diagram.export` (jest
też w menu kontekstowym podglądu). *Plik: Drukuj wyrenderowany podgląd…*
(`preview.print`) drukuje go z [podglądem wydruku](/docs/print-pdf#print-preview).
Rozmiar PDF ustala Graphviz lub PlantUML, więc ustawienia strony PDF go nie
dotyczą, a drukowane diagramy są zawsze jasne.

## Włączanie

Funkcja jest **domyślnie włączona** i sama się uaktywnia po wykryciu narzędzia, więc
pozostaje bezczynna, dopóki narzędzie nie zostanie znalezione. Zainstaluj je
menedżerem pakietów, na przykład
`brew install graphviz plantuml`. Przełącznik i obie ścieżki narzędzi znajdują się w
**Ustawienia → Diagramy**. Pod każdą ścieżką wiersz **Wykryto** mówi, czy
narzędzie jest dostępne, na przykład *dot: znaleziono (/usr/bin/dot)* lub *plantuml: nie znaleziono*.
Editora nie ma instalatora tych narzędzi, więc przy brakującym pokazuje link **Jak
zainstalować** do [strony funkcji Diagramy](/features/diagrams) zamiast przycisku
Zainstaluj….
Ścieżki są wyszarzone, gdy podgląd jest wyłączony.

Diagramy osadzone w Markdown opisuje sekcja [Mermaid](/docs/markdown#mermaid-diagrams).

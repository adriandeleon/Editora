---
title: Narzędzia zewnętrzne
description: "Definiuj własne polecenia CLI i uruchamiaj je na bieżącym pliku lub buforze, z makrami, przekazywaniem na stdin i elastycznym wyjściem."
source: 9aa8961caeef
---

Zdefiniuj własne narzędzia wiersza poleceń w **Ustawienia → Narzędzia zewnętrzne** i uruchamiaj je
na bieżącym pliku lub buforze, w stylu IntelliJ. Funkcja jest domyślnie dostępna (lista
jest pusta, dopóki czegoś nie dodasz) i wyłączona w trybie uproszczonego interfejsu.

Strona wyświetla Twoje narzędzia po lewej, a pola zaznaczonego narzędzia po
prawej: **Nazwa**, **Polecenie** (z **Przeglądaj…**), **Argumenty**, **Katalog
roboczy** (z **Przeglądaj…**; puste oznacza katalog pliku), **Standardowe
wejście**, **Wyjście** i przełącznik **Włączone**. Zmiany obowiązują od razu:
pole, gdy naciśniesz Enter, opuścisz je lub zamkniesz Ustawienia, a listy i
przełącznik natychmiast. Nie ma przycisku Zapisz. **Usuń** najpierw pyta (Usunąć „nazwa”?),
z domyślnym przyciskiem Anuluj, i usuwa przypisanie klawisza narzędzia. Zmiana nazwy
narzędzia zachowuje jego przypisanie klawisza. Nazwa, która dałaby to samo polecenie co nazwa innego
narzędzia, jest odrzucana.

![Ustawienia na stronie Narzędzia zewnętrzne z jednym narzędziem, Prettier: Polecenie npx, Argumenty prettier --write $FilePath$, pusty katalog roboczy, Standardowe wejście Brak, Wyjście Pokaż w konsoli i Włączone włączone, a poniżej lista makr](/screenshots/docs/settings-external-tools.png "Narzędzie, które uruchamia Prettier na bieżącym pliku.")

## Makra

Polecenie i argumenty narzędzia rozwijają makra `$Name$` z aktywnego pliku:

| Makro | Wartość |
| --- | --- |
| `$FilePath$` | Pełna ścieżka pliku |
| `$FileDir$` | Katalog pliku |
| `$FileName$` | Nazwa pliku |
| `$FileNameWithoutExtension$` | Nazwa pliku bez rozszerzenia |
| `$SelectedText$` | Bieżące zaznaczenie |
| `$LineNumber$` / `$ColumnNumber$` | Pozycja kursora |
| `$ProjectFileDir$` | Katalog główny projektu |

## Wejście i wyjście

Narzędzie może przekazać **zaznaczenie** lub **cały bufor** na stdin
polecenia. Następnie wybiera, co zrobić z wyjściem:

- pokazać je w oknie narzędzi **konsoli** tylko do odczytu,
- **zastąpić zaznaczenie**,
- **zastąpić cały bufor** (z możliwością cofnięcia) lub
- **wstawić przy kursorze**.

To obejmuje zarówno „uruchom polecenie i przeczytaj wyjście”, jak i przekształcenia tekstu
filtrami takimi jak `jq`, `sort` czy `sed`.

**Zastąp zaznaczenie** zastępuje tekst, który był zaznaczony, gdy narzędzie
startowało, niezależnie od tego, dokąd przesunął się kursor lub zaznaczenie do czasu jego zakończenia.
W [dużym pliku bez cofania](/docs/undo-history#files-without-undo)
tekst pliku jest zapisywany w historii lokalnej, zanim wyjście narzędzia zastąpi
jakąkolwiek jego część.

## Uruchamianie

Każde zdefiniowane narzędzie staje się osobnym poleceniem palety (z możliwością przypisania klawisza w
[Ustawienia → Mapy klawiszy](/docs/keymaps)). Jest też **Narzędzia zewnętrzne: Uruchom…**
(`externalTool.run`, selektor) i **Uruchom ostatnie ponownie** (`externalTool.rerunLast`).
Narzędzia działają poza wątkiem interfejsu, narzędzie działające dłużej niż 2 minuty jest zatrzymywane,
a wyjście konsoli pojawia się w
oknie narzędzi Narzędzia zewnętrzne (`tool.externalTools`). Narzędzie, które pisze do
konsoli, otwiera ją przy starcie, ze wskaźnikiem, który kręci się, dopóki narzędzie nie zakończy działania;
narzędzie, które pisze do edytora, zamiast tego kręci wskaźnikiem w nagłówku Narzędzia zewnętrzne.
Dla pliku w [folderze zdalnym](/docs/remote) narzędzie działa na hoście tego pliku,
przez to samo połączenie SSH: `$FilePath$`, `$FileDir$` i `$ProjectFileDir$`
to ścieżki hosta, a ustawiony **Katalog roboczy** to folder na
hoście. Wymaga to włączenia opcji *Uruchamiaj polecenia na zdalnym hoście*; gdy jest wyłączona, wiersz
stanu o tym informuje i nic nie jest uruchamiane.
To samo dotyczy projektu lokalnego, którego narzędzia działają
[w kontenerze](/docs/remote#tools-in-a-container) lub
[w WSL](/docs/remote#tools-in-wsl-windows): narzędzie działa tam, ze ścieżkami tego
kontenera lub dystrybucji, więc narzędzie, które otwiera program na tym
komputerze (`open`, `code`, `explorer.exe`), nie zostanie tam znalezione. Dopóki nie zezwolisz
na ten kontener lub dystrybucję albo gdy przełącznik jest wyłączony, narzędzia działają tutaj.

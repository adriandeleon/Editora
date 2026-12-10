---
title: Zakładki i notatki
description: "Zakładki i notatki osobiste dołączane do kodu lub folderów projektu, z nawigacją między plikami."
source: 02f6fa88ab9d
---

Dwa sposoby oznaczania kodu. Oba działają w obrębie projektu i są przechowywane poza
twoimi plikami.

## Zakładki

Przełącz zakładkę w wierszu przez `C-c m` albo z menu kontekstowego edytora
(**Dodaj zakładkę** / **Usuń zakładkę**, działa na klikniętym wierszu). Zakładka pokazuje znacznik na
marginesie i może zawierać krótką notatkę. Sam znacznik służy tylko do wyświetlania. Kliknięcie
marginesu nie przełącza zakładki, bo pasek punktów przerwania i przycisk Run ▶
to wąskie cele na tym samym marginesie, a nieco chybione kliknięcie dodałoby
przypadkową zakładkę zamiast trafić w to, w co celowałeś.

![Okno narzędzi Zakładki obok Shelf.java: zakładki pogrupowane pod bieżącym projektem, a potem według plików, każda z tekstem i numerem wiersza; margines edytora oznacza wiersz z zakładką](/screenshots/docs/bookmarks.png "Okno narzędzi Zakładki grupuje zakładki według projektów i plików.")

Menu drzewa projektu i Mapy pozwalają dodać zakładkę do pierwszego wiersza pliku bez
otwierania go albo dołączyć zakładkę bezpośrednio do folderu. Oba miejsca pokazują
mały wskaźnik zakładki po nazwie pliku lub folderu.

| Działanie | Polecenie | Klawisz Emacs |
| --- | --- | --- |
| Przełączenie zakładki | `bookmarks.toggle` | `C-c m` |
| Następna / poprzednia w pliku | `bookmarks.next` / `previous` | `C-c ]` / `C-c [` |
| Skok (między plikami) | `bookmarks.jump` | `M-g b` |
| Ustawienie mnemonika | `bookmarks.setMnemonic` | (paleta) |

### Mnemoniki

Zakładka może mieć **jeden znak**, który staje się skrótem
przenoszącym do niej z dowolnego miejsca w projekcie. Ustaw go poleceniem
`bookmarks.setMnemonic` w wierszu z zakładką; pusta odpowiedź go usuwa. W
[zawężonym](/docs/editing#the-emacs-editing-model) buforze polecenie prosi
najpierw o poszerzenie.

Mnemonik jest **unikalny w obrębie projektu**, więc `3` oznacza jedno miejsce w
projekcie, a nie jedno miejsce w każdym pliku. Dzięki temu jego kombinacja zawsze prowadzi do jednego
miejsca. Przypisanie mnemonika, który jest już zajęty, przenosi go bez komunikatu o błędzie.

Każda z dziesięciu cyfr ma własne polecenie, od `bookmarks.gotoMnemonic0` do
`bookmarks.gotoMnemonic9`, więc każdą możesz przypisać do jednej kombinacji w
**Ustawienia → Mapy klawiszy** i skakać jednym naciśnięciem klawisza, bez pytania.
Litery też działają jako mnemoniki i są dostępne z selektora zakładek; tylko
cyfry mają własne polecenia, które można przypisać do klawiszy.

Panel pokazuje mnemonik **na początku wiersza**, bo to jedyna część
zakładki, która poza tym jest niewidoczna.

### Okno Zakładki

Okno narzędzi **Zakładki** (`M-2`) wyświetla je ze wszystkich plików w kolejności, którą
sam ustalasz: przesuń zakładkę lub całą grupę pliku przez Alt+Up/Down, polecenie Przenieś z menu
kontekstowego albo przeciągnij i upuść. Grupuje je według projektów, zawsze pokazując grupę **Ogólne**
(bez projektu) oraz **bieżący projekt**, z przełącznikiem **Pokaż ze wszystkich projektów**
(`bookmarks.toggleAllProjects`), który odsłania zakładki wszystkich pozostałych
projektów i pozwala do nich przejść. Akcje wierszy są też poleceniami działającymi na zaznaczonym
wierszu: `bookmarks.moveSelectedUp` / `bookmarks.moveSelectedDown`,
`bookmarks.editSelectedNote`, `bookmarks.deleteSelected` i
`bookmarks.deleteAllInSelectedFile`. Zakładki podążają
za swoją treścią podczas edycji, a gdy plik zmieni się poza edytorem, są ponownie zakotwiczane do zapisanego tekstu wiersza,
więc przetrwają zewnętrzne zmiany. Są przechowywane w
`bookmarks.json`.

## Notatki osobiste

Notatki osobiste dołączają adnotację do **słowa, wiersza, zakresu lub folderu
projektu**, przechowywaną *poza* plikiem. Są pomyślane dla kodu tylko do odczytu, generowanego lub
współdzielonego oraz dla kontekstu projektu, który nie pasuje do pliku źródłowego.
Notatki są **domyślnie włączone**; przełączysz je w **Ustawienia → Obszar roboczy → Funkcje**
(*Włącz osobiste notatki*).

![Okno narzędzi Notatki osobiste obok Shelf.java z notatką w wierszu 48, Check the discount rounding before the release; wiersz z notatką jest zabarwiony w edytorze i oznaczony na marginesie](/screenshots/docs/notes.png "Notatka osobista w wierszu: zabarwiona w edytorze, wyświetlona w oknie narzędzi Notatki osobiste.")

| Działanie | Polecenie | Klawisz Emacs |
| --- | --- | --- |
| Dodanie notatki | `notes.add` | `C-c n` |
| Edycja notatki przy kursorze | `notes.editNote` | `C-c e` |
| Rozwiązanie / ponowne otwarcie notatki | `notes.toggleResolved` | (paleta) |
| Następna / poprzednia | `notes.next` / `previous` | (paleta) |
| Skok (między plikami) | `notes.jump` | `M-g n` |
| Wyszukiwanie pełnotekstowe | `notes.search` | (paleta) |
| Usunięcie notatki w wierszu | `notes.delete` | (paleta) |
| Eksport notatek do JSON | `notes.export` | (paleta) |

Dodaj notatkę z menu kontekstowego edytora (*Dodaj notatkę osobistą* / *Dodaj notatkę do
zaznaczenia*) albo przez `C-c n`. Fragment z notatką dostaje delikatne wyróżnienie i bursztynowy
znacznik początku, który możesz **kliknąć, aby edytować**, a najechanie na niego pokazuje treść notatki
wyrenderowaną jako Markdown. Treść notatki edytujesz w wielowierszowym oknie dialogowym (Ctrl/Cmd+Enter zapisuje),
które respektuje klawisze ruchu kursora twojej mapy klawiszy.

Możesz też dodać notatkę do pierwszego wiersza pliku albo bezpośrednio do folderu
z menu drzewa projektu lub Mapy. Wskaźnik po nazwie sprawia, że ścieżki z notatkami
są widoczne podczas nawigacji. Notatki folderów pojawiają się w drzewie projektu jako podpowiedzi;
aktywowanie wpisu folderu w oknie notatek otwiera eksplorator projektu z
zaznaczonym tym folderem.

Notatki śledzą swoją kotwicę podczas edycji i odnajdują swoje miejsce po otaczającym
tekście, gdy plik zmieni się z zewnątrz, a jako osierocone oznaczają się tylko wtedy, gdy
kotwica zniknie. Okno narzędzi **Notatki osobiste** (`M-5`) grupuje je według plików
z filtrem i, podobnie jak Zakładki, grupuje według projektów: Ogólne plus bieżący
projekt, z przełącznikiem **Pokaż ze wszystkich projektów** (`notes.toggleAllProjects`). Jego akcje
wierszy działają na zaznaczonej notatce także z palety: `notes.editSelected`,
`notes.toggleSelectedResolved`, `notes.deleteSelected` i
`notes.deleteAllInSelectedFile`. Wiersze plików i folderów mają odpowiadające im
ikony, więc ich cele pozostają jasne. Notatki są przechowywane w `notes.json`. Drugi
przełącznik, **Wyróżniaj tekst z notatką osobistą** (**Ustawienia → Edytor → Wyświetlanie** albo
`view.toggleNoteIndicators`), ukrywa tylko wyróżnienie i jego znacznik początku,
pozostawiając notatki włączone. Wyróżnienie obejmuje tylko własny tekst notatki w każdym
wierszu zawiniętej linii, a notatka w zwiniętym wierszu pojawia się po rozwinięciu
zwinięcia.

Odwołania do źródła w oknie notatek używają tego samego zwartego, stonowanego stylu
numerów wierszy co Struktura i Zakładki, dzięki czemu tekst notatki pozostaje wizualnie najważniejszy.

---
title: Wyróżnianie TODO
description: "Wyróżniaj TODO, FIXME i własne wzorce regex w edytorze i zbieraj je w oknie narzędzi."
source: 1b34f6e98c1a
---

Editora wyróżnia **wzorce w stylu TODO / FIXME** wszędzie, gdzie się pojawiają,
tak jak IntelliJ, i zbiera je w oknie narzędzi **TODO**. Jest to domyślnie włączone.

![Plik Java z wyróżnionymi komentarzami TODO w edytorze, a pod nim okno narzędzi TODO pogrupowane według plików](/screenshots/features/todo-highlighting.png "Komentarze TODO wyróżnione w edytorze i zebrane w oknie narzędzi TODO.")

## W edytorze i w oknie narzędzi

- Dopasowania są wyróżniane w tekście i wyświetlane w oknie narzędzi **TODO**
  (`tool.todo`, `M-g o`), pogrupowane według plików. Kliknij wynik dwukrotnie, aby do niego przejść.
- W oknie projektu okno narzędzi skanuje drzewo projektu oraz wszystkie otwarte
  pliki spoza niego. Pomija to, co wyklucza `.gitignore`, i każdy folder
  `node_modules`, dopóki włączone jest **Wyklucz z wyszukiwania pliki i foldery
  z .gitignore** (Ustawienia → Wyszukiwanie).
- W oknie **Brak projektu** okno narzędzi wyświetla tylko bieżącą kartę i
  nadąża za twoją edycją. Jest ukryte, razem z przyciskiem na pasku, dopóki karta
  nie ma żadnych TODO; niezapisany nowy plik liczy się jako plik bez TODO. Jeśli było
  otwarte, gdy zostało ukryte, wraca przy następnej karcie lub edycji, która ma TODO.
- Dopasowania są też widoczne jako **paski przeglądu** nad paskiem przewijania i na
  krawędzi minimapy, każdy w kolorze swojego wzorca. Kliknij pasek, aby przejść,
  najedź na niego, aby zobaczyć wiersz.

## Wzorce

Wzorce konfigurujesz w **Ustawienia → TODO → Wyróżnianie TODO**. Każdy wiersz ma
pole włączenia, nazwę, wyrażenie regularne, selektor koloru, **Aa** (uwzględnianie
wielkości liter) i przycisk usuwania. Domyślnie dostępnych jest sześć, każdy we własnym kolorze: **TODO**,
**FIXME**, **HACK**, **NOTE**, **XXX** i **DONE**. Szybko dodasz nowy z
palety poleceniem **TODO: Dodaj wzorzec wyróżnienia…** (`todo.addPattern`).

- **Dodaj wzorzec** dodaje pusty wiersz z kursorem w polu nazwy. Wpisz nazwę,
  na przykład `BUG`, a wyrażenie regularne uzupełni się jako `\bBUG\b`, czyli nazwa jako całe słowo.
  Dopóki wyrażenie regularne jest tym wynikającym z nazwy, zmiana nazwy wzorca zmienia też je;
  wyrażenie, które napiszesz sam, pozostaje nietknięte.
- Wiersz wymaga nazwy i wyrażenia regularnego. Pusta nazwa, puste wyrażenie albo
  niepoprawne wyrażenie zabarwia pole na czerwono z powodem w podpowiedzi i nie jest
  zapisywane, dopóki tego nie poprawisz.
- Przycisk usuwania pyta przed usunięciem wzorca; domyślny jest przycisk
  **Anuluj**.

## TODO ze strukturą

Dopasowanie może mieć po słowie kluczowym tag i priorytet:

```
// TODO [auth] (high) fix token refresh
```

Postać to `KEYWORD [tag] (priority) description`. Wymagane jest tylko słowo kluczowe;
tag i priorytet są opcjonalne i występują w tej kolejności. Dwukropek
tuż po słowie kluczowym jest dozwolony (`TODO: fix it`). Priorytet to jedno z
`critical`, `high`, `medium` lub `low`, w dowolnej wielkości liter. Każda część ma
własny kolor, ustawiany w **Ustawienia → TODO → Kolory części TODO** lub poleceniem
`todo.setPartColor`.

Selektor **Grupuj wg:** okna narzędzi grupuje dopasowania według: **Plik**,
**Priorytet**, **Tag** lub **Słowo kluczowe**. Kliknij dopasowanie prawym przyciskiem, aby edytować je w
źródle: **Oznacz jako wykonane** zmienia jego słowo kluczowe na `DONE` (**Otwórz ponownie** to odwraca),
**Priorytet** ustawia lub usuwa priorytet, a **Edytuj opis…** zmienia
tekst. Te same akcje działają na zaznaczonym dopasowaniu z palety:
`todo.markSelectedDone`, `todo.reopenSelected`, `todo.setSelectedPriority` i
`todo.editSelectedDescription`.

## Polecenia

| Działanie | Polecenie | Klawisz Emacs |
| --- | --- | --- |
| Przełączenie okna narzędzi TODO | `tool.todo` | `M-g o` |
| Odświeżenie skanowania | `todo.refresh` | (paleta) |
| Dodanie wzorca | `todo.addPattern` | (paleta) |
| Następne / poprzednie TODO | `todo.next` / `todo.previous` | `M-g ]` / `M-g [` |
| Ustawienie koloru części | `todo.setPartColor` | (paleta) |

Wyróżnianie działa poza wątkiem interfejsu i z opóźnieniem (debounce), a skanowanie projektu jest
leniwe (tylko gdy okno narzędzi jest otwarte lub odświeżane), więc kosztuje niewiele.
Bez projektu `tool.todo` i `todo.refresh` na karcie bez TODO mówią o tym
na pasku stanu, zamiast otwierać puste okno. Użyj
*Widok: Przełącz wyróżnianie TODO*, aby je wyłączyć.

---
title: Makra klawiaturowe
description: "Nagraj sekwencję edycji i odtwórz ją, nazwij i zapisz makra, przypisz im klawisze."
source: 93c381730e3f
---

Editora nagrywa i odtwarza **makra klawiaturowe** w stylu Emacsa. Nagrywanie rejestruje
wierny, przepleciony strumień wywołanych poleceń i dosłownie wpisanego tekstu, a
odtwarzanie odtwarza dokładnie tę samą sekwencję, więc odtwarzane pisanie przechodzi przez te same
mechanizmy automatycznego domykania i automatycznych wcięć co pisanie na żywo.

## Nagrywanie i odtwarzanie

| Działanie | Polecenie | Klawisz Emacs |
| --- | --- | --- |
| Rozpocznij nagrywanie | `macro.startRecording` | `F3` |
| Zakończ nagrywanie | `macro.stopRecording` | `F4` |
| Rozpocznij lub zakończ nagrywanie | `macro.toggleRecording` | (paleta) |
| Anuluj nagrywanie | `macro.cancelRecording` | (paleta) |
| Odtwórz ostatnie makro | `macro.replayLast` | `C-x e` |
| Odtwórz N razy | `macro.replayLastN` | (paleta) |

Pozostałe mapy klawiszy domyślnie przypisują mniejszy zestaw: **Ctrl+Shift+R** rozpoczyna lub
kończy nagrywanie w mapie klawiszy CUA, a **Ctrl+Shift+Q** odtwarza ostatnie makro
w mapie klawiszy Sublime Text. **Rozpocznij nagrywanie**, **Zakończ nagrywanie** i
**Odtwórz ostatnie** są bezpośrednio w menu **Narzędzia**; **Anuluj nagrywanie**, **Odtwórz
ostatnie N razy** i polecenia zapisanych makr są w jego podmenu **Makra**. Każde
polecenie makr jest w palecie poleceń i można mu przypisać klawisz w
[Ustawienia → Mapy klawiszy](/docs/keymaps).

Podczas nagrywania pasek stanu pokazuje **● REC**; kliknij go, aby zakończyć. **Esc** (lub
`C-g` w mapie klawiszy Emacs), gdy fokus jest w dokumencie, anuluje nagrywanie
i zachowuje poprzednie makro. Nagranie, w którym nic nie ma, także zostawia
poprzednie makro na miejscu.

### Co jest nagrywane

- Polecenia, które wywołujesz klawiszem, z menu lub z palety.
- Tekst, który wpisujesz, w tym wpisywanie przy kilku kursorach i tekst z metody
  wprowadzania.
- Klawisze, które działają, zamiast wpisywać: Enter, Tab, Shift+Tab, Backspace, strzałki,
  Escape. Są odtwarzane tą samą drogą co klawisz, więc odtworzony Tab
  rozwija fragment kodu lub wcina dokładnie tak jak na żywo.
- **Pola zapytań.** Tekst i klawisze wpisane w pasek wyszukiwania, nakładkowe pole zapytania lub
  selektor są nagrywane i odtwarzane w tym samym polu. Nagranie `C-s`, `foo`,
  Enter, Esc odtwarza się jako wyszukiwanie *foo*. Esc w polu zapytania zamyka
  je i zostaje nagrany; nie anuluje nagrywania.
- Prefiks liczbowy: `C-u 5`, a po nim klawisz, jest nagrywany tak, jak go wpisano.

Kliknięcia myszą nie są nagrywane, więc przesuwaj kursor klawiaturą. Polecenia,
które otwiera blokujące okno dialogowe, nie da się oskryptować: to, co robisz w oknie, nie
jest nagrywane, a odtwarzanie czeka na tym kroku na ciebie. W obu przypadkach podczas
nagrywania na pasku stanu pojawia się podpowiedź.

![Shelf.java podczas nagrywania makra: komentarz właśnie wpisany na końcu wiersza, Nagrywanie makra… po lewej stronie paska stanu i czerwony znacznik REC po prawej](/screenshots/docs/macro-recording.png "Podczas nagrywania pasek stanu pokazuje REC; kliknij go, aby zakończyć.")

### Odtwarzanie

Jedno odtworzenie to **jeden krok cofania**, podobnie jak odtworzenie z licznikiem: jedno Cofnij
wycofuje wszystko, co zrobiło. Licznik podasz poleceniem **Makro: Odtwórz ostatnie N razy**
lub argumentem prefiksowym (`C-u 50 C-x e`); licznik jest ograniczony do 10 000.

Długie odtwarzanie działa porcjami, więc okno pozostaje responsywne. Pasek stanu
pokazuje postęp (*Odtwarzanie makra… 120 z 500*), a **Esc** je zatrzymuje. Gdy
kroków nie udało się wykonać, pasek stanu mówi dlaczego: wpisywanie jest pomijane w buforze
tylko do odczytu, a krok, którego polecenie nie istnieje, jest pomijany i wymieniany z nazwy.

## Zapisywanie i ponowne użycie

| Działanie | Polecenie |
| --- | --- |
| Nazwij i zapisz ostatnie makro | `macro.nameAndSave` |
| Uruchom zapisane makro | `macro.runSaved` |
| Usuń zapisane makro | `macro.deleteSaved` |

![Pole zapytania Makro: Nazwij i zapisz ostatnie nad edytorem z wpisaną nazwą mark-reviewed, przyciskami Anuluj i Zapisz oraz komunikatem o nagranym makrze (2 kroki) na pasku stanu](/screenshots/docs/macro-save.png "Nazwij i zapisz ostatnie zachowuje nagranie pod nazwą, którą możesz później uruchomić.")

Zapisane makra są zachowywane między sesjami (w `macros.json` w twoim
[folderze konfiguracji](/docs/configuration)). Każde zapisane makro staje się osobnym poleceniem
palety, wyświetlanym jako **Makro: ‹nazwa›**, więc możesz **przypisać mu skrót** w
[Ustawienia → Mapy klawiszy](/docs/keymaps) jak każdemu innemu poleceniu. Zapisanie pod nazwą,
która jest już zajęta, pyta przed zastąpieniem, a usunięcie zapisanego makra najpierw pyta
i usuwa jego skrót klawiszowy.

**Ustawienia → Makra** wyświetla zapisane makra; możesz tam zmienić nazwę makra, edytować
jego kroki, usunąć je lub przypisać mu skrót klawiszowy. Kroki edytuje się według rodzaju:
krok polecenia selektorem poleceń, krok tekstowy jako tekst wielowierszowy, a krok
klawisza przez naciśnięcie klawisza. Krokiem klawisza może być dowolny klawisz, także Tab, Enter i Esc:
w tym polu Esc jest nagrywany i nie zamyka Ustawień. Krok można
oznaczyć jako wpisany w pole zapytania, a nie w dokument. **W górę** i
**W dół** zmieniają kolejność zaznaczonego kroku, a **Usuń krok** go usuwa.

Twoje zmiany są stosowane, gdy klikniesz **Zapisz**, przełączysz się na inne makro lub zamkniesz
Ustawienia; **Przywróć** je odrzuca. Dwa makra nie mogą mieć tej samej nazwy: strona mówi
o tym podczas wpisywania, a makro zachowuje starą nazwę. **Usuń makro** najpierw pyta,
z Anuluj jako odpowiedzią domyślną. W wierszu **Skrót klawiszowy** przycisk **Nagraj** ustawia
skrót makra, a **Usuń** go odbiera.

Makro może uruchomić inne zapisane makro jako jeden ze swoich kroków. Makro, które uruchomiłoby
samo siebie, bezpośrednio lub przez inne, zatrzymuje się z komunikatem.

`macros.json` to plik z wersją (wersja 2). Każde makro jest przechowywane z identyfikatorem,
do którego odwołuje się jego skrót klawiszowy, więc zmiana nazwy makra zachowuje jego skrót. Plik
zapisany przez wcześniejszą wersję Editory jest migrowany przy pierwszym odczycie, a istniejące
skróty klawiszowe są zachowywane.

## Uwagi

Mechanizmy nagrywania są nieaktywne, gdy nie nagrywasz, więc nie ma kosztu w
bezczynności. Makra nie są częścią [synchronizacji ustawień](/docs/settings-sync). Ich skróty
klawiszowe są synchronizowane z pozostałymi skrótami, ale na komputerze, który nie
ma danego makra, skrót nic nie robi.

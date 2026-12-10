---
title: Motywy i czcionki
description: "Motywy kolorystyczne edytora, dołączone czcionki o stałej szerokości i powiększenie tekstu."
source: 3556a63ceb37
---

Ustawienia wyglądu znajdują się w **Ustawienia → Wygląd**, gdzie jest też podgląd na żywo,
który zmienia kolory w miarę wprowadzania zmian.

## Motywy

**Editora Light** i **Editora Dark** to własna para aplikacji, oparta na
palecie z jej ikony: morski akcent, granatowe jak atrament tło i barwinkowy kolor zarezerwowany
dla skrótów klawiszowych. Od nich zaczyna świeża instalacja.

W sumie dostępnych jest trzydzieści motywów:

- **Editora** (jasny i ciemny), domyślny
- **High Contrast Light** i **High Contrast Dark**, z czarnym lub białym
  tłem oraz tekstem, akcentami i kolorami składni o kontraście 7:1 lub lepszym
- **Primer** (w stylu GitHuba), **Nord** i **Cupertino**, każdy w wersji jasnej i ciemnej
- **Dracula**
- Zestaw społeczności z dziewiętnastoma motywami w dwunastu rodzinach: Army, Autumn, Blacky,
  Blue, Browny, Fall, Navy, News, Spring, Summer, Winter i Yacht (siedem
  z nich w wersji jasnej i ciemnej)

**System**, pierwszy w selektorze motywu aplikacji, nie jest osobnym motywem: to
Editora Light, gdy system jest ustawiony na jasny wygląd, i Editora Dark, gdy jest
ustawiony na ciemny, a przełącza się, gdy tylko zmieni się system, bez ponownego uruchamiania.

Gdy w Windows włączony jest tryb wysokiego kontrastu, Editora sama przełącza się na High Contrast
Light lub High Contrast Dark, zależnie od tego, który pasuje do schematu Windows,
i wraca do twojego motywu, gdy tryb się kończy.

Elementy interfejsu aplikacji mają motyw z AtlantaFX; powierzchnia edytora, margines, tokeny składni
i drzewo projektu mają motywy ustawiane osobno. Selektor **Motyw edytora** zaczyna się od
**Automatyczny**, który podąża za motywem aplikacji. Wybrany tam motyw zostaje, gdy
motyw aplikacji się zmieni; wybierz ponownie **Automatyczny**, aby znów za nim podążać.
Motyw edytora można też osobno ustawić na **System**, aby podążał za jasnym lub ciemnym
ustawieniem systemu niezależnie od motywu aplikacji.

Oba selektory grupują motywy pod nagłówkami **Jasne** i **Ciemne**, a
członkowie jednej rodziny stoją obok siebie. Twoje własne motywy są na końcu, pod nagłówkiem
**Twoje motywy**. Nagłówki to tylko tytuły: mysz i klawisze strzałek je
pomijają.

![Selektor Ustaw motyw aplikacji nad edytorem: pole filtru nad listą, która zaczyna się od Editora Light, Editora Dark, Primer, Nord, Cupertino, Dracula oraz motywów Army i Autumn](/screenshots/docs/theme-picker.png "Ustaw motyw aplikacji wyświetla każdy motyw; pisz, aby filtrować.")

[Terminal](/docs/terminal#colors-and-font) również podąża za motywem edytora,
chyba że nadasz mu własny schemat kolorów w **Ustawienia → Terminal →
Motyw**.

### Co oznaczają kolory

Kolory mają stałe znaczenie w całym interfejsie i podążają za
motywem, zamiast być stałymi wartościami pasującymi tylko do jednego tła:

| Kolor | Oznacza |
| --- | --- |
| Bursztynowy | Jeszcze niezapisane — niezapisana karta, bufor tylko do odczytu lub zawężony, migawka |
| Czerwony | Zepsute |
| Zielony | Zweryfikowane |
| Oliwkowy / fioletowy | W Gicie nieśledzony / ze zmienioną nazwą |
| Barwinkowy | Skrót klawiszowy i tylko skrót klawiszowy |

Etykiety klawiszy (w palecie poleceń, na ekranie powitalnym, w menu oraz na stronie Mapy klawiszy
okna Ustawień i w polach skrótów) biorą kolory z
motywu aplikacji, niezależnie od motywu edytora, więc pozostają czytelne w każdym dołączonym
motywie.

Podgląd Markdown może mieć motyw niezależny od aplikacji, z własnym
przełącznikiem jasny/ciemny (przycisk słońca/księżyca w kontrolce powiększenia podglądu), więc możesz
czytać jasną stronę w stylu GitHuba w ciemnym edytorze.

**Motywy użytkownika**: umieść własny plik CSS motywu w folderze `themes/` (motyw aplikacji + edytora) lub
`editor-themes/` (tylko edytor) w [katalogu konfiguracji](/docs/configuration),
a dołączy do selektora pod nazwą swojego pliku. Wiersz **Twoje własne motywy** na
stronie Wygląd ma linki **Otwórz folder motywów** i **Przeładuj motywy**;
*Motyw: Przeładuj motywy użytkownika* (`theme.reloadUserThemes`) przeładowuje je tak samo z
palety, bez ponownego uruchamiania.

## Czcionki

Z aplikacją dostarczanych jest pięć rodzin czcionek o stałej szerokości, więc nic nie trzeba instalować w systemie:

- **JetBrains Mono** (domyślna)
- **Cascadia Code**
- **Fira Code**
- **IBM Plex Mono**
- **Source Code Pro**

Są wymienione na początku selektora czcionek, oznaczone „(dołączona)”, przed
systemowymi rodzinami o stałej szerokości. Wyświetlane są tylko czcionki o stałej szerokości. Grubość lub styl,
który czcionka instaluje jako osobną rodzinę (na przykład „IBM Plex Mono Light”), jest
pomijany, gdy wymieniona jest sama rodzina; podobnie pomijane są czcionki matematyczne i symboli.

**Sam interfejs** jest złożony czcionką **Inter** na każdej platformie, więc Editora wygląda
tak samo wszędzie, gdzie ją uruchomisz, zamiast dziedziczyć domyślną czcionkę interfejsu
każdego systemu. Podgląd Markdown i tekst w PDF również używają Inter.

## Powiększenie tekstu

Powiększaj tekst edytora niezależnie od skonfigurowanego rozmiaru czcionki:

| Akcja | Domyślny klawisz |
| --- | --- |
| Powiększ | `C-=` |
| Pomniejsz | `C--` |
| Przywróć | `C-0` |

Polecenia to **Widok: Powiększ tekst**, **Widok: Pomniejsz tekst** i **Widok:
Przywróć rozmiar tekstu** (`view.textZoomIn`, `view.textZoomOut`, `view.textZoomReset`),
w menu **Widok → Powiększenie** na pasku menu. Ctrl+kółko myszy również powiększa, a pasek stanu
ma przyciski `−` / `+`. Gdy aktywny bufor to podgląd Markdown, te same
gesty powiększają podgląd zamiast tekstu edytora, a gdy w aktywnej karcie jest obraz lub
PDF, powiększają go, tak jak jego przyciski `−`, `+` i `1:1`. Poziom
powiększenia jest zapisywany jako `fontZoom`. Nie ma pola w Ustawieniach,
ale gdy tekst jest powiększony, strona Wygląd informuje o tym pod **Rozmiar czcionki**
(„Powiększenie tekstu wynosi 160%, więc edytor i podgląd pokazują 29 px.”) z linkiem
**Przywróć powiększenie**, a podgląd na żywo używa powiększonego rozmiaru.

## Powiększenie interfejsu

**Powiększenie interfejsu** skaluje jednocześnie menu, pasek narzędzi, karty, okna narzędzi, okna dialogowe
i pasek stanu, od 80% do 200% w krokach co 10%. Tekst edytora
zachowuje własne [powiększenie tekstu](#text-zoom), więc oba można ustawić niezależnie.

| Akcja | Polecenie |
| --- | --- |
| Powiększ | `view.uiZoomIn` (**Widok: Powiększ interfejs**) |
| Pomniejsz | `view.uiZoomOut` (**Widok: Pomniejsz interfejs**) |
| Przywróć 100% | `view.uiZoomReset` (**Widok: Przywróć rozmiar interfejsu**) |

Są w menu **Widok → Powiększenie**, obok poleceń powiększenia tekstu, i nie mają
domyślnego klawisza. **Powiększenie interfejsu** na stronie Wygląd w Ustawieniach ustawia
tę samą wartość. Zmiana dotyczy od razu wszystkich otwartych okien i jest zachowywana między
uruchomieniami.

Nie wpływa to na drukowane i eksportowane strony. Pasek i rozmiar okna
[Podgląd wydruku](/docs/print-pdf) podążają za powiększeniem
interfejsu, natomiast jego strona w skali 100% jest rysowana tak duża jak otaczający ją tekst i drukuje się
dokładnie tak jak wcześniej.

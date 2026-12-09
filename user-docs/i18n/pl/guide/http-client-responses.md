---
title: Wysyłanie żądań i odpowiedzi
description: "Uruchamianie jednego żądania lub pliku, wyniki w wierszach żądań, widok odpowiedzi, nieudane żądania, wyniki Uruchom wszystkie i historia żądań."
source: 15b148cf72ec
---

Część strony [Klient HTTP](/docs/http-client).

| Działanie | Polecenie | Klawisz Emacs | Inne mapy klawiszy |
| --- | --- | --- | --- |
| Uruchomienie żądania przy kursorze | `http.runRequest` | `C-c C-c` (lub ▶ na marginesie) | CUA, Sublime Text, VS Code, IntelliJ: Ctrl+Alt+R |
| Uruchomienie wszystkich żądań w pliku | `http.runFile` | `C-c C-r` | CUA, Sublime Text, VS Code, IntelliJ: Ctrl+Alt+Shift+Enter |
| Anulowanie uruchomionego żądania | `http.cancelRequest` | `C-c C-k` | CUA, Sublime Text, VS Code, IntelliJ: Ctrl+Alt+K |
| Wybór środowiska | `http.selectEnvironment` | (paleta, pigułka Śr. lub pasek stanu) | — |
| Pokazanie lub ukrycie wyników za wierszami żądań | `http.toggleInlineResults` | (paleta) | — |
| Skopiowanie żądania jako polecenia curl | `http.copyAsCurl` | (ikona Kopiuj jako cURL) | — |
| Zamiana polecenia curl ze schowka w żądanie | `http.importCurl` | (paleta) | — |
| Otwarcie treści odpowiedzi w osobnej karcie | `http.openResponseInTab` | (ikona Otwórz w karcie) | — |

Kolumna **Klawisz Emacs** to domyślna mapa klawiszy Emacs; **Inne mapy klawiszy** podaje
skróty, które przypisują mapy klawiszy CUA, Sublime Text, VS Code i IntelliJ IDEA (—, gdzie
żadna tego nie robi). Na macOS używają one zwykle ⌘ zamiast Ctrl;
[spis skrótów klawiszowych](/keybindings) wymienia każdą mapę klawiszy.

![Plik .http z żądaniem GET i jego obsługą odpowiedzi, a obok panel odpowiedzi: przycisk Uruchom, pigułka statusu 200 OK, wybór odpowiedzi, karty Treść, Nagłówki, Żądanie i Notatki oraz sformatowana treść JSON](/screenshots/docs/http-response.png "Uruchamianie żądania: odpowiedź otwiera się obok pliku.")

W innych mapach klawiszy Uruchom żądanie to `Ctrl+Alt+R`, Uruchom wszystkie to
`Ctrl+Alt+Shift+Enter`, a Anuluj to `Ctrl+Alt+K` (`Option+Cmd+R`,
`Option+Cmd+Shift+Enter` i `Option+Cmd+K` na macOS w mapach klawiszy CUA, Sublime i VS
Code). Kursor może być w dowolnym miejscu sekcji żądania, łącznie z jej
wierszem `###`. **Uruchom plik** i menu kontekstowe edytora na pliku `.http`
również uruchamiają jego żądania. Gdy żądanie działa, jego ▶ zmienia się w ■; kliknij je,
aby anulować.

Plik `.http` nie musi być zapisany, aby wysyłać żądania. Plik bez nazwy używa
plików środowisk projektu, a jego odpowiedzi są zachowywane, gdy go zapiszesz.
Żądanie, które potrzebuje folderu pliku (plik treści, cel `>>`, `$dotenv`), nie jest
wysyłane, dopóki plik nie zostanie zapisany. Żądań z pliku zdalnego (SFTP) nie można jeszcze uruchamiać
z tej maszyny; Editora informuje o tym zamiast je wysyłać.

Odpowiedź pojawia się jako własny **podgląd** pliku `.http`, w tym samym
widoku Edytor / Podział / Podgląd, którego używa każdy inny bogaty typ pliku, więc odpowiedź
stoi obok żądania, które ją wywołało. Uruchomienie żądania z ▶ na marginesie
automatycznie otwiera podział, a tryb widoku jest zapamiętywany dla każdego pliku. Przełączaj
widoki przez `view.togglePreview` i `view.toggleSplitPreview` albo pływający
przełącznik trzech trybów w prawym górnym rogu. Escape w widoku odpowiedzi wraca do
edytora, a treść, nagłówki i tekst Żądanie reagują na klawisze ruchu i
kopiowania twojej mapy klawiszy (`M-w`, `C-n`, `M->` w Emacsie).

## Wyniki w wierszach żądań

Po uruchomieniu żądania jego wiersz z metodą i adresem URL pokazuje, jak poszło, za
tekstem: `200 OK · 83 ms · ✗ 1 of 3 tests`, `404 Not Found · 1 ms`,
`Connection refused` lub `Not sent`. Status ma kolor wyniku,
nieudane testy i błędy skryptów są czerwone, a zaliczone testy są pokazywane dyskretnie
(`✓ 3 tests`). ▶ na marginesie także przyjmuje kolor wyniku: bursztynowy dla
4xx, czerwony dla 5xx, niepowodzenia lub nieudanych testów, a kolor akcentu dla 3xx;
sukces zachowuje zielony ▶.

- Kliknij wynik, aby pokazać tę odpowiedź (widok Edytor przełącza się na Podział);
  najedź na niego, aby zobaczyć, kiedy żądanie zostało uruchomione.
- Tekst jest rysowany za wierszem, nigdy do niego nie jest dodawany: nie jest kopiowany,
  przeszukiwany, zapisywany ani cofany.
- Wyniki pochodzą z [historii](#history) pliku, więc wracają, gdy
  ponownie otworzysz plik. Wynik zostaje, dopóki wiersz z metodą i adresem URL wygląda tak jak
  w chwili uruchomienia żądania; zmień ten wiersz, a wynik zniknie. Edycja
  nagłówków lub treści go zachowuje.
- Anulowane żądanie zostawia poprzedni wynik, bo nie jest zapisywane w
  Historii.

**Pokazuj wyniki po każdym wierszu żądania**, w sekcji HTTP Client strony
**Ustawienia → Web**, wyłącza je (domyślnie włączone), podobnie jak
**HTTP: Przełącz wyniki po wierszach żądań**.

## Widok odpowiedzi

Widok odpowiedzi ma jeden wiersz nagłówka, rząd kart i zawartość karty.

**Wiersz nagłówka** zawiera **Uruchom** z klawiszem uruchamiania obok, potem status
jako kolorową pigułkę (`200 OK`), czas i rozmiar (`32 ms · 44 B`),
środowisko, w którym wysłano żądanie, oraz wybór **Historia**. Najedź na
status, aby zobaczyć pełny wiersz statusu i czas wysłania żądania. **Uruchom** wysyła
ponownie żądanie, z którego pochodzi pokazana odpowiedź, odnalezione po nazwie (lub
metodzie i adresie URL), nawet jeśli plik się od tego czasu zmienił; zmienia się w **Anuluj**, gdy
żądanie działa.

**Karty** to:

| Karta | Co pokazuje |
| --- | --- |
| **Treść** | Treść odpowiedzi (karta domyślna) |
| **Nagłówki** | Protokół i status (`HTTP/2 200 OK`), a potem nagłówki jako tabela nazw i wartości, z ich liczbą na karcie |
| **Testy** | [Testy](/docs/http-client-scripts) żądania, log skryptów i ewentualny błąd; licznik pokazuje zaliczone z wszystkich, na czerwono, gdy któryś się nie powiódł |
| **Żądanie** | Żądanie takie, jakie zostało wysłane, z wypełnionymi zmiennymi, oraz adres, pod którym zakończyło się przekierowanie |
| **Notatki** | Ostrzeżenia (nierozwiązane zmienne, pominięte skrypty, nagłówki, których nie dało się wysłać, przekierowanie do innego hosta, które niosło własne nagłówki) i pliki zapisane przez `>>`; licznik jest bursztynowy, gdy jest ostrzeżenie |

Nagłówki, Testy i Notatki pojawiają się tylko wtedy, gdy coś zawierają. Uruchomienie
otwiera się na karcie **Testy**, gdy test lub skrypt się nie powiódł, a na karcie **Treść**, gdy
żądanie nie dostało odpowiedzi; ostrzeżenia nigdy nie przełączają kart. W pozostałych przypadkach wybrana karta
zostaje między uruchomieniami, dopóki odpowiedź ją ma. Klawisze strzałek, Home i End przechodzą
między kartami. W tabeli Nagłówki kliknij prawym przyciskiem, aby skopiować wartość, nagłówek lub wszystkie
nagłówki; klawisz kopiowania kopiuje zaznaczone wiersze (`http.copyHeaderValue`,
`http.copyAllHeaders`).

**Akcje** są na końcu paska kart jako ikony: **Zawijaj** (długie wiersze treści,
`http.toggleResponseWrap`; karta Żądanie zawsze zawija), **Kopiuj jako cURL**, **Otwórz w karcie** i
**Zapisz odpowiedź**. Ich podpowiedzi pokazują ich klawisze. **Wyczyść** jest w menu **⋯**.
W wąskim panelu najpierw zwęża się wybór Historia, potem znikają czas i rozmiar,
a potem Historia przechodzi do drugiego wiersza; ikony chowają się w menu ⋯,
a potem karty pokazują tylko swoje liczniki.

**Treść** jest dekodowana z gzip lub deflate i układana według typu:

- JSON jest formatowany z wcięciem 2 spacji, po jednym polu lub elemencie tablicy w
  wierszu (`"id": 42`), z `[]` / `{}` dla pustych. NDJSON pokazuje po jednej wartości w
  wierszu, a **Zapisz odpowiedź** i **Otwórz w karcie** nadają treści wysłanej jako
  `application/x-ndjson` rozszerzenie `.jsonl`, więc otwiera się jako
  [JSON Lines](/docs/languages#supported-languages).
- Jednowierszowy HTML jest wcinany, po jednym elemencie blokowym w wierszu, a tekst w wierszu zostaje
  w wierszu swojego bloku (`<h1>Not Found</h1>`). `pre`, `script`, `style` i
  komentarze są zachowywane dokładnie; HTML, który serwer już wciął, zostaje bez zmian.
- Jednowierszowy XML jest wcinany.
- Obraz jest pokazywany jako obrazek, z podpisem (`PNG · 160 × 160 · 858 B`),
  szachownicą pod przezroczystymi pikselami oraz **Dopasuj** / **100%**
  (`http.imageFit`, `http.imageActualSize`). Dopasuj, domyślne, tylko
  pomniejsza obrazek.
- Inne treści binarne są streszczane.

Układ dotyczy tylko widoku: **Zapisz odpowiedź** i **Otwórz w karcie** dają
treść dokładnie taką, jak ją otrzymano. Odpowiedzi ponad 50 MB są przycinane, a widok o tym informuje.

**Kopiuj jako cURL** tworzy polecenie dla bash lub zsh, które można bezpiecznie wkleić i które
odtwarza to, co zostało wysłane, łącznie z treściami z plików, formularzami, uwierzytelnianiem Digest i
przekierowaniami, typami części multipart i wersją HTTP, także dla odpowiedzi
przywróconej z historii. **Importuj cURL** wczytuje polecenie curl ze schowka
(„Copy as cURL” z przeglądarki, `curl.exe` lub wiersz `$ curl` z README) do aktywnego pliku `.http` albo do nowej karty, gdy
żaden plik `.http` nie jest aktywny; wiersze treści, których format by nie wysłał (od wiersza `>`,
`<>` lub `###`), stają się komentarzami, więc wklejone polecenie nigdy nie dodaje
obsługi odpowiedzi. **Zapisz odpowiedź** zapisuje treść dokładnie taką, jak ją
otrzymano (obraz zapisuje się jako obraz); tekst ze statusem i nagłówkami to
druga możliwość w oknie dialogowym.

## Przed uruchomieniem, w trakcie i po nim

- **Przed pierwszym uruchomieniem** i po **Wyczyść** karta Treść podaje, co Uruchom
  wyśle („Uruchomienie wyśle **Get a user**”, żądanie przy kursorze), pokazuje klawisz
  uruchamiania i wymienia żądania pliku. Kliknij jedno albo przejdź do niego i naciśnij Enter,
  aby je uruchomić.
- **Gdy żądanie działa**, status pokazuje „Wysyłanie Get a user… 1,2 s”
  („Wysyłanie 3 z 10: …” w Uruchom wszystkie), z cienką linią postępu pod
  wierszem nagłówka. Karta Treść pokazuje wiersz **Poprzednia** („Poprzednia: 200 OK ·
  16:42:31 · Get a user”) zamiast starej treści; kliknij go, aby zobaczyć tę odpowiedź.
- **Po Anuluj** status pokazuje „Anulowano po 4,2 s”, wiersz Poprzednia
  wraca, a Historia pokazuje tę odpowiedź jako zaznaczoną.
- **Gdy czeka pytanie o zaufanie** (dla [sekretów](/docs/http-client#secrets-and-trusted-folders) lub
  [skryptów](/docs/http-client-scripts#what-a-handler-may-do)), panel pokazuje „Oczekiwanie na Twoją odpowiedź…”,
  bez zegara: nic jeszcze nie zostało wysłane, a czas zaczyna biec, gdy odpowiesz.
  Anulowanie, gdy pytanie jest otwarte, wraca do tego, co było pokazane wcześniej.

## Gdy żądanie się nie powiedzie

Żądanie, które nie dostało odpowiedzi, otwiera się na karcie Treść z kartą informacyjną:

- tytuł podający, co poszło nie tak: **Połączenie odrzucone**, **Nie znaleziono hosta**,
  **Host nieosiągalny**, **Przekroczono czas**, **Problem z certyfikatem**, **Bezpieczne
  połączenie nie powiodło się**, **Połączenie zamknięte**, **To nie jest serwer HTTP**, **Nieprawidłowy
  adres URL**, **Nie wysłano** lub **Skrypt przed żądaniem nie został uruchomiony**;
- wyjaśnienie jako zdanie, które można zaznaczyć i skopiować, na przykład
  „Połączenie odrzucone — czy serwer nasłuchuje na …?”;
- **Uruchom ponownie** i **Kopiuj jako cURL** (wyłączone dla żądania, którego nigdy nie wysłano),
  a także **Pokaż wyjście skryptu**, gdy skrypt przed żądaniem nie został uruchomiony.

## Wyniki Uruchom wszystkie

Po Uruchom wszystkie lista jego żądań stoi między wierszem nagłówka a
kartami.

- **Wiersz tytułu** podaje wynik jako kolorową pigułkę („Nie powiodło się 3 z 10”,
  „Wszystkie 10 zakończone powodzeniem”, „Anulowano · uruchomiono 2 z 4”), „testy nie powiodły się w 2 żądaniach” na
  czerwono, gdy tak się stało, oraz czas trwania uruchomienia. **Tylko niepowodzenia** zostawia
  żądania, które się nie powiodły, nie zostały wysłane lub miały nieudany test
  (`http.toggleOnlyFailures`), a szewron zwija listę.
- **Każdy wiersz** pokazuje status (kod, „niepowodzenie” lub „nie wysłano”),
  nazwę żądania z metodą i ścieżką, jego czas i testy (`✗ 2/3`,
  `✓ 3` lub `—`).
- **Zaznaczenie wiersza** pokazuje tę odpowiedź w kartach. Po zakończeniu uruchomienia zaznaczane jest pierwsze nieudane
  żądanie, a w przeciwnym razie pierwsze, którego testy się nie powiodły.
  Enter lub dwukrotne kliknięcie przechodzi do żądania w edytorze; kliknij prawym przyciskiem, aby
  wybrać **Uruchom ponownie**, **Kopiuj jako cURL** lub **Przejdź do żądania**
  (`http.runSelectedAgain`, `http.goToSelectedRequest`).

Lista zajmuje najwyżej około 40% panelu i przewija się osobno. Znika
przy następnym uruchomieniu i po **Wyczyść**. Anulowane Uruchom wszystkie zachowuje i wymienia
żądania, które zdążyły się zakończyć.

## Historia

Wybór **Historia** w wierszu nagłówka zawiera ostatnie odpowiedzi pliku,
każdą z nazwą żądania i czasem. Ostatnie 10 jest zapisywanych w folderze konfiguracji
Editory i wraca, gdy ponownie otworzysz plik. Zapisane treści są ograniczone do 1 MB,
a wartości nagłówków z poświadczeniami (Authorization, ciasteczka i nagłówki o nazwach
wskazujących na tokeny, sekrety, klucze API i hasła) są maskowane, podobnie jak każda wartość, którą
uruchomienie odczytało z `$processEnv`, `$env` lub `$dotenv`. Żądanie oznaczone
`# @no-log` nigdy nie jest zapisywane. **HTTP: Pokaż historię odpowiedzi…**
(`http.showHistory`) otwiera wybór z klawiatury, a **HTTP: Uruchom ponownie pokazane
żądanie** (`http.runShownAgain`) wysyła żądanie pokazanej wcześniejszej
odpowiedzi. **Wyczyść**, w menu ⋯ (`http.clearHistory`), opróżnia historię
pliku, łącznie z zapisaną kopią. Historia podąża za plikiem o zmienionej nazwie lub przeniesionym, jest
usuwana razem z usuniętym plikiem i jest wspólna dla wszystkich okien pokazujących plik.
**Eksportuj konfigurację** obejmuje ją tylko wtedy, gdy zaznaczysz „Dołącz historię odpowiedzi
HTTP”.

Ciasteczka trwają przez jedno uruchomienie: Uruchom wszystkie dzieli je między swoje żądania, a
żądanie uruchomione samodzielnie zaczyna bez żadnych.

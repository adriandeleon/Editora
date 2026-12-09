---
title: Wtyczki
description: "Instaluj wtyczki z rejestru, napraw tę, która nie działa, i napisz własną, aby rozszerzyć Editorę."
source: 0f1f04b1462d
---

Editorę można rozszerzać **wtyczkami**, które dodają polecenia, skróty klawiszowe, okna
narzędzi, pozycje menu edytora i segmenty paska stanu. Przejrzyj
[katalog wtyczek](/plugins), aby zobaczyć, co jest dostępne, albo napisz własną.

> Wtyczki są w wersji **Beta**: API jest na tyle ustalone, że można na nim budować, a wtyczka działa dalej między wydaniami,
> ale spodziewaj się nowych punktów rozszerzeń z wydania na wydanie. Wtyczki są **domyślnie wyłączone** i działają z pełnym
> dostępem (bez piaskownicy). Instaluj tylko wtyczki, którym ufasz.

## Instalowanie

1. Włącz wtyczki w **Ustawienia → Wtyczki** (albo poleceniem **Widok: Przełącz wtyczki**,
   `view.togglePlugins`). W trybie uproszczonego interfejsu wtyczki są wyłączone.
2. **Przeglądaj wtyczki…** (albo polecenie `plugins.browse`) instaluje z
   oficjalnego rejestru; **Zainstaluj z pliku…** (`plugins.installFromDisk`)
   instaluje lokalny plik `.zip`. Oba przyciski są przygaszone, gdy wtyczki są wyłączone. Lista
   wtyczek otwiera się w oknie głównym: okno Ustawienia usuwa się na bok, gdy
   lista się pojawia, i wraca na stronie Wtyczki, gdy się zamyka.
3. Przeczytaj okno **Włączyć tę wtyczkę?**, które wymienia, co wtyczka będzie robić
   (zobacz [Co pokazuje okno zgody](#what-the-consent-dialog-shows)), i
   wybierz **Włącz**. Do tego momentu nic w folderze wtyczek się nie zmienia: jeśli
   anulujesz, nic nie zostaje zainstalowane.
4. Uruchom ponownie Editorę, aby ją wczytać.

Możesz też sam skopiować folder wtyczki do `plugins/<id>/` w folderze konfiguracji,
kliknąć **Wczytaj ponownie wtyczki** i ją zaznaczyć (za tym samym oknem).

![Ustawienia na stronie Wtyczki: włączone Włącz wtyczki, sekcja Zainstalowane wtyczki z Wczytaj ponownie wtyczki i folderem wtyczek, przyciski Przeglądaj wtyczki i Zainstaluj z pliku oraz Adres URL rejestru](/screenshots/docs/settings-plugins.png "Ustawienia → Wtyczki z włączonymi wtyczkami, zanim jakakolwiek zostanie zainstalowana.")

Przeglądanie oznacza każdy wpis rejestru: **Zainstaluj**, **Zainstalowana**, **Dostępna
aktualizacja** (z wersją, którą masz), **Zainstalowana nowsza wersja**,
**Wymaga API wtyczek** *N* (przygaszone, nie do zainstalowania, dopóki nie zaktualizujesz Editory) albo **Przestarzała**
z powodem podanym przez rejestr. Przed pobraniem Editora pyta, czy
**zainstalować**, **zaktualizować** (stara → nowa wersja), **zainstalować ponownie** czy **obniżyć wersję**,
porównując wersje według zasad semver: `1.10` jest nowsza niż `1.9`, `rc10` nowsza niż
`rc2`, wersja przedpremierowa starsza niż jej wydanie, a początkowe `v` i metadane `+build`
są pomijane. Wpis z rejestru innego niż wbudowany podaje ten
rejestr w pytaniu, a przy wyłączonym **Wymagaj podpisanego rejestru**
pytanie mówi, kiedy rejestr nie jest podpisany zaufanym kluczem.

Zainstalowane wtyczki znajdują się w folderze konfiguracji w `plugins/<id>/`, gdzie
nazwa folderu to identyfikator wtyczki, a zbiór włączonych jest zapisywany w
`plugins.json`.

![Lista Przeglądaj wtyczki nad edytorem: pole filtra i wtyczki z rejestru, każda z wersją, Zainstaluj, wydawcą i opisem, takie jak Example Plugin, Lorem Ipsum, Text Tools, Insert Tools, Scratchpad i Format Runner](/screenshots/docs/plugin-browse.png "Przeglądanie wtyczek: wtyczki oficjalnego rejestru.")

### Aktualizowanie i usuwanie

Aktualizacja zastępuje folder wtyczki, ale zachowuje `plugins/<id>/data/`, gdzie
wtyczka przechowuje własne pliki. Jeśli odrzucisz aktualizację, wersja, którą miałeś,
pozostaje zainstalowana, a jeśli była włączona, pozostaje włączona.

Jeśli inna wtyczka deklaruje identyfikator wtyczki, którą masz zainstalowaną, Editora najpierw pyta
**Zastąpić** *A* **wtyczką** *B*?: zajęłaby miejsce tamtej wtyczki i
zapisanych przez nią danych.

**Usuń** w wierszu usuwa wtyczkę z tego wiersza, po pytaniu z nazwą
wtyczki, a gdy ma zapisane dane, z informacją, że dane też znikną. Jej `plugin.json` jest usuwany
na końcu, więc folder, którego nie da się całkiem usunąć, wciąż jest na liście i można go
usunąć ponownie.

Z klawiatury: **Wtyczki: Włącz wtyczkę…**, **Wtyczki: Wyłącz wtyczkę…**
i **Wtyczki: Usuń wtyczkę…** w palecie poleceń wybierają wtyczkę i robią
to, co pole wyboru i przycisk **Usuń** w jej wierszu.

Eksport konfiguracji pomija dane zapisane przez wtyczki, chyba że zaznaczysz
**Dołącz dane zapisane przez wtyczki** (pytanie pojawia się tylko wtedy, gdy jakaś wtyczka ma zapisane
dane). Folder danych wtyczki może zawierać tokeny, klucze lub notatki, więc zostaw to wyłączone
w eksporcie, który chcesz komuś udostępnić. Foldery tymczasowe instalatora nigdy nie są
eksportowane.

### Po aktualizacji Editory

Zainstalowane wtyczki działają dalej po aktualizacji Editory: ich foldery, ustawienia i twoja zgoda pozostają takie,
jakie były. Wtyczka przestaje się wczytywać tylko wtedy, gdy wymaga nowszego API wtyczek, niż ma twoja Editora; jej wiersz mówi wtedy
„wymaga API wtyczek N”, a aktualizacja Editory ją przywraca.

### Kiedy zmiany zaczynają obowiązywać

Wtyczki są wczytywane raz, przy starcie, a każde okno sesji uruchamia
wtyczki wczytane przy starcie, także okna otwierane później. Instalacja,
aktualizacja, włączenie, wyłączenie lub usunięcie wtyczki zaczyna obowiązywać przy następnym
starcie. Plik jar działającej wtyczki pozostaje otwarty, więc jej aktualizacja lub usunięcie jest stosowane
przy następnym starcie, zanim cokolwiek zostanie wczytane.

[Języki i serwery języka](#languages-and-language-servers) wtyczki
są wyjątkiem: zmieniają się od razu, w każdym oknie. Włączenie lub zainstalowanie
wtyczki nadaje otwartym plikom z jej rozszerzeniami jej język i uruchamia jej serwer, gdy
jest potrzebny; wyłączenie lub usunięcie jej sprawia, że znów są zwykłym tekstem (albo własnym
językiem Editory), i zatrzymuje jej serwer. Aktualizacja czekająca na ponowne uruchomienie zachowuje
do tego czasu języki działającej wersji.

Każdy wiersz w **Zainstalowane wtyczki** mówi, co zmieni ponowne uruchomienie, z
przyciskiem **Uruchom ponownie teraz** obok:

- **Uruchom ponownie, aby zastosować**: wtyczka, którą włączyłeś lub wyłączyłeś.
- **Wersja** *N* **zacznie działać po ponownym uruchomieniu**: aktualizacja czekająca na zastąpienie
  działającej wersji.
- **Usunięta po ponownym uruchomieniu Editory**: działająca wtyczka, którą usunąłeś.
- **Zmieniona od jej włączenia: zaznacz, aby zobaczyć, co robi teraz**: zobacz
  [Bezpieczeństwo](#security). Ten wiersz nie ma Uruchom ponownie teraz; zaznacz go, aby ponownie się zgodzić.

### Strona ustawień

**Ustawienia → Wtyczki** ma trzy części:

- Ostrzeżenie, że wtyczki działają z pełnym dostępem, **Włącz wtyczki** i notkę,
  że zmiany obowiązują po ponownym uruchomieniu.
- **Zainstalowane wtyczki**: **Wczytaj ponownie wtyczki**, folder wtyczek i po jednym wierszu na
  wtyczkę z jej polem wyboru, wersją, identyfikatorem, **Usuń**, oczekującym ponownym uruchomieniem
  i ewentualnym problemem. Wtyczka, której `plugin.json` nie da się odczytać, jest na liście z
  powodem (oraz wierszem i kolumną, w których odczyt się zatrzymał, gdy są znane) i nie
  można jej zaznaczyć; pod nią widać własny tekst parsera. Język lub serwer języka
  wtyczki, którego nie dało się użyć (gramatyka, której nie można odczytać, ścieżka
  poza jej folderem, język, który inna wtyczka wnosi pierwsza), też jest wymieniony pod jej
  wierszem oraz w Dzienniku komunikatów; jej pozostałe języki i elementy nadal
  się wczytują. Pod wtyczką, która dekoruje pliki, **Pokazuj dekoracje** wyłącza (i znów włącza) jej
  kolory, znaczniki i problemy bez wyłączania
  wtyczki. Wiersze są przygaszone, gdy **Włącz wtyczki** jest wyłączone.
- **Przeglądaj i instaluj**: **Przeglądaj wtyczki…**, **Zainstaluj z pliku…**,
  **Adres URL rejestru** i **Wymagaj podpisanego rejestru**.

Wynik przeglądania lub instalacji rozpoczętej tutaj jest pokazywany pod jej przyciskami,
a także na pasku stanu. Błędy instalacji i rejestru są zdaniami w twoim
języku, w oknie zatytułowanym **Wtyczki**; wtyczka, której nie udało się uruchomić albo
której brakuje klasy głównej, jest zgłaszana w Dzienniku komunikatów i w jej wierszu.

## Bezpieczeństwo

Wtyczki nie działają w piaskownicy: włączona wtyczka ma ten sam dostęp do twoich
plików i systemu co sama Editora. Editora sprawdza, skąd wtyczka
pochodzi i czy się na nią zgodziłeś.

- **Podpisany rejestr.** Plik `index.json` rejestru jest weryfikowany kluczem
  publicznym Ed25519 dołączonym do Editory. **Wymagaj podpisanego rejestru**
  (Ustawienia → Wtyczki, domyślnie włączone; **Wtyczki: Przełącz wymaganie podpisu**,
  `plugins.toggleRequireSignature`) blokuje przeglądanie i instalowanie z
  rejestru, którego podpisu brakuje lub nie daje się zweryfikować. Plik `.zip` instalowany
  z pliku nie jest sprawdzany. Własnego rejestru
  (`plugins.setRegistryUrl`) nie da się podpisać tym kluczem, więc użycie go
  oznacza wyłączenie tego wymagania.
- **Suma kontrolna.** Wtyczka pobrana z rejestru musi zgadzać się z sumą SHA-256
  podaną w indeksie i musi być wtyczką i wersją, które nazywa jej wpis. Rejestr
  i jego pobrania działają wyłącznie przez HTTPS. Pole **Adres URL rejestru** i
  **Wtyczki: Ustaw adres URL rejestru…** przyjmują tylko adres `https://`: każdy inny
  jest odrzucany (pole zmienia kolor na czerwony), a używany rejestr pozostaje bez zmian. Plik `.zip`
  instalowany z pliku nie ma sumy kontrolnej do porównania. Odczyt indeksu rejestru zatrzymuje się
  po minucie, a odczyt pobrania po pięciu minutach, więc serwer, który
  się zawiesi, nie może zablokować instalacji; archiwum większe niż 128 MB jest odrzucane, a
  wybrany tak duży plik jest odrzucany, zanim zostanie odczytany.
- **Instalacja etapowa.** Archiwum jest rozpakowywane do folderu tymczasowego obok
  wtyczek i nic w `plugins/` się nie zmienia, dopóki nie zobaczysz, co robi,
  i nie wybierzesz **Włącz**. Foldery tymczasowe pozostawione przez awarię są usuwane przy
  starcie. Instalacja na folder wtyczki, który jest linkiem do folderu gdzie indziej
  (wtyczki, którą rozwijasz), jest odrzucana.
- **Zgoda.** Zanim wtyczka zostanie włączona, okno wymienia, co może ona robić. Każda
  wtyczka ma własny przełącznik włączenia, a wtyczka, której możliwości nie da się
  pokazać, pozostaje wyłączona.
- **Zgoda należy do folderu.** Identyfikator wtyczki to nazwa jej folderu.
  Folder, którego `plugin.json` deklaruje inny identyfikator, jest na liście z błędem („zmień
  nazwę folderu na …”) i nigdy się nie wczytuje, więc drugi folder nie może działać na podstawie
  zgody udzielonej wtyczce, której identyfikator skopiował.
- **Zgoda należy do tego, co ci pokazano.** `plugins.json` przechowuje przy każdej zgodzie
  odcisk ujawnionych informacji: klasę główną, nazwy
  plików jar, każde polecenie, każdy skrót oraz każdy język i serwer języka (jego
  polecenie i języki), ale nie nazwę ani wersję. Wtyczka,
  której ujawnione informacje różnią się od tego, na co się zgodziłeś (aktualizacja, która dodaje kod,
  polecenie, skrót, język lub serwer), nie wczytuje się; jej wiersz mówi **Zmieniona od jej
  włączenia**, a zaznaczenie go pokazuje nowe informacje. Wydanie, które zmienia tylko
  wersję, zachowuje twoją zgodę. Wpisy wtyczek, których folderu już nie ma, są
  usuwane przy starcie, więc nieaktualna zgoda nie może uzbroić tego, co pojawi się później pod tą
  nazwą.
- **Agenci.** Klienci MCP nie mogą włączać wtyczek, zmieniać wymagania podpisanego
  rejestru, ustawiać rejestru ani instalować czy usuwać wtyczek; zobacz
  [Serwer MCP](/docs/mcp#security).

Prawidłowy podpis mówi ci, kto opublikował rejestr. Nie czyni
wtyczki bezpieczną.

### Co pokazuje okno zgody

Okno wymienia:

- czy wtyczka uruchamia kod wykonywalny: jej **klasę główną** i **każdy plik jar**,
  który wczytuje;
- każde **polecenie zewnętrzne**, z jego tytułem, dokładnymi argumentami (nigdy nie
  skracanymi) i folderem, w którym jest uruchamiane;
- każdy **skrót**, który przypisuje, w notacji twojej mapy klawiszy, z poleceniem, które
  zastępuje, lub skrótem, który usuwa, w tym skróty dla innych map klawiszy i
  te, które obowiązują w każdej mapie klawiszy bez własnych skrótów. Skrót, który
  ukrywa grupę skrótów wieloklawiszowych (taki jak `C-c C-h` ukrywający `C-c C-h p`)
  albo który nigdy nie zadziała, bo krótszy skrót uruchamia się pierwszy (taki jak
  `C-c C-e`, gdy `C-c` to Kopiuj), mówi o tym;
- każdy **serwer języka**, z jego dokładnym wierszem poleceń i językami, które
  obsługuje: serwer to program, uruchamiany, gdy otwierasz plik w jednym z jego języków;
- każdy **język**, z jego rozszerzeniami, nazwami plików i plikiem gramatyki. Gramatyka
  to dane, nie kod;
- czy dodaje fragmenty kodu lub szablony plików.

Tekst z manifestu jest zabezpieczany (podziały wierszy, tabulatory, znaki sterujące i
dwukierunkowe są pokazywane, a nie wykonywane), nazwy i tytuły są
skracane, gdy są długie,
lista przewija się wewnątrz pola o stałej wysokości, a **Anuluj** jest przyciskiem domyślnym.

![Okno Włączyć Word Count 1.2.0?: Ta wtyczka będzie uruchamiać polecenia zewnętrzne, z tytułem polecenia i dokładnymi argumentami, przemapowywać skróty klawiszowe, C-c w na polecenie wtyczki zamiast Widok: Przełącz ukryte znaki, i dodawać fragmenty kodu; notka, że wtyczki działają z pełnym dostępem, oraz Anuluj, przycisk domyślny, i Włącz](/screenshots/docs/plugin-consent.png "Okno zgody wtyczki z poleceniem, skrótem i fragmentami kodu.")

## Co może wtyczka

Wtyczka może:

- **Rejestrować polecenia** (pojawiają się w palecie razem z przypisanymi do nich
  skrótami) i **przypisywać do nich klawisze**.
- **Dodać okno narzędzi** (lewe / prawe / dolne) z własnym interfejsem. Jego przełącznik
  nazywa się **Okno narzędzi:** z tytułem okna dalej.
- **Dodawać pozycje menu kontekstowego edytora**, we własnej grupie menu, oraz
  **segmenty paska stanu**, do których można dotrzeć z klawiatury i które podają swoją
  wtyczkę w podpowiedzi.
- **Dostarczać fragmenty kodu i szablony plików**, które łączą się z wbudowanymi zestawami. Wpis
  wtyczki zastępuje wbudowany o tej samej nazwie lub identyfikatorze, a twój własny
  zastępuje oba.
- **Uruchamiać narzędzia zewnętrzne** (formatery, programy uruchamiające zadania) jako podproces. To, co
  wypisze zadeklarowane polecenie, jest pokazywane na pasku stanu i w Dzienniku komunikatów.
- **Wnieść język**: gramatykę TextMate z rozszerzeniami, znacznikami komentarzy
  i wcięciami oraz serwer języka dla niego, tak jak możesz to zrobić z
  [własnymi językami](/docs/languages#languages-of-your-own) i
  [serwerami](/docs/lsp#language-servers-of-your-own). Zobacz
  [Języki i serwery języka](#languages-and-language-servers).
- **Dekorować pliki** w trakcie pisania: kolorować słowa jako słowa kluczowe, typy lub ciągi,
  podbarwiać zakres kolorem motywu, zgłaszać problemy (podkreślone, na
  pasku przewijania i w **Problemy**, z nazwą wtyczki jako źródłem), dodawać
  notatki w tekście i umieszczać na marginesie znaczniki, które można kliknąć. Podążają one
  za tekstem podczas edycji i są obliczane z dala od twojego pisania. Kolory serwera
  języka wygrywają z kolorami wtyczki tam, gdzie oba kolorują to samo słowo. Wtyczka,
  której dekoracje zajmują ponad dziesięć sekund, jest wymieniana na pasku stanu
  i nie jest pytana ponownie, dopóki nie skończy.

Polecenia i okna narzędzi wtyczki są zawsze w jej własnej przestrzeni nazw: ich identyfikatory
to `plugin.<id>.<name>`, więc wtyczka nie może zastąpić wbudowanego polecenia ani
polecenia innej wtyczki. Polecenie zarejestrowane bez tytułu pokazuje nazwę wtyczki.
Polecenie, pozycja menu lub segment paska stanu, które zawiodą, są zgłaszane z nazwą
wtyczki.

Twoje własne skróty klawiszowe zawsze wygrywają ze skrótami wtyczki. Skrót, który wtyczka zabiera
innemu poleceniu, jest wymieniany na pasku stanu, gdy wtyczka się wczytuje.

## Pisanie wtyczki

Wtyczka to folder z manifestem `plugin.json` oraz, opcjonalnie, plikiem jar Javy
i katalogami `snippets/` / `templates/`. Najprostsze wtyczki są czysto
**deklaratywne** (polecenia uruchamiające polecenie powłoki, skróty klawiszowe, foldery zasobów);
bogatsze implementują interfejs `Plugin` z eksportowanego
API `com.editora.plugin`.

Pole `id` manifestu, jeśli jest podane, musi być nazwą folderu: litery ASCII,
cyfry, `-`, `_` i `.`, zaczynać się od litery lub cyfry, nie kończyć się kropką
i nie być nazwą urządzenia Windows, taką jak `con` czy `com1`. Jego `keymap` przypisuje
skróty we wszystkich mapach klawiszy; `keymaps` podaje skróty tylko dla jednej mapy klawiszy
(`emacs`, `cua`, `vscode`, `intellij` lub `sublime`), używane **zamiast**
`keymap`, gdy ta mapa klawiszy jest aktywna:

```json
{
  "keymap": { "C-M-S-e": "insertStamp" },
  "keymaps": { "emacs": { "C-c C-x s": "insertStamp" } }
}
```

Sama nazwa polecenia (`insertStamp`) to własne polecenie wtyczki; identyfikator z kropkami to
polecenie wbudowane. Skróty znaczą co innego w różnych mapach klawiszy (`C-c` kopiuje w CUA, ale
zaczyna prefiks w Emacsie), więc jedna płaska mapa rzadko pasuje do wszystkich.

### Języki i serwery języka

Wtyczka wnosi języki przez `"languages"`, a serwery języka przez
`"languageServers"` w swoim `plugin.json`, każdy wpis zapisany jak w
[`languages.json`](/docs/languages#languages-of-your-own) i
[`language-servers.json`](/docs/lsp#language-servers-of-your-own). Kod nie jest
potrzebny:

```json
{
  "id": "gemtext",
  "name": "Gemtext",
  "version": "1.0.0",
  "languages": [
    {
      "id": "gemtext",
      "name": "Gemtext",
      "grammar": "grammars/gemtext.tmLanguage.json",
      "extensions": ["gmi", "gemini"],
      "indentation": "none"
    }
  ],
  "languageServers": [
    { "id": "gemini-ls", "command": ["bin/gemini-ls", "--stdio"], "languages": ["gemtext"] }
  ]
}
```

- `grammar` to ścieżka wewnątrz folderu wtyczki. Ścieżka bezwzględna, `..`
  i link prowadzący poza folder są odrzucane.
- `command` serwera to program z twojej zmiennej `PATH` (`"zls"`), ścieżka do programu
  (`"/usr/bin/zls"`) albo program dostarczany przez wtyczkę, jako ścieżka względna wobec jej folderu
  (`"bin/gemini-ls"`), która musi pozostać wewnątrz niego.
- Wtyczka dodaje języki; nie może zastąpić języków Editory. Jej język nie może zająć
  identyfikatora ani zakresu gramatyki jednego z języków Editory, ani rozszerzenia czy nazwy pliku,
  które Editora przypisuje innemu językowi, a jej serwer nie może zająć języka, który obsługuje jeden z
  serwerów Editory.
- Twoje własne wpisy wygrywają: twój język, rozszerzenie, nazwa pliku lub identyfikator serwera
  zastępuje wpis wtyczki. Z dwóch wtyczek, które wnoszą ten sam identyfikator języka,
  rozszerzenie, nazwę pliku lub serwer, ma go pierwsza według identyfikatora wtyczki, a wiersz drugiej
  o tym mówi.
- Zakres gramatyki należy do jednego języka: język wtyczki, którego gramatyka ma
  zakres jednego z twoich języków albo języka wcześniejszej wtyczki, jest pomijany, a
  jej wiersz o tym mówi.
- Starsze wersje Editory ignorują te pola: taka wtyczka wczytuje się w nich bez swoich
  języków. Nie wymagają one nowszego `apiVersion`.

[`examples/gemtext-plugin`](https://github.com/adriandeleon/Editora/tree/master/examples/gemtext-plugin) w repozytorium
to wtyczka z jedną gramatyką i niczym więcej.

`start` wtyczki Java działa w wątku JavaFX przy otwieraniu każdego okna, więc
musi szybko się kończyć. Editora mierzy jego czas: wtyczka, której zajmuje to 250 ms lub więcej, jest wymieniana w
Dzienniku komunikatów, w jej wierszu w Ustawieniach i w Doctor. Jeśli `start` rzuci wyjątek, to, co
zdążyła dodać (polecenia, skróty, okna narzędzi, pozycje menu, segmenty paska stanu), jest
wycofywane, a jej `stop` jest wywoływane. Wywołania API wtyczek należą do wątku
JavaFX: z innego wątku zapis jest do niego przekazywany, a odczyt rzuca wyjątek.

`activeEditor()` zwraca bufor aktywny w chwili wywołania i pozostaje
przy nim: formater, który kończy pracę w wątku roboczym, zapisuje do pliku, od którego
zaczął, nigdy do karty, która akurat jest wtedy na wierzchu. Gdy ta karta zostanie
zamknięta, odczytuje się jako pusta i ignoruje zapisy; zapytaj ponownie o bieżącą kartę.
`caretLine()` liczy od początku pliku także w zawężonym buforze.

Zacznij od **[Example Plugin](https://github.com/adriandeleon/editora-plugins/tree/main/plugins/example)**,
która korzysta z każdego punktu rozszerzeń. Kopia w repozytorium Editory
([`examples/example-plugin`](https://github.com/adriandeleon/Editora/tree/master/examples/example-plugin))
przypisuje Ctrl+Alt+Shift+E i Ctrl+Alt+Shift+Y, skróty wolne w każdej
mapie klawiszy. Pełny przewodnik dla autorów przeczytasz w
[`docs/plugins.md`](https://github.com/adriandeleon/Editora/blob/master/docs/plugins.md).

## Publikowanie

Oficjalny rejestr to
[adriandeleon/editora-plugins](https://github.com/adriandeleon/editora-plugins),
wyselekcjonowany `index.json` plus kod źródłowy każdej wtyczki i plik `.zip` do pobrania
(weryfikowany sumą sha-256 przy instalacji). Otwórz tam pull request, aby dodać swoją. Pola
`id` i `version` każdego wpisu muszą zgadzać się z `plugin.json` w jego archiwum.

Wtyczka z rejestru, której funkcja trafiła do Editory, zostaje wycofana: zainstalowana kopia
jest usuwana przy starcie, a jej identyfikator nigdy więcej nie jest wyświetlany, instalowany ani wczytywany.
Dotąd wycofane:

- wtyczka GnuPG (`gpg-tools`), odkąd
  [zaszyfrowane pliki](/docs/encrypted-files) są wbudowane; jej ścieżka gpg i ostatni
  odbiorca zostają zachowane;
- wtyczka Markdown TOC (`markdown-toc`), odkąd **Markdown: Wstaw/Aktualizuj spis treści**
  (`markdown.toc`) jest wbudowane; nie miała nic do zachowania.

## Rozwiązywanie problemów

### Wtyczka nic nie robi

Najpierw spójrz na jej wiersz w **Ustawienia → Wtyczki**. Wtyczka, która się nie wczytała,
mówi tam dlaczego: nie dało się odczytać jej `plugin.json`, nie znaleziono jej klasy głównej,
nie udało się jej uruchomić albo zmieniła się od czasu, gdy ją włączyłeś. Wiersz, który mówi,
że ponowne uruchomienie coś zmieni, oznacza, że widziana przez ciebie wtyczka nie jest jeszcze tą,
która działa. Sekcja **Wtyczki** w Doctor (**Widok: Doctor**) wymienia
wtyczki, których nie udało się wczytać lub uruchomić, a wtyczka, której nie udało się uruchomić, jest też
wymieniana w Dzienniku komunikatów.

### Skrót wtyczki nic nie robi

Twoje własne skróty klawiszowe wygrywają ze skrótami wtyczki, więc twoje przypisanie tego samego
skrótu go przesłania. Wtyczka może też podawać skróty tylko dla jednej mapy klawiszy (zobacz
[Pisanie wtyczki](#writing-a-plugin)), które w innej mapie klawiszy nic nie robią.
Skrót wieloklawiszowy, którego pierwszy klawisz uruchamia polecenie w twojej mapie klawiszy, nigdy nie działa:
`C-c C-e` nic nie robi w mapie klawiszy, w której `C-c` to Kopiuj. Okno zgody
i pasek stanu mówią o tym, gdy wtyczka go przypisuje. Polecenie i tak jest w
palecie.

### Gdy wtyczka psuje uruchamianie

Uruchom Editorę z [`--disable-plugins`](/docs/cli#flags), aby w tej sesji nie wczytywać żadnej
wtyczki; nic nie jest zapisywane, a Ustawienia → Wtyczki i Doctor mówią, że flaga jest
włączona. Następnie wyłącz wtyczkę lub ją usuń i uruchom ponownie. **Uruchom ponownie teraz** z
tej sesji uruchamia Editorę bez flagi.

Sekcja **Wtyczki** w Doctor pokazuje, ile wtyczek działa i ile jest
zainstalowanych, oraz ma wiersz dla każdej wtyczki, której nie udało się wczytać, uruchomić
lub która uruchamiała się powoli, z odnośnikiem do Ustawienia → Wtyczki.

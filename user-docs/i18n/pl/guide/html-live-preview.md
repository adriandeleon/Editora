---
title: Podgląd HTML na żywo
description: "Otwieranie strony HTML w przeglądarce z lokalnego serwera Editory i odświeżanie jej podczas pisania, dla plików lokalnych, zaszyfrowanych i zdalnych."
source: 4bfadb57a413
---

Część strony [HTML](/docs/html).

W pliku HTML pływający przycisk z **globusem** w prawym górnym rogu edytora
otwiera stronę w przeglądarce, serwowaną przez mały serwer WWW wewnątrz Editory, do którego
dostęp ma tylko ten komputer. Strona odświeża się, gdy ją edytujesz.

- **Podgląd HTML: Otwórz w przeglądarce** (`htmlPreview.open`) otwiera stronę w
  przeglądarce użytej ostatnio lub w tej wybranej w Ustawieniach.
- **Podgląd HTML: Otwórz w przeglądarce…** (`htmlPreview.openIn`) wybiera jedną z
  wykrytych przeglądarek.
- Podgląd jest **domyślnie włączony**. Wyłączysz go przez **Włącz podgląd HTML na żywo**
  na karcie **Podgląd HTML** w Ustawienia → Web albo przez *Widok:
  Przełącz podgląd HTML na żywo* (`view.toggleHtmlPreview`). **Otwórz podgląd w**
  na tej samej karcie wybiera przeglądarkę (domyślną systemową, dopóki nie wybierzesz
  innej).

Globus pokazuje się w plikach `.html`, `.htm` i `.xhtml` oraz w pliku, który otwiera się
jako HTML na podstawie pierwszych wierszy lub modeline, nie w szablonach ani
[zaszyfrowanych plikach](#encrypted-files). Nową, niezapisaną
stronę trzeba raz zapisać, aby jej arkusze stylów i obrazy miały folder, z którego się
wczytają: *Najpierw zapisz plik HTML, aby zasoby mogły się wczytać.*

Podgląd podąża za plikiem pod jego nową nazwę. Po **Zapisz jako**, **Zaszyfruj
plik…** lub zmianie nazwy (z menu karty lub drzewa projektu, łącznie z przeniesieniem folderu
zawierającego plik) stary adres serwuje plik z dysku, a gdy go już nie ma,
nic, natomiast nowa nazwa serwuje twoje edycje; witryna się odświeża. Po
Zaszyfruj plik… nowa nazwa `.gpg` nigdy nie jest serwowana, a twoje edycje nie trafiają pod żadną
z nazw (zobacz [Zaszyfrowane pliki](#encrypted-files)).

## Co jest serwowane

Podgląd serwuje całą **witrynę** strony, więc linki `../css/site.css` i
względne wobec katalogu głównego `/img/logo.png` się wczytują. Katalogiem głównym witryny jest:

- dla pliku w projekcie folder projektu;
- w przeciwnym razie folder znaleziony przez wspinanie się od folderu pliku: najbliższy
  folder zawierający `index.html`, a potem dalej w górę, dopóki folder powyżej też go
  zawiera. `site/blog/post.html` jest serwowany z `site/`, gdy zarówno `site/`, jak i
  `site/blog/` mają `index.html`, a zapisana strona wyżej, w Pobranych
  czy `~/src`, nie zostaje osiągnięta przez folder bez niego. Wspinanie nigdy nie wchodzi
  do twojego folderu domowego ani wyżej, do Pobranych, Pulpitu, Dokumentów ani folderu
  tymczasowego;
- w przeciwnym razie własny folder pliku.

[Przejdź do definicji](/docs/html#following-links) na linku `/css/…`,
[kontrole znaczników](/docs/html#markup-checks) i
[serwer języka HTML](/docs/html-language-server) zaczynają od tego samego folderu,
a więc otwierają plik, który wczytuje przeglądarka, w tych przypadkach:

- strona w projekcie, chyba że projektem jest twój folder domowy, Pobrane,
  Pulpit, Dokumenty lub folder tymczasowy: podgląd stosuje wtedy reguły
  dla luźnego pliku, a Ctrl-kliknięcie i serwer zaczynają od projektu;
- strona spoza projektu bez `package.json` lub `.git` w swoim folderze ani
  w żadnym folderze powyżej (taki w twoim folderze domowym lub wyżej się nie liczy):
  oba używają opisanego wyżej katalogu głównego witryny.

Gdy taka strona ma nad sobą `package.json` lub `.git`, Ctrl-kliknięcie i
serwer zaczynają od tego folderu, a podgląd nadal serwuje katalog główny witryny.
Zgadzają się tylko wtedy, gdy ten folder jest katalogiem głównym witryny; na przykład dla strony w
folderze `docs/` repozytorium podgląd serwuje `docs/`, a
Ctrl-kliknięcie szuka `/css/site.css` na górze repozytorium.

Adresy folderów działają jak na statycznym hostingu: `/` i link do folderu, taki jak
`blog/`, serwują `index.html` tego folderu, a `blog` bez ukośnika
przekierowuje do `blog/`. Nie ma listy zawartości folderów: folder bez
`index.html`, łącznie z katalogiem głównym witryny, nie zostaje znaleziony.

Niektóre pliki nigdy nie są serwowane, o cokolwiek prosi strona; odpowiadają *not
found*:

- ukryte pliki i foldery (`.env`, `.git/`, `.ssh/`, `.npmrc`…), z wyjątkiem
  `.well-known`;
- klucze prywatne: `*.pem`, `*.key` i pliki w stylu `id_rsa` bez
  rozszerzenia lub kończące się na `.pub`;
- magazyny certyfikatów i haseł (`*.p12`, `*.pfx`, `*.kdbx`), stan i zmienne
  Terraform (`*.tfstate`, `*.tfstate.backup`, `*.tfvars`),
  bazy danych (`*.sqlite`, `*.sqlite3`, `*.db`), `credentials*.json` i
  `secrets.*`;
- [zaszyfrowane pliki](#encrypted-files) (`*.gpg`, `*.asc`, `*.pgp`).

Strona podglądana w ukrytym folderze, takim jak `.github/` czy `.vitepress/`, jest
serwowana z plikami własnego folderu, nadal bez plików z kropką i
sekretów w nim. Nic w `.git`, `.ssh`, `.gnupg`, `.aws`, `.docker`, `.kube`
ani w folderze `.env…` nigdy nie jest serwowane.

Strona leżąca bezpośrednio w twoim folderze domowym, Pobranych, na Pulpicie lub w Dokumentach
(także w ich wersjach OneDrive, pod `~/OneDrive` lub w folderach wskazywanych przez `%OneDrive%`
w Windows), w folderze tymczasowym (`/tmp`, `/var/tmp`, `/dev/shm`,
`/private/tmp` w macOS i własnym folderze systemu) lub na najwyższym poziomie dysku, jest
odrzucana, ponieważ serwowany byłby cały folder: *Nie udostępniono …: serwer podglądu
udostępnia cały folder pliku. Najpierw przenieś plik HTML do osobnego
folderu.* Gdy projektem jest twój folder domowy, obowiązują zamiast tego reguły dla luźnego pliku.

Wideo i dźwięk odtwarzają się i dają się przewijać (także w Safari), ponieważ pliki są strumieniowane
zakresami bajtów. Tylko strony HTML do 20 MB i niezapisany tekst otwartych
plików są składane w pamięci Editory, po kilka naraz; wszystko inne jest
strumieniowane z dysku, łącznie z plikami tekstowymi. Jeśli coś zażąda takich stron i
przestanie je czytać, inne strony czekają na swoją kolej najwyżej 10 sekund, a potem
odpowiadają *503 Service Unavailable*, zamiast się zawieszać; wczytują się ponownie, gdy te
połączenia zostaną zamknięte. Strumieniowane pliki i odświeżanie na żywo nie są wstrzymywane. Plik otwarty
w [trybie dużych plików](/docs/troubleshooting#performance) lub mający więcej niż
około 4 miliony znaków jest serwowany z dysku bez niezapisanych edycji. Każda
strona zachowuje własne kodowanie znaków.

## Odświeżanie na żywo

Strona odświeża się, gdy ją edytujesz, gdy ją zapisujesz oraz gdy edytujesz lub zapisujesz
dowolny inny plik jej witryny otwarty w Editorze: arkusz stylów, skrypt,
inną stronę. Otwarcie pliku bez edycji niczego nie odświeża. Niezapisane edycje
są serwowane na bieżąco podczas pisania. Edycja arkusza stylów tylko podmienia własne
arkusze stylów strony bez odświeżania, więc strona zachowuje pozycję przewinięcia i stan;
arkusze stylów z CDN lub innej witryny pozostają nietknięte. Zamknięcie pliku sprawia, że znów jest
serwowany z dysku. Pliki zmienione poza Editorą, na przykład przez narzędzie budowania zapisujące
`dist/`, nie są obserwowane.

Każda podglądana witryna ma własny adres, z własnym portem na `127.0.0.1` i
własną losową ścieżką. Przeglądarka oddziela od siebie witryny pod różnymi adresami, więc
strona podglądana później, na przykład pobrana, nie może odczytać plików ani
niezapisanych edycji innej witryny. Podgląd strony z witryny już serwowanej używa jej ponownie.
Naraz serwowane są maksymalnie 32 witryny; powyżej tej liczby zatrzymywana jest ta
najdawniej serwowana. Każde **Otwórz** otwiera nową kartę przeglądarki. Karty działają, dopóki
serwer się nie zatrzyma: gdy podgląd zostanie wyłączony lub okno zamknięte. Adres
zmienia się przy każdym uruchomieniu serwera. Karta, której serwer się zatrzymał, wycofuje się,
a potem mówi *Serwer podglądu Editory przestał działać. Otwórz podgląd ponownie
z Editory.*

## Przeglądarki

Editora wykrywa Safari, Google Chrome, Chromium, Firefox, Firefox Developer
Edition, Microsoft Edge, Brave, Vivaldi, Opera i Arc. W Linuksie znajduje też
instalacje Flatpak i Snap oraz inne przeglądarki internetowe po ich programach uruchamiających na pulpicie:
program uruchamiający z kategorii `WebBrowser` (lub taki, który otwiera zarówno adresy internetowe, jak i
pliki HTML), który nie jest ukryty i jest przeznaczony dla twojego pulpitu. Program uruchamiający, którego
program `TryExec` zniknął, nie jest wymieniany, niezależnie od tego, czy wskazuje program z twojego
`PATH`, czy ścieżkę, taką jak AppImage lub przeglądarka w `/opt`, więc usunięta
przeglądarka znika z menu przeglądarek i z Doctor. Aplikacja, która tylko otwiera linki,
taka jak komunikator, nie jest wymieniana. W Windows znajduje także instalacje dla pojedynczego użytkownika.
Przeglądarka zainstalowana później pojawia się bez ponownego otwierania okna. Wiersz
**Przeglądarki internetowe** w Doctor wymienia to, co znaleziono.

Jeśli wybrana przeglądarka nie jest już zainstalowana, **Otwórz** używa domyślnej
przeglądarki systemu i mówi *Nie znaleziono Brave, więc domyślna przeglądarka otworzyła
podgląd pod adresem …*. Twój wybór zostaje zachowany, więc Ustawienia → Web pokazują go jako *Brave
(nie znaleziono)*, dopóki nie wybierzesz innej lub nie zainstalujesz jej ponownie.

## Komunikaty stanu

Pasek stanu mówi, co się stało:

- *Otwieranie w Firefox…*, a potem *Podgląd HTML pod adresem http://127.0.0.1:…*.
- *Nie udało się uruchomić serwera podglądu: …* przy problemie z serwerem.
- *Nie można otworzyć przeglądarki: …* przy przeglądarce, której nie udało się uruchomić.
- *Nie znaleziono Brave, więc domyślna przeglądarka otworzyła podgląd pod adresem …*, gdy
  wybranej przeglądarki już nie ma.
- *Firefox zakończyła działanie od razu (kod wyjścia 1). Podgląd jest pod adresem …*, z
  adresem do ręcznego otwarcia.

## Zaszyfrowane pliki

Podgląd nigdy nie serwuje [zaszyfrowanego pliku](/docs/encrypted-files), ponieważ
każdy skrypt uruchamiany przez stronę, łącznie ze skryptem z CDN lub analityki, mógłby odczytać
to, co dostaje. Zaszyfrowana strona nie ma globusa, a polecenia Podgląd HTML
mówią *Podgląd HTML na żywo nie udostępnia zaszyfrowanych plików: każdy skrypt uruchamiany przez stronę
mógłby odczytać odszyfrowany tekst.* Odszyfrowany tekst otwartego zaszyfrowanego pliku
nigdy nie trafia do podglądu, a sam zaszyfrowany plik nie zostaje
znaleziony.

Dotyczy to także pliku, który zostaje zaszyfrowany, gdy podgląd działa. Po
**Zaszyfruj plik…** stary adres nie serwuje już twoich edycji: serwuje
niezaszyfrowany plik, który nadal jest na dysku, jeśli go zachowałeś, a po jego usunięciu nic.
Tekst wpisany przed zaszyfrowaniem i nigdy niezapisany w postaci niezaszyfrowanej nie jest serwowany.

## Pliki zdalne

Podgląd serwuje tylko pliki lokalne. Plik na [hoście SFTP](/docs/remote) nie
ma globusa, a polecenia Podgląd HTML mówią *Podgląd HTML na żywo obsługuje tylko pliki
lokalne; ten plik jest na zdalnym hoście.*

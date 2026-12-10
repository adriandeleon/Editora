---
title: Klient HTTP
description: "Wysyłanie żądań HTTP z plików .http i .rest, ze środowiskami, zmiennymi i łączeniem żądań w łańcuchy."
source: 4f93c48e1fad
---

Otwórz plik `.http` lub `.rest` i kliknij zielony ▶ obok żądania, aby je
wysłać. Używany jest wbudowany klient HTTP z JDK, więc nie trzeba instalować żadnego zewnętrznego
narzędzia. Klient HTTP jest **domyślnie włączony**; jego przełącznik jest w sekcji HTTP Client
strony **Ustawienia → Web** (lub `view.toggleHttpClient`).

Format pliku to format żądań HTTP JetBrains oraz trochę składni z rozszerzenia VS
Code REST Client (`$dotenv`, `$processEnv`, `$datetime`, `$shared` i
odwołania `{{name.response…}}`).

## Pisanie żądań

Oddzielaj żądania wierszem `###`. Żądanie to metoda i adres URL, po nich
nagłówki i opcjonalna treść, oddzielona od nagłówków pustym wierszem:

```http
### Get a user
GET https://api.example.com/users/42
Accept: application/json

### Create one
POST https://api.example.com/users
Content-Type: application/json

{ "name": "Ada" }
```

- **Wiersz żądania.** Metoda może mieć dowolną wielkość liter (`get` jest wysyłane jako `GET`), a
  własne metody, takie jak `PROPFIND` lub `QUERY`, są wysyłane tak, jak je zapisano. Wiersz
  z samym adresem URL to `GET`. Adres URL bez schematu dostaje `http://`, a
  `GET /path` z nagłówkiem `Host:` bierze host z tego nagłówka. Zapytanie może
  być kontynuowane w wierszach z wcięciem zaczynających się od `?` lub `&`. `HTTP/1.1` lub `HTTP/2` na
  końcu wiersza wybiera protokół; bez tego żądania `http://` używają
  HTTP/1.1, a żądania `https://` negocjują HTTP/2.
- **Nagłówki.** Wiersz z wcięciem pod nagłówkiem kontynuuje jego wartość. Nagłówek `Host`
  można ustawić, aby dotrzeć do hosta wirtualnego pod adresem IP.
- **Komentarze.** Wiersze zaczynające się od `#` lub `//` są komentarzami, także w treści:
  nie są wysyłane. Aby wysłać takie wiersze, umieść treść w pliku i użyj
  `< ./file` (zobacz [Łańcuchy, treści i uwierzytelnianie](#chaining-bodies-and-auth)).
- **Dosłowne `{{`.** Napisz `\{{`, aby wysłać `{{` jako tekst (na przykład w treści szablonu);
  import cURL zapisuje w ten sposób każde `{{` wklejonego polecenia, więc wklejony tekst
  nigdy nie odczytuje twoich zmiennych.
- **Nieobsługiwane.** Żądania `GRAPHQL`, `WEBSOCKET` i `GRPC` są zgłaszane jako
  nieobsługiwane i nie są wysyłane. Skrypty JavaScript przed żądaniem (`< {% … %}`) i
  obsługa odpowiedzi (`> {% … %}`) działają: zobacz
  [Testy HTTP i obsługa odpowiedzi](/docs/http-client-scripts).

### Dyrektywy

Wiersze komentarzy nad wierszem żądania ustawiają opcje tego żądania:

| Dyrektywa | Działanie |
| --- | --- |
| `# @name login` | Nadaje żądaniu nazwę, do [łączenia w łańcuchy](#naming-a-request) |
| `# @no-redirect` | Nie podąża za przekierowaniami |
| `# @no-cookie-jar` | Nie wysyła ani nie przechowuje ciasteczek |
| `# @no-auto-encoding` | Wysyła adres URL dokładnie tak, jak go zapisano |
| `# @no-log` | Nie zapisuje odpowiedzi w [historii](/docs/http-client-responses#history) |
| `# @timeout 5 s` | Rezygnuje, gdy serwer milczy tak długo |
| `# @connection-timeout 2 s` | Rezygnuje z łączenia po takim czasie |
| `# @assert status == 200` | Testuje odpowiedź (zobacz [Sprawdzenia bez JavaScriptu](/docs/http-client-scripts#checks-without-javascript)) |
| `# @capture token = $.token` | Zachowuje wartość z odpowiedzi jako `{{token}}` |

Limity czasu przyjmują `ms`, `s` lub `m`; sama liczba oznacza sekundy. Bez nich
połączenie dostaje 15 s, nagłówki odpowiedzi 60 s, a cała treść 5 minut.

## Zmienne i środowiska

`{{name}}` jest zastępowane wartością zmiennej w adresie URL, nagłówkach, treści i
ścieżkach `>>`. Zmienne pochodzą z:

- **Wierszy `@name = value`** w pliku. Deklaracja dotyczy żądań
  pod nią; późniejsza o tej samej nazwie przejmuje od tego miejsca.
- **Środowisk** zdefiniowanych w `http-client.env.json`, z sekretami w
  `http-client.private.env.json` (trzymaj ten plik poza Gitem). Editora odczytuje je
  z folderu pliku żądań lub najbliższego folderu nad nim, aż do katalogu głównego
  otwartego projektu, a w przeciwnym razie do katalogu głównego repozytorium Git (lub Mercurial, Subversion) pliku;
  poza repozytorium liczy się tylko własny folder pliku. Wybierz jedno, jak opisuje
  [Wybór środowiska](#choosing-an-environment); lista obejmuje
  środowiska zdefiniowane tylko w pliku prywatnym. Sekcja `$shared` dotyczy
  każdego środowiska. Plik prywatny ma pierwszeństwo
  przed publicznym, a nazwane środowisko ma pierwszeństwo przed `$shared`. Do zagnieżdżonych
  obiektów dociera się przez kropki (`{{client.host.url}}`) lub indeksy
  (`{{users[0].name}}`), a wartość może odwoływać się do innej wartości środowiska
  (nie do wierszy `@var` pliku). Pliki mogą zawierać komentarze `//` i końcowe
  przecinki; plik, którego nie da się odczytać, jest wskazywany w menu środowiska,
  ostrzeżeniach odpowiedzi i znacznikach edytora.
- **Zmiennych dynamicznych**: `{{$uuid}}`, `{{$timestamp}}`, `{{$isoTimestamp}}`,
  `{{$randomInt}}` (lub `{{$randomInt 1 10}}`), `{{$random.integer(1, 100)}}`,
  `{{$random.float}}`, `{{$random.alphabetic(8)}}`,
  `{{$random.alphanumeric(8)}}`, `{{$random.hexadecimal(8)}}`,
  `{{$random.email}}` oraz `{{$datetime iso8601}}` /
  `{{$localDatetime "DD-MM-YYYY" -1 d}}` z formatem (`iso8601`, `rfc1123` lub wzorcem Day.js albo
  Javy; w Day.js umieszczaj dosłowny tekst w `[brackets]`, bo nieznana litera jest
  zgłaszana) i opcjonalnym przesunięciem (`y`, `M`, `w`, `d`, `h`, `m`, `s`, `ms`).
  `{{$timestamp}}`, `{{$isoTimestamp}}` i `{{$datetime}}` są w UTC niezależnie od tego,
  gdzie jesteś; `{{$localDatetime}}` używa twojej strefy czasowej.
- **Twojego systemu**: `{{$env.NAME}}` lub `{{$processEnv.NAME}}` odczytuje
  zmienną środowiskową, a `{{$dotenv.NAME}}` odczytuje plik `.env` obok
  pliku żądań (zwykły plik o rozmiarze najwyżej 1 MB wewnątrz tego folderu; dowiązanie, które
  prowadzi gdzie indziej, nie jest odczytywane).

Zmienna, której nie da się rozwiązać (literówka, brak wybranego środowiska, żądanie,
którego plik nie ma), jest podkreślana w trakcie pisania; najedź na nią, aby poznać powód.
Gdy definiuje ją jedno ze środowisk pliku, szybka poprawka **Użyj środowiska dev**
wybiera to środowisko: jest w menu kontekstowym i w okienku Akcje
kodu (`lsp.codeActions`), które obsługuje plik `.http` bez
serwera języka. Gdy wybrane jest inne środowisko, powód podaje, które
środowiska definiują zmienną. Jeśli mimo to ją wyślesz, wychodzi jako pusta
wartość, a odpowiedź wymienia ją w ostrzeżeniach, również podając te środowiska.
Wpisanie `{{` proponuje zmienne dostępne w tym miejscu, zmienne
dynamiczne, klucze pliku `.env` i `name.response.` dla każdego żądania w
pliku.

### Wybór środowiska

Środowisko jest wybierane dla każdego pliku `.http` od chwili otwarcia pliku, więc
już pierwsze uruchomienie pliku wychodzi w nim:

- **Pigułka Śr.** stoi obok przełącznika Edytor / Podział / Podgląd w każdym trybie
  widoku: „● Śr.: dev” albo wyciszone „Brak środowiska”. Kliknij ją, aby otworzyć menu:
  środowiska pliku, **Brak środowiska**, ewentualne problemy z odczytem plików środowisk
  oraz **Otwórz http-client.env.json** (i plik prywatny, gdy istnieje).
  W folderze bez pliku środowisk menu informuje, że obok pliku nie znaleziono
  `http-client.env.json`.
- **Pasek stanu** pokazuje ten sam wybór („Śr.: dev” lub „Brak środowiska”) dla
  aktywnego pliku `.http`; kliknij go, aby otworzyć to samo menu.
- **HTTP: Wybierz środowisko** (`http.selectEnvironment`) otwiera menu z
  klawiatury, także przed pierwszym uruchomieniem. Klawisze strzałek i Enter wybierają; Escape wraca
  do edytora.

![environments.http otwarty z menu środowiska rozwiniętym z jego pigułki Śr.: dev, prod i local, zaznaczone Brak środowiska oraz Otwórz http-client.env.json i Otwórz http-client.private.env.json](/screenshots/docs/http-environments.png "Menu pigułki Śr.: wybierz środowisko lub otwórz pliki, które je definiują.")

Wybór jest zapamiętywany razem z historią pliku, więc wraca, gdy ponownie
otworzysz plik. Każda odpowiedź zapisuje środowisko, w którym ją wysłano:
widok odpowiedzi pokazuje je obok czasu i rozmiaru („środ. dev”), a Historia je
zachowuje.

### Sekrety i zaufane foldery

Żądanie, które odczytuje `$processEnv`, `$env` lub `$dotenv` (w dowolnej postaci: bezpośrednio,
przez wiersz `@var` lub wartość środowiska, w nagłówku, pliku treści `<@`
albo części multipart `<@`), działa tylko z **zaufanego** folderu. W folderze, któremu
nie zaufałeś, Editora najpierw pyta, podając zmienne tak, jak je zapisano (nigdy ich
wartości), oraz hosty, do których idzie żądanie, lub informację, że host wybiera wcześniejsza
odpowiedź; przekierowanie może prowadzić do innego hosta. **Anuluj** jest przyciskiem domyślnym.
Jeśli odmówisz, nic, co odczytuje sekret, nie zostanie wysłane; w Uruchom wszystkie żądania,
które nie odczytują żadnego, nadal wychodzą.
To to samo zaufanie, które pozwala uruchamiać skrypty budowania projektu, więc o projekt,
któremu zaufałeś, Editora nie pyta ponownie. O żądania, które nie odczytują sekretów, nigdy nie
pyta.

## Łańcuchy, treści i uwierzytelnianie

- **Łączenie żądań w łańcuchy** odwołuje się do odpowiedzi wcześniejszego żądania, więc logowanie może
  przekazać token do następnego wywołania. Zobacz [Nadawanie nazwy żądaniu](#naming-a-request).
- **Treści** mogą być wpisane bezpośrednio lub pochodzić z pliku: `< ./body.json` wysyła plik
  bez zmian, a `<@ ./body.json` (lub `<@latin1 ./body.json`) najpierw wypełnia jego
  `{{variables}}`. Ścieżka również może używać zmiennych (`< ./fixtures/{{env}}.json`). Treści tekstowe są kodowane w zestawie znaków wskazanym przez nagłówek
  `Content-Type` (UTF-8, jeśli go nie ma).
- Treści formularzy **multipart** przyjmują części wpisane bezpośrednio i części `< ./file` oraz wypełniają
  zmienne w nagłówkach części i ścieżkach plików. Części plikowe są przesyłane strumieniowo z dysku,
  więc duży plik nie jest wczytywany do pamięci. Adresy URL są automatycznie kodowane procentowo, łącznie z emoji i
  nazwami hostów spoza ASCII. Pliki treści i cele `>>` pozostają wewnątrz
  folderu żądania; dowiązanie symboliczne, które z niego wyprowadza, jest odrzucane.
- Skrót **uwierzytelniania Basic / Digest**: `Authorization: Basic user password` jest
  kodowany za ciebie, a `Authorization: Digest user password` odpowiada na
  wyzwanie serwera (MD5, SHA-256 lub SHA-512-256). Hasło może zawierać
  spacje.

### Nadawanie nazwy żądaniu

Późniejsze żądanie odwołuje się do wcześniejszego po nazwie, jako
`{{name.response.body.$.path}}`, `{{name.response.headers.Header-Name}}` lub
`{{name.response.status}}`. Żądanie dostaje nazwę na jeden z dwóch sposobów:

- Przez komentarz `# @name login` (lub `// @name login`) w dowolnym miejscu sekcji żądania
  przed wierszem żądania, niezależnie od tego, czy separator `###` nad nim
  ma tytuł.
- Przez swój `### Title`, gdy żądanie nie ma `@name`. `@name` ma pierwszeństwo
  przed tytułem.

```http
### Sign in
# @name login
POST https://api.example.com/login
Content-Type: application/json

{ "user": "ada", "password": "{{password}}" }

### Fetch the profile
GET https://api.example.com/me
Authorization: Bearer {{login.response.body.$.token}}
```

Każdy plik `.http` przechowuje odpowiedzi swoich uruchomień, dopóki jest otwarty, więc możesz
uruchomić `Sign in` raz, a potem uruchomić samo `Fetch the profile`. Uruchomienie
całego pliku (`http.runFile`) wysyła żądania po kolei, więc każde może odwoływać się
do wcześniejszych. Przechwycone odpowiedzi są czyszczone, gdy wybierzesz inne
środowisko lub zamkniesz plik. Odwołanie do żądania, które nie zostało uruchomione lub
się nie powiodło, jest wymieniane w ostrzeżeniach odpowiedzi.

### Zapisywanie odpowiedzi do pliku

Wiersz `>>` po żądaniu zapisuje treść odpowiedzi do pliku w folderze
żądania; ścieżka może używać `{{variables}}`. Dwie postacie różnią się tym, co robią,
gdy plik już istnieje:

- `>> file.json` nigdy nie rusza istniejącego pliku: zapisuje `file-1.json`, potem
  `file-2.json` i tak dalej.
- `>>! file` zastępuje istniejący plik, ale tylko pełną, udaną
  odpowiedzią. Status błędu lub treść, która została ucięta, zostawia plik bez
  zmian. Przed zastąpieniem Editora zapisuje poprzednią zawartość w
  [Historii lokalnej](/docs/local-history) (*Przed odpowiedzią HTTP*) i nie rusza pliku, gdy plik
  jest otwarty w edytorze z niezapisanymi zmianami.

Karta **Notatki** odpowiedzi podaje, co stało się z każdym celem: które pliki
zostały zapisane lub zastąpione, a które nie i dlaczego.

## Z wiersza poleceń

`editora http api.http` uruchamia żądania pliku bez okna, tak jak Uruchom wszystkie,
i drukuje każdą odpowiedź i wynik testu, na potrzeby CI i skryptów. Jego
opcje wybierają środowisko, ustawiają zmienne i zapisują raport JUnit XML;
kończy działanie z kodem 1, gdy żądanie lub test się nie powiedzie. Zobacz
[Uruchamianie plików .http](/docs/cli#running-http-files).

## Więcej o kliencie HTTP

- [Testy HTTP i obsługa odpowiedzi](/docs/http-client-scripts): sprawdzenia bez JavaScriptu, obsługa odpowiedzi i skrypty przed żądaniem, ich debugowanie, zmienne sesji i to, co może robić obsługa odpowiedzi.
- [Wysyłanie żądań i odpowiedzi](/docs/http-client-responses): uruchamianie jednego żądania lub pliku, wyniki w wierszach żądań, widok odpowiedzi, nieudane żądania, wyniki Uruchom wszystkie i historia żądań.

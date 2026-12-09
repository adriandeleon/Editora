---
title: Testy HTTP i obsługa odpowiedzi
description: "Sprawdzenia bez JavaScriptu, obsługa odpowiedzi i skrypty przed żądaniem, ich debugowanie, zmienne sesji i to, co może robić obsługa odpowiedzi."
source: 8946404cd642
---

Część strony [Klient HTTP](/docs/http-client).

Żądanie może testować swoją odpowiedź i zachowywać z niej wartości dla późniejszych żądań,
za pomocą wierszy `# @assert` i `# @capture` albo obsługi odpowiedzi w JavaScript.
Każdy test pojawia się na karcie **Testy** widoku odpowiedzi, z ✓ lub ✗ i powodem
niepowodzenia. Licznik karty pokazuje zaliczone z wszystkich (`2/3`), na czerwono, gdy test się nie powiódł,
a uruchomienie z nieudanym testem otwiera się na tej karcie. Wiersz żądania w edytorze
także pokazuje wynik (zobacz [Wyniki w wierszach żądań](/docs/http-client-responses#results-on-the-request-lines)).

## Sprawdzenia bez JavaScriptu

Wiersze `# @assert` i `# @capture` umieszcza się nad wierszem żądania, razem z innymi
[dyrektywami](/docs/http-client#directives). Nie wymagają ani Node.js, ani zaufanego folderu:

```http
### Sign in
# @assert status == 200
# @assert header Content-Type contains json
# @assert $.user.id == 7
# @assert $.token exists
# @capture token = $.token
POST https://api.example.com/login
Content-Type: application/json

{ "user": "ada", "password": "{{password}}" }

### Fetch the profile
GET https://api.example.com/me
Authorization: Bearer {{token}}
```

`@assert` odczytuje z odpowiedzi jedną z tych rzeczy:

- `status` lub `time` (milisekundy);
- `header Name` (pierwszą wartość; wielkość liter w nazwach nie ma znaczenia);
- `body` (tekst);
- JSONPath w treści JSON: `$.user.id`, `$.items[0].name`, `$["a b"]`.

Porównuje ją przez `==`, `!=`, `<`, `<=`, `>` lub `>=` (jako liczby, gdy obie
strony są liczbami, w przeciwnym razie jako tekst), `contains` (tekst lub element
tablicy), `matches` (wyrażenie regularne znalezione w dowolnym miejscu; zakotwicz je przez `^…$`)
albo sprawdza `exists` / `!exists`. Wartość zapisuje się tak, jak jest: `200`, `true`,
`null`, `"quoted text"` lub goły tekst, nigdy `{{variable}}`.

`# @capture name = subject` zachowuje `status`, `header Name`, `body` lub wartość
JSONPath jako `{{name}}`. Przechwycenie, które niczego nie znajdzie, czyści nazwę i informuje o tym w
ostrzeżeniach.

## Obsługa odpowiedzi

Obsługa odpowiedzi w JavaScript działa po nadejściu odpowiedzi, na twoim własnym
[Node.js](https://nodejs.org). Napisz ją po żądaniu, bezpośrednio w pliku lub w osobnym pliku
obok pliku `.http`:

```http
### Sign in
POST https://api.example.com/login
Content-Type: application/json

{ "user": "ada", "password": "{{password}}" }

> {%
  client.test("signed in", () => {
    client.assert(response.status === 200, "status " + response.status);
    client.assert(response.body.token, "no token");
  });
  client.global.set("token", response.body.token);
  client.log("token for", response.body.user.name);
%}

> ./checks/login.js
```

Obsługa odpowiedzi używa API JetBrains:

| Obiekt | Co zawiera |
| --- | --- |
| `client` | `test(name, fn)`, `assert(condition, message)`, `log(…)` (także `console.log`), `exit()`, `global.get/set/clear/clearAll/isEmpty` |
| `response` | `body` (sparsowane, gdy odpowiedź to JSON, w przeciwnym razie tekst), `status`, `headers.valueOf(name)` / `valuesOf(name)`, `contentType.mimeType` / `.charset`, `cookies()`, `cookiesByName(name)` |
| `request` | `method`, `url`, `body` i `headers` w postaci wysłanej (`tryGetSubstituted()` oraz `getRaw()` w postaci zapisanej), `environment.get(name)`, `variables.get(name)` |
| `jsonPath(value, path)` | Wartość z obiektu lub tekstu JSON: `jsonPath(response.body, "$.items[0].id")` |

Na test, którego funkcja zwraca obietnicę (promise), Editora czeka, więc `fetch` można używać
z `await`. Błąd zatrzymuje obsługę odpowiedzi i pojawia się na karcie Testy z
wierszem w pliku `.http` (lub w pliku obsługi); gdy nie ma testu do policzenia,
nagłówek karty to **Błąd handlera odpowiedzi**, a jej licznik to czerwony ✗.
Wiersze `client.log` też się tam pojawiają, pod **Wyjście skryptu**, gdy nie ma nic
innego. `xpath`, odpowiedzi strumieniowe i
`crypto.subtle` nie są jeszcze obsługiwane.

## Skrypty przed żądaniem

Skrypt przed żądaniem działa, zanim jego żądanie zostanie rozwiązane i wysłane. Napisz go
nad wierszem żądania, bezpośrednio w pliku lub w osobnym pliku:

```http
### Signed upload
< {%
  const body = request.body.tryGetSubstituted();
  const signature = crypto.hmac.sha256()
    .withTextSecret(request.environment.get("signingKey"))
    .updateWithText(body)
    .digest().toHex();
  request.variables.set("signature", signature);
  request.variables.set("token", jwt.sign({ sub: "ada" }, request.environment.get("signingKey"), { expiresIn: 300 }));
%}
POST https://api.example.com/upload
X-Signature: {{signature}}
Authorization: Bearer {{token}}
Content-Type: application/json

{ "name": "report", "size": {{size}} }
```

Skrypt przed żądaniem ma `client` (jak w obsłudze odpowiedzi), `request` (`url`, `headers`
i `body` z `tryGetSubstituted()` dla żądania w takim stopniu, w jakim jest rozwiązane
przed skryptem, i `getRaw()` w postaci zapisanej, `method`, `environment.get`,
`variables.get`) oraz:

| Pomocnik | Co robi |
| --- | --- |
| `request.variables.set(name, value)` | Zmienna tylko dla tego żądania, używana jako `{{name}}`. Ma pierwszeństwo przed każdą inną zmienną, łącznie z wierszami `@name = value` pliku |
| `crypto.sha256()`, `crypto.md5()`, `crypto.sha1()`, `crypto.sha384()`, `crypto.sha512()`, `crypto.sha3("256")` | Skrót: `.updateWithText(text)`, `.updateWithHex(hex)` lub `.updateWithBase64(text)`, potem `.digest().toHex()` lub `.digest().toBase64(urlSafe)` |
| `crypto.hmac.sha256()` (i pozostałe) | HMAC: najpierw `.withTextSecret(secret)`, `.withHexSecret(hex)` lub `.withBase64Secret(text)`, potem jak przy skrócie |
| `jwt.sign(payload, key, options)` / `jwt.verify(token, key, options)` / `jwt.decode(token)` | JSON Web Tokens z sekretem (HS256/384/512) lub kluczem PEM (algorytmy RS, PS i ES); opcje obejmują `algorithm`, `expiresIn`, `audience`, `issuer`, `subject` |

`crypto` i `jwt` działają także w obsłudze odpowiedzi. Jeśli skrypt przed żądaniem nie może
się uruchomić (niezaufany folder, brak Node.js, błąd, przekroczenie czasu), jego żądanie
**nie jest wysyłane**, a widok odpowiedzi otwiera się na karcie informacyjnej **Skrypt przed żądaniem nie został
uruchomiony**, która podaje powód (zobacz [Gdy żądanie się nie powiedzie](/docs/http-client-responses#when-a-request-fails));
pozostałe żądania Uruchom wszystkie nadal są uruchamiane. Skrypt, który zatrzymał się z błędem,
pokazuje go na karcie Testy, pod **Błąd skryptu przed żądaniem**; przycisk
**Pokaż wyjście skryptu** na karcie informacyjnej go otwiera. `client.exit()` kończy skrypt i
wysyła żądanie.

## Debugowanie skryptów

**HTTP: Debuguj żądanie przy kursorze** (`http.debugRequest`) wysyła żądanie przy
kursorze z jego skryptami przed żądaniem i obsługą odpowiedzi pod
[debugerem JavaScript](/docs/javascript-typescript#debugging). Jest też dostępne jako **Debuguj żądanie** w
menu kontekstowym pliku `.http` i to właśnie robi Debuguj w pliku `.http`.
Skrypt zatrzymuje się w swoich punktach przerwania ze stosem wywołań, zmiennymi, obserwowanymi wyrażeniami i
pracą krokową jak w każdej sesji JavaScript. Gdy kontynuujesz, żądanie idzie dalej.

- Ustawiaj punkty przerwania w wierszach bloku `{% %}` w samym pliku `.http`
  lub w pliku skryptu `./check.js`. W pozostałych miejscach pliku `.http` nie ma
  na czym się zatrzymać, więc punkt przerwania nie jest tam ustawiany.
- Wymaga debugowania JavaScriptu, jak dla pliku `.js`:
  [zainstaluj vscode-js-debug](/docs/debugging-adapters#installing-adapters) i pozostaw
  włączone **Włącz debugowanie (DAP)** w **Ustawienia → Debugowanie** (domyślnie jest włączone).
- Wstrzymany skrypt nie jest zatrzymywany przez limit czasu skryptu. Jeśli debuger nie
  dołączy w ciągu 30 sekund, skrypt zostaje zatrzymany.
- **Uruchom ponownie** nie wysyła żądania ponownie; uruchom jeszcze raz Debuguj żądanie.
- Skrypt działa jak zwykle: tylko z zaufanego folderu, bez twoich
  zmiennych środowiskowych, w modelu uprawnień Node. Inspektor Node jest
  dozwolony tylko dla Debuguj żądanie, na losowym porcie na tej maszynie. Node potrafi
  wpuścić debuger w ramach modelu uprawnień od Node.js 24.12; na
  starszym Node debugowany skrypt działa bez modelu uprawnień, a
  konsola debugowania, pasek stanu i ostrzeżenia odpowiedzi o tym informują.

## Zmienne sesji

To, co zachowa `client.global.set` lub `@capture`, jest używane przez późniejsze żądania jako
`{{name}}`: przez następne żądania **Uruchom wszystkie** albo, gdy uruchamiasz je po
kolei, dopóki plik jest otwarty. Ma pierwszeństwo przed zmienną
środowiska o tej samej nazwie, a wiersz `@name = value` w pliku ma
pierwszeństwo przed nią. Jej wartość jest wysyłana tak, jak jest: `{{…}}` w jej wnętrzu nie jest
wypełniane. Zmienne sesji są czyszczone, gdy wybierzesz inne środowisko lub
zamkniesz plik. `{{name}}`, które plik ustawia w ten sposób (przez `@capture` albo przez
`client.global.set` lub `request.variables.set` w skrypcie w pliku albo w pliku skryptu,
który plik uruchamia), nie jest podkreślane jako nierozwiązane. Po edycji pliku
skryptu podkreślenia nadążają przy następnym sprawdzeniu pliku `.http`: gdy
go edytujesz lub wybierzesz inne środowisko.

`client.global.headers.set(name, value)` dodaje nagłówek do kolejnych
żądań, a także do własnego żądania, gdy ustawia go skrypt przed żądaniem. Własny
nagłówek żądania o tej nazwie ma pierwszeństwo, nagłówek `Host` nigdy nie jest ustawiany, a
`client.global.headers.clear(name)` usuwa nagłówek. Nagłówki globalne są czyszczone razem
ze zmiennymi sesji.

## Co może robić obsługa odpowiedzi

Obsługa odpowiedzi i skrypty przed żądaniem to kod, który przyszedł razem z folderem, więc
działają tylko z **zaufanego** folderu: Editora pyta raz na uruchomienie, z **Anuluj** jako
przyciskiem domyślnym, a odpowiedź to to samo zaufanie, którego używają
[sekrety](/docs/http-client#secrets-and-trusted-folders) i skrypty budowania. W folderze, któremu
nie ufasz, obsługa odpowiedzi jest pomijana z ostrzeżeniem, a `@assert` i `@capture`
nadal działają, zaś żądanie ze skryptem przed żądaniem nie jest wysyłane. Plik skryptu
także musi być w zaufanym folderze i mieć najwyżej 1 MB.

Node.js jest uruchamiany bez twoich zmiennych środowiskowych, więc obsługa odpowiedzi nie może odczytać
tokenu z `process.env`. Na Node.js 20 lub nowszym działa w modelu uprawnień
Node: nie może zapisywać plików, uruchamiać procesów ani używać wątków roboczych (worker threads). Wartość, którą
żądanie odczytało z `$processEnv`, `$env` lub `$dotenv`, dociera do obsługi odpowiedzi zamaskowana.
Skrypt **może** wysyłać żądania sieciowe. Jest zatrzymywany po 10 sekundach. Skrypty
w pliku zdalnym (SFTP) nie działają.

Skrypty nigdy nie widzą sekretów: `request.environment.get` zwraca wartości środowiska
w postaci zapisanej, więc `{{$dotenv KEY}}` pozostaje tym tekstem. Klucz podpisywania trzymaj w
`http-client.private.env.json` jako zwykłą wartość. Wartość ustawiona przez skrypt jest wysyłana tak,
jak jest, nigdy nie jest wypełniana, więc skrypt nie może sprawić, by żądanie odczytało `$env` lub
`$dotenv`. Gdy żądanie odczytujące sekret idzie do hosta zbudowanego z wartości
skryptu (lub wcześniejszej odpowiedzi), pytanie o sekrety informuje, że host jest
wybierany przez wcześniejszą odpowiedź lub skrypt.

**Ustawienia → Web** wyłącza skrypty, wybiera używany Node.js i ustawia
limit czasu. Gdy pole jest puste, skrypty działają na tym samym Node.js co Uruchom: z pliku
`.nvmrc` lub `.node-version` projektu, potem z ustawienia **Node.js**, potem `node` z
`PATH` (zobacz [Który Node.js działa](/docs/javascript-typescript#running)). Wiersz Wykryto
pod **Node.js dla skryptów HTTP** informuje, czy ten node jest dostępny (*node: znaleziono
(/usr/bin/node)* lub *node: nie znaleziono*), a wiersze skryptów są wyszarzone, gdy
klient HTTP lub jego skrypty są wyłączone.
[Doctor](/docs/doctor) pokazuje, który Node.js je uruchamia i czy model uprawnień
jest włączony.

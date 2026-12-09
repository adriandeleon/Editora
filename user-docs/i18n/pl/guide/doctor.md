---
title: Doctor
description: "Raport kondycji Doctor: co sprawdza, jak czytać wiersz i na nim działać, wiersze serwerów języka oraz aktualizacja przypiętych serwerów i narzędzi."
source: 19641fb79bc9
---

**`View: Doctor`** (**Widok: Doctor**, w menu Narzędzia i w palecie poleceń, z
odnośnikiem na stronie powitalnej i w przycisku **Otwórz Doctor** dziennika
komunikatów) otwiera na całej karcie raport kondycji każdego zewnętrznego
polecenia, na którym opierają się funkcje Editory, w duchu `flutter doctor`.
Obejmuje Git i GitHub CLI (w tym to, czy `gh` jest zalogowany), ripgrep, GnuPG
i jego monit o hasło do zaszyfrowanych plików, narzędzia podglądu i diagramów
(`mmdc`, `maid`, Graphviz, PlantUML, Typst CLI), każdy włączony serwer języka,
formater Python, ShellCheck i shfmt, ESLint, Prettier i Biome projektu
JavaScript, każdy adapter debugowania obsługiwany przez Editorę, interpretery do
uruchamiania (ze sprawdzeniem JDK 25 dla Javy oraz z interpreterem Python i
Node.js, które współdzielą Uruchamianie, Debugowanie i serwery języka), Node.js
dla skryptów HTTP, narzędzia budowania, dostawcę AI i agenta, silnik kontenerów
(oraz WSL w systemie Windows), zapis z podwyższonymi uprawnieniami, przeglądarki,
wymagania wstępne instalatora wbudowanego w aplikację, to, czy okno jest
rysowane na GPU ([Renderowanie grafiki](/docs/troubleshooting#the-whole-window-lags-menus-scrolling-typing)),
oraz wtyczki, których nie udało się załadować lub uruchomić.

Zacznij tutaj, gdy coś, co powinno działać, nie działa: w jednym przebiegu
odpowiada na pytanie „czy narzędzie jest zainstalowane, czy to wersja, o której
myślę, i czy Editora patrzy na właściwą”. Aby zobaczyć, co te narzędzia robią w
tej chwili i ile kosztują, otwórz [Aktywność](/docs/activity). **Kopiuj raport**
umieszcza cały raport w schowku, gotowy do wklejenia do zgłoszenia błędu.

![Karta Doctor przewinięta do Narzędzi budowania: Maven, npm, Cargo, Go toolchain, Clojure CLI, Leiningen i jkit 0.4.0 OK oraz pięć kolejnych niezainstalowanych; AI i agenty wyłączone z przyciskiem Włącz; pozostałe sekcje zwinięte do jednego wiersza OK każda](/screenshots/docs/doctor.png "Doctor umieszcza na początku to, co wymaga uwagi, i zwija sekcje, w których wszystko jest OK.")

## Czytanie raportu

Brakujące narzędzie jest problemem tylko wtedy, gdy okno go potrzebuje: otwarty
jest plik w danym języku, projekt ma plik znacznikowy narzędzia albo ustawiono
jego polecenie. Wszystko inne jest pokazywane jako **Nie zainstalowano** i nie
jest liczone. Wiersz **Formater Python** (Ruff lub Black) jest opcjonalny w ten
sam sposób: jest ostrzeżeniem tylko wtedy, gdy włączone jest **Formatuj przy
zapisie (Ruff/Black)**. Problemy i ostrzeżenia są zebrane w grupie **Wymaga
uwagi** u góry; sekcje, w których wszystko jest OK, zwijają się do jednego
wiersza.

Każdy wiersz pokazuje rozwiązane polecenie oraz jego wersję lub ścieżkę. Gdy coś
jest nie tak, wiersz zawiera wskazówkę prostym językiem i jej naprawę:
**Zainstaluj…** (instalator wbudowany w aplikację), **Włącz** dla wyłączonej
funkcji, **Jak zainstalować** oraz **Ustawienia…** prowadzące wprost do
właściwej strony. Podczas pobierania instalacji wiersz stanu podaje, ile już
dotarło; **Instalacja: Anuluj** (`install.cancel`) ją zatrzymuje, a pobieranie,
które przez minutę nic nie przesyła, zostaje porzucone. Za serwerem proxy
pobieranie idzie przez ten, który wskazuje `HTTPS_PROXY`. Wszystkie sprawdzenia
działają poza wątkiem interfejsu i tylko wtedy, gdy otwierasz lub odświeżasz
ekran.

Przyciski wiersza są też poleceniami, działającymi na wierszu, w którym jest
fokus klawiatury: **Doctor: Zainstaluj lub zaktualizuj narzędzie kontroli**
(`doctor.installRow`), **Otwórz instrukcję instalacji kontroli**
(`doctor.howToInstallRow`), **Otwórz ustawienia kontroli**
(`doctor.openRowSettings`) i **Wyczyść pamięć podręczną kontroli**
(`doctor.clearRow`); **Kopiuj kontrolę** (`doctor.copyRow`), **Kopiuj ścieżkę
kontroli** (`doctor.copyRowPath`) i **Pokaż ścieżkę kontroli w menedżerze
plików** (`doctor.revealRowPath`) są w jego menu kontekstowym.

## Wiersze serwerów języka

Pod serwerem języka XML wiersz **Pamięć podręczna schematów XML** pokazuje, ile
serwer pobrał (schematy i DTD wskazane przez pliki XML) i gdzie to przechowuje,
w `cache/lemminx` w folderze konfiguracji Editory, z przyciskiem **Wyczyść**.
Gdy serwer XML jest wyłączony, wiersz znajduje się zamiast tego pod serwerem
Maven `pom.xml`, a w obu przypadkach trafia razem ze swoim serwerem do grupy
**Wymaga uwagi**. Pod serwerem Maven wiersz **Magazyn artefaktów lemminx-maven**
pokazuje rozmiar folderu `.lemminx-maven`, w którym lemminx-maven przechowuje to,
co rozwiązuje (obok lokalnego repozytorium Maven: `~/.m2/.lemminx-maven` albo
obok folderu wskazanego przez `<localRepository>` w `~/.m2/settings.xml`, z
rozwiniętym `${env.…}`), z przyciskiem **Wyczyść** i pozycją **Pokaż w menedżerze
plików** w menu kontekstowym. Wiersz serwera XML podaje zapasową Javę (*Java
lemminx 0.30.1 (fallback)*), gdy XML na niej działa, i jest błędem, gdy
polecenie XML załadowałoby lemminx-maven, którego Editora odmawia uruchomienia.
Serwer języka, który ciągle się zawiesza albo którego żądania kończą się
niepowodzeniem, jest ostrzeżeniem z przyciskiem **Zainstaluj…**, który instaluje
go ponownie, i przyciskiem **Uruchom ponownie serwer**, który uruchamia ponownie
tylko ten serwer; to samo dotyczy serwera, którego to okno przestało uruchamiać
ponownie po tym, jak ciągle się zawieszał, oraz serwera Node.js
(bash-language-server, Pyright, serwery JSON, YAML i inne serwery npm), gdy nie
znaleziono `node`. Wiersze serwerów zainstalowanych przez npm pokazują wersję
zainstalowanego pakietu. Serwer języka, który kończy działanie zaraz po
uruchomieniu, pokazuje to, co wypisał, zamiast *OK*; w przypadku lemminx w
systemie Linux starszym niż glibc 2.34 zobacz
[Instalowanie lemminx](/docs/xml#installing-lemminx). Serwer, który ciągle
zawodzi, uruchamiając polecenie ustawione przez Ciebie w Ustawieniach, nie
dostaje przycisku **Zainstaluj…**, ponieważ instalacja nie zmieniłaby tego
polecenia: jego wskazówka mówi, aby poprawić polecenie lub je wyczyścić, by użyć
domyślnego, a potem kliknąć **Uruchom ponownie serwer**.

Wiersz **HTML** ostrzega, gdy używana kopia vscode-langservers-extracted nie może
załadować bibliotek TypeScriptu, co dotyczy każdej kopii zainstalowanej samodzielnie
przez npm: JavaScript w `<script>` nie ma wtedy DOM ani biblioteki standardowej,
po `document.` nic się nie uzupełnia i nie ma pomocy do parametrów.
**Aktualizuj** instaluje własną kopię Editory, która je ma, a puste polecenie
HTML jej używa. Polecenie będące tylko domyślnym tekstem
(`vscode-html-language-server --stdio`) liczy się jako puste, więc także dla
niego oferowana jest aktualizacja. Gdy polecenie HTML jest Twoje własne,
wskazówka mówi, aby wyczyścić jego polecenie w Ustawieniach, a potem kliknąć
Aktualizuj. Własna kopia Editory jest pokazywana w wierszu przez swój program,
jako *vscode-html-language-server --stdio (kopia Editory)*, a nie przez długą
ścieżkę w folderze konfiguracji. Zobacz
[Instalacja](/docs/html-language-server#installing-it).

Wiersz **Node.js** liczy otwarte serwery zainstalowane przez npm (HTML, CSS,
JSON, YAML, Bash, Pyright…) jako wymagające Node.js, nie tylko JavaScript i
TypeScript. Gdy go brakuje, a jeden z nich go potrzebuje, wskazówka podaje nazwę
tego serwera albo, gdy potrzebuje go kilka, podaje ich nazwy i mówi, że są
skryptami Node.js, oraz radzi zainstalować Node.js lub wybrać go na karcie
**Node.js** w **Ustawienia → Narzędzia budowania**. Własny wiersz serwera, który
nie może się uruchomić bez Node.js, mówi to samo: zainstaluj Node.js (albo
uruchom Editorę tam, gdzie jest on w `PATH`) lub wybierz go w Ustawienia →
Narzędzia budowania → Node.js, a potem kliknij **Uruchom ponownie serwer**.

Wiersz **TypeScript / JavaScript** pokazuje TypeScript, na którym działa serwer,
i gdzie się znajduje. Ostrzega, gdy ten TypeScript jest w wersji 6 lub nowszej:
TypeScript 6 pomija `@types/node` i inne zainstalowane pakiety `@types`, chyba
że wymienia je tsconfig, a TypeScript 7 nie ma `tsserver`, więc serwer nie może
na nim działać. **Aktualizuj…** instaluje własny TypeScript 5.9 Editory, którego
serwer potem używa. Gdy polecenie serwera jest Twoje własne, wskazówka mówi, aby
zamiast tego użyć **Zainstaluj…** na karcie TypeScript w Ustawienia → LSP; Twoje
polecenie używa wtedy TypeScriptu Editory. Zobacz
[Funkcje TypeScript są wyłączone lub pokazują fałszywe błędy](/docs/troubleshooting#typescript-features-are-off-or-show-false-errors).


## ESLint, Prettier i Biome

W projekcie z plikiem `package.json` w katalogu głównym sekcja **Formatowanie i
linting** ma wiersze **ESLint**, **Prettier** i **Biome**. Każdy odczytuje
narzędzie z własnego `node_modules` projektu, a jego wersję z pliku
`package.json` narzędzia; nic nie jest uruchamiane.

- **OK**: narzędzie jest zainstalowane, a folder jest zaufany. Wiersz pokazuje
  jego wersję i ścieżkę.
- **Nie zainstalowano** (nie jest liczone): projekt nie ma konfiguracji ESLint
  albo nie używa Prettier ani Biome.
- **Ostrzeżenie**: projekt ma konfigurację (albo Prettier w zależnościach, albo
  narzędzie wybrane jako **Formatter**), ale narzędzie nie jest zainstalowane;
  uruchom `npm install` w projekcie. Albo narzędzie jest zainstalowane, ale folder
  nie jest zaufany, a narzędzia działają tylko w zaufanych folderach.
- **Wyłączone**: w Ustawieniach wyłączono **Sprawdzaj za pomocą ESLint** (tylko
  wiersz ESLint).

Ich przycisk **Ustawienia…** otwiera Ustawienia → LSP; zobacz
[ESLint](/docs/javascript-typescript#eslint) i
[Formatowanie JavaScript i TypeScript](/docs/javascript-typescript#formatting-javascript-and-typescript).

## Aktualizuj… dla serwerów starszych niż te w Editorze

Editora instaluje niektóre serwery i narzędzia dokładnie w tym wydaniu, z którym
jest testowana: jdtls (Java), debuger JavaScript (js-debug), lemminx (XML),
serwer Maven `pom.xml` (lemminx-maven), gls (Groovy), Metals (Scala), serwer
Kotlin, clojure-lsp, bash-language-server, vscode-langservers-extracted (serwery
HTML, CSS i JSON), ShellCheck i shfmt. Nowsza Editora może przejść na nowsze
wydanie któregoś z nich. Gdy posiadana kopia jest starsza niż ta, z którą
testowana jest ta Editora, jej wiersz w Doctor jest ostrzeżeniem podającym obie
wersje, a jej przycisk **Zainstaluj…** zmienia się w **Aktualizuj…**.

**Aktualizuj…** pobiera wydanie, z którym testowana jest Editora, zastępuje starą
kopię i uruchamia na niej ponownie serwer. Jeśli pobieranie się nie powiedzie,
serwer uruchamia się ponownie na starej kopii. Zainstaluj… w Ustawieniach także
zastępuje własną kopię Editory, gdy wiadomo, że jest starsza.

Treść ostrzeżenia zależy od tego, czyja to kopia:

- **Zainstalowała ją Editora.** Na przykład *Editora zainstalowała 0.10.0; to
  wydanie Editory jest testowane z 0.11.0.* Aktualizuj ją zastępuje.
- **Zainstalowana przez wcześniejszą Editorę.** Editora zapisuje wersję każdej
  instalowanej kopii. W przypadku kopii bez takiego zapisu Doctor odczytuje
  wersję z jej plików albo z tego, co wypisuje program, o ile to możliwe. Gdy
  nie da się tego ustalić (na przykład dla serwera Kotlin z wcześniejszej
  Editory), wiersz mówi, że kopia może być starsza, i oferuje Aktualizuj, co
  instaluje testowane wydanie.
- **Twoja własna kopia jest starsza.** Serwer języka zainstalowany przez Ciebie
  albo ShellCheck lub shfmt znaleziony w Twoim `PATH`: Aktualizuj instaluje
  własną kopię Editory i używa jej zamiast Twojej, a Twoja kopia zostaje tam,
  gdzie jest. Doctor ostrzega o Twojej własnej kopii tylko wtedy, gdy potrafi
  ustalić jej wersję; w przeciwnym razie wiersz pozostaje OK.
- **Ścieżka do ShellCheck lub shfmt ustawiona w Ustawieniach.** Dostajesz
  ostrzeżenie, ale bez Aktualizuj, ponieważ Ustawienia celowo wskazują tę kopię.
  Zaktualizuj ją samodzielnie albo wyczyść ścieżkę w **Ustawienia → LSP**, aby
  używać kopii Editory.

bash-language-server to globalny pakiet npm, a nie kopia w folderze Editory. Jego
wiersz ostrzega, gdy jest starszy niż 5.7, najstarsze wydanie, które dobrze
działa z Editorą, a Aktualizuj instaluje testowane 5.8.1.

vscode-langservers-extracted jest instalowany przez npm do `plugins/lsp/web` w
folderze konfiguracji Editory, w wersji 4.10.0. W przypadku Twojej własnej kopii
Doctor odczytuje wersję z jej `package.json`.

## Sprawdzanie nowszych wersji

Wiele innych serwerów i narzędzi Editora instaluje w ich najnowszym wydaniu,
więc nie ma testowanej wersji do porównania. **Sprawdź nowsze wersje**, w
nagłówku Doctor, pyta miejsce publikacji każdego z nich (npm, proxy modułów Go,
GitHub i HashiCorp) o najnowsze wydanie. Obejmuje Pyright, serwery YAML,
Dockerfile, TOML i Astro, gopls, clangd, lua-language-server, tinymist,
terraform-ls oraz Mermaid CLI (`mmdc`), i tylko te, które są zainstalowane i
działają. typescript-language-server nie jest sprawdzany: Editora instaluje go w
wersji 5.3.0 z TypeScript 5.9.3 (zobacz
[TypeScript i JavaScript](/docs/javascript-typescript#language-server)), a
**Zainstaluj…** zastępuje własną kopię Editory, gdy jest od niej starsza.

Nic nie jest sprawdzane, dopóki nie klikniesz przycisku: otwarcie Doctor ani
kliknięcie **Odśwież** nigdy nie pyta o nowsze wersje. Pasek stanu mówi potem, co
wykazało sprawdzenie: nowsze wydania niektórych Twoich serwerów języka i
narzędzi, to, że wszystkie są w najnowszych wydaniach, albo to, że niektórych
nie udało się sprawdzić (na przykład, gdy jesteś offline).

Wiersz z nowszym wydaniem przechodzi do grupy **Dostępne aktualizacje**, poniżej
**Wymaga uwagi**, a podsumowanie zawiera do niej odnośnik. Wiersz pozostaje OK,
podaje, która wersja jest zainstalowana, a która jest najnowszym wydaniem, i ma
przycisk **Aktualizuj…**, który instaluje najnowsze wydanie. Editora pamięta
wynik sprawdzenia do zamknięcia okna, więc po Odśwież grupa nadal jest widoczna.

Przypięte serwery i narzędzia [opisane wyżej](#update-for-servers-older-than-editoras)
nigdy nie są sprawdzane: nowe wydanie Editory przynosi ich nowsze wersje, a
**Aktualizuj…** w ich wierszach je instaluje. Serwery aktualizowane przez łańcuch
narzędzi, takie jak rust-analyzer przez rustup, także nie są sprawdzane.

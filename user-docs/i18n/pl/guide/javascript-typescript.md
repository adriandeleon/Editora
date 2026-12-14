---
title: JavaScript & TypeScript
description: "Serwer TypeScript, ESLint i formatowanie, uruchamianie skryptów Node.js i Deno, testy Jest, Vitest, Deno i node:test oraz debugowanie kodu Node.js, Deno i przeglądarki."
source: 4a2036cf0015
---

JavaScript i TypeScript dostają analizę kodu od `typescript-language-server`, uruchamiają się pod Node.js (lub Deno) z marginesu, uruchamiają testy przez Jest, Vitest, Deno lub `node --test` i są debugowane przez js-debug z VS Code, w Node.js lub w przeglądarce. To, co wspólne dla wszystkich języków, opisują strony [serwerów języka](/docs/lsp), [uruchamiania](/docs/run-debug) i [debugowania](/docs/debugging); ta strona opisuje to, co swoiste dla JavaScript i TypeScript.

## Serwer języka

Pliki JavaScript i TypeScript używają **typescript-language-server**, który uruchamia
własny `tsserver` TypeScriptu. **Zainstaluj…** na jego karcie (lub *Instalacja: Obsługa
TypeScript / JavaScript (Node.js)*, `install.jsSupport`) instaluje
typescript-language-server **5.3.0** i TypeScript **5.9.3** przez npm do
`plugins/lsp/typescript` w folderze konfiguracji Editory. Nic nie jest instalowane
globalnie, więc twój własny `tsc` zostaje bez zmian. Gdy polecenie serwera jest
puste, Editora uruchamia tę kopię. Serwer działa na tym samym Node.js co
[Uruchamianie](#running).

**Dlaczego TypeScript 5.9.** TypeScript 6 pomija zainstalowane pakiety `@types`,
takie jak `@types/node`, chyba że wymienia je tsconfig. Kod Node.js
pokazuje wtedy fałszywe błędy, takie jak *Cannot find name 'process'*, a zwykły
JavaScript nie dostaje typów dla API Node. TypeScript 7 to nowy kompilator
napisany w Go, który nie ma `tsserver`, więc typescript-language-server nie może na nim
działać. TypeScript 5.9 nie ma żadnego z tych problemów.

**Który TypeScript działa**, w tej kolejności:

1. Własny `node_modules/typescript` folderu, w
   [zaufanym folderze](/docs/trusted-folders).
2. Własny TypeScript 5.9.3 Editory, gdy jest zainstalowany, nawet dla serwera
   zainstalowanego przez ciebie lub ustawionego przez ciebie polecenia.
3. TypeScript zainstalowany obok serwera.

Wiersz **TypeScript** na karcie pokazuje używany, na przykład *Własny Editory,
…*. Gdy aktywny jest plik JavaScript lub TypeScript, segment LSP paska stanu
też go podaje, na przykład **LSP: TypeScript 5.9.3**.

Gdy jedyny znaleziony TypeScript ma wersję 6 lub nowszą, wiersz TypeScript na karcie i
[Doctor](/docs/troubleshooting#typescript-features-are-off-or-show-false-errors)
ostrzegają o tym: *TypeScript 6.0.3: pomija pakiety @types* lub *TypeScript
7.0.2 nie ma tsserver*. Gdy nie ma TypeScriptu z `tsserver` (jest tylko
TypeScript 7 albo nie ma żadnego), Editora nie uruchamia serwera. Pasek
stanu o tym mówi, zaczynając od rozwiązania: *Zainstaluj TypeScript 5.9 (Ustawienia → LSP): TypeScript
7.0.2 nie ma tsserver*. Baner instalacji w pliku proponuje **Zainstaluj**, co dodaje
własny TypeScript 5.9.3 Editory i typescript-language-server 5.3.0 do jej własnego
folderu przez npm; twój własny TypeScript nie jest zmieniany. **Nie teraz** na banerze
i przełącznik propozycji instalacji działają tak jak przy brakującym serwerze. Editora
nie próbuje ponownie za każdym razem, gdy otwierasz inną kartę.

**Własny TypeScript folderu działa dopiero wtedy, gdy zaufasz folderowi.** Wiele projektów
ma własny `node_modules/typescript`. To kod z folderu, więc
Editora używa go tylko w zaufanym folderze, a pytanie o zaufanie o niego pyta
(zobacz [pytanie](#a-folders-own-typescript-and-the-trust-prompt)). Do tego czasu
używany jest własny TypeScript Editory, a w przeciwnym razie ten obok serwera. Gdy
własny TypeScript folderu ma inną wersję główną niż działający, pasek
stanu mówi o tym raz, gdy serwer jest gotowy: *Ten folder ma TypeScript
5.4.5, ale Editora uruchamia tutaj 5.9.3, dopóki folder nie zostanie uznany za zaufany*, ponieważ wyniki
mogą się różnić od własnego `tsc` folderu. Gdy własna kopia folderu jest jedyną,
serwer czeka, aż uruchomisz *Projekt: Zaufaj ustawieniom tego projektu*
(`lsp.trustProjectSettings`). Bez projektu pasek stanu mówi, że zaufać można tylko
projektowi, i wskazuje **Zainstaluj…**. Na zdalnym hoście
serwer nadal sam wybiera swój TypeScript.

**Definicje typów nie są pobierane.** Pozostawiony sam sobie serwer pobiera
pakiety `@types` z rejestru npm dla bibliotek, których używa twój JavaScript.
Editora to wyłącza. Aby to włączyć, użyj **Pobieraj definicje typów
automatycznie** na karcie TypeScript / JavaScript w **Ustawienia → LSP**. Gdy
folder nie ma typów Node.js, pasek stanu sugeruje
`npm install --save-dev @types/node`, aby podpowiedzi i uzupełnianie znały API Node.
Ta wskazówka zastępuje komunikat o gotowości serwera i zostaje na pasku stanu.

**Co dodaje:**

- **Uporządkuj importy** (`lsp.organizeImports`) sortuje importy i usuwa
  nieużywane. W wierszu z problemem menu akcji kodu proponuje też
  **Fix all**, **Add all missing imports** i **Remove unused**, a szybkie
  poprawki stosują własne wcięcia pliku.
- **Importy podążają za przeniesionymi plikami.** Przeniesienie lub zmiana nazwy pliku `.ts` lub `.js` w
  drzewie projektu aktualizuje importy, które go wskazują, w otwartych i zamkniętych plikach,
  i je zapisuje. Folder o zmienionej nazwie działa tak samo, chyba że obsługuje go
  serwer Java.
- **Szczegóły uzupełniania**: panel dokumentacji obok uzupełniania pokazuje
  sygnaturę, na przykład parametry metody lub to, skąd pochodzi
  automatyczny import.
- **Wskazówki inline** dla nazw parametrów, typów zwracanych i wartości wyliczeń, gdy
  [wskazówki inline](/docs/lsp-navigation#reading-the-code) są włączone.
- **Soczewki kodu**: liczba odwołań przy każdej funkcji, gdy soczewki kodu są
  włączone.
- **Sparowane znaczniki JSX**: w plikach JSX i TSX zmiana nazwy `<div>` zmienia nazwę jego
  `</div>` podczas pisania i odwrotnie; pisanie w `<>` nadaje nazwę także
  `</>` fragmentu. Serwer mówi, które znaczniki tworzą pary, chwilę po tym, jak
  kursor zatrzyma się w nazwie znacznika. **Automatycznie zmieniaj nazwę sparowanego znacznika HTML/XML**
  (Ustawienia → Edytor → Edycja) to wyłącza, tak jak dla
  [HTML](/docs/html).

`tsserver`, który padnie, uruchamia serwer ponownie, w ramach
[limitu awarii](/docs/lsp#while-the-server-works), a pasek stanu mówi, że serwer nieoczekiwanie się
zatrzymał. Pliki JavaScript i TypeScript zachowują swój serwer do
**50 000 wierszy**, nawet gdy limit **Wyłącz serwer języka powyżej** jest ustawiony niżej.

**Projekt za duży na pamięć serwera.** `tsserver` działa w Node.js, który
domyślnie daje mu stertę 4 GB; bardzo duży program (własne repozytorium
VS Code, 12 000 plików w jednym `tsconfig.json`) potrzebuje więcej. Gdy zabraknie
mu pamięci, serwer nie jest uruchamiany ponownie, by uderzyć w tę samą ścianę: pasek
stanu mówi „TypeScript zabrakło pamięci w *projekcie* (sterta 4 GB)”, karty projektu
tracą diagnostykę, a Editora proponuje podwojenie pamięci i ponowne uruchomienie
serwera, maksymalnie do połowy pamięci komputera. **Ustawienia → LSP → TypeScript →
Pamięć serwera TypeScript (MB)** pozwala ustawić ją samodzielnie, dla każdego projektu
(0 zachowuje domyślną wartość Node). W dużym projekcie (2000 plików TypeScript
i JavaScript lub więcej, nie licząc `node_modules`, `dist` i `out`) serwer z pamięcią
większą niż domyślna liczy się jako jeden z
[dużych serwerów działających na zmianę](/docs/lsp#workspace-roots-and-lifetime),
proporcjonalnie do swojego rozmiaru: przy 8 GB może czekać, aż najpierw zatrzyma się
serwer Java. Mniejszy projekt nigdy nie zapełnia tej pamięci, więc jego serwer
uruchamia się od razu.

**Katalogi główne obszaru roboczego.** Bez otwartego projektu katalogiem głównym serwera dla pliku jest
najbliższy folder z `tsconfig.json` lub `jsconfig.json`, potem folder z
`package.json`, potem repozytorium Git. Monorepo nadal dostaje **jeden serwer**:
katalog główny rozszerza się do najbardziej zewnętrznego folderu powyżej, który jest katalogiem głównym obszaru roboczego, czyli takiego
z `package.json` wymieniającym `"workspaces"`, z `pnpm-workspace.yaml` lub z
`tsconfig.json` z `"references"`. Nigdy nie rozszerza się do twojego folderu domowego ani
wyżej i nigdy poza otwarty projekt. Skrypty bez żadnego z tych plików nad
sobą dzielą jeden serwer, gdziekolwiek są, zamiast uruchamiać każdy własny.

![main.ts z kursorem na checkout i kartą podpowiedzi serwera TypeScript: (alias) checkout(shelf: readonly Item[], limit: number): Receipt, zaimportowane z ./shelf.ts; pasek stanu pokazuje LSP: TypeScript 6.0.3](/screenshots/docs/ts-hover.png "Podpowiedź serwera TypeScript dla zaimportowanej funkcji.")

### Własny TypeScript folderu i pytanie o zaufanie

Gdy folder nie wnosi do zaufania niczego poza własnym TypeScriptem, pytanie o zaufanie
dotyczy tylko tego: **Uruchomić własny TypeScript folderu *nazwa*?** Mówi ono, że
po zaufaniu funkcje JavaScript i TypeScript uruchamiają tę kopię zamiast
kopii Editory i że jej kod działa z twoimi uprawnieniami. Każda kopia jest wymieniona w
jednym wierszu, na przykład *TypeScript 5.9.3 w node_modules/typescript, uruchamiany przez
serwer TypeScript / JavaScript*. Gdy folder ma też
`.editora/settings.json` z ustawieniami do zaufania, pytanie jest zwykłym
**Użyć ustawień folderu *nazwa*?**, z wierszami TypeScript na
liście.

Serwer Astro też wczytuje TypeScript. Jego wiersz (*… wczytywany przez serwer
Astro*) pojawia się tylko wtedy, gdy folder ma `astro.config.*` lub otwarty jest plik `.astro`.
Zaufanie jest zapamiętywane dla folderu i folderów w nim;
cofniesz je w Ustawienia → Zaawansowane, w sekcji Zaufane foldery.

### ESLint

Własny **ESLint** projektu sprawdza pliki JavaScript i TypeScript (`.js`,
`.jsx`, `.mjs`, `.cjs`, `.ts`, `.tsx`, `.mts` i `.cts`), gdy projekt ma konfigurację ESLint
(`eslint.config.*`, plik `.eslintrc*` lub klucz `eslintConfig`
w `package.json`) i ESLint zainstalowany w `node_modules`. Sprawdza
plik, gdy jego karta jest pokazana, 2 s po tym, jak przestaniesz pisać, i przy zapisie. Jego
problemy dołączają do problemów serwera TypeScript w falistych podkreśleniach, liczniku problemów i
oknie Problemy, z **eslint** jako źródłem. ESLint działa z folderu swojej
konfiguracji, na Node.js projektu i tylko z `node_modules`
projektu: kopia globalna lub z `PATH` nigdy nie jest używana.

- **Akcje kodu** wymieniają poprawki i sugestie dla każdego problemu, takie jak *Napraw
  ten problem no-var*, oraz *Napraw wszystkie problemy ESLint możliwe do naprawienia automatycznie*. Pokazują się,
  gdy działa serwer TypeScript; żarówka nie zapala się dla wiersza
  z samymi problemami ESLint.
- **ESLint: Napraw wszystkie problemy** (`eslint.fixAll`) stosuje każdą automatyczną poprawkę
  w aktywnym pliku. Pasek stanu mówi, ile problemów zostało. Poprawka
  ze sprawdzenia starszego niż twoja ostatnia edycja jest odrzucana z komunikatem *Plik zmienił się
  od czasu sprawdzenia przez ESLint*; spróbuj ponownie chwilę później.

ESLint wczytuje konfigurację i wtyczki projektu, które są kodem, więc
działa tylko w [zaufanym folderze](/docs/trusted-folders). W
niezaufanym pierwszy plik JavaScript lub TypeScript projektu mówi o tym
raz na okno, z przyciskami **Zaufaj folderowi** i **Nie teraz**. Projekt z
konfiguracją, ale bez zainstalowanego ESLint, milczy; wiersz **ESLint** w Doctor
mówi *Znaleziono konfigurację ESLint, ale ESLint nie jest zainstalowany*.

Problemy ESLint są pokazywane tylko wtedy, gdy **Włącz LSP (serwery języka)** jest włączone.
**ESLint: Napraw wszystkie problemy**, poprawki przy zapisie oraz Prettier lub Biome działają, gdy jest
wyłączone. Aby zatrzymać ESLint, wyłącz **Sprawdzaj za pomocą ESLint** (zobacz
[ustawienia](#eslint-and-formatting-settings)).

### Formatowanie JavaScript i TypeScript

**Formatuj dokument** (`lsp.formatDocument`) w pliku JavaScript lub TypeScript
używa ustawienia **Formater**:

- **Automatycznie** (domyślnie): **Prettier** projektu, gdy projekt go używa
  (plik konfiguracji Prettier, klucz `prettier` w `package.json` lub
  Prettier wśród zależności) i ma go zainstalowanego; w przeciwnym razie jego **Biome**,
  gdy ma `biome.json` lub `biome.jsonc` i zainstalowany Biome; w przeciwnym razie
  serwer TypeScript.
- **Prettier** lub **Biome**: to narzędzie, gdy jest zainstalowane w projekcie,
  niezależnie od konfiguracji.
- **Serwer TypeScript**: zawsze serwer.

Prettier i Biome działają z `node_modules` projektu na Node.js
projektu i tylko w zaufanym folderze. Przy **Automatycznie** niezaufany folder
lub brakujące narzędzie zostawia plik serwerowi. Przy **Prettier** lub
**Biome** narzędzie, które nie może działać, pokazuje powód na pasku stanu i zostawia
tekst bez zmian. Wynikiem jest jedna edycja do cofnięcia, a pasek stanu podaje
narzędzie, na przykład *Sformatowano za pomocą Prettier*. Gdy narzędzie zawiedzie, pasek
stanu pokazuje pierwszy wiersz jego błędu, a tekst zostaje taki, jaki był.

Przy zaznaczeniu Formatuj dokument przekazuje Prettierowi zakres zaznaczenia. Biome
lub brak narzędzia zostawia zakres serwerowi.

### Akcje przy zapisie

Trzy przełączniki porządkują plik JavaScript lub TypeScript po zapisaniu, w tej
kolejności: **Porządkuj importy przy zapisie**, **Stosuj poprawki ESLint przy zapisie** i
**Formatuj przy zapisie**. Działają po jawnym zapisie, nigdy po automatycznym zapisie.
Gdy zmienią plik, Editora zapisuje go ponownie, a jedno cofnięcie wycofuje wszystkie
ich zmiany. Krok jest pomijany, gdy piszesz w pliku w trakcie jego działania.
Porządkowanie importów wymaga serwera TypeScript. Wszystkie trzy są domyślnie wyłączone.

### Ustawienia ESLint i formatowania

Grupa **ESLint i formatowanie** na karcie TypeScript / JavaScript w
**Ustawienia → LSP** zawiera:

| Ustawienie | Wartości | Domyślnie |
|---|---|---|
| **Sprawdzaj za pomocą ESLint** | Włączone · Wyłączone | Włączone |
| **Formater** | Automatycznie · Prettier · Biome · Serwer TypeScript | Automatycznie |
| **Porządkuj importy przy zapisie** | Włączone · Wyłączone | Wyłączone |
| **Stosuj poprawki ESLint przy zapisie** | Włączone · Wyłączone | Wyłączone |
| **Formatuj przy zapisie** | Włączone · Wyłączone | Wyłączone |

Obowiązują we wszystkich oknach naraz.

## Uruchamianie

<a id="running-nodejs-scripts"></a>Plik `.js`, `.mjs`, `.cjs`, `.ts`, `.mts` lub `.cts` uruchamia się pod Node.js,
podobnie jak skrypt, którego shebang wskazuje `node`. Plik deklaracji typów (`.d.ts`)
nie zawiera kodu, więc nie dostaje ▶. Pliki JSX i TSX wymagają bundlera, więc Uruchom ich nie
uruchamia.

**Który Node.js działa.** Uruchom, konfiguracje uruchamiania, Debuguj, skrypty npm i
serwer języka TypeScript używają tego samego Node.js. Wygrywa pierwszy z tych:

1. pole **Node.js** konfiguracji uruchamiania;
2. wersja wskazana przez plik `.nvmrc` lub `.node-version`, gdy nvm ma tę
   wersję zainstalowaną. Plik jest szukany od folderu skryptu w górę do
   katalogu głównego projektu, więc główny `.nvmrc` monorepo liczy się dla każdego z jego pakietów
   (bez otwartego projektu wyszukiwanie kończy się na folderze pakietu). Wersje nvm
   są szukane w `$NVM_DIR` (lub `$XDG_CONFIG_HOME/nvm`), a potem w
   `~/.nvm`. Wersja taka jak
   `20` lub `20.11` wybiera najnowszą pasującą instalację; alias taki jak `lts/*`
   nie jest rozwijany;
3. pole **Node.js** na karcie **Node.js** w **Ustawienia → Narzędzia
   budowania**;
4. `node` z twojego `PATH` (`PATH` powłoki logowania, więc domyślna wersja nvm, fnm
   lub Volta się liczy).

Gdy `.nvmrc` prosi o wersję, której nvm nie ma, uruchomienie przebiega dalej z
następnym Node.js z listy, a konsola Uruchamianie najpierw o tym mówi, na przykład
*.nvmrc prosi o Node.js 18, którego nvm nie ma: używany jest ustawienie Node.js*.

Na zdalnym hoście, w WSL lub w kontenerze Uruchom, ▶ pliku testów i Debuguj
wybierają w tej samej kolejności, z odpowiedziami tego hosta. `.nvmrc` lub
`.node-version` jest czytany na hoście, od folderu skryptu w górę do projektu
(lub folderu pakietu, bez projektu). Wersja pochodzi z nvm hosta
(`$NVM_DIR`, a w przeciwnym razie `$XDG_CONFIG_HOME/nvm`, potem `~/.nvm` tam). Krok 3 to
**Node.js** ustawiony dla tego hosta w Ustawienia → Zdalne → Ten host, a krok 4
`node` hosta. Wersja, której nvm hosta nie ma, lub alias taki jak
`lts/*` wraca do tych dwóch, a konsola Uruchamianie o tym mówi.

Inne serwery języka Editory z npm (HTML, CSS, JSON, YAML, Bash, Pyright…)
pomijają krok 2: działają na ustawieniu **Node.js**, a w przeciwnym razie na `node` z twojego `PATH`, więc
stary Node.js przypięty przez projekt nie może ich zepsuć.

Podpowiedź etykiety środowiska uruchomieniowego w oknie Uruchamianie kończy się informacją, skąd wybrano ten Node.js,
na przykład *Wybrano z: .nvmrc, via nvm*, także na hoście.
[Doctor](/docs/doctor) ma wiersz **Node.js**, który podaje
używany Node.js i powód jego wyboru, na przykład *ustawienie Node.js* lub
*.nvmrc, via nvm*.

**Gdzie działa.** Skrypt działa w folderze swojego pakietu: najbliższym folderze powyżej
z `package.json`, nigdy w folderze wewnątrz `node_modules` i nigdy w twoim folderze
domowym. Bez `package.json` działa we własnym folderze skryptu.

**Jak działa.** Editora dodaje `--enable-source-maps`, więc ślad stosu ze
skompilowanego kodu wskazuje oryginalne źródło, i ustawia `FORCE_COLOR=1`, więc konsola
Uruchamianie pokazuje kolory programu (chyba że ustawisz `NO_COLOR`). Shebang `node`
zachowuje swoje flagi, na przykład `#!/usr/bin/env -S node --no-warnings`, ale
działa pod Node.js wybranym powyżej. Shebang wskazujący `deno`, `bun`, `tsx`
lub `ts-node` uruchamia się tym programem, tak jak napisano.

**TypeScript** uruchamia się pierwszym sposobem, który działa dla pliku:

1. **tsx projektu.** Gdy `node_modules/tsx` jest w folderze pliku lub w
   folderze powyżej (aż do katalogu głównego projektu), Node.js uruchamia plik z
   `--import tsx`. Nadal jest to Node.js wybrany powyżej, z jego flagami.
2. **Skompilowany plik.** Gdy najbliższy `tsconfig.json` ma `outDir`, a
   plik, do którego kompiluje, istnieje (`src/index.ts` → `dist/index.js`), ten plik
   jest uruchamiany, z mapami źródeł. Pierwszy wiersz konsoli o tym mówi: *Uruchamianie
   skompilowanego dist/index.js (zbudowanego z src/index.ts)*. Gdy skompilowany plik jest
   starszy niż jego źródło, wiersz mówi, by zbudować ponownie, aby uruchomić najnowsze
   zmiany.
3. **Zwykły Node.js** 22.18 lub nowszy, który sam usuwa typy. Na
   starszym Node.js Uruchom mówi, że plik wymaga 22.18 lub nowszego (albo tsx), zamiast
   pokazywać błąd składni. Zwykły Node.js nie potrafi odwzorować importu `./greet.js`
   na `greet.ts`, a tak projekt z `"module": "NodeNext"` zapisuje swoje
   importy; gdy taki import się nie powiedzie, po błędzie pojawia się wskazówka: dodaj tsx do
   projektu (`npm install -D tsx`) albo go zbuduj, aby Uruchom użyło skompilowanego pliku.

▶ pliku testów TypeScript idzie tą samą drogą.

**Pliki testów.** ▶ pliku testów uruchamia jego testy, pod Jest, Vitest, Deno
lub `node --test`; zobacz [Testy](#tests).

**Projekty Deno.** Plik, którego najbliższym plikiem projektu powyżej jest `deno.json`
lub `deno.jsonc` (przed jakimkolwiek `package.json`), uruchamia się pod Deno, jako
`deno run --allow-all`, z folderu tego `deno.json`. Każde uprawnienie
jest dozwolone, ponieważ konsola Uruchamianie nie może odpowiadać na pytania Deno o uprawnienia.
Shebang wskazujący program lub Node.js ustawiony w konfiguracji uruchamiania nadal
wygrywa. Editora szuka `deno` w twoim `PATH`, a w przeciwnym razie w `$DENO_INSTALL/bin`, a w przeciwnym razie w
`~/.deno/bin`; bez niego Uruchom mówi, że plik jest w projekcie Deno i że trzeba
zainstalować Deno z deno.com.

Gdy program działa, okno Uruchamianie podaje jego środowisko uruchomieniowe, na przykład
**Node.js 24.18.1** (zobacz
[Pod jakim środowiskiem działa program](/docs/run-debug#which-runtime-a-program-runs-under)).

## Testy

Plik testów to plik `*.test.*` lub `*.spec.*` albo dowolny skrypt w folderze `test/`,
`tests/` lub `__tests__/`. Jego ▶ i Uruchom plik uruchamiają jego testy
własnym narzędziem testowym pakietu, a **Uruchom test przy kursorze** (`test.runAtCaret`) uruchamia tylko
test lub blok `describe`, w którym stoi kursor. Test przy kursorze jest wyznaczany
z otaczających go wywołań `describe`, `context`, `suite`, `it` i `test` (z
`.only`, `.skip`, `.each` i podobnymi); gdy któraś nazwa po drodze nie jest zwykłym
ciągiem znaków, na przykład szablonem z `${…}`, uruchamia się cały plik. Wyniki trafiają do
[Wyników testów](/docs/test-runner), a **Uruchom ponownie nieudane testy** i
**Uruchom ten test ponownie** uruchamiają je znowu z własnym filtrem narzędzia testowego.

**Jest i Vitest.** Pakiet używa Vitest, gdy ma plik `vitest.config.*`
lub wymienia `vitest` w zależnościach, a w przeciwnym razie Jest, gdy ma
plik `jest.config.*`, zależność `jest` lub `jest-cli` albo klucz `"jest"` w
swoim `package.json`. Narzędzie testowe musi być zainstalowane w `node_modules` (w
pakiecie lub folderze powyżej, jak w obszarze roboczym); przed `npm install`
plik uruchamia się pod `node --test`. Editora uruchamia własny skrypt narzędzia testowego pod
Node.js wybranym [tak jak dla Uruchom](#running), z folderu pakietu:
Jest z `--runInBand`, Vitest z `vitest run`, który uruchamia się raz zamiast
obserwować zmiany. Test przy kursorze jest przekazywany przez nazwę (`-t`).

**Deno.** Plik testów w [projekcie Deno](#running) (`test.ts`,
`*_test.ts`, `*.test.ts` i podobne) uruchamia się pod `deno test --allow-all`;
test przy kursorze uruchamia się sam z `--filter`. Wywołanie `Deno.test(…)` najwyższego poziomu albo
`describe`, `it` lub `test` jest testem przy kursorze, ponieważ filtr Deno
dopasowuje tylko testy najwyższego poziomu.

**node:test.** Bez żadnego z tych narzędzi plik testów uruchamia się pod `node --test`.
Konsola Uruchamianie pokazuje własny czytelny raport node, a Wyniki testów czytają
raport TAP z tego samego uruchomienia. Plik testów, który nie daje się wczytać, na przykład z powodu
brakującego modułu, jest nieudanym wierszem nazwanym od pliku, z błędem i jego
stosem. Pominięty test lub test todo jest pokazywany jako pominięty pod własną nazwą, z
powodem lub bez. Uruchom ponownie nieudane testy na pliku, którego nie udało się wczytać, uruchamia cały
plik ponownie.

## Debugowanie

**Debuguj** w pliku JavaScript lub TypeScript (`.js`, `.mjs`, `.cjs`, `.ts`,
`.mts`, `.cts` lub skrypt z shebangiem `node`) uruchamia go pod vscode-js-debug,
dokładnie tak, jak uruchamia go Uruchom: ten sam Node.js, flagi, środowisko i
folder, a dla TypeScript tsx projektu lub skompilowany plik (zobacz
[Skrypty Node.js](#running)). Ten Node.js jest wybierany zgodnie z opisem w
[Który Node.js działa](#running): własny z konfiguracji, potem
`.nvmrc` lub `.node-version` projektu, potem karta **Node.js** w **Ustawienia → Narzędzia
budowania**, potem `node` z twojego `PATH`. Pierwszy wiersz konsoli debugowania to uruchamiane polecenie. Gdy jest
to skompilowany plik starszy niż jego źródło, mówi o tym czerwony wiersz: najpierw zbuduj projekt,
aby debugować najnowsze zmiany. Karta **JavaScript** w **Ustawienia →
Debugowanie** ma link do karty Node.js, a jej wiersz **Wykryto** podaje
wersję vscode-js-debug i Node.js, na którym działa, na przykład *znaleziono (1.117.0 ·
Node.js v24.18.1)*.

- Pliki **TypeScript** bez tsx ani skompilowanego pliku są debugowane na zwykłym
  Node.js 22.18 lub nowszym. Przy starszym Node.js Debuguj o tym mówi. W projekcie,
  który kompiluje swój TypeScript, punkt przerwania w źródle `.ts` zatrzymuje się tam, gdy
  działa skompilowany JavaScript, dzięki jego mapom źródeł.
- Plików **JSX i TSX** Node.js nie potrafi uruchomić. Debuguj zamiast tego skompilowany JavaScript;
  punkt przerwania w pliku `.jsx` lub `.tsx` nadal się tam zatrzymuje dzięki
  jego mapie źródeł.
- **Wyjście i wejście.** Całe wyjście trafia do konsoli debugowania w kolejności, w jakiej
  program je zapisał, z kolorami, łącznie z `process.stdout.write` i
  monitami `readline`. Wyjście na stderr nie jest pokazywane na czerwono, ponieważ dzieli
  strumień ze stdout, aby zachować tę kolejność. Program może czytać wiersze, które tam wpiszesz
  (zobacz
  [Wejście programu w konsoli debugowania](/docs/debugging#program-input-in-the-debug-console)).
- Własne moduły Node.js są pomijane, więc Wejdź do do nich nie wchodzi. W
  stosie wywołań własne ramki Node.js zwijają się w jeden wiersz, na przykład *… 7 ramek
  kodu środowiska uruchomieniowego lub bibliotek (kliknij, aby pokazać)*; kliknij go, aby je zobaczyć.
- Kod uruchomiony przez `eval` otwiera się tylko do odczytu tam, gdzie się zatrzymuje, i przyjmuje
  punkty przerwania na czas sesji (zobacz [Kod bez pliku](/docs/debugging-threads#code-without-a-file)).
  **Debugowanie: Załadowane źródła…** wymienia skrypty programu
  ([Załadowane źródła i moduły](/docs/debugging-threads#loaded-sources-and-modules)).
- [Punkty przerwania w lambdach](/docs/debugging-breakpoints#lambda-breakpoints) zatrzymują się wewnątrz funkcji strzałkowych i
  wyrażeń funkcyjnych za każdym razem, gdy się wykonują.
- Każdy punkt przerwania jest ustawiany przed rozpoczęciem działania programu, więc taki w
  pierwszych wierszach programu lub w funkcji, którą wywołuje od razu, zatrzymuje się już przy
  pierwszym uruchomieniu.
- Warunek punktu przerwania, który nie jest poprawnym JavaScriptem, oznacza punkt przerwania jako
  odrzucony, a konsola raz podaje powód.
- Procesy potomne i wątki robocze pokazują wszystkie swoje wątki. Wiersz stanu
  podaje plik, w którym zatrzymał się wątek, na przykład *Wstrzymano w worker.js —
  parent.js*.
- **Debuguj test przy kursorze** (`test.debugAtCaret`) uruchamia test przy kursorze
  pod narzędziem testowym pakietu (zobacz [Testy](#tests)) i zatrzymuje się na jego
  punktach przerwania: Jest w jednym procesie (`--runInBand`), Vitest z dołączanymi
  w miarę uruchamiania procesami roboczymi lub `node --test` z wzorcem nazwy.
- **Deno.** Debuguj w pliku [projektu Deno](#running) uruchamia go pod
  `deno run` (`deno test` dla testu lub Debuguj test przy kursorze) z
  `--inspect-wait`, a vscode-js-debug się do niego dołącza.
- [Konfiguracje uruchamiania](/docs/run-debug#run-configurations) **Skrypt Node.js** i **Skrypt npm**
  można debugować, uruchamiane tak, jak uruchamia je Uruchom.

**Aplikacje Electron.** W pakiecie, którego zależności wymieniają `electron`, z
Electronem zainstalowanym w `node_modules`, Debuguj na głównym pliku aplikacji (`main`
pakietu) lub na dowolnym pliku, który wczytuje `electron` (moduł okna, skrypt
preload), debuguje całą aplikację, tak jak razem robią to konfiguracje *Electron: Main* i
*Electron: Renderer* z VS Code: proces główny pod
debugerem, a okna aplikacji dołączone w drugiej sesji. Punkty przerwania
zatrzymują się zarówno w plikach procesu głównego, jak i w skryptach stron, a **Zatrzymaj**
kończy obie sesje i aplikację. Argumenty ustawione przez **Plik: Uruchom z
argumentami…** trafiają do Electrona. *Uruchom plik* na tych samych plikach uruchamia aplikację, tak jak
`npm start` (`electron .`). Electron pobiera swój program przy pierwszym
uruchomieniu, a nie przy `npm install`; do tego czasu Editora o tym mówi, a
`npx install-electron` w folderze aplikacji (lub jedno `npm start`) go pobiera.

**Dołączanie do działającego programu.** Uruchom Node.js z `--inspect` (na przykład
`node --inspect server.js`), a potem uruchom **Debugowanie: Dołącz do uruchomionego programu…**
(`debug.attach`) w pliku JavaScript lub TypeScript. Pyta o
`host:port` inspektora, na przykład `localhost:9229`. Po dołączeniu konsola
podaje adres, na przykład *Dołączono do 127.0.0.1:9229.* Program uruchomiony z `--inspect-brk` czeka
przed pierwszym wierszem; dołączenie go nie uruchamia, więc naciśnij Kontynuuj.
Lista wcześniejszych adresów dotyczy tylko JVM: w pliku JavaScript lub TypeScript
Dołącz i **Debugowanie: Dołącz ponownie** pytają o adres inspektora.
[Dołącz do procesu](/docs/debugging-sessions#attach-to-process) wymienia zamiast tego programy Node.js uruchomione z
`--inspect`, więc nie potrzebujesz adresu.

Sam vscode-js-debug wymaga do działania Node.js 18 lub nowszego. Starszy Node.js
wybrany dla projektu nadal uruchamia program, a vscode-js-debug działa na
najnowszym Node.js 18 lub nowszym, jaki ma nvm, a w przeciwnym razie na `node` z twojego `PATH`. Gdy
vscode-js-debug nie może się uruchomić albo nie znaleziono wystarczająco nowego Node.js, Debuguj o tym mówi,
zamiast zatrzymać się bez słowa. **Zainstaluj…** na karcie JavaScript
instaluje tylko vscode-js-debug v1.117.0, wersję przetestowaną z Editorą.

## Debugowanie w przeglądarce

**Debugowanie: Debuguj w przeglądarce…** (`debug.browser`, w **Uruchom ▸ Uruchom i dołącz**)
otwiera stronę internetową w Chrome, Edge lub innej przeglądarce Chromium (Chromium, Brave,
Vivaldi) pod vscode-js-debug albo w Firefox pod vscode-firefox-debug, tak jak robi to VS
Code. Punkty przerwania w skryptach
strony ją zatrzymują, ze zmiennymi, stosem wywołań, wyjściem konsoli, pracą krokową i
obliczaniem wyrażeń jak dla programu Node.js, a dzięki mapom źródeł punkt przerwania w
twoim źródle TypeScript lub frameworka też się zatrzymuje. Lista proponuje plik HTML w
edytorze (*Ta strona: …*), strony debugowane wcześniej oraz **Inna
strona…**, która pyta o URL, na przykład `localhost:5173` twojego serwera deweloperskiego.

**Debugowanie: Start / Kontynuuj** (`debug.start`) w pliku HTML serwuje jego folder tak jak
[podgląd na żywo](/docs/html-live-preview) i otwiera stronę w
przeglądarce. Plik HTML przyjmuje punkty przerwania w swoich wbudowanych skryptach.

**Debugowanie: Dołącz do przeglądarki…** (`debug.attachBrowser`, także w **Uruchom ▸ Uruchom
i dołącz**) albo **Debugowanie: Dołącz do uruchomionego programu…** w pliku HTML
dołącza do Chrome lub Edge uruchomionego z `--remote-debugging-port=9222`;
pyta o port. Gdy wybrano Firefox, dołącza do Firefoksa uruchomionego z
`-start-debugger-server 6000`, którego `about:config` pozwala na zdalne debugowanie
(`devtools.debugger.remote-enabled` i `devtools.chrome.enabled` włączone,
`devtools.debugger.prompt-connection` wyłączone). Konfiguracja `chrome`, `msedge` lub `firefox`
w [launch.json](/docs/debugging-sessions#launchjson-configurations)
uruchamia lub dołącza tak jak w VS Code.

Przeglądarka działa z własnym profilem Editory, zachowywanym między sesjami, więc
strona, na której się zalogowałeś, pozostaje zalogowana, a twój codzienny profil pozostaje nietknięty.
Zatrzymaj zamyka przeglądarkę. **Debuguj strony WWW w** na karcie JavaScript w
**Ustawienia → Debugowanie** wybiera przeglądarkę; **Automatycznie** bierze przeglądarkę
podglądu HTML, gdy jest to przeglądarka Chromium, a w przeciwnym razie pierwszą zainstalowaną z Chrome, Edge,
Chromium, Brave i Vivaldi, a Firefox, gdy jest jedyną.
Gdy wybranej przeglądarki nie znaleziono, używana jest inna, a pasek
stanu o tym mówi. Safari nie da się w ten sposób debugować.

**Firefox** potrzebuje swojego debugera, vscode-firefox-debug (adaptera rozszerzenia
*Debugger for Firefox* z VS Code), który działa na Node.js: karta **Firefox** w
**Ustawienia → Debugowanie** znajduje go tak, jak tam ustawiono, a w przeciwnym razie we własnej instalacji Editory,
a w przeciwnym razie w rozszerzeniu VS Code, a jej **Zainstaluj…** pobiera wersję 2.15.0.
Firefox też działa z własnym profilem Editory, zachowywanym między sesjami. Instrukcja
`debugger;` zatrzymuje się w Firefoksie tak jak w Chrome; jego punkty przerwania na wyjątkach
to *Wszystkie wyjątki*, *Wyjątki nieprzechwycone* i *Debugger
Statements*, ostatni domyślnie włączony.

Przeglądarka ma 30 sekund na uruchomienie; własny `timeout` konfiguracji launch.json
ustawia inny limit. Gdy debuger zrezygnuje z przeglądarki albo
przeglądarka zakończy działanie podczas uruchamiania, pasek stanu o tym mówi, a konsola debugowania
pokazuje własny błąd debugera.

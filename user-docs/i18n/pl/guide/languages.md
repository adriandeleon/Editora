---
title: Podświetlanie, uzupełnianie i pisownia
description: "Gramatyki TextMate, obsługiwane języki, autouzupełnianie i sprawdzanie pisowni."
source: 87eaca980508
---

## Podświetlanie składni

Podświetlanie korzysta z **gramatyk TextMate** przez tm4e. Gdy otwierasz plik,
Editora przypisuje jego rozszerzenie (a w przypadku `Dockerfile` jego nazwę) do dołączonej
gramatyki i dzieli dokument na tokeny wiersz po wierszu. Tokenizacja jest **stanowa**,
więc komentarze blokowe i heredoki podświetlają się poprawnie przez wiele wierszy, oraz
**przyrostowa**, więc edycja ponownie tokenizuje tylko od zmienionego wiersza, poza wątkiem
interfejsu. Kolory tokenów pochodzą z aktywnego motywu edytora.

Pliki bez dołączonej gramatyki pozostają bez stylu, zamiast zgadywać.

Długie wiersze są kolorowane tylko wtedy, gdy pozostaje to tanie. Wiersz o długości 2000 znaków
lub więcej, który dzieli się na ponad 400 tokenów albo nie kończy się w ciągu
pół sekundy, jakie przebieg podświetlania daje długim wierszom, jest pokazywany jako zwykły tekst,
z niekolorowanymi nawiasami. Długi komentarz, ciąg znaków lub akapit Markdown ma
niewiele tokenów, więc zachowuje kolory. Kolory semantyczne serwera języka nie są
rysowane w wierszach o długości 2000 znaków lub więcej, a wiersz dłuższy niż 20 000
znaków nigdy nie jest podświetlany. Pliki złożone głównie z długich wierszy otwierają się w
[Trybie podglądu](/docs/editing#read-only-and-view-mode).

### Obsługiwane języki

Editora dostarcza gramatykę dla każdego z poniższych:

| Grupa | Języki i typy plików |
| --- | --- |
| JVM | Java, Kotlin, Groovy (oraz pliki budowania Gradle), Scala (oraz budowanie sbt i Mill), Clojure (oraz EDN) |
| Systemowe | C, C++, C#, Go, Rust |
| Skryptowe | Python, Ruby, Elixir, PHP, Lua, Dart, JavaScript, TypeScript, JSX i TSX |
| Powłoki i budowanie | Bash i inne skrypty powłoki, PowerShell, pliki wsadowe DOS, Makefile, `justfile` |
| Web i dokumenty | HTML (oraz szablony HTML), CSS, Astro, XML i jego dialekty, Markdown, Typst |
| Dane i konfiguracja | JSON, JSON Lines, YAML, TOML, INI, Java `.properties`, CSV i TSV, `.env`, SQL, GraphQL, Protocol Buffers, Terraform i HCL, Dockerfile, pip `requirements.txt` |
| Diagramy i żądania | Mermaid, Markwhen, Graphviz DOT, PlantUML, pliki żądań `.http` |
| Pliki systemowe | jednostki systemd, pliki desktop, crontab, Caddyfile, `/etc/hosts`, `fstab`, konfiguracja SSH, konfiguracja Git, `.gitattributes`, `.gitignore` i inne pliki ignorowania, pliki kontrolne i changelogi Debiana, źródła APT, sieciowe `interfaces`, pliki dzienników, diffy i łatki |

Dwie z jego gramatyk działają tylko wewnątrz innych: jedna dla komentarzy Javadoc i jedna
dla HTML w pliku Markdown. JavaScript używa gramatyki TSX, więc JSX w pliku `.js` jest podświetlany.

XML obejmuje też swoje dialekty: DTD (`.dtd`, `.ent`, `.mod`), RELAX NG,
XSL-FO, Schematron, pliki projektów MSBuild i NuGet, `.resx`, XAML, XLIFF,
listy właściwości, KML, GPX, DITA i inne otwierają się jako XML (pełna lista jest na stronie
[XML](/docs/xml#language-server)). Deklaracje DTD (`<!ELEMENT>`, `<!ATTLIST>`,
`<!NOTATION>`, podobnie jak `<!ENTITY>`) są podświetlane w DOCTYPE i w pliku
DTD. Plik `go.mod` pozostaje zwykłym tekstem, a `.xhtml` to HTML. Plik `.mod`, `.sch`,
`.props`, `.targets` lub `.fo` jest XML tylko wtedy, gdy jego tekst zaczyna się od `<`,
więc moduł Modula-2 lub schemat KiCad otwiera się jako zwykły tekst.

Pliki **JSON Lines** (`.jsonl`, `.ndjson`, `.jsonlines`) zawierają jedną wartość JSON w każdym
wierszu. Każdy wiersz jest kolorowany jako JSON, a wiersz, który nie jest dokładnie jedną wartością JSON
(przecinek na końcu, dwa rekordy w jednym wierszu, rekord podzielony na dwa
wiersze), jest podkreślany z opisem błędu. JSON Lines jest w menu **Plik ▸ Nowy**, a
blok `jsonl` w Markdown też jest kolorowany. Podgląd opisuje strona
[Inteligentne podglądy plików](/docs/previews#structured-data-and-api-docs).

Pasek stanu i okno Problemy zapisują nazwę każdego języka tak, jak zwykle
się ją pisze: XML, JSON, YAML, HTML, CSS, SQL, TOML, C++, C#, GraphQL,
PowerShell oraz Zwykły tekst dla pliku bez języka.

Szablony HTML używają gramatyki HTML: pliki Jinja, Nunjucks, Twig, Liquid, Mustache,
ERB i EJS otwierają się jako **HTML Template**, a pliki `.hbs` / `.handlebars`
jako **Handlebars**, z edycją znaczników HTML, zwijaniem i Strukturą Editory.
Szablon nazwany od pliku, który renderuje (`nginx.conf.j2`, `config.yml.erb`),
otwiera się w języku tego pliku. Zobacz [HTML](/docs/html#opening-html-files).

Wiele z tych języków ma własną stronę, z serwerem języka,
uruchamianiem, testami i debugowaniem: [Java](/docs/java), [Kotlin](/docs/kotlin),
[Groovy](/docs/groovy), [Spring Boot](/docs/spring-boot), [Scala](/docs/scala), [Clojure](/docs/clojure),
[Python](/docs/python), [JavaScript & TypeScript](/docs/javascript-typescript),
[Go](/docs/go), [Rust](/docs/rust), [C & C++](/docs/c-cpp), [C#](/docs/csharp),
[Ruby](/docs/ruby), [PHP](/docs/php), [Elixir](/docs/elixir),
[Dart](/docs/dart), [Lua](/docs/lua), [Shell & Bash](/docs/shell),
[PowerShell](/docs/powershell), [HTML](/docs/html), [CSS & JSON](/docs/html-css-json),
[XML & pom.xml](/docs/xml), [Markdown](/docs/markdown) i
[Typst](/docs/typst). YAML, TOML, Dockerfile, SQL, Terraform i Astro też mają
serwer języka, opisany w sekcji
[Serwery bez własnej strony](/docs/lsp#servers-without-a-page-of-their-own).

Pliki Astro używają oficjalnej gramatyki TextMate Astro, łącznie z mieszanymi
obszarami frontmatter, HTML i CSS. Ta sama integracja języka dostarcza
symbole Struktury i może łączyć się z `astro-ls` w celu analizy kodu.

Zwijanie, składnia komentarzy i reguły automatycznego wcinania są ustawiane dla każdego języka obok
gramatyki. Wiele plików z kropką bez rozszerzenia i nazwanych plików konfiguracyjnych (np.
`.editorconfig`, `.gitignore` i inne pliki `.*ignore`) jest dopasowywanych po nazwie, więc
też dostają podświetlanie (oraz pasujący serwer języka, gdy jest włączony).

### Własne języki

Język, którego Editora nie dostarcza, można dodać za pomocą gramatyki TextMate, czyli
plików `.tmLanguage.json`, których używają VS Code, Sublime Text i shiki. Umieść gramatykę w
folderze `grammars` w [folderze konfiguracji](/docs/configuration#config-directory).
Gramatyka, która wymienia swoje rozszerzenia we własnym `fileTypes`, jest językiem od
razu: jej pliki się w nim otwierają i jest w selektorze języka na pasku stanu.

Aby zrobić więcej, uruchom **Języki: Edytuj własne języki**
(`languages.editUserLanguages`). Otwiera to `languages.json`, za pierwszym razem zapisany z
przykładem w komentarzach:

```jsonc
{
  "languages": [
    {
      "id": "zig",
      "name": "Zig",
      "grammar": "grammars/zig.tmLanguage.json",
      "extensions": ["zig", "zon"],
      "fileNames": [],
      "lineComment": "//",
      "blockComment": ["/*", "*/"],
      "indentation": "braces"
    },
    { "id": "groovy", "fileNames": ["Jenkinsfile"] }
  ]
}
```

- `id` jest pisany małymi literami. To język, który wskazuje
  [twój własny serwer języka](/docs/lsp#language-servers-of-your-own),
  i nie może być jednym z języków Editory.
- `extensions` i `fileNames` to pliki, które otwierają się w danym języku. Twoje wygrywają
  z tymi Editory, więc `"extensions": ["conf"]` w gramatyce nginx przenosi pliki `.conf`
  z INI do niej.
- `lineComment` i `blockComment` to to, co zapisuje **Przełącz komentarz**.
- `indentation` to `braces` (domyślnie: Enter wcina po `{`, a bloki
  zwijają się na swoich nawiasach klamrowych), `indent` (Enter zachowuje wcięcie wiersza, a
  wiersz zwija wiersze wcięte pod nim) lub `none`.
- Wpis bez `grammar` tylko dodaje nazwy do języka, który ją ma, Editory
  lub twojego: drugi wpis powyżej otwiera `Jenkinsfile` jako Groovy.

Ustawienia → LSP wymienia twoje języki, z przyciskiem **Edytuj…** do otwarcia `languages.json`.
Zapisanie `languages.json` lub gramatyki w folderze `grammars` w Editorze wczytuje
je ponownie, a otwarte pliki przyjmują nowy język; plik, którego język
wybrałeś na pasku stanu albo który wskazał shebang lub modeline, go zachowuje.
**Języki: Wczytaj ponownie własne
języki** (`languages.reloadUserLanguages`) robi to samo po edycji wykonanej
gdzie indziej. Wpis, którego Editora nie może użyć, jest podawany na pasku stanu wraz z
przyczyną. Gramatyka może osadzać własne gramatyki Editory według zakresu (`source.js`,
`text.html.basic`), ale nie może żadnej zastąpić: gramatyka, której `scopeName` jest
jednym z zakresów Editory, jest odrzucana.

[Wtyczka](/docs/plugins#languages-and-language-servers) też może dostarczyć język
w tej samej formie. Twoje wygrywają: twój język z identyfikatorem wtyczki
zastępuje język wtyczki, a rozszerzenie lub nazwa pliku, którą przypiszesz, jest twoja, podczas gdy
twój wpis bez `grammar` może dodawać nazwy do języka wtyczki. Ustawienia
→ LSP wymienia języki wtyczki razem z twoimi, każdy z nazwą wtyczki.

### Gdy nazwa pliku nic nie mówi

Plik, którego nazwa nie wskazuje języka (skrypt bez rozszerzenia lub plik `.txt`),
bierze go z własnych pierwszych wierszy:

- **Shebang** w pierwszym wierszu: `#!/bin/sh`, `#!/usr/bin/env bash`,
  `#!/usr/bin/env -S bash -e`, `#!/usr/bin/env -u NAME bash`, `#!/bin/busybox sh`,
  i to samo dla zsh, dash, ksh, mksh, ash i Bats, a także interpreterów Python (i
  PyPy), Node, Deno, Bun, Ruby, PHP, Lua, Groovy i PowerShell,
  oraz `kotlin`, `scala`, `scala-cli` (`#!/usr/bin/env -S scala-cli shebang`),
  `clojure`, `clj` i `bb` z Babashka. Przyrostek wersji lub kompilacji jest ignorowany
  (`python3.12`, wolnowątkowy `python3.14t` i `python3-dbg` to Python),
  a `ipython`, `graalpy`, `micropython` i `pythonw` to też Python.
  Program uruchamiający Pythona też się liczy: `#!/usr/bin/env -S uv run --script` (skrypt
  z zależnościami w treści), `pipx run` oraz `poetry`, `pdm`, `hatch`, `rye` lub
  `pipenv` uruchamiające `python`. Shebang `java` liczy się, gdy następuje po nim `--source N`
  (`#!/usr/bin/env -S java --source 25`).
- **Modeline**, gdy nie ma shebangu, który Editora zna: modeline vim w
  pierwszych lub ostatnich pięciu wierszach (`# vim: ft=sh`, `# vim: set filetype=bash :`) albo
  wiersz emacs w pierwszym wierszu lub w drugim po shebangu
  (`# -*- mode: sh -*-`, `# -*- sh -*-`).
- **Deklaracja XML**, gdy żadne z powyższych nie wskazuje języka: plik, który
  zaczyna się od `<?xml` (na przykład `AndroidManifest`), to XML. Plik `.txt` lub `.text`
  nigdy nie jest w ten sposób czytany jako XML.
- **Początek HTML**, gdy żadne z powyższych nie wskazuje języka: plik, który zaczyna się
  od `<!doctype html` lub znacznika `<html>`, wielkimi lub małymi literami, po ewentualnych pustych
  wierszach i komentarzach `<!-- -->`, to HTML (zapisana strona, wynik CGI). Plik `.txt`
  lub `.text` pozostaje zwykłym tekstem.

Shebang wpisany w nowym pliku lub pliku bez rozszerzenia przełącza język, gdy
przestaniesz pisać. Rozszerzenie lub nazwa, która wskazuje język, zawsze wygrywa z obydwoma.

Aby ustawić język samodzielnie, kliknij język na pasku stanu lub uruchom
**Bufor: Ustaw język…** (`buffer.setLanguage`). Wybór od razu obowiązuje
wszystko, co zależy od języka: podświetlanie, składnię komentarzy,
pasek stanu, ikonę typu pliku na karcie, [serwer języka](/docs/lsp) oraz
Uruchom ▶ dla skryptów. Trwa, dopóki plik jest otwarty.

### Skrypty Java

Strona [Java](/docs/java) opisuje serwer języka Java, projekty i
debugowanie.

Plik Java bez nazwy `.java`, taki jak skrypt shebang `java --source 25`
bez rozszerzenia lub plik ustawiony na Java na pasku stanu, jest
obsługiwany przez [serwer języka Java](/docs/lsp), gdy jest skonfigurowany, tak jak plik `.java`:
uzupełnianie, dokumentacja po najechaniu, konspekt i błędy składni.
Uzupełnienie, które dodaje import, umieszcza go pod wierszem `#!`, więc skrypt
nadal się uruchamia. Serwer widzi skrypt osobno, poza jakimkolwiek projektem, więc
zgłasza błędy składni, ale nie błędy typów, jak dla każdego pliku `.java` spoza
projektu. Działa to dla skryptów na tym komputerze, a nie dla skryptu w
[zdalnym folderze](/docs/remote). Zobacz [Uruchamianie programów](/docs/run-debug), aby dowiedzieć się, jak go uruchomić
i debugować.

### Scala i Clojure

Strony [Scala](/docs/scala) i [Clojure](/docs/clojure) opisują ich
serwery języka, uruchamianie i debugowanie.

Pliki **Scala** to `.scala`, skrypty Scala CLI i Ammonite (`.sc`), budowanie sbt
(`.sbt`) i budowanie Mill (`.mill`). Opcjonalne nawiasy klamrowe Scali 3 są rozumiane:
Enter wcina po wierszu, który otwiera blok (`class Shelf:`, `def f =`,
`case x =>`, `if … then`, `for … do`, `match`, `else`), a taki blok zwija się
od pierwszego wiersza do końca swojego wcięcia, łącznie ze znacznikiem `end`, gdy
go ma. Kod Scala 2 w stylu z nawiasami klamrowymi zwija się na nawiasach, a literał `'symbol`
nie jest czytany jako początek ciągu znaków.

Pliki **Clojure** to `.clj`, ClojureScript `.cljs`, współdzielone `.cljc` (oraz
starsze `.cljx`), dane EDN (`.edn`, łącznie z `deps.edn` i `bb.edn`), skrypty Babashka
(`.bb`) i project.clj Leiningena.

- Przełączanie komentarzy używa `;;`.
- Enter i Tab wcinają tak, jak pisze się Clojure: argumenty wywołania wyrównują się
  pod jego pierwszym argumentem, ciało formy definicji lub wiązania (`defn`,
  `let`, `when`, `ns`, `with-…` i podobne) jest wcięte o dwie spacje, a
  elementy wektora lub mapy wyrównują się za nawiasem. Tab ustawia wiersz dokładnie na to
  wcięcie, cofając wiersz wcięty za głęboko.
- Każda forma obejmująca wiele wierszy się zwija. Nawiasy wewnątrz ciągów znaków, komentarzy,
  literałów znakowych (`\(`) i wyrażeń regularnych (`#"…"`) są pomijane.
- Wpisanie `'` lub grawisu wstawia tylko ten znak: to cytowanie
  Clojure, a nie ograniczniki ciągu znaków.
- Panel Struktura wymienia przestrzeń nazw oraz formy najwyższego poziomu `def`, `defn`,
  `defmacro`, `defmulti`, `deftest`, `defprotocol` i `defrecord`, z
  wektorem parametrów funkcji obok jej nazwy.

Oba języki mają fragmenty kodu, ikony plików, [Przejdź do symbolu](/docs/code-navigation)
bez serwera języka oraz pozycje w menu **Nowy ▸** drzewa Projekt:
**Scala** i **Clojure** w grupie Języki, **Scala CLI** i **Babashka** w grupie
Skrypty.

### Skrypty powłoki

Strona [Shell & Bash](/docs/shell) opisuje serwer Bash, ShellCheck,
uruchamianie i debugowanie skryptów.

Te pliki otwierają się jako skrypty powłoki (bash, zsh, ksh i POSIX sh dzielą jedną gramatykę):

- **Rozszerzenia:** `.sh`, `.bash`, `.zsh`, `.ksh`, `.mksh`, `.command`, `.bats`,
  `.ebuild`, `.eclass` oraz nazwy kończące się na `.bashrc`, `.zshrc` lub `.profile`.
- **Pliki startowe**, takie jak `.bashrc`, `.bash_profile`, `.bash_login`,
  `.bash_logout`, `.bash_aliases`, `.profile`, `.zshrc`, `.zshenv`, `.zprofile`,
  `.zlogin`, `.zlogout`, `.kshrc`, `.mkshrc`, `.xinitrc`, `.xprofile`,
  `.xsession`, `.bashrc.local` i `.zshrc.local`, a także `.envrc` z direnv.
- **Kopie systemowe:** `/etc/profile`, `/etc/bashrc`, `/etc/bash.bashrc`,
  `/etc/zshrc` i pliki w `/etc/zsh/`.
- **Inne nazwy:** wrappery budowania `mvnw` i `gradlew`, przepisy pakietów `PKGBUILD` i
  `APKBUILD` oraz skrypty bash-completion (wszystko w folderze
  `bash-completion/completions` lub `bash_completion.d`).
- Każdy plik z shebangiem lub modeline powłoki, jak wyżej, albo z wierszem
  `# shellcheck shell=bash` (lub `sh`, `dash`, `ksh`, `zsh`) w pierwszych
  20 wierszach, na przykład dołączany plik `.inc`.

Gramatyka powłoki to ta, której używa VS Code, z własnymi poprawkami Editory. Polecenia,
słowa kluczowe, zmienne, ciągi w cudzysłowach, tekst here-doc i komentarze są kolorowane;
gołe argumenty i opcje polecenia są zwykłym tekstem. Here-doki kończą się na swoim
ograniczniku w każdej formie (`<<EOF`, `<<-EOF`, `<<'EOF'`, `<<"EOF"`, `<<\EOF`),
`$(( … ))` jest kolorowane jako arytmetyka, prawa strona `[[ … =~ … ]]` jako
wyrażenie regularne, a `)`, który kończy wzorzec `case`, nie jest liczony przez
kolorowanie par nawiasów. Pliki zsh używają tej samej gramatyki, więc składnia tylko dla zsh,
taka jak `${(k)map}`, pozostaje zwykłym tekstem.

Pliki startowe zsh (`.zshrc`, `.zprofile`, `/etc/zsh/zshenv` i podobne) nie są
otwierane na serwerze języka Bash: nic w nich nie mówi, że to zsh, więc serwer
sprawdzałby je jako bash i zgłaszał poprawny kod zsh jako błędy. Skrypty `.zsh` zostają na
serwerze. Zobacz [Serwery języka](/docs/lsp), aby poznać serwer Bash, oraz
[Uruchamianie programów](/docs/run-debug), aby uruchamiać skrypty.

### Python

Strona [Python](/docs/python) opisuje Pyright, interpreter, uruchamianie i
debugowanie.

Pliki `.py`, `.pyw` i `.pyi` otwierają się jako Python, podobnie jak każdy plik z
shebangiem lub modeline Pythona (zobacz wyżej). Gramatyka obejmuje bieżący Python:
f-stringi z zagnieżdżonymi cudzysłowami i specyfikacjami formatu (`f"{when:%Y-%m-%d}"`), t-stringi
(`t"Hi {name}"`), instrukcje `match` i `case` (`match` użyty jako zwykła nazwa
lub wywołanie pozostaje nazwą), parametry typów (`def first[T](items: list[T])`,
`class Box[T]:`) oraz instrukcję aliasu `type`. Nazwa po `def` lub `class`
jest kolorowana jako deklaracja, łącznie z `__init__` i metodą nazwaną jak
funkcja wbudowana (`def open`), a dekoratory są czytane jako dekoratory, od `@property` do
dowolnego wyrażenia po `@` (`@buttons[0].clicked.connect`).
Przedrostki i przyrostki liczb (`0x`, `0b`, `3j`) są częścią liczby.

Niektóre pliki otwierają się jako Python pod inną nazwą. Dostają gramatykę Pythona,
komentarze `#`, wcięcia i zwijanie, ale bez Pyright i bez uruchamiania:

- **Starlark** (pliki budowania Bazel, Buck i Tilt): pliki `.bzl` i `.star`,
  `BUILD.bazel`, `WORKSPACE.bazel`, `MODULE.bazel`, `Tiltfile` oraz `BUILD`
  i `WORKSPACE` pisane wielkimi literami (`build` małymi literami zostaje dla
  powłoki).
- **Cython:** pliki `.pyx`, `.pxd` i `.pxi`.

Skrypty budowania SCons (`SConstruct`, `SConscript`) oraz plik startowy Pythona
(`.pythonrc`, `.pythonstartup`) otwierają się jako sam Python.

Bez [serwera języka](/docs/lsp) pliki Python nadal zwijają się według wcięć
i mają przypięte przewijanie (zobacz [Edycja](/docs/editing#python)), okno narzędzi
Struktura wymienia klasy, funkcje i metody zagnieżdżone według wcięć, a
[Przejdź do symbolu w projekcie](/docs/code-navigation#go-to-symbol-in-project) znajduje
je w całym projekcie. Struktura wymienia też nazwy, które przypisuje moduł lub ciało klasy:
nazwę wielkimi literami jako stałą, inne nazwy modułu jako zmienne, a
nazwy z ciała klasy jako pola. Nazwy przypisane wewnątrz funkcji lub bloku są
pomijane. Wiersz def ma mały znacznik rodzaju definicji, z serwerem
lub bez niego: `async`, `property`, `classmethod`, `staticmethod`,
`abstract`, `setter`, `deleter` lub `overload`, odczytany ze słowa kluczowego `async` i
dekoratorów nad nim.

Pozostałe pliki projektu Python też otwierają się z formatem:

- **Wymagania pip:** `requirements.txt` i jego warianty
  (`requirements-dev.txt`, `dev-requirements.txt`, `requirements.in`,
  `constraints.txt`, pliki kończące się na `.pip` oraz każdy plik `.txt` lub `.in` w
  folderze `requirements`). Nazwy pakietów, dodatki (extras), specyfikatory wersji,
  znaczniki środowiska, opcje `-r`, `-c` i `-e` oraz adresy URL są kolorowane,
  Przełącz komentarz używa `#`, a pisownia jest sprawdzana tylko w komentarzach.
- **TOML:** `Pipfile`, `poetry.lock`, `uv.lock` i `pdm.lock`.
- **JSON:** `Pipfile.lock` i notatniki Jupyter (`.ipynb`). Notatnik otwiera się jako
  swój tekst JSON, a jego podgląd pokazuje komórki i wyniki; zobacz
  [Notatniki Jupyter](/docs/previews#jupyter-notebooks).

### JavaScript i TypeScript

Strona [JavaScript & TypeScript](/docs/javascript-typescript) opisuje
serwer TypeScript, uruchamianie, testy i debugowanie.

Pliki `.js`, `.mjs` i `.cjs` otwierają się jako JavaScript, `.jsx` jako JSX, `.ts`,
`.mts` i `.cts` jako TypeScript, a `.tsx` jako TSX. JavaScript, JSX i TSX
dzielą jedną gramatykę, więc znaczniki JSX są kolorowane także w zwykłym pliku `.js`. Pliki obszaru roboczego
VS Code (`.code-workspace`) i tekstowy plik blokady Bun (`bun.lock`) otwierają się
jako JSON.

Bez [serwera języka](/docs/lsp):

- **Zwijanie.** Nawiasy klamrowe zwijają się w każdym pliku JavaScript i TypeScript. W
  plikach JavaScript, JSX i TSX zwijają się też nawiasy okrągłe obejmujące wiele wierszy (blok
  `return (` … `);` lub zawinięte wywołanie), podobnie jak każdy element JSX
  zapisany w kilku wierszach, od znacznika otwierającego do znacznika zamykającego na tym
  samym wcięciu.
- **Struktura.** Okno Struktura wymienia funkcje, klasy i metody oraz
  stałe najwyższego poziomu, których wartość obejmuje wiele wierszy, takie jak `const routes = { … }`.
  Przypisanie takie jak `module.exports.formatBytes = …` jest wymieniane pod swoją nazwą.
- **Przejdź do definicji** rozwiązuje nazwę według zakresu.
  Parametr, lokalne `const`, `let` lub `var` (także destrukturyzowane) lub
  wiązanie `catch` prowadzi do swojej deklaracji w otaczającym zakresie, a
  zaimportowana nazwa prowadzi do swojego wiersza `import`. Tylko nazwa, której nie deklaruje żaden otaczający zakres,
  wraca do deklaracji najwyższego poziomu w pliku i do
  [indeksu symboli](/docs/code-navigation#go-to-definition-without-a-language-server).
- **Powiązany plik** łączy źródło TypeScript z JavaScriptem skompilowanym z
  niego i jego plikiem deklaracji: `util.ts`, `util.js` i `util.d.ts` (oraz
  rodziny `.mts` / `.mjs` / `.d.mts` i `.cts` / `.cjs` / `.d.cts`). Plik `.tsx`
  łączy się z plikiem `.jsx` o tej samej nazwie. Zobacz
  [Przejdź do powiązanego pliku](/docs/code-navigation#go-to-related-file).
- **Edycja.** Przełącz komentarz zapisuje `{/* … */}` w znacznikach JSX, a Enter po
  znaczniku otwierającym wcina o jeden poziom (zobacz
  [Edycja](/docs/editing#auto-indent)). Nowy plik jest wcinany 2 spacjami.
- **Sprawdzanie pisowni** czyta tekst między znacznikami JSX, a także komentarze i
  ciągi znaków.

## Autouzupełnianie

Uzupełnienia pojawiają się w trakcie pisania, z opóźnieniem (debounce) i poza ścieżką krytyczną. Uzupełnianie
składowych Javy uruchamia się od razu po `.`, a uzupełnianie identyfikatorów zaczyna się
po krótkiej przerwie. Pozostałe uzupełnianie słów nie uruchamia się przy przedrostku krótszym niż
dwa znaki.

- **Bufory kodu** dostają okienko, które scala źródła i je szereguje: wyniki serwera
  języka (gdy [LSP](/docs/lsp) jest włączony), potem fragmenty kodu.
  Naciśnij **Enter** lub **Tab**, aby przyjąć. Wymieniany jest każdy element wysłany przez serwer
  (`os.` w Pythonie wymienia wszystkie składowe modułu). Gdy wolny serwer
  wciąż odpowiada, okienko po chwili pokazuje wiersz, który go podaje, taki jak **Oczekiwanie na
  Pyright…**. Kompletne listy wyników są filtrowane lokalnie, a
  nieaktualne żądania do serwera są anulowane, gdy piszesz dalej. Przyjęcie fragmentu kodu
  rozpoczyna sesję punktów tabulacji; przyjęcie elementu Java LSP może bezpiecznie dodać jego import
  po dalszym pisaniu, zgrupowany z uzupełnieniem jako jedna akcja cofania/ponawiania.
- **Bufory prozy** (zwykły tekst i Markdown) dostają w tekście **tekst-widmo**, wyciszone
  zakończenie, które przyjmujesz klawiszem **Tab**.

Wywołaj ręcznie przez `C-M-i` lub `M-/`. Uzupełnianie uruchamia się też na znakach wyzwalających
ogłoszonych przez serwer języka, więc `<` w HTML lub `:` w CSS otwiera
okienko. W okienku **Up** / **Down** oraz `C-n` / `C-p` przesuwają zaznaczenie, a
**Esc** lub `C-g` je zamyka.

Okienko kodu jest w stylu IntelliJ: ikony dla każdego rodzaju (klasa, metoda, słowo kluczowe,
fragment kodu i tak dalej), wyróżnione dopasowane znaki, przekreślone przestarzałe
elementy i **okienko dokumentacji** obok listy. Okienko dokumentacji pokazuje się
automatycznie i przełącza się przez `C-q` (*Edycja: Przełącz dokumentację uzupełniania*).
Poszerza się, aby zmieścić długą sygnaturę, i zwęża obok listy, gdy na ekranie
jest ciasno.

Przełączniki są w **Ustawienia → Uzupełnianie kodu**: główny przełącznik oraz przełączniki dla poszczególnych źródeł
dla słów (proza), fragmentów kodu i słów kluczowych Mermaid. Odpowiedniki w palecie to
`view.toggleAutocomplete` i warianty dla poszczególnych źródeł.

## Sprawdzanie pisowni

Błędnie zapisane słowa dostają czerwone faliste podkreślenie. Kliknij prawym przyciskiem, aby zobaczyć **podpowiedzi** (wybierz
jedną, aby zastąpić słowo), **Dodaj do słownika** lub **Ignoruj w tej sesji**. **Ignoruj w tej sesji** przestaje oznaczać
słowo we wszystkich otwartych plikach do zamknięcia Editory; **Dodaj do słownika** zachowuje
je na stałe.

![Plik Java, w którego komentarzach i ciągu znaków błędnie zapisane słowa są podkreślone na czerwono, a identyfikatory i słowa kluczowe pozostają nietknięte](/screenshots/docs/spell-check.png "W kodzie sprawdzanie pisowni czyta komentarze i ciągi znaków, a nie identyfikatory.")

To, co jest sprawdzane, zależy od typu pliku:

- **Zwykły tekst i Markdown** są sprawdzane w całości, z wyjątkiem kodu w tekście i
  adresów linków; w Markdown pomijane są też bloki kodu, front matter, definicje
  linków, znaczniki HTML i dyrektywy lintera, a tekst linków
  i tekst alternatywny obrazów są sprawdzane.
- W **HTML** (i szablonach HTML) sprawdzany jest tekst, który czytają odwiedzający, a także
  komentarze i wartości `alt`, `title`, `placeholder`, `aria-label` i
  `aria-description`. Znaczniki, inne atrybuty i zawartość
  `<script>`, `<style>`, `<pre>`, `<code>`, `<kbd>`, `<samp>` i `<var>` są
  pomijane; reszta wiersza, który zawiera wbudowany `<script>`, jest nadal
  sprawdzana. Wyrażenia i znaczniki szablonów (`{{ }}`, `{% %}`, `<% %>`) są też
  pomijane, także w wartościach `title` i `alt`, podobnie jak nazwy znaczników
  wspomniane w komentarzach. Zobacz [HTML](/docs/html#spell-checking).
- W **Typst** sprawdzany jest tekst dokumentu oraz komentarze. Matematyka Typst i
  wiersze zaczynające się od instrukcji `#` są pomijane.
- W **kodzie źródłowym** sprawdzane są tylko komentarze i literały ciągów znaków, więc identyfikatory
  nie są oznaczane. W skryptach powłoki gołe argumenty i opcje polecenia
  (`pipefail`, nazwy pakietów, `-xzf`) nie są sprawdzane; ciągi w cudzysłowach, tekst here-doc
  i komentarze są. W Pythonie pierwsze słowo ciągu z przedrostkiem
  (`f"…"`, `rb'…'`) jest sprawdzane jak reszta, bez przedrostka, a w pliku wymagań
  pip sprawdzane są tylko komentarze. W JavaScripcie, JSX i TSX
  sprawdzany jest też tekst między znacznikami JSX.
- **Formaty danych i konfiguracji** są domyślnie wyłączone: JSON, JSON Lines, YAML, TOML, XML,
  CSV, INI, properties, `.env`, konfiguracja Git i SSH, pliki konfiguracji
  systemu, dzienniki i diffy.

**Ustawienia → Sprawdzanie pisowni → Typy plików** ma pole wyboru dla każdego typu pliku, a **Sprawdzanie
pisowni: Przełącz dla tego typu pliku** (`spell.toggleForLanguage`) przełącza typ aktywnego
pliku. `view.toggleSpellCheck` włącza lub wyłącza sprawdzanie wszędzie.

### Polecenia sprawdzania pisowni

Wszystko z menu kontekstowego jest też poleceniem, więc możesz przejść przez
plik z klawiatury.

| Akcja | Polecenie | Klawisz Emacs |
| --- | --- | --- |
| Następny błąd pisowni | `spell.nextMisspelling` | (paleta) |
| Poprzedni błąd pisowni | `spell.previousMisspelling` | (paleta) |
| Popraw słowo przy kursorze | `spell.correctWord` | `M-S-4` (`M-$`) |
| Dodaj słowo przy kursorze do słownika | `spell.addWord` | (paleta) |
| Ignoruj słowo przy kursorze | `spell.ignoreWord` | (paleta) |
| Ustaw słownik pliku | `spell.setLanguage` | (paleta) |
| Wczytaj ponownie słownik osobisty | `spell.reloadDictionary` | (paleta) |

**Popraw słowo przy kursorze** otwiera listę podpowiedzi do filtrowania i wyboru.
Pozostałe mapy klawiszy przypisują klawisze nawigacji: w **CUA** `F7` i `Shift+F7` przechodzą do
następnego i poprzedniego błędu pisowni; w **Sublime Text** `F6` przełącza sprawdzanie pisowni,
a `Ctrl+F6` / `Ctrl+Shift+F6` przechodzą do następnego i poprzedniego błędu pisowni.

### Słowniki

Sprawdzanie pisowni używa napisanego w czystej Javie silnika **Hunspell** z Apache Lucene, bez natywnych
zależności. Angielski (USA i Wielka Brytania), hiszpański (Hiszpania i Meksyk) oraz francuski są dostarczane
z aplikacją. Domyślny słownik ustawia się w **Ustawienia → Sprawdzanie pisowni**. Pasek
stanu pokazuje słownik, którym sprawdzany jest aktywny plik; kliknij go lub uruchom
**Sprawdzanie pisowni: Ustaw język…**, aby nadać plikowi inny. Okno wyboru wymienia
języki z nazwy, oznacza bieżący i ma pozycję, która przywraca
plikowi słownik domyślny.

Dodane słowa trafiają do `dictionary.txt` w twoim folderze konfiguracji. **Ustawienia → Sprawdzanie
pisowni** ma edytor tej listy (`spell.manageDictionary`) i przełącznik, który
wyłącza słownik osobisty. Po edycji `dictionary.txt` poza
Ustawieniami uruchom **Sprawdzanie pisowni: Wczytaj ponownie słownik osobisty**.

Dołączony **słownik terminów technicznych** (`config`, `async`, `middleware`,
`kubernetes` i podobne, a także popularne słowa Pythona, takie jak `kwargs`,
`asyncio`, `argparse` i `noqa`) sprawia, że słowa związane z kodem nie są oznaczane
w żadnym języku; przełącz go w Ustawieniach lub przez `view.toggleTechnicalDictionary`.
Jego ponad 2000 terminów obejmuje Git (`worktree`, `unstaged`, `rebasing`), słowa z edytorów i
interfejsów (`submenu`, `breakpoint`, `monospace`), narzędzia powłoki (`ripgrep`, `fzf`),
Unix i C (`inode`, `glibc`, `malloc`), kryptografię, czcionki i grafikę
(`harfbuzz`, `grayscale`), zestaw narzędzi Javy (`jlink`, `jpackage`), nazwy związane z serwerami
języka, webem, devops i AI, formy z końcówkami -ed i -ing wymienionych słów
(`deserialized`, `symlinking`) oraz pisownię brytyjską (`tokenised`). Pomija
krótkie słowa, które mogłaby utworzyć literówka, takie jak „nat” zamiast „not” lub „elt” zamiast „let”.

Forma dzierżawcza słowa jest akceptowana, gdy akceptowane jest samo słowo: „someone else's” i
„another's” przechodzą, bo słownik zna „else” i „another”. Słowo w
twoim słowniku osobistym lub w słowniku technicznym akceptuje też swoją liczbę mnogą
(`configs`, `regexes`), więc wpisuj tylko formę podstawową.

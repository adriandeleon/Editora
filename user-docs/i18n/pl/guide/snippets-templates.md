---
title: Fragmenty kodu i szablony
description: "Rozwijaj szablonowy kod fragmentami z punktami tabulacji i twórz nowe pliki z szablonów."
source: 8aca0b1f1e29
---

Editora ma dwa powiązane sposoby, by nie przepisywać w kółko tego samego kodu:
**fragmenty kodu** do rozwijania w miejscu i **szablony plików** do całych nowych
plików. Obie rzeczy mają różną składnię: treść fragmentu używa składni punktów
tabulacji z VS Code / TextMate, a treść szablonu to plik z nazwanymi symbolami
zastępczymi `${variable}`.

## Fragmenty kodu

Wpisz wyzwalacz i naciśnij **Tab** albo wybierz fragment z listy **Fragment kodu: Wstaw…**
(`C-c i`). Po rozwinięciu:

- Symbole zastępcze są wstępnie zaznaczone, więc możesz je po prostu nadpisać.
- **Tab** / **Shift-Tab** przechodzą między polami, a odbicia (mirrors) aktualizują się na bieżąco.
- Pole wyboru pokazuje listę rozwijaną.
- `$0` to miejsce, w którym kursor ląduje na koniec.
- Każde pole ma obramowanie, odbicia są podkreślone, a końcowa pozycja kursora
  jest oznaczona. Pasek stanu pokazuje, gdzie jesteś, na przykład **Fragment kodu 2/3**.
- **Esc**, kliknięcie tego segmentu paska stanu albo **Fragment kodu: Opuść punkty tabulacji**
  (`snippets.endSession`) opuszcza pola i zachowuje tekst. To samo robi przesunięcie kursora
  poza pola, więc Tab znów wcina.

Treści używają standardowej składni: `$1`, `${1:default}`, odbicia (powtórzony
numer), wybory `${1|a,b|}` oraz [zmienne](#snippet-variables). Fragmenty kodu są
dostarczane dla 35 języków oraz jako zestaw globalny, który działa w każdym pliku.
Zestaw TypeScript działa też w plikach JSX i TSX.

![Selektor Wstaw fragment kodu nad plikiem Java: każdy wyzwalacz (main, psvm, cmain, class, interface, record, enum, sealed, package, import, ctor, method) z opisem i podglądem treści](/screenshots/docs/snippet-picker.png "Fragment kodu: Wstaw… wyświetla fragmenty dla języka pliku, każdy z wyzwalaczem i podglądem.")

### Rozwijanie klawiszem Tab

Wyzwalacz może być słowem (`fori`), tokenem ze znakami interpunkcyjnymi (`#include`) albo
maksymalnie trzema słowami (`else if`). Tab nie rozwija wyzwalacza wewnątrz komentarza ani
ciągu znaków, ani w pliku CSV/TSV; tam wcina jak zwykle. Nazwa wpisana tuż
po `.` jest składową, a nie wyzwalaczem, więc Tab po `self.property`,
`re.match` czy `os.s` nigdy nie rozwija fragmentu, w żadnym języku.

W Markdown i zwykłym tekście, gdzie wyzwalacze takie jak `code`, `link`, `bold` czy
`note` są też zwykłymi słowami, Tab uważa, by nie rozwinąć żadnego w środku
zdania:

- Fragment, który tworzy własny blok (nagłówek, cytat lub alert, listę,
  tabelę, blok ogrodzony albo cokolwiek z kilku wierszy), rozwija się tylko wtedy,
  gdy jego wyzwalacz zaczyna wiersz, po ewentualnym wcięciu lub znacznikach cytatu `>`.
- Wyzwalacz złożony wyłącznie z liter rozwija się tylko wtedy, gdy stoi sam w wierszu.
  Wyzwalacz z cyframi lub interpunkcją (`h2`, `;sig`) albo przyklejony do
  poprzedzającego znaku (`(code`) rozwija się wszędzie.

Okno uzupełniania nadal proponuje fragment w środku zdania, więc możesz go
tam wybrać.

Wyzwalacz wpisany w całości ma pierwszeństwo przed innymi uzupełnieniami. W Markdown i
zwykłym tekście nie jest nad nim pokazywana żadna podpowiedź ze słownika ani wbudowana podpowiedź AI, więc Tab
rozwija fragment. Z serwerem języka fragment wyzwalacza jest pierwszym
i podświetlonym wierszem listy uzupełnień, więc Tab lub Enter go wybiera.

Wbudowane fragmenty `date` i `time` są zwykłymi słowami, więc sam Tab ich
nie rusza. Są proponowane w oknie uzupełniania i na liście **Fragment kodu: Wstaw…**,
a w Markdown i zwykłym tekście jako wbudowana podpowiedź na końcu
wiersza (`date → Current date (YYYY-MM-DD)`), którą Tab akceptuje.

### Fragmenty dla powłoki

Wbudowane fragmenty dla powłoki dopasowują się do skryptu, w którym się rozwijają. W skrypcie, którego
wiersz `#!` wskazuje powłokę POSIX bez bashowego `[[ ]]` (`sh`, `dash`, `ash` lub
`posh`), `if`, `elif`, `while` i `until` zapisują warunek jako `[ condition ]`
zamiast `[[ condition ]]`. Skrypt bez wiersza `#!` jest traktowany jako bash.

Wyzwalacze to między innymi `if`, `elif` (także `elseif`), `else`, `for_in`, `for_i`,
`while`, `until`, `case`, `function`, `arith` (także `expr`, dla `$(( … ))`),
`echo`, `read` i `break`. Fragment `case` stawia każde `;;` na poziomie
treści swojej pozycji, tak jak edytor wcina takie, które wpisujesz ręcznie.

Kilka z tych wyzwalaczy to także słowa kluczowe powłoki. Dlatego w skrypcie powłoki
**Enter** na wierszu uzupełnienia, który tylko powtarza właśnie wpisane słowo, zamyka
okno i zaczyna nowy wiersz: wpisanie `else`, chwila przerwy i Enter
dają nowy wiersz, a nie fragment `else`. **Tab** nadal go rozwija, a Enter
nadal wybiera dłuższy wiersz, taki jak `elseif`.

**Ustawienia → Fragmenty kodu → Rozwijaj fragmenty klawiszem Tab** (domyślnie włączone, także **Widok:
Przełącz rozwijanie fragmentów klawiszem Tab**, `view.toggleSnippetTabExpansion`) całkowicie wyłącza
rozwijanie klawiszem Tab. Fragmenty pochodzą wtedy tylko z okna uzupełniania i
z **Fragment kodu: Wstaw…**.

### Fragmenty dla Pythona

Wbudowane fragmenty dla Pythona obejmują typowe instrukcje: `def` i `defs` (metoda
z `self`), `deft` i `defst` (z typem zwracanym), `class`, `classd`
(z klasą bazową) i `classi` (z docstringiem i `__init__`), `if`,
`elif`, `else`, `ifelse`, `ifmain` (strażnik `if __name__ == "__main__":`),
`for`, `forr` (po `range`), `while`, `with`, `try`, `trya`, `tryf` i
`tryef` (z blokami `else` i `finally`), `except`, `exceptas`, `match`,
`case`, `casew` (symbol wieloznaczny `case _:`), `lambda`, `property`, `import` i
`fromim`. Treści `except` ponownie zgłaszają wyjątek gołym `raise`, co zachowuje
oryginalny ślad stosu. `#env` zapisuje wiersz `#!/usr/bin/env python3`, a `#cell`
i `#mark` zapisują znaczniki komórek `# %%`.

Kilka zapisuje fragment wiersza: `self` zapisuje `self.`, `dunder` nazwę w stylu
`__init__` z zaznaczoną nazwą, `doc` docstring, którego zamykające
cudzysłowy są w następnym wierszu, a `##` jednowierszowy, `#ignore` zaś komentarz `# pyright: ignore[]`
z kursorem w nawiasach. Żaden wyzwalacz Pythona nie jest pojedynczym znakiem, więc
Tab po samotnym `s` lub `#` wcina.

Kilka z nich nosi nazwę słowa kluczowego (`try`, `if`, `for`). Gdy
okno pokazuje fragment, który tylko powtarza wpisane słowo, Enter kończy wiersz
jak zwykle; naciśnij Tab, aby rozwinąć fragment.

### Fragmenty dla Javy

Wbudowane fragmenty dla Javy obejmują:

- **Deklaracje:** `class`, `interface`, `record` i `enum` nazwane od
  pliku, `sealed` (interfejs sealed z dwiema implementacjami jako rekordy),
  `package` (pakiet folderu pod `src/main/java` lub
  `src/test/java`), `import`, `ctor` (konstruktor klasy z pliku),
  `main` (także `psvm`) i `cmain` (metoda `void main()` kompaktowego pliku
  źródłowego).
- **Metody i pola:** `method`, `static_method` i `field` (każdy z
  wyborem modyfikatora dostępu), `private_method`, `public_method`,
  `protected_method`, `private_static_method`, `public_static_method`,
  `private_field`, `protected_field`, `public_field`, `const` (także `psf`,
  stała `static final`) i `new`.
- **Wyjście i logowanie:** `sysout` (także `sout`), `soutv` (wartość z jej
  nazwą), `souf` (także `printf`), `syserr` (także `serr`), `ioprintln` (także
  `iop`) i `ioreadln` dla klasy IO z JDK 25, `logger` (pole `System.Logger`,
  bez zależności) i `slf4j` (pole loggera SLF4J z jego
  importami).
- **Instrukcje:** `if`, `ifelse`, `ifnull` (także `ifn`), `ifnotnull` (także
  `inn`), `instanceof` (także `inst`, ze zmienną wzorca), `switch` (z
  przypadkami strzałkowymi), `switchexpr` (także `sw`), `fori`, `forr` (odliczanie w dół),
  `foreach` (także `iter`), `formap` (po wpisach mapy), `while`,
  `dowhile`, `try_catch`, `try_finally`, `try_resources` (także `twr`), `throw`
  (także `thr`) i `synchronized`.
- **Wyrażenia i wątki:** `lambda`, `stream` (potok filter, map i toList),
  `textblock` (także `tb`), `vthread` (uruchamia wątek wirtualny) i
  `vexecutor` (executor z wątkiem wirtualnym na zadanie, zamykany po zakończeniu).
- **JUnit 5:** `test`, `ptest` (test sparametryzowany), `beforeeach`,
  `aftereach` i `assertthrows`.

**Otaczanie.** Zaznacz całe wiersze i wybierz `if`, `ifelse`, `ifnull`,
`ifnotnull`, `fori`, `forr`, `foreach`, `while`, `dowhile`, `try_catch`,
`try_finally`, `try_resources` lub `synchronized`, a wiersze staną się
treścią bloku, z wcięciem dopasowanym na nowo. **Kod ▸ Otocz fragmentem…**
(`snippets.surround`; Ctrl+Alt+T, ⌥⌘T w macOS, w mapie klawiszy IntelliJ) wyświetla
tylko fragmenty, które otaczają zaznaczenie; bez zaznaczenia otacza
bieżący wiersz, a zaznaczenie obejmujące kilka wierszy otacza całe wiersze, których
dotyka. Esc przywraca kursor i zaznaczenie, które były wcześniej. **Fragment kodu: Wstaw…**
(Ctrl+J, ⌘J w macOS, w mapie klawiszy IntelliJ) proponuje te same fragmenty wśród wszystkich
pozostałych, a bez zaznaczenia rozwijają się one jak zwykle. Każdy fragment, który
używa `$TM_SELECTED_TEXT`, otacza zaznaczenie w ten sam sposób: wielowierszowa wartość
zmiennej przejmuje wcięcie wiersza, w którym stoi.

Serwer języka Java proponuje własne szablony pod niektórymi z tych samych
nazw (`sysout`, `fori`, `try_catch` i inne). Szablon serwera nazwany tak jak
jeden z twoich fragmentów, wbudowany lub własny, jest pomijany na liście uzupełnień,
więc okno pokazuje jeden wiersz dla wyzwalacza: fragment, który rozwija Tab.

### Fragmenty dla HTML

Fragmenty dla HTML obejmują elementy po nazwie (`div`, `ul`, `table`, `form`,
`video` i pozostałe) oraz `div.`, `div#` i `div.#` (i to samo dla `p`,
`ul` i `ol`) dla elementu z klasą, identyfikatorem lub jednym i drugim.

- `!` i `html5` wstawiają całą stronę. Pierwsze pole to wartość `lang`
  (`en`), a kursor kończy w `<body>`. `html5` dołącza też arkusz stylów.
- `doctype` wstawia `<!DOCTYPE html>`, a `link` łącze do arkusza stylów
  (`<link rel="stylesheet" href="">`).
- Przestarzałe elementy (`big`, `command`, `keygen`, `menuitem`) nie są proponowane.

Na stronie HTML proponowane fragmenty zależą od miejsca, w którym piszesz: fragmenty CSS
wewnątrz `<style>`, fragmenty JavaScript wewnątrz `<script>` i żadne
wewnątrz znacznika, więc `col` w arkuszu stylów proponuje `color`, a nie `<col>`.
Miejsce jest ustalane wstecz aż do znacznika otwierającego `<script>` lub `<style>`, do
100 000 znaków wstecz, więc długi skrypt osadzony też się liczy. Szablony HTML
(Jinja, Twig, ERB…) i pliki Handlebars dostają fragmenty HTML. Gdzie żaden
fragment nie pasuje, Tab rozwija [skrót Emmet](/docs/html#emmet).

### Fragmenty dla XML

25 fragmentów dla XML obejmuje:

- **Znaczniki:** `?xml` (deklaracja XML), `tag` (element, którego nazwa jest
  odbijana w znaczniku zamykającym), `tagc` (samozamykający), `taga` (z jednym atrybutem),
  `tagb` (zawartość we własnych wciętych wierszach), `attr`, `comment`, `cdata` i
  `pi` (instrukcja przetwarzania).
- **Wiązanie gramatyki:** `xsi` (XSD bez docelowej przestrzeni nazw), `xsins` (XSD
  z docelową przestrzenią nazw), `xml-model` (RELAX NG lub inny schemat) i
  `doctype` (zewnętrzny DTD).
- **XSD:** `xsschema`, `xselement`, `xscomplex` (element z typem złożonym
  i sekwencją), `xsattribute` i `xssimple` (typ prosty ograniczony do
  wyliczenia).
- **XSLT:** `xslstylesheet`, `xsltemplate`, `xslvalue`, `xslforeach`, `xslif`,
  `xslchoose` i `xslapply`.

`tag`, `taga`, `tagb`, `comment`, `cdata`, `xscomplex`, `xsltemplate`,
`xslforeach`, `xslif` i `xslchoose` otaczają zaznaczenie, więc **Otocz za pomocą**
działa w XML: zaznacz kilka wierszy i otocz je elementem, komentarzem, CDATA lub
blokiem XSLT.

### Fragmenty dla pom Mavena

Plik `pom.xml` (lub dowolny plik, który
[ma podgląd jako pom](/docs/previews#maven-poms)) dostaje własne fragmenty oprócz
fragmentów XML: `dep` (zależność z grupą, artefaktem i wersją), `depm`
(zależność bez wersji, zarządzana przez rodzica lub BOM), `dept`
(zależność o zakresie testowym), `bom` (import BOM dla `<dependencyManagement>`),
`plugin` (wtyczka z blokiem `<configuration>`), `exec` (`<execution>`
wiążący cel z fazą), `profile` (profil aktywowany właściwością),
`prop` (wpis `<properties>`, którego nazwa jest odbijana w znaczniku zamykającym),
`module` i `repo`. Znajdują się w `maven-pom.json`, więc twoje własne trafiają do
`snippets/maven-pom.json`.

### Zmienne fragmentów

Zmienną zapisuje się jako `$NAME` lub `${NAME}`, a `${NAME:default}` podaje
wartość na wypadek, gdy jest pusta. Zmienna `$name`, której Editora nie zna, zostaje w tekście
tak, jak ją wpisano.

| Zmienne | Wartość |
| --- | --- |
| `TM_FILENAME`, `TM_FILENAME_BASE`, `TM_DIRECTORY`, `TM_FILEPATH` | Nazwa pliku, nazwa bez rozszerzenia, folder i pełna ścieżka |
| `RELATIVE_FILEPATH` | Ścieżka pliku względem projektu |
| `WORKSPACE_NAME`, `WORKSPACE_FOLDER` | Nazwa i folder projektu otwartego w oknie fragmentu (puste bez projektu oraz w buforze bez nazwy) |
| `TM_SELECTED_TEXT`, `SELECTION` | Zaznaczenie w chwili wstawienia fragmentu |
| `TM_CURRENT_LINE`, `TM_CURRENT_WORD` | Wiersz i słowo przy kursorze |
| `TM_LINE_INDEX`, `TM_LINE_NUMBER` | Wiersz kursora, liczony od 0 i od 1 |
| `CLIPBOARD` | Tekst ze schowka |
| `CURRENT_YEAR`, `CURRENT_YEAR_SHORT`, `CURRENT_MONTH`, `CURRENT_MONTH_NAME`, `CURRENT_MONTH_NAME_SHORT`, `CURRENT_DATE`, `CURRENT_DAY_NAME`, `CURRENT_DAY_NAME_SHORT` | Części dzisiejszej daty |
| `CURRENT_HOUR`, `CURRENT_MINUTE`, `CURRENT_SECOND`, `CURRENT_SECONDS_UNIX`, `CURRENT_TIMEZONE_OFFSET` | Części bieżącego czasu |
| `UUID`, `RANDOM`, `RANDOM_HEX` | Losowy UUID, sześć losowych cyfr, sześć losowych cyfr szesnastkowych |
| `LINE_COMMENT`, `BLOCK_COMMENT_START`, `BLOCK_COMMENT_END` | Znaczniki komentarzy języka pliku |

### Własne fragmenty

Fragmenty użytkownika znajdują się w folderze konfiguracji, w `snippets/<language>.json` (lub
`global.json`). Fragmenty są scalane po nazwie w kolejności: wbudowane, z wtyczek, użytkownika,
więc twój fragment zastępuje wbudowany lub pochodzący z wtyczki o tej samej nazwie. Gdy dwa
fragmenty mają ten sam wyzwalacz, oba zostają w oknie uzupełniania i w selektorze, a
Tab rozwija twój przed fragmentem z wtyczki lub wbudowanym. Zarządzają nimi
trzy polecenia:

- **Fragment kodu: Zarządzaj…** otwiera **Ustawienia → Fragmenty kodu**, gdzie dodajesz, edytujesz i
  usuwasz je bez dotykania JSON. Lista ma filtr i kolumnę
  wyzwalaczy, a selektor **Język** wyświetla każdy język, który zna Editora, więc
  możesz zacząć fragmenty dla języka, który jeszcze żadnych nie ma.
- **Fragment kodu: Edytuj fragmenty użytkownika…** otwiera plik dla bieżącego języka. Plik
  wczytuje się ponownie po zapisaniu.
- **Fragment kodu: Przeładuj fragmenty** wczytuje zmiany bez ponownego uruchamiania.

Strona Fragmenty kodu nie ma przycisku Zapisz. Zmiana obowiązuje po naciśnięciu Enter,
po opuszczeniu pola albo chwilę po tym, jak przestaniesz pisać. Nowa **Nazwa**
obowiązuje dopiero po Enter lub po opuszczeniu tego pola, więc niedokończona nazwa nigdy
nie zmienia nazwy fragmentu. **Usuń** pyta, zanim usunie jeden z twoich fragmentów.
Wyzwalacz nie może zawierać spacji, bo Tab nigdy by go nie rozwinął: pole
**Wyzwalacze** robi się czerwone i wyjaśnia dlaczego, a nic nie jest zapisywane, dopóki tego
nie poprawisz.

Zmiana na stronie Fragmenty kodu zapisuje cały plik języka od nowa jako zwykły JSON,
więc wszelkie komentarze w nim przepadają. Gdy plik ma komentarze, Editora pyta przed
pierwszą zmianą; **Nie** niczego nie zapisuje i zostawia plik bez zmian. Aby zachować
komentarze, edytuj plik poleceniem **Fragment kodu: Edytuj fragmenty użytkownika…**.

Format to JSON fragmentów VS Code, a czytnik jest wyrozumiały dla
plików z prawdziwego świata. Fragment może mieć kilka wyzwalaczy: tablicę `prefix` w
JSON albo listę rozdzieloną przecinkami w polu **Wyzwalacze** w Ustawieniach. Pole `scope`
(lista identyfikatorów języków rozdzielona przecinkami) ogranicza fragment do tych
języków. Plik z błędem jest zgłaszany z nazwą, przyczyną i
wierszem, a pomijany jest tylko błędny wpis.

Plik fragmentów zapisany przez Editorę zawiera `"schemaVersion": 1`, co mówi, w jakim
formacie jest zapisany. Plik bez tego znacznika wczytuje się jak dotąd i dostaje znacznik przy następnym
zapisie przez Editorę. Plik fragmentów zapisany przez nowszą Editorę w nowszym
formacie nie jest wczytywany: zostaje dokładnie taki, jaki jest, obok zachowywana jest kopia
(na przykład `java.json.v2.bak`), zapis do niego jest odrzucany, a
[Synchronizacja ustawień](/docs/settings-sync) go nie scala.

### Zmiana lub wyłączenie wbudowanego fragmentu

Wbudowane fragmenty pojawiają się w **Ustawienia → Fragmenty kodu** obok twoich. Edycja jednego
z nich zapisuje twoją własną wersję pod tą samą nazwą, która zastępuje wbudowany fragment
pod wszystkimi jego wyzwalaczami; **Usuń** przywraca wbudowany. **Wyłącz**
wyłącza fragment bez usuwania czegokolwiek, a **Włącz** go przywraca. W
JSON wyłączony wbudowany fragment to wpis z nazwą tego fragmentu i
`"disabled": true`.

## Szablony plików

**Nowy plik z szablonu** (`C-c C-n`, także przycisk na pasku narzędzi) tworzy plik
albo cały zestaw plików z szablonu wielokrotnego użytku. Selektor wybiera
szablon i pokazuje, skąd każdy pochodzi (wbudowany, twój lub z wtyczki), a
potem mały kreator pyta o zmienne zadeklarowane w szablonie, których Editora nie potrafi
wypełnić sama.

![Selektor Nowy plik z szablonu: Java Class, Java Compact Source, HTML Page, Markdown Document, Python Script, Node.js Script, Shell Script, Zsh Script, JUnit 5 Test i inne, każdy oznaczony jako wbudowany i z opisem](/screenshots/docs/template-picker.png "Nowy plik z szablonu pokazuje, skąd pochodzi każdy szablon i co tworzy.")

Editora zawiera 37 szablonów:

- **Kod:** klasa Java, kompaktowy plik źródłowy Java, test JUnit 5, skrypt
  Java z shebangiem (plik bez rozszerzenia, który launcher `java` uruchamia bezpośrednio),
  `pom.xml` Mavena (w kształcie quickstart: Java 21, JUnit 5 przez jego BOM,
  Surefire 3), skrypt Pythona, moduł testów pytest, skrypt Node.js, skrypty
  powłoki i Zsh, strona HTML (**HTML Page**) oraz strona HTML z dołączonym
  arkuszem stylów (**HTML Page + CSS**), obie z `<!DOCTYPE html>`,
  `UTF-8` i metatagiem viewport.
- **XML:** XML Schema (XSD) z docelową przestrzenią nazw i jednym elementem, arkusz
  XSLT z szablonem tożsamościowym oraz dokument XML powiązany ze schematem
  (`xsi:noNamespaceSchemaLocation`), więc
  [serwer XML](/docs/xml#language-server) od początku go waliduje i uzupełnia.
- **Pliki, które Editora wyświetla w podglądzie lub uruchamia:** dokument Markdown, dokument Typst
  (samodzielny lub z ustawieniami strony w wielokrotnego użytku `template.typ`), diagram
  Mermaid, oś czasu Markwhen oraz żądania HTTP z kontrolami `@assert` i `@capture`
  plus pliki środowisk dev i prod.
- **Pisanie:** README, dziennik zmian w formacie Keep a Changelog, zapis
  decyzji architektonicznej (ADR), wpis na bloga z nagłówkiem YAML front matter oraz notatki
  ze spotkania.
- **Pliki projektu:** licencja MIT (z bieżącym rokiem i twoim nazwiskiem autora) i
  licencja Apache 2.0, pliki `.gitignore` dla Javy, Pythona i Node, plik
  `.editorconfig`, szablony zgłoszeń i pull requestów GitHub oraz wieloetapowy
  Dockerfile dla Javy, samodzielny lub z `compose.yaml` i `.dockerignore`.
- **Projekty:** projekt Pythona i projekt Node.js w TypeScript (który instaluje
  TypeScript 5.9; zobacz [dlaczego](/docs/javascript-typescript#language-server)). W
  projekcie TypeScript `npm start` uruchamia `tsx src/index.ts`, a `npm test`
  uruchamia `node --import tsx --test` na plikach `src/**/*.test.ts`; `tsx`,
  `typescript` i `@types/node` to jego zależności deweloperskie, a `npm run build` kompiluje do
  `dist/` za pomocą `tsc`.

Każde pole pokazywane przez kreator jest już wypełnione, więc naciśnięcie **Utwórz** bez
żadnych zmian daje działający plik.

### Składnia szablonów

Treść szablonu to plik, a nie fragment kodu. Specjalne są dokładnie trzy formy, w
treści, nazwie pliku lub ścieżce:

| Forma | Znaczenie |
| --- | --- |
| `${variable}` | Zmienna: wbudowana albo taka, o którą pyta kreator |
| `${variable:default}` | To samo, z wartością używaną, gdy nic jej nie dostarcza. Kreator wypełnia ją wstępnie. |
| `${cursor}` | Miejsce, w którym ląduje kursor po otwarciu pliku. Jest usuwane z tekstu. |

Wszystko inne jest zapisywane tak, jak jest: `$1`, `$HOME`, `$@`, `${arr[0]}`, `$(date)`
i ukośniki odwrotne są dosłowne, więc zawartość dla powłoki i awk nie wymaga escapowania. Aby
zapisać dosłowne `${name}`, podwój znak dolara: `$${name}`.

Te zmienne są wypełniane za ciebie, a nie zadawane jako pytania: `${author}`,
`${projectName}`, `${packageName}`, `${packageDeclaration}`, `${fileName}`,
`${baseName}`, `${extension}`, `${date}`, `${year}` i `${time}`.
`${packageDeclaration}` to cały wiersz `package x.y;`, po którym następuje pusty wiersz,
albo nic, gdy plik leży poza pakietem. Zmienne fragmentów zaczynające się
od `TM_` lub `CURRENT_` działają też w szablonach.

### Kreator

Kreator pyta o każdą zmienną, która nie jest wbudowana, oraz o wbudowane, których
nie potrafi ustalić. Obejmuje to główną nazwę szablonu (nazwę klasy, nazwę bazową
pliku lub pakiet), gdy zależy od niej nazwa pliku, oraz nazwę
projektu, gdy żaden projekt nie jest otwarty. Pola mają czytelne etykiety: szablon
może dostarczyć własne, a w przeciwnym razie nazwa taka jak `issueTitle` jest pokazywana jako *Issue
title*.

Kreator ma pole **Folder** (z przyciskiem Przeglądaj). Dla szablonu jednoplikowego
jest ono opcjonalne: zostaw je puste, aby utworzyć niezapisany bufor, albo wybierz
folder, aby zapisać plik na dysku. Szablon wieloplikowy wymaga folderu.
Wywołanie **Nowy → Z szablonu…** z menu kontekstowego folderu projektu
wstępnie wypełnia ten folder. Oba przepływy są też poleceniami `template.new` i
`template.newInFolder`.

Zanim cokolwiek zostanie zapisane, kreator wyświetla pliki, które już istnieją w
folderze. Pozostają one bez zmian; ponowne naciśnięcie **Utwórz** tworzy tylko
brakujące. Szablon nigdy nie nadpisuje pliku. Po zakończeniu plik, który
zawiera `${cursor}`, otwiera się z kursorem w tym miejscu.

Utworzone pliki kończą się znakiem końca wiersza i stosują się do pliku
[`.editorconfig`](/docs/editorconfig) projektu: jego końców wierszy oraz
`indent_style` i `indent_size`. Treści szablonów są pisane z poziomami
po cztery spacje, a każdy poziom staje się tabulatorem lub skonfigurowaną liczbą spacji.
Skrypt powłoki jest wyjątkiem co do końców wierszy: zawsze jest zapisywany z LF,
bo bash nie potrafi uruchomić skryptu z końcami wierszy CRLF.

Szablon **Node.js Script** zapisuje plik `.js` z shebangiem `#!/usr/bin/env node`
i funkcją `async function main(args)`. Błąd zgłoszony z `main` jest
wypisywany i ustawia niezerowy kod wyjścia. Plik uruchamia się z ▶ na marginesie (zobacz
[Skrypty Node.js](/docs/javascript-typescript#running)). **Nowy ▸ Skrypty ▸
Node.js** w menu kontekstowym drzewa projektu tworzy taki sam rodzaj pliku
bez kreatora.

Plik, który zaczyna się od `#!`, taki jak skrypty powłoki, Zsh i Node.js, jest
tworzony jako wykonywalny w systemach Linux i macOS. W systemie plików bez tego uprawnienia
(Windows, FAT, niektóre dyski sieciowe) pasek stanu o tym informuje: uruchom skrypt
jego interpreterem (`bash tool.sh`) i oznacz go jako wykonywalny w Git poleceniem
`git update-index --chmod=+x tool.sh`.

### Pakiety Javy

Szablon Javy utworzony w folderze dostaje pakiet tego folderu. Editora
szuka folderu `src/main/java` lub `src/test/java` powyżej pliku albo zwykłego
`src` bezpośrednio pod katalogiem głównym projektu i odczytuje pakiet ze ścieżki poniżej
niego. Wyszukiwanie kończy się na katalogu głównym projektu, a foldery takie jak
`src/main/resources` nie są katalogami źródeł. Szablon Java Class zapisuje
pasujący wiersz `package` albo żaden poza pakietem.

### Własne szablony

Umieść pliki JSON szablonów w folderze konfiguracji, w `templates/`. Nazwa pliku
bez `.json` to identyfikator szablonu, a szablony przesłaniają się nawzajem według identyfikatora w
kolejności: wbudowane, z wtyczek, użytkownika. Nazwisko autora używane przez `${author}` pochodzi z
**Ustawienia → Szablony → Autor** (domyślnie to twój użytkownik systemu).

- **Szablon: Zarządzaj…** otwiera **Ustawienia → Szablony**, gdzie dodajesz, edytujesz lub usuwasz
  szablony jednoplikowe, łącznie z tymi, które dostarczają wtyczki. Edycja szablonu wbudowanego
  lub z wtyczki zapisuje kopię w twoim folderze `templates/`, która go przesłania;
  **Usuń** najpierw pyta, usuwa twoją kopię, a oryginał wraca. Nie ma
  przycisku Zapisz: zmiana obowiązuje po Enter, po opuszczeniu pola albo
  chwilę po tym, jak przestaniesz pisać. **Id** to nazwa pliku, więc obowiązuje dopiero
  po Enter lub po opuszczeniu pola, a puste Id zachowuje poprzednie.
- **Szablon: Edytuj szablony użytkownika…** (`template.editUser`) otwiera listę: wybierz
  jeden ze swoich szablonów, aby otworzyć go jako JSON, wybierz **Nowy szablon…**, aby dostać plik
  startowy, albo wybierz **Dostosuj** przy szablonie wbudowanym lub z wtyczki, aby skopiować go do
  swojego folderu. W ten sposób edytuje się szablony wieloplikowe.
- **Szablon: Wczytaj ponownie szablony** ponownie odczytuje folder. Zapisanie pliku szablonu w
  Editorze od razu go stosuje.

Szablon jednoplikowy wygląda tak:

```json
{
  "name": "Java Class",
  "description": "A public Java class with a main method",
  "language": "java",
  "fileName": "${className:Main}.java",
  "labels": { "className": "Class name" },
  "body": ["${packageDeclaration}public class ${className:Main} {", "    ${cursor}", "}"]
}
```

- `name` jest wymagane. `body` to ciąg znaków lub tablica wierszy.
- `fileName` to nazwa tworzonego pliku i może zawierać zmienne.
- `language` ustawia gramatykę tworzonego pliku, gdy sama jego nazwa jej nie
  wybiera.
- `labels` przypisuje zmiennej etykietę, którą pokazuje jej pole w kreatorze.
- Szablon wieloplikowy ma `"files": [{ "path": "...", "body": "..." }]`
  zamiast `fileName` i `body`. Ścieżki są względne wobec wybranego folderu, mogą
  zawierać zmienne i nie mogą prowadzić poza ten folder.

Plik, który nie ma tego kształtu, jest pomijany. Selektor i **Szablon: Wczytaj ponownie
szablony** podają plik, przyczynę oraz wiersz błędu składni JSON.

Zapisany przez ciebie szablon zawiera `"schemaVersion": 1`, co mówi, w jakim formacie
jest zapisany; szablon bez tego znacznika wczytuje się jak dotąd. Szablon zapisany przez nowszą
Editorę w nowszym formacie nie jest wczytywany: zostaje dokładnie taki, jaki jest, a obok
zachowywana jest kopia (na przykład `<id>.json.v2.bak`).

### Rozpoczynanie projektu

**Nowy projekt z szablonu** (`project.newFromTemplate`) używa szablonu wieloplikowego
do rozpoczęcia projektu. Wybierz szablon, a potem wpisz **Nazwa projektu**
i **Lokalizacja**; kreator pokazuje folder, który utworzy. Editora tworzy
`<location>/<name>`, zapisuje tam pliki szablonu i otwiera folder jako
projekt we własnym oknie, na głównym pliku szablonu. Lokalizacja domyślnie
to folder obok aktywnego projektu albo twój folder domowy. Folder, który
już istnieje i nie jest pusty, jest odrzucany. Wpisana nazwa to
`${projectName}`, a w postaci poprawnej dla pakietu (`my-app` staje się `my_app`)
domyślna wartość `${packageName}`.

Szablon **Python Project** zapisuje układ `src`: `src/<package>/` z
`__init__.py` i `main.py`, `tests/test_main.py`, który działa z `unittest` lub
pytest, `pyproject.toml` z poleceniem konsoli dla `main()` i ustawieniami pytest,
które znajdują `src/`, plik `.gitignore` i README. Polecenia z README
działają w świeżym projekcie: utwórz środowisko wirtualne poleceniem
`python3 -m venv .venv`, zainstaluj w nim pakiet poleceniem `pip install -e .`,
a potem uruchom go przez `python -m <package>.main` (lub zainstalowane polecenie) i przetestuj
przez `python -m unittest discover -s tests` albo `pytest`.

Szablon **Node.js TypeScript Project** zapisuje moduł, test `node:test`,
`package.json`, `tsconfig.json`, plik `.gitignore` i README. Każdy inny
szablon wieloplikowy, łącznie z twoimi, pojawia się w tym samym selektorze.

## Nowe pliki według typu

**Plik: Nowy plik wybranego typu…** (`file.newFileOfType`, także **Nowy** w menu kontekstowym
drzewa projektu) tworzy pusty lub minimalny plik wybranego rodzaju
(klasę, interfejs, rekord lub enum Javy, plik Markdown, skrypt Pythona,
YAML i tak dalej) w bieżącym folderze. Pyta tylko o nazwę.

- Rozszerzenie typu jest dodawane, chyba że nazwa już kończy się znanym rozszerzeniem, więc
  `release-1.2` jako plik Markdown staje się `release-1.2.md`.
- Typ Javy dostaje wiersz `package` swojego folderu, jak opisano w części
  [Pakiety Javy](#java-packages).
- Plik Shell zaczyna się od `#!/usr/bin/env bash` i `set -euo pipefail`, a plik
  Zsh od `#!/usr/bin/env zsh`, `emulate -L zsh` i
  `setopt errexit nounset pipefail` (taka sama preambuła jak w szablonie Zsh Script).
  Kursor czeka po pustym wierszu. Oba są tworzone jako wykonywalne
  i, jak szablony, stosują się do `.editorconfig`.
- Plik Pythona zaczyna się tak jak szablon Python Script: od wiersza
  `#!/usr/bin/env python3`, docstringu, funkcji `main()` i strażnika
  `if __name__ == "__main__":`, z kursorem w `main()`. On także jest tworzony
  jako wykonywalny.
- **HTML** zaczyna się od strony HTML5: doctype, `lang="en"`, metatagi charset
  i viewport oraz `<title>` z wpisaną nazwą, z kursorem
  w `<body>`.
- **XML** zaczyna się od deklaracji XML i elementu `<root>`, z kursorem
  w jego wnętrzu. **XML Schema** (`.xsd`) zaczyna się od `xs:schema` i jednego
  elementu, **XSLT** (`.xsl`) od arkusza stylów z szablonem tożsamościowym,
  a **SVG** od elementu `<svg>` z jego `viewBox`.
- Nazwa, która nie może zadziałać, jest odrzucana z podaniem przyczyny: nazwa zarezerwowana przez Windows
  (`CON`, `NUL`, `COM1`), jeden ze znaków `< > : " | ? *`, kropka lub spacja
  na końcu albo nazwa zaczynająca się od `~`. Dla typów Javy odrzucane jest też słowo kluczowe
  lub nazwa z innym rozszerzeniem (`Foo.txt`).

## Nakładanie się z autouzupełnianiem

Prefiksy fragmentów pojawiają się też w [autouzupełnianiu](/docs/languages#autocomplete):
wybranie fragmentu z okna uzupełniania uruchamia pełną sesję punktów tabulacji,
zamiast wstawiać zwykły tekst.

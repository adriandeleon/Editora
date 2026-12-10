---
title: "XML & pom.xml"
description: "Serwer XML lemminx, jego ustawienia, praca bez niego oraz serwer pom.xml z obsługą Maven."
source: e6ec81625364
---

Pliki XML dostają analizę kodu od lemminx, a `pom.xml` Mavena od lemminx z jego rozszerzeniem Maven.

## Serwer języka

Pliki XML używają **lemminx**, serwera języka XML firmy Red Hat. Editora instaluje
jego ustalone wydanie (zobacz [Instalowanie lemminx](#installing-lemminx)), a
`pom.xml` w zaufanym folderze dostaje zamiast niego
[serwer z obsługą Maven](#pomxml-and-the-maven-server). Gdy serwery języka
są wyłączone (Ustawienia → LSP), pierwszy plik XML otwarty w oknie pyta,
czy je włączyć, raz na okno.

Oprócz `.xml`, `.xsd`, `.xsl` i innych typowych rozszerzeń jako XML otwierają się
te dialekty XML, z podświetlaniem, zwijaniem, komentarzami i serwerem
języka: pliki DTD wraz z plikami encji i modułów (`.dtd`, `.ent`, `.mod`),
RELAX NG (`.rng`), XSL-FO (`.fo`), XSpec, Schematron (`.sch`), pliki MSBuild i
NuGet (`.csproj`, `.vbproj`, `.fsproj`, `.props`, `.targets`, `.nuspec`),
`.resx`, XAML, XLIFF (`.xlf`, `.xliff`), listy właściwości (`.plist`), XUL, KML,
GPX, biblioteki znaczników JSP (`.tld`), Java Web Start (`.jnlp`), XMI i DITA
(`.dita`, `.ditamap`). Plik, którego nazwa nie wskazuje języka, a który zaczyna się od
`<?xml` (na przykład `AndroidManifest`), też jest XML-em; zobacz
[Gdy nazwa pliku nic nie mówi](/docs/languages#when-the-file-name-says-nothing).

Pięć z tych rozszerzeń należy także do innych formatów, więc plik `.mod`, `.sch`,
`.props`, `.targets` lub `.fo` otwiera się jako XML tylko wtedy, gdy jego tekst zaczyna się od
`<` (po ewentualnych pustych wierszach lub znaczniku kolejności bajtów). Moduł Modula-2 lub
schemat KiCad otwiera się jako zwykły tekst i nigdy nie trafia do serwera XML. Wpisanie `<`
na początku takiego pliku znów czyni go XML-em; język wybrany przez ciebie samodzielnie lub
shebang zostaje zachowany.

Pliki XML projektu dzielą jeden serwer, a każdy plik XML spoza
projektu dzieli **jeszcze jeden na okno**, niezależnie od folderu czy modułu Maven, w którym
się znajduje, zamiast jednego serwera na folder; pasek stanu nazywa folder tego serwera
*pliki spoza projektu*. Plik XML utrzymuje serwer do
**100 000 wierszy**, nawet powyżej limitu **Wyłącz serwer języka powyżej**
(domyślnie 50 000 wierszy); od 200 000 wierszy (lub 16 MB) każdy plik otwiera się
w trybie dużego pliku, bez serwera języka (zobacz
[Wydajność](/docs/troubleshooting#performance)).

### Co dodaje serwer XML

- **Weryfikację** względem gramatyki XSD, DTD lub RELAX NG pliku. Plik, który
  nie wskazuje gramatyki, nie dostaje problemu „No grammar constraints”; zobacz
  [Pliki bez gramatyki](#xml-settings).
- **Uzupełnianie** elementów, atrybutów i wartości wyliczeniowych schematu.
  Pojawiają się na początku po `<` i wewnątrz elementu; *Insert Comment* i *Insert
  CDATA* są na końcu listy.
- **Przejdź do definicji** i Ctrl/Cmd-kliknięcie na `schemaLocation`, identyfikatorze
  systemowym DOCTYPE lub atrybucie href `xml-model` otwiera ten schemat lub DTD, a na `href`
  elementu `xsl:include` lub `xsl:import` (albo `xi:include` XInclude) otwiera
  ten plik, rozwiązany względem folderu dokumentu. Href zakodowany procentowo
  (`sub%20dir/lib.xsl`), URI `file:` i XInclude w domyślnej przestrzeni nazw
  też działają, podobnie jak `file://localhost/…` i href z `?query`. Na
  `schemaLocation` wewnątrz XSD (`xs:include`, `xs:import`) otwiera
  dołączony schemat. Gdy brakuje pliku, który wskazuje link (dołączenia, lokalizacji
  schematu, DOCTYPE), pasek stanu podaje *lib.xsl nie istnieje*. Na
  elemencie lub atrybucie powiązanym z XSD przechodzi do deklaracji w XSD.
  `pom.xml` na serwerze Maven dostaje to samo: F12 na lokalizacji schematu lub
  na elemencie, którego rozszerzenie Maven nie obsługuje, przechodzi do schematu POM.
- **Pokaż dokumentację** i **Pokaż problem przy kursorze** pokazują cały problem
  przy kursorze nad ewentualną dokumentacją, łącznie z listą lemminx
  elementów lub wartości dozwolonych w tym miejscu.
- **Formatuj dokument** formatuje przez serwer, z domyślnymi ustawieniami XML
  z VS Code przy [ustawieniach poniżej](#xml-settings): zachowywane są do dwóch
  pustych wierszy z rzędu, znacznik początkowy zapisany w kilku wierszach (na przykład
  nagłówek `<project>` poma) zachowuje swoje podziały wierszy, a jego wiersze kontynuacji
  są wcięte o dwa, komentarze i CDATA zostają bez zmian. Ciągi
  spacji i podziały wierszy w tekście elementu są łączone, chyba że
  element jest na liście **Zachowaj tekst bez zmian w** lub ma
  `xml:space="preserve"`.
- **Tab** ponownie wcina bieżący wiersz tak, jak sformatowałby go serwer,
  także z kursorem wewnątrz znacznika początkowego elementu. Gdy serwer nie
  odpowiada, Tab wcina tak jak bez serwera.
- **Szybkie poprawki.** W pliku bez gramatyki poprawki lemminx *Generate … and
  bind* (XSD, DTD lub RelaxNG) zapisują plik gramatyki obok dokumentu
  i wiążą z nim dokument przez `xsi:noNamespaceSchemaLocation`, DOCTYPE
  lub `xml-model`. Te poprawki są proponowane tylko wtedy, gdy
  [Pliki bez gramatyki](#xml-settings) coś zgłaszają; **XML: Generuj
  gramatykę…** proponuje je niezależnie od tego ustawienia. *Bind to existing
  grammar/schema* robi to samo co **XML: Powiąż z gramatyką…**. Poprawka, której nie
  da się zastosować, zamyka każdą otwartą przez siebie kartę. Wygenerowane gramatyki i poprawki są wcięte
  jak plik, tak jak jest wcięty teraz, a nie w chwili otwarcia.
  *Minify XML* nie jest proponowane jako poprawka problemu; jest w Generate
  i w Akcjach kodu w wierszu bez problemu.
- **Zmiana nazwy** informuje, że nie może zmienić nazwy tam, gdzie serwer odmawia, zamiast
  otwierać okno dialogowe, które nic nie robi.
- **Code Lens** przy deklaracjach XSD i DTD liczą odwołania do nich, gdy
  Code Lens jest włączone. Są pobierane ponownie, gdy serwer zgłosi ich zmianę,
  na przykład po zmianie katalogów XML.

Idą z nim cztery polecenia palety:

| Polecenie | Co robi |
| --- | --- |
| **XML: Zweryfikuj plik ponownie** | Ponownie weryfikuje plik po zmianie jego schematu lub DTD na dysku. Działa też na `pom.xml` na serwerze Maven. |
| **XML: Zweryfikuj ponownie wszystkie otwarte pliki** | Zapomina zapamiętane gramatyki i ponownie weryfikuje każdy otwarty plik XML. |
| **XML: Powiąż z gramatyką…** | Wybiera plik XSD, DTD lub RELAX NG, a następnie wiąże z nim dokument przez lokalizację schematu (`xsi:noNamespaceSchemaLocation` lub `xsi:schemaLocation`), DOCTYPE albo instrukcję `<?xml-model?>`. Tylko pliki lokalne. `xml-model` Schematron zawiera reguły, a nie gramatykę, więc nie liczy się jako powiązanie. |
| **XML: Generuj gramatykę…** | Prosi serwer o gramatykę utworzoną z pliku (XSD, DTD lub RELAX NG, powiązaną przez lokalizację schematu, DOCTYPE lub `xml-model`), pozwala wybrać jedną, a następnie zapisuje ją obok pliku i wiąże z nią plik. Tylko pliki lokalne z elementem głównym. XSD można wygenerować w dowolnym folderze, zaufanym lub nie: Editora dostarcza schemat W3C, którego lemminx do tego potrzebuje. Plik, który ma już DOCTYPE, nie dostaje propozycji drugiego. |

Oba polecenia wiązania zostawiają w spokoju plik, który jest już powiązany: pasek
stanu podaje, z czym jest powiązany i przez co (zewnętrzny DOCTYPE,
`xml-model` lub lokalizację schematu w elemencie głównym), więc najpierw usuń to powiązanie.
DOCTYPE zawierający tylko podzbiór wewnętrzny nie jest powiązaniem; DTD jest wtedy
wiązane przez `xml-model`, a nie przez drugi DOCTYPE. W przypadku dokumentu, którego element
główny należy do przestrzeni nazw, dwie opcje XSD są pomijane: schemat, który generuje
lemminx, nie ma przestrzeni nazw i od razu odrzuciłby dokument.

Schemat, DTD lub plik RELAX NG zmieniony poza Editorą (edytowany gdzie indziej,
wygenerowany ponownie przez build albo zmieniony przez pull lub checkout) powoduje ponowną weryfikację
otwartych plików XML, które go używają, także gdy jego folder jest zwinięty w drzewie projektu,
gdy sam schemat jest otwarty w karcie w tle i po jego ponownym wczytaniu.

![config.xml z błędnie wpisanym znacznikiem końcowym w wierszu 11 i okno Problemy z błędem serwera XML: The element type author must be terminated by the matching end-tag </author> (ETagRequired); pasek stanu pokazuje LSP: lemminx](/screenshots/docs/xml-problems.png "Błąd poprawności budowy z lemminx, w edytorze i w Problemach.")

### Ustawienia XML

Karta **XML** w **Ustawienia → LSP** zawiera ustawienia serwera, pod
trzema nagłówkami: **Weryfikacja**, **Formatowanie (serwer XML)** i **Struktura**.
Wyszukiwanie w ustawieniach, które trafia w wiersz, pokazuje też jego nagłówek. Editora wysyła je
przy starcie serwera (serwer Maven dla `pom.xml` też je dostaje), a
zmiana dociera do działającego serwera bez ponownego uruchamiania.

| Ustawienie | Możliwości | Domyślnie |
| --- | --- | --- |
| **Pobieraj schematy** | Nigdy · Tylko w zaufanych folderach · Zawsze | Tylko w zaufanych folderach |
| **Pliki bez gramatyki** | Nic · Wskazówka · Ostrzeżenie | Nic |
| **Katalogi XML** | pliki katalogów OASIS rozdzielone średnikami | brak |
| **Skojarzenia schematów** | wpisy `pattern=schema` rozdzielone średnikami | brak |
| **Zawijaj długi tekst podczas formatowania** | wł. · wył. | wył. |
| **Zachowaj tekst bez zmian w** | nazwy elementów rozdzielone średnikami | `xsl:text`, `xsl:comment`, `xsl:processing-instruction`, `literallayout`, `programlisting`, `screen`, `synopsis`, `pre`, `xd:pre` |
| **Atrybuty podczas formatowania** | Zachowaj bez zmian · Po jednym w wierszu · Po jednym w wierszu, wyrównane do pierwszego | Zachowaj bez zmian |
| **Puste elementy podczas formatowania** | Zachowaj bez zmian · Zwiń do `<a/>` · Rozwiń do `<a></a>` | Zachowaj bez zmian |
| **Spacja przed />** | wł. (`<a />`) · wył. (`<a/>`) | wł. |
| **Limit elementów struktury** | liczba | 5000 |

- **Pobieraj schematy** decyduje, czy lemminx może pobierać z internetu (także zwykłym http)
  schematy XSD, DTD i gramatyki RELAX NG wskazane w pliku (`xsi:schemaLocation`, DOCTYPE, `xml-model`).
  Przy *Tylko w zaufanych folderach* plik w
  [zaufanym folderze](/docs/trusted-folders) dostaje swoje
  schematy, a zaufanie folderowi włącza dla niego pobieranie. Pliki spoza
  otwartego projektu nigdy nie są w zaufanym folderze. Gdy schemat nie został pobrany,
  bo folder pliku nie jest zaufany, plik informuje o tym przyciskiem
  **Zaufaj folderowi**, a pasek stanu wymienia **Obszar roboczy: Zaufaj temu
  folderowi** i to ustawienie. Zaufanie włącza pobieranie bez ponownego uruchamiania.
  Pasek stanu wymienia tylko to, co by pomogło: ustawienie, gdy ma wartość *Nigdy*,
  oraz otwarcie folderu jako projektu w przypadku pliku spoza niego.
  Encje zewnętrzne nigdy nie są rozwiązywane.
- **Pliki bez gramatyki**: wskazówka trafia do okna Problemy, tak samo
  jak ostrzeżenie.
- **Katalogi XML** mapują adresy schematów i DTD na kopie lokalne, więc działają
  bez pobierania. Ścieżka względna jest szukana w folderze głównym każdego
  projektu.
- **Skojarzenia schematów** wiążą pliki z gramatyką według nazwy, na przykład
  `*.myconf.xml=schemas/myconf.xsd`. Wzorzec bez folderu pasuje do nazwy
  pliku w dowolnym folderze, a względna ścieżka schematu leży w folderze głównym
  projektu. Ścieżka względna dotyczy więc tylko plików w otwartym projekcie;
  pliki spoza niego dostają skojarzenia, których schemat jest ścieżką bezwzględną lub
  adresem URL. To samo dotyczy względnej ścieżki katalogu.
- **Zawijaj długi tekst** zawija tekst i długie znaczniki w kolumnie wypełnienia edytora
  (kolumnie, w której zawija Zawiń ponownie akapit). Wyłączone: nic nie jest zawijane, ale ciągi
  spacji i podziały wierszy w tekście elementu nadal są łączone. Wcięcia
  zawsze podążają za wcięciami samego pliku.
- **Zachowaj tekst bez zmian w** wymienia elementy, których tekstu serwer nigdy nie
  przeformatowuje: domyślnie `xsl:text` z XSLT i elementy pokrewne oraz dosłowne
  elementy DocBook i HTML, takie jak `pre` i `programlisting`. Element z
  `xml:space="preserve"` zawsze zostaje bez zmian. Pusta lista przeformatowuje
  tekst każdego elementu.
- Ustawienia **Atrybuty**, **Puste elementy** i **Spacja przed />**,
  podobnie jak zawijanie, działają tylko przez serwer.
- **Limit elementów struktury** ogranicza, ile elementów Struktura i zwijanie wyświetlają
  dla jednego pliku, z serwerem lub bez niego. Gdy plik go osiąga, pasek stanu
  wymienia to ustawienie. Aby nowy limit zadziałał, otwórz plik ponownie.

Schematy pobrane przez lemminx są przechowywane w `cache/lemminx` w folderze
konfiguracji Editory, a nie w `~/.lemminx`, i eksport ustawień je pomija.
Wiersz **Pamięć podręczna schematów XML** w [Doctor](/docs/doctor) pokazuje ich
rozmiar i folder, z przyciskiem **Wyczyść**.

### Bez serwera XML

- **Formatuj dokument** nadal działa w XML: wbudowany formater umieszcza jeden element
  w wierszu, z wcięciem samego pliku. Tekst, CDATA i zawartość
  `xml:space="preserve"` zostają dokładnie tak, jak zostały zapisane, zachowywane są do dwóch
  pustych wierszy z rzędu, komentarz w wierszu tego, po czym następuje, pozostaje
  tam, a kursor zostaje przy znaku, przy którym był. Plik, którego znaczniki
  nie są poprawnie zagnieżdżone, zostaje nietknięty, z komunikatem o niepoprawnie zbudowanym XML. Formatowanie odbywa się w
  tle, więc duży plik nie zamraża okna. Jeśli w międzyczasie przełączysz karty,
  wynik i tak trafia do tego pliku, a pasek stanu go wymienia; jeśli w międzyczasie
  edytujesz plik, nic nie zostaje zmienione, a pasek stanu prosi o ponowne uruchomienie.
  Formatuj dokument na tym samym pliku w trakcie formatowania informuje
  o tym; inna karta może być formatowana jednocześnie. W trybie dużego pliku najpierw pyta
  (*Sformatować big.xml?*) przed formatowaniem, które więcej niż podwoiłoby liczbę
  wierszy. Ten formater ignoruje powyższe ustawienia formatowania,
  które działają tylko przez lemminx.
- **Struktura** wyświetla każdy element, także liście, nazwany kwalifikowaną
  nazwą i atrybutem `name`, `id`, `match` lub `ref`, na przykład
  `xs:element name="note"` lub `xsl:template match="/"`. Z serwerem
  konspekt pokazuje tylko dokument, bez wierszy *Grammars* z lemminx.
- **DTD** (`.dtd`, `.ent`, `.mod`) wyświetla swoje deklaracje w Strukturze: każdy
  element z jego atrybutami, a potem encje (`&name;` i `%name;`) i
  notacje. Komentarze i sekcje `IGNORE` są pomijane. Z serwerem
  używany jest konspekt samego lemminx. DTD nie ma podglądu drzewa XML.
- **Automatycznie zamykaj znaczniki HTML/XML**: wpisanie z przyzwyczajenia znacznika zamykającego po tym,
  który wstawiła Editora (`x</from>`), przeskakuje go zamiast pisać drugi,
  ale tylko gdy jest to znacznik końcowy elementu, który zamykasz. Wpisanie
  `</b>` wewnątrz `<p>Hello <b>world|</p>` zapisuje `</b>` przed `</p>`, a
  literówka taka jak `</itme>` staje się osobnym znacznikiem, zamiast zmieniać nazwę znacznika
  końcowego po niej. Podczas przeskakiwania znacznika końcowego każdy klawisz działa na to, co
  wpisałeś, a nie na znacznik końcowy: Backspace, Ctrl/Shift/Alt+Backspace, Delete,
  Enter, Tab, wklejenie i wycinania Emacsa. Spacja przed `>` nie przeszkadza, a
  przesunięcie kursora kończy przeskakiwanie. To samo dotyczy HTML, gdzie nazwy znaczników
  pasują bez względu na wielkość liter. Przy włączonej automatycznej zmianie nazwy wycinania słów Emacsa (M-DEL, M-d) na
  nazwie znacznika zostawiają kursor w tym znaczniku, więc ponowne wpisanie nazwy znacznika zamykającego
  zmienia nazwę jego własnego elementu.

### Instalowanie lemminx

**Zainstaluj…** na karcie XML, baner w pliku XML lub **Instalacja: Serwer
języka…** instaluje **lemminx 0.31.2**, natywny build z wydania vscode-xml 0.29.3
firmy Red Hat na GitHub (około 17 MB). Zarówno pobrany plik, jak i
program w nim są sprawdzane względem SHA-256 publikowanego w wydaniu. Zainstalowany
serwer dostaje jedno żądanie, zanim instalacja zostanie zachowana. Ustawienia i
[Doctor](/docs/doctor) pokazują, który lemminx działa, a Doctor
proponuje **Aktualizuj…**, gdy późniejsza Editora przejdzie na nowszy.

Instalacja zostawia polecenie XML w Ustawieniach puste, a puste polecenie uruchamia
własną kopię Editory przed czymkolwiek z twojego `PATH`. **Przywróć domyślną**
czy ustawienia zaimportowane z innego komputera zachowują więc połączenie.

Baner nie jest proponowany, gdy serwer XML jest wyłączony. Gdy ustawione przez ciebie
polecenie XML wskazuje program, którego brakuje, baner otwiera Ustawienia zamiast
instalować w jego miejsce.

Natywny build lemminx wymaga na Linuksie **glibc 2.34** lub nowszego. W starszym
systemie Zainstaluj o tym informuje i niczego nie instaluje; jeśli
[serwer Maven dla `pom.xml`](#pomxml-and-the-maven-server) jest
zainstalowany, pliki XML używają zamiast tego jego javowego lemminx, pokazywanego jako *Javowy lemminx
0.30.1 (zapasowy)* w Ustawieniach i Doctor. Ten zapasowy serwer to zwykły XML: nigdy
nie wczytuje rozszerzenia Maven, więc pom w niezaufanym folderze pozostaje tylko przy schemacie,
a weryfikuje i uzupełnia także RELAX NG. Editora usuwa pliki podpisów
z plików jar serwera przy ich instalacji (i naprawia wcześniejszą
instalację przy następnym starcie), czego wymaga obsługa RELAX NG. Własne polecenie
XML, które wczytałoby lemminx-maven, nie jest uruchamiane: pasek stanu
podaje przyczynę, Ustawienia → LSP pokazują to jako problem, a Doctor jako błąd.
Aktualizacja serwera Maven zatrzymuje też XML, gdy XML działa na jego javowym lemminx. Serwer, który kończy działanie zaraz
po starcie, pokazuje własny komunikat o błędzie na pasku stanu, w Ustawieniach i
Doctor zamiast *znaleziono* i *OK*.

### pom.xml i serwer Maven

`pom.xml` dostaje **serwer z obsługą Maven**: JVM lemminx z rozszerzeniem
lemminx-maven, pokazywany jako **lemminx-maven** w Ustawieniach, Doctor i na
pasku stanu. Dodaje uzupełnianie zależności, wtyczek i GAV, uzupełnianie
`<scope>`, `<packaging>`, faz, celów i parametrów `<configuration>` wtyczek,
podpowiedzi po najechaniu z zarządzaną wersją zależności i miejscem, gdzie jest zarządzana,
Przejdź do definicji na rodzicach, właściwościach, modułach i wtyczkach, własne
kontrole Mavena (artefakt, którego nie da się rozwiązać, brakująca lub zdublowana zarządzana
wersja, brakujący moduł) oraz refaktoryzacje takie jak *Extract as new property*.
Każdy inny plik XML zachowuje szybki natywny lemminx, a
[ustawienia XML](#xml-settings) dotyczą obu.

Działa na **Domyślnym JDK** wybranym w Ustawienia → Narzędzia budowania (w przeciwnym razie na `java` z twojego `PATH`), zarówno przy Zainstaluj…, jak i
dla samego serwera. Jego korzeniem jest najbardziej zewnętrzny pom ciągłego łańcucha, więc
wielomodułowy reaktor jest obsługiwany przez jedną JVM: w otwartym projekcie, otwarty bez
projektu i dla projektu Maven obok otwartego. Pasek stanu podaje
*Wczytano i gotowe* dopiero wtedy, gdy serwer zgłosi zakończenie własnej inicjalizacji Mavena,
bo odpowiada na uzgadnianie połączenia długo przed tym, zanim może odpowiedzieć na żądanie. Jego
diagnostyki są nazwane od serwera, komunikat schematu „resource is downloading”
jest pokazywany jako informacja, a nie błąd, a elementy właściwości `${…}`
są pomijane w uzupełnianiu artefaktu, chyba że wpisałeś `$`.

**Zaufanie do folderu.** Aby zbudować model Maven poma, lemminx-maven pobiera
rodziców, BOM-y, wtyczki i rozszerzenia wskazane w pomie, z repozytoriów wskazanych
w pomie, i wczytuje kod wtyczek do swojej JVM. Obsługuje więc tylko pom w
[zaufanym folderze](/docs/trusted-folders): folder, na którym by działał
(szczyt reaktora), musi być zaufany. Każdy inny `pom.xml` jest edytowany ze
zwykłym serwerem XML, który weryfikuje go i uzupełnia według dołączonego schematu
POM, a jego karta mówi *Edycja z obsługą Maven jest wyłączona, dopóki nie zaufasz temu
folderowi.* z przyciskami **Zaufaj folderowi** i **Nie teraz**. **Zaufaj folderowi** lub
**Obszar roboczy: Zaufaj temu folderowi** z palety najpierw pyta (domyślne jest Anuluj),
a potem ufa otwartemu projektowi, gdy plik jest w nim, a w przeciwnym razie
własnemu reaktorowi poma. Dla każdego innego pliku spoza projektu nie ufa niczemu:
najpierw otwórz folder tego pliku jako projekt. W każdym oknie otwarte pomy folderu,
także karty w tle, od razu przechodzą wtedy na serwer Maven. Cofnięcie
tego zaufania (Ustawienia → Zaawansowane → Zaufane foldery) zatrzymuje serwer Maven w
tym folderze i przenosi jego pomy z powrotem na serwer XML, razem z ich diagnostykami.
Gdy serwer Maven nie jest zainstalowany, pom w niezaufanym folderze zamiast tego
proponuje jego instalację, informując, że działa tylko w folderach, którym ufasz.

**Dołączone schematy POM.** Editora dostarcza schematy Maven POM 4.0.0 i 4.1.0
i przekazuje obu serwerom XML na tym komputerze katalog dla nich, przed twoimi
własnymi katalogami. Pom wskazujący `maven-4.0.0.xsd` (przez http lub https albo starszy
`maven-v4_0_0.xsd`) jest więc weryfikowany i uzupełniany przy wyłączonym pobieraniu schematów,
w niezaufanym folderze lub poza jakimkolwiek projektem. Kopie leżą w `cache/schemas` w
folderze konfiguracji Editory; **Wyczyść** w Doctor dla pamięci podręcznej schematów XML ich nie usuwa.

**Uzupełnianie** wyświetla artefakty z twojego repozytorium lokalnego (`~/.m2`). **Przeszukuj
Maven Central przy uzupełnianiu współrzędnych pom.xml**, na karcie serwera w
Ustawienia → LSP i domyślnie wyłączone, pyta też search.maven.org podczas pisania, więc
to, co wpisujesz, jest tam wysyłane; nic nie jest pobierane z góry. Zmiana
ustawienia uruchamia serwer ponownie. Editora mówi serwerowi, którego repozytorium lokalnego
używać, rozwijając `${env.…}` i właściwości systemowe w `<localRepository>` tak jak
Maven. lemminx-maven trzyma to, co rozwiąże, w `.lemminx-maven` obok
tego repozytorium: domyślnie `~/.m2/.lemminx-maven` lub obok folderu, który
wskazuje `<localRepository>` w `~/.m2/settings.xml`. Uzupełnienia właściwości `${env.*}`
wyświetlają nazwy zmiennych, ale nigdy nie pokazują ich wartości. [Doctor](/docs/doctor) wyświetla go jako
**Magazyn artefaktów lemminx-maven** z przyciskiem **Wyczyść**.

**Instalowanie.** Gdy serwer Maven nie jest zainstalowany, `pom.xml` w
zaufanym folderze proponuje go na banerze, który mówi, co dodaje, z przyciskami **Zainstaluj**
i **Nie teraz**. Zainstaluj pobiera lemminx-maven 0.12.0 oraz trzy biblioteki,
których jego pakiet nie zawiera (Guava, Commons Lang i jsoup), łącznie około 16 MB, z
repozytorium Eclipse i Maven Central, każdą przypiętą wersją i sumą kontrolną,
do jednego folderu. Następnie uruchamia serwer i wysyła mu jedno żądanie podpowiedzi, zanim
zachowa instalację. Serwer, który nie potrafi odpowiedzieć, zostaje odrzucony z podaniem przyczyny,
a poprzednia instalacja pozostaje na miejscu. Gdy polecenie ustawione przez ciebie dla
serwera wskazuje program, którego brakuje, baner proponuje zamiast tego **Ustawienia…**.
Instalacja zostawia polecenie w Ustawieniach puste, a puste polecenie
uruchamia własną kopię Editory, więc **Przywróć domyślną** ją zachowuje.

Folder, w którym brakuje któregoś z plików jar lub którego jsoup nie jest wydaniem 1.14,
nie liczy się jako instalacja: `pom.xml` wraca do serwera XML, karta Ustawienia →
LSP podaje *lemminx-maven: niekompletny — Zainstaluj… go naprawi*, a
[Doctor](/docs/doctor) wymienia brakujące pliki jar obok przycisku
**Zainstaluj…**. Kliknij go raz, aby naprawić folder. Zainstaluj wstawia jsoup
1.14.3, linię, której potrzebuje mechanizm wyświetlania dokumentacji serwera; z nowszym jsoup
każda podpowiedź na elemencie udokumentowanym w schemacie kończy się błędem.

**Podczas edycji poma:**

- **Struktura** nazywa `dependency`, `plugin`, `exclusion` lub `extension` przez
  jego `groupId:artifactId`, a `profile`, `execution`, `repository` lub
  `pluginRepository` przez jego `id`, na serwerze Maven tak samo jak na serwerze XML.
- **Podpowiedź po najechaniu** na wtyczkę lub zależność linkuje do poma, w którym jest zarządzana;
  podążenie za linkiem otwiera ten pom w wierszu zarządzającym. Każdy link `file:`
  kończący się na `#L28` lub `#L28,22` otwiera plik w tym wierszu i kolumnie, chyba że
  nagłówek Markdown odpowiada tej samej nazwie.
- ***Extract as new property in parent*** działa z pomem nadrzędnym otwartym lub
  zamkniętym. Jeśli rodzic ma niezapisane zmiany albo zmienił się na dysku od czasu
  żądania, edycja jest odrzucana z podaniem przyczyny; zapisz go i spróbuj ponownie.
- **Uszkodzony pom** (taki, który na dysku nie jest poprawnie zbudowanym XML) zatrzymałby
  uzupełnianie zależności lemminx-maven wszędzie, proponując tylko *Insert
  Comment* i *Insert CDATA*. Editora zamiast tego wyjmuje taki pom z obszaru roboczego
  serwera Maven, więc uzupełnianie groupId, artifactId i wersji
  nadal działa, a pasek stanu go wymienia: *Pominięto broken/pom.xml (niepoprawnie
  zbudowany XML, wiersz 11)…*. Sprawdza pliki, które czyta serwer Maven:
  `pom*.xml`, `*pom.xml` i `*.pom` do dziesięciu folderów w głąb, łącznie z `node_modules` i
  `build`, ale bez folderów ukrytych i `target`. Editora działa tylko wtedy, gdy
  sam serwer Maven zgłosi błąd, więc uczciwa pusta odpowiedź
  niczego nie zmienia.
- lemminx-maven zawodzi też na niektórych pomach, które są poprawnie zbudowanym XML: znacznik podany
  dwa razy lub z literówką albo DOCTYPE deklarujący encje, pod rodzicem, którego
  nie da się rozwiązać offline. Wtedy pasek stanu raz informuje, że uzupełnianie Maven
  jest wyłączone, i wymienia prawdopodobny pom oraz wiersz, na przykład *…prawdopodobnie
  dup/pom.xml (`<dependencies>` występuje dwa razy, wiersz 13)*; Dziennik aplikacji zawiera
  własny komunikat serwera.
- Gdy ten pom zostanie poprawiony (zapisany w Editorze albo poprawiony przez checkout lub inny
  edytor, w dowolnym folderze), Editora uruchamia ponownie serwer Maven tylko dla tego projektu,
  a jego otwarte pomy od razu przechodzą na nowy serwer. Serwer Maven każdego projektu
  zgłasza *Wczytano i gotowe* niezależnie.
- **XML: Zweryfikuj plik ponownie** ponownie weryfikuje pom.

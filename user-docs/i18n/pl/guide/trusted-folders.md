---
title: Zaufane foldery
description: "O co Editora pyta, zanim uruchomi własny kod folderu: budowanie, serwery języka wczytujące budowanie projektu i pobierane schematy."
source: e7f7f8f6cd7e
---

Część strony [Projekty, okna i pliki](/docs/workspace).

Otwarcie folderu nie uruchamia kodu, który z nim przyszedł. Kilka funkcji by to zrobiło, więc
każda czeka, aż zaufasz folderowi. Zaufanie to jedna lista, wspólna dla nich wszystkich:

| Zaufanie folderowi pozwala… | Do tego czasu |
| --- | --- |
| Uruchomić [budowanie Maven lub Gradle](#builds) (z wrapperem lub bez), w tym budowanie przed uruchamianiem i debugowaniem | Pierwsze budowanie pyta; odmowa oznacza brak budowania |
| Zastosować [zatwierdzone ustawienia](/docs/workspace#settings-a-project-can-commit) projektu (`.editora/settings.json`), w tym polecenia serwerów języka, polecenia budowania i ścieżki debugera | Obowiązują twoje własne ustawienia |
| Serwerom języka [wczytać budowanie projektu](/docs/lsp#servers-that-load-a-projects-build) lub jego własne pakiety (Java, Kotlin, Groovy, Scala, Rust, Ruby, C#, Clojure, Dart, Elixir, Astro, Terraform, PHP) | Java startuje bez budowania Maven lub Gradle; pozostałe czekają |
| [Serwerowi Maven dla `pom.xml`](/docs/xml#pomxml-and-the-maven-server) rozwiązywać rodziców, wtyczki i repozytoria | Plik pom jest edytowany ze zwykłym serwerem XML |
| Serwerowi XML pobrać schematy, które wskazuje plik (przy *Pobieraj schematy* ustawionym na *Tylko w zaufanych folderach*) | Żadne schematy nie są pobierane |
| [ESLint](/docs/javascript-typescript#eslint) wczytać konfigurację i wtyczki projektu, a Prettier lub Biome formatować | ESLint raz informuje, że nie działa; formater *Auto* używa serwera TypeScript, a jawny wybór Prettier lub Biome mówi, że wymaga zaufania |
| Uruchomić [obsługę odpowiedzi](/docs/http-client-scripts#response-handlers) pliku `.http` i odczytać [sekrety](/docs/http-client#secrets-and-trusted-folders) ze środowiska lub `.env` | Editora pyta przed pierwszym uruchomieniem |
| Uruchomić [automatyczne pobieranie w tle](/docs/git) Gita (również po tym, jak sam wykonasz tam fetch, pull lub push) | Brak pobierania w tle |
| Pythonowi użyć własnego [środowiska wirtualnego](/docs/python#the-python-interpreter) folderu (`.venv`, `venv`, …) dla Pyright, paska stanu, Doctor i formatowania: jego `python` to cokolwiek folder dostarcza | Python z twojego ustawienia lub z `PATH`; podpowiedź elementu paska stanu mówi, że środowisko folderu czeka na zaufanie. Interpreter wybrany przez ciebie jest używany w obu przypadkach |

Jedna rzecz celowo pozostaje poza tym: budowanie [Go](/docs/go) i `gopls` działają
bez zaufania, bo własne narzędzia Go nigdy nie wykonują kodu modułu podczas
budowania. [Sterowniki filtrów](/docs/git#what-runs-automatically) Gita, które
definiuje własny `.git/config` repozytorium (`git clone` nigdy go nie kopiuje, ale
rozpakowane archiwum może go przynieść), są opróżniane w odczytach Gita wykonywanych przez Editorę w tle,
dopóki nie zaufasz folderowi; twoje własne, takie jak Git LFS, działają jak zwykle.

Klient MCP nie może zaufać folderowi za ciebie: każde polecenie zaufania jest
[odrzucane dla agentów](/docs/mcp#plugins-and-trust).

## Budowanie

Budowanie Maven lub Gradle uruchamia kod, który znajduje się w repozytorium, a nie na
twoim komputerze: dostarczony wrapper (`./mvnw`, `./gradlew`), wtyczki i
rozszerzenia z pliku pom, pliki w `.mvn/`, każdy skrypt budowania Gradle. Repozytorium,
które tylko sklonowałeś i otworzyłeś, mogłoby wykonać własny kod przy pierwszym budowaniu,
z twoimi uprawnieniami, niezależnie od tego, czy dostarcza wrapper.

Editora najpierw pyta. **Pierwsze budowanie dowolnego rodzaju** w folderze, któremu nie
kazano jej ufać, pokazuje, co zostałoby uruchomione, i czeka: wrapper, współrzędne
wtyczek z pliku pom, pliki z `.mvn/`, skrypty Gradle oraz
nadpisanie polecenia budowania w `.editora/project.json`. Zaufanie jest zapamiętywane dla
folderu, który dostarcza wrapper, a w przeciwnym razie dla otwartego projektu, i **dziedziczone przez
podfoldery**, więc repozytorium wielomodułowe pyta raz, a moduł nigdy
po cichu nie obejmuje skryptu poziom wyżej. Domyślnie folder zawsze jest niezaufany,
także wtedy, gdy nie da się odczytać pliku zaufania. To samo pytanie poprzedza
*Wczytaj wszystkie zadania…* Gradle, budowanie przed uruchamianiem i debugowaniem oraz
zapasowe ustalanie classpath przez Maven.

![Okno dialogowe Budować w folderze java?: budowanie w tym folderze uruchamia kod dostarczony przez sam folder, wtyczki pom.xml, które zostałyby uruchomione, wymienione według współrzędnych, ostrzeżenie, że budowanie może odczytać, zmienić lub usunąć twoje pliki, ścieżka folderu oraz przyciski Anuluj i Zaufaj folderowi i uruchom](/screenshots/docs/trust-folder.png "Przed pierwszym budowaniem w folderze Editora wymienia, co zostałoby uruchomione, i pyta.")

Odmowa oznacza, że **żadne budowanie** się nie uruchomi. Editora nie przechodzi awaryjnie na
`mvn` ani `gradle` z twojego `PATH`, bo nie byłoby to bezpieczniejsze: wrogi `pom.xml` lub
`build.gradle` wykonuje kod także przez nie, ponieważ wtyczki budowania i skrypty Gradle
działają w tym samym procesie.

Pytają tylko budowania Maven i Gradle. Każde inne narzędzie budowania (npm, Cargo, Go) uruchamia
twój własny toolchain, a uruchamianie i debugowanie zawsze wywołują interpreter z `PATH`, więc
żadne z nich nie pyta. Pozostałe chronione funkcje z tabeli powyżej też nie
pytają: każda oferuje **Zaufaj folderowi** tam, gdzie ma to zastosowanie.

## Serwery języka i schematy

To samo zaufanie obejmuje serwery języka, które uruchamiają budowanie projektu, aby go wczytać:
w niezaufanym folderze jdtls dla Javy startuje bez budowania Maven lub Gradle,
a serwery Kotlin, Scala, Rust, Ruby, C# i Clojure czekają. Zobacz
[Serwery wczytujące budowanie projektu](/docs/lsp#servers-that-load-a-projects-build).

Obejmuje też dwie funkcje XML.
[Serwer Maven dla `pom.xml`](/docs/xml#pomxml-and-the-maven-server) rozwiązuje
rodziców, wtyczki i repozytoria wskazane w pliku pom i może uruchamiać ich kod, więc
`pom.xml` w niezaufanym folderze jest edytowany ze zwykłym serwerem XML, dopóki mu nie
zaufasz. Gdy [Pobieraj schematy](/docs/xml#xml-settings) pozostaje ustawione na *Tylko w
zaufanych folderach*, serwer XML pobiera schematy wskazane w pliku tylko w
zaufanym folderze. W każdym z tych przypadków plik oferuje **Zaufaj folderowi**, a
**Obszar roboczy: Zaufaj temu folderowi** w palecie ufa folderowi aktywnego pliku:
otwartemu projektowi, gdy plik się w nim znajduje, a w przeciwnym razie własnemu projektowi Maven pliku pom. Najpierw
pyta, z Anuluj jako przyciskiem domyślnym, i obejmuje także budowanie. Cofnięcie zaufania
folderowi znów je wyłącza.

Przejrzyj lub cofnij zaufanie w **Ustawienia → Zaawansowane → Zaufane foldery**, przyciskiem
**Cofnij** w nagłówku okna Maven lub Gradle (który pokazuje
*Zaufany* lub *Jeszcze niezaufany*) albo z palety przez
`workspace.manageTrust` i `workspace.revokeTrust`. Cofnięcie zaufania folderowi, który
nadal jest objęty zaufanym folderem nadrzędnym, mówi ci o tym, zamiast udawać cofnięcie,
które folder nadrzędny by unieważnił. Przycisk **Usuń wszystkie** na liście najpierw pyta i podaje, ile
folderów straci zaufanie.

Folder na [zdalnym hoście](/docs/remote) jest zaufany osobno: zaufanie
`/srv/app` na serwerze nie oznacza zaufania lokalnemu `/srv/app` ani odwrotnie.

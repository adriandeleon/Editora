---
title: Java
description: "Serwer języka Java i jego refaktoryzacje, projekty Java oraz debugowanie Javy: podmiana kodu na gorąco, wątki i debugowanie przez Maven lub Gradle."
source: 189317ad4854
---

Java dostaje analizę kodu od Eclipse JDT LS (`jdtls`), uruchamia z marginesu kompaktowy plik źródłowy, program jednoplikowy lub dowolną klasę główną i jest debugowana adapterem debugowania Javy. To, co wspólne dla wszystkich języków, opisują strony [serwerów języka](/docs/lsp), [uruchamiania](/docs/run-debug) i [debugowania](/docs/debugging); ta strona opisuje to, co swoiste dla Javy.

## Serwer języka

<a id="the-java-server-and-your-project"></a>

- **Niezaufane foldery.** W folderze, któremu nie zaufałeś, jdtls uruchamia się
  bez buildu Maven lub Gradle projektu, a plik informuje o tym przyciskiem
  **Zaufaj folderowi**; zobacz
  [Serwery, które wczytują build projektu](/docs/lsp#servers-that-load-a-projects-build).
- **Która wersja jdtls.** Instalacja pobiera jdtls **1.63.0**. [Doctor](/docs/doctor)
  podaje zainstalowaną wersję i ostrzega, gdy jest starsza, z przyciskiem
  [Aktualizuj…](/docs/doctor#update-for-servers-older-than-editoras),
  który instaluje 1.63.0 i ponownie uruchamia na niej serwer.
- **Który JDK.** Sam jdtls potrzebuje nowej Javy (25 dla jdtls 1.63, odczytanej z
  zainstalowanego jdtls) i dostaje taką, którą Editora znajdzie, nawet gdy `JAVA_HOME` jest
  starszy; gdy żadnej nie ma, informuje o tym, a wiersz jdtls w Doctor podaje Javę,
  na której działa, i jej wersję. Z dwóch JDK tej samej wersji projekt dostaje ten,
  który ma źródła, aby widać było nazwy parametrów i dokumentację JDK; gdy żaden JDK
  tej wersji ich nie ma, Doctor podaje, który pakiet je dodaje, odczytując JDK, którym
  kompiluje build (`<release>` wtyczki kompilatora, nadrzędny pom, zestaw narzędzi
  Gradle lub katalog wersji). Domyślny
  JDK dla Twoich projektów, na którym działa też Gradle, to Ustawienia → Narzędzia
  budowania → Domyślny JDK, w przeciwnym razie JDK polecenia `java` z twojego `PATH`, a dalej
  `JAVA_HOME`, a w ostateczności najnowszy zainstalowany JDK. Na tym JDK uruchamia się plik Java bez
  narzędzia budowania, więc jdtls buduje luźny plik lub zwykły folder dla
  Javy, która go uruchamia, a klasa JDK otwarta podczas debugowania pokazuje źródło
  tego JDK. Zmieniony Domyślny JDK od razu dociera do działającego jdtls; tylko Java,
  na której działa sam jdtls, czeka na **LSP: Uruchom ponownie serwer…** (lub ponowne
  uruchomienie wszystkich serwerów). Demony Gradle,
  które jdtls uruchamia na potrzeby importu, zatrzymują się po 10 minutach bezczynności.
- **Źródła bibliotek.** Otwarta klasa biblioteki Maven (na przykład przez Przejdź do
  definicji) dostaje swoje źródła, gdy repozytorium je ma: karta pokazuje prawdziwy kod
  z nazwami parametrów i Javadoc. Klasa, która ich nie ma, jest wyświetlana
  zdekompilowana, a jej karta informuje o tym dwoma przyciskami: **Pobierz źródła** szuka w
  Twoim repozytorium lokalnym i w Maven Central (którego wyszukiwarkę może zapytać po sumie
  kontrolnej pliku jar), a **Wybierz źródła…** dołącza plik `-sources.jar` lub
  zip z dysku, dla pliku jar z `lib/` lub artefaktu zainstalowanego tylko lokalnie.
  Paleta ma oba jako **LSP: Pobierz źródła biblioteki**
  (`lsp.downloadLibrarySources`) i **LSP: Wybierz źródła biblioteki…**
  (`lsp.attachLibrarySources`). Źródła biblioteki Gradle pochodzą z jej buildu,
  a klasa JDK bez źródeł oznacza JDK bez `src.zip` (zobacz Który JDK
  powyżej). Gdy biblioteka ma już źródła, każda otwarta karta z nią od razu je
  pokazuje. Aby z góry pobrać źródła wszystkich zależności, włącz Ustawienia → LSP →
  **Pobieraj źródła bibliotek przy imporcie projektu Java** (domyślnie wyłączone;
  tylko Maven) albo uruchom **Widok: Przełącz pobieranie źródeł bibliotek przy imporcie**
  (`view.toggleJavaDownloadSources`). Działa to od następnego importu; **LSP: Wyczyść obszar
  roboczy Javy i uruchom ponownie** stosuje to od razu. Gdy projekt Maven importuje się
  po raz pierwszy przy wyłączonej opcji, jego plik Java proponuje ją jeden raz (do czasu pobrania
  źródeł uzupełnianie pokazuje `arg0` dla parametrów metody biblioteki): **Pobierz źródła**
  włącza ją i importuje projekt od nowa; **Nie teraz** pozostawia ją wyłączoną.
- **Nieudany import podaje przyczynę.** Gdy jdtls nie może zaimportować projektu, pasek
  stanu podaje przyczynę, każdy z otwartych plików pokazuje **Nie sprawdzono**, a Problemy
  wyświetlają błędy samego pliku budowania. Dotyczy to buildu Gradle, który się nie uruchamia
  (na przykład pliku ustawień, który dołącza przez `include` nieistniejący folder), poma, który
  się nie parsuje, i poma, dla którego Maven nie potrafi zbudować modelu: zależności bez
  `<version>` czy rodzica, którego nie da się rozwiązać. Błąd dotyczący jednego modułu lub
  folderu jest podawany razem z nim, jak w **jdtls (app): projekt nie został zaimportowany**, a
  reszta projektu pozostaje sprawdzana. Moduł z
  `<packaging>pom</packaging>` zawierający źródła Java informuje, że Maven nie kompiluje żadnego
  z nich. Popraw plik budowania i zapisz go albo uruchom **LSP: Wczytaj ponownie konfigurację projektu**:
  projekt importuje się ponownie, po błędzie modelu poma z wyczyszczonym obszarem roboczym,
  a poprawka, która przyjdzie przez `git pull` lub z innego edytora, działa tak samo. Projekt,
  który importuje się z problemami buildu (zależnością Maven lub Gradle, której nie da się
  znaleźć), jest wczytywany i sprawdzany, a Problemy je wyświetlają. Plik celowo pominięty przez build
  (zagnieżdżony projekt przykładowy, `buildSrc`, wykluczone źródło)
  nie sprawia, że zdrowy projekt wygląda na zepsuty.
- **Folder projektu pozostaje czysty.** jdtls trzyma pliki Eclipse `.project`,
  `.classpath` i `.settings/` we własnym obszarze roboczym, a nie w Twoim projekcie.
- **Pliki budowania synchronizują się przy zapisie.** Zmiana w `pom.xml` lub `build.gradle` dociera
  do ścieżki klas po zapisaniu, także zmiana modułu w folderze, którego nigdy nie rozwinąłeś,
  i tak samo zmiana wprowadzona poza Editorą (`git pull`, przełączenie gałęzi).
- **Jeden serwer na build.** Pliki modułów jednego reaktora Maven lub buildu Gradle
  dzielą serwer nawet bez otwartego projektu. Zwykły folder plików `.java`
  z pakietami i bez pliku budowania dostaje właściwy folder źródłowy, gdy tylko
  otworzy się plik. Pliki Java zachowują serwer do 50 000 wierszy.
- **Styl kodu samego projektu.** Ustawienia importów IntelliJ w pliku projektu
  `.editorconfig` (`ij_java_imports_layout`,
  `ij_java_class_count_to_use_import_on_demand`,
  `ij_java_names_count_to_use_import_on_demand`) ustalają kolejność importów i to, kiedy
  importy stają się `*`. Profil formatera Eclipse, którym formatuje twój build
  (`<eclipse><file>` w Spotless lub `eclipse().configFile(…)`, a w przeciwnym razie
  `eclipse-formatter.xml` w katalogu głównym projektu), jest używany przez Formatuj dokument.
  Edycja profilu lub jego usunięcie działa bez ponownego uruchamiania serwera,
  także dla profilu trzymanego w `.settings` Eclipse lub w folderze `config`, a
  profil usunięty, gdy Editora była zamknięta, nie formatuje już po staremu.
  Projekt, który ma już folder `.settings` Eclipse, dostaje w nim ustawienia kompilatora
  jdtls (zmienia się zatwierdzony `org.eclipse.jdt.core.prefs`);
  projekt bez takiego folderu ich nie dostaje.
- **Lombok.** W projekcie, którego build deklaruje Lombok, jdtls działa z nim jako
  agentem, używając najnowszego pliku jar Lomboka, który jest już w twojej lokalnej pamięci
  podręcznej Maven lub Gradle, więc widzi składowe generowane przez Lombok. Gdy żaden nie został
  jeszcze pobrany, Editora proponuje pobranie Lomboka z Maven Central i ponownie uruchamia
  z nim serwer.
- **Analiza null.** W projekcie z adnotacjami null JSpecify, `javax.annotation`, Spring lub
  Eclipse jdtls sprawdza użycie `@Nullable` i `@NonNull`:
  dereferencję `@Nullable` lub zwracanie null tam, gdzie zadeklarowano
  `@NonNull`. Nie zgłasza niczego w kodzie, którego projekt sam nie oznacza adnotacjami:
  wartość z JDK lub biblioteki nie jest „unchecked conversion”, a
  nadpisanie nieoznaczonej metody biblioteki (`Application.start(Stage)`) w pakiecie
  `@NullMarked` nie jest „illegal redefinition”, tak jak w NullAway.
- **Świeży start.** **LSP: Wyczyść obszar roboczy Javy i uruchom ponownie**
  (`lsp.cleanJavaWorkspace`) usuwa indeks jdtls projektu i wyliczoną przez niego
  ścieżkę klas, a potem ponownie importuje projekt: to lekarstwo na nieaktualny
  lub uszkodzony indeks.

![Shelf.java z kursorem w wierszu z błędnym typem i otwartą przy kursorze listą akcji kodu: dwa wiersze Fix, Change type of label to double i Change type of total to String, a potem wiersz Assist, Add final modifier for label, każdy opisany słowami](/screenshots/docs/lsp-code-actions.png "Akcje kodu otwarte przy kursorze: najpierw poprawki, potem asysty i refaktoryzacje.")

### Refaktoryzacje Javy, które zadają pytanie

Trzy refaktoryzacje w menu Akcje kodu potrzebują czegoś więcej niż pozycji kursora,
więc każda z nich pyta przed uruchomieniem. Wymagają serwera języka Java.

**Przenieś** (Move) zależy od tego, na czym stoi kursor:

| Na | Przenosi do |
| --- | --- |
| Klasie | innego pakietu wybranego z listy |
| Klasie zagnieżdżonej | jej własnego nowego pliku lub innej klasy |
| Składowej statycznej | innej klasy |
| Metodzie instancji | jednego z jej parametrów lub pól |

Przenoszenie klasy wyświetla pakiety jej własnych folderów źródłowych (dla klasy w kodzie
głównym: tylko pakiety główne) i kończy listę pozycją **Nowy pakiet…**: wpisz pakiet, który jeszcze nie istnieje, a jego folder
zostanie utworzony w bieżącym folderze źródłowym. Przeniesienie metody instancji, w którym jdtls
znajdzie problemy, najpierw je pokazuje i przenosi tylko wtedy, gdy będziesz kontynuować.

**Wyodrębnij interfejs** (Extract Interface) pokazuje metody klasy jako listę pól wyboru, a potem pyta
o nazwę interfejsu i jego pakiet.

**Zmień sygnaturę** przedstawia sygnaturę metody jako jeden wiersz tekstu do
edycji:

```java
public String greet(Helper helper, int n)
```

W tym wierszu możesz zmienić nazwę metody, jej widoczność lub typ zwracany
oraz zmieniać kolejność, nazwy i typy parametrów albo je usuwać. Aby **dodać** parametr, zapisz
go jako `type name = value`; wartość to to, co przekazują dla niego istniejące wywołania:

```java
public String greet(Helper helper, int n, boolean loud = false)
```

Wiersz, którego nie da się odczytać jako sygnatury metody, jest odrzucany i nic się nie
zmienia. Gdy Zmień sygnaturę lub Przenieś zmienia inne pliki, są one najpierw wyświetlane
zaznaczone, tak jak przy [zmianie nazwy](/docs/lsp-editing#rename-preview), a plik, który odznaczysz,
pozostaje nietknięty.

### Asysty dostępne tylko w Javie

**Wklejony kod sam dodaje importy.** Wklej fragment do pliku Java, a serwer
zostanie zapytany, jakich importów potrzebuje wklejony tekst; zostaną one dodane za ciebie, i to
tylko dla nazw, których wklejony tekst używa. Potrafi to tylko
serwer języka, bo wymaga to rozwiązywania typów. Odpowiedź, która
przegrała wyścig z Twoim pisaniem, jest odrzucana, a nie stosowana do tekstu, dla którego nie
została obliczona. W mapie klawiszy Emacs wklejenie (`C-y`) i każde `M-y` dostają importy
potrzebne ich tekstowi, każdy wpis kill ring wraz z plikiem, z którego go wycięto, a `M-y`
działa dalej po dodaniu tych importów.

**Wklejanie do ciągu znaków dodaje znaki ucieczki.** Wklejony między cudzysłowy ciągu
znaków Java tekst `C:\temp "x"` staje się `C:\\temp \"x\"`, a wklejone wiersze stają się
połączonymi ciągami, z których każdy kończy się `\n`. Tekst skopiowany z wnętrza literału
ciągu wkleja się bez zmian, bo jest już zabezpieczony. W bloku tekstowym zabezpieczane są tylko ukośniki odwrotne (i
`"""`), a w literale znakowym jego ukośnik odwrotny i apostrof. Jedno Cofnij wycofuje
wklejenie.

**Inteligentne umieszczanie średnika.** Wpisanie `;` w środku wyrażenia umieszcza go
na końcu instrukcji: `compute(1, 2|)` staje się `compute(1, 2);|`. Średnik
nigdy nie jest wstrzymywany w oczekiwaniu na serwer, bo wtedy naciśnięcie klawisza
czekałoby na odpowiedź. Pojawia się tam, gdzie go wpisałeś, i przesuwa się później,
jeśli serwer się nie zgadza, jako jeden krok cofania. Jeśli piszesz dalej (bardzo
częste `;`, a potem Enter), dokument wyprzedził już odpowiedź, więc
poprawka jest pomijana, a nie stosowana z opóźnieniem.

Obie wymagają działającego serwera języka Java. Importy wklejonego kodu są **domyślnie
włączone**; inteligentne umieszczanie średnika jest **domyślnie wyłączone**. Każdą z nich
przełączysz w Ustawienia → Uzupełnianie kodu albo przez `view.togglePasteImports` i
`view.toggleSmartSemicolon`.

**Ponowne wcinanie podczas pisania** robi to samo przy `;`, `}` i Enter. Dotyczy tylko
wcięć, nigdy nie przeformatowuje wiersza pod Tobą, a lokalne automatyczne wcinanie nadal
działa pierwsze, więc nic nie wydaje się wolniejsze, a serwer poprawia tylko przypadki, w których
heurystyka się myli. Domyślnie wyłączone: włącz je w Ustawienia → Uzupełnianie kodu lub
przez `view.toggleOnTypeFormatting`.

**Javadoc dla deklaracji poniżej.** Wpisanie `/**` nad metodą lub klasą
zamyka komentarz i proponuje szablon serwera **Javadoc comment** ze
znacznikami `@param`, `@return` i `@throws` dla tej deklaracji. Naciśnięcie zamiast tego Enter
dzieli komentarz jak zwykle.

**Porządkowanie importów i formatowanie przy zapisie.** **Porządkuj importy przy zapisie (Java)** i
**Formatuj przy zapisie (Java)** w Ustawienia → Uzupełnianie kodu → Funkcje serwera
języka porządkują plik Java po jego zapisaniu i zapisują go ponownie, jeśli to go
zmieniło, tak jak Actions on Save w IntelliJ. Obie są domyślnie wyłączone. Automatyczny zapis nigdy
ich nie uruchamia, bo porządkowanie importów w trakcie pisania usunęłoby import, który
właśnie dodałeś, a niejednoznaczny import jest pomijany, zamiast o niego pytać. Gdy
Uporządkuj importy pyta cię, którą klasę zaimportować, zapis nie uruchamia żadnej z nich,
więc twoja odpowiedź nadal obowiązuje.

**Czyszczenie kodu.** **Kod → Wyczyść plik** stosuje czyszczenia jdtls zaznaczone
w **Czyszczenie kodu Java → Wybierz czyszczenia…** na tej samej stronie Ustawień: dodanie `@Override`
i `@Deprecated`, usunięcie zbędnych modyfikatorów i wywołań `super()`, kwalifikowanie
składowych, dodanie `final`, użycie `instanceof` z dopasowaniem wzorca, wyrażeń switch,
lambd, try-with-resources i bloków tekstowych i inne (w sumie 19). Pierwsze
cztery są domyślnie włączone; pozostałe przepisują kod, więc wybór należy do ciebie.
**Czyść przy zapisie (Java)** uruchamia je po jawnym zapisie, przed porządkowaniem
importów i formatowaniem.

## Uruchamianie

**Plik: Uruchom** (`file.run`: `C-c r` w mapie klawiszy Emacs, Ctrl+Shift+B (⌘⇧B w macOS) w VS Code) uruchamia kompaktowy plik
źródłowy, program jednoplikowy (`java File.java`) lub skrypt z linią shebang `java --source`. W projekcie Maven lub Gradle każda metoda `main` dostaje ▶ na marginesie i
uruchamia się ze ścieżką klas projektu. Aplikacja JavaFX też się uruchamia: jej pliki jar
JavaFX trafiają na ścieżkę modułów z `--add-modules`, tak jak umieszcza je `javafx:run`,
chyba że opcje VM konfiguracji już ustawiają `--module-path` lub
`--add-modules`. Robią to zarówno Uruchom, jak i Debuguj. Przy JavaFX 24 lub nowszym nadaje też
modułom JavaFX, które wczytują kod natywny, `--enable-native-access`, więc
JDK 24 i nowsze nie wypisują przy każdym uruchomieniu ostrzeżenia „restricted method”. Zobacz
[Uruchamianie plików](/docs/run-debug#running-files) i
[Uruchamianie klasy głównej projektu](/docs/run-debug#running-a-projects-main-class).

## Testy

Testy JUnit w projekcie Maven lub Gradle dostają ▶ na marginesie przy każdym teście
i klasie testowej. **Uruchom test przy kursorze** (`test.runAtCaret`) uruchamia test, w którym stoi
kursor, przez narzędzie budowania, a wyniki trafiają do Wyników testów; zobacz
[Uruchamianie testów](/docs/test-runner). Testy, które uruchamiają kontenery przez Testcontainers,
działają tak samo, jeśli dostępny jest Docker lub Podman; zobacz
[Testcontainers](/docs/test-runner#testcontainers).

![Okno narzędzi Wyniki testów po uruchomieniu Maven: zaliczone 9 z 9 testów z pełnym zielonym paskiem i 2.0 s, pole filtra, drzewo metod ShelfTest, każda z ptaszkiem i czasem, oraz podsumowanie uruchomienia po prawej: 9 passed, 0 failed, 0 skipped](/screenshots/docs/test-results.png "Wyniki testów po uruchomieniu testów Maven: liczniki w nagłówku, każdy test w drzewie.")

## Debugowanie

Kompaktowe źródła `.java` i pliki Java bez rozszerzenia z linią shebang `--source 25+` można
debugować z punktami przerwania, pracą krokową i zmiennymi lokalnymi. Editora mapuje
punkty przerwania i ramki stosu na oryginalny plik i usuwa swoje tymczasowe
skompilowane pliki po zakończeniu sesji. Debugowanie Javy wymaga serwera języka Java
i adaptera debugowania opisanych poniżej. W folderze, któremu nie
[zaufałeś](/docs/trusted-folders), serwer języka Java działa
bez buildu Maven lub Gradle projektu, więc zaufaj folderowi przed
debugowaniem kodu projektu.

Testy JUnit debuguje się z ich ikony na marginesie, przez *Debuguj test przy kursorze* lub
przez Debuguj w pliku testów (zobacz [Rozpoczynanie sesji Java](#starting-a-java-session)),
łącznie z testami w klasach `@Nested`; zobacz
[Uruchamianie testów](/docs/test-runner).

### Rozpoczynanie sesji Java

**Debuguj** w pliku Java debuguje własną metodę `main` tego pliku. Gdy plik nie ma
`main`, a jego folder ma jedną klasę główną, Debuguj uruchamia tę klasę, a
konsola debugowania podaje, który program działa. ▶ Debuguj na marginesie i Debuguj na pliku
używają zapisanej [konfiguracji uruchomienia](/docs/run-debug#run-configurations), która wskazuje tę samą
klasę, więc obowiązują jej argumenty, opcje VM, środowisko, katalog roboczy i JDK,
tak jak przy ▶ Uruchom. Przed uruchomieniem Javy Editora zapisuje każdy niezapisany
plik Java projektu.

W pliku testów JUnit projektu Maven lub Gradle Debuguj debuguje test przy
kursorze lub całą klasę, gdy kursor jest poza testem, tak jak Debuguj test.
Kursor na adnotacjach testu, takich jak `@Test`, liczy się jako kursor w tym
teście. Plik z własną metodą `main` jest zamiast tego uruchamiany jako program.

W projekcie Maven lub Gradle Debuguj najpierw buduje, więc program uruchamia kod,
który widzisz. Debuguj na pliku buduje projekt serwerem języka Java: jeśli
ten build znajdzie błędy kompilacji, nic nie zostaje uruchomione, konsola debugowania wyświetla
błędy jako linki do ich wierszy (ze ścieżkami względnymi wobec projektu), pasek
stanu podaje ich liczbę, a okno Debugowanie pokazuje „Nie uruchomiono: budowanie nie
powiodło się”. Jeśli nie udało się zaimportować projektu, konsola informuje o tym
zamiast tego; gdy jego błędy wymieniają wersję Javy, wybierz inny Domyślny JDK w
**Ustawienia → Narzędzia budowania**. Jeśli build nie może się uruchomić, program i tak startuje,
a konsola ostrzega, gdy brakuje pliku klasy lub jest on starszy niż jego
źródło.

*Debugowanie: Debuguj klasę main…* i Debuguj na zapisanej konfiguracji kompilują narzędziem
budowania, gdy włączone jest **Buduj przed uruchomieniem i debugowaniem** (domyślnie): Maven `compile`,
lub `test-compile` dla klasy w `src/test`; Gradle `compileJava` lub
`compileTestJava`. Build działa w konsoli debugowania, przez ten sam Maven
lub Gradle, który uruchamia drzewo zadań, a nieudany build przerywa uruchomienie. Przy
wyłączonym ustawieniu budują serwerem języka Java, tak jak Debuguj na pliku.
W projekcie Gradle serwer języka Java buduje też po Gradle, ponieważ
program działa z plików klas, które on zapisuje, więc program uruchamia kod,
który edytowałeś. Demon Gradle uruchomiony przez ten build zatrzymuje się po 10 minutach
bez pracy. Zatrzymaj podczas któregokolwiek z buildów anuluje uruchomienie. Konfiguracja uruchomienia
z [krokiem przed uruchomieniem](/docs/run-debug#a-step-before-the-launch) używa zamiast tego tego kroku jako swojego
buildu. Krok konfiguracji Java działa w katalogu głównym projektu, niezależnie od
katalogu roboczego konfiguracji.

Klasę z wierszem `package` w folderze, który nie ma `pom.xml` ani buildu Gradle,
też można debugować, a taka klasa ma w menu kontekstowym edytora **Debuguj plik**.
W oknie projektu dla takiego folderu działają *Debugowanie: Debuguj klasę main…* i
Debuguj na zapisanej konfiguracji Java, a program działa w katalogu głównym
projektu.

Luźny plik `.java` lub folder projektu bez Maven czy Gradle jest budowany przez
serwer języka Java przed każdym Debuguj, więc program zawsze uruchamia
zapisany kod. Gdy ten build zgłasza błędy lub nie może się uruchomić (folder z
kilkoma pakietami może przerastać to, co serwer języka ustali bez
narzędzia budowania), Editora kompiluje plik przez `javac` z katalogu głównego źródeł, który wskazuje jego wiersz
`package`. `javac` kompiluje tylko kod, którego używa program, więc tylko
błędy w nim zatrzymują uruchomienie; są wyświetlane w konsoli debugowania jak w projekcie
Maven; zepsuty plik, którego program nigdy nie używa, lub test JUnit bez JUnit
tego nie robi. Kod, który się nie kompiluje, nigdy się nie uruchamia. Krok przed
uruchomieniem konfiguracji działa pierwszy, a build po nim. Program działa na
Domyślnym JDK, a w przeciwnym razie na `java` z twojego `PATH` (zobacz
[Na jakim środowisku uruchomieniowym działa program](/docs/run-debug#which-runtime-a-program-runs-under)).
Gdy folder Domyślnego JDK już nie istnieje, konsola debugowania informuje o tym, a
program uruchamia `java` z twojego `PATH`. Kompaktowy plik źródłowy jest zawsze
kompilowany przez `javac`.

Gdy serwer języka buduje przed uruchomieniem, okno Debugowanie pokazuje
*Budowanie…* od chwili naciśnięcia Debuguj, a Zatrzymaj anuluje uruchomienie.

**Start / Kontynuuj** (i zielony ▶ okna Debugowanie), **Debuguj plik** w
menu kontekstowym edytora oraz Debuguj test wykonują jedno sprawdzenie przed uruchomieniem.
Start / Kontynuuj na wstrzymanej sesji ją wznawia. Dla innego pliku sesja,
która jest wstrzymana, działa lub jeszcze się uruchamia (buduje, kompiluje, czeka na
start testu lub czeka, aż wybierzesz klasę główną), jest zastępowana dopiero
po twojej zgodzie, na przykład na pytanie *Main.java jest wstrzymany w debugerze. Zatrzymać go
i zamiast niego debugować App.java?* Dla tego samego pliku pasek stanu informuje, że jest on
już debugowany i czy działa, jest wstrzymany, czy jeszcze się uruchamia. Esc
w oknie wyboru klasy głównej anuluje uruchomienie.

**Debugowanie: Dołącz do uruchomionego programu…** (`debug.attach`) w pliku Java dołącza
do maszyny JVM nasłuchującej debugera. Za pierwszym razem w projekcie pyta o
`host:port`, proponując `localhost:5005`. Potem wyświetla adresy, do których ten
projekt się dołączał, najwyżej osiem, od najnowszego, następnie **Inny
adres…**, który pyta o adres, proponując ostatni, a na końcu
**Program na tym komputerze…**, który otwiera
[Dołącz do procesu](/docs/debugging-sessions#attach-to-process). Lista jest przechowywana
z projektem, więc jest dostępna po ponownym uruchomieniu. Gdy pod
adresem nic nie nasłuchuje, konsola debugowania pokazuje opcję `-agentlib:jdwp`, która uruchamia maszynę JVM
nasłuchującą na nim.

**Debugowanie: Dołącz ponownie** (`debug.reattach`, `C-c C-d S-a`) dołącza ponownie do
adresu, do którego ten projekt dołączył ostatnio, bez pytania. Przed pierwszym dołączeniem
pasek stanu podpowiada, by użyć Dołącz do uruchomionego programu. Dołącz ponownie jest w
**Uruchom ▸ Uruchom i dołącz**.

Gdy debugowania Javy nie da się uruchomić, pasek stanu podaje brakujący
element: LSP jest wyłączone, serwer języka Java jest wyłączony albo nie znaleziono jdtls lub
java-debug. Karta Java w **Ustawienia → Debugowanie** ma
przycisk **Zainstaluj…** dla tego, czego brakuje.

### Praca krokowa w kodzie Java

Wejdź do pomija klasy JDK (`java.*`, `javax.*`, `jdk.*`, `sun.*`, `com.sun.*`
i kilka innych) oraz metody syntetyczne, a zmienne ramki obejmują pola statyczne
jej klasy. Każde z tych zachowań możesz wyłączyć na karcie Java w
**Ustawienia → Debugowanie**: **Wejdź do pomija klasy JDK i metody syntetyczne**
i **Pokaż pola statyczne w zmiennych**. Aby Wejdź do przeskakiwało też twoje własne klasy lub
klasy biblioteki, dodaj je do [Nie wchodź do](/docs/debugging-values#dont-step-into).

Gdy mimo to wejdziesz do kodu JDK lub biblioteki albo klikniesz taką ramkę na
stosie wywołań, jej źródło otworzy się w karcie tylko do odczytu. Zatrzymanie na punkcie przerwania,
Wstrzymaj lub wyjątek nadal wybiera najbliższą ramkę twojego własnego kodu.

**Debugowanie: Inteligentne wejdź do…** (`C-c C-d s`, także w Uruchom ▸ Krokowanie) wyświetla
wywołania w bieżącym wierszu w kolejności ich wykonania, na przykład `twice(1)`,
`twice(2)` i `add(twice(1), twice(2))`. Wybierz jedno, aby do niego wejść. W wierszu
z jednym wywołaniem wchodzi do niego od razu. Lista zamyka się, gdy program
rusza dalej.

**Debugowanie: Uruchom ramkę ponownie** (`C-c C-d f`, menu kontekstowe stosu wywołań lub
Uruchom ▸ Krokowanie) uruchamia ponownie metodę wybranej ramki od jej pierwszego wiersza
i tam się zatrzymuje. Na najniższej ramce jest wyszarzone.

Jeśli połączenie z debugerem zostanie utracone, Editora natychmiast kończy program i
informuje o tym w konsoli debugowania i na pasku stanu.

![Shelf.java wstrzymany w wierszu 52 w checkout, z total, subtotal i item.name() przypiętymi do wiersza 54, zamykającej klamry pętli, który pokazuje ◆ total = 4.560000 · subtotal = 8.250000 · item.name() = "Notebook", a poniżej okno Debugowanie ze stosem wywołań i Zmiennymi](/screenshots/docs/debug-pinned-values.png "Trzy wartości przypięte do jednego wiersza, obliczane przy zatrzymaniu.")

### Wątki w programie Java

**Wstrzymaj** zatrzymuje cały program Java: wstrzymany zostaje każdy wątek, a nie tylko
ten na ekranie. **Kontynuuj** po Wstrzymaj wznawia wszystkie wątki. Krok między
nimi uruchamia tylko wątek, w którym wykonujesz krok, a następne Kontynuuj nadal wznawia
wszystkie.

Domyślnie punkt przerwania, wyjątek lub krok zatrzymuje tylko wątek, który
na niego trafił, a pozostałe wątki programu działają dalej. Aby zatrzymać wszystkie, włącz
**Wstrzymuj wszystkie wątki, gdy jeden się zatrzyma** na karcie Java w **Ustawienia →
Debugowanie** (domyślnie wyłączone). Kontynuuj wznawia wtedy wszystkie wątki. Ustawienie
zaczyna działać od następnej sesji debugowania.

Aby wstrzymać lub wznowić jeden wątek, a pozostałe zostawić bez zmian, użyj
[widoku Wątki](/docs/debugging-threads#threads-view).

### Edycja w trakcie sesji

Działający program zachowuje kod, z którym został uruchomiony. Gdy edytujesz plik
w trakcie sesji, Editora dopasowuje punkty przerwania i wiersz zatrzymania do kodu,
który wykonuje program, więc pozostają one we właściwych wierszach. Przy zatrzymaniu w edytowanym pliku
pasek stanu informuje, że program nadal wykonuje kod, z którym został uruchomiony.
Punkt przerwania w wierszu, który zmieniasz w miejscu, ponownie wcinasz lub obejmujesz blokiem (takim jak
`if`), nadal działa i tam zatrzymuje; gdy podzielisz wiersz na dwa,
punkt przerwania zostaje w jego pierwszej połowie. Punkt przerwania w wierszu dodanym w trakcie
sesji jest zachowywany, a jego podpowiedź informuje, że zacznie działać w następnej
sesji. Aby uruchomić nowy kod, uruchom sesję ponownie albo pozwól, by
[podmiana kodu na gorąco](#hot-code-replace) wczytała zmianę w treści metody.

### Podmiana kodu na gorąco

W trakcie sesji Java zapisanie pliku `.java` wczytuje zmianę do działającego
programu bez ponownego uruchamiania. Editora buduje projekt serwerem
języka Java i wysyła zmienione klasy do programu. Konsola
debugowania i pasek stanu podają, które klasy zostały zastąpione, lub dlaczego nic
nie zostało zastąpione:

- projekt ma błędy kompilacji: popraw je i zapisz ponownie;
- program odrzucił zmianę, z podaniem przyczyny. Zmianę w treści metody
  można wczytać; zmiana taka jak dodanie lub usunięcie metody czy pola wymaga
  ponownego uruchomienia i konsola Ci o tym mówi;
- w przypadku pliku bez Maven ani Gradle program działa na starszej Javie niż ta,
  dla której zbudowano kod („the program runs Java N, but the code was built for
  Java M”): wybierz JDK programu jako Domyślny JDK w **Ustawienia → Narzędzia
  budowania** lub uruchom sesję ponownie;
- serwerowi języka Java nie udało się zbudować projektu;
- sesja wykonuje klasy skompilowane przez `javac`, ponieważ serwer języka Java
  nie może zbudować folderu: uruchom sesję ponownie, aby wykonać swoje zmiany;
- program już wykonuje ten kod.

Zmiana w metodzie, która działa w chwili zapisu, też jest stosowana. Ta metoda
kontynuuje ze starym kodem, dopóki nie zwróci, a jej ramka na stosie wywołań
pokazuje „stary kod (zastąpiony w trakcie działania)”. Aby uruchomić ją ponownie z nowym kodem,
wybierz jej ramkę i użyj **Debugowanie: Uruchom ramkę ponownie**. Pierwsza metoda
wątku, taka jak `main`, nie ma wywołującego, który mógłby ją uruchomić ponownie, więc zachowuje stary kod
do ponownego uruchomienia programu, a konsola o tym informuje.

Kiedy to następuje, wybierasz w **Stosuj zmiany kodu w uruchomionym programie Java**
na karcie Java w **Ustawienia → Debugowanie**:

| Wybór | Co robi zapis |
| --- | --- |
| **Przy zapisie** (domyślnie) | wczytuje zmianę, gdy sam zapisujesz plik; automatyczny zapis tego nie robi |
| **Tylko przez Debugowanie: Zastosuj zmiany kodu** | pokazuje wskazówkę na pasku stanu; uruchom **Debugowanie: Zastosuj zmiany kodu** (`C-c C-d h`, Uruchom ▸ Debugger), aby wczytać zapisane zmiany |
| **Nigdy** | nic; Debugowanie: Zastosuj zmiany kodu informuje, że funkcja jest wyłączona |

Debugowanie: Zastosuj zmiany kodu wczytuje tylko to, co zapisane. Gdy aktywna karta Java
ma niezapisane zmiany, konsola o tym informuje.

Podmiana kodu na gorąco działa też w sesji dołączonej oraz w sesjach Debuguj test i Debuguj
przez narzędzie budowania. Tam program wykonuje klasy skompilowane przez twoje narzędzie
budowania, więc może zostać odrzucona zmiana, którą przyjęłaby sesja uruchomiona przez Editorę;
konsola każe wtedy uruchomić ponownie.

## Debugowanie przez narzędzie budowania

Niektóre aplikacje mają być uruchamiane przez narzędzie budowania, a nie przez samo
polecenie `java`. **Debugowanie: Debuguj przez narzędzie budowania** (`debug.viaBuild`) uruchamia
aplikację we wstrzymanej maszynie JVM przez Gradle (`run` lub `bootRun`) albo, w projekcie Spring
Boot Maven, przez `spring-boot:run` z agentem JDWP. Editora
obserwuje wyjście buildu w poszukiwaniu komunikatu JDWP i dołącza debuger, gdy
aplikacja nasłuchuje. Uzupełnia to *Debugowanie: Debuguj klasę main…*, które używa serwera
języka; zwykła metoda `main` w Maven nie ma jednolitego mechanizmu debugowania przez narzędzie budowania, więc tam użyj
*Debugowanie: Debuguj klasę main…*. Dwa przypadki są sygnalizowane na pasku stanu:
`spring-boot-maven-plugin`, którego konfiguracja ustawia własne `<jvmArguments>`,
zastępuje agenta debugowania przekazywanego przez Editorę, więc uruchomienie od razu ostrzega, a
build, który po 45 sekundach nadal działa bez komunikatu, informuje, że aplikacja mogła
wystartować bez agenta, i wskazuje *Debugowanie: Debuguj klasę main…* lub konfigurację
wtyczki.

W przypadku [Debuguj test](/docs/test-runner) i Debuguj przez narzędzie budowania, w
Maven i w Gradle, każda maszyna JVM uruchomiona przez build nasłuchuje na wolnym porcie, więc
zajęty port 5005 nie przeszkadza. Gradle i `spring-boot:run` wypisują
komunikat JDWP, z którego Editora odczytuje port. Maszyna JVM testów Maven działa inaczej:
Surefire 3 wypisuje ten komunikat dopiero po wykonaniu testu, więc Editora sama wybiera
port, przekazuje go w `-Dmaven.surefire.debug` i dołącza, gdy tylko
rozwidlony proces zacznie nasłuchiwać; jedyny wiersz „Debugger failed to attach: handshake failed”,
który wypisuje JVM, to sprawdzenie portu przez Editorę, a nie błąd. W Gradle Editora
przekazuje skrypt inicjalizacyjny, który dodaje agenta debugowania do
zadania `test`, `run` lub `bootRun`. Build Gradle działający na innej
maszynie używa zamiast tego `--debug-jvm` i stałego portu 5005. Gdy uruchomienie startuje
kilka maszyn JVM, na przykład rozwidlone maszyny JVM testów, Editora dołącza do każdej po kolei,
gdy kończy się sesja przed nią. **Zatrzymaj** w
takiej sesji kończy też uruchomienie testów lub buildu, które uruchomiło maszynę JVM, razem ze wszystkimi
maszynami JVM, które jeszcze czekają.

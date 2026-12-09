---
title: Najczęstsze pytania
description: "Licencja, telemetria, platformy, podpisywanie, funkcje domyślnie włączone, narzędzia zewnętrzne, szybkość uruchamiania i dostosowywanie."
source: c922200a798d
---

## Czy Editora jest darmowa i otwartoźródłowa?

Tak, jest darmowa i wydana na licencji MIT. Kod źródłowy jest na
[GitHub](https://github.com/adriandeleon/Editora).

## Czy łączy się z serwerem producenta lub zbiera telemetrię?

Nie ma kont, telemetrii, analityki ani wysyłania raportów o awariach (raport o
problemie to plik, który sam decydujesz się dołączyć). Nic o Tobie ani o Twoim
kodzie nie jest zbierane. Oto wszystko, co sama Editora wysyła przez sieć:

- **Sprawdzanie aktualizacji.** Przy pierwszym uruchomieniu strona powitalna
  pyta, czy sprawdzać nowe wersje, i nic nie jest wysyłane, dopóki nie
  odpowiesz. Jeśli odpowiesz tak, kilka sekund po uruchomieniu i najwyżej raz
  dziennie Editora pyta API GitHub, czy istnieje nowsze wydanie. Zapytanie nie
  zawiera niczego o Tobie ani o Twoich plikach; GitHub widzi Twój adres IP, jak
  przy każdym żądaniu, oraz wersję Editory w nagłówku User-Agent. To pole
  wyboru w **Ustawienia → Zaawansowane → Aktualizacje**; możesz też uruchomić
  program z `-Deditora.updateCheck=off`. **O programie Editora** pokazuje
  odpowiedź pod numerem wersji, czas ostatniego sprawdzenia i link **Sprawdź
  teraz**.
- **GitHub, przez Twoje własne `gh`.** Gdy [GitHub CLI](/docs/github) jest
  zainstalowane i zalogowane, otwarcie repozytorium GitHub wyświetla jego pull
  requesty, zgłoszenia i uruchomienia przepływów pracy oraz kontrole gałęzi, na
  której jesteś, przy użyciu Twoich danych logowania `gh` i wyłącznie do
  GitHub. Wyłącz **GitHub** w Ustawieniach, aby to zatrzymać.
- **To, o co prosi folder, któremu zaufałeś.** Gdy [zaufasz folderowi](/docs/trusted-folders),
  jego budowanie Maven lub Gradle i serwery języka, które je ładują, pobierają
  zależności projektu, a serwer XML pobiera schematy wskazane przez plik
  (Ustawienia → LSP → XML: *Pobieraj schematy*).
- **To, co klikasz.** Instalowanie serwera języka lub debugera, **Sprawdź nowsze
  wersje** w Doctor, **Aktualizuj wersje** w Maven, zdalne obrazy w podglądzie
  Markdown (najpierw pyta), rejestr wtyczek i wszystko, co uruchamiasz.
- **Funkcje AI**, które są domyślnie wyłączone. Jeśli je włączysz, tekst, na
  którym działasz, jest wysyłany do skonfigurowanego przez Ciebie punktu
  końcowego (lokalnego modelu lub dostawcy, dla którego podajesz klucz). Tak
  działa ta funkcja i jest to jedyna część Editory, która przesyła Twój kod,
  dlatego pozostaje opcjonalna.

Narzędzia, które Editora uruchamia za Ciebie (uruchomienia, budowania, terminal,
serwery języka), to Twoje własne programy. .NET SDK i PowerShell otrzymują
polecenie rezygnacji z telemetrii (`DOTNET_CLI_TELEMETRY_OPTOUT=1`,
`POWERSHELL_TELEMETRY_OPTOUT=1`), chyba że sam ustawisz te zmienne; każde inne
narzędzie zachowuje własne ustawienia.

[Synchronizacja ustawień](/docs/settings-sync), także domyślnie wyłączona,
wysyła Twoje fragmenty kodu, skróty tekstowe, szablony, słownik i zmienione
skróty klawiszowe do repozytorium Git, które wskażesz i które należy do Ciebie,
i nigdzie indziej.

Zainstalowane wtyczki działają z pełnym dostępem i mogą robić własne rzeczy
(zobacz niżej).

## Jakie platformy są obsługiwane?

macOS (Intel i Apple Silicon), Windows (x64) i Linux (x64 i arm64).
Windows na ARM uruchamia instalator x64 w emulacji.

## Czy muszę mieć zainstalowaną Javę?

Nie dla zwykłych instalatorów platformowych; zawierają własne środowisko
uruchomieniowe Java. Przenośny fat jar wymaga JDK 25 (`java -jar`).

Uruchamianie własnego kodu Java wymaga JDK, ale niekoniecznie JDK 25. Program w
jednym pliku, którego `main` jest `public`, działa na JDK 11 lub nowszym;
kompaktowy plik źródłowy (`void main` na najwyższym poziomie) lub `main`, które
nie jest `public`, wymaga JDK 25. Projekt może wskazać własny JDK (w
`.jkit.toml`, `.sdkmanrc` i podobnych); w przeciwnym razie Editora używa
ustawienia Domyślny JDK w **Ustawienia → Narzędzia budowania**, a w ostateczności
`java` z Twojego `PATH`. Zobacz
[Uruchamianie programów](/docs/run-debug#running-files) i
[JDK projektu](/docs/build-tools#the-projects-jdk-maven-gradle-sbt-and-graalvm).

## Instalator mówi, że pochodzi od niezidentyfikowanego dewelopera.

To instalator Windows, który nie jest podpisany. SmartScreen blokuje `.msi`,
dopóki na to nie zezwolisz, a następujący po nim monit administratora (instaluje
dla wszystkich użytkowników) podaje wydawcę jako *Nieznany*. Kroki opisano w
[Rozwiązywaniu problemów](/docs/troubleshooting#a-launcher-is-blocked-on-first-run).

Aplikacja macOS jest podpisana i poświadczona notarialnie przez Apple: macOS
pyta raz, czy otworzyć aplikację pobraną z Internetu, i nic więcej. Pliki do
pobrania dla Linuksa mają podpisy OpenPGP, a każdy plik wydania ma
poświadczenie pochodzenia kompilacji:
[Sprawdzanie pobranego pliku](/docs/getting-started#checking-a-download).

## Które funkcje są domyślnie wyłączone?

Mniej, niż można by się spodziewać: tylko te nieliczne, które uruchamiają kod
lub łączą się z siecią, takie jak wtyczki i funkcje AI. Wszystko inne jest
włączone. Funkcje korzystające z zewnętrznego narzędzia, takiego jak Git lub
serwer języka, pozostają niewidoczne, dopóki Editora nie znajdzie tego
narzędzia, więc świeża instalacja jest uporządkowana, a późniejsza instalacja
narzędzia sprawia, że funkcja pojawia się sama.

[Włączanie większych funkcji](/docs/getting-started#turning-on-the-bigger-features)
wymienia obie grupy wraz z tym, czego potrzebuje każda funkcja. Projekty są
włączone od początku; wyłącza je **Ustawienia → Obszar roboczy**.

## Co dzieje się z niezapisanymi zmianami, jeśli Editora ulegnie awarii?

Dopóki karta ma niezapisane zmiany, Editora przechowuje kopię odzyskiwania jej
tekstu w folderze konfiguracji, łącznie z buforami bez nazwy. Jeśli edytor nie
zamknie się normalnie (awaria, zabicie procesu, wylogowanie, zanik zasilania),
następne uruchomienie wyświetli te kopie i zaproponuje przywrócenie ich jako
niezapisanych kart. Przywracanie nigdy nie zapisuje do Twoich plików. Zobacz
[odzyskiwanie po awarii](/docs/undo-history#crash-recovery).

Zapisane wersje to osobna sprawa: każdy zapis, który zmienia plik, jest
rejestrowany w [Historii lokalnej](/docs/local-history).

## Czy mogę używać tych samych fragmentów kodu i szablonów na kilku komputerach?

Tak, dzięki [Synchronizacji ustawień](/docs/settings-sync) (Beta, domyślnie
wyłączona). Utrzymuje fragmenty kodu, skróty tekstowe, szablony, Twój osobisty
słownik i zmienione skróty klawiszowe (w każdej mapie klawiszy) takie same na
każdym komputerze przez prywatne repozytorium Git, które należy do Ciebie. To,
której mapy klawiszy używasz, nie jest synchronizowane, podobnie jak pozostałe
preferencje, makra i motywy; aby je przenieść, skopiuj
[folder konfiguracji](/docs/configuration) lub użyj **Eksportuj konfigurację…**.

## Jak dodać język, fragment kodu lub słowo do słownika?

Języki: umieść gramatykę TextMate (`.tmLanguage.json`) w folderze `grammars`
folderu konfiguracji, a jej pliki będą się w niej otwierać; `languages.json`
nadaje jej dodatkowe rozszerzenia, znaczniki komentarzy i wcięcia
([własne języki](/docs/languages#languages-of-your-own)). Własny serwer języka
dla niej trafia do `language-servers.json`
([własne serwery języka](/docs/lsp#language-servers-of-your-own)). Dla
pojedynczego pliku kliknij język na pasku stanu lub uruchom **Bufor: Ustaw
język…** (`buffer.setLanguage`). Aby poprosić o dołączenie języka do Editory,
[zgłoś problem](https://github.com/adriandeleon/Editora/issues).

Fragmenty kodu: umieść `snippets/<language>.json` w folderze konfiguracji
(zastępują dołączone). Sprawdzanie pisowni: „Dodaj do słownika” zapisuje do
`dictionary.txt`, a język dla każdego pliku wybierasz przez „Sprawdzanie
pisowni: Ustaw język…”. Zobacz [Konfiguracja](/docs/configuration) i
[Podświetlanie, uzupełnianie i pisownia](/docs/languages).

## Czy muszę instalować coś jeszcze?

Nie, jeśli chodzi o edycję, podglądy i wszystko, co działa na zwykłym tekście.
Tak, w przypadku funkcji korzystających z zewnętrznego narzędzia, i to celowo:
Editora wywołuje `git`, `ripgrep`, serwery języka i narzędzia do diagramów, które
już masz na komputerze, zamiast dołączać własne kopie, więc dostajesz swoje
wersje i swoją konfigurację.

Nic się nie psuje, gdy narzędzia brakuje. Funkcja pozostaje ukryta, dopóki się
nie pojawi. Uruchom **Doctor** (`view.doctor`), aby zobaczyć, co znaleziono, co
jest skonfigurowane tylko w połowie i czego brakuje, z przyciskiem instalacji
przy tych, które Editora może pobrać za Ciebie. Zobacz [Doctor](/docs/doctor).

## Czy to klon Emacsa? Czy muszę znać Emacsa?

Nie i nie. Emacs jest domyślną mapą klawiszy, ponieważ model edycji jest
odziedziczony po Emacsie: kill ring, mark ring, prostokąty `C-x r`, zawężanie,
query-replace, argumenty prefiksowe `C-u`. Jeśli to Twoja pamięć mięśniowa,
większość z tego już tu jest, a [dziedzictwo Emacsa](/features/emacs-heritage)
wymienia, co zostało przeniesione, a co celowo nie.

Jeśli nie, wybierz CUA, Sublime Text, VS Code lub IntelliJ IDEA w
**Ustawienia → Mapy klawiszy** i nigdy nie spotkasz skrótu `C-x`. Nie ma Elisp,
a każde polecenie można znaleźć po nazwie w palecie, zamiast musieć je znać
zawczasu. Do edycji modalnej włącz [Tryb Vim](/docs/vim).

## Jak wypada w porównaniu z VS Code lub IntelliJ?

Jest na to osobna strona: [jak Editora wypada w porównaniu](/compare). Obejmuje
pomiary czasu uruchamiania wykonane na jednym komputerze jedną metodą, to, w
czym każdy edytor jest mocniejszy, oraz sekcję o tym, kiedy Editora
prawdopodobnie nie jest dla Ciebie dobrym wyborem.

## Czy mogę zmienić przypisania klawiszy lub użyć innej mapy klawiszy?

Tak. W **Ustawienia → Mapy klawiszy** możesz przełączać się między Emacs
(domyślna), CUA, Sublime Text, VS Code i IntelliJ IDEA oraz zmienić przypisanie
dowolnego polecenia za pomocą wbudowanego edytora. Zmiany działają od razu i są
zapisywane w `settings.json`. Zobacz
[Mapy klawiszy i skróty klawiszowe](/docs/keymaps).

## Czy wtyczki są bezpieczne?

Wtyczki są domyślnie wyłączone i działają z pełnym dostępem (bez piaskownicy),
jak rozszerzenia VS Code lub IntelliJ. Rejestr dodaje zabezpieczenia (ujawnienie
uprawnień przed włączeniem wtyczki, weryfikację sha-256 pobranych plików i indeks
podpisany Ed25519), ale nadal instaluj tylko wtyczki, którym ufasz. Zobacz
[Wtyczki](/docs/plugins).

## Gdzie są moje ustawienia i jak je zresetować?

W folderze konfiguracji (domyślnie `~/.editora/`). Jego aktualna ścieżka jest w
**O programie Editora**. Możesz go wyeksportować lub przywrócić ustawienia
domyślne w **Ustawienia → Zaawansowane**, a jednorazową konfigurację uruchomić z
`--dev` lub `--config-dir`. Reset najpierw zapisuje poprzednie preferencje jako
`settings.json.before-reset-<date>.bak` w tym folderze. Zobacz
[Konfiguracja](/docs/configuration).

## Czy wolno się uruchamia? To aplikacja Java.

Takie jest powszechne założenie, więc oto pomiary wykonane na Editorze 0.22.0 w
październiku 2026. Na jednym 14-calowym MacBooku Pro z Apple M5, przy otwieraniu
pojedynczego pliku, okno Editory pojawiało się po około 0,52 sekundy, wobec 0,59
w VS Code i 2,2 w IntelliJ IDEA. Przy otwieraniu prawdziwego folderu projektu
trwało to około 0,58 sekundy wobec 0,66 w VS Code i 3,2 w IntelliJ. Przewaga
mniejsza niż jedna dziesiąta sekundy nad VS Code jest prawdziwa, ale nie da się
jej odczuć, a są to ciepłe ponowne uruchomienia mierzone do pojawienia się
okna, a nie zimne starty czy indeksowanie. Komputer, metoda, zastrzeżenia i
rozrzut między przebiegami są opisane na stronie
[jak Editora wypada w porównaniu](/compare).

Natywne kompilacje zawierają pamięć podręczną klas AOT, która sama skraca czas
uruchamiania mniej więcej o jedną trzecią. Jeśli uruchamianie lub edycja
kiedykolwiek wydają się wolne, zobacz
[Rozwiązywanie problemów](/docs/troubleshooting#performance).

## Dlaczego JavaFX?

Editora to jedna baza kodu dla macOS, Windows i Linuksa, dostarczana jako
aplikacja dla każdej platformy z własnym środowiskiem uruchomieniowym Java i bez
silnika przeglądarki w środku. To JavaFX umożliwia tę jedną bazę kodu:

- **Rysuje za pomocą GPU i stylizuje za pomocą CSS** na wszystkich trzech
  platformach — tak działają motywy, własny pasek tytułu i własne powierzchnie
  edytora.
- **JVM ma już większość części edytora:** LSP4J komunikuje się z serwerami
  języka, Apache MINA SSHD obsługuje programowanie zdalne, JediTerm i pty4j
  tworzą terminal, a Jackson czyta każdy plik konfiguracyjny. Większość wartych
  uwagi serwerów języka (jdtls, serwery Kotlin i Groovy, Metals, lemminx) to
  także programy JVM.
- **Narzędzia Javy trzymają dużą bazę kodu w ryzach:** sprawdzanie null jest
  błędem kompilacji (NullAway), a reguły architektury to testy, które przerywają
  budowanie.

Co to kosztuje, wprost:

- **Pamięć.** Około 600 MB z otwartą stroną powitalną i więcej przy dużym
  projekcie. Serwer języka taki jak jdtls to druga JVM z własną stertą. Edytor
  w kodzie natywnym zużywa mniej.
- **Uruchamianie.** JVM startuje wolniej niż kod natywny. Spakowane kompilacje
  używają przyciętego środowiska uruchomieniowego (jlink) i pamięci podręcznej
  klas AOT, aby wyświetlić okno w około sekundę; zobacz
  [Czy wolno się uruchamia?](#is-it-slow-to-start-its-a-java-app).
- **Powierzchnia tekstu wymagała pracy.** Editora edytuje za pomocą RichTextFX i
  dostarcza własne forki tej biblioteki (dla podpowiedzi w tekście) oraz
  Flowless, wirtualnej listy pod nią (dla szybkości układu w długich plikach).

Nie znalazłeś odpowiedzi?
[Zgłoś problem](https://github.com/adriandeleon/Editora/issues).

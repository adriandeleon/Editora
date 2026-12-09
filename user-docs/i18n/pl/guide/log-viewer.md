---
title: Przeglądarka dzienników serwera
description: "Pliki dzienników z kolorami poziomów ważności, przycisk Śledź, który przetrwa rotację, ogromne dzienniki otwierane od końca i filtry na żywo według poziomu i tekstu."
source: 18b5e39a9d8f
---

Otwórz plik dziennika, a Editora przełączy się w osobny tryb dziennika,
stworzony do czytania wyjścia serwerów. Jest **domyślnie włączony** (Ustawienia →
Edytor → Dzienniki; przełączasz go poleceniem *Widok: Przełącz przeglądarkę dzienników*).

![Dziennik ze śladami stosu otwarty w trybie podglądu: rekordy ERROR podbarwione na czerwono, ramki stosu Javy, Pythona i Node oraz pasek sterowania dziennika z filtrem poziomu i filtrem tekstu](/screenshots/features/log-viewer.png "Plik dziennika w przeglądarce dzienników, z filtrami poziomu i tekstu na pasku sterowania.")

## Które pliki otwierają się jako dzienniki

Plik otwiera się w trybie dziennika, gdy jego nazwa mówi, że to dziennik:

- `*.log`.
- Dzienniki po rotacji: `app.log.1`, `app.log.2026-10-06` oraz nazwy kończące się na `.old` lub `.bak`.
- Nazwy w stylu Apache: `access_log`, `error_log`, także z numerem rotacji.
- `syslog`, `dmesg`, `catalina.out` i `nohup.out`, także z numerem rotacji
  (`syslog.1`).

Dziennik skompresowany przez logrotate (`app.log.2.gz`, `syslog.3.gz`) też się
otwiera, rozpakowany i tylko do odczytu, więc możesz go filtrować jak każdy
dziennik bez wcześniejszego rozpakowywania. Pokazywane jest do 16 MB; dla
większego pliku jest to jego ostatnie 16 MB, czyli najnowsze wiersze. Każdy inny
plik `.gz` też otwiera się rozpakowany i tylko do odczytu. Śledzenie nie jest
dostępne dla skompresowanego dziennika, bo ten już nie rośnie. Archiwa wielu
plików (`.tar.gz`, `.zip`) nie otwierają się w ten sposób.

Plik tekstowy, którego nazwa nie przesądza sprawy, taki jak `server.out`,
`worker.err` czy plik bez rozszerzenia (jak większość plików w `/var/log`), jest
sprawdzany po zawartości: otwiera się jako dziennik, gdy wystarczająco wiele
jego pierwszych wierszy ma poziom lub zaczyna się od znacznika czasu.

Dla wszystkiego innego **Dziennik: Wyświetl jako dziennik** (`log.viewAsLog`)
pokazuje bieżący plik jako dziennik. To przełącznik: uruchom je ponownie, aby
wrócić do zwykłego widoku. Editora pamięta ten wybór dla danego pliku, także gdy
wyłączysz tryb dla pliku rozpoznanego po zawartości.

## Podświetlanie poziomów ważności

Wiersze są kolorowane według poziomu (ERROR / WARN / INFO / DEBUG / TRACE, przy
czym FATAL rysowany jest jak ERROR), zarówno w tekście, jak i jako **pasek przy
lewej krawędzi**, który działa nawet w ogromnych dziennikach. Rozpoznawane są
popularne formaty: Logback / Log4j, `java.util.logging`, syslog, nginx,
strukturalne / JSON, zerolog i dzienniki dostępu.

Rozpoznawane są też:

- **Konsolowy logger .NET** (`trce:`, `dbug:`, `info:`, `warn:`, `fail:`,
  `crit:`).
- **Poziom małymi literami po znaczniku czasu** (`2026-10-06T12:00:00Z error …`).
- **Wiersze syslog z prefiksem poziomu w komunikacie** (`… sshd[123]: error: …`).
- **klog** (Kubernetes), gdzie poziomem jest pierwsza litera wiersza
  (`E1006 12:00:00.000000 …`).
- **Numeryczne poziomy pino / bunyan** (`"level":50`).
- **Klucz poziomu JSON w dowolnym miejscu wiersza** (`level`, `lvl`, `severity`,
  `levelname`), bo klucze rekordu JSON występują w dowolnej kolejności.
- **Dzienniki dostępu** według kodu statusu: 5xx jako błąd, 4xx jako ostrzeżenie.

W obrębie wiersza poszczególne części mają własne kolory: znacznik czasu, poziom,
identyfikator procesu Spring Boot i `---`, wątek w nawiasach kwadratowych,
logger, klasy wyjątków wymienione w komunikacie, `Caused by:` oraz ramka stosu z
jej lokalizacją `File.java:12`. Konsole Uruchamianie i Wyjście kolorują wyjście
programów w ten sam sposób i filtrują je tym samym paskiem (zobacz
[Uruchamianie programów](/docs/run-debug)).

Poza tymi pozycjami słowo poziomu musi być pisane wielkimi literami, więc słowo
„error” wewnątrz komunikatu nie przebarwia wiersza INFO. Wiersz bez poziomu, taki
jak ramka śladu stosu, należy do rekordu nad nim i przyjmuje jego kolor.

### Ostrzeżenia i błędy na pasku przewijania

Cienki pasek nad paskiem przewijania oznacza każdy wiersz WARN na bursztynowo, a
każdy wiersz ERROR lub FATAL na czerwono, z całym dziennikiem odwzorowanym na
jego wysokość, więc widzisz, gdzie są kłopoty, bez przewijania. Najedź na znacznik,
aby przeczytać jego wiersz, i kliknij go, aby tam przejść. Gdy filtr jest
włączony, pasek oznacza wiersze, które filtr zostawił. Ślad stosu jest oznaczany
raz, przy pierwszym wierszu swojego rekordu.

## Pasek sterowania

Tryb dziennika dodaje nad tekstem pasek z tymi kontrolkami, wszystkimi
osiągalnymi klawiszem Tab:

- Przycisk z etykietą **Śledź**.
- **Lista poziomów**: *Wszystkie poziomy*, *Trace i wyższe*, *Debug i wyższe*, *Info i wyższe*,
  *Warn i wyższe*, *Error i wyższe* oraz *Tylko Fatal*.
- **Pole filtra** dla rekordów do pokazania.
- **Pole ukrywania** dla rekordów do ukrycia.
- **Aa**, które sprawia, że oba pola uwzględniają wielkość liter.

Gdy filtr jest włączony, pasek pokazuje, jaka część dziennika jest widoczna, na
przykład *65 z 185 wierszy*. **Dziennik: Przejdź do filtra** (`log.focusFilter`)
przenosi klawiaturę do pola filtra, a Escape wraca do dziennika. Gdy klawiatura
jest na pasku, skrót polecenia *Znajdź: Przełącz uwzględnianie wielkości liter*
włącza i wyłącza **Aa**.

Pasek i polecenia palety pokazują ten sam stan: poziom lub wzorzec ustawiony
poleceniem **Dziennik: Filtruj według poziomu**, **Dziennik: Filtruj według wzorca** lub
**Dziennik: Ukryj pasujące rekordy** pojawia się na pasku.

## Śledzenie i duże dzienniki

- **Śledź** (`tail -f`): przycisk Śledź na pasku sterowania dopisuje nowe wiersze
  w miarę rozrostu pliku i automatycznie przewija na dół. Dopisuje dalej nawet
  wtedy, gdy bufor jest tylko do odczytu.
- **Otwieranie od końca**: bardzo duże dzienniki otwierają się tylko do odczytu
  na końcu, więc nie czekasz, aż wielogigabajtowy plik wczyta się od początku.

Dzienniki domyślnie otwierają się w **trybie podglądu** (tylko do odczytu, z
banerem *Włącz edycję*), bo służą do czytania.

### Co robi śledzenie, gdy czytasz

Nowe wiersze są dopisywane bez przesuwania kursora i bez gubienia zaznaczenia.
Widok trzyma się końca tylko wtedy, gdy jesteś na końcu; przewiń w górę, aby
czytać, a widok zostanie tam, gdzie jesteś. Wstrzymanie śledzenia i ponowne jego
włączenie podejmuje pracę od miejsca, w którym się zatrzymało, więc wiersze
zapisane w międzyczasie nie są pomijane.

Śledzony dziennik nie wywołuje pytania „Plik zmieniony na dysku”, a śledzone
wiersze nie są zapisywane jako edycje: karta nie staje się niezapisana, a
Cofnij ich nie usuwa.

Śledzenie jest dostępne tylko dla plików lokalnych.

### Rotacja

Śledzenie działa dalej mimo rotacji dziennika. Gdy plik zostanie przemianowany
lub obcięty, śledzenie czeka, dopóki pliku nie ma, a potem czyta nowy plik od
początku i pokazuje go w miejscu starego. Pasek stanu informuje o rotacji
dziennika.

Jeśli wpisałeś do dziennika niezapisane zmiany, rotacja ich nie zastępuje.
Śledzenie zatrzymuje się wtedy z komunikatem, że zatrzymało się, aby zachować
twoje zmiany.

### Limit śledzenia 12 MB

Aby ograniczyć zużycie pamięci, śledzenie dodaje najwyżej **12 MB** do tego, co
karta zawierała w chwili jego włączenia. Limit liczy tylko to, co dopisuje
śledzenie, więc duży dziennik, który był już otwarty, zachowuje swój początek.
Gdy dopisany tekst przekroczy limit, najstarsze wiersze są odrzucane, a pasek
sterowania zaznacza *starsze wiersze odrzucono*.

Karta, która odrzuciła wiersze, zawiera tylko koniec dziennika, więc Editora
odmawia jej zapisania: zapis obciąłby plik na dysku.

## Dzienniki na żywo z innych miejsc

**Dziennik: Otwórz strumień dziennika…** (`log.openStream`) pokazuje dziennik,
który polecenie wypisuje w miarę jego rozrostu, w nowej karcie tylko do odczytu,
z kolorami poziomów, filtrami i śledzeniem przeglądarki dzienników. Wybierz,
skąd pochodzi:

| Źródło | Co jest uruchamiane | Co wpisujesz |
| --- | --- | --- |
| Kontener… | `docker logs -f --tail 1000` (lub silnik kontenerów ustawiony w Ustawieniach) | działający kontener, wybrany z listy |
| Kubernetes… | `kubectl logs -f --tail=1000` | `pod/name`, `deploy/api -n shop` |
| Jednostka systemd… | `journalctl -f -n 1000 -o short-iso -u` | `nginx` |
| Plik przez SSH… | `ssh host tail -n 1000 -F path` | `user@host:/var/log/app.log` |
| Polecenie… | polecenie, które wpiszesz | `docker compose logs -f api` |

Każde źródło zaczyna od ostatnich 1000 wierszy. Polecenie i jednostka systemd
działają tam, gdzie działają narzędzia projektu, czyli na serwerze w przypadku
projektu zdalnego; pozostałe działają na tym komputerze. Plik przez SSH używa
systemowego `ssh` z `BatchMode=yes`, więc potrzebuje klucza lub agenta, a nie
hasła.

Wyłączenie śledzenia wstrzymuje kartę: polecenie działa dalej, a jego nowe
wiersze czekają (do 12 MB), aż znów zaczniesz śledzić. Zamknięcie karty
zatrzymuje polecenie. Gdy polecenie się zakończy, pasek stanu informuje o tym,
podając kod wyjścia.

## Podsumowanie dziennika

**Dziennik: Podsumuj** (`log.summarize`) otwiera w nowej karcie raport Markdown o
aktywnym dzienniku, o całym dzienniku, nawet gdy włączony jest filtr:

- Ile ma wierszy i rekordów oraz jaki okres obejmuje.
- Ile jest rekordów na każdym poziomie.
- Rekordy w czasie: jeden wiersz na przedział (od sekundy do doby, dobrany tak,
  by wierszy było najwyżej 40), z liczbą ostrzeżeń lub błędów oraz paskiem, by
  od razu zobaczyć skoki.
- Najczęściej powtarzające się komunikaty, liczone według *szablonu*: wiersza z
  usuniętym znacznikiem czasu i zamaskowanymi liczbami, identyfikatorami
  szesnastkowymi, UUID i wartościami w cudzysłowach,
  więc `user 41 timed out after 3000 ms` i `user 7 timed out after 2500 ms`
  liczą się jako jeden. Każdy ma podany wiersz, w którym pojawia się po raz pierwszy.
- Najdłuższe okresy ciszy: największe odstępy między jednym wierszem ze
  znacznikiem czasu a następnym, z numerami wierszy.

Raport to zwykły plik Markdown: wyświetl jego podgląd, edytuj go albo zapisz, by
go zachować.

![app.log.1 summary.md w trybie podglądu obok karty samego dziennika: tabela z 20 wierszami, 9 rekordami, pierwszym i ostatnim czasem oraz zakresem 1 min 58 s, a pod nią tabela Poziomy licząca rekordy FATAL, ERROR, WARN i INFO](/screenshots/docs/log-summary.png "Dziennik: Podsumuj dla krótkiego dziennika aplikacji.")

## Scalanie dzienników

**Dziennik: Scal dzienniki…** (`log.mergeLogs`) otwiera dwa lub więcej plików
dzienników jako jeden, tylko do odczytu, z rekordami w kolejności, w jakiej je
zapisano: dziennik API i dziennik jego bazy danych albo tę samą usługę na dwóch
maszynach. Każdy wiersz ma przy prawej krawędzi pasek w kolorze swojego pliku i
nazwę pliku obok.

Editora układa rekordy według znaczników czasu (zobacz **Czas** poniżej), więc
ślad stosu zostaje przy wierszu, który go zapisał. Każdy plik zachowuje własną
kolejność: wiersz, który wątek zapisał nieco później, nie jest przesuwany przed
wiersze nad nim. Gdy dwa rekordy mają ten sam czas, pierwszy idzie plik wybrany
jako pierwszy. Wiersze nad pierwszym znacznikiem czasu pliku nie mają czasu i
trafiają na początek. Skompresowany dziennik (`.gz`) jest czytany po
rozpakowaniu, a z dużego pliku używane jest ostatnie 16 MB.

Scalona karta filtruje, wyszukuje i przechodzi między problemami jak każdy dziennik.

## Filtrowanie na żywo

Filtruj w trakcie pisania według **progu poziomu**, wzorca rekordów do
**pokazania** i wzorca rekordów do **ukrycia**. Każdy wzorzec to wyrażenie
regularne albo dosłowny podciąg, gdy nie jest poprawnym wyrażeniem. Ślad stosu
dziedziczy poziom swojego rekordu, więc wyjątek pozostaje widoczny, gdy filtrujesz
do `WARN` i wyżej.

Wzorce ignorują wielkość liter, chyba że **Aa** jest włączone. Gdy wzorzec nie
jest poprawnym wyrażeniem regularnym, pole dostaje bursztynową ramkę, a jego
podpowiedź mówi, że jest dopasowywany jako zwykły tekst. Aby pokazać lub ukryć
kilka rzeczy, umieść je w jednym wzorcu z `|`: `timeout|refused`.

Gdy filtr pokazuje rekordy według wzorca, jego dopasowania są wyróżnione w
widocznych wierszach, tak jak Znajdź wyróżnia swoje dopasowania.

Każdy dziennik zachowuje swój próg poziomu i wzorce: gdy otworzysz go ponownie, w
tej sesji lub następnej, otworzy się przefiltrowany tak, jak go zostawiłeś.
Wyczyść filtr, a znów otworzy się w całości.

### Filtrowanie według rekordów

Filtr zostawia lub ukrywa całe **rekordy**, a nie pojedyncze wiersze. Rekord to
wiersz z poziomem plus następujące po nim wiersze bez poziomu, takie jak ślad stosu.

- Próg poziomu zostawia rekord, gdy jego pierwszy wiersz ma ten poziom lub wyższy.
- Wzorzec pasujący do **dowolnego wiersza** rekordu pokazuje cały rekord.
  Dopasowanie w śladzie stosu przywołuje wiersz mówiący, co zawiodło, a
  dopasowany wiersz ERROR zachowuje swój ślad stosu.

Wzorzec ukrywania też działa na rekordach:

- Gdy pasuje **pierwszy wiersz** rekordu, ukrywany jest cały rekord, razem ze
  śladem stosu. `HealthCheck` ukrywa rekordy kontroli stanu.
- Każdy **inny wiersz**, który pasuje, jest ukrywany osobno. `at org.springframework`
  skraca ślad stosu i zostawia błąd, do którego należy.
- Ukrywanie wygrywa: rekord pasujący do obu wzorców jest ukryty.

O rekordzie decyduje jego pierwszy wiersz, a nie wiersz niżej, aby śledzony
dziennik mógł pokazać nowy rekord, gdy tylko się pojawi.

### Wzorzec, który działa zbyt długo

Niektóre wzorce, takie jak `(a+)+$` czy `(.*a){20}`, mogą zajmować minuty na
wierszu, do którego prawie pasują. Editora przestaje dopasowywać wiersz po 50 ms
i uznaje go za niepasujący. Po trzech takich wierszach przestaje używać wzorca,
a pasek pokazuje *wzorzec zbyt wolny dla niektórych wierszy*. Zmień wzorzec, aby
znów filtrować.

Przefiltrowane wiersze zachowują na marginesie swoje prawdziwe numery, a
nałożenie lub wyczyszczenie filtra zostawia cię na wierszu, na którym byłeś.
Filtrowanie działa razem ze śledzeniem: nowe rekordy są filtrowane w miarę
napływania.

## Czas

Editora odczytuje czas zapisania każdego wiersza z jego znacznika czasu: daty ISO
i Logback (`2026-11-24 10:05:30,123`, `2026-11-24T10:05:30Z`), Tomcata
`24-Nov-2026 10:05:30.123`, sysloga `Nov 24 10:05:30`, kloga
`I1124 10:05:30.000000`, dziennika dostępu `[24/Nov/2026:10:05:30 +0000]` oraz
`time`, `timestamp` lub `ts` wiersza JSON, jako tekst lub liczbę epoki. Wiersz
bez znacznika czasu, taki jak ramka śladu stosu, został zapisany w czasie wiersza
nad nim. Czas bez strefy jest w strefie twojego komputera, a data syslog bez roku
jest w bieżącym roku.

- **Dziennik: Przejdź do czasu…** pyta o czas i przechodzi do pierwszego wiersza
  zapisanego wtedy lub później. Wpisz porę dnia (`10:05`, `10:05:30.250`), która
  dotyczy daty wiersza z kursorem, albo pełną datę i godzinę.
- **Dziennik: Filtruj według czasu…** pokazuje tylko rekordy zapisane między
  dwoma momentami: `10:05 - 10:20`, `2026-11-24 22:00 .. 2026-11-25 02:00`.
  Zostaw jedną stronę pustą, aby nie było limitu (`10:05 ..`). Koniec obejmuje
  całość tego, co wskazuje, więc `10:20`
  sięga do 10:20:59. Pasek sterowania pokazuje zakres obok liczby wierszy.
- **Dziennik: Pokaż od wiersza z kursorem** i **Dziennik: Pokaż do wiersza z kursorem**
  ustawiają jeden koniec zakresu na czas wiersza, w którym stoi kursor.
- **Dziennik: Wyczyść zakres czasu** usuwa zakres i zachowuje resztę filtra;
  **Dziennik: Wyczyść filtr** usuwa wszystko.

Zakres czasu działa razem z progiem poziomu i wzorcami: rekord musi przejść je
wszystkie. Wiersze nad pierwszym znacznikiem czasu nie mają czasu, więc zakres je
ukrywa.

## Polecenia

W dzienniku **Następny problem** i **Poprzedni problem** przechodzą między
wierszami na poziomie ostrzeżenia lub wyższym, bo dziennik nie ma serwera języka,
który zgłaszałby problemy. Klawisze to F8 i Shift+F8, F2 i Shift+F2 w mapach
klawiszy IntelliJ oraz `M-g M-n` i `M-g M-p` w Emacsie.

| Działanie | Polecenie | Domyślny klawisz |
| --- | --- | --- |
| Przełączenie śledzenia (tail -f) | `log.toggleFollow` | Ctrl+Alt+Shift+L (macOS: ⌥⌘⇧L; Emacs: `C-c C-l t`) |
| Przejście do pola filtra | `log.focusFilter` | Ctrl+Alt+Shift+F (macOS: ⌥⌘⇧F; Emacs: `C-c C-l f`) |
| Filtrowanie według poziomu | `log.setLevelFilter` | |
| Filtrowanie według wzorca | `log.setRegexFilter` | |
| Ukrycie rekordów pasujących do wzorca | `log.setHideFilter` | |
| Wyczyszczenie filtra | `log.clearFilter` | |
| Przejście do pierwszego wiersza z danego czasu | `log.goToTime` | |
| Filtrowanie według zakresu czasu | `log.setTimeRange` | |
| Pokazanie od / do czasu wiersza z kursorem | `log.showFromCaret` / `log.showUpToCaret` | |
| Wyczyszczenie zakresu czasu | `log.clearTimeRange` | |
| Otwarcie dziennika na żywo z kontenera, poda, jednostki, przez SSH lub z polecenia | `log.openStream` | |
| Podsumowanie dziennika (poziomy, przebieg w czasie, powtarzane komunikaty, okresy ciszy) | `log.summarize` | |
| Scalenie kilku dzienników w jeden, według czasu | `log.mergeLogs` | |
| Następny / poprzedni wiersz na poziomie ostrzeżenia lub wyższym (**Dziennik: Następne ostrzeżenie lub błąd**, **Dziennik: Poprzednie ostrzeżenie lub błąd**) | `log.nextError` / `log.previousError` | Następny / Poprzedni problem |
| Pokazanie pliku jako dziennika lub powrót (przełącznik) | `log.viewAsLog` | |
| Włączenie/wyłączenie funkcji | `view.toggleLogViewer` | |

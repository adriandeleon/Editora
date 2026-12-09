---
title: Wdrożenia
description: "Trzymaj projekt na tej maszynie, a uruchamiaj, buduj i debuguj go na hoście SSH, na który przed każdym uruchomieniem kopiowane jest to, co się zmieniło."
source: 9f595f4f2f43
---

**Wdrożenie** pozwala pracować nad projektem na tej maszynie i uruchamiać jego
programy na innej: na serwerze z bazą danych, maszynie z GPU albo maszynie
z odpowiednim systemem operacyjnym lub architekturą. Źródła zostają tutaj, razem
z serwerami języka, Gitem i Historią lokalną. Przed uruchomieniem Editora kopiuje
to, co zmieniło się w projekcie, do folderu na **hoście SSH**, a potem uruchamia
konfigurację **tam, w tej kopii**.

To odwrotność [folderu zdalnego](/docs/remote), w którym sam projekt
znajduje się na hoście, a ty edytujesz go przez SFTP. Używaj folderu zdalnego, gdy pliki
należą do hosta. Używaj wdrożenia, gdy należą tutaj, a tylko program
musi działać tam.

Wdrożenie używa tego samego połączenia SSH, logowań, kluczy hosta i
[zgody na uruchamianie poleceń](/docs/remote#allowing-a-host-to-run-commands) co
folder zdalny. Na hoście niczego się nie instaluje, a ta maszyna nie potrzebuje
`ssh` ani `rsync`.

## Konfigurowanie wdrożenia

Wdrożenia projektu są wymienione w oknie **Wdrożenia**: **Uruchom →
Wdrażanie → Edytuj wdrożenia…** (`deploy.edit`) lub **Wdrożenia…** obok
**Uruchom na** w oknie Konfiguracje uruchomienia. **Dodaj** tworzy wdrożenie, a **Usuń**
je usuwa. Każde pole jest zapisywane, gdy je opuścisz; nie ma przycisku Zapisz.

| Pole | Co zawiera |
| --- | --- |
| **Nazwa** | Jak odwołują się do niego konfiguracje uruchomienia i polecenia. Zmiana nazwy zmienia ją w każdej konfiguracji, która go używa. |
| **Host**, **Port** | Serwer SSH. **Z zapisanej witryny** wypełnia host, port, użytkownika, uwierzytelnianie i plik klucza z jednej z twoich [zapisanych witryn](/docs/remote#saved-sites), a folder z ostatniej ścieżki witryny, jeśli folder jest jeszcze pusty. |
| **Użytkownik** | Konto na hoście. |
| **Uwierzytelnianie**, **Plik klucza** | Twoje domyślne klucze `~/.ssh`, konkretny plik klucza lub hasło, jak dla [folderu zdalnego](/docs/remote#authentication). O hasło lub hasło klucza Editora pyta przy otwieraniu połączenia i nigdy go nie zapisuje. |
| **Folder na hoście** | Folder bezwzględny, w którym jest kopia, na przykład `/home/you/apps/project`. Jeśli go brakuje, jest tworzony przy pierwszym wdrożeniu. Folder, którego nie można użyć, jest oznaczany w trakcie pisania ([zobacz niżej](#what-a-deploy-never-does)). |
| **Pomiń** | Wzorce plików, których nie wysyłać, po jednym w wierszu ([zobacz niżej](#what-is-sent)). |
| **Opcje** | **Wysyłaj tylko to, co Git śledzi lub by śledził (.gitignore)**, **Usuwaj pliki usunięte z projektu** i **Wysyłaj przy zapisie**. Dwie pierwsze są włączone dla nowego wdrożenia. |

![Okno Wdrożenia z jednym wdrożeniem, staging: Host staging.example.com, port 22, Użytkownik ada, uwierzytelnianie automatyczne, Folder na hoście /srv/apps/shelf, pusta lista Pomiń i pola wyboru Opcje, z przyciskami Wdróż teraz i Zamknij](/screenshots/docs/deployments.png "Wypełnione wdrożenie na host staging.")

Wdrożenia należą do projektu na tej maszynie. W projekcie zdalnym lub w oknie
bez projektu polecenia wdrożeń proszą o otwarcie okna projektu
lokalnego.

## Uruchamianie na wdrożeniu

W oknie **Konfiguracje uruchomienia** (`run.editConfigs`) opcja **Uruchom na** wybiera,
gdzie działa konfiguracja: **Ta maszyna** (domyślnie) lub jedno z
wdrożeń projektu. Listy wyboru konfiguracji, takie jak **Uruchamianie: Uruchom
konfigurację…**, pokazują je po tym, co konfiguracja uruchamia:
*com.example.App · na app-server*.

Gdy **uruchomisz** konfigurację działającą na wdrożeniu, Editora:

1. Zapisuje każdy edytowany plik projektu.
2. Wdraża: kopiuje to, co się zmieniło, do folderu wdrożenia. Konsola Uruchamianie
   pokazuje postęp, a jej pierwszy wiersz to podsumowanie wdrożenia, na przykład
   *Wdrożono na app-server: wysłano 3, usunięto 1, aktualnych 412*. Zatrzymaj anuluje
   wdrożenie po wysłaniu bieżącego pliku.
3. Wykonuje [krok przed startem](/docs/run-debug#a-step-before-the-launch) konfiguracji,
   a potem program, na hoście, w kopii.

Kolejne uruchomienie, gdy trwa którykolwiek z tych kroków, jest odrzucane i zostawia
wdrożenie oraz start bez zmian: Zatrzymaj nadal je anuluje.

Program działa tak, jak działałby w [projekcie zdalnym](/docs/run-debug#running-on-a-remote-host):
z interpreterami, JDK, narzędziami i środowiskiem logowania hosta, a wyjście,
wejście i Zatrzymaj idą tym samym połączeniem. Skrypt, katalog roboczy lub
inna ścieżka wskazująca plik wewnątrz projektu jest zamieniana na to samo miejsce
w kopii, a ścieżka względna jest względna wobec folderu wdrożenia. Pole
**JDK** konfiguracji (nadpisanie JDK) wskazuje folder na tej maszynie, więc nie jest
tam używane; zamiast tego ustaw **Katalog główny JDK** dla hosta w
[Ustawienia → Zdalne → Ten host](/docs/remote#what-runs-on-the-host).

Odnośniki do plików w konsoli Uruchamianie, na przykład w śladzie stosu, otwierają pliki lokalne,
bo są takie same jak kopia. **Uruchom ponownie** przed uruchomieniem ponownie wdraża.

### Java na wdrożeniu

Konfiguracja Java jest **budowana na hoście**, ze skopiowanych źródeł,
własnym narzędziem budowania hosta:

- **Maven**: `mvn` hosta kompiluje projekt i podaje ścieżkę klas
  (jak w projekcie zdalnym, ten z `PATH`, a nie nakładka `./mvnw`).
- **Gradle**: `./gradlew` projektu, gdy ma nakładkę, w przeciwnym razie
  `gradle` hosta.

Projekt Java bez żadnego z nich nie może działać na wdrożeniu, a Uruchom o tym informuje. Aby uruchomić
jar zbudowany w inny sposób, użyj konfiguracji skryptu powłoki, która go uruchamia.

### Debugowanie na wdrożeniu

**Debuguj** na konfiguracji Java wdraża, buduje na hoście i uruchamia tam
program pod debugerem, nasłuchującym tylko na własnym interfejsie loopback hosta.
Editora tuneluje ten port przez połączenie SSH i dołącza do niego, więc
punkty przerwania, praca krokowa, zmienne i stos wywołań działają na plikach lokalnych, jak
w każdej [sesji debugowania Java](/docs/java#debugging). Tunel zamyka się,
gdy program się kończy.

Debugowanie wymaga pliku Java projektu otwartego w karcie, przez który działa
debuger. Debugowanie na wdrożeniu działa tylko dla Javy.

## Co jest wysyłane

Wdrożenie wysyła tylko pliki, których **zawartość** zmieniła się od ostatniego wdrożenia
do tego folderu. Editora pamięta na tej maszynie, co umieściło tam każde wdrożenie,
i pyta host o rozmiary i czasy plików folderu jednym poleceniem. Wdrożenie,
w którym nic się nie zmieniło, kosztuje więc jedną wymianę z hostem, a przełączenie gałęzi, które
zmieniło tylko czasy plików, niczego nie wysyła. Pliki idą jednym skompresowanym strumieniem do
`tar` hosta (plik po pliku przez SFTP, gdy host nie ma `tar`) i zachowują
lokalne czasy modyfikacji.

Które pliki liczą się jako pliki projektu:

- Przy włączonej opcji **Wysyłaj tylko to, co Git śledzi lub by śledził (.gitignore)**, gdy
  projekt jest w repozytorium Git, pliki śledzone przez Git oraz nowe, których
  nie ignoruje. W przeciwnym razie każdy plik w folderze projektu.
- Niektóre foldery i pliki są zawsze pomijane: `.git/`, `.hg/`, `.svn/`,
  `.idea/`, `.DS_Store`, `Thumbs.db`, `target/`, `build/`, `out/`, `.gradle/`,
  `node_modules/`, `.venv/`, `venv/`, `__pycache__/`, `*.pyc`, `*.class`,
  `*.hprof`, `*~` i `*.swp`. Host buduje własne `target/` lub
  `node_modules/`; twoje lokalne nie są wysyłane.
- **Pomiń** dodaje twoje własne wzorce, zapisywane jak wiersze `.gitignore`:
  `*.log`, `data/`, `/docs/*.pdf`. Wiersz `!pattern` jednak wysyła jeden z zawsze pomijanych:
  `!build/` wysyła folder `build/`.

Sekrety to pliki jak każde inne: `.env`, `http-client.private.env.json`
lub plik klucza w projekcie zostaje wysłany, chyba że wskazuje go **Pomiń** albo Git
go ignoruje przy włączonej opcji **Wysyłaj tylko to, co Git śledzi lub by śledził**.

Przy włączonej opcji **Usuwaj pliki usunięte z projektu** plik, który wdrożenie umieściło na
hoście, a którego projekt już nie ma, jest usuwany z hosta razem z każdym
folderem, który przez to staje się pusty.

**Wysyłaj przy zapisie** wdraża za każdym razem, gdy zapiszesz plik projektu, krótko
po zapisie, niczego nie uruchamiając. Wdrożenie, którego wysyłanie się nie powiedzie, nie jest
ponawiane przy każdym zapisie; następne udane wdrożenie włącza je z powrotem.

## Czego wdrożenie nigdy nie robi

Wdrożenie ostrożnie obchodzi się z plikami, których tam nie umieściło:

- **Usuwa tylko własne pliki Editory.** Plik jest usuwany tylko wtedy, gdy wdrożenie
  go wysłało, projekt już go nie ma, a kopia na hoście jest nadal tą
  wysłaną. Wyniki budowania, logi, przesłane pliki i wszystko inne utworzone przez host nigdy nie są
  usuwane.
- **Pyta przed zastąpieniem pliku zmienionego na hoście.** Gdy plik wysłany przez wdrożenie
  został od tego czasu zmieniony na hoście, okno **Zmienione na hoście** go wymienia i proponuje
  **Nadpisz** plikiem z projektu, **Zachowaj z hosta** lub Anuluj.
  Zachowany plik jest zapamiętywany jako plik hosta: późniejsze wdrożenia go nie ruszają
  i nigdy go nie usuwają, a plik projektu pozostaje taki, jaki był. Zmień go w
  projekcie, a następne wdrożenie znów zapyta. Jeśli host straci plik, zostanie on wysłany
  ponownie.
- **Pierwsze wdrożenie do folderu, który już zawiera pliki, najpierw pyta.** Gdy
  folder zawiera pliki, które projekt by zastąpił, okno **Folder nie jest pusty** je wymienia,
  a **Zastąp** kontynuuje. Pliki, które są już takie same, zostają bez
  zmian i nie są wysyłane ponownie.
- **Odrzuca zbyt szeroki folder.** Folder musi być bezwzględny i
  nie może być `/`, folderem systemowym, takim jak `/usr`, `/etc`, `/var` lub `/tmp`,
  folderem domowym konta ani folderem nad nim. Wybierz osobny folder poniżej,
  na przykład `~/apps/project`.

## Polecenia

Wszystkie są w **Uruchom → Wdrażanie**. Każde działa na wdrożeniu
konfiguracji wybranej na pasku narzędzi lub na jedynym wdrożeniu projektu,
a w przeciwnym razie pyta, którego użyć.

| Działanie | Polecenie |
| --- | --- |
| Wdróż teraz: aktualizuje kopię niczego nie uruchamiając | `deploy.now` |
| Porównaj z wdrożonym: aktywny plik obok jego kopii na hoście, w [przeglądarce różnic](/docs/diff-merge) | `deploy.compare` |
| Otwórz terminal we wdrożeniu: karta [Terminala](/docs/terminal) na hoście, w folderze wdrożenia | `deploy.terminal` |
| Edytuj wdrożenia… | `deploy.edit` |

Okno Wdrożenia ma własny przycisk **Wdróż teraz** dla wdrożenia
wybranego w nim.

## Udostępnianie wdrożeń

Wdrożenia są przechowywane razem z konfiguracjami uruchomienia projektu, na tej maszynie.
**Eksportuj konfiguracje do projektu** (`run.exportConfigs`) zapisuje je do
`.editora/run-configurations.json` razem z konfiguracjami, a
**Importuj** (`run.importConfigs`) je przywraca, jak opisuje
[Udostępnianie ich zespołowi](/docs/run-debug#sharing-them-with-your-team).
Wdrożenie nie zawiera hasła ani hasła klucza, tylko host, użytkownika, metodę
uwierzytelniania, ścieżkę pliku klucza i folder. Ścieżka pliku klucza jest ścieżką tego komputera, więc
sprawdź, [co zawiera plik](/docs/run-debug#what-the-file-holds), zanim
go zatwierdzisz w repozytorium.

## Czego potrzebuje host

- Serwera **OpenSSH** lub **dropbear**, na Linuksie lub macOS, z powłoką logowania
  POSIX, jak dla [poleceń zdalnych](/docs/remote#hosts-it-works-with). Hosty
  Windows nie są obsługiwane.
- **`sh`**, **`find`** i **`tar`** oraz `gzip` do kompresji strumienia.
  Działają wersje GNU, BSD i BusyBox. Bez `tar` pliki są wysyłane jeden
  po drugim przez SFTP.
- Zgody na uruchamianie poleceń. Pierwsze wdrożenie na host, na który nie zezwoliłeś,
  raz zadaje pytanie **Uruchamiać polecenia na** hoście?, tak jak folder zdalny. Opcja **Uruchamiaj
  polecenia na zdalnym hoście** w Ustawienia → Zdalne musi być włączona; gdy jest
  wyłączona, niczego nie można wdrożyć.
- Dla Javy: JDK oraz Maven lub Gradle (wystarczy nakładka Gradle w
  projekcie).

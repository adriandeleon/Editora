---
title: Live Collab
description: "Edytuj ten sam projekt z innymi osobami w czasie rzeczywistym, każdy we własnej Editorze, z ich kursorami, imionami i funkcjami języka — bez konta i bez naszego serwera."
source: f4feeb5c2ce2
---

Live Collab pozwala kilku osobom edytować te same pliki w tym samym czasie, każdej
we własnej kopii Editory na własnym komputerze. Każdy widzi kursory i
zaznaczenia pozostałych w ich kolorze, z ich imieniem, a to, co właśnie wpisali,
pozostaje przez chwilę zabarwione.

Jedna osoba jest **gospodarzem**: edytowany jest jej projekt i jej pliki,
zapisywane na jej dysku. Pozostali **dołączają** za pomocą linku z zaproszeniem i klucza SSH.
Nie ma konta Editora ani serwera Editora: goście łączą się z
gospodarzem bezpośrednio albo przez host SSH, na który wszyscy możecie się zalogować, a połączenie
jest szyfrowane od końca do końca.

| Działanie | Polecenie |
| --- | --- |
| Udostępnienie projektu tego okna | `collab.shareProject` |
| Udostępnienie projektu przez host SSH | `collab.shareProjectSsh` |
| Udostępnienie samego aktywnego pliku | `collab.share` |
| Skopiowanie nowego zaproszenia | `collab.copyInvite` |
| Dołączenie | `collab.join` |
| Zakończenie udostępniania lub opuszczenie sesji | `collab.stop` |
| Okno narzędzi Live Collab | `tool.collaboration` |

## Bycie gospodarzem

Otwórz projekt i uruchom **Live Collab: Udostępnij projekt**. Editora zaczyna
nasłuchiwać i kopiuje link z zaproszeniem do schowka; wyślij go jednemu gościowi.
Każdy link jest ważny dla jednej osoby, jeden raz, przez dziesięć minut: **Kopiuj zaproszenie**
tworzy kolejny.

Gdy gość przychodzi, Editora pyta cię, czy go wpuścić: jako
**edytującego**, jako **oglądającego**, który tylko patrzy, czy wcale. Pokazuje imię,
które podał, i odcisk jego klucza SSH, i może zapamiętać klucz, aby ta sama
osoba następnym razem weszła bez pytania. Gość czeka trzy minuty na twoją
odpowiedź; potem pytanie się zamyka, a późna odpowiedź nikogo nie wpuszcza.
Imię ze znakami nowego wiersza lub innymi znakami sterującymi jest oczyszczane, a imię ze
znakiem `·` z nazwy agenta AI go traci, więc żaden gość nie może udawać czyjegoś agenta.

Goście docierają do twojego komputera pod adresem z zaproszenia: w tej samej
sieci, przez VPN lub Tailscale albo przez host SSH (poniżej). Editora wybiera
lokalny adres sieci, przez którą twój komputer łączy się z internetem,
pomijając mostki kontenerów i maszyn wirtualnych (`docker0`, `virbr0`,
`vboxnet0`…); Ustawienia → Live Collab ustawia inny adres oraz port.

### Co widzą goście

Goście przeglądają foldery twojego projektu w oknie narzędzi Live Collab i otwierają
stamtąd pliki. Nigdy nie widzą:

- tego, co ignoruje Git (twoich plików `.gitignore`, także zagnieżdżonych, oraz
  `node_modules`),
- plików `.git`, `.env` i `.env.*` ani folderów `.ssh` i `.gnupg`,
- kluczy, danych uwierzytelniających i zaszyfrowanych plików,
- dowiązań ani niczego spoza projektu, w żadnej pisowni (inna wielkość
  liter w macOS i Windows prowadzi do tego samego pliku i jest sprawdzana jako plik
  na dysku).

Plik, który otwiera gość, otwiera się po twojej stronie jako karta w tle, która zamyka się ponownie,
gdy żaden gość nie ma już otwartego pliku (lub gdy zakończysz udostępnianie), chyba że
na nią spojrzałeś albo ma niezapisane zmiany. Gość może mieć otwartych naraz do 64 plików.
Zapisywanie należy do ciebie:
**Zapisz** w karcie gościa prosi cię o zapisanie, z twoimi ustawieniami (kodowanie, znaki
końca wiersza, formatowanie przy zapisie), a karta gościa pokazuje, gdy twoja kopia ma niezapisane
zmiany. Zamknięcie karty pliku po twojej stronie kończy kopie tego pliku u gości.

Gość nie może zapisać pliku, który przy zapisie uruchamia kod na twoim komputerze:
skryptów budowania i wrapperów (`build.gradle`, `settings.gradle`, `pom.xml`,
`package.json`, `Cargo.toml`, `build.rs`, `Makefile`, `*.sbt`…) ani plików w
`.editora/`, `.vscode/` i `.mvn/`. Edytujący nadal mogą je zmieniać; zmiany
zostają w twojej niezapisanej kopii, pasek stanu mówi ci, kto prosił, a ty je sprawdzasz
i zapisujesz sam.

### Przez host SSH

Gdy goście nie mogą dotrzeć do twojego komputera, uruchom **Live Collab: Udostępnij projekt
przez host SSH…** i podaj host SSH, na który ty i oni możecie się zalogować:
`host`, `user@host:port` albo `Host` z twojego `~/.ssh/config`. Editora loguje się
tak jak dla [plików zdalnych](/docs/remote) i przekierowuje port na tym hoście do
twojej sesji; zaproszenie podaje ten host. Każdy gość loguje się tam na
własne konto.

Na tym komputerze nic nie jest instalowane i żaden port nie jest otwierany do sieci.
Host SSH widzi tylko zaszyfrowany ruch i nie może się pod ciebie podszyć: zaproszenie
przypina certyfikat twojej sesji. Musi zezwalać na przekierowanie TCP, tak jak OpenSSH
domyślnie. Jeśli twoje połączenie SSH zostanie zerwane, Editora loguje się ponownie i zachowuje
ten sam port, więc zaproszenia, które już wysłałeś, nadal działają.

## Dołączanie

Skopiuj link z zaproszeniem, uruchom **Live Collab: Dołącz** i sprawdź link, swoje
imię oraz klucz SSH, którym potwierdzasz, kim jesteś (z agenta SSH lub z `~/.ssh`).
Gdy gospodarz cię wpuści, okno narzędzi Live Collab pokazuje pliki projektu;
otwieraj je stamtąd (`Enter`, dwukrotne kliknięcie albo prawy przycisk ▸ Otwórz).

Twoje karty są kopiami: pliki zostają na komputerze gospodarza. Uzupełnianie, informacje po najechaniu,
przejście do definicji, odwołania, konspekt, zwijanie, podświetlanie semantyczne, podpowiedzi
wstawiane i problemy pochodzą z serwera języka **gospodarza**, tak jakby
projekt był twój. To, co zmieniałoby pliki, których gospodarz ci nie pokazał —
zmiana nazwy, szybkie poprawki, formatowanie — nie jest oferowane gościom. Przejście do definicji
w bibliotece otwiera jej źródło tylko do odczytu: tylko plik źródłowy w
folderze zależności lub zestawu narzędzi (`node_modules`, `~/.m2`, `~/.gradle`,
`~/.cargo`, `site-packages`…), nigdy plik, który ukrywa twoje udostępnienie, ani plik
z danymi uwierzytelniającymi, taki jak `gradle.properties` lub `settings.xml`.

Jeśli twoje połączenie zostanie zerwane, Editora przez dwie minuty łączy się ponownie i odzyskuje
każdy plik, który miałeś otwarty, bez żadnych strat.

## Kto jest gdzie

Okno narzędzi Live Collab wymienia wszystkich w sesji, plik, w którym każdy
jest, i jego rolę. Udostępnione karty oraz pliki w drzewie dołączonego projektu mają
kropkę w kolorze każdej osoby, która tam jest.

- **Śledź** otwiera plik, w którym ktoś jest, i utrzymuje jego kursor w widoku. Pisanie
  lub kliknięcie w edytorze kończy śledzenie.
- **Usuń** (tylko gospodarz) rozłącza gościa, który nie może połączyć się ponownie bez
  nowego zaproszenia; Editora najpierw pyta. Gość, którego połączenie zostało zerwane, jest
  wymieniony jako **ponowne łączenie** i też może zostać usunięty.
- **Zakończ udostępnianie** kończy sesję dla wszystkich; **Opuść** kończy ją dla ciebie.

## Agenci AI

Agent AI pracujący przez twoją Editorę — Claude Code lub inny klient
[serwera MCP Editory](/docs/mcp) albo panel Agent — bierze udział w
sesji jako osobny uczestnik. Gdy edytuje udostępniony plik, każdy widzi
jego tekst zabarwiony jego własnym kolorem, jego kursor z nazwą, taką jak
**Claude Code · Hana**, oraz wiersz dla niego w oknie narzędzi Live Collab, który
mówi, czyj to agent. Możesz go śledzić jak każdego innego.

Agent zawsze nosi nazwę osoby, przez której Editorę pracuje, więc
nie może udawać kogoś innego. Opuszcza sesję razem z tą osobą i
nie ma własnego przycisku Usuń: usunięcie osoby usuwa jej agentów.
Agent gościa może edytować tylko wtedy, gdy gość jest edytującym, a nie oglądającym.

## Ustawienia

Ustawienia → Live Collab:

- **Twoje imię**: to, co widzą inni. Puste oznacza twoje imię autora.
- **Klucz SSH do dołączania**: klucz, który Live Collab: Dołącz wybiera najpierw.
- **Port** i **Nasłuchuj na**: gdzie nasłuchuje twoja sesja, gdy jesteś gospodarzem (`0`:
  dowolny wolny port; puste: każdy interfejs sieciowy).
- **Adres w zaproszeniach**: adres, przez który goście do ciebie docierają, gdy nie
  jest to twój pierwszy adres lokalny (na przykład adres VPN lub Tailscale).
- **Etykiety z imieniem** i **Nowy tekst innych**: jak długo imię pozostaje nad
  kursorem kogoś po tym, jak się przesunie, i jak długo to, co wpisał, pozostaje zabarwione.

## Ograniczenia

- Sesja kończy się, gdy gospodarz wychodzi; nie można przekazać roli gospodarza.
- Udostępnić można tylko projekt na własnym komputerze gospodarza, a nie otwarty przez
  SFTP.
- Plik, którego tekst zajmuje więcej niż 16 MB, nie jest udostępniany. Udostępniony plik, który
  urośnie ponad to, co może przenieść jedna wiadomość (32 MB, na przykład po ogromnym wklejeniu po
  stronie gospodarza), kończy kopie tego pliku u gości.
- Goście nie mogą uruchamiać budowań, testów, sesji debugowania ani terminali gospodarza.
- Wpuszczenie **edytującego** oznacza powierzenie mu kodu, który działa na twoim
  komputerze, tak jak komuś, kto może wypychać do twojego repozytorium: może
  zmienić dowolny udostępniony plik źródłowy, a to, co zmieni, uruchamia się, gdy budujesz, testujesz
  lub uruchamiasz. Pliki ustawień budowania i uruchamiania wymagają twojego zapisu (powyżej), ale sprawdź,
  co edytujący zmienił, zanim cokolwiek uruchomisz. Osoby, którym aż tak nie
  ufasz, wpuszczaj jako oglądających.

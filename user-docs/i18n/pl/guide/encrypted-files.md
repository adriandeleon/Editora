---
title: Zaszyfrowane pliki
description: "Otwieraj, edytuj i zapisuj zaszyfrowane przez GnuPG pliki .gpg, .pgp i .asc jako zawarty w nich tekst, wybieraj, kto może je czytać, oraz podpisuj i weryfikuj tekst, za pomocą własnego gpg."
source: 3922f7f8a88d
---

Editora otwiera pliki zaszyfrowane przez [GnuPG](https://gnupg.org/) jako zawarty
w nich tekst i zapisuje je z powrotem zaszyfrowane. Otwórz `notes.md.gpg`, a
edytujesz plik Markdown, z podświetlaniem i podglądem Markdown; naciśnij Zapisz,
a plik na dysku zostanie zaszyfrowany dla tych samych osób i w tym samym
formacie co wcześniej. Zwykły tekst nigdy nie trafia na dysk, a Editora nie
dopuszcza go do miejsc, do których w innym wypadku kopiuje tekst otwartego pliku.

Editora używa zainstalowanego przez ciebie `gpg`, na tym komputerze, z twoim
zestawem kluczy, ustawieniami zaufania, kartami inteligentnymi i pamięcią
podręczną haseł. Nigdy nie prosi o eksport klucza. Jeśli GnuPG nie jest jeszcze
zainstalowany, zobacz [Instalacja GnuPG](#install-gnupg).

## Otwieranie zaszyfrowanego pliku

Plik, którego nazwa kończy się na `.gpg`, `.pgp` lub `.asc`, a zawartość jest
zaszyfrowaną wiadomością OpenPGP, otwiera się odszyfrowany. Nazwa bez
rozszerzenia szyfrowania decyduje o języku: `notes.md.gpg` to Markdown,
`config.yaml.asc` to YAML, `secrets.gpg` to zwykły tekst. Editora rozpoznaje
zaszyfrowane pliki po nazwie, więc zaszyfrowany plik z innym rozszerzeniem
otwiera się jako zwykły plik (binarny).

Plik `.asc`, który nie jest zaszyfrowaną wiadomością, otwiera się jako tekst,
którym jest. Gdy zawiera klucz publiczny OpenPGP, baner oferuje **Importuj klucz**.

Gdy otwierasz zaszyfrowany plik, GnuPG może poprosić o hasło (zobacz
[Hasła](#passphrases)). Editora odszyfrowuje w tle; karta pokazuje
**Odszyfrowywanie…** z przyciskiem **Anuluj**, dopóki nie skończy.

### Kłódka i element stanu Zaszyfrowany

Karta zaszyfrowanego pliku ma kłódkę, a pasek stanu pokazuje, dla kogo plik jest
zaszyfrowany:

| Element stanu | Znaczenie |
| --- | --- |
| **Zaszyfrowany · 2** | Zaszyfrowany dla kluczy publicznych dwóch osób. |
| **Zaszyfrowany · Hasło** | Zaszyfrowany hasłem. |
| **Zaszyfrowany · 2 (niezapisany)** | Zmieniłeś odbiorców; zmiana zadziała przy zapisie. |
| **Zablokowany** | Karta jest zablokowana: jej tekst nie jest odszyfrowany. |

Kliknij ten element albo uruchom **Szyfrowanie: Pokaż szczegóły szyfrowania**
(`crypto.showInfo`), aby otworzyć kartę szczegółów **Zaszyfrowano za pomocą GnuPG**:

- **Mogą odczytać**: każda osoba, dla której plik jest zaszyfrowany, oznaczona
  **Ty** przy twoich własnych kluczach oraz **Zweryfikowany** lub
  **Niezweryfikowany** zgodnie z twoimi ustawieniami zaufania GnuPG. Osoba, której
  klucza publicznego nie ma w twoim zestawie kluczy, jest oznaczona **Klucza nie
  ma w zestawie kluczy**; plik z hasłem pokazuje **Każdy, kto zna hasło**.
- **Plik**, **Format** (**Binarny (.gpg)** lub **ASCII armor (.asc)**) oraz
  **Podpis**, gdy plik jest podpisany.
- **Odzyskiwanie po awarii**: **Wyłączone dla zaszyfrowanych plików** (zobacz
  [Czego Editora nie wynosi](#what-editora-keeps-out-of-an-encrypted-file)).

Karta ma przyciski **Zmień odbiorców…**, **Usuń szyfrowanie…** i **Zablokuj plik**.

![release.md.gpg otwarty jako Markdown z kłódką na karcie i Zaszyfrowany · 2 na pasku stanu oraz karta Zaszyfrowano za pomocą GnuPG: Mogą odczytać Ada, oznaczona Ty i Zweryfikowany, oraz Sam, Zweryfikowany; Format Binarny (.gpg); Odzyskiwanie po awarii Wyłączone dla zaszyfrowanych plików; oraz przyciski Zmień odbiorców…, Usuń szyfrowanie… i Zablokuj plik](/screenshots/docs/encrypted-details.png "Zaszyfrowany plik Markdown i jego karta szczegółów.")

### Zablokowane karty

Karta, której plik nie jest odszyfrowany, jest *zablokowana*: zamiast bajtów
pliku pokazuje, co się stało, i następny krok.

| Karta mówi | Dlaczego | Przycisk |
| --- | --- | --- |
| *Anulowano pytanie o hasło.* | Zamknąłeś pytanie GnuPG. | **Odszyfruj** |
| *To hasło nie otworzyło pliku.* | Błędne hasło. | **Spróbuj ponownie** |
| *Żaden z Twoich kluczy nie może otworzyć tego pliku.* | Plik nie jest zaszyfrowany dla żadnego klucza prywatnego na tym komputerze. | (brak) |
| *GnuPG nie ma tu sposobu, by zapytać o hasło.* | gpg-agent nie ma pytania, które mógłby pokazać. | **Odszyfruj** (pyta Editora) |
| *GnuPG nie jest zainstalowany* | Editora nie może znaleźć `gpg`. Karta mówi, jak go zainstalować w twoim systemie. | **Otwórz Doctor**, **Ustaw ścieżkę gpg…** |
| *Odszyfrowany plik nie jest tekstem.* | Zaszyfrowany obraz, archiwum lub inny plik binarny. | **Odszyfruj do pliku…** |
| *Ten plik jest zbyt duży, by odszyfrować go do edytora.* | Większy niż 8 MB. | **Odszyfruj do pliku…** |
| *GnuPG nie mógł odszyfrować pliku.* | Cokolwiek innego; **Szczegóły** pokazują własny komunikat GnuPG. | **Spróbuj ponownie** |

Zablokowana karta zwykle ma też **Pokaż zaszyfrowany tekst**: plik w ASCII armor
pokazuje w karcie swoją postać tekstową, a plik binarny otwiera się w widoku
szesnastkowym.

**Przywrócone karty pozostają zablokowane.** Karty przywrócone z ostatniej sesji
są zablokowane, dopóki ich nie odszyfrujesz, więc uruchomienie nigdy nie pyta o
całą serię haseł. Taka karta mówi *Naciśnij Enter, aby odszyfrować. Zamknięcie
karty niczego nie zachowuje.* Naciśnij Enter albo kliknij **Odszyfruj**.

**Szyfrowanie: Zablokuj plik** (`crypto.lockFile`), dostępne też w menu
kontekstowym karty i na karcie szczegółów, odkłada otwarty zaszyfrowany plik: jego
tekst opuszcza pamięć, dopóki nie odszyfrujesz go ponownie. Najpierw zapisz plik;
Editora nie zablokuje pliku z niezapisanymi zmianami.

Gdy otwarty zaszyfrowany plik zmieni się na dysku, Editora wczytuje go ponownie
w zwykły sposób i odszyfrowuje nową zawartość.

![Zablokowana karta vendor.yaml.gpg: kłódka, vendor.yaml.gpg jest zablokowany, Zaszyfrowano dla: Release Team, Żaden z Twoich kluczy nie może otworzyć tego pliku, przycisk Pokaż zaszyfrowany tekst i odnośnik Szczegóły; pasek stanu pokazuje Zablokowany](/screenshots/docs/encrypted-locked.png "Plik zaszyfrowany dla kogoś innego pozostaje zablokowany.")

## Szyfrowanie pliku

**Szyfrowanie: Zaszyfruj plik…** (`crypto.encryptFile`) szyfruje aktywny plik.
Znajdziesz je w **Narzędzia ▸ Szyfrowanie**, a jako
**Zaszyfruj…** w menu kontekstowym karty i w menu kontekstowym pliku w drzewie
Projekt. Otwiera [wybór odbiorców](#the-recipient-picker),
a potem zapisuje zaszyfrowany plik obok oryginału: `notes.md` staje się
`notes.md.gpg` albo `notes.md.asc`, gdy wybierzesz format **ASCII armor (.asc)**.
Karta przełącza się na zaszyfrowany plik.

Zwykły oryginał zostaje na dysku, dopóki nie zdecydujesz. Mówi o tym baner,
który oferuje **Przenieś oryginał do kosza** lub **Zachowaj**; gdy Git śledzi
oryginał, baner dodaje, że Git ma też jego wcześniejsze wersje. Gdy
[Historia lokalna](/docs/local-history) przechowuje zwykłe kopie
oryginału, baner podaje, ile ich jest, i oferuje **Usuń historię…**, które pyta
przed ich usunięciem.

**Zapisz jako** pod nazwą kończącą się na `.gpg` lub `.asc` też szyfruje: Editora
otwiera wybór odbiorców przed zapisem. Karta bez tytułu jest szyfrowana w ten sposób.

## Wybór odbiorców

Wybór odbiorców decyduje, kto może otworzyć plik. Ma dwa tryby: **Klucze publiczne**
i **Hasło**.

**Klucze publiczne** wymienia klucze z twojego zestawu kluczy GnuPG: najpierw
twoje własne klucze, potem osoby, dla których szyfrowałeś ostatnio, a potem
wszystkich pozostałych według nazwy. Pisz, aby szukać po nazwie, adresie e-mail
lub identyfikatorze klucza; poruszaj się ↑ i ↓, zaznaczaj Spacją, zatwierdzaj
Enterem, a anuluj Esc. Możesz wybrać kilka osób naraz; każda może otworzyć plik
własnym kluczem prywatnym.

![Wybór Zaszyfruj README.md w trybie Klucze publiczne: Ada Lovelace i Sam Rivera zaznaczeni i pokazani jako etykiety, Release Team niezaznaczony, klucz tylko do podpisywania wyszarzony na dole, menu Format i przycisk Zaszyfruj dla osób: 2](/screenshots/docs/encrypt-recipients.png "Wybór odbiorców z dwiema wybranymi osobami; klucz, który może tylko podpisywać, jest na końcu listy.")

- **Twój własny klucz jest domyślnie dołączony**, więc możesz ponownie otworzyć
  plik. Wyłącz to w [Ustawienia ▸ Szyfrowanie](#settings) (**Zawsze dołączaj mój
  klucz**). Jeśli pominiesz swój klucz, wybór ostrzega *Nie będziesz mógł sam
  otworzyć tego pliku.*, a jego przycisk brzmi **Zaszyfruj bez mojego klucza**.
- **Klucze, których nie zweryfikowałeś**, są oznaczone **Niezweryfikowany**. Gdy
  wybierzesz taki klucz, wybór pokazuje jego pełny odcisk palca i prosi, abyś
  porównał go z właścicielem, zanim udostępnisz sekrety.
- **Klucze, które nie mogą szyfrować**, są na końcu listy z podanym powodem:
  **Wygasł**, **Unieważniony**, **Wyłączony**, **Nieprawidłowy** lub **Tylko do podpisywania**.
- **Importuj klucz publiczny…** dodaje klucz z pliku bez opuszczania wyboru.

Gdy nie ma żadnych kluczy, wybór o tym mówi i oferuje **Użyj zamiast tego
hasła** oraz **Importuj klucz publiczny…**.

**Hasło** szyfruje hasłem zamiast kluczami (szyfrowanie symetryczne): każdy, kto
zna hasło, może otworzyć plik. Wpisz je dwukrotnie. Editora trzyma hasło w
pamięci, dopóki plik jest otwarty, więc zapis nie pyta ponownie, i zapomina je
po zamknięciu karty.

Gdy szyfrujesz plik, wybór oferuje też **Format**: **Binarny (.gpg)** lub
**ASCII armor (.asc)**, czyli postać tekstową, którą można wkleić do e-maila.

### Domyślni odbiorcy folderu: .gpg-id

Folder może wskazać swoich domyślnych odbiorców w pliku `.gpg-id`: jeden
identyfikator klucza lub odcisk palca na wiersz, w formacie, którego używa
menedżer haseł [`pass`](https://www.passwordstore.org/). Gdy szyfrujesz plik,
który nie jest jeszcze zaszyfrowany, wybór zaczyna od osób z najbliższego
`.gpg-id` w folderze pliku lub powyżej (plus twój własny klucz). Dzięki temu
magazyn haseł otwarty w Editorze szyfruje nowe wpisy dla tych samych osób, dla
których zrobiłby to `pass`.

Dla pliku na tym komputerze wybór ma pole wyboru **Używaj tych odbiorców dla
nowych plików w *folder*/**, które zapisuje `.gpg-id` folderu.

### Zmiana tego, kto może czytać plik

**Szyfrowanie: Zmień odbiorców…** (`crypto.changeRecipients`) otwiera wybór dla
aktywnego zaszyfrowanego pliku, zaczynając od jego obecnych odbiorców. Zmiana
zadziała przy następnym zapisie (przycisk wyboru brzmi **Zastosuj przy zapisie**,
a element stanu pokazuje *(niezapisany)*). Uruchomienie **Zaszyfruj plik…** na
pliku, który jest już zaszyfrowany, robi to samo.

## Zapisywanie zaszyfrowanego pliku

**Zapis ponownie szyfruje plik** dla jego odbiorców, w jego formacie (binarnym
lub ASCII armor), zanim cokolwiek trafi na dysk: kopia zapasowa Editory i kroki
bezpiecznego zapisu widzą wyłącznie zaszyfrowane bajty.

**Zapis, którego nie da się zaszyfrować, niczego nie zapisuje.** Karta pokazuje
baner, który zaczyna się od *Nie zapisano.* i mówi dlaczego, na przykład:

- *Klucza publicznego …  nie ma w Twoim zestawie kluczy, więc nie można
  zaszyfrować dla niego pliku. Zaimportuj klucz lub zmień odbiorców.*
- *Ten plik otwiera się hasłem, a Editora go nie ma. Wybierz hasło za pomocą
  Zmień odbiorców.*
- *Klucz odbiorcy nie może szyfrować: wygasł, został unieważniony lub służy
  tylko do podpisywania.*
- *GnuPG nie jest zainstalowany, więc nie można było zaszyfrować pliku.*

Twoje zmiany zostają w karcie; usuń przyczynę i zapisz ponownie.

**Zapisz jako pod zwykłą nazwą najpierw pyta.** Zapisanie tekstu zaszyfrowanego
pliku pod nazwą bez `.gpg`, `.pgp` lub `.asc` pokazuje *Zapisać bez szyfrowania?*:
nowy plik to zwykły tekst, który może przeczytać każdy, kto może czytać folder.
Kliknij **Zapisz bez szyfrowania**, aby kontynuować; zaszyfrowany oryginał
pozostaje bez zmian. Zapisz jako pod inną nazwą `.gpg` lub `.asc` zachowuje plik
zaszyfrowany, w formacie wskazanym przez nową nazwę.

**Szyfrowanie: Usuń szyfrowanie…** (`crypto.removeEncryption`) robi to samo
celowo: po pytaniu zapisuje tekst jako zwykły plik obok
(`notes.md.gpg` → `notes.md`), a karta staje się tym plikiem.

## Polecenia szyfrowania

Wszystkie są w **Narzędzia ▸ Szyfrowanie** i w palecie poleceń. Tryb
uproszczonego interfejsu nie ma menu Narzędzia, więc tam są w palecie.

| Działanie | Polecenie |
| --- | --- |
| Zaszyfrowanie aktywnego pliku | `crypto.encryptFile` |
| Zmiana tego, dla kogo zaszyfrowany jest aktywny plik | `crypto.changeRecipients` |
| Zapisanie aktywnego zaszyfrowanego pliku jako zwykłego tekstu | `crypto.removeEncryption` |
| Zablokowanie aktywnego zaszyfrowanego pliku | `crypto.lockFile` |
| Pokazanie karty szczegółów szyfrowania | `crypto.showInfo` |
| Zaszyfrowanie zaznaczonego tekstu | `crypto.encryptSelection` |
| Odszyfrowanie wiadomości ASCII armor przy kursorze | `crypto.decryptBlock` |
| Zapisanie odszyfrowanej zawartości do pliku | `crypto.decryptToFile` |
| Jawne podpisanie aktywnego tekstu | `crypto.clearSign` |
| Zapisanie oddzielonego podpisu aktywnego pliku | `crypto.signDetached` |
| Weryfikacja podpisu | `crypto.verifySignature` |
| Import kluczy publicznych do zestawu kluczy | `crypto.importPublicKey` |
| Odszyfrowanie zablokowanego pliku w aktywnej karcie (jego przycisk **Odszyfruj** lub **Spróbuj ponownie**) | `crypto.decryptLocked` |
| Zatrzymanie trwającego odszyfrowywania | `crypto.cancelDecrypt` |
| Przeniesienie do kosza niezaszyfrowanego oryginału wskazanego na banerze karty | `crypto.trashOriginal` |
| Ustawienie programu `gpg` | `crypto.setGpgPath` |
| Zmiana ustawienia szyfrowania z palety | `crypto.changeSetting` |

Żadne nie ma domyślnego skrótu; przypisz go w [Mapy klawiszy i skróty klawiszowe](/docs/keymaps/).

### Część tekstu

**Szyfrowanie: Zaszyfruj zaznaczenie…** (`crypto.encryptSelection`) zastępuje
zaznaczony tekst wiadomością ASCII armor dla wybranych osób, na przykład sekret
w notatce lub e-mailu, które poza tym są jawne. Jeśli tekst zmieni się, gdy
GnuPG pracuje, nic nie zostanie zastąpione.

**Szyfrowanie: Odszyfruj blok przy kursorze** (`crypto.decryptBlock`) odszyfrowuje
wiadomość ASCII armor (`-----BEGIN PGP MESSAGE-----` … `-----END PGP MESSAGE-----`),
w której stoi kursor, i pokazuje jej tekst na karcie tylko do odczytu
**Odszyfrowana wiadomość** z przyciskami **Kopiuj**, **Zastąp blok tekstem** i
**Zamknij** (`crypto.copyPeeked`, `crypto.replacePeeked`). Zastąpienie w
zaszyfrowanym pliku jest bezpieczne: zapis ponownie szyfruje cały plik.
Zastąpienie w zwykłym pliku umieszcza sekret w tym pliku jako zwykły tekst, o
czym karta informuje.

**Szyfrowanie: Odszyfruj do pliku…** (`crypto.decryptToFile`) zapisuje
odszyfrowaną zawartość zaszyfrowanego pliku do wybranego pliku, dla zawartości,
która nie jest tekstem lub jest zbyt duża do edycji. Działa też na zablokowanej karcie.

### Klucze

**Szyfrowanie: Importuj klucz publiczny…** (`crypto.importPublicKey`) dodaje
klucze publiczne z wybranego pliku albo z otwartego pliku `.asc` do twojego
zestawu kluczy GnuPG i podaje, ile z nich było nowych. Otwarty klucz publiczny
`.asc` oferuje też **Importuj klucz** na banerze.

### Podpisy

Podpisywanie używa twojego klucza prywatnego, więc GnuPG może poprosić o jego hasło.

- **Szyfrowanie: Podpisz tekst jawnie** (`crypto.clearSign`) opakowuje aktywny
  tekst w podpis jawny (`-----BEGIN PGP SIGNED MESSAGE-----`): tekst pozostaje
  czytelny, a każdy, kto ma twój klucz publiczny, może sprawdzić, że się nie zmienił.
- **Szyfrowanie: Podpisz plik (oddzielony)** (`crypto.signDetached`) zapisuje
  `file.asc` obok zapisanego pliku, czyli osobny podpis, który inni mogą
  sprawdzić. Najpierw zapisz plik, aby podpis odpowiadał temu, co jest na dysku.
- **Szyfrowanie: Zweryfikuj podpis** (`crypto.verifySignature`) sprawdza tekst
  podpisany jawnie, aktywny plik względem leżącego obok `.asc` lub `.sig`
  albo, w otwartym pliku podpisu, plik, który ten podpis podpisuje. Wynik podaje
  podpisującego i mówi, czy podpis jest prawidłowy, czy jego klucz jest
  zweryfikowany oraz czy podpis lub klucz wygasł albo został unieważniony.
  *Nieprawidłowy podpis* oznacza, że tekst zmieniono po podpisaniu.

## Hasła

Domyślnie **o hasła pyta GnuPG** własnym oknem gpg-agent (jego *pinentry*), a
pamięć podręczna haseł GnuPG działa tak jak w terminalu. Editora nigdy nie widzi
hasła.

**Editora pyta** we własnym oknie i przekazuje hasło prosto do GnuPG, nie
zachowując go, gdy:

- gpg-agent nie może tu pokazać pytania, bo jego pinentry wymaga terminala albo
  pinentry nie ma. Okno pytania o tym mówi.
- plik jest zaszyfrowany wyłącznie hasłem. Editora trzyma to hasło w pamięci,
  dopóki karta jest otwarta, więc zapis nie pyta ponownie, i zapomina je po
  zamknięciu karty.
- wybierzesz **Editora** jako **Pytanie o hasło** w
  [Ustawienia ▸ Szyfrowanie](#settings).

Aby zamiast pinentry w terminalu używać okna dialogowego GnuPG, zainstaluj
graficzne pinentry (`pinentry-mac`, `pinentry-gnome3` lub `pinentry-qt`) i ustaw
`pinentry-program` w `~/.gnupg/gpg-agent.conf`. Wiersz **Pytanie o hasło** w
Doctorze pokazuje, którego używa gpg-agent.

![Okno pytania o hasło Editory nad kartą wifi.txt.gpg, pliku zaszyfrowanego wyłącznie hasłem: Podaj hasło do wifi.txt.gpg, pole hasła oraz przyciski Anuluj i Odszyfruj](/screenshots/docs/encrypted-passphrase.png "Plik zaszyfrowany tylko hasłem: Editora sama pyta o hasło.")

## Czego Editora nie wynosi z zaszyfrowanego pliku

Gdy zaszyfrowany plik jest otwarty, Editora traktuje jego tekst jako poufny i
nie dopuszcza go do niczego, co w innym wypadku zapisałaby lub wysłała gdzie indziej:

- **Brak odzyskiwania po awarii.** Editora nie przechowuje kopii odzyskiwania
  niezapisanych zmian zaszyfrowanego pliku, więc przepadną, jeśli Editora ulegnie
  awarii. Zapisuj często albo włącz automatyczny zapis. (Kopia wykonana, zanim
  plik został zaszyfrowany, jest usuwana).
- **Brak Historii lokalnej.** Dla zaszyfrowanych plików nic nie jest zapisywane.
  Plik `.asc`, który nie jest zaszyfrowaną wiadomością, taki jak klucz publiczny
  czy podpis, jest zapisywany jak każdy inny plik tekstowy.
- **Zakładki i punkty przerwania** zachowują tylko numery wierszy, a nie tekst wiersza.
- **Brak notatek osobistych**: notatka zachowuje niezaszyfrowaną kopię tekstu,
  którego dotyczy.
- **Brak serwerów języka**, chyba że włączysz **Pozwól serwerom języka czytać
  zaszyfrowane pliki** w Ustawienia ▸ Szyfrowanie. Serwer języka dostaje cały
  odszyfrowany tekst i może go przechowywać we własnej pamięci podręcznej lub dziennikach.
- **Brak agentów, klientów MCP i akcji AI**: wbudowany agent i klienci MCP nie
  mogą czytać pliku, a akcje AI nigdzie nie wysyłają jego tekstu.
- **Brak podglądu HTML na żywo**: zaszyfrowana strona nie ma globusa,
  odszyfrowany tekst nigdy nie trafia do serwera podglądu, a pliki `.gpg`, `.asc`
  i `.pgp` nigdy nie są udostępniane, bo każdy skrypt uruchamiany przez
  podglądaną stronę mógłby je odczytać. Dotyczy to też pliku, który szyfrujesz,
  gdy podgląd działa: po **Zaszyfruj plik…** stary adres udostępnia tylko
  niezaszyfrowany plik pozostawiony na dysku, jeśli go zachowałeś, a nigdy twoje
  zmiany (zobacz [Podgląd HTML na żywo](/docs/html-live-preview#encrypted-files)).
- **Brak pasków zmian Git i blame**, brak podglądów diagramów (renderują się
  przez pliki tymczasowe; bloki Mermaid w zaszyfrowanym pliku Markdown wyświetlają
  się jako kod), a Zamień w plikach nie przepisuje zaszyfrowanych plików, które
  nie są otwarte.
- **Eksport, drukowanie i narzędzia zewnętrzne najpierw pytają**, raz na kartę:
  eksport lub drukowanie zapisuje tekst bez szyfrowania, a narzędzie zewnętrzne
  dostaje odszyfrowany tekst.

Zaszyfrowane pliki na [zdalnym hoście](/docs/remote/), w kontenerze lub w WSL są
czytane i zapisywane jako zaszyfrowane bajty; odszyfrowywane są na twoim
komputerze, tam gdzie są twoje klucze.

## Ustawienia

**Ustawienia ▸ Szyfrowanie**:

| Ustawienie | Co robi |
| --- | --- |
| **Ścieżka gpg** | Zostaw puste, aby szukać `gpg` w PATH i w typowych folderach instalacji (GPG Suite, Gpg4win, Git for Windows). Strona pokazuje, który `gpg` został znaleziony. |
| **Zawsze dołączaj mój klucz** | Domyślnie włączone: plik, który szyfrujesz dla innych osób, jest zaszyfrowany także dla ciebie. |
| **Pytanie o hasło** | **GnuPG (gpg-agent)** (domyślnie) lub **Editora**. Editora zawsze pyta o hasło dla plików zaszyfrowanych tylko hasłem oraz zawsze wtedy, gdy GnuPG nie może pokazać własnego pytania. |
| **Pozwól serwerom języka czytać zaszyfrowane pliki** | Domyślnie wyłączone. |

## Doctor

**Widok: Doctor** ma sekcję **Szyfrowanie** z dwoma wierszami:

- **GnuPG**: `gpg`, którego używa Editora, i jego wersja albo *Nie zainstalowano.
  Potrzebują go tylko zaszyfrowane pliki.*
- **Pytanie o hasło**: pinentry, którego używa gpg-agent. Ostrzeżenie oznacza, że
  GnuPG nie może pokazać swojego pytania w Editorze (pinentry w terminalu albo
  brak pinentry), więc pyta Editora; podaje też, jak zainstalować graficzne
  pinentry. Gdy w Ustawieniach wybrana jest **Editora**, wiersz mówi *Pyta Editora (Ustawienia)*.

## Instalacja GnuPG

GnuPG jest potrzebny tylko dla zaszyfrowanych plików. Zainstaluj go, a potem
otwórz plik ponownie (lub kliknij **Odszyfruj**); jeśli Editora nadal go nie
znajduje, ustaw **Ścieżka gpg** w Ustawienia ▸ Szyfrowanie.

- **macOS**: `brew install gnupg` przez [Homebrew](https://brew.sh/) albo zainstaluj
  [GPG Suite](https://gpgtools.org/), który zawiera graficzne okno haseł.
  GnuPG z Homebrew zwykle ma pinentry w terminalu, więc Editora sama pyta o
  hasła; aby mieć własne okno GnuPG, wykonaj
  `brew install pinentry-mac` i ustaw je jako `pinentry-program` w `~/.gnupg/gpg-agent.conf`.
- **Linux**: zainstaluj pakiet `gnupg`: `sudo apt install gnupg` w Debianie
  i Ubuntu, `sudo dnf install gnupg2` w Fedorze. Większość środowisk graficznych
  już go ma, razem z graficznym pinentry.
- **Windows**: zainstaluj [Gpg4win](https://www.gpg4win.org/). Editora znajduje
  też `gpg` dostarczany z Git for Windows.

Jeśli nie masz jeszcze klucza, utwórz go poleceniem `gpg --full-generate-key` (lub
w Kleopatrze w Windows, GPG Keychain w macOS) albo szyfruj hasłem.

## Wtyczka GnuPG

Szyfrowanie jest częścią Editory, a nie wtyczką. Wtyczka `gpg-tools` z rejestru
została wycofana: zobacz [wycofane wtyczki](/docs/plugins#publishing).

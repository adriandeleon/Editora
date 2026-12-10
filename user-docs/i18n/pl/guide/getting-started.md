---
title: Pierwsze kroki
description: "Zainstaluj Editorę, otwórz pierwszy plik i poznaj podstawy pracy z klawiatury."
source: a4694eb0183f
---

Zainstaluj Editorę, otwórz folder lub plik i poznaj kilka klawiszy, dzięki
którym działa szybko.

## Instalacja

Każde wydanie ma natywne pakiety z własnym środowiskiem uruchomieniowym Javy, więc
nie trzeba instalować niczego więcej. Pobierz je ze
[strony wydań](https://github.com/adriandeleon/Editora/releases/latest) (albo
przyciskiem dopasowanym do systemu na [stronie głównej](/)) lub pozwól, by menedżer pakietów
pobierał i aktualizował Editorę za ciebie.

| Twój system | Najlepszy wybór | Działa też |
| --- | --- | --- |
| Mac z Apple Silicon | [Homebrew](#package-managers) lub `Editora-<version>-macos-arm64.dmg` | |
| Mac z procesorem Intel | `Editora-<version>-macos-x64.dmg` | |
| Windows x64 | `Editora-<version>-windows-x64.msi` | Przenośny jar |
| Debian, Ubuntu, Mint (x64) | [Repozytorium apt](#package-managers) | `.deb`, `.AppImage`, `.tar.gz` |
| Fedora, RHEL, openSUSE (x64) | `Editora-<version>-linux-x64.rpm` | `.AppImage`, `.tar.gz` |
| Każdy inny Linux (x64) | `.AppImage` lub `.tar.gz` | Przenośny jar |
| Linux arm64 | `Editora-<version>-linux-arm64.tar.gz` | Przenośny jar |

Jeśli masz już JDK 25, jest też przenośny jar dla Linuksa x64, Linuksa
arm64 i Windows x64 (`Editora-<version>-linux-x64.jar` i tak dalej), uruchamiany przez
`java -jar`; zobacz [opis wiersza poleceń](/docs/cli). Każdy jar jest zbudowany dla
swojej platformy, więc weź ten, który pasuje do twojego systemu.

### macOS

Pobierz plik `.dmg` dla swojego Maca (`macos-arm64` dla Apple Silicon, `macos-x64`
dla procesora Intel), otwórz go i przeciągnij Editorę do folderu Programy (Applications).

### Windows

Uruchom plik `.msi` (x64). Instaluje on Editorę dla wszystkich użytkowników komputera, więc
Windows prosi o uprawnienia administratora. Instalator pozwala wybrać folder
i dodaje grupę w menu Start oraz skrót na pulpicie.

### Linux

Wybierz format, który pasuje do twojego systemu. `.deb`, `.rpm` i `.AppImage` są tylko
dla x64; `.tar.gz` jest dostępny dla x64 i arm64. W Debianie i Ubuntu
[repozytorium apt](#package-managers) instaluje ten sam `.deb` i dba o jego
aktualność.

```bash
# Debian / Ubuntu: adds an `editora` command and a menu entry
sudo apt install ./Editora-<version>-linux-x64.deb

# Fedora / RHEL / openSUSE: adds a menu entry; the launcher is /opt/editora/bin/editora
sudo dnf install ./Editora-<version>-linux-x64.rpm

# AppImage: no install step
chmod +x Editora-<version>-linux-x64.AppImage
./Editora-<version>-linux-x64.AppImage

# Tarball (x64 or arm64): adds an `editora` command and a menu entry
tar xzf Editora-<version>-linux-x64.tar.gz && cd editora-x86_64
./install.sh          # per-user  -> ~/.local/editora  (+ ~/.local/bin/editora)
sudo ./install.sh     # system    -> /opt/editora       (+ /usr/local/bin/editora)
./install.sh --uninstall   # remove it again
```

Archiwum tar działa też na miejscu, bez instalacji: `./Editora/bin/Editora`
z rozpakowanego folderu. Dla arm64 użyj `linux-arm64` w nazwie pliku
i `cd editora-aarch64`.

Pakiet `.deb` dodaje też drugą pozycję menu, *Editora Expert Mode*, która otwiera
plik w jednym oknie z minimalną ilością elementów interfejsu (zobacz
[tryby skupienia](/docs/workspace-layout#focus-modes)), i ustawia ją jako domyślną
w całym systemie dla plików tekstowych i źródłowych. Twój własny wybór jako użytkownika nadal ma pierwszeństwo, a
poprzednie ustawienia domyślne wracają po odinstalowaniu pakietu. W
[opisie wiersza poleceń](/docs/cli) znajdziesz, gdzie w każdym pakiecie leży
program uruchamiający.

### Menedżery pakietów

Menedżer pakietów pobiera Editorę, sprawdza pobrany plik za ciebie i instaluje
nowe wydania razem z pozostałymi aktualizacjami. Wbudowane sprawdzanie aktualizacji Editory informuje, że
istnieje nowsza wersja, a **Zaktualizuj Editorę** pokazuje polecenie menedżera
pakietów; samą aktualizację wykonuje menedżer pakietów.

**Homebrew (Mac z Apple Silicon).** Editora jest caskiem we własnym tapie. Maki
z procesorem Intel używają pliku `.dmg` dla `macos-x64` opisanego wyżej.

```bash
brew install --cask adriandeleon/tap/editora   # install
brew upgrade --cask editora                    # update to the latest release
brew uninstall --cask editora                  # remove it
```

Cask instaluje do folderu Programy tę samą podpisaną i poświadczoną notarialnie aplikację co
plik `.dmg`.

**apt (Debian, Ubuntu i pochodne, x64).** Editora jest w
[Vitrinie](https://vitrina-project.dev), repozytorium apt Editory i jej
siostrzanych aplikacji, podpisanym tym samym kluczem wydań co pliki do pobrania (zobacz
[Sprawdzanie pobranego pliku](#checking-a-download)). Dodaj repozytorium raz:

```bash
sudo install -d -m 0755 /etc/apt/keyrings
curl -fsSL https://vitrina-project.dev/vitrina.asc | sudo tee /etc/apt/keyrings/vitrina.asc > /dev/null
sudo tee /etc/apt/sources.list.d/vitrina.sources > /dev/null <<'EOF'
Types: deb
URIs: https://vitrina-project.dev/apt
Suites: stable
Components: main
Architectures: amd64 arm64
Signed-By: /etc/apt/keyrings/vitrina.asc
EOF
sudo apt update
```

Następnie:

```bash
sudo apt install editora      # install
sudo apt update && sudo apt install --only-upgrade editora   # update it
sudo apt remove editora       # remove it
```

Instaluje to ten sam `.deb` co plik do pobrania, więc wszystko, co powiedziano wyżej o `.deb`,
pozostaje prawdą. Vitrina zawiera tylko najnowsze wydanie i przejmuje nowe
w ciągu doby od jego publikacji. Pakiet `.deb` zainstalowany wcześniej ręcznie
zostanie zaktualizowany na miejscu przez `apt upgrade` po dodaniu repozytorium.

Pakiet winget dla Windows jest w drodze, ale jeszcze niedostępny; do tego czasu
używaj pliku `.msi`.

### Sprawdź, czy działa

Zapytaj zainstalowany program uruchamiający o wersję. Wypisuje ją i kończy działanie
bez otwierania okna:

| Pakiet | Polecenie |
| --- | --- |
| `.deb`, apt, `.tar.gz` | `editora --version` |
| `.rpm` | `/opt/editora/bin/editora --version` |
| `.AppImage` | `./Editora-<version>-linux-x64.AppImage --version` |
| macOS (`.dmg` lub Homebrew) | `/Applications/Editora.app/Contents/MacOS/Editora --version` |
| Windows `.msi` | `editora-cli --version` (w nowym terminalu, aby obowiązywała zaktualizowana zmienna `PATH`) |
| Przenośny jar | `java -jar Editora-<version>-<platform>.jar --version` |

Następnie uruchom Editorę z menu, z Launchpada lub z menu Start.
**`View: Doctor`** (w menu Narzędzia) wyświetla narzędzia znalezione w twoim systemie;
zobacz [Doctor](/docs/doctor).

### Pierwsze uruchomienie

Aplikacja dla macOS jest podpisana certyfikatem Developer ID i poświadczona notarialnie przez Apple.
Przy pierwszym otwarciu macOS raz pyta, czy otworzyć aplikację pobraną
z Internetu; kliknij **Otwórz**.

Instalator dla Windows jest **niepodpisany**, więc SmartScreen blokuje plik `.msi`, dopóki
na to nie zezwolisz, a następujące po tym okno uprawnień administratora podaje wydawcę jako
*Nieznany*. Kroki opisano w części
[Rozwiązywanie problemów](/docs/troubleshooting#a-launcher-is-blocked-on-first-run).

### Sprawdzanie pobranego pliku

Każde wydanie podaje sumę SHA-256 każdego pliku w `checksums_sha256.txt`.
Pobierz go do tego samego folderu co plik, a następnie:

```bash
# Linux
sha256sum --ignore-missing -c checksums_sha256.txt

# macOS
grep macos-arm64.dmg checksums_sha256.txt | shasum -a 256 -c   # macos-x64.dmg on Intel
```

```powershell
# Windows (PowerShell): prints True when the file matches
$f = "Editora-<version>-windows-x64.msi"
(Get-FileHash $f).Hash -eq ((Select-String $f checksums_sha256.txt).Line -split '\s+')[0]
```

Pliki dla Linuksa (`.deb`, `.rpm`, `.AppImage` i `.tar.gz`) mają obok siebie
podpis OpenPGP (`.asc`), złożony kluczem wydań dołączonym
do wydania jako `editora-signing-key.asc` (odcisk palca
`8486 A7AF 4FC8 FEE9 3D83 CDB4 EA5F A138 C2C0 9C4A`):

```bash
gpg --import editora-signing-key.asc
gpg --verify Editora-<version>-linux-x64.deb.asc Editora-<version>-linux-x64.deb
```

Pakiety `.rpm` i `.deb` są też podpisane wewnątrz, na potrzeby `rpm -K`, dnf i
`debsig-verify`.

Każdy plik wydania ma też poświadczenie pochodzenia builda: podpisany zapis
tego, że plik zbudował workflow wydań repozytorium Editory z
otagowanego commita. Dla pliku `.msi` dla Windows jest to jedyny podpis. Za pomocą
[GitHub CLI](https://cli.github.com/), w dowolnym systemie:

```bash
gh attestation verify Editora-<version>-windows-x64.msi \
  --repo adriandeleon/Editora --source-ref refs/tags/v<version>
```

Użyj nazwy pobranego pliku; polecenie jest takie samo dla
`.dmg`, pakietów dla Linuksa i plików jar.

### Aktualizacja i usuwanie

Editora sprawdza, czy jest nowsze wydanie, najwyżej raz dziennie, a pasek stanu
pokazuje wtedy **Aktualizacja: X.Y.Z**. Kliknij ją, **Dostępna aktualizacja** w oknie O programie albo uruchom
**Pomoc → Zaktualizuj Editorę** (`help.updateEditora`), aby zobaczyć informacje o wydaniu i sposób
aktualizacji tej kopii Editory. **Pomoc → Sprawdź aktualizacje** pyta od razu i otwiera
ten sam panel, gdy znajdzie nowsze wydanie. Editora rozpoznaje, jak została zainstalowana (Homebrew,
`.dmg`, `.msi`, repozytorium apt, `.deb`, `.rpm`, AppImage,
archiwum tar lub jar), i pokazuje odpowiedni wiersz poniższej tabeli:

- **Dla menedżera pakietów** polecenie, z przyciskiem **Kopiuj polecenie**.
- **Dla pliku do pobrania** przycisk **Pobierz** dla pliku przygotowanego dla twojego systemu
  i procesora.

Editora niczego nie instaluje ani nie uruchamia polecenia za ciebie i nigdy
nie zastępuje plików, którymi zarządza menedżer pakietów.

| Pakiet | Aktualizacja | Usuwanie |
| --- | --- | --- |
| macOS `.dmg` | Przeciągnij nową Editorę do folderu Programy i zastąp starą | Przenieś Editorę z folderu Programy do Kosza |
| Cask Homebrew | `brew upgrade --cask editora` | `brew uninstall --cask editora` (`~/.editora/` zostaje) |
| Windows `.msi` | Uruchom nowy plik `.msi`; zastępuje zainstalowaną wersję | W Ustawieniach Windows **Aplikacje → Zainstalowane aplikacje**, a potem **Odinstaluj** przy Editorze |
| `.deb` | `sudo apt install ./Editora-<version>-linux-x64.deb` | `sudo apt remove editora` |
| Repozytorium apt | `sudo apt update && sudo apt install --only-upgrade editora` | `sudo apt remove editora` |
| `.rpm` | `sudo dnf install ./Editora-<version>-linux-x64.rpm` | `sudo dnf remove editora` |
| `.AppImage` | Zastąp plik nowym | Usuń plik |
| `.tar.gz` | Rozpakuj nowe archiwum tar i uruchom jego `./install.sh` (z `sudo` dla instalacji systemowej) | `./install.sh --uninstall` (z `sudo` dla instalacji systemowej) |
| Przenośny jar | Zastąp plik jar | Usuń plik jar |

Usunięcie Editory pozostawia ustawienia w
[folderze konfiguracji](/docs/configuration) (`~/.editora/`); usuń też ten folder, aby
je usunąć.

### Albo uruchom ze źródeł

Wymaga JDK 25+. Wrapper Mavena jest dołączony (w Windows użyj `mvnw.cmd`).

```bash
git clone https://github.com/adriandeleon/Editora.git
cd Editora
./mvnw javafx:run           # run the app
./mvnw -Pfatjar package     # build a self-contained jar
java -jar target/Editora-*.jar
```

## Otwórz folder lub plik

Świeża instalacja otwiera się na karcie **Ekran powitalny**. Na górze pyta **Które klawisze
znają twoje palce?**: kliknij Emacs, CUA, Sublime Text, VS Code lub IntelliJ
IDEA, a wszystkie skróty w Editorze za tym pójdą, albo **Zostaw Emacs**. Pyta tylko raz;
część [Wybierz mapę klawiszy](#choose-your-keymap) poniżej opisuje, jak zmienić to później. Pod spodem
pytanie **Sprawdzać nowe wersje?** dotyczy tego, czy Editora może raz dziennie pytać GitHub o
nowsze wydanie (**Sprawdzaj codziennie** lub **Nie sprawdzaj**); nic nie jest wysyłane, dopóki
nie odpowiesz, a **Ustawienia → Zaawansowane** zmieniają to później. Przyciski pod nimi
to najszybsza droga do pracy:

- **Otwórz folder…** otwiera folder jako projekt, z drzewem plików w
  oknie narzędzi Projekt. Kliknięcie otwiera systemowe okno wyboru folderu; skrót
  otwiera własny monit folderu Editory, w którym wpisujesz ścieżkę. To zwykły sposób pracy nad bazą kodu; każdy projekt
  dostaje własne okno i pamięta swoje otwarte pliki.
- **Otwórz plik…** otwiera pojedynczy plik.
- **Nowy plik** tworzy pusty bufor, a **Klonuj repozytorium Git…** pobiera
  repozytorium i je otwiera.

Każdy z nich jest też poleceniem w palecie. Otwórz stronę ponownie w dowolnej chwili
przez **Pomoc → Ekran powitalny** lub *Widok: Ekran powitalny* w palecie.

![Karta Ekran powitalny z logo Editory, listą Start (Nowy plik, Otwórz plik, Otwórz folder jako projekt, Klonuj repozytorium Git, Paleta poleceń) ze skrótami oraz listami Ostatnie projekty i Ostatnie pliki](/screenshots/docs/welcome.png "Ekran powitalny: otwórz folder lub plik i zmień mapę klawiszy lub motyw na tej samej stronie.")

Strona pokazuje też używaną mapę klawiszy i motyw; kliknij jedno z nich, aby je zmienić.
Editora startuje z mapą klawiszy Emacs, więc skróty wyglądają jak `C-x C-f`
(Ctrl+X, potem Ctrl+F) i `M-x` (Alt+X). Jeśli wolisz, wybierz tam mapę klawiszy VS Code, IntelliJ, Sublime
lub CUA, a każdy pokazywany skrót przejdzie na zapis właściwy dla twojej
platformy. Zobacz [Mapy klawiszy](/docs/keymaps).

Ponowne uruchomienie Editory, gdy już działa, nie otwiera drugiego edytora:
uruchomienie trafia do tego, który już działa. A jeśli edytor kiedyś zatrzyma się bez
normalnego zamknięcia, przy następnym uruchomieniu zaproponuje przywrócenie niezapisanych zmian; zobacz
[odzyskiwanie po awarii](/docs/undo-history#crash-recovery).

## Wybierz mapę klawiszy

Editora ma pięć map klawiszy: **Emacs** (domyślna), **CUA**, **Sublime Text**,
**VS Code** i **IntelliJ IDEA**. Ekran powitalny pyta o wybór przy pierwszym
uruchomieniu. Aby zmienić ją później: otwórz Ustawienia (koło zębate na pasku narzędzi
albo „Ustawienia” w palecie), przejdź do **Mapy klawiszy** i wybierz jedną. Zmiana działa
od razu, a każdy skrót pokazywany w menu, podpowiedziach i palecie za nią podąża.
Zobacz [Mapy klawiszy i skróty klawiszowe](/docs/keymaps).

### Jak czytać zapis klawiszy

Ta dokumentacja zapisuje kombinacje mapy klawiszy Emacs po emacsowemu:

- `C-` to **Ctrl**, `M-` to **Alt** (**Option** w macOS), a `S-` to
  **Shift**. Zatem `M-x` to Alt+X, a `C-S-f` to Ctrl+Shift+F.
- Spacja oddziela kroki sekwencji: `C-x C-f` to Ctrl+X, potem Ctrl+F.
- `C-g` anuluje częściowo wpisaną sekwencję.

## Na początek

Editora jest przede wszystkim do obsługi z klawiatury. Te klawisze pozwolą Ci ruszyć:

| Co zrobić | Mapa klawiszy Emacs | Mapa klawiszy VS Code |
| --- | --- | --- |
| Otwórz paletę poleceń (wszystko tu jest) | `M-x` | `Ctrl+Shift+P` lub `F1` |
| Otwórz plik (po ścieżce; w VS Code po nazwie w projekcie) | `C-x C-f` | `Ctrl+P` |
| Zapisz | `C-x C-s` | `Ctrl+S` |
| Przejdź do symbolu w pliku | `M-g i` | `Ctrl+Shift+O` |
| Przełączaj się między otwartymi plikami | `C-x b` | (paleta) |
| Znajdź w bieżącym pliku | `C-s` | `Ctrl+F` |
| Szukaj wszędzie | `M-S-x` | `Ctrl+Shift+E` |
| Przełącz zakładkę | `C-c m` | (paleta) |
| Otwórz Ustawienia | (paleta) | `Ctrl+,` |

W macOS mapa klawiszy VS Code używa `Cmd` tam, gdzie tabela pokazuje `Ctrl`. Mapy klawiszy CUA,
Sublime Text i IntelliJ IDEA miejscami się różnią; strona
[Skróty klawiszowe](/keybindings) ma kartę dla każdej z nich.

Nie ucz się tego na pamięć. Otwórz paletę, wpisz kilka liter tego, czego chcesz,
i uruchom. Każda pozycja pokazuje swój klawisz, więc skróty przyswajasz po drodze.
Pełna lista jest na stronach [Polecenia](/commands) i [Skróty klawiszowe](/keybindings).

![Paleta poleceń nad plikiem Java z wpisanym fold: Widok: Zwiń, Zwiń wszystko, Przełącz zwinięcie i Zwiń poziom od 1 do 5, każde ze swoją kombinacją, opis podświetlonego wiersza poniżej i wiersz podpowiedzi z nazwami klawiszy](/screenshots/docs/command-palette.png "Wpisz kilka liter w palecie, a pojawią się pasujące polecenia z ich klawiszami.")

Jeśli jeszcze nie wiesz, *który* selektor zawiera potrzebne polecenie, plik lub symbol,
uruchom **Szukaj wszędzie** i wpisz jego nazwę. Zobacz
[Nawigacja i wyszukiwanie](/docs/navigation#search-everywhere).

Jeśli wolisz przeglądać niż pamiętać, jest też **pasek menu** (Plik / Edycja /
Znajdź / Widok / Nawigacja / Kod / Uruchom / Git / Narzędzia / Okno / Pomoc) zbudowany na
tych samych poleceniach, a każda pozycja pokazuje swój bieżący skrót klawiszowy. Jego menu **Pomoc**
prowadzi do dokumentacji dla używanej wersji i zawiera
**Skróty klawiszowe** (klawisze każdego polecenia, z wyszukiwaniem i możliwością zmiany) oraz
**Ekran powitalny**. F10 otwiera pasek menu w mapach klawiszy Emacs i IntelliJ IDEA,
a Ctrl+Shift+F10 w pozostałych; zobacz
[Menu i przyciski z klawiatury](/docs/keymaps#menus-and-buttons-from-the-keyboard).

Polecenie, którego nie można teraz uruchomić, pozostaje na liście, przygaszone, zamiast
znikać, niezależnie od tego, czy jego funkcja jest wyłączona, czy nie ma na czym
działać. Najedź na przygaszony wiersz, a dowiesz się, który to przypadek, i zobaczysz nazwę polecenia, które
by to naprawiło. To samo dotyczy paska menu, menu kontekstowych i
list rozwijanych: najechanie na wyszarzony wiersz pokazuje przyczynę, czytnik ekranu słyszy ją
razem z wierszem, a wybranie wiersza podaje ją na pasku stanu. (W macOS pasek menu
jest systemowy i wiersz jest tam tylko wyłączony).

## Dopasuj do siebie

- **Motywy i czcionki**: otwórz Ustawienia i przejdź do Wyglądu. Editora Light i Dark
  to domyślna para. **System** podąża za jasnym lub ciemnym ustawieniem
  systemu, para High Contrast ma kontrast 7:1 lub lepszy, a więcej motywów i
  pięć dołączonych czcionek znajdziesz w selektorach. Zobacz [Motywy i czcionki](/docs/themes-fonts).
- **Mapa klawiszy**: przełączaj mapy klawiszy na żywo w **Ustawienia → Mapy klawiszy** albo przypisuj
  pojedyncze polecenia. Zobacz [Mapy klawiszy i skróty klawiszowe](/docs/keymaps).
- **Projekty**: domyślnie włączone. *Projekt: Otwórz folder…* (`C-x C-p` w mapie klawiszy
  Emacs) otwiera folder jako obszar roboczy, każdy we własnym oknie, a **Nowy
  projekt z szablonu** tworzy nowy od zera. Zobacz
  [Projekty, okna i pliki](/docs/workspace).

## Włączanie większych funkcji

**Wyłączone, dopóki ich nie włączysz** są funkcje, które uruchamiają kod lub łączą się
z siecią. Włącz te, których chcesz, w Ustawieniach:

- **[Wtyczki](/docs/plugins)**.
- **[Wsparcie AI](/docs/ai)** i **[Serwer MCP](/docs/mcp)**.
- **[Synchronizacja ustawień](/docs/settings-sync)**, aby dzielić fragmenty kodu, skróty tekstowe,
  szablony, słownik i zmienione skróty klawiszowe między komputerami
  (to, której mapy klawiszy używasz, nie jest synchronizowane).

**Włączone, ale uśpione do czasu instalacji ich narzędzia** to większa grupa:
**[Git](/docs/git)**, **[GitHub](/docs/github)**,
**[serwery języka](/docs/lsp)**, **[debugowanie](/docs/debugging)**,
**[Mermaid](/docs/markdown#mermaid-diagrams)**,
**[diagramy](/docs/diagrams)** i **[Typst](/docs/typst)** są domyślnie
włączone, a ich przyciski i panele pojawiają się, gdy Editora znajdzie polecenie, którego
potrzebują (`git`, `gh`, serwer języka, adapter debugowania, `mmdc` i tak dalej). Plik,
którego serwera języka brakuje, pokazuje baner z propozycją instalacji. Uruchom
*Widok: Doctor*, aby zobaczyć, co znaleziono; zobacz
[Doctor](/docs/doctor).

W folderze, któremu nie [zaufałeś](/docs/trusted-folders), czeka serwer
języka, który do wczytania projektu musiałby uruchomić jego build: Java startuje
bez buildu Maven lub Gradle, a serwery Kotlin, Scala, Rust, Ruby, C# i
Clojure startują, gdy klikniesz **Zaufaj folderowi**.

Projekty, **[Klient HTTP](/docs/http-client)**,
**[podgląd HTML](/docs/html-live-preview)** i
**[Osobiste notatki](/docs/bookmarks-notes)** są włączone od początku i nie potrzebują
niczego więcej.

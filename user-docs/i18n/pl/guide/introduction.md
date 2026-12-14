---
title: Wprowadzenie
description: "Czym jest Editora i jak zorganizowana jest dokumentacja."
source: 58cd23009fde
---

**Editora** to szybki, obsługiwany z klawiatury, wieloplatformowy edytor tekstu dla programistów.
Każda akcja jest zarejestrowanym poleceniem, dostępnym przez wybraną mapę klawiszy
(Emacs, CUA, Sublime Text, VS Code lub IntelliJ IDEA) albo przez paletę poleceń
z wyszukiwaniem przybliżonym. Jest darmowa i otwarta, na licencji MIT.

Działa na macOS, Windows i Linuksie, w natywnych instalatorach ma własne środowisko
uruchomieniowe Javy i trzyma wszystko lokalnie: bez kont, bez telemetrii, bez wywołań
analitycznych.

Editora jest pisana z Claude Code, w ramach zabezpieczeń, które wymusza build (sprawdzanie
null jako błąd builda, reguły architektury jako testy, test regresji dla każdej
poprawki): [README](https://github.com/adriandeleon/Editora#how-its-built)
opisuje, jak to działa, wraz z liczbami.

![Okno Editory: pasek menu i pasek narzędzi, dwie karty Java z ChordFormat.java w edytorze, panel Struktura po prawej z polami i metodami klasy, pasek okien narzędzi u dołu oraz pasek stanu z gałęzią, pozycją kursora, językiem, wcięciem i kodowaniem](/screenshots/docs/main-window.png "Okno główne: edytor pośrodku, okna narzędzi po bokach i u dołu, a pod nimi pasek stanu.")

## Od czego zacząć

- **[Pierwsze kroki](/docs/getting-started)**: zainstaluj Editorę i poznaj
  kilka klawiszy, dzięki którym działa szybko.
- **[Konfiguracja](/docs/configuration)**: folder konfiguracji, `settings.json`
  oraz sposób zapisywania preferencji i stanu sesji.
- **[Mapy klawiszy i skróty klawiszowe](/docs/keymaps)**: zmień mapę klawiszy albo przypisz dowolny klawisz na nowo.

## Według obszaru

Te sekcje odpowiadają grupom na pasku bocznym.

Pierwsze kroki:

- **[Pierwsze kroki](/docs/getting-started)**, **[Mapy klawiszy i skróty
  klawiszowe](/docs/keymaps)** oraz **[Konfiguracja](/docs/configuration)**,
  wymienione wyżej w części *Od czego zacząć*.

Edycja:

- **[Edycja](/docs/editing)**: wiele kursorów, automatyczne wcięcia, nawiasy,
  komentarze i drobne operacje na tekście.
- **[Fragmenty kodu i szablony](/docs/snippets-templates)**: rozwijaj powtarzalny kod
  i twórz szkielety nowych plików.
- **[Markdown, Mermaid i podgląd](/docs/markdown)**: podgląd na żywo, pasek
  formatowania, Mermaid i eksport do PDF.
- **[EditorConfig](/docs/editorconfig)**: respektuj plik `.editorconfig` projektu.
- **[Makra klawiaturowe](/docs/macros)**: nagrywaj i odtwarzaj edycje.
- **[Historia cofania](/docs/undo-history)**: wróć do dowolnego niedawnego punktu kontrolnego
  i odzyskaj niezapisane zmiany po awarii.
- **[Diagramy jako kod](/docs/diagrams)**: podgląd i eksport DOT i PlantUML.
- **[Inteligentne podglądy plików](/docs/previews)**: drzewa JSON/YAML/TOML/XML, dokumentacja
  OpenAPI i zdekodowane pliki konfiguracyjne.

Analiza kodu:

- **[Podświetlanie, uzupełnianie i pisownia](/docs/languages)**: gramatyki, obsługiwane
  języki i autouzupełnianie.
- **[Serwery języka (LSP)](/docs/lsp)**: definicje, odwołania, diagnostyka
  i uzupełnianie.

Nawigacja:

- **[Nawigacja i wyszukiwanie](/docs/navigation)**: selektory skoków, wyszukiwanie
  i wyszukiwanie w całym projekcie.
- **[Nawigacja po kodzie](/docs/code-navigation)**: przejście do symbolu, podgląd definicji,
  przyklejone przewijanie i powiązane pliki.

Uruchamianie i debugowanie:

- **[Uruchamianie programów](/docs/run-debug)**: uruchamiaj pliki, klasę główną projektu
  i zapisane konfiguracje uruchamiania, lokalnie, na zdalnym hoście lub w kontenerze.
- **[Debugowanie](/docs/debugging)**: punkty przerwania, praca krokowa, wartości, obserwowane wyrażenia
  i wątki w każdym języku z adapterem debugowania, od Javy, Pythona
  i JavaScriptu po Go, Rust, C i C++, C#, Ruby, PHP, Dart, Lua, Elixir, Bash
  i PowerShell.
- **[Narzędzia budowania](/docs/build-tools)**: Maven, npm, Cargo, Go i Gradle.
- **[Klient HTTP](/docs/http-client)**: wysyłaj żądania z plików `.http`.
- **[Wdrożenia](/docs/deployments)**: trzymaj projekt tutaj, a uruchamiaj lub debuguj go
  na hoście SSH.

Języki:

- To, co jest specyficzne dla jednego języka (jego serwer języka, sposób uruchamiania,
  debugowania i frameworki testowe), opisuje osobna strona, na przykład [Java](/docs/java),
  [Python](/docs/python), [JavaScript &
  TypeScript](/docs/javascript-typescript), [Go](/docs/go) i
  [Rust](/docs/rust).
- **[HTML](/docs/html)**: edycja znaczników, linki, kontrola znaczników, serwer języka
  HTML i podgląd na żywo w przeglądarce.
- **[CSS & JSON](/docs/html-css-json)**: serwery języka CSS i JSON.
- **[Typst](/docs/typst)**: podgląd na żywo i eksport plików `.typ`.

Kontrola wersji:

- **[Git](/docs/git)**: wbudowana integracja z Git.
- **[Diff i scalanie](/docs/diff-merge)**: przeglądarka różnic i narzędzie do rozwiązywania konfliktów scalania.
- **[GitHub](/docs/github)**: pull requesty, recenzje i logi CI przez
  CLI `gh`.

Obszar roboczy:

- **[Projekty, okna i pliki](/docs/workspace)**: obszary robocze, karty, grupy
  edytorów, tryby skupienia i historia lokalna.
- **[Mapa projektu](/docs/project-map)**: projekt jako kolumny folderów,
  plików i symboli, z kartami kodu, które można otwierać obok siebie.
- **[Zakładki i notatki](/docs/bookmarks-notes)**: oznaczaj wiersze i dodawaj adnotacje do kodu.
- **[Pliki zdalne (SFTP)](/docs/remote)**: edytuj przez SSH i uruchamiaj Git, buildy,
  serwery języka i debugery na hoście.
- **[Wyróżnianie TODO](/docs/todo)**: wyróżniaj i wyświetlaj listę wzorców TODO/FIXME.

Narzędzia:

- **[Terminal](/docs/terminal)**: powłoki w oknie narzędzi, w motywie edytora.
- **[Przeglądarka dzienników serwera](/docs/log-viewer)**: wyróżnianie poziomów ważności, śledzenie i filtrowanie plików `.log`.
- **[CSV & TSV](/docs/csv)**: tęczowe kolumny i edytowalna siatka dla plików z danymi.
- **[Drukowanie i eksport do PDF](/docs/print-pdf)**: drukuj lub eksportuj plik,
  zaznaczenie, podgląd lub tabelę, z podglądem wydruku i ustawieniami strony.
- **[Zaszyfrowane pliki](/docs/encrypted-files)**: otwieraj i zapisuj pliki zaszyfrowane GnuPG
  jako ich tekst oraz podpisuj i weryfikuj.

Dostosowywanie:

- **[Motywy i czcionki](/docs/themes-fonts)**: wygląd i powiększenie.
- **[Synchronizacja ustawień](/docs/settings-sync)**: te same fragmenty kodu, skróty tekstowe,
  szablony, słownik i skróty klawiszowe na każdym komputerze.
- **[Narzędzia zewnętrzne](/docs/external-tools)**: uruchamiaj własne polecenia CLI.

Integracje:

- **[Wsparcie AI](/docs/ai)**: akcje AI i wbudowany agent programistyczny.
- **[ADE](/docs/ade)** (alfa): okno do prowadzenia sesji agentów obok siebie,
  każdej we własnym worktree.
- **[Serwer MCP](/docs/mcp)**: pozwól agentowi LLM obserwować edytor i nim sterować.
- **[Wtyczki](/docs/plugins)**: instaluj i pisz rozszerzenia.

Pomoc:

- **[Najczęstsze pytania](/docs/faq)**, **[Rozwiązywanie problemów](/docs/troubleshooting)**,
  **[Doctor](/docs/doctor)** (raport o stanie narzędzi, których używa Editora) oraz
  **[Wiersz poleceń](/docs/cli)**.

O projekcie:

- **[Zgodność z Pauta](/docs/pauta)**: wydanie Pauty, wytycznych, którymi kieruje się
  rodzina aplikacji Editory, stopień zgodności Editory i każda reguła, której
  nie spełnia dosłownie.

## Ten podręcznik w Editorze

**Pomoc ▸ Dokumentacja** (`help.documentation`) otwiera ten podręcznik w przeglądarce
z kopii dołączonej do Editory: te same strony co w witrynie,
z obrazami, wyszukiwaniem i stroną każdego polecenia, dla wersji, której używasz,
i bez połączenia z siecią. Otwierają go też strona polecenia z
palety poleceń (klawisz pomocy wskazany w jej stopce, na zaznaczonym poleceniu) oraz linki
*Pomoc: …* w Ustawieniach i w oknie Zgodność z Pauta. Linki do stron, których
kopia nie zawiera, na przykład do aktualności, prowadzą do witryny. **Pomoc ▸ Dokumentacja
online** (`help.onlineDocumentation`) otwiera zamiast tego kopię z witryny dla twojej
wersji. Build bez kopii, na przykład zbudowany ze źródeł
bez witryny obok, w obu przypadkach otwiera witrynę.

## Materiały referencyjne

- **[Polecenia](/commands)**: każde polecenie, pogrupowane według obszaru.
- **[Skróty klawiszowe](/keybindings)**: domyślna mapa klawiszy Emacs i cztery pozostałe.

Editora powstaje otwarcie. Kod źródłowy, zgłoszenia i lista zmian są na
[GitHubie](https://github.com/adriandeleon/Editora).

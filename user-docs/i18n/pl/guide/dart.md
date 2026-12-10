---
title: "Dart"
description: "Dart i Flutter: analiza kodu z serwera analizy Darta, Uruchom plik, testy i debugowanie własnym debugerem SDK."
source: 204f9d1a622f
---

Editora zna Darta: kolorowanie składni, komentarze, wcięcia i zwijanie,
panel Struktura i Przejdź do symbolu, fragmenty kodu, szablon Nowy plik i ikonę
pliku. Reszta pochodzi z Dart SDK lub z tego wewnątrz Fluttera: zainstaluj
jedno z nich i umieść `dart` (oraz `flutter` dla aplikacji Flutter) w swoim `PATH`.

Plik należy do **pakietu** w najbliższym folderze nad nim z
`pubspec.yaml`. Pakiet, którego `pubspec.yaml` zależy od SDK Fluttera, jest
**aplikacją Flutter**; pakiet, który wymienia tylko `flutter_test` wśród zależności deweloperskich,
nie jest.

## Serwer języka

<a id="code-intelligence"></a>Własny serwer analizy Darta (`dart language-server`) jest
[serwerem języka](/docs/lsp) Darta: błędy i ostrzeżenia, uzupełnianie, nawigacja,
zmiana nazwy i formatowanie. Jego karta to **Dart** w **Ustawienia → LSP**;
puste polecenie uruchamia `dart` z Twojego `PATH`.

`analysis_options.yaml` może wskazywać wtyczki analizatora, które serwer uruchamia, więc
w folderze, któremu nie [zaufałeś](/docs/trusted-folders), serwer
czeka, dopóki folder ma taki plik
(zobacz [Serwery, które wczytują build projektu](/docs/lsp#servers-that-load-a-projects-build)).

## Uruchamianie

Plik Dart z `main` najwyższego poziomu ma ▶ w tym wierszu. **Uruchom plik**
(`file.run`: `C-c r` w mapie klawiszy Emacs, Ctrl+Shift+B (⌘⇧B w macOS) w VS Code) uruchamia go:

- zwykły program Dart przez `dart run`, w folderze jego pakietu (lub we własnym
  folderze pliku poza pakietem);
- plik aplikacji Flutter przez `flutter run -t`, w folderze aplikacji, na pulpicie tego
  komputera (`linux`, `macos` lub `windows`) albo na urządzeniu wskazanym
  w **Urządzenie Flutter** na karcie Dart w **Ustawienia → Debugowanie**: identyfikator
  urządzenia w postaci, w jakiej wyświetla go `flutter devices`, na przykład `chrome` lub emulator.

Argumenty ustawione przez **Plik: Uruchom z argumentami…** trafiają do programu. Konfiguracje
uruchomienia Dart uruchamiają i debugują w ten sam sposób.

![bin/shelf_sample.dart w edytorze ze znacznikiem uruchamiania obok main, panel Struktura z main i panel Uruchamianie z sumą programu, wierszami uzupełnienia zapasów i Process finished with exit code 0](/screenshots/docs/lang-dart.png "Uruchom plik na programie Dart.")

## Testy

Plik testów (`_test.dart`) działa pod `dart test` lub `flutter test` w
pakiecie Flutter, a jego wyniki trafiają do [Wyników testów](/docs/test-runner).
**Uruchom test przy kursorze** (`test.runAtCaret`) uruchamia tylko `test`, `testWidgets`
lub `group`, w którym jest kursor (`--plain-name`); poza nimi każdy test
pliku.

## Debugowanie

**Debugowanie: Start / Kontynuuj** (`debug.start`: `C-c C-d d` w mapie klawiszy Emacs,
F5 w mapach klawiszy VS Code, CUA i Sublime Text, Shift+F9 (⌃D w macOS) w mapie klawiszy IntelliJ IDEA) lub **Debuguj plik** debuguje
plik Dart własnym debugerem SDK: `dart debug_adapter` dla programu Dart,
`flutter debug_adapter` dla pliku aplikacji Flutter, na tym samym urządzeniu co Uruchom
plik.

- **Punkty przerwania**, z warunkami, oraz punkty logowania.
- **Praca krokowa**, **stos wywołań**, **Zmienne**, wyrażenia obserwowane i podpowiedzi po najechaniu.
- **Wyjątki**: program zatrzymuje się na nieprzechwyconym wyjątku, jak w VS Code;
  na liście Punkty przerwania **Wszystkie wyjątki** zatrzymuje się na każdym rzuconym wyjątku.
- Zatrzymania pozostają w Twoim własnym kodzie: biblioteki SDK i innych pakietów są
  przeskakiwane.

**Debuguj test przy kursorze** w pliku `_test.dart` debuguje `test`, `testWidgets`
lub `group`, w którym jest kursor, osobno, w programie uruchamiającym testy Darta (lub Fluttera);
poza nimi każdy test pliku.

## Instalowanie

Dart SDK lub SDK Fluttera dostarcza serwer języka i debuger: umieść
`dart` (i `flutter`) w swoim `PATH` lub ustaw ich ścieżki. Karta Dart w
**Ustawienia → Debugowanie**, **Dart i Flutter (dart debug_adapter)**, ma
pola **Ścieżka dart** i **Ścieżka flutter** (puste: ten z Twojego `PATH`),
**Urządzenie Flutter** oraz **Włącz debugowanie Dart i Flutter**. Ani ona, ani
karta Dart w Ustawienia → LSP nie ma przycisku Zainstaluj.
[Doctor](/docs/doctor) ma wiersze dla `dart` i
`flutter`.

---
title: CSS & JSON
description: "Serwery języka CSS i JSON z vscode-langservers-extracted, instalowane razem z serwerem HTML."
source: 51881141a9f8
---

Pliki CSS i JSON dostają analizę kodu od serwerów języka CSS i JSON. HTML,
jego serwer języka i podgląd na żywo opisuje strona
[HTML](/docs/html).

## Serwery języka

Pliki CSS i JSON używają **vscode-css-language-server** i
**vscode-json-language-server**, dwóch serwerów wyjętych z VS Code i
wydanych razem z serwerem HTML w pakiecie npm
**vscode-langservers-extracted**. To programy Node.js, więc wymagają
**Node.js**. Gdy serwery języka są wyłączone, pierwszy plik CSS otwarty w oknie
pyta **Włączyć inteligencję kodu CSS?**, z przyciskami **Włącz** i **Nie teraz**,
tak jak [propozycja dla Pythona](/docs/python#language-server).

Jedna instalacja daje serwery CSS, JSON i HTML. **Zainstaluj** na banerze,
**Zainstaluj…** na karcie CSS, JSON lub HTML w Ustawienia → LSP, **Zainstaluj…**
w Doctor lub **Instalacja: Serwer języka…** umieszcza vscode-langservers-extracted
**4.10.0** we własnym folderze Editory; dokąd trafia, których npm i Node.js
używa i jak aktualizowana jest starsza kopia, opisuje sekcja
[Instalacja](/docs/html-language-server#installing-it) na stronie HTML. Serwery CSS
i JSON działają na tym samym Node.js co serwer HTML: tym wybranym na karcie
**Node.js** w **Ustawienia → Narzędzia budowania**, a w przeciwnym razie na `node` z twojego `PATH`,
nigdy na `.nvmrc` projektu.

Serwer CSS rysuje przed każdym kolorem małą próbkę. Kliknij próbkę lub uruchom
**LSP: Wybierz kolor…** z kursorem na kolorze, aby wybrać inny; zobacz
[Selektor kolorów](/docs/html-language-server#colour-picker) na stronie HTML.

**JSON z komentarzami.** Te pliki dopuszczają komentarze i końcowe przecinki:
`tsconfig.json` i `jsconfig.json` (oraz ich warianty `tsconfig.*.json`),
`.eslintrc`, `.eslintrc.json`, `.babelrc`, `.babelrc.json`, `.swcrc`,
`deno.json`, `bun.lock`, każdy plik `.json` w folderze `.vscode` oraz pliki `*.jsonc`
i `*.code-workspace`. Pozostałe pliki `.json` to ścisły JSON.

**package.json i tsconfig.json** są sprawdzane i uzupełniane według schematów
dołączonych do Editory, więc działają bez sieci. Serwer JSON oznacza błędnie
zapisaną opcję kompilatora, taką jak `"strictt"`, złą wartość, taką jak `"type": "modul"`,
czy `"scripts"`, które nie jest obiektem, a także uzupełnia i objaśnia klucze i
wartości wewnątrz `compilerOptions`. Schemat tsconfig obejmuje `tsconfig.json`,
`tsconfig.*.json`, `tsconfig-*.json`, `jsconfig.json` i `jsconfig.*.json`.
Nieznane klucze najwyższego poziomu w `package.json` są dozwolone, bo narzędzia dodają własne.

![widget.css w edytorze i panel Struktura z listą jego reguł i ich wierszy: :root, body, .widget, .count, .count.negative i .buttons button](/screenshots/docs/lang-css.png "Reguły arkusza stylów w panelu Struktura.")

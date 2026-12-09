---
title: "Python"
description: "Pyright i interpreter Pythona, podprojekty i formatowanie, uruchamianie skryptów oraz debugowanie Pythona za pomocą debugpy."
source: 17408a7a12e0
---

Python dostaje analizę kodu od Pyright, uruchamia skrypt od jego strażnika `__main__` i jest debugowany za pomocą debugpy. To, co wspólne dla wszystkich języków, opisują strony [serwerów języka](/docs/lsp), [uruchamiania](/docs/run-debug) i [debugowania](/docs/debugging); ta strona opisuje to, co swoiste dla Pythona.

## Serwer języka

Pliki Python używają **Pyright** (`pyright-langserver --stdio`). Gdy serwery
języka są wyłączone (Ustawienia → LSP), pierwszy plik Python otwarty w oknie pyta
**Włączyć inteligencję kodu Python?** z przyciskami **Włącz** i **Nie teraz**. Propozycja pojawia się
raz na okno i podlega temu samemu przełącznikowi co banery instalacji
(`view.toggleInstallPrompts`). Nie jest pokazywana, gdy **Włącz Python (Pyright)**
jest wyłączone w Ustawienia → LSP.

### Interpreter Pythona

Pyright analizuje Twój kod przy użyciu interpretera Pythona i potrafi rozwiązać tylko
pakiety zainstalowane w tym interpreterze. Editora wybiera jeden interpreter na
plik i używa go tak samo do uruchamiania, debugowania, testów, Pyright i Formatuj dokument.
Wygrywa pierwsze dopasowanie:

1. pole **Interpreter** [konfiguracji uruchomienia](/docs/run-debug), dla tej
   konfiguracji;
2. interpreter wybrany dla tego projektu (zobacz niżej);
3. środowisko, z którego uruchomiono Editorę (`$VIRTUAL_ENV`, potem
   `$CONDA_PREFIX`), więc aktywowanie środowiska wirtualnego przed uruchomieniem
   Editory działa;
4. środowisko wirtualne w projekcie: folder `.venv`, `venv`, `env` lub `.env`
   z plikiem `pyvenv.cfg`, szukany od folderu pliku w górę do
   folderu głównego projektu. Pyright i element paska stanu szukają od folderu, w którym Pyright
   ma swój korzeń, więc [podprojekt Pythona](#python-sub-projects) znajduje własne.
   Tylko w [zaufanym folderze](/docs/trusted-folders): `python` środowiska
   to cokolwiek dostarcza folder, a Pyright uruchamia interpreter, który mu
   wskazano. Do tego czasu odpowiadają kolejne kroki, a podpowiedź elementu stanu mówi,
   że środowisko folderu czeka na zaufanie;
5. **Ustawienia → LSP → Python → Interpreter Pythona (zapasowy dla uruchamiania, debugowania i
   inteligencji kodu)**, który może być ścieżką lub samą nazwą, taką jak python3.12,
   wyszukiwaną w `PATH`;
6. systemowy Python w `PATH` (`python3`, potem `python`; w Windows `py -3`,
   potem `python`, nigdy atrapa ze Sklepu Microsoft).

Element paska stanu w plikach Python pokazuje wynik i jego przyczynę, na przykład
`Python 3.13.5 (.venv)`, `Python 3.12.4 (PATH)` lub `Python 3.13.5 (picked)`.
To interpreter, z którym analizuje Pyright. Najedź na niego, aby zobaczyć pełne polecenie.
Kliknij go, naciśnij na nim Enter po dojściu do niego klawiszem Tab albo uruchom **Python: Wybierz
interpreter** (`python.selectInterpreter`), aby wybrać inny: **Wykryj
automatycznie** (kolejność powyżej), używany obecnie, środowiska projektu,
każdy Python w `PATH` lub **Przeglądaj…** dla dowolnego pliku. Wiersz środowiska podaje
jego folder, na przykład `Python 3.13.5 — .venv` lub
`Python 3.13.5 — services/api/venv`, z długą ścieżką skróconą w środku, a pisanie
filtruje wiersze zarówno po ścieżce, jak i po nazwie. Interpreter znaleziony dwa razy w
`PATH` jest wyświetlany raz. **Przeglądaj…** sprawdza, czy plik odpowiada na `--version` tak jak
Python, i niczego nie zmienia, gdy tak nie jest. Wybór zachowuje całe
polecenie, łącznie z argumentami. Jest zapamiętywany dla każdego projektu; wewnątrz folderu projektu
jest zapisywany jako ścieżka względna. W oknie bez projektu dotyczy
każdego luźnego pliku Python w tym oknie.

Karta **Python** w Ustawienia → LSP zawiera zapasowy interpreter, wiersz
**Python: Wybierz interpreter**, którego przycisk **Wybierz…** otwiera ten sam
selektor dla projektu tego okna, oraz **Formatuj przy zapisie (Ruff/Black)**. Kartę
można edytować przy wyłączonych serwerach języka i debugowaniu.

Pyright dostaje informację o interpreterze, więc pakiety z `.venv` projektu są rozwiązywane
bez `pyrightconfig.json`. Zmieniony wybór od razu dociera do działającego serwera.
Podobnie środowisko wirtualne utworzone przy otwartym projekcie, gdy tylko jego
`pyvenv.cfg` zostanie zapisany, oraz pakiet zainstalowany w nim przez `pip install`:
jego importy rozwiązują się w ciągu kilku sekund, bez ponownego uruchamiania.
`pyrightconfig.json` lub sekcja `[tool.pyright]` z `venvPath` i `venv`
nadal wygrywa wewnątrz Pyright, a ustawienia takie jak `pythonVersion` czy
`typeCheckingMode` też należą tam.
[Doctor](/docs/doctor) pokazuje ten sam interpreter w swoim wierszu
**Interpreter Python**, którego przycisk **Ustawienia…** otwiera kartę Python.

### Podprojekty Pythona

Korzeniem serwera Pythona jest najbliższy folder z `pyproject.toml`,
`setup.py`, `setup.cfg` lub `pyrightconfig.json`, w przeciwnym razie repozytorium (`.git`),
a w dalszej kolejności najbliższy `requirements.txt` lub `Pipfile`. `docs/requirements.txt`
nie oddziela więc dokumentacji od pakietu, który dokumentuje.

W oknie projektu korzeniem jest folder główny projektu, z wyjątkiem podprojektu
Pythona: folderu wewnątrz projektu z własnym `pyproject.toml`,
`setup.py`, `setup.cfg` lub `pyrightconfig.json`, takiego jak `backend/` obok
`frontend/`. Jest on osobnym folderem obszaru roboczego, z własnym `.venv`, własnym
`src/` i własnymi ustawieniami `[tool.pyright]`, a element paska stanu w jego
plikach wymienia to `.venv`. Projekt i jego podprojekty dzielą jeden proces
Pyright: każdy podprojekt jest do niego dodawany jako folder obszaru roboczego (zobacz
[Korzenie obszaru roboczego i czas życia](/docs/lsp#workspace-roots-and-lifetime)). Członek obszaru roboczego uv (pod `pyproject.toml` z
`[tool.uv.workspace]`) dzieli serwer obszaru roboczego i jego jedno `.venv`.
Bez projektu członek obszaru roboczego uv nadal znajduje `.venv` obszaru roboczego.
Projekty zdalne zachowują jeden serwer w folderze głównym projektu.

### Co dodaje Pyright

- **Nieużywane nazwy są wyblakłe** (import lub zmienna, której nic nie czyta), a
  **wywołania przestarzałej funkcji są przekreślone**. Te oznaczenia są rysowane
  w edytorze, ale nie trafiają do okna Problemy ani do licznika
  problemów, gdzie przykryłyby prawdziwe błędy.
- **Uporządkuj importy** (`lsp.organizeImports`) sortuje i grupuje importy
  własnym poleceniem Pyright. Nieużywane zostawia na miejscu; to te
  wyblakłe.
- **Znajdź odwołania** z wywołania wyświetla to wywołanie razem z pozostałymi, a przy
  jedynym wywołaniu funkcji zostaje w miejscu, zamiast przeskakiwać do definicji.
- **Przejdź do definicji** w bibliotece standardowej, site-packages (łącznie z własnym
  `.venv` projektu) lub dołączonych stubach Pyright otwiera ten plik w trybie
  podglądu, na serwerze projektu i bez błędów typów samej biblioteki.
  Pasek stanu pokazuje **Tylko do odczytu**, a **Włącz edycję** na pasku trybu
  podglądu umożliwia edycję.
- Bufor **bez nazwy** ustawiony na Python też jest analizowany. W oknie projektu
  widzi moduły projektu. Po zapisaniu przejmuje go jego plik.
- Plik Python utrzymuje serwer do **50 000 wierszy**, nawet gdy limit
  **Wyłącz serwer języka powyżej** (domyślnie 50 000 wierszy) jest ustawiony
  niżej. Pyright może potrzebować kilku sekund na odpowiedź przy
  tak dużym pliku; uzupełnianie pokazuje w tym czasie **Waiting for Pyright…**.

Pyright nie daje podpowiedzi wbudowanych (inlay hints), podświetlania semantycznego ani Code Lens. Włączenie
któregoś z nich w pliku Python zgłasza to na pasku stanu. basedpyright, ustawiony jako
serwer Pythona poniżej, daje podpowiedzi wbudowane i podświetlanie semantyczne.

Aby użyć innego serwera, ustaw polecenie Pythona w **Ustawienia → LSP**, na przykład
`basedpyright-langserver --stdio`. Jeśli tego polecenia nie ma, baner
podaje je i proponuje **Ustawienia…** zamiast instalować Pyright.

![shelf.py z kursorem na wywołaniu checkout i kartą podpowiedzi Pyright: def checkout(shelf: tuple[Item, ...], limit: int) -> tuple[list[str], float] wraz z docstringiem; pasek stanu pokazuje LSP: pyright-langserver i Python 3.13.5 (PATH)](/screenshots/docs/python-hover.png "Podpowiedź Pyright: wywnioskowana sygnatura i docstring.")

### Szybkie poprawki Pythona

Pyright odpowiada na prośbę o akcje kodu pustą listą, więc Editora dodaje
własne do **Akcji kodu** i żarówki przy problemie w Pythonie:

- **Importuj Path z pathlib** (lub **Importuj os**) na nazwie, która nie jest
  zdefiniowana. Najpierw idą własne propozycje importu Pyright; gdy nie ma żadnych,
  wbudowana lista popularnych nazw i modułów biblioteki standardowej dostarcza
  import. Nowy wiersz trafia za importy pliku albo do istniejącego
  jednowierszowego `from pathlib import …`. Moduł Twojego projektu, do którego nic w
  pliku jeszcze nie sięga, nie jest proponowany.
- **Usuń nieużywany import sys** na wyblakłym imporcie, po jednej nazwie naraz.
- **Ignoruj reportAssignmentType w tym wierszu**, w grupie **Wyłącz**, przy
  błędzie, ostrzeżeniu lub informacji, które podają swoją regułę Pyright. Dodaje
  `# pyright: ignore[reportAssignmentType]` na końcu wiersza albo dopisuje
  regułę do istniejącego komentarza ignore w wierszu. Nie jest proponowana w wierszu, który
  kończy się wewnątrz łańcucha znaków lub ukośnikiem odwrotnym.

### Formatowanie Pythona

Pyright nie formatuje. **LSP: Formatuj dokument** (`lsp.formatDocument`) w
pliku Python uruchamia **Ruff** (`ruff format`) lub, gdy go brak, **Black**, przekazując
im tekst edytora z nazwą pliku, aby wczytały `pyproject.toml`
projektu. Każdy jest szukany najpierw w środowisku interpretera
(`.venv` projektu), potem w `PATH`, w tej kolejności: Ruff ze środowiska,
Black ze środowiska, Ruff z `PATH`, Black z `PATH`. Wynik to jedna
cofalna edycja, a pasek stanu podaje narzędzie, na przykład
`Formatted with ruff`. Działa to także przy wyłączonych serwerach języka.

Jeśli żaden nie jest zainstalowany, pasek stanu o tym informuje; zainstaluj jeden w środowisku
projektu (`pip install ruff`). Serwer Pythona, który sam formatuje, taki
jak `ruff server`, zachowuje to zadanie. Wiersz **Formater Python** w Doctor pokazuje, którego
narzędzia użyje Formatuj dokument. Brak formatera jest tam opcjonalny, a
ostrzeżeniem tylko wtedy, gdy Formatuj przy zapisie jest włączone.

Tekst zostaje bez zmian, a pasek stanu podaje przyczynę, gdy:

- formater nie wypisuje niczego dla pliku, który nie jest pusty, co zwykle oznacza,
  że plik pasuje do jego ustawienia `force-exclude`;
- wynik jest większy niż 10 MB;
- bufor jest zawężony (*Poszerz bufor, aby go sformatować*) lub tylko do odczytu;
- plik jest na innym komputerze (*Ruff i Black nie potrafią jeszcze formatować pliku na
  innym komputerze*). Serwer Pythona, który sam formatuje, nadal formatuje
  pliki zdalne.

Formater zapisujący końce wierszy CRLF nie dodaje pustych wierszy, a plik jest
zapisywany z własnymi końcami wierszy. Formatowanie, które kończy się po przełączeniu karty,
i tak trafia do własnego pliku.

**Formatuj przy zapisie (Ruff/Black)** na karcie Python w Ustawienia → LSP formatuje
plik Python za pomocą Ruff lub Black po jego zapisaniu, a potem zapisuje go ponownie. Jest
domyślnie wyłączone, działa tylko po jawnym zapisie (nigdy po automatycznym zapisie) i
używa Ruff lub Black nawet wtedy, gdy działa serwer Pythona, który formatuje. Gdy nie
znaleziono formatera, zapis informuje o tym na pasku stanu.

## Uruchamianie

<a id="running-scripts"></a>Uruchamianie, [konfiguracje uruchomienia](/docs/run-debug#run-configurations) Pythona,
[uruchamianie testów](/docs/test-runner) i debuger używają tego samego
Pythona. Element paska stanu w pliku Python pokazuje, którego i dlaczego, na
przykład `Python 3.13.5 (.venv)`; kliknij go albo użyj **Python: Wybierz
interpreter** (`python.selectInterpreter`), aby wybrać inny dla projektu
(zobacz [Interpreter Pythona](#the-python-interpreter)). Wygrywa pierwszy
z nich:

1. **Interpreter** konfiguracji uruchomienia;
2. interpreter wybrany dla projektu;
3. środowisko, które było aktywne przy uruchamianiu Editory (`$VIRTUAL_ENV`, potem
   `$CONDA_PREFIX`);
4. folder `.venv`, `venv`, `env` lub `.env` zawierający `pyvenv.cfg`, szukany
   od folderu skryptu w górę do folderu głównego projektu;
5. **Interpreter Pythona** na karcie Python w **Ustawienia → LSP**;
6. `python3`, potem `python`, w Twoim `PATH`. W Windows: program uruchamiający `py`
   (`py -3`), potem `python`, nigdy skrót ze Sklepu Microsoft.

**Shebang**, który prosi o konkretnego Pythona, jest respektowany, tak jak respektowałby go
`./script`. Shebang, który wskazuje zwykły `python` lub `python3`, nie prosi o żadnego
konkretnego Pythona, więc skrypt uruchamia Python projektu, z opcjami z shebangu:

| Pierwszy wiersz | Uruchamia |
| --- | --- |
| `#!/usr/bin/env python3` | Python projektu |
| `#!/usr/bin/python3 -O` | Python projektu z `-O` |
| `#!/usr/bin/env python3.12` | `python3.12` |
| `#!/usr/bin/env -S uv run --script` | `uv run --script script` |

Shebangi `pypy`, `pipx`, `poetry` i `pdm` są respektowane tak samo. Gdy
interpreter, o który prosi shebang, nie jest zainstalowany, skrypt uruchamia Python projektu,
a konsola i pasek stanu o tym informują. **Interpreter** konfiguracji
wygrywa z każdym shebangiem.

Skrypt działa we **własnym folderze**. W projekcie folder główny projektu i jego
folder `src/`, jeśli istnieje, trafiają na początek `PYTHONPATH` (wszystko, co tam ustawisz,
zostaje za nimi), więc `from mypackage import x` działa w pliku głęboko
wewnątrz pakietu. Bez otwartego projektu `PYTHONPATH` zostaje bez zmian.
Wyjście pojawia się w miarę wypisywania przez program, a nie jednym blokiem na końcu
(`PYTHONUNBUFFERED=1`), i w UTF-8 na każdej platformie (`PYTHONIOENCODING`), więc
`print("✓")` działa także w Windows. **Środowisko** konfiguracji może ustawić
każdą z tych zmiennych inaczej.

Stub `.pyi` nie dostaje ▶, podobnie `__init__.py` i `conftest.py`, chyba że
mają strażnika `__main__`. Strażnik wewnątrz łańcucha znaków lub docstringu się nie
liczy. Plik testów (`test_*.py`, `*_test.py`) dostaje zamiast tego ▶ przy każdym teście,
a uruchomienie go uruchamia jego testy: zobacz [Uruchamianie testów](/docs/test-runner).

## Aplikacje webowe

Uruchom plik i Debuguj plik na pliku, który startuje aplikację Django, Flask lub FastAPI,
serwują aplikację pod tym Pythonem, którego używa [uruchamianie](#running):

| Plik | Uruchamia |
| --- | --- |
| `manage.py`, który wspomina Django | `manage.py runserver` |
| moduł, który tworzy `app = Flask(…)` | `python -m flask --app module:app run --reload` |
| moduł, który tworzy `app = FastAPI(…)` | `python -m uvicorn module:app --reload` |

Zmienna aplikacji może mieć dowolną nazwę, a moduł wewnątrz pakietów (folderów
z `__init__.py`) jest nazywany razem z pakietem, na przykład `shop.web:app`, i
serwowany z folderu nad najwyższym pakietem, więc jego importy działają. Aplikacja tworzona
tylko wewnątrz funkcji fabrykującej, takiej jak `create_app()`, nie jest rozpoznawana, podobnie
jak plik ze strażnikiem `if __name__ == "__main__":`, który uruchamia
własny serwer: takie pliki działają jako skrypty. Argumenty ustawione przez **Plik: Uruchom z
argumentami…** idą za poleceniem; w `manage.py` zastępują `runserver`, więc
`migrate` uruchamia migrację. Używany jest domyślny port frameworka, a żadna
przeglądarka się nie otwiera. Zatrzymanie kończy serwer i jego mechanizm przeładowania.

Debuger podąża za mechanizmem przeładowania: przeładowany proces serwera jest debugowany
we własnej sesji (zobacz podprocesy poniżej), więc punkty przerwania nadal
zatrzymują po każdym przeładowaniu wywołanym zmianą kodu. Na zdalnym hoście, w WSL lub w
kontenerze serwer jest zamiast tego debugowany bez mechanizmu przeładowania (`--noreload`,
`--no-reload`). Punkty przerwania w szablonach Django i Jinja są opisane w części
[Debugowanie](#debugging).

**Uruchamianie: Dodaj konfigurację uruchomienia** (`run.addConfig`) na takim pliku proponuje konfigurację nazwaną od
frameworka, na przykład `app.py (Flask)`.

## Testy

Testy Pythona działają z pytest lub z `unittest`, gdy pytest nie jest zainstalowany,
z ▶ przy każdym teście, Uruchom test przy kursorze i wynikami w Wynikach testów;
zobacz [Testy Pythona](/docs/test-runner#python-tests). Debugowanie testu jest
opisane na końcu części [Debugowanie](#debugging).

## Debugowanie

Debuguj plik Python poleceniem **Debugowanie: Start / Kontynuuj** (`debug.start`:
`C-c C-d d` w mapie klawiszy Emacs, F5 w mapach klawiszy VS Code, CUA i Sublime Text,
Shift+F9 (⌃D w macOS) w mapie klawiszy IntelliJ IDEA) albo
**Debuguj plik** w menu kontekstowym edytora, obok **Uruchom plik**. Program
działa tak, jak uruchamia go [uruchamianie](#running): pod tym samym
interpreterem (środowisko wirtualne projektu, interpreter wybrany dla projektu
lub ten z shebangu), we własnym folderze skryptu, z folderem głównym projektu i jego
folderem `src/` na początku `PYTHONPATH` oraz z argumentami ustawionymi przez
**Plik: Uruchom z argumentami…** (`file.runWithArgs`). Pierwszy wiersz konsoli debugowania
pokazuje uruchamiane polecenie. Gdy program się kończy, konsola pokazuje jego
kod wyjścia.

Skrypt, którego shebang przekazuje go programowi uruchamiającemu (`uv run --script`, `pipx run`,
`poetry run python`, `pdm run python`), jest debugowany pod Pythonem projektu:
debuger potrzebuje interpretera, a nie programu uruchamiającego.

Sam debuger (debugpy) działa pod tym samym interpreterem, gdy ten
interpreter potrafi zaimportować debugpy, a w przeciwnym razie pod **Interpreterem Pythona** ustawionym na
karcie Python w Ustawienia → LSP.

Proces, który uruchamia program, przez `multiprocessing` lub jako podproces
Pythona, też jest debugowany, we własnej sesji obok sesji programu (zobacz
[Kilka sesji](/docs/debugging-sessions#several-sessions)). Jego karta jest nazwana tak, jak nazywa ją debugpy,
na przykład *Subprocess 1234*. Jego punkty przerwania zatrzymują, a okno Debugowanie pokazuje go,
gdy się zatrzyma. Zatrzymanie programu zatrzymuje jego podprocesy, a karta podprocesu
znika, gdy ten się zakończy, chyba że to ona jest pokazywana. Ponowne uruchomienie nie jest dostępne w
sesji podprocesu: uruchom ponownie program, który go uruchomił. Aby uruchamiać
podprocesy bez debugera, wyłącz **Debuguj podprocesy Pythona** na
karcie Python w **Ustawienia → Debugowanie**. Program debugowany na
[zdalnym hoście](/docs/debugging-adapters#debugging-on-a-remote-host) uruchamia swoje podprocesy bez
debugera.

Punkt przerwania w wierszu **szablonu Django lub Jinja** zatrzymuje się w tym wierszu.
Górną ramką stosu wywołań jest szablon, a Zmienne pokazują kontekst
szablonu, na przykład element pętli i `forloop`. Editora włącza to dla
projektu, który używa Django (`manage.py` lub Django w wymaganiach) albo
Jinja (Jinja2, Flask lub Quart w wymaganiach). **Punkty przerwania w szablonach**
na karcie Python w **Ustawienia → Debugowanie** ustawia to dla każdego projektu:
**Automatycznie** (domyślnie), **Django i Jinja** lub **Wyłączone**. Projekt w
zdalnym folderze nie jest wykrywany, więc wybierz tam Django i Jinja.

DataFrame lub Series z pandas albo tablica numpy otwiera się jako tabela swoich wierszy
przez [Wyświetl jako DataFrame lub Wyświetl jako tablicę](/docs/debugging-values#dataframes-and-numpy-arrays).

Test pytest debuguje się z jego pliku testów:

- **Debuguj test przy kursorze** (`test.debugAtCaret`) debuguje test przy kursorze
  (cały plik poza jakimkolwiek testem).
- Menu kontekstowe edytora na teście ma **Debuguj ten test** (lub **Debuguj
  tę klasę**).
- W [Wynikach testów](/docs/test-runner) menu kontekstowe testu
  Pythona ma **Debuguj ten test** (wiersz klasy: **Debuguj tę klasę**).

Test działa jako `python -m pytest` z identyfikatorem węzła, z folderu głównego projektu
(z folderu pliku, gdy nie ma projektu), pod debugerem. Gdy
interpreter nie ma pytest, test `unittest.TestCase` działa zamiast tego pod
`python -m unittest`; dla każdego innego testu pasek stanu podaje
interpreter, któremu brakuje pytest. [Konfiguracja uruchomienia](/docs/run-debug#run-configurations)
Pythona działa, ale nie może być debugowana; zamiast tego debuguj jej
plik.

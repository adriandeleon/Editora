---
title: Python
description: "Pyright und der Python-Interpreter, Teilprojekte und Formatierung, Skripte ausführen und Python mit debugpy debuggen."
source: 17408a7a12e0
---

Python bekommt seine Code-Intelligenz von Pyright, führt ein Skript über seinen `__main__`-Guard aus und debuggt mit debugpy. Was alle Sprachen gemeinsam haben, steht auf den Seiten [Sprachserver](/docs/lsp), [Ausführen](/docs/run-debug) und [Debuggen](/docs/debugging); diese Seite beschreibt, was für Python besonders ist.

## Sprachserver

Python-Dateien verwenden **Pyright** (`pyright-langserver --stdio`). Sind die Sprachserver
aus (Einstellungen → LSP), fragt die erste Python-Datei, die ein Fenster öffnet,
**Python-Code-Intelligenz einschalten?** mit **Einschalten** und **Jetzt nicht**. Das Angebot kommt
einmal pro Fenster und folgt demselben Schalter wie die Installationsbanner
(`view.toggleInstallPrompts`). Es wird nicht gezeigt, solange **Python (Pyright) aktivieren**
unter Einstellungen → LSP aus ist.

### Der Python-Interpreter

Pyright analysiert Ihren Code mit einem Python-Interpreter und kann nur die
Pakete auflösen, die in diesem Interpreter installiert sind. Editora wählt einen Interpreter pro
Datei und verwendet ihn gleichermaßen für Ausführen, Debuggen, die Tests, Pyright und Dokument formatieren.
Der erste Treffer gewinnt:

1. das Feld **Interpreter** einer [Ausführungskonfiguration](/docs/run-debug), für diese
   Konfiguration;
2. der für dieses Projekt gewählte Interpreter (siehe unten);
3. die Umgebung, aus der Editora gestartet wurde (`$VIRTUAL_ENV`, dann
   `$CONDA_PREFIX`), sodass es funktioniert, eine virtuelle Umgebung vor dem Start von
   Editora zu aktivieren;
4. eine virtuelle Umgebung im Projekt: ein Ordner `.venv`, `venv`, `env` oder `.env`
   mit einer `pyvenv.cfg`, gesucht vom Ordner der Datei aufwärts bis zum
   Projektstamm. Pyright und das Element in der Statusleiste suchen ab dem Ordner, in dem Pyright
   seinen Stamm hat, sodass ein [Python-Teilprojekt](#python-sub-projects) sein eigenes findet.
   Nur in einem [vertrauenswürdigen Ordner](/docs/trusted-folders): Das
   `python` der Umgebung ist, was immer der Ordner mitbringt, und Pyright startet den Interpreter, den
   man ihm nennt. Bis dahin antworten die nächsten Schritte, und der Tooltip des Statuselements sagt,
   dass die Umgebung des Ordners auf Vertrauen wartet;
5. **Einstellungen → LSP → Python → Python-Interpreter (Rückfall für Ausführen, Debuggen und
   Code-Intelligenz)**, was ein Pfad sein kann oder ein bloßer Name wie python3.12,
   der im `PATH` gesucht wird;
6. das System-Python im `PATH` (`python3`, dann `python`; unter Windows `py -3`,
   dann `python`, nie der Platzhalter aus dem Microsoft Store).

Ein Element in der Statusleiste zeigt bei Python-Dateien das Ergebnis und den Grund, zum Beispiel
`Python 3.13.5 (.venv)`, `Python 3.12.4 (PATH)` oder `Python 3.13.5 (picked)`.
Es ist der Interpreter, mit dem Pyright analysiert. Fahren Sie mit der Maus darüber, um den vollständigen Befehl zu sehen.
Klicken Sie darauf, drücken Sie Enter darauf, nachdem Sie es mit Tab erreicht haben, oder führen Sie **Python: Interpreter
auswählen** (`python.selectInterpreter`) aus, um einen anderen zu wählen: **Automatisch
erkennen** (die Reihenfolge oben), den verwendeten, die Umgebungen des Projekts,
jedes Python im `PATH` oder **Durchsuchen…** für eine beliebige Datei. Die Zeile einer Umgebung nennt
ihren Ordner, zum Beispiel `Python 3.13.5 — .venv` oder
`Python 3.13.5 — services/api/venv`, wobei ein langer Pfad in der Mitte gekürzt wird, und Tippen
filtert die Zeilen nach Pfad wie nach Name. Ein Interpreter, der zweimal im
`PATH` gefunden wird, steht nur einmal in der Liste. **Durchsuchen…** prüft, ob die Datei auf `--version` so antwortet, wie
Python es tut, und ändert nichts, wenn nicht. Die Auswahl behält den ganzen
Befehl, Argumente eingeschlossen. Sie wird pro Projekt gespeichert; innerhalb des Projektordners
wird sie als relativer Pfad abgelegt. In einem Fenster ohne Projekt gilt sie für
jede lose Python-Datei in diesem Fenster.

Die Karte **Python** unter Einstellungen → LSP enthält den Rückfall-Interpreter, eine Zeile
**Python: Interpreter auswählen**, deren Schaltfläche **Wählen…** dieselbe
Auswahl für das Projekt dieses Fensters öffnet, und **Beim Speichern formatieren (Ruff/Black)**. Die Karte
lässt sich auch bearbeiten, wenn Sprachserver und Debuggen aus sind.

Pyright wird der Interpreter mitgeteilt, sodass die Pakete in der `.venv` eines Projekts
ohne `pyrightconfig.json` aufgelöst werden. Eine geänderte Auswahl erreicht den laufenden Server sofort.
Ebenso eine virtuelle Umgebung, die angelegt wird, während das Projekt offen ist, sobald ihre
`pyvenv.cfg` geschrieben ist, und ein Paket, das mit `pip install` darin installiert wird:
Seine Importe werden innerhalb von Sekunden aufgelöst, ohne Neustart.
Eine `pyrightconfig.json` oder ein Abschnitt `[tool.pyright]` mit `venvPath` und `venv`
hat innerhalb von Pyright weiterhin Vorrang, und Einstellungen wie `pythonVersion` oder
`typeCheckingMode` gehören ebenfalls dorthin.
[Doctor](/docs/doctor) zeigt denselben Interpreter in seiner Zeile
**Python-Interpreter**, deren **Einstellungen…** die Python-Karte öffnet.

### Python-Teilprojekte

Der Stamm des Python-Servers ist der nächstgelegene Ordner mit einer `pyproject.toml`,
`setup.py`, `setup.cfg` oder `pyrightconfig.json`, sonst das Repository (`.git`),
sonst die nächstgelegene `requirements.txt` oder `Pipfile`. Eine `docs/requirements.txt`
trennt die Dokumentation daher nicht von dem Paket ab, das sie dokumentiert.

In einem Projektfenster ist der Projektstamm der Stamm, außer bei einem Python-Teilprojekt:
einem Ordner im Projekt mit eigener `pyproject.toml`,
`setup.py`, `setup.cfg` oder `pyrightconfig.json`, etwa ein `backend/` neben einem
`frontend/`. Es ist ein eigener Arbeitsbereichsordner, mit eigener `.venv`, eigenem
`src/` und eigenen `[tool.pyright]`-Einstellungen, und das Element in der Statusleiste nennt bei seinen
Dateien diese `.venv`. Das Projekt und seine Teilprojekte teilen sich einen Pyright-Prozess:
Jedes Teilprojekt wird ihm als Arbeitsbereichsordner hinzugefügt (siehe
[Arbeitsbereichswurzeln und Lebensdauer](/docs/lsp#workspace-roots-and-lifetime)). Ein Mitglied eines uv-Arbeitsbereichs (unter einer `pyproject.toml` mit
`[tool.uv.workspace]`) teilt sich den Server des Arbeitsbereichs und dessen einzige `.venv`.
Ohne Projekt findet ein Mitglied eines uv-Arbeitsbereichs trotzdem die `.venv` des Arbeitsbereichs.
Remote-Projekte behalten einen Server am Projektstamm.

### Was Pyright bietet

- **Unbenutzte Namen werden blass dargestellt** (ein Import oder eine Variable, die nichts liest), und
  **Aufrufe einer veralteten Funktion werden durchgestrichen**. Diese Markierungen werden
  im Editor gezeichnet, aber nicht im Fenster Probleme aufgeführt oder vom Problemzähler
  gezählt, wo sie die echten Fehler verdecken würden.
- **Importe organisieren** (`lsp.organizeImports`) sortiert und gruppiert die Importe
  mit dem eigenen Befehl von Pyright. Unbenutzte bleiben stehen; das sind die
  blassen.
- **Referenzen suchen** von einem Aufruf aus listet diesen Aufruf zusammen mit den anderen, und beim
  einzigen Aufruf einer Funktion bleibt es dort, statt zur Definition zu springen.
- **Gehe zur Definition** in die Standardbibliothek, in site-packages (die eigene
  `.venv` des Projekts eingeschlossen) oder in die mitgelieferten Stubs von Pyright öffnet diese Datei im
  Ansichtsmodus, auf dem Server des Projekts und ohne die eigenen Typfehler der Bibliothek.
  Die Statusleiste zeigt **Schreibgeschützt**, und **Bearbeitung aktivieren** in der Leiste des
  Ansichtsmodus macht sie bearbeitbar.
- Ein **unbenannter** Puffer, der auf Python gesetzt ist, wird ebenfalls analysiert. In einem Projektfenster
  sieht er die Module des Projekts. Sobald Sie ihn speichern, übernimmt seine Datei.
- Eine Python-Datei behält ihren Server bis **50.000 Zeilen**, auch wenn das
  Limit **Language-Server deaktivieren ab** (standardmäßig 50.000 Zeilen)
  niedriger gesetzt ist. Pyright kann bei einer so großen Datei mehrere Sekunden für eine Antwort
  brauchen; die Vervollständigung zeigt währenddessen **Warte auf Pyright …**.

Pyright liefert keine Inlay-Hinweise, keine semantische Hervorhebung und keine Code-Lenses. Schalten Sie eines
davon in einer Python-Datei ein, sagt die Statusleiste das. basedpyright, unten als
Python-Server gesetzt, liefert Inlay-Hinweise und semantische Hervorhebung.

Um einen anderen Server zu verwenden, setzen Sie den Python-Befehl unter **Einstellungen → LSP**, zum Beispiel
`basedpyright-langserver --stdio`. Wird dieser Befehl nicht gefunden, nennt das Banner
ihn und bietet **Einstellungen…** an, statt Pyright zu installieren.

![shelf.py mit dem Cursor auf einem Aufruf von checkout und der Hover-Karte von Pyright: def checkout(shelf: tuple[Item, ...], limit: int) -> tuple[list[str], float] und ihr Docstring; die Statusleiste zeigt LSP: pyright-langserver und Python 3.13.5 (PATH)](/screenshots/docs/python-hover.png "Der Hover von Pyright: die abgeleitete Signatur und der Docstring.")

### Python-Schnellkorrekturen

Pyright beantwortet eine Anfrage nach Code-Aktionen mit nichts, daher fügt Editora
eigene zu den **Code-Aktionen** und der Glühbirne an einem Python-Problem hinzu:

- **Path aus pathlib importieren** (oder **os importieren**) an einem Namen, der nicht
  definiert ist. Die eigenen Importvorschläge von Pyright stehen vorn; hat es keine, liefert
  eine eingebaute Liste gängiger Namen und Module der Standardbibliothek den
  Import. Die neue Zeile kommt nach den Importen der Datei oder in ihre vorhandene
  einzeilige `from pathlib import …`. Ein Modul Ihres Projekts, das noch nichts in der
  Datei erreicht, wird nicht angeboten.
- **Unbenutzten Import sys entfernen** an einem blassen Import, ein Name nach dem anderen.
- **reportAssignmentType in dieser Zeile ignorieren**, aufgeführt unter **Unterdrücken**, an
  einem Fehler, einer Warnung oder einer Information, die ihre Pyright-Regel nennt. Es fügt
  `# pyright: ignore[reportAssignmentType]` am Zeilenende hinzu oder ergänzt die
  Regel im vorhandenen Ignorier-Kommentar der Zeile. Es wird nicht in einer Zeile angeboten, die
  innerhalb einer Zeichenkette oder mit einem Backslash endet.

### Python formatieren

Pyright formatiert nicht. **LSP: Dokument formatieren** (`lsp.formatDocument`) auf einer
Python-Datei führt **Ruff** (`ruff format`) aus oder, falls das nicht geht, **Black** und übergibt
ihnen den Text des Editors mit dem Namen der Datei, sodass sie die
`pyproject.toml` des Projekts lesen. Jedes wird zuerst in der Umgebung des Interpreters gesucht
(der `.venv` des Projekts), dann im `PATH`, in dieser Reihenfolge: das Ruff der Umgebung,
das Black der Umgebung, Ruff im `PATH`, Black im `PATH`. Das Ergebnis ist eine
rückgängig machbare Bearbeitung, und die Statusleiste nennt das Werkzeug, zum Beispiel
`Formatted with ruff`. Es funktioniert auch bei ausgeschalteten Sprachservern.

Ist keines installiert, sagt die Statusleiste das; installieren Sie eines in die Umgebung des
Projekts (`pip install ruff`). Ein Python-Server, der selbst formatiert, wie
`ruff server`, behält die Aufgabe. Die Zeile **Python-Formatierer** in Doctor zeigt, welches
Werkzeug Dokument formatieren verwenden wird. Ein fehlender Formatierer ist dort optional und
nur eine Warnung, solange Beim Speichern formatieren an ist.

Der Text bleibt, wie er war, und die Statusleiste sagt warum, wenn:

- der Formatierer für eine Datei, die nicht leer ist, nichts ausgibt, was meist bedeutet,
  dass die Datei auf seine Einstellung `force-exclude` passt;
- das Ergebnis größer als 10 MB ist;
- der Puffer eingeschränkt (*Zum Formatieren den Puffer erweitern*) oder schreibgeschützt ist;
- die Datei auf einem anderen Rechner liegt (*Ruff und Black können Dateien auf einem anderen
  Rechner noch nicht formatieren*). Ein Python-Server, der selbst formatiert, formatiert
  Remote-Dateien trotzdem.

Ein Formatierer, der CRLF-Zeilenenden schreibt, fügt keine Leerzeilen hinzu, und die Datei wird
mit ihren eigenen Zeilenenden gespeichert. Eine Formatierung, die erst endet, nachdem Sie den Tab gewechselt haben,
landet trotzdem in ihrer eigenen Datei.

**Beim Speichern formatieren (Ruff/Black)** auf der Python-Karte unter Einstellungen → LSP formatiert eine
Python-Datei mit Ruff oder Black, nachdem Sie sie gespeichert haben, und speichert sie dann erneut. Es ist
standardmäßig aus, läuft nur nach einem ausdrücklichen Speichern (nie nach automatischem Speichern) und
verwendet Ruff oder Black auch dann, wenn ein formatierender Python-Server läuft. Wird kein
Formatierer gefunden, sagt ein Speichern das in der Statusleiste.

## Ausführen

<a id="running-scripts"></a>Ausführen, Python-[Ausführungskonfigurationen](/docs/run-debug#run-configurations), der
[Test-Runner](/docs/test-runner) und der Debugger verwenden alle dasselbe
Python. Das Element in der Statusleiste zeigt bei einer Python-Datei, welches und warum, zum
Beispiel `Python 3.13.5 (.venv)`; klicken Sie darauf oder verwenden Sie **Python: Interpreter
auswählen** (`python.selectInterpreter`), um ein anderes für das Projekt zu wählen
(siehe [Der Python-Interpreter](#the-python-interpreter)). Das erste
davon gewinnt:

1. der **Interpreter** einer Ausführungskonfiguration;
2. der für das Projekt gewählte Interpreter;
3. eine Umgebung, die beim Start von Editora aktiv war (`$VIRTUAL_ENV`, dann
   `$CONDA_PREFIX`);
4. ein Ordner `.venv`, `venv`, `env` oder `.env` mit einer `pyvenv.cfg`, gesucht
   vom Ordner des Skripts aufwärts bis zum Projektstamm;
5. der **Python-Interpreter** auf der Python-Karte unter **Einstellungen → LSP**;
6. `python3`, dann `python`, in Ihrem `PATH`. Unter Windows: der `py`-Starter
   (`py -3`), dann `python`, nie die Verknüpfung aus dem Microsoft Store.

Einem **Shebang**, der ein bestimmtes Python verlangt, wird gefolgt, so wie `./script`
ihm folgen würde. Einer, der einfach `python` oder `python3` nennt, verlangt kein
bestimmtes Python, daher führt das des Projekts das Skript aus, mit den Optionen des Shebangs:

| Erste Zeile | Führt aus |
| --- | --- |
| `#!/usr/bin/env python3` | das Python des Projekts |
| `#!/usr/bin/python3 -O` | das Python des Projekts mit `-O` |
| `#!/usr/bin/env python3.12` | `python3.12` |
| `#!/usr/bin/env -S uv run --script` | `uv run --script script` |

Shebangs mit `pypy`, `pipx`, `poetry` und `pdm` werden genauso befolgt. Ist der
Interpreter, den ein Shebang verlangt, nicht installiert, führt das Python des Projekts das
Skript aus, und Konsole und Statuszeile sagen das. Der **Interpreter** einer Konfiguration
hat Vorrang vor jedem Shebang.

Das Skript läuft in **seinem eigenen Ordner**. In einem Projekt kommen der Projektstamm und,
falls vorhanden, sein Ordner `src/` vor `PYTHONPATH` (was Sie dort setzen,
bleibt dahinter), sodass `from mypackage import x` in einer Datei tief
im Paket funktioniert. Ohne offenes Projekt bleibt `PYTHONPATH` unverändert.
Die Ausgabe erscheint, während das Programm sie ausgibt, nicht in einem Block am Ende
(`PYTHONUNBUFFERED=1`), und auf jeder Plattform in UTF-8 (`PYTHONIOENCODING`), sodass
`print("✓")` auch unter Windows funktioniert. Die **Umgebung** einer Konfiguration kann
jede der beiden Variablen anders setzen.

Ein `.pyi`-Stub bekommt kein ▶, ebenso wenig `__init__.py` und `conftest.py`, es sei denn,
sie haben einen `__main__`-Guard. Ein Guard in einer Zeichenkette oder einem Docstring zählt
nicht. Eine Testdatei (`test_*.py`, `*_test.py`) bekommt stattdessen ein ▶ für jeden Test,
und Ausführen auf ihr führt ihre Tests aus: siehe [Test-Runner](/docs/test-runner).

## Web-Apps

Datei ausführen und Datei debuggen auf der Datei, die eine Django-, Flask- oder FastAPI-App startet,
stellen die App bereit, unter dem Python, das [Ausführen](#running) verwendet:

| Datei | Führt aus |
| --- | --- |
| eine `manage.py`, die Django erwähnt | `manage.py runserver` |
| ein Modul, das `app = Flask(…)` erzeugt | `python -m flask --app module:app run --reload` |
| ein Modul, das `app = FastAPI(…)` erzeugt | `python -m uvicorn module:app --reload` |

Die Variable der App kann beliebig heißen, und ein Modul innerhalb von Paketen (Ordnern
mit einer `__init__.py`) wird mit seinem Paket benannt, etwa `shop.web:app`, und
aus dem Ordner über dem obersten Paket bereitgestellt, sodass seine Importe funktionieren. Eine App, die
nur in einer Factory-Funktion wie `create_app()` erzeugt wird, wird nicht erkannt, und
ebenso wenig eine Datei mit einem `if __name__ == "__main__":`-Guard, die ihren
eigenen Server startet: Diese laufen als Skripte. Die mit **Datei: Mit Argumenten
ausführen…** gesetzten Argumente folgen dem Befehl; bei `manage.py` ersetzen sie `runserver`, sodass
`migrate` eine Migration ausführt. Der eigene Standardport des Frameworks wird verwendet, und kein
Browser öffnet sich. Stoppen beendet den Server und seinen Reloader.

Der Debugger folgt dem Reloader: Der neu geladene Prozess des Servers wird
in einer eigenen Sitzung debuggt (siehe die Unterprozesse unten), sodass Haltepunkte weiter
anhalten, nachdem jede Codeänderung ihn neu geladen hat. Auf einem Remote-Host, in WSL oder in einem
Container wird der Server stattdessen ohne seinen Reloader debuggt (`--noreload`,
`--no-reload`). Haltepunkte in Django- und Jinja-Templates sind unter
[Debuggen](#debugging) beschrieben.

**Ausführen: Ausführungskonfiguration hinzufügen** (`run.addConfig`) auf einer solchen Datei schlägt eine Konfiguration vor, die nach
dem Framework benannt ist, etwa `app.py (Flask)`.

## Tests

Python-Tests laufen mit pytest oder mit `unittest`, wenn pytest nicht installiert ist,
mit einem ▶ an jedem Test, Test an Cursorposition ausführen und ihren Ergebnissen in Testergebnisse;
siehe [Python-Tests](/docs/test-runner#python-tests). Das Debuggen eines Tests ist
am Ende von [Debuggen](#debugging) beschrieben.

## Debuggen

Debuggen Sie eine Python-Datei mit **Debuggen: Starten / Fortsetzen** (`debug.start`:
`C-c C-d d` in der Emacs-Tastaturbelegung, F5 in den Tastaturbelegungen VS Code, CUA und Sublime Text,
Shift+F9 (⌃D unter macOS) in der Tastaturbelegung IntelliJ IDEA) oder mit
**Datei debuggen** im Kontextmenü des Editors, neben **Datei ausführen**. Das
Programm läuft so, wie [Ausführen](#running) es ausführt: unter demselben
Interpreter (der virtuellen Umgebung des Projekts, dem für das Projekt gewählten
oder dem des Shebangs), im eigenen Ordner des Skripts, mit dem Projektstamm und seinem
Ordner `src/` vorn in `PYTHONPATH` und mit den Argumenten, die mit
**Datei: Mit Argumenten ausführen…** (`file.runWithArgs`) gesetzt wurden. Die erste Zeile der Debug-Konsole
zeigt den Befehl, der läuft. Wenn das Programm endet, zeigt die Konsole seinen
Exit-Code.

Ein Skript, dessen Shebang es an einen Runner übergibt (`uv run --script`, `pipx run`,
`poetry run python`, `pdm run python`), wird unter dem Python des Projekts debuggt:
Der Debugger braucht einen Interpreter, keinen Runner.

Der Debugger selbst (debugpy) läuft unter demselben Interpreter, wenn dieser
Interpreter debugpy importieren kann, sonst unter dem **Python-Interpreter**, der auf
der Python-Karte unter Einstellungen → LSP gesetzt ist.

Ein Prozess, den das Programm startet, mit `multiprocessing` oder als Python-Unterprozess,
wird ebenfalls debuggt, in einer eigenen Sitzung neben der des Programms (siehe
[Mehrere Sitzungen](/docs/debugging-sessions#several-sessions)). Sein Tab wird so benannt, wie debugpy ihn benennt,
etwa *Subprocess 1234*. Seine Haltepunkte halten an, und das Debug-Fenster zeigt ihn,
wenn er anhält. Das Stoppen des Programms stoppt seine Unterprozesse, und der Tab eines Unterprozesses
verschwindet, sobald er endet, es sei denn, er ist der angezeigte. Neustart ist in der
Sitzung eines Unterprozesses nicht verfügbar: Starten Sie das Programm neu, das ihn gestartet hat. Um
Unterprozesse ohne den Debugger auszuführen, schalten Sie **Python-Unterprozesse debuggen** auf
der Python-Karte unter **Einstellungen → Debuggen** aus. Ein Programm, das auf einem
[Remote-Host](/docs/debugging-adapters#debugging-on-a-remote-host) debuggt wird, führt seine Unterprozesse ohne den
Debugger aus.

Ein Haltepunkt in einer Zeile eines **Django- oder Jinja-Templates** hält in dieser Zeile an.
Der oberste Frame der Aufrufliste ist das Template, und Variablen zeigt den
Kontext des Templates, etwa das Element einer Schleife und `forloop`. Editora schaltet das für ein
Projekt ein, das Django verwendet (eine `manage.py` oder Django in seinen Requirements) oder
Jinja (Jinja2, Flask oder Quart in seinen Requirements). **Haltepunkte in Templates**
auf der Python-Karte unter **Einstellungen → Debuggen** setzt es für jedes Projekt:
**Automatisch** (der Standard), **Django und Jinja** oder **Aus**. Ein Projekt in einem
Remote-Ordner wird nicht erkannt, wählen Sie dort also Django und Jinja.

Ein pandas-DataFrame oder eine Series oder ein numpy-Array öffnet sich als Tabelle seiner Zeilen
mit [Als DataFrame anzeigen oder Als Array anzeigen](/docs/debugging-values#dataframes-and-numpy-arrays).

Ein pytest-Test wird aus seiner Testdatei debuggt:

- **Test an Cursorposition debuggen** (`test.debugAtCaret`) debuggt den Test an der Cursorposition
  (die ganze Datei außerhalb jedes Tests).
- Das Kontextmenü des Editors auf einem Test hat **Diesen Test debuggen** (oder **Diese
  Klasse debuggen**).
- In [Testergebnisse](/docs/test-runner) hat das Kontextmenü eines Python-Tests
  **Diesen Test debuggen** (eine Klassenzeile: **Diese Klasse debuggen**).

Der Test läuft als `python -m pytest` mit seiner Node-ID, vom Projektstamm aus (dem
Ordner der Datei, wenn es kein Projekt gibt), unter dem Debugger. Hat der
Interpreter kein pytest, läuft ein `unittest.TestCase`-Test stattdessen unter
`python -m unittest`; für jeden anderen Test nennt die Statusleiste den
Interpreter, dem pytest fehlt. Eine Python-[Ausführungskonfiguration](/docs/run-debug#run-configurations)
läuft, kann aber nicht debuggt werden; debuggen Sie stattdessen ihre Datei.

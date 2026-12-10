---
title: Python
description: "Pyright en de Python-interpreter, subprojecten en opmaak, scripts uitvoeren, en Python debuggen met debugpy."
source: 17408a7a12e0
---

Python krijgt code-intelligentie van Pyright, voert een script uit vanaf zijn `__main__`-guard, en debugt met debugpy. Wat alle talen delen, staat op de pagina's over [taalservers](/docs/lsp), [uitvoeren](/docs/run-debug) en [debuggen](/docs/debugging); deze pagina gaat over wat eigen is aan Python.

## Taalserver

Python-bestanden gebruiken **Pyright** (`pyright-langserver --stdio`). Als
taalservers uit staan (Instellingen → LSP), vraagt het eerste Python-bestand dat een venster opent
**Python-codeintelligentie inschakelen?** met **Inschakelen** en **Niet nu**. Het aanbod komt
één keer per venster en volgt dezelfde schakelaar als de installatiebanners
(`view.toggleInstallPrompts`). Het wordt niet getoond zolang **Python (Pyright) inschakelen**
uit staat in Instellingen → LSP.

### De Python-interpreter

Pyright analyseert je code met een Python-interpreter, en kan alleen de
packages vinden die in die interpreter zijn geïnstalleerd. Editora kiest één interpreter per
bestand en gebruikt die voor Uitvoeren, Debuggen, de tests, Pyright en Document opmaken.
De eerste overeenkomst wint:

1. het veld **Interpreter** van een [uitvoerconfiguratie](/docs/run-debug), voor die
   configuratie;
2. de interpreter die voor dit project is gekozen (zie hieronder);
3. de omgeving van waaruit Editora is gestart (`$VIRTUAL_ENV`, dan
   `$CONDA_PREFIX`), dus een virtuele omgeving activeren voordat je Editora start,
   werkt;
4. een virtuele omgeving in het project: een map `.venv`, `venv`, `env` of `.env`
   met een `pyvenv.cfg`, gezocht vanaf de map van het bestand tot aan de
   hoofdmap van het project. Pyright en het statusbalkitem zoeken vanaf de map waarin Pyright
   is geworteld, zodat een [Python-subproject](#python-sub-projects) zijn eigen omgeving vindt.
   Alleen in een [vertrouwde map](/docs/trusted-folders): de
   `python` van de omgeving is wat de map meelevert, en Pyright voert de interpreter uit die hem
   wordt opgegeven. Tot dan geven de volgende stappen het antwoord, en de tooltip van het statusitem zegt
   dat de omgeving van de map op vertrouwen wacht;
5. **Instellingen → LSP → Python → Python-interpreter (terugval voor Uitvoeren, Debuggen en
   codeanalyse)**, wat een pad kan zijn of een kale naam zoals python3.12
   die wordt opgezocht in `PATH`;
6. de systeem-Python in `PATH` (`python3`, dan `python`; op Windows `py -3`,
   dan `python`, nooit de stub van de Microsoft Store).

Een statusbalkitem op Python-bestanden toont het resultaat en waarom, bijvoorbeeld
`Python 3.13.5 (.venv)`, `Python 3.12.4 (PATH)` of `Python 3.13.5 (picked)`.
Het is de interpreter waarmee Pyright analyseert. Beweeg erover voor de volledige opdracht.
Klik erop, druk op Enter nadat je het met Tab hebt bereikt, of voer **Python: Interpreter
selecteren** (`python.selectInterpreter`) uit om een andere te kiezen: **Automatisch
detecteren** (de volgorde hierboven), de interpreter die in gebruik is, de omgevingen van het project,
elke Python in `PATH`, of **Bladeren…** voor een willekeurig bestand. De rij van een omgeving noemt
de map ervan, bijvoorbeeld `Python 3.13.5 — .venv` of
`Python 3.13.5 — services/api/venv`, waarbij een lang pad in het midden wordt ingekort, en typen
filtert de rijen op pad en op naam. Een interpreter die twee keer in
`PATH` wordt gevonden, staat er één keer in. **Bladeren…** controleert of het bestand op `--version` antwoordt zoals
Python dat doet, en verandert niets als dat niet zo is. De keuze bewaart de hele
opdracht, argumenten inbegrepen. Ze wordt per project bewaard; binnen de projectmap
wordt ze opgeslagen als relatief pad. In een venster zonder project geldt ze voor
elk los Python-bestand in dat venster.

De kaart **Python** op Instellingen → LSP bevat de terugvalinterpreter, een rij
**Python: Interpreter selecteren** waarvan de knop **Kiezen…** dezelfde
keuzelijst opent voor het project van dit venster, en **Opmaken bij opslaan (Ruff/Black)**. De kaart
kan worden bewerkt terwijl taalservers en debuggen uit staan.

Pyright krijgt de interpreter door, dus de packages in de `.venv` van een project worden gevonden
zonder `pyrightconfig.json`. Een gewijzigde keuze bereikt de draaiende server meteen.
Dat geldt ook voor een virtuele omgeving die wordt aangemaakt terwijl het project open is, zodra de
`pyvenv.cfg` ervan is geschreven, en voor een package dat erin wordt geïnstalleerd met `pip install`:
de imports ervan worden binnen enkele seconden gevonden, zonder herstart.
Een `pyrightconfig.json` of een sectie `[tool.pyright]` met `venvPath` en `venv`
wint nog steeds binnen Pyright, en instellingen zoals `pythonVersion` of
`typeCheckingMode` horen daar ook thuis.
[Doctor](/docs/doctor) toont dezelfde interpreter in zijn rij
**Python-interpreter**, waarvan **Instellingen…** de Python-kaart opent.

### Python-subprojecten

De root van de Python-server is de dichtstbijzijnde map met een `pyproject.toml`,
`setup.py`, `setup.cfg` of `pyrightconfig.json`, anders de repository (`.git`),
anders de dichtstbijzijnde `requirements.txt` of `Pipfile`. Een `docs/requirements.txt`
splitst de documentatie dus niet af van het package dat ze documenteert.

In een projectvenster is de hoofdmap van het project de root, behalve voor een
Python-subproject: een map binnen het project met een eigen `pyproject.toml`,
`setup.py`, `setup.cfg` of `pyrightconfig.json`, zoals een `backend/` naast een
`frontend/`. Het is een eigen werkruimtemap, met een eigen `.venv`, een eigen
`src/` en eigen `[tool.pyright]`-instellingen, en het statusbalkitem op de
bestanden ervan noemt die `.venv`. Het project en zijn subprojecten delen één
Pyright-proces: elk subproject wordt eraan toegevoegd als werkruimtemap (zie
[Workspace-roots en levensduur](/docs/lsp#workspace-roots-and-lifetime)). Een lid van een uv-workspace (onder een `pyproject.toml` met
`[tool.uv.workspace]`) deelt de server van de workspace en zijn ene `.venv`.
Zonder project vindt een lid van een uv-workspace nog steeds de `.venv` van de workspace.
Externe projecten houden één server op de hoofdmap van het project.

### Wat Pyright toevoegt

- **Ongebruikte namen worden vervaagd** (een import of een variabele die niets leest) en
  **aanroepen van een verouderde functie worden doorgestreept**. Deze markeringen worden
  in de editor getekend, maar niet in het venster Problemen getoond of door de probleemteller
  meegeteld, waar ze de echte fouten zouden ondersneeuwen.
- **Imports organiseren** (`lsp.organizeImports`) sorteert en groepeert de imports
  met de eigen opdracht van Pyright. Ongebruikte imports blijven staan; dat zijn de
  vervaagde.
- **Verwijzingen zoeken** vanuit een aanroep toont die aanroep samen met de andere, en bij de enige
  aanroep van een functie blijft het daar in plaats van naar de definitie te springen.
- **Ga naar definitie** naar de standaardbibliotheek, site-packages (de eigen
  `.venv` van het project inbegrepen) of de meegeleverde stubs van Pyright opent dat bestand in de
  Weergavemodus, op de server van het project, en zonder de eigen typefouten van de bibliotheek.
  De statusbalk zegt **Alleen-lezen**, en **Bewerken inschakelen** in de balk van de Weergavemodus
  maakt het bewerkbaar.
- Een **naamloze** buffer die op Python is ingesteld, wordt ook geanalyseerd. In een projectvenster
  ziet hij de modules van het project. Zodra je hem opslaat, neemt het bestand het over.
- Een Python-bestand houdt zijn server actief tot **50.000 regels**, ook wanneer de
  limiet **Taalserver uitschakelen boven** (standaard 50.000 regels) lager is
  ingesteld. Pyright kan er enkele seconden over doen om te antwoorden op een
  bestand van die omvang; de aanvulling zegt intussen **Wachten op Pyright…**.

Pyright geeft geen inlay-hints, semantische markering of codelenzen. Als je er een
van inschakelt in een Python-bestand, zegt de statusbalk dat. basedpyright, ingesteld als
Python-server hieronder, geeft wel inlay-hints en semantische markering.

Stel om een andere server te gebruiken de Python-opdracht in **Instellingen → LSP** in, bijvoorbeeld
`basedpyright-langserver --stdio`. Als die opdracht niet wordt gevonden, noemt de banner
hem en biedt **Instellingen…** aan, in plaats van Pyright te installeren.

![shelf.py met de cursor op een aanroep van checkout en de hoverkaart van Pyright: def checkout(shelf: tuple[Item, ...], limit: int) -> tuple[list[str], float] en zijn docstring; de statusbalk toont LSP: pyright-langserver en Python 3.13.5 (PATH)](/screenshots/docs/python-hover.png "De hover van Pyright: de afgeleide signatuur en de docstring.")

### Snelle oplossingen voor Python

Pyright antwoordt op een verzoek om codeacties met niets, dus Editora voegt zijn
eigen toe aan **Codeacties** en het lampje op een Python-probleem:

- **Path importeren uit pathlib** (of **os importeren**) op een naam die niet
  is gedefinieerd. De eigen importsuggesties van Pyright komen eerst; als het er geen heeft,
  levert een ingebouwde lijst met gangbare namen en modules uit de standaardbibliotheek de
  import. De nieuwe regel komt na de imports van het bestand, of in de bestaande
  eenregelige `from pathlib import …`. Een module van je project die nog door niets in
  het bestand wordt bereikt, wordt niet aangeboden.
- **Ongebruikte import sys verwijderen** op een vervaagde import, één naam tegelijk.
- **reportAssignmentType negeren op deze regel**, vermeld onder **Onderdrukken**, op
  een fout, waarschuwing of informatie die haar Pyright-regel noemt. Het voegt
  `# pyright: ignore[reportAssignmentType]` toe aan het einde van de regel, of voegt de
  regel toe aan het bestaande ignore-commentaar van de regel. Het wordt niet aangeboden op een regel die
  eindigt binnen een string of met een backslash.

### Python opmaken

Pyright maakt niet op. **LSP: Document opmaken** (`lsp.formatDocument`) op een
Python-bestand voert **Ruff** (`ruff format`) uit of, als dat er niet is, **Black**, en geeft
ze de tekst van de editor met de naam van het bestand, zodat ze de
`pyproject.toml` van het project lezen. Elk wordt eerst gezocht in de omgeving van de interpreter
(de `.venv` van het project), dan in `PATH`, in deze volgorde: Ruff van de omgeving,
Black van de omgeving, Ruff in `PATH`, Black in `PATH`. Het resultaat is één
bewerking die ongedaan kan worden gemaakt, en de statusbalk noemt het hulpmiddel, bijvoorbeeld
`Formatted with ruff`. Het werkt ook met taalservers uit.

Als geen van beide is geïnstalleerd, zegt de statusbalk dat; installeer er een in de
omgeving van het project (`pip install ruff`). Een Python-server die zelf opmaakt, zoals
`ruff server`, houdt de taak. De rij **Python-opmaakprogramma** van Doctor toont welk
hulpmiddel Document opmaken gaat gebruiken. Een ontbrekend opmaakprogramma is daar optioneel, en een
waarschuwing alleen zolang Opmaken bij opslaan aan staat.

De tekst blijft zoals hij was, en de statusbalk zegt waarom, wanneer:

- het opmaakprogramma niets afdrukt voor een bestand dat niet leeg is, wat meestal betekent
  dat het bestand overeenkomt met zijn instelling `force-exclude`;
- het resultaat groter is dan 10 MB;
- de buffer is versmald (*Vergroot de buffer om op te maken*) of alleen-lezen is;
- het bestand op een andere machine staat (*Ruff en Black kunnen nog geen bestand op een
  andere machine opmaken*). Een Python-server die zelf opmaakt, maakt externe
  bestanden nog steeds op.

Een opmaakprogramma dat CRLF-regeleinden schrijft, voegt geen lege regels toe, en het bestand wordt
opgeslagen met zijn eigen regeleinden. Een opmaak die klaar is nadat je van tabblad wisselt,
komt nog steeds in zijn eigen bestand terecht.

**Opmaken bij opslaan (Ruff/Black)** op de Python-kaart van Instellingen → LSP maakt een
Python-bestand op met Ruff of Black nadat je het opslaat, en slaat het dan opnieuw op. Het staat
standaard uit, draait alleen na expliciet opslaan (nooit na automatisch opslaan), en
gebruikt Ruff of Black ook wanneer er een Python-server draait die opmaakt. Als er geen
opmaakprogramma is gevonden, zegt de statusbalk dat bij het opslaan.

## Uitvoeren

<a id="running-scripts"></a>Uitvoeren, Python-[uitvoerconfiguraties](/docs/run-debug#run-configurations), de
[testrunner](/docs/test-runner) en de debugger gebruiken allemaal dezelfde
Python. Het statusbalkitem op een Python-bestand toont welke en waarom, bijvoorbeeld
`Python 3.13.5 (.venv)`; klik erop, of gebruik **Python: Interpreter
selecteren** (`python.selectInterpreter`), om een andere voor het project te kiezen
(zie [De Python-interpreter](#the-python-interpreter)). De eerste van
deze wint:

1. de **Interpreter** van een uitvoerconfiguratie;
2. de interpreter die voor het project is gekozen;
3. een omgeving die actief was toen Editora startte (`$VIRTUAL_ENV`, dan
   `$CONDA_PREFIX`);
4. een map `.venv`, `venv`, `env` of `.env` met een `pyvenv.cfg`, gezocht
   vanaf de map van het script tot aan de hoofdmap van het project;
5. de **Python-interpreter** op de Python-kaart van **Instellingen → LSP**;
6. `python3`, dan `python`, in je `PATH`. Op Windows: de `py`-launcher
   (`py -3`), dan `python`, nooit de snelkoppeling van de Microsoft Store.

Een **shebang** die om een bepaalde Python vraagt, wordt gevolgd, zoals `./script`
hem zou volgen. Een shebang die gewoon `python` of `python3` noemt, vraagt niet om een
bepaalde Python, dus voert de Python van het project het script uit, met de opties van de shebang:

| Eerste regel | Voert uit |
| --- | --- |
| `#!/usr/bin/env python3` | de Python van het project |
| `#!/usr/bin/python3 -O` | de Python van het project met `-O` |
| `#!/usr/bin/env python3.12` | `python3.12` |
| `#!/usr/bin/env -S uv run --script` | `uv run --script script` |

Shebangs voor `pypy`, `pipx`, `poetry` en `pdm` worden op dezelfde manier gevolgd. Wanneer de
interpreter waarom een shebang vraagt niet is geïnstalleerd, voert de Python van het project het
script uit, en de console en de statusregel zeggen dat. De **Interpreter** van een configuratie
wint van elke shebang.

Het script draait in **zijn eigen map**. In een project komen de hoofdmap van het project en de
`src/`-map ervan, als die er is, vooraan in `PYTHONPATH` (wat je daar
instelt, blijft erachter staan), zodat `from mypackage import x` werkt in een bestand diep
in het package. Zonder geopend project blijft `PYTHONPATH` zoals het is.
Uitvoer verschijnt terwijl het programma hem afdrukt, niet in één blok aan het einde
(`PYTHONUNBUFFERED=1`), en in UTF-8 op elk platform (`PYTHONIOENCODING`), zodat
`print("✓")` ook op Windows werkt. De **Omgeving** van een configuratie kan
elk van beide variabelen anders instellen.

Een `.pyi`-stub krijgt geen ▶, en `__init__.py` en `conftest.py` ook niet, tenzij
ze een `__main__`-guard hebben. Een guard binnen een string of docstring telt
niet. Een testbestand (`test_*.py`, `*_test.py`) krijgt in plaats daarvan een ▶ voor elke test,
en Uitvoeren erop voert de tests uit: zie [Testrunner](/docs/test-runner).

## Webapps

Bestand uitvoeren en Bestand debuggen op het bestand dat een Django-, Flask- of FastAPI-app start,
serveren de app, onder de Python die [Uitvoeren](#running) gebruikt:

| Bestand | Voert uit |
| --- | --- |
| een `manage.py` die Django noemt | `manage.py runserver` |
| een module die `app = Flask(…)` maakt | `python -m flask --app module:app run --reload` |
| een module die `app = FastAPI(…)` maakt | `python -m uvicorn module:app --reload` |

De variabele van de app mag elke naam hebben, en een module binnen packages (mappen
met een `__init__.py`) krijgt de naam met haar package, zoals `shop.web:app`, en wordt
geserveerd vanuit de map boven het bovenste package, zodat haar imports werken. Een app die
alleen in een fabrieksfunctie wordt gemaakt, zoals `create_app()`, wordt niet herkend, en
een bestand met een `if __name__ == "__main__":`-guard, dat zijn
eigen server start, ook niet: die draaien als scripts. De argumenten die zijn ingesteld met **Bestand: Uitvoeren
met argumenten…** volgen op de opdracht; bij `manage.py` vervangen ze `runserver`, zodat
`migrate` een migratie uitvoert. De standaardpoort van het framework zelf wordt gebruikt, en er
opent geen browser. Stoppen beëindigt de server en zijn reloader.

De debugger volgt de reloader: het herladen proces van de server wordt gedebugd
in een eigen sessie (zie de subprocessen hieronder), zodat breakpoints blijven
stoppen nadat elke codewijziging het herlaadt. Op een externe host, in WSL of in een
container wordt de server in plaats daarvan gedebugd zonder zijn reloader (`--noreload`,
`--no-reload`). Breakpoints in Django- en Jinja-templates worden beschreven onder
[Debuggen](#debugging).

**Uitvoeren: Uitvoerconfiguratie toevoegen** (`run.addConfig`) op zo'n bestand stelt een configuratie voor die naar
het framework is genoemd, zoals `app.py (Flask)`.

## Tests

Python-tests draaien met pytest, of met `unittest` als pytest niet is geïnstalleerd,
met een ▶ op elke test, Test bij cursor uitvoeren, en hun resultaten in Testresultaten;
zie [Python-tests](/docs/test-runner#python-tests). Een test debuggen wordt
beschreven aan het einde van [Debuggen](#debugging).

## Debuggen

Debug een Python-bestand met **Debuggen: Starten / Hervatten** (`debug.start`:
`C-c C-d d` in het Emacs-sneltoetsenschema, F5 in de sneltoetsenschema's van VS Code, CUA en Sublime Text,
Shift+F9 (⌃D op macOS) in het sneltoetsenschema van IntelliJ IDEA), of met
**Bestand debuggen** in het rechtermuisknopmenu van de editor, naast **Bestand uitvoeren**. Het
programma draait zoals [Uitvoeren](#running) het uitvoert: onder dezelfde
interpreter (de virtuele omgeving van het project, de interpreter die voor het project is gekozen,
of die van de shebang), in de eigen map van het script, met de hoofdmap van het project en de
`src/`-map ervan vooraan in `PYTHONPATH`, en met de argumenten die zijn ingesteld met
**Bestand: Uitvoeren met argumenten…** (`file.runWithArgs`). De eerste regel van de Debug-console
toont de opdracht die draait. Wanneer het programma eindigt, toont de console de
afsluitcode.

Een script waarvan de shebang het aan een runner overdraagt (`uv run --script`, `pipx run`,
`poetry run python`, `pdm run python`), wordt gedebugd onder de Python van het project:
de debugger heeft een interpreter nodig, geen runner.

De debugger zelf (debugpy) draait onder dezelfde interpreter wanneer die
interpreter debugpy kan importeren, anders onder de **Python-interpreter** die is ingesteld op
de Python-kaart van Instellingen → LSP.

Een proces dat het programma start, met `multiprocessing` of als
Python-subproces, wordt ook gedebugd, in een eigen sessie naast die van het programma (zie
[Meerdere sessies](/docs/debugging-sessions#several-sessions)). Het tabblad ervan heet zoals debugpy het noemt,
zoals *Subprocess 1234*. De breakpoints ervan stoppen, en het venster Debuggen toont het
wanneer het stopt. Het programma stoppen stopt zijn subprocessen, en het tabblad van een subproces
verdwijnt zodra het eindigt, tenzij het het getoonde tabblad is. Herstarten is niet beschikbaar in de
sessie van een subproces: herstart het programma dat het heeft gestart. Om
subprocessen zonder de debugger te laten draaien, zet je **Python-subprocessen debuggen** uit op
de Python-kaart van **Instellingen → Debugging**. Een programma dat wordt gedebugd op een
[externe host](/docs/debugging-adapters#debugging-on-a-remote-host) voert zijn subprocessen uit zonder de
debugger.

Een breakpoint op een regel van een **Django- of Jinja-template** stopt op die regel.
Het bovenste stackframe van de aanroepstack is de template, en Variabelen toont de context van de
template, zoals het item van een lus en `forloop`. Editora zet dit aan voor een
project dat Django gebruikt (een `manage.py`, of Django in zijn requirements) of
Jinja (Jinja2, Flask of Quart in zijn requirements). **Templatebreakpoints**
op de Python-kaart van **Instellingen → Debugging** stelt het in voor elk project:
**Automatisch** (de standaard), **Django en Jinja**, of **Uit**. Een project in een
externe map wordt niet gedetecteerd, dus kies daar Django en Jinja.

Een pandas-DataFrame of -Series, of een numpy-array, opent als tabel van zijn rijen
met [Weergeven als DataFrame of Weergeven als array](/docs/debugging-values#dataframes-and-numpy-arrays).

Een pytest-test wordt gedebugd vanuit zijn testbestand:

- **Test bij cursor debuggen** (`test.debugAtCaret`) debugt de test bij de cursor
  (het hele bestand buiten elke test).
- Het rechtermuisknopmenu van de editor op een test heeft **Deze test debuggen** (of **Deze
  klasse debuggen**).
- In [Testresultaten](/docs/test-runner) heeft het rechtermuisknopmenu van een Python-test
  **Deze test debuggen** (een klasserij: **Deze klasse debuggen**).

De test draait als `python -m pytest` met zijn node-id, vanuit de hoofdmap van het project (de
map van het bestand als er geen project is), onder de debugger. Wanneer de
interpreter geen pytest heeft, draait een `unittest.TestCase`-test in plaats daarvan onder
`python -m unittest`; voor elke andere test noemt de statusbalk de
interpreter waarin pytest ontbreekt. Een Python-[uitvoerconfiguratie](/docs/run-debug#run-configurations)
kan worden uitgevoerd maar niet gedebugd; debug in plaats daarvan het
bestand ervan.

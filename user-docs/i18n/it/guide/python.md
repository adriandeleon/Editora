---
title: Python
description: "Pyright e l'interprete Python, sottoprogetti e formattazione, esecuzione di script e debug di Python con debugpy."
source: 17408a7a12e0
---

Python riceve l'intelligenza del codice da Pyright, esegue uno script dalla sua guardia `__main__`, e fa il debug con debugpy. Ciò che tutti i linguaggi condividono è nelle pagine [language server](/docs/lsp), [esecuzione](/docs/run-debug) e [debug](/docs/debugging); questa pagina descrive ciò che è specifico di Python.

## Language server

I file Python usano **Pyright** (`pyright-langserver --stdio`). Se i language
server sono disattivati (Impostazioni → LSP), il primo file Python che una finestra apre chiede
**Attivare l'intelligenza del codice Python?** con **Attiva** e **Non ora**. L'offerta arriva
una volta per finestra e segue lo stesso interruttore dei banner di installazione
(`view.toggleInstallPrompts`). Non viene mostrata mentre **Abilita Python (Pyright)**
è disattivato in Impostazioni → LSP.

### L'interprete Python

Pyright analizza il tuo codice con un interprete Python, e può risolvere solo
i pacchetti installati in quell'interprete. Editora sceglie un interprete per
file e lo usa allo stesso modo per Esegui, Debug, i test, Pyright e Formatta documento.
Vince la prima corrispondenza:

1. il campo **Interprete** di una [configurazione di esecuzione](/docs/run-debug), per quella
   configurazione;
2. l'interprete scelto per questo progetto (vedi sotto);
3. l'ambiente da cui è stato avviato Editora (`$VIRTUAL_ENV`, poi
   `$CONDA_PREFIX`), quindi attivare un ambiente virtuale prima di avviare
   Editora funziona;
4. un ambiente virtuale nel progetto: una cartella `.venv`, `venv`, `env` o `.env`
   con un `pyvenv.cfg`, cercata dalla cartella del file fino alla
   radice del progetto. Pyright e la voce della barra di stato cercano dalla cartella in cui
   Pyright ha la radice, quindi un [sottoprogetto Python](#python-sub-projects) trova il proprio.
   Solo in una [cartella attendibile](/docs/trusted-folders): il
   `python` dell'ambiente è qualsiasi cosa la cartella fornisca, e Pyright esegue l'interprete che
   gli viene indicato. Fino ad allora rispondono i passi successivi, e il tooltip della voce di stato dice
   che l'ambiente della cartella aspetta l'attendibilità;
5. **Impostazioni → LSP → Python → Interprete Python (predefinito per Esegui, Debug e
   intelligenza del codice)**, che può essere un percorso o un nome semplice come python3.12
   che viene cercato nel `PATH`;
6. il Python di sistema nel `PATH` (`python3`, poi `python`; su Windows `py -3`,
   poi `python`, mai lo stub di Microsoft Store).

Una voce della barra di stato sui file Python mostra il risultato e il motivo, ad esempio
`Python 3.13.5 (.venv)`, `Python 3.12.4 (PATH)` o `Python 3.13.5 (picked)`.
È l'interprete con cui Pyright analizza. Passaci sopra con il mouse per il comando completo.
Fai clic su di essa, premi Enter dopo averla raggiunta con Tab, o esegui **Python: Seleziona
interprete** (`python.selectInterpreter`), per sceglierne un altro: **Rileva
automaticamente** (l'ordine sopra), quello in uso, gli ambienti del progetto,
ogni Python nel `PATH`, o **Sfoglia…** per qualsiasi file. La riga di un ambiente nomina
la sua cartella, ad esempio `Python 3.13.5 — .venv` o
`Python 3.13.5 — services/api/venv`, con un percorso lungo accorciato nel mezzo, e digitare
filtra le righe per percorso oltre che per nome. Un interprete trovato due volte nel
`PATH` è elencato una volta. **Sfoglia…** verifica che il file risponda a `--version` come
fa Python e non cambia nulla quando non lo fa. La scelta conserva l'intero
comando, argomenti compresi. Viene conservata per progetto; dentro la cartella del progetto
è memorizzata come percorso relativo. In una finestra senza progetto si applica a
ogni file Python sciolto in quella finestra.

La scheda **Python** in Impostazioni → LSP contiene l'interprete predefinito, una
riga **Python: Seleziona interprete** il cui pulsante **Scegli…** apre lo stesso
selettore per il progetto di questa finestra, e **Formatta al salvataggio (Ruff/Black)**. La scheda
si può modificare anche con language server e debug disattivati.

A Pyright viene indicato l'interprete, quindi i pacchetti nel `.venv` di un progetto si risolvono
senza `pyrightconfig.json`. Una scelta cambiata raggiunge subito il server in esecuzione.
Lo stesso vale per un ambiente virtuale creato mentre il progetto è aperto, non appena il suo
`pyvenv.cfg` viene scritto, e per un pacchetto installato al suo interno con `pip install`:
i suoi import si risolvono in pochi secondi, senza riavvio.
Un `pyrightconfig.json` o una sezione `[tool.pyright]` con `venvPath` e `venv`
vince comunque dentro Pyright, e impostazioni come `pythonVersion` o
`typeCheckingMode` vanno anch'esse lì.
[Doctor](/docs/doctor) mostra lo stesso interprete nella sua riga
**Interprete Python**, il cui **Impostazioni…** apre la scheda Python.

### Sottoprogetti Python

La radice del server Python è la cartella più vicina con un `pyproject.toml`,
`setup.py`, `setup.cfg` o `pyrightconfig.json`, altrimenti il repository (`.git`),
altrimenti il `requirements.txt` o `Pipfile` più vicino. Un `docs/requirements.txt`
quindi non separa la documentazione dal pacchetto che documenta.

In una finestra di progetto la radice è la radice del progetto, tranne che per un
sottoprogetto Python: una cartella dentro il progetto con un proprio `pyproject.toml`,
`setup.py`, `setup.cfg` o `pyrightconfig.json`, come un `backend/` accanto a un
`frontend/`. È una cartella dell'area di lavoro a sé, con il proprio `.venv`, il proprio
`src/` e le proprie impostazioni `[tool.pyright]`, e la voce della barra di stato sui suoi
file nomina quel `.venv`. Il progetto e i suoi sottoprogetti condividono un solo
processo Pyright: ogni sottoprogetto vi viene aggiunto come cartella dell'area di lavoro (vedi
[Radici dell'area di lavoro e ciclo di vita](/docs/lsp#workspace-roots-and-lifetime)). Un membro di un workspace uv (sotto un `pyproject.toml` con
`[tool.uv.workspace]`) condivide il server del workspace e il suo unico `.venv`.
Senza un progetto, un membro di un workspace uv trova comunque il `.venv` del workspace.
I progetti remoti mantengono un solo server nella radice del progetto.

### Cosa aggiunge Pyright

- **I nomi inutilizzati sono sbiaditi** (un import o una variabile che nessuno legge) e
  **le chiamate a una funzione deprecata sono barrate**. Questi segni sono disegnati
  nell'editor ma non elencati nella finestra Problemi né contati dal contatore dei
  problemi, dove seppellirebbero gli errori veri.
- **Organizza import** (`lsp.organizeImports`) ordina e raggruppa gli import
  con il comando di Pyright stesso. Lascia al loro posto quelli inutilizzati; sono quelli
  sbiaditi.
- **Trova riferimenti** da una chiamata elenca quella chiamata insieme alle altre, e sull'unica
  chiamata di una funzione resta lì invece di saltare alla definizione.
- **Vai alla definizione** nella libreria standard, in site-packages (compreso il `.venv`
  del progetto) o negli stub inclusi in Pyright apre quel file in modalità
  Visualizzazione, sul server del progetto, e senza gli errori di tipo della libreria stessa.
  La barra di stato dice **Sola lettura**, e **Attiva modifica** nella barra della modalità
  Visualizzazione lo rende modificabile.
- Anche un buffer **senza titolo** impostato su Python viene analizzato. In una finestra di progetto
  vede i moduli del progetto. Una volta salvato, subentra il suo file.
- Un file Python mantiene il suo server fino a **50.000 righe**, anche quando il
  limite **Disattiva il language server oltre** (50.000 righe per impostazione predefinita) è impostato
  più in basso. Pyright può impiegare diversi secondi a rispondere su un
  file così grande; nel frattempo il completamento dice **In attesa di Pyright…**.

Pyright non dà inlay hint, evidenziazione semantica né code lens. Attivarne uno
in un file Python lo dice nella barra di stato. basedpyright, impostato come
server Python come descritto sotto, dà inlay hint ed evidenziazione semantica.

Per usare un altro server, imposta il comando Python in **Impostazioni → LSP**, ad esempio
`basedpyright-langserver --stdio`. Se quel comando non viene trovato, il banner
lo nomina e offre **Impostazioni…**, invece di installare Pyright.

![shelf.py con il cursore su una chiamata a checkout e la scheda hover di Pyright: def checkout(shelf: tuple[Item, ...], limit: int) -> tuple[list[str], float] e la sua docstring; la barra di stato mostra LSP: pyright-langserver e Python 3.13.5 (PATH)](/screenshots/docs/python-hover.png "L'hover di Pyright: la firma dedotta e la docstring.")

### Correzioni rapide per Python

Pyright risponde a una richiesta di azioni sul codice con nulla, quindi Editora aggiunge le
sue alle **Azioni codice** e alla lampadina su un problema Python:

- **Importa Path da pathlib** (o **Importa os**) su un nome che non è
  definito. I suggerimenti di import di Pyright stesso vengono prima; quando non ne ha, un
  elenco integrato di nomi e moduli comuni della libreria standard fornisce
  l'import. La nuova riga va dopo gli import del file, o nel suo
  `from pathlib import …` esistente su una riga. Un modulo del tuo progetto che niente nel
  file raggiunge ancora non viene offerto.
- **Rimuovi l’import inutilizzato sys** su un import sbiadito, un nome alla volta.
- **Ignora reportAssignmentType su questa riga**, elencata sotto **Silenzia**, su
  un errore, un avviso o un'informazione che nomina la sua regola Pyright. Aggiunge
  `# pyright: ignore[reportAssignmentType]` alla fine della riga, o aggiunge la
  regola al commento ignore già presente sulla riga. Non viene offerta su una riga che
  finisce dentro una stringa o con un backslash.

### Formattare Python

Pyright non formatta. **LSP: Formatta documento** (`lsp.formatDocument`) su un
file Python esegue **Ruff** (`ruff format`) o, in mancanza, **Black**, passando
loro il testo dell'editor con il nome del file così che leggano il
`pyproject.toml` del progetto. Ciascuno viene cercato prima nell'ambiente dell'interprete
(il `.venv` del progetto), poi nel `PATH`, in quest'ordine: il Ruff dell'ambiente,
il Black dell'ambiente, Ruff nel `PATH`, Black nel `PATH`. Il risultato è una sola
modifica annullabile, e la barra di stato nomina lo strumento, ad esempio
`Formatted with ruff`. Funziona anche con i language server disattivati.

Se nessuno dei due è installato, la barra di stato lo dice; installane uno nell'ambiente del
progetto (`pip install ruff`). Un server Python che formatta da sé, come
`ruff server`, mantiene il compito. La riga **Formattatore Python** di Doctor mostra quale
strumento userà Formatta documento. Lì un formattatore mancante è facoltativo, e
un avviso solo mentre Formatta al salvataggio è attivo.

Il testo resta com'era, e la barra di stato dice perché, quando:

- il formattatore non stampa nulla per un file che non è vuoto, il che di solito significa
  che il file corrisponde alla sua impostazione `force-exclude`;
- il risultato è più grande di 10 MB;
- il buffer è ristretto (*Allarga il buffer per formattarlo*) o in sola lettura;
- il file è su un altro computer (*Ruff e Black non possono ancora formattare un file su
  un altro computer*). Un server Python che formatta da sé formatta comunque i
  file remoti.

Un formattatore che scrive fine riga CRLF non aggiunge righe vuote, e il file viene
salvato con i propri fine riga. Una formattazione che finisce dopo che hai cambiato scheda
arriva comunque nel proprio file.

**Formatta al salvataggio (Ruff/Black)** nella scheda Python di Impostazioni → LSP formatta un
file Python con Ruff o Black dopo che lo salvi, poi lo salva di nuovo. È
disattivato per impostazione predefinita, viene eseguito solo dopo un salvataggio esplicito (mai dopo il salvataggio automatico), e
usa Ruff o Black anche quando è in esecuzione un server Python che formatta. Senza
formattatore trovato, un salvataggio lo dice nella barra di stato.

## Esecuzione

<a id="running-scripts"></a>Esegui, le [configurazioni di esecuzione](/docs/run-debug#run-configurations) Python, il
[test runner](/docs/test-runner) e il debugger usano tutti lo stesso
Python. La voce della barra di stato su un file Python mostra quale e perché, ad
esempio `Python 3.13.5 (.venv)`; fai clic su di essa, o usa **Python: Seleziona
interprete** (`python.selectInterpreter`), per sceglierne un altro per il progetto
(vedi [L'interprete Python](#the-python-interpreter)). Vince il primo
di questi:

1. l'**Interprete** di una configurazione di esecuzione;
2. l'interprete scelto per il progetto;
3. un ambiente attivo quando è stato avviato Editora (`$VIRTUAL_ENV`, poi
   `$CONDA_PREFIX`);
4. una cartella `.venv`, `venv`, `env` o `.env` che contiene un `pyvenv.cfg`, cercata
   dalla cartella dello script fino alla radice del progetto;
5. l'**Interprete Python** nella scheda Python di **Impostazioni → LSP**;
6. `python3`, poi `python`, nel tuo `PATH`. Su Windows: il launcher `py`
   (`py -3`), poi `python`, mai la scorciatoia di Microsoft Store.

Uno **shebang** che chiede un Python particolare viene seguito, come lo seguirebbe
`./script`. Uno che nomina un semplice `python` o `python3` non chiede alcun Python
particolare, quindi lo script lo esegue il Python del progetto, con le opzioni dello shebang:

| Prima riga | Esegue |
| --- | --- |
| `#!/usr/bin/env python3` | il Python del progetto |
| `#!/usr/bin/python3 -O` | il Python del progetto con `-O` |
| `#!/usr/bin/env python3.12` | `python3.12` |
| `#!/usr/bin/env -S uv run --script` | `uv run --script script` |

Gli shebang con `pypy`, `pipx`, `poetry` e `pdm` vengono seguiti allo stesso modo. Quando
l'interprete chiesto da uno shebang non è installato, lo script lo esegue il Python del progetto,
e la console e la barra di stato lo dicono. L'**Interprete** di una configurazione
vince su qualsiasi shebang.

Lo script gira nella **propria cartella**. In un progetto, la radice del progetto, e la sua
cartella `src/` quando c'è, vanno in testa a `PYTHONPATH` (quello che imposti
lì resta dopo di esse), così `from mypackage import x` funziona in un file in profondità
dentro il pacchetto. Senza un progetto aperto, `PYTHONPATH` resta com'è.
L'output compare man mano che il programma lo stampa, non in un blocco alla fine
(`PYTHONUNBUFFERED=1`), e in UTF-8 su ogni piattaforma (`PYTHONIOENCODING`), così
`print("✓")` funziona anche su Windows. L'**Ambiente** di una configurazione può impostare
diversamente l'una o l'altra variabile.

Uno stub `.pyi` non riceve ▶, e nemmeno `__init__.py` e `conftest.py` a meno che
non abbiano una guardia `__main__`. Una guardia dentro una stringa o una docstring non
conta. Un file di test (`test_*.py`, `*_test.py`) riceve invece un ▶ per ogni test,
ed Esegui su di esso esegue i suoi test: vedi [Esecuzione dei test](/docs/test-runner).

## App web

Esegui file e Debug del file sul file che avvia un'app Django, Flask o FastAPI
servono l'app, con il Python che usa [Esegui](#running):

| File | Esegue |
| --- | --- |
| un `manage.py` che menziona Django | `manage.py runserver` |
| un modulo che crea `app = Flask(…)` | `python -m flask --app module:app run --reload` |
| un modulo che crea `app = FastAPI(…)` | `python -m uvicorn module:app --reload` |

La variabile dell'app può avere qualsiasi nome, e un modulo dentro pacchetti (cartelle
con un `__init__.py`) viene nominato con il suo pacchetto, come `shop.web:app`, e
servito dalla cartella sopra il pacchetto di livello più alto, così i suoi import funzionano. Un'app creata
solo dentro una funzione factory, come `create_app()`, non viene riconosciuta, e
nemmeno un file con una guardia `if __name__ == "__main__":`, che avvia il proprio
server: quelli girano come script. Gli argomenti impostati da **File: Esegui con
argomenti…** seguono il comando; su `manage.py` sostituiscono `runserver`, quindi
`migrate` esegue una migrazione. Viene usata la porta predefinita del framework, e non si apre
alcun browser. Interrompi termina il server e il suo reloader.

Il debugger segue il reloader: il processo ricaricato del server viene sottoposto a debug
in una sessione propria (vedi i sottoprocessi più sotto), quindi i breakpoint continuano a
fermarsi dopo che ogni modifica al codice lo ricarica. Su un host remoto, in WSL o in un
container, il server viene invece sottoposto a debug senza il suo reloader (`--noreload`,
`--no-reload`). I breakpoint nei template Django e Jinja sono descritti in
[Debug](#debugging).

**Esegui: Aggiungi una configurazione di esecuzione** (`run.addConfig`) su un file del genere suggerisce una configurazione che porta il nome
del framework, come `app.py (Flask)`.

## Test

I test Python girano con pytest, o con `unittest` quando pytest non è installato,
con un ▶ su ogni test, Esegui il test al cursore, e i loro risultati in Risultati dei test;
vedi [Test Python](/docs/test-runner#python-tests). Il debug di un test è
descritto alla fine di [Debug](#debugging).

## Debug

Fai il debug di un file Python con **Debug: Avvia / Continua** (`debug.start`:
`C-c C-d d` nella mappatura dei tasti Emacs, F5 nelle mappature dei tasti VS Code, CUA e Sublime Text,
Shift+F9 (⌃D su macOS) nella mappatura dei tasti IntelliJ IDEA), oppure con
**Debug del file** nel menu contestuale dell'editor, accanto a **Esegui file**. Il
programma gira come lo esegue [Esegui](#running): con lo stesso
interprete (l'ambiente virtuale del progetto, quello scelto per il progetto,
o quello dello shebang), nella cartella dello script stesso, con la radice del progetto e la sua
cartella `src/` in testa a `PYTHONPATH`, e con gli argomenti impostati da
**File: Esegui con argomenti…** (`file.runWithArgs`). La prima riga della console di debug
mostra il comando eseguito. Quando il programma termina, la console mostra il suo
codice di uscita.

Uno script il cui shebang lo affida a un runner (`uv run --script`, `pipx run`,
`poetry run python`, `pdm run python`) viene sottoposto a debug con il Python del progetto:
il debugger ha bisogno di un interprete, non di un runner.

Il debugger stesso (debugpy) gira con lo stesso interprete quando quell'interprete
può importare debugpy, altrimenti con l'**Interprete Python** impostato nella
scheda Python di Impostazioni → LSP.

Un processo che il programma avvia, con `multiprocessing` o come sottoprocesso
Python, viene anch'esso sottoposto a debug, in una sessione propria accanto a quella del programma (vedi
[Più sessioni](/docs/debugging-sessions#several-sessions)). La sua scheda prende il nome che le dà debugpy,
come *Subprocess 1234*. I suoi breakpoint si fermano, e la finestra Debug lo mostra
quando si ferma. Fermare il programma ferma i suoi sottoprocessi, e la scheda di un sottoprocesso
scompare quando questo termina, a meno che non sia quella mostrata. Riavvia non è disponibile nella
sessione di un sottoprocesso: riavvia il programma che l'ha avviato. Per eseguire i
sottoprocessi senza il debugger, disattiva **Esegui il debug dei sottoprocessi Python** nella
scheda Python di **Impostazioni → Debug**. Un programma sottoposto a debug su un
[host remoto](/docs/debugging-adapters#debugging-on-a-remote-host) esegue i suoi sottoprocessi senza il
debugger.

Un breakpoint su una riga di un **template Django o Jinja** si ferma su quella riga.
Il frame in cima allo stack delle chiamate è il template, e Variabili mostra il
contesto del template, come l'elemento di un ciclo e `forloop`. Editora attiva questa funzione per un
progetto che usa Django (un `manage.py`, o Django tra i requisiti) o
Jinja (Jinja2, Flask o Quart tra i requisiti). **Breakpoint nei template**
nella scheda Python di **Impostazioni → Debug** la imposta per ogni progetto:
**Automatico** (il valore predefinito), **Django e Jinja**, o **Disattivato**. Un progetto in una
cartella remota non viene rilevato, quindi lì scegli Django e Jinja.

Un DataFrame o una Series di pandas, o un array numpy, si apre come tabella delle sue righe
con [Mostra come DataFrame o Mostra come array](/docs/debugging-values#dataframes-and-numpy-arrays).

Un test pytest viene sottoposto a debug dal suo file di test:

- **Esegui il debug del test al cursore** (`test.debugAtCaret`) fa il debug del test al cursore
  (l'intero file fuori da qualsiasi test).
- Il menu contestuale dell'editor su un test ha **Debug di questo test** (o **Debug
  di questa classe**).
- In [Risultati dei test](/docs/test-runner), il menu contestuale di un test Python
  ha **Debug di questo test** (su una riga di classe: **Debug di questa classe**).

Il test gira come `python -m pytest` con il suo node id, dalla radice del progetto (la
cartella del file quando non c'è un progetto), nel debugger. Quando
l'interprete non ha pytest, un test `unittest.TestCase` gira invece con
`python -m unittest`; per qualsiasi altro test la barra di stato nomina
l'interprete a cui manca pytest. Una
[configurazione di esecuzione](/docs/run-debug#run-configurations) Python si esegue ma non si può sottoporre a debug; fai il debug del
suo file.

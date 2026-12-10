---
title: Dart
description: "Dart e Flutter: intelligenza del codice dall'analysis server di Dart, Esegui file, test e debug con il debugger dell'SDK stesso."
source: 204f9d1a622f
---

Editora conosce Dart: colorazione della sintassi, commenti, rientro e piegatura, la
finestra strumenti Struttura e Vai al simbolo, gli snippet, un modello di Nuovo file e la sua
icona. Il resto viene dall'SDK di Dart, o da quello incluso in Flutter: installa
l'uno o l'altro e metti `dart` (e `flutter`, per le app Flutter) nel tuo `PATH`.

Un file appartiene al **pacchetto** nella cartella più vicina sopra di esso che contiene un
`pubspec.yaml`. Un pacchetto il cui `pubspec.yaml` dipende dall'SDK di Flutter è
un'**app Flutter**; uno che nomina solo `flutter_test` tra le dipendenze di sviluppo
non lo è.

## Language server

<a id="code-intelligence"></a>L'analysis server di Dart stesso (`dart language-server`) è il
[language server](/docs/lsp) di Dart: errori e avvisi, completamento, navigazione,
rinomina e formattazione. La sua scheda è **Dart** in **Impostazioni → LSP**;
un comando vuoto esegue il `dart` del tuo `PATH`.

Un `analysis_options.yaml` può nominare plugin dell'analizzatore, che il server esegue, quindi
in una cartella che non hai [reso attendibile](/docs/trusted-folders) il server
aspetta finché la cartella ne ha uno
(vedi [Server che caricano la build di un progetto](/docs/lsp#servers-that-load-a-projects-build)).

## Esecuzione

Un file Dart con un `main` di primo livello ha un ▶ su quella riga. **Esegui file**
(`file.run`: `C-c r` nella mappatura dei tasti Emacs, Ctrl+Shift+B (⌘⇧B su macOS) in VS Code) lo esegue:

- un normale programma Dart con `dart run`, nella cartella del suo pacchetto (o nella
  cartella del file stesso fuori da un pacchetto);
- un file di un'app Flutter con `flutter run -t`, nella cartella dell'app, sul
  desktop di questo computer (`linux`, `macos` o `windows`), oppure sul dispositivo indicato
  in **Dispositivo Flutter** nella scheda Dart di **Impostazioni → Debug**: un id
  di dispositivo come lo elenca `flutter devices`, ad esempio `chrome` o un emulatore.

Gli argomenti impostati da **File: Esegui con argomenti…** vanno al programma. Le configurazioni
di esecuzione Dart vengono eseguite e sottoposte a debug allo stesso modo.

![bin/shelf_sample.dart nell'editor con un segno di esecuzione accanto a main, la finestra strumenti Struttura che elenca main, e la finestra strumenti Esecuzione con le righe del totale e del rifornimento del programma e Process finished with exit code 0](/screenshots/docs/lang-dart.png "Esegui file su un programma Dart.")

## Test

Un file di test (`_test.dart`) gira con `dart test`, o `flutter test` in un
pacchetto Flutter, e i suoi risultati vanno in [Risultati dei test](/docs/test-runner).
**Esegui il test al cursore** (`test.runAtCaret`) esegue solo il `test`, `testWidgets`
o `group` in cui si trova il cursore (`--plain-name`); fuori da essi, tutti i test del
file.

## Debug

**Debug: Avvia / Continua** (`debug.start`: `C-c C-d d` nella mappatura dei tasti Emacs,
F5 nelle mappature dei tasti VS Code, CUA e Sublime Text, Shift+F9 (⌃D su macOS) nella mappatura dei tasti IntelliJ IDEA) o **Debug del file** fa il debug di un
file Dart con il debugger dell'SDK stesso: `dart debug_adapter` per un programma Dart,
`flutter debug_adapter` per un file di un'app Flutter, sullo stesso dispositivo di Esegui
file.

- **Breakpoint**, con condizioni, e logpoint.
- **Esecuzione passo passo**, lo **stack delle chiamate**, le **Variabili**, le espressioni di controllo e l'hover.
- **Eccezioni**: il programma si ferma su un'eccezione non intercettata, come in VS Code;
  nell'elenco dei Breakpoint, **Tutte le eccezioni** si ferma su ogni eccezione lanciata.
- Le fermate restano nel tuo codice: le librerie dell'SDK e degli altri pacchetti vengono
  scavalcate.

**Esegui il debug del test al cursore** in un file `_test.dart` fa il debug del `test`, `testWidgets`
o `group` in cui si trova il cursore, da solo, con il test runner di Dart (o di Flutter);
fuori da essi, di tutti i test del file.

## Installazione

L'SDK di Dart, o quello di Flutter, porta il language server e il debugger: metti
`dart` (e `flutter`) nel tuo `PATH`, o impostane i percorsi. La scheda Dart di
**Impostazioni → Debug**, **Dart e Flutter (dart debug_adapter)**, ha
i campi **Percorso di dart** e **Percorso di flutter** (vuoti: quello del tuo `PATH`),
**Dispositivo Flutter** e **Abilita il debug Dart e Flutter**. Né questa né
la scheda Dart di Impostazioni → LSP ha un pulsante Installa.
[Doctor](/docs/doctor) ha righe per `dart` e
`flutter`.

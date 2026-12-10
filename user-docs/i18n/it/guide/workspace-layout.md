---
title: Disposizione, finestre e modalità di concentrazione
description: "Gruppi di editor e due viste di un file, disposizione delle finestre strumenti, la pagina di benvenuto, le modalità di concentrazione Zen e UI semplice, e gli elementi e la barra degli strumenti della finestra."
source: a4af86f17b1a
---

Parte di [Progetti, finestre e file](/docs/workspace): come è disposta una finestra e quanto ne vedi.

## Gruppi di editor: due file insieme

L'area dell'editor si divide in **gruppi di editor** indipendenti, ciascuno con le proprie
schede e la propria selezione, così un header può stare accanto alla sua implementazione o un
test accanto a ciò che verifica.

| Azione | Comando | Tasto Emacs |
| --- | --- | --- |
| Dividere il gruppo a destra | `view.splitEditorRight` | (palette) |
| Dividere il gruppo in basso | `view.splitEditorDown` | (palette) |
| Spostare il file nel gruppo successivo | `view.moveToNextGroup` | (palette) |
| Attivare il gruppo successivo | `view.focusNextGroup` | (palette) |
| Riunire tutti i gruppi in uno | `view.unsplitEditorGroups` | (palette) |

Tutti e cinque si possono assegnare a un tasto in Impostazioni → Mappature tasti come qualsiasi altro comando.

- Le divisioni si **annidano**, quindi una coppia affiancata può contenere una coppia impilata e puoi
  costruire una disposizione a L. Dividere due volte nella **stessa** direzione allarga la
  riga esistente invece di concatenare, il che ti dà tre colonne uguali anziché
  una colonna e un resto che si restringe.
- **Trascina una scheda su un altro gruppo** per spostarla lì, oppure sul **bordo** di un gruppo
  per dividere quel gruppo e rilasciare il file da quel lato; un'evidenziazione traslucida
  mostra dove finirà.
- Chiudere l'ultimo file di un gruppo lo **fa sparire**, così non ti ritrovi mai a guardare
  un riquadro vuoto.
- La disposizione viene **salvata con la sessione** e ripristinata all'avvio successivo. Un
  file che nel frattempo è sparito non lascia un riquadro vuoto.

![Due gruppi di editor affiancati: Shelf.java a sinistra e ShelfTest.java a destra, ciascuno con la propria barra delle schede, il proprio cursore e la propria barra di scorrimento](/screenshots/docs/editor-groups.png "Dividi il gruppo editor a destra: un test accanto a ciò che verifica, ogni gruppo con le proprie schede.")

### Due viste di un file

Separatamente dai gruppi di editor, puoi dividere il *file corrente* in due viste
dello stesso buffer, utile per leggere una parte mentre ne modifichi un'altra. Le due
cose si possono combinare.

Entrambe le viste condividono **un'unica cronologia di annullamento**: una modifica fatta in un riquadro può essere annullata
dall'altro, esattamente una volta, e l'annullamento sposta il cursore del riquadro da cui è stato
eseguito.

| Divisione | Comando | Tasto Emacs | Altre mappature |
| --- | --- | --- | --- |
| Affiancata | `view.splitVertical` | `C-x 3` | VS Code: Ctrl+\ |
| Impilata | `view.splitHorizontal` | `C-x 2` | — |
| Annulla divisione | `view.unsplit` | `C-x 1` | — |

Questi comandi sono disattivati sulle schede che non sono buffer di testo: le pagine di benvenuto e
Doctor e i visualizzatori di immagini, esadecimale, PDF e diff.

## Disposizione delle finestre strumenti

Le finestre strumenti stanno su tre strisce (sinistra, destra e in basso), e puoi
riorganizzarle senza lasciare la tastiera né cercare un'impostazione.

| Azione | Comando | Tasto Emacs |
| --- | --- | --- |
| Massimizzare / ripristinare la finestra strumenti | `view.maximizeToolWindow` | `C-x f` |
| Sganciarla in una finestra propria | `view.floatToolWindow` | (palette) |
| Aprire una seconda finestra su un lato | `view.splitToolWindow` | (palette) |
| Chiudere la finestra strumenti attiva | `view.closeFocusedToolWindow` | `C-x 0`, o `M-g` mentre la finestra strumenti ha il focus |

Massimizza e Sgancia hanno anche un pulsante ciascuno nell'intestazione della finestra strumenti, e il
menu contestuale dell'intestazione li contiene tutti e tre. Ciascuno agisce sulla finestra strumenti
attiva, o sull'unica aperta; con due aperte e il focus altrove, il comando
lo dice invece di tirare a indovinare.

- **Massimizza** espande una finestra strumenti sulla sua divisione e torna indietro con un secondo comando. Vale
  solo per la sessione e non viene mai salvato, quindi una finestra massimizzata non può riaprirsi
  all'avvio successivo coprendo l'editor.
- **Riaggancia trascinando il suo pulsante nella striscia** su un'altra striscia. Rilasciarlo su
  un pulsante esistente lo inserisce prima o dopo; rilasciarlo su uno spazio vuoto della striscia
  lo aggiunge in fondo a quel lato. Una finestra che era aperta resta aperta sul nuovo
  lato.
- **Due finestre possono condividere un lato**, per esempio Progetto sopra Struttura. Usa **Apri
  in affiancata** dal menu contestuale del pulsante nella striscia, o `view.splitToolWindow`,
  che elenca solo le finestre che in quel momento possono unirsi a un lato. Sinistra
  e destra si dividono verticalmente; il lato in basso si divide **orizzontalmente**, così due
  console affiancate restano entrambe leggibili. Una terza finestra rimpiazza
  la compagna, non la principale. Aprire una finestra strumenti in qualsiasi altro modo
  *sostituisce* quella sul suo lato.
- **Sganciata**, una finestra strumenti sta in una finestra propria, che appartiene all'editor.
  Fluttua sopra l'editor, si riduce a icona con esso e si chiude con esso. Le dimensioni vengono ricordate,
  e riutilizzate solo quando si sovrappongono ancora a uno schermo, quindi una finestra salvata su un
  monitor poi scollegato viene ricentrata invece di aprirsi in un punto che non puoi
  raggiungere. Chiudere una finestra sganciata chiude la finestra strumenti; riaprirla dalla
  striscia la riaggancia.

Ogni finestra strumenti ricorda **le proprie dimensioni**, anziché condividere un unico valore per
lato, e l'intera disposizione viene salvata con la sessione.

Il pulsante di una finestra strumenti nella striscia esegue il comando della finestra, quindi un pulsante la cui
funzione è spenta, o la finestra TODO per un file senza corrispondenze, spiega il motivo nella
barra di stato invece di aprirsi. Una finestra visibile si nasconde con il suo pulsante, e ogni
comando Finestra strumenti (compresi Git Log e quelli degli strumenti di build) nasconde la sua finestra quando
viene eseguito di nuovo. Il tooltip di un pulsante segue il titolo della sua finestra.

**Impostazioni → Finestre strumenti** elenca le finestre sotto **Sinistra**, **Destra** e
**In basso**, nell'ordine in cui i loro pulsanti stanno su ciascuna striscia. Ogni riga ha un
interruttore che mostra o nasconde il pulsante della finestra nella striscia, il lato a cui si aggancia,
e ▲ ▼ per spostarla di un posto tra i pulsanti mostrati su quel lato; l'elenco
segue ogni modifica. Si può impostare anche il lato di una finestra nascosta. Una finestra
la cui funzione è spenta (Progetto, Commit, Note personali, Problemi, Debug) ha la sua
riga in grigio, con la pagina delle Impostazioni che la attiva. La riga **Disposizione**
dice che la disposizione viene salvata per progetto (o per finestra quando nessun progetto è
aperto), quindi gli altri progetti mantengono la propria, e che **Ripristina valori predefiniti** non
la cambia. Il suo pulsante **Ripristina disposizione predefinita** rimette ogni finestra sul
proprio lato, visibile o nascosta come in una nuova installazione, nell'ordine predefinito; chiede
prima, a meno che la disposizione non sia già quella predefinita.

![Le Impostazioni sulla pagina Finestre strumenti: una riga Disposizione con Ripristina disposizione predefinita, poi le finestre elencate sotto Sinistra e Destra, ogni riga con un interruttore, un menu del lato e le frecce su e giù](/screenshots/docs/settings-tool-windows.png "Impostazioni → Finestre strumenti: mostra o nascondi il pulsante di ogni finestra, scegline il lato e ordina le strisce.")

## La pagina di benvenuto

Senza una sessione da ripristinare, Editora apre una **Pagina di benvenuto** (una vera scheda).
Riaprila da **Aiuto → Pagina di benvenuto** (`view.welcome`). Dall'alto in basso contiene:

![La scheda di benvenuto con il logo di Editora, un elenco Inizio (Nuovo file, Apri file, Apri cartella come progetto, Clona repository Git, Palette dei comandi) con le scorciatoie, e gli elenchi Progetti recenti e File recenti](/screenshots/docs/welcome.png "La pagina di benvenuto, con la finestra strumenti Progetto aperta accanto.")

- **Inizio**: Nuovo file, Apri file, Apri cartella (come progetto), Clona repository
  Git e la Palette dei comandi, ciascuno con la sua scorciatoia quando la mappatura
  ne assegna una.
- **Progetti recenti**, dal più nuovo. Sceglierne uno apre o porta in primo piano la finestra di quel
  progetto. Un progetto la cui cartella non esiste più viene omesso.
- **File recenti**. Ogni riga mostra il nome del file, il progetto a cui appartiene
  (o l'host di un file remoto) e la sua cartella: relativa al progetto, o
  che inizia con `~`. Una cartella lunga viene accorciata dall'inizio. Fai clic con il tasto destro su una
  riga per copiarne il percorso o rimuoverla dall'elenco.
- **Siti remoti**: i tuoi siti SFTP salvati; sceglierne uno apre il modulo di connessione
  già compilato.
- **Personalizza**: la mappatura e il tema attuali; fai clic su uno dei due per cambiarlo. Con
  la mappatura Emacs spiega anche la notazione (`C-` è Ctrl, `M-` è Alt).
  Alla prima esecuzione, prima che ci sia qualcosa di recente, questo blocco sta subito sotto
  Inizio.
- **Aiuto**: Documentazione, Novità (le note di rilascio della versione che
  usi) e Doctor.

I primi nove progetti e file sono numerati: premi **1**–**9** per aprirne uno.
Quando la pagina si apre, la prima voce ha il focus, quindi Enter la apre. Gli elenchi
lunghi mostrano cinque voci e un collegamento "Mostra altri N".

Chiudere l'ultima scheda non riporta la pagina di benvenuto. L'area dell'editor
mostra invece un breve elenco (Apri file, Apri cartella, Palette dei comandi, Pagina di
benvenuto) con le relative scorciatoie.

## Modalità di concentrazione

- La **modalità Zen** nasconde gli elementi della finestra per scrivere senza distrazioni, con una piccola
  "Z" fluttuante per uscire. Attivala o disattivala dalla palette (`view.toggleZen`), con `C-c z`,
  o avvia con l'opzione `--zen`.
- La **modalità Expert** è una modalità di concentrazione più leggera di Zen: toglie solo gli elementi della
  finestra (la barra dei menu, la barra degli strumenti, la barra delle schede, il percorso, le strisce degli strumenti, le guide degli spazi) ma
  **mantiene la vista completa dell'editor**, i numeri di riga, la barra di stato, la minimappa, i righelli,
  le guide di indentazione e l'evidenziazione della riga corrente, così resti orientato. Attivala o disattivala
  dalla palette (`view.toggleExpert`), con `C-c C-e`, da Impostazioni → Interfaccia → Modalità, dal
  pulsante fluttuante "E" o con l'opzione `--expert`. Expert e Zen si escludono
  a vicenda e, come Zen, vale per singola finestra e non cambia mai le tue impostazioni salvate.
  Con la barra dei menu unita alla barra del titolo, se ne vanno solo i menu; il titolo
  della finestra e i pulsanti restano. I comandi restano sui loro tasti e nella palette.
- La **modalità UI semplice** riduce l'editor all'essenziale: nasconde i gruppi aggiuntivi della
  barra degli strumenti, la striscia delle finestre strumenti, il percorso, il margine e la
  minimappa, e spegne le funzioni più pesanti (LSP, debug, Git, cursori
  multipli) per una superficie tranquilla. Attivala o disattivala da Impostazioni → Interfaccia → Modalità, dal
  pulsante della barra degli strumenti all'estremità destra accanto a Impostazioni (non finisce mai nel
  menu di overflow), dalla palette
  (`view.toggleSimpleMode`) o con l'opzione `--simple` (solo per la sessione). Disattivarla
  ripristina tutto.

  **Mantiene una barra dei menu**, ridotta a File, Modifica, Trova, Vista e Aiuto: i
  menu delle funzioni che la modalità spegne (intelligenza del codice, esecuzione e
  debug, controllo versione, finestre strumenti) vengono rimossi. Il menu Vista ridotto
  mantiene l'interruttore della modalità UI semplice, così puoi uscire dalla modalità nello stesso modo in cui
  ci sei entrato.

  I menu contestuali vengono ridotti allo stesso modo:

  - **Scheda:** Salva, Salva con nome, Cifra… (Blocca il file su un file cifrato), Stampa,
    Esporta in PDF, Chiudi, Chiudi le altre schede, Chiudi tutte le schede, Mostra nella mappa (quando i progetti
    sono attivi), Mostra nel file manager, Copia percorso e Rinomina. Sgancia scheda resta su una scheda
    che era stata fissata prima.
  - **Editor:** Commenta / Decommenta, i suggerimenti ortografici, Taglia, Copia,
    Incolla, Annulla, Ripeti, Seleziona tutto, Stampa ed Esporta in PDF.
  - **Albero del progetto:** Nuovo (un file o una cartella), Rinomina, Annulla spostamento, Elimina,
    Mostra nella mappa e Mostra nel file manager.
  - **Anteprima** (Markdown, Typst, Markwhen, diagrammi): le azioni di copia, Vai alla
    riga sorgente, Ingrandisci, Esporta in PDF e Stampa. Copia come HTML e gli altri formati di
    esportazione sono nascosti.

  Git, Cronologia locale, le azioni di confronto, Apri terminale, Fissa scheda, segnalibri e
  note, Strumenti esterni e le voci dei plugin, e i sottomenu Esegui, Debug, language server,
  build, IA, Markdown e Typst vengono omessi. Disattivare la modalità semplice riporta ogni voce.

## Elementi della finestra

Ogni riga di elementi della finestra può essere nascosta singolarmente in **Impostazioni → Interfaccia →
Elementi della finestra**: la barra dei menu, la barra degli strumenti, la barra di stato, la barra delle schede, il percorso e
la striscia delle finestre strumenti. (Nascondere la striscia nasconde il pulsante di ogni finestra strumenti,
qualunque cosa dica la pagina Finestre strumenti; le finestre si aprono comunque con le loro
scorciatoie da tastiera e dalla palette.)

**Unisci la barra dei menu alla barra del titolo** va oltre: la finestra viene disegnata
senza una barra del titolo di sistema, e i menu, il titolo della finestra e i pulsanti
di sistema condividono quell'unica riga, il che restituisce all'editor un'intera barra di spazio
verticale. Riduci a icona, massimizza, chiudi, trascina per spostare, doppio clic per massimizzare,
il ridimensionamento dai bordi e l'aggancio restano tutti quelli della piattaforma; cambia solo la posizione dei
menu. La finestra si trascina dal
titolo al centro della barra oltre che dalle sue parti vuote.

È **attiva per impostazione predefinita** e **si applica al riavvio**, perché lo stile di una finestra
è fissato una volta che è stata mostrata. Disattivala per avere la barra del titolo di sistema con la
barra dei menu sotto. **Solo Linux e Windows:** su
macOS i menu stanno nella barra dei menu di sistema, quindi la casella è disattivata, con una
nota che spiega perché. È anche nella palette come `view.toggleExtendedWindow`.

Il **percorso** (breadcrumb) sta direttamente sotto l'area dell'editor, largo quanto l'editor.
Scrive la tua cartella home come un unico elemento `~`, che porta comunque
lì. In un file Markdown prosegue con il percorso dei titoli al
cursore.

Nella **barra di stato**, indentazione, fine riga e codifica sono un unico segmento
(`Tab 4 · LF · UTF-8`). Ogni parte ha un proprio clic, con il proprio tooltip
e comando, e il segmento compare solo quando un file è aperto. In un
file Python che mescola tabulazioni e spazi in un modo che Python rifiuta, la parte dell'indentazione
riporta `Tab 4 · mixed indent` nel colore di avviso (vedi
[Modifica](/docs/editing#python)). La codifica
è mostrata nel colore di avviso quando Editora ha dovuto indovinarla; vedi
[Codifiche dei file](/docs/workspace#file-encodings). Un file le cui
righe non terminano tutte allo stesso modo riporta **Misti** con il fine riga prevalente, per
esempio `Mixed (LF)`; vedi
[File con fine riga misti](/docs/editorconfig#files-with-mixed-line-endings).

### La barra degli strumenti

**Impostazioni → Barra degli strumenti** aggiunge, rimuove e riordina le icone; fai clic con il tasto destro sulla
barra degli strumenti e scegli *Personalizza barra degli strumenti…* per trascinarle direttamente sulla barra (trascinane
una fuori per rimuoverla). *Ripristina disposizione predefinita* la riporta com'era.

La barra è composta da due contenitori su una riga. Il **gruppo di icone** è ciò che
personalizzi, ed è ciò che si comprime nella freccia di overflow quando la finestra
diventa stretta. La **coda** è fissata all'estremità destra e non va mai in overflow, così una
finestra stretta non può nascondere il controllo che avvia un'esecuzione. Contiene il
selettore della configurazione di esecuzione con i suoi pulsanti Esegui, Debug e Arresta, il selettore
di progetto, Apri cartella, i badge della build e Impostazioni. Il selettore e i suoi pulsanti Esegui,
Debug e Arresta non sono elementi trascinabili in Impostazioni → Barra degli strumenti.

Un pulsante il cui comando non può agire (Salva con nome senza un file in primo piano, Commit fuori
da un repository) è in grigio, come la sua riga di menu. Ogni pulsante prende il nome dal suo
comando, con il suo tasto nel tooltip, e Tab salta i pulsanti della barra.

**File recenti sta nel gruppo di icone**, tra Salva con nome e Annulla, e può essere
trascinato altrove o rimosso come qualsiasi altra icona.

Il suo menu a discesa è largo quanto il nome di file più lungo, fino a un limite, con l'etichetta del
progetto di ogni file allineata in una colonna. Passa il mouse su una riga per vedere il percorso
completo del file. L'icona del cestino di una riga chiede conferma prima di rimuovere quel file dall'elenco, e la
domanda mostra il percorso completo, così due file con lo stesso nome sono facili da
distinguere.

Taglia, copia e incolla non sono nella disposizione predefinita. Sono elementi del catalogo che
puoi trascinare sulla barra.

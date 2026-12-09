---
title: "Mappa del progetto: note, modifiche e percorsi"
description: "Note sulle schede, modifiche recenti e responsabili, revisione delle modifiche, dipendenze e metriche, viste di lavoro, percorsi, cartelle grandi ed esportazione della mappa."
source: d54ae3533471
---

Parte della [Mappa del progetto](/docs/project-map): ciò che la mappa sovrappone a un progetto, e le viste, i percorsi e le immagini che ne conservi.

## Note sulle schede

Seleziona del testo in una scheda di anteprima (di un file o di una dichiarazione) e sopra la
selezione compare una piccola barra con **Aggiungi nota personale**; la richiesta della nota si apre sopra
la finestra della mappa e nomina il file e le righe. Le stesse scorciatoie che aggiungono una nota
o attivano un segnalibro in un editor (`C-c n` e `C-c m` nella mappatura Emacs) funzionano
dentro una scheda con il focus, sul file di quella scheda.

Il pulsante **Note** prima di **Apri** conta le note su ciò che la scheda mostra e
le attacca accanto a essa come piccoli fogli modificabili, ciascuno legato da un connettore alla sua
riga, che è segnata nell'ambra della nota.

- I tasti di movimento del cursore della mappatura funzionano in un foglio come nel riquadro Note dell'editor (`C-f`,
  `C-b`, `C-n`, `C-p`, `C-a`, `C-e`, `M-f`, `M-b` nella mappatura Emacs), e
  anche in una scheda di nota.
- La **×** di un foglio toglie quella sola nota dalla scheda; resta salvata e
  torna la prossima volta che la scheda mostra le sue note.
- Accanto a una scheda stanno fino a due pile di fogli; le altre si raccolgono in un unico foglio **+K
  altre note** che apre la scheda di nota del file.
- Le note seguono le modifiche fatte al file fuori da Editora; una il cui testo non si
  trova più viene segnata come orfana.
- Mentre **Nascondi tutte le note personali aperte** è attiva, il pulsante Note lo dice.

Il badge delle note personali di un file sulla mappa, e **Note personali** nel menu della sua riga,
aprono la scheda del file con le sue note già fuori. Le note di una cartella si aprono in
una scheda di nota propria. In una scheda di nota, ogni nota è preceduta dalla sua riga;
fai clic sull'intestazione per aprire lì il file.

## Modifiche recenti e responsabili

⋯ → **Mostra modifiche recenti** riscalda ogni riga in base a quanto spesso è cambiata negli ultimi
90 giorni, con una barra di calore lungo il piede della riga. Passa sopra una riga per vedere quanti
commit l'hanno toccata e chi l'ha modificata per ultimo. L'opzione è disattivata per impostazione predefinita.

- I merge sono esclusi, e una cronologia molto lunga viene letta solo fino a un limite, così
  la mappa resta veloce; un file rinominato o spostato mantiene la sua cronologia.
- Una cartella non è mai più calda della cartella in cui si trova.
- Un clone superficiale conta solo la cronologia che contiene, quindi un clone di un solo commit
  non mostra calore.
- Quando non c'è nulla da mostrare (un clone superficiale, nessuna cronologia Git, nessun commit nella
  finestra di tempo) o sono stati letti solo i commit più recenti, attivare l'opzione lo dice
  nella riga di stato della mappa.

Se il progetto ha un file `CODEOWNERS` (in `.github/`, nella radice, in `docs/` o in
`.gitlab/`, con le sezioni GitLab e i loro responsabili predefiniti) o file `OWNERS` in stile Kubernetes,
il suggerimento di ogni riga dice chi ne è responsabile, e chi la revisiona quando un
file `OWNERS` nomina dei revisori. Una cartella il cui file `OWNERS` nomina solo revisori
li mostra come revisori, e i suoi responsabili vengono dalla cartella più vicina sopra di essa che
nomina degli approvatori. Team e alias appaiono come li scrive il file: tutto viene
letto dai file del progetto stesso, senza rete, e un file dei responsabili modificato viene
riletto.

La scheda [Panoramica del progetto](/docs/project-map#project-overview) aggiunge entrambi: **I più modificati (90
giorni)** elenca le cartelle in cui si concentra la maggior parte del lavoro, contando i commit sui
file propri di ogni cartella ed escludendo le cartelle generate, vendorizzate e ignorate,
e **Responsabili** elenca chi è responsabile del progetto e delle sue cartelle di primo livello. La
riga di stato di una scheda termina con l'ultima modifica al suo file o alla sua dichiarazione; in un clone
superficiale, una modifica più vecchia della cronologia del clone si legge *prima della cronologia di questo
clone superficiale*.

**Cronologia della dichiarazione**, nel sottomenu **Git** ▸ di una scheda di dichiarazione o nel menu di una
riga della Struttura (`projectMap.declarationHistory`), apre accanto una scheda
che elenca ogni commit che ha modificato quel metodo, classe o campo, dal più recente,
con quanti commit e autori ci sono e chi l'ha aggiunto.

- Sotto l'elenco, **Modifiche** mostra cosa vi ha cambiato il commit scelto, e
  **Blame** mostra chi ha modificato per ultimo ciascuna delle sue righe.
- `Enter` o un doppio clic (o **Apri commit**) apre nell'editor il diff del
  file in quel commit.
- Le righe non ancora committate non hanno cronologia, e la scheda lo dice.

## Rivedere le modifiche

⋯ → **Rivedi modifiche** (`projectMap.reviewChanges`), o **Mostra modifiche**
(`projectMap.changes`) su un file o una cartella modificati, apre la scheda **Modifiche**:
ogni file modificato rispetto a HEAD sotto la cartella della mappa, compresi quelli non tracciati, con
le righe che ciascuno aggiunge e rimuove, e sotto di essi il diff del file scelto, con le
righe numerate come nel file vecchio e in quello nuovo e le parole cambiate da una riga modificata
evidenziate.

- `F7` / `Shift+F7`, le frecce, o i tasti Modifica successiva / precedente della tua mappatura
  (`git.nextChange`, `git.previousChange`) digitati sulla mappa scorrono i
  blocchi di modifiche di ogni file.
- `Enter` su una riga apre la scheda di quel file in quel punto, `Ctrl+Enter` (**Apri
  nell'editor**) l'editor, e **Confronta con HEAD** il
  [diff](/docs/diff-merge#diff-viewer) affiancato.
- La scheda segue lo stato Git mentre salvi e fai commit; **Aggiorna** interroga di nuovo
  Git.

**Rivedere un branch.** Il menu **Rispetto a** della scheda sceglie con cosa viene confrontato l'albero
di lavoro: *Modifiche non confermate (rispetto a HEAD)*, *Questo branch, da quando ha
lasciato* il branch predefinito, o *Da quando ha lasciato un altro branch*. Le ultime due mostrano
tutto ciò che il tuo branch cambia, committato o no, come fa una pull request. I
file modificati del branch ricevono una striscia sulla mappa, e le cartelle che li contengono una
attenuata, con un suggerimento che lo dice. **Confronta con la base** apre il diff dell'editor
di un file rispetto al commit da cui il branch è partito.

## Dipendenze e metriche del codice

**Dipendenze**, nel menu di una cartella o di un file sorgente sulla mappa o nel menu di una
scheda di codice, e ⋯ → **Dipendenze del progetto**, aprono una scheda che mostra cosa un
file o una cartella usa del progetto e cosa lo usa.

- **Intorno** lo disegna al centro, ciò che lo usa a sinistra e ciò che usa
  a destra, **File** un riquadro per file o **Cartelle** un riquadro per cartella,
  con ciò che sta da entrambi i lati segnato **⇄**.
- Per una cartella, **Dentro** mostra come le sue parti si usano a vicenda, come una matrice
  ordinata in modo che i cicli risaltino.
- Premi qualsiasi cosa (un riquadro o una cella) per elencare le righe di import che ci sono dietro, e
  premi una riga per aprirla; `Enter` sposta la scheda su un file o una cartella, e
  `Backspace` torna indietro.

La scheda legge gli import dei file in Java, Kotlin, Groovy, Scala, C#, PHP,
Python, JavaScript, TypeScript, Go, Rust, C, C++, Ruby e Dart, senza una
build né un language server.

⋯ → **Mostra dipendenze della selezione**
(`projectMap.toggleDependencyOverlay`) colora le righe che il file o la cartella
selezionati usano (viola), le righe che li usano (oliva) e le righe da entrambi i lati
(ambra), cartelle comprese, così una cartella compressa mostra comunque che qualcosa al suo
interno è coinvolto. Il suggerimento dice da quale lato sta una riga, e la riga di stato
quanti file ci sono in ciascuna direzione. Legge gli stessi import della scheda Dipendenze e
viene ricordata per area di lavoro.

**Metriche del codice**, nel menu di una cartella sulla mappa, o ⋯ → **Metriche del codice
del progetto**, apre una scheda che elenca i file della cartella (**File**) o le sue
sottocartelle sommate (**Parti**), con le loro righe di **Codice** e
**Commenti**, la loro **Complessità** (punti di decisione: `if`, cicli, `case`,
`catch`, `&&` e `||`, `?:`) e le loro **Modifiche**, i commit degli ultimi 90
giorni.

- **Hotspot** dà un punteggio al codice che è insieme complesso e modificato spesso, 100 per il
  più caldo, e i più caldi vengono per primi; senza cronologia Git, vengono per primi i più
  complessi.
- Ogni colonna si può ordinare. Il riepilogo dà i totali della cartella e il suo codice per
  linguaggio.
- `Enter` apre la scheda di un file o guarda dentro una sottocartella, e `Backspace` torna
  indietro.

## Viste di lavoro

Una vista di lavoro è una vista della mappa a cui puoi tornare.

- **Salvarne una.** Scegli ⋯ → **Viste di lavoro** ▸ **Salva quella attuale come…** e dalle
  un nome. Conserva le cartelle aperte, la riga selezionata, lo zoom e lo spostamento della vista, e
  le schede aperte con le loro colonne Struttura, il blocco, il cursore e la posizione di scorrimento,
  e le risposte chieste da esse (riferimenti, chiamanti e il resto, con i loro
  connettori e l'elenco **+N altri**), che tornano senza interrogare di nuovo il language
  server. Salvare con un nome che hai già usato sostituisce quella vista.
- **Mostrarla di nuovo.** Scegli la vista dallo stesso menu. Torna come farebbe dopo un
  riavvio: la ricerca viene azzerata, un percorso in riproduzione termina, le schede che
  hai aperte ora si chiudono, e le cartelle e le schede della vista tornano con lo zoom
  e lo spostamento che hai salvato. Ciò che è stato eliminato nel frattempo viene scartato.
- **Elimina** ▸ ne rimuove una.

### Più viste di lavoro insieme

- **Aggiungi alla mappa** ▸ *vista* (o **Mappa del progetto: Aggiungi un insieme di lavoro alla mappa**) apre le
  schede di una vista accanto alle schede che hai aperte, senza chiudere nulla, come
  **gruppo**: le sue schede stanno dentro un contorno sfumato del colore del gruppo, con un
  pulsante che lo nomina in alto a sinistra. Aggiungi un'altra vista e arriva come un gruppo
  a sé. Si aprono solo tante schede quante ne consente **Massimo di schede aperte**; nessuna delle tue
  si chiude per far loro posto, e la riga di stato dice quante ne sono rimaste fuori.
- **Sposta un gruppo** trascinando il suo pulsante, o con `Alt` e i tasti freccia
  mentre il pulsante ha la tastiera.
- **Il menu del pulsante** (fai clic su di esso, o il suo menu contestuale): **Salva il gruppo** salva le
  schede del gruppo come la vista di lavoro con il suo nome (quando una vista di lavoro con quel
  nome, con qualsiasi combinazione di maiuscole e minuscole, mostra già qualcos'altro, chiede prima di
  sostituirla), **Riordina il gruppo** allontana le sue schede
  l'una dall'altra, **Chiudi il gruppo** le chiude (le schede fissate restano), **Separa il gruppo**
  mantiene le schede e toglie il contorno, e **Colore** ▸ sceglie uno di sei
  colori.
- **Le schede si uniscono al loro gruppo.** Una scheda che apri da una scheda in un gruppo — Vai alla
  definizione, chiamanti, riferimenti — si unisce al gruppo di quella scheda. Il menu
  **Scheda** ▸ di una scheda ha **Sposta nel gruppo…** (un gruppo sulla mappa, o uno nuovo a cui
  dai un nome) e **Togli dal gruppo**.
- **Raccogli schede** tiene insieme ogni gruppo, in una riga propria.
- I gruppi, i loro colori e le loro schede tornano dopo un riavvio.

Le viste di lavoro sono conservate per area di lavoro, e il menu elenca solo le viste della
cartella mostrata dalla mappa. Richiedono una cartella locale.

## Percorsi

Un percorso è una visita guidata del codice. È conservato nella cartella
`.editora/map-trails/` del progetto, così il team può farne il commit e tutti ottengono la
stessa visita.

- **Creare un percorso.** Scegli ⋯ → **Percorsi** ▸ **Nuovo percorso…** e dagli un nome.
  Poi apri una scheda sul codice che vuoi mostrare e scegli **Aggiungi questa scheda come
  tappa**, dal menu della scheda o da ⋯ → **Percorsi**. Scrivi una nota per la tappa,
  o lasciala vuota. Una tappa conserva il file della scheda e le sue righe: la dichiarazione di una
  scheda di dichiarazione, altrimenti le righe che hai selezionato, altrimenti le righe in vista.
- **Riprodurlo.** Scegli ⋯ → **Percorsi** ▸ **Riproduci** e il nome del percorso. Una barra in
  cima alla mappa mostra *Tappa 3 di 9* e il titolo della tappa, con **‹ ›** per
  spostarti, o `Ctrl+Right` / `Ctrl+Left` (`⌘` su macOS) dalla mappa, dalla barra
  o da una nota. I comandi della palette *Mappa del progetto: Tappa successiva del percorso*
  (`projectMap.trailNext`), *Tappa precedente del percorso* (`projectMap.trailPrevious`)
  e *Chiudi il percorso* (`projectMap.trailClose`) fanno lo stesso e si possono associare a
  dei tasti.
- **Ogni tappa** apre la sua scheda alle righe della tappa, con la tua nota attaccata accanto;
  una scheda che fissi durante una tappa resta aperta quando la visita va avanti. Se
  chiudi la scheda della tappa, il titolo della barra dice *(scheda chiusa)* e facendoci clic
  la tappa viene mostrata di nuovo.
- **Terminarlo** con la **×** della barra, o con `Escape` sulla mappa o nella barra. La
  visita termina prima che si chiuda qualsiasi scheda, e lascia aperta l'ultima scheda.
- **Modificarlo.** **Modifica** nella barra o in ⋯ → **Percorsi** apre le
  tappe del percorso in una scheda sopra la mappa. **Sposta su** e **Sposta giù** (`Alt+Up` /
  `Alt+Down`), **Rimuovi** (`Delete`), **Rinomina…** e **Nota…** cambiano una tappa;
  **Riproduci da qui** (`Enter`, o un doppio clic) avvia la visita da essa, e
  **Rinomina percorso…** rinomina il percorso. Ogni modifica viene salvata subito, a meno che
  nel frattempo il file non sia cambiato sul disco (per esempio con un pull): allora l'editor mostra il
  percorso com'è ora e non salva nulla.

### File dei percorsi

- Una nuova tappa va nel percorso che hai creato, riprodotto o modificato per ultimo; se non ce n'è ancora uno,
  Editora chiede prima il nome di un nuovo percorso.
- Un file di percorso si può nominare o rinominare a mano.
- Una tappa il cui file non c'è più, o le cui righe sono oltre la fine del suo file, lo dice
  nella riga di stato.
- Un file di percorso che non si può leggere viene elencato con il motivo e lasciato com'è,
  e uno scritto da un Editora più recente, o con più di 200 tappe o con campi che
  Editora non conosce, si riproduce ma non si può modificare.
- I percorsi richiedono una cartella locale.

## Cartelle grandi

- **Un progetto locale.** Una colonna elenca la sua **intera cartella**, fino a 50.000
  voci, così puoi scorrere una cartella di migliaia di file dall'inizio alla fine.
  Le cartelle intere elencano al massimo 60.000 righe in tutto; oltre, una cartella termina
  con **+N altri…**.
- **Un [progetto SSH](/docs/remote).** Una colonna mostra fino a **300 righe** di una
  cartella e termina con una riga **+N altri…** che carica le 300 successive; dopo il
  caricamento, la selezione prosegue dalla prima riga nuova.
- L'intestazione di una colonna indica *mostrate/totali* ogni volta che un filtro o un limite nasconde
  delle righe, e il suo filtro cerca nell'intera cartella, non solo nelle righe già
  caricate.

La mappa nel suo insieme mostra al massimo **1.200 righe**; una cartella lunga ne conta quante
ne sta in una schermata, così non toglie spazio alle altre colonne. La colonna che stai
leggendo mantiene le sue righe quando si aprono altre colonne.

- Quando il limite viene raggiunto la riga di stato lo dice, e una cartella che non
  ci sta resta aperta con una riga **Non caricata** finché non chiudi una colonna; quando
  non c'è un'altra colonna da chiudere, scrivi nel filtro della cartella lunga per trovare
  il resto.
- Una cartella vuota o illeggibile apre una colonna che lo dice (una illeggibile anche
  nella riga di stato).
- Una cartella su un mount lento o bloccato mostra **Non risponde** invece di
  bloccare la mappa; la mappa non la aspetta più.

La mappa rielenca una cartella solo quando è cambiata. Aprire un file dalla
mappa o passare da una finestra di Editora all'altra non rilegge le tue cartelle, e
tornare da un altro programma controlla solo quali sono cambiate. In un progetto SSH
l'elenco di una cartella viene riutilizzato per 30 secondi.

I file sono ordinati in ordine naturale (`note-2` prima di `note-10`) qui e nell'albero del
progetto. Una cartella i cui nomi sono tutti hash (un corpus di fuzzing, una cache, un archivio di
oggetti) viene ordinata in semplice ordine di caratteri, così puoi cercare un prefisso di hash.

## Gestione dei file

La mappa lavora su **una riga alla volta**: il suo menu contestuale, `F2` e `Delete` agiscono sul
file o sulla cartella selezionati, con le azioni Nuovo, Rinomina, Elimina e sposta dell'albero.
Rinominare con un nome già usato lo dice, e una rinomina che cambia solo maiuscole e minuscole
funziona sui dischi che non le distinguono. La selezione multipla e il trascinamento per spostare sono
nell'[albero del progetto](/docs/workspace#projects), non nella mappa. Le schede di anteprima e di nota seguono un
file che rinomini o sposti dentro Editora.

## Stampare ed esportare la mappa

**Stampa…** e **PDF…** nel menu delle opzioni, o *Mappa del progetto: Stampa…*
(`projectMap.print`) e *Mappa del progetto: Esporta in PDF…*
(`projectMap.exportPdf`), producono l'**intera mappa**, non solo la parte sullo schermo,
con la direzione, i filtri, i rami aperti e le posizioni delle colonne attuali. Le colonne
sono chiare qualunque sia il tema.

- Le schede di anteprima, di nota e Panoramica aperte, ciò che vi è attaccato e i loro
  connettori vengono stampati dove si trovano sulla mappa, come appaiono sullo schermo;
  le pagine si allargano per includere una scheda oltre le colonne.
- Una mappa più larga che alta va su una pagina orizzontale.
- Una mappa un po' troppo grande per una pagina viene rimpicciolita leggermente, con etichette non
  più piccole di 6 pt; una più grande viene divisa su più pagine, e la
  barra di stato dice quante. Una stampa o un PDF produce al massimo 40 pagine: una mappa
  più grande viene rimpicciolita per starci, e la barra di stato lo dice.
- Una cartella lunga viene prodotta come le sue prime 300 righe e una riga **+N altri**, non
  con ogni file.
- Il PDF è ricercabile: ogni nome al suo interno è testo, così la ricerca, la
  selezione e la copia di un visualizzatore PDF lo raggiungono.

L'Anteprima di stampa e la finestra di salvataggio si aprono sopra la finestra della mappa. Vedi
[Stampa ed esportazione PDF](/docs/print-pdf) per l'anteprima e la finestra di salvataggio.

⋯ → **Esporta** ▸ salva la mappa come immagine:

- **PNG…** salva l'intera mappa, comprese le parti fuori dalla vista, come appare allo
  zoom attuale e al doppio della sua dimensione, con le schede e i loro connettori ma non la barra dello zoom né
  la panoramica. Una mappa molto grande viene salvata più piccola, fino a 8.192 pixel per lato.
- **SVG…** salva l'intera mappa, disposta come la dispongono Stampa e PDF, con ogni
  nome come testo che puoi cercare e copiare. Esclude le schede aperte.

La finestra di salvataggio si apre sopra la finestra della mappa nella cartella del progetto, e la riga
di stato dice dove è finito il file.

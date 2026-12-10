---
title: Cronologia locale
description: "Ogni salvataggio conservato sulla tua macchina, con etichette, confronti con il testo attuale, ripristino di una versione o di un file eliminato, e i suoi limiti."
source: 2168ead55f41
---

Fa parte di [Progetti, finestre e file](/docs/workspace).

La **cronologia locale** scatta istantanee dei tuoi file locali nel tempo, indipendentemente da qualsiasi
controllo versione, così hai una rete di sicurezza anche fuori da Git. Una revisione viene
registrata a ogni salvataggio e salvataggio automatico. Il primo salvataggio di una sessione conserva anche il
testo che il file conteneva prima, elencato come *Prima del primo salvataggio*, così anche la versione da cui
sei partito è nella cronologia; un salvataggio successivo che trova il file modificato
da qualcos'altro conserva quella versione come *Modifica esterna*. Un salvataggio che non cambia
nulla non aggiunge revisioni, e i salvataggi automatici a meno di cinque minuti l'uno dall'altro si fondono
in uno, così una serie di salvataggi non spinge fuori le revisioni precedenti.
I [file cifrati](/docs/encrypted-files) non hanno revisioni: il loro testo resta fuori
dalla cronologia.

Editora conserva anche il testo del file prima che qualcos'altro lo sostituisca o lo rimuova,
e ogni riga dice perché:

| Riga | Quando |
| --- | --- |
| *Modifica esterna* | Prima che una scheda venga ricaricata perché il file è cambiato su disco, e prima che **Decifra in un file…** sostituisca un file esistente |
| *Prima di Ripristina file* | Prima che **File: Ripristina file** o **Riapri con codifica** scartino le modifiche non salvate |
| *Prima di Sostituisci nei file* | Prima che Sostituisci nei file, o **Aggiorna versioni** di Maven, riscriva un file che non è aperto |
| *Prima di un aggiornamento dei link* | Prima che un [aggiornamento dei link Markdown](/docs/markdown) riscriva un file che non è aperto |
| *Prima di una modifica dell’agente IA* | Prima che l'[agente IA](/docs/ai) scriva un file che non è aperto |
| *Prima di una risposta HTTP* | Prima che una riga `>>!` del [client HTTP](/docs/http-client) sostituisca un file |
| *Prima di un ripristino* | Prima che un ripristino dalla vista cartella sovrascriva un file |
| *Eliminato* | Prima che Editora elimini un file: dall'albero del progetto, da una modifica del language server, o dallo scarto dei file non tracciati di Git |
| *Prima di ‹operazione› (senza annullamento)* | Prima di una modifica in blocco in un [file senza annullamento](/docs/undo-history#files-without-undo) |

Anche **Ripristina…** e **Ignora modifiche** di Git sui file tracciati conservano prima il testo attuale,
e vengono rifiutati se quella copia non può essere fatta. **Salva come amministratore**
conserva la versione che sostituisce, come un normale salvataggio.

Una modifica del language server che elimina cartelle copia al massimo 200 dei loro file.
Quando ne eliminerebbe di più, Editora dice quanti se ne vanno senza copia e chiede
prima di procedere.

Le versioni che un salvataggio sostituisce sono conservate di qualsiasi dimensione. Le copie fatte prima di
un'eliminazione o di un ripristino dalla vista cartella contengono file di testo fino a 5 MB: un file binario,
o uno più grande, viene eliminato o sostituito senza copia. Un passaggio che promette una
copia (un'eliminazione, una scrittura dell'agente, uno scarto di Git) procede senza quando
la cronologia locale è disattivata.

La finestra strumenti **Cronologia locale** elenca le revisioni del file attivo, dalla più recente,
sotto intestazioni per giorno. Ogni riga mostra la sua etichetta se ne ha una, l'ora
e il motivo per cui è stata registrata; la dimensione e la data completa sono nel suggerimento. La
riga più recente porta l'indicazione *Attuale* quando è uguale al testo dell'editor e *Più recente*
quando l'editor è andato oltre (modifiche non salvate, un annullamento, o il ripristino di una riga
più vecchia). Quando passi a una scheda senza file, come un diff o un terminale, la
finestra si fa da parte, e ritorna alla scheda successiva che ha un file locale.

| Azione | Comando | Tasto Emacs | Altre mappature |
| --- | --- | --- | --- |
| Mostra o nascondi la cronologia locale | `tool.fileHistory` | `M-g l` | CUA, Sublime Text, VS Code, IntelliJ: Alt+Shift+H (⌃⌘H su macOS) |
| Mostra la cronologia del file corrente (la lascia aperta) | `history.showActiveFile` | (palette) | — |
| Assegna etichetta | `history.putLabel` | (palette) | — |
| Modifiche recenti | `history.recentChanges` | (palette) | — |
| Attiva o disattiva la cronologia locale | `view.toggleLocalHistory` | (palette) | — |

![La finestra strumenti Cronologia locale accanto a un file Java: le revisioni del file dalla più recente sotto intestazioni per giorno, ciascuna con ora e motivo, quella selezionata mostrata come diff affiancato rispetto al testo attuale con Ripristina](/screenshots/features/local-file-history.png "Cronologia locale: ogni salvataggio e salvataggio automatico del file, ciascuno a un diff di distanza.")

**Git ▸ Cronologia locale** contiene la finestra strumenti, **Assegna etichetta…** e **Modifiche
recenti…**, e *Mostra cronologia locale* è nel menu contestuale di una scheda e nell'albero del
progetto. La cronologia locale si
attiva in **Impostazioni → Area di lavoro → Cronologia locale** (*Abilita cronologia locale*). Il log
per file di Git è un comando separato, [Mostra cronologia Git del file](/docs/git#git-log).

Seleziona una revisione per un diff affiancato rispetto al file attuale; il diff
segue le modifiche che fai nell'editor. **Ignora spazi**
(`history.toggleIgnoreWhitespace`) confronta le righe senza la loro spaziatura, ed
**Evidenzia parole** (`history.toggleHighlightWords`) segna le parole cambiate
all'interno delle righe cambiate. **Ripristina** sostituisce il testo del file con quella revisione,
oppure usa le **frecce di applicazione per copiare singoli frammenti** indietro. In entrambi i casi
la modifica entra nella scheda aperta come modifica annullabile e nulla viene scritto su
disco finché non salvi; l'annullamento riporta ciò che il ripristino ha sostituito. Ripristina chiede
prima solo quando la scheda ha modifiche non salvate.

| Tasto | Risultato |
| --- | --- |
| `Enter` | Entra nel diff della revisione selezionata |
| `F2` | Imposta o modifica l'etichetta della revisione |
| `F5` | Ricarica l'elenco (`history.refresh`) |
| Tasto menu o `Shift+F10` | Apre il menu della riga (*Ripristina questa versione*, *Imposta etichetta…*) |
| `Tab` | Lascia il diff per il filtro e l'elenco |
| `Escape` | Cancella un filtro digitato, poi torna all'editor |

Anche le voci del menu della riga sono comandi, per la riga selezionata:
`history.restoreSelected` e `history.labelSelected`.

Riprende altro della Local History di IntelliJ:

- **Istantanee con nome** con *Assegna etichetta* (`history.putLabel`), mostrate in grassetto nell'
  elenco anche quando il contenuto non è cambiato.
- Un **filtro** sull'elenco delle revisioni che cerca le parole mostrate dalle righe
  (etichetta, motivo, ora e giorno), più un selettore **Modifiche recenti**
  (`history.recentChanges`) delle revisioni più recenti del progetto della finestra
  (in una finestra senza progetto, di ogni file). Sceglierne una la apre; per un
  file eliminato apre la vista cartella con quella revisione selezionata.
- Una **vista cartella**: fai clic destro su una cartella nell'albero del progetto e scegli *Mostra
  cronologia locale* per elencare ogni file al suo interno che ha una cronologia, con i **file
  eliminati barrati e contrassegnati**, e un filtro che cerca il nome di un file o
  l'etichetta, il motivo o l'ora di una revisione. F2 (o il menu della riga) imposta l'etichetta di una
  revisione, e Delete su una riga di file elimina la cronologia di quel file dopo aver chiesto.
  Selezionare una revisione ne mostra il diff, e Enter o **Ripristina** la rimette al suo posto,
  ricreando un file eliminato; un file che esiste ancora chiede prima di essere
  sovrascritto, e un file aperto in qualsiasi finestra viene ripristinato nella sua scheda lì.
  La vista resta aperta, mantenendo la tua posizione, mentre ripristini più file, e il
  menu di una riga di file ha *Elimina cronologia…* per quel solo file
  (`localHistory.purgeSelectedFile`). *Cronologia locale: Torna alla cronologia del file*
  (`history.backToFile`) la chiude. Eliminare in Editora un file di testo fino a 5 MB
  ne scatta prima un'istantanea, che tu l'abbia aperto o no, così un'eliminazione
  accidentale è recuperabile.
- La cronologia **segue il file**. Rinominare o spostare un file dall'albero del progetto
  ne conserva le revisioni, e un file creato con **Salva con nome** parte con una copia della
  cronologia dell'originale, da ogni finestra, una volta registrato il suo primo salvataggio
  (l'originale conserva la propria). La copia condivide il contenuto memorizzato, quindi non aggiunge
  nulla alla dimensione del progetto.
- **Eliminare la cronologia per sempre**: *Cronologia locale: Elimina la cronologia del file
  corrente…* (`localHistory.purgeFile`) e *Cronologia locale: Elimina la cronologia del
  progetto…* (`localHistory.purgeProject`) rimuovono le istantanee definitivamente, dai
  registri di ogni finestra, dopo una conferma che indica quante istantanee
  se ne vanno. Quando una copia fatta con Salva con nome condivide alcune istantanee di un file, la domanda
  offre di eliminare anche le istantanee condivise di quelle copie. Se il contenuto non può
  lasciare subito il disco, la barra di stato dice perché: un altro Editora in esecuzione
  condivide la configurazione, un backup dell'indice lo elenca ancora, o l'indice della
  cronologia non è ancora affidabile.

Ripristina convalida la revisione memorizzata e verifica che il file non sia
cambiato mentre veniva caricata. Se uno dei due controlli fallisce, il file attuale e il contenuto
dell'editor restano intatti, e la barra di stato dice quale controllo è fallito. Un
ripristino dalla vista cartella che sovrascrive un file su disco memorizza prima una copia di
ciò che sostituisce (*Prima di un ripristino*).

La cronologia locale di un file è la stessa in ogni finestra, qualunque sia la finestra di progetto che
l'ha registrata, e una finestra strumenti aperta segue i salvataggi, le etichette e le eliminazioni fatte in
un'altra finestra.

Le istantanee sono deduplicate per contenuto e memorizzate compresse con gzip nella tua cartella di
configurazione, sfoltite secondo limiti configurabili (**Impostazioni → Area di lavoro → Cronologia locale**,
o i tre comandi):

| Limite | Comando | Predefinito |
| --- | --- | --- |
| Numero massimo di revisioni per file | `history.setMaxPerFile` | 50 |
| Età massima in giorni; 0 significa nessun limite di età | `history.setMaxAgeDays` | 30 |
| Dimensione massima per progetto, in MB di testo non compresso | `history.setMaxTotalMb` | 50 |

Il limite di dimensione si applica a ogni progetto e conta una sola volta il contenuto condiviso da più
revisioni. Quando un progetto lo supera, un file oltre la sua giusta quota perde
prima le proprie revisioni più vecchie, così un solo file grande non spinge fuori la cronologia
degli altri file, anche quando i soli file grandi superano il limite. Il limite è
morbido: la revisione più recente di un file, le revisioni con etichetta e le copie fatte prima di
un'eliminazione non vengono mai rimosse per la dimensione. Le revisioni con etichetta e le copie fatte prima di
un'eliminazione non contano nemmeno per il numero di revisioni per file, e insieme alla revisione
più recente di un file sopravvivono al limite di età: sono conservate sei volte più a lungo (almeno
180 giorni). Abbassare un limite chiede prima quando eliminerebbe cronologia
esistente, indicando quante istantanee di quanti file se ne andrebbero. È attiva per
impostazione predefinita, solo locale, e disattivata nella modalità UI semplice.

---
title: Attività
description: "La scheda Attività: cosa sta eseguendo Editora e quanto costa — la sua memoria e la sua CPU, i programmi che ha avviato, il lavoro in background e il tempo dei plugin — e come arrestarli, riavviarli o annullarli."
source: f0abc598c7d3
---

**Vista: Attività** (`View: Activity`, nel menu Strumenti accanto a Doctor, e
nella palette dei comandi) apre una scheda che mostra cosa sta eseguendo Editora
in questo momento e quanto costa ciascuna parte. Si apre anche facendo clic
sull'indicatore di attività nella barra di stato.

Usala quando Editora sembra lento, le ventole partono o un language server
sembra bloccato: ti dice se il costo è di Editora stesso, di un language server
che reindicizza, di una build, di un programma nel terminale o di un plugin.
[Doctor](/docs/doctor) risponde a una domanda diversa: se i tuoi strumenti sono
installati e configurati.

La scheda si aggiorna ogni 2 secondi mentre è la scheda che stai guardando.
Quando è chiusa, dietro un'altra scheda, o la sua finestra è ridotta a icona,
non misura nulla.

![La scheda Attività: in alto le schede per CPU, Memoria, Heap, ritardo del thread UI, garbage collection, thread e buffer, le prime tre sopra una linea dei loro ultimi due minuti; i pulsanti Arresta, Riavvia, Annulla task e Copia rapporto; l'elenco mostra Programmi avviati da Editora con Editora stesso e il bash di un terminale, espanso per mostrare il sleep 600 che esegue, ciascuno con la sua icona, PID, CPU, memoria e tempo, con una barra sotto CPU e Memoria; sotto, la finestra strumenti Terminale esegue sleep 600](/screenshots/docs/activity.png "Attività con un terminale aperto: bash conta lo sleep che ha avviato e si espande per mostrarlo.")

## I valori in alto

Ogni valore è una scheda. **CPU**, **Memoria** e **Ritardo del thread UI**
disegnano i loro ultimi due minuti accanto al numero, così una salita o un picco
si vedono a colpo d'occhio; **Heap** mostra una barra di quanto è pieno.

- **CPU**: quanto è impegnato Editora, come percentuale di un core (200 %
  significa l'equivalente di due core).
- **Memoria**: tutta la memoria occupata dal processo di Editora (lo heap, più
  il runtime Java, la pipeline grafica e le librerie native).
- **Heap**: la memoria che il codice Java di Editora sta usando, rispetto al
  massimo che può usare.
- **Ritardo del thread UI**: con quanto ritardo risponde l'interfaccia utente,
  con sotto il ritardo peggiore degli ultimi 10 secondi. Qualche millisecondo è
  normale; un ritardo che si percepisce compare qui come centinaia. **Copia
  rapporto** riporta anche il più lungo da quando la scheda è stata aperta.
- **Garbage collection**: il tempo speso a liberare memoria nell'ultimo minuto.
  Se qui compaiono secondi, di solito lo heap è quasi pieno.
- **Thread** e **Buffer**: il numero di thread e la memoria fuori dallo heap
  (l'indice di ricerca viene letto dal disco in questo modo).

Una scheda diventa ambra quando il suo valore merita un'occhiata e rossa quando è
un problema: un ritardo del thread UI di 100 ms (rossa a mezzo secondo) negli
ultimi 10 secondi, uno heap pieno all'85 % (rossa al 95 %), o un secondo di
garbage collection nell'ultimo minuto (rossa a cinque).

## La tua attenzione questa settimana

Una volta che hai usato l'ADE, una fila di schede sotto i valori conta quanta
della tua attenzione hanno preso le sue sessioni questa settimana, con il numero
della settimana scorsa sotto ciascuna:

- **Ti hanno chiesto**: quante volte una sessione si è fermata per chiederti
  qualcosa: un permesso, una domanda o un piano da approvare.
- **Ti hanno aspettato**: quanto tempo, in totale, le sessioni hanno aspettato
  quelle risposte.
- **Turni fermati** e **Riavvolgimenti**: i turni che hai fermato mentre erano
  in esecuzione, e le volte che hai riavvolto una sessione a un prompt
  precedente.
- **Non verificati**: i turni che hanno modificato il codice senza eseguire poi
  alcun controllo.
- **Sembravano bloccati**: i turni che hanno girato in tondo.

Meno è meglio: lo stesso lavoro chiedendoti meno. I conteggi restano solo su
questo computer, un piccolo file a settimana nella cartella `attention` della
cartella delle impostazioni di Editora, e non viene inviato nulla. I file più
vecchi di 26 settimane vengono rimossi.

## L'elenco

**Programmi avviati da Editora** elenca Editora stesso e ogni programma che
esegue: language server, adattatori di debug, shell del terminale,
configurazioni di esecuzione, build, agenti e monitoraggi dei file. Ogni riga
mostra che tipo di programma è e la sua cartella di progetto, con CPU, memoria e
da quanto tempo è in esecuzione. Un'icona indica che tipo di programma è ogni
riga, e una barra sotto CPU e Memoria mostra quali righe costano di più. Una riga
conta i programmi che a sua volta ha
avviato (jdtls, per esempio, è uno script che avvia Java); espandila per vederli.

**Non tracciati da Editora** compare solo quando Editora ha un processo figlio
che non ha avviato tramite il suo registro dei processi. Questi non vengono
arrestati quando Editora si chiude. Se uno resta elencato, segnalalo con
**Copia rapporto**.

**Su altre macchine** elenca i programmi in esecuzione via SSH, in un container o
in WSL. Non hanno valori di CPU o memoria.

**Lavoro in background** elenca cosa sta facendo in background ogni finestra
(una ricerca, un'installazione, un elenco di task di Gradle) e da quanto tempo è
in corso.

**Plugin** elenca ogni plugin in esecuzione con il numero delle sue chiamate che
Editora ha misurato, la più lenta, il tempo totale ed eventuali errori. I plugin
condividono la memoria di Editora, quindi si può mostrare solo il loro tempo, non
la loro memoria. La misurazione inizia quando apri la scheda per la prima volta.

## Agire su una riga

Seleziona una riga, poi usa i pulsanti sopra l'elenco, il suo menu del clic
destro o la palette dei comandi:

| Azione | Comando | Si applica a |
| --- | --- | --- |
| **Arresta** | `activity.stopSelected` | Un programma avviato da Editora, con i programmi che ha avviato. Terminali, esecuzioni, build e agenti chiedono prima conferma, perché arrestarli può far perdere lavoro. |
| **Riavvia** | `activity.restartSelected` | Un language server. |
| **Annulla task** | `activity.cancelSelected` | Lavoro in background che si può annullare. |
| **Copia riga di comando** | `activity.copyCommandLine` | Qualsiasi processo. |
| **Copia rapporto** | `activity.copyReport` | L'intera scheda, come testo per una segnalazione di errore. |

![La domanda di arresto sopra la scheda Attività, con bash selezionato: Arrestare «bash» e i programmi che ha avviato? Tutto ciò che non ha salvato va perso. Annulla e un pulsante rosso Arresta](/screenshots/docs/activity-stop.png "Arresta su un terminale chiede prima conferma; Annulla lo lascia in esecuzione.")

---
title: GitLab (alfa)
description: "Merge request, issue e pipeline tramite la tua CLI glab: rivedi, estrai, crea, approva, commenta e leggi i job falliti."
source: 228a9646f752
---

> **Alfa.** L'integrazione GitLab è nuova e ha ancora delle asperità. È **disattivata per
> impostazione predefinita**: attivala in **Impostazioni → Controllo versione → GitLab** (segnata
> *Alfa*) o con **GitLab: Attiva/disattiva** (`view.toggleGitlab`).

Editora comunica con GitLab tramite la [CLI `glab`](https://gitlab.com/gitlab-org/cli)
che hai già installato e con cui hai già effettuato l'accesso. **Editora non gestisce mai un token.**
Invoca `glab`, come l'[integrazione GitHub](/docs/github) fa con `gh`, quindi
funzionano sia gitlab.com sia le istanze GitLab self-managed, senza alcuna configurazione
degli host propria.

Funziona come l'integrazione GitHub, con le parole di GitLab: una **merge request**
dove GitHub ha una pull request, una **pipeline** dove GitHub ha un'esecuzione di workflow,
e i **job** della pipeline della head dove GitHub ha i controlli. Tutto ciò che segue e che
non è descritto qui funziona come dice la [pagina GitHub](/docs/github).

Una volta attivata, resta invisibile finché tutte queste condizioni non sono vere:

1. Il [supporto Git](/docs/git) è attivo.
2. `glab` è nel tuo `PATH` (oppure la sua posizione è impostata in **Comando / percorso di glab** nella
   pagina delle Impostazioni, o con **GitLab: Imposta il comando glab…**, `gitlab.setCommand`).
3. `glab` ha effettuato l'accesso (`glab auth status`).
4. Uno dei remoti del repository punta a un host GitLab: un host con `gitlab`
   nel nome, o qualsiasi host su cui `glab` ha un account.
5. Il repository ha una merge request aperta, una issue aperta o una pipeline.

Se una di queste condizioni non è soddisfatta, la finestra strumenti GitLab e l'indicatore nella barra di stato non
compaiono, e ogni comando riferisce il motivo.

## Accesso

L'autenticazione avviene fuori dall'editor. Esegui:

```bash
glab auth login
```

Per un'istanza self-managed, aggiungi `--hostname gitlab.example.com`. Poi esegui
**GitLab: Aggiorna** (`gitlab.refresh`), o usa semplicemente un qualsiasi comando GitLab: un
comando che trova `glab` mancante o senza accesso ricontrolla.

## La finestra strumenti GitLab

**Finestra strumenti: GitLab** (`tool.gitlab`) apre una finestra come quella di GitHub, con
quattro sezioni:

- **Merge request**: un doppio clic (o **Rivedi diff**) apre la merge request in
  una scheda di revisione; **Effettua checkout** esegue `glab mr checkout`.
- **Issue**: si aprono nel browser.
- **Esecuzioni** (le pipeline): **Mostra log degli errori** stampa il log dei job falliti della pipeline
  (non quelli a cui è permesso fallire) nella scheda CI della console Output; **Riesegui i job
  falliti** riprova i suoi job falliti e annullati; **Riesegui** avvia una nuova
  pipeline sullo stesso ramo o tag; **Annulla esecuzione** chiede prima. Una pipeline
  in attesa di un job manuale viene mostrata come in attesa; si avvia su GitLab.
- **Lista delle attività**: le tue attività GitLab (to-do) per questo progetto; vedi
  [La lista delle attività](#the-to-do-list).

Il filtro dello stato, **Miei** (le merge request e le issue che hai aperto tu), la
casella di filtro, la sua ricerca su GitLab e **carica altri** funzionano come su GitHub.

## La lista delle attività

La sezione **Lista delle attività** (**GitLab: Mostra la lista delle attività**,
`gitlab.showNotifications`, anche in Git ▸ GitLab) è la controparte GitLab delle
notifiche di GitHub. Elenca le tue attività solo per questo progetto
(`glab api todos?project_id=:id`), dalla più recente; quelle degli altri progetti restano
su GitLab. Ogni riga mostra un punto finché l'attività è in sospeso, il suo argomento
(merge request, issue, commit, epic, design, avviso, …), il suo titolo, il motivo per cui è stata
creata (revisione richiesta, assegnata, menzione, rivolta a te, pipeline fallita,
approvazione richiesta, non unibile, aggiunta da te, …) e quanto tempo fa è
cambiata. Il selettore dello stato alterna tra **In sospeso** e **Tutti**, che elenca anche
quelle già fatte.

Un doppio clic o `Enter` apre l'attività: una merge request apre la sua scheda di revisione, come
fa la sua riga in Merge request, e tutto il resto si apre su GitLab nel tuo
browser. Aprire un'attività in sospeso la segna come fatta su GitLab. Il menu della riga offre
**Segna come fatta**, apertura su GitLab e copia dell'URL.

- **GitLab: Segna come fatta l’attività selezionata** (`gitlab.markNotificationRead`)
  segna come fatta l'attività selezionata senza aprirla.
- **GitLab: Segna come fatte tutte le attività di questo progetto**
  (`gitlab.markAllNotificationsRead`) segna come fatte le attività in sospeso di questo progetto,
  una alla volta, poi le elenca di nuovo. Il "segna tutto come fatto" di GitLab stesso
  segnerebbe come fatte anche le attività di tutti gli altri progetti, quindi non viene usato. Un'attività che
  arriva mentre l'operazione è in corso resta in sospeso.

La lista delle attività richiede un token `glab` con l'ambito `api`. Quando GitLab rifiuta
il token per il suo ambito, la sezione lo dice; accedi di nuovo con `glab auth login`
usando un token di quel tipo. Qualsiasi altro rifiuto (un progetto che non puoi vedere, un
account bloccato) viene mostrato come lo dà GitLab. Editora non interroga periodicamente le attività e non mostra un badge per esse.

## Job e artefatti di una pipeline

Il menu della riga di una pipeline ha anche **Mostra job…** e **Scarica artefatti…**, per
qualsiasi pipeline, qualunque sia il suo stato. Sono nella palette come **GitLab: Mostra i job
della pipeline selezionata** (`gitlab.showRunJobs`) e **GitLab: Scarica gli artefatti della
pipeline selezionata** (`gitlab.downloadRunArtifacts`).

**Mostra job…** elenca i job della pipeline, ciascuno con il suo stage, il suo stato e quanto
è durato (oppure *in corso*, *non avviato*). Scegline uno per vedere il suo **log completo** nella
scheda CI, così com'è in quel momento, con gli stessi frame dello stack cliccabili e la stessa
coda di 3.000 righe di un log degli errori. È il modo per entrare in un job riuscito, o in un job di
una pipeline ancora in corso. Un job ritentato viene mostrato una sola volta, come il suo ultimo tentativo.

**Scarica artefatti…** elenca i job della pipeline che hanno conservato un archivio di artefatti,
ciascuno indicato con il nome del suo job e mostrato con la dimensione dell'archivio. Scegline uno e una
cartella: Editora scarica l'archivio di quel job
(`glab api projects/:fullpath/jobs/<id>/artifacts`) e lo estrae lì, in una cartella con
il nome del job, e la barra di stato dice dove. L'archivio viene scaricato tramite l'id del
job, quindi è sempre il job di questa pipeline, non l'ultimo con quel nome sul
ramo. Un archivio con una voce che finirebbe fuori da quella cartella (un
percorso `../`, un percorso assoluto o un percorso attraverso un collegamento simbolico) viene rifiutato
per intero, e non viene estratto nulla. Un archivio oltre la sua data di scadenza è elencato come
*scaduto* e non viene scaricato, perché GitLab non ha più i suoi file.

## Rivedere una merge request

La scheda di revisione mostra la descrizione e i file modificati della merge request, letti
dall'API di GitLab. **Invia revisione…** offre **Commenta** e **Approva** (GitLab
non ha una revisione "richiedi modifiche" che un client API possa inviare). Una revisione dalla scheda
è legata al commit head che ha caricato: i commenti sulle righe che hai scritto come bozze nei diff
dei suoi file vengono inviati come discussioni del diff su quelle righe, poi il commento, poi
l'approvazione, che GitLab rifiuta se nel frattempo sono stati inviati nuovi commit. Quando la
head si è spostata prima che tu invii, non viene inviato nulla e la riga di stato dice di
aggiornare.

Le discussioni del diff già presenti sulla merge request sono segnate sulle loro righe, con
**Rispondi** e **Risolvi** / **Riapri**. Una discussione collocata su una head precedente viene
elencata come obsoleta, con la sua riga originale.

GitLab non conserva un segno "visto" per utente che `glab` possa leggere, quindi la scheda di revisione
non ha caselle **Visto** né il link **Modifiche dalla tua ultima revisione**.

## Stato della pipeline nella barra di stato

Su un ramo con una merge request aperta, la barra di stato mostra i job della pipeline
della sua head, riassunti come su GitHub (✓, ✗ o ○ con i conteggi), e li interroga periodicamente
finché uno è in attesa. Le merge request sono scritte come le scrive GitLab
(`!12`), qui e ovunque in Editora. Fai clic sull'indicatore (o esegui **GitLab: Mostra i controlli della merge request**,
`gitlab.showChecks`) per l'elenco dei job, con un link a ciascuno e il log di uno
fallito.

## Creare una merge request

**GitLab: Crea merge request…** (`gitlab.createPr`) apre lo stesso modulo di
GitHub, compilato a partire dai commit del ramo e dal modello predefinito del progetto
(`.gitlab/merge_request_templates/Default.md`). Il ramo di destinazione, la bozza,
i revisori, gli assegnatari e le etichette vanno a `glab mr create`; la descrizione va sul
suo standard input.

## Aprire su GitLab

**GitLab: Apri file su GitLab** (`gitlab.openOnGitLab`) apre il file attivo alla
riga del cursore sul ramo corrente.

## Limiti noti dell'alfa

- I testi in lingue diverse dall'inglese sono stati adattati da quelli di GitHub e richiedono la revisione
  di un madrelingua.
- Una merge request in un progetto la cui istanza è raggiunta su una porta non predefinita
  viene rivista tramite il remoto che sceglie `glab`, non tramite l'indirizzo
  della merge request stessa.
- Un'istanza GitLab installata sotto un sottopercorso (`example.com/gitlab/…`) non è ancora
  supportata per le revisioni.

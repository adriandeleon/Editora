---
title: Sincronizzazione impostazioni
description: "Mantieni snippet, abbreviazioni, modelli, il dizionario personale e le scorciatoie uguali su ogni computer, tramite un repository Git privato che possiedi."
source: 10f8ed2b8623
---

La sincronizzazione delle impostazioni mantiene uguali cinque tipi di dati personali su ogni computer su cui
usi Editora. I dati viaggiano attraverso un **repository Git che possiedi**; non c'è
nessun account Editora e nessun server Editora. È **disattivata per impostazione predefinita**.

## Cosa viene sincronizzato

| Dati | File nella [cartella di configurazione](/docs/configuration) |
| --- | --- |
| Snippet | `snippets/<language>.json` |
| Abbreviazioni | `abbreviations.json` |
| Modelli | `templates/<id>.json` |
| Dizionario personale | `dictionary.txt` |
| Scorciatoie | parte di `settings.json`; `keybindings.json` nel repository |

Ognuno dei cinque ha un proprio interruttore sotto **Cosa sincronizzare**, così puoi escluderne
uno.

Nient'altro viene sincronizzato. Le altre preferenze in `settings.json` (compresa
la mappatura dei tasti che usi), le macro, i temi, i plugin e lo stato della sessione restano sul
computer su cui sono stati creati. Anche la scheda **Cosa sincronizzare** lo dice.

### Scorciatoie

**Scorciatoie** sincronizza le scorciatoie che hai cambiato nella
[pagina Mappature tasti](/docs/keymaps#rebinding-commands): ogni riassegnazione, ogni scorciatoia
che hai rimosso e ogni ripristino. Copre le modifiche fatte in **ogni
mappatura**: Editora tiene un insieme per mappatura valido per tutti i sistemi, quindi una combinazione che
cambi su un Mac viene cambiata anche su Linux e Windows (Ctrl su uno è Cmd sull'altro
nelle mappature che hanno una forma per macOS). Un `keybindings.json` di questa versione
non viene letto da un Editora più vecchio.

Quale mappatura usa un computer è una sua scelta e non viene sincronizzata. Un computer
che usa un'altra mappatura conserva, per esempio, le tue modifiche alla mappatura Emacs, e le usa
quando passi a Emacs.

Una scorciatoia per una macro, uno strumento esterno o una configurazione di esecuzione viene sincronizzata
come tutte le altre, ma la macro, lo strumento o la configurazione di esecuzione stessa no. Su un
computer che non li ha, la scorciatoia non fa nulla.

## Configurarla

Ti servono `git` installato e un repository Git vuoto oppure già
usato per la sincronizzazione da un altro dei tuoi computer. Usa un repository **privato**:
snippet e modelli possono contenere testo privato.

1. Apri **Impostazioni → Sincronizzazione**, o esegui **Sincronizzazione impostazioni: Configura…** (`sync.setup`).
2. Incolla l'URL del repository in **Repository**, per esempio
   `git@github.com:you/editora-sync.git`, e controlla il **Ramo**.
   Quando la [CLI di GitHub](/docs/github) è installata e ha effettuato l'accesso, **Crea su
   GitHub…** chiede un nome, crea un repository privato e compila
   l'URL.
3. Fai clic su **Connetti**.

![La pagina Sincronizzazione della finestra Impostazioni: un campo URL Repository, un campo Ramo con un pulsante Connetti, una riga Stato che indica Non connesso con i pulsanti Sincronizza ora e Apri cartella di sincronizzazione, e i primi interruttori di Cosa sincronizzare per snippet, abbreviazioni, modelli e dizionario personale](/screenshots/docs/settings-sync.png "Impostazioni → Sincronizzazione prima della connessione.")

Il campo **Repository** non accetta un URL che contiene una password o un token
(`https://me:TOKEN@host/…`, o un token usato come nome utente): il campo diventa
rosso, dice perché, e non viene salvato nulla. Un URL del genere resterebbe in chiaro nelle tue
impostazioni. Accedi invece tramite un credential helper di Git (per GitHub,
`gh auth setup-git`), oppure usa un URL SSH. Un nome di **Ramo** che Git
rifiuterebbe, come `a..b`, fa diventare rosso quel campo allo stesso modo e non viene salvato.

Connetti esamina il repository prima che cambi qualcosa. Se contiene già
dati, una finestra di dialogo indica quante voci arriverebbero su questo computer, quante
ne invierebbe questo computer e quante differiscono su entrambi. La connessione non rimuove nulla
da nessuna delle due parti. Mentre esamina, **Annulla** smette di attendere; non
cambia nulla da nessuna delle due parti.

Se Connetti non può procedere (il repository o il ramo mancano, il repository
non è raggiungibile, o GitHub segnala un errore), la riga **Stato** dice perché. Il
motivo resta lì finché non modifichi il repository, riprovi o ti disconnetti.

Ripeti gli stessi passi su ciascuno degli altri computer, con lo stesso URL.
**Disconnetti** interrompe la sincronizzazione su questo computer e lascia il repository e
i tuoi file locali come sono.

## Quando sincronizza

Con **Sincronizza automaticamente** attivo, Editora sincronizza:

- pochi secondi dopo l'avvio,
- circa mezzo minuto dopo che cambi uno snippet, un'abbreviazione, un modello,
  il dizionario o una scorciatoia (una riassegnazione, un ripristino o un cambio di mappatura), e
- all'intervallo impostato nella pagina (15 minuti per impostazione predefinita), mentre una finestra di Editora
  ha il focus.

**Sincronizzazione impostazioni: Sincronizza ora** (`sync.now`) e il pulsante **Sincronizza ora** ne eseguono una su
richiesta. Un file che modifichi a mano nella cartella di configurazione viene raccolto dalla successiva
sincronizzazione programmata.

Mentre una sincronizzazione è in corso, **Annulla** nella pagina Sincronizzazione la interrompe, fino al momento in cui
inizia a scrivere i file uniti su questo computer. Una sincronizzazione annullata non cambia
nulla qui, e la successiva riparte da capo. Una volta che i file sono in
scrittura è troppo tardi: la pagina lo dice e la sincronizzazione termina.

La riga **Stato** inizia con un'etichetta:

- verde **Connesso**, con quando ha sincronizzato l'ultima volta (*sincronizzato 5 min fa*, o *non
  ancora sincronizzato*);
- ambra **Non connesso**: la sincronizzazione non è configurata o è disattivata, un altro
  Editora sulla stessa cartella di configurazione si occupa della sincronizzazione, oppure il repository non
  era raggiungibile e la sincronizzazione successiva riprova da sola;
- rosso **La sincronizzazione non riesce**: serve il tuo intervento, per esempio perché l'accesso è stato
  rifiutato, il repository non c'è, manca `git`, o una rimozione estesa
  attende **Sincronizza comunque**.

Mentre una sincronizzazione è in corso, l'etichetta aggiunge *sincronizzazione in corso…*. La riga sotto indica il
motivo per cui una sincronizzazione non è riuscita, o cosa ha fatto l'ultima, per esempio «3 ricevute,
1 inviate». Le modifiche in arrivo vengono applicate a ogni finestra aperta senza
riavvio.

## Come si uniscono le modifiche

Le modifiche si uniscono **voce per voce**, non file per file: uno snippet, un'abbreviazione,
una parola del dizionario, una scorciatoia. Due computer che hanno aggiunto ciascuno uno
snippet allo stesso linguaggio finiscono entrambi con entrambi, e due computer che hanno
riassegnato ciascuno un comando diverso mantengono entrambi entrambe le riassegnazioni. Un modello viene unito come
file intero.

Quando la **stessa voce** è stata cambiata su due computer, il computer che sincronizza
mantiene la propria versione. L'altra versione non va persa: resta nella
cronologia Git del repository. La riga di stato nomina le voci a cui è successo.

Un file che non si riesce a leggere da una delle due parti, o che è stato scritto da un
Editora più recente, viene lasciato stare da entrambe le parti e nominato nella riga di stato.

Una sincronizzazione che rimuoverebbe più della metà di una categoria che contiene dieci o più
voci si ferma e chiede prima: la pagina Sincronizzazione mostra **Sincronizza comunque**. Questo impedisce
che un file danneggiato su un computer svuoti gli altri.

## Backup

Prima che una sincronizzazione sostituisca o elimini un file nella tua cartella di configurazione, copia quel
file in `sync/backups/<timestamp>/` nella cartella di configurazione. Le scorciatoie che sostituisce
vengono salvate lì come `keybindings.json`. Vengono conservati gli ultimi dieci
insiemi. **Apri cartella di sincronizzazione** nella pagina Sincronizzazione apre la cartella.

## Credenziali ed errori

Editora accede al repository con **le tue credenziali Git o la tua chiave
SSH**, le stesse che `git` usa in un terminale, e non ne memorizza di proprie.

Quando l'URL del repository salvato contiene una password o un token, per esempio uno
scritto a mano in `settings.json`, la pagina Sincronizzazione mostra un avviso sopra il
repository con due pulsanti. **Rimuovi dall’URL** salva l'URL senza il
segreto; la sincronizzazione successiva accede con il tuo credential helper o la tua chiave SSH, quindi configurane
uno prima. **Tieni per ora** nasconde l'avviso finché Editora non si riavvia.
**Esporta configurazione…** esclude sempre un segreto del genere dall'archivio.

Con più di un account nella [CLI di GitHub](/docs/github) (un account personale e uno
di lavoro, alternati con `gh auth switch`), la sincronizzazione non dipende da quale
sia attivo. Scopre quale dei tuoi account `gh` può leggere il
repository, ricorda il nome di quell'account su questo computer e da allora accede
con esso; la riga **Stato** in Impostazioni → Sincronizzazione nomina l'account. Questo
vale per un repository `https://` su un host in cui `gh` ha effettuato l'accesso. Un URL SSH
o un altro credential helper accede nel modo in cui lo fa il tuo `git`. In ogni caso Git
chiede il token a `gh`, ed Editora non lo vede né lo memorizza mai.

Una configurazione Git che riscrive l'URL del repository (una regola insteadOf, per
esempio una che trasforma gli URL HTTPS di GitHub in URL SSH) non influisce sulla sincronizzazione:
il repository viene riconosciuto dall'URL che hai inserito.

Una sincronizzazione automatica non chiede mai una password o una passphrase e non apre mai una
finestra di dialogo. Se non riesce, il motivo compare una volta nella barra di stato e un
segmento **Sinc. ⚠** resta lì finché una sincronizzazione non riesce; facendoci clic si apre
Impostazioni → Sincronizzazione. Una sincronizzazione che avvii tu con Sincronizza ora può usare il tuo credential
helper di Git.

Se una sincronizzazione non riesce a raggiungere il repository, non cambia nulla in locale e la successiva
sincronizzazione riprova. Una sincronizzazione interrotta a metà viene ripetuta per intero dalla
successiva.

Quando due processi di Editora condividono una cartella di configurazione (vedi
[`--new-instance`](/docs/cli#one-editor-not-two)), sincronizza solo il primo.

## Comandi

| Azione | Comando | Tasto predefinito |
| --- | --- | --- |
| Apri Impostazioni sulla pagina Sincronizzazione | `sync.setup` | (palette) |
| Sincronizza una volta | `sync.now` | (palette) |
| Attiva o disattiva la sincronizzazione automatica | `sync.toggleAuto` | (palette) |

## Vedi anche

- [Snippet e modelli](/docs/snippets-templates) e
  [Configurazione](/docs/configuration) descrivono i file che vengono sincronizzati.
- [Mappe dei tasti e scorciatoie](/docs/keymaps) descrive come riassegnare un comando.
- **Esporta configurazione…** crea un archivio una tantum dell'intera cartella
  di configurazione; vedi [Esportazione e ripristino](/docs/configuration#export-and-reset).

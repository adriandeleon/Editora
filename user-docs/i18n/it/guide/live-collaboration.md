---
title: Live Collab
description: "Modifica lo stesso progetto con altre persone in tempo reale, ciascuna nel proprio Editora, con i loro cursori, i loro nomi e le funzioni del linguaggio — senza account e senza un nostro server."
source: f4feeb5c2ce2
---

Live Collab permette a più persone di modificare gli stessi file nello stesso momento, ciascuna
nella propria copia di Editora sul proprio computer. Ognuno vede i cursori e le selezioni
degli altri nel loro colore, con il loro nome, e ciò che hanno appena scritto
resta tinto per un momento.

Una persona **ospita**: il suo progetto e i suoi file sono quelli che vengono modificati,
salvati sul suo disco. Gli altri **partecipano** con un link di invito e una chiave SSH.
Non c'è un account Editora né un server Editora: gli ospiti si collegano direttamente
all'host, o attraverso un host SSH a cui potete accedere tutti, e la connessione
è cifrata end-to-end.

| Azione | Comando |
| --- | --- |
| Condividere il progetto di questa finestra | `collab.shareProject` |
| Condividere il progetto tramite un host SSH | `collab.shareProjectSsh` |
| Condividere solo il file attivo | `collab.share` |
| Copiare un nuovo invito | `collab.copyInvite` |
| Partecipare | `collab.join` |
| Interrompere la condivisione, o uscire | `collab.stop` |
| La finestra strumenti Live Collab | `tool.collaboration` |

## Ospitare

Apri il progetto ed esegui **Live Collab: Condividi progetto**. Editora inizia
ad ascoltare e copia un link di invito negli appunti; invialo a un ospite.
Ogni link vale per una persona, una volta, per dieci minuti: **Copia invito**
ne crea un altro.

Quando arriva un ospite, Editora ti chiede se farlo entrare: per
**modificare**, per **guardare** soltanto, o per niente. Mostra il nome
che ha indicato e l'impronta della sua chiave SSH, e può ricordare la chiave così la stessa
persona entra la volta successiva senza che ti venga chiesto. Un ospite aspetta la tua
risposta per tre minuti; dopo, la domanda si chiude, e rispondere in ritardo non fa entrare nessuno. Un
nome con interruzioni di riga o altri caratteri di controllo viene ripulito, e uno con il
`·` del nome di un agente IA lo perde, così nessun ospite può farsi passare per l'agente di qualcuno.

Gli ospiti raggiungono il tuo computer all'indirizzo indicato nell'invito: sulla stessa
rete, tramite una VPN o Tailscale, o attraverso un host SSH (sotto). Editora sceglie
l'indirizzo locale della rete attraverso cui il tuo computer raggiunge internet,
scartando i bridge dei container e delle macchine virtuali (`docker0`, `virbr0`,
`vboxnet0`…); Impostazioni → Live Collab ne imposta un altro, e la porta.

### Cosa possono vedere gli ospiti

Gli ospiti sfogliano le cartelle del tuo progetto nella finestra strumenti Live Collab e aprono
i file da lì. Non vedono mai:

- ciò che Git ignora (i tuoi file `.gitignore`, anche quelli annidati, e
  `node_modules`),
- `.git`, i file `.env` e `.env.*`, le cartelle `.ssh` e `.gnupg`,
- chiavi, credenziali e file cifrati,
- i collegamenti, né nulla fuori dal progetto, in qualsiasi grafia (un'altra combinazione di maiuscole e
  minuscole su macOS e Windows raggiunge lo stesso file, e viene controllata come il file
  sul disco).

Un file aperto da un ospite si apre dalla tua parte come scheda in background, che si richiude
quando nessun ospite ha più il file aperto (o smetti di condividere), a meno che tu non lo abbia
guardato o non abbia modifiche non salvate. Un ospite può avere fino a 64 file aperti
contemporaneamente. Il salvataggio spetta a te:
**Salva** sulla scheda di un ospite ti chiede di salvare, con le tue impostazioni (codifica, fine
riga, formattazione al salvataggio), e la scheda dell'ospite mostra quando la tua copia ha modifiche
non salvate. Chiudere la scheda di un file dalla tua parte termina le copie di quel file degli ospiti.

Un ospite non può salvare un file che esegue codice sul tuo computer quando viene salvato:
script di build e wrapper (`build.gradle`, `settings.gradle`, `pom.xml`,
`package.json`, `Cargo.toml`, `build.rs`, `Makefile`, `*.sbt`…) e i file in
`.editora/`, `.vscode/` e `.mvn/`. Chi modifica può comunque cambiarli; le modifiche
restano nella tua copia non salvata, la barra di stato ti dice chi l'ha chiesto, e tu le controlli
e salvi personalmente.

### Tramite un host SSH

Quando i tuoi ospiti non possono raggiungere il tuo computer, esegui **Live Collab: Condividi progetto
tramite host SSH…** e indica un host SSH a cui tu e loro potete accedere:
`host`, `user@host:port`, o un `Host` del tuo `~/.ssh/config`. Editora vi accede
come fa per i [file remoti](/docs/remote) e inoltra una porta su quell'host alla
tua sessione; l'invito nomina l'host. Ogni ospite vi accede con il proprio
account.

Su quella macchina non viene installato nulla e nessuna porta viene aperta verso la rete. L'host
SSH vede solo traffico cifrato, e non può spacciarsi per te: l'invito
fissa il certificato della tua sessione. Deve consentire l'inoltro TCP, come fa OpenSSH
per impostazione predefinita. Se la tua connessione SSH cade, Editora accede di nuovo e mantiene
la stessa porta, così gli inviti che hai già inviato funzionano ancora.

## Partecipare

Copia il link di invito, esegui **Live Collab: Partecipa**, e controlla il link, il tuo
nome e la chiave SSH che dimostra chi sei (dal tuo agente SSH o da `~/.ssh`).
Quando l'host ti fa entrare, la finestra strumenti Live Collab mostra i file del progetto;
aprili da lì (`Enter`, un doppio clic, o clic destro ▸ Apri).

Le tue schede sono copie: i file restano sul computer dell'host. Completamento, hover,
vai alla definizione, riferimenti, struttura, compressione, evidenziazione semantica, inlay
hint e problemi vengono tutti dal language server **dell'host**, come se il
progetto fosse tuo. Ciò che cambierebbe file che l'host non ti ha mostrato —
rinomina, correzioni rapide, formattazione — non viene offerto agli ospiti. Vai alla definizione
dentro una libreria apre il suo sorgente in sola lettura: solo un file sorgente in una
cartella di dipendenze o di toolchain (`node_modules`, `~/.m2`, `~/.gradle`,
`~/.cargo`, `site-packages`…), mai un file che la tua condivisione nasconde né un file di credenziali
come `gradle.properties` o `settings.xml`.

Se la tua connessione cade, Editora si riconnette per due minuti e riprende
ogni file che avevi aperto, senza perdere nulla.

## Chi è dove

La finestra strumenti Live Collab elenca tutti quelli che sono nella sessione, il file in cui si trova
ciascuno, e il suo ruolo. Le schede condivise, e i file nell'albero di un progetto a cui partecipi, portano
un punto nel colore di ogni persona presente.

- **Segui** apre il file in cui si trova qualcuno e tiene in vista il suo cursore. Scrivere
  o fare clic nell'editor interrompe il seguire.
- **Rimuovi** (solo l'host) disconnette un ospite, che non può riconnettersi senza un
  nuovo invito; Editora chiede prima. Un ospite la cui connessione è caduta viene
  elencato come **in riconnessione**, e anch'esso può essere rimosso.
- **Interrompi condivisione** termina la sessione per tutti; **Esci** la termina per te.

## Agenti IA

Un agente IA che lavora tramite il tuo Editora — Claude Code o un altro client del
[server MCP di Editora](/docs/mcp), o la finestra strumenti Agente IA — partecipa alla
sessione come partecipante a sé. Quando modifica un file condiviso, tutti vedono
il suo testo tinto nel suo colore, il suo cursore con il suo nome, come
**Claude Code · Hana**, e una riga per esso nella finestra strumenti Live Collab che
dice di chi è l'agente. Puoi seguirlo come chiunque altro.

Un agente prende sempre il nome della persona tramite il cui Editora lavora, quindi
non può farsi passare per qualcun altro. Lascia la sessione quando la lascia quella persona, e
non ha un proprio pulsante Rimuovi: rimuovere la persona rimuove i suoi agenti.
L'agente di un ospite può modificare solo se l'ospite può modificare, non se guarda soltanto.

## Impostazioni

Impostazioni → Live Collab:

- **Il tuo nome**: ciò che vedono gli altri. Vuoto usa il tuo nome di autore.
- **Chiave SSH per unirti**: la chiave che Live Collab: Partecipa sceglie per prima.
- **Porta** e **Ascolta su**: dove ascolta la tua sessione quando ospiti (`0`:
  qualsiasi porta libera; vuoto: tutte le interfacce di rete).
- **Indirizzo negli inviti**: l'indirizzo che gli ospiti usano per raggiungerti, quando non è
  il tuo primo indirizzo locale (un indirizzo VPN o Tailscale, per esempio).
- **Etichette del nome** e **Testo nuovo degli altri**: per quanto tempo un nome resta sopra il
  cursore di qualcuno dopo che si è spostato, e per quanto tempo ciò che ha scritto resta tinto.

## Limiti

- La sessione termina quando l'host esce; non è possibile passare a qualcun altro il ruolo di host.
- Si può condividere solo un progetto sul computer dell'host, non uno aperto tramite
  SFTP.
- Un file il cui testo supera i 16 MB non viene condiviso. Un file condiviso che
  cresce oltre ciò che un messaggio può trasportare (32 MB, per esempio per un enorme incolla dalla
  parte dell'host) termina le copie di quel file degli ospiti.
- Gli ospiti non possono avviare build, test, sessioni di debug o terminali dell'host.
- Far entrare qualcuno per **modificare** significa affidargli codice che viene eseguito sulla tua
  macchina, come faresti con qualcuno che può fare push sul tuo repository: può
  cambiare qualsiasi file sorgente condiviso, e ciò che cambia viene eseguito quando fai build, test
  o esegui il progetto. I file delle impostazioni di build ed esecuzione richiedono il tuo salvataggio (sopra), ma controlla
  cosa ha cambiato chi modifica prima di eseguire qualsiasi cosa. Fai entrare per guardare le persone di cui non
  ti fidi fino a quel punto.

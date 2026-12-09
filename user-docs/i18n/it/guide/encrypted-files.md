---
title: File cifrati
description: "Apri, modifica e salva i file .gpg, .pgp e .asc cifrati con GnuPG come il testo che contengono, scegli chi può leggerli, e firma e verifica il testo, con il tuo gpg."
source: 3922f7f8a88d
---

Editora apre i file cifrati con [GnuPG](https://gnupg.org/) come il testo
che contengono e li salva di nuovo cifrati. Apri `notes.md.gpg` e modifichi un
file Markdown, con evidenziazione e anteprima Markdown; premi Salva e il file
su disco viene cifrato per le stesse persone, nello stesso formato, di prima. Il
testo in chiaro non viene mai scritto su disco, ed Editora lo tiene lontano dai posti in cui
altrimenti copierebbe il testo di un file aperto.

Editora usa il `gpg` che hai installato, su questa macchina, con il tuo
portachiavi, le tue impostazioni di fiducia, le tue smartcard e la tua cache delle passphrase. Non ti chiede mai di
esportare una chiave. Se GnuPG non è ancora installato, vedi
[Installare GnuPG](#install-gnupg).

## Aprire un file cifrato

Un file il cui nome termina con `.gpg`, `.pgp` o `.asc` e il cui contenuto è un
messaggio OpenPGP cifrato si apre decifrato. Il nome senza l'estensione di cifratura
decide il linguaggio: `notes.md.gpg` è Markdown, `config.yaml.asc`
è YAML, `secrets.gpg` è testo semplice. Editora riconosce i file cifrati dal
nome, quindi un file cifrato con un'altra estensione si apre come un normale
file (binario).

Un file `.asc` che non è un messaggio cifrato si apre come il testo che è. Quando
contiene una chiave pubblica OpenPGP, un banner offre **Importa chiave**.

Quando apri un file cifrato, GnuPG potrebbe chiederti la passphrase (vedi
[Passphrase](#passphrases)). Editora decifra in background; la scheda mostra
**Decifratura…** con un pulsante **Annulla** finché non ha finito.

### Il lucchetto e l'elemento di stato Cifrato

La scheda di un file cifrato ha un lucchetto, e la barra di stato mostra per chi è
cifrato il file:

| Elemento di stato | Significato |
| --- | --- |
| **Cifrato · 2** | Cifrato per le chiavi pubbliche di due persone. |
| **Cifrato · Passphrase** | Cifrato con una passphrase. |
| **Cifrato · 2 (non salvato)** | Hai cambiato i destinatari; la modifica si applica al salvataggio. |
| **Bloccato** | La scheda è bloccata: il suo testo non è decifrato. |

Fai clic sull'elemento, o esegui **Crittografia: Mostra i dettagli della cifratura**
(`crypto.showInfo`), per la scheda dei dettagli, **Cifrato con GnuPG**:

- **Leggibile da**: ogni persona per cui il file è cifrato, contrassegnata con **Tu** per
  le tue chiavi, e con **Verificata** o **Non verificata** secondo le tue impostazioni di fiducia
  di GnuPG. Una persona la cui chiave pubblica non è nel tuo portachiavi è contrassegnata con
  **Chiave non nel portachiavi**; un file con passphrase mostra **Chiunque abbia la
  passphrase**.
- **File**, **Formato** (**Binario (.gpg)** o **ASCII armor (.asc)**) e
  **Firma**, quando il file è firmato.
- **Recupero dopo un crash**: **Disattivato per i file cifrati** (vedi
  [Cosa Editora tiene lontano](#what-editora-keeps-out-of-an-encrypted-file)).

La scheda ha i pulsanti **Cambia destinatari…**, **Rimuovi la cifratura…** e **Blocca il file**.

![release.md.gpg aperto come Markdown con un lucchetto sulla scheda e Cifrato · 2 nella barra di stato, e la scheda Cifrato con GnuPG: Leggibile da Ada, contrassegnata Tu e Verificata, e Sam, Verificata; Formato Binario (.gpg); Recupero dopo un crash Disattivato per i file cifrati; e i pulsanti Cambia destinatari…, Rimuovi la cifratura… e Blocca il file](/screenshots/docs/encrypted-details.png "Un file Markdown cifrato e la sua scheda dei dettagli.")

### Schede bloccate

Una scheda il cui file non è decifrato è *bloccata*: mostra cosa è successo e il
passo successivo invece dei byte del file.

| La scheda dice | Perché | Pulsante |
| --- | --- | --- |
| *Hai annullato la richiesta della passphrase.* | Hai chiuso la richiesta di GnuPG. | **Decifra** |
| *Questa passphrase non ha aperto il file.* | Passphrase sbagliata. | **Riprova** |
| *Nessuna delle tue chiavi può aprire questo file.* | Il file non è cifrato per nessuna chiave segreta su questa macchina. | (nessuno) |
| *GnuPG non ha modo di chiedere qui la passphrase.* | gpg-agent non ha una richiesta che possa mostrare. | **Decifra** (chiede Editora) |
| *GnuPG non è installato* | Editora non trova `gpg`. La scheda spiega come installarlo sul tuo sistema. | **Apri Doctor**, **Imposta il percorso di gpg…** |
| *Il file decifrato non è testo.* | Un'immagine, un archivio o un altro file binario cifrato. | **Decifra in un file…** |
| *Questo file è troppo grande per decifrarlo nell’editor.* | Più grande di 8 MB. | **Decifra in un file…** |
| *GnuPG non è riuscito a decifrare il file.* | Qualsiasi altro caso; **Dettagli** mostra il messaggio di GnuPG. | **Riprova** |

Una scheda bloccata di solito ha anche **Mostra il testo cifrato**: un file in ASCII armor mostra
la sua armatura nella scheda, uno binario si apre in una vista esadecimale.

**Le schede ripristinate restano bloccate.** Le schede ripristinate dall'ultima sessione sono bloccate
finché non le decifri, così l'avvio non chiede mai
una serie di passphrase. Una scheda di questo tipo dice *Premi Invio per decifrare. Chiudere la scheda
non conserva nulla.* Premi Enter, o fai clic su **Decifra**.

**Crittografia: Blocca il file** (`crypto.lockFile`), presente anche nel menu contestuale
della scheda e nella scheda dei dettagli, mette da parte un file cifrato aperto: il suo testo lascia la
memoria finché non lo decifri di nuovo. Salva prima il file; Editora non blocca un
file con modifiche non salvate.

Quando un file cifrato aperto cambia su disco, Editora lo ricarica nel solito modo
e decifra il nuovo contenuto.

![Una scheda bloccata per vendor.yaml.gpg: un lucchetto, vendor.yaml.gpg è bloccato, Cifrato per Release Team, Nessuna delle tue chiavi può aprire questo file, un pulsante Mostra il testo cifrato e un collegamento Dettagli; la barra di stato mostra Bloccato](/screenshots/docs/encrypted-locked.png "Un file cifrato per qualcun altro resta bloccato.")

## Cifrare un file

**Crittografia: Cifra file…** (`crypto.encryptFile`) cifra il file attivo.
Si trova in **Strumenti ▸ Crittografia**, e come
**Cifra…** nel menu contestuale di una scheda e nel menu contestuale di un file
nell'albero del progetto. Apre il [selettore dei destinatari](#the-recipient-picker),
poi scrive il file cifrato accanto all'originale: `notes.md` diventa
`notes.md.gpg`, oppure `notes.md.asc` quando scegli il formato **ASCII armor (.asc)**.
La scheda passa al file cifrato.

L'originale in chiaro resta su disco finché non decidi. Un banner lo segnala e offre
**Sposta l’originale nel cestino** o **Tienilo**; quando Git traccia l'originale, il
banner aggiunge che anche Git ne conserva le versioni precedenti. Quando la
[Cronologia locale](/docs/local-history) contiene copie in chiaro
dell'originale, il banner dice quante sono e offre **Elimina cronologia…**, che chiede conferma
prima di eliminarle.

Anche **Salva con nome…** con un nome che termina con `.gpg` o `.asc` cifra: Editora apre
il selettore prima di scrivere. Una scheda senza titolo si cifra in questo modo.

## Il selettore dei destinatari

Il selettore sceglie chi può aprire il file. Ha due modalità, **Chiavi pubbliche**
e **Passphrase**.

**Chiavi pubbliche** elenca le chiavi del tuo portachiavi GnuPG: prima le tue chiavi, poi
le persone per cui hai cifrato più di recente, poi tutti gli altri per nome. Digita per
cercare per nome, email o ID della chiave, spostati con ↑ e ↓, seleziona con Space, conferma
con Enter e annulla con Esc. Puoi scegliere più persone contemporaneamente; ognuna
può aprire il file con la propria chiave segreta.

![Il selettore Cifra README.md in modalità Chiavi pubbliche: Ada Lovelace e Sam Rivera spuntati e mostrati come chip, Release Team non spuntato, una chiave di sola firma in grigio in fondo, un menu Formato e un pulsante Cifra per 2 persone](/screenshots/docs/encrypt-recipients.png "Il selettore dei destinatari con due persone scelte; una chiave che può solo firmare è elencata per ultima.")

- **La tua chiave è inclusa per impostazione predefinita**, così puoi riaprire il file.
  Disattivalo in [Impostazioni ▸ Crittografia](#settings) (**Includi sempre la mia
  chiave**). Se lasci fuori la tua chiave, il selettore avvisa *Non potrai aprire questo file tu stesso.*
  e il suo pulsante diventa **Cifra senza la mia chiave**.
- **Le chiavi che non hai verificato** sono contrassegnate con **Non verificata**. Quando ne scegli
  una, il selettore mostra la sua impronta completa e ti chiede di confrontarla con
  il suo proprietario prima di condividere segreti.
- **Le chiavi che non possono cifrare** sono elencate per ultime con il motivo: **Scaduta**,
  **Revocata**, **Disattivata**, **Non valida** o **Solo firma**.
- **Importa chiave pubblica…** aggiunge una chiave da un file senza lasciare il selettore.

Senza alcuna chiave, il selettore lo segnala e offre **Usa una passphrase** e
**Importa chiave pubblica…**.

**Passphrase** cifra con una passphrase invece che con le chiavi (cifratura
simmetrica): chiunque abbia la passphrase può aprire il file. Digitala due volte.
Editora tiene la passphrase in memoria finché il file è aperto, così il salvataggio
non la richiede, e la dimentica quando chiudi la scheda.

Quando cifri un file, il selettore offre anche il **Formato**: **Binario
(.gpg)** o **ASCII armor (.asc)**, la forma testuale che puoi incollare in un'email.

### Destinatari predefiniti di una cartella: .gpg-id

Una cartella può indicare i suoi destinatari predefiniti in un file `.gpg-id`: un ID di chiave o
un'impronta per riga, il formato usato dal gestore di password
[`pass`](https://www.passwordstore.org/). Quando cifri un file che non è ancora cifrato,
il selettore parte dalle persone del `.gpg-id` più vicino nella cartella del file
o sopra di essa (più la tua chiave). Così un archivio di password aperto in Editora
cifra le nuove voci per le stesse persone per cui lo farebbe `pass`.

Per un file su questo computer, il selettore ha una casella **Usa questi destinatari per i nuovi
file in *cartella*/** che scrive il `.gpg-id` della cartella.

### Cambiare chi può leggere un file

**Crittografia: Cambia destinatari…** (`crypto.changeRecipients`) apre il selettore
per il file cifrato attivo, partendo dai suoi destinatari attuali. La modifica
si applica al prossimo salvataggio (il pulsante del selettore diventa **Applica al salvataggio**,
e l'elemento di stato mostra *(non salvato)*). Eseguire **Cifra file…** su un file che
è già cifrato fa lo stesso.

## Salvare un file cifrato

**Il salvataggio cifra di nuovo il file** per i suoi destinatari, nel suo formato (binario o
ASCII armor), prima che qualcosa arrivi su disco: i passaggi di backup e di sicurezza del salvataggio
di Editora vedono sempre e solo i byte cifrati.

**Un salvataggio che non può essere cifrato non scrive nulla.** La scheda mostra un banner che
inizia con *Non salvato.* e dice perché, per esempio:

- *La chiave pubblica di … non è nel tuo portachiavi, quindi il file non può essere cifrato
  per questa persona. Importa la chiave o cambia i destinatari.*
- *Questo file si apre con una passphrase che Editora non ha. Scegline una
  con Cambia destinatari.*
- *La chiave di un destinatario non può cifrare: è scaduta, revocata o serve solo a
  firmare.*
- *GnuPG non è installato, quindi il file non è stato cifrato.*

Le tue modifiche restano nella scheda; risolvi la causa e salva di nuovo.

**Salva con nome verso un nome in chiaro chiede prima.** Salvare il testo di un file cifrato con un
nome senza `.gpg`, `.pgp` o `.asc` mostra *Salvare senza cifratura?*: il nuovo
file è testo in chiaro che chiunque possa leggere la cartella può leggere. Fai clic su **Salva
senza cifratura** per procedere; l'originale cifrato resta com'è. Salva
con nome verso un altro nome `.gpg` o `.asc` mantiene il file cifrato, nel formato indicato dal
nuovo nome.

**Crittografia: Rimuovi la cifratura…** (`crypto.removeEncryption`) fa lo stesso
di proposito: dopo aver chiesto conferma, salva il testo come file in chiaro accanto
(`notes.md.gpg` → `notes.md`) e la scheda diventa quel file.

## Comandi di crittografia

Si trovano tutti in **Strumenti ▸ Crittografia** e nella palette dei comandi. La modalità UI semplice
non ha il menu Strumenti, quindi lì si trovano nella palette.

| Azione | Comando |
| --- | --- |
| Cifra il file attivo | `crypto.encryptFile` |
| Cambia per chi è cifrato il file attivo | `crypto.changeRecipients` |
| Salva il file cifrato attivo come testo in chiaro | `crypto.removeEncryption` |
| Blocca il file cifrato attivo | `crypto.lockFile` |
| Mostra la scheda dei dettagli della cifratura | `crypto.showInfo` |
| Cifra il testo selezionato | `crypto.encryptSelection` |
| Decifra il messaggio in ASCII armor al cursore | `crypto.decryptBlock` |
| Scrivi il contenuto decifrato in un file | `crypto.decryptToFile` |
| Firma in chiaro il testo attivo | `crypto.clearSign` |
| Scrivi una firma separata per il file attivo | `crypto.signDetached` |
| Verifica una firma | `crypto.verifySignature` |
| Importa chiavi pubbliche nel tuo portachiavi | `crypto.importPublicKey` |
| Decifra il file bloccato nella scheda attiva (il suo pulsante **Decifra** o **Riprova**) | `crypto.decryptLocked` |
| Ferma una decifratura in corso | `crypto.cancelDecrypt` |
| Sposta nel cestino l'originale non cifrato indicato dal banner della scheda | `crypto.trashOriginal` |
| Imposta il programma `gpg` | `crypto.setGpgPath` |
| Cambia un'impostazione di crittografia dalla palette | `crypto.changeSetting` |

Nessuno ha un tasto predefinito; assegnane uno in [Mappe dei tasti e scorciatoie](/docs/keymaps/).

### Parte di un testo

**Crittografia: Cifra la selezione…** (`crypto.encryptSelection`) sostituisce il
testo selezionato con un messaggio in ASCII armor per le persone che scegli, per
esempio un segreto all'interno di una nota o di un'email altrimenti in chiaro. Se il testo cambia
mentre GnuPG lavora, non viene sostituito nulla.

**Crittografia: Decifra il blocco al cursore** (`crypto.decryptBlock`) decifra il
messaggio in ASCII armor (`-----BEGIN PGP MESSAGE-----` … `-----END PGP MESSAGE-----`)
in cui si trova il cursore e ne mostra il testo in una scheda in sola lettura **Messaggio decifrato**
con **Copia**, **Sostituisci il blocco con il testo** e **Chiudi** (`crypto.copyPeeked`,
`crypto.replacePeeked`). Sostituire in un
file cifrato è sicuro: il salvataggio cifra di nuovo l'intero file. Sostituire in un
file in chiaro mette il segreto in quel file come testo in chiaro, e la scheda lo segnala.

**Crittografia: Decifra in un file…** (`crypto.decryptToFile`) scrive il contenuto decifrato
di un file cifrato in un file che scegli, per contenuti che non sono testo o
sono troppo grandi da modificare. Funziona anche su una scheda bloccata.

### Chiavi

**Crittografia: Importa chiave pubblica…** (`crypto.importPublicKey`) aggiunge al tuo portachiavi GnuPG
le chiavi pubbliche contenute in un file che scegli, o nel file `.asc` aperto,
e dice quante erano nuove. Una chiave pubblica `.asc` aperta offre anche **Importa
chiave** in un banner.

### Firme

La firma usa la tua chiave segreta, quindi GnuPG potrebbe chiederne la passphrase.

- **Crittografia: Firma il testo in chiaro** (`crypto.clearSign`) avvolge il testo attivo in
  una firma in chiaro (`-----BEGIN PGP SIGNED MESSAGE-----`): il testo resta
  leggibile, e chiunque abbia la tua chiave pubblica può controllare che non sia cambiato.
- **Crittografia: Firma il file (firma separata)** (`crypto.signDetached`) scrive
  `file.asc` accanto al file salvato, una firma separata che altri possono controllare. Salva
  prima il file, così la firma corrisponde a ciò che è su disco.
- **Crittografia: Verifica la firma** (`crypto.verifySignature`) controlla un
  testo firmato in chiaro, il file attivo rispetto al `.asc` o al `.sig` accanto a esso,
  oppure, in un file di firma aperto, il file che firma. Il risultato nomina il firmatario
  e dice se la firma è valida, se la sua chiave è verificata e
  se la firma o la chiave sono scadute o revocate. Una *Firma non valida*
  significa che il testo è cambiato dopo la firma.

## Passphrase

Per impostazione predefinita **GnuPG chiede le passphrase** con la richiesta propria di gpg-agent (il suo
*pinentry*), e la cache delle passphrase di GnuPG funziona come in un terminale.
Editora non vede mai la passphrase.

**Editora chiede** con una propria richiesta, e passa la passphrase direttamente a GnuPG
senza conservarla, quando:

- gpg-agent non può mostrare una richiesta qui, perché il suo pinentry ha bisogno di un terminale o
  non ce n'è uno. La richiesta lo segnala.
- il file è cifrato solo con una passphrase. Editora tiene quella passphrase
  in memoria finché la scheda è aperta, così il salvataggio non la richiede, e la dimentica
  quando chiudi la scheda.
- scegli **Editora** come **Richiesta della passphrase** in
  [Impostazioni ▸ Crittografia](#settings).

Per usare la finestra di GnuPG invece di un pinentry da terminale, installa un pinentry
grafico (`pinentry-mac`, `pinentry-gnome3` o `pinentry-qt`) e imposta
`pinentry-program` in `~/.gnupg/gpg-agent.conf`. La riga **Richiesta della passphrase**
di Doctor mostra quale usa gpg-agent.

![La richiesta della passphrase di Editora sopra la scheda di wifi.txt.gpg, un file cifrato solo con una passphrase: Inserisci la passphrase di wifi.txt.gpg, un campo passphrase e i pulsanti Annulla e Decifra](/screenshots/docs/encrypted-passphrase.png "Un file con sola passphrase: Editora chiede la passphrase da sé.")

## Cosa Editora tiene lontano da un file cifrato

Mentre un file cifrato è aperto, Editora tratta il suo testo come sensibile e lo tiene
lontano da tutto ciò che altrimenti scriverebbe o invierebbe altrove:

- **Nessun recupero dopo un crash.** Editora non conserva copie di recupero delle modifiche
  non salvate di un file cifrato, quindi vanno perse se Editora si blocca. Salva spesso, o attiva
  il salvataggio automatico. (Una copia presa prima che il file fosse cifrato viene eliminata.)
- **Nessuna cronologia locale.** Per i file cifrati non viene registrato nulla. Un file `.asc`
  che non è un messaggio cifrato, come una chiave pubblica o una firma,
  viene registrato come qualsiasi altro file di testo.
- **Segnalibri e breakpoint** conservano solo i numeri di riga, non il testo della riga.
- **Nessuna nota personale**: una nota conserva una copia non cifrata del testo a cui
  si riferisce.
- **Nessun language server**, a meno che tu non attivi **Consenti ai server di linguaggio di leggere
  i file cifrati** in Impostazioni ▸ Crittografia. Un language server riceve l'intero
  testo decifrato e può conservarlo nelle proprie cache o nei propri log.
- **Nessun agente, client MCP o azione IA**: l'agente integrato e i client MCP
  non possono leggere il file, e le azioni IA non inviano il suo testo da nessuna parte.
- **Nessuna anteprima in tempo reale HTML**: una pagina cifrata non ha il globo, il testo decifrato
  non raggiunge mai il server di anteprima, e i file `.gpg`, `.asc` e `.pgp` non vengono
  mai serviti, dato che ogni script eseguito da una pagina in anteprima potrebbe leggerli. Questo
  vale anche per un file che cifri mentre l'anteprima è in esecuzione: dopo **Cifra file…**
  il vecchio indirizzo serve solo il file non cifrato rimasto su disco, se lo hai tenuto,
  mai le tue modifiche (vedi [HTML](/docs/html-live-preview#encrypted-files)).
- **Nessuna barra delle modifiche Git né blame**, nessuna anteprima dei diagrammi (vengono renderizzate tramite
  file temporanei; i blocchi Mermaid in un file Markdown cifrato appaiono come codice),
  e Sostituisci nei file non riscrive i file cifrati che non sono aperti.
- **Esportazione, stampa e strumenti esterni chiedono prima**, una volta per scheda: esportare o
  stampare scrive il testo non cifrato, e uno strumento esterno riceve il testo
  decifrato.

I file cifrati su un [host remoto](/docs/remote/), in un container o in WSL vengono
letti e scritti come byte cifrati; vengono decifrati sul tuo computer, dove
si trovano le tue chiavi.

## Impostazioni

**Impostazioni ▸ Crittografia**:

| Impostazione | Cosa fa |
| --- | --- |
| **Percorso di gpg** | Lascialo vuoto per cercare `gpg` nel PATH e nelle cartelle di installazione abituali (GPG Suite, Gpg4win, Git for Windows). La pagina mostra quale `gpg` è stato trovato. |
| **Includi sempre la mia chiave** | Attivo per impostazione predefinita: un file che cifri per altre persone viene cifrato anche per te. |
| **Richiesta della passphrase** | **GnuPG (gpg-agent)** (predefinito) o **Editora**. Editora chiede sempre per i file con sola passphrase, e ogni volta che GnuPG non può mostrare la propria richiesta. |
| **Consenti ai server di linguaggio di leggere i file cifrati** | Disattivato per impostazione predefinita. |

## Doctor

**Vista: Doctor** ha una sezione **Crittografia** con due righe:

- **GnuPG**: il `gpg` usato da Editora e la sua versione, oppure *Non installato. Serve
  solo ai file cifrati.*
- **Richiesta della passphrase**: il pinentry usato da gpg-agent. Un avviso significa che GnuPG
  non può mostrare la sua richiesta in Editora (un pinentry da terminale, o nessuno), quindi chiede
  Editora; spiega come installarne uno grafico. Con **Editora**
  scelto nelle Impostazioni, la riga dice *Chiede Editora (Impostazioni)*.

## Installare GnuPG

GnuPG serve solo per i file cifrati. Installalo, poi riapri il file (o
fai clic su **Decifra**); se Editora ancora non lo trova, imposta **Percorso di gpg** in
Impostazioni ▸ Crittografia.

- **macOS**: `brew install gnupg` con [Homebrew](https://brew.sh/), oppure installa
  [GPG Suite](https://gpgtools.org/), che include una finestra grafica per la passphrase.
  Il GnuPG di Homebrew di solito arriva con un pinentry da terminale, quindi Editora
  chiede le passphrase da sé; per la finestra di GnuPG,
  `brew install pinentry-mac` e impostalo come `pinentry-program` in `~/.gnupg/gpg-agent.conf`.
- **Linux**: installa il pacchetto `gnupg`: `sudo apt install gnupg` su Debian
  e Ubuntu, `sudo dnf install gnupg2` su Fedora. La maggior parte dei desktop lo ha già,
  con un pinentry grafico.
- **Windows**: installa [Gpg4win](https://www.gpg4win.org/). Editora trova anche
  il `gpg` incluso in Git for Windows.

Se non hai ancora una chiave, creane una con `gpg --full-generate-key` (o
Kleopatra su Windows, GPG Keychain su macOS), oppure cifra con una passphrase.

## Il plugin GnuPG

La crittografia fa parte di Editora, non è un plugin. Il plugin `gpg-tools` del registro
è stato ritirato: vedi [plugin ritirati](/docs/plugins#publishing).

---
title: Cartelle attendibili
description: "Cosa chiede Editora prima di eseguire il codice di una cartella: build, language server che caricano la build di un progetto e schemi che scarica."
source: e7f7f8f6cd7e
---

Fa parte di [Progetti, finestre e file](/docs/workspace).

Aprire una cartella non esegue il codice che è arrivato con essa. Diverse funzionalità lo farebbero, quindi
ciascuna aspetta finché non consideri attendibile la cartella. L'attendibilità è un unico elenco, condiviso da tutte:

| Considerare attendibile una cartella permette… | Fino ad allora |
| --- | --- |
| A una [build Maven o Gradle](#builds) di essere eseguita (con o senza wrapper), compresa la build prima di Esegui e Debug | La prima build chiede; se rifiuti non viene eseguita nessuna build |
| Alle [impostazioni salvate nel progetto](/docs/workspace#settings-a-project-can-commit) (`.editora/settings.json`) di essere applicate, compresi i comandi dei language server, i comandi di build e i percorsi del debugger | Si applicano le tue impostazioni |
| Ai language server di [caricare la build del progetto](/docs/lsp#servers-that-load-a-projects-build) o i suoi pacchetti (Java, Kotlin, Groovy, Scala, Rust, Ruby, C#, Clojure, Dart, Elixir, Astro, Terraform, PHP) | Java parte senza la sua build Maven o Gradle; gli altri aspettano |
| Al [server Maven `pom.xml`](/docs/xml#pomxml-and-the-maven-server) di risolvere parent, plugin e repository | Il pom viene modificato con il semplice server XML |
| Al server XML di scaricare gli schemi che un file nomina (con *Scarica gli schemi* su *Solo nelle cartelle attendibili*) | Nessuno schema viene scaricato |
| A [ESLint](/docs/javascript-typescript#eslint) di caricare la configurazione e i plugin del progetto, e a Prettier o Biome di formattare | ESLint dice una volta sola che non è in esecuzione; il formattatore *Auto* usa il server TypeScript, e una scelta esplicita di Prettier o Biome dice che richiede l'attendibilità |
| Ai [gestori delle risposte](/docs/http-client-scripts#response-handlers) di un file `.http` di essere eseguiti, e di leggere i [segreti](/docs/http-client#secrets-and-trusted-folders) dall'ambiente o da `.env` | Editora chiede prima della prima esecuzione |
| Al [fetch automatico in background](/docs/git) di Git di essere eseguito (anche dopo che hai fatto tu fetch, pull o push lì) | Nessun fetch in background |
| A Python di usare l'[ambiente virtuale](/docs/python#the-python-interpreter) della cartella (`.venv`, `venv`, …) per Pyright, la barra di stato, Doctor e la formattazione: il suo `python` è quello che la cartella fornisce | Il Python della tua impostazione o del `PATH`; il tooltip della voce di stato dice che l'ambiente della cartella attende l'attendibilità. Un interprete che scegli tu viene usato in ogni caso |

Una cosa resta deliberatamente fuori: le build di [Go](/docs/go) e `gopls` vengono eseguiti
senza attendibilità, perché gli strumenti di Go non eseguono mai il codice di un modulo per una
build. I [filter driver](/docs/git#what-runs-automatically) di Git che il
`.git/config` di un repository definisce (`git clone` non ne copia mai uno, ma un
archivio estratto può portarlo) vengono svuotati nelle letture Git in background di Editora
finché non consideri attendibile la cartella; i tuoi, come Git LFS, vengono eseguiti normalmente.

Un client MCP non può considerare attendibile una cartella al posto tuo: ogni comando di attendibilità è
[rifiutato agli agenti](/docs/mcp#plugins-and-trust).

## Build

Una build Maven o Gradle esegue codice che si trova nel repository anziché sulla
tua macchina: un wrapper incluso (`./mvnw`, `./gradlew`), i plugin e le
estensioni del pom, i file sotto `.mvn/`, ogni script di build Gradle. Un repository
che hai solo clonato e aperto potrebbe eseguire il proprio codice alla prima build,
con i tuoi privilegi, che includa o meno un wrapper.

Editora chiede prima. La **prima build di qualsiasi tipo** in una cartella che non gli è
stato detto di considerare attendibile mostra cosa verrebbe eseguito e aspetta: il wrapper, le
coordinate dei plugin del pom, i file `.mvn/`, gli script Gradle e un
override del comando di build in `.editora/project.json`. L'attendibilità viene ricordata per la
cartella che contiene il wrapper, altrimenti per il progetto che hai aperto, ed è **ereditata dalle
sottocartelle**, così un repository multimodulo chiede una volta sola e un modulo non
copre mai in silenzio uno script di un livello più su. Il valore predefinito è sempre non attendibile,
anche quando il file delle attendibilità non può essere letto. La stessa domanda precede
*Carica tutte le attività…* di Gradle, la build prima di Esegui e Debug, e il ripiego
sul classpath di Maven.

![La finestra di dialogo Eseguire la build nella cartella java?: una build in questa cartella esegue codice che la cartella stessa fornisce, i plugin del pom.xml che eseguirebbe elencati per coordinate, un avviso che una build può leggere, modificare o eliminare i tuoi file, il percorso della cartella, e i pulsanti Annulla e Considera attendibile ed esegui](/screenshots/docs/trust-folder.png "Prima della prima build in una cartella, Editora elenca cosa verrebbe eseguito e chiede.")

Rifiutare significa che **nessuna build** viene eseguita. Editora non ripiega sul
`mvn` o sul `gradle` del tuo `PATH`, perché non sarebbe più sicuro: un `pom.xml` o un
`build.gradle` ostile esegue codice anche attraverso quelli, dato che i plugin di build e gli script
Gradle girano nello stesso processo.

Solo le build Maven e Gradle chiedono. Ogni altro strumento di build (npm, Cargo, Go) avvia
la tua toolchain, ed Esegui e Debug invocano sempre un interprete del `PATH`, quindi
nessuno di essi chiede. Nemmeno le altre funzionalità protette della tabella sopra chiedono:
ciascuna offre **Rendi attendibile** dove serve.

## Language server e schemi

La stessa attendibilità copre i language server che eseguono la build di un progetto per caricarlo:
in una cartella non attendibile, jdtls di Java parte senza la sua build Maven o Gradle,
e i server di Kotlin, Scala, Rust, Ruby, C# e Clojure aspettano. Vedi
[Server che caricano la build di un progetto](/docs/lsp#servers-that-load-a-projects-build).

Copre anche due funzionalità XML. Il
[server Maven `pom.xml`](/docs/xml#pomxml-and-the-maven-server) risolve i
parent, i plugin e i repository che un pom nomina e può eseguirne il codice, quindi un
`pom.xml` in una cartella non attendibile viene modificato con il semplice server XML finché non lo
consideri attendibile. Con [Scarica gli schemi](/docs/xml#xml-settings) lasciato su *Solo nelle
cartelle attendibili*, il server XML scarica gli schemi che un file nomina solo in una
cartella attendibile. In ciascuno di questi casi il file offre **Rendi attendibile**, e
**Area di lavoro: considera attendibile questa cartella** nella palette rende attendibile la cartella del file attivo:
il progetto aperto quando il file vi si trova, altrimenti il progetto Maven del pom stesso. Chiede
prima, con Annulla come scelta predefinita, e copre anche le build. Revocare la
cartella le disattiva di nuovo.

Rivedi o revoca l'attendibilità in **Impostazioni → Avanzate → Cartelle attendibili**, con il
pulsante **Revoca** nell'intestazione della finestra Maven o Gradle (che mostra
*Attendibile* o *Non ancora attendibile*), o dalla palette con
`workspace.manageTrust` e `workspace.revokeTrust`. Revocare una cartella che è
ancora coperta da una cartella superiore attendibile te lo segnala, invece di dichiarare una revoca
che la cartella superiore annullerebbe. Il pulsante **Rimuovi tutte** dell'elenco chiede prima e dice quante
cartelle perdono l'attendibilità.

Una cartella su un [host remoto](/docs/remote) viene considerata attendibile a sé: rendere attendibile
`/srv/app` su un server non rende attendibile un `/srv/app` locale, né viceversa.

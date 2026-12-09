---
title: Client HTTP
description: "Envoyez des requêtes HTTP depuis des fichiers .http et .rest, avec des environnements, des variables et l’enchaînement de requêtes."
source: 4f93c48e1fad
---

Ouvrez un fichier `.http` ou `.rest` et cliquez sur le ▶ vert à côté d’une requête pour
l’envoyer. Il utilise le client HTTP intégré au JDK, donc il n’y a aucun outil externe à
installer. Le client HTTP est **activé par défaut** ; son interrupteur est la section Client HTTP
de **Paramètres → Web** (ou `view.toggleHttpClient`).

Le format de fichier est le format de requêtes HTTP de JetBrains, plus une partie de la syntaxe de l’extension
REST Client de VS Code (`$dotenv`, `$processEnv`, `$datetime`, `$shared`, et
les références `{{name.response…}}`).

## Écrire des requêtes

Séparez les requêtes par une ligne `###`. Une requête est une méthode et une URL suivies
d’en-têtes et d’un corps facultatif, séparé des en-têtes par une ligne vide :

```http
### Get a user
GET https://api.example.com/users/42
Accept: application/json

### Create one
POST https://api.example.com/users
Content-Type: application/json

{ "name": "Ada" }
```

- **La ligne de requête.** La méthode peut s’écrire en majuscules ou minuscules (`get` est envoyé comme `GET`), et
  les méthodes personnalisées comme `PROPFIND` ou `QUERY` sont envoyées telles qu’écrites. Une ligne avec
  seulement une URL est un `GET`. Une URL sans schéma reçoit `http://`, et
  `GET /path` avec un en-tête `Host:` prend son hôte dans cet en-tête. Une query string peut
  continuer sur des lignes indentées commençant par `?` ou `&`. `HTTP/1.1` ou `HTTP/2` à
  la fin de la ligne choisit le protocole ; sans cela, les requêtes `http://` utilisent
  HTTP/1.1 et les requêtes `https://` négocient HTTP/2.
- **En-têtes.** Une ligne indentée sous un en-tête continue sa valeur. Un en-tête `Host`
  peut être défini pour atteindre un hôte virtuel par son IP.
- **Commentaires.** Les lignes commençant par `#` ou `//` sont des commentaires, dans un corps aussi :
  elles ne sont pas envoyées. Pour envoyer de telles lignes, mettez le corps dans un fichier et utilisez
  `< ./file` (voir [Enchaînement, corps et authentification](#chaining-bodies-and-auth)).
- **Un `{{` littéral.** Écrivez `\{{` pour envoyer `{{` comme texte (un corps de modèle, par exemple) ;
  Importer cURL écrit ainsi chaque `{{` d’une commande collée, pour que le texte collé
  ne lise jamais vos variables.
- **Non pris en charge.** Les requêtes `GRAPHQL`, `WEBSOCKET` et `GRPC` sont signalées comme
  non prises en charge et ne sont pas envoyées. Les scripts JavaScript de pré-requête (`< {% … %}`) et
  les gestionnaires de réponses (`> {% … %}`) s’exécutent : voir
  [Tests HTTP et gestionnaires de réponses](/docs/http-client-scripts).

### Directives

Les lignes de commentaire au-dessus de la ligne de requête règlent des options pour cette requête :

| Directive | Effet |
| --- | --- |
| `# @name login` | Nomme la requête, pour l’[enchaînement](#naming-a-request) |
| `# @no-redirect` | Ne pas suivre les redirections |
| `# @no-cookie-jar` | Ne pas envoyer ni conserver les cookies |
| `# @no-auto-encoding` | Envoyer l’URL exactement telle qu’écrite |
| `# @no-log` | Garder la réponse hors de l’[historique](/docs/http-client-responses#history) enregistré |
| `# @timeout 5 s` | Abandonner quand le serveur reste muet aussi longtemps |
| `# @connection-timeout 2 s` | Abandonner la connexion au bout de ce délai |
| `# @assert status == 200` | Tester la réponse (voir [Vérifications sans JavaScript](/docs/http-client-scripts#checks-without-javascript)) |
| `# @capture token = $.token` | Garder une valeur de la réponse sous la forme `{{token}}` |

Les délais acceptent `ms`, `s` ou `m` ; un nombre seul s’entend en secondes. Sans eux, une
connexion dispose de 15 s, les en-têtes de la réponse de 60 s, et le corps entier de 5 minutes.

## Variables et environnements

`{{name}}` est remplacé par la valeur d’une variable, dans l’URL, les en-têtes, le corps et les
chemins `>>`. Les variables viennent de :

- **Lignes `@name = value`** dans le fichier. Une déclaration s’applique aux requêtes
  en dessous ; une déclaration ultérieure du même nom prend le relais à partir de là.
- **Environnements**, définis dans `http-client.env.json`, avec les secrets dans
  `http-client.private.env.json` (gardez celui-ci hors de Git). Editora les lit
  dans le dossier du fichier de requêtes, ou le dossier le plus proche au-dessus, jusqu’à la racine
  du projet ouvert, sinon la racine du dépôt Git (ou Mercurial, Subversion) du fichier ;
  hors d’un dépôt, seul le dossier du fichier compte. Choisissez-en un comme décrit
  dans [Choisir un environnement](#choosing-an-environment) ; la liste comprend les
  environnements définis seulement dans le fichier privé. Une section `$shared` s’applique
  à tous les environnements. Le fichier privé l’emporte
  sur le public, et un environnement nommé l’emporte sur `$shared`. Les objets
  imbriqués s’atteignent avec des points (`{{client.host.url}}`) ou des index
  (`{{users[0].name}}`), et une valeur peut faire référence à une autre valeur d’environnement
  (pas aux lignes `@var` du fichier). Les fichiers peuvent contenir des commentaires `//` et des virgules
  finales ; un fichier illisible est nommé dans le menu des environnements, les
  avertissements de la réponse et les marques de l’éditeur.
- **Variables dynamiques** : `{{$uuid}}`, `{{$timestamp}}`, `{{$isoTimestamp}}`,
  `{{$randomInt}}` (ou `{{$randomInt 1 10}}`), `{{$random.integer(1, 100)}}`,
  `{{$random.float}}`, `{{$random.alphabetic(8)}}`,
  `{{$random.alphanumeric(8)}}`, `{{$random.hexadecimal(8)}}`,
  `{{$random.email}}`, et `{{$datetime iso8601}}` /
  `{{$localDatetime "DD-MM-YYYY" -1 d}}` avec un format (`iso8601`, `rfc1123`, ou un motif Day.js ou
  Java ; en Day.js, mettez le texte littéral entre `[brackets]`, car une lettre inconnue est
  signalée) et un décalage facultatif (`y`, `M`, `w`, `d`, `h`, `m`, `s`, `ms`).
  `{{$timestamp}}`, `{{$isoTimestamp}}` et `{{$datetime}}` sont en UTC où que
  vous soyez ; `{{$localDatetime}}` utilise votre fuseau horaire.
- **Votre système** : `{{$env.NAME}}` ou `{{$processEnv.NAME}}` lit une
  variable d’environnement, et `{{$dotenv.NAME}}` lit un fichier `.env` à côté du
  fichier de requêtes (un fichier ordinaire d’au plus 1 Mo dans ce dossier ; un lien qui
  mène ailleurs n’est pas lu).

Une variable qui ne peut pas être résolue (une faute de frappe, aucun environnement sélectionné, une requête
que le fichier n’a pas) est soulignée pendant la saisie ; survolez-la pour en voir la raison.
Quand l’un des environnements du fichier la définit, une correction rapide **Utiliser l'environnement dev**
sélectionne cet environnement : elle se trouve dans le menu contextuel et dans la fenêtre contextuelle
des actions de code (`lsp.codeActions`), qui sert un fichier `.http` sans
serveur de langage. Avec un autre environnement sélectionné, la raison indique quels
environnements définissent la variable. Si vous l’envoyez quand même, elle part comme une valeur
vide, et la réponse la liste dans ses avertissements, en nommant aussi ces environnements.
Taper `{{` propose les variables disponibles à cet endroit, les variables
dynamiques, les clés du fichier `.env`, et `name.response.` pour chaque requête du
fichier.

### Choisir un environnement

L’environnement se choisit par fichier `.http`, dès l’ouverture du fichier, donc
la première exécution d’un fichier part déjà dans cet environnement :

- **La pastille Env.** se trouve à côté du bouton Éditeur / Scindé / Aperçu dans chaque mode
  d’affichage : « ● Env. : dev », ou un « Aucun environnement » estompé. Cliquez dessus pour son menu : les
  environnements du fichier, **Aucun environnement**, tout problème de lecture des fichiers d’environnement,
  et **Ouvrir http-client.env.json** (et le fichier privé, s’il existe).
  Dans un dossier sans fichier d’environnement, le menu indique qu’aucun `http-client.env.json`
  n’a été trouvé à côté du fichier.
- **La barre d’état** affiche le même choix (« Env. : dev », ou « Aucun environnement ») pour
  le fichier `.http` actif ; cliquez dessus pour le même menu.
- **HTTP : Sélectionner l'environnement** (`http.selectEnvironment`) ouvre le menu au
  clavier, y compris avant toute exécution. Les touches fléchées et Enter choisissent ; Escape revient
  à l’éditeur.

![environments.http ouvert avec le menu des environnements déroulé depuis sa pastille Env. : dev, prod et local, Aucun environnement coché, et Ouvrir http-client.env.json et Ouvrir http-client.private.env.json](/screenshots/docs/http-environments.png "Le menu de la pastille Env. : choisissez un environnement, ou ouvrez les fichiers qui les définissent.")

Le choix est retenu avec l’historique du fichier, donc il revient quand vous
rouvrez le fichier. Chaque réponse enregistre l’environnement dans lequel elle a été envoyée : la
vue de la réponse l’affiche à côté de la durée et de la taille (« env dev »), et l’historique le
conserve.

### Secrets et dossiers approuvés

Une requête qui lit `$processEnv`, `$env` ou `$dotenv` (sous n’importe quelle forme : directement,
via une ligne `@var` ou une valeur d’environnement, dans un en-tête, un fichier de corps `<@` ou
une partie multipart `<@`) ne s’exécute que depuis un dossier **approuvé**. Dans un dossier que vous
n’avez pas approuvé, Editora demande d’abord, en nommant les variables telles qu’écrites (jamais leurs
valeurs) et les hôtes vers lesquels va la requête, ou en indiquant qu’un hôte est choisi par une réponse
antérieure ; une redirection peut mener à un autre hôte. **Annuler** est le bouton par défaut.
Si vous refusez, rien de ce qui lit un secret n’est envoyé ; lors d’un Tout exécuter, les requêtes
qui n’en lisent aucun partent quand même.
C’est la même approbation qui permet aux scripts de build d’un projet de s’exécuter, donc un projet
que vous avez approuvé n’est plus interrogé. Les requêtes qui ne lisent aucun secret ne font jamais
l’objet d’une question.

## Enchaînement, corps et authentification

- **L’enchaînement de requêtes** fait référence à la réponse d’une requête antérieure, pour qu’une connexion puisse
  transmettre un jeton à l’appel suivant. Voir [Nommer une requête](#naming-a-request).
- **Les corps** peuvent être en ligne, ou venir d’un fichier : `< ./body.json` envoie le fichier
  tel quel, et `<@ ./body.json` (ou `<@latin1 ./body.json`) remplit d’abord ses
  `{{variables}}`. Le chemin peut aussi utiliser des variables (`< ./fixtures/{{env}}.json`). Les corps texte sont encodés dans le jeu de caractères que nomme
  l’en-tête `Content-Type` (UTF-8 s’il n’y en a pas).
- **Les corps de formulaire multipart** acceptent des parties en ligne et des parties `< ./file`, et remplissent
  les variables dans les en-têtes des parties et les chemins de fichiers. Les parties fichier sont lues en flux depuis le disque,
  donc un gros envoi n’est pas chargé en mémoire. Les URL sont encodées en pourcentage automatiquement, emoji et
  noms d’hôte non ASCII compris. Les fichiers de corps et les cibles `>>` restent dans le
  dossier de la requête ; un lien symbolique qui en sort est refusé.
- **Raccourci d’authentification Basic / Digest** : `Authorization: Basic user password` est
  encodé pour vous, et `Authorization: Digest user password` répond au
  défi du serveur (MD5, SHA-256 ou SHA-512-256). Le mot de passe peut contenir
  des espaces.

### Nommer une requête

Une requête ultérieure fait référence à une requête antérieure par son nom, sous la forme
`{{name.response.body.$.path}}`, `{{name.response.headers.Header-Name}}` ou
`{{name.response.status}}`. Une requête reçoit son nom de l’une de deux façons :

- Un commentaire `# @name login` (ou `// @name login`) n’importe où dans la section
  de la requête avant la ligne de requête, que le séparateur `###` au-dessus
  ait un titre ou non.
- Son `### Title`, quand la requête n’a pas de `@name`. Un `@name` l’emporte
  sur le titre.

```http
### Sign in
# @name login
POST https://api.example.com/login
Content-Type: application/json

{ "user": "ada", "password": "{{password}}" }

### Fetch the profile
GET https://api.example.com/me
Authorization: Bearer {{login.response.body.$.token}}
```

Chaque fichier `.http` garde les réponses de ses exécutions tant qu’il est ouvert, donc vous pouvez
exécuter `Sign in` une fois puis exécuter `Fetch the profile` seul. Exécuter
tout le fichier (`http.runFile`) envoie les requêtes dans l’ordre, pour que chacune puisse faire référence
à celles qui la précèdent. Les réponses capturées sont effacées quand vous choisissez un autre
environnement ou fermez le fichier. Une référence à une requête qui ne s’est pas exécutée, ou qui
a échoué, est listée dans les avertissements de la réponse.

### Enregistrer une réponse dans un fichier

Une ligne `>>` après une requête écrit le corps de la réponse dans un fichier du dossier de la
requête ; le chemin peut utiliser des `{{variables}}`. Les deux formes diffèrent par ce qu’elles font
quand le fichier existe déjà :

- `>> file.json` ne touche jamais un fichier existant : il écrit `file-1.json`, puis
  `file-2.json`, et ainsi de suite.
- `>>! file` remplace un fichier existant, mais seulement avec une réponse complète et
  réussie. Un statut d’erreur, ou un corps tronqué, laisse le fichier tel
  quel. Avant de le remplacer, Editora enregistre le contenu précédent dans
  l’[historique local](/docs/local-history) (*Avant une réponse HTTP*), et il ne touche pas au fichier quand celui-ci
  est ouvert dans l’éditeur avec des modifications non enregistrées.

L’onglet **Notes** de la réponse indique ce qui est arrivé à chaque cible : quels fichiers
ont été écrits ou remplacés, et lesquels ne l’ont pas été et pourquoi.

## Depuis la ligne de commande

`editora http api.http` exécute les requêtes d’un fichier sans fenêtre, comme le fait Tout exécuter,
et affiche chaque réponse et chaque résultat de test, pour la CI et les scripts. Ses
options choisissent l’environnement, définissent des variables et écrivent un rapport JUnit XML ;
il se termine avec le code 1 quand une requête ou un test échoue. Voir
[Exécuter des fichiers .http](/docs/cli#running-http-files).

## En savoir plus sur le client HTTP

- [Tests HTTP et gestionnaires de réponses](/docs/http-client-scripts) : vérifications sans JavaScript, gestionnaires de réponses et scripts de pré-requête, leur débogage, variables de session, et ce qu’un gestionnaire peut faire.
- [Exécution des requêtes et réponses](/docs/http-client-responses) : exécuter une requête ou un fichier, résultats sur les lignes de requête, la vue de la réponse, requêtes en échec, résultats de Tout exécuter et historique des requêtes.

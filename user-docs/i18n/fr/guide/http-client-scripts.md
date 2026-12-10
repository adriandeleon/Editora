---
title: Tests HTTP et gestionnaires de réponses
description: "Vérifications sans JavaScript, gestionnaires de réponses et scripts de pré-requête, leur débogage, les variables de session et ce qu’un gestionnaire peut faire."
source: 8946404cd642
---

Fait partie du [Client HTTP](/docs/http-client).

Une requête peut tester sa réponse et en garder des valeurs pour des requêtes ultérieures,
avec des lignes `# @assert` et `# @capture` ou avec un gestionnaire de réponse JavaScript.
Chaque test s’affiche dans l’onglet **Tests** de la vue de la réponse, avec ✓ ou ✗ et la raison de
l’échec. Le compteur de l’onglet indique les réussis sur le total (`2/3`), en rouge quand un test a échoué,
et une exécution avec un test en échec s’ouvre sur cet onglet. La ligne de la requête dans l’éditeur
affiche aussi le résultat (voir [Résultats sur les lignes de requête](/docs/http-client-responses#results-on-the-request-lines)).

## Vérifications sans JavaScript

Les lignes `# @assert` et `# @capture` se placent au-dessus de la ligne de requête, avec les autres
[directives](/docs/http-client#directives). Elles n’ont besoin ni de Node.js ni d’un dossier approuvé :

```http
### Sign in
# @assert status == 200
# @assert header Content-Type contains json
# @assert $.user.id == 7
# @assert $.token exists
# @capture token = $.token
POST https://api.example.com/login
Content-Type: application/json

{ "user": "ada", "password": "{{password}}" }

### Fetch the profile
GET https://api.example.com/me
Authorization: Bearer {{token}}
```

Un `@assert` lit l’un de ces éléments de la réponse :

- `status`, ou `time` (en millisecondes) ;
- `header Name` (la première valeur ; les noms ne tiennent pas compte de la casse) ;
- `body` (le texte) ;
- un JSONPath dans un corps JSON : `$.user.id`, `$.items[0].name`, `$["a b"]`.

Il le compare avec `==`, `!=`, `<`, `<=`, `>` ou `>=` (comme des nombres quand les deux
côtés sont des nombres, sinon comme du texte), `contains` (du texte, ou un élément d’un
tableau), `matches` (une expression régulière trouvée n’importe où ; ancrez-la avec `^…$`),
ou vérifie `exists` / `!exists`. La valeur s’écrit telle quelle : `200`, `true`,
`null`, `"quoted text"` ou du texte nu, jamais une `{{variable}}`.

`# @capture name = subject` garde une valeur `status`, `header Name`, `body` ou JSONPath
sous la forme `{{name}}`. Une capture qui ne trouve rien efface le nom et le signale dans
les avertissements.

## Gestionnaires de réponses

Un gestionnaire de réponse JavaScript s’exécute après l’arrivée de la réponse, sur votre propre
[Node.js](https://nodejs.org). Écrivez-le après la requête, en ligne ou dans un fichier
à côté du fichier `.http` :

```http
### Sign in
POST https://api.example.com/login
Content-Type: application/json

{ "user": "ada", "password": "{{password}}" }

> {%
  client.test("signed in", () => {
    client.assert(response.status === 200, "status " + response.status);
    client.assert(response.body.token, "no token");
  });
  client.global.set("token", response.body.token);
  client.log("token for", response.body.user.name);
%}

> ./checks/login.js
```

Les gestionnaires utilisent l’API de JetBrains :

| Objet | Ce qu’il contient |
| --- | --- |
| `client` | `test(name, fn)`, `assert(condition, message)`, `log(…)` (aussi `console.log`), `exit()`, `global.get/set/clear/clearAll/isEmpty` |
| `response` | `body` (analysé quand la réponse est du JSON, sinon du texte), `status`, `headers.valueOf(name)` / `valuesOf(name)`, `contentType.mimeType` / `.charset`, `cookies()`, `cookiesByName(name)` |
| `request` | `method`, `url`, `body` et `headers` tels qu’envoyés (`tryGetSubstituted()`, et `getRaw()` tels qu’écrits), `environment.get(name)`, `variables.get(name)` |
| `jsonPath(value, path)` | Une valeur tirée d’un objet ou d’un texte JSON : `jsonPath(response.body, "$.items[0].id")` |

Un test dont la fonction renvoie une promesse est attendu, donc `fetch` peut s’utiliser
avec `await`. Une erreur arrête le gestionnaire et s’affiche dans l’onglet Tests avec sa
ligne dans le fichier `.http` (ou le fichier du gestionnaire) ; sans test à compter, l’en-tête de
l’onglet affiche **Erreur du script de traitement de la réponse** et son compteur est un ✗ rouge.
Les lignes `client.log` s’y affichent aussi, sous **Sortie du script** quand elles sont tout
ce qu’il y a. `xpath`, les réponses en flux et
`crypto.subtle` ne sont pas encore pris en charge.

## Scripts de pré-requête

Un script de pré-requête s’exécute avant que sa requête soit résolue et envoyée. Écrivez-le
au-dessus de la ligne de requête, en ligne ou dans un fichier :

```http
### Signed upload
< {%
  const body = request.body.tryGetSubstituted();
  const signature = crypto.hmac.sha256()
    .withTextSecret(request.environment.get("signingKey"))
    .updateWithText(body)
    .digest().toHex();
  request.variables.set("signature", signature);
  request.variables.set("token", jwt.sign({ sub: "ada" }, request.environment.get("signingKey"), { expiresIn: 300 }));
%}
POST https://api.example.com/upload
X-Signature: {{signature}}
Authorization: Bearer {{token}}
Content-Type: application/json

{ "name": "report", "size": {{size}} }
```

Un script de pré-requête dispose de `client` (comme dans un gestionnaire), de `request` (`url`, `headers`
et `body` avec `tryGetSubstituted()` pour la requête telle qu’elle est résolue
avant le script et `getRaw()` telle qu’écrite, `method`, `environment.get`,
`variables.get`) et de :

| Fonction | Ce qu’elle fait |
| --- | --- |
| `request.variables.set(name, value)` | Une variable pour cette requête seulement, utilisée sous la forme `{{name}}`. Elle l’emporte sur toutes les autres variables, y compris les lignes `@name = value` du fichier |
| `crypto.sha256()`, `crypto.md5()`, `crypto.sha1()`, `crypto.sha384()`, `crypto.sha512()`, `crypto.sha3("256")` | Un hachage : `.updateWithText(text)`, `.updateWithHex(hex)` ou `.updateWithBase64(text)`, puis `.digest().toHex()` ou `.digest().toBase64(urlSafe)` |
| `crypto.hmac.sha256()` (et les autres) | Un HMAC : d’abord `.withTextSecret(secret)`, `.withHexSecret(hex)` ou `.withBase64Secret(text)`, puis comme un hachage |
| `jwt.sign(payload, key, options)` / `jwt.verify(token, key, options)` / `jwt.decode(token)` | Des JSON Web Tokens avec un secret (HS256/384/512) ou une clé PEM (algorithmes RS, PS et ES) ; les options comprennent `algorithm`, `expiresIn`, `audience`, `issuer`, `subject` |

`crypto` et `jwt` fonctionnent aussi dans les gestionnaires de réponses. Si un script de pré-requête ne peut pas
s’exécuter (un dossier non approuvé, pas de Node.js, une erreur, un délai dépassé), sa requête n’est
**pas envoyée**, et la vue de la réponse s’ouvre sur une carte **Le script de pré-requête n’a pas été
exécuté** qui dit pourquoi (voir [Quand une requête échoue](/docs/http-client-responses#when-a-request-fails)) ;
les autres requêtes d’un Tout exécuter s’exécutent quand même. Un script qui s’est arrêté sur une erreur
l’affiche dans l’onglet Tests, sous **Erreur du script de pré-requête** ; le bouton
**Afficher la sortie du script** de la carte l’ouvre. `client.exit()` termine le script et
envoie la requête.

## Déboguer les scripts

**HTTP : Déboguer la requête au curseur** (`http.debugRequest`) envoie la requête au
curseur avec ses scripts de pré-requête et ses gestionnaires de réponses sous le
[débogueur JavaScript](/docs/javascript-typescript#debugging). C’est aussi **Déboguer la requête** dans
le menu contextuel d’un fichier `.http`, et ce que fait Déboguer dans un fichier `.http`. Un
script s’arrête à ses points d’arrêt avec la pile d’appels, les variables, les espions et le
pas à pas de toute session JavaScript. Quand vous continuez, la requête se poursuit.

- Posez des points d’arrêt sur les lignes d’un bloc `{% %}` dans le fichier `.http` lui-même,
  ou dans un fichier de script `./check.js`. Ailleurs dans un fichier `.http`, il n’y a
  rien où s’arrêter, donc aucun point d’arrêt n’y est posé.
- Il faut le débogage JavaScript, comme pour un fichier `.js` :
  [installez vscode-js-debug](/docs/debugging-adapters#installing-adapters), et laissez
  **Activer le débogage (DAP)** activé dans **Paramètres → Débogage** (il l’est par défaut).
- Un script en pause n’est pas arrêté par le délai des scripts. Si le débogueur ne s’est pas
  attaché au bout de 30 secondes, le script est arrêté.
- **Redémarrer** ne renvoie pas la requête ; relancez Déboguer la requête.
- Le script s’exécute comme d’habitude : seulement depuis un dossier approuvé, sans vos
  variables d’environnement, sous le modèle de permissions de Node. L’inspecteur de Node n’est
  autorisé que pour Déboguer la requête, sur un port aléatoire de cette machine. Node peut
  laisser entrer un débogueur sous son modèle de permissions à partir de Node.js 24.12 ; avec un
  Node plus ancien, un script en cours de débogage s’exécute sans le modèle de permissions, et
  la console de débogage, la barre d’état et les avertissements de la réponse le signalent.

## Variables de session

Ce que `client.global.set` ou `@capture` conserve est utilisé par les requêtes ultérieures sous la forme
`{{name}}` : par les requêtes suivantes d’un **Tout exécuter**, ou quand vous les exécutez une
par une, tant que le fichier est ouvert. Cela l’emporte sur une variable
d’environnement du même nom, et une ligne `@name = value` du fichier l’emporte
sur cela. Sa valeur est envoyée telle quelle : un `{{…}}` à l’intérieur n’est pas
rempli. Les variables de session sont effacées quand vous choisissez un autre environnement ou
fermez le fichier. Un `{{name}}` que le fichier définit ainsi (avec `@capture`, ou avec
`client.global.set` ou `request.variables.set` dans un script en ligne ou un fichier
de script que le fichier exécute) n’est pas souligné comme non résolu. Après avoir modifié un fichier
de script, les soulignements se mettent à jour la prochaine fois que le fichier `.http` est vérifié : quand
vous le modifiez ou choisissez un autre environnement.

`client.global.headers.set(name, value)` ajoute un en-tête aux requêtes qui
suivent, et à sa propre requête quand c’est un script de pré-requête qui le définit. Un en-tête
du même nom propre à une requête l’emporte, un en-tête `Host` n’est jamais défini, et
`client.global.headers.clear(name)` en supprime un. Les en-têtes globaux sont effacés avec
les variables de session.

## Ce qu’un gestionnaire peut faire

Les gestionnaires et les scripts de pré-requête sont du code venu avec le dossier, donc ils
ne s’exécutent que depuis un dossier **approuvé** : Editora demande une fois par exécution, avec **Annuler** comme
bouton par défaut, et la réponse est la même approbation qu’utilisent les
[secrets](/docs/http-client#secrets-and-trusted-folders) et les scripts de build. Dans un dossier que vous
n’approuvez pas, les gestionnaires sont ignorés avec un avertissement tandis que `@assert` et `@capture`
s’exécutent toujours, et une requête avec un script de pré-requête n’est pas envoyée. Un fichier de script
doit lui aussi se trouver dans un dossier approuvé, et faire au plus 1 Mo.

Node.js est démarré sans vos variables d’environnement, donc un gestionnaire ne peut pas lire un
jeton dans `process.env`. À partir de Node.js 20, il s’exécute sous le modèle de permissions
de Node : il ne peut ni écrire de fichiers, ni lancer de processus, ni utiliser de worker threads. Une valeur que la
requête a lue depuis `$processEnv`, `$env` ou `$dotenv` arrive masquée au gestionnaire.
Un script **peut** faire des requêtes réseau. Il est arrêté au bout de 10 secondes. Les scripts
d’un fichier distant (SFTP) ne s’exécutent pas.

Les scripts ne voient jamais les secrets : `request.environment.get` renvoie les valeurs d’environnement
telles qu’écrites, donc `{{$dotenv KEY}}` reste ce texte. Gardez une clé de signature dans
`http-client.private.env.json` sous forme de valeur simple. Une valeur qu’un script définit est envoyée telle
quelle, jamais remplie, donc un script ne peut pas faire lire `$env` ou
`$dotenv` à une requête. Quand une requête qui lit un secret va vers un hôte construit à partir de la
valeur d’un script (ou de celle d’une réponse antérieure), la demande concernant les secrets indique que l’hôte est
choisi par une réponse antérieure ou par un script.

**Paramètres → Web** désactive les scripts, choisit le Node.js à utiliser et règle le
délai. Laissé vide, les scripts s’exécutent sur le même Node.js qu’Exécuter : le
`.nvmrc` ou le `.node-version` d’un projet, puis le paramètre **Node.js**, puis `node` dans le
`PATH` (voir [Quel Node.js s’exécute](/docs/javascript-typescript#running)). Une ligne Détecté
sous **Node.js pour les scripts HTTP** indique si ce node est présent (*node : trouvé
(/usr/bin/node)* ou *node : introuvable*), et les lignes des scripts sont grisées tant que
le client HTTP ou ses scripts sont désactivés. Le
[Doctor](/docs/doctor) indique quel Node.js les exécute et si le modèle de permissions
est activé.

---
title: Exécution des requêtes et réponses
description: "Exécuter une requête ou un fichier, les résultats sur les lignes de requête, la vue de la réponse, les requêtes en échec, les résultats de Tout exécuter et l’historique des requêtes."
source: 15b148cf72ec
---

Fait partie du [Client HTTP](/docs/http-client).

| Action | Commande | Touche Emacs | Autres claviers |
| --- | --- | --- | --- |
| Exécuter la requête au curseur | `http.runRequest` | `C-c C-c` (ou le ▶ de la marge) | CUA, Sublime Text, VS Code, IntelliJ : Ctrl+Alt+R |
| Exécuter toutes les requêtes du fichier | `http.runFile` | `C-c C-r` | CUA, Sublime Text, VS Code, IntelliJ : Ctrl+Alt+Shift+Enter |
| Annuler la requête en cours | `http.cancelRequest` | `C-c C-k` | CUA, Sublime Text, VS Code, IntelliJ : Ctrl+Alt+K |
| Sélectionner l’environnement | `http.selectEnvironment` | (palette, pastille Env. ou barre d’état) | — |
| Afficher ou masquer les résultats après les lignes de requête | `http.toggleInlineResults` | (palette) | — |
| Copier la requête en commande curl | `http.copyAsCurl` | (icône Copier en cURL) | — |
| Transformer une commande curl du presse-papiers en requête | `http.importCurl` | (palette) | — |
| Ouvrir le corps de la réponse dans son propre onglet | `http.openResponseInTab` | (icône Ouvrir dans un onglet) | — |

La colonne **Touche Emacs** correspond au clavier Emacs par défaut ; **Autres claviers** donne
les raccourcis qu’associent les claviers CUA, Sublime Text, VS Code et IntelliJ IDEA (— quand
aucun ne le fait). Sur macOS, ils utilisent surtout ⌘ à la place de Ctrl ; la
[référence des raccourcis](/keybindings) liste tous les claviers.

![Un fichier .http avec une requête GET et son gestionnaire de réponse, et le panneau de réponse à côté : un bouton Exécuter, une pastille de statut 200 OK, le sélecteur de réponse, les onglets Corps, En-têtes, Requête et Notes, et le corps JSON mis en forme](/screenshots/docs/http-response.png "Exécuter une requête : la réponse s’ouvre à côté du fichier.")

Dans les autres claviers, Exécuter la requête est `Ctrl+Alt+R`, Tout exécuter est
`Ctrl+Alt+Shift+Enter` et Annuler est `Ctrl+Alt+K` (`Option+Cmd+R`,
`Option+Cmd+Shift+Enter` et `Option+Cmd+K` sur macOS dans les claviers CUA, Sublime et VS
Code). Le curseur peut être n’importe où dans la section d’une requête, sa
ligne `###` comprise. **Exécuter le fichier** et le menu contextuel de l’éditeur sur un fichier `.http`
exécutent aussi ses requêtes. Pendant qu’une requête s’exécute, son ▶ devient un ■ ; cliquez dessus
pour l’annuler.

Un fichier `.http` n’a pas besoin d’être enregistré pour envoyer des requêtes. Un fichier sans titre utilise
les fichiers d’environnement du projet, et ses réponses sont conservées quand vous l’enregistrez. Une
requête qui a besoin du dossier du fichier (un fichier de corps, une cible `>>`, `$dotenv`) n’est
pas envoyée tant que le fichier n’est pas enregistré. Les requêtes d’un fichier distant (SFTP) ne peuvent pas encore s’exécuter
depuis cette machine ; Editora le signale au lieu de les envoyer.

La réponse apparaît comme l’**aperçu** propre du fichier `.http`, dans la même
vue Éditeur / Scindé / Aperçu qu’utilisent tous les autres types de fichiers riches, donc la réponse
se trouve à côté de la requête qui l’a produite. Exécuter une requête depuis le ▶ de la marge
ouvre automatiquement la vue scindée, et le mode d’affichage est retenu par fichier. Changez de
vue avec `view.togglePreview` et `view.toggleSplitPreview`, ou le bouton flottant
à 3 modes en haut à droite. Escape dans la vue de la réponse revient à
l’éditeur, et le corps, les en-têtes et le texte de Requête répondent aux touches de déplacement
et de copie de votre clavier (`M-w`, `C-n`, `M->` dans Emacs).

## Résultats sur les lignes de requête

Après l’exécution d’une requête, sa ligne de méthode et d’URL montre comment elle s’est passée, après le
texte : `200 OK · 83 ms · ✗ 1 of 3 tests`, `404 Not Found · 1 ms`,
`Connection refused` ou `Not sent`. Le statut est dans la couleur du résultat,
les tests en échec et les erreurs de script sont en rouge, et les tests réussis s’affichent discrètement
(`✓ 3 tests`). Le ▶ de la marge prend aussi la couleur du résultat : ambre pour un
4xx, rouge pour un 5xx, un échec ou des tests en échec, et la couleur d’accent pour un 3xx ;
un succès garde le ▶ vert.

- Cliquez sur un résultat pour afficher cette réponse (une vue Éditeur passe en Scindé) ;
  survolez-le pour voir quand il s’est exécuté.
- Le texte est dessiné après la ligne, jamais ajouté à elle : il n’est pas copié,
  recherché, enregistré ni annulé.
- Les résultats viennent de l’[historique](#history) du fichier, donc ils reviennent quand
  vous rouvrez le fichier. Un résultat reste tant que la ligne de méthode et d’URL se lit comme
  au moment où la requête s’est exécutée ; modifiez cette ligne et le résultat disparaît. Modifier les
  en-têtes ou le corps le conserve.
- Une requête annulée laisse le résultat précédent, puisqu’elle n’est pas conservée dans
  l’historique.

**Afficher les résultats après chaque ligne de requête**, dans la section Client HTTP de
**Paramètres → Web**, les désactive (activé par défaut), de même que
**HTTP : Afficher/masquer les résultats après les lignes de requête**.

## La vue de la réponse

La vue de la réponse a une ligne d’en-tête, une rangée d’onglets et le contenu de l’onglet.

**La ligne d’en-tête** contient **Exécuter**, avec la touche Exécuter à côté, puis le statut
sous forme de pastille colorée (`200 OK`), la durée et la taille (`32 ms · 44 B`),
l’environnement dans lequel la requête a été envoyée, et le sélecteur **Historique**. Survolez le
statut pour voir la ligne de statut complète et quand la requête a été envoyée. **Exécuter** renvoie
la requête dont provient la réponse affichée, retrouvée par son nom (ou sa
méthode et son URL) même si le fichier a changé depuis ; il devient **Annuler** pendant
qu’une requête s’exécute.

**Les onglets** sont :

| Onglet | Ce qu’il affiche |
| --- | --- |
| **Corps** | Le corps de la réponse (l’onglet par défaut) |
| **En-têtes** | Le protocole et le statut (`HTTP/2 200 OK`), puis les en-têtes sous forme de tableau nom et valeur, avec leur nombre sur l’onglet |
| **Tests** | Les [tests](/docs/http-client-scripts) de la requête, le journal des scripts et toute erreur ; le compteur indique les réussis sur le total, en rouge quand l’un a échoué |
| **Requête** | La requête telle qu’envoyée, variables remplies, et l’adresse à laquelle une redirection a abouti |
| **Notes** | Les avertissements (variables non résolues, scripts ignorés, en-têtes qui n’ont pas pu être envoyés, une redirection vers un autre hôte qui portait des en-têtes personnalisés) et les fichiers que `>>` a écrits ; le compteur est ambre quand il y a un avertissement |

En-têtes, Tests et Notes ne s’affichent que lorsqu’ils contiennent quelque chose. Une exécution
s’ouvre sur **Tests** quand un test ou un script a échoué, et sur **Corps** quand la
requête n’a pas reçu de réponse ; les avertissements ne changent jamais d’onglet. Sinon, un onglet que vous avez choisi
reste d’une exécution à l’autre tant que la réponse l’a. Les touches fléchées, Home et End passent
d’un onglet à l’autre. Dans le tableau En-têtes, faites un clic droit pour copier une valeur, un en-tête ou tous
les en-têtes ; la touche de copie copie les lignes sélectionnées (`http.copyHeaderValue`,
`http.copyAllHeaders`).

**Les actions** se trouvent au bout de la rangée d’onglets sous forme d’icônes : **Retour à la ligne** (longues lignes
du corps, `http.toggleResponseWrap` ; l’onglet Requête revient toujours à la ligne), **Copier en cURL**, **Ouvrir dans un onglet** et
**Enregistrer la réponse**. Leurs infobulles affichent leurs touches. **Effacer** est dans le menu
**⋯**. Dans un panneau étroit, le sélecteur Historique se rétrécit d’abord, puis la durée et la taille
se masquent, puis Historique passe sur une deuxième ligne ; les icônes se replient dans le menu ⋯, et
enfin les onglets n’affichent plus que leurs compteurs.

**Le corps** est décodé de gzip ou deflate et mis en forme selon son type :

- Le JSON est mis en forme avec une indentation de 2 espaces, un champ ou un élément de tableau par
  ligne (`"id": 42`), et `[]` / `{}` pour les vides. Le NDJSON affiche une valeur par
  ligne, et **Enregistrer la réponse** et **Ouvrir dans un onglet** donnent à un corps envoyé en
  `application/x-ndjson` l’extension `.jsonl`, pour qu’il s’ouvre en
  [JSON Lines](/docs/languages#supported-languages).
- Le HTML sur une ligne est indenté, un élément de bloc par ligne, le texte en ligne restant
  sur la ligne de son bloc (`<h1>Not Found</h1>`). `pre`, `script`, `style` et
  les commentaires sont conservés à l’identique ; le HTML que le serveur a déjà indenté est laissé tel quel.
- Le XML sur une ligne est indenté.
- Une image s’affiche comme une image, avec une légende (`PNG · 160 × 160 · 858 B`), un
  damier sous les pixels transparents, et **Ajuster** / **100 %**
  (`http.imageFit`, `http.imageActualSize`). Ajuster, le choix par défaut, ne fait jamais que
  réduire une image.
- Les autres corps binaires sont résumés.

La mise en forme ne vaut que pour la vue : **Enregistrer la réponse** et **Ouvrir dans un onglet** ont le
corps exactement tel que reçu. Les réponses de plus de 50 Mo sont tronquées, et la vue le signale.

**Copier en cURL** produit une commande pour bash ou zsh qu’on peut coller sans risque et qui
reproduit ce qui a été envoyé, y compris les fichiers de corps, les formulaires, l’authentification Digest et les
redirections, les types des parties multipart et la version HTTP, aussi pour une réponse
restaurée depuis l’historique. **Importer cURL** lit une commande curl dans le presse-papiers
(le « Copy as cURL » d’un navigateur, `curl.exe` ou une ligne `$ curl` d’un README) et la place dans le fichier `.http` actif, ou dans un nouvel onglet quand
aucun fichier `.http` n’est actif ; les lignes de corps que le format n’enverrait pas (à partir d’une ligne `>`,
`<>` ou `###`) deviennent des commentaires, donc une commande collée n’ajoute jamais de
gestionnaire. **Enregistrer la réponse** écrit le corps exactement tel que
reçu (une image s’enregistre en tant qu’image) ; le texte du statut et des en-têtes est le
second choix de la boîte de dialogue.

## Avant, pendant et après une exécution

- **Avant la première exécution**, et après **Effacer**, l’onglet Corps indique ce qu’Exécuter va
  envoyer (« Exécuter enverra **Get a user** », la requête au curseur), affiche la touche
  Exécuter, et liste les requêtes du fichier. Cliquez sur l’une d’elles, ou placez-vous dessus et appuyez sur Enter,
  pour l’exécuter.
- **Pendant qu’une requête s’exécute**, le statut affiche « Envoi de Get a user… 1.2 s »
  (« Envoi de 3 sur 10 : … » lors d’un Tout exécuter), avec une fine ligne de progression sous la
  ligne d’en-tête. L’onglet Corps affiche une ligne **Précédente** (« Précédente : 200 OK ·
  16:42:31 · Get a user ») au lieu de l’ancien corps ; cliquez dessus pour voir cette réponse.
- **Après Annuler**, le statut affiche « Annulé après 4.2 s », la ligne Précédente
  revient, et l’historique montre cette réponse sélectionnée.
- **Pendant qu’une demande d’approbation attend** (pour des [secrets](/docs/http-client#secrets-and-trusted-folders) ou
  des [scripts](/docs/http-client-scripts#what-a-handler-may-do)), le panneau affiche « En attente de votre réponse… »,
  sans chronomètre : rien n’a encore été envoyé, et le temps démarre quand vous répondez.
  Annuler pendant que la demande est ouverte revient à ce qui était affiché avant.

## Quand une requête échoue

Une requête qui n’a pas reçu de réponse s’ouvre sur l’onglet Corps avec une carte :

- un titre qui nomme ce qui n’a pas fonctionné : **Connexion refusée**, **Hôte introuvable**,
  **Hôte injoignable**, **Délai dépassé**, **Problème de certificat**, **Échec de la
  connexion sécurisée**, **Connexion fermée**, **Pas un serveur HTTP**, **URL non
  valide**, **Non envoyée** ou **Le script de pré-requête n’a pas été exécuté** ;
- l’explication, sous forme d’une phrase que vous pouvez sélectionner et copier, comme
  « Connexion refusée — un serveur écoute-t-il sur … ? » ;
- **Exécuter à nouveau** et **Copier en cURL** (désactivé pour une requête qui n’a jamais été envoyée),
  plus **Afficher la sortie du script** quand un script de pré-requête n’a pas été exécuté.

## Résultats de Tout exécuter

Après un Tout exécuter, une liste de ses requêtes se place entre la ligne d’en-tête et les
onglets.

- **La ligne de titre** donne le résultat sous forme de pastille colorée (« 3 sur 10 en échec »,
  « Les 10 ont réussi », « Annulé · 2 sur 4 exécutées »), « des tests ont échoué dans 2 requêtes » en
  rouge quand c’est le cas, et la durée de l’exécution. **Échecs seulement** garde les
  requêtes qui ont échoué, n’ont pas été envoyées ou ont eu un test en échec
  (`http.toggleOnlyFailures`), et le chevron replie la liste.
- **Chaque ligne** affiche le statut (le code, « échec » ou « non envoyée »), le
  nom de la requête avec sa méthode et son chemin, sa durée, et ses tests (`✗ 2/3`,
  `✓ 3` ou `—`).
- **Sélectionner une ligne** affiche cette réponse dans les onglets. La première requête
  en échec, sinon la première dont les tests ont échoué, est sélectionnée à la fin de l’exécution.
  Enter ou un double-clic va à la requête dans l’éditeur ; faites un clic droit pour
  **Exécuter de nouveau**, **Copier en cURL** ou **Aller à la requête**
  (`http.runSelectedAgain`, `http.goToSelectedRequest`).

La liste occupe au plus environ 40 % du panneau et défile d’elle-même. Elle
disparaît à l’exécution suivante et sur **Effacer**. Un Tout exécuter annulé garde et liste les
requêtes qui s’étaient terminées.

## Historique

Le sélecteur **Historique** de la ligne d’en-tête contient les réponses récentes du fichier,
chacune avec le nom de sa requête et son heure. Les 10 dernières sont enregistrées dans le dossier de configuration
d’Editora et reviennent quand vous rouvrez le fichier. Les corps enregistrés sont plafonnés à 1 Mo,
et les valeurs des en-têtes d’identification (Authorization, cookies, et les en-têtes nommés
comme des jetons, des secrets, des clés d’API et des mots de passe) sont masquées, de même que toute valeur qu’une
exécution a lue depuis `$processEnv`, `$env` ou `$dotenv`. Une requête marquée
`# @no-log` n’est jamais enregistrée. **HTTP : Afficher l’historique des réponses…**
(`http.showHistory`) ouvre le sélecteur au clavier, et **HTTP : Relancer la requête
affichée** (`http.runShownAgain`) envoie la requête de la réponse passée
affichée. **Effacer**, dans le menu ⋯ (`http.clearHistory`), vide l’historique
du fichier, copie enregistrée comprise. L’historique suit un fichier renommé ou déplacé, est
supprimé avec un fichier supprimé, et est partagé par toutes les fenêtres qui affichent le fichier.
**Exporter la configuration** ne l’inclut que si vous cochez « Inclure l’historique des réponses
HTTP ».

Les cookies durent le temps d’une exécution : Tout exécuter les partage entre ses requêtes, et une
requête exécutée seule démarre sans aucun.

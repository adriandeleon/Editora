---
title: Synchronisation des paramètres
description: "Gardez vos extraits, abréviations, modèles, votre dictionnaire personnel et vos raccourcis identiques sur chaque ordinateur, grâce à un dépôt Git privé qui vous appartient."
source: 10f8ed2b8623
---

La synchronisation des paramètres garde cinq sortes de données personnelles identiques sur chaque ordinateur où vous
utilisez Editora. Les données transitent par un **dépôt Git qui vous appartient** ; il n’y a
ni compte Editora ni serveur Editora. Elle est **désactivée par défaut**.

## Ce qui est synchronisé

| Données | Fichier dans le [dossier de configuration](/docs/configuration) |
| --- | --- |
| Extraits | `snippets/<language>.json` |
| Abréviations | `abbreviations.json` |
| Modèles | `templates/<id>.json` |
| Dictionnaire personnel | `dictionary.txt` |
| Raccourcis | une partie de `settings.json` ; `keybindings.json` dans le dépôt |

Chacun des cinq a son propre interrupteur sous **Éléments à synchroniser**, si bien que vous pouvez en laisser
un de côté.

Rien d’autre n’est synchronisé. Vos autres préférences de `settings.json` (y compris
les raccourcis clavier que vous utilisez), les macros, les thèmes, les extensions et l’état de session restent sur
l’ordinateur où ils ont été créés. La carte **Éléments à synchroniser** le dit aussi.

### Raccourcis

**Raccourcis** synchronise les raccourcis que vous avez modifiés sur la
[page Raccourcis clavier](/docs/keymaps#rebinding-commands) : chaque redéfinition, chaque raccourci
que vous avez retiré et chaque réinitialisation. Cela couvre les modifications que vous avez faites dans **tous les
styles de raccourcis** : Editora en garde un ensemble par style pour tous les systèmes, si bien qu’une combinaison que vous
modifiez sur un Mac est modifiée aussi sous Linux et Windows (Ctrl sur l’un est Cmd sur
l’autre dans les styles qui ont une forme macOS). Un `keybindings.json` de cette version
n’est pas lu par un Editora plus ancien.

Le style de raccourcis qu’utilise un ordinateur est son propre choix et n’est pas synchronisé. Un ordinateur
qui utilise un autre style garde, par exemple, vos modifications du style Emacs, et les utilise
quand vous le passez à Emacs.

Un raccourci pour une macro, un outil externe ou une configuration d’exécution est synchronisé
comme les autres, mais la macro, l’outil ou la configuration d’exécution elle-même ne l’est pas. Sur un
ordinateur qui ne l’a pas, le raccourci ne fait rien.

## Mise en place

Il vous faut `git` installé et un dépôt Git vide ou déjà
utilisé pour la synchronisation par un autre de vos ordinateurs. Utilisez un dépôt **privé** :
les extraits et les modèles peuvent contenir du texte privé.

1. Ouvrez **Paramètres → Synchronisation**, ou lancez **Synchronisation des paramètres : Configurer…** (`sync.setup`).
2. Collez l’URL du dépôt dans **Dépôt**, par exemple
   `git@github.com:you/editora-sync.git`, et vérifiez la **Branche**.
   Quand la [CLI GitHub](/docs/github) est installée et connectée, **Créer sur
   GitHub…** demande un nom, crée un dépôt privé et remplit
   l’URL.
3. Cliquez sur **Connecter**.

![La page Synchronisation de la fenêtre Paramètres : un champ d’URL Dépôt, un champ Branche avec un bouton Connecter, une ligne État indiquant Non connecté avec les boutons Synchroniser maintenant et Ouvrir le dossier de synchronisation, et les premiers interrupteurs d’Éléments à synchroniser pour les extraits, les abréviations, les modèles et le dictionnaire personnel](/screenshots/docs/settings-sync.png "Paramètres → Synchronisation avant la connexion.")

Le champ **Dépôt** n’accepte pas d’URL contenant un mot de passe ou un jeton
(`https://me:TOKEN@host/…`, ou un jeton utilisé comme nom d’utilisateur) : le champ devient
rouge, dit pourquoi, et rien n’est enregistré. Une telle URL serait stockée en clair dans vos
paramètres. Connectez-vous plutôt via un assistant d’identifiants Git (pour GitHub,
`gh auth setup-git`), ou utilisez une URL SSH. Un nom de **Branche** que Git
refuserait, comme `a..b`, rend ce champ rouge de la même façon et n’est pas enregistré.

Connecter examine le dépôt avant que quoi que ce soit change. S’il contient déjà des
données, une boîte de dialogue indique combien d’entrées arriveraient sur cet ordinateur, combien
cet ordinateur en enverrait, et combien diffèrent des deux côtés. Rien n’est supprimé d’un côté
ni de l’autre par la connexion. Pendant l’examen, **Annuler** arrête l’attente ; rien ne
change d’un côté ni de l’autre.

Si Connecter ne peut pas aboutir (le dépôt ou la branche est absent, le dépôt
est injoignable, ou GitHub signale une erreur), la ligne **État** dit pourquoi. La
raison y reste jusqu’à ce que vous modifiiez le dépôt, réessayiez ou vous déconnectiez.

Répétez les mêmes étapes sur chacun de vos autres ordinateurs, avec la même URL.
**Déconnecter** arrête la synchronisation sur cet ordinateur et laisse le dépôt et
vos fichiers locaux tels quels.

## Quand la synchronisation a lieu

Avec **Synchroniser automatiquement** activé, Editora synchronise :

- quelques secondes après le démarrage,
- environ une demi-minute après que vous modifiez un extrait, une abréviation, un modèle,
  le dictionnaire ou un raccourci (une redéfinition, une réinitialisation ou un changement de style de raccourcis), et
- à l’intervalle défini sur la page (15 minutes par défaut), tant qu’une fenêtre
  d’Editora a le focus.

**Synchronisation des paramètres : Synchroniser maintenant** (`sync.now`) et le bouton **Synchroniser maintenant** en lancent une à la
demande. Un fichier que vous modifiez à la main dans le dossier de configuration est pris en compte par la prochaine
synchronisation programmée.

Pendant une synchronisation, **Annuler** sur la page Synchronisation l’arrête, jusqu’au moment où elle
commence à écrire les fichiers fusionnés sur cet ordinateur. Une synchronisation annulée ne change
rien ici, et la suivante repart de zéro. Une fois que l’écriture des fichiers a commencé,
c’est trop tard : la page le dit et la synchronisation se termine.

La ligne **État** commence par une pastille :

- verte **Connecté**, avec le moment de la dernière synchronisation (*synchronisé il y a 5 min*, ou *pas
  encore synchronisé*) ;
- orange **Non connecté** : la synchronisation n’est pas configurée ou est désactivée, un autre
  Editora sur le même dossier de configuration s’en charge, ou le dépôt était
  injoignable et la prochaine synchronisation réessaiera d’elle-même ;
- rouge **La synchronisation échoue** : elle a besoin de vous, par exemple parce que la connexion a été
  refusée, que le dépôt n’existe pas, que `git` manque, ou qu’une suppression importante
  attend **Synchroniser quand même**.

Pendant une synchronisation, la pastille ajoute *synchronisation…*. La ligne en dessous donne la
raison de l’échec d’une synchronisation, ou ce qu’a fait la dernière, par exemple « 3 reçus,
1 envoyé ». Les modifications qui arrivent sont appliquées à toutes les fenêtres ouvertes sans
redémarrage.

## Fusion des modifications

Les modifications se fusionnent **entrée par entrée**, pas fichier par fichier : un extrait, une
abréviation, un mot du dictionnaire, un raccourci. Deux ordinateurs qui ont chacun ajouté un
extrait au même langage se retrouvent tous deux avec les deux, et deux ordinateurs qui ont chacun
redéfini une commande différente gardent tous deux les deux redéfinitions. Un modèle est fusionné comme un
fichier entier.

Quand la **même entrée** a été modifiée sur deux ordinateurs, l’ordinateur qui synchronise
garde sa propre version. L’autre version n’est pas perdue : elle reste dans
l’historique Git du dépôt. La ligne d’état nomme les entrées concernées.

Un fichier illisible d’un côté ou de l’autre, ou écrit par un Editora plus récent,
est laissé tel quel des deux côtés et nommé dans la ligne d’état.

Une synchronisation qui supprimerait plus de la moitié d’une catégorie contenant dix entrées ou plus
s’arrête et demande d’abord : la page Synchronisation affiche **Synchroniser quand même**. Cela évite qu’un
fichier endommagé sur un ordinateur vide les autres.

## Sauvegardes

Avant qu’une synchronisation remplace ou supprime un fichier de votre dossier de configuration, elle copie ce
fichier dans `sync/backups/<timestamp>/` du dossier de configuration. Les raccourcis qu’elle remplace
y sont enregistrés sous `keybindings.json`. Les dix derniers ensembles sont
conservés. **Ouvrir le dossier de synchronisation** sur la page Synchronisation ouvre le dossier.

## Identifiants et échecs

Editora se connecte au dépôt avec **vos propres identifiants Git ou votre clé
SSH**, les mêmes que ceux qu’utilise `git` dans un terminal, et n’en stocke aucun.

Quand l’URL de dépôt enregistrée contient un mot de passe ou un jeton, par exemple une URL
écrite à la main dans `settings.json`, la page Synchronisation affiche un avertissement au-dessus du
dépôt avec deux boutons. **Retirer de l’URL** enregistre l’URL sans le
secret ; la synchronisation suivante se connecte avec votre assistant d’identifiants ou votre clé SSH, alors configurez-en
un d’abord. **Garder pour l’instant** masque l’avertissement jusqu’au prochain démarrage d’Editora.
**Exporter la configuration…** laisse toujours un tel secret hors de l’archive.

Avec plusieurs comptes dans la [CLI GitHub](/docs/github) (un compte personnel et un
compte professionnel, entre lesquels vous basculez avec `gh auth switch`), la synchronisation ne dépend pas de celui
qui est actif. Elle détermine lequel de vos comptes `gh` peut lire le
dépôt, retient le nom de ce compte sur cet ordinateur et se connecte avec lui
dès lors ; la ligne **État** de Paramètres → Synchronisation nomme le compte. Cela
s’applique à un dépôt `https://` sur un hôte auquel `gh` est connecté. Une URL SSH
ou un autre assistant d’identifiants se connecte comme le fait votre `git`. Dans tous les cas, Git
demande le jeton à `gh`, et Editora ne le voit ni ne le stocke jamais.

Une configuration Git qui réécrit l’URL du dépôt (une règle insteadOf, par
exemple une qui transforme les URL HTTPS de GitHub en URL SSH) n’affecte pas la synchronisation :
le dépôt est reconnu par l’URL que vous avez saisie.

Une synchronisation automatique ne demande jamais de mot de passe ni de phrase secrète et n’ouvre jamais de
boîte de dialogue. Si elle échoue, la raison apparaît une fois dans la barre d’état et un
segment **Sync ⚠** y reste jusqu’à ce qu’une synchronisation réussisse ; un clic dessus ouvre
Paramètres → Synchronisation. Une synchronisation que vous lancez vous-même avec Synchroniser maintenant peut utiliser votre assistant
d’identifiants Git.

Si une synchronisation ne peut pas joindre le dépôt, rien ne change localement et la synchronisation
suivante réessaie. Une synchronisation interrompue en cours de route est refaite entièrement par la
suivante.

Quand deux processus Editora partagent un même dossier de configuration (voir
[`--new-instance`](/docs/cli#one-editor-not-two)), seul le premier synchronise.

## Commandes

| Action | Commande | Touche par défaut |
| --- | --- | --- |
| Ouvrir Paramètres sur la page Synchronisation | `sync.setup` | (palette) |
| Synchroniser une fois | `sync.now` | (palette) |
| Activer ou désactiver la synchronisation automatique | `sync.toggleAuto` | (palette) |

## Voir aussi

- [Extraits et modèles](/docs/snippets-templates) et
  [Configuration](/docs/configuration) décrivent les fichiers synchronisés.
- [Clavier et raccourcis](/docs/keymaps) décrit la redéfinition d’une commande.
- **Exporter la configuration…** crée une archive ponctuelle de tout le dossier de
  configuration ; voir [Export et réinitialisation](/docs/configuration#export-and-reset).

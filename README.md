# PerAnkh
<p align="center"><img src="logo.png" width="160" alt="Logo PerAnkh"></p>

*Per-Ânkh*, la « Maison de vie » : dans l'Égypte ancienne, l'atelier des temples où l'on copiait, conservait et lisait les écrits. Le nom réunit la maison (*per*) et le signe de vie (*ânkh*), souvent décrit comme une clé : une maison où les textes anciens retrouvent une voix.

PerAnkh est une application Android de lecture audio et d'annotation d'ouvrages numérisés, développée comme prototype de recherche.

Elle lit à voix haute des livres et des articles anciens, préparés à partir de leurs PDF d'archives (Gallica notamment), et affiche les illustrations du document au moment où la voix lit le passage qu'elles accompagnent. Elle explore une question simple : que devient un ouvrage illustré lorsqu'il passe de la page à l'écoute, et comment garder l'image dans une lecture faite par l'oreille ?

## Fonctionnalités

- **Lecture audio** par la synthèse vocale Google Text-to-Speech, en français, chapitre par chapitre : lecture, pause, reprise, bloc suivant ou précédent, sommaire, retour au bloc en cours.
- **Bibliothèque** : import d'un livre au format JSON, ou d'un ouvrage complet au format ZIP (texte, illustrations, manifeste, PDF source).
- **Illustrations** : les planches, figures, photographies et tableaux extraits du PDF s'affichent à leur place dans le texte. Chaque image s'ouvre en grand et se zoome (jusqu'à quatre fois).
- **Annotation des passages** : on sélectionne un passage pour le surligner et l'annoter d'un commentaire. Les surlignages sont mémorisés et réapparaissent à chaque réouverture du livre ; chaque annotation garde sa citation et sa référence (chapitre, page du PDF, page imprimée).
- **Annotation des illustrations** : toute illustration peut être conservée (bouton « Garder ») et commentée ; elle rejoint les annotations avec ses références de page.
- **Mes annotations** : passages surlignés et illustrations conservées sont réunis, chapitre par chapitre, dans une liste où l'on peut rouvrir une illustration, modifier un commentaire ou supprimer une annotation et son surlignage.
- **Ajouts de l'IA signalés** : les résumés de chapitres et les descriptions d'images rédigés par une IA sont balisés comme tels et peuvent être masqués (bouton « Commentaires »).
- **Accès à Gallica** (BnF) : un bouton ouvre Gallica dans le navigateur du téléphone, pour trouver et télécharger le PDF d'un ouvrage à préparer.

## Préparation des ouvrages

L'application ne lit pas directement un PDF : chaque ouvrage est d'abord préparé en un dossier structuré (texte découpé en blocs, illustrations extraites en haute résolution, manifeste qui relie chaque image aux passages qu'elle accompagne). La méthode et la consigne complète sont décrites dans [PREPARATION.md](PREPARATION.md).

Un ouvrage de démonstration est fourni dans `echantillon-guaita/` : Stanislas de Guaita, *Au seuil du mystère* (Georges Carré, 1890), d'après le PDF de Gallica.

## Contenu du dépôt

- `src/fr/lecteuraudio/app/` : code source Java (aucune bibliothèque externe)
- `AndroidManifest.xml` : déclaration de l'application (Android 5.0 et suivants)
- `construire-gallica.sh` : construction et signature de l'APK
- `creer-cle-et-signer.sh` : création d'une clé de signature
- `echantillon-guaita/` : ouvrage de démonstration
- `exemples/` : fichier JSON de test minimal

## Construction

L'application est développée et compilée entièrement sur un téléphone Android, dans Termux, sans Android Studio ni Gradle : `aapt2`, `javac`, `d8` (R8) et `apksigner`. Pour la construire, il faut ajouter deux éléments que le dépôt ne contient pas : `sdk/android-9/android.jar` et `outils/r8.jar`. La clé de signature et son mot de passe ne sont pas fournis : chaque personne crée la sienne avec `creer-cle-et-signer.sh`.

## État

Prototype en cours de développement. Prochaines étapes : collecter et exporter les illustrations avec leur référence de page, et préparer d'autres corpus.

## Autrice

Fanny-Elisabeth Georges (Fanny Georges), professeure des universités en sciences de l'information et de la communication, ELICO, Université Lumière Lyon 2.

Code et documentation produits avec l'aide d'assistants d'IA (Claude, Perplexity).

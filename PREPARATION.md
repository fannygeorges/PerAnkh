# Préparer un ouvrage pour le lecteur audio

L'application lit des ouvrages préparés à l'avance à partir de leur PDF d'archives. Cette préparation transforme un scan (souvent un PDF de Gallica, avec une couche de texte issue de la reconnaissance de caractères) en un dossier structuré, prêt à être écouté et regardé.

## Ce que produit la préparation

Un dossier `ouvrage/`, compressé en `.zip`, que l'application importe directement (bouton « Importer un livre ZIP ») :

```text
ouvrage/
├── livre.json            texte complet, découpé en chapitres et en blocs
├── illustrations.json    manifeste : une entrée par illustration
├── illustrations/        images extraites (illustration-001.png, .jpg...)
└── original.pdf          PDF source, tel quel
```

Les deux fichiers JSON sont liés : le champ `fichier` du manifeste donne le chemin de chaque image, et le champ `blocs_associes` renvoie aux blocs de `livre.json` que l'image accompagne. L'application affiche ainsi l'image au moment où la voix lit le passage concerné.

## La chaîne de traitement

1. **Extraction du texte** avec `pdftotext -raw` (Poppler), le mode qui restitue le mieux les textes à notes et à encarts.
2. **Nettoyage pour la voix** : suppression des numéros de page, en-têtes et titres courants ; correction des césures et des erreurs de reconnaissance évidentes, contrôlée sur l'image de la page ; développement des abréviations ; notes, légendes et encadrés lus en place et annoncés.
3. **Découpage** en chapitres réels, puis en blocs de 3 500 caractères au plus, sans jamais couper une phrase.
4. **Alignement des pages** : chaque bloc reçoit sa page PDF et sa page imprimée. La pagination imprimée est vérifiée page par page sur l'image, car l'écart avec le PDF varie (planches hors texte, pages non numérotées). Lorsque le texte a été recomposé, un alignement par programmation dynamique rattache chaque phrase à sa page.
5. **Extraction des illustrations en haute résolution** : les photographies incluses dans le PDF sont extraites telles quelles, sans recompression (`pdfimages -j`) ; les planches, schémas et tableaux sont recadrés dans un rendu de la page à la résolution du scan (`pdftoppm` à 150 ou 200 dpi, recadrage avec Python et Pillow). C'est ce qui permet de zoomer dans l'image sur le téléphone.
6. **Manifeste des illustrations** : légende originale, description et commentaire de l'IA, pages sources, blocs associés, renvois du texte, statut (`verifie` ou `a_verifier`) et incertitudes.
7. **Ajouts de l'IA, toujours délimités** : un résumé au début de chaque chapitre, une description de chaque illustration, un commentaire des tableaux et schémas. Chaque ajout est balisé (« Résumé par Claude ... Fin de résumé ») pour ne jamais se confondre avec le texte de l'ouvrage.

## Avec quelle IA ?

La consigne ci-dessous peut être donnée à n'importe quel assistant d'IA, à une condition : il doit pouvoir **exécuter du code sur le fichier PDF** (extraire les images, rendre les pages, vérifier la pagination sur le scan) et **rendre un fichier ZIP**. Un assistant qui ne fait que lire le texte du PDF ne pourra pas extraire les illustrations en haute résolution ni contrôler la pagination ; il doit alors le dire dans son rapport.

Les ouvrages de démonstration ont été préparés avec **Claude** (Anthropic), avec l'outil d'exécution de code et de création de fichiers activé. C'est l'option recommandée.

## Procédure

1. Télécharger le PDF de l'ouvrage (sur Gallica : bouton « Télécharger », document entier).
2. Ouvrir une conversation avec Claude, joindre le PDF, puis coller la consigne ci-dessous.
3. Récupérer le fichier `.zip` produit et le copier sur le téléphone.
4. Dans l'application : « Importer un livre ZIP », puis choisir le fichier.
5. Lire le rapport final de l'IA et vérifier en priorité les blocs et les illustrations marqués `a_verifier`.

## La consigne

```text
CONSIGNE DE PRÉPARATION D'UN OUVRAGE POUR MON LECTEUR AUDIO ANDROID

Tu prépares un ouvrage (livre ou article) pour mon application Android de lecture audio et d'annotation. Je fournis un PDF source et, si possible, un TXT. Traite l'ouvrage entièrement, en une seule fois, sans échantillon préalable. Ne me demande pas une information déjà présente dans les fichiers. Ne cherche pas d'annotations existantes et ne modifie jamais mes fichiers personnels.

LIVRABLE
Un dossier ouvrage/ compressé en .zip :
- livre.json : texte complet, résumés, références de pages, descriptions des figures ;
- illustrations.json : manifeste des illustrations ;
- illustrations/ : images (illustration-001.png ou .jpg, etc.) ;
- original.pdf : le PDF source, tel quel.
Ne produis pas d'autres fichiers, sauf nécessité réelle.

1. FORMAT DE livre.json (ne change ni les clés ni les types)
{
  "format_version": 1,
  "document": {
    "titre": "...",
    "auteurs": [{"prenom": "...", "nom": "..."}],
    "date_publication": "...",
    "editeur": "...",
    "source_url": "...",
    "fichier_pdf": "original.pdf"
  },
  "chapitres": [
    {
      "id": "chapitre-001",
      "titre": "Titre exact du chapitre",
      "blocs": [
        {
          "id": "chapitre-001-bloc-001",
          "page_pdf": 12,
          "page_imprimee": "7",
          "texte_audio": "...",
          "a_verifier": false
        }
      ]
    }
  ]
}
- Le texte va dans texte_audio.
- page_pdf est un entier compté à partir de 1.
- page_imprimee est une chaîne ; elle reste "" si aucun numéro n'est imprimé sur la page (pages d'ouverture de chapitre, planches, etc.).
- a_verifier est un booléen JSON.
- Les identifiants sont uniques dans tout l'ouvrage (chapitre-003-bloc-012).
- Le JSON doit être valide, en UTF-8, sans bloc vide.

2. STRUCTURE
- Respecte strictement les chapitres réels (table des matières ou intertitres). Ne fusionne pas de chapitres et ne découpe pas un chapitre en plusieurs chapitres. Un chapitre peut être très long.
- Si un texte commence sans intertitre, crée un chapitre « Introduction » et signale-le dans le rapport.
- Dans chaque chapitre, découpe le texte en blocs de 3 500 caractères au maximum. Les blocs commencent et finissent aux frontières de pages du PDF lorsque c'est possible.
- Une page de plus de 3 500 caractères donne plusieurs blocs, qui portent tous le même page_pdf.
- Ne coupe jamais un mot. Ne coupe jamais une phrase au milieu d'un bloc. Quand une phrase continue sur la page suivante, termine-la dans le bloc de la page où elle commence ; page_pdf indique alors la page de début.
- Suis l'ordre logique du texte. Si les pages du PDF ne se suivent pas dans le sens de la lecture (pages inversées, texte qui saute une page), ordonne les blocs selon le sens et signale-le dans le rapport.

3. TEXTE À LIRE
- texte_audio contient le texte réel de l'ouvrage, prêt pour Google Text-to-Speech.
- Supprime les numéros de page, les en-têtes, les pieds de page et les titres courants.
- La voix ne doit jamais lire de numéro de page : n'écris jamais « page », « page suivante », « fin de page », ni aucune transition. Retire du texte lu les renvois du type « (v. page 121) » et conserve-les dans le manifeste.
- Corrige les césures et les erreurs d'OCR évidentes, en t'appuyant sur l'image de la page. Rétablis les fragments de mots perdus en fin de colonne. N'invente aucun passage illisible.
- Ne résume pas et ne modifie pas le contenu.
- Adaptations pour la voix : développe les abréviations (St en Saint, F en francs, i.e. en c'est-à-dire, cf. en voir) ; remplace les tirets d'incise par des virgules ou des parenthèses ; écris les intervalles de dates avec « à » (1930 à 1940) ; translittère l'hébreu, le grec et les symboles ; remplace les signes que la voix ne sait pas lire par leur nom.

4. ÉLÉMENTS HORS DU CORPS DU TEXTE (lus en place, toujours annoncés)
- Notes : intègre chaque note juste après la phrase qui contient l'appel, sous la forme « Note 3 : ... Fin de la note. » Supprime l'appel de note dans le texte.
- Encadrés et textes en petits caractères sans appel : « Encadré : [titre éventuel]. ... Fin de l'encadré. », placés là où ils se trouvent sur la page.
- Documents reproduits (coupure de presse, lettre, etc.) : « Document reproduit : [source, date]. [titre] ... Fin du document reproduit. »
- Légendes : « Légende de la photographie : ... Fin de la légende. » (ou « de la planche », « de la figure »).
- Tableaux : transforme-les en phrases complètes seulement si les lignes, les colonnes et les en-têtes sont fiables ; sinon, décris-les sans transcription linéaire trompeuse.
- Illustrations : insère dans livre.json, à l'endroit où l'illustration apparaît dans le livre, un bloc de type "illustration" qui contient illustration_id (identique à l'id de l'entrée du manifeste), un court texte_audio, page_pdf, page_imprimee et a_verifier. Ne duplique pas la légende, la description ni le commentaire dans ce bloc : ils restent dans illustrations.json.

5. AJOUTS DE CLAUDE (toujours délimités et attribués)
- Résumé : au début de chaque chapitre, dans un bloc distinct, un résumé de 1 500 à 2 000 caractères, neutre et documentaire, avec exactement ces balises :
  Résumé par Claude

  [texte du résumé]

  Fin de résumé
  Ce bloc porte le page_pdf et la page_imprimee de la première page du chapitre.
- Description : pour chaque illustration, une description factuelle de ce qui est visible, placée après la légende : « Description par Claude : ... Fin de la description. »
- Commentaire : pour les tableaux et schémas, un commentaire explicatif qui dit ce que l'élément organise et comment l'écouter, et qui signale les incohérences internes du livre (par exemple entre deux tableaux) : « Commentaire du tableau par Claude : ... Fin du commentaire. »
- Ne présente jamais un ajout de Claude comme un texte original. Ne devine pas le sens d'un symbole que le livre ne permet pas d'établir.
- Marque "a_verifier": true les blocs qui contiennent une description, un commentaire, une transcription de tableau ou une correction incertaine. Les résumés restent à false.

6. ILLUSTRATIONS
- Extrais toutes les illustrations importantes : planches, photographies, figures, schémas, tableaux, documents reproduits.
- Si l'image est incluse dans le PDF, extrais-la directement, sans recompression. Sinon, recadre-la sur un rendu de la page à la résolution du scan, sans retouche, en gardant les petits caractères, les symboles et les orientations.
- Si une image du PDF regroupe plusieurs vues, garde-la entière et décris chaque vue (à gauche, à droite, en haut, en bas). Toute version assemblée ou découpée est signalée comme dérivée.
- Les chemins d'images sont toujours relatifs à la racine du dossier de l'ouvrage (illustrations/illustration-001.png).

7. MANIFESTE illustrations.json
{
  "schema": "manifeste-illustrations",
  "schema_version": 1,
  "ouvrage_id": "auteur-titre-annee",
  "elements": [
    {
      "id": "illustration-001",
      "type": "planche | photographie | figure | schéma | tableau | document",
      "fichier": "illustrations/illustration-001.png",
      "titre_original": "",
      "legende_originale": "",
      "description_claude": "",
      "commentaire_claude": "",
      "transcription": [],
      "pages_sources": [{"page_pdf": 42, "page_imprimee": "28"}],
      "chapitre_id": "chapitre-003",
      "blocs_associes": ["chapitre-003-bloc-012"],
      "numero_original": "",
      "renvoi_original": "",
      "statut": "verifie | a_verifier",
      "incertitudes": []
    }
  ]
}
- La légende originale est transcrite fidèlement ; si tu l'abrèges, signale-le dans incertitudes.
- transcription n'existe que pour les tableaux fiables.
- Les blocs associés ne comprennent jamais le bloc de résumé.
- Conserve tels quels les renvois du texte (« voir planche IV », « v. page 121 »).
- Distingue le lien explicite établi par le livre, le lien matériel ou contextuel, et le rapprochement proposé par Claude ; toute association incertaine va dans incertitudes.

8. PAGINATION
- Vérifie la pagination imprimée sur l'image de chaque page, sans supposer que l'écart avec le PDF reste constant : planches hors texte, pages non numérotées, changements de numérotation.

9. RAPPORT FINAL (court, après la livraison)
1. Fichiers produits.
2. Informations extraites du PDF.
3. Informations manquantes ou incertaines, et choix effectués.
4. Blocs marqués a_verifier.
5. Illustrations extraites, non extraites ou partiellement traitées.
6. Associations illustrations-passages certaines et incertaines.
7. Pagination : écart constaté, pages sans numéro, anomalies d'ordre.
8. Limites de l'environnement.
Ne présente pas comme livré, extrait ou vérifié un élément qui ne l'est pas.
```

Avec un autre assistant que Claude, remplacer « Claude » par son nom dans les balises (« Résumé par ... »), pour que l'attribution reste exacte.

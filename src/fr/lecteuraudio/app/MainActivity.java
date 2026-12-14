package fr.lecteuraudio.app;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;
import android.view.View;
import android.widget.*;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.json.JSONArray;
import org.json.JSONObject;

public class MainActivity extends Activity {

    private static final int IMPORT = 41;
    private static final int IMPORT_ZIP = 42;

    private TextToSpeech voix;
    private boolean pret = false;
    private boolean enLecture = false;
    private boolean enPause = false;

    private BookDocument livre;
    private String cheminLivre;
    private int indexChapitre = -1;
    private int indexBloc = -1;
    private int departBloc = -1;
    private int departOffset = 0;
    private JSONObject progression = new JSONObject();
    private android.widget.SeekBar barreBloc;

    private LinearLayout vueBibliotheque;
    private LinearLayout vueSommaire;
    private LinearLayout vueLecture;

    private ListView listeLivres;
    private ListView listeChapitres;
    private TextView ficheLivre;
    private TextView etat;
    private TextView texteAffichage;
    private ScrollView defilement;
    private android.widget.TextView titreChapitre;
    private Button boutonLecture;
    private Button precedent, suivant, relireDebut;
    private Button boutonCommentaires;
    private final java.util.HashMap<String, File> imagesIllustrations =
        new java.util.HashMap<String, File>();
    private JSONObject manifesteIllustrations =
        new JSONObject();
    private boolean lireCommentaires = true;
    private final java.util.HashMap<android.text.style.ImageSpan, String>
        illustrationsClic =
        new java.util.HashMap<android.text.style.ImageSpan, String>();

    private final ArrayList<String> nomsLivres =
        new ArrayList<String>();
    private final ArrayList<File> fichiersLivres =
        new ArrayList<File>();
    private final ArrayList<Integer> indexChapitres =
        new ArrayList<Integer>();

    private static final Pattern MOTIF_BLOC =
        Pattern.compile("bloc-(\\d+)");

    private void message(final String contenu) {
        runOnUiThread(() -> etat.setText(contenu));
    }

    private String idBloc(int index) {
        return livre.chapitres.get(indexChapitre).id
            + "-bloc-" + index;
    }

    private void mettreSansErreur(JSONObject objet,
        String cle, Object valeur) {

        try {
            objet.put(cle, valeur);
        } catch (Exception e) {
        }
    }

    @Override
    public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(24, 24, 24, 24);

        construireVueBibliotheque(page);
        construireVueSommaire(page);
        construireVueLecture(page);

        setContentView(page);

        afficherBibliotheque();

        voix = new TextToSpeech(this,
            new TextToSpeech.OnInitListener() {
                public void onInit(int resultat) {
                    if (resultat != TextToSpeech.SUCCESS) {
                        message("Impossible de demarrer le moteur Google.");
                        return;
                    }

                    if (voix.setLanguage(Locale.FRANCE) < 0) {
                        message("Voix francaise absente.");
                        return;
                    }

                    voix.setOnUtteranceProgressListener(
                        new UtteranceProgressListener() {
                            public void onStart(String id) {
                                Matcher recherche =
                                    MOTIF_BLOC.matcher(id);
                                if (!recherche.find()) return;

                                final int index =
                                    Integer.parseInt(recherche.group(1));
                                indexBloc = index;
                                colorerTexteLu();

                                mettreSansErreur(progression,
                                    "chapitre", indexChapitre);
                                mettreSansErreur(progression,
                                    "bloc", index);
                                LectureStore.enregistrer(
                                    cheminLivre, progression);

                                runOnUiThread(() -> message(
                                    "Bloc " + (index + 1) + " sur "
                                        + livre.chapitres
                                            .get(indexChapitre)
                                            .blocs.size()));
                            }

                            public void onDone(String id) {
                                Matcher recherche =
                                    MOTIF_BLOC.matcher(id);
                                if (!recherche.find()) return;

                                final int index =
                                    Integer.parseInt(recherche.group(1));
                                marquerLu(index);

                                runOnUiThread(() -> {
                                    if (index ==
                                        livre.chapitres
                                            .get(indexChapitre)
                                            .blocs.size() - 1) {
                                        enLecture = false;
                                        enPause = false;
                                        boutonLecture.setText("Lire");
                                        message("Fin du chapitre.");
                                    }
                                });
                            }

                            public void onError(String id) {
                                message("Erreur de synthese : " + id);
                            }
                        }
                    );

                    pret = true;
                    runOnUiThread(() -> {
                        if (vueLecture.getVisibility() == View.VISIBLE
                            && livre != null && indexChapitre >= 0) {
                            boutonLecture.setEnabled(true);
                            relireDebut.setEnabled(true);
                        }
                        message("Voix francaise prete.");
                    });
                }
            },
            "com.google.android.tts"
        );
    }

    private void construireVueBibliotheque(LinearLayout page) {
        vueBibliotheque = new LinearLayout(this);
        vueBibliotheque.setOrientation(LinearLayout.VERTICAL);

        TextView titre = new TextView(this);
        titre.setText("Ma bibliotheque");
        titre.setTextSize(22);
        vueBibliotheque.addView(titre);

        Button importer = new Button(this);
        importer.setText("Importer un livre JSON");
        importer.setOnClickListener(v -> {
            Intent choix = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            choix.addCategory(Intent.CATEGORY_OPENABLE);
            choix.setType("*/*");
            startActivityForResult(choix, IMPORT);
        });
        vueBibliotheque.addView(importer);

        Button importerZip = new Button(this);
        importerZip.setText("Importer un livre ZIP");
        importerZip.setOnClickListener(v -> {
            Intent choix = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            choix.addCategory(Intent.CATEGORY_OPENABLE);
            choix.setType("*/*");
            startActivityForResult(choix, IMPORT_ZIP);
        });
        vueBibliotheque.addView(importerZip);

        Button gallica = new Button(this);
        gallica.setText("Chercher un livre sur Gallica");
        gallica.setOnClickListener(v -> startActivity(new Intent(
            Intent.ACTION_VIEW,
            android.net.Uri.parse("https://gallica.bnf.fr/"))));
        vueBibliotheque.addView(gallica);

        listeLivres = new ListView(this);
        vueBibliotheque.addView(listeLivres,
            new LinearLayout.LayoutParams(-1, 0, 1f));

        page.addView(vueBibliotheque,
            new LinearLayout.LayoutParams(-1, 0, 1f));
    }

    private void construireVueSommaire(LinearLayout page) {
        vueSommaire = new LinearLayout(this);
        vueSommaire.setOrientation(LinearLayout.VERTICAL);
        vueSommaire.setVisibility(View.GONE);

        Button retour = new Button(this);
        retour.setText("Retour a la bibliotheque");
        retour.setOnClickListener(v -> afficherBibliotheque());
        vueSommaire.addView(retour);

        ficheLivre = new TextView(this);
        ficheLivre.setTextSize(18);
        vueSommaire.addView(ficheLivre);

        listeChapitres = new ListView(this);
        vueSommaire.addView(listeChapitres,
            new LinearLayout.LayoutParams(-1, 0, 1f));

        page.addView(vueSommaire,
            new LinearLayout.LayoutParams(-1, 0, 1f));
    }

    private void construireVueLecture(LinearLayout page) {
        vueLecture = new LinearLayout(this);
        vueLecture.setOrientation(LinearLayout.VERTICAL);
        vueLecture.setVisibility(View.GONE);

        LinearLayout navigation = new LinearLayout(this);
        navigation.setOrientation(LinearLayout.HORIZONTAL);

        Button sommaire = new Button(this);
        sommaire.setText("Sommaire");
        sommaire.setOnClickListener(v -> afficherSommaire());
        navigation.addView(sommaire);

        precedent = new Button(this);
        precedent.setText("Precedent");
        precedent.setOnClickListener(v -> {
            if (livre != null && indexChapitre > 0) {
                afficherLecture(indexChapitre - 1, 0);
            }
        });
        navigation.addView(precedent);

        suivant = new Button(this);
        suivant.setText("Suivant");
        suivant.setOnClickListener(v -> {
            if (livre != null
                && indexChapitre < livre.chapitres.size() - 1) {
                afficherLecture(indexChapitre + 1, 0);
            }
        });
        navigation.addView(suivant);

        vueLecture.addView(navigation);

        etat = new TextView(this);
        vueLecture.addView(etat);

        boutonLecture = new Button(this);
        boutonLecture.setText("Lire");
        boutonLecture.setOnClickListener(v -> {
            if (!pret || livre == null || indexChapitre < 0) return;

            if (departBloc >= 0 && !enLecture) {
                int bloc = departBloc;
                int offset = departOffset;
                departBloc = -1;
                lireDepuis(bloc, offset);
                return;
            }

            if (enLecture) {
                mettreEnPause();
            } else if (enPause) {
                reprendre();
            } else {
                lireDepuis(indexBloc);
            }
        });
        vueLecture.addView(boutonLecture);

        barreBloc = new android.widget.SeekBar(this);
        barreBloc.setMax(0);

        barreBloc.setOnSeekBarChangeListener(
            new android.widget.SeekBar.OnSeekBarChangeListener() {

                public void onProgressChanged(
                    android.widget.SeekBar barre,
                    int valeur, boolean deLUtilisateur) {

                    if (deLUtilisateur) {
                        departBloc = valeur;
                        departOffset = 0;
                        boutonLecture.setText(
                            "Lire a partir d'ici");
                        message("Curseur : bloc "
                            + (valeur + 1)
                            + " sur " + (barre.getMax() + 1)
                            + ". Depart choisi.");

                        final int debut = positionDebutBloc(valeur);

                        defilement.post(() -> {
                            if (texteAffichage.getLayout() != null) {
                                int ligne = texteAffichage.getLayout()
                                    .getLineForOffset(debut);
                                defilement.smoothScrollTo(0,
                                    texteAffichage.getLayout()
                                        .getLineTop(ligne));
                            }
                        });
                    }
                }

                public void onStartTrackingTouch(
                    android.widget.SeekBar barre) {
                }

                public void onStopTrackingTouch(
                    android.widget.SeekBar barre) {
                }
            }
        );

        vueLecture.addView(barreBloc);

        LinearLayout commandes = new LinearLayout(this);
        commandes.setOrientation(LinearLayout.HORIZONTAL);

        Button arreter = new Button(this);
        arreter.setText("Arreter");
        arreter.setOnClickListener(v -> arreterLecture());
        commandes.addView(arreter);

        relireDebut = new Button(this);
        relireDebut.setText("Debut du chapitre");
        relireDebut.setOnClickListener(v -> {
            if (livre != null && indexChapitre >= 0) {
                afficherLecture(indexChapitre, 0);
            }
        });
        commandes.addView(relireDebut);

        vueLecture.addView(commandes);

        Button allerAuBloc = new Button(this);
        allerAuBloc.setText("Aller au bloc en cours");
        allerAuBloc.setOnClickListener(v -> afficherBlocCourant());
        vueLecture.addView(allerAuBloc);

        Button annotations = new Button(this);
        annotations.setText("Mes annotations");
        annotations.setOnClickListener(v -> ouvrirAnnotationsV45());
        vueLecture.addView(annotations);

        titreChapitre = new android.widget.TextView(this);
        titreChapitre.setTextSize(19);
        titreChapitre.setTextColor(0xFF000000);
        titreChapitre.setTypeface(
            android.graphics.Typeface.DEFAULT_BOLD);
        titreChapitre.setPadding(0, 24, 0, 8);
        vueLecture.addView(titreChapitre);

        defilement = new ScrollView(this);
        texteAffichage = new TextView(this);
        texteAffichage.setMovementMethod(
            android.text.method.LinkMovementMethod.getInstance());

        texteAffichage.setOnTouchListener((vue, evenement) -> {
            if (evenement.getAction()
                != android.view.MotionEvent.ACTION_UP) {
                return false;
            }

            try {
                int position = texteAffichage.getOffsetForPosition(
                    evenement.getX(), evenement.getY());

                android.text.Spannable contenu =
                    (android.text.Spannable) texteAffichage.getText();

                android.text.style.ImageSpan[] images =
                    contenu.getSpans(position, position,
                        android.text.style.ImageSpan.class);

                if (images.length == 0) return false;

                String identifiant = illustrationsClic.get(images[0]);
                if (identifiant == null) return false;

                afficherImage(identifiant);
                return true;

            } catch (Exception e) {
                return false;
            }
        });
        texteAffichage.setTextSize(18);
        texteAffichage.setPadding(0, 24, 0, 24);
        texteAffichage.setTextIsSelectable(true);

        texteAffichage.setCustomSelectionActionModeCallback(
            new android.view.ActionMode.Callback() {
                public boolean onCreateActionMode(
                    android.view.ActionMode mode,
                    android.view.Menu menu) {
                    menu.add("Stabilo");
                    return true;
                }

                public boolean onPrepareActionMode(
                    android.view.ActionMode mode,
                    android.view.Menu menu) {
                    return false;
                }

                public boolean onActionItemClicked(
                    android.view.ActionMode mode,
                    android.view.MenuItem item) {

                    String action = item.getTitle().toString();
                    if (!"Stabilo".equals(action)) {
                        return false;
                    }

                    int a = texteAffichage.getSelectionStart();
                    int b = texteAffichage.getSelectionEnd();
                    if (a < 0 || b < 0 || a == b) return true;

                    final int debut = Math.min(a, b);
                    final int fin = Math.max(a, b);
                    final int chapitre = indexChapitre;
                    final String livreCapture = cheminLivre;
                    final String extrait = texteAffichage.getText()
                        .subSequence(debut, fin).toString();

                    mode.finish();

                    final android.widget.EditText champ =
                        new android.widget.EditText(MainActivity.this);
                    champ.setHint("Ton commentaire (facultatif)");
                    champ.setMinLines(3);
                    champ.setInputType(
                        android.text.InputType.TYPE_CLASS_TEXT
                        | android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE);

                    org.json.JSONArray notes =
                        progression.optJSONArray("annotations:" + chapitre);
                    if (notes != null) {
                        for (int i = 0; i < notes.length(); i++) {
                            org.json.JSONObject note = notes.optJSONObject(i);
                            if (note != null
                                && note.optInt("debut", -1) == debut
                                && note.optInt("fin", -1) == fin) {
                                champ.setText(note.optString("note", ""));
                                break;
                            }
                        }
                    }

                    new android.app.AlertDialog.Builder(MainActivity.this)
                        .setTitle("Stabilo - commentaire facultatif")
                        .setMessage(extrait)
                        .setView(champ)
                        .setPositiveButton("Enregistrer", (dialogue, quel) ->
                            enregistrerAnnotationUnifiee(
                                chapitre, livreCapture,
                                debut, fin, extrait,
                                champ.getText().toString()))
                        .setNegativeButton("Annuler", null)
                        .show();
                    return true;
                }

                public void onDestroyActionMode(
                    android.view.ActionMode mode) {
                }
            });

        boutonCommentaires = new Button(this);
        boutonCommentaires.setText("Commentaires : ON");
        boutonCommentaires.setOnClickListener(v -> basculerCommentaires());
        vueLecture.addView(boutonCommentaires);

        defilement.addView(texteAffichage);

        vueLecture.addView(defilement,
            new LinearLayout.LayoutParams(-1, 0, 1f));

        page.addView(vueLecture,
            new LinearLayout.LayoutParams(-1, 0, 1f));
    }

    private void afficherBibliotheque() {
        vueBibliotheque.setVisibility(View.VISIBLE);
        vueSommaire.setVisibility(View.GONE);
        vueLecture.setVisibility(View.GONE);

        if (voix != null) voix.stop();
        enLecture = false;
        enPause = false;

        nomsLivres.clear();
        fichiersLivres.clear();

        File dossier = new File(getExternalFilesDir(null), "livres");
        File[] fichiers = dossier.listFiles();

        if (fichiers != null) {
            java.util.Arrays.sort(fichiers);

            for (File fichier : fichiers) {
                String nom = fichier.getName();

                if (nom.endsWith(".json")
                    && !nom.endsWith(".progression.json")) {
                    fichiersLivres.add(fichier);
                    nomsLivres.add(nom.replace(".json", ""));
                }
            }
        }

        if (nomsLivres.isEmpty()) {
            nomsLivres.add("Aucun livre. Importe un fichier JSON.");
        }

        listeLivres.setAdapter(new ArrayAdapter<String>(this,
            android.R.layout.simple_list_item_1, nomsLivres));

        listeLivres.setOnItemClickListener((parent, vue, position, id) -> {
            if (position < fichiersLivres.size()) {
                chargerLivre(fichiersLivres.get(position), -1, 0);
            }
        });
    }

    private void afficherSommaire() {
        vueBibliotheque.setVisibility(View.GONE);
        vueSommaire.setVisibility(View.VISIBLE);
        vueLecture.setVisibility(View.GONE);

        if (voix != null) voix.stop();
        enLecture = false;
        enPause = false;

        ficheLivre.setText(livre.titre + "\n"
            + livre.auteurs + "\n" + livre.date + "\n"
            + livre.editeur);

        indexChapitres.clear();
        ArrayList<String> titres = new ArrayList<String>();

        for (int i = 0; i < livre.chapitres.size(); i++) {
            BookDocument.Chapter chapitre = livre.chapitres.get(i);
            titres.add(chapitre.titre + "\n" + chapitre.repere());
            indexChapitres.add(i);
        }

        listeChapitres.setAdapter(new ArrayAdapter<String>(this,
            android.R.layout.simple_list_item_1, titres));

        listeChapitres.setOnItemClickListener(
            (parent, vue, position, id) -> {

            int chapitre = indexChapitres.get(position);
            int bloc = 0;

            if (progression.optInt("chapitre", -1) == chapitre) {
                bloc = progression.optInt("bloc", 0);
            }

            afficherLecture(chapitre, bloc);
        });
    }

    private void afficherLecture(int chapitre, int bloc) {
        if (livre == null) return;

        if (chapitre < 0) chapitre = 0;
        if (chapitre > livre.chapitres.size() - 1) {
            chapitre = livre.chapitres.size() - 1;
        }

        indexChapitre = chapitre;

        int nombreBlocs =
            livre.chapitres.get(chapitre).blocs.size();
        if (bloc < 0) bloc = 0;
        if (bloc > nombreBlocs - 1) bloc = nombreBlocs - 1;

        indexBloc = bloc;
        departBloc = -1;
        departOffset = 0;
        boutonLecture.setText("Lire");

        vueBibliotheque.setVisibility(View.GONE);
        vueSommaire.setVisibility(View.GONE);
        vueLecture.setVisibility(View.VISIBLE);

        BookDocument.Chapter chapitreObjet =
            livre.chapitres.get(chapitre);

        android.text.SpannableStringBuilder contenu =
            construireContenu(chapitreObjet);

        titreChapitre.setText(chapitreObjet.titre);

        android.text.SpannableStringBuilder contenuColore = contenu;
        texteAffichage.setTextColor(0xFF000000);
        texteAffichage.setText(contenuColore);
        colorerTexteLu();

        barreBloc.setMax(nombreBlocs - 1);
        barreBloc.setProgress(bloc);

        precedent.setEnabled(chapitre > 0);
        suivant.setEnabled(
            chapitre < livre.chapitres.size() - 1);
        relireDebut.setEnabled(pret);
        boutonLecture.setEnabled(pret);

        if (pret) {
            lireDepuis(bloc);
        } else {
            etat.setText("Chapitre " + (chapitre + 1) + " sur "
                + livre.chapitres.size() + " :\n"
                + chapitreObjet.titre
                + "\nAttente de la voix...");
        }
    }

    private void chargerLivre(final File fichier,
        final int chapitreDemande, final int blocDemande) {

        message("Chargement du livre...");

        new Thread(() -> {
            try {
                FileInputStream entree =
                    new FileInputStream(fichier);
                ByteArrayOutputStream sortie =
                    new ByteArrayOutputStream();
                byte[] tampon = new byte[8192];
                int n;

                while ((n = entree.read(tampon)) != -1) {
                    sortie.write(tampon, 0, n);
                }

                entree.close();

                cheminLivre = fichier.getAbsolutePath();
                LectureStore.definirDossier(getFilesDir());
                progression = LectureStore.charger(cheminLivre);
                chargerIllustrations(new File(
                    fichier.getParentFile(), "illustrations.json"));

                BookDocument livreCharge = BookDocument.lire(
                    new String(sortie.toByteArray(), "UTF-8"));

                runOnUiThread(() -> {
                    livre = livreCharge;

                    if (chapitreDemande >= 0) {
                        afficherLecture(
                            chapitreDemande, blocDemande);
                    } else {
                        afficherSommaire();
                    }
                });

            } catch (Exception e) {
                message("Livre illisible : " + e.getMessage());
            }
        }).start();
    }

    private void marquerLu(int index) {
        String identifiant = idBloc(index);

        JSONObject lectures = progression.optJSONObject("lectures");
        if (lectures == null) {
            lectures = new JSONObject();
            mettreSansErreur(progression, "lectures", lectures);
        }

        mettreSansErreur(lectures, identifiant,
            lectures.optInt(identifiant, 0) + 1);

        JSONArray lus = progression.optJSONArray("lus");
        if (lus == null) {
            lus = new JSONArray();
            mettreSansErreur(progression, "lus", lus);
        }

        boolean present = false;
        for (int i = 0; i < lus.length(); i++) {
            if (identifiant.equals(lus.optString(i))) {
                present = true;
                break;
            }
        }

        if (!present) lus.put(identifiant);

        mettreSansErreur(progression, "chapitre", indexChapitre);
        mettreSansErreur(progression, "bloc", index);
        LectureStore.enregistrer(cheminLivre, progression);
    }

    private void lireDepuis(int depart) {
        lireDepuis(depart, 0);
    }

    private void lireDepuis(int depart, int offsetDansBloc) {
        if (!pret || livre == null || indexChapitre < 0) return;

        BookDocument.Chapter chapitre =
            livre.chapitres.get(indexChapitre);

        if (depart < 0) depart = 0;
        if (depart > chapitre.blocs.size() - 1) {
            depart = chapitre.blocs.size() - 1;
        }

        indexBloc = depart;
        voix.stop();

        for (int i = depart; i < chapitre.blocs.size(); i++) {
            String texteBloc = chapitre.blocs.get(i).texte;

            if ("illustration".equals(chapitre.blocs.get(i).type)
                && lireCommentaires) {
                JSONObject entree = manifesteIllustrations
                    .optJSONObject(chapitre.blocs.get(i).illustrationId);
                if (entree != null) {
                    String description = entree
                        .optString("description_claude", "").trim();
                    String commentaire = entree
                        .optString("commentaire_claude", "").trim();
                    if (!description.isEmpty()) {
                        texteBloc += "\n\n" + description;
                    }
                    if (!commentaire.isEmpty()) {
                        texteBloc += "\n\n" + commentaire;
                    }
                }
            }

            if (i == depart && offsetDansBloc > 0
                && offsetDansBloc < texteBloc.length()) {
                texteBloc = texteBloc.substring(offsetDansBloc);
            }

            String identifiant = "bloc-" + i;

            int resultat = voix.speak(
                texteBloc,
                i == depart
                    ? TextToSpeech.QUEUE_FLUSH
                    : TextToSpeech.QUEUE_ADD,
                new Bundle(),
                identifiant
            );

            if (resultat == TextToSpeech.ERROR) {
                message("Impossible de lancer la lecture.");
                return;
            }
        }

        enLecture = true;
        enPause = false;
        boutonLecture.setText("Pause");

        message("Lecture du chapitre :\n" + chapitre.titre);
    }

    private void mettreEnPause() {
        if (voix != null) voix.stop();
        enLecture = false;
        enPause = true;
        boutonLecture.setText("Reprendre");
        message("Lecture en pause.");
    }

    private void reprendre() {
        if (livre == null || indexBloc < 0) return;
        lireDepuis(indexBloc);
    }

    private void arreterLecture() {
        if (voix != null) voix.stop();

        enLecture = false;
        enPause = false;
        boutonLecture.setText("Lire");
        message("Lecture arretee.");
    }

    private void afficherBlocCourant() {
        if (indexBloc < 0 || texteAffichage.getLayout() == null) {
            message("Aucune lecture en cours.");
            return;
        }

        final int debut = positionDebutBloc(indexBloc);

        defilement.post(() -> {
            int ligne = texteAffichage.getLayout()
                .getLineForOffset(debut);
            defilement.smoothScrollTo(0,
                texteAffichage.getLayout().getLineTop(ligne));
        });
    }

    private void colorerTexteLu() {
        try {
            if (livre == null || indexChapitre < 0
                || indexBloc < 0 || texteAffichage == null) {
                return;
            }

            final BookDocument.Chapter chapitreObjet =
                livre.chapitres.get(indexChapitre);
            final int limite = positionDebutBloc(indexBloc);

            runOnUiThread(() -> {
                try {
                    android.text.SpannableStringBuilder sb =
                        new android.text.SpannableStringBuilder();

                    int position = 0;

                    for (int i = 0;
                        i < chapitreObjet.blocs.size(); i++) {

                        String morceau =
                            chapitreObjet.blocs.get(i).texte;

                        int debutBloc = position;
                        int finBloc = position + morceau.length();

                        sb.append(morceau);

                        boolean separateurAjoute = false;

                        if ("illustration".equals(
                            chapitreObjet.blocs.get(i).type)) {

                            android.graphics.drawable.Drawable image =
                                imagePour(chapitreObjet.blocs
                                    .get(i).illustrationId);

                            if (image != null) {
                                int debutImage;

                                if (i < chapitreObjet.blocs.size() - 1) {
                                    sb.append("\uFFFC\n");
                                    debutImage = finBloc;
                                    separateurAjoute = true;
                                } else {
                                    sb.append("\uFFFC");
                                    debutImage = finBloc;
                                }

                                sb.setSpan(
                                    new android.text.style.ImageSpan(image),
                                    debutImage, debutImage + 1,
                                    android.text.Spanned
                                        .SPAN_EXCLUSIVE_EXCLUSIVE);

                                final String identifiantImage =
                                    chapitreObjet.blocs
                                        .get(i).illustrationId;

                                sb.setSpan(
                                    new android.text.style.ClickableSpan() {
                                        public void onClick(View vue) {
                                            afficherImage(identifiantImage);
                                        }
                                    },
                                    debutImage, debutImage + 1,
                                    android.text.Spanned
                                        .SPAN_EXCLUSIVE_EXCLUSIVE);

                                android.text.style.ImageSpan spanImage =
                                    (android.text.style.ImageSpan) sb.getSpans(
                                        debutImage, debutImage + 1,
                                        android.text.style.ImageSpan.class)[0];

                                illustrationsClic.put(
                                    spanImage, identifiantImage);
                            }
                        }

                        if (!separateurAjoute
                            && i < chapitreObjet.blocs.size() - 1) {
                            sb.append("\n\n");
                        }

                        position = finBloc + 2;

                        int debutGris = debutBloc;
                        int finGris = finBloc;

                        if (finGris > limite) {
                            finGris = limite;
                        }

                        if (debutGris < finGris) {
                            sb.setSpan(
                                new android.text.style
                                    .ForegroundColorSpan(0xFF808080),
                                debutGris, finGris,
                                android.text.Spanned
                                    .SPAN_EXCLUSIVE_EXCLUSIVE);
                        }
                    }

                    // RESTAURATION_STABILO_V43
                    org.json.JSONArray passagesRoses =
                        progression.optJSONArray(
                            "stabilo:" + indexChapitre);

                    if (passagesRoses != null) {
                        for (int j = 0;
                            j < passagesRoses.length(); j++) {

                            org.json.JSONArray bornesRoses =
                                passagesRoses.optJSONArray(j);

                            if (bornesRoses == null
                                || bornesRoses.length() < 2) {
                                continue;
                            }

                            int debutRose =
                                bornesRoses.optInt(0, -1);
                            int finRose =
                                bornesRoses.optInt(1, -1);

                            if (debutRose >= 0
                                && finRose > debutRose
                                && finRose <= sb.length()) {

                                sb.setSpan(
                                    new android.text.style
                                        .BackgroundColorSpan(
                                            0xFFFFC0CB),
                                    debutRose, finRose,
                                    android.text.Spanned
                                        .SPAN_EXCLUSIVE_EXCLUSIVE);
                            }
                        }
                    }

                    final int positionActuelle = defilement.getScrollY();

                    texteAffichage.setText(
                        sb,
                        android.widget.TextView.BufferType.SPANNABLE);

                    defilement.post(() ->
                        defilement.scrollTo(0, positionActuelle));
                } catch (Exception e) {
                    message("Grisage desactive : "
                        + e.getMessage());
                }
            });
        } catch (Exception e) {
            message("Grisage desactive : " + e.getMessage());
        }
    }

    // ANNOTATIONS_UNIFIEES_V44
    private void enregistrerAnnotationUnifiee(
        int chapitre, String livreCapture,
        int debut, int fin, String extrait, String commentaire) {

        try {
            if (livreCapture == null
                || !livreCapture.equals(cheminLivre)
                || chapitre != indexChapitre) {
                message("Livre ou chapitre change : recommence la selection.");
                return;
            }

            synchronized (progression) {
                String cleNotes = "annotations:" + chapitre;
                org.json.JSONArray notes =
                    progression.optJSONArray(cleNotes);
                if (notes == null) notes = new org.json.JSONArray();

                org.json.JSONObject note = null;
                for (int i = 0; i < notes.length(); i++) {
                    org.json.JSONObject candidate = notes.optJSONObject(i);
                    if (candidate != null
                        && candidate.optInt("debut", -1) == debut
                        && candidate.optInt("fin", -1) == fin) {
                        note = candidate;
                        break;
                    }
                }

                if (note == null) {
                    note = new org.json.JSONObject();
                    note.put("debut", debut);
                    note.put("fin", fin);
                    note.put("texte", extrait);
                    note.put("note", "");
                    notes.put(note);
                }

                if (commentaire != null) {
                    note.put("note", commentaire);
                }
                progression.put(cleNotes, notes);

                String cleRose = "stabilo:" + chapitre;
                org.json.JSONArray roses =
                    progression.optJSONArray(cleRose);
                if (roses == null) roses = new org.json.JSONArray();

                boolean existe = false;
                for (int i = 0; i < roses.length(); i++) {
                    org.json.JSONArray bornes = roses.optJSONArray(i);
                    if (bornes != null
                        && bornes.optInt(0, -1) == debut
                        && bornes.optInt(1, -1) == fin) {
                        existe = true;
                        break;
                    }
                }

                if (!existe) {
                    org.json.JSONArray bornes = new org.json.JSONArray();
                    bornes.put(debut);
                    bornes.put(fin);
                    roses.put(bornes);
                }
                progression.put(cleRose, roses);

                LectureStore.enregistrer(cheminLivre, progression);

                org.json.JSONObject verification =
                    LectureStore.charger(cheminLivre);
                org.json.JSONArray notesRelues =
                    verification.optJSONArray(cleNotes);
                org.json.JSONArray rosesRelus =
                    verification.optJSONArray(cleRose);

                if (notesRelues == null || rosesRelus == null
                    || !notes.toString().equals(notesRelues.toString())
                    || !roses.toString().equals(rosesRelus.toString())) {
                    message("Attention : sauvegarde disque non confirmee.");
                    colorerTexteLu();
                    return;
                }
            }

            colorerTexteLu();
            message("Passage rose et citation enregistres dans Mes annotations.");
        } catch (Exception e) {
            message("Annotation impossible : " + e.getMessage());
        }
    }

    private void enregistrerIllustration(final String identifiant) {
        final JSONObject entree =
            manifesteIllustrations.optJSONObject(identifiant);

        if (entree == null) {
            message("Illustration inconnue.");
            return;
        }

        final android.widget.EditText champ =
            new android.widget.EditText(this);
        champ.setHint("Commentaire facultatif");
        champ.setMinLines(3);
        champ.setInputType(
            android.text.InputType.TYPE_CLASS_TEXT
            | android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE);

        String description = entree.optString(
            "description_claude", "").trim();

        new android.app.AlertDialog.Builder(MainActivity.this)
            .setTitle("Garder cette illustration")
            .setMessage(description.isEmpty()
                ? "Ajouter un commentaire facultatif."
                : description)
            .setView(champ)
            .setPositiveButton("Enregistrer", (dialogue, quel) -> {

                synchronized (progression) {

                    String cle = "annotations:" + indexChapitre;
                    org.json.JSONArray notes =
                        progression.optJSONArray(cle);

                    if (notes == null) {
                        notes = new org.json.JSONArray();
                    }

                    JSONObject note = new JSONObject();
                    mettreSansErreur(note, "type", "illustration");
                    mettreSansErreur(note, "illustration_id",
                        identifiant);
                    mettreSansErreur(note, "fichier",
                        entree.optString("fichier", ""));
                    mettreSansErreur(note, "chapitre",
                        livre.chapitres.get(indexChapitre).id);

                    org.json.JSONArray pages =
                        entree.optJSONArray("pages_sources");

                    int pagePdf = 0;
                    String pageImprimee = "";

                    if (pages != null && pages.length() > 0) {
                        JSONObject page = pages.optJSONObject(0);
                        if (page != null) {
                            pagePdf = page.optInt("page_pdf", 0);
                            pageImprimee = page.optString(
                                "page_imprimee", "");
                        }
                    }

                    mettreSansErreur(note, "page_pdf", pagePdf);
                    mettreSansErreur(note, "page_imprimee",
                        pageImprimee);

                    String texte = description.isEmpty()
                        ? "Illustration"
                        : description;

                    if (texte.length() > 120) {
                        texte = texte.substring(0, 120) + "…";
                    }

                    mettreSansErreur(note, "texte", texte);
                    mettreSansErreur(note, "note",
                        champ.getText().toString());

                    notes.put(note);
                    mettreSansErreur(progression, cle, notes);
                    LectureStore.enregistrer(
                        cheminLivre, progression);
                }

                message("Illustration enregistree dans Mes annotations.");
            })
            .setNegativeButton("Annuler", null)
            .show();
    }

    // GESTION_ANNOTATIONS_V45
    private void ouvrirAnnotationsV45() {
        try {
            final int chapitre = indexChapitre;
            final String livreCapture = cheminLivre;
            final org.json.JSONArray liste =
                progression.optJSONArray("annotations:" + chapitre);

            if (liste == null || liste.length() == 0) {
                message("Aucune annotation dans ce chapitre.");
                return;
            }

            String[] titres = new String[liste.length()];
            for (int i = 0; i < liste.length(); i++) {
                org.json.JSONObject note = liste.optJSONObject(i);
                if (note == null) {
                    titres[i] = "Annotation illisible";
                    continue;
                }
                if ("illustration".equals(
                    note.optString("type", ""))) {

                    String texte = note.optString("texte",
                        "Illustration");
                    String commentaire = note.optString("note", "");
                    int pagePdf = note.optInt("page_pdf", 0);
                    String pageImprimee =
                        note.optString("page_imprimee", "");

                    titres[i] = "\uD83D\uDDBC " + texte
                        + "\nPDF " + pagePdf
                        + (pageImprimee.isEmpty()
                            ? ""
                            : " · p. " + pageImprimee)
                        + (commentaire.isEmpty()
                            ? "\n[Sans commentaire]"
                            : "\nNote : " + commentaire);

                } else {

                    String citation = note.optString("texte", "");
                    String commentaire = note.optString("note", "");
                    titres[i] = citation
                        + (commentaire.length() == 0
                            ? "\n[Sans commentaire]"
                            : "\nNote : " + commentaire);
                }
            }

            new android.app.AlertDialog.Builder(MainActivity.this)
                .setTitle("Mes annotations - toucher pour modifier")
                .setItems(titres, (dialogue, position) -> {
                    if (livreCapture == null
                        || !livreCapture.equals(cheminLivre)
                        || chapitre != indexChapitre) {
                        message("Livre ou chapitre change.");
                        return;
                    }

                    org.json.JSONObject note =
                        liste.optJSONObject(position);
                    if (note == null) return;

                    if ("illustration".equals(
                        note.optString("type", ""))) {

                        afficherImage(
                            note.optString("illustration_id", ""));
                        return;
                    }

                    final android.widget.EditText champ =
                        new android.widget.EditText(MainActivity.this);
                    champ.setMinLines(3);
                    champ.setInputType(
                        android.text.InputType.TYPE_CLASS_TEXT
                        | android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE);
                    champ.setText(note.optString("note", ""));

                    new android.app.AlertDialog.Builder(MainActivity.this)
                        .setTitle("Stabilo - commentaire facultatif")
                        .setMessage(note.optString("texte", ""))
                        .setView(champ)
                        .setPositiveButton("Enregistrer", (d, q) ->
                            enregistrerAnnotationUnifiee(
                                chapitre, livreCapture,
                                note.optInt("debut", -1),
                                note.optInt("fin", -1),
                                note.optString("texte", ""),
                                champ.getText().toString()))
                        .setNeutralButton("Supprimer", (d, q) ->
                            new android.app.AlertDialog.Builder(
                                MainActivity.this)
                                .setTitle("Supprimer cette annotation ?")
                                .setMessage(
                                    "La citation, son commentaire et son "
                                    + "surlignage rose seront retires.")
                                .setPositiveButton("Supprimer", (d2, q2) ->
                                    supprimerAnnotationV45(
                                        chapitre, livreCapture, note))
                                .setNegativeButton("Annuler", null)
                                .show())
                        .setNegativeButton("Annuler", null)
                        .show();
                })
                .setNegativeButton("Fermer", null)
                .show();
        } catch (Exception e) {
            message("Annotations indisponibles : " + e.getMessage());
        }
    }

    private void supprimerAnnotationV45(
        int chapitre, String livreCapture,
        org.json.JSONObject cible) {

        try {
            if (livreCapture == null
                || !livreCapture.equals(cheminLivre)
                || chapitre != indexChapitre) {
                message("Livre ou chapitre change.");
                return;
            }

            synchronized (progression) {
                String cleNotes = "annotations:" + chapitre;
                String cleRose = "stabilo:" + chapitre;
                org.json.JSONArray notes =
                    progression.optJSONArray(cleNotes);
                org.json.JSONArray restantes = new org.json.JSONArray();

                boolean retiree = false;
                if (notes != null) {
                    for (int i = 0; i < notes.length(); i++) {
                        org.json.JSONObject note = notes.optJSONObject(i);
                        if (!retiree && note == cible) {
                            retiree = true;
                        } else {
                            restantes.put(notes.get(i));
                        }
                    }
                }

                if (!retiree) {
                    message("Annotation non retrouvee : rouvre la liste.");
                    return;
                }

                int debut = cible.optInt("debut", -1);
                int fin = cible.optInt("fin", -1);

                boolean memesBornesRestantes = false;
                for (int i = 0; i < restantes.length(); i++) {
                    org.json.JSONObject note =
                        restantes.optJSONObject(i);
                    if (note != null
                        && note.optInt("debut", -1) == debut
                        && note.optInt("fin", -1) == fin) {
                        memesBornesRestantes = true;
                    }
                }

                org.json.JSONArray roses =
                    progression.optJSONArray(cleRose);
                org.json.JSONArray rosesRestants =
                    new org.json.JSONArray();

                if (roses != null) {
                    for (int i = 0; i < roses.length(); i++) {
                        org.json.JSONArray bornes =
                            roses.optJSONArray(i);
                        boolean correspond = bornes != null
                            && bornes.optInt(0, -1) == debut
                            && bornes.optInt(1, -1) == fin;

                        if (!correspond || memesBornesRestantes) {
                            rosesRestants.put(roses.get(i));
                        }
                    }
                }

                progression.put(cleNotes, restantes);
                progression.put(cleRose, rosesRestants);
                LectureStore.enregistrer(cheminLivre, progression);

                org.json.JSONObject verification =
                    LectureStore.charger(cheminLivre);
                org.json.JSONArray notesRelues =
                    verification.optJSONArray(cleNotes);
                org.json.JSONArray rosesRelus =
                    verification.optJSONArray(cleRose);

                if (notesRelues == null || rosesRelus == null
                    || !restantes.toString().equals(notesRelues.toString())
                    || !rosesRestants.toString().equals(
                        rosesRelus.toString())) {
                    colorerTexteLu();
                    message("Attention : suppression disque non confirmee.");
                    return;
                }
            }

            colorerTexteLu();
            message("Annotation et surlignage supprimes.");
        } catch (Exception e) {
            message("Suppression impossible : " + e.getMessage());
        }
    }

    private int positionDebutBloc(int index) {
        int position = 0;
        BookDocument.Chapter chapitre =
            livre.chapitres.get(indexChapitre);

        for (int i = 0; i < index; i++) {
            position += chapitre.blocs.get(i).texte.length();
            position += 2;
        }

        return position;
    }

    private void basculerCommentaires() {
        lireCommentaires = !lireCommentaires;
        boutonCommentaires.setText(lireCommentaires
            ? "Commentaires : ON"
            : "Commentaires : OFF");
        message(lireCommentaires
            ? "Les descriptions et commentaires seront lus."
            : "Seuls les textes du livre seront lus.");
    }

    private void chargerIllustrations(File fichierManifeste) {
        imagesIllustrations.clear();
        manifesteIllustrations = new JSONObject();

        if (!fichierManifeste.exists()) return;

        try {
            FileInputStream entree = new FileInputStream(fichierManifeste);
            ByteArrayOutputStream sortie = new ByteArrayOutputStream();
            byte[] tampon = new byte[8192];
            int n;

            while ((n = entree.read(tampon)) != -1) {
                sortie.write(tampon, 0, n);
            }
            entree.close();

            JSONObject manifeste = new JSONObject(
                new String(sortie.toByteArray(), "UTF-8"));
            JSONArray elements = manifeste.optJSONArray("elements");

            if (elements == null) return;

            for (int i = 0; i < elements.length(); i++) {
                JSONObject element = elements.optJSONObject(i);
                if (element == null) continue;

                String identifiant = element.optString("id", "");
                String chemin = element.optString("fichier", "");

                if (identifiant.isEmpty() || chemin.isEmpty()) continue;

                File image = new File(
                    fichierManifeste.getParentFile(), chemin);
                imagesIllustrations.put(identifiant, image);
                manifesteIllustrations.put(identifiant, element);
            }

            message("Illustrations chargees : "
                + imagesIllustrations.size());
        } catch (Exception e) {
            message("Illustrations non chargees : " + e.getMessage());
        }
    }

    private android.graphics.drawable.Drawable imagePour(String identifiant) {
        File fichier = imagesIllustrations.get(identifiant);
        if (fichier == null || !fichier.exists()) return null;

        android.graphics.BitmapFactory.Options options =
            new android.graphics.BitmapFactory.Options();
        options.inJustDecodeBounds = true;
        android.graphics.BitmapFactory.decodeFile(
            fichier.getAbsolutePath(), options);

        int largeurOriginale = options.outWidth;
        int hauteurOriginale = options.outHeight;

        if (largeurOriginale <= 0 || hauteurOriginale <= 0) {
            message("Image illisible : " + fichier.getName());
            return null;
        }

        int reduction = 1;

        while (largeurOriginale / reduction > 1600
            || hauteurOriginale / reduction > 1600) {
            reduction *= 2;
        }

        android.graphics.BitmapFactory.Options chargement =
            new android.graphics.BitmapFactory.Options();
        chargement.inSampleSize = reduction;

        android.graphics.Bitmap image =
            android.graphics.BitmapFactory.decodeFile(
                fichier.getAbsolutePath(), chargement);

        if (image == null) {
            message("Image non chargee : " + fichier.getName());
            return null;
        }

        int largeur = texteAffichage.getWidth();
        if (largeur <= 0) largeur = 800;

        int hauteur = Math.max(1,
            (int) ((float) image.getHeight()
                * largeur / image.getWidth()));

        android.graphics.Bitmap redim = android.graphics.Bitmap
            .createScaledBitmap(image, largeur, hauteur, true);

        android.graphics.drawable.Drawable dessin =
            new android.graphics.drawable.BitmapDrawable(
                getResources(), redim);
        dessin.setBounds(0, 0, largeur, hauteur);
        return dessin;
    }

    private android.text.SpannableStringBuilder construireContenu(
        BookDocument.Chapter chapitreObjet) {

        android.text.SpannableStringBuilder sb =
            new android.text.SpannableStringBuilder();

        for (int i = 0; i < chapitreObjet.blocs.size(); i++) {
            sb.append(chapitreObjet.blocs.get(i).texte);

            if ("illustration".equals(
                chapitreObjet.blocs.get(i).type)) {

                android.graphics.drawable.Drawable image = imagePour(
                    chapitreObjet.blocs.get(i).illustrationId);

                if (image != null) {
                    int debutImage;

                    if (i < chapitreObjet.blocs.size() - 1) {
                        sb.append("\uFFFC\n");
                        debutImage = sb.length() - 2;
                    } else {
                        sb.append("\uFFFC");
                        debutImage = sb.length() - 1;
                    }

                    sb.setSpan(
                        new android.text.style.ImageSpan(image),
                        debutImage, debutImage + 1,
                        android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);

                    final String identifiantImage =
                        chapitreObjet.blocs.get(i).illustrationId;

                    sb.setSpan(
                        new android.text.style.ClickableSpan() {
                            public void onClick(View vue) {
                                afficherImage(identifiantImage);
                            }
                        },
                        debutImage, debutImage + 1,
                        android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);

                    android.text.style.ImageSpan spanImage =
                        (android.text.style.ImageSpan) sb.getSpans(
                            debutImage, debutImage + 1,
                            android.text.style.ImageSpan.class)[0];

                    illustrationsClic.put(spanImage, identifiantImage);
                }
            }

            if (i < chapitreObjet.blocs.size() - 1) {
                sb.append("\n\n");
            }
        }

        return sb;
    }

    private void importerZip(final android.net.Uri uri) {
        message("Import du livre ZIP...");

        new Thread(() -> {
            try {
                File dossier = new File(
                    getExternalFilesDir(null), "livres");
                dossier.mkdirs();

                File destination = new File(dossier,
                    "livre-" + System.currentTimeMillis());
                destination.mkdirs();

                java.util.zip.ZipInputStream zip =
                    new java.util.zip.ZipInputStream(
                        getContentResolver().openInputStream(uri));

                byte[] tampon = new byte[8192];
                java.util.zip.ZipEntry entree;
                File livreTrouve = null;

                while ((entree = zip.getNextEntry()) != null) {
                    File cible = new File(destination, entree.getName());

                    if (entree.isDirectory()) {
                        cible.mkdirs();
                        continue;
                    }

                    cible.getParentFile().mkdirs();

                    java.io.FileOutputStream sortie =
                        new java.io.FileOutputStream(cible);
                    int n;

                    while ((n = zip.read(tampon)) != -1) {
                        sortie.write(tampon, 0, n);
                    }

                    sortie.close();
                    zip.closeEntry();

                    if (cible.getName().equals("livre.json")) {
                        livreTrouve = cible;
                    }
                }

                zip.close();

                if (livreTrouve == null) {
                    message("Aucun livre.json dans le ZIP.");
                    return;
                }

                final File livreFinal = livreTrouve;

                runOnUiThread(() -> {
                    message("Livre ZIP importe.");
                    chargerLivre(livreFinal, -1, 0);
                });

            } catch (Exception e) {
                message("Import ZIP impossible : " + e.getMessage());
            }
        }).start();
    }

    private void afficherImage(final String identifiant) {
        final File fichier = imagesIllustrations.get(identifiant);

        if (fichier == null || !fichier.exists()) {
            message("Image introuvable.");
            return;
        }

        final android.graphics.Bitmap originale =
            android.graphics.BitmapFactory.decodeFile(
                fichier.getAbsolutePath());

        if (originale == null) {
            message("Image illisible.");
            return;
        }

        final float[] echelle = {1f};
        final android.widget.ImageView vue =
            new android.widget.ImageView(this);

        LinearLayout conteneur = new LinearLayout(this);
        conteneur.setOrientation(LinearLayout.VERTICAL);

        LinearLayout boutons = new LinearLayout(this);
        boutons.setOrientation(LinearLayout.HORIZONTAL);

        Button agrandir = new Button(this);
        agrandir.setText("Agrandir");

        Button reduire = new Button(this);
        reduire.setText("Reduire");

        Button garder = new Button(this);
        garder.setText("Garder");

        boutons.addView(agrandir);
        boutons.addView(reduire);
        boutons.addView(garder);

        ScrollView vertical = new ScrollView(this);
        android.widget.HorizontalScrollView horizontal =
            new android.widget.HorizontalScrollView(this);

        horizontal.addView(vue);
        vertical.addView(horizontal);

        conteneur.addView(boutons);
        conteneur.addView(vertical,
            new android.view.ViewGroup.LayoutParams(-1, -1));

        final android.app.Dialog fenetre =
            new android.app.Dialog(this);

        fenetre.setTitle("Illustration");
        fenetre.setContentView(conteneur,
            new android.view.ViewGroup.LayoutParams(-1, -1));

        Runnable afficher = new Runnable() {
            public void run() {
                int largeur = (int) (
                    getResources().getDisplayMetrics().widthPixels
                        * echelle[0]);

                int hauteur = Math.max(1, (int) (
                    (float) originale.getHeight()
                        * largeur / originale.getWidth()));

                android.graphics.Bitmap redim = android.graphics.Bitmap
                    .createScaledBitmap(originale, largeur, hauteur, true);

                vue.setImageBitmap(redim);
            }
        };

        afficher.run();

        agrandir.setOnClickListener(v -> {
            if (echelle[0] < 4f) {
                echelle[0] *= 1.5f;
                afficher.run();
            }
        });

        reduire.setOnClickListener(v -> {
            if (echelle[0] > 0.5f) {
                echelle[0] /= 1.5f;
                afficher.run();
            }
        });

        garder.setOnClickListener(v ->
            enregistrerIllustration(identifiant));

        fenetre.show();
    }

    protected void onActivityResult(int demande, int resultat,
        Intent retour) {

        super.onActivityResult(demande, resultat, retour);

        if (resultat != RESULT_OK
            || retour == null || retour.getData() == null) return;

        if (demande == IMPORT_ZIP) {
            importerZip(retour.getData());
            return;
        }

        if (demande != IMPORT) return;

        message("Import du livre...");

        new Thread(() -> {
            try {
                InputStream entree = getContentResolver()
                    .openInputStream(retour.getData());
                ByteArrayOutputStream sortie =
                    new ByteArrayOutputStream();
                byte[] tampon = new byte[8192];
                int n;

                while ((n = entree.read(tampon)) != -1) {
                    sortie.write(tampon, 0, n);
                }

                entree.close();

                String contenu =
                    new String(sortie.toByteArray(), "UTF-8");
                if (contenu.startsWith("\uFEFF")) {
                    contenu = contenu.substring(1);
                }

                BookDocument.lire(contenu);

                File dossier =
                    new File(getExternalFilesDir(null), "livres");
                dossier.mkdirs();

                File copie = new File(dossier,
                    "import-" + System.currentTimeMillis() + ".json");

                java.io.FileWriter ecriture =
                    new java.io.FileWriter(copie);
                ecriture.write(contenu);
                ecriture.close();

                runOnUiThread(() -> {
                    message("Livre importe.");
                    chargerLivre(copie, -1, 0);
                });

            } catch (Exception e) {
                message("Import impossible : " + e.getMessage());
            }
        }).start();
    }

    @Override
    public void onBackPressed() {
        if (vueLecture.getVisibility() == View.VISIBLE) {
            afficherSommaire();
        } else if (vueSommaire.getVisibility() == View.VISIBLE) {
            afficherBibliotheque();
        } else {
            super.onBackPressed();
        }
    }

    @Override
    protected void onDestroy() {
        if (voix != null) {
            voix.stop();
            voix.shutdown();
        }
        super.onDestroy();
    }
}

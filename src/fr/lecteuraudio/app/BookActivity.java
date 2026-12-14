package fr.lecteuraudio.app;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.widget.*;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.util.ArrayList;
import org.json.JSONObject;

public class BookActivity extends Activity {

    private BookDocument livre;
    private String cheminLivre;
    private int indexChapitre = -1;

    private TextView fiche;
    private ListView liste;
    private Button importer;
    private Button retour;

    private boolean modeBibliotheque = true;
    private final ArrayList<String> elements = new ArrayList<String>();
    private final ArrayList<File> fichiers = new ArrayList<File>();
    private final ArrayList<Integer> indexChapitres =
        new ArrayList<Integer>();

    @Override
    public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(24, 24, 24, 24);

        importer = new Button(this);
        importer.setText("Importer un livre JSON");
        page.addView(importer);

        retour = new Button(this);
        retour.setText("Retour a la bibliotheque");
        retour.setVisibility(Button.GONE);
        page.addView(retour);

        fiche = new TextView(this);
        fiche.setText("Ma bibliotheque");
        fiche.setTextSize(18);
        page.addView(fiche);

        liste = new ListView(this);
        page.addView(liste, new LinearLayout.LayoutParams(-1, 0, 1f));

        setContentView(page);

        importer.setOnClickListener(v -> {
            Intent choix = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            choix.addCategory(Intent.CATEGORY_OPENABLE);
            choix.setType("*/*");
            startActivityForResult(choix, 41);
        });

        retour.setOnClickListener(v -> afficherBibliotheque());

        String chemin = getIntent().getStringExtra("chemin_livre");
        if (chemin != null) {
            chargerFichier(new File(chemin), -1, 0);
        } else {
            afficherBibliotheque();
        }
    }

    private void afficherBibliotheque() {
        modeBibliotheque = true;
        retour.setVisibility(Button.GONE);
        fiche.setText("Ma bibliotheque");

        elements.clear();
        fichiers.clear();

        File dossier = new File(getExternalFilesDir(null), "livres");
        File[] fichiersTrouves = dossier.listFiles();

        if (fichiersTrouves != null) {
            java.util.Arrays.sort(fichiersTrouves);

            for (File fichier : fichiersTrouves) {
                String nom = fichier.getName();

                if (nom.endsWith(".json")
                    && !nom.endsWith(".progression.json")) {
                    fichiers.add(fichier);
                    elements.add(nom.replace(".json", ""));
                }
            }
        }

        if (elements.isEmpty()) {
            elements.add("Aucun livre. Importe un fichier JSON.");
        }

        liste.setAdapter(new ArrayAdapter<String>(this,
            android.R.layout.simple_list_item_1, elements));

        liste.setOnItemClickListener((parent, vue, position, id) -> {
            if (position < fichiers.size()) {
                chargerFichier(fichiers.get(position), -1, 0);
            }
        });
    }

    private void chargerFichier(final File fichier,
        final int chapitreDemande, final int blocDemande) {

        fiche.setText("Chargement...");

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

                String contenu =
                    new String(sortie.toByteArray(), "UTF-8");
                if (contenu.startsWith("\uFEFF")) {
                    contenu = contenu.substring(1);
                }

                BookDocument livreCharge =
                    BookDocument.lire(contenu);

                runOnUiThread(() -> {
                    livre = livreCharge;
                    cheminLivre = fichier.getAbsolutePath();
                    afficherLivre(chapitreDemande, blocDemande);
                });

            } catch (Exception e) {
                runOnUiThread(() -> fiche.setText(
                    "Import impossible : " + e.getMessage()));
            }
        }).start();
    }

    private void afficherLivre(int chapitreDemande, int blocDemande) {
        modeBibliotheque = false;
        retour.setVisibility(Button.VISIBLE);

        fiche.setText(livre.titre + "\n"
            + livre.auteurs + "\n" + livre.date + "\n"
            + livre.editeur);

        elements.clear();
        indexChapitres.clear();

        for (int i = 0; i < livre.chapitres.size(); i++) {
            BookDocument.Chapter chapitre = livre.chapitres.get(i);
            elements.add(chapitre.titre + "\n" + chapitre.repere());
            indexChapitres.add(i);
        }

        liste.setAdapter(new ArrayAdapter<String>(this,
            android.R.layout.simple_list_item_1, elements));

        liste.setOnItemClickListener((parent, vue, position, id) -> {
            int chapitre = indexChapitres.get(position);

            JSONObject progression =
                LectureStore.charger(cheminLivre);
            int bloc = 0;

            if (progression.optInt("chapitre", -1) == chapitre) {
                bloc = progression.optInt("bloc", 0);
            }

            Intent ouvrir = new Intent(this, MainActivity.class);
            ouvrir.putExtra("chemin_livre", cheminLivre);
            ouvrir.putExtra("index_chapitre", chapitre);
            ouvrir.putExtra("index_bloc", bloc);
            startActivity(ouvrir);
        });
    }

    protected void onActivityResult(int demande, int resultat,
        Intent retour) {

        super.onActivityResult(demande, resultat, retour);

        if (demande != 41 || resultat != RESULT_OK
            || retour == null || retour.getData() == null) return;

        fiche.setText("Import du livre...");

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

                runOnUiThread(() ->
                    chargerFichier(copie, -1, 0));

            } catch (Exception e) {
                runOnUiThread(() -> fiche.setText(
                    "Import impossible : " + e.getMessage()));
            }
        }).start();
    }
}

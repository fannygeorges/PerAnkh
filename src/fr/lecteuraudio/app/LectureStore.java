package fr.lecteuraudio.app;

import org.json.JSONObject;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileWriter;

public class LectureStore {

    private static File dossier = null;

    public static void definirDossier(File nouveauDossier) {
        dossier = nouveauDossier;
    }

    private static File fichier(String cheminLivre) {
        File livre = new File(cheminLivre);

        if (dossier != null) {
            return new File(dossier,
                livre.getName() + ".progression.json");
        }

        return new File(livre.getParentFile(),
            livre.getName() + ".progression.json");
    }

    public static JSONObject charger(String cheminLivre) {
        try {
            File fichier = fichier(cheminLivre);
            if (!fichier.exists()) return new JSONObject();

            FileInputStream entree = new FileInputStream(fichier);
            ByteArrayOutputStream sortie = new ByteArrayOutputStream();
            byte[] tampon = new byte[8192];
            int n;

            while ((n = entree.read(tampon)) != -1) {
                sortie.write(tampon, 0, n);
            }

            entree.close();
            return new JSONObject(
                new String(sortie.toByteArray(), "UTF-8"));

        } catch (Exception e) {
            return new JSONObject();
        }
    }

    public static void enregistrer(String cheminLivre,
        JSONObject progression) {

        try {
            FileWriter ecriture =
                new FileWriter(fichier(cheminLivre));
            ecriture.write(progression.toString());
            ecriture.close();
        } catch (Exception e) {
        }
    }
}

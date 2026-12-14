package fr.lecteuraudio.app;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import java.util.ArrayList;
import java.util.List;

public class BookDocument {
    public String titre;
    public String auteurs;
    public String date;
    public String editeur;
    public String source;
    public final List<Chapter> chapitres = new ArrayList<Chapter>();

    public static class Block {
        public String id;
        public int pagePdf;
        public String pageImprimee;
        public String texte;
        public String type = "texte";
        public String illustrationId = "";
        public boolean aVerifier;
    }

    public static class Chapter {
        public String id;
        public String titre;
        public final List<Block> blocs = new ArrayList<Block>();

        public String texteComplet() {
            StringBuilder resultat = new StringBuilder();
            for (Block bloc : blocs) {
                if (resultat.length() > 0) resultat.append("\n\n");
                resultat.append(bloc.texte);
            }
            return resultat.toString();
        }

        public String repere() {
            if (blocs.isEmpty()) return "";
            Block debut = blocs.get(0);
            String resultat = "";
            if (!debut.pageImprimee.isEmpty()) {
                resultat = "Page " + debut.pageImprimee;
            }
            if (debut.pagePdf > 0) {
                if (!resultat.isEmpty()) resultat += " · ";
                resultat += "PDF " + debut.pagePdf;
            }
            return resultat;
        }
    }

    private static String champ(JSONObject objet, String nom) {
        if (objet.isNull(nom)) return "";
        return objet.optString(nom, "").trim();
    }

    public static BookDocument lire(String contenu) throws JSONException {
        JSONObject racine = new JSONObject(contenu);
        if (racine.optInt("format_version", 0) != 1) {
            throw new JSONException("Version de document non reconnue.");
        }

        JSONObject document = racine.getJSONObject("document");
        BookDocument livre = new BookDocument();
        livre.titre = champ(document, "titre");
        livre.date = champ(document, "date_publication");
        livre.editeur = champ(document, "editeur");
        livre.source = champ(document, "source_url");

        if (livre.titre.isEmpty()) {
            throw new JSONException("Le titre du document est manquant.");
        }

        StringBuilder noms = new StringBuilder();
        JSONArray auteurs = document.optJSONArray("auteurs");
        if (auteurs != null) {
            for (int i = 0; i < auteurs.length(); i++) {
                JSONObject auteur = auteurs.getJSONObject(i);
                String nom = (champ(auteur, "prenom") + " "
                    + champ(auteur, "nom")).trim();
                if (!nom.isEmpty()) {
                    if (noms.length() > 0) noms.append(", ");
                    noms.append(nom);
                }
            }
        }
        livre.auteurs = noms.toString();

        JSONArray chapitres = racine.getJSONArray("chapitres");
        if (chapitres.length() == 0) {
            throw new JSONException("Le document ne contient aucun chapitre.");
        }

        java.util.HashSet<String> idsChapitres = new java.util.HashSet<String>();
        for (int i = 0; i < chapitres.length(); i++) {
            JSONObject objet = chapitres.getJSONObject(i);
            Chapter chapitre = new Chapter();
            chapitre.id = champ(objet, "id");
            chapitre.titre = champ(objet, "titre");

            if (chapitre.id.isEmpty()) {
                chapitre.id = "chapitre-" + (i + 1);
            }
            if (!idsChapitres.add(chapitre.id)) {
                throw new JSONException("Identifiant de chapitre duplique.");
            }
            if (chapitre.titre.isEmpty()) {
                throw new JSONException("Titre de chapitre manquant.");
            }

            JSONArray blocs = objet.getJSONArray("blocs");
            if (blocs.length() == 0) {
                throw new JSONException("Chapitre sans bloc de texte.");
            }

            for (int j = 0; j < blocs.length(); j++) {
                JSONObject element = blocs.getJSONObject(j);
                Block bloc = new Block();
                bloc.id = champ(element, "id");
                bloc.pagePdf = element.optInt("page_pdf", 0);
                bloc.pageImprimee = champ(element, "page_imprimee");
                bloc.texte = champ(element, "texte_audio");
                bloc.aVerifier = element.optBoolean("a_verifier", false);
                bloc.type = champ(element, "type");
                if (bloc.type.isEmpty()) bloc.type = "texte";
                bloc.illustrationId = champ(element, "illustration_id");

                if (bloc.id.isEmpty()) {
                    bloc.id = chapitre.id + "-bloc-" + (j + 1);
                }
                if (bloc.texte.isEmpty()
                    && !"illustration".equals(bloc.type)) {
                    throw new JSONException("Bloc de texte vide.");
                }
                if (bloc.pagePdf < 0) {
                    throw new JSONException("Numero de page PDF invalide.");
                }
                chapitre.blocs.add(bloc);
            }
            livre.chapitres.add(chapitre);
        }
        return livre;
    }
}

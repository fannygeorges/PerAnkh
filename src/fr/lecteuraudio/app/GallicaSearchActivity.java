package fr.lecteuraudio.app;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.webkit.CookieManager;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.*;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class GallicaSearchActivity extends Activity {

    private WebView navigateur;
    private TextView etat;

    private static final Pattern MOTIF_ARK =
        Pattern.compile("ark:/12148/[A-Za-z0-9]+");

    @Override
    public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);

        navigateur = new WebView(this);
        WebSettings reglages = navigateur.getSettings();
        reglages.setJavaScriptEnabled(true);
        reglages.setDomStorageEnabled(true);
        navigateur.setWebViewClient(new WebViewClient());

        page.addView(navigateur, new LinearLayout.LayoutParams(-1, 0, 1f));

        LinearLayout barre = new LinearLayout(this);
        barre.setOrientation(LinearLayout.HORIZONTAL);
        barre.setPadding(16, 8, 16, 8);

        etat = new TextView(this);
        etat.setText("Ouvre un livre dans Gallica, puis touche Importer.");
        barre.addView(etat, new LinearLayout.LayoutParams(0, -2, 1f));

        Button importer = new Button(this);
        importer.setText("Importer ce livre");
        importer.setOnClickListener(v -> importerLivre());
        barre.addView(importer);

        page.addView(barre);

        setContentView(page);

        CookieManager.getInstance().setAcceptCookie(true);
        navigateur.loadUrl("https://gallica.bnf.fr/");
    }

    private void importerLivre() {
        String adresse = navigateur.getUrl();

        if (adresse == null) {
            etat.setText("Ouvre d'abord la page d'un livre.");
            return;
        }

        Matcher recherche = MOTIF_ARK.matcher(adresse);

        if (!recherche.find()) {
            etat.setText("Cette page ne semble pas etre un livre Gallica.");
            return;
        }

        String ark = recherche.group();
        String agent = navigateur.getSettings().getUserAgentString();
        String cookies = CookieManager.getInstance()
            .getCookie("https://gallica.bnf.fr");

        etat.setText("Import de :\n" + ark);

        new Thread(() -> {
            try {
                String adresseTexte =
                    "https://gallica.bnf.fr/" + ark + ".texteBrut";

                HttpURLConnection connexion = ouvrir(
                    adresseTexte, agent, cookies);

                int code = connexion.getResponseCode();

                if (code != 200) {
                    afficher("Gallica a refuse le texte : " + code);
                    return;
                }

                String texte = lireFlux(connexion).trim();

                if (texte.isEmpty()) {
                    afficher("Pas de texte OCR pour ce document.");
                    return;
                }

                String titreTrouve = "Livre Gallica";
                Matcher titrePage = Pattern.compile(
                    "<title>(.*?)</title>").matcher("");
                titrePage.reset(texte);
                if (titrePage.find()) {
                    titreTrouve = titrePage.group(1).trim();
                }
                final String titre = titreTrouve;

                JSONObject racine = new JSONObject();
                racine.put("format_version", 1);

                JSONObject document = new JSONObject();
                document.put("titre", titre);
                document.put("auteurs", new JSONArray());
                document.put("date_publication", "");
                document.put("editeur", "");
                document.put("source_url",
                    "https://gallica.bnf.fr/" + ark);
                racine.put("document", document);

                JSONArray chapitres = new JSONArray();
                JSONObject chapitre = new JSONObject();
                chapitre.put("id", "texte-integral");
                chapitre.put("titre", "Texte integral");

                JSONArray blocs = new JSONArray();
                int debut = 0;

                while (debut < texte.length()) {
                    int fin = Math.min(debut + 3500, texte.length());

                    if (fin < texte.length()) {
                        int espace = texte.lastIndexOf(' ', fin);
                        if (espace > debut) fin = espace;
                    }

                    JSONObject bloc = new JSONObject();
                    bloc.put("id", "bloc-" + (blocs.length() + 1));
                    bloc.put("page_pdf", 0);
                    bloc.put("page_imprimee", "");
                    bloc.put("texte_audio",
                        texte.substring(debut, fin).trim());
                    bloc.put("a_verifier", false);
                    blocs.put(bloc);

                    debut = fin;
                }

                chapitre.put("blocs", blocs);
                chapitres.put(chapitre);
                racine.put("chapitres", chapitres);

                File dossier = new File(getExternalFilesDir(null), "livres");
                dossier.mkdirs();

                String nom = ark.replaceAll("[^A-Za-z0-9]", "_") + ".json";
                File fichier = new File(dossier, nom);

                java.io.FileWriter ecriture = new java.io.FileWriter(fichier);
                ecriture.write(racine.toString());
                ecriture.close();

                runOnUiThread(() -> {
                    etat.setText("Livre importe :\n" + titre);

                    Intent ouvrir = new Intent(this, BookActivity.class);
                    ouvrir.putExtra("chemin_livre",
                        fichier.getAbsolutePath());
                    startActivity(ouvrir);
                });

            } catch (Exception e) {
                afficher("Import impossible : " + e.getMessage());
            }
        }).start();
    }

    private HttpURLConnection ouvrir(String adresse, String agent,
        String cookies) throws Exception {

        HttpURLConnection connexion =
            (HttpURLConnection) new URL(adresse).openConnection();

        connexion.setRequestMethod("GET");
        connexion.setRequestProperty("User-Agent", agent);
        connexion.setRequestProperty("Accept",
            "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8");
        connexion.setRequestProperty("Accept-Language",
            "fr-FR,fr;q=0.9,en;q=0.8");

        if (cookies != null && !cookies.isEmpty()) {
            connexion.setRequestProperty("Cookie", cookies);
        }

        connexion.setInstanceFollowRedirects(true);
        connexion.setConnectTimeout(20000);
        connexion.setReadTimeout(60000);

        return connexion;
    }

    private String lireFlux(HttpURLConnection connexion) throws Exception {
        InputStream flux = connexion.getInputStream();
        ByteArrayOutputStream sortie = new ByteArrayOutputStream();
        byte[] tampon = new byte[8192];
        int n;

        while ((n = flux.read(tampon)) != -1) {
            sortie.write(tampon, 0, n);
        }

        flux.close();
        connexion.disconnect();

        return new String(sortie.toByteArray(), "UTF-8");
    }

    private void afficher(String message) {
        runOnUiThread(() -> etat.setText(message));
    }
}

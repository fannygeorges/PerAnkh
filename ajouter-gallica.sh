#!/data/data/com.termux/files/usr/bin/bash
set -e
cd "$HOME/lecteur-google"

SAUVEGARDE="sauvegarde-$(date +%Y%m%d-%H%M%S)"
mkdir -p "$SAUVEGARDE"
cp AndroidManifest.xml "$SAUVEGARDE/"
cp src/fr/lecteuraudio/app/MainActivity.java "$SAUVEGARDE/"
echo "Sauvegarde creee dans $SAUVEGARDE"

if ! grep -q "android.permission.INTERNET" AndroidManifest.xml; then
  sed -i 's#<application#<uses-permission android:name="android.permission.INTERNET" />\n\n    <application#' AndroidManifest.xml
fi

if ! grep -q "GallicaSearchActivity" AndroidManifest.xml; then
  sed -i 's#<activity android:name=".BookActivity" android:exported="false" />#<activity android:name=".BookActivity" android:exported="false" />\n        <activity android:name=".GallicaSearchActivity" android:exported="false" />#' AndroidManifest.xml
fi

cat > src/fr/lecteuraudio/app/GallicaSearchActivity.java <<'FIN_JAVA'
package fr.lecteuraudio.app;

import android.app.Activity;
import android.os.Bundle;
import android.util.Xml;
import android.widget.*;
import org.xmlpull.v1.XmlPullParser;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.util.ArrayList;

public class GallicaSearchActivity extends Activity {

    private EditText champRecherche;
    private TextView etat;
    private ListView liste;
    private final ArrayList<String> lignes = new ArrayList<String>();
    private final ArrayList<String> identifiants = new ArrayList<String>();

    @Override
    public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(24, 24, 24, 24);

        TextView titre = new TextView(this);
        titre.setText("Rechercher dans Gallica");
        titre.setTextSize(20f);
        page.addView(titre);

        champRecherche = new EditText(this);
        champRecherche.setHint("Titre, auteur ou mots-cles");
        page.addView(champRecherche);

        Button bouton = new Button(this);
        bouton.setText("Rechercher");
        page.addView(bouton);

        etat = new TextView(this);
        etat.setText("Saisis une recherche, puis touche Rechercher.");
        page.addView(etat);

        liste = new ListView(this);
        page.addView(liste, new LinearLayout.LayoutParams(-1, 0, 1f));

        setContentView(page);

        bouton.setOnClickListener(v -> rechercher());

        liste.setOnItemClickListener((parent, vue, position, id) -> {
            String ark = identifiants.get(position);
            etat.setText("Livre selectionne :\n" + ark);
        });
    }

    private void rechercher() {
        String requete = champRecherche.getText().toString().trim();

        if (requete.isEmpty()) {
            etat.setText("Saisis d'abord un titre ou un auteur.");
            return;
        }

        etat.setText("Recherche dans Gallica...");
        lignes.clear();
        identifiants.clear();

        new Thread(() -> {
            try {
                String cql = "gallica all \"" + requete + "\""
                    + " and dc.type adj \"monographie\"";

                String adresse = "https://gallica.bnf.fr/SRU"
                    + "?version=1.2"
                    + "&operation=searchRetrieve"
                    + "&query=" + URLEncoder.encode(cql, "UTF-8")
                    + "&startRecord=1"
                    + "&maximumRecords=20";

                HttpURLConnection connexion =
                    (HttpURLConnection) new URL(adresse).openConnection();
                connexion.setRequestMethod("GET");
                connexion.setConnectTimeout(20000);
                connexion.setReadTimeout(30000);

                int code = connexion.getResponseCode();

                if (code != 200) {
                    afficherErreur("Gallica a repondu : " + code);
                    return;
                }

                InputStream flux = connexion.getInputStream();
                ArrayList<String> titres = new ArrayList<String>();
                ArrayList<String> auteurs = new ArrayList<String>();
                ArrayList<String> dates = new ArrayList<String>();
                ArrayList<String> arks = new ArrayList<String>();

                XmlPullParser parser = Xml.newPullParser();
                parser.setInput(flux, "UTF-8");

                boolean dansNotice = false;
                String titre = "";
                String auteur = "";
                String date = "";
                String ark = "";

                int evenement = parser.getEventType();

                while (evenement != XmlPullParser.END_DOCUMENT) {
                    String nom = parser.getName();

                    if (evenement == XmlPullParser.START_TAG) {
                        if ("record".equals(nom)) {
                            dansNotice = true;
                            titre = "";
                            auteur = "";
                            date = "";
                            ark = "";
                        } else if (dansNotice && "title".equals(nom)) {
                            titre = lireTexte(parser);
                        } else if (dansNotice && "creator".equals(nom)) {
                            auteur = lireTexte(parser);
                        } else if (dansNotice && "date".equals(nom)) {
                            date = lireTexte(parser);
                        } else if (dansNotice && "identifier".equals(nom)) {
                            String valeur = lireTexte(parser);
                            if (ark.isEmpty() && valeur.contains("ark:/12148/")) {
                                int debut = valeur.indexOf("ark:/12148/");
                                ark = valeur.substring(debut);
                                int espace = ark.indexOf(' ');
                                if (espace > 0) ark = ark.substring(0, espace);
                            }
                        }
                    }

                    if (evenement == XmlPullParser.END_TAG && "record".equals(nom)) {
                        if (!titre.isEmpty() && !ark.isEmpty()) {
                            titres.add(titre);
                            auteurs.add(auteur);
                            dates.add(date);
                            arks.add(ark);
                        }
                        dansNotice = false;
                    }

                    evenement = parser.next();
                }

                flux.close();
                connexion.disconnect();

                runOnUiThread(() -> {
                    for (int i = 0; i < titres.size(); i++) {
                        String ligne = titres.get(i);
                        if (!auteurs.get(i).isEmpty()) ligne += "\n" + auteurs.get(i);
                        if (!dates.get(i).isEmpty()) ligne += " - " + dates.get(i);
                        lignes.add(ligne);
                        identifiants.add(arks.get(i));
                    }

                    if (lignes.isEmpty()) {
                        etat.setText("Aucun livre trouve.");
                    } else {
                        etat.setText(lignes.size() + " resultat(s). Touche un livre.");
                    }

                    liste.setAdapter(new ArrayAdapter<String>(
                        this,
                        android.R.layout.simple_list_item_1,
                        lignes
                    ));
                });

            } catch (Exception e) {
                afficherErreur("Connexion impossible : " + e.getMessage());
            }
        }).start();
    }

    private String lireTexte(XmlPullParser parser) throws Exception {
        StringBuilder contenu = new StringBuilder();
        int evenement = parser.next();

        while (evenement != XmlPullParser.END_TAG) {
            if (evenement == XmlPullParser.TEXT) contenu.append(parser.getText());
            evenement = parser.next();
        }

        return contenu.toString().trim();
    }

    private void afficherErreur(String message) {
        runOnUiThread(() -> etat.setText(message));
    }
}
FIN_JAVA

if ! grep -q "rechercherGallica" src/fr/lecteuraudio/app/MainActivity.java; then
  awk '
  /String texteImporte = getIntent\(\)\.getStringExtra\("texte_importe"\);/ && !insere {
    print "        Button rechercherGallica = new Button(this);"
    print "        rechercherGallica.setText(\"Rechercher dans Gallica\");"
    print "        page.addView(rechercherGallica);"
    print "        rechercherGallica.setOnClickListener(v -> {"
    print "            startActivity(new android.content.Intent(this, GallicaSearchActivity.class));"
    print "        });"
    print ""
    insere = 1
  }
  { print }
  ' src/fr/lecteuraudio/app/MainActivity.java > MainActivity.java.tmp
  mv MainActivity.java.tmp src/fr/lecteuraudio/app/MainActivity.java
fi

rm -rf build/gallica
mkdir -p build/gallica/gen build/gallica/classes build/gallica/dex

aapt package -f -m \
  -M AndroidManifest.xml \
  -S res \
  -I sdk/android-9/android.jar \
  -J build/gallica/gen

javac -source 1.8 -target 1.8 \
  -bootclasspath sdk/android-9/android.jar \
  -d build/gallica/classes \
  $(find src build/gallica/gen -name "*.java")

d8 --release \
  --lib sdk/android-9/android.jar \
  --output build/gallica/dex \
  $(find build/gallica/classes -name "*.class")

aapt package -f \
  -M AndroidManifest.xml \
  -S res \
  -I sdk/android-9/android.jar \
  -F build/gallica/base.apk

cd build/gallica/dex
aapt add ../base.apk classes.dex
cd ../..

zipalign -f 4 build/gallica/base.apk build/gallica/aligne.apk

echo ""
echo "Mot de passe de la cle cle-test.jks :"
read -s MOT_DE_PASSE
echo ""

apksigner sign \
  --ks cle-test.jks \
  --ks-key-alias cle-test \
  --ks-pass pass:"$MOT_DE_PASSE" \
  --out build/mon-lecteur-gallica.apk \
  build/gallica/aligne.apk

echo ""
echo "SUCCES : build/mon-lecteur-gallica.apk"

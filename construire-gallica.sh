#!/data/data/com.termux/files/usr/bin/bash
set -e
cd "$HOME/lecteur-google"

rm -rf build/gallica
mkdir -p build/gallica/gen build/gallica/classes build/gallica/dex

aapt2 compile --dir res -o build/gallica/res.zip

aapt2 link \
  -o build/gallica/base.apk \
  -I sdk/android-9/android.jar \
  --manifest AndroidManifest.xml \
  --java build/gallica/gen \
  --auto-add-overlay \
  build/gallica/res.zip

javac --release 8 \
  -g:none \
  -Xlint:-options \
  -classpath sdk/android-9/android.jar \
  -d build/gallica/classes \
  $(find src build/gallica/gen -name "*.java")

java -cp outils/r8.jar com.android.tools.r8.D8 \
  --release \
  --lib sdk/android-9/android.jar \
  --output build/gallica/dex \
  $(find build/gallica/classes -name "*.class")

zip -j build/gallica/base.apk build/gallica/dex/classes.dex

if [ ! -f build/gallica/base.apk ]; then
  echo "ERREUR : base.apk absent apres l'ajout du dex."
  exit 1
fi

ls -lh build/gallica/base.apk

# CONTOURNEMENT TEMPORAIRE : zipalign desactive pour le test
# zipalign -f 4 build/gallica/base.apk build/gallica/aligne.apk
cp build/gallica/base.apk build/gallica/aligne.apk

echo ""
echo "Mot de passe de la cle cle-gallica.jks :"
read -s MOT_DE_PASSE
echo ""

apksigner sign \
  --ks cle-gallica.jks \
  --ks-key-alias lecteur \
  --ks-pass pass:"$MOT_DE_PASSE" \
  --out build/mon-lecteur-gallica.apk \
  build/gallica/aligne.apk

echo ""
echo "SUCCES : build/mon-lecteur-gallica.apk"

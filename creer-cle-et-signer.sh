#!/data/data/com.termux/files/usr/bin/bash
set -e
cd "$HOME/lecteur-google"

if [ ! -f cle-gallica.jks ]; then
  keytool -genkeypair -v \
    -keystore cle-gallica.jks \
    -alias lecteur \
    -keyalg RSA \
    -keysize 2048 \
    -validity 10000
fi

echo ""
echo "Mot de passe de la nouvelle cle cle-gallica.jks :"
read -s MOT_DE_PASSE
echo ""

apksigner sign \
  --ks cle-gallica.jks \
  --ks-key-alias lecteur \
  --ks-pass pass:"$MOT_DE_PASSE" \
  --out build/mon-lecteur-gallica.apk \
  build/gallica/base.apk

echo ""
echo "SUCCES : build/mon-lecteur-gallica.apk"

# Sudoku

Sudokupeli puhelimelle suomeksi ja englanniksi. Toimii ilman verkkoyhteyttä eikä pyydä oikeuksia.

- Koot 4×4, 6×6, 9×9 ja 16×16, neljä vaikeustasoa
- Muistiinpanot, kumoaminen, tauko ja vihjeet, jotka kertovat syyn
- Zoom kahdella sormella tai hiiren rullalla
- Kuusi teemaa, tilasto ja oma keskeneräinen peli jokaiselle koolle ja tasolle

## Asennus Androidiin

1. Lataa [Sudoku-1.0.1.apk](https://github.com/D1abetus/Sudoku/raw/main/apk/Sudoku-1.0.1.apk) puhelimella.
2. Avaa tiedosto puhelimessa ja salli asennus tästä lähteestä, jos puhelin kysyy.

Vaatii Android 8.0:n tai uudemman ja ajan tasalla olevan Android System WebView -osan.

## Selaimessa

Avaa `web/index.html`. Koko peli on siinä yhdessä tiedostossa.

## APK:n rakentaminen

Tarvitset JDK 17:n tai uudemman ja Android SDK 36:n.

```
cd android
./gradlew assembleRelease
```

Ilman omaa avainta tulos on allekirjoittamaton. Allekirjoitusta varten luo `android/keystore.properties`:

```
storeFile=/polku/avain.jks
storePassword=…
keyAlias=…
keyPassword=…
```

Päivitys asentuu vanhan version päälle vain, jos se on allekirjoitettu samalla avaimella.

## Lisenssit

Fontti on [Rubik](https://github.com/googlefonts/rubik), SIL Open Font License 1.1 (`licenses/Rubik-OFL.txt`).

# G-OS Compagnon

L'application Android (téléphone et tablette, Android 10 ou plus) qui accompagne g-os sur le réseau local.

- **Bureau** : musique, volume, luminosité, mode sombre, concentration, verrouillage, état du PC. Sur une tablette couchée, le deck est à côté.
- **Deck** : des boutons pour les applications, les actions de g-os, les sites et les raccourcis. Ils sont gardés sur le PC, donc communs à tous les appareils. Plein écran possible.
- **Pavé** : pavé tactile et clavier.
- **Envoyer** : fichiers (aussi par le menu Partager), presse-papiers, notifications de l'appareil sur le PC.

## Associer

Préférences de g-os, page Outils, « Compagnon Android », « Afficher le code… », puis scanner le code dans l'application.

## Comment ça marche

L'autre moitié est dans [g-os-v2](https://github.com/cgreg21/g-os-v2) (extension GNOME Shell), dossier `g-os/src/companion`. g-os lance `companion-server.js`, un programme à part (`g-os/src/companion/server`) : HTTPS et WebSocket sur le port 47820. Le code QR
donne l'empreinte du certificat du PC, la seule que l'application accepte, et un secret qui sert une fois. Le PC ne garde que
l'empreinte du jeton de chaque appareil. Les messages sont décrits et vérifiés dans `g-os/src/companion/models/protocol.ts`.
Écran verrouillé, g-os est arrêté : aucune commande ne passe.

## Compiler

Il faut un JDK 21 et le SDK Android (ici dans `~/Android`), et `sdk.dir` dans `local.properties`.

```sh
export JAVA_HOME=~/Android/jdk GRADLE_USER_HOME=~/Android/gradle-home
./gradlew :app:assembleRelease          # app/build/outputs/apk/release/app-release.apk
scripts/essai-liaison.py                # les tests, contre le vrai serveur de g-os (npm run build d'abord dans ../g-os-v2/g-os, ou GOS=<dossier>)
```

L'APK est signé avec la clé de développement de cet ordinateur (`~/.android/debug.keystore`) : à garder pour les mises à jour.
Les icônes sont des Material Symbols (licence Apache 2.0).

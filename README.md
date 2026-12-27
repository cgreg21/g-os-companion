# G-OS Compagnon

L'application Android (téléphone et tablette, Android 10 ou plus) qui accompagne g-os sur le réseau local.

- **Bureau** : musique, volume, luminosité, mode sombre, concentration, verrouillage, état du PC. Sur une tablette, le deck est à côté (couchée) ou dessous (debout).
- **Média** : la pochette en grand, la position, dix secondes en arrière ou en avant, le volume.
- **Deck** : des boutons pour les applications, les actions de g-os, les sites et les raccourcis. Ils sont gardés sur le PC, donc communs à tous les appareils. Un appui long en prend un pour le déplacer. Plein écran possible.
  Chaque application du PC peut avoir le sien : il s'affiche quand sa fenêtre a le focus, et le deck général revient ensuite. Toucher le nom du deck permet d'en choisir un et de le garder.
- **Pavé** : pavé tactile et clavier.
- **Envoyer** : fichiers (aussi par le menu Partager), presse-papiers, notifications de l'appareil sur le PC.
- **Système** : processeur, mémoire, réseau et température sur deux minutes, disque et batterie.
- **Options** : le fond d'écran (celui du PC, le dragon ou uni) et son assombrissement, le PC associé, les mises à jour.

Les pages s'adaptent à l'écran, sans défilement, sauf Options. Le fond du PC, les mesures complètes et les decks par application demandent un g-os
à jour (27 décembre 2026 ou après).

## Associer

Préférences de g-os, page Outils, « Compagnon Android », « Afficher le code… », puis scanner le code dans l'application.

## Comment ça marche

L'autre moitié est dans [g-os-v2](https://github.com/cgreg21/g-os-v2) (extension GNOME Shell), dossier `g-os/src/companion`. g-os lance `companion-server.js`, un programme à part (`g-os/src/companion/server`) : HTTPS et WebSocket sur le port 47820. Le code QR
donne l'empreinte du certificat du PC, la seule que l'application accepte, et un secret qui sert une fois. Tout passe en TLS 1.3, images et fichiers compris. Le PC ne garde que
l'empreinte du jeton de chaque appareil. Les messages sont décrits et vérifiés dans `g-os/src/companion/models/protocol.ts`.
Écran verrouillé, g-os est arrêté : aucune commande ne passe.

Une coupure de moins de huit secondes ne vide pas l'écran : l'application garde l'état affiché et reprend seule. Elle suit les changements de Wi-Fi et
d'adresse du PC, et g-os relance son serveur s'il s'arrête.

## Mises à jour

À l'ouverture (au plus toutes les six heures), l'application demande à GitHub la dernière release de ce dépôt. Si elle est plus récente, elle la télécharge
en Wi-Fi, vérifie son empreinte et propose « Installer ». Android demande une fois l'autorisation d'installer des applications.

Pour publier une version : augmenter `versionCode` et `versionName` dans `app/build.gradle.kts`, compiler, puis créer une release `v<versionName>`
avec l'APK en pièce jointe. Il doit être signé avec la même clé que le précédent, sinon Android le refuse.

## Compiler

Il faut un JDK 21 et le SDK Android (ici dans `~/Android`), et `sdk.dir` dans `local.properties`.

```sh
export JAVA_HOME=~/Android/jdk GRADLE_USER_HOME=~/Android/gradle-home
./gradlew :app:assembleRelease          # app/build/outputs/apk/release/app-release.apk
scripts/essai-liaison.py                # les tests, contre le vrai serveur de g-os (npm run build d'abord dans ../g-os-v2/g-os, ou GOS=<dossier>)
```

L'APK est signé avec la clé de développement de cet ordinateur (`~/.android/debug.keystore`) : à garder pour les mises à jour.

## Licence

[0BSD](LICENSE) : utilisation, modification et redistribution libres, sans condition. La plupart des icônes sont des Material Symbols de Google, sous licence Apache 2.0.

# Pulse

Lecteur audio Android moderne : musique locale + podcasts, favoris, historique, statistiques d'écoute.
Voir [BRAINSTORM.md](BRAINSTORM.md) pour la réflexion produit.

**APK prêt à installer :** [`dist/Pulse-1.1.0.apk`](dist/Pulse-1.1.0.apk) (Android 8.0+).
Autorise « Installer des applis inconnues » pour ton navigateur / gestionnaire de fichiers, puis ouvre le fichier.

## Fonctions
- Lecture en arrière-plan avec notification média, contrôles écran verrouillé, casque/Bluetooth (Media3)
- Musique de l'appareil (MediaStore) + import de fichiers audio
- Podcasts : recherche, abonnement (ou lien RSS), reprise par épisode, téléchargement hors ligne
- Favoris, « pas aimé » (exclu du mix aléatoire), playlists, file d'attente, historique
- Vitesse 0,75x–3x, minuterie de sommeil (avec fondu), saut -10 s / +30 s, aléatoire/répétition
- **Son** : égaliseur 5 bandes + 11 styles (Basses +, Voix, Rock, Podcast…), basses profondes, son spatial 3D, volume boost
- Pochettes réelles (image intégrée aux fichiers) dans l'appli, la notification et l'écran de verrouillage
- Statistiques : temps d'écoute, série de jours, graphique 7 jours, heures d'écoute, tops, musique vs podcasts

## Build
```
export ANDROID_HOME=/chemin/vers/android-sdk   # platform 35, build-tools 35
gradle :app:testDebugUnitTest :app:assembleRelease
# -> app/build/outputs/apk/release/app-release.apk (signé avec la clé debug locale)
```
Kotlin · Jetpack Compose · Media3 · Room · OkHttp · Coil.
